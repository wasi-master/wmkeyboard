package com.wasimaster.wmkeyboard.ime.ui

import com.wasimaster.wmkeyboard.core.gesture.GesturePoint
import com.wasimaster.wmkeyboard.core.layout.KeyAction
import com.wasimaster.wmkeyboard.core.layout.KeyAlternate
import com.wasimaster.wmkeyboard.core.layout.SwipeDirection
import com.wasimaster.wmkeyboard.core.settings.FlickDistanceRange
import com.wasimaster.wmkeyboard.core.settings.GestureSettings
import com.wasimaster.wmkeyboard.core.settings.LayoutBehaviorSettings
import com.wasimaster.wmkeyboard.core.settings.OneFingerDelete
import com.wasimaster.wmkeyboard.core.settings.OneFingerDistanceRange
import com.wasimaster.wmkeyboard.ime.FlickLimits
import com.wasimaster.wmkeyboard.ime.KeyFlickDirection
import com.wasimaster.wmkeyboard.ime.flickMinTravelPx
import com.wasimaster.wmkeyboard.ime.keyFlick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

/**
 * Issue #1666: how far a one-finger swipe goes in each direction, and which
 * gesture a stroke is when the hint and capital flicks are on too. One pixel
 * is one dp, on a key of the default size: 56 dp tall with its gaps.
 */
class OneFingerSwipeClaimsTest {

    private val keyHeight = 56f
    private val flickFloor = 12f
    private val bothFlicks = LayoutBehaviorSettings(hintFlick = true, capitalFlick = true)

    private fun claims(
        distanceDp: Int = 64,
        behavior: LayoutBehaviorSettings = LayoutBehaviorSettings(),
        bindings: Map<SwipeDirection, KeyAlternate> = emptyMap(),
        rowPages: Boolean = false,
        keyHeightPx: Float = keyHeight,
    ) = oneFingerClaims(
        gesture = GestureSettings(oneFingerDistanceDp = distanceDp, oneFingerBindings = bindings),
        behavior = behavior,
        dpPx = 1f,
        keyHeightPx = keyHeightPx,
        flickFloorPx = flickFloor,
        rowPages = rowPages,
    )

    @Test
    fun `at the defaults every direction is the usual 64 dp, whatever else is on`() {
        assertEquals(OneFingerSwipeClaimDp, GestureSettings().oneFingerDistanceDp.toFloat(), 0f)
        for (behavior in listOf(LayoutBehaviorSettings(), bothFlicks)) {
            for (rowPages in listOf(false, true)) {
                for (height in listOf(32f, 56f, 108f, 200f)) {
                    val claim = claims(behavior = behavior, rowPages = rowPages, keyHeightPx = height)
                    for (direction in SwipeDirection.entries) assertEquals(64f, claim(direction), 0f)
                }
            }
        }
    }

    @Test
    fun `a shorter distance counts every way while nothing shorter lives there`() {
        val claim = claims(distanceDp = 40)
        for (direction in SwipeDirection.entries) assertEquals(40f, claim(direction), 0f)
    }

    @Test
    fun `up and down keep the usual distance while their own flick is on`() {
        val capital = claims(distanceDp = 40, behavior = LayoutBehaviorSettings(capitalFlick = true))
        assertEquals(64f, capital(SwipeDirection.UP), 0f)
        assertEquals(40f, capital(SwipeDirection.DOWN), 0f)
        assertEquals(40f, capital(SwipeDirection.LEFT), 0f)
        val hint = claims(distanceDp = 40, behavior = LayoutBehaviorSettings(hintFlick = true))
        assertEquals(40f, hint(SwipeDirection.UP), 0f)
        assertEquals(64f, hint(SwipeDirection.DOWN), 0f)
        // The lowercase flick (#2025) keeps the same room, beside the capital too.
        val lower = claims(
            distanceDp = 40,
            behavior = LayoutBehaviorSettings(capitalFlick = true, lowercaseFlick = true),
        )
        assertEquals(64f, lower(SwipeDirection.DOWN), 0f)
        assertEquals(64f, lower(SwipeDirection.UP), 0f)
        assertEquals(40f, lower(SwipeDirection.RIGHT), 0f)
    }

    @Test
    fun `a longer flick distance moves the swipe out by as much`() {
        val longest = bothFlicks.copy(flickDistanceDp = FlickDistanceRange.last)
        val more = flickMinTravelPx(keyHeight, FlickDistanceRange.last, flickFloor) - keyHeight / 2
        assertEquals(64f + more, claims(distanceDp = 40, behavior = longest)(SwipeDirection.UP), 0.01f)
        assertEquals(40f, claims(distanceDp = 40, behavior = longest)(SwipeDirection.LEFT), 0f)
        val shortest = bothFlicks.copy(flickDistanceDp = FlickDistanceRange.first)
        assertEquals(64f, claims(distanceDp = 40, behavior = shortest)(SwipeDirection.UP), 0f)
        // A swipe set longer than that stays where it was set.
        val longSwipe = claims(distanceDp = 96, behavior = bothFlicks)
        assertEquals(96f, longSwipe(SwipeDirection.UP), 0f)
    }

    @Test
    fun `a row with pages keeps its shorter swipe left and right`() {
        val claim = claims(distanceDp = 40, rowPages = true)
        assertTrue(claim(SwipeDirection.LEFT) > RowSwipeClaimDp)
        assertEquals(64f, claim(SwipeDirection.RIGHT), 0f)
        assertEquals(40f, claim(SwipeDirection.UP), 0f)
    }

    @Test
    fun `a direction with no action is never a swipe`() {
        val off = mapOf(SwipeDirection.UP to KeyAlternate(KeyAction.None))
        val claim = claims(distanceDp = 40, bindings = off)
        assertTrue(claim(SwipeDirection.UP).isInfinite())
        assertEquals(40f, claim(SwipeDirection.DOWN), 0f)
    }

    // ---- which gesture a stroke is ----

    private enum class Is { SWIPE, FLICK, NEITHER }

    /**
     * A stroke [length] long, [degrees] clockwise from straight up, put to the
     * two loops in the grid's order: the swipe first, as the finger moves, and
     * the flicks at the lift for what it did not claim.
     */
    private fun read(
        length: Float,
        degrees: Float,
        behavior: LayoutBehaviorSettings = bothFlicks,
        distanceDp: Int = OneFingerDistanceRange.first,
        bindings: Map<SwipeDirection, KeyAlternate> = emptyMap(),
        durationMs: Long = 120L,
    ): Pair<Is, SwipeDirection?> {
        val radians = Math.toRadians(degrees.toDouble())
        val points = (0..24).map { i ->
            GesturePoint(
                (sin(radians) * length * i / 24).toFloat(),
                -(cos(radians) * length * i / 24).toFloat(),
                durationMs * i / 24,
            )
        }
        val usual = maxOf(OneFingerSwipeClaimDp, distanceDp.toFloat())
        val tracker = OneFingerSwipeTracker(usual, OneFingerSwipeWindowMs, claims(distanceDp, behavior, bindings))
        for (p in points) tracker.track(1, p.x, p.y, pressed = true, uptimeMs = p.t)
        val last = points.last()
        tracker.track(1, last.x, last.y, pressed = false, uptimeMs = last.t)
        tracker.result()?.let { return Is.SWIPE to it }
        val limits = FlickLimits.withoutGlide(holdMs = 300L)
        val least = flickMinTravelPx(keyHeight, behavior.flickDistanceDp, flickFloor)
        return when {
            keyFlick(points, keyHeight, least, KeyFlickDirection.UP, limits) -> Is.FLICK to SwipeDirection.UP
            keyFlick(points, keyHeight, least, KeyFlickDirection.DOWN, limits) -> Is.FLICK to SwipeDirection.DOWN
            else -> Is.NEITHER to null
        }
    }

    @Test
    fun `a swipe left or right is never a flick, at any length`() {
        for (length in listOf(12f, 28f, 39f, 41f, 64f, 120f)) {
            for (degrees in listOf(56f, 70f, 90f, 110f, 124f, 236f, 270f, 304f)) {
                assertFalse("$length dp at ${degrees}°", read(length, degrees).first == Is.FLICK)
            }
        }
        assertEquals(Is.SWIPE to SwipeDirection.LEFT, read(41f, 270f))
        assertEquals(Is.SWIPE to SwipeDirection.RIGHT, read(41f, 90f))
    }

    @Test
    fun `up and down, a short stroke is the flick and a long one the swipe`() {
        for ((degrees, direction) in listOf(0f to SwipeDirection.UP, 180f to SwipeDirection.DOWN)) {
            assertEquals(Is.NEITHER to null, read(27f, degrees))
            assertEquals(Is.FLICK to direction, read(30f, degrees))
            assertEquals(Is.FLICK to direction, read(62f, degrees))
            assertEquals(Is.SWIPE to direction, read(66f, degrees))
        }
    }

    @Test
    fun `with lowercase on the swipe down, a short stroke is the letter and a long one the action`() {
        val both = LayoutBehaviorSettings(capitalFlick = true, lowercaseFlick = true)
        assertEquals(Is.FLICK to SwipeDirection.DOWN, read(40f, 180f, behavior = both))
        assertEquals(Is.SWIPE to SwipeDirection.DOWN, read(66f, 180f, behavior = both))
        assertEquals(Is.FLICK to SwipeDirection.UP, read(40f, 0f, behavior = both))
        assertEquals(Is.SWIPE to SwipeDirection.LEFT, read(40f, 270f, behavior = both))
    }

    @Test
    fun `a stroke that leans off every swipe can still be a flick`() {
        assertEquals(Is.FLICK to SwipeDirection.UP, read(100f, 40f))
        assertEquals(Is.NEITHER to null, read(100f, 50f))
    }

    @Test
    fun `the flick always has room, however far Flick distance is set`() {
        for (dp in FlickDistanceRange) {
            val behavior = bothFlicks.copy(flickDistanceDp = dp)
            val least = flickMinTravelPx(keyHeight, dp, flickFloor)
            assertEquals("at $dp dp", Is.FLICK to SwipeDirection.UP, read(least + 30f, 0f, behavior))
        }
    }

    @Test
    fun `with no action up, a flick up can go as far as it likes`() {
        val off = mapOf(SwipeDirection.UP to KeyAlternate(KeyAction.None))
        assertEquals(Is.FLICK to SwipeDirection.UP, read(120f, 0f, bindings = off))
        assertEquals(Is.SWIPE to SwipeDirection.LEFT, read(120f, 270f, bindings = off))
    }

    /** #1822: deleting as the finger goes needs no action on either side, and leaves up and down alone. */
    @Test
    fun `left and right are swipes while they delete and put back, whatever they are bound to`() {
        val nothing = SwipeDirection.entries.associateWith { KeyAlternate(KeyAction.None) }
        for (unit in OneFingerDelete.entries) {
            val claim = oneFingerClaims(
                gesture = GestureSettings(oneFingerBindings = nothing, oneFingerDelete = unit),
                behavior = LayoutBehaviorSettings(),
                dpPx = 1f,
                keyHeightPx = keyHeight,
                flickFloorPx = flickFloor,
                rowPages = false,
            )
            val sideways = if (unit == OneFingerDelete.OFF) Float.POSITIVE_INFINITY else 64f
            assertEquals(sideways, claim(SwipeDirection.LEFT), 0f)
            assertEquals(sideways, claim(SwipeDirection.RIGHT), 0f)
            assertEquals(Float.POSITIVE_INFINITY, claim(SwipeDirection.UP), 0f)
        }
    }

    // ---- taps that slide ----

    /**
     * The key types its letter when the finger lifts up to half a key outside
     * it, so one that lands in the middle and slides a whole key sideways can
     * still be a tap. That is 32 dp on a phone 320 dp wide and 36 on one of 360.
     */
    @Test
    fun `a tap from the middle of a key that still types is never a swipe from 40 dp up`() {
        for (keyWidth in listOf(32f, 36f, 39f)) {
            for (degrees in listOf(90f, 270f)) {
                assertEquals(Is.NEITHER to null, read(keyWidth, degrees, distanceDp = 40))
            }
        }
    }

    @Test
    fun `the default clears the furthest slip glide typing allows for, on every phone width`() {
        for (keyWidth in listOf(32f, 36f, 39f, 41f)) {
            assertTrue(GestureSettings().oneFingerDistanceDp >= keyWidth * GLIDE_SLIP_REACH_WIDTHS)
        }
    }

    /** The lower end is opted into (#1666): a short flick of the thumb, less than a key wide. */
    @Test
    fun `at the shortest distance a short swipe counts, and up and down still leave room for the flicks`() {
        assertEquals(24, OneFingerDistanceRange.first)
        for ((degrees, direction) in listOf(90f to SwipeDirection.RIGHT, 270f to SwipeDirection.LEFT)) {
            assertEquals(Is.NEITHER to null, read(23f, degrees))
            assertEquals(Is.SWIPE to direction, read(25f, degrees))
        }
        assertEquals(Is.FLICK to SwipeDirection.UP, read(40f, 0f))
        assertEquals(Is.FLICK to SwipeDirection.DOWN, read(40f, 180f))
        assertEquals(Is.SWIPE to SwipeDirection.UP, read(25f, 0f, behavior = LayoutBehaviorSettings()))
        assertEquals(64f, claims(distanceDp = 24, rowPages = true)(SwipeDirection.LEFT), 0f)
    }

    @Test
    fun `the default is inside the range`() {
        assertTrue(GestureSettings().oneFingerDistanceDp in OneFingerDistanceRange)
    }

    @Test
    fun `a swipe that gets there after the window is a hold`() {
        val usual = OneFingerSwipeClaimDp.toInt()
        assertEquals(Is.NEITHER to null, read(64f, 270f, distanceDp = usual, durationMs = 700L))
    }
}
