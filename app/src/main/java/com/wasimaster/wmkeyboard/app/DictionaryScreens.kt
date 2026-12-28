package com.wasimaster.wmkeyboard.app

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.annotation.StringRes
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import com.wasimaster.wmkeyboard.core.snippets.GboardDictionary
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Download
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Upload
import androidx.compose.material.icons.Icons
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Close
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import com.wasimaster.wmkeyboard.app.lock.AppLockTargets
import com.wasimaster.wmkeyboard.core.clipboard.PhoneFormats
import com.wasimaster.wmkeyboard.core.clipboard.ClipCopyRule
import com.wasimaster.wmkeyboard.core.clipboard.ClipCopyRules
import com.wasimaster.wmkeyboard.core.clipboard.ClipDetect
import com.wasimaster.wmkeyboard.core.clipboard.ClipDetects
import com.wasimaster.wmkeyboard.core.clipboard.ClipEntities
import com.wasimaster.wmkeyboard.core.clipboard.ClipEntityKind
import com.wasimaster.wmkeyboard.core.clipboard.ClipPatternGuard
import com.wasimaster.wmkeyboard.core.clipboard.CopyTidy
import com.wasimaster.wmkeyboard.core.selection.LinkCleaning
import com.wasimaster.wmkeyboard.core.selection.LinkRewrite
import com.wasimaster.wmkeyboard.core.selection.SelectionMacros
import com.wasimaster.wmkeyboard.core.icons.symbols.automirrored.outlined.Rule
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Delete
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Edit
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Language
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Remove
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.ExpandMore
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Phone
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Tag
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Search
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.SwapVert
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.wasimaster.wmkeyboard.core.ui.pluralStringResource
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.core.util.safeQuantityString
import com.wasimaster.wmkeyboard.core.util.AppToast as Toast
import androidx.compose.ui.platform.LocalContext
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.common.R as CommonR
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import androidx.compose.ui.text.font.FontFamily
import com.wasimaster.wmkeyboard.core.util.readTextCapped
import kotlinx.coroutines.withContext
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.FilterChip
import com.wasimaster.wmkeyboard.core.script.LanguageRegistry
import com.wasimaster.wmkeyboard.core.settings.BlacklistScope
import com.wasimaster.wmkeyboard.core.settings.SettingsDefaults
import com.wasimaster.wmkeyboard.core.settings.DictionarySort
import com.wasimaster.wmkeyboard.core.settings.DictionarySortKey
import com.wasimaster.wmkeyboard.core.settings.dictionaryLanguageGroups
import com.wasimaster.wmkeyboard.core.settings.LEARNED_CORRECTIONS_FILE
import com.wasimaster.wmkeyboard.core.settings.SettingsRepository
import com.wasimaster.wmkeyboard.core.settings.sortDictionaryWords
import com.wasimaster.wmkeyboard.core.dictionaries.DictionaryCapitals
import com.wasimaster.wmkeyboard.core.dictionaries.DictionaryStore
import com.wasimaster.wmkeyboard.core.directboot.DirectBoot
import com.wasimaster.wmkeyboard.core.layout.AssetLayouts
import com.wasimaster.wmkeyboard.core.layout.BuiltInLayouts
import com.wasimaster.wmkeyboard.core.prediction.BlacklistFile
import com.wasimaster.wmkeyboard.core.prediction.BlacklistPatterns
import com.wasimaster.wmkeyboard.core.prediction.CorrectionMemory
import com.wasimaster.wmkeyboard.core.prediction.CorrectionStats
import com.wasimaster.wmkeyboard.core.prediction.UndoMemory
import com.wasimaster.wmkeyboard.core.input.composer.ConversionWordLists
import com.wasimaster.wmkeyboard.core.prediction.CustomDictionaries
import com.wasimaster.wmkeyboard.core.prediction.LearnedStores
import com.wasimaster.wmkeyboard.core.prediction.MappedTrie
import com.wasimaster.wmkeyboard.core.prediction.WordSource
import com.wasimaster.wmkeyboard.core.prediction.PendingLearn
import com.wasimaster.wmkeyboard.core.prediction.SystemUserDictionary
import com.wasimaster.wmkeyboard.core.prediction.WordKey
import com.wasimaster.wmkeyboard.core.prediction.UserLexicon
import com.wasimaster.wmkeyboard.core.prediction.WordRanks
import kotlinx.coroutines.launch
import com.wasimaster.wmkeyboard.core.ui.ScrollRailBox
import com.wasimaster.wmkeyboard.core.ui.rememberScrollRailState
import androidx.compose.foundation.lazy.rememberLazyListState

// ---- personal dictionary ----

/**
 * Word count past which the personal dictionary grows a search field. Below
 * it the list is short enough to scan, and a search box would be furniture.
 */
private const val DICTIONARY_SEARCH_THRESHOLD = 12
/** Rows the word lists draw per page; the next page is a tap away. */
private const val WORD_LIST_PAGE = 100

/**
 * Rows a search draws first. Every result is a new list, composed in one go on
 * the thread the keyboard types on, and more than a screenful of it is not
 * looked at before the next letter narrows it.
 */
private const val WORD_SEARCH_PAGE = 25

/** How long the typing rests before a word list is searched again. */
private const val WORD_SEARCH_REST_MS = 200L
/** The "Show N more" row at the foot of a paged word list. */
/**
 * The shortcuts given to personal-dictionary words (#1343), by the word they
 * offer: the snippets in [com.wasimaster.wmkeyboard.core.snippets.DictionaryShortcuts]'s
 * folder, keyed in lower case. Empty when there is none, or the snippets
 * cannot be read.
 */
private fun dictionaryShortcuts(context: android.content.Context): Map<String, List<String>> = runCatching {
    val store = com.wasimaster.wmkeyboard.core.snippets.SnippetStore(
        java.io.File(context.filesDir, "snippets/snippets.json"),
    )
    val folder = store.folders()
        .firstOrNull { it.name == com.wasimaster.wmkeyboard.core.snippets.DictionaryShortcuts.FOLDER_NAME }
        ?: return@runCatching emptyMap()
    store.items()
        .filter { it.folderId == folder.id && !it.trigger.isNullOrBlank() }
        .groupBy({ it.text.trim().lowercase() }, { it.trigger.orEmpty() })
}.getOrDefault(emptyMap())

/**
 * The shortcuts in Android's own personal dictionary (#1706), as shortcut to
 * word sorted by shortcut, leaving out any that only repeat one of [own] (the
 * app's shortcuts, by word). Empty when Android will not share the list, which
 * it does only while this is the keyboard in use.
 */
private fun androidDictionaryShortcuts(
    context: android.content.Context,
    own: Map<String, List<String>>,
): List<Pair<String, String>> {
    if (!SystemUserDictionary.available(context)) return emptyList()
    return SystemUserDictionary.shortcuts(context).entries
        .filterNot { (cut, word) -> own[word.trim().lowercase()].orEmpty().any { it.equals(cut, ignoreCase = true) } }
        .map { it.key to it.value }
        .sortedBy { it.first }
}

/** Android's own personal dictionary screen, where its rows are edited. */
private fun openAndroidDictionary(context: android.content.Context) {
    runCatching {
        context.startActivity(
            android.content.Intent(android.provider.Settings.ACTION_USER_DICTIONARY_SETTINGS)
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }.onFailure {
        Toast.makeText(context, R.string.backup_android_dictionary_missing, Toast.LENGTH_SHORT).show()
    }
}

/** Removes the shortcuts that offered [words], deleted from the personal dictionary. */
private fun dropDictionaryShortcuts(context: android.content.Context, words: Set<String>) {
    runCatching {
        val store = com.wasimaster.wmkeyboard.core.snippets.SnippetStore(
            java.io.File(context.filesDir, "snippets/snippets.json"),
        )
        if (com.wasimaster.wmkeyboard.core.snippets.DictionaryShortcuts.removeFor(store, words) > 0) store.save()
    }
}

/** Points the shortcuts that offered [from] at [to], its new spelling. */
private fun respellDictionaryShortcuts(context: android.content.Context, from: String, to: String) {
    runCatching {
        val store = com.wasimaster.wmkeyboard.core.snippets.SnippetStore(
            java.io.File(context.filesDir, "snippets/snippets.json"),
        )
        if (com.wasimaster.wmkeyboard.core.snippets.DictionaryShortcuts.respell(store, from, to) > 0) store.save()
    }
}

@Composable
private fun ShowMoreWordsRow(remaining: Int, onClick: () -> Unit) {
    WmRow(
        title = pluralStringResource(R.plurals.backup_word_list_show_more, remaining, remaining),
        icon = Icons.Outlined.ExpandMore,
        onClick = onClick,
    )
}
/**
 * The learned-words file, edited directly from the settings app. Every
 * change bumps the DataStore lexicon version so the IME (which holds its
 * own in-memory copy) reloads from disk instead of clobbering the edit.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DictionarySettings(repository: SettingsRepository, settings: LiveSettings) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val file = remember { java.io.File(context.filesDir, "learning/user_lexicon.json") }
    // UserLexicon's constructor reads and JSON-parses the whole learned-words
    // file, so it (and every save) runs on Dispatchers.IO, never in composition
    // or on a click handler. The list draws empty for a moment then fills in.
    var lexicon by remember { mutableStateOf<UserLexicon?>(null) }
    var words by remember { mutableStateOf<List<Pair<String, Int>>>(emptyList()) }
    // Words whose capitals are pinned (#100), by the spelling the row shows.
    var pinned by remember { mutableStateOf<Set<String>>(emptySet()) }
    // Words the user added themselves (#164), the same way.
    var added by remember { mutableStateOf<Set<String>>(emptySet()) }
    // When each word joined the dictionary (#194), for the date-added order.
    var born by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
    // The language each word is filed under (#930); a word missing from it
    // belongs to every language.
    var langs by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    // The rank adjustments made from the keyboard's word card (#99): its own
    // file, read the same way, listed under the words so they can be undone.
    val ranksFile = remember { java.io.File(context.filesDir, "learning/word_ranks.json") }
    var ranks by remember { mutableStateOf<WordRanks?>(null) }
    var rankEntries by remember { mutableStateOf<List<Pair<String, Int>>>(emptyList()) }
    var editingRank by remember { mutableStateOf<Pair<String, Int>?>(null) }
    var showAdd by remember { mutableStateOf(false) }
    var showTidy by remember { mutableStateOf(false) }
    // Words a word list already holds (#981), worked out off the main thread
    // whenever the words or the lists the keyboard reads change.
    var listed by remember { mutableStateOf<List<String>>(emptyList()) }
    // The capitals the lists give the words kept in small letters: what the
    // keyboard writes for them, so it is what their rows say.
    var listedAs by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var showTrimListed by remember { mutableStateOf(false) }
    // Picking words to delete together (#1134): the list as searched and
    // filtered below, ticked one by one or all at once.
    var showPick by remember { mutableStateOf(false) }
    // The same list ticked to file under another language instead (Telegram:
    // German and English words learned under the language that happened to
    // be on), and the words on their way there, one from a row's swipe or
    // every ticked one.
    var showPickMove by remember { mutableStateOf(false) }
    var moving by remember { mutableStateOf<List<String>?>(null) }
    // The row being edited (#47): its spelling and weight, as they are now.
    var editing by remember { mutableStateOf<Pair<String, Int>?>(null) }
    var androidPicker by remember { mutableStateOf<AndroidWordPicker?>(null) }
    // A Gboard dictionary picked from the row below, shown in the same import
    // dialog a file manager opens. Bumping [loads] re-reads the words after it,
    // so the list shows what came in and a later edit here does not save the
    // copy from before over it.
    var gboardFile by remember { mutableStateOf<android.net.Uri?>(null) }
    var loads by remember { mutableIntStateOf(0) }
    val gboardLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        gboardFile = uri
    }
    // Export to a .txt (gap list item 32): which words, picked in a dialog
    // first; [DictionaryExportScope] says which, and the launcher writes them.
    var exportPicking by remember { mutableStateOf(false) }
    var exportScope by remember { mutableStateOf<DictionaryExportScope?>(null) }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        val which = exportScope
        exportScope = null
        val lex = lexicon
        if (uri == null || which == null || lex == null) return@rememberLauncherForActivityResult
        scope.launch {
            val written = withContext(Dispatchers.IO) {
                runCatching {
                    val body = dictionaryExportText(lex, which)
                    context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(body.second.toByteArray()) }
                        ?: error("no stream")
                    body.first
                }.getOrNull()
            }
            val message = if (written == null) {
                context.getString(R.string.backup_dictionary_export_failed)
            } else {
                context.resources.safeQuantityString(R.plurals.backup_dictionary_export_done, written, written)
            }
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }

    fun pinnedIn(lex: UserLexicon, all: List<Pair<String, Int>>): Set<String> =
        all.mapNotNullTo(HashSet()) { (word, _) -> word.takeIf { lex.isCasePinned(it) } }
    fun addedIn(lex: UserLexicon, all: List<Pair<String, Int>>): Set<String> =
        all.mapNotNullTo(HashSet()) { (word, _) -> word.takeIf { lex.isAddedByHand(it) } }
    fun bornIn(lex: UserLexicon, all: List<Pair<String, Int>>): Map<String, Long> =
        all.mapNotNull { (word, _) -> lex.addedGeneration(word)?.let { word to it } }.toMap()
    fun langsIn(lex: UserLexicon, all: List<Pair<String, Int>>): Map<String, String> =
        all.mapNotNull { (word, _) -> lex.languageOf(word)?.let { word to it } }.toMap()

    // The lists the rows read, worked out where the file was read: on a
    // dictionary of thousands of words each is a pass over all of them, and
    // four of those on the main thread were a long frame of their own.
    class Read(
        val all: List<Pair<String, Int>>,
        val pinned: Set<String>,
        val added: Set<String>,
        val born: Map<String, Long>,
        val langs: Map<String, String>,
    )
    fun readOf(lex: UserLexicon): Read {
        val all = lex.allWords()
        return Read(all, pinnedIn(lex, all), addedIn(lex, all), bornIn(lex, all), langsIn(lex, all))
    }
    fun show(read: Read) {
        words = read.all
        pinned = read.pinned
        added = read.added
        born = read.born
        langs = read.langs
    }

    // The copies above are only as new as the write they were read after
    // (#1359). The lock keeps a re-read from swapping them under an edit.
    val copies = remember { DictionaryCopies() }

    // Reads both files again if either was written since the last read. An
    // equal list is no change to the state, so nothing is drawn again for it.
    suspend fun catchUp() {
        // Taken before the read: a write that lands during it is read next.
        val writes = LearnedStores.words.value
        if (copies.readAt == writes) return
        val (lex, read) = withContext(Dispatchers.IO) { UserLexicon(file).let { it to readOf(it) } }
        show(read)
        lexicon = lex
        val adjustments = withContext(Dispatchers.IO) { WordRanks(ranksFile) }
        rankEntries = adjustments.all()
        ranks = adjustments
        copies.readAt = writes
    }

    // Only while the page is on screen: coming back to it catches up.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(loads, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            LearnedStores.words.collect { copies.lock.withLock { catchUp() } }
        }
    }

    // One edit of either file, on copies the keyboard has not written past: an
    // older one would save back a word the keyboard had just forgotten. Runs to
    // the end even if the page is left meanwhile, or the edit could be lost.
    fun edit(save: suspend () -> Unit) {
        if (lexicon == null) return
        scope.launch {
            withContext(NonCancellable) {
                copies.lock.withLock {
                    catchUp()
                    val before = LearnedStores.words.value
                    save()
                    // This page's own write needs no read. Two writes mean the
                    // keyboard's was one of them, and that one does.
                    val after = LearnedStores.words.value
                    if (after - before <= 1) copies.readAt = after
                }
                repository.bumpLexiconVersion()
            }
        }
    }

    fun editRanks(change: (WordRanks) -> Unit) = edit {
        val adjustments = ranks ?: return@edit
        withContext(Dispatchers.IO) {
            change(adjustments)
            adjustments.save()
        }
        rankEntries = adjustments.all()
    }

    fun resetRank(word: String) = editRanks { it.remove(word) }

    fun setRank(word: String, steps: Int) = editRanks { it.set(word, steps) }

    fun persist(mutate: (UserLexicon) -> Unit) {
        edit {
            val lex = lexicon ?: return@edit
            val read = withContext(Dispatchers.IO) {
                val before = lex.allWords().mapTo(HashSet()) { it.first }
                mutate(lex)
                lex.save()
                // A word deleted here must not walk back in on the sightings
                // it had already collected: the waiting room is its own file,
                // so it is told separately (#48).
                val gone = before - lex.allWords().mapTo(HashSet()) { it.first }
                if (gone.isNotEmpty()) {
                    PendingLearn(java.io.File(context.filesDir, "learning/pending_learn.json")).apply {
                        for (word in gone) forget(word)
                        save()
                    }
                    // And its shortcut, which lived on as a snippet offering
                    // a word that was no longer there (Telegram 15231).
                    dropDictionaryShortcuts(context, gone)
                }
                readOf(lex)
            }
            show(read)
        }
    }

    // Import from and export to Android's personal dictionary (#174): the
    // words missing on the other side, offered as a checklist first. Android
    // splits nothing, so a multi-word row ("on my way") offers its parts, the
    // way the keyboard already reads it.
    fun openAndroidPicker(export: Boolean) {
        val lex = lexicon ?: return
        scope.launch {
            val offered = withContext(Dispatchers.IO) {
                if (!SystemUserDictionary.available(context)) return@withContext null
                val android = SystemUserDictionary.spellings(context)
                    .flatMap { it.split(WHITESPACE_RUN) }
                    .map { it.trim() }
                    .filter { it.length >= 2 }
                if (export) {
                    val theirs = android.mapTo(HashSet()) { WordKey.of(it) }
                    lex.allWords().sortedByDescending { it.second }.map { it.first }.filter { WordKey.of(it) !in theirs }
                } else {
                    val mine = lex.allWords().mapTo(HashSet()) { WordKey.of(it.first) }
                    android.filter { WordKey.of(it) !in mine }.distinctBy { WordKey.of(it) }
                }
            }
            androidPicker = AndroidWordPicker(export, offered)
        }
    }

    // Words seen exactly once. Older versions learned every word the first time
    // it was committed, so for anyone upgrading this is where the swipe
    // misfires and mistyped words are — the clean-out the dictionary needed and
    // had no way to do short of deleting entries one at a time.
    // Words the user added by hand are never in here (#164). They start at a
    // weight of one, so the count cannot tell them apart: they are left out by
    // name, which is what the dialog promises.
    val seenOnce = remember(words, added) {
        words.filter { it.second <= 1 && it.first !in added }.map { it.first }
    }
    val enabledLanguages = settings.watch { it.enabledLanguages }
    val importedOnly = settings.watch { it.suggestionStrip.importedOnlyLangs }
    val listCapitals = settings.watch { it.correction.dictionaryCapitals }
    LaunchedEffect(words, langs, pinned, enabledLanguages, importedOnly, listCapitals) {
        val ids = enabledLanguages.map { it.id }
        val candidates = words.map { it.first }
        val held = withContext(Dispatchers.IO) {
            wordsTheListsHold(context, candidates, langs, ids, pinned, listCapitals) {
                // A language set to its lists with none to read keeps its own (#28).
                !CustomDictionaries.readsImportedOnly(context.filesDir, it, importedOnly)
            }
        }
        listed = held.keys.toList()
        listedAs = held.filter { (word, written) -> word != written && word !in pinned }
    }
    RegisterAddFab(stringResource(R.string.backup_add_word_action)) { showAdd = true }
    FlowRow(
        modifier = Modifier.padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (seenOnce.isNotEmpty()) {
            OutlinedButton(onClick = { showTidy = true }) {
                Text(stringResource(R.string.backup_tidy_words_action))
            }
        }
        if (listed.isNotEmpty()) {
            OutlinedButton(onClick = { showTrimListed = true }) {
                Text(stringResource(R.string.backup_trim_listed_action))
            }
        }
        if (words.size > 1) {
            OutlinedButton(onClick = { showPick = true }) {
                Text(stringResource(R.string.backup_pick_words_action))
            }
            OutlinedButton(onClick = { showPickMove = true }) {
                Text(stringResource(R.string.backup_move_words_action))
            }
        }
    }
    Spacer(Modifier.height(12.dp))
    SettingsGroup {
        item(level = SettingLevel.STANDARD) {
            WmRow(
                title = stringResource(R.string.backup_android_import_title),
                subtitle = stringResource(R.string.backup_android_import_subtitle),
                icon = Icons.Outlined.Download,
                onClick = { openAndroidPicker(export = false) },
            )
        }
        item(level = SettingLevel.STANDARD) {
            WmRow(
                title = stringResource(R.string.backup_android_export_title),
                subtitle = stringResource(R.string.backup_android_export_subtitle),
                icon = Icons.Outlined.Upload,
                onClick = { openAndroidPicker(export = true) },
            )
        }
        item(level = SettingLevel.STANDARD) {
            WmRow(
                title = stringResource(R.string.backup_gboard_import_title),
                subtitle = stringResource(R.string.backup_gboard_import_subtitle),
                icon = Icons.Outlined.Download,
                onClick = { gboardLauncher.launch(arrayOf("application/zip", "text/plain", "application/octet-stream")) },
            )
        }
        item(level = SettingLevel.STANDARD) {
            WmRow(
                title = stringResource(R.string.backup_dictionary_export_title),
                subtitle = stringResource(R.string.backup_dictionary_export_subtitle),
                icon = Icons.Outlined.Upload,
                onClick = {
                    if (words.isEmpty()) {
                        Toast.makeText(context, R.string.backup_dictionary_export_empty, Toast.LENGTH_SHORT).show()
                    } else {
                        exportPicking = true
                    }
                },
            )
        }
    }
    Spacer(Modifier.height(12.dp))
    // The lexicon holds up to 10,000 words and used to render as one flat
    // count-sorted list, which made finding a single word to delete a scroll
    // through everything the keyboard has ever learned.
    val box = rememberWordListSearch()
    val search = box.settled
    // The shortcuts given to words (#1343), which live in the snippets'
    // "Personal dictionary" folder: read back here so a word can be found by
    // its shortcut, and the words that have one listed on their own. Read
    // again whenever the words change, which an add with a shortcut does.
    val shortcuts by produceState(emptyMap<String, List<String>>(), words) {
        value = withContext(Dispatchers.IO) { dictionaryShortcuts(context) }
    }
    // And the ones kept in Android's own personal dictionary (#1706), which
    // the keyboard offers too (Expand Android dictionary shortcuts) but which
    // are not words of this list: counted on the chip and listed under it, so
    // the number is every shortcut the strip knows, and Android's screen,
    // which has no search, is not the only place to find one. Read again
    // each time the page comes back, as an edit there is made off this page.
    var androidShortcuts by remember { mutableStateOf(emptyList<Pair<String, String>>()) }
    LaunchedEffect(lifecycle, shortcuts) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            androidShortcuts = withContext(Dispatchers.IO) { androidDictionaryShortcuts(context, shortcuts) }
        }
    }
    var onlyShortcuts by remember { mutableStateOf(false) }
    if (words.size > DICTIONARY_SEARCH_THRESHOLD || box.typed || shortcuts.isNotEmpty() || androidShortcuts.isNotEmpty()) {
        WordSearchField(box)
    }
    // The list's order (#194): a key, and under it a button that names the
    // direction and reverses it. The direction is not a second press on the
    // key, so the current order is always written out on the screen.
    val sort = settings.watch { it.appUi.dictionarySort }
    if (words.size > 1) {
        ChoiceControl(
            options = listOf(
                DictionarySortKey.WEIGHT to stringResource(R.string.backup_dictionary_sort_weight),
                DictionarySortKey.NAME to stringResource(R.string.backup_dictionary_sort_name),
                DictionarySortKey.ADDED to stringResource(R.string.backup_dictionary_sort_added),
            ),
            selected = sort.key,
            label = stringResource(R.string.backup_dictionary_sort_label),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            onChange = { key -> scope.launch { repository.setDictionarySort(DictionarySort.of(key)) } },
        )
        TextButton(
            onClick = { scope.launch { repository.setDictionarySort(sort.reversed()) } },
            modifier = Modifier.padding(horizontal = 8.dp),
        ) {
            Icon(
                Icons.Outlined.SwapVert,
                contentDescription = stringResource(R.string.backup_dictionary_sort_reverse),
            )
            Spacer(Modifier.width(8.dp))
            Text(stringResource(sortDirectionLabel(sort)))
        }
    }
    // By language (#930): a chip per language the words are filed under, and
    // one for the words that belong to every language. Shown once there is
    // more than one group to choose between.
    val groups = remember(words, langs, enabledLanguages) {
        dictionaryLanguageGroups(words.map { it.first }, langs, enabledLanguages.map { it.id })
    }
    var filter by remember { mutableStateOf<LanguageFilter?>(null) }
    // A group that emptied (its last word moved or went) lets go of the filter.
    LaunchedEffect(groups) {
        if (filter != null && groups.none { it.languageId == filter?.languageId }) filter = null
    }
    val withShortcut = remember(words, shortcuts, androidShortcuts) {
        words.count { shortcuts.containsKey(it.first.lowercase()) } + androidShortcuts.size
    }
    if (onlyShortcuts && withShortcut == 0) onlyShortcuts = false
    if (groups.size > 1 || withShortcut > 0) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        ) {
            FilterChip(
                selected = filter == null && !onlyShortcuts,
                onClick = { filter = null; onlyShortcuts = false },
                label = { Text(stringResource(R.string.backup_dictionary_filter_everything)) },
            )
            if (withShortcut > 0) {
                FilterChip(
                    selected = onlyShortcuts,
                    onClick = { onlyShortcuts = !onlyShortcuts },
                    label = { Text(stringResource(R.string.backup_dictionary_filter_shortcuts, withShortcut)) },
                )
            }
            for (group in groups.takeIf { it.size > 1 }.orEmpty()) {
                FilterChip(
                    selected = filter == LanguageFilter(group.languageId),
                    onClick = { filter = LanguageFilter(group.languageId) },
                    label = {
                        Text(
                            stringResource(
                                R.string.backup_dictionary_language_chip,
                                dictionaryLanguageName(group.languageId),
                                group.count,
                            ),
                        )
                    },
                )
            }
        }
    }
    // Sorted off the main thread: a collation key per word, which on a full
    // dictionary was tens of milliseconds of the frame the list arrived in.
    // The previous order stands for the frame or two this takes.
    // Held with the list it was sorted from, so "no matches" is said only
    // once the words on screen have actually been sorted.
    var sortedFrom by remember { mutableStateOf<Pair<List<Pair<String, Int>>, List<Pair<String, Int>>>?>(null) }
    LaunchedEffect(words, born, sort) {
        val list = words
        sortedFrom = list to withContext(Dispatchers.Default) { sortDictionaryWords(list, sort, born) }
    }
    val sorted = sortedFrom?.second.orEmpty()
    // Searched and filtered off the main thread for the same reason, and
    // another: the keyboard types on it too, so the pass over every word was
    // a stall in the typing that asked for it (#1595). What was found stays up
    // while the next search runs.
    val asked = remember(sorted, search, filter, langs, shortcuts, onlyShortcuts) { Any() }
    var found by remember { mutableStateOf<FoundWords?>(null) }
    LaunchedEffect(asked) {
        val language = filter
        val matches = withContext(Dispatchers.Default) {
            findDictionaryWords(sorted, search, language, langs, shortcuts, onlyShortcuts)
        }
        found = FoundWords(asked, Triple(search, sort, language), matches)
    }
    val shown = found?.words.orEmpty()
    // Android's shortcuts, under the chip and the search box like the words
    // above them; a language chip is about this list's words alone.
    val androidShown = remember(androidShortcuts, onlyShortcuts, filter, search) {
        if (!onlyShortcuts || filter != null) {
            emptyList()
        } else {
            androidShortcuts.filter { (cut, word) -> search.matches(cut) || search.matches(word) }
        }
    }
    if (words.isEmpty() && androidShown.isEmpty()) {
        CaptionText(stringResource(R.string.backup_dictionary_empty))
    } else if (shown.isEmpty() && androidShown.isEmpty() && sortedFrom?.first === words && found?.asked === asked) {
        CaptionText(stringResource(R.string.backup_dictionary_no_matches, search.query))
    }
    // Drawn in pages. The screen is not a lazy list (see WmScreen), so every
    // row here is composed at once, and a dictionary of thousands of words
    // ran the app out of memory on the way in (#75). Keyed on the search and
    // not on the list: a new search starts over at page one, but deleting or
    // respelling a word must not fold everything the user had expanded (#85).
    var visible by remember(found?.view) { mutableIntStateOf(found?.view?.first?.firstPage ?: WORD_LIST_PAGE) }
    SettingsGroup {
        for ((word, count) in shown.take(visible)) {
            // Keyed on the spelling, so a word deleted or added opens and
            // closes in place rather than every row under it jumping.
            item(key = word) {
                // Every row carries its count (#165); a word the user added
                // says so in front of it rather than instead of it.
                val seen = pluralStringResource(R.plurals.backup_dictionary_seen_count, count, count)
                val standing = if (word in added) {
                    stringResource(R.string.backup_dictionary_added_subtitle, seen)
                } else {
                    seen
                }
                val pinnedOrNot = if (word in pinned) {
                    stringResource(R.string.backup_dictionary_pinned_subtitle, standing)
                } else {
                    standing
                }
                val kept = shortcuts[word.lowercase()]?.let {
                    stringResource(R.string.backup_dictionary_shortcut_subtitle, pinnedOrNot, it.joinToString(", "))
                } ?: pinnedOrNot
                WmRow(
                    title = listedAs[word] ?: word,
                    // The language leads (#930), so a list mixing them reads
                    // which is which at a glance.
                    subtitle = stringResource(
                        R.string.backup_dictionary_language_subtitle,
                        dictionaryLanguageName(langs[word]),
                        kept,
                    ),
                    // Moving it to a language is also in the dialog a tap opens.
                    swipeActions = listOf(
                        SwipeAction(
                            Icons.Outlined.Language,
                            stringResource(R.string.backup_move_word_desc, word),
                        ) { moving = listOf(word) },
                        deleteSwipeAction(stringResource(R.string.backup_delete_word_desc, word)) {
                            persist { it.forget(word) }
                        },
                    ),
                    trailing = {
                        IconButton(onClick = { persist { it.forget(word) } }) {
                            Icon(
                                Icons.Outlined.Delete,
                                contentDescription = stringResource(R.string.backup_delete_word_desc, word),
                            )
                        }
                    },
                    onClick = { editing = word to count },
                )
            }
        }
        if (shown.size > visible) {
            item { ShowMoreWordsRow(shown.size - visible) { visible += WORD_LIST_PAGE } }
        }
    }
    val androidExpands = settings.watch { it.suggestionStrip.expandUserDictShortcuts }
    if (androidShown.isNotEmpty()) {
        Spacer(Modifier.height(12.dp))
        SettingsGroup(title = stringResource(R.string.backup_android_shortcuts_title)) {
            for ((cut, word) in androidShown) {
                item(key = "android:$cut") {
                    WmRow(
                        title = word,
                        subtitle = stringResource(R.string.backup_android_shortcut_subtitle, cut),
                        // Changed or deleted where it is kept, on Android's
                        // own personal dictionary screen.
                        onClick = { openAndroidDictionary(context) },
                    )
                }
            }
        }
        if (!androidExpands) CaptionText(stringResource(R.string.backup_android_shortcuts_off))
    }

    editing?.let { (word, count) ->
        // As they were when the dialog opened: the dialog starts its switch and
        // its language over when these change, and the list can now change
        // under it.
        val language = remember(word, count) { langs[word] }
        val keptCase = remember(word, count) { word in pinned }
        EditWordDialog(
            word = word,
            weight = count,
            pinned = keptCase,
            language = language,
            languages = languageChoices(enabledLanguages.map { it.id }, language),
            onDismiss = { editing = null },
            onConfirm = { newWord, newWeight, keepCase, newLanguage ->
                persist { lex ->
                    // Respell first, so the weight lands on the word that is
                    // left. A respelling that merges into an existing word
                    // ends at the typed weight rather than the sum, which is
                    // the number the dialog showed as the outcome.
                    val target = if (lex.rename(word, newWord)) newWord else word
                    // Its shortcut follows the new spelling (Telegram 15231).
                    if (target != word) respellDictionaryShortcuts(context, word, target)
                    lex.setCount(target, newWeight)
                    // Last: a respelling pins on its own, and the switch is
                    // the user's final word on that (#100).
                    lex.pinCase(target, keepCase)
                    // Only a language the user changed is pinned (#930); an
                    // untouched one keeps following where the word is typed.
                    if (newLanguage != language) lex.setLanguage(target, newLanguage)
                }
                editing = null
            },
        )
    }

    // Rank adjustments (#99) live under the words: few, and each set or undone
    // on its own row.
    if (rankEntries.isNotEmpty()) {
        SettingsGroup(title = stringResource(R.string.backup_rank_adjustments_title), level = SettingLevel.ADVANCED) {
            for ((word, steps) in rankEntries) {
                item(key = word) {
                    WmRow(
                        title = word,
                        subtitle = stringResource(
                            if (steps > 0) {
                                R.string.backup_rank_adjustment_up_subtitle
                            } else {
                                R.string.backup_rank_adjustment_down_subtitle
                            },
                            kotlin.math.abs(steps),
                        ),
                        trailing = {
                            IconButton(onClick = { resetRank(word) }) {
                                Icon(
                                    Icons.Outlined.Close,
                                    contentDescription = stringResource(R.string.backup_rank_reset_desc, word),
                                )
                            }
                        },
                        onClick = { editingRank = word to steps },
                    )
                }
            }
        }
    }

    editingRank?.let { (word, steps) ->
        CountDialog(
            title = stringResource(R.string.backup_rank_edit_title, word),
            label = stringResource(R.string.backup_rank_edit_label),
            value = steps,
            range = WordRanks.MIN_STEPS..WordRanks.MAX_STEPS,
            onDismiss = { editingRank = null },
            onConfirm = { newSteps ->
                setRank(word, newSteps)
                editingRank = null
            },
        )
    }

    if (showAdd) {
        var input by remember { mutableStateOf("") }
        var shortcut by remember { mutableStateOf("") }
        // Every language unless the user picks one (#930), as before.
        var language by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text(stringResource(R.string.backup_add_word_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        label = { Text(stringResource(R.string.backup_word_field_label)) },
                        singleLine = true,
                    )
                    // Optional, as in Android's own dictionary (#931): typing
                    // it offers the word, for a word hard to type or glide.
                    OutlinedTextField(
                        value = shortcut,
                        onValueChange = { shortcut = it.replace("\n", "") },
                        label = { Text(stringResource(R.string.backup_word_shortcut_label)) },
                        supportingText = { Text(stringResource(R.string.backup_word_shortcut_hint)) },
                        singleLine = true,
                    )
                    WordLanguagePicker(
                        selected = language,
                        languages = languageChoices(enabledLanguages.map { it.id }, null),
                        onSelect = { language = it },
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = input.isNotBlank(),
                    onClick = {
                        val word = input.trim()
                        val chosen = language
                        persist { lex ->
                            lex.addWord(word)
                            if (chosen != null) lex.setLanguage(word, chosen)
                        }
                        if (shortcut.isNotBlank()) {
                            val typed = shortcut
                            scope.launch(Dispatchers.IO) {
                                val store = com.wasimaster.wmkeyboard.core.snippets.SnippetStore(
                                    java.io.File(context.filesDir, "snippets/snippets.json"),
                                )
                                if (com.wasimaster.wmkeyboard.core.snippets.DictionaryShortcuts.add(store, typed, word) != null) {
                                    store.save()
                                }
                            }
                        }
                        showAdd = false
                    },
                ) { Text(stringResource(CommonR.string.common_add)) }
            },
            dismissButton = {
                TextButton(onClick = { showAdd = false }) {
                    Text(stringResource(CommonR.string.common_cancel))
                }
            },
        )
    }

    androidPicker?.let { picker ->
        AndroidWordPickerDialog(
            picker = picker,
            onDismiss = { androidPicker = null },
            onConfirm = { chosen ->
                androidPicker = null
                if (picker.export) {
                    scope.launch {
                        val written = withContext(Dispatchers.IO) {
                            SystemUserDictionary.addAll(context, chosen) { word ->
                                lexicon?.languageOf(word)?.let { LanguageRegistry.byId(it).localeTag }
                            }
                        }
                        Toast.makeText(
                            context,
                            context.resources.safeQuantityString(R.plurals.backup_android_exported_toast, written, written),
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                } else {
                    // A capital the user wrote into Android's list is kept (#44).
                    persist { lex -> for (word in chosen) lex.addWord(word, caseEvidence = word != word.lowercase()) }
                }
            },
        )
    }

    if (exportPicking) {
        DictionaryExportDialog(
            words = words,
            langs = langs,
            enabled = enabledLanguages.map { it.id },
            onDismiss = { exportPicking = false },
            onPick = { picked ->
                exportPicking = false
                exportScope = picked
                exportLauncher.launch(
                    when (picked) {
                        DictionaryExportScope.Everything -> "dictionary.txt"
                        DictionaryExportScope.NoLanguage -> "dictionary-all-languages.txt"
                        is DictionaryExportScope.Language -> "dictionary-${picked.id}.txt"
                    },
                )
            },
        )
    }

    gboardFile?.let { uri ->
        ImportFileDialog(
            repository = repository,
            uri = uri,
            onClose = {
                gboardFile = null
                copies.readAt = null
                loads++
            },
        )
    }

    if (showTidy) {
        AlertDialog(
            onDismissRequest = { showTidy = false },
            title = { Text(stringResource(R.string.backup_tidy_words_title)) },
            text = {
                Text(
                    pluralStringResource(
                        R.plurals.backup_tidy_words_body,
                        seenOnce.size,
                        seenOnce.size,
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        persist { it.forgetAll(seenOnce) }
                        showTidy = false
                    },
                ) { Text(stringResource(CommonR.string.common_remove)) }
            },
            dismissButton = {
                TextButton(onClick = { showTidy = false }) {
                    Text(stringResource(CommonR.string.common_cancel))
                }
            },
        )
    }

    if (showPick) {
        PickWordsDialog(
            words = shown.map { it.first },
            listed = listed.toSet(),
            onDismiss = { showPick = false },
        ) { victims ->
            persist { it.forgetAll(victims) }
            showPick = false
        }
    }

    if (showPickMove) {
        PickWordsDialog(
            words = shown.map { it.first },
            listed = listed.toSet(),
            move = true,
            onDismiss = { showPickMove = false },
        ) { picked ->
            showPickMove = false
            moving = picked
        }
    }

    moving?.let { picked ->
        // The language they share, so the dialog can mark it; none when
        // they are filed apart.
        val current = remember(picked) { picked.map { langs[it] }.distinct().singleOrNull() }
        MoveToLanguageDialog(
            words = picked,
            current = current,
            languages = languageChoices(enabledLanguages.map { it.id }, current),
            onDismiss = { moving = null },
        ) { language ->
            moving = null
            // Filed by hand, so the choice is pinned: typing a word under
            // another language later does not move it back (#930). The
            // count, capitals and shortcut stay as they were.
            persist { lex -> for (word in picked) lex.setLanguage(word, language) }
        }
    }

    if (showTrimListed) {
        AlertDialog(
            onDismissRequest = { showTrimListed = false },
            title = { Text(stringResource(R.string.backup_trim_listed_title)) },
            text = {
                Text(
                    pluralStringResource(
                        R.plurals.backup_trim_listed_body,
                        listed.size,
                        listed.size,
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val victims = listed
                        persist { it.forgetAll(victims) }
                        showTrimListed = false
                    },
                ) { Text(stringResource(CommonR.string.common_remove)) }
            },
            dismissButton = {
                TextButton(onClick = { showTrimListed = false }) {
                    Text(stringResource(CommonR.string.common_cancel))
                }
            },
        )
    }
}

/**
 * How new the personal dictionary page's copies are: [readAt] is the count of
 * [LearnedStores.words] they were read at, null before the first read. The
 * copies and [readAt] change only under [lock], apart from a null that asks for
 * a read whatever the count says.
 */
private class DictionaryCopies {
    val lock = Mutex()
    var readAt: Int? = null
}

/**
 * The words a search of the personal dictionary shows. [asked] is the question
 * they answer, so "no matches" is only said about the one on screen, and
 * [view] is the part of it that starts the list over at its first page.
 */
private class FoundWords(
    val asked: Any,
    val view: Triple<WordSearch, DictionarySort, LanguageFilter?>,
    val words: List<Pair<String, Int>>,
)

/** [sorted] as the search box and the chips narrow it. A pass over every word: not for the main thread. */
private fun findDictionaryWords(
    sorted: List<Pair<String, Int>>,
    search: WordSearch,
    language: LanguageFilter?,
    langs: Map<String, String>,
    shortcuts: Map<String, List<String>>,
    onlyShortcuts: Boolean,
): List<Pair<String, Int>> {
    val inLanguage = if (language == null) sorted else sorted.filter { langs[it.first] == language.languageId }
    val inShortcuts = if (onlyShortcuts) inLanguage.filter { shortcuts.containsKey(it.first.lowercase()) } else inLanguage
    if (search.empty) return inShortcuts
    // A search finds a word by its shortcut too (#1343).
    return inShortcuts.filter { (word, _) ->
        search.matches(word) ||
            (shortcuts.isNotEmpty() && shortcuts[word.lowercase()].orEmpty().any { search.matches(it) })
    }
}

/**
 * The [words] a word list already holds (#981), so the personal dictionary's
 * copy adds nothing but its count: the downloaded or bundled list of the
 * word's language, or one of its imported lists. A word filed under no
 * language counts when any of [enabled]'s lists hold it. A language that reads
 * its imported lists alone ([shipped] false) is asked about those only, the
 * way the keyboard reads it, so nothing is removed that the keyboard would
 * then not know.
 *
 * A word in [pinned] goes only where a list writes it the same way (#1042):
 * "DNA" where the list says DNA gives nothing up with the copy. [listCapitals]
 * is the setting that lets a list give a word its capitals, and imported lists
 * keep none, so with the setting off or only an imported list holding it, a
 * pinned capital stays.
 *
 * Each with how the list writes it: "Haus" for a "haus" with no capital of
 * its own.
 */
private fun wordsTheListsHold(
    context: android.content.Context,
    words: List<String>,
    langs: Map<String, String>,
    enabled: List<String>,
    pinned: Set<String>,
    listCapitals: Boolean,
    shipped: (String) -> Boolean,
): Map<String, String> {
    if (words.isEmpty()) return emptyMap()
    val filesDir = context.filesDir
    val bundled = DictionaryStore.bundledLanguageIds(context)
    val device = DirectBoot.deviceContext(context)
    val sources = HashMap<String, List<WordSource>>()
    fun sourcesOf(langId: String): List<WordSource> = sources.getOrPut(langId) {
        buildList {
            // Lists too big to build are left out, which only keeps more
            // words (#693). Loaded first: what came of them is part of
            // whether the language's own list is read (#1630). A converting
            // language's are not word lists at all, here or in the keyboard.
            if (ConversionWordLists.readingFor(langId) == null) {
                runCatching { CustomDictionaries.trie(filesDir, langId) }.getOrNull()?.let(::add)
            }
            if (shipped(langId)) {
                val own = MappedTrie.open(DictionaryStore.downloadedFile(filesDir, langId))
                    ?: if (langId in bundled) {
                        DictionaryStore.ensureBundled(device, langId)?.let { MappedTrie.open(it) }
                    } else {
                        null
                    }
                own?.let(::add)
            }
        }
    }
    val capitals = HashMap<String, List<WordSource>>()
    fun capitalsOf(langId: String): List<WordSource> = capitals.getOrPut(langId) {
        buildList {
            MappedTrie.open(DictionaryStore.capitalsFile(filesDir, langId))?.let(::add)
            if (langId == "en") {
                runCatching {
                    context.assets.open("dictionaries/en_caps.txt").bufferedReader()
                        .useLines { DictionaryCapitals.ofSpellings(it) }
                }.getOrNull()?.let(::add)
            }
        }
    }
    // What the keyboard would write once the copy is gone: as listSpelling
    // reads it, the downloaded list's capital, then the bundled one's.
    fun writtenAs(langId: String, key: String): String =
        if (!listCapitals || !shipped(langId) || DictionaryCapitals.writtenLowerCase(langId, key)) {
            key
        } else {
            capitalsOf(langId).firstNotNullOfOrNull {
                DictionaryCapitals.spelling(it, key, com.wasimaster.wmkeyboard.core.prediction.TurkicCase.applies(langId))
            } ?: key
        }
    val held = LinkedHashMap<String, String>()
    for (word in words) {
        val key = WordKey.of(word)
        val ids = langs[word]?.let(::listOf) ?: enabled
        val id = ids.firstOrNull { id ->
            sourcesOf(id).any { it.contains(key) } && (word !in pinned || writtenAs(id, key) == word)
        } ?: continue
        // A capital of the user's own stands; small letters are only how a
        // word is kept until it has one.
        held[word] = if (word == key) writtenAs(id, key) else word
    }
    return held
}
/**
 * Words to delete together (#1134): [words] is the list as the screen shows
 * it, searched and filtered by language, nothing ticked to start with. Select
 * all, then untick the keepers, or tick a few. Only words no list has narrows
 * it to the words the keyboard knows only from here: the slips and misglides
 * it learned, mostly. The Delete button is the confirmation, and names how
 * many go. With [move] the ticked words go on to [MoveToLanguageDialog]
 * instead, to be filed under another language.
 */
@Composable
private fun PickWordsDialog(
    words: List<String>,
    listed: Set<String>,
    /** Pick words to move to a language rather than to delete. */
    move: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: (List<String>) -> Unit,
) {
    var onlyUnlisted by remember { mutableStateOf(false) }
    val offered = remember(words, listed, onlyUnlisted) {
        if (onlyUnlisted) words.filter { it !in listed } else words
    }
    var ticked by remember { mutableStateOf(emptySet<String>()) }
    val chosen = offered.filter { it in ticked }
    val list = rememberLazyListState()
    val rail = rememberScrollRailState(list)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(if (move) R.string.backup_move_words_title else R.string.backup_pick_words_title))
        },
        text = {
            Column {
                FilterChip(
                    selected = onlyUnlisted,
                    onClick = { onlyUnlisted = !onlyUnlisted },
                    label = { Text(stringResource(R.string.backup_pick_words_unlisted)) },
                )
                val allTicked = offered.isNotEmpty() && offered.all { it in ticked }
                TextButton(onClick = { ticked = if (allTicked) ticked - offered.toSet() else ticked + offered }) {
                    Text(
                        stringResource(
                            if (allTicked) R.string.backup_android_select_none_action else R.string.backup_android_select_all_action,
                        ),
                    )
                }
                ScrollRailBox(state = rail, modifier = Modifier.heightIn(max = 360.dp)) { rows ->
                    LazyColumn(state = list, modifier = rows) {
                        items(offered, key = { it }) { word ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { ticked = if (word in ticked) ticked - word else ticked + word },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(checked = word in ticked, onCheckedChange = null)
                                Spacer(Modifier.width(12.dp))
                                Text(word)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = chosen.isNotEmpty(), onClick = { onConfirm(chosen) }) {
                Text(
                    pluralStringResource(
                        if (move) R.plurals.backup_move_words_next else R.plurals.backup_pick_words_delete,
                        chosen.size,
                        chosen.size,
                    ),
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(CommonR.string.common_cancel)) }
        },
    )
}

/**
 * A word list's search (#1343): the text anywhere in the word, any case, or
 * with [regex] a regular expression, also any case, so `^i$` finds the one
 * lone "i" in a list of thousands. A pattern that does not parse matches
 * nothing, and [invalid] says so under the box.
 */
private class WordSearch(val query: String, val regex: Boolean) {
    private val needle = query.trim()
    private val lower = needle.lowercase()
    private val pattern: Regex? =
        if (regex && needle.isNotEmpty()) runCatching { Regex(needle, RegexOption.IGNORE_CASE) }.getOrNull() else null

    val empty: Boolean = needle.isEmpty()
    val invalid: Boolean = regex && needle.isNotEmpty() && pattern == null

    fun matches(text: String): Boolean = when {
        empty -> true
        regex -> pattern?.containsMatchIn(text) == true
        else -> lower in text.lowercase()
    }

    /** Rows the list opens on under this search. */
    val firstPage: Int get() = if (empty) WORD_LIST_PAGE else WORD_SEARCH_PAGE
}

/**
 * A word list's search box, and the search the list under it is drawn for.
 *
 * The two are apart because the keyboard types on the thread these rows are
 * composed on, and the rows are not lazy (see [WmScreen]). A list that
 * followed the box letter by letter recomposed every row on screen, or swapped
 * all of them for others, between one key and the next, and the keyboard
 * missed its frames and buzzed late (#1595). So only [WordSearchField] reads
 * [query], and the list reads [settled], which follows once the typing rests.
 */
@Stable
private class WordListSearch(regexOn: MutableState<Boolean>) {
    var query by mutableStateOf("")
    var regex by regexOn

    /** What the list shows. An emptied box is followed at once. */
    var settled by mutableStateOf(WordSearch("", regexOn.value))

    /** Whether anything is typed, for whoever only needs to know that much. */
    val typed by derivedStateOf { query.isNotEmpty() }
}

@Composable
private fun rememberWordListSearch(): WordListSearch {
    val regexOn = rememberSaveable { mutableStateOf(false) }
    val box = remember(regexOn) { WordListSearch(regexOn) }
    LaunchedEffect(box) {
        snapshotFlow { box.query to box.regex }.collectLatest { (query, regex) ->
            if (query == box.settled.query && regex == box.settled.regex) return@collectLatest
            if (query.isNotBlank()) delay(WORD_SEARCH_REST_MS)
            box.settled = WordSearch(query, regex)
        }
    }
    return box
}

/** The search box over a word list, with its regular-expression switch (#1343). */
@Composable
private fun WordSearchField(box: WordListSearch) {
    val query = box.query
    val regex = box.regex
    val onQuery: (String) -> Unit = { box.query = it }
    val onRegex: (Boolean) -> Unit = { box.regex = it }
    val invalid = remember(query, regex) { WordSearch(query, regex).invalid }
    val regexDesc = stringResource(R.string.backup_dictionary_search_regex_desc)
    OutlinedTextField(
        value = query,
        onValueChange = onQuery,
        label = { Text(stringResource(CommonR.string.common_search)) },
        singleLine = true,
        isError = invalid,
        supportingText = if (invalid) ({ Text(stringResource(R.string.backup_dictionary_search_regex_invalid)) }) else null,
        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
        trailingIcon = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconToggleButton(
                    checked = regex,
                    onCheckedChange = onRegex,
                    modifier = Modifier.semantics { contentDescription = regexDesc },
                ) {
                    Text(
                        ".*",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        color = if (regex) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQuery("") }) {
                        Icon(Icons.Outlined.Close, contentDescription = stringResource(CommonR.string.common_clear))
                    }
                }
            }
        },
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
    )
}

/** Regex for the gaps inside a multi-word Android dictionary row. */
private val WHITESPACE_RUN = Regex("\\s+")

/**
 * The words the Android import or export would move (#174); [words] is null
 * when Android would not share its dictionary with the app.
 */
private data class AndroidWordPicker(val export: Boolean, val words: List<String>?)

/** A checklist of [AndroidWordPicker.words], all checked; confirming hands back the checked ones. */
@Composable
private fun AndroidWordPickerDialog(
    picker: AndroidWordPicker,
    onDismiss: () -> Unit,
    onConfirm: (List<String>) -> Unit,
) {
    val words = picker.words
    val title = stringResource(
        when {
            words == null -> R.string.backup_android_unavailable_title
            picker.export -> R.string.backup_android_export_dialog_title
            else -> R.string.backup_android_import_dialog_title
        },
    )
    if (words.isNullOrEmpty()) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(title) },
            text = {
                Text(
                    stringResource(
                        when {
                            words == null -> R.string.backup_android_unavailable_body
                            picker.export -> R.string.backup_android_nothing_to_export_body
                            else -> R.string.backup_android_nothing_to_import_body
                        },
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = onDismiss) { Text(stringResource(CommonR.string.common_ok)) }
            },
        )
        return
    }
    var unchecked by remember(words) { mutableStateOf(emptySet<String>()) }
    val count = words.size - unchecked.size
    val list = rememberLazyListState()
    val rail = rememberScrollRailState(list)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                TextButton(onClick = { unchecked = if (unchecked.isEmpty()) words.toSet() else emptySet() }) {
                    Text(
                        stringResource(
                            if (unchecked.isEmpty()) R.string.backup_android_select_none_action else R.string.backup_android_select_all_action,
                        ),
                    )
                }
                ScrollRailBox(state = rail, modifier = Modifier.heightIn(max = 360.dp)) { rows ->
                    LazyColumn(state = list, modifier = rows) {
                        items(words) { word ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        unchecked =
                                            if (word in unchecked) unchecked - word else unchecked + word
                                    },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(checked = word !in unchecked, onCheckedChange = null)
                                Spacer(Modifier.width(12.dp))
                                Text(word)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = count > 0, onClick = { onConfirm(words.filter { it !in unchecked }) }) {
                Text(
                    stringResource(
                        if (picker.export) R.string.backup_android_export_action else R.string.backup_android_import_action,
                        count,
                    ),
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(CommonR.string.common_cancel)) }
        },
    )
}
/** Which words a `.txt` export writes (gap list item 32). */
private sealed interface DictionaryExportScope {
    /** Every word, whatever it is filed under. */
    data object Everything : DictionaryExportScope

    /** The words filed under no language, the **All languages** group. */
    data object NoLanguage : DictionaryExportScope

    /** The words filed under language [id]. */
    data class Language(val id: String) : DictionaryExportScope
}

/**
 * The words [scope] covers, most used first, as Gboard's `dictionary.txt`
 * (see [GboardDictionary.write]): a word, then the locale of the language it
 * is filed under. The same file comes back in through **Import a Gboard
 * dictionary**, languages and all, and Gboard's own Import reads it. Returns
 * how many words went in with the text.
 */
private fun dictionaryExportText(lexicon: UserLexicon, scope: DictionaryExportScope): Pair<Int, String> {
    val entries = lexicon.allWords()
        .sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy { it.first })
        .mapNotNull { (word, _) ->
            val language = lexicon.languageOf(word)
            val keep = when (scope) {
                DictionaryExportScope.Everything -> true
                DictionaryExportScope.NoLanguage -> language == null
                is DictionaryExportScope.Language -> language == scope.id
            }
            if (!keep) return@mapNotNull null
            GboardDictionary.Entry(shortcut = "", word = word, locale = language?.let(::exportLocale).orEmpty())
        }
    return entries.size to GboardDictionary.write(entries)
}

/** The locale written for language [id]: its BCP 47 tag, or the id of a language this build no longer has. */
private fun exportLocale(id: String): String {
    val language = LanguageRegistry.byId(id)
    return if (language === LanguageRegistry.GENERIC) id else language.localeTag
}

/**
 * Asks which words to export: all of them, the ones filed under no language,
 * or one language's. Each choice says how many words it holds; languages the
 * keyboard has on come first, in their order.
 */
@Composable
private fun DictionaryExportDialog(
    words: List<Pair<String, Int>>,
    langs: Map<String, String>,
    enabled: List<String>,
    onDismiss: () -> Unit,
    onPick: (DictionaryExportScope) -> Unit,
) {
    val counts = remember(words, langs) {
        words.groupingBy { langs[it.first] }.eachCount()
    }
    val ordered = remember(counts, enabled) {
        val present = counts.keys.filterNotNull()
        enabled.filter { it in present } + present.filter { it !in enabled }.sorted()
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.backup_dictionary_export_dialog_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    stringResource(R.string.backup_dictionary_export_dialog_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                ExportChoice(stringResource(R.string.backup_dictionary_filter_everything), words.size) {
                    onPick(DictionaryExportScope.Everything)
                }
                for (id in ordered) {
                    ExportChoice(dictionaryLanguageName(id), counts[id] ?: 0) { onPick(DictionaryExportScope.Language(id)) }
                }
                counts[null]?.takeIf { it > 0 && ordered.isNotEmpty() }?.let { count ->
                    ExportChoice(dictionaryLanguageName(null), count) { onPick(DictionaryExportScope.NoLanguage) }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(CommonR.string.common_cancel)) } },
    )
}

@Composable
private fun ExportChoice(label: String, count: Int, onClick: () -> Unit) {
    Text(
        pluralStringResource(R.plurals.backup_dictionary_export_choice, count, label, count),
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp),
    )
}

/**
 * Where to file [words]: one of [languages] or every language. [current] is
 * marked when the words all sit in one language now (null when they sit apart
 * or under every language). A tap on a choice moves them; nothing else about
 * the words changes.
 */
@Composable
private fun MoveToLanguageDialog(
    words: List<String>,
    current: String?,
    languages: List<String>,
    onDismiss: () -> Unit,
    onMove: (String?) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                words.singleOrNull()?.let { stringResource(R.string.backup_move_word_title, it) }
                    ?: pluralStringResource(R.plurals.backup_move_words_dialog_title, words.size, words.size),
            )
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    stringResource(R.string.backup_move_words_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                for (id in languages) {
                    MoveChoice(dictionaryLanguageName(id), selected = id == current) { onMove(id) }
                }
                MoveChoice(dictionaryLanguageName(null), selected = false) { onMove(null) }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(CommonR.string.common_cancel)) } },
    )
}

@Composable
private fun MoveChoice(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        label,
        style = MaterialTheme.typography.titleMedium,
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp),
    )
}

/** The personal dictionary's language filter (#930): [languageId] null is the every-language group. */
private data class LanguageFilter(val languageId: String?)

/** A language id as the personal dictionary names it; null is every language (#930). */
@Composable
private fun dictionaryLanguageName(languageId: String?): String {
    if (languageId == null) return stringResource(R.string.backup_dictionary_every_language)
    val language = LanguageRegistry.byId(languageId)
    // A language this build no longer carries still has its id to show.
    return if (language === LanguageRegistry.GENERIC) languageId else language.displayName
}

/**
 * The languages a word can be filed under (#930): the enabled ones, and the
 * word's own [current] language when it is not among them, so opening the
 * dialog never loses it.
 */
private fun languageChoices(enabled: List<String>, current: String?): List<String> =
    if (current == null || current in enabled) enabled else enabled + current

/**
 * The language chips of the add and edit dialogs (#930): every language
 * first, then [languages].
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WordLanguagePicker(selected: String?, languages: List<String>, onSelect: (String?) -> Unit) {
    Column {
        Text(
            stringResource(R.string.backup_word_language_label),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = selected == null,
                onClick = { onSelect(null) },
                label = { Text(dictionaryLanguageName(null)) },
            )
            for (id in languages) {
                FilterChip(
                    selected = selected == id,
                    onClick = { onSelect(id) },
                    label = { Text(dictionaryLanguageName(id)) },
                )
            }
        }
        Text(
            stringResource(R.string.backup_word_language_info),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** The words on the personal dictionary's direction button (#194). */
private fun sortDirectionLabel(sort: DictionarySort): Int = when (sort) {
    DictionarySort.MOST_USED_FIRST -> R.string.backup_dictionary_sort_most_used
    DictionarySort.LEAST_USED_FIRST -> R.string.backup_dictionary_sort_least_used
    DictionarySort.A_TO_Z -> R.string.backup_dictionary_sort_a_to_z
    DictionarySort.Z_TO_A -> R.string.backup_dictionary_sort_z_to_a
    DictionarySort.NEWEST_FIRST -> R.string.backup_dictionary_sort_newest
    DictionarySort.OLDEST_FIRST -> R.string.backup_dictionary_sort_oldest
}
/**
 * Size of one press of the weight stepper: a single count under 10, a tenth
 * of the next power of ten above it. Ten presses cover each decade, so a
 * word can go from one sighting to "added" territory without a keyboard.
 */
private fun weightStep(weight: Int): Int = when {
    weight < 10 -> 1
    weight < 100 -> 10
    weight < 1_000 -> 100
    weight < 10_000 -> 1_000
    weight < 100_000 -> 10_000
    else -> 100_000
}
/**
 * The edit dialog a personal dictionary row opens (#47): respell the word,
 * and raise or lower its weight. The weight is the same count the row's
 * subtitle reads out, typed directly or stepped a decade at a time. [onConfirm]
 * gets the trimmed spelling and a weight already inside the lexicon's bounds.
 */
@Composable
private fun EditWordDialog(
    word: String,
    weight: Int,
    /** Whether the word's capitals are pinned against the case vote (#100). */
    pinned: Boolean,
    /** The language the word is filed under, null for every language (#930). */
    language: String?,
    /** The languages the dialog offers besides every language. */
    languages: List<String>,
    onDismiss: () -> Unit,
    onConfirm: (word: String, weight: Int, keepCase: Boolean, language: String?) -> Unit,
) {
    var spelling by remember(word) { mutableStateOf(word) }
    var chosenLanguage by remember(word, language) { mutableStateOf(language) }
    var weightText by remember(weight) { mutableStateOf(weight.toString()) }
    var keepCase by remember(word, pinned) { mutableStateOf(pinned) }
    val parsed = weightText.trim().toIntOrNull()
    val weightValid = parsed != null && parsed in 1..UserLexicon.MAX_COUNT
    // A respelling that folds to a blank is not a word; one over the length
    // cap would be dropped on the floor by the lexicon, so refuse it here
    // rather than closing as though it worked.
    val spellingValid = spelling.isNotBlank() && spelling.trim().length <= UserLexicon.MAX_WORD_LENGTH
    fun step(direction: Int) {
        val now = parsed ?: weight
        val size = if (direction < 0) weightStep(now - 1) else weightStep(now)
        weightText = (now + direction * size).coerceIn(1, UserLexicon.MAX_COUNT).toString()
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.backup_edit_word_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = spelling,
                    onValueChange = { spelling = it },
                    label = { Text(stringResource(R.string.backup_word_field_label)) },
                    singleLine = true,
                    isError = !spellingValid,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    IconButton(
                        onClick = { step(-1) },
                        enabled = (parsed ?: weight) > 1,
                    ) {
                        Icon(
                            Icons.Outlined.Remove,
                            contentDescription = stringResource(R.string.backup_weight_lower_desc),
                        )
                    }
                    OutlinedTextField(
                        value = weightText,
                        onValueChange = { weightText = it.filter(Char::isDigit) },
                        label = { Text(stringResource(R.string.backup_word_weight_label)) },
                        singleLine = true,
                        isError = !weightValid,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = { step(1) },
                        enabled = (parsed ?: weight) < UserLexicon.MAX_COUNT,
                    ) {
                        Icon(
                            Icons.Outlined.Add,
                            contentDescription = stringResource(R.string.backup_weight_raise_desc),
                        )
                    }
                }
                Text(
                    if (weightValid) {
                        stringResource(R.string.backup_word_weight_info)
                    } else {
                        stringResource(R.string.backup_word_weight_error, UserLexicon.MAX_COUNT)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (weightValid) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.error
                    },
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            stringResource(R.string.backup_word_keep_case_title),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(
                            stringResource(R.string.backup_word_keep_case_info),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = keepCase, onCheckedChange = { keepCase = it })
                }
                WordLanguagePicker(
                    selected = chosenLanguage,
                    languages = languages,
                    onSelect = { chosenLanguage = it },
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = spellingValid && weightValid,
                onClick = { onConfirm(spelling.trim(), parsed ?: weight, keepCase, chosenLanguage) },
            ) { Text(stringResource(CommonR.string.common_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(CommonR.string.common_cancel))
            }
        },
    )
}
// ---- suggestion blacklist ----

/**
 * One row of the blacklist editor: a word (or a `/…/` pattern, L8) and the
 * language it is blocked in, or null for the list that applies everywhere (#136).
 */
private data class BlacklistEntry(val word: String, val languageId: String?)

/**
 * The never-suggest word list, stored in settings. A blacklisted word is kept
 * out of the suggestion strip and never used as an autocorrect target, but can
 * still be typed and committed normally. Matched case-insensitively.
 *
 * Since #136 a word can be blocked in one language only. The editor lists the
 * global words and the per-language ones together, each language-bound row
 * saying so under the word, and the Add dialog asks which list a new word
 * goes on. The choice row at the top is for the keyboard's own "Never
 * suggest", which cannot ask.
 *
 * An entry can also be a pattern (L8), written between slashes or with the
 * dialog's switch on. The dialog runs [BlacklistPatterns.check] as the user
 * types and refuses one that fails, saying why. The whole list goes to and
 * from a plain-text file of its own ([BlacklistFile]).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BlacklistSettings(repository: SettingsRepository, settings: LiveSettings) {
    val scope = rememberCoroutineScope()
    // The lists decide which rows the groups hold; the scope row reads its own value.
    val blacklist = settings.watch { it.suggestionSources.blacklist }
    val blacklistByLanguage = settings.watch { it.suggestionSources.blacklistByLanguage }
    val entries = remember(blacklist, blacklistByLanguage) {
        buildList {
            for (word in blacklist) add(BlacklistEntry(word, null))
            for ((language, words) in blacklistByLanguage) {
                for (word in words) add(BlacklistEntry(word, language))
            }
        }.sortedWith(compareBy({ it.word }, { it.languageId.orEmpty() }))
    }
    var showAdd by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val importLauncher = rememberLauncherForActivityResult(OpenDocumentAt(PickerPlaces.BLACKLIST_IMPORT)) { uri ->
        PickerPlaces.remember(context, PickerPlaces.BLACKLIST_IMPORT, uri)
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            // Parsing runs every pattern's probes, so it stays off the main thread too.
            val parsed = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.readTextCapped(uri)?.let(BlacklistFile::parse) }.getOrNull()
            }
            if (parsed == null) {
                Toast.makeText(context, R.string.backup_blacklist_import_failed, Toast.LENGTH_SHORT).show()
                return@launch
            }
            val added = repository.importSuggestionBlacklist(parsed.entries)
            val already = parsed.entries.size - added + parsed.duplicates
            val res = context.resources
            val message = buildList {
                add(res.safeQuantityString(R.plurals.backup_blacklist_import_added_toast, added, added))
                if (already > 0) add(res.safeQuantityString(R.plurals.backup_blacklist_import_duplicates_toast, already, already))
                val refused = parsed.rejected.size
                if (refused > 0) add(res.safeQuantityString(R.plurals.backup_blacklist_import_refused_toast, refused, refused))
            }.joinToString(" ")
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        }
    }
    val exportLauncher = rememberLauncherForActivityResult(
        CreateDocumentAt(BlacklistFile.MIME_TYPE, PickerPlaces.BLACKLIST_EXPORT),
    ) { uri ->
        PickerPlaces.remember(context, PickerPlaces.BLACKLIST_EXPORT, uri)
        if (uri == null) return@rememberLauncherForActivityResult
        val body = BlacklistFile.write(blacklist, blacklistByLanguage)
        scope.launch {
            val written = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(body.toByteArray()) } != null
                }.getOrDefault(false)
            }
            Toast.makeText(
                context,
                if (written) R.string.backup_blacklist_exported else R.string.backup_blacklist_export_failed,
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    RegisterAddFab(stringResource(R.string.backup_add_word_action)) { showAdd = true }
    SettingsGroup {
        item(level = SettingLevel.STANDARD) {
            ChoiceSetting(
                R.string.backup_blacklist_scope_title,
                subtitle = stringResource(R.string.backup_blacklist_scope_subtitle),
                info = stringResource(R.string.backup_blacklist_scope_info),
                options = listOf(
                    BlacklistScope.ALL_LANGUAGES to
                        stringResource(R.string.backup_blacklist_scope_all_label),
                    BlacklistScope.CURRENT_LANGUAGE to
                        stringResource(R.string.backup_blacklist_scope_current_label),
                ),
                selected = settings.watch { it.suggestionSources.blacklistScope },
                default = SettingsDefaults.suggestionSources.blacklistScope,
                detail = { scope ->
                    ChoiceDetail(
                        stringResource(
                            if (scope == BlacklistScope.CURRENT_LANGUAGE) {
                                R.string.backup_blacklist_scope_current_desc
                            } else {
                                R.string.backup_blacklist_scope_all_desc
                            },
                        ),
                    )
                },
            ) { scope.launch { repository.setSuggestionBlacklistScope(it) } }
        }
    }
    // The list as a file of its own (L8), apart from the full backup.
    SettingsGroup {
        item(level = SettingLevel.STANDARD) {
            WmRow(
                title = stringResource(R.string.backup_blacklist_import_title),
                subtitle = stringResource(R.string.backup_blacklist_import_subtitle),
                icon = Icons.Outlined.Download,
                // Plain text, but providers call a .txt many things.
                onClick = { importLauncher.launch(arrayOf("text/*", "application/octet-stream")) },
            )
        }
        if (entries.isNotEmpty()) {
            item(level = SettingLevel.STANDARD) {
                WmRow(
                    title = stringResource(R.string.backup_blacklist_export_title),
                    subtitle = stringResource(R.string.backup_blacklist_export_subtitle),
                    icon = Icons.Outlined.Upload,
                    onClick = { exportLauncher.launch(BlacklistFile.FILE_NAME) },
                )
            }
        }
    }
    // Same shape as the personal dictionary above it: a search box once the
    // list is long enough to need one, and pages rather than every row at
    // once — hundreds of blacklisted words composed in one go ran the app
    // out of memory (#75).
    val box = rememberWordListSearch()
    val search = box.settled
    if (entries.size > DICTIONARY_SEARCH_THRESHOLD || box.typed) {
        WordSearchField(box)
    }
    val shown = remember(entries, search) {
        if (search.empty) entries else entries.filter { search.matches(it.word) }
    }
    // Keyed on the search, not the list, so a deletion keeps the pages open (#85).
    var visible by remember(search) { mutableIntStateOf(search.firstPage) }
    if (entries.isEmpty()) {
        CaptionText(stringResource(R.string.backup_blacklist_empty))
    } else if (shown.isEmpty()) {
        CaptionText(stringResource(R.string.backup_blacklist_no_matches, search.query))
    } else {
        // Per-row deletion is the only other way out of here, and the list is
        // DataStore-backed so the Storage screen has nothing to offer either.
        SettingsGroup {
            item {
                ActionRow(
                    title = R.string.backup_blacklist_clear_title,
                    subtitle = pluralStringResource(
                        R.plurals.backup_blacklist_clear_subtitle,
                        entries.size,
                        entries.size,
                    ),
                    action = stringResource(CommonR.string.common_clear),
                    confirm = stringResource(R.string.backup_blacklist_clear_confirm),
                    lock = AppLockTargets["action_clear_blacklist"],
                ) { scope.launch { repository.clearSuggestionBlacklist() } }
            }
        }
    }
    SettingsGroup {
        for (entry in shown.take(visible)) {
            item(key = entry) {
                val word = entry.word
                WmRow(
                    title = word,
                    // A language-bound word says so; a global one needs no line.
                    // A pattern says it is one, so "/lo+l/" does not read as a typo.
                    subtitle = blacklistRowSubtitle(BlacklistPatterns.isPattern(word), entry.languageId),
                    swipeActions = listOf(
                        deleteSwipeAction(stringResource(R.string.backup_delete_word_desc, word)) {
                            scope.launch { repository.removeSuggestionBlacklistWord(word, entry.languageId) }
                        },
                    ),
                    trailing = {
                        IconButton(onClick = {
                            scope.launch { repository.removeSuggestionBlacklistWord(word, entry.languageId) }
                        }) {
                            Icon(
                                Icons.Outlined.Delete,
                                contentDescription = stringResource(R.string.backup_delete_word_desc, word),
                            )
                        }
                    },
                )
            }
        }
        if (shown.size > visible) {
            item { ShowMoreWordsRow(shown.size - visible) { visible += WORD_LIST_PAGE } }
        }
    }

    if (showAdd) {
        var input by remember { mutableStateOf("") }
        // Which list the word goes on: null is the global one. The chips are
        // the enabled languages, which is every language the strip can be
        // typing in; a word for a language not in the list has no strip to
        // stay out of.
        var language by remember { mutableStateOf<String?>(null) }
        // A pattern (L8): with the switch on the field holds the expression
        // alone; typed between slashes it is one either way.
        var asPattern by remember { mutableStateOf(false) }
        val typed = input.trim()
        val candidate = if (asPattern && !BlacklistPatterns.isPattern(typed)) BlacklistPatterns.entryOf(typed) else typed
        val isPattern = BlacklistPatterns.isPattern(candidate)
        val problem = remember(candidate) { if (typed.isEmpty()) null else BlacklistPatterns.check(candidate) }
        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text(stringResource(R.string.backup_add_word_title)) },
            text = {
                Column {
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        label = {
                            Text(
                                stringResource(
                                    if (asPattern) R.string.backup_blacklist_pattern_field_label else R.string.backup_word_field_label,
                                ),
                            )
                        },
                        singleLine = true,
                        isError = problem != null,
                        textStyle = if (isPattern) {
                            MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace)
                        } else {
                            MaterialTheme.typography.bodyLarge
                        },
                        supportingText = when {
                            problem != null -> { { Text(blacklistProblemText(problem)) } }
                            isPattern || asPattern -> { { Text(stringResource(R.string.backup_blacklist_pattern_body)) } }
                            else -> null
                        },
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { asPattern = !asPattern }
                            .padding(vertical = 4.dp),
                    ) {
                        Text(
                            stringResource(R.string.backup_blacklist_pattern_label),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        Switch(checked = asPattern, onCheckedChange = { asPattern = it })
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        stringResource(R.string.backup_blacklist_language_label),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = language == null,
                            onClick = { language = null },
                            label = { Text(stringResource(R.string.backup_blacklist_all_languages_label)) },
                        )
                        for (lang in settings.watch { it.enabledLanguages }) {
                            FilterChip(
                                selected = language == lang.id,
                                onClick = { language = lang.id },
                                label = { Text(lang.displayName) },
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = typed.isNotEmpty() && problem == null,
                    onClick = {
                        val target = language
                        val entry = candidate
                        scope.launch { repository.addSuggestionBlacklistWord(entry, target) }
                        showAdd = false
                    },
                ) { Text(stringResource(CommonR.string.common_add)) }
            },
            dismissButton = {
                TextButton(onClick = { showAdd = false }) {
                    Text(stringResource(CommonR.string.common_cancel))
                }
            },
        )
    }
}
/** The line under a blacklist row: pattern or not, and the one language it is limited to, if any. */
@Composable
private fun blacklistRowSubtitle(pattern: Boolean, languageId: String?): String? {
    val language = languageId?.let { LanguageRegistry.byId(it).displayName }
    return when {
        pattern && language != null -> stringResource(R.string.backup_blacklist_pattern_language_subtitle, language)
        pattern -> stringResource(R.string.backup_blacklist_pattern_subtitle)
        language != null -> stringResource(R.string.backup_blacklist_language_word_subtitle, language)
        else -> null
    }
}

/**
 * Why the blacklist will not take a pattern, in words. A syntax error adds
 * `java.util.regex`'s own description, which says more than this screen could
 * and is not translated (config/i18n/STRINGS.md).
 */
@Composable
private fun blacklistProblemText(problem: BlacklistPatterns.Problem): String = when (problem.fault) {
    BlacklistPatterns.Fault.EMPTY -> stringResource(R.string.backup_blacklist_pattern_empty_error)
    BlacklistPatterns.Fault.TOO_LONG ->
        stringResource(R.string.backup_blacklist_pattern_too_long_error, BlacklistPatterns.MAX_PATTERN_LENGTH)
    BlacklistPatterns.Fault.SYNTAX -> {
        val reason = stringResource(R.string.backup_blacklist_pattern_syntax_error)
        problem.description?.let { "$reason $it" } ?: reason
    }
    BlacklistPatterns.Fault.BACKREFERENCE -> stringResource(R.string.backup_blacklist_pattern_backreference_error)
    BlacklistPatterns.Fault.NESTED_QUANTIFIER -> stringResource(R.string.backup_blacklist_pattern_nested_error)
    BlacklistPatterns.Fault.RUNAWAY -> stringResource(R.string.backup_blacklist_pattern_runaway_error)
    BlacklistPatterns.Fault.MATCHES_EVERYTHING -> stringResource(R.string.backup_blacklist_pattern_everything_error)
}
// ---- clipboard phone formats ----

/**
 * The phone-number shapes the clipboard detector keeps.
 *
 * With no format in the list every number-shaped run of digits becomes a chip,
 * which is the only thing the detector can do before it knows where the user
 * lives, and where its false positives come from: an invoice total and a
 * tracking id have the same shape as a phone number. One format ends that.
 *
 * A format is a mask, and the user writes it by giving a number they copy
 * often. The dial code stays literal and every other digit becomes an X, which
 * they can type back over to pin a digit their numbers always have.
 */
@Composable
internal fun PhoneFormatSettings(repository: SettingsRepository, settings: LiveSettings) {
    val scope = rememberCoroutineScope()
    val formats = settings.watch { it.clipboard.phoneFormats.sorted() }
    val masks = remember(formats) { PhoneFormats.parseAll(formats) }
    var showAdd by remember { mutableStateOf(false) }
    var sample by remember { mutableStateOf("") }

    RegisterAddFab(stringResource(R.string.phoneformats_add_action)) { showAdd = true }
    if (formats.isEmpty()) {
        CaptionText(stringResource(R.string.phoneformats_empty))
    }
    SettingsGroup {
        for (format in formats) {
            item(key = format) {
                WmRow(
                    title = format,
                    icon = Icons.Outlined.Phone,
                    swipeActions = listOf(
                        deleteSwipeAction(stringResource(R.string.phoneformats_delete_desc, format)) {
                            scope.launch { repository.removeClipboardPhoneFormat(format) }
                        },
                    ),
                    trailing = {
                        IconButton(onClick = {
                            scope.launch { repository.removeClipboardPhoneFormat(format) }
                        }) {
                            Icon(
                                Icons.Outlined.Delete,
                                contentDescription = stringResource(
                                    R.string.phoneformats_delete_desc,
                                    format,
                                ),
                            )
                        }
                    },
                )
            }
        }
    }
    // A format is a promise about numbers the user cannot see from here, so the
    // screen lets them put one in and watch the answer.
    Text(
        stringResource(R.string.phoneformats_test_title),
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp),
    )
    OutlinedTextField(
        value = sample,
        onValueChange = { sample = it },
        label = { Text(stringResource(R.string.phoneformats_test_field_label)) },
        singleLine = true,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    )
    if (sample.isNotBlank()) {
        val kept = PhoneFormats.matches(sample, masks)
        Text(
            stringResource(
                when {
                    masks.isEmpty() -> R.string.phoneformats_test_all
                    kept -> R.string.phoneformats_test_match
                    else -> R.string.phoneformats_test_no_match
                },
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = if (kept || masks.isEmpty()) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                MaterialTheme.colorScheme.error
            },
            modifier = Modifier.padding(horizontal = 16.dp),
        )
    }
    Spacer(Modifier.height(16.dp))

    if (showAdd) {
        var input by remember { mutableStateOf("") }
        val mask = remember(input) { phoneMaskFrom(input) }
        val previewFormat = stringResource(R.string.phoneformats_preview)
        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text(stringResource(R.string.phoneformats_add_title)) },
            text = {
                Column {
                    Text(
                        stringResource(R.string.phoneformats_add_body),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        label = { Text(stringResource(R.string.phoneformats_field_label)) },
                        singleLine = true,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (mask != null) {
                            previewFormat.format(mask)
                        } else {
                            stringResource(R.string.phoneformats_preview_none)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = mask != null,
                    onClick = {
                        val value = mask ?: return@TextButton
                        scope.launch { repository.addClipboardPhoneFormat(value) }
                        showAdd = false
                    },
                ) { Text(stringResource(CommonR.string.common_add)) }
            },
            dismissButton = {
                TextButton(onClick = { showAdd = false }) {
                    Text(stringResource(CommonR.string.common_cancel))
                }
            },
        )
    }
}
// ---- clipboard copy rules ----

/**
 * The rules that tidy every copy before the clipboard history keeps it (#612):
 * a pattern, and what to put in its place, empty to take it out. Applied in
 * the order listed. A rule can be switched off without losing it, and the
 * box at the bottom shows what a sample copy would be kept as.
 */
@Composable
internal fun CopyRuleSettings(repository: SettingsRepository, settings: LiveSettings) {
    val scope = rememberCoroutineScope()
    val rules = settings.watch { it.clipboard.copyRules }
    // The rule being edited by its index, or -1 for a new one; null while no dialog is up.
    var editing by remember { mutableStateOf<Int?>(null) }
    var sample by remember { mutableStateOf("") }
    // Dragging the rules into another order (#612): they run in order, so the
    // order is part of what they do.
    var reordering by remember { mutableStateOf(false) }
    val save: (List<ClipCopyRule>) -> Unit = { next -> scope.launch { repository.setClipboardCopyRules(next) } }
    val plainLetters = settings.watch { it.clipboard.plainLetters }
    val copyTidy = settings.watch { it.clipboard.copyTidy }
    val cleanLinks = settings.watch { it.clipboard.cleanCopiedLinks }
    val extraTrackers = settings.watch { it.clipboard.extraTrackers }
    var editingTrackers by remember { mutableStateOf(false) }

    RegisterAddFab(stringResource(R.string.copy_rules_add_action)) { editing = -1 }
    SettingsGroup {
        item(level = SettingLevel.STANDARD) {
            ToggleSetting(
                R.string.clipboard_copy_rules_system_title,
                stringResource(R.string.clipboard_copy_rules_system_subtitle),
                settings.watch { it.clipboard.copyRulesToSystem },
                info = stringResource(R.string.clipboard_copy_rules_system_info),
                default = SettingsDefaults.clipboard.copyRulesToSystem,
            ) { scope.launch { repository.setClipboardCopyRulesToSystem(it) } }
        }
        item(level = SettingLevel.STANDARD) {
            ToggleSetting(
                R.string.clipboard_plain_letters_title,
                stringResource(R.string.clipboard_plain_letters_subtitle),
                plainLetters,
                info = stringResource(R.string.clipboard_plain_letters_info),
                default = SettingsDefaults.clipboard.plainLetters,
            ) { scope.launch { repository.setClipboardPlainLetters(it) } }
        }
        item(visible = plainLetters, level = SettingLevel.ADVANCED) {
            ToggleSetting(
                R.string.clipboard_old_italic_title,
                stringResource(R.string.clipboard_old_italic_subtitle),
                CopyTidy.OLD_ITALIC in copyTidy,
                info = stringResource(R.string.clipboard_old_italic_info),
                default = CopyTidy.OLD_ITALIC in SettingsDefaults.clipboard.copyTidy,
            ) { on -> scope.launch { repository.setClipboardCopyTidy(CopyTidy.OLD_ITALIC, on) } }
        }
        // The history never keeps the spaces around a copy; this takes them
        // off the system clipboard as well (#1647).
        item(level = SettingLevel.ADVANCED) {
            ToggleSetting(
                R.string.clipboard_trim_copies_title,
                stringResource(R.string.clipboard_trim_copies_subtitle),
                CopyTidy.TRIM_ENDS in copyTidy,
                info = stringResource(R.string.clipboard_trim_copies_info),
                default = CopyTidy.TRIM_ENDS in SettingsDefaults.clipboard.copyTidy,
            ) { on -> scope.launch { repository.setClipboardCopyTidy(CopyTidy.TRIM_ENDS, on) } }
        }
        // Links lose their trackers on the way in (#665), with the same list
        // the selection bar's Remove trackers uses, the user's own names too.
        item {
            ToggleSetting(
                R.string.clipboard_clean_links_title,
                stringResource(R.string.clipboard_clean_links_subtitle),
                settings.watch { it.clipboard.cleanCopiedLinks },
                info = stringResource(R.string.clipboard_clean_links_info),
                default = SettingsDefaults.clipboard.cleanCopiedLinks,
            ) { scope.launch { repository.setClipboardCleanCopiedLinks(it) } }
        }
        item(level = SettingLevel.ADVANCED) {
            WmRow(
                title = stringResource(R.string.clipboard_extra_trackers_title),
                subtitle = extraTrackers.joinToString(", ").ifEmpty {
                    stringResource(R.string.clipboard_extra_trackers_none)
                },
                icon = Icons.AutoMirrored.Outlined.Rule,
                onClick = { editingTrackers = true },
            )
        }
    }
    // Link Cleaner's ideas, each a choice (linkcleaner.app): by default only
    // known trackers come off, because dropping anything else can break a link.
    val linkRewrites = settings.watch { it.clipboard.linkRewrites }
    SettingsGroup(stringResource(R.string.clipboard_link_rewrites_group)) {
        for (row in LinkRewriteRows) {
            item(key = row.rewrite, level = row.level) {
                ToggleSetting(
                    row.title,
                    stringResource(row.subtitle),
                    row.rewrite in linkRewrites,
                    info = row.info?.let { stringResource(it) },
                    default = row.rewrite in SettingsDefaults.clipboard.linkRewrites,
                ) { on -> scope.launch { repository.setClipboardLinkRewrite(row.rewrite, on) } }
            }
        }
    }
    if (rules.isEmpty()) {
        CaptionText(stringResource(R.string.copy_rules_empty))
    }
    if (rules.size > 1) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.End,
        ) {
            TextButton(onClick = { reordering = !reordering }) {
                Text(stringResource(if (reordering) R.string.copy_rules_reorder_done else R.string.copy_rules_reorder_action))
            }
        }
    }
    if (reordering && rules.size > 1) {
        ReorderableColumn(
            items = rules,
            label = { it.pattern },
            onReorder = save,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
    } else SettingsGroup {
        for ((index, rule) in rules.withIndex()) {
            item(key = "rule-$index-${rule.pattern}") {
                val broken = ClipCopyRules.compile(rule) == null
                WmRow(
                    title = rule.pattern,
                    subtitle = when {
                        broken -> stringResource(R.string.copy_rules_bad_pattern)
                        rule.replacement.isEmpty() -> stringResource(R.string.copy_rules_removes)
                        else -> stringResource(R.string.copy_rules_replaces, rule.replacement)
                    },
                    icon = Icons.AutoMirrored.Outlined.Rule,
                    onClick = { editing = index },
                    swipeActions = listOf(
                        SwipeAction(Icons.Outlined.Edit, stringResource(CommonR.string.common_edit)) {
                            editing = index
                        },
                        deleteSwipeAction(stringResource(R.string.copy_rules_delete_desc, rule.pattern)) {
                            save(rules.filterIndexed { i, _ -> i != index })
                        },
                    ),
                    trailing = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Switch(
                                checked = rule.enabled,
                                onCheckedChange = { on ->
                                    save(rules.mapIndexed { i, r -> if (i == index) r.copy(enabled = on) else r })
                                },
                            )
                            IconButton(onClick = { save(rules.filterIndexed { i, _ -> i != index }) }) {
                                Icon(
                                    Icons.Outlined.Delete,
                                    contentDescription = stringResource(R.string.copy_rules_delete_desc, rule.pattern),
                                )
                            }
                        }
                    },
                )
            }
        }
    }
    // A rule is a promise about copies the user cannot see from here, so the
    // screen lets them put one in and watch the answer, as the phone formats do.
    Text(
        stringResource(R.string.copy_rules_test_title),
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp),
    )
    OutlinedTextField(
        value = sample,
        onValueChange = { sample = it },
        label = { Text(stringResource(R.string.copy_rules_test_field_label)) },
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    )
    if (sample.isNotBlank()) {
        val kept = remember(sample, rules, cleanLinks, extraTrackers, linkRewrites) {
            val tidied = ClipCopyRules.apply(sample, rules)
            val links = LinkCleaning(extraTrackers, linkRewrites)
            if (cleanLinks) SelectionMacros.stripTrackersInText(tidied, links) ?: tidied else tidied
        }
        Text(
            if (kept == sample) {
                stringResource(R.string.copy_rules_test_unchanged)
            } else {
                stringResource(R.string.copy_rules_test_result, kept)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
    }
    Spacer(Modifier.height(16.dp))

    if (editingTrackers) {
        var input by remember { mutableStateOf(extraTrackers.joinToString("\n")) }
        AlertDialog(
            onDismissRequest = { editingTrackers = false },
            title = { Text(stringResource(R.string.clipboard_extra_trackers_title)) },
            text = {
                // Above the keys rather than panned behind them, or the box
                // jumped with every letter typed (#612).
                DialogResizesForKeyboard()
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        stringResource(R.string.clipboard_extra_trackers_body),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        label = { Text(stringResource(R.string.clipboard_extra_trackers_label)) },
                        minLines = 3,
                        maxLines = 8,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val names = LinkCleaning.parseExtra(input)
                        scope.launch { repository.setClipboardExtraTrackers(names) }
                        editingTrackers = false
                    },
                ) { Text(stringResource(CommonR.string.common_save)) }
            },
            dismissButton = {
                TextButton(onClick = { editingTrackers = false }) {
                    Text(stringResource(CommonR.string.common_cancel))
                }
            },
        )
    }

    editing?.let { index ->
        val existing = rules.getOrNull(index)
        var pattern by remember(index) { mutableStateOf(existing?.pattern.orEmpty()) }
        var replacement by remember(index) { mutableStateOf(existing?.replacement.orEmpty()) }
        val valid = pattern.isNotEmpty() && ClipCopyRules.compile(ClipCopyRule(pattern)) != null
        AlertDialog(
            onDismissRequest = { editing = null },
            title = {
                Text(stringResource(if (existing == null) R.string.copy_rules_add_title else R.string.copy_rules_edit_title))
            },
            text = {
                Column {
                    Text(
                        stringResource(R.string.copy_rules_add_body),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = pattern,
                        onValueChange = { pattern = it },
                        label = { Text(stringResource(R.string.copy_rules_pattern_label)) },
                        singleLine = true,
                        isError = pattern.isNotEmpty() && !valid,
                        supportingText = if (pattern.isNotEmpty() && !valid) {
                            { Text(stringResource(R.string.copy_rules_bad_pattern)) }
                        } else null,
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = replacement,
                        onValueChange = { replacement = it },
                        label = { Text(stringResource(R.string.copy_rules_replacement_label)) },
                        singleLine = true,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = valid,
                    onClick = {
                        val rule = ClipCopyRule(pattern, replacement, existing?.enabled ?: true)
                        save(if (existing == null) rules + rule else rules.mapIndexed { i, r -> if (i == index) rule else r })
                        editing = null
                    },
                ) { Text(stringResource(if (existing == null) CommonR.string.common_add else CommonR.string.common_save)) }
            },
            dismissButton = {
                TextButton(onClick = { editing = null }) {
                    Text(stringResource(CommonR.string.common_cancel))
                }
            },
        )
    }
}

// ---- clipboard detects ----

/**
 * The user's own detects (#612): a name and a pattern, whose matches the
 * clipboard offers as parts of a clip, the way it offers the links in one.
 * `#\d+` turns `active issues: #612 #1354 #1099` into three. A detect can be
 * switched off without losing it, and the box at the bottom shows what a
 * sample clip would offer.
 */
@Composable
internal fun ClipDetectSettings(repository: SettingsRepository, settings: LiveSettings) {
    val scope = rememberCoroutineScope()
    val detects = settings.watch { it.clipboard.detects }
    // The detect being edited by its index, or -1 for a new one; null while no dialog is up.
    var editing by remember { mutableStateOf<Int?>(null) }
    var sample by remember { mutableStateOf("") }
    val save: (List<ClipDetect>) -> Unit = { next -> scope.launch { repository.setClipboardDetects(next) } }
    // What the detects find in the sample, read off the main thread, since a
    // slow pattern is waited for. Null while there is no sample.
    val found by produceState<List<String>?>(null, sample, detects) {
        value = if (sample.isBlank()) {
            null
        } else {
            withContext(Dispatchers.Default) {
                ClipEntities.extract(sample, detects = ClipDetects.compileAll(detects), wordEndings = true)
                    .filter { it.kind == ClipEntityKind.CUSTOM }
                    .map { "${it.label.orEmpty()}: ${it.value}" }
            }
        }
    }
    // The ones found too slow, here or in the clipboard, once the sample has been read.
    val slow = remember(detects, found) { detects.map { it.pattern }.filterTo(HashSet(), ClipPatternGuard::isSlow) }

    RegisterAddFab(stringResource(R.string.clip_detects_add_action)) { editing = -1 }
    if (detects.isEmpty()) {
        CaptionText(stringResource(R.string.clip_detects_empty))
    }
    SettingsGroup {
        for ((index, detect) in detects.withIndex()) {
            item(key = "detect-$index-${detect.pattern}") {
                val broken = ClipDetects.compile(detect) == null
                WmRow(
                    title = detect.name.ifBlank { detect.pattern },
                    subtitle = when {
                        broken -> stringResource(R.string.copy_rules_bad_pattern)
                        detect.enabled && detect.pattern in slow -> stringResource(R.string.clip_detects_slow)
                        else -> detect.pattern
                    },
                    icon = Icons.Outlined.Tag,
                    onClick = { editing = index },
                    swipeActions = listOf(
                        SwipeAction(Icons.Outlined.Edit, stringResource(CommonR.string.common_edit)) {
                            editing = index
                        },
                        deleteSwipeAction(stringResource(R.string.clip_detects_delete_desc, detect.name.ifBlank { detect.pattern })) {
                            save(detects.filterIndexed { i, _ -> i != index })
                        },
                    ),
                    trailing = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Switch(
                                checked = detect.enabled,
                                onCheckedChange = { on ->
                                    if (on) ClipPatternGuard.forget(detect.pattern)
                                    save(detects.mapIndexed { i, d -> if (i == index) d.copy(enabled = on) else d })
                                },
                            )
                            IconButton(onClick = { save(detects.filterIndexed { i, _ -> i != index }) }) {
                                Icon(
                                    Icons.Outlined.Delete,
                                    contentDescription = stringResource(
                                        R.string.clip_detects_delete_desc,
                                        detect.name.ifBlank { detect.pattern },
                                    ),
                                )
                            }
                        }
                    },
                )
            }
        }
    }
    // As the copy rules do: a sample clip in, and what the detects find in it.
    Text(
        stringResource(R.string.clip_detects_test_title),
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp),
    )
    OutlinedTextField(
        value = sample,
        onValueChange = { sample = it },
        label = { Text(stringResource(R.string.clip_detects_test_field_label)) },
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    )
    found?.takeIf { sample.isNotBlank() }?.let { parts ->
        Text(
            if (parts.isEmpty()) {
                stringResource(R.string.clip_detects_test_none)
            } else {
                stringResource(R.string.clip_detects_test_result, parts.joinToString("\n"))
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
    }
    Spacer(Modifier.height(16.dp))

    editing?.let { index ->
        val existing = detects.getOrNull(index)
        var name by remember(index) { mutableStateOf(existing?.name.orEmpty()) }
        var pattern by remember(index) { mutableStateOf(existing?.pattern.orEmpty()) }
        val valid = pattern.isNotEmpty() && ClipDetects.compile(ClipDetect(name, pattern)) != null
        AlertDialog(
            onDismissRequest = { editing = null },
            title = {
                Text(stringResource(if (existing == null) R.string.clip_detects_add_title else R.string.clip_detects_edit_title))
            },
            text = {
                Column {
                    Text(
                        stringResource(R.string.clip_detects_add_body),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(stringResource(R.string.clip_detects_name_label)) },
                        singleLine = true,
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = pattern,
                        onValueChange = { pattern = it },
                        label = { Text(stringResource(R.string.copy_rules_pattern_label)) },
                        singleLine = true,
                        isError = pattern.isNotEmpty() && !valid,
                        supportingText = if (pattern.isNotEmpty() && !valid) {
                            { Text(stringResource(R.string.copy_rules_bad_pattern)) }
                        } else null,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = valid,
                    onClick = {
                        val detect = ClipDetect(name.trim(), pattern, existing?.enabled ?: true)
                        save(if (existing == null) detects + detect else detects.mapIndexed { i, d -> if (i == index) detect else d })
                        editing = null
                    },
                ) { Text(stringResource(if (existing == null) CommonR.string.common_add else CommonR.string.common_save)) }
            },
            dismissButton = {
                TextButton(onClick = { editing = null }) {
                    Text(stringResource(CommonR.string.common_cancel))
                }
            },
        )
    }
}

/**
 * The mask [raw] stands for, from one field that takes both spellings: a
 * format if the user wrote one (it has an X in it), and otherwise a number to
 * make a format out of. Null while the field holds neither yet.
 */
private fun phoneMaskFrom(raw: String): String? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    val written = trimmed.any { it == 'X' || it == 'x' || it == '#' }
    return if (written) PhoneFormats.canonical(trimmed) else PhoneFormats.fromExample(trimmed)
}

// ---- learned corrections ----

private const val CORRECTION_STATS_FILE = "learning/correction_stats.json"

/** What the learned-corrections screen shows, read off both stores in one go. */
private class LearnedView(
    val pairs: List<Pair<String, CorrectionMemory.Taught>>,
    /** The fix each typed spelling actually gets; a tied spelling gets none. */
    val leading: Map<String, String?>,
    /** Taught fixes the undo memory is holding back, as `typed` to `fixed`. */
    val heldBack: Set<Pair<String, String>>,
    /** Every slip of every layout: the keyboard counts them per layout. */
    val habits: List<Pair<String, CorrectionMemory.Habit>>,
    val undone: List<CorrectionStats.Undone>,
)

private fun readLearned(memoryFile: java.io.File, statsFile: java.io.File, level: UndoMemory): LearnedView {
    val memory = CorrectionMemory(memoryFile)
    // Read as the keyboard reads them. With the memory off every standing
    // would come back as nothing, so the list goes on saying what it holds,
    // under a caption that it is being ignored.
    val stats = CorrectionStats(statsFile).apply { if (level != UndoMemory.OFF) this.memory = level }
    val pairs = memory.pairsNewestFirst()
    return LearnedView(
        pairs = pairs,
        leading = pairs.map { it.first }.distinct().associateWith { memory.fixFor(it)?.fixed },
        heldBack = pairs.mapNotNullTo(HashSet()) { (typed, taught) ->
            (typed to taught.fixed).takeIf { stats.penalty(typed, taught.fixed) != CorrectionStats.Penalty.NONE }
        },
        habits = memory.habitLayouts()
            .flatMap { layout -> memory.habitSummary(layout).map { layout to it } }
            .sortedByDescending { it.second.count },
        undone = stats.undone(),
    )
}

/**
 * One undone correction in words. The store folds case, so a capital the
 * keyboard put back reads as the word changed into itself; a lone "i" can only
 * have been "I", and a longer word's capitals are not known here.
 */
@Composable
private fun undoneTitle(typed: String, fixed: String): String = when {
    typed != fixed -> "$typed → $fixed"
    typed.length == 1 -> "$typed → ${typed.uppercase()}"
    else -> stringResource(R.string.typing_undone_capitals_title, typed)
}

/** The row being edited on the fixes list; a blank [typed] is a new fix. */
private data class FixEdit(val typed: String, val fixed: String, val count: Int)

/** What the keyboard does with a correction the user undid, as the dialog offers it. */
private enum class UndoneStanding { HANDICAP, RETIRED, NEVER }

private fun standingOf(undone: CorrectionStats.Undone): UndoneStanding = when {
    undone.held -> UndoneStanding.NEVER
    undone.count < UNDONE_RETIRED_COUNT -> UndoneStanding.HANDICAP
    else -> UndoneStanding.RETIRED
}

/** Undos that retire a pair, the Rust store's `BLOCK_AT`. */
private const val UNDONE_RETIRED_COUNT = 2

/** The correction being edited; a blank [typed] is a new one to stop. */
private data class UndoneEdit(val typed: String, val fixed: String, val standing: UndoneStanding)

/**
 * What autocorrect has learned from the user's own fixes and undos, each entry
 * open to change on its own: the typo → fix pairs, added or edited by hand, the
 * slips those fixes were made of, per layout, and the corrections the user
 * undid. File-backed like the personal dictionary; every edit rewrites the
 * files and bumps the corrections version, so a running keyboard reloads its
 * copies without dropping the words it is still waiting to settle.
 */
@Composable
internal fun LearnedCorrectionsSettings(repository: SettingsRepository, settings: LiveSettings) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val file = remember { java.io.File(context.filesDir, LEARNED_CORRECTIONS_FILE) }
    val statsFile = remember { java.io.File(context.filesDir, CORRECTION_STATS_FILE) }
    val undoMemory = settings.watch { it.correction.undoMemory }
    var view by remember { mutableStateOf<LearnedView?>(null) }
    var editingFix by remember { mutableStateOf<FixEdit?>(null) }
    var editingHabit by remember { mutableStateOf<Pair<String, CorrectionMemory.Habit>?>(null) }
    var editingUndone by remember { mutableStateOf<UndoneEdit?>(null) }
    // Re-read whenever the keyboard or this screen changes the files. The
    // version covers the files being deleted, [LearnedStores] their writes,
    // the keyboard's included (#1359), followed while the page is on screen.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(settings.watch { it.suggestionStrip.correctionsVersion }, undoMemory, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            LearnedStores.corrections.collect {
                view = withContext(Dispatchers.IO) { readLearned(file, statsFile, undoMemory) }
            }
        }
    }
    fun persist(edit: (CorrectionMemory, CorrectionStats) -> Unit) {
        scope.launch {
            withContext(Dispatchers.IO) {
                val memory = CorrectionMemory(file)
                val stats = CorrectionStats(statsFile)
                edit(memory, stats)
                memory.save()
                stats.save()
            }
            repository.bumpCorrectionsVersion()
        }
    }
    RegisterAddFab(stringResource(R.string.typing_learned_fix_add)) { editingFix = FixEdit("", "", CorrectionMemory.APPLY_AT) }
    val learned = view ?: return
    val pairs = learned.pairs
    val habits = learned.habits
    val undone = learned.undone

    val box = rememberWordListSearch()
    val search = box.settled
    if (pairs.size + undone.size > DICTIONARY_SEARCH_THRESHOLD || box.typed) {
        WordSearchField(box)
    }
    val shown = remember(pairs, search) {
        if (search.empty) pairs else pairs.filter { search.matches(it.first) || search.matches(it.second.fixed) }
    }
    val shownUndone = remember(undone, search) {
        if (search.empty) undone else undone.filter { search.matches(it.typed) || search.matches(it.fixed) }
    }
    // Keyed on the search, not the list, so a deletion keeps the pages open (#85).
    var visible by remember(search) { mutableIntStateOf(search.firstPage) }
    var visibleHabits by remember { mutableIntStateOf(WORD_LIST_PAGE) }
    var visibleUndone by remember(search) { mutableIntStateOf(search.firstPage) }
    if (pairs.isEmpty() && habits.isEmpty() && undone.isEmpty()) {
        CaptionText(stringResource(R.string.typing_learned_corrections_empty))
    }
    if (pairs.isNotEmpty() || habits.isNotEmpty()) {
        SettingsGroup {
            item {
                ActionRow(
                    title = R.string.typing_learned_corrections_clear_title,
                    subtitle = pluralStringResource(
                        R.plurals.typing_learned_corrections_clear_subtitle,
                        pairs.size,
                        pairs.size,
                    ),
                    action = stringResource(CommonR.string.common_clear),
                    confirm = stringResource(R.string.typing_learned_corrections_clear_confirm),
                    lock = AppLockTargets["action_clear_learned_corrections"],
                ) { scope.launch { repository.forgetLearnedCorrections() } }
            }
        }
    }
    if (shown.isEmpty() && shownUndone.isEmpty() && !search.empty) {
        CaptionText(stringResource(R.string.typing_learned_corrections_no_matches, search.query))
    }
    if (shown.isNotEmpty()) {
        SettingsGroup(stringResource(R.string.typing_learned_corrections_pairs_title)) {
            for ((typed, taught) in shown.take(visible)) {
                // One spelling can have several fixes, each its own row.
                item(key = "$typed→${taught.fixed}") {
                    val times = pluralStringResource(
                        R.plurals.typing_learned_corrections_times,
                        taught.count,
                        taught.count,
                    )
                    val forget = stringResource(R.string.typing_learned_corrections_delete_desc, typed)
                    WmRow(
                        title = "$typed → ${taught.fixed}",
                        subtitle = when {
                            (typed to taught.fixed) in learned.heldBack ->
                                stringResource(R.string.typing_learned_fix_undone_subtitle, times)
                            learned.leading[typed] != taught.fixed ->
                                stringResource(R.string.typing_learned_fix_outranked_subtitle, times)
                            taught.byHand -> stringResource(R.string.typing_learned_fix_by_hand_subtitle, times)
                            else -> times
                        },
                        swipeActions = listOf(
                            deleteSwipeAction(forget) { persist { memory, _ -> memory.removePair(typed, taught.fixed) } },
                        ),
                        trailing = {
                            IconButton(onClick = { persist { memory, _ -> memory.removePair(typed, taught.fixed) } }) {
                                Icon(Icons.Outlined.Delete, contentDescription = forget)
                            }
                        },
                        onClick = { editingFix = FixEdit(typed, taught.fixed, taught.count) },
                    )
                }
            }
            if (shown.size > visible) {
                item { ShowMoreWordsRow(shown.size - visible) { visible += WORD_LIST_PAGE } }
            }
        }
    }
    if (search.empty || shownUndone.isNotEmpty()) {
        SettingsGroup(
            stringResource(R.string.typing_undone_title),
            info = stringResource(R.string.typing_undone_info),
        ) {
            if (search.empty) {
                item {
                    WmRow(
                        title = stringResource(R.string.typing_undone_add),
                        subtitle = stringResource(R.string.typing_undone_add_subtitle),
                        icon = Icons.Outlined.Add,
                        onClick = { editingUndone = UndoneEdit("", "", UndoneStanding.NEVER) },
                    )
                }
            }
            for (pair in shownUndone.take(visibleUndone)) {
                item(key = "undone:${pair.typed}→${pair.fixed}") {
                    val title = undoneTitle(pair.typed, pair.fixed)
                    val forgive = stringResource(R.string.typing_undone_forgive_desc, title)
                    WmRow(
                        title = title,
                        subtitle = stringResource(
                            when {
                                pair.held -> R.string.typing_undone_row_never
                                pair.penalty == CorrectionStats.Penalty.BLOCKED -> R.string.typing_undone_row_retired
                                pair.penalty == CorrectionStats.Penalty.PROBATION -> R.string.typing_undone_row_probation
                                else -> R.string.typing_undone_row_handicap
                            },
                        ),
                        swipeActions = listOf(
                            deleteSwipeAction(forgive) { persist { _, stats -> stats.setPair(pair.typed, pair.fixed, 0) } },
                        ),
                        trailing = {
                            IconButton(onClick = { persist { _, stats -> stats.setPair(pair.typed, pair.fixed, 0) } }) {
                                Icon(Icons.Outlined.Delete, contentDescription = forgive)
                            }
                        },
                        onClick = { editingUndone = UndoneEdit(pair.typed, pair.fixed, standingOf(pair)) },
                    )
                }
            }
            if (shownUndone.size > visibleUndone) {
                item { ShowMoreWordsRow(shownUndone.size - visibleUndone) { visibleUndone += WORD_LIST_PAGE } }
            }
        }
        if (undoMemory == UndoMemory.OFF && undone.isNotEmpty()) {
            CaptionText(stringResource(R.string.typing_undone_memory_off))
        }
    }
    if (habits.isNotEmpty() && search.empty) {
        val displayNames = settings.watch { it.layoutDisplayNames }
        val customLayouts = settings.watch { it.customLayouts }
        val layoutNames = remember(habits, displayNames, customLayouts) {
            habits.map { it.first }.distinct().associateWith { id ->
                displayNames[id] ?: customLayouts.firstOrNull { it.id == id }?.name
                    ?: BuiltInLayouts.byId(id)?.name ?: AssetLayouts.nameOf(id) ?: id
            }
        }
        SettingsGroup(
            stringResource(R.string.typing_habits_title),
            info = stringResource(R.string.typing_habits_info),
            level = SettingLevel.STANDARD,
        ) {
            for ((layout, habit) in habits.take(visibleHabits)) {
                item(key = "$layout:${habit.key}") {
                    val label = habitLabel(habit)
                    val forget = stringResource(R.string.typing_habit_delete_desc, label)
                    WmRow(
                        title = label,
                        subtitle = stringResource(
                            R.string.typing_habit_row_subtitle,
                            layoutNames[layout] ?: layout,
                            pluralStringResource(R.plurals.typing_habit_times, habit.count, habit.count),
                        ),
                        swipeActions = listOf(
                            deleteSwipeAction(forget) { persist { memory, _ -> memory.setHabit(layout, habit.key, 0) } },
                        ),
                        trailing = {
                            IconButton(onClick = { persist { memory, _ -> memory.setHabit(layout, habit.key, 0) } }) {
                                Icon(Icons.Outlined.Delete, contentDescription = forget)
                            }
                        },
                        onClick = { editingHabit = layout to habit },
                    )
                }
            }
            if (habits.size > visibleHabits) {
                item { ShowMoreWordsRow(habits.size - visibleHabits) { visibleHabits += WORD_LIST_PAGE } }
            }
        }
    }

    editingFix?.let { edit ->
        FixDialog(
            edit = edit,
            onDismiss = { editingFix = null },
            onConfirm = { typed, fixed, count ->
                persist { memory, stats ->
                    if (edit.typed.isNotEmpty()) memory.removePair(edit.typed, edit.fixed)
                    memory.setPair(typed, fixed, count)
                    // A fix with an undo against it never fires, whatever its
                    // count: setting it by hand is the user taking that back.
                    stats.setPair(WordKey.of(typed.trim()), WordKey.of(fixed.trim()), 0)
                }
                editingFix = null
            },
        )
    }
    editingHabit?.let { (layout, habit) ->
        CountDialog(
            title = stringResource(R.string.typing_habit_edit),
            label = stringResource(R.string.typing_habit_count_label),
            info = habitLabel(habit),
            value = habit.count,
            range = 1..CorrectionMemory.MAX_COUNT,
            onDismiss = { editingHabit = null },
            onConfirm = { count ->
                persist { memory, _ -> memory.setHabit(layout, habit.key, count) }
                editingHabit = null
            },
        )
    }
    editingUndone?.let { edit ->
        UndoneDialog(
            edit = edit,
            onDismiss = { editingUndone = null },
            onConfirm = { typed, fixed, standing ->
                persist { _, stats ->
                    stats.setPair(
                        typed,
                        fixed,
                        count = if (standing == UndoneStanding.HANDICAP) 1 else UNDONE_RETIRED_COUNT,
                        held = standing == UndoneStanding.NEVER,
                    )
                }
                editingUndone = null
            },
        )
    }
}

/** A row's number, typed or stepped one at a time. An empty or out-of-range [text] is the caller's to refuse. */
@Composable
private fun CountStepper(text: String, onText: (String) -> Unit, label: String, range: IntRange) {
    val parsed = text.trim().toIntOrNull()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        IconButton(
            onClick = { onText(((parsed ?: range.first) - 1).coerceIn(range).toString()) },
            enabled = parsed == null || parsed > range.first,
        ) {
            Icon(Icons.Outlined.Remove, contentDescription = stringResource(R.string.typing_count_lower_desc))
        }
        OutlinedTextField(
            value = text,
            onValueChange = { typed ->
                onText(typed.filterIndexed { at, c -> c.isDigit() || (c == '-' && at == 0 && range.first < 0) })
            },
            label = { Text(label) },
            singleLine = true,
            isError = parsed == null || parsed !in range,
            supportingText = if (parsed == null || parsed !in range) {
                { Text(stringResource(R.string.typing_count_invalid, range.first, range.last)) }
            } else {
                null
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f),
        )
        IconButton(
            onClick = { onText(((parsed ?: range.first) + 1).coerceIn(range).toString()) },
            enabled = parsed == null || parsed < range.last,
        ) {
            Icon(Icons.Outlined.Add, contentDescription = stringResource(R.string.typing_count_raise_desc))
        }
    }
}

/** One number to change, for a slip or a rank adjustment. */
@Composable
private fun CountDialog(
    title: String,
    label: String,
    value: Int,
    range: IntRange,
    onDismiss: () -> Unit,
    info: String? = null,
    onConfirm: (Int) -> Unit,
) {
    var text by remember(value) { mutableStateOf(value.toString()) }
    val parsed = text.trim().toIntOrNull()?.takeIf { it in range }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                info?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                CountStepper(text, { text = it }, label, range)
            }
        },
        confirmButton = {
            TextButton(enabled = parsed != null, onClick = { parsed?.let(onConfirm) }) {
                Text(stringResource(CommonR.string.common_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(CommonR.string.common_cancel)) }
        },
    )
}

/** Adds or edits one taught fix: both spellings and how many fixes it counts as. */
@Composable
private fun FixDialog(edit: FixEdit, onDismiss: () -> Unit, onConfirm: (String, String, Int) -> Unit) {
    var typed by remember(edit) { mutableStateOf(edit.typed) }
    var fixed by remember(edit) { mutableStateOf(edit.fixed) }
    var countText by remember(edit) { mutableStateOf(edit.count.toString()) }
    val range = 1..CorrectionMemory.MAX_COUNT
    val count = countText.trim().toIntOrNull()?.takeIf { it in range }
    val spellingsValid = CorrectionMemory.isPairValid(typed, fixed)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(if (edit.typed.isEmpty()) R.string.typing_learned_fix_add else R.string.typing_learned_fix_edit))
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = typed,
                    onValueChange = { typed = it.replace("\n", "") },
                    label = { Text(stringResource(R.string.typing_learned_fix_typed_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = fixed,
                    onValueChange = { fixed = it.replace("\n", "") },
                    label = { Text(stringResource(R.string.typing_learned_fix_fixed_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                // Silent while the fields are empty: a new dialog has nothing wrong yet.
                if (!spellingsValid && (typed.isNotBlank() && fixed.isNotBlank())) {
                    Text(
                        stringResource(R.string.typing_learned_fix_invalid),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                CountStepper(
                    countText,
                    { countText = it },
                    stringResource(R.string.typing_learned_fix_count_label),
                    range,
                )
                Text(
                    stringResource(R.string.typing_learned_fix_count_info),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = spellingsValid && count != null,
                onClick = { count?.let { onConfirm(typed, fixed, it) } },
            ) { Text(stringResource(CommonR.string.common_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(CommonR.string.common_cancel)) }
        },
    )
}

/**
 * Sets what the keyboard does with one correction. An existing one keeps its
 * spellings, since those are the correction; a new one asks for them.
 */
@Composable
private fun UndoneDialog(edit: UndoneEdit, onDismiss: () -> Unit, onConfirm: (String, String, UndoneStanding) -> Unit) {
    val adding = edit.typed.isEmpty()
    var typed by remember(edit) { mutableStateOf(edit.typed) }
    var fixed by remember(edit) { mutableStateOf(edit.fixed) }
    var standing by remember(edit) { mutableStateOf(edit.standing) }
    val spellingsValid = !adding || CorrectionMemory.isPairValid(typed, fixed)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (adding) R.string.typing_undone_add else R.string.typing_undone_edit)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (adding) {
                    OutlinedTextField(
                        value = typed,
                        onValueChange = { typed = it.replace("\n", "") },
                        label = { Text(stringResource(R.string.typing_learned_fix_typed_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = fixed,
                        onValueChange = { fixed = it.replace("\n", "") },
                        label = { Text(stringResource(R.string.typing_undone_fixed_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (!spellingsValid && typed.isNotBlank() && fixed.isNotBlank()) {
                        Text(
                            stringResource(R.string.typing_learned_fix_invalid),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                } else {
                    Text(undoneTitle(edit.typed, edit.fixed), style = MaterialTheme.typography.bodyLarge)
                }
                ChoiceControl(
                    options = listOf(
                        UndoneStanding.HANDICAP to stringResource(R.string.typing_undone_standing_handicap),
                        UndoneStanding.RETIRED to stringResource(R.string.typing_undone_standing_retired),
                        UndoneStanding.NEVER to stringResource(R.string.typing_undone_standing_never),
                    ),
                    selected = standing,
                    label = stringResource(R.string.typing_undone_standing_label),
                    detail = { option ->
                        ChoiceDetail(
                            stringResource(
                                when (option) {
                                    UndoneStanding.HANDICAP -> R.string.typing_undone_standing_handicap_desc
                                    UndoneStanding.RETIRED -> R.string.typing_undone_standing_retired_desc
                                    UndoneStanding.NEVER -> R.string.typing_undone_standing_never_desc
                                },
                            ),
                        )
                    },
                    onChange = { standing = it },
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = spellingsValid,
                onClick = {
                    if (adding) {
                        onConfirm(WordKey.of(typed.trim()), WordKey.of(fixed.trim()), standing)
                    } else {
                        onConfirm(edit.typed, edit.fixed, standing)
                    }
                },
            ) { Text(stringResource(CommonR.string.common_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(CommonR.string.common_cancel)) }
        },
    )
}

/** One slip in words, for this screen and the Statistics screen's signature slips. */
@Composable
internal fun habitLabel(habit: CorrectionMemory.Habit): String {
    fun shown(c: Char?): String = when (c) {
        null -> ""
        ' ' -> "␣"
        else -> c.toString()
    }
    return when (habit.kind) {
        CorrectionMemory.HabitKind.SUBSTITUTION ->
            stringResource(R.string.typing_habit_substitution, shown(habit.from), shown(habit.to))
        CorrectionMemory.HabitKind.MISSING -> stringResource(R.string.typing_habit_missing, shown(habit.to))
        CorrectionMemory.HabitKind.STRAY -> stringResource(R.string.typing_habit_stray, shown(habit.from))
        CorrectionMemory.HabitKind.SWAP ->
            stringResource(R.string.typing_habit_swap, shown(habit.from), shown(habit.to))
        CorrectionMemory.HabitKind.SPACE_SLIP -> stringResource(R.string.typing_habit_space_slip, shown(habit.from))
        CorrectionMemory.HabitKind.MISSED_SPACE -> stringResource(R.string.typing_habit_missed_space)
    }
}

/** One switch of the Cleaning links further group. */
private class LinkRewriteRow(
    val rewrite: LinkRewrite,
    @StringRes val title: Int,
    @StringRes val subtitle: Int,
    @StringRes val info: Int? = null,
    val level: SettingLevel = SettingLevel.STANDARD,
)

/** The group in screen order: what changes the link least first. */
private val LinkRewriteRows = listOf(
    LinkRewriteRow(LinkRewrite.YOUTUBE_SHORT, R.string.clipboard_link_youtube_short_title, R.string.clipboard_link_youtube_short_subtitle),
    LinkRewriteRow(LinkRewrite.YOUTUBE_SHORTS_AS_VIDEOS, R.string.clipboard_link_shorts_title, R.string.clipboard_link_shorts_subtitle),
    LinkRewriteRow(LinkRewrite.YOUTUBE_MUSIC_AS_YOUTUBE, R.string.clipboard_link_music_title, R.string.clipboard_link_music_subtitle),
    LinkRewriteRow(LinkRewrite.TWITTER_EMBEDS, R.string.clipboard_link_twitter_title, R.string.clipboard_link_twitter_subtitle),
    LinkRewriteRow(LinkRewrite.BLUESKY_EMBEDS, R.string.clipboard_link_bluesky_title, R.string.clipboard_link_bluesky_subtitle),
    LinkRewriteRow(
        LinkRewrite.READABLE, R.string.clipboard_link_readable_title, R.string.clipboard_link_readable_subtitle,
        R.string.clipboard_link_readable_info,
    ),
    LinkRewriteRow(
        LinkRewrite.FRAGMENT_TRACKERS, R.string.clipboard_link_fragment_title, R.string.clipboard_link_fragment_subtitle,
        R.string.clipboard_link_fragment_info, SettingLevel.ADVANCED,
    ),
    LinkRewriteRow(
        LinkRewrite.KNOWN_PAGES, R.string.clipboard_link_known_pages_title, R.string.clipboard_link_known_pages_subtitle,
        R.string.clipboard_link_known_pages_info,
    ),
    LinkRewriteRow(
        LinkRewrite.STRICT, R.string.clipboard_link_strict_title, R.string.clipboard_link_strict_subtitle,
        R.string.clipboard_link_strict_info, SettingLevel.ADVANCED,
    ),
)
