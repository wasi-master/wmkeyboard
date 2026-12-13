package com.wasimaster.wmkeyboard.core.tools.calendar

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * One VEVENT of an iCalendar file (RFC 5545), in the calendar provider's terms: epoch millis, an
 * all-day event at UTC midnights with its end exclusive, the repeat rule as text.
 */
data class IcsEvent(
    val uid: String,
    val title: String = "",
    val location: String = "",
    val notes: String = "",
    val allDay: Boolean = false,
    val start: Long,
    val end: Long,
    /** The zone its wall-clock times are in, by a name Android knows. */
    val zoneId: String,
    val rrule: String? = null,
    /** Occurrences left out of the series and added to it, as the starts they had or have. */
    val exdates: List<Long> = emptyList(),
    val rdates: List<Long> = emptyList(),
    /** Set on one changed occurrence: when it was due before the change. */
    val recurrenceId: Long? = null,
    val cancelled: Boolean = false,
    val free: Boolean = false,
    /** Minutes before the start. */
    val reminders: List<Int> = emptyList(),
    val sequence: Int = 0,
) {
    val repeats: Boolean get() = rrule != null || rdates.isNotEmpty()
}

/** What an .ics file held: its events, and how many more had no start this reader could make out. */
data class IcsFile(val events: List<IcsEvent>, val unreadable: Int)

/** An event to add, with the occurrences of it that were changed or called off on their own. */
data class IcsSeries(val event: IcsEvent, val changes: List<IcsEvent>)

/** [toAdd] is new to the calendar; [already] events are in it. */
data class IcsPlan(val toAdd: List<IcsSeries>, val already: Int)

/**
 * Reads and writes iCalendar files (#1789). Pure, so every corner of the format is tested without
 * a provider; `CalendarFiles` does the calendar's side.
 *
 * The reader takes files as other calendars really write them: lines folded in the middle of a
 * letter, bare line feeds, Outlook's zone names, times whose zone only a VTIMEZONE explains. An
 * event it cannot place in time is counted and left out, never a reason to refuse the file.
 * Tasks, journals and free/busy blocks are not events and are passed over. So are the people
 * invited: adding them to a synced calendar would send every one of them an invitation.
 */
object Ics {
    const val MIME_TYPE = "text/calendar"
    const val FILE_EXTENSION = "ics"

    private const val MAX_LINE_OCTETS = 75
    private const val PRODUCT = "-//WM Keyboard//Calendar//EN"

    // region Reading

    private class Line(val name: String, val params: Map<String, String>, val value: String)

    private class Block(val name: String) {
        val lines = ArrayList<Line>()
        val blocks = ArrayList<Block>()

        fun line(name: String): Line? = lines.firstOrNull { it.name == name }
        fun value(name: String): String? = line(name)?.value
        fun all(name: String): List<Line> = lines.filter { it.name == name }
        fun blocks(name: String): List<Block> = blocks.filter { it.name == name }
    }

    /**
     * [bytes] as a calendar file, or null when it is not one. [phoneZone] is what a time with no
     * zone means, and [windowsZone] names the zone Outlook calls, say, "W. Europe Standard Time".
     */
    fun read(
        bytes: ByteArray,
        phoneZone: TimeZone = TimeZone.getDefault(),
        windowsZone: (String) -> String? = { null },
    ): IcsFile? {
        val calendars = blocksOf(unfold(bytes)).filter { it.name == "VCALENDAR" }
        if (calendars.isEmpty()) return null
        val events = ArrayList<IcsEvent>()
        var unreadable = 0
        for (calendar in calendars) {
            val zones = Zones(calendar, phoneZone, windowsZone)
            for (block in calendar.blocks("VEVENT")) {
                val event = runCatching { event(block, zones) }.getOrNull()
                if (event == null) unreadable++ else events += event
            }
        }
        // The same event twice in one file: the newer SEQUENCE is the one that counts.
        val newest = LinkedHashMap<Pair<String, Long?>, IcsEvent>()
        for (e in events) {
            val key = e.uid to e.recurrenceId
            val held = newest[key]
            if (held == null || e.sequence >= held.sequence) newest[key] = e
        }
        return IcsFile(newest.values.toList(), unreadable)
    }

    /**
     * The file's lines, joined where they were folded. Joining happens on the bytes: a writer that
     * folds at 75 octets can cut an accented letter in two.
     */
    private fun unfold(bytes: ByteArray): List<String> {
        val raw = String(bytes, Charsets.ISO_8859_1).removePrefix("ï»¿")
        val out = ArrayList<StringBuilder>()
        for (line in raw.lineSequence()) {
            if (line.isNotEmpty() && (line[0] == ' ' || line[0] == '\t') && out.isNotEmpty()) {
                out.last().append(line, 1, line.length)
            } else if (line.isNotBlank()) {
                out += StringBuilder(line)
            }
        }
        return out.map { String(it.toString().toByteArray(Charsets.ISO_8859_1), Charsets.UTF_8) }
    }

    private fun blocksOf(lines: List<String>): List<Block> {
        val top = Block("")
        val open = ArrayList<Block>().apply { add(top) }
        for (text in lines) {
            val line = line(text) ?: continue
            when (line.name) {
                "BEGIN" -> {
                    val block = Block(line.value.trim().uppercase(Locale.ROOT))
                    open.last().blocks += block
                    open += block
                }
                "END" -> {
                    // To the block being closed, so one with no END of its own does not swallow the rest.
                    val name = line.value.trim().uppercase(Locale.ROOT)
                    val at = open.indexOfLast { it.name == name }
                    if (at > 0) while (open.size > at) open.removeAt(open.size - 1)
                }
                else -> open.last().lines += line
            }
        }
        return top.blocks
    }

    /** `NAME;PARAM=VALUE;PARAM="VA:LUE":text`; null when there is no colon outside quotes. */
    private fun line(text: String): Line? {
        var quoted = false
        val cuts = ArrayList<Int>()
        var colon = -1
        for (i in text.indices) {
            val c = text[i]
            if (c == '"') {
                quoted = !quoted
            } else if (!quoted && c == ';') {
                cuts += i
            } else if (!quoted && c == ':') {
                colon = i
                break
            }
        }
        if (colon <= 0) return null
        val parts = (listOf(-1) + cuts + colon).zipWithNext { a, b -> text.substring(a + 1, b) }
        val params = HashMap<String, String>()
        for (part in parts.drop(1)) {
            val eq = part.indexOf('=')
            if (eq > 0) params[part.substring(0, eq).trim().uppercase(Locale.ROOT)] = part.substring(eq + 1).trim().replace("\"", "")
        }
        return Line(parts[0].trim().uppercase(Locale.ROOT), params, text.substring(colon + 1))
    }

    /** A time as read: the instant, whether it was a bare date, and the zone it was said in (null for UTC). */
    private class Moment(val millis: Long, val dateOnly: Boolean, val zone: TimeZone?)

    private fun event(block: Block, zones: Zones): IcsEvent? {
        val startLine = block.line("DTSTART") ?: return null
        val begin = moment(startLine.value, startLine, zones) ?: return null
        val endLine = block.line("DTEND")
        val ending = endLine?.let { moment(it.value, it, zones) }
        val length = block.value("DURATION")?.let { EventTimes.parseDuration(it) }
        var start = begin.millis
        var end = when {
            ending != null && ending.dateOnly == begin.dateOnly -> ending.millis
            length != null -> start + length
            else -> start
        }
        var allDay = begin.dateOnly
        if (!allDay && block.value("X-MICROSOFT-CDO-ALLDAYEVENT")?.trim().equals("TRUE", ignoreCase = true)) {
            // Outlook's whole day: midnight to midnight where it was made.
            val zone = begin.zone ?: zones.phone
            if (EventTimes.minuteOfDay(start, zone) == 0) {
                allDay = true
                val lastDay = EventDate.of(maxOf(end, start), zone)
                start = EventTimes.millis(EventDate.of(start, zone), 0, EventDraft.UTC)
                end = EventTimes.millis(lastDay, 0, EventDraft.UTC)
            }
        }
        // An end is the moment after; a day with none said runs to the next midnight.
        end = if (allDay) maxOf(end, start + EventDraft.DAY_MS) else maxOf(end, start)
        val ruleZone = begin.zone ?: EventDraft.UTC
        val rules = block.all("RRULE").map { rule(it.value, allDay, ruleZone) }.filter { it.isNotEmpty() }
        val rdates = block.all("RDATE").flatMap { moments(it, zones, allDay, begin) }.filter { it != start }.distinct()
        val repeats = rules.isNotEmpty() || rdates.isNotEmpty()
        val uid = block.value("UID")?.trim().orEmpty()
        return IcsEvent(
            uid = uid.ifEmpty { "$start-${text(block.value("SUMMARY")).hashCode()}" },
            title = text(block.value("SUMMARY")).trim(),
            location = text(block.value("LOCATION")).trim(),
            notes = notes(text(block.value("DESCRIPTION")).trim(), block.value("URL")?.trim().orEmpty()),
            allDay = allDay,
            start = start,
            end = end,
            zoneId = when {
                allDay -> "UTC"
                begin.zone != null -> begin.zone.id
                // Said in UTC. A series has to keep to it, or its hour would move with summer time;
                // a single event is the same instant in the phone's own zone, where it reads better.
                repeats -> "UTC"
                else -> zones.phone.id
            },
            rrule = rules.joinToString("\n").ifEmpty { null },
            exdates = block.all("EXDATE").flatMap { moments(it, zones, allDay, begin) }.distinct(),
            rdates = rdates,
            recurrenceId = block.line("RECURRENCE-ID")?.let { moments(it, zones, allDay, begin).firstOrNull() },
            cancelled = block.value("STATUS")?.trim().equals("CANCELLED", ignoreCase = true),
            free = block.value("TRANSP")?.trim().equals("TRANSPARENT", ignoreCase = true),
            reminders = block.blocks("VALARM").mapNotNull { reminder(it, start, end) }.distinct().sorted(),
            sequence = block.value("SEQUENCE")?.trim()?.toIntOrNull() ?: 0,
        )
    }

    /** The event's link at the end of its notes, the one place here that can hold it, unless they have it already. */
    private fun notes(description: String, url: String): String = when {
        url.isEmpty() || url in description -> description
        description.isEmpty() -> url
        else -> description + "\n" + url
    }

    /**
     * A list of occurrences (EXDATE, RDATE, RECURRENCE-ID) of the event that starts at [begin], as
     * starts it can have: a UTC midnight for an all-day event, the event's hour for a timed one whose
     * writer named only the day.
     */
    private fun moments(line: Line, zones: Zones, allDay: Boolean, begin: Moment): List<Long> =
        line.value.split(',').mapNotNull { one ->
            // An RDATE may be a period; its start is the occurrence.
            val m = moment(one.substringBefore('/'), line, zones) ?: return@mapNotNull null
            val said = m.zone ?: EventDraft.UTC
            val home = begin.zone ?: EventDraft.UTC
            when {
                allDay && !m.dateOnly -> EventTimes.millis(EventDate.of(m.millis, said), 0, EventDraft.UTC)
                !allDay && m.dateOnly -> EventTimes.millis(EventDate.of(m.millis, said), EventTimes.minuteOfDay(begin.millis, home), home)
                else -> m.millis
            }
        }

    private val TIME = Regex("""(\d{4})(\d{2})(\d{2})(?:T(\d{2})(\d{2})(\d{2})?(Z)?)?""")

    /** `20261219`, `20261219T093000Z`, or a wall time in the line's TZID (the phone's zone with none). */
    private fun moment(value: String, line: Line, zones: Zones): Moment? {
        val m = TIME.matchEntire(value.trim().uppercase(Locale.ROOT)) ?: return null
        val (y, mo, d, h, mi, s, z) = m.destructured
        if (mo.toInt() !in 1..12 || d.toInt() !in 1..31) return null
        if (h.isEmpty()) return Moment(EventTimes.millis(EventDate(y.toInt(), mo.toInt(), d.toInt()), 0, EventDraft.UTC), true, null)
        val zone = if (z.isNotEmpty()) null else zones.named(line.params["TZID"], y.toInt())
        val millis = Calendar.getInstance(zone ?: EventDraft.UTC).apply {
            clear()
            set(y.toInt(), mo.toInt() - 1, d.toInt(), h.toInt(), mi.toInt(), s.toIntOrNull() ?: 0)
        }.timeInMillis
        return Moment(millis, false, zone)
    }

    /**
     * The rule as the provider takes it. Its UNTIL is the one part that depends on the event: a date
     * for an all-day event, an instant in UTC for a timed one. Files mix the two up, and a date
     * under a timed event would lose the last day.
     */
    private fun rule(value: String, allDay: Boolean, zone: TimeZone): String =
        value.trim().uppercase(Locale.ROOT).split(';').filter { it.isNotBlank() }.joinToString(";") { part ->
            if (!part.startsWith("UNTIL=")) return@joinToString part
            val m = TIME.matchEntire(part.removePrefix("UNTIL=").trim()) ?: return@joinToString part
            val (y, mo, d, h, mi, s, z) = m.destructured
            if (allDay) return@joinToString "UNTIL=$y$mo$d"
            val until = if (h.isEmpty()) {
                EventTimes.millis(EventDate(y.toInt(), mo.toInt(), d.toInt()).plusDays(1), 0, zone) - 1000L
            } else {
                Calendar.getInstance(if (z.isEmpty()) zone else EventDraft.UTC).apply {
                    clear()
                    set(y.toInt(), mo.toInt() - 1, d.toInt(), h.toInt(), mi.toInt(), s.toIntOrNull() ?: 0)
                }.timeInMillis
            }
            "UNTIL=" + utc(until)
        }

    /** Minutes before the start, or null for an alarm after it, which the provider has no place for. */
    private fun reminder(alarm: Block, start: Long, end: Long): Int? {
        val trigger = alarm.line("TRIGGER") ?: return null
        val at = EventTimes.parseDuration(trigger.value)?.let { offset ->
            offset + if (trigger.params["RELATED"].equals("END", ignoreCase = true)) end else start
        } ?: TIME.matchEntire(trigger.value.trim().uppercase(Locale.ROOT))?.let { m ->
            val (y, mo, d, h, mi, s) = m.destructured
            if (h.isEmpty()) return null
            Calendar.getInstance(EventDraft.UTC).apply {
                clear()
                set(y.toInt(), mo.toInt() - 1, d.toInt(), h.toInt(), mi.toInt(), s.toIntOrNull() ?: 0)
            }.timeInMillis
        } ?: return null
        return ((start - at) / EventDraft.MINUTE_MS).takeIf { at <= start && it <= MAX_REMINDER_MINUTES }?.toInt()
    }

    private fun text(value: String?): String {
        if (value == null || '\\' !in value) return value.orEmpty()
        val out = StringBuilder(value.length)
        var i = 0
        while (i < value.length) {
            val c = value[i++]
            if (c != '\\' || i == value.length) {
                out.append(c)
                continue
            }
            when (val next = value[i++]) {
                'n', 'N' -> out.append('\n')
                '\\', ';', ',' -> out.append(next)
                else -> out.append(c).append(next)
            }
        }
        return out.toString()
    }

    /** The zones one calendar's times are in: by name where the name is known, by the file's own VTIMEZONE where not. */
    private class Zones(calendar: Block, val phone: TimeZone, private val windowsZone: (String) -> String?) {
        private val described = calendar.blocks("VTIMEZONE").associateBy { it.value("TZID")?.trim().orEmpty() }
        private val found = HashMap<String, TimeZone>()

        /** What a time with no zone means: the phone's, unless the file says otherwise. */
        private val floating = calendar.value("X-WR-TIMEZONE")?.trim()?.let(::known) ?: phone

        fun named(tzid: String?, year: Int): TimeZone {
            val id = tzid?.trim().orEmpty()
            if (id.isEmpty()) return floating
            return found.getOrPut(id) {
                val block = described[id]
                known(id)
                    ?: block?.value("X-LIC-LOCATION")?.trim()?.let(::known)
                    ?: block?.let { like(it, year) }
                    ?: floating
            }
        }

        private fun known(id: String): TimeZone? {
            if (id in IDS) return TimeZone.getTimeZone(id)
            // "/mozilla.org/20050126_1/Europe/Berlin" and its kind: the name is at the end.
            val parts = id.split('/').filter { it.isNotEmpty() }
            for (i in 1 until parts.size) {
                val tail = parts.drop(i).joinToString("/")
                if (tail in IDS) return TimeZone.getTimeZone(tail)
            }
            return windowsZone(id)?.takeIf { it in IDS }?.let { TimeZone.getTimeZone(it) }
        }

        /** A zone with the offsets [block] describes, the phone's own when it has them. */
        private fun like(block: Block, year: Int): TimeZone? {
            val standard = block.blocks("STANDARD").lastOrNull() ?: block.blocks("DAYLIGHT").lastOrNull() ?: return null
            val offset = offset(standard.value("TZOFFSETTO")) ?: return null
            val daylight = block.blocks("DAYLIGHT").lastOrNull().takeIf { it !== standard }
            val summer = daylight?.let { offset(it.value("TZOFFSETTO")) }
            // Looked at in the middle of the month after each change, when both have settled.
            val checks = if (daylight == null || summer == null) {
                (1..12).map { it to offset }
            } else {
                listOf(monthAfter(daylight) to summer, monthAfter(standard) to offset)
            }
            val candidates = listOf(phone.id) + TimeZone.getAvailableIDs(offset).sorted()
            return candidates.asSequence().map { TimeZone.getTimeZone(it) }.firstOrNull { zone ->
                checks.all { (month, want) -> zone.getOffset(EventTimes.millis(EventDate(year, month, 15), 12 * 60, EventDraft.UTC)) == want }
            }
        }

        private fun monthAfter(observance: Block): Int =
            (observance.value("DTSTART")?.trim()?.drop(4)?.take(2)?.toIntOrNull()?.takeIf { it in 1..12 } ?: 1) % 12 + 1

        private fun offset(text: String?): Int? {
            val m = OFFSET.matchEntire(text?.trim().orEmpty()) ?: return null
            val (sign, h, mi, s) = m.destructured
            val seconds = h.toInt() * 3600 + mi.toInt() * 60 + (s.toIntOrNull() ?: 0)
            return seconds * 1000 * if (sign == "-") -1 else 1
        }
    }

    private val IDS: Set<String> by lazy { TimeZone.getAvailableIDs().toHashSet() }
    private val OFFSET = Regex("""([+-])(\d{2})(\d{2})(\d{2})?""")
    private const val MAX_REMINDER_MINUTES = 40_320L

    // endregion

    /**
     * What of [file] to add to a calendar that already has events with the UIDs [uids] and the
     * [sameKey]s [same]. Importing a file twice, or an export back into the calendar it came from,
     * adds nothing the second time.
     */
    fun plan(file: IcsFile, uids: Set<String>, same: Set<String>): IcsPlan {
        val changes = file.events.filter { it.recurrenceId != null }.groupBy { it.uid }
        val masters = file.events.filter { it.recurrenceId == null }
        val masterUids = masters.mapTo(HashSet()) { it.uid }
        val toAdd = ArrayList<IcsSeries>()
        var already = 0
        for (event in masters) {
            if (event.cancelled) continue
            if (event.uid in uids || sameKey(event) in same) {
                already++
            } else {
                toAdd += IcsSeries(event, if (event.repeats) changes[event.uid].orEmpty() else emptyList())
            }
        }
        // A changed occurrence sent without its series, as an invitation to one meeting is, is an event by itself.
        for ((uid, loose) in changes) {
            if (uid in masterUids) continue
            for (event in loose) {
                if (event.cancelled) continue
                if (uid in uids || sameKey(event) in same) already++ else toAdd += IcsSeries(event.copy(rrule = null, recurrenceId = null), emptyList())
            }
        }
        return IcsPlan(toAdd, already)
    }

    /** Tells two copies of one event apart from two events, for the calendars that keep no UID. */
    fun sameKey(event: IcsEvent): String = sameKey(event.title, event.start, event.allDay, event.rrule)

    fun sameKey(title: String, start: Long, allDay: Boolean, rrule: String?): String =
        "${start / 1000}|$allDay|${if (rrule.isNullOrBlank()) "" else "r"}|${title.trim()}"

    /** An EXDATE or RDATE column: instants in UTC, which the provider reads with no zone in front. */
    fun dates(list: List<Long>): String? = list.ifEmpty { null }?.joinToString(",", transform = ::utc)

    /** An EXDATE or RDATE column back as instants; a `Zone;` in front names the zone of its wall times. */
    fun dates(column: String?): List<Long> {
        val text = column?.trim().orEmpty()
        if (text.isEmpty()) return emptyList()
        // Several lists are kept a line each.
        return text.split('\n').flatMap { row ->
            val zone = if (';' in row) TimeZone.getTimeZone(row.substringBefore(';')) else EventDraft.UTC
            row.substringAfter(';').split(',').mapNotNull { one ->
                val m = TIME.matchEntire(one.trim().uppercase(Locale.ROOT)) ?: return@mapNotNull null
                val (y, mo, d, h, mi, s, z) = m.destructured
                Calendar.getInstance(if (z.isNotEmpty() || h.isEmpty()) EventDraft.UTC else zone).apply {
                    clear()
                    set(y.toInt(), mo.toInt() - 1, d.toInt(), h.toIntOrNull() ?: 0, mi.toIntOrNull() ?: 0, s.toIntOrNull() ?: 0)
                }.timeInMillis
            }
        }
    }

    // region Writing

    /** [events] as an .ics file called [name], stamped [now]. */
    fun write(name: String, events: List<IcsEvent>, now: Long): ByteArray {
        val out = StringBuilder()
        fun line(text: String) = fold(text, out)
        line("BEGIN:VCALENDAR")
        line("VERSION:2.0")
        line("PRODID:$PRODUCT")
        line("CALSCALE:GREGORIAN")
        line("METHOD:PUBLISH")
        if (name.isNotBlank()) line("X-WR-CALNAME:" + escape(name))
        val year = EventDate.of(now, EventDraft.UTC).year
        events.filter { !it.allDay && !isUtc(it.zoneId) }.map { it.zoneId }.distinct().sorted().forEach { id ->
            zone(id, year).forEach(::line)
        }
        val series = events.filter { it.recurrenceId == null }.associateBy { it.uid }
        for (e in events) {
            line("BEGIN:VEVENT")
            line("UID:" + e.uid)
            line("DTSTAMP:" + utc(now))
            if (e.recurrenceId != null) line(at("RECURRENCE-ID", e.recurrenceId, series[e.uid] ?: e))
            line(at("DTSTART", e.start, e))
            if (e.end > e.start) line(at("DTEND", e.end, e))
            e.rrule?.split('\n')?.filter { it.isNotBlank() }?.forEach { line("RRULE:" + it.trim()) }
            e.rdates.forEach { line(at("RDATE", it, e)) }
            e.exdates.forEach { line(at("EXDATE", it, e)) }
            line("SUMMARY:" + escape(e.title))
            if (e.location.isNotEmpty()) line("LOCATION:" + escape(e.location))
            if (e.notes.isNotEmpty()) line("DESCRIPTION:" + escape(e.notes))
            line("TRANSP:" + if (e.free) "TRANSPARENT" else "OPAQUE")
            if (e.cancelled) line("STATUS:CANCELLED")
            for (minutes in e.reminders) {
                line("BEGIN:VALARM")
                line("ACTION:DISPLAY")
                line("DESCRIPTION:" + escape(e.title.ifEmpty { "Reminder" }))
                line(if (minutes == 0) "TRIGGER:PT0S" else "TRIGGER:-PT${minutes}M")
                line("END:VALARM")
            }
            line("END:VEVENT")
        }
        line("END:VCALENDAR")
        return out.toString().toByteArray(Charsets.UTF_8)
    }

    private fun at(name: String, millis: Long, e: IcsEvent): String = when {
        e.allDay -> "$name;VALUE=DATE:" + format(millis, "yyyyMMdd", EventDraft.UTC)
        isUtc(e.zoneId) -> "$name:" + utc(millis)
        else -> "$name;TZID=${e.zoneId}:" + format(millis, "yyyyMMdd'T'HHmmss", TimeZone.getTimeZone(e.zoneId))
    }

    private fun isUtc(id: String) = id.isBlank() || id == "UTC" || id == "GMT" || id == "Etc/UTC"

    private fun escape(text: String): String =
        text.replace("\\", "\\\\").replace("\r\n", "\n").replace('\r', '\n').replace("\n", "\\n").replace(";", "\\;").replace(",", "\\,")

    /** [text] at most 75 octets a line, never cutting a character in two. */
    private fun fold(text: String, out: StringBuilder) {
        var used = 0
        var i = 0
        while (i < text.length) {
            val code = text.codePointAt(i)
            val octets = when {
                code < 0x80 -> 1
                code < 0x800 -> 2
                code < 0x10000 -> 3
                else -> 4
            }
            if (used + octets > MAX_LINE_OCTETS) {
                out.append("\r\n ")
                // The space counts.
                used = 1
            }
            out.appendCodePoint(code)
            used += octets
            i += Character.charCount(code)
        }
        out.append("\r\n")
    }

    /**
     * The VTIMEZONE for [id], from how its clocks change in [year]. Most readers go by the name; this
     * is for the ones that do not know it.
     */
    private fun zone(id: String, year: Int): List<String> {
        val zone = TimeZone.getTimeZone(id)
        val from = EventTimes.millis(EventDate(year, 1, 1), 0, EventDraft.UTC)
        val until = EventTimes.millis(EventDate(year + 1, 1, 1), 0, EventDraft.UTC)
        val changes = changes(zone, from, until)
        val out = arrayListOf("BEGIN:VTIMEZONE", "TZID:$id")
        if (changes.size == 2) {
            for (at in changes) {
                val before = zone.getOffset(at - 1)
                val after = zone.getOffset(at)
                // The wall clock just before it changes is how the rule is written.
                val wall = at + before
                val date = EventDate.of(wall, EventDraft.UTC)
                val nth = NthWeekday.lastOf(date) ?: NthWeekday.of(date)
                val kind = if (after > before) "DAYLIGHT" else "STANDARD"
                out += "BEGIN:$kind"
                out += "DTSTART:" + format(wall, "yyyyMMdd'T'HHmmss", EventDraft.UTC)
                out += "TZOFFSETFROM:" + offset(before)
                out += "TZOFFSETTO:" + offset(after)
                out += "RRULE:FREQ=YEARLY;BYMONTH=${date.month};BYDAY=${nth.ordinal}${DAYS[nth.weekday]}"
                out += "END:$kind"
            }
        } else {
            val offset = offset(zone.getOffset(from))
            out += listOf("BEGIN:STANDARD", "DTSTART:19700101T000000", "TZOFFSETFROM:$offset", "TZOFFSETTO:$offset", "END:STANDARD")
        }
        out += "END:VTIMEZONE"
        return out
    }

    /** The instants [zone]'s offset changes between [from] and [until]. */
    private fun changes(zone: TimeZone, from: Long, until: Long): List<Long> {
        val out = ArrayList<Long>()
        var at = from
        while (at < until) {
            val next = at + EventDraft.DAY_MS
            if (zone.getOffset(at) != zone.getOffset(next)) {
                var low = at
                var high = next
                while (high - low > 1) {
                    val mid = (low + high) / 2
                    if (zone.getOffset(mid) == zone.getOffset(at)) low = mid else high = mid
                }
                out += high
            }
            at = next
        }
        return out
    }

    private fun offset(millis: Int): String {
        val minutes = Math.abs(millis) / 60_000
        return (if (millis < 0) "-" else "+") + "%02d%02d".format(Locale.ROOT, minutes / 60, minutes % 60)
    }

    private val DAYS = listOf("SU", "MO", "TU", "WE", "TH", "FR", "SA")

    private fun utc(millis: Long): String = format(millis, "yyyyMMdd'T'HHmmss'Z'", EventDraft.UTC)

    private fun format(millis: Long, pattern: String, zone: TimeZone): String =
        SimpleDateFormat(pattern, Locale.ROOT).apply { timeZone = zone }.format(Date(millis))

    // endregion
}
