package com.wasimaster.wmkeyboard.ime.ui

import com.wasimaster.wmkeyboard.core.layout.FlickDirection
import com.wasimaster.wmkeyboard.core.layout.Key
import com.wasimaster.wmkeyboard.core.layout.KeyAction
import com.wasimaster.wmkeyboard.core.layout.SwipeDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** When one finger on the letters is a board swipe (gap list item 44). */
class OneFingerSwipeTrackerTest {

    private fun tracker() = OneFingerSwipeTracker(claimPx = 100f, windowMs = 300L)

    @Test
    fun `a quick straight swipe is claimed and read at the lift`() {
        val t = tracker()
        t.track(1, 0f, 0f, pressed = true, uptimeMs = 0)
        assertFalse(t.track(1, -40f, 5f, pressed = true, uptimeMs = 60))
        assertTrue(t.track(1, -120f, 10f, pressed = true, uptimeMs = 120))
        assertNull("not until the finger is up", t.result())
        t.track(1, -150f, 12f, pressed = false, uptimeMs = 160)
        assertEquals(SwipeDirection.LEFT, t.result())
    }

    @Test
    fun `each direction reads as itself`() {
        for ((dx, dy, want) in listOf(
            Triple(0f, -150f, SwipeDirection.UP),
            Triple(0f, 150f, SwipeDirection.DOWN),
            Triple(150f, 0f, SwipeDirection.RIGHT),
        )) {
            val t = tracker()
            t.track(1, 0f, 0f, pressed = true, uptimeMs = 0)
            t.track(1, dx, dy, pressed = true, uptimeMs = 100)
            t.track(1, dx, dy, pressed = false, uptimeMs = 120)
            assertEquals(want, t.result())
        }
    }

    @Test
    fun `a tap that rolls onto the next key is never claimed`() {
        val t = tracker()
        t.track(1, 0f, 0f, pressed = true, uptimeMs = 0)
        t.track(1, 40f, 0f, pressed = true, uptimeMs = 50)
        t.track(1, 40f, 0f, pressed = false, uptimeMs = 80)
        assertTrue(t.abandoned)
        assertNull(t.result())
    }

    @Test
    fun `a hold that later drifts is not a swipe`() {
        val t = tracker()
        t.track(1, 0f, 0f, pressed = true, uptimeMs = 0)
        t.track(1, 5f, 0f, pressed = true, uptimeMs = 400)
        assertTrue(t.abandoned)
        assertFalse(t.track(1, 200f, 0f, pressed = true, uptimeMs = 450))
    }

    @Test
    fun `a slow drag that gets there late is not a swipe`() {
        val t = tracker()
        t.track(1, 0f, 0f, pressed = true, uptimeMs = 0)
        t.track(1, 60f, 0f, pressed = true, uptimeMs = 200)
        assertFalse(t.track(1, 150f, 0f, pressed = true, uptimeMs = 500))
        assertTrue(t.abandoned)
    }

    @Test
    fun `a diagonal is no direction`() {
        val t = tracker()
        t.track(1, 0f, 0f, pressed = true, uptimeMs = 0)
        assertFalse(t.track(1, 100f, 100f, pressed = true, uptimeMs = 100))
        assertTrue(t.abandoned)
    }

    @Test
    fun `a second finger before the claim gives the touch up`() {
        val t = tracker()
        t.track(1, 0f, 0f, pressed = true, uptimeMs = 0)
        t.track(2, 300f, 0f, pressed = true, uptimeMs = 30)
        assertTrue(t.abandoned)
    }

    @Test
    fun `abandoning after the claim changes nothing`() {
        val t = tracker()
        t.track(1, 0f, 0f, pressed = true, uptimeMs = 0)
        t.track(1, 0f, 150f, pressed = true, uptimeMs = 100)
        t.abandon()
        assertFalse(t.abandoned)
        t.track(1, 0f, 160f, pressed = false, uptimeMs = 120)
        assertEquals(SwipeDirection.DOWN, t.result())
    }

    // ---- a distance for each direction (#1666) ----

    /** Left and right at 40, up and down at the usual 64, as with both flicks on. */
    private fun shortSideways(unbound: SwipeDirection? = null) = OneFingerSwipeTracker(64f, 300L) { direction ->
        when (direction) {
            unbound -> Float.POSITIVE_INFINITY
            SwipeDirection.LEFT, SwipeDirection.RIGHT -> 40f
            SwipeDirection.UP, SwipeDirection.DOWN -> 64f
        }
    }

    @Test
    fun `each direction is claimed at its own distance`() {
        val left = shortSideways()
        left.track(1, 0f, 0f, pressed = true, uptimeMs = 0)
        assertFalse(left.track(1, -39f, 0f, pressed = true, uptimeMs = 40))
        assertTrue(left.track(1, -40f, 0f, pressed = true, uptimeMs = 60))
        val up = shortSideways()
        up.track(1, 0f, 0f, pressed = true, uptimeMs = 0)
        assertFalse(up.track(1, 0f, -60f, pressed = true, uptimeMs = 40))
        assertFalse("still waiting, not given up", up.abandoned)
        assertTrue(up.track(1, 0f, -64f, pressed = true, uptimeMs = 60))
    }

    @Test
    fun `a short swipe has time to straighten before the usual distance`() {
        val t = shortSideways()
        t.track(1, 0f, 0f, pressed = true, uptimeMs = 0)
        assertFalse(t.track(1, -32f, 28f, pressed = true, uptimeMs = 40))
        assertFalse(t.abandoned)
        assertTrue(t.track(1, -50f, 30f, pressed = true, uptimeMs = 60))
    }

    @Test
    fun `a direction with no action is given up at the usual distance`() {
        val t = shortSideways(unbound = SwipeDirection.LEFT)
        t.track(1, 0f, 0f, pressed = true, uptimeMs = 0)
        assertFalse(t.track(1, -50f, 0f, pressed = true, uptimeMs = 40))
        assertFalse(t.abandoned)
        assertFalse(t.track(1, -64f, 0f, pressed = true, uptimeMs = 60))
        assertTrue(t.abandoned)
        assertNull(t.result())
    }

    @Test
    fun `a short swipe left that curls up stays a swipe left`() {
        val t = shortSideways()
        t.track(1, 0f, 0f, pressed = true, uptimeMs = 0)
        assertTrue(t.track(1, -42f, 0f, pressed = true, uptimeMs = 60))
        t.track(1, -40f, -45f, pressed = true, uptimeMs = 90)
        t.track(1, -40f, -45f, pressed = false, uptimeMs = 100)
        assertEquals(SwipeDirection.LEFT, t.result())
    }

    /** With one distance for every direction the way it ended up heading wins, as before. */
    @Test
    fun `at one distance the last heading is the direction`() {
        val t = tracker()
        t.track(1, 0f, 0f, pressed = true, uptimeMs = 0)
        assertTrue(t.track(1, -110f, 0f, pressed = true, uptimeMs = 60))
        t.track(1, -40f, -45f, pressed = true, uptimeMs = 90)
        t.track(1, -40f, -45f, pressed = false, uptimeMs = 100)
        assertEquals(SwipeDirection.UP, t.result())
    }

    @Test
    fun `only a plain letter key starts one`() {
        // The symbols pages, where the setting lets it start on any key that types (#1981).
        assertTrue(startsOneFingerSwipe(Key("1"), symbols = true))
        assertTrue(startsOneFingerSwipe(Key(label = "<", flick = mapOf(FlickDirection.UP to ">")), symbols = true))
        assertFalse(startsOneFingerSwipe(Key("⇧", action = KeyAction.Shift), symbols = true))
        val flat: (SwipeDirection) -> Float = { 64f }
        val beside = flat.besideFlicks(Key(label = "<", flick = mapOf(FlickDirection.UP to ">")))
        assertEquals(64f, beside(SwipeDirection.LEFT), 0f)
        assertEquals(64f, beside(SwipeDirection.RIGHT), 0f)
        assertTrue(beside(SwipeDirection.UP).isInfinite())
        val diagonal = flat.besideFlicks(Key(label = "<", flick = mapOf(FlickDirection.UP_LEFT to ">")))
        assertTrue(diagonal(SwipeDirection.LEFT).isInfinite())
        assertEquals(64f, diagonal(SwipeDirection.RIGHT), 0f)
        assertTrue(startsOneFingerSwipe(Key("a")))
        assertFalse(startsOneFingerSwipe(Key("1")))
        assertFalse(startsOneFingerSwipe(Key(",")))
        assertFalse(startsOneFingerSwipe(Key("", action = KeyAction.Space)))
        assertFalse(startsOneFingerSwipe(Key("⇧", action = KeyAction.Shift)))
        assertFalse(
            "a key with flick arms owns its own swipes",
            startsOneFingerSwipe(Key(label = "a", flick = mapOf(FlickDirection.UP to "A"))),
        )
    }
}
