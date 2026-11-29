package com.wasimaster.wmkeyboard.core.tools

import com.wasimaster.wmkeyboard.core.tools.RatesImport.Problem
import com.wasimaster.wmkeyboard.core.tools.RatesImport.Result
import java.io.File
import java.util.TimeZone
import kotlin.io.path.createTempDirectory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pasted rate pages (#1590), each sample cut down from what the source really serves. */
class RatesImportTest {

    private val utc = TimeZone.getTimeZone("UTC")

    /** 29 Nov 2026, 12:00 UTC. */
    private val now = 1_795_953_600_000L

    private val erApi = """
        {"result":"success","provider":"https://www.exchangerate-api.com",
        "documentation":"https://www.exchangerate-api.com/docs/free",
        "terms_of_use":"https://www.exchangerate-api.com/terms",
        "time_last_update_unix":1795910551,"time_last_update_utc":"Sun, 29 Nov 2026 00:02:31 +0000",
        "time_next_update_unix":1795998061,"time_next_update_utc":"Mon, 30 Nov 2026 00:21:01 +0000",
        "time_eol_unix":0,"base_code":"USD",
        "rates":{"USD":1,"AED":3.6725,"AFN":66.624163,"BDT":125.336727,"EUR":0.912,"GBP":0.762,"JPY":159.5,"FOK":6.82}}
    """.trimIndent()

    private val frankfurter =
        """{"amount":1.0,"base":"USD","date":"2026-11-27","rates":{"AUD":1.4996,"BRL":5.4984,"CAD":1.4245,""" +
            """"CHF":0.83572,"EUR":0.91266,"GBP":0.76211,"IDR":18378,"INR":93.0}}"""

    private val allRatesToday =
        """{"result":"success","provider":"https://allratestoday.com",""" +
            """"attribution":"Exchange rates by AllRatesToday — https://allratestoday.com",""" +
            """"base_code":"USD","date":"2026-11-27","time_last_update_unix":1795791600,""" +
            """"rates":{"USD":1,"EUR":0.91265857,"AUD":1.4995893,"BRL":5.49,"CAD":1.42,"CHF":0.83,"GBP":0.76}}"""

    private val coinbase =
        """{"data":{"currency":"USD","rates":{"00":"241.02","1INCH":"18.61","ADA":"7.05","AED":"3.67275",""" +
            """"AFN":"65.15","BTC":"0.0000169","EUR":"0.9127","GBP":"0.7621","INR":"93.01","JPY":"159.5","USD":"1.0"}}}"""

    private val currencyApi =
        """{"date":"2026-11-28","usd":{"1inch":17.66,"ada":6.84,"aed":3.6725,"afn":64.98,"ats":12.58,""" +
            """"bdt":124.88,"btc":0.0000169,"eur":0.9143,"gbp":0.7615,"inr":93.02}}"""

    private fun ok(text: String): PastedRates {
        val result = RatesImport.read(text, now, utc)
        assertTrue("$result", result is Result.Ok)
        return (result as Result.Ok).rates
    }

    private fun refused(text: String?): Problem {
        val result = RatesImport.read(text, now, utc)
        assertTrue("$result", result is Result.Refused)
        return (result as Result.Refused).problem
    }

    @Test
    fun `exchangerate-api is read and dated by its update time`() {
        val rates = ok(erApi)
        assertEquals("ER_API", rates.provider)
        assertEquals("2026-11-29", rates.date)
        assertTrue(rates.dated)
        assertEquals(125.336727, rates.rates.getValue("BDT"), 1e-9)
        assertEquals(1.0, rates.rates.getValue("USD"), 0.0)
        // A code no standard lists, which this source quotes all the same.
        assertTrue("FOK" in rates.rates)
        assertTrue(rates.coins.isEmpty())
    }

    @Test
    fun `frankfurter is read with its date`() {
        val rates = ok(frankfurter)
        assertEquals("FRANKFURTER", rates.provider)
        assertEquals("2026-11-27", rates.date)
        assertEquals(18378.0, rates.rates.getValue("IDR"), 0.0)
        assertEquals(2, RatesImport.ageInDays(rates, now, utc))
    }

    @Test
    fun `frankfurter rates for an amount are brought back to one dollar`() {
        val rates = ok(frankfurter.replace("\"amount\":1.0", "\"amount\":100"))
        assertEquals(0.93, rates.rates.getValue("INR"), 1e-9)
        assertEquals(1.0, rates.rates.getValue("USD"), 0.0)
    }

    @Test
    fun `allratestoday is told from exchangerate-api`() {
        val rates = ok(allRatesToday)
        assertEquals("ALLRATESTODAY", rates.provider)
        assertEquals("2026-11-27", rates.date)
    }

    @Test
    fun `coinbase has no date so it takes the day it was pasted`() {
        val rates = ok(coinbase)
        assertEquals("COINBASE", rates.provider)
        assertEquals("2026-11-29", rates.date)
        assertFalse(rates.dated)
        assertEquals(0, RatesImport.ageInDays(rates, now, utc))
        assertEquals(93.01, rates.rates.getValue("INR"), 1e-9)
    }

    @Test
    fun `coins are kept apart from currencies`() {
        val rates = ok(currencyApi)
        assertEquals("CURRENCY_API", rates.provider)
        assertEquals("2026-11-28", rates.date)
        assertEquals(setOf("1INCH", "ADA", "BTC"), rates.coins.keys)
        assertFalse("BTC" in rates.rates)
        val merged = CurrencyClient.withCrypto(rates.table(), rates.coins, setOf("BTC"))
        assertEquals(setOf("BTC"), merged.crypto)
        assertEquals(0.0000169, merged.rates.getValue("BTC"), 1e-12)
    }

    @Test
    fun `a browser's own line above the json is let go by`() {
        assertEquals("FRANKFURTER", ok("Pretty-print\n\n$frankfurter\n").provider)
        assertEquals("FRANKFURTER", ok("﻿$frankfurter").provider)
    }

    @Test
    fun `a laid out page reads the same as a compact one`() {
        val spread = currencyApi.replace(",", ",\n    ").replace("{", "{\n  ")
        assertEquals(ok(currencyApi), ok(spread))
    }

    @Test
    fun `unusable rates and unknown codes are dropped`() {
        val rates = ok(
            """{"amount":1,"base":"USD","date":"2026-11-27","rates":{"AUD":1.5,"CAD":-1,"CHF":0,"EUR":"NaN",""" +
                """"GBP":0.76,"INR":93,"JPY":159.5,"QQQ":2,"SEK":1e30,"NOK":9.7,"lower":1}}""",
        )
        assertEquals(setOf("USD", "AUD", "GBP", "INR", "JPY", "NOK"), rates.rates.keys)
    }

    @Test
    fun `a date that cannot be right falls back to the day it was pasted`() {
        for (date in listOf("2031-01-01", "1905-01-01", "2026-13-40", "yesterday")) {
            val rates = ok(frankfurter.replace("2026-11-27", date))
            assertEquals(date, "2026-11-29", rates.date)
            assertFalse(date, rates.dated)
        }
    }

    @Test
    fun `what is not a rates page says what it is instead`() {
        assertEquals(Problem.EMPTY, refused(null))
        assertEquals(Problem.EMPTY, refused("  \n"))
        assertEquals(Problem.WEB_PAGE, refused("<!DOCTYPE html><html><head><style>a{b:c}</style></head></html>"))
        assertEquals(Problem.WEB_PAGE, refused("<html><body>$frankfurter</body></html>"))
        assertEquals(Problem.LINK, refused("https://api.frankfurter.dev/v1/latest?from=USD"))
        assertEquals(Problem.CUT_OFF, refused(frankfurter.dropLast(40)))
        assertEquals(Problem.CUT_OFF, refused(currencyApi.take(60)))
        assertEquals(Problem.UNKNOWN, refused("just some text I copied"))
        assertEquals(Problem.UNKNOWN, refused("[1,2,3]"))
        assertEquals(Problem.UNKNOWN, refused("""{"name":"x","values":{"a":1}}"""))
        assertEquals(Problem.UNKNOWN, refused("""{"rates":{"EUR":0.9}}"""))
        assertEquals(Problem.TOO_LONG, refused("{" + " ".repeat(300_000) + "}"))
    }

    @Test
    fun `an error page from a source is not a rate table`() {
        assertEquals(Problem.SOURCE_ERROR, refused("""{"result":"error","error-type":"unsupported-code"}"""))
    }

    @Test
    fun `rates against another currency name it`() {
        val result = RatesImport.read(frankfurter.replace("\"base\":\"USD\"", "\"base\":\"EUR\""), now, utc)
        assertEquals(Result.Refused(Problem.OTHER_BASE, "EUR"), result)
        assertEquals(Problem.OTHER_BASE, refused(currencyApi.replace("\"usd\"", "\"eur\"")))
    }

    @Test
    fun `coin prices alone are refused`() {
        assertEquals(Problem.COINS_ONLY, refused("""{"bitcoin":{"usd":59003},"ethereum":{"usd":1634.09}}"""))
        assertEquals(
            Problem.COINS_ONLY,
            refused("""{"data":{"currency":"USD","rates":{"BTC":"0.00002","ETH":"0.0006"}}}"""),
        )
    }

    @Test
    fun `a handful of currencies is not a table`() {
        assertEquals(Problem.TOO_FEW, refused("""{"base":"USD","date":"2026-11-27","rates":{"EUR":0.9,"GBP":0.8}}"""))
    }

    @Test
    fun `fetched rates of the same day or newer win`() {
        val friday = ok(frankfurter)
        val day = 24L * 60 * 60 * 1000
        assertTrue(RatesImport.serves(friday, fetchedAt = 0L, zone = utc))
        assertFalse(RatesImport.serves(friday, fetchedAt = now, zone = utc))
        assertFalse(RatesImport.serves(friday, fetchedAt = now - 2 * day, zone = utc))
        assertTrue(RatesImport.serves(friday, fetchedAt = now - 3 * day, zone = utc))
        assertFalse(RatesImport.serves(null, fetchedAt = 0L, zone = utc))
    }

    @Test
    fun `every page offered is one the reader takes`() {
        val offered = RatesImport.sources()
        assertEquals(offered.map { it.provider }.distinct(), offered.map { it.provider })
        for (source in offered) {
            assertTrue(source.provider.fiat)
            assertTrue(source.url, source.url.startsWith("https://"))
            assertEquals(CurrencyClient.fiatUrl(source.provider), source.url)
        }
        assertNull(CurrencyClient.fiatUrl(CurrencyClient.Provider.COINGECKO))
    }

    @Test
    fun `a pasted table is saved, replaced and deleted`() {
        val dir = createTempDirectory("rates").toFile()
        try {
            val first = ok(frankfurter)
            assertTrue(PastedRatesStore.save(dir, first, frankfurter))
            assertEquals(first, PastedRatesStore.current.value)
            val second = ok(currencyApi)
            assertTrue(PastedRatesStore.save(dir, second, currencyApi))
            assertEquals(second, PastedRatesStore.current.value)
            PastedRatesStore.clear(dir)
            assertNull(PastedRatesStore.current.value)
            assertFalse(File(dir, PastedRatesStore.FILE_PATH).exists())
        } finally {
            PastedRatesStore.clear(dir)
            dir.deleteRecursively()
        }
    }
}
