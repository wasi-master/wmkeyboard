package com.wasimaster.wmkeyboard.app

import com.wasimaster.wmkeyboard.core.notes.searchedText
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.ime.R as ImeR
import com.wasimaster.wmkeyboard.app.lock.AppLockStatus
import com.wasimaster.wmkeyboard.app.lock.AppLockTargets
import com.wasimaster.wmkeyboard.app.lock.LocalAppLock
import com.wasimaster.wmkeyboard.core.ui.pluralStringResource
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.core.util.safeQuantityString
import com.wasimaster.wmkeyboard.core.util.safeString
import com.wasimaster.wmkeyboard.common.R as CommonR
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Alarm
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Add
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Check
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Close
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Delete
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Edit
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.DeleteForever
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Inventory2
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Label
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Lock
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.MoreVert
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.PushPin
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Restore
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Search
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.SwapVert
import com.wasimaster.wmkeyboard.core.notes.Note
import com.wasimaster.wmkeyboard.core.notes.NoteFiles
import com.wasimaster.wmkeyboard.core.notes.NoteFilter
import com.wasimaster.wmkeyboard.core.notes.NoteShelf
import com.wasimaster.wmkeyboard.core.notes.NoteSort
import com.wasimaster.wmkeyboard.core.notes.NoteStore
import com.wasimaster.wmkeyboard.core.notes.NoteTag
import com.wasimaster.wmkeyboard.core.notes.NoteTagPalette
import com.wasimaster.wmkeyboard.core.settings.NoteBarButton
import com.wasimaster.wmkeyboard.core.settings.NoteEditorKind
import com.wasimaster.wmkeyboard.core.settings.NoteStickyHeadings
import com.wasimaster.wmkeyboard.core.settings.NotesPanelLayout
import com.wasimaster.wmkeyboard.core.settings.NotesPanelStart
import com.wasimaster.wmkeyboard.core.settings.NotesSettings
import com.wasimaster.wmkeyboard.core.settings.SettingsDefaults
import com.wasimaster.wmkeyboard.core.settings.SettingsRepository
import com.wasimaster.wmkeyboard.core.util.readBytesCapped
import com.wasimaster.wmkeyboard.core.util.requireInputStream
import com.wasimaster.wmkeyboard.core.util.requireOutputStream
import com.wasimaster.wmkeyboard.core.util.runCancellable
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/*
 * The Notes tool's screens in the settings app (#560): the list with its
 * search, tags and bulk actions; the tag manager; the trash; and the tool's
 * own settings page. The editor is in NotesEditorScreen.kt.
 *
 * All of them open the same file the keyboard writes, `notes/notes.json`,
 * through [NoteStore], and re-read it when the screen comes back to the
 * foreground: a note written on the keyboard is here when the user returns.
 */

internal const val NOTES_ROUTE = "notes"
internal const val NOTES_TAGS_ROUTE = "notes/tags"
internal const val NOTES_TRASH_ROUTE = "notes/trash"

/** The editor's route; 0 is a note that does not exist yet, which the Add button opens. */
internal fun noteEditRoute(noteId: Long): String = "notes/edit/$noteId"

/**
 * The notes file as a screen sees it: the store, and snapshots of its lists
 * that recompose the screen when a mutation goes through.
 */
@Stable
internal class NotesScreenState(val store: NoteStore) {
    var active by mutableStateOf<List<Note>>(emptyList())
    var archived by mutableStateOf<List<Note>>(emptyList())
    var trash by mutableStateOf<List<Note>>(emptyList())
    var tags by mutableStateOf<List<NoteTag>>(emptyList())

    fun refresh() {
        active = store.items(NoteFilter(NoteShelf.ACTIVE))
        archived = store.items(NoteFilter(NoteShelf.ARCHIVED))
        trash = store.items(NoteFilter(NoteShelf.TRASH))
        tags = store.tags()
    }

    /** Runs [block] against the store off the main thread, saves, and republishes. */
    suspend fun mutate(block: (NoteStore) -> Unit) {
        withContext(Dispatchers.IO) {
            block(store)
            store.save()
        }
        refresh()
    }
}

/**
 * Opens the notes file off the main thread, once per screen, and re-reads it
 * whenever the screen resumes, since the keyboard writes the same file.
 */
@Composable
internal fun rememberNotesState(settings: LiveSettings): NotesScreenState? {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf<NotesScreenState?>(null) }
    val trashDays = settings.watch { it.notes.trashDays }
    LaunchedEffect(Unit) {
        val store = withContext(Dispatchers.IO) {
            NoteStore(File(context.filesDir, NoteStore.FILE_PATH)).also { s ->
                // Pictures no note shows any more (#1586), once they are a couple of days old.
                val all = s.items(NoteFilter(NoteShelf.ACTIVE)) + s.items(NoteFilter(NoteShelf.ARCHIVED)) + s.items(NoteFilter(NoteShelf.TRASH))
                // Not while a note can't be opened (#560): its pictures are named in text this phone can't read.
                if (all.none { it.unreadable }) {
                    com.wasimaster.wmkeyboard.core.notes.NoteAttachments.sweep(context.filesDir, all.asSequence().map { it.body })
                }
            }
        }
        state = NotesScreenState(store).also { it.refresh() }
    }
    LaunchedEffect(state, trashDays) {
        val s = state ?: return@LaunchedEffect
        s.store.trashRetentionMillis = trashDays * DAY_MS
        s.refresh()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        val s = state ?: return@LifecycleEventEffect
        scope.launch {
            val changed = withContext(Dispatchers.IO) { s.store.reloadIfChanged() }
            if (changed) s.refresh()
        }
    }
    return state
}

private const val DAY_MS = 24L * 60 * 60 * 1000

/** The folder an Obsidian export keeps to, so it never writes among the vault's own notes. */
private const val VAULT_FOLDER = "WM Keyboard"

/**
 * Which notes the list screen shows, besides the tag filter. [COMING_UP] is
 * the notes with a reminder ahead, soonest first (#1540), there only while
 * the assistant's reminders are on.
 */
private enum class NotesView { ALL, PINNED, COMING_UP, ARCHIVED, UNTAGGED }

/**
 * Opens [note], asking for the fingerprint first when it is locked and the
 * Notes screen itself did not already ask on the way in. The bare prompt, not
 * a target's: there is no [AppLockTargets] entry per note, and passing one
 * note's lock must not open every locked screen.
 */
@Composable
internal fun rememberLockedNoteOpener(onOpen: (Note) -> Unit, onError: (Int) -> Unit): (Note) -> Unit {
    val appLock = LocalAppLock.current
    val config by appLock.config.collectAsStateWithLifecycle()
    val status by appLock.status.collectAsStateWithLifecycle()
    val screenGuarded = config?.let { it.enabled && "screen_notes" in it.lockedTargets } == true &&
        status == AppLockStatus.READY
    return { note ->
        when {
            // Sealed under a key this phone does not have (#560): nothing to open.
            note.unreadable -> onError(R.string.notes_unreadable_toast)
            !note.locked -> onOpen(note)
            screenGuarded -> { NoteUnlockPass.grant(note.id); onOpen(note) }
            else -> appLock.authenticate { result ->
                if (result.succeeded) {
                    NoteUnlockPass.grant(note.id)
                    onOpen(note)
                } else if (result.explains) {
                    onError(result.message)
                }
            }
        }
    }
}

/**
 * Hands a fingerprint already asked for by [rememberLockedNoteOpener] to the
 * editor route it opens, so the editor's own gate does not ask a second time.
 * One use: the editor takes the pass on arrival, and the next visit asks again.
 */
internal object NoteUnlockPass {
    private val granted = mutableSetOf<Long>()

    fun grant(id: Long) = synchronized(granted) { granted += id }

    fun take(id: Long): Boolean = synchronized(granted) { granted.remove(id) }
}

// ---- the list ----

/** Tools › Notes: every note, searched, filtered by tag, and acted on in bulk. */
@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
internal fun NotesListScreen(
    repository: SettingsRepository,
    settings: LiveSettings,
    onNavigate: (String) -> Unit,
) {
    val state = rememberNotesState(settings) ?: return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = LocalSettingsSnackbar.current
    var query by rememberSaveable { mutableStateOf("") }
    var view by rememberSaveable { mutableStateOf(NotesView.ALL) }
    var tagFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var selected by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var message by remember { mutableStateOf<String?>(null) }
    var sortMenu by remember { mutableStateOf(false) }
    val sort = settings.watch { it.notes.sort }
    // The alarm on a note with a deadline or birthday ahead (#1293).
    val reminderMarks = settings.watch { it.notes.assist.enabled && it.notes.assist.reminders }
    val markdown = settings.watch { it.notes.renderMarkdown }
    val tagColours = remember(state.tags) { state.tags.associate { it.name.lowercase(Locale.ROOT) to it.colour } }
    // Coming up (#1540) rides on the assistant's reminders; with them off it is All.
    val shownView = if (view == NotesView.COMING_UP && !reminderMarks) NotesView.ALL else view
    // Each note's dates are found once per edit, off the main thread; the
    // reminders they make are worked out again each time, since they hang on the clock.
    val comingUpIndex = remember { com.wasimaster.wmkeyboard.core.notes.assist.NoteComingUp() }
    val comingUp by produceState<List<com.wasimaster.wmkeyboard.core.notes.assist.ComingUpEntry>?>(null, shownView, state.active) {
        value = if (shownView == NotesView.COMING_UP) {
            withContext(Dispatchers.Default) { comingUpIndex.entriesNow(state.active, System.currentTimeMillis()) }
        } else {
            null
        }
    }

    val shown = remember(state.active, state.archived, shownView, tagFilter, query, sort) {
        val base = when (shownView) {
            NotesView.ALL, NotesView.COMING_UP -> state.active
            NotesView.PINNED -> state.active.filter { it.pinned }
            NotesView.ARCHIVED -> state.archived
            NotesView.UNTAGGED -> state.active.filter { it.tags.isEmpty() }
        }
        val tagged = tagFilter?.let { tag -> base.filter { it.hasTag(tag) } } ?: base
        val needle = query.trim()
        val sorted = tagged.sortedWith(noteComparator(sort))
        if (needle.isEmpty()) {
            sorted
        } else {
            // What was typed first, then other forms of its words.
            com.wasimaster.wmkeyboard.core.text.StemMatch.literalFirst(
                sorted,
                literal = { note ->
                    note.displayTitle().contains(needle, ignoreCase = true) ||
                        note.tags.any { it.contains(needle, ignoreCase = true) } ||
                        (!note.locked && note.body.contains(needle, ignoreCase = true))
                },
                stemmed = com.wasimaster.wmkeyboard.core.engine.SearchStems.matcher(null, needle) {
                    it.searchedText(lockedBodies = false)
                },
            )
        }
    }
    val selecting = selected.isNotEmpty()
    BackHandler(enabled = selecting) { selected = emptySet() }

    val openNote = rememberLockedNoteOpener(
        onOpen = { onNavigate(noteEditRoute(it.id)) },
        onError = { message = context.getString(it) },
    )

    // ---- export and import ----
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(NoteFiles.ZIP_MIME)) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val notes = (state.active + state.archived).filterNot { it.locked }
        scope.launch {
            val count = withContext(Dispatchers.IO) {
                runCancellable {
                    // The notes' pictures go in an attachments/ folder beside them (#1586).
                    val files = context.filesDir
                    context.contentResolver.requireOutputStream(uri).use {
                        NoteFiles.writeZip(notes, NoteFiles.Format.MARKDOWN, it) { ref -> com.wasimaster.wmkeyboard.core.notes.NoteAttachments.file(files, ref) }
                    }
                    notes.size
                }.getOrNull()
            }
            message = if (count == null) {
                context.getString(R.string.notes_export_error)
            } else {
                context.resources.safeQuantityString(R.plurals.notes_exported_count, count, count)
            }
        }
    }
    val vaultLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val notes = (state.active + state.archived).filterNot { it.locked }
        scope.launch {
            val count = withContext(Dispatchers.IO) {
                runCancellable { writeNotesToVault(context, uri, notes) }.getOrNull()
            }
            message = if (count == null) {
                context.getString(R.string.notes_export_error)
            } else {
                context.resources.safeQuantityString(R.plurals.notes_exported_count, count, count)
            }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch { message = importNotes(context, state, uris) }
    }

    RegisterPinned {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text(stringResource(R.string.notes_search_hint)) },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                trailingIcon = if (query.isNotEmpty()) {
                    {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Outlined.Close, contentDescription = stringResource(CommonR.string.common_clear))
                        }
                    }
                } else {
                    null
                },
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(
                    modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()).padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    for (v in NotesView.entries) {
                        if (v == NotesView.COMING_UP && !reminderMarks) continue
                        FilterChip(
                            selected = shownView == v,
                            onClick = { view = v },
                            label = { Text(stringResource(v.labelRes())) },
                        )
                    }
                    for (tag in state.tags) {
                        FilterChip(
                            selected = tagFilter.equals(tag.name, ignoreCase = true),
                            onClick = { tagFilter = if (tagFilter.equals(tag.name, ignoreCase = true)) null else tag.name },
                            label = { Text(tag.name) },
                            leadingIcon = { TagSwatch(tag.colour, 10.dp) },
                        )
                    }
                }
                Box {
                    IconButton(onClick = { sortMenu = true }) {
                        Icon(Icons.Outlined.SwapVert, contentDescription = stringResource(R.string.notes_sort_desc))
                    }
                    DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                        for (option in NoteSort.entries) {
                            DropdownMenuItem(
                                text = { Text(stringResource(option.labelRes())) },
                                trailingIcon = if (option == sort) ({ Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }) else null,
                                onClick = {
                                    sortMenu = false
                                    scope.launch { repository.setNotesSort(option) }
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    if (!selecting) {
        RegisterAddFab(stringResource(R.string.notes_add_action)) { onNavigate(noteEditRoute(0)) }
    } else {
        RegisterDock {
            BulkActionBar(
                state = state,
                selected = selected,
                onClear = { selected = emptySet() },
                onSelectAll = { selected = shown.map { it.id }.toSet() },
                onError = { message = context.getString(it) },
                onTrashed = { count ->
                    val ids = selected.toList()
                    selected = emptySet()
                    snackbar?.undo(
                        context.resources.safeQuantityString(R.plurals.notes_trashed_count_snackbar, count, count),
                        context.getString(CommonR.string.common_undo),
                    ) { scope.launch { state.mutate { s -> ids.forEach { s.restore(it) } } } }
                },
            )
        }
    }

    val noteRow: @Composable (Note, String?) -> Unit = { note, dueText ->
        NoteListRow(
            note = note,
            tagColours = tagColours,
            reminderMark = reminderMarks,
            markdown = markdown,
            selecting = selecting,
            checked = note.id in selected,
            onClick = {
                if (selecting) selected = selected.toggle(note.id) else openNote(note)
            },
            onLongClick = { selected = selected.toggle(note.id) },
            onPin = { scope.launch { state.mutate { s -> s.setPinned(note.id, !note.pinned) } } },
            onArchive = { scope.launch { state.mutate { s -> s.setArchived(note.id, !note.archived) } } },
            onTrash = {
                scope.launch { state.mutate { s -> s.trash(note.id) } }
                snackbar?.undo(
                    context.resources.safeQuantityString(R.plurals.notes_trashed_count_snackbar, 1, 1),
                    context.getString(CommonR.string.common_undo),
                ) { scope.launch { state.mutate { s -> s.restore(note.id) } } }
            },
            dueText = dueText,
        )
    }
    val upcoming = comingUp
    if (shownView == NotesView.COMING_UP) {
        // Soonest first, under the day each falls on (#1540), narrowed by the tag and the search.
        val ids = remember(shown) { shown.mapTo(HashSet()) { it.id } }
        val entries = upcoming?.filter { it.note.id in ids }
        when {
            entries == null -> CaptionText(stringResource(R.string.notes_coming_up_reading))
            entries.isEmpty() -> CaptionText(
                if (query.isNotBlank()) stringResource(R.string.notes_empty_search, query.trim()) else stringResource(R.string.notes_empty_coming_up),
            )
            else -> {
                val zone = java.util.TimeZone.getDefault()
                val now = System.currentTimeMillis()
                val byDay = remember(entries) {
                    entries.groupBy { com.wasimaster.wmkeyboard.core.notes.assist.NoteReminders.dayStart(it.reminder.startMillis, zone) }
                }
                for ((day, dayEntries) in byDay) {
                    SettingsGroup(comingUpDayTitle(context, day, now, zone)) {
                        for (entry in dayEntries) {
                            item(key = entry.note.id) { noteRow(entry.note, comingUpLine(context, entry.reminder)) }
                        }
                    }
                }
            }
        }
    } else if (shown.isEmpty()) {
        CaptionText(
            when {
                query.isNotBlank() -> stringResource(R.string.notes_empty_search, query.trim())
                shownView == NotesView.ARCHIVED -> stringResource(R.string.notes_empty_archived)
                tagFilter != null || shownView != NotesView.ALL -> stringResource(R.string.notes_empty_filter)
                else -> stringResource(R.string.notes_empty)
            },
        )
    } else {
        SettingsGroup {
            for (note in shown) {
                item(key = note.id) { noteRow(note, null) }
            }
        }
    }

    SettingsGroup {
        item {
            NavRow(
                R.string.notes_tags_title,
                subtitle = pluralStringResource(R.plurals.notes_tags_count, state.tags.size, state.tags.size),
                route = NOTES_TAGS_ROUTE,
            ) { onNavigate(NOTES_TAGS_ROUTE) }
        }
        item {
            NavRow(
                R.string.notes_trash_title,
                subtitle = pluralStringResource(R.plurals.notes_count, state.trash.size, state.trash.size),
                route = NOTES_TRASH_ROUTE,
            ) { onNavigate(NOTES_TRASH_ROUTE) }
        }
    }
    SettingsGroup(stringResource(R.string.notes_files_group)) {
        item {
            ActionRow(
                R.string.notes_export_all_action,
                subtitle = stringResource(R.string.notes_export_all_subtitle),
                action = stringResource(R.string.notes_export_button),
                enabled = state.active.isNotEmpty() || state.archived.isNotEmpty(),
            ) {
                val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
                exportLauncher.launch("wmkeyboard-notes-$stamp.zip")
            }
        }
        item {
            ActionRow(
                R.string.notes_vault_action,
                subtitle = stringResource(R.string.notes_vault_subtitle),
                action = stringResource(R.string.notes_export_button),
                enabled = state.active.isNotEmpty() || state.archived.isNotEmpty(),
            ) {
                vaultLauncher.launch(null)
            }
        }
        item {
            ActionRow(
                R.string.notes_import_action,
                subtitle = stringResource(R.string.notes_import_subtitle),
                action = stringResource(R.string.notes_import_button),
            ) {
                importLauncher.launch(arrayOf("text/plain", "text/markdown", "text/x-markdown", NoteFiles.ZIP_MIME, "application/octet-stream"))
            }
        }
    }

    message?.let { text ->
        AlertDialog(
            onDismissRequest = { message = null },
            confirmButton = { TextButton(onClick = { message = null }) { Text(stringResource(CommonR.string.common_ok)) } },
            text = { Text(text) },
        )
    }
}

private fun Set<Long>.toggle(id: Long): Set<Long> = if (id in this) this - id else this + id

/** Pinned first, then the chosen order; the store's own rule, applied to a list the screen filtered. */
private fun noteComparator(sort: NoteSort): Comparator<Note> {
    val pinnedFirst = compareByDescending<Note> { it.pinned }
    return when (sort) {
        NoteSort.UPDATED -> pinnedFirst.thenByDescending { it.updatedAt }
        NoteSort.CREATED -> pinnedFirst.thenByDescending { it.createdAt }
        NoteSort.TITLE -> pinnedFirst.thenBy { it.displayTitle().lowercase(Locale.ROOT) }.thenByDescending { it.updatedAt }
    }
}

/** A Coming up day's heading (#1540): Today and Tomorrow by name, then the weekday and date. */
private fun comingUpDayTitle(context: android.content.Context, day: Long, now: Long, zone: java.util.TimeZone): String {
    val today = com.wasimaster.wmkeyboard.core.notes.assist.NoteReminders.dayStart(now, zone)
    val tomorrow = com.wasimaster.wmkeyboard.core.notes.assist.NoteReminders.dayStart(today + DAY_MS + DAY_MS / 2, zone)
    return if (day == today || day == tomorrow) {
        android.text.format.DateUtils.getRelativeTimeSpanString(day, today, android.text.format.DateUtils.DAY_IN_MILLIS).toString()
    } else {
        android.text.format.DateUtils.formatDateTime(
            context,
            day,
            android.text.format.DateUtils.FORMAT_SHOW_WEEKDAY or android.text.format.DateUtils.FORMAT_ABBREV_WEEKDAY or
                android.text.format.DateUtils.FORMAT_SHOW_DATE or android.text.format.DateUtils.FORMAT_ABBREV_MONTH,
        )
    }
}

/** Under a Coming up row: the time, when the note gave one, and the line the date is on. */
private fun comingUpLine(context: android.content.Context, reminder: com.wasimaster.wmkeyboard.core.notes.assist.NoteReminder): String =
    if (reminder.allDay) {
        reminder.title
    } else {
        android.text.format.DateUtils.formatDateTime(context, reminder.startMillis, android.text.format.DateUtils.FORMAT_SHOW_TIME) + " · " + reminder.title
    }

private fun NotesView.labelRes(): Int = when (this) {
    NotesView.ALL -> R.string.notes_filter_all
    NotesView.PINNED -> R.string.notes_filter_pinned
    NotesView.COMING_UP -> R.string.notes_filter_coming_up
    NotesView.ARCHIVED -> R.string.notes_filter_archived
    NotesView.UNTAGGED -> R.string.notes_filter_untagged
}

internal fun NoteSort.labelRes(): Int = when (this) {
    NoteSort.UPDATED -> R.string.tooldetail_notes_sort_updated_label
    NoteSort.CREATED -> R.string.tooldetail_notes_sort_created_label
    NoteSort.TITLE -> R.string.tooldetail_notes_sort_title_label
}

/**
 * Writes [notes] into a [VAULT_FOLDER] folder of the picked vault, one Markdown
 * file each. A note whose file is already there overwrites it, so a second export
 * updates the first rather than doubling it; a note renamed since gets a new file
 * and the old one stays, since a file here may hold edits made in the vault.
 */
private fun writeNotesToVault(context: android.content.Context, tree: Uri, notes: List<Note>): Int {
    val resolver = context.contentResolver
    val root = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
    val folder = childDocuments(context, tree, DocumentsContract.getDocumentId(root))[VAULT_FOLDER]
        ?: requireNotNull(DocumentsContract.createDocument(resolver, root, DocumentsContract.Document.MIME_TYPE_DIR, VAULT_FOLDER))
    val existing = childDocuments(context, tree, DocumentsContract.getDocumentId(folder))
    val taken = HashSet<String>()
    val pictures = copyPicturesToVault(context, tree, root, folder, notes)
    for (note in notes) {
        val name = NoteFiles.fileName(note, NoteFiles.Format.MARKDOWN, taken)
        val file = existing[name]
            ?: requireNotNull(DocumentsContract.createDocument(resolver, folder, NoteFiles.Format.MARKDOWN.mimeType, name))
        val text = NoteFiles.toObsidian(note) { picture -> pictures[picture] }
        resolver.requireOutputStream(file, "wt").use { it.write(text.toByteArray()) }
    }
    return notes.size
}

/**
 * Copies the pictures [notes] show (#1586) into the vault's own attachment
 * folder, the one Obsidian's Files and links setting names in
 * `.obsidian/app.json` (the vault's top when it names none), and returns
 * each picture's address for the notes' links: relative to the notes'
 * folder for a `./` setting, from the vault's top otherwise, which
 * Obsidian resolves either way. A picture already there is left alone:
 * the names are random, so the same name is the same picture.
 */
private fun copyPicturesToVault(context: android.content.Context, tree: Uri, root: Uri, folder: Uri, notes: List<Note>): Map<String, String> {
    val names = notes.flatMapTo(sortedSetOf()) { com.wasimaster.wmkeyboard.core.notes.NoteAttachments.referenced(it.body) }
    if (names.isEmpty()) return emptyMap()
    val resolver = context.contentResolver
    val setting = vaultAttachmentSetting(context, tree, root)
    // Where the files go, as folders under the vault's top or the notes' folder, and the links' prefix.
    val fromNotes = setting.startsWith("./")
    val segments = setting.removePrefix("./").trim('/').split('/').filter { it.isNotBlank() && it != "." && it != ".." }
    var target = if (fromNotes) folder else root
    for (segment in segments) {
        target = childDocuments(context, tree, DocumentsContract.getDocumentId(target))[segment]
            ?: requireNotNull(DocumentsContract.createDocument(resolver, target, DocumentsContract.Document.MIME_TYPE_DIR, segment))
    }
    val prefix = segments.joinToString("") { "$it/" }
    val there = childDocuments(context, tree, DocumentsContract.getDocumentId(target))
    val out = HashMap<String, String>()
    for (name in names) {
        val file = com.wasimaster.wmkeyboard.core.notes.NoteAttachments.file(context.filesDir, name)?.takeIf { it.isFile } ?: continue
        if (name !in there) {
            val mime = when (name.substringAfterLast('.')) {
                "png" -> "image/png"
                "webp" -> "image/webp"
                else -> "image/jpeg"
            }
            val doc = DocumentsContract.createDocument(resolver, target, mime, name) ?: continue
            runCatching { resolver.requireOutputStream(doc, "w").use { sink -> file.inputStream().use { it.copyTo(sink) } } }.getOrNull() ?: continue
        }
        out[name] = (prefix + name).replace(" ", "%20")
    }
    return out
}

/** The vault's attachment folder setting from `.obsidian/app.json`, `/` (the vault's top) when there is none. */
private fun vaultAttachmentSetting(context: android.content.Context, tree: Uri, root: Uri): String {
    val config = childDocuments(context, tree, DocumentsContract.getDocumentId(root))[".obsidian"] ?: return "/"
    val app = childDocuments(context, tree, DocumentsContract.getDocumentId(config))["app.json"] ?: return "/"
    val text = runCatching { context.contentResolver.readBytesCapped(app)?.let { String(it) } }.getOrNull() ?: return "/"
    return runCatching { org.json.JSONObject(text).optString("attachmentFolderPath", "/") }.getOrNull()?.ifBlank { "/" } ?: "/"
}

/** The documents directly under [parentId], by display name. */
private fun childDocuments(context: android.content.Context, tree: Uri, parentId: String): Map<String, Uri> {
    val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentId)
    val columns = arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME)
    val found = HashMap<String, Uri>()
    context.contentResolver.query(children, columns, null, null, null)?.use { row ->
        while (row.moveToNext()) {
            found[row.getString(1)] = DocumentsContract.buildDocumentUriUsingTree(tree, row.getString(0))
        }
    }
    return found
}

/** Reads the picked files as notes; returns the sentence the dialog says about it. */
private suspend fun importNotes(context: android.content.Context, state: NotesScreenState, uris: List<Uri>): String {
    var imported = 0
    var duplicates = 0
    var skipped = 0
    var split = 0
    val existing = (state.active + state.archived).map { it.title.trim() to it.body.trim() }.toHashSet()
    val notes = withContext(Dispatchers.IO) {
        uris.flatMap { uri ->
            val name = WMFileTypes.displayName(context, uri)
            // A zip, such as this screen's own export: its notes, and the
            // pictures in its attachments folder kept beside them (#1586).
            if (name.endsWith(".zip", ignoreCase = true) || context.contentResolver.getType(uri) == NoteFiles.ZIP_MIME) {
                val files = context.filesDir
                val read = runCatching {
                    context.contentResolver.requireInputStream(uri).use { input ->
                        NoteFiles.readZip(input.buffered()) { picture, bytes ->
                            com.wasimaster.wmkeyboard.core.notes.NoteAttachments.adopt(files, picture, bytes)
                        }
                    }
                }.getOrNull()
                if (read == null) skipped++
                return@flatMap read.orEmpty()
            }
            if (!NoteFiles.isNoteFile(name)) {
                skipped++
                return@flatMap emptyList()
            }
            val bytes = runCatching { context.contentResolver.readBytesCapped(uri) }.getOrNull()
            if (bytes == null) {
                skipped++
                return@flatMap emptyList()
            }
            // A file longer than one note holds comes in as numbered parts.
            NoteFiles.fromTextParts(name, String(bytes)).also { if (it.size > 1) split++ }
        }
    }
    state.mutate { store ->
        for (note in notes) {
            if ((note.title.trim() to note.body.trim()) in existing) {
                duplicates++
                continue
            }
            store.add(note)
            imported++
        }
    }
    val lines = buildList {
        add(context.resources.safeQuantityString(R.plurals.notes_imported_count, imported, imported))
        if (duplicates > 0) add(context.resources.safeQuantityString(R.plurals.notes_import_duplicates, duplicates, duplicates))
        if (skipped > 0) add(context.resources.safeQuantityString(R.plurals.notes_import_skipped, skipped, skipped))
        if (split > 0) add(context.resources.safeQuantityString(R.plurals.notes_import_split, split, split))
    }
    return lines.joinToString("\n")
}

/** One note in the list: title, a preview (or "Locked note"), its tags and when it was edited. */
@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
private fun NoteListRow(
    note: Note,
    tagColours: Map<String, Int>,
    /** Whether a note with a deadline or birthday ahead wears an alarm (#1293). */
    reminderMark: Boolean,
    /** Whether the preview reads the note's Markdown or shows it as typed. */
    markdown: Boolean,
    selecting: Boolean,
    checked: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onPin: () -> Unit,
    onArchive: () -> Unit,
    onTrash: () -> Unit,
    /** Shown in place of when the note was edited: the Coming up list's time and line (#1540). */
    dueText: String? = null,
) {
    val title = note.displayTitle().ifEmpty { stringResource(R.string.notes_untitled) }
    // The same three things the selection bar does to many notes, for one.
    // A long swipe trashes outright: the trash keeps the note, and the undo
    // bar puts it back where it was.
    val trash = deleteSwipeAction(stringResource(R.string.notes_trash_action), onTrash)
    SwipeActionsRow(
        actions = listOf(
            SwipeAction(
                Icons.Outlined.PushPin,
                stringResource(if (note.pinned) R.string.notes_unpin_action else R.string.notes_pin_action),
                SwipeTone.ACCENT,
                onPin,
            ),
            SwipeAction(
                Icons.Outlined.Inventory2,
                stringResource(if (note.archived) R.string.notes_unarchive_action else R.string.notes_archive_action),
                onClick = onArchive,
            ),
            trash,
        ),
        fullSwipe = trash,
        // While picking notes the row is a checkbox, and a swipe is one more
        // thing a finger meant for the next tick could set off.
        enabled = !selecting,
    ) {
        Box(Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = onLongClick)) {
            WmRow(
                title = title,
                leading = if (selecting) ({ Checkbox(checked = checked, onCheckedChange = { onClick() }) }) else null,
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val due = reminderMark && !note.locked && remember(note.id, note.updatedAt) {
                            com.wasimaster.wmkeyboard.core.notes.assist.NoteReminders.upcoming(
                                com.wasimaster.wmkeyboard.core.notes.assist.NoteHighlights.find(note.body, note.updatedAt),
                                System.currentTimeMillis(),
                                limit = 1,
                            ).isNotEmpty()
                        }
                        if (due) Icon(Icons.Outlined.Alarm, contentDescription = stringResource(R.string.notes_has_reminder_desc), tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                        if (note.pinned) Icon(Icons.Outlined.PushPin, contentDescription = stringResource(R.string.notes_pinned_desc), modifier = Modifier.size(16.dp))
                        if (note.locked) Icon(Icons.Outlined.Lock, contentDescription = stringResource(R.string.notes_locked_desc), modifier = Modifier.size(16.dp))
                    }
                },
                trailingOnTitleLine = true,
                supporting = {
                    Column {
                        val preview = when {
                            note.unreadable -> stringResource(R.string.notes_unreadable_preview)
                            note.locked -> stringResource(R.string.notes_locked_preview)
                            else -> remember(note.body, note.title, markdown) { note.preview(lines = 2, markdown = markdown) }
                        }
                        if (preview.isNotBlank()) {
                            Text(
                                preview,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
                            Text(
                                dueText ?: relativeTime(note.updatedAt),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (dueText != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = if (dueText != null) Modifier.weight(1f, fill = false) else Modifier,
                            )
                            if (note.tags.isNotEmpty()) {
                                Spacer(Modifier.width(8.dp))
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    for (tag in note.tags) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            TagSwatch(tagColours[tag.lowercase(Locale.ROOT)] ?: 0, 8.dp)
                                            Spacer(Modifier.width(3.dp))
                                            Text(tag, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }
                    }
                },
                onClick = null,
            )
        }
    }
}

internal fun relativeTime(at: Long): String =
    android.text.format.DateUtils.getRelativeTimeSpanString(at, System.currentTimeMillis(), android.text.format.DateUtils.MINUTE_IN_MILLIS).toString()

/** A tag's colour as a dot; palette index 0 is the theme's own accent. */
@Composable
internal fun TagSwatch(colour: Int, size: androidx.compose.ui.unit.Dp) {
    Box(Modifier.size(size).clip(CircleShape).background(tagColour(colour)))
}

@Composable
internal fun tagColour(index: Int): Color {
    val safe = NoteTagPalette.clamp(index)
    return if (safe == 0) MaterialTheme.colorScheme.primary else Color(NoteTagPalette.ARGB[safe])
}

/** The bar under a selection: how many, and what to do with them all. */
@Composable
private fun BulkActionBar(
    state: NotesScreenState,
    selected: Set<Long>,
    onClear: () -> Unit,
    onSelectAll: () -> Unit,
    onError: (Int) -> Unit,
    onTrashed: (Int) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val appLock = LocalAppLock.current
    var more by remember { mutableStateOf(false) }
    var tagDialog by remember { mutableStateOf(false) }
    val notes = remember(selected, state.active, state.archived) { (state.active + state.archived).filter { it.id in selected } }
    val allPinned = notes.isNotEmpty() && notes.all { it.pinned }
    val allArchived = notes.isNotEmpty() && notes.all { it.archived }
    val allLocked = notes.isNotEmpty() && notes.all { it.locked }
    Surface(tonalElevation = 3.dp) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onClear) { Icon(Icons.Outlined.Close, contentDescription = stringResource(CommonR.string.common_cancel)) }
            Text(
                pluralStringResource(R.plurals.notes_selected_count, selected.size, selected.size),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { scope.launch { state.mutate { s -> selected.forEach { s.setPinned(it, !allPinned) } } } }) {
                Icon(Icons.Outlined.PushPin, contentDescription = stringResource(if (allPinned) R.string.notes_unpin_action else R.string.notes_pin_action))
            }
            IconButton(onClick = {
                scope.launch { state.mutate { s -> selected.forEach { s.setArchived(it, !allArchived) } } }
                onClear()
            }) {
                Icon(Icons.Outlined.Inventory2, contentDescription = stringResource(if (allArchived) R.string.notes_unarchive_action else R.string.notes_archive_action))
            }
            IconButton(onClick = { tagDialog = true }) { Icon(Icons.Outlined.Label, contentDescription = stringResource(R.string.notes_bulk_tag)) }
            IconButton(onClick = {
                val count = selected.size
                scope.launch { state.mutate { s -> selected.forEach { s.trash(it) } } }
                onTrashed(count)
            }) {
                Icon(Icons.Outlined.Delete, contentDescription = stringResource(R.string.notes_trash_action))
            }
            Box {
                IconButton(onClick = { more = true }) { Icon(Icons.Outlined.MoreVert, contentDescription = null) }
                DropdownMenu(expanded = more, onDismissRequest = { more = false }) {
                    DropdownMenuItem(text = { Text(stringResource(CommonR.string.common_select_all)) }, onClick = { more = false; onSelectAll() })
                    DropdownMenuItem(
                        text = { Text(stringResource(if (allLocked) R.string.notes_unlock_action else R.string.notes_lock_action)) },
                        onClick = {
                            more = false
                            val ids = selected.toList()
                            if (allLocked) {
                                // Taking the lock off is the one bulk action that needs the fingerprint.
                                appLock.authenticate { result ->
                                    if (result.succeeded) {
                                        scope.launch { state.mutate { s -> ids.forEach { s.setLocked(it, false) } } }
                                    } else if (result.explains) {
                                        onError(result.message)
                                    }
                                }
                            } else {
                                scope.launch { state.mutate { s -> ids.forEach { s.setLocked(it, true) } } }
                            }
                        },
                    )
                }
            }
        }
    }
    if (tagDialog) {
        TagPickDialog(
            tags = state.tags,
            title = pluralStringResource(R.plurals.notes_bulk_tag_title, selected.size, selected.size),
            onDismiss = { tagDialog = false },
            onPick = { name ->
                tagDialog = false
                scope.launch {
                    state.mutate { s ->
                        for (id in selected) {
                            val note = s.item(id) ?: continue
                            if (!note.hasTag(name)) s.setTags(id, note.tags + name)
                        }
                    }
                }
            },
        )
    }
}

/** Pick one tag, or type a new one, for the bulk Tag button. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TagPickDialog(tags: List<NoteTag>, title: String, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    var draft by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (tag in tags) {
                        AssistChip(onClick = { onPick(tag.name) }, label = { Text(tag.name) }, leadingIcon = { TagSwatch(tag.colour, 10.dp) })
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it.take(NoteStore.MAX_TAG_LENGTH) },
                    singleLine = true,
                    label = { Text(stringResource(R.string.notes_tag_add_hint)) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(enabled = draft.isNotBlank(), onClick = { onPick(draft.trim()) }) { Text(stringResource(CommonR.string.common_add)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(CommonR.string.common_cancel)) } },
    )
}

// ---- tags ----

/** Tools › Notes › Tags: rename (merging on a collision), recolour, remove. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun NoteTagsScreen(settings: LiveSettings) {
    val state = rememberNotesState(settings) ?: return
    val scope = rememberCoroutineScope()
    var adding by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<NoteTag?>(null) }
    var colouring by remember { mutableStateOf<NoteTag?>(null) }
    var removing by remember { mutableStateOf<NoteTag?>(null) }
    val counts = remember(state.active, state.archived, state.tags) {
        val all = state.active + state.archived
        state.tags.associate { tag -> tag.name to all.count { it.hasTag(tag.name) } }
    }
    RegisterAddFab(stringResource(R.string.notes_tag_add_action)) { adding = true }
    if (state.tags.isEmpty()) {
        CaptionText(stringResource(R.string.notes_tags_empty))
    } else {
        SettingsGroup {
            for (tag in state.tags) {
                // Keyed, so the open menu belongs to the tag rather than to
                // its place, and a removed tag closes out of the list.
                item(key = tag.name) {
                    var menu by remember { mutableStateOf(false) }
                    val count = counts[tag.name] ?: 0
                    WmRow(
                        title = tag.name,
                        subtitle = pluralStringResource(R.plurals.notes_tag_count, count, count),
                        leading = { TagSwatch(tag.colour, 14.dp) },
                        swipeActions = listOf(
                            SwipeAction(
                                Icons.Outlined.Edit,
                                stringResource(R.string.notes_tag_rename_action),
                            ) { renaming = tag },
                            deleteSwipeAction(stringResource(R.string.notes_tag_remove_action)) { removing = tag },
                        ),
                        trailing = {
                            Box {
                                IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, contentDescription = null) }
                                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                    DropdownMenuItem(text = { Text(stringResource(R.string.notes_tag_rename_action)) }, onClick = { menu = false; renaming = tag })
                                    DropdownMenuItem(text = { Text(stringResource(R.string.notes_tag_colour_title)) }, onClick = { menu = false; colouring = tag })
                                    DropdownMenuItem(text = { Text(stringResource(R.string.notes_tag_remove_action)) }, onClick = { menu = false; removing = tag })
                                }
                            }
                        },
                        onClick = { menu = true },
                    )
                }
            }
        }
    }
    if (adding || renaming != null) {
        val target = renaming
        TagNameDialog(
            initial = target?.name.orEmpty(),
            existing = state.tags,
            onDismiss = { adding = false; renaming = null },
        ) { name ->
            adding = false
            renaming = null
            scope.launch {
                state.mutate { s -> if (target == null) s.addTag(name) else s.renameTag(target.name, name) }
            }
        }
    }
    colouring?.let { tag ->
        AlertDialog(
            onDismissRequest = { colouring = null },
            title = { Text(stringResource(R.string.notes_tag_colour_title)) },
            text = {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (index in 0 until NoteTagPalette.size) {
                        val chosen = index == tag.colour
                        Box(
                            Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(tagColour(index))
                                .combinedClickable(onClick = {
                                    colouring = null
                                    scope.launch { state.mutate { s -> s.setTagColour(tag.name, index) } }
                                }),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (chosen) Box(Modifier.size(12.dp).clip(CircleShape).background(Color.White))
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { colouring = null }) { Text(stringResource(CommonR.string.common_cancel)) } },
        )
    }
    removing?.let { tag ->
        val count = counts[tag.name] ?: 0
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text(stringResource(R.string.notes_tag_remove_action)) },
            text = { Text(pluralStringResource(R.plurals.notes_tag_remove_body, count, tag.name, count)) },
            confirmButton = {
                TextButton(onClick = {
                    removing = null
                    scope.launch { state.mutate { s -> s.removeTag(tag.name) } }
                }) { Text(stringResource(R.string.notes_tag_remove_action)) }
            },
            dismissButton = { TextButton(onClick = { removing = null }) { Text(stringResource(CommonR.string.common_cancel)) } },
        )
    }
}

/** Name a tag. Renaming to another tag's name is a merge, and the dialog says so. */
@Composable
private fun TagNameDialog(initial: String, existing: List<NoteTag>, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var name by remember { mutableStateOf(initial) }
    val clean = name.trim()
    val collision = existing.firstOrNull { it.name.equals(clean, ignoreCase = true) && !it.name.equals(initial, ignoreCase = true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (initial.isEmpty()) R.string.notes_tag_add_action else R.string.notes_tag_rename_action)) },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(NoteStore.MAX_TAG_LENGTH) },
                    singleLine = true,
                    label = { Text(stringResource(R.string.notes_tag_name_label)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (collision != null && initial.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    DialogNote(stringResource(R.string.notes_tag_rename_merge_body, collision.name))
                }
            }
        },
        confirmButton = {
            TextButton(enabled = clean.isNotEmpty(), onClick = { onConfirm(clean) }) {
                Text(stringResource(if (collision != null && initial.isNotEmpty()) R.string.notes_tag_merge_action else CommonR.string.common_ok))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(CommonR.string.common_cancel)) } },
    )
}

// ---- trash ----

/** Tools › Notes › Trash: restore, delete for good, or empty the lot. */
@Composable
internal fun NotesTrashScreen(settings: LiveSettings) {
    val state = rememberNotesState(settings) ?: return
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val snackbar = LocalSettingsSnackbar.current
    val trashDays = settings.watch { it.notes.trashDays }
    var deleting by remember { mutableStateOf<Note?>(null) }
    CaptionText(
        if (trashDays > 0) stringResource(R.string.notes_trash_info_days, trashDays) else stringResource(R.string.notes_trash_info_never),
    )
    if (state.trash.isEmpty()) {
        CaptionText(stringResource(R.string.notes_trash_empty))
    } else {
        SettingsGroup {
            for (note in state.trash) {
                item(key = note.id) {
                    WmRow(
                        title = note.displayTitle().ifEmpty { stringResource(R.string.notes_untitled) },
                        subtitle = stringResource(R.string.notes_trashed_ago, relativeTime(note.deletedAt ?: note.updatedAt)),
                        swipeActions = listOf(
                            SwipeAction(
                                Icons.Outlined.Restore,
                                stringResource(R.string.notes_restore_action),
                                SwipeTone.ACCENT,
                            ) {
                                scope.launch { state.mutate { s -> s.restore(note.id) } }
                                snackbar?.undo(
                                    context.safeString(R.string.notes_restored_snackbar, note.displayTitle()),
                                    context.getString(CommonR.string.common_undo),
                                ) { scope.launch { state.mutate { s -> s.trash(note.id) } } }
                            },
                            SwipeAction(
                                Icons.Outlined.DeleteForever,
                                stringResource(R.string.notes_delete_forever_action),
                                SwipeTone.DESTRUCTIVE,
                            ) { deleting = note },
                        ),
                        trailing = {
                            Row {
                                IconButton(onClick = {
                                    scope.launch { state.mutate { s -> s.restore(note.id) } }
                                    snackbar?.undo(
                                        context.safeString(R.string.notes_restored_snackbar, note.displayTitle()),
                                        context.getString(CommonR.string.common_undo),
                                    ) { scope.launch { state.mutate { s -> s.trash(note.id) } } }
                                }) { Icon(Icons.Outlined.Restore, contentDescription = stringResource(R.string.notes_restore_action)) }
                                IconButton(onClick = { deleting = note }) {
                                    Icon(Icons.Outlined.DeleteForever, contentDescription = stringResource(R.string.notes_delete_forever_action))
                                }
                            }
                        },
                    )
                }
            }
        }
        SettingsGroup {
            item {
                ActionRow(
                    R.string.notes_empty_trash_action,
                    subtitle = pluralStringResource(R.plurals.notes_count, state.trash.size, state.trash.size),
                    action = stringResource(CommonR.string.common_delete),
                    confirm = stringResource(R.string.notes_empty_trash_confirm),
                    lock = AppLockTargets["action_empty_notes_trash"],
                ) { scope.launch { state.mutate { s -> s.emptyTrash() } } }
            }
        }
    }
    deleting?.let { note ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.notes_delete_forever_action)) },
            text = { Text(stringResource(R.string.notes_delete_forever_confirm, note.displayTitle().ifEmpty { stringResource(R.string.notes_untitled) })) },
            confirmButton = {
                TextButton(onClick = {
                    deleting = null
                    scope.launch { state.mutate { s -> s.deleteForever(note.id) } }
                }) { Text(stringResource(CommonR.string.common_delete)) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(stringResource(CommonR.string.common_cancel)) } },
        )
    }
}

// ---- the tool's own page ----

/** The Notes tool's settings page body, called from [ToolDetailSettings]. */
@Composable
internal fun NotesToolSettings(
    repository: SettingsRepository,
    settings: LiveSettings,
    onNavigate: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val d = SettingsDefaults.notes
    val summary by produceState<Pair<Int, Int>?>(initialValue = null) {
        value = withContext(Dispatchers.IO) {
            val store = NoteStore(File(context.filesDir, NoteStore.FILE_PATH))
            store.count(NoteFilter(NoteShelf.ACTIVE)) + store.count(NoteFilter(NoteShelf.ARCHIVED)) to store.count(NoteFilter(NoteShelf.TRASH))
        }
    }
    SettingsGroup(stringResource(R.string.tooldetail_notes_group)) {
        item {
            val count = summary?.first
            NavRow(
                R.string.tooldetail_notes_open_title,
                subtitle = if (count == null || count == 0) {
                    stringResource(R.string.tooldetail_notes_open_none_subtitle)
                } else {
                    pluralStringResource(R.plurals.tooldetail_notes_open_subtitle, count, count)
                },
                route = NOTES_ROUTE,
            ) { onNavigate(NOTES_ROUTE) }
        }
        item(level = SettingLevel.STANDARD) { HomeScreenShortcutRow(R.string.home_shortcut_notes_label, NOTES_ROUTE) }
        // #997: other apps' text and links, straight into the notes.
        item(level = SettingLevel.STANDARD) {
            var shareOn by remember { mutableStateOf(NoteShareActivity.inShareSheet(context)) }
            ToggleSetting(
                R.string.tooldetail_notes_share_title,
                stringResource(R.string.tooldetail_notes_share_subtitle),
                shareOn,
                info = stringResource(R.string.tooldetail_notes_share_info),
                default = true,
            ) { on ->
                NoteShareActivity.setInShareSheet(context, on)
                shareOn = on
            }
        }
        item(level = SettingLevel.STANDARD) {
            NavRow(R.string.notes_tags_title, stringResource(R.string.tooldetail_notes_tags_subtitle), route = NOTES_TAGS_ROUTE) {
                onNavigate(NOTES_TAGS_ROUTE)
            }
        }
        item(level = SettingLevel.STANDARD) {
            val trashed = summary?.second
            NavRow(
                R.string.notes_trash_title,
                stringResource(R.string.tooldetail_notes_trash_subtitle),
                value = trashed?.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.notes_count, it, it) },
                route = NOTES_TRASH_ROUTE,
            ) { onNavigate(NOTES_TRASH_ROUTE) }
        }
    }
    // The live bridge to WM Notes: how much of the notes it may read and change.
    WmNotesLinkGroup()
    SettingsGroup(stringResource(R.string.tooldetail_options_group), level = SettingLevel.STANDARD) {
        // Rich text or Markdown (#1586); the stored note is the same Markdown either way.
        item {
            ChoiceSetting(
                R.string.tooldetail_notes_editor_title,
                subtitle = stringResource(R.string.tooldetail_notes_editor_subtitle),
                options = listOf(
                    NoteEditorKind.RICH to stringResource(R.string.tooldetail_notes_editor_rich_label),
                    NoteEditorKind.MARKDOWN to stringResource(R.string.tooldetail_notes_editor_markdown_label),
                ),
                selected = settings.watch { it.notes.editor },
                default = d.editor,
                info = stringResource(R.string.tooldetail_notes_editor_info),
            ) { scope.launch { repository.setNotesEditor(it) } }
        }
        // The keyboard's rich-text bar in the user's order (#1588).
        item {
            val labels = noteBarLabels()
            ReorderSetting(
                title = stringResource(R.string.tooldetail_notes_bar_order_title),
                icon = SettingsRowIcons[R.string.tooldetail_notes_bar_order_title],
                dialogTitle = stringResource(R.string.tooldetail_notes_bar_order_title),
                items = settings.watch { it.notes.barOrder },
                label = { labels[it].orEmpty() },
            ) { order -> scope.launch { repository.setNotesBarOrder(order) } }
        }
        // Folding a heading's section, and keeping the heading in view (#1588).
        item {
            ToggleSetting(
                R.string.tooldetail_notes_fold_title,
                stringResource(R.string.tooldetail_notes_fold_subtitle),
                settings.watch { it.notes.foldHeadings },
                info = stringResource(R.string.tooldetail_notes_fold_info),
                default = d.foldHeadings,
            ) { scope.launch { repository.setNotesFoldHeadings(it) } }
        }
        item {
            ChoiceSetting(
                R.string.tooldetail_notes_sticky_title,
                subtitle = stringResource(R.string.tooldetail_notes_sticky_subtitle),
                options = listOf(
                    NoteStickyHeadings.OFF to stringResource(R.string.tooldetail_notes_sticky_off_label),
                    NoteStickyHeadings.LISTS to stringResource(R.string.tooldetail_notes_sticky_lists_label),
                    NoteStickyHeadings.ALL to stringResource(R.string.tooldetail_notes_sticky_all_label),
                ),
                selected = settings.watch { it.notes.stickyHeadings },
                default = d.stickyHeadings,
                info = stringResource(R.string.tooldetail_notes_sticky_info),
            ) { scope.launch { repository.setNotesStickyHeadings(it) } }
        }
        item {
            ChoiceSetting(
                R.string.tooldetail_notes_sort_title,
                options = NoteSort.entries.map { it to stringResource(it.labelRes()) },
                selected = settings.watch { it.notes.sort },
                default = d.sort,
                info = stringResource(R.string.tooldetail_notes_sort_info),
            ) { scope.launch { repository.setNotesSort(it) } }
        }
        item {
            ToggleSetting(
                R.string.tooldetail_notes_markdown_title,
                stringResource(R.string.tooldetail_notes_markdown_subtitle),
                settings.watch { it.notes.renderMarkdown },
                default = d.renderMarkdown,
                info = stringResource(R.string.tooldetail_notes_markdown_info),
            ) { scope.launch { repository.setNotesRenderMarkdown(it) } }
        }
        // The toolbar over the open panel (#1282), instead of the panel over it.
        item {
            ToggleSetting(
                R.string.tooldetail_notes_keep_toolbar_title,
                stringResource(R.string.tooldetail_notes_keep_toolbar_subtitle),
                settings.watch { it.notes.keepToolbar },
                info = stringResource(R.string.tooldetail_notes_keep_toolbar_info),
                default = d.keepToolbar,
            ) { scope.launch { repository.setNotesKeepToolbar(it) } }
        }
        // A tap types the note in rather than opening it (#1333).
        item {
            ToggleSetting(
                R.string.tooldetail_notes_tap_inserts_title,
                stringResource(R.string.tooldetail_notes_tap_inserts_subtitle),
                settings.watch { it.notes.tapInserts },
                info = stringResource(R.string.tooldetail_notes_tap_inserts_info),
                default = d.tapInserts,
            ) { scope.launch { repository.setNotesTapInserts(it) } }
        }
        // The keyboard's panel without its reading view (#1588).
        item {
            ToggleSetting(
                R.string.tooldetail_notes_open_editor_title,
                stringResource(R.string.tooldetail_notes_open_editor_subtitle),
                settings.watch { it.notes.openInEditor },
                info = stringResource(R.string.tooldetail_notes_open_editor_info),
                default = d.openInEditor,
            ) { scope.launch { repository.setNotesOpenInEditor(it) } }
        }
        item {
            ChoiceSetting(
                R.string.tooldetail_notes_panel_start_title,
                subtitle = stringResource(R.string.tooldetail_notes_panel_start_subtitle),
                options = listOf(
                    NotesPanelStart.LIST to stringResource(R.string.tooldetail_notes_panel_start_list_label),
                    NotesPanelStart.LAST_NOTE to stringResource(R.string.tooldetail_notes_panel_start_last_label),
                ),
                selected = settings.watch { it.notes.panelOpensOn },
                default = d.panelOpensOn,
                info = stringResource(R.string.tooldetail_notes_panel_start_info),
            ) { scope.launch { repository.setNotesPanelOpensOn(it) } }
        }
        item {
            ChoiceSetting(
                R.string.tooldetail_notes_panel_layout_title,
                subtitle = stringResource(R.string.tooldetail_notes_panel_layout_subtitle),
                options = listOf(
                    NotesPanelLayout.SHELF to stringResource(R.string.tooldetail_notes_panel_layout_shelf_label),
                    NotesPanelLayout.TIMELINE to stringResource(R.string.tooldetail_notes_panel_layout_timeline_label),
                ),
                selected = settings.watch { it.notes.panelLayout },
                default = d.panelLayout,
                info = stringResource(R.string.tooldetail_notes_panel_layout_info),
            ) { scope.launch { repository.setNotesPanelLayout(it) } }
        }
        item(level = SettingLevel.ADVANCED) {
            ChoiceSetting(
                R.string.tooldetail_notes_trash_days_title,
                options = NotesSettings.TRASH_DAY_CHOICES.map { days ->
                    days to when (days) {
                        7 -> stringResource(R.string.tooldetail_notes_trash_7_label)
                        30 -> stringResource(R.string.tooldetail_notes_trash_30_label)
                        90 -> stringResource(R.string.tooldetail_notes_trash_90_label)
                        else -> stringResource(R.string.tooldetail_notes_trash_never_label)
                    }
                },
                selected = settings.watch { it.notes.trashDays }.let { days -> if (days in NotesSettings.TRASH_DAY_CHOICES) days else 30 },
                default = d.trashDays,
                info = stringResource(R.string.tooldetail_notes_trash_days_info),
            ) { scope.launch { repository.setNotesTrashDays(it) } }
        }
        item {
            ChoiceSetting(
                R.string.tooldetail_notes_save_selection_title,
                subtitle = stringResource(R.string.tooldetail_notes_save_selection_subtitle),
                options = listOf(
                    false to stringResource(R.string.tooldetail_notes_save_new_label),
                    true to stringResource(R.string.tooldetail_notes_save_append_label),
                ),
                selected = settings.watch { it.notes.saveSelectionAppends },
                default = d.saveSelectionAppends,
                info = stringResource(R.string.tooldetail_notes_save_selection_info),
            ) { scope.launch { repository.setNotesSaveSelectionAppends(it) } }
        }
    }
    NotesAssistSettingsGroup(repository, settings, onNavigate)
    SettingsGroup {
        item(level = SettingLevel.STANDARD) {
            ActionRow(
                R.string.tooldetail_notes_clear_title,
                subtitle = stringResource(R.string.tooldetail_notes_clear_subtitle),
                action = stringResource(CommonR.string.common_delete),
                confirm = stringResource(R.string.tooldetail_notes_clear_confirm),
                lock = AppLockTargets["action_delete_notes"],
            ) {
                scope.launch {
                    withContext(Dispatchers.IO) {
                        val store = NoteStore(File(context.filesDir, NoteStore.FILE_PATH))
                        val all = store.items(NoteFilter(NoteShelf.ACTIVE)) + store.items(NoteFilter(NoteShelf.ARCHIVED)) + store.items(NoteFilter(NoteShelf.TRASH))
                        all.forEach { store.deleteForever(it.id) }
                        store.tags().forEach { store.removeTag(it.name) }
                        store.save()
                    }
                    // The keyboard holds its own copy; tell it the file changed.
                    repository.bumpNotesVersion()
                }
            }
        }
    }
}

/** What each chip of the keyboard's rich-text bar is called there, for its order's list. */
@Composable
private fun noteBarLabels(): Map<NoteBarButton, String> = mapOf(
    NoteBarButton.UNDO to stringResource(ImeR.string.ime_notes_rich_undo_desc),
    NoteBarButton.REDO to stringResource(ImeR.string.ime_notes_rich_redo_desc),
    NoteBarButton.FORMAT to stringResource(ImeR.string.ime_notes_rich_format_desc),
    NoteBarButton.TODO to stringResource(ImeR.string.ime_notes_md_task_desc),
    NoteBarButton.BOLD to stringResource(ImeR.string.ime_notes_md_bold_desc),
    NoteBarButton.ITALIC to stringResource(ImeR.string.ime_notes_md_italic_desc),
    NoteBarButton.UNDERLINE to stringResource(ImeR.string.ime_notes_rich_underline_desc),
    NoteBarButton.STRIKE to stringResource(ImeR.string.ime_notes_md_strike_desc),
    NoteBarButton.COLOR to stringResource(ImeR.string.ime_notes_rich_color_desc),
    NoteBarButton.HIGHLIGHT to stringResource(ImeR.string.ime_notes_rich_highlight_desc),
    NoteBarButton.BULLET to stringResource(ImeR.string.ime_notes_md_bullet_desc),
    NoteBarButton.NUMBERED to stringResource(ImeR.string.ime_notes_md_numbered_desc),
    NoteBarButton.PASTE to stringResource(ImeR.string.ime_notes_paste_desc),
    NoteBarButton.TAG to stringResource(ImeR.string.ime_notes_tags_desc),
    NoteBarButton.ADD to stringResource(ImeR.string.ime_notes_rich_add_desc),
)
