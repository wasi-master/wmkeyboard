package com.wasimaster.wmkeyboard.ime.ui

import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.ime.R
import com.wasimaster.wmkeyboard.ime.SpacebarCorrectionReadout

/**
 * The word a space will put in for the one being typed, or null when the
 * spacebar keeps its label. Subscribes only its caller, and only to the
 * answer. While nothing is shown, which is always with the setting off, the
 * live state is not read at all.
 */
@Composable
internal fun spacebarCorrection(): String? {
    val live = LocalLiveUiState.current
    // A board drawn as a picture inside the keyboard types nothing.
    if (live == null || LocalKeyboardPreviewHost.current) return null
    return remember(live) {
        derivedStateOf {
            // Checked against the live state, so a word that has moved on
            // is never drawn over, whichever of the two changes first.
            SpacebarCorrectionReadout.shown.value?.takeIf { it.context.matches(live.value) }?.text
        }
    }.value
}

/** What a screen reader adds to the spacebar's name while it shows a correction, or an empty string. */
@Composable
internal fun spokenSpacebarCorrection(): String =
    spacebarCorrection()?.let { stringResource(R.string.ime_key_space_correction, it) }.orEmpty()

/**
 * [word] in the place of the spacebar's label, at the keys' full text colour
 * rather than the label's faded one. Long words shrink first and are cut only
 * on the narrowest spacebars. The cut follows the word's own direction. There
 * is no animation, so reduced motion has nothing to turn off.
 */
@Composable
internal fun SpacebarCorrectionLabel(word: String, contentColor: Color, fontScale: Float) {
    BasicText(
        text = word,
        style = LocalTextStyle.current.copy(
            color = contentColor,
            fontSize = (14 * fontScale).sp,
            fontWeight = FontWeight.Medium,
            // Relative, so the line shrinks with the word.
            lineHeight = 1.2.em,
            textAlign = TextAlign.Center,
            textDirection = TextDirection.Content,
        ),
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
        autoSize = TextAutoSize.StepBased(
            minFontSize = (9 * fontScale).sp,
            maxFontSize = (14 * fontScale).sp,
            stepSize = 0.5.sp,
        ),
    )
}
