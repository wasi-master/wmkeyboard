package com.wasimaster.wmkeyboard.ime.browser

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Rect
import android.os.Build
import android.view.ActionMode
import android.view.Menu
import android.view.MenuInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.WebSettings
import android.webkit.WebView
import android.widget.FrameLayout
import android.widget.PopupMenu

/**
 * One tab's page. The WebView as it is, with two things of a keyboard's: the
 * floating Copy and Paste bar is replaced by the panel's own (Android's would
 * have to open in an app's window, and this view is in the keyboard's), and
 * the panel is told of touches, which is when a field in the page may have
 * been tapped.
 */
@SuppressLint("ViewConstructor")
internal class BrowserWebView(context: Context, private val events: Events) : WebView(context) {

    interface Events {
        fun onPageTouched(view: BrowserWebView)
        fun onPageTouchEnded(view: BrowserWebView)

        /** Text was selected, or let go. */
        fun onPageSelection(view: BrowserWebView, on: Boolean)

        /** The page scrolled to [top] pixels from its start, by [dy] since the last time. */
        fun onPageScrolled(view: BrowserWebView, top: Int, dy: Int) = Unit
    }

    private var selection: QuietActionMode? = null

    /** The user agent the WebView came with, for the way back from the desktop one. */
    private var ownAgent: String = ""

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                // The page scrolls, not the panel it is in.
                parent?.requestDisallowInterceptTouchEvent(true)
                if (!isFocused) requestFocus()
                events.onPageTouched(this)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> events.onPageTouchEnded(this)
        }
        return super.onTouchEvent(event)
    }

    override fun onScrollChanged(l: Int, t: Int, oldl: Int, oldt: Int) {
        super.onScrollChanged(l, t, oldl, oldt)
        if (t != oldt) events.onPageScrolled(this, t, t - oldt)
    }

    override fun startActionMode(callback: ActionMode.Callback): ActionMode = startActionMode(callback, ActionMode.TYPE_PRIMARY)

    /**
     * The page wants its selection bar. It gets one that draws nothing: told
     * there is none, the WebView would drop the selection.
     */
    override fun startActionMode(callback: ActionMode.Callback, type: Int): ActionMode {
        val mode = QuietActionMode(this, callback) { ended ->
            if (selection === ended) {
                selection = null
                events.onPageSelection(this, false)
            }
        }
        selection = mode
        mode.type = type
        events.onPageSelection(this, true)
        return mode
    }

    /** Lets the selected text go. */
    fun endSelection() {
        selection?.finish()
    }

    /** What a page may and may not do here; the same for every tab. */
    @SuppressLint("SetJavaScriptEnabled")
    fun configure(desktop: Boolean, textZoom: Int) {
        ownAgent = settings.userAgentString.orEmpty()
        settings.apply {
            // A browser without scripts opens hardly a page. No object of the
            // keyboard's is ever added to them (addJavascriptInterface).
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            @Suppress("DEPRECATION")
            allowFileAccessFromFileURLs = false
            @Suppress("DEPRECATION")
            allowUniversalAccessFromFileURLs = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) safeBrowsingEnabled = true
            setGeolocationEnabled(false)
            mediaPlaybackRequiresUserGesture = true
            setSupportMultipleWindows(true)
            javaScriptCanOpenWindowsAutomatically = false
            setSupportZoom(true)
            builtInZoomControls = true
            displayZoomControls = false
            useWideViewPort = true
            loadWithOverviewMode = true
        }
        settings.textZoom = textZoom
        setDesktop(desktop)
        isVerticalScrollBarEnabled = true
        isFocusable = true
        isFocusableInTouchMode = true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            // The page's own process may go first when the panel is not up.
            setRendererPriorityPolicy(RENDERER_PRIORITY_BOUND, true)
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        }
    }

    fun setDesktop(on: Boolean) {
        settings.userAgentString = if (on) BrowserAddress.desktopAgent(ownAgent) else ownAgent
    }

    /** Takes the view out of whatever holds it and gives back what it took. */
    fun letGo() {
        (parent as? ViewGroup)?.removeView(this)
        setDownloadListener(null)
        setFindListener(null)
        webChromeClient = null
        stopLoading()
        destroy()
    }
}

/** An [ActionMode] with a menu nobody sees; see [BrowserWebView.startActionMode]. */
private class QuietActionMode(
    private val view: View,
    private val callback: Callback,
    private val onEnd: (QuietActionMode) -> Unit,
) : ActionMode() {
    private val popup = PopupMenu(view.context, view)
    private var ended = false

    override fun finish() {
        if (ended) return
        ended = true
        callback.onDestroyActionMode(this)
        onEnd(this)
    }

    override fun getMenu(): Menu = popup.menu
    override fun getMenuInflater(): MenuInflater = popup.menuInflater
    override fun invalidate() = Unit
    override fun invalidateContentRect() = Unit
    override fun hide(duration: Long) = Unit
    override fun onWindowFocusChanged(hasWindowFocus: Boolean) = Unit
    override fun setTitle(title: CharSequence?) = Unit
    override fun setTitle(resId: Int) = Unit
    override fun setSubtitle(subtitle: CharSequence?) = Unit
    override fun setSubtitle(resId: Int) = Unit
    override fun setCustomView(view: View?) = Unit
    override fun getTitle(): CharSequence = ""
    override fun getSubtitle(): CharSequence = ""
    override fun getCustomView(): View? = null
}

/** Puts a page into the panel and says when the panel is on screen. The controller is the only one there is. */
interface BrowserPageHost {
    fun onFrameShown(frame: BrowserPageFrame)
    fun onFrameHidden(frame: BrowserPageFrame)
}

/**
 * The place in the panel the page goes into. Made anew each time the panel is
 * put together; the page itself is the controller's and moves from one to the
 * next, between the keyboard's panel and a floating box.
 */
@SuppressLint("ViewConstructor")
class BrowserPageFrame(
    context: Context,
    private val host: BrowserPageHost,
    /** Whether the panel around it is dark, which pages that have a dark look of their own follow. */
    val dark: Boolean,
) : FrameLayout(context) {

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (windowVisibility == VISIBLE) host.onFrameShown(this)
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        host.onFrameHidden(this)
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (!isAttachedToWindow) return
        if (visibility == VISIBLE) host.onFrameShown(this) else host.onFrameHidden(this)
    }

    // Asked of every child by the page's own scrolling; the panel has nothing to move for it.
    override fun requestChildRectangleOnScreen(child: View, rectangle: Rect?, immediate: Boolean): Boolean = false
}
