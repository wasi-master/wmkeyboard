package com.wasimaster.wmkeyboard.ime.ui

import com.wasimaster.wmkeyboard.core.layout.Key
import org.junit.Assert.assertEquals
import org.junit.Test

/** What the split settings come to, row by row. */
class SplitPlanTest {

    /** Smart taps and glides measure in key widths, so they need the one that is drawn. */
    @Test
    fun `the key width is the drawn one`() {
        // A gap of a quarter makes ten keys share 10 / 12.5 of the board.
        val plan = SplitPlan(gapPercent = 25)
        assertEquals(0.8f, plan.keyScale, 0.001f)
        val row = plan.cutRow((0..9).map { Key("$it") }, 10f)
        assertEquals(row.leftScale * 10f / (10f + row.gapWeight), plan.keyScale, 0.001f)
        // Halves at half their width halve the keys and leave the gap the rest.
        assertEquals(0.4f, SplitPlan(gapPercent = 25, halves = SplitHalfScales(0.5f, 0.5f)).keyScale, 0.001f)
    }
}
