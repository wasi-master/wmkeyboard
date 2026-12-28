package com.wasimaster.wmkeyboard.ime.floating

import android.view.MotionEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.wasimaster.wmkeyboard.core.icons.SymbolIcons
import com.wasimaster.wmkeyboard.core.icons.symbols.automirrored.outlined.Redo
import com.wasimaster.wmkeyboard.core.icons.symbols.automirrored.outlined.Undo
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.ArrowOutward
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Brush
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Close
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.DeleteSweep
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Draw
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Highlight
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.SaveAlt
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Screenshot
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Share
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.TouchApp
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Tune
import com.wasimaster.wmkeyboard.core.media.gallery.edit.BrushKind
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.ime.R
import com.wasimaster.wmkeyboard.ime.gallery.EditorUi
import com.wasimaster.wmkeyboard.ime.ui.KeyboardThemeProvider
import com.wasimaster.wmkeyboard.ime.ui.gallery.ColorRow
import com.wasimaster.wmkeyboard.ime.ui.gallery.GallerySlider
import com.wasimaster.wmkeyboard.common.R as CommonR

/** What the bar over a drawing on the screen shows; written by [ScreenDrawingOverlay]. */
internal class ScreenDrawingState {
    var settings by mutableStateOf(KeyboardSettings())
    var drawing by mutableStateOf(ScreenDrawing())
    var brush by mutableStateOf(BrushKind.PEN)
    var choices by mutableStateOf<Map<BrushKind, BrushChoice>>(emptyMap())

    /** The pen is in hand and touches draw; put down, they are the app's. */
    var penUp by mutableStateOf(true)

    /** The colours, the width and what to do with the drawing are open. */
    var more by mutableStateOf(false)

    /** The bar asks whether the drawing may go. */
    var asking by mutableStateOf(false)

    var canScreenshot by mutableStateOf(false)

    val choice: BrushChoice get() = choices[brush] ?: BrushChoice.defaultOf(brush)

    /** An empty canvas with the pen in hand. */
    fun reset() {
        drawing = ScreenDrawing()
        penUp = true
        more = false
        asking = false
    }
}

/** What the bar can ask for. */
internal interface ScreenDrawingActions {
    fun move(event: MotionEvent): Boolean
    fun pick(brush: BrushKind)

    /** The brush in hand gets a new colour or width; [done] once the finger is off the slider. */
    fun choose(choice: BrushChoice, done: Boolean)
    fun undo()
    fun redo()
    fun clear()
    fun more()
    fun pen(up: Boolean)
    fun save()
    fun share()
    fun screenshot()
    fun askToClose()

    /** The answer to whether to close and lose the drawing. */
    fun answer(close: Boolean)
}

/**
 * The bar over a drawing on the screen. With the pen in hand it holds the
 * brushes, and with the pen down it is only the way back to them and out.
 */
@Composable
internal fun ScreenDrawingBar(state: ScreenDrawingState, actions: ScreenDrawingActions) {
    KeyboardThemeProvider(state.settings) {
        val colors = MaterialTheme.colorScheme
        val shape = RoundedCornerShape(20.dp)
        val title = stringResource(R.string.ime_screen_drawing_label)
        Column(
            Modifier
                .padding(DRAWING_BAR_SHADOW_DP.dp)
                .shadow(6.dp, shape)
                .clip(shape)
                .background(colors.surface.copy(alpha = 1f))
                .border(1.dp, colors.outlineVariant, shape)
                .padding(4.dp)
                .semantics { paneTitle = title },
        ) {
            val inner = if (state.penUp || state.asking) Modifier.width(BAR_WIDTH) else Modifier.width(PILL_WIDTH)
            BarTop(state, actions, inner)
            when {
                state.asking -> CloseQuestion(actions, inner)
                state.penUp -> {
                    BrushRow(state, actions, inner)
                    if (state.more) MoreRows(state, actions, inner)
                }
            }
        }
    }
}

/** Pen down or up at the start, the cross at the end, and between them the strip the bar moves by. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun BarTop(state: ScreenDrawingState, actions: ScreenDrawingActions, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val handle = stringResource(R.string.ime_screen_drawing_move_desc)
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (state.penUp) {
            BarButton(Icons.Outlined.TouchApp, stringResource(R.string.ime_screen_drawing_use_app_desc)) { actions.pen(false) }
        } else {
            BarButton(Icons.Outlined.Draw, stringResource(R.string.ime_screen_drawing_draw_desc)) { actions.pen(true) }
        }
        Box(
            Modifier
                .weight(1f)
                .height(BUTTON)
                .semantics { contentDescription = handle }
                .pointerInteropFilter(onTouchEvent = actions::move),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .size(32.dp, 4.dp)
                    .clip(CircleShape)
                    .background(colors.onSurfaceVariant.copy(alpha = 0.5f)),
            )
        }
        BarButton(Icons.Outlined.Close, stringResource(CommonR.string.common_close)) { actions.askToClose() }
    }
}

@Composable
private fun BrushRow(state: ScreenDrawingState, actions: ScreenDrawingActions, modifier: Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        BrushChoice.BRUSHES.forEach { brush ->
            BarButton(
                icon = when (brush) {
                    BrushKind.MARKER -> Icons.Outlined.Highlight
                    BrushKind.ARROW -> Icons.Outlined.ArrowOutward
                    BrushKind.ERASER -> SymbolIcons.InkEraser
                    else -> Icons.Outlined.Brush
                },
                description = stringResource(
                    when (brush) {
                        BrushKind.MARKER -> R.string.ime_gallery_brush_marker
                        BrushKind.ARROW -> R.string.ime_gallery_brush_arrow
                        BrushKind.ERASER -> R.string.ime_gallery_brush_eraser
                        else -> R.string.ime_gallery_brush_pen
                    },
                ),
                active = brush == state.brush,
            ) { actions.pick(brush) }
        }
        BarButton(
            Icons.AutoMirrored.Outlined.Undo,
            stringResource(CommonR.string.common_undo),
            enabled = state.drawing.canUndo,
        ) { actions.undo() }
        BarButton(
            Icons.AutoMirrored.Outlined.Redo,
            stringResource(R.string.ime_screen_drawing_redo_desc),
            enabled = state.drawing.canRedo,
        ) { actions.redo() }
        BarButton(
            Icons.Outlined.Tune,
            stringResource(R.string.ime_screen_drawing_more_desc),
            active = state.more,
        ) { actions.more() }
    }
}

/** The brush's colour and width, and what to do with the drawing. */
@Composable
private fun MoreRows(state: ScreenDrawingState, actions: ScreenDrawingActions, modifier: Modifier) {
    val choice = state.choice
    if (state.brush != BrushKind.ERASER) {
        ColorRow(EditorUi.PALETTE, choice.color, modifier.padding(top = 4.dp).height(34.dp)) {
            actions.choose(choice.copy(color = it), done = true)
        }
    }
    // The slider holds the value it was made with, and each brush has its own.
    key(state.brush) {
        GallerySlider(
            value = choice.size,
            range = BrushChoice.MIN_SIZE..BrushChoice.MAX_SIZE,
            modifier = modifier.padding(horizontal = 16.dp),
            description = stringResource(R.string.ime_gallery_brush_size),
            reset = BrushChoice.defaultOf(state.brush).size,
            onChange = { actions.choose(state.choice.copy(size = it), done = false) },
            onDone = { actions.choose(state.choice.copy(size = it), done = true) },
        )
    }
    Row(modifier, horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
        val ink = state.drawing.hasInk
        BarButton(Icons.Outlined.DeleteSweep, stringResource(CommonR.string.common_clear), enabled = ink) { actions.clear() }
        BarButton(Icons.Outlined.SaveAlt, stringResource(R.string.ime_screen_drawing_save_desc), enabled = ink) { actions.save() }
        BarButton(Icons.Outlined.Share, stringResource(CommonR.string.common_share), enabled = ink) { actions.share() }
        if (state.canScreenshot) {
            BarButton(Icons.Outlined.Screenshot, stringResource(R.string.ime_screen_drawing_screenshot_desc)) { actions.screenshot() }
        }
    }
}

/** Closing is the one thing Undo cannot take back, so a drawing is asked about. */
@Composable
private fun CloseQuestion(actions: ScreenDrawingActions, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    Column(modifier.padding(horizontal = 8.dp)) {
        Text(
            stringResource(R.string.ime_screen_drawing_close_question),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurface,
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = { actions.answer(close = false) }) { Text(stringResource(CommonR.string.common_cancel)) }
            TextButton(onClick = { actions.answer(close = true) }) { Text(stringResource(R.string.ime_screen_drawing_discard_action)) }
        }
    }
}

@Composable
private fun BarButton(
    icon: ImageVector,
    description: String,
    enabled: Boolean = true,
    active: Boolean = false,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .size(BUTTON)
            .clip(CircleShape)
            .background(if (active) colors.primaryContainer else Color.Transparent)
            .semantics { if (active) selected = true },
    ) {
        Icon(
            icon,
            contentDescription = description,
            // The button's own colour carries its switched-off look.
            tint = when {
                active -> colors.onPrimaryContainer
                enabled -> colors.onSurface
                else -> LocalContentColor.current
            },
            modifier = Modifier.size(22.dp),
        )
    }
}

/** Room round the bar for its shadow, which may lie over the system bars where the bar itself may not. */
internal const val DRAWING_BAR_SHADOW_DP = 8

/** Seven to a row, on a phone 360dp wide with the shadow on both sides. */
private val BUTTON = 44.dp
private val BAR_WIDTH = 316.dp
private val PILL_WIDTH = 144.dp
