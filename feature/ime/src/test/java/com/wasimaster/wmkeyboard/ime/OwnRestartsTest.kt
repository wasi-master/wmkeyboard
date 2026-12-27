package com.wasimaster.wmkeyboard.ime

import com.wasimaster.wmkeyboard.ime.OwnRestarts.MAX_RETURN_MS
import com.wasimaster.wmkeyboard.ime.OwnRestarts.MIN_AGE_MS
import com.wasimaster.wmkeyboard.ime.OwnRestarts.MIN_GAIN_KB
import com.wasimaster.wmkeyboard.ime.OwnRestarts.MIN_GAP_MS
import com.wasimaster.wmkeyboard.ime.OwnRestarts.MIN_HIDDEN_MS
import com.wasimaster.wmkeyboard.ime.OwnRestarts.POOR_GAIN_WAIT_MS
import com.wasimaster.wmkeyboard.ime.OwnRestarts.Record
import com.wasimaster.wmkeyboard.ime.OwnRestarts.State
import com.wasimaster.wmkeyboard.ime.OwnRestarts.UNKNOWN_BOOT
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** When low memory mode may end the keyboard's process ([OwnRestarts]), and what it remembers of it. */
class OwnRestartsTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val now = 1_790_000_000_000L

    /** Everything holds, each by no more than it has to. */
    private val ready = State(
        lowMemoryMode = true,
        unlocked = true,
        defaultKeyboard = true,
        screenOff = true,
        shown = true,
        hiddenMs = MIN_HIDDEN_MS,
        collected = true,
        voiceModelLoaded = false,
        processAgeMs = MIN_AGE_MS,
        now = now,
        bootCount = 7,
        heldKb = 80_000L + MIN_GAIN_KB,
    )
    private val record = Record(versionCode = 53, freshKb = 80_000L)

    @Test
    fun `a grown process ends when everything holds`() {
        assertNull(OwnRestarts.refusal(ready, record))
    }

    @Test
    fun `each condition alone keeps the process`() {
        listOf(
            "mode off" to ready.copy(lowMemoryMode = false),
            "before the unlock" to ready.copy(unlocked = false),
            "another keyboard" to ready.copy(defaultKeyboard = false),
            "screen on" to ready.copy(screenOff = false),
            "never shown" to ready.copy(shown = false),
            "hidden a moment ago" to ready.copy(hiddenMs = MIN_HIDDEN_MS - 1),
            "engines still loaded" to ready.copy(collected = false),
            "voice model loaded" to ready.copy(voiceModelLoaded = true),
            "young process" to ready.copy(processAgeMs = MIN_AGE_MS - 1),
            "no boot count" to ready.copy(bootCount = UNKNOWN_BOOT),
            "memory not readable" to ready.copy(heldKb = null),
            "too little to gain" to ready.copy(heldKb = 80_000L + MIN_GAIN_KB - 1),
        ).forEach { (name, state) -> assertNotNull(name, OwnRestarts.refusal(state, record)) }
    }

    @Test
    fun `without a figure for this version there is no restart, not even one to learn it`() {
        assertNotNull(OwnRestarts.refusal(ready, record.copy(freshKb = 0)))
        val updated = OwnRestarts.forVersion(record, 54)
        assertEquals(0L, updated.freshKb)
        assertNotNull(OwnRestarts.refusal(ready, updated))
    }

    @Test
    fun `a day has to pass between two restarts`() {
        assertNotNull(OwnRestarts.refusal(ready, record.copy(lastAt = now - MIN_GAP_MS + 1)))
        assertNull(OwnRestarts.refusal(ready, record.copy(lastAt = now - MIN_GAP_MS)))
        // The clock was set back since.
        assertNotNull(OwnRestarts.refusal(ready, record.copy(lastAt = now + 1)))
    }

    @Test
    fun `a restart that gave little back makes the next one wait a week`() {
        val ended = OwnRestarts.restarting(record, kb = 100_000L, now = now, uptime = 5_000L, boot = 7)

        val poor = OwnRestarts.afterFirstIdle(ended, kb = 100_000L - MIN_GAIN_KB + 1, now = now)
        assertEquals(now + POOR_GAIN_WAIT_MS, poor.waitUntil)
        val late = ready.copy(heldKb = 200_000L)
        assertNotNull(OwnRestarts.refusal(late.copy(now = now + POOR_GAIN_WAIT_MS - 1), poor))
        assertNull(OwnRestarts.refusal(late.copy(now = now + POOR_GAIN_WAIT_MS), poor))

        val good = OwnRestarts.afterFirstIdle(ended, kb = 100_000L - MIN_GAIN_KB, now = now)
        assertEquals(0L, good.waitUntil)
        assertEquals(100_000L - MIN_GAIN_KB, good.freshKb)
        // Measured once: the process after that is not held against the same restart.
        assertEquals(good, OwnRestarts.afterFirstIdle(good, kb = good.freshKb, now = now))
    }

    @Test
    fun `a keyboard that came back late does not restart again`() {
        val ended = OwnRestarts.restarting(record, kb = 100_000L, now = now, uptime = 5_000L, boot = 7)

        val inTime = OwnRestarts.cameBack(ended, uptime = 5_000L + MAX_RETURN_MS, boot = 7)
        assertFalse(inTime.cameBackLate)
        assertEquals("judged once", inTime, OwnRestarts.cameBack(inTime, uptime = 9_000_000L, boot = 7))

        val late = OwnRestarts.cameBack(ended, uptime = 5_001L + MAX_RETURN_MS, boot = 7)
        assertTrue(late.cameBackLate)
        assertNotNull(OwnRestarts.refusal(ready.copy(now = now + MIN_GAP_MS), late))

        assertFalse("switching the mode gives it another chance", OwnRestarts.modeSwitched(late).cameBackLate)
        assertFalse("so does an update", OwnRestarts.forVersion(late, 54).cameBackLate)
        assertTrue(OwnRestarts.forVersion(late, 53).cameBackLate)
    }

    @Test
    fun `a start of the phone in between says nothing about coming back`() {
        val ended = OwnRestarts.restarting(record, kb = 100_000L, now = now, uptime = 5_000L, boot = 7)
        assertFalse(OwnRestarts.cameBack(ended, uptime = 9_000_000L, boot = 8).cameBackLate)
        assertFalse(OwnRestarts.cameBack(ended, uptime = 9_000_000L, boot = UNKNOWN_BOOT).cameBackLate)
        assertFalse(OwnRestarts.cameBack(ended, uptime = 1_000L, boot = 7).cameBackLate)
    }

    @Test
    fun `an update keeps the day and the week`() {
        val before = record.copy(lastAt = now, waitUntil = now + 1, lastKb = 100_000L)
        assertEquals(Record(versionCode = 54, lastAt = now, waitUntil = now + 1), OwnRestarts.forVersion(before, 54))
    }

    @Test
    fun `memory held counts what is swapped out too`() {
        val status = listOf("Name:\tkeyboard", "VmRSS:\t  300000 kB", "RssAnon:\t   60000 kB", "VmSwap:\t   21000 kB")
        assertEquals(81_000L, OwnRestarts.heldKb(status))
        assertEquals(60_000L, OwnRestarts.heldKb(status.dropLast(1)))
        // A kernel from before 4.5 does not split the figure up.
        assertNull(OwnRestarts.heldKb(status.filterNot { it.startsWith("RssAnon") }))
        assertNull(OwnRestarts.heldKb(emptyList()))
    }

    @Test
    fun `the record reads back as it was written`() {
        val full = Record(53, 80_000L, now, 100_000L, now + 1, 5_000L, 7, cameBackLate = true)
        assertEquals(full, OwnRestarts.decode(OwnRestarts.encode(full)))
        assertEquals(Record(), OwnRestarts.decode(""))
        assertEquals(Record(), OwnRestarts.decode("not a record\nfreshKb=many"))
    }

    @Test
    fun `the first collection after the keyboard was up says what a fresh process holds`() {
        val figure = FreshFigure()
        figure.collected(now = 5_000L, larger = false, heldKb = 40_000L)
        assertEquals("never shown", 0L, figure.take())

        figure.shown(10_000L)
        figure.collected(now = 20_000L, larger = false, heldKb = 80_000L)
        // Another service in the same process, later.
        figure.shown(30_000L)
        figure.collected(now = 40_000L, larger = false, heldKb = 130_000L)
        assertEquals(80_000L, figure.take())
        assertEquals("handed over once", 0L, figure.take())
    }

    @Test
    fun `a process made larger gives its figure later, while it is still young`() {
        val figure = FreshFigure()
        figure.shown(10_000L)
        figure.collected(now = 20_000L, larger = true, heldKb = 140_000L)
        assertEquals(0L, figure.take())
        figure.collected(now = 9_999L + MIN_AGE_MS, larger = false, heldKb = 85_000L)
        assertEquals(85_000L, figure.take())

        val old = FreshFigure()
        old.shown(10_000L)
        old.collected(now = 10_000L + MIN_AGE_MS, larger = false, heldKb = 130_000L)
        assertEquals("a grown process is no measure of a fresh one", 0L, old.take())
    }

    private fun store(file: File, version: Int = 53, uptime: Long = 1_000L, boot: Int = 7) =
        OwnRestartStore({ file }, version, uptime, { boot })

    @Test
    fun `the next process finds what the last one wrote`() {
        val file = File(tmp.root, "no_backup/own_restarts")
        assertTrue(store(file).change { OwnRestarts.afterFirstIdle(it, 80_000L, now) })
        assertTrue(store(file).change { OwnRestarts.restarting(it, 100_000L, now, uptime = 5_000L, boot = 7) })

        val next = store(file, uptime = 6_000L).record()
        assertEquals(80_000L, next.freshKb)
        assertEquals(100_000L, next.lastKb)
        assertEquals(0L, next.endedUptime)
        assertFalse(next.cameBackLate)
        assertTrue(store(file, uptime = 5_001L + MAX_RETURN_MS).record().cameBackLate)
        assertEquals(0L, store(file, version = 54, uptime = 6_000L).record().freshKb)
    }

    @Test
    fun `a restart called off leaves no trace`() {
        val file = File(tmp.root, "own_restarts")
        val store = store(file)
        store.change { it.copy(freshKb = 80_000L, lastAt = 5L) }
        val before = store.record()
        store.change { OwnRestarts.restarting(it, 100_000L, now, uptime = 5_000L, boot = 7) }
        assertTrue(store.change { OwnRestarts.calledOff(it, before) })
        assertEquals(before, store.record())
        assertEquals(before, store(file, uptime = 9_000_000L).record())
    }

    @Test
    fun `a record that cannot be written says so`() {
        // A file where the folder should be.
        val blocked = File(tmp.newFile("taken"), "own_restarts")
        assertFalse(store(blocked).change { OwnRestarts.restarting(it, 100_000L, now, uptime = 5_000L, boot = 7) })
    }
}
