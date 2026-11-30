package com.wasimaster.wmkeyboard.app

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What stops a GIF being made from a video (#1652): a cancel, and the end of the window it was shared to. */
class VideoGifStopTest {

    private fun stops(check: () -> Unit): Boolean = runCatching { check() }.exceptionOrNull() is CancellationException

    @Test
    fun `a shared video is only read while its window is there`() {
        val store = ViewModelStore()
        val factory = viewModelFactory { initializer { SharedVideoWindow() } }
        val window = ViewModelProvider(store, factory)[SharedVideoWindow::class.java]
        val check = VideoGifs.stopCheck(Job()) { window.open }
        assertFalse(stops(check))

        // What an activity does when it ends for good, and not when the screen is turned.
        store.clear()
        assertFalse(window.open)
        assertTrue(stops(check))
    }

    @Test
    fun `a cancel stops a shared video and a picked one`() {
        val job = Job()
        val shared = VideoGifs.stopCheck(job) { true }
        val picked = VideoGifs.stopCheck(job, lent = null)
        assertFalse(stops(shared))
        assertFalse(stops(picked))
        job.cancel()
        assertTrue(stops(shared))
        assertTrue(stops(picked))
    }
}
