package com.wasimaster.wmkeyboard.core.tools

import java.util.Locale

/**
 * The English date words [DateSuggest] leaves alone. "Fortnight" and "decade"
 * are read for everyone ([aheadByDefault]); the rest is for whoever turns on
 * More date words (#413): the ones that point back ("yesterday", "last
 * friday", "3 weeks ago"), the ones that say today, spans counted in the
 * phrase itself ("in 2 years", "a fortnight from now"), and the holidays that
 * fall on the same date every year.
 *
 * Read by hand, a word at a time from the end, with no Regex: the date chip
 * asks on every letter, and these words are far apart from each other.
 */
object DateWords {

    /** The most words any phrase here takes: "a couple of weeks from now". */
    private const val MOST_WORDS = 6
    private const val DAYS_IN_WEEK = 7
    private const val DAYS_IN_FORTNIGHT = 14
    private const val MONTHS_IN_YEAR = 12
    private const val MONTHS_IN_DECADE = 120
    private const val MINUTES_IN_HOUR = 60
    private const val MINUTES_IN_DAY = 1440
    private const val NOON = 12

    /** The biggest count read: past this it is a figure of speech, or a number in some other sentence. */
    private const val MOST = 999

    private enum class Span { HOUR, DAY, WEEK, FORTNIGHT, MONTH, YEAR, DECADE }

    private val UNITS: Map<String, Span> = buildMap {
        put("hr", Span.HOUR)
        put("hrs", Span.HOUR)
        for (unit in Span.entries) {
            val name = unit.name.lowercase(Locale.ROOT)
            put(name, unit)
            put(name + "s", unit)
        }
    }

    private val NUMBERS: Map<String, Int> = buildMap {
        put("a", 1)
        put("an", 1)
        listOf("one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven", "twelve")
            .forEachIndexed { index, name -> put(name, index + 1) }
    }

    /** Holidays on a date of their own, as month and day; the longer names first. */
    private val HOLIDAYS: List<Pair<List<String>, Pair<Int, Int>>> = listOf(
        listOf("new", "year's", "eve") to (12 to 31),
        listOf("new", "years", "eve") to (12 to 31),
        listOf("new", "year's", "day") to (1 to 1),
        listOf("new", "years", "day") to (1 to 1),
        listOf("christmas", "eve") to (12 to 24),
        listOf("christmas", "day") to (12 to 25),
        listOf("boxing", "day") to (12 to 26),
        listOf("valentine's", "day") to (2 to 14),
        listOf("valentines", "day") to (2 to 14),
        listOf("christmas") to (12 to 25),
        listOf("xmas") to (12 to 25),
        listOf("halloween") to (10 to 31),
    )

    /** Before a holiday these make it a greeting, or a person. */
    private val GREETINGS = setOf("merry", "happy", "father", "white")

    private val PAST_WORDS = setOf("last", "previous", "past")

    /**
     * Before "fortnight" or "decade" these make it a length of time, or one
     * already named: "for a decade", "once a fortnight", "this decade".
     */
    private val NOT_AHEAD = PAST_WORDS + setOf(
        "the", "this", "that", "every", "each", "per", "my", "your", "his", "her", "our", "their", "its",
        "whole", "entire", "full", "first", "second", "third", "final", "new", "same", "other", "another", "half",
        "of", "for", "over", "under", "than", "about", "around", "almost", "nearly", "since", "during", "by",
        "once", "twice", "times", "took", "takes", "spent", "lasted", "lasts",
    )

    /** A word of the text, lowercase, and where it starts. */
    private class Word(val text: String, val start: Int)

    /**
     * The phrase that ends [text], or null. [nowMinute] is the minute of the
     * day, which the hour phrases need ("5 hours ago"); without it they stay
     * quiet. [hour24] is how their time is written.
     */
    fun find(text: String, todayJdn: Long, nowMinute: Int = -1, hour24: Boolean = true): DateSuggest.Hit? {
        if (todayJdn <= 0) return null
        val words = lastWords(text)
        if (words.isEmpty()) return null
        val hit = fixed(text, words, todayJdn)
            ?: weekday(text, words, todayJdn)
            ?: counted(text, words, todayJdn, nowMinute, hour24)
            ?: holiday(text, words, todayJdn)
        return hit?.takeIf { startsFree(text, it.start) }
    }

    /**
     * A bare span that ends [text], "2 days", as the day that long from now:
     * the unit chip answers it in hours, and this is the date beside that.
     */
    fun ahead(text: String, todayJdn: Long): DateSuggest.Hit? {
        if (todayJdn <= 0) return null
        val words = lastWords(text)
        val unit = UNITS[words.firstOrNull()?.text]?.takeIf { it != Span.HOUR } ?: return null
        val (count, first) = countAt(words, 1) ?: return null
        val start = words[first].start
        if (!startsFree(text, start)) return null
        return dated(text, start, moved(todayJdn, unit, count) ?: return null, todayJdn)
    }

    /**
     * "fortnight" or "decade" with nothing to say which way it points, or with
     * "a", "in" or "next" in front: the day that far ahead (#413). Read whether
     * More date words is on or not, as [DateSuggest] reads "next week".
     */
    fun aheadByDefault(text: String, todayJdn: Long): DateSuggest.Hit? {
        if (todayJdn <= 0) return null
        val words = lastWords(text)
        // The singular only: "decades" is a length, or a time gone by.
        val unit = when (words.firstOrNull()?.text) {
            "fortnight" -> Span.FORTNIGHT
            "decade" -> Span.DECADE
            else -> return null
        }
        var first = 0
        val lead = words.getOrNull(1)?.text
        if (lead == "a" || lead == "one" || lead == "next") first = 1
        if (lead != "next" && words.getOrNull(first + 1)?.text == "in") first++
        val before = words.getOrNull(first + 1)?.text
        if (before != null && (before in NOT_AHEAD || before in NUMBERS || before.toIntOrNull() != null)) return null
        val start = words[first].start
        if (!startsFree(text, start)) return null
        return dated(text, start, moved(todayJdn, unit, 1) ?: return null, todayJdn)
    }

    private fun fixed(text: String, words: List<Word>, today: Long): DateSuggest.Hit? {
        val last = words[0].text
        val before = words.getOrNull(1)?.text
        fun at(index: Int, jdn: Long?) = jdn?.let { dated(text, words[index].start, it, today) }
        return when {
            last == "today" -> at(0, today)
            last == "yesterday" && before == "before" && words.getOrNull(2)?.text == "day" -> at(2, today - 2)
            last == "yesterday" -> at(0, today - 1)
            before == "last" && last == "week" -> at(1, today - DAYS_IN_WEEK)
            before == "last" && last == "fortnight" -> at(1, today - DAYS_IN_FORTNIGHT)
            before == "last" && last == "month" -> at(1, addMonths(today, -1))
            before == "last" && last == "year" -> at(1, addMonths(today, -MONTHS_IN_YEAR))
            before == "last" && last == "decade" -> at(1, addMonths(today, -MONTHS_IN_DECADE))
            before == "next" && last == "fortnight" -> at(1, today + DAYS_IN_FORTNIGHT)
            before == "next" && last == "year" -> at(1, addMonths(today, MONTHS_IN_YEAR))
            before == "next" && last == "decade" -> at(1, addMonths(today, MONTHS_IN_DECADE))
            else -> null
        }
    }

    /** "last friday": the latest one behind today. */
    private fun weekday(text: String, words: List<Word>, today: Long): DateSuggest.Hit? {
        if (words.getOrNull(1)?.text !in PAST_WORDS) return null
        val target = DateSuggest.weekdayNames[words[0].text] ?: return null
        val back = (CalendarSystems.dayOfWeek(today) - target + DAYS_IN_WEEK) % DAYS_IN_WEEK
        val jdn = today - if (back == 0) DAYS_IN_WEEK else back
        // The phrase names the weekday already, so only the date is added.
        return dated(text, words[1].start, jdn, today).let { it.copy(annotation = it.display.substringAfter(", ")) }
    }

    /** "3 weeks ago", "in 2 years", "a fortnight from now". */
    private fun counted(text: String, words: List<Word>, today: Long, nowMinute: Int, hour24: Boolean): DateSuggest.Hit? {
        val last = words[0].text
        val back = last == "ago"
        val fromNow = last == "now" && words.getOrNull(1)?.text == "from"
        val at = when {
            back -> 1
            fromNow -> 2
            else -> 0
        }
        val unit = UNITS[words.getOrNull(at)?.text] ?: return null
        val (count, first) = countAt(words, at + 1) ?: return null
        val start = if (back || fromNow) {
            first
        } else {
            (first + 1).takeIf { words.getOrNull(it)?.text == "in" } ?: return null
        }
        val signed = if (back) -count else count
        if (unit != Span.HOUR) return dated(text, words[start].start, moved(today, unit, signed) ?: return null, today)
        if (nowMinute < 0) return null
        val minute = nowMinute + signed * MINUTES_IN_HOUR
        val clock = clock(Math.floorMod(minute, MINUTES_IN_DAY), hour24)
        val day = dated(text, words[start].start, today + Math.floorDiv(minute, MINUTES_IN_DAY), today)
        return day.copy(annotation = "${day.annotation} $clock", display = "${day.display}, $clock", timed = true)
    }

    private fun holiday(text: String, words: List<Word>, today: Long): DateSuggest.Hit? {
        val (name, date) = HOLIDAYS.firstOrNull { (name, _) ->
            name.size <= words.size && name.indices.all { words[name.size - 1 - it].text == name[it] }
        } ?: return null
        val before = words.getOrNull(name.size)?.text
        if (before in GREETINGS) return null
        val year = CalendarSystems.jdnToGregorian(today).year
        fun on(year: Int) = CalendarSystems.gregorianToJdn(year, date.first, date.second)
        val past = before == "last"
        val jdn = when {
            past -> if (on(year) < today) on(year) else on(year - 1)
            on(year) >= today -> on(year)
            else -> on(year + 1)
        }
        val first = if (past || before == "next") name.size else name.size - 1
        return dated(text, words[first].start, jdn, today)
    }

    /** The count that ends at [index] of [words], with the index of its first word: "3", "a", "a couple of". */
    private fun countAt(words: List<Word>, index: Int): Pair<Int, Int>? {
        val word = words.getOrNull(index)?.text ?: return null
        if (word == "of" && words.getOrNull(index + 1)?.text == "couple" && words.getOrNull(index + 2)?.text == "a") {
            return 2 to index + 2
        }
        val count = NUMBERS[word] ?: word.toIntOrNull() ?: return null
        return if (count in 1..MOST) count to index else null
    }

    private fun moved(today: Long, unit: Span, count: Int): Long? = when (unit) {
        Span.HOUR -> null
        Span.DAY -> today + count
        Span.WEEK -> today + DAYS_IN_WEEK.toLong() * count
        Span.FORTNIGHT -> today + DAYS_IN_FORTNIGHT.toLong() * count
        Span.MONTH -> addMonths(today, count)
        Span.YEAR -> addMonths(today, MONTHS_IN_YEAR * count)
        Span.DECADE -> addMonths(today, MONTHS_IN_DECADE * count)
    }

    /** [months] on from [jdn], or back, the day kept where the shorter month allows; null before the year 1. */
    private fun addMonths(jdn: Long, months: Int): Long? {
        val from = CalendarSystems.jdnToGregorian(jdn)
        val index = from.year * MONTHS_IN_YEAR + (from.month - 1) + months
        if (index < MONTHS_IN_YEAR) return null
        val year = index / MONTHS_IN_YEAR
        val month = index % MONTHS_IN_YEAR + 1
        return CalendarSystems.gregorianToJdn(year, month, from.day.coerceAtMost(CalendarSystems.gregorianMonthLength(year, month)))
    }

    /** The hit from [start] to the end of [text], with the whole date in brackets, its year when it is not this one. */
    private fun dated(text: String, start: Int, jdn: Long, today: Long): DateSuggest.Hit =
        DateSuggest.hit(text, start, jdn, annotation = "", todayJdn = today)
            .let { it.copy(annotation = it.display.replace(",", "")) }

    private fun clock(minute: Int, hour24: Boolean): String {
        val hour = minute / MINUTES_IN_HOUR
        val minutes = (minute % MINUTES_IN_HOUR).toString().padStart(2, '0')
        if (hour24) return "${hour.toString().padStart(2, '0')}:$minutes"
        val twelve = if (hour % NOON == 0) NOON else hour % NOON
        return "$twelve:$minutes ${if (hour < NOON) "am" else "pm"}"
    }

    /** The words that end [text], the last one first, with single or more spaces between them and nothing else. */
    private fun lastWords(text: String): List<Word> {
        val out = ArrayList<Word>(MOST_WORDS)
        var end = text.length
        while (out.size < MOST_WORDS) {
            var start = end
            while (start > 0 && isWordChar(text[start - 1])) start--
            if (start == end) break
            out += Word(text.substring(start, end).lowercase(Locale.ROOT).replace('’', '\''), start)
            end = start
            while (end > 0 && text[end - 1] == ' ') end--
            if (end == start) break
        }
        return out
    }

    private fun isWordChar(c: Char): Boolean = c.isLetterOrDigit() || c == '\'' || c == '’'

    /** Whether a phrase may start at [start]: not in the middle of a decimal, a tag, a path or a name. */
    private fun startsFree(text: String, start: Int): Boolean =
        start == 0 || text[start - 1].isWhitespace() || text[start - 1] in "([{\"“‘*~"
}
