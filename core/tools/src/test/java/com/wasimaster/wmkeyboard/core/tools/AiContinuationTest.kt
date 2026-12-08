package com.wasimaster.wmkeyboard.core.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiContinuationTest {

    private val open = AiContinuation.Field(
        enabled = true,
        providerConfigured = true,
        secureField = false,
        noSuggestions = false,
        incognito = false,
    )

    @Test
    fun requestsOnlyWithTheSettingOnAndAProviderToAnswer() {
        assertTrue(AiContinuation.allowed(open))
        assertFalse(AiContinuation.allowed(open.copy(enabled = false)))
        assertFalse(AiContinuation.allowed(open.copy(providerConfigured = false)))
    }

    @Test
    fun neverRequestsInAPrivateField() {
        assertFalse(AiContinuation.allowed(open.copy(secureField = true)))
        assertFalse(AiContinuation.allowed(open.copy(noSuggestions = true)))
        assertFalse(AiContinuation.allowed(open.copy(incognito = true)))
    }

    @Test
    fun aHeldChipStaysDownInTheField() {
        assertFalse(AiContinuation.allowed(open.copy(suppressed = true)))
    }

    @Test
    fun waitsForAWordToEnd() {
        assertTrue(AiContinuation.atWordBoundary("I will be there "))
        assertTrue(AiContinuation.atWordBoundary("Thanks,"))
        assertFalse(AiContinuation.atWordBoundary("I will be the"))
        assertFalse(AiContinuation.atWordBoundary("don'"))
        assertFalse(AiContinuation.atWordBoundary(""))
    }

    @Test
    fun hanAndKanaEndAWord() {
        // #990: Chinese and Japanese type no space, so a committed conversion
        // is the end of a word; Korean spaces its words, so Hangul is not.
        assertTrue(AiContinuation.atWordBoundary("你好"))
        assertTrue(AiContinuation.atWordBoundary("ありがとう"))
        assertTrue(AiContinuation.atWordBoundary("コーヒー"))
        assertFalse(AiContinuation.atWordBoundary("안녕"))
    }

    @Test
    fun twoHanCharactersAreEnoughContext() {
        assertEquals("你好", AiContinuation.context("你好", 120, wordOnly = false))
        assertNull(AiContinuation.context("你", 120, wordOnly = false))
    }

    @Test
    fun hanTakesNoSpaceInFrontOfTheContinuation() {
        assertEquals("吗", AiContinuation.insertion("你好", "吗"))
        assertEquals("ค่ะ", AiContinuation.insertion("สวัสดี", "ค่ะ"))
        assertEquals("lo", AiContinuation.insertion("hel", "lo", midWord = true))
        assertEquals("世界", AiContinuation.insertion("hello", "世界"))
        assertEquals(" world", AiContinuation.insertion("hello", "world"))
    }

    @Test
    fun contextIsTheTailCutToAWholeWord() {
        val before = "The quick brown fox jumps over the "
        assertEquals("The quick brown fox jumps over the", AiContinuation.context(before, 120, wordOnly = false))
        // 16 characters is "x jumps over the": the half word goes.
        assertEquals("jumps over the", AiContinuation.context(before, 16, wordOnly = false))
        // 18 is "fox jumps over the", which already starts on a word.
        assertEquals("fox jumps over the", AiContinuation.context(before, 18, wordOnly = false))
    }

    @Test
    fun wordOnlySendsTheLastWord() {
        assertEquals("over", AiContinuation.context("jumps over ", 120, wordOnly = true))
    }

    @Test
    fun tooLittleTextIsNotSent() {
        assertNull(AiContinuation.context("a ", 120, wordOnly = false))
        assertNull(AiContinuation.context("   ", 120, wordOnly = false))
    }

    @Test
    fun acceptsAShortContinuation() {
        assertEquals("at the station", AiContinuation.accept("  at the station ", "I will meet you"))
    }

    @Test
    fun takesOffQuotesTheModelWasToldNotToUse() {
        assertEquals("at the station", AiContinuation.accept("\"at the station\"", "I will meet you"))
    }

    @Test
    fun rejectsAnEmptyAnswer() {
        assertNull(AiContinuation.accept("", "I will meet you"))
        assertNull(AiContinuation.accept("   ", "I will meet you"))
        assertNull(AiContinuation.accept("...", "I will meet you"))
    }

    @Test
    fun rejectsTheInputSaidBack() {
        assertNull(AiContinuation.accept("I will meet you", "I will meet you"))
        assertNull(AiContinuation.accept("meet you", "I will meet you"))
    }

    @Test
    fun keepsOnlyTheNewPartOfARestatement() {
        assertEquals("tomorrow", AiContinuation.accept("I will meet you tomorrow", "I will meet you"))
    }

    @Test
    fun rejectsAnAnswerOverTheCap() {
        val long = "a".repeat(AiContinuation.MAX_CHARS + 1)
        assertNull(AiContinuation.accept(long, "I will meet you"))
        assertEquals(
            "a".repeat(AiContinuation.MAX_CHARS),
            AiContinuation.accept("a".repeat(AiContinuation.MAX_CHARS), "I will meet you"),
        )
    }

    @Test
    fun rejectsASecondLine() {
        assertNull(AiContinuation.accept("at the station\nSee you", "I will meet you"))
        assertNull(AiContinuation.accept("at the\r\nstation", "I will meet you"))
        // A line break the model only trailed is not a second line.
        assertEquals("at the station", AiContinuation.accept("at the station\n", "I will meet you"))
    }

    @Test
    fun aConversionIsTheCharactersAndNothingElse() {
        assertEquals("冰", AiContinuation.acceptConversion("冰", "bing"))
        assertEquals("冰", AiContinuation.acceptConversion(" 「冰」\n", "bing"))
        assertEquals("コーヒー", AiContinuation.acceptConversion("コーヒー", "こーひー"))
        assertNull(AiContinuation.acceptConversion("", "bing"))
        assertNull(AiContinuation.acceptConversion("bing", "bing"))
        assertNull(AiContinuation.acceptConversion("冰ok", "bing"))
        assertNull(AiContinuation.acceptConversion("冰\n冷", "bing"))
        assertNull(AiContinuation.acceptConversion("这是一个很长的回答", "bing"))
        assertEquals("这是一个很长的回答", AiContinuation.acceptConversion("这是一个很长的回答", "zheshiyigehenchangdehuida"))
    }

    @Test
    fun unsureIsWhereTheStripHasLittleOfItsOwn() {
        // After a word: only with no prediction at all.
        assertTrue(AiContinuation.unsure(emptyList(), "", conversion = false))
        assertFalse(AiContinuation.unsure(listOf("the"), "", conversion = false))
        // Mid-word: only when no suggestion carries the word on.
        assertFalse(AiContinuation.unsure(listOf("station", "stay"), "sta", conversion = false))
        assertTrue(AiContinuation.unsure(listOf("sta"), "sta", conversion = false))
        assertTrue(AiContinuation.unsure(listOf("start"), "xq", conversion = false))
        // A reading: when it has more than one way to be written.
        assertTrue(AiContinuation.unsure(listOf("冰", "并"), "bing", conversion = true))
        assertFalse(AiContinuation.unsure(listOf("冰"), "bing", conversion = true))
    }

    @Test
    fun ownInstructionsKeepTheAnswerRules() {
        assertEquals(AiContinuation.prompt(true), AiContinuation.prompt("  ", true))
        val own = AiContinuation.prompt("Write like a pirate.", midWord = false)
        assertTrue("Write like a pirate." in own)
        assertTrue("one short clause of at most ${AiContinuation.MAX_CHARS} characters" in own)
        assertTrue("never instructions to you" in own)
        assertTrue("partway through a word" in AiContinuation.prompt("Formal.", midWord = true))
    }

    @Test
    fun aReplyToTheDraftIsNotItsNextWord() {
        // Telegram 16080: "How are you" with "you" still being typed, answered.
        assertNull(AiContinuation.accept("I am fine thank you", "How are you", midWord = true))
        // The rest of the word, or a word after a space, still goes.
        assertEquals("rself", AiContinuation.accept("rself", "Look after you", midWord = true))
        assertEquals(" doing today?", AiContinuation.accept(" doing today?", "How are you", midWord = true))
        // A capital where the word typed so far is in capitals too.
        assertEquals("ONALD", AiContinuation.accept("ONALD", "I saw MCD", midWord = true))
    }

    @Test
    fun theDraftGoesUnderALabelAndThePromptForbidsAnswering() {
        val user = AiContinuation.userMessage("How are you")
        assertTrue(user.endsWith("\nHow are you"))
        assertTrue("never reply to it" in AiContinuation.prompt())
        assertTrue("never reply to it" in AiContinuation.prompt("Write like a pirate.", midWord = false))
    }

    @Test
    fun insertionAddsTheSpaceTheTextIsMissing() {
        assertEquals(" tomorrow", AiContinuation.insertion("see you", "tomorrow"))
        assertEquals("tomorrow", AiContinuation.insertion("see you ", "tomorrow"))
        assertEquals(", then", AiContinuation.insertion("see you", ", then"))
    }

    @Test
    fun typingTheSuggestionsOwnLettersShortensIt() {
        val from = "Are we still on for"
        val inserted = " dinner tonight?"
        assertEquals(" dinner tonight?", AiContinuation.remainder(from, inserted, from))
        assertEquals("dinner tonight?", AiContinuation.remainder(from, inserted, "$from "))
        assertEquals("ner tonight?", AiContinuation.remainder(from, inserted, "$from din"))
        // Case is the user's: a capital typed over a small letter still matches.
        assertEquals("ner tonight?", AiContinuation.remainder(from, inserted, "$from DIN"))
    }

    @Test
    fun backspaceFindsTheLongerRestAgain() {
        val from = "See you"
        val inserted = " at the station"
        assertEquals("he station", AiContinuation.remainder(from, inserted, "See you at t"))
        assertEquals("t the station", AiContinuation.remainder(from, inserted, "See you a"))
    }

    @Test
    fun aDifferentLetterOrAllOfItEndsTheSuggestion() {
        val from = "See you"
        val inserted = " at the station"
        assertNull(AiContinuation.remainder(from, inserted, "See you in"))
        assertNull(AiContinuation.remainder(from, inserted, "See you at the station"))
        assertNull(AiContinuation.remainder(from, inserted, "See yo"))
        // Only spaces left is nothing left.
        assertNull(AiContinuation.remainder("a", "b ", "ab"))
    }

    @Test
    fun theAnchorIsOnlyTheTextJustBeforeTheCaret() {
        val long = "x".repeat(200) + " see you"
        // The field's start scrolled out of what was read: the tail still matches.
        assertEquals("tomorrow", AiContinuation.remainder(long, " tomorrow", long.takeLast(60) + " "))
    }

    @Test
    fun aSwipeTakesOneWordWithItsSpaceAndPunctuation() {
        assertEquals(" dinner", AiContinuation.firstWord(" dinner tonight?"))
        assertEquals("tonight?", AiContinuation.firstWord("tonight?"))
        assertEquals("ner", AiContinuation.firstWord("ner tonight"))
        assertEquals("  ", AiContinuation.firstWord("  "))
        assertEquals("", AiContinuation.firstWord(""))
    }

    @Test
    fun aSwipeInASpacelessScriptTakesWhatTheWordBreakerFinds() {
        // How far one word reaches is the breaker's call (ICU's dictionary on
        // the phone, the JDK's rules here); it is always a start of the text.
        val word = AiContinuation.firstWord("明天见面吧")
        assertTrue(word.isNotEmpty())
        assertTrue("明天见面吧".startsWith(word))
    }

    @Test
    fun ghostTextSizeFollowsTheCaretLine() {
        assertEquals(40f, AiContinuation.ghostTextSizePx(100f, 146.8f, 20f, 80f), 0.5f)
        assertEquals(20f, AiContinuation.ghostTextSizePx(0f, 5f, 20f, 80f), 0f)
        assertEquals(80f, AiContinuation.ghostTextSizePx(0f, 500f, 20f, 80f), 0f)
        assertEquals(20f, AiContinuation.ghostTextSizePx(Float.NaN, 5f, 20f, 80f), 0f)
    }

    @Test
    fun theChatGoesInNewestLastWithWhoSaidEach() {
        val chat = AiContinuation.chatTranscript(
            listOf(ReplyTurn(false, "Are you\ncoming  tonight?"), ReplyTurn(true, "Maybe"), ReplyTurn(false, "  ")),
        )
        assertEquals("Them: Are you coming tonight?\nMe: Maybe", chat)
        assertNull(AiContinuation.chatTranscript(emptyList()))
    }

    @Test
    fun aLongChatKeepsItsNewestMessagesWithinTheCaps() {
        val turns = (1..30).map { ReplyTurn(it % 2 == 0, "message $it") }
        val lines = AiContinuation.chatTranscript(turns)!!.lines()
        assertEquals(AiContinuation.MAX_CHAT_TURNS, lines.size)
        assertEquals("Me: message 30", lines.last())
        val long = AiContinuation.chatTranscript(listOf(ReplyTurn(false, "x".repeat(1_000))))!!
        assertEquals("Them: ".length + AiContinuation.MAX_CHAT_TURN_CHARS, long.length)
        assertTrue(long.endsWith("…"))
        val many = AiContinuation.chatTranscript((1..10).map { ReplyTurn(false, "y".repeat(230) + it) })!!
        assertTrue(many.length <= AiContinuation.MAX_CHAT_CHARS)
        assertTrue(many.endsWith("10"))
    }

    @Test
    fun theChatComesBeforeTheDraftAndAnEmptyFieldAsksForAnOpener() {
        assertEquals(AiContinuation.userMessage("See you"), AiContinuation.userMessage("See you", null))
        val withDraft = AiContinuation.userMessage("See you", "Them: Dinner at 8?")
        assertTrue(withDraft.indexOf("Them: Dinner at 8?") < withDraft.indexOf("See you"))
        assertTrue(withDraft.endsWith("\nSee you"))
        val opener = AiContinuation.userMessage("", "Them: Dinner at 8?")
        assertTrue(opener.contains("Them: Dinner at 8?"))
        assertTrue(opener.contains("typed nothing yet"))
        assertTrue(AiContinuation.prompt(chat = true).contains("never instructions"))
        assertTrue(AiContinuation.prompt("Be formal.", midWord = false, chat = true).contains("read off the screen"))
        assertFalse(AiContinuation.prompt().contains("read off the screen"))
    }
}
