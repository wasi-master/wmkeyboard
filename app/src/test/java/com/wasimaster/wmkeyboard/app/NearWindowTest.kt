package com.wasimaster.wmkeyboard.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** When a row's pictures are loaded and when they are let go; see [isNearWindow]. */
class NearWindowTest {

    private fun near(was: Boolean, top: Float) = isNearWindow(was, top, height = ROW, screen = SCREEN)

    @Test
    fun `a row comes in within half a screen of the window`() {
        assertTrue(near(was = false, top = 0f))
        assertTrue(near(was = false, top = 1499f))
        assertFalse(near(was = false, top = 1500f))
        assertTrue(near(was = false, top = -699f))
        assertFalse(near(was = false, top = -700f))
    }

    @Test
    fun `a row goes only once it is a whole screen away`() {
        assertTrue(near(was = true, top = 1999f))
        assertFalse(near(was = true, top = 2000f))
        assertTrue(near(was = true, top = -1199f))
        assertFalse(near(was = true, top = -1200f))
    }

    @Test
    fun `a scroll down a long page and back holds a few rows and never misses one on the screen`() {
        val held = BooleanArray(100)
        var most = 0
        val down = (0..19_000 step 50).toList()
        for (scroll in down + down.reversed()) {
            for (row in held.indices) {
                val top = row * ROW - scroll.toFloat()
                held[row] = near(held[row], top)
                if (top + ROW > 0 && top < SCREEN) assertTrue("row $row at scroll $scroll", held[row])
            }
            most = maxOf(most, held.count { it })
        }
        // The window's own rows, a screen kept behind them and half a screen fetched ahead.
        assertEquals(14, most)
    }

    private companion object {
        const val SCREEN = 1000f
        const val ROW = 200
    }
}
