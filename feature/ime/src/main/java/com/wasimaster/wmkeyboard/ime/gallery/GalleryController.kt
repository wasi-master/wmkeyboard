package com.wasimaster.wmkeyboard.ime.gallery

import android.content.ClipData
import android.content.ClipDescription
import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.wasimaster.wmkeyboard.app.GalleryPickActivity
import com.wasimaster.wmkeyboard.app.GalleryPermissionActivity
import com.wasimaster.wmkeyboard.app.GalleryWriteActivity
import com.wasimaster.wmkeyboard.app.StoragePermissionActivity
import com.wasimaster.wmkeyboard.core.media.GallerySaver
import com.wasimaster.wmkeyboard.core.media.gallery.AlbumKind
import com.wasimaster.wmkeyboard.core.media.gallery.GalleryAlbum
import com.wasimaster.wmkeyboard.core.media.gallery.GalleryFilter
import com.wasimaster.wmkeyboard.core.media.gallery.GalleryItem
import com.wasimaster.wmkeyboard.core.media.gallery.GalleryKind
import com.wasimaster.wmkeyboard.core.media.gallery.GalleryQuality
import com.wasimaster.wmkeyboard.core.media.gallery.GallerySentHistory
import com.wasimaster.wmkeyboard.core.media.gallery.GalleryStore
import com.wasimaster.wmkeyboard.core.media.gallery.MediaPrep
import com.wasimaster.wmkeyboard.core.media.gallery.NameMatch
import com.wasimaster.wmkeyboard.core.media.gallery.edit.EditHistory
import com.wasimaster.wmkeyboard.core.media.gallery.edit.PhotoEdit
import com.wasimaster.wmkeyboard.core.media.gallery.edit.PhotoEditRenderer
import com.wasimaster.wmkeyboard.core.media.gallery.edit.PhotoUpscale
import com.wasimaster.wmkeyboard.core.media.gallery.edit.StickerLayer
import com.wasimaster.wmkeyboard.core.media.gallery.edit.TextLayer
import com.wasimaster.wmkeyboard.core.settings.GalleryCaption
import com.wasimaster.wmkeyboard.core.settings.GalleryFallback
import com.wasimaster.wmkeyboard.core.settings.GallerySettings
import com.wasimaster.wmkeyboard.core.upscale.UpscaleKind
import com.wasimaster.wmkeyboard.core.upscale.Upscaler
import com.wasimaster.wmkeyboard.ime.ClipboardWriteGate
import com.wasimaster.wmkeyboard.ime.KeyboardClipboard
import com.wasimaster.wmkeyboard.ime.files.FilePickRequest
import com.wasimaster.wmkeyboard.ime.files.FilePicks
import com.wasimaster.wmkeyboard.ime.ui.gallery.trimGalleryImageMemory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import com.wasimaster.wmkeyboard.ime.gallery.immich.ImmichClient
import com.wasimaster.wmkeyboard.ime.gallery.immich.ImmichLibrary

/**
 * The keyboard half of the gallery tool (#708).
 *
 * Holds the panel's [GalleryUi]: the albums, the open album's rows paged in
 * from [GalleryStore], the selection, each picked photo's edit, and a send in
 * progress. Turns the panel's [GalleryAction]s into changes to that state,
 * into copies made by [MediaPrep], and into commits through the [Host]. Owned
 * by the service and built on first use; nothing here runs until the panel is
 * opened or a picker hands something back.
 */
internal class GalleryController(
    private val context: Context,
    private val scope: CoroutineScope,
    private val host: Host,
) {

    /** What the controller needs from the service, which owns the field and the keyboard's state. */
    interface Host {
        val settings: GallerySettings
        fun updateSettings(change: (GallerySettings) -> GallerySettings)
        fun haptic()

        /** Whether the field is incognito: nothing is remembered from it. */
        fun incognito(): Boolean

        /** Which field is open now, to stop a send that outlives it. */
        fun field(): FieldKey?

        /** The MIME types the open field takes through the keyboard. */
        fun acceptedMimes(): List<String>

        /** Puts [file] into the field. False when the field would not take it. */
        fun commit(file: File, mime: String): Boolean
        fun insertText(text: String)
        fun openCamera()
        fun closePanel()
        fun openSettings()
        fun beginText(entry: GalleryTextEntry)
        fun endText()
        fun currentText(): GalleryTextEntry?
        fun saveToGallery(file: File, mime: String)

        /** The picks to the Send files tool (#729), as prepared copies with their types; it opens its panel. */
        fun sendAsLink(files: List<Pair<File, String>>)
        fun stickers(): List<StickerChoice>

        /** A FileProvider URI for a copy in the media cache, for share and copy. */
        fun fileUri(file: File): Uri?

        /** Whether the gallery panel is on screen now. */
        fun galleryShown(): Boolean = true

        /** Whether the gallery is the panel that is up, be the keyboard on screen yet or not. */
        fun galleryPanelUp(): Boolean = galleryShown()

        /** [failed] pictures did not reach Immich with nobody watching the panel ([refused]: the key). */
        fun uploadFailedNotice(failed: Int, refused: Boolean) {}

        /** Off Wi-Fi with the Immich data-saving setting on, or data saving on (#1374). */
        fun immichSavingData(): Boolean = false

        /** [send] on the keyboard's share sheet, or Android's when that is off (#970). True when one opened. */
        fun share(send: Intent): Boolean

        /** Whether photos can be searched by what they show: search by meaning on, its pictures model here. */
        fun photoSearchReady(): Boolean

        /**
         * Brings the photos' index up to [photos] in the background, a few at
         * a time; an empty list drops it. Never on the typing path.
         */
        fun indexPhotos(photos: List<GalleryItem>)

        /** The ids of the indexed photos that show what [query] says, best first, on the main thread. */
        fun searchPhotos(query: String, onHits: (List<Long>) -> Unit)
    }

    /** One field: the app it is in and its id, which together outlive a keyboard restart. */
    data class FieldKey(val packageName: String?, val fieldId: Int?)

    private val app = context.applicationContext
    private val _state = MutableStateFlow(GalleryUi())
    val state: StateFlow<GalleryUi> = _state

    val callbacks = GalleryCallbacks(state = state, onAction = ::dispatch, stickers = { host.stickers() })

    private val history by lazy { GallerySentHistory.get(app) }
    private var observer: ContentObserver? = null
    private var loadJob: Job? = null
    private var albumsJob: Job? = null
    private var refreshJob: Job? = null
    private var sendJob: Job? = null
    private var noticeJob: Job? = null
    private var indexJob: Job? = null
    private var searchJob: Job? = null
    private var upscaleJob: Job? = null
    private val names = NameSearch(scope)
    private var open = false

    /** The field the picks were made for; a different one drops them. */
    private var lastField: FieldKey? = null

    /** Kept across one close: the camera tile closes the panel and its photo comes back to the same picks. */
    private var keepPicksOnClose = false

    /** Files the Ask fallback is holding while the user chooses. */
    private var refused: List<MediaPrep.Prepared> = emptyList()
    private var refusedCaption: String = ""

    /** Ids for picker results and new layers; negative for picks so they never meet a library row's id. */
    private var nextPickId = -1L
    private var nextLayerId = 1L

    // ---- Lifecycle --------------------------------------------------------

    fun onPanelOpen() {
        open = true
        noteField()
        val s = host.settings
        _state.update {
            it.copy(
                columns = s.columns,
                quality = if (it.selection.isEmpty()) s.quality else it.quality,
                expanded = s.startExpanded,
                albumsOpen = false,
                viewer = null,
                editor = null,
                peek = null,
                sendMenuOpen = false,
                searchAvailable = host.photoSearchReady(),
                search = null,
                searchNames = s.searchNames,
                albumQuery = null,
                immich = ImmichLibrary.configured(s),
                immichDelete = ImmichLibrary.configured(s) && s.immichAllowDelete,
                immichLean = refreshLean(),
                confirmDelete = null,
            ).openedAt(remember = s.rememberAlbum)
        }
        // The server may have new pictures since the panel last opened.
        ImmichLibrary.forget()
        refreshField()
        refreshAccess(reload = true)
        if (observer == null) {
            observer = GalleryStore.watch(app) { scheduleRefresh() }
        }
        GalleryPickActivity.consume().takeIf { it.isNotEmpty() }?.let(::addPicked)
    }

    /** Whether the Immich server is to be spared the network now (#1374); tells the library too. */
    private fun refreshLean(): Boolean {
        ImmichLibrary.attach(app)
        val lean = ImmichLibrary.configured(host.settings) && host.immichSavingData()
        ImmichLibrary.lean = lean
        return lean
    }

    /** An Immich picture comes down whole: not saving data, or Original asked for on purpose (#1374). */
    private fun fullOriginal(quality: GalleryQuality): Boolean = !refreshLean() || quality == GalleryQuality.ORIGINAL

    /** The keyboard's service is ending, with the panel open perhaps: the system must not keep this. */
    fun onDestroy() = stopWatching()

    private fun stopWatching() {
        observer?.let { GalleryStore.stopWatching(app, it) }
        observer = null
    }

    fun onPanelClose() {
        open = false
        endTextIfAny()
        stopWatching()
        loadJob?.cancel()
        refreshJob?.cancel()
        indexJob?.cancel()
        searchJob?.cancel()
        names.stop()
        val keep = keepPicksOnClose
        keepPicksOnClose = false
        _state.update {
            it.copy(
                viewer = null,
                editor = null,
                peek = null,
                albumsOpen = false,
                sendMenuOpen = false,
                askFallback = 0,
                notice = null,
                forLink = keep && it.forLink,
                search = null,
                albumQuery = null,
                selection = if (keep || it.sending != null) it.selection else emptyList(),
                edits = if (keep || it.sending != null) it.edits else emptyMap(),
                caption = if (keep) it.caption else "",
            )
        }
    }

    /**
     * Back from somewhere: a grant answered, or a system picker. Picks made
     * with the panel up join the selection; with it down (a Play build, where
     * the tool is the picker) they go straight out.
     */
    fun onKeyboardShown() {
        noteField()
        if (open) {
            refreshField()
            refreshAccess(reload = _state.value.access == GalleryStore.Access.NONE)
            // The panel stayed up through a hide, which [onFinish] stopped watching for:
            // what the library gained meanwhile shows now.
            if (observer == null && host.galleryPanelUp()) {
                observer = GalleryStore.watch(app) { scheduleRefresh() }
                scheduleRefresh()
            }
        }
        val picks = GalleryPickActivity.consume()
        if (picks.isEmpty()) return
        if (open) addPicked(picks) else sendPicked(picks)
    }

    /**
     * Picks made for one field do not carry over to another. Coming back from
     * a picker or a grant is the same field again, so those keep them.
     */
    private fun noteField() {
        val now = host.field()
        if (lastField != null && now != lastField) onFieldChanged()
        lastField = now
    }

    private fun onFieldChanged() {
        if (_state.value.sending != null) return
        _state.update { it.copy(selection = emptyList(), edits = emptyMap(), caption = "", askFallback = 0) }
        refused = emptyList()
    }

    /** The keyboard is going away, the panel closed or not: nobody sees the library change until it is back. */
    fun onFinish() {
        stopWatching()
        refreshJob?.cancel()
        scope.launch(Dispatchers.IO) { MediaPrep.sweep(app) }
    }

    private fun refreshField() {
        val accepted = host.acceptedMimes()
        fun takes(mime: String) = accepted.any { ClipDescription.compareMimeTypes(mime, it) }
        _state.update {
            it.copy(fieldTakesImages = takes("image/jpeg") || takes("image/png"), fieldTakesVideos = takes("video/mp4"))
        }
    }

    private fun refreshAccess(reload: Boolean) {
        val access = GalleryStore.access(app)
        val withheld = host.settings.showVideos && GalleryStore.videosWithheld(app)
        // Videos granted on their own leave the access as it was, and still reload.
        val changed = access != _state.value.access || withheld != _state.value.videosWithheld
        _state.update { it.copy(access = access, videosWithheld = withheld) }
        // An Immich server browses without the phone's photo permission (#1205).
        val remote = ImmichLibrary.configured(host.settings)
        if ((access != GalleryStore.Access.NONE || remote) && (reload || changed)) {
            loadAlbums(restore = true)
            load(reset = true)
        }
        if (reload || changed) indexPhotos(access)
    }

    // ---- Search ------------------------------------------------------------

    /**
     * Hands the newest photos to the index, which embeds the ones it has not
     * seen. Without the permission the index is dropped: what it holds was
     * read under a grant that is gone.
     */
    private fun indexPhotos(access: GalleryStore.Access) {
        if (!host.photoSearchReady()) return
        indexJob?.cancel()
        if (access == GalleryStore.Access.NONE) {
            host.indexPhotos(emptyList())
            return
        }
        indexJob = scope.launch {
            val photos = withContext(Dispatchers.IO) {
                GalleryStore.page(
                    app, GalleryAlbum.Recents, GalleryFilter.PHOTOS, 0, INDEX_LIMIT, false, emptyList(),
                    host.settings.hiddenFolders,
                )
            }
            host.indexPhotos(photos)
        }
    }

    /** The album list's search while that is open (#1638), else the photos'. */
    private fun searchFocus() {
        val s = _state.value
        if (!s.canSearch) return
        val field = if (s.albumsOpen) GalleryTextField.ALBUMS else GalleryTextField.SEARCH
        host.beginText(GalleryTextEntry(field, s.headerQuery.orEmpty()))
    }

    /** A search box gives the keys back; what it searched for stays. */
    private fun endSearchTyping() {
        if (host.currentText()?.field?.isSearch == true) host.endText()
    }

    /** Whether Back has a search to leave before the panel: [onSearchBack]. Not under the viewer or the editor. */
    val searchUp: Boolean
        get() {
            val s = _state.value
            return s.viewer == null && s.editor == null &&
                (host.currentText()?.field?.isSearch == true || s.headerQuery != null)
        }

    /** Back in a search: the box gives the keys back first, then the search goes. */
    fun onSearchBack() {
        if (host.currentText()?.field?.isSearch == true) host.endText() else dispatch(GalleryAction.ClearSearch)
    }

    /** What the album list is searched for: it narrows as it is typed, with nothing to wait for. */
    private fun setAlbumQuery(text: String) {
        val query = text.replace('\n', ' ').take(SEARCH_MAX)
        _state.update { it.copy(albumQuery = query.takeIf(String::isNotBlank)) }
    }

    private fun clearAlbumSearch() {
        if (host.currentText()?.field == GalleryTextField.ALBUMS) host.endText()
        _state.update { it.copy(albumQuery = null) }
    }

    /** Whether [query] says enough to look for. One letter means nothing, but is in plenty of names. */
    private fun searchable(query: String, by: GallerySearchBy): Boolean =
        by == GallerySearchBy.NAME || query.trim().length >= MIN_SEARCH

    /**
     * A query typed: answered once the typing pauses. Too short to mean
     * anything, the album's grid stays.
     */
    private fun setQuery(text: String) {
        val query = text.replace('\n', ' ').take(SEARCH_MAX)
        if (query.isBlank()) {
            clearSearch()
            return
        }
        val by = _state.value.searchBy
        // A space after the last word changes nothing.
        if (by == GallerySearchBy.NAME && names.asked == nameQuery(query)) {
            _state.update { it.copy(search = it.search?.copy(query = query)) }
            return
        }
        val ask = searchable(query, by)
        _state.update { s ->
            val was = s.search
            s.copy(
                search = GallerySearch(
                    query, pending = ask, showing = was?.showing == true, by = by, answered = was?.answered.orEmpty(),
                    // Until the answer comes the grid is as it was, empty or not.
                    failed = was?.failed == true,
                ),
            )
        }
        if (ask) ask(query, NAME_DEBOUNCE_MS)
    }

    /** Sends the search in [GalleryUi.search] to what answers it; the index does its own waiting. */
    private fun ask(query: String, wait: Long) {
        searchJob?.cancel()
        when (_state.value.searchBy) {
            GallerySearchBy.MEANING -> {
                names.stop()
                host.searchPhotos(query) { ids -> showResults(query, ids) }
            }
            GallerySearchBy.NAME -> askNames(query, wait, PAGE)
        }
    }

    /**
     * The same words looked for another way, or somewhere else. The grid is
     * emptied first, since what is on it does not answer that.
     */
    private fun askAgain(query: String) {
        names.stop()
        searchJob?.cancel()
        loadJob?.cancel()
        val by = _state.value.searchBy
        val ask = searchable(query, by)
        _state.update {
            it.copy(
                items = emptyList(),
                endReached = false,
                loading = ask,
                search = GallerySearch(query, pending = ask, showing = ask, by = by),
            )
        }
        if (ask) ask(query, 0) else load(reset = true)
    }

    private fun searchBy(by: GallerySearchBy) {
        if (by == _state.value.searchBy) return
        val byName = by == GallerySearchBy.NAME
        _state.update { it.copy(searchNames = byName) }
        host.updateSettings { it.copy(searchNames = byName) }
        _state.value.search?.let { askAgain(it.query) }
    }

    /** The search by name in the whole library, or the whole Immich timeline, instead of the open album. */
    private fun searchEverywhere() {
        val s = _state.value
        val query = s.search?.query ?: return
        val kind = if (ImmichLibrary.isRemote(s.album)) AlbumKind.IMMICH else AlbumKind.RECENTS
        val whole = s.albums.firstOrNull { it.kind == kind } ?: return
        _state.update { it.copy(album = whole) }
        rememberAlbum(whole)
        askAgain(query)
    }

    private fun nameQuery(query: String): NameQuery {
        val s = _state.value
        return NameQuery(query.trim(), s.album.key, s.filter)
    }

    /** Looks for [query] in the open album's file names (#1638), and shows the first [limit] files found. */
    private fun askNames(query: String, wait: Long, limit: Int) {
        val album = _state.value.album
        val asked = nameQuery(query)
        names.start(
            query = asked,
            wait = wait,
            limit = limit,
            find = { wanted -> findNames(asked, album, wanted) },
            ready = { awaitGrid() },
            onPage = { showNames(asked, it, first = true) },
        )
    }

    /** Every file [asked] finds, off the main thread. */
    private fun findNames(asked: NameQuery, album: GalleryAlbum, wanted: () -> Boolean): NameResults {
        val s = host.settings
        if (ImmichLibrary.isRemote(album)) return ImmichLibrary.named(s, album, asked.filter, asked.words)
        val sent = if (album.kind == AlbumKind.SENT) sentIds() else emptyList()
        val ids = GalleryStore.idsNamed(
            app, NameMatch(asked.words), album, asked.filter, s.showVideos, sent, s.hiddenFolders, wanted,
        )
        return PhoneNames(ids) { GalleryStore.byIds(app, it) }
    }

    private fun showNames(asked: NameQuery, page: Result<NamePage>, first: Boolean) {
        page.onSuccess { found -> _state.update { it.withNames(asked, found, first) } }
            .onFailure { e ->
                immichFailed(e)
                _state.update { it.withoutNames(asked, first) }
            }
    }

    /** The grid wants more of what a search by name found. */
    private fun moreNames() {
        val s = _state.value
        val asked = names.asked ?: return
        if (s.loading || s.endReached || s.search?.pending == true || !s.asks(asked)) return
        val reading = names.more(PAGE) { showNames(asked, it, first = false) }
        if (reading) _state.update { it.copy(loading = true) }
    }

    /**
     * The phone's library changed under a search by name: looked through
     * again, as far down as the grid has got, with the page it was fetching
     * if it was. A server's answer stands.
     */
    private fun refreshNames() {
        if (ImmichLibrary.isRemote(_state.value.album)) return
        searchJob?.cancel()
        searchJob = scope.launch {
            awaitGrid()
            val s = _state.value
            val search = s.search ?: return@launch
            if (search.by != GallerySearchBy.NAME) return@launch
            askNames(search.query, 0, maxOf(PAGE, s.items.size + if (s.loading) PAGE else 0))
        }
    }

    /** Waits for the viewer to close when it is paging through the grid's rows: they do not change under it. */
    private suspend fun awaitGrid() {
        _state.first { it.viewer == null || it.viewer.fromSelection }
    }

    private fun showResults(query: String, ids: List<Long>) {
        val asked = _state.value.search
        if (asked?.query != query || asked.by != GallerySearchBy.MEANING) return
        searchJob?.cancel()
        loadJob?.cancel()
        searchJob = scope.launch {
            // In the order the index ranked them; a photo deleted since it
            // was indexed is left out.
            val found = withContext(Dispatchers.IO) { GalleryStore.byIds(app, ids) }
            awaitGrid()
            _state.update { s ->
                val current = s.search
                if (current == null || current.query != query || current.by != GallerySearchBy.MEANING) {
                    s
                } else {
                    s.copy(
                        items = found,
                        loading = false,
                        endReached = true,
                        search = current.copy(pending = false, showing = true),
                    )
                }
            }
        }
    }

    /** Back to the album as it was. */
    private fun clearSearch() {
        val was = _state.value.search ?: return
        searchJob?.cancel()
        names.stop()
        _state.update {
            it.copy(
                search = null,
                loading = it.loading && !was.showing,
                items = if (was.showing) emptyList() else it.items,
                endReached = if (was.showing) false else it.endReached,
            )
        }
        if (was.showing) load(reset = true)
    }

    private fun scheduleRefresh() {
        refreshJob?.cancel()
        refreshJob = scope.launch {
            // A burst of changes (a sync, a burst shot) is one refresh.
            delay(REFRESH_DEBOUNCE_MS)
            loadAlbums(restore = false)
            load(reset = true, keepCount = true)
        }
    }

    // ---- Loading -----------------------------------------------------------

    private fun sentIds(): List<Long> = if (host.settings.keepHistory) history.ids() else emptyList()

    private fun loadAlbums(restore: Boolean) {
        albumsJob?.cancel()
        val opened = _state.value.album.key
        albumsJob = scope.launch {
            val videos = host.settings.showVideos
            val sent = withContext(Dispatchers.IO) { sentIds() }
            val hidden = host.settings.hiddenFolders
            val local = if (_state.value.access == GalleryStore.Access.NONE) {
                emptyList()
            } else {
                withContext(Dispatchers.IO) { GalleryStore.albums(app, videos, sent, hidden) }
            }
            // The Immich server's timeline and albums after the phone's (#1205);
            // a server that cannot be reached leaves the phone's alone, and says so.
            val gallery = host.settings
            val remote = if (!ImmichLibrary.configured(gallery)) {
                emptyList()
            } else {
                withContext(Dispatchers.IO) { runCatching { ImmichLibrary.albums(gallery) } }
                    .onFailure { e -> immichFailed(e) }
                    .getOrDefault(emptyList())
            }
            val albums = local + remote
            val remembered = host.settings.lastAlbum.takeIf { restore && host.settings.rememberAlbum && it.isNotEmpty() }
            val before = _state.value.album.key
            _state.update { s ->
                // An album picked while these were read is the one to stay on.
                s.withAlbums(albums, remote.firstOrNull(), remembered.takeIf { s.album.key == opened }).copy(sentIds = sent.toHashSet())
            }
            val now = _state.value
            val asked = names.asked
            if (asked != null && now.search != null && asked.album != now.album.key) {
                // Access to the phone's photos went while they were searched: the server's are searched instead.
                askAgain(now.search.query)
            } else if (now.album.key != before || (restore && now.items.isEmpty())) {
                // The page asked for with the albums was the album's before
                // them, and may have come first, or been dropped as stale.
                load(reset = true)
            }
        }
    }

    private fun load(reset: Boolean, keepCount: Boolean = false) {
        val s = _state.value
        val remote = ImmichLibrary.isRemote(s.album)
        if (s.access == GalleryStore.Access.NONE && !remote) return
        // Search results hold the grid; the album comes back when they go.
        if (s.search?.showing == true) {
            when {
                s.search.by != GallerySearchBy.NAME -> Unit
                reset -> refreshNames()
                else -> moreNames()
            }
            return
        }
        if (!reset && (s.loading || s.endReached)) return
        loadJob?.cancel()
        val offset = if (reset) 0 else s.items.size
        val limit = if (reset && keepCount) maxOf(PAGE, s.items.size) else PAGE
        val album = s.album
        val filter = s.filter
        _state.update { it.copy(loading = true) }
        loadJob = scope.launch {
            val videos = host.settings.showVideos
            val sent = if (album.kind == AlbumKind.SENT) withContext(Dispatchers.IO) { sentIds() } else emptyList()
            val gallery = host.settings
            val page = if (remote) {
                withContext(Dispatchers.IO) { runCatching { ImmichLibrary.page(gallery, album, filter, offset, limit) } }
                    .onFailure { e -> immichFailed(e) }
                    // A page that failed ends the grid there rather than asking again on every scroll.
                    .getOrDefault(emptyList())
            } else {
                withContext(Dispatchers.IO) {
                    GalleryStore.page(app, album, filter, offset, limit, videos, sent, host.settings.hiddenFolders)
                }
            }
            _state.update {
                if (it.album.key != album.key || it.filter != filter || it.search?.showing == true) return@update it
                // A pick that is in the page takes its fresh row, so a photo
                // changed on disk (replaced from the editor) shows as it is now.
                val fresh = page.associateBy { row -> row.id }
                it.copy(
                    items = if (reset) page else it.items + page,
                    loading = false,
                    endReached = page.size < limit,
                    selection = it.selection.map { sel -> fresh[sel.id] ?: sel },
                )
            }
        }
    }

    // ---- Actions -----------------------------------------------------------

    @Suppress("detekt.CyclomaticComplexMethod", "detekt.LongMethod")
    private fun dispatch(action: GalleryAction) {
        when (action) {
            GalleryAction.AskPermission -> startScreen(Intent(app, GalleryPermissionActivity::class.java))
            // With no library grant this button promised the picker that needs
            // none, so that is what it opens, not a second grant to ask for.
            GalleryAction.PickWithSystem -> if (_state.value.access == GalleryStore.Access.NONE) {
                startScreen(GalleryPickActivity.intent(app, files = false, limit = room()))
            } else {
                pick(FilePickRequest.GalleryMedia(room()))
            }
            GalleryAction.PickFiles -> pick(FilePickRequest.GalleryFiles(room()))
            GalleryAction.OpenCamera -> {
                keepPicksOnClose = true
                host.openCamera()
            }
            GalleryAction.OpenSettings -> host.openSettings()

            is GalleryAction.OpenAlbum -> {
                dropSearch()
                _state.update {
                    it.copy(album = action.album, albumsOpen = false, items = emptyList(), endReached = false)
                }
                rememberAlbum(action.album)
                load(reset = true)
            }
            GalleryAction.ToggleAlbums -> {
                clearAlbumSearch()
                _state.update { it.copy(albumsOpen = !it.albumsOpen) }
            }
            is GalleryAction.SortAlbums -> host.updateSettings { it.copy(albumSort = action.sort) }
            is GalleryAction.SetFilter -> setFilter(action.filter)
            GalleryAction.LoadMore -> load(reset = false)
            is GalleryAction.SetColumns -> {
                val c = action.columns.coerceIn(GallerySettings.MIN_COLUMNS, GallerySettings.MAX_COLUMNS)
                if (c == _state.value.columns) return
                _state.update { it.copy(columns = c) }
                host.updateSettings { it.copy(columns = c) }
            }
            GalleryAction.ToggleExpanded -> _state.update { it.copy(expanded = !it.expanded) }
            is GalleryAction.SetExpanded -> _state.update { it.copy(expanded = action.on) }
            is GalleryAction.Peek -> _state.update { it.copy(peek = action.item) }
            GalleryAction.SearchFocus -> searchFocus()
            is GalleryAction.SearchBy -> searchBy(action.by)
            GalleryAction.SearchEverywhere -> searchEverywhere()
            GalleryAction.ClearSearch -> if (_state.value.albumsOpen) {
                clearAlbumSearch()
            } else {
                endSearchTyping()
                clearSearch()
            }

            is GalleryAction.Toggle -> toggle(action.item)
            is GalleryAction.SelectRange -> selectRange(action.items, action.select)
            is GalleryAction.Remove -> remove(action.id)
            is GalleryAction.Move -> _state.update { s ->
                if (action.from !in s.selection.indices || action.to !in s.selection.indices) {
                    s
                } else {
                    s.copy(selection = s.selection.toMutableList().apply { add(action.to, removeAt(action.from)) })
                }
            }
            GalleryAction.ClearSelection -> {
                host.haptic()
                _state.update { it.copy(selection = emptyList(), edits = emptyMap(), sendMenuOpen = false) }
            }

            is GalleryAction.OpenViewer -> {
                // The viewer takes the whole sheet, and a search typed under it would not be seen.
                endSearchTyping()
                _state.update {
                    it.copy(viewer = ViewerUi(fromSelection = action.fromSelection, index = action.index), peek = null)
                }
            }
            is GalleryAction.ViewerPage -> _state.update { it.copy(viewer = it.viewer?.copy(index = action.index)) }
            GalleryAction.ViewerChrome -> _state.update { s -> s.copy(viewer = s.viewer?.let { v -> v.copy(chrome = !v.chrome) }) }
            GalleryAction.ViewerMute -> _state.update { s -> s.copy(viewer = s.viewer?.let { v -> v.copy(muted = !v.muted) }) }
            GalleryAction.ViewerInfo -> _state.update { s -> s.copy(viewer = s.viewer?.let { v -> v.copy(infoOpen = !v.infoOpen) }) }
            is GalleryAction.CopyPath -> {
                host.haptic()
                // Kept off the system clipboard while copies are private, like any other text.
                KeyboardClipboard.copy(app, action.path)
                notice(GalleryNotice.Kind.PATH_COPIED)
            }
            GalleryAction.CloseViewer -> {
                endTextIfAny()
                _state.update { it.copy(viewer = null, confirmDelete = null) }
            }
            is GalleryAction.AskDeleteRemote -> if (action.item.isRemote && _state.value.immichDelete) {
                host.haptic()
                _state.update { it.copy(confirmDelete = action.item) }
            }
            is GalleryAction.DeleteRemote -> deleteRemote(action.confirm)

            is GalleryAction.SetQuality -> _state.update { it.copy(quality = action.quality) }
            GalleryAction.CaptionFocus -> {
                if (host.settings.caption == GalleryCaption.OFF) return
                host.beginText(GalleryTextEntry(GalleryTextField.CAPTION, _state.value.caption))
            }
            GalleryAction.TextDone -> host.currentText()?.let(::onTextEnter) ?: endTextIfAny()
            is GalleryAction.Send -> send(action.mode)
            is GalleryAction.SendMenu -> _state.update { it.copy(sendMenuOpen = action.open) }
            is GalleryAction.FallbackChoice -> fallbackChoice(action.share)
            GalleryAction.NoticeDismiss -> _state.update { it.copy(notice = null) }

            is GalleryAction.OpenEditor -> openEditor(action.id)
            GalleryAction.CloseEditor -> {
                endTextIfAny()
                upscaleJob?.cancel()
                _state.update { it.copy(editor = null) }
            }
            is GalleryAction.Tool -> {
                endTextIfAny()
                editor { it.copy(tool = action.tool, selectedLayer = null) }
            }
            is GalleryAction.EditPreview -> history { it.preview(action.edit) }
            is GalleryAction.EditCommit -> history { it.push(action.edit) }
            GalleryAction.Undo -> history { it.undone() }
            GalleryAction.Redo -> history { it.redone() }
            GalleryAction.ResetEdit -> {
                host.haptic()
                history { it.push(PhotoEdit.NONE) }
            }
            is GalleryAction.Brush -> editor { it.copy(brush = action.brush) }
            is GalleryAction.BrushColor -> {
                editor { it.copy(color = action.color) }
                recolourSelectedLayer(action.color)
            }
            is GalleryAction.BrushSize -> editor { it.copy(brushSize = action.size) }
            is GalleryAction.Aspect -> editor { it.copy(aspect = action.aspect) }
            is GalleryAction.Knob -> editor { it.copy(knob = action.knob) }
            is GalleryAction.AddText -> addText(action.x, action.y)
            is GalleryAction.TypeLayer -> typeLayer(action.id)
            is GalleryAction.SelectLayer -> editor { it.copy(selectedLayer = action.id) }
            is GalleryAction.DeleteLayer -> deleteLayer(action.id)
            is GalleryAction.LayerStyle -> {
                editor { it.copy(textStyle = action.style) }
                editLayer { it.copy(style = action.style) }
            }
            is GalleryAction.LayerAlign -> {
                editor { it.copy(textAlign = action.align) }
                editLayer { it.copy(align = action.align) }
            }
            is GalleryAction.AddSticker -> addSticker(action.path, action.emoji)
            is GalleryAction.Compare -> editor { it.copy(comparing = action.on) }
            is GalleryAction.SaveMenu -> editor { it.copy(saveMenuOpen = action.open) }
            is GalleryAction.SaveEdit -> saveEdit(action.replace)
            is GalleryAction.UpscaleArt -> editor { it.copy(upscaleArt = action.art, upscaleFailed = false) }
            is GalleryAction.Upscale -> upscale(action.factor)
            GalleryAction.CancelUpscale -> upscaleJob?.cancel()
        }
    }

    /** An album picked mid-search, or a filter: the search goes, and the pick loads as usual. */
    private fun dropSearch() {
        endSearchTyping()
        searchJob?.cancel()
        names.stop()
        _state.update { it.copy(search = null, albumQuery = null) }
    }

    /** A search by file name keeps its words under another filter; any other search ends. */
    private fun setFilter(filter: GalleryFilter) {
        val s = _state.value
        if (filter == s.filter) return
        val byName = s.search?.takeIf { it.by == GallerySearchBy.NAME }
        if (byName != null) {
            _state.update { it.copy(filter = filter) }
            askAgain(byName.query)
            return
        }
        dropSearch()
        _state.update { it.copy(filter = filter, items = emptyList(), endReached = false) }
        load(reset = true)
    }

    private fun rememberAlbum(album: GalleryAlbum) {
        if (host.settings.rememberAlbum) host.updateSettings { it.copy(lastAlbum = album.key) }
    }

    private fun startScreen(intent: Intent) {
        runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    /** The file manager in place of this panel, which comes back with its picks when it does; or Android's picker. */
    private fun pick(request: FilePickRequest) {
        keepPicksOnClose = FilePicks.panelReady()
        runCatching { FilePicks.open(app, request) }
    }

    /** How many more fit in the selection; at least one, so a picker always opens. */
    private fun room(): Int = (host.settings.maxSelection - _state.value.selection.size).coerceAtLeast(1)

    // ---- Selection ----------------------------------------------------------

    private fun toggle(item: GalleryItem) {
        val s = _state.value
        if (s.selection.any { it.id == item.id }) {
            remove(item.id)
            return
        }
        if (s.selection.size >= host.settings.maxSelection) {
            notice(GalleryNotice.Kind.LIMIT, host.settings.maxSelection)
            return
        }
        if (host.settings.haptics) host.haptic()
        _state.update { it.copy(selection = it.selection + item) }
        if (item.isVideo && !s.fieldTakesVideos && s.fieldTakesImages) notice(GalleryNotice.Kind.NO_VIDEOS)
    }

    private fun selectRange(items: List<GalleryItem>, select: Boolean) {
        val max = host.settings.maxSelection
        var hitLimit = false
        _state.update { s ->
            val ids = s.selectedIds
            if (select) {
                val adding = items.filter { it.id !in ids }
                val fits = (max - s.selection.size).coerceAtLeast(0)
                if (adding.size > fits) hitLimit = true
                s.copy(selection = s.selection + adding.take(fits))
            } else {
                val gone = items.mapTo(HashSet()) { it.id }
                s.copy(selection = s.selection.filterNot { it.id in gone }, edits = s.edits - gone)
            }
        }
        if (hitLimit) notice(GalleryNotice.Kind.LIMIT, max)
    }

    private fun remove(id: Long) {
        if (host.settings.haptics) host.haptic()
        _state.update { s ->
            val selection = s.selection.filterNot { it.id == id }
            s.copy(
                selection = selection,
                edits = s.edits - id,
                // Paging the selection, the viewer stays on a real page.
                viewer = s.viewer?.let { v ->
                    if (!v.fromSelection) v else if (selection.isEmpty()) null else v.copy(index = v.index.coerceAtMost(selection.lastIndex))
                },
                editor = s.editor?.takeIf { it.itemId != id },
                sendMenuOpen = s.sendMenuOpen && selection.isNotEmpty(),
            )
        }
    }

    /** Picks from a system picker, joining the selection as items of their own. */
    private fun addPicked(picks: List<GalleryPickActivity.Picked>) {
        val items = picks.map(::itemOf)
        val max = host.settings.maxSelection
        val fits = (max - _state.value.selection.size).coerceAtLeast(0)
        _state.update { it.copy(selection = it.selection + items.take(fits)) }
        if (items.size > fits) notice(GalleryNotice.Kind.LIMIT, max)
    }

    private fun itemOf(p: GalleryPickActivity.Picked): GalleryItem {
        val kind = when {
            p.mime == "image/gif" -> GalleryKind.GIF
            p.mime.startsWith("video/") -> GalleryKind.VIDEO
            else -> GalleryKind.IMAGE
        }
        return GalleryItem(
            id = nextPickId--, mime = p.mime, kind = kind, name = p.name, width = 0, height = 0, orientation = 0,
            size = p.size, durationMs = 0, dateMs = System.currentTimeMillis(), bucketId = "", bucketName = "",
            favorite = false, sourceUri = p.uri,
        )
    }

    // ---- Text ---------------------------------------------------------------

    private fun endTextIfAny() {
        if (host.currentText() != null) host.endText()
        _state.update { it.copy(editor = it.editor?.copy(typingLayer = null)) }
    }

    /** Called by the service as the box is typed into. */
    fun onText(entry: GalleryTextEntry) {
        when (entry.field) {
            GalleryTextField.CAPTION -> _state.update { it.copy(caption = entry.text.take(CAPTION_MAX)) }
            GalleryTextField.SEARCH -> setQuery(entry.text)
            GalleryTextField.ALBUMS -> setAlbumQuery(entry.text)
            GalleryTextField.LAYER -> {
                val id = _state.value.editor?.itemId ?: return
                val edit = _state.value.editOf(id)
                history {
                    it.preview(edit.copy(texts = edit.texts.map { t -> if (t.id == entry.ref) t.copy(text = entry.text) else t }))
                }
            }
        }
    }

    /** Enter in the box, or its Done: the caption is kept, a text layer is finished. */
    fun onTextEnter(entry: GalleryTextEntry) {
        onText(entry)
        if (entry.field == GalleryTextField.LAYER) {
            val id = _state.value.editor?.itemId
            if (id != null) {
                val edit = _state.value.editOf(id)
                val texts = edit.texts.filterNot { it.id == entry.ref && it.text.isBlank() }
                history { it.push(edit.copy(texts = texts)) }
            }
        }
        host.endText()
        _state.update { it.copy(editor = it.editor?.copy(typingLayer = null)) }
    }

    // ---- Editor -------------------------------------------------------------

    private fun openEditor(id: Long) {
        val item = _state.value.selection.firstOrNull { it.id == id }
            ?: _state.value.items.firstOrNull { it.id == id } ?: return
        if (item.kind != GalleryKind.IMAGE) return
        // Editing a photo is choosing it.
        if (_state.value.selection.none { it.id == id }) toggle(item)
        if (_state.value.selection.none { it.id == id }) return
        // An Immich picture is edited from its original, fetched first (#1205),
        // or from the server's preview while saving data (#1374).
        val picked = _state.value.selection.first { it.id == id }
        if (picked.isRemote) {
            val full = fullOriginal(_state.value.quality)
            scope.launch {
                val local = withContext(Dispatchers.IO) { ImmichLibrary.fetch(app, host.settings, picked, full) }
                if (local == null) {
                    notice(GalleryNotice.Kind.IMMICH_FAILED)
                    return@launch
                }
                swapFetched(listOf(local))
                if (_state.value.selection.any { it.id == id }) openEditor(id)
            }
            return
        }
        endSearchTyping()
        // A PNG is most often a screenshot or a drawing, which the network
        // for drawings and text enlarges better; anything else is a photo.
        val art = item.mime == "image/png" || item.mime == "image/gif"
        _state.update { it.copy(editor = EditorUi(itemId = id, upscaleArt = art), sendMenuOpen = false) }
    }

    private fun editor(change: (EditorUi) -> EditorUi) = _state.update { it.copy(editor = it.editor?.let(change)) }

    private fun history(change: (EditHistory) -> EditHistory) {
        val id = _state.value.editor?.itemId ?: return
        _state.update { s -> s.copy(edits = s.edits + (id to change(s.edits[id] ?: EditHistory()))) }
    }

    private fun editLayer(change: (TextLayer) -> TextLayer) {
        val e = _state.value.editor ?: return
        val layerId = e.selectedLayer ?: e.typingLayer ?: return
        val edit = _state.value.editOf(e.itemId)
        if (edit.texts.none { it.id == layerId }) return
        history { it.push(edit.copy(texts = edit.texts.map { t -> if (t.id == layerId) change(t) else t })) }
    }

    private fun recolourSelectedLayer(color: Int) {
        val e = _state.value.editor ?: return
        if (e.tool != EditorTool.TEXT) return
        editLayer { it.copy(color = color) }
    }

    private fun addText(x: Float, y: Float) {
        val e = _state.value.editor ?: return
        val edit = _state.value.editOf(e.itemId)
        val layer = TextLayer(
            id = nextLayerId++, text = "", color = e.color, style = e.textStyle, align = e.textAlign,
            center = com.wasimaster.wmkeyboard.core.media.gallery.edit.NPoint(x.coerceIn(0.05f, 0.95f), y.coerceIn(0.05f, 0.95f)),
        )
        history { it.push(edit.copy(texts = edit.texts + layer)) }
        editor { it.copy(tool = EditorTool.TEXT, selectedLayer = layer.id, typingLayer = layer.id) }
        host.beginText(GalleryTextEntry(GalleryTextField.LAYER, "", layer.id))
    }

    private fun typeLayer(id: Long) {
        val e = _state.value.editor ?: return
        val layer = _state.value.editOf(e.itemId).texts.firstOrNull { it.id == id } ?: return
        editor { it.copy(selectedLayer = id, typingLayer = id, textStyle = layer.style, textAlign = layer.align) }
        host.beginText(GalleryTextEntry(GalleryTextField.LAYER, layer.text, id))
    }

    private fun deleteLayer(id: Long) {
        val e = _state.value.editor ?: return
        val edit = _state.value.editOf(e.itemId)
        if (e.typingLayer == id) endTextIfAny()
        host.haptic()
        history { it.push(edit.copy(texts = edit.texts.filterNot { it.id == id }, stickers = edit.stickers.filterNot { it.id == id })) }
        editor { it.copy(selectedLayer = null) }
    }

    private fun addSticker(path: String?, emoji: String?) {
        val e = _state.value.editor ?: return
        val edit = _state.value.editOf(e.itemId)
        // Each new one a little off the last, so a second does not hide under the first.
        val nudge = (edit.stickers.size % STICKER_STAGGER) * 0.06f
        val layer = StickerLayer(
            id = nextLayerId++, path = path, emoji = emoji,
            center = com.wasimaster.wmkeyboard.core.media.gallery.edit.NPoint(0.5f + nudge, 0.5f + nudge),
        )
        host.haptic()
        history { it.push(edit.copy(stickers = edit.stickers + layer)) }
        editor { it.copy(selectedLayer = layer.id) }
    }

    // ---- Upscaling ----------------------------------------------------------------

    /**
     * Enlarges the photo open in the editor by [factor] with the upscaler, in
     * the sticker generator's process, and makes that an undoable step: the
     * edit says which copy it draws on ([PhotoEdit.upscale]), and the copy
     * waits in the media cache under [GalleryUi.upscaled]. The photo is read
     * at the size the result can take ([MediaPrep.MAX_DECODE_EDGE] over the
     * factor); the tool only offers a factor a photo is small enough for.
     */
    private fun upscale(factor: Int) {
        val e = _state.value.editor ?: return
        if (upscaleJob?.isActive == true) return
        val item = _state.value.selection.firstOrNull { it.id == e.itemId } ?: return
        val want = PhotoUpscale(factor, e.upscaleArt)
        val key = upscaleKey(item.id, want)
        endTextIfAny()
        host.haptic()
        if (_state.value.upscaled[key]?.isFile == true) {
            history { it.push(it.current.copy(upscale = want)) }
            return
        }
        editor { it.copy(upscaling = UpscaleProgress(), upscaleFailed = false) }
        upscaleJob = scope.launch {
            var input: File? = null
            var ok = false
            try {
                input = withContext(Dispatchers.IO) {
                    val photo = MediaPrep.decode(app, item.uri, MediaPrep.MAX_DECODE_EDGE / factor) ?: return@withContext null
                    val alpha = photo.hasAlpha()
                    val file = File(Upscaler.workDir(app), "photo_${System.nanoTime()}.${if (alpha) "png" else "jpg"}")
                    val format = if (alpha) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
                    file.outputStream().use { photo.compress(format, UPSCALE_INPUT_QUALITY, it) }
                    photo.recycle()
                    file
                }
                val source = input ?: return@launch
                val out = File(MediaPrep.outputDir(app), "UPSCALED_${System.nanoTime()}.${source.extension}")
                val kind = if (want.art) UpscaleKind.ART else UpscaleKind.PHOTO
                Upscaler.upscale(app, source, out, kind, factor).collect { event ->
                    when (event) {
                        is Upscaler.Event.Downloading -> editor {
                            it.copy(upscaling = UpscaleProgress(if (event.total > 0) event.bytes.toFloat() / event.total else -1f, downloading = true))
                        }
                        is Upscaler.Event.Working -> editor {
                            it.copy(upscaling = UpscaleProgress(event.done.toFloat() / event.total.coerceAtLeast(1)))
                        }
                        is Upscaler.Event.Done -> {
                            ok = true
                            _state.update { s -> s.copy(upscaled = s.upscaled + (key to event.file)) }
                            // The step goes on this photo only while its editor is still the open one.
                            if (_state.value.editor?.itemId == item.id) history { it.push(it.current.copy(upscale = want)) }
                        }
                        is Upscaler.Event.Failed -> Unit
                    }
                }
            } finally {
                input?.delete()
                val failed = !ok && isActive
                editor { if (it.itemId == item.id) it.copy(upscaling = null, upscaleFailed = failed) else it }
            }
        }
    }

    /** Puts fetched Immich originals in place of their remote rows in the selection, same ids. */
    private fun swapFetched(fetched: List<GalleryItem>) {
        if (fetched.isEmpty()) return
        val byId = fetched.associateBy { it.id }
        _state.update { s -> s.copy(selection = s.selection.map { byId[it.id] ?: it }) }
    }

    /** The Immich server failed a request: once in a notice, and a wrong key said as such. */
    private fun immichFailed(e: Throwable) {
        val refused = (e as? ImmichClient.Failure)?.refused == true
        notice(if (refused) GalleryNotice.Kind.IMMICH_REFUSED else GalleryNotice.Kind.IMMICH_FAILED)
    }

    // ---- Immich upload -------------------------------------------------------

    /**
     * The picked phone pictures to the Immich server, as they are (#1205).
     * Pictures that came from the server are left out; the selection stays,
     * to be sent as well if that was the plan.
     */
    private fun uploadToImmich() {
        val items = _state.value.selection.filter { !it.isRemote && it.bucketId != ImmichLibrary.REMOTE_BUCKET }
        if (items.isEmpty() || sendJob?.isActive == true) return
        // Nothing goes up off Wi-Fi while saving data (#1374).
        if (refreshLean()) {
            _state.update { it.copy(sendMenuOpen = false, immichLean = true) }
            notice(GalleryNotice.Kind.IMMICH_UPLOAD_WAITS)
            return
        }
        host.haptic()
        _state.update { it.copy(sending = SendProgress(0, items.size), sendMenuOpen = false) }
        sendJob = scope.launch {
            try {
                val r = withContext(Dispatchers.IO) { ImmichLibrary.upload(app, host.settings, items) }
                // A failure nobody is looking at (#1205): the panel, or the
                // keyboard, went away while the pictures went up.
                if (r.failed > 0 && !host.galleryShown()) host.uploadFailedNotice(r.failed, r.refused)
                when {
                    r.refused -> notice(GalleryNotice.Kind.IMMICH_REFUSED)
                    r.failed > 0 -> notice(GalleryNotice.Kind.UPLOAD_FAILED, r.failed)
                    r.added == 0 && r.already > 0 -> notice(GalleryNotice.Kind.ALREADY_UPLOADED, r.already)
                    else -> notice(GalleryNotice.Kind.UPLOADED, r.added)
                }
                // The timeline now holds them: listed afresh when an Immich album opens next.
                if (r.added > 0) ImmichLibrary.forget()
            } finally {
                _state.update { it.copy(sending = null) }
            }
        }
    }

    // ---- Immich delete ---------------------------------------------------------

    /**
     * The delete warning answered (#1366). A yes moves the picture to
     * Immich's trash; it leaves the grid, the selection and the viewer, and
     * the album is listed afresh next time.
     */
    private fun deleteRemote(confirm: Boolean) {
        val item = _state.value.confirmDelete ?: return
        if (!confirm) {
            _state.update { it.copy(confirmDelete = null) }
            return
        }
        if (_state.value.deleting) return
        host.haptic()
        _state.update { it.copy(deleting = true) }
        scope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { ImmichLibrary.delete(host.settings, listOf(item)) } }
            _state.update { s ->
                if (result.isFailure) {
                    s.copy(deleting = false, confirmDelete = null)
                } else {
                    val items = s.items.filterNot { it.id == item.id }
                    val viewer = s.viewer?.let { v ->
                        val left = if (v.fromSelection) s.selection.size - 1 else items.size
                        if (left <= 0) null else v.copy(index = v.index.coerceAtMost(left - 1))
                    }
                    s.copy(
                        deleting = false,
                        confirmDelete = null,
                        items = items,
                        selection = s.selection.filterNot { it.id == item.id },
                        edits = s.edits - item.id,
                        viewer = viewer,
                    )
                }
            }
            result.fold(
                onSuccess = { notice(GalleryNotice.Kind.IMMICH_DELETED) },
                onFailure = { e ->
                    val refused = (e as? ImmichClient.Failure)?.refused == true
                    notice(if (refused) GalleryNotice.Kind.IMMICH_DELETE_REFUSED else GalleryNotice.Kind.IMMICH_FAILED)
                },
            )
        }
    }

    /** Where the photo's pixels are read for its edit: the upscaled copy, or the photo. */
    private fun sourceOf(item: GalleryItem, edit: PhotoEdit): Uri =
        _state.value.upscaledFile(item.id, edit)?.let(Uri::fromFile) ?: item.uri

    // ---- Saving to the gallery ---------------------------------------------------

    /**
     * Keeps the edited photo in the phone's gallery: a new picture beside the
     * original, or written over it. Drawn at the editor's largest size in the
     * photo's own format, whatever the send bar's quality says.
     */
    private fun saveEdit(replace: Boolean) {
        val e = _state.value.editor ?: return
        if (e.saving) return
        val item = _state.value.selection.firstOrNull { it.id == e.itemId } ?: return
        val edit = _state.value.editOf(item.id)
        if (edit.isEmpty || (replace && !item.replaceable)) return
        endTextIfAny()
        host.haptic()
        if (!GallerySaver.canSave(app)) {
            // Below Android 10 the gallery is the storage permission's.
            editor { it.copy(saveMenuOpen = false) }
            startScreen(Intent(app, StoragePermissionActivity::class.java))
            return
        }
        editor { it.copy(saving = true, saveMenuOpen = false) }
        scope.launch {
            var asking = false
            try {
                val kept = withContext(Dispatchers.IO) {
                    MediaPrep.renderToKeep(app, item, sourceOf(item, edit)) { bmp -> PhotoEditRenderer.render(bmp, edit, StickerCache()) }
                }
                if (kept == null) {
                    notice(GalleryNotice.Kind.SAVE_FAILED)
                } else if (replace) {
                    asking = replaceOriginal(item, kept)
                } else {
                    saveCopy(item, kept)
                }
            } finally {
                if (!asking) savingDone(item.id)
            }
        }
    }

    private fun savingDone(id: Long) = _state.update { s ->
        s.copy(editor = s.editor?.let { if (it.itemId == id) it.copy(saving = false) else it })
    }

    private suspend fun saveCopy(item: GalleryItem, kept: MediaPrep.Prepared) {
        val saved = withContext(Dispatchers.IO) {
            GallerySaver.save(app, kept.file, kept.mime, copyName(item, kept.mime), GalleryStore.pictureFolderOf(app, item))
                .also { kept.file.delete() }
        }
        notice(if (saved != null) GalleryNotice.Kind.SAVED else GalleryNotice.Kind.SAVE_FAILED, 1)
    }

    /** "PXL_20261018_101500_edited.jpg": the photo's own name, marked, for the copy beside it. */
    private fun copyName(item: GalleryItem, mime: String): String {
        val base = item.name.substringBeforeLast('.').ifBlank {
            "IMG_" + java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.US).format(java.util.Date())
        }
        return "${base}_edited.${MediaPrep.extensionFor(mime)}"
    }

    /**
     * Writes [kept] over [item]'s file. True while Android's consent dialog
     * is up: the save is still under way until the user answers it.
     */
    private suspend fun replaceOriginal(item: GalleryItem, kept: MediaPrep.Prepared): Boolean {
        when (val r = withContext(Dispatchers.IO) { GallerySaver.overwrite(app, item.uri, kept.file) }) {
            GallerySaver.Overwrite.Done -> replaced(item, kept)
            is GallerySaver.Overwrite.NeedsConsent -> {
                startScreen(
                    GalleryWriteActivity.intent(app, r.sender) { yes ->
                        if (!yes) {
                            kept.file.delete()
                            notice(GalleryNotice.Kind.NOT_REPLACED)
                            savingDone(item.id)
                        } else {
                            scope.launch {
                                val ok = withContext(Dispatchers.IO) {
                                    runCatching { GallerySaver.write(app, item.uri, kept.file) }.isSuccess
                                }
                                if (ok) {
                                    replaced(item, kept)
                                } else {
                                    kept.file.delete()
                                    notice(GalleryNotice.Kind.SAVE_FAILED)
                                }
                                savingDone(item.id)
                            }
                        }
                    },
                )
                return true
            }
            GallerySaver.Overwrite.NeedsPermission -> {
                kept.file.delete()
                startScreen(Intent(app, StoragePermissionActivity::class.java))
            }
            GallerySaver.Overwrite.Failed -> {
                kept.file.delete()
                notice(GalleryNotice.Kind.SAVE_FAILED)
            }
        }
        return false
    }

    /**
     * The photo now holds the edit, so the edit goes: kept on top of the
     * new file it would be drawn twice. The editor closes on the result.
     */
    private fun replaced(item: GalleryItem, kept: MediaPrep.Prepared) {
        kept.file.delete()
        trimGalleryImageMemory()
        _state.update { s -> s.copy(edits = s.edits - item.id, editor = s.editor?.takeIf { it.itemId != item.id }) }
        notice(GalleryNotice.Kind.REPLACED)
        // The store rescans the file once it is written; the watcher reloads
        // the grid then, and this catches a store that does not say so.
        scheduleRefresh()
    }

    // ---- Sending --------------------------------------------------------------

    private fun notice(kind: GalleryNotice.Kind, count: Int = 0) {
        _state.update { it.copy(notice = GalleryNotice(kind, count)) }
        noticeJob?.cancel()
        noticeJob = scope.launch {
            delay(NOTICE_MS)
            _state.update { if (it.notice?.kind == kind) it.copy(notice = null) else it }
        }
    }

    private fun options(quality: GalleryQuality): MediaPrep.Options {
        val s = host.settings
        return MediaPrep.Options(
            quality = quality,
            stripLocation = s.stripLocation,
            stripAll = s.stripAllMetadata,
            randomName = s.randomFileNames,
        )
    }

    /** The sticker pictures an edit places, decoded once per send. */
    private class StickerCache : PhotoEditRenderer.StickerSource {
        private val cache = HashMap<String, Bitmap?>()
        override fun bitmap(layer: StickerLayer): Bitmap? {
            val path = layer.path ?: return null
            return cache.getOrPut(path) { runCatching { BitmapFactory.decodeFile(path) }.getOrNull() }
        }
    }

    /** The copy of [item] that is sent, made on the calling (background) thread. */
    private fun prepare(item: GalleryItem, edit: PhotoEdit, quality: GalleryQuality, stickers: StickerCache): MediaPrep.Prepared? {
        val opts = options(quality)
        val mime = item.mime
        return when {
            item.kind == GalleryKind.VIDEO -> MediaPrep.prepareVideo(app, item, opts)
            !mime.startsWith("image/") ->
                MediaPrep.copyAsIs(app, item, mime, item.name.substringAfterLast('.', MediaPrep.extensionFor(mime)), opts)
            edit.isEmpty -> MediaPrep.prepareImage(app, item, opts)
            else -> MediaPrep.prepareImage(app, item, opts, sourceOf(item, edit)) { bmp -> PhotoEditRenderer.render(bmp, edit, stickers) }
        }
    }

    /** The Send files tool opened this panel: the Send button hands the picks to it (#729). */
    fun openForLink() {
        _state.update { it.copy(forLink = true) }
    }

    private fun send(requested: SendMode) {
        if (requested == SendMode.TO_IMMICH) {
            uploadToImmich()
            return
        }
        val s = _state.value
        if (s.selection.isEmpty() || sendJob?.isActive == true) return
        val mode = if (requested == SendMode.NORMAL && s.forLink) SendMode.AS_LINK else requested
        endTextIfAny()
        host.haptic()
        val captionSetting = host.settings.caption
        val caption = if (mode == SendMode.WITHOUT_CAPTION || captionSetting == GalleryCaption.OFF) "" else s.caption.trim()
        val quality = if (mode == SendMode.AS_FILE) GalleryQuality.ORIGINAL else s.quality
        // Saving data (#1374): server pictures go as their previews unless Original was picked.
        val full = fullOriginal(quality)
        val items = s.selection
        val edits = items.associate { it.id to s.editOf(it.id) }
        val field = host.field()
        upscaleJob?.cancel()
        _state.update { it.copy(sending = SendProgress(0, items.size), sendMenuOpen = false, editor = null, viewer = null) }
        sendJob = scope.launch {
            try {
                val stickers = StickerCache()
                val prepared = ArrayList<Pair<GalleryItem, MediaPrep.Prepared>>()
                var failed = 0
                for (item in items) {
                    _state.update { it.copy(sending = it.sending?.copy(preparingId = item.id)) }
                    // An Immich picture's original comes down first (#1205), or
                    // its preview while saving data (#1374); a video then waits.
                    val local = if (item.isRemote) {
                        if (!full && item.isVideo) {
                            notice(GalleryNotice.Kind.IMMICH_VIDEO_WAITS)
                            null
                        } else {
                            withContext(Dispatchers.IO) { ImmichLibrary.fetch(app, host.settings, item, full) }
                        }
                    } else {
                        item
                    }
                    val p = local?.let { withContext(Dispatchers.IO) { prepare(it, edits[item.id] ?: PhotoEdit.NONE, quality, stickers) } }
                    if (p == null) failed++ else prepared += item to p
                }
                if (failed > 0) notice(GalleryNotice.Kind.FAILED, failed)
                if (prepared.isEmpty()) return@launch
                val delivered = when (mode) {
                    SendMode.COPY -> copy(prepared.map { it.second })
                    SendMode.SHARE_TO_APP -> share(prepared.map { it.second }, caption, toApp = field?.packageName)
                    SendMode.SHARE -> share(prepared.map { it.second }, caption, toApp = null)
                    SendMode.SAVE -> {
                        prepared.forEach { (_, p) -> host.saveToGallery(p.file, p.mime) }
                        notice(GalleryNotice.Kind.SAVED, prepared.size)
                        false
                    }
                    SendMode.AS_LINK -> {
                        host.sendAsLink(prepared.map { (_, p) -> p.file to p.mime })
                        false
                    }
                    else -> commitAll(prepared, caption, captionSetting, field, items.size)
                }
                val savedEdited = host.settings.saveEdited && mode != SendMode.SAVE
                if (savedEdited) {
                    prepared.filter { (item, _) -> edits[item.id]?.isEmpty == false }
                        .forEach { (_, p) -> host.saveToGallery(p.file, p.mime) }
                }
                if (delivered) finishSend(prepared.map { it.first })
            } finally {
                _state.update { it.copy(sending = null) }
            }
        }
    }

    /**
     * Commits each copy in turn, a breath apart, while the field stays the one
     * they were sent to. True when something reached the app, by commit or by
     * the fallback.
     *
     * Some apps answer a committed picture with a send screen of their own
     * (WhatsApp, Signal): the field goes, and the pictures after the first
     * used to be dropped without a word (#956). So the first commit is given
     * time to show whether the app moves on, and once it has, the rest go to
     * that app together through its share screen rather than one commit each.
     * The first goes with them: the share screen takes the place of the one
     * it opened, and left out it was lost there (#1022).
     */
    private suspend fun commitAll(
        prepared: List<Pair<GalleryItem, MediaPrep.Prepared>>,
        caption: String,
        placement: GalleryCaption,
        field: FieldKey?,
        total: Int,
    ): Boolean {
        val captionFirst = caption.isNotEmpty() && placement == GalleryCaption.BEFORE
        if (captionFirst) host.insertText(caption)
        val notTaken = ArrayList<MediaPrep.Prepared>()
        var movedOn = emptyList<MediaPrep.Prepared>()
        var committed = 0
        for ((i, pair) in prepared.withIndex()) {
            if (host.field() != field) {
                movedOn = (if (i <= 1) prepared else prepared.drop(i)).map { it.second }
                break
            }
            val p = pair.second
            if (host.commit(p.file, p.mime)) committed++ else notTaken += p
            _state.update { it.copy(sending = SendProgress(i + 1, total)) }
            if (i < prepared.lastIndex) {
                if (i == 0 && committed == 1) awaitFieldChange(field) else delay(SEND_GAP_MS)
            }
        }
        if (movedOn.isNotEmpty()) {
            val shared = share(movedOn, if (captionFirst) "" else caption, toApp = field?.packageName)
            return shared || committed > 0
        }
        if (caption.isNotEmpty() && !captionFirst && committed > 0) host.insertText(caption)
        if (notTaken.isEmpty()) return committed > 0
        // What the field would not take: the setting says where it goes.
        val leftCaption = if (committed == 0 && !captionFirst) caption else ""
        return when (host.settings.fallback) {
            GalleryFallback.SHARE_TO_APP -> share(notTaken, leftCaption, toApp = field?.packageName) || committed > 0
            GalleryFallback.CLIPBOARD -> copy(notTaken) || committed > 0
            GalleryFallback.ASK -> {
                refused = notTaken
                refusedCaption = leftCaption
                _state.update { it.copy(askFallback = notTaken.size) }
                committed > 0
            }
        }
    }

    /**
     * Waits after the first picture of several went in, up to
     * [FIRST_COMMIT_SETTLE_MS], for the app to leave [field] for a send screen
     * of its own; returns as soon as it has. A field that stays costs the
     * whole wait once per send. See [commitAll].
     */
    private suspend fun awaitFieldChange(field: FieldKey?) {
        var waited = 0L
        while (waited < FIRST_COMMIT_SETTLE_MS) {
            delay(FIELD_POLL_MS)
            waited += FIELD_POLL_MS
            if (host.field() != field) return
        }
    }

    private fun fallbackChoice(share: Boolean?) {
        val files = refused
        val caption = refusedCaption
        refused = emptyList()
        _state.update { it.copy(askFallback = 0) }
        when (share) {
            true -> if (share(files, caption, toApp = host.field()?.packageName)) finishSend(emptyList())
            false -> if (copy(files)) finishSend(emptyList())
            null -> Unit
        }
    }

    private fun finishSend(sent: List<GalleryItem>) {
        // The Sent album is the phone's; a picture from the server is not in it.
        val ids = sent.filter { !it.isPicked && !it.isRemote && it.bucketId != ImmichLibrary.REMOTE_BUCKET }.map { it.id }
        if (ids.isNotEmpty() && host.settings.keepHistory && !host.incognito()) {
            scope.launch(Dispatchers.IO) { history.record(ids) }
            _state.update { it.copy(sentIds = it.sentIds + ids) }
        }
        _state.update { it.copy(selection = emptyList(), edits = emptyMap(), caption = "", viewer = null, editor = null) }
        if (host.settings.closeAfterSend && open) host.closePanel()
    }

    private fun copy(files: List<MediaPrep.Prepared>): Boolean {
        val uris = files.mapNotNull { host.fileUri(it.file) }
        if (uris.isEmpty()) return false
        val mimes = files.map { it.mime }.distinct().toTypedArray()
        val clip = ClipData(ClipDescription("media", mimes), ClipData.Item(uris.first()))
        uris.drop(1).forEach { clip.addItem(ClipData.Item(it)) }
        val ok = ClipboardWriteGate.writeClip(app, clip)
        if (ok) notice(GalleryNotice.Kind.COPIED, uris.size)
        return ok
    }

    /** The share sheet with [files], aimed at [toApp] when it can take them there. */
    private fun share(files: List<MediaPrep.Prepared>, caption: String, toApp: String?): Boolean {
        val uris = files.mapNotNull { host.fileUri(it.file) }
        if (uris.isEmpty()) return false
        val mime = commonMime(files.map { it.mime })
        val intent = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris.first())
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
        }
        intent.type = mime
        // The grant travels on the clip data; the extra alone carries none.
        intent.clipData = ClipData(ClipDescription("media", arrayOf(mime)), ClipData.Item(uris.first())).also { clip ->
            uris.drop(1).forEach { clip.addItem(ClipData.Item(it)) }
        }
        if (caption.isNotEmpty()) intent.putExtra(Intent.EXTRA_TEXT, caption)
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        // Aimed at the app first, with no lookup beforehand: package visibility
        // hides other apps' share screens from a query but not from a launch,
        // so the launch itself is the test, and the share sheet is the way out.
        val ok = (toApp != null && runCatching { context.startActivity(Intent(intent).setPackage(toApp)) }.isSuccess) ||
            host.share(intent)
        if (ok) notice(GalleryNotice.Kind.SHARED, uris.size)
        return ok
    }

    /**
     * Picks from a Play build's photo picker, with no panel to show them in:
     * prepared and sent at once, as a tap on Send would.
     */
    private fun sendPicked(picks: List<GalleryPickActivity.Picked>) {
        val items = picks.map(::itemOf)
        _state.update { it.copy(selection = items, edits = emptyMap(), quality = host.settings.quality, caption = "") }
        send(SendMode.NORMAL)
    }

    companion object {
        const val PAGE = 120
        const val CAPTION_MAX = 4096

        /** The longest search query kept. */
        const val SEARCH_MAX = 200
        private const val MIN_SEARCH = 2

        /** How long typing has to pause before file names are looked through. */
        private const val NAME_DEBOUNCE_MS = 250L

        /** The newest photos the index keeps: older ones are dropped from it. */
        private const val INDEX_LIMIT = 3000
        private const val SEND_GAP_MS = 350L

        /** How long the first of several pictures is given to show whether the app opens a send screen for it (#956). */
        private const val FIRST_COMMIT_SETTLE_MS = 1_200L
        private const val FIELD_POLL_MS = 100L
        private const val NOTICE_MS = 2600L
        private const val REFRESH_DEBOUNCE_MS = 450L
        private const val STICKER_STAGGER = 5

        /** The photo handed to the upscaler, when it has no transparency: a JPEG close enough to lossless. */
        private const val UPSCALE_INPUT_QUALITY = 98

        /** The narrowest type that covers every one of [mimes]: `image/jpeg`, `image/*`, or `*/*`. */
        fun commonMime(mimes: List<String>): String {
            val distinct = mimes.distinct()
            if (distinct.size == 1) return distinct.single()
            val tops = distinct.map { it.substringBefore('/') }.distinct()
            return if (tops.size == 1) "${tops.single()}/*" else "*/*"
        }
    }
}

/** An album's stable name for remembering it: the folder's id, the Immich album's, or the collection's name. */
val GalleryAlbum.key: String
    get() = when (kind) {
        AlbumKind.BUCKET -> "bucket:$id"
        AlbumKind.IMMICH_ALBUM -> "immich:$id"
        else -> kind.name
    }

/** The panel as it opens: on the album it was left on, or with [remember] off on Recents, however it was left. */
internal fun GalleryUi.openedAt(remember: Boolean): GalleryUi =
    if (remember || album.key == GalleryAlbum.Recents.key) this else onAlbum(GalleryAlbum.Recents)

/**
 * The panel with [albums] just read. It goes to the [remembered] album (null
 * leaves it where it is) unless a search or an open photo holds the grid, and
 * without the phone's photos to [remote], the server's first album.
 */
internal fun GalleryUi.withAlbums(albums: List<GalleryAlbum>, remote: GalleryAlbum?, remembered: String?): GalleryUi {
    val key = remembered?.takeIf { wanted -> search == null && viewer == null && albums.any { it.key == wanted } } ?: album.key
    val current = albums.firstOrNull { it.key == key } ?: album
    // Without the phone's photos, the server's are the only ones to show.
    val shown = if (access == GalleryStore.Access.NONE && !ImmichLibrary.isRemote(current)) remote ?: current else current
    return onAlbum(shown).copy(albums = albums)
}

/**
 * On [next], without the rows of the album before it: left there, they were
 * the first album's photos under the second one's name. A search's hits stay.
 */
private fun GalleryUi.onAlbum(next: GalleryAlbum): GalleryUi =
    if (next.key == album.key || search?.showing == true) copy(album = next) else copy(album = next, items = emptyList(), endReached = false)
