package com.wasimaster.wmkeyboard.ime.ui

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Check
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.CheckBox
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.CheckBoxOutlineBlank
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.OpenWith
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.RestartAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wasimaster.wmkeyboard.core.debug.DebugLog
import com.wasimaster.wmkeyboard.core.layout.LayoutAppearance
import com.wasimaster.wmkeyboard.core.layout.LayoutSpec
import com.wasimaster.wmkeyboard.core.settings.ScreenVariant
import com.wasimaster.wmkeyboard.core.settings.SettingsRepository
import com.wasimaster.wmkeyboard.core.settings.SidePadScaleRange
import com.wasimaster.wmkeyboard.core.settings.ToolbarHeightRange
import com.wasimaster.wmkeyboard.core.settings.sizePins
import com.wasimaster.wmkeyboard.core.theme.ThemeSpec
import com.wasimaster.wmkeyboard.core.theme.findThemeFamily
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.ime.KeyboardUiState
import com.wasimaster.wmkeyboard.ime.R
import com.wasimaster.wmkeyboard.ime.SizingAction
import kotlin.math.roundToInt

/**
 * The stored-space values the inline resize tool drives. "Stored space"
 * means the numbers as the settings hold them, before the screen variant's
 * `keyboardScale` is folded in — what a drag produces here is exactly what
 * Done hands the repository, with no lossy round trip through rendered sizes.
 *
 * [sidePadLeft] / [sidePadRight] are the two edge pads of issue #82, as
 * fractions of the window width (see `LayoutBehaviorSettings.sidePadLeftScale`);
 * no scale applies to them, so stored and rendered are the same number.
 */
@Immutable
internal data class ResizeValues(
    val keyHeightDp: Int,
    val numberRowHeightDp: Int,
    val bottomPaddingDp: Int,
    val sidePadLeft: Float = 0f,
    val sidePadRight: Float = 0f,
    /** The toolbar and strip at full width over the narrowed keys (`fullWidthBars`). */
    val fullWidthBars: Boolean = false,
    /**
     * The toolbar and strip's height (#1261), apart from the keys': the bar
     * handle drives it, the key handles never touch it. 44 is the setting's
     * own default, for the tests that build values without one.
     */
    val toolbarHeightDp: Int = 44,
)

/**
 * One open resize session, built by [KeyboardScreen] where the screen variant
 * and the raw settings are known. A bundle rather than parameters for the
 * usual reason: everything reaching the keyboard body has to squeeze past the
 * 64K method ceiling of KeyboardScreen's caller.
 *
 * [entry] is what the values were when the tool opened; Reset returns to it by
 * clearing [preview] back to null. [onCommit] gets the final values on Done
 * (null when nothing was dragged).
 *
 * [headroomDp] is how much taller than [entry] the keyboard can possibly get
 * in this session (every height at its ceiling, padding at its ceiling). The
 * docked frame reserves that much extra on entry — see [resizeHeadroom] — and
 * [reservedPx] latches the resulting frame height on the first layout, so the
 * keyboard grows and shrinks inside a frame that never moves. [entryPx] is the
 * keyboard's own height at that latch and [keyboardPx] its height now; the two
 * place the band the app stays laid out under ([windowBandPx]).
 */
@Immutable
internal class ResizeSession(
    val entry: ResizeValues,
    val keyboardScale: Float,
    val maxBottomPaddingDp: Int,
    val headroomDp: Int,
    val preview: MutableState<ResizeValues?>,
    val onCommit: (ResizeValues?) -> Unit,
    /**
     * Whether the bar handle is offered (#1261): not while the theme pins the
     * toolbar height for a screen shape with no override of its own, where a
     * dragged height would be stored and then shadowed by the theme's.
     */
    val toolbarResizable: Boolean = true,
    /** Bar rows the toolbar height applies to: two with the tools on a row of their own. */
    val barRows: Int = 1,
    /** Defaults (#1415): forgets the stored sizes, where Reset only drops this session's drags. */
    val onDefaults: () -> Unit = {},
) {
    val reservedPx: MutableIntState = mutableIntStateOf(0)
    val entryPx: MutableIntState = mutableIntStateOf(0)
    val keyboardPx: MutableIntState = mutableIntStateOf(0)
}

/**
 * Heights after a top-handle drag: [frac] is "how tall the scalable region is
 * now" over "how tall it was at drag start", applied to the drag-start values
 * so both heights keep their ratio and re-derive from one clean baseline every
 * frame (accumulating per-frame deltas drifts).
 */
internal fun resizeScaledHeights(start: ResizeValues, frac: Float): ResizeValues = start.copy(
    keyHeightDp = (start.keyHeightDp * frac).roundToInt()
        .coerceIn(SettingsRepository.KEY_HEIGHT_MIN_DP, SettingsRepository.KEY_HEIGHT_MAX_DP),
    numberRowHeightDp = (start.numberRowHeightDp * frac).roundToInt()
        .coerceIn(SettingsRepository.KEY_HEIGHT_MIN_DP, SettingsRepository.KEY_HEIGHT_MAX_DP),
)

/**
 * Padding after a move-button drag of [dyDp] (screen coordinates: positive =
 * finger moved down = keyboard sinks). The whole keyboard slides; its height
 * is untouched.
 */
internal fun resizePaddedBy(start: ResizeValues, dyDp: Int, maxPad: Int): ResizeValues =
    start.copy(bottomPaddingDp = (start.bottomPaddingDp - dyDp).coerceIn(0, maxPad))

/**
 * Values after a bottom-handle drag of [dyDp] (positive = down): the bottom
 * edge follows the finger and the top edge stays where it is, which is what a
 * handle on the bottom edge is expected to do. So the keys grow by what the
 * padding gives up, and vice versa.
 *
 * The travel is capped first by the padding bounds (the edge cannot sink below
 * the screen's floor or rise above the padding ceiling), then the heights are
 * scaled from [baseGridDp] — the rendered key grid at drag start — and clamp on
 * their own. The padding is finally set from the grid height the rounded,
 * clamped heights *actually* produce ([gridDp]) rather than from the raw
 * travel, so the top edge holds still to the dp even when a height pins.
 */
internal fun resizeBottomEdgeBy(
    start: ResizeValues,
    dyDp: Float,
    baseGridDp: Float,
    maxPad: Int,
    gridDp: (ResizeValues) -> Float,
): ResizeValues {
    if (baseGridDp <= 0f) return start
    val travel = dyDp.coerceIn(
        (start.bottomPaddingDp - maxPad).toFloat(),
        start.bottomPaddingDp.toFloat(),
    )
    val scaled = resizeScaledHeights(start, (baseGridDp + travel) / baseGridDp)
    val grown = gridDp(scaled) - baseGridDp
    return scaled.copy(
        bottomPaddingDp = (start.bottomPaddingDp - grown).roundToInt().coerceIn(0, maxPad),
    )
}

/**
 * Left pad after a left-handle drag of [dxFrac] (finger travel as a fraction
 * of the window width, positive = right = more pad). Clamped to the same
 * range the settings slider allows.
 */
internal fun resizeLeftPaddedBy(start: ResizeValues, dxFrac: Float): ResizeValues =
    start.copy(sidePadLeft = (start.sidePadLeft + dxFrac).coerceIn(SidePadScaleRange))

/** Right pad after a right-handle drag: finger moving right *shrinks* it. */
internal fun resizeRightPaddedBy(start: ResizeValues, dxFrac: Float): ResizeValues =
    start.copy(sidePadRight = (start.sidePadRight - dxFrac).coerceIn(SidePadScaleRange))

/**
 * The toolbar height after a bar-handle drag of [dyDp] (positive = down), for
 * a bar of [rows] rows that all take the height (#1261). The keyboard stands
 * on the bottom of the screen, so a taller bar lifts its top edge: the finger
 * moving up by [rows] times a dp grows each row by one, and the handle stays
 * under it.
 */
internal fun resizeToolbarBy(start: ResizeValues, dyDp: Float, rows: Int): ResizeValues =
    start.copy(
        toolbarHeightDp = (start.toolbarHeightDp - dyDp / rows.coerceAtLeast(1)).roundToInt()
            .coerceIn(ToolbarHeightRange.first, ToolbarHeightRange.last),
    )

/** The bar handle is pinned at one end of the toolbar height's range. */
internal fun resizeToolbarAtLimit(values: ResizeValues): Boolean =
    values.toolbarHeightDp <= ToolbarHeightRange.first || values.toolbarHeightDp >= ToolbarHeightRange.last

/** The top handle is pinned: the key height can go no further either way. */
internal fun resizeHeightAtLimit(values: ResizeValues): Boolean =
    values.keyHeightDp <= SettingsRepository.KEY_HEIGHT_MIN_DP ||
        values.keyHeightDp >= SettingsRepository.KEY_HEIGHT_MAX_DP

/** The move button is pinned against a padding bound. */
internal fun resizePadAtLimit(values: ResizeValues, maxPad: Int): Boolean =
    values.bottomPaddingDp <= 0 || values.bottomPaddingDp >= maxPad

/**
 * The bottom handle is pinned: it moves the padding and the heights together,
 * so either one at its bound stops it.
 */
internal fun resizeBottomEdgeAtLimit(values: ResizeValues, maxPad: Int): Boolean =
    resizeHeightAtLimit(values) || resizePadAtLimit(values, maxPad)

/** A side pad sits at one end of its slider range. */
internal fun resizeSidePadAtLimit(pad: Float): Boolean =
    pad <= SidePadScaleRange.start || pad >= SidePadScaleRange.endInclusive

/**
 * What Done sends the service. Fields that match [entry] go as null — "was
 * not changed, write nothing" — which is what keeps a padding-only session
 * from freezing the key height and losing the tablet defaults (see
 * `keyHeightUntouched` in the settings repository).
 */
internal fun resizeCommitAction(
    variant: ScreenVariant,
    entry: ResizeValues,
    result: ResizeValues?,
    /** [resizeSizeTheme]'s answer: where the sizes its layout holds are written. */
    themeId: String? = null,
    /** [resizeSizeLayout]'s answer, the same for a layout's own sizes. */
    layoutId: String? = null,
): SizingAction = if (result == null) {
    SizingAction.ResizeCancel
} else {
    SizingAction.ResizeCommit(
        variant = variant,
        keyHeightDp = result.keyHeightDp.takeIf { it != entry.keyHeightDp },
        numberRowHeightDp = result.numberRowHeightDp.takeIf { it != entry.numberRowHeightDp },
        bottomPaddingDp = result.bottomPaddingDp.takeIf { it != entry.bottomPaddingDp },
        sidePadLeftScale = result.sidePadLeft.takeIf { it != entry.sidePadLeft },
        sidePadRightScale = result.sidePadRight.takeIf { it != entry.sidePadRight },
        fullWidthBars = result.fullWidthBars.takeIf { it != entry.fullWidthBars },
        toolbarHeightDp = result.toolbarHeightDp.takeIf { it != entry.toolbarHeightDp },
        themeId = themeId,
        layoutId = layoutId,
    )
}

/**
 * The custom layout on the board when it has sizes of its own, or null. They
 * are laid over the theme's and the settings', so a size Done wrote anywhere
 * else sprang back to the layout's. Upright only, as [resizeSizeTheme].
 */
internal fun List<LayoutSpec>.resizeSizeLayout(variant: ScreenVariant, layoutId: String): LayoutSpec? =
    if (variant.isOverride) null else find { it.id == layoutId && it.appearance.sizePins().any }

/** [heldBy] for the sizes a layout holds. */
internal fun ResizeValues.heldBy(layout: LayoutAppearance?): ResizeValues = if (layout == null) this else copy(
    keyHeightDp = layout.keyHeightDp ?: keyHeightDp,
    sidePadLeft = layout.sidePadLeftScale ?: sidePadLeft,
    sidePadRight = layout.sidePadRightScale ?: sidePadRight,
)

/**
 * The custom theme whose own layout holds some of the tool's sizes on this
 * screen (#1690), or null. Only the upright board: a screen shape of its own
 * keeps its sizes in its own override, which beats the theme already. Only a
 * theme in the custom store, the one kind Done can write to.
 */
internal fun ThemeSpec?.resizeSizeTheme(variant: ScreenVariant, customThemes: List<ThemeSpec>): ThemeSpec? =
    this?.takeIf { spec ->
        !variant.isOverride && spec.sizePins().any && customThemes.findThemeFamily(spec.id) != null
    }

/**
 * [this] with the sizes [theme]'s layout holds in place of the stored ones,
 * so the tool opens on what the board shows and a first drag starts there
 * rather than jumping to settings the theme was covering (#1690).
 */
internal fun ResizeValues.heldBy(theme: ThemeSpec?): ResizeValues {
    if (theme == null) return this
    val pins = theme.sizePins()
    return copy(
        keyHeightDp = theme.keyHeightDp?.takeIf { pins.keyHeight } ?: keyHeightDp,
        numberRowHeightDp = theme.numberRowHeightDp?.takeIf { pins.numberRow } ?: numberRowHeightDp,
        sidePadLeft = (theme.sidePadLeftScale ?: theme.sidePadScale)?.takeIf { pins.sidePadLeft } ?: sidePadLeft,
        sidePadRight = (theme.sidePadRightScale ?: theme.sidePadScale)?.takeIf { pins.sidePadRight } ?: sidePadRight,
    )
}

/**
 * Per-gesture scratch, deliberately not snapshot state (the same trick as the
 * floating frame's FloatingGesture): the pointer handlers write it every
 * frame and nothing composes from it, so touching it invalidates nothing.
 * [baseScalablePx] / [baseGridDp] / [baseWidthPx] are measured once at drag
 * start — re-reading them per frame feeds the drag's own effect back into the
 * mapping and oscillates.
 */
private class ResizeGesture {
    var start: ResizeValues? = null
    var baseScalablePx = 0f
    var baseGridDp = 0f
    var baseWidthPx = 0
    var acc = Offset.Zero
}

/**
 * Sizes that the gesture handlers read but nothing composes from: the outline
 * Row's width (what a side drag's travel is a fraction of). Plain fields, for
 * the same reason as [ResizeGesture].
 */
private class ResizeFrameMetrics {
    var widthPx = 0
}

/**
 * Reserves the resize mode's headroom on the docked frame: a minimum height
 * latched on the session's first layout ([ResizeSession.reservedPx]), so the
 * frame — and with it the IME window — is settled once on entry and then holds
 * still while the keyboard grows and shrinks inside it.
 *
 * This is what makes a drag smooth. Without it every previewed dp re-laid
 * out the host app and moved the input view under the finger, and a drag
 * that moves its own origin every frame is a drag that fights itself.
 *
 * The reserved band is window, not keyboard: it is reported to the service
 * ([windowBandPx]), which keeps it out of the app's insets. Counted in them,
 * as it was, the app was squeezed into whatever the band left of the screen,
 * up to 80% of it gone, and its content jumped up by the
 * band on entry (issue #643).
 *
 * A measure-scope read of the latch: a change re-measures this node and
 * recomposes nothing.
 */
internal fun Modifier.resizeHeadroom(session: ResizeSession): Modifier = layout { measurable, constraints ->
    val reserved = session.reservedPx.intValue
    val minHeight = maxOf(constraints.minHeight, reserved).coerceAtMost(constraints.maxHeight)
    val placeable = measurable.measure(constraints.copy(minHeight = minHeight))
    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
}

/**
 * Latches the frame's reserved height from the keyboard's own height on the
 * session's first layout: the keyboard as it stood on entry plus every dp it
 * could still grow, capped at [maxPx] so a tall keyboard on a short screen
 * leaves the host app some room, and so the window can hold it at all (see
 * [rememberImeWindowMaxHeightPx]).
 */
internal fun ResizeSession.latchReserved(keyboardHeightPx: Int, headroomPx: Int, maxPx: Int) {
    keyboardPx.intValue = keyboardHeightPx
    if (reservedPx.intValue != 0) return
    entryPx.intValue = keyboardHeightPx
    reservedPx.intValue = (keyboardHeightPx + headroomPx)
        .coerceAtMost(maxPx)
        .coerceAtLeast(keyboardHeightPx)
}

/**
 * The tallest the keyboard's window can ever be: the display less the status
 * bar and any cutout across its top, which an input method's window never
 * covers.
 *
 * The resize mode's reserved frame has to fit under it with everything else
 * the window holds (#669). Capped only at 80% of the display, the frame plus
 * the key-preview band above it asked for 2310px of a window that can be
 * 2293px at most (CPH2481, measured): the window did not grow at all, and the
 * frame was drawn from the top of the keyboard's old window, its held band
 * filling where the keys had been and the keys below the screen's edge, only
 * the toolbar left showing over the navigation bar.
 */
@Composable
internal fun rememberImeWindowMaxHeightPx(): Int {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    return remember(context, configuration) { imeWindowMaxHeightPx(context) }
}

@SuppressLint("DiscouragedApi", "InternalInsetResource")
private fun imeWindowMaxHeightPx(context: Context): Int = runCatching {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val metrics = context.getSystemService(WindowManager::class.java).currentWindowMetrics
        val top = metrics.windowInsets.getInsetsIgnoringVisibility(
            android.view.WindowInsets.Type.statusBars() or android.view.WindowInsets.Type.displayCutout(),
        ).top
        metrics.bounds.height() - top
    } else {
        val resources = context.resources
        val id = resources.getIdentifier("status_bar_height", "dimen", "android")
        val statusBar = if (id == 0) 0 else resources.getDimensionPixelSize(id)
        resources.displayMetrics.heightPixels - statusBar
    }
}.getOrDefault(Int.MAX_VALUE)

/**
 * Holds the reserved frame to the window the system actually gives, whatever
 * [rememberImeWindowMaxHeightPx] predicted (#724).
 *
 * The prediction is the display less the status bar, and the #669 fix capped
 * the frame there. Some phones still let the window have less (seen on a
 * Galaxy S25 Ultra): the window then does not grow at all, the frame is drawn
 * from the top of the old window, and only the toolbar shows, on the
 * navigation bar, with the keys below the screen's edge. [StableMeasureFrame]
 * sees that as the keyboard measured taller than the window it was let have,
 * and the reserved band gives up exactly that much, down to the keyboard's own
 * height, so the keys are back on screen with whatever headroom fits.
 */
@Composable
internal fun ResizeWindowFit(session: ResizeSession) {
    val view = LocalView.current
    val frame = remember(view) {
        generateSequence(view.parent) { it.parent }.filterIsInstance<StableMeasureFrame>().firstOrNull()
    } ?: return
    LaunchedEffect(session, frame) {
        snapshotFlow { frame.overflowPx.intValue }.collect { session.fitWindow(it) }
    }
}

/** Takes [overflowPx] the window could not hold off the reserved band; see [ResizeWindowFit]. */
internal fun ResizeSession.fitWindow(overflowPx: Int) {
    val reserved = reservedPx.intValue
    if (overflowPx <= 0 || reserved == 0) return
    val fitted = (reserved - overflowPx).coerceAtLeast(keyboardPx.intValue)
    if (fitted == reserved) return
    DebugLog.i("window", "resize frame ${reserved}px over the window by ${overflowPx}px, held at ${fitted}px")
    reservedPx.intValue = fitted
}

/**
 * How much of the frame's top is window rather than keyboard: from the frame's
 * top edge down to where the keyboard's top stood on entry. The app stays laid
 * out down to that line for the whole session, so entering moves nothing under
 * it, and a keyboard dragged taller than it entered grows over the app, dimmed
 * behind [ResizeHeadroomScrim], rather than shoving the app up a frame at a
 * time. Past the reserved height (the screen-share cap) the frame grows with
 * the keyboard, and the line is still the entry top.
 */
internal fun ResizeSession.windowBandPx(): Int {
    val reserved = reservedPx.intValue
    if (reserved == 0) return 0
    return (maxOf(reserved, keyboardPx.intValue) - entryPx.intValue).coerceAtLeast(0)
}

/**
 * The dimmed, touch-eating band that fills the reserved headroom above the
 * keyboard, with the app showing through it. Drawn *under* the keyboard box
 * (which is opaque), so it only ever shows in the space the keyboard has not
 * grown into yet. The service keeps the whole window touchable in resize mode
 * so this band, and a top handle dragged up into it, get their touches.
 */
@Composable
internal fun BoxScope.ResizeHeadroomScrim() {
    Box(
        modifier = Modifier
            .matchParentSize()
            .background(ResizeScrimColor)
            .pointerInputSwallowAll(),
    )
}

private val ResizeScrimColor = Color.Black.copy(alpha = 0.45f)

/**
 * The inline resize mode, drawn over the keyboard box: the keyboard dims
 * behind a scrim that eats every touch, an accent outline hugs the keyboard's
 * rectangle, and five drags drive the geometry — the top handle scales the
 * key heights, the bottom handle moves the bottom edge with the top edge
 * pinned, the left and right handles set the edge pads (issue #82), and the
 * centre move button slides the whole keyboard up and down. Reset returns to
 * the values the tool opened with; Done persists and leaves. Handles turn the
 * mistake red when pinned at a limit.
 *
 * Everything previews through [ResizeSession.preview] and nothing touches the
 * DataStore until Done — see the session doc for why that ordering is the
 * whole design.
 */
@Composable
internal fun BoxScope.ResizeOverlay(
    session: ResizeSession,
    state: KeyboardUiState,
) {
    val kb = LocalKbTheme.current
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val current = session.preview.value ?: session.entry
    val arrangement = dockedWidthArrangement(
        state.settings,
        state.fieldAlignment ?: state.settings.keyboardAlignment,
        letterPads = true,
    )
    // What the height drags measure against: the key grid as it stands right
    // now. Captured into the gesture at drag start (not per frame) via
    // rememberUpdatedState so the pointerInput lambdas never go stale across
    // recompositions.
    val scalableDp = keyRowsHeight(state)
    val latestScalableDp = rememberUpdatedState(scalableDp)
    val latestValues = rememberUpdatedState(current)
    val latestState = rememberUpdatedState(state)
    val metrics = remember { ResizeFrameMetrics() }

    // The rendered key-grid height a set of stored values would produce: the
    // bottom handle derives its padding from this so the top edge holds
    // still to the dp (see resizeBottomEdgeBy).
    val gridDpFor: (ResizeValues) -> Float = { values ->
        val shown = latestState.value
        keyRowsHeight(
            shown.copy(
                settings = shown.settings.copy(
                    keyHeightDp = (values.keyHeightDp * session.keyboardScale).roundToInt(),
                    numberRowHeightDp =
                        (values.numberRowHeightDp * session.keyboardScale).roundToInt(),
                ),
            ),
        ).value
    }

    val maxPad = session.maxBottomPaddingDp
    val heightAtLimit = resizeHeightAtLimit(current)
    val padAtLimit = resizePadAtLimit(current, maxPad)
    val bottomAtLimit = resizeBottomEdgeAtLimit(current, maxPad)
    val leftAtLimit = resizeSidePadAtLimit(current.sidePadLeft)
    val rightAtLimit = resizeSidePadAtLimit(current.sidePadRight)
    val toolbarAtLimit = resizeToolbarAtLimit(current)
    val limitColor = errorLimitColor(kb)
    fun handleColor(atLimit: Boolean) = if (atLimit) limitColor else kb.accent

    // Scrim first: it spans toolbar, keys and padding alike, and it consumes
    // every gesture that no handle claimed — the resize mode must never type.
    Box(
        modifier = Modifier
            .matchParentSize()
            .background(ResizeScrimColor)
            .pointerInputSwallowAll(),
    )
    // The keyboard-hugging frame: after the same insets the keyboard Row
    // takes, what is left of the keyboard box is exactly the rectangle the
    // keys are laid out in — so the outline tracks every drag for free.
    Row(
        modifier = Modifier
            .matchParentSize()
            .onSizeChanged { metrics.widthPx = it.width }
            .windowInsetsPadding(navigationBarInsets())
            .padding(bottom = bottomPaddingDp(state.settings).dp),
    ) {
        if (arrangement.leftSlack > 0.001f) {
            Spacer(modifier = Modifier.weight(arrangement.leftSlack))
        }
        Box(
            modifier = Modifier
                .weight(arrangement.widthFraction)
                .fillMaxHeight(),
        ) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .border(2.dp, kb.accent, RoundedCornerShape(16.dp)),
            )
            // Top: scale the heights, bottom edge pinned by the padding.
            ResizeHandleBar(
                color = handleColor(heightAtLimit),
                description = stringResource(R.string.ime_resize_height_handle_desc),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .resizeDrag(
                        session = session,
                        latestValues = latestValues,
                        onStart = { g ->
                            g.baseScalablePx = with(density) { latestScalableDp.value.toPx() }
                        },
                    ) { g, start ->
                        val base = g.baseScalablePx
                        if (base <= 0f) return@resizeDrag null
                        val frac = (base - g.acc.y) / base
                        resizeScaledHeights(start, frac) to { v -> resizeHeightAtLimit(v) }
                    },
            )
            // Bottom: move the bottom edge, top edge pinned.
            ResizeHandleBar(
                color = handleColor(bottomAtLimit),
                description = stringResource(R.string.ime_resize_bottom_handle_desc),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .resizeDrag(
                        session = session,
                        latestValues = latestValues,
                        onStart = { g -> g.baseGridDp = latestScalableDp.value.value },
                    ) { g, start ->
                        val dyDp = with(density) { g.acc.y.toDp() }.value
                        val next = resizeBottomEdgeBy(start, dyDp, g.baseGridDp, maxPad, gridDpFor)
                        next to { v -> resizeBottomEdgeAtLimit(v, maxPad) }
                    },
            )
            // Left / right: the edge pads, as a share of the window width.
            ResizeHandleBar(
                color = handleColor(leftAtLimit),
                description = stringResource(R.string.ime_resize_left_handle_desc),
                vertical = true,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .resizeDrag(
                        session = session,
                        latestValues = latestValues,
                        onStart = { g -> g.baseWidthPx = metrics.widthPx },
                    ) { g, start ->
                        if (g.baseWidthPx <= 0) return@resizeDrag null
                        val next = resizeLeftPaddedBy(start, g.acc.x / g.baseWidthPx)
                        next to { v -> resizeSidePadAtLimit(v.sidePadLeft) }
                    },
            )
            ResizeHandleBar(
                color = handleColor(rightAtLimit),
                description = stringResource(R.string.ime_resize_right_handle_desc),
                vertical = true,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .resizeDrag(
                        session = session,
                        latestValues = latestValues,
                        onStart = { g -> g.baseWidthPx = metrics.widthPx },
                    ) { g, start ->
                        if (g.baseWidthPx <= 0) return@resizeDrag null
                        val next = resizeRightPaddedBy(start, g.acc.x / g.baseWidthPx)
                        next to { v -> resizeSidePadAtLimit(v.sidePadRight) }
                    },
            )
            // The toolbar's own height (#1261), on the bar itself, away from
            // the top handle's middle: up for a taller bar, down for a shorter
            // one, the keys untouched.
            if (session.toolbarResizable && state.settings.toolbarBehavior.enabled) {
                val rowDp = topBarHeight(state.settings)
                ResizeBarChip(
                    color = handleColor(toolbarAtLimit),
                    label = stringResource(R.string.ime_resize_toolbar_handle),
                    description = stringResource(R.string.ime_resize_toolbar_handle_desc),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 12.dp, top = ((rowDp - ResizeBarChipHeight) / 2).coerceAtLeast(0.dp))
                        .resizeDrag(session = session, latestValues = latestValues) { g, start ->
                            val dyDp = with(density) { g.acc.y.toDp() }.value
                            resizeToolbarBy(start, dyDp, session.barRows) to { v -> resizeToolbarAtLimit(v) }
                        },
                )
            }
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    ResizePill(
                        icon = Icons.Outlined.RestartAlt,
                        label = stringResource(R.string.ime_resize_reset),
                        onClick = {
                            haptic()
                            session.preview.value = null
                        },
                    )
                    // Centre: slide the whole keyboard, height untouched.
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(kb.popup)
                            .border(1.dp, handleColor(padAtLimit), CircleShape)
                            .resizeDrag(session = session, latestValues = latestValues) { g, start ->
                                val dyDp = with(density) { g.acc.y.toDp() }.value.roundToInt()
                                resizePaddedBy(start, dyDp, maxPad) to { v -> resizePadAtLimit(v, maxPad) }
                            },
                    ) {
                        Icon(
                            Icons.Outlined.OpenWith,
                            contentDescription = stringResource(R.string.ime_resize_move_desc),
                            tint = if (padAtLimit) limitColor else kb.popupText,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                    ResizePill(
                        icon = Icons.Outlined.Check,
                        label = stringResource(R.string.ime_resize_done),
                        onClick = {
                            haptic()
                            session.onCommit(session.preview.value)
                        },
                    )
                }
                // Two taps, the first only arming it: unlike Reset it throws
                // away sizes that were stored before this session (#1415).
                var defaultsArmed by remember { mutableStateOf(false) }
                ResizePill(
                    icon = Icons.Outlined.RestartAlt,
                    label = stringResource(
                        if (defaultsArmed) R.string.ime_resize_defaults_confirm else R.string.ime_resize_defaults,
                    ),
                    onClick = {
                        haptic()
                        if (defaultsArmed) session.onDefaults() else defaultsArmed = true
                    },
                )
                // Only once the keys are narrower than the window: at full width
                // the bars already span it and the chip would change nothing. It
                // previews like the drags, and only Done stores it.
                if (arrangement.widthFraction < 0.999f) {
                    ResizePill(
                        icon = if (current.fullWidthBars) Icons.Outlined.CheckBox else Icons.Outlined.CheckBoxOutlineBlank,
                        label = stringResource(R.string.ime_resize_full_width_bars),
                        onClick = {
                            haptic()
                            val now = session.preview.value ?: session.entry
                            session.preview.value = now.copy(fullWidthBars = !now.fullWidthBars)
                        },
                    )
                }
            }
        }
        if (arrangement.rightSlack > 0.001f) {
            Spacer(modifier = Modifier.weight(arrangement.rightSlack))
        }
    }
}

/**
 * One handle's drag: snapshots the values and whatever [onStart] measures at
 * the first touch, accumulates the finger's travel, and asks [map] for the
 * next values plus the limit predicate that decides the haptic tick. [map]
 * returns null when the drag cannot be mapped yet (a base size of zero).
 *
 * Deltas, not positions: the outline re-lays out under the finger every
 * frame, and Compose already expresses each change relative to the handle's
 * *current* place, so a moving handle costs nothing here.
 */
@Composable
private fun Modifier.resizeDrag(
    session: ResizeSession,
    latestValues: State<ResizeValues>,
    onStart: (ResizeGesture) -> Unit = {},
    map: (ResizeGesture, ResizeValues) -> Pair<ResizeValues, (ResizeValues) -> Boolean>?,
): Modifier {
    val gesture = remember { ResizeGesture() }
    val haptic = LocalHapticFeedback.current
    return pointerInput(session) {
        detectDragGestures(
            onDragStart = {
                gesture.start = latestValues.value
                gesture.acc = Offset.Zero
                onStart(gesture)
            },
            onDragEnd = { gesture.start = null },
            onDragCancel = { gesture.start = null },
        ) { change, dragAmount ->
            change.consume()
            val start = gesture.start ?: return@detectDragGestures
            gesture.acc += dragAmount
            val (next, atLimit) = map(gesture, start) ?: return@detectDragGestures
            publishPreview(session, next, haptic, atLimit)
        }
    }
}

/**
 * Pushes [next] into the live preview if it moved, with one haptic tick the
 * moment a drag first pins against its limit (and none while it stays there).
 */
private inline fun publishPreview(
    session: ResizeSession,
    next: ResizeValues,
    haptic: () -> Unit,
    atLimit: (ResizeValues) -> Boolean,
) {
    val previous = session.preview.value ?: session.entry
    if (next == previous) return
    if (atLimit(next) && !atLimit(previous)) haptic()
    session.preview.value = next
}

/**
 * A drag handle: a short pill drawn on the outline's edge, wrapped in a much
 * larger invisible hit target so a thumb finds it without looking. [vertical]
 * turns it on its side for the left and right edges.
 */
@Composable
private fun ResizeHandleBar(
    color: Color,
    description: String,
    modifier: Modifier = Modifier,
    vertical: Boolean = false,
) {
    val hitLong = 96.dp
    val hitShort = 32.dp
    val barLong = 52.dp
    val barShort = 5.dp
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .width(if (vertical) hitShort else hitLong)
            .height(if (vertical) hitLong else hitShort)
            .semantics { contentDescription = description },
    ) {
        Box(
            modifier = Modifier
                .width(if (vertical) barShort else barLong)
                .height(if (vertical) barLong else barShort)
                .clip(RoundedCornerShape(2.5.dp))
                .background(color),
        )
    }
}

/**
 * The toolbar's handle (#1261): a short grip and the word for what it sizes,
 * in the popup styling, since a bare bar on the toolbar would read as a
 * second top handle.
 */
@Composable
private fun ResizeBarChip(
    color: Color,
    label: String,
    description: String,
    modifier: Modifier = Modifier,
) {
    val kb = LocalKbTheme.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .height(ResizeBarChipHeight)
            .clip(RoundedCornerShape(14.dp))
            .background(kb.popup)
            .border(1.dp, color, RoundedCornerShape(14.dp))
            .semantics { contentDescription = description }
            .padding(horizontal = 10.dp),
    ) {
        Box(
            modifier = Modifier
                .width(4.dp)
                .height(16.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(color),
        )
        Text(
            label,
            color = kb.popupText,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

private val ResizeBarChipHeight = 28.dp

/** Reset / Done: the tool's two buttons, in the keyboard's popup styling. */
@Composable
private fun ResizePill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    val kb = LocalKbTheme.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(kb.popup)
            .border(1.dp, kb.accent.copy(alpha = 0.5f), RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
    ) {
        Icon(icon, contentDescription = null, tint = kb.popupText, modifier = Modifier.size(16.dp))
        Text(
            label,
            color = kb.popupText,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

/**
 * Mistake red for a handle pinned at its limit. Same pair as the typing
 * test's error colour: lighter on dark boards so it stays legible.
 */
private fun errorLimitColor(kb: KbTheme): Color =
    if (kb.dark) Color(0xFFEF7070) else Color(0xFFD64545)

/** Consumes every pointer event outright: the scrim types nothing, ever. */
private fun Modifier.pointerInputSwallowAll(): Modifier =
    pointerInput(Unit) {
        awaitEachGesture {
            do {
                val event = awaitPointerEvent()
                event.changes.forEach { it.consume() }
            } while (event.changes.any { it.pressed })
        }
    }
