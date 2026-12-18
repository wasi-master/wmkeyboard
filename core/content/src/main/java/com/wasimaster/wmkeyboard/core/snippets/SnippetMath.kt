package com.wasimaster.wmkeyboard.core.snippets

import com.wasimaster.wmkeyboard.core.tools.CalcEngine
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormatSymbols
import java.util.Locale

/**
 * `{= expression}` in a snippet's text: a sum worked out when the snippet
 * expands (#1550).
 *
 * `{= 0.2365 * $1 : 2} g protein` behind the pattern
 * `^ate (\d+(?:\.\d+)?) g of peanuts$` turns "ate 125 g of peanuts" into
 * "29.56 g protein". The expression is the calculator tool's own
 * ([CalcEngine]: `+ - * / ^ %`, brackets, decimals, its functions), so it runs
 * on the device and nowhere else. An optional `: N` after it rounds to N
 * decimal places and keeps them all (`47.30`); without one the result is the
 * calculator's usual short form (`47.3`).
 *
 * Capture references inside the braces are read as numbers and nothing else.
 * A capture that is not a plain number makes the whole placeholder stay as
 * written, so user text can never reach the evaluator as an expression. A
 * saved value's `{get:name}` (#1913) is read the same way, and one never
 * saved counts as 0, so a running total can start from nothing.
 */
object SnippetMath {

    /** What opens a sum. `{` alone is every other template variable. */
    const val OPEN = "{="

    /** Longest expression between the braces, in characters. */
    const val MAX_LENGTH = 200

    /** Most decimal places `: N` may ask for. */
    const val MAX_PLACES = 12

    /** What opens a fill-in field, in any capitals; see [SnippetStore.asks]. */
    private const val ASK = "{ask:"

    /** Marks that only ever group digits, never end a whole number: spaces and apostrophes. */
    private const val GROUP_MARKS = " \u00A0\u202F'\u2019"

    /** A sum found in a text: what stood between the braces, and where it ended. */
    class Span(val body: String, val end: Int)

    /**
     * The `{= … }` that opens at [at] in [text], or null when none does.
     *
     * A `${1:…}` reference inside it carries a `}` of its own, so those are
     * stepped over rather than read as the end, and so are a `{get:name}` and
     * an `{ask:Name}` field. Any other `{`, or a line break, inside means it is
     * not a sum at all.
     */
    fun spanAt(text: String, at: Int): Span? {
        if (!text.startsWith(OPEN, at)) return null
        val start = at + OPEN.length
        val limit = minOf(text.length, start + MAX_LENGTH + 1)
        var i = start
        while (i < limit) {
            val c = text[i]
            if (c == '}') return Span(text.substring(start, i), i + 1)
            if (c == '{') {
                // A fill-in field (#1913) is read as a number too, once answered.
                val end = SnippetValueTokens.getAt(text, i)?.second ?: SnippetStore.askEndAt(text, i) ?: return null
                if (end > limit) return null
                i = end
                continue
            }
            if (c == '\n') return null
            if (c == '$' && text.getOrNull(i + 1) == '{') {
                val close = text.indexOf('}', startIndex = i + 2)
                if (close < 0 || close >= limit) return null
                i = close + 1
                continue
            }
            i++
        }
        return null
    }

    /**
     * The value of one sum's [body], ready to insert.
     *
     * [group] gives the text a capture reference stands for. A reference with
     * no group behind it (a panel tap, which blanks every capture) gives "",
     * the same blank a bare `$1` leaves. Null means the sum could not be
     * worked out, and the caller keeps it as written so the mistake shows.
     * [saved] gives a `{get:name}`'s saved value, null for one never saved.
     * [asked] gives what an `{ask:Name}` field (#1913) was answered with, or
     * its default; null means nothing is answered yet, so a sum that reads a
     * field cannot be worked out. A blank answer blanks the sum, as a blank
     * capture does.
     */
    fun evaluate(
        body: String,
        group: (Int) -> String?,
        saved: (String) -> String? = { null },
        asked: ((String) -> String?)? = null,
    ): String? {
        val parts = splitPlaces(body) ?: return null
        val bound = bind(parts.expression, group, saved, asked) ?: return null
        if (bound.blank) return ""
        if (bound.waits || bound.expression.isBlank()) return null
        val value = try {
            CalcEngine.evaluate(bound.expression, degrees = true)
        } catch (_: CalcEngine.CalcException) {
            return null
        } catch (_: ArithmeticException) {
            return null
        }
        return format(value, parts.places)
    }

    /**
     * A sum that reads an `{ask:Name}` field (#1913), with everything else it
     * reads put in as numbers now: `{= {get:balance} - {ask:Amount}}` comes
     * out as `{= (1000) - {ask:Amount}}`, for [expandAnswered] to finish once
     * the field is answered. The captures and saved values it read go in as
     * numbers or not at all, so nothing but the snippet's own text and the
     * answers is ever read as the sum. Null when the sum reads no field, or
     * could not be worked out anyway.
     */
    fun awaitingAnswers(body: String, group: (Int) -> String?, saved: (String) -> String? = { null }): String? {
        val parts = splitPlaces(body) ?: return null
        val bound = bind(parts.expression, group, saved, asked = null) ?: return null
        if (bound.blank || !bound.waits) return null
        return "$OPEN ${bound.expression}" + (parts.places?.let { " : $it" } ?: "") + "}"
    }

    /**
     * Every sum in [text] that reads a fill-in field, worked out with
     * [asked]'s answers (#1913): what [SnippetStore.fillAsks] does first, so
     * an answer goes into a sum as a number and never as part of it. A sum
     * that still cannot be worked out stays as written.
     */
    fun expandAnswered(text: String, asked: (String) -> String?): String {
        if (!text.contains(OPEN)) return text
        val out = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            val span = if (text[i] == '{') spanAt(text, i)?.takeIf { it.body.contains(ASK, ignoreCase = true) } else null
            val value = span?.let { evaluate(it.body, group = { null }, asked = asked) }
            if (span != null && value != null) {
                out.append(value)
                i = span.end
            } else {
                out.append(text[i])
                i++
            }
        }
        return out.toString()
    }

    /** One sum's expression with what it reads put in as numbers; see [bind]. */
    private class Bound(val expression: String, val blank: Boolean = false, val waits: Boolean = false)

    /**
     * [expression] with each capture, saved value and answered field put in
     * as a bracketed number. Null when one of them is not a number. A blank
     * capture or answer gives a [Bound.blank] one at once; with [asked] null a
     * field stays as written and the result [Bound.waits].
     */
    private fun bind(
        expression: String,
        group: (Int) -> String?,
        saved: (String) -> String?,
        asked: ((String) -> String?)?,
    ): Bound? {
        val sum = StringBuilder(expression.length + 8)
        var waits = false
        var i = 0
        while (i < expression.length) {
            val c = expression[i]
            val get = if (c == '{') SnippetValueTokens.getAt(expression, i) else null
            val askEnd = if (c == '{' && get == null) SnippetStore.askEndAt(expression, i) else null
            val end = askEnd ?: get?.second
            // A saved value that is itself a field still waiting for its answer
            // (`{set:x={ask:Amount}}` earlier in the snippet) is that field.
            val field = when {
                askEnd != null -> expression.substring(i, askEnd)
                get != null -> saved(get.first)?.takeIf { SnippetStore.askEndAt(it, 0) == it.length }
                else -> null
            }
            if (field != null && end != null) {
                if (asked == null) {
                    waits = true
                    sum.append(field)
                } else {
                    val answer = asked(field)?.takeIf { it.isNotBlank() } ?: return Bound("", blank = true)
                    val number = numberOf(answer) ?: return null
                    sum.append('(').append(number).append(')')
                }
                i = end
                continue
            }
            if (get != null) {
                // Never saved, or saved empty: nothing yet, which is 0.
                val stored = saved(get.first)?.takeIf { it.isNotBlank() } ?: "0"
                val number = numberOf(stored) ?: return null
                sum.append('(').append(number).append(')')
                i = get.second
                continue
            }
            if (c != '$') {
                sum.append(c)
                i++
                continue
            }
            val ref = readReference(expression, i) ?: return null
            val raw = group(ref.index) ?: return Bound("", blank = true)
            val number = numberOf(raw) ?: return null
            sum.append('(').append(number).append(')')
            i = ref.end
        }
        return Bound(sum.toString(), waits = waits)
    }

    /**
     * Every sum in [text] worked out, for a snippet with no captures. A sum
     * that reads a saved value waits for [SnippetValueTokens.apply], which
     * knows them.
     */
    fun expandAll(text: String): String {
        if (!text.contains(OPEN)) return text
        val out = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            val span = if (text[i] == '{') spanAt(text, i)?.takeUnless { SnippetValueTokens.GET in it.body } else null
            val value = span?.let { evaluate(it.body, group = { null }) }
            if (span != null && value != null) {
                out.append(value)
                i = span.end
            } else {
                out.append(text[i])
                i++
            }
        }
        return out.toString()
    }

    private class Parts(val expression: String, val places: Int?)

    /** `0.2365 * $1 : 2` → the expression and 2. A `:` that is not a count is a fault. */
    private fun splitPlaces(body: String): Parts? {
        val colon = body.lastIndexOf(':')
        // A colon inside `${1:…}` belongs to the reference, not to the places,
        // and so does one inside `{get:name}`.
        val lastRefClose = body.lastIndexOf('}')
        if (colon < 0 || colon < lastRefClose) return Parts(body.trim(), places = null)
        val count = body.substring(colon + 1).trim().toIntOrNull() ?: return null
        if (count !in 0..MAX_PLACES) return null
        return Parts(body.substring(0, colon).trim(), places = count)
    }

    private class Reference(val index: Int, val end: Int)

    /** `$1`, or `${1}` and `${1:anything}` (the transform means nothing to a number). */
    private fun readReference(text: String, at: Int): Reference? {
        val next = text.getOrNull(at + 1) ?: return null
        if (next in '0'..'9') return Reference(next - '0', at + 2)
        if (next != '{') return null
        val close = text.indexOf('}', startIndex = at + 2)
        if (close < 0) return null
        val index = text.substring(at + 2, close).substringBefore(':').trim().toIntOrNull()
            ?.takeIf { it in 0..SnippetMatcher.MAX_GROUPS } ?: return null
        return Reference(index, close + 1)
    }

    /**
     * [raw] as a number the evaluator can read, or null when it is anything
     * else. Digits, a sign in front, at most one decimal mark (a comma counts
     * as one, for the languages that write `12,5`), and thousands separators
     * where they can only be that (#1913): `1,000.50`, `1.000,50`, `1 000`,
     * `1'000`, `1,000,000`, and the lakh grouping `1,00,000`. A lone comma
     * before exactly three digits, `1,000`, is a thousands separator unless
     * the phone's region writes a decimal comma ([decimalComma]); a lone dot is
     * always a decimal mark, since that is how a sum writes its own results.
     */
    private fun numberOf(raw: String, decimalComma: () -> Boolean = { regionWritesDecimalComma() }): String? {
        val text = raw.trim()
        if (text.isEmpty() || text.length > MAX_LENGTH) return null
        val first = text[0]
        val signed = first == '-' || first == '+' || first == '−'
        val sign = if (signed && first != '+') "-" else ""
        val body = if (signed) text.substring(1) else text
        if (body.isEmpty() || body.any { it !in '0'..'9' && it != '.' && it != ',' && it !in GROUP_MARKS }) return null
        val dots = body.count { it == '.' }
        val commas = body.count { it == ',' }
        val spaced = body.any { it in GROUP_MARKS }
        val decimal: Char? = when {
            // Both: the one that comes last is the decimal mark, and there is one of it.
            dots > 0 && commas > 0 -> if (body.lastIndexOf('.') > body.lastIndexOf(',')) '.' else ','
            dots > 1 || commas > 1 -> null
            dots == 1 -> '.'
            commas == 1 -> if (spaced || !isThousandsComma(body) || decimalComma()) ',' else null
            else -> null
        }
        if (decimal != null && body.count { it == decimal } > 1) return null
        val at = if (decimal != null) body.indexOf(decimal) else body.length
        val whole = body.substring(0, at)
        val fraction = if (decimal != null) body.substring(at + 1) else ""
        if (fraction.any { it !in '0'..'9' }) return null
        val digits = whole.filter { it in '0'..'9' }
        if (digits.isEmpty() && fraction.isEmpty()) return null
        if (digits.length != whole.length && !isGrouped(whole)) return null
        return sign + digits + (if (decimal != null) ".$fraction" else "")
    }

    /** `1,000`: one comma, one to three digits before it with no leading 0, and exactly three after. */
    private fun isThousandsComma(body: String): Boolean {
        val at = body.indexOf(',')
        return at in 1..3 && body[0] != '0' && body.length - at - 1 == 3
    }

    /**
     * Whether [whole], the part before any decimal mark, is digits grouped by
     * one kind of mark: a first group of one to three digits, then groups of
     * three, or of two before the last three as in lakh (`1,00,000`).
     */
    private fun isGrouped(whole: String): Boolean {
        val marks = whole.filter { it !in '0'..'9' }.toSet()
        if (marks.size != 1) return false
        val groups = whole.split(marks.first())
        if (groups.size < 2 || groups.first().length !in 1..3 || groups.last().length != 3) return false
        val middle = groups.subList(1, groups.size - 1).map { it.length }.toSet()
        return middle.isEmpty() || middle == setOf(3) || middle == setOf(2)
    }

    /** Whether the phone's region writes `12,5` for twelve and a half. */
    private fun regionWritesDecimalComma(): Boolean =
        DecimalFormatSymbols.getInstance(Locale.getDefault()).decimalSeparator == ','

    private fun format(value: Double, places: Int?): String {
        if (places == null) return CalcEngine.format(value)
        val rounded = BigDecimal(value.toString()).setScale(places, RoundingMode.HALF_UP)
        // "-0.00" reads as a mistake; a sum that rounds to nothing is 0.
        return if (rounded.signum() == 0) rounded.abs().toPlainString() else rounded.toPlainString()
    }
}
