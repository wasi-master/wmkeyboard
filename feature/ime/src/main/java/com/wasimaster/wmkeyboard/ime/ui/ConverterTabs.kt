package com.wasimaster.wmkeyboard.ime.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Close
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Search
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.core.settings.ToolbarTool
import com.wasimaster.wmkeyboard.core.settings.isSupportedTool
import com.wasimaster.wmkeyboard.core.settings.isUsableTool
import com.wasimaster.wmkeyboard.core.theme.FrostSurface
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.ime.CurrencySearchEntry
import com.wasimaster.wmkeyboard.ime.KeyboardUiState
import com.wasimaster.wmkeyboard.ime.PanelMode
import com.wasimaster.wmkeyboard.ime.R
import com.wasimaster.wmkeyboard.ime.ui.kit.LocalPanelHeader
import com.wasimaster.wmkeyboard.ime.ui.kit.PanelField
import com.wasimaster.wmkeyboard.ime.ui.kit.PanelFieldButton
import com.wasimaster.wmkeyboard.ime.ui.kit.PanelMetrics
import com.wasimaster.wmkeyboard.ime.ui.kit.panelHeaderField
import com.wasimaster.wmkeyboard.ime.ui.kit.panelTabHeight

/**
 * The unit and currency converters as two tabs of one panel (#1268), when
 * [com.wasimaster.wmkeyboard.core.settings.ToolboxSettings.converterTabs] is
 * on. They stay two tools: each opens on its own tab, and the tabs switch
 * between the two panels the way the media switch moves between GIFs and
 * stickers. Only while both tools are switched on, shipped and usable, since
 * a tab for a tool the user turned off would open it by the back door.
 */
internal fun converterTabsShown(settings: KeyboardSettings): Boolean =
    settings.toolbox.converterTabs &&
        listOf(ToolbarTool.UNIT_CONVERT, ToolbarTool.CURRENCY).all { tool ->
            tool in settings.enabledTools && isSupportedTool(tool) && isUsableTool(tool, settings)
        }

/**
 * The currency converter (#665): the tabs or its name in the header over the
 * panel, or, while a currency is being searched for (Telegram 16493), the
 * search box over what it finds, with the key rows under both.
 */
@Composable
internal fun CurrencyTool(
    state: KeyboardUiState,
    onPanelChange: (PanelMode) -> Unit,
    callbacks: ConverterCallbacks,
    onInsert: (String) -> Unit,
    onPrefillConsumed: () -> Unit,
) {
    val search = state.toolText.currencySearch
    val tabs = converterTabsShown(state.settings)
    FullBleedTool(
        state,
        if (tabs || search != null) "" else stringResource(R.string.ime_tool_currency),
        onClose = { onPanelChange(PanelMode.CURRENCY) },
        compact = search != null || state.captureHandedToApp,
        compactHeight = if (search != null) 188.dp else 132.dp,
        headerActions = when {
            search != null -> {
                { CurrencySearchBar(search) { callbacks.onCurrencySearch(null) } }
            }
            tabs -> {
                { ConverterTabs(PanelMode.CURRENCY, onPanelChange) }
            }
            else -> null
        },
    ) {
        CurrencyPanel(
            state = state,
            callbacks = callbacks,
            onInsert = onInsert,
            onPrefillConsumed = onPrefillConsumed,
        )
    }
}

/** The search's box, in the header where the title or the tabs were. */
@Composable
private fun RowScope.CurrencySearchBar(search: CurrencySearchEntry, onClose: () -> Unit) {
    val kb = LocalKbTheme.current
    PanelField(
        query = search.text,
        placeholder = stringResource(
            if (search.forTo) R.string.ime_currency_search_to_hint else R.string.ime_currency_search_from_hint,
        ),
        active = true,
        textColor = kb.modifierKeyText,
        placeholderColor = kb.toolbarIcon,
        modifier = panelHeaderField(),
        icon = Icons.Outlined.Search,
        fill = kb.modifierKey,
        endInset = PanelMetrics.FieldButtonInset,
    ) {
        PanelFieldButton(
            Icons.Outlined.Close,
            stringResource(R.string.ime_currency_search_close),
            tint = kb.toolbarIcon,
            onClick = onClose,
        )
    }
}

/**
 * The two tabs, for a converter panel's header, and the rest of its width, so
 * the pop-out button after them is at the end of the row as in every other
 * tool (#1634). A tab for the open panel does nothing.
 */
@Composable
internal fun RowScope.ConverterTabs(open: PanelMode, onPanelChange: (PanelMode) -> Unit) {
    val kb = LocalKbTheme.current
    val shape = kb.chipShape()
    Row(
        modifier = Modifier
            .padding(start = LocalPanelHeader.current.lead)
            .height(panelTabHeight())
            .clip(shape)
            .frostGlass(kb, shape, FrostSurface.CHIPS)
            .background(kb.chip)
            .chipBorder(kb, shape)
            .selectableGroup(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for ((panel, label) in listOf(
            PanelMode.UNIT_CONVERT to R.string.ime_converter_tab_units,
            PanelMode.CURRENCY to R.string.ime_tool_currency,
        )) {
            val selected = panel == open
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .clip(shape)
                    .background(if (selected) kb.chipActive else Color.Transparent)
                    .selectable(selected = selected, role = Role.Tab) {
                        if (!selected) onPanelChange(panel)
                    }
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    stringResource(label),
                    color = if (selected) kb.chipActiveText else kb.chipText,
                    fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                )
            }
        }
    }
    Spacer(Modifier.weight(1f))
}
