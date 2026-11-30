package com.wasimaster.wmkeyboard.core.prediction

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NextWordOrderTest {

    private fun lead(vararg counts: Pair<String, Int>): String? {
        val typed = counts.toMap()
        return NextWordOrder.lead(counts.map { it.first }) { typed.getValue(it) }
    }

    @Test
    fun aTripleTypedOftenLeads() {
        assertEquals("too", lead("too" to 5, "so" to 2))
        assertEquals("too", lead("too" to 2))
    }

    @Test
    fun aTripleTypedOnceDoesNotLead() {
        assertNull(lead("too" to 1))
        assertNull(lead())
    }

    @Test
    fun oneOfManyDoesNotLead() {
        // 3 of 10 is the least that leads; 3 of 11 is not enough.
        assertEquals("a", lead("a" to 3, "b" to 3, "c" to 3, "d" to 1))
        assertNull(lead("a" to 3, "b" to 3, "c" to 3, "d" to 2))
    }

    @Test
    fun theModelAndTheHabitsTakeTurns() {
        assertEquals(
            listOf("light", "keyboard", "radio", "table", "lights"),
            NextWordOrder.blend(null, listOf("keyboard", "table"), listOf("light", "radio", "lights")).toList(),
        )
    }

    @Test
    fun theLeadComesBeforeBoth() {
        assertEquals(
            listOf("record", "light", "keyboard"),
            NextWordOrder.blend("record", listOf("record", "keyboard"), listOf("light")).toList(),
        )
    }

    @Test
    fun aWordBothOfferIsThereOnceAndCostsNoTurn() {
        assertEquals(
            listOf("too", "so", "and", "more"),
            NextWordOrder.blend(null, listOf("too", "so"), listOf("too", "and", "more")).toList(),
        )
    }

    @Test
    fun withoutAModelTheHabitsStayInTheirOrder() {
        val habits = listOf("too", "so", "more")
        assertEquals(habits, NextWordOrder.blend("too", habits, emptyList()).toList())
        assertEquals(habits, NextWordOrder.blend(null, habits, emptyList()).toList())
    }
}
