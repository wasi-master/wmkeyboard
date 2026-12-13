package com.wasimaster.wmkeyboard.core.tools.calendar

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

/** iCalendar files read and written (#1789). */
class IcsTest {

    private val dhaka = TimeZone.getTimeZone("Asia/Dhaka")
    private val berlin = TimeZone.getTimeZone("Europe/Berlin")
    private val day = EventDate(2026, 12, 19)

    private fun file(vararg body: String, eol: String = "\r\n") =
        (listOf("BEGIN:VCALENDAR", "VERSION:2.0") + body + "END:VCALENDAR").joinToString(eol, postfix = eol).toByteArray()

    private fun event(vararg lines: String) = arrayOf("BEGIN:VEVENT", "UID:a@b", *lines, "END:VEVENT")

    private fun read(vararg body: String) = Ics.read(file(*body), dhaka)!!

    private fun one(vararg lines: String) = read(*event(*lines)).events.single()

    @Test fun aFileThatIsNoCalendarIsRefused() {
        assertNull(Ics.read("hello: world".toByteArray(), dhaka))
        assertNull(Ics.read(ByteArray(0), dhaka))
    }

    @Test fun aTimedEventInAZoneByName() {
        val e = one("SUMMARY:Standup", "DTSTART;TZID=Europe/Berlin:20261219T093000", "DTEND;TZID=Europe/Berlin:20261219T100000")
        assertEquals("Standup", e.title)
        assertEquals(EventTimes.millis(day, 9 * 60 + 30, berlin), e.start)
        assertEquals(30 * EventDraft.MINUTE_MS, e.end - e.start)
        assertEquals("Europe/Berlin", e.zoneId)
        assertFalse(e.allDay)
    }

    @Test fun textIsUnescapedAndItsFoldsJoinedEvenInsideALetter() {
        val summary = "SUMMARY:Café\\, tea\\; cake\\nand a \\\\".toByteArray()
        // Cut between the two bytes of é.
        val cut = summary.indexOf(0xC3.toByte()) + 1
        val bytes = file("@@").let { whole ->
            val at = String(whole, Charsets.ISO_8859_1).indexOf("@@")
            val event = "BEGIN:VEVENT\r\nUID:1\r\nDTSTART:20261219T100000Z\r\n".toByteArray() +
                summary.copyOfRange(0, cut) + "\r\n ".toByteArray() + summary.copyOfRange(cut, summary.size) + "\r\nEND:VEVENT".toByteArray()
            whole.copyOfRange(0, at) + event + whole.copyOfRange(at + 2, whole.size)
        }
        assertEquals("Café, tea; cake\nand a \\", Ics.read(bytes, dhaka)!!.events.single().title)
    }

    @Test fun bareLineFeedsAndAByteOrderMarkRead() {
        val bytes = "﻿".toByteArray() + file(*event("DTSTART:20261219T100000Z"), eol = "\n")
        assertEquals(1, Ics.read(bytes, dhaka)!!.events.size)
    }

    @Test fun anAllDayEventRunsToTheMidnightAfterItsLastDay() {
        val e = one("DTSTART;VALUE=DATE:20261219", "DTEND;VALUE=DATE:20261221")
        assertTrue(e.allDay)
        assertEquals(EventTimes.millis(day, 0, EventDraft.UTC), e.start)
        assertEquals(2 * EventDraft.DAY_MS, e.end - e.start)
        assertEquals("UTC", e.zoneId)
        // With no end it is the one day.
        assertEquals(EventDraft.DAY_MS, one("DTSTART;VALUE=DATE:20261219").let { it.end - it.start })
    }

    @Test fun outlooksWholeDayIsAnAllDayEvent() {
        val e = one("DTSTART;TZID=Europe/Berlin:20261219T000000", "DTEND;TZID=Europe/Berlin:20261220T000000", "X-MICROSOFT-CDO-ALLDAYEVENT:TRUE")
        assertTrue(e.allDay)
        assertEquals(EventTimes.millis(day, 0, EventDraft.UTC), e.start)
        assertEquals(EventDraft.DAY_MS, e.end - e.start)
    }

    @Test fun aLengthStandsInForAnEnd() {
        assertEquals(90 * EventDraft.MINUTE_MS, one("DTSTART:20261219T100000Z", "DURATION:PT1H30M").let { it.end - it.start })
    }

    @Test fun aTimeWithNoZoneIsThePhonesOwnUnlessTheFileNamesOne() {
        assertEquals(EventTimes.millis(day, 600, dhaka), one("DTSTART:20261219T100000").start)
        val named = Ics.read(file("X-WR-TIMEZONE:Europe/Berlin", *event("DTSTART:20261219T100000")), dhaka)!!.events.single()
        assertEquals(EventTimes.millis(day, 600, berlin), named.start)
    }

    @Test fun utcStaysUtcOnlyForASeries() {
        assertEquals("Asia/Dhaka", one("DTSTART:20261219T100000Z").zoneId)
        assertEquals("UTC", one("DTSTART:20261219T100000Z", "RRULE:FREQ=WEEKLY").zoneId)
    }

    @Test fun zonesUnderOtherNamesAreFound() {
        assertEquals("Europe/Berlin", one("DTSTART;TZID=/mozilla.org/20050126_1/Europe/Berlin:20261219T100000").zoneId)
        val outlook = Ics.read(file(*event("DTSTART;TZID=\"W. Europe Standard Time\":20261219T100000")), dhaka) {
            if (it == "W. Europe Standard Time") "Europe/Berlin" else null
        }
        assertEquals("Europe/Berlin", outlook!!.events.single().zoneId)
    }

    @Test fun aZoneOnlyTheFileDescribesKeepsItsOffsets() {
        val zone = arrayOf(
            "BEGIN:VTIMEZONE", "TZID:Customized Time Zone",
            "BEGIN:STANDARD", "DTSTART:16011028T030000", "TZOFFSETFROM:+0200", "TZOFFSETTO:+0100", "END:STANDARD",
            "BEGIN:DAYLIGHT", "DTSTART:16010325T020000", "TZOFFSETFROM:+0100", "TZOFFSETTO:+0200", "END:DAYLIGHT",
            "END:VTIMEZONE",
        )
        val winter = Ics.read(file(*zone, *event("DTSTART;TZID=Customized Time Zone:20261219T100000")), dhaka)!!.events.single()
        assertEquals(EventTimes.millis(day, 600, berlin), winter.start)
        val july = EventDate(2026, 7, 19)
        val summer = Ics.read(file(*zone, *event("DTSTART;TZID=Customized Time Zone:20260719T100000")), dhaka)!!.events.single()
        assertEquals(EventTimes.millis(july, 600, berlin), summer.start)
    }

    @Test fun theRuleIsKeptAndItsUntilPutInTheEventsTerms() {
        assertEquals(
            "FREQ=MONTHLY;BYDAY=2TU;WKST=MO",
            one("DTSTART;TZID=Asia/Dhaka:20261208T100000", "RRULE:FREQ=MONTHLY;BYDAY=2TU;WKST=MO").rrule,
        )
        // A date under a timed event: to the end of that day where the event is.
        assertEquals(
            "FREQ=DAILY;UNTIL=20261225T175959Z",
            one("DTSTART;TZID=Asia/Dhaka:20261219T100000", "RRULE:FREQ=DAILY;UNTIL=20261225").rrule,
        )
        assertEquals(
            "FREQ=DAILY;UNTIL=20261225",
            one("DTSTART;VALUE=DATE:20261219", "RRULE:FREQ=DAILY;UNTIL=20261225T000000Z").rrule,
        )
    }

    @Test fun leftOutDaysAreStartsTheSeriesHas() {
        val timed = one(
            "DTSTART;TZID=Asia/Dhaka:20261219T100000", "RRULE:FREQ=DAILY",
            "EXDATE;TZID=Asia/Dhaka:20261220T100000,20261221T100000", "EXDATE;VALUE=DATE:20261222",
        )
        assertEquals((1L..3L).map { EventTimes.millis(day.plusDays(it), 600, dhaka) }, timed.exdates)
        val allDay = one("DTSTART;VALUE=DATE:20261219", "RRULE:FREQ=DAILY", "EXDATE:20261220T000000Z")
        assertEquals(listOf(EventTimes.millis(day.plusDays(1), 0, EventDraft.UTC)), allDay.exdates)
    }

    @Test fun remindersAreMinutesBeforeTheStart() {
        fun alarm(trigger: String) = arrayOf("BEGIN:VALARM", "ACTION:DISPLAY", "DESCRIPTION:Not the event's", trigger, "END:VALARM")
        val e = one(
            "DTSTART:20261219T100000Z", "DTEND:20261219T110000Z",
            *alarm("TRIGGER:-PT15M"), *alarm("TRIGGER:-P1D"), *alarm("TRIGGER;RELATED=END:-PT60M"),
            *alarm("TRIGGER;VALUE=DATE-TIME:20261219T093000Z"), *alarm("TRIGGER:PT5M"), "DESCRIPTION:The event's",
        )
        assertEquals(listOf(0, 15, 30, 1440), e.reminders)
        assertEquals("The event's", e.notes)
    }

    @Test fun anEventWithNoStartIsCountedAndTasksArePassedOver() {
        val f = read(
            *event("SUMMARY:When?"), *event("DTSTART:20261219T100000Z"),
            "BEGIN:VTODO", "UID:t", "DUE:20261219T100000Z", "END:VTODO",
        )
        assertEquals(1, f.events.size)
        assertEquals(1, f.unreadable)
    }

    @Test fun theNewerOfTwoCopiesWins() {
        val f = read(*event("SEQUENCE:2", "SUMMARY:New", "DTSTART:20261219T100000Z"), *event("SEQUENCE:1", "SUMMARY:Old", "DTSTART:20261219T100000Z"))
        assertEquals("New", f.events.single().title)
    }

    @Test fun aChangedOccurrenceGoesWithItsSeries() {
        val f = read(
            *event("SUMMARY:Standup", "DTSTART:20261219T100000Z", "RRULE:FREQ=DAILY"),
            *event("SUMMARY:Late standup", "RECURRENCE-ID:20261220T100000Z", "DTSTART:20261220T120000Z"),
            "BEGIN:VEVENT", "UID:alone", "SUMMARY:One meeting", "RECURRENCE-ID:20261220T100000Z", "DTSTART:20261220T100000Z", "END:VEVENT",
        )
        val plan = Ics.plan(f, emptySet(), emptySet())
        assertEquals(listOf("Standup", "One meeting"), plan.toAdd.map { it.event.title })
        assertEquals("Late standup", plan.toAdd[0].changes.single().title)
        assertEquals(EventTimes.millis(day.plusDays(1), 600, EventDraft.UTC), plan.toAdd[0].changes.single().recurrenceId)
        assertNull(plan.toAdd[1].event.recurrenceId)
    }

    @Test fun whatTheCalendarHasIsNotAddedAgain() {
        val f = read(
            *event("SUMMARY:By its UID", "DTSTART:20261219T100000Z"),
            "BEGIN:VEVENT", "UID:2", "SUMMARY:By its title and start", "DTSTART:20261219T110000Z", "END:VEVENT",
            "BEGIN:VEVENT", "UID:3", "SUMMARY:New", "DTSTART:20261219T120000Z", "END:VEVENT",
            "BEGIN:VEVENT", "UID:4", "SUMMARY:Called off", "STATUS:CANCELLED", "DTSTART:20261219T130000Z", "END:VEVENT",
        )
        val plan = Ics.plan(f, setOf("a@b"), setOf(Ics.sameKey("By its title and start", EventTimes.millis(day, 660, EventDraft.UTC), false, null)))
        assertEquals(listOf("New"), plan.toAdd.map { it.event.title })
        assertEquals(2, plan.already)
    }

    @Test fun whatIsWrittenReadsBackTheSame() {
        val start = EventTimes.millis(day, 600, berlin)
        val events = listOf(
            IcsEvent(
                uid = "1@x", title = "Überprüfung, erste; \\ zweite 🎂 " + "lang ".repeat(30).trim(), location = "Straße 1", notes = "a\nb",
                start = start, end = start + 3_600_000, zoneId = "Europe/Berlin", rrule = "FREQ=WEEKLY;BYDAY=SA",
                exdates = listOf(start + 7 * EventDraft.DAY_MS), reminders = listOf(0, 10),
            ),
            IcsEvent(uid = "1@x", title = "Moved", start = start + 15 * EventDraft.DAY_MS, end = start + 15 * EventDraft.DAY_MS + 60_000, zoneId = "Europe/Berlin", recurrenceId = start + 14 * EventDraft.DAY_MS),
            IcsEvent(
                uid = "2@x", title = "Trip", allDay = true, zoneId = "UTC", free = true,
                start = EventTimes.millis(day, 0, EventDraft.UTC), end = EventTimes.millis(day.plusDays(3), 0, EventDraft.UTC),
            ),
        )
        val bytes = Ics.write("Home", events, start)
        assertEquals(events, Ics.read(bytes, dhaka)!!.events)
        val text = String(bytes)
        assertTrue(text.split("\r\n").all { it.toByteArray().size <= 75 })
        assertFalse(text.replace("\r\n", "").contains('\n'))
    }

    @Test fun theZoneIsWrittenWithItsRules() {
        val start = EventTimes.millis(day, 600, berlin)
        val text = String(Ics.write("", listOf(IcsEvent(uid = "1", start = start, end = start, zoneId = "Europe/Berlin")), start))
        assertTrue(text.contains("BEGIN:DAYLIGHT\r\nDTSTART:20260329T020000\r\nTZOFFSETFROM:+0100\r\nTZOFFSETTO:+0200\r\nRRULE:FREQ=YEARLY;BYMONTH=3;BYDAY=-1SU"))
        assertTrue(text.contains("BEGIN:STANDARD\r\nDTSTART:20261025T030000\r\nTZOFFSETFROM:+0200\r\nTZOFFSETTO:+0100\r\nRRULE:FREQ=YEARLY;BYMONTH=10;BYDAY=-1SU"))
    }

    @Test fun theProvidersDateListsReadBothWays() {
        val list = listOf(EventTimes.millis(day, 600, dhaka), EventTimes.millis(day.plusDays(1), 600, dhaka))
        assertEquals("20261219T040000Z,20261220T040000Z", Ics.dates(list))
        assertEquals(list, Ics.dates("20261219T040000Z,20261220T040000Z"))
        assertEquals(list, Ics.dates("Asia/Dhaka;20261219T100000,20261220T100000"))
        assertNull(Ics.dates(emptyList()))
        assertArrayEquals(longArrayOf(), Ics.dates(null as String?).toLongArray())
    }
}
