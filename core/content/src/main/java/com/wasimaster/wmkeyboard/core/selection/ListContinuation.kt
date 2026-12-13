package com.wasimaster.wmkeyboard.core.selection

/**
 * Enter on a list line in any app (#694): the next line starts with the next
 * marker, the way the Notes editor already does it (`NotesLogic.enter` in the
 * IME). `- `, `* `, `+ ` and `• ` carry on as they are, `1. ` and `1) ` count
 * on, a Markdown task box (`- [x] `) carries on as an empty one, and so does
 * a `☐ ` box. A number counts on in the digits it is written in, whatever the
 * keyboard's language: `১. ` is followed by `২. ` (#1831), and `১। ` by `২। `,
 * the danda being how Bangla and Hindi often number.
 *
 * Enter on an item with nothing in it ends the list instead: the marker goes
 * and no line break is typed, which is how every editor lets you out of one.
 *
 * Numbers stop at three digits so a line that opens with a year (`2024. was
 * long`) is not read as item two thousand and twenty-four.
 */
object ListContinuation {

    sealed interface Step {
        /** Type the line break, then [marker]. */
        data class Continue(val marker: String) : Step

        /** Delete the [length] characters before the caret, the empty item's marker, and type nothing else. */
        data class End(val length: Int) : Step
    }

    // Built on first use: each compiled Regex holds native ICU sets for the
    // life of the process, about 17 KB across this file's patterns.
    private val ITEM by lazy { Regex("""^([ \t]*)(?:([-*+•])([ \t]+\[[ xX]])?|(\p{Nd}{1,3})([.)।])|([☐☑☒]))([ \t]+)""") }

    /**
     * The number after [number], in the digits its last one is written in. One
     * digit script is ten code points in a row, so a digit less its value is
     * that script's zero; outside the BMP too (Warang Citi).
     */
    fun nextNumber(number: String): String {
        var value = 0
        var zero = '0'.code
        var i = 0
        while (i < number.length) {
            val digit = number.codePointAt(i)
            val amount = Character.digit(digit, 10).coerceAtLeast(0)
            value = value * 10 + amount
            zero = digit - amount
            i += Character.charCount(digit)
        }
        return buildString { for (c in (value + 1).toString()) appendCodePoint(zero + (c - '0')) }
    }

    /**
     * What Enter does with the caret after [lineBefore] and in front of
     * [lineAfter], both cut at the line's own breaks. Null when the line is not
     * a list item, or the caret sits inside the marker: a plain line break.
     */
    fun onEnter(lineBefore: String, lineAfter: String): Step? {
        val match = ITEM.find(lineBefore) ?: return null
        val marker = match.value
        if (lineBefore.substring(marker.length).isBlank() && lineAfter.isBlank()) {
            return Step.End(lineBefore.length)
        }
        val g = match.groupValues
        val indent = g[1]
        val gap = g[7]
        val next = when {
            g[2].isNotEmpty() && g[3].isNotEmpty() -> "${g[2]} [ ]"
            g[2].isNotEmpty() -> g[2]
            g[4].isNotEmpty() -> nextNumber(g[4]) + g[5]
            else -> "☐"
        }
        return Step.Continue(indent + next + gap)
    }

    /**
     * What is left of [marker] to type once the line break is in, when the
     * app's own editor may already have started the new line: Google Keep,
     * and editors like it, carry a list on by themselves, and a second marker
     * made `- - bar` (#1738). [lineStart] is what the field now has in front
     * of the caret on the new line, [lineBefore] the line Enter was pressed on.
     *
     *  - Nothing there: the whole marker, as always.
     *  - The app's own marker there: nothing.
     *  - Only indentation there (an editor that indents by itself): the
     *    marker without its own indentation.
     *  - Anything else, or the line Enter was pressed on, which is a field
     *    that has not caught up with the line break yet: the whole marker.
     */
    fun markerAfterApp(marker: String, lineStart: String, lineBefore: String): String {
        if (lineStart.isEmpty() || lineStart == lineBefore) return marker
        if (lineStart.isBlank()) {
            val indent = marker.takeWhile { it == ' ' || it == '\t' }
            return if (lineStart == indent) marker.substring(indent.length) else marker.trimStart()
        }
        val own = ITEM.find(lineStart) ?: return marker
        return if (own.value.length == lineStart.length) "" else marker
    }
}
