package com.wasimaster.wmkeyboard.core.input.composer

/**
 * A code → Hanzi table for the shape-based Chinese input methods: 笔画 (stroke
 * order as the digits 1–5) and 倉頡 Cangjie (radical decomposition as the letters
 * a–y). Both encode a character's *appearance* rather than its sound, and both
 * spell exactly one character per code run, so they share this structure and
 * differ only in their alphabet and their on-screen key glyphs.
 *
 * Entries are kept sorted by code so a prefix query is a binary-searched
 * contiguous range rather than a full scan — a table can hold tens of thousands
 * of characters. A `.` in the query is a wildcard (any single code character); a
 * query containing one falls back to a linear pattern scan.
 *
 * Loaded from a downloadable pack; absent, the composer simply offers no
 * candidates. Line format: `code<TAB>hanzi<TAB>freq`.
 *
 * The rows are two runs of text and where each row starts in them, not two
 * strings a row: Wubi's 93,000 rows took 5.6 MB as strings, for as long as the
 * keyboard ran, and take 1.8 MB like this. Row `i` is
 * `codeText[codeAt[i], codeAt[i + 1])` and `wordText[wordAt[i], wordAt[i + 1])`.
 */
class CodeTableDictionary private constructor(
    private val codeText: String,
    private val codeAt: IntArray,
    private val wordText: String,
    private val wordAt: IntArray,
    private val freqs: IntArray,
) {

    private val size: Int get() = freqs.size

    val isEmpty: Boolean get() = size == 0

    private fun codeLength(row: Int): Int = codeAt[row + 1] - codeAt[row]

    private fun code(row: Int): String = codeText.substring(codeAt[row], codeAt[row + 1])

    private fun word(row: Int): String = wordText.substring(wordAt[row], wordAt[row + 1])

    /**
     * Character → the row of its shortest code, built the first time [codeOf] is asked.
     * Pinyin's stroke filter reads the stroke table this way round: it has
     * the characters and wants to know how each one is written.
     */
    private val byWord: Map<String, Int> by lazy {
        val out = HashMap<String, Int>(size * 2)
        for (row in 0 until size) {
            val word = word(row)
            val current = out[word]
            if (current == null || codeLength(row) < codeLength(current)) out[word] = row
        }
        out
    }

    /** The code [word] is written with, or null when the table has no entry for it. */
    fun codeOf(word: String): String? = if (isEmpty) null else byWord[word]?.let(::code)

    /**
     * Characters whose code starts with [pattern], best first: a character whose
     * code is *exactly* what was typed leads, then the rest by frequency.
     *
     * Exactness has to outrank frequency here, because a shape code is a complete
     * spelling of one character rather than a prefix of a word. Ranking on
     * frequency alone buried 二 (code `11`, and rare) 271 places down its own
     * prefix behind common characters that merely start with those two strokes —
     * so typing a character's full code failed to offer it.
     */
    fun candidates(pattern: String, limit: Int = 24): List<String> {
        if (pattern.isEmpty() || isEmpty) return emptyList()
        // A wildcard can start anywhere, so it reads every row; they are rare.
        if ('.' in pattern) return rank(0, size, limit, pattern.length, FEW_ROWS) { matches(it, pattern) }
        return rank(lowerBound(pattern), lowerBound(pattern + '\uFFFF'), limit, pattern.length)
    }

    /**
     * Characters whose code starts with [first] and ends with [last] — Cangjie
     * Quick (速成), which types only the first and last radical of a character
     * instead of all of them. Served from the same table as full Cangjie: no
     * second pack, because Quick is a different *query* over one code set, not a
     * different code set.
     *
     * Costs two binary searches to reach the [first] bucket, then a scan bounded
     * to that one bucket — never the whole table, unlike the wildcard path. A
     * length-1 code matches when its single char is both first and last.
     */
    fun quickCandidates(first: Char, last: Char, limit: Int = 24): List<String> {
        if (isEmpty) return emptyList()
        val lo = lowerBound(first.toString())
        val hi = lowerBound(first.toString() + '￿')
        return rank(lo, hi, limit, room = FEW_ROWS) { codeText[codeAt[it + 1] - 1] == last }
    }

    private fun matches(row: Int, pattern: String): Boolean {
        if (codeLength(row) < pattern.length) return false
        val start = codeAt[row]
        for (j in pattern.indices) {
            val p = pattern[j]
            if (p != '.' && p != codeText[start + j]) return false
        }
        return true
    }

    /**
     * De-duplicated words of the rows in `[lo, hi)` that [accept] takes: rows
     * whose code is [exact] characters long first, each group most-frequent
     * first, and equal frequencies in table order.
     *
     * One key can match thousands of rows, so each is packed into a long whose
     * natural order is that ranking, and the longs are sorted unboxed: a bit
     * for a longer code, the frequency counted down from the top, then the row.
     * [room] is how many to make room for before growing: every row, or
     * [FEW_ROWS] when [accept] turns most of them away.
     */
    private inline fun rank(
        lo: Int,
        hi: Int,
        limit: Int,
        exact: Int = -1,
        room: Int = hi - lo,
        accept: (Int) -> Boolean = { true },
    ): List<String> {
        var keys = LongArray(minOf(hi - lo, room))
        var count = 0
        for (row in lo until hi) {
            if (!accept(row)) continue
            if (count == keys.size) keys = keys.copyOf(count * 2)
            val inexact = if (codeLength(row) == exact) 0L else 1L shl INEXACT_BIT
            keys[count++] = inexact or ((Int.MAX_VALUE.toLong() - freqs[row]) shl ROW_BITS) or row.toLong()
        }
        keys.sort(0, count)
        // One at a time, so only the words that make the list are cut out of the text.
        val out = LinkedHashSet<String>()
        for (i in 0 until count) {
            if (out.size >= limit) break
            out.add(word((keys[i] and ROW_MASK).toInt()))
        }
        return out.toList()
    }

    /** First index whose code is >= [key] (binary search over the sorted codes). */
    private fun lowerBound(key: String): Int {
        var lo = 0
        var hi = size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (compareCode(mid, key) < 0) lo = mid + 1 else hi = mid
        }
        return lo
    }

    /** [String.compareTo] of [row]'s code against [key], without cutting the code out. */
    private fun compareCode(row: Int, key: String): Int {
        val start = codeAt[row]
        val length = codeLength(row)
        for (j in 0 until minOf(length, key.length)) {
            val diff = codeText[start + j] - key[j]
            if (diff != 0) return diff
        }
        return length - key.length
    }

    companion object {
        val EMPTY = CodeTableDictionary("", IntArray(1), "", IntArray(1), IntArray(0))

        /** What [rank] makes room for at first when it reads many rows to keep a few. */
        private const val FEW_ROWS = 1024

        /** Low bits of a [rank] key that hold the row; the frequency has the 32 above them, any Int. */
        private const val ROW_BITS = 30
        private const val ROW_MASK = (1L shl ROW_BITS) - 1

        /** Set in a [rank] key when the row's code is not the length that was asked for. */
        private const val INEXACT_BIT = 62

        /** 笔画 stroke codes: the five stroke classes, as the digits 1–5. */
        val STROKE_CODE: (String) -> Boolean = { code -> code.all { it in '1'..'5' } }

        /** Cangjie codes: at most five of the 24 radical letters a–y. */
        val CANGJIE_CODE: (String) -> Boolean =
            { code -> code.length <= 5 && code.all { it in 'a'..'y' } }

        /** Wubi 86 codes: at most four of the 25 letters a–y; `z` is a wildcard, typed only. */
        val WUBI_CODE: (String) -> Boolean =
            { code -> code.length <= 4 && code.all { it in 'a'..'y' } }

        /**
         * Parses `code<TAB>hanzi<TAB>freq` lines into a sorted table, dropping any
         * row [isValidCode] rejects. Each table passes its own alphabet so a
         * malformed row is discarded at parse time rather than sitting in the
         * index under a code no keystroke can produce — and so a wildcard `.`,
         * which is query-only, can never leak into stored data.
         */
        fun parse(
            lines: Sequence<String>,
            isValidCode: (String) -> Boolean = { true },
        ): CodeTableDictionary {
            data class Row(val code: String, val word: String, val freq: Int)
            val rows = ArrayList<Row>()
            for (raw in lines) {
                val line = raw.trim()
                if (line.isEmpty() || line.startsWith("#")) continue
                val parts = line.split('\t')
                if (parts.size < 2) continue
                val code = parts[0].trim()
                val word = parts[1].trim()
                if (code.isEmpty() || word.isEmpty() || !isValidCode(code)) continue
                rows.add(Row(code, word, parts.getOrNull(2)?.trim()?.toIntOrNull() ?: 0))
            }
            rows.sortBy { it.code }
            val codeText = StringBuilder(rows.sumOf { it.code.length })
            val wordText = StringBuilder(rows.sumOf { it.word.length })
            val codeAt = IntArray(rows.size + 1)
            val wordAt = IntArray(rows.size + 1)
            for ((i, row) in rows.withIndex()) {
                codeText.append(row.code)
                wordText.append(row.word)
                codeAt[i + 1] = codeText.length
                wordAt[i + 1] = wordText.length
            }
            return CodeTableDictionary(
                codeText.toString(), codeAt, wordText.toString(), wordAt, IntArray(rows.size) { rows[it].freq },
            )
        }
    }
}
