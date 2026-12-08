package com.wasimaster.wmkeyboard.ime

import org.junit.Assert.assertEquals
import org.junit.Test

class ConversionCandidateOrderTest {
    @Test fun correctionsKeepTheirAnchorsOnTheStripAndInTheGrid() {
        val candidates = listOf("雅亿", "压抑", "同意", "用于", "同一", "统一", "用途")
        val order = ConversionCandidateOrder(
            emptyList(), emptySet(),
            listOf(2 to listOf("容易"), 3 to listOf("yay"), 5 to listOf("损益", "诧异")),
        )
        val expected = listOf("雅亿", "压抑", "容易", "同意", "yay", "用于", "同一", "损益", "诧异", "统一", "用途")
        assertEquals(expected, order.into(candidates))
        assertEquals(expected.take(9), order.into(candidates.take(5)))
        assertEquals(listOf(0, 1, -1, 2, -1, 3, 4, -1, -1, 5, 6), expected.indices.map(order::composerIndex))
    }

    @Test fun movingAnExistingCorrectionPreservesTheOtherCandidateIndices() {
        val order = ConversionCandidateOrder(
            moved = listOf(2), movedWords = setOf("修正"),
            insertions = listOf(1 to listOf("修正"), 3 to listOf("word")),
        )
        val result = order.into(listOf("首选", "第二", "修正", "末项"))
        assertEquals(listOf("首选", "修正", "第二", "word", "末项"), result)
        assertEquals(listOf(0, -1, 1, -1, 3), result.indices.map(order::composerIndex))
    }
}
