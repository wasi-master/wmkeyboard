package com.wasimaster.wmkeyboard.ime.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import com.wasimaster.wmkeyboard.core.layout.SwipeDirection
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
 * Plain fields: nothing draws from them, and the loop runs on the main thread.
 */
internal class LetterDeleteSwipe {
    var settings = KeyboardSettings()
    var calls = DeleteSwipeCallbacks()
    var feedback: () -> Unit = {}

    /** The finger is deleting and putting back; no bound action runs at its lift. */
    var active = false
        private set

    private var byWord = false

    /** Where the next step is measured from, walked one step at a time. */
    private var anchorX = 0f
    private var stepPx = 1f

    /** A new touch, which is nothing yet. */
    fun reset() {
        active = false
    }

    /** A swipe was claimed heading [direction], with the finger at [x]: its first step is taken there. */
    fun begin(direction: SwipeDirection?, x: Float, dpPx: Float) {
        val unit = settings.gesture.oneFingerDelete
        active = unit != OneFingerDelete.OFF && direction.isSideways()
        if (!active) return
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
        anchorX = x
        step(back = direction == SwipeDirection.RIGHT)
    }

    fun move(x: Float) {
        if (!active) return
        val steps = ((x - anchorX) / stepPx).toInt()
        // Moved on even when there is nothing to take or put back, so turning
        // round at the start of the text answers one step later, not after the
        // whole way back.
        anchorX += steps * stepPx
        var left = abs(steps)
        while (left > 0 && step(back = steps > 0)) left--
    }

    private fun step(back: Boolean): Boolean {
        val done = if (back) calls.onLetterRestore() else calls.onLetterDelete(byWord)
        if (done) feedback()
        return done
    }
}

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
