package com.wasimaster.wmkeyboard.core.tools

import com.wasimaster.wmkeyboard.core.settings.ToolbarTool
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** More date words (#413): what points back, spans counted in words, and the holidays. */
class DateWordsTest {

    /** Monday, 10 August 2026, a quarter past two in the afternoon. */
    private val today = CalendarSystems.gregorianToJdn(2026, 8, 10)
    private val now = 14 * 60 + 15

    private fun find(text: String) = DateWords.find(text, today, now)

    private fun day(year: Int, month: Int, day: Int) = CalendarSystems.gregorianToJdn(year, month, day)

    @Test
    fun `today and the days behind it`() {
        assertEquals("Mon 10 Aug", find("done today")?.annotation)
        assertEquals("Sun 9 Aug", find("I sent it yesterday")?.annotation)
        val before = find("the day before yesterday")
        assertEquals(today - 2, before?.jdn)
        assertEquals("day before yesterday", before?.phrase)
    }

    @Test
    fun `last goes back by its unit`() {
        assertEquals(today - 7, find("last week")?.jdn)
        assertEquals(day(2026, 7, 10), find("last month")?.jdn)
        assertEquals(day(2025, 8, 10), find("last year")?.jdn)
        assertEquals(day(2027, 8, 10), find("next year")?.jdn)
        assertEquals(day(2036, 8, 10), find("next decade")?.jdn)
        val friday = find("since last friday")
        assertEquals(day(2026, 8, 7), friday?.jdn)
        assertEquals("7 Aug", friday?.annotation)
        assertEquals("a week back, not today", today - 7, find("last monday")?.jdn)
    }

    @Test
    fun `counted spans go both ways`() {
        assertEquals(today - 21, find("3 weeks ago")?.jdn)
        assertEquals(today + 21, find("3 weeks from now")?.jdn)
        assertEquals(day(2028, 8, 10), find("see you in 2 years")?.jdn)
        assertEquals("in 2 years", find("see you in 2 years")?.phrase)
        assertEquals("Thu 10 Aug 2028", find("in 2 years")?.annotation)
        assertEquals(today + 14, find("in a fortnight")?.jdn)
        assertEquals(today - 14, find("a couple of weeks ago")?.jdn)
        assertEquals(day(2016, 8, 10), find("a decade ago")?.jdn)
        assertNull("no way to tell which way", find("3 weeks"))
        assertNull(find("1.5 weeks ago"))
    }

    @Test
    fun `hours say the time, and need the clock`() {
        assertEquals("Mon 10 Aug 09:15", find("5 hours ago")?.annotation)
        assertEquals("Tue 11 Aug 00:15", find("in 10 hours")?.annotation)
        assertEquals("Mon 10 Aug 9:15 am", DateWords.find("5 hours ago", today, now, hour24 = false)?.annotation)
        assertNull(DateWords.find("5 hours ago", today))
    }

    @Test
    fun `holidays are the next one, or the last`() {
        assertEquals(day(2026, 12, 25), find("see you at christmas")?.jdn)
        assertEquals(day(2025, 12, 25), find("last christmas")?.jdn)
        assertEquals(day(2026, 12, 24), find("christmas eve")?.jdn)
        assertEquals(day(2026, 12, 31), find("New Year’s Eve")?.jdn)
        assertEquals(day(2027, 1, 1), find("new years day")?.jdn)
        assertNull(find("merry christmas"))
    }

    @Test
    fun `the end of another word is not a phrase`() {
        assertNull(find("usatoday"))
        assertNull(find("#today"))
        assertNull(find("news.today"))
        assertNull(find("plain words"))
        assertNull(find("today\n"))
    }

    private val ctx = SmartSuggest.Context(
        todayJdn = today,
        enabledTools = ToolbarTool.entries,
        dateWords = true,
        nowMinute = now,
    )

    @Test
    fun `a bare span keeps its unit answer and offers the day beside it`() {
        val hit = SmartSuggest.detect("give me 2 days", ctx)
        assertEquals(SmartSuggest.Kind.UNIT, hit?.kind)
        assertEquals("Wed, 12 Aug", hit?.other?.label)
        assertEquals("2 days (Wed 12 Aug)", hit?.other?.insert)
        assertEquals("2 days".length, hit?.other?.replaceSpan)
        assertNull(SmartSuggest.detect("give me 2 days", ctx.copy(dateWords = false))?.other)
        assertNull("a length has no day", SmartSuggest.detect("2 km", ctx)?.other)
    }

    @Test
    fun `a span with a direction is a date, not hours`() {
        val hit = SmartSuggest.detect("back in 2 years", ctx)
        assertEquals(SmartSuggest.Kind.DATE, hit?.kind)
        assertEquals("in 2 years (Thu 10 Aug 2028)", hit?.insert)
    }

    @Test
    fun `the words wait for their switch`() {
        assertEquals("yesterday (Sun 9 Aug)", SmartSuggest.detect("yesterday", ctx)?.insert)
        assertNull(SmartSuggest.detect("yesterday", ctx.copy(dateWords = false)))
        assertNull(SmartSuggest.detect("yesterday", ctx.copy(dateChips = false)))
    }

    @Test
    fun `a fortnight and a decade point ahead without the switch`() {
        val off = ctx.copy(dateWords = false)
        val fortnight = SmartSuggest.detect("fortnight", off)
        assertEquals(SmartSuggest.Kind.DATE, fortnight?.kind)
        assertEquals("fortnight (Mon 24 Aug)", fortnight?.insert)
        assertEquals("a fortnight (Mon 24 Aug)", SmartSuggest.detect("see you a fortnight", off)?.insert)
        assertEquals("in a fortnight (Mon 24 Aug)", SmartSuggest.detect("back in a fortnight", off)?.insert)
        assertEquals("next fortnight (Mon 24 Aug)", SmartSuggest.detect("next fortnight", off)?.insert)
        assertEquals(day(2036, 8, 10), DateWords.aheadByDefault("Decade", today)?.jdn)
        assertNull(SmartSuggest.detect("fortnight", off.copy(dateChips = false)))
    }

    @Test
    fun `a length of time or a time gone by is no date ahead`() {
        val not = listOf(
            "last fortnight", "every fortnight", "once a fortnight", "for a decade", "this decade", "the decade",
            "the last decade", "two fortnight", "decades", "fortnights", "xdecade", "#decade", "decade ago",
        )
        for (text in not) assertNull(text, DateWords.aheadByDefault(text, today))
        assertEquals(today - 14, find("last fortnight")?.jdn)
    }
}
