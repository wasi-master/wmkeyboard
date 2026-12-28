package com.wasimaster.wmkeyboard.ime.floating

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import com.wasimaster.wmkeyboard.core.media.gallery.edit.BrushKind
import com.wasimaster.wmkeyboard.core.media.gallery.edit.PhotoEditRenderer
import com.wasimaster.wmkeyboard.core.media.gallery.edit.Stroke
import java.util.IdentityHashMap
import kotlin.math.max
import kotlin.math.min

/**
 * Draws a [ScreenDrawing]'s lines, on the screen and into the saved picture.
 * The shapes are the photo editor's ([PhotoEditRenderer]), so a marker or an
 * arrow looks the same in both.
 */
internal class InkPainter {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
    }
    private val clear = PorterDuffXfermode(PorterDuff.Mode.CLEAR)

    /** Built once a line, and not at every frame. */
    private val shapes = IdentityHashMap<Stroke, Path>()

    /** Draws [lines] at [fit]. An eraser's line takes away what [canvas] holds, so it wants a layer of its own. */
    fun draw(canvas: Canvas, lines: List<Stroke>, fit: CanvasFit) {
        if (lines.isEmpty()) return
        val saved = canvas.save()
        canvas.translate(fit.left, fit.top)
        canvas.scale(fit.scale, fit.scale)
        for (line in lines) one(canvas, line, shapes.getOrPut(line) { shapeOf(line, fit) }, fit)
        canvas.restoreToCount(saved)
    }

    /** Draws the line under the finger, whose shape is new at every frame. */
    fun drawLive(canvas: Canvas, line: Stroke, fit: CanvasFit) {
        val saved = canvas.save()
        canvas.translate(fit.left, fit.top)
        canvas.scale(fit.scale, fit.scale)
        one(canvas, line, shapeOf(line, fit), fit)
        canvas.restoreToCount(saved)
    }

    /** Lets go of the shapes of lines that are not among [lines]. */
    fun keepOnly(lines: List<Stroke>) {
        if (shapes.isEmpty()) return
        val wanted = IdentityHashMap<Stroke, Unit>()
        for (line in lines) wanted[line] = Unit
        shapes.keys.retainAll { wanted.containsKey(it) }
    }

    private fun shapeOf(line: Stroke, fit: CanvasFit): Path {
        val path = PhotoEditRenderer.pathOf(line.points, fit.width, fit.height)
        if (line.brush == BrushKind.ARROW) {
            PhotoEditRenderer.arrowHead(line.points, fit.width, fit.height, widthOf(line, fit))?.let { path.addPath(it) }
        }
        return path
    }

    private fun one(canvas: Canvas, line: Stroke, shape: Path, fit: CanvasFit) {
        val width = widthOf(line, fit)
        paint.xfermode = null
        paint.strokeCap = Paint.Cap.ROUND
        paint.color = line.color
        when (line.brush) {
            BrushKind.MARKER -> {
                paint.strokeWidth = width * PhotoEditRenderer.MARKER_WIDTH
                paint.alpha = PhotoEditRenderer.MARKER_ALPHA
                paint.strokeCap = Paint.Cap.SQUARE
            }
            BrushKind.ERASER -> {
                paint.strokeWidth = width * PhotoEditRenderer.ERASER_WIDTH
                paint.xfermode = clear
            }
            // The photo editor's other brushes are not offered here.
            BrushKind.PEN, BrushKind.ARROW, BrushKind.NEON, BrushKind.BLUR, BrushKind.PIXELATE -> paint.strokeWidth = width
        }
        canvas.drawPath(shape, paint)
    }

    private fun widthOf(line: Stroke, fit: CanvasFit): Float = max(1f, line.width * min(fit.width, fit.height))

    companion object {
        /**
         * [drawing] as a picture of [width] by [height] with nothing behind
         * it, as it is on a screen of that size. Null when it does not fit in
         * memory. The caller recycles it.
         */
        fun picture(drawing: ScreenDrawing, width: Int, height: Int): Bitmap? {
            if (width <= 0 || height <= 0) return null
            val bitmap = try {
                Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            } catch (_: OutOfMemoryError) {
                return null
            }
            InkPainter().draw(Canvas(bitmap), drawing.lines, CanvasFit.of(drawing, width, height))
            return bitmap
        }
    }
}

/**
 * The surface drawn on. The finished lines are kept as a layer, which is
 * drawn once and then only shown, and the line under the finger goes over
 * it, so a long drawing costs no more a frame than a short one. The layer is
 * also what lets the eraser take ink away without a bitmap of the
 * keyboard's own: it clears the layer's pixels, and the app shows through.
 *
 * One finger or the pen draws; a second finger is a resting hand.
 */
@SuppressLint("ViewConstructor")
internal class ScreenDrawingCanvas(context: Context, private val host: Host) : FrameLayout(context) {

    interface Host {
        val brush: BrushKind
        val choice: BrushChoice
        val stylusOnly: Boolean

        /** The drawing as it now is. */
        fun drawingChanged(drawing: ScreenDrawing)

        /** The first touch of a line: whatever is open on the bar is in the way. */
        fun lineStarted()
    }

    private val painter = InkPainter()
    private val settled = Settled(context)
    private val live = Live(context)
    private val minStep = MIN_STEP_DP * resources.displayMetrics.density

    /** What the canvas shows. Setting it redraws; the canvas' own lines come back through [Host.drawingChanged]. */
    var drawing = ScreenDrawing()
        set(value) {
            if (field === value) return
            field = value
            lines = value.lines
            painter.keepOnly(lines)
            settled.invalidate()
        }
    private var lines: List<Stroke> = emptyList()

    /** The frame round the screen that says a touch draws. */
    var framed = true
        set(value) {
            if (field == value) return
            field = value
            live.invalidate()
        }

    private var line: LineInHand? = null
    private var lineBrush = BrushKind.PEN
    private var lineChoice = BrushChoice.defaultOf(BrushKind.PEN)
    private var pointer = MotionEvent.INVALID_POINTER_ID
    private var byStylus = false
    private var lastStylusAt = 0L

    init {
        val fill = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        settled.setLayerType(View.LAYER_TYPE_HARDWARE, null)
        addView(settled, fill)
        addView(live, LayoutParams(fill))
    }

    /** The brush or its colour changed: the frame wears it. */
    fun refresh() = live.invalidate()

    private fun fit(): CanvasFit = CanvasFit.of(drawing, width, height)

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        // A line begun before the screen turned was somewhere else.
        drop()
        settled.invalidate()
    }

    override fun onInterceptTouchEvent(event: MotionEvent): Boolean = true

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> start(event, 0)
            // The pen over a palm that was taken for a finger: the pen it is.
            MotionEvent.ACTION_POINTER_DOWN -> if (!byStylus && isStylus(event, event.actionIndex)) start(event, event.actionIndex)
            MotionEvent.ACTION_MOVE -> follow(event)
            MotionEvent.ACTION_POINTER_UP -> if (event.getPointerId(event.actionIndex) == pointer) finish(event, event.actionIndex)
            MotionEvent.ACTION_UP -> finish(event, event.actionIndex)
            // Android took the touch for a gesture of its own, such as Back from the edge.
            MotionEvent.ACTION_CANCEL -> drop()
        }
        return true
    }

    private fun isStylus(event: MotionEvent, index: Int): Boolean = when (event.getToolType(index)) {
        MotionEvent.TOOL_TYPE_STYLUS, MotionEvent.TOOL_TYPE_ERASER -> true
        else -> false
    }

    private fun start(event: MotionEvent, index: Int) {
        drop()
        val stylus = isStylus(event, index)
        if (!stylus && !fingerDraws(host.stylusOnly, lastStylusAt, event.eventTime)) return
        host.lineStarted()
        val on = drawing.on(width, height)
        if (on !== drawing) {
            drawing = on
            host.drawingChanged(on)
        }
        byStylus = stylus
        if (stylus) lastStylusAt = event.eventTime
        pointer = event.getPointerId(index)
        // The other end of a pen that has one is its eraser.
        lineBrush = if (event.getToolType(index) == MotionEvent.TOOL_TYPE_ERASER) BrushKind.ERASER else host.brush
        lineChoice = host.choice
        line = LineInHand(fit(), minStep).apply { add(event.getX(index), event.getY(index)) }
        redraw()
    }

    private fun follow(event: MotionEvent) {
        val line = line ?: return
        val index = event.findPointerIndex(pointer).takeIf { it >= 0 } ?: return
        if (byStylus) lastStylusAt = event.eventTime
        var moved = false
        // Every place the finger was since the last frame, or a fast line has corners.
        for (h in 0 until event.historySize) {
            moved = line.add(event.getHistoricalX(index, h), event.getHistoricalY(index, h)) || moved
        }
        moved = line.add(event.getX(index), event.getY(index)) || moved
        if (moved) redraw()
    }

    private fun finish(event: MotionEvent, index: Int) {
        val line = line ?: return
        line.add(event.getX(index), event.getY(index))
        if (byStylus) lastStylusAt = event.eventTime
        val next = drawing.drawn(strokeOf(line))
        drop()
        if (next === drawing) return
        drawing = next
        host.drawingChanged(next)
    }

    private fun drop() {
        if (line == null) return
        redraw()
        line = null
        pointer = MotionEvent.INVALID_POINTER_ID
        byStylus = false
    }

    private fun redraw() {
        if (lineBrush == BrushKind.ERASER) settled.invalidate() else live.invalidate()
    }

    private fun strokeOf(line: LineInHand) =
        Stroke(brush = lineBrush, color = lineChoice.color, width = lineChoice.size, points = line.points.toList())

    /** The line under the finger when it belongs to this view: the eraser's works on the finished lines themselves. */
    private fun liveLine(eraser: Boolean): Stroke? =
        line?.takeIf { (lineBrush == BrushKind.ERASER) == eraser }?.let(::strokeOf)

    private inner class Settled(context: Context) : View(context) {
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val fit = fit()
            painter.draw(canvas, lines, fit)
            liveLine(eraser = true)?.let { painter.drawLive(canvas, it, fit) }
        }
    }

    private inner class Live(context: Context) : View(context) {
        private val frame = Paint().apply { style = Paint.Style.STROKE }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            liveLine(eraser = false)?.let { painter.drawLive(canvas, it, fit()) }
            if (!framed) return
            // Half of the line falls outside the screen.
            val thick = 2 * FRAME_DP * resources.displayMetrics.density
            frame.strokeWidth = thick
            frame.color = host.choice.color
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), frame)
        }
    }

    private companion object {
        /** Points nearer than this add nothing to see. */
        const val MIN_STEP_DP = 0.8f
        const val FRAME_DP = 2.5f
    }
}
