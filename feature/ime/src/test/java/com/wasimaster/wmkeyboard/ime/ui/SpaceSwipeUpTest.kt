package com.wasimaster.wmkeyboard.ime.ui

import java.util.Random
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The spacebar's swipe up (#444, #1413) on finger paths made to look like real
 * ones, and the line repeat that #1413's recording set off (#1573).
 *
 * [press] stands in for the key's gesture loop around [SpaceSwipeUpReader]: the
 * hold's timer, the swipe up, then the sideways slots, in the loop's order.
 */
class SpaceSwipeUpTest {

    private enum class Outcome { UP, SIDEWAYS, HOLD, SPACE }

    /** A sample: when, and where from the press, in px. */
    private class Sample(val at: Double, val dx: Float, val dy: Float)

    /** The directions are degrees off straight up, so 90 is flat sideways. */
    private class Swipe(
        val dp: Double,
        val ms: Double,
        val start: Double,
        val turn: Double = 0.0,
        /** How long the finger rests before it sets off. */
        val restMs: Double = 40.0,
        /** How long it stays down once it has stopped. */
        val stayMs: Double = 300.0,
        /** Travel a screen holds back before it reports the first move. */
        val coarseDp: Double = 6.0,
    )

    private fun sample(swipe: Swipe, hz: Int, density: Float, rnd: Random): List<Sample> {
        val steps = 200
        val xs = DoubleArray(steps + 1)
        val ys = DoubleArray(steps + 1)
        for (i in 1..steps) {
            val angle = Math.toRadians(swipe.start + swipe.turn * (i - 0.5) / steps)
            xs[i] = xs[i - 1] + sin(angle) * swipe.dp / steps
            ys[i] = ys[i - 1] - cos(angle) * swipe.dp / steps
        }
        val out = ArrayList<Sample>()
        var t = rnd.nextDouble() * 1000.0 / hz
        while (t <= swipe.restMs + swipe.ms + swipe.stayMs) {
            // The speed of a hand: slow, fast, slow.
            val u = ((t - swipe.restMs) / swipe.ms).coerceIn(0.0, 1.0)
            val k = (u * u * u * (10 + u * (6 * u - 15)) * steps).roundToInt()
            val moving = hypot(xs[k], ys[k]) >= swipe.coarseDp
            val x = if (moving) xs[k] + rnd.nextGaussian() * JITTER_DP else 0.0
            val y = if (moving) ys[k] + rnd.nextGaussian() * JITTER_DP else 0.0
            out.add(Sample(t, (x * density).toFloat(), (y * density).toFloat()))
            t += 1000.0 / hz
        }
        return out
    }

    private fun press(
        path: List<Sample>,
        density: Float,
        holdMs: Double? = null,
        swipeUp: Boolean = true,
        slopDp: Float = 12f,
    ): Outcome {
        val reader = SpaceSwipeUpReader(slopDp * density, 80f * density, 12f * density)
        var holdAt = holdMs ?: Double.MAX_VALUE
        for (s in path) {
            if (s.at >= holdAt) return Outcome.HOLD
            val read = reader.read(s.dx, s.dy)
            if (swipeUp) {
                if (reader.climbed) holdAt = Double.MAX_VALUE
                if (read == SpaceUpRead.OPENS) return Outcome.UP
                if (read == SpaceUpRead.CLIMBING) continue
            }
            if (abs(s.dx) > slopDp * density) return Outcome.SIDEWAYS
        }
        return Outcome.SPACE
    }

    /** Every outcome of [swipe] over the screens, both ways round, a few times each. */
    private fun outcomes(
        swipe: Swipe,
        holdMs: Double? = null,
        swipeUp: Boolean = true,
        slopDp: Float = 12f,
    ): Set<Outcome> = buildSet {
        for (dpi in listOf(320, 420, 560)) for (hz in listOf(60, 90, 120)) for (side in listOf(1, -1)) {
            val rnd = Random(dpi * 1000L + hz + side)
            val mirrored = Swipe(
                swipe.dp, swipe.ms, side * swipe.start, side * swipe.turn, swipe.restMs, swipe.stayMs, swipe.coarseDp,
            )
            repeat(20) {
                val density = dpi / 160f
                add(press(sample(mirrored, hz, density, rnd), density, holdMs, swipeUp, slopDp))
            }
        }
    }

    @Test
    fun `a swipe up opens, fast or slow, straight or curving outwards`() {
        for (ms in listOf(90.0, 200.0, 400.0, 800.0)) for (turn in listOf(0.0, 25.0, 50.0)) {
            assertEquals("$ms ms, turning $turn", setOf(Outcome.UP), outcomes(Swipe(150.0, ms, 10.0, turn)))
        }
    }

    @Test
    fun `it opens with the first move reported late`() {
        assertEquals(setOf(Outcome.UP), outcomes(Swipe(130.0, 120.0, 20.0, coarseDp = 25.0)))
    }

    @Test
    fun `what the hold opens does not take a swipe already on its way up`() {
        // 250 ms is the picker's wait, and the rest before moving is the one in
        // #1413's recording. None of these is 80 dp up by then.
        for (ms in listOf(250.0, 300.0, 400.0)) {
            val swipe = Swipe(120.0, ms, 10.0, 15.0, restMs = 96.0)
            assertEquals("$ms ms", setOf(Outcome.UP), outcomes(swipe, holdMs = 250.0))
        }
    }

    @Test
    fun `without a swipe up the hold is as it was`() {
        val climb = Swipe(120.0, 400.0, 10.0, restMs = 96.0)
        assertEquals(setOf(Outcome.HOLD), outcomes(climb, holdMs = 250.0, swipeUp = false))
    }

    @Test
    fun `a still hold is a hold, with the finger rolling a little any way`() {
        for (direction in 0 until 360 step 30) {
            val roll = Swipe(10.0, 150.0, direction.toDouble(), coarseDp = 1.0, stayMs = 400.0)
            assertEquals("rolling at $direction", setOf(Outcome.HOLD), outcomes(roll, holdMs = 250.0))
        }
    }

    @Test
    fun `a hold and then a swipe up belongs to what the hold opened`() {
        val late = Swipe(120.0, 200.0, 0.0, restMs = 400.0)
        assertEquals(setOf(Outcome.HOLD), outcomes(late, holdMs = 250.0))
    }

    @Test
    fun `a sideways swipe is sideways, rising or flat`() {
        for (start in listOf(50.0, 65.0, 80.0, 90.0)) for (ms in listOf(80.0, 200.0, 600.0)) {
            assertEquals("$start deg, $ms ms", setOf(Outcome.SIDEWAYS), outcomes(Swipe(100.0, ms, start)))
        }
    }

    @Test
    fun `a swipe that starts sideways stays sideways when it bends up`() {
        assertEquals(setOf(Outcome.SIDEWAYS), outcomes(Swipe(150.0, 200.0, 75.0, -75.0)))
    }

    @Test
    fun `a tap that rolls up and a swipe that stops short type a space`() {
        assertEquals(setOf(Outcome.SPACE), outcomes(Swipe(20.0, 50.0, 0.0, stayMs = 0.0, restMs = 0.0), holdMs = 250.0))
        assertEquals(setOf(Outcome.SPACE), outcomes(Swipe(60.0, 150.0, 0.0, stayMs = 0.0)))
    }

    @Test
    fun `the swipe opens with the swipe distance at either end of its range`() {
        for (slop in listOf(6f, 60f)) {
            val swipe = Swipe(130.0, 300.0, 5.0, 10.0, restMs = 96.0)
            assertEquals("$slop dp", setOf(Outcome.UP), outcomes(swipe, holdMs = 250.0, slopDp = slop))
        }
    }

    @Test
    fun `climbed says so past the roll, and only going up`() {
        fun climbed(dx: Float, dy: Float, slop: Float = 40f) =
            SpaceSwipeUpReader(slop, 240f, 36f).apply { read(dx, dy) }.climbed
        assertFalse(climbed(0f, -36f))
        assertTrue(climbed(0f, -37f))
        assertFalse(climbed(50f, -45f))
        assertFalse(climbed(0f, 60f))
        // The swipe distance is the shorter of the two here.
        assertTrue(climbed(0f, -19f, slop = 18f))
    }

    @Test
    fun `the recorded drag does not send lines down`() {
        // Where the touch dot of #1413's recording was from the press, in its
        // own pixels, at 0, 118, 133, 166, 315, 355, 559, 791, 1635, 2897 and
        // 4424 ms. Sideways from the first move, then down to 27 px lower.
        val dots = listOf(
            0f to 0f, -57f to -3f, -79f to -4f, -110f to -5f, -154f to -3f, -169f to 1f,
            -210f to 10f, -266f to 16f, -311f to 18f, -343f to 24f, -343f to 27f,
        )
        val density = 2.625f
        val reader = SpaceSwipeUpReader(12 * density, 80 * density, 12 * density)
        assertTrue(dots.all { (dx, dy) -> reader.read(dx, dy) == SpaceUpRead.ELSEWHERE })
        assertFalse(reader.climbed)

        // The bottom band began a pixel or two under the press.
        val bottomEdge = 2f
        assertEquals("samples in the band", 5, dots.count { (_, dy) -> dy > bottomEdge })
        for ((_, dy) in dots) {
            assertEquals(0, spacePadEdgeLine(dy, 0f, 0f, -600f, bottomEdge, 40 * density))
        }
    }

    @Test
    fun `lines repeat for a finger that went to the edge`() {
        fun line(y: Float, press: Float = 400f, rest: Float = press) =
            spacePadEdgeLine(y, press, rest, topEdge = 60f, bottomEdge = 440f, lineStepPx = 105f)
        assertEquals(-1, line(50f))
        assertEquals(0, line(70f))
        assertEquals(1, line(510f))
        assertEquals(0, line(500f))
        // A press already in the band.
        assertEquals(0, line(600f, press = 445f))
        // A swipe up that came to rest near the top, in the band or just short of it.
        assertEquals(0, line(10f, rest = 55f))
        assertEquals(0, line(50f, rest = 100f))
        // Back down to the bottom edge after it.
        assertEquals(1, line(510f, rest = 100f))
        // And the press it left doesn't hold it off (#1952).
        assertEquals(1, line(450f, rest = 100f))
        assertEquals(0, line(430f, rest = 100f))
    }

    private companion object {
        const val JITTER_DP = 0.25
    }
}
