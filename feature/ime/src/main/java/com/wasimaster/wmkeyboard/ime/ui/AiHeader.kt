package com.wasimaster.wmkeyboard.ime.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.sp
import com.wasimaster.wmkeyboard.core.icons.IconSlots
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Refresh
import com.wasimaster.wmkeyboard.core.settings.ToolbarTool
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.ime.AiChatAction
import com.wasimaster.wmkeyboard.ime.KeyboardUiState
import com.wasimaster.wmkeyboard.ime.R
import com.wasimaster.wmkeyboard.ime.ui.kit.LocalPanelHeader
import com.wasimaster.wmkeyboard.ime.ui.kit.PanelHeaderGap
import com.wasimaster.wmkeyboard.ime.ui.kit.PanelMetrics
import com.wasimaster.wmkeyboard.common.R as CommonR

/**
 * The AI header after the back button: the mode switch, or the tool's name
 * where there is no chat, then the chat's controls or a result's, then
 * settings. Settings, and Retry beside it, take their room before the rest,
 * which [aiHeaderSplit] shares out. The ACTIONS region's slots are the
 * switch's, then from [base] the chat's or the result's, then settings' own,
 * [own] after that.
 */
@Composable
internal fun RowScope.AiHeader(
    state: KeyboardUiState,
    focusedAction: Int?,
    base: Int,
    own: Int,
    ready: Boolean,
    onChat: (AiChatAction) -> Unit,
    onReplace: () -> Unit,
    onInsert: () -> Unit,
    onRetry: () -> Unit,
    onSettings: () -> Unit,
) {
    val header = LocalPanelHeader.current
    val modes = state.aiChat.available
    val chat = state.aiChatShown
    val focused = focusedAction?.minus(base)
    Layout(
        contents = listOf<@Composable () -> Unit>(
            { if (modes) AiModeSwitch(state.aiChat.open, focusedAction, onChat) else AiHeaderTitle() },
            {
                if (chat) AiChatHeaderActions(state, focusedAction, base, onChat)
                else if (ready) AiResultChips(focused, onReplace, onInsert)
            },
            { AiHeaderEnd(ready, focused, own, onRetry, onSettings) },
        ),
        modifier = Modifier.weight(1f).padding(start = if (modes) header.lead else PanelMetrics.TitleInset),
    ) { (firsts, others, ends), constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val end = ends.first().measure(loose)
        val other = others.firstOrNull()
        val gap = header.aiChipGap.roundToPx()
        val endGap = if (chat) header.crowdedGap.roundToPx() else gap
        val room = constraints.maxWidth - end.width - endGap - if (other == null) 0 else gap
        val first = firsts.first()
        val (firstWidth, otherWidth) = aiHeaderSplit(
            room = room.coerceAtLeast(0),
            first = if (modes) aiChips(first, gap, alwaysShrinks = true) else aiTitle(first),
            result = other?.takeIf { !chat }?.let { aiChips(it, gap, alwaysShrinks = false) },
            others = if (chat) header.aiChatControls.roundToPx() else 0,
            floor = PanelMetrics.TabMinWidth.roundToPx(),
        )
        val firstPlaced = first.measure(loose.copy(minWidth = firstWidth, maxWidth = firstWidth))
        val otherPlaced = other?.measure(loose.copy(minWidth = otherWidth, maxWidth = otherWidth))
        val height = maxOf(end.height, firstPlaced.height, otherPlaced?.height ?: 0)
        layout(constraints.maxWidth, height) {
            firstPlaced.placeRelative(0, (height - firstPlaced.height) / 2)
            val endX = constraints.maxWidth - end.width
            otherPlaced?.placeRelative(endX - endGap - otherPlaced.width, (height - otherPlaced.height) / 2)
            end.placeRelative(endX, (height - end.height) / 2)
        }
    }
}

/** The pair of chips [pair] lays out ([AiChipsPolicy]), from its intrinsic widths. */
private fun Density.aiChips(pair: IntrinsicMeasurable, gap: Int, alwaysShrinks: Boolean): AiChips {
    val cut = AiChipCut.roundToPx()
    return AiChips(
        full = pair.maxIntrinsicWidth(Constraints.Infinity),
        least = pair.minIntrinsicWidth(Constraints.Infinity),
        edge = gap + cut,
        cut = cut,
        alwaysShrinks = alwaysShrinks,
    )
}

/** The tool's name, which is cut short like any text: no chip to show part of. */
private fun Density.aiTitle(title: IntrinsicMeasurable): AiChips {
    val full = title.maxIntrinsicWidth(Constraints.Infinity)
    return AiChips(full, minOf(full, PanelMetrics.TabMinWidth.roundToPx()), edge = 0, cut = 0, alwaysShrinks = true)
}

/**
 * Lays out a pair of chips in the view it is given, its minimum width: a
 * scrolling row hands its own on as that. The narrowest it asks to be shows
 * chip [whole], or the wider where that is null. [shown] is kept in view by
 * moving the row under the view's edge, for a pair that doesn't scroll.
 */
private class AiChipsPolicy(
    private val gap: Dp,
    private val whole: Int? = null,
    private val shown: Int? = null,
) : MeasurePolicy {

    override fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints): MeasureResult {
        val view = constraints.minWidth
        val gapPx = gap.roundToPx()
        val most = chips(measurables).chipMax(view).let { if (shown == null) it else minOf(it, view) }
        val (a, b) = measurables.map { it.measure(Constraints(maxWidth = most, maxHeight = constraints.maxHeight)) }
        val content = a.width + gapPx + b.width
        val width = constraints.constrainWidth(content)
        val shift = if (shown == 1) (content - width).coerceAtLeast(0) else 0
        return layout(width, constraints.constrainHeight(maxOf(a.height, b.height))) {
            a.placeRelative(-shift, 0)
            b.placeRelative(a.width + gapPx - shift, 0)
        }
    }

    override fun IntrinsicMeasureScope.minIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int =
        chips(measurables).least

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int =
        chips(measurables).full

    private fun Density.chips(pair: List<IntrinsicMeasurable>): AiChips {
        val widths = pair.map { it.maxIntrinsicWidth(Constraints.Infinity) }
        val edge = gap.roundToPx() + AiChipCut.roundToPx()
        return AiChips(
            full = widths.sum() + gap.roundToPx(),
            least = (whole?.let { widths[it] } ?: widths.max()) + edge,
            edge = edge,
            cut = AiChipCut.roundToPx(),
            alwaysShrinks = whole != null,
        )
    }
}

/**
 * The mode switch, slots 0 and 1 of the ACTIONS region. Short of room, the
 * mode in use is whole and the other cut off beside it, where a tap still
 * picks it. It doesn't scroll, so the mode in use can't be swiped out of
 * sight; only the hardware ring brings the other one in, while it is on it.
 */
@Composable
private fun AiModeSwitch(chat: Boolean, focusedAction: Int?, onChat: (AiChatAction) -> Unit) {
    val gap = LocalPanelHeader.current.aiChipGap
    val selected = if (chat) 1 else 0
    val shown = focusedAction?.takeIf { it in 0..1 } ?: selected
    Layout(
        content = {
            ToolPanelChip(
                stringResource(R.string.ime_ai_mode_actions),
                selected = !chat,
                modifier = Modifier.focusRing(focusedAction == 0),
            ) { onChat(AiChatAction.SetMode(chat = false)) }
            ToolPanelChip(
                stringResource(R.string.ime_ai_mode_chat),
                selected = chat,
                modifier = Modifier.focusRing(focusedAction == 1),
            ) { onChat(AiChatAction.SetMode(chat = true)) }
        },
        modifier = Modifier.clipToBounds(),
        measurePolicy = remember(gap, selected, shown) { AiChipsPolicy(gap, whole = selected, shown = shown) },
    )
}

/** The tool's name, as [FullBleedTool] draws one, where there is no mode switch. */
@Composable
private fun AiHeaderTitle() {
    Text(
        stringResource(R.string.ime_tool_ai),
        color = LocalKbTheme.current.secondaryText,
        fontSize = 13.sp,
        fontWeight = FontWeight.Medium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = rememberPanelTitleMorph(),
    )
}

/** Replace and Insert, which scroll sideways when short of room, and to the one the hardware ring is on. */
@Composable
private fun AiResultChips(focused: Int?, onReplace: () -> Unit, onInsert: () -> Unit) {
    val gap = LocalPanelHeader.current.aiChipGap
    val gapPx = with(LocalDensity.current) { gap.roundToPx() }
    val scroll = rememberScrollState()
    // Replace's width, which is where Insert starts in either direction of writing.
    var replace by remember { mutableIntStateOf(0) }
    LaunchedEffect(focused, replace, gapPx, scroll.maxValue) {
        val max = scroll.maxValue
        // Neither is known until the row is measured. At once, so reduce motion has nothing to skip.
        if (focused != null && focused in 0..1 && replace > 0 && max != Int.MAX_VALUE) {
            scroll.scrollTo(aiChipScroll(focused, replace + gapPx, max))
        }
    }
    Layout(
        content = {
            ToolPanelChip(
                stringResource(R.string.ime_ai_replace),
                selected = true,
                modifier = Modifier.onSizeChanged { replace = it.width }.focusRing(focused == 0),
                onClick = onReplace,
            )
            ToolPanelChip(
                stringResource(R.string.ime_ai_insert),
                modifier = Modifier.focusRing(focused == 1),
                onClick = onInsert,
            )
        },
        modifier = Modifier.horizontalScroll(scroll),
        measurePolicy = remember(gap) { AiChipsPolicy(gap) },
    )
}

/** Retry once there is a result, then settings, neither of which gives way to the rest of the header. */
@Composable
private fun AiHeaderEnd(ready: Boolean, focused: Int?, settingsSlot: Int, onRetry: () -> Unit, onSettings: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (ready) {
            ToolPanelChip(
                stringResource(CommonR.string.common_retry),
                modifier = Modifier.focusRing(focused == 2),
                icon = Icons.Outlined.Refresh,
                onClick = onRetry,
            )
            PanelHeaderGap(crowded = true)
        }
        ToolCircle(
            slot = IconSlots.forTool(ToolbarTool.SETTINGS),
            description = stringResource(R.string.ime_ai_settings_desc),
            active = false,
            modifier = Modifier.focusRing(focused == settingsSlot, CircleShape),
            onClick = onSettings,
        )
    }
}
