package com.wasimaster.wmkeyboard.core.ui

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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.conflate

/**
 * How often a drag in progress is written to the store by the sliders that
 * still write while the finger is down — see [rememberLiveSlider]'s `live`.
 * Everything else commits once, on release, because a write costs far more
 * than a frame.
 */
private const val SLIDER_WRITE_INTERVAL_MS = 40L

/** How long after a release the store has to show the value it was given. */
internal const val SLIDER_SETTLE_MS = 5_000L

/**
 * The live position of a slider that edits a stored setting, held locally so
 * the thumb follows the finger instead of the stored value: routing every touch
 * event through a DataStore write and waiting for the settings flow to come
 * back made the thumb visibly trail. Create one with [rememberLiveSlider], read
 * [value] for both the thumb and the readout, and hand [onDrag]/[onRelease] to
 * the [WmSlider].
 */
@Stable
class LiveSliderState(initial: Float) {
    var value by mutableFloatStateOf(initial)
        private set

    /** True from the first movement of a drag until the finger lifts. */
    var dragging by mutableStateOf(false)
        private set

    /** Replaced on every composition so the latest lambda is always called. */
    internal var commit: (Float) -> Unit = {}

    /**
     * What the value should do to the world *while* the finger is down — play
     * the key sound at the volume under the thumb, buzz at the strength under
     * it. Not the store: a commit per touch event is what [rememberLiveSlider]
     * exists to avoid.
     */
    internal var preview: ((Float) -> Unit)? = null

    /** A value as the row reads it out, so one the store rounds still matches. */
    internal var readout: (Float) -> Any = { it }

    /** Counts releases, each of which gives the store [SLIDER_SETTLE_MS] to catch up. */
    internal var releases by mutableIntStateOf(0)
        private set

    /** Values given to the store that it has not shown yet, oldest first, as [readout]s. */
    private val unseen = ArrayList<Any>()

    /** What the store shows, and whether the thumb has passed a value of it over since the release. */
    private var stored = initial
    private var passedOver = false

    /**
     * The store now shows [external]. A drag's earlier steps can still be
     * landing after the finger has lifted, and the thumb must not go back to
     * them (#1631). Anything else is an edit from elsewhere, and moves it.
     */
    internal fun adopt(external: Float) {
        stored = external
        val at = unseen.indexOf(readout(external))
        if (at >= 0) unseen.subList(0, at + 1).clear() else if (!dragging) unseen.clear()
        if (dragging) return
        passedOver = unseen.isNotEmpty()
        if (!passedOver) value = external
    }

    /** Gives [value] to the store. */
    internal fun write() {
        val shown = readout(value)
        if (shown != (unseen.lastOrNull() ?: readout(stored))) unseen += shown
        commit(value)
    }

    /** Stops waiting for a value that never came, and shows the store's if it was passed over. */
    internal fun settle() {
        if (dragging) return
        unseen.clear()
        if (passedOver) value = stored
        passedOver = false
    }

    fun onDrag(next: Float) {
        dragging = true
        value = next
        preview?.invoke(next)
    }

    fun onRelease() {
        dragging = false
        passedOver = false
        write()
        releases++
    }
}

/**
 * A [LiveSliderState] wired to [value] and [onChange]. The store is written
 * once, when the finger lifts: a settings write costs a full recomposition of
 * the app's theme, the screen and — the keyboard service sharing the app's
 * process — the keyboard itself, measured at 35–45 ms on a mid-range phone.
 * Writing on a throttle while dragging spent that on every frame, so the thumb
 * ran at 24 fps and only caught up with the finger once it let go. Nothing on
 * screen needs the round trip: the thumb and the readout both read [value].
 *
 * [preview] is for the sliders that *do* have to act on every step — the key
 * sound's volume, a haptic's strength — and is called with the value under the
 * finger, no store in between.
 *
 * [live] is the exception, for a surface drawing the stored value itself: the
 * theme and sticker editors preview the theme they are editing, so their
 * sliders keep the old behaviour, a write per [SLIDER_WRITE_INTERVAL_MS].
 *
 * [value] is adopted only while no drag is in progress, so an edit from
 * elsewhere (a reset, another screen showing the same setting) still moves the
 * thumb but the user's own drag is never fought. Nor is it by its own earlier
 * steps, which a slow store can still be showing after the release; see
 * [LiveSliderState.adopt]. [readout] is how the row words a value, for a store
 * that rounds it.
 */
@Composable
fun rememberLiveSlider(
    value: Float,
    onChange: (Float) -> Unit,
    live: Boolean = false,
    preview: ((Float) -> Unit)? = null,
    readout: (Float) -> Any = { it },
): LiveSliderState {
    val state = remember { LiveSliderState(value) }
    state.commit = onChange
    state.preview = preview
    state.readout = readout
    LaunchedEffect(value) { state.adopt(value) }
    LaunchedEffect(state.releases) {
        if (state.releases == 0) return@LaunchedEffect
        delay(SLIDER_SETTLE_MS)
        state.settle()
    }
    if (live) {
        LaunchedEffect(state) {
            snapshotFlow { state.value }
                .conflate()
                .collect {
                    if (state.dragging) state.write()
                    delay(SLIDER_WRITE_INTERVAL_MS)
                }
        }
    }
    return state
}
