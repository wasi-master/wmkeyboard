package com.wasimaster.wmkeyboard.core.input.composer

import com.wasimaster.wmkeyboard.core.input.rime.RimeComposer
import java.io.File

/** Runs after conversion has supplied candidates, with no work on the key or commit path. */
class PinyinReranker : AutoCloseable {
    data class ModelFile(val file: File, val bytes: Long = file.length(), val modified: Long = file.lastModified())

    data class Options(
        val candidateLimit: Int = 8,
        val includeAlternateReadings: Boolean = true,
    ) {
        companion object {
            val candidateLimits = listOf(6, 8, 12, 16)
        }
    }

    private var model: ModelFile? = null
    private var handle = 0L
    private var closed = false

    @Synchronized
    private fun select(file: ModelFile): Long {
        if (closed || file == model) return handle
        unload()
        model = file
        handle = nativeOr(0L) { CjkNative.pinyinModelOpen(file.file.absolutePath) }
        return handle
    }

    fun scores(file: ModelFile, request: Request): FloatArray? {
        val selected = select(file)
        if (selected == 0L) return null
        return nativeOr(null) {
            CjkNative.pinyinModelScores(selected, request.context, request.texts.joinToString("\u0001"))
        }
    }

    @Synchronized
    override fun close() {
        closed = true
        unload()
    }

    @Synchronized
    fun unload() {
        if (handle != 0L) CjkNative.pinyinModelClose(handle)
        handle = 0L
        model = null
    }

    data class Request internal constructor(
        internal val composer: Composer,
        internal val buffer: String,
        internal val candidates: List<*>,
        internal val context: String,
        internal val contextRevision: Long,
        internal val generation: Int,
        internal val texts: List<String>,
        internal val indices: List<Int>,
        internal val rimeGeneration: Int?,
        internal val candidateCount: Int,
        internal val baseWeights: List<Double>,
        internal val keepLeader: Boolean,
        internal val repairs: List<PinyinCorrection.TapRepair> = emptyList(),
    ) {
        fun isCurrent(): Boolean = generation == CjkDictionaries.generation && context == CjkContext.text &&
            contextRevision == CjkContext.revision &&
            rimeGeneration == (composer as? RimeComposer)?.modelGeneration

        internal fun matches(composer: Composer, buffer: String, candidates: List<*>): Boolean =
            this.composer === composer && this.buffer == buffer && isCurrent() && this.candidates == candidates
    }

    companion object {
        private const val MAX_CANDIDATE_LENGTH = 16
        private const val BASE_RANK_STEP = 0.20
        private const val DECODER_GAP_SCALE = 0.10
        private const val MAX_DECODER_GAP = 2.0
        private const val CONTEXT_SCORE_SCALE = 0.35
        private const val MAX_CONTEXT_ADJUSTMENT = 0.375

        private data class Ranking(
            val request: Request, val order: List<Int>, val repair: PinyinCorrection.TapRepair?,
        )

        @Volatile
        private var ranking: Ranking? = null

        fun supports(composer: Composer): Boolean =
            composer === PinyinComposer || composer === CompactPinyinComposer ||
                (composer is RimeComposer && composer.supportsPinyinModel)

        fun prepare(
            composer: Composer, buffer: String, options: Options,
            repairs: List<PinyinCorrection.TapRepair> = emptyList(),
        ): Request? = when (composer) {
            is RimeComposer -> composer.neuralCandidates(buffer, options, repairs)
            PinyinComposer -> PinyinComposer.neuralCandidates(buffer, options, repairs)
            CompactPinyinComposer -> CompactPinyinComposer.neuralCandidates(buffer, options, repairs)
            else -> null
        }

        fun leaderIsLearned(composer: Composer, buffer: String): Boolean = when (composer) {
            is RimeComposer -> composer.leaderPersonalPriority(buffer) > 0
            PinyinComposer -> PinyinComposer.leaderPersonalPriority(buffer) > 0
            CompactPinyinComposer -> CompactPinyinComposer.leaderPersonalPriority(buffer) > 0
            else -> false
        }

        fun promotedRepair(request: Request): PinyinCorrection.TapRepair? {
            val result = ranking ?: return null
            return result.repair.takeIf { result.request == request && request.isCurrent() }
        }

        fun accept(request: Request, scores: FloatArray): Boolean {
            if (scores.size != request.texts.size || !request.isCurrent()) return false
            val movable = request.indices.indices.filter { scores[it].isFinite() && (!request.keepLeader || it != 0) }
            val sorted = if (movable.size < 2) movable else {
                // Keep the usual context cap for candidates on the original reading.
                val orderedScores = movable.map { scores[it].toDouble() }.sorted()
                val center = (orderedScores[(movable.size - 1) / 2] + orderedScores[movable.size / 2]) / 2.0
                movable.sortedByDescending {
                    val contextWeight = ((scores[it].toDouble() - center) * CONTEXT_SCORE_SCALE)
                        .coerceIn(-MAX_CONTEXT_ADJUSTMENT, MAX_CONTEXT_ADJUSTMENT)
                    request.baseWeights[it] + contextWeight
                }
            }
            val repair = if (request.keepLeader || !scores[0].isFinite()) null else {
                val incumbent = maxOf(scores[0], scores[sorted.firstOrNull() ?: 0]).toDouble()
                request.repairs.mapIndexedNotNull { index, candidate ->
                    val score = scores[request.indices.size + index]
                    val contextGain = (score - incumbent) * CONTEXT_SCORE_SCALE
                    val penalty = (0.65 - 0.13 * candidate.scoreMargin.coerceIn(-1.0, 3.0))
                        .coerceIn(0.26, 0.78)
                    candidate.takeIf { score.isFinite() && contextGain >= 0.55 && contextGain.coerceAtMost(0.90) > penalty }
                        ?.let { it to (contextGain.coerceAtMost(0.90) - penalty) }
                }.maxByOrNull { it.second }?.first
            }
            if (sorted == movable && repair == null) return false
            val order = MutableList(request.candidateCount) { it }
            movable.zip(sorted).forEach { (slot, candidate) -> order[request.indices[slot]] = request.indices[candidate] }
            ranking = Ranking(request, order, repair)
            return true
        }

        fun clear() {
            ranking = null
        }

        internal fun <T> reorder(composer: Composer, buffer: String, candidates: List<T>): List<T> =
            candidateOrder(composer, buffer) { candidates }?.map(candidates::get) ?: candidates

        internal fun candidateOrder(composer: Composer, buffer: String, snapshot: () -> List<*>): List<Int>? {
            val result = ranking ?: return null
            val request = result.request
            if (request.composer !== composer || request.buffer != buffer) return null
            return result.order.takeIf { request.matches(composer, buffer, snapshot()) }
        }

        internal fun personalPriority(namespace: String, reading: String, shown: String, source: String): Int {
            val bias = CjkLearning.adjustFor(namespace)?.bias
            val adjustment = bias?.get(source) ?: bias?.get(shown) ?: 0
            if (adjustment != 0) return adjustment
            return CjkLearning.store?.countFor(namespace, reading, source) ?: 0
        }

        internal fun request(
            composer: Composer,
            buffer: String,
            candidates: List<*>,
            count: Int = candidates.size,
            rimeGeneration: Int? = null,
            options: Options = Options(),
            alternateReading: ((Int) -> Boolean)? = null,
            decoderScore: ((Int) -> Double?)? = null,
            keepLeader: Boolean = false,
            repairs: List<PinyinCorrection.TapRepair> = emptyList(),
            modelText: (Int) -> String?,
        ): Request? {
            val context = CjkContext.text
            val contextRevision = CjkContext.revision
            if (count < 1 || !hasWrittenContext(context)) return null
            val leader = modelText(0)?.takeIf { it.length in 1..MAX_CANDIDATE_LENGTH } ?: return null
            val length = leader.codePointCount(0, leader.length)
            val limit = options.candidateLimit.coerceIn(2, Options.candidateLimits.last())
            val usableRepairs = if (keepLeader || !options.includeAlternateReadings) emptyList() else repairs.filter {
                it.complete && it.wholeWord && it.hasStrongEvidence && it.cost <= 2.5 &&
                    it.text.codePointCount(0, it.text.length) == length && it.text.length <= MAX_CANDIDATE_LENGTH &&
                    it.text != leader
            }.distinctBy { it.text }.take(minOf(2, limit - 1))
            val normalLimit = limit - usableRepairs.size
            val texts = arrayListOf(leader)
            val indices = arrayListOf(0)
            val isAlternate = alternateReading?.takeIf { options.includeAlternateReadings }
            var hasAlternate = false
            for (index in 1 until minOf(count, limit * 4)) {
                val full = texts.size == normalLimit
                if (full && (normalLimit == 1 || isAlternate == null || hasAlternate)) break
                val alternate = isAlternate?.invoke(index) == true
                if (full && !alternate) continue
                val text = modelText(index) ?: continue
                if (text.length !in 1..MAX_CANDIDATE_LENGTH || text.codePointCount(0, text.length) != length ||
                    text in texts
                ) continue
                // Give the highest-ranked eligible alternate a slot even when homophones fill the list.
                if (full) {
                    texts.removeAt(texts.lastIndex)
                    indices.removeAt(indices.lastIndex)
                }
                texts.add(text)
                indices.add(index)
                hasAlternate = hasAlternate || alternate
            }
            val minimum = if (keepLeader) 3 else 2
            if (texts.size + usableRepairs.size < minimum) return null
            // Rank is comparable across sources. Only widen a gap when the decoder also
            // prefers that ordering; its raw score may disagree after dictionary/learning rules.
            var decoderPenalty = 0.0
            var previousScore: Double? = null
            val baseWeights = indices.map { index ->
                val score = decoderScore?.invoke(index)?.takeIf { it.isFinite() }
                val previous = previousScore
                if (score != null && previous != null) {
                    decoderPenalty += (previous - score).coerceIn(0.0, MAX_DECODER_GAP) * DECODER_GAP_SCALE
                }
                previousScore = score
                -BASE_RANK_STEP * index - decoderPenalty
            }
            return Request(
                composer, buffer, candidates, context, contextRevision, CjkDictionaries.generation, texts + usableRepairs.map { it.text }, indices, rimeGeneration,
                count, baseWeights, keepLeader, usableRepairs,
            )
        }

        fun hasWrittenContext(context: String): Boolean = context.codePoints().anyMatch(Character::isLetterOrDigit)

        /** The decoder stores concatenated readings, so different syllable splits can look identical. */
        internal fun hasUniqueReading(graph: Lattice.Graph, reading: String, syllables: Int): Boolean {
            if (reading.isEmpty()) return false
            val counts = HashMap<Triple<Int, Int, Int>, Int>()
            fun count(node: Int, offset: Int, used: Int): Int {
                if (node == graph.end) return if (offset == reading.length && used == syllables) 1 else 0
                if (used >= syllables) return 0
                return counts.getOrPut(Triple(node, offset, used)) {
                    var paths = 0
                    val seen = HashSet<Pair<Int, String>>()
                    for (arc in graph.arcs[node]) {
                        if (arc.guess || arc.correction || arc.penalty < 0 || arc.to <= node ||
                            !reading.startsWith(arc.reading, offset) || !seen.add(arc.to to arc.reading)
                        ) continue
                        paths += count(arc.to, offset + arc.reading.length, used + 1)
                        if (paths >= 2) break
                    }
                    paths.coerceAtMost(2)
                }
            }
            return count(0, 0, 0) == 1
        }

        private inline fun <T> nativeOr(fallback: T, call: () -> T): T = try {
            call()
        } catch (_: LinkageError) {
            fallback
        } catch (_: Exception) {
            fallback
        }
    }
}
