package com.wasimaster.wmkeyboard.core.prediction

import com.wasimaster.wmkeyboard.core.transliteration.BengaliPhoneticIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

/** The apostrophe repairs leave out a contraction on Never suggest, as French elisions do (#1669). */
class NeverSuggestRepairsTest {

    private fun engine(): SuggestionEngine {
        val e = SuggestionEngine(PackedTrie.EMPTY, BengaliPhoneticIndex(emptyList()), UserLexicon(null))
        e.customDictionary = PackedTrie.of(
            listOf(
                "i" to 90_000, "id" to 900, "i'd" to 5_000, "done" to 9_000, "don't" to 8_000,
                "hell" to 700, "he'll" to 3_000,
            ),
        )
        e.primaryLanguageId = "en"
        return e
    }

    @Test fun aBlockedContractionIsNotPutIn() {
        val e = engine()
        assertEquals("don't", e.elide("dont"))
        assertEquals("Don't", e.elide("Dont"))
        e.blacklist = setOf("don't")
        assertNull(e.elide("dont"))
        assertNull(e.elide("Dont"))
        assertFalse("don't" in e.suggest("dont", previousWord = null).map { it.lowercase() })
    }

    @Test fun theWordTypedStandsAndIsNotCorrectedToAnother() {
        val e = engine().apply { blacklist = setOf("don't") }
        assertNull(e.decideCorrection("dont").apply)
    }

    @Test fun aPatternHidesAContractionToo() {
        val e = engine().apply { blacklist = setOf("/.*n't/") }
        assertNull(e.elide("dont"))
        assertNull(e.decideCorrection("dont").apply)
    }

    @Test fun aBlockedOfferIsNotMade() {
        val e = engine()
        assertEquals("I'd", e.apostropheOffer("id"))
        e.blacklist = setOf("i'd")
        assertNull(e.apostropheOffer("id"))
    }

    @Test fun theLoneIStillTakesItsCapital() {
        // Never suggest is about the word, and this only changes its case.
        val e = engine().apply { blacklist = setOf("i") }
        assertEquals("I", e.elide("i"))
    }

    @Test fun aGlideLeavesOutTheContractionsItWouldHaveLedWith() {
        val e = engine()
        assertEquals("he'll", e.leadingContraction("hell", WordContext.SENTENCE_START))
        assertEquals("he'll", e.declaredContraction("hell"))
        e.blacklist = setOf("he'll")
        assertNull(e.leadingContraction("hell", WordContext.SENTENCE_START))
        assertNull(e.declaredContraction("hell"))
        assertEquals("don't", e.declaredContraction("dont"))
    }

    @Test fun aWordBlockedInOneSpellingIsBlockedInTheOther() {
        // বাড়ি with ড় as one character, which a layout types, and as two,
        // which the word lists hold.
        val typed = "বাড়ি"
        val listed = "বাড়ি"
        for ((entry, word) in listOf(typed to listed, listed to typed)) {
            val e = engine().apply { blacklist = setOf(entry) }
            assertEquals(true, e.suppresses(word))
            assertEquals(false, e.suppresses("বাডি"))
        }
    }
}
