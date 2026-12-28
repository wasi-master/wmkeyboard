package com.wasimaster.wmkeyboard.core.clock

import java.util.Calendar
import java.util.TimeZone
import kotlin.random.Random
import kotlinx.serialization.Serializable

/**
 * How long a ring goes on, as [Alarm.ringLength], [RandomReminder.ringLength]
 * and [ClockConfig.ringLength] keep it (#1968). Above zero it is seconds.
 */
object RingLength {
    /** What the level above says: the tool's setting on an alarm, and on the tool the full ring. */
    const val USUAL = 0

    /** The sound plays once, however long it is. */
    const val SOUND_ONCE = -1

    /** Rings until answered, or for [ClockConfig.autoSilenceMinutes], whatever the tool's setting is. */
    const val UNTIL_ANSWERED = -2

    /** The lengths in seconds the choices offer. */
    val SECONDS = listOf(5, 10, 30, 60)

    /** [own] over the tool's [usual]: [UNTIL_ANSWERED], [SOUND_ONCE] or seconds. */
    fun resolve(own: Int, usual: Int): Int =
        own.takeIf { it != USUAL } ?: usual.takeIf { it != USUAL } ?: UNTIL_ANSWERED

    /** Whether a ring this long is a nudge that ends by itself, with nobody expected to answer. */
    fun isShort(resolved: Int): Boolean = resolved != UNTIL_ANSWERED
}

/**
 * A reminder that comes at moments nobody can foresee (#1970): [count] times
 * a day between [startMinutes] and [endMinutes], minutes after midnight, on
 * [days] (see [Weekdays]). An end at or before the start is on the next day,
 * and the day it counts for is the one it started on.
 *
 * The moments are drawn from [seed] and the day rather than kept anywhere, so
 * they come out the same after a restart, and nothing has to be planned at
 * midnight.
 */
@Serializable
data class RandomReminder(
    val id: Long,
    val startMinutes: Int = 10 * 60,
    val endMinutes: Int = 18 * 60,
    val count: Int = 3,
    val days: Int = Weekdays.ALL,
    val label: String = "",
    val enabled: Boolean = true,
    /** As [Alarm.sound]: null for the clock's alarm sound, empty for none. */
    val sound: String? = null,
    val vibrate: Boolean = true,
    val ringLength: Int = RingLength.SOUND_ONCE,
    val seed: Long = 0,
    /** The last moment that rang: none at or before it rings again. */
    val lastRang: Long = 0,
) {
    /** How many minutes the range has; a whole day when both ends are the same. */
    val spanMinutes: Int get() = Math.floorMod(endMinutes - startMinutes, DAY).let { if (it == 0) DAY else it }

    companion object {
        private const val DAY = 24 * 60

        /** The most times a day one reminder may come. */
        const val MAX_COUNT = 50
    }
}

/** When random reminders ring. Pure arithmetic, as [AlarmMath] is. */
object ReminderMath {

    /** A week and a day, as for alarms. */
    private const val SEARCH_DAYS = 8

    /** The day's moments, as minutes after the midnight that starts [epochDay], earliest first and no two alike. */
    fun minutesOn(reminder: RandomReminder, epochDay: Long): List<Int> {
        val random = Random(reminder.seed * SEED_STEP + epochDay)
        val span = reminder.spanMinutes
        val chosen = sortedSetOf<Int>()
        while (chosen.size < reminder.count.coerceIn(1, minOf(span, RandomReminder.MAX_COUNT))) {
            chosen += random.nextInt(span)
        }
        return chosen.map { reminder.startMinutes + it }
    }

    /** The next moment strictly after [now], or null when the reminder is off or has no days. */
    fun nextFire(reminder: RandomReminder, now: Long, zone: TimeZone = TimeZone.getDefault()): Long? {
        if (!reminder.enabled) return null
        // A last ring well ahead of now is from a clock that has since been set back.
        val ahead = reminder.lastRang - now > LATE_WINDOW_MS + AlarmMath.EARLY_SLACK_MS
        val floor = if (ahead) now else maxOf(now, reminder.lastRang)
        val today = LocalDay.of(floor, zone)
        // From yesterday: its range may run past midnight.
        for (offset in -1L..SEARCH_DAYS) {
            val day = today.plusDays(offset)
            if (!Weekdays.has(reminder.days, day.isoDayOfWeek)) continue
            for (minute in minutesOn(reminder, day.epochDay)) {
                val at = Calendar.getInstance(zone).apply {
                    clear()
                    // Past 24 hours it rolls into the next day by itself.
                    set(day.year, day.month - 1, day.day, minute / 60, minute % 60, 0)
                }.timeInMillis
                if (at > floor) return at
            }
        }
        return null
    }

    /**
     * The moment of [reminder] a wake-up at [at] is for, or null. Up to
     * [LATE_WINDOW_MS] late: without the exact-alarm grant Android may hold a
     * wake-up back that long, and a late reminder is better than none.
     */
    fun dueAt(reminder: RandomReminder, at: Long, zone: TimeZone = TimeZone.getDefault()): Long? =
        nextFire(reminder, at - LATE_WINDOW_MS, zone)?.takeIf { it <= at + AlarmMath.EARLY_SLACK_MS }

    private const val LATE_WINDOW_MS = 60 * 60_000L

    private const val SEED_STEP = 1_000_003L
}
