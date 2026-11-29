package com.wasimaster.wmkeyboard.ime.ui

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The space over the GIF and sticker results (#1634). */
class MediaPanelGapTest {

    @Test
    fun `a panel with its own search box always has a row over the results`() {
        assertTrue(mediaRowsShown(fullBleed = false, searching = false, chips = false, categories = false))
        assertTrue(mediaRowsShown(fullBleed = false, searching = true, chips = true, categories = false))
    }

    @Test
    fun `a full-bleed panel has one only for its chips and categories`() {
        assertFalse(mediaRowsShown(fullBleed = true, searching = false, chips = false, categories = false))
        assertTrue(mediaRowsShown(fullBleed = true, searching = false, chips = true, categories = false))
        assertTrue(mediaRowsShown(fullBleed = true, searching = false, chips = false, categories = true))
        // A search hides the chips.
        assertFalse(mediaRowsShown(fullBleed = true, searching = true, chips = true, categories = false))
    }

    @Test
    fun `the gap that stays comes out of the one that scrolls`() {
        assertEquals(4.dp, mediaGridTop(spacing = 4.dp, gapAbove = 0.dp))
        assertEquals(0.dp, mediaGridTop(spacing = 4.dp, gapAbove = 4.dp))
        assertEquals(4.dp, mediaGridTop(spacing = 8.dp, gapAbove = 4.dp))
        assertEquals(0.dp, mediaGridTop(spacing = 0.dp, gapAbove = 4.dp))
    }
}
