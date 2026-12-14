package com.wasimaster.wmkeyboard.ime.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wasimaster.wmkeyboard.core.tools.RatesImport
import com.wasimaster.wmkeyboard.core.tools.RatesText
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.ime.FocusRegion
import com.wasimaster.wmkeyboard.ime.KeyboardUiState
import com.wasimaster.wmkeyboard.ime.PanelMode
import com.wasimaster.wmkeyboard.ime.R
import com.wasimaster.wmkeyboard.common.R as CommonR

/**
 * The converter's way to rates without a connection of its own (#1590): the
 * pages the rates are on, each opened in the browser or copied as a link, and
 * the button that reads the copied page. The clipboard is read on that press
 * and at no other time. [onClose] runs once rates are saved, or on Back.
 */
@Composable
internal fun RatesPasteFace(
    state: KeyboardUiState,
    callbacks: ConverterCallbacks,
    onClose: () -> Unit,
) {
    val kb = LocalKbTheme.current
    val sources = remember { RatesImport.sources() }
    var wrong by remember { mutableStateOf<String?>(null) }
    val paste = {
        callbacks.onRatesPaste { problem ->
            wrong = problem
            if (problem == null) onClose()
        }
    }
    PanelFocusTarget(
        panel = PanelMode.CURRENCY,
        region = FocusRegion.CHIPS,
        count = sources.size * 2,
        columns = 2,
    ) { index ->
        val url = sources.getOrNull(index / 2)?.url ?: return@PanelFocusTarget
        if (index % 2 == 0) callbacks.onRatesOpen(url) else callbacks.onRatesCopyLink(url)
    }
    PanelFocusTarget(
        panel = PanelMode.CURRENCY,
        region = FocusRegion.ACTIONS,
        count = 2,
        columns = 2,
    ) { index -> if (index == 0) paste() else onClose() }
    val focusedLink = state.focusedIndex(FocusRegion.CHIPS)
    val focusedAction = state.focusedIndex(FocusRegion.ACTIONS)

    Column(Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 4.dp)) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                stringResource(R.string.ime_currency_paste_steps),
                color = kb.secondaryText,
                fontSize = 12.sp,
                lineHeight = 16.sp,
            )
            sources.forEachIndexed { index, source ->
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        stringResource(RatesText.sourceName(source.provider)),
                        color = kb.suggestionText,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    ToolPanelChip(
                        stringResource(R.string.ime_currency_open_action),
                        modifier = Modifier.focusRing(focusedLink == index * 2),
                    ) { callbacks.onRatesOpen(source.url) }
                    ToolPanelChip(
                        stringResource(R.string.ime_currency_copy_link_action),
                        modifier = Modifier.focusRing(focusedLink == index * 2 + 1),
                    ) { callbacks.onRatesCopyLink(source.url) }
                }
            }
        }
        wrong?.let {
            Text(
                it,
                color = MaterialTheme.colorScheme.error,
                fontSize = 12.sp,
                lineHeight = 15.sp,
                modifier = Modifier
                    .padding(top = 4.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            ToolPanelChip(
                stringResource(R.string.ime_currency_paste_action),
                selected = true,
                modifier = Modifier.focusRing(focusedAction == 0),
            ) { paste() }
            ToolPanelChip(
                stringResource(CommonR.string.common_back),
                modifier = Modifier.focusRing(focusedAction == 1),
            ) { onClose() }
        }
    }
}
