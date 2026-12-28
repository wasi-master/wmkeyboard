package com.wasimaster.wmkeyboard.ime

/**
 * How far the delete-line keys and swipes reach (#1162), shared by the delete
 * itself and by its preview (#1248), so what is selected is what goes.
 *
 * Backward, one step takes the caret's line up to its start, or, with the
 * caret already at a line's start, the line above and the break that ends it.
 * Forward, the rest of the line, then the break and the line below.
 *
 * A line is a run of text between line breaks, unless [wraps] say where the
 * editor wrapped a long paragraph onto more lines (competitor gap list item
 * 16): each wrap is then a line boundary too, so one long message is taken a
 * drawn line at a time. A wrap is the offset in the text where a wrapped line
 * starts; one that falls on a hard line start changes nothing.
 */
internal object DeleteLines {

    /**
     * How many lines a finger out on a delete-line arm asks for (#1684): the
     * first as the arm is reached, at [slopPx] from the down, and one more
     * for each further [stepPx] of [travelPx] along the arm. Coming back
     * gives them back, down to the first. A timer used to add them instead,
     * a line every half second or so whatever the finger did, so the swipe
     * sat on one line for a beat and then ran on past the one it was after.
     */
    fun linesForTravel(travelPx: Float, slopPx: Float, stepPx: Float): Int {
        if (stepPx <= 0f) return 1
        return 1 + ((travelPx - slopPx) / stepPx).toInt().coerceAtLeast(0)
    }

    /**
     * How far ([dx], [dy]), in screen pixels from the down, reaches along an
     * arm pointing at [compassDegrees] (up 0°, clockwise), so a diagonal arm
     * a layout gave a line delete is measured along its own bearing.
     */
    fun travelAlong(compassDegrees: Float, dx: Float, dy: Float): Float {
        val radians = Math.toRadians(compassDegrees.toDouble())
        return (dx * kotlin.math.sin(radians) - dy * kotlin.math.cos(radians)).toFloat()
    }

    /**
     * Characters one step takes from [text]: the text before the caret when
     * going back, after it when going forward. 0 when there is nothing.
     * [wraps] are offsets into [text] where a drawn line starts.
     */
    fun step(text: CharSequence, forward: Boolean, wraps: Collection<Int> = emptyList()): Int {
        if (text.isEmpty()) return 0
        return if (forward) {
            // The nearest line end past the caret: the next break (past the
            // one the caret sits on, which the step takes with it), the end,
            // or a wrap before either. A wrap straight after a break is that
            // line's own start, not a wrap inside it.
            val newline = if (text[0] == '\n') text.indexOf('\n', 1) else text.indexOf('\n')
            val hard = if (newline < 0) text.length else newline
            wraps.filter { it in 1 until hard && text[it - 1] != '\n' }.minOrNull() ?: hard
        } else {
            // The nearest line start before the caret's end: after a break or
            // at a wrap, and the text's own start.
            val length = text.length
            val trimmed = if (text[length - 1] == '\n') length - 1 else length
            var start = text.subSequence(0, trimmed).lastIndexOf('\n') + 1
            wraps.filter { it in (start + 1) until length }.maxOrNull()?.let { start = it }
            length - start
        }
    }

    /**
     * The whole line the caret is on (#1296), as how much of [before] and of
     * [after] goes: the line and the break that ends it, or, on the last line,
     * the break in front of it, so no empty line is left either way.
     */
    fun whole(before: CharSequence, after: CharSequence): Pair<Int, Int> {
        val back = before.length - (before.lastIndexOf('\n') + 1)
        val end = after.indexOf('\n')
        return when {
            end >= 0 -> back to end + 1
            back < before.length -> back + 1 to after.length
            else -> back to after.length
        }
    }

    /**
     * How far 1, 2, 3... steps reach into [text], up to [lines] of them, in
     * characters from the caret. Shorter than [lines] once the text runs out.
     */
    fun reach(text: CharSequence, lines: Int, forward: Boolean, wraps: Collection<Int> = emptyList()): List<Int> {
        val out = ArrayList<Int>(lines.coerceAtLeast(0))
        var taken = 0
        while (out.size < lines && taken < text.length) {
            val step = if (forward) {
                step(text.subSequence(taken, text.length), true, wraps.map { it - taken }.filter { it > 0 })
            } else {
                val end = text.length - taken
                step(text.subSequence(0, end), false, wraps.filter { it < end })
            }
            if (step <= 0) break
            taken += step
            out += taken
        }
        return out
    }
}
