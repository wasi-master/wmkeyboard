package com.wasimaster.wmkeyboard.ime.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.abs

/**
 * Swipe down to hide on a row of tools of its own: the tools row the Where
 * the tools go placements Always and A button add, and the second toolbar.
 * The suggestion strip has its own detector, which also pages the words; these
 * rows have nothing else a swipe down could mean, so it only hides.
 *
 * Gives way to anything under the finger that took the gesture first (a tool
 * picked up, a bound swipe down on a tool, the toolbox button closing the row)
 * and to travel that goes up or sideways first, so a tool's swipe up and a
 * scrolling row work as before. [enabled] off installs nothing.
 */
@Composable
internal fun Modifier.toolbarHideSwipe(enabled: Boolean): Modifier {
    if (!enabled) return this
    val hide by rememberUpdatedState(LocalHideKeyboard.current)
    return pointerInput(Unit) {
        val threshold = ToolbarSwipeHideThreshold.toPx()
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            var dragging = false
            while (true) {
                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed || change.isConsumed) break
                val total = change.position - down.position
                if (!dragging) {
                    val slop = viewConfiguration.touchSlop
                    when {
                        total.y > slop && total.y >= abs(total.x) -> dragging = true
                        abs(total.x) > slop || -total.y > slop -> break
                        else -> continue
                    }
                }
                change.consume()
                if (total.y > threshold) {
                    hide()
                    break
                }
            }
        }
    }
}
