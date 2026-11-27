package com.wasimaster.wmkeyboard.core.input.composer

import kotlin.math.ln
import kotlin.math.ln1p

/**
 * Chinese Pinyin input. The roman buffer is toneless pinyin (or Double Pinyin
 * key codes), shown in the composing region, and the strip offers Hanzi/word
 * candidates from the pinyin→Hanzi pack ([isConversion] + [candidates]).
 *
 * The buffer is split into syllables so a multi-syllable reading like `nihao`
 * offers both the whole-phrase 你好 and the leading-syllable 你/尼/…, each
 * remembering how many *input* chars it consumed ([consumedFor]) so the service
 * commits that prefix and re-converts the tail. Three [CjkConfig] knobs feed in
 * at call time: Double Pinyin ([DoublePinyin]) changes how the buffer segments,
 * Jianpin ([Jianpin]) lets a bare initial stand in for a whole syllable, and
 * Fuzzy Pinyin ([PinyinFuzzy]) widens each syllable's lookup. With no dictionary
 * match the raw pinyin commits, so the buffer never traps the user.
 *
 * Beyond the reading itself: the word before the caret ([CjkContext]) is
 * the context the first word is scored after; phrases the user built pick by
 * pick are learned as words, and what they write after what as word pairs;
 * `rq`, `sj`, `xq` and `v` + a number type dates and numerals
 * ([PinyinShortcuts]); a backtick and stroke letters (`` `hs ``) narrow the
 * list to characters written with those first strokes; and once a buffer is
 * committed, [predictions] offers what usually comes next.
 */
object PinyinComposer : Composer {

    override fun backspaceBuffer(buffer: String): String =
        if (CjkConfig.doublePinyinSyllableDelete && DoublePinyin.tableFor(CjkConfig.doublePinyin) != null)
            DoublePinyin.backspaceSyllable(buffer) else super.backspaceBuffer(buffer)

    override fun backspaceReading(buffer: String, caret: Int): Pair<String, Int> {
        if (caret == 0 || !CjkConfig.doublePinyinSyllableDelete || doublePinyinTable() == null ||
            (CjkConfig.pinyinShortcuts && PinyinShortcuts.isNumber(buffer))
        ) return super.backspaceReading(buffer, caret)
        val reading = buffer.substringBefore(STROKE_MARK)
        if (caret > reading.length) return super.backspaceReading(buffer, caret)
        val key = DoublePinyin.lastKeyBeforeCaret(reading, caret)
        if (key < 0) return super.backspaceReading(buffer, caret)
        val (edited, nextCaret) = DoublePinyin.removeSyllable(reading, DoublePinyin.syllableAt(reading, key))
        return (edited + buffer.substring(reading.length)) to nextCaret
    }

    override val glidesPinyinReadings: Boolean get() = true

    override val isTransliterating: Boolean get() = true
    override val isConversion: Boolean get() = true
    override val missingPack: String? get() = CjkDictionaries.missingPinyin
    override val improvingPack: String? get() = CjkDictionaries.missingPinyinNgrams
    override val readsLatinLetters: Boolean get() = true

    /** A mistyped letter in the middle is fixed where it is (#1106). */
    override val editsReadingInPlace: Boolean get() = true

    /** Reading space for learned picks: pinyin letters, whatever scheme typed them. */
    private const val NAMESPACE = "pinyin"

    private const val LIMIT = 12

    /**
     * How deep [consumedFor] ranks. The expanded grid shows far more than the
     * strip, and a candidate the user can tap but the ranking cannot find would
     * fall through to "consumed the whole buffer" and swallow their text.
     */
    private const val LOOKUP_LIMIT = 128

    /** Fuzzy variants offered per syllable, beyond the one actually typed. */
    private const val FUZZY_VARIANTS = 2

    /**
     * What a fuzzy syllable costs, per syllable that differs from what was typed.
     * An exact match therefore loses only to a fuzzy word about seven times more
     * probable, and a one-syllable slip outranks a three-syllable one.
     */
    private val FUZZY_PENALTY = ln(0.15)

    /**
     * What an abbreviated syllable costs. Most of the time this decides nothing
     * — a bare `h` has no exact reading, so every option pays the same — and the
     * real ordering comes from the decoder's word cost: a phrase covering N
     * units always beats N stitched single characters, and a unit typed in full
     * pays nothing at all, which is what puts exact > mixed > pure jianpin. It
     * only discriminates on `a`, `e` and `o`, which are both a syllable and an
     * initial: typed alone, the exact 啊 should lead the abbreviated 爱.
     */
    private val PARTIAL_PENALTY = ln(0.15)

    /** Stitched whole-buffer readings offered beyond the best path (#405). */
    private const val STITCH_CANDIDATES = 3

    /**
     * Shortest buffer worth stitching, in units, and only where it is
     * abbreviated. A fully spelled-out buffer is already decoded correctly —
     * offering 呢好 under 你好 for `nihao` would be noise — and at two units
     * the alternatives are worth less than the strip slots they would cost:
     * `bj` means 北京 and `zg` means 中国, and stitching two single characters
     * there pushes those down for 不就 and 在个. From three units the
     * dictionary runs out of whole phrases and stitching is the only way to
     * reach 我的妈妈 or 我不喜欢你 without a word-pair model.
     */
    private const val MIN_STITCH_UNITS = 3

    /**
     * What reading a mistyped key as its neighbour costs (#580): `xiqn` is
     * `xian` with the `a` missed, and a stretch typed that way also reads as
     * initials, which is worth keeping. At ln(0.05) the repair wins only where
     * the initials make nothing likelier.
     */
    private val TYPO_PENALTY = ln(0.05)

    /**
     * Two keys typed the wrong way round (`qign`): a likelier slip than a
     * wrong key, libime's "advanced typo", so it costs half as much.
     */
    private val SWAP_PENALTY = ln(0.1)

    /**
     * A letter over the space bar typed for it, between two syllables
     * (#1107): `nihaobwoshi`. Likelier than a wrong key in a syllable, since
     * the thumb was aiming at the widest key on the board, and still enough
     * that a reading of the letter as an initial wins where it makes sense.
     */
    private val SLIP_PENALTY = ln(0.1)

    /** One key too many (`zhonng`) or one too few (`zhng`): the least likely repair. */
    private val EXTRA_PENALTY = ln(0.03)

    /**
     * Another spelling of a syllable ([PinyinSpellings.aliases]): `lue`,
     * `jv`, `liou`, `bagn`. Deliberate or nearly so, so it costs little; only
     * enough that where the same letters also spell real syllables, those lead.
     */
    private val ALIAS_PENALTY = ln(0.6)

    /** Marks a stroke filter in the buffer: `nihao` + `` ` `` + strokes. */
    private const val STROKE_MARK = '`'

    /** The letter under each digit of the number row, `0` first: every pinyin layout here is QWERTY. */
    private const val NUMBER_ROW_LETTERS = "pqwertyuio"

    /**
     * Stroke letters after [STROKE_MARK], to the stroke table's digits:
     * 横 h, 竖 s, 撇 p, 点 d or n (捺), 折 z — the letters fcitx and Sogou use.
     */
    private val STROKE_LETTERS = mapOf('h' to '1', 's' to '2', 'p' to '3', 'd' to '4', 'n' to '4', 'z' to '5')

    /** How the composing region draws each stroke digit. */
    private const val STROKE_GLYPHS = "一丨丿丶乙"

    /** A phrase pieced together pick by pick is learned up to this many syllables. */
    private const val PHRASE_SYLLABLES = 16

    /** ...or up to this many, where every pick was a single character. */
    private const val PHRASE_SINGLES = 6

    /** Longest context suffix [predictions] looks a follower up for. */
    private const val PREDICT_CONTEXT = 4
    private const val WORD_FOLLOWER_POOL = 48
    private const val SINGLE_CHAR_FOLLOWER_POOL = 16
    private const val PHRASE_FOLLOWERS = 8

    /**
     * What finishing a word costs against a word that follows one (无 → 聊
     * from 无聊 against 无 → 法), in nats: a completion is half the evidence.
     */
    private val COMPLETION_COST = ln(0.5)

    /**
     * Buffer length, in syllables, past which the lattice gives way to plain
     * prefix lookup. Nobody types two dozen syllables without committing, and the
     * bound is what keeps a pathological buffer off the frame budget.
     */
    private const val MAX_LATTICE_UNITS = 24

    /**
     * The composing region shows the pinyin — translated from key codes in
     * Double Pinyin — and a stroke filter as the strokes themselves.
     */
    override fun composeBuffer(buffer: String): String {
        val cut = buffer.indexOf(STROKE_MARK)
        if (cut >= 0) {
            val strokes = strokeDigits(buffer.substring(cut + 1)).map { STROKE_GLYPHS[it - '1'] }.joinToString("")
            return composeBuffer(buffer.substring(0, cut)) + " " + strokes
        }
        val table = doublePinyinTable()
        return if (table != null && !CjkConfig.doublePinyinRawLetters) DoublePinyin.translate(buffer.lowercase(), table, PinyinSyllables.valid)
        else buffer.lowercase()
    }

    /**
     * A backtick after a reading starts a stroke filter, and a `v` number
     * takes its digits and one decimal point.
     */
    override fun buffersChar(c: Char, composing: CharSequence): Boolean = when {
        c == '\'' -> composing.isNotEmpty()
        c == STROKE_MARK -> composing.isNotEmpty() && STROKE_MARK !in composing && !PinyinShortcuts.isNumber(composing.toString())
        CjkConfig.pinyinShortcuts && PinyinShortcuts.continuesNumber(composing, c) -> true
        else -> false
    }

    /** The stroke digits a filter's letters spell; anything else is dropped. */
    private fun strokeDigits(letters: String): String =
        letters.lowercase().mapNotNull { STROKE_LETTERS[it] ?: it.takeIf { d -> d in '1'..'5' } }.joinToString("")

    /** Enter follows the selected full-Pinyin or typed-key display mode. */
    override fun typedReading(buffer: String): String =
        if (doublePinyinTable() != null && !CjkConfig.doublePinyinRawLetters)
            composeBuffer(buffer.substringBefore(STROKE_MARK)).replace("'", "")
        else buffer.substringBefore(STROKE_MARK)

    override fun candidates(buffer: String): List<String> = candidates(buffer, LIMIT)

    override fun candidates(buffer: String, limit: Int): List<String> =
        ranked(buffer.lowercase()).take(limit).map { it.text }

    override fun consumedFor(buffer: String, chosen: String): Int {
        val b = buffer.lowercase()
        return ranked(b).firstOrNull { it.text == chosen }?.consumed ?: b.length
    }

    override fun consumedForIndex(buffer: String, index: Int): Int {
        val b = buffer.lowercase()
        return ranked(b).getOrNull(index)?.consumed ?: b.length
    }

    override fun nextReadingLetter(buffer: String, index: Int): Char? {
        val b = buffer.lowercase()
        val cand = ranked(b).getOrNull(index)?.takeIf { !it.special && it.consumed == b.length } ?: return null
        val typed = rowSlipsRead(b).replace("'", "")
        val reading = cand.reading.replace("'", "")
        doublePinyinTable()?.let { table ->
            return DoublePinyin.nextKey(typed, syllablesOf(reading), table, PinyinSyllables.valid, ::fuzzySpellings)
        }
        if (reading.length > typed.length && reading.startsWith(typed)) return reading[typed.length]
        val abbreviated = jianpin() != null
        if (CjkConfig.fuzzyPinyin) {
            return PinyinSyllables.nextFuzzyLetter(typed, syllablesOf(reading), ::fuzzySpellings, abbreviated)
        }
        return if (abbreviated) PinyinSyllables.nextInitial(typed, syllablesOf(reading)) else null
    }

    /** What [syllable] may be typed as under the Fuzzy Pinyin switch, itself first. */
    private fun fuzzySpellings(syllable: String): Set<String> =
        if (CjkConfig.fuzzyPinyin) {
            PinyinFuzzy.expand(syllable, PinyinSyllables.valid, CjkConfig.fuzzyPinyinPairs)
        } else {
            setOf(syllable)
        }

    private fun syllablesOf(reading: String): List<String> = PinyinSyllables.segment(reading).map { it.syllable }

    /** The dictionary the map was built from, and each character's commonest reading. */
    @Volatile
    private var characterReadings: Pair<ConversionDictionary, Map<Int, String>>? = null

    override fun primePredictionKeys() {
        val dict = CjkDictionaries.pinyin
        if (dict.isEmpty || characterReadings?.first === dict) return
        val readings = HashMap<Int, String>()
        val best = HashMap<Int, Int>()
        for (row in 0 until dict.size) {
            val word = dict.word(row)
            if (word.isEmpty() || word.codePointCount(0, word.length) != 1) continue
            val character = word.codePointAt(0)
            val frequency = dict.frequency(row)
            if (frequency > (best[character] ?: Int.MIN_VALUE)) {
                best[character] = frequency
                readings[character] = dict.reading(row)
            }
        }
        characterReadings = dict to readings
    }

    override fun predictionKey(word: String): Char? {
        if (word.isEmpty()) return null
        val built = characterReadings?.takeIf { it.first === CjkDictionaries.pinyin } ?: return null
        val reading = built.second[word.codePointAt(0)]?.takeIf { it.isNotEmpty() } ?: return null
        val table = doublePinyinTable() ?: return reading.first()
        return DoublePinyin.keysOf(table, PinyinSyllables.valid)[reading]?.first()
    }

    override fun learnChoice(buffer: String, index: Int) {
        val b = buffer.lowercase()
        val cand = ranked(b).getOrNull(index) ?: return
        if (cand.special) {
            run = null
            return
        }
        // Learned as the decoder found it, not as Traditional output drew it:
        // the decoder looks picks up by its own words.
        CjkLearning.learn(NAMESPACE, cand.reading, cand.source)
        val current = run?.takeIf { it.store === CjkLearning.store &&
            (if (it.rest.isNotEmpty()) b.startsWith(it.rest) else it.context.isNotEmpty() && it.context == CjkContext.before) }
        val previous = current?.parts?.lastOrNull() ?: contextWord()
        if (previous != null) CjkLearning.learnPair(NAMESPACE, previous, cand.source)
        val rest = remainderAfterCommit(b.substring(cand.consumed.coerceIn(0, b.length)))
        val parts = current?.parts.orEmpty() + cand.source
        val reading = (current?.reading ?: "") + cand.reading
        learnPhrase(parts, reading)
        run = if (parts.sumOf { it.codePointCount(0,it.length) } <= PHRASE_SYLLABLES)
            Run(rest, parts, reading, CjkContext.hanTail(CjkContext.before+cand.source), CjkLearning.store) else null
    }

    /**
     * A word the decoder did not offer goes in under its reading, which only full
     * pinyin spells: Jianpin and Double Pinyin keys are not a reading, and a word
     * whose length is not the syllable count could never be found under it.
     */
    override fun learnConversion(buffer: String, word: String) {
        val b = buffer.lowercase()
        val index = ranked(b).indexOfFirst { it.text == word && it.consumed == b.length }
        if (index >= 0) {
            learnChoice(b, index)
            return
        }
        if (doublePinyinTable() != null || CjkContext.hanTail(word) != word) return
        val syllables = syllablesOf(b)
        val reading = syllables.joinToString("")
        if (reading != b.replace("'", "") || syllables.size != word.codePointCount(0, word.length)) return
        val previous = contextWord()
        CjkLearning.learn(NAMESPACE, reading, word)
        if (previous != null) CjkLearning.learnPair(NAMESPACE, previous, word)
        run = null
    }

    /**
     * Explicit picks within a buffer or consecutive buffers at the same Han
     * context. A remaining buffer may grow as the user types more syllables;
     * a completed one must still be directly before the caret to continue.
     */
    private class Run(val rest: String, val parts: List<String>, val reading: String, val context: String, val store: CjkUserHistory?)

    @Volatile
    private var run: Run? = null

    /**
     * A buffer committed in two picks or more is a phrase the decoder did not
     * offer whole: learned as one word, so it does next time — 我的妈妈 for
     * `wdmm` once it has been picked as 我的 + 妈妈. Long compounds stay bounded; explicit picks still create a whole-word
     * entry even when the ngram table already knows the adjacent word pairs.
     */
    private fun learnPhrase(parts: List<String>, reading: String) {
        if (parts.size < 2) return
        val text = parts.joinToString("")
        val syllables = text.codePointCount(0, text.length)
        val singles = parts.all { it.codePointCount(0, it.length) == 1 }
        if (syllables > (if (singles) PHRASE_SINGLES else PHRASE_SYLLABLES)) return
        CjkLearning.learn(NAMESPACE, reading, text)
    }


    private fun doublePinyinTable(): DoublePinyin.Table? {
        val scheme = CjkConfig.doublePinyin
        return if (scheme == DoublePinyinScheme.OFF) null else DoublePinyin.tableFor(scheme)
    }

    /**
     * Jianpin is available in full pinyin. Double Pinyin completes its final
     * unpaired key using the scheme's own codes.
     */
    private fun jianpin(): Jianpin.Index? =
        if (CjkConfig.jianpin && doublePinyinTable() == null) Jianpin.index.takeIf { it.units.isNotEmpty() } else null

    /**
     * The arcs one span of the buffer contributes to the graph: [unit] as typed
     * with its fuzzy variants and abbreviations, or another reading of a
     * digraph, an unfinished syllable or a mistyped key.
     */
    private fun arcsFor(unit: String, to: Int, kind: PinyinGraph.Kind): List<Lattice.Arc> = when (kind) {
        PinyinGraph.Kind.UNIT -> {
            val o = unitOptions(unit, PinyinSyllables.valid, CjkConfig.fuzzyPinyin, CjkConfig.fuzzyPinyinPairs, jianpin())
            o.readings.indices.map { i -> Lattice.Arc(to, o.readings[i], o.costs[i], guess = i > 0 && i < o.partialFrom) }
        }
        // Two letters typed, so two abbreviations' worth: charged as one, a
        // digraph syllable outscored every reading of the letters as two
        // initials, and `sh` buried 上海 under a hundred single characters.
        PinyinGraph.Kind.DIGRAPH -> jianpin()?.expansions?.get(unit).orEmpty().map { Lattice.Arc(to, it, 2 * PARTIAL_PENALTY) }
        PinyinGraph.Kind.TYPO -> listOf(Lattice.Arc(to, unit, TYPO_PENALTY, guess = true, correction = true))
        PinyinGraph.Kind.SWAP -> listOf(Lattice.Arc(to, unit, SWAP_PENALTY, guess = true, correction = true))
        PinyinGraph.Kind.EXTRA -> listOf(Lattice.Arc(to, unit, EXTRA_PENALTY, guess = true, correction = true))
        PinyinGraph.Kind.SLIP -> listOf(Lattice.Arc(to, unit, SLIP_PENALTY, guess = true, correction = true))
        // Another spelling of the syllable [unit], read with its fuzzy
        // variants the way the syllable itself would be.
        PinyinGraph.Kind.ALIAS -> {
            val o = unitOptions(unit, PinyinSyllables.valid, CjkConfig.fuzzyPinyin, CjkConfig.fuzzyPinyinPairs, null)
            o.readings.indices.map { i -> Lattice.Arc(to, o.readings[i], o.costs[i] + ALIAS_PENALTY, guess = i > 0) }
        }
        // The rest of a syllable not typed yet: an abbreviation, like an initial.
        PinyinGraph.Kind.PARTIAL -> listOf(Lattice.Arc(to, unit, PARTIAL_PENALTY))
    }

    /** One unit's readings, what each costs, and where the abbreviations begin. */
    private class UnitOptions(val readings: Array<String>, val costs: DoubleArray, val partialFrom: Int)

    private fun unitOptions(
        typed: String,
        valid: Set<String>,
        fuzzy: Boolean,
        fuzzyPairs: Set<String>,
        jianpin: Jianpin.Index?,
    ): UnitOptions {
        // Without Jianpin every unit came out of the syllable inventory.
        val exact = jianpin == null || typed in valid
        val readings = ArrayList<String>(4)
        val costs = ArrayList<Double>(4)
        if (exact) { readings.add(typed); costs.add(0.0) }
        if (exact && fuzzy) {
            for (v in PinyinFuzzy.expand(typed, valid, fuzzyPairs).filter { it != typed }.take(if(doublePinyinTable()!=null) Int.MAX_VALUE else FUZZY_VARIANTS)) {
                readings.add(v); costs.add(FUZZY_PENALTY)
            }
        }
        val partialFrom = readings.size
        if (jianpin != null) {
            for (s in jianpin.expansions[typed].orEmpty()) {
                if (s == typed) continue
                readings.add(s); costs.add(PARTIAL_PENALTY)
            }
        }
        return UnitOptions(readings.toTypedArray(), costs.toDoubleArray(), partialFrom)
    }

    /**
     * Candidates for [buffer], best first, each tagged with its consumed input
     * length. Falls back to the dictionary's own prefix matching when the buffer
     * has no segmentable syllable yet (a still-typing first syllable).
     *
     * Cached on the buffer, because the service ranks the same one twice per
     * commit — once to fill the strip and once to ask how much to delete.
     */
    private fun ranked(buffer: String): List<Cand> =
        PinyinReranker.reorder(this, buffer, rankWithoutModel(buffer))

    internal fun neuralCandidates(buffer: String, options: PinyinReranker.Options): PinyinReranker.Request? {
        if (buffer.length !in 1..96 || rowSlipsRead(buffer) != buffer || STROKE_MARK in buffer) return null
        val candidates = rankWithoutModel(buffer)
        if (candidates.size < 2) return null
        val leader = candidates.first()
        if (!leader.decodedWithoutRepair || leader.consumed != buffer.length) return null
        val keepLeader = PinyinReranker.personalPriority(NAMESPACE, leader.reading, leader.text, leader.source) > 0 ||
            leader.source in CjkDictionaries.pinyin.exact(leader.reading)
        val table = doublePinyinTable()
        val graph = if (table != null) {
            DoublePinyin.fuzzyGraph(buffer, table, PinyinSyllables.valid)
        } else {
            PinyinGraph.build(buffer, PinyinSyllables.valid, jianpin(), ::arcsFor)?.graph ?: return null
        }
        val syllables = leader.text.codePointCount(0, leader.text.length)
        if (graph.consumed.last() != buffer.length || !PinyinReranker.hasUniqueReading(graph, leader.reading, syllables)) return null
        return PinyinReranker.request(
            this, buffer, candidates, options = options,
            decoderScore = { candidates[it].decoderScore }, keepLeader = keepLeader,
        ) { index ->
            val candidate = candidates[index]
            candidate.source.takeIf {
                !candidate.special && candidate.consumed == buffer.length &&
                    candidate.decodedWithoutRepair && candidate.reading == leader.reading &&
                    candidate.text.codePointCount(0, candidate.text.length) == syllables &&
                    (index == 0 || PinyinReranker.personalPriority(NAMESPACE, candidate.reading, candidate.text, candidate.source) == 0)
            }
        }
    }

    private fun rankWithoutModel(buffer: String): List<Cand> {
        if (buffer.isEmpty()) return emptyList()
        if (CjkConfig.pinyinShortcuts && PinyinShortcuts.isNumber(buffer)) {
            return PinyinShortcuts.numbers(buffer).map { Cand(it, buffer.length, buffer, it, special = true) }
        }
        val cut = buffer.indexOf(STROKE_MARK)
        if (cut >= 0) return filtered(buffer, cut)
        val slips = rowSlipsRead(buffer)
        if (slips != buffer) return rankWithoutModel(slips)
        val context = contextWord()
        val base = cache.get(CjkContext.rankKey(buffer, context.orEmpty())) { rank(buffer, context) }
        val extra = if (CjkConfig.pinyinShortcuts) PinyinShortcuts.expand(buffer) else emptyList()
        if (extra.isEmpty()) return base
        // Behind the reading's own best candidate: `sj` is also 时间 and 世界.
        val at = minOf(1, base.size)
        return base.take(at) + extra.map { Cand(it, buffer.length, buffer, it, special = true) } + base.drop(at)
    }

    /**
     * [buffer] with each digit read as the letter under it on the number row
     * (#1107): `zh9ng` is *zhong*, a thumb that caught the row above the
     * `o`. A digit only gets into a reading that way: the keyboard buffers one
     * typed inside a word for Fix number row slips, and the two places digits
     * belong in a pinyin buffer (a `v` number, a stroke filter) are answered
     * before this is asked. One letter for one digit, so what each candidate
     * consumed still counts keys of the buffer as typed.
     */
    private fun rowSlipsRead(buffer: String): String {
        if (buffer.none { it in '0'..'9' }) return buffer
        return buildString(buffer.length) {
            for (c in buffer) append(if (c in '0'..'9') NUMBER_ROW_LETTERS[c - '0'] else c)
        }
    }

    /**
     * [buffer]'s reading before the backtick at [cut], narrowed to the
     * candidates whose first character starts with the strokes after it. A
     * candidate covering the whole reading consumes the filter too; one that
     * covers less leaves the rest of the reading, and the filter goes with
     * the pick ([remainderAfterCommit]). Without the stroke table the filter
     * narrows nothing.
     */
    private fun filtered(buffer: String, cut: Int): List<Cand> {
        val reading = buffer.substring(0, cut)
        if (reading.isEmpty()) return emptyList()
        val strokes = strokeDigits(buffer.substring(cut + 1))
        val table = CjkDictionaries.stroke
        val all = ranked(reading)
        val kept = if (strokes.isEmpty() || table.isEmpty) {
            all
        } else {
            all.filter { c ->
                // By the decoder's own text, which the stroke table is keyed
                // by, and then the form shown, for a table that has it too.
                fun first(t: String) = if (t.isEmpty()) t else t.substring(0, t.offsetByCodePoints(0, 1))
                (table.codeOf(first(c.source)) ?: table.codeOf(first(c.text)))?.startsWith(strokes) == true
            }
        }
        return kept.map { c -> if (c.consumed >= reading.length) c.copy(consumed = buffer.length) else c }
    }

    /** A stroke filter goes with the pick it narrowed the list for. */
    override fun remainderAfterCommit(rest: String): String {
        val cut = rest.indexOf(STROKE_MARK)
        return if (cut < 0) rest else rest.substring(0, cut)
    }

    /**
     * The word before the caret the decoder scores the buffer after: the
     * longest stretch of [CjkContext.before] the word pairs or the user's own
     * pairs know. Null at the start of a sentence, and with neither loaded.
     */
    fun contextWord(): String? {
        val before = CjkContext.before
        if (before.isEmpty()) return null
        val ngrams = CjkDictionaries.pinyinNgrams
        val pairs = CjkLearning.store?.pairsFor(NAMESPACE).orEmpty()
        if (ngrams.isEmpty && pairs.isEmpty()) return null
        return CjkContext.previousWord(before) { ngrams.unigram(it) > 0 || it in pairs }
    }

    private fun rank(buffer: String, context: String?): List<Cand> {
        val dict = CjkDictionaries.pinyin
        val graph: Lattice.Graph?
        val stitch: Int
        val table = doublePinyinTable()
        if (table != null) {
            graph = DoublePinyin.fuzzyGraph(buffer, table, PinyinSyllables.valid, completeTail = true)
                .takeIf { it.end in 1..MAX_LATTICE_UNITS }
            stitch = 0
        } else {
            val built = PinyinGraph.build(buffer, PinyinSyllables.valid, jianpin(), ::arcsFor)
            graph = built?.graph?.takeIf { built.units <= MAX_LATTICE_UNITS }
            // Stitching stands in for a word-pair model; with the pairs loaded
            // the decoder ranks those readings itself, and better.
            stitch = if (built != null && built.units >= MIN_STITCH_UNITS && built.abbreviated &&
                CjkDictionaries.pinyinNgrams.isEmpty
            ) {
                STITCH_CANDIDATES
            } else {
                0
            }
        }
        if (graph == null) {
            // Nothing segments yet, or the buffer is longer than anyone types
            // before committing: fall back to plain prefix lookup, which cannot
            // offer a prefix commit but always answers.
            return dict.candidates(buffer, LOOKUP_LIMIT)
                .flatMap { word -> HanVariant.traditionalForms(word).map { Cand(it, buffer.length, buffer, word) } }
                .distinctBy { it.text }
        }
        val opts = Lattice.Opts(maxWordUnits = PHRASE_SYLLABLES, limit = LOOKUP_LIMIT, stitch = stitch, coverageOrder = true, hanLevels = true, maxAmbiguousSpan=if(table!=null) Int.MAX_VALUE else 2)
        val decoded = Lattice.decode(
            graph,
            dict,
            CjkDictionaries.pinyinNgrams,
            opts,
            CjkLearning.userData(NAMESPACE),
            Lattice.UserScope.ALL,
            context,
            usePinyinContext = true,
        )
            .flatMap { c ->
                HanVariant.traditionalForms(c.text).map {
                    Cand(it, c.consumed, c.reading, c.text, decodedWithoutRepair = !c.corrected, decoderScore = c.score)
                }
            }
            // Converting to Traditional can merge two Simplified words onto one
            // form, so de-duplicate after the conversion rather than before it.
            .distinctBy { it.text }
        // Grouped by how much of the buffer each covers: a single character
        // picked for `wo` last week moves up among the single characters, not
        // above every reading of the four letters typed (#580).
        // Counted by the decoder's own text, which is what a pick is learned as.
        return CjkLearning.rank(NAMESPACE, decoded, { it.source }, { it.reading }, { it.text }, { it.consumed })
    }

    override val adjustsChoices: Boolean get() = true

    override fun adjustChoice(buffer: String, index: Int, adjustment: CandidateAdjustment) {
        val cand = ranked(buffer.lowercase()).getOrNull(index) ?: return
        if (cand.special) return
        CjkLearning.adjust(NAMESPACE, cand.reading, cand.text, cand.source, adjustment)
    }

    override val predictsFromAnyText: Boolean get() = CjkContext.longContext.isNotEmpty()

    /** Follow-on words, well-supported short phrases, and word completions after a commit. */
    override fun predictions(context: String, limit: Int): List<String> {
        if (!CjkConfig.pinyinPrediction || limit <= 0) return emptyList()
        val tail = CjkContext.hanTail(context)
        if (tail.isEmpty() && !predictsFromAnyText) return emptyList()
        val ngrams = CjkDictionaries.pinyinNgrams
        val history = CjkLearning.store
        val blocked = CjkLearning.adjustFor(NAMESPACE)?.blocked.orEmpty()
        val scores = HashMap<String, Double>()
        var wordContextLength = 0
        var hasCorpusFollowers = false
        fun offer(word: String, score: Double) {
            if (word.isEmpty() || word in blocked) return
            if (score > (scores[word] ?: Double.NEGATIVE_INFINITY)) scores[word] = score
        }
        val points = tail.codePointCount(0, tail.length)
        for (len in minOf(PREDICT_CONTEXT, points) downTo 1) {
            val ending = tail.substring(tail.offsetByCodePoints(tail.length, -len))
            // The user's own habit outranks any corpus.
            history?.followersOf(NAMESPACE, ending)?.forEach { (word, n) -> offer(word, n.toDouble()) }
            val prior = ngrams.unigram(ending)
            if (prior <= 0) continue
            val followers = ngrams.successors(ending, if (len > 1) WORD_FOLLOWER_POOL else SINGLE_CHAR_FOLLOWER_POOL)
            hasCorpusFollowers = hasCorpusFollowers || followers.isNotEmpty()
            if (len > 1 && wordContextLength == 0 && followers.isNotEmpty()) wordContextLength = len
            val backoff = (wordContextLength - len).coerceAtLeast(0) * ln(0.24)
            for ((index, follower) in followers.withIndex()) {
                val (word, count) = follower
                val frequency = ngrams.unigram(word)
                val probability = count.toDouble() / maxOf(count, prior)
                offer(word, ln(probability) + backoff + predictionCommonness(frequency))
                // Only expand well-supported paths from the longest recognised context.
                if (len != maxOf(wordContextLength, 1) || index >= PHRASE_FOLLOWERS ||
                    frequency <= 0 || count < 4 || probability < 0.005 || word in blocked
                ) continue
                for ((next, occurrences) in ngrams.successors(word, PHRASE_FOLLOWERS)) {
                    val nextProbability = occurrences.toDouble() / maxOf(occurrences, frequency)
                    if (next == word || next in blocked || occurrences < 4 || nextProbability < 0.015) continue
                    val phrase = word + next
                    if (phrase.codePointCount(0, phrase.length) !in 3..6 || phrase in blocked ||
                        CjkContext.hanTail(phrase) != phrase
                    ) continue
                    val shortTailPenalty = if (next.codePointCount(0, next.length) == 1) 1.35 else 0.0
                    val score = ln(probability) + ln(nextProbability) + backoff - shortTailPenalty - 0.7
                    offer(phrase, score)
                }
            }
            // The last character inside a recognised word is a poor basis for word completion.
            if (wordContextLength == 0) {
                for ((word, n) in ngrams.completions(ending, limit)) {
                    offer(word.substring(ending.length), ln(n.toDouble() / maxOf(prior, n)) + COMPLETION_COST + backoff)
                }
            }
        }
        if (tail == CjkContext.before) {
            CjkContext.predictions(tail, fallback = !hasCorpusFollowers, limit = limit * 4)
                .forEach { (word, score) -> offer(word, score) }
        }
        val byScore = compareByDescending<Map.Entry<String, Double>> { it.value }.thenBy { it.key }
        return scores.entries.sortedWith(byScore).asSequence().map { it.key }
            .map { HanVariant.traditionalForms(it).first() }
            .filterNot { it in blocked }
            .distinct()
            .take(limit)
            .toList()
    }

    private fun predictionCommonness(frequency: Int): Double = (0.18 * ln1p(frequency / 10_000.0)).coerceAtMost(0.5)

    override fun learnPrediction(context: String, picked: String) {
        val tail = CjkContext.hanTail(context)
        val ngrams = CjkDictionaries.pinyinNgrams
        val pairs = CjkLearning.store?.pairsFor(NAMESPACE).orEmpty()
        val previous = CjkContext.previousWord(tail) { ngrams.unigram(it) > 0 || it in pairs }
            ?: tail.takeIf { it.isNotEmpty() }?.let { it.substring(it.offsetByCodePoints(it.length, -1)) }
            ?: return
        CjkLearning.learnPair(NAMESPACE, previous, picked)
    }


    /**
     * A candidate word, the input chars (keys) it covers, the reading behind it,
     * and the Simplified text the decoder found, which [text] may be the
     * Traditional form of. The candidate menu acts on [source]: that is what
     * the decoder can recognise next time.
     */
    private data class Cand(
        val text: String,
        val consumed: Int,
        val reading: String,
        val source: String,
        /** A [PinyinShortcuts] answer rather than a conversion: never learned or adjusted. */
        val special: Boolean = false,
        val decodedWithoutRepair: Boolean = false,
        val decoderScore: Double? = null,
    )

    private val cache = RankCache<List<Cand>>()
}
