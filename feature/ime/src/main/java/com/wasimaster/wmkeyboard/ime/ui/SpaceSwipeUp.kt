package com.wasimaster.wmkeyboard.ime.ui

import kotlin.math.abs

/**
 * How far sideways a swipe up may drift, as a multiple of how far up it has
 * gone, and still be the swipe up (#1413). Applies once the finger has
 * started upward past the slop: a thumb sweeps an arc, and asking for more
 * up than sideways the whole way read most thumb swipes as a language or
 * cursor swipe instead.
 */
private const val SpaceSwipeUpDriftRatio = 2f

/** Where a press on the spacebar stands with its swipe up. */
internal enum class SpaceUpRead {
    /** Not going up: a still press, or a swipe for one of the sideways slots. */
    ELSEWHERE,

    /** Going up, short of the distance the swipe up takes. Nothing else may resolve. */
    CLIMBING,

    /** Far enough up to be the swipe up. */
    OPENS,
}

/**
 * Reads one press on the spacebar for its swipe up (#444, #1413), a sample at
 * a time. The finger has to start out more up than sideways; once it is
 * [slopPx] up that way, the swipe stays a swipe up while its sideways drift is
 * under [SpaceSwipeUpDriftRatio] times the climb, and it opens past [openPx].
 * One that starts sideways is left to the sideways slots.
 *
 * [stillPx] is how far up, more up than sideways, a finger can roll and still
 * be holding the key down; see [climbed].
 */
internal class SpaceSwipeUpReader(
    private val slopPx: Float,
    private val openPx: Float,
    stillPx: Float,
) {
    private val stillPx = minOf(stillPx, slopPx)
    private var started = false

    /**
     * Whether the finger has set off upward, so this press is a swipe and no
     * longer a hold. What the hold opens comes at 250 ms, and a swipe up has
     * further to go than most fingers get in that: the language picker, the
     * keyboard list or the long press keys opened halfway up, took the rest of
     * the swipe, and the touchpad never opened (#1413).
     */
    var climbed = false
        private set

    /** The reading with the finger [dx] and [dy] from where it went down. */
    fun read(dx: Float, dy: Float): SpaceUpRead {
        val up = -dy
        if (up > abs(dx)) {
            if (up > stillPx) climbed = true
            if (up > slopPx) started = true
        }
        val goingUp = if (started) abs(dx) < up * SpaceSwipeUpDriftRatio else up > abs(dx)
        return when {
            !goingUp -> SpaceUpRead.ELSEWHERE
            up > openPx -> SpaceUpRead.OPENS
            else -> SpaceUpRead.CLIMBING
        }
    }
}

/**
 * Which way the caret keeps going a line at a time while a finger on the
 * spacebar's 2-D pad rests at [y], past the keyboard's top or bottom edge:
 * -1 up, 1 down, 0 for neither (#444).
 *
 * A band the drag began in doesn't count, and nor does a finger that only
 * rolled into one: it has to have gone [lineStepPx] toward the edge first
 * (#1573). A spacebar just above the bottom band is a few pixels from it, and a
 * sideways cursor drag that dipped those few pixels sent a line down every
 * 200 ms, which in a one-line message is the end of the text (#1413's
 * recording). After a swipe up the distance counts from [restY] as well, where
 * the swipe came to rest; [pressY] when no swipe up opened the pad. Downward
 * it counts from there alone once the swipe went [lineStepPx] or more.
 */
internal fun spacePadEdgeLine(
    y: Float,
    pressY: Float,
    restY: Float,
    topEdge: Float,
    bottomEdge: Float,
    lineStepPx: Float,
): Int {
    val upFrom = minOf(pressY, restY)
    // Once a swipe up has carried the finger off, the press is long left: only
    // the way back down counts (#1952).
    val downFrom = if (pressY - restY >= lineStepPx) restY else maxOf(pressY, restY)
    return when {
        y < topEdge && upFrom >= topEdge && upFrom - y >= lineStepPx -> -1
        y > bottomEdge && downFrom <= bottomEdge && y - downFrom >= lineStepPx -> 1
        else -> 0
    }
}
