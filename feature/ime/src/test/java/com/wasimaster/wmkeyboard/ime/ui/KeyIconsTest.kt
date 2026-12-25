package com.wasimaster.wmkeyboard.ime.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import com.wasimaster.wmkeyboard.core.icons.IconSlots
import com.wasimaster.wmkeyboard.core.settings.TextEditAction
import com.wasimaster.wmkeyboard.core.settings.ToolbarTool
import com.wasimaster.wmkeyboard.ime.EnterAction

/** Issue #187: a key can wear any bundled app icon, and the picker lists each drawing once. */
class KeyIconsTest {

    @Test
    fun `a bundled app icon resolves by name in any case`() {
        val vector = BuiltinIcons.catalog.getValue("EmojiEmotions").invoke()
        assertSame(vector, KeyIcons.byName("EmojiEmotions"))
        assertSame(vector, KeyIcons.byName("emojiemotions"))
        assertSame(vector, KeyIcons.byName(" EMOJIEMOTIONS "))
    }

    @Test
    fun `a key glyph name still wins over a bundled icon of the same name`() {
        assertSame(KeyIcons.catalog.getValue("search"), KeyIcons.byName("Search"))
    }

    @Test
    fun `an unknown or blank name draws the label`() {
        assertNull(KeyIcons.byName("mik"))
        assertNull(KeyIcons.byName(" "))
        assertNull(KeyIcons.byName(null))
    }

    @Test
    fun `the picker offers every drawing once, key glyphs first`() {
        val entries = KeyIcons.pickerEntries
        assertEquals(entries.size, entries.map { it.first.lowercase() }.toSet().size)
        assertEquals(entries.size, entries.map { it.second }.toSet().size)
        assertEquals(KeyIcons.catalog.keys.toList(), entries.take(KeyIcons.catalog.size).map { it.first })
        assertTrue(entries.size > KeyIcons.catalog.size)
    }

    @Test
    fun `every picker name resolves to the drawing it shows`() {
        for ((name, vector) in KeyIcons.pickerEntries) {
            assertSame(name, vector, KeyIcons.byName(name))
        }
    }

    @Test
    fun `every advertised name resolves`() {
        for (name in KeyIcons.names) assertNotNull(name, KeyIcons.byName(name))
    }

    @Test
    fun `an alias is searchable from the name the picker shows`() {
        assertTrue(KeyIcons.aliasesFor("paste").contains("clipboard"))
        assertTrue(KeyIcons.aliasesFor("language").contains("globe"))
        assertTrue(KeyIcons.aliasesFor("PASTE ").contains("clipboard"))
        assertTrue(KeyIcons.aliasesFor("SelectAll").isEmpty())
    }

    /**
     * Issue #223: a glyph the app draws somewhere but the picker never offers
     * reads as a missing icon. Every built-in drawing — tool, key, chrome,
     * emoji tab — has to be reachable from the picker.
     */
    @Test
    fun `every icon the app draws is offered by the picker`() {
        val offered = KeyIcons.pickerEntries.map { it.second }.toHashSet()
        for (tool in ToolbarTool.entries) {
            assertTrue(tool.name, IconDefaults.forTool(tool) in offered)
        }
        for (slot in IconDefaults.slots) {
            assertTrue(slot, IconDefaults.forSlot(slot) in offered)
        }
    }

    /** Built a slot at a time, no slot may be left without its drawing. */
    @Test
    fun `every slot has a drawing and keeps it`() {
        for (tool in ToolbarTool.entries) {
            assertSame(tool.name, IconDefaults.forTool(tool), IconDefaults.forSlot(IconSlots.forTool(tool)))
        }
        for (action in EnterAction.entries) {
            val slot = IconDefaults.enterActionSlot(action) ?: continue
            assertSame(slot, IconDefaults.forEnterAction(action), IconDefaults.forSlot(slot))
        }
        for (category in IconSlots.EMOJI_CATEGORIES) {
            val slot = IconSlots.forEmojiCategory(category)
            assertSame(slot, IconDefaults.forEmojiCategory(category), IconDefaults.forSlot(slot))
        }
        for ((slot, vector) in customButtonSlotIcons()) assertSame(slot, vector, IconDefaults.forSlot(slot))
        for (slot in IconSlots.all) assertNotNull(slot.id, IconDefaults.forSlot(slot.id))
    }

    @Test
    fun `a slot nobody named draws nothing, and an emoji category the smiley`() {
        assertNull(IconDefaults.forSlot("tool.no_such_tool"))
        assertNull(IconDefaults.forSlot("custom.button.a1b2"))
        assertNull(IconDefaults.forSlot("custom.toggle.no_such_switch"))
        assertNull(IconDefaults.forSlot(""))
        assertSame(IconDefaults.forEmojiCategory("smileys"), IconDefaults.forSlot("emoji_tab.no_such_category"))
    }

    /** Issue #863: with no icon of its own the key drew its spoken name, cut off. */
    @Test
    fun `both no space actions draw a tie of their own`() {
        assertSame(KeyboardIcons.NoSpace, textEditIcon(TextEditAction.NO_SPACE))
        assertSame(KeyboardIcons.NoSpaceNext, textEditIcon(TextEditAction.NO_SPACE_NEXT))
        assertSame(KeyboardIcons.NoSpace, KeyIcons.byName("no_space"))
        assertSame(KeyboardIcons.NoSpaceNext, KeyIcons.byName("no_space_next"))
        // The arc reads the same both ways; "after" is the way the text runs.
        assertFalse(KeyboardIcons.NoSpace.autoMirror)
        assertTrue(KeyboardIcons.NoSpaceNext.autoMirror)
    }
}
