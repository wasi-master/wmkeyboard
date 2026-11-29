package com.wasimaster.wmkeyboard.core.prediction

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LargeNextWordsTest {

    private val answer = LargeNextWords(listOf("I", "was", "Wondering"), listOf("if", "what", "how"))

    @Test
    fun theSentenceItWasAskedAboutGetsTheWords() {
        assertEquals(listOf("if", "what", "how"), answer.after(listOf("I", "was", "Wondering"), "wondering"))
    }

    @Test
    fun aSentenceThatMovedOnGetsNone() {
        assertTrue(answer.after(listOf("I", "was", "Wondering", "if"), "if").isEmpty())
        assertTrue(answer.after(listOf("I", "was"), "was").isEmpty())
        assertTrue(answer.after(emptyList(), "wondering").isEmpty())
    }

    @Test
    fun anotherPreviousWordGetsNone() {
        assertTrue(answer.after(listOf("I", "was", "Wondering"), "thinking").isEmpty())
    }

    @Test
    fun noSentenceHasNoWords() {
        assertTrue(LargeNextWords(emptyList(), listOf("the")).after(emptyList(), "the").isEmpty())
    }
}
