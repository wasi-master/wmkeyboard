package com.wasimaster.wmkeyboard.ime.ui

import android.os.SystemClock
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import com.wasimaster.wmkeyboard.core.settings.AnimationSettings
import com.wasimaster.wmkeyboard.core.settings.BoardMotion
import com.wasimaster.wmkeyboard.core.settings.KeyPopupMotion
import com.wasimaster.wmkeyboard.core.settings.SuggestionMotion
import com.wasimaster.wmkeyboard.ime.LayoutMode
import kotlinx.coroutines.flow.collectLatest

/*
 * The optional animations (#1860) on the keyboard itself. Each is a layer
 * transform read in the layer block, so a frame of one moves what is already
 * drawn and recomposes nothing; and each adds no modifier, no state and no
 * clock at all while it is off, which is how every one of them ships.
 *
 * They arrive through [KbMotion.animations], which is all off under reduce
 * motion, power saving and a phone set to remove animations.
 */

// ---- the keys ------------------------------------------------------------------

/**
 * When the keyboard last came up. The service says so ([arrived]) and the key
 * grid plays its opening once for each ([pending] until it [take]s it). One per
 * process, since there is one keyboard window, and it is written before that
 * window has a composition to write to.
 */
internal object KeyboardArrivals {
    var count by mutableIntStateOf(0)
        private set

    /** State as well, so the keys held for an arrival come back even when it is let go unplayed. */
    private var taken by mutableIntStateOf(0)
    private var atMs = 0L

    fun arrived() {
        atMs = SystemClock.uptimeMillis()
        count++
    }

    /**
     * Whether an arrival is waiting to be played. One that has waited this long
     * was never going to be (the keyboard came up on a panel), and the keys
     * should not fly in when that panel closes.
     */
    fun pending(): Boolean = count != taken && SystemClock.uptimeMillis() - atMs < ARRIVAL_FRESH_MS

    fun take() {
        if (taken != count) taken = count
    }
}

/** Long enough for the first keyboard of a process, which composes after its window is up. */
private const val ARRIVAL_FRESH_MS = 1500L

/** The key grid's motion on screen: which one, and how far along. Null where neither is picked. */
@Stable
internal class BoardMotionState(
    private val opening: BoardMotion,
    private val layers: BoardMotion,
    private val speed: Float,
) {
    private var progress by mutableFloatStateOf(1f)

    /** The grid's rectangle in root, the space the keys report theirs in. */
    private var board by mutableStateOf(Rect.Zero)
    private var style = BoardMotion.OFF
    private var durationMs = 0f
    private var run = 0

    private var shownLayout: String? = null
    private var shownMode: LayoutMode? = null

    private val pose = KeyPose()

    val opens: Boolean get() = opening != BoardMotion.OFF

    fun placed(bounds: Rect) {
        board = bounds
    }

    /** Sets the keys to the first frame of [next], and returns the run for [play] to drive. */
    private fun start(next: BoardMotion, ms: Int): Int {
        style = next
        durationMs = ms / speed.coerceAtLeast(0.1f)
        progress = 0f
        return ++run
    }

    /** The keyboard came up: the run that plays it, or null when there is none to play. */
    fun open(): Int? {
        val started = if (opens && KeyboardArrivals.pending()) start(opening, openingMs(opening)) else null
        KeyboardArrivals.take()
        return started
    }

    /**
     * The layer being composed. A change of it starts the keys over in this
     * very composition, so the new layer's first frame is the motion's first
     * frame and not the whole layer for one frame before it leaves again.
     * [languageFlips] leaves a change of layout to the flip that has a switch
     * of its own ([KbMotion.languageSwitch]).
     */
    fun show(layoutId: String, mode: LayoutMode, languageFlips: Boolean): Int {
        val first = shownLayout == null
        val changed = mode != shownMode || (layoutId != shownLayout && !languageFlips)
        shownLayout = layoutId
        shownMode = mode
        return if (!first && changed && layers != BoardMotion.OFF) start(layers, layerMs(layers)) else run
    }

    /** Runs [which] to its end, unless a newer one takes over. */
    suspend fun play(which: Int) {
        if (which != run || progress >= 1f) return
        try {
            var from = -1L
            while (which == run && progress < 1f) {
                withFrameMillis { now ->
                    if (from < 0L) from = now
                    if (which == run) {
                        progress = if (durationMs <= 0f) 1f else ((now - from) / durationMs).coerceIn(0f, 1f)
                    }
                }
            }
        } finally {
            // However this ended, the keys never stay half way.
            if (which == run) progress = 1f
        }
    }

    /** Draws the key at [bounds] where it is now. Called in the layer block of every key. */
    fun apply(scope: GraphicsLayerScope, bounds: Rect) {
        // An arrival the clock has not got to yet holds the keys at its first
        // frame: the window is drawn before the grid hears that it is up.
        val waiting = opens && KeyboardArrivals.pending()
        val t = if (waiting) 0f else progress
        if (t >= 1f) return
        pose.set(if (waiting) opening else style, t, bounds, board)
        scope.wear(pose)
    }
}

/** The grid's [BoardMotionState] for its keys; null while the board has no motion, and then a key adds nothing. */
internal val LocalBoardMotion = staticCompositionLocalOf<BoardMotionState?> { null }

/** The state for the motions picked in [animations], or null when neither is. */
@Composable
internal fun rememberBoardMotion(animations: AnimationSettings): BoardMotionState? {
    // A board drawn as a picture of the keyboard is not the one that opened.
    val opening = if (LocalKeyboardPreviewHost.current) BoardMotion.OFF else animations.opening
    val layers = animations.layers
    val speed = animations.speed
    if (opening == BoardMotion.OFF && layers == BoardMotion.OFF) return null
    return remember(opening, layers, speed) { BoardMotionState(opening, layers, speed) }
}

/** Runs [state]'s clock and tells it what the grid shows. Draws nothing. */
@Composable
internal fun BoardMotionDriver(
    state: BoardMotionState,
    layoutId: String,
    mode: LayoutMode,
    languageFlips: Boolean,
    modifier: Modifier = Modifier,
) {
    val run = remember(state, layoutId, mode) { state.show(layoutId, mode, languageFlips) }
    LaunchedEffect(state, run) { state.play(run) }
    if (state.opens) {
        LaunchedEffect(state) {
            snapshotFlow { KeyboardArrivals.count }.collectLatest { state.open()?.let { state.play(it) } }
        }
    }
    Spacer(modifier.onGloballyPositioned { state.placed(it.boundsInRoot()) })
}

/**
 * Where the board's motion has this key, [bounds] being its root rect read
 * live. A layer inside the key's own touch target and measured rectangle, so a
 * key flying in is still tapped and glided where it will land.
 */
internal fun Modifier.boardMotion(state: BoardMotionState?, bounds: () -> Rect): Modifier =
    if (state == null) this else graphicsLayer { state.apply(this, bounds()) }

// ---- a key under the finger ------------------------------------------------------

/**
 * [bloom] with the key motion the user picked for every theme in place of the
 * theme's own. A theme with no touch bloom gets one with no light in it, which
 * is the motion alone.
 */
internal fun withOwnKeyPress(bloom: KbTouchBloom?, animations: AnimationSettings): KbTouchBloom? {
    val motion = animations.keyPress ?: return bloom
    val dip = animations.keyPressStrength
    return bloom?.copy(motion = motion, dip = dip)
        ?: KbTouchBloom(
            color = Color.Transparent,
            light = 0f,
            radiusDp = OWN_PRESS_REACH_DP,
            dip = dip,
            wobble = OWN_PRESS_WOBBLE,
            motion = motion,
        )
}

/** A touch bloom's reach and wobble as a theme that sets neither has them. */
private const val OWN_PRESS_REACH_DP = 96f
private const val OWN_PRESS_WOBBLE = 0.5f

// ---- the strip and the popup --------------------------------------------------------

/** One run of one motion: born at its first frame, so whatever it moves is never drawn at rest before it starts. */
@Stable
internal class MotionRun {
    var progress by mutableFloatStateOf(0f)
        private set

    suspend fun play(durationMs: Float, waitMs: Float) {
        try {
            var from = -1L
            while (progress < 1f) {
                withFrameMillis { now ->
                    if (from < 0L) from = now
                    val run = now - from - waitMs
                    progress = if (durationMs <= 0f) 1f else (run / durationMs).coerceIn(0f, 1f)
                }
            }
        } finally {
            progress = 1f
        }
    }
}

/**
 * The motion a word of the suggestion strip comes in with, [slot] places along:
 * played each time the slot gets a different word. Nothing while it is off, or
 * on a word so far along a scrolling strip that it was scrolled to rather than
 * suggested.
 */
@Composable
internal fun suggestionMotion(word: String, slot: Int): Modifier {
    val animations = LocalKbTheme.current.motion.animations
    val style = animations.suggestions
    if (style == SuggestionMotion.OFF || slot >= MOVING_WORDS) return Modifier
    val speed = animations.speed
    val run = remember(word, style) { MotionRun() }
    LaunchedEffect(run) { run.play(WORD_MS / speed, slot * WORD_STAGGER_MS / speed) }
    return Modifier.graphicsLayer { wordPose(style, run.progress) }
}

private const val MOVING_WORDS = 6

/**
 * The motion a pressed key's bubble opens with. [press] tells one press from
 * the next: bubbles are kept composed and reused, the same key's included.
 */
@Composable
internal fun keyPopupMotion(press: Int): Modifier {
    val animations = LocalKbTheme.current.motion.animations
    val style = animations.keyPopup
    if (style == KeyPopupMotion.OFF) return Modifier
    val run = remember(press, style) { MotionRun() }
    LaunchedEffect(run) { run.play(popupMs(style) / animations.speed, 0f) }
    return Modifier.graphicsLayer { popupPose(style, run.progress) }
}
