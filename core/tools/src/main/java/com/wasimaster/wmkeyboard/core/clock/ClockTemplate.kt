package com.wasimaster.wmkeyboard.core.clock

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * A time format of the user's own (Telegram 16736, #1852): text with tokens in
 * braces, such as `{city}: {time}\n` or `{time} in {city}. `. The clock tool,
 * the planner, the Timestamp tool and a key bound to it all write one the same
 * way.
 *
 * `{date:PATTERN}` and `{hijri:PATTERN}` take any date pattern, as the
 * snippets' `{date:…}` does. `\n` and `\t` typed as two characters are a line
 * break and a tab, and a brace that names nothing here stays as it is.
 */
object ClockTemplate {

    /** What a template can say, by the word between its braces. */
    enum class Token(val word: String) {
        /** The time in the clock's own 12 or 24 hours. */
        TIME("time"),
        TIME_12("time12"),
        TIME_24("time24"),

        /** "Monday, December 14, 2026". */
        DATE("date"),

        /** "Mon, Dec 14". */
        SHORT_DATE("shortdate"),
        WEEKDAY("weekday"),

        /** "Rajab 5, 1448 AH". */
        HIJRI("hijri"),
        CITY("city"),

        /** "UTC+3". */
        OFFSET("offset"),

        /** "in 3 hours". */
        RELATIVE("relative"),
        ISO("iso"),
        UNIX("unix"),
        ;

        val text: String get() = "{$word}"
    }

    /** Longest template kept, so a paste into the editor cannot fill the settings. */
    const val MAX_LENGTH = 200

    private val byWord = Token.entries.associateBy { it.word }
    private val TOKEN = Regex("""\{([a-z0-9]{2,12})(?::([^\}\n]{1,60}))?\}""")

    /** Whether [text] is a template, with at least one token this build knows, rather than an [InsertFormat] id. */
    fun isTemplate(text: String?): Boolean = text != null && TOKEN.findAll(text).any { it.groupValues[1] in byWord }

    /** [template] for the instant [at] in [zone], whose place is called [place]. */
    @Suppress("detekt.LongParameterList")
    fun render(
        template: String,
        at: Long,
        zone: TimeZone,
        hour24: Boolean,
        place: String,
        relative: (Long) -> String,
        locale: Locale = Locale.getDefault(),
    ): String = TOKEN.replace(template.replace("\\n", "\n").replace("\\t", "\t")) { match ->
        val pattern = match.groupValues[2]
        val text = when (byWord[match.groupValues[1]]) {
            null -> match.value
            Token.TIME -> ClockFormats.time(at, zone, hour24, locale)
            Token.TIME_12 -> ClockFormats.time(at, zone, hour24 = false, locale = locale)
            Token.TIME_24 -> ClockFormats.time(at, zone, hour24 = true, locale = locale)
            Token.DATE -> if (pattern.isEmpty()) ClockFormats.longDate(at, zone, locale) else dated(pattern, at, zone, locale)
            Token.SHORT_DATE -> ClockFormats.shortDate(at, zone, locale)
            Token.WEEKDAY -> dated("EEEE", at, zone, locale)
            Token.HIJRI -> ClockFormats.hijriDate(at, zone, locale, pattern.ifEmpty { null })
            Token.CITY -> place
            Token.OFFSET -> utcOffsetLabel(zone.getOffset(at) / 60_000)
            Token.RELATIVE -> relative(at)
            Token.ISO -> ClockFormats.iso(at, zone)
            Token.UNIX -> (at / 1000).toString()
        }
        text
    }

    /** Empty for a pattern that is not one, as a snippet's is. */
    private fun dated(pattern: String, at: Long, zone: TimeZone, locale: Locale): String =
        runCatching { SimpleDateFormat(pattern, locale).apply { timeZone = zone }.format(Date(at)) }.getOrDefault("")
}
