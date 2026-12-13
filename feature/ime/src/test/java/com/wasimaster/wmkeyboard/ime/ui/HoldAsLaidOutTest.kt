package com.wasimaster.wmkeyboard.ime.ui

import com.wasimaster.wmkeyboard.core.layout.AddressHolds
import com.wasimaster.wmkeyboard.core.layout.AlternateEntry
import com.wasimaster.wmkeyboard.core.layout.BuiltInLayouts
import com.wasimaster.wmkeyboard.core.layout.Key
import com.wasimaster.wmkeyboard.core.layout.KeyAction
import com.wasimaster.wmkeyboard.core.layout.KeyRole
import com.wasimaster.wmkeyboard.core.layout.LayerSpec
import com.wasimaster.wmkeyboard.core.layout.LayoutLayer
import com.wasimaster.wmkeyboard.core.layout.LayoutSpec
import com.wasimaster.wmkeyboard.core.layout.alternateEntries
import com.wasimaster.wmkeyboard.core.layout.compile
import com.wasimaster.wmkeyboard.core.layout.holdAdditions
import com.wasimaster.wmkeyboard.core.layout.withoutHoldEntry
import com.wasimaster.wmkeyboard.core.script.ScriptId
import com.wasimaster.wmkeyboard.core.script.ScriptRegistry
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.ime.FieldKind
import com.wasimaster.wmkeyboard.ime.KeyboardUiState
import com.wasimaster.wmkeyboard.ime.LayoutSet
import com.wasimaster.wmkeyboard.ime.authoredHolds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A popup a key keeps to itself, drawn by a keyboard whose settings are all at their defaults (issue #1612). */
class HoldAsLaidOutTest {

    private fun spec(vararg keys: Key) = LayoutSpec(
        id = "custom_hold",
        name = "Hold",
        layers = mapOf(LayoutLayer.LETTERS.key to LayerSpec(listOf(listOf(Key("b")), keys.toList()))),
    )

    private fun state(spec: LayoutSpec, field: FieldKind = FieldKind.TEXT, settings: KeyboardSettings = KeyboardSettings()) =
        KeyboardUiState(
            settings = settings,
            layouts = LayoutSet(
                letters = spec.compile(LayoutLayer.LETTERS),
                symbols = spec.compile(LayoutLayer.SYMBOLS),
                symbolsShifted = spec.compile(LayoutLayer.SYMBOLS_SHIFTED),
                addressHolds = spec.addressHolds,
            ),
            fieldKind = field,
        )

    private fun drawn(state: KeyboardUiState): Key = currentLayout(state).rows.last().first()

    @Test
    fun `a shortcut nobody asked for is off a popup that keeps its own entries`() {
        val c = Key("c", longPress = listOf("ç", "ć"))
        // What the report was about: no setting changed, and Copy in the popup.
        val shown = drawn(state(spec(c)))
        assertTrue(shown.alternateEntries().last() is AlternateEntry.Action)
        assertTrue(c.holdAdditions(shown).last())
        // Taking it out is what keeps it out.
        val edited = c.withoutHoldEntry(shown, shown.alternateEntries().lastIndex)
        val after = drawn(state(spec(edited)))
        assertEquals(edited.alternateEntries(), after.alternateEntries())
        assertFalse(edited.holdAdditions(after).any { it })
    }

    @Test
    fun `an address field still adds its endings`() {
        val stop = Key(".", role = KeyRole.Period, longPress = listOf("…"), holdAsLaidOut = true)
        val held = drawn(state(spec(stop), FieldKind.URI)).longPress
        assertTrue(held.contains(".com"))
        assertEquals("…", held.last())
        assertEquals(listOf("…"), drawn(state(spec(stop))).longPress)
    }

    @Test
    fun `a layout's own endings show in their field and nowhere else`() {
        val stop = Key(".", role = KeyRole.Period, longPress = listOf("…"))
        val edited = spec(stop).copy(addressHolds = AddressHolds(webPeriod = Key(".", longPress = listOf(".io", "//"))))
        assertEquals(listOf(".io", "//", "…"), drawn(state(edited, FieldKind.URI)).longPress.take(3))
        assertEquals(".com", drawn(state(edited, FieldKind.EMAIL)).longPress.first())
        assertFalse(".io" in drawn(state(edited)).longPress)
    }

    @Test
    fun `endings that keep the popup to themselves are all of it, in that field`() {
        val stop = Key(".", role = KeyRole.Period, longPress = listOf("…"))
        val own = Key(".", longPress = listOf(".io"), holdAsLaidOut = true)
        val edited = spec(stop).copy(addressHolds = AddressHolds(webPeriod = own))
        val held = drawn(state(edited, FieldKind.URI))
        assertEquals(listOf(AlternateEntry.Character(".io")), held.alternateEntries())
        assertTrue("…" in drawn(state(edited)).longPress)
    }

    @Test
    fun `the at sign of an email field takes the entries written for it`() {
        val comma = Key(",", role = KeyRole.Comma, width = 1.5f, longPress = listOf("!"))
        val edited = spec(comma).copy(addressHolds = AddressHolds(emailComma = Key("@", longPress = listOf("_", "-"))))
        val key = drawn(state(edited, FieldKind.EMAIL))
        assertEquals("@", key.label)
        assertEquals(1.5f, key.width)
        assertEquals(listOf("_", "-"), key.longPress)
        assertEquals(emptyList<String>(), drawn(state(spec(comma), FieldKind.EMAIL)).longPress)
    }

    @Test
    fun `a script's full stop still takes the key and not its popup`() {
        val stop = Key(".", role = KeyRole.Period, longPress = listOf("…"), holdAsLaidOut = true)
        val bengali = state(spec(stop)).copy(script = ScriptRegistry[ScriptId.BENGALI])
        val key = drawn(bengali)
        assertEquals("।", key.output ?: key.label)
        assertEquals(listOf("…"), key.longPress)
    }

    @Test
    fun `the comma comes along when the key opens emoji, once`() {
        val comma = Key(",", role = KeyRole.Comma, longPress = listOf("!", ","), holdAsLaidOut = true)
        val key = drawn(state(spec(comma), settings = KeyboardSettings(commaAsEmoji = true)))
        assertEquals(KeyAction.Emoji, key.action)
        assertEquals(listOf(",", "!"), key.longPress)
    }

    @Test
    fun `a digit that keeps its popup takes no hold from a hidden row`() {
        val row = listOf(Key("1", longPress = listOf("¹"), holdAsLaidOut = true), Key("2"))
        val out = withHiddenRowHolds(row, listOf(Key("="), Key("\\")), lead = true)
        assertEquals(listOf("¹"), out[0].longPress)
        assertEquals(listOf("\\"), out[1].longPress)
    }

    @Test
    fun `the flag alone makes a key of an edited shipped layout authored`() {
        val qwerty = BuiltInLayouts.QWERTY
        val grid = qwerty.layer(LayoutLayer.LETTERS)!!
        val rows = grid.rows.map { row -> row.map { if (it.label == "e") it.copy(holdAsLaidOut = true) else it } }
        val edited = qwerty.copy(layers = qwerty.layers + (LayoutLayer.LETTERS.key to grid.copy(rows = rows)))
        assertEquals(listOf("e"), authoredHolds(edited, edited.compile(LayoutLayer.LETTERS)).map { it.label })
    }
}
