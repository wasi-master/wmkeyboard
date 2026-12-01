package com.wasimaster.wmkeyboard.core.prediction

import com.wasimaster.wmkeyboard.core.transliteration.BengaliPhoneticIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The strip shows the capital a space is about to write, `I` for a typed `i` (#620). */
class SpaceCapitalTest {

    private fun engine(lexicon: UserLexicon = UserLexicon(null), words: List<Pair<String, Int>> = emptyList()) =
        SuggestionEngine(PackedTrie.of(words), BengaliPhoneticIndex(emptyList()), lexicon).apply {
            primaryLanguageId = "en"
        }

    @Test fun theLoneIIsWrittenWithItsCapital() {
        val e = engine(words = listOf("i" to 9_000, "it" to 8_000))
        assertEquals("I", e.spaceCapital("i", apostrophes = true, corrects = false))
        assertEquals("I'm", e.spaceCapital("i'm", apostrophes = true, corrects = false))
        // Already has it, and with neither setting on nothing gives it one.
        assertNull(e.spaceCapital("I", apostrophes = true, corrects = true))
        assertNull(e.spaceCapital("i", apostrophes = false, corrects = false))
        assertNull(e.spaceCapital("", apostrophes = true, corrects = true))
    }

    @Test fun anotherWordIsNoCapital() {
        val e = engine(words = listOf("dont" to 40, "don't" to 900))
        assertEquals("don't", e.elide("dont"))
        assertNull(e.spaceCapital("dont", apostrophes = true, corrects = true))
    }

    @Test fun aNameTakesItsCapitalOnlyWhereTheSpaceCorrects() {
        val lexicon = UserLexicon(null).apply { addWord("Wasi") }
        val e = engine(lexicon)
        assertEquals("Wasi", e.spaceCapital("wasi", apostrophes = true, corrects = true))
        assertNull(e.spaceCapital("wasi", apostrophes = true, corrects = false))
    }

    @Test fun aCapitalTakenBackIsNotOffered() {
        val e = engine(words = listOf("i" to 9_000))
        e.rejectCorrection("i", "I")
        assertNull(e.spaceCapital("i", apostrophes = true, corrects = false))
    }

    @Test fun aSmallIOftenTypedDoesNotTakeThePlaceOfTheCapital() {
        val lexicon = UserLexicon(null).apply { learnWord("i", count = 5_000) }
        val strip = engine(lexicon).suggest("i", previousWord = null)
        assertTrue("$strip", "I" in strip)
        assertFalse("$strip", "i" in strip)
    }
}
