package com.wasimaster.wmkeyboard.ime.ui

import com.wasimaster.wmkeyboard.ime.AllUpCountdown
import com.wasimaster.wmkeyboard.ime.GlideStrokeUi
import com.wasimaster.wmkeyboard.ime.KeyboardUiState
import com.wasimaster.wmkeyboard.ime.UndoChips
import com.wasimaster.wmkeyboard.ime.VoiceStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** What the whole keyboard recomposes for while a word starts and ends. Robolectric for the state's Android types. */
@RunWith(RobolectricTestRunner::class)
class TypingFieldsTest {

    private val idle = KeyboardUiState()

    @Test
    fun `a word starting or ending is nothing to the whole keyboard`() {
        assertEquals(idle, idle.copy(wordComposing = true).withoutTypingFields())
        assertEquals(idle, idle.copy(caretAtFieldStart = true).withoutTypingFields())
    }

    @Test
    fun `nor are the chips about the last word`() {
        assertEquals(idle, idle.copy(joinSuggestion = "into").withoutTypingFields())
        assertEquals(idle, idle.copy(revisionSuggestion = "they're").withoutTypingFields())
        assertEquals(idle, idle.copy(correctionOffer = "the").withoutTypingFields())
        assertEquals(idle, idle.copy(undoChips = UndoChips(correctionUndo = "teh")).withoutTypingFields())
    }

    @Test
    fun `the AI's undo stays, as its panel reads it`() {
        val state = idle.copy(undoChips = UndoChips(correctionUndo = "teh", aiRewrite = true))
        assertEquals(UndoChips(aiRewrite = true), state.withoutTypingFields().undoChips)
    }

    @Test
    fun `under the compact dictation bar a word being typed still counts`() {
        val dictating = idle.copy(voice = idle.voice.copy(strip = true), wordComposing = true)
        assertTrue(dictating.withoutTypingFields().wordComposing)
    }

    @Test
    fun `the microphone's level is for the ring alone`() {
        val listening = idle.copy(voice = idle.voice.copy(status = VoiceStatus.LISTENING))
        val louder = listening.copy(voice = listening.voice.copy(level = 0.5f))
        assertEquals(listening, louder.withoutTypingFields())
        assertSame(listening, listening.withoutTypingFields())
    }

    @Test
    fun `a glide's previews are nothing to the whole keyboard`() {
        val stroke = GlideStrokeUi(
            glideWord = "hello",
            glideChoices = listOf("hello", "help"),
            glideCloseCall = true,
            glideWordStart = 5L,
        )
        val gliding = idle.copy(glideStroke = stroke)
        assertEquals(idle, gliding.withoutTypingFields())
        assertSame(idle, idle.withoutTypingFields())
        assertEquals(stroke, gliding.withoutTypingFields().withTypingFrom(gliding).glideStroke)
    }

    @Test
    fun `nor are the syllables a keypad reading could be`() {
        assertEquals(idle, idle.copy(conversionReadings = listOf("ni", "mi")).withoutTypingFields())
    }

    @Test
    fun `nor are the letters behind the transliteration hints`() {
        assertEquals(idle, idle.copy(composingRoman = "k").withoutTypingFields())
    }

    @Test
    fun `nor is the pause of a two-thumb word`() {
        assertEquals(idle, idle.copy(allUpCountdown = AllUpCountdown(250L, 1)).withoutTypingFields())
    }

    @Test
    fun `the rest of the dictation still counts while it is loud`() {
        val voice = idle.voice.copy(status = VoiceStatus.LISTENING, partial = "hello", clipHeard = true)
        val loud = idle.copy(voice = voice.copy(level = 0.25f))
        assertEquals(voice, loud.withoutTypingFields().voice)
    }
}
