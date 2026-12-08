package com.wasimaster.wmkeyboard.ime.ui

import androidx.compose.ui.geometry.Rect
import com.wasimaster.wmkeyboard.core.gesture.GesturePoint
import com.wasimaster.wmkeyboard.core.gesture.KeyCenter
import com.wasimaster.wmkeyboard.ime.GlidePin
import com.wasimaster.wmkeyboard.ime.GlidePins
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Picking a word and gliding on (#1639): which word a finger came back down
 * with, and where the next one starts. Driven through [GlidePickerState], as
 * the pointer loop drives it, with made-up points and times.
 *
 * The words sit where the overlay puts them for a 100 px key: a first row one
 * key above the finger, its middle word a quarter of a key higher, and a
 * second row above that.
 */
class GlideCarryTest {

    private companion object {
        const val KEY = 100f
        const val ANCHOR_X = 300f
        const val ANCHOR_Y = 400f
        const val PAUSE = 175L
        const val RADIUS = 20f
        const val SLOP = 15f

        val LEFT = Rect(140f, 260f, 230f, 340f)
        val MIDDLE = Rect(250f, 235f, 350f, 315f)
        val RIGHT = Rect(370f, 260f, 460f, 340f)
        val ABOVE = Rect(250f, 145f, 350f, 225f)

        val WORDS = listOf("left", "middle", "right", "above")
    }

    private fun opened(on: Boolean = true, second: Boolean = false): GlidePickerState = GlidePickerState().apply {
        carry.reset()
        open(if (second) WORDS else WORDS.take(3), 4, ANCHOR_X, ANCHOR_Y, KEY)
        carry.opened(ANCHOR_Y, on)
        place(0, LEFT)
        place(1, MIDDLE)
        place(2, RIGHT)
        if (second) place(3, ABOVE)
    }

    /** The words each of [moves], an x, a y and a time, came down with. */
    private fun GlidePickerState.moves(vararg moves: Triple<Float, Float, Long>): List<String> =
        moves.mapNotNull { (x, y, t) -> carriedOff(x, y, t) }

    private fun at(x: Float, y: Float, t: Long) = Triple(x, y, t)

    // ---- which word ----

    @Test
    fun `onto a word and back down picks it, once clear below every word`() {
        val picker = opened()
        assertNull(picker.carriedOff(300f, 280f, 100))
        assertNull("off the word, but still beside its neighbours", picker.carriedOff(300f, 330f, 110))
        assertNull("exactly on the line", picker.carriedOff(300f, 365f, 120))
        assertEquals("middle", picker.carriedOff(300f, 366f, 130))
    }

    @Test
    fun `straight down without a word never picks one`() {
        val picker = opened()
        assertTrue(picker.moves(at(300f, 420f, 100), at(305f, 480f, 120), at(305f, 620f, 160)).isEmpty())
        picker.track(305f, 620f, KEY)
        assertEquals("and is still the cancel", GlideVerdict.Cancel, picker.verdict())
    }

    @Test
    fun `up between two words and down again picks neither`() {
        assertTrue(opened().moves(at(240f, 330f, 100), at(240f, 270f, 120), at(240f, 420f, 160)).isEmpty())
    }

    @Test
    fun `moving along the row takes the word it ends on, however briefly`() {
        val picked = opened().moves(
            at(190f, 300f, 100), at(300f, 290f, 110), at(420f, 300f, 120), at(420f, 390f, 130),
        )
        assertEquals(listOf("right"), picked)
    }

    @Test
    fun `a side word is picked with the finger leaving past the row's end`() {
        // A key far out to the side: the way there leaves the word by its edge.
        assertEquals(listOf("left"), opened().moves(at(190f, 300f, 100), at(120f, 330f, 110), at(60f, 370f, 120)))
    }

    @Test
    fun `going up through the first row to the second takes the second`() {
        val picked = opened(second = true).moves(
            at(300f, 290f, 100), at(300f, 180f, 110), at(300f, 230f, 130), at(120f, 370f, 160),
        )
        assertEquals(listOf("above"), picked)
    }

    @Test
    fun `a word only passed on the way down does not replace the one chosen`() {
        val picked = opened(second = true).moves(
            at(400f, 170f, 100), at(300f, 180f, 110),
            // Down through the first row's middle word and out under it.
            at(300f, 245f, 130), at(300f, 300f, 150), at(300f, 380f, 170),
        )
        assertEquals(listOf("above"), picked)
    }

    @Test
    fun `a word come down onto is taken once the finger stays on it`() {
        val settle = GlideCarry.SETTLE_MS
        val down = arrayOf(at(300f, 180f, 100), at(300f, 250f, 200))
        // A still finger sends nothing, so the stay is measured at the move that ends it.
        assertEquals(
            listOf("above"),
            opened(second = true).moves(*down, at(300f, 380f, 200 + settle - 1)),
        )
        assertEquals(
            listOf("middle"),
            opened(second = true).moves(*down, at(300f, 380f, 200 + settle)),
        )
    }

    @Test
    fun `from a word come down onto, sideways takes the next one at once`() {
        val picked = opened(second = true).moves(
            at(300f, 180f, 100), at(300f, 290f, 130), at(400f, 300f, 150), at(400f, 380f, 170),
        )
        assertEquals(listOf("right"), picked)
    }

    @Test
    fun `a little above the words keeps the word, and well above lets it go`() {
        val top = MIDDLE.top
        val over = top - KEY * GlideCarry.LET_GO_KEYS
        assertEquals(
            listOf("middle"),
            opened().moves(at(300f, 280f, 100), at(300f, over, 110), at(300f, 290f, 120), at(300f, 380f, 130)),
        )
        val let = opened()
        assertTrue(
            "passing back down over the words does not pick one either",
            let.moves(at(300f, 280f, 100), at(300f, over - 1f, 110), at(300f, 290f, 120), at(300f, 380f, 130)).isEmpty(),
        )
        assertTrue("and now it is the cancel", let.moves(at(300f, 520f, 150)).isEmpty())
        let.track(300f, 520f, KEY)
        assertEquals(GlideVerdict.Cancel, let.verdict())
    }

    @Test
    fun `a word let go of can be taken again`() {
        val picker = opened()
        assertTrue(picker.moves(at(300f, 280f, 100), at(300f, 150f, 110), at(300f, 420f, 130)).isEmpty())
        assertEquals(listOf("right"), picker.moves(at(400f, 300f, 160), at(400f, 400f, 190)))
    }

    @Test
    fun `dropping past the cancel line in one move still picks`() {
        // The loop asks for a pick before it asks about the cancel zone.
        assertEquals(listOf("middle"), opened().moves(at(300f, 280f, 100), at(300f, 900f, 108)))
    }

    @Test
    fun `a lift on a word passed on the way down takes it, as it always has`() {
        val picker = opened(second = true)
        for ((x, y, t) in listOf(at(300f, 180f, 100), at(300f, 290f, 110))) {
            assertNull(picker.carriedOff(x, y, t))
            picker.track(x, y, KEY)
        }
        assertEquals(GlideVerdict.Word("middle"), picker.verdict())
    }

    @Test
    fun `with the setting off no path picks anything or leaves a trace`() {
        val off = opened(on = false, second = true)
        val never = opened(on = false, second = true)
        val path = listOf(
            at(300f, 290f, 100), at(300f, 180f, 110), at(300f, 290f, 400), at(300f, 380f, 600),
            at(300f, 520f, 620), at(400f, 300f, 700), at(400f, 399f, 720),
        )
        for ((x, y, t) in path) {
            assertNull(off.carriedOff(x, y, t))
            assertEquals(never.track(x, y, KEY), off.track(x, y, KEY))
            assertEquals(never.verdict(), off.verdict())
            assertEquals(never.hover, off.hover)
        }
        assertFalse(off.carry.choosing)
        assertFalse(off.carry.waiting)
        assertFalse(off.carry.carried)
        assertNull(off.carry.timeout(1_000, PAUSE))
        assertFalse(off.carry.rested(100_000, PAUSE))
        assertFalse(off.carry.move(0f, 0f, 1_000, RADIUS, SLOP))
    }

    @Test
    fun `before the words are laid out nothing can be picked`() {
        val picker = GlidePickerState().apply {
            open(WORDS.take(3), 3, ANCHOR_X, ANCHOR_Y, KEY)
            carry.opened(ANCHOR_Y, on = true)
        }
        assertTrue(picker.moves(at(300f, 300f, 100), at(300f, 500f, 120)).isEmpty())
    }

    // ---- where the next word starts ----

    /** A carry whose word was picked at 300, 370 at time 1,000. */
    private fun picked() = GlideCarry().apply {
        opened(ANCHOR_Y, on = true)
        picked(300f, 370f, 1_000, tailPx = KEY)
    }

    private fun GlideCarry.moveTo(x: Float, y: Float, t: Long) = move(x, y, t, RADIUS, SLOP)

    @Test
    fun `nothing on the way to the next word's first letter is drawn`() {
        val carry = picked()
        assertTrue(carry.waiting)
        assertTrue(carry.carried)
        assertFalse("the picker is closed", carry.choosing)
        for (i in 1..30) {
            assertFalse(carry.moveTo(300f + i * 30f, 370f + i * 5f, 1_000L + i * 8))
            assertFalse("a moving finger has not stopped", carry.rested(1_000L + i * 8, PAUSE))
        }
        assertTrue(carry.waiting)
    }

    @Test
    fun `the next word starts where the finger stops on a letter`() {
        val carry = picked()
        carry.moveTo(600f, 470f, 1_200)
        assertEquals(PAUSE, carry.timeout(1_200, PAUSE))
        assertFalse(carry.rested(1_200 + PAUSE - 1, PAUSE))
        assertTrue(carry.rested(1_200 + PAUSE, PAUSE))
        assertTrue(carry.rest(1_200 + PAUSE, onLetter = true))
        assertEquals(GesturePoint(600f, 470f, 1_200 + PAUSE), carry.start)
        assertTrue("not a word until it leaves the letter", carry.waiting)
        assertNull("and not on a clock", carry.timeout(5_000, PAUSE))
        assertFalse(carry.moveTo(600f + SLOP, 470f, 2_000))
        assertTrue(carry.waiting)
        assertTrue(carry.moveTo(600f + SLOP + 1f, 470f, 2_010))
        assertFalse("this move and the rest belong to the word", carry.waiting)
        assertFalse(carry.moveTo(900f, 470f, 2_100))
        assertTrue("which still did not start at the touch's down", carry.carried)
    }

    @Test
    fun `the stop that ends the drag down starts nothing`() {
        val carry = picked()
        carry.moveTo(300f, 430f, 1_050)
        assertTrue(carry.rested(1_400, PAUSE))
        assertFalse(carry.rest(1_400, onLetter = true))
        // However long it lasts, and however the finger trembles.
        assertNull(carry.timeout(1_400, PAUSE))
        carry.moveTo(310f, 435f, 3_000)
        assertFalse(carry.rested(9_000, PAUSE))
        // Moving on to the first letter, then stopping there, does.
        carry.moveTo(700f, 450f, 9_100)
        assertTrue(carry.rested(9_100 + PAUSE, PAUSE))
        assertTrue(carry.rest(9_100 + PAUSE, onLetter = true))
        assertEquals(700f, carry.start.x, 0f)
    }

    @Test
    fun `a letter right where the drag ended starts on a second stop`() {
        val carry = picked()
        carry.moveTo(300f, 430f, 1_050)
        assertFalse(carry.rest(1_300, onLetter = true))
        carry.moveTo(300f + RADIUS + 1f, 430f, 1_500)
        assertEquals(PAUSE, carry.timeout(1_500, PAUSE))
        assertTrue(carry.rest(1_500 + PAUSE, onLetter = true))
    }

    @Test
    fun `a first stop a key or more away counts at once`() {
        val carry = picked()
        carry.moveTo(300f, 370f + KEY, 1_100)
        assertTrue(carry.rest(1_100 + PAUSE, onLetter = true))
    }

    @Test
    fun `a stop off the letters waits for the next one`() {
        val carry = picked()
        carry.moveTo(300f, 700f, 1_100)
        assertFalse(carry.rest(1_100 + PAUSE, onLetter = false))
        assertNull("the timer cannot spin on it", carry.timeout(1_100 + PAUSE, PAUSE))
        carry.moveTo(340f, 560f, 2_000)
        assertTrue(carry.rest(2_000 + PAUSE, onLetter = true))
    }

    @Test
    fun `a stop whose timer ran late is answered where it was`() {
        // The loop asks before it takes the move that ended the stop.
        val carry = picked()
        carry.moveTo(600f, 470f, 1_200)
        assertTrue((carry.timeout(1_900, PAUSE) ?: 0L) < 0L)
        assertTrue(carry.rested(1_900, PAUSE))
        assertTrue(carry.rest(1_900, onLetter = true))
        assertEquals(600f, carry.start.x, 0f)
        assertTrue(carry.moveTo(680f, 470f, 1_900))
    }

    @Test
    fun `whatever a stop's answer, the next timeout is none or in the future`() {
        for (onLetter in listOf(true, false)) {
            for (x in listOf(310f, 900f)) {
                for (late in listOf(0L, 1L, 900L)) {
                    val carry = picked()
                    carry.moveTo(x, 420f, 1_100)
                    val now = 1_100 + PAUSE + late
                    carry.rest(now, onLetter)
                    val next = carry.timeout(now, PAUSE)
                    assertTrue("onLetter=$onLetter x=$x late=$late: $next", next == null || next > 0L)
                }
            }
        }
    }

    @Test
    fun `the stop is half the picker's hold, within reason`() {
        assertEquals(175L, GlideCarry.pauseMs(350))
        assertEquals(500L, GlideCarry.pauseMs(1_000))
        assertEquals(100L, GlideCarry.pauseMs(150))
        assertEquals(500L, GlideCarry.pauseMs(5_000))
    }

    // ---- a second picker, and the next touch ----

    @Test
    fun `the picker can open again for the next word, and starts over`() {
        val picker = opened()
        assertEquals(listOf("middle"), picker.moves(at(300f, 280f, 100), at(300f, 380f, 120)))
        picker.carry.picked(300f, 380f, 120, KEY)
        picker.close()
        picker.carry.moveTo(700f, 380f, 300)
        assertTrue(picker.carry.rest(500, onLetter = true))
        assertTrue(picker.carry.moveTo(760f, 380f, 520))
        assertFalse(picker.carry.waiting)

        picker.open(listOf("one", "two", "three"), 3, ANCHOR_X, ANCHOR_Y, KEY)
        picker.carry.opened(ANCHOR_Y, on = true)
        picker.place(0, LEFT)
        picker.place(1, MIDDLE)
        picker.place(2, RIGHT)
        assertTrue("the last pick is forgotten", picker.moves(at(300f, 450f, 1_000)).isEmpty())
        assertEquals(listOf("three"), picker.moves(at(400f, 300f, 1_020), at(400f, 400f, 1_040)))
        assertTrue(picker.carry.carried)
    }

    @Test
    fun `a new touch remembers nothing`() {
        val carry = picked()
        carry.reset()
        assertFalse(carry.waiting)
        assertFalse(carry.carried)
        assertFalse(carry.choosing)
    }

    // ---- a word that never got going ----

    @Test
    fun `a word after a pick needs to be drawn to be one`() {
        val width = 100f
        fun line(count: Int, step: Float) = (0 until count).map { GesturePoint(it * step, 0f, it * 10L) }
        assertTrue(carriedStrokeIsStub(emptyList(), width))
        assertTrue("too few samples", carriedStrokeIsStub(line(3, 100f), width))
        assertTrue("never left its letter", carriedStrokeIsStub(line(20, 3f), width))
        assertFalse("two neighbouring letters", carriedStrokeIsStub(line(5, 25f), width))
        // There and back again is a word, though it ends where it began.
        assertFalse(carriedStrokeIsStub(line(5, 40f) + line(5, 40f).reversed(), width))
    }

    @Test
    fun `letters picked for one word are not the next word's`() {
        val base = listOf(KeyCenter('u'.code, 0f, 0f), KeyCenter('n'.code, 100f, 0f))
        val pin = GlidePin('ü'.code, 'u'.code, 0f, 0f, segmentStart = 0L, t = 10L)
        assertSame(base, GlidePins.pinned(base, listOf(pin)).withoutPicks())
        assertSame(base, base.withoutPicks())
    }
}
