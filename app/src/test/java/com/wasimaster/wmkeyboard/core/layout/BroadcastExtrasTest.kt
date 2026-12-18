package com.wasimaster.wmkeyboard.core.layout

import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * A broadcast key's extras (#1911): what each value goes into the intent as,
 * and the editor's one-per-line text, which has to read back to the same
 * values it was written from.
 */
class BroadcastExtrasTest {

    @Test
    fun valuesAreTypedByWhatTheyHold() {
        assertEquals("on", broadcastExtraValue(JsonPrimitive("on")))
        assertEquals("42", broadcastExtraValue(JsonPrimitive("42")))
        assertEquals(true, broadcastExtraValue(JsonPrimitive(true)))
        assertEquals(42, broadcastExtraValue(JsonPrimitive(42)))
        assertEquals(5_000_000_000L, broadcastExtraValue(JsonPrimitive(5_000_000_000L)))
        assertEquals(2.5, broadcastExtraValue(JsonPrimitive(2.5)))
    }

    @Test
    fun editorTextParsesToTypedValues() {
        val extras = parseBroadcastExtras("count=3\nratio = 0.5\n\nflag=false\nname=Hello there\nid=\"7\"")
        assertEquals(
            mapOf(
                "count" to JsonPrimitive(3L),
                "ratio" to JsonPrimitive(0.5),
                "flag" to JsonPrimitive(false),
                "name" to JsonPrimitive("Hello there"),
                "id" to JsonPrimitive("7"),
            ),
            extras,
        )
    }

    @Test
    fun aLineWithNoNameIsRefused() {
        assertNull(parseBroadcastExtras("=3"))
        assertNull(parseBroadcastExtras("just text"))
    }

    @Test
    fun wordsThatLookLikeNumbersStayText() {
        assertEquals(JsonPrimitive("NaN"), parseBroadcastExtras("x=NaN")?.get("x"))
        assertEquals(JsonPrimitive("1e5"), parseBroadcastExtras("x=1e5")?.get("x"))
    }

    @Test
    fun formattedTextReadsBackToTheSameExtras() {
        val extras = linkedMapOf(
            "count" to JsonPrimitive(3L),
            "flag" to JsonPrimitive(true),
            "word" to JsonPrimitive("true"),
            "digits" to JsonPrimitive("12"),
            "spaced" to JsonPrimitive(" padded "),
            "empty" to JsonPrimitive(""),
            "plain" to JsonPrimitive("hello"),
        )
        val text = formatBroadcastExtras(extras)
        assertEquals("count=3\nflag=true\nword=\"true\"\ndigits=\"12\"\nspaced=\" padded \"\nempty=\"\"\nplain=hello", text)
        assertEquals(extras, parseBroadcastExtras(text))
    }
}
