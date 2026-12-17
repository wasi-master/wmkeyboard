package com.wasimaster.wmkeyboard.app

import android.content.Context
import android.text.format.DateUtils
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.core.clock.ClockConfig
import com.wasimaster.wmkeyboard.core.clock.ClockFormats
import com.wasimaster.wmkeyboard.core.clock.ClockPrefs
import com.wasimaster.wmkeyboard.core.clock.ClockTemplate
import com.wasimaster.wmkeyboard.core.clock.DiscordStyle
import com.wasimaster.wmkeyboard.core.clock.IcuZoneNames
import com.wasimaster.wmkeyboard.core.clock.InsertFormat
import com.wasimaster.wmkeyboard.core.clock.ZoneCatalog
import com.wasimaster.wmkeyboard.core.layout.KeyAction
import com.wasimaster.wmkeyboard.core.settings.ToolbarTool
import com.wasimaster.wmkeyboard.core.ui.stringResource
import java.util.TimeZone
import com.wasimaster.wmkeyboard.common.R as CommonR
import com.wasimaster.wmkeyboard.ime.R as ImeR

/** [template] on one line, as a list names it: its line breaks written out the way they are typed. */
internal fun clockTemplateLabel(template: String): String = template.replace("\n", "\\n")

/** What [choice] (a format's id or a template) types right now on this phone's own clock. */
private fun clockFormatExample(context: Context, config: ClockConfig, choice: String): String {
    val now = System.currentTimeMillis()
    val zone = TimeZone.getDefault()
    return ClockFormats.typed(
        choice,
        now,
        zone,
        hour24 = config.is24(android.text.format.DateFormat.is24HourFormat(context)),
        place = IcuZoneNames().city(zone.id) ?: ZoneCatalog.fallbackCity(zone.id),
        // Three hours off rather than "now", which would show nothing of what it does.
        relative = { DateUtils.getRelativeTimeSpanString(now + EXAMPLE_AHEAD_MS, now, DateUtils.MINUTE_IN_MILLIS).toString() },
        discordStyle = DiscordStyle.of(config.discordStyle) ?: DiscordStyle.LONG_DATE_TIME,
    )
}

/** The user's own formats: tap one to change it, or add another. */
@Composable
internal fun ClockFormatsDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val config by ClockPrefs.state(context).collectAsState()
    // The format being edited; empty while a new one is being written.
    var editing by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.clock_own_formats_title)) },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                if (config.customFormats.isEmpty()) Text(stringResource(R.string.clock_own_formats_empty))
                config.customFormats.forEach { template ->
                    WmRow(
                        title = clockTemplateLabel(template),
                        subtitle = clockFormatExample(context, config, template),
                        onClick = { editing = template },
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(CommonR.string.common_done)) } },
        dismissButton = {
            TextButton(
                onClick = { editing = "" },
                enabled = config.customFormats.size < ClockConfig.MAX_CUSTOM_FORMATS,
            ) { Text(stringResource(CommonR.string.common_add)) }
        },
    )
    editing?.let { template ->
        val old = template.ifEmpty { null }
        ClockFormatEditorDialog(
            initial = template,
            onDismiss = { editing = null },
            onDelete = if (old == null) {
                null
            } else {
                {
                    ClockPrefs.update(context) { it.withCustomFormat(old, null) }
                    editing = null
                }
            },
        ) { new ->
            ClockPrefs.update(context) { it.withCustomFormat(old, new) }
            editing = null
        }
    }
}

/** The pieces the editor offers as chips. `{date:…}` is typed by hand; the field's hint says how. */
private val TOKEN_LABELS: List<Pair<ClockTemplate.Token, Int>> = listOf(
    ClockTemplate.Token.TIME to ImeR.string.ime_clock_format_time,
    ClockTemplate.Token.CITY to R.string.clock_token_city,
    ClockTemplate.Token.DATE to ImeR.string.ime_clock_format_date_long,
    ClockTemplate.Token.SHORT_DATE to ImeR.string.ime_clock_discord_short_date,
    ClockTemplate.Token.WEEKDAY to R.string.clock_token_weekday,
    ClockTemplate.Token.HIJRI to ImeR.string.ime_clock_format_hijri,
    ClockTemplate.Token.TIME_12 to R.string.clock_token_time_12,
    ClockTemplate.Token.TIME_24 to R.string.clock_token_time_24,
    ClockTemplate.Token.OFFSET to R.string.clock_token_offset,
    ClockTemplate.Token.RELATIVE to ImeR.string.ime_clock_format_relative,
    ClockTemplate.Token.ISO to ImeR.string.ime_clock_format_iso,
    ClockTemplate.Token.UNIX to ImeR.string.ime_clock_format_unix,
)

/** Writes one format, with a chip for each thing it can say and what it types shown under the field. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ClockFormatEditorDialog(
    initial: String,
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)? = null,
    onSave: (String) -> Unit,
) {
    val context = LocalContext.current
    val config by ClockPrefs.state(context).collectAsState()
    var field by remember { mutableStateOf(TextFieldValue(initial, TextRange(initial.length))) }
    val valid = ClockTemplate.isTemplate(field.text)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.clock_own_format_title)) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = field,
                    onValueChange = { if (it.text.length <= ClockTemplate.MAX_LENGTH) field = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(EXAMPLE_TEMPLATE) },
                    supportingText = {
                        Text(
                            if (valid) {
                                clockFormatExample(context, config, field.text)
                            } else {
                                stringResource(R.string.clock_own_format_hint)
                            },
                        )
                    },
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TOKEN_LABELS.forEach { (token, label) ->
                        AssistChip(
                            onClick = { field = field.withInserted(token.text) },
                            label = { Text(stringResource(label)) },
                        )
                    }
                }
                Text(stringResource(R.string.clock_own_format_patterns))
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(field.text) }, enabled = valid) { Text(stringResource(CommonR.string.common_save)) }
        },
        dismissButton = {
            Row {
                if (onDelete != null) {
                    TextButton(onClick = onDelete) { Text(stringResource(CommonR.string.common_delete)) }
                }
                TextButton(onClick = onDismiss) { Text(stringResource(CommonR.string.common_cancel)) }
            }
        },
    )
}

private fun TextFieldValue.withInserted(piece: String): TextFieldValue {
    val start = selection.min
    val next = text.replaceRange(start, selection.max, piece)
    if (next.length > ClockTemplate.MAX_LENGTH) return this
    return TextFieldValue(next, TextRange(start + piece.length))
}

/**
 * What a key bound to the Timestamp tool types (#1852): the clock's default
 * format (null), one of its formats, or one of the user's own, which is
 * written here and joins the Clock tool's list.
 */
@Composable
internal fun TimeFormatPickerDialog(current: String?, onDismiss: () -> Unit, onPick: (String?) -> Unit) {
    val context = LocalContext.current
    val config by ClockPrefs.state(context).collectAsState()
    var writing by remember { mutableStateOf(false) }
    @Composable
    fun row(choice: String, title: String) = PickerRow(
        key = choice,
        title = title,
        subtitle = clockFormatExample(context, config, choice),
        selected = choice == current,
        onPick = { onPick(choice) },
    )
    val fixed = listOf(
        PickerRow(
            key = "default",
            title = stringResource(R.string.clock_key_format_default),
            subtitle = stringResource(R.string.clock_key_format_default_subtitle),
            selected = current == null,
            onPick = { onPick(null) },
        ),
    ) + KEY_FORMATS.map { (choice, label) -> row(choice, stringResource(label)) }
    // The key's own too, when it came with a shared layout and is on no list here.
    val listed = (config.customFormats + listOfNotNull(current))
        .distinct()
        .filter { template -> KEY_FORMATS.none { it.first == template } }
    val own = listed.map { row(it, clockTemplateLabel(it)) } + PickerRow(
        key = "write",
        title = stringResource(R.string.clock_key_format_write),
        subtitle = stringResource(R.string.clock_key_format_write_subtitle),
        onPick = { writing = true },
    )
    ActionPickerPage(
        memoryKey = "time-formats",
        title = stringResource(R.string.clock_key_format_title),
        groups = listOf(
            PickerGroup("formats", null, fixed),
            PickerGroup("own", stringResource(R.string.clock_own_formats_title), own),
        ),
        onDismiss = onDismiss,
    )
    if (writing) {
        ClockFormatEditorDialog(initial = "", onDismiss = { writing = false }) { template ->
            writing = false
            ClockPrefs.update(context) { if (template in it.customFormats) it else it.withCustomFormat(null, template) }
            onPick(template)
        }
    }
}

/** The formats a key can type, by what [KeyAction.Tool.format] keeps. Relative is left out: a key types the time now. */
private val KEY_FORMATS: List<Pair<String, Int>> = listOf(
    InsertFormat.DATE_LONG.id to ImeR.string.ime_clock_format_date_long,
    InsertFormat.DATE_SHORT.id to ImeR.string.ime_clock_format_date_short,
    InsertFormat.HIJRI.id to ImeR.string.ime_clock_format_hijri,
    InsertFormat.TIME.id to ImeR.string.ime_clock_format_time,
    ClockTemplate.Token.TIME_12.text to R.string.clock_token_time_12,
    ClockTemplate.Token.TIME_24.text to R.string.clock_token_time_24,
    InsertFormat.DATE_TIME.id to ImeR.string.ime_clock_format_date_time,
    InsertFormat.TIME_PLACE.id to ImeR.string.ime_clock_format_time_place,
    InsertFormat.ISO.id to ImeR.string.ime_clock_format_iso,
    InsertFormat.DISCORD.id to ImeR.string.ime_clock_format_discord,
    InsertFormat.UNIX.id to ImeR.string.ime_clock_format_unix,
)

@StringRes
private fun keyFormatLabel(format: String): Int? = KEY_FORMATS.firstOrNull { it.first == format }?.second

/** A key's tool by name, with the format a Timestamp key types. */
@Composable
internal fun keyToolName(action: KeyAction.Tool): String {
    val tool = stringResource(toolTitle(action.tool))
    val format = action.format?.takeIf { action.tool == ToolbarTool.TIMESTAMP } ?: return tool
    val name = keyFormatLabel(format)?.let { stringResource(it) } ?: clockTemplateLabel(format)
    return "$tool · $name"
}

/**
 * The question after "which tool" for the one tool that has one: the
 * Timestamp tool's format. Any other tool is the whole answer.
 */
@Stable
internal class KeyToolStep(private val formatNames: Map<String, String>) {

    internal class Asking(
        val current: String?,
        val onDismiss: () -> Unit,
        val done: (KeyAction.Tool, (String) -> String) -> Unit,
    )

    internal var asking by mutableStateOf<Asking?>(null)

    /**
     * Finishes [tool] for a key that had [current], at once or after the
     * format is picked. [done] gets the action, and what a label becomes: a
     * format's name where there was none, so three dates in one popup are told
     * apart, or where the label was the last format's name.
     */
    fun finish(
        tool: ToolbarTool,
        current: KeyAction?,
        onDismiss: () -> Unit = {},
        done: (KeyAction.Tool, (String) -> String) -> Unit,
    ) {
        if (tool == ToolbarTool.TIMESTAMP) {
            asking = Asking((current as? KeyAction.Tool)?.takeIf { it.tool == tool }?.format, onDismiss, done)
        } else {
            done(KeyAction.Tool(tool), relabel(null))
        }
    }

    internal fun relabel(format: String?): (String) -> String = { old ->
        val name = formatNames[format].orEmpty()
        if (old.isBlank() || old in formatNames.values) name else old
    }
}

/** A [KeyToolStep], with its dialog drawn here while it asks. */
@Composable
internal fun rememberKeyToolStep(): KeyToolStep {
    val names = KEY_FORMATS.associate { (choice, label) -> choice to stringResource(label) }
    val step = remember(names) { KeyToolStep(names) }
    step.asking?.let { asking ->
        TimeFormatPickerDialog(
            current = asking.current,
            onDismiss = {
                step.asking = null
                asking.onDismiss()
            },
            onPick = { format ->
                step.asking = null
                asking.done(KeyAction.Tool(ToolbarTool.TIMESTAMP, format = format), step.relabel(format))
            },
        )
    }
    return step
}

private const val EXAMPLE_TEMPLATE = "{city}: {time}"
private const val EXAMPLE_AHEAD_MS = 3 * 60 * 60 * 1000L
