package com.wasimaster.wmkeyboard.ime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What a letter-deleting swipe took, and when it may go back (#1822). */
class LetterCutsTest {

    @Test
    fun `cuts go back newest first`() {
        val cuts = LetterCuts()
        cuts.push(null, text = "o", before = "hell")
        cuts.push(null, text = "l", before = "hel")
        assertEquals("l", cuts.take(null, "hel"))
        assertEquals("o", cuts.take(null, "hell"))
        assertNull(cuts.take(null, "hello"))
    }

    @Test
    fun `nothing goes back once the text has changed, or into another box`() {
        val cuts = LetterCuts()
        cuts.push(null, text = "o", before = "hell")
        assertNull(cuts.take(null, "help"))
        assertTrue(cuts.isEmpty)
        cuts.push("CALC", text = "2", before = "1+")
        assertNull(cuts.take(null, "1+"))
        assertTrue(cuts.isEmpty)
    }

    @Test
    fun `only the end of a long text is compared`() {
        val long = "word ".repeat(100)
        val cuts = LetterCuts()
        cuts.push(null, text = "x", before = long)
        assertEquals("x", cuts.take(null, long.takeLast(200)))
    }
}
