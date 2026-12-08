package com.wasimaster.wmkeyboard.core.gesture

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

/**
 * A circle drawn on a word's last letter, finished where the decoder can read
 * it (#1727).
 *
 * A loop in the middle of a word is closed by the word itself: the finger goes
 * round the key and crosses its own path on the way to the next letter. One on
 * the last letter is ended by the lift, and a lift seldom waits for the circle
 * to close. The decoder's loop test asks for at least 2.5 times as much path
 * as the loop is wide (`LOOP_RATIO` in `wm-engine`'s `glide/loops.rs`), which
 * a round circle only reaches after about 290 degrees; a circle lifted at
 * three quarters was no mark at all, so "too" came out "to" whatever the loop
 * strength. And the lift sits wherever the circle stopped, often on the edge
 * of the next key down: the last letter is read at the lift, so a circle on
 * the o of "too" that ended below it read as "tool".
 *
 * So a stroke whose last stretch turns at least [OPEN_TURN] within a loop's
 * width gets a short run of samples from the lift to the middle of that
 * stretch: the circle now holds the path the test asks for, and the word ends
 * on the key the circle was drawn around, which is the key the decoder credits
 * the loop to anyway (the nearest to its middle). A stroke that does not end
 * on such a curl is returned as it is. Applied ahead of every engine, beside
 * [GlideOverhang.fold].
 */
object GlideEndLoop {

    /**
     * [path] with its closing curl run in to its middle, or [path] itself.
     * [loopExtent] and [loopMinArc] are the decoder's own, in key widths
     * ([GlideBeam.Tuning.loopExtent], [GlideBeam.Tuning.loopMinArc]); a zero
     * extent is loop reading switched off, and changes nothing.
     */
    @Suppress("ReturnCount", "CyclomaticComplexMethod")
    fun settle(path: List<GesturePoint>, keyWidth: Float, loopExtent: Float, loopMinArc: Float): List<GesturePoint> {
        if (loopExtent <= 0f || keyWidth <= 0f || path.size < MIN_POINTS) return path
        val last = path.last()
        // Walked back from the lift over steps of at least MIN_STEP, summing
        // how far the heading turns, while the stretch stays a loop's width.
        var turn = 0.0
        var bestTurn = 0.0
        var start = -1
        var length = 0.0
        // The stretch's widest span, as the decoder measures a loop: the
        // greatest distance between any two of its samples.
        var extent = 0f
        val kept = ArrayList<GesturePoint>()
        kept.add(last)
        var anchor = last
        var laterHeading = Double.NaN
        var i = path.size - 2
        while (i >= 0) {
            val point = path[i]
            val dx = (anchor.x - point.x) / keyWidth
            val dy = (anchor.y - point.y) / keyWidth
            val step = hypot(dx, dy).toDouble()
            if (step < MIN_STEP) {
                i--
                continue
            }
            var wide = extent
            for (other in kept) wide = maxOf(wide, hypot(other.x - point.x, other.y - point.y) / keyWidth)
            if (wide > loopExtent) break
            extent = wide
            kept.add(point)
            length += step
            val heading = atan2(dy.toDouble(), dx.toDouble())
            if (!laterHeading.isNaN()) turn += wrap(laterHeading - heading)
            laterHeading = heading
            // Where the turning last grew is where the circle began: past it
            // the walk is on the way in to the key, which turns no further.
            if (abs(turn) > bestTurn + TURN_EPSILON) {
                bestTurn = abs(turn)
                start = i
            }
            anchor = point
            i--
        }
        if (bestTurn < OPEN_TURN || start < 0) return path
        val curl = path.subList(start, path.size)
        val cx = curl.sumOf { it.x.toDouble() } / curl.size
        val cy = curl.sumOf { it.y.toDouble() } / curl.size
        val spoke = hypot(cx - last.x, cy - last.y) / keyWidth
        // Too small to be a circle the decoder reads, however it closes.
        if (extent < MIN_EXTENT || length + spoke < loopMinArc) return path
        if (spoke < MIN_STEP) return path
        val steps = maxOf(1, (spoke / SPOKE_STEP).toInt())
        val out = ArrayList<GesturePoint>(path.size + steps)
        out.addAll(path)
        for (k in 1..steps) {
            val f = k.toDouble() / steps
            out.add(
                GesturePoint(
                    (last.x + (cx - last.x) * f).toFloat(),
                    (last.y + (cy - last.y) * f).toFloat(),
                    last.t + k,
                ),
            )
        }
        return out
    }

    /** An angle folded into (−π, π]. */
    private fun wrap(angle: Double): Double {
        var a = angle
        while (a > PI) a -= 2 * PI
        while (a <= -PI) a += 2 * PI
        return a
    }

    /**
     * How far the last stretch has to turn to be a circle the lift cut short:
     * three quarters of one. A hook at the end of a word turns half that; the
     * decoder's own test reads a closed circle from about 290 degrees.
     */
    const val OPEN_TURN = 1.5 * PI

    private const val TURN_EPSILON = 0.05

    /** Shortest step the turning is measured over, in key widths: shorter is the finger's tremor. */
    private const val MIN_STEP = 0.05

    /** Narrowest a circle is read at, in key widths (`MIN_LOOP_EXTENT_SQ` in `glide/loops.rs`). */
    private const val MIN_EXTENT = 0.3

    /** Spacing of the samples run in to the middle, in key widths. */
    private const val SPOKE_STEP = 0.1

    private const val MIN_POINTS = 4
}
