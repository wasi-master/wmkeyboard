package com.wasimaster.wmkeyboard.spell

import com.wasimaster.wmkeyboard.core.prediction.PackedTrie
import com.wasimaster.wmkeyboard.core.prediction.SuggestionEngine
import com.wasimaster.wmkeyboard.core.prediction.UserLexicon
import com.wasimaster.wmkeyboard.core.prediction.WordChecker
import com.wasimaster.wmkeyboard.core.transliteration.BengaliPhoneticIndex
import java.lang.Character.UnicodeScript
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** One language of the system spell checker: a word list with a speller beside it (#1833). */
class SpellLanguageEngineTest {

    /** A speller that is too slow for the keyboard's own question, as a cold GiellaLT archive is. */
    private class SlowChecker(
        private val words: Set<String>,
        private val spellings: List<String> = emptyList(),
    ) : WordChecker {
        override fun accepts(word: String): Boolean = false
        override fun acceptsWaiting(word: String): Boolean = word in words
        override fun suggestions(word: String, limit: Int): List<String> = spellings.take(limit)
    }

    /** "eggyüt" for "együtt" is the kind of misspelling a counted list picks up. */
    private val words = listOf("számítógép" to 9_000, "egyelőre" to 8_000, "eggyüt" to 500, "együtt" to 20_000)

    private fun hungarian(
        checker: WordChecker,
        lexicon: UserLexicon = UserLexicon(null),
        androidWords: List<String> = emptyList(),
    ): SpellLanguage {
        val engine = SuggestionEngine(PackedTrie.EMPTY, BengaliPhoneticIndex(emptyList()), lexicon).apply {
            englishSources = false
            customDictionary = PackedTrie.of(words)
            primaryLanguageId = "hu"
            systemDictionary = PackedTrie.of(androidWords.map { it to 1 })
        }
        return SpellLanguage(engine, lexicon, checker, setOf(UnicodeScript.LATIN))
    }

    @Test
    fun aFormOnlyTheSpellerKnowsIsRight() {
        val word = "számítógépeinkkel"
        assertEquals(Speller.Verdict.WRONG, hungarian(WordChecker.NONE).judge(word, enginesFirst = false))
        assertEquals(Speller.Verdict.RIGHT, hungarian(SlowChecker(setOf(word))).judge(word, enginesFirst = false))
    }

    @Test
    fun theSpellerOverrulesTheListOnlyWhenAskedTo() {
        val hu = hungarian(SlowChecker(setOf("együtt"), listOf("együtt")))
        assertEquals(Speller.Verdict.RIGHT, hu.judge("eggyüt", enginesFirst = false))
        assertEquals(Speller.Verdict.WRONG, hu.judge("eggyüt", enginesFirst = true))
        val fixes = hu.suggestions("eggyüt", 5, enginesFirst = true)
        assertEquals("együtt", fixes.first())
        // Nothing the speller rejects is offered as the fix.
        assertFalse("egyelőre" in fixes)
    }

    @Test
    fun withoutASpellerTheListStillDecides() {
        val hu = hungarian(WordChecker.NONE)
        assertEquals(Speller.Verdict.RIGHT, hu.judge("eggyüt", enginesFirst = true))
        assertEquals(Speller.Verdict.WRONG, hu.judge("számítógéq", enginesFirst = true))
    }

    @Test
    fun anAbbreviationInThePersonalDictionaryIsRightWithItsStopCutOff() {
        val lexicon = UserLexicon(null).apply { addWord("p.m.") }
        val hu = hungarian(WordChecker.NONE, lexicon, androidWords = listOf("stb.", "wasi"))
        for (word in listOf("p.m", "P.M", "stb", "Wasi")) {
            assertEquals(word, Speller.Verdict.RIGHT, hu.judge(word, enginesFirst = false))
        }
        // The user's words stand where a speller overrules the lists, too.
        val strict = hungarian(SlowChecker(emptySet()), lexicon, androidWords = listOf("stb."))
        assertEquals(Speller.Verdict.RIGHT, strict.judge("p.m", enginesFirst = true))
        assertEquals(Speller.Verdict.RIGHT, strict.judge("stb", enginesFirst = true))
        assertEquals(Speller.Verdict.WRONG, strict.judge("eggyüt", enginesFirst = true))
    }

    @Test
    fun anotherAlphabetIsNotItsBusiness() {
        assertEquals(Speller.Verdict.NO_OPINION, hungarian(WordChecker.NONE).judge("привет", enginesFirst = false))
    }

    @Test
    fun theSpellersBestFixIsNearTheTop() {
        val hu = hungarian(SlowChecker(emptySet(), listOf("villanykörtéitekben")))
        assertTrue("villanykörtéitekben" in hu.suggestions("villanykörtéitekbn", 5, enginesFirst = false).take(2))
    }
}
