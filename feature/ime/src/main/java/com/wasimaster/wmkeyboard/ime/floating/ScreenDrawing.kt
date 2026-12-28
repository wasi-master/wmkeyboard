package com.wasimaster.wmkeyboard.ime.floating

import com.wasimaster.wmkeyboard.core.media.gallery.edit.BrushKind
import com.wasimaster.wmkeyboard.core.media.gallery.edit.NPoint
import com.wasimaster.wmkeyboard.core.media.gallery.edit.Stroke
import kotlin.math.hypot
import kotlin.math.min

/** One thing done to a drawing on the screen, which Undo takes back. */
internal sealed interface DrawingStep {
    /** A line of the pen, the highlighter, the arrow or the eraser. */
    data class Line(val stroke: Stroke) : DrawingStep

    /** Clear: everything before it is off the screen. */
    data object Wipe : DrawingStep
}

/**
 * The drawing over the screen (#1954) as data: what was drawn, in order, and
 * what Undo took back. The strokes are the photo editor's, with its brushes.
 *
 * Points are fractions of [width] by [height], the canvas the drawing was
 * begun on, and a stroke's width is a fraction of its shorter side. Turning
 * the phone changes the canvas and not the drawing: [CanvasFit] says where
 * it goes there, so turning back puts every line where it was.
 */
internal data class ScreenDrawing(
    val width: Int = 0,
    val height: Int = 0,
    val steps: List<DrawingStep> = emptyList(),
    val undone: List<DrawingStep> = emptyList(),
) {
    /** The lines on screen: those since the last Clear. */
    val lines: List<Stroke>
        get() = steps.subList(steps.lastIndexOf(DrawingStep.Wipe) + 1, steps.size)
            .mapNotNull { (it as? DrawingStep.Line)?.stroke }

    /** Something other than the eraser was drawn since the last Clear. */
    val hasInk: Boolean
        get() = steps.subList(steps.lastIndexOf(DrawingStep.Wipe) + 1, steps.size)
            .any { it is DrawingStep.Line && it.stroke.brush != BrushKind.ERASER }

    val canUndo: Boolean get() = steps.isNotEmpty()
    val canRedo: Boolean get() = undone.isNotEmpty()

    /** On a canvas of [w] by [h], for a drawing nothing was done to yet. One with steps keeps its own. */
    fun on(w: Int, h: Int): ScreenDrawing =
        if (steps.isNotEmpty() || undone.isNotEmpty() || (w == width && h == height)) this else copy(width = w, height = h)

    /** With [stroke] on top. The eraser has nothing to do on an empty screen. */
    fun drawn(stroke: Stroke): ScreenDrawing = when {
        stroke.points.isEmpty() -> this
        stroke.brush == BrushKind.ERASER && !hasInk -> this
        else -> copy(steps = steps + DrawingStep.Line(stroke), undone = emptyList())
    }

    /** Cleared, which Undo takes back. Lines from before an earlier Clear are let go, so clearing frees memory. */
    fun wiped(): ScreenDrawing {
        if (lines.isEmpty()) return this
        val since = steps.subList(steps.lastIndexOf(DrawingStep.Wipe) + 1, steps.size)
        return copy(steps = since + DrawingStep.Wipe, undone = emptyList())
    }

    fun undo(): ScreenDrawing =
        if (steps.isEmpty()) this else copy(steps = steps.dropLast(1), undone = undone + steps.last())

    fun redo(): ScreenDrawing =
        if (undone.isEmpty()) this else copy(steps = steps + undone.last(), undone = undone.dropLast(1))
}

/** Where a drawing begun on one canvas goes on another: as large as fits, in the middle. */
internal data class CanvasFit(val scale: Float, val left: Float, val top: Float, val width: Int, val height: Int) {

    /** A touch at ([x], [y]) on the canvas, as a point of the drawing. */
    fun pointAt(x: Float, y: Float): NPoint = NPoint((x - left) / scale / width, (y - top) / scale / height)

    companion object {
        fun of(drawing: ScreenDrawing, canvasWidth: Int, canvasHeight: Int): CanvasFit {
            val w = drawing.width.coerceAtLeast(1)
            val h = drawing.height.coerceAtLeast(1)
            val scale = min(canvasWidth.toFloat() / w, canvasHeight.toFloat() / h).takeIf { it > 0f } ?: 1f
            return CanvasFit(
                scale = scale,
                left = (canvasWidth - w * scale) / 2f,
                top = (canvasHeight - h * scale) / 2f,
                width = w,
                height = h,
            )
        }
    }
}

/** A line under the finger: its points so far, without the ones too close together to show. */
internal class LineInHand(private val fit: CanvasFit, private val minStepPx: Float) {
    private val kept = ArrayList<NPoint>()
    private var lastX = 0f
    private var lastY = 0f

    val points: List<NPoint> get() = kept

    /** True when the point was far enough from the last one to be kept. */
    fun add(x: Float, y: Float): Boolean {
        if (kept.isNotEmpty() && hypot(x - lastX, y - lastY) < minStepPx) return false
        kept += fit.pointAt(x, y)
        lastX = x
        lastY = y
        return true
    }
}

/**
 * Whether a finger may draw at [now]: not with Stylus only, and not just
 * after the stylus, when it is the resting palm. The handwriting canvas'
 * own rule.
 */
internal fun fingerDraws(stylusOnly: Boolean, lastStylusAt: Long, now: Long): Boolean =
    !stylusOnly && (lastStylusAt == 0L || now - lastStylusAt >= PALM_REST_MS)

/** Fingers are ignored for this long after the stylus last drew. */
internal const val PALM_REST_MS = 800L

/** What a brush was last set to. */
internal data class BrushChoice(val color: Int, val size: Float) {
    companion object {
        /** The brushes the bar offers, in its order. */
        val BRUSHES = listOf(BrushKind.PEN, BrushKind.MARKER, BrushKind.ARROW, BrushKind.ERASER)

        /** Fractions of the canvas' shorter side, as the photo editor's. */
        const val MIN_SIZE = 0.004f
        const val MAX_SIZE = 0.05f

        fun defaultOf(brush: BrushKind): BrushChoice = when (brush) {
            BrushKind.MARKER -> BrushChoice(0xFFFFCC00.toInt(), 0.02f)
            BrushKind.ERASER -> BrushChoice(0xFFFFFFFF.toInt(), 0.03f)
            else -> BrushChoice(0xFFFF3B30.toInt(), 0.01f)
        }
    }
}
