package com.wasimaster.wmkeyboard.core.gesture.latinime

import com.wasimaster.wmkeyboard.core.prediction.LexiconTrie
import com.wasimaster.wmkeyboard.core.prediction.TrieWalker
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.ref.WeakReference

class SeenWalkersTest {

    /** An export of the learned words, as the engine hands one over: the root and nothing under it. */
    private fun learned(handle: Long, version: Long): TrieWalker = LexiconTrie.of(
        handle,
        arrayOf(IntArray(2), CharArray(0), IntArray(0), IntArray(1), IntArray(1), BooleanArray(1), longArrayOf(version)),
    )

    /** A second list, which is known by being the same object. */
    private class ListWalker(private val words: TrieWalker) : TrieWalker by words

    @Test
    fun theLearnedWordsMadeAgainAreTheSameWords() {
        val list = ListWalker(learned(1, 1))
        val seen = SeenWalkers(listOf(learned(7, 3), list))
        assertTrue(seen.matches(listOf(learned(7, 3), list)))
        assertFalse("a word learned since", seen.matches(listOf(learned(7, 4), list)))
        assertFalse("another lexicon", seen.matches(listOf(learned(8, 3), list)))
        assertFalse("another list", seen.matches(listOf(learned(7, 3), ListWalker(learned(1, 1)))))
        assertFalse("the other way round", seen.matches(listOf(list, learned(7, 3))))
        assertFalse("one gone", seen.matches(listOf(learned(7, 3))))
        assertFalse("nothing read yet", SeenWalkers().matches(listOf(list)))
        assertTrue(SeenWalkers().matches(emptyList()))
    }

    @Test
    fun whatWasReadIsNotKept() {
        var words: TrieWalker? = learned(7, 3)
        var list: TrieWalker? = ListWalker(learned(1, 1))
        val gone = listOf(WeakReference(words), WeakReference(list))
        val seen = SeenWalkers(listOfNotNull(words, list))
        words = null
        list = null
        for (attempt in 1..50) {
            if (gone.all { it.get() == null }) break
            System.gc()
            Thread.sleep(20)
        }
        gone.forEach { assertNull(it.get()) }
        assertFalse(seen.matches(listOf(learned(7, 3), ListWalker(learned(1, 1)))))
    }
}
