package com.wasimaster.wmkeyboard.core.prediction

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The word pairs a settled run teaches, context words included (#1729). */
class GramRunTest {

    private class Recorder : GramRun.Sink {
        val learned = ArrayList<String>()

        override fun bigram(first: String, second: String) {
            learned += "2 $first $second"
        }

        override fun trigram(first: String, second: String, third: String) {
            learned += "3 $first $second $third"
        }

        override fun skip1(first: String, third: String) {
            learned += "s1 $first $third"
        }

        override fun skip2(first: String, fourth: String) {
            learned += "s2 $first $fourth"
        }
    }

    @Test
    fun aPlainRunTeachesWhatTypingAlwaysTaught() {
        val sink = Recorder()
        val run = GramRun(sink)
        listOf("went", "to", "the", "store").forEach(run::add)
        assertEquals(
            listOf(
                "2 went to",
                "2 to the", "3 went to the", "s1 went the",
                "2 the store", "3 to the store", "s1 to store", "s2 went store",
            ),
            sink.learned,
        )
    }

    /**
     * "went to tge store and", "tge" fixed to "the" after "store and" had
     * settled: the fix pairs with the words after it, and the pair between
     * those two is not counted a second time.
     */
    @Test
    fun aFixedWordPairsWithTheWordsAfterItThatAlreadySettled() {
        val sink = Recorder()
        val run = GramRun(sink)
        run.add("went")
        run.add("to")
        run.add("the")
        run.follow(listOf("store", "and"))
        assertTrue("2 the store" in sink.learned)
        assertTrue("3 to the store" in sink.learned)
        assertTrue("3 the store and" in sink.learned)
        assertTrue("s2 to and" in sink.learned)
        assertFalse("2 store and" in sink.learned)
    }

    @Test
    fun wordsInFrontThatSettledStartTheNextWordsPairsOnly() {
        val sink = Recorder()
        val run = GramRun(sink)
        run.seed(listOf("the", "store", "and"))
        run.add("milk")
        assertEquals(listOf("2 and milk", "3 store and milk", "s1 store milk", "s2 the milk"), sink.learned)
    }

    @Test
    fun aBreakStopsThePairs() {
        val sink = Recorder()
        val run = GramRun(sink)
        run.add("went")
        run.reset()
        run.add("milk")
        assertTrue(sink.learned.isEmpty())
    }
}
