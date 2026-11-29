package com.wasimaster.wmkeyboard.core.layout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The rows the keyboard draws around a layer's grid are layout data (issue
 * #273): the built-in defaults live in core, and a layer can carry its own.
 */
class NumberRowTest {
    @Test
    fun `symbols 2 defaults to the arrow row and the rest to the digits`() {
        assertEquals(BuiltInLayouts.SYMBOLS_2_NUMBER_ROW, BuiltInLayouts.defaultNumberRow(LayoutLayer.SYMBOLS_SHIFTED))
        val digits = BuiltInLayouts.defaultNumberRow(LayoutLayer.LETTERS).map { it.label }
        assertEquals(listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"), digits)
    }

    @Test
    fun `a digit row of a layout's own counts wherever it touches letters`() {
        val digits = "1234567890".map { Key(it.toString()) }
        val arabicDigits = "\u0661\u0662\u0663\u0664\u0665".map { Key(it.toString()) }
        val letters = "qwertyuiop".map { Key(it.toString()) }
        val marks = ",.-!?".map { Key(it.toString()) }
        fun owns(vararg rows: List<Key>) = LayoutSpec(
            id = "x", name = "x", layers = mapOf(LayoutLayer.LETTERS.key to LayerSpec(rows.toList())),
        ).hasDigitRowOfItsOwn()
        assertTrue(owns(digits, letters))
        // #970: under another row, or under the letters.
        assertTrue(owns(marks, digits, letters))
        assertTrue(owns(letters, arabicDigits))
        assertFalse(owns(digits, marks, letters))
        assertFalse(owns(letters, marks))
        assertFalse(owns(digits.take(4), letters))
    }

    @Test
    fun `the built-in symbols layer leads with the digits it gives up`() {
        assertTrue(leadsWithDigitRow(BuiltInLayouts.default.compile(LayoutLayer.SYMBOLS).rows))
        assertFalse(leadsWithDigitRow(listOf(BuiltInLayouts.SYMBOLS_FILL_ROW)))
        assertFalse(leadsWithDigitRow(emptyList()))
    }

    @Test
    fun `a stored fill row survives the codec and an absent one stays null`() {
        val row = listOf(Key("§"), Key("¶"))
        val spec = LayerSpec(rows = listOf(listOf(Key("1"))), fillRow = row)
        val back = layoutJson.decodeFromString(LayerSpec.serializer(), layoutJson.encodeToString(LayerSpec.serializer(), spec))
        assertEquals(row, back.fillRow)
        val plain = layoutJson.decodeFromString(LayerSpec.serializer(), """{"rows":[]}""")
        assertNull(plain.fillRow)
    }

    @Test
    fun `a stored arrow row and a key's own hint survive the codec`() {
        val row = listOf(Key("", action = KeyAction.Shift), Key("←"))
        val hinted = Key(".", hint = ",?!")
        val spec = LayerSpec(rows = listOf(listOf(hinted)), arrowRow = row)
        val back = layoutJson.decodeFromString(LayerSpec.serializer(), layoutJson.encodeToString(LayerSpec.serializer(), spec))
        assertEquals(row, back.arrowRow)
        assertEquals(",?!", back.rows.single().single().hint)
        val plain = layoutJson.decodeFromString(LayerSpec.serializer(), """{"rows":[]}""")
        assertNull(plain.arrowRow)
        assertNull(LayoutSpec(id = "x", name = "x").arrowRowFor(LayoutLayer.LETTERS))
    }
}
