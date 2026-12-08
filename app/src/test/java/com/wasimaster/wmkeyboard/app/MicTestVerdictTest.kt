package com.wasimaster.wmkeyboard.app

import kotlin.math.PI
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Test

// #1722: what Test the microphone says about a clip.
class MicTestVerdictTest {

    private fun tone(amplitude: Float, seconds: Int = 1) =
        FloatArray(16_000 * seconds) { amplitude * sin(2 * PI * 440 * it / 16_000).toFloat() }

    @Test fun silenceIsSilent() {
        assertEquals(MicTestVerdict.Kind.SILENT, MicTestVerdict.of(FloatArray(16_000)).kind)
        assertEquals(MicTestVerdict.Kind.SILENT, MicTestVerdict.of(FloatArray(0)).kind)
    }

    @Test fun ordinarySpeechLevelIsGood() {
        val verdict = MicTestVerdict.of(tone(0.2f))
        assertEquals(MicTestVerdict.Kind.GOOD, verdict.kind)
        // A sine's RMS is 3 dB under its peak: 0.2 peaks at -14 dB.
        assertEquals(-14, verdict.peakDb)
        assertEquals(-17, verdict.speechDb)
    }

    @Test fun aWhisperIsQuietAndFullScaleClips() {
        assertEquals(MicTestVerdict.Kind.QUIET, MicTestVerdict.of(tone(0.02f)).kind)
        assertEquals(MicTestVerdict.Kind.CLIPPING, MicTestVerdict.of(tone(1f)).kind)
    }
}
