package com.wasimaster.wmkeyboard.ime.ui

import com.wasimaster.wmkeyboard.ime.DeletePadReach
import kotlin.math.abs

/**
 * Turns one finger's travel from backspace into lines up and units to the
 * side, for **Swipe up and sideways together**. Pure, so the rules are tested
 * on the JVM; the delete key's pointer loop feeds it.
 *
 * A finger going straight along one axis wobbles on the other, and that wobble
 * must not add up to a line or a character nobody asked for. So the travel is
 * read in pieces of [piecePx], and a piece counts for an axis only when it is
 * at least [AXIS_SHARE] as long as on the other. A diagonal counts for both.
 *
 * A step taken is given back only once the finger is a third of a step back
 * past it, so one resting on the edge does not flicker.
 *
 * @param linePx how far up each line costs
 * @param unitPx how far to the side the next unit costs, given how many there are
 */
internal class DeletePad(
    private val piecePx: Float,
    private val linePx: Float,
    private val unitPx: (Int) -> Float,
) {
    /** Lines above the cursor's own. */
    var lines = 0
        private set

    /** Units to the left of the place above the cursor; negative is to the right of it. */
    var units = 0
        private set

    private var lastX = 0f
    private var lastY = 0f
    private var up = 0f
    private var left = 0f

    /** The finger is [x] and [y] from where it went down. True when [lines] or [units] changed. */
    fun move(x: Float, y: Float): Boolean {
        val dx = x - lastX
        val dy = y - lastY
        if (maxOf(abs(dx), abs(dy)) < piecePx) return false
        lastX = x
        lastY = y
        if (abs(dy) >= abs(dx) * AXIS_SHARE) up = (up - dy).coerceAtLeast(0f)
        if (abs(dx) >= abs(dy) * AXIS_SHARE) left -= dx
        val linesWere = lines
        val unitsWere = units
        lines = settled(lines, up) { linePx * it }
        // On the cursor's own line there is nothing to its right to give back.
        if (lines == 0) left = left.coerceAtLeast(0f)
        units = if (left >= 0f) settled(units.coerceAtLeast(0), left, ::reachOf) else -settled((-units).coerceAtLeast(0), -left, ::reachOf)
        return lines != linesWere || units != unitsWere
    }

    /**
     * The text ran out before what was asked for: takes the travel back to what
     * there was, so the way back does not start with a stretch that does nothing.
     */
    fun limitTo(reach: DeletePadReach) {
        if (reach.lines < lines) {
            lines = reach.lines
            up = linePx * lines
        }
        if (abs(reach.units) < abs(units)) {
            units = reach.units
            left = if (units >= 0) reachOf(units) else -reachOf(-units)
        }
    }

    /** How far [count] units cost altogether. */
    private fun reachOf(count: Int): Float {
        var px = 0f
        for (i in 0 until count) px += unitPx(i)
        return px
    }

    private fun settled(count: Int, px: Float, reach: (Int) -> Float): Int {
        var n = count
        while (px >= reach(n + 1)) n++
        while (n > 0 && px < reach(n) - (reach(n) - reach(n - 1)) / 3f) n--
        return n
    }

    companion object {
        /** About 27 degrees off an axis: nearer to it than that, only that axis counts. */
        const val AXIS_SHARE = 0.5f
    }
}
