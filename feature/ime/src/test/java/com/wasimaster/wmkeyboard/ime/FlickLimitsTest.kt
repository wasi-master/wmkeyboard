package com.wasimaster.wmkeyboard.ime

import com.wasimaster.wmkeyboard.core.gesture.GesturePoint
import com.wasimaster.wmkeyboard.core.settings.FlickDistanceRange
import com.wasimaster.wmkeyboard.core.settings.LayoutBehaviorSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

/**
 * Issue #1664: what Flick distance does to the hint and capital flicks, and
 * what they may look like where no glide can start. One pixel is one dp here,
 * on a key of the default size: 48 dp and a 4 dp gap above and below.
 */
class FlickLimitsTest {

    private val keyHeight = 56f

    /** One and a half touch slops, the floor for a flick the glide loop has no part in. */
    private val floor = 12f

    private val loose = FlickLimits.withoutGlide(holdMs = 300L)

    private fun minTravel(flickDistanceDp: Int) = flickMinTravelPx(keyHeight, flickDistanceDp, floor)

    /** A straight stroke up, leaning [degrees] to the right. */
    private fun up(length: Float, degrees: Float = 0f, durationMs: Long = 120L): List<GesturePoint> {
        val radians = Math.toRadians(degrees.toDouble())
        val dx = (sin(radians) * length).toFloat()
        val dy = -(cos(radians) * length).toFloat()
        return (0..6).map { GesturePoint(200f + dx * it / 6, 400f + dy * it / 6, durationMs * it / 6) }
    }

    private fun flick(points: List<GesturePoint>, limits: FlickLimits, flickDistanceDp: Int = 22) =
        keyFlick(points, keyHeight, minTravel(flickDistanceDp), KeyFlickDirection.UP, limits)

    // ---- Flick distance ----

    @Test
    fun `the default flick distance is exactly half a key, at any key height`() {
        assertEquals(LayoutBehaviorSettings().flickDistanceDp.toFloat(), HALF_KEY_FLICK_DISTANCE_DP, 0f)
        for (height in listOf(32f, 41f, 56f, 73.5f, 108f, 333f)) {
            val before = maxOf(height * HINT_FLICK_MIN_TRAVEL_HEIGHTS, floor)
            assertEquals(before, flickMinTravelPx(height, 22, floor), 0f)
        }
    }

    @Test
    fun `flick distance scales the shortest flick and stops at the floor`() {
        assertEquals(12f, minTravel(FlickDistanceRange.first), 0f)
        assertEquals(14f, minTravel(11), 0.01f)
        assertEquals(28f, minTravel(22), 0f)
        assertEquals(56f, minTravel(44), 0.01f)
        assertEquals(61.09f, minTravel(FlickDistanceRange.last), 0.01f)
    }

    @Test
    fun `a longer flick distance still leaves room for a flick beside glide typing`() {
        val longest = minTravel(FlickDistanceRange.last)
        assertTrue(longest < keyHeight * HINT_FLICK_MAX_TRAVEL_HEIGHTS)
        assertTrue(flick(up(length = 70f), FlickLimits.GLIDE, FlickDistanceRange.last))
        assertFalse(flick(up(length = 60f), FlickLimits.GLIDE, FlickDistanceRange.last))
    }

    // ---- each shape, at the slider's lowest, default and highest ----

    /** A stroke, and whether it is a flick at 8, 22 and 48 dp. */
    private fun check(points: List<GesturePoint>, limits: FlickLimits, vararg want: Boolean) {
        val values = listOf(FlickDistanceRange.first, 22, FlickDistanceRange.last)
        assertEquals(want.toList(), values.map { flick(points, limits, it) })
    }

    @Test
    fun `a short quick flick`() {
        // A little over half a key.
        check(up(length = 30f), FlickLimits.GLIDE, true, true, false)
        check(up(length = 30f), loose, true, true, false)
        // Under half a key: only at a shorter Flick distance.
        check(up(length = 20f), loose, true, false, false)
    }

    @Test
    fun `a long quick flick`() {
        // 2.1 keys, which nothing types today.
        check(up(length = 120f), FlickLimits.GLIDE, false, false, false)
        check(up(length = 120f), loose, true, true, true)
    }

    @Test
    fun `a flick that ends on the key above`() {
        // One key up, to the middle of the key there.
        check(up(length = 56f), FlickLimits.GLIDE, true, true, false)
        check(up(length = 56f), loose, true, true, false)
        // With glide typing on it is a word however it is shaped (#859).
        for (limits in listOf(FlickLimits.GLIDE, loose)) {
            assertFalse(keyFlick(up(length = 56f), keyHeight, 28f, KeyFlickDirection.UP, limits) { _, _ -> true })
        }
    }

    @Test
    fun `a slow flick counts until just before the hold`() {
        check(up(length = 70f, durationMs = 250L), FlickLimits.GLIDE, true, true, true)
        check(up(length = 70f, durationMs = 270L), FlickLimits.GLIDE, false, false, false)
        check(up(length = 70f, durationMs = 270L), loose, true, true, true)
        check(up(length = 70f, durationMs = 290L), loose, false, false, false)
    }

    @Test
    fun `a diagonal flick`() {
        check(up(length = 70f, degrees = 29f), FlickLimits.GLIDE, true, true, true)
        check(up(length = 50f, degrees = 40f), FlickLimits.GLIDE, false, false, false)
        // 38 dp of the 50 are upward.
        check(up(length = 50f, degrees = 40f), loose, true, true, false)
        check(up(length = 100f, degrees = 44f), loose, true, true, true)
        // Past 45° it is sideways, which is never a flick.
        check(up(length = 100f, degrees = 46f), loose, false, false, false)
    }

    // ---- taps that slip ----

    @Test
    fun `a tap that slips less than the floor types its letter at every distance`() {
        for (degrees in listOf(0f, 20f, 40f, 45f, 90f)) {
            check(up(length = 11.5f, degrees = degrees), loose, false, false, false)
        }
    }

    @Test
    fun `at the default a tap has to slip half a key upward, as before`() {
        for (degrees in listOf(0f, 15f, 29f, 35f, 44f, 60f)) {
            assertFalse(flick(up(length = 27.5f, degrees = degrees), loose))
        }
    }

    /** 33 dp along the glass, but only 24 of them upward. */
    @Test
    fun `past the glide cone the lean does not count towards the distance`() {
        assertFalse(flick(up(length = 33f, degrees = 44f), loose))
        assertTrue(flick(up(length = 40f, degrees = 44f), loose))
    }

    @Test
    fun `a stroke there and back is still no flick`() {
        val points = listOf(
            GesturePoint(200f, 400f, 0L),
            GesturePoint(200f, 340f, 60L),
            GesturePoint(200f, 370f, 120L),
        )
        assertFalse(flick(points, loose))
    }

    // ---- the limits themselves ----

    @Test
    fun `every flick the glide limits take, the loose ones take too`() {
        for (hold in listOf(100L, 250L, 300L, 3000L)) {
            val limits = FlickLimits.withoutGlide(hold)
            for (length in listOf(28f, 40f, 80f, 112f)) {
                for (degrees in listOf(0f, 15f, 29f)) {
                    for (ms in listOf(40L, 150L, 250L)) {
                        val stroke = up(length, degrees, ms)
                        if (flick(stroke, FlickLimits.GLIDE)) assertTrue(flick(stroke, limits))
                    }
                }
            }
        }
    }

    @Test
    fun `the clock follows the hold between its two ends`() {
        assertEquals(HINT_FLICK_MAX_MS, FlickLimits.withoutGlide(holdMs = 0L).maxMs)
        assertEquals(HINT_FLICK_MAX_MS, FlickLimits.withoutGlide(holdMs = 250L).maxMs)
        assertEquals(280L, FlickLimits.withoutGlide(holdMs = 300L).maxMs)
        assertEquals(LOOSE_FLICK_MAX_MS, FlickLimits.withoutGlide(holdMs = 3000L).maxMs)
    }
}
