package com.wasimaster.wmkeyboard.ime.ui.calendar

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

/** The month and the view switch sharing the calendar's header. */
class MonthHeaderFitTest {

    /** "Dec 2026" and "Dec" beside three words, three glyphs or one button. */
    private fun fit(room: Dp) =
        monthHeaderFit(room, full = 63.dp, short = 28.dp, words = 156.dp, icons = 102.dp, next = 34.dp)

    @Test
    fun `the switch keeps its words where the whole month fits beside them`() {
        assertEquals(MonthHeaderFit(ViewSwitchForm.WORDS, year = true), fit(219.dp))
        assertEquals(MonthHeaderFit(ViewSwitchForm.ICONS, year = true), fit(218.dp))
    }

    @Test
    fun `the year goes before the month does`() {
        assertEquals(MonthHeaderFit(ViewSwitchForm.ICONS, year = true), fit(165.dp))
        assertEquals(MonthHeaderFit(ViewSwitchForm.ICONS, year = false), fit(164.dp))
        assertEquals(MonthHeaderFit(ViewSwitchForm.ICONS, year = false), fit(130.dp))
    }

    @Test
    fun `the narrowest header has one button for the next view`() {
        assertEquals(MonthHeaderFit(ViewSwitchForm.NEXT, year = true), fit(129.dp))
        assertEquals(MonthHeaderFit(ViewSwitchForm.NEXT, year = false), fit(90.dp))
    }

    @Test
    fun `arrows that never change shape only cost the year`() {
        fun arrows(room: Dp) = monthHeaderFit(room, full = 63.dp, short = 28.dp, words = 70.dp, icons = 70.dp, next = 70.dp)
        assertEquals(true, arrows(133.dp).year)
        assertEquals(false, arrows(132.dp).year)
        assertEquals(false, arrows(80.dp).year)
    }
}
