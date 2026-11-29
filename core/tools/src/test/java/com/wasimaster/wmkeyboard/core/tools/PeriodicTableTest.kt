package com.wasimaster.wmkeyboard.core.tools

import com.wasimaster.wmkeyboard.core.tools.PeriodicTable.Category
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PeriodicTableTest {

    private val all = PeriodicTable.all

    private fun element(symbol: String) = all.first { it.symbol == symbol }

    private fun place(symbol: String) = element(symbol).number.let { PeriodicTable.column(it) to PeriodicTable.row(it) }

    @Test
    fun everyElementIsThereOnce() {
        assertEquals((1..118).toList(), all.map { it.number })
        assertEquals(118, all.map { it.symbol }.toSet().size)
        assertEquals(118, all.map { it.nameRes }.toSet().size)
        assertEquals(118, all.map { it.aboutRes }.toSet().size)
        assertTrue(all.all { Regex("[A-Z][a-z]?").matches(it.symbol) })
        assertEquals("Fe", PeriodicTable.byNumber(26)?.symbol)
        assertNull(PeriodicTable.byNumber(0))
        assertNull(PeriodicTable.byNumber(119))
    }

    @Test
    fun theTableHasItsUsualShape() {
        val places = all.map { PeriodicTable.column(it.number) to PeriodicTable.row(it.number) }
        assertEquals(118, places.toSet().size)
        assertTrue(places.all { (column, row) -> column in 0 until PeriodicTable.COLUMNS && row in 0 until PeriodicTable.ROWS })
        assertEquals(0 to 0, place("H"))
        assertEquals(17 to 0, place("He"))
        assertEquals(0 to 1, place("Li"))
        assertEquals(1 to 1, place("Be"))
        assertEquals(12 to 1, place("B"))
        assertEquals(12 to 2, place("Al"))
        assertEquals(2 to 3, place("Sc"))
        assertEquals(7 to 3, place("Fe"))
        assertEquals(17 to 4, place("Xe"))
        assertEquals(1 to 5, place("Ba"))
        assertEquals(2 to 7, place("La"))
        assertEquals(16 to 7, place("Lu"))
        assertEquals(3 to 5, place("Hf"))
        assertEquals(10 to 5, place("Au"))
        assertEquals(2 to 8, place("Ac"))
        assertEquals(16 to 8, place("Lr"))
        assertEquals(3 to 6, place("Rf"))
        assertEquals(17 to 6, place("Og"))
        // The place that stands for the rows below is free.
        assertFalse((PeriodicTable.F_COLUMN to 5) in places)
        assertFalse((PeriodicTable.F_COLUMN to 6) in places)
        // The noble gases share the last column, and the halogens the one before it.
        all.filter { it.category == Category.NOBLE_GAS }.forEach { assertEquals(17, PeriodicTable.column(it.number)) }
        all.filter { it.category == Category.LANTHANIDE }.forEach { assertEquals(7, PeriodicTable.row(it.number)) }
        all.filter { it.category == Category.ACTINIDE }.forEach { assertEquals(8, PeriodicTable.row(it.number)) }
    }

    @Test
    fun knownValuesAreRight() {
        assertEquals("1.008", element("H").weight)
        assertEquals("6.94", element("Li").weight)
        assertEquals("55.845", element("Fe").weight)
        assertEquals("238.02891", element("U").weight)
        assertEquals("3.44", element("O").electronegativity)
        assertEquals("3.98", element("F").electronegativity)
        assertEquals("1337.33", element("Au").melting)
        assertEquals("[Ar] 3d6 4s2", element("Fe").configuration)
        assertEquals("[Ar] 3d10 4s1", element("Cu").configuration)
        assertEquals(Category.METALLOID, element("Si").category)
        assertEquals(setOf("H", "He", "N", "O", "F", "Ne", "Cl", "Ar", "Kr", "Xe", "Rn"), all.filter { it.gas }.map { it.symbol }.toSet())
    }

    @Test
    fun everyConfigurationHasAsManyElectronsAsTheElement() {
        val core = mapOf("He" to 2, "Ne" to 10, "Ar" to 18, "Kr" to 36, "Xe" to 54, "Rn" to 86)
        for (element in all) {
            val text = element.configuration ?: continue
            val inside = Regex("\\[([A-Z][a-z])\\]").find(text)?.let { core.getValue(it.groupValues[1]) } ?: 0
            val outside = Regex("[0-9][spdf]([0-9]+)").findAll(text).sumOf { it.groupValues[1].toInt() }
            assertEquals(element.symbol, element.number, inside + outside)
        }
    }

    @Test
    fun valuesReadAsNumbersAndUnknownOnesStayEmpty() {
        for (element in all) {
            for (value in listOf(element.weight, element.electronegativity, element.melting, element.boiling, element.density)) {
                if (value != null) assertTrue("${element.symbol} $value", value.toDouble() > 0)
            }
            assertTrue(element.symbol, element.weight == null || element.massNumber == null)
        }
        // No stable isotope, so no standard weight: not technetium's, and not radium's.
        val none = all.filter { it.weight == null }.map { it.number }
        assertEquals(listOf(43, 61) + (84..89) + (93..118), none)
        assertEquals(145, element("Pm").massNumber)
        // The sources differ on these.
        assertNull(element("Tc").massNumber)
        assertNull(element("Lr").configuration)
        assertNull(element("Pr").boiling)
        assertNull(element("Ac").melting)
        assertNull(element("He").electronegativity)
        // Nobody has measured these.
        assertTrue(element("Og").predicted)
        assertNull(element("Og").boiling)
        assertFalse(element("Fe").predicted)
    }

    @Test
    fun valuesAreWrittenOut() {
        assertEquals("[Ar] 3d⁶ 4s²", PeriodicTable.raised("[Ar] 3d6 4s2"))
        assertEquals("[Xe] 4f¹⁴ 5d¹⁰ 6s¹", PeriodicTable.raised("[Xe] 4f14 5d10 6s1"))
        assertEquals("1337.33 K (1064.18 °C)", PeriodicTable.temperature("1337.33"))
        assertEquals("1811 K (1538 °C)", PeriodicTable.temperature("1811"))
        assertEquals("13.81 K (−259.34 °C)", PeriodicTable.temperature("13.81"))
        assertEquals("0.08988 g/L", PeriodicTable.density(element("H")))
        assertEquals("0.534 g/cm³", PeriodicTable.density(element("Li")))
        assertNull(PeriodicTable.density(element("Og")))
        assertTrue(element("As").sublimes)
        assertEquals(listOf("As"), all.filter { it.sublimes }.map { it.symbol })
    }
}
