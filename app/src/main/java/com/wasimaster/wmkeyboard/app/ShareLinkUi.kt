package com.wasimaster.wmkeyboard.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.app.lock.AppLockTargets
import com.wasimaster.wmkeyboard.app.lock.LocalAppLock
import com.wasimaster.wmkeyboard.common.R as CommonR
import com.wasimaster.wmkeyboard.config.BuildConfig
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Close
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.FileUpload
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Link
import com.wasimaster.wmkeyboard.core.layout.LayoutFile
import com.wasimaster.wmkeyboard.core.layout.LayoutSpec
import com.wasimaster.wmkeyboard.core.settings.SettingCodes
import com.wasimaster.wmkeyboard.core.settings.SettingGroup
import com.wasimaster.wmkeyboard.core.settings.SettingsBackup
import com.wasimaster.wmkeyboard.core.settings.SettingsLink
import com.wasimaster.wmkeyboard.core.settings.SettingsRepository
import com.wasimaster.wmkeyboard.core.snippets.Snippet
import com.wasimaster.wmkeyboard.core.snippets.SnippetFile
import com.wasimaster.wmkeyboard.core.snippets.SnippetFolder
import com.wasimaster.wmkeyboard.core.theme.ThemeSpec
import com.wasimaster.wmkeyboard.core.theme.selfAndVariants
import com.wasimaster.wmkeyboard.core.ui.pluralStringResource
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.core.util.AppToast
import com.wasimaster.wmkeyboard.core.util.runCancellable
import com.wasimaster.wmkeyboard.core.util.safeQuantityString
import com.wasimaster.wmkeyboard.core.util.safeString
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.OutputStream

/** Puts [link] on the clipboard and says so where the system does not. */
internal fun copyShareLink(context: Context, link: String) {
    val copied = runCatching {
        context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText(link, link))
    }.isSuccess
    // Android 13 and later show their own confirmation for every copy.
    if (copied && Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        AppToast.makeText(context, context.getString(R.string.about_setting_link_copied), AppToast.LENGTH_SHORT).show()
    }
}

/**
 * The web link to add-on [id] of the repository at [manifestUrl], or null for a
 * repository no other phone could reach.
 */
internal fun addonWebLink(context: Context, manifestUrl: String, id: String): String? {
    if (!manifestUrl.startsWith("https://", ignoreCase = true)) return null
    val table = ShortLinkCodes.table(context) ?: return null
    return ShortLinks.encodeAddon(manifestUrl, id, table)?.let { "$DOCS_URL/$it" }
}

/** What a link can be made of, as the text of its export file. */
internal object ShareText {

    /** A file past this never fits a link, and a photo in it would fill the memory first. */
    private const val MAX_BYTES = 256 * 1024

    /** [theme] with its pictures, the photo a rotation shows on it included, or null when it is far too big for a link. */
    suspend fun theme(repository: SettingsRepository, theme: ThemeSpec, shownId: String): String? {
        val full = listOf(theme).withPhotosOnShow(repository).single()
        val out = Bounded()
        val openLook = theme.selfAndVariants().indexOfFirst { it.id == shownId }.coerceAtLeast(0)
        return try {
            ThemeExport.write(full, openLook, out)
            out.text()
        } catch (_: IOException) {
            null
        }
    }

    /** [layout] with the pictures its keys wear. Blocking. */
    fun layout(context: Context, layout: LayoutSpec): String = LayoutFile.encodeCompact(
        layout,
        appVersion = BuildConfig.VERSION_CODE,
        appVersionName = BuildConfig.VERSION_NAME,
        icons = layoutIconsFor(context, listOf(layout)),
    )

    /** [snippets] and the folders they are in, without the pictures and without when they were written. */
    fun snippets(snippets: List<Snippet>, folders: List<SnippetFolder>): String = SnippetFile.encode(
        snippets.map { it.copy(image = null, createdAt = 0) },
        appVersion = BuildConfig.VERSION_CODE,
        appVersionName = BuildConfig.VERSION_NAME,
        folders = folders.filter { folder -> snippets.any { it.folderId == folder.id } }.map { it.copy(createdAt = 0) },
        compact = true,
    )

    /** Keeps what is written, and gives up at [MAX_BYTES]. */
    private class Bounded : OutputStream() {
        private val kept = ByteArrayOutputStream()

        fun text(): String = String(kept.toByteArray(), Charsets.UTF_8)

        override fun write(b: Int) {
            room(1)
            kept.write(b)
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            room(len)
            kept.write(b, off, len)
        }

        private fun room(more: Int) {
            if (kept.size() + more > MAX_BYTES) throw IOException("too big for a link")
        }
    }
}

/** Something to share: [text] is the export file a link of [kind] holds, null when it is too big. */
internal class ShareOffer(
    val kind: ShareLink.Kind,
    val title: String,
    /** The link leaves the pictures out, which the dialog says. */
    val picturesLeftOut: Boolean = false,
    /** Opens the file export this dialog stands in front of. */
    val onFile: () -> Unit,
    val text: suspend () -> String?,
)

/** How far the link of a [ShareOffer] has got. */
private sealed interface MadeLink {
    data object Making : MadeLink
    data object TooLong : MadeLink
    data class Ready(val link: String) : MadeLink
}

/**
 * A link or a file: what the export button of a theme, a layout or picked
 * snippets opens. The link is made as the dialog comes up, so one that would be
 * too long says so before it is pressed.
 */
@Composable
internal fun ShareLinkDialog(offer: ShareOffer, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var made by remember(offer) { mutableStateOf<MadeLink>(MadeLink.Making) }
    LaunchedEffect(offer) {
        val link = withContext(Dispatchers.IO) {
            runCancellable {
                val dictionary = ShareLinkFiles.dictionary(context)
                val text = offer.text()
                if (dictionary == null || text == null) return@runCancellable null
                val shared = ShareLink.Shared(offer.kind, ShareLink.pack(text, dictionary))
                ShareLink.webLink(shared, ShortLinkCodes.table(context))
            }.getOrNull()
        }
        made = if (link == null) MadeLink.TooLong else MadeLink.Ready(link)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(offer.title) },
        text = {
            Column {
                val state = made
                WmRow(
                    title = stringResource(R.string.share_link_copy_title),
                    subtitle = stringResource(
                        when {
                            state is MadeLink.Making -> R.string.share_link_making
                            state is MadeLink.TooLong -> R.string.share_link_too_long
                            offer.picturesLeftOut -> R.string.share_link_no_pictures
                            else -> R.string.share_link_copy_subtitle
                        },
                    ),
                    icon = Icons.Outlined.Link,
                    enabled = state is MadeLink.Ready,
                    onClick = {
                        if (state is MadeLink.Ready) {
                            copyShareLink(context, state.link)
                            onDismiss()
                        }
                    },
                )
                WmRow(
                    title = stringResource(R.string.share_link_file_title),
                    subtitle = stringResource(R.string.share_link_file_subtitle),
                    icon = Icons.Outlined.FileUpload,
                    onClick = {
                        onDismiss()
                        offer.onFile()
                    },
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(CommonR.string.common_cancel)) }
        },
    )
}

/** The full-screen frame both settings dialogs share: a title, [content], and [actions] along the foot. */
@Composable
private fun SettingsLinkFrame(
    title: String,
    onDismiss: () -> Unit,
    busy: Boolean = false,
    actions: (@Composable RowScope.() -> Unit)?,
    content: @Composable (Modifier) -> Unit,
) {
    Dialog(
        onDismissRequest = { if (!busy) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 4.dp),
                ) {
                    IconButton(onClick = onDismiss, enabled = !busy) {
                        Icon(Icons.Outlined.Close, contentDescription = stringResource(CommonR.string.common_cancel))
                    }
                    Text(title, style = MaterialTheme.typography.titleLarge)
                }
                content(Modifier.weight(1f).fillMaxWidth())
                if (actions != null) {
                    HorizontalDivider()
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                    ) { actions() }
                }
            }
        }
    }
}

@Composable
private fun Waiting(modifier: Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) { CircularProgressIndicator() }
}

@Composable
private fun FootNote(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

/**
 * [entries] under the names of their groups, each to tick, with a tick on the
 * group's name for all of it. [detail] is the line under a setting's name.
 */
@Composable
private fun SettingTicks(
    notes: List<String>,
    entries: List<SettingsBackup.Entry>,
    ticked: Set<String>,
    onTicked: (Set<String>) -> Unit,
    detail: (SettingsBackup.Entry) -> String,
    modifier: Modifier = Modifier,
) {
    val groups = remember(entries) {
        entries.groupBy { SettingGroup.of(it.name) }.toSortedMap()
            .map { (group, inGroup) -> group to inGroup.sortedBy { settingName(it.name) } }
    }
    LazyColumn(modifier) {
        for ((index, note) in notes.withIndex()) {
            item(key = "note:$index") { FootNote(note) }
        }
        for ((group, inGroup) in groups) {
            val names = inGroup.mapTo(HashSet()) { it.name }
            item(key = "group:${group.name}") {
                ForeignSectionHeader(
                    title = stringResource(settingGroupTitle(group)),
                    state = tickState(names.count { it in ticked }, names.size),
                    onToggle = { on -> onTicked(if (on) ticked + names else ticked - names) },
                )
            }
            items(inGroup, key = { "setting:${it.name}" }) { entry ->
                PickItemRow(
                    title = settingName(entry.name),
                    subtitle = detail(entry),
                    swatch = emptyList(),
                    checked = entry.name in ticked,
                    onChecked = { on -> onTicked(if (on) ticked + entry.name else ticked - entry.name) },
                )
            }
        }
    }
}

/**
 * The settings this keyboard has changed, to tick, and the link that holds the
 * ticked ones. What cannot be in a link is not in the list, so what is on the
 * screen is all that leaves the phone.
 */
@Composable
internal fun ShareSettingsDialog(repository: SettingsRepository, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var changed by remember { mutableStateOf<List<SettingsBackup.Entry>?>(null) }
    var ticked by remember { mutableStateOf<Set<String>>(emptySet()) }
    var made by remember { mutableStateOf<MadeLink>(MadeLink.Making) }
    val codes = remember { mutableStateOf<SettingCodes?>(null) }

    LaunchedEffect(Unit) {
        val table = withContext(Dispatchers.IO) { ShareLinkFiles.codes(context) }
        codes.value = table
        val found = if (table == null) {
            emptyList()
        } else {
            repository.changedSettings { table.numberOf(it) != null }.mapNotNull(table::shareable)
        }
        ticked = found.mapTo(HashSet()) { it.name }
        changed = found
    }
    LaunchedEffect(changed, ticked) {
        val all = changed ?: return@LaunchedEffect
        val table = codes.value ?: return@LaunchedEffect
        made = MadeLink.Making
        val link = withContext(Dispatchers.Default) {
            ShareLink.packSettings(all.filter { it.name in ticked }, table)?.let { data ->
                ShareLink.webLink(ShareLink.Shared(ShareLink.Kind.SETTINGS, data), ShortLinkCodes.table(context))
            }
        }
        made = if (link == null) MadeLink.TooLong else MadeLink.Ready(link)
    }

    val all = changed
    SettingsLinkFrame(
        title = stringResource(R.string.share_settings_title),
        onDismiss = onDismiss,
        actions = if (all.isNullOrEmpty()) {
            null
        } else {
            {
                val state = made
                Text(
                    if (state is MadeLink.TooLong && ticked.isNotEmpty()) {
                        stringResource(R.string.share_settings_too_long)
                    } else {
                        pluralStringResource(R.plurals.share_settings_count, ticked.size, ticked.size)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                Button(
                    enabled = state is MadeLink.Ready,
                    onClick = {
                        if (state is MadeLink.Ready) {
                            copyShareLink(context, state.link)
                            onDismiss()
                        }
                    },
                ) { Text(stringResource(R.string.share_link_copy_title)) }
            }
        },
    ) { modifier ->
        when {
            all == null -> Waiting(modifier)
            all.isEmpty() -> Box(modifier) { FootNote(stringResource(R.string.share_settings_none)) }
            else -> SettingTicks(
                notes = listOf(stringResource(R.string.share_settings_intro)),
                entries = all,
                ticked = ticked,
                onTicked = { ticked = it },
                detail = { valueText(context, it) },
                modifier = modifier,
            )
        }
    }
}

/** What a settings link would do here: [changes] beside what is stored [now]. */
private class Incoming(
    val changes: List<SettingsBackup.Entry>,
    val now: Map<String, SettingsBackup.Entry>,
    val same: Int,
    val skipped: Int,
)

/**
 * The settings a link holds, each as "yours → theirs", to tick and apply. The
 * ones that are the same already are only counted, and so are the ones this
 * version does not have. Applying goes in as one change, which the settings
 * history can undo.
 *
 * It says what the settings are now, so with the app lock on Backup & restore
 * it asks before it opens, as that screen would.
 */
@Composable
private fun ReceiveSettingsDialog(
    data: String,
    repository: SettingsRepository,
    onNewer: () -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val appLock = LocalAppLock.current
    var open by remember { mutableStateOf(false) }
    var incoming by remember(data) { mutableStateOf<Incoming?>(null) }
    var ticked by remember(data) { mutableStateOf<Set<String>>(emptySet()) }
    var message by remember { mutableStateOf<String?>(null) }
    var working by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val lock = AppLockTargets["screen_backup"]
        if (lock == null || !appLock.isLocked(lock)) {
            open = true
        } else {
            appLock.unlock(lock) { result -> if (result.succeeded) open = true else onClose() }
        }
    }
    LaunchedEffect(data, open) {
        if (!open) return@LaunchedEffect
        val read = withContext(Dispatchers.Default) {
            ShareLinkFiles.codes(context)?.let { ShareLink.unpackSettings(data, it) }
        }
        when (read) {
            is SettingsLink.Read.Newer -> onNewer()
            is SettingsLink.Read.Settings -> {
                val now = repository.storedSettings(read.entries.mapTo(HashSet()) { it.name })
                val changes = read.entries.filter { now[it.name]?.value != it.value }
                ticked = changes.mapTo(HashSet()) { it.name }
                incoming = Incoming(changes, now, read.entries.size - changes.size, read.skipped)
            }
            else -> message = context.getString(R.string.receive_link_damaged)
        }
    }

    message?.let { text ->
        MessageDialog(text, onClose)
        return
    }
    if (!open) return
    val found = incoming
    SettingsLinkFrame(
        title = stringResource(R.string.receive_settings_title),
        onDismiss = onClose,
        busy = working,
        actions = if (found == null || found.changes.isEmpty()) {
            null
        } else {
            {
                Text(
                    pluralStringResource(R.plurals.share_settings_count, ticked.size, ticked.size),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                Button(
                    enabled = !working && ticked.isNotEmpty(),
                    onClick = {
                        working = true
                        scope.launch {
                            val result = repository.importForeignSettings(found.changes.filter { it.name in ticked })
                            working = false
                            message = when (result) {
                                is SettingsRepository.ImportResult.Applied -> context.resources.safeQuantityString(
                                    R.plurals.receive_settings_done,
                                    result.settings,
                                    result.settings,
                                )
                                else -> context.getString(R.string.backup_restore_rolled_back)
                            }
                        }
                    },
                ) {
                    RunGlyph(if (working) RunPhase.RUNNING else RunPhase.IDLE)
                    Text(stringResource(R.string.receive_settings_action))
                }
            }
        },
    ) { modifier ->
        if (found == null) {
            Waiting(modifier)
        } else {
            SettingTicks(
                notes = buildList {
                    when {
                        found.changes.isNotEmpty() -> add(stringResource(R.string.receive_settings_intro))
                        found.same > 0 -> add(stringResource(R.string.receive_settings_nothing))
                    }
                    if (found.same > 0 && found.changes.isNotEmpty()) {
                        add(pluralStringResource(R.plurals.receive_settings_same, found.same, found.same))
                    }
                    if (found.skipped > 0) {
                        add(pluralStringResource(R.plurals.receive_settings_skipped, found.skipped, found.skipped))
                    }
                },
                entries = found.changes,
                ticked = ticked,
                onTicked = { if (!working) ticked = it },
                detail = { entry ->
                    context.safeString(
                        R.string.restore_change_line,
                        valueText(context, found.now[entry.name]),
                        valueText(context, entry),
                    )
                },
                modifier = modifier,
            )
        }
    }
}

@Composable
private fun MessageDialog(text: String, onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        text = { Text(text) },
        confirmButton = {
            TextButton(onClick = onClose) { Text(stringResource(CommonR.string.common_ok)) }
        },
    )
}

/**
 * What a share link holds, to look at and keep or not. Settings open their own
 * list; the rest is the text of an export file, so it goes to the dialog a file
 * of that kind opens in.
 *
 * [onNewer] is for a link this version has no way to read, which is a different
 * answer from a damaged one: there is something to do about it.
 */
@Composable
internal fun SharedLinkDialog(
    shared: ShareLink.Shared,
    repository: SettingsRepository,
    onNewer: () -> Unit,
    onClose: () -> Unit,
) {
    if (shared.kind == ShareLink.Kind.SETTINGS) {
        ReceiveSettingsDialog(shared.data, repository, onNewer, onClose)
        return
    }
    val context = LocalContext.current
    var file by remember(shared) { mutableStateOf<File?>(null) }
    var failure by remember(shared) { mutableStateOf<String?>(null) }
    LaunchedEffect(shared) {
        when (val held = withContext(Dispatchers.IO) { openShared(context, shared) }) {
            is Held.InFile -> file = held.file
            Held.Newer -> onNewer()
            Held.Damaged -> failure = context.getString(R.string.receive_link_damaged)
        }
    }
    DisposableEffect(shared) {
        onDispose { file?.delete() }
    }
    ImportFileDialog(
        repository = repository,
        uri = file?.let(Uri::fromFile),
        pendingTitle = stringResource(R.string.receive_link_opening),
        pendingBody = {},
        failure = failure,
        onClose = onClose,
    )
}

private sealed interface Held {
    class InFile(val file: File) : Held
    data object Newer : Held
    data object Damaged : Held
}

/**
 * [shared] unpacked into a file of its kind. Only of its kind: a link that says
 * it is a theme and holds a backup is one nobody made with this app, and the
 * backup would be offered where the reader expects a theme.
 */
private fun openShared(context: Context, shared: ShareLink.Shared): Held {
    val text = when (val held = ShareLink.unpack(shared.data) { ShareLinkFiles.dictionary(context, it) }) {
        is ShareLink.Unpacked.Text -> held.text
        ShareLink.Unpacked.Newer -> return Held.Newer
        ShareLink.Unpacked.Damaged -> return Held.Damaged
    }
    val name = "${shared.kind.word}.${shared.kind.extension}"
    if (!holds(shared.kind, text, name)) return Held.Damaged
    return runCatching {
        val folder = File(context.cacheDir, "shared-link").apply { mkdirs() }
        Held.InFile(File(folder, name).apply { writeText(text) })
    }.getOrDefault(Held.Damaged)
}

/** Whether [text] is a file of [kind], by the same reading an opened file gets. */
internal fun holds(kind: ShareLink.Kind, text: String, name: String): Boolean =
    when (WMFileTypes.textKindFor(text, name)) {
        is WMFileTypes.Opened.Theme -> kind == ShareLink.Kind.THEME
        is WMFileTypes.Opened.Layout -> kind == ShareLink.Kind.LAYOUT
        is WMFileTypes.Opened.Snippets -> kind == ShareLink.Kind.SNIPPETS
        else -> false
    }
