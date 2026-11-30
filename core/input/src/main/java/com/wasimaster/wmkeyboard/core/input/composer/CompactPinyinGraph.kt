package com.wasimaster.wmkeyboard.core.input.composer

import kotlin.math.ln

/**
 * A [CompactPinyin] buffer as everything it could spell: the graph
 * [CompactPinyinComposer] hands to [Lattice].
 *
 * Letters are never multiplied out. A key of two letters makes a buffer of ten
 * presses a thousand spellings, and the number doubles with each press. Only
 * about 410 of the strings those letters can make are syllables, so the walk
 * goes the other way: from each position, down the inventory ([Letters]), as
 * far as the keys allow. What comes out of one position is bounded by the
 * inventory however long the buffer is, and the decoder, which prunes a
 * reading no word starts with, does the choosing between them.
 *
 * Which splits are worth decoding is [PinyinGraph]'s question, with one
 * difference. The rule there is as few bare initials as the buffer allows, and
 * then as few syllables. The second half is wrong here. On exact letters a
 * split with one more syllable is nearly always a misreading, but two letters
 * to a key make many short stretches read as one unlikely long syllable, and
 * the rule would drop the two common ones that were meant. So a split may have
 * [EXTRA_SYLLABLES] more than the shortest one.
 */
internal object CompactPinyinGraph {

    /** One way to read a stretch of the buffer. */
    class Step(
        val from: Int,
        /** Past the boundaries in front of it, which are part of its span. */
        val start: Int,
        val to: Int,
        val reading: String,
        /** What its presses are shown as: the letters behind them, or the syllable two Double Pinyin keys spell. */
        val shown: String,
        val penalty: Double = 0.0,
        /** A Fuzzy Pinyin variant of what the keys spell. */
        val guess: Boolean = false,
        /** Only the start of [reading] was pressed. */
        val partial: Boolean = false,
    )

    /** Per position, the steps leaving it, and the last position any reading gets to. */
    class Built(val steps: Array<List<Step>>, val end: Int) {

        fun lattice(): Lattice.Graph = Lattice.Graph(
            IntArray(end + 1) { it },
            Array(end + 1) { i -> if (i == end) emptyList() else steps[i].map { Lattice.Arc(it.to, it.reading, it.penalty, guess = it.guess) } },
        )

        /**
         * The steps that read the first [consumed] presses as [reading], or
         * null when none do. Where the same letters split two ways (`xian`, and
         * `xi` + `an`), the split into [syllables] is the one that was meant.
         */
        fun path(reading: String, consumed: Int, syllables: Int): List<Step>? =
            walk(reading, consumed, syllables) ?: walk(reading, consumed, null)

        private fun walk(reading: String, consumed: Int, syllables: Int?): List<Step>? {
            val found = ArrayList<Step>()
            val failed = HashSet<Triple<Int, Int, Int>>()
            fun go(at: Int, read: Int): Boolean {
                if (at == consumed && read == reading.length) return syllables == null || found.size == syllables
                if (at >= consumed || at >= end) return false
                if (syllables != null && found.size >= syllables) return false
                if (Triple(at, read, if (syllables == null) 0 else found.size) in failed) return false
                for (step in steps[at]) {
                    if (step.to > consumed || !reading.startsWith(step.reading, read)) continue
                    found.add(step)
                    if (go(step.to, read + step.reading.length)) return true
                    found.removeAt(found.lastIndex)
                }
                failed.add(Triple(at, read, if (syllables == null) 0 else found.size))
                return false
            }
            return if (go(0, 0)) found else null
        }
    }

    /** What a press costs each time it is read some way other than as typed; [PinyinComposer]'s numbers. */
    private val FUZZY_PENALTY = ln(0.15)
    private val PARTIAL_PENALTY = ln(0.15)
    private val ALIAS_PENALTY = ln(0.6)
    private const val FUZZY_VARIANTS = 2

    /** Longest real toneless pinyin syllable (`zhuang`). */
    private const val MAX_SYLLABLE = 6

    /**
     * The presses a reading is decoded from at most. Nobody types twenty
     * syllables without committing any, and the rest of a longer buffer is
     * read once the front of it has gone.
     */
    const val MAX_KEYS = 72

    /**
     * How many more syllables than the shortest split a split may have; see
     * the class notes. On the pack's common four-syllable words, one puts the
     * word first 99.7% of the time against 97.7% for none. Two read whole
     * clauses no better than one.
     */
    private const val EXTRA_SYLLABLES = 1

    /**
     * The longest buffer also read as one initial to a key, whatever else it
     * spells: a word's length, as initials are how a word is abbreviated.
     *
     * The rule of as few initials as possible is made for exact letters, where
     * a vowel says a syllable was typed. Here half the keys hold a vowel, so
     * `zgrm` is z + ge + m before it is 中国人民, and the rule alone kept the
     * abbreviation from the decoder. With this, the first twelve candidates
     * have the word for 97% of common four-character ones instead of 50%, and
     * whole clauses read exactly as they did without it.
     */
    private const val INITIALS_ONLY = 6

    /**
     * Most bare initials read at once. An initial is up to a hundred syllables
     * on these keys, so each one costs as much as a spelled word, and nobody
     * abbreviates this far without picking. The rest waits like the presses
     * past [MAX_KEYS].
     */
    private const val MAX_INITIALS = 8

    private const val INF = Int.MAX_VALUE / 2

    /** What a bare initial costs against a syllable; see [PinyinGraph]. */
    private const val INITIAL = 1 shl 16

    /** The inventory as a tree of letters, each node holding the syllable its letters spell, if they do. */
    private class Letters {
        val next = arrayOfNulls<Letters>(26)
        var syllable: String? = null
    }

    /** The tree and the inventory it was built from. */
    @Volatile
    private var lettersCache: Pair<Set<String>, Letters>? = null

    private fun lettersOf(valid: Set<String>): Letters {
        lettersCache?.let { if (it.first === valid) return it.second }
        val root = Letters()
        // Other spellings of a syllable go in too, unless they are one already.
        for ((spelling, syllable) in PinyinSpellings.of(valid).aliases.entries + valid.associateWith { it }.entries) {
            if (spelling.isEmpty() || spelling.any { it !in 'a'..'z' }) continue
            var at = root
            for (c in spelling) at = at.next[c - 'a'] ?: Letters().also { at.next[c - 'a'] = it }
            at.syllable = syllable
        }
        lettersCache = valid to root
        return root
    }

    /**
     * The graph for [buffer] over [valid], null when nothing in it reads.
     * [table] is the Double Pinyin scheme to read pairs of keys with, or null
     * for full pinyin, the only one [jianpin]'s initials apply to.
     */
    fun build(
        buffer: String,
        valid: Set<String>,
        jianpin: Jianpin.Index?,
        table: DoublePinyin.Table?,
        fuzzy: (String) -> Set<String>,
    ): Built? {
        if (buffer.isEmpty() || valid.isEmpty()) return null
        val keys = buffer.take(MAX_KEYS).lowercase()
        return if (table != null) pairs(keys, valid, table, fuzzy) else spelled(keys, valid, jianpin, fuzzy)
    }

    /** [reading] as a step, followed by its fuzzy variants. */
    private fun MutableList<Step>.addWithVariants(step: Step, fuzzy: (String) -> Set<String>) {
        add(step)
        for (variant in fuzzy(step.reading).filter { it != step.reading }.take(FUZZY_VARIANTS)) {
            add(Step(step.from, step.start, step.to, variant, step.shown, step.penalty + FUZZY_PENALTY, guess = true))
        }
    }

    /** One arc for each reading between the same two positions, the cheapest. */
    private fun distinct(steps: List<Step>): List<Step> {
        if (steps.size < 2) return steps
        val best = LinkedHashMap<Pair<Int, String>, Step>()
        for (step in steps) {
            val key = step.to to step.reading
            val known = best[key]
            if (known == null || step.penalty > known.penalty) best[key] = step
        }
        return best.values.toList()
    }

    /** A syllable the presses from [start] to [to] spell, and the letter of each press that spells it. */
    class Choice(val start: Int, val to: Int, val syllable: String, val keys: String)

    /** Every whole syllable [buffer] could be read as from [from], for the user to pick one. */
    fun choices(buffer: String, from: Int, valid: Set<String>, table: DoublePinyin.Table?): List<Choice> {
        val start = skip(buffer, from)
        if (start >= buffer.length || valid.isEmpty()) return emptyList()
        if (table == null) {
            return spansFrom(buffer, start, IntArray(buffer.length + 1), lettersOf(valid), null)
                .filter { it.syllable == it.spelling }
                .map { Choice(start, it.to, it.spelling, it.spelling) }
        }
        val second = skip(buffer, start + 1)
        if (second >= buffer.length) return emptyList()
        val codes = DoublePinyin.codesOf(table, valid)
        return CompactPinyin.letters(buffer[start]).flatMap { a ->
            CompactPinyin.letters(buffer[second]).mapNotNull { b ->
                codes["$a$b"]?.let { Choice(start, second + 1, it, "$a$b") }
            }
        }
    }

    /** First position at or after [from] that is not a boundary. */
    fun skip(keys: String, from: Int): Int {
        var at = from
        while (at < keys.length && keys[at] == '\'') at++
        return at
    }

    // ---- Double Pinyin ----

    /**
     * Every syllable is two presses, so the positions are fixed and each pair
     * reads as whatever [table] makes of any of its letters. A key the board
     * does not have (a scheme may put a final on one) can be no press here, so
     * a syllable only it can type is left out and nothing else changes.
     */
    private fun pairs(keys: String, valid: Set<String>, table: DoublePinyin.Table, fuzzy: (String) -> Set<String>): Built? {
        val steps = Array<List<Step>>(keys.length + 1) { emptyList() }
        val codes = DoublePinyin.codesOf(table, valid)
        var at = 0
        while (true) {
            val first = skip(keys, at)
            val second = if (first < keys.length) skip(keys, first + 1) else keys.length
            if (second >= keys.length) break
            val found = ArrayList<Step>()
            for (a in CompactPinyin.letters(keys[first])) {
                for (b in CompactPinyin.letters(keys[second])) {
                    val syllable = codes["$a$b"] ?: continue
                    val step = Step(at, first, second + 1, syllable, syllable)
                    if (CompactPinyin.isPicked(keys[first])) found.add(step) else found.addWithVariants(step, fuzzy)
                }
            }
            if (found.isEmpty()) break
            steps[at] = distinct(found)
            at = second + 1
        }
        if (at > 0) return Built(steps, at)
        return firstKey(keys, codes)
    }

    /** The syllables a lone key starts, by the keys that type them, so the strip is not empty until the second. */
    private fun firstKey(keys: String, codes: Map<String, String>): Built? {
        val first = skip(keys, 0)
        if (first != keys.length - 1) return null
        val letters = CompactPinyin.letters(keys[first])
        val found = codes.entries.filter { it.key[0] in letters }
            .map { Step(0, first, keys.length, it.value, it.key.take(1), PARTIAL_PENALTY, partial = true) }
        if (found.isEmpty()) return null
        return Built(Array(keys.length + 1) { if (it == 0) distinct(found) else emptyList() }, keys.length)
    }

    // ---- full pinyin ----

    /** A stretch that could be one unit: a syllable, or a bare initial. */
    private class Span(
        val from: Int,
        val start: Int,
        val to: Int,
        val spelling: String,
        val syllable: String?,
        /** Picked by the user, so it is read as nothing else. */
        val picked: Boolean = false,
    ) {
        val cost: Int get() = if (syllable != null) 1 else INITIAL + 1
    }

    private fun spelled(
        keys: String,
        valid: Set<String>,
        jianpin: Jianpin.Index?,
        fuzzy: (String) -> Set<String>,
    ): Built? {
        val n = keys.length
        val locked = locks(keys, valid)
        val root = lettersOf(valid)
        val from = Array(n + 1) { i -> spansFrom(keys, i, locked, root, jianpin) }

        val best = IntArray(n + 1) { INF }
        best[0] = 0
        for (i in 0 until n) {
            if (best[i] == INF) continue
            for (span in from[i]) best[span.to] = minOf(best[span.to], best[i] + span.cost)
        }
        var end = n
        while (end > 0 && (best[end] == INF || best[end] / INITIAL > MAX_INITIALS)) end--
        val steps = Array(n + 1) { ArrayList<Step>() }
        val boundaries = LinkedHashSet<Int>()
        if (end > 0) {
            val toEnd = IntArray(end + 1) { INF }
            toEnd[end] = 0
            for (i in end - 1 downTo 0) {
                for (span in from[i]) {
                    if (span.to <= end && toEnd[span.to] < INF) toEnd[i] = minOf(toEnd[i], span.cost + toEnd[span.to])
                }
            }
            // The initials of two splits are compared before their syllables.
            val most = toEnd[0] + EXTRA_SYLLABLES
            val initials = if (end == n && n <= INITIALS_ONLY) initialsOnly(from) else emptySet()
            val kept = (0 until end).flatMap { i ->
                from[i].filter { span ->
                    span in initials ||
                        best[i] < INF && span.to <= end && toEnd[span.to] < INF && best[i] + span.cost + toEnd[span.to] <= most
                }
            }
            for (span in kept) {
                boundaries.add(span.from)
                if (span.syllable != null) {
                    val penalty = if (span.syllable == span.spelling) 0.0 else ALIAS_PENALTY
                    val step = Step(span.from, span.start, span.to, span.syllable, span.spelling, penalty)
                    if (span.picked) steps[span.from].add(step) else steps[span.from].addWithVariants(step, fuzzy)
                }
                if (span.picked || span.to - span.start > 1) continue
                for (syllable in jianpin?.expansions?.get(span.spelling).orEmpty()) {
                    if (syllable == span.syllable) continue
                    steps[span.from].add(
                        Step(span.from, span.start, span.to, syllable, span.spelling, PARTIAL_PENALTY, partial = true),
                    )
                }
            }
            if (jianpin != null) addDigraphs(kept, jianpin, steps)
        }
        boundaries.add(end)
        val completed = addCompletions(keys, boundaries, locked, valid, steps)
        val last = if (completed) n else end
        if (last == 0) return firstKey(keys, valid.associateWith { it })
        return Built(Array(n + 1) { distinct(steps[it]) }, last)
    }

    /**
     * Where each picked syllable ends, by where it starts, and -1 inside one:
     * nothing may be read across it. A pick whose presses no longer spell a
     * syllable, because the reading was edited in the middle, holds its
     * letters and nothing more.
     */
    private fun locks(keys: String, valid: Set<String>): IntArray {
        val out = IntArray(keys.length + 1)
        var at = 0
        while (at < keys.length) {
            val end = CompactPinyin.pickEnd(keys, at)
            if (end == at) {
                at++
                continue
            }
            val spelled = (at until end).joinToString("") { CompactPinyin.letters(keys[it]) }
            if (spelled in valid) {
                out[at] = end
                for (inside in at + 1 until end) out[inside] = -1
            }
            at = end
        }
        return out
    }

    private fun spansFrom(keys: String, from: Int, locked: IntArray, root: Letters, jianpin: Jianpin.Index?): List<Span> {
        val start = skip(keys, from)
        if (start >= keys.length || locked[from] < 0) return emptyList()
        if (locked[start] > 0) {
            val syllable = CompactPinyin.spelled(keys.substring(start, locked[start]))
            return listOf(Span(from, start, locked[start], syllable, syllable, picked = true))
        }
        val out = ArrayList<Span>()
        val spelling = StringBuilder(MAX_SYLLABLE)
        fun walk(node: Letters, at: Int) {
            node.syllable?.let { out.add(Span(from, start, at, spelling.toString(), it)) }
            if (at >= keys.length || locked[at] != 0) return
            for (c in CompactPinyin.letters(keys[at])) {
                val next = node.next[c - 'a'] ?: continue
                spelling.append(c)
                walk(next, at + 1)
                spelling.setLength(spelling.length - 1)
            }
        }
        walk(root, start)
        if (jianpin != null) {
            for (c in CompactPinyin.letters(keys[start])) {
                val initial = c.toString()
                if (initial !in jianpin.expansions || out.any { it.to == start + 1 && it.spelling == initial }) continue
                out.add(Span(from, start, start + 1, initial, null))
            }
        }
        return out
    }

    /** The spans of one key from the start of a buffer to its end, or none when a key cannot be an initial. */
    private fun initialsOnly(from: Array<List<Span>>): Set<Span> {
        val out = HashSet<Span>()
        var at = 0
        while (at < from.size - 1) {
            val single = from[at].filter { it.to == it.start + 1 }
            if (single.isEmpty()) return emptySet()
            out.addAll(single)
            at = single[0].to
        }
        return out
    }

    /** `z` then `h`, both bare and back to back, is also the one initial zh…, as in [PinyinGraph]. */
    private fun addDigraphs(kept: List<Span>, jianpin: Jianpin.Index, steps: Array<ArrayList<Step>>) {
        val bare = kept.filter { it.syllable == null }
        val after = bare.filter { it.from == it.start }.groupBy { it.start }
        for (a in bare) {
            for (b in after[a.to].orEmpty()) {
                val digraph = a.spelling + b.spelling
                if (digraph !in Jianpin.DIGRAPHS) continue
                for (syllable in jianpin.expansions[digraph].orEmpty()) {
                    steps[a.from].add(Step(a.from, a.start, b.to, syllable, digraph, 2 * PARTIAL_PENALTY, partial = true))
                }
            }
        }
    }

    /**
     * The last syllable while it is still being typed, from each of
     * [boundaries] to the end ([PinyinSpellings.completions]): `nia` is
     * already nian, niang and niao. True when any was added.
     */
    private fun addCompletions(
        keys: String,
        boundaries: Set<Int>,
        locked: IntArray,
        valid: Set<String>,
        steps: Array<ArrayList<Step>>,
    ): Boolean {
        val completions = PinyinSpellings.of(valid).completions
        var added = false
        for (from in boundaries) {
            val start = skip(keys, from)
            val length = keys.length - start
            if (length !in 2 until MAX_SYLLABLE) continue
            if ((start until keys.length).any { keys[it] == '\'' || locked[it] != 0 }) continue
            for ((prefix, syllables) in completions) {
                if (prefix.length != length || prefix.indices.any { prefix[it] !in CompactPinyin.letters(keys[start + it]) }) continue
                for (syllable in syllables) {
                    steps[from].add(Step(from, start, keys.length, syllable, prefix, PARTIAL_PENALTY, partial = true))
                }
                added = true
            }
        }
        return added
    }
}
