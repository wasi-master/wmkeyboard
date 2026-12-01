package com.wasimaster.wmkeyboard.ime.ui.kit

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The sizes of the rows of controls in the tool panels (#1634). */
class PanelRowsTest {

    @Test
    fun `at the usual font size a tab and a text box are their set heights`() {
        assertEquals(PanelMetrics.Tab, panelTabHeight(24.dp))
        assertEquals(PanelMetrics.HeaderControl, panelFieldHeight(24.dp))
    }

    @Test
    fun `a smaller font does not shrink them`() {
        assertEquals(PanelMetrics.Tab, panelTabHeight(18.dp))
        assertEquals(PanelMetrics.HeaderControl, panelFieldHeight(18.dp))
    }

    @Test
    fun `a larger font makes them taller, and never taller than the header`() {
        assertEquals(40.dp, panelTabHeight(30.dp))
        assertEquals(42.dp, panelFieldHeight(30.dp))
        assertEquals(PanelMetrics.HeaderHeight, panelTabHeight(48.dp))
        assertEquals(PanelMetrics.HeaderHeight, panelFieldHeight(48.dp))
    }

    @Test
    fun `only a narrow header draws its buttons smaller and closer`() {
        assertEquals(PanelHeaderSizes.Narrow, PanelHeaderSizes.forWidth(272.dp))
        for (width in listOf(PanelMetrics.NarrowHeader, 360.dp, PanelMetrics.RoomyHeader, 411.dp)) {
            val sizes = PanelHeaderSizes.forWidth(width)
            assertEquals(PanelHeaderSizes.Full.control, sizes.control)
            assertEquals(PanelHeaderSizes.Full.lead, sizes.lead)
            assertEquals(PanelHeaderSizes.Full.gap, sizes.gap)
        }
        assertTrue(PanelHeaderSizes.Narrow.control < PanelHeaderSizes.Full.control)
        assertTrue(PanelHeaderSizes.Narrow.gap < PanelHeaderSizes.Full.gap)
    }

    @Test
    fun `a crowded header's controls are closer on a small phone too`() {
        assertEquals(2.dp, PanelHeaderSizes.forWidth(272.dp).crowdedGap)
        assertEquals(2.dp, PanelHeaderSizes.forWidth(PanelMetrics.NarrowHeader).crowdedGap)
        assertEquals(2.dp, PanelHeaderSizes.forWidth(360.dp).crowdedGap)
        assertEquals(4.dp, PanelHeaderSizes.forWidth(PanelMetrics.RoomyHeader).crowdedGap)
        assertEquals(4.dp, PanelHeaderSizes.forWidth(411.dp).crowdedGap)
    }

    @Test
    fun `a header's controls fit in it with its inset above and below`() {
        assertEquals(PanelMetrics.HeaderHeight, PanelMetrics.HeaderControl + PanelMetrics.HeaderInset * 2)
        // The small buttons line up with the tabs beside them.
        assertEquals(PanelMetrics.Tab, PanelMetrics.HeaderControlSmall)
    }
}
