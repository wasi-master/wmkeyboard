package com.wasimaster.wmkeyboard.core.tools

import com.wasimaster.wmkeyboard.core.regex.releasable
import java.util.Locale

/**
 * Exchange rates the user typed in by hand, for a currency whose official rate
 * is not the one people pay. Written as "IRR 1400000": how much of it one US
 * dollar buys, several of them one after another.
 */
object OwnRates {

    private val ENTRY by releasable { Regex("""([A-Za-z]{3,10})[ \t]*[=:]?[ \t]*(\p{Nd}[\p{Nd}.,\u066B\u066C ]*)""") }

    /** The rates [text] names, by code in capitals, in units per US dollar. The dollar itself is skipped. */
    fun parse(text: String): Map<String, Double> {
        if (text.isBlank()) return emptyMap()
        val rates = LinkedHashMap<String, Double>()
        for (match in ENTRY.findAll(text)) {
            val code = match.groupValues[1].uppercase(Locale.ROOT)
            if (code == DOLLAR) continue
            val rate = number(match.groupValues[2]) ?: continue
            if (rate > 0.0) rates[code] = rate
        }
        return rates
    }

    /** [table] with the rates in [text] in place of its own. Only a table counted in dollars can take them. */
    fun applyTo(table: CurrencyClient.Rates, text: String): CurrencyClient.Rates {
        if (table.base != DOLLAR) return table
        val own = parse(text)
        return if (own.isEmpty()) table else table.copy(rates = table.rates + own)
    }

    /**
     * A number in any digits, however its thousands are set apart. One mark on
     * its own is the decimal point unless exactly three digits follow a comma.
     */
    private fun number(raw: String): Double? {
        val plain = buildString {
            for (c in raw.trim().trimEnd('.', ',')) {
                val digit = Character.digit(c, 10)
                when {
                    digit >= 0 -> append(digit)
                    c == '\u066B' -> append('.')
                    c == '.' || c == ',' -> append(c)
                }
            }
        }
        val commas = plain.count { it == ',' }
        val dots = plain.count { it == '.' }
        val value = when {
            // Both: whichever comes last marks the decimals.
            commas > 0 && dots > 0 ->
                if (plain.lastIndexOf(',') > plain.lastIndexOf('.')) {
                    plain.replace(".", "").replace(',', '.')
                } else {
                    plain.replace(",", "")
                }
            dots > 1 -> plain.replace(".", "")
            commas > 1 -> plain.replace(",", "")
            commas == 1 && plain.length - plain.indexOf(',') - 1 != GROUP -> plain.replace(',', '.')
            else -> plain.replace(",", "")
        }
        return value.toDoubleOrNull()?.takeIf { it.isFinite() }
    }

    private const val DOLLAR = "USD"
    private const val GROUP = 3
}
