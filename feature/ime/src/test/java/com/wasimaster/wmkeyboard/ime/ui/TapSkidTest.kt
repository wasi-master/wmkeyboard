package com.wasimaster.wmkeyboard.ime.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** When a press that slid off its key still types it (#1808). The key is 30 wide and 50 tall. */
class TapSkidTest {

    private fun types(x: Float, y: Float = 25f, heldMs: Long = 60L, types: Boolean = true) =
        liftTypesKey(x, y, width = 30f, height = 50f, heldMs = heldMs, types = types)

    @Test
    fun `half a key outside types, however long it took`() {
        for (x in listOf(-14f, 0f, 15f, 30f, 44f)) assertTrue(types(x, heldMs = 900L))
    }

    @Test
    fun `a slow slide off takes the press back`() {
        assertFalse(types(46f, heldMs = GLIDE_SLIP_MAX_MS))
        assertFalse(types(-16f, heldMs = 400L))
    }

    @Test
    fun `a quick skid sideways types its letter from up to a key away`() {
        assertTrue(types(59f))
        assertTrue(types(-29f))
        assertFalse(types(61f))
    }

    @Test
    fun `a quick slide up or down, or off a key that types nothing, is still a way out`() {
        assertFalse(types(15f, y = 76f))
        assertFalse(types(15f, y = -26f))
        assertFalse(types(46f, types = false))
    }
}
