package com.wasimaster.wmkeyboard.ime.ui

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import com.wasimaster.wmkeyboard.ime.CaretPace
import kotlin.math.abs
import kotlin.math.pow

/** A part of the keyboard under a zoned cursor drag (#1952), and which way it sends the caret. */
internal enum class CursorZone(val dx: Int, val dy: Int) {
    CENTRE(0, 0),
    LEFT(-1, 0),
    RIGHT(1, 0),
    UP(0, -1),
    DOWN(0, 1),
}

/** What the dimmed keyboard lights up: the [zone] the drag is in, on a pad with lines or without. */
internal data class CursorZoneShown(val zone: CursorZone, val vertical: Boolean)

/**
 * A spacebar cursor drag steered by zones (#1952). The middle third of the
 * keyboard, both ways, holds the caret still. Outside it are four zones that
 * keep the caret moving their way, faster the further out the finger is.
 *
 * Once a zone has the drag it keeps it until the finger is back in the middle:
 * drawing in only slows the caret, and wandering across the zone does nothing.
 *
 * A drag begins on the spacebar, which is in the bottom zone. So the zone a
 * swipe up came to rest in waits for the finger to have been somewhere else,
 * and a sideways drag has only the left and right zones, whatever its height,
 * until it has been as high as the middle.
 */
internal class CursorZonePad {
    var zone = CursorZone.CENTRE
        private set

    /** How long until the caret's next step, in [zone]. Nothing moves while [moving] is false. */
    var stepMs = SlowMs
        private set

    /** Whether [zone] moves the caret where the finger is now. */
    var moving = false
        private set
    private var blocked: CursorZone? = null
    private var begun = false
    private var flat = false

    /**
     * The finger is at [x], [y], both 0 to 1 across the keyboard. [vertical]
     * is whether the drag moves between lines as well, [sweptUp] whether a
     * swipe up opened it, and [scale] the user's Cursor speed against the
     * standard one.
     */
    fun read(x: Float, y: Float, vertical: Boolean, sweptUp: Boolean, scale: Float) {
        var here = zoneAt(x, y, vertical)
        if (!begun) {
            begun = true
            blocked = here.takeIf { sweptUp && it != CursorZone.CENTRE }
            flat = vertical && !sweptUp && abs(y - 0.5f) > MiddleReach
        }
        if (flat) {
            if (abs(y - 0.5f) > MiddleReach) here = zoneAt(x, y, vertical = false) else flat = false
        }
        if (here != blocked) blocked = null
        if (here == CursorZone.CENTRE) {
            zone = CursorZone.CENTRE
        } else if (zone == CursorZone.CENTRE && here != blocked) {
            zone = here
        }
        val out = when (zone) {
            CursorZone.CENTRE -> 0f
            CursorZone.LEFT -> outside(1f - x)
            CursorZone.RIGHT -> outside(x)
            CursorZone.UP -> outside(1f - y)
            CursorZone.DOWN -> outside(y)
        }
        moving = zone != CursorZone.CENTRE && out > 0f
        val slow = if (zone.dy != 0) SlowLineMs else SlowMs
        val fast = if (zone.dy != 0) FastLineMs else FastMs
        stepMs = (slow * (fast.toFloat() / slow).pow(out.coerceIn(0f, 1f)) * scale).toLong().coerceAtLeast(LeastMs)
    }

    companion object {
        private const val SlowMs = 320L
        private const val FastMs = 32L
        private const val SlowLineMs = 420L
        private const val FastLineMs = 90L
        private const val LeastMs = 16L

        /** How far the middle third goes either side of the middle. */
        private const val MiddleReach = 1f / 6f

        /** How far past the middle third [at] is, 0 at its edge to 1 at the keyboard's. */
        private fun outside(at: Float): Float = (at - 2f / 3f) * 3f

        /** The zone at [x], [y]. A corner goes to the side the finger is further out on. */
        fun zoneAt(x: Float, y: Float, vertical: Boolean): CursorZone {
            val across = abs(x - 0.5f)
            val down = if (vertical) abs(y - 0.5f) else 0f
            return when {
                across <= MiddleReach && down <= MiddleReach -> CursorZone.CENTRE
                across >= down -> if (x < 0.5f) CursorZone.LEFT else CursorZone.RIGHT
                else -> if (y < 0.5f) CursorZone.UP else CursorZone.DOWN
            }
        }
    }
}

/** The shape [shown] covers on a pad of [size], the one [CursorZonePad.zoneAt] cuts it into. */
internal fun cursorZonePath(shown: CursorZoneShown, size: Size): Path {
    val w = size.width
    val h = size.height
    val top = if (shown.vertical) h / 3f else 0f
    val bottom = if (shown.vertical) h * 2f / 3f else h
    val left = w / 3f
    val right = w * 2f / 3f
    fun shape(vararg points: Offset) = Path().apply {
        moveTo(points[0].x, points[0].y)
        for (i in 1 until points.size) lineTo(points[i].x, points[i].y)
        close()
    }
    return when (shown.zone) {
        CursorZone.CENTRE -> Path().apply { addRect(Rect(left, top, right, bottom)) }
        CursorZone.LEFT -> shape(Offset(0f, 0f), Offset(left, top), Offset(left, bottom), Offset(0f, h))
        CursorZone.RIGHT -> shape(Offset(w, 0f), Offset(right, top), Offset(right, bottom), Offset(w, h))
        CursorZone.UP -> shape(Offset(0f, 0f), Offset(left, top), Offset(right, top), Offset(w, 0f))
        CursorZone.DOWN -> shape(Offset(0f, h), Offset(left, bottom), Offset(right, bottom), Offset(w, h))
    }
}

/** The field's own letter and line sizes, for a cursor drag that keeps up with the finger (#1955). */
internal val LocalCaretPace = staticCompositionLocalOf { CaretPace() }
