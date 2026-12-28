package com.wasimaster.wmkeyboard.ime.ui.clock

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import com.wasimaster.wmkeyboard.app.ChannelFeatures
import com.wasimaster.wmkeyboard.core.clock.Alarm
import com.wasimaster.wmkeyboard.core.clock.AlarmMath
import com.wasimaster.wmkeyboard.core.clock.ClockActions
import com.wasimaster.wmkeyboard.core.clock.ClockConfig
import com.wasimaster.wmkeyboard.core.clock.ClockFormats
import com.wasimaster.wmkeyboard.core.clock.ClockSounds
import com.wasimaster.wmkeyboard.core.clock.LocalDay
import com.wasimaster.wmkeyboard.core.clock.RandomReminder
import com.wasimaster.wmkeyboard.core.clock.RingLength
import com.wasimaster.wmkeyboard.core.clock.Weekdays
import com.wasimaster.wmkeyboard.core.tools.weekStartDay
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Add
import com.wasimaster.wmkeyboard.core.ui.pluralStringResource
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Alarm as AlarmIcon
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Check
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Close
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Delete
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Label
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.MusicNote
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.SkipNext
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Vibration
import com.wasimaster.wmkeyboard.ime.KeyboardUiState
import com.wasimaster.wmkeyboard.ime.PermissionBars
import com.wasimaster.wmkeyboard.ime.R
import com.wasimaster.wmkeyboard.ime.clock.AlarmEdit
import com.wasimaster.wmkeyboard.ime.clock.ClockAction
import com.wasimaster.wmkeyboard.ime.clock.ClockText
import com.wasimaster.wmkeyboard.ime.clock.ClockUi
import com.wasimaster.wmkeyboard.ime.clock.DateField
import com.wasimaster.wmkeyboard.ime.ui.LocalKbTheme
import com.wasimaster.wmkeyboard.ime.ui.ToolPanelChip
import com.wasimaster.wmkeyboard.ime.ui.kit.ActionBar
import com.wasimaster.wmkeyboard.ime.ui.kit.KitAction
import com.wasimaster.wmkeyboard.ime.ui.kit.popIn
import com.wasimaster.wmkeyboard.ime.ui.maxContrastOn
import java.text.DateFormatSymbols
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/**
 * Alarms: a card per alarm with its time large, its label, the days it
 * repeats as seven pips and its switch; the one that rings next says how
 * long until it does. The quick ones ("In 20 min") are a chip row above the
 * bar, and New alarm is the bar's primary. A tap on a card opens the editor
 * in place; a hold offers Skip next and Delete.
 */
@Composable
internal fun AlarmsTab(state: KeyboardUiState, ui: ClockUi, act: (ClockAction) -> Unit) {
    // The weekdays start where the calendar's weeks do (#1717): Tools › Calendar › First day of the week.
    val weekStartSetting = state.settings.calendarTool.weekStart
    val order = remember(weekStartSetting) { Weekdays.order(weekStartDay(weekStartSetting)) }
    CompositionLocalProvider(LocalWeekOrder provides order) { AlarmsTabBody(ui, act) }
}

/** The ISO weekday indices in the order the alarms draw them; Monday first unless provided. */
private val LocalWeekOrder = compositionLocalOf { (0 until 7).toList() }

@Composable
private fun AlarmsTabBody(ui: ClockUi, act: (ClockAction) -> Unit) {
    val edit = ui.alarmEdit
    if (edit != null) {
        AlarmEditor(edit, ui, act)
        return
    }
    val kb = LocalKbTheme.current
    val animate = kb.motion.any
    val now = rememberNow(30_000L)
    val alarms = ui.data.alarms
    val next = remember(alarms, now) { AlarmMath.nextOfAll(alarms, now) }
    var menuFor by remember { mutableStateOf<Long?>(null) }
    val quiet = PermissionBars.quiet(LocalContext.current)
    Column(Modifier.fillMaxSize()) {
        if (alarms.isEmpty() && ui.data.reminders.isEmpty()) {
            EmptyState(
                icon = Icons.Outlined.AlarmIcon,
                title = stringResource(R.string.ime_clock_no_alarms_title),
                body = stringResource(R.string.ime_clock_no_alarms_body),
                modifier = Modifier.weight(1f),
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                // One grant at a time, the first missing that was not told
                // "Don't ask again" (#1718).
                if (!ui.exactAllowed && PermissionBars.CLOCK_EXACT !in quiet) {
                    item(key = "exact") {
                        PermissionBanner(
                            PermissionBars.CLOCK_EXACT,
                            stringResource(R.string.ime_clock_exact_banner),
                            stringResource(R.string.ime_clock_allow),
                        ) { act(ClockAction.AskExact) }
                    }
                } else if (!ui.fullScreenAllowed && PermissionBars.CLOCK_FULL_SCREEN !in quiet) {
                    item(key = "full") {
                        PermissionBanner(
                            PermissionBars.CLOCK_FULL_SCREEN,
                            stringResource(R.string.ime_clock_full_screen_banner),
                            stringResource(R.string.ime_clock_allow),
                        ) { act(ClockAction.AskFullScreen) }
                    }
                } else if (!ui.notificationsAllowed && PermissionBars.CLOCK_NOTIFICATIONS !in quiet) {
                    item(key = "notify") {
                        PermissionBanner(
                            PermissionBars.CLOCK_NOTIFICATIONS,
                            stringResource(R.string.ime_clock_notifications_banner),
                            stringResource(R.string.ime_clock_open_app),
                        ) { act(ClockAction.OpenApp) }
                    }
                }
                // Alarms that share a label switch on and off together (#1732):
                // a chip per label, lit while all of its alarms are on.
                val groups = ClockActions.labelGroups(alarms)
                if (groups.isNotEmpty()) {
                    item(key = "groups") {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            groups.forEach { (label, members) ->
                                val on = members.count { it.enabled }
                                ToolPanelChip(
                                    stringResource(R.string.ime_clock_group_chip, label, on, members.size),
                                    selected = on == members.size,
                                ) { act(ClockAction.ToggleLabel(label, on < members.size)) }
                            }
                        }
                    }
                }
                itemsIndexed(alarms, key = { _, a -> a.id }) { i, alarm ->
                    AlarmCard(
                        alarm = alarm,
                        now = now,
                        ui = ui,
                        ringsAt = next?.takeIf { it.first.id == alarm.id }?.second,
                        menuOpen = menuFor == alarm.id,
                        index = i,
                        animate = animate,
                        onTap = {
                            menuFor = null
                            act(ClockAction.EditAlarm(alarm.id))
                        },
                        onHold = { menuFor = if (menuFor == alarm.id) null else alarm.id },
                        act = act,
                        modifier = Modifier.animateItem(),
                    )
                }
                items(ui.data.reminders, key = { "reminder:${it.id}" }) { reminder ->
                    ReminderCard(
                        reminder = reminder,
                        hour24 = ui.hour24,
                        menuOpen = menuFor == reminder.id,
                        onHold = { menuFor = if (menuFor == reminder.id) null else reminder.id },
                        act = act,
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        }
        // The quick ones: an alarm some minutes from now, set with one tap.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            QUICK_MINUTES.forEach { m ->
                ToolPanelChip(quickLabel(m)) { act(ClockAction.QuickAlarm(m)) }
            }
            ToolPanelChip(stringResource(R.string.ime_clock_random_reminder)) { act(ClockAction.OpenApp) }
        }
        ActionBar(
            listOf(
                KitAction(stringResource(R.string.ime_clock_phone_alarms), Icons.Outlined.AlarmIcon) { act(ClockAction.PhoneAlarms) },
                KitAction(stringResource(R.string.ime_clock_new_alarm), Icons.Outlined.Add, primary = true) { act(ClockAction.NewAlarm) },
            ),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            height = 36.dp,
        )
    }
}

/**
 * One random reminder (#1970): how many times a day, between which hours, its
 * label and its switch. Never when: that would be telling. A tap opens the
 * app's Clock screen, where it is changed; a hold offers Delete.
 */
@Composable
private fun ReminderCard(
    reminder: RandomReminder,
    hour24: Boolean,
    menuOpen: Boolean,
    onHold: () -> Unit,
    act: (ClockAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val kb = LocalKbTheme.current
    ClockCard(
        modifier = modifier.fillMaxWidth(),
        highlighted = menuOpen,
        padding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        onClick = { act(ClockAction.OpenApp) },
        onLongClick = onHold,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(
                Modifier
                    .weight(1f)
                    .alpha(if (reminder.enabled) 1f else 0.5f),
            ) {
                Text(
                    reminder.label.ifEmpty { stringResource(R.string.ime_clock_random_reminder) },
                    color = kb.suggestionText,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    pluralStringResource(
                        R.plurals.ime_clock_random_summary,
                        reminder.count,
                        reminder.count,
                        clockMinute(reminder.startMinutes, hour24),
                        clockMinute(reminder.endMinutes, hour24),
                    ),
                    color = kb.secondaryText,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
                Row(Modifier.padding(top = 3.dp)) { DayPips(reminder.days) }
            }
            Spacer(Modifier.width(8.dp))
            ClockSwitch(
                on = reminder.enabled,
                description = stringResource(R.string.ime_clock_random_switch_desc),
            ) { act(ClockAction.ToggleReminder(reminder.id, it)) }
        }
        AnimatedVisibility(visible = menuOpen) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                PillButton(stringResource(R.string.ime_clock_delete), icon = Icons.Outlined.Delete, height = 32.dp) {
                    act(ClockAction.DeleteReminder(reminder.id))
                }
            }
        }
    }
}

/** [minutes] after midnight as the clock writes a time. */
private fun clockMinute(minutes: Int, hour24: Boolean): String {
    val zone = TimeZone.getDefault()
    val at = Calendar.getInstance(zone).apply {
        set(Calendar.HOUR_OF_DAY, minutes / 60 % 24)
        set(Calendar.MINUTE, minutes % 60)
    }.timeInMillis
    return ClockFormats.time(at, zone, hour24)
}

/** How long a ring goes on, in words; see [RingLength]. */
@Composable
private fun ringLengthName(length: Int): String = when (length) {
    RingLength.USUAL -> stringResource(R.string.ime_clock_ring_usual)
    RingLength.SOUND_ONCE -> stringResource(R.string.ime_clock_ring_once)
    RingLength.UNTIL_ANSWERED -> stringResource(R.string.ime_clock_ring_answered)
    else -> stringResource(R.string.ime_clock_ring_for, ClockText.duration(length * 1000L, seconds = true))
}

@Composable
private fun quickLabel(minutes: Int): String =
    stringResource(R.string.ime_clock_quick_in, ClockText.duration(minutes * 60_000L))

/**
 * One alarm: the time large (the hours in the text ink, am/pm small), the
 * pips and the label under it, the switch at the right. [ringsAt] is set on
 * the alarm that rings next, which then says how long until it does.
 */
@Composable
private fun AlarmCard(
    alarm: Alarm,
    now: Long,
    ui: ClockUi,
    ringsAt: Long?,
    menuOpen: Boolean,
    index: Int,
    animate: Boolean,
    onTap: () -> Unit,
    onHold: () -> Unit,
    act: (ClockAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val kb = LocalKbTheme.current
    val zone = TimeZone.getDefault()
    val at = remember(alarm.hour, alarm.minute) {
        Calendar.getInstance(zone).apply {
            set(Calendar.HOUR_OF_DAY, alarm.hour)
            set(Calendar.MINUTE, alarm.minute)
        }.timeInMillis
    }
    val dim = if (alarm.enabled) 1f else 0.5f
    val skipping = AlarmMath.isSkipping(alarm, now)
    val snoozed = alarm.snoozedUntil > now
    ClockCard(
        modifier = modifier
            .fillMaxWidth()
            .popIn(index, animate, key = alarm.id),
        highlighted = menuOpen,
        padding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        onClick = onTap,
        onLongClick = onHold,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(
                Modifier
                    .weight(1f)
                    .alpha(dim),
            ) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(ClockFormats.timeDigits(at, zone, ui.hour24), color = kb.suggestionText, style = digits(32.sp))
                    val ampm = ClockFormats.amPm(at, zone, ui.hour24)
                    if (ampm.isNotEmpty()) {
                        Text(ampm, color = kb.secondaryText, fontSize = 12.sp, modifier = Modifier.padding(start = 3.dp, bottom = 5.dp))
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 3.dp)) {
                    DayPips(alarm.days)
                    if (alarm.label.isNotEmpty()) {
                        if (alarm.days != 0) Spacer(Modifier.width(8.dp))
                        Text(
                            alarm.label,
                            color = kb.secondaryText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                val note = when {
                    snoozed -> stringResource(R.string.ime_clock_snoozed_until, ClockFormats.time(alarm.snoozedUntil, zone, ui.hour24))
                    skipping -> stringResource(R.string.ime_clock_skipping_next)
                    // Its day, on or off (#1733): a date is what this alarm is for.
                    alarm.date != null -> AlarmMath.dateAt(alarm, zone)?.let {
                        stringResource(R.string.ime_clock_on_date, ClockFormats.shortDate(it, zone))
                    }.orEmpty()
                    !alarm.repeats && alarm.enabled -> AlarmMath.nextFire(alarm, now)?.let { onceLabel(it, now) }.orEmpty()
                    else -> ""
                }
                if (note.isNotEmpty()) {
                    Text(note, color = if (snoozed || skipping) kb.accent else kb.secondaryText, fontSize = 11.sp, maxLines = 1, modifier = Modifier.padding(top = 2.dp))
                }
            }
            Spacer(Modifier.width(8.dp))
            ClockSwitch(
                on = alarm.enabled,
                description = stringResource(R.string.ime_clock_alarm_switch_desc),
            ) { act(ClockAction.ToggleAlarm(alarm.id, it)) }
        }
        if (ringsAt != null && alarm.enabled) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                Box(
                    Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(kb.accent),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    stringResource(R.string.ime_clock_rings_in, ClockText.duration(ringsAt - now)),
                    color = kb.accent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
        }
        AnimatedVisibility(visible = menuOpen) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
            ) {
                if (alarm.repeats && alarm.enabled) {
                    PillButton(
                        stringResource(if (skipping) R.string.ime_clock_unskip else R.string.ime_clock_skip_next),
                        icon = Icons.Outlined.SkipNext,
                        height = 32.dp,
                    ) { act(ClockAction.SkipAlarm(alarm.id)) }
                }
                // A phone's clock app takes a time and weekdays, never a date
                // (#1733): handed over, a dated alarm would ring on the wrong day.
                if (alarm.date == null) {
                    PillButton(stringResource(R.string.ime_clock_move_to_phone), icon = Icons.Outlined.AlarmIcon, height = 32.dp) {
                        act(ClockAction.MoveAlarmToPhone(alarm.id))
                    }
                }
                PillButton(stringResource(R.string.ime_clock_delete), icon = Icons.Outlined.Delete, height = 32.dp) {
                    act(ClockAction.DeleteAlarm(alarm.id))
                }
            }
        }
    }
}

/** Seven round pips, in the week's order, filled where the alarm rings; nothing for a one-off. */
@Composable
private fun DayPips(days: Int) {
    val kb = LocalKbTheme.current
    if (days == 0) return
    val letters = remember { weekdayLetters() }
    val description = daysDescription(days)
    val onInk = maxContrastOn(kb.accent)
    Row(
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        modifier = Modifier.semantics { contentDescription = description },
    ) {
        for (i in LocalWeekOrder.current) {
            val on = Weekdays.has(days, i)
            Box(
                Modifier
                    .size(PIP)
                    .clip(CircleShape)
                    .background(if (on) kb.accent else kb.secondaryText.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    letters[i],
                    color = if (on) onInk else kb.secondaryText.copy(alpha = 0.7f),
                    fontSize = 8.sp,
                    fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun onceLabel(at: Long, now: Long): String {
    val zone = TimeZone.getDefault()
    val days = ClockFormats.dayKey(at, zone) - ClockFormats.dayKey(now, zone)
    return stringResource(
        when (days) {
            0L -> R.string.ime_clock_once_today
            1L -> R.string.ime_clock_once_tomorrow
            else -> R.string.ime_clock_once
        },
    )
}

/** Seven small letters, the ringing days lit; nothing for a one-off. */
@Composable
private fun DayDots(days: Int) {
    val kb = LocalKbTheme.current
    if (days == 0) return
    val letters = remember { weekdayLetters() }
    val description = daysDescription(days)
    Row(
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        modifier = Modifier.semantics { contentDescription = description },
    ) {
        for (i in LocalWeekOrder.current) {
            val on = Weekdays.has(days, i)
            Text(
                letters[i],
                color = if (on) kb.accent else kb.secondaryText.copy(alpha = 0.45f),
                fontSize = 11.sp,
                fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
            )
        }
    }
}

@Composable
private fun daysDescription(days: Int): String = when (days) {
    Weekdays.ALL -> stringResource(R.string.ime_clock_every_day)
    Weekdays.WORKDAYS -> stringResource(R.string.ime_clock_weekdays)
    Weekdays.WEEKEND -> stringResource(R.string.ime_clock_weekends)
    else -> {
        val names = remember { weekdayShort() }
        (0 until 7).filter { Weekdays.has(days, it) }.joinToString(", ") { names[it] }
    }
}

/**
 * The editor, top to bottom so each part gets the panel's full width: the
 * time drums, when that rings, the seven days, then one scrolling row of day
 * shortcuts, label, vibration and snooze. Delete, Cancel and Save stay pinned
 * under it however far the rest scrolls.
 */
@Composable
private fun AlarmEditor(edit: AlarmEdit, ui: ClockUi, act: (ClockAction) -> Unit) {
    val kb = LocalKbTheme.current
    val now = rememberNow(30_000L)
    val letters = remember { weekdayLetters() }
    val vibrateDescription = stringResource(R.string.ime_clock_vibrate_desc)
    val soundDescription = stringResource(R.string.ime_clock_sound_desc)
    var soundOpen by remember { mutableStateOf(false) }
    val preview = AlarmMath.nextFire(edit.toAlarm(null).copy(enabled = true), now)
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 10.dp, vertical = 2.dp),
    ) {
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            TimeWheel(
                hour = edit.hour,
                minute = edit.minute,
                hour24 = ui.hour24,
                amLabel = remember { DateFormatSymbols.getInstance().amPmStrings[0] },
                pmLabel = remember { DateFormatSymbols.getInstance().amPmStrings[1] },
                hourDescription = stringResource(R.string.ime_clock_hour_desc),
                minuteDescription = stringResource(R.string.ime_clock_minute_desc),
                onChange = { h, m -> act(ClockAction.AlarmDraft(edit.copy(hour = h, minute = m))) },
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                when {
                    preview != null -> stringResource(R.string.ime_clock_rings_in, ClockText.duration(preview - now))
                    edit.date != null -> stringResource(R.string.ime_clock_date_passed)
                    else -> ""
                },
                color = kb.secondaryText,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                for (i in LocalWeekOrder.current) {
                    val on = Weekdays.has(edit.days, i)
                    Box(
                        Modifier
                            .size(32.dp)
                            .clockChip(selected = on, shape = CircleShape)
                            .clickable { act(ClockAction.AlarmDraft(edit.copy(days = Weekdays.toggle(edit.days, i), date = null))) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(letters[i], color = if (on) kb.chipActiveText else kb.chipText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            // One day rather than days of the week (#1733): the steppers the
            // Dates tab has, a hold on the date to type one.
            edit.date?.let { day ->
                DateStepper(stringResource(R.string.ime_clock_alarm_date), day, DateField.ALARM, act)
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ToolPanelChip(stringResource(R.string.ime_clock_on_a_date), selected = edit.date != null) {
                    // Starts on the day the alarm would ring next anyway.
                    val start = AlarmMath.nextFire(Alarm(id = 0, hour = edit.hour, minute = edit.minute), now)
                        ?.let { LocalDay.of(it, TimeZone.getDefault()) }
                    act(ClockAction.AlarmDraft(edit.copy(date = if (edit.date != null) null else start, days = 0)))
                }
                ToolPanelChip(stringResource(R.string.ime_clock_weekdays), selected = edit.days == Weekdays.WORKDAYS) {
                    act(ClockAction.AlarmDraft(edit.copy(days = if (edit.days == Weekdays.WORKDAYS) 0 else Weekdays.WORKDAYS, date = null)))
                }
                ToolPanelChip(stringResource(R.string.ime_clock_weekends), selected = edit.days == Weekdays.WEEKEND) {
                    act(ClockAction.AlarmDraft(edit.copy(days = if (edit.days == Weekdays.WEEKEND) 0 else Weekdays.WEEKEND, date = null)))
                }
                ToolPanelChip(stringResource(R.string.ime_clock_every_day), selected = edit.days == Weekdays.ALL) {
                    act(ClockAction.AlarmDraft(edit.copy(days = if (edit.days == Weekdays.ALL) 0 else Weekdays.ALL, date = null)))
                }
                PillButton(
                    edit.label.ifEmpty { stringResource(R.string.ime_clock_add_label) },
                    icon = Icons.Outlined.Label,
                    height = 28.dp,
                ) { act(ClockAction.AlarmLabel) }
                // Only the ring service can vibrate per alarm; see ChannelFeatures.
                if (ChannelFeatures.CLOCK_RING_SERVICE) {
                    PillButton(
                        soundName(edit.sound),
                        icon = Icons.Outlined.MusicNote,
                        primary = edit.sound != null,
                        height = 28.dp,
                        modifier = Modifier.semantics { contentDescription = soundDescription },
                    ) { soundOpen = !soundOpen }
                    PillButton(
                        "",
                        icon = Icons.Outlined.Vibration,
                        primary = edit.vibrate,
                        height = 28.dp,
                        modifier = Modifier.semantics { contentDescription = vibrateDescription },
                    ) { act(ClockAction.AlarmDraft(edit.copy(vibrate = !edit.vibrate))) }
                }
                val snooze = edit.snoozeMinutes.takeIf { it > 0 } ?: ui.config.snoozeMinutes
                ToolPanelChip(
                    pluralStringResource(R.plurals.ime_clock_snooze_minutes, snooze, snooze),
                    selected = edit.snoozeMinutes > 0,
                ) {
                    val i = SNOOZE_STEPS.indexOf(edit.snoozeMinutes)
                    act(ClockAction.AlarmDraft(edit.copy(snoozeMinutes = SNOOZE_STEPS[(i + 1) % SNOOZE_STEPS.size])))
                }
                // This alarm's own count of snoozes when nobody answers (#970),
                // stepped like the snooze length: the setting's, a few, or until
                // someone answers.
                ToolPanelChip(
                    when (edit.autoSnoozes) {
                        -1 -> stringResource(R.string.ime_clock_auto_snooze_default)
                        0 -> stringResource(R.string.ime_clock_auto_snooze_none)
                        ClockConfig.SNOOZE_UNTIL_ANSWERED -> stringResource(R.string.ime_clock_auto_snooze_forever)
                        else -> pluralStringResource(R.plurals.ime_clock_auto_snooze_times, edit.autoSnoozes, edit.autoSnoozes)
                    },
                    selected = edit.autoSnoozes != -1,
                ) {
                    val i = AUTO_SNOOZE_STEPS.indexOf(edit.autoSnoozes)
                    act(ClockAction.AlarmDraft(edit.copy(autoSnoozes = AUTO_SNOOZE_STEPS[(i + 1) % AUTO_SNOOZE_STEPS.size])))
                }
                // How long this alarm rings (#1968), stepped the same way.
                ToolPanelChip(ringLengthName(edit.ringLength), selected = edit.ringLength != RingLength.USUAL) {
                    val i = RING_STEPS.indexOf(edit.ringLength)
                    act(ClockAction.AlarmDraft(edit.copy(ringLength = RING_STEPS[(i + 1) % RING_STEPS.size])))
                }
            }
        }
        // This alarm's own sound (#1791), in reach of the pill that opened it
        // rather than below the fold.
        if (soundOpen) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ToolPanelChip(stringResource(R.string.ime_clock_sound_usual), selected = edit.sound == null) {
                    act(ClockAction.AlarmDraft(edit.copy(sound = null)))
                }
                ToolPanelChip(stringResource(R.string.ime_clock_sound_phone)) { act(ClockAction.AlarmSound(file = false)) }
                ToolPanelChip(stringResource(R.string.ime_clock_sound_file)) { act(ClockAction.AlarmSound(file = true)) }
                ToolPanelChip(stringResource(R.string.ime_clock_sound_silent), selected = edit.sound?.isEmpty() == true) {
                    act(ClockAction.AlarmDraft(edit.copy(sound = "")))
                }
            }
        }
        ActionBar(
            buildList {
                add(KitAction(stringResource(R.string.ime_clock_save), Icons.Outlined.Check, primary = true) { act(ClockAction.SaveAlarm) })
                add(KitAction(stringResource(R.string.ime_clock_cancel), Icons.Outlined.Close) { act(ClockAction.CancelAlarmEdit) })
                if (edit.id != null) {
                    add(KitAction(stringResource(R.string.ime_clock_delete), Icons.Outlined.Delete) { act(ClockAction.DeleteAlarm(edit.id)) })
                }
            },
            modifier = Modifier.padding(vertical = 4.dp),
            height = 36.dp,
        )
    }
}

/** What the sound pill says: the sound's own name once the alarm has one, and that it is gone when its file is. */
@Composable
private fun soundName(sound: String?): String {
    val context = LocalContext.current
    return when {
        sound == null -> stringResource(R.string.ime_clock_sound_desc)
        sound.isEmpty() -> stringResource(R.string.ime_clock_sound_silent)
        else -> remember(sound) { ClockSounds.title(context, sound) }?.let { if (it.length > SOUND_NAME_MAX) it.take(SOUND_NAME_MAX) + "…" else it }
            ?: stringResource(R.string.ime_clock_sound_missing)
    }
}

/** The narrow weekday names in the user's language, Monday first. */
private fun weekdayLetters(): List<String> {
    val names = DateFormatSymbols.getInstance(Locale.getDefault())
    val narrow = runCatching {
        val icu = android.icu.text.DateFormatSymbols.getInstance(Locale.getDefault())
        icu.getWeekdays(android.icu.text.DateFormatSymbols.STANDALONE, android.icu.text.DateFormatSymbols.NARROW)
    }.getOrNull() ?: names.shortWeekdays.map { it.take(1) }.toTypedArray()
    return (0 until 7).map { narrow[Weekdays.calendarDay(it)] }
}

private fun weekdayShort(): List<String> {
    val names = DateFormatSymbols.getInstance(Locale.getDefault()).shortWeekdays
    return (0 until 7).map { names[Weekdays.calendarDay(it)] }
}

private const val SOUND_NAME_MAX = 18
private val QUICK_MINUTES = listOf(10, 20, 30, 60, 90)
private val SNOOZE_STEPS = listOf(0, 5, 10, 15, 20, 30)

/** The per-alarm snooze counts the chip steps through; -1 is the tool's setting. */
private val AUTO_SNOOZE_STEPS = listOf(-1, 0, 1, 2, 3, 5, 10, ClockConfig.SNOOZE_UNTIL_ANSWERED)

/** The ring lengths the chip steps through. */
private val RING_STEPS = listOf(RingLength.USUAL, RingLength.SOUND_ONCE) + RingLength.SECONDS + RingLength.UNTIL_ANSWERED

/** A weekday pip on an alarm card. */
private val PIP = 16.dp
