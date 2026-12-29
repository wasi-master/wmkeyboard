package com.wasimaster.wmkeyboard.ime.ui

import com.wasimaster.wmkeyboard.core.settings.AiSettings
import com.wasimaster.wmkeyboard.core.settings.AiSuggestDisplay
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.ime.KeyboardUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The strip draws the AI chip and holds the row for it by this one answer. */
class AiStripChipTest {

    private fun state(text: String?, inline: Boolean, display: AiSuggestDisplay) = KeyboardUiState(
        settings = KeyboardSettings(ai = AiSettings(stripSuggestDisplay = display)),
        aiSuggest = text,
        aiSuggestInline = inline,
    )

    @Test
    fun `a continuation is a chip, without its leading space`() {
        for (display in AiSuggestDisplay.entries) {
            assertEquals(display.name, "ten minutes", aiStripChip(state(" ten minutes", inline = false, display = display)))
        }
    }

    @Test
    fun `drawn faded in the field it is a chip only where both are asked for`() {
        assertNull(aiStripChip(state("ten minutes", inline = true, display = AiSuggestDisplay.INLINE)))
        assertEquals("ten minutes", aiStripChip(state("ten minutes", inline = true, display = AiSuggestDisplay.BOTH)))
    }

    @Test
    fun `nothing offered holds nothing`() {
        assertNull(aiStripChip(state(null, inline = false, display = AiSuggestDisplay.STRIP)))
        assertNull(aiStripChip(state("  ", inline = false, display = AiSuggestDisplay.STRIP)))
    }
}
