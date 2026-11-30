package com.wasimaster.wmkeyboard.core.prediction

import com.wasimaster.wmkeyboard.core.transliteration.BengaliPhoneticIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** A name typed in small letters takes the capitals the user's contacts write it with. */
class ContactCapitalsTest {

    private fun engine(
        vararg names: String,
        lexicon: UserLexicon = UserLexicon(null),
    ): SuggestionEngine {
        val list = Trie().apply {
            insert("will", 7000)
            insert("mark", 3500)
        }
        return SuggestionEngine(list, BengaliPhoneticIndex(emptyList()), lexicon).apply {
            contacts = ContactNames.fromNames(names.toList(), withCapitals = true)
        }
    }

    @Test fun aNameTakesItsCapitals() {
        val e = engine("Zayd McKay")
        assertEquals("Zayd", e.decideCorrection("zayd").apply)
        assertEquals("McKay", e.decideCorrection("mckay").apply)
    }

    @Test fun aCapitalTheUserTypedIsLeftAlone() {
        val e = engine("Zayd McKay")
        assertNull(e.decideCorrection("Zayd").apply)
        assertNull(e.decideCorrection("Mckay").apply)
        assertNull(e.decideCorrection("MCKAY").apply)
    }

    @Test fun aWordAListSpellsInSmallLettersStaysSmall() {
        val e = engine("Will Smith", "Mark Jones")
        assertNull(e.decideCorrection("will").apply)
        assertNull(e.decideCorrection("mark").apply)
        assertEquals("Smith", e.decideCorrection("smith").apply)
    }

    @Test fun anotherLanguagesListCountsToo() {
        val e = engine("Rosa Gift")
        e.secondaryDictionaries = listOf(
            SecondaryDictionary("es", PackedTrie.of(listOf("rosa" to 100))),
        )
        assertNull(e.decideCorrection("rosa").apply)
        assertEquals("Gift", e.decideCorrection("gift").apply)
    }

    @Test fun androidsDictionaryKeepsItsSmallLetters() {
        val e = engine("Zayd McKay")
        e.systemDictionary = PackedTrie.of(listOf("zayd" to 250))
        assertNull(e.decideCorrection("zayd").apply)
    }

    @Test fun androidsCapitalComesBeforeAContacts() {
        val e = engine("Ann Mckay")
        e.systemDictionary = PackedTrie.of(listOf("mckay" to 250))
        e.systemWordCases = mapOf("mckay" to "McKay")
        assertEquals("McKay", e.decideCorrection("mckay").apply)
    }

    @Test fun aSpellingAddedInSmallLettersWins() {
        val lexicon = UserLexicon(null)
        lexicon.addWord("zayd")
        assertNull(engine("Zayd McKay", lexicon = lexicon).decideCorrection("zayd").apply)
    }

    @Test fun theUsersOwnCapitalsWinWhereTheyDiffer() {
        val lexicon = UserLexicon(null)
        repeat(5) { lexicon.learnWord("MacKay", caseEvidence = true) }
        repeat(5) { lexicon.learnWord("Zayd", caseEvidence = true) }
        val e = engine("Zayd Mackay", lexicon = lexicon)
        // Their own spelling is not the contact's, and neither is forced.
        assertNull(e.decideCorrection("mackay").apply)
        // Where the two agree, the name keeps getting its capital.
        assertEquals("Zayd", e.decideCorrection("zayd").apply)
    }

    @Test fun aNameTakenBackStaysBackHoweverItIsSaved() {
        val e = engine("Ann McKay", "Bob McKay", "Cy Mckay")
        assertEquals("McKay", e.decideCorrection("mckay").apply)
        e.rejectCorrection("mckay", "Mckay")
        assertNull(e.decideCorrection("mckay").apply)
    }

    @Test fun theSwitchesTurnItOff() {
        val e = engine("Zayd McKay")
        e.dictionaryCapitalsEnabled = false
        assertNull(e.decideCorrection("mckay").apply)
        e.dictionaryCapitalsEnabled = true
        e.contactCapitalsEnabled = false
        assertNull(e.decideCorrection("mckay").apply)
        e.contactCapitalsEnabled = true
        e.contacts = ContactNames.EMPTY
        assertNull(e.decideCorrection("mckay").apply)
    }

    @Test fun aTurkishNameKeepsItsOwnLetterI() {
        val e = engine("İsmail Işıl", "Irmak")
        e.primaryLanguageId = "tr"
        assertEquals("İsmail", e.decideCorrection("ismail").apply)
        assertEquals("Işıl", e.decideCorrection("ışıl").apply)
        // Dotted and dotless are two letters: "irmak" is not this name.
        assertNull(e.decideCorrection("irmak").apply)
        assertEquals("Irmak", e.decideCorrection("ırmak").apply)
    }
}
