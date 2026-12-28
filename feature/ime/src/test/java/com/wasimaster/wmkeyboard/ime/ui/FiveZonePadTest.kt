package com.wasimaster.wmkeyboard.ime.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The five-zone touchpad's reading of the finger (#1952): 0..1 across and down the key grid. */
class FiveZonePadTest {

    @Test
    fun `nothing moves before the finger has been to the center`() {
        val pad = FiveZonePad()
        assertEquals(PadOutput(PadDir.NONE, 0f), pad.update(0.5f, 0.95f))
        assertEquals(PadDir.NONE, pad.update(0.1f, 0.5f).dir)
    }

    @Test
    fun `from the center each side is its own direction`() {
        for ((at, dir) in listOf(
            (0.1f to 0.5f) to PadDir.LEFT,
            (0.9f to 0.5f) to PadDir.RIGHT,
            (0.5f to 0.1f) to PadDir.UP,
            (0.5f to 0.9f) to PadDir.DOWN,
        )) {
            val pad = FiveZonePad()
            assertEquals(PadDir.NONE, pad.update(0.5f, 0.5f).dir)
            assertEquals(dir, pad.update(at.first, at.second).dir)
        }
    }

    @Test
    fun `farther out is faster, up to full speed before the edge`() {
        val pad = FiveZonePad()
        pad.update(0.5f, 0.5f)
        val near = pad.update(0.7f, 0.5f).speed
        val far = pad.update(0.8f, 0.5f).speed
        assertTrue(near > 0f)
        assertTrue(far > near)
        assertEquals(1f, pad.update(0.95f, 0.5f).speed, 0f)
    }

    @Test
    fun `a direction holds until the finger is back in the center`() {
        val pad = FiveZonePad()
        pad.update(0.5f, 0.5f)
        assertEquals(PadDir.RIGHT, pad.update(0.8f, 0.5f).dir)
        // Drifting down past the corner is still a move to the right.
        assertEquals(PadDir.RIGHT, pad.update(0.8f, 0.95f).dir)
        assertEquals(PadDir.NONE, pad.update(0.5f, 0.5f).dir)
        assertEquals(PadDir.DOWN, pad.update(0.5f, 0.9f).dir)
    }

    @Test
    fun `a jump over the center turns round`() {
        val pad = FiveZonePad()
        pad.update(0.5f, 0.5f)
        assertEquals(PadDir.LEFT, pad.update(0.1f, 0.5f).dir)
        assertEquals(PadDir.RIGHT, pad.update(0.9f, 0.5f).dir)
    }
}
