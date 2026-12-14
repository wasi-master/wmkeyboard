package com.wasimaster.wmkeyboard.ime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Only known words: what an unfinished two-thumb word goes in as ([wholeWordFor]). */
class WholeWordTest {

    private val known = setOf("some", "something", "son", "s", "car")

    private fun whole(shown: String, vararg offered: String) =
        wholeWordFor(shown, offered.toList()) { it.lowercase() in known }

    @Test
    fun `the start of a word goes in as the word it leads to`() {
        assertEquals("something", whole("som", "som", "son", "something"))
        assertEquals("Some", whole("som", "Some"))
    }

    @Test
    fun `a word stays as it is, and letters that start none take the nearest one`() {
        assertEquals("car", whole("car", "some"))
        assertEquals("son", whole("spn", "sp n", "spn", "son"))
        // Every list holds the single letters.
        assertEquals("some", whole("s", "s", "some"))
    }

    @Test
    fun `nothing that is a word leaves it to the letters`() {
        assertNull(whole("xqz", "xqz", "🙂", "a@b.c"))
        assertNull(whole("xqz"))
    }
}
