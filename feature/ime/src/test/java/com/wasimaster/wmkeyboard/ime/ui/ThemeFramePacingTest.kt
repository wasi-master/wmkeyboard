package com.wasimaster.wmkeyboard.ime.ui

import com.wasimaster.wmkeyboard.core.settings.MotionBudget
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.ceil

/** The cap of a theme's own motion is counted from the frame last drawn. */
class ThemeFramePacingTest {

    private val gap = MotionBudget.NORMAL.boardEffectGapMs

    private companion object {
        /** From the end of a wait to the loop asking for its frame. */
        const val WAKE_MS = 0.2
    }

    /** Frames drawn in a second at [hz], when each keeps the main thread for [workMs]. */
    private fun drawnPerSecond(hz: Int, workMs: Long): Int {
        val beat = 1000.0 / hz
        var frame = 0L
        var drawn = 0
        while (frame * beat < 999.0) {
            drawn++
            val at = (frame * beat).toLong()
            val asked = at + workMs + frameWaitMs(gap, at, at + workMs) + WAKE_MS
            frame = maxOf(frame + 1, ceil(asked / beat).toLong())
        }
        return drawn
    }

    @Test
    fun `the work of a frame comes out of the wait`() {
        assertEquals(gap, frameWaitMs(gap, lastFrameMs = 1000, nowMs = 1000))
        assertEquals(gap - 5, frameWaitMs(gap, lastFrameMs = 1000, nowMs = 1005))
        assertEquals(0L, frameWaitMs(gap, lastFrameMs = 1000, nowMs = 1040))
    }

    @Test
    fun `the first frame and an uncapped one do not wait`() {
        assertEquals(0L, frameWaitMs(gap, lastFrameMs = 0, nowMs = 5_000_000))
        assertEquals(0L, frameWaitMs(0, lastFrameMs = 1000, nowMs = 1000))
    }

    @Test
    fun `a frame time ahead of the clock never waits longer than the gap`() {
        assertEquals(gap, frameWaitMs(gap, lastFrameMs = 2000, nowMs = 1000))
    }

    @Test
    fun `a 60 Hz screen keeps every frame however busy the last one was`() {
        for (workMs in 0L..14L) assertEquals("work $workMs ms", 60, drawnPerSecond(60, workMs))
    }

    @Test
    fun `a faster screen draws every second frame`() {
        for (workMs in 0L..8L) {
            assertEquals("work $workMs ms", 45, drawnPerSecond(90, workMs))
            assertEquals("work $workMs ms", 60, drawnPerSecond(120, workMs))
        }
    }
}
