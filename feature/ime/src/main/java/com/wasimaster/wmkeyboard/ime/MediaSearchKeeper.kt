package com.wasimaster.wmkeyboard.ime

import androidx.compose.runtime.staticCompositionLocalOf
import com.wasimaster.wmkeyboard.core.tools.MediaCategories
import com.wasimaster.wmkeyboard.ime.ui.dynamicGrid
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** What the recent searches' chips show and do. */
internal class MediaSearchCallbacks(
    val state: StateFlow<RecentMediaSearches.Searches> = MutableStateFlow(RecentMediaSearches.Searches()),
    val onRun: (String) -> Unit = {},
    val onRemove: (String) -> Unit = {},
    val onClear: () -> Unit = {},
)

/**
 * Provided by the service as a local rather than passed down, as
 * KeyboardScreen takes no more parameters. The default shows nothing, for
 * previews and the theme sandbox.
 */
internal val LocalMediaSearches = staticCompositionLocalOf { MediaSearchCallbacks() }

/**
 * Decides which GIF and sticker searches are kept in [RecentMediaSearches] (#1659).
 *
 * The panels search on their own 450 ms after a key, so a word typed slowly is
 * searched for in pieces, and those are not kept. A search counts as run when
 * - Enter is pressed and the search starts ([onEnter]),
 * - a GIF or sticker it found is tapped to be sent ([onSent]), or
 * - it is run again from the list ([runAgain]).
 *
 * Only what was typed into the box counts. A category, a search a chip opened
 * the panel with, and either of those with more typed after it are left out,
 * because their words are a provider's or the app's. The [typed] text tells
 * them apart: whatever else fills the box doesn't match it, so a way in this
 * class has never heard of is left out too.
 */
internal class MediaSearchKeeper(
    private val scope: CoroutineScope,
    private val host: Host,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    /** What the keeper needs from the keyboard. Called on the main thread, but for [store]. */
    interface Host {
        val store: RecentMediaSearches
        val state: KeyboardUiState

        /** Nothing may be kept here: incognito, a private or password field, or before the first unlock. */
        val paused: Boolean
        fun haptic()

        /** Puts [query] in the open panel's box, puts its keys away and searches. */
        fun search(query: String)
    }

    /** By panel: the text its box held the last time it was typed into, if all of it was typed. */
    private val typed = HashMap<PanelMode, String>()

    /** One change at a time, in the order they were asked for. */
    private val changes = Mutex()

    val callbacks by lazy {
        MediaSearchCallbacks(state = host.store.state, onRun = ::runAgain, onRemove = ::forget, onClear = ::forgetAll)
    }

    /** A GIF or sticker panel is opening. */
    fun onPanelOpen() {
        host.store.load()
    }

    /** The box's text went from [before] to [after] by typing. */
    fun onTyped(before: String, after: String) {
        val panel = mediaPanel(host.state) ?: return
        val kept = typedText(typed[panel], before, after, mayKeep = !host.paused)
        if (kept == null) typed.remove(panel) else typed[panel] = kept
    }

    /** Enter was pressed in the box, and its search has been asked for. */
    fun onEnter() = keep(entered = true)

    /** A GIF or sticker in the grid was tapped to be sent. */
    fun onSent() = keep(entered = false)

    private fun runAgain(query: String) {
        val panel = mediaPanel(host.state) ?: return
        host.haptic()
        host.search(query)
        // It was typed when it was kept, so it can be added to like any other.
        if (host.paused) typed.remove(panel) else typed[panel] = query
        keep(entered = true)
    }

    private fun forget(query: String) {
        val panel = mediaPanel(host.state) ?: return
        host.haptic()
        change { it.remove(query, sticker = panel == PanelMode.STICKER) }
    }

    private fun forgetAll() {
        host.haptic()
        change { it.clear() }
    }

    private fun keep(entered: Boolean) {
        val state = host.state
        val panel = mediaPanel(state) ?: return
        val query = ranSearch(state, typed[panel], entered) ?: return
        if (host.paused) return
        change { it.record(query, sticker = panel == PanelMode.STICKER) }
    }

    private fun change(block: (RecentMediaSearches) -> Unit) {
        scope.launch {
            changes.withLock {
                withContext(io) { block(host.store) }
            }
        }
    }

    companion object {
        private fun mediaPanel(state: KeyboardUiState): PanelMode? =
            state.panel.takeIf { it == PanelMode.GIF || it == PanelMode.STICKER }

        /**
         * The box's text once it goes from [before] to [after], or null when
         * some of it wasn't typed. [typed] is the answer for [before]. Once
         * something else has filled the box, or anything was typed where
         * nothing may be kept, it has to be emptied before it counts again.
         */
        fun typedText(typed: String?, before: String, after: String, mayKeep: Boolean): String? =
            after.takeIf { mayKeep && (before.isBlank() || before == typed) }

        /**
         * The search that has been run in the open GIF or sticker panel, or
         * null. [typed] is its [typedText]. A tap in the grid needs the grid to
         * be what this search found, and not what an earlier one did. After
         * Enter ([entered]) it may still be loading, but a search that data
         * saving or a missing key held back has not been run.
         */
        fun ranSearch(state: KeyboardUiState, typed: String?, entered: Boolean): String? {
            val panel = mediaPanel(state) ?: return null
            val sticker = panel == PanelMode.STICKER
            // The Text chip draws the words in the box; it searches for nothing.
            if (dynamicGrid(state, sticker)) return null
            // Memes are searched for like GIFs. Any other chip is not a typed search.
            if (state.mediaCategory != null && state.mediaCategory != MediaCategories.MEMES) return null
            val query = state.mediaQuery.trim()
            if (query.isEmpty() || state.mediaQuery != typed) return null
            val ran = when (val grid = if (sticker) state.sticker else state.gif) {
                is MediaUi.Ready -> grid.query == query
                MediaUi.Loading -> entered
                is MediaUi.Error, is MediaUi.Metered, MediaUi.NeedKey -> false
            }
            return query.takeIf { ran }
        }

        /**
         * The [kept] searches to show under the open panel's search box, which
         * held [openedOn] when its keys came up: while it has the keys, and is
         * empty or still holds that. None in incognito or a password field,
         * and none on the Text chip, which searches for nothing. The search
         * already in the box is left out.
         */
        fun offered(state: KeyboardUiState, kept: RecentMediaSearches.Searches, openedOn: String): List<String> {
            val panel = mediaPanel(state) ?: return emptyList()
            if (!kept.on || state.captureTarget() != CaptureTarget.MEDIA_SEARCH) return emptyList()
            if (state.incognitoOn || state.secureField) return emptyList()
            val sticker = panel == PanelMode.STICKER
            val box = state.mediaQuery
            if (dynamicGrid(state, sticker) || (box.isNotBlank() && box != openedOn)) return emptyList()
            return kept.of(sticker).filterNot { it.equals(box.trim(), ignoreCase = true) }
        }
    }
}
