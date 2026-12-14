package com.wasimaster.wmkeyboard.core.prediction

import com.wasimaster.wmkeyboard.core.transliteration.BengaliPhoneticIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Only the other languages' words on the strip (#1685). */
class OwnWordsHiddenTest {

    private fun vietnamese(lexicon: UserLexicon = UserLexicon(null)) =
        SuggestionEngine(PackedTrie.EMPTY, BengaliPhoneticIndex(emptyList()), lexicon).apply {
            englishSources = false
            primaryLanguageId = "vi"
            customDictionary = PackedTrie.of(listOf("thanh" to 9_000, "tháng" to 8_000, "thang" to 500))
            secondaryDictionaries = listOf(
                SecondaryDictionary("en", PackedTrie.of(listOf("thank" to 9_000, "than" to 8_000))),
            )
        }

    @Test fun theOtherLanguagesWordsAreAllThatIsLeft() {
        val engine = vietnamese()
        assertTrue("thanh" in engine.suggest("tha", previousWord = null))

        engine.ownWordsHidden = true
        val strip = engine.suggest("tha", previousWord = null)
        assertTrue("thank" in strip)
        assertFalse("thanh" in strip)
        assertFalse("tháng" in strip)
    }

    @Test fun aWordAddedByHandStays() {
        val lexicon = UserLexicon(null).apply { addWord("thachsanh") }
        val engine = vietnamese(lexicon).apply { ownWordsHidden = true }
        assertTrue("thachsanh" in engine.suggest("thach", previousWord = null))
    }

    @Test fun theListStillKnowsItsWords() {
        val engine = vietnamese().apply { ownWordsHidden = true }
        assertTrue(engine.isKnownWord("thanh"))
        assertEquals(null, engine.shouldAutocorrect("thanh"))
    }
}
