package com.wasimaster.wmkeyboard.core.voice.parakeet

import org.junit.Assert.assertEquals
import org.junit.Test

class ParakeetStreamTest {

    /** A transcriber that says how many samples it was given, and costs [costMs] of clock. */
    private class Fake(var costMs: Long = 0) {
        var clock = 0L
        val passes = ArrayList<Int>()
        fun transcribe(pcm: FloatArray, count: Int): String {
            passes += count
            clock += costMs
            return "n=$count first=${pcm[0]}"
        }
    }

    private fun stream(fake: Fake, max: Int = 1_000_000, step: Int = 100, pace: Int = 3) =
        ParakeetStream(max, fake::transcribe, now = { fake.clock }, minStepSamples = step, paceFactor = pace)

    @Test
    fun `nothing is transcribed before a step of audio`() {
        val fake = Fake()
        val s = stream(fake)
        s.feed(FloatArray(60) { 1f })
        assertEquals("", s.text())
        assertEquals(emptyList<Int>(), fake.passes)
    }

    @Test
    fun `a pass covers the whole clip so far`() {
        val fake = Fake()
        val s = stream(fake)
        s.feed(FloatArray(60) { 1f })
        s.feed(FloatArray(60) { 2f })
        assertEquals(listOf(120), fake.passes)
        assertEquals("n=120 first=1.0", s.text())
    }

    @Test
    fun `slow passes space themselves out`() {
        // 10 ms a pass, 3 times over: 30 ms of audio, 480 samples, between passes.
        val fake = Fake(costMs = 10)
        val s = stream(fake)
        s.feed(FloatArray(100))
        assertEquals(480, s.stepSamples())
        s.feed(FloatArray(400))
        assertEquals(listOf(100), fake.passes)
        s.feed(FloatArray(80))
        assertEquals(listOf(100, 580), fake.passes)
    }

    @Test
    fun `finish passes over what the last pass missed, once`() {
        val fake = Fake()
        val s = stream(fake)
        s.feed(FloatArray(150))
        s.feed(FloatArray(30))
        assertEquals("n=180 first=0.0", s.finish())
        assertEquals(listOf(150, 180), fake.passes)
    }

    @Test
    fun `finish after an up to date pass does not run another`() {
        val fake = Fake()
        val s = stream(fake)
        s.feed(FloatArray(200))
        s.finish()
        assertEquals(listOf(200), fake.passes)
    }

    @Test
    fun `a short clip that never reached a step is still transcribed at the end`() {
        val fake = Fake()
        val s = stream(fake)
        s.feed(FloatArray(40))
        assertEquals("n=40 first=0.0", s.finish())
    }

    @Test
    fun `audio past the longest clip is dropped`() {
        val fake = Fake()
        val s = stream(fake, max = 250)
        repeat(10) { s.feed(FloatArray(100)) }
        s.finish()
        assertEquals(250, fake.passes.last())
    }

    @Test
    fun `a full clip with a cutter is cut at its pause and goes on`() {
        val fake = Fake()
        // Every sample says where it was fed, so a pass shows where its clip starts.
        var fed = 0f
        val s = ParakeetStream(
            250, fake::transcribe, now = { fake.clock }, minStepSamples = 1_000, paceFactor = 3,
            cutAt = { _, count -> count - 50 },
        )
        repeat(4) { s.feed(FloatArray(100) { fed++ }) }
        // 250 filled, cut at 200 (part one), the next 150 after the 50 kept.
        assertEquals(200, fake.passes.first())
        val text = s.finish()
        assertEquals(listOf(200, 200), fake.passes)
        assertEquals("n=200 first=0.0 n=200 first=200.0", text)
    }

    @Test
    fun `a cutter that finds no pause drops the rest as before`() {
        val fake = Fake()
        val s = ParakeetStream(250, fake::transcribe, now = { fake.clock }, minStepSamples = 1_000, cutAt = { _, _ -> null })
        repeat(4) { s.feed(FloatArray(100)) }
        s.finish()
        assertEquals(listOf(250), fake.passes)
    }

    /** A stream that hears [LEVEL] as silence, with a step of 0.2 s. */
    private fun listening(fake: Fake, max: Int = 1_000_000, cutAt: ((FloatArray, Int) -> Int?)? = null) =
        ParakeetStream(
            max, fake::transcribe, now = { fake.clock }, minStepSamples = 3_200, cutAt = cutAt, silentLevel = LEVEL,
        )

    /** [tenths] tenths of a second at [level], fed as the recorder's poll would. */
    private fun ParakeetStream.hear(tenths: Int, level: Float) = repeat(tenths) { feed(FloatArray(1_600) { level }) }

    @Test
    fun `leading silence gets one pass and no more`() {
        val fake = Fake()
        listening(fake).hear(50, 0f)
        assertEquals(listOf(3_200), fake.passes)
    }

    @Test
    fun `the quiet after speech gets exactly one pass`() {
        val fake = Fake()
        val s = listening(fake)
        s.hear(4, LOUD)
        assertEquals(listOf(3_200, 6_400), fake.passes)
        s.hear(50, LEVEL / 2)
        assertEquals(listOf(3_200, 6_400, 9_600), fake.passes)
        // And speech is heard again after it.
        s.hear(2, LOUD)
        assertEquals(4, fake.passes.size)
    }

    @Test
    fun `finish covers the silence no pass did`() {
        val fake = Fake()
        val s = listening(fake)
        s.hear(4, LOUD)
        s.hear(50, 0f)
        s.finish()
        assertEquals(54 * 1_600, fake.passes.last())
    }

    @Test
    fun `a cut in quiet audio is followed by a pass`() {
        val fake = Fake()
        val s = listening(fake, max = 16_000, cutAt = { _, count -> count - 1_600 })
        s.hear(2, LOUD)
        s.hear(8, 0f)
        assertEquals(listOf(3_200, 6_400), fake.passes)
        // The next sample cuts the full clip; the 0.1 s kept and the new audio then make a step.
        s.hear(1, 0f)
        assertEquals(listOf(3_200, 6_400, 14_400, 3_200), fake.passes)
        s.hear(5, 0f)
        assertEquals(4, fake.passes.size)
    }

    @Test
    fun `speech in chunks shorter than the window is heard`() {
        val fake = Fake()
        val s = listening(fake)
        s.hear(20, 0f)
        repeat(20) { s.feed(FloatArray(160) { LOUD }) }
        assertEquals(listOf(3_200, 33_600), fake.passes)
    }

    @Test
    fun `an empty clip finishes empty without a pass`() {
        val fake = Fake()
        assertEquals("", stream(fake).finish())
        assertEquals(emptyList<Int>(), fake.passes)
    }

    private companion object {
        const val LEVEL = 0.003f
        const val LOUD = 0.1f
    }
}
