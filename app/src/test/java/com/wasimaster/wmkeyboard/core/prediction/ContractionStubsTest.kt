package com.wasimaster.wmkeyboard.core.prediction

import com.wasimaster.wmkeyboard.core.transliteration.BengaliPhoneticIndex
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * `that'`, cut from *that's*, was offered for `that` in Italian (#240). The
 * counts are the `it_full` list's.
 */
class ContractionStubsTest {

    private val italian = listOf(
        "che" to 5_000_000, "that" to 2_958, "thatcher" to 892, "that'" to 848, "thatch" to 55,
        "po" to 282_817, "po'" to 13_905, "dell'" to 238_490, "dell" to 1_000,
    )

    private fun engine(
        langId: String,
        words: List<Pair<String, Int>> = italian,
        lexicon: UserLexicon = UserLexicon(null),
    ): SuggestionEngine =
        SuggestionEngine(PackedTrie.EMPTY, BengaliPhoneticIndex(emptyList()), lexicon).apply {
            englishSources = false
            customDictionary = PackedTrie.of(words)
            primaryLanguageId = langId
        }

    private fun SuggestionEngine.offered(typed: String) = suggest(typed, previousWord = null, limit = 8)

    @Test
    fun `only the closed list is a half`() {
        for (word in listOf("that'", "That'", "that’", "you'", "there'", "didn'", "wouldn'")) {
            assertTrue(word, ContractionStubs.isStub(word))
        }
        val words = listOf(
            "po'", "mo'", "di'", "fa'", "va'", "sta'", "be'", "l'", "un'", "dell'", "c'", "qu'", "jusqu'",
            "perche'", "citta'", "girls'", "goin'", "ol'", "don'", "can'", "let'", "we'", "he'", "ma'", "o'", "i'",
            "that", "that's", "'", "",
        )
        for (word in words) assertFalse(word, ContractionStubs.isStub(word))
    }

    @Test
    fun `the half is not offered in Italian or French`() {
        for (langId in listOf("it", "fr")) {
            val offered = engine(langId).offered("that")
            assertFalse("$langId $offered", "that'" in offered)
            assertTrue("$langId $offered", "thatcher" in offered)
        }
    }

    @Test
    fun `words that do end in an apostrophe stay`() {
        val e = engine("it")
        assertTrue("po'" in e.offered("po"))
        assertTrue("dell'" in e.offered("dell"))
    }

    @Test
    fun `nor with the list as a second language`() {
        val english = Trie().apply {
            insert("that", 9_000)
            insert("thatcher", 100)
        }
        val e = SuggestionEngine(english, BengaliPhoneticIndex(emptyList()), UserLexicon(null)).apply {
            primaryLanguageId = "en"
            secondaryDictionaries = listOf(SecondaryDictionary("it", PackedTrie.of(italian)))
        }
        assertFalse("that'" in e.offered("that"))
        // Another language's list holds it too: no one has read that list.
        e.secondaryDictionaries = e.secondaryDictionaries +
            SecondaryDictionary("es", PackedTrie.of(listOf("que" to 9_000, "that'" to 900)))
        assertTrue("that'" in e.offered("that"))
    }

    @Test
    fun `a language whose list was not read keeps its words`() {
        assertTrue("that'" in engine("es").offered("that"))
    }

    @Test
    fun `the user's own word stays`() {
        val added = engine("it", lexicon = UserLexicon(null).apply { addWord("that'") })
        assertTrue("that'" in added.offered("that"))
        val imported = engine("it").apply { importedHolds = { it == "that'" } }
        assertTrue("that'" in imported.offered("that"))
    }

    @Test
    fun `what was typed stays`() {
        assertTrue("that'" in engine("it").offered("that'"))
    }

    @Test
    fun `space never puts one in`() {
        val e = engine("it", words = listOf("che" to 5_000_000, "wouldn'" to 50_000))
        assertNotEquals("wouldn'", e.shouldAutocorrect("wouldn"))
    }
}
