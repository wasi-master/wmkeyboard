package com.wasimaster.wmkeyboard.core.input.composer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PinyinRerankerTest {
    @Test
    fun concatenatedReadingsDoNotHideDifferentSyllableSplits() {
        val graph = Lattice.Graph(
            intArrayOf(0, 3, 4, 6),
            arrayOf(
                listOf(Lattice.Arc(1, "fan"), Lattice.Arc(2, "fang")),
                listOf(Lattice.Arc(3, "gan")),
                listOf(Lattice.Arc(3, "an")),
                emptyList(),
            ),
        )
        assertFalse(PinyinReranker.hasUniqueReading(graph, "fangan", 2))
    }

    @Test
    fun onlyCompleteReadingsCanBeCompared() {
        val graph = Lattice.Graph(
            intArrayOf(0, 2, 4),
            arrayOf(
                listOf(Lattice.Arc(1, "xi"), Lattice.Arc(2, "xian")),
                listOf(Lattice.Arc(2, "an"), Lattice.Arc(2, "ang", penalty = -1.0)),
                emptyList(),
            ),
        )
        assertTrue(PinyinReranker.hasUniqueReading(graph, "xian", 1))
        assertTrue(PinyinReranker.hasUniqueReading(graph, "xian", 2))
        assertFalse(PinyinReranker.hasUniqueReading(graph, "xi", 1))
        assertFalse(PinyinReranker.hasUniqueReading(graph, "xiang", 2))
    }

    @Test
    fun promotionKeepsTheOriginalIndexWhenAPrefixWasSkipped() {
        val composer = PinyinComposer
        val buffer = "xian"
        val candidates = listOf("西安", "西", "先安")
        val request = requireNotNull(PinyinReranker.request(composer, buffer, candidates) { index ->
            if (index == 1) null else candidates[index]
        })
        assertEquals(listOf(0, 2), request.indices)
        try {
            PinyinReranker.accept(request, request.indices[1])
            assertEquals(listOf("先安", "西安", "西"), PinyinReranker.promote(composer, buffer, candidates))
            assertEquals(candidates, PinyinReranker.promote(composer, "xi", candidates))
        } finally {
            PinyinReranker.clear()
        }
    }

    @Test
    fun comparisonLimitCanReserveOneSlotForAnAlternateReading() {
        val texts = (0..20).map { "词" + ('甲'.code + it).toChar() }
        val options = PinyinReranker.Options(candidateLimit = 12)
        val expanded = requireNotNull(PinyinReranker.request(
            PinyinComposer, "cima", texts, options = options,
            alternateReading = { it == 18 },
        ) { texts[it] })
        assertEquals((0..10).toList() + 18, expanded.indices)
        val sameReading = requireNotNull(PinyinReranker.request(
            PinyinComposer, "cima", texts, options = options.copy(includeAlternateReadings = false),
        ) { texts[it].takeUnless { _ -> it == 18 } })
        assertEquals((0..11).toList(), sameReading.indices)
    }
}
