package com.wasimaster.wmkeyboard.ime.ui

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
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
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * The optional animations (#1860) as plain arithmetic: where a key, a word, a
 * bubble or a panel is, some way into its motion. Each is a function of the
 * time since it began (or of a progress from 0 to 1) and of nothing else, so
 * a frame costs one evaluation per moving thing, nothing is carried from frame
 * to frame, and the settings page's tiles play the very motion the keyboard
 * plays.
 *
 * The curves are the ones motion design uses rather than plain powers: an
 * overshoot that passes its mark by a few percent and settles, Apple's
 * spring-like ease-out for what must not overshoot, Material's standard and
 * emphasized curves, and real damped springs for whole-board moves. Every
 * one of them is at rest at the end.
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

    /** Turned about its horizontal line, its vertical line and its middle, in degrees. */
    var turnX = 0f
    var turnY = 0f
    var turnZ = 0f
    var pivotX = 0.5f
    var pivotY = 0.5f

    /** How far off the eye is for a turn about X or Y, in the layer's own units. */
    var camera = TURN_CAMERA

    /** Where the key being posed is; reused, like the pose. */
    private val spot = KeySpot()

    fun rest() {
        alpha = 1f
        scaleX = 1f
        scaleY = 1f
        shiftX = 0f
        shiftY = 0f
        turnX = 0f
        turnY = 0f
        turnZ = 0f
        pivotX = 0.5f
        pivotY = 0.5f
        camera = TURN_CAMERA
    }

    private fun scale(by: Float) {
        scaleX = by
        scaleY = by
    }

    /**
     * The place of [key] on [board], [ms] into [style] at its own pace: as the
     * keyboard opens when [opening], else as it changes layer. [dp] is a dp in
     * the units of the two rectangles.
     */
    fun set(style: BoardMotion, ms: Float, opening: Boolean, key: Rect, board: Rect, dp: Float) {
        rest()
        if (style == BoardMotion.OFF || ms >= boardMotionMs(style, opening)) return
        if (key.width <= 0f || key.height <= 0f || board.width <= 0f || board.height <= 0f) {
            // Not laid out yet, so there is no telling where it would be. Left
            // out rather than flashed at its place for the first frame.
            alpha = 0f
            return
        }
        spot.of(key, board)
        if (opening) opened(style, ms.coerceAtLeast(0f), spot, dp) else changed(style, ms.coerceAtLeast(0f), spot, dp)
    }

    /** The keyboard opening: each key from its own start, along an overshoot. */
    private fun opened(style: BoardMotion, ms: Float, at: KeySpot, dp: Float) {
        val t = ms / boardMotionMs(style, opening = true)
        when (style) {
            BoardMotion.SPRING -> {
                // The bottom row first, each key rising as it grows.
                val raw = stage(t, 0.04f + 0.24f * (1f - at.row), 0.56f)
                val rem = 1f - overshootOut(raw, 1.7f)
                alpha = (raw / 0.25f).coerceIn(0f, 1f)
                shiftY = 26f * dp * rem
                scale(1f - 0.18f * rem)
            }
            BoardMotion.DOMINO -> {
                // A diagonal wave from the top left, each key turning over into place.
                val raw = stage(t, 0.02f + 0.24f * at.row + 0.24f * at.col, 0.48f)
                val rem = 1f - overshootOut(raw, 1.3f)
                alpha = (raw / 0.28f).coerceIn(0f, 1f)
                turnX = -82f * rem
                turnY = 26f * rem
                scale(1f - 0.45f * rem)
            }
            BoardMotion.SHOCKWAVE -> {
                // Out from the middle: each key starts drawn in towards it, small
                // and tilted, and is thrown out to its place.
                val dx = 2f * at.col - 1f
                val dy = 2f * at.row - 1f
                val dist = (hypot(dx, dy) / 1.42f).coerceIn(0f, 1f)
                val raw = stage(t, 0.02f + 0.40f * dist, 0.48f)
                val rem = 1f - overshootOut(raw, 1.9f)
                alpha = (raw / 0.25f).coerceIn(0f, 1f)
                shiftX = -dx * 42f * dp * rem
                shiftY = -dy * 30f * dp * rem
                turnZ = dx * 12f * rem
                scale(1f - 0.76f * rem)
            }
            BoardMotion.ROWS -> {
                // The bottom row first, rising from below and tipping upright.
                val raw = stage(t, 0.02f + 0.40f * (1f - at.row) + 0.06f * at.col, 0.48f)
                val rem = 1f - overshootOut(raw, 1.5f)
                alpha = (raw / 0.30f).coerceIn(0f, 1f)
                shiftY = 66f * dp * rem
                turnX = 48f * rem
                camera = 14f
                scaleX = 1f - 0.28f * rem
                scaleY = 1f - 0.35f * rem
            }
            BoardMotion.CURTAIN -> {
                // Two halves closing in from the sides, the outer keys first.
                val side = if (at.col < 0.5f) -1f else 1f
                val edge = if (at.col < 0.5f) 2f * at.col else 2f * (1f - at.col)
                val raw = stage(t, 0.02f + 0.28f * edge + 0.14f * at.row, 0.48f)
                val rem = 1f - overshootOut(raw, 1.4f)
                alpha = (raw / 0.28f).coerceIn(0f, 1f)
                shiftX = side * 90f * dp * rem
                turnZ = side * 14f * rem
                scaleX = 1f - 0.32f * rem
                scaleY = 1f - 0.25f * rem
            }
            BoardMotion.ORIGAMI -> {
                // The whole board unfolding from lying flat, on a soft spring,
                // about its bottom edge: each key carries its share of that.
                val p = springAt(ms, damping = 0.56f, stiffness = 230f)
                val rem = 1f - p
                val sx = 1f - 0.14f * rem
                val sy = 1f - 0.58f * rem
                shiftX = (at.cx - at.boardMidX) * (sx - 1f)
                shiftY = (at.bottom - at.boardBottom) * (sy - 1f) + 80f * dp * rem
                scaleX = sx
                scaleY = sy
                turnX = 72f * rem
                pivotY = 1f
                alpha = FastOutSlowInEasing.transform((ms / 160f).coerceIn(0f, 1f))
            }
            BoardMotion.RAIN -> {
                // Dropping in from above, the columns in a fixed shuffle.
                val column = (at.col * 9f).roundToInt()
                val phase = ((column * 7 + 3) % 10) / 10f
                val raw = stage(t, 0.02f + 0.32f * phase + 0.16f * at.row, 0.46f)
                val rem = 1f - overshootOut(raw, 1.6f)
                alpha = (raw / 0.25f).coerceIn(0f, 1f)
                shiftY = -56f * dp * rem
                scale(1f - 0.45f * rem)
            }
            BoardMotion.ZOOM -> wholeZoom(ms, at, from = 0.9f)
            BoardMotion.SLIDE -> wholeSlide(ms, at, slideMs = 240f)
            BoardMotion.FADE -> alpha = FastOutSlowInEasing.transform((ms / 200f).coerceIn(0f, 1f))
            // Not offered for the opening; played as on a change of layer.
            BoardMotion.OFF, BoardMotion.RANDOM, BoardMotion.CENTER_OUT, BoardMotion.FLIP, BoardMotion.WAVE,
            BoardMotion.WAVE_ZOOM, BoardMotion.SWEEP,
            -> changed(style, ms, at, dp)
        }
    }

    /** A change of layer: quick, each key on Material's standard curve, no overshoot. */
    private fun changed(style: BoardMotion, ms: Float, at: KeySpot, dp: Float) {
        // The key waves: one timeline, each key a third of it from its own start.
        val r = ms / KEY_WAVE_MS
        when (style) {
            BoardMotion.WAVE, BoardMotion.WAVE_ZOOM -> {
                // From the top left, each key rising into place as it fades in.
                val p = FastOutSlowInEasing.transform(stage(r, 0.02f + 0.22f * at.row + 0.14f * at.col, 0.34f))
                val rem = 1f - p
                alpha = p
                shiftY = 14f * dp * rem
                if (style == BoardMotion.WAVE_ZOOM) scale(1f - 0.30f * rem)
            }
            BoardMotion.CENTER_OUT -> {
                // The middle first, the keys spreading out from it as they grow.
                val x = 2f * at.col - 1f
                val y = 2f * at.row - 1f
                val p = FastOutSlowInEasing.transform(stage(r, 0.03f + 0.32f * maxOf(abs(x), abs(y)), 0.34f))
                val rem = 1f - p
                alpha = p
                shiftX = -x * 24f * dp * rem
                shiftY = -y * 16f * dp * rem
                scale(1f - 0.36f * rem)
            }
            BoardMotion.CURTAIN -> {
                // The outer columns first, the halves closing in with a tilt.
                val x = 2f * at.col - 1f
                val side = if (at.col < 0.5f) -1f else 1f
                val p = FastOutSlowInEasing.transform(stage(r, 0.03f + 0.24f * (1f - abs(x)) + 0.07f * at.row, 0.34f))
                val rem = 1f - p
                alpha = p
                shiftX = side * 36f * dp * rem
                turnZ = side * 9f * rem
            }
            BoardMotion.FLIP -> {
                // The bottom row first, each key flipping up about its foot.
                val p = FastOutSlowInEasing.transform(stage(r, 0.03f + 0.30f * (1f - at.row), 0.34f))
                val rem = 1f - p
                alpha = p
                turnX = 76f * rem
                shiftY = 10f * dp * rem
                pivotY = 0.85f
                camera = FLIP_CAMERA
            }
            BoardMotion.ROWS, BoardMotion.SWEEP -> {
                // A row at a time from the top, fading quicker than it moves.
                val local = ms - (ROW_WAIT_MS + ROW_STAGGER_MS * at.rowIndex)
                alpha = FastOutSlowInEasing.transform((local / ROW_FADE_MS).coerceIn(0f, 1f))
                val rem = 1f - LinearOutSlowInEasing.transform((local / ROW_SLIDE_MS).coerceIn(0f, 1f))
                if (style == BoardMotion.ROWS) {
                    shiftY = at.keyHeight / 7f * rem
                } else {
                    shiftX = at.boardWidth / 15f * rem
                }
            }
            BoardMotion.ZOOM -> wholeZoom(ms, at, from = 0.94f)
            BoardMotion.SLIDE -> wholeSlide(ms, at, slideMs = 175f)
            BoardMotion.FADE -> alpha = FastOutSlowInEasing.transform((ms / WHOLE_FADE_MS).coerceIn(0f, 1f))
            // Only offered for the opening; played as it opens.
            BoardMotion.OFF, BoardMotion.RANDOM, BoardMotion.SPRING, BoardMotion.DOMINO, BoardMotion.SHOCKWAVE,
            BoardMotion.ORIGAMI, BoardMotion.RAIN,
            -> opened(style, ms, at, dp)
        }
    }

    /** The whole board growing into place on a firm spring, each key moving with its share of it. */
    private fun wholeZoom(ms: Float, at: KeySpot, from: Float) {
        val s = from + (1f - from) * springAt(ms, damping = 0.82f, stiffness = 520f)
        scale(s)
        shiftX = (at.cx - at.boardMidX) * (s - 1f)
        shiftY = (at.cy - at.boardMidY) * (s - 1f)
        alpha = FastOutSlowInEasing.transform((ms / WHOLE_FADE_MS).coerceIn(0f, 1f))
    }

    /** The whole board sliding up from a fifth of its height below. */
    private fun wholeSlide(ms: Float, at: KeySpot, slideMs: Float) {
        shiftY = at.boardHeight / 5f * (1f - FastOutSlowInEasing.transform((ms / slideMs).coerceIn(0f, 1f)))
        alpha = FastOutSlowInEasing.transform((ms / WHOLE_FADE_MS).coerceIn(0f, 1f))
    }
}

/** Where a key is on its board, as the motions read it. */
private class KeySpot {
    var cx = 0f
    var cy = 0f
    var bottom = 0f

    /** 0 for a key in the top row (or leftmost column), 1 for one in the bottom (or rightmost). */
    var row = 0f
    var col = 0f

    /** Which row from the top, counted in this key's own height. */
    var rowIndex = 0
    var keyHeight = 0f
    var boardWidth = 0f
    var boardHeight = 0f
    var boardMidX = 0f
    var boardMidY = 0f
    var boardBottom = 0f

    fun of(key: Rect, board: Rect) {
        cx = key.center.x
        cy = key.center.y
        bottom = key.bottom
        row = ((cy - board.top - key.height / 2f) / (board.height - key.height).coerceAtLeast(1f)).coerceIn(0f, 1f)
        col = ((cx - board.left - key.width / 2f) / (board.width - key.width).coerceAtLeast(1f)).coerceIn(0f, 1f)
        rowIndex = ((cy - board.top) / key.height).toInt().coerceAtLeast(0)
        keyHeight = key.height
        boardWidth = board.width
        boardHeight = board.height
        boardMidX = board.center.x
        boardMidY = board.center.y
        boardBottom = board.bottom
    }
}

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
        cameraDistance = pose.camera
    }
    if (pose.turnZ != 0f) rotationZ = pose.turnZ
    if (pose.pivotX != 0.5f || pose.pivotY != 0.5f) transformOrigin = TransformOrigin(pose.pivotX, pose.pivotY)
}

/** How long [style] runs at its own pace: as the keyboard opens when [opening], else as it changes layer. */
internal fun boardMotionMs(style: BoardMotion, opening: Boolean): Int = if (opening) openingMs(style) else layerMs(style)

/** How long [style] runs at its own pace as the keyboard opens. */
internal fun openingMs(style: BoardMotion): Int = when (style) {
    // Random is never what plays: whatever it picked is.
    BoardMotion.OFF, BoardMotion.RANDOM -> 0
    BoardMotion.SPRING -> 520
    BoardMotion.DOMINO, BoardMotion.SHOCKWAVE -> 580
    BoardMotion.ROWS, BoardMotion.CURTAIN, BoardMotion.RAIN -> 540
    BoardMotion.ORIGAMI -> 600
    BoardMotion.ZOOM -> 360
    BoardMotion.SLIDE -> 260
    BoardMotion.FADE -> 220
    // Not offered for the opening; as on a change of layer.
    BoardMotion.CENTER_OUT, BoardMotion.FLIP, BoardMotion.WAVE, BoardMotion.WAVE_ZOOM, BoardMotion.SWEEP -> layerMs(style)
}

/** The same as the board changes layer, which happens in the middle of typing and so is quicker. */
internal fun layerMs(style: BoardMotion): Int = when (style) {
    BoardMotion.OFF, BoardMotion.RANDOM -> 0
    BoardMotion.WAVE, BoardMotion.WAVE_ZOOM, BoardMotion.CENTER_OUT, BoardMotion.CURTAIN, BoardMotion.FLIP ->
        KEY_WAVE_MS.toInt()
    BoardMotion.ROWS, BoardMotion.SWEEP -> 340
    BoardMotion.ZOOM -> 320
    BoardMotion.SLIDE -> 200
    BoardMotion.FADE -> 160
    // Only offered for the opening; as it opens.
    BoardMotion.SPRING, BoardMotion.DOMINO, BoardMotion.SHOCKWAVE, BoardMotion.ORIGAMI, BoardMotion.RAIN ->
        openingMs(style)
}

/** The key waves' one timeline: each key takes a third of it. */
private const val KEY_WAVE_MS = 340f

/** The rows' timing on a change of layer: the first row's wait, each next row's, the fade and the move. */
private const val ROW_WAIT_MS = 45f
private const val ROW_STAGGER_MS = 14f
private const val ROW_FADE_MS = 145f
private const val ROW_SLIDE_MS = 195f

/** How long a whole-board motion takes to fade in. */
private const val WHOLE_FADE_MS = 145f

// ---- the words ---------------------------------------------------------------

/** How long a word of the strip takes to come in with [style]. */
internal fun wordMs(style: SuggestionMotion): Int = when (style) {
    SuggestionMotion.OFF, SuggestionMotion.RANDOM -> 0
    SuggestionMotion.BOUNCE -> 300
    SuggestionMotion.WOBBLE -> 310
    SuggestionMotion.WAVE, SuggestionMotion.SHRINK_POP, SuggestionMotion.ZOOM_POP, SuggestionMotion.SLIDE_WAVE -> 290
}

/** How much later the word [slot] places along starts than the first: a moment each, for the first four. */
internal fun wordWaitMs(slot: Int): Int = slot.coerceIn(0, MAX_WAITING_SLOT) * WORD_STAGGER_MS

private const val WORD_STAGGER_MS = 30
private const val MAX_WAITING_SLOT = 3

/**
 * A word of the suggestion strip, [p] of the way in, [slot] places along: the
 * words beside each other tilt opposite ways in a wobble. Scaled about a point
 * a little under its middle, where the eye reads a word's weight.
 */
internal fun GraphicsLayerScope.wordPose(style: SuggestionMotion, p: Float, slot: Int) {
    if (p >= 1f || style == SuggestionMotion.OFF) return
    transformOrigin = WordOrigin
    compositingStrategy = CompositingStrategy.ModulateAlpha
    when (style) {
        SuggestionMotion.OFF, SuggestionMotion.RANDOM -> Unit
        SuggestionMotion.WAVE -> {
            val e = SoftOut.transform(p.coerceIn(0f, 1f))
            alpha = e
            scaleX = 0.86f + 0.14f * e
            scaleY = scaleX
            translationY = 2f * density * (1f - e)
        }
        SuggestionMotion.BOUNCE -> {
            val e = overshootOut(p, 2.2f)
            alpha = (0.25f + 0.75f * e).coerceIn(0f, 1f)
            translationY = -8.5f * density * (1f - e)
            scaleX = 1.08f - 0.08f * e
            scaleY = scaleX
        }
        SuggestionMotion.SHRINK_POP -> {
            val e = overshootOut(p, 2.4f)
            alpha = (0.2f + 0.8f * e).coerceIn(0f, 1f)
            scaleX = 0.72f + 0.28f * e
            scaleY = scaleX
        }
        SuggestionMotion.ZOOM_POP -> {
            val e = overshootOut(p, 2.2f)
            alpha = (0.2f + 0.8f * e).coerceIn(0f, 1f)
            scaleX = 1.22f - 0.22f * e
            scaleY = scaleX
        }
        SuggestionMotion.WOBBLE -> {
            val e = overshootOut(p, 2.4f)
            alpha = (0.25f + 0.75f * e).coerceIn(0f, 1f)
            rotationZ = (if (slot % 2 == 0) -9f else 9f) * (1f - e)
            scaleX = 0.88f + 0.12f * e
            scaleY = scaleX
        }
        SuggestionMotion.SLIDE_WAVE -> {
            val e = SoftOut.transform(p.coerceIn(0f, 1f))
            alpha = e
            translationX = 10f * density * (1f - e)
        }
    }
}

private val WordOrigin = TransformOrigin(0.5f, 0.6f)

// ---- the bubble over a key -----------------------------------------------------

/** How long the bubble over a key takes to open: it is up for a fast tap, so this has to be done by then. */
internal fun popupMs(style: KeyPopupMotion): Int = when (style) {
    KeyPopupMotion.OFF, KeyPopupMotion.RANDOM -> 0
    KeyPopupMotion.BOUNCE -> 170
    else -> 120
}

/** The bubble over a pressed key, [p] of the way open. It never starts from nothing, so it is there on the press. */
internal fun GraphicsLayerScope.popupPose(style: KeyPopupMotion, p: Float) {
    if (p >= 1f) return
    val e = quintOut(p)
    // Out of the key, which is under the bubble.
    transformOrigin = FootOrigin
    when (style) {
        KeyPopupMotion.OFF, KeyPopupMotion.RANDOM -> Unit
        KeyPopupMotion.BOUNCE -> {
            val s = 0.6f + 0.4f * overshootOut(p, 2.0f)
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
        PanelMotionStyle.GROW, PanelMotionStyle.FADE, PanelMotionStyle.RANDOM -> Unit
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

/** How far off the eye is, for a key turning over, a row flipping up, and a panel, which is much wider. */
private const val TURN_CAMERA = 12f
private const val FLIP_CAMERA = 24f
private const val PANEL_CAMERA = 30f

// ---- the curves --------------------------------------------------------------------

/** How far into a part that starts [start] of the way along and takes [window] of it, [t] of the way along all of it. */
private fun stage(t: Float, start: Float, window: Float): Float = ((t - start) / window).coerceIn(0f, 1f)

/**
 * An ease out that runs a little past its mark and settles back:
 * Android's OvershootInterpolator. [tension] 1.3 passes it by 6%, 2.4 by 18%.
 */
internal fun overshootOut(x: Float, tension: Float): Float {
    if (x <= 0f) return 0f
    if (x >= 1f) return 1f
    val y = x - 1f
    return y * y * ((tension + 1f) * y + tension) + 1f
}

/** Fast out and a long, soft landing, with no overshoot. */
internal fun quintOut(p: Float): Float {
    val left = 1f - p.coerceIn(0f, 1f)
    return 1f - left * left * left * left * left
}

/**
 * Apple's spring-like ease out, cubic-bezier(0.16, 1, 0.28, 1): half way in
 * a tenth of the time, then a long settle. What a word that must not
 * overshoot moves on.
 */
private val SoftOut = CubicBezierEasing(0.16f, 1f, 0.28f, 1f)

/**
 * A damped spring from 0 to 1, [ms] after it is let go: [damping] is the
 * ratio (1 never passes its mark), [stiffness] as Compose has it, for a mass
 * of one.
 */
internal fun springAt(ms: Float, damping: Float, stiffness: Float): Float {
    if (ms <= 0f) return 0f
    val s = ms / 1000f
    val w = sqrt(stiffness)
    if (damping >= 1f) return 1f - exp(-w * s) * (1f + w * s)
    val wd = w * sqrt(1f - damping * damping)
    val decay = exp(-damping * w * s)
    return 1f - decay * (cos(wd * s) + damping * w / wd * sin(wd * s))
}
