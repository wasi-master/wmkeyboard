package com.wasimaster.wmkeyboard.ime.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The text the voice panel lays out under its microphone (#1611). */
class VoiceHeardTextTest {

    @Test
    fun `a short dictation is left whole`() {
        assertEquals("", voiceRecentWords(""))
        assertEquals("one two three", voiceRecentWords("one two three"))
        val twoSteps = "ab ".repeat(6) + "c"
        assertEquals(19, twoSteps.length)
        assertEquals(twoSteps, voiceRecentWords(twoSteps, step = 10))
    }

    @Test
    fun `a long one keeps its end, from the start of a word`() {
        val text = (1..400).joinToString(" ") { "word$it" }
        val shown = voiceRecentWords(text)
        assertTrue(text.endsWith(shown))
        assertTrue(shown.startsWith("word"))
        assertTrue("${shown.length}", shown.length in 300..800)
    }

    @Test
    fun `the start stays put while words are added`() {
        val words = (1..500).map { "word$it" }
        var starts = 0
        var last = ""
        var text = ""
        for (word in words) {
            text = if (text.isEmpty()) word else "$text $word"
            val start = voiceRecentWords(text).substringBefore(' ')
            if (start != last) starts++
            last = start
        }
        assertTrue("$starts starts over ${text.length} characters", starts <= text.length / 400)
    }

    @Test
    fun `a script with no spaces is cut where it falls`() {
        val text = "字".repeat(1000)
        assertEquals(600, voiceRecentWords(text).length)
    }
}
