package com.wasimaster.wmkeyboard.ime.ui

import com.wasimaster.wmkeyboard.core.layout.Key
import com.wasimaster.wmkeyboard.core.layout.KeyAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Test

class DigitShuffleTest {
    private val pad = listOf(
        listOf(Key("1"), Key("2"), Key("3"), Key("⌫", action = KeyAction.Delete)),
        listOf(Key("4"), Key("5"), Key("6"), Key("-")),
        listOf(Key("7"), Key("8"), Key("9"), Key("⏎", action = KeyAction.Enter)),
        listOf(Key(","), Key("0", width = 2f), Key(".")),
    )

    private fun digitsOf(rows: List<List<Key>>) = rows.flatten().map { it.label }.filter { it[0].isDigit() }

    @Test
    fun `seed 0 is the pad as laid out`() {
        assertSame(pad, shuffleDigitKeys(pad, 0))
    }

    @Test
    fun `only the digits move, and every digit is still there`() {
        val shuffled = shuffleDigitKeys(pad, 1927)
        assertEquals(digitsOf(pad).sorted(), digitsOf(shuffled).sorted())
        for (r in pad.indices) {
            for (c in pad[r].indices) {
                val laidOut = pad[r][c]
                if (!laidOut.label[0].isDigit()) assertEquals(laidOut, shuffled[r][c])
                assertEquals(laidOut.width, shuffled[r][c].width)
            }
        }
    }

    @Test
    fun `one seed draws one order and another seed another`() {
        assertEquals(shuffleDigitKeys(pad, 42), shuffleDigitKeys(pad, 42))
        val orders = (1..20).map { digitsOf(shuffleDigitKeys(pad, it)) }.toSet()
        assertNotEquals(1, orders.size)
    }

    @Test
    fun `the letters of a password field move among letters and its digits among digits`() {
        val board = listOf(
            "12345".map { Key(it.toString()) },
            "qwert".map { Key(it.toString()) },
            listOf(Key("⇧", action = KeyAction.Shift), Key("a"), Key("s", width = 1.5f), Key("d"), Key(".")),
        )
        assertSame(board, shufflePasswordKeys(board, 0))
        val shuffled = shufflePasswordKeys(board, 1964)
        assertNotEquals(board, shuffled)
        assertEquals(board.flatten().map { it.label }.sorted(), shuffled.flatten().map { it.label }.sorted())
        for (r in board.indices) {
            for (c in board[r].indices) {
                val was = board[r][c]
                val now = shuffled[r][c]
                assertEquals(was.width, now.width)
                assertEquals(was.label[0].isLetter(), now.label[0].isLetter())
                assertEquals(was.label[0].isDigit(), now.label[0].isDigit())
                if (!was.label[0].isLetterOrDigit()) assertEquals(was, now)
            }
        }
    }
}
