package com.wasimaster.wmkeyboard.core.layout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The grid an imported input method is typed on: its caps, with Shift and without. */
class InputMethodLayoutTest {

    private fun LayoutSpec.key(typed: String): Key =
        layers.getValue(LayoutLayer.LETTERS.key).rows.flatten().first { it.output == typed }

    @Test
    fun `a cap the method names for a capital is drawn with Shift on, and Shift still types the capital`() {
        val layout = InputMethodLayouts.build(
            id = "im_test",
            name = "Caps",
            langId = "",
            binding = InputMethodBinding("im_test"),
            keys = setOf('a', 'A', 'b'),
            labels = mapOf('a' to "日", 'A' to "曰"),
            shifted = true,
        )
        val a = layout.key("a")
        assertEquals("日", a.label)
        assertEquals("曰", a.shiftLabel)
        assertEquals("A", a.shiftText)
        // A capital with no cap of its own draws and types itself.
        val b = layout.key("b")
        assertEquals("B", b.shiftLabel)
        assertNull(b.shiftText)
    }

    @Test
    fun `a method with no capitals has no shift text`() {
        val layout = InputMethodLayouts.build(
            id = "im_test",
            name = "Table",
            langId = "",
            binding = InputMethodBinding("im_test"),
            keys = setOf('a'),
            labels = mapOf('a' to "日", 'A' to "曰"),
        )
        val a = layout.key("a")
        assertNull(a.shiftLabel)
        assertNull(a.shiftText)
    }
}
