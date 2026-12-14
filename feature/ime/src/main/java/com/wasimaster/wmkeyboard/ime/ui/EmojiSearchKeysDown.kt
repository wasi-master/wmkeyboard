package com.wasimaster.wmkeyboard.ime.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import com.wasimaster.wmkeyboard.core.layout.KeyAction
import com.wasimaster.wmkeyboard.core.layout.PanelFieldKind
import com.wasimaster.wmkeyboard.core.layout.PanelKind
import com.wasimaster.wmkeyboard.core.layout.PanelLayoutSpec
import com.wasimaster.wmkeyboard.core.layout.gridWeightOf
import com.wasimaster.wmkeyboard.core.layout.rowScaledKeyHeight
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.core.settings.MediaPanelExtraHeightRange
import com.wasimaster.wmkeyboard.core.settings.PanelHeightKind
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.ime.KeyboardUiState
import com.wasimaster.wmkeyboard.ime.R
import kotlin.math.roundToInt

/*
 * The emoji panel's searches (#1637). Over their keys they have the bar of
 * every panel there. When the keys are put down (#961), a GIF or sticker
 * search goes back to its panel, which draws its results around the query.
 * The emoji panel can't: its layout may show no more of a search than an
 * icon, and the query would be out of sight with its results still up. So the
 * search stays, with its text and its caret. It gets back the switch to the
 * GIFs and stickers, and its bar becomes the one those panels share.
 */

/** Where a search with its keys down draws the switch, if anywhere. */
internal data class SearchSwitch(
    /** The row of the emoji panel that holds it, drawn under the results. */
    val row: PanelLayoutSpec? = null,
    /** Beside the search box, where that row can't be drawn alone. */
    val pill: Boolean = false,
    /**
     * How wide [row] is laid out, in key units: the width of the panel it was
     * taken from. A switch seven keys wide under ten-key rows stays seven of
     * ten here too, rather than filling the row alone (#1730).
     */
    val gridWeight: Float? = null,
)

/**
 * [SearchSwitch] for a user whose emoji panel is [emoji]: the row the GIF and
 * sticker panels borrow from it, so the switch stays put on the way to them.
 * Nothing where that panel has no switch, or there is nowhere to switch to.
 */
internal fun searchSwitch(emoji: PanelLayoutSpec, settings: KeyboardSettings): SearchSwitch {
    if (mediaTabs(settings).size < 2 || !emoji.hasMediaTabs()) return SearchSwitch()
    val media = mediaPanelLayout(PanelKind.EMOJI, emoji, mediaSwitcherPlacement(settings))
    if (!media.hasMediaTabs()) return SearchSwitch(pill = true)
    val grid = media.grid
    return SearchSwitch(
        row = media.copy(grid = grid.copy(rows = grid.rows.takeLast(1), rowHeights = grid.rowHeights?.takeLast(1))),
        gridWeight = gridWeightOf(grid.rows).takeIf { it > 0f },
    )
}

private fun PanelLayoutSpec.hasMediaTabs(): Boolean =
    grid.rows.any { row -> row.any { (it.action as? KeyAction.Field)?.kind == PanelFieldKind.MEDIA_TABS } }

/** [searchSwitch] for the search on screen: only while its keys are down. */
internal fun searchSwitch(state: KeyboardUiState): SearchSwitch =
    if (state.captureKeysLowered) searchSwitch(state.panelLayout(PanelKind.EMOJI), state.settings) else SearchSwitch()

/** [row], as tall as it is in the emoji panel. */
@Composable
internal fun SearchSwitchRow(
    state: KeyboardUiState,
    row: PanelLayoutSpec,
    callbacks: PanelLayoutCallbacks,
    onClose: () -> Unit,
    gridWeight: Float? = null,
) {
    val settings = state.settings
    val height = rowScaledKeyHeight(settings.keyHeightDp, row.grid.rowHeights?.firstOrNull()).dp +
        keyGapV(settings) * 2 + KeyRowsPadVertical * 2
    PanelLayoutGrid(
        state, row, callbacks, onClose,
        fields = { kind -> if (kind == PanelFieldKind.MEDIA_TABS) MediaTabsField(state, callbacks.onPanelChange) },
        modifier = Modifier.fillMaxWidth().height(height),
        layerPeek = false,
        gridWeight = gridWeight,
    )
}

/**
 * The size of one of the emoji panel's searches. With the keys up it is
 * [typing] and the height every panel over the keys shares, fitted to the
 * screen (#333, #615). [hidden] is the height of the rows the search stands
 * in for, the toolbar's among them.
 *
 * Each state has a bar and a setting of its own, so each is composed afresh:
 * a drag the keys cut short goes with its bar, and the other bar never picks
 * it up or saves it.
 */
@Composable
internal fun emojiSearchSize(state: KeyboardUiState, typing: Dp, hidden: Dp, onHeight: (Int) -> Unit): PanelOverKeysSize {
    val lowered = state.captureKeysLowered
    return key(lowered) {
        val overKeys = searchOverKeysSize(state, typing, floor = FullBleedHeaderHeight)
        if (lowered) searchKeysDownSize(state, kept = overKeys.height, hidden, onHeight) else overKeys
    }
}

/**
 * The size of a search with its keys down: their room as well, and the bar of
 * the three media panels, which sets the height they share. Never shorter
 * than [kept], so putting the keys down doesn't make the keyboard shorter:
 * the height over the keys is read for that, and never written here.
 */
@Composable
private fun searchKeysDownSize(state: KeyboardUiState, kept: Dp, hidden: Dp, onHeight: (Int) -> Unit): PanelOverKeysSize {
    val setting = panelExtraHeight(state, PanelHeightKind.MEDIA, state.settings.emoji.panelExtraHeightDp)
    val resize = rememberClipPanelResize(setting)
    // [toolPanelHeight] adds the rows that are down to both of these, as to [kept].
    val base = toolPanelHeight(state, wanted = hidden, floor = hidden)
    val maxPanel = toolPanelHeight(state, wanted = hidden + MediaPanelExtraHeightRange.last.dp, floor = hidden)
    val fit = searchKeysDownFit(kept, base, maxPanel)
    val extra = fit.extra(resize.shownDp(setting).dp)
    val probe = remember(resize) { Modifier.clipPanelHeightProbe(resize) }
    if (!fit.draggable) return PanelOverKeysSize(fit.height(extra), null, probe)
    val maxPanelPx = with(LocalDensity.current) { maxPanel.roundToPx() }
    SideEffect { resize.maxPanelPx = maxPanelPx }
    val description = stringResource(R.string.ime_media_height_desc)
    val onCommit: (Int) -> Unit = { landed ->
        searchHeightToKeep(landed, setting, fit.least.value.roundToInt())?.let(onHeight)
    }
    return PanelOverKeysSize(
        height = fit.height(extra),
        bar = { ClipPanelHeightBar(resize, extra, fit.most, onCommit, description, minExtra = fit.least) },
        probe = probe,
    )
}

/**
 * How far a search with its keys down can be dragged: between [least] and
 * [most] over [base], the keyboard's own height, and never under [kept].
 */
internal data class SearchKeysDownFit(val kept: Dp, val base: Dp, val least: Dp, val most: Dp) {
    val draggable: Boolean get() = most - least >= 1.dp

    fun extra(wanted: Dp): Dp = wanted.coerceIn(least, most)

    fun height(extra: Dp): Dp = maxOf(kept, base + extra)
}

internal fun searchKeysDownFit(kept: Dp, base: Dp, maxPanel: Dp): SearchKeysDownFit {
    val most = (maxPanel - base).coerceAtLeast(0.dp)
    return SearchKeysDownFit(kept, base, least = (kept - base).coerceIn(0.dp, most), most = most)
}

/**
 * What the bar saves when it is let go at [landed], or null to leave the
 * [setting] alone. A search is never shorter than [least], so with a setting
 * under that, going no higher says nothing about how tall the emoji, GIFs and
 * stickers should open, and saving it would make all three taller.
 */
internal fun searchHeightToKeep(landed: Int, setting: Int, least: Int): Int? =
    landed.takeIf { it > least || setting > least }
