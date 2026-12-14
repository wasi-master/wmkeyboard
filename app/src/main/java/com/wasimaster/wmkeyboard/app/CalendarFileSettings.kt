package com.wasimaster.wmkeyboard.app

import android.content.Context
import android.net.Uri
import com.wasimaster.wmkeyboard.core.ui.pluralStringResource
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.core.util.safeQuantityString
import com.wasimaster.wmkeyboard.core.util.AppToast as Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.common.R as CommonR
import com.wasimaster.wmkeyboard.core.tools.DeviceCalendar
import com.wasimaster.wmkeyboard.core.tools.DeviceCalendarInfo
import com.wasimaster.wmkeyboard.core.tools.calendar.CalendarFiles
import com.wasimaster.wmkeyboard.core.tools.calendar.Ics
import com.wasimaster.wmkeyboard.core.tools.calendar.IcsFile
import com.wasimaster.wmkeyboard.core.util.readBytesCapped
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A calendar to pick, and why the list is up. */
private sealed interface PickCalendar {
    val calendars: List<DeviceCalendarInfo>

    data class ToImport(val file: IcsFile, override val calendars: List<DeviceCalendarInfo>) : PickCalendar
    data class ToExport(override val calendars: List<DeviceCalendarInfo>) : PickCalendar
}

/**
 * The calendar tool's .ics files (#1789): one read into a calendar on the phone, or a calendar
 * saved as one. It is the phone's calendars either way; WM Calendar keeps its own files.
 */
@Composable
internal fun CalendarFilesGroup() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var picking by remember { mutableStateOf<PickCalendar?>(null) }
    var exporting by remember { mutableStateOf<DeviceCalendarInfo?>(null) }
    /** "12 of 340" while an import runs; null while nothing does. */
    var progress by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var busy by remember { mutableStateOf(false) }

    fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_LONG).show()

    val open = rememberLauncherForActivityResult(OpenDocumentAt(PickerPlaces.CALENDAR_IMPORT)) { uri ->
        PickerPlaces.remember(context, PickerPlaces.CALENDAR_IMPORT, uri)
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            busy = true
            val (file, calendars) = withContext(Dispatchers.IO) { readCalendarFile(context, uri) to DeviceCalendar.writableCalendars(context) }
            busy = false
            when {
                file == null -> toast(context.getString(R.string.tooldetail_calendar_import_unreadable))
                file.events.isEmpty() -> toast(context.getString(R.string.tooldetail_calendar_import_empty))
                calendars.isEmpty() -> toast(context.getString(R.string.tooldetail_calendar_files_no_calendar))
                else -> picking = PickCalendar.ToImport(file, calendars)
            }
        }
    }
    val create = rememberLauncherForActivityResult(CreateDocumentAt(Ics.MIME_TYPE, PickerPlaces.CALENDAR_EXPORT)) { uri ->
        PickerPlaces.remember(context, PickerPlaces.CALENDAR_EXPORT, uri)
        val calendar = exporting
        exporting = null
        if (uri == null || calendar == null) return@rememberLauncherForActivityResult
        scope.launch {
            busy = true
            val count = withContext(Dispatchers.IO) { writeCalendarFile(context, uri, calendar) }
            busy = false
            toast(
                if (count == null) {
                    context.getString(R.string.tooldetail_calendar_export_failed)
                } else {
                    context.resources.safeQuantityString(R.plurals.tooldetail_calendar_exported, count, count)
                },
            )
        }
    }

    fun startImport() = open.launch(CALENDAR_FILE_TYPES)

    fun startExport(calendar: DeviceCalendarInfo) {
        exporting = calendar
        create.launch(calendarFileName(calendar))
    }

    fun chooseExport() {
        scope.launch {
            val calendars = withContext(Dispatchers.IO) { DeviceCalendar.readableCalendars(context) }
            when (calendars.size) {
                0 -> toast(context.getString(R.string.tooldetail_calendar_files_no_calendar))
                1 -> startExport(calendars.single())
                else -> picking = PickCalendar.ToExport(calendars)
            }
        }
    }

    val allowWrite = rememberDisclosedPermissionRequest(PermissionDisclosures.CALENDAR_WRITE) {
        if (DeviceCalendar.canWrite(context)) startImport()
    }
    val allowRead = rememberDisclosedPermissionRequest(PermissionDisclosures.CALENDAR) { chooseExport() }

    SettingsGroup(
        stringResource(R.string.tooldetail_calendar_files_group),
        info = stringResource(R.string.tooldetail_calendar_files_info),
        level = SettingLevel.STANDARD,
    ) {
        item {
            val done = progress
            WmRow(
                title = stringResource(R.string.tooldetail_calendar_import_title),
                subtitle = if (done == null) {
                    stringResource(R.string.tooldetail_calendar_import_subtitle)
                } else {
                    stringResource(R.string.tooldetail_calendar_import_progress, done.first, done.second)
                },
                icon = SettingsRowIcons[R.string.tooldetail_calendar_import_title],
                highlightKey = R.string.tooldetail_calendar_import_title,
                enabled = !busy,
                onClick = { if (DeviceCalendar.canWrite(context) && DeviceCalendar.canRead(context)) startImport() else allowWrite() },
            )
        }
        item {
            WmRow(
                title = stringResource(R.string.tooldetail_calendar_export_title),
                subtitle = stringResource(R.string.tooldetail_calendar_export_subtitle),
                icon = SettingsRowIcons[R.string.tooldetail_calendar_export_title],
                highlightKey = R.string.tooldetail_calendar_export_title,
                enabled = !busy,
                onClick = { if (DeviceCalendar.canRead(context)) chooseExport() else allowRead() },
            )
        }
    }

    val pick = picking ?: return
    CalendarPickDialog(pick, onDismiss = { picking = null }) { calendar ->
        picking = null
        when (pick) {
            is PickCalendar.ToExport -> startExport(calendar)
            is PickCalendar.ToImport -> scope.launch {
                busy = true
                // Not stopped halfway when the page is left: the work has no pause in it to stop at.
                val result = withContext(Dispatchers.IO) {
                    CalendarFiles.addTo(context.applicationContext, calendar.id, pick.file) { done, of -> progress = done to of }
                }
                progress = null
                busy = false
                val res = context.resources
                toast(
                    buildList {
                        add(res.safeQuantityString(R.plurals.tooldetail_calendar_imported, result.added, result.added))
                        if (result.already > 0) add(res.safeQuantityString(R.plurals.tooldetail_calendar_import_already, result.already, result.already))
                        if (result.failed > 0) add(res.safeQuantityString(R.plurals.tooldetail_calendar_import_failed, result.failed, result.failed))
                    }.joinToString(" "),
                )
            }
        }
    }
}

@Composable
private fun CalendarPickDialog(pick: PickCalendar, onDismiss: () -> Unit, onPick: (DeviceCalendarInfo) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(CommonR.string.common_cancel)) } },
        title = {
            Text(
                when (pick) {
                    is PickCalendar.ToImport ->
                        pluralStringResource(R.plurals.tooldetail_calendar_import_pick, pick.file.events.size, pick.file.events.size)
                    is PickCalendar.ToExport -> stringResource(R.string.tooldetail_calendar_export_pick)
                },
            )
        },
        text = {
            LazyColumn(Modifier.heightIn(max = 360.dp)) {
                items(pick.calendars, key = { it.id }) { calendar ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onPick(calendar) }
                            .padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .size(12.dp)
                                .background(if (calendar.color != 0) Color(calendar.color) else MaterialTheme.colorScheme.primary, CircleShape),
                        )
                        Column {
                            Text(calendar.name.ifBlank { calendar.account }, style = MaterialTheme.typography.bodyLarge)
                            if (calendar.account.isNotBlank() && calendar.account != calendar.name) {
                                Text(
                                    calendar.account,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        },
    )
}

/** Providers call an .ics many things, and some nothing at all. */
private val CALENDAR_FILE_TYPES = arrayOf("text/*", "application/ics", "application/x-ics", "application/octet-stream")

private fun readCalendarFile(context: Context, uri: Uri): IcsFile? =
    runCatching { context.contentResolver.readBytesCapped(uri)?.let(CalendarFiles::read) }.getOrNull()

/** How many events went into [uri], or null when it could not be written. */
private fun writeCalendarFile(context: Context, uri: Uri, calendar: DeviceCalendarInfo): Int? = runCatching {
    val export = CalendarFiles.export(context, calendar.id, calendar.name) ?: return null
    val out = context.contentResolver.openOutputStream(uri, "wt") ?: return null
    out.use { it.write(export.bytes) }
    export.events
}.getOrNull()

private fun calendarFileName(calendar: DeviceCalendarInfo): String =
    calendar.name.ifBlank { "calendar" }.map { if (it in "\\/:*?\"<>|") '_' else it }.joinToString("").take(60) + "." + Ics.FILE_EXTENSION
