package com.wasimaster.wmkeyboard.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.core.clock.ClockConfig
import com.wasimaster.wmkeyboard.core.clock.ClockEngine
import com.wasimaster.wmkeyboard.core.clock.ClockNotifications
import com.wasimaster.wmkeyboard.core.clock.ClockPrefs
import com.wasimaster.wmkeyboard.core.clock.RingLength
import com.wasimaster.wmkeyboard.core.clock.ClockSounds
import com.wasimaster.wmkeyboard.core.clock.InsertFormat
import com.wasimaster.wmkeyboard.core.settings.ToolbarTool
import com.wasimaster.wmkeyboard.core.notify.WmNotifications
import com.wasimaster.wmkeyboard.core.ui.pluralStringResource
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.core.util.safeQuantityString
import kotlin.math.roundToInt
import com.wasimaster.wmkeyboard.ime.R as ImeR

/**
 * Tools → Clock: how clocks read, what an alarm does when it rings, the
 * Pomodoro rhythm, the planner's working hours, how long history is kept,
 * and the three grants a reliable alarm needs.
 *
 * The values are [ClockConfig] in device-protected preferences rather than
 * settings in the DataStore, because the alarm receiver and the ring service
 * read them before the first unlock. So they are written straight through
 * [ClockPrefs] here, not through the repository.
 */
@Composable
internal fun ClockToolSettings(onNavigate: (String) -> Unit) {
    val context = LocalContext.current
    val config by ClockPrefs.state(context).collectAsState()
    val defaults = remember { ClockConfig() }
    fun set(change: (ClockConfig) -> ClockConfig) = ClockPrefs.update(context, change)
    val ownFormats = config.customFormats.map { it to clockTemplateLabel(it) }
    var editingFormats by remember { mutableStateOf(false) }
    if (editingFormats) ClockFormatsDialog { editingFormats = false }

    SettingsGroup {
        item {
            NavRow(
                R.string.clock_open_title,
                stringResource(R.string.clock_open_subtitle),
                route = ClockEngine.ROUTE,
            ) { onNavigate(ClockEngine.ROUTE) }
        }
        item(level = SettingLevel.STANDARD) { ToolHomeScreenShortcutRow(ToolbarTool.CLOCK) }
    }

    ClockGrantsGroup()

    SettingsGroup(stringResource(R.string.clock_display_group)) {
        item {
            ChoiceSetting(
                title = R.string.clock_hour_format_title,
                options = listOf(
                    null to stringResource(R.string.clock_hour_format_system),
                    false to stringResource(R.string.clock_hour_format_12),
                    true to stringResource(R.string.clock_hour_format_24),
                ),
                selected = config.hour24,
                default = defaults.hour24,
                info = stringResource(R.string.clock_hour_format_info),
            ) { v -> set { it.copy(hour24 = v) } }
        }
        item(level = SettingLevel.STANDARD) {
            ToggleSetting(
                R.string.clock_show_seconds_title,
                stringResource(R.string.clock_show_seconds_subtitle),
                config.showSeconds,
                default = defaults.showSeconds,
                info = stringResource(R.string.clock_show_seconds_info),
            ) { v -> set { it.copy(showSeconds = v) } }
        }
        item(level = SettingLevel.STANDARD) {
            ToggleSetting(
                R.string.clock_sort_zones_title,
                stringResource(R.string.clock_sort_zones_subtitle),
                config.sortZonesByTime,
                default = defaults.sortZonesByTime,
                info = stringResource(R.string.clock_sort_zones_info),
            ) { v -> set { it.copy(sortZonesByTime = v) } }
        }
        item(level = SettingLevel.STANDARD) {
            ToggleSetting(
                R.string.clock_pin_local_title,
                stringResource(R.string.clock_pin_local_subtitle),
                config.pinLocalZone,
                default = defaults.pinLocalZone,
                info = stringResource(R.string.clock_pin_local_info),
            ) { v -> set { it.copy(pinLocalZone = v) } }
        }
        item(level = SettingLevel.STANDARD) {
            ToggleSetting(
                R.string.clock_pin_utc_title,
                stringResource(R.string.clock_pin_utc_subtitle),
                config.pinUtc,
                default = defaults.pinUtc,
                info = stringResource(R.string.clock_pin_utc_info),
            ) { v -> set { it.copy(pinUtc = v) } }
        }
        item(level = SettingLevel.STANDARD) {
            ToggleSetting(
                R.string.clock_zones_grid_title,
                stringResource(R.string.clock_zones_grid_subtitle),
                config.zonesGrid,
                default = defaults.zonesGrid,
                info = stringResource(R.string.clock_zones_grid_info),
            ) { v -> set { it.copy(zonesGrid = v) } }
        }
        item(level = SettingLevel.STANDARD) {
            ChoiceSetting(
                title = R.string.clock_insert_format_title,
                subtitle = stringResource(R.string.clock_insert_format_subtitle),
                options = InsertFormat.entries.map { it.id to stringResource(insertFormatLabel(it)) } + ownFormats,
                selected = config.insertFormat,
                default = defaults.insertFormat,
                info = stringResource(R.string.clock_insert_format_info),
            ) { v -> set { it.copy(insertFormat = v) } }
        }
        item(level = SettingLevel.STANDARD) {
            ToggleSetting(
                R.string.clock_western_digits_title,
                stringResource(R.string.clock_western_digits_subtitle),
                config.westernDigits,
                default = defaults.westernDigits,
                info = stringResource(R.string.clock_western_digits_info),
            ) { v -> set { it.copy(westernDigits = v) } }
        }
        item(level = SettingLevel.STANDARD) {
            NavRow(
                R.string.clock_own_formats_title,
                subtitle = stringResource(R.string.clock_own_formats_subtitle),
                value = config.customFormats.size.takeIf { it > 0 }?.toString(),
            ) { editingFormats = true }
        }
        item(visible = ownFormats.isNotEmpty(), level = SettingLevel.STANDARD) {
            ChoiceSetting(
                title = R.string.clock_all_format_title,
                subtitle = stringResource(R.string.clock_all_format_subtitle),
                options = listOf("" to stringResource(R.string.clock_all_format_line)) + ownFormats,
                selected = config.allClocksFormat,
                default = defaults.allClocksFormat,
                info = stringResource(R.string.clock_all_format_info),
            ) { v -> set { it.copy(allClocksFormat = v) } }
        }
        item(level = SettingLevel.STANDARD) {
            ToggleSetting(
                R.string.clock_all_relative_title,
                stringResource(R.string.clock_all_relative_subtitle),
                config.allClocksRelative,
                default = defaults.allClocksRelative,
                info = stringResource(R.string.clock_all_relative_info),
            ) { v -> set { it.copy(allClocksRelative = v) } }
        }
    }

    val minutes: (Float) -> String = { v -> context.resources.safeQuantityString(R.plurals.clock_minutes_value, v.roundToInt(), v.roundToInt()) }
    val seconds: (Float) -> String = { v ->
        val n = v.roundToInt()
        if (n == 0) context.getString(R.string.clock_fade_off) else context.resources.safeQuantityString(R.plurals.clock_seconds_value, n, n)
    }

    // Sound, vibration and fade-in are the ring service's to play. Where the
    // build has none (Play), the alarm channel plays them, so its system page
    // is where they are set.
    val service = ChannelFeatures.CLOCK_RING_SERVICE
    SettingsGroup(stringResource(R.string.clock_alarms_group), info = stringResource(R.string.clock_alarms_info)) {
        item(visible = !service && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O, waitsOnSetting = false) {
            NavRow(R.string.clock_channel_sound_title, stringResource(R.string.clock_channel_sound_subtitle)) {
                ClockNotifications.ensureRingChannels(context)
                runCatching {
                    context.startActivity(
                        Intent(android.provider.Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                            .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
                            .putExtra(android.provider.Settings.EXTRA_CHANNEL_ID, ClockNotifications.CHANNEL_RING_SOUND),
                    )
                }
            }
        }
        item(visible = service, waitsOnSetting = false) {
            SoundRow(
                title = R.string.clock_alarm_sound_title,
                uri = config.alarmSound,
            ) { v -> set { it.copy(alarmSound = v) } }
        }
        item(visible = service, level = SettingLevel.STANDARD, waitsOnSetting = false) {
            SoundRow(
                title = R.string.clock_timer_sound_title,
                uri = config.timerSound,
                followsAlarm = true,
            ) { v -> set { it.copy(timerSound = v) } }
        }
        item(visible = service, level = SettingLevel.STANDARD, waitsOnSetting = false) {
            ToggleSetting(
                R.string.clock_vibrate_title,
                stringResource(R.string.clock_vibrate_subtitle),
                config.vibrate,
                default = defaults.vibrate,
                info = stringResource(R.string.clock_vibrate_info),
            ) { v -> set { it.copy(vibrate = v) } }
        }
        item(level = SettingLevel.STANDARD) {
            SliderSetting(
                R.string.clock_snooze_title,
                value = config.snoozeMinutes.toFloat(),
                range = 1f..30f,
                display = minutes,
                default = defaults.snoozeMinutes.toFloat(),
                info = stringResource(R.string.clock_snooze_info),
            ) { v -> set { it.copy(snoozeMinutes = v.roundToInt(), lastRingSnoozeMinutes = 0) } }
        }
        item(visible = service, level = SettingLevel.ADVANCED, waitsOnSetting = false) {
            SliderSetting(
                R.string.clock_fade_title,
                stringResource(R.string.clock_fade_subtitle),
                value = config.fadeInSeconds.toFloat(),
                range = 0f..60f,
                display = seconds,
                default = defaults.fadeInSeconds.toFloat(),
                info = stringResource(R.string.clock_fade_info),
            ) { v -> set { it.copy(fadeInSeconds = v.roundToInt()) } }
        }
        item(level = SettingLevel.STANDARD) {
            ChoiceSetting(
                title = R.string.clock_ring_length_title,
                subtitle = stringResource(R.string.clock_ring_length_subtitle),
                options = buildList {
                    add(RingLength.USUAL to stringResource(R.string.clock_auto_snooze_forever))
                    add(RingLength.SOUND_ONCE to stringResource(R.string.clock_ring_length_once))
                    for (n in RingLength.SECONDS) add(n to seconds(n.toFloat()))
                },
                selected = config.ringLength,
                default = defaults.ringLength,
                info = stringResource(R.string.clock_ring_length_info),
            ) { v -> set { it.copy(ringLength = v) } }
        }
        item(level = SettingLevel.ADVANCED) {
            SliderSetting(
                R.string.clock_auto_silence_title,
                stringResource(R.string.clock_auto_silence_subtitle),
                value = config.autoSilenceMinutes.toFloat(),
                range = 1f..30f,
                display = minutes,
                default = defaults.autoSilenceMinutes.toFloat(),
                info = stringResource(R.string.clock_auto_silence_info),
            ) { v -> set { it.copy(autoSilenceMinutes = v.roundToInt()) } }
        }
        item(level = SettingLevel.ADVANCED) {
            SliderSetting(
                R.string.clock_auto_snooze_title,
                stringResource(R.string.clock_auto_snooze_subtitle),
                // The last stop is "until answered" (#970): an alarm too
                // important to count as missed while nobody is there.
                value = config.autoSnoozes.coerceAtMost(AUTO_SNOOZE_STOPS).toFloat(),
                range = 0f..AUTO_SNOOZE_STOPS.toFloat(),
                display = { v ->
                    val n = v.roundToInt()
                    when (n) {
                        0 -> context.getString(R.string.clock_fade_off)
                        AUTO_SNOOZE_STOPS -> context.getString(R.string.clock_auto_snooze_forever)
                        else -> context.resources.safeQuantityString(R.plurals.clock_times_value, n, n)
                    }
                },
                default = defaults.autoSnoozes.toFloat(),
                info = stringResource(R.string.clock_auto_snooze_info),
            ) { v ->
                val n = v.roundToInt()
                set { it.copy(autoSnoozes = if (n >= AUTO_SNOOZE_STOPS) ClockConfig.SNOOZE_UNTIL_ANSWERED else n) }
            }
        }
        item(level = SettingLevel.STANDARD) {
            ChoiceSetting(
                title = R.string.clock_upcoming_title,
                subtitle = stringResource(R.string.clock_upcoming_subtitle),
                // Always (#970): the next alarm in the shade from when it is set.
                options = listOf(0, 15, 30, 60, 120, ClockConfig.UPCOMING_ALWAYS).map { m ->
                    m to when (m) {
                        0 -> stringResource(R.string.clock_fade_off)
                        ClockConfig.UPCOMING_ALWAYS -> stringResource(R.string.clock_upcoming_always)
                        else -> minutes(m.toFloat())
                    }
                },
                selected = config.upcomingNoticeMinutes,
                default = defaults.upcomingNoticeMinutes,
                info = stringResource(R.string.clock_upcoming_info),
            ) { v -> set { it.copy(upcomingNoticeMinutes = v) } }
        }
        item(level = SettingLevel.STANDARD) {
            ToggleSetting(
                R.string.clock_snoozed_notice_title,
                stringResource(R.string.clock_snoozed_notice_subtitle),
                config.snoozedNotice,
                default = defaults.snoozedNotice,
                info = stringResource(R.string.clock_snoozed_notice_info),
            ) { v -> set { it.copy(snoozedNotice = v) } }
        }
        item(level = SettingLevel.STANDARD) {
            ToggleSetting(
                R.string.clock_missed_notice_title,
                stringResource(R.string.clock_missed_notice_subtitle),
                config.missedNotice,
                default = defaults.missedNotice,
                info = stringResource(R.string.clock_missed_notice_info),
            ) { v -> set { it.copy(missedNotice = v) } }
        }
        item(level = SettingLevel.ADVANCED) {
            ToggleSetting(
                R.string.clock_volume_keys_title,
                stringResource(R.string.clock_volume_keys_subtitle),
                config.volumeKeysSnooze,
                default = defaults.volumeKeysSnooze,
                info = stringResource(R.string.clock_volume_keys_info),
            ) { v -> set { it.copy(volumeKeysSnooze = v) } }
        }
    }

    SettingsGroup(
        stringResource(R.string.clock_pomodoro_group),
        info = stringResource(R.string.clock_pomodoro_info),
        level = SettingLevel.STANDARD,
    ) {
        item {
            SliderSetting(
                R.string.clock_focus_title,
                value = config.focusMinutes.toFloat(),
                range = 5f..90f,
                display = minutes,
                default = defaults.focusMinutes.toFloat(),
                info = stringResource(R.string.clock_focus_info),
            ) { v -> set { it.copy(focusMinutes = v.roundToInt()) } }
        }
        item {
            SliderSetting(
                R.string.clock_short_break_title,
                value = config.shortBreakMinutes.toFloat(),
                range = 1f..30f,
                display = minutes,
                default = defaults.shortBreakMinutes.toFloat(),
                info = stringResource(R.string.clock_short_break_info),
            ) { v -> set { it.copy(shortBreakMinutes = v.roundToInt()) } }
        }
        item(level = SettingLevel.ADVANCED) {
            SliderSetting(
                R.string.clock_long_break_title,
                value = config.longBreakMinutes.toFloat(),
                range = 5f..60f,
                display = minutes,
                default = defaults.longBreakMinutes.toFloat(),
                info = stringResource(R.string.clock_long_break_info),
            ) { v -> set { it.copy(longBreakMinutes = v.roundToInt()) } }
        }
        item(level = SettingLevel.ADVANCED) {
            SliderSetting(
                R.string.clock_long_every_title,
                value = config.longBreakEvery.toFloat(),
                range = 2f..8f,
                steps = wholeSteps(2f..8f),
                display = { v -> context.resources.safeQuantityString(R.plurals.clock_sessions_value, v.roundToInt(), v.roundToInt()) },
                default = defaults.longBreakEvery.toFloat(),
                info = stringResource(R.string.clock_long_every_info),
            ) { v -> set { it.copy(longBreakEvery = v.roundToInt()) } }
        }
    }

    val clockText: (Float) -> String = { v -> halfHourText(context, v.roundToInt(), config.is24(android.text.format.DateFormat.is24HourFormat(context))) }
    SettingsGroup(
        stringResource(R.string.clock_planner_group),
        info = stringResource(R.string.clock_planner_info),
        level = SettingLevel.ADVANCED,
    ) {
        item {
            SliderSetting(
                R.string.clock_work_start_title,
                value = (config.workStartMinutes / HALF_HOUR).toFloat(),
                range = 0f..47f,
                display = clockText,
                default = (defaults.workStartMinutes / HALF_HOUR).toFloat(),
                info = stringResource(R.string.clock_work_start_info),
            ) { v -> set { it.copy(workStartMinutes = v.roundToInt() * HALF_HOUR) } }
        }
        item {
            SliderSetting(
                R.string.clock_work_end_title,
                value = (config.workEndMinutes / HALF_HOUR).toFloat(),
                range = 1f..48f,
                display = clockText,
                default = (defaults.workEndMinutes / HALF_HOUR).toFloat(),
                info = stringResource(R.string.clock_work_end_info),
            ) { v -> set { it.copy(workEndMinutes = (v.roundToInt() * HALF_HOUR).coerceAtMost(DAY_MINUTES - 1)) } }
        }
    }

    SettingsGroup(stringResource(R.string.clock_history_group), level = SettingLevel.ADVANCED) {
        item {
            ChoiceSetting(
                title = R.string.clock_history_keep_title,
                options = HISTORY_DAYS.map { d ->
                    d to if (d == 0) stringResource(R.string.clock_history_keep_forever) else pluralStringResource(R.plurals.clock_days_value, d, d)
                },
                selected = config.historyDays,
                default = defaults.historyDays,
                info = stringResource(R.string.clock_history_keep_info),
            ) { v -> set { it.copy(historyDays = v) } }
        }
    }
}

/**
 * The grants a reliable alarm needs, each row only while it is missing and
 * only on the Android versions that ask for it. Nothing at all once all are
 * there.
 */
@Composable
internal fun ClockGrantsGroup() {
    val exact = rememberGrantState(ClockEngine::canScheduleExact)
    val full = rememberGrantState(ClockNotifications::canUseFullScreen)
    val notify = rememberGrantState(WmNotifications::canPost)
    val askExact = rememberDisclosedSpecialAccess(SpecialAccess.EXACT_ALARMS)
    val askFull = rememberDisclosedSpecialAccess(SpecialAccess.FULL_SCREEN)
    val askNotify = rememberNotificationPermissionRequest { }
    // Each row goes once its grant is in hand, for good: none waits on a
    // setting, so Show switched-off settings leaves them out (#1112).
    SettingsGroup(stringResource(R.string.clock_grants_group), info = stringResource(R.string.clock_grants_info)) {
        item(visible = !exact && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S, waitsOnSetting = false) {
            NavRow(R.string.clock_grant_exact_title, stringResource(R.string.clock_grant_exact_subtitle), onClick = askExact)
        }
        item(
            visible = !full && ChannelFeatures.CLOCK_FULL_SCREEN && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE,
            waitsOnSetting = false,
        ) {
            NavRow(R.string.clock_grant_full_title, stringResource(R.string.clock_grant_full_subtitle), onClick = askFull)
        }
        item(visible = !notify, waitsOnSetting = false) {
            NavRow(R.string.clock_grant_notify_title, stringResource(R.string.clock_grant_notify_subtitle), onClick = askNotify)
        }
    }
}

/**
 * A ringtone row: opens Android's own sound picker, which already lists the
 * phone's alarm sounds and lets the user add their own, and shows the name of
 * the one picked.
 */
@Composable
private fun SoundRow(
    title: Int,
    uri: String?,
    followsAlarm: Boolean = false,
    onPick: (String?) -> Unit,
) {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
        val picked = ClockSounds.pickedFrom(result.data)
        onPick(picked.takeUnless(ClockSounds::isPhoneDefault))
    }
    val name = when {
        uri == null && followsAlarm -> stringResource(R.string.clock_sound_same_as_alarm)
        uri == null -> stringResource(R.string.clock_sound_default)
        uri.isEmpty() -> stringResource(R.string.clock_sound_silent)
        else -> remember(uri) { ClockSounds.title(context, uri) } ?: stringResource(R.string.clock_sound_default)
    }
    NavRow(title, value = name) {
        runCatching { launcher.launch(ClockSounds.phonePicker(uri)) }
    }
}

private fun halfHourText(context: Context, halfHours: Int, hour24: Boolean): String {
    val minutes = (halfHours * HALF_HOUR).coerceAtMost(DAY_MINUTES)
    val cal = java.util.Calendar.getInstance().apply {
        set(java.util.Calendar.HOUR_OF_DAY, minutes / 60 % 24)
        set(java.util.Calendar.MINUTE, minutes % 60)
    }
    val text = com.wasimaster.wmkeyboard.core.clock.ClockFormats.time(cal.timeInMillis, java.util.TimeZone.getDefault(), hour24)
    return if (minutes == DAY_MINUTES) context.getString(R.string.clock_midnight) else text
}

internal fun insertFormatLabel(format: InsertFormat): Int = when (format) {
    InsertFormat.TIME -> ImeR.string.ime_clock_format_time
    InsertFormat.DATE_TIME -> ImeR.string.ime_clock_format_date_time
    InsertFormat.DATE_LONG -> ImeR.string.ime_clock_format_date_long
    InsertFormat.DATE_SHORT -> ImeR.string.ime_clock_format_date_short
    InsertFormat.HIJRI -> ImeR.string.ime_clock_format_hijri
    InsertFormat.TIME_PLACE -> ImeR.string.ime_clock_format_time_place
    InsertFormat.ISO -> ImeR.string.ime_clock_format_iso
    InsertFormat.RELATIVE -> ImeR.string.ime_clock_format_relative
    InsertFormat.DISCORD -> ImeR.string.ime_clock_format_discord
    InsertFormat.UNIX -> ImeR.string.ime_clock_format_unix
}

private const val HALF_HOUR = 30
private const val DAY_MINUTES = 24 * 60
private val HISTORY_DAYS = listOf(7, 30, 90, 365, 0)

/** The Snooze when nobody answers slider's last stop, which means until answered. */
private const val AUTO_SNOOZE_STOPS = 6
