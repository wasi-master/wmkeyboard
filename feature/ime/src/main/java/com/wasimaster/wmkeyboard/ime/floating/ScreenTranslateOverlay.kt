package com.wasimaster.wmkeyboard.ime.floating

import android.content.Context
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.os.Build
import android.provider.Settings
import android.util.DisplayMetrics
import android.view.Display
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.unit.IntOffset
import com.wasimaster.wmkeyboard.core.accessibility.ScreenBox
import com.wasimaster.wmkeyboard.core.accessibility.ScreenPiece
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.ime.KeyboardViewLifecycleOwner
import kotlin.math.roundToInt

/**
 * Translate the screen's windows (#1592): overlays, through the "Display over
 * other apps" grant the floating button has. Only one is ever up:
 *
 * - a small one with the bar, while the screen is read and to say that there
 *   is nothing to show. It takes touches on itself and nowhere else. While
 *   the screen is read nothing may cover the app: Android leaves a window
 *   covered by another out of what an accessibility service can see.
 * - the whole screen, from when the translating starts. It is washed over
 *   from the first moment, so it never takes a touch without being seen to.
 *
 * With the keyboard down the full window takes the key focus, for Back, as
 * the button's quick menu does, and is never an input-method target. Losing
 * that focus again means something else came up (another app, the home
 * screen, the notification shade), and then it closes. With the keyboard up
 * the focus stays the app's field's, and Back comes through the keyboard.
 */
internal class ScreenTranslateOverlay(
    private val context: Context,
    private val onClosed: () -> Unit,
    private val onCopy: (String) -> Unit,
    private val onSettings: () -> Unit,
    /** The language chip on the bar was tapped: the list of languages to translate into goes up. */
    private val onPick: () -> Unit,
    /** A language was picked from that list. */
    private val onLanguage: (String) -> Unit,
) {

    val state = ScreenTranslateState()

    private val lifecycle = KeyboardViewLifecycleOwner().apply { onCreate() }
    private var view: View? = null

    /** The whole-screen window is the one up. */
    private var full = false

    val showing: Boolean get() = view != null

    /** As [FloatingButton]'s: a window context of the overlay type from API 30. */
    private val windowContext: Context by lazy {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                val display = context.getSystemService(DisplayManager::class.java)
                    .getDisplay(Display.DEFAULT_DISPLAY)
                context.createDisplayContext(display)
                    .createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null)
            }.getOrNull() ?: context.applicationContext
        } else {
            context.applicationContext
        }
    }

    private val windowManager: WindowManager
        get() = windowContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager

    private fun dp(value: Int): Int = (value * context.resources.displayMetrics.density).roundToInt()

    /** The part of the screen to read: all of it, or what is above the docked keyboard's top, [keyboardTop]. */
    fun areaAbove(keyboardTop: Int?): ScreenBox {
        val (width, height) = screenSize()
        return ScreenBox(0, 0, width, keyboardTop?.coerceIn(0, height) ?: height)
    }

    /** Puts the bar up, reading. False without the grant, or when Android refuses the window. */
    fun open(settings: KeyboardSettings, area: ScreenBox): Boolean {
        close()
        if (!Settings.canDrawOverlays(context)) return false
        state.settings = settings
        state.stage = ScreenTranslateStage.READING
        state.area = area
        state.bottomPx = (screenSize().second - area.bottom).coerceAtLeast(0)
        return showPill()
    }

    /** Covers the screen with [pieces]' translations, none of which has come yet. */
    fun cover(pieces: List<ScreenPiece>, takesFocus: Boolean): Boolean {
        state.pieces = pieces
        state.translations = emptyList()
        state.picking = false
        state.stage = ScreenTranslateStage.TRANSLATING
        return fullWindow(takesFocus)
    }

    /**
     * The list of languages to translate into, over the screen (Telegram
     * 17733). From the small bar the whole-screen window comes up for it.
     */
    fun pickLanguage(takesFocus: Boolean) {
        if (view == null) return
        state.opened = null
        state.picking = true
        if (!full && !fullWindow(takesFocus)) close()
    }

    /** The list put away with nothing picked: back to what was there, the small bar if nothing was translated. */
    fun cancelPick() {
        if (!state.picking) return
        state.picking = false
        if (state.translations.none { it != null }) {
            if (state.message != null) {
                if (!showPill()) close()
            } else {
                close()
            }
        }
    }

    /** The whole-screen window, with what [state] holds. */
    private fun fullWindow(takesFocus: Boolean): Boolean {
        val layout = params(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT).apply {
            gravity = Gravity.TOP or Gravity.START
            title = "WM Keyboard screen translation"
            if (takesFocus) {
                flags = (flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()) or
                    WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM
            }
        }
        val content = host {
            ScreenTranslateContent(
                state,
                onClose = ::close,
                onCopy = onCopy,
                onSettings = onSettings,
                onPick = onPick,
                onLanguage = onLanguage,
                onPickCancel = ::cancelPick,
            )
        }
        if (!swap(content, layout)) return false
        full = true
        // Where the window really starts (a cutout can move it), so a place on screen lands where it is.
        content.post {
            if (view !== content) return@post
            val at = IntArray(2)
            content.getLocationOnScreen(at)
            state.windowOrigin = IntOffset(at[0], at[1])
        }
        return true
    }

    /**
     * Done. [message] says what went wrong or was left out. With no
     * translation to show it goes on the small bar, and the screen is the
     * app's again.
     */
    fun finish(message: String?, fixable: Boolean = false) {
        if (view == null) return
        state.message = message
        state.fixable = fixable
        state.stage = ScreenTranslateStage.DONE
        val nothing = state.translations.none { it != null }
        when {
            !nothing -> Unit
            message == null -> close()
            full -> if (!showPill()) close()
        }
    }

    /** Takes down whatever is up and forgets the texts. Safe to call when nothing is. */
    fun close() {
        val current = view ?: return
        view = null
        full = false
        runCatching { windowManager.removeViewImmediate(current) }
        lifecycle.onStop()
        state.pieces = emptyList()
        state.translations = emptyList()
        state.message = null
        state.fixable = false
        state.original = false
        state.opened = null
        state.picking = false
        state.windowOrigin = null
        onClosed()
    }

    /** Back: the card first, then all of it, the bar on its own included. True when there was something to close. */
    fun back(): Boolean {
        if (view == null) return false
        when {
            state.picking -> cancelPick()
            state.opened != null -> state.opened = null
            else -> close()
        }
        return true
    }

    private fun showPill(): Boolean {
        val wrap = WindowManager.LayoutParams.WRAP_CONTENT
        val layout = params(wrap, wrap).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = state.bottomPx + dp(BAR_LIFT_DP - BAR_SHADOW_DP)
            title = "WM Keyboard screen translation bar"
        }
        val shown = swap(host { ScreenTranslatePill(state, onClose = ::close, onSettings = onSettings, onPick = onPick) }, layout)
        if (shown) full = false
        return shown
    }

    /** Puts [next] up and takes down the one before it. Closes everything when Android refuses it. */
    private fun swap(next: View, layout: WindowManager.LayoutParams): Boolean {
        val before = view
        lifecycle.attachTo(next)
        lifecycle.onResume()
        if (runCatching { windowManager.addView(next, layout) }.isFailure) {
            if (before != null) close() else lifecycle.onStop()
            return false
        }
        // First, so the window going is not taken for this one losing the focus.
        view = next
        if (before != null) runCatching { windowManager.removeViewImmediate(before) }
        return true
    }

    private fun params(width: Int, height: Int): WindowManager.LayoutParams {
        val flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
        return WindowManager.LayoutParams(width, height, type, flags, PixelFormat.TRANSLUCENT).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) setFitInsetsTypes(0)
        }
    }

    private fun screenSize(): Pair<Int, Int> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.currentWindowMetrics.bounds
            bounds.width() to bounds.height()
        } else {
            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay.getRealMetrics(metrics)
            metrics.widthPixels to metrics.heightPixels
        }

    private fun host(content: @Composable () -> Unit): View = WindowHost(windowContext).apply {
        addView(
            ComposeView(windowContext).apply {
                setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
                setContent(content)
            },
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT),
        )
    }

    /** A window's view: Back, either way Android sends it, and the loss of the focus. */
    private inner class WindowHost(context: Context) : FrameLayout(context) {

        private var backCallback: Any? = null
        private var focused = false

        override fun onAttachedToWindow() {
            super.onAttachedToWindow()
            // The app takes predictive back, so from Android 13 Back is a callback and no key.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) listenForBack()
        }

        override fun onDetachedFromWindow() {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) stopListeningForBack()
            super.onDetachedFromWindow()
        }

        @RequiresApi(Build.VERSION_CODES.TIRAMISU)
        private fun listenForBack() {
            val callback = OnBackInvokedCallback { back() }
            findOnBackInvokedDispatcher()
                ?.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, callback)
            backCallback = callback
        }

        @RequiresApi(Build.VERSION_CODES.TIRAMISU)
        private fun stopListeningForBack() {
            (backCallback as? OnBackInvokedCallback)?.let {
                findOnBackInvokedDispatcher()?.unregisterOnBackInvokedCallback(it)
            }
            backCallback = null
        }

        override fun dispatchKeyEvent(event: KeyEvent): Boolean {
            if (event.keyCode != KeyEvent.KEYCODE_BACK) return super.dispatchKeyEvent(event)
            if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) back()
            return true
        }

        override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
            super.onWindowFocusChanged(hasWindowFocus)
            if (hasWindowFocus) {
                focused = true
            } else if (focused) {
                // Not from inside the callback: closing takes this very view down.
                post { if (view === this) close() }
            }
        }
    }
}
