package com.wasimaster.wmkeyboard.ime.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.exp

/** The compass and level follow their sensor, and rest once they have reached it. */
class SensorChaseTest {

    /** The pull of one frame at 60 a second, as the panels work it out. */
    private val pull = 1f - exp(-10f / 60f)

    @Test
    fun `a heading reaches its target and then rests`() {
        var shown = 20f
        repeat(300) { shown = chaseHeading(shown, 95f, pull) }
        assertEquals(95f, shown, HEADING_REST_DEG)
        assertEquals(shown, chaseHeading(shown, 95f, pull), 0f)
    }

    @Test
    fun `a heading goes the short way over north`() {
        assertTrue(chaseHeading(359f, 1f, pull) > 359f)
        assertTrue(chaseHeading(1f, 359f, pull) < 1f)
        var shown = 350f
        repeat(300) { shown = chaseHeading(shown, 10f, pull) }
        assertEquals(10f, shown, HEADING_REST_DEG)
    }

    @Test
    fun `a gap over north too small to see is left`() {
        assertEquals(359.98f, chaseHeading(359.98f, 0.02f, pull), 0f)
        assertEquals(0.02f, chaseHeading(0.02f, 359.98f, pull), 0f)
    }

    @Test
    fun `a heading stays within the circle`() {
        for (from in 0 until 360 step 7) {
            for (to in 0 until 360 step 11) {
                val next = chaseHeading(from.toFloat(), to.toFloat(), pull)
                assertTrue("$from to $to gave $next", next >= 0f && next < 360f)
            }
        }
    }

    @Test
    fun `gravity reaches its target, rests, and starts again`() {
        var shown = 0f
        repeat(300) { shown = chaseGravity(shown, 9.81f, pull) }
        assertEquals(9.81f, shown, GRAVITY_REST)
        assertEquals(shown, chaseGravity(shown, shown + GRAVITY_REST / 2, pull), 0f)
        assertTrue(chaseGravity(shown, shown + 0.1f, pull) > shown)
    }

    @Test
    fun `the gap gravity rests at is under half of the tenth of a degree shown`() {
        assertTrue(Math.toDegrees(abs(GRAVITY_REST / 9.81f).toDouble()) < 0.05)
    }
}
