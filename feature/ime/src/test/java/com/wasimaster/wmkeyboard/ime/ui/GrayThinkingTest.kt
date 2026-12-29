package com.wasimaster.wmkeyboard.ime.ui

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** A reasoning model's result with Show thinking on: the reasoning dimmed, the answer after it, no tags. */
class GrayThinkingTest {

    private val gray = Color.Gray

    /** The dimmed part of [text] as drawn, or null when nothing is dimmed. */
    private fun dimmed(text: String): String? {
        val drawn = grayThinking(text, gray)
        val span = drawn.spanStyles.singleOrNull() ?: return null
        assertEquals(gray, span.item.color)
        return drawn.text.substring(span.start, span.end)
    }

    @Test
    fun `the reasoning is dimmed and the answer follows it, with no tags`() {
        val text = "<think>\nShort or long?\n</think>\n\nShort."
        assertEquals("Short or long?\n\nShort.", grayThinking(text, gray).text)
        assertEquals("Short or long?", dimmed(text))
    }

    @Test
    fun `reasoning still being written is dimmed to the end`() {
        assertEquals("Short or", grayThinking("<think>\nShort or", gray).text)
        assertEquals("Short or", dimmed("<think>\nShort or"))
    }

    @Test
    fun `a close tag whose opener stayed in the prompt dims what is before it`() {
        val text = "Short or long?</think>Short."
        assertEquals("Short or long?\n\nShort.", grayThinking(text, gray).text)
        assertEquals("Short or long?", dimmed(text))
    }

    @Test
    fun `an answer without reasoning is drawn as it is`() {
        val drawn = grayThinking("Just the answer.", gray)
        assertEquals("Just the answer.", drawn.text)
        assertTrue(drawn.spanStyles.isEmpty())
        assertEquals("Answer.", grayThinking("<think>\n\n</think>\n\nAnswer.", gray).text)
    }
}
