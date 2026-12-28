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

    @Test
    fun `a read between two words serves the next one from its first letter`() {
        val word = StringBuilder()
        val asked = 20 + SmartTextAhead.SLACK
        ahead.keep(word, 1, before.length, "", read(before, asked), asked)
        // Nothing typed yet: the field is asked, whatever was kept.
        assertNull(ahead.textFor(word, 1, before.length, "", 20))
        for (shown in listOf("n", "no", "noon")) {
            assertEquals(read(before + shown, 20), ahead.textFor(word, 1, before.length + shown.length, shown, 20))
        }
        // Not for a word begun somewhere else, or one with a buffer of its own.
        assertNull(ahead.textFor(word, 1, before.length + 4, "n", 20))
        assertNull(ahead.textFor(StringBuilder("n"), 1, before.length + 1, "n", 20))
        ahead.drop()
        assertNull(ahead.textFor(word, 1, before.length + 1, "n", 20))
    }

    @Test
    fun `an empty answer counts only at the start of the field`() {
        val word = StringBuilder()
        ahead.keep(word, 1, before.length, "", "", 100)
        assertNull(ahead.textFor(word, 1, before.length + 1, "n", 48))
        ahead.keep(word, 1, 0, "", "", 100)
        assertEquals("n", ahead.textFor(word, 1, 1, "n", 48))
        // Nor one read with text selected or the caret unknown.
        ahead.keep(word, 1, -1, "", before, 100)
        assertNull(ahead.textFor(word, 1, 0, "n", 48))
    }

    @Test
    fun `a word whose shown text changes under one buffer is followed`() {
        // Avro: the keys only grow, the reading may get shorter.
        val word = StringBuilder("k")
        ahead.keep(word, 1, before.length + 1, "ক", before + "ক", 100)
        for (shown in listOf("খ", "খো", "খ্রি", "খ")) {
            word.append("h")
            assertEquals(before + shown, ahead.textFor(word, 1, before.length + shown.length, shown, 48))
        }
        // The echo of the longer reading is still the last caret known.
        assertNull(ahead.textFor(word, 1, before.length + 4, "খ", 48))
    }

    @Test
    fun `nothing is kept where the field may show something else`() {
        val word = StringBuilder("no")
        ahead.keep(word, 1, before.length + 2, null, before + "no", 100)
        assertNull(ahead.textFor(word, 1, before.length + 2, "no", 48))
    }
}
