package com.wasimaster.wmkeyboard.core.settings

import org.junit.Assert.assertEquals
import org.junit.Test

/** Dropping a tool on the toolbox's row of the buttons beside the suggestions. */
class StripButtonsTest {
    private val emoji = ToolbarTool.EMOJI.key
    private val clipboard = ToolbarTool.CLIPBOARD.key
    private val voice = ToolbarTool.VOICE.key
    private val mine = customToolKey("c1")

    @Test
    fun readsTheStoredListsAsTwoEnds() {
        val behavior = ToolbarBehavior(
            stripShortcuts = listOf(ToolbarTool.EMOJI, ToolbarTool.CLIPBOARD, ToolbarTool.VOICE),
            stripEndTools = setOf(ToolbarTool.CLIPBOARD),
            stripCustomButtons = listOf("c1"),
            stripEndCustomButtons = setOf("c1"),
        )
        assertEquals(StripButtons(listOf(emoji, voice), listOf(clipboard, mine)), StripButtons.of(behavior))
    }

    @Test
    fun aDropGoesInFrontOfTheButtonAtItsSlot() {
        val row = StripButtons(listOf(emoji, voice), emptyList())
        assertEquals(
            listOf(emoji, clipboard, voice),
            row.with(clipboard, StripButtons.Spot(atEnd = false, slot = 1)).start,
        )
    }

    @Test
    fun aButtonMovesToTheOtherEnd() {
        val row = StripButtons(listOf(emoji, voice), listOf(clipboard))
        assertEquals(
            StripButtons(listOf(voice), listOf(clipboard, emoji)),
            row.with(emoji, StripButtons.Spot(atEnd = true, slot = 1)),
        )
    }

    @Test
    fun aDropOnAButtonTakesItsPlace() {
        val row = StripButtons(listOf(emoji, voice), emptyList())
        assertEquals(
            listOf(clipboard, voice),
            row.with(clipboard, StripButtons.Spot(atEnd = false, slot = 0, replaces = emoji)).start,
        )
    }

    @Test
    fun aStoredButtonThatIsNotDrawnKeepsItsPlace() {
        val row = StripButtons(listOf(voice, emoji), emptyList())
        val shown = StripButtons(listOf(emoji), emptyList())
        assertEquals(
            listOf(voice, clipboard, emoji),
            row.with(clipboard, StripButtons.Spot(atEnd = false, slot = 0), shown).start,
        )
    }

    @Test
    fun theUsersOwnButtonsStayAfterTheTools() {
        val row = StripButtons(listOf(emoji), emptyList())
        assertEquals(listOf(emoji, mine), row.with(mine, StripButtons.Spot(atEnd = false, slot = 0)).start)
    }

    @Test
    fun aPluginHasNoPlaceThere() {
        val row = StripButtons(listOf(emoji), emptyList())
        assertEquals(row, row.with(pluginToolKey("some.plugin"), StripButtons.Spot(atEnd = false, slot = 0)))
    }
}
