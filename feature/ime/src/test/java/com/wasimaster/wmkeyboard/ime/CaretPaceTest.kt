package com.wasimaster.wmkeyboard.ime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Letter and line sizes read off a field's caret reports (#1955). */
class CaretPaceTest {

    @Test
    fun `nothing is known outside a drag or before a report`() {
        val pace = CaretPace()
        pace.onCaret(3, 100f, 0f, 50f)
        assertEquals(0f, pace.charPx, 0f)
        pace.start()
        assertEquals(0f, pace.linePx, 0f)
        pace.onCaret(3, 100f, 0f, 50f)
        assertEquals(50f, pace.linePx, 0f)
        assertEquals(21f, pace.charPx, 0.01f)
        pace.stop()
        assertEquals(0f, pace.charPx, 0f)
    }

    @Test
    fun `steps along a line settle on its letters' width`() {
        val pace = CaretPace().apply { start() }
        for (i in 0..20) pace.onCaret(i, i * 30f, 0f, 50f)
        assertEquals(30f, pace.charPx, 0.1f)
        // Several characters in one report count as that many.
        pace.onCaret(24, 24 * 30f, 0f, 50f)
        assertEquals(30f, pace.charPx, 0.1f)
        // A jump to the end of a long line is not a letter.
        pace.onCaret(25, 2000f, 0f, 50f)
        assertEquals(30f, pace.charPx, 0.1f)
    }

    @Test
    fun `a line down measures the gap between lines`() {
        val pace = CaretPace().apply { start() }
        pace.onCaret(5, 100f, 0f, 50f)
        pace.onCaret(40, 100f, 60f, 110f)
        assertEquals(60f, pace.linePx, 0f)
        val letters = pace.charPx
        pace.onCaret(110, 100f, 180f, 230f)
        assertEquals(60f, pace.linePx, 0f)
        assertEquals(letters, pace.charPx, 0f)
    }

    @Test
    fun `another text size starts over`() {
        val pace = CaretPace().apply { start() }
        for (i in 0..10) pace.onCaret(i, i * 30f, 0f, 50f)
        pace.start()
        pace.onCaret(0, 0f, 0f, 150f)
        assertEquals(150f, pace.linePx, 0f)
        assertTrue(pace.charPx > 50f)
    }
}
