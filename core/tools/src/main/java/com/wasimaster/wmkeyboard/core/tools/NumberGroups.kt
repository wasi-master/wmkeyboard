package com.wasimaster.wmkeyboard.core.tools

import com.wasimaster.wmkeyboard.core.settings.NumberGrouping
import java.util.Locale

/**
 * Digit grouping for the number chip: "1234567" read back as "1,234,567" or,
 * where people count in lakh and crore, "12,34,567".
 *
 * Everything here works on the digit string rather than on a number, so a
 * fifteen-digit amount groups exactly instead of going through the rounding a
 * `Double` would impose on it.
 */
object NumberGroups {

    /**
     * Languages whose writers count in lakh and crore. Region tags cover the
     * rest ("en-IN"), but a language is the stronger signal here — someone
     * typing Bangla groups the South Asian way wherever their phone thinks it
     * is.
     */
    private val SOUTH_ASIAN_LANGUAGES = setOf(
        "as", "bho", "bn", "brx", "doi", "dv", "gom", "gu", "hi", "kn", "kok", "ks",
        "mai", "ml", "mni", "mr", "ne", "or", "pa", "sa", "sat", "sd", "si", "ta",
        "te", "ur",
    )

    /** Where the lakh/crore grouping is the everyday one. */
    private val SOUTH_ASIAN_REGIONS = setOf("BD", "BT", "IN", "LK", "NP", "PK")

    /**
     * The grouping to actually use: whatever was chosen, or — on
     * [NumberGrouping.AUTO] — the one that matches [localeTag], the language
     * being typed in.
     */
    fun styleFor(setting: NumberGrouping, localeTag: String): NumberGrouping = when {
        setting != NumberGrouping.AUTO -> setting
        isSouthAsian(localeTag) -> NumberGrouping.SOUTH_ASIAN
        else -> NumberGrouping.WESTERN
    }

    private fun isSouthAsian(localeTag: String): Boolean {
        if (localeTag.isEmpty()) return false
        val parts = localeTag.split('-', '_')
        if (parts[0].lowercase(Locale.ROOT) in SOUTH_ASIAN_LANGUAGES) return true
        return parts.drop(1).any { it.uppercase(Locale.ROOT) in SOUTH_ASIAN_REGIONS }
    }

    /**
     * [digits] — a run of ASCII digits — with [separator] between its groups.
     * The rightmost group is always three digits; the ones left of it are
     * three ([NumberGrouping.WESTERN]) or two ([NumberGrouping.SOUTH_ASIAN]).
     * [NumberGrouping.AUTO] has no grouping of its own and is read as Western;
     * resolve it with [styleFor] first.
     */
    fun group(
        digits: String,
        style: NumberGrouping,
        separator: Char = ',',
    ): String {
        if (digits.length <= 3) return digits
        val step = if (style == NumberGrouping.SOUTH_ASIAN) 2 else 3
        val groups = ArrayDeque<String>()
        var index = digits.length - 3
        groups.addFirst(digits.substring(index))
        while (index > 0) {
            val start = (index - step).coerceAtLeast(0)
            groups.addFirst(digits.substring(start, index))
            index = start
        }
        return groups.joinToString(separator.toString())
    }

    /**
     * Where the separators of [text]'s numbers go, as offsets into it: the
     * whole part of every number in a sum ("1234567×2.5" has two, in the
     * first). Decimals have none, nor the digits of a name (`x2000`) or of an
     * exponent. For a field that draws the separators without holding them.
     */
    fun breaksIn(text: String, style: NumberGrouping): List<Int> {
        val step = if (style == NumberGrouping.SOUTH_ASIAN) 2 else 3
        val out = ArrayList<Int>()
        var i = 0
        while (i < text.length) {
            if (text[i] !in '0'..'9') {
                i++
                continue
            }
            val start = i
            while (i < text.length && text[i] in '0'..'9') i++
            val before = text.getOrNull(start - 1)
            if (before == '.' || before == '_' || before != null && before.isLetter()) continue
            // "1e+20": a sign after an e is the exponent's.
            if (before == '+' || before == '-' || before == '−') {
                val e = text.getOrNull(start - 2)
                if ((e == 'e' || e == 'E') && text.getOrNull(start - 3)?.isDigit() == true) continue
            }
            val at = ArrayList<Int>()
            var from = i - 3
            while (from > start) {
                at += from
                from -= step
            }
            out += at.asReversed()
        }
        return out
    }

    /** [text] with its numbers' separators in; see [breaksIn]. A null [style] leaves it as it is. */
    fun groupIn(text: String, style: NumberGrouping?, separator: Char = ','): String {
        val breaks = if (style == null) emptyList() else breaksIn(text, style)
        if (breaks.isEmpty()) return text
        return buildString(text.length + breaks.size) {
            var next = 0
            for (i in text.indices) {
                if (next < breaks.size && breaks[next] == i) {
                    append(separator)
                    next++
                }
                append(text[i])
            }
        }
    }
}
