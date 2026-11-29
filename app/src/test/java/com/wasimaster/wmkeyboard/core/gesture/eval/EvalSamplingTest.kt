package com.wasimaster.wmkeyboard.core.gesture.eval

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pinning the sampling list keeps an eval's cases fixed across dictionaries (#837). */
class EvalSamplingTest {

    private val words = listOf("the", "of", "and", "something", "together", "different", "people", "between")

    private fun list(freqs: List<Int>): List<Pair<String, Int>> = words.zip(freqs)

    private fun file(entries: List<Pair<String, Int>>): File =
        File.createTempFile("eval-sample", ".txt").apply {
            deleteOnExit()
            writeText(entries.joinToString("\n") { (w, f) -> "$w $f" })
        }

    private fun cases(sampled: List<Pair<String, Int>>): List<String> =
        DuetCorpus(SEED).generate(sampled, SwipeCorpus.Noise.TYPICAL, 40).map { it.intended }

    @Test
    fun `unset, the dictionary under test is the sampling list`() {
        val before = list(listOf(5000, 4000, 3000, 2000, 1000, 500, 200, 100))
        assertEquals(before, EvalSampling.entries(before) { null })
    }

    @Test
    fun `a pinned list draws the same cases whatever the dictionary's frequencies`() {
        val before = list(listOf(5000, 4000, 3000, 2000, 1000, 500, 200, 100))
        val after = list(listOf(100, 200, 500, 1000, 2000, 3000, 4000, 5000))
        // Without a pin the rescale changes the exam itself.
        assertNotEquals(cases(before), cases(after))
        val pinned = file(before).path
        val env: (String) -> String? = { if (it == EvalSampling.ENV) pinned else null }
        assertEquals(cases(EvalSampling.entries(before, env)), cases(EvalSampling.entries(after, env)))
    }

    private fun steady(sampled: List<Pair<String, Int>>): List<SwipeCorpus.Case> =
        SwipeCorpus.steady(sampled, SwipeCorpus.Noise.TYPICAL, 400, SEED)

    @Test
    fun `steady cases keep every stroke whose word an edit left in the list`() {
        val before = list(listOf(5000, 4000, 3000, 2000, 1000, 500, 200, 100))
        val gone = "together"
        val old = steady(before)
        val new = steady(before.filter { it.first != gone }.reversed())
        assertTrue("$gone was never drawn", old.any { it.intended == gone })
        // Word, stroke and timing alike, whatever came before it.
        for ((was, now) in old.zip(new)) {
            if (was.intended == gone) assertNotEquals(gone, now.intended) else assertEquals(was, now)
        }
        // One stream read against the running total makes no such promise.
        val loose = { sampled: List<Pair<String, Int>> ->
            SwipeCorpus(SEED).generate(sampled, SwipeCorpus.Noise.TYPICAL, 400).map { it.intended }
        }
        val moved = loose(before).zip(loose(before.filter { it.first != gone }))
            .count { (was, now) -> was != gone && was != now }
        assertTrue("only $gone's own cases moved", moved > 0)
    }

    @Test
    fun `steady draws come out in proportion to the frequencies`() {
        val entries = list(listOf(5000, 4000, 3000, 2000, 1000, 500, 200, 100))
        val total = entries.sumOf { it.second }.toDouble()
        val draw = EvalSampling.SteadyDraw(entries)
        val drawn = (0L until DRAWS).groupingBy { draw.word(it) }.eachCount()
        for ((word, frequency) in entries) {
            assertEquals(word, frequency / total, (drawn[word] ?: 0) / DRAWS.toDouble(), 0.015)
        }
    }

    private companion object {
        const val DRAWS = 20_000L
        const val SEED = 5L
    }
}
