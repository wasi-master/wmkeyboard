package com.wasimaster.wmkeyboard.core.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LongClipTest {

    private val second = 16_000

    /** [seconds] of something loud enough to be speech, quiet between [pauses]' bounds (in samples). */
    private fun speech(seconds: Int, vararg pauses: IntRange) = FloatArray(seconds * second) { i ->
        if (pauses.any { i in it }) 0f else if (i % 2 == 0) 0.2f else -0.2f
    }

    @Test fun aClipThatFitsGoesThroughWhole() {
        val pcm = speech(30)
        val heard = ArrayList<FloatArray>()
        assertEquals("text ", LongClip.transcribe(pcm, 30 * second) { heard += it; "text " })
        assertTrue(heard.single() === pcm)
    }

    @Test fun aLongerOneIsCutAtThePauseAndNothingIsLost() {
        val pause = 28 * second until 28 * second + 3_200
        val sizes = ArrayList<Int>()
        val text = LongClip.transcribe(speech(50, pause), 30 * second) { sizes += it.size; "part${sizes.size} " }
        assertEquals("part1 part2", text)
        assertEquals(50 * second, sizes.sum())
        assertTrue(sizes.first() in pause)
        assertTrue(sizes.all { it <= 30 * second })
    }

    @Test fun aSilentPieceIsNeverTranscribed() {
        var calls = 0
        val text = LongClip.transcribe(speech(60, 29 * second until 60 * second), 30 * second) { calls++; "said" }
        assertEquals("said", text)
        assertEquals(1, calls)
    }
}
