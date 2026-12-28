package com.wasimaster.wmkeyboard.core.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The recognizer's per-utterance capital, kept or taken back by where the words land (#182). */
class VoiceCasingTest {

    @Test
    fun `a capital mid-sentence is lowered`() {
        assertEquals("on this device", VoiceCasing.apply("On this device", sentenceStart = false))
    }

    @Test
    fun `a capital at a sentence start stays`() {
        assertEquals("On this device", VoiceCasing.apply("On this device", sentenceStart = true))
    }

    @Test
    fun `the pronoun I and its contractions keep their capital anywhere`() {
        assertEquals("I think so", VoiceCasing.apply("I think so", sentenceStart = false))
        assertEquals("I'm here", VoiceCasing.apply("I'm here", sentenceStart = false))
        assertEquals("I’ll go", VoiceCasing.apply("I’ll go", sentenceStart = false))
        assertEquals("I", VoiceCasing.apply("I", sentenceStart = false))
    }

    @Test
    fun `a word with a second capital is spelled that way and is left alone`() {
        assertEquals("NASA launched", VoiceCasing.apply("NASA launched", sentenceStart = false))
        assertEquals("McKinsey said", VoiceCasing.apply("McKinsey said", sentenceStart = false))
    }

    @Test
    fun `only the first word is touched`() {
        assertEquals("the Boston office", VoiceCasing.apply("The Boston office", sentenceStart = false))
    }

    @Test
    fun `text that opens without a capital passes through`() {
        assertEquals("", VoiceCasing.apply("", sentenceStart = false))
        assertEquals("hello", VoiceCasing.apply("hello", sentenceStart = false))
        assertEquals("42 things", VoiceCasing.apply("42 things", sentenceStart = false))
        assertEquals("Ich", VoiceCasing.apply("Ich", sentenceStart = false).replaceFirstChar { it.uppercaseChar() })
    }

    @Test
    fun `an empty field opens a sentence`() {
        assertTrue(VoiceCasing.startsSentence(null))
        assertTrue(VoiceCasing.startsSentence(""))
    }

    @Test
    fun `a field holding only blanks opens a sentence`() {
        assertTrue(VoiceCasing.startsSentence(" "))
        assertTrue(VoiceCasing.startsSentence("   "))
    }

    @Test
    fun `a full stop behind the caret opens a sentence`() {
        assertTrue(VoiceCasing.startsSentence("Done."))
        assertTrue(VoiceCasing.startsSentence("Done. "))
        assertTrue(VoiceCasing.startsSentence("Really?  "))
        assertTrue(VoiceCasing.startsSentence("Stop! "))
        assertTrue(VoiceCasing.startsSentence("and so on… "))
    }

    @Test
    fun `a script's own full stop ends a sentence too`() {
        assertTrue(VoiceCasing.startsSentence("শেষ। "))
        assertTrue(VoiceCasing.startsSentence("終わり。"))
        assertTrue(VoiceCasing.startsSentence("վերջ։ "))
    }

    @Test
    fun `a terminator behind a closing quote or bracket still counts`() {
        assertTrue(VoiceCasing.startsSentence("""he said "stop." """))
        assertTrue(VoiceCasing.startsSentence("(for now.) "))
        assertTrue(VoiceCasing.startsSentence("he said ‘go.’ "))
    }

    @Test
    fun `a new line opens a sentence`() {
        assertTrue(VoiceCasing.startsSentence("a list\n"))
        assertTrue(VoiceCasing.startsSentence("a list\n  "))
    }

    @Test
    fun `mid-sentence does not`() {
        assertFalse(VoiceCasing.startsSentence("and then, "))
        assertFalse(VoiceCasing.startsSentence("the "))
        assertFalse(VoiceCasing.startsSentence("the"))
        assertFalse(VoiceCasing.startsSentence("it won't "))
        assertFalse(VoiceCasing.startsSentence("a quote \""))
    }

    @Test
    fun `every sentence after the first opens with a capital`() {
        assertEquals(
            "Hello. How are you",
            VoiceCasing.apply("Hello. how are you", sentenceStart = true),
        )
        assertEquals(
            "one. Two! Three? Four",
            VoiceCasing.apply("One. two! three? four", sentenceStart = false),
        )
        assertEquals(
            "He said \"go.\" Then he left",
            VoiceCasing.apply("He said \"go.\" then he left", sentenceStart = true),
        )
    }

    @Test
    fun `a stop that is not a sentence end raises nothing`() {
        // An initial, a decimal, and a stop with no gap after it.
        assertEquals("e.g. this one", VoiceCasing.apply("e.g. this one", sentenceStart = false))
        assertEquals("at 9 a.m. tomorrow", VoiceCasing.apply("at 9 a.m. tomorrow", sentenceStart = false))
        assertEquals("it was 3.5 metres", VoiceCasing.apply("it was 3.5 metres", sentenceStart = false))
        assertEquals("go to site.com now", VoiceCasing.apply("go to site.com now", sentenceStart = false))
    }

    @Test
    fun `a sentence already capitalized is left as it is`() {
        assertEquals("Hello. World", VoiceCasing.apply("Hello. World", sentenceStart = true))
        assertEquals("Hello. NASA", VoiceCasing.apply("Hello. NASA", sentenceStart = true))
    }

    @Test
    fun `a lower-case phrase that opens a sentence is raised`() {
        // A recognizer that formats nothing (Vosk, Sherpa): the phrase after a
        // dictated full stop went in as "Done. and then".
        assertEquals("And then", VoiceCasing.apply("and then", sentenceStart = true))
        assertEquals("Hello. How are you", VoiceCasing.apply("hello. how are you", sentenceStart = true))
    }

    @Test
    fun `a word spelled with an inner capital is not raised`() {
        assertEquals("iPhone is here", VoiceCasing.apply("iPhone is here", sentenceStart = true))
        assertEquals("eBay sold it", VoiceCasing.apply("eBay sold it", sentenceStart = true))
    }

    @Test
    fun `without raise the opening is left as heard`() {
        assertEquals("and then", VoiceCasing.apply("and then", sentenceStart = true, raise = false))
        assertEquals("on this device", VoiceCasing.apply("On this device", sentenceStart = false, raise = false))
    }

    @Test
    fun `the field's own caps mode has no say — an empty field keeps the capital`() {
        // The regression this pins: a plain inputType="text" field never asks
        // for sentence capitals, and Automatic capitals may be off, yet a
        // dictation into the empty field still opens a sentence (#182).
        val sentenceStart = VoiceCasing.startsSentence("")
        assertEquals("Hello world", VoiceCasing.apply("Hello world", sentenceStart))
    }

    @Test
    fun `every word opens with a capital for Capitalize every word (#1534)`() {
        assertEquals("New York City", VoiceCasing.apply("new york city", sentenceStart = false, everyWord = true))
        assertEquals(
            "\"Hello\" (World) iPhone",
            VoiceCasing.apply("\"hello\" (world) iPhone", sentenceStart = true, everyWord = true),
        )
    }

    @Test
    fun `the parts of a joined word get capitals only when asked for`() {
        val text = "a well-known and/or file_name - done"
        assertEquals(
            "A Well-known And/or File_name - Done",
            VoiceCasing.apply(text, sentenceStart = false, everyWord = true),
        )
        assertEquals(
            "A Well-Known And/Or File_Name - Done",
            VoiceCasing.apply(text, sentenceStart = false, everyWord = true, wordParts = true),
        )
        assertEquals(
            "iPhone-Case",
            VoiceCasing.apply("iPhone-case", sentenceStart = false, everyWord = true, wordParts = true),
        )
        // Without every word capitalized it means nothing.
        assertEquals("well-known", VoiceCasing.apply("well-known", sentenceStart = false, wordParts = true))
    }

    @Test
    fun `the recognizer's full stop goes when the sentence carries on after the caret (#1922)`() {
        assertEquals("the big", VoiceCasing.withoutMidSentenceStop("the big.", "the big.", " store."))
        assertEquals(" the big ", VoiceCasing.withoutMidSentenceStop(" the big. ", "The big.", "store"))
        // A new sentence, or nothing, after the caret keeps it.
        assertEquals("the big.", VoiceCasing.withoutMidSentenceStop("the big.", "the big.", " Then"))
        assertEquals("the big.", VoiceCasing.withoutMidSentenceStop("the big.", "the big.", ""))
        assertEquals("the big.", VoiceCasing.withoutMidSentenceStop("the big.", "the big.", null))
        // Said as "period", it is the user's.
        assertEquals("the big.", VoiceCasing.withoutMidSentenceStop("the big.", "the big period", " store"))
        // Ellipses, initials and dotted abbreviations stay.
        assertEquals("wait...", VoiceCasing.withoutMidSentenceStop("wait...", "wait...", " and"))
        assertEquals("at 9 a.m.", VoiceCasing.withoutMidSentenceStop("at 9 a.m.", "at 9 a.m.", " tomorrow"))
        assertEquals("plan B.", VoiceCasing.withoutMidSentenceStop("plan B.", "plan B.", " and"))
        // Other marks are not touched.
        assertEquals("really?", VoiceCasing.withoutMidSentenceStop("really?", "really?", " and"))
    }

    @Test
    fun `a search box loses the recognizer's full stop in any script (#1939)`() {
        assertEquals("Weather tomorrow", VoiceCasing.withoutClosingStop("Weather tomorrow.", "Weather tomorrow."))
        assertEquals("明天天气", VoiceCasing.withoutClosingStop("明天天气。", "明天天气。"))
        assertEquals("কাল আবহাওয়া ", VoiceCasing.withoutClosingStop("কাল আবহাওয়া। ", "কাল আবহাওয়া।"))
        assertEquals("example.com", VoiceCasing.withoutClosingStop("example.com.", "example.com."))
        assertEquals("version 3.5", VoiceCasing.withoutClosingStop("version 3.5.", "version 3.5."))
        assertEquals("at 9 a.m.", VoiceCasing.withoutClosingStop("at 9 a.m.", "at 9 a.m."))
        assertEquals("a Ph.D.", VoiceCasing.withoutClosingStop("a Ph.D.", "a Ph.D."))
        // Only the last one, and no other mark.
        assertEquals("One. Two", VoiceCasing.withoutClosingStop("One. Two.", "One. Two."))
        assertEquals("how tall is it?", VoiceCasing.withoutClosingStop("how tall is it?", "how tall is it?"))
        assertEquals("你好吗？", VoiceCasing.withoutClosingStop("你好吗？", "你好吗？"))
        // Said by name, an ellipsis and an abbreviation keep theirs.
        assertEquals("the end.", VoiceCasing.withoutClosingStop("the end.", "the end period"))
        assertEquals("wait...", VoiceCasing.withoutClosingStop("wait...", "wait..."))
        assertEquals("open at 9 a.m.", VoiceCasing.withoutClosingStop("open at 9 a.m.", "open at 9 a.m."))
        assertEquals("", VoiceCasing.withoutClosingStop("", ""))
    }
}
