package com.wasimaster.wmkeyboard.core.util

import org.junit.Assert.assertEquals
import org.junit.Test

/** What a screen's end lets go of, and an owner that ends before the process taking its part back. */
class StartedActivitiesTest {

    @Test
    fun `an owner takes back its own release and no other's`() {
        var first = 0
        var second = 0
        val old: () -> Unit = { first++ }
        val new: () -> Unit = { second++ }
        StartedActivities.onAllStopped(KEY, old)
        StartedActivities.releaseIfNoneStarted()
        assertEquals(1, first)

        // The next owner registered before the last one ended.
        StartedActivities.onAllStopped(KEY, new)
        StartedActivities.forget(KEY, old)
        StartedActivities.releaseIfNoneStarted()
        assertEquals(1, first)
        assertEquals(1, second)

        StartedActivities.forget(KEY, new)
        StartedActivities.releaseIfNoneStarted()
        assertEquals(1, second)
    }

    private companion object {
        const val KEY = "test.startedActivities"
    }
}
