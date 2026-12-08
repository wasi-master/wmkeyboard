package com.wasimaster.wmkeyboard.core.input.composer

import kotlin.math.ln

/** Chinese conversion over the existing Compact grid, sharing full Pinyin's learning space. */
object CompactPinyinComposer : Composer {
    override val glidesPinyinReadings: Boolean get() = true
    override val isTransliterating: Boolean get() = true
    override val isConversion: Boolean get() = true
    override val editsReadingInPlace: Boolean get() = true
    override val missingPack: String? get() = CjkDictionaries.missingPinyin
    override val improvingPack: String? get() = CjkDictionaries.missingPinyinNgrams

    override fun bufferKey(text: String, letters: String?): String = CompactPinyin.key(text, letters)

    override fun glideBuffer(reading: String): String = CompactPinyin.encode(reading)
    fun glideBuffer(reading: String, groups: List<String>): String = CompactPinyin.encode(reading, groups)

    /** Preserve the selected syllables when a full-Pinyin glide becomes composing text. */
    fun predictedGlideBuffer(reading: String): String {
        val syllables = PinyinSyllables.segment(reading)
        if (syllables.sumOf { it.inputLen } != reading.length) return glideBuffer(reading)
        return syllables.joinToString("") {
            CompactReadingBuffer.selected(glideBuffer(it.syllable), it.syllable)
        }
    }

    override fun buffersChar(c: Char, composing: CharSequence): Boolean = c == '\'' && composing.isNotEmpty()

    private fun rawLetters(buffer: String, candidate: Candidate?): String {
        val table = DoublePinyin.tableFor(CjkConfig.doublePinyin) ?: return CompactReadingBuffer.literal(buffer)
        val syllables = candidate?.let { candidateSyllables(buffer, it, completeOnly = true) }.orEmpty()
        return buildString {
            for (part in CompactReadingBuffer.parts(buffer)) {
                val raw = part.raw
                var at = 0
                while (at < raw.length) {
                    if (raw[at] == '\'' || at + 1 >= raw.length || raw[at + 1] == '\'') {
                        append(CompactPinyin.literal(raw[at++].toString()))
                        continue
                    }
                    val target = part.reading ?: syllables[part.start + at]
                    val code = target?.let {
                        CompactPinyin.doubleCode(raw[at], raw[at + 1], it, table, PinyinSyllables.valid)
                    }
                    append(code ?: CompactPinyin.literal(raw.substring(at, at + 2)))
                    at += 2
                }
            }
        }
    }

    /** Physical key alternatives, retaining ambiguous letters for English lookup. */
    fun englishKeyGroups(buffer: String): List<String> = CompactReadingBuffer.parts(buffer)
        .flatMap { part -> part.raw.filter { it != '\'' }.map(CompactPinyin::letters) }

    /** A tap in a multi-letter key can change the reading once the dictionary resolves it. */
    fun hasAmbiguousTaps(buffer: String): Boolean = CompactReadingBuffer.parts(buffer).any { part ->
        part.reading == null && part.raw.any { CompactPinyin.letters(it).length > 1 }
    }

    private fun showsRawLetters(): Boolean = CjkConfig.doublePinyinRawLetters &&
        DoublePinyin.tableFor(CjkConfig.doublePinyin) != null

    override fun composeBuffer(buffer: String): String {
        if (showsRawLetters()) {
            val best = cachedRanking(buffer)?.firstOrNull()
            return rawLetters(buffer, best)
        }
        if (buffer.isEmpty() || buffer.length > MAX_KEYS * 10 || CompactReadingBuffer.parts(buffer).sumOf { it.raw.length } > MAX_KEYS || CjkDictionaries.pinyin.isEmpty) return CompactReadingBuffer.literal(buffer)
        val best = cachedRanking(buffer)?.firstOrNull()
        if (best != null) return displayCandidate(buffer, best)
        // Preview runs on the UI thread: use only the small syllable graph,
        // leaving dictionary search and learning ranking to candidate work.
        val previous = buffer.dropLast(1)
        val known = cachedRanking(previous)?.firstOrNull()?.let {
            candidateSyllables(previous, it, completeOnly = true)
        }.orEmpty()
        val edges = graph(buffer)
        val readings = arrayOfNulls<String>(buffer.length + 1)
        val costs = DoubleArray(buffer.length + 1) { Double.POSITIVE_INFINITY }
        readings[0] = ""
        costs[0] = 0.0
        val doublePinyin = DoublePinyin.tableFor(CjkConfig.doublePinyin) != null
        for (node in buffer.indices) {
            val prefix = readings[node] ?: continue
            var start = node
            while (start < buffer.length && buffer[start] == '\'') start++
            val preferred = known[start]
            for (edge in edges[node]) {
                if (doublePinyin && edge.abbreviated) continue
                val change = if (preferred == null || preferred == edge.reading) 0.0 else 1.0
                val cost = costs[node] + 1.0 - edge.cost + change + if (edge.abbreviated) 10.0 else 0.0
                if (cost < costs[edge.to]) {
                    costs[edge.to] = cost
                    readings[edge.to] = prefix + edge.reading
                }
            }
        }
        val end = readings.indexOfLast { it != null }
        return readings[end].orEmpty() + CompactReadingBuffer.literal(buffer.substring(end))
    }

    override fun candidatePreview(buffer: String, index: Int): String? {
        val candidate = cachedRanking(buffer)?.getOrNull(index)
        if (showsRawLetters()) return rawLetters(buffer, candidate)
        candidate ?: return null
        return displayCandidate(buffer, candidate)
    }

    private fun displayCandidate(buffer: String, candidate: Candidate): String {
        // In double Pinyin the last unpaired key remains visible until a final
        // key is typed, even when the strip can already suggest the whole word.
        if (DoublePinyin.tableFor(CjkConfig.doublePinyin) != null && candidate.consumed == buffer.length) {
            val tail = CompactReadingBuffer.parts(buffer).lastOrNull()
            if (tail != null && tail.reading == null) {
                val key = DoublePinyin.lastKeyBeforeCaret(tail.raw, tail.raw.length)
                if (key >= 0 && DoublePinyin.syllableAt(tail.raw, key).first == key) {
                    val start = tail.start + key
                    val completed = candidateSyllables(buffer, candidate)[start]
                    if (completed != null) {
                        return candidate.reading.removeSuffix(completed) + CompactPinyin.literal(tail.raw.substring(key))
                    }
                }
            }
        }
        return candidate.reading + CompactReadingBuffer.literal(buffer.substring(candidate.consumed))
    }

    /** Recover the exact syllable boundaries of the displayed candidate, including ambiguous compact keys. */
    internal fun rankedSyllables(buffer: String): Map<Int, String> {
        val candidate = cachedRanking(buffer)?.firstOrNull() ?: return emptyMap()
        return candidateSyllables(buffer, candidate)
    }

    private fun candidateSyllables(buffer: String, candidate: Candidate, completeOnly: Boolean = false): Map<Int, String> {
        val edges = graph(buffer)
        val failed = mutableSetOf<Pair<Int, Int>>()
        val result = mutableMapOf<Int, String>()
        fun match(node: Int, offset: Int): Boolean {
            if (node == candidate.consumed) return offset == candidate.reading.length
            if (node > candidate.consumed || !failed.add(node to offset)) return false
            for (edge in edges[node]) {
                if (candidate.reading.startsWith(edge.reading, offset) && match(edge.to, offset + edge.reading.length)) {
                    var start = node
                    while (start < edge.to && buffer[start] == '\'') start++
                    if (!completeOnly || !edge.abbreviated) result[start] = edge.reading
                    return true
                }
            }
            return false
        }
        match(0, 0)
        return result
    }

    internal fun readingStops(buffer: String): List<Int> = buildList {
        add(0)
        for (part in CompactReadingBuffer.parts(buffer)) {
            if (part.reading == null) addAll((part.start + 1)..part.end) else add(part.end)
        }
    }

    override fun moveReadingIndex(buffer: String, index: Int, delta: Int): Int {
        val stops = readingStops(buffer)
        val current = stops.indexOfLast { it <= index }.coerceAtLeast(0)
        return stops[(current + delta).coerceIn(stops.indices)]
    }

    override fun previewOffset(buffer: String, index: Int): Int {
        val stop = readingStops(buffer).last { it <= index.coerceIn(0, buffer.length) }
        return composeBuffer(buffer.substring(0, stop)).length
    }

    override fun bufferIndex(buffer: String, offset: Int): Int {
        val stop = readingStops(buffer).lastOrNull { previewOffset(buffer, it) <= offset } ?: 0
        if (deletesWholeSyllables()) {
            // A tap inside a locked reading targets that syllable on backspace.
            // Its opaque buffer stays editable only at its boundaries.
            val part = CompactReadingBuffer.parts(buffer).firstOrNull { it.start == stop && it.reading != null }
            if (part != null && offset > previewOffset(buffer, stop) && offset < previewOffset(buffer, part.end)) {
                return part.end
            }
        }
        return stop
    }

    fun unselectReadings(buffer: String): String = CompactReadingBuffer.parts(buffer).joinToString("") { it.raw }
    fun canUndoReading(buffer: String): Boolean = CompactReadingBuffer.parts(buffer).any { it.reading != null }
    fun undoReading(buffer: String): String? {
        val part=CompactReadingBuffer.parts(buffer).lastOrNull { it.reading != null } ?: return null
        return buffer.take(part.start)+part.raw+buffer.substring(part.end)
    }

    private fun deletesWholeSyllables(): Boolean =
        CjkConfig.doublePinyinSyllableDelete && DoublePinyin.tableFor(CjkConfig.doublePinyin) != null

    override fun backspaceBuffer(buffer: String): String =
        if (deletesWholeSyllables()) CompactReadingBuffer.backspaceSyllable(buffer)
        else CompactReadingBuffer.backspace(buffer)

    override fun backspaceReading(buffer: String, caret: Int): Pair<String, Int> {
        if (!deletesWholeSyllables()) return super.backspaceReading(buffer, caret)
        val key = DoublePinyin.lastKeyBeforeCaret(buffer, caret)
        val part = CompactReadingBuffer.parts(buffer).firstOrNull { key in it.start until it.end }
            ?: return super.backspaceReading(buffer, caret)
        val syllable = if (part.reading != null) part.start until part.end else {
            val local = DoublePinyin.syllableAt(part.raw, key - part.start)
            (part.start + local.first)..(part.start + local.last)
        }
        return DoublePinyin.removeSyllable(buffer, syllable)
    }

    override fun readings(buffer: String): List<String> = readings(buffer, null)

    internal fun readings(buffer: String, preferred: Map<Int, String>?): List<String> {
        val parts = CompactReadingBuffer.parts(buffer)
        val next = parts.firstOrNull { it.reading == null && it.raw.any { c -> c != '\'' } }
            ?: return emptyList()
        val start = next.start + next.raw.indexOfFirst { it != '\'' }
        val edges = graph(buffer)[start]
        val choices = if (CjkConfig.doublePinyin == DoublePinyinScheme.OFF) {
            edges.map { it.reading }.distinct()
        } else {
            val dictionary = CjkDictionaries.pinyin
            val weights = edges.associate { it.reading to dictionary.bestFrequency(it.reading, 1) }
            edges.sortedWith(compareBy<CompactPinyin.Edge> { it.abbreviated }
                .thenByDescending { it.cost }
                .thenByDescending { weights.getValue(it.reading) })
                .map { it.reading }.distinct()
        }
        val leading = preferred?.get(start) ?: rankWithoutModel(buffer).firstOrNull()?.let {
            candidateSyllables(buffer, it)[start]
        }
        return if (leading == null || leading !in choices) choices else listOf(leading) + (choices - leading)
    }

    override fun pickReading(buffer: String, reading: String): String? {
        val next = CompactReadingBuffer.parts(buffer).firstOrNull { it.reading == null && it.raw.any { c -> c != '\'' } }
            ?: return null
        val start = next.start + next.raw.indexOfFirst { it != '\'' }
        val edge = graph(buffer)[start].filter { it.reading == reading }.maxByOrNull { it.to } ?: return null
        return buffer.take(start) + CompactReadingBuffer.selected(buffer.substring(start, edge.to), reading) + buffer.substring(edge.to)
    }

    override fun typedReading(buffer: String): String = composeBuffer(buffer).replace("'", "")
    override fun candidates(buffer: String): List<String> = candidates(buffer, candidateStripLimit)
    override fun candidates(buffer: String, limit: Int): List<String> = ranked(buffer).take(limit).map { it.text }
    override fun consumedFor(buffer: String, chosen: String): Int =
        ranked(buffer).firstOrNull { it.text == chosen }?.consumed ?: buffer.length
    override fun consumedForIndex(buffer: String, index: Int): Int =
        ranked(buffer).getOrNull(index)?.consumed ?: buffer.length

    /** Explicit picks stay together while their remaining keys or committed context continue. */
    private class LearningRun(val rest: String,val parts: List<String>,val reading: String,
        val store: CjkUserHistory?, val context: String)
    private var learningRun: LearningRun? = null

    override fun learnChoice(buffer: String, index: Int) {
        val candidate = ranked(buffer).getOrNull(index) ?: return
        learnReadingChoice(buffer, candidate.consumed, candidate.reading, candidate.source, candidate.text)
    }

    /**
     * A correction supplies its own locked readings, even when the engine
     * cannot offer the corrected word independently. Keep any pending tail.
     */
    fun correctedChoiceSpan(buffer: String, shown: String, learn: Boolean = false): Int? {
        val locked = CompactReadingBuffer.parts(buffer).takeWhile { it.reading != null }
        if (locked.isEmpty() || shown.codePointCount(0, shown.length) != locked.size ||
            !shown.codePoints().allMatch { Character.UnicodeScript.of(it) == Character.UnicodeScript.HAN }
        ) return null
        val lastEnd = locked.last().end
        val end = if (buffer.substring(lastEnd).all { it == '\'' }) buffer.length else lastEnd
        if (learn) {
            val reading = locked.joinToString("") { it.reading.orEmpty() }
            val source = CjkDictionaries.pinyin.exact(reading).firstOrNull { HanVariant.localize(it) == shown } ?: shown
            learnReadingChoice(buffer, end, reading, source, shown)
        }
        return end
    }

    internal fun learnReadingChoice(buffer: String, consumed: Int, selectedReading: String, source: String, shown: String) {
        if (!CjkLearning.enabled || selectedReading.isEmpty() || source.isEmpty()) return
        val previous = learningRun?.takeIf {
            it.store === CjkLearning.store && if (it.rest.isNotEmpty()) {
                rawTaps(buffer).startsWith(it.rest)
            } else {
                it.context.isNotEmpty() && it.context == CjkContext.before
            }
        }
        CjkLearning.learn(NAMESPACE, selectedReading, source)
        (previous?.parts?.lastOrNull() ?: contextWord())?.let { CjkLearning.learnPair(NAMESPACE, it, source) }
        val rest = rawTaps(remainderAfterCommit(buffer.substring(consumed.coerceIn(0, buffer.length))))
        val parts=previous?.parts.orEmpty()+source
        val reading=previous?.reading.orEmpty()+selectedReading
        val text=parts.joinToString("")
        val length=text.codePointCount(0,text.length)
        learningRun=if(length<=16)
            LearningRun(rest,parts,reading,CjkLearning.store,CjkContext.hanTail(CjkContext.before + shown)) else null
        if(parts.size>=2) {
            val limit=if(parts.all { it.codePointCount(0,it.length)==1 }) 6 else 16
            if(length<=limit) CjkLearning.learn(NAMESPACE,reading,text)
        }
    }

    private fun rawTaps(buffer: String): String =
        CompactReadingBuffer.parts(buffer).joinToString("") { it.raw }.replace("'", "")

    override val adjustsChoices: Boolean get() = true
    override fun adjustChoice(buffer: String, index: Int, adjustment: CandidateAdjustment) {
        val candidate = ranked(buffer).getOrNull(index) ?: return
        CjkLearning.adjust(NAMESPACE, candidate.reading, candidate.text, candidate.source, adjustment)
    }

    override val predictsFromAnyText: Boolean get() = PinyinComposer.predictsFromAnyText
    override fun predictions(context: String, limit: Int): List<String> = PinyinComposer.predictions(context, limit)
    override fun learnPrediction(context: String, picked: String) = PinyinComposer.learnPrediction(context, picked)

    internal data class Candidate(
        val text: String, val consumed: Int, val reading: String, val source: String, val decoderScore: Double,
    )

    /** Evidence for comparing Rime menus queried with different readings of the same keys. */
    internal fun fullCandidatesForRime(buffer: String): List<Candidate> =
        if (CjkDictionaries.pinyin.isEmpty ||
            !canUndoReading(buffer) && !hasAmbiguousTaps(buffer) && CjkContext.longContext.isEmpty()
        ) emptyList()
        else rankWithoutModel(buffer).filter { it.consumed == buffer.length }

    private fun cachedRanking(buffer: String): List<Candidate>? =
        cache.peek(rankKey(buffer))?.let { PinyinReranker.reorder(this, buffer, it) }

    private fun ranked(buffer: String): List<Candidate> =
        PinyinReranker.reorder(this, buffer, rankWithoutModel(buffer))

    internal fun leaderPersonalPriority(buffer: String, index: Int = 0): Int {
        val candidate = ranked(buffer).getOrNull(index) ?: return 0
        return PinyinReranker.personalPriority(NAMESPACE, candidate.reading, candidate.text, candidate.source)
    }

    internal fun neuralCandidates(
        buffer: String, options: PinyinReranker.Options,
        repairs: List<PinyinCorrection.TapRepair> = emptyList(),
    ): PinyinReranker.Request? {
        val candidates = rankWithoutModel(buffer)
        if (candidates.isEmpty()) return null
        val leader = candidates.first()
        val keepLeader = PinyinReranker.personalPriority(NAMESPACE, leader.reading, leader.text, leader.source) > 0
        val edges = graph(buffer)
        val exact = Lattice.Graph(
            IntArray(edges.size) { it },
            Array(edges.size) { node ->
                edges[node].filter { !it.abbreviated && it.cost == 0.0 }.map { Lattice.Arc(it.to, it.reading) }
            },
        )
        val syllables = leader.text.codePointCount(0, leader.text.length)
        if (!PinyinReranker.hasUniqueReading(exact, leader.reading, syllables)) return null
        val exactReadings = mutableMapOf(leader.reading to true)
        return PinyinReranker.request(
            this, buffer, candidates, options = options,
            alternateReading = { candidates[it].reading != leader.reading },
            decoderScore = { candidates[it].decoderScore },
            keepLeader = keepLeader, repairs = repairs,
        ) { index ->
            val candidate = candidates[index]
            candidate.source.takeIf {
                candidate.consumed == buffer.length &&
                    candidate.text.codePointCount(0, candidate.text.length) == syllables &&
                    (candidate.reading == leader.reading || options.includeAlternateReadings &&
                        exactReadings.getOrPut(candidate.reading) {
                            PinyinReranker.hasUniqueReading(exact, candidate.reading, syllables)
                        }) &&
                    (index == 0 || PinyinReranker.personalPriority(NAMESPACE, candidate.reading, candidate.text, candidate.source) == 0)
            }
        }
    }

    private fun rankWithoutModel(buffer: String): List<Candidate> {
        if (buffer.isEmpty() || buffer.length > MAX_KEYS * 10) return emptyList()
        val parts = CompactReadingBuffer.parts(buffer)
        if (parts.sumOf { it.raw.length } > MAX_KEYS) return emptyList()
        return cache.get(rankKey(buffer)) {
            val doublePinyin = CjkConfig.doublePinyin != DoublePinyinScheme.OFF
            val fullyLocked = parts.all { it.reading != null || it.raw.all { c -> c == '\'' } }
            val stretchLimit = when {
                !doublePinyin -> 4
                parts.any { it.reading != null } -> 16
                else -> 12
            }
            val edges = graph(buffer)
            val graph = Lattice.Graph(
                IntArray(buffer.length + 1) { it },
                Array(edges.size) { node ->
                    edges[node].map { Lattice.Arc(it.to, it.reading, it.cost + if (it.abbreviated) PARTIAL_PENALTY else 0.0, guess=it.cost<0.0) }
                },
            )
            val decoded = Lattice.decode(
                graph,
                CjkDictionaries.pinyin,
                CjkDictionaries.pinyinNgrams,
                Lattice.Opts(
                    maxWordUnits = 16,
                    limit = LOOKUP_LIMIT,
                    maxAmbiguousSpan = Int.MAX_VALUE,
                    coverageOrder = true,
                    hanLevels = true,
                    pronunciationWeight = Lattice.PINYIN_PRONUNCIATION_WEIGHT,
                    // Competing readings share every physical pair. Keep lower-frequency
                    // opening words until later syllables can supply their word-pair evidence.
                    beam = when {
                        !doublePinyin -> 8
                        fullyLocked -> 24
                        else -> 16
                    },
                    pathsPerStretch = stretchLimit,
                    stretchCap = stretchLimit,
                ),
                CjkLearning.userData(NAMESPACE),
                Lattice.UserScope.ALL,
                contextWord(),
                usePinyinContext = true,
            )
            preferLiteralOpeningWord(buffer, edges, decoded)
                .flatMap { c -> HanVariant.traditionalForms(c.text).map { Candidate(it, c.consumed, c.reading, c.text, c.score) } }
                .distinctBy { it.text }
                .let { CjkLearning.rank(NAMESPACE, it, { c -> c.source }, { c -> c.reading }, { c -> c.text }, { c -> c.consumed }) }
        }
    }

    /** A repeated compact key can spell a literal zero-initial syllable such as er. */
    private fun preferLiteralOpeningWord(
        buffer: String,
        edges: Array<List<CompactPinyin.Edge>>,
        decoded: List<Lattice.Cand>,
    ): List<Lattice.Cand> {
        if (buffer.length != 4 || buffer[0] != buffer[1]) return decoded
        val table = DoublePinyin.tableFor(CjkConfig.doublePinyin) ?: return decoded
        val opening = CompactPinyin.letters(buffer[0])
        if (opening.length != 2 || opening.first() !in table.zeroLeads ||
            DoublePinyin.translate(opening, table, PinyinSyllables.valid) != opening ||
            edges[0].none { it.to == 2 && it.reading == opening && it.cost == 0.0 }
        ) return decoded
        val dictionary = CjkDictionaries.pinyin
        val ngrams = CjkDictionaries.pinyinNgrams
        fun isWord(candidate: Lattice.Cand): Boolean = candidate.consumed == buffer.length &&
            candidate.text.codePointCount(0, candidate.text.length) == 2 &&
            (ngrams.isEmpty || ngrams.unigram(candidate.text) > 0) &&
            candidate.text in dictionary.exact(candidate.reading)

        if (decoded.firstOrNull()?.let(::isWord) != false) return decoded
        val directReadings = edges[2].filter { it.to == buffer.length && it.cost == 0.0 }.map { opening + it.reading }
        val index = decoded.indexOfFirst { it.reading in directReadings && isWord(it) }
        if (index <= 0) return decoded
        return listOf(decoded[index]) + decoded.subList(0, index) + decoded.subList(index + 1, decoded.size)
    }

    private fun rankKey(buffer: String): String = CjkContext.rankKey(buffer)

    private fun contextWord(): String? {
        val pairs = CjkLearning.store?.pairsFor(NAMESPACE).orEmpty()
        val ngrams = CjkDictionaries.pinyinNgrams
        return CjkContext.previousWord(CjkContext.before) { it in pairs || ngrams.unigram(it) > 0 }
    }

    internal fun graph(buffer: String): Array<List<CompactPinyin.Edge>> = graphCache.get(buffer) {
        val table = DoublePinyin.tableFor(CjkConfig.doublePinyin)
        CompactReadingBuffer.graph(buffer) { raw ->
            if (table == null) CompactPinyin.graph(raw, PinyinSyllables.valid, CjkConfig.jianpin)
            else CompactPinyin.doubleGraph(raw, table, PinyinSyllables.valid, completeTail = true)
        }
    }

    private val graphCache = RankCache<Array<List<CompactPinyin.Edge>>>()
    internal val candidateStripLimit: Int
        get() = if (CjkConfig.doublePinyin == DoublePinyinScheme.OFF) 12 else 32
    private const val NAMESPACE = "pinyin"
    private const val LOOKUP_LIMIT = 128
    private const val MAX_KEYS = 128
    private val PARTIAL_PENALTY = ln(0.15)
    private val cache = RankCache<List<Candidate>>()
}
