package com.wasimaster.wmkeyboard.ime.ui

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.wasimaster.wmkeyboard.ime.ui.kit.PanelMetrics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The buttons in the text boxes that are as tall as their text (#1655). */
class FieldButtonRoomTest {

    @Test
    fun `a button is the size set, up to the header's buttons`() {
        assertEquals(24.dp, rowButtonSide(24.dp, Dp.Infinity))
        assertEquals(32.dp, rowButtonSide(32.dp, 78.dp))
        assertEquals(PanelMetrics.HeaderControl, rowButtonSide(40.dp, 78.dp))
        assertEquals(PanelMetrics.HeaderControl, rowButtonSide(48.dp, Dp.Infinity))
    }

    @Test
    fun `a box too short for a button's room has a smaller button`() {
        // Translate's box in the header, sideways: 28 dp of text and 4 dp of padding round it.
        assertEquals(32.dp, rowButtonSide(32.dp, 28.dp))
        assertEquals(36.dp, rowButtonSide(48.dp, 28.dp))
    }

    @Test
    fun `the biggest button stays inside the padding`() {
        // The least padding a box has above and below its text.
        val padding = 4.dp
        assertTrue(rowButtonSide(48.dp, Dp.Infinity) <= FieldButtonRoom + padding * 2)
    }
}
