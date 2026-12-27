package com.wasimaster.wmkeyboard.core.netlog

import com.wasimaster.wmkeyboard.core.util.SnapshotFile
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.util.TimeZone

/** Requests, failures and bytes, for one slice of the log (a day, a source, an hour). */
@Serializable
data class NetTally(
    @SerialName("n") val requests: Long = 0,
    @SerialName("f") val failures: Long = 0,
    @SerialName("dn") val bytesIn: Long = 0,
    @SerialName("up") val bytesOut: Long = 0,
) {
    val bytes: Long get() = bytesIn + bytesOut

    operator fun plus(other: NetTally) = NetTally(
        requests + other.requests,
        failures + other.failures,
        bytesIn + other.bytesIn,
        bytesOut + other.bytesOut,
    )

    companion object {
        val EMPTY = NetTally()

        fun of(entry: NetEntry) = NetTally(
            requests = entry.count.toLong(),
            failures = if (entry.failed) entry.count.toLong() else 0,
            bytesIn = entry.bytesIn,
            bytesOut = entry.bytesOut,
        )
    }
}

/**
 * One local calendar day of the log, as totals. Kept apart from the rows and
 * for longer than they are, so the screen's figures and charts stay right after
 * the oldest rows have been dropped to the row cap.
 *
 * [sources] and [hosts] are keyed by [NetSource.id] and host name. [hours] is
 * keyed by local hour (0..23), then source id. [hostSources] says which source
 * last reached each host, for the "Servers contacted" card's subtitle.
 */
@Serializable
data class NetDay(
    @SerialName("d") val epochDay: Int,
    @SerialName("t") val total: NetTally = NetTally.EMPTY,
    @SerialName("s") val sources: Map<String, NetTally> = emptyMap(),
    @SerialName("h") val hosts: Map<String, NetTally> = emptyMap(),
    @SerialName("hs") val hostSources: Map<String, String> = emptyMap(),
    @SerialName("hr") val hours: Map<Int, Map<String, NetTally>> = emptyMap(),
)

/**
 * The network activity log's data: the rows, the per-day totals, and the day
 * each host was first contacted. Pure apart from the two files it is handed, so
 * it is tested without a device; [NetLog] is the process-wide front end.
 *
 * **Bursts are merged when written.** A request that matches one of the last
 * few rows (same source, method, host, route, status class, incognito and
 * background flags) within [MERGE_WINDOW_MS] of that row's last request joins
 * it: the count goes up, the bytes and durations add, and the row moves to the
 * top. The GIF grid fires dozens of thumbnail requests a minute; without this a
 * single GIF session would push the whole day out of the [MAX_ROWS] cap and
 * the timeline would be a wall of identical lines.
 *
 * **Storage.** The rows are a JSON-lines file written by appending: a merged row
 * is appended again under the same id, and loading keeps the last line for each
 * id. The file is rewritten compact once it is past [MAX_ROWS_BYTES]. The totals
 * are one small JSON file, rewritten on every flush that has something new.
 *
 * **Memory.** Once there are files, they are the log and this holds only what
 * they do not have yet: the rows changed and the totals added since the last
 * [flush], plus the few newest rows a new request may merge into. The keyboard's
 * process lives for days and only the Network activity screen reads the rest,
 * so [read] goes to the files and puts what is unsaved on top.
 *
 * Both files live in credential-protected storage, so before the first unlock
 * the store has none: it keeps everything in memory and folds it into the files
 * when [attachFiles] finally hands them over.
 */
class NetLogStore(
    rowsFile: File?,
    daysFile: File?,
    private val zone: () -> TimeZone = { TimeZone.getDefault() },
    private val now: () -> Long = System::currentTimeMillis,
) {
    @Serializable
    private data class DaysSnapshot(
        val since: Long = 0,
        val nextId: Long = 1,
        val days: List<NetDay> = emptyList(),
        val firstSeen: Map<String, Int> = emptyMap(),
    )

    /** The whole log at one moment: see [read]. */
    class Contents internal constructor(
        /** Oldest first. */
        val rows: List<NetEntry>,
        /** Oldest first. */
        val days: List<NetDay>,
        val firstSeen: Map<String, Int>,
        val since: Long,
    )

    /** What [clear] removed, for [restore] to put back when the user undoes it. */
    class Cleared internal constructor(
        internal val rows: List<NetEntry>,
        internal val days: Map<Int, NetDay>,
        internal val firstSeen: Map<String, Int>,
        internal val since: Long,
    )

    private var rowsFile: File? = rowsFile
    private var daysFile: File? = daysFile

    /** The newest rows, oldest first: what the next request may merge into. */
    private val recent = ArrayList<NetEntry>()

    /** Rows changed since the last flush, the last changed one last. They go over the file's by id. */
    private val pending = LinkedHashMap<Long, NetEntry>()

    /** Totals and first contacts recorded since the last flush, to add to the file's. */
    private val newDays = HashMap<Int, NetDay>()
    private val newHosts = HashMap<String, Int>()

    /**
     * What the files are to hold instead of what they do hold, after a [clear]
     * or a [restore], until the write lands. While one of these is set, that
     * file is not read: it still has the cleared log in it.
     */
    private var rowsInstead: List<NetEntry>? = null
    private var daysInstead: DaysSnapshot? = null

    private var nextId = 1L
    private var sinceMillis = 0L

    /** The rows file is rewritten past this many bytes. */
    private var compactPast = MAX_ROWS_BYTES
    private var daysDirty = false

    /** Requests recorded while there were no files, replayed by [attachFiles]. */
    private val backlog = ArrayList<NetEntry>()

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }

    init {
        if (rowsFile != null) open()
        if (sinceMillis == 0L) {
            sinceMillis = now()
            daysDirty = true
        }
    }

    /** When the log started, or was last cleared: the "since" of the empty state. */
    val since: Long @Synchronized get() = sinceMillis

    /** Whether [flush] has anything to write. */
    val unsaved: Boolean
        @Synchronized get() = rowsFile != null && (pending.isNotEmpty() || daysDirty || rowsInstead != null)

    /** Records one finished request. */
    @Synchronized
    fun add(single: NetEntry) {
        if (rowsFile == null) backlog.add(single)
        record(single)
    }

    private fun record(single: NetEntry) {
        tally(single)
        val merged = mergeTarget(single)
        val row = if (merged >= 0) {
            val old = recent.removeAt(merged)
            old.copy(
                lastMillis = maxOf(old.lastMillis, single.firstMillis),
                count = old.count + single.count,
                bytesIn = old.bytesIn + single.bytesIn,
                bytesOut = old.bytesOut + single.bytesOut,
                bytesSaved = old.bytesSaved + single.bytesSaved,
                durationMs = old.durationMs + single.durationMs,
            )
        } else {
            single.copy(id = nextId++)
        }
        recent.add(row)
        if (recent.size > MERGE_LOOKBACK) recent.removeAt(0)
        pending.remove(row.id)
        pending[row.id] = row
        // Only without files, or with a disk that takes nothing, does this fill up.
        if (pending.size > MAX_ROWS) pending.remove(pending.keys.first())
    }

    /** Index of the recent row [single] should merge into, or -1. */
    private fun mergeTarget(single: NetEntry): Int {
        val key = single.mergeKey
        for (i in recent.indices.reversed()) {
            val row = recent[i]
            // Both ways: a long download that started before the rows above
            // it finishes after them, and must not join a burst from minutes
            // (or days) away just because it arrived late.
            val gap = single.firstMillis - row.lastMillis
            if (gap > MERGE_WINDOW_MS) break
            if (row.mergeKey == key && gap >= -MERGE_WINDOW_MS) return i
        }
        return -1
    }

    private fun tally(single: NetEntry) {
        val at = single.firstMillis
        val offset = zone().getOffset(at)
        val day = Math.floorDiv(at + offset, DAY_MS).toInt()
        val hour = (Math.floorMod(at + offset, DAY_MS) / HOUR_MS).toInt()
        val t = NetTally.of(single)
        val src = single.sourceId
        val old = newDays[day] ?: NetDay(day)
        val hosts = if (single.host in old.hosts || old.hosts.size < MAX_HOSTS_PER_DAY) {
            old.hosts + (single.host to (old.hosts[single.host] ?: NetTally.EMPTY) + t)
        } else {
            old.hosts
        }
        val hourMap = old.hours[hour].orEmpty()
        newDays[day] = old.copy(
            total = old.total + t,
            sources = old.sources + (src to (old.sources[src] ?: NetTally.EMPTY) + t),
            hosts = hosts,
            hostSources = if (single.host in hosts) old.hostSources + (single.host to src) else old.hostSources,
            hours = old.hours + (hour to hourMap + (src to (hourMap[src] ?: NetTally.EMPTY) + t)),
        )
        if (single.host.isNotEmpty() && newHosts.size < MAX_FIRST_SEEN) newHosts.putIfAbsent(single.host, day)
        daysDirty = true
    }

    /**
     * Drops rows past the cap or the age limit from [all], oldest first. The
     * file keeps their lines until the compacting rewrite in [flush].
     */
    private fun trimmed(all: List<NetEntry>): List<NetEntry> {
        val cutoff = now() - MAX_ROW_AGE_MS
        var drop = 0
        while (drop < all.size && (all.size - drop > MAX_ROWS || all[drop].lastMillis < cutoff)) drop++
        return if (drop > 0) all.drop(drop) else all
    }

    /**
     * The whole log: the files, with what is not in them yet on top. Reads and
     * parses them each time, so not for the main thread. A file that cannot be
     * read right now is left out of the answer, never treated as empty by a
     * later write.
     */
    @Synchronized
    fun read(): Contents {
        val rows = runCatching { allRows() }.getOrElse { pending.values.toList() }
        val totals = runCatching { allDays() }.getOrElse { withNew(null) }
        return Contents(rows, totals.days, totals.firstSeen, totals.since)
    }

    /** Every row, oldest first. See [read]. */
    fun rows(): List<NetEntry> = read().rows

    /** The per-day totals that are kept, oldest first. See [read]. */
    fun days(): List<NetDay> = read().days

    /** The local epoch day each host was first contacted. See [read]. */
    fun firstSeen(): Map<String, Int> = read().firstSeen

    /** Every row there is, by the file and [pending] over it. Throws when the file is there and cannot be read. */
    private fun allRows(): List<NetEntry> {
        val byId = LinkedHashMap<Long, NetEntry>()
        val instead = rowsInstead
        if (instead != null) instead.associateByTo(byId) { it.id } else readRowsInto(byId)
        for ((id, row) in pending) {
            byId.remove(id)
            byId[id] = row
        }
        return trimmed(byId.values.sortedBy { it.lastMillis })
    }

    /** The totals as they stand. Throws when the file is there and cannot be read. */
    private fun allDays(): DaysSnapshot = withNew(daysInstead ?: readDays())

    /** [stored] with what was recorded since added to it, as [flush] writes it. */
    private fun withNew(stored: DaysSnapshot?): DaysSnapshot {
        val byDay = HashMap<Int, NetDay>()
        stored?.days?.forEach { byDay[it.epochDay] = it }
        for ((day, stat) in newDays) byDay[day] = byDay[day]?.let { sum(it, stat) } ?: stat
        val oldest = today() - DAYS_KEPT
        val kept = byDay.values.filter { byDay.size <= DAYS_KEPT || it.epochDay > oldest }
        val hosts = HashMap(stored?.firstSeen.orEmpty())
        for ((host, day) in newHosts) if (hosts.size < MAX_FIRST_SEEN) hosts.putIfAbsent(host, day)
        return DaysSnapshot(
            since = stored?.since?.takeIf { it > 0 } ?: sinceMillis,
            nextId = maxOf(nextId, stored?.nextId ?: 1L),
            days = kept.sortedBy { it.epochDay },
            firstSeen = hosts,
        )
    }

    /** Today's local epoch day, as the store counts days. */
    fun today(): Int {
        val at = now()
        return Math.floorDiv(at + zone().getOffset(at), DAY_MS).toInt()
    }

    /** Empties the log and hands back what was in it, for [restore]. */
    @Synchronized
    fun clear(): Cleared {
        val all = read()
        val cleared = Cleared(all.rows, all.days.associateBy { it.epochDay }, all.firstSeen, all.since)
        recent.clear()
        pending.clear()
        newDays.clear()
        newHosts.clear()
        backlog.clear()
        sinceMillis = now()
        rowsInstead = emptyList()
        daysInstead = DaysSnapshot(sinceMillis, nextId)
        daysDirty = true
        return cleared
    }

    /**
     * Puts back what [clear] removed, keeping anything recorded since. A day
     * present in both is summed.
     */
    @Synchronized
    fun restore(cleared: Cleared) {
        val newer = read()
        val rows = trimmed((cleared.rows + newer.rows).sortedBy { it.lastMillis })
        val byDay = HashMap(cleared.days)
        for (day in newer.days) byDay[day.epochDay] = byDay[day.epochDay]?.let { sum(it, day) } ?: day
        val hosts = HashMap(cleared.firstSeen)
        for ((host, day) in newer.firstSeen) hosts[host] = minOf(day, hosts[host] ?: day)
        sinceMillis = minOf(newer.since, cleared.since)
        nextId = maxOf(nextId, (rows.maxOfOrNull { it.id } ?: 0L) + 1)
        pending.clear()
        newDays.clear()
        newHosts.clear()
        recent.clear()
        recent.addAll(rows.takeLast(MERGE_LOOKBACK))
        rowsInstead = rows
        daysInstead = DaysSnapshot(sinceMillis, nextId, byDay.values.sortedBy { it.epochDay }, hosts)
        daysDirty = true
    }

    /**
     * Hands the store its files once they can be read (the first unlock after
     * boot). What was recorded in memory until now is replayed on top of what
     * the files already held.
     */
    @Synchronized
    fun attachFiles(rowsFile: File, daysFile: File) {
        if (this.rowsFile != null) return
        val replay = ArrayList(backlog)
        backlog.clear()
        this.rowsFile = rowsFile
        this.daysFile = daysFile
        // All of it is in the backlog, and is recorded again below on top of
        // what the files already held.
        recent.clear()
        pending.clear()
        newDays.clear()
        newHosts.clear()
        rowsInstead = null
        daysInstead = null
        nextId = 1L
        sinceMillis = 0L
        // Clean until something is recorded: a start that found its files in
        // order has nothing to write.
        daysDirty = false
        open()
        if (sinceMillis == 0L) {
            sinceMillis = replay.minOfOrNull { it.firstMillis } ?: now()
            daysDirty = true
        }
        replay.forEach(::record)
    }

    /** Writes whatever changed. Cheap when nothing did. */
    @Synchronized
    fun flush() {
        val rowsOut = rowsFile
        if (rowsOut != null && (rowsInstead != null || pending.isNotEmpty())) {
            runCatching {
                rowsOut.parentFile?.mkdirs()
                if (rowsInstead != null || rowsOut.length() > compactPast) {
                    SnapshotFile.writeAtomically(rowsOut, lines(allRows()))
                    // Rows with long addresses can be past the limit even when
                    // compact; without this they would be rewritten every time.
                    compactPast = maxOf(MAX_ROWS_BYTES, rowsOut.length() * 2)
                } else {
                    rowsOut.appendText(lines(pending.values))
                }
                pending.clear()
                rowsInstead = null
            }
        }
        val daysOut = daysFile
        if (daysOut != null && daysDirty) {
            runCatching {
                daysOut.parentFile?.mkdirs()
                val snapshot = allDays()
                SnapshotFile.writeAtomically(daysOut, json.encodeToString(DaysSnapshot.serializer(), snapshot))
                if (daysInstead != null) damaged(daysOut).delete()
                sinceMillis = snapshot.since
                nextId = snapshot.nextId
                newDays.clear()
                newHosts.clear()
                daysInstead = null
                daysDirty = false
            }
        }
    }

    private fun lines(rows: Collection<NetEntry>): String =
        rows.joinToString("") { json.encodeToString(NetEntry.serializer(), it) + "\n" }

    /**
     * Takes from the files what [record] needs: where the ids are, since when
     * the log runs, and the rows a new request may still merge into.
     */
    private fun open() {
        val totals = runCatching { readDays() }.getOrNull()
        val byId = LinkedHashMap<Long, NetEntry>()
        // The totals are written after the rows and carry the next id, so only
        // the last lines can hold a newer one. Without them every line may.
        runCatching { readRowsInto(byId, if (totals != null) TAIL_BYTES else Long.MAX_VALUE) }
        val rows = byId.values.sortedBy { it.lastMillis }
        if (totals == null) daysDirty = true
        sinceMillis = totals?.since ?: rows.minOfOrNull { it.firstMillis } ?: 0L
        nextId = maxOf(totals?.nextId ?: 1L, (byId.keys.maxOrNull() ?: 0L) + 1)
        recent.addAll(rows.takeLast(MERGE_LOOKBACK))
    }

    /** Puts the file's rows in [into], the last line winning for each id; only those in its last [tail] bytes. */
    private fun readRowsInto(into: MutableMap<Long, NetEntry>, tail: Long = Long.MAX_VALUE) {
        val file = rowsFile?.takeIf { it.exists() } ?: return
        val take = { line: String ->
            if (line.isNotBlank()) {
                runCatching { json.decodeFromString(NetEntry.serializer(), line) }.getOrNull()?.let {
                    into.remove(it.id)
                    into[it.id] = it
                }
            }
        }
        if (file.length() <= tail) {
            file.forEachLine(action = take)
            return
        }
        val bytes = RandomAccessFile(file, "r").use { open ->
            open.seek(open.length() - tail)
            ByteArray(tail.toInt()).also(open::readFully)
        }
        // The first line is cut off somewhere in its middle.
        bytes.decodeToString().substringAfter('\n', "").lineSequence().forEach(take)
    }

    /**
     * The totals file, or null when there is none. One that is there but makes
     * no sense is moved aside, so the next write does not go over it; one that
     * cannot be read just now throws, and nothing is written.
     */
    private fun readDays(): DaysSnapshot? {
        val file = daysFile?.takeIf { it.exists() } ?: return null
        val text = file.readText()
        return runCatching { json.decodeFromString(DaysSnapshot.serializer(), text) }.getOrElse {
            if (!file.renameTo(damaged(file))) throw IOException("could not move ${file.name} aside")
            null
        }
    }

    private fun damaged(file: File) = File(file.path + ".damaged")

    private fun sum(a: NetDay, b: NetDay): NetDay {
        fun merge(x: Map<String, NetTally>, y: Map<String, NetTally>, most: Int = Int.MAX_VALUE) =
            (x.keys + y.keys).take(most).associateWith { (x[it] ?: NetTally.EMPTY) + (y[it] ?: NetTally.EMPTY) }
        // The hosts of [a] first, so a full day keeps the ones it has.
        val hosts = merge(a.hosts, b.hosts, MAX_HOSTS_PER_DAY)
        return NetDay(
            epochDay = a.epochDay,
            total = a.total + b.total,
            sources = merge(a.sources, b.sources),
            hosts = hosts,
            hostSources = (a.hostSources + b.hostSources).filterKeys { it in hosts },
            hours = (a.hours.keys + b.hours.keys).associateWith {
                merge(a.hours[it].orEmpty(), b.hours[it].orEmpty())
            },
        )
    }

    companion object {
        const val MAX_ROWS = 2_000
        const val DAYS_KEPT = 31
        const val MAX_ROW_AGE_MS = 30L * 24 * 60 * 60 * 1000
        const val MERGE_WINDOW_MS = 60_000L

        /** How many recent rows a new request is compared against. */
        const val MERGE_LOOKBACK = 16
        const val MAX_HOSTS_PER_DAY = 200
        const val MAX_FIRST_SEEN = 1_000

        /** About 4,000 rows, twice the cap: the size the rows file is rewritten at. */
        internal const val MAX_ROWS_BYTES = 768L * 1024

        /** How much of the end of the rows file is read at a start. */
        private const val TAIL_BYTES = 64L * 1024
        private const val DAY_MS = 24L * 60 * 60 * 1000
        private const val HOUR_MS = 60L * 60 * 1000
    }
}
