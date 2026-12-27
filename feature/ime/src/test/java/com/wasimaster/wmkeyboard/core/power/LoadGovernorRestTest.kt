package com.wasimaster.wmkeyboard.core.power

import android.os.Looper
import android.view.FrameMetrics
import android.view.Window
import com.wasimaster.wmkeyboard.core.settings.LoadLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.FrameMetricsBuilder
import org.robolectric.shadows.ShadowWindow
import java.time.Duration

/**
 * The rest from counting frames ends by itself: a panel that is only scrolled
 * brings no key, and its stutter has to be seen all the same.
 */
@RunWith(RobolectricTestRunner::class)
class LoadGovernorRestTest {

    private val window: Window = ShadowWindow.create(RuntimeEnvironment.getApplication())
    private val governor = LoadGovernor(RuntimeEnvironment.getApplication()).apply { attach(window) }

    private fun frames(count: Int, millis: Long) {
        val frame = FrameMetricsBuilder().setMetric(FrameMetrics.DRAW_DURATION, millis * 1_000_000).build()
        repeat(count) { shadowOf(window).reportOnFrameMetricsAvailable(frame) }
    }

    private fun pass(seconds: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(seconds))

    /** The slow opening frames, which do not count, and a good batch. */
    private fun startResting() = frames(count = 10 + 60, millis = 5)

    /** Long enough to be believed. */
    private fun stutter() {
        frames(count = 60, millis = 100)
        pass(seconds = 3)
        frames(count = 60, millis = 100)
    }

    @Test
    fun `frames go uncounted during the rest`() {
        startResting()
        stutter()
        assertEquals(LoadLevel.NORMAL, governor.state.value.level)
    }

    @Test
    fun `a stutter after the rest counts without a key`() {
        startResting()
        pass(seconds = 16)
        stutter()
        assertNotEquals(LoadLevel.NORMAL, governor.state.value.level)
    }

    @Test
    fun `a listener a key took off is back after the rest without another`() {
        startResting()
        governor.noteUse()
        pass(seconds = 16)
        stutter()
        assertNotEquals(LoadLevel.NORMAL, governor.state.value.level)
    }

    @Test
    fun `a hidden keyboard is not listened to again`() {
        startResting()
        governor.noteUse()
        governor.detach()
        pass(seconds = 16)
        stutter()
        assertEquals(LoadLevel.NORMAL, governor.state.value.level)
    }
}
