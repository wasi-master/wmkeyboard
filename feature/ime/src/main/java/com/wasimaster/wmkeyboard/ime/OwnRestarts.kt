package com.wasimaster.wmkeyboard.ime

import android.content.Context
import com.wasimaster.wmkeyboard.core.directboot.DirectBoot
import java.io.File
import java.io.FileOutputStream

/**
 * When the keyboard may end its own process to get back memory that nothing
 * else returns, in low memory mode.
 *
 * A process that has lived for days holds more than a fresh one, in pools of
 * the allocator, the graphics driver and the Java heap that no release
 * reaches. Android binds the keyboard again by itself, so ending the process
 * while the phone is put away costs one slower opening. It is worth that only
 * when there is a real gain, so everything here says no unless every condition
 * holds, and what the user left unfinished is asked about separately (the
 * service's blockers).
 *
 * Pure, with every value passed in, so each condition can be tested alone.
 */
internal object OwnRestarts {

    /** How long the keyboard has to have been away. */
    const val MIN_HIDDEN_MS = 10 * 60_000L

    /** A process younger than this has had no time to grow. */
    const val MIN_AGE_MS = 60 * 60_000L

    /**
     * The least time between two of them. Android keeps the last 16 exits of
     * an app, and more of our own would push the crashes out of that list.
     */
    const val MIN_GAP_MS = 24 * 60 * 60_000L

    /** What a restart has to be able to give back, and has to have given back. */
    const val MIN_GAIN_KB = 16 * 1024L

    /** The wait after one that gave back less. */
    const val POOR_GAIN_WAIT_MS = 7 * 24 * 60 * 60_000L

    /** Longer than this without a keyboard service, and the phone is one to leave alone. */
    const val MAX_RETURN_MS = 2 * 60_000L

    const val UNKNOWN_BOOT = -1

    /** What is remembered from one process to the next. Zero is "none" for every number. */
    data class Record(
        val versionCode: Int = 0,
        /** Memory of a fresh process of [versionCode] that has shown the keyboard; see [afterFirstIdle]. */
        val freshKb: Long = 0,
        /** Wall clock time of the last restart. */
        val lastAt: Long = 0,
        /** Memory just before it, until the next process has been measured against it. */
        val lastKb: Long = 0,
        /** Wall clock time before which there is no other. */
        val waitUntil: Long = 0,
        /** Uptime and boot of the last restart, until the service is back. */
        val endedUptime: Long = 0,
        val endedBoot: Int = UNKNOWN_BOOT,
        /** The service took too long to come back: no more of them. */
        val cameBackLate: Boolean = false,
    )

    /** How things stand at the moment of asking. */
    data class State(
        val lowMemoryMode: Boolean,
        val unlocked: Boolean,
        val defaultKeyboard: Boolean,
        val screenOff: Boolean,
        /** This process has shown the keyboard at least once. */
        val shown: Boolean,
        /** Since the keyboard went away, the phone's sleep included. */
        val hiddenMs: Long,
        /** The idle release has run, and so has the collection after it. */
        val collected: Boolean,
        val voiceModelLoaded: Boolean,
        val processAgeMs: Long,
        /** Wall clock. */
        val now: Long,
        val bootCount: Int,
        /** [heldKb] now, or null when the phone does not say. */
        val heldKb: Long?,
    )

    /** Why the process stays, in words for the log, or null when it may end. */
    fun refusal(state: State, record: Record): String? = when {
        !state.lowMemoryMode -> "low memory mode is off"
        !state.unlocked -> "the phone has not been unlocked since it started"
        !state.defaultKeyboard -> "another keyboard is in use"
        !state.screenOff -> "the screen is on"
        !state.shown -> "the keyboard has not been up in this process"
        state.hiddenMs < MIN_HIDDEN_MS -> "the keyboard was up a short time ago"
        !state.collected -> "the engines are not released yet"
        state.voiceModelLoaded -> "a voice model is loaded"
        state.processAgeMs < MIN_AGE_MS -> "the process is young"
        record.cameBackLate -> "the keyboard was slow to come back last time"
        // Also holds with the clock set back since: when in doubt, not yet.
        record.lastAt != 0L && state.now - record.lastAt < MIN_GAP_MS -> "the last one is less than a day ago"
        state.now < record.waitUntil -> "the last one gave little memory back"
        state.bootCount == UNKNOWN_BOOT -> "the phone does not count its starts"
        state.heldKb == null -> "the phone does not say how much memory is held"
        record.freshKb == 0L -> "nothing to compare the memory with yet"
        state.heldKb - record.freshKb < MIN_GAIN_KB ->
            "only ${(state.heldKb - record.freshKb) / 1024} MB more than a fresh process"
        else -> null
    }

    /**
     * The memory only this process holds, in RAM or swapped out, from the
     * lines of `/proc/self/status`. Both together, because a phone short of
     * memory swaps an old process out until it looks small. Null on a kernel
     * too old to say (before 4.5).
     */
    fun heldKb(status: List<String>): Long? {
        fun field(name: String): Long? =
            status.firstOrNull { it.startsWith("$name:") }?.filter(Char::isDigit)?.toLongOrNull()
        val anon = field("RssAnon")?.takeIf { it > 0 } ?: return null
        return anon + (field("VmSwap") ?: 0L)
    }

    /**
     * [kb] is what a process held at its first idle collection after showing
     * the keyboard. That is the figure later ones are compared with, and the
     * answer to what the last restart was worth. Never one taken from a
     * process that has not shown the keyboard: it has no window and no
     * graphics driver, and every other process looks grown next to it.
     */
    fun afterFirstIdle(record: Record, kb: Long, now: Long): Record {
        val poor = record.lastKb > 0 && record.lastKb - kb < MIN_GAIN_KB
        return record.copy(
            freshKb = kb,
            lastKb = 0,
            waitUntil = if (poor) now + POOR_GAIN_WAIT_MS else record.waitUntil,
        )
    }

    /** The process is about to end. */
    fun restarting(record: Record, kb: Long, now: Long, uptime: Long, boot: Int): Record =
        record.copy(lastAt = now, lastKb = kb, endedUptime = uptime, endedBoot = boot)

    /** It did not end after all: everything [restarting] wrote is as it was in [before]. */
    fun calledOff(record: Record, before: Record): Record = record.copy(
        lastAt = before.lastAt,
        lastKb = before.lastKb,
        endedUptime = before.endedUptime,
        endedBoot = before.endedBoot,
    )

    /**
     * The service started at [uptime]. By uptime, since Android counts its own
     * wait before a restart in it: a phone that sleeps right after has not
     * been slow. A start of the phone in between says nothing either.
     */
    fun cameBack(record: Record, uptime: Long, boot: Int): Record {
        if (record.endedUptime == 0L) return record
        val sameBoot = boot != UNKNOWN_BOOT && boot == record.endedBoot && uptime >= record.endedUptime
        val late = sameBoot && uptime - record.endedUptime > MAX_RETURN_MS
        return record.copy(endedUptime = 0, endedBoot = UNKNOWN_BOOT, cameBackLate = record.cameBackLate || late)
    }

    /** Another version holds other amounts and gets its own chance to come back in time. */
    fun forVersion(record: Record, versionCode: Int): Record =
        if (record.versionCode == versionCode) {
            record
        } else {
            Record(versionCode = versionCode, lastAt = record.lastAt, waitUntil = record.waitUntil)
        }

    /** The user turned the mode off or on again. */
    fun modeSwitched(record: Record): Record = record.copy(cameBackLate = false)

    fun encode(record: Record): String = listOf(
        "version" to record.versionCode,
        "freshKb" to record.freshKb,
        "lastAt" to record.lastAt,
        "lastKb" to record.lastKb,
        "waitUntil" to record.waitUntil,
        "endedUptime" to record.endedUptime,
        "endedBoot" to record.endedBoot,
        "cameBackLate" to record.cameBackLate,
    ).joinToString("\n") { (name, value) -> "$name=$value" }

    /** [encode] read back; what is missing or damaged is as if never written. */
    fun decode(text: String): Record {
        val values = text.lines().associate { it.substringBefore('=') to it.substringAfter('=', "") }
        fun long(name: String): Long = values[name]?.toLongOrNull() ?: 0L
        return Record(
            versionCode = values["version"]?.toIntOrNull() ?: 0,
            freshKb = long("freshKb"),
            lastAt = long("lastAt"),
            lastKb = long("lastKb"),
            waitUntil = long("waitUntil"),
            endedUptime = long("endedUptime"),
            endedBoot = values["endedBoot"]?.toIntOrNull() ?: UNKNOWN_BOOT,
            cameBackLate = values["cameBackLate"].toBoolean(),
        )
    }
}

/**
 * What this process held at its first idle collection after showing the
 * keyboard, for [OwnRestarts.afterFirstIdle].
 *
 * One for the process ([ofProcess]), not one for each service in it: Android
 * can end the keyboard's service and start another in the same process days
 * later, which would take the grown process for a fresh one.
 */
internal class FreshFigure {

    /** Uptime at which the process first showed the keyboard. */
    private var shownAt = 0L

    /** The figure is taken, or it is too late for one. */
    private var settled = false

    private var kb = 0L

    @Synchronized
    fun shown(now: Long) {
        if (shownAt == 0L) shownAt = now
    }

    /**
     * An idle collection at [now] left [heldKb]. With something in the process
     * that makes it [larger] than a fresh one, a later collection may answer
     * instead, for as long as the process has had no time to grow.
     */
    @Synchronized
    fun collected(now: Long, larger: Boolean, heldKb: Long?) {
        if (settled || shownAt == 0L) return
        val late = now - shownAt >= OwnRestarts.MIN_AGE_MS
        if (larger && !late) return
        settled = true
        if (!late) kb = heldKb ?: 0L
    }

    /** The figure, once; 0 for none. */
    @Synchronized
    fun take(): Long = kb.also { kb = 0L }

    companion object {
        val ofProcess = FreshFigure()
    }
}

/**
 * Keeps [OwnRestarts.Record] in one small file. Nothing touches the disk
 * before the first call, which comes only with low memory mode on. Off the
 * main thread.
 *
 * [startedUptime] is when this process' service started: the first read
 * settles whether it was back in time.
 */
internal class OwnRestartStore(
    private val file: () -> File,
    private val versionCode: Int,
    private val startedUptime: Long,
    private val bootCount: () -> Int,
) {

    private var record: OwnRestarts.Record? = null

    /** What the file holds. */
    private var written: OwnRestarts.Record? = null

    @Synchronized
    fun record(): OwnRestarts.Record = record ?: load().also { record = it }

    /** Changes the record and writes it. False when it could not be written, which is a reason not to restart. */
    @Synchronized
    fun change(change: (OwnRestarts.Record) -> OwnRestarts.Record): Boolean {
        val next = change(record())
        record = next
        if (next == written) return true
        if (!write(OwnRestarts.encode(next))) return false
        written = next
        return true
    }

    private fun load(): OwnRestarts.Record {
        val stored = runCatching { file().takeIf { it.exists() }?.readText() }.getOrNull()
            ?.let(OwnRestarts::decode)
        written = stored
        return OwnRestarts.cameBack(
            OwnRestarts.forVersion(stored ?: OwnRestarts.Record(), versionCode),
            startedUptime,
            bootCount(),
        )
    }

    /** Onto the disk before it returns, since the process may end next. */
    private fun write(text: String): Boolean = runCatching {
        val target = file()
        target.parentFile?.mkdirs()
        val fresh = File(target.path + ".new")
        FileOutputStream(fresh).use { out ->
            out.write(text.encodeToByteArray())
            out.fd.sync()
        }
        fresh.renameTo(target)
    }.getOrDefault(false)

    companion object {
        private const val FILE_NAME = "own_restarts"

        /**
         * Device-protected, because the service starts before the first
         * unlock, and out of every backup: the figures are this phone's.
         */
        fun file(context: Context): File = File(DirectBoot.deviceContext(context).noBackupFilesDir, FILE_NAME)
    }
}
