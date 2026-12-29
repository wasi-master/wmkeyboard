package com.wasimaster.wmkeyboard.ime

import kotlin.math.abs

/**
 * What a swipe up and to the side on backspace covers: [lines] lines up and
 * [units] words or characters along (negative is to the right), as many of
 * those asked for as the text had, and the [length] of the text from there to
 * the cursor.
 */
data class DeletePadReach(val lines: Int, val units: Int, val length: Int)

/**
 * Where the editor drew the left and right edge of each character of the text
 * before the cursor, in its own pixels. NaN for one it said nothing about.
 */
internal class CharacterEdges(val left: FloatArray, val right: FloatArray)

/**
 * Works out where a swipe up and to the side on backspace has got to. Up goes
 * to the place straight above the cursor, as an up arrow does, and the units
 * are counted from there. Pure, so it is tested on the JVM.
 */
internal object DeletePadText {

    /**
     * [text] is the text before the cursor and [wraps] the offsets in it where
     * a wrapped line starts, as in [DeleteLines]. "Straight above" goes by
     * [edges] where the editor gave them, and by the number of characters from
     * the start of the line where it did not. Past the first line it is the
     * start of the text. [back] is the length of the last unit of a text and
     * [ahead] of its first; [grapheme] is the length of its first character.
     */
    fun reach(
        text: CharSequence,
        lines: Int,
        units: Int,
        wraps: Collection<Int>,
        edges: CharacterEdges?,
        back: (CharSequence) -> Int,
        ahead: (CharSequence) -> Int,
        grapheme: (CharSequence) -> Int,
    ): DeletePadReach {
        var at = text.length
        var climbed = 0
        if (lines > 0 && text.isNotEmpty()) {
            val starts = lineStarts(text, wraps)
            val line = starts.lastIndex
            if (lines > line) {
                at = 0
                climbed = line + 1
            } else {
                at = above(text, starts, line - lines, edges, grapheme)
                climbed = lines
            }
        }
        var taken = 0
        while (taken < units && at > 0) {
            val step = back(text.subSequence(0, at))
            if (step <= 0) break
            at = (at - step).coerceAtLeast(0)
            taken++
        }
        while (taken > units && at < text.length) {
            val step = ahead(text.subSequence(at, text.length))
            if (step <= 0) break
            at = (at + step).coerceAtMost(text.length)
            taken--
        }
        return DeletePadReach(climbed, taken, text.length - at)
    }

    private fun lineStarts(text: CharSequence, wraps: Collection<Int>): List<Int> {
        val starts = sortedSetOf(0)
        text.forEachIndexed { i, c -> if (c == '\n') starts += i + 1 }
        wraps.filterTo(starts) { it in 1 until text.length }
        return starts.toList()
    }

    /** The offset on line [target] straight above the cursor, which is on the last line. */
    private fun above(
        text: CharSequence,
        starts: List<Int>,
        target: Int,
        edges: CharacterEdges?,
        grapheme: (CharSequence) -> Int,
    ): Int {
        val from = starts[target]
        // Before the break that ends the line. A wrapped line has none, and the
        // offset it ends at is drawn at the start of the next one, so it stops
        // one character short of that.
        val to = (starts[target + 1] - 1).coerceAtLeast(from)
        val column = text.length - starts.last()
        if (column == 0) return from
        val near = edges?.let { nearest(it, text.length, from, to) } ?: minOf(from + column, to)
        return wholeCharacter(text, from, near, grapheme)
    }

    /** The offset in [from]..[to] drawn nearest under the cursor's place; null when the edges do not say. */
    private fun nearest(edges: CharacterEdges, cursor: Int, from: Int, to: Int): Int? {
        val x = edges.right.getOrNull(cursor - 1)?.takeUnless { it.isNaN() } ?: return null
        var best = from
        var gap = Float.POSITIVE_INFINITY
        for (offset in from..to) {
            // An empty line has no character of its own to ask about.
            if (from == to && offset == from) return from
            val edge = if (offset < to) edges.left[offset] else edges.right[offset - 1]
            if (edge.isNaN()) return null
            if (abs(edge - x) < gap) {
                gap = abs(edge - x)
                best = offset
            }
        }
        return best
    }

    /** [offset], moved back to the start of the character it falls inside. */
    private fun wholeCharacter(text: CharSequence, from: Int, offset: Int, grapheme: (CharSequence) -> Int): Int {
        // Counted from the last space, which no character spans, so a long
        // line is not walked from its start.
        var at = from
        for (i in offset - 1 downTo from) {
            if (text[i] == ' ') {
                at = i + 1
                break
            }
        }
        while (at < offset) {
            val next = at + grapheme(text.subSequence(at, text.length)).coerceAtLeast(1)
            if (next > offset) return at
            at = next
        }
        return at
    }
}
