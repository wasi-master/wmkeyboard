package com.wasimaster.wmkeyboard.core.notes.rich

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NoteFoldTest {

    private val source = "# One\na\nb\n# Two\nc"

    private fun fold(text: String, vararg hidden: Int) = NoteFold.of(text) { it in hidden }

    @Test fun nothingFoldedIsTheSameText() {
        val fold = fold(source)
        assertEquals(source, fold.text)
        assertFalse(fold.any)
        for (k in 0..source.length) {
            assertEquals(k, fold.shown(k))
            assertEquals(k, fold.source(k))
        }
    }

    @Test fun foldedLinesAreLeftOut() {
        assertEquals("# One\n# Two\nc", fold(source, 1, 2).text)
        assertEquals(listOf(0, 3, 4), fold(source, 1, 2).lines)
        assertEquals("# One\n# Two", fold(source, 1, 2, 4).text)
        assertEquals("b\n# Two\nc", fold(source, 0, 1).text)
        assertEquals("\nx", fold("\na\nx", 1).text)
        assertTrue(fold(source, 0, 1, 2, 3, 4).all)
    }

    @Test fun offsetsGoToTheEndOfTheHeadingAndBack() {
        val fold = fold(source, 1, 2)
        val headingEnd = "# One".length
        val two = source.indexOf("# Two")
        // Everything folded is shown at the heading's end, and that is the heading's own offset.
        for (k in headingEnd until two) assertEquals(headingEnd, fold.shown(k))
        assertEquals(headingEnd, fold.source(headingEnd))
        assertEquals(headingEnd + 1, fold.shown(two))
        assertEquals(two, fold.source(headingEnd + 1))
        assertEquals(source.length, fold.source(fold.text.length))
        assertFalse(fold.hides(headingEnd))
        assertTrue(fold.hides(headingEnd + 1))
        assertTrue(fold.hides(two - 1))
        assertFalse(fold.hides(two))
    }

    @Test fun everyShownOffsetComesBack() {
        for (hidden in listOf(intArrayOf(1, 2), intArrayOf(0, 1), intArrayOf(1, 4), intArrayOf(0, 2, 4))) {
            val fold = fold(source, *hidden)
            for (k in 0..fold.text.length) {
                assertEquals(k, fold.shown(fold.source(k)))
                assertFalse(fold.hides(fold.source(k)))
            }
        }
    }
}
