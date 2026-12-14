package com.wasimaster.wmkeyboard.core.tools

import java.util.Currency
import java.util.Locale

/**
 * Finds a currency by what people call it, for the converter's search
 * (Telegram 16493): its code, its name in the phone's language or in English,
 * a sign, or a word the chips know, so "rmb", "yuan", "人民币" and "¥" all
 * reach one.
 */
class CurrencySearch(codes: Collection<String>, locale: Locale = Locale.getDefault()) {

    /** A code of the table, and the name to show beside it. Coins have the name they trade under. */
    data class Entry(val code: String, val name: String)

    private class Row(val entry: Entry, val words: List<String>)

    private val rows: List<Row> = codes.map { code ->
        val coin = CryptoCatalog.coins.firstOrNull { it.code == code }
        val english = coin?.name ?: CurrencyClient.names[code] ?: named(code, Locale.ENGLISH)
        val name = if (coin != null) coin.name else named(code, locale) ?: english
        val words = listOfNotNull(name, english).flatMap { it.lowercase(Locale.ROOT).split(' ', '-') }.distinct()
        Row(Entry(code, name.orEmpty()), words)
    }

    /**
     * The codes [query] could mean, best first: the one it names outright,
     * then codes starting with it, then names with a word starting with it.
     * All of them, in the order given, for an empty [query].
     */
    fun find(query: String): List<Entry> {
        val typed = query.trim()
        if (typed.isEmpty()) return rows.map { it.entry }
        val upper = typed.uppercase(Locale.ROOT)
        val exact = SmartSuggest.currencyNamed(typed)
        val words = typed.lowercase(Locale.ROOT).split(' ').filter { it.isNotEmpty() }
        return rows.mapNotNull { row ->
            val code = row.entry.code
            val rank = when {
                code == upper || code == exact -> 0
                code.startsWith(upper) -> 1
                words.all { word -> row.words.any { it.startsWith(word) } } -> 2
                // A script written without spaces (Thai onwards) has the word anywhere in the name.
                typed.any { it >= '\u0E00' } && row.entry.name.contains(typed, ignoreCase = true) -> 3
                else -> return@mapNotNull null
            }
            rank to row.entry
        }.sortedBy { it.first }.map { it.second }
    }

    private companion object {
        /** The system's name for [code], or null when it knows none and would answer with the code. */
        fun named(code: String, locale: Locale): String? =
            runCatching { Currency.getInstance(code).getDisplayName(locale) }.getOrNull()?.takeIf { it != code }
    }
}
