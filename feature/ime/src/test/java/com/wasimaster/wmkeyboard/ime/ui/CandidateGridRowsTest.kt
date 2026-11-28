package com.wasimaster.wmkeyboard.ime.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class CandidateGridRowsTest {

    @Test
    fun `single and two-char words pack into uniform 1-cell columns`() {
        val rows = packAdaptiveGridRows(
            widthsPx = listOf(100, 140, 150, 120, 145),
            cellPx = 156,
            columns = 4,
            fillWrappedRows = true,
        )
        assertEquals(2, rows.size)
        assertEquals(listOf(0 to 1, 1 to 1, 2 to 1, 3 to 1), rows[0])
        assertEquals(listOf(4 to 1), rows[1])
    }

    @Test
    fun `wrapped rows distribute leftover cells while last row keeps natural spans`() {
        val rows = packAdaptiveGridRows(
            widthsPx = listOf(140, 140, 140, 260, 140),
            cellPx = 156,
            columns = 4,
            fillWrappedRows = true,
        )
        assertEquals(2, rows.size)
        // First 3 items (1+1+1 = 3) wrapped before the 2-cell item, so item 0 gets the spare cell.
        assertEquals(listOf(0 to 2, 1 to 1, 2 to 1), rows[0])
        assertEquals(listOf(3 to 2, 4 to 1), rows[1])
    }

    @Test
    fun `non-filled mode leaves wrapped row spans untouched`() {
        val rows = packAdaptiveGridRows(
            widthsPx = listOf(140, 140, 140, 260),
            cellPx = 156,
            columns = 4,
            fillWrappedRows = false,
        )
        assertEquals(2, rows.size)
        assertEquals(listOf(0 to 1, 1 to 1, 2 to 1), rows[0])
        assertEquals(listOf(3 to 2), rows[1])
    }
}
