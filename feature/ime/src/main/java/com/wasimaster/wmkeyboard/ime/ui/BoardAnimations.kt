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
import com.wasimaster.wmkeyboard.core.settings.RandomKeyPopupMotions
import com.wasimaster.wmkeyboard.core.settings.RandomLayerMotions
import com.wasimaster.wmkeyboard.core.settings.RandomMotion
import com.wasimaster.wmkeyboard.core.settings.RandomOpeningMotions
import com.wasimaster.wmkeyboard.core.settings.RandomSuggestionMotions
import com.wasimaster.wmkeyboard.core.settings.SuggestionMotion
import com.wasimaster.wmkeyboard.core.theme.KeyPressMotion
import com.wasimaster.wmkeyboard.ime.LayoutMode
import kotlinx.coroutines.flow.collectLatest

/*
 * The optional animations (#1860) on the keyboard itself. Each is a layer
 * transform read in the layer block, so a frame of one moves what is already
 * drawn and recomposes nothing; and each adds no modifier, no state and no
 * clock at all while it is off, which is how every one of them ships.
 *
 * They arrive through [KbMotion.animations]. What the user picked plays
 * through reduce motion and a phone set to remove animations (#1885); power
 * saving's Drop animations turns them off.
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

    private val randoms = RandomMotion(RandomOpeningMotions)

    /**
     * What Random opens this arrival with. Picked here and not when it plays:
     * the keys are held at its first frame from before the grid hears of it.
     */
    var opening: BoardMotion = randoms.next()
        private set

    fun arrived() {
        atMs = SystemClock.uptimeMillis()
        opening = randoms.next()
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

/**
 * The key grid's motion on screen: which one, and how far along. Kept for as
 * long as either motion is picked, a change of pick only telling it the new
 * one ([configure]): a new state would be a new local under every key, and
 * the whole grid composed again on the next frame, which on a keyboard just
 * coming up is the frame the opening starts on (#1860).
 */
@Stable
internal class BoardMotionState {
    private var opening = BoardMotion.OFF
    private var layers = BoardMotion.OFF
    private var openingSpeed = 1f
    private var layersSpeed = 1f

    /**
     * How far into the motion running now, at its own pace; below zero while
     * it holds its first frame, and at [totalMs] once it is over.
     */
    private var ms by mutableFloatStateOf(0f)
    private var totalMs = 0f
    private var speed = 1f

    /** The grid's rectangle in root, the space the keys report theirs in. */
    private var board by mutableStateOf(Rect.Zero)
    private var style = BoardMotion.OFF
    private var opensNow = false
    private var run = 0

    private var shownLayout: String? = null
    private var shownMode: LayoutMode? = null

    private val pose = KeyPose()
    private val layerRandoms = RandomMotion(RandomLayerMotions)

    val opens: Boolean get() = opening != BoardMotion.OFF

    /** [opening], or what Random made of it for the keyboard that just came up. */
    private val arriving: BoardMotion get() = if (opening == BoardMotion.RANDOM) KeyboardArrivals.opening else opening

    fun configure(opening: BoardMotion, layers: BoardMotion, openingSpeed: Float, layersSpeed: Float) {
        this.opening = opening
        this.layers = layers
        this.openingSpeed = openingSpeed.coerceAtLeast(0.1f)
        this.layersSpeed = layersSpeed.coerceAtLeast(0.1f)
    }

    fun placed(bounds: Rect) {
        board = bounds
    }

    /**
     * Sets the keys to the first frame of [next], held there for [holdMs] at
     * its own pace, and returns the run for [play] to drive.
     */
    private fun start(next: BoardMotion, opening: Boolean, pace: Float, holdMs: Float): Int {
        style = next
        opensNow = opening
        speed = pace
        totalMs = boardMotionMs(next, opening).toFloat()
        ms = -holdMs
        return ++run
    }

    /**
     * The keyboard came up: the run that plays it, or null when there is none
     * to play. It holds its first frame a moment: the window slides up by
     * itself as it opens, and keys flying in under that slide are a blur.
     */
    fun open(): Int? {
        val started = if (opens && KeyboardArrivals.pending()) {
            start(arriving, opening = true, pace = openingSpeed, holdMs = OPEN_HOLD_MS)
        } else {
            null
        }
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
        return if (!first && changed && layers != BoardMotion.OFF) {
            val next = if (layers == BoardMotion.RANDOM) layerRandoms.next() else layers
            start(next, opening = false, pace = layersSpeed, holdMs = 0f)
        } else {
            run
        }
    }

    /**
     * Runs [which] to its end, unless a newer one takes over. Frame by frame
     * rather than by the clock: a frame that took long (the keyboard composing
     * as it comes up, a busy phone) moves it on by [MAX_STEP_MS] at most, so
     * a stall shows the motion late rather than skipping most of it.
     */
    suspend fun play(which: Int) {
        if (which != run || ms >= totalMs) return
        try {
            var last = -1L
            while (which == run && ms < totalMs) {
                withFrameMillis { now ->
                    if (which != run) return@withFrameMillis
                    // The first frame draws the first pose; time counts from it.
                    if (last >= 0L) ms = (ms + (now - last).coerceIn(0L, MAX_STEP_MS) * speed).coerceAtMost(totalMs)
                    last = now
                }
            }
        } finally {
            // However this ended, the keys never stay half way.
            if (which == run) ms = totalMs
        }
    }

    /** Draws the key at [bounds] where it is now. Called in the layer block of every key. */
    fun apply(scope: GraphicsLayerScope, bounds: Rect) {
        // An arrival the clock has not got to yet holds the keys at its first
        // frame: the window is drawn before the grid hears that it is up.
        if (opens && KeyboardArrivals.pending()) {
            pose.set(arriving, 0f, opening = true, key = bounds, board = board, dp = scope.density)
            scope.wear(pose)
            return
        }
        val now = ms
        if (now >= totalMs) return
        pose.set(style, now.coerceAtLeast(0f), opensNow, bounds, board, scope.density)
        scope.wear(pose)
    }
}

/** How long the keyboard opening holds its first frame, at its own pace: past the start of the window's own slide. */
private const val OPEN_HOLD_MS = 90f

/** The most one frame moves a motion on, in ms: two frames at 60 Hz. */
private const val MAX_STEP_MS = 34L

/** The grid's [BoardMotionState] for its keys; null while the board has no motion, and then a key adds nothing. */
internal val LocalBoardMotion = staticCompositionLocalOf<BoardMotionState?> { null }

/** The state for the motions picked in [animations], or null when neither is. */
@Composable
internal fun rememberBoardMotion(animations: AnimationSettings): BoardMotionState? {
    // A board drawn as a picture of the keyboard is not the one that opened.
    val opening = if (LocalKeyboardPreviewHost.current) BoardMotion.OFF else animations.opening
    val layers = animations.layers
    if (opening == BoardMotion.OFF && layers == BoardMotion.OFF) return null
    val state = remember { BoardMotionState() }
    state.configure(opening, layers, animations.openingSpeed, animations.layersSpeed)
    return state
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
    // Whether or not an opening is picked: the state outlives a change of pick,
    // and this composable is skipped when only the pick changed. Without one it
    // only lets each arrival go.
    LaunchedEffect(state) {
        snapshotFlow { KeyboardArrivals.count }.collectLatest { state.open()?.let { state.play(it) } }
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
    val random = animations.keyPressRandom
    // Under Random each touch has a motion of its own, and this one is not read.
    val motion = animations.keyPress ?: if (random) KeyPressMotion.SINK else return bloom
    val dip = animations.keyPressStrength
    return bloom?.copy(motion = motion, dip = dip, random = random)
        ?: KbTouchBloom(
            color = Color.Transparent,
            light = 0f,
            radiusDp = OWN_PRESS_REACH_DP,
            dip = dip,
            wobble = OWN_PRESS_WOBBLE,
            motion = motion,
            random = random,
        )
}

/** A touch bloom's reach and wobble as a theme that sets neither has them. */
private const val OWN_PRESS_REACH_DP = 96f
private const val OWN_PRESS_WOBBLE = 0.5f

// ---- the strip and the popup --------------------------------------------------------

/**
 * One run of one motion: born at its first frame, so whatever it moves is
 * never drawn at rest before it starts. Timed frame by frame, like the board's
 * ([BoardMotionState.play]), so a slow frame does not skip it.
 */
@Stable
internal class MotionRun {
    var progress by mutableFloatStateOf(0f)
        private set

    suspend fun play(durationMs: Float, waitMs: Float) {
        try {
            var last = -1L
            var elapsed = 0f
            while (progress < 1f) {
                withFrameMillis { now ->
                    if (last >= 0L) elapsed += (now - last).coerceIn(0L, MAX_STEP_MS)
                    last = now
                    progress = if (durationMs <= 0f) 1f else ((elapsed - waitMs) / durationMs).coerceIn(0f, 1f)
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
    val picked = animations.suggestions
    if (picked == SuggestionMotion.OFF || slot >= MOVING_WORDS) return Modifier
    val speed = animations.suggestionsSpeed.coerceAtLeast(0.1f)
    val run = remember(word, picked) { MotionRun() }
    val style = remember(run) {
        if (picked == SuggestionMotion.RANDOM) RandomWords.next(SystemClock.uptimeMillis()) else picked
    }
    LaunchedEffect(run) { run.play(wordMs(style) / speed, wordWaitMs(slot) / speed) }
    return Modifier.graphicsLayer { wordPose(style, run.progress, slot) }
}

private const val MOVING_WORDS = 6

/**
 * What Random brings the strip's words in with. The words that change together
 * come in the same way: each asks as it is composed, and what is asked within
 * [SAME_CHANGE_MS] of a pick is still that change.
 */
internal object RandomWords {
    private val randoms = RandomMotion(RandomSuggestionMotions)
    private var style: SuggestionMotion? = null
    private var pickedAt = 0L

    fun next(now: Long): SuggestionMotion {
        val current = style
        if (current != null && now - pickedAt in 0 until SAME_CHANGE_MS) return current
        pickedAt = now
        return randoms.next().also { style = it }
    }

    /** A few frames: longer than one pass over the strip, shorter than two quick letters are apart. */
    const val SAME_CHANGE_MS = 50L
}

private val popupRandoms = RandomMotion(RandomKeyPopupMotions)

/**
 * The motion a pressed key's bubble opens with. [press] tells one press from
 * the next: bubbles are kept composed and reused, the same key's included.
 */
@Composable
internal fun keyPopupMotion(press: Int): Modifier {
    val animations = LocalKbTheme.current.motion.animations
    val picked = animations.keyPopup
    if (picked == KeyPopupMotion.OFF) return Modifier
    val run = remember(press, picked) { MotionRun() }
    val style = remember(run) { if (picked == KeyPopupMotion.RANDOM) popupRandoms.next() else picked }
    LaunchedEffect(run) { run.play(popupMs(style) / animations.keyPopupSpeed.coerceAtLeast(0.1f), 0f) }
    return Modifier.graphicsLayer { popupPose(style, run.progress) }
}
