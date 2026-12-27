package com.wasimaster.wmkeyboard.core.settings

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Test
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger

/** The flow every process-long reader of the settings shares ([sharedIn], [SharedSettings]). */
class SharedSettingsTest {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @After fun stop() {
        scope.cancel()
        SharedSettings.reset()
    }

    /** What is sent to [source], as a flow that stays open. */
    private fun Channel<Int>.open(starts: AtomicInteger): Flow<Int> = flow {
        starts.incrementAndGet()
        for (value in this@open) emit(value)
    }

    @Test fun oneCollectionServesEveryone() = runBlocking {
        withTimeout(WAIT_MS) {
            val source = Channel<Int>(Channel.UNLIMITED)
            val starts = AtomicInteger()
            val shared = source.open(starts).sharedIn(scope, {})
            source.send(1)
            assertEquals(1, shared.first())
            // A later collector starts from the newest value, without a second read.
            assertEquals(1, shared.first())
            assertEquals(1, starts.get())
        }
    }

    @Test fun aValueEqualToTheLastStillArrives() = runBlocking {
        // The unlock and a Keyman pack's arrival can leave the settings as they were.
        withTimeout(WAIT_MS) {
            val source = Channel<Int>(Channel.UNLIMITED)
            val shared = source.open(AtomicInteger()).sharedIn(scope, {})
            val seen = Channel<Int>(Channel.UNLIMITED)
            val watcher = launch(Dispatchers.Default) { shared.collect { seen.send(it) } }
            source.send(7)
            assertEquals(7, seen.receive())
            source.send(7)
            assertEquals(7, seen.receive())
            watcher.cancel()
        }
    }

    @Test fun aFailureIsReportedAndReadAgain() = runBlocking {
        withTimeout(WAIT_MS) {
            val starts = AtomicInteger()
            val reported = CompletableDeferred<Throwable>()
            val shared = flow {
                if (starts.incrementAndGet() == 1) throw IOException("disk")
                emit(3)
                awaitCancellation()
            }.sharedIn(scope, { reported.complete(it) }, retryFirstMs = 1L)
            assertEquals(3, shared.first())
            assertEquals("disk", reported.await().message)
        }
    }

    @Test fun aSlowCollectorHoldsNobodyUp() = runBlocking {
        withTimeout(WAIT_MS) {
            val source = Channel<Int>(Channel.UNLIMITED)
            val shared = source.open(AtomicInteger()).sharedIn(scope, {})
            val stuck = CompletableDeferred<Unit>()
            val slow = launch(Dispatchers.Default) {
                shared.collect {
                    stuck.complete(Unit)
                    awaitCancellation()
                }
            }
            source.send(1)
            stuck.await()
            val quick = async(Dispatchers.Default) { shared.first { it == 200 } }
            for (i in 2..200) source.send(i)
            assertEquals(200, quick.await())
            slow.cancel()
        }
    }

    @Test fun theProcessHasOneUntilItIsReset() {
        val none = flow<LiveSettings> { awaitCancellation() }
        val first = SharedSettings.flow { none }
        assertSame(first, SharedSettings.flow { error("made once") })
        SharedSettings.reset()
        assertNotSame(first, SharedSettings.flow { none })
    }

    private companion object {
        const val WAIT_MS = 10_000L
    }
}
