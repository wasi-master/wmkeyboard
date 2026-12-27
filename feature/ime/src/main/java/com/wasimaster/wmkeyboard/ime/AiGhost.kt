package com.wasimaster.wmkeyboard.ime

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Region
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.text.TextPaint
import android.text.TextUtils
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.Window
import android.view.inputmethod.CursorAnchorInfo
import android.widget.FrameLayout
import com.wasimaster.wmkeyboard.core.tools.AiContinuation
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Where the field's caret line is on screen, in screen px, for the faded AI
 * continuation drawn after it.
 *
 * [x] is the caret, [top] to [bottom] its line and [baseline] the line's
 * baseline. [left] and [right] are the editor's own edges where it said
 * them (Android 13 and later), so the faded text stops where the field's
 * own text would wrap; otherwise NaN. [rtl] when the caret sits in
 * right-to-left text, whose continuation runs leftward from it.
 */
internal data class GhostAnchor(
    val x: Float,
    val top: Float,
    val baseline: Float,
    val bottom: Float,
    val left: Float,
    val right: Float,
    val rtl: Boolean,
)

/**
 * The caret line from an editor's cursor report, or null when the report
 * left the insertion marker out or said it is scrolled out of sight.
 * Everything goes through the report's matrix, which takes the editor's
 * local coordinates to the screen's.
 */
internal fun ghostAnchorOf(info: CursorAnchorInfo): GhostAnchor? {
    val x = info.insertionMarkerHorizontal
    val top = info.insertionMarkerTop
    val bottom = info.insertionMarkerBottom
    if (x.isNaN() || top.isNaN() || bottom.isNaN() || bottom <= top) return null
    if (info.insertionMarkerFlags and CursorAnchorInfo.FLAG_HAS_INVISIBLE_REGION != 0) return null
    val baseline = info.insertionMarkerBaseline.takeUnless { it.isNaN() } ?: (bottom - (bottom - top) * DESCENT_SHARE)
    val matrix = info.matrix
    val points = floatArrayOf(x, top, x, baseline, x, bottom)
    matrix.mapPoints(points)
    var left = Float.NaN
    var right = Float.NaN
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        info.editorBoundsInfo?.editorBounds?.let { local ->
            val bounds = RectF(local)
            matrix.mapRect(bounds)
            left = bounds.left
            right = bounds.right
        }
    }
    val rtl = info.insertionMarkerFlags and CursorAnchorInfo.FLAG_IS_RTL != 0
    return GhostAnchor(points[0], points[1], points[3], points[5], left, right, rtl)
}

/** The part of a line below its baseline, for an editor that reports no baseline. */
private const val DESCENT_SHARE = 0.22f

/**
 * The AI continuation drawn as faded text right after what the user typed,
 * in the field itself (the idea is Coreply's; this is our own drawing).
 *
 * Drawn in the keyboard's own window, which already runs the full height of
 * the screen with the board at its bottom (#1123), as [PrivacyShade] is: no
 * permission to draw over other apps, no accessibility service, and it goes
 * away with the keyboard. A plain view rather than a Compose popup, since a
 * window of its own over the app makes Android 12 and 13 drop the app's taps
 * (see popup-windows-untrusted-touch), and rather than more of the keyboard's
 * frame, which would lay the whole keyboard out again as it moves.
 *
 * Only the text's own box takes touches: [touchRegion] adds it to the
 * window's touchable region and every other touch reaches the app. On the
 * box, a tap takes the whole continuation, a swipe in the reading direction
 * takes the next word (one more per further [WORD_STEP_DP]), and a hold
 * hides it for the field, as the strip chip does.
 *
 * Main thread only.
 */
internal class AiGhostOverlay(
    private val context: Context,
    private val requestInsets: () -> Unit,
) {
    /** The faded text tapped. */
    var onTap: () -> Unit = {}

    /** A swipe along it: one more word. */
    var onWord: () -> Unit = {}

    /** Held: gone, and not offered again in this field. */
    var onHold: () -> Unit = {}

    /** How [place] went. */
    enum class Placement {
        /** Drawn whole. */
        SHOWN,

        /** Drawn, but cut short at the field's edge: the strip chip shows it whole. */
        CUT,

        /** Not drawn: no anchor, no room, or under the board. */
        NONE,
    }

    private var view: GhostView? = null
    private var text: String? = null
    private var anchor: GhostAnchor? = null
    private var boardTop = Int.MAX_VALUE

    /**
     * Low memory mode: the window is only as tall as the keyboard, and this
     * view must not hold it open. As tall as the window lets it be, it made
     * one that wraps its content span the screen again.
     */
    var yieldsHeight = false
        set(value) {
            if (field == value) return
            field = value
            view?.requestLayout()
        }

    /** Whether the faded text is on screen now. */
    val showing: Boolean get() = view?.drawn == true

    /** Puts the view into [window]'s content frame, once, on top. False when the window is not laid out as AOSP lays one out. */
    fun attach(window: Window): Boolean {
        view?.let { if (it.parent != null) return true }
        val content = window.decorView.findViewById<ViewGroup>(android.R.id.content) as? FrameLayout ?: return false
        val ghost = GhostView(context)
        content.addView(
            ghost,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
        )
        view = ghost
        return true
    }

    /** Where the board starts, in window px, as the insets just worked it out. Nothing is drawn below it. */
    fun setBoardTop(px: Int) {
        if (px == boardTop) return
        boardTop = px
        relayout()
    }

    /**
     * The characters a tap would put after the caret, leading space and all,
     * or null to take the faded text down. Returns how it was placed.
     */
    fun setText(next: String?): Placement {
        text = next
        if (next == null) anchor = null
        return relayout()
    }

    /** The caret line moved (typing, scrolling, the field resizing); null when the field stopped saying where. */
    fun place(next: GhostAnchor?): Placement {
        anchor = next
        return relayout()
    }

    /** Takes everything down. */
    fun hide() {
        text = null
        anchor = null
        relayout()
    }

    /** Adds the faded text's box to a touchable region, in window px. */
    fun touchRegion(region: Region) {
        val v = view ?: return
        if (!v.drawn || v.hit.isEmpty) return
        val offset = IntArray(2)
        v.getLocationInWindow(offset)
        val r = Rect(v.hit)
        r.offset(offset[0], offset[1])
        region.op(r, Region.Op.UNION)
    }

    private fun relayout(): Placement {
        val v = view ?: return Placement.NONE
        val wasHit = Rect(v.hit)
        val placement = v.layoutFor(text, anchor, boardTop)
        if (wasHit != v.hit) requestInsets()
        return placement
    }

    @SuppressLint("ViewConstructor")
    private inner class GhostView(context: Context) : View(context) {
        private val density = resources.displayMetrics.density
        private fun dp(v: Float) = v * density

        private val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = GHOST_COLOR }
        private val slop = ViewConfiguration.get(context).scaledTouchSlop
        private val main = Handler(Looper.getMainLooper())
        private val onScreen = IntArray(2)

        /** What is drawn: the (possibly shortened) text, and where its baseline starts, in view px. */
        private var shown: CharSequence = ""
        private var drawX = 0f
        private var drawY = 0f

        /** Whether anything is drawn. */
        var drawn = false
            private set

        /** The box that takes touches, in this view's px. */
        val hit = Rect()
        private var rtl = false

        fun layoutFor(text: String?, anchor: GhostAnchor?, boardTop: Int): Placement {
            val placement = compute(text, anchor, boardTop)
            drawn = placement != Placement.NONE
            if (!drawn) hit.setEmpty()
            invalidate()
            return placement
        }

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
            if (yieldsHeight && MeasureSpec.getMode(heightMeasureSpec) != MeasureSpec.EXACTLY) {
                setMeasuredDimension(measuredWidth, 0)
            }
        }

        private fun compute(text: String?, anchor: GhostAnchor?, boardTop: Int): Placement {
            if (text.isNullOrBlank() || anchor == null || width == 0) return Placement.NONE
            getLocationOnScreen(onScreen)
            val dx = onScreen[0].toFloat()
            val dy = onScreen[1].toFloat()
            val top = anchor.top - dy
            val bottom = anchor.bottom - dy
            val baseline = anchor.baseline - dy
            // A caret under the board is a field the app did not move up.
            if (bottom > boardTop || top < 0f) return Placement.NONE
            val x = anchor.x - dx
            paint.textSize = AiContinuation.ghostTextSizePx(top, bottom, dp(MIN_TEXT_DP), dp(MAX_TEXT_DP))
            val margin = dp(EDGE_DP)
            val room = if (anchor.rtl) {
                x - (if (anchor.left.isNaN()) margin else anchor.left - dx + margin)
            } else {
                (if (anchor.right.isNaN()) width - margin else anchor.right - dx - margin) - x
            }
            if (room < paint.textSize * MIN_ROOM_EMS) return Placement.NONE
            // One line: a field's next line is the app's, and may be its send button.
            val flat = text.replace('\n', ' ')
            val whole = paint.measureText(flat)
            shown = if (whole <= room) flat else TextUtils.ellipsize(flat, paint, room, TextUtils.TruncateAt.END)
            if (shown.isEmpty()) return Placement.NONE
            val drawnWidth = paint.measureText(shown, 0, shown.length)
            rtl = anchor.rtl
            drawX = if (rtl) x - drawnWidth else x
            drawY = baseline
            val minTall = dp(MIN_HIT_DP)
            val pad = ((minTall - (bottom - top)) / 2f).coerceAtLeast(0f)
            hit.set(
                (drawX - dp(HIT_SIDE_DP)).roundToInt(),
                (top - pad).roundToInt().coerceAtLeast(0),
                (drawX + drawnWidth + dp(HIT_SIDE_DP)).roundToInt(),
                (bottom + pad).roundToInt().coerceAtMost(boardTop),
            )
            return if (shown.length < flat.length) Placement.CUT else Placement.SHOWN
        }

        override fun onDraw(canvas: Canvas) {
            if (!drawn) return
            canvas.drawText(shown, 0, shown.length, drawX, drawY, paint)
        }

        // ---- touches: only ever the ones that start on the text ----

        private var downX = 0f
        private var downY = 0f
        private var tracking = false
        private var swiped = 0
        private var held = false
        private val hold = Runnable {
            if (tracking && swiped == 0) {
                held = true
                tracking = false
                onHold()
            }
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    if (!drawn || !hit.contains(event.x.roundToInt(), event.y.roundToInt())) return false
                    downX = event.x
                    downY = event.y
                    tracking = true
                    swiped = 0
                    held = false
                    main.postDelayed(hold, ViewConfiguration.getLongPressTimeout().toLong())
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (!tracking) return held
                    val along = if (rtl) downX - event.x else event.x - downX
                    val across = abs(event.y - downY)
                    if (swiped == 0 && (abs(event.x - downX) > slop || across > slop)) main.removeCallbacks(hold)
                    if (along > slop && along > across) {
                        val words = 1 + ((along - slop) / dp(WORD_STEP_DP)).toInt()
                        while (swiped < words && drawn) {
                            swiped++
                            onWord()
                        }
                    }
                    return true
                }
                MotionEvent.ACTION_UP -> {
                    main.removeCallbacks(hold)
                    val tap = tracking && swiped == 0 && !held &&
                        abs(event.x - downX) <= slop && abs(event.y - downY) <= slop
                    tracking = false
                    if (tap) onTap()
                    return true
                }
                MotionEvent.ACTION_CANCEL -> {
                    main.removeCallbacks(hold)
                    tracking = false
                    return true
                }
            }
            return tracking
        }

        override fun onDetachedFromWindow() {
            main.removeCallbacks(hold)
            super.onDetachedFromWindow()
        }
    }

    private companion object {
        /** Grey that reads as "not typed yet" on a light or a dark field. */
        val GHOST_COLOR = Color.argb(0xB0, 0x8E, 0x8E, 0x8E)
        const val MIN_TEXT_DP = 11f
        const val MAX_TEXT_DP = 40f

        /** Kept off the editor's edge, and off the screen's when the editor gave none. */
        const val EDGE_DP = 6f

        /** Less room than this many text sizes is no room: the chip shows it instead. */
        const val MIN_ROOM_EMS = 2.5f

        /** The touch box is at least this tall, and this much wider each side, so a thumb finds it. */
        const val MIN_HIT_DP = 36f
        const val HIT_SIDE_DP = 8f

        /** Further swipe that takes one more word. */
        const val WORD_STEP_DP = 40f
    }
}
