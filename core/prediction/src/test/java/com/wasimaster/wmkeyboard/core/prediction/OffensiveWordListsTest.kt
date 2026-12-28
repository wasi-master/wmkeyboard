package com.wasimaster.wmkeyboard.core.prediction

import com.wasimaster.wmkeyboard.core.transliteration.BengaliPhoneticIndex
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** The offensive word lists as the engine holds them: packed, one list a language and no union beside them. */
class OffensiveWordListsTest {

    /** Every shipped list, read as the service reads it. */
    private val shipped: Map<String, Set<String>> =
        File("../../app/src/main/assets/dictionaries/offensive").listFiles { file -> file.name.endsWith(".txt") }!!
            .associate { file ->
                file.name.removeSuffix(".txt") to
                    file.readLines().map { it.trim() }.filterNot { it.isEmpty() || it.startsWith("#") }
                        .mapTo(HashSet()) { it.lowercase() }
            }

    @Test fun aPackedListHoldsWhatTheSetDid() {
        assertTrue(shipped.size > 60)
        for ((language, words) in shipped) {
            val packed = PackedWordSet.of(words)
            assertEquals(language, words.size, packed.size)
            // In order too, Korean and Chinese included, which stay strings.
            assertEquals(language, words.sorted(), packed.toList())
            for (word in words) {
                assertTrue("$language $word", word in packed)
                for (near in listOf(word.dropLast(1), word + "a", word.drop(1), word + "\uFFFF", "\u0001" + word)) {
                    assertEquals("$language $near", near in words, near in packed)
                }
            }
            assertEquals(language, "" in words, "" in packed)
            assertSame(packed, PackedWordSet.of(packed))
        }
    }

    @Test fun aPackedTextReadsBackAsItWas() {
        val texts = listOf(
            "", "a", "abcba", "fück maricón endlösung", "কিবোর্ড", "\u0000\uFFFF\uD83D\uDE00",
            String(CharArray(256) { (it * 7).toChar() }), String(CharArray(257) { (it * 7).toChar() }),
        ) + shipped.values.map { it.joinToString("") }
        for (text in texts) {
            val packed = PackedText.of(text)
            for (i in text.indices) assertEquals(text[i], packed[i])
            assertEquals(text, packed.substring(0, text.length))
            assertEquals(text.drop(1), packed.substring(minOf(1, text.length), text.length))
        }
    }

    private val dutch = PackedTrie.of(listOf("wel" to 5000, "nog" to 4000, "kut" to 300, "huis" to 2000))

    private val english = PackedTrie.of(listOf("house" to 5000, "damn" to 400))

    private fun engine(vararg lists: Pair<String, Set<String>>) =
        SuggestionEngine(english, BengaliPhoneticIndex(emptyList()), UserLexicon(null)).apply {
            primaryLanguageId = "nl"
            englishSources = false
            englishAsSecondary = true
            customDictionary = dutch
            blockOffensiveWords = true
            offensiveByLanguage = mapOf(*lists)
        }

    @Test fun aWordOnAnyListIsHeldBack() {
        val engine = engine("en" to setOf("damn", "wel", "nog"), "nl" to setOf("kut"))
        for (word in listOf("damn", "Damn", "kut")) assertTrue(word, engine.suppresses(word))
        for (word in listOf("house", "huis", "dam", "damned", "")) assertFalse(word, engine.suppresses(word))
        // English's list flags everyday Dutch (#465): a word of Dutch, which does not flag it.
        for (word in listOf("wel", "nog")) assertFalse(word, engine.suppresses(word))
        // A word only its own list knows stays flagged.
        assertTrue(engine("nl" to setOf("wel")).suppresses("wel"))
    }

    @Test fun theListsAreAskedOnlyWhileTheSwitchIsOn() {
        val engine = engine("en" to setOf("damn"))
        engine.blockOffensiveWords = false
        assertFalse(engine.suppresses("damn"))
        engine.blockOffensiveWords = true
        assertTrue(engine.suppresses("damn"))
        engine.offensiveByLanguage = emptyMap()
        assertFalse(engine.suppresses("damn"))
    }
}
