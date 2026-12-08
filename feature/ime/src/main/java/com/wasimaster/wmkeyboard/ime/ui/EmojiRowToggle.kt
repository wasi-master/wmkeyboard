package com.wasimaster.wmkeyboard.ime.ui

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.EmojiEmotions
import com.wasimaster.wmkeyboard.core.settings.EmojiBarMode
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.ime.KeyboardUiState
import com.wasimaster.wmkeyboard.ime.PanelMode
import com.wasimaster.wmkeyboard.ime.R

/**
 * The emoji row on its own row, shown and hidden from a button on the strip
 * (#1772), as the tools' own row is from the strip's arrow.
 *
 * Whether it is out is snapshot state in one place rather than composable
 * state beside the strip: the strip's button flips it, the row stack draws
 * by it, the panels size themselves by it, and the service's hardware hints
 * read it outside any composition. There is one keyboard per process, so
 * one flag, and the row stays as the user left it across the keyboard
 * hiding and coming back.
 */
internal object EmojiRowToggle {
    var open by mutableStateOf(false)
}

/** The emoji row is its own row behind the strip's button. */
internal fun emojiRowToggled(settings: KeyboardSettings): Boolean =
    settings.emojiBarMode == EmojiBarMode.ALWAYS && settings.emoji.rowToggle

/**
 * Whether the emoji row is part of the keyboard's height: always for Own row,
 * and behind the button only while it is out. What the panels that hide the
 * row make up for, so opening one never resizes the keyboard.
 */
internal fun emojiRowHeld(settings: KeyboardSettings): Boolean =
    settings.emojiBarMode == EmojiBarMode.ALWAYS && (!settings.emoji.rowToggle || EmojiRowToggle.open)

/** The strip offers the button wherever the row itself could be drawn. */
internal fun emojiRowToggleShown(state: KeyboardUiState): Boolean =
    emojiRowToggled(state.settings) && state.panel != PanelMode.EMOJI && !barFullBleed(state)

/** The strip's button: the emoji face, in the accent colour while the row is out. */
@Composable
internal fun EmojiRowToggleButton(feedback: () -> Unit) {
    val open = EmojiRowToggle.open
    val desc = stringResource(if (open) R.string.ime_emoji_row_close_desc else R.string.ime_emoji_row_show_desc)
    IconHint(desc) {
        IconButton(
            onClick = {
                feedback()
                EmojiRowToggle.open = !open
            },
            modifier = Modifier.size(36.dp),
        ) {
            Icon(
                Icons.Outlined.EmojiEmotions,
                contentDescription = desc,
                tint = if (open) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** The tools row's beat (KeyboardScreen's ToolbarMotionMs), so both rows move alike. */
private const val EmojiRowMotionMs = 140

/**
 * The row in the bar stack while it sits behind the button. It grows and
 * shrinks over the tools row's beat, and holds its band while it is out (see
 * [RevealingBarRow]), so the button resizes the window neither way. A
 * function of its own to keep the stack's lambda clear of ART's method limits.
 */
@Composable
internal fun ColumnScope.ToggledEmojiRow(state: KeyboardUiState, visible: Boolean, row: @Composable () -> Unit) {
    val motion = !state.settings.reduceMotion
    RevealingBarRow(
        visible = visible,
        reserveWhenOutPx = with(LocalDensity.current) { EmojiBarHeight.roundToPx() },
        enter = if (motion) {
            expandVertically(tween(EmojiRowMotionMs)) + fadeIn(tween(EmojiRowMotionMs))
        } else {
            EnterTransition.None
        },
        exit = if (motion) {
            shrinkVertically(tween(EmojiRowMotionMs)) + fadeOut(tween(EmojiRowMotionMs))
        } else {
            ExitTransition.None
        },
        content = row,
    )
}
