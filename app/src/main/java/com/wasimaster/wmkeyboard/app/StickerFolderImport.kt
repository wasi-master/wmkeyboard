package com.wasimaster.wmkeyboard.app

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.common.R as CommonR
import com.wasimaster.wmkeyboard.core.selection.LineEdits
import com.wasimaster.wmkeyboard.core.stickers.StickerImportResult
import com.wasimaster.wmkeyboard.core.stickers.StickerPackAdoption
import com.wasimaster.wmkeyboard.core.stickers.StickerPackStore
import com.wasimaster.wmkeyboard.core.ui.pluralStringResource
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.core.util.readBytesCapped
import com.wasimaster.wmkeyboard.core.util.safeQuantityString
import com.wasimaster.wmkeyboard.core.util.safeString
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One picture found in a folder: where to read it, and its file name. */
internal class FolderPicture(val uri: Uri, val name: String)

/** A folder with pictures straight in it, which becomes a pack called [name]. */
internal class PictureFolder(val name: String, val pictures: List<FolderPicture>)

/** Folders inside folders are followed this far down from the one that was picked. */
private const val MAX_FOLDER_DEPTH = 4

/** A picked storage root holds more folders than anyone wants as packs; the scan stops here. */
private const val MAX_FOLDERS_READ = 400

/**
 * Whether a file is a picture a sticker can be made of, by the type its
 * provider gives it, or by its name when that says nothing. An SVG is an image
 * by its type, but nothing here can draw one.
 */
internal fun isStickerPicture(mime: String, name: String): Boolean {
    val extension = name.substringAfterLast('.', "").lowercase()
    if (mime.startsWith("image/")) return !mime.contains("svg") && extension != "svg"
    return extension in PICTURE_EXTENSIONS
}

private val PICTURE_EXTENSIONS = setOf("png", "apng", "webp", "gif", "jpg", "jpeg", "heic", "heif", "avif", "bmp")

/**
 * The picked folder [tree] and the folders in it that hold pictures, each with
 * its own pictures in the order of their names, so `2.png` comes before
 * `10.png`. Hidden folders and hidden files are left alone. Blocking.
 */
internal fun scanPictureFolders(resolver: ContentResolver, tree: Uri): List<PictureFolder> {
    val treeId = DocumentsContract.getTreeDocumentId(tree)
    val rootName = resolver.query(
        DocumentsContract.buildDocumentUriUsingTree(tree, treeId),
        arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
        null,
        null,
        null,
    )?.use { rows -> if (rows.moveToFirst() && !rows.isNull(0)) rows.getString(0) else null }
        ?: treeId.substringAfterLast('/').substringAfterLast(':')

    val projection = arrayOf(
        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
        DocumentsContract.Document.COLUMN_MIME_TYPE,
    )
    val found = ArrayList<PictureFolder>()
    var read = 0

    fun walk(folderId: String, folderName: String, depth: Int) {
        if (read++ >= MAX_FOLDERS_READ) return
        val pictures = ArrayList<FolderPicture>()
        val inside = ArrayList<Pair<String, String>>()
        // One folder that will not open does not cost the others.
        runCatching {
            resolver.query(DocumentsContract.buildChildDocumentsUriUsingTree(tree, folderId), projection, null, null, null)
        }.getOrNull()?.use { rows ->
            while (rows.moveToNext()) {
                val id = rows.getString(0) ?: continue
                val name = if (rows.isNull(1)) "" else rows.getString(1)
                val mime = if (rows.isNull(2)) "" else rows.getString(2)
                when {
                    name.startsWith(".") -> Unit
                    mime == DocumentsContract.Document.MIME_TYPE_DIR -> inside += id to name
                    isStickerPicture(mime, name) ->
                        pictures += FolderPicture(DocumentsContract.buildDocumentUriUsingTree(tree, id), name)
                }
            }
        }
        if (pictures.isNotEmpty()) {
            found += PictureFolder(folderName, pictures.sortedWith(compareBy(LineEdits.NATURAL) { it.name }))
        }
        if (depth >= MAX_FOLDER_DEPTH) return
        for ((id, name) in inside.sortedWith(compareBy(LineEdits.NATURAL) { it.second })) walk(id, name, depth + 1)
    }
    walk(treeId, rootName, depth = 0)
    return found
}

/** What is known of the folder the user picked. */
private sealed interface FolderPick {
    data object Reading : FolderPick
    class Read(val folders: List<PictureFolder>) : FolderPick
}

/**
 * Import a folder (#1947): the folder picker, then what is in the folder, then
 * a pack per folder of pictures. A folder with no folders of pictures in it
 * shows its pictures to pick from, the way a pack file does; one with several
 * lists them, since whoever keeps stickers in folders keeps a set in each.
 *
 * Returns what opens the picker. [startImport] runs the import in the
 * background and ends with its message; [onMessage] is told when there was
 * nothing to import.
 */
@Composable
internal fun rememberStickerFolderImport(
    store: StickerPackStore,
    startImport: (title: String, work: suspend (report: (done: Int, total: Int) -> Unit) -> String) -> Unit,
    onMessage: (String) -> Unit,
): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pick by remember { mutableStateOf<FolderPick?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
        if (tree == null) return@rememberLauncherForActivityResult
        pick = FolderPick.Reading
        scope.launch {
            val folders = withContext(Dispatchers.IO) {
                runCatching { scanPictureFolders(context.contentResolver, tree) }.getOrDefault(emptyList())
            }
            if (folders.isEmpty()) {
                pick = null
                onMessage(context.safeString(R.string.import_sticker_folder_none))
            } else {
                pick = FolderPick.Read(folders)
            }
        }
    }

    fun makePacks(folders: List<PictureFolder>) {
        pick = null
        val app = context.applicationContext
        val title = folders.singleOrNull()?.let { context.safeString(R.string.import_stickers_task_title, it.name) }
            ?: context.safeString(R.string.import_sticker_folder_title)
        startImport(title) { report -> importPictureFolders(app, store, folders, report) }
    }

    when (val now = pick) {
        null -> Unit
        FolderPick.Reading -> AlertDialog(
            onDismissRequest = {},
            text = { Text(stringResource(R.string.import_whatsapp_folder_scanning)) },
            confirmButton = {},
        )
        is FolderPick.Read -> {
            val only = now.folders.singleOrNull()
            if (only != null) {
                FolderPicturesPage(only, onAdd = { makePacks(listOf(it)) }, onDismiss = { pick = null })
            } else {
                FolderListDialog(now.folders, onImport = { makePacks(it) }, onDismiss = { pick = null })
            }
        }
    }
    return { launcher.launch(null) }
}

/** The pictures of the one folder there is, all ticked. */
@Composable
private fun FolderPicturesPage(folder: PictureFolder, onAdd: (PictureFolder) -> Unit, onDismiss: () -> Unit) {
    var chosen by remember(folder) { mutableStateOf(folder.pictures.indices.toSet()) }
    val shown = remember(folder) { folder.pictures.map { PickSticker(it.uri, it.name.substringBeforeLast('.')) } }
    StickerPickPage(
        title = folder.name,
        subtitle = if (folder.pictures.size > StickerPackStore.MAX_STICKERS_PER_PACK) {
            stringResource(R.string.import_sticker_folder_split, StickerPackStore.MAX_STICKERS_PER_PACK)
        } else {
            null
        },
        stickers = shown,
        chosen = chosen,
        onChosenChange = { chosen = it },
        progress = null,
        onAdd = { onAdd(PictureFolder(folder.name, folder.pictures.filterIndexed { at, _ -> at in chosen })) },
        onDismiss = onDismiss,
    )
}

/** The folders of pictures that were found, each to become a pack, all ticked. */
@Composable
private fun FolderListDialog(folders: List<PictureFolder>, onImport: (List<PictureFolder>) -> Unit, onDismiss: () -> Unit) {
    var chosen by remember(folders) { mutableStateOf(folders.indices.toSet()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.import_sticker_folder_list_title)) },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                Text(
                    stringResource(R.string.import_sticker_folder_list_body, StickerPackStore.MAX_STICKERS_PER_PACK),
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                folders.forEachIndexed { at, folder ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { chosen = chosen.withToggled(at) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = at in chosen, onCheckedChange = null)
                        Column(Modifier.padding(start = 12.dp)) {
                            Text(folder.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                pluralStringResource(
                                    R.plurals.import_sticker_folder_pictures,
                                    folder.pictures.size,
                                    folder.pictures.size,
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = chosen.isNotEmpty(),
                onClick = { onImport(folders.filterIndexed { at, _ -> at in chosen }) },
            ) { Text(stringResource(R.string.import_sticker_folder_import_action)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(CommonR.string.common_cancel)) }
        },
    )
}

/**
 * Makes the packs, one per folder, and more than one for a folder with more
 * pictures than a pack holds, and returns what to tell the user. Blocking.
 */
private fun importPictureFolders(
    context: Context,
    store: StickerPackStore,
    folders: List<PictureFolder>,
    report: (done: Int, total: Int) -> Unit,
): String {
    val packs = folders.flatMap { folder ->
        folder.pictures.chunked(StickerPackStore.MAX_STICKERS_PER_PACK).map { PictureFolder(folder.name, it) }
    }
    val total = packs.sumOf { it.pictures.size }
    var before = 0
    val results = ArrayList<Pair<String, StickerImportResult>>()
    for (pack in packs) {
        val from = before
        report(from, total)
        val result = runCatching {
            StickerPackAdoption.adopt(
                store = store,
                name = pack.name,
                incoming = pack.pictures.map { picture ->
                    StickerPackAdoption.Incoming(
                        label = picture.name,
                        read = { runCatching { context.contentResolver.readBytesCapped(picture.uri) }.getOrNull() },
                    )
                },
                onProgress = { done, _ -> report(from + done, total) },
            )
        }.getOrDefault(StickerImportResult.Failed)
        results += pack.name to result
        // No room for another pack: the rest would only fail the same way, slowly.
        if (result == StickerImportResult.TooManyPacks) break
        before += pack.pictures.size
    }
    results.singleOrNull()?.let { return it.second.describe(context) }
    val full = results.last().second == StickerImportResult.TooManyPacks
    val summary = bulkImportSummary(
        context,
        imported = results.count { it.second is StickerImportResult.Imported },
        failed = results.filter { it.second !is StickerImportResult.Imported && it.second != StickerImportResult.TooManyPacks }
            .map { it.first },
    )
    if (!full) return summary
    return summary + "\n\n" + context.resources.safeQuantityString(
        R.plurals.import_stickers_too_many,
        StickerPackStore.MAX_PACKS,
        StickerPackStore.MAX_PACKS,
    )
}
