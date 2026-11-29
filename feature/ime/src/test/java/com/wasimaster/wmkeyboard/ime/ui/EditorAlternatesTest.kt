package com.wasimaster.wmkeyboard.ime.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Where an entry dragged in the layout editor's popup would go (issue #1612). */
class EditorAlternatesTest {

    /** Two rows of two, 40 by 40 each, with a gap between the rows. */
    private val rects = listOf(
        Rect(0f, 0f, 40f, 40f),
        Rect(40f, 0f, 80f, 40f),
        Rect(0f, 50f, 40f, 90f),
        Rect(40f, 50f, 80f, 90f),
    )

    @Test
    fun `a finger on an entry takes its place`() {
        assertEquals(0, alternateAt(rects, Offset(5f, 5f)))
        assertEquals(3, alternateAt(rects, Offset(60f, 70f)))
    }

    @Test
    fun `a finger off every entry takes the nearest place`() {
        assertEquals(2, alternateAt(rects, Offset(10f, 47f)))
        assertEquals(1, alternateAt(rects, Offset(300f, 10f)))
        assertEquals(-1, alternateAt(emptyList(), Offset(1f, 1f)))
    }

    @Test
    fun `the strip removes on it and a little above, at any distance to the side`() {
        val strip = Rect(100f, 200f, 160f, 236f)
        assertTrue(onRemoveStrip(Offset(120f, 220f), strip))
        assertTrue(onRemoveStrip(Offset(10f, 180f), strip))
        assertFalse(onRemoveStrip(Offset(120f, 240f), strip))
        assertFalse(onRemoveStrip(Offset(120f, 100f), strip))
        // Not laid out yet.
        assertFalse(onRemoveStrip(Offset.Zero, Rect.Zero))
    }
}
