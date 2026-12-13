package com.wasimaster.wmkeyboard.core.settings

import com.wasimaster.wmkeyboard.core.layout.BuiltInLayouts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The hold-symbol sets laid on a grid that is not QWERTY (#1800). */
class HoldSymbolPresetsTest {

    private fun rows(vararg rows: String) = rows.map { row -> row.map(Char::toString) }

    @Test
    fun `QWERTY gets the set as it is written`() {
        assertEquals(GboardHoldSymbols, holdSymbolsByPosition(GboardHoldSymbols, QwertyLetterRows))
        assertEquals(GboardNumberRowHoldSymbols, holdSymbolsByPosition(GboardNumberRowHoldSymbols, QwertyLetterRows))
    }

    @Test
    fun `QWERTZ has 1 to 0 along the top row`() {
        val placed = holdSymbolsByPosition(GboardHoldSymbols, rows("qwertzuiopü", "asdfghjklöä", "yxcvbnm"))
        assertEquals("1234567890", "qwertzuiop".map { placed[it.toString()] }.joinToString(""))
        assertEquals("*", placed["y"])
        assertNull(placed["ü"])
        assertEquals(GboardHoldSymbols["1"], placed["1"])
    }

    @Test
    fun `AZERTY keeps the symbol of the letter that moved rows`() {
        val placed = holdSymbolsByPosition(GboardHoldSymbols, rows("azertyuiop", "qsdfghjklm", "wxcvbn"))
        assertEquals("1234567890", "azertyuiop".map { placed[it.toString()] }.joinToString(""))
        assertEquals("@", placed["q"])
        assertEquals("*", placed["w"])
        assertEquals("?", placed["m"])
    }

    @Test
    fun `an unknown layout falls back to QWERTY`() {
        assertEquals(QwertyLetterRows, holdSymbolLetterRows(emptyList(), "nothing", emptyList()))
    }

    @Test
    fun `the default layout is laid out in its own order`() {
        val rows = holdSymbolLetterRows(emptyList(), BuiltInLayouts.DEFAULT_ID, emptyList())
        assertEquals(QwertyLetterRows, rows.map { row -> row.filter(::isOneLetter) })
    }
}
