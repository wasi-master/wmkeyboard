package com.wasimaster.wmkeyboard.core.tools

import java.util.Calendar
import java.util.Currency
import java.util.TimeZone
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * A rate table the user pasted from a page their browser opened (#1590).
 *
 * [rates] and [coins] are units per US dollar, like every other table here.
 * The two are apart because which coins count is a setting, applied when the
 * table is used ([CurrencyClient.withCrypto]).
 *
 * [date] (`yyyy-MM-dd`) is the day the source says its rates are from. A
 * source that gives none has the day it was pasted, and [dated] is false.
 */
@Serializable
data class PastedRates(
    val provider: String,
    val date: String,
    val dated: Boolean,
    val pastedAt: Long,
    val rates: Map<String, Double>,
    val coins: Map<String, Double> = emptyMap(),
) {
    /** The table as the rest of the tool reads one, before the user's coins are folded in. */
    fun table(): CurrencyClient.Rates = CurrencyClient.Rates("USD", rates)

    /** [date] as a Julian Day Number, or the day it was pasted if the date does not read. */
    fun day(zone: TimeZone = TimeZone.getDefault()): Long =
        RatesImport.dayOf(date) ?: RatesImport.dayOf(pastedAt, zone)
}

/**
 * Reads a rates page the user copied in their browser (#1590), for the offline
 * build, which cannot fetch one, and for any build whose fetches fail.
 *
 * The text is whatever was on the clipboard, so nothing about it is taken on
 * trust: which source it came from is worked out from its shape rather than
 * from anything it claims, the source's own parser in [CurrencyClient] reads
 * it, and only currencies that exist, at a rate that can be divided by, are
 * kept. Anything else is refused whole, with a [Problem] that says what to do.
 */
object RatesImport {

    /** Why a paste was turned down. */
    enum class Problem {
        /** Nothing on the clipboard, or nothing that is text. */
        EMPTY,

        /** Longer than any source's page. */
        TOO_LONG,

        /** A web page's source rather than the data. */
        WEB_PAGE,

        /** The address of the page, which still has to be opened. */
        LINK,

        /** Starts like the data but does not end like it: part of the page was copied. */
        CUT_OFF,

        /** Not a page from any source this reads. */
        UNKNOWN,

        /** The source answered with an error instead of rates. */
        SOURCE_ERROR,

        /** Rates against another currency; the links give them against the US dollar. */
        OTHER_BASE,

        /** Coin prices with no currencies beside them. */
        COINS_ONLY,

        /** Recognised, but with too few usable currencies to be a rate table. */
        TOO_FEW,
    }

    sealed interface Result {
        data class Ok(val rates: PastedRates) : Result

        /** [base] is the currency the rates are against, for [Problem.OTHER_BASE]. */
        data class Refused(val problem: Problem, val base: String? = null) : Result
    }

    /** A page to open in a browser and copy. */
    data class Source(val provider: CurrencyClient.Provider, val url: String)

    /**
     * The pages to offer, widest table first, each at the server set for it.
     *
     * Not every source [read] understands is here. CoinGecko prices coins
     * only, and its terms want a stored price refreshed within a day, which a
     * pasted one never is. Coinbase is left out because its market data terms
     * could not be read to check that they allow keeping the data. The four
     * listed allow it: currency-api is CC0, Frankfurter is free software over
     * the European Central Bank's open rates,
     * ExchangeRate-API's terms let its users store and reuse what they
     * retrieve, and AllRatesToday's open endpoint asks for nothing from an app
     * that does not publish the rates.
     */
    fun sources(): List<Source> = listOf(
        CurrencyClient.Provider.CURRENCY_API,
        CurrencyClient.Provider.ER_API,
        CurrencyClient.Provider.FRANKFURTER,
        CurrencyClient.Provider.ALLRATESTODAY,
    ).mapNotNull { provider -> CurrencyClient.fiatUrl(provider)?.let { Source(provider, it) } }

    /** Reads [text] as a rates page, as of [now]. */
    fun read(text: String?, now: Long, zone: TimeZone = TimeZone.getDefault()): Result {
        val body = text.orEmpty().trim { it.isWhitespace() || it == BOM }
        if (body.isEmpty()) return Result.Refused(Problem.EMPTY)
        if (body.length > MAX_CHARS) return Result.Refused(Problem.TOO_LONG)
        if (looksLikeLink(body)) return Result.Refused(Problem.LINK)
        val data = jsonIn(body) ?: return Result.Refused(notJson(body))
        // Anything may be in here, so a parse that blows up is only ever a page
        // that is not one of these.
        val root = runCatching { json.parseToJsonElement(data) }.getOrNull()
            ?: return Result.Refused(if (looksLikeWebPage(body)) Problem.WEB_PAGE else Problem.CUT_OFF)
        if (root !is JsonObject) return Result.Refused(Problem.UNKNOWN)
        val shape = shapeOf(root) ?: return Result.Refused(if (pricesCoinsOnly(root)) Problem.COINS_ONLY else Problem.UNKNOWN)
        if (shape.failed) return Result.Refused(Problem.SOURCE_ERROR)
        if (shape.base != "USD") return Result.Refused(Problem.OTHER_BASE, shape.base)
        val table = runCatching { parse(shape, data) }.getOrNull() ?: return Result.Refused(Problem.UNKNOWN)
        return keep(shape, table, now, zone)
    }

    /**
     * Whether [pasted] is the table to use beside one fetched at [fetchedAt]
     * (0 for none): only when nothing has been fetched, or the pasted rates
     * are from a later day. A fetched table of the same day or newer wins.
     */
    fun serves(pasted: PastedRates?, fetchedAt: Long, zone: TimeZone = TimeZone.getDefault()): Boolean =
        pasted != null && (fetchedAt <= 0L || pasted.day(zone) > dayOf(fetchedAt, zone))

    /** How many whole days old [rates] are at [now], never below 0. */
    fun ageInDays(rates: PastedRates, now: Long, zone: TimeZone = TimeZone.getDefault()): Int =
        (dayOf(now, zone) - rates.day(zone)).coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()

    /** What [root] is, worked out from its shape. */
    private class Shape(
        val provider: CurrencyClient.Provider,
        val base: String,
        val date: String? = null,
        /** Seconds since 1970, where the source gives a time rather than a date. */
        val unixTime: Long? = null,
        /** How many units of [base] the rates are for. */
        val amount: Double = 1.0,
        val failed: Boolean = false,
    )

    private fun shapeOf(root: JsonObject): Shape? {
        val rates = root["rates"] as? JsonObject
        val data = root["data"] as? JsonObject
        val result = root.text("result")
        return when {
            data != null && data["rates"] is JsonObject ->
                Shape(CurrencyClient.Provider.COINBASE, base = data.text("currency").orEmpty().uppercase())
            // ExchangeRate-API and AllRatesToday answer alike; only the second
            // dates its rates, and only the first gives a time alone.
            result != null && (rates != null || result != "success") -> Shape(
                provider = if (root.text("date") != null) CurrencyClient.Provider.ALLRATESTODAY else CurrencyClient.Provider.ER_API,
                base = root.text("base_code").orEmpty().uppercase(),
                date = root.text("date"),
                unixTime = root.text("time_last_update_unix")?.toLongOrNull(),
                failed = result != "success",
            )
            rates != null && root.text("base") != null -> Shape(
                provider = CurrencyClient.Provider.FRANKFURTER,
                base = root.text("base").orEmpty().uppercase(),
                date = root.text("date"),
                amount = root.text("amount")?.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 } ?: 1.0,
            )
            else -> {
                // currency-api: a date, and one table named after its base.
                val table = root.entries.singleOrNull { it.value is JsonObject && it.key.length in 2..MAX_CODE }
                if (table == null || root.text("date") == null || pricesCoinsOnly(root)) return null
                Shape(CurrencyClient.Provider.CURRENCY_API, base = table.key.uppercase(), date = root.text("date"))
            }
        }
    }

    /** CoinGecko's answer: coins by name, each with its price in dollars. */
    private fun pricesCoinsOnly(root: JsonObject): Boolean =
        root.isNotEmpty() && root.values.all { (it as? JsonObject)?.keys?.contains("usd") == true }

    private fun parse(shape: Shape, data: String): Map<String, Double> = when (shape.provider) {
        CurrencyClient.Provider.ER_API -> CurrencyClient.parseErApi(data).rates
        CurrencyClient.Provider.ALLRATESTODAY -> CurrencyClient.parseAllRatesToday(data).rates
        CurrencyClient.Provider.FRANKFURTER -> CurrencyClient.parseFrankfurter(data).rates.mapValues { it.value / shape.amount }
        CurrencyClient.Provider.COINBASE -> CurrencyClient.parseCoinbase(data)
        CurrencyClient.Provider.CURRENCY_API -> CurrencyClient.parseCurrencyApi(data)
        CurrencyClient.Provider.COINGECKO -> emptyMap()
    }

    private fun keep(shape: Shape, table: Map<String, Double>, now: Long, zone: TimeZone): Result {
        val usable = table.filter { (code, rate) -> rate.isFinite() && rate in MIN_RATE..MAX_RATE && plausibleCode(code) }
        val fiat = usable.filterKeys { it in currencyCodes } + ("USD" to 1.0)
        if (fiat.size <= MIN_CURRENCIES) {
            val coins = fiat.size == 1 && usable.keys.any { CryptoCatalog.isKnown(it) }
            return Result.Refused(if (coins) Problem.COINS_ONLY else Problem.TOO_FEW)
        }
        val coins = if (shape.provider.crypto) {
            usable.entries.asSequence().filter { it.key !in currencyCodes }.take(MAX_COINS).associate { it.key to it.value }
        } else {
            emptyMap()
        }
        val today = dayOf(now, zone)
        val day = (shape.date?.let { dayOf(it) } ?: shape.unixTime?.let { dayOfUnix(it) })
            // A day ahead is another time zone; further ahead, or decades
            // back, is a wrong date, and the day it was pasted says more.
            ?.takeIf { it in today - MAX_AGE_DAYS..today + 1 }
        val date = CalendarSystems.jdnToGregorian(day ?: today)
        return Result.Ok(
            PastedRates(
                provider = shape.provider.name,
                date = "%04d-%02d-%02d".format(java.util.Locale.ROOT, date.year, date.month, date.day),
                dated = day != null,
                pastedAt = now,
                rates = fiat,
                coins = coins,
            ),
        )
    }

    /**
     * The JSON in [body]. Browsers put a line of their own above it (Chrome's
     * "Pretty-print" switch), which Select all copies too, so a little text on
     * either side is let go by.
     */
    private fun jsonIn(body: String): String? {
        val start = body.indexOfFirst { it == '{' || it == '[' }
        if (start < 0 || start > MAX_AROUND || body.startsWith('<')) return null
        val end = body.lastIndexOf(if (body[start] == '{') '}' else ']')
        if (end <= start || body.length - end - 1 > MAX_AROUND) return null
        return body.substring(start, end + 1)
    }

    private fun notJson(body: String): Problem = when {
        looksLikeWebPage(body) -> Problem.WEB_PAGE
        body.startsWith('{') || body.startsWith('[') -> Problem.CUT_OFF
        else -> Problem.UNKNOWN
    }

    private fun looksLikeWebPage(body: String): Boolean {
        val head = body.take(WEB_PAGE_HEAD).lowercase()
        return head.startsWith('<') || "<html" in head || "<!doctype" in head || "<body" in head
    }

    private fun looksLikeLink(body: String): Boolean =
        (body.startsWith("http://", ignoreCase = true) || body.startsWith("https://", ignoreCase = true)) &&
            body.none { it.isWhitespace() || it == '{' }

    private fun plausibleCode(code: String): Boolean =
        code.length in 2..MAX_CODE && code.all { it in 'A'..'Z' || it in '0'..'9' }

    private fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

    /** `yyyy-MM-dd`, or a time that starts with one, as a Julian Day Number; null for anything else. */
    internal fun dayOf(date: String): Long? {
        val parts = date.take(DATE_CHARS).split('-')
        if (parts.size != 3 || date.length < DATE_CHARS) return null
        val year = parts[0].toIntOrNull() ?: return null
        val month = parts[1].toIntOrNull() ?: return null
        val day = parts[2].toIntOrNull() ?: return null
        if (year !in 1900..9999 || month !in 1..12 || day !in 1..CalendarSystems.gregorianMonthLength(year, month)) return null
        return CalendarSystems.gregorianToJdn(year, month, day)
    }

    /** The day [millis] falls on in [zone], as a Julian Day Number. */
    internal fun dayOf(millis: Long, zone: TimeZone): Long {
        val calendar = Calendar.getInstance(zone)
        calendar.timeInMillis = millis
        return CalendarSystems.gregorianToJdn(
            calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH) + 1, calendar.get(Calendar.DAY_OF_MONTH),
        )
    }

    private fun dayOfUnix(seconds: Long): Long? =
        if (seconds in 1L..MAX_UNIX) dayOf(seconds * 1000L, TimeZone.getTimeZone("UTC")) else null

    /**
     * Every currency code there is: the ones the system knows, which takes in
     * the retired ones currency-api still lists, and the few the sources quote
     * that no standard gives a code to or that are newer than the phone.
     */
    private val currencyCodes: Set<String> by lazy {
        buildSet {
            runCatching { Currency.getAvailableCurrencies().forEach { add(it.currencyCode) } }
            addAll(CurrencyClient.names.keys)
            addAll(listOf("CNH", "FOK", "GGP", "IMP", "JEP", "KID", "SLE", "TVD", "VED", "XCG", "XDR", "ZWG"))
        }
    }

    private val json = Json { ignoreUnknownKeys = true }

    private const val BOM = '﻿'

    /** The longest page a source serves is about 17,000 characters, or twice that laid out by a browser. */
    private const val MAX_CHARS = 200_000

    /** How much text may sit before or after the JSON. */
    private const val MAX_AROUND = 200
    private const val WEB_PAGE_HEAD = 500
    private const val DATE_CHARS = 10
    private const val MAX_CODE = 10
    private const val MAX_COINS = 1_000

    /** Besides the dollar; the shortest table a source serves has about 30. */
    private const val MIN_CURRENCIES = 5
    private const val MIN_RATE = 1e-9
    private const val MAX_RATE = 1e15
    private const val MAX_AGE_DAYS = 36_525L
    private const val MAX_UNIX = 253_402_300_799L
}
