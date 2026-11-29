package com.wasimaster.wmkeyboard.core.selection

import com.wasimaster.wmkeyboard.core.script.NumeralSystem

/**
 * Digits written in another script, read back as the ASCII ones.
 *
 * `mapDigits` in `Numerals.kt` only goes the other way: it localises what the
 * keyboard commits. This is the inverse, for a selection that arrived in
 * Bengali, Devanagari or Arabic-Indic figures and is wanted as `0-9`. The
 * table is every [NumeralSystem] the keyboard can type, with `Character.digit`
 * behind it for any other Unicode digit (fullwidth, Gujarati, Adlam) so the
 * chip never leaves a figure it recognised half converted.
 *
 * Read by code point, not by char: Warang Citi's digits are outside the BMP,
 * so each is two chars, and all ten share the first of them.
 */
object DigitScripts {

    /** A local digit's code point to its value, for every numeral system the keyboard knows. */
    private val values: Map<Int, Int> = buildMap {
        for (system in NumeralSystem.entries) {
            val digits = system.digits ?: continue
            digits.codePoints().toArray().forEachIndexed { value, codePoint -> put(codePoint, value) }
        }
    }

    /**
     * The lowest code point of any non-ASCII digit (Arabic-Indic zero). Every
     * character below it is answered without a map lookup, which is what
     * keeps the scan over a 4,000-character selection cheap.
     */
    private const val FIRST_FOREIGN = 0x0660

    /** The value of [codePoint] as a digit in any script, or -1. */
    fun digitValue(codePoint: Int): Int {
        if (codePoint in '0'.code..'9'.code) return codePoint - '0'.code
        if (codePoint < FIRST_FOREIGN) return -1
        values[codePoint]?.let { return it }
        return if (Character.isDigit(codePoint)) Character.digit(codePoint, 10) else -1
    }

    /**
     * Whether a digit that is not `0-9` starts at [at] in [text]. False on the
     * second half of one that is two chars, so a char by char scan counts each
     * digit once.
     */
    fun isForeignDigitAt(text: CharSequence, at: Int): Boolean =
        text[at].code >= FIRST_FOREIGN && digitValue(Character.codePointAt(text, at)) >= 0

    /** Whether [text] holds a digit that is not already `0-9`. */
    fun hasForeignDigits(text: CharSequence): Boolean =
        text.indices.any { isForeignDigitAt(text, it) }

    /** [text] with every foreign digit replaced by its ASCII value, or null when there is none. */
    fun toAsciiDigits(text: String): String? {
        if (!hasForeignDigits(text)) return null
        val out = StringBuilder(text.length)
        var at = 0
        while (at < text.length) {
            val codePoint = text.codePointAt(at)
            val value = if (codePoint >= FIRST_FOREIGN) digitValue(codePoint) else -1
            if (value >= 0) out.append('0' + value) else out.appendCodePoint(codePoint)
            at += Character.charCount(codePoint)
        }
        return out.toString()
    }
}
