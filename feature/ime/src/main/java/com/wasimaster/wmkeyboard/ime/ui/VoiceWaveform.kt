package com.wasimaster.wmkeyboard.ime.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.wasimaster.wmkeyboard.core.settings.VoiceBarSettings
import com.wasimaster.wmkeyboard.ime.KeyboardUiState
import kotlinx.coroutines.delay
import kotlin.math.sqrt

/** The voice surfaces draw [VoiceBarSettings.LOOK_WAVE] rather than the pulsing ring. */
internal fun KeyboardUiState.voiceWaveLook(): Boolean =
    settings.voiceBar.listeningLook == VoiceBarSettings.LOOK_WAVE

/**
 * How far the microphone's pulse ring grows for [level] (#1922): by the
 * square root, so the middle of the range, where a voice at a normal
 * distance sits, moves the ring as much as a shout used to. The level is a
 * plain amplitude, and taken as it is, speech at -20 to -30 dB grew the
 * compact bar's ring by two or three pixels.
 */
internal fun voiceRingGrowth(level: Float): Float = sqrt(level.coerceIn(0f, 1f))

/**
 * The microphone's level as a row of bars that rise and fall with the voice
 * (Telegram 17757, #1922), the [VoiceBarSettings.LOOK_WAVE] look of the voice
 * panel and the compact bar. Every [WAVE_STEP_MS] the level heard now enters
 * at the end of the row and the older ones move back along it, so the row is
 * a short trace of what was just said. [active] off, the bars lie flat.
 * Under reduce motion they stand at a fixed height while [active], marking an
 * open microphone without moving.
 */
@Composable
internal fun VoiceWaveform(
    level: Float,
    active: Boolean,
    bars: Int,
    modifier: Modifier = Modifier,
    barWidth: Dp = 3.dp,
    gap: Dp = 2.dp,
) {
    val kb = LocalKbTheme.current
    val history = remember(bars) { FloatArray(bars) }
    // Bumped with each step so the canvas, which reads it, draws again.
    var step by remember { mutableIntStateOf(0) }
    val heard by rememberUpdatedState(level)
    val still = kb.reduceMotion
    LaunchedEffect(active, still, bars) {
        history.fill(0f)
        step++
        if (!active || still) return@LaunchedEffect
        while (true) {
            System.arraycopy(history, 1, history, 0, bars - 1)
            history[bars - 1] = voiceRingGrowth(heard)
            step++
            delay(WAVE_STEP_MS)
        }
    }
    val color = kb.accent
    Canvas(modifier.width(barWidth * bars + gap * (bars - 1).coerceAtLeast(0))) {
        // Read here, so each step draws the row again.
        if (step < 0) return@Canvas
        val w = barWidth.toPx()
        val g = gap.toPx()
        val h = size.height
        // The shortest bar is a dot, so a quiet moment still reads as a row.
        val least = w.coerceAtMost(h)
        for (i in 0 until bars) {
            val value = when {
                !active -> 0f
                still -> STILL_HEIGHT
                else -> history[i]
            }
            val barHeight = least + (h - least) * value
            drawRoundRect(
                color = color.copy(alpha = if (active) 1f else 0.4f),
                topLeft = Offset(i * (w + g), (h - barHeight) / 2f),
                size = Size(w, barHeight),
                cornerRadius = CornerRadius(w / 2f),
            )
        }
    }
}

/** How often the waveform moves along, in milliseconds. */
private const val WAVE_STEP_MS = 70L

/** The bars' height under reduce motion, as a share of the row's. */
private const val STILL_HEIGHT = 0.4f
