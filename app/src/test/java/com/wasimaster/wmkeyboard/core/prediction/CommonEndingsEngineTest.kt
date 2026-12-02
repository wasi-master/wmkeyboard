package com.wasimaster.wmkeyboard.core.prediction

import com.wasimaster.wmkeyboard.core.transliteration.BengaliPhoneticIndex
import org.junit.Assert.assertEquals
import org.junit.Test

/** [CommonEndings] on the empty strip, beside the larger model's words and the user's own. */
class CommonEndingsEngineTest {

    private val sentence = listOf("I", "love", "you")

    private fun engine(lexicon: UserLexicon): SuggestionEngine =
        SuggestionEngine(Trie(), BengaliPhoneticIndex(emptyList()), lexicon).apply {
            setSentenceContext(sentence)
            largeNextWords = LargeNextWords(sentence, listOf("can", "and"))
        }

    @Test fun iLoveYouOffersTooFirst() {
        val e = engine(UserLexicon(null))
        assertEquals(
            listOf("too", "can", "and"),
            e.suggest("", previousWord = "you", previousWord2 = "love").take(3),
        )
    }

    @Test fun aPhraseTheUserTypedTwiceStillLeads() {
        val lexicon = UserLexicon(null)
        repeat(2) { lexicon.learnTrigram("love", "you", "guys") }
        assertEquals(
            listOf("guys", "too", "can"),
            engine(lexicon).suggest("", previousWord = "you", previousWord2 = "love").take(3),
        )
    }

    @Test fun anotherLanguageGetsNoEnglishEndings() {
        val e = engine(UserLexicon(null)).apply { englishSources = false }
        assertEquals(
            listOf("can", "and"),
            e.suggest("", previousWord = "you", previousWord2 = "love").take(2),
        )
    }
}
