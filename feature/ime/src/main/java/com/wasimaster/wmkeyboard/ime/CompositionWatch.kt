package com.wasimaster.wmkeyboard.ime

import android.os.Handler
import android.os.Looper
import android.view.Choreographer
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.platform.compositionContext

/**
 * Notices a keyboard that stays on its first frame (#2009).
 *
 * On a Galaxy S23 with Android 17 the window sometimes came up with the
 * toolbar row empty, the board in the room of the system's bar and that bar's
 * buttons in the wrong colour: everything a recomposition or an effect puts
 * right after the first frame, and none of it ever came. The composition was
 * made on a recomposer that no longer runs, and nothing in Compose replaces
 * one while its view stays where it is.
 *
 * So each show asks the composition a question that takes both a recomposition
 * and an effect to answer ([Answer]). No answer a moment later, with frames
 * going by, and [onStuck] is told what state the recomposer is in.
 */
internal class CompositionWatch(
    private val view: () -> View?,
    private val onStuck: (recomposer: String) -> Unit,
) {
    private val asked = mutableIntStateOf(0)
    private var answered = -1
    private var reports = 0
    private val handler = Handler(Looper.getMainLooper())
    private val look = Runnable { countFrames(FRAMES) }

    /** In the keyboard's composition, outside everything that can be skipped with it. */
    @Composable
    fun Answer() {
        val question = asked.intValue
        LaunchedEffect(question) { answered = question }
    }

    /** The window is on screen. */
    fun shown() {
        if (reports >= MAX_REPORTS) return
        asked.intValue++
        lookLater()
    }

    /** The window is off screen, where nothing is composed. */
    fun hidden() = handler.removeCallbacks(look)

    /** Looks once more, after something was done about it. */
    fun lookLater() {
        handler.removeCallbacks(look)
        handler.postDelayed(look, WAIT_MS)
    }

    /** Frames, and not only time: a main thread that was busy for the whole wait has had no chance to answer. */
    private fun countFrames(left: Int) {
        val shown = view()?.takeIf { it.isAttachedToWindow && it.isShown } ?: return
        if (answered == asked.intValue) return
        if (left > 0) {
            Choreographer.getInstance().postFrameCallback { countFrames(left - 1) }
            return
        }
        if (++reports > MAX_REPORTS) return
        val recomposer = contentRoot(shown).compositionContext as? Recomposer
        onStuck(recomposer?.currentState?.value?.name ?: "none")
    }

    companion object {
        private const val WAIT_MS = 1000L
        private const val FRAMES = 4

        /** A phone where drawing afresh does not help is left alone after this many. */
        private const val MAX_REPORTS = 6

        /** The view Compose keeps a window's recomposer on: the one right under the window's content frame. */
        private fun contentRoot(view: View): View {
            var at = view
            while (true) {
                val parent = at.parent as? View ?: return at
                if (parent.id == android.R.id.content) return at
                at = parent
            }
        }

        /** Lets go of the recomposer [view]'s window has, so the next composition in it gets a new one. */
        fun forgetRecomposer(view: View) {
            contentRoot(view).compositionContext = null
        }
    }
}
