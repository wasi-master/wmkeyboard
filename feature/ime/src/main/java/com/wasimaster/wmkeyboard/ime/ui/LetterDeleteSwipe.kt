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

    /** A new touch, which is nothing yet. */
    fun reset() {
        active = false
        armed = false
    }

    /**
     * A swipe was claimed heading [direction], with the finger at [x] at
     * [uptimeMs]: its first step is taken there, or once the finger has
     * stayed down long enough where the direction has an action of its own.
     */
    fun begin(direction: SwipeDirection?, x: Float, dpPx: Float, uptimeMs: Long = 0L) {
        active = false
        armed = false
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
        if (settings.gesture.oneFingerBindings.oneFingerActionOf(direction) != null) {
            armed = true
            claimedAt = uptimeMs
            return
        }
        engage(x)
    }

    /** The finger, still down, is at [x] at [uptimeMs]. */
    fun move(x: Float, uptimeMs: Long = Long.MAX_VALUE) {
        if (armed) {
            if (uptimeMs - claimedAt < LetterDeleteHoldMs) return
            armed = false
            engage(x)
            return
        }
        if (!active) return
        val steps = ((x - anchorX) / stepPx).toInt()
        // Moved on even when there is nothing to take or put back, so turning
        // round at the start of the text answers one step later, not after the
        // whole way back.
        anchorX += steps * stepPx
        var left = abs(steps)
        while (left > 0 && step(back = steps > 0)) left--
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
