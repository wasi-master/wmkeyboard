package com.wasimaster.wmkeyboard.ime.floating

import com.wasimaster.wmkeyboard.core.media.gallery.edit.BrushKind
import com.wasimaster.wmkeyboard.core.media.gallery.edit.NPoint
import com.wasimaster.wmkeyboard.core.media.gallery.edit.Stroke
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** The drawing over the screen (#1954), without a screen. */
class ScreenDrawingTest {

    private fun line(brush: BrushKind = BrushKind.PEN, at: Float = 0.5f) =
        Stroke(brush, color = 0, width = 0.01f, points = listOf(NPoint(at, at)))

    @Test
    fun `undo and redo go one line at a time`() {
        val drawing = ScreenDrawing().drawn(line(at = 0.1f)).drawn(line(at = 0.2f))
        val undone = drawing.undo()
        assertEquals(listOf(line(at = 0.1f)), undone.lines)
        assertTrue(undone.canRedo)
        assertEquals(drawing, undone.redo())
        assertSame(drawing, drawing.redo())
        assertFalse(undone.undo().canUndo)
    }

    @Test
    fun `a new line ends what could be redone`() {
        val drawing = ScreenDrawing().drawn(line(at = 0.1f)).undo().drawn(line(at = 0.2f))
        assertFalse(drawing.canRedo)
        assertEquals(listOf(line(at = 0.2f)), drawing.lines)
    }

    @Test
    fun `undo brings back a cleared drawing`() {
        val drawing = ScreenDrawing().drawn(line(at = 0.1f)).drawn(line(at = 0.2f))
        val cleared = drawing.wiped()
        assertTrue(cleared.lines.isEmpty())
        assertFalse(cleared.hasInk)
        assertEquals(drawing.lines, cleared.undo().lines)
    }

    @Test
    fun `clearing an empty screen is not a step`() {
        val empty = ScreenDrawing()
        assertSame(empty, empty.wiped())
        val cleared = empty.drawn(line()).wiped()
        assertSame(cleared, cleared.wiped())
    }

    @Test
    fun `a second clear lets the lines before the first one go`() {
        val drawing = ScreenDrawing().drawn(line(at = 0.1f)).wiped().drawn(line(at = 0.2f)).wiped()
        assertEquals(listOf(DrawingStep.Line(line(at = 0.2f)), DrawingStep.Wipe), drawing.steps)
    }

    @Test
    fun `the eraser needs something to rub out`() {
        val empty = ScreenDrawing()
        assertSame(empty, empty.drawn(line(BrushKind.ERASER)))
        val cleared = empty.drawn(line()).wiped()
        assertSame(cleared, cleared.drawn(line(BrushKind.ERASER)))
        assertEquals(2, empty.drawn(line()).drawn(line(BrushKind.ERASER)).lines.size)
    }

    @Test
    fun `a drawing keeps the canvas it was begun on`() {
        val empty = ScreenDrawing().on(1080, 2400)
        assertEquals(1080 to 2400, empty.width to empty.height)
        // Turned before anything was drawn: the new shape it is.
        assertEquals(2400 to 1080, empty.on(2400, 1080).let { it.width to it.height })
        val drawn = empty.drawn(line())
        assertSame(drawn, drawn.on(2400, 1080))
        // Undone to nothing, Redo still wants the old one.
        assertEquals(1080, drawn.undo().on(2400, 1080).width)
    }

    @Test
    fun `on its own canvas a point is where it was drawn`() {
        val fit = CanvasFit.of(ScreenDrawing(1000, 2000), 1000, 2000)
        assertEquals(1f, fit.scale, 0f)
        assertEquals(NPoint(0.25f, 0.5f), fit.pointAt(250f, 1000f))
    }

    @Test
    fun `turned, the whole drawing fits in the middle`() {
        val fit = CanvasFit.of(ScreenDrawing(1000, 2000), 2000, 1000)
        assertEquals(0.5f, fit.scale, 0f)
        assertEquals(750f, fit.left, 0f)
        assertEquals(0f, fit.top, 0f)
        assertEquals(NPoint(0f, 0f), fit.pointAt(750f, 0f))
        assertEquals(NPoint(1f, 1f), fit.pointAt(1250f, 1000f))
    }

    @Test
    fun `points too close together are left out`() {
        val hand = LineInHand(CanvasFit.of(ScreenDrawing(100, 100), 100, 100), minStepPx = 2f)
        assertTrue(hand.add(10f, 10f))
        assertFalse(hand.add(11f, 10f))
        assertTrue(hand.add(12f, 10f))
        assertEquals(2, hand.points.size)
    }

    @Test
    fun `a finger waits for the pen's hand to leave`() {
        assertTrue(fingerDraws(stylusOnly = false, lastStylusAt = 0L, now = 5L))
        assertFalse(fingerDraws(stylusOnly = false, lastStylusAt = 1_000L, now = 1_000L + PALM_REST_MS - 1))
        assertTrue(fingerDraws(stylusOnly = false, lastStylusAt = 1_000L, now = 1_000L + PALM_REST_MS))
        assertFalse(fingerDraws(stylusOnly = true, lastStylusAt = 0L, now = 5L))
    }

    @Test
    fun `every brush on the bar starts with a width the slider has`() {
        for (brush in BrushChoice.BRUSHES) {
            val size = BrushChoice.defaultOf(brush).size
            assertTrue("$brush", size in BrushChoice.MIN_SIZE..BrushChoice.MAX_SIZE)
        }
    }
}
