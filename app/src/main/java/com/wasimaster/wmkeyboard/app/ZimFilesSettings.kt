package com.wasimaster.wmkeyboard.app

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.MoreVert
import com.wasimaster.wmkeyboard.core.tools.zim.ZimLibrary
import com.wasimaster.wmkeyboard.core.ui.pluralStringResource
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.common.R as CommonR
import com.wasimaster.wmkeyboard.tools.R as ToolsR
import java.io.IOException
import java.text.NumberFormat
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The Wikipedia tool's offline files (#1589): a row per ZIM file with what it
 * holds, its switch and its menu, then the row that adds one. A file is read
 * where the user saved it, so Remove only takes it off the list, and one that
 * was moved or deleted since says so on its row.
 */
@Composable
internal fun ZimFilesGroup() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val version by ZimLibrary.changes.collectAsState()
    val files = remember(version) { ZimLibrary.files(context) }
    var problems by remember { mutableStateOf<Map<String, Throwable>>(emptyMap()) }
    var working by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf<String?>(null) }
    var showLinks by remember { mutableStateOf(false) }
    // Saved, since the picker can outlive this screen.
    var replacing by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(version) { problems = withContext(Dispatchers.IO) { ZimLibrary.check(context) } }

    fun take(uris: List<Uri>, use: (Uri) -> Unit) {
        if (uris.isEmpty()) return
        PickerPlaces.remember(context, PickerPlaces.ZIM_FILES, uris.first())
        working = true
        scope.launch {
            failure = withContext(Dispatchers.IO) { uris.firstNotNullOfOrNull { uri -> problemWith(context) { use(uri) } } }
            problems = withContext(Dispatchers.IO) { ZimLibrary.check(context) }
            working = false
        }
    }

    val add = rememberLauncherForActivityResult(OpenMultipleDocumentsAt(PickerPlaces.ZIM_FILES)) { uris ->
        take(uris) { ZimLibrary.add(context, it) }
    }
    val replace = rememberLauncherForActivityResult(OpenDocumentAt(PickerPlaces.ZIM_FILES)) { uri ->
        val id = replacing
        replacing = null
        if (id != null) take(listOfNotNull(uri)) { ZimLibrary.replace(context, id, it) }
    }

    SettingsGroup(
        stringResource(R.string.tooldetail_wiki_files_group),
        info = stringResource(R.string.tooldetail_wiki_files_info),
    ) {
        files.forEachIndexed { index, file ->
            item(key = file.id) {
                ZimFileRow(
                    file = file,
                    problem = problems[file.id],
                    canMoveUp = index > 0,
                    canMoveDown = index < files.lastIndex,
                    onMove = { by -> ZimLibrary.move(context, file.id, by) },
                    onToggle = { ZimLibrary.setEnabled(context, file.id, it) },
                    onReplace = {
                        replacing = file.id
                        replace.launchPicker(context, ANY_FILE)
                    },
                    onRemove = { ZimLibrary.remove(context, file.id) },
                )
            }
        }
        item {
            WmRow(
                title = stringResource(R.string.tooldetail_wiki_files_add_title),
                icon = SettingsRowIcons[R.string.tooldetail_wiki_files_add_title],
                highlightKey = R.string.tooldetail_wiki_files_add_title,
                supporting = {
                    Text(
                        stringResource(
                            if (working) R.string.tooldetail_wiki_files_adding else R.string.tooldetail_wiki_files_add_subtitle,
                        ),
                    )
                },
                trailing = {
                    Column(horizontalAlignment = Alignment.End) {
                        TextButton(onClick = { showLinks = true }) {
                            Text(stringResource(R.string.tooldetail_wiki_files_get_action))
                        }
                        // No type to filter by: there is none registered for ZIM files.
                        TextButton(onClick = { add.launchPicker(context, ANY_FILE) }, enabled = !working) {
                            Text(stringResource(CommonR.string.common_add))
                        }
                    }
                },
            )
        }
    }
    if (showLinks) {
        OfflineLinksDialog(
            links = listOf(
                OfflineLink(stringResource(R.string.tooldetail_wiki_files_links_library), KIWIX_LIBRARY),
                OfflineLink(stringResource(R.string.tooldetail_wiki_files_links_list), KIWIX_WIKIPEDIA_FILES),
            ),
            title = stringResource(R.string.tooldetail_wiki_files_links_title),
            body = stringResource(R.string.tooldetail_wiki_files_links_body),
        ) { showLinks = false }
    }
    failure?.let { message ->
        AlertDialog(
            onDismissRequest = { failure = null },
            title = { Text(stringResource(R.string.tooldetail_wiki_files_failed_title)) },
            text = { Text(message) },
            confirmButton = { TextButton(onClick = { failure = null }) { Text(stringResource(CommonR.string.common_ok)) } },
        )
    }
}

/** Runs [action]; what went wrong, or null when nothing did. */
private fun problemWith(context: Context, action: () -> Unit): String? = try {
    action()
    null
} catch (e: IOException) {
    context.getString(ZimLibrary.messageOf(e) ?: ToolsR.string.core_tools_zim_unavailable)
}

@Composable
private fun ZimFileRow(
    file: ZimLibrary.File,
    /** Why the file cannot be read now, or null when it can. */
    problem: Throwable?,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMove: (Int) -> Unit,
    onToggle: (Boolean) -> Unit,
    onReplace: () -> Unit,
    onRemove: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val languages = remember(file.language) { languageNames(file.language) }
    val details = listOf(
        languages,
        file.date,
        formatBytes(file.size),
        pluralStringResource(
            R.plurals.tooldetail_wiki_files_articles,
            file.articles.coerceIn(0, Int.MAX_VALUE.toLong()).toInt(),
            NumberFormat.getIntegerInstance().format(file.articles),
        ),
    ).filter { it.isNotBlank() }.joinToString(" · ")
    WmRow(
        title = file.label,
        supporting = {
            Column {
                if (file.description.isNotBlank()) Text(file.description, maxLines = 2)
                Text(details)
                // The licence the file names, which its articles carry.
                val from = listOf(file.creator, file.license).filter { it.isNotBlank() }.joinToString(" · ")
                if (from.isNotBlank()) Text(from, maxLines = 2)
                if (problem != null) {
                    Text(
                        stringResource(ZimLibrary.messageOf(problem) ?: ToolsR.string.core_tools_zim_unavailable),
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        },
        swipeActions = listOf(
            deleteSwipeAction(stringResource(R.string.tooldetail_wiki_files_remove_desc, file.label), onRemove),
        ),
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box {
                    IconButton(onClick = { menu = true }) {
                        Icon(
                            Icons.Outlined.MoreVert,
                            contentDescription = stringResource(R.string.tooldetail_wiki_files_more_desc, file.label),
                        )
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        val entries = buildList<Pair<Int, () -> Unit>> {
                            add(R.string.tooldetail_wiki_files_replace to onReplace)
                            if (canMoveUp) add(R.string.tooldetail_wiki_files_up to { onMove(-1) })
                            if (canMoveDown) add(R.string.tooldetail_wiki_files_down to { onMove(1) })
                            add(R.string.tooldetail_wiki_files_remove to onRemove)
                        }
                        for ((label, action) in entries) {
                            DropdownMenuItem(
                                text = { Text(stringResource(label)) },
                                onClick = {
                                    menu = false
                                    action()
                                },
                            )
                        }
                    }
                }
                Switch(checked = file.enabled, onCheckedChange = onToggle)
            }
        },
    )
}

/** The languages a file lists (`eng`, or `eng,fra`) by name, three of them at most. */
private fun languageNames(codes: String): String {
    val known = codes.split(',').map { it.trim() }.filter { code -> code.length in 2..3 && code.all { it in 'a'..'z' } }
    val names = known.take(MAX_LANGUAGES).joinToString(", ") { Locale.forLanguageTag(TwoLetterCodes[it] ?: it).displayLanguage }
    return if (known.size > MAX_LANGUAGES) "$names…" else names
}

/** The two-letter code of each three-letter one that has one, which is what the phone has names for. */
private val TwoLetterCodes: Map<String, String> by lazy {
    Locale.getISOLanguages().filter { it.length == 2 }
        .associateBy { runCatching { Locale.forLanguageTag(it).isO3Language }.getOrDefault("") }
}

private const val MAX_LANGUAGES = 3

private val ANY_FILE = arrayOf("*/*")

/** Where Kiwix lists its files to look through, and the plain list of its Wikipedia ones. */
private const val KIWIX_LIBRARY = "https://library.kiwix.org/"
private const val KIWIX_WIKIPEDIA_FILES = "https://download.kiwix.org/zim/wikipedia/"
