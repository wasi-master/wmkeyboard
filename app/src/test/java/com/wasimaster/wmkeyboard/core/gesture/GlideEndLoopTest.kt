package com.wasimaster.wmkeyboard.core.gesture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * A circle on a word's last letter that the lift cut short is run in to its
 * middle, so the decoder reads it as a circle and the word ends on its key
 * (#1727).
 */
class GlideEndLoopTest {

    private val keyWidth = 60f
    private val extent = GlideBeam.Tuning.DEFAULT.loopExtent
    private val minArc = GlideBeam.Tuning.DEFAULT.loopMinArc

    /** A straight walk from (x0, y) to (x1, y), a sample every [step] px. */
    private fun walk(x0: Float, x1: Float, y: Float, step: Float = 6f): List<GesturePoint> {
        val n = ((x1 - x0) / step).toInt()
        return List(n + 1) { GesturePoint(x0 + it * step, y, it * 8L) }
    }

    /**
     * [path] carried on round a circle of [radius] px whose edge it reaches
     * at its last sample, for [turns] of a full turn, then lifted.
     */
    private fun curl(path: List<GesturePoint>, radius: Float, turns: Double): List<GesturePoint> {
        val end = path.last()
        // Arriving left to right, the circle sits above the arrival point and
        // is drawn anticlockwise on screen: up, back over, down and round.
        val cx = end.x
        val cy = end.y - radius
        val samples = (turns * 48).toInt()
        val start = PI / 2
        return path + List(samples) { k ->
            val a = start - (k + 1) * 2 * PI / 48
            GesturePoint(
                (cx + radius * cos(a)).toFloat(),
                (cy + radius * sin(a)).toFloat(),
                end.t + (k + 1) * 8L,
            )
        }
    }

    @Test
    fun `a stroke with no curl at its end is left as it is`() {
        val path = walk(30f, 300f, 40f)
        assertSame(path, GlideEndLoop.settle(path, keyWidth, extent, minArc))
    }

    @Test
    fun `a hook at the end is not a circle`() {
        val path = curl(walk(30f, 300f, 40f), radius = 0.3f * keyWidth, turns = 0.5)
        assertSame(path, GlideEndLoop.settle(path, keyWidth, extent, minArc))
    }

    @Test
    fun `a circle lifted at three quarters ends at its middle`() {
        val radius = 0.3f * keyWidth
        val path = curl(walk(30f, 300f, 40f), radius, turns = 0.8)
        val settled = GlideEndLoop.settle(path, keyWidth, extent, minArc)
        assertTrue(settled.size > path.size)
        assertEquals(path, settled.subList(0, path.size))
        val last = settled.last()
        // The middle of the curl: the circle's centre, give or take the
        // samples on the way in that the walk back counted with it.
        assertTrue(hypot(last.x - 300f, last.y - (40f - radius)) < 0.2f * keyWidth)
        // Times keep rising, so nothing reads the run-in as a pause.
        assertTrue(settled.zipWithNext().all { (a, b) -> b.t >= a.t })
    }

    @Test
    fun `a circle wider than a loop may be is left alone`() {
        val path = curl(walk(30f, 300f, 40f), radius = 0.6f * keyWidth, turns = 0.8)
        assertSame(path, GlideEndLoop.settle(path, keyWidth, extent, minArc))
    }

    @Test
    fun `loops switched off change nothing`() {
        val path = curl(walk(30f, 300f, 40f), radius = 0.3f * keyWidth, turns = 0.8)
        assertSame(path, GlideEndLoop.settle(path, keyWidth, loopExtent = 0f, loopMinArc = minArc))
    }
}
