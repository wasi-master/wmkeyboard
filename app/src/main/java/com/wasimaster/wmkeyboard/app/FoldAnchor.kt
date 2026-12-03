package com.wasimaster.wmkeyboard.app

import android.os.SystemClock
import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot

/**
 * Holds a fold's heading where it was pressed while the page settles (#1678).
 *
 * Opening a fold past the open-folds limit closes the oldest open ones, and
 * when one of those sat above, its rows shrank away while the page kept its
 * scroll: everything below slid up by the height that went, the heading just
 * pressed with it, and a long closed group left the page scrolled "three feet
 * down to nothing" until the scroll caught up. Armed by the press, this
 * watches the heading and scrolls the page by however far it drifts, so the
 * heading stays under the finger and its rows open below it. Disarmed after
 * [FOLD_ANCHOR_MS], or at once when the reader scrolls.
 */
@Stable
internal class FoldAnchor(private val scroll: ScrollState?) {
    private var armedUntil = 0L
    private var anchorY = Float.NaN

    fun arm() {
        if (scroll != null) armedUntil = SystemClock.uptimeMillis() + FOLD_ANCHOR_MS
    }

    val modifier: Modifier = Modifier.onGloballyPositioned { coordinates ->
        val y = coordinates.positionInRoot().y
        val page = scroll
        val armed = page != null && !page.isScrollInProgress && SystemClock.uptimeMillis() < armedUntil
        if (!armed || anchorY.isNaN()) {
            armedUntil = if (armed) armedUntil else 0L
            anchorY = y
            return@onGloballyPositioned
        }
        val drift = y - anchorY
        // Moved up by the rows that closed above: scroll back by as much. The
        // anchor stays put, so the next pass measures from the same line.
        if (drift != 0f) page?.dispatchRawDelta(drift)
    }
}

@Composable
internal fun rememberFoldAnchor(): FoldAnchor {
    val scroll = LocalScreenScroll.current
    return remember(scroll) { FoldAnchor(scroll) }
}

/** Long enough for the closing folds' shrink to run out. */
private const val FOLD_ANCHOR_MS = 900L
