package com.wasimaster.wmkeyboard.ime.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import com.wasimaster.wmkeyboard.core.settings.TwoThumbWordEnd
import com.wasimaster.wmkeyboard.ime.KeyboardUiState
import kotlinx.coroutines.flow.collectLatest

/** How tall the all-thumbs-up band is, along the strip's bottom edge. */
private val AllUpBandHeight = 2.dp

/**
 * The two-thumb all-thumbs-up pause, made visible (#747): a band along the
 * bottom of the strip that shrinks from both ends towards the middle over the
 * pause, and is gone when the word is typed or a thumb lands. Drawn over the
 * strip rather than as a row of its own, so it moves nothing. The pause and
 * the shrinking are read in the draw phase alone, so they recompose nothing
 * either: thumbs that tap in turn start and end a pause on every letter. Under
 * reduced motion it stays whole for the length of the pause.
 */
@Composable
internal fun Modifier.allUpBand(state: KeyboardUiState): Modifier {
    val gesture = state.settings.gesture
    // Where the service starts no pause to show, nothing waits for one.
    if (!gesture.twoThumbGlide || !gesture.twoThumbPauseBand || gesture.twoThumbWordEnd != TwoThumbWordEnd.ALL_UP) {
        return this
    }
    val countdown = rememberLiveAllUpCountdown(state)
    val reduceMotion = state.settings.reduceMotion
    val color = LocalKbTheme.current.accent
    val left = remember { Animatable(1f) }
    LaunchedEffect(countdown, reduceMotion) {
        snapshotFlow { countdown.value }.collectLatest { now ->
            // Whole again as the band goes too, so that the next one starts whole.
            left.snapTo(1f)
            if (now != null && !reduceMotion) left.animateTo(0f, tween(now.durationMs.toInt(), easing = LinearEasing))
        }
    }
    return drawWithContent {
        drawContent()
        if (countdown.value != null) {
            val height = AllUpBandHeight.toPx()
            val width = size.width * left.value
            drawRect(color, topLeft = Offset((size.width - width) / 2f, size.height - height), size = Size(width, height))
        }
    }
}
