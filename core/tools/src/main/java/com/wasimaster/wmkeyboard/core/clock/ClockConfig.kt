package com.wasimaster.wmkeyboard.core.clock

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.TimeZone
import kotlinx.serialization.Serializable

/**
 * The clock tool's settings.
 *
 * Not in `KeyboardSettings`, on purpose. The receiver an alarm wakes and the
 * service that rings both need the snooze length, the fade-in and the sound,
 * and both run below `:core:settings`, before the first unlock, where the
 * settings DataStore cannot be read. So the settings live here, in
 * device-protected preferences, read the same way by the keyboard, the
 * settings app and the ringer; the clock's backup section carries them.
 */
@Serializable
data class ClockConfig(
    /** Null follows the phone's 12/24-hour setting. */
    val hour24: Boolean? = null,
    val showSeconds: Boolean = true,
    val zones: List<WorldZone> = emptyList(),
    /** The world clocks list earliest time first rather than in the order they were put in (#970). */
    val sortZonesByTime: Boolean = false,
    /** The world clocks two to a row, smaller, rather than one card each (#970). */
    val zonesGrid: Boolean = false,
    /** An [InsertFormat] by its id, or one of [customFormats] as it is written. */
    val insertFormat: String = InsertFormat.TIME_PLACE.id,
    /** The user's own formats, as [ClockTemplate] reads them. */
    val customFormats: List<String> = emptyList(),
    /** What Insert all clocks and the planner write for each place; empty writes the one line. */
    val allClocksFormat: String = "",
    /** Those two end with how far off the moment is. */
    val allClocksRelative: Boolean = false,
    /** The [DiscordStyle.code] the Discord format types. */
    val discordStyle: String = "F",
    /**
     * Dates and times the clock types write their digits 0-9 whatever the
     * language (#1852): an Arabic date with 15, not ١٥.
     */
    val westernDigits: Boolean = false,
    val workStartMinutes: Int = 9 * 60,
    val workEndMinutes: Int = 17 * 60,
    val snoozeMinutes: Int = 10,
    /**
     * Minutes the ring screen last snoozed an alarm for, where its stepper
     * starts the next time (#1703). 0 starts it at [snoozeMinutes]; changing
     * that setting clears this, so the setting is what the next ring offers.
     */
    val lastRingSnoozeMinutes: Int = 0,
    val fadeInSeconds: Int = 20,
    val autoSilenceMinutes: Int = 10,
    /**
     * How long an alarm rings (#1968), as [RingLength] says. 0, the default,
     * rings until it is answered or [autoSilenceMinutes] are up. A shorter one
     * is a nudge: it ends by itself, and counts as done rather than missed.
     */
    val ringLength: Int = RingLength.USUAL,
    /**
     * How many times an alarm nobody answers snoozes itself, at the end of
     * [autoSilenceMinutes], before it counts as missed (#970). 0, the default,
     * stops it the first time; [SNOOZE_UNTIL_ANSWERED] never counts it missed,
     * so an important alarm is still ringing when someone comes back to it.
     */
    val autoSnoozes: Int = 0,
    /**
     * Minutes before an alarm a notice says it is coming, with a button that
     * skips it (#970). 0, the default, posts none; [UPCOMING_ALWAYS] keeps the
     * next alarm in the shade from the moment it is set, as alarm apps do.
     */
    val upcomingNoticeMinutes: Int = 0,
    /** A notice in the shade while an alarm is snoozed, with a button that ends the snooze (#970). */
    val snoozedNotice: Boolean = true,
    /** A notice in the shade for an alarm that rang with nobody there (#970). */
    val missedNotice: Boolean = true,
    val vibrate: Boolean = true,
    /** Null rings the system's default alarm sound; empty rings nothing. */
    val alarmSound: String? = null,
    val timerSound: String? = null,
    val focusMinutes: Int = 25,
    val shortBreakMinutes: Int = 5,
    val longBreakMinutes: Int = 15,
    val longBreakEvery: Int = 4,
    /** Days of history to keep; 0 keeps it until the cap. */
    val historyDays: Int = 90,
    /** Volume keys snooze a ringing alarm (otherwise they dismiss nothing and only silence). */
    val volumeKeysSnooze: Boolean = true,
    /** The phone's own zone and UTC, held ahead of the cities (#970). */
    val pinLocalZone: Boolean = false,
    val pinUtc: Boolean = false,
    /** The panel sets a timer on drums, as it does an alarm, rather than on number keys (#1571). */
    val timerWheel: Boolean = false,
    /** The panel tab last open, by [ClockTab.id]. */
    val lastTab: String = "clocks",
) {
    companion object {
        /** [autoSnoozes] for an alarm that snoozes itself until someone answers it (#970). */
        const val SNOOZE_UNTIL_ANSWERED = Int.MAX_VALUE

        /**
         * [upcomingNoticeMinutes] for a notice that is always there (#970): the
         * alarm that rings next, however far off, so a set alarm is never a
         * surprise. Negative so no reading of it as minutes can mean anything.
         */
        const val UPCOMING_ALWAYS = -1

        /** The most formats of their own a person keeps. */
        const val MAX_CUSTOM_FORMATS = 20
    }

    /**
     * [old] among [customFormats] rewritten as [new], or dropped when that is
     * null, and whatever was using it with it. A null [old] adds [new].
     */
    fun withCustomFormat(old: String?, new: String?): ClockConfig {
        val list = customFormats.toMutableList()
        val index = if (old == null) -1 else list.indexOf(old)
        when {
            index >= 0 && new != null -> list[index] = new
            index >= 0 -> list.removeAt(index)
            new != null && list.size < MAX_CUSTOM_FORMATS -> list.add(new)
        }
        return copy(
            customFormats = list.distinct(),
            insertFormat = if (old != null && insertFormat == old) new ?: InsertFormat.TIME_PLACE.id else insertFormat,
            allClocksFormat = if (old != null && allClocksFormat == old) new.orEmpty() else allClocksFormat,
        )
    }

    val pomodoro: PomodoroPlan
        get() = PomodoroPlan(focusMinutes, shortBreakMinutes, longBreakMinutes, longBreakEvery)

    fun is24(systemIs24: Boolean): Boolean = hour24 ?: systemIs24

    /**
     * [zones] in the order the world clocks show them at [now]: as arranged,
     * or by the time there, earliest first, when [sortZonesByTime] is on.
     * Stable, so two cities on one offset keep the order they were put in.
     */
    fun shownZones(now: Long = System.currentTimeMillis()): List<WorldZone> {
        val cities = if (sortZonesByTime) zones.sortedBy { TimeZone.getTimeZone(it.zoneId).getOffset(now) } else zones
        val pinned = buildList {
            if (pinLocalZone) add(WorldZone(TimeZone.getDefault().id))
            if (pinUtc) add(WorldZone("UTC", label = "UTC"))
        }
        return (pinned + cities).distinctBy { it.zoneId }
    }
}

/** The panel's tabs, in order. */
enum class ClockTab(val id: String) {
    CLOCKS("clocks"), ALARMS("alarms"), TIMERS("timers"), STOPWATCH("stopwatch"),
    PLANNER("planner"), DATES("dates"), HISTORY("history");

    companion object {
        fun of(id: String?): ClockTab = entries.firstOrNull { it.id == id } ?: CLOCKS
    }
}

/** Where [ClockConfig] is kept: one JSON string in device-protected preferences. */
object ClockPrefs {

    private const val PREFS = "clock"
    private const val KEY = "config"

    @Volatile
    private var flow: MutableStateFlow<ClockConfig>? = null

    fun state(context: Context): StateFlow<ClockConfig> = flowFor(context)

    fun get(context: Context): ClockConfig = flowFor(context).value

    fun update(context: Context, change: (ClockConfig) -> ClockConfig) {
        val f = flowFor(context)
        synchronized(this) {
            val next = change(f.value)
            if (next == f.value) return
            f.value = next
            val text = ClockStore.json.encodeToString(ClockConfig.serializer(), next)
            runCatching { prefs(context).edit { putString(KEY, text) } }
        }
    }

    /** The stored JSON, for the backup. */
    fun raw(context: Context): String? = runCatching { prefs(context).getString(KEY, null) }.getOrNull()

    /** Restores the JSON a backup carried. Unknown or broken text is ignored. */
    fun restore(context: Context, text: String) {
        val parsed = runCatching { ClockStore.json.decodeFromString(ClockConfig.serializer(), text) }.getOrNull()
            ?: return
        update(context) { parsed }
    }

    private fun flowFor(context: Context): MutableStateFlow<ClockConfig> =
        flow ?: synchronized(this) {
            flow ?: MutableStateFlow(load(context)).also { flow = it }
        }

    private fun load(context: Context): ClockConfig {
        val text = runCatching { prefs(context).getString(KEY, null) }.getOrNull() ?: return ClockConfig()
        return runCatching { ClockStore.json.decodeFromString(ClockConfig.serializer(), text) }
            .getOrElse { ClockConfig() }
    }

    private fun prefs(context: Context) =
        context.applicationContext.createDeviceProtectedStorageContext()
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
