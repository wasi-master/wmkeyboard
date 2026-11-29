package com.wasimaster.wmkeyboard.ime.ui

import com.wasimaster.wmkeyboard.core.layout.BuiltInPanelLayouts
import com.wasimaster.wmkeyboard.core.layout.Key
import com.wasimaster.wmkeyboard.core.layout.KeyAction
import com.wasimaster.wmkeyboard.core.layout.LayerSpec
import com.wasimaster.wmkeyboard.core.layout.Layouts
import com.wasimaster.wmkeyboard.core.layout.PanelFieldKind
import com.wasimaster.wmkeyboard.core.layout.PanelKind
import com.wasimaster.wmkeyboard.core.layout.PanelLayoutSpec
import com.wasimaster.wmkeyboard.core.layout.resolvePanelLayouts
import com.wasimaster.wmkeyboard.core.settings.EmojiSettings
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.core.settings.MediaSwitcher
import com.wasimaster.wmkeyboard.core.settings.ToolbarTool
import com.wasimaster.wmkeyboard.ime.KeyboardUiState
import com.wasimaster.wmkeyboard.ime.LayoutSet
import com.wasimaster.wmkeyboard.ime.PanelMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** The emoji panel's search with its keys put down (#1637). */
class EmojiSearchKeysDownTest {

    private fun settings(switcher: MediaSwitcher, tools: List<ToolbarTool> = ToolbarTool.entries.toList()) =
        KeyboardSettings(enabledTools = tools, emoji = EmojiSettings(mediaSwitcher = switcher))

    private fun field(kind: PanelFieldKind, width: Float = 10f) = Key("", action = KeyAction.Field(kind), width = width)

    private fun emoji(vararg rows: List<Key>, heights: List<Float>? = null) =
        PanelLayoutSpec(panel = PanelKind.EMOJI, grid = LayerSpec(rows = rows.toList(), rowHeights = heights))

    private fun shipped(switcher: MediaSwitcher) =
        searchSwitch(BuiltInPanelLayouts.emoji(switcher), settings(switcher))

    @Test
    fun `the switch in the bottom row comes back in that row, alone`() {
        val switch = shipped(MediaSwitcher.BOTTOM)
        assertEquals(listOf(BuiltInPanelLayouts.emoji(MediaSwitcher.BOTTOM).grid.rows.last()), switch.row?.grid?.rows)
        assertEquals(listOf(1f), switch.row?.grid?.rowHeights)
        assertEquals(false, switch.pill)
    }

    @Test
    fun `it is the row the GIF panel ends in`() {
        val emoji = emoji(
            listOf(field(PanelFieldKind.EMOJI_GRID)),
            listOf(Key("abc", action = KeyAction.Letters), field(PanelFieldKind.MEDIA_TABS)),
            listOf(Key("x")),
            heights = listOf(3f, 0.8f, 1f),
        )
        val gif = mediaPanelLayout(PanelKind.GIF, emoji, MediaSwitcher.BOTTOM).grid
        val row = searchSwitch(emoji, settings(MediaSwitcher.BOTTOM)).row?.grid
        assertEquals(gif.rows.takeLast(1), row?.rows)
        assertEquals(gif.rowHeights?.takeLast(1), row?.rowHeights)
        assertEquals(listOf(0.8f), row?.rowHeights)
    }

    @Test
    fun `the switch in the top row goes beside the search box`() {
        assertEquals(SearchSwitch(pill = true), shipped(MediaSwitcher.TOP))
    }

    @Test
    fun `so does one that shares its row with the emoji`() {
        val shared = emoji(
            listOf(field(PanelFieldKind.EMOJI_GRID, 8f), field(PanelFieldKind.MEDIA_TABS, 2f)),
            listOf(Key("abc", action = KeyAction.Letters)),
        )
        assertEquals(SearchSwitch(pill = true), searchSwitch(shared, settings(MediaSwitcher.BOTTOM)))
        // Laid out by hand, so it is there whatever the setting says.
        assertEquals(SearchSwitch(pill = true), searchSwitch(shared, settings(MediaSwitcher.OFF)))
    }

    @Test
    fun `an emoji panel with no switch gets none`() {
        assertEquals(SearchSwitch(), shipped(MediaSwitcher.OFF))
        val without = emoji(listOf(field(PanelFieldKind.EMOJI_GRID)), listOf(Key("abc", action = KeyAction.Letters)))
        assertEquals(SearchSwitch(), searchSwitch(without, settings(MediaSwitcher.BOTTOM)))
    }

    @Test
    fun `nor does one with nothing to switch to`() {
        val alone = settings(MediaSwitcher.BOTTOM, tools = emptyList())
        assertEquals(SearchSwitch(), searchSwitch(BuiltInPanelLayouts.EMOJI, alone))
    }

    @Test
    fun `it is there only while the search's keys are down`() {
        val typing = KeyboardUiState(
            layouts = LayoutSet(Layouts.QWERTY, Layouts.SYMBOLS, Layouts.SYMBOLS_SHIFTED),
            panelLayouts = resolvePanelLayouts(emptyList()),
            panel = PanelMode.EMOJI,
            emojiSearchActive = true,
            settings = settings(MediaSwitcher.BOTTOM),
        )
        assertEquals(SearchSwitch(), searchSwitch(typing))
        assertNotNull(searchSwitch(typing.copy(captureLowered = typing.panelFieldKey())).row)
        // Put down for another box, which says nothing about this one.
        assertNull(searchSwitch(typing.copy(captureLowered = "CLIPBOARD_SEARCH")).row)
    }

    @Test
    fun `a drag that can't go lower leaves a shorter height alone`() {
        assertNull(searchHeightToKeep(landed = 120, setting = 0, least = 120))
        assertNull(searchHeightToKeep(landed = 120, setting = 120, least = 120))
    }

    @Test
    fun `any other drag is kept`() {
        assertEquals(200, searchHeightToKeep(landed = 200, setting = 0, least = 120))
        // Down to the least it can be, from a taller height.
        assertEquals(120, searchHeightToKeep(landed = 120, setting = 200, least = 120))
        assertEquals(0, searchHeightToKeep(landed = 0, setting = 50, least = 0))
    }
}
