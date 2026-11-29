package com.wasimaster.wmkeyboard.core.selection

import com.wasimaster.wmkeyboard.core.script.NumeralSystem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DigitScriptsTest {

    @Test
    fun `ascii digits and letters are not foreign`() {
        for (text in listOf("2024", "abc", "আমি", "")) {
            assertFalse(text, DigitScripts.hasForeignDigits(text))
            assertNull(text, DigitScripts.toAsciiDigits(text))
        }
    }

    @Test
    fun `every script converts, the rest of the text untouched`() {
        assertEquals("01712-345678", DigitScripts.toAsciiDigits("০১৭১২-৩৪৫৬৭৮"))
        assertEquals("012", DigitScripts.toAsciiDigits("٠١٢"))
        assertEquals("1403", DigitScripts.toAsciiDigits("۱۴۰۳"))
        assertEquals("2024", DigitScripts.toAsciiDigits("२०२४"))
        assertEquals("৳1,234.50", DigitScripts.toAsciiDigits("৳১,২৩৪.৫০"))
        assertEquals("123", DigitScripts.toAsciiDigits("１２３"))
    }

    @Test
    fun `every numeral system round-trips its ten glyphs`() {
        for (system in NumeralSystem.entries) {
            val digits = system.digits ?: continue
            assertEquals(system.name, "0123456789", DigitScripts.toAsciiDigits(digits))
        }
    }

    @Test
    fun `digits outside the BMP convert whole, the text around them untouched`() {
        fun digits(zero: Int, vararg values: Int) = values.joinToString("") { String(Character.toChars(zero + it)) }
        val warangCiti = digits(0x118E0, 2, 0, 2, 4)
        assertEquals("2024", DigitScripts.toAsciiDigits(warangCiti))
        // Adlam, which no numeral system here lists.
        assertEquals("19 😀 x7", DigitScripts.toAsciiDigits("${digits(0x1E950, 1, 9)} 😀 x7"))
        // Letters that share a Warang Citi digit's first char are not digits.
        val letters = String(Character.toChars(0x118A0)) + "😀"
        assertFalse(DigitScripts.hasForeignDigits(letters))
        assertNull(DigitScripts.toAsciiDigits(letters))
        // What offers the Digits action reads them the same way.
        assertTrue(SelectionMacros.detectContent(warangCiti).hasForeignDigits)
        assertFalse(SelectionMacros.detectContent(letters).hasForeignDigits)
    }
}
