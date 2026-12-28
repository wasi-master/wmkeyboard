package com.wasimaster.wmkeyboard.ime.sysvoice

import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.core.voice.VoiceStream
import kotlinx.coroutines.Dispatchers
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/**
 * What a request leaves behind when it ends: word to the keyboard service,
 * which lets go of the model later, and no stream open on the engine, which
 * would keep the model loaded for good.
 *
 * The app under test has no microphone permission, so a start fails at once.
 */
@RunWith(RobolectricTestRunner::class)
class AppDictationEndTest {

    private val said = mutableListOf<String>()

    private val listener = object : AppDictation.Listener {
        override fun onReady() { said += "ready" }
        override fun onLevel(level: Float) = Unit
        override fun onResult(text: String) { said += "result" }
        override fun onError(error: AppDictation.Error) { said += error.name }
    }

    private fun dictation() =
        AppDictation(RuntimeEnvironment.getApplication(), KeyboardSettings(), listOf("en"), listener)

    @After
    fun forget() {
        AppDictation.onEnded = null
    }

    @Test
    fun `a request that fails tells its end once, after its error and when it is over`() {
        AppDictation.onEnded = { said += if (AppDictation.anyUnderWay) "ended early" else "ended" }
        val request = dictation()

        request.start()
        request.cancel()

        assertEquals(listOf("PERMISSION", "ended"), said)
    }

    @Test
    fun `a cancelled request tells its end once and nothing else`() {
        AppDictation.onEnded = { said += "ended" }
        val request = dictation()

        request.cancel()
        request.cancel()

        assertEquals(listOf("ended"), said)
    }

    @Test
    fun `a request that fails closes the stream the engine was listening with`() {
        val stream = FakeStream()
        val request = dictation()
        plant(request, "liveStreamDispatcher", Dispatchers.Unconfined)
        plant(request, "liveStream", stream)

        request.start()

        assertEquals(listOf("PERMISSION"), said)
        assertEquals(1, stream.closed)
        assertFalse(AppDictation.anyUnderWay)
    }

    private fun plant(request: AppDictation, field: String, value: Any) {
        AppDictation::class.java.getDeclaredField(field).apply { isAccessible = true }.set(request, value)
    }

    private class FakeStream : VoiceStream, AutoCloseable {
        var closed = 0
        override fun feed(chunk: FloatArray, count: Int) = Unit
        override fun text(): String = ""
        override fun finish(): String = ""
        override fun close() { closed++ }
    }
}
