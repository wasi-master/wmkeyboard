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

    fun best(file: ModelFile, request: Request): Int? {
        val selected = select(file)
        if (selected == 0L) return null
        val index = nativeOr(-1) {
            CjkNative.pinyinModelBest(selected, request.context, request.texts.joinToString("\u0001"))
        }
        return request.indices.getOrNull(index)?.takeIf { it > 0 }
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
        internal val generation: Int,
        internal val texts: List<String>,
        internal val indices: List<Int>,
        internal val rimeGeneration: Int?,
    ) {
        fun isCurrent(): Boolean = generation == CjkDictionaries.generation && context == CjkContext.text &&
            rimeGeneration == (composer as? RimeComposer)?.modelGeneration

        internal fun matches(composer: Composer, buffer: String, candidates: List<*>): Boolean =
            this.composer === composer && this.buffer == buffer && isCurrent() && this.candidates == candidates
    }

    companion object {
        private const val MAX_CANDIDATE_LENGTH = 16

        private data class Promotion(val request: Request, val index: Int)

        @Volatile
        private var promotion: Promotion? = null

        fun supports(composer: Composer): Boolean =
            composer === PinyinComposer || composer === CompactPinyinComposer ||
                (composer is RimeComposer && composer.supportsPinyinModel)

        fun prepare(composer: Composer, buffer: String, options: Options): Request? = when (composer) {
            is RimeComposer -> composer.neuralCandidates(buffer, options)
            PinyinComposer -> PinyinComposer.neuralCandidates(buffer, options)
            CompactPinyinComposer -> CompactPinyinComposer.neuralCandidates(buffer, options)
            else -> null
        }

        fun accept(request: Request, index: Int) {
            if (index in request.indices && index > 0) promotion = Promotion(request, index)
        }

        fun clear() {
            promotion = null
        }

        internal fun <T> promote(composer: Composer, buffer: String, candidates: List<T>): List<T> {
            val first = promotedIndex(composer, buffer) { candidates } ?: return candidates
            val newOrder = candidates.toMutableList()
            newOrder.add(0, newOrder.removeAt(first))
            return newOrder
        }

        internal fun promotedIndex(composer: Composer, buffer: String, snapshot: () -> List<*>): Int? {
            val result = promotion ?: return null
            val request = result.request
            if (request.composer !== composer || request.buffer != buffer) return null
            return result.index.takeIf { request.matches(composer, buffer, snapshot()) }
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
            modelText: (Int) -> String?,
        ): Request? {
            if (count < 2) return null
            val leader = modelText(0)?.takeIf { it.length in 1..MAX_CANDIDATE_LENGTH } ?: return null
            val length = leader.codePointCount(0, leader.length)
            val limit = options.candidateLimit.coerceIn(2, Options.candidateLimits.last())
            val texts = arrayListOf(leader)
            val indices = arrayListOf(0)
            val isAlternate = alternateReading?.takeIf { options.includeAlternateReadings }
            var hasAlternate = false
            for (index in 1 until minOf(count, limit * 4)) {
                val full = texts.size == limit
                if (full && (isAlternate == null || hasAlternate)) break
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
            if (texts.size < 2) return null
            return Request(composer, buffer, candidates, CjkContext.text, CjkDictionaries.generation, texts, indices, rimeGeneration)
        }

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
