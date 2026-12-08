package com.wasimaster.wmkeyboard.core.input.composer

import kotlin.math.abs
import kotlin.math.ln

/** Raw offsets are kept separate from displayed spellings, including Compact's locked readings. */
object PinyinCorrection {
    data class Option(val reading: String, val replacement: String, val cost: Double)
    data class Slot(val start: Int, val end: Int, val reading: String, val options: List<Option>, val locked: Boolean, val full: Boolean, val complete: Boolean = true) {
        fun replaceIn(buffer: String, option: Option): String {
            val left = if (full && start > 0 && buffer[start-1] != '\'') "'" else ""
            val right = if (full && end < buffer.length && buffer[end] != '\'') "'" else ""
            return buffer.replaceRange(start, end, left + option.replacement + right)
        }
    }
    data class Word(
        val text: String, val slot: Int, val option: Option, val score: Double,
        val next: ReadingChoice? = null,
    ) {
        fun replaceIn(buffer: String, slots: List<Slot>): String {
            val tail = next?.let { slots[it.slot].replaceIn(buffer, it.option) } ?: buffer
            return slots[slot].replaceIn(tail, option)
        }
    }

    const val MAX_WORD_COST = 6.0

    private val runs = Regex("[^']+")

    private data class Scheme(val table: DoublePinyin.Table, val valid: Set<String>, val codes: Map<String, List<String>>)
    @Volatile private var cachedScheme: Scheme? = null

    internal fun spellings(table: DoublePinyin.Table, valid: Set<String>): Map<String, List<String>> {
        cachedScheme?.let { if (it.table === table && it.valid === valid) return it.codes }
        val firstKeys = table.initials.keys + table.zeroLeads + table.codes.keys.map { it.first() }
        val codes = firstKeys.flatMap { DoublePinyin.firstKeyCodes(it, table, valid).entries }
            .groupBy({ it.value }, { it.key })
        cachedScheme = Scheme(table, valid, codes)
        return codes
    }

    fun slots(
        buffer: String,
        table: DoublePinyin.Table?,
        compact: Boolean,
        allOptions: Boolean = true,
        maxCost: Double = MAX_WORD_COST,
        compactSyllables: Map<Int, String>? = null,
        keyCost: (Int, String, Char) -> Double,
    ): List<Slot> {
        if (!compact && buffer.any { c ->
                c != '\'' && c.lowercaseChar() !in 'a'..'z' && table?.finals?.containsKey(c) != true &&
                    table?.codes?.keys?.any { c in it } != true
            }) return emptyList()
        val valid = PinyinSyllables.valid
        if (valid.isEmpty() || buffer.isEmpty() || '`' in buffer) return emptyList()
        val spellings = table?.let { spellings(it, valid) }
        val ranked = if (compact) compactSyllables ?: CompactPinyinComposer.rankedSyllables(buffer) else emptyMap()
        val result = mutableListOf<Slot>()
        fun add(start: Int, end: Int, raw: String, reading: String, locked: Boolean, complete: Boolean = true) {
            val groups = raw.map { if (compact) CompactPinyin.letters(it) else it.lowercaseChar().toString() }
            val fuzzy = PinyinFuzzy.costed(reading, valid).toMap()
            val compactFuzzy = if (compact && table != null && complete && !locked && CjkConfig.fuzzyPinyin) {
                CompactPinyin.doubleGraph(raw, table, valid)[0]
                    .filter { it.cost < 0.0 }.associate { it.reading to -it.cost }
            } else emptyMap()
            val soundAlikes = if (table != null && complete && !locked) {
                PinyinFuzzy.expand(reading, valid, CjkConfig.fuzzyPinyinPairs)
            } else emptySet()
            val costs = Array(groups.size) { i -> DoubleArray(26) { letter ->
                keyCost(start + i, groups[i], 'a' + letter)
            } }
            fun distance(code: String): Double {
                if (table != null && groups.size == 2 && code.length == 2 && code[0] in groups[1] && code[1] in groups[0] &&
                    (code[0] !in groups[0] || code[1] !in groups[1])
                ) return 2.5
                var cost = abs(code.length - groups.size) * 4.0
                for (i in 0 until minOf(code.length, costs.size)) {
                    cost += costs[i].getOrElse(code[i] - 'a') { keyCost(start + i, groups[i], code[i]) }
                }
                return cost
            }
            val options = if (locked && !allOptions) emptyList() else valid.mapNotNull { syllable ->
                val code = if (table == null) syllable else
                    spellings?.get(syllable)?.minByOrNull(::distance) ?: return@mapNotNull null
                val geometry = distance(code)
                val soundCost = when {
                    syllable in compactFuzzy -> compactFuzzy.getValue(syllable)
                    syllable in fuzzy -> -fuzzy.getValue(syllable)
                    syllable in soundAlikes -> 4.0
                    else -> Double.POSITIVE_INFINITY
                }
                val cost = if (syllable == reading) 0.0 else minOf(geometry, soundCost)
                if (!allOptions && cost > maxCost) return@mapNotNull null
                val replacement = if (compact) {
                    CompactReadingBuffer.selected(if (syllable == reading && complete) raw else code, syllable)
                } else code
                Option(syllable, replacement, cost)
            }.sortedWith(compareBy<Option> { it.cost }.thenBy { it.reading })
            result += Slot(start, end, reading, options, locked, full = table == null && !compact, complete = complete)
        }
        for (part in CompactReadingBuffer.parts(buffer)) {
            if (part.reading != null) {
                add(part.start, part.end, part.raw, part.reading, true)
                continue
            }
            for (run in runs.findAll(part.raw)) {
                val raw = run.value
                var at = part.start + run.range.first
                if (table != null) {
                    for (pair in raw.chunked(2).takeWhile { it.length == 2 }) {
                        val readings = CompactPinyin.letters(pair[0]).flatMap { a ->
                            CompactPinyin.letters(pair[1]).map { b -> DoublePinyin.translate("$a$b", table, valid) }
                        }
                        add(at, at + 2, pair, ranked[at] ?: readings.firstOrNull { it in valid } ?: readings.first(), false)
                        at += 2
                    }
                    if (allOptions && raw.length % 2 != 0) {
                        val first = raw.takeLast(1)
                        add(at, at + 1, first, CompactPinyin.letters(first[0]).first().toString(),
                            locked = false, complete = false)
                    }
                } else if (compact) {
                    val graph = CompactPinyin.graph(raw, valid, CjkConfig.jianpin)
                    var offset = 0
                    while (offset < raw.length) {
                        val edges = graph[offset]
                        val edge = edges.firstOrNull { it.reading == ranked[at + offset] }
                            ?: edges.filterNot { it.abbreviated }.maxByOrNull { it.to }
                            ?: edges.firstOrNull()
                            ?: break
                        add(at + offset, at + edge.to, raw.substring(offset, edge.to), edge.reading,
                            locked = false, complete = !edge.abbreviated)
                        offset = edge.to
                    }
                    if (offset < raw.length && allOptions) {
                        val tail = raw.substring(offset)
                        add(at + offset, at + raw.length, tail, CompactPinyin.literal(tail),
                            locked = false, complete = false)
                    }
                } else if (raw.all { it.isLetter() }) {
                    val end = at + raw.length
                    for (seg in PinyinSyllables.segment(raw)) {
                        add(at, at + seg.inputLen, seg.syllable, seg.syllable, false)
                        at += seg.inputLen
                    }
                    if (at < end) {
                        val tail = buffer.substring(at, end)
                        add(at, end, tail, tail, false)
                    }
                }
            }
        }
        return result
    }

    fun coversBuffer(buffer: String, slots: List<Slot>): Boolean {
        var end = 0
        for (slot in slots) {
            if (!slot.complete || buffer.substring(end, slot.start).any { it != '\'' }) return false
            end = slot.end
        }
        return slots.isNotEmpty() && buffer.substring(end).all { it == '\'' }
    }

    data class TapRepair(
        val text: String,
        val buffer: String,
        val scoreMargin: Double,
        val cost: Double = Double.POSITIVE_INFINITY,
        val complete: Boolean = true,
        val wholeWord: Boolean = false,
    ) {
        val hasStrongEvidence: Boolean get() = scoreMargin >= 1.25
    }

    data class TapRepairs(val choices: List<TapRepair>, val automatic: TapRepair?)

    private data class TapArc(val to: Int, val reading: String, val code: String, val cost: Double)

    data class TapSpelling(val buffer: String, val syllables: Int, val cost: Double)

    /** Bounded complete spellings for a scheme whose dictionary can only be queried by input. */
    fun tapSpellings(
        buffer: String, table: DoublePinyin.Table?, compact: Boolean, keyCost: (Int, String, Char) -> Double,
    ): List<TapSpelling> {
        val arcs = tapGraph(buffer, table, compact, keyCost) ?: return emptyList()
        val paths = Array(arcs.size) { mutableListOf<TapSpelling>() }
        paths[0] += TapSpelling("", 0, 0.0)
        for (node in 0 until arcs.lastIndex) {
            for (path in paths[node].sortedBy { it.cost }.take(6)) {
                for (arc in arcs[node]) {
                    val code = if (compact) CompactReadingBuffer.selected(arc.code, arc.reading) else arc.code
                    val separator = if (compact || path.buffer.isEmpty()) "" else "'"
                    paths[arc.to] += TapSpelling(path.buffer + separator + code, path.syllables + 1, path.cost + arc.cost)
                }
            }
        }
        return paths.last().asSequence().filter { it.cost > 0.0 && it.syllables >= 2 }
            .sortedBy { it.cost }.distinctBy { it.buffer }.take(4).toList()
    }

    /** Decode complete readings with at most one substitution or adjacent transposition. */
    fun tapRepairs(
        buffer: String,
        table: DoublePinyin.Table?,
        compact: Boolean,
        dictionary: ConversionDictionary,
        ngrams: CjkNgrams,
        context: String?,
        keyCost: (Int, String, Char) -> Double,
    ): TapRepairs? {
        if (dictionary.isEmpty) return null
        val oddTail = table != null && buffer.length >= 5 && runs.findAll(buffer).lastOrNull()?.let {
            it.range.last == buffer.lastIndex && it.value.length % 2 == 1
        } == true
        val targetBuffer = if (oddTail) buffer.dropLast(1) else buffer
        val tailSuffix = if (oddTail) buffer.takeLast(1) else ""
        val arcs = tapGraph(targetBuffer, table, compact, keyCost) ?: return null
        val end = targetBuffer.length
        val finish = arcs.lastIndex
        val graph = Lattice.Graph(IntArray(arcs.size) { it / 2 }, Array(arcs.size) { node ->
            arcs[node].map { arc ->
                Lattice.Arc(arc.to, arc.reading, -arc.cost * 0.75, correction = arc.cost > 0.0)
            }
        })
        val ranked = Lattice.decode(
            graph, dictionary, ngrams,
            Lattice.Opts(maxWordUnits = 16, limit = 12, beam = 12, coverageOrder = true, hanLevels = true,
                pathsPerStretch = 6, correctionMargin = ln(15.0),
                pronunciationWeight = if (compact) Lattice.PINYIN_PRONUNCIATION_WEIGHT else 0.0),
            CjkLearning.userData("pinyin"), Lattice.UserScope.ALL, context,
        ).takeWhile { it.consumed == end }
        val clean = ranked.firstOrNull { !it.corrected }
        val cleanScore = clean?.score ?: Double.NEGATIVE_INFINITY
        val choices = mutableListOf<TapRepair>()
        var automatic: TapRepair? = null
        for (candidate in ranked) {
            if (!candidate.corrected || choices.size == 3) continue
            val length = candidate.text.codePointCount(0, candidate.text.length)
            if (length < 2) continue
            if (length == 2 && candidate.text !in dictionary.exact(candidate.reading)) continue
            val path = repairPath(arcs, finish, candidate.reading, length) ?: continue
            val repaired = path.first { it.cost > 0.0 }
            val replacement = (if (compact) path.joinToString("") { CompactReadingBuffer.selected(it.code, it.reading) }
                else path.joinToString("'") { it.code }) + tailSuffix
            val text = HanVariant.localize(candidate.text)
            if (choices.any { it.text == text }) continue
            val wholeWord = candidate.text in dictionary.exact(candidate.reading)
            val cleanWholeWord = clean != null && clean.text in dictionary.exact(clean.reading)
            val choice = TapRepair(text, replacement, candidate.score - cleanScore, repaired.cost,
                complete = !oddTail, wholeWord = wholeWord)
            val comparable = clean == null || clean.text.codePointCount(0, clean.text.length) == length
            val closeTap = repaired.cost <= 1.25
            val frequent = ngrams.unigram(candidate.text) > 0 ||
                dictionary.rowsFor(candidate.reading).any {
                    dictionary.frequency(it) >= 100 && dictionary.word(it) == candidate.text
                }
            val threshold = if (cleanWholeWord) 3.4 else if (closeTap) 1.5 else 2.0
            val strongWord = wholeWord && frequent && (clean != null || closeTap) &&
                choice.scoreMargin >= threshold
            val strongPhrase = length >= 3 && repaired.to != finish && choice.scoreMargin >= 2.8 &&
                !cleanWholeWord && (!ngrams.isEmpty || clean == null && wholeWord)
            if (choices.isEmpty() && choice.complete && comparable && (strongWord || strongPhrase)) automatic = choice
            choices += choice
        }
        return if (choices.isEmpty()) null else TapRepairs(choices, automatic)
    }

    private fun tapGraph(
        buffer: String,
        table: DoublePinyin.Table?,
        compact: Boolean,
        keyCost: (Int, String, Char) -> Double,
    ): Array<List<TapArc>>? {
        if (buffer.length !in 3..48 || CompactReadingBuffer.parts(buffer).any { it.reading != null }) return null
        if (table != null && runs.findAll(buffer).any { it.value.length % 2 != 0 }) return null
        val valid = PinyinSyllables.valid
        if (valid.isEmpty()) return null
        val codes = if (table == null) valid.associateWith { listOf(it) } else spellings(table, valid)
        val alphabet = codes.values.flatten().flatMap { it.toList() }.toSet()
        val keys = buffer.map { if (compact) CompactPinyin.letters(it) else it.lowercaseChar().toString() }
        val costAt = keys.mapIndexed { index, group ->
            alphabet.associateWith { letter ->
                if (letter in group) 0.0 else keyCost(index, group, letter).takeIf { it > 0.0 && it <= MAX_WORD_COST }
                    ?: Double.POSITIVE_INFINITY
            }
        }
        val end = buffer.length
        val lastKey = buffer.indexOfLast { it != '\'' } + 1
        val finish = end * 2 + 1
        val arcs = Array(finish + 1) { emptyList<TapArc>() }
        val reachable = BooleanArray(arcs.size).apply { this[0] = true }
        for (position in 0 until end) {
            if (!reachable[position * 2] && !reachable[position * 2 + 1]) continue
            var start = position
            while (start < lastKey && buffer[start] == '\'') start++
            if (start >= lastKey) continue
            val options = mutableMapOf<Triple<Int, String, Boolean>, TapArc>()
            for ((reading, spellings) in codes) for (code in spellings) {
                val to = start + code.length
                if (code.isEmpty() || to > lastKey || (start until to).any { buffer[it] == '\'' }) continue
                var cost = 0.0
                var offset = 0
                while (offset < code.length) {
                    val next = costAt[start + offset].getValue(code[offset])
                    if (cost == 0.0 && next > 0.0 && offset + 1 < code.length &&
                        code[offset] in keys[start + offset + 1] && code[offset + 1] in keys[start + offset] &&
                        code[offset + 1] !in keys[start + offset + 1]
                    ) {
                        cost = 2.5
                        offset += 2
                        continue
                    }
                    if (!next.isFinite() || (next > 0.0 && cost > 0.0)) {
                        cost = Double.POSITIVE_INFINITY
                        break
                    }
                    cost += next
                    offset++
                }
                if (!cost.isFinite()) continue
                val target = if (to == lastKey) end else to
                val key = Triple(target, reading, cost > 0.0)
                if (options[key]?.cost?.let { it <= cost } != true) options[key] = TapArc(target, reading, code, cost)
            }
            for (used in 0..1) {
                val node = position * 2 + used
                if (!reachable[node]) continue
                arcs[node] = options.values.mapNotNull { arc ->
                    val changed = arc.cost > 0.0
                    if (used == 1 && changed) return@mapNotNull null
                    val target = if (arc.to == end) finish else arc.to * 2 + if (changed) 1 else used
                    reachable[target] = true
                    arc.copy(to = target)
                }
            }
        }
        if (!reachable[finish] || arcs.none { row -> row.any { it.cost > 0.0 } }) return null
        return arcs
    }

    private fun repairPath(arcs: Array<List<TapArc>>, finish: Int, reading: String, length: Int): List<TapArc>? {
        val path = ArrayList<TapArc>(length)
        val visited = HashSet<Triple<Int, Int, Int>>()
        fun walk(node: Int, offset: Int): Boolean {
            if (node == finish) return offset == reading.length && path.size == length && path.any { it.cost > 0.0 }
            if (path.size >= length || !visited.add(Triple(node, offset, path.size))) return false
            for (arc in arcs[node]) {
                if (!reading.startsWith(arc.reading, offset)) continue
                path += arc
                if (walk(arc.to, offset + arc.reading.length)) return true
                path.removeAt(path.lastIndex)
            }
            return false
        }
        return path.takeIf { walk(0, 0) }
    }

    data class ReadingChoice(val slot: Int, val option: Option)

    /** Suggest plausible substitutes, using phrase and syllable frequencies as bounded evidence. */
    fun readingChoices(
        slots: List<Slot>,
        dictionary: ConversionDictionary,
        words: List<Word>,
        caret: Int,
        preferExact: Boolean = false,
    ): List<ReadingChoice> {
        val wordEvidence = buildMap {
            for (word in words) {
                val choices = listOfNotNull(ReadingChoice(word.slot, word.option), word.next)
                for ((slot, option) in choices) {
                    val key = slot to option.reading
                    put(key, maxOf(get(key) ?: 0.0, word.score + option.cost))
                }
            }
        }
        val syllableEvidence = mutableMapOf<String, Double>()
        return slots.flatMapIndexed { index, slot ->
            if (caret >= 0 && caret !in slot.start until slot.end) return@flatMapIndexed emptyList()
            slot.options.asSequence().filter { (!slot.complete || it.reading != slot.reading) && it.cost <= 8.0 }
                .map { option ->
                    val syllable = syllableEvidence.getOrPut(option.reading) {
                        (ln(1.0 + dictionary.bestFrequency(option.reading, 1)) * 0.07).coerceAtMost(0.8)
                    }
                    val phrase = wordEvidence[index to option.reading] ?: 0.0
                    val score = syllable + (phrase * 0.22).coerceIn(0.0, 2.5) - option.cost
                    ReadingChoice(index, option) to score
                }
                .filter { (_, score) -> score >= -5.0 }
                .toList()
        }.sortedWith(compareByDescending<Pair<ReadingChoice, Double>> { preferExact && it.first.option.cost == 0.0 }
            .thenByDescending { it.second }).map { it.first }
    }

    /** Whole dictionary words only. Compare nearby substitutions across positions before taking the limit. */
    fun words(
        buffer: String,
        slots: List<Slot>,
        dictionary: ConversionDictionary,
        context: String? = null,
        maxCost: Double = MAX_WORD_COST,
        doublePinyin: Boolean = false,
    ): List<Word> {
        if (slots.size !in 1..16 || dictionary.isEmpty) return emptyList()
        if (!coversBuffer(buffer, slots)) return emptyList()
        val results = mutableListOf<Word>()
        val options = slots.map { slot ->
            if (slot.locked) emptyList() else slot.options.filter { it.reading != slot.reading && it.cost <= maxCost }
                .take(if (doublePinyin) 24 else 12)
        }
        fun search(index: Int, prefix: String, rows: IntRange, cost: Double, first: ReadingChoice?, second: ReadingChoice?) {
            if (index == slots.size) {
                // A different reading of the same physical keys belongs to the normal ranking.
                if (first == null || cost <= 0.0) return
                for (row in dictionary.rowsFor(prefix).take(3)) {
                    val word = dictionary.word(row)
                    if (word.codePointCount(0, word.length) != slots.size) continue
                    val frequency = ln(1.0 + dictionary.frequency(row))
                    val bigram = context?.let { CjkDictionaries.pinyinNgrams.bigram(it, word) } ?: 0
                    val score = frequency + 0.5 * ln(1.0 + bigram) - cost
                    results += Word(HanVariant.localize(word), first.slot, first.option, score, second)
                }
                return
            }
            val exact = prefix + slots[index].reading
            val exactRows = dictionary.prefixRange(exact, rows)
            if (!exactRows.isEmpty()) search(index + 1, exact, exactRows, cost, first, second)
            if (second != null || (first != null && !doublePinyin)) return
            for (option in options[index]) {
                val total = cost + option.cost
                val limit = if (first == null) maxCost else maxCost * 1.4
                if (total > limit) continue
                val corrected = prefix + option.reading
                val correctedRows = dictionary.prefixRange(corrected, rows)
                if (correctedRows.isEmpty()) continue
                val choice = ReadingChoice(index, option)
                search(index + 1, corrected, correctedRows, total, first ?: choice, choice.takeIf { first != null })
            }
        }
        search(0, "", 0 until dictionary.size, 0.0, null, null)
        return results.sortedByDescending { it.score }.distinctBy { it.text }
    }
}
