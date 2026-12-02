package com.wasimaster.wmkeyboard.core.settings.sink

import com.wasimaster.wmkeyboard.core.settings.sync.Remembered
import com.wasimaster.wmkeyboard.core.settings.sync.Stamped
import com.wasimaster.wmkeyboard.core.settings.sync.SyncFile
import com.wasimaster.wmkeyboard.core.settings.sync.SyncMerge
import com.wasimaster.wmkeyboard.core.settings.sync.SyncNaming
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Two phones over KDE Connect (#308), with the link played by hand: phone A
 * changes a setting while B is away, the file waits in A's mailbox and queue,
 * crosses when the two meet, and B merges it with the rules every other
 * location uses. Nothing here is new merge logic; the point is that the
 * queue hands the merge exactly the file a server would have.
 */
class NearbySyncHandOffTest {

    private val dirs = ArrayList<File>()

    @After
    fun tearDown() {
        dirs.forEach { it.deleteRecursively() }
    }

    private fun mailbox(): File = Files.createTempDirectory("mailbox").toFile().also { dirs += it }

    private val s = "settings"
    private val a = "aaaaaaaa"
    private val b = "bbbbbbbb"

    /** KDE Connect ids, as the queue keys devices. */
    private val phoneA = "a0a0a0a0a0a0a0a0a0a0a0a0a0a0a0a0"
    private val phoneB = "b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0"

    private fun v(x: String) = JsonPrimitive(x)

    private fun remembered(vararg pairs: Pair<String, String>, t: Long = 100) =
        mapOf(s to pairs.associate { (k, value) -> k to Remembered(SyncMerge.hash(v(value)), t, b) })

    /** Phone A's pass: its own change, no other file yet, written for B. */
    private fun passOnA(sound: String, nowMs: Long): SyncFile {
        val result = SyncMerge.merge(
            local = mapOf(s to mapOf<String, JsonElement>("sound" to v(sound))),
            remembered = remembered("sound" to "soft"),
            remotes = emptyList(),
            me = a,
            nowMs = nowMs,
            firstSync = false,
        )
        return SyncFile(a, "Pixel 8", nowMs, result.merged)
    }

    /** Writes [file] into [dir] the way the sync pass does, through the sink the location uses, with the link down. */
    private fun writeForB(dir: File, file: SyncFile, queue: NearbySyncQueue, nowMs: Long): String = runBlocking {
        val name = SyncNaming.name(a, file.device, encrypted = false)
        val sink = MailboxSink(dir, "nearby:$phoneB") { written, bytes ->
            // NearbySyncQueue.push without a link: queued, nothing sent.
            queue.enqueue(phoneB, written, NearbySyncQueue.hashOf(bytes), nowMs)
        }
        sink.write(name, "application/json") { out -> SyncFile.encodeTo(out, file) }.getOrThrow()
        name
    }

    @Test
    fun `a change made while the other phone is away waits, crosses, and merges by the usual rules`() = runBlocking<Unit> {
        val boxOnA = mailbox()
        val boxOnB = mailbox()
        val queueOnA = NearbySyncQueue(null)

        // B is away: A's change is written and waits.
        val name = writeForB(boxOnA, passOnA("loud", nowMs = 5_000), queueOnA, nowMs = 5_000)
        assertTrue(queueOnA.peer(phoneB).waiting)

        // A changes it again before they meet: the newer file replaces the
        // older one in place, and it is the one that waits.
        writeForB(boxOnA, passOnA("off", nowMs = 6_000), queueOnA, nowMs = 6_000)
        val waiting = boxOnA.listFiles().orEmpty().filter { SyncNaming.isOurs(it.name) }
        assertEquals(1, waiting.size)

        // They meet: the file goes as it is (the hub's sendOwn), lands in
        // B's mailbox (the hub's received), and B answers with its hash.
        val bytes = File(boxOnA, name).readBytes()
        queueOnA.sent(phoneB, NearbySyncQueue.hashOf(bytes), nowMs = 7_000)
        File(boxOnB, name).writeBytes(bytes)
        assertTrue(queueOnA.delivered(phoneB, NearbySyncQueue.hashOf(bytes), nowMs = 7_100))
        assertFalse(queueOnA.peer(phoneB).waiting)

        // B's pass reads its mailbox as it reads any location.
        val sinkOnB = MailboxSink(boxOnB, "nearby:$phoneA") { _, _ -> }
        val entries = sinkOnB.list().getOrThrow()
        val newest = SyncNaming.newestOfOthers(entries, me = b, inGroup = "")
        assertEquals(1, newest.size)
        val file = sinkOnB.read(newest.single()).getOrThrow().use { SyncFile.decode(it.bufferedReader().readText()) }
        assertNotNull(file)
        val folded = LinkedHashMap<String, MutableMap<String, Stamped>>()
        SyncMerge.fold(folded, file!!.table, keep = setOf(s))
        val merged = SyncMerge.merge(
            local = mapOf(s to mapOf<String, JsonElement>("sound" to v("soft"))),
            remembered = remembered("sound" to "soft"),
            remotes = listOf(folded),
            me = b,
            nowMs = 8_000,
            firstSync = false,
        )
        // The newest change made on A while B was away is what B applies.
        assertEquals(v("off"), merged.changes[s]!!["sound"])
        assertEquals(a, merged.merged[s]!!["sound"]!!.by)
    }

    @Test
    fun `a change made on both phones while apart is settled by the later stamp`() = runBlocking<Unit> {
        val boxOnA = mailbox()
        val queueOnA = NearbySyncQueue(null)
        val name = writeForB(boxOnA, passOnA("loud", nowMs = 5_000), queueOnA, nowMs = 5_000)
        val fromA = SyncFile.decode(File(boxOnA, name).readText())!!

        // B changed the same setting later, while away.
        val folded = LinkedHashMap<String, MutableMap<String, Stamped>>()
        SyncMerge.fold(folded, fromA.table, keep = setOf(s))
        val merged = SyncMerge.merge(
            local = mapOf(s to mapOf<String, JsonElement>("sound" to v("quiet"))),
            remembered = remembered("sound" to "soft"),
            remotes = listOf(folded),
            me = b,
            nowMs = 9_000,
            firstSync = false,
        )
        assertTrue(merged.changes.isEmpty())
        assertEquals(v("quiet"), merged.merged[s]!!["sound"]!!.value)
    }
}
