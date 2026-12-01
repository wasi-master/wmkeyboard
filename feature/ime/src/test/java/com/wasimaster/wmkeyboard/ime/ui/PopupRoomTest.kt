package com.wasimaster.wmkeyboard.ime.ui

import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import org.junit.Assert.assertEquals
import org.junit.Test

/** Keeping a popup that opens from the floating box on the screen (#1456). */
class PopupRoomTest {

    private val phone = IntSize(720, 1640)

    /** What Android says is visible of the box's window, which has no limits. */
    private val noLimits = IntSize(200_000, 200_000)

    @Test
    fun `a popup with room stays where it was put`() {
        val place = IntOffset(10, 40)
        val screen = PopupScreen(window = IntOffset(100, 300), size = phone)
        assertEquals(place, keptOnScreen(place, IntSize(500, 400), noLimits, screen))
    }

    @Test
    fun `a popup past the right or bottom edge is moved back to it`() {
        val screen = PopupScreen(window = IntOffset(240, 900), size = phone)
        assertEquals(
            IntOffset(720 - 600 - 240, 1640 - 500 - 900),
            keptOnScreen(IntOffset(0, 400), IntSize(600, 500), noLimits, screen),
        )
    }

    @Test
    fun `a popup as wide as the screen starts at its left edge`() {
        val screen = PopupScreen(window = IntOffset(200, 100), size = phone)
        assertEquals(-200, keptOnScreen(IntOffset(0, 0), IntSize(720, 300), noLimits, screen).x)
        // Wider still, its start is what stays on the screen.
        assertEquals(-200, keptOnScreen(IntOffset(0, 0), IntSize(900, 300), noLimits, screen).x)
    }

    @Test
    fun `a box pushed off the left does not take its popup with it`() {
        val screen = PopupScreen(window = IntOffset(-150, 100), size = phone)
        assertEquals(150, keptOnScreen(IntOffset(0, 0), IntSize(400, 300), noLimits, screen).x)
    }

    @Test
    fun `the older, smaller frame with no limits counts too`() {
        val screen = PopupScreen(window = IntOffset(240, 0), size = phone)
        assertEquals(-120, keptOnScreen(IntOffset(0, 0), IntSize(600, 500), IntSize(20_000, 20_000), screen).x)
    }

    @Test
    fun `a window with a frame of its own is left alone`() {
        // The lower half of a split screen: the metrics are the window's.
        val place = IntOffset(0, 500)
        val screen = PopupScreen(window = IntOffset(0, 820), size = IntSize(720, 820))
        assertEquals(place, keptOnScreen(place, IntSize(700, 300), IntSize(720, 780), screen))
    }
}
