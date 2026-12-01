package com.wasimaster.wmkeyboard.core.prediction

import java.io.File
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** [LearnedStores], how an open settings page hears that the keyboard saved (#1359). */
class LearnedStoresTest {

    @get:Rule
    val temp = TemporaryFolder()

    private fun file(name: String): File = File(temp.root, "learning/$name")

    @Test
    fun aWordForgottenInOneCopyIsGoneForWhoeverReadsOnTheSignal() {
        val file = file("user_lexicon.json")
        val keyboard = UserLexicon(file)
        keyboard.addWord("Toolbar")
        keyboard.addWord("zebra")
        keyboard.save()
        val page = UserLexicon(file)
        assertTrue(page.contains("toolbar"))

        val seen = LearnedStores.words.value
        keyboard.forget("Toolbar")
        // In memory only so far, so there is nothing new to read yet.
        assertEquals(seen, LearnedStores.words.value)
        assertTrue(UserLexicon(file).contains("toolbar"))

        keyboard.save()
        assertEquals(seen + 1, LearnedStores.words.value)
        val again = UserLexicon(file)
        assertFalse(again.contains("toolbar"))
        assertTrue(again.contains("zebra"))
    }

    @Test
    fun learningMovesNothingUntilItIsSavedAndASaveOfNothingNewNeverDoes() {
        val lexicon = UserLexicon(file("user_lexicon.json"))
        val start = LearnedStores.words.value
        repeat(50) { lexicon.learnWord("hello") }
        assertEquals(start, LearnedStores.words.value)
        lexicon.save()
        lexicon.save()
        assertEquals(start + 1, LearnedStores.words.value)
    }

    @Test
    fun ranksCountAsWords() {
        val ranks = WordRanks(file("word_ranks.json"))
        val words = LearnedStores.words.value
        val corrections = LearnedStores.corrections.value
        ranks.set("hello", 2)
        ranks.save()
        ranks.save()
        assertEquals(words + 1, LearnedStores.words.value)
        assertEquals(corrections, LearnedStores.corrections.value)
    }

    @Test
    fun bothCorrectionFilesCountAsCorrections() {
        val memory = CorrectionMemory(file("learned.json"))
        val stats = CorrectionStats(file("correction_stats.json"))
        val words = LearnedStores.words.value
        val start = LearnedStores.corrections.value
        memory.setPair("recieve", "receive", CorrectionMemory.APPLY_AT)
        memory.save()
        assertEquals(start + 1, LearnedStores.corrections.value)
        stats.recordRevert("teh", "the")
        stats.save()
        assertEquals(start + 2, LearnedStores.corrections.value)
        assertEquals(words, LearnedStores.words.value)
    }

    @Test
    fun aPageIsFollowingOnlyWhileItCollects() = runBlocking {
        assertFalse(LearnedStores.wordsFollowed)
        val page = launch(start = CoroutineStart.UNDISPATCHED) { LearnedStores.words.collect { } }
        assertTrue(LearnedStores.wordsFollowed)
        assertFalse(LearnedStores.correctionsFollowed)
        page.cancelAndJoin()
        assertFalse(LearnedStores.wordsFollowed)
    }
}
