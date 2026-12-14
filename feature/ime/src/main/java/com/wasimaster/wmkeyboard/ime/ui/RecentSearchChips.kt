package com.wasimaster.wmkeyboard.ime.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.common.R as CommonR
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Close
import com.wasimaster.wmkeyboard.core.theme.FrostSurface
import com.wasimaster.wmkeyboard.ime.FocusRegion
import com.wasimaster.wmkeyboard.ime.KeyboardUiState
import com.wasimaster.wmkeyboard.ime.LocalMediaSearches
import com.wasimaster.wmkeyboard.ime.MediaSearchKeeper
import com.wasimaster.wmkeyboard.ime.R
import com.wasimaster.wmkeyboard.ime.ui.kit.PanelChipSize
import com.wasimaster.wmkeyboard.ime.ui.kit.PanelMetrics
import com.wasimaster.wmkeyboard.ime.ui.kit.panelChipHeight
import com.wasimaster.wmkeyboard.ime.ui.kit.panelFieldHeight
import com.wasimaster.wmkeyboard.ime.ui.kit.panelTabHeight
import androidx.compose.material.icons.Icons

/** The widest one search's chip gets, so a long search leaves the next one in sight. */
private val RecentChipMaxWidth = 200.dp

/** The cross at the end of a search's chip. */
private val RecentChipCross = 30.dp

/** The least room for results under the chips that is worth drawing them in. */
private val RecentResultsMin = 48.dp

/** The recent searches to show under the GIF or sticker panel's search box now (#1659); empty for no row. */
@Composable
internal fun recentSearchesShown(state: KeyboardUiState): List<String> {
    val kept by LocalMediaSearches.current.state.collectAsState()
    // What was in the box when its keys came up: the chips go once that is edited.
    val openedOn = remember(state.panel, state.mediaSearchActive) { state.mediaQuery }
    return MediaSearchKeeper.offered(state, kept, openedOn)
}

/**
 * What a body [height] tall has for the recent searches and the results. Less
 * the search box, which a [fullBleed] panel has in its header.
 */
@Composable
internal fun recentSearchRoom(height: Dp, fullBleed: Boolean): Dp {
    val box = if (fullBleed) 0.dp else panelFieldHeight() + PanelMetrics.RowGap * 2
    return height - box - PanelMetrics.RowGap
}

/** Whether results still fit under the chips in [room]. Over the keys they often don't, and come back with the first letter. */
@Composable
internal fun resultsFitUnderSearches(room: Dp): Boolean =
    room - panelChipHeight(recentChipSize(room, panelTabHeight())) >= RecentResultsMin

/** A tab's height like the panel's other rows where [room] has it, and smaller in a panel short of it. */
internal fun recentChipSize(room: Dp, tab: Dp): PanelChipSize = when {
    room >= tab -> PanelChipSize.TAB
    room >= PanelMetrics.Chip -> PanelChipSize.CHIP
    else -> PanelChipSize.COMPACT
}

/**
 * The recent [searches] as a row of chips that scrolls sideways, newest first.
 * Each has a cross that removes it, and Clear at the end removes them all.
 */
@Composable
internal fun RecentSearchChips(state: KeyboardUiState, searches: List<String>, room: Dp) {
    val callbacks = LocalMediaSearches.current
    val size = recentChipSize(room, panelTabHeight())
    val focused = state.focusedIndex(FocusRegion.CATEGORIES)
    // The category row isn't drawn while the box has the keys, so its region is free.
    PanelFocusTarget(
        panel = state.panel,
        region = FocusRegion.CATEGORIES,
        count = searches.size + 1,
        columns = searches.size + 1,
        onActivate = { index -> searches.getOrNull(index)?.let(callbacks.onRun) ?: callbacks.onClear() },
    )
    // Empty once the chips go, so Enter can't run one that isn't there.
    val focus = LocalPanelFocus.current
    val panel = state.panel
    DisposableEffect(focus, panel) {
        onDispose {
            if (focus.matches(panel)) focus.publish(panel, FocusRegion.CATEGORIES, count = 0, columns = 1) {}
        }
    }
    val listState = rememberLazyListState()
    ScrollFocusIntoView(focused) { listState.animateScrollToItem(it) }
    LazyRow(
        state = listState,
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = PanelMetrics.RowInset),
        horizontalArrangement = Arrangement.spacedBy(PanelMetrics.ChipGap),
    ) {
        itemsIndexed(searches) { index, search ->
            RecentSearchChip(
                label = search,
                description = stringResource(R.string.ime_media_recent_search_desc, search),
                size = size,
                focused = index == focused,
                onClick = { callbacks.onRun(search) },
                removeDescription = stringResource(R.string.ime_media_recent_search_remove, search),
                onRemove = { callbacks.onRemove(search) },
            )
        }
        item {
            RecentSearchChip(
                label = stringResource(CommonR.string.common_clear),
                description = stringResource(R.string.ime_media_recent_searches_clear),
                size = size,
                focused = focused == searches.size,
                onClick = callbacks.onClear,
            )
        }
    }
}

/** A chip with two things to press where it has a cross. TalkBack reads each by its description. */
@Composable
private fun RecentSearchChip(
    label: String,
    description: String,
    size: PanelChipSize,
    focused: Boolean,
    onClick: () -> Unit,
    removeDescription: String = "",
    onRemove: (() -> Unit)? = null,
) {
    val kb = LocalKbTheme.current
    val shape = kb.chipShape()
    val compact = size == PanelChipSize.COMPACT
    Row(
        modifier = Modifier
            .height(panelChipHeight(size))
            .widthIn(max = RecentChipMaxWidth)
            .focusRing(focused, shape)
            .clip(shape)
            .frostGlass(kb, shape, FrostSurface.CHIPS)
            .background(kb.chip)
            .chipBorder(kb, shape),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .weight(1f, fill = false)
                .fillMaxHeight()
                .widthIn(min = PanelMetrics.TabMinWidth)
                .semantics { contentDescription = description }
                .clickable(role = Role.Button, onClick = onClick)
                .padding(start = 10.dp, end = if (onRemove == null) 10.dp else 2.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                label,
                color = kb.chipText,
                fontSize = if (compact) 11.sp else 12.sp,
                lineHeight = if (compact) 13.sp else 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clearAndSetSemantics {},
            )
        }
        if (onRemove != null) {
            Box(
                modifier = Modifier
                    .width(RecentChipCross)
                    .fillMaxHeight()
                    .clickable(role = Role.Button, onClick = onRemove),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Outlined.Close,
                    contentDescription = removeDescription,
                    tint = kb.chipText,
                    modifier = Modifier.size(if (compact) 14.dp else 16.dp),
                )
            }
        }
    }
}
