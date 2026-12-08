package com.wasimaster.wmkeyboard.core.voice

import com.wasimaster.wmkeyboard.core.voice.VoiceReplacements.Rule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class VoiceReplacementsTest {

    private val hinglish = VoiceReplacements.format(
        listOf(Rule("yah", "ye"), Rule("vahaan", "wahan"), Rule("islie", "isliye")),
    )

    // The issue's own example (#1731).
    @Test fun replacesWholeWordsAndKeepsTheCapital() {
        assertEquals(
            "Ye bilkul theek hai, wahan chalenge",
            VoiceReplacements.apply("Yah bilkul theek hai, vahaan chalenge", hinglish),
        )
    }

    @Test fun keepsShoutingAndLeavesPartsOfWordsAlone() {
        assertEquals("YE", VoiceReplacements.apply("YAH", hinglish))
        assertEquals("yahoo isliye", VoiceReplacements.apply("yahoo islie", hinglish))
    }

    @Test fun aLowerCaseMatchTakesTheReplacementAsWritten() {
        val stored = VoiceReplacements.format(listOf(Rule("wm keyboard", "WM Keyboard")))
        assertEquals("I use WM Keyboard daily", VoiceReplacements.apply("I use wm  keyboard daily", stored))
    }

    @Test fun theLongestPairWinsAndAReplacementIsNotReplacedAgain() {
        val stored = VoiceReplacements.format(
            listOf(Rule("vah", "vo"), Rule("vah to", "wo toh"), Rule("vo", "woh")),
        )
        assertEquals("wo toh vo", VoiceReplacements.apply("vah to vah", stored))
    }

    @Test fun nothingToDoHandsBackTheSameText() {
        val text = "nothing here"
        assertSame(text, VoiceReplacements.apply(text, hinglish))
        assertSame(text, VoiceReplacements.apply(text, ""))
    }

    @Test fun parsingSkipsBrokenLinesAndKeepsTheLastOfARepeat() {
        val rules = VoiceReplacements.parse("yah\tye\nno tab here\n\tempty\nYAH\tyeh\n")
        assertEquals(listOf(Rule("YAH", "yeh")), rules)
    }

    @Test fun anEmptyReplacementDropsTheWord() {
        val stored = VoiceReplacements.format(listOf(Rule("um", "")))
        assertEquals("so then", VoiceReplacements.apply("so um then", stored))
        assertEquals("then", VoiceReplacements.apply("um then", stored))
    }
}
