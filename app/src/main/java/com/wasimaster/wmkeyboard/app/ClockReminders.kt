package com.wasimaster.wmkeyboard.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.core.clock.ClockActions
import com.wasimaster.wmkeyboard.core.clock.ClockData
import com.wasimaster.wmkeyboard.core.clock.ClockEngine
import com.wasimaster.wmkeyboard.core.clock.ClockFormats
import com.wasimaster.wmkeyboard.core.clock.RandomReminder
import com.wasimaster.wmkeyboard.core.clock.RingLength
import com.wasimaster.wmkeyboard.core.clock.Weekdays
import com.wasimaster.wmkeyboard.core.ui.pluralStringResource
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.ime.clock.ClockText
import java.text.DateFormatSymbols
import java.util.Calendar
import java.util.TimeZone
import com.wasimaster.wmkeyboard.common.R as CommonR
import com.wasimaster.wmkeyboard.ime.R as ImeR

// Random reminders (#1970) on the Clock screen's Alarms section, and the row
// that says how long a ring goes on (#1968), which alarms share.

/** The random reminders under the alarms, and the row that makes one. */
@Composable
internal fun RandomRemindersGroup(data: ClockData, hour24: Boolean) {
    val context = LocalContext.current
    var editing by remember { mutableStateOf<RandomReminder?>(null) }
    SettingsGroup(title = stringResource(R.string.clock_random_group), info = stringResource(R.string.clock_random_info)) {
        for (reminder in data.reminders) {
            item(key = "reminder:${reminder.id}") {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { editing = reminder }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            reminder.label.ifEmpty { stringResource(ImeR.string.ime_clock_random_reminder) },
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            listOf(
                                pluralStringResource(
                                    ImeR.plurals.ime_clock_random_summary,
                                    reminder.count,
                                    reminder.count,
                                    minuteText(reminder.startMinutes, hour24),
                                    minuteText(reminder.endMinutes, hour24),
                                ),
                                weekdaysText(reminder.days),
                            ).joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = reminder.enabled,
                        onCheckedChange = { on ->
                            ClockEngine.update(context) { ClockActions.setReminderEnabled(it, reminder.id, on) }
                        },
                    )
                }
            }
        }
        item(key = "new-reminder") {
            NavRow(R.string.clock_random_new_title, stringResource(R.string.clock_random_new_subtitle)) {
                // The seed is what its moments are drawn from, for good.
                editing = RandomReminder(id = 0, seed = System.nanoTime())
            }
        }
    }
    editing?.let { target ->
        ReminderDialog(
            reminder = target,
            hour24 = hour24,
            onDismiss = { editing = null },
            onSave = { saved ->
                ClockEngine.update(context) { ClockActions.putReminder(it, saved.copy(enabled = true, lastRang = System.currentTimeMillis())) }
                editing = null
            },
            onDelete = {
                ClockEngine.update(context) { ClockActions.removeReminder(it, target.id) }
                editing = null
            },
        )
    }
}

@Composable
private fun ReminderDialog(
    reminder: RandomReminder,
    hour24: Boolean,
    onDismiss: () -> Unit,
    onSave: (RandomReminder) -> Unit,
    onDelete: () -> Unit,
) {
    var draft by remember { mutableStateOf(reminder) }
    var countText by remember { mutableStateOf(reminder.count.toString()) }
    // Which end of the range is being picked: true for the start.
    var picking by remember { mutableStateOf<Boolean?>(null) }
    val letters = remember {
        val names = DateFormatSymbols.getInstance().shortWeekdays
        (0 until 7).map { names[Weekdays.calendarDay(it)].take(2) }
    }
    val count = countText.toIntOrNull()?.takeIf { it in 1..RandomReminder.MAX_COUNT }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(ImeR.string.ime_clock_random_reminder)) },
        confirmButton = {
            TextButton(
                enabled = count != null && draft.days != 0,
                onClick = { onSave(draft.copy(count = count ?: draft.count, label = draft.label.trim())) },
            ) { Text(stringResource(ImeR.string.ime_clock_save)) }
        },
        dismissButton = {
            Row {
                if (reminder.id != 0L) TextButton(onClick = onDelete) { Text(stringResource(ImeR.string.ime_clock_delete)) }
                TextButton(onClick = onDismiss) { Text(stringResource(ImeR.string.ime_clock_cancel)) }
            }
        },
        text = {
            Column(
                Modifier
                    .heightIn(max = 560.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { picking = true }, modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.clock_random_from, minuteText(draft.startMinutes, hour24)))
                    }
                    OutlinedButton(onClick = { picking = false }, modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.clock_random_to, minuteText(draft.endMinutes, hour24)))
                    }
                }
                OutlinedTextField(
                    value = countText,
                    onValueChange = { typed -> countText = typed.filter(Char::isDigit).take(2) },
                    label = { Text(stringResource(R.string.clock_random_count_label)) },
                    isError = count == null,
                    supportingText = { Text(stringResource(R.string.clock_random_count_hint, RandomReminder.MAX_COUNT)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    for (i in 0 until 7) {
                        FilterChip(
                            selected = Weekdays.has(draft.days, i),
                            onClick = { draft = draft.copy(days = Weekdays.toggle(draft.days, i)) },
                            label = { Text(letters[i]) },
                        )
                    }
                }
                OutlinedTextField(
                    value = draft.label,
                    onValueChange = { draft = draft.copy(label = it.take(LABEL_MAX)) },
                    label = { Text(stringResource(R.string.clock_random_message_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                RingLengthRow(draft.ringLength, usual = false) { draft = draft.copy(ringLength = it) }
                // Only the ring service can ring or vibrate per reminder; see ChannelFeatures.
                if (ChannelFeatures.CLOCK_RING_SERVICE) {
                    AlarmSoundRow(draft.sound) { draft = draft.copy(sound = it) }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(ImeR.string.ime_clock_vibrate_desc), modifier = Modifier.weight(1f))
                        Switch(checked = draft.vibrate, onCheckedChange = { draft = draft.copy(vibrate = it) })
                    }
                }
            }
        },
    )
    picking?.let { start ->
        MinutePicker(
            minutes = if (start) draft.startMinutes else draft.endMinutes,
            hour24 = hour24,
            onDismiss = { picking = null },
        ) { minutes ->
            draft = if (start) draft.copy(startMinutes = minutes) else draft.copy(endMinutes = minutes)
            picking = null
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MinutePicker(minutes: Int, hour24: Boolean, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    val time = rememberTimePickerState(initialHour = minutes / 60 % 24, initialMinute = minutes % 60, is24Hour = hour24)
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = { onPick(time.hour * 60 + time.minute) }) { Text(stringResource(CommonR.string.common_ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(ImeR.string.ime_clock_cancel)) } },
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                TimePicker(state = time)
            }
        },
    )
}

/**
 * How long a ring goes on (#1968): the sound once, a few seconds, or until
 * someone answers. [usual] offers the tool's own setting as well, which an
 * alarm follows and a random reminder does not.
 */
@Composable
internal fun RingLengthRow(length: Int, usual: Boolean, onPick: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.Start) {
        TextButton(onClick = { open = true }) { Text(ringLengthText(length)) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            val choices = buildList {
                if (usual) add(RingLength.USUAL)
                add(RingLength.SOUND_ONCE)
                addAll(RingLength.SECONDS)
                add(RingLength.UNTIL_ANSWERED)
            }
            for (choice in choices) {
                DropdownMenuItem(
                    text = { Text(ringLengthText(choice)) },
                    onClick = {
                        open = false
                        onPick(choice)
                    },
                )
            }
        }
    }
}

@Composable
private fun ringLengthText(length: Int): String = when (length) {
    RingLength.USUAL -> stringResource(ImeR.string.ime_clock_ring_usual)
    RingLength.SOUND_ONCE -> stringResource(ImeR.string.ime_clock_ring_once)
    RingLength.UNTIL_ANSWERED -> stringResource(ImeR.string.ime_clock_ring_answered)
    else -> stringResource(ImeR.string.ime_clock_ring_for, ClockText.duration(length * 1000L, seconds = true))
}

/** [minutes] after midnight as the clock writes a time. */
private fun minuteText(minutes: Int, hour24: Boolean): String {
    val zone = TimeZone.getDefault()
    val at = Calendar.getInstance(zone).apply {
        set(Calendar.HOUR_OF_DAY, minutes / 60 % 24)
        set(Calendar.MINUTE, minutes % 60)
    }.timeInMillis
    return ClockFormats.time(at, zone, hour24)
}

/** The longest message, the same as an alarm's label. */
private const val LABEL_MAX = 60
