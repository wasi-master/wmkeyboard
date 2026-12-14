package com.wasimaster.wmkeyboard.ime.ui

import com.wasimaster.wmkeyboard.core.settings.ToolKey
import com.wasimaster.wmkeyboard.core.settings.ToolbarTool
import com.wasimaster.wmkeyboard.core.settings.key
import com.wasimaster.wmkeyboard.ime.KeyboardUiState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The toolbox grid's "+" (#1475): there only while the grid leaves a tool out. */
class ToolboxAddCellTest {

    private fun state(
        pinned: List<ToolKey> = emptyList(),
        hidden: Set<ToolKey> = emptySet(),
        disabled: Set<ToolbarTool> = emptySet(),
    ): KeyboardUiState {
        val base = KeyboardUiState()
        return base.copy(
            settings = base.settings.copy(
                toolbarTools = pinned,
                enabledTools = base.settings.enabledTools - disabled,
                toolbox = base.settings.toolbox.copy(hiddenTools = hidden),
            ),
        )
    }

    @Test
    fun noPlusWhileEveryToolIsShown() {
        assertFalse(toolboxAddCellShown(state(), busy = false))
    }

    @Test
    fun aHiddenToolBringsThePlus() {
        val s = state(hidden = setOf(ToolbarTool.COPY.key))
        assertTrue(toolboxLeavesToolsOut(s))
        assertTrue(toolboxAddCellShown(s, busy = false))
    }

    @Test
    fun thePlusCanBeSwitchedOff() {
        val s = state(hidden = setOf(ToolbarTool.COPY.key))
        val off = s.copy(settings = s.settings.copy(toolbox = s.settings.toolbox.copy(addCell = false)))
        assertFalse(toolboxAddCellShown(off, busy = false))
    }

    @Test
    fun notInASearchAFolderOrADrag() {
        val s = state(hidden = setOf(ToolbarTool.COPY.key))
        assertFalse(toolboxAddCellShown(s, busy = true))
    }

    @Test
    fun aHiddenToolPinnedToTheBarIsNotLeftOut() {
        val s = state(pinned = listOf(ToolbarTool.COPY.key), hidden = setOf(ToolbarTool.COPY.key))
        assertFalse(toolboxLeavesToolsOut(s))
    }

    @Test
    fun aHiddenToolSwitchedOffIsNotCounted() {
        // Arrange the toolbox does not list it, so the "+" would open a page
        // with nothing to put back.
        val s = state(hidden = setOf(ToolbarTool.COPY.key), disabled = setOf(ToolbarTool.COPY))
        assertFalse(toolboxLeavesToolsOut(s))
    }
}
