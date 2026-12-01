package com.wasimaster.wmkeyboard.ime.aichat

import com.wasimaster.wmkeyboard.core.tools.AiLfmToolFormat
import com.wasimaster.wmkeyboard.core.tools.AiMarkerToolFormat
import com.wasimaster.wmkeyboard.core.tools.AiToolProtocol
import com.wasimaster.wmkeyboard.core.tools.AiTools
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Which models on the phone are offered tools differently (#1667). */
class OnDeviceToolsTest {

    @get:Rule
    val folder = TemporaryFolder()

    /** The start of a GGUF whose first key names its architecture. */
    private fun gguf(architecture: String): File {
        val out = ByteArrayOutputStream()
        fun int(value: Int) = out.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(value).array())
        fun long(value: Long) = out.write(ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putLong(value).array())
        fun string(value: String) {
            long(value.length.toLong())
            out.write(value.toByteArray())
        }
        out.write("GGUF".toByteArray())
        int(3)
        long(0)
        long(1)
        string("general.architecture")
        int(8)
        string(architecture)
        return folder.newFile("$architecture.gguf").apply { writeBytes(out.toByteArray()) }
    }

    @Test
    fun `an lfm gguf gets its own form whatever the file is called`() {
        assertTrue(OnDeviceTools.format(gguf("lfm2"), 0, 0) is AiLfmToolFormat)
        assertTrue(OnDeviceTools.format(gguf("lfm2moe"), 0, 0) is AiLfmToolFormat)
    }

    @Test
    fun `every other model keeps the marker`() {
        assertSame(AiMarkerToolFormat, OnDeviceTools.format(gguf("llama"), 0, 0))
        assertSame(AiMarkerToolFormat, OnDeviceTools.format(gguf("gemma3"), 0, 0))
        val litert = folder.newFile("gemma.litertlm").apply { writeText("LITERTLM and so on") }
        assertSame(AiMarkerToolFormat, OnDeviceTools.format(litert, 0, 0))
    }

    @Test
    fun `a run that sends a fresh prompt each round keeps the short list`() {
        val tools = listOf(AiTools.webSearch)
        assertEquals(AiToolProtocol.instructions(tools), OnDeviceTools.reader(gguf("lfm2")).instructions(tools))
    }

    @Test
    fun `the list has half the window less what the prompt holds`() {
        assertEquals(8_192, OnDeviceTools.roomChars(contextTokens = 0, promptChars = 0))
        assertEquals(15_384, OnDeviceTools.roomChars(contextTokens = 8_192, promptChars = 1_000))
        assertEquals(0, OnDeviceTools.roomChars(contextTokens = 2_048, promptChars = 9_000))
    }

    @Test
    fun `small is under one and a half gigabytes`() {
        assertTrue(OnDeviceTools.isSmall(730_895_168L))
        assertFalse(OnDeviceTools.isSmall(2_590_000_000L))
        assertFalse(OnDeviceTools.isSmall(0L))
    }
}
