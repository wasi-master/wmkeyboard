package com.wasimaster.wmkeyboard.core.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class CurrencySearchTest {

    private val search = CurrencySearch(listOf("USD", "EUR", "CNY", "CAD", "BTC", "AUD", "CDF"), Locale.US)

    private fun codes(query: String) = search.find(query).map { it.code }

    @Test
    fun aCodeComesFirst() {
        assertEquals("CAD", codes("cad").first())
        assertEquals(listOf("CNY", "CAD", "CDF"), codes("c"))
    }

    @Test
    fun namesAndEverydayWordsFindTheirCurrency() {
        assertEquals(listOf("CAD"), codes("canadian dol"))
        assertEquals(listOf("USD", "CAD", "AUD"), codes("dollar"))
        assertEquals("CNY", codes("rmb").first())
        assertEquals("EUR", codes("\u20AC").first())
        assertEquals(listOf("BTC"), codes("bitc"))
    }

    @Test
    fun nothingTypedListsEverythingInOrder() {
        assertEquals(listOf("USD", "EUR", "CNY", "CAD", "BTC", "AUD", "CDF"), codes(" "))
        assertTrue(codes("zzz").isEmpty())
    }
}
