package com.wasimaster.wmkeyboard.app

import android.app.Activity
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.wasimaster.wmkeyboard.core.helpvisuals.HelpTheme
import com.wasimaster.wmkeyboard.core.util.StartedActivities
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The help pictures' index goes once the settings app is gone, and comes back
 * with the next screen. A screen that is only stopped never asks for it again,
 * so it must still be there when that screen returns.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HelpVisualsReleaseTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val activity = Activity()

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() {
        HelpVisuals.packs.clear()
        HelpVisuals.release()
        Dispatchers.resetMain()
    }

    /** What the settings app does as it opens; the wait is for the read on the IO thread. */
    private fun open() {
        repeat(WAIT_STEPS) {
            HelpVisuals.warm(context)
            if (HelpVisuals.loaded != null) return
            Thread.sleep(WAIT_STEP_MS)
        }
    }

    @Test
    fun `gone with the settings app, and back with the next screen`() {
        repeat(2) {
            open()
            assertNotNull(HelpVisuals.loaded)
            StartedActivities.releaseIfNoneStarted()
            assertNull(HelpVisuals.loaded)
        }
    }

    @Test
    fun `kept for a screen that was left with Home`() {
        StartedActivities.onActivityCreated(activity, null)
        StartedActivities.onActivityStarted(activity)
        open()
        StartedActivities.onActivityStopped(activity)
        StartedActivities.releaseIfNoneStarted()
        assertNotNull(HelpVisuals.loaded)

        StartedActivities.onActivityDestroyed(activity)
        StartedActivities.releaseIfNoneStarted()
        assertNull(HelpVisuals.loaded)
    }

    @Test
    fun `kept while a pack downloads`() = runBlocking {
        HelpVisuals.ready(context)
        val theme = HelpTheme.entries.first()
        HelpVisuals.packs[theme] = HelpVisuals.Fetch.Running(0f)
        StartedActivities.releaseIfNoneStarted()
        assertNotNull(HelpVisuals.loaded)

        HelpVisuals.packs.remove(theme)
        StartedActivities.releaseIfNoneStarted()
        assertNull(HelpVisuals.loaded)
    }

    private companion object {
        const val WAIT_STEPS = 500
        const val WAIT_STEP_MS = 10L
    }
}
