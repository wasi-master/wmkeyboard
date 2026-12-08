package com.wasimaster.wmkeyboard.core.input.composer

import org.junit.Assert.assertEquals
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PinyinRerankerTest {
    @After
    fun resetContext() {
        CjkContext.clear()
        PinyinReranker.clear()
    }

    @Test
    fun modelRequiresWrittenTextBeforeTheReading() {
        val candidates = listOf("期", "其")
        for (left in listOf("", " ", "！…")) {
            CjkContext.fromField(left)
            assertNull(PinyinReranker.request(PinyinComposer, "qi", candidates, modelText = candidates::get))
        }
        CjkContext.fromField("上文。")
        val request = requireNotNull(
            PinyinReranker.request(PinyinComposer, "qi", candidates, modelText = candidates::get),
        )
        assertEquals("上文。", request.context)
    }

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
    fun fusionLeavesUnscoredSlotsInPlace() {
        CjkContext.fromField("上文")
        val composer = PinyinComposer
        val buffer = "xian"
        val candidates = listOf("西安", "西", "先安")
        val request = requireNotNull(PinyinReranker.request(composer, buffer, candidates) { index ->
            if (index == 1) null else candidates[index]
        })
        assertEquals(listOf(0, 2), request.indices)
        try {
            assertTrue(PinyinReranker.accept(request, floatArrayOf(-4f, -1f)))
            assertEquals(listOf("先安", "西", "西安"), PinyinReranker.reorder(composer, buffer, candidates))
            assertEquals(candidates, PinyinReranker.reorder(composer, "xi", candidates))
            CjkContext.fromField("后来")
            assertEquals(candidates, PinyinReranker.reorder(composer, buffer, candidates))
        } finally {
            PinyinReranker.clear()
        }
    }

    @Test
    fun fusionCanMoveSeveralCandidatesWhileKeepingTheProtectedLeader() {
        CjkContext.fromField("前文")
        val candidates = listOf("甲", "乙", "丙", "丁", "戊")
        val request = requireNotNull(PinyinReranker.request(
            PinyinComposer, "a", candidates, keepLeader = true,
        ) { candidates[it] })
        assertTrue(PinyinReranker.accept(request, floatArrayOf(-10f, -5f, -2f, -1.6f, Float.NaN)))
        assertEquals(listOf("甲", "丙", "丁", "乙", "戊"), PinyinReranker.reorder(PinyinComposer, "a", candidates))
    }

    @Test
    fun aSmallModelAdvantageCannotOverrideAConfidentDecoder() {
        CjkContext.fromField("前文")
        val candidates = listOf("甲", "乙")
        val scores = floatArrayOf(-2.8f, -2f)
        val confident = requireNotNull(PinyinReranker.request(
            PinyinComposer, "a", candidates, decoderScore = { if (it == 0) 3.0 else 0.0 },
        ) { candidates[it] })
        assertFalse(PinyinReranker.accept(confident, scores))
        val close = requireNotNull(PinyinReranker.request(PinyinComposer, "a", candidates) { candidates[it] })
        assertTrue(PinyinReranker.accept(close, scores))
    }

    @Test
    fun contextCanPromoteARepairWithoutChangingDecoderIndices() {
        CjkContext.fromField("我想喝")
        val composer = PinyinComposer
        val candidates = listOf("咖里")
        val repair = PinyinCorrection.TapRepair("咖啡", "ka'fei", 1.5, 0.9, wholeWord = true)
        val request = requireNotNull(PinyinReranker.request(
            composer, "kali", candidates, repairs = listOf(repair),
        ) { candidates[it] })
        assertEquals(listOf("咖里", "咖啡"), request.texts)
        assertFalse(PinyinReranker.accept(request, floatArrayOf(-3f, -2f)))
        assertTrue(PinyinReranker.accept(request, floatArrayOf(-5f, -2f)))
        assertEquals(repair, PinyinReranker.promotedRepair(request))
        assertEquals(candidates, PinyinReranker.reorder(composer, "kali", candidates))
        CjkContext.fromField("换个话题")
        assertNull(PinyinReranker.promotedRepair(request))
    }

    @Test
    fun repairsCannotDisplaceALearnedLeaderOrCommitAnUnfinishedReading() {
        CjkContext.fromField("前文")
        val candidates = listOf("管理")
        val repair = PinyinCorrection.TapRepair("惯例", "guan'li", 2.0, 0.8, wholeWord = true)
        assertNull(PinyinReranker.request(
            PinyinComposer, "grli", candidates, keepLeader = true, repairs = listOf(repair),
        ) { candidates[it] })
        assertNull(PinyinReranker.request(
            PinyinComposer, "grlim", candidates, repairs = listOf(repair.copy(complete = false)),
        ) { candidates[it] })
    }

    @Test
    fun comparisonLimitCanReserveOneSlotForAnAlternateReading() {
        CjkContext.fromField("上文")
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
