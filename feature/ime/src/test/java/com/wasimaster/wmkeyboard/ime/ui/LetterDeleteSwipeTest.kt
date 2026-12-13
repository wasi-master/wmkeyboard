package com.wasimaster.wmkeyboard.ime.ui

import com.wasimaster.wmkeyboard.core.layout.SwipeDirection
import com.wasimaster.wmkeyboard.core.settings.GestureSettings
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.core.settings.OneFingerDelete
import com.wasimaster.wmkeyboard.core.settings.TextEditingSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** #1822: a swipe left across the letters deletes as it goes, and right puts it back. One dp is one px. */
class LetterDeleteSwipeTest {

    /** A field holding one word, whose deleted letters can be put back. */
    private class Field(var text: String) {
        val cut = ArrayDeque<Char>()
        var feedback = 0
        var words = 0
        val calls = DeleteSwipeCallbacks(
            onLetterDelete = { byWord ->
                if (byWord) words++
                if (text.isEmpty()) {
                    false
                } else {
                    cut.addLast(text.last())
                    text = text.dropLast(1)
                    true
                }
            },
            onLetterRestore = {
                cut.removeLastOrNull()?.let { text += it } != null
            },
        )
    }

    private fun swipe(field: Field, unit: OneFingerDelete = OneFingerDelete.LETTERS) = LetterDeleteSwipe().apply {
        settings = KeyboardSettings(
            gesture = GestureSettings(oneFingerDelete = unit),
            textEditing = TextEditingSettings(backspaceCharStepDp = 20, backspaceWordStepDp = 72),
        )
        calls = field.calls
        feedback = { field.feedback++ }
    }

    @Test
    fun `left deletes a letter a step and right puts it back in the same stroke`() {
        val field = Field("hello")
        val swipe = swipe(field)
        swipe.begin(SwipeDirection.LEFT, x = 200f, dpPx = 1f)
        assertTrue(swipe.active)
        assertEquals("hell", field.text)
        swipe.move(181f)
        assertEquals("hell", field.text)
        swipe.move(160f)
        assertEquals("he", field.text)
        swipe.move(180f)
        assertEquals("hel", field.text)
        swipe.move(240f)
        assertEquals("hello", field.text)
    }

    @Test
    fun `a later swipe right goes on putting text back`() {
        val field = Field("hello")
        val swipe = swipe(field)
        swipe.begin(SwipeDirection.LEFT, x = 200f, dpPx = 1f)
        swipe.move(140f)
        assertEquals("h", field.text)
        swipe.reset()
        swipe.begin(SwipeDirection.RIGHT, x = 100f, dpPx = 1f)
        swipe.move(120f)
        assertEquals("hel", field.text)
    }

    @Test
    fun `at the start of the text it stops buzzing and turns round at once`() {
        val field = Field("ab")
        val swipe = swipe(field)
        swipe.begin(SwipeDirection.LEFT, x = 300f, dpPx = 1f)
        swipe.move(100f)
        assertEquals("", field.text)
        assertEquals(2, field.feedback)
        swipe.move(120f)
        assertEquals("a", field.text)
    }

    @Test
    fun `words take the Backspace swipe's word distance`() {
        val field = Field("abcdef")
        val swipe = swipe(field, OneFingerDelete.WORDS)
        swipe.begin(SwipeDirection.LEFT, x = 300f, dpPx = 1f)
        assertEquals(1, field.words)
        swipe.move(250f)
        assertEquals(1, field.words)
        swipe.move(243f)
        assertEquals(2, field.words)
    }

    @Test
    fun `up, down and the setting off leave the swipe to its action`() {
        val field = Field("hello")
        swipe(field).run {
            begin(SwipeDirection.UP, x = 0f, dpPx = 1f)
            assertFalse(active)
        }
        swipe(field, OneFingerDelete.OFF).run {
            begin(SwipeDirection.LEFT, x = 0f, dpPx = 1f)
            move(-200f)
            assertFalse(active)
        }
        assertEquals("hello", field.text)
    }
}
