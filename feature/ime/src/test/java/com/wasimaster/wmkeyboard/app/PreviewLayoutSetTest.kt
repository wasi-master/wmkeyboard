package com.wasimaster.wmkeyboard.app

import com.wasimaster.wmkeyboard.core.layout.BuiltInLayouts
import com.wasimaster.wmkeyboard.core.layout.Key
import com.wasimaster.wmkeyboard.core.layout.LayerSpec
import com.wasimaster.wmkeyboard.core.layout.LayoutLayer
import com.wasimaster.wmkeyboard.core.layout.LayoutSpec
import com.wasimaster.wmkeyboard.core.layout.SymbolsPage
import com.wasimaster.wmkeyboard.core.settings.DeviceForm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The theme editor's preview reads a layout's grids the way the keyboard does. */
class PreviewLayoutSetTest {

    private fun gridsOf(spec: LayoutSpec) =
        previewLayoutSet(spec, DeviceForm.PHONE, numberRowShown = false, SymbolsPage.STANDARD, customs = emptyList())

    @Test
    fun `the number layer QWERTY carries for every layout leaves the preview's Numpad the shipped one`() {
        assertNull(gridsOf(BuiltInLayouts.QWERTY).number)
    }

    @Test
    fun `a number layer the user changed is previewed`() {
        val key = LayoutLayer.NUMBER.key
        val rows = BuiltInLayouts.QWERTY.layers.getValue(key).rows
        val changed = LayerSpec(listOf(listOf(Key("9")) + rows.first().drop(1)) + rows.drop(1))
        val spec = BuiltInLayouts.QWERTY.copy(layers = BuiltInLayouts.QWERTY.layers + (key to changed))
        assertEquals("9", gridsOf(spec).number?.rows?.first()?.first()?.label)
    }
}
