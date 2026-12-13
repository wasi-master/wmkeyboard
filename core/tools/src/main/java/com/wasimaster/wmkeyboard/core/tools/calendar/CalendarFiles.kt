package com.wasimaster.wmkeyboard.core.tools.calendar

import android.content.Context
import android.provider.CalendarContract.Events
import android.provider.CalendarContract.Reminders
import com.wasimaster.wmkeyboard.core.tools.DeviceCalendar
import com.wasimaster.wmkeyboard.core.tools.DeviceCalendarWrite
import java.util.TimeZone

/** What an import came to: events [added], ones the calendar [already] had, and ones it refused. */
data class CalendarImport(val added: Int, val already: Int, val failed: Int)

/** A calendar as a file, and how many events are in it. */
class CalendarExport(val bytes: ByteArray, val events: Int)

/**
 * The phone's calendars as .ics files (#1789): [Ics] for the format, the calendar provider for the
 * events. Every call blocks; run it off the main thread. Reading a file needs no permission,
 * [addTo] needs WRITE_CALENDAR and [export] READ_CALENDAR.
 */
object CalendarFiles {

    /** [bytes] as a calendar file, or null when it is not one. */
    fun read(bytes: ByteArray): IcsFile? = Ics.read(bytes, TimeZone.getDefault()) { name ->
        runCatching { android.icu.util.TimeZone.getIDForWindowsID(name, null) }.getOrNull()
    }

    /**
     * Adds [file]'s events to [calendarId], leaving out those already there. [onProgress] hears how
     * many of how many are done. An event the calendar refuses is counted and the rest go on.
     */
    fun addTo(context: Context, calendarId: Long, file: IcsFile, onProgress: (Int, Int) -> Unit = { _, _ -> }): CalendarImport {
        val uids = HashSet<String>()
        val same = HashSet<String>()
        for (row in rows(context, calendarId)) {
            if (row.originalId != null) continue
            row.uid?.let(uids::add)
            same += Ics.sameKey(row.title, row.start, row.allDay, row.rrule)
        }
        val plan = Ics.plan(file, uids, same)
        var added = 0
        var failed = 0
        plan.toAdd.forEachIndexed { i, series ->
            onProgress(i, plan.toAdd.size)
            if (add(context, calendarId, series)) added++ else failed++
        }
        return CalendarImport(added, plan.already, failed + file.unreadable)
    }

    private fun add(context: Context, calendarId: Long, series: IcsSeries): Boolean {
        val written = DeviceCalendarWrite.apply(context, listOf(CalendarOp.Insert(row(calendarId, series.event), series.event.reminders, emptyList())))
        val id = written.insertedId ?: return false
        for (change in series.changes) {
            val due = change.recurrenceId ?: continue
            val row = if (change.cancelled) null else row(calendarId, change).copy(rrule = null, duration = null, dtEnd = change.end)
            // One occurrence the provider will not change leaves the series itself in place.
            DeviceCalendarWrite.apply(context, listOf(CalendarOp.InsertException(id, due, row, change.reminders)))
        }
        return true
    }

    private fun row(calendarId: Long, e: IcsEvent) = EventRow(
        calendarId = calendarId,
        title = e.title,
        location = e.location,
        notes = e.notes,
        dtStart = e.start,
        dtEnd = if (e.repeats) null else e.end,
        duration = if (e.repeats) EventTimes.duration(e.end - e.start, e.allDay) else null,
        rrule = e.rrule,
        timezone = e.zoneId,
        allDay = e.allDay,
        availability = if (e.free) Availability.FREE else Availability.BUSY,
        uid = e.uid,
        exdate = Ics.dates(e.exdates),
        rdate = Ics.dates(e.rdates),
    )

    /** Every event of [calendarId], the file named [name]; null when the calendar cannot be read. */
    fun export(context: Context, calendarId: Long, name: String): CalendarExport? {
        if (!DeviceCalendar.canRead(context)) return null
        val rows = rows(context, calendarId)
        val reminders = reminders(context)
        val series = rows.filter { it.originalId == null }.associateBy { it.id }
        // An occurrence called off on its own is an EXDATE of its series, which every calendar reads.
        val gone = rows.filter { it.cancelled && it.originalId != null && it.due != null }.groupBy({ it.originalId }, { it.due!! })
        val events = rows.mapNotNull { row ->
            if (row.cancelled) return@mapNotNull null
            val master = row.originalId?.let { series[it] }
            row.event(
                uid = uid(master ?: row),
                due = row.due.takeIf { master != null },
                gone = gone[row.id].orEmpty(),
                reminders = reminders[row.id].orEmpty(),
            )
        }
        return CalendarExport(Ics.write(name, events, System.currentTimeMillis()), events.count { it.recurrenceId == null })
    }

    /** The event's own UID, or one that stays the same from one export to the next. */
    private fun uid(row: Row): String = row.uid ?: "${row.id}-${row.start / 1000}@wmkeyboard.app"

    private class Row(
        val id: Long,
        val uid: String?,
        val title: String,
        val location: String,
        val notes: String,
        val start: Long,
        val end: Long,
        val rrule: String?,
        val rdate: String?,
        val exdate: String?,
        val allDay: Boolean,
        val zone: String,
        val free: Boolean,
        val cancelled: Boolean,
        val originalId: Long?,
        /** When this changed occurrence was due. */
        val due: Long?,
    ) {
        fun event(uid: String, due: Long?, gone: List<Long>, reminders: List<Int>) = IcsEvent(
            uid = uid,
            title = title,
            location = location,
            notes = notes,
            allDay = allDay,
            start = start,
            end = end,
            zoneId = zone,
            rrule = rrule,
            exdates = (Ics.dates(exdate) + gone).distinct(),
            rdates = Ics.dates(rdate),
            recurrenceId = due,
            free = free,
            reminders = reminders,
        )
    }

    private val PROJECTION = arrayOf(
        Events._ID, // 0
        Events.UID_2445, // 1
        Events.TITLE, // 2
        Events.EVENT_LOCATION, // 3
        Events.DESCRIPTION, // 4
        Events.DTSTART, // 5
        Events.DTEND, // 6
        Events.DURATION, // 7
        Events.RRULE, // 8
        Events.RDATE, // 9
        Events.EXDATE, // 10
        Events.ALL_DAY, // 11
        Events.EVENT_TIMEZONE, // 12
        Events.AVAILABILITY, // 13
        Events.STATUS, // 14
        Events.ORIGINAL_ID, // 15
        Events.ORIGINAL_INSTANCE_TIME, // 16
    )

    private fun rows(context: Context, calendarId: Long): List<Row> {
        val out = ArrayList<Row>()
        runCatching {
            context.contentResolver.query(
                Events.CONTENT_URI, PROJECTION, "${Events.CALENDAR_ID} = ? AND ${Events.DELETED} = 0", arrayOf(calendarId.toString()), "${Events.DTSTART} ASC",
            )?.use { c ->
                while (c.moveToNext()) {
                    val start = c.getLong(5)
                    val allDay = c.getInt(11) != 0
                    val length = EventTimes.parseDuration(c.getString(7)) ?: if (allDay) EventDraft.DAY_MS else 0L
                    out += Row(
                        id = c.getLong(0),
                        uid = c.getString(1)?.takeIf { it.isNotBlank() },
                        title = c.getString(2).orEmpty(),
                        location = c.getString(3).orEmpty(),
                        notes = c.getString(4).orEmpty(),
                        start = start,
                        end = if (c.isNull(6)) start + length else c.getLong(6),
                        rrule = c.getString(8)?.takeIf { it.isNotBlank() },
                        rdate = c.getString(9),
                        exdate = c.getString(10),
                        allDay = allDay,
                        zone = c.getString(12)?.takeIf { it.isNotBlank() } ?: TimeZone.getDefault().id,
                        free = c.getInt(13) == Events.AVAILABILITY_FREE,
                        cancelled = !c.isNull(14) && c.getInt(14) == Events.STATUS_CANCELED,
                        originalId = if (c.isNull(15)) null else c.getLong(15),
                        due = if (c.isNull(16)) null else c.getLong(16),
                    )
                }
            }
        }
        return out
    }

    /** Every reminder on the phone by its event: one question, where asking per event would be thousands. */
    private fun reminders(context: Context): Map<Long, List<Int>> {
        val out = HashMap<Long, MutableList<Int>>()
        runCatching {
            context.contentResolver.query(Reminders.CONTENT_URI, arrayOf(Reminders.EVENT_ID, Reminders.MINUTES), null, null, null)?.use { c ->
                while (c.moveToNext()) {
                    // Below zero is "the calendar's usual", which names no time.
                    val minutes = c.getInt(1)
                    if (minutes >= 0) out.getOrPut(c.getLong(0)) { ArrayList() }.add(minutes)
                }
            }
        }
        return out.mapValues { (_, list) -> list.distinct().sorted() }
    }
}
