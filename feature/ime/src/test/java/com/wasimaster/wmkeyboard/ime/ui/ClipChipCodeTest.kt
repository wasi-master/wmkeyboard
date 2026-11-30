package com.wasimaster.wmkeyboard.ime.ui

import com.wasimaster.wmkeyboard.core.clipboard.ClipItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The code the paste chip offers (#1588): found as it was, and only ever shown on its own clip. */
class ClipChipCodeTest {

    private fun clip(text: String, id: Long = 1) = ClipItem(id = id, text = text, timestamp = 0)

    @Test
    fun `a code in a message is offered, and text with no code offers nothing`() {
        assertEquals("483920", ClipChipCode.find(clip("483920 is your verification code."))?.value)
        assertNull(ClipChipCode.find(clip("See you at six")))
        assertNull(ClipChipCode.find(clip(" code ")))
    }

    @Test
    fun `a code at the end of a very long clip is still found`() {
        val long = "Some words to read.\n".repeat(1_000) + "Your verification code is 483920."
        assertEquals("483920", ClipChipCode.find(clip(long))?.value)
    }

    @Test
    fun `an answer is only for the clip it was found in`() {
        val first = clip("483920 is your verification code.")
        val found = ClipChipCode(first.id, first.text, ClipChipCode.find(first))
        assertEquals("483920", found.codeFor(first)?.value)
        // Copied again: another object, the same clip.
        assertEquals("483920", found.codeFor(first.copy(timestamp = 5))?.value)
        assertNull(found.codeFor(clip(first.text, id = 2)))
        // The same clip, edited since.
        assertNull(found.codeFor(first.copy(text = "nothing")))
        assertNull(found.codeFor(null))
    }
}
