package com.wasimaster.wmkeyboard.ime.ui

import com.wasimaster.wmkeyboard.core.keyman.KeymanLayers
import com.wasimaster.wmkeyboard.core.layout.BuiltInLayouts
import com.wasimaster.wmkeyboard.core.layout.Key
import com.wasimaster.wmkeyboard.core.layout.KeyAction
import com.wasimaster.wmkeyboard.core.layout.KeymanTarget
import com.wasimaster.wmkeyboard.core.layout.KeyboardLayout
import com.wasimaster.wmkeyboard.core.layout.LayerSpec
import com.wasimaster.wmkeyboard.core.layout.LayoutLayer
import com.wasimaster.wmkeyboard.core.layout.LayoutSpec
import com.wasimaster.wmkeyboard.core.layout.language
import com.wasimaster.wmkeyboard.core.script.NumeralSystem
import com.wasimaster.wmkeyboard.core.script.VERBATIM_DIGITS
import com.wasimaster.wmkeyboard.core.settings.DeviceForm
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.core.settings.LayoutBehaviorSettings
import com.wasimaster.wmkeyboard.ime.FieldKind
import com.wasimaster.wmkeyboard.ime.KeyboardUiState
import com.wasimaster.wmkeyboard.ime.LayoutMode
import com.wasimaster.wmkeyboard.ime.compileLayoutSet
import com.wasimaster.wmkeyboard.ime.ownDigitsRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A layout whose letters page opens with a row of digits (the Cantonese ones,
 * the converted desktop keyboards) had the number row over it as well, so the
 * same ten digits were drawn twice.
 */
class NumberRowOwnDigitsTest {

    private val qwerty = BuiltInLayouts.QWERTY
    private val letterRows = qwerty.layers.getValue(LayoutLayer.LETTERS.key).rows
    private val digits = "1234567890".map { Key(it.toString()) }
    private val signs = "!@#$%^&*()".map { Key(it.toString()) }

    private fun LayoutSpec.with(layer: LayoutLayer, grid: LayerSpec) = copy(layers = layers + (layer.key to grid))

    /** QWERTY under [top], as a shipped layout would have it: nothing in it is the user's own. */
    private fun ledBy(top: List<Key>) = qwerty.with(LayoutLayer.LETTERS, LayerSpec(listOf(top) + letterRows))

    private val own = ledBy(digits)

    /** Settings under which the number row draws १ to ०. */
    private val devanagari = LayoutBehaviorSettings(numeralSystemByLang = mapOf("en" to NumeralSystem.DEVANAGARI))

    private fun state(
        spec: LayoutSpec,
        behavior: LayoutBehaviorSettings = LayoutBehaviorSettings(),
        numberRow: Boolean = true,
        form: DeviceForm = DeviceForm.PHONE,
        shipped: Boolean = false,
    ): KeyboardUiState {
        val settings = KeyboardSettings(numberRow = numberRow, layoutBehavior = behavior)
        val set = compileLayoutSet(
            spec, FieldKind.TEXT, form, numberRow, secondaries = emptyMap(), television = false,
            ownDigits = settings.ownDigitsRule(spec.language()),
        )
        return KeyboardUiState(
            settings = settings,
            language = spec.language(),
            // An edited QWERTY's digit keys are new to it, so they count as written.
            layouts = if (shipped) set.copy(authoredHolds = emptySet()) else set,
        )
    }

    private fun KeyboardLayout.count(action: KeyAction) = rows.flatten().count { it.action == action }

    private fun KeyboardUiState.digitKey(digit: String) =
        currentLayout(this).rows.first().first { (it.output ?: it.label) == digit }

    @Test
    fun `the number row stays away from a page with a digit row of its own`() {
        assertFalse(numberRowShown(state(own)))
        assertTrue(numberRowShown(state(qwerty)))
    }

    @Test
    fun `it stays away on every layer, so the board keeps one height`() {
        val typing = state(own.with(LayoutLayer.FN, LayerSpec(letterRows)))
        for (mode in listOf(LayoutMode.SYMBOLS, LayoutMode.SYMBOLS_SHIFTED, LayoutMode.FN)) {
            val there = typing.copy(layoutMode = mode)
            assertFalse(mode.name, numberRowShown(there))
            assertEquals(mode.name, keyRowsHeight(typing), keyRowsHeight(there))
        }
        // And the same board as with the setting off.
        assertEquals(keyRowsHeight(state(own, numberRow = false)), keyRowsHeight(state(own)))
    }

    @Test
    fun `a tablet has one row of digits too, and its own backspace`() {
        for (form in listOf(DeviceForm.SMALL_TABLET, DeviceForm.LARGE_TABLET)) {
            val tablet = state(own, form = form)
            assertFalse(form.name, numberRowShown(tablet))
            assertEquals(form.name, 1, tablet.layouts.letters.count(KeyAction.Delete))
            // One with no digits of its own still hands its backspace up.
            val plain = state(qwerty, form = form)
            assertTrue(form.name, numberRowShown(plain))
            if (plain.layouts.gridWidth != null) {
                assertEquals(form.name, 0, plain.layouts.letters.count(KeyAction.Delete))
            }
        }
    }

    @Test
    fun `a keypad still gets its row of symbols`() {
        assertTrue(numberRowShown(state(own).copy(fieldKind = FieldKind.PHONE)))
        assertFalse(numberRowShown(state(own, numberRow = false).copy(fieldKind = FieldKind.PHONE)))
    }

    @Test
    fun `a row written for the slot is drawn unless it is the digits again`() {
        assertTrue(numberRowShown(state(own, LayoutBehaviorSettings(customNumberRow = signs))))
        assertFalse(numberRowShown(state(own, LayoutBehaviorSettings(customNumberRow = digits))))
        val page = own.layers.getValue(LayoutLayer.LETTERS.key)
        assertTrue(numberRowShown(state(own.with(LayoutLayer.LETTERS, page.copy(numberRow = signs)))))
        assertFalse(numberRowShown(state(own.with(LayoutLayer.LETTERS, page.copy(numberRow = digits)))))
    }

    @Test
    fun `a row written for another layer is drawn as well`() {
        val symbols = own.layers.getValue(LayoutLayer.SYMBOLS.key).copy(numberRow = signs)
        assertTrue(numberRowShown(state(own.with(LayoutLayer.SYMBOLS, symbols)).copy(layoutMode = LayoutMode.SYMBOLS)))
        val second = own.layers.getValue(LayoutLayer.SYMBOLS_SHIFTED.key).copy(numberRow = signs)
        val onSecond = state(own.with(LayoutLayer.SYMBOLS_SHIFTED, second)).copy(layoutMode = LayoutMode.SYMBOLS_SHIFTED)
        assertTrue(numberRowShown(onSecond))
        val fn = LayerSpec(letterRows, numberRow = signs)
        assertTrue(numberRowShown(state(own.with(LayoutLayer.FN, fn)).copy(layoutMode = LayoutMode.FN)))
    }

    @Test
    fun `keys that type the plain digits leave the row where it draws other numerals`() {
        // A text key is drawn and typed in the numerals chosen.
        assertFalse(numberRowShown(state(own, devanagari)))
        val keyman = ledBy(digits.map { it.copy(action = KeyAction.KeymanKey(vkey = 49)) })
        assertFalse(numberRowShown(state(keyman)))
        assertTrue(numberRowShown(state(keyman, devanagari)))
    }

    @Test
    fun `its bare digits hold what the number row would`() {
        val shipped = state(own, shipped = true)
        val row = BuiltInLayouts.defaultNumberRow(LayoutLayer.LETTERS)
        for (key in row) assertEquals(key.longPress, shipped.digitKey(key.label).longPress.take(key.longPress.size))
        assertFalse(shipped.digitKey("1").hideHint)
        val quiet = state(own, LayoutBehaviorSettings(numberRowHints = false), shipped = true)
        assertTrue(quiet.digitKey("1").hideHint)
        // The other numerals come first there, as they do on the row.
        val hindi = state(own, devanagari, shipped = true)
        assertEquals(numberRowHolds(hindi, row).first().longPress, hindi.digitKey("1").longPress)
        assertTrue(hindi.digitKey("1").longPress.first().startsWith(VERBATIM_DIGITS))
    }

    @Test
    fun `holds a layout wrote for its digits are left alone`() {
        val written = ledBy(listOf(Key("1", longPress = listOf("¡"))) + digits.drop(1))
        assertEquals(listOf("¡"), state(written, shipped = true).digitKey("1").longPress)
        // A popup left empty on a layout of the user's own is one they wrote.
        assertEquals(emptyList<String>(), state(own).digitKey("1").longPress)
        // Nothing went missing with the row off.
        assertEquals(emptyList<String>(), state(own, numberRow = false, shipped = true).digitKey("1").longPress)
    }

    @Test
    fun `a Keyman digit holds its shifted key first, then the row's`() {
        val held = KeymanTarget(vkey = 49, modifiers = 16)
        val keys = digits.map { it.copy(action = KeyAction.KeymanKey(vkey = 49)) }
        val shifted = digits.map { Key("+", action = KeyAction.KeymanKey(vkey = 49, modifiers = 16)) }
        val spec = ledBy(keys).let {
            it.copy(layers = it.layers + (KeymanLayers.SHIFT to LayerSpec(listOf(shifted) + letterRows)))
        }
        val key = state(spec, LayoutBehaviorSettings(shiftedPopupKeys = true), shipped = true).digitKey("1")
        val row = BuiltInLayouts.defaultNumberRow(LayoutLayer.LETTERS).first().longPress
        assertEquals(listOf("+") + row, key.longPress)
        // By place: the first goes through the rules, the rest type their text.
        val targets = (key.action as KeyAction.KeymanKey).longPress
        assertEquals(listOf(held) + row.map { KeymanTarget(text = it) }, targets)
    }
}
