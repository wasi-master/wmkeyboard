package com.wasimaster.wmkeyboard.ime.browser

import android.content.Context
import com.wasimaster.wmkeyboard.core.settings.BrowserBookmark
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.Executors

/**
 * The browser's own files: the pages visited and the tabs that were open.
 * One for the process, so the settings page clearing the history and the
 * panel showing it look at the same list. Nothing of an incognito tab ever
 * comes here, and the folder is left out of Android's backups and the app's.
 */
object BrowserStore {

    /** Under `filesDir`. Named in the storage screen's list and the backup rules, so keep them in step. */
    const val DIR = "browser"
    private const val HISTORY_FILE = "history.tsv"
    const val TABS_FILE = "tabs.tsv"

    private val log = MutableStateFlow<List<HistoryEntry>>(emptyList())

    /** The pages visited, newest first. Empty until [load] has read the file. */
    val history: StateFlow<List<HistoryEntry>> = log.asStateFlow()

    /** One thread, so a write and the delete after it land in that order. */
    private val io = Executors.newSingleThreadExecutor { Thread(it, "browser-store").apply { isDaemon = true } }.asCoroutineDispatcher()
    private val scope = CoroutineScope(SupervisorJob() + io)

    private var loaded = false

    /** Counts the clearings, so a read that was under way during one does not bring the pages back. */
    private var clearings = 0

    private fun file(context: Context, name: String): File = File(File(context.filesDir, DIR), name)

    /** Reads the history once. Main thread; the file is read off it. */
    suspend fun load(context: Context) {
        if (loaded) return
        loaded = true
        val clearing = clearings
        val app = context.applicationContext ?: context
        val read = withContext(io) {
            runCatching { BrowserHistory.decode(file(app, HISTORY_FILE).readText()) }.getOrDefault(emptyList())
        }
        if (clearing != clearings) return
        // What was opened while the file was being read is newer than all of it.
        val since = log.value
        log.value = if (since.isEmpty()) read else since + read.filter { old -> since.none { it.url == old.url } }
    }

    fun visited(context: Context, url: String, title: String) =
        change(context) { BrowserHistory.visited(it, url, title, System.currentTimeMillis()) }

    fun titled(context: Context, url: String, title: String) = change(context) { BrowserHistory.titled(it, url, title) }

    fun forget(context: Context, url: String) = change(context) { list -> list.filterNot { it.url == url } }

    /** The whole history gone, from the list and the disk. */
    fun clearHistory(context: Context) {
        loaded = true
        clearings++
        log.value = emptyList()
        delete(context, HISTORY_FILE)
    }

    fun saveTabs(context: Context, tabs: List<SavedTab>) {
        if (tabs.isEmpty()) delete(context, TABS_FILE) else write(context, TABS_FILE, BrowserHistory.encodeTabs(tabs))
    }

    suspend fun loadTabs(context: Context): List<SavedTab> {
        val app = context.applicationContext ?: context
        return withContext(io) {
            runCatching { BrowserHistory.decodeTabs(file(app, TABS_FILE).readText()) }.getOrDefault(emptyList())
        }
    }

    /** [BrowserHistory.offers] over what is kept here, off the main thread. */
    suspend fun offers(typed: String, bookmarks: List<BrowserBookmark>, limit: Int): List<AddressOffer> {
        val entries = log.value
        return withContext(Dispatchers.Default) { BrowserHistory.offers(typed, bookmarks, entries, limit) }
    }

    private fun change(context: Context, edit: (List<HistoryEntry>) -> List<HistoryEntry>) {
        val before = log.value
        val after = edit(before)
        if (after == before) return
        log.value = after
        write(context, HISTORY_FILE, null)
    }

    /** Writes [text], or the history as it stands when the write comes up, so a burst of changes ends as the last one. */
    private fun write(context: Context, name: String, text: String?) {
        val app = context.applicationContext ?: context
        scope.launch {
            val content = text ?: BrowserHistory.encode(log.value)
            runCatching {
                val target = file(app, name)
                target.parentFile?.mkdirs()
                val fresh = File(target.path + ".new")
                fresh.writeText(content)
                if (!fresh.renameTo(target)) {
                    target.writeText(content)
                    fresh.delete()
                }
            }
        }
    }

    private fun delete(context: Context, name: String) {
        val app = context.applicationContext ?: context
        scope.launch { runCatching { file(app, name).delete() } }
    }
}
