package com.wasimaster.wmkeyboard.core.text

/**
 * The two ways Vietnamese writes the tone of a syllable that ends in oa, oe
 * or uy: on the last vowel (hoà, khoẻ, thuý), the new style, or on the first
 * (hòa, khỏe, thúy), the old one.
 *
 * Both are in everyday use and they are the same word, but not the same
 * characters, so a list that spells it one way misses it typed the other.
 * Everything else is written alike in both: a closed syllable (hoàn), three
 * vowels (ngoài), a marked vowel (thuở) and a `qu` onset (quý), whose u is no
 * part of the rhyme.
 */
object VietnameseTones {

    /** Each vowel of the three endings with no tone, then under the five tones, always in the same order. */
    private val ROWS = listOf("oòóỏõọ", "uùúủũụ", "aàáảãạ", "eèéẻẽẹ", "yỳýỷỹỵ")

    private const val TONES = 6
    private const val O = 0
    private const val U = 1
    private const val A = 2
    private const val E = 3
    private const val Y = 4

    /** The onsets a syllable ending in one of the three can open with, and none at all. */
    private val ONSETS = setOf(
        "", "b", "c", "ch", "d", "đ", "g", "h", "kh", "l", "m", "n", "ng", "nh", "ph", "r", "s", "t", "th", "tr",
        "v", "x",
    )

    /** Every toned syllable the two styles spell differently, lower case: the new spelling and the old. */
    val PAIRS: List<Pair<String, String>> by lazy {
        buildList {
            for (onset in ONSETS) {
                for ((first, second) in listOf(O to A, O to E, U to Y)) {
                    for (tone in 1 until TONES) {
                        add(
                            onset + ROWS[first][0] + ROWS[second][tone] to
                                onset + ROWS[first][tone] + ROWS[second][0],
                        )
                    }
                }
            }
        }
    }

    /**
     * [text] with each syllable the styles differ on spelled in the [old] one
     * or the new one, in the case it is in; [text] itself when that changes
     * nothing. Only whole Vietnamese syllables are moved, so a name such as
     * Zoé keeps its é. NFC in, NFC out.
     */
    fun place(text: String, old: Boolean): String {
        var out: StringBuilder? = null
        for (at in 1..text.lastIndex) {
            if (!endsDifferently(text, at)) continue
            val first = cell(text[at - 1])
            val second = cell(text[at])
            val tone = maxOf(first % TONES, second % TONES)
            if (isOld(first) == old) continue
            val sb = out ?: StringBuilder(text).also { out = it }
            sb.setCharAt(at - 1, letter(first / TONES, if (old) tone else 0, text[at - 1]))
            sb.setCharAt(at, letter(second / TONES, if (old) 0 else tone, text[at]))
        }
        return out?.toString() ?: text
    }

    /** [word] in the style it is not written in, or null when both styles write it alike. */
    fun other(word: String): String? {
        val old = isOldStyle(word) ?: return null
        return place(word, !old)
    }

    /** Whether [word] is written in the old style, or null when both styles write it alike. */
    fun isOldStyle(word: String): Boolean? =
        if (word.length >= 2 && endsDifferently(word, word.lastIndex)) isOld(cell(word[word.lastIndex - 1])) else null

    /** Whether the syllable ending at [at] is one the styles spell differently. */
    private fun endsDifferently(text: String, at: Int): Boolean {
        val second = cell(text[at])
        if (second < 0 || (at < text.lastIndex && text[at + 1].isLetter())) return false
        val first = cell(text[at - 1])
        if (first < 0 || (first % TONES == 0) == (second % TONES == 0)) return false
        val rhyme = when (first / TONES) {
            O -> second / TONES == A || second / TONES == E
            U -> second / TONES == Y
            else -> false
        }
        if (!rhyme) return false
        var start = at - 1
        while (start > 0 && text[start - 1].isLetter()) start--
        return text.substring(start, at - 1).lowercase() in ONSETS
    }

    private fun isOld(first: Int): Boolean = first % TONES != 0

    /** [c]'s row in [ROWS] times [TONES], plus its tone; -1 for any other letter. */
    private fun cell(c: Char): Int {
        val lower = c.lowercaseChar()
        for (row in ROWS.indices) {
            val tone = ROWS[row].indexOf(lower)
            if (tone >= 0) return row * TONES + tone
        }
        return -1
    }

    private fun letter(row: Int, tone: Int, like: Char): Char =
        ROWS[row][tone].let { if (like.isUpperCase()) it.uppercaseChar() else it }
}
