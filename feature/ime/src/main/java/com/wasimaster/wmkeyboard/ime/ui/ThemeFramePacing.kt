package com.wasimaster.wmkeyboard.ime.ui

import android.os.SystemClock
import com.wasimaster.wmkeyboard.core.settings.MotionBudget
import kotlinx.coroutines.delay

/**
 * The frame rate a theme's moving parts are drawn at right now, set by the
 * service from the phone's load (see `LoadGovernor`) and read by the frame
 * loops each frame. A plain volatile rather than snapshot state: the loops
 * read it between frames, and a change of budget must not recompose the
 * board.
 *
 * The settings app shares the process and never sets it, so its previews and
 * editor run at [MotionBudget.NORMAL], the same caps the keyboard has when
 * the phone is idle.
 */
object ThemeFramePacing {
    @Volatile
    var budget: MotionBudget = MotionBudget.NORMAL
}

/**
 * Waits out the rest of a capped frame before the next frame of a board
 * effect is asked for; returns at once when there is no cap.
 */
internal suspend fun paceBoardEffectFrame() {
    val gap = ThemeFramePacing.budget.boardEffectGapMs
    if (gap > 0L) delay(gap)
}

/**
 * The same cap, counted from the frame last drawn ([lastFrameMs], its frame
 * time) rather than from now. The work of that frame then comes out of the
 * wait: added to it, a few busy milliseconds carried a 60 Hz screen past its
 * next frame, and the motion flipped between 60 and 30.
 *
 * Frames only come on the screen's own beat, so the cap is met by drawing
 * every second one at 90 Hz (45 a second) and at 120 Hz (60).
 */
internal suspend fun paceBoardEffectFrame(lastFrameMs: Long) {
    val wait = frameWaitMs(ThemeFramePacing.budget.boardEffectGapMs, lastFrameMs, SystemClock.uptimeMillis())
    if (wait > 0L) delay(wait)
}

/** What is left at [nowMs] of a gap of [gapMs] that began with the frame at [lastFrameMs]. */
internal fun frameWaitMs(gapMs: Long, lastFrameMs: Long, nowMs: Long): Long =
    (lastFrameMs + gapMs - nowMs).coerceIn(0L, gapMs)

/** The same for the theme's font motion ([FontMotionLayer]). */
internal suspend fun paceFontMotionFrame() {
    val gap = ThemeFramePacing.budget.fontMotionGapMs
    if (gap > 0L) delay(gap)
}

/** The same for the theme's colour flow (the FLOW and HUE_CYCLE animations). */
internal suspend fun paceThemeFlowFrame() {
    val gap = ThemeFramePacing.budget.themeFlowGapMs
    if (gap > 0L) delay(gap)
}
