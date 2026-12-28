package com.wasimaster.wmkeyboard.ime.floating

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.input.InputManager
import android.os.Build
import android.provider.Settings
import android.util.DisplayMetrics
import android.view.Display
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.FrameLayout
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import androidx.annotation.RequiresApi
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import com.wasimaster.wmkeyboard.core.media.gallery.edit.BrushKind
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.ime.KeyboardViewLifecycleOwner
import com.wasimaster.wmkeyboard.ime.R
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Drawing over the app on screen (#1954), a part of the Handwriting tool:
 * two overlays, through the "Display over other apps" grant the floating
 * button has. One is the canvas, over the whole screen, and the other, on
 * top of it, the bar with the pens. Nothing drawn here is read as text.
 *
 * With the pen up every touch on the screen draws, but for the status bar,
 * the navigation bar and the bar here, which stay above the canvas. A frame
 * round the screen says so. With the pen put down the ink stays and every
 * touch goes to the app: Android lets a touch through an overlay only when
 * it is see-through enough, so the ink is a little faint then.
 *
 * There is always a way out. Back puts the pen down, or closes an empty
 * canvas. Home, the recent apps and the lock put it down too, so a screen
 * opened from there takes touches at once. The cross on the bar closes.
 */
internal class ScreenDrawingOverlay(
    private val context: Context,
    private val host: Host,
) {

    interface Host {
        val settings: KeyboardSettings

        /** Android's own screenshot can be taken from here. */
        val canScreenshot: Boolean

        /** The drawing came up, went, or its pen was put down or taken up. */
        fun drawingOverlayChanged()

        /** The pen was taken up: a keyboard on screen is in the way. */
        fun penTakenUp()
        fun haptic()

        /** Takes a picture of the screen with the drawing on it. */
        fun screenshotDrawing()
        fun saveDrawing(picture: Picture)
        fun shareDrawing(picture: Picture)
    }

    /** The drawing as it is on screen now. [render] makes the bitmap, off the main thread, and the caller recycles it. */
    class Picture(private val drawing: ScreenDrawing, private val width: Int, private val height: Int) {
        fun render(): Bitmap? = InkPainter.picture(drawing, width, height)
    }

    private val state = ScreenDrawingState()
    private val lifecycle = KeyboardViewLifecycleOwner().apply { onCreate() }
    private var canvas: ScreenDrawingCanvas? = null
    private var canvasHost: CanvasHost? = null
    private var canvasParams: WindowManager.LayoutParams? = null
    private var bar: View? = null
    private var barParams: WindowManager.LayoutParams? = null

    /** The docked keyboard's top on screen, which the bar stays above; null while it is down. */
    private var ceilingPx: Int? = null

    val showing: Boolean get() = canvasHost != null

    /** Up, with the pen in hand: the screen is the drawing's. */
    val penUp: Boolean get() = showing && state.penUp

    /** Where the bar was left and what each brush was set to: the window's own memory, not a setting. */
    private val prefs by lazy { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }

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

    // ---- up and down ----

    /** Puts an empty canvas up, or takes the pen of the one that is. False when Android refuses the windows. */
    fun open(): Boolean {
        if (showing) {
            setPen(true)
            return true
        }
        if (!Settings.canDrawOverlays(context)) return false
        state.settings = host.settings
        state.canScreenshot = host.canScreenshot
        state.reset()
        loadBrushes()

        val drawn = ScreenDrawingCanvas(windowContext, canvasHooks).apply {
            contentDescription = context.getString(R.string.ime_screen_drawing_label)
        }
        val frame = CanvasHost(windowContext).apply {
            addView(drawn, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        }
        val match = WindowManager.LayoutParams.MATCH_PARENT
        val canvasLayout = params(match, match).apply {
            title = "WM Keyboard screen drawing"
            penFlags(this, up = true)
        }
        if (runCatching { windowManager.addView(frame, canvasLayout) }.isFailure) return false
        canvas = drawn
        canvasHost = frame
        canvasParams = canvasLayout

        val wrap = WindowManager.LayoutParams.WRAP_CONTENT
        val barLayout = params(wrap, wrap).apply { title = "WM Keyboard screen drawing bar" }
        val barView = barHost()
        lifecycle.attachTo(barView)
        lifecycle.onResume()
        if (runCatching { windowManager.addView(barView, barLayout) }.isFailure) {
            // A canvas with no bar would be a screen nobody could get back.
            close()
            return false
        }
        bar = barView
        barParams = barLayout
        listenForHome(true)
        host.drawingOverlayChanged()
        return true
    }

    /** Takes both windows down and lets go of the drawing. Safe to call when nothing is up. */
    fun close() {
        val frame = canvasHost ?: return
        listenForHome(false)
        bar?.let { runCatching { windowManager.removeViewImmediate(it) } }
        runCatching { windowManager.removeViewImmediate(frame) }
        canvas = null
        canvasHost = null
        canvasParams = null
        bar = null
        barParams = null
        lifecycle.onStop()
        state.reset()
        host.drawingOverlayChanged()
    }

    /** Puts the pen down, if one is up: the ink stays, and the app has the touches. */
    fun penDown() = setPen(false)

    private fun setPen(up: Boolean) {
        val frame = canvasHost ?: return
        val layout = canvasParams ?: return
        if (state.penUp == up) return
        state.penUp = up
        state.more = false
        state.asking = false
        canvas?.framed = up
        penFlags(layout, up)
        runCatching { windowManager.updateViewLayout(frame, layout) }
        if (up) host.penTakenUp()
        host.drawingOverlayChanged()
    }

    /**
     * Pen [up], the canvas takes every touch, and the key focus for Back, as
     * the floating button's quick menu does; it is never what the keyboard
     * types into. Down, it takes neither.
     */
    private fun penFlags(layout: WindowManager.LayoutParams, up: Boolean) {
        val quiet = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        layout.flags = if (up) {
            (layout.flags and quiet.inv()) or WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM
        } else {
            (layout.flags or quiet) and WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM.inv()
        }
        layout.alpha = if (up) 1f else seeThroughAlpha()
    }

    /** As solid as an overlay may be for Android 12 and later to let touches through it. */
    private fun seeThroughAlpha(): Float {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return 1f
        val most = runCatching {
            context.getSystemService(InputManager::class.java).maximumObscuringOpacityForTouch
        }.getOrDefault(SEE_THROUGH_ALPHA)
        return min(SEE_THROUGH_ALPHA, most)
    }

    /**
     * The bar and the frame out of the picture ([aside]) while Android takes
     * a screenshot of the app with the drawing, and back once it has.
     */
    fun stepAside(aside: Boolean) {
        val view = bar ?: return
        view.visibility = if (aside) View.INVISIBLE else View.VISIBLE
        canvas?.framed = !aside && state.penUp
    }

    /** Back: what is open on the bar first, then the pen, and an empty canvas goes. */
    private fun back() {
        when {
            state.asking -> state.asking = false
            state.more -> state.more = false
            state.drawing.hasInk -> setPen(false)
            else -> close()
        }
    }

    /** The cross: at once for an empty canvas, and after a question for one with something on it. */
    private fun askToClose() {
        host.haptic()
        if (state.drawing.hasInk) {
            state.more = false
            state.asking = true
        } else {
            close()
        }
    }

    // ---- the drawing ----

    private val canvasHooks = object : ScreenDrawingCanvas.Host {
        override val brush: BrushKind get() = state.brush
        override val choice: BrushChoice get() = state.choice
        override val stylusOnly: Boolean get() = host.settings.handwritingStylusOnly

        override fun drawingChanged(drawing: ScreenDrawing) {
            state.drawing = drawing
        }

        override fun lineStarted() {
            state.more = false
            state.asking = false
        }
    }

    private fun change(edit: (ScreenDrawing) -> ScreenDrawing) {
        val next = edit(state.drawing)
        if (next === state.drawing) return
        host.haptic()
        state.drawing = next
        canvas?.drawing = next
    }

    /** What the canvas shows now, or null with nothing drawn. */
    private fun picture(): Picture? {
        val view = canvas ?: return null
        if (!state.drawing.hasInk || view.width == 0 || view.height == 0) return null
        return Picture(state.drawing, view.width, view.height)
    }

    private val actions = object : ScreenDrawingActions {
        override fun move(event: MotionEvent): Boolean = onMove(event)

        override fun pick(brush: BrushKind) {
            host.haptic()
            // The one in hand again: its colour and its width.
            if (state.brush == brush) {
                state.more = !state.more
            } else {
                state.brush = brush
                prefs.edit { putString(KEY_BRUSH, brush.name) }
                canvas?.refresh()
            }
        }

        override fun choose(choice: BrushChoice, done: Boolean) {
            state.choices = state.choices + (state.brush to choice)
            canvas?.refresh()
            if (done) saveBrush(state.brush, choice)
        }

        override fun undo() = change { it.undo() }
        override fun redo() = change { it.redo() }
        override fun clear() = change { it.wiped() }

        override fun more() {
            host.haptic()
            state.asking = false
            state.more = !state.more
        }

        override fun pen(up: Boolean) {
            host.haptic()
            setPen(up)
        }

        override fun save() {
            host.haptic()
            picture()?.let(host::saveDrawing)
        }

        override fun share() {
            host.haptic()
            val picture = picture() ?: return
            // The list of apps opens under the canvas, and has to take touches.
            setPen(false)
            host.shareDrawing(picture)
        }

        override fun screenshot() {
            host.haptic()
            state.more = false
            host.screenshotDrawing()
        }

        override fun askToClose() = this@ScreenDrawingOverlay.askToClose()

        override fun answer(close: Boolean) {
            host.haptic()
            if (close) this@ScreenDrawingOverlay.close() else state.asking = false
        }
    }

    // ---- the brushes, kept ----

    private fun loadBrushes() {
        state.brush = BrushChoice.BRUSHES.firstOrNull { it.name == prefs.getString(KEY_BRUSH, null) } ?: BrushKind.PEN
        // A drawing never begins with nothing to rub out.
        if (state.brush == BrushKind.ERASER) state.brush = BrushKind.PEN
        state.choices = BrushChoice.BRUSHES.associateWith { brush ->
            val usual = BrushChoice.defaultOf(brush)
            BrushChoice(
                color = prefs.getInt(KEY_COLOR + brush.name, usual.color),
                size = prefs.getFloat(KEY_SIZE + brush.name, usual.size).coerceIn(BrushChoice.MIN_SIZE, BrushChoice.MAX_SIZE),
            )
        }
    }

    private fun saveBrush(brush: BrushKind, choice: BrushChoice) = prefs.edit {
        putInt(KEY_COLOR + brush.name, choice.color)
        putFloat(KEY_SIZE + brush.name, choice.size)
    }

    // ---- where the bar is ----

    /** Keeps the bar above [topPx], the docked keyboard's top on screen, or lets it back down when null. */
    fun keepAbove(topPx: Int?) {
        if (topPx == ceilingPx) return
        ceilingPx = topPx
        placeBar()
    }

    /** The screen changed shape. The canvas follows on its own, and the drawing with it. */
    fun relayout() = placeBar()

    private fun placeBar() {
        val view = bar ?: return
        val layout = barParams ?: return
        if (view.width == 0 || view.height == 0) return
        val room = barRoom(view.width, view.height)
        val x = room.left + (prefs.getFloat(KEY_X, 0.5f).coerceIn(0f, 1f) * room.width).roundToInt()
        val rest = room.top + (prefs.getFloat(KEY_Y, 1f).coerceIn(0f, 1f) * room.height).roundToInt()
        val y = ceilingPx?.let { min(rest, it - view.height).coerceAtLeast(room.top) } ?: rest
        // Out of sight until its first place is known.
        view.alpha = 1f
        if (layout.x == x && layout.y == y) return
        layout.x = x
        layout.y = y
        runCatching { windowManager.updateViewLayout(view, layout) }
    }

    /** Where the bar's top left corner may be: clear of the system bars and a cutout, its shadow's room allowed over them. */
    private class BarRoom(val left: Int, val top: Int, val width: Int, val height: Int)

    @SuppressLint("DiscouragedApi", "InternalInsetResource")
    private fun barRoom(barWidth: Int, barHeight: Int): BarRoom {
        val screenW: Int
        val screenH: Int
        val edges = IntArray(4)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val metrics = windowManager.currentWindowMetrics
            screenW = metrics.bounds.width()
            screenH = metrics.bounds.height()
            val insets = metrics.windowInsets
                .getInsetsIgnoringVisibility(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            edges[0] = insets.left
            edges[1] = insets.top
            edges[2] = insets.right
            edges[3] = insets.bottom
        } else {
            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay.getRealMetrics(metrics)
            screenW = metrics.widthPixels
            screenH = metrics.heightPixels
            val id = context.resources.getIdentifier("status_bar_height", "dimen", "android")
            edges[1] = if (id != 0) context.resources.getDimensionPixelSize(id) else dp(STATUS_BAR_FALLBACK_DP)
            edges[3] = dp(NAV_BAR_FALLBACK_DP)
        }
        val shadow = dp(DRAWING_BAR_SHADOW_DP)
        val left = (edges[0] - shadow).coerceAtLeast(0)
        val top = (edges[1] - shadow).coerceAtLeast(0)
        val right = (screenW - (edges[2] - shadow).coerceAtLeast(0) - barWidth).coerceAtLeast(left)
        val bottom = (screenH - (edges[3] - shadow).coerceAtLeast(0) - barHeight).coerceAtLeast(top)
        return BarRoom(left, top, right - left, bottom - top)
    }

    private var grabX = 0f
    private var grabY = 0f

    /** A drag of the bar's top strip, by where the finger is on the screen: the bar moves under it. */
    private fun onMove(event: MotionEvent): Boolean {
        val view = bar ?: return false
        val layout = barParams ?: return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                grabX = event.rawX - layout.x
                grabY = event.rawY - layout.y
            }
            MotionEvent.ACTION_MOVE -> {
                val room = barRoom(view.width, view.height)
                layout.x = (event.rawX - grabX).roundToInt().coerceIn(room.left, room.left + room.width)
                layout.y = (event.rawY - grabY).roundToInt().coerceIn(room.top, room.top + room.height)
                runCatching { windowManager.updateViewLayout(view, layout) }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val room = barRoom(view.width, view.height)
                prefs.edit {
                    putFloat(KEY_X, if (room.width == 0) 0.5f else (layout.x - room.left).toFloat() / room.width)
                    putFloat(KEY_Y, if (room.height == 0) 1f else (layout.y - room.top).toFloat() / room.height)
                }
            }
        }
        return true
    }

    // ---- windows ----

    private fun params(width: Int, height: Int): WindowManager.LayoutParams {
        val flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            // The canvas is a plain view and wants the graphics chip.
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
        return WindowManager.LayoutParams(width, height, type, flags, PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.START
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) setFitInsetsTypes(0)
        }
    }

    private fun barHost(): View = FrameLayout(windowContext).apply {
        alpha = 0f
        addView(
            ComposeView(windowContext).apply {
                setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
                setContent { ScreenDrawingBar(state, actions) }
            },
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT),
        )
        // The bar grows and shrinks as it opens: it stays where it was left on the screen, whole.
        addOnLayoutChangeListener { view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom ->
            if (right - left != oldRight - oldLeft || bottom - top != oldBottom - oldTop) view.post { placeBar() }
        }
    }

    /** Home, the recent apps, the lock and the power menu: each opens something the canvas would lie over. */
    private val homeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) = penDown()
    }
    private var listening = false

    @Suppress("DEPRECATION") // Sending it is what Android 12 closed; hearing it still works, and nothing replaces it.
    private fun listenForHome(on: Boolean) {
        if (on == listening) return
        listening = on
        runCatching {
            if (on) {
                ContextCompat.registerReceiver(
                    context,
                    homeReceiver,
                    IntentFilter(Intent.ACTION_CLOSE_SYSTEM_DIALOGS),
                    // Some versions send it from the system's own screens, which are other apps; all it does here is put a pen down.
                    ContextCompat.RECEIVER_EXPORTED,
                )
            } else {
                context.unregisterReceiver(homeReceiver)
            }
        }
    }

    /** The canvas' window: Back, either way Android sends it. */
    private inner class CanvasHost(context: Context) : FrameLayout(context) {

        private var backCallback: Any? = null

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
    }

    private companion object {
        const val PREFS = "screen_drawing"
        const val KEY_X = "x"
        const val KEY_Y = "y"
        const val KEY_BRUSH = "brush"
        const val KEY_COLOR = "color_"
        const val KEY_SIZE = "size_"

        /** Under Android's limit of 0.8 with something to spare. */
        const val SEE_THROUGH_ALPHA = 0.75f
        const val STATUS_BAR_FALLBACK_DP = 24
        const val NAV_BAR_FALLBACK_DP = 48
    }
}
