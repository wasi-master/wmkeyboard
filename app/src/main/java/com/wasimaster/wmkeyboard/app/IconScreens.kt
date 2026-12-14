package com.wasimaster.wmkeyboard.app

import com.wasimaster.wmkeyboard.core.netlog.OfflineBuild
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Check
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Collections
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Delete
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.FileOpen
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.FileUpload
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Public
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Refresh
import androidx.activity.compose.BackHandler
import androidx.compose.material3.Checkbox
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.wasimaster.wmkeyboard.BuildConfig
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.core.addons.AddonType
import com.wasimaster.wmkeyboard.core.icons.IconImportResult
import com.wasimaster.wmkeyboard.core.icons.IconLibrary
import com.wasimaster.wmkeyboard.core.icons.IconOverrides
import com.wasimaster.wmkeyboard.core.icons.IconPack
import com.wasimaster.wmkeyboard.core.icons.IconPackFile
import com.wasimaster.wmkeyboard.core.icons.IconPackStore
import com.wasimaster.wmkeyboard.core.icons.IconSlot
import com.wasimaster.wmkeyboard.core.icons.IconSlotGroup
import com.wasimaster.wmkeyboard.core.icons.IconSlots
import com.wasimaster.wmkeyboard.core.icons.RasterIcons
import com.wasimaster.wmkeyboard.core.icons.SvgParser
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.core.settings.SettingsRepository
import com.wasimaster.wmkeyboard.core.ui.pluralStringResource
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.core.util.requireInputStream
import com.wasimaster.wmkeyboard.core.util.requireOutputStream
import com.wasimaster.wmkeyboard.core.util.safeQuantityString
import com.wasimaster.wmkeyboard.core.util.safeString
import com.wasimaster.wmkeyboard.ime.ui.BuiltinIcons
import com.wasimaster.wmkeyboard.ime.ui.IconDefaults
import com.wasimaster.wmkeyboard.ime.ui.ResolvedIcon
import com.wasimaster.wmkeyboard.ime.ui.SlotIcon
import com.wasimaster.wmkeyboard.ime.ui.rememberLibraryIcon
import com.wasimaster.wmkeyboard.ime.ui.resolvePackIcon
import com.wasimaster.wmkeyboard.core.icons.SystemIconPack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.wasimaster.wmkeyboard.common.R as CommonR
import com.wasimaster.wmkeyboard.icons.R as IconsR
import com.wasimaster.wmkeyboard.core.ui.ScrollRailBox
import com.wasimaster.wmkeyboard.core.ui.rememberScrollRailState

/**
 * Icon customisation: which pack is active, and per-slot replacements.
 *
 * The screen is deliberately one level deep. Picking a different glyph for one
 * button is the common case, and installing a whole pack is the rare one, so
 * the slot list is the body of the screen and the pack controls sit above it.
 *
 * A picture the user brings in for one icon goes into the [IconLibrary] ("Your
 * icons"), not into the slot: it stays listed there after the slot moves on,
 * and one picture can sit on any number of slots. The library's own page
 * exports the icons wearing its pictures as a `.wmicons` pack.
 */
@Composable
internal fun IconsScreen(
    repository: SettingsRepository,
    settings: LiveSettings,
    onNavigate: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember { IconPackStore.get(context) }
    // The store is a plain file-backed object with no flow of its own, so this
    // is what re-reads it after a mutation.
    var revision by remember { mutableIntStateOf(0) }
    val packs = remember(revision) { store.packs() }

    var message by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf<IconPack?>(null) }
    var picking by remember { mutableStateOf<IconSlot?>(null) }
    // The pack the community publish dialog is open for.
    var publishing by remember { mutableStateOf<IconPack?>(null) }
    publishing?.let { PublishIconPackDialog(it) { publishing = null } }

    // The store and the importer name packs they cannot word themselves: both
    // run off the main thread with no context, so the screen resolves the
    // wording once and hands it over.
    val importedPackName = stringResource(IconsR.string.core_icons_pack_imported_label)

    // CreateDocument cannot carry a payload, so the pack waiting to be written
    // is parked here between launching the picker and its result.
    var pendingExport by remember { mutableStateOf<IconPack?>(null) }
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(IconPackFile.MIME_TYPE),
    ) { uri ->
        val pack = pendingExport
        pendingExport = null
        if (uri == null || pack == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.requireOutputStream(uri).use { out ->
                        IconPackFile.write(
                            out,
                            pack,
                            appVersion = BuildConfig.VERSION_CODE,
                            appVersionName = BuildConfig.VERSION_NAME,
                        ) { store.fileFor(pack.id, it) }
                    }
                }.isSuccess
            }
            message = if (ok) {
                context.safeString(R.string.plugins_icons_export_done_message, pack.name)
            } else {
                context.getString(R.string.plugins_icons_export_failed_message)
            }
        }
    }

    // Picked packs, all in one zip, parked like [pendingExport].
    var pendingBulkExport by remember { mutableStateOf<List<IconPack>?>(null) }
    val bulkExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(PackBundle.MIME_TYPE),
    ) { uri ->
        val picked = pendingBulkExport
        pendingBulkExport = null
        if (uri == null || picked == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.requireOutputStream(uri).use { out ->
                        PackBundle.write(
                            out,
                            picked.map { pack ->
                                IconPackFile.fileName(pack) to { stream: java.io.OutputStream ->
                                    IconPackFile.write(
                                        stream,
                                        pack,
                                        appVersion = BuildConfig.VERSION_CODE,
                                        appVersionName = BuildConfig.VERSION_NAME,
                                    ) { store.fileFor(pack.id, it) }
                                }
                            },
                        )
                    }
                }.isSuccess
            }
            message = if (ok) {
                context.resources.safeQuantityString(R.plurals.pick_exported_message, picked.size, picked.size)
            } else {
                context.getString(R.string.plugins_icons_export_failed_message)
            }
        }
    }

    // One pack file, several, or a zip of packs from Export selected. One pack
    // is switched to, as it always was; from several none is, since whichever
    // came last is not a choice the user made.
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            val results = withContext(Dispatchers.IO) {
                buildList {
                    for (uri in uris) {
                        val name = WMFileTypes.displayName(context, uri)
                        if (PackBundle.isBundle(context, uri, IconPackFile.FILE_EXTENSION)) {
                            runCatching {
                                PackBundle.forEachPack(context, uri, IconPackFile.FILE_EXTENSION) { entry, input ->
                                    val result = input?.use { IconPackFile.import(it, store, importedPackName) }
                                        ?: IconImportResult.Failed
                                    add(entry to result)
                                }
                            }.onFailure { add(name to IconImportResult.Failed) }
                        } else {
                            val result = runCatching {
                                context.contentResolver.requireInputStream(uri)
                                    .use { IconPackFile.import(it, store, importedPackName) }
                            }.getOrDefault(IconImportResult.Failed)
                            add(name to result)
                        }
                    }
                }
            }
            revision++
            val single = results.singleOrNull()
            if (single != null) {
                message = describeImport(context, single.second)
                // Switching to it is what the user came for; leaving it installed
                // but inactive would read as "nothing happened".
                (single.second as? IconImportResult.Imported)?.let { repository.setIconPack(it.pack.id) }
            } else {
                message = bulkImportSummary(
                    context,
                    imported = results.count { it.second is IconImportResult.Imported },
                    failed = results.filter { it.second !is IconImportResult.Imported }.map { it.first },
                )
            }
        }
    }

    // The old "My icons" pack becomes library pictures the first time this
    // screen opens after the update, if the keyboard has not done it already.
    LaunchedEffect(Unit) { runCatching { repository.moveMyIconsIntoLibrary() } }
    val library = remember { IconLibrary.get(context) }
    val libraryRevision by library.revision.collectAsState()
    // Launcher icon packs installed on the phone (#1275), for the picker's
    // Installed tab and the rows that name where an icon comes from.
    val systemPacks = rememberSystemIconPacks()

    // Long-pressing a pack starts picking, as in the theme gallery: taps then
    // tick packs, and the dock exports or deletes every ticked one at once.
    var pickedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var confirmBulkDelete by remember { mutableStateOf(false) }
    val livePicked = packs.filter { it.id in pickedIds }
    val pickingPacks = livePicked.isNotEmpty()
    BackHandler(enabled = pickingPacks) { pickedIds = emptySet() }
    if (pickingPacks) {
        RegisterDock {
            PickBar(
                count = livePicked.size,
                allPicked = livePicked.size == packs.size,
                onClear = { pickedIds = emptySet() },
                onSelectAll = { pickedIds = packs.mapTo(HashSet()) { it.id } },
                onExport = {
                    pendingBulkExport = livePicked
                    bulkExportLauncher.launch(PackBundle.fileName("icon-packs"))
                },
                onDelete = { confirmBulkDelete = true },
            )
        }
    }
    if (confirmBulkDelete && pickingPacks) {
        val count = livePicked.size
        AlertDialog(
            onDismissRequest = { confirmBulkDelete = false },
            title = { Text(pluralStringResource(R.plurals.pick_delete_title, count, count)) },
            text = { Text(stringResource(R.string.pick_delete_message)) },
            confirmButton = {
                Button(onClick = {
                    confirmBulkDelete = false
                    val doomed = livePicked
                    pickedIds = emptySet()
                    for (pack in doomed) store.deletePack(pack.id)
                    scope.launch { for (pack in doomed) repository.forgetIconPack(pack.id) }
                    revision++
                }) { Text(stringResource(CommonR.string.common_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmBulkDelete = false }) {
                    Text(stringResource(CommonR.string.common_cancel))
                }
            },
        )
    }

    SettingsGroup(
        stringResource(R.string.plugins_icons_pack_title),
        info = stringResource(R.string.plugins_icons_intro_info),
    ) {
        item {
            PackRow(
                name = stringResource(R.string.plugins_icons_pack_builtin_name),
                supporting = stringResource(R.string.plugins_icons_pack_builtin_supporting),
                selected = settings.watch { it.icons.activePackId.isEmpty() },
                onClick = { scope.launch { repository.setIconPack("") } },
            )
        }
        for (pack in packs) {
            item(key = pack.id) {
                val count = pack.slots.size
                val countText =
                    pluralStringResource(R.plurals.plugins_icons_pack_icon_count, count, count)
                val authorText = if (pack.author.isNotBlank()) {
                    stringResource(R.string.plugins_icons_pack_author_suffix, pack.author)
                } else {
                    ""
                }
                val versionText = if (pack.version.isNotBlank()) {
                    stringResource(R.string.plugins_icons_pack_version_suffix, pack.version)
                } else {
                    ""
                }
                val exportDesc = stringResource(R.string.plugins_icons_pack_export_desc, pack.name)
                val deleteDesc = stringResource(R.string.plugins_icons_pack_delete_desc, pack.name)
                val publishDesc = stringResource(R.string.community_publish_icon_pack_desc, pack.name)
                HighlightableItem(pack.id) {
                    PackRow(
                        name = pack.name,
                        supporting = countText + authorText + versionText,
                        selected = settings.watch { it.icons.activePackId == pack.id },
                        picking = pickingPacks,
                        picked = pack.id in pickedIds,
                        onPick = { pickedIds = pickedIds.toggled(pack.id) },
                        onClick = { scope.launch { repository.setIconPack(pack.id) } },
                        swipeActions = listOfNotNull(
                            SwipeAction(Icons.Outlined.FileUpload, exportDesc) {
                                pendingExport = pack
                                exportLauncher.launch(IconPackFile.fileName(pack))
                            },
                            SwipeAction(Icons.Outlined.Public, publishDesc) { publishing = pack }
                                .takeIf { pack.slots.isNotEmpty() },
                            deleteSwipeAction(deleteDesc) { confirmDelete = pack },
                        ),
                        trailing = {
                            Row {
                                IconButton(onClick = {
                                    pendingExport = pack
                                    exportLauncher.launch(IconPackFile.fileName(pack))
                                }) {
                                    Icon(Icons.Outlined.FileUpload, contentDescription = exportDesc)
                                }
                                // Not for an empty pack: the repository would refuse it.
                                if (pack.slots.isNotEmpty()) {
                                    IconButton(onClick = { publishing = pack }) {
                                        Icon(Icons.Outlined.Public, contentDescription = publishDesc)
                                    }
                                }
                                IconButton(onClick = { confirmDelete = pack }) {
                                    Icon(Icons.Outlined.Delete, contentDescription = deleteDesc)
                                }
                            }
                        },
                    )
                }
            }
        }
    }

    SettingsGroup {
        // Beside the file importer, because both answer "where do I get more of
        // these" — one from a file the user already has, one from the store.
        item(visible = !OfflineBuild.isThisBuild, waitsOnSetting = false) { AddonStoreRow(AddonType.IconPack, onNavigate) }
        item {
            val count = remember(libraryRevision) { library.icons().size }
            WmRow(
                title = stringResource(R.string.plugins_icons_library_title),
                subtitle = if (count == 0) {
                    stringResource(R.string.plugins_icons_library_subtitle_empty)
                } else {
                    pluralStringResource(R.plurals.plugins_icons_library_subtitle, count, count)
                },
                icon = Icons.Outlined.Collections,
                accent = routeAccent("icons"),
                onClick = { onNavigate(ICON_LIBRARY_ROUTE) },
            )
        }
        item {
            WmRow(
                title = stringResource(R.string.plugins_icons_import_title),
                subtitle = stringResource(R.string.plugins_icons_import_subtitle),
                icon = Icons.Outlined.FileOpen,
                accent = routeAccent("icons"),
                onClick = { importLauncher.launch(IconPackFile.IMPORT_MIME_TYPES + PackBundle.MIME_TYPE) },
            )
        }
        item {
            val resetMessage = stringResource(R.string.plugins_icons_reset_message)
            WmRow(
                title = stringResource(R.string.plugins_icons_reset_title),
                subtitle = stringResource(R.string.plugins_icons_reset_subtitle),
                icon = Icons.Outlined.Refresh,
                accent = routeAccent("icons"),
                onClick = {
                    scope.launch {
                        repository.clearIconOverrides()
                        message = resetMessage
                    }
                },
            )
        }
    }

    for (group in IconSlotGroup.entries) {
        val slots = IconSlots.inGroup(group)
        // Folds, like the Tools screen's groups (#504): the tools alone are
        // seventy-odd rows, and the key you came to change sat under all of
        // them. A closed fold names what it holds, and the one you opened
        // stays open next time.
        SettingsGroup(
            stringResource(group.titleRes),
            foldKey = group.name.lowercase(),
            foldSummary = { slots.joinToString(", ") { slotLabel(context, it) } },
        ) {
            for (slot in slots) {
                item {
                    WmRow(
                        title = slotLabel(context, slot),
                        leading = {
                            WmIconTile(routeAccent("icons")) {
                                SlotIcon(
                                    slot.id,
                                    contentDescription = null,
                                    modifier = Modifier.size(WmIconTileGlyph),
                                )
                            }
                        },
                        supporting = {
                            CaptionText(
                                settings.watch { describeSource(context, it, slot, store, library, systemPacks) },
                            )
                        },
                        onClick = { picking = slot },
                    )
                }
            }
        }
    }

    picking?.let { slot ->
        // The looks this slot offers, from whichever pack is active or from the
        // app's own table. Read off the main thread: a pack's variants are
        // files, and the first read of a pack parses all of them.
        val activePackId = settings.watch { it.icons.activePackId }
        val variants by produceState(emptyList<VariantChoice>(), slot, activePackId, revision) {
            value = withContext(Dispatchers.Default) { variantChoices(store, activePackId, slot.id) }
        }
        // The installed packs that draw this slot, for the Packs tab. Off the
        // main thread for the same reason as the variants.
        val packChoices by produceState(emptyList<PackChoice>(), slot, revision) {
            value = withContext(Dispatchers.Default) {
                store.packs().filter { slot.id in it.slots }.mapNotNull { pack ->
                    resolvePackIcon(store, pack.id, slot.id)?.let { PackChoice(pack, it) }
                }
            }
        }
        IconPickerDialog(
            slot = slot,
            settings = settings,
            variants = variants,
            packs = packChoices,
            installed = systemPacks,
            onPickVariant = { name ->
                scope.launch { repository.setIconOverride(slot.id, IconOverrides.variantSource(name)) }
                picking = null
            },
            onPickBuiltin = { name ->
                scope.launch { repository.setIconOverride(slot.id, IconOverrides.builtinSource(name)) }
                picking = null
            },
            onPickPack = { packId ->
                scope.launch { repository.setIconOverride(slot.id, IconOverrides.packSource(packId)) }
                picking = null
            },
            onPickLibrary = { id ->
                library.touch(id)
                scope.launch { repository.setIconOverride(slot.id, IconOverrides.librarySource(id)) }
                picking = null
            },
            onPickInstalled = { source ->
                scope.launch { repository.setIconOverride(slot.id, source) }
                picking = null
            },
            // Use default only drops the choice. A picture from Your icons
            // stays in the library, which is the whole point of it.
            onReset = {
                scope.launch { repository.setIconOverride(slot.id, null) }
                picking = null
            },
            onDismiss = { picking = null },
        )
    }

    confirmDelete?.let { pack ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = {
                Text(stringResource(R.string.plugins_icons_pack_delete_confirm_title, pack.name))
            },
            text = {
                Text(
                    pluralStringResource(
                        R.plurals.plugins_icons_pack_delete_confirm_body,
                        pack.slots.size,
                        pack.slots.size,
                    ),
                )
            },
            confirmButton = {
                Button(onClick = {
                    store.deletePack(pack.id)
                    scope.launch { repository.forgetIconPack(pack.id) }
                    confirmDelete = null
                    revision++
                }) { Text(stringResource(CommonR.string.common_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = null }) {
                    Text(stringResource(CommonR.string.common_cancel))
                }
            },
        )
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
}

/**
 * What the one-slot picker offers: a vector, a picture, and the catch-alls a
 * provider reports an unusual extension as.
 *
 * Permissive on purpose for the same reason every other importer here is — the
 * real check is what the bytes turn out to be, in `IconPackStore.setIcon`.
 */
internal val ICON_PICKER_MIME_TYPES: Array<String> = arrayOf("image/svg+xml") +
    RasterIcons.IMPORT_MIME_TYPES + arrayOf("text/xml", "text/plain", "application/octet-stream")

/**
 * The largest file the picker will read, whichever kind it is. The store
 * applies the per-kind cap itself; this one only bounds the read.
 */
internal val ICON_FILE_CAP = maxOf(SvgParser.MAX_SOURCE_BYTES, RasterIcons.MAX_SOURCE_BYTES)

/**
 * A tool slot uses the tool's own settings wording, so the two agree.
 *
 * Takes a [Context] rather than reading a resource itself: the SVG picker names
 * the slot from a coroutine, where there is no composition to read from.
 */
internal fun slotLabel(context: Context, slot: IconSlot): String =
    slot.tool?.let { context.getString(toolTitle(it)) }
        ?: slot.labelRes?.let { context.getString(it) }.orEmpty()

/** What the row says under the name: where this icon currently comes from. */
private fun describeSource(
    context: Context,
    settings: KeyboardSettings,
    slot: IconSlot,
    store: IconPackStore,
    library: IconLibrary,
    systemPacks: List<SystemIconPack>,
): String {
    val default = context.getString(CommonR.string.common_default)
    val override = settings.icons.overrides[slot.id]
    IconOverrides.variantOf(override)?.let { variant ->
        // Named only when something actually draws it; otherwise the slot is
        // showing the pack's or the default glyph, and the lines below say so.
        val active = store.pack(settings.icons.activePackId)
        val fromPack = active != null && IconSlots.variantKey(slot.id, variant) in active.slots
        val builtin = (active == null || slot.id !in active.slots) &&
            variant in IconDefaults.variantNames(slot.id)
        if (fromPack || builtin) return variantLabel(context, variant)
    }
    if (override != null) {
        if (override.startsWith(IconOverrides.BUILTIN_PREFIX)) {
            val builtin = override.removePrefix(IconOverrides.BUILTIN_PREFIX)
            // A name that is gone (renamed between versions) means the slot is
            // drawing its default; say so rather than naming a ghost.
            return if (BuiltinIcons.byName(builtin) != null) BuiltinIcons.label(builtin) else default
        }
        IconOverrides.libraryIdOf(override)?.let { id ->
            return library.icon(id)?.name ?: default
        }
        if (override.startsWith(IconOverrides.SYSTEM_PACK_PREFIX)) {
            // A pack that has since been uninstalled leaves the slot on its default.
            return systemPackLabel(systemPacks, override)
                ?.let { context.safeString(R.string.plugins_icons_source_from_pack, it) }
                ?: default
        }
        if (override.startsWith(IconOverrides.PACK_PREFIX)) {
            val packId = override.removePrefix(IconOverrides.PACK_PREFIX)
            val pack = store.pack(packId) ?: return default
            return if (slot.id in pack.slots) {
                context.safeString(R.string.plugins_icons_source_from_pack, pack.name)
            } else {
                default
            }
        }
    }
    val active = store.pack(settings.icons.activePackId)
    if (active != null && slot.id in active.slots) {
        return context.safeString(R.string.plugins_icons_source_from_pack, active.name)
    }
    return default
}

/** Shared with the open-a-file dialog, which reports the same outcomes. */
internal fun describeImport(context: Context, result: IconImportResult): String = when (result) {
    is IconImportResult.Imported -> buildString {
        val count = result.pack.slots.size
        append(
            context.resources.safeQuantityString(
                R.plurals.plugins_icons_import_done_message,
                count,
                result.pack.name,
                count,
            ),
        )
        if (result.repairs.isNotEmpty()) {
            append("\n\n")
            append(context.getString(R.string.plugins_icons_import_repairs_intro))
            // Each note arrives as a resource and its arguments, so that the
            // language follows the screen rather than the thread that read
            // the file.
            for (line in result.repairs) append("\n• ${line.resolve(context)}")
        }
    }
    IconImportResult.NotAnIconPack ->
        context.getString(R.string.plugins_icons_import_not_a_pack_error)

    IconImportResult.TooManyPacks -> context.resources.safeQuantityString(
        R.plurals.plugins_icons_import_too_many_error,
        IconPackStore.MAX_PACKS,
        IconPackStore.MAX_PACKS,
    )

    IconImportResult.Failed -> context.getString(R.string.plugins_icons_import_read_error)
}

@Composable
private fun PackRow(
    name: String,
    supporting: String,
    selected: Boolean,
    onClick: () -> Unit,
    trailing: (@Composable () -> Unit)? = null,
    swipeActions: List<SwipeAction> = emptyList(),
    /** Ticks or unticks the row for the dock's bulk actions; null for the built-in row. */
    onPick: (() -> Unit)? = null,
    picking: Boolean = false,
    picked: Boolean = false,
) {
    val picks = picking && onPick != null
    WmRow(
        title = name,
        subtitle = supporting,
        swipeActions = if (picks) emptyList() else swipeActions,
        onLongClick = onPick,
        leading = {
            if (picks) {
                Checkbox(checked = picked, onCheckedChange = null)
            } else if (selected) {
                Icon(
                    Icons.Outlined.Check,
                    contentDescription = stringResource(R.string.plugins_icons_pack_active_desc),
                )
            } else {
                Spacer(modifier = Modifier.width(24.dp))
            }
        },
        trailing = if (picks) null else trailing,
        onClick = if (picks) onPick else onClick,
    )
}

/**
 * The picker's tabs; [PACKS] only shows when a pack draws the slot, and
 * [INSTALLED] only when the phone has a launcher icon pack (#1275).
 */
private enum class PickerTab(val labelRes: Int) {
    BUILTIN(R.string.plugins_icons_tab_builtin),
    YOURS(R.string.plugins_icons_tab_yours),
    PACKS(R.string.plugins_icons_tab_packs),
    INSTALLED(R.string.plugins_icons_tab_installed),
}

/** An installed pack that draws the slot, with its glyph for the Packs tab. */
private class PackChoice(val pack: IconPack, val icon: ResolvedIcon)

/**
 * Picks one slot's icon: a bundled glyph, one of the user's own pictures, the
 * glyph another installed pack draws for it, or back to the default.
 *
 * Three tabs rather than one long list. Built-in is the bundled Material set
 * rather than the whole `material-icons-extended` library — see [BuiltinIcons]
 * for why — with a search box, because 180 icons is well past what anyone
 * scans by eye. Your icons is the [IconLibrary], so a picture the slot wore
 * before is one tap away after trying something else. Packs borrows one
 * glyph from an installed pack without switching the whole board to it.
 *
 * The tab that opens is the one the slot's current choice came from.
 */
@Composable
private fun IconPickerDialog(
    slot: IconSlot,
    settings: LiveSettings,
    variants: List<VariantChoice>,
    packs: List<PackChoice>,
    installed: List<SystemIconPack>,
    onPickVariant: (String) -> Unit,
    onPickBuiltin: (String) -> Unit,
    onPickPack: (String) -> Unit,
    onPickLibrary: (String) -> Unit,
    onPickInstalled: (String) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val override = settings.watch { it.icons.overrides[slot.id] }
    var tab by remember(slot.id) {
        mutableStateOf(
            when {
                IconOverrides.libraryIdOf(override) != null -> PickerTab.YOURS
                override?.startsWith(IconOverrides.PACK_PREFIX) == true -> PickerTab.PACKS
                override?.startsWith(IconOverrides.SYSTEM_PACK_PREFIX) == true -> PickerTab.INSTALLED
                else -> PickerTab.BUILTIN
            },
        )
    }
    val tabs = PickerTab.entries.filter {
        when (it) {
            PickerTab.PACKS -> packs.isNotEmpty()
            PickerTab.INSTALLED -> installed.isNotEmpty()
            else -> true
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(slotLabel(context, slot)) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (variants.isNotEmpty()) {
                    // Above the tabs, because a second look of the same icon
                    // is the likelier thing to want than a different icon.
                    val picked = IconOverrides.variantOf(override)
                    Text(
                        stringResource(R.string.plugins_icons_picker_variants_title),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                    ) {
                        for (choice in variants) {
                            val name = choice.name
                            IconGridCell(
                                name = if (name == null) {
                                    stringResource(CommonR.string.common_default)
                                } else {
                                    variantLabel(context, name)
                                },
                                // The default look is "no choice made", so it
                                // reads as picked only when nothing else is.
                                selected = if (name == null) override == null else name == picked,
                                onClick = { if (name == null) onReset() else onPickVariant(name) },
                                modifier = Modifier.width(IconGridCellMinWidth),
                            ) { ResolvedGlyph(choice.icon) }
                        }
                    }
                }
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    tabs.forEachIndexed { index, entry ->
                        SegmentedButton(
                            selected = tab == entry,
                            onClick = { tab = entry },
                            shape = SegmentedButtonDefaults.itemShape(index, tabs.size),
                            icon = {},
                        ) { Text(stringResource(entry.labelRes), maxLines = 1) }
                    }
                }
                when (tab) {
                    PickerTab.BUILTIN -> BuiltinTab(override, onPickBuiltin)
                    PickerTab.YOURS -> LibraryIconPickerGrid(
                        selectedId = IconOverrides.libraryIdOf(override),
                        onPick = { onPickLibrary(it.id) },
                        // A picture added from here is for this icon, so the
                        // first one goes straight on it.
                        onAdded = { added -> added.firstOrNull()?.let { onPickLibrary(it.id) } },
                    )
                    PickerTab.PACKS -> PacksTab(packs, override, onPickPack)
                    PickerTab.INSTALLED -> SystemPackIconGrid(installed, override, onPickInstalled)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onReset) {
                Text(stringResource(R.string.plugins_icons_picker_use_default_action))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(CommonR.string.common_cancel)) }
        },
    )
}

/**
 * Picks an icon for something that is no icon slot, a custom button (#1375):
 * the bundled glyphs, the user's own pictures, or a drawable out of an
 * installed launcher icon pack. [selected] and what [onPick] gets are icon
 * sources (`b:`, `u:`, `s:`, see [IconOverrides]). A slot's packs and looks have
 * no place here: both are named after the slot.
 *
 * The Installed tab stays with no pack on the phone and shows [noneInstalled]
 * there, since what to install is what people ask. [leadFor] is
 * [SystemPackIconGrid]'s.
 */
@Composable
internal fun IconSourcePickerDialog(
    title: String,
    selected: String?,
    installed: List<SystemIconPack>,
    noneInstalled: String,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
    leadFor: String? = null,
) {
    val context = LocalContext.current
    var tab by remember {
        mutableStateOf(
            when {
                IconOverrides.libraryIdOf(selected) != null -> PickerTab.YOURS
                selected?.startsWith(IconOverrides.SYSTEM_PACK_PREFIX) == true -> PickerTab.INSTALLED
                else -> PickerTab.BUILTIN
            },
        )
    }
    val pickLibrary = { id: String ->
        IconLibrary.get(context).touch(id)
        onPick(IconOverrides.librarySource(id))
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val tabs = listOf(PickerTab.BUILTIN, PickerTab.YOURS, PickerTab.INSTALLED)
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    tabs.forEachIndexed { index, entry ->
                        SegmentedButton(
                            selected = tab == entry,
                            onClick = { tab = entry },
                            shape = SegmentedButtonDefaults.itemShape(index, tabs.size),
                            icon = {},
                        ) { Text(stringResource(entry.labelRes), maxLines = 1) }
                    }
                }
                when (tab) {
                    PickerTab.YOURS -> LibraryIconPickerGrid(
                        selectedId = IconOverrides.libraryIdOf(selected),
                        onPick = { pickLibrary(it.id) },
                        onAdded = { added -> added.firstOrNull()?.let { pickLibrary(it.id) } },
                    )
                    PickerTab.INSTALLED ->
                        if (installed.isEmpty()) Text(noneInstalled) else SystemPackIconGrid(installed, selected, onPick, leadFor)
                    PickerTab.BUILTIN, PickerTab.PACKS ->
                        BuiltinTab(selected) { name -> onPick(IconOverrides.builtinSource(name)) }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(CommonR.string.common_cancel)) }
        },
    )
}

/** The icon a `b:`, `u:` or `s:` [source] names, ready to draw; null while it loads and when it is gone. */
@Composable
internal fun rememberSourceIcon(source: String): ResolvedIcon? {
    val libraryId = IconOverrides.libraryIdOf(source)
    return when {
        source.startsWith(IconOverrides.BUILTIN_PREFIX) -> remember(source) {
            BuiltinIcons.byName(source.removePrefix(IconOverrides.BUILTIN_PREFIX))?.let { ResolvedIcon(vector = it) }
        }
        libraryId != null -> rememberLibraryIcon(libraryId)
        else -> rememberSystemPackIcon(source)
    }
}

/** Where a `b:`, `u:` or `s:` [source] comes from, for the row that names it; null when it is gone. */
internal fun iconSourceLabel(context: Context, packs: List<SystemIconPack>, source: String): String? {
    val libraryId = IconOverrides.libraryIdOf(source)
    return when {
        source.startsWith(IconOverrides.BUILTIN_PREFIX) ->
            BuiltinIcons.byName(source.removePrefix(IconOverrides.BUILTIN_PREFIX))
                ?.let { context.getString(R.string.plugins_icons_tab_builtin) }
        libraryId != null ->
            IconLibrary.get(context).icon(libraryId)?.let { context.getString(R.string.plugins_icons_tab_yours) }
        else -> systemPackLabel(packs, source)
    }
}

/** The bundled Material set, searchable, opening on the slot's current glyph. */
@Composable
private fun BuiltinTab(override: String?, onPick: (String) -> Unit) {
    var query by remember { mutableStateOf("") }
    val selected = override?.takeIf { it.startsWith(IconOverrides.BUILTIN_PREFIX) }
        ?.removePrefix(IconOverrides.BUILTIN_PREFIX)
    val shown = remember(query) {
        val needle = query.trim()
        if (needle.isEmpty()) BuiltinIcons.names
        else BuiltinIcons.names.filter {
            it.contains(needle, ignoreCase = true) || BuiltinIcons.label(it).contains(needle, ignoreCase = true)
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text(stringResource(R.string.plugins_icons_picker_search_hint)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        if (shown.isEmpty()) {
            Text(stringResource(R.string.plugins_icons_picker_no_match, query.trim()))
            return@Column
        }
        val gridState = rememberLazyGridState()
        // Opens on the glyph this slot already carries. The catalogue runs to
        // hundreds of icons in a 280dp window, so a slot that has been changed
        // once is otherwise a scrolling hunt.
        LaunchedEffect(shown) {
            val index = shown.indexOf(selected)
            if (index >= 0) gridState.scrollToItem(index)
        }
        val rail = rememberScrollRailState(gridState)
        ScrollRailBox(
            state = rail,
            modifier = Modifier.heightIn(max = 320.dp),
        ) { cells ->
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Adaptive(IconGridCellMinWidth),
                modifier = cells,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(shown, key = { it }) { name ->
                    IconGridCell(
                        vector = BuiltinIcons.catalog.getValue(name).invoke(),
                        name = name,
                        selected = name == selected,
                        onClick = { onPick(name) },
                    )
                }
            }
        }
    }
}

/** One cell per installed pack that draws this slot, named after the pack. */
@Composable
private fun PacksTab(packs: List<PackChoice>, override: String?, onPick: (String) -> Unit) {
    if (packs.isEmpty()) {
        Text(
            stringResource(R.string.plugins_icons_packs_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(IconGridCellMinWidth),
        modifier = Modifier.heightIn(max = 320.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        items(packs, key = { it.pack.id }) { choice ->
            IconGridCell(
                name = choice.pack.name,
                selected = override == IconOverrides.packSource(choice.pack.id),
                onClick = { onPick(choice.pack.id) },
            ) { ResolvedGlyph(choice.icon) }
        }
    }
}

/** One look a slot offers in the picker's variant row; [name] null is its default look. */
private class VariantChoice(val name: String?, val icon: ResolvedIcon?)

/**
 * The looks [slot] offers under [activePackId], default first.
 *
 * Mirrors what `buildIconSet` will draw for each choice, so the row never shows
 * a look the keyboard would not. A pack that draws the slot offers its own
 * variants and nothing else, since a built-in look among a pack's glyphs is
 * exactly what picking a pack was meant to avoid. A slot the pack leaves alone
 * offers the app's variants, plus any the pack draws for it anyway.
 *
 * Empty when there is nothing to choose between, which hides the row. Blocking:
 * a pack's first read parses its files.
 */
private fun variantChoices(store: IconPackStore, activePackId: String, slot: String): List<VariantChoice> {
    val pack = store.pack(activePackId)
    val packVariants = pack?.let { store.variantsOf(it.id, slot) }.orEmpty()
    val choices = ArrayList<VariantChoice>()
    if (pack != null && slot in pack.slots) {
        for (name in packVariants) {
            resolvePackIcon(store, pack.id, IconSlots.variantKey(slot, name))
                ?.let { choices += VariantChoice(name, it) }
        }
        if (choices.isEmpty()) return emptyList()
        choices.add(0, VariantChoice(null, resolvePackIcon(store, pack.id, slot)))
        return choices
    }
    // The pack's own variant wins a name both offer, as it does on the keyboard.
    val names = (packVariants + IconDefaults.variantNames(slot)).distinct()
    for (name in names) {
        val icon = pack?.let { resolvePackIcon(store, it.id, IconSlots.variantKey(slot, name)) }
            ?: IconDefaults.variant(slot, name)?.let { ResolvedIcon(vector = it) }
            ?: continue
        choices += VariantChoice(name, icon)
    }
    if (choices.isEmpty()) return emptyList()
    choices.add(0, VariantChoice(null, IconDefaults.forSlot(slot)?.let { ResolvedIcon(vector = it) }))
    return choices
}

/**
 * The wording for a variant name. The app's own names are translated; a name
 * only a pack uses is shown as the pack spelled it, with its underscores made
 * spaces, because there is no wording for it to look up.
 */
private fun variantLabel(context: Context, name: String): String {
    val res = when (name) {
        IconDefaults.VARIANT_TEXT -> R.string.plugins_icons_variant_text
        IconDefaults.VARIANT_TEXT_SMALL -> R.string.plugins_icons_variant_text_small
        IconDefaults.VARIANT_SIMPLE -> R.string.plugins_icons_variant_simple
        IconDefaults.VARIANT_PLAIN -> R.string.plugins_icons_variant_plain
        IconDefaults.VARIANT_FILLED -> R.string.plugins_icons_variant_filled
        IconDefaults.VARIANT_WAVE -> R.string.plugins_icons_variant_wave
        IconDefaults.VARIANT_MAGNIFIER -> R.string.plugins_icons_variant_magnifier
        IconDefaults.VARIANT_BRUSH -> R.string.plugins_icons_variant_brush
        IconDefaults.VARIANT_SPEAKER -> R.string.plugins_icons_variant_speaker
        IconDefaults.VARIANT_ROBOT -> R.string.plugins_icons_variant_robot
        IconDefaults.VARIANT_CHEVRON -> R.string.plugins_icons_variant_chevron
        IconDefaults.VARIANT_MASK -> R.string.plugins_icons_variant_mask
        else -> null
    }
    return res?.let { context.getString(it) }
        ?: name.replace('_', ' ').replaceFirstChar { it.uppercaseChar() }
}

/**
 * A [ResolvedIcon] at grid size: a picture or a vector, tinted only when it is
 * monochrome, so a pack's full-colour variant previews as it will draw.
 */
@Composable
internal fun ResolvedGlyph(icon: ResolvedIcon?) {
    val size = Modifier.size(IconGridGlyph)
    val tint = if (icon == null || icon.monochrome) LocalContentColor.current else Color.Unspecified
    val bitmap = icon?.bitmap
    val vector = icon?.vector
    when {
        bitmap != null -> Icon(bitmap = bitmap, contentDescription = null, modifier = size, tint = tint)
        vector != null -> Icon(vector, contentDescription = null, modifier = size, tint = tint)
        else -> Spacer(size)
    }
}

/**
 * Reads at most [limit] bytes. Android has no `InputStream.readNBytes` before
 * API 33 and this app runs back to 24, so the bound is applied by hand — an
 * unbounded read here would let a picked file of any size into memory.
 */
internal fun java.io.InputStream.readBoundedBytes(limit: Int): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(16 * 1024)
    while (out.size() < limit) {
        val n = read(buffer, 0, minOf(buffer.size, limit - out.size()))
        if (n <= 0) break
        out.write(buffer, 0, n)
    }
    return out.toByteArray()
}

/** The route of the Your icons page, under the Icons screen. */
internal const val ICON_LIBRARY_ROUTE = "icons/library"
