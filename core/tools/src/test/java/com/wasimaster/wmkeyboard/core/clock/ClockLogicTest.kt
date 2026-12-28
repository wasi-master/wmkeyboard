package com.wasimaster.wmkeyboard.core.clock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class ClockLogicTest {

    private val utc = TimeZone.getTimeZone("UTC")
    private val ny = TimeZone.getTimeZone("America/New_York")
    private val kolkata = TimeZone.getTimeZone("Asia/Kolkata")
    private val london = TimeZone.getTimeZone("Europe/London")

    private fun at(zone: TimeZone, y: Int, mo: Int, d: Int, h: Int, mi: Int): Long =
        Calendar.getInstance(zone).apply {
            clear()
            set(y, mo - 1, d, h, mi, 0)
        }.timeInMillis

    // ---- AlarmMath -------------------------------------------------------

    @Test
    fun oneShotRingsTodayWhenStillAhead() {
        val now = at(utc, 2026, 10, 14, 6, 0)
        val alarm = Alarm(id = 1, hour = 7, minute = 30)
        assertEquals(at(utc, 2026, 10, 14, 7, 30), AlarmMath.nextFire(alarm, now, utc))
    }

    @Test
    fun oneShotRingsTomorrowWhenPassed() {
        val now = at(utc, 2026, 10, 14, 8, 0)
        val alarm = Alarm(id = 1, hour = 7, minute = 30)
        assertEquals(at(utc, 2026, 10, 15, 7, 30), AlarmMath.nextFire(alarm, now, utc))
    }

    @Test
    fun repeatingSkipsDaysNotInTheSet() {
        // 2026-10-16 is a Friday; weekdays-only must jump to Monday the 19th.
        val now = at(utc, 2026, 10, 16, 9, 0)
        val alarm = Alarm(id = 1, hour = 7, minute = 0, days = Weekdays.WORKDAYS)
        assertEquals(at(utc, 2026, 10, 19, 7, 0), AlarmMath.nextFire(alarm, now, utc))
    }

    @Test
    fun datedAlarmRingsOnItsDayOnly() {
        // #1733: the 23rd at 5:00, set on the 5th, rings on the 23rd and nowhere before.
        val now = at(utc, 2026, 12, 5, 9, 0)
        val alarm = Alarm(id = 1, hour = 5, minute = 0, date = LocalDay(2026, 12, 23).epochDay)
        assertEquals(at(utc, 2026, 12, 23, 5, 0), AlarmMath.nextFire(alarm, now, utc))
        assertFalse(alarm.repeats)
        assertTrue(AlarmMath.dueAt(listOf(alarm), at(utc, 2026, 12, 6, 5, 0), utc).isEmpty())
        assertEquals(listOf(alarm), AlarmMath.dueAt(listOf(alarm), at(utc, 2026, 12, 23, 5, 0), utc))
    }

    @Test
    fun datedAlarmPastItsDayNeverRings() {
        val alarm = Alarm(id = 1, hour = 5, minute = 0, date = LocalDay(2026, 12, 23).epochDay)
        assertNull(AlarmMath.nextFire(alarm, at(utc, 2026, 12, 23, 5, 1), utc))
        assertTrue(AlarmMath.datePassed(alarm, at(utc, 2026, 12, 23, 5, 1), utc))
    }

    @Test
    fun turningOnAPassedDatedAlarmDropsTheDate() {
        val now = at(utc, 2026, 12, 24, 9, 0)
        val alarm = Alarm(id = 1, hour = 5, minute = 0, enabled = false, date = LocalDay(2026, 12, 23).epochDay)
        val data = ClockActions.setAlarmEnabled(ClockData(alarms = listOf(alarm)), 1, on = true, now = now, zone = utc)
        assertNull(data.alarm(1)?.date)
        assertEquals(at(utc, 2026, 12, 25, 5, 0), AlarmMath.nextFire(data.alarm(1)!!, now, utc))
    }

    @Test
    fun alarmsSharingALabelSwitchTogether() {
        // #1732: an hourly reminder made of several alarms, on and off as one.
        val alarms = listOf(
            Alarm(id = 1, hour = 9, minute = 0, label = "Water"),
            Alarm(id = 2, hour = 10, minute = 0, label = "water ", enabled = false),
            Alarm(id = 3, hour = 11, minute = 0, label = "Walk"),
            Alarm(id = 4, hour = 12, minute = 0),
        )
        val groups = ClockActions.labelGroups(alarms)
        assertEquals(listOf("Water"), groups.map { it.first })
        assertEquals(listOf(1L, 2L), groups.single().second.map { it.id })
        val off = ClockActions.setLabelEnabled(ClockData(alarms = alarms), "Water", on = false)
        assertEquals(listOf(false, false, true, true), off.alarms.sortedBy { it.id }.map { it.enabled })
        val on = ClockActions.setLabelEnabled(off, "WATER", on = true)
        assertEquals(listOf(true, true, true, true), on.alarms.sortedBy { it.id }.map { it.enabled })
    }

    @Test
    fun disabledAlarmNeverRings() {
        assertNull(AlarmMath.nextFire(Alarm(id = 1, hour = 7, minute = 0, enabled = false), 0, utc))
    }

    @Test
    fun snoozeWinsOverSchedule() {
        val now = at(utc, 2026, 10, 14, 7, 1)
        val alarm = Alarm(id = 1, hour = 7, minute = 0, days = Weekdays.ALL, snoozedUntil = now + 9 * 60_000)
        assertEquals(now + 9 * 60_000, AlarmMath.nextFire(alarm, now, utc))
    }

    @Test
    fun skipNextJumpsOneOccurrence() {
        val now = at(utc, 2026, 10, 14, 6, 0)
        val alarm = Alarm(id = 1, hour = 7, minute = 0, days = Weekdays.ALL)
        val skipped = AlarmMath.skipNext(alarm, now, utc)
        assertTrue(AlarmMath.isSkipping(skipped, now))
        assertEquals(at(utc, 2026, 10, 15, 7, 0), AlarmMath.nextFire(skipped, now, utc))
    }

    @Test
    fun springForwardGapRingsAfterTheJump() {
        // 2026-03-08 02:30 does not exist in New York.
        val now = at(ny, 2026, 3, 8, 0, 0)
        val alarm = Alarm(id = 1, hour = 2, minute = 30)
        val fire = AlarmMath.nextFire(alarm, now, ny)
        assertNotNull(fire)
        val cal = Calendar.getInstance(ny).apply { timeInMillis = fire!! }
        assertEquals(8, cal.get(Calendar.DAY_OF_MONTH))
        assertEquals(3, cal.get(Calendar.HOUR_OF_DAY))
    }

    @Test
    fun dueAtCatchesALateWakeUp() {
        val fire = at(utc, 2026, 10, 14, 7, 0)
        val alarms = listOf(Alarm(id = 1, hour = 7, minute = 0), Alarm(id = 2, hour = 7, minute = 5))
        val due = AlarmMath.dueAt(alarms, fire + 40_000, utc)
        assertEquals(listOf(1L), due.map { it.id })
    }

    @Test
    fun nextOfAllPicksTheEarliest() {
        val now = at(utc, 2026, 10, 14, 6, 0)
        val alarms = listOf(Alarm(id = 1, hour = 9, minute = 0), Alarm(id = 2, hour = 6, minute = 30))
        assertEquals(2L, AlarmMath.nextOfAll(alarms, now, utc)?.first?.id)
    }

    // ---- ClockActions ----------------------------------------------------

    @Test
    fun firedOneShotTurnsOffAndDismissLogs() {
        val fire = at(utc, 2026, 10, 14, 7, 0)
        val (alarm, d0) = ClockActions.addAlarm(ClockData(), Alarm(id = 0, hour = 7, minute = 0, label = "Gym"))
        val (d1, started) = ClockActions.fireAlarms(d0, fire, utc)
        assertEquals(1, started.size)
        assertFalse(d1.alarm(alarm.id)!!.enabled)
        val d2 = ClockActions.dismiss(d1, started.single(), fire + 30_000)
        assertTrue(d2.ringing.isEmpty())
        assertEquals(HistoryKind.ALARM, d2.history.first().kind)
        assertEquals("Gym", d2.history.first().label)
    }

    @Test
    fun aRepeatingAlarmDismissedAtOnceDoesNotRingWithTheNextMinutes() {
        // 7:00 dismissed after five seconds; 7:01's wake-up still looks back past 7:00.
        val fire = at(utc, 2026, 10, 14, 7, 0)
        val alarms = listOf(
            Alarm(id = 1, hour = 7, minute = 0, days = Weekdays.ALL),
            Alarm(id = 2, hour = 7, minute = 1, days = Weekdays.ALL),
        )
        val (d1, first) = ClockActions.fireAlarms(ClockData(alarms = alarms), fire, utc)
        assertEquals(listOf(1L), first.map { it.ref })
        val d2 = ClockActions.dismiss(d1, first.single(), fire + 5_000)
        val (d3, second) = ClockActions.fireAlarms(d2, fire + 60_000, utc)
        assertEquals(listOf(2L), second.map { it.ref })
        assertEquals(fire + 86_400_000L, AlarmMath.nextFire(d3.alarm(1)!!, fire + 60_000, utc))
    }

    @Test
    fun aRepeatingAlarmThatRangOnAWrongClockStillRingsOnceItIsSetRight() {
        // Rang while the phone thought it was a week later, then the date was put right.
        val alarm = Alarm(id = 1, hour = 7, minute = 0, days = Weekdays.ALL)
        val (d, _) = ClockActions.fireAlarms(ClockData(alarms = listOf(alarm)), at(utc, 2026, 10, 21, 7, 0), utc)
        val fire = at(utc, 2026, 10, 15, 7, 0)
        assertEquals(fire, AlarmMath.nextFire(d.alarm(1)!!, at(utc, 2026, 10, 14, 12, 0), utc))
        assertEquals(listOf(1L), ClockActions.fireAlarms(d.copy(ringing = emptyList()), fire, utc).second.map { it.ref })
    }

    @Test
    fun aRingLengthOfItsOwnGoesOverTheTools() {
        assertEquals(RingLength.UNTIL_ANSWERED, RingLength.resolve(RingLength.USUAL, RingLength.USUAL))
        assertEquals(10, RingLength.resolve(RingLength.USUAL, 10))
        assertEquals(RingLength.SOUND_ONCE, RingLength.resolve(RingLength.SOUND_ONCE, 10))
        assertEquals(RingLength.UNTIL_ANSWERED, RingLength.resolve(RingLength.UNTIL_ANSWERED, 10))
        assertFalse(RingLength.isShort(RingLength.UNTIL_ANSWERED))
    }

    // ---- Random reminders (#1970) ------------------------------------------

    @Test
    fun aRandomReminderComesAsOftenAsAskedInsideItsRange() {
        val reminder = RandomReminder(id = 1, startMinutes = 11 * 60, endMinutes = 14 * 60, count = 5, seed = 42)
        val day = LocalDay(2026, 10, 14).epochDay
        val minutes = ReminderMath.minutesOn(reminder, day)
        assertEquals(5, minutes.distinct().size)
        assertTrue(minutes.all { it in 11 * 60 until 14 * 60 })
        // The same after a restart, and another set on another day.
        assertEquals(minutes, ReminderMath.minutesOn(reminder, day))
        assertFalse(minutes == ReminderMath.minutesOn(reminder, day + 1))
    }

    @Test
    fun everyMomentOfARandomReminderRingsOnce() {
        var d = ClockActions.putReminder(ClockData(), RandomReminder(id = 0, startMinutes = 11 * 60, endMinutes = 14 * 60, count = 5, seed = 7))
        var now = at(utc, 2026, 10, 14, 0, 0)
        val end = at(utc, 2026, 10, 15, 0, 0)
        var rang = 0
        while (true) {
            now = ReminderMath.nextFire(d.reminders.single(), now, utc)!!
            if (now >= end) break
            val (next, started) = ClockActions.fireReminders(d, now, utc)
            rang += started.size
            d = ClockActions.dismiss(next, started.single(), now + 3_000)
        }
        assertEquals(5, rang)
        assertTrue(d.history.isEmpty())
    }

    @Test
    fun aRandomReminderHeldBackByAndroidStillRings() {
        val reminder = RandomReminder(id = 1, startMinutes = 11 * 60, endMinutes = 14 * 60, count = 1, seed = 7)
        val moment = ReminderMath.nextFire(reminder, at(utc, 2026, 10, 14, 0, 0), utc)!!
        val late = moment + 20 * 60_000
        val (d, started) = ClockActions.fireReminders(ClockData(reminders = listOf(reminder)), late, utc)
        assertEquals(1, started.size)
        // Once: neither the next wake-up nor turning it off and on again brings the same moment back.
        assertTrue(ClockActions.fireReminders(d.copy(ringing = emptyList()), late + 60_000, utc).second.isEmpty())
        val offAndOn = ClockActions.setReminderEnabled(ClockData(reminders = listOf(reminder)), 1, on = true, now = late)
        assertTrue(ClockActions.fireReminders(offAndOn, late, utc).second.isEmpty())
    }

    @Test
    fun aRandomReminderPastMidnightBelongsToTheDayItStarted() {
        // 22:00 to 02:00 on Wednesdays only: the last hours are Thursday's.
        val wednesday = LocalDay(2026, 10, 14)
        val reminder = RandomReminder(
            id = 1, startMinutes = 22 * 60, endMinutes = 2 * 60, count = 50, seed = 3,
            days = 1 shl wednesday.isoDayOfWeek,
        )
        val next = ReminderMath.nextFire(reminder, at(utc, 2026, 10, 15, 0, 0), utc)!!
        assertTrue(next < at(utc, 2026, 10, 15, 2, 0))
        assertTrue(ReminderMath.nextFire(reminder, at(utc, 2026, 10, 15, 2, 0), utc)!! >= at(utc, 2026, 10, 21, 22, 0))
    }

    @Test
    fun snoozeReArmsTheAlarm() {
        val fire = at(utc, 2026, 10, 14, 7, 0)
        val (alarm, d0) = ClockActions.addAlarm(ClockData(), Alarm(id = 0, hour = 7, minute = 0))
        val (d1, started) = ClockActions.fireAlarms(d0, fire, utc)
        val d2 = ClockActions.snooze(d1, started.single(), fire, 10)
        val a = d2.alarm(alarm.id)!!
        assertTrue(a.enabled)
        assertEquals(fire + 10 * 60_000, AlarmMath.nextFire(a, fire, utc))
        assertEquals(HistoryOutcome.SNOOZED, d2.history.first().outcome)
    }

    @Test
    fun anUnansweredAlarmSnoozesItselfUntilItsSnoozesRunOut() {
        val fire = at(utc, 2026, 10, 14, 7, 0)
        val (alarm, d0) = ClockActions.addAlarm(ClockData(), Alarm(id = 0, hour = 7, minute = 0))
        val (d1, rang) = ClockActions.fireAlarms(d0, fire, utc)
        val d2 = ClockActions.unanswered(d1, rang.single(), fire + 600_000, autoSnoozes = 1, snoozeMinutes = 10)
        assertEquals(HistoryOutcome.SNOOZED, d2.history.first().outcome)
        assertEquals(1, d2.alarm(alarm.id)!!.snoozeCount)
        // The snooze has been spent: the next one nobody answers is missed.
        val again = Ringing(RingKind.ALARM, alarm.id, fire + 1_200_000, "")
        val d3 = ClockActions.unanswered(d2.copy(ringing = listOf(again)), again, fire + 1_800_000, autoSnoozes = 1, snoozeMinutes = 10)
        assertEquals(HistoryOutcome.MISSED, d3.history.first().outcome)
        assertFalse(d3.alarm(alarm.id)!!.enabled)
    }

    @Test
    fun anAlarmSetToSnoozeUntilAnsweredIsNeverMissed() {
        val fire = at(utc, 2026, 10, 14, 7, 0)
        val (alarm, d0) = ClockActions.addAlarm(ClockData(), Alarm(id = 0, hour = 7, minute = 0))
        var (d, rang) = ClockActions.fireAlarms(d0, fire, utc)
        var ring = rang.single()
        repeat(20) { i ->
            val now = fire + (i + 1) * 1_200_000L
            d = ClockActions.unanswered(d, ring, now, ClockConfig.SNOOZE_UNTIL_ANSWERED, snoozeMinutes = 10)
            assertEquals(HistoryOutcome.SNOOZED, d.history.first().outcome)
            ring = Ringing(RingKind.ALARM, alarm.id, now + 600_000, "")
            d = d.copy(ringing = listOf(ring))
        }
        assertTrue(d.alarm(alarm.id)!!.enabled)
    }

    @Test
    fun endingASnoozeSettlesTheAlarmAndSkippingTheComingRingKeepsTheRest() {
        val fire = at(utc, 2026, 10, 14, 7, 0)
        val (alarm, d0) = ClockActions.addAlarm(ClockData(), Alarm(id = 0, hour = 7, minute = 0, days = Weekdays.ALL))
        val (d1, rang) = ClockActions.fireAlarms(d0, fire, utc)
        val snoozed = ClockActions.snooze(d1, rang.single(), fire, 10)
        val ended = ClockActions.endSnooze(snoozed, alarm.id).alarm(alarm.id)!!
        assertEquals(0L, ended.snoozedUntil)
        assertTrue(ended.enabled)
        // Skipped, tomorrow's 7:00 is passed over for the day after.
        val skipped = ClockActions.skipComing(ClockActions.endSnooze(snoozed, alarm.id), alarm.id, fire + 3_600_000, utc)
        assertEquals(fire + 2 * 86_400_000L, AlarmMath.nextFire(skipped.alarm(alarm.id)!!, fire + 3_600_000, utc))
        // A one-shot is turned off instead.
        val (once, o0) = ClockActions.addAlarm(ClockData(), Alarm(id = 0, hour = 9, minute = 0))
        assertFalse(ClockActions.skipComing(o0, once.id, fire, utc).alarm(once.id)!!.enabled)
    }

    @Test
    fun timerPauseResumeKeepsTheRemainder() {
        val (t, d0) = ClockActions.startTimer(ClockData(), "", 60_000, now = 1_000)
        val d1 = ClockActions.pauseTimer(d0, t.id, now = 21_000)
        assertEquals(40_000, d1.timer(t.id)!!.remainingAt(99_999))
        val d2 = ClockActions.resumeTimer(d1, t.id, now = 100_000)
        assertEquals(140_000, d2.timer(t.id)!!.endsAt)
    }

    @Test
    fun pomodoroFocusHandsOverToABreak() {
        val plan = PomodoroPlan(focusMinutes = 25, shortBreakMinutes = 5, longBreakMinutes = 15, longEvery = 4)
        val d0 = ClockActions.startPomodoro(ClockData(), plan, "", now = 0)
        val end = d0.timers.single().endsAt
        val (d1, rang) = ClockActions.fireTimers(d0, end, plan)
        assertEquals(1, rang.size)
        val next = d1.timers.single()
        assertEquals(PomodoroPhase.SHORT_BREAK, next.pomodoro?.phase)
        assertEquals(5 * 60_000L, next.totalMs)
        assertEquals(HistoryKind.POMODORO, d1.history.first().kind)
    }

    @Test
    fun everyFourthFocusEarnsALongBreak() {
        val plan = PomodoroPlan(longEvery = 4)
        val run = plan.next(PomodoroRun(PomodoroPhase.FOCUS, 3))
        assertEquals(PomodoroPhase.LONG_BREAK, run.phase)
        assertEquals(4, run.completed)
        assertEquals(PomodoroPhase.FOCUS, plan.next(run).phase)
    }

    @Test
    fun stopwatchLapsAndResetLogsTheRun() {
        var d = ClockActions.stopwatchStart(ClockData(), now = 0)
        d = ClockActions.stopwatchLap(d, now = 10_000)
        d = ClockActions.stopwatchLap(d, now = 25_000)
        assertEquals(listOf(10_000L, 15_000L), d.stopwatch.lapLengths)
        d = ClockActions.stopwatchPause(d, now = 30_000)
        assertEquals(30_000, d.stopwatch.elapsedAt(999_999))
        d = ClockActions.stopwatchReset(d, now = 40_000)
        assertTrue(d.stopwatch.isReset)
        assertEquals(HistoryKind.STOPWATCH, d.history.first().kind)
        assertEquals(30_000, d.history.first().durationMs)
    }

    @Test
    fun historyIsCapped() {
        var d = ClockData()
        repeat(ClockActions.HISTORY_CAP + 20) {
            d = ClockActions.log(d, HistoryKind.TIMER, it.toLong(), "", 1, HistoryOutcome.DONE)
        }
        assertEquals(ClockActions.HISTORY_CAP, d.history.size)
        assertEquals((ClockActions.HISTORY_CAP + 19).toLong(), d.history.first().at)
    }

    // ---- Formats ---------------------------------------------------------

    @Test
    fun isoCarriesTheOffset() {
        val t = at(kolkata, 2026, 10, 14, 14, 5)
        assertEquals("2026-10-14T14:05:00+05:30", ClockFormats.iso(t, kolkata))
        assertEquals("2026-10-14T08:35:00Z", ClockFormats.iso(t, utc))
    }

    @Test
    fun discordStylesAndPickedMoments() {
        val now = at(london, 2026, 10, 14, 22, 0)
        // 22:00 in London is already the 15th in Kolkata, so tomorrow there
        // is the 16th, and 12:00 then is 06:30 UTC.
        val noon = ClockFormats.atLocal(now, kolkata, 1, 12, 0)
        assertEquals(at(utc, 2026, 10, 16, 6, 30), noon)
        assertEquals("<t:${noon / 1000}:R>", ClockFormats.discord(noon, DiscordStyle.RELATIVE))
        assertEquals(listOf('t', 'T', 'd', 'D', 'f', 'F', 'R', 's', 'S'), DiscordStyle.entries.map { it.code })
        assertEquals(DiscordStyle.NUMERIC_SECONDS, DiscordStyle.of("S"))
        assertEquals(
            "<t:${noon / 1000}:d>",
            ClockFormats.format(InsertFormat.DISCORD, noon, kolkata, true, "", { "" }, discordStyle = DiscordStyle.SHORT_DATE),
        )
    }

    @Test
    fun ownFormatsFillTheirTokens() {
        val t = at(kolkata, 2026, 12, 14, 13, 51)
        fun say(template: String, locale: java.util.Locale = java.util.Locale.US) =
            ClockFormats.typed(template, t, kolkata, true, "Kolkata", { "in 3 hours" }, locale)
        assertEquals("Monday, December 14, 2026", say("{date}"))
        assertEquals("13:51 in Kolkata. ", say("{time} in {city}. "))
        assertEquals("Kolkata: 1:51 PM\n", say("{city}: {time12}\\n"))
        assertEquals("14/12/26 in 3 hours", say("{date:dd/MM/yy} {relative}"))
        assertEquals("UTC+5:30 {nope}", say("{offset} {nope}"))
        // An id is not a template, and one nobody knows still types a time.
        assertFalse(ClockTemplate.isTemplate(InsertFormat.DATE_LONG.id))
        assertFalse(ClockTemplate.isTemplate("{nope}"))
        assertEquals(say(InsertFormat.DATE_TIME.id), say("from_a_newer_build"))
        // The short date with its year (#1852), on the pattern used off the device.
        assertEquals("Mon, Dec 14, 2026", say(InsertFormat.DATE_SHORT.id))
    }

    @Test
    fun westernDigitsRewriteEveryScriptsDigits() {
        assertEquals("15 ديسمبر 2026", ClockFormats.asciiDigits("١٥ ديسمبر ٢٠٢٦"))
        assertEquals("1405", ClockFormats.asciiDigits("۱۴۰۵"))
        assertEquals("15 ডিসেম্বর", ClockFormats.asciiDigits("১৫ ডিসেম্বর"))
        assertEquals("2:05 PM", ClockFormats.asciiDigits("2:05 PM"))
    }

    @Test
    fun everyClockInAFormatOfItsOwn() {
        val t = at(london, 2026, 10, 14, 15, 0)
        val places = listOf("London" to london, "Kolkata" to kolkata)
        fun say(template: String, relative: Boolean, now: Long) =
            ClockFormats.everyClock(template, relative, t, places, true, { "in 3 hours" }, java.util.Locale.US, now)
        assertEquals("London: 15:00\nKolkata: 19:30", say("{city}: {time}\\n", false, t))
        assertEquals("15:00 in London. 19:30 in Kolkata.", say("{time} in {city}. ", false, t))
        assertEquals("15:00 London = 19:30 Kolkata (in 3 hours)", say("", true, t - 3 * 3_600_000L))
        // The time now is not off at all.
        assertEquals("15:00 London = 19:30 Kolkata", say("", true, t))
    }

    @Test
    fun anOwnFormatTakesItsUsesAlong() {
        val config = ClockConfig().withCustomFormat(null, "{time}").copy(insertFormat = "{time}", allClocksFormat = "{time}")
        val changed = config.withCustomFormat("{time}", "{time12}")
        assertEquals(listOf("{time12}"), changed.customFormats)
        assertEquals("{time12}", changed.insertFormat)
        assertEquals("{time12}", changed.allClocksFormat)
        val gone = changed.withCustomFormat("{time12}", null)
        assertEquals(emptyList<String>(), gone.customFormats)
        assertEquals(InsertFormat.TIME_PLACE.id, gone.insertFormat)
        assertEquals("", gone.allClocksFormat)
    }

    @Test
    fun dayShiftAndDelta() {
        val t = at(london, 2026, 10, 14, 22, 0)
        assertEquals(1, ClockFormats.dayShift(t, kolkata, london))
        assertEquals(270, ClockFormats.offsetDelta(t, kolkata, london))
        assertEquals("+4:30", ClockFormats.deltaLabel(270))
        assertEquals("−5", ClockFormats.deltaLabel(-300))
    }

    @Test
    fun stopwatchAndCountdownReadouts() {
        assertEquals("01:02.34", ClockFormats.stopwatch(62_345))
        assertEquals("1:00:00.00", ClockFormats.stopwatch(3_600_000))
        assertEquals("0:01", ClockFormats.countdown(1))
        assertEquals("1:00:00", ClockFormats.countdown(3_600_000))
    }

    @Test
    fun offsetParsing() {
        assertEquals(330, ZoneCatalog.parseOffset("+5:30"))
        assertEquals(-180, ZoneCatalog.parseOffset("utc-3"))
        assertEquals(480, ZoneCatalog.parseOffset("GMT +08:00"))
        assertNull(ZoneCatalog.parseOffset("dhaka"))
        assertEquals("UTC+5:30", utcOffsetLabel(330))
    }

    @Test
    fun zoneSearchMatchesWordStartsAndAccents() {
        val catalog = ZoneCatalog(object : ZoneNames {
            override fun city(id: String): String? = if (id == "America/Sao_Paulo") "São Paulo" else null
            override fun region(id: String): String? = null
        })
        assertEquals("America/New_York", catalog.search("new yo").first().id)
        assertEquals("America/Sao_Paulo", catalog.search("sao pa").first().id)
        assertTrue(catalog.search("ork").none { it.id == "America/New_York" })
        assertTrue(catalog.search("+5:30").any { it.id == "Asia/Kolkata" })
        assertFalse(ZoneCatalog.isPlace("Etc/GMT+6"))
        assertFalse(ZoneCatalog.isPlace("US/Pacific"))
    }

    @Test
    fun citiesWithoutAZoneOfTheirOwnAreFoundByName() {
        val catalog = ZoneCatalog(object : ZoneNames {
            override fun city(id: String): String? = null
            override fun region(id: String): String? = null
        })
        val beijing = catalog.search("beijing").first()
        assertEquals("Asia/Shanghai", beijing.id)
        assertEquals("Beijing", beijing.toWorldZone().label)
        assertEquals("Bengaluru", catalog.search("bangalore").first().city)
        // The zone's own city still leads its own name, and keeps no label.
        val shanghai = catalog.search("shanghai").first()
        assertEquals("Shanghai", shanghai.city)
        assertEquals("", shanghai.toWorldZone().label)
        assertTrue(catalog.search("shanghai").none { it.extra })
        assertEquals(catalog.entries.size, catalog.entries.map { it.key }.toSet().size)
    }

    @Test
    fun jerusalemFollowsThePhonesRegion() {
        assertEquals("PS", ContestedRegions.regionCode("Asia/Jerusalem", "IL", "BD"))
        assertEquals("PS", ContestedRegions.regionCode("Asia/Jerusalem", "IL", "ie"))
        assertEquals("IL", ContestedRegions.regionCode("Asia/Jerusalem", "IL", "IL"))
        assertEquals("IL", ContestedRegions.regionCode("Asia/Jerusalem", "IL", null))
        assertEquals("IN", ContestedRegions.regionCode("Asia/Kolkata", "IN", "BD"))
        // Tel Aviv shares the zone but keeps Israel's name.
        val catalog = ZoneCatalog(object : ZoneNames {
            override fun city(id: String): String? = null
            override fun region(id: String): String? = if (id == "Asia/Jerusalem") "Palestine" else null
            override fun country(code: String): String? = if (code == "IL") "Israel" else null

            // As Android's ICU does: the JVM lists this old alias as a place of its own.
            override fun canonical(id: String): String = if (id == "Asia/Tel_Aviv") "Asia/Jerusalem" else id
        })
        assertEquals("Israel", catalog.search("tel aviv").first().region)
        assertEquals("Palestine", catalog.search("jerusalem").first().region)
    }

    // ---- Planner and dates ----------------------------------------------

    @Test
    fun plannerFindsTheLondonNewYorkOverlap() {
        val day = at(london, 2026, 10, 14, 12, 0)
        val plan = MeetingPlanner.plan(day, london, listOf(london, ny), workStart = 9 * 60, workEnd = 17 * 60)
        // London 14:00-17:00 is New York 09:00-12:00.
        val firstOverlap = plan.overlap.first()
        assertEquals(14 * 60, MeetingPlanner.minuteOfDay(plan.slots[firstOverlap], london))
        assertEquals(6, plan.overlap.size)
        assertEquals(firstOverlap, plan.best)
    }

    @Test
    fun nightShiftWindowsWrap() {
        assertTrue(MeetingPlanner.within(23 * 60, 22 * 60, 6 * 60))
        assertTrue(MeetingPlanner.within(60, 22 * 60, 6 * 60))
        assertFalse(MeetingPlanner.within(12 * 60, 22 * 60, 6 * 60))
    }

    @Test
    fun epochDaysRoundTrip() {
        val d = LocalDay(2024, 2, 29)
        assertEquals(d, LocalDay.ofEpochDay(d.epochDay))
        assertEquals(0L, LocalDay(1970, 1, 1).epochDay)
        assertEquals(3, LocalDay(1970, 1, 1).isoDayOfWeek)
    }

    @Test
    fun monthsClampToTheMonthLength() {
        assertEquals(LocalDay(2026, 2, 28), LocalDay(2026, 1, 31).plusMonths(1))
        assertEquals(LocalDay(2024, 2, 29), LocalDay(2024, 1, 31).plusMonths(1))
    }

    @Test
    fun distanceBetweenDates() {
        val d = DateMath.between(LocalDay(2026, 1, 15), LocalDay(2027, 3, 10))
        assertEquals(1, d.years)
        assertEquals(1, d.months)
        assertEquals(23, d.restDays)
        assertEquals(419L, d.days)
        assertEquals(-419L, DateMath.between(LocalDay(2027, 3, 10), LocalDay(2026, 1, 15)).days)
    }

    @Test
    fun distanceFromTheEndOfALongMonthKeepsItsDays() {
        // 31 January plus one month is 28 February, so 1 March is a month and a day on.
        val d = DateMath.between(LocalDay(2026, 1, 31), LocalDay(2026, 3, 1))
        assertEquals(0, d.years)
        assertEquals(1, d.months)
        assertEquals(1, d.restDays)
        // 31 March plus one month is 30 April.
        val e = DateMath.between(LocalDay(2026, 3, 31), LocalDay(2026, 5, 1))
        assertEquals(1, e.months)
        assertEquals(1, e.restDays)
        // The same distance read backwards.
        val back = DateMath.between(LocalDay(2026, 3, 1), LocalDay(2026, 1, 31))
        assertEquals(-29L, back.days)
        assertEquals(1, back.months)
        assertEquals(1, back.restDays)
    }

    @Test
    fun workdaysSkipWeekends() {
        // Mon 2026-10-12 to Mon 2026-10-19: five workdays.
        assertEquals(5L, DateMath.workdays(LocalDay(2026, 10, 12), LocalDay(2026, 10, 19)))
        assertEquals(LocalDay(2026, 10, 19), DateMath.addWorkdays(LocalDay(2026, 10, 16), 1))
    }

    @Test
    fun isoWeekNumbers() {
        assertEquals(53, LocalDay(2026, 12, 31).isoWeek)
        assertEquals(1, LocalDay(2024, 12, 30).isoWeek)
        assertEquals(42, LocalDay(2026, 10, 14).isoWeek)
    }

    @Test
    fun alarmDaysFollowTheWeeksFirstDay() {
        // #1717: 0 = Sunday, as the calendar's setting counts; the indices are ISO, Monday = 0.
        assertEquals(listOf(6, 0, 1, 2, 3, 4, 5), Weekdays.order(0))
        assertEquals(listOf(0, 1, 2, 3, 4, 5, 6), Weekdays.order(1))
        assertEquals(listOf(5, 6, 0, 1, 2, 3, 4), Weekdays.order(6))
    }
}
