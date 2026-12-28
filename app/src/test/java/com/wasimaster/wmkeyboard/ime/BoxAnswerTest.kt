package com.wasimaster.wmkeyboard.ime

import com.wasimaster.wmkeyboard.core.tools.SmartSuggest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** A sum's or a date's answer in a tool's own box (Telegram 18014). */
class BoxAnswerTest {

    private val context = BoxAnswer.context(SmartSuggest.Context())

    private fun answer(before: String, after: String = ""): BoxAnswer? {
        val caret = CaretText(before + after, before.length)
        return BoxAnswer.of(SmartSuggest.detect(before, context), "note", caret)
    }

    @Test
    fun aSumIsReplacedByItsAnswer() {
        val placed = answer("rent 12*30", " a year")!!.placed()
        assertEquals("rent 360 a year", placed.text)
        assertEquals("rent 360".length, placed.at)
    }

    @Test
    fun afterAnEqualsSignTheAnswerIsAdded() {
        assertEquals("12*30=360", answer("12*30=")!!.placed().text)
    }

    @Test
    fun wordsThatOpenAToolOfferNothing() {
        assertNull(answer("calculator"))
        assertNull(answer("plain words"))
    }
}
