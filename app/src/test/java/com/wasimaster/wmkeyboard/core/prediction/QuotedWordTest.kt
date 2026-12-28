package com.wasimaster.wmkeyboard.core.prediction

import com.wasimaster.wmkeyboard.core.transliteration.BengaliPhoneticIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** A word being typed behind an opening single quote (#1621). */
class QuotedWordTest {

    private fun engine(): SuggestionEngine {
        val e = SuggestionEngine(PackedTrie.of(emptyList()), BengaliPhoneticIndex(emptyList()), UserLexicon(null))
        e.englishSources = false
        e.customDictionary = PackedTrie.of(
            listOf("sample" to 90_000, "camp" to 80_000, "same" to 200_000, "'twas" to 9_000, "twice" to 60_000),
        )
        return e
    }

    @Test fun keepsTheCapitalAndTheQuote() {
        val words = engine().suggest("'Samp", previousWord = "a")
        assertTrue(words.toString(), "'Sample" in words)
        assertTrue(words.toString(), words.all { it.startsWith("'") })
    }

    @Test fun answersAsTheBareWordDoes() {
        val e = engine()
        assertEquals(e.suggest("samp", previousWord = "a").map { "'$it" }, e.suggest("'samp", previousWord = "a"))
        assertEquals(
            e.decideCorrection("smaple").apply?.let { "'$it'" },
            e.decideCorrection("'smaple'").apply,
        )
    }

    @Test fun aWordThatOpensWithTheMarkIsNoQuote() {
        assertEquals("'twas", engine().suggest("'tw", previousWord = null).first())
        assertEquals(null, engine().decideCorrection("'twas").apply)
    }
}
