package com.wasimaster.wmkeyboard.ime.ui

import com.wasimaster.wmkeyboard.ime.DeletePadReach
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** What a finger's travel from backspace asks for: lines up and units to the side. */
class DeletePadTest {

    private fun pad() = DeletePad(piecePx = 4f, linePx = 32f, unitPx = { 20f })

    /** Walks the finger in a straight line, a small move at a time, as a drag comes in. */
    private fun DeletePad.drag(fromX: Float, fromY: Float, toX: Float, toY: Float): Pair<Int, Int> {
        for (i in 1..40) move(fromX + (toX - fromX) * i / 40f, fromY + (toY - fromY) * i / 40f)
        return lines to units
    }

    @Test
    fun `straight up is lines and nothing to the side`() {
        assertEquals(2 to 0, pad().drag(0f, 0f, -20f, -70f))
    }

    @Test
    fun `straight left is units and no line`() {
        assertEquals(0 to 5, pad().drag(0f, 0f, -104f, -34f))
    }

    @Test
    fun `a diagonal is both`() {
        assertEquals(2 to 3, pad().drag(0f, 0f, -66f, -66f))
    }

    @Test
    fun `up and then left keeps the lines`() {
        val pad = pad()
        pad.drag(0f, 0f, 0f, -70f)
        assertEquals(2 to 2, pad.drag(0f, -70f, -46f, -70f))
    }

    @Test
    fun `up and then right gives text back`() {
        val pad = pad()
        pad.drag(0f, 0f, 0f, -40f)
        assertEquals(1 to -2, pad.drag(0f, -40f, 46f, -40f))
    }

    @Test
    fun `right of the cursor on its own line there is nothing`() {
        val pad = pad()
        assertEquals(0 to 0, pad.drag(0f, 0f, 90f, 0f))
        // Nor does it have to be dragged back first.
        assertEquals(0 to 1, pad.drag(90f, 0f, 65f, 0f))
    }

    @Test
    fun `back to where it started gives everything back`() {
        val pad = pad()
        pad.drag(0f, 0f, -66f, -66f)
        assertEquals(0 to 0, pad.drag(-66f, -66f, 0f, 0f))
    }

    @Test
    fun `a finger resting on a step does not flicker`() {
        val pad = pad()
        pad.drag(0f, 0f, 0f, -34f)
        assertFalse(pad.move(0f, -29f))
        assertFalse(pad.move(0f, -34f))
        assertEquals(1, pad.lines)
    }

    @Test
    fun `the way back starts at once where the text ran out`() {
        val pad = pad()
        pad.drag(0f, 0f, 0f, -200f)
        assertEquals(6, pad.lines)
        pad.limitTo(DeletePadReach(lines = 2, units = 0, length = 9))
        assertEquals(1 to 0, pad.drag(0f, -200f, 0f, -184f))
    }
}
