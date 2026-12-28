package com.wasimaster.wmkeyboard.ime.ui

import com.wasimaster.wmkeyboard.core.input.composer.PinyinComposer
import com.wasimaster.wmkeyboard.core.prediction.CompoundParts
import com.wasimaster.wmkeyboard.core.prediction.OctopusKind
import com.wasimaster.wmkeyboard.core.prediction.OctopusWord
import com.wasimaster.wmkeyboard.core.script.LanguageRegistry
import com.wasimaster.wmkeyboard.core.settings.CjkSettings
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.core.settings.ToolbarTool
import com.wasimaster.wmkeyboard.core.tools.SmartSuggest
import com.wasimaster.wmkeyboard.core.tools.WpmSample
import com.wasimaster.wmkeyboard.ime.AllUpCountdown
import com.wasimaster.wmkeyboard.ime.GlideStrokeUi
import com.wasimaster.wmkeyboard.ime.KeyboardUiState
import com.wasimaster.wmkeyboard.ime.StickerOffer
import com.wasimaster.wmkeyboard.ime.TypingTestUi
import com.wasimaster.wmkeyboard.ime.UndoChips
import com.wasimaster.wmkeyboard.ime.VoiceStatus
import com.wasimaster.wmkeyboard.ime.partShown
import com.wasimaster.wmkeyboard.ime.withParts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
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
        assertEquals(stroke, gliding.withoutTypingFields().withTyping(gliding.typingFields()).glideStroke)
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
    fun `nor is a typing test's clock`() {
        val run = idle.copy(
            typingTest = TypingTestUi(words = listOf("one", "two"), current = "o", startedAtMs = 1L, totalKeystrokes = 1),
        )
        val test = run.typingTest
        val ticked = run.copy(typingTest = test.copy(elapsedMs = 300L))
        val sampled = run.copy(typingTest = test.copy(elapsedMs = 1_000L, samples = listOf(WpmSample(1, 12.0, 12.0, 0))))
        assertEquals(run, ticked.withoutTypingFields())
        assertEquals(run, sampled.withoutTypingFields())
        assertSame(run, run.withoutTypingFields())
        // What the test typed is the panel's as before, whatever the clock says.
        val next = sampled.copy(typingTest = sampled.typingTest.copy(current = "on"))
        assertNotEquals(run, next.withoutTypingFields())
        assertTrue(next.withoutTypingFields().typingTest.running)
    }

    @Test
    fun `the rest of the dictation still counts while it is loud`() {
        val voice = idle.voice.copy(status = VoiceStatus.LISTENING, partial = "hello", clipHeard = true)
        val loud = idle.copy(voice = voice.copy(level = 0.25f))
        assertEquals(voice, loud.withoutTypingFields().voice)
    }

    @Test
    fun `the strip hears that a word is being typed, not each letter of it`() {
        val one = idle.copy(composingPreview = "h").typingFields()
        assertEquals(one, idle.copy(composingPreview = "he").typingFields())
        assertNotEquals(one, idle.typingFields())
        assertTrue(idle.withTyping(one).composingPreview.isNotEmpty())
        assertEquals("", idle.withTyping(idle.typingFields()).composingPreview)
    }

    @Test
    fun `a Chinese reading in the app's field is a word like any other to it`() {
        assertEquals(
            reading("n", inField = true).typingFields(),
            reading("ni", inField = true).typingFields(),
        )
    }

    @Test
    fun `a Chinese reading drawn on the strip reaches it letter by letter`() {
        val state = reading("ni", inField = false)
        assertNotEquals(reading("n", inField = false).typingFields(), state.typingFields())
        assertEquals("ni", state.withoutTypingFields().withTyping(state.typingFields()).composingPreview)
    }

    /** Pinyin with [preview] typed, shown in the app's field or on the strip (#973). */
    private fun reading(preview: String, inField: Boolean) = KeyboardUiState(
        settings = KeyboardSettings(cjk = CjkSettings(readingInField = inField)),
        language = LanguageRegistry.byId("zh"),
        composer = PinyinComposer,
        composingPreview = preview,
    )

    @Test
    fun `the same words in a new list are nothing new to the strip`() {
        val words = idle.copy(suggestions = listOf("the", "a"))
        val again = idle.copy(suggestions = ArrayList(words.suggestions))
        assertEquals(words.typingFields(), again.typingFields())
        assertNotEquals(words.typingFields(), idle.copy(suggestions = listOf("a", "the")).typingFields())
    }

    @Test
    fun `a strip shown by its parts is new each time, as it goes by its own list`() {
        val first = compound()
        val second = compound()
        assertEquals(first.suggestions, second.suggestions)
        assertNotEquals(first.typingFields(), second.typingFields())
        val shown = second.withoutTypingFields().withTyping(second.typingFields())
        assertEquals("pause", shown.partShown("auto-pause"))
    }

    /** A strip of one hyphenated word, shown by the part being typed (#413). */
    private fun compound(): KeyboardUiState {
        val words = listOf("auto-pause")
        val parts = CompoundParts(words, mapOf("auto-pause" to "pause"))
        return idle.copy(suggestions = words, stripOffers = idle.stripOffers.withParts(parts))
    }

    @Test
    fun `every field taken from the keyboard is given back to the strip`() {
        val floating = mapOf('o'.code to listOf(OctopusWord('o'.code, "hello", 4, OctopusKind.COMPLETION, 0)))
        val state = compound().copy(
            emojiSuggestions = listOf("\uD83D\uDC4B"),
            nextLetterBias = mapOf('o' to 1f),
            autocorrectWord = "hello",
            newWords = setOf("helo"),
            stripTyped = "helo",
            sentenceOpeners = listOf("I"),
            punctuationSuggestions = listOf("."),
            phoneticCandidates = listOf("hello"),
            octopus = floating,
            octopusGlide = floating + ('p'.code to emptyList()),
            stickerOffer = StickerOffer(trigger = "hello", stickers = emptyList()),
            glideStroke = GlideStrokeUi(glideWord = "hello"),
            wordComposing = true,
            caretAtFieldStart = true,
            smart = SmartSuggest.SmartHit(
                kind = SmartSuggest.Kind.CALC,
                query = "1+1",
                result = "2",
                insert = "2",
                replaceSpan = 3,
                tool = ToolbarTool.CALCULATOR,
                prefill = null,
            ),
            joinSuggestion = "into",
            revisionSuggestion = "they're",
            correctionOffer = "the",
            undoChips = UndoChips(correctionUndo = "teh", aiRewrite = true),
        )
        val quiet = state.withoutTypingFields()
        assertEquals(idle.typingFields(), quiet.typingFields())
        assertEquals(state, quiet.withTyping(state.typingFields()))
    }

    @Test
    fun `the strip keeps the list it has while the words are the same`() {
        val words = idle.copy(suggestions = listOf("the", "a"))
        val held = HeldCandidates(words)
        held.advance(words.copy(suggestions = ArrayList(words.suggestions)))
        assertSame(words.suggestions, held.suggestions)
        // One shown by its parts is taken even then: they are looked up by the list.
        val first = compound()
        val second = compound()
        held.advance(first)
        held.advance(second)
        assertSame(second.suggestions, held.suggestions)
    }

    @Test
    fun `the last words stay for the fade-out, drawn as they were`() {
        val words = idle.copy(suggestions = listOf("a"))
        val held = HeldCandidates(words)
        // The layout moves on to Chinese under words that are still English (#587).
        held.advance(words.copy(suggestions = ArrayList(words.suggestions), composer = PinyinComposer))
        assertFalse(held.conversion)
        held.advance(idle.copy(composer = PinyinComposer))
        assertEquals(listOf("a"), held.suggestions)
        assertFalse(held.conversion)
        // After an empty strip even the same word is the new layout's own candidate.
        held.advance(idle.copy(suggestions = listOf("a"), composer = PinyinComposer))
        assertTrue(held.conversion)
    }
}
