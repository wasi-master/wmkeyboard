package com.wasimaster.wmkeyboard.ime.ui

import com.wasimaster.wmkeyboard.core.layout.BuiltInLayouts
import com.wasimaster.wmkeyboard.core.layout.BuiltInPanelLayouts
import com.wasimaster.wmkeyboard.core.layout.Key
import com.wasimaster.wmkeyboard.core.layout.KeyAction
import com.wasimaster.wmkeyboard.core.layout.KeyboardLayout
import com.wasimaster.wmkeyboard.core.layout.LayerSpec
import com.wasimaster.wmkeyboard.core.layout.LayoutLayer
import com.wasimaster.wmkeyboard.core.layout.LayoutSpec
import com.wasimaster.wmkeyboard.core.layout.Layouts
import com.wasimaster.wmkeyboard.core.layout.PanelKind
import com.wasimaster.wmkeyboard.core.layout.PanelLayoutSpec
import com.wasimaster.wmkeyboard.core.layout.resolvePanelLayouts
import com.wasimaster.wmkeyboard.core.settings.DeviceForm
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.ime.FieldKind
import com.wasimaster.wmkeyboard.ime.KeyboardUiState
import com.wasimaster.wmkeyboard.ime.LayoutSet
import com.wasimaster.wmkeyboard.ime.compileLayoutSet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The Numpad tool's pad has four sources, in a fixed order: the typing
 * layout's own Numpad tab, the shared Numpad layout when edited, the layout's
 * authored Number layer (issue #55), and the shipped pad in the digit order
 * the tool's setting asks for.
 */
class NumpadPanelResolutionTest {

    private val base = LayoutSet(Layouts.QWERTY, Layouts.SYMBOLS, Layouts.SYMBOLS_SHIFTED)
    private fun firstLabel(spec: PanelLayoutSpec) = spec.grid.rows.first().first().label
    private fun firstDigit(spec: PanelLayoutSpec) =
        spec.grid.rows.first().first { it.label.singleOrNull()?.isDigit() == true }.label

    @Test
    fun `the shipped pad follows the calculator setting`() {
        val dialer = KeyboardUiState(layouts = base, panelLayouts = resolvePanelLayouts(emptyList()))
        assertEquals("1", firstDigit(dialer.panelLayout(PanelKind.NUMPAD)))
        val calculator = dialer.copy(settings = KeyboardSettings(numpadCalculatorLayout = true))
        assertEquals("7", firstDigit(calculator.panelLayout(PanelKind.NUMPAD)))
    }

    @Test
    fun `the shipped pad has its ways to the letters and the symbols, on rows of one width`() {
        // Issue #1765: Gboard's pad, ABC and !?# round the 0.
        val rows = BuiltInPanelLayouts.NUMPAD.grid.rows
        val bottom = rows.last()
        assertEquals(KeyAction.Letters, bottom.first().action)
        assertEquals(KeyAction.LayerSwitch(LayoutLayer.SYMBOLS.key), bottom[1].action)
        val widths = rows.map { row -> row.sumOf { it.width.toDouble() } }
        widths.forEach { assertEquals(4.8, it, 0.001) }
    }

    @Test
    fun `an authored Number layer beats the shipped pad and the setting`() {
        val number = KeyboardLayout(name = "n", rows = listOf(listOf(Key("9"))))
        val state = KeyboardUiState(
            layouts = base.copy(number = number),
            settings = KeyboardSettings(numpadCalculatorLayout = true),
            panelLayouts = resolvePanelLayouts(emptyList()),
        )
        assertEquals("9", firstLabel(state.panelLayout(PanelKind.NUMPAD)))
    }

    private fun gridsOf(spec: LayoutSpec, fieldKind: FieldKind = FieldKind.TEXT) = compileLayoutSet(
        spec, fieldKind, DeviceForm.PHONE, numberRowShown = false, secondaries = emptyMap(), television = false,
    )

    @Test
    fun `the number layer QWERTY carries for every layout is not one it authored`() {
        // The default layout, and a copy the user made to edit its letters:
        // read as authored, the shared pad hid the calculator order.
        for (spec in listOf(BuiltInLayouts.QWERTY, BuiltInLayouts.QWERTY.copy(id = "custom_1", name = "Mine"))) {
            val grids = gridsOf(spec)
            assertNull(grids.number)
            val state = KeyboardUiState(
                layouts = grids,
                settings = KeyboardSettings(numpadCalculatorLayout = true),
                panelLayouts = resolvePanelLayouts(emptyList()),
            )
            assertEquals("7", firstDigit(state.panelLayout(PanelKind.NUMPAD)))
            // The same for the pad a number field opens (issue #508).
            assertFalse(gridsOf(spec, FieldKind.NUMBER).numericAuthored)
        }
    }

    @Test
    fun `a number layer the user changed is still drawn on the pad`() {
        val key = LayoutLayer.NUMBER.key
        val rows = BuiltInLayouts.QWERTY.layers.getValue(key).rows
        val changed = LayerSpec(listOf(listOf(Key("9")) + rows.first().drop(1)) + rows.drop(1))
        val spec = BuiltInLayouts.QWERTY.copy(layers = BuiltInLayouts.QWERTY.layers + (key to changed))
        val state = KeyboardUiState(
            layouts = gridsOf(spec),
            settings = KeyboardSettings(numpadCalculatorLayout = true),
            panelLayouts = resolvePanelLayouts(emptyList()),
        )
        assertEquals("9", firstLabel(state.panelLayout(PanelKind.NUMPAD)))
        assertTrue(gridsOf(spec, FieldKind.NUMBER).numericAuthored)
    }

    @Test
    fun `a shared pad the user edited beats the Number layer, and the layout's own tab beats both`() {
        val number = KeyboardLayout(name = "n", rows = listOf(listOf(Key("9"))))
        val shared = PanelLayoutSpec(PanelKind.NUMPAD, LayerSpec(listOf(listOf(Key("S")))))
        val state = KeyboardUiState(
            layouts = base.copy(number = number),
            panelLayouts = resolvePanelLayouts(listOf(shared)),
        )
        assertEquals("S", firstLabel(state.panelLayout(PanelKind.NUMPAD)))
        val own = PanelLayoutSpec(PanelKind.NUMPAD, LayerSpec(listOf(listOf(Key("L")))))
        val withOwn = state.copy(layouts = state.layouts.copy(panels = mapOf(PanelKind.NUMPAD to own)))
        assertEquals("L", firstLabel(withOwn.panelLayout(PanelKind.NUMPAD)))
        // An unedited shared map carries the shipped pad, which must not
        // outrank the Number layer.
        assertEquals("shipped", BuiltInPanelLayouts.NUMPAD, resolvePanelLayouts(emptyList()).getValue(PanelKind.NUMPAD))
    }
}
