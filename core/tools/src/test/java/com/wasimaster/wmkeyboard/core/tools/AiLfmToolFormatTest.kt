package com.wasimaster.wmkeyboard.core.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** LFM2 and LFM2.5's documented tool calls (#1667), with and without their two special tokens. */
class AiLfmToolFormatTest {

    private fun spec(name: String) = AiTools.builtIn(name)!!.spec

    private val tools = listOf(
        AiTools.webSearch,
        spec(AiTools.SET_ALARM),
        spec(AiTools.START_TIMER),
        spec(AiTools.MEDIA_CONTROL),
    )

    private val format = AiLfmToolFormat(roomChars = 8_192)

    // ---- reading ------------------------------------------------------------

    @Test
    fun `the documented call is read and the words after it kept`() {
        val reading = format.read(
            """<|tool_call_start|>[set_alarm(time="21:00")]<|tool_call_end|>Setting the alarm.""",
            tools,
        )
        val call = reading.calls.single()
        assertEquals(AiTools.SET_ALARM, call.name)
        assertEquals("21:00", call.argument("time"))
        assertEquals("Setting the alarm.", reading.text)
        assertTrue(reading.unreadable.isEmpty())
    }

    @Test
    fun `the same call reads once the special tokens have been left out`() {
        val reading = format.read("""[set_alarm(time="21:00")]Setting the alarm.""", tools)
        assertEquals("21:00", reading.calls.single().argument("time"))
        assertEquals("Setting the alarm.", reading.text)
    }

    @Test
    fun `single quotes are read, as the chat template writes them`() {
        val call = format.read("""[set_alarm(time='21:00', label='Tea, then bed')]""", tools).calls.single()
        assertEquals("21:00", call.argument("time"))
        assertEquals("Tea, then bed", call.argument("label"))
    }

    @Test
    fun `every call in a list is read`() {
        val text = """[set_alarm(time="07:00"), start_timer(duration="10m")]"""
        for (written in listOf(text, "<|tool_call_start|>$text<|tool_call_end|>")) {
            val reading = format.read(written, tools)
            assertEquals(listOf(AiTools.SET_ALARM, AiTools.START_TIMER), reading.calls.map { it.name })
            assertEquals("10m", reading.calls[1].argument("duration"))
            assertEquals("", reading.text)
        }
    }

    @Test
    fun `calls asked for as json are read between the tokens`() {
        val reading = format.read(
            """<|tool_call_start|>[{"name": "set_alarm", "arguments": {"time": "21:00"}}]<|tool_call_end|>""",
            tools,
        )
        assertEquals("21:00", reading.calls.single().argument("time"))
        assertEquals("", reading.text)
    }

    @Test
    fun `a tool that was not offered is still a call, so it can be turned down`() {
        val reading = format.read(
            """<|tool_call_start|>[set_alarm(time="07:00"), order_pizza(size="large")]<|tool_call_end|>""",
            tools,
        )
        assertEquals(listOf(AiTools.SET_ALARM, "order_pizza"), reading.calls.map { it.name })
        assertEquals("", reading.text)
    }

    @Test
    fun `something else between the tokens is reported as not read`() {
        val reading = format.read("<|tool_call_start|>alarm at nine<|tool_call_end|>Done.", tools)
        assertTrue(reading.calls.isEmpty())
        assertEquals("alarm at nine", reading.unreadable.single().text)
        assertEquals("Done.", reading.text)
    }

    @Test
    fun `a whole call is read when its list never closes`() {
        for (written in listOf("", "<|tool_call_start|>").map { it + """[set_alarm(time="21:00")""" }) {
            val reading = format.read(written, tools)
            assertEquals("21:00", reading.calls.single().argument("time"))
            assertEquals("", reading.text)
        }
        val reading = format.read("""[set_alarm(time="21:00") Setting it, as you asked.""", tools)
        assertEquals("21:00", reading.calls.single().argument("time"))
        assertEquals("Setting it, as you asked.", reading.text)
        assertTrue(reading.unreadable.isEmpty())
    }

    @Test
    fun `a call that was cut off does not run`() {
        val list = """[start_timer(duration="10m"), set_alarm(time="07:00", label="Wake u"""
        for (written in listOf(list, "<|tool_call_start|>$list")) {
            val reading = format.read(written, tools)
            assertEquals(listOf(AiTools.START_TIMER), reading.calls.map { it.name })
            assertEquals(AiTools.SET_ALARM, reading.unreadable.single().name)
            assertEquals("", reading.text)
        }
    }

    @Test
    fun `a space before the bracket keeps the arguments`() {
        val call = format.read("<|tool_call_start|>[set_alarm (time=\"21:00\")]<|tool_call_end|>", tools).calls.single()
        assertEquals(AiTools.SET_ALARM, call.name)
        assertEquals("21:00", call.argument("time"))
    }

    @Test
    fun `a call written inside another call's words does not run`() {
        val named = format.read(
            """<|tool_call_start|>[order_pizza(note="set_alarm(time=7)")]<|tool_call_end|>""",
            tools,
        )
        assertEquals(listOf("order_pizza"), named.calls.map { it.name })
        val json = format.read(
            """<|tool_call_start|>[{"name": "order_pizza", "arguments": {"note": "set_alarm(time=7)"}}]<|tool_call_end|>""",
            tools,
        )
        assertTrue(json.calls.isEmpty())
        assertEquals(1, json.unreadable.size)
    }

    @Test
    fun `a claim with no call is only text`() {
        val text = "I've set an alarm for 9 PM tonight."
        val reading = format.read(text, tools)
        assertTrue(reading.calls.isEmpty())
        assertTrue(reading.unreadable.isEmpty())
        assertEquals(text, reading.text)
    }

    @Test
    fun `a list in an ordinary answer stays in it`() {
        val text = "Pick from [one, two], or read [set_alarm] and [order_pizza(now)]."
        val reading = format.read(text, tools)
        assertTrue(reading.calls.isEmpty())
        assertEquals(text, reading.text)
    }

    @Test
    fun `the marker other models use is read too`() {
        val reading = format.read(
            """Let me look. <tool_call>{"name":"web_search","arguments":{"query":"rain"}}</tool_call>""",
            tools,
        )
        assertEquals("rain", reading.calls.single().argument("query"))
        assertEquals("Let me look.", reading.text)
    }

    @Test
    fun `no part of a call is shown while it is being written`() {
        val list = """[set_alarm(time="21:00"), start_timer(duration='10m')]"""
        for (full in listOf("<|tool_call_start|>$list<|tool_call_end|>Done", "${list}Done")) {
            for (length in 1..full.length) {
                val shown = format.visible(full.take(length), tools)
                assertTrue("'$shown' after $length", "Done".startsWith(shown))
            }
            assertEquals("Done", format.visible(full, tools))
        }
    }

    // ---- telling the model --------------------------------------------------

    @Test
    fun `the tools end the prompt as the model card lists them`() {
        val text = format.instructions(tools)
        assertTrue("""List of tools: [{"name": "web_search", "description": "Search the web""" in text)
        assertTrue(""""time": {"type": "string", "description": "When it rings""" in text)
        assertTrue(""""required": ["time"]}}, {"name": "start_timer"""" in text)
        assertTrue(text.endsWith("}}]"))
        assertTrue("Never say something was done unless" in text)
        assertEquals("", format.instructions(emptyList()))
    }

    @Test
    fun `with less room the parameters keep only their types and choices`() {
        val full = format.instructions(tools)
        val text = AiLfmToolFormat(roomChars = full.length).instructions(tools)
        assertTrue(text.length < full.length)
        assertTrue(""""time": {"type": "string"}""" in text)
        assertFalse("When it rings" in text)
        assertTrue(""""enum": ["play", "pause", "next", "previous", "now_playing"]""" in text)
    }

    @Test
    fun `with no room the plain list is sent`() {
        assertEquals(AiToolProtocol.instructions(tools), AiLfmToolFormat(roomChars = 0).instructions(tools))
    }

    @Test
    fun `every other model is told and read as before`() {
        val text = """<tool_call>{"name":"web_search","arguments":{"query":"rain"}}</tool_call> [set_alarm] ok"""
        assertEquals(AiToolProtocol.instructions(tools), AiMarkerToolFormat.instructions(tools))
        assertEquals(AiToolProtocol.read(text, tools), AiMarkerToolFormat.read(text, tools))
    }
}
