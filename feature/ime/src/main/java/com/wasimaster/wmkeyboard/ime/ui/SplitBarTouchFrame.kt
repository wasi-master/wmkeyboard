package com.wasimaster.wmkeyboard.ime.ui

import android.content.Context
import android.view.MotionEvent
import android.widget.FrameLayout
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect

/**
 * Moves touches back to where what is drawn under them was laid out: on the
 * right half of a split bar row (#1256), and on the halves of a floating
 * keyboard while they are apart (#1596, see [FloatingHalves]).
 *
 * With the see-through gap on, a bar row over a split board is laid out the
 * gap's width narrower and its right half drawn that much further right (see
 * [rememberSplitBarHalves]). Compose finds what a finger is on from the layout, so a
 * tap on a word drawn right of the gap would land on whatever the layout has
 * there instead. This frame sits between the keyboard's view and its outer
 * frame and moves each such pointer by [SplitBarShift.dx] before Compose sees
 * it. Halves that are apart move theirs by [FloatingHalfArea.dx] and
 * [FloatingHalfArea.dy] first, onto the panel as it was laid out, where the
 * split bar rows are then looked up (see [splitTouchMove]).
 *
 * A pointer is moved, or not, by where it went down, for the whole of its
 * gesture: a drag that starts on the right half and crosses to the left stays
 * in the row's own space throughout, and a finger typing on the keys while
 * another holds a word is left where it is. The outer frame still reads the
 * raw touch, so a swipe in from the screen's right edge is still Back there.
 */
internal class SplitBarTouchFrame(context: Context) : FrameLayout(context) {

    /** The right halves of the split bar rows, in window pixels; empty when nothing is split. */
    var shifts: List<SplitBarShift> = emptyList()

    /** The floating halves as drawn, in window pixels; empty while the panel is in one piece. */
    var halves: List<FloatingHalfArea> = emptyList()

    /** The pointers moved in the gesture under way, by id, and how far each is moved. */
    private val moved = HashMap<Int, IntOffset>()

    private val location = IntArray(2)

    /** How far a touch at this frame's [x], [y] moves; zero for one outside every split half. */
    private fun moveAt(x: Float, y: Float): IntOffset {
        if (shifts.isEmpty() && halves.isEmpty()) return IntOffset.Zero
        getLocationInWindow(location)
        return splitTouchMove(halves, shifts, (x + location[0]).toInt(), (y + location[1]).toInt())
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                moved.clear()
                val move = moveAt(ev.x, ev.y)
                if (move != IntOffset.Zero) moved[ev.getPointerId(0)] = move
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                val index = ev.actionIndex
                val move = moveAt(ev.getX(index), ev.getY(index))
                if (move != IntOffset.Zero) moved[ev.getPointerId(index)] = move
            }
        }
        val handled = if (moved.isEmpty()) super.dispatchTouchEvent(ev) else dispatchMoved(ev)
        when (ev.actionMasked) {
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> moved.clear()
            MotionEvent.ACTION_POINTER_UP -> moved.remove(ev.getPointerId(ev.actionIndex))
        }
        return handled
    }

    private fun dispatchMoved(ev: MotionEvent): Boolean {
        val count = ev.pointerCount
        val shared = moved[ev.getPointerId(0)]
        val allSame = (0 until count).all { moved[ev.getPointerId(it)] == shared }
        // One move for every pointer, which is the usual case of a single
        // finger: offset a copy, keeping the history velocity tracking reads.
        val copy = if (shared != null && allSame) {
            MotionEvent.obtain(ev).apply { offsetLocation(shared.x.toFloat(), shared.y.toFloat()) }
        } else {
            val properties = Array(count) { MotionEvent.PointerProperties().also { p -> ev.getPointerProperties(it, p) } }
            val coords = Array(count) { index ->
                MotionEvent.PointerCoords().also { c ->
                    ev.getPointerCoords(index, c)
                    val move = moved[ev.getPointerId(index)] ?: IntOffset.Zero
                    c.x += move.x
                    c.y += move.y
                }
            }
            MotionEvent.obtain(
                ev.downTime, ev.eventTime, ev.action, count, properties, coords,
                ev.metaState, ev.buttonState, ev.xPrecision, ev.yPrecision,
                ev.deviceId, ev.edgeFlags, ev.source, ev.flags,
            )
        }
        return try {
            super.dispatchTouchEvent(copy)
        } finally {
            copy.recycle()
        }
    }

    // Explore by touch: TalkBack finds what is under the finger the same way.
    override fun dispatchHoverEvent(event: MotionEvent): Boolean {
        val move = moveAt(event.x, event.y)
        if (move == IntOffset.Zero) return super.dispatchHoverEvent(event)
        val copy = MotionEvent.obtain(event).apply { offsetLocation(move.x.toFloat(), move.y.toFloat()) }
        return try {
            super.dispatchHoverEvent(copy)
        } finally {
            copy.recycle()
        }
    }
}

/**
 * How far a touch at [x], [y] in the window moves to land on what is drawn
 * there: off a floating half onto the panel as laid out, and from there off
 * the right half of a split bar row onto the row as laid out. Zero on
 * neither. Where the halves overlap, the first of [halves] is the one drawn
 * on top.
 */
internal fun splitTouchMove(
    halves: List<FloatingHalfArea>,
    shifts: List<SplitBarShift>,
    x: Int,
    y: Int,
): IntOffset {
    fun IntRect.holds(px: Int, py: Int) = px >= left && px < right && py >= top && py < bottom
    val half = halves.firstOrNull { it.area.holds(x, y) }?.let { IntOffset(it.dx, it.dy) } ?: IntOffset.Zero
    val bar = shifts.firstOrNull { it.area.holds(x + half.x, y + half.y) }?.dx ?: 0
    return IntOffset(half.x + bar, half.y)
}
