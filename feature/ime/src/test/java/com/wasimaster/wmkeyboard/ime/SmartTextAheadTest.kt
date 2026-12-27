package com.wasimaster.wmkeyboard.ime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** [SmartTextAhead] against a field it is told about once a word. */
class SmartTextAheadTest {

    private val ahead = SmartTextAhead()
    private val before = "we could meet near the station at "

    private fun read(text: String, asked: Int) = text.takeLast(asked)

    @Test
    fun `the letters after the first need no read, and give what one would`() {
        val word = StringBuilder("n")
        val asked = 20 + SmartTextAhead.SLACK
        ahead.keep(word, 1, before.length + 1, "n", read(before + "n", asked), asked)
        for (shown in listOf("no", "noo", "noon", "noo", "no", "n")) {
            assertEquals(read(before + shown, 20), ahead.textFor(word, 1, before.length + shown.length, shown, 20))
        }
    }

    @Test
    fun `a caret, a word or a field that is not the one read asks again`() {
        val word = StringBuilder("no")
        ahead.keep(word, 1, before.length + 2, "no", before + "no", 100)
        val caret = before.length + 3
        assertEquals(before + "noo", ahead.textFor(word, 1, caret, "noo", 48))
        // The echo is late, the app put text in front, or there is a selection.
        assertNull(ahead.textFor(word, 1, caret - 1, "noo", 48))
        assertNull(ahead.textFor(word, 1, caret + 4, "noo", 48))
        assertNull(ahead.textFor(word, 1, -1, "noo", 48))
        assertNull(ahead.textFor(StringBuilder("noo"), 1, caret, "noo", 48))
        assertNull(ahead.textFor(word, 2, caret, "noo", 48))
        // The field may show something else than the buffer.
        assertNull(ahead.textFor(word, 1, caret, "", 48))
        ahead.drop()
        assertNull(ahead.textFor(word, 1, caret, "noo", 48))
    }

    @Test
    fun `a longer lookbehind than was read asks again, unless the field began there`() {
        val word = StringBuilder("no")
        ahead.keep(word, 1, 500, "no", read("x".repeat(80) + "no", 52), 52)
        assertEquals("x".repeat(18) + "no", ahead.textFor(word, 1, 500, "no", 20))
        assertNull(ahead.textFor(word, 1, 500, "no", 160))
        ahead.keep(word, 1, 4, "no", "a no", 52)
        assertEquals("a no", ahead.textFor(word, 1, 4, "no", 160))
    }

    @Test
    fun `a field that shows the word its own way is never gone on from`() {
        val word = StringBuilder("no")
        ahead.keep(word, 1, before.length + 2, "no", before + "NO", 100)
        assertNull(ahead.textFor(word, 1, before.length + 2, "no", 48))
        // Nor is an answer that never came.
        ahead.keep(word, 1, before.length + 2, "no", "", 100)
        assertNull(ahead.textFor(word, 1, before.length + 2, "no", 48))
    }
}
