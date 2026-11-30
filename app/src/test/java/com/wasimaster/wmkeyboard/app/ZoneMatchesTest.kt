package com.wasimaster.wmkeyboard.app

import com.wasimaster.wmkeyboard.core.clock.ZoneCatalog
import com.wasimaster.wmkeyboard.core.clock.ZoneNames
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The search on Selection actions' Time zones page (#970). */
class ZoneMatchesTest {

    /** A country for one zone, and the tz database's own city names. */
    private val catalog = ZoneCatalog(object : ZoneNames {
        override fun city(id: String): String? = null
        override fun region(id: String): String? = "Bangladesh".takeIf { id == "Asia/Dhaka" }
    })

    private fun found(query: String, picked: List<String> = emptyList()) =
        zoneMatches(catalog, query, picked).map { it.first }

    @Test
    fun `a city, its country and its offset all find its zone`() {
        for (query in listOf("dhaka", "Bangladesh", "utc+6", "+6:00")) {
            assertTrue("$query does not find Dhaka", "Asia/Dhaka" in found(query))
        }
    }

    @Test
    fun `UTC is found by its names and by its offset`() {
        for (query in listOf("UTC", "gmt", "+0")) assertEquals(query, "UTC", found(query).first())
        assertFalse("UTC" in found("dhaka"))
    }

    @Test
    fun `a picked zone is not offered again`() {
        assertFalse("UTC" in found("utc", picked = listOf("UTC")))
        assertFalse("Asia/Dhaka" in found("dhaka", picked = listOf("Asia/Dhaka")))
    }

    @Test
    fun `each zone is listed once`() {
        val ids = found("a")
        assertEquals(ids.distinct(), ids)
    }

    @Test
    fun `nothing typed lists nothing, and neither does a word no place has`() {
        assertEquals(emptyList<String>(), found("  "))
        assertEquals(emptyList<String>(), found("qqqq"))
    }
}
