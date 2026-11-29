package com.wasimaster.wmkeyboard.ime

import android.view.View
import android.view.inputmethod.BaseInputConnection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** When reads of a slow field are skipped, and when it only counts as busy (#1595). */
@RunWith(RobolectricTestRunner::class)
class FieldStallGuardTest {

    private var now = 1_000L

    /** What the next read of the field takes. */
    private var readTakes = 0L
    private var reads = 0

    /** The block waiting for the main thread's queued messages, if any. */
    private var afterQueue: (() -> Unit)? = null

    private val field = object : BaseInputConnection(View(RuntimeEnvironment.getApplication()), true) {
        override fun getTextBeforeCursor(n: Int, flags: Int): CharSequence {
            reads++
            now += readTakes
            return "text"
        }
    }

    private val guard = FieldStallGuard(field, clock = { now }, afterQueued = { afterQueue = it })

    private fun read(takes: Long): CharSequence? {
        readTakes = takes
        return guard.getTextBeforeCursor(4, 0)
    }

    @Test
    fun `a quick field is neither busy nor stalled`() {
        assertEquals("text", read(takes = 5))
        assertFalse(guard.busy)
        assertFalse(guard.stalled)
    }

    @Test
    fun `a field slow enough to drop frames is busy, and is still asked`() {
        read(takes = FieldStallGuard.BUSY_READ_MS)
        assertTrue(guard.busy)
        assertFalse(guard.stalled)
        assertEquals("text", read(takes = 1))
        assertEquals(2, reads)
    }

    @Test
    fun `busy wears off`() {
        read(takes = FieldStallGuard.BUSY_READ_MS)
        now += FieldStallGuard.BUSY_HOLD_MS
        assertFalse(guard.busy)
    }

    @Test
    fun `a stalled field is not asked again until it reports`() {
        read(takes = FieldStallGuard.SLOW_READ_MS)
        assertNull(read(takes = 1))
        assertEquals(1, reads)
        afterQueue?.invoke()
        guard.noteResponsive()
        assertEquals("text", read(takes = 1))
    }

    @Test
    fun `a report queued before the stall does not end it`() {
        read(takes = FieldStallGuard.SLOW_READ_MS)
        guard.noteResponsive()
        assertTrue(guard.stalled)
        assertNull(read(takes = 1))
        assertEquals(1, reads)
    }

    @Test
    fun `the hold ends by itself when nothing is heard`() {
        read(takes = FieldStallGuard.SLOW_READ_MS)
        now += FieldStallGuard.HOLD_MS
        assertEquals("text", read(takes = 1))
    }
}
