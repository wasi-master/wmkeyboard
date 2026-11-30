package com.wasimaster.wmkeyboard.core.input.composer

/**
 * Pinyin on a board that puts two letters on each key (14键), from the same
 * pinyin pack and the same history as [PinyinComposer].
 *
 * It is full pinyin with the letters undecided. The buffer holds key presses
 * ([CompactPinyin]), [CompactPinyinGraph] reads them as every syllable they
 * could spell, and the decoder picks between those together with the words:
 * the letters and the characters come out of one search, never one after the
 * other. What the user settles is exact. A letter picked from a key's popup
 * or typed on a hardware keyboard is only that letter, and a syllable picked
 * from [readings] is only that syllable, as on the 九宫格 pad ([T9PinyinComposer]).
 *
 * Double Pinyin works the same way: two presses are a syllable, and each can
 * be either of its letters, so a pair offers every syllable the chosen scheme
 * spells with any of them.
 *
 * It learns in [PinyinLearning]'s reading space, by the pinyin letters that
 * were read and never by the keys, so a word picked here leads on a QWERTY
 * board too. The left-out parts are those a spelling of its own letters has:
 * the stroke filter and the typed shortcuts (`rq`, `v12`) need exact letters,
 * and a missed key cannot be repaired on keys that already stand for two.
 */
object CompactPinyinComposer : Composer {

    override val isTransliterating: Boolean get() = true
    override val isConversion: Boolean get() = true
    override val missingPack: String? get() = CjkDictionaries.missingPinyin
    override val improvingPack: String? get() = CjkDictionaries.missingPinyinNgrams

    /** A mistyped key in the middle is fixed where it is, as in full pinyin. */
    override val editsReadingInPlace: Boolean get() = true

    private const val LIMIT = 12

    /** Ranked depth for resolving a tap, so the expanded grid can be tapped too. */
    private const val LOOKUP_LIMIT = 128

    override fun bufferKey(text: String, letters: String?): String = CompactPinyin.tap(text, letters)

    /**
     * The pinyin of the best candidate, one letter for each key, with `'`
     * between its syllables so the split the decoder chose can be seen and, in
     * [readings], overruled. In Double Pinyin the syllables two keys spell
     * stand side by side, as on a QWERTY board.
     */
    override fun composeBuffer(buffer: String): String = shown(buffer).text

    /**
     * Shows the strip's own reading of [buffer]. Until this is called the
     * region shows the likeliest one with every syllable typed in full: that
     * is wanted on the main thread on every key, and a buffer of initials is
     * many times the work of a spelled one.
     */
    override fun settlePreview(buffer: String): Boolean {
        val read = latest?.takeIf { it.buffer == buffer }?.read ?: return false
        val settled = show(buffer, read.best)
        val before = synchronized(shownFor) { shownFor.put(buffer, settled) }?.takeIf { it.stands } ?: return true
        return before.text != settled.text || !before.offsets.contentEquals(settled.offsets)
    }

    override fun previewOffset(buffer: String, index: Int): Int =
        shown(buffer).offsets[index.coerceIn(0, buffer.length)]

    /** Enter writes the letters shown, without the marks between syllables. */
    override fun typedReading(buffer: String): String = composeBuffer(buffer).replace("'", "")

    override fun candidates(buffer: String): List<String> = candidates(buffer, LIMIT)

    override fun candidates(buffer: String, limit: Int): List<String> =
        read(buffer).candidates.take(limit).map { it.text }

    override fun consumedFor(buffer: String, chosen: String): Int =
        read(buffer).candidates.firstOrNull { it.text == chosen }?.consumed ?: buffer.length

    override fun consumedForIndex(buffer: String, index: Int): Int =
        read(buffer).candidates.getOrNull(index)?.consumed ?: buffer.length

    /**
     * Every syllable the presses after the picked ones could start with,
     * longest first, the way the 九宫格 pad lists them, and the commoner of two
     * as long as each other. The one the decoder reads there leads, since that
     * is what the composing region shows. Empty once nothing is left to
     * decide: every press picked, or typed as an exact letter.
     */
    override fun readings(buffer: String): List<String> {
        val from = undecided(buffer)
        if ((from until buffer.length).none { CompactPinyin.isOpen(buffer[it]) }) return emptyList()
        val dict = CjkDictionaries.pinyin
        val found = CompactPinyinGraph.choices(buffer, from, PinyinSyllables.valid, table())
            .sortedWith(compareByDescending<CompactPinyinGraph.Choice> { it.to }.thenByDescending { dict.bestFrequency(it.syllable, 1) })
            .map { it.syllable }
            .distinct()
        val leading = read(buffer).best.firstOrNull { it.start == CompactPinyinGraph.skip(buffer, from) }?.reading
        return if (leading != null && leading in found) listOf(leading) + (found - leading) else found
    }

    /**
     * [buffer] with its next undecided presses settled as [reading]. They stay
     * presses, each marked with the letter it was picked as, so the choice can
     * be taken back ([backspaceBuffer]).
     */
    override fun pickReading(buffer: String, reading: String): String? {
        val from = undecided(buffer)
        val choice = CompactPinyinGraph.choices(buffer, from, PinyinSyllables.valid, table())
            .filter { it.syllable == reading.lowercase() }
            .maxByOrNull { it.to } ?: return null
        val out = StringBuilder(buffer.length).append(buffer, 0, choice.start)
        var letter = 0
        for (at in choice.start until choice.to) {
            // Boundaries inside a Double Pinyin pair mean nothing, and would
            // break the pick in two.
            if (buffer[at] == '\'') continue
            out.append(CompactPinyin.picked(buffer[at], choice.keys[letter], first = letter == 0))
            letter++
        }
        return out.append(buffer, choice.to, buffer.length).toString()
    }

    override fun backspaceBuffer(buffer: String): String = backspaceReading(buffer, buffer.length).first

    /**
     * A press takes back the key before [caret], or, when that key is part of
     * a picked syllable, the pick: all its presses are undecided again, also
     * the ones past the caret, and the next press deletes one. Never half a
     * picked syllable, which would read as a different one. Past the picks,
     * the Double Pinyin setting that takes whole syllables applies as it does
     * on a QWERTY board.
     */
    override fun backspaceReading(buffer: String, caret: Int): Pair<String, Int> {
        val at = caret.coerceIn(0, buffer.length)
        if (at == 0) return buffer to 0
        if (CompactPinyin.isPicked(buffer[at - 1])) {
            var start = at - 1
            while (start > 0 && !CompactPinyin.startsPick(buffer[start]) && CompactPinyin.isPicked(buffer[start - 1])) start--
            val end = CompactPinyin.pickEnd(buffer, start)
            val undone = buffer.substring(start, end).map(CompactPinyin::unpicked).joinToString("")
            return buffer.replaceRange(start, end, undone) to at
        }
        if (CjkConfig.doublePinyinBackspace && table() != null) return DoublePinyin.backspaceSyllable(buffer, at)
        return buffer.removeRange(at - 1, at) to at - 1
    }

    /**
     * Only for the rest of a last syllable whose every syllable before it was
     * typed in full. Anything else would promise a letter for a spelling the
     * keys have not settled yet.
     */
    override fun nextReadingLetter(buffer: String, index: Int): Char? {
        val read = read(buffer)
        val cand = read.candidates.getOrNull(index)?.takeIf { it.consumed == buffer.length } ?: return null
        val path = read.path(cand)?.takeIf { it.isNotEmpty() } ?: return null
        val last = path.last()
        if (!last.partial || path.any { it !== last && (it.partial || it.guess) }) return null
        val table = table() ?: return last.reading.getOrNull(last.shown.length)
        // The scheme may type the syllable another way than it was started.
        return DoublePinyin.keysOf(table, PinyinSyllables.valid)[last.reading]
            ?.takeIf { it[0] in CompactPinyin.letters(buffer[last.start]) }
            ?.get(1)
    }

    override fun learnChoice(buffer: String, index: Int) {
        val cand = read(buffer).candidates.getOrNull(index) ?: return
        val cut = cand.consumed.coerceIn(0, buffer.length)
        val pick = PinyinLearning.Pick(
            buffer = buffer,
            keys = buffer.substring(0, cut),
            rest = buffer.substring(cut),
            reading = cand.reading,
            word = cand.source,
            written = cand.text,
        )
        PinyinLearning.picked(pick) { keys, history -> graph(keys)?.let { decode(it, null, history) }?.firstOrNull()?.text }
    }

    override val adjustsChoices: Boolean get() = true

    override fun adjustChoice(buffer: String, index: Int, adjustment: CandidateAdjustment) {
        val cand = read(buffer).candidates.getOrNull(index) ?: return
        CjkLearning.adjust(PinyinLearning.NAMESPACE, cand.reading, cand.text, cand.source, adjustment)
    }

    // What follows a word is the same question however the word was typed.

    override fun predictions(context: String, limit: Int): List<String> = PinyinComposer.predictions(context, limit)

    override fun learnPrediction(context: String, picked: String) = PinyinComposer.learnPrediction(context, picked)

    override fun predictionKey(word: String): Char? = PinyinComposer.predictionKey(word)

    override fun primePredictionKeys() = PinyinComposer.primePredictionKeys()

    /** A candidate, the presses it covers, its pinyin, and the decoder's own text, which [text] may be the Traditional form of. */
    private class Cand(val text: String, val consumed: Int, val reading: String, val source: String)

    /** A buffer's graph and what the decoder made of it. */
    private class Read(val graph: CompactPinyinGraph.Built?, val candidates: List<Cand>) {

        /** How the keys behind [cand] were read, or null for one that did not come out of the graph. */
        fun path(cand: Cand): List<CompactPinyinGraph.Step>? =
            graph?.path(cand.reading, cand.consumed, cand.source.codePointCount(0, cand.source.length))

        /** The first candidate's [path]: what the composing region shows. */
        val best: List<CompactPinyinGraph.Step> by lazy { candidates.firstOrNull()?.let(::path).orEmpty() }
    }

    /**
     * The composing region's text, and where in it a caret in front of each
     * press goes, with what the presses were read by.
     */
    private class Shown(val text: String, val offsets: IntArray) {
        private val dictionary = CjkDictionaries.pinyin
        private val valid = PinyinSyllables.valid
        private val scheme = table()

        /** Whether the same table, syllables and scheme are still the ones in use. */
        val stands: Boolean
            get() = dictionary === CjkDictionaries.pinyin && valid === PinyinSyllables.valid && scheme === table()
    }

    private fun table(): DoublePinyin.Table? {
        val scheme = CjkConfig.doublePinyin
        return if (scheme == DoublePinyinScheme.OFF) null else DoublePinyin.tableFor(scheme)
    }

    /** Where the first press no syllable was picked for is: past every picked syllable and the marks between them. */
    private fun undecided(buffer: String): Int {
        var at = 0
        while (true) {
            val start = CompactPinyinGraph.skip(buffer, at)
            val end = CompactPinyin.pickEnd(buffer, start)
            if (end == start || start >= buffer.length) return at
            at = end
        }
    }

    private fun graph(buffer: String): CompactPinyinGraph.Built? {
        val table = table()
        val fuzzy: (String) -> Set<String> = if (CjkConfig.fuzzyPinyin) {
            val pairs = CjkConfig.fuzzyPinyinPairs
            { syllable -> PinyinFuzzy.expand(syllable, PinyinSyllables.valid, pairs) }
        } else {
            NOT_FUZZY
        }
        val jianpin = if (CjkConfig.jianpin && table == null) Jianpin.index else null
        return CompactPinyinGraph.build(buffer, PinyinSyllables.valid, jianpin, table, fuzzy)
    }

    private fun decode(
        graph: CompactPinyinGraph.Built,
        context: String?,
        history: Lattice.UserData?,
        limit: Int = LOOKUP_LIMIT,
    ): List<Lattice.Cand> =
        Lattice.decode(
            graph.lattice(),
            CjkDictionaries.pinyin,
            CjkDictionaries.pinyinNgrams,
            // Full pinyin's. A key's other letter is no guess, so the cap on
            // ambiguous spans holds only Fuzzy Pinyin's variants.
            Lattice.Opts(
                maxWordUnits = PinyinPersonalWords.maxWordUnits,
                limit = limit,
                coverageOrder = true,
                hanLevels = true,
            ),
            history,
            Lattice.UserScope.ALL,
            context,
        )

    private fun read(buffer: String): Read {
        if (buffer.isEmpty()) return EMPTY
        val context = PinyinLearning.contextWord()
        val read = cache.get(if (context == null) buffer else buffer + '\u0000' + context) {
            val graph = graph(buffer)
            Read(graph, if (graph == null) emptyList() else rank(decode(graph, context, CjkLearning.userData(PinyinLearning.NAMESPACE))))
        }
        latest = Latest(buffer, read)
        return read
    }

    /** The last buffer [read], for [settlePreview]. */
    private class Latest(val buffer: String, val read: Read)

    @Volatile
    private var latest: Latest? = null

    /** The reading to show for [buffer] until the strip's is in: one with every syllable typed in full. */
    private fun quickPath(buffer: String): List<CompactPinyinGraph.Step> {
        val graph = CompactPinyinGraph.build(buffer, PinyinSyllables.valid, null, table(), NOT_FUZZY) ?: return emptyList()
        val found = decode(graph, PinyinLearning.contextWord(), CjkLearning.userData(PinyinLearning.NAMESPACE), limit = 1)
        return Read(graph, rank(found)).best
    }

    /**
     * What the last few buffers show. Kept through a learned pick, which
     * would read the keys another way: the keyboard finds its own text in a
     * field by what this says it wrote there. The next [settlePreview] brings
     * it up to date, and another pack or scheme starts it over.
     */
    private val shownFor = object : LinkedHashMap<String, Shown>(SHOWN_KEPT, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Shown>): Boolean = size > SHOWN_KEPT
    }

    /** A reading, what a pick leaves of it and the same a key earlier, with room to spare. */
    private const val SHOWN_KEPT = 8

    private fun shown(buffer: String): Shown {
        if (buffer.isEmpty()) return NOTHING
        synchronized(shownFor) { shownFor[buffer] }?.let { if (it.stands) return it }
        val shown = show(buffer, quickPath(buffer))
        synchronized(shownFor) { shownFor[buffer] = shown }
        return shown
    }

    /** As [PinyinComposer] ranks its own: Traditional forms inside the ranking, and learned picks by how much they cover. */
    private fun rank(found: List<Lattice.Cand>): List<Cand> {
        val decoded = found
            .flatMap { c -> HanVariant.traditionalForms(c.text).map { Cand(it, c.consumed, c.reading, c.text) } }
            .distinctBy { it.text }
        return CjkLearning.rank(PinyinLearning.NAMESPACE, decoded, { it.source }, { it.reading }, { it.text }, { it.consumed })
    }

    private fun show(buffer: String, path: List<CompactPinyinGraph.Step>): Shown {
        val offsets = IntArray(buffer.length + 1)
        val out = StringBuilder(buffer.length * 2)
        val marks = table() == null
        var at = 0
        for (step in path) {
            // The caret goes in front of a mark the split added, so it is
            // never between two keys' worth of nothing.
            for (i in at..step.start) offsets[i] = out.length + (i - at)
            if (marks) {
                if (at == step.start && at > 0) out.append('\'') else out.append(buffer, at, step.start)
            } else {
                for (i in at..step.start) offsets[i] = out.length
            }
            val keys = step.to - step.start
            for (i in 1 until keys) offsets[step.start + i] = out.length + minOf(i, step.shown.length)
            out.append(step.shown)
            at = step.to
        }
        while (at < buffer.length) {
            offsets[at] = out.length
            out.append(CompactPinyin.spelled(buffer[at].toString()))
            at++
        }
        offsets[buffer.length] = out.length
        return Shown(out.toString(), offsets)
    }

    private val EMPTY = Read(null, emptyList())

    private val cache = RankCache<Read>()

    private val NOTHING = Shown("", IntArray(1))

    private val NOT_FUZZY: (String) -> Set<String> = { emptySet() }
}
