package com.wasimaster.wmkeyboard.ime

import java.text.Bidi
import kotlin.math.abs

/**
 * Left and right for a caret the keyboard moves by offsets (#1944).
 *
 * An arrow key goes the way it points on the screen, and the app works out
 * which way that is through the text. A selection the keyboard sets itself is
 * an offset, which only knows before and after: in Arabic or Hebrew the text
 * after the caret is on its left, so adding one for a swipe to the right sent
 * the caret left. Everything here goes by the text around the caret, its
 * line's direction and the run the caret is in, never by the language of the
 * keyboard. A line is what stands between two line breaks, since only the app
 * knows where it wrapped one.
 */

/** Where some steps of the caret end: [chars] from where it was, back when negative, and how many [steps] there was room for. */
internal data class CaretWalk(val chars: Int, val steps: Int)

/**
 * The caret between [before] and [after] moved [delta] steps on the screen, to
 * the left when negative. A whole emoji is one step ([caretStepChars]). Steps
 * with no text left that way are not taken, and with [stopAtBreak] neither is
 * one that would leave the line.
 */
internal fun caretWalk(before: CharSequence, after: CharSequence, delta: Int, stopAtBreak: Boolean = false): CaretWalk = when {
    delta == 0 -> CaretWalk(0, 0)
    before.runsRightToLeft() || after.runsRightToLeft() -> walkOnScreen(before, after, delta, stopAtBreak)
    else -> walkInOrder(if (delta < 0) before else after, delta, stopAtBreak)
}

/** [caretWalk] in text that all runs left to right, where left is back. [text] is the side the caret moves to. */
private fun walkInOrder(text: CharSequence, delta: Int, stopAtBreak: Boolean): CaretWalk {
    val back = delta < 0
    var chars = 0
    var steps = 0
    while (steps < abs(delta) && chars < text.length) {
        val rest = if (back) text.subSequence(0, text.length - chars) else text.subSequence(chars, text.length)
        if (stopAtBreak && isLineBreak(if (back) rest[rest.length - 1] else rest[0])) break
        chars += caretStepChars(rest, 1, back)
        steps++
    }
    return CaretWalk(if (back) -chars else chars, steps)
}

private fun walkOnScreen(before: CharSequence, after: CharSequence, delta: Int, stopAtBreak: Boolean): CaretWalk {
    val text = "$before$after"
    val right = delta > 0
    var at = before.length
    var steps = 0
    var line = ScreenLine(text, at)
    while (steps < abs(delta)) {
        if (at !in line.start..line.end) line = ScreenLine(text, at)
        var to = line.beside(at, right)
        if (to < 0) {
            if (stopAtBreak) break
            // Off the end of a line the way it reads is the next line, off its beginning the one before.
            to = if (right != line.rightToLeft) line.nextStart() else line.previousEnd()
            if (to < 0) break
        }
        at = to
        steps++
    }
    return CaretWalk(at - before.length, steps)
}

/** The line of [text] around offset [at], and where on the screen each of its offsets is drawn. */
private class ScreenLine(private val text: String, at: Int) {
    val start: Int = lineStart(text, at)
    val end: Int = lineEnd(text, at)
    val rightToLeft: Boolean = lineReadsRightToLeft(text, start, end)

    /** For each offset of the line, how many of its characters are drawn to the left of a caret there. */
    private val slots: IntArray = slotsOf(text.substring(start, end), rightToLeft)

    /** Whether a caret may stand at each offset: not inside an emoji, nor in front of a mark drawn on the letter before it. */
    private val stops: BooleanArray = stopsOf(text.substring(start, end))

    /** The offset next to [at] on the screen, or -1 at the edge of the line. */
    fun beside(at: Int, right: Boolean): Int {
        val from = slots[at - start]
        var best = -1
        for (i in slots.indices) {
            if (!stops[i]) continue
            val slot = slots[i]
            if (if (right) slot <= from else slot >= from) continue
            if (best < 0 || (if (right) slot < slots[best] else slot > slots[best])) best = i
        }
        return if (best < 0) -1 else start + best
    }

    fun nextStart(): Int = when {
        end >= text.length -> -1
        text.startsWith("\r\n", end) -> end + 2
        else -> end + 1
    }

    fun previousEnd(): Int = when {
        start <= 0 -> -1
        start >= 2 && text.startsWith("\r\n", start - 2) -> start - 2
        else -> start - 1
    }
}

/**
 * How many characters of [line] are drawn to the left of a caret at each of
 * its offsets. Between two runs of different directions an offset has two
 * places on the screen, and the one beside the run nested less deep is taken,
 * as Android's own text boxes do; the ends of the line count as the line's
 * own direction.
 */
private fun slotsOf(line: String, rightToLeft: Boolean): IntArray {
    val n = line.length
    if (n == 0) return IntArray(1)
    val bidi = Bidi(line, if (rightToLeft) Bidi.DIRECTION_RIGHT_TO_LEFT else Bidi.DIRECTION_LEFT_TO_RIGHT)
    val levels = ByteArray(n) { bidi.getLevelAt(it).toByte() }
    val order = Array<Any>(n) { it }
    Bidi.reorderVisually(levels, 0, order, 0, n)
    val drawnAt = IntArray(n)
    order.forEachIndexed { place, char -> drawnAt[char as Int] = place }
    val base = if (rightToLeft) 1 else 0
    return IntArray(n + 1) { i ->
        val behind = if (i > 0) levels[i - 1].toInt() else base
        val ahead = if (i < n) levels[i].toInt() else base
        when {
            i < n && ahead <= behind -> if (ahead % 2 == 0) drawnAt[i] else drawnAt[i] + 1
            i > 0 && behind <= ahead -> if (behind % 2 == 0) drawnAt[i - 1] + 1 else drawnAt[i - 1]
            // An end of the line against a run that goes the other way.
            else -> if ((i == 0) != rightToLeft) 0 else n
        }
    }
}

private fun stopsOf(line: String): BooleanArray {
    val stops = BooleanArray(line.length + 1)
    var i = 0
    while (i < line.length) {
        stops[i] = i == 0 || Character.getType(line[i]) != Character.NON_SPACING_MARK.toInt()
        // An emoji never starts with a letter, and asking costs a search.
        i += if (line[i].isLetter() || line[i] == ' ') 1 else caretStepChars(line.substring(i), 1, backward = false)
    }
    stops[line.length] = true
    return stops
}

/**
 * Whether the line the caret stands in, between [before] and [after], runs
 * from right to left. [before] has to reach the start of the line to be sure.
 */
internal fun lineReadsRightToLeft(before: CharSequence, after: CharSequence): Boolean {
    if (!before.runsRightToLeft() && !after.runsRightToLeft()) return false
    val text = "$before$after"
    return lineReadsRightToLeft(text, lineStart(text, before.length), lineEnd(text, before.length))
}

/**
 * The direction of the line from [start] to [end], by its first letter. A
 * blank line, or one of digits and marks alone, has none and goes by the text
 * above it, else by the text below: taken for left to right, a blank line in
 * Arabic sent the caret back the way it came.
 */
private fun lineReadsRightToLeft(text: String, start: Int, end: Int): Boolean {
    firstDirection(text, start, end)?.let { return it }
    var from = start
    while (from > 0) {
        val to = from - 1
        from = lineStart(text, to)
        firstDirection(text, from, to)?.let { return it }
    }
    return firstDirection(text, end, text.length) ?: false
}

/** Whether the first letter with a direction from [start] to [end] runs right to left, or null with none there. */
private fun firstDirection(text: String, start: Int, end: Int): Boolean? {
    var i = start
    while (i < end) {
        val c = text.codePointAt(i)
        when (Character.getDirectionality(c)) {
            Character.DIRECTIONALITY_LEFT_TO_RIGHT -> return false
            Character.DIRECTIONALITY_RIGHT_TO_LEFT, Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC -> return true
        }
        i += Character.charCount(c)
    }
    return null
}

private fun lineStart(text: String, at: Int): Int {
    var i = at
    while (i > 0 && !isLineBreak(text[i - 1])) i--
    return i
}

private fun lineEnd(text: String, at: Int): Int {
    var i = at
    while (i < text.length && !isLineBreak(text[i])) i++
    return i
}

internal fun isLineBreak(c: Char): Boolean = c == '\n' || c == '\r' || c == '\u2028' || c == '\u2029'

/**
 * [CaretText.caretMoved] the way it looks on the screen, for the arrows and
 * swipes that move the caret in the keyboard's own boxes: to the left when
 * [delta] is negative, whichever way the text there runs.
 */
internal fun CaretText.caretMovedOnScreen(delta: Int, extend: Boolean = false): CaretText {
    if (delta == 0 || !text.runsRightToLeft()) return caretMoved(delta, extend)
    val before = text.substring(0, at)
    val after = text.substring(at)
    if (hasSelection && !extend) {
        val back = (delta < 0) != lineReadsRightToLeft(before, after)
        return caretAt(if (back) selectionStart else selectionEnd)
    }
    return caretAt(at + caretWalk(before, after, delta).chars, extend)
}
