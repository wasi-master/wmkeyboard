package com.wasimaster.wmkeyboard.ime.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The D-pad ring is the accent colour, and so is Enter on most themes: the line
 * under the ring is what shows it there, so it has to stand out from any accent.
 */
class FocusRingBackingTest {

    private fun contrast(a: Color, b: Color): Float {
        val (light, dark) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (light + 0.05f) / (dark + 0.05f)
    }

    @Test
    fun `the line under the ring stands out from every accent`() {
        for (r in 0..255 step 15) {
            for (g in 0..255 step 15) {
                for (b in 0..255 step 15) {
                    val accent = Color(r, g, b)
                    assertTrue("$r $g $b", contrast(focusRingBacking(accent), accent) >= 2.99f)
                }
            }
        }
    }

    @Test
    fun `a dark accent gets white and a light one black`() {
        assertEquals(Color.White, focusRingBacking(Color(0xFF1A73E8)))
        assertEquals(Color.Black, focusRingBacking(Color(0xFFD0BCFF)))
    }
}
