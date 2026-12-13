package com.wasimaster.wmkeyboard.core.layout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** The bottom row of the letters under the symbols pages (#1430). */
class LettersRowOnSymbolsTest {

    private val symbols = BuiltInLayouts.QWERTY.compile(LayoutLayer.SYMBOLS)

    private fun letters(vararg bottom: Key) = KeyboardLayout(
        name = "test",
        rows = listOf("qwertyuiop".map { Key(it.toString()) }, bottom.toList()),
    )

    private val enter = Key("⏎", action = KeyAction.Enter, width = 1.5f)
    private val space = Key(" ", action = KeyAction.Space, width = 5f)
    private val symbolsKey = Key("?123", action = KeyAction.Symbols, width = 1.5f)

    @Test
    fun `the row comes over with a way back to the letters in the symbols key's place`() {
        val page = symbols.withBottomRowOf(letters(symbolsKey, Key("!"), space, Key("?"), enter))
        val row = page.rows.last()
        assertEquals(KeyAction.Letters, row.first().action)
        assertEquals(1.5f, row.first().width)
        assertEquals(listOf("!", "?"), row.filter { it.action == KeyAction.Text }.map { it.label })
        assertEquals(symbols.rows.dropLast(1), page.rows.dropLast(1))
    }

    @Test
    fun `a letters row with no symbols key leaves the page its way back`() {
        val page = symbols.withBottomRowOf(letters(Key("!"), space, enter))
        assertTrue(page.rows.last().any { it.action == KeyAction.Letters })
    }

    @Test
    fun `widths follow the page's own grid`() {
        val twenty = KeyboardLayout(
            name = "wide",
            rows = listOf(
                List(20) { Key("a") },
                listOf(symbolsKey.copy(width = 4f), space.copy(width = 12f), enter.copy(width = 4f)),
            ),
        )
        val row = symbols.withBottomRowOf(twenty).rows.last()
        assertEquals(listOf(2f, 6f, 2f), row.map { it.width })
    }

    @Test
    fun `a row laid out by hand stays laid out by hand`() {
        val arranged = letters(symbolsKey, space, enter).copy(bottomRowAsLaidOut = true, rowHeights = listOf(1f, 1.4f))
        val page = symbols.withBottomRowOf(arranged)
        assertTrue(page.bottomRowAsLaidOut)
        assertEquals(1.4f, page.rowHeights?.last())
        assertFalse(symbols.withBottomRowOf(letters(symbolsKey, space, enter)).bottomRowAsLaidOut)
    }

    @Test
    fun `a page with no bottom row to take over is left alone`() {
        assertSame(symbols, symbols.withBottomRowOf(letters(Key("a"), Key("b"))))
        val pad = symbols.copy(digitPad = true)
        assertSame(pad, pad.withBottomRowOf(letters(symbolsKey, space, enter)))
    }
}
