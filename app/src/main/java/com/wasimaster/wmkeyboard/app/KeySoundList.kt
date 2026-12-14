package com.wasimaster.wmkeyboard.app

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.core.ui.pluralStringResource
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.core.util.safeQuantityString
import com.wasimaster.wmkeyboard.core.util.safeString
import com.wasimaster.wmkeyboard.common.R as CommonR
import com.wasimaster.wmkeyboard.core.addons.AddonDownloadManager
import com.wasimaster.wmkeyboard.core.addons.AddonPreviewContent
import com.wasimaster.wmkeyboard.core.addons.AddonPreviewReader
import com.wasimaster.wmkeyboard.core.addons.AddonType
import com.wasimaster.wmkeyboard.core.addons.resolve
import com.wasimaster.wmkeyboard.core.feedback.InstalledSoundPack
import com.wasimaster.wmkeyboard.core.feedback.KeySoundPlayer
import com.wasimaster.wmkeyboard.core.feedback.SoundFile
import com.wasimaster.wmkeyboard.core.feedback.SoundImportResult
import com.wasimaster.wmkeyboard.core.feedback.SoundPackFile
import com.wasimaster.wmkeyboard.core.feedback.SoundPackImportResult
import com.wasimaster.wmkeyboard.core.feedback.SoundPackStore
import com.wasimaster.wmkeyboard.core.feedback.SoundStore
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Check
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Delete
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.FileOpen
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.FolderOpen
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.PlayArrow
import com.wasimaster.wmkeyboard.core.netlog.OfflineBuild
import com.wasimaster.wmkeyboard.core.settings.KeySoundStyle
import com.wasimaster.wmkeyboard.core.settings.SettingsDefaults
import com.wasimaster.wmkeyboard.core.settings.SettingsRepository
import com.wasimaster.wmkeyboard.core.util.requireInputStream
import com.wasimaster.wmkeyboard.feedback.R as FeedbackR
import java.io.File
import java.io.InputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The styles that name a sound of their own, with the name and the line under it. */
private enum class BuiltInKeySound(val style: KeySoundStyle, @StringRes val label: Int, @StringRes val about: Int) {
    CLICK(KeySoundStyle.CLICK, R.string.hardware_sound_style_click_label, R.string.hardware_sound_style_click_desc),
    STANDARD(KeySoundStyle.STANDARD, R.string.hardware_sound_style_standard_label, R.string.hardware_sound_style_standard_desc),
    POP(KeySoundStyle.POP, R.string.hardware_sound_style_pop_label, R.string.hardware_sound_style_pop_desc),
    THOCK(KeySoundStyle.THOCK, R.string.hardware_sound_style_thock_label, R.string.hardware_sound_style_thock_desc),
    CHIME(KeySoundStyle.CHIME, R.string.hardware_sound_style_chime_label, R.string.hardware_sound_style_chime_desc),
}

/**
 * Every sound the keys can make, in one list (#1859): the five built in, the
 * sounds and packs installed here, then the ones in the add-on store, with one
 * button over them all that imports whatever file it is given.
 *
 * These used to be seven chips, two of which opened a list of their own with an
 * import button of its own, and the store was a page away from either.
 *
 * A press picks a sound and plays it. One from the store is only played: what
 * it would replace is still the sound in use until Install is pressed.
 */
@Composable
internal fun KeySoundList(
    repository: SettingsRepository,
    settings: LiveSettings,
    onNavigate: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val soundStore = remember { SoundStore.get(context) }
    val soundRevision by soundStore.revision.collectAsStateWithLifecycle()
    val sounds = remember(soundRevision) { soundStore.sounds() }
    val packStore = remember { SoundPackStore.get(context) }
    val packRevision by packStore.revision.collectAsStateWithLifecycle()
    val packs = remember(packRevision) { packStore.packs() }

    val style = settings.watch { it.sound.style }
    val customId = settings.watch { it.sound.customId }
    val packId = settings.watch { it.sound.packId }
    // Resolved as the player resolves them, by id and then by name, so a
    // restored backup ticks the row it plays.
    val soundInUse = remember(soundRevision, style, customId) {
        if (style == KeySoundStyle.CUSTOM) {
            (sounds.find { it.id == customId } ?: sounds.find { it.name.equals(customId, ignoreCase = true) })?.id
        } else {
            null
        }
    }
    val packInUse = remember(packRevision, style, packId) {
        if (style == KeySoundStyle.PACK) packStore.resolve(packId) else null
    }
    val builtInUse = when (style) {
        // A sound whose file is gone plays the click, so the click is what is ticked.
        KeySoundStyle.CUSTOM -> KeySoundStyle.CLICK.takeIf { soundInUse == null }
        KeySoundStyle.PACK -> KeySoundStyle.CLICK.takeIf { packInUse == null }
        else -> style
    }

    Column(modifier = Modifier.padding(vertical = 4.dp)) {
        // The Sound addons' Use button lands here when it cannot find the
        // sound's own row: the title resource is the highlight key.
        ControlSetting(
            R.string.hardware_sound_style_title,
            info = stringResource(R.string.hardware_sound_style_info),
        ) { KeySoundImportButton(repository, settings) }

        for (sound in BuiltInKeySound.entries) {
            WmRow(
                title = stringResource(sound.label),
                subtitle = stringResource(sound.about),
                trailing = if (builtInUse == sound.style) {
                    { SoundInUseTick() }
                } else {
                    null
                },
                onClick = {
                    scope.launch { repository.setKeySoundStyle(sound.style) }
                    KeySoundPlayer.preview(context, sound.style, settings.value.sound.volume)
                },
            )
        }
        for (sound in sounds) key(sound.id) {
            val selected = soundInUse == sound.id
            InstalledSoundRow(
                id = sound.id,
                name = sound.name,
                detail = sound.author,
                selected = selected,
                onDelete = {
                    scope.launch {
                        withContext(Dispatchers.IO) { soundStore.delete(sound.id) }
                        // The pool keeps its decoded copy independently of the
                        // file, so it has to be told too.
                        KeySoundPlayer.forgetCustom(sound.id)
                        // Back to the default, since the sound it played is gone.
                        if (selected) repository.setKeySoundStyle(SettingsDefaults.sound.style)
                    }
                },
            ) {
                scope.launch { repository.setKeySoundCustomId(sound.id) }
                KeySoundPlayer.preview(context, KeySoundStyle.CUSTOM, settings.value.sound.volume, sound.id)
            }
        }
        for (pack in packs) key(pack.id) {
            val selected = packInUse == pack.id
            InstalledSoundRow(
                id = pack.id,
                name = pack.name,
                detail = soundPackDetail(pack),
                selected = selected,
                onDelete = {
                    scope.launch {
                        withContext(Dispatchers.IO) { packStore.delete(pack.id) }
                        KeySoundPlayer.forgetPack(pack.id)
                        if (selected) repository.setKeySoundStyle(SettingsDefaults.sound.style)
                    }
                },
            ) {
                scope.launch { repository.setKeySoundPackId(pack.id) }
                // The whole keystroke, not just the way down: a pack that
                // recorded the switch returning is being judged on both
                // halves, and half of it is a different pack.
                KeySoundPlayer.previewStroke(context, KeySoundStyle.PACK, settings.value.sound.volume, pack.id)
            }
        }
        if (!OfflineBuild.isThisBuild) {
            StoreSounds(settings)
            AddonStoreRow(AddonType.SoundPack, onNavigate)
        }
    }
}

/** The tick on the row whose sound the keys play. */
@Composable
private fun SoundInUseTick() {
    Icon(
        Icons.Outlined.Check,
        contentDescription = stringResource(R.string.hardware_sound_selected_desc),
        tint = MaterialTheme.colorScheme.primary,
    )
}

/** One installed sound or pack: a press plays and picks it, the bin or a swipe takes it out. */
@Composable
private fun InstalledSoundRow(
    id: String,
    name: String,
    detail: String,
    selected: Boolean,
    onDelete: () -> Unit,
    onClick: () -> Unit,
) {
    val deleteLabel = stringResource(R.string.hardware_sound_delete_desc, name)
    HighlightableItem(id) {
        WmRow(
            title = name,
            subtitle = detail.ifBlank { null },
            swipeActions = listOf(deleteSwipeAction(deleteLabel, onDelete)),
            trailing = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (selected) SoundInUseTick()
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Outlined.Delete, contentDescription = deleteLabel)
                    }
                }
            },
            onClick = onClick,
        )
    }
}

/**
 * What tells one pack from another: how many recordings it holds, and which
 * keys it recorded apart. Format-safe throughout: Play's machine translation
 * broke these placeholders once and the row crashed the screen.
 */
@Composable
private fun soundPackDetail(pack: InstalledSoundPack): String {
    val roles = pack.roles
    val variants = pluralStringResource(
        R.plurals.hardware_sound_pack_variants,
        pack.variantCount,
        pack.variantCount,
    )
    val withRoles = if (roles.isEmpty()) {
        variants
    } else {
        stringResource(R.string.hardware_sound_pack_variants_and_roles, variants, roles.joinToString(", "))
    }
    // How many keys the pack recorded individually, which is the one thing
    // that tells a voice pack apart from a switch pack at a glance.
    val counts = if (pack.keyCount > 0) {
        pluralStringResource(R.plurals.hardware_sound_pack_with_keys, pack.keyCount, withRoles, pack.keyCount)
    } else {
        withRoles
    }
    return if (pack.hasRelease == true) {
        stringResource(R.string.hardware_sound_pack_with_release, counts)
    } else {
        counts
    }
}

// ---- the store's sounds ----------------------------------------------------

private val SOUND_SHELF = setOf(AddonType.Sound, AddonType.SoundPack)

/** Sounds of the store shown before Show all. */
private const val SHELF_FIRST_SOUNDS = 8

/** The store's sounds and packs that are not installed, in rows: there is nothing in them to look at. */
@Composable
private fun StoreSounds(settings: LiveSettings) {
    val shelf = rememberAddonShelf(SOUND_SHELF)
    val install = rememberShelfInstaller()
    val states by AddonDownloadManager.states.collectAsStateWithLifecycle()
    // One that has just been installed is already in the list, a few rows up.
    val offered = shelf.addons.filterNot {
        cardStatus(states, it.entry, it.repo.id) is AddonDownloadManager.AddonStatus.Installed
    }
    var all by rememberSaveable { mutableStateOf(false) }
    val shown = if (all) offered else offered.take(SHELF_FIRST_SOUNDS)
    if (shown.isNotEmpty()) CaptionText(stringResource(R.string.hardware_sound_store_caption))
    for (addon in shown) key(addon.key) {
        StoreSoundRow(
            addon,
            status = cardStatus(states, addon.entry, addon.repo.id),
            settings = settings,
            onInstall = { install(addon) },
        )
    }
    ShelfFooter(shelf, hidden = offered.size - shown.size) { all = true }
}

/**
 * One sound of the store. A press plays it, fetching it to the cache the first
 * time, and a pack plays its next recording on each press: how much they differ
 * is what a pack is judged on.
 */
@Composable
private fun StoreSoundRow(
    addon: ShelfAddon,
    status: AddonDownloadManager.AddonStatus,
    settings: LiveSettings,
    onInstall: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var recordings by remember { mutableStateOf<List<File>>(emptyList()) }
    var next by remember { mutableIntStateOf(0) }
    var fetching by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }

    fun playNext() {
        val file = recordings.getOrNull(next % recordings.size.coerceAtLeast(1)) ?: return
        next++
        AddonSoundPreview.play(file, settings.value.sound.volume)
    }

    val play: () -> Unit = {
        when {
            recordings.isNotEmpty() -> playNext()
            !fetching -> {
                fetching = true
                failed = false
                scope.launch {
                    recordings = withContext(Dispatchers.IO) { fetchRecordings(context, addon) }
                    fetching = false
                    if (recordings.isEmpty()) failed = true else playNext()
                }
            }
        }
    }
    val entry = addon.entry
    val about = listOfNotNull(
        stringResource(entry.type.singularLabelRes),
        entry.sizeBytes?.let { formatBytes(it) },
        entry.author.takeIf { it.isNotBlank() },
    ).joinToString(" · ")
    WmRow(
        title = entry.name,
        subtitle = when {
            status is AddonDownloadManager.AddonStatus.Failed -> status.text.resolve(context)
            failed -> stringResource(R.string.addon_preview_error)
            else -> about
        },
        leading = {
            if (fetching) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp))
            } else {
                Icon(
                    Icons.Outlined.PlayArrow,
                    contentDescription = stringResource(R.string.addon_preview_play_sound_title),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        },
        trailing = { StatusBadge(status, hasPreview = false, onInstall = onInstall) },
        onClick = play,
    )
}

/** The recordings in [addon], written out to the cache; empty when it could not be fetched or read. Blocking. */
private fun fetchRecordings(context: Context, addon: ShelfAddon): List<File> {
    val payload = AddonDownloadManager.fetchPayload(addon.manifestUrl, addon.entry, context.cacheDir)
        ?: return emptyList()
    return when (val content = AddonPreviewReader.read(addon.entry, payload)) {
        is AddonPreviewContent.Sound -> listOf(content.file)
        is AddonPreviewContent.SoundPack -> content.variants
        else -> emptyList()
    }
}

// ---- importing -------------------------------------------------------------

/**
 * One button for a sound, a pack or a folder of sounds.
 *
 * Which of the first two a file is comes from the file: a pack is a zip, and
 * providers report a `.wmsoundpack` as plain bytes as often as not. The folder
 * stays a choice of its own, since Android's file picker cannot pick one.
 */
@Composable
private fun KeySoundImportButton(repository: SettingsRepository, settings: LiveSettings) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var choosing by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    // Nothing is said on success: the sound that was just picked plays itself,
    // which says it better.
    suspend fun land(result: ImportedKeySound) {
        val volume = settings.value.sound.volume
        when (result) {
            is ImportedKeySound.Single -> if (result.result is SoundImportResult.Imported) {
                val id = result.result.sound.id
                repository.setKeySoundCustomId(id)
                KeySoundPlayer.preview(context, KeySoundStyle.CUSTOM, volume, id)
            } else {
                message = describeSoundImport(context, result.result)
            }
            is ImportedKeySound.Pack -> if (result.result is SoundPackImportResult.Imported) {
                val id = result.result.pack.id
                repository.setKeySoundPackId(id)
                KeySoundPlayer.previewStroke(context, KeySoundStyle.PACK, volume, id)
            } else {
                message = describeSoundPackImport(context, result.result)
            }
        }
    }

    val fileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch { land(withContext(Dispatchers.IO) { importKeySoundFile(context, uri) }) }
    }
    // A folder of sound files (#1774), such as Android's own KeypressStandard,
    // KeypressDelete, KeypressReturn and KeypressSpacebar, read as one pack.
    val folderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
        if (tree == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { importSoundPackFolder(context, tree, SoundPackStore.get(context)) }
                    .getOrElse { SoundPackImportResult.Failed }
            }
            land(ImportedKeySound.Pack(result))
        }
    }

    OutlinedButton(onClick = { choosing = true }, modifier = Modifier.padding(top = 8.dp)) {
        Text(stringResource(R.string.hardware_sound_import_any_action))
    }

    if (choosing) {
        AlertDialog(
            onDismissRequest = { choosing = false },
            title = { Text(stringResource(R.string.hardware_sound_import_any_action)) },
            text = {
                Column {
                    WmRow(
                        title = stringResource(R.string.hardware_sound_import_file_label),
                        subtitle = stringResource(R.string.hardware_sound_import_file_desc),
                        icon = Icons.Outlined.FileOpen,
                        onClick = {
                            choosing = false
                            fileLauncher.launch(KEY_SOUND_MIME_TYPES)
                        },
                    )
                    WmRow(
                        title = stringResource(R.string.hardware_sound_import_folder_label),
                        subtitle = stringResource(R.string.hardware_sound_import_folder_desc),
                        icon = Icons.Outlined.FolderOpen,
                        onClick = {
                            choosing = false
                            folderLauncher.launch(null)
                        },
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { choosing = false }) { Text(stringResource(CommonR.string.common_cancel)) }
            },
        )
    }
    message?.let { text ->
        AlertDialog(
            onDismissRequest = { message = null },
            text = { Text(text) },
            confirmButton = {
                TextButton(onClick = { message = null }) { Text(stringResource(CommonR.string.common_ok)) }
            },
        )
    }
}

/** What the one import button read the file as, and how that went. */
private sealed interface ImportedKeySound {
    class Single(val result: SoundImportResult) : ImportedKeySound
    class Pack(val result: SoundPackImportResult) : ImportedKeySound
}

private val KEY_SOUND_MIME_TYPES = (SoundFile.IMPORT_MIME_TYPES + SoundPackFile.IMPORT_MIME_TYPES).distinct().toTypedArray()

/** The first bytes of every zip with something in it. */
private val ZIP_HEAD = byteArrayOf('P'.code.toByte(), 'K'.code.toByte(), 3, 4)

/** Reads [uri] as a pack when it is a zip and as a single sound when it is not. Blocking. */
private fun importKeySoundFile(context: Context, uri: Uri): ImportedKeySound {
    val resolver = context.contentResolver
    val name = fontFileLabel(context, uri)
    val zipped = runCatching {
        resolver.requireInputStream(uri).use { input -> ZIP_HEAD.all { input.read() == it.toInt() } }
    }.getOrDefault(false)
    if (zipped) {
        val result = runCatching {
            resolver.requireInputStream(uri).use {
                SoundPackFile.import(it, SoundPackStore.get(context), fallbackName = name)
            }
        }.getOrElse { SoundPackImportResult.Failed }
        return ImportedKeySound.Pack(result)
    }
    val result = runCatching {
        resolver.requireInputStream(uri).use { SoundFile.import(it, SoundStore.get(context), name = name) }
    }.getOrElse { SoundImportResult.Failed(FeedbackR.string.core_feedback_sound_import_read_error) }
    return ImportedKeySound.Single(result)
}

/** Why a sound file was refused, in words; null when it was not. */
private fun describeSoundImport(context: Context, result: SoundImportResult): String? = when (result) {
    is SoundImportResult.Imported -> null
    is SoundImportResult.NotASound -> context.getString(result.messageRes)
    SoundImportResult.TooManySounds -> context.resources.safeQuantityString(
        R.plurals.hardware_sound_limit_error,
        SoundStore.MAX_SOUNDS,
        SoundStore.MAX_SOUNDS,
    )
    // The refusal carries at most one argument, and "" means none.
    is SoundImportResult.Failed -> if (result.messageArg.isEmpty()) {
        context.getString(result.messageRes)
    } else {
        context.safeString(result.messageRes, result.messageArg)
    }
}

/**
 * The files directly inside a picked folder, imported as one sound pack
 * (#1774). Read lazily, one at a time, by [SoundPackFile.importFolder], so a
 * folder with a film in it costs the cap and not the film.
 */
private fun importSoundPackFolder(context: Context, tree: Uri, store: SoundPackStore): SoundPackImportResult {
    val resolver = context.contentResolver
    val treeId = DocumentsContract.getTreeDocumentId(tree)
    val folderName = resolver.query(
        DocumentsContract.buildDocumentUriUsingTree(tree, treeId),
        arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
        null,
        null,
        null,
    )?.use { rows -> if (rows.moveToFirst() && !rows.isNull(0)) rows.getString(0) else null }
        ?: tree.lastPathSegment.orEmpty().substringAfterLast('/').substringAfterLast(':')
    val files = ArrayList<Pair<String, () -> InputStream?>>()
    val projection = arrayOf(
        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
        DocumentsContract.Document.COLUMN_MIME_TYPE,
    )
    resolver.query(DocumentsContract.buildChildDocumentsUriUsingTree(tree, treeId), projection, null, null, null)
        ?.use { rows ->
            val id = rows.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val name = rows.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mime = rows.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
            if (id < 0 || name < 0) return@use
            while (rows.moveToNext()) {
                val type = if (mime >= 0 && !rows.isNull(mime)) rows.getString(mime) else ""
                if (type == DocumentsContract.Document.MIME_TYPE_DIR || rows.isNull(name)) continue
                val uri = DocumentsContract.buildDocumentUriUsingTree(tree, rows.getString(id))
                val open: () -> InputStream? = { resolver.openInputStream(uri) }
                files.add(rows.getString(name) to open)
            }
        }
    return SoundPackFile.importFolder(files, store, fallbackName = folderName)
}
