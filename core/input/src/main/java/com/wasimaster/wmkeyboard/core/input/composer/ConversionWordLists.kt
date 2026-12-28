package com.wasimaster.wmkeyboard.core.input.composer

import java.io.File
import java.text.Normalizer
import java.util.UUID
import kotlin.math.ln
import kotlin.math.roundToInt

/**
 * Reads the word lists a user imported for a conversion language as rows of its
 * conversion table, so they reach the candidate strip (#633).
 *
 * An imported list used to land only in the word tries the Latin strip reads,
 * which a conversion IME never asks: a Chinese list did nothing at all, and
 * without the pinyin pack Chinese still converted nothing. A conversion table
 * needs the reading as well as the word, so what a list is worth here depends
 * on whether its lines carry one. Every format people actually have for these
 * languages does:
 *
 * - CC-CEDICT and CC-Canto: `繁體 简体 [pin1 yin1] {jyut6 ping3} /gloss/`;
 * - Rime's `.dict.yaml`: `word<TAB>reading<TAB>weight`, the reading spaced
 *   into syllables, the weight a count or a percentage, below a YAML header;
 * - this app's own pack format, `reading<TAB>word<TAB>freq`;
 * - Mozc and Google Japanese Input's user dictionaries: `よみ<TAB>単語<TAB>品詞`;
 * - SKK dictionaries (`SKK-JISYO.L` and the rest): `よみ /単語/単語;注釈/`;
 * - Canna text dictionaries (alt-cannadic's `.ctd`): `よみ #T35*500 単語 単語 #JN 単語`.
 *
 * The last two are GPL-licensed word lists the app never ships; a user who
 * wants them downloads the file and imports it like any other list.
 *
 * So rather than a parser per format, each line is read by what its fields
 * look like: the word is the field written in the language's own script, the
 * reading is whatever spells a valid reading in the table's alphabet, and the
 * frequency is the first number. A line with no reading is skipped, which is
 * also what drops a YAML header.
 */
object ConversionWordLists {

    /** The alphabet a conversion table's readings are spelled in. */
    enum class Reading { PINYIN, JYUTPING, KANA }

    /** Bump when a list's lines are read or scaled differently, so tables merged by an older version are made again. */
    private const val MERGE_VERSION = 3

    /**
     * What the table merged from [pack] and [lists] is made of, for
     * [ConversionDictionary.Cache]: which files, how long and how old.
     */
    fun mergeStamp(pack: File, lists: List<File>): UUID {
        val parts = lists.map { "${it.name}/${it.length()}/${it.lastModified()}" }
        val sources = "$MERGE_VERSION/${pack.length()}/${pack.lastModified()}\n" + parts.joinToString("\n")
        return UUID.nameUUIDFromBytes(sources.toByteArray())
    }

    /** The languages whose imported lists join a conversion table: one per [Reading]. */
    val languages: List<String> = listOf("zh", "yue", "ja")

    /** The reading space [langId]'s imported lists convert in; null for a language that does not convert. */
    fun readingFor(langId: String): Reading? = when (langId) {
        "zh" -> Reading.PINYIN
        "yue" -> Reading.JYUTPING
        "ja" -> Reading.KANA
        else -> null
    }

    /**
     * Where an imported row's frequency lands on the table it joins: a row
     * with no count of its own takes [typical], and a list's own counts are
     * spread up to [top]. Read off the pack the rows are merged into, since
     * the packs count on very different scales.
     */
    class Scale(val typical: Int, val top: Int) {
        companion object {
            /** For a language with no pack on the device: the pinyin pack's own shape. */
            val DEFAULT = Scale(typical = 40, top = 1000)

            fun of(table: ConversionDictionary): Scale {
                if (table.isEmpty) return DEFAULT
                val top = table.frequencyQuantile(1.0).coerceAtLeast(1)
                return Scale(table.frequencyQuantile(0.5).coerceIn(1, top), top)
            }
        }
    }

    /** One line read, its count not yet scaled. */
    private class Parsed(val reading: String, val word: String, val count: Long?, val percent: Int?)

    /** The rows of one list, scaled onto [scale]. */
    fun rows(lines: Sequence<String>, reading: Reading, scale: Scale = Scale.DEFAULT): List<ConversionDictionary.Row> {
        val parsed = ArrayList<Parsed>()
        var maxCount = 0L
        for (raw in lines) {
            for (line in parse(raw, reading)) {
                parsed.add(line)
                line.count?.let { maxCount = maxOf(maxCount, it) }
            }
        }
        val spread = ln(1.0 + maxCount)
        return parsed.map { line ->
            val count = line.count
            when {
                // A list's own counts keep their order, compressed onto the
                // table's range so its commonest word sits with the pack's.
                count != null && spread > 0 -> ConversionDictionary.Row(
                    line.reading, line.word,
                    (scale.top * ln(1.0 + count) / spread).roundToInt().coerceIn(1, scale.top),
                    raises = true,
                )
                // Rime's percentages say how often a character takes this
                // reading rather than how common it is: 的 is `de 99%` and
                // `di 1%`. They scale the typical row down, never up.
                line.percent != null -> ConversionDictionary.Row(
                    line.reading, line.word, (scale.typical * line.percent / PERCENT).coerceAtLeast(1),
                )
                else -> ConversionDictionary.Row(line.reading, line.word, scale.typical)
            }
        }
    }

    /** How many rows [lines] hold, for the settings screen's count. */
    fun count(lines: Sequence<String>, reading: Reading): Int = lines.sumOf { parse(it, reading).size }

    /** The words of one line with their reading; empty when it carries none. */
    private fun parse(raw: String, reading: Reading): List<Parsed> {
        val line = raw.trim()
        // `;` opens a comment in SKK dictionaries, `#` everywhere else.
        if (line.isEmpty() || line.startsWith("#") || line.startsWith(";")) return emptyList()
        if (reading == Reading.KANA) {
            // A Gboard dictionary's row for a word with no shortcut: the word
            // stands where the reading would, and its language after it.
            if (raw.startsWith('\t')) return emptyList()
            skk(line)?.let { return it }
            canna(line)?.let { return it }
        }
        return listOfNotNull(cedict(line, reading) ?: plain(line, reading))
    }

    /** One line in the shape of the formats the class comment lists, or null when it carries no word with a reading. */
    private fun plain(line: String, reading: Reading): Parsed? {
        // Tabs when the line has them, since a Rime reading is spaced into
        // syllables; whitespace otherwise.
        val fields = if ('\t' in line) line.split('\t') else line.split(WHITESPACE)
        var word: String? = null
        val spelled = StringBuilder()
        var count: Long? = null
        var percent: Int? = null
        // Whether the field before this one was the reading.
        var afterReading = false
        for (field in fields.map { it.trim() }) {
            val straightAfter = afterReading
            afterReading = false
            if (field.isEmpty()) continue
            val number = field.toLongOrNull() ?: field.takeIf(DECIMAL::matches)?.toDouble()?.toLong()
            if (number != null) {
                if (count == null && percent == null) count = number.coerceAtLeast(0)
                continue
            }
            if (field.endsWith('%')) {
                val pct = field.dropLast(1).toDoubleOrNull()
                if (pct != null) {
                    if (count == null && percent == null) percent = pct.roundToInt().coerceIn(0, PERCENT)
                    continue
                }
            }
            // In kana both columns are kana, and the reading comes first.
            val asReading = if (reading == Reading.KANA && spelled.isNotEmpty()) null else readingOf(field, reading)
            if (asReading != null && (reading != Reading.KANA || word == null)) {
                spelled.append(asReading)
                afterReading = true
                continue
            }
            val ascii = reading == Reading.KANA && straightAfter && isAsciiWord(field) &&
                !LOCALE.matches(field) && !spells(field, spelled)
            if (word == null && (isWord(field) || ascii)) {
                word = field
            }
        }
        val w = word ?: return null
        if (spelled.isEmpty()) return null
        return Parsed(spelled.toString(), w, count, percent)
    }

    /**
     * An SKK dictionary line, `よみ /単語/単語;注釈/`: every candidate under its
     * reading, its annotation dropped. Only the okuri-nasi half has whole
     * words; an okuri-ari reading ends in a Latin letter (`あきらk /明/`) and
     * its candidates are stems, so those lines read as no reading and are
     * skipped. A candidate SKK computes with a Lisp form (`(concat ...)`)
     * has no fixed text and is skipped too. Null when the line is not SKK.
     */
    private fun skk(line: String): List<Parsed>? {
        val match = SKK.matchEntire(line) ?: return null
        val spelled = kanaReading(match.groupValues[1].replace("う゛", "ゔ")) ?: return emptyList()
        return match.groupValues[2].split('/').mapNotNull { candidate ->
            val word = candidate.substringBefore(';').trim()
            word.takeIf { it.isNotEmpty() && !it.startsWith("(") && isJapaneseWord(it) }?.let { Parsed(spelled, it, null, null) }
        }
    }

    /**
     * A Canna text dictionary line (alt-cannadic's `gcanna.ctd`): the reading,
     * then parts of speech each followed by its words, `#T35*500 愛 藍 #JN 相`,
     * a part of speech's `*number` being its words' frequency. Only the parts
     * of speech in [CANNA_WHOLE_WORDS] are read: under a verb or an adjective
     * Canna lists the stem, which is no word by itself. A personal name in
     * `g_fname.t` carries its reading lengths (`#_4小野坂_3昌也`), which are
     * dropped. Null when the line is not Canna.
     */
    private fun canna(line: String): List<Parsed>? {
        val fields = line.split(WHITESPACE)
        if (fields.size < 2 || !fields[1].startsWith("#")) return null
        val spelled = kanaReading(fields[0].replace("う゛", "ゔ")) ?: return emptyList()
        val out = ArrayList<Parsed>()
        var count: Long? = null
        var whole = false
        for (field in fields.drop(1)) {
            if (field.startsWith("#_")) {
                val name = field.drop(1).replace(CANNA_NAME_LENGTHS, "")
                if (isWord(name)) out += Parsed(spelled, name, null, null)
            } else if (field.startsWith("#")) {
                whole = CANNA_WHOLE_WORDS.matches(field.substringBefore('*'))
                count = field.substringAfter('*', "").toLongOrNull()?.coerceAtLeast(0)
            } else if (whole && isJapaneseWord(field)) {
                out += Parsed(spelled, field, count, null)
            }
        }
        return out
    }

    /**
     * A CC-CEDICT or CC-Canto line: Traditional, Simplified, the pinyin in
     * brackets and, in CC-Canto, the Jyutping in braces.
     *
     * Pinyin takes the Simplified form, the one the pinyin pack lists — the
     * Traditional output setting turns it into the other — and Jyutping takes
     * the Traditional one its own pack is written in.
     */
    private fun cedict(line: String, reading: Reading): Parsed? {
        val match = CEDICT.find(line) ?: return null
        val (traditional, simplified, pinyin, jyutping) = match.destructured
        val word = if (reading == Reading.JYUTPING) traditional else simplified
        val spelled = when (reading) {
            Reading.PINYIN -> readingOf(pinyin, reading)
            Reading.JYUTPING -> jyutping.takeIf { it.isNotBlank() }?.let { readingOf(it, reading) }
            Reading.KANA -> null
        } ?: return null
        if (!isWord(word)) return null
        return Parsed(spelled, word, null, null)
    }

    /**
     * [field] as a reading in [reading]'s alphabet, or null when it is not
     * one. Pinyin loses its tone digits and tone marks and spells ü as `v`, the
     * way the packs do; Jyutping loses its tone digits; katakana is read as
     * the hiragana the kana pack is keyed by. Syllable spaces and apostrophes
     * go — the packs key a reading as one run of letters.
     */
    private fun readingOf(field: String, reading: Reading): String? = when (reading) {
        Reading.PINYIN -> latinReading(
            field.lowercase()
                .replace("u:", "v")
                .replace(Regex("[üǖǘǚǜ]"), "v"),
        )
        Reading.JYUTPING -> latinReading(field.lowercase())
        Reading.KANA -> kanaReading(field)
    }

    private fun latinReading(field: String): String? {
        val bare = Normalizer.normalize(field, Normalizer.Form.NFD)
        val out = StringBuilder(bare.length)
        for (c in bare) {
            when {
                c in 'a'..'z' -> out.append(c)
                // Tone digits, tone marks and the separators between syllables.
                c.isDigit() || Character.getType(c) == Character.NON_SPACING_MARK.toInt() -> Unit
                c == ' ' || c == '\'' || c == '-' || c == '·' || c == '・' || c == ',' || c == '，' -> Unit
                else -> return null
            }
        }
        return out.toString().takeIf { it.isNotEmpty() }
    }

    /**
     * [field] as the hiragana a Japanese reading is keyed by, katakana folded
     * and spaces gone; null when anything but kana is in it.
     */
    fun kanaReading(field: String): String? {
        val out = StringBuilder(field.length)
        for (c in field) {
            when (c) {
                in HIRAGANA, 'ー', 'ゔ' -> out.append(c)
                in KATAKANA -> out.append(c - KATAKANA_TO_HIRAGANA)
                ' ', '　' -> Unit
                else -> return null
            }
        }
        return out.toString().takeIf { it.isNotEmpty() }
    }

    /** A word in a language with its own script: something past ASCII in it, and short enough to be one. */
    private fun isWord(field: String): Boolean =
        field.length <= MAX_WORD_LENGTH && field.any { it.code > ASCII_END } && field.none { it.isWhitespace() }

    /**
     * A Japanese word written in ASCII alone, `orz`, `OK` or `(^w^)` (#2022).
     * Only straight after the line's kana reading, which is what tells such a
     * word from a column of something else. A lone symbol is a placeholder.
     */
    private fun isAsciiWord(field: String): Boolean =
        field.length <= MAX_WORD_LENGTH && field.none { it.isWhitespace() } &&
            (field.length > 1 || field.first().isLetterOrDigit())

    /** Whether [field] is only [kana] in romaji, `ai` beside あい: a vocabulary list's column, not a word. */
    private fun spells(field: String, kana: CharSequence): Boolean =
        field.all { it in 'a'..'z' || it == '\'' || it == '-' } && shortened(Kana.toHiragana(field)) == shortened(kana)

    /** [kana] with its long vowels short, since romaji often leaves them out: `tokyo` for とうきょう. */
    private fun shortened(kana: CharSequence): String = buildString {
        for (c in kana) if (c != 'う' && c != 'ー' && lastOrNull() != c) append(c)
    }

    private fun isJapaneseWord(field: String): Boolean =
        field.isNotEmpty() && (isWord(field) || isAsciiWord(field))

    /**
     * Canna's parts of speech whose entries are whole words, going by what
     * alt-cannadic files under each: `T00` to `T37` nouns and the words made
     * from them (愛, 藍色, 上がり, 甘やか), people (`JN`), companies (`KK`) and
     * places (`CN`), single kanji (`KJ`), adverbs (`F04`, `F14`), and words
     * like 大いなる (`RT`) and 南無 (`CJ`). `T5` is none of these: it is a verb.
     */
    private val CANNA_WHOLE_WORDS = Regex("#(?:T[0-3][0-9]|F[0-9][0-9]|JN|KK|CN|KJ|RT|CJ)")
    private val CANNA_NAME_LENGTHS = Regex("[_0-9]")
    private val SKK = Regex("""^(\S+) /(.*)/$""")
    private val CEDICT = Regex("""^(\S+)\s+(\S+)\s+\[([^\]]*)\]\s*(?:\{([^}]*)\})?""")
    private val WHITESPACE = Regex("\\s+")
    private val DECIMAL = Regex("""[+-]?[0-9]+\.[0-9]+""")

    /** A language tag, the last column of a Gboard dictionary. */
    private val LOCALE = Regex("[a-z]{2,3}[-_][A-Z]{2}")
    private val HIRAGANA = 'ぁ'..'ゖ'
    private val KATAKANA = 'ァ'..'ヶ'
    private const val KATAKANA_TO_HIRAGANA = 0x60
    private const val ASCII_END = 0x7F
    private const val MAX_WORD_LENGTH = 32
    private const val PERCENT = 100
}
