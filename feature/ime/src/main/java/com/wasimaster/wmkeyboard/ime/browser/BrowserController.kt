package com.wasimaster.wmkeyboard.ime.browser

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.os.SystemClock
import android.view.ContextThemeWrapper
import android.view.View
import android.view.ViewGroup
import android.webkit.GeolocationPermissions
import android.webkit.HttpAuthHandler
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.SafeBrowsingResponse
import android.webkit.SslErrorHandler
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.annotation.RequiresApi
import com.wasimaster.wmkeyboard.core.debug.DebugLog
import com.wasimaster.wmkeyboard.core.netlog.InternetPermission
import com.wasimaster.wmkeyboard.core.netlog.NetCall
import com.wasimaster.wmkeyboard.core.netlog.NetLog
import com.wasimaster.wmkeyboard.core.netlog.NetSource
import com.wasimaster.wmkeyboard.core.settings.BrowserBookmark
import com.wasimaster.wmkeyboard.core.settings.BrowserBookmarks
import com.wasimaster.wmkeyboard.core.settings.BrowserSettings
import com.wasimaster.wmkeyboard.core.settings.MeteredDecision
import com.wasimaster.wmkeyboard.ime.BrowserSearch
import com.wasimaster.wmkeyboard.ime.CaretText
import com.wasimaster.wmkeyboard.ime.KeyboardClipboard
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The Browser tool (#1783): pages on Android's WebView, in the keyboard's
 * panel or a floating box, with the keyboard typing into them.
 *
 * The keyboard's window never takes the focus, so nothing here can lean on
 * the help an app's WebView gets from Android: no input method is connected
 * to it, no dialog, drop-down list or selection bar can open from it, and no
 * permission can be asked for. Typing goes through [PageFieldBridge], and the
 * panel draws the rest itself ([BrowserCard]).
 *
 * A page is heavy, so a view is made when its tab is first looked at, a few
 * are kept, they rest while the panel is not on screen, and go altogether
 * after a while or when memory is short. A tab without a view is its address
 * and the WebView's own saved state, and is loaded again when it is next
 * looked at. Everything here runs on the main thread, as the WebView asks.
 */
class BrowserController(
    private val context: Context,
    private val scope: CoroutineScope,
    private val host: Host,
) : BrowserPageHost {

    interface Host {
        fun haptic()
        fun settings(): BrowserSettings

        /** Where the words typed in the address bar are searched for. */
        fun searchUrl(query: String): String

        /** Incognito is on, in the keyboard or by the field's own wish. */
        fun incognito(): Boolean

        /** The app's field is a password. */
        fun secureField(): Boolean
        fun metered(): MeteredDecision
        fun grantMetered()

        /** How many pages may be held at once: fewer on a small phone or while saving power. */
        fun livePages(): Int

        fun beginText(entry: BrowserTextEntry, caret: CaretText)
        fun moveCaret(caret: CaretText)
        fun endText()
        fun currentText(): BrowserTextEntry?

        /** Into the app's field, or onto the clipboard where there is none. */
        fun insertText(text: String)
        fun share(send: Intent): Boolean
        fun openToolSettings()
        fun setTextZoom(percent: Int)
        fun setTall(on: Boolean)
        fun setBookmarks(list: List<BrowserBookmark>)
    }

    private class Tab(val id: Int, val incognito: Boolean, val keepsNothing: Boolean) {
        var url = ""
        var title = ""
        var desktop = false
        var view: BrowserWebView? = null
        var saved: Bundle? = null
        var usedAt = 0L
        var loading = false
        var progress = 0
        var canBack = false
        var canForward = false
        var failure: BrowserFailure? = null
        var failedUrl: String? = null
        var call: NetCall? = null

        /** The page's HTTP status when it was an error, until it has been written down. */
        var status = 0

        /** The address last asked for as the page itself. Written from the WebView's own threads too. */
        @Volatile
        var asked = ""

        val blank: Boolean get() = BrowserAddress.isBlank(url)

        fun shown() = BrowserTabUi(id, title, url, incognito, loading, progress, canBack, canForward, desktop, failure)
    }

    private val _state = MutableStateFlow(BrowserUi())
    val state: StateFlow<BrowserUi> = _state.asStateFlow()
    val callbacks = BrowserCallbacks(state, ::on, this)

    private val tabs = ArrayList<Tab>()
    private var activeId = 0
    private var nextId = 1
    private var restored = false
    private var openWhenReady: String? = null
    private var openIncognito = false

    /** How far the page has gone one way since it last turned, for Hide the bars while scrolling. */
    private var scrolled = 0

    /** Scrolls until then are the page settling into the room the bars gave or took back, not the user's. */
    private var barsSettleUntil = 0L

    private var frame: BrowserPageFrame? = null
    private val bridge = PageFieldBridge()
    private val main = Handler(Looper.getMainLooper())

    /** Counts the edits played to the page, so an answer read before one is not taken for what is there after it. */
    private var edits = 0
    private var fieldId = 0
    private var fieldKind = 0
    private var probeJob: Job? = null
    private var watchJob: Job? = null
    private var idleJob: Job? = null
    private var noticeJob: Job? = null
    private var offersJob: Job? = null
    private var saveJob: Job? = null

    private var asking: JsResult? = null
    private var picker: PagePicker? = null
    private var outside: OutsideLink? = null
    private var fullScreen: View? = null
    private var fullScreenEnd: WebChromeClient.CustomViewCallback? = null

    init {
        BrowserData.beforeClear = ::startOver
        scope.launch { BrowserStore.history.collect { if (_state.value.face == BrowserFace.HISTORY) listHistory() } }
    }

    // ---- Coming and going ----

    /** The panel, or the box, was opened. */
    fun onPanelOpen() {
        val settings = host.settings()
        _state.update {
            it.copy(
                face = BrowserFace.PAGE,
                tall = settings.tall,
                textZoom = settings.textZoom,
                incognito = host.incognito(),
                zooming = false,
                notice = null,
            )
        }
        block()
        scope.launch { arrive() }
    }

    /** The tabs of last time, or a blank one, or the address the panel was opened for. */
    private suspend fun arrive() {
        BrowserStore.load(context)
        restoreTabs()
        val wanted = openWhenReady
        openWhenReady = null
        when {
            wanted != null -> openTab(wanted, openIncognito)
            tabs.isEmpty() -> newTab(host.incognito())
            else -> show(active() ?: tabs.last())
        }
        if (active()?.blank == true && _state.value.block == null && host.currentText() == null) focusAddress()
    }

    /** The panel was closed by the user. The pages rest; see [onFrameHidden]. */
    fun onPanelClose() {
        host.endText()
        probeJob?.cancel()
        dismissCard()
        closeFind()
        _state.update { it.copy(face = BrowserFace.PAGE, zooming = false, offers = emptyList(), historyQuery = null) }
    }

    /** Opens [url] in a tab of its own, an incognito one when [incognito], once the panel is up. */
    fun openWhenUp(url: String, incognito: Boolean = false) {
        if (restored && _state.value.tabs.isNotEmpty()) {
            openTab(url, incognito)
        } else {
            openWhenReady = url
            openIncognito = incognito
        }
    }

    private suspend fun restoreTabs() {
        if (restored) return
        val saved = BrowserStore.loadTabs(context)
        if (restored) return
        restored = true
        for (old in saved.take(MAX_TABS)) {
            val tab = Tab(nextId++, incognito = false, keepsNothing = false).apply {
                url = old.url
                title = old.title
                desktop = old.desktop
            }
            tabs += tab
            if (old.active) activeId = tab.id
        }
    }

    override fun onFrameShown(frame: BrowserPageFrame) {
        if (this.frame === frame) return
        this.frame?.removeAllViews()
        this.frame = frame
        idleJob?.cancel()
        _state.update { it.copy(incognito = host.incognito()) }
        block()
        // A panel the keyboard came back with was not opened by a tap.
        if (restored) putUp() else scope.launch { arrive() }
    }

    override fun onFrameHidden(frame: BrowserPageFrame) {
        if (this.frame !== frame) return
        this.frame = null
        leaveFullScreen()
        frame.removeAllViews()
        rest()
    }

    private fun rest() {
        probeJob?.cancel()
        watchJob?.cancel()
        if (host.currentText() != null) host.endText()
        bridge.forget()
        dismissCard()
        _state.update { it.copy(selecting = false) }
        val alive = tabs.mapNotNull(Tab::view)
        for (view in alive) {
            view.evaluateJavascript(BrowserPageScripts.STOP_MEDIA, null)
            view.onPause()
        }
        // For the whole process, and the browser's are the only pages in it.
        alive.firstOrNull()?.pauseTimers()
        saveTabs()
        idleJob?.cancel()
        idleJob = scope.launch {
            delay(IDLE_MS)
            release()
        }
    }

    /** Lets every page go, keeping what it takes to load it again. Nothing while one is being looked at but the others. */
    fun release() {
        val looking = if (frame != null) active() else null
        tabs.filter { it !== looking }.forEach(::shelve)
    }

    /** Tabs that are written down nowhere. */
    val hasIncognitoTabs: Boolean get() = tabs.any(Tab::incognito)

    /** The service is ending. */
    fun destroy() {
        BrowserData.beforeClear = null
        idleJob?.cancel()
        dismissCard()
        frame?.removeAllViews()
        frame = null
        tabs.forEach(::shelve)
        if (tabs.any(Tab::incognito)) BrowserData.endIncognito()
    }

    /** The browsing data was cleared: no page of before stays, nor its way back. */
    private fun startOver() {
        dismissCard()
        closeFind()
        tabs.toList().forEach(::shelve)
        tabs.clear()
        restored = true
        BrowserData.endIncognito()
        if (frame != null) newTab(host.incognito()) else publish()
        notice(BrowserNotice.CLEARED)
    }

    // ---- What was tapped ----

    private fun on(action: BrowserAction) {
        host.haptic()
        when (action) {
            BrowserAction.FocusAddress -> focusAddress()
            is BrowserAction.Open -> go(action.url)
            BrowserAction.Back -> goBack()
            BrowserAction.Forward -> active()?.let { tab -> step(tab) { it.goForward() } }
            BrowserAction.Reload -> reload()
            BrowserAction.Stop -> active()?.view?.stopLoading()
            BrowserAction.TextDone -> textDone()
            is BrowserAction.Show -> showFace(action.face)
            is BrowserAction.NewTab -> {
                newTab(action.incognito)
                if (active()?.blank == true && _state.value.block == null) focusAddress()
            }
            is BrowserAction.PickTab -> tabs.firstOrNull { it.id == action.id }?.let { tab ->
                showFace(BrowserFace.PAGE)
                show(tab)
            }
            is BrowserAction.CloseTab -> closeTab(action.id)
            BrowserAction.AskCloseAll -> card(BrowserCard.CloseAll)
            BrowserAction.SearchHistory -> {
                _state.update { it.copy(historyQuery = it.historyQuery.orEmpty()) }
                beginPanelText(BrowserTextField.FIND, _state.value.historyQuery.orEmpty())
            }
            else -> onPageAction(action)
        }
    }

    private fun onPageAction(action: BrowserAction) {
        when (action) {
            BrowserAction.ToggleBookmark -> toggleBookmark()
            is BrowserAction.RemoveBookmark -> host.setBookmarks(host.settings().bookmarks.filterNot { it.url == action.url })
            is BrowserAction.ForgetPage -> BrowserStore.forget(context, action.url)
            BrowserAction.OpenFind -> openFind()
            is BrowserAction.FindNext -> active()?.view?.findNext(action.forward)
            BrowserAction.CloseFind -> closeFind()
            BrowserAction.ToggleDesktop -> toggleDesktop()
            is BrowserAction.ShowZoom -> _state.update { it.copy(zooming = action.on) }
            is BrowserAction.Zoom -> zoom(action.percent)
            BrowserAction.ToggleTall -> {
                val tall = !_state.value.tall
                _state.update { it.copy(tall = tall) }
                host.setTall(tall)
            }
            BrowserAction.AskClearData -> card(BrowserCard.ClearData)
            BrowserAction.Settings -> host.openToolSettings()
            BrowserAction.UseData -> {
                host.grantMetered()
                block()
                putUp()
                if (active()?.blank == true) focusAddress()
            }
            BrowserAction.DismissNotice -> _state.update { it.copy(notice = null) }
            is BrowserAction.AnswerCard -> answer(action.yes)
            is BrowserAction.PickChoice -> pickChoice(action.index)
            is BrowserAction.LinkTo -> linkTo(action.what)
            else -> onAddressAction(action)
        }
    }

    private fun onAddressAction(action: BrowserAction) {
        when (action) {
            BrowserAction.CopySelection -> withSelection { text ->
                KeyboardClipboard.copy(context, text)
                active()?.view?.endSelection()
                notice(BrowserNotice.TEXT_COPIED)
            }
            BrowserAction.InsertSelection -> withSelection { text ->
                active()?.view?.endSelection()
                host.insertText(text)
            }
            BrowserAction.EndSelection -> active()?.view?.endSelection()
            else -> {
                val url = active()?.url?.takeUnless(BrowserAddress::isBlank) ?: return
                when (action) {
                    BrowserAction.InsertAddress -> host.insertText(url)
                    BrowserAction.CopyAddress -> {
                        KeyboardClipboard.copy(context, url)
                        notice(BrowserNotice.LINK_COPIED)
                    }
                    BrowserAction.ShareAddress -> host.share(
                        Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, url)
                            .putExtra(Intent.EXTRA_SUBJECT, active()?.title.orEmpty()),
                    )
                    BrowserAction.OpenOutside -> if (!BrowserSearch.openPage(context, url)) notice(BrowserNotice.NO_APP)
                    else -> Unit
                }
            }
        }
    }

    /** Whether Back has something of the browser's own to undo before the panel closes. */
    val backHasLayer: Boolean
        get() = _state.value.let { ui ->
            ui.card != null || fullScreen != null || host.currentText() != null || ui.zooming || ui.find != null ||
                ui.face != BrowserFace.PAGE || active()?.canBack == true
        }

    fun onBack() {
        val ui = _state.value
        when {
            ui.card != null -> dismissCard()
            fullScreen != null -> leaveFullScreen()
            host.currentText() != null -> textDone()
            ui.zooming -> _state.update { it.copy(zooming = false) }
            ui.find != null -> closeFind()
            ui.face != BrowserFace.PAGE -> showFace(BrowserFace.PAGE)
            else -> goBack()
        }
    }

    /** The bars back, the way they are whenever the page is not being scrolled down. */
    private fun showBars() {
        scrolled = 0
        if (_state.value.barsHidden) _state.update { it.copy(barsHidden = false) }
    }

    private fun showFace(face: BrowserFace) {
        showBars()
        if (host.currentText() != null) textDone()
        closeFind()
        _state.update { it.copy(face = face, zooming = false, historyQuery = null) }
        if (face == BrowserFace.HISTORY) listHistory()
    }

    private fun listHistory() = _state.update {
        it.copy(history = BrowserHistory.search(BrowserStore.history.value, it.historyQuery.orEmpty()))
    }

    // ---- Addresses ----

    /** What was typed or picked, opened in the tab that is up. */
    private fun go(typed: String) {
        when (val input = BrowserAddress.parse(typed)) {
            AddressInput.Empty -> Unit
            is AddressInput.Refused -> {
                notice(BrowserNotice.LINK_REFUSED)
                return
            }
            is AddressInput.Page -> load(input.url)
            is AddressInput.Search -> load(host.searchUrl(input.query))
        }
        if (host.currentText() != null) host.endText()
        _state.update { it.copy(face = BrowserFace.PAGE, offers = emptyList()) }
    }

    private fun load(url: String) {
        val tab = active() ?: newTab(host.incognito()) ?: return
        tab.url = url
        tab.title = ""
        tab.asked = url
        settle(tab)
        // A view made for this address loads it; one that is there is told to.
        val there = tab.view
        if (there == null) tab.saved = null
        if (block()) {
            // Whatever was there is not this address; it is loaded once it may be.
            dropView(tab, keep = false)
        } else {
            if (there != null) {
                cleanTo(there)
                there.loadUrl(url)
            }
            putUp()
        }
        publish()
        saveSoon()
    }

    private fun cleanTo(view: BrowserWebView) {
        view.endSelection()
        _state.update { it.copy(selecting = false) }
    }

    private fun settle(tab: Tab) {
        tab.failure = null
        tab.failedUrl = null
    }

    private fun goBack() {
        active()?.let { tab -> step(tab) { it.goBack() } }
    }

    private fun step(tab: Tab, move: (WebView) -> Unit) {
        val view = tab.view ?: return
        settle(tab)
        cleanTo(view)
        move(view)
        publish()
    }

    private fun reload() {
        val tab = active() ?: return
        settle(tab)
        val view = tab.view
        if (block()) return
        if (view == null) {
            putUp()
        } else if (view.url.isNullOrEmpty()) {
            view.loadUrl(tab.url)
        } else {
            view.reload()
        }
        publish()
    }

    private fun toggleDesktop() {
        val tab = active() ?: return
        tab.desktop = !tab.desktop
        tab.view?.setDesktop(tab.desktop)
        settle(tab)
        // From the address, so a site that sent the phone to its own "m." page is asked again.
        tab.view?.let { view -> if (!tab.blank) view.loadUrl(tab.url) }
        publish()
        saveSoon()
    }

    private fun zoom(percent: Int) {
        val size = percent.coerceIn(BrowserSettings.MIN_ZOOM, BrowserSettings.MAX_ZOOM)
        _state.update { it.copy(textZoom = size) }
        tabs.forEach { it.view?.settings?.textZoom = size }
        host.setTextZoom(size)
    }

    private fun toggleBookmark() {
        val tab = active() ?: return
        if (tab.blank) return
        val before = host.settings().bookmarks
        val url = BrowserHistory.withoutLogin(tab.url)
        host.setBookmarks(BrowserBookmarks.toggled(before, url, tab.title))
        notice(if (before.any { it.url == url }) BrowserNotice.BOOKMARK_REMOVED else BrowserNotice.BOOKMARKED)
    }

    // ---- Tabs ----

    private fun active(): Tab? = tabs.firstOrNull { it.id == activeId }

    /** A blank tab, put up. Null, with a word about it, when it cannot be had. */
    private fun newTab(incognito: Boolean): Tab? {
        // A blank one is as good as a new one.
        val spare = tabs.firstOrNull {
            it.blank && it.view == null && (it.incognito == incognito || (incognito && host.incognito() && it.keepsNothing))
        }
        if (spare != null) {
            showFace(BrowserFace.PAGE)
            show(spare)
            return spare
        }
        if (tabs.size >= MAX_TABS) {
            notice(BrowserNotice.TAB_LIMIT)
            return null
        }
        var apart = incognito
        if (incognito && !BrowserData.canIncognito()) {
            notice(BrowserNotice.NO_INCOGNITO)
            // Asked for by the keyboard being incognito, an ordinary tab that is not written down is the next best.
            if (!host.incognito()) return null
            apart = false
        }
        val tab = Tab(nextId++, incognito = apart, keepsNothing = incognito || host.incognito())
        val at = tabs.indexOfFirst { it.id == activeId }
        tabs.add(if (at < 0) tabs.size else at + 1, tab)
        showFace(BrowserFace.PAGE)
        show(tab)
        return tab
    }

    private fun openTab(url: String, incognito: Boolean = false) {
        if (newTab(incognito || host.incognito()) != null) load(url)
    }

    private fun show(tab: Tab) {
        showBars()
        if (activeId != tab.id) {
            if (host.currentText() != null) host.endText()
            dismissCard()
            active()?.view?.let(::cleanTo)
            bridge.forget()
        }
        activeId = tab.id
        block()
        putUp()
        publish()
        saveSoon()
    }

    private fun closeTab(id: Int) {
        val at = tabs.indexOfFirst { it.id == id }
        if (at < 0) return
        val tab = tabs.removeAt(at)
        val wasActive = tab.id == activeId
        if (wasActive) dismissCard()
        dropView(tab, keep = false)
        if (tab.incognito && tabs.none(Tab::incognito)) BrowserData.endIncognito()
        if (tabs.isEmpty()) {
            newTab(host.incognito())
            return
        }
        if (wasActive) show(tabs[(at - 1).coerceAtLeast(0)]) else publish()
        saveSoon()
    }

    private fun closeAll() {
        dismissCard()
        tabs.toList().forEach { dropView(it, keep = false) }
        tabs.clear()
        BrowserData.endIncognito()
        newTab(host.incognito())
    }

    private fun publish() = _state.update { it.copy(tabs = tabs.map(Tab::shown), activeId = activeId) }

    private fun saveSoon() {
        saveJob?.cancel()
        saveJob = scope.launch {
            delay(SAVE_DELAY_MS)
            saveTabs()
        }
    }

    /** The open tabs, for the next time. Nothing is written while the keyboard is incognito. */
    private fun saveTabs() {
        saveJob?.cancel()
        if (!restored || host.incognito()) return
        BrowserStore.saveTabs(
            context,
            tabs.filter { !it.incognito && !it.keepsNothing && !it.blank }
                .map { SavedTab(BrowserHistory.withoutLogin(it.url), it.title, active = it.id == activeId, desktop = it.desktop) },
        )
    }

    // ---- The page's view ----

    /** Whether anything may be opened now, and why not. True when it may not. */
    private fun block(): Boolean {
        val reason = when {
            host.secureField() -> BrowserBlock.PASSWORD_FIELD
            !BrowserData.available(context) -> BrowserBlock.NO_WEBVIEW
            else -> when (host.metered()) {
                MeteredDecision.ALLOWED -> null
                MeteredDecision.ASK -> BrowserBlock.DATA_ASK
                MeteredDecision.BLOCKED -> BrowserBlock.DATA_OFF
            }
        }
        if (_state.value.block != reason) _state.update { it.copy(block = reason) }
        return reason != null
    }

    /** Puts the tab's page in the panel, making its view when it has none. */
    private fun putUp() {
        val holder = frame ?: return
        val tab = active()
        if (tab == null || tab.blank || _state.value.block != null || tab.failure?.kind == BrowserFailure.Kind.CRASHED) {
            holder.removeAllViews()
            return
        }
        tab.usedAt = SystemClock.elapsedRealtime()
        makeRoom(tab)
        val view = tab.view ?: makeView(tab, holder.dark)?.also { fill(tab, it) } ?: return
        if (view.parent !== holder) {
            holder.removeAllViews()
            (view.parent as? ViewGroup)?.removeView(view)
            holder.addView(view, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        }
        view.resumeTimers()
        view.onResume()
        tabs.forEach { other -> if (other !== tab) other.view?.onPause() }
    }

    private fun fill(tab: Tab, view: BrowserWebView) {
        val saved = tab.saved
        tab.saved = null
        if (saved == null || view.restoreState(saved) == null) view.loadUrl(tab.url)
    }

    /** Drops the pages looked at longest ago, down to what the phone can hold with [tab]'s. */
    private fun makeRoom(tab: Tab) {
        val others = tabs.filter { it !== tab && it.view != null }.sortedBy(Tab::usedAt)
        val most = (host.livePages() - 1).coerceAtLeast(0)
        others.take((others.size - most).coerceAtLeast(0)).forEach(::shelve)
    }

    private fun makeView(tab: Tab, dark: Boolean): BrowserWebView? {
        BrowserData.dropLeftovers()
        // A page that has a dark look follows the theme the view was made with.
        val themed = ContextThemeWrapper(
            context,
            if (dark) android.R.style.Theme_DeviceDefault else android.R.style.Theme_DeviceDefault_Light,
        )
        // It throws where the WebView was taken off the phone or is being updated this second.
        val view = runCatching { BrowserWebView(themed, pageEvents) }
            .onFailure { DebugLog.w(TAG, "no WebView: ${it.javaClass.simpleName}") }
            .getOrNull()
        if (view == null) {
            _state.update { it.copy(block = BrowserBlock.NO_WEBVIEW) }
            return null
        }
        if (tab.incognito && !BrowserData.makeIncognito(view)) {
            view.letGo()
            notice(BrowserNotice.NO_INCOGNITO)
            return null
        }
        view.configure(tab.desktop, _state.value.textZoom)
        BrowserData.cookiesOf(view).apply {
            setAcceptCookie(true)
            setAcceptThirdPartyCookies(view, false)
        }
        view.webViewClient = PageClient(tab)
        view.webChromeClient = PageChrome(tab)
        view.setDownloadListener { url, _, disposition, type, size -> onDownload(tab, url, disposition, type, size) }
        view.setFindListener { match, total, done ->
            if (done) _state.update { it.copy(find = it.find?.copy(match = if (total > 0) match + 1 else 0, total = total, searched = true)) }
        }
        view.setOnLongClickListener { onHeld(view) }
        tab.view = view
        return view
    }

    /** Lets the tab's page go, keeping what it takes to load it again. */
    private fun shelve(tab: Tab) = dropView(tab, keep = true)

    private fun dropView(tab: Tab, keep: Boolean) {
        endCall(tab)
        val view = tab.view ?: return
        tab.view = null
        tab.loading = false
        // An incognito page's state stays in memory with its tab, and goes with it.
        tab.saved = if (keep && tab.failure == null) Bundle().takeIf { view.saveState(it) != null } else null
        view.letGo()
    }

    private val pageEvents = object : BrowserWebView.Events {
        override fun onPageTouched(view: BrowserWebView) {
            // The address bar and the find box give the keys up to the page.
            val field = host.currentText()?.field
            if (field == BrowserTextField.ADDRESS || field == BrowserTextField.FIND) textDone()
            if (_state.value.zooming) _state.update { it.copy(zooming = false) }
        }

        override fun onPageTouchEnded(view: BrowserWebView) {
            probe(touched = true, *AfterTouch)
            main.postDelayed({ lookForPicker(view) }, PICKER_DELAY_MS)
        }

        override fun onPageScrolled(view: BrowserWebView, top: Int, dy: Int) {
            if (view !== active()?.view) return
            if (!host.settings().hideBarsOnScroll) {
                showBars()
                return
            }
            if (SystemClock.uptimeMillis() < barsSettleUntil) return
            scrolled = if ((dy > 0) == (scrolled > 0)) scrolled + dy else dy
            val step = (BARS_SCROLL_DP * context.resources.displayMetrics.density).toInt()
            val hide = when {
                top <= 0 -> false
                scrolled > step -> true
                scrolled < -step -> false
                else -> return
            }
            if (_state.value.barsHidden == hide) return
            scrolled = 0
            barsSettleUntil = SystemClock.uptimeMillis() + BARS_SETTLE_MS
            _state.update { it.copy(barsHidden = hide) }
        }

        override fun onPageSelection(view: BrowserWebView, on: Boolean) {
            if (!on) {
                _state.update { it.copy(selecting = false) }
                return
            }
            view.evaluateJavascript(BrowserPageScripts.selectedText) { answer ->
                // Nothing selected in a box is Android's Paste bar, which the keyboard has a key for.
                val typing = host.currentText()?.field in PageFields
                if (view === active()?.view && (!typing || BrowserPageScripts.stringOf(answer).isNotEmpty())) {
                    _state.update { it.copy(selecting = true) }
                }
            }
        }
    }

    private fun withSelection(use: (String) -> Unit) {
        val view = active()?.view ?: return
        view.evaluateJavascript(BrowserPageScripts.selectedText) { answer ->
            val text = BrowserPageScripts.stringOf(answer)
            if (text.isEmpty()) notice(BrowserNotice.FRAME_TEXT) else use(text)
        }
    }

    /**
     * A link or a picture held down, for the ways to open it. Anything else is
     * the WebView's, which selects the word. A picture with no link round it
     * had nothing at all before (Telegram 17609).
     */
    private fun onHeld(view: BrowserWebView): Boolean {
        val hit = view.hitTestResult
        val type = hit.type
        if (type == WebView.HitTestResult.IMAGE_TYPE) {
            val src = hit.extra?.takeIf { it.isNotEmpty() } ?: return false
            card(BrowserCard.Link(src, "", picture = true, image = src))
            return true
        }
        if (type != WebView.HitTestResult.SRC_ANCHOR_TYPE && type != WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE) return false
        val picture = type == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE
        // The picture's own address; the message carries only the link's.
        val src = if (picture) hit.extra?.takeIf { it.isNotEmpty() } else null
        val answer = Handler(Looper.getMainLooper()) { message ->
            val url = message.data?.getString("url").orEmpty()
            if (url.isNotEmpty() && view === active()?.view) {
                val image = message.data?.getString("src")?.takeIf { it.isNotEmpty() } ?: src
                card(BrowserCard.Link(url, message.data?.getString("title").orEmpty().trim(), picture, image))
            }
            true
        }
        view.requestFocusNodeHref(answer.obtainMessage())
        return true
    }

    private fun linkTo(what: LinkUse) {
        val link = _state.value.card as? BrowserCard.Link ?: return
        dismissCard()
        when (what) {
            LinkUse.COPY -> {
                KeyboardClipboard.copy(context, link.url)
                notice(BrowserNotice.LINK_COPIED)
            }
            LinkUse.INSERT -> host.insertText(link.url)
            LinkUse.NEW_TAB, LinkUse.INCOGNITO_TAB -> openInTab(link.url, what == LinkUse.INCOGNITO_TAB)
            LinkUse.IMAGE_TAB -> link.image?.let { openInTab(it, incognitoAsked = false) }
            LinkUse.IMAGE_COPY -> link.image?.let {
                KeyboardClipboard.copy(context, it)
                notice(BrowserNotice.LINK_COPIED)
            }
            LinkUse.IMAGE_SHARE -> link.image?.let(::shareAddress)
            // The panel doesn't download; the phone's browser saves it.
            LinkUse.IMAGE_OUTSIDE -> link.image?.let { image ->
                if (BrowserAddress.gate(image) != LinkVerdict.OPEN) {
                    notice(BrowserNotice.NO_FILE_LINK)
                } else if (!BrowserSearch.openPage(context, image)) {
                    notice(BrowserNotice.NO_APP)
                }
            }
        }
    }

    private fun openInTab(url: String, incognitoAsked: Boolean) {
        when (BrowserAddress.gate(url)) {
            LinkVerdict.OPEN -> {
                val incognito = incognitoAsked || active()?.incognito == true
                if (newTab(incognito) != null) load(url)
            }
            LinkVerdict.ASK -> askToLeave(url)
            LinkVerdict.REFUSE -> notice(BrowserNotice.LINK_REFUSED)
        }
    }

    /** Android's share sheet, with the address as text. A picture the page made up itself has none to share. */
    private fun shareAddress(url: String) {
        if (BrowserAddress.gate(url) != LinkVerdict.OPEN) {
            notice(BrowserNotice.NO_FILE_LINK)
            return
        }
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, url)
        val chooser = Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (runCatching { context.startActivity(chooser) }.isFailure) notice(BrowserNotice.NO_APP)
    }

    private fun onDownload(tab: Tab, url: String, disposition: String?, type: String?, size: Long) {
        afterWindow(tab) {
            if (BrowserAddress.gate(url) == LinkVerdict.OPEN) {
                card(BrowserCard.Download(url, URLUtil.guessFileName(url, disposition, type), size))
            } else {
                // A file the page made up itself is in no other browser's reach.
                notice(BrowserNotice.NO_FILE_LINK)
            }
        }
    }

    /**
     * Runs [then] with the window [tab] closed, when the page opened it only
     * to come here: a file, or another app's link, leaves an empty tab behind.
     * Posted, because the view being closed is the one that is calling.
     */
    private fun afterWindow(tab: Tab, then: () -> Unit) {
        main.post {
            if (tab.blank && tabs.size > 1) closeTab(tab.id)
            then()
        }
    }

    private fun askToLeave(url: String) {
        val link = OutsideLink.of(context, url)
        when {
            link == null -> notice(BrowserNotice.LINK_REFUSED)
            link.app != null -> {
                card(BrowserCard.LeaveForApp(url, link.app.ifEmpty { null }))
                outside = link
            }
            link.fallback != null -> load(link.fallback)
            else -> notice(BrowserNotice.NO_APP)
        }
    }

    // ---- Find in page ----

    private fun openFind() {
        if (active()?.blank != false) return
        _state.update { it.copy(find = FindUi(), zooming = false, face = BrowserFace.PAGE) }
        beginPanelText(BrowserTextField.FIND, "")
    }

    private fun closeFind() {
        if (_state.value.find == null) return
        _state.update { it.copy(find = null) }
        active()?.view?.clearMatches()
        if (host.currentText()?.field == BrowserTextField.FIND) host.endText()
    }

    // ---- Typing ----

    private fun focusAddress() {
        val tab = active() ?: return
        showFace(BrowserFace.PAGE)
        tab.view?.let(::cleanTo)
        val url = if (tab.blank) "" else tab.url
        beginPanelText(BrowserTextField.ADDRESS, url, selected = true)
        offer("")
    }

    private fun beginPanelText(field: BrowserTextField, text: String, selected: Boolean = false) {
        probeJob?.cancel()
        watchJob?.cancel()
        // The page's own box lets the caret go, or two would blink.
        if (host.currentText()?.field in PageFields) leavePageField()
        host.beginText(BrowserTextEntry(field, text), CaretText(text, text.length, if (selected) 0 else text.length))
    }

    /** The keys typed into one of the panel's own boxes. */
    fun onText(entry: BrowserTextEntry) {
        when (entry.field) {
            BrowserTextField.ADDRESS -> offer(entry.text)
            BrowserTextField.FIND -> if (_state.value.face == BrowserFace.HISTORY) {
                _state.update { it.copy(historyQuery = entry.text) }
                listHistory()
            } else {
                _state.update { it.copy(find = FindUi(query = entry.text)) }
                active()?.view?.run { if (entry.text.isEmpty()) clearMatches() else findAllAsync(entry.text) }
            }
            else -> Unit
        }
    }

    /** Enter. False when it is a line break in the text. */
    fun onTextEnter(entry: BrowserTextEntry): Boolean {
        when (entry.field) {
            BrowserTextField.ADDRESS -> if (entry.text.isBlank()) textDone() else go(entry.text)
            BrowserTextField.FIND -> if (_state.value.face == BrowserFace.HISTORY) textDone() else active()?.view?.findNext(true)
            BrowserTextField.PROMPT -> answer(yes = true)
            BrowserTextField.PAGE, BrowserTextField.PLAIN -> {
                if (entry.multiline) return false
                bridge.enter()
                edits++
                probe(touched = true, *AfterEnter)
            }
        }
        return true
    }

    /** The page's box was edited in the keyboard's copy: the same edit, in the page. */
    fun onPageEdit(before: CaretText, after: CaretText) {
        val steps = PageFieldEdit.steps(before, after)
        if (steps.isEmpty()) return
        edits++
        bridge.play(steps)
        probe(touched = false, AFTER_EDIT_MS)
    }

    /** Done: the keys go back to the app, or wherever they were. */
    private fun textDone() {
        val field = host.currentText()?.field ?: return
        host.endText()
        offersJob?.cancel()
        _state.update { it.copy(offers = emptyList()) }
        when (field) {
            BrowserTextField.PAGE, BrowserTextField.PLAIN -> leavePageField()
            BrowserTextField.FIND -> {
                if (_state.value.find?.query?.isEmpty() == true) closeFind()
                _state.update { it.copy(historyQuery = it.historyQuery?.ifBlank { null }) }
            }
            BrowserTextField.PROMPT -> dismissCard()
            BrowserTextField.ADDRESS -> Unit
        }
    }

    private fun leavePageField() {
        probeJob?.cancel()
        watchJob?.cancel()
        bridge.forget()
        active()?.view?.evaluateJavascript(BrowserPageScripts.LEAVE_FIELD, null)
    }

    private fun offer(typed: String) {
        offersJob?.cancel()
        offersJob = scope.launch {
            val bookmarks = host.settings().bookmarks
            val offers = if (typed.isBlank()) {
                (bookmarks.map { AddressOffer(it.url, it.title, bookmarked = true) } +
                    BrowserStore.history.value.map { AddressOffer(it.url, it.title, bookmarked = false) })
                    .distinctBy(AddressOffer::url).take(OFFERS)
            } else {
                BrowserStore.offers(typed, bookmarks, OFFERS)
            }
            _state.update { it.copy(offers = offers) }
        }
    }

    /**
     * Asks the page where its caret is, at each of [after] milliseconds from
     * now: a tap is the page's to act on first, and a slow one takes its time.
     */
    private fun probe(touched: Boolean, vararg after: Long) {
        probeJob?.cancel()
        probeJob = scope.launch {
            var waited = 0L
            for (at in after) {
                delay(at - waited)
                waited = at
                look(touched)
            }
        }
    }

    private suspend fun look(touched: Boolean) {
        val view = active()?.view ?: return
        if (frame == null || _state.value.card != null) return
        val typing = host.currentText()
        if (typing != null && typing.field !in PageFields) return
        if (view.hasWindowFocus()) {
            // On the tool's own screen the window is an app's, and Android
            // connects the keyboard to the page as it does to any app.
            if (typing != null) host.endText()
            return
        }
        val before = edits
        val reading = bridge.read(view)
        // Typed into meanwhile, or another page by now: the answer is old.
        if (before != edits || view !== active()?.view || frame == null) return
        val now = host.currentText()
        if (now != null && now.field !in PageFields) return
        when (reading) {
            PageReading.Busy -> Unit
            PageReading.None -> {
                watchJob?.cancel()
                if (now != null) host.endText()
            }
            is PageReading.At -> follow(view, reading.field, now, touched)
        }
    }

    /** Brings the keyboard's copy in line with the page's [field]. */
    private fun follow(view: BrowserWebView, field: PageField, now: BrowserTextEntry?, touched: Boolean) {
        val kind = field.inputType * KIND_FACTOR + field.imeOptions
        // Dots stand for the letters of a password, so its length is all there is to go by.
        val same = now != null && (if (field.secret) now.text.length == field.text.text.length else now.text == field.text.text)
        val other = now == null || kind != fieldKind || (touched && !same)
        if (!other && same) {
            host.moveCaret(CaretText(now?.text.orEmpty(), field.text.caret, field.text.anchor))
            return
        }
        if (other) fieldId++
        fieldKind = kind
        val entry = BrowserTextEntry(
            field = if (field.takesWords) BrowserTextField.PAGE else BrowserTextField.PLAIN,
            text = field.text.text,
            id = fieldId,
            multiline = field.multiline,
            secret = field.secret,
        )
        host.beginText(entry, field.text)
        if (now == null) {
            // The keys just took the lower half of the panel; the box may be under them.
            main.postDelayed({ if (view === active()?.view) view.evaluateJavascript(BrowserPageScripts.SHOW_FIELD, null) }, SHOW_FIELD_MS)
        }
        watch()
    }

    /** While a box of the page has the keys, its scripts may change it, empty it or move on from it. */
    private fun watch() {
        if (watchJob?.isActive == true) return
        watchJob = scope.launch {
            while (true) {
                delay(WATCH_MS)
                if (host.currentText()?.field !in PageFields) break
                if (probeJob?.isActive != true) look(touched = false)
            }
        }
    }

    // ---- Cards ----

    private fun card(card: BrowserCard) {
        dismissCard()
        _state.update { it.copy(card = card) }
    }

    /** Closes whatever is asked, as a No. */
    private fun dismissCard() {
        asking?.cancel()
        asking = null
        picker = null
        outside = null
        if (_state.value.card == null) return
        _state.update { it.copy(card = null) }
        if (host.currentText()?.field == BrowserTextField.PROMPT) host.endText()
    }

    private fun answer(yes: Boolean) {
        val card = _state.value.card ?: return
        if (!yes) {
            dismissCard()
            return
        }
        when (card) {
            is BrowserCard.Prompt -> answerPrompt(host.currentText()?.takeIf { it.field == BrowserTextField.PROMPT }?.text.orEmpty())
            is BrowserCard.Message -> {
                asking?.confirm()
                asking = null
                dismissCard()
            }
            is BrowserCard.LeaveForApp -> {
                val link = outside
                dismissCard()
                if (link?.start(context) != true) {
                    if (link?.fallback != null) load(link.fallback) else notice(BrowserNotice.NO_APP)
                }
            }
            is BrowserCard.Download -> {
                dismissCard()
                if (!BrowserSearch.openPage(context, card.url)) notice(BrowserNotice.NO_APP)
            }
            BrowserCard.ClearData -> {
                dismissCard()
                BrowserData.clear(context)
            }
            BrowserCard.CloseAll -> closeAll()
            is BrowserCard.Choices, is BrowserCard.Link -> dismissCard()
        }
    }

    private fun answerPrompt(text: String) {
        val box = picker
        if (box == null) {
            (asking as? JsPromptResult)?.confirm(text)
            asking = null
            dismissCard()
            return
        }
        val view = active()?.view ?: return dismissCard()
        view.evaluateJavascript(BrowserPageScripts.write(box, text.trim())) { answer ->
            if (answer == "true") dismissCard() else notice(BrowserNotice.BAD_VALUE)
        }
    }

    private fun lookForPicker(view: BrowserWebView) {
        if (view !== active()?.view || frame == null || _state.value.card != null) return
        view.evaluateJavascript(BrowserPageScripts.PICKER) { answer ->
            val found = BrowserPageScripts.pickerOf(answer) ?: return@evaluateJavascript
            if (view !== active()?.view || frame == null) return@evaluateJavascript
            if (found.type == "select") {
                card(BrowserCard.Choices(found.label, found.multiple, found.choices))
                picker = found
            } else {
                val hint = when (found.type) {
                    "date" -> PromptHint.DATE
                    "time" -> PromptHint.TIME
                    "datetime-local" -> PromptHint.DATE_TIME
                    "month" -> PromptHint.MONTH
                    "week" -> PromptHint.WEEK
                    else -> PromptHint.COLOR
                }
                card(BrowserCard.Prompt("", found.label, hint))
                picker = found
                beginPanelText(BrowserTextField.PROMPT, found.value, selected = true)
            }
        }
    }

    private fun pickChoice(index: Int) {
        val list = picker ?: return
        val card = _state.value.card as? BrowserCard.Choices ?: return
        active()?.view?.evaluateJavascript(BrowserPageScripts.choose(list, index), null)
        if (!list.multiple) {
            dismissCard()
            return
        }
        _state.update {
            it.copy(card = card.copy(choices = card.choices.map { c -> if (c.index == index) c.copy(selected = !c.selected) else c }))
        }
    }

    private fun notice(what: BrowserNotice) {
        noticeJob?.cancel()
        _state.update { it.copy(notice = what) }
        noticeJob = scope.launch {
            delay(NOTICE_MS)
            _state.update { it.copy(notice = null) }
        }
    }

    private fun leaveFullScreen() {
        val view = fullScreen ?: return
        fullScreen = null
        (view.parent as? ViewGroup)?.removeView(view)
        fullScreenEnd?.onCustomViewHidden()
        fullScreenEnd = null
    }

    private fun endCall(tab: Tab, error: String? = null) {
        val call = tab.call ?: return
        tab.call = null
        if (error != null) call.fail(error)
        call.end()
    }

    private fun fail(tab: Tab, url: String, kind: BrowserFailure.Kind, detail: String = "") {
        tab.failure = BrowserFailure(kind, BrowserAddress.hostOf(url), detail)
        tab.failedUrl = url
        tab.loading = false
        endCall(tab, error = kind.name.lowercase())
        publish()
    }

    // ---- What the page does ----

    private inner class PageClient(private val tab: Tab) : WebViewClient() {

        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            val url = request.url?.toString().orEmpty()
            val verdict = BrowserAddress.gate(url)
            if (verdict == LinkVerdict.OPEN) {
                if (!request.isForMainFrame) return false
                if (block()) {
                    tab.url = url
                    tab.saved = null
                    publish()
                    return true
                }
                tab.asked = url
                settle(tab)
                return false
            }
            // Another app is only ever opened by something the user did: a
            // tap, or where that tap's link led.
            val meant = request.hasGesture() || request.isRedirect || tab.blank
            if (request.isForMainFrame && meant && tab.id == activeId && frame != null) {
                afterWindow(tab) { if (verdict == LinkVerdict.ASK) askToLeave(url) else notice(BrowserNotice.LINK_REFUSED) }
            }
            return true
        }

        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
            if (request.isForMainFrame) tab.asked = request.url?.toString().orEmpty()
            return null
        }

        override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
            if (view !== tab.view) return
            val address = url.orEmpty()
            if (address != tab.failedUrl) settle(tab)
            if (!BrowserAddress.isBlank(address)) tab.url = address
            // A window a page opened is up once it knows where it goes.
            if (tab.id == activeId && view.parent == null) putUp()
            tab.loading = true
            tab.progress = 0
            tab.title = ""
            endCall(tab)
            val scheme = BrowserAddress.schemeOf(address).orEmpty()
            val to = BrowserAddress.hostOf(address)
            // The page alone: what it loads for itself is the WebView's to know.
            if (to.isNotEmpty() && !tab.incognito && !tab.keepsNothing) {
                tab.call = runCatching {
                    NetLog.callTo(NetSource.BROWSER, "GET", scheme, to, BrowserAddress.portOf(address))
                }.getOrNull()
            }
            if (tab.id == activeId) {
                if (host.currentText()?.field in PageFields) host.endText()
                bridge.forget()
                _state.update { it.copy(selecting = false) }
                showBars()
            }
            back(view)
        }

        override fun onPageFinished(view: WebView, url: String?) {
            if (view !== tab.view) return
            tab.loading = false
            tab.progress = FULL
            // Only a refusal says what it was; a page that came is a page that came.
            tab.call?.status = if (tab.status > 0) tab.status else STATUS_OK
            tab.status = 0
            endCall(tab)
            back(view)
            saveSoon()
        }

        override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
            if (view !== tab.view || url == null) return
            if (!BrowserAddress.isBlank(url)) tab.url = url
            back(view)
            val keeps = host.settings().keepHistory && !tab.incognito && !tab.keepsNothing && !host.incognito()
            if (keeps && !isReload && tab.failure == null) BrowserStore.visited(context, url, view.title.orEmpty())
        }

        private fun back(view: WebView) {
            tab.canBack = view.canGoBack()
            tab.canForward = view.canGoForward()
            publish()
        }

        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
            if (view !== tab.view || !request.isForMainFrame) return
            val kind = when {
                !InternetPermission.granted -> BrowserFailure.Kind.NO_PERMISSION
                "INTERNET_DISCONNECTED" in error.description?.toString().orEmpty() -> BrowserFailure.Kind.OFFLINE
                error.errorCode == ERROR_HOST_LOOKUP -> BrowserFailure.Kind.NOT_FOUND
                error.errorCode == ERROR_CONNECT || error.errorCode == ERROR_IO || error.errorCode == ERROR_TIMEOUT ->
                    BrowserFailure.Kind.NO_ANSWER
                error.errorCode == ERROR_FAILED_SSL_HANDSHAKE -> BrowserFailure.Kind.CERTIFICATE
                error.errorCode == ERROR_UNSAFE_RESOURCE -> BrowserFailure.Kind.UNSAFE
                else -> BrowserFailure.Kind.OTHER
            }
            fail(tab, request.url?.toString().orEmpty(), kind, error.description?.toString().orEmpty())
        }

        override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, errorResponse: WebResourceResponse) {
            if (view === tab.view && request.isForMainFrame) tab.status = errorResponse.statusCode
        }

        // Never gone past, and there is no button that would: a page whose
        // certificate is wrong may be anybody's.
        @android.annotation.SuppressLint("WebViewClientOnReceivedSslError")
        override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
            handler.cancel()
            val url = error.url.orEmpty()
            if (view === tab.view && url == tab.asked) fail(tab, url, BrowserFailure.Kind.CERTIFICATE)
        }

        override fun onReceivedHttpAuthRequest(view: WebView, handler: HttpAuthHandler, host: String?, realm: String?) {
            handler.cancel()
            if (tab.id == activeId) notice(BrowserNotice.LOGIN_REFUSED)
        }

        @RequiresApi(Build.VERSION_CODES.O_MR1)
        override fun onSafeBrowsingHit(view: WebView, request: WebResourceRequest, threatType: Int, callback: SafeBrowsingResponse) {
            // No report: that would tell Google which page it was.
            callback.backToSafety(false)
            if (view === tab.view && request.isForMainFrame) fail(tab, request.url?.toString().orEmpty(), BrowserFailure.Kind.UNSAFE)
        }

        /**
         * The page's own process ended: it crashed, or the phone wanted its
         * memory. Answering true is what keeps the keyboard from ending with
         * it; the view is of no more use.
         */
        @RequiresApi(Build.VERSION_CODES.O)
        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
            DebugLog.w(TAG, if (detail.didCrash()) "the page's process crashed" else "the page's process was ended for its memory")
            if (view !== tab.view) return true
            val looking = tab.id == activeId && frame != null
            tab.view = null
            tab.saved = null
            endCall(tab)
            if (looking) {
                dismissCard()
                leaveFullScreen()
                if (host.currentText()?.field in PageFields) host.endText()
                bridge.forget()
            }
            (view as BrowserWebView).letGo()
            tab.loading = false
            tab.canBack = false
            tab.canForward = false
            if (looking) tab.failure = BrowserFailure(BrowserFailure.Kind.CRASHED, BrowserAddress.hostOf(tab.url))
            publish()
            return true
        }
    }

    private inner class PageChrome(private val tab: Tab) : WebChromeClient() {

        private val up: Boolean get() = tab.id == activeId && frame != null

        override fun onProgressChanged(view: WebView, newProgress: Int) {
            if (view !== tab.view) return
            tab.progress = newProgress
            publish()
        }

        override fun onReceivedTitle(view: WebView, title: String?) {
            if (view !== tab.view || tab.failure != null) return
            tab.title = title.orEmpty()
            publish()
            if (!tab.incognito && !tab.keepsNothing) BrowserStore.titled(context, view.url.orEmpty(), tab.title)
        }

        /** `window.open`, or a link that asks for a window: a tab, when a tap was behind it. */
        override fun onCreateWindow(view: WebView, isDialog: Boolean, isUserGesture: Boolean, resultMsg: Message): Boolean {
            if (!isUserGesture || !up) return false
            if (tabs.size >= MAX_TABS) {
                notice(BrowserNotice.TAB_LIMIT)
                return false
            }
            val transport = resultMsg.obj as? WebView.WebViewTransport ?: return false
            val opened = Tab(nextId++, tab.incognito, tab.keepsNothing).apply { desktop = tab.desktop }
            val page = makeView(opened, frame?.dark == true) ?: return false
            tabs.add(tabs.indexOf(tab) + 1, opened)
            transport.webView = page
            resultMsg.sendToTarget()
            show(opened)
            return true
        }

        override fun onCloseWindow(window: WebView) {
            main.post { tabs.firstOrNull { it.view === window }?.let { closeTab(it.id) } }
        }

        override fun onJsAlert(view: WebView, url: String?, message: String?, result: JsResult): Boolean =
            ask(result) { BrowserCard.Message(BrowserAddress.hostOf(url.orEmpty()), message.orEmpty(), question = false) }

        override fun onJsConfirm(view: WebView, url: String?, message: String?, result: JsResult): Boolean =
            ask(result) { BrowserCard.Message(BrowserAddress.hostOf(url.orEmpty()), message.orEmpty(), question = true) }

        override fun onJsPrompt(view: WebView, url: String?, message: String?, defaultValue: String?, result: JsPromptResult): Boolean {
            val asked = ask(result) { BrowserCard.Prompt(BrowserAddress.hostOf(url.orEmpty()), message.orEmpty(), PromptHint.TEXT) }
            if (asking === result) beginPanelText(BrowserTextField.PROMPT, defaultValue.orEmpty(), selected = true)
            return asked
        }

        // Leaving is what was asked for; a page does not get to argue.
        override fun onJsBeforeUnload(view: WebView, url: String?, message: String?, result: JsResult): Boolean {
            result.confirm()
            return true
        }

        private fun ask(result: JsResult, card: () -> BrowserCard): Boolean {
            if (!up) {
                result.cancel()
                return true
            }
            card(card())
            asking = result
            return true
        }

        override fun onPermissionRequest(request: PermissionRequest) {
            request.deny()
            if (up) notice(BrowserNotice.PERMISSION_REFUSED)
        }

        override fun onGeolocationPermissionsShowPrompt(origin: String?, callback: GeolocationPermissions.Callback) {
            callback.invoke(origin, false, false)
            if (up) notice(BrowserNotice.LOCATION_REFUSED)
        }

        override fun onShowFileChooser(view: WebView, picked: ValueCallback<Array<Uri>>, params: FileChooserParams): Boolean {
            picked.onReceiveValue(null)
            if (up) notice(BrowserNotice.NO_UPLOADS)
            return true
        }

        /** A video made as large as it goes: as large as the panel is. */
        override fun onShowCustomView(view: View, callback: CustomViewCallback) {
            val holder = frame
            if (!up || holder == null || fullScreen != null) {
                callback.onCustomViewHidden()
                return
            }
            fullScreen = view
            fullScreenEnd = callback
            holder.addView(view, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        }

        override fun onHideCustomView() = leaveFullScreen()
    }

    private companion object {
        const val TAG = "browser"

        /** Enough for what is read at a keyboard, and each is only an address until it is looked at. */
        const val MAX_TABS = 20

        /** The pages rest this long after the panel closes, then go. */
        const val IDLE_MS = 3 * 60_000L
        const val SAVE_DELAY_MS = 1_500L
        const val NOTICE_MS = 3_500L
        const val OFFERS = 12
        const val FULL = 100
        const val STATUS_OK = 200
        const val KIND_FACTOR = 31

        /** How far a page scrolls one way before the bars fold away or come back. */
        const val BARS_SCROLL_DP = 24
        const val BARS_SETTLE_MS = 350L

        const val PICKER_DELAY_MS = 350L
        const val AFTER_EDIT_MS = 400L
        const val SHOW_FIELD_MS = 350L
        const val WATCH_MS = 1_200L
        val AfterTouch = longArrayOf(90, 300, 800, 1_600)
        val AfterEnter = longArrayOf(250, 900)

        val PageFields = setOf(BrowserTextField.PAGE, BrowserTextField.PLAIN)
    }
}
