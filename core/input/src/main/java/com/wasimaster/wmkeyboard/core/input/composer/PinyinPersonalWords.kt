package com.wasimaster.wmkeyboard.core.input.composer

/**
 * The Chinese words in the user's own dictionary, typed by their pinyin.
 *
 * The personal dictionary holds a word and no reading, so the readings are
 * worked out here ([update]) and handed to the decoder beside the learned
 * picks ([CjkLearning.userData]). Nothing is written to the history: not the
 * words, and not a pick of one ([holds]), so a word taken out of the
 * dictionary is gone from the keyboard too.
 *
 * Any composer that converts through the pinyin table can offer them. One that
 * reads [PinyinLearning.NAMESPACE]'s history has them already; one with a
 * history of its own asks for [apart]. Either way its decode needs
 * [Lattice.UserScope.ALL], and [maxWordUnits] for the longest of them.
 *
 * ### Finding a reading
 *
 * One character can be read several ways, and its commonest reading is often
 * the wrong one: 行 alone is *xing*, in 银行 it is *hang*. So the table's own
 * words are asked before its characters.
 *
 * 1. A word the table lists can be typed already, and is left to it.
 * 2. Otherwise the word is cut into as few of the table's words as it can be,
 *    and those bring their readings: 重庆银行家 is 重庆 + 银行家.
 * 3. A character left over on its own brings every reading about as common as
 *    its commonest. So do the characters of the words in step 2, further
 *    back, because the cut can be wrong: 张长大 is a name, not 张 + 长大.
 *
 * Up to [READINGS] of these are kept per word. A spare reading costs little,
 * since it is only offered to someone who types it. A missing one leaves the
 * word out of reach.
 */
object PinyinPersonalWords {

    /** The reading spaces these are offered in. */
    internal val NAMESPACES = setOf(PinyinLearning.NAMESPACE, T9PinyinComposer.NAMESPACE)

    /** Shortest word worth reading: a single character has no more than the table gives it. */
    private const val MIN_CHARS = 2

    /** Longest word offered. Past this it is a sentence, and a snippet types those. */
    private const val MAX_CHARS = 10

    /**
     * Most words read. Every learned pick copies the whole set to the decoder
     * again: at 2,000 words with a few readings each that took 20 ms or more
     * on a desktop computer.
     */
    private const val MAX_WORDS = 500

    /** Readings kept per word. */
    private const val READINGS = 6

    /** Readings of one of the table's words, and of one character. */
    private const val WORD_READINGS = 2
    private const val CHAR_READINGS = 3

    /** How far below its character's commonest reading another is still tried, on the pack's scale of 1000. */
    private const val CHAR_MARGIN = 250

    /** Frequency to cost: a hundred steps of the pack's logarithmic scale is 1. */
    private const val COST_SCALE = 100.0

    /** What reading a word of the table by its characters costs, against the reading it lists. */
    private const val AGAINST_WORD = 3.0

    /** How far behind a word's best reading another is kept. */
    private const val COST_MARGIN = 6.0

    /** The times a word counts as picked for a reading the table supports, and for one it doesn't. */
    private const val SUPPORTED = 8
    private const val UNSUPPORTED = 1

    /** A set of words, read against one table. */
    private class Read(
        /** Reading → word → times it counts as picked, as [CjkUserHistory] keeps its picks. */
        val readings: Map<String, Map<String, Int>>,
        val words: Set<String>,
        /** Words already in Traditional characters, so never converted to them. */
        val traditional: Set<String>,
    ) {
        val longest: Int = words.maxOfOrNull { it.codePointCount(0, it.length) } ?: 0
    }

    private val NONE = Read(emptyMap(), emptySet(), emptySet())

    @Volatile
    private var read = NONE

    /** Reading → word → times it counts as picked. The same map until [update] changes it. */
    val readings: Map<String, Map<String, Int>> get() = read.readings

    /** [Lattice.Opts.maxWordUnits] for a decode that offers these: longer than usual only while one of them is. */
    val maxWordUnits: Int get() = maxOf(DEFAULT_WORD_UNITS, read.longest)

    private const val DEFAULT_WORD_UNITS = 6

    /**
     * Takes [words], most wanted first, as the words to offer, read against
     * the pinyin table loaded now. Walks the whole table when there is
     * anything to read, so call it off the main thread, and again when the
     * table or the Traditional settings change.
     */
    fun update(words: Collection<String>) {
        val next = read(words, CjkDictionaries.pinyin)
        if (next.readings == read.readings && next.traditional == read.traditional) return
        read = next
        CjkDictionaries.invalidate()
    }

    /** Whether [word] is something [update] could take: Chinese characters only, and neither too short nor too long. */
    fun accepts(word: String): Boolean =
        word.codePointCount(0, word.length) in MIN_CHARS..MAX_CHARS &&
            word.codePoints().allMatch { Character.UnicodeScript.of(it) == Character.UnicodeScript.HAN }

    /**
     * Whether [text], as the decoder wrote it, is or contains one of these
     * words. Text like that is never learned: the word would stay on in the
     * history after it left the dictionary.
     */
    fun holds(text: String): Boolean = read.words.any { it in text }

    /** The words [holds] finds in [text]. */
    fun within(text: String): List<String> = read.words.filter { it in text }

    /** Whether [text] is one of these and stands as it was written, not to be converted. */
    internal fun isTraditional(text: String): Boolean = text in read.traditional

    /** The words and menu answers [apartFor] was made from, and what it was. */
    private class Apart(val readings: Map<String, Map<String, Int>>, val adjust: WordAdjust?, val data: Lattice.UserData?)

    @Volatile
    private var apartFor: Apart? = null

    /**
     * These words and the candidate menu's answers, [adjust], for a composer
     * that keeps its own history and reads no picks out of it. Null when there
     * are no words, and the composer's own data then does.
     */
    fun apart(adjust: WordAdjust?): Lattice.UserData? {
        val readings = read.readings
        if (readings.isEmpty()) return null
        apartFor?.let { if (it.readings === readings && it.adjust === adjust) return it.data }
        val data = Lattice.UserData.of(readings, adjust, null)
        apartFor = Apart(readings, adjust, data)
        return data
    }

    private class Reading(val text: String, val frequency: Int)

    /** A reading, what it costs against the likeliest, and whether the table's own words bear it out. */
    private class Costed(val text: String, val cost: Double, val supported: Boolean = true)

    private fun read(words: Collection<String>, table: ConversionDictionary): Read {
        if (table.isEmpty) return NONE
        val taken = words.asSequence().filter(::accepts).distinct().take(MAX_WORDS).toList()
        if (taken.isEmpty()) return NONE
        val toSimplified = if (CjkConfig.traditionalOutput) simplifiedForms() else emptyMap()
        // As written, then with its Traditional characters looked up as the
        // Simplified ones, which is all the table has.
        val forms = taken.associateWith { word -> listOf(word, simplify(word, toSimplified)).distinct() }
        val table = tableReadings(table, forms.values.flatten())
        val readings = HashMap<String, HashMap<String, Int>>()
        val kept = LinkedHashSet<String>()
        val traditional = HashSet<String>()
        for ((word, spellings) in forms) {
            if (word in table || spellings.any { it != word && it in table && word in HanVariant.traditionalForms(it) }) continue
            val (spelling, found) = spellings.firstNotNullOfOrNull { s ->
                readingsOf(s, table).takeIf { it.isNotEmpty() }?.let { s to it }
            } ?: continue
            for (reading in found) {
                readings.getOrPut(reading.text) { HashMap() }[word] = if (reading.supported) SUPPORTED else UNSUPPORTED
            }
            kept.add(word)
            if (spelling != word) traditional.add(word)
        }
        return if (kept.isEmpty()) NONE else Read(readings, kept, traditional)
    }

    /**
     * Each Traditional character and the first Simplified one OpenCC writes
     * as it, with the Taiwan and Hong Kong forms of it too (里 for 裏 and 裡).
     */
    private fun simplifiedForms(): Map<String, String> {
        val out = HashMap<String, String>()
        HanVariant.s2t.forEach { simplified, values ->
            for (value in values) if (value != simplified) out.putIfAbsent(value, simplified)
        }
        for (regional in listOf(HanVariant.twVariants, HanVariant.hkVariants)) {
            regional.forEach { standard, values ->
                for (value in values) if (value != standard) out.putIfAbsent(value, out[standard] ?: standard)
            }
        }
        return out
    }

    private fun simplify(word: String, toSimplified: Map<String, String>): String =
        if (toSimplified.isEmpty()) word else characters(word).joinToString("") { toSimplified[it] ?: it }

    /** [table]'s readings of every stretch of [words], commonest first. */
    private fun tableReadings(table: ConversionDictionary, words: List<String>): Map<String, List<Reading>> {
        val wanted = HashSet<String>()
        for (word in words) {
            val ends = boundaries(word)
            for (from in ends.indices) for (to in from + 1 until ends.size) wanted.add(word.substring(ends[from], ends[to]))
        }
        val found = HashMap<String, ArrayList<Reading>>()
        for (row in 0 until table.size) {
            val word = table.word(row)
            if (word in wanted) found.getOrPut(word) { ArrayList() }.add(Reading(table.reading(row), table.frequency(row)))
        }
        return found.mapValues { (_, all) ->
            all.sortedWith(compareByDescending<Reading> { it.frequency }.thenBy { it.text }).distinctBy { it.text }
        }
    }

    /** [word]'s likeliest readings, best first. Empty when one of its characters has none. */
    private fun readingsOf(word: String, table: Map<String, List<Reading>>): List<Costed> {
        val pieces = cut(word, table) ?: return emptyList()
        val found = combine(pieces.map { piece -> pieceReadings(piece, table) })
        val best = found.firstOrNull()?.cost ?: return emptyList()
        return found.filter { it.cost <= best + COST_MARGIN }
    }

    /**
     * [word] cut into the fewest of [table]'s words, the more frequent ones
     * where there is a choice. Null when a character is not in it.
     */
    private fun cut(word: String, table: Map<String, List<Reading>>): List<String>? {
        class Cut(val pieces: List<String>, val frequency: Long)

        val ends = boundaries(word)
        val best = arrayOfNulls<Cut>(ends.size)
        best[0] = Cut(emptyList(), 0)
        for (to in 1 until ends.size) {
            for (from in 0 until to) {
                val before = best[from] ?: continue
                val piece = word.substring(ends[from], ends[to])
                val frequency = table[piece]?.first()?.frequency ?: continue
                val next = Cut(before.pieces + piece, before.frequency + frequency)
                val now = best[to]
                if (now == null || next.pieces.size < now.pieces.size ||
                    next.pieces.size == now.pieces.size && next.frequency > now.frequency
                ) {
                    best[to] = next
                }
            }
        }
        return best.last()?.pieces
    }

    private fun pieceReadings(piece: String, table: Map<String, List<Reading>>): List<Costed> {
        val characters = characters(piece)
        if (characters.size == 1) return costed(table.getValue(piece).take(CHAR_READINGS), CHAR_MARGIN)
        val listed = costed(table.getValue(piece).take(WORD_READINGS), Int.MAX_VALUE)
        val single = characters.map { c -> costed(table[c].orEmpty().take(CHAR_READINGS), CHAR_MARGIN) }
        val spelled = combine(single)
            .filter { s -> listed.none { it.text == s.text } }
            .map { Costed(it.text, it.cost + AGAINST_WORD, supported = false) }
        return listed + spelled
    }

    private fun costed(readings: List<Reading>, margin: Int): List<Costed> {
        val best = readings.firstOrNull()?.frequency ?: return emptyList()
        return readings.filter { best - it.frequency <= margin }.map { Costed(it.text, (best - it.frequency) / COST_SCALE) }
    }

    /** The cheapest ways to take one reading from each of [parts] in turn, cheapest first. */
    private fun combine(parts: List<List<Costed>>): List<Costed> {
        var out = listOf(Costed("", 0.0))
        for (part in parts) {
            out = out.flatMap { head -> part.map { Costed(head.text + it.text, head.cost + it.cost, head.supported && it.supported) } }
                .sortedWith(compareBy<Costed> { it.cost }.thenBy { it.text })
                .distinctBy { it.text }
                .take(READINGS)
        }
        return out
    }

    /** Where each character of [word] starts, and its end. */
    private fun boundaries(word: String): IntArray {
        val out = IntArray(word.codePointCount(0, word.length) + 1)
        for (i in 1 until out.size) out[i] = word.offsetByCodePoints(out[i - 1], 1)
        return out
    }

    private fun characters(word: String): List<String> {
        val ends = boundaries(word)
        return List(ends.size - 1) { word.substring(ends[it], ends[it + 1]) }
    }
}
