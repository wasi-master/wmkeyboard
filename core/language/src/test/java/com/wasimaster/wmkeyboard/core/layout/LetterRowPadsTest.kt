package com.wasimaster.wmkeyboard.core.layout

import org.junit.Assert.assertEquals
import org.junit.Test

/** Side padding that moves the letters and leaves Shift and Delete at the edge (#1943). */
class LetterRowPadsTest {

    private val letters = List(10) { Key(('a' + it).toString()) }
    private val pads = LetterRowPads(left = 0.05f, right = 0.1f)

    @Test
    fun `a row of letters is padded at both ends`() {
        val (left, right) = letterPadWeights(letters, 10f, pads)
        val whole = 10f + left + right
        assertEquals(0.05f, left / whole, 1e-4f)
        assertEquals(0.1f, right / whole, 1e-4f)
    }

    @Test
    fun `an end held by delete keeps the edge`() {
        val row = letters + Key("", action = KeyAction.Delete)
        val (left, right) = letterPadWeights(row, 11f, pads)
        assertEquals(0f, right, 0f)
        assertEquals(0.05f, left / (11f + left), 1e-4f)
    }

    @Test
    fun `no padding leaves the row as it was`() {
        assertEquals(0f to 0f, letterPadWeights(letters, 10f, LetterRowPads.None))
        assertEquals(0f to 0f, letterPadWeights(emptyList(), 0f, pads))
    }

    @Test
    fun `joined rows move in only where each of them ends in a character`() {
        assertEquals(letterPadWeights(letters, 10f, pads), bandPadWeights(listOf(letters, letters), 10f, pads))
        val shifted = listOf(Key("", action = KeyAction.Shift)) + letters.drop(1)
        val (left, right) = bandPadWeights(listOf(letters, shifted), 10f, pads)
        assertEquals(0f, left, 0f)
        assertEquals(0.1f, right / (10f + right), 1e-4f)
    }
}
