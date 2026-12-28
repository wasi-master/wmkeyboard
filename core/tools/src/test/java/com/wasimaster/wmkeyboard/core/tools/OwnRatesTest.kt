package com.wasimaster.wmkeyboard.core.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class OwnRatesTest {

    @Test
    fun readsSeveralRatesHoweverTheyAreSetApart() {
        val rates = mapOf("IRR" to 1_400_000.0, "LBP" to 89_500.0)
        assertEquals(rates, OwnRates.parse("IRR 1400000, LBP 89500"))
        assertEquals(rates, OwnRates.parse("irr=1,400,000 lbp=89,500"))
        assertEquals(rates, OwnRates.parse("IRR: 1.400.000; LBP: 89 500"))
        assertEquals(rates, OwnRates.parse("IRR ۱٬۴۰۰٬۰۰۰\nLBP ۸۹۵۰۰"))
    }

    @Test
    fun readsDecimals() {
        assertEquals(mapOf("EUR" to 0.92), OwnRates.parse("EUR 0.92"))
        assertEquals(mapOf("EUR" to 0.92), OwnRates.parse("EUR 0,92"))
        assertEquals(mapOf("EGP" to 1048.5), OwnRates.parse("EGP 1,048.5"))
    }

    @Test
    fun skipsWhatIsNoRate() {
        assertEquals(emptyMap<String, Double>(), OwnRates.parse(""))
        assertEquals(emptyMap<String, Double>(), OwnRates.parse("IRR"))
        assertEquals(emptyMap<String, Double>(), OwnRates.parse("IRR 0"))
        assertEquals(emptyMap<String, Double>(), OwnRates.parse("USD 2"))
    }

    @Test
    fun replacesOnlyTheCurrenciesNamed() {
        val table = CurrencyClient.Rates("USD", mapOf("USD" to 1.0, "EUR" to 0.9, "IRR" to 42_000.0))
        val own = OwnRates.applyTo(table, "IRR 1400000")
        assertEquals(mapOf("USD" to 1.0, "EUR" to 0.9, "IRR" to 1_400_000.0), own.rates)
        assertSame(table, OwnRates.applyTo(table, " "))
    }
}
