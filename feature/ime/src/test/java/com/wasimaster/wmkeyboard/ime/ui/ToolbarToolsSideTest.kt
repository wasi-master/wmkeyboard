package com.wasimaster.wmkeyboard.ime.ui

import com.wasimaster.wmkeyboard.core.settings.ToolbarBehavior
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Where Fixed size packs the pinned tools: beside the toolbox button, or at the far end (#1654). */
class ToolbarToolsSideTest {

    private fun fixed(atEnd: Boolean) = ToolbarBehavior(greedy = false, scrollable = false, toolsAtEnd = atEnd)

    @Test
    fun `only Fixed size packs at the far end`() {
        assertTrue(packedToolsAtEnd(fixed(atEnd = true)))
        assertFalse(packedToolsAtEnd(fixed(atEnd = false)))
        assertFalse(packedToolsAtEnd(ToolbarBehavior(greedy = true, toolsAtEnd = true)))
        assertFalse(packedToolsAtEnd(ToolbarBehavior(greedy = false, scrollable = true, toolsAtEnd = true)))
        // Scroll wins over spread, as on the settings screen.
        assertFalse(packedToolsAtEnd(ToolbarBehavior(greedy = true, scrollable = true, toolsAtEnd = true)))
    }

    @Test
    fun `it is off out of the box`() {
        assertFalse(packedToolsAtEnd(ToolbarBehavior()))
        assertFalse(ToolbarBehavior().toolsAtEnd)
    }

    @Test
    fun `left to right, the tools go left by default and right at the end`() {
        assertFalse(packedToolsHugRight(barRtl = false, atEnd = false))
        assertTrue(packedToolsHugRight(barRtl = false, atEnd = true))
    }

    @Test
    fun `a mirrored bar puts the far end on the left`() {
        assertTrue(packedToolsHugRight(barRtl = true, atEnd = false))
        assertFalse(packedToolsHugRight(barRtl = true, atEnd = true))
    }

    /**
     * Off, the edge is the one the bar packed its tools against before #1654,
     * whichever way the tools' own row reads: that row's start, flipped once
     * more when it runs the other way from the bar.
     */
    @Test
    fun `off, nothing moves from where it was`() {
        for (barRtl in listOf(false, true)) {
            for (toolsRtl in listOf(false, true)) {
                val packAtEnd = toolsRtl != barRtl
                val before = packAtEnd != toolsRtl
                assertEquals("bar rtl $barRtl, tools rtl $toolsRtl", before, packedToolsHugRight(barRtl, atEnd = false))
                assertEquals("bar rtl $barRtl, tools rtl $toolsRtl", !before, packedToolsHugRight(barRtl, atEnd = true))
            }
        }
    }
}
