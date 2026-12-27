package com.wasimaster.wmkeyboard.core.notify

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** Stopping a job, and giving back what was opened for it (#1652). */
@RunWith(RobolectricTestRunner::class)
class BackgroundTasksTest {

    private val releases = AtomicInteger()
    private val released = CountDownLatch(1)

    private fun start(key: String, work: suspend (BackgroundTasks.Progress) -> BackgroundTasks.Outcome) =
        BackgroundTasks.start(
            RuntimeEnvironment.getApplication(), key, "Title", "It failed",
            work = work,
            release = {
                releases.incrementAndGet()
                released.countDown()
            },
        )

    private fun await(latch: CountDownLatch) = assertTrue("waited too long", latch.await(WAIT_MS, TimeUnit.MILLISECONDS))

    private fun awaitGone(key: String) {
        runBlocking { withTimeout(WAIT_MS) { BackgroundTasks.all.first { key !in it } } }
    }

    private fun awaitEnd(key: String): TaskState.Ended =
        runBlocking { withTimeout(WAIT_MS) { BackgroundTasks.all.first { it[key] is TaskState.Ended } } }[key] as TaskState.Ended

    @Test
    fun `a cancelled job has no ending, releases once, and can be started again`() {
        val running = CountDownLatch(1)
        assertTrue(
            start("waiting") {
                running.countDown()
                awaitCancellation()
            },
        )
        await(running)
        assertTrue(BackgroundTasks.isRunning("waiting"))
        assertTrue(BackgroundTasks.anyRunning)
        BackgroundTasks.cancel("waiting")
        awaitGone("waiting")
        await(released)
        assertEquals(1, releases.get())

        assertTrue(start("waiting") { BackgroundTasks.Outcome("done") })
        assertEquals("done", awaitEnd("waiting").message)
        BackgroundTasks.dismiss("waiting")
    }

    @Test
    fun `work that never waits stops where it checks, with its own clean-up done`() {
        val running = CountDownLatch(1)
        val cleaned = CountDownLatch(1)
        start("busy") {
            val job = currentCoroutineContext()
            try {
                for (turn in 0L until Long.MAX_VALUE) {
                    if (turn == 0L) running.countDown()
                    job.ensureActive()
                }
            } finally {
                cleaned.countDown()
            }
            BackgroundTasks.Outcome("not reached")
        }
        await(running)
        BackgroundTasks.cancel("busy")
        awaitGone("busy")
        await(released)
        assertEquals(0, cleaned.count)
    }

    @Test
    fun `work that stops itself ends like a cancelled job`() {
        val carryOn = CountDownLatch(1)
        assertTrue(
            start("stopping") {
                carryOn.await()
                throw CancellationException("stopped by itself")
            },
        )
        carryOn.countDown()
        awaitGone("stopping")
        await(released)
        assertEquals(1, releases.get())
    }

    @Test
    fun `work that is past stopping still says how it ended`() {
        val running = CountDownLatch(1)
        val carryOn = CountDownLatch(1)
        start("late") {
            running.countDown()
            carryOn.await()
            BackgroundTasks.Outcome("added")
        }
        await(running)
        BackgroundTasks.cancel("late")
        carryOn.countDown()
        val end = awaitEnd("late")
        assertEquals("added", end.message)
        assertTrue(end.ok)
        await(released)
        // Being over is not being cancelled: the message is still there to show.
        assertEquals(end, BackgroundTasks.all.value["late"])
        BackgroundTasks.dismiss("late")
    }

    @Test
    fun `a job that fails releases too, and one that never started does not`() {
        val running = CountDownLatch(1)
        val carryOn = CountDownLatch(1)
        start("failing") {
            running.countDown()
            carryOn.await()
            error("broken")
        }
        await(running)
        assertFalse(start("failing") { BackgroundTasks.Outcome("not run") })
        assertEquals(0, releases.get())
        carryOn.countDown()
        val end = awaitEnd("failing")
        assertEquals("It failed", end.message)
        assertFalse(end.ok)
        await(released)
        assertEquals(1, releases.get())
        BackgroundTasks.dismiss("failing")
    }

    @Test
    fun `cancelling a job that is not there does nothing`() {
        BackgroundTasks.cancel("nothing")
        assertFalse("nothing" in BackgroundTasks.all.value)
    }

    private companion object {
        const val WAIT_MS = 10_000L
    }
}
