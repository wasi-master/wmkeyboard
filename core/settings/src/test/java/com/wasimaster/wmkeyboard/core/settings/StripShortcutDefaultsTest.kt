package com.wasimaster.wmkeyboard.core.settings

import org.junit.Assert.assertEquals
import org.junit.Test

/** The button beside the suggestions that nobody picked (#1671). */
class StripShortcutDefaultsTest {

    private val shipped = ToolbarBehavior().stripShortcuts

    @Test
    fun `emoji is there to begin with`() {
        assertEquals(listOf(ToolbarTool.EMOJI), unpickedStripShortcuts(shipped, emptyList()))
        assertEquals(listOf(ToolbarTool.EMOJI), unpickedStripShortcuts(shipped, listOf(ToolbarTool.CLIPBOARD)))
    }

    @Test
    fun `it is not there with the emoji tool turned off`() {
        assertEquals(emptyList<ToolbarTool>(), unpickedStripShortcuts(shipped, listOf(ToolbarTool.EMOJI)))
    }
}
