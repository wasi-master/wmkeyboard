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
    fun `a grid carries the digits when it opens with all ten of them`() {
        val digits = "1234567890".map { Key(it.toString()) }
        val letters = "qwertyuiop".map { Key(it.toString()) }
        fun carries(vararg rows: List<Key>, glyphs: String? = null) =
            KeyboardLayout("x", rows.toList()).carriesDigits(glyphs)
        assertTrue(carries(digits, letters))
        // The keys of a converted Keyman layout, by what is on them.
        assertTrue(carries(digits.map { it.copy(action = KeyAction.KeymanKey(vkey = 49)) }, letters))
        // Only at the top: a row further down is not where the number row goes.
        assertFalse(carries(letters, digits))
        // One of them missing from the row, then found elsewhere on the page.
        assertFalse(carries(digits.dropLast(1), letters))
        assertTrue(carries(digits.dropLast(1), letters + Key("0")))
        // On the holds alone they are not on the keys.
        assertFalse(carries(letters.mapIndexed { i, key -> key.copy(longPress = listOf("$i")) }))
        assertFalse(carries())
    }

    @Test
    fun `a grid's own numerals count only where the keyboard shows the same ones`() {
        val khmer = "០១២៣៤៥៦៧៨៩"
        val row = khmer.map { Key(it.toString()) }
        val letters = "កខគឃង".map { Key(it.toString()) }
        val grid = KeyboardLayout("x", listOf(row, letters))
        assertTrue(grid.carriesDigits(khmer))
        assertFalse(grid.carriesDigits(null))
        assertFalse(grid.carriesDigits("٠١٢٣٤٥٦٧٨٩"))
        // Plain digits are redrawn in the numerals chosen, so they always match.
        val plain = KeyboardLayout("x", listOf("1234567890".map { Key(it.toString()) }, letters))
        assertTrue(plain.carriesDigits(khmer))
        // Not on a converted Keyman key, whose rules type the plain digit under
        // the numeral it is drawn with. One laid out with the numeral has it.
        fun KeyboardLayout.asKeyman() = copy(
            rows = rows.map { keys -> keys.map { it.copy(action = KeyAction.KeymanKey(vkey = 49)) } },
        )
        assertFalse(plain.asKeyman().carriesDigits(khmer))
        assertTrue(plain.asKeyman().carriesDigits(null))
        assertTrue(grid.asKeyman().carriesDigits(khmer))
        // Warang Citi's digits are two chars each.
        val warang = (0..9).joinToString("") { String(Character.toChars(0x118E0 + it)) }
        val wide = KeyboardLayout("x", listOf((0..9).map { Key(String(Character.toChars(0x118E0 + it))) }))
        assertTrue(wide.carriesDigits(warang))
    }

    @Test
    fun `a written row is the digits only with nothing else in it`() {
        val digits = "1234567890".map { Key(it.toString()) }
        assertTrue(digits.areDigits(null))
        assertTrue(digits.areDigits("०१२३४५६७८९"))
        assertFalse((digits + Key("-")).areDigits(null))
        assertFalse("another script's digits", "०१२३४५६७८९".map { Key(it.toString()) }.areDigits(null))
        assertTrue(BuiltInLayouts.defaultNumberRow(LayoutLayer.LETTERS).areDigits(null))
        assertFalse(BuiltInLayouts.defaultNumberRow(LayoutLayer.SYMBOLS_SHIFTED).areDigits(null))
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
