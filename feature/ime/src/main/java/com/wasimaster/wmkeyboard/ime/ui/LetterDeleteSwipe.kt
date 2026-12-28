package com.wasimaster.wmkeyboard.ime.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import com.wasimaster.wmkeyboard.core.layout.SwipeDirection
import com.wasimaster.wmkeyboard.core.layout.oneFingerActionOf
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.core.settings.OneFingerDelete
import kotlin.math.abs

/**
 * A one-finger swipe across the letters that deletes as it goes left and puts
 * the text back as it goes right, the way TypeWise's does (#1822). The grid's
 * one-finger loop hands it the finger once a sideways swipe is claimed; from
 * there the text follows the finger, with nothing left to do at the lift.
 *
 * What was deleted is held by the service and not by the stroke, so a swipe
 * right later on puts it back too, for as long as nothing else has changed the
 * text ([DeleteSwipeCallbacks.onLetterRestore]).
 *
 * A direction with an action of its own keeps it (#1822 again): a quick swipe
 * that lifts runs that action, as with this off, and only a finger still down
 * [LetterDeleteHoldMs] after the claim starts deleting or putting back. A
 * direction with nothing bound starts at the claim.
 *
 * A finger that reaches the side of the board has no room left to go on, so
 * resting there goes on by itself, a step at a time at the held Backspace's
 * pace: deleting at the left side, putting back at the right (#1822, as
 * TypeWise does). The loop asks [waitMs] how long to wait for the finger
 * before it calls [tick].
 *
 * Plain fields: nothing draws from them, and the loop runs on the main thread.
 */
internal class LetterDeleteSwipe {
    var settings = KeyboardSettings()
    var calls = DeleteSwipeCallbacks()
    var feedback: () -> Unit = {}

    /** The finger is deleting and putting back; no bound action runs at its lift. */
    var active = false
        private set

    /** Claimed sideways with an action bound there: deleting waits for the finger to stay down. */
    private var armed = false
    private var claimedAt = 0L
    private var heading: SwipeDirection? = null

    private var byWord = false

    /** Where the next step is measured from, walked one step at a time. */
    private var anchorX = 0f
    private var stepPx = 1f

    /** The board's width, and how close to a side counts as being at it. */
    private var widthPx = 0f
    private var sidePx = 0f

    /** The side the finger rests at, when the next step there is due, and the last time heard of. */
    private var side: SwipeDirection? = null
    private var nextAtMs = 0L
    private var nowMs = 0L
    private var lastX = 0f

    /** False until the finger has been away from the side it started at, so a swipe left off P puts nothing back. */
    private var sideCounts = false

    /** A new touch, which is nothing yet. */
    fun reset() {
        active = false
        armed = false
        side = null
    }

    /**
     * A swipe was claimed heading [direction], with the finger at [x] at
     * [uptimeMs]: its first step is taken there, or once the finger has
     * stayed down long enough where the direction has an action of its own.
     * [widthPx] is the board's, or 0 to go on by nothing but the finger.
     */
    fun begin(direction: SwipeDirection?, x: Float, dpPx: Float, uptimeMs: Long = 0L, widthPx: Float = 0f) {
        reset()
        val unit = settings.gesture.oneFingerDelete
        if (unit == OneFingerDelete.OFF || direction == null || !direction.isSideways()) return
        heading = direction
        byWord = unit == OneFingerDelete.WORDS
        // The Backspace swipe's own distances, so the two feel alike. A word
        // is the length its later words take, not the longer first pull: the
        // swipe has already gone far enough to be one.
        val stepDp = if (byWord) {
            settings.textEditing.backspaceWordStepDp * NEXT_WORD_STEP_RATIO
        } else {
            settings.textEditing.backspaceCharStepDp.toFloat()
        }
        stepPx = (stepDp * dpPx).coerceAtLeast(1f)
        this.widthPx = widthPx
        sidePx = LetterDeleteSideDp * dpPx
        lastX = x
        nowMs = uptimeMs
        sideCounts = sideAt(x).let { it == null || it == direction }
        if (settings.gesture.oneFingerBindings.oneFingerActionOf(direction) != null) {
            armed = true
            claimedAt = uptimeMs
            return
        }
        engage(x)
    }

    /** The finger, still down, is at [x] at [uptimeMs]. */
    fun move(x: Float, uptimeMs: Long = Long.MAX_VALUE) {
        lastX = x
        nowMs = uptimeMs
        if (armed) {
            if (uptimeMs - claimedAt < LetterDeleteHoldMs) return
            armed = false
            engage(x)
            rest(x, uptimeMs)
            return
        }
        if (!active) return
        rest(x, uptimeMs)
        val steps = ((x - anchorX) / stepPx).toInt()
        // Moved on even when there is nothing to take or put back, so turning
        // round at the start of the text answers one step later, not after the
        // whole way back.
        anchorX += steps * stepPx
        var left = abs(steps)
        while (left > 0 && step(back = steps > 0)) left--
        if (side != null && uptimeMs >= nextAtMs) sideStep()
    }

    /** The side [x] is at, or null for anywhere else. */
    private fun sideAt(x: Float): SwipeDirection? = when {
        widthPx <= sidePx * 2 -> null
        x <= sidePx -> SwipeDirection.LEFT
        x >= widthPx - sidePx -> SwipeDirection.RIGHT
        else -> null
    }

    /** Notes where the finger is, and starts the wait when it has just come to a side. */
    private fun rest(x: Float, uptimeMs: Long) {
        val at = sideAt(x)
        if (at == null) sideCounts = true
        val next = at.takeIf { sideCounts }
        if (next == side) return
        side = next
        nextAtMs = uptimeMs + LetterDeleteSideWaitMs
    }

    /** How long to wait for the finger before [tick], or null to wait for it as long as it takes. */
    fun waitMs(): Long? = when {
        armed -> (claimedAt + LetterDeleteHoldMs - nowMs).coerceAtLeast(1L)
        active && side != null -> (nextAtMs - nowMs).coerceAtLeast(1L)
        else -> null
    }

    /** [waitMs] went by with the finger still: deleting starts, or takes one more step at the side. */
    fun tick() {
        if (armed) {
            move(lastX, claimedAt + LetterDeleteHoldMs)
            return
        }
        if (!active || side == null) return
        nowMs = nextAtMs
        sideStep()
    }

    private fun sideStep() {
        val pace = if (byWord) settings.keyRepeat.wordDeleteMs else settings.keyRepeat.deleteMs
        nextAtMs = nowMs + pace.coerceAtLeast(1)
        // Nothing left to take or put back: no more steps until the finger
        // has left the side and come to it again.
        if (!step(back = side == SwipeDirection.RIGHT)) {
            side = null
            sideCounts = false
        }
    }

    /** From here the text follows the finger, starting with a step where it is. */
    private fun engage(x: Float) {
        active = true
        anchorX = x
        step(back = heading == SwipeDirection.RIGHT)
    }

    private fun step(back: Boolean): Boolean {
        val done = if (back) calls.onLetterRestore() else calls.onLetterDelete(byWord)
        if (done) feedback()
        return done
    }
}

/**
 * How long a finger has to stay down after a sideways swipe is claimed before
 * it deletes as it goes, where the direction has an action too. A quick swipe
 * lifts well inside it.
 */
internal const val LetterDeleteHoldMs = 200L

/** How close to the board's side a finger has to be for the deleting to go on by itself, about half a key. */
internal const val LetterDeleteSideDp = 20f

/** How long it rests there first, so a long swipe that ends at the side stops where it stopped. */
internal const val LetterDeleteSideWaitMs = 350L

internal fun SwipeDirection?.isSideways(): Boolean = this == SwipeDirection.LEFT || this == SwipeDirection.RIGHT

/** The grid's [LetterDeleteSwipe], kept on the settings and the callbacks of the latest composition. */
@Composable
internal fun rememberLetterDeleteSwipe(settings: KeyboardSettings): LetterDeleteSwipe {
    val swipe = remember { LetterDeleteSwipe() }
    val calls = LocalDeleteSwipe.current
    val haptic = LocalHapticFeedback.current
    val sound = LocalKeySound.current
    SideEffect {
        swipe.settings = settings
        swipe.calls = calls
        swipe.feedback = {
            if (settings.haptics.enabled && settings.feedback.vibrateOnDeleteSwipe) haptic()
            sound()
        }
    }
    return swipe
}
