package com.wasimaster.wmkeyboard.docshots

import android.os.Looper
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.unit.LayoutDirection
import java.time.Duration
import kotlin.math.abs
import kotlin.math.sign
import org.robolectric.Shadows.shadowOf

/** Scrolls tried before a node is left where it is. */
private const val SCROLL_TRIES = 5

/**
 * Scrolls [node] into view in the list it is in, if it is in one.
 *
 * Compose's own performScrollTo asks for the scroll again and again until the
 * node is there. The scroll is an animation, so with the clock stopped, as it
 * is under the keyboard and on a screen with a focused field, it never got
 * there and the shot hung for good. Here the clock is moved on after each ask,
 * and the asking ends.
 */
internal fun ComposeTestRule.bringIntoView(node: SemanticsNodeInteraction) {
    repeat(SCROLL_TRIES) {
        val target = runCatching { node.fetchSemanticsNode() }.getOrNull() ?: return
        val list = generateSequence(target.parent) { it.parent }.firstOrNull { SemanticsActions.ScrollBy in it.config } ?: return
        val by = scrollNeeded(target, list)
        if (by.x == 0f && by.y == 0f) return
        runOnUiThread { list.config[SemanticsActions.ScrollBy].action?.invoke(by.x, by.y) }
        repeat(10) {
            mainClock.advanceTimeBy(100)
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
        }
    }
}

/** How far [list] has to scroll for [target] to be inside it: the shorter way on each axis it scrolls, as performScrollTo has it. */
private fun scrollNeeded(target: SemanticsNode, list: SemanticsNode): Offset {
    val coordinates = list.layoutInfo.coordinates
    val view = coordinates.boundsInParent().translate(coordinates.parentLayoutCoordinates?.positionInRoot() ?: Offset.Zero)
    fun delta(a: Float, b: Float) = if (sign(a) != sign(b)) 0f else if (abs(a) < abs(b)) a else b
    val at = target.positionInRoot
    val across = list.config.getOrNull(SemanticsProperties.HorizontalScrollAxisRange)
    val down = list.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange)
    var dx = if (across == null) 0f else delta(at.x - view.left, at.x + target.size.width - view.right)
    var dy = if (down == null) 0f else delta(at.y - view.top, at.y + target.size.height - view.bottom)
    if (across?.reverseScrolling == true) dx = -dx
    if (list.layoutInfo.layoutDirection == LayoutDirection.Rtl) dx = -dx
    if (down?.reverseScrolling == true) dy = -dy
    return Offset(dx, dy)
}
