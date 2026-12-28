package com.wasimaster.wmkeyboard.core.prediction

import com.wasimaster.wmkeyboard.core.transliteration.BengaliPhoneticIndex
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Next words counted app by app (#1961). */
class AppNextWordsTest {

    @get:Rule val temp = TemporaryFolder()

    @Test fun aPairCountsFromItsSecondTimeAndOnlyInItsApp() {
        val words = AppNextWords()
        words.record("game", "good", "game")
        assertEquals(emptyList<String>(), words.after("game", "good"))
        words.record("game", "Good", "game")
        assertEquals(listOf("game"), words.after("game", "good"))
        assertEquals(emptyList<String>(), words.after("mail", "good"))
    }

    @Test fun theCommonestLeads() {
        val words = AppNextWords()
        repeat(2) { words.record("mail", "good", "evening") }
        repeat(3) { words.record("mail", "good", "morning") }
        assertEquals(listOf("morning", "evening"), words.after("mail", "good"))
    }

    @Test fun aDeletedWordIsGone() {
        val words = AppNextWords()
        repeat(2) { words.record("mail", "good", "morning") }
        words.forget("morning")
        assertEquals(emptyList<String>(), words.after("mail", "good"))
    }

    @Test fun itIsReadBackFromItsFile() {
        val file = File(temp.root, "app_next_words.json")
        val first = AppNextWords(file)
        repeat(2) { first.record("mail", "good", "morning") }
        first.save()
        assertEquals(listOf("morning"), AppNextWords(file).after("mail", "good"))
    }

    @Test fun theAppsWordsLeadTheStrip() {
        val e = SuggestionEngine(PackedTrie.of(emptyList()), BengaliPhoneticIndex(emptyList()), UserLexicon(null))
        e.englishSources = false
        e.customDictionary = PackedTrie.of(listOf("good" to 9, "game" to 9, "morning" to 9))
        e.appNextWords = { previous -> if (previous == "good") listOf("game") else emptyList() }
        val offered = e.suggest("", previousWord = "good")
        assertTrue(offered.toString(), offered.firstOrNull() == "game")
    }
}
