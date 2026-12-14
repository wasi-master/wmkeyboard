package com.wasimaster.wmkeyboard.app

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.core.ui.pluralStringResource
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.core.util.safeQuantityString
import com.wasimaster.wmkeyboard.common.R as CommonR
import com.wasimaster.wmkeyboard.core.script.LanguageRegistry
import com.wasimaster.wmkeyboard.core.util.requireInputStream
import com.wasimaster.wmkeyboard.core.vocab.VocabImportLanguage
import com.wasimaster.wmkeyboard.core.vocab.VocabPackFile
import com.wasimaster.wmkeyboard.core.vocab.VocabPacks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The app's id for a language an imported file names: a locale tag
 * (`es_ES`) or the language's English or own name. Null for anything else;
 * `byId` would fall back.
 */
internal fun vocabLanguageId(stated: String): String? {
    val tag = stated.trim().replace('_', '-')
    for (id in listOf(stated.trim(), tag, tag.substringBefore('-'))) {
        LanguageRegistry.all.firstOrNull { it.id.equals(id, ignoreCase = true) }?.let { return it.id }
    }
    return LanguageRegistry.all.firstOrNull {
        it.englishName.equals(tag, ignoreCase = true) || it.displayName.equals(tag, ignoreCase = true)
    }?.id
}

/** What [VocabImportLanguage] needs to know of [read]. */
internal fun vocabImportItem(read: VocabPacks.ReadResult.Read): VocabImportLanguage.Item {
    val catalog = read.catalogEntry
    return VocabImportLanguage.Item(
        packFile = read.packFile,
        language = catalog?.langId ?: VocabImportLanguage.resolve(read.stated, ::vocabLanguageId),
        fixed = catalog != null,
    )
}

/** The files picked, read and waiting for their language. [only] is why a single file could not be read. */
private class VocabPick(
    val reads: List<VocabPacks.ReadResult.Read>,
    val failed: List<String>,
    val single: Boolean,
    val only: VocabPacks.ImportResult?,
) {
    val plan = VocabImportLanguage.plan(reads.map(::vocabImportItem))
}

/** Reads every file at [uris], and each pack in one that is a zip of lists, saving nothing. Blocking. */
private fun readVocabFiles(context: Context, uris: List<Uri>): VocabPick {
    val reads = ArrayList<VocabPacks.ReadResult.Read>()
    val failed = ArrayList<String>()
    var only: VocabPacks.ImportResult? = null
    var single = uris.size == 1
    fun take(name: String, result: VocabPacks.ReadResult?) {
        when (result) {
            is VocabPacks.ReadResult.Read -> reads += result
            is VocabPacks.ReadResult.Failed -> {
                failed += name
                only = result.why
            }
            null -> failed += name
        }
    }
    for (uri in uris) {
        // Several lists in one zip (the lists screen's pick bar exports them
        // so): each comes in on its own.
        if (PackBundle.isBundle(context, uri, VocabPackFile.FILE_EXTENSION)) {
            single = false
            runCatching {
                PackBundle.forEachPack(context, uri, VocabPackFile.FILE_EXTENSION) { entry, input ->
                    take(entry, input?.use { runCatching { VocabPacks.read(context.filesDir, entry, it) }.getOrNull() })
                }
            }
            continue
        }
        val name = runCatching { WMFileTypes.displayName(context, uri) }.getOrNull()?.ifBlank { null } ?: "vocabulary"
        take(
            name,
            runCatching { context.contentResolver.requireInputStream(uri).use { VocabPacks.read(context.filesDir, name, it) } }.getOrNull(),
        )
    }
    return VocabPick(reads, failed, single, only)
}

/** Saves [pick] with [chosen] as the answer to its question, and says how it went. Blocking. */
private fun saveVocabFiles(context: Context, pick: VocabPick, chosen: String): Pair<Int, String> {
    val failed = ArrayList(pick.failed)
    var imported = 0
    var last = pick.only
    pick.reads.forEachIndexed { index, read ->
        val result = runCatching { VocabPacks.save(context.filesDir, pick.plan.languageOf(index, chosen), read) }.getOrNull()
        if (result is VocabPacks.ImportResult.Imported) imported++ else failed += read.displayName
        last = result
    }
    if (!pick.single) return imported to bulkImportSummary(context, imported, failed)
    return imported to when (val result = last) {
        is VocabPacks.ImportResult.Imported ->
            context.resources.safeQuantityString(R.plurals.vocab_import_done, result.wordCount, result.wordCount)
        VocabPacks.ImportResult.TooLarge -> context.getString(R.string.vocab_import_too_large_error)
        VocabPacks.ImportResult.Empty -> context.getString(R.string.vocab_import_empty_error)
        VocabPacks.ImportResult.NotAPack, null -> context.getString(R.string.vocab_import_error)
    }
}

/**
 * The packs screen's import: picks any number of files, asks once for the
 * language of those that need one (#1594), and saves them. [onDone] hears how
 * many came in and what to say. Returns what opens the picker.
 */
@Composable
internal fun rememberVocabImport(onDone: (imported: Int, message: String) -> Unit): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var asking by remember { mutableStateOf<VocabPick?>(null) }

    fun save(pick: VocabPick, chosen: String) {
        scope.launch {
            val (imported, message) = withContext(Dispatchers.IO) { saveVocabFiles(context, pick, chosen) }
            onDone(imported, message)
        }
    }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            val pick = withContext(Dispatchers.IO) { readVocabFiles(context, uris) }
            if (pick.plan.start == null) save(pick, VocabImportLanguage.DEFAULT) else asking = pick
        }
    }
    asking?.let { pick ->
        VocabLanguageQuestion(
            pick,
            onImport = { language ->
                asking = null
                save(pick, language)
            },
            onDismiss = { asking = null },
        )
    }
    return { launcher.launch(arrayOf("*/*")) }
}

@Composable
private fun VocabLanguageQuestion(pick: VocabPick, onImport: (String) -> Unit, onDismiss: () -> Unit) {
    var language by remember(pick) { mutableStateOf(pick.plan.start ?: VocabImportLanguage.DEFAULT) }
    var choosing by remember(pick) { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(pluralStringResource(R.plurals.vocab_import_language_title, pick.reads.size, pick.reads.size)) },
        text = {
            Column {
                Text(
                    stringResource(
                        if (pick.plan.someKeepTheirs) {
                            R.string.vocab_import_language_mixed_body
                        } else {
                            R.string.vocab_import_language_body
                        },
                    ),
                )
                Spacer(Modifier.height(8.dp))
                WmRow(
                    title = stringResource(R.string.layout_editor_foreign_language_title),
                    icon = SettingsRowIcons[R.string.layout_editor_foreign_language_title],
                    subtitle = LanguageRegistry.byId(language).displayName,
                    onClick = { choosing = true },
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onImport(language) }) { Text(stringResource(CommonR.string.common_import)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(CommonR.string.common_cancel)) }
        },
    )
    if (choosing) {
        ForeignLanguageDialog(
            selected = language,
            onPick = {
                language = it
                choosing = false
            },
            onDismiss = { choosing = false },
        )
    }
}
