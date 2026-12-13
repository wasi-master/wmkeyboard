package com.wasimaster.wmkeyboard.core.vocab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** A long text cut into what a speech engine takes at once (#1793). */
class SpeechPartsTest {

    @Test
    fun `a short text stays whole`() {
        assertEquals(listOf("It weighs 3.14 kg."), speechParts(" It weighs 3.14 kg. ", 100))
    }

    @Test
    fun `a long one is cut after a sentence and loses no word`() {
        val text = (1..200).joinToString(" ") { "Sentence number $it is here." }
        val parts = speechParts(text, 300)
        assertTrue(parts.all { it.length <= 300 })
        assertTrue(parts.all { it.endsWith("here.") })
        assertEquals(text, parts.joinToString(" "))
    }

    @Test
    fun `with nowhere to cut it is cut at the limit`() {
        assertEquals(listOf("aaaa", "aaaa", "aa"), speechParts("a".repeat(10), 4))
    }
}
