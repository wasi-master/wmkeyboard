package com.wasimaster.wmkeyboard.core.notify

import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** Whether a download is running, for whoever would end the process. */
@RunWith(RobolectricTestRunner::class)
class DownloadNotificationsTest {

    @Test
    fun `a download counts as running from its start until it ends or is dropped`() {
        val app = RuntimeEnvironment.getApplication()
        awaitRunning(false)
        val finished = DownloadNotifications.start(app, "test/finished", "Finished")
        awaitRunning(true)
        finished.done()
        awaitRunning(false)

        DownloadNotifications.start(app, "test/dropped", "Dropped")
        awaitRunning(true)
        DownloadNotifications.clear(app, "test/dropped")
        awaitRunning(false)
    }

    private fun awaitRunning(wanted: Boolean) {
        val deadline = System.nanoTime() + WAIT_NS
        while (DownloadNotifications.anyRunning != wanted && System.nanoTime() < deadline) Thread.sleep(POLL_MS)
        assertTrue("anyRunning is still ${!wanted}", DownloadNotifications.anyRunning == wanted)
    }

    private companion object {
        const val WAIT_NS = 10_000_000_000L
        const val POLL_MS = 10L
    }
}
