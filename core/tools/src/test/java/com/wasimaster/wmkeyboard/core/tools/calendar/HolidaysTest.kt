package com.wasimaster.wmkeyboard.core.tools.calendar

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Calendar tool's holidays (#1589): reading the file, and the file itself. */
class HolidaysTest {

    private val sample = listOf(
        "Y\t2027\t2029",
        "C\tAA\t",
        "p\tNew Year's Day\t\t=0101",
        "C\tBD\tbn",
        "p\tVictory Day\tবিজয় দিবস\t=1216",
        "pm\tEid al-Fitr\tঈদুল ফিতর\t0310+0311,,0215",
        "om\tA lunar day\t\t,1216",
        "p\tLeap day\t\t=0229",
        "C\tCC\tfr",
        "p\tNoël\t\t=1225",
    ).asSequence()

    @Test
    fun `a country's lines stop at the next country`() {
        val found = Holidays.parse(sample, "bd")!!
        assertEquals("BD", found.country)
        assertEquals("bn", found.language)
        assertEquals(setOf("Victory Day", "Eid al-Fitr", "A lunar day", "Leap day"), found.days.values.flatten().map { it.name }.toSet())
    }

    @Test
    fun `a fixed date is there every year and a moving one where it is listed`() {
        val days = Holidays.parse(sample, "BD")!!.days
        for (year in 2027..2029) assertEquals("Victory Day", days.getValue(EventDate(year, 12, 16)).first().name)
        assertTrue(EventDate(2027, 3, 10) in days)
        assertTrue(EventDate(2027, 3, 11) in days)
        assertTrue(days.keys.none { it.year == 2028 && it.month < 12 && it != EventDate(2028, 2, 29) })
        assertTrue(EventDate(2029, 2, 15) in days)
    }

    @Test
    fun `29 February is only in the years that have one`() {
        val days = Holidays.parse(sample, "BD")!!.days
        assertEquals(listOf(EventDate(2028, 2, 29)), days.filterValues { list -> list.any { it.name == "Leap day" } }.keys.toList())
    }

    @Test
    fun `public holidays come first and the flags are read`() {
        val both = Holidays.parse(sample, "BD")!!.days.getValue(EventDate(2028, 12, 16))
        assertEquals(listOf("Victory Day", "A lunar day"), both.map { it.name })
        assertEquals(listOf(true, false), both.map { it.public })
        assertEquals(listOf(false, true), both.map { it.mayShift })
        assertEquals("বিজয় দিবস", both.first().localName)
    }

    @Test
    fun `a country the file lacks has none`() {
        assertNull(Holidays.parse(sample, "ZZ"))
        assertNull(Holidays.parse(sample, ""))
        assertEquals(listOf("AA", "BD", "CC"), Holidays.countriesIn(sample))
    }

    @Test
    fun `the phone's region stands in until a country is picked`() {
        assertEquals("BD", Holidays.countryFor("", "bd"))
        assertEquals("FR", Holidays.countryFor("fr", "BD"))
        assertEquals("", Holidays.countryFor(" ", null))
    }

    // ---- The shipped file ----------------------------------------------------

    private val asset = File("../../app/src/main/assets/${Holidays.ASSET}")

    private fun shipped(country: String): CountryHolidays = asset.useLines { Holidays.parse(it, country) }!!

    private fun CountryHolidays.named(year: Int, month: Int, day: Int): Holiday? =
        days[EventDate(year, month, day)]?.firstOrNull()

    @Test
    fun `every line of the file reads`() {
        val years = asset.useLines { lines -> lines.first().split('\t') }
        val range = years[1].toInt()..years[2].toInt()
        assertTrue(range.last - range.first >= 5)
        val date = Regex("=\\d{4}|(?:\\d{4}(?:\\+\\d{4})*)?(?:,(?:\\d{4}(?:\\+\\d{4})*)?)*")
        asset.useLines { lines ->
            for (line in lines.drop(1)) {
                val fields = line.split('\t')
                if (fields[0] == "C") {
                    assertEquals(line, 3, fields.size)
                    assertTrue(line, fields[1].matches(Regex("[A-Z]{2}")))
                } else {
                    assertEquals(line, 4, fields.size)
                    assertTrue(line, fields[0] in setOf("p", "pm", "o", "om"))
                    assertTrue(line, fields[1].isNotBlank())
                    assertTrue(line, date.matches(fields[3]) && fields[3].any { it.isDigit() })
                    assertTrue(line, fields[3].split(',').size <= range.count())
                }
            }
        }
    }

    @Test
    fun `it covers many countries once each`() {
        val countries = asset.useLines { Holidays.countriesIn(it) }
        assertTrue(countries.size > 200)
        assertEquals(countries.distinct(), countries)
        for (code in listOf("BD", "IN", "US", "GB", "DE", "BR", "ID", "NG", "JP", "SA")) assertNotNull(code, shipped(code))
    }

    @Test
    fun `known days are where they should be`() {
        val bangladesh = shipped("BD")
        assertEquals("Victory Day", bangladesh.named(2027, 12, 16)?.name)
        assertEquals("বিজয় দিবস", bangladesh.named(2027, 12, 16)?.localName)
        assertFalse(bangladesh.named(2027, 12, 16)!!.mayShift)
        assertTrue(bangladesh.days.values.flatten().filter { it.name.startsWith("Eid") }.all { it.mayShift && it.public })
        val germany = shipped("DE")
        assertEquals("Tag der Deutschen Einheit", germany.named(2030, 10, 3)?.localName)
        assertTrue(germany.named(2027, 3, 26)!!.mayShift)
        // A weekday rule moves every year, and is certain all the same.
        val thanksgiving = shipped("US").named(2027, 11, 25)!!
        assertEquals("Thanksgiving Day", thanksgiving.name)
        assertFalse(thanksgiving.mayShift)
    }
}
