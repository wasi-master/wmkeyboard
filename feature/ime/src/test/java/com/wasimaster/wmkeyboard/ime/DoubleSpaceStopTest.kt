package com.wasimaster.wmkeyboard.ime

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** #1559, #1704: a double space after a sentence that already has its mark adds no second stop. */
class DoubleSpaceStopTest {

    @Test
    fun `a word with its full stop already ends the sentence`() {
        assertTrue(endsWithSentenceMark("test."))
        assertTrue(endsWithSentenceMark("Why?"))
        assertTrue(endsWithSentenceMark("wait…"))
        assertTrue(endsWithSentenceMark("আমি।"))
        assertTrue(endsWithSentenceMark("کیا؟"))
    }

    @Test
    fun `closing quotes and brackets after the mark are looked past`() {
        assertTrue(endsWithSentenceMark("he said “Go!”"))
        assertTrue(endsWithSentenceMark("(see above.)"))
    }

    @Test
    fun `a bare word or a comma is not a sentence mark`() {
        assertFalse(endsWithSentenceMark("test"))
        assertFalse(endsWithSentenceMark("test,"))
        assertFalse(endsWithSentenceMark("“quoted”"))
        assertFalse(endsWithSentenceMark(""))
    }

    @Test
    fun `single quotes and full-width closers are looked past too`() {
        assertTrue(endsWithSentenceMark("she said 'Go!'"))
        assertTrue(endsWithSentenceMark("‘Stop.’"))
        assertTrue(endsWithSentenceMark("「行こう。」"))
        assertTrue(endsWithSentenceMark("（以上。）"))
    }

    @Test
    fun `a clause mark gets no stop from a double space`() {
        assertTrue(doubleSpaceFindsMark("test,"))
        assertTrue(doubleSpaceFindsMark("as follows:"))
        assertTrue(doubleSpaceFindsMark("first;"))
        assertTrue(doubleSpaceFindsMark("(see above,)"))
        assertTrue(doubleSpaceFindsMark("test."))
    }

    @Test
    fun `a word still gets its stop`() {
        assertFalse(doubleSpaceFindsMark("test"))
        assertFalse(doubleSpaceFindsMark("the dogs'"))
        assertFalse(doubleSpaceFindsMark("“quoted”"))
        assertFalse(doubleSpaceFindsMark("5"))
        assertFalse(doubleSpaceFindsMark(""))
    }
}
