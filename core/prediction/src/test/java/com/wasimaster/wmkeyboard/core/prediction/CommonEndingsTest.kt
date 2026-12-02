package com.wasimaster.wmkeyboard.core.prediction

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class CommonEndingsTest {

    @Test
    fun aTwoWordPhraseHasItsEnding() {
        assertEquals(listOf("too"), CommonEndings.after("i", "love", "you"))
        assertEquals(listOf("so", "very"), CommonEndings.after(null, "thank", "you"))
    }

    @Test
    fun threeWordsBeatTwo() {
        assertEquals(listOf("much"), CommonEndings.after("thank", "you", "so"))
        assertEquals(listOf("much"), CommonEndings.after("thank", "you", "very"))
        assertEquals(listOf("possible"), CommonEndings.after("as", "soon", "as"))
    }

    @Test
    fun anOpenPhraseHasNone() {
        assertTrue(CommonEndings.after("i", "want", "you").isEmpty())
        assertTrue(CommonEndings.after("are", "you", "so").isEmpty())
        assertTrue(CommonEndings.after(null, null, "you").isEmpty())
    }

    @Test
    fun theEndingsGoFirstBehindTheLead() {
        val blended = linkedSetOf("can", "and", "guys")
        assertEquals(listOf("too", "can", "and", "guys"), CommonEndings.ahead(blended, null, listOf("too")).toList())
        assertEquals(
            listOf("guys", "too", "can", "and"),
            CommonEndings.ahead(linkedSetOf("guys", "can", "and"), "guys", listOf("too")).toList(),
        )
    }

    @Test
    fun anEndingTheStripHadMovesUpOnce() {
        assertEquals(
            listOf("too", "can", "and"),
            CommonEndings.ahead(linkedSetOf("can", "too", "and"), null, listOf("too")).toList(),
        )
    }

    @Test
    fun noEndingsLeaveTheOrderAlone() {
        val blended = linkedSetOf("can", "and")
        assertSame(blended, CommonEndings.ahead(blended, null, emptyList()))
    }
}
