package com.wasimaster.wmkeyboard.ime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GlideStrokeUiTest {

    private fun preview(wordStart: Long) =
        GlideStrokeUi(glideWord = "form", glideChoices = listOf("form", "from"), glideWordStart = wordStart)

    @Test
    fun `a late preview of the word before is not this word's`() {
        // The first word began at 1000; the spacebar was crossed at 1400.
        val late = preview(wordStart = 1000)
        assertTrue(late.isOfWordSince(1000))
        assertFalse(late.isOfWordSince(1400))
        assertTrue(preview(wordStart = 1408).isOfWordSince(1400))
    }

    @Test
    fun `a word that starts with the touch is its own`() {
        assertTrue(preview(wordStart = 1000).isOfWordSince(1000))
        assertFalse("nothing has been read yet", GlideStrokeUi().isOfWordSince(1000))
    }

    @Test
    fun `another preview that reads the same is equal to the last`() {
        assertEquals(preview(1000), preview(1000))
    }
}
