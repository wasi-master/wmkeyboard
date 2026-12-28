package com.wasimaster.wmkeyboard.app

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.wasimaster.wmkeyboard.core.notes.rich.NoteDraft
import com.wasimaster.wmkeyboard.core.notes.rich.NoteMarkup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** The app's note editor between its fields and its toolbar: undo, and the read it keeps. */
class NoteRichControllerTest {

    @Test
    fun `undo and redo walk the bodies back and on`() {
        val controller = NoteRichController()
        val bodies = listOf("", "a", "a **b**", "**b**", "**b**\n- c \uD83D\uDE00", "x")
        for (body in bodies.dropLast(1)) controller.record(body, force = true)
        var body = bodies.last()
        for (expected in bodies.dropLast(1).asReversed()) {
            assertTrue(controller.canUndo)
            body = controller.undo(body)!!
            assertEquals(expected, body)
        }
        assertFalse(controller.canUndo)
        assertNull(controller.undo(body))
        for (expected in bodies.drop(1)) {
            assertTrue(controller.canRedo)
            body = controller.redo(body)!!
            assertEquals(expected, body)
        }
        assertFalse(controller.canRedo)
        controller.undo(body)
        controller.record("y", force = true)
        assertNull(controller.redo("y"))
    }

    @Test
    fun `history keeps its newest two hundred steps`() {
        val controller = NoteRichController()
        for (i in 0 until 230) controller.record("note $i", force = true)
        var body = "note 230"
        var steps = 0
        while (true) {
            body = controller.undo(body) ?: break
            steps++
        }
        assertEquals(200, steps)
        assertEquals("note 30", body)
    }

    @Test
    fun `the read kept is the body's own, whatever was asked in between`() {
        val controller = NoteRichController()
        val pictures = "one **two**\n![a](b.png)\nthree"
        val plain = "one **two**"
        for (body in listOf(pictures, plain, pictures, "", plain)) {
            assertEquals(noteSegments(body), controller.segments(body))
            assertEquals(NoteMarkup.read("three").lines, controller.read("three").lines)
            assertEquals(NoteMarkup.read(body).marks, controller.read(body).marks)
        }
        assertSame(controller.read(plain), controller.read(plain))
    }

    @Test
    fun `the toolbar sees the caret of the field it is over after each letter`() {
        val controller = NoteRichController()
        controller.focused = 0
        val before = TextFieldValue("ab", TextRange(1))
        controller.values[0] = before
        assertEquals(NoteDraft("ab", 1, 1), controller.focusedDraft("ab"))
        val after = controller.settle(before, TextFieldValue("axb", TextRange(2)))
        controller.values[0] = after
        assertEquals(NoteDraft("axb", 2, 2), controller.focusedDraft("axb"))
    }

    @Test
    fun `words are the runs between white space`() {
        assertEquals(0, countWords(""))
        assertEquals(0, countWords(" \n\t "))
        assertEquals(1, countWords("one"))
        assertEquals(4, countWords("  one, two\n\nthree\u00A0\uD83D\uDE00 "))
    }
}
