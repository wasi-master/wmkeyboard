package com.wasimaster.wmkeyboard.core.prediction

import java.util.BitSet

/**
 * Fixed text at one byte a letter wherever it is written in at most 256
 * different characters. ART keeps a whole `String` at two bytes a letter as
 * soon as one of them is not ASCII, so 8 words out of English's 7,748
 * offensive ones doubled the size of all of them, and Bangla is always twice
 * as large as it has to be. Text in more characters than that (Korean,
 * Chinese) stays the string it was.
 */
internal class PackedText private constructor(
    /** Letter by letter, the place of each in [symbols]; null when the text is kept as [plain]. */
    private val codes: ByteArray?,
    /** The characters the text uses, ascending. */
    private val symbols: CharArray,
    private val plain: String,
) {
    operator fun get(index: Int): Char =
        if (codes != null) symbols[codes[index].toInt() and 0xFF] else plain[index]

    fun substring(startIndex: Int, endIndex: Int): String =
        if (codes != null) String(CharArray(endIndex - startIndex) { get(startIndex + it) }) else plain.substring(startIndex, endIndex)

    companion object {
        private const val MAX_SYMBOLS = 256

        fun of(text: CharSequence): PackedText {
            val seen = BitSet()
            for (c in text) seen.set(c.code)
            if (seen.cardinality() > MAX_SYMBOLS) return PackedText(null, CharArray(0), text.toString())
            val symbols = CharArray(seen.cardinality())
            var next = seen.nextSetBit(0)
            for (i in symbols.indices) {
                symbols[i] = next.toChar()
                next = seen.nextSetBit(next + 1)
            }
            return PackedText(ByteArray(text.length) { symbols.binarySearch(text[it]).toByte() }, symbols, "")
        }
    }
}
