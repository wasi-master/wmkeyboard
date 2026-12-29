package com.wasimaster.wmkeyboard.core.voice.sherpa

import com.wasimaster.wmkeyboard.core.voice.executorch.EtCatalog
import com.wasimaster.wmkeyboard.core.voice.executorch.EtStore
import com.wasimaster.wmkeyboard.core.voice.vad.PhraseEnd
import com.wasimaster.wmkeyboard.core.voice.vad.SpeechDetector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A whole-phrase Sherpa model's dictation, and the words it can show before the pause (#993). */
class SherpaPhraseStreamTest {

    /** Hears speech in every non-zero sample, and cuts a phrase at the first chunk of silence after it. */
    private class LoudIsSpeech : SpeechDetector {
        private var open = FloatArray(0)
        private val done = ArrayDeque<FloatArray>()

        override fun feed(samples: FloatArray, count: Int): Boolean {
            val speech = samples.any { it != 0f }
            if (speech) open += samples else flush()
            return speech
        }

        override fun phrase(): FloatArray? = done.removeFirstOrNull()

        override fun flush() {
            if (open.isNotEmpty()) done.addLast(open)
            open = FloatArray(0)
        }

        override fun close() = Unit
    }

    /** Lengths of the audio each decode was given. */
    private val decoded = ArrayList<Int>()

    /** One word a second of speech: "w1 w2 w3" for three seconds. */
    private val decode = { pcm: FloatArray ->
        decoded += pcm.size
        (1..pcm.count { it != 0f } / SECOND).joinToString(" ") { "w$it" }
    }

    private fun stream(live: Boolean) = SherpaPhraseStream(
        PhraseEnd(LoudIsSpeech(), quietToEnd = -1, smartTurnDir = null),
        decode,
        if (live) ({ SherpaPhraseStream.passes(decode) }) else null,
    ) {}

    private fun speech(seconds: Int) = FloatArray(SECOND * seconds) { 0.1f }
    private fun silence(seconds: Int) = FloatArray(SECOND * seconds)

    @Test
    fun `without passes a phrase shows at the pause after it`() {
        val stream = stream(live = false)
        stream.feed(speech(2))
        assertEquals("", stream.text())
        stream.feed(silence(1))
        assertEquals("w1 w2", stream.text())
    }

    @Test
    fun `with passes the phrase going on shows, after the ones that are done`() {
        val stream = stream(live = true)
        stream.feed(speech(2))
        assertEquals("w1 w2", stream.text())
        stream.feed(silence(1))
        assertEquals("w1 w2", stream.text())
        stream.feed(speech(3))
        assertEquals("w1 w2 w1 w2 w3", stream.text())
        assertEquals("w1 w2 w1 w2 w3", stream.finish())
    }

    @Test
    fun `the finished text comes from the whole phrases alone`() {
        val stream = stream(live = true)
        stream.feed(speech(1))
        stream.text()
        stream.feed(speech(1))
        stream.text()
        decoded.clear()
        assertEquals("w1 w2", stream.finish())
        assertEquals(listOf(2 * SECOND), decoded)
    }

    @Test
    fun `a clip nobody reads along with costs no pass`() {
        val stream = stream(live = true)
        stream.feed(speech(4))
        assertTrue(decoded.isEmpty())
        stream.finish()
        assertEquals(listOf(4 * SECOND), decoded)
    }

    @Test
    fun `silence costs no pass, and a phrase's passes get only a little of it`() {
        val stream = stream(live = true)
        repeat(20) {
            stream.feed(silence(1))
            assertEquals("", stream.text())
        }
        assertTrue(decoded.isEmpty())
        stream.feed(speech(2))
        stream.text()
        assertEquals(listOf(SherpaPhraseStream.LEAD_SAMPLES + 2 * SECOND), decoded)
    }

    @Test
    fun `phrases join without a space in a script that has none`() {
        assertEquals("one two", SherpaPhraseStream.joined("one", "two"))
        assertEquals("你好。世界", SherpaPhraseStream.joined("你好。", "世界"))
        assertEquals("two", SherpaPhraseStream.joined("", "two"))
        assertEquals("one", SherpaPhraseStream.joined("one", ""))
    }

    @Test
    fun `parakeet ultra shows its words live and goes before redux`() {
        val ultra = EtCatalog.byId("sherpa-parakeet-ultra")!!
        val redux = EtCatalog.byId("sherpa-parakeet-redux")!!
        assertTrue(ultra.livePasses)
        assertFalse(redux.livePasses)
        assertEquals(ultra, EtStore.pick(listOf(ultra, redux), listOf("de")))
        assertEquals(ultra, EtStore.pick(listOf(redux, ultra), listOf("de")))
        for (file in ultra.files.filter { it.from == null }) {
            assertTrue(ultra.url(file), ultra.url(file).startsWith("https://github.com/maxwhipw/marmalade-stt-engines/releases/download/v"))
        }
    }

    private companion object {
        const val SECOND = 16_000
    }
}
