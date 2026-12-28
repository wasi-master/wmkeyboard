package com.wasimaster.wmkeyboard.ime.ui

import com.wasimaster.wmkeyboard.core.layout.FlickDirection
import com.wasimaster.wmkeyboard.core.layout.Key
import com.wasimaster.wmkeyboard.core.layout.KeyAction
import com.wasimaster.wmkeyboard.core.layout.SwipeDirection
import com.wasimaster.wmkeyboard.core.layout.flickArm
import com.wasimaster.wmkeyboard.core.layout.hasFlicks
import com.wasimaster.wmkeyboard.core.settings.GestureSettings
import com.wasimaster.wmkeyboard.ime.LayoutMode
import com.wasimaster.wmkeyboard.ime.angularGap
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Decides whether one finger on the letters is a board swipe (gap list item
 * 44), one pointer event at a time. Pure, so the rules are tested on the JVM;
 * the grid's pointer loop feeds it and acts on [claimed]. Only ever run while
 * glide typing is off: with glide on, the same movement is a word.
 *
 * With glide off a finger that slides is still mostly typing: it rolled off
 * its key, or it is holding for the alternates. So the swipe is claimed only
 * when it can be nothing else:
 *
 *  - one finger, alone: a second finger landing first makes it typing, or a
 *    multi-finger swipe, and the touch is given up;
 *  - it travels as far as its direction asks ([claimFor]) from where it
 *    landed, within [windowMs] of landing, so a press and hold never becomes
 *    one however far it later drifts;
 *  - it heads along one axis, within the same cone the multi-finger swipe
 *    uses. Up to [claimPx] it has time to straighten, since a finger's first
 *    few dp point nowhere much. A diagonal that has gone that far is no
 *    direction and is given up, and so is a heading with no action, which
 *    asks for an infinite distance.
 *
 * Until the claim nothing is consumed, so the key under the finger types as
 * it always did.
 *
 * @param claimPx how far the finger can go before it has to be a swipe: the
 *   usual distance, or the user's own when that is longer
 * @param claimFor how far it has to go in each direction, read live (#1666);
 *   see [oneFingerClaimPx]
 */
internal class OneFingerSwipeTracker(
    private val claimPx: Float,
    private val windowMs: Long,
    private val claimFor: (SwipeDirection) -> Float = { claimPx },
) {
    private var id: Long? = null
    private var startX = 0f
    private var startY = 0f
    private var lastX = 0f
    private var lastY = 0f
    private var downAt = 0L
    private var lifted = false

    /** The direction it was claimed in. */
    var claimedAs: SwipeDirection? = null
        private set

    /** The finger is a swipe; from here every change belongs to it. */
    var claimed = false
        private set

    /** This touch can no longer become a swipe. */
    var abandoned = false
        private set

    /** Something else took the touch: a popup, another gesture. */
    fun abandon() {
        if (!claimed) abandoned = true
    }

    /**
     * One pointer's state in the latest event. Returns true when this call is
     * the one that claimed the swipe.
     */
    fun track(pointer: Long, x: Float, y: Float, pressed: Boolean, uptimeMs: Long): Boolean {
        val first = id
        if (first == null) {
            if (!pressed) return false
            id = pointer
            startX = x
            startY = y
            lastX = x
            lastY = y
            downAt = uptimeMs
            return false
        }
        if (pointer != first) {
            // A second finger: typing, or another gesture's, never this one.
            if (pressed && !claimed) abandoned = true
            return false
        }
        if (!pressed) {
            lifted = true
            if (!claimed) abandoned = true
            return false
        }
        lastX = x
        lastY = y
        if (claimed || abandoned) return false
        if (uptimeMs - downAt > windowMs) {
            // Past the window it is a hold or a slow drag, not a swipe.
            abandoned = true
            return false
        }
        val dx = x - startX
        val dy = y - startY
        val gone = dx * dx + dy * dy
        val heading = axisOf(dx, dy)
        val needPx = heading?.let(claimFor)
        if (needPx != null && gone >= needPx * needPx) {
            claimedAs = heading
            claimed = true
            return true
        }
        if (gone >= claimPx * claimPx && (needPx == null || needPx.isInfinite())) abandoned = true
        return false
    }

    /**
     * The swipe's direction once the finger is up, or null unless it was
     * claimed. That is the way it ended up heading, unless that way asks for
     * further than the way it was claimed in did and it has not gone that far:
     * a short swipe left that curls up is not a swipe up (#1666).
     */
    fun result(): SwipeDirection? {
        if (!claimed || !lifted) return null
        val ended = axisOf(lastX - startX, lastY - startY, cone = false) ?: return null
        val taken = claimedAs ?: return ended
        val endedPx = claimFor(ended)
        return if (endedPx > claimFor(taken) && travel() < endedPx) taken else ended
    }

    /** How far the finger has gone from where it landed. */
    fun travel(): Float {
        val dx = lastX - startX
        val dy = lastY - startY
        return sqrt(dx * dx + dy * dy)
    }

    private fun axisOf(dx: Float, dy: Float, cone: Boolean = true): SwipeDirection? {
        if (dx == 0f && dy == 0f) return null
        val major = maxOf(abs(dx), abs(dy))
        val minor = minOf(abs(dx), abs(dy))
        if (cone && minor > major * FingerSwipeTracker.AXIS_CONE_TAN) return null
        return when {
            abs(dx) >= abs(dy) -> if (dx > 0f) SwipeDirection.RIGHT else SwipeDirection.LEFT
            else -> if (dy > 0f) SwipeDirection.DOWN else SwipeDirection.UP
        }
    }
}

/**
 * Whether a one-finger board swipe may start on [key]: a key that types a
 * letter, and has no flick arms of its own, which already own a swipe off it.
 * On the [symbols] pages (#1981), any key that types something: the marks and
 * digits there are the page, and most of the ones with an arm have only one,
 * so what the arms cover is asked per direction ([besideFlicks]).
 */
internal fun startsOneFingerSwipe(key: Key, symbols: Boolean = false): Boolean {
    if (key.action != KeyAction.Text) return false
    val text = key.output ?: key.label
    if (symbols) return text.isNotBlank()
    return !key.hasFlicks() && text.isNotEmpty() && Character.isLetter(text.codePointAt(0))
}

/** Whether the grid shows a page [GestureSettings.oneFingerSwipes] work on. */
internal fun oneFingerPage(mode: LayoutMode, gesture: GestureSettings): Boolean = when (mode) {
    LayoutMode.LETTERS -> true
    LayoutMode.SYMBOLS, LayoutMode.SYMBOLS_SHIFTED, LayoutMode.NAMED -> gesture.oneFingerOnSymbols
    LayoutMode.FN, LayoutMode.SECONDARY -> false
}

/**
 * These claims, less the directions [key] has an arm on or right beside: a
 * flick up keeps its strokes, and a swipe left or right off the same key is
 * free to be the board's.
 */
internal fun ((SwipeDirection) -> Float).besideFlicks(key: Key): (SwipeDirection) -> Float {
    val base = this
    if (!key.hasFlicks()) return base
    return { direction ->
        val taken = FlickDirection.entries.any { arm ->
            angularGap(arm.compassDegrees, direction.compassDegrees()) <= ARM_BESIDE_DEGREES && key.flickArm(arm) != null
        }
        if (taken) Float.POSITIVE_INFINITY else base(direction)
    }
}

/** A diagonal arm is this far off the straight directions on both sides of it. */
private const val ARM_BESIDE_DEGREES = 45f

private fun SwipeDirection.compassDegrees(): Float = when (this) {
    SwipeDirection.UP -> 0f
    SwipeDirection.RIGHT -> 90f
    SwipeDirection.DOWN -> 180f
    SwipeDirection.LEFT -> 270f
}

/**
 * How far the finger usually has to travel before a one-finger swipe is
 * claimed, in dp: the default of `GestureSettings.oneFingerDistanceDp`, and
 * the least where a shorter gesture goes the same way ([oneFingerClaimPx]).
 */
internal const val OneFingerSwipeClaimDp = 64f

/** How soon after landing it has to get there, in milliseconds. */
internal const val OneFingerSwipeWindowMs = 350L
