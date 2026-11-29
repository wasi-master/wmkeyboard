package com.wasimaster.wmkeyboard.core.localllm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NextWordModelTest {

    @Test
    fun wordsKeepTheLibrarysOrder() {
        assertEquals(listOf("could", "had", "don't"), NextWordModel.parse("could\nhad\ndon't\n".toByteArray()))
    }

    @Test
    fun noAnswerIsNoWords() {
        assertTrue(NextWordModel.parse(null).isEmpty())
        assertTrue(NextWordModel.parse(ByteArray(0)).isEmpty())
    }
}
