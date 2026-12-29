package com.wasimaster.wmkeyboard.app

import com.wasimaster.wmkeyboard.core.netlog.OfflineBuild
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import com.wasimaster.wmkeyboard.core.snippets.SnippetBulkEdit
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Tune
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Close
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Search
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import kotlinx.coroutines.delay
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.wasimaster.wmkeyboard.core.snippets.SnippetValues
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Description
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Image
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import com.wasimaster.wmkeyboard.core.addons.AddonType
import com.wasimaster.wmkeyboard.core.endpoints.ServiceRepo
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.DriveFileRenameOutline
import com.wasimaster.wmkeyboard.core.netlog.NetLog
import com.wasimaster.wmkeyboard.core.netlog.NetSource
import com.wasimaster.wmkeyboard.core.settings.SettingsDefaults
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Delete
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Edit
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Folder
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Add
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.KeyboardArrowDown
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.KeyboardArrowUp
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Notes
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Star
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.imePadding
import androidx.compose.material3.AssistChip
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.activity.compose.BackHandler
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Checkbox
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.material3.InputChip
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.annotation.StringRes
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.core.ui.pluralStringResource
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.core.util.safeQuantityString
import com.wasimaster.wmkeyboard.core.util.safeString
import com.wasimaster.wmkeyboard.common.R as CommonR
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.wasimaster.wmkeyboard.core.util.readBytesCapped
import com.wasimaster.wmkeyboard.core.util.runCancellable
import com.wasimaster.wmkeyboard.core.tools.ToolHttp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.wasimaster.wmkeyboard.BuildConfig
import com.wasimaster.wmkeyboard.core.settings.SettingsRepository
import com.wasimaster.wmkeyboard.core.snippets.MultiExpand
import com.wasimaster.wmkeyboard.core.snippets.MultiExpandMode
import com.wasimaster.wmkeyboard.core.snippets.Snippet
import com.wasimaster.wmkeyboard.core.snippets.SnippetFile
import com.wasimaster.wmkeyboard.core.snippets.SnippetFolder
import com.wasimaster.wmkeyboard.core.snippets.SnippetIndex
import com.wasimaster.wmkeyboard.core.snippets.SnippetMatcher
import com.wasimaster.wmkeyboard.core.snippets.SnippetStore
import com.wasimaster.wmkeyboard.core.content.ContentText
import com.wasimaster.wmkeyboard.core.util.requireOutputStream
import com.wasimaster.wmkeyboard.core.snippets.SnippetPayload
import com.wasimaster.wmkeyboard.core.snippets.SnippetText
import com.wasimaster.wmkeyboard.core.snippets.SnippetVariable
import com.wasimaster.wmkeyboard.core.snippets.UppercaseStyle
import com.wasimaster.wmkeyboard.ime.ui.ModeIcons
import com.wasimaster.wmkeyboard.core.snippets.espanso.EspansoFile
import com.wasimaster.wmkeyboard.core.snippets.espanso.EspansoHub
import com.wasimaster.wmkeyboard.core.snippets.espanso.EspansoManifest
import com.wasimaster.wmkeyboard.core.snippets.espanso.EspansoWriter
import kotlinx.coroutines.launch
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Check
import androidx.compose.runtime.saveable.rememberSaveable
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Code
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.TextFields
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Block
import com.wasimaster.wmkeyboard.core.ui.ScrollRail
import com.wasimaster.wmkeyboard.core.ui.rememberScrollRailState

/**
 * One snippet folder's page, as flights name it.
 *
 * The navigation route with its argument filled in, which is what a flight is
 * keyed on: the pattern (`expander/folder/{folderId}`) is the same string for every
 * folder and would hang one key on all of them.
 */
internal fun snippetFolderRoute(folderId: Long): String = "expander/folder/$folderId"

/**
 * One snippet's editor, as flights name it.
 *
 * The navigation route with its argument filled in, which is what a flight is
 * keyed on: the pattern (`expander/edit/{snippetId}`) is the same string for every
 * snippet and would hang one key on all of them.
 */
internal fun snippetEditRoute(snippetId: Long): String = "expander/edit/$snippetId"

// ---- text expander ----

/**
 * The Text Expander screen: every snippet setting there is.
 *
 * It is a Features row rather than the Snippets tool page, which now holds one
 * row that opens this — the same split the Emoji tool has. A snippet expands
 * while you type whether or not the tool is on the toolbar, so its settings
 * are not the tool's.
 */
@Composable
internal fun SnippetSettings(
    repository: SettingsRepository,
    settings: LiveSettings,
    /** What the search field pinned over the screen holds (#1914); "" for the whole screen. */
    query: String = "",
    onNavigate: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val file = remember { java.io.File(context.filesDir, "snippets/snippets.json") }
    // SnippetStore's constructor reads and JSON-parses the file, so it (and
    // every save) runs on Dispatchers.IO, not during composition or on a click.
    var store by remember { mutableStateOf<SnippetStore?>(null) }
    var snippets by remember { mutableStateOf<List<Snippet>>(emptyList()) }
    var folders by remember { mutableStateOf<List<SnippetFolder>>(emptyList()) }
    var message by remember { mutableStateOf<String?>(null) }
    // The folder being renamed, or a blank one standing for "add a folder".
    var namingFolder by remember { mutableStateOf<SnippetFolder?>(null) }
    var deletingFolder by remember { mutableStateOf<SnippetFolder?>(null) }

    LaunchedEffect(Unit) {
        val s = withContext(Dispatchers.IO) { SnippetStore(file) }
        snippets = s.items()
        folders = s.folders()
        store = s
    }

    fun mutate(block: (SnippetStore) -> Unit) {
        val s = store ?: return
        scope.launch {
            withContext(Dispatchers.IO) {
                block(s)
                s.save()
            }
            snippets = s.items()
            folders = s.folders()
        }
    }

    val snackbar = LocalSettingsSnackbar.current
    val undoLabel = stringResource(CommonR.string.common_undo)

    /**
     * Removes [snippet] at once and offers the way back for a few seconds.
     *
     * Undo restores the list the delete was made against rather than adding the
     * snippet back: [SnippetStore.remove] also unlinks it from every snippet
     * that pointed at it, and an add would hand it a new id those links would
     * not find — see [SnippetStore.replaceAll].
     */
    fun deleteWithUndo(snippet: Snippet) {
        val before = store?.items() ?: return
        mutate { it.remove(snippet.id) }
        snackbar?.undo(
            message = context.safeString(R.string.expander_deleted_snackbar, snippet.label),
            undoLabel = undoLabel,
        ) {
            mutate { it.replaceAll(before) }
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(SnippetFile.MIME_TYPE),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val current = snippets
        val currentFolders = folders
        scope.launch {
            // detekt's K1 frontend reads the `use` block as unreachable here;
            // it is not (the file is written and the flag returned).
            @Suppress("UnreachableCode")
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.requireOutputStream(uri).use { out ->
                        out.write(
                            SnippetFile.encode(
                                current,
                                appVersion = BuildConfig.VERSION_CODE,
                                appVersionName = BuildConfig.VERSION_NAME,
                                folders = currentFolders,
                                images = SnippetStore.imageBytes(context.filesDir, current),
                            ).toByteArray(),
                        )
                    } ?: error("no stream")
                }.isSuccess
            }
            message = if (ok) {
                context.resources.safeQuantityString(
                    R.plurals.expander_saved_count, current.size, current.size,
                )
            } else {
                context.getString(R.string.expander_export_error)
            }
        }
    }

    // An Espanso file is somebody else's, in a format that cannot say
    // everything this app's own can, so it is described and confirmed before
    // anything is written. The app's own format applies straight away, exactly
    // as it always has.
    var pendingImport by remember { mutableStateOf<SnippetPayload.Parsed?>(null) }
    var pendingExport by remember { mutableStateOf<List<ContentText>>(emptyList()) }
    var importSource by remember { mutableStateOf(false) }
    // Whether the file being picked was asked for as a table, which lets one
    // with no header row through, read by position.
    var expectTable by remember { mutableStateOf(false) }
    var exportTarget by remember { mutableStateOf(false) }
    var publishing by remember { mutableStateOf(false) }
    if (publishing) PublishSnippetsDialog(snippets, folders) { publishing = false }
    var urlPrompt by remember { mutableStateOf(false) }
    var packagePrompt by remember { mutableStateOf(false) }
    var manifest by remember { mutableStateOf(EspansoManifest("", "", "")) }
    var busy by remember { mutableStateOf(false) }

    /** Writes [parsed] into the store, under a folder when it names one. */
    fun applyImport(parsed: SnippetPayload.Parsed, folderName: String?) {
        val s = store ?: return
        scope.launch {
            withContext(Dispatchers.IO) {
                // Whole snippets, not a handful of named fields: rebuilding them
                // would quietly drop whatever the format gained last. An Espanso
                // file has no folders of its own, so it lands in one named after
                // the package, which is what gives it a single off switch.
                val target = folderName?.trim()?.takeIf { it.isNotEmpty() }?.let { s.addFolder(it).id } ?: 0L
                s.addAll(parsed.snippets, parsed.folders, fallbackFolderId = target, images = parsed.images)
                // The adds are in-memory only; save() writes the file.
                s.save()
            }
            snippets = s.items()
            folders = s.folders()
            message = buildString {
                append(
                    context.resources.safeQuantityString(
                        R.plurals.expander_imported_count,
                        parsed.snippets.size,
                        parsed.snippets.size,
                    ),
                )
                if (parsed.notes.isNotEmpty()) {
                    append("\n\n")
                    append(context.getString(R.string.expander_import_repairs_title))
                    // The reader hands back a resource and its arguments, so the
                    // note is worded here.
                    for (line in parsed.notes) append("\n• ${line.resolve(context)}")
                }
            }
        }
    }

    /** Reads whatever was picked, then either applies it or asks first. */
    fun offerImport(uri: Uri) {
        if (store == null) return
        scope.launch {
            val name = WMFileTypes.displayName(context, uri)
            val parsed = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.readBytesCapped(uri)
                        ?.let { SnippetPayload.read(it, name, expectTable) }
                }.getOrNull()
            }
            when {
                parsed == null -> message = context.getString(R.string.expander_import_error)
                parsed.isForeign -> pendingImport = parsed
                else -> applyImport(parsed, folderName = null)
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri -> uri?.let(::offerImport) }

    val espansoExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(EspansoWriter.MIME_TYPE),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val current = snippets
        val currentFolders = folders
        scope.launch {
            val written = withContext(Dispatchers.IO) {
                // Encoding is inside the runCatching, not in front of it: a
                // throw out here would escape the coroutine and take the
                // process with it rather than reaching the error dialog.
                runCancellable {
                    val export = EspansoWriter.encodeMatchFile(current, currentFolders)
                    context.contentResolver.requireOutputStream(uri).use {
                        it.write(export.text.toByteArray())
                    }
                    export.notes
                }.getOrNull()
            }
            if (written == null) {
                message = context.getString(R.string.expander_export_error)
            } else {
                pendingExport = written
                if (written.isEmpty()) {
                    message = context.resources.safeQuantityString(
                        R.plurals.expander_saved_count, current.size, current.size,
                    )
                }
            }
        }
    }

    val textExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(SnippetText.MIME_TYPE),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val current = snippets
        val currentFolders = folders
        val header = listOf(
            context.getString(R.string.expander_text_header_1),
            context.getString(R.string.expander_text_header_2),
        )
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCancellable {
                    val body = SnippetText.encode(current, currentFolders, header)
                    context.contentResolver.requireOutputStream(uri).use { it.write(body.toByteArray()) }
                }.isSuccess
            }
            message = if (ok) {
                context.resources.safeQuantityString(R.plurals.expander_saved_count, current.size, current.size)
            } else {
                context.getString(R.string.expander_export_error)
            }
        }
    }

    val packageExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(EspansoWriter.PACKAGE_MIME_TYPE),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val current = snippets
        val currentFolders = folders
        val currentManifest = manifest
        scope.launch {
            val written = withContext(Dispatchers.IO) {
                // Encoding inside the runCatching, for the reason spelled out
                // on the match-file launcher above.
                runCancellable {
                    val (bytes, notes) = EspansoWriter.encodePackage(current, currentFolders, currentManifest)
                    context.contentResolver.requireOutputStream(uri).use { it.write(bytes) }
                    notes
                }.getOrNull()
            }
            if (written == null) {
                message = context.getString(R.string.expander_export_error)
            } else {
                pendingExport = written
                if (written.isEmpty()) {
                    message = context.resources.safeQuantityString(
                        R.plurals.expander_saved_count, current.size, current.size,
                    )
                }
            }
        }
    }

    message?.let { text ->
        AlertDialog(
            onDismissRequest = { message = null },
            text = { Text(text) },
            confirmButton = {
                TextButton(onClick = { message = null }) {
                    Text(stringResource(CommonR.string.common_ok))
                }
            },
        )
    }

    RegisterAddFab(stringResource(R.string.expander_add_action)) { onNavigate("expander/edit/0") }
    // A search lists what it found, from every folder, and nothing else: the
    // cards, the options and the folders are the screen for browsing (#1914).
    val settled = rememberSettledQuery(query)
    if (settled.isNotBlank()) {
        val folderNames = remember(folders) { folders.associate { it.id to it.name } }
        val found = remember(snippets, settled) { searchSnippets(snippets, settled) }
        SnippetGroup(
            title = pluralStringResource(R.plurals.expander_search_found, found.size, found.size),
            snippets = found,
            empty = stringResource(R.string.expander_search_empty, settled.trim()),
            onOpen = { snippet -> onNavigate("expander/edit/${snippet.id}") },
            onDelete = ::deleteWithUndo,
            onReorder = {},
            folders = folders,
            onDeleteMany = { picked ->
                val before = store?.items() ?: return@SnippetGroup
                mutate { s -> picked.forEach { s.remove(it.id) } }
                snackbar?.undo(
                    message = context.resources.safeQuantityString(R.plurals.expander_deleted_many_snackbar, picked.size, picked.size),
                    undoLabel = undoLabel,
                ) { mutate { it.replaceAll(before) } }
            },
            highlight = settled,
            folderNames = folderNames,
        )
    } else {
        AddonStoreGroup(AddonType.Snippets, onNavigate)
        // Reference, not settings: closed until asked for, so the page is the
        // snippets and not a table everyone scrolls past.
        ExpandableCard(title = stringResource(R.string.expander_variables_title)) {
            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                // Live examples: expand the actual templates so the preview always
                // matches what an insertion would produce right now. The variables
                // the IME alone can fill in get a stand-in example instead.
                for (variable in SnippetVariable.entries) {
                    VariableRow(
                        variable.token,
                        stringResource(variable.descriptionRes),
                        sampleFor(variable),
                    )
                }
                VariableRow(
                    "{date:…}", stringResource(R.string.expander_var_date_pattern_info),
                    // The format people ask for by name (#1916), so the card shows
                    // how to write it rather than a pattern nobody wanted.
                    SnippetStore.expand("{date:yyyy-MM-dd}"),
                )
                VariableRow(
                    "{bullets:3}", stringResource(R.string.expander_var_bullets_info),
                    SnippetStore.expand("{bullets:3}").replace(SnippetStore.CURSOR_MARKER, ""),
                )
                VariableRow(
                    "{list:3}", stringResource(R.string.expander_var_list_info),
                    SnippetStore.expand("{list:3}").replace(SnippetStore.CURSOR_MARKER, ""),
                )
                VariableRow(
                    "{location}", stringResource(R.string.expander_var_location_info),
                    stringResource(R.string.expander_var_location_sample),
                )
                VariableRow(
                    "{place:Home}", stringResource(R.string.expander_var_place_info),
                    stringResource(R.string.expander_var_place_sample),
                )
                VariableRow(
                    "{ask:Name}", stringResource(R.string.expander_var_ask_info),
                    stringResource(R.string.expander_var_ask_sample),
                )
                VariableRow(
                    "{get:name}", stringResource(R.string.expander_var_get_info),
                    stringResource(R.string.expander_var_get_sample),
                )
                VariableRow(
                    "{set:name=…}", stringResource(R.string.expander_var_set_info),
                    stringResource(R.string.expander_var_set_sample),
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.expander_variables_info),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        SnippetValuesGroup(snippets)
        ExpandableCard(title = stringResource(R.string.expander_pattern_title)) {
            Text(
                stringResource(R.string.expander_pattern_info),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        Spacer(Modifier.height(12.dp))
        SettingsGroup(stringResource(R.string.expander_behaviour_title)) {
            item(level = SettingLevel.STANDARD) {
                ChoiceSetting(
                    title = R.string.expander_multi_expand_title,
                    subtitle = stringResource(R.string.expander_multi_expand_subtitle),
                    info = stringResource(R.string.expander_multi_expand_info),
                    options = listOf(
                        MultiExpandMode.CHIPS_ONLY to
                            stringResource(R.string.expander_multi_expand_chips_label),
                        MultiExpandMode.INSERT_FIRST to
                            stringResource(R.string.expander_multi_expand_insert_label),
                    ),
                    selected = settings.watch { it.suggestionStrip.snippetMultiExpand },
                    default = SettingsDefaults.suggestionStrip.snippetMultiExpand,
                    detail = { mode ->
                        ChoiceDetail(
                            stringResource(
                                if (mode == MultiExpandMode.INSERT_FIRST) {
                                    R.string.expander_multi_expand_insert_desc
                                } else {
                                    R.string.expander_multi_expand_chips_desc
                                },
                            ),
                        )
                    },
                ) { scope.launch { repository.setSnippetMultiExpand(it) } }
            }
            item(level = SettingLevel.STANDARD) {
                SliderSetting(
                    R.string.expander_grid_columns_title,
                    subtitle = stringResource(R.string.expander_grid_columns_subtitle),
                    value = settings.watch { it.suggestionStrip.snippetGridColumns }.toFloat(),
                    range = 1f..6f,
                    steps = wholeSteps(1f..6f),
                    display = { it.toInt().toString() },
                    info = stringResource(R.string.expander_grid_columns_info),
                    default = SettingsDefaults.suggestionStrip.snippetGridColumns.toFloat(),
                ) { scope.launch { repository.setSnippetGridColumns(it.toInt()) } }
            }
            item(level = SettingLevel.STANDARD) {
                ToggleSetting(
                    R.string.expander_titles_only_title,
                    stringResource(R.string.expander_titles_only_subtitle),
                    settings.watch { it.suggestionStrip.snippetTitlesOnly },
                    default = SettingsDefaults.suggestionStrip.snippetTitlesOnly,
                    info = stringResource(R.string.expander_titles_only_info),
                ) { scope.launch { repository.setSnippetTitlesOnly(it) } }
            }
            item(level = SettingLevel.STANDARD) {
                ToggleSetting(
                    R.string.expander_show_triggers_title,
                    stringResource(R.string.expander_show_triggers_subtitle),
                    settings.watch { it.suggestionStrip.snippetShowTriggers },
                    default = SettingsDefaults.suggestionStrip.snippetShowTriggers,
                    info = stringResource(R.string.expander_show_triggers_info),
                ) { scope.launch { repository.setSnippetShowTriggers(it) } }
            }
            item(level = SettingLevel.STANDARD) {
                ToggleSetting(
                    R.string.expander_panel_stays_title,
                    stringResource(R.string.expander_panel_stays_subtitle),
                    settings.watch { it.suggestionStrip.snippetPanelStays },
                    default = SettingsDefaults.suggestionStrip.snippetPanelStays,
                    info = stringResource(R.string.expander_panel_stays_info),
                ) { scope.launch { repository.setSnippetPanelStays(it) } }
            }
            item(level = SettingLevel.ADVANCED) {
                ToggleSetting(
                    R.string.expander_secure_fields_title,
                    stringResource(R.string.expander_secure_fields_subtitle),
                    settings.watch { it.suggestionStrip.snippetsInSecureFields },
                    info = stringResource(R.string.expander_secure_fields_info),
                    default = SettingsDefaults.suggestionStrip.snippetsInSecureFields,
                ) { scope.launch { repository.setSnippetsInSecureFields(it) } }
            }
            item(level = SettingLevel.ADVANCED) {
                ToggleSetting(
                    R.string.expander_number_fields_title,
                    stringResource(R.string.expander_number_fields_subtitle),
                    settings.watch { it.suggestionStrip.snippetsInNumberFields },
                    info = stringResource(R.string.expander_number_fields_info),
                    default = SettingsDefaults.suggestionStrip.snippetsInNumberFields,
                ) { scope.launch { repository.setSnippetsInNumberFields(it) } }
            }
            item(level = SettingLevel.ADVANCED) {
                ChoiceSetting(
                    title = R.string.expander_escape_title,
                    subtitle = stringResource(R.string.expander_escape_subtitle),
                    info = stringResource(R.string.expander_escape_info),
                    options = listOf(
                        "\\" to stringResource(R.string.expander_escape_backslash_label),
                        "`" to stringResource(R.string.expander_escape_backtick_label),
                        "" to stringResource(R.string.expander_escape_off_label),
                    ),
                    selected = settings.watch { it.suggestionStrip.snippetEscape },
                    default = SettingsDefaults.suggestionStrip.snippetEscape,
                ) { scope.launch { repository.setSnippetEscape(it) } }
            }
            item(level = SettingLevel.ADVANCED) {
                ToggleSetting(
                    R.string.expander_backspace_undo_title,
                    stringResource(R.string.expander_backspace_undo_subtitle),
                    settings.watch { it.suggestionStrip.backspaceUndoesSnippet },
                    info = stringResource(R.string.expander_backspace_undo_info),
                    default = SettingsDefaults.suggestionStrip.backspaceUndoesSnippet,
                ) { scope.launch { repository.setBackspaceUndoesSnippet(it) } }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton(
                onClick = { importSource = true },
            ) { Text(stringResource(CommonR.string.common_import)) }
            OutlinedButton(
                onClick = { exportTarget = true },
                enabled = snippets.isNotEmpty(),
            ) { Text(stringResource(CommonR.string.common_export)) }
            OutlinedButton(
                onClick = { onNavigate(SNIPPETS_TEXT_ROUTE) },
            ) { Text(stringResource(R.string.expander_text_action)) }
        }
        Spacer(Modifier.height(12.dp))
        // The pencil is the one way into every destructive or fiddly thing a list
        // of folders can do: without it a folder row is a name, a count and one
        // switch, and a tap opens the folder rather than a rename dialog nobody
        // asked for.
        var editingFolders by rememberSaveable { mutableStateOf(false) }
        val canEditFolders = folders.isNotEmpty()
        LaunchedEffect(canEditFolders) { if (!canEditFolders) editingFolders = false }
        // Where hub.espanso.org package links are looked up.
        ServerFieldsGroup(repository, settings, repos = listOf(ServiceRepo.ESPANSO_HUB), level = SettingLevel.ADVANCED)
        SettingsGroup(
            stringResource(R.string.expander_folders_title),
            info = stringResource(R.string.expander_folders_info),
            action = if (canEditFolders) {
                {
                    EditListButton(
                        editing = editingFolders,
                        description = stringResource(R.string.expander_folder_order_title),
                    ) { editingFolders = !editingFolders }
                }
            } else null,
        ) {
            // The reorder list is a mode of this group, not a setting: Show
            // switched-off settings greyed it in over the folders (#1112).
            item(visible = editingFolders && canEditFolders, waitsOnSetting = false) {
                ReorderableColumn(
                    folders,
                    label = { it.name },
                    onReorder = { ordered -> mutate { s -> s.reorderFolders(ordered.map { it.id }) } },
                    onDelete = { folder -> deletingFolder = folder },
                    // A folder list is perfectly good empty, so the last one
                    // goes the same way as the rest.
                    keepLast = false,
                    modifier = Modifier.padding(horizontal = 16.dp),
                ) { folder ->
                    Icon(folderIcon(folder), contentDescription = null)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        folder.name,
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            for (folder in folders) {
                if (editingFolders) break
                item(key = folder.id) {
                    val count = snippets.count { it.folderId == folder.id }
                    WmRow(
                        title = folder.name,
                        icon = folderIcon(folder),
                        subtitle = buildString {
                            append(
                                pluralStringResource(R.plurals.expander_folder_count, count, count),
                            )
                            if (!folder.enabled) {
                                append(" • ")
                                append(stringResource(R.string.expander_folder_off_label))
                            }
                        },
                        // The row opens the folder, the way the keyboard's own
                        // snippet panel does. Renaming, the icon and deleting all
                        // live one level in or behind the pencil, and a swipe away.
                        onClick = { onNavigate("expander/folder/${folder.id}") },
                        swipeActions = listOf(
                            SwipeAction(
                                Icons.Outlined.DriveFileRenameOutline,
                                stringResource(R.string.expander_folder_rename_title),
                            ) { namingFolder = folder },
                            deleteSwipeAction(stringResource(CommonR.string.common_delete)) {
                                deletingFolder = folder
                            },
                        ),
                        trailing = {
                            val switchDesc = stringResource(
                                R.string.expander_folder_switch_desc, folder.name,
                            )
                            Switch(
                                checked = folder.enabled,
                                onCheckedChange = { on ->
                                    mutate { it.setFolderEnabled(folder.id, on) }
                                },
                                modifier = Modifier.semantics { contentDescription = switchDesc },
                            )
                        },
                    )
                }
            }
            item {
                WmRow(
                    title = stringResource(R.string.expander_folder_new_action),
                    icon = Icons.Outlined.Add,
                    onClick = { namingFolder = SnippetFolder(id = 0, name = "") },
                )
            }
        }
        // Only what is in no folder: a folder's snippets are inside it now. The
        // heading changes rather than disappearing, because the group carries the
        // pencil and a heading is the only thing that can hold one.
        val loose = snippets.filter { it.folderId == 0L }
        SnippetGroup(
            title = stringResource(
                if (folders.isEmpty()) R.string.expander_snippets_title else R.string.expander_no_folder_title,
            ),
            snippets = loose,
            // Two different nothings: no snippets at all, and none that are loose
            // because every one of them is filed somewhere.
            empty = stringResource(
                if (folders.isEmpty()) R.string.expander_snippets_empty else R.string.expander_no_folder_empty,
            ),
            onOpen = { snippet -> onNavigate("expander/edit/${snippet.id}") },
            onDelete = ::deleteWithUndo,
            onReorder = { ordered -> mutate { s -> s.reorder(regrouped(snippets, ordered)) } },
            folders = folders,
            onDeleteMany = { picked ->
                val before = store?.items() ?: return@SnippetGroup
                mutate { s -> picked.forEach { s.remove(it.id) } }
                snackbar?.undo(
                    message = context.resources.safeQuantityString(R.plurals.expander_deleted_many_snackbar, picked.size, picked.size),
                    undoLabel = undoLabel,
                ) { mutate { it.replaceAll(before) } }
            },
        )
    }

    namingFolder?.let { folder ->
        SnippetFolderNameDialog(
            initial = folder,
            onDismiss = { namingFolder = null },
            onSave = { name ->
                mutate { s ->
                    if (folder.id == 0L) s.addFolder(name) else s.renameFolder(folder.id, name)
                }
                namingFolder = null
            },
        )
    }

    deletingFolder?.let { folder ->
        SnippetFolderDeleteDialog(
            folder = folder,
            count = snippets.count { it.folderId == folder.id },
            onDismiss = { deletingFolder = null },
            onDelete = { withSnippets ->
                mutate { it.removeFolder(folder.id, withSnippets) }
                deletingFolder = null
            },
        )
    }

    if (importSource) {
        SnippetSourceDialog(
            title = R.string.expander_import_source_title,
            options = listOf(
                R.string.expander_source_native to R.string.expander_source_native_body,
                R.string.expander_source_espanso to R.string.expander_source_espanso_body,
                R.string.expander_source_csv to R.string.expander_source_csv_body,
                R.string.expander_source_gboard to R.string.expander_source_gboard_body,
                R.string.expander_source_text to R.string.expander_source_text_body,
                // Last, so dropping it on the offline build moves no index below.
                *if (OfflineBuild.isThisBuild) {
                    emptyArray<Pair<Int, Int>>()
                } else {
                    arrayOf(R.string.expander_source_url to R.string.expander_source_url_body)
                },
            ),
            onDismiss = { importSource = false },
            onPick = { index ->
                importSource = false
                expectTable = index == 2
                when (index) {
                    0 -> importLauncher.launch(SnippetFile.IMPORT_MIME_TYPES)
                    1, 2, 3, 4 -> importLauncher.launch(SnippetPayload.IMPORT_MIME_TYPES)
                    else -> urlPrompt = true
                }
            },
        )
    }

    var sharing by remember { mutableStateOf<ShareOffer?>(null) }
    sharing?.let { offer -> ShareLinkDialog(offer) { sharing = null } }

    if (exportTarget) {
        SnippetSourceDialog(
            title = R.string.expander_export_target_title,
            options = listOf(
                R.string.expander_target_link to R.string.expander_target_link_body,
                R.string.expander_target_native to R.string.expander_target_native_body,
                R.string.expander_target_espanso to R.string.expander_target_espanso_body,
                R.string.expander_target_package to R.string.expander_target_package_body,
                R.string.expander_target_text to R.string.expander_target_text_body,
                R.string.expander_target_community to R.string.expander_target_community_body,
            ),
            onDismiss = { exportTarget = false },
            onPick = { index ->
                exportTarget = false
                when (index) {
                    0 -> sharing = snippetOffer(context, snippets, folders) {
                        exportLauncher.launch(SnippetFile.fileName())
                    }
                    1 -> exportLauncher.launch(SnippetFile.fileName())
                    2 -> espansoExportLauncher.launch(EspansoWriter.FILE_NAME)
                    3 -> packagePrompt = true
                    4 -> textExportLauncher.launch(SnippetText.FILE_NAME)
                    else -> publishing = true
                }
            },
        )
    }

    if (urlPrompt) {
        SnippetUrlDialog(
            busy = busy,
            onDismiss = { if (!busy) urlPrompt = false },
            onFetch = { pasted ->
                busy = true
                scope.launch {
                    val parsed = withContext(Dispatchers.IO) { fetchEspanso(pasted) }
                    busy = false
                    urlPrompt = false
                    when {
                        parsed == null -> message = context.getString(R.string.expander_url_error)
                        parsed.isForeign -> pendingImport = parsed
                        else -> applyImport(parsed, folderName = null)
                    }
                }
            },
        )
    }

    pendingImport?.let { parsed ->
        SnippetEspansoImportDialog(
            parsed = parsed,
            onDismiss = { pendingImport = null },
            onImport = { folderName ->
                pendingImport = null
                applyImport(parsed, folderName)
            },
        )
    }

    if (packagePrompt) {
        SnippetPackageDialog(
            onDismiss = { packagePrompt = false },
            onExport = { built ->
                packagePrompt = false
                manifest = built
                packageExportLauncher.launch("${EspansoManifest.sanitizeName(built.name)}.zip")
            },
        )
    }

    val exportNotesRail = rememberScrollRailState()
    if (pendingExport.isNotEmpty()) {
        val lines = pendingExport
        AlertDialog(
            onDismissRequest = { pendingExport = emptyList() },
            title = { Text(stringResource(R.string.expander_export_notes_title)) },
            text = {
                ScrollRail(
                    state = exportNotesRail,
                    modifier = Modifier.heightIn(max = DialogScrollMaxHeight),
                ) {
                    for (line in lines) Text("• ${line.resolve(context)}")
                }
            },
            confirmButton = {
                TextButton(onClick = { pendingExport = emptyList() }) {
                    Text(stringResource(CommonR.string.common_ok))
                }
            },
        )
    }
}
/**
 * One folder: its name, its icon, its switch, and the snippets inside it.
 *
 * A screen rather than the dialog the main page used to open, because a folder
 * row there now opens the folder — the same gesture the keyboard's own snippet
 * panel has always had — and everything the dialog held has to land somewhere.
 * Its own [SnippetStore] for the same reason [SnippetEditor] has one: the
 * screens are separate destinations and the file is the one thing they share.
 *
 * [onGone] backs out of a folder that is not there: deleted from the list
 * behind this screen, or a link to an id that never existed.
 */
@Composable
internal fun SnippetFolderScreen(
    settings: LiveSettings,
    folderId: Long,
    onNavigate: (String) -> Unit,
    onGone: () -> Unit,
    /** What the search field pinned over the folder holds (#1914); "" for the whole folder. */
    query: String = "",
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val file = remember { java.io.File(context.filesDir, "snippets/snippets.json") }
    var store by remember { mutableStateOf<SnippetStore?>(null) }
    var snippets by remember { mutableStateOf<List<Snippet>>(emptyList()) }
    var folder by remember { mutableStateOf<SnippetFolder?>(null) }
    var loaded by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var pickingIcon by remember { mutableStateOf(false) }
    var bulkEditing by remember { mutableStateOf(false) }

    LaunchedEffect(folderId) {
        val s = withContext(Dispatchers.IO) { SnippetStore(file) }
        snippets = s.items()
        folder = s.folder(folderId)
        store = s
        loaded = true
    }

    fun mutate(block: (SnippetStore) -> Unit) {
        val s = store ?: return
        scope.launch {
            withContext(Dispatchers.IO) {
                block(s)
                s.save()
            }
            snippets = s.items()
            folder = s.folder(folderId)
        }
    }

    val snackbar = LocalSettingsSnackbar.current
    val undoLabel = stringResource(CommonR.string.common_undo)

    /**
     * Removes [snippet] at once and offers the way back for a few seconds.
     *
     * Undo restores the list the delete was made against rather than adding the
     * snippet back: [SnippetStore.remove] also unlinks it from every snippet
     * that pointed at it, and an add would hand it a new id those links would
     * not find — see [SnippetStore.replaceAll].
     */
    fun deleteWithUndo(snippet: Snippet) {
        val before = store?.items() ?: return
        mutate { it.remove(snippet.id) }
        snackbar?.undo(
            message = context.safeString(R.string.expander_deleted_snackbar, snippet.label),
            undoLabel = undoLabel,
        ) {
            mutate { it.replaceAll(before) }
        }
    }

    val here = folder
    LaunchedEffect(loaded, here) { if (loaded && here == null) onGone() }
    if (here == null) return

    RegisterAddFab(stringResource(R.string.expander_add_action)) {
        onNavigate("expander/folder/$folderId/new")
    }
    // Searching inside a folder looks at this folder's snippets alone, and
    // puts the folder's own settings away while it does (#1914).
    val settled = rememberSettledQuery(query)
    val searching = settled.isNotBlank()
    val inThisFolder = snippets.filter { it.folderId == folderId }
    if (searching) {
        val found = remember(snippets, settled, folderId) { searchSnippets(inThisFolder, settled) }
        SnippetGroup(
            title = pluralStringResource(R.plurals.expander_search_found, found.size, found.size),
            snippets = found,
            empty = stringResource(R.string.expander_search_empty, settled.trim()),
            onOpen = { snippet -> onNavigate("expander/edit/${snippet.id}") },
            onDelete = ::deleteWithUndo,
            onReorder = {},
            folders = listOf(here),
            onDeleteMany = { picked ->
                val before = store?.items() ?: return@SnippetGroup
                mutate { s -> picked.forEach { s.remove(it.id) } }
                snackbar?.undo(
                    message = context.resources.safeQuantityString(R.plurals.expander_deleted_many_snackbar, picked.size, picked.size),
                    undoLabel = undoLabel,
                ) { mutate { it.replaceAll(before) } }
            },
            highlight = settled,
        )
    }
    if (!searching) SettingsGroup(stringResource(R.string.expander_folder_settings_title)) {
        item {
            WmRow(
                title = stringResource(R.string.expander_folder_name_label),
                subtitle = here.name,
                icon = Icons.Outlined.Folder,
                onClick = { renaming = true },
            )
        }
        item {
            WmRow(
                title = stringResource(R.string.expander_folder_icon_title),
                subtitle = stringResource(R.string.expander_folder_icon_subtitle),
                icon = folderIcon(here),
                onClick = { pickingIcon = true },
            )
        }
        item {
            ToggleSetting(
                title = R.string.expander_folder_enabled_title,
                subtitle = stringResource(R.string.expander_folder_enabled_subtitle),
                checked = here.enabled,
                onChange = { on -> mutate { it.setFolderEnabled(folderId, on) } },
                info = stringResource(R.string.expander_folder_enabled_info),
            )
        }
        // One option for every snippet here at once (#1122): the built-in
        // folders hold dozens, and the editor changes one at a time.
        val inFolder = snippets.count { it.folderId == folderId }
        item(visible = inFolder > 0, waitsOnSetting = false) {
            WmRow(
                title = stringResource(R.string.expander_folder_bulk_title),
                subtitle = pluralStringResource(R.plurals.expander_folder_bulk_subtitle, inFolder, inFolder),
                icon = Icons.Outlined.Tune,
                onClick = { bulkEditing = true },
            )
        }
    }
    if (!searching) SnippetGroup(
        title = stringResource(R.string.expander_snippets_title),
        snippets = inThisFolder,
        empty = stringResource(R.string.expander_folder_empty),
        onOpen = { snippet -> onNavigate("expander/edit/${snippet.id}") },
        onDelete = ::deleteWithUndo,
        // The whole store's order, with only this folder's part of it rewritten
        // — see [regrouped].
        onReorder = { ordered -> mutate { s -> s.reorder(regrouped(snippets, ordered)) } },
        folders = listOf(here),
        onDeleteMany = { picked ->
            val before = store?.items() ?: return@SnippetGroup
            mutate { s -> picked.forEach { s.remove(it.id) } }
            snackbar?.undo(
                message = context.resources.safeQuantityString(R.plurals.expander_deleted_many_snackbar, picked.size, picked.size),
                undoLabel = undoLabel,
            ) { mutate { it.replaceAll(before) } }
        },
    )

    if (renaming) {
        SnippetFolderNameDialog(
            initial = here,
            onDismiss = { renaming = false },
            onSave = { name ->
                mutate { it.renameFolder(folderId, name) }
                renaming = false
            },
        )
    }
    if (bulkEditing) {
        SnippetBulkEditDialog(
            settings = settings,
            onDismiss = { bulkEditing = false },
            onApply = { edit ->
                bulkEditing = false
                val before = store?.items() ?: return@SnippetBulkEditDialog
                mutate { it.editFolder(folderId, edit) }
                snackbar?.undo(
                    message = context.safeString(R.string.expander_folder_bulk_done_snackbar, here.name),
                    undoLabel = undoLabel,
                ) {
                    mutate { it.replaceAll(before) }
                }
            },
        )
    }
    if (pickingIcon) {
        ModeIconPickerDialog(
            selected = here.icon,
            onPick = { id ->
                pickingIcon = false
                mutate { it.setFolderIcon(folderId, id) }
            },
            onDismiss = { pickingIcon = false },
            title = stringResource(R.string.expander_folder_icon_picker_title),
            clearLabel = stringResource(R.string.expander_folder_icon_none_label),
        )
    }
}
/**
 * Fetches an Espanso file from a pasted address and reads it.
 *
 * A Hub package page names a package without saying where its files are, so
 * that shape takes two requests: list the package's versions, take the newest,
 * then fetch that version's `package.yml`. Everything else is one.
 *
 * Blocking, so call it on IO. Every failure is null; the dialog says the same
 * thing whichever step it was, because none of the differences is something the
 * person pasting a link can act on.
 */
private fun fetchEspanso(pasted: String): SnippetPayload.Parsed? {
    val target = EspansoHub.resolve(pasted) ?: return null
    val url = when (target) {
        is EspansoHub.Target.Direct -> target.url
        is EspansoHub.Target.HubPackage -> {
            val listingUrl = target.contentsUrl ?: return null
            val listing = runCancellable {
                ToolHttp.get(listingUrl, source = NetSource.LINK_IMPORT, route = NetLog.pathOf(listingUrl))
            }.getOrNull() ?: return null
            val version = EspansoHub.newestVersion(listing) ?: return null
            target.packageUrl(version)
        }
    }
    val temp = java.io.File.createTempFile("espanso", null)
    return try {
        runCancellable {
            ToolHttp.download(
                url, temp, maxBytes = EspansoFile.MAX_BYTES.toLong(),
                source = NetSource.LINK_IMPORT, route = NetLog.pathOf(url),
            )
        }.getOrNull() ?: return null
        SnippetPayload.read(temp, url.substringAfterLast('/'))
    } finally {
        temp.delete()
    }
}
/** A short list of ways to do the thing, one row each. */
@Composable
private fun SnippetSourceDialog(
    @StringRes title: Int,
    options: List<Pair<Int, Int>>,
    onDismiss: () -> Unit,
    onPick: (Int) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(title)) },
        text = {
            Column {
                options.forEachIndexed { index, (label, body) ->
                    WmRow(
                        title = stringResource(label),
                        supporting = { Text(stringResource(body)) },
                        onClick = { onPick(index) },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(CommonR.string.common_cancel)) }
        },
    )
}

/** [snippets] to share as a link, or through [onFile] as a file. */
private fun snippetOffer(
    context: android.content.Context,
    snippets: List<Snippet>,
    folders: List<SnippetFolder>,
    onFile: () -> Unit,
) = ShareOffer(
    kind = ShareLink.Kind.SNIPPETS,
    title = context.getString(R.string.share_link_snippets_title),
    picturesLeftOut = snippets.any { it.image != null },
    onFile = onFile,
) { ShareText.snippets(snippets, folders) }

/** Asks for an address to fetch a snippet file from. */
@Composable
private fun SnippetUrlDialog(busy: Boolean, onDismiss: () -> Unit, onFetch: (String) -> Unit) {
    var url by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.expander_url_title)) },
        text = {
            Column {
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text(stringResource(R.string.expander_url_label)) },
                    singleLine = true,
                    enabled = !busy,
                )
                DialogNote(stringResource(R.string.expander_url_body))
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy && url.isNotBlank(),
                onClick = { onFetch(url) },
            ) { Text(stringResource(CommonR.string.common_import)) }
        },
        dismissButton = {
            TextButton(enabled = !busy, onClick = onDismiss) {
                Text(stringResource(CommonR.string.common_cancel))
            }
        },
    )
}
/**
 * What a foreign file holds and what it loses, before any of it is written:
 * an Espanso file, a table, or Gboard's dictionary.
 *
 * The notes are the point of the dialog. An Espanso file can say things this app
 * has no equivalent for, and finding that out after the import is worse than
 * being told and deciding.
 */
@Composable
private fun SnippetEspansoImportDialog(
    parsed: SnippetPayload.Parsed,
    onDismiss: () -> Unit,
    onImport: (String) -> Unit,
) {
    val context = LocalContext.current
    var folderName by remember { mutableStateOf(parsed.suggestedName) }
    val rail = rememberScrollRailState()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                pluralStringResource(
                    when (parsed.source) {
                        SnippetPayload.Source.CSV -> R.plurals.expander_csv_import_title
                        SnippetPayload.Source.GBOARD -> R.plurals.expander_gboard_import_title
                        SnippetPayload.Source.TEXT -> R.plurals.expander_text_import_title
                        else -> R.plurals.expander_espanso_import_title
                    },
                    parsed.snippets.size,
                    parsed.snippets.size,
                ),
            )
        },
        text = {
            ScrollRail(
                state = rail,
                modifier = Modifier.heightIn(max = DialogScrollMaxHeight),
            ) {
                OutlinedTextField(
                    value = folderName,
                    onValueChange = { folderName = it },
                    label = { Text(stringResource(R.string.expander_espanso_folder_label)) },
                    singleLine = true,
                )
                DialogNote(stringResource(R.string.expander_espanso_folder_body))
                if (parsed.notes.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        stringResource(R.string.expander_espanso_changes_title),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(4.dp))
                    for (line in parsed.notes) DialogNote("• ${line.resolve(context)}")
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = parsed.snippets.isNotEmpty(),
                onClick = { onImport(folderName) },
            ) { Text(stringResource(CommonR.string.common_import)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(CommonR.string.common_cancel)) }
        },
    )
}
/** The handful of things an Espanso package's manifest has to declare. */
@Composable
private fun SnippetPackageDialog(onDismiss: () -> Unit, onExport: (EspansoManifest) -> Unit) {
    var name by remember { mutableStateOf("") }
    var author by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    val cleaned = remember(name) { EspansoManifest.sanitizeName(name) }
    val rail = rememberScrollRailState()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.expander_package_title)) },
        text = {
            ScrollRail(
                state = rail,
                modifier = Modifier.heightIn(max = DialogScrollMaxHeight),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.expander_package_name_label)) },
                    singleLine = true,
                )
                // The specification allows lowercase letters, digits and hyphens
                // only, so show what the name will actually become.
                DialogNote(stringResource(R.string.expander_package_name_body, cleaned))
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = author,
                    onValueChange = { author = it },
                    label = { Text(stringResource(R.string.expander_package_author_label)) },
                    singleLine = true,
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(stringResource(R.string.expander_package_description_label)) },
                    singleLine = true,
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = {
                    onExport(
                        EspansoManifest(
                            name = cleaned,
                            title = name.trim(),
                            description = description.trim(),
                            author = author.trim(),
                        ),
                    )
                },
            ) { Text(stringResource(CommonR.string.common_export)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(CommonR.string.common_cancel)) }
        },
    )
}
/**
 * The pencil that puts a list into edit mode, and the tick that takes it out.
 *
 * One button on a group heading rather than a control per row: in edit mode
 * the rows themselves change — the folder switch gives way to a handle and a
 * bin — so the heading is the only place the toggle can live without moving
 * every time the list does.
 */
@Composable
private fun EditListButton(editing: Boolean, description: String, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(
            if (editing) Icons.Outlined.Check else Icons.Outlined.Edit,
            contentDescription = description,
        )
    }
}
/**
 * The icon a folder wears: its own when it picked one, a folder otherwise.
 *
 * Not [ModeIcons.icon], whose fallback is a mode's `Tune` glyph — the same
 * catalogue, a different default.
 */
private fun folderIcon(folder: SnippetFolder): ImageVector =
    ModeIcons.iconOrNull(folder.icon) ?: Icons.Outlined.Folder
/**
 * [all]'s ids, with the members of [ordered] rewritten into the new order.
 *
 * `SnippetStore.reorder` takes one order for the whole store, and a screen only
 * ever reorders one group of it — the snippets in a folder, or the ones in
 * none. Naively passing the group alone would lift it above everything else,
 * so instead each of the positions the group already held is filled with the
 * next snippet the drag put there and nothing outside the group moves.
 *
 * Internal rather than private so [SnippetRegroupTest] can pin that: it is the
 * one piece of this screen with an answer that can be wrong rather than ugly.
 */
internal fun regrouped(all: List<Snippet>, ordered: List<Snippet>): List<Long> {
    // Only the ones still in the store. A drag raced against a delete hands
    // back a snippet that has gone, and with it in the queue there would be one
    // more id to place than there are places, so the last group member would be
    // written twice and the first would vanish. Dropping it first makes the two
    // counts equal by construction.
    val here = all.mapTo(HashSet()) { it.id }
    val queue = ArrayDeque(ordered.mapNotNull { it.id.takeIf { id -> id in here } })
    val moving = queue.toHashSet()
    return all.map { snippet -> if (snippet.id in moving) queue.removeFirst() else snippet.id }
}
/**
 * One headed group of snippet rows, and the pencil that turns it into a list
 * you drag into order.
 *
 * The pencil replaced a "Snippet order" row that opened a dialog: the order
 * matters in two places at once — this list and the keyboard's panel — and a
 * dialog is a poor place to see either. In edit mode the rows shrink to their
 * labels, because a drag maps to a slot only while every row is the same
 * height.
 *
 * [empty] is drawn when there is nothing in the group, so the heading still
 * appears: a group with no rows at all draws nothing, and a folder you have
 * just opened has to say it is empty rather than look broken.
 */
@Composable
private fun SnippetGroup(
    title: String,
    snippets: List<Snippet>,
    empty: String,
    onOpen: (Snippet) -> Unit,
    onDelete: (Snippet) -> Unit,
    onReorder: (List<Snippet>) -> Unit,
    /** The folders the picked snippets may sit in, written into an export so they land in them again. */
    folders: List<SnippetFolder> = emptyList(),
    /** Deletes the picked snippets at once (the screen offers them back). */
    onDeleteMany: ((List<Snippet>) -> Unit)? = null,
    /**
     * A search's words (#1914): marked in each row's text and trigger, and
     * no pencil, since a list of what was found has no order of its own to
     * drag.
     */
    highlight: String = "",
    /** Folder names by id, for rows that come from more than one folder: each says which it is in. */
    folderNames: Map<Long, String> = emptyMap(),
) {
    var editing by rememberSaveable(title) { mutableStateOf(false) }
    // A long press on a snippet starts picking, as in the other lists of
    // things the user makes: taps then tick snippets, and the dock exports or
    // deletes every ticked one at once.
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pickedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    val livePicked = snippets.filter { it.id in pickedIds }
    val picking = livePicked.isNotEmpty() && !editing
    var pendingExport by remember { mutableStateOf<List<Snippet>?>(null) }
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(SnippetFile.MIME_TYPE),
    ) { uri ->
        val picked = pendingExport
        pendingExport = null
        if (uri == null || picked == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.requireOutputStream(uri).use { out ->
                        out.write(
                            SnippetFile.encode(
                                picked,
                                appVersion = BuildConfig.VERSION_CODE,
                                appVersionName = BuildConfig.VERSION_NAME,
                                folders = folders.filter { f -> picked.any { it.folderId == f.id } },
                                images = SnippetStore.imageBytes(context.filesDir, picked),
                            ).toByteArray(),
                        )
                    }
                }.isSuccess
            }
            pickedIds = emptySet()
            com.wasimaster.wmkeyboard.core.util.AppToast.makeText(
                context,
                if (ok) {
                    context.resources.safeQuantityString(R.plurals.expander_saved_count, picked.size, picked.size)
                } else {
                    context.getString(R.string.expander_export_error)
                },
                com.wasimaster.wmkeyboard.core.util.AppToast.LENGTH_LONG,
            ).show()
        }
    }
    var sharing by remember { mutableStateOf<ShareOffer?>(null) }
    sharing?.let { offer -> ShareLinkDialog(offer) { sharing = null } }
    androidx.activity.compose.BackHandler(enabled = picking) { pickedIds = emptySet() }
    if (picking) {
        RegisterDock {
            PickBar(
                count = livePicked.size,
                allPicked = livePicked.size == snippets.size,
                onClear = { pickedIds = emptySet() },
                onSelectAll = { pickedIds = snippets.mapTo(HashSet()) { it.id } },
                onExport = {
                    val picked = livePicked
                    sharing = snippetOffer(context, picked, folders) {
                        pendingExport = picked
                        exportLauncher.launch(SnippetFile.fileName())
                    }
                },
                onDelete = onDeleteMany?.let { delete ->
                    {
                        val doomed = livePicked
                        pickedIds = emptySet()
                        delete(doomed)
                    }
                },
            )
        }
    }
    // Deleting down to one snippet takes the pencil away, so the flag has to
    // come down with it or adding a second would land straight back in a mode
    // nothing on screen is offering to leave.
    val canEdit = snippets.size > 1 && highlight.isBlank()
    LaunchedEffect(canEdit) { if (!canEdit) editing = false }
    SettingsGroup(
        title,
        action = if (canEdit) {
            {
                EditListButton(
                    editing = editing,
                    description = stringResource(R.string.expander_reorder_title),
                ) { editing = !editing }
            }
        } else null,
    ) {
        if (snippets.isEmpty()) {
            item {
                Text(
                    empty,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                )
            }
            return@SettingsGroup
        }
        if (editing && canEdit) {
            item {
                ReorderableColumn(
                    snippets,
                    label = { it.label },
                    onReorder = onReorder,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
            return@SettingsGroup
        }
        for (snippet in snippets) {
            // Keyed on the snippet, not on its place in the list: the swipe
            // state below is remembered per composition slot, and without
            // this the row that slides up into a deleted row's place would
            // inherit its dismissed state and disappear as well. The key also
            // lets the group close a deleted row in place, and open a new one.
            item(key = snippet.id) {
                SnippetRow(
                    snippet,
                    onEdit = { if (picking) pickedIds = pickedIds.toggled(snippet.id) else onOpen(snippet) },
                    onDelete = { onDelete(snippet) },
                    picking = picking,
                    picked = snippet.id in pickedIds,
                    onPick = { pickedIds = pickedIds.toggled(snippet.id) },
                    highlight = highlight,
                    folderName = folderNames[snippet.folderId],
                )
            }
        }
    }
}
/** One snippet in the Text Expander list: what it inserts, and what fires it. */
@Composable
private fun SnippetRow(
    snippet: Snippet,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    picking: Boolean = false,
    picked: Boolean = false,
    onPick: (() -> Unit)? = null,
    /** A search's words, marked where they are in the text and the trigger (#1914). */
    highlight: String = "",
    /** The folder the snippet is in, said on a line of its own; null to say nothing. */
    folderName: String? = null,
) {
    val delete = deleteSwipeAction(stringResource(CommonR.string.common_delete), onDelete)
    val mark = MaterialTheme.colorScheme.primary
    // Snippet ids are numbers; an install records the batch it added as one
    // comma-joined list of them.
    HighlightableItem(snippet.id.toString()) {
        WmRow(
            title = snippet.label,
            supporting = {
                Column {
                    // A picture snippet is listed with its picture: it has no
                    // words to preview.
                    snippet.image?.takeIf { SnippetStore.isFileName(it) }?.let { stored ->
                        Text(SnippetStore.fileNameOf(stored), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.MiddleEllipsis)
                        return@Column
                    }
                    val picture = snippet.image?.let { SnippetStore.imageFile(LocalContext.current.filesDir, it) }
                    if (picture != null) {
                        coil3.compose.AsyncImage(
                            model = picture,
                            contentDescription = stringResource(R.string.rows_snippet_picture_desc),
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            modifier = Modifier
                                .padding(top = 4.dp)
                                .size(48.dp)
                                .clip(androidx.compose.foundation.shape.RoundedCornerShape(6.dp)),
                        )
                        return@Column
                    }
                    if (highlight.isBlank()) {
                        Text(snippet.text, maxLines = 2)
                    } else {
                        // From the first match on, when it would be past the
                        // two lines a row shows.
                        Text(markedExcerpt(snippet.text, highlight, mark), maxLines = 2)
                    }
                    val preview = SnippetStore.expandWithCursor(
                        snippet.text,
                        context = SNIPPET_PREVIEW_CONTEXT,
                    ).text
                    if (snippet.text != preview) {
                        Text(
                            stringResource(R.string.expander_inserts_as_label, preview),
                            maxLines = 2,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    // What the snippet has beyond one text: how many things it
                    // can insert, and how many other snippets it reaches. Both
                    // are invisible in the preview above, which shows only the
                    // default.
                    val expansions = snippet.expansions().size
                    val linked = snippet.children.size
                    if (expansions > 1 || linked > 0) {
                        val parts = buildList {
                            if (expansions > 1) {
                                add(
                                    pluralStringResource(
                                        R.plurals.expander_expansion_count,
                                        expansions,
                                        expansions,
                                    ),
                                )
                            }
                            if (linked > 0) {
                                add(
                                    pluralStringResource(
                                        R.plurals.expander_linked_count,
                                        linked,
                                        linked,
                                    ),
                                )
                            }
                        }
                        Text(
                            parts.joinToString(" • "),
                            maxLines = 1,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    // Aliases sit on the same line as the trigger: they are the
                    // same rule spelled more than once, not a second thing the
                    // row has to explain.
                    val trigger = snippet.spellings().takeIf { it.isNotEmpty() }?.joinToString(", ")
                    val pattern = snippet.triggerPattern
                    // Which of the two lines a trigger gets is only about
                    // wording: one asks first, the other rewrites what you
                    // typed, and the row has to say which.
                    if (trigger != null) {
                        val line = stringResource(
                            if (snippet.confirm) {
                                R.string.expander_trigger_asks_label
                            } else {
                                R.string.expander_trigger_label
                            },
                            trigger,
                        )
                        Text(
                            if (highlight.isBlank()) AnnotatedString(line) else marked(line, highlight, mark),
                            maxLines = 1,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else if (pattern != null) {
                        Text(
                            stringResource(
                                if (snippet.confirm) {
                                    R.string.expander_pattern_asks_label
                                } else {
                                    R.string.expander_pattern_label
                                },
                                pattern,
                            ),
                            maxLines = 1,
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (folderName != null) {
                        Text(
                            stringResource(R.string.expander_search_in_folder, folderName),
                            maxLines = 1,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            // The row opens the editor, as a folder row opens its folder. A
            // pencil button beside a row that is already the target for the
            // same thing is one target too many.
            onClick = onEdit,
            onLongClick = onPick,
            leading = if (picking) {
                { androidx.compose.material3.Checkbox(checked = picked, onCheckedChange = null) }
            } else {
                null
            },
            // A long swipe deletes outright: the screen offers the snippet
            // back from the undo bar, so it is never lost to a slip.
            swipeActions = if (picking) emptyList() else listOf(delete),
            fullSwipe = if (picking) null else delete,
            trailing = if (picking) null else {
                {
                    IconButton(onClick = onDelete) {
                        Icon(
                            Icons.Outlined.Delete,
                            contentDescription = stringResource(CommonR.string.common_delete),
                        )
                    }
                }
            },
        )
    }
}
/** How long the snippet search waits for typing to rest before the list follows it (#1914). */
private const val SNIPPET_SEARCH_REST_MS = 150L

/** Characters of a snippet's text a search row may skip to show its first match. */
private const val SNIPPET_EXCERPT_LEAD = 40

/**
 * The search field pinned over the snippet screens (#1914): it finds snippets
 * by trigger, name, text and tag, from every folder on the main screen and
 * from the one that is open on a folder's.
 */
@Composable
internal fun SnippetSearchField(query: String, onQueryChange: (String) -> Unit) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = { Text(stringResource(R.string.expander_search_hint)) },
        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(Icons.Outlined.Close, contentDescription = stringResource(CommonR.string.common_clear))
                }
            }
        },
        singleLine = true,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

/**
 * [query] once the typing has rested, and at once when it is emptied. The
 * rows are not lazy, so a list that followed every letter would redraw them
 * all between one key and the next, which is what made a long word list
 * stutter (#1595).
 */
@Composable
private fun rememberSettledQuery(query: String): String {
    var settled by remember { mutableStateOf(query) }
    LaunchedEffect(query) {
        if (query.isNotBlank()) delay(SNIPPET_SEARCH_REST_MS)
        settled = query
    }
    return settled
}

/**
 * The snippets [query] finds (#1914): every word of it somewhere in a
 * snippet's triggers, name, pattern, texts or tags, accents and punctuation
 * aside, or the query as typed, which is how a trigger that is all
 * punctuation (`;;`) is found. A trigger that is the query comes first, then
 * one that starts with it, then a name that has it, then the rest, each in
 * the stored order.
 */
internal fun searchSnippets(snippets: List<Snippet>, query: String): List<Snippet> {
    val raw = query.trim().lowercase()
    if (raw.isEmpty()) return snippets
    val words = normalizeForSearch(raw).split(' ').filter { it.isNotEmpty() }
    val found = snippets.mapNotNull { snippet ->
        val spellings = snippet.spellings().map { it.lowercase() }
        val hay = buildString {
            append(snippet.label).append('\n')
            spellings.forEach { append(it).append('\n') }
            snippet.triggerPattern?.let { append(it).append('\n') }
            snippet.expansions().forEach { append(it).append('\n') }
            snippet.tags.forEach { append(it).append('\n') }
        }
        val literal = hay.contains(raw, ignoreCase = true)
        val byWords = words.isNotEmpty() && normalizeForSearch(hay).let { text -> words.all { text.contains(it) } }
        if (!literal && !byWords) return@mapNotNull null
        val rank = when {
            spellings.any { it == raw } -> 0
            spellings.any { it.startsWith(raw) } -> 1
            snippet.label.contains(raw, ignoreCase = true) -> 2
            else -> 3
        }
        rank to snippet
    }
    // sortedBy is stable, so each rank keeps the stored order.
    return found.sortedBy { it.first }.map { it.second }
}

/** [text] with each word of [query] in it marked in [color] and bold, case aside. */
private fun marked(text: String, query: String, color: Color): AnnotatedString {
    val words = query.trim().split(' ', '\t').filter { it.isNotEmpty() }
    if (words.isEmpty()) return AnnotatedString(text)
    val spans = ArrayList<IntRange>()
    for (word in words) {
        var at = text.indexOf(word, ignoreCase = true)
        while (at >= 0) {
            spans += at until at + word.length
            at = text.indexOf(word, startIndex = at + word.length, ignoreCase = true)
        }
    }
    if (spans.isEmpty()) return AnnotatedString(text)
    spans.sortBy { it.first }
    return buildAnnotatedString {
        var from = 0
        for (span in spans) {
            if (span.first < from) continue
            append(text, from, span.first)
            withStyle(SpanStyle(color = color, fontWeight = FontWeight.Bold)) { append(text, span.first, span.last + 1) }
            from = span.last + 1
        }
        append(text, from, text.length)
    }
}

/**
 * [text] [marked] for [query], from a little before the first match when that
 * is too far in for a two-line row to reach, with "…" for what was skipped.
 */
private fun markedExcerpt(text: String, query: String, color: Color): AnnotatedString {
    val first = query.trim().split(' ', '\t').filter { it.isNotEmpty() }
        .mapNotNull { word -> text.indexOf(word, ignoreCase = true).takeIf { it >= 0 } }
        .minOrNull()
    if (first == null || first <= SNIPPET_EXCERPT_LEAD) return marked(text, query, color)
    // Back to the start of a word, a few words before the match.
    var start = first - SNIPPET_EXCERPT_LEAD / 2
    while (start > 0 && !text[start - 1].isWhitespace()) start--
    // Never a lone half of a surrogate pair.
    if (start > 0 && text[start].isLowSurrogate()) start--
    return marked("…" + text.substring(start), query, color)
}

/** Names a new folder, or renames one. A blank [initial] name means new. */
@Composable
private fun SnippetFolderNameDialog(
    initial: SnippetFolder,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var name by remember(initial.id) { mutableStateOf(initial.name) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(
                    if (initial.id == 0L) {
                        R.string.expander_folder_new_title
                    } else {
                        R.string.expander_folder_rename_title
                    },
                ),
            )
        },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(stringResource(R.string.expander_folder_name_label)) },
                singleLine = true,
            )
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = { onSave(name.trim()) }) {
                Text(stringResource(CommonR.string.common_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(CommonR.string.common_cancel)) }
        },
    )
}
/** One answer of [SnippetBulkEditDialog]: leave each snippet as it is, or set the option on or off. */
private enum class BulkChoice { LEAVE, ON, OFF }

private fun BulkChoice.value(): Boolean? = when (this) {
    BulkChoice.LEAVE -> null
    BulkChoice.ON -> true
    BulkChoice.OFF -> false
}

/**
 * Sets options on every snippet of a folder at once (#1122). Each starts at
 * "Leave as is", so Apply changes only what was picked. The editor's own rules
 * hold: a snippet matched by a pattern takes no capitals and no early
 * expansion, and one that asks first never expands early.
 */
@Composable
private fun SnippetBulkEditDialog(settings: LiveSettings, onDismiss: () -> Unit, onApply: (SnippetBulkEdit) -> Unit) {
    var languages by remember { mutableStateOf<List<String>?>(null) }
    var propagate by remember { mutableStateOf(BulkChoice.LEAVE) }
    var style by remember { mutableStateOf<UppercaseStyle?>(null) }
    var confirm by remember { mutableStateOf(BulkChoice.LEAVE) }
    var immediate by remember { mutableStateOf(BulkChoice.LEAVE) }
    val leave = stringResource(R.string.expander_folder_bulk_leave)
    val on = stringResource(R.string.expander_folder_bulk_on)
    val off = stringResource(R.string.expander_folder_bulk_off)
    val triState = listOf(BulkChoice.LEAVE to leave, BulkChoice.ON to on, BulkChoice.OFF to off)
    val edit = SnippetBulkEdit(
        propagateCase = propagate.value(),
        uppercaseStyle = style,
        confirm = confirm.value(),
        immediate = immediate.value(),
        languages = languages,
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.expander_folder_bulk_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                ChoiceControl(
                    options = triState,
                    selected = propagate,
                    label = stringResource(R.string.rows_snippet_propagate_case_label),
                    modifier = Modifier.padding(vertical = 6.dp),
                    onChange = { propagate = it },
                )
                if (propagate != BulkChoice.OFF) {
                    ChoiceControl(
                        options = listOf(
                            null to leave,
                            UppercaseStyle.CAPITALIZE to stringResource(R.string.rows_snippet_case_first_label),
                            UppercaseStyle.CAPITALIZE_WORDS to stringResource(R.string.rows_snippet_case_words_label),
                            UppercaseStyle.UPPERCASE to stringResource(R.string.rows_snippet_case_all_label),
                        ),
                        selected = style,
                        label = stringResource(R.string.rows_snippet_case_style_label),
                        modifier = Modifier.padding(vertical = 6.dp),
                        onChange = { style = it },
                    )
                }
                ChoiceControl(
                    options = triState,
                    selected = confirm,
                    label = stringResource(R.string.rows_snippet_confirm_label),
                    modifier = Modifier.padding(vertical = 6.dp),
                    onChange = { confirm = it },
                )
                ChoiceControl(
                    options = triState,
                    selected = immediate,
                    label = stringResource(R.string.rows_snippet_immediate_label),
                    modifier = Modifier.padding(vertical = 6.dp),
                    onChange = { immediate = it },
                )
                SnippetLanguageChoice(settings, languages, leave) { languages = it }
                DialogNote(stringResource(R.string.expander_folder_bulk_note))
            }
        },
        confirmButton = {
            TextButton(enabled = !edit.isEmpty, onClick = { onApply(edit) }) {
                Text(stringResource(R.string.expander_folder_bulk_apply))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(CommonR.string.common_cancel)) }
        },
    )
}

/**
 * Asks what should happen to a folder's snippets before the folder goes.
 *
 * The switch, not a second button: Cancel has to stay reachable, and three
 * buttons in an alert is how the destructive one gets tapped by accident. It
 * starts off, so the plain answer — the folder goes, the writing stays — is the
 * one a hurried tap gives. An empty folder is not asked about at all.
 */
@Composable
private fun SnippetFolderDeleteDialog(
    folder: SnippetFolder,
    count: Int,
    onDismiss: () -> Unit,
    onDelete: (withSnippets: Boolean) -> Unit,
) {
    var withSnippets by remember(folder.id) { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.expander_folder_delete_title, folder.name)) },
        text = if (count == 0) {
            null
        } else {
            {
                Column {
                    Text(pluralStringResource(R.plurals.expander_folder_delete_body, count, count))
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.expander_folder_delete_all_action),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        Switch(checked = withSnippets, onCheckedChange = { withSnippets = it })
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onDelete(withSnippets) }) {
                Text(stringResource(CommonR.string.common_delete))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(CommonR.string.common_cancel)) }
        },
    )
}
/**
 * Stand-in values so the settings preview shows a realistic expansion.
 *
 * The getter is composable because one of the stand-ins is text the user
 * reads. Every read of this property has to sit in a composable body.
 */
private val SNIPPET_PREVIEW_CONTEXT: SnippetStore.Companion.Context
    @Composable get() = SnippetStore.Companion.Context(
        clipboard = "…",
        appName = stringResource(R.string.rows_snippet_preview_app_name),
        packageName = "com.example.app",
        selection = "…",
        battery = { 85 },
        language = "English",
        // The values as saved (#1913); a preview reads them and keeps nothing.
        values = snippetValues(LocalContext.current).access,
    )

/** The settings' own reading of the saved values (#1913), one a process; see [snippetValues]. */
private var settingsSnippetValues: SnippetValues? = null

/**
 * The values snippets keep (#1913), read from the file the keyboard writes.
 * It is read again whenever the keyboard has written it since.
 */
internal fun snippetValues(context: android.content.Context): SnippetValues =
    settingsSnippetValues ?: SnippetValues(java.io.File(context.applicationContext.filesDir, SnippetValues.FILE_PATH))
        .also { settingsSnippetValues = it }

/**
 * The values snippets keep between insertions (#1913), to see, change, start
 * off or forget by hand. Shown once a snippet reads or writes one, or one is
 * saved. Read again whenever the page comes back, since the keyboard writes
 * them as it types.
 */
@Composable
private fun SnippetValuesGroup(snippets: List<Snippet>) {
    val context = LocalContext.current
    val store = remember { snippetValues(context) }
    var values by remember { mutableStateOf(store.all()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { values = store.all() }
    val used = remember(snippets) {
        snippets.any { snippet -> snippet.expansions().any { "{get:" in it || "{set:" in it } }
    }
    if (!used && values.isEmpty()) return
    // The name being changed, or "" for a new one; null while no dialog is up.
    var editing by remember { mutableStateOf<String?>(null) }
    SettingsGroup(
        stringResource(R.string.expander_values_title),
        info = stringResource(R.string.expander_values_info),
    ) {
        for ((name, value) in values) {
            item(key = "value:$name") {
                WmRow(
                    title = name,
                    supporting = {
                        Text(
                            value,
                            maxLines = 2,
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    onClick = { editing = name },
                )
            }
        }
        item {
            ActionRow(
                R.string.expander_values_add_title,
                subtitle = stringResource(R.string.expander_values_add_subtitle),
                action = stringResource(R.string.expander_values_add_action),
            ) { editing = "" }
        }
        item(visible = values.isNotEmpty(), waitsOnSetting = false) {
            ActionRow(
                R.string.expander_values_clear_title,
                subtitle = null,
                action = stringResource(R.string.expander_values_clear_action),
                confirm = stringResource(R.string.expander_values_clear_confirm),
            ) {
                store.clear()
                values = store.all()
            }
        }
    }
    editing?.let { name ->
        SnippetValueDialog(
            name = name,
            value = values[name].orEmpty(),
            taken = values.keys,
            onDismiss = { editing = null },
            onForget = {
                store.remove(name)
                values = store.all()
                editing = null
            },
        ) { newName, newValue ->
            if (name.isNotEmpty() && newName != name) store.remove(name)
            store.put(newName, newValue)
            values = store.all()
            editing = null
        }
    }
}

/**
 * Changes one saved value, its name too, or starts a new one when [name] is
 * blank. A name is a letter or `_` and then letters, digits and `_`; capitals
 * don't count, so one already [taken] is refused.
 */
@Composable
private fun SnippetValueDialog(
    name: String,
    value: String,
    taken: Set<String>,
    onDismiss: () -> Unit,
    onForget: () -> Unit,
    onSave: (String, String) -> Unit,
) {
    var newName by remember(name) { mutableStateOf(name) }
    var newValue by remember(name) { mutableStateOf(value) }
    val key = newName.trim().lowercase(java.util.Locale.ROOT)
    val nameOk = SnippetValues.isName(key) && (key == name || key !in taken)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.expander_values_edit_title)) },
        text = {
            Column {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text(stringResource(R.string.expander_values_name_label)) },
                    isError = newName.isNotBlank() && !nameOk,
                    singleLine = true,
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = newValue,
                    onValueChange = { newValue = it.take(SnippetValues.MAX_VALUE_CHARS) },
                    label = { Text(stringResource(R.string.expander_values_value_label)) },
                    maxLines = 4,
                )
                DialogNote(stringResource(R.string.expander_values_edit_note))
            }
        },
        confirmButton = {
            TextButton(enabled = nameOk, onClick = { onSave(key, newValue) }) {
                Text(stringResource(CommonR.string.common_save))
            }
        },
        dismissButton = {
            Row {
                if (name.isNotEmpty()) {
                    TextButton(onClick = onForget) { Text(stringResource(R.string.expander_values_forget)) }
                }
                TextButton(onClick = onDismiss) { Text(stringResource(CommonR.string.common_cancel)) }
            }
        },
    )
}
/**
 * Example value for the reference card. Most variables can be expanded for
 * real; the ones that depend on the keyboard's live context (clipboard, app,
 * selection) get a description of what they'd produce instead.
 */
@Composable
private fun sampleFor(variable: SnippetVariable): String = when (variable) {
    SnippetVariable.CLIP -> stringResource(R.string.rows_snippet_sample_clip)
    SnippetVariable.SELECTION -> stringResource(R.string.rows_snippet_sample_selection)
    SnippetVariable.APP -> "Messages"
    SnippetVariable.PACKAGE -> "com.google.android.apps.messaging"
    SnippetVariable.CURSOR -> stringResource(R.string.rows_snippet_sample_cursor)
    SnippetVariable.BATTERY -> "85%"
    SnippetVariable.LANGUAGE -> "English"
    SnippetVariable.TAB -> stringResource(R.string.expander_var_tab_sample)
    else -> SnippetStore.expand(variable.token)
}
/** One row in the template-variable reference card. */
@Composable
private fun VariableRow(variable: String, meaning: String, example: String) {
    Row(modifier = Modifier.padding(vertical = 3.dp)) {
        Text(
            variable,
            style = MaterialTheme.typography.bodyMedium,
            fontFamily = FontFamily.Monospace,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.width(96.dp),
        )
        Column {
            Text(meaning, style = MaterialTheme.typography.bodyMedium)
            Text(
                stringResource(R.string.rows_snippet_variable_example, example),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
/** How a snippet expands as the user types: on one word, or on a pattern. */
private enum class SnippetTriggerMode { WORD, PATTERN }
/**
 * Adds or edits one snippet.
 *
 * A screen and not a dialog. The dialog said seven controls did not fit a
 * phone one, and a snippet now has a list of expansions, a list of triggers, a
 * list of links, tags and a behaviour choice on top of those. A screen also
 * has somewhere to put the soft keyboard, which a dialog holding a three-line
 * text field does not.
 *
 * [snippetId] is 0 for a snippet that does not exist yet. [initialFolderId] is
 * the folder such a snippet starts in — 0 for none, and whichever folder page
 * the Add button was pressed on otherwise.
 */
@Composable
internal fun SnippetEditor(
    settings: LiveSettings,
    snippetId: Long,
    initialFolderId: Long = 0,
    onDone: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val file = remember { java.io.File(context.filesDir, "snippets/snippets.json") }
    // Its own store, loaded off the main thread exactly as the list screen's
    // is: the two screens are separate destinations and the file is the one
    // thing they share.
    var store by remember { mutableStateOf<SnippetStore?>(null) }
    var all by remember { mutableStateOf<List<Snippet>>(emptyList()) }
    var folders by remember { mutableStateOf<List<SnippetFolder>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }
    LaunchedEffect(snippetId) {
        val s = withContext(Dispatchers.IO) { SnippetStore(file) }
        all = s.items()
        folders = s.folders()
        store = s
        loaded = true
    }
    if (!loaded) return
    val initial = all.firstOrNull { it.id == snippetId }
    SnippetEditorForm(
        settings = settings,
        initial = initial,
        all = all,
        folders = folders,
        initialFolderId = initialFolderId,
        onSave = { draft ->
            val s = store ?: return@SnippetEditorForm
            scope.launch {
                withContext(Dispatchers.IO) {
                    if (initial == null) s.add(draft) else s.update(draft)
                    s.save()
                }
                onDone()
            }
        },
        onCancel = onDone,
    )
}
/**
 * The editor's fields, once the store behind them has loaded.
 *
 * Split from [SnippetEditor] so every `remember` here is keyed on a snippet
 * that already exists: a draft seeded from a value that arrives one frame late
 * starts empty and stays empty.
 */
@Composable
@Suppress("LongMethod")
private fun SnippetEditorForm(
    settings: LiveSettings,
    initial: Snippet?,
    all: List<Snippet>,
    folders: List<SnippetFolder>,
    initialFolderId: Long,
    onSave: (Snippet) -> Unit,
    onCancel: () -> Unit,
) {
    var label by remember { mutableStateOf(initial?.label.orEmpty()) }
    var folderId by remember { mutableLongStateOf(initial?.folderId ?: initialFolderId) }
    var expansions by remember {
        mutableStateOf(initial?.expansions() ?: listOf(""))
    }
    var openExpansion by remember { mutableStateOf<Int?>(if (initial == null) 0 else null) }
    var triggers by remember { mutableStateOf(initial?.spellings().orEmpty()) }
    var triggerDraft by remember { mutableStateOf("") }
    var tags by remember { mutableStateOf(initial?.tags.orEmpty()) }
    var tagDraft by remember { mutableStateOf("") }
    var children by remember { mutableStateOf(initial?.children.orEmpty()) }
    var pickingLinks by remember { mutableStateOf(false) }
    var pattern by remember { mutableStateOf(TextFieldValue(initial?.triggerPattern.orEmpty())) }
    var words by remember {
        mutableIntStateOf(
            initial?.triggerWords?.takeIf { it in 1..SnippetMatcher.MAX_WORDS }
                ?: SnippetMatcher.DEFAULT_WORDS,
        )
    }
    var mode by remember {
        mutableStateOf(
            if (initial?.triggerPattern.isNullOrBlank()) {
                SnippetTriggerMode.WORD
            } else {
                SnippetTriggerMode.PATTERN
            },
        )
    }
    var confirm by remember { mutableStateOf(initial?.confirm == true) }
    var immediate by remember { mutableStateOf(initial?.immediate == true) }
    var insideWords by remember { mutableStateOf(initial?.insideWords == true) }
    var propagateCase by remember { mutableStateOf(initial?.propagateCase == true) }
    var uppercaseStyle by remember {
        mutableStateOf(initial?.uppercaseStyle ?: UppercaseStyle.CAPITALIZE)
    }
    var multiExpand by remember { mutableStateOf(initial?.multiExpand ?: MultiExpand.DEFAULT) }
    var offerFrom by remember { mutableIntStateOf(initial?.offerFrom ?: 0) }
    var languages by remember { mutableStateOf(initial?.languages.orEmpty()) }
    var image by remember { mutableStateOf(initial?.image) }
    val context = LocalContext.current
    val pictureScope = rememberCoroutineScope()
    // Copied into the snippets' own folder the moment it is picked, so the
    // snippet never depends on a URI that another app may stop granting.
    val pickPicture = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        pictureScope.launch {
            val name = withContext(Dispatchers.IO) { copySnippetPicture(context, uri) }
            if (name != null) {
                image = name
            } else {
                com.wasimaster.wmkeyboard.core.util.AppToast.makeText(
                    context,
                    R.string.rows_snippet_picture_failed,
                    com.wasimaster.wmkeyboard.core.util.AppToast.LENGTH_LONG,
                ).show()
            }
        }
    }

    // Any other file (a PDF, a document) goes in as an attachment.
    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        pictureScope.launch {
            val name = withContext(Dispatchers.IO) { copySnippetFile(context, uri) }
            if (name != null) {
                image = name
            } else {
                com.wasimaster.wmkeyboard.core.util.AppToast.makeText(
                    context,
                    R.string.rows_snippet_file_failed,
                    com.wasimaster.wmkeyboard.core.util.AppToast.LENGTH_LONG,
                ).show()
            }
        }
    }

    val fault = remember(pattern.text) { SnippetMatcher.validate(pattern.text) }
    val word = mode == SnippetTriggerMode.WORD
    val patternOk = word || fault == null
    // The half-typed chip counts: somebody who types a trigger and presses Save
    // meant that trigger, and losing it to a missing Enter is a bug report.
    val allTriggers = remember(triggers, triggerDraft) {
        triggers + listOfNotNull(triggerDraft.trim().takeIf(String::isNotEmpty))
    }
    val allTags = remember(tags, tagDraft) {
        tags + listOfNotNull(tagDraft.trim().takeIf(String::isNotEmpty))
    }
    val kept = expansions.filter { it.isNotBlank() }
    // A picture snippet needs no words: the picture is what it inserts.
    val valid = label.isNotBlank() && (kept.isNotEmpty() || image != null) && patternOk

    // The snippet as the fields describe it right now: what Save writes, and
    // what the back check compares against the snippet as it was opened.
    fun draft() = Snippet(
        id = initial?.id ?: 0,
        label = label.trim(),
        text = kept.firstOrNull().orEmpty(),
        alternates = kept.drop(1),
        createdAt = initial?.createdAt ?: 0,
        trigger = if (word) allTriggers.firstOrNull() else null,
        aliases = if (word) allTriggers.drop(1) else emptyList(),
        propagateCase = word && propagateCase,
        uppercaseStyle = uppercaseStyle,
        triggerPattern = if (word) null else pattern.text.trim().ifBlank { null },
        triggerWords = if (word) 0 else words,
        confirm = confirm,
        // Only a word trigger that rewrites on its own can fire early: a
        // pattern is matched over whole words, and asking has nothing to fire.
        immediate = word && !confirm && immediate,
        insideWords = word && !confirm && immediate && insideWords,
        folderId = folderId,
        // A link to something deleted while this screen was open is not a link.
        children = children.filter { id -> all.any { it.id == id } },
        tags = allTags,
        multiExpand = multiExpand,
        // A picture has no text whose start could be typed (#1714).
        offerFrom = if (image == null) offerFrom else 0,
        image = image,
        languages = languages,
    )
    // Issue #471: Save sat under every field, where nobody scrolled to it, and
    // back threw the edit away without a word, on a settings app where every
    // other screen saves as it goes. So Save floats where it is always in
    // reach, and leaving with changes asks first.
    val opened = remember { draft() }
    val dirty = draft() != opened
    var leaveOpen by remember { mutableStateOf(false) }
    BackHandler(enabled = dirty) { leaveOpen = true }
    RegisterFab {
        ExtendedFloatingActionButton(
            onClick = { if (valid) onSave(draft()) },
            icon = { Icon(Icons.Outlined.Check, contentDescription = null) },
            text = { Text(stringResource(CommonR.string.common_save)) },
            containerColor = if (valid) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            },
            contentColor = if (valid) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
            },
        )
    }

    // It pads itself by the keyboard, so the window must not pan as well.
    ResizeForKeyboard()
    Column(modifier = Modifier.imePadding()) {
        SettingsGroup {
            item {
                SettingsBlock {
                    OutlinedTextField(
                        value = label,
                        onValueChange = { label = it },
                        label = { Text(stringResource(R.string.rows_snippet_label_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            // Only once there is a folder to pick. A picker whose one choice is
            // "None" teaches nothing and costs a row.
            if (folders.isNotEmpty()) {
                item {
                    ChoiceControl(
                        options = listOf(
                            0L to stringResource(R.string.rows_snippet_folder_none_label),
                        ) + folders.map { it.id to it.name },
                        selected = folderId,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        label = stringResource(R.string.rows_snippet_folder_label),
                        detail = { id ->
                            ChoiceDetail(
                                icon = if (id == 0L) Icons.Outlined.Block
                                else Icons.Outlined.Folder,
                            )
                        },
                        onChange = { folderId = it },
                    )
                }
            }
        }

        SettingsGroup(stringResource(R.string.rows_snippet_picture_label), level = SettingLevel.STANDARD) {
            item {
                SnippetPictureSection(
                    image = image,
                    onPick = { pickPicture.launch("image/*") },
                    onPickFile = { pickFile.launch("*/*") },
                    onRemove = { image = null },
                )
            }
        }

        // YYYY-MM-DD is how a date is written in words, and in a pattern it
        // gives the week's year and the day of the year (#1916): right for
        // most of the year, wrong at New Year.
        val dateSlip = remember(kept) { kept.any(SnippetStore::hasDateLetterSlip) }
        // A picture snippet inserts the picture, so it has no words to edit.
        if (image == null) {
            SettingsGroup(stringResource(R.string.rows_snippet_expansions_label)) {
                item {
                    ExpansionListEditor(
                        expansions = expansions,
                        openIndex = openExpansion,
                        onOpenChange = { openExpansion = it },
                        onChange = { expansions = it },
                    )
                }
                item(visible = dateSlip, waitsOnSetting = false) {
                    SettingsBlock {
                        DialogNote(stringResource(R.string.expander_date_letters_note), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }

        // "Trigger" and not "Pattern": a pattern is one of the two things this
        // section can hold, and naming the section after the rarer one hid the
        // trigger words under a heading nobody read as theirs.
        SettingsGroup(stringResource(R.string.rows_snippet_trigger_group_label)) {
            item {
                SettingsBlock {
                    ChoiceControl(
                        options = listOf(
                            SnippetTriggerMode.WORD to
                                stringResource(R.string.rows_snippet_mode_word_label),
                            SnippetTriggerMode.PATTERN to
                                stringResource(R.string.rows_snippet_mode_pattern_label),
                        ),
                        selected = mode,
                        label = stringResource(R.string.rows_snippet_mode_label),
                        detail = { triggerMode ->
                            val word = triggerMode == SnippetTriggerMode.WORD
                            ChoiceDetail(
                                stringResource(
                                    if (word) R.string.rows_snippet_mode_word_desc
                                    else R.string.rows_snippet_mode_pattern_desc,
                                ),
                                if (word) Icons.Outlined.TextFields else Icons.Outlined.Code,
                            )
                        },
                        onChange = { mode = it },
                    )
                    Spacer(Modifier.height(8.dp))
                    if (word) {
                        ChipInputField(
                            chips = triggers,
                            draft = triggerDraft,
                            onChipsChange = { triggers = it },
                            onDraftChange = { triggerDraft = it },
                            label = stringResource(R.string.rows_snippet_triggers_label),
                            // A trigger may hold spaces — "gr db" is one
                            // trigger, not two — so only a comma, a tab or a
                            // newline means "that was the whole of one".
                            separators = setOf(',', '\t', '\n'),
                            monospace = true,
                            note = stringResource(R.string.rows_snippet_triggers_body),
                        )
                        if (allTriggers.size > SnippetStore.MAX_ALIASES + 1) {
                            // The store truncates silently; a screen that let
                            // that happen without saying so would be lying.
                            DialogNote(
                                pluralStringResource(
                                    R.plurals.rows_snippet_triggers_capped_error,
                                    SnippetStore.MAX_ALIASES + 1,
                                    SnippetStore.MAX_ALIASES + 1,
                                ),
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    } else {
                        SnippetPatternFields(
                            pattern = pattern,
                            onPatternChange = { pattern = it },
                            words = words,
                            onWordsChange = { words = it },
                            text = kept.firstOrNull().orEmpty(),
                            fault = fault,
                        )
                    }
                }
            }
            item(visible = word, level = SettingLevel.STANDARD) {
                ToggleSetting(
                    R.string.rows_snippet_propagate_case_label,
                    stringResource(R.string.rows_snippet_propagate_case_body),
                    checked = propagateCase,
                    info = stringResource(R.string.rows_snippet_propagate_case_info),
                ) { propagateCase = it }
            }
            // The style only means anything for a trigger typed with one
            // leading capital. An all-caps trigger always shouts.
            item(visible = word && propagateCase, level = SettingLevel.ADVANCED) {
                ChoiceControl(
                    options = listOf(
                        UppercaseStyle.CAPITALIZE to
                            stringResource(R.string.rows_snippet_case_first_label),
                        UppercaseStyle.CAPITALIZE_WORDS to
                            stringResource(R.string.rows_snippet_case_words_label),
                        UppercaseStyle.UPPERCASE to
                            stringResource(R.string.rows_snippet_case_all_label),
                    ),
                    selected = uppercaseStyle,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    label = stringResource(R.string.rows_snippet_case_style_label),
                    onChange = { uppercaseStyle = it },
                )
            }
        }

        SettingsGroup(stringResource(R.string.expander_behaviour_title)) {
            item(level = SettingLevel.STANDARD) {
                ToggleSetting(
                    R.string.rows_snippet_confirm_label,
                    stringResource(R.string.rows_snippet_confirm_body),
                    checked = confirm,
                    info = stringResource(R.string.rows_snippet_confirm_info),
                ) { confirm = it }
            }
            item(visible = word && !confirm, level = SettingLevel.STANDARD) {
                ToggleSetting(
                    R.string.rows_snippet_immediate_label,
                    stringResource(R.string.rows_snippet_immediate_body),
                    checked = immediate,
                    info = stringResource(R.string.rows_snippet_immediate_info),
                ) { immediate = it }
            }
            item(visible = word && !confirm && immediate, level = SettingLevel.ADVANCED) {
                ToggleSetting(
                    R.string.rows_snippet_inside_words_label,
                    stringResource(R.string.rows_snippet_inside_words_body),
                    checked = insideWords,
                    info = stringResource(R.string.rows_snippet_inside_words_info),
                ) { insideWords = it }
            }
            // Nothing to choose between until there is more than one thing to
            // insert, so the row appears when the snippet earns it.
            if (kept.size > 1 || children.isNotEmpty()) {
                item(level = SettingLevel.ADVANCED) {
                    ChoiceSetting(
                        title = R.string.rows_snippet_multi_expand_label,
                        options = listOf(
                            MultiExpand.DEFAULT to stringResource(
                                R.string.rows_snippet_multi_expand_default_label,
                                stringResource(
                                    multiExpandLabel(settings.watch { it.suggestionStrip.snippetMultiExpand }),
                                ),
                            ),
                            MultiExpand.CHIPS_ONLY to
                                stringResource(R.string.expander_multi_expand_chips_label),
                            MultiExpand.INSERT_FIRST to
                                stringResource(R.string.expander_multi_expand_insert_label),
                        ),
                        selected = multiExpand,
                        // Resetting a snippet's own answer means going back to
                        // following the app's.
                        default = MultiExpand.DEFAULT,
                        detail = { choice -> ChoiceDetail(stringResource(snippetMultiExpandDescRes(choice))) },
                        info = stringResource(R.string.rows_snippet_multi_expand_info),
                    ) { multiExpand = it }
                }
            }
            // #1714, #1740: offered by how its text starts, with or without a
            // trigger. A phone number from its first digits, a set of hashtags
            // from the hash.
            item(visible = image == null, level = SettingLevel.STANDARD) {
                ChoiceSetting(
                    title = R.string.rows_snippet_offer_from_label,
                    options = (listOf(0) + OFFER_FROM_CHOICES).map { n ->
                        n to if (n == 0) {
                            stringResource(R.string.rows_snippet_offer_from_off_label)
                        } else {
                            pluralStringResource(R.plurals.rows_snippet_offer_from_count, n, n)
                        }
                    },
                    selected = offerFrom,
                    default = 0,
                    info = stringResource(R.string.rows_snippet_offer_from_info),
                ) { offerFrom = it }
            }
        }

        SnippetLanguagesGroup(settings, languages) { languages = it }

        SettingsGroup(stringResource(R.string.rows_snippet_linked_label), level = SettingLevel.ADVANCED) {
            item {
                LinkedSnippetsSection(
                    children = children,
                    all = all,
                    selfId = initial?.id ?: 0L,
                    onChange = { children = it },
                    onAdd = { pickingLinks = true },
                )
            }
        }

        SettingsGroup(stringResource(R.string.rows_snippet_tags_label), level = SettingLevel.STANDARD) {
            item {
                SettingsBlock {
                    ChipInputField(
                        chips = tags,
                        draft = tagDraft,
                        onChipsChange = { tags = it },
                        onDraftChange = { tagDraft = it },
                        label = stringResource(R.string.rows_snippet_tags_label),
                        // A tag may hold a space, so only a comma ends one.
                        separators = setOf(',', '\n'),
                        note = stringResource(R.string.rows_snippet_tags_body),
                    )
                }
            }
        }

        // Room for the Save button, which floats over the last rows.
        Spacer(Modifier.height(88.dp))
    }

    if (leaveOpen) {
        AlertDialog(
            onDismissRequest = { leaveOpen = false },
            title = { Text(stringResource(R.string.rows_snippet_unsaved_title)) },
            text = { Text(stringResource(R.string.rows_snippet_unsaved_body)) },
            confirmButton = {
                TextButton(
                    enabled = valid,
                    onClick = {
                        leaveOpen = false
                        onSave(draft())
                    },
                ) { Text(stringResource(CommonR.string.common_save)) }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        leaveOpen = false
                        onCancel()
                    }) { Text(stringResource(R.string.rows_snippet_unsaved_discard)) }
                    TextButton(onClick = { leaveOpen = false }) {
                        Text(stringResource(CommonR.string.common_cancel))
                    }
                }
            },
        )
    }

    if (pickingLinks) {
        SnippetPickerDialog(
            candidates = all.filter { it.id != (initial?.id ?: 0L) },
            selected = children.toSet(),
            onConfirm = {
                children = it
                pickingLinks = false
            },
            onDismiss = { pickingLinks = false },
        )
    }
}
/**
 * The editor's picture row: the picture or the file with Change and Remove,
 * or a button to choose each. See [Snippet.image].
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun SnippetPictureSection(image: String?, onPick: () -> Unit, onPickFile: () -> Unit, onRemove: () -> Unit) {
    val context = LocalContext.current
    SettingsBlock {
        DialogNote(stringResource(R.string.rows_snippet_picture_body))
        Spacer(Modifier.height(8.dp))
        val file = remember(image) { SnippetStore.imageFile(context.filesDir, image) }
        if (file == null) {
            androidx.compose.foundation.layout.FlowRow(
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(onClick = onPick) {
                    Icon(Icons.Outlined.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.rows_snippet_picture_pick))
                }
                OutlinedButton(onClick = onPickFile) {
                    Icon(Icons.Outlined.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.rows_snippet_file_pick))
                }
            }
            return@SettingsBlock
        }
        if (SnippetStore.isFileName(image)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Description, contentDescription = null, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    SnippetStore.fileNameOf(image.orEmpty()),
                    maxLines = 2,
                    overflow = androidx.compose.ui.text.style.TextOverflow.MiddleEllipsis,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onPickFile) { Text(stringResource(R.string.rows_snippet_picture_change)) }
                TextButton(onClick = onRemove) { Text(stringResource(R.string.rows_snippet_picture_remove)) }
            }
            return@SettingsBlock
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            coil3.compose.AsyncImage(
                model = file,
                contentDescription = stringResource(R.string.rows_snippet_picture_desc),
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier
                    .size(72.dp)
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp)),
            )
            Spacer(Modifier.width(12.dp))
            TextButton(onClick = onPick) { Text(stringResource(R.string.rows_snippet_picture_change)) }
            TextButton(onClick = onRemove) { Text(stringResource(R.string.rows_snippet_picture_remove)) }
        }
    }
}

/**
 * Copies the picture at [uri] into the snippets' own folder and returns the
 * name it was given, or null when it is not a picture this app can insert:
 * too large, or not PNG, JPEG, GIF or WebP by its own first bytes.
 */
private fun copySnippetPicture(context: android.content.Context, uri: android.net.Uri): String? = runCatching {
    val bytes = readSnippetMedia(context, uri) ?: return@runCatching null
    SnippetStore.sniffExtension(bytes.copyOf(minOf(bytes.size, 16))) ?: return@runCatching null
    val name = SnippetStore.newImageName(context.contentResolver.getType(uri), bytes.copyOf(minOf(bytes.size, 16)))
    val file = SnippetStore.imageFile(context.filesDir, name) ?: return@runCatching null
    file.parentFile?.mkdirs()
    file.writeBytes(bytes)
    name
}.getOrNull()

/** What [uri] holds, or null when it is too large for a snippet to carry. */
private fun readSnippetMedia(context: android.content.Context, uri: android.net.Uri): ByteArray? =
    context.contentResolver.openInputStream(uri)?.use { input ->
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        var total = 0
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            total += n
            if (total > SnippetStore.MAX_IMAGE_BYTES) return null
            out.write(buffer, 0, n)
        }
        out.toByteArray()
    }

/**
 * Copies the file at [uri], of any kind, into the snippets' own folder under
 * a name that keeps its own, and returns that; null when it is empty, too
 * large or could not be read.
 */
private fun copySnippetFile(context: android.content.Context, uri: android.net.Uri): String? = runCatching {
    val bytes = readSnippetMedia(context, uri)?.takeIf { it.isNotEmpty() } ?: return@runCatching null
    val own = context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { if (it.moveToFirst()) it.getString(0) else null }
        ?: uri.lastPathSegment.orEmpty().substringAfterLast('/')
    val name = SnippetStore.newFileName(own)
    val file = SnippetStore.imageFile(context.filesDir, name) ?: return@runCatching null
    file.parentFile?.mkdirs()
    file.writeBytes(bytes)
    name
}.getOrNull()

/** The label for one of the two things the app can do with several expansions. */
@StringRes
private fun multiExpandLabel(mode: MultiExpandMode): Int = when (mode) {
    MultiExpandMode.CHIPS_ONLY -> R.string.expander_multi_expand_chips_label
    MultiExpandMode.INSERT_FIRST -> R.string.expander_multi_expand_insert_label
}
/** Any run of whitespace inside a chip, which is shown and saved as one space. */
private val CHIP_WHITESPACE = Regex("\\s+")

/** How many typed characters a snippet may wait for before it is offered by its start. */
private val OFFER_FROM_CHOICES = listOf(1, 2, 3, 4, 6)

/**
 * [text] cut at every character in [separators], empty pieces kept — what
 * `split(vararg Char)` does, without spreading a fresh `CharArray` per call.
 */
private fun splitOnAny(text: String, separators: Set<Char>): List<String> = buildList {
    var start = 0
    text.forEachIndexed { i, c ->
        if (c in separators) {
            add(text.substring(start, i))
            start = i + 1
        }
    }
    add(text.substring(start))
}

/**
 * A field that turns what is typed into a row of removable chips.
 *
 * A separate text field per entry is what the issue asked for, and it is what
 * fifty triggers makes unusable: fifty fields to scroll past, fifty places for
 * focus to land, and no way to see at a glance what is already there. A chip
 * says the same thing in a line.
 *
 * Both the committed [chips] and the half-typed [draft] belong to the caller,
 * so a Save that lands before Enter does can still see what was typed.
 *
 * Three ways to finish one, because two of them are invisible: a [separators]
 * character, the keyboard's Enter, and the + the field draws.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ChipInputField(
    chips: List<String>,
    draft: String,
    onChipsChange: (List<String>) -> Unit,
    onDraftChange: (String) -> Unit,
    label: String,
    separators: Set<Char> = setOf(',', '\n'),
    monospace: Boolean = false,
    /** Under the field, as the field's own help text. */
    note: String,
) {
    fun commit(value: String) {
        // Same rules the store applies, so what the screen shows and what is
        // saved are the same list: whitespace runs collapse to one space, and a
        // repeat of an entry already there is dropped.
        val clean = value.trim().replace(CHIP_WHITESPACE, " ")
        if (clean.isEmpty()) return
        if (chips.any { it.equals(clean, ignoreCase = true) }) return
        onChipsChange(chips + clean)
    }
    if (chips.isNotEmpty()) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (chip in chips) {
                InputChip(
                    selected = false,
                    // Tapping a chip puts it back in the field: the way to fix
                    // a typo in one, without a second gesture to learn.
                    onClick = {
                        onChipsChange(chips - chip)
                        onDraftChange(chip)
                    },
                    label = {
                        Text(chip, fontFamily = if (monospace) FontFamily.Monospace else null)
                    },
                    trailingIcon = {
                        Icon(
                            Icons.Outlined.Close,
                            contentDescription = stringResource(
                                R.string.rows_snippet_chip_remove_desc,
                                chip,
                            ),
                            modifier = Modifier
                                .size(16.dp)
                                .clickable { onChipsChange(chips - chip) },
                        )
                    },
                )
            }
        }
        Spacer(Modifier.height(4.dp))
    }
    OutlinedTextField(
        value = draft,
        onValueChange = { typed ->
            val cut = typed.indexOfLast { it in separators }
            if (cut < 0) {
                onDraftChange(typed)
                return@OutlinedTextField
            }
            // Everything up to the last separator is finished; whatever comes
            // after it is still being typed. Handles a paste of several at once.
            for (part in splitOnAny(typed.take(cut + 1), separators)) commit(part)
            onDraftChange(typed.substring(cut + 1))
        },
        label = { Text(label) },
        supportingText = { Text(note) },
        singleLine = true,
        textStyle = if (monospace) {
            LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace)
        } else {
            LocalTextStyle.current
        },
        // The button is the whole of the fix for a real complaint: people were
        // adding one trigger, pressing Save, reopening the snippet and adding
        // the next, four times over, because a separator and an Enter that
        // both work are still two things nobody can see. A + they can.
        trailingIcon = {
            IconButton(
                enabled = draft.isNotBlank(),
                onClick = {
                    commit(draft)
                    onDraftChange("")
                },
            ) {
                Icon(
                    Icons.Outlined.Add,
                    contentDescription = stringResource(R.string.rows_snippet_chip_add_desc, label),
                )
            }
        },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        // Enter reaches a single-line field as an action on most keyboards and
        // as a newline on some, so both are handled.
        keyboardActions = KeyboardActions(
            onDone = {
                commit(draft)
                onDraftChange("")
            },
        ),
        modifier = Modifier.fillMaxWidth(),
    )
}
/**
 * The list of texts one snippet can insert, first one first.
 *
 * Position is the whole of what "default" means, so the star follows the top
 * row and moving a row up is how the default changes. One row opens at a time:
 * a screen of open multi-line fields is a screen with no shape to it.
 */
@Composable
private fun ExpansionListEditor(
    expansions: List<String>,
    openIndex: Int?,
    onOpenChange: (Int?) -> Unit,
    onChange: (List<String>) -> Unit,
) {
    Column {
        expansions.forEachIndexed { index, value ->
            val open = openIndex == index
            WmRow(
                swipeActions = buildList {
                    if (index > 0) {
                        add(
                            SwipeAction(Icons.Outlined.KeyboardArrowUp, stringResource(R.string.rows_move_up_desc)) {
                                onChange(expansions.swapped(index, index - 1))
                                onOpenChange(if (open) index - 1 else openIndex)
                            },
                        )
                    }
                    if (index < expansions.lastIndex) {
                        add(
                            SwipeAction(Icons.Outlined.KeyboardArrowDown, stringResource(R.string.rows_move_down_desc)) {
                                onChange(expansions.swapped(index, index + 1))
                                onOpenChange(if (open) index + 1 else openIndex)
                            },
                        )
                    }
                    // A snippet with nothing to insert is not a snippet.
                    if (expansions.size > 1) {
                        add(
                            deleteSwipeAction(stringResource(CommonR.string.common_delete)) {
                                onChange(expansions.filterIndexed { i, _ -> i != index })
                                onOpenChange(null)
                            },
                        )
                    }
                },
                title = value.lineSequence().firstOrNull()?.trim()?.takeIf { it.isNotEmpty() }
                    ?: stringResource(R.string.rows_snippet_expansion_empty_label),
                supporting = if (index == 0) {
                    { Text(stringResource(R.string.rows_snippet_expansion_default_label)) }
                } else {
                    null
                },
                leading = {
                    Icon(
                        if (index == 0) Icons.Outlined.Star else Icons.Outlined.Notes,
                        contentDescription = null,
                    )
                },
                trailing = {
                    Row {
                        // Says the row can be opened (#471): with one expansion
                        // the arrows and the bin all draw disabled, and nothing
                        // else on the row said a saved text could be changed.
                        IconButton(onClick = { onOpenChange(if (open) null else index) }) {
                            Icon(
                                Icons.Outlined.Edit,
                                contentDescription = stringResource(CommonR.string.common_edit),
                            )
                        }
                        IconButton(
                            enabled = index > 0,
                            onClick = {
                                onChange(expansions.swapped(index, index - 1))
                                onOpenChange(if (open) index - 1 else openIndex)
                            },
                        ) {
                            Icon(
                                Icons.Outlined.KeyboardArrowUp,
                                contentDescription = stringResource(R.string.rows_move_up_desc),
                            )
                        }
                        IconButton(
                            enabled = index < expansions.lastIndex,
                            onClick = {
                                onChange(expansions.swapped(index, index + 1))
                                onOpenChange(if (open) index + 1 else openIndex)
                            },
                        ) {
                            Icon(
                                Icons.Outlined.KeyboardArrowDown,
                                contentDescription = stringResource(R.string.rows_move_down_desc),
                            )
                        }
                        IconButton(
                            // A snippet with nothing to insert is not a snippet.
                            enabled = expansions.size > 1,
                            onClick = {
                                onChange(expansions.filterIndexed { i, _ -> i != index })
                                onOpenChange(null)
                            },
                        ) {
                            Icon(
                                Icons.Outlined.Delete,
                                contentDescription = stringResource(CommonR.string.common_delete),
                            )
                        }
                    }
                },
                onClick = { onOpenChange(if (open) null else index) },
            )
            if (open) {
                Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp)) {
                    OutlinedTextField(
                        value = value,
                        onValueChange = { text ->
                            onChange(expansions.toMutableList().also { it[index] = text })
                        },
                        label = { Text(stringResource(R.string.rows_snippet_text_label)) },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    val preview = SnippetStore.expandWithCursor(
                        value,
                        context = SNIPPET_PREVIEW_CONTEXT,
                    ).text
                    if (value.isNotBlank() && value != preview) {
                        Text(
                            stringResource(R.string.expander_inserts_as_label, preview),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
        TextButton(
            onClick = {
                onChange(expansions + "")
                onOpenChange(expansions.size)
            },
            modifier = Modifier.padding(start = 8.dp),
        ) {
            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.rows_snippet_expansion_add_action))
        }
    }
}
/** [this] with the entries at [a] and [b] exchanged. */
private fun <T> List<T>.swapped(a: Int, b: Int): List<T> =
    toMutableList().also {
        val held = it[a]
        it[a] = it[b]
        it[b] = held
    }
/**
 * The snippets this one points at, and the ones that point back.
 *
 * The second half is read-only and easy to miss the point of: a snippet may
 * have several parents on purpose — Tehran belongs under Iran, under Capitals
 * and under Cities — so the only way to see where one is reachable from is to
 * be told.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LinkedSnippetsSection(
    children: List<Long>,
    all: List<Snippet>,
    selfId: Long,
    onChange: (List<Long>) -> Unit,
    onAdd: () -> Unit,
) {
    SettingsBlock {
        val linked = children.mapNotNull { id -> all.firstOrNull { it.id == id } }
        if (linked.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (child in linked) {
                    InputChip(
                        selected = false,
                        onClick = { onChange(children - child.id) },
                        label = { Text(child.label) },
                        trailingIcon = {
                            Icon(
                                Icons.Outlined.Close,
                                contentDescription = stringResource(
                                    R.string.rows_snippet_chip_remove_desc,
                                    child.label,
                                ),
                                modifier = Modifier.size(16.dp),
                            )
                        },
                    )
                }
            }
        }
        TextButton(onClick = onAdd) {
            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.rows_snippet_linked_add_action))
        }
        DialogNote(stringResource(R.string.rows_snippet_linked_body))
        val parents = all.filter { selfId != 0L && selfId in it.children }
        if (parents.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            DialogNote(
                stringResource(
                    R.string.rows_snippet_linked_from_label,
                    parents.joinToString(", ") { it.label },
                ),
            )
        }
    }
}
/** Picks the snippets one snippet points at, searching by name, trigger or tag. */
@Composable
private fun SnippetPickerDialog(
    candidates: List<Snippet>,
    selected: Set<Long>,
    onConfirm: (List<Long>) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val picked = remember { mutableStateListOf<Long>().also { it.addAll(selected) } }
    val reduceMotion = LocalReduceMotion.current
    // What was typed first, then other forms of its words.
    val shown = if (query.isBlank()) {
        candidates
    } else {
        com.wasimaster.wmkeyboard.core.text.StemMatch.literalFirst(
            candidates,
            literal = { snippet ->
                snippet.label.contains(query, ignoreCase = true) ||
                    snippet.tags.any { it.contains(query, ignoreCase = true) } ||
                    snippet.spellings().any { it.contains(query, ignoreCase = true) }
            },
            stemmed = com.wasimaster.wmkeyboard.core.engine.SearchStems.matcher(null, query) { snippet ->
                (listOf(snippet.label) + snippet.tags + snippet.spellings()).joinToString(" ")
            },
        )
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.rows_snippet_linked_picker_title)) },
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text(stringResource(CommonR.string.common_search)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                if (shown.isEmpty()) {
                    Text(stringResource(R.string.rows_snippet_linked_picker_empty))
                }
                LazyColumn(modifier = Modifier.heightIn(max = DialogScrollMaxHeight)) {
                    items(shown, key = { it.id }) { snippet ->
                        val on = snippet.id in picked
                        // A search narrowing the list closes the gaps it leaves
                        // by sliding the matches up, not by redrawing them there.
                        ListItem(
                            headlineContent = { Text(snippet.label) },
                            supportingContent = {
                                Text(
                                    snippet.spellings().joinToString(", ").ifEmpty { snippet.text },
                                    maxLines = 1,
                                )
                            },
                            trailingContent = {
                                Checkbox(
                                    checked = on,
                                    onCheckedChange = {
                                        if (on) picked.remove(snippet.id) else picked.add(snippet.id)
                                    },
                                )
                            },
                            modifier = listItemMotion(reduceMotion)
                                .fillMaxWidth()
                                .clickable {
                                    if (on) picked.remove(snippet.id) else picked.add(snippet.id)
                                },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(picked.toList()) }) {
                Text(stringResource(CommonR.string.common_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(CommonR.string.common_cancel)) }
        },
    )
}
/**
 * Tallest a scrolling dialog body may grow before it starts scrolling.
 *
 * A number rather than "whatever the dialog allows". `verticalScroll` throws
 * outright when it is measured with an infinite maximum height, and a dialog is
 * one of the places that can happen: the window measures its content to wrap,
 * and a slot that wraps hands its child no ceiling. Clamping the height with
 * `heightIn(max = …)` *before* the scroll in the chain makes that impossible
 * rather than unlikely, and it is also better behaviour — an unbounded body
 * with a long list grows until it pushes the dialog's own buttons off screen.
 */
private val DialogScrollMaxHeight = 400.dp
/**
 * A small explanatory line under a field in a dialog.
 *
 * Not [CaptionText]: that one insets itself by 32dp to line up with the
 * content of a settings group, which inside a dialog reads as a mistake.
 */
@Composable
internal fun DialogNote(text: String, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = color)
}
/**
 * The pattern half of the snippet dialog: the rule, how far back it may reach,
 * and a place to try it out.
 *
 * The tester is the important part. A pattern that does not fire gives no clue
 * why from inside the keyboard, and the settings app is the one place where a
 * runaway one is safe to meet — it is a different process, and a stopped
 * pattern here costs a moment rather than the keyboard.
 */
@Composable
private fun SnippetPatternFields(
    pattern: TextFieldValue,
    onPatternChange: (TextFieldValue) -> Unit,
    words: Int,
    onWordsChange: (Int) -> Unit,
    text: String,
    fault: SnippetMatcher.PatternError?,
) {
    var sample by remember { mutableStateOf("") }
    OutlinedTextField(
        value = pattern,
        onValueChange = onPatternChange,
        label = { Text(stringResource(R.string.rows_snippet_pattern_label)) },
        singleLine = true,
        isError = fault != null && pattern.text.isNotBlank(),
        textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
    )
    // Inserted at the caret, not appended: a chip that only ever adds to the
    // end is useless once there is anything in the field.
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (piece in PATTERN_PIECES) {
            AssistChip(
                onClick = { onPatternChange(pattern.insert(piece)) },
                label = { Text(piece, fontFamily = FontFamily.Monospace) },
            )
        }
    }
    if (pattern.text.isNotBlank() && fault != null) {
        DialogNote(
            stringResource(
                if (fault.fault == SnippetMatcher.Fault.TOO_COMPLEX) {
                    R.string.rows_snippet_pattern_stopped_error
                } else {
                    R.string.rows_snippet_pattern_error
                },
            ),
            color = MaterialTheme.colorScheme.error,
        )
        // The words java.util.regex uses for what is wrong are more use than
        // anything this screen could say, and they are not worth translating.
        fault.description?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.error,
            )
        }
    } else if (pattern.text.isNotBlank() && SnippetMatcher.headOf(pattern.text) == null) {
        DialogNote(stringResource(R.string.rows_snippet_pattern_slow_info))
    } else {
        DialogNote(stringResource(R.string.rows_snippet_pattern_body))
    }
    Spacer(Modifier.height(12.dp))
    Text(
        stringResource(R.string.rows_snippet_words_label),
        style = MaterialTheme.typography.bodyMedium,
    )
    ChoiceControl(
        options = (1..SnippetMatcher.MAX_WORDS).map { it to it.toString() },
        selected = words,
        onChange = onWordsChange,
    )
    DialogNote(stringResource(R.string.rows_snippet_words_body))
    Spacer(Modifier.height(12.dp))
    OutlinedTextField(
        value = sample,
        onValueChange = { sample = it },
        label = { Text(stringResource(R.string.rows_snippet_test_label)) },
        singleLine = true,
    )
    Spacer(Modifier.height(4.dp))
    val previewContext = SNIPPET_PREVIEW_CONTEXT
    // The expansion, and whether the pattern had to be stopped for taking too
    // long. The keyboard would go quiet about the second; this is the one place
    // it can be found out safely, since a stopped pattern here costs a moment
    // in the settings app rather than a frame of typing.
    val attempt = remember(pattern.text, text, words, sample, previewContext) {
        if (sample.isBlank() || fault != null) {
            null
        } else {
            val index = SnippetIndex.of(
                listOf(
                    Snippet(
                        id = 1,
                        label = "",
                        text = text,
                        triggerPattern = pattern.text.trim(),
                        triggerWords = words,
                    ),
                ),
            )
            val hit = index.matchPattern(sample, atFieldStart = true, context = previewContext)
            hit to index.stopped().isNotEmpty()
        }
    }
    val hit = attempt?.first
    when {
        attempt == null -> DialogNote(stringResource(R.string.rows_snippet_test_body))
        attempt.second -> DialogNote(
            stringResource(R.string.rows_snippet_pattern_stopped_error),
            color = MaterialTheme.colorScheme.error,
        )
        hit != null -> Text(
            stringResource(R.string.rows_snippet_test_result_label, hit.text),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
        )
        else -> DialogNote(stringResource(R.string.rows_snippet_test_no_match_label))
    }
}
/** Chips that write the pieces of a pattern nobody wants to type by hand. */
private val PATTERN_PIECES = listOf("(.+)", "$1", "^", "$")
/** [piece] written in at the caret, with the caret left after it. */
private fun TextFieldValue.insert(piece: String): TextFieldValue {
    val at = selection.end.coerceIn(0, text.length)
    return TextFieldValue(
        text = text.substring(0, at) + piece + text.substring(at),
        selection = TextRange(at + piece.length),
    )
}

/** What one snippet does with several expansions, one line, for the sheet. */
private fun snippetMultiExpandDescRes(choice: MultiExpand): Int = when (choice) {
    MultiExpand.DEFAULT -> R.string.rows_snippet_multi_expand_default_desc
    MultiExpand.CHIPS_ONLY -> R.string.expander_multi_expand_chips_desc
    MultiExpand.INSERT_FIRST -> R.string.expander_multi_expand_insert_desc
}
