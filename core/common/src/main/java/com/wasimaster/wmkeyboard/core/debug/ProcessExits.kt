package com.wasimaster.wmkeyboard.core.debug

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import androidx.annotation.RequiresApi
import java.io.InputStream

/**
 * How this app's processes ended when it was not a crash [DebugLog] could
 * catch: a crash in a native library, the app not answering, the system
 * taking its memory back, or something force-stopping the app.
 *
 * None of those runs the uncaught-exception handler, so a report of "it
 * crashes after a few seconds" could arrive with no crash in it. Android 11
 * keeps a short record of every exit and lets an app read its own.
 *
 * A force stop is the one that also costs the user their choice of keyboard:
 * Android answers it by picking another default, which a crash does not do.
 * Battery managers force-stop apps by themselves, so it has to be listed.
 *
 * Only where the code was is read out of a trace. A native crash record also
 * holds pieces of memory, the log and an abort message, and any of those can
 * hold text the user typed, so none of them is ever read.
 *
 * The keyboard also ends its own process now and then, by choice. Those exits
 * carry a mark ([ownRestart]) and are summed up on one line, so that they do
 * not take the place of the exits this list is for. Android keeps only the
 * last 16 exits of an app, ours among them.
 */
object ProcessExits {

    /** In front of the reason, in the mark on a process the app ended itself. */
    private const val OWN_RESTART = "wmk-restart:"

    /** The reasons as the Diagnostics screen words them. A bare "memory" read like Android's own low memory stops. */
    private val OWN_REASONS = mapOf(
        "user" to "Force restart",
        "gpu" to "AI model on the GPU",
        "memory" to "Low memory mode",
    )

    /** Exits listed, newest first. */
    private const val MAX_EXITS = 10

    /** Exits asked for, since the ordinary ones are left out afterwards. */
    private const val MAX_READ = 40

    /** Traces can be large, so only the newest few are opened. */
    private const val MAX_TRACES = 4

    private const val MAX_FRAMES = 32

    /** A trace longer than this is not a record this can read. */
    private const val MAX_TRACE_BYTES = 8 * 1024 * 1024

    /** The unexpected exits as text, or "" when there are none or the phone keeps none. */
    fun text(context: Context): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return ""
        return runCatching { read(context) }.getOrDefault("")
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun read(context: Context): String {
        val manager = context.getSystemService(ActivityManager::class.java) ?: return ""
        val (own, others) = manager.getHistoricalProcessExitReasons(context.packageName, 0, MAX_READ)
            .map { it to ownRestartReason(it.processStateSummary) }
            .partition { (_, reason) -> reason != null }
        val exits = others.map { (exit, _) -> exit }
            .mapNotNull { exit -> nameOf(exit.reason, exit.description)?.let { it to exit } }
            .take(MAX_EXITS)
        var traces = 0
        return buildString {
            ownRestartLine(own.mapNotNull { (exit, reason) -> reason?.let { exit.timestamp to it } })?.let(::appendLine)
            for ((reason, exit) in exits) {
                append("${DebugLog.timestamp(exit.timestamp)}  $reason, ${exit.processName}")
                append(", status ${exit.status}, importance ${exit.importance}")
                appendLine(", pss ${exit.pss / 1024} MB, rss ${exit.rss / 1024} MB")
                // The system's own words, and newer versions name the app that asked.
                if (exit.reason == ApplicationExitInfo.REASON_USER_REQUESTED) appendLine("  ${exit.description}")
                if (traces >= MAX_TRACES) continue
                val lines = runCatching { trace(exit) }.getOrDefault(emptyList())
                if (lines.isNotEmpty()) traces++
                lines.forEach { appendLine("  $it") }
            }
        }
    }

    /** The mark for a process that is about to end itself for [reason], for `setProcessStateSummary`. */
    fun ownRestart(reason: String): ByteArray = "$OWN_RESTART$reason".encodeToByteArray()

    /** The reason in [summary] when it is the mark of [ownRestart], or null. */
    internal fun ownRestartReason(summary: ByteArray?): String? =
        summary?.decodeToString()?.takeIf { it.startsWith(OWN_RESTART) }?.removePrefix(OWN_RESTART)

    /**
     * The one line for [exits], each a time and a reason: "restarted by the
     * keyboard itself: 3 times (Low memory mode 2, AI model on the GPU 1),
     * last at ...". Null for none.
     */
    internal fun ownRestartLine(exits: List<Pair<Long, String>>): String? {
        val last = exits.maxOfOrNull { (time, _) -> time } ?: return null
        val times = if (exits.size == 1) "once" else "${exits.size} times"
        val reasons = exits.groupingBy { (_, reason) -> reason }.eachCount().entries
            .sortedByDescending { it.value }
            .joinToString { (reason, count) -> "${OWN_REASONS[reason] ?: reason} $count" }
        return "restarted by the keyboard itself: $times ($reasons), last at ${DebugLog.timestamp(last)}"
    }

    /**
     * The reason's name, or null for an exit nobody would report: the user
     * swiping the app away, an update, a permission change, the app ending itself.
     */
    @RequiresApi(Build.VERSION_CODES.R)
    private fun nameOf(reason: Int, description: String?): String? = when (reason) {
        ApplicationExitInfo.REASON_USER_REQUESTED -> stopName(description)
        ApplicationExitInfo.REASON_ANR -> "not responding"
        ApplicationExitInfo.REASON_CRASH -> "crash"
        ApplicationExitInfo.REASON_CRASH_NATIVE -> "native crash"
        ApplicationExitInfo.REASON_LOW_MEMORY -> "low memory"
        ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "too much resource use"
        ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "failed to start"
        ApplicationExitInfo.REASON_SIGNALED -> "signal"
        ApplicationExitInfo.REASON_OTHER -> "closed by the system"
        else -> null
    }

    /**
     * What a "user requested" exit was, or null for one nobody would report.
     *
     * Android files a force stop under that reason whoever asked for it, along
     * with a swipe out of Recents and, before Android 14, every update. Only
     * the description tells them apart: "stop <package> due to <cause>" is the
     * force stop, and "fully stop <package>" is the Stop button in the list of
     * active apps. A cause that is not known to be ordinary is kept, since a
     * manufacturer's battery manager may word its own.
     */
    internal fun stopName(description: String?): String? {
        val text = description.orEmpty()
        if ("fully stop " in text) return "stopped from the active apps list"
        val cause = text.substringAfter(" due to ", "")
        if ("stop " !in text || cause.isEmpty()) return null
        return if (ORDINARY_CAUSES.any { cause.startsWith(it, ignoreCase = true) }) null else "force-stopped"
    }

    /** Causes Android itself gives for an update, a changed permission, cleared data and a test run. */
    private val ORDINARY_CAUSES = listOf(
        "install", "replace", "update", "uninstall", "delete", "pkg ", "permission",
        "clear data", "set debug app", "start instr", "finished inst",
    )

    @RequiresApi(Build.VERSION_CODES.R)
    private fun trace(exit: ApplicationExitInfo): List<String> {
        val parse: (ByteArray) -> List<String> = when (exit.reason) {
            ApplicationExitInfo.REASON_CRASH_NATIVE -> ::nativeFrames
            ApplicationExitInfo.REASON_ANR -> { bytes -> mainThreadFrames(bytes.decodeToString()) }
            else -> return emptyList()
        }
        return exit.traceInputStream?.use { readCapped(it) }?.let(parse).orEmpty()
    }

    private fun readCapped(input: InputStream): ByteArray? {
        val out = java.io.ByteArrayOutputStream()
        val chunk = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            val read = input.read(chunk)
            if (read < 0) return out.toByteArray()
            if (out.size() + read > MAX_TRACE_BYTES) return null
            out.write(chunk, 0, read)
        }
    }

    /** The main thread's frames out of an ANR trace: the block that opens with `"main"`. */
    internal fun mainThreadFrames(trace: String): List<String> =
        trace.lineSequence()
            .dropWhile { !it.startsWith("\"main\"") }
            .drop(1)
            .takeWhile { it.isNotBlank() }
            .map { it.trim() }
            .filter { it.startsWith("at ") || it.startsWith("native: ") }
            .take(MAX_FRAMES)
            .toList()

    /**
     * The signal and the crashing thread's frames out of a native crash record,
     * which is Android's `Tombstone` protobuf (system/core, debuggerd's
     * `tombstone.proto`). Only the fields named here are decoded; everything
     * else is skipped over by length.
     */
    internal fun nativeFrames(record: ByteArray): List<String> {
        var crashed = 0L
        var signal = ""
        val threads = HashMap<Long, Pair<String, List<String>>>()
        Proto(record).fields { field, number, message ->
            when (field) {
                TOMBSTONE_TID -> crashed = number
                TOMBSTONE_SIGNAL -> message?.fields { part, _, text ->
                    if (part == SIGNAL_NAME || part == SIGNAL_CODE_NAME) signal += " ${text?.string().orEmpty()}"
                }
                TOMBSTONE_THREADS -> message?.let { entry ->
                    var id = 0L
                    var thread: Pair<String, List<String>>? = null
                    entry.fields { part, key, value ->
                        if (part == MAP_KEY) id = key else if (part == MAP_VALUE) thread = value?.let(::threadOf)
                    }
                    thread?.let { threads[id] = it }
                }
            }
        }
        val (name, frames) = threads[crashed] ?: return emptyList()
        return listOf("signal:${signal.ifBlank { " unknown" }}, thread $name") + frames
    }

    private fun threadOf(thread: Proto): Pair<String, List<String>> {
        var name = ""
        val frames = ArrayList<String>()
        thread.fields { field, _, message ->
            if (field == THREAD_NAME) {
                name = message?.string().orEmpty()
            } else if (field == THREAD_FRAME && message != null && frames.size < MAX_FRAMES) {
                frames += frameOf(message)
            }
        }
        return name to frames
    }

    private fun frameOf(frame: Proto): String {
        var pc = 0L
        var function = ""
        var offset = 0L
        var file = ""
        var build = ""
        frame.fields { field, number, message ->
            when (field) {
                FRAME_REL_PC -> pc = number
                FRAME_FUNCTION -> function = message?.string().orEmpty()
                FRAME_FUNCTION_OFFSET -> offset = number
                FRAME_FILE -> file = message?.string().orEmpty()
                FRAME_BUILD_ID -> build = message?.string().orEmpty()
            }
        }
        return buildString {
            append("pc ${pc.toString(16).padStart(8, '0')} ${file.substringAfterLast('/')}")
            if (function.isNotEmpty()) append(" ($function+$offset)")
            if (build.isNotEmpty()) append(" $build")
        }
    }

    // tombstone.proto, by message.
    private const val TOMBSTONE_TID = 6
    private const val TOMBSTONE_SIGNAL = 10
    private const val TOMBSTONE_THREADS = 16
    private const val SIGNAL_NAME = 2
    private const val SIGNAL_CODE_NAME = 4
    private const val MAP_KEY = 1
    private const val MAP_VALUE = 2
    private const val THREAD_NAME = 2
    private const val THREAD_FRAME = 4
    private const val FRAME_REL_PC = 1
    private const val FRAME_FUNCTION = 4
    private const val FRAME_FUNCTION_OFFSET = 5
    private const val FRAME_FILE = 6
    private const val FRAME_BUILD_ID = 8

    /** A protobuf message inside [bytes], read one field at a time. */
    private class Proto(
        private val bytes: ByteArray,
        private var at: Int = 0,
        private val end: Int = bytes.size,
    ) {
        fun string(): String = bytes.decodeToString(at, end)

        /**
         * Calls [onField] with each field's number and its value: a varint as a
         * number, a string or nested message as a [Proto]. Fixed-width fields
         * are skipped. Stops at the first thing that is not a field.
         */
        fun fields(onField: (field: Int, number: Long, message: Proto?) -> Unit) {
            while (at < end) {
                val tag = varint()
                val field = (tag ushr 3).toInt()
                when ((tag and 7).toInt()) {
                    0 -> onField(field, varint(), null)
                    1 -> at += 8
                    2 -> {
                        val length = varint()
                        if (length < 0 || length > end - at) return
                        val start = at
                        at += length.toInt()
                        onField(field, 0L, Proto(bytes, start, at))
                    }
                    5 -> at += 4
                    else -> return
                }
            }
        }

        private fun varint(): Long {
            var value = 0L
            var shift = 0
            while (at < end && shift < 64) {
                val b = bytes[at++].toInt()
                value = value or ((b and 0x7F).toLong() shl shift)
                if (b and 0x80 == 0) break
                shift += 7
            }
            return value
        }
    }
}
