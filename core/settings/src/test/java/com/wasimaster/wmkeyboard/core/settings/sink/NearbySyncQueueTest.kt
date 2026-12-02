package com.wasimaster.wmkeyboard.core.settings.sink

import java.io.File
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The outbound queue for devices synced over KDE Connect (#308): one file per
 * device, the newest, waiting until the device says it kept it.
 */
class NearbySyncQueueTest {

    private val dirs = ArrayList<File>()

    @After
    fun tearDown() {
        dirs.forEach { it.deleteRecursively() }
    }

    private fun tempFile(): File {
        val dir = Files.createTempDirectory("nearby-queue").toFile().also { dirs += it }
        return File(dir, NearbySyncQueue.FILE)
    }

    private val phone = "f3a9c2b17d6e4a0b9c8d7e6f5a4b3c2d"
    private val name = "wmkeyboard-sync_aaaaaaaa_Pixel-8.wmsync.json"
    private val first = NearbySyncQueue.hashOf("one".toByteArray())
    private val second = NearbySyncQueue.hashOf("two".toByteArray())

    @Test
    fun `a file written for an out of reach phone waits`() {
        val queue = NearbySyncQueue(null)
        queue.enqueue(phone, name, first, nowMs = 1_000)
        assertTrue(queue.peer(phone).waiting)
        assertFalse(queue.peer(phone).sentUnconfirmed)
        assertEquals(setOf(phone), queue.waiting())
        assertEquals(1_000L, queue.peer(phone).queuedAtMs)
    }

    @Test
    fun `the same file again keeps the time it first waited from`() {
        val queue = NearbySyncQueue(null)
        queue.enqueue(phone, name, first, nowMs = 1_000)
        queue.enqueue(phone, name, first, nowMs = 9_000)
        assertEquals(1_000L, queue.peer(phone).queuedAtMs)
    }

    @Test
    fun `a newer file takes the older one's place`() {
        val queue = NearbySyncQueue(null)
        queue.enqueue(phone, name, first, nowMs = 1_000)
        queue.enqueue(phone, name, second, nowMs = 2_000)
        assertEquals(second, queue.peer(phone).pendingHash)
        assertEquals(2_000L, queue.peer(phone).queuedAtMs)
    }

    @Test
    fun `sent but not answered still waits, and says it went`() {
        val queue = NearbySyncQueue(null)
        queue.enqueue(phone, name, first, nowMs = 1_000)
        queue.sent(phone, first, nowMs = 1_500)
        assertTrue(queue.peer(phone).waiting)
        assertTrue(queue.peer(phone).sentUnconfirmed)
    }

    @Test
    fun `a send of a file no longer waiting is not counted`() {
        val queue = NearbySyncQueue(null)
        queue.enqueue(phone, name, second, nowMs = 2_000)
        queue.sent(phone, first, nowMs = 2_500)
        assertEquals(0L, queue.peer(phone).sentAtMs)
    }

    @Test
    fun `the answer for the waiting file ends the wait`() {
        val queue = NearbySyncQueue(null)
        queue.enqueue(phone, name, first, nowMs = 1_000)
        queue.sent(phone, first, nowMs = 1_500)
        assertTrue(queue.delivered(phone, first, nowMs = 1_600))
        assertFalse(queue.peer(phone).waiting)
        assertTrue(queue.waiting().isEmpty())
        assertEquals(1_600L, queue.peer(phone).lastExchangeMs)
    }

    @Test
    fun `an answer for an older file leaves the newer one waiting`() {
        val queue = NearbySyncQueue(null)
        queue.enqueue(phone, name, first, nowMs = 1_000)
        queue.enqueue(phone, name, second, nowMs = 2_000)
        assertFalse(queue.delivered(phone, first, nowMs = 2_100))
        assertTrue(queue.peer(phone).waiting)
    }

    @Test
    fun `a change after delivery waits again`() {
        val queue = NearbySyncQueue(null)
        queue.enqueue(phone, name, first, nowMs = 1_000)
        queue.delivered(phone, first, nowMs = 1_100)
        queue.enqueue(phone, name, second, nowMs = 5_000)
        assertTrue(queue.peer(phone).waiting)
        assertFalse(queue.peer(phone).sentUnconfirmed)
    }

    @Test
    fun `the other phone's file arriving is remembered`() {
        val queue = NearbySyncQueue(null)
        queue.received(phone, nowMs = 3_000)
        assertFalse(queue.peer(phone).waiting)
        assertEquals(3_000L, queue.peer(phone).lastExchangeMs)
    }

    @Test
    fun `the queue outlives the process`() {
        val file = tempFile()
        val queue = NearbySyncQueue(file)
        queue.enqueue(phone, name, first, nowMs = 1_000)
        queue.sent(phone, first, nowMs = 1_500)
        queue.received("other", nowMs = 2_000)

        val again = NearbySyncQueue(file)
        assertEquals(queue.peers.value, again.peers.value)
        assertTrue(again.peer(phone).sentUnconfirmed)
        assertEquals(name, again.peer(phone).pendingName)
    }

    @Test
    fun `forgetting a phone drops it from the file too`() {
        val file = tempFile()
        val queue = NearbySyncQueue(file)
        queue.enqueue(phone, name, first, nowMs = 1_000)
        queue.forget(phone)
        assertTrue(NearbySyncQueue(file).peers.value.isEmpty())
    }

    @Test
    fun `an unreadable file is an empty queue`() {
        assertTrue(NearbySyncQueue.decode("not json").isEmpty())
        assertTrue(NearbySyncQueue.decode("{\"peers\": 3}").isEmpty())
    }

    @Test
    fun `a blank device id is ignored`() {
        val queue = NearbySyncQueue(null)
        queue.enqueue("", name, first, nowMs = 1_000)
        assertTrue(queue.peers.value.isEmpty())
    }

    @Test
    fun `a hash is sha-256 in lowercase hex`() {
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            NearbySyncQueue.hashOf("abc".toByteArray()),
        )
    }
}
