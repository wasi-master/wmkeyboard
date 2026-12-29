package com.wasimaster.wmkeyboard.app

import com.wasimaster.wmkeyboard.core.settings.EverythingTools
import com.wasimaster.wmkeyboard.core.settings.Extension
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.core.settings.MinimalTools
import com.wasimaster.wmkeyboard.core.settings.RecommendedTools
import com.wasimaster.wmkeyboard.core.settings.ToolbarTool
import com.wasimaster.wmkeyboard.core.settings.allows
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** "Choose a set of tools" on the Tools screen (#2031). */
class ToolSetsTest {

    private val everything = KeyboardSettings(enabledTools = EverythingTools)
    private val noModes = KeyboardSettings(enabledTools = EverythingTools - ToolbarTool.MODES)

    private fun change(set: ToolSet, settings: KeyboardSettings = noModes) =
        toolSetChange(set, settings, playServices = true) { true }

    @Test
    fun `typing only leaves no bundle on`() {
        val change = change(ToolSet.TYPING)
        assertEquals(TypingTools, change.tools)
        assertEquals(emptySet<Extension>(), change.bundles)
        assertFalse(ToolbarTool.BROWSER in change.tools)
        assertFalse(ToolbarTool.APP_LAUNCHER in change.tools)
    }

    @Test
    fun `the middle sets are the wizard's`() {
        assertEquals(MinimalTools, change(ToolSet.SIMPLE).tools)
        assertEquals(RecommendedTools, change(ToolSet.MIDDLE).tools)
    }

    @Test
    fun `every tool of a set has its bundle on`() {
        for (set in ToolSet.entries) {
            val change = change(set)
            assertTrue(set.name, change.tools.all { change.bundles.allows(it) })
        }
    }

    @Test
    fun `keyboard modes that are on stay on`() {
        val change = change(ToolSet.TYPING, everything)
        assertEquals(TypingTools + ToolbarTool.MODES, change.tools)
        assertEquals(setOf(Extension.MODES), change.bundles)
    }

    @Test
    fun `every tool keeps one switched on by hand`() {
        assertEquals(EverythingTools.toSet(), change(ToolSet.EVERYTHING).tools)
        val byHand = KeyboardSettings(enabledTools = EverythingTools + ToolbarTool.LEARN_FROM_TEXT)
        assertTrue(ToolbarTool.LEARN_FROM_TEXT in change(ToolSet.EVERYTHING, byHand).tools)
    }

    @Test
    fun `a tool this build lacks is not in a set`() {
        val change = toolSetChange(ToolSet.TYPING, noModes, playServices = true) { it != ToolbarTool.VOICE }
        assertFalse(ToolbarTool.VOICE in change.tools)
    }
}
