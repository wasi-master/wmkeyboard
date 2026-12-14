package com.wasimaster.wmkeyboard.spell

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** How the system spell checker asks several languages about one word (#1833). */
class SpellLanguageTest {

    private class FakeSpeller(
        private val known: Set<String> = emptySet(),
        private val readable: Boolean = true,
        private val fixes: List<String> = emptyList(),
    ) : Speller {
        var asked = 0

        override fun judge(word: String, enginesFirst: Boolean): Speller.Verdict = when {
            !readable -> Speller.Verdict.NO_OPINION
            word in known -> Speller.Verdict.RIGHT
            else -> Speller.Verdict.WRONG
        }

        override fun suggestions(word: String, limit: Int, enginesFirst: Boolean): List<String> {
            asked++
            return fixes.take(limit)
        }
    }

    @Test fun oneLanguageKnowingAWordIsEnough() {
        val hungarian = FakeSpeller(known = setOf("számítógépeinkkel"), fixes = listOf("x"))
        val english = FakeSpeller(known = setOf("hello"))
        assertEquals(SpellAnswer.Right, spell("hello", listOf(hungarian, english), 5, enginesFirst = false))
        // Nobody is asked for fixes of a word that needs none.
        assertEquals(0, hungarian.asked)
    }

    @Test fun theFixesTakeTurnsStartingWithTheFieldsOwnLanguage() {
        val first = FakeSpeller(fixes = listOf("a1", "a2", "a3"))
        val second = FakeSpeller(fixes = listOf("b1", "a1", "b2"))
        val answer = spell("zzz", listOf(first, second), 4, enginesFirst = false)
        assertEquals(SpellAnswer.Wrong(listOf("a1", "b1", "a2", "a3")), answer)
    }

    @Test fun aWordNoLanguageCanReadIsLeftAlone() {
        val english = FakeSpeller(readable = false)
        assertEquals(SpellAnswer.NoOpinion, spell("привет", listOf(english), 5, enginesFirst = false))
        assertEquals(SpellAnswer.NoOpinion, spell("word", emptyList(), 5, enginesFirst = false))
        assertEquals(0, english.asked)
    }

    @Test fun aLanguageThatCannotReadTheWordOffersNoFixes() {
        val russian = FakeSpeller(readable = false, fixes = listOf("нет"))
        val english = FakeSpeller(fixes = listOf("hello"))
        assertEquals(
            SpellAnswer.Wrong(listOf("hello")),
            spell("helo", listOf(russian, english), 5, enginesFirst = false),
        )
    }

    @Test fun lettersWithStopsBetweenThemAreNoTypo() {
        for (word in listOf("a.m", "p.m.", "U.S", "U.S.A", "e.g", "т.е")) assertTrue(word, isDottedLetters(word))
        for (word in listOf("a", "a.", "etc.", "t.co", "a..m", "helo.wrld")) assertFalse(word, isDottedLetters(word))
    }

    @Test fun shortWordsAreCountedInLetters() {
        assertTrue(isLongEnough("a", 1))
        assertFalse(isLongEnough("az", 3))
        assertTrue(isLongEnough("don't", 4))
        assertFalse(isLongEnough("don't", 5))
        // One letter outside the basic plane is one letter, not two chars.
        assertFalse(isLongEnough("𐓷𐓟", 3))
    }
}
