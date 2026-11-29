package com.wasimaster.wmkeyboard.core.prediction

import com.wasimaster.wmkeyboard.core.transliteration.BengaliPhoneticIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The close forms of a word a glide finished early, beside the next words (#1587). */
class WordFormsTest {

    private fun forms(word: String, vararg forms: String) {
        for (form in forms) assertTrue("$form of $word", WordForms.isFormOf(form, word, english = true))
    }

    private fun notForms(word: String, vararg others: String) {
        for (other in others) assertFalse("$other of $word", WordForms.isFormOf(other, word, english = true))
    }

    @Test
    fun englishEndingsAreForms() {
        forms("dictionary", "dictionaries", "dictionary's", "dictionary’s")
        forms("walk", "walks", "walked", "walking", "walker")
        forms("make", "makes", "making", "maker")
        forms("stop", "stopped", "stopping")
        forms("happy", "happier", "happily")
        forms("box", "boxes")
    }

    @Test
    fun neighboursThatAreOtherWordsAreNot() {
        notForms("dictionary", "dictionary", "diction", "dictionnaire")
        notForms("walk", "wall", "walls", "walkway")
        notForms("car", "card", "cart", "care")
        notForms("some", "something", "somehow")
        notForms("make", "makeup", "maki")
    }

    @Test
    fun elsewhereAShortEndingIsOne() {
        assertTrue(WordForms.isFormOf("casas", "casa", english = false))
        assertTrue(WordForms.isFormOf("huset", "hus", english = false))
        assertFalse(WordForms.isFormOf("casamento", "casa", english = false))
        assertFalse(WordForms.isFormOf("casi", "casa", english = false))
    }

    @Test
    fun theEngineOffersTheListedFormsAndNothingLooser() {
        val list = Trie().apply {
            insert("dictionary", 2_037)
            insert("diction", 400)
            insert("dictionaries", 120)
            insert("dictionary's", 40)
            insert("dictate", 196)
        }
        val engine = SuggestionEngine(list, BengaliPhoneticIndex(emptyList()), UserLexicon(null))
            .apply { englishSources = true }
        assertEquals(listOf("dictionaries", "dictionary's"), engine.glideForms("dictionary", 3))
        assertEquals(listOf("dictionaries"), engine.glideForms("Dictionary", 1))
        assertTrue(engine.glideForms("", 3).isEmpty())
    }
}
