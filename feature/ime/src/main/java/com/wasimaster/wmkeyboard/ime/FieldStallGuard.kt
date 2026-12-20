package com.wasimaster.wmkeyboard.ime

import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.os.SystemClock
import android.view.inputmethod.ExtractedText
import android.view.inputmethod.ExtractedTextRequest
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputConnectionWrapper
import android.view.inputmethod.SurroundingText
import androidx.annotation.RequiresApi
import com.wasimaster.wmkeyboard.core.debug.DebugLog

/**
 * Stops a field that has stopped answering from freezing the keyboard.
 *
 * Every read of the field (text before or after the caret, the selection,
 * the caps mode) is a binder call the keyboard's main thread waits on, and
 * the platform gives up on one only after two seconds, returning null. One
 * keystroke makes several such reads: a delete reads the text before the
 * caret, then the word before it again to restart suggestions. When the app
 * behind the field is busy (a chat app laying out a long thread, a browser
 * mid-load), the keystroke waits out one timeout after another, and past five
 * seconds the system reports the keyboard itself as not responding. Most of
 * the keyboard's ANRs on Play were that, in a dozen different callers.
 *
 * So the first read that takes [SLOW_READ_MS] marks the field as stalled,
 * and for [HOLD_MS] after it reads answer at once with what a timed-out read
 * would have returned: null, or no caps. Callers already handle those,
 * because the platform hands them the same thing on a timeout. Edits are not
 * touched: they are one-way calls that never wait. The hold ends early once
 * the field shows it is alive again ([noteResponsive], on its next selection
 * report). Off the clock nothing changes, so a healthy field costs two clock
 * reads per read.
 *
 * It also says when a field is merely [busy]: a search box that filters a
 * list on every letter answers, but only after the filtering, which is long
 * enough to drop frames and nowhere near long enough to stall (#1595). Reads
 * are still asked of such a field, because its answers are good. What can
 * wait for them off the main thread does, and looks at [busy] to know when
 * that is worth it.
 *
 * [afterQueued] runs a block once the main thread has got through what is
 * already queued for it; tests stand in for it.
 */
internal class FieldStallGuard(
    base: InputConnection,
    private val clock: () -> Long = SystemClock::uptimeMillis,
    private val afterQueued: (() -> Unit) -> Unit = { afterMainQueue(it) },
) : InputConnectionWrapper(base, true) {

    /** Reads answer without asking the field until this time; 0 when not stalled. */
    @Volatile
    private var stalledUntil = 0L

    /** The field counts as [busy] until this time. */
    @Volatile
    private var busyUntil = 0L

    /** Set while the main thread still has messages from before the stall began. */
    @Volatile
    private var oldReportsQueued = false

    /** Whether reads are being skipped right now. */
    val stalled: Boolean get() = clock() < stalledUntil

    /**
     * Whether a read took [BUSY_READ_MS] or more in the last [BUSY_HOLD_MS]:
     * long enough that making the main thread wait for the next one shows.
     */
    val busy: Boolean get() = clock() < busyUntil

    /**
     * The field answered on its own (a selection report): ask it again.
     *
     * Not while [oldReportsQueued]. A main thread held up by the slow read
     * comes back to the reports of every edit made before it, sent by an app
     * that had not stopped yet. Each one ended the hold and led to another
     * full wait, so a burst of letters typed just before the app stopped
     * cost one timeout per letter, the very chain the hold is there to cut.
     */
    fun noteResponsive() {
        if (!oldReportsQueued) stalledUntil = 0L
    }

    private inline fun <T> read(skipped: T, call: () -> T): T {
        val start = clock()
        if (start < stalledUntil) return skipped
        val result = call()
        val end = clock()
        if (end - start >= BUSY_READ_MS) busyUntil = end + BUSY_HOLD_MS
        if (end - start >= SLOW_READ_MS) {
            // In the app log, so a report of "the keyboard stopped typing in
            // this app" says whether the app had stopped answering. No text.
            if (start >= stalledUntil + HOLD_MS) DebugLog.w("field", "a read took ${end - start} ms; skipping reads for $HOLD_MS ms")
            oldReportsQueued = true
            stalledUntil = end + HOLD_MS
            afterQueued { oldReportsQueued = false }
        }
        return result
    }

    override fun getTextBeforeCursor(n: Int, flags: Int): CharSequence? =
        read(null) { super.getTextBeforeCursor(n, flags) }

    override fun getTextAfterCursor(n: Int, flags: Int): CharSequence? =
        read(null) { super.getTextAfterCursor(n, flags) }

    override fun getSelectedText(flags: Int): CharSequence? =
        read(null) { super.getSelectedText(flags) }

    override fun getCursorCapsMode(reqModes: Int): Int =
        read(0) { super.getCursorCapsMode(reqModes) }

    override fun getExtractedText(request: ExtractedTextRequest?, flags: Int): ExtractedText? =
        read(null) { super.getExtractedText(request, flags) }

    @RequiresApi(Build.VERSION_CODES.S)
    override fun getSurroundingText(beforeLength: Int, afterLength: Int, flags: Int): SurroundingText? =
        read(null) { super.getSurroundingText(beforeLength, afterLength, flags) }

    companion object {
        /**
         * A read this slow means the app's main thread is far behind. Half
         * the platform's own two-second timeout, so a read that times out
         * always counts, and so does one that only just made it.
         */
        const val SLOW_READ_MS = 1_000L

        /** How long reads are skipped after a slow one, unless the field speaks first. */
        const val HOLD_MS = 3_000L

        /** Two frames and more at 60 Hz: a wait this long on the main thread is a dropped frame. */
        const val BUSY_READ_MS = 40L

        /** How long one slow read keeps the field [busy]; the next one starts it over. */
        const val BUSY_HOLD_MS = 5_000L

        private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

        /**
         * Posted as an asynchronous message, because the platform delivers
         * selection reports as ones: a plain message would wait behind a frame
         * that they do not wait for, and land after newer reports.
         */
        private fun afterMainQueue(block: () -> Unit) {
            mainHandler.sendMessage(Message.obtain(mainHandler, block).apply { isAsynchronous = true })
        }
    }
}
