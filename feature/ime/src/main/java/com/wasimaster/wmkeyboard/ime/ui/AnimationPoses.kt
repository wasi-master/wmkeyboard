package com.wasimaster.wmkeyboard.ime.ui

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.TransformOrigin
import com.wasimaster.wmkeyboard.core.settings.BoardMotion
import com.wasimaster.wmkeyboard.core.settings.KeyPopupMotion
import com.wasimaster.wmkeyboard.core.settings.PanelMotionStyle
import com.wasimaster.wmkeyboard.core.settings.SuggestionMotion
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin

/*
 * The optional animations (#1860) as plain arithmetic: where a key, a word, a
 * bubble or a panel is, some way into its motion. Each is a function of a
 * progress from 0 to 1 and of nothing else, so a frame costs one evaluation
 * per moving thing, nothing is carried from frame to frame, and the settings
 * page's tiles play the very motion the keyboard plays.
 *
 * Every one of them is at rest at 1.
 */

/**
 * How one key is drawn for one frame of a [BoardMotion]. Reused rather than
 * returned: a frame asks for one per key.
 */
internal class KeyPose {
    var alpha = 1f
    var scaleX = 1f
    var scaleY = 1f
    var shiftX = 0f
    var shiftY = 0f

    /** Turned about its horizontal and its vertical line, in degrees. */
    var turnX = 0f
    var turnY = 0f
    var pivotX = 0.5f
    var pivotY = 0.5f

    fun rest() {
        alpha = 1f
        scaleX = 1f
        scaleY = 1f
        shiftX = 0f
        shiftY = 0f
        turnX = 0f
        turnY = 0f
        pivotX = 0.5f
        pivotY = 0.5f
    }

    private fun scale(by: Float) {
        scaleX = by
        scaleY = by
    }

    /** The place of [key] on [board], [t] of the way into [style]. */
    fun set(style: BoardMotion, t: Float, key: Rect, board: Rect) {
        rest()
        if (style == BoardMotion.OFF || t >= 1f) return
        if (key.width <= 0f || key.height <= 0f || board.width <= 0f || board.height <= 0f) {
            // Not laid out yet, so there is no telling where it would be. Left
            // out rather than flashed at its place for the first frame.
            if (style.hidesAtFirst) alpha = 0f
            return
        }
        val cx = key.center.x
        val cy = key.center.y
        val x = ((cx - board.left) / board.width).coerceIn(0f, 1f)
        val y = ((cy - board.top) / board.height).coerceIn(0f, 1f)
        val dx = cx - board.center.x
        val dy = cy - board.center.y
        val fromMiddle = (hypot(dx, dy) * 2f / hypot(board.width, board.height)).coerceIn(0f, 1f)
        when (style) {
            BoardMotion.OFF -> Unit
            BoardMotion.SPRING -> {
                val p = turnOf(t, hypot(abs(x - 0.5f) * 2f, 1f - y) / 1.415f, 0.45f)
                val e = springOut(p)
                shiftY = (1f - e) * board.height * 0.4f
                scale(0.5f + 0.5f * e)
                alpha = fadeIn(p)
            }
            BoardMotion.DOMINO -> {
                val p = turnOf(t, x, 0.55f)
                turnY = -90f * (1f - springOut(p))
                pivotX = 0f
                alpha = fadeIn(p)
            }
            BoardMotion.SHOCKWAVE -> {
                val p = turnOf(t, fromMiddle, 0.55f)
                val e = springOut(p)
                scale((0.2f + 0.8f * e).coerceAtLeast(0f))
                // Thrown out from the middle, and back.
                shiftX = dx * 0.25f * (e - 1f)
                shiftY = dy * 0.25f * (e - 1f)
                alpha = fadeIn(p)
            }
            BoardMotion.ROWS -> {
                val p = turnOf(t, y, 0.6f)
                val e = settleIn(p)
                shiftY = -(1f - e) * key.height * 0.9f
                scale(0.9f + 0.1f * e)
                alpha = p
            }
            BoardMotion.CURTAIN -> {
                val e = settleIn(t)
                shiftX = -dx * (1f - e)
                alpha = fadeIn(t)
            }
            BoardMotion.ORIGAMI -> {
                val p = turnOf(t, y, 0.55f)
                turnX = -90f * (1f - settleIn(p))
                pivotY = 0f
                alpha = fadeIn(p)
            }
            BoardMotion.RAIN -> {
                val p = turnOf(t, 0.65f * scatter((x * 12f).toInt()) + 0.35f * (1f - y), 0.5f)
                val e = settleIn(p)
                shiftY = -(1f - e) * (cy - board.top + key.height)
                alpha = p
            }
            BoardMotion.CENTER_OUT -> {
                val p = turnOf(t, fromMiddle, 0.5f)
                scale(0.3f + 0.7f * settleIn(p))
                alpha = fadeIn(p)
            }
            BoardMotion.FLIP -> {
                val p = turnOf(t, x, 0.35f)
                turnY = 90f * (1f - settleIn(p))
                alpha = fadeIn(p)
            }
            BoardMotion.WAVE -> {
                val p = turnOf(t, x, 0.6f)
                shiftY = -hump(p) * key.height * 0.3f
            }
            BoardMotion.WAVE_ZOOM -> {
                val p = turnOf(t, x, 0.6f)
                val h = hump(p)
                shiftY = -h * key.height * 0.15f
                scale(1f + 0.2f * h)
            }
            BoardMotion.SWEEP -> {
                val row = ((cy - board.top) / key.height).toInt()
                val e = settleIn(turnOf(t, y, 0.35f))
                shiftX = (if (row % 2 == 0) -1f else 1f) * (1f - e) * board.width * 0.5f
                alpha = fadeIn(t)
            }
            BoardMotion.ZOOM -> {
                val by = 0.8f + 0.2f * settleIn(t)
                scale(by)
                // Each key scales about its own middle, so the board as a whole
                // scales only if their places draw together too.
                shiftX = dx * (by - 1f)
                shiftY = dy * (by - 1f)
                alpha = settleIn(t)
            }
            BoardMotion.SLIDE -> {
                val e = settleIn(t)
                shiftY = (1f - e) * board.height * 0.22f
                alpha = e
            }
            BoardMotion.FADE -> alpha = t.coerceIn(0f, 1f)
        }
    }
}

/** Whether a key of this motion is out of sight before its turn comes. The waves only lift keys already there. */
internal val BoardMotion.hidesAtFirst: Boolean
    get() = this != BoardMotion.OFF && this != BoardMotion.WAVE && this != BoardMotion.WAVE_ZOOM

/** Draws the layer as [pose] has it. */
internal fun GraphicsLayerScope.wear(pose: KeyPose) {
    if (pose.alpha < 1f) {
        // Through what is drawn rather than through a buffer per key, forty of them.
        compositingStrategy = CompositingStrategy.ModulateAlpha
        alpha = pose.alpha.coerceIn(0f, 1f)
    }
    scaleX = pose.scaleX
    scaleY = pose.scaleY
    translationX = pose.shiftX
    translationY = pose.shiftY
    if (pose.turnX != 0f || pose.turnY != 0f) {
        rotationX = pose.turnX
        rotationY = pose.turnY
        cameraDistance = TURN_CAMERA
    }
    if (pose.pivotX != 0.5f || pose.pivotY != 0.5f) transformOrigin = TransformOrigin(pose.pivotX, pose.pivotY)
}

/** How long [style] runs at its own pace as the keyboard opens. */
internal fun openingMs(style: BoardMotion): Int = when (style) {
    BoardMotion.OFF -> 0
    BoardMotion.SPRING, BoardMotion.RAIN -> 640
    BoardMotion.DOMINO, BoardMotion.SHOCKWAVE, BoardMotion.ORIGAMI -> 560
    BoardMotion.ROWS, BoardMotion.CURTAIN, BoardMotion.SWEEP -> 440
    BoardMotion.WAVE, BoardMotion.WAVE_ZOOM, BoardMotion.CENTER_OUT, BoardMotion.FLIP -> 440
    BoardMotion.ZOOM, BoardMotion.SLIDE -> 300
    BoardMotion.FADE -> 220
}

/** The same as the board changes layer, which happens in the middle of typing and so is quicker. */
internal fun layerMs(style: BoardMotion): Int = when (style) {
    BoardMotion.OFF -> 0
    BoardMotion.WAVE, BoardMotion.WAVE_ZOOM -> 420
    BoardMotion.ZOOM, BoardMotion.SLIDE -> 200
    BoardMotion.FADE -> 150
    else -> 280
}

// ---- the words ---------------------------------------------------------------

/** How long a word of the strip takes, and how much later each word after the first starts. */
internal const val WORD_MS = 380
internal const val WORD_STAGGER_MS = 45

/** The whole height a word's motion is measured in, in dp. */
private const val WORD_HOP_DP = 7f

/** A word of the suggestion strip, [p] of the way in. It can be read from the first frame on. */
internal fun GraphicsLayerScope.wordPose(style: SuggestionMotion, p: Float) {
    if (p >= 1f) return
    when (style) {
        SuggestionMotion.OFF -> Unit
        SuggestionMotion.WAVE -> translationY = -hump(p) * WORD_HOP_DP * density
        SuggestionMotion.BOUNCE ->
            translationY = -abs(cos(2.5f * PI.toFloat() * p)) * (1f - p) * (1f - p) * WORD_HOP_DP * density
        SuggestionMotion.SHRINK_POP -> {
            val s = 1f + 0.3f * (1f - settleIn(p))
            scaleX = s
            scaleY = s
        }
        SuggestionMotion.ZOOM_POP -> {
            val s = 0.5f + 0.5f * springOut(p)
            scaleX = s
            scaleY = s
        }
        SuggestionMotion.WOBBLE -> rotationZ = 8f * sin(4f * PI.toFloat() * p) * (1f - p)
        SuggestionMotion.SLIDE_WAVE -> {
            val e = settleIn(p)
            translationX = (1f - e) * 16f * density
            compositingStrategy = CompositingStrategy.ModulateAlpha
            alpha = 0.25f + 0.75f * e
        }
    }
}

// ---- the bubble over a key -----------------------------------------------------

/** How long the bubble over a key takes to open: it is up for a fast tap, so this has to be done by then. */
internal fun popupMs(style: KeyPopupMotion): Int = when (style) {
    KeyPopupMotion.OFF -> 0
    KeyPopupMotion.BOUNCE -> 160
    else -> 110
}

/** The bubble over a pressed key, [p] of the way open. It never starts from nothing, so it is there on the press. */
internal fun GraphicsLayerScope.popupPose(style: KeyPopupMotion, p: Float) {
    if (p >= 1f) return
    val e = settleIn(p)
    // Out of the key, which is under the bubble.
    transformOrigin = FootOrigin
    when (style) {
        KeyPopupMotion.OFF -> Unit
        KeyPopupMotion.BOUNCE -> {
            val s = 0.6f + 0.4f * springOut(p)
            scaleX = s
            scaleY = s
        }
        KeyPopupMotion.ZOOM -> {
            val s = 0.2f + 0.8f * e
            scaleX = s
            scaleY = s
        }
        KeyPopupMotion.SLIDE -> {
            translationY = (1f - e) * size.height * 0.4f
            compositingStrategy = CompositingStrategy.ModulateAlpha
            alpha = 0.4f + 0.6f * e
        }
        KeyPopupMotion.FADE -> {
            compositingStrategy = CompositingStrategy.ModulateAlpha
            alpha = 0.15f + 0.85f * e
        }
    }
}

private val FootOrigin = TransformOrigin(0.5f, 1f)

// ---- the panels ------------------------------------------------------------------

/**
 * A panel [p] of the way in, for every style but [PanelMotionStyle.GROW], which
 * needs to know what opened it and is [panelGrow]'s.
 */
internal fun GraphicsLayerScope.panelPose(style: PanelMotionStyle, p: Float) {
    if (p >= 1f) return
    compositingStrategy = CompositingStrategy.ModulateAlpha
    alpha = p.coerceIn(0f, 1f)
    when (style) {
        PanelMotionStyle.GROW, PanelMotionStyle.FADE -> Unit
        PanelMotionStyle.SLIDE -> translationY = panelSlide(size, 1f - p)
        PanelMotionStyle.ZOOM -> {
            scaleX = panelZoom(1f - p)
            scaleY = scaleX
        }
        PanelMotionStyle.FLIP -> {
            rotationY = PANEL_TURN_DEG * (1f - p)
            cameraDistance = PANEL_CAMERA
            transformOrigin = PageOrigin
        }
    }
}

/** How far down a panel [away] from its place is, 0 to 1. */
internal fun panelSlide(size: Size, away: Float): Float = size.height * 0.3f * away

/** The scale of a panel [away] from its place. */
internal fun panelZoom(away: Float): Float = 1f - 0.3f * away

/** The width a page turned [away] from flat shows, as a share of its own. */
internal fun panelTurn(away: Float): Float = cos(PANEL_TURN_DEG * away * PI.toFloat() / 180f)

private const val PANEL_TURN_DEG = 75f
private val PageOrigin = TransformOrigin(0f, 0.5f)

/** How far off the eye is, for a key turning over and for a panel, which is much wider. */
private const val TURN_CAMERA = 12f
private const val PANEL_CAMERA = 30f

// ---- the curves --------------------------------------------------------------------

/**
 * How far along one of many is, [t] of the way through all of them: the one at
 * [order] 0 starts at once, the one at 1 starts [spread] of the way in, and
 * each takes what is left.
 */
internal fun turnOf(t: Float, order: Float, spread: Float): Float =
    ((t - order.coerceIn(0f, 1f) * spread) / (1f - spread)).coerceIn(0f, 1f)

/** Fast in, slow to a stop. */
internal fun settleIn(p: Float): Float {
    val left = 1f - p.coerceIn(0f, 1f)
    return 1f - left * left * left
}

/** A damped spring: past 1 by about an eighth, then back. */
internal fun springOut(p: Float): Float = when {
    p <= 0f -> 0f
    p >= 1f -> 1f
    else -> 1f - exp(-6f * p) * cos(9f * p)
}

/** Up and back down once. */
internal fun hump(p: Float): Float = if (p <= 0f || p >= 1f) 0f else sin(PI.toFloat() * p)

/** In sight a quarter of the way along, so what moves is seen to move. */
private fun fadeIn(p: Float): Float = (p * 4f).coerceIn(0f, 1f)

/** A fixed shuffle of small whole numbers over 0 to 1. */
private fun scatter(n: Int): Float {
    val s = sin(n * 12.9898f + 4.1414f) * 437.585f
    return s - floor(s)
}
