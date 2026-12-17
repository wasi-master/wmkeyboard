package com.wasimaster.wmkeyboard.ime.ui.browser

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.wasimaster.wmkeyboard.core.icons.symbols.automirrored.outlined.ArrowBack
import com.wasimaster.wmkeyboard.core.icons.symbols.automirrored.outlined.ArrowForward
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Add
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Close
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.DeleteSweep
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.KeyboardArrowDown
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.KeyboardArrowUp
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Lock
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.MoreVert
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Refresh
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Remove
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Search
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.UnfoldLess
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.UnfoldMore
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.VisibilityOff
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Warning
import com.wasimaster.wmkeyboard.core.settings.BrowserSettings
import com.wasimaster.wmkeyboard.core.ui.pluralStringResource
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.ime.KeyboardUiState
import com.wasimaster.wmkeyboard.ime.R
import com.wasimaster.wmkeyboard.ime.browser.BrowserAction
import com.wasimaster.wmkeyboard.ime.browser.BrowserAddress
import com.wasimaster.wmkeyboard.ime.browser.BrowserBlock
import com.wasimaster.wmkeyboard.ime.browser.BrowserCallbacks
import com.wasimaster.wmkeyboard.ime.browser.BrowserFace
import com.wasimaster.wmkeyboard.ime.browser.BrowserPageFrame
import com.wasimaster.wmkeyboard.ime.browser.BrowserTextEntry
import com.wasimaster.wmkeyboard.ime.browser.BrowserTextField
import com.wasimaster.wmkeyboard.ime.browser.BrowserUi
import com.wasimaster.wmkeyboard.ime.browser.PageSecurity
import com.wasimaster.wmkeyboard.ime.ui.FullBleedTool
import com.wasimaster.wmkeyboard.ime.ui.IconHint
import com.wasimaster.wmkeyboard.ime.ui.LocalKbTheme
import com.wasimaster.wmkeyboard.ime.ui.ToolPanelChip
import com.wasimaster.wmkeyboard.ime.ui.files.Scrimmed
import com.wasimaster.wmkeyboard.ime.ui.kit.KitIconButton
import com.wasimaster.wmkeyboard.ime.ui.kit.PanelField
import com.wasimaster.wmkeyboard.ime.ui.kit.PanelFieldButton
import com.wasimaster.wmkeyboard.ime.ui.kit.PanelHeaderButton
import com.wasimaster.wmkeyboard.ime.ui.kit.PanelHeaderGap
import com.wasimaster.wmkeyboard.ime.ui.kit.PanelMetrics
import com.wasimaster.wmkeyboard.ime.ui.kit.panelHeaderField

/**
 * The Browser tool (#1783): the address bar for a header, the page, and a
 * bar along the bottom for going back and forth, the tabs, the panel's height
 * and the menu. While something is typed, in the address bar or in a box of
 * the page, the keys are under the panel and the bottom bar gives its room to
 * the page.
 *
 * The page itself is an Android view the controller owns
 * ([BrowserPageFrame]); it stays in place under the panel's other faces, so
 * looking at the tabs and coming back does not load it again.
 */
@Composable
internal fun BrowserPanel(
    state: KeyboardUiState,
    callbacks: BrowserCallbacks,
    onClose: () -> Unit,
) {
    val ui by callbacks.state.collectAsState()
    val act = callbacks.onAction
    val typing = state.toolText.browser
    val screen = LocalConfiguration.current.screenHeightDp.dp
    var menu by remember { mutableStateOf(false) }
    // The field may have become a password box since the panel was opened.
    val block = if (state.browserShut) BrowserBlock.PASSWORD_FIELD else ui.block
    // Hide the bars while scrolling: only over the page being read, never
    // while something is typed, asked, found or selected on it.
    val bare = ui.barsHidden && typing == null && ui.face == BrowserFace.PAGE && ui.find == null &&
        ui.card == null && block == null && !ui.zooming && !ui.selecting && !menu

    FullBleedTool(
        state = state,
        title = "",
        onClose = { if (ui.face == BrowserFace.PAGE) onClose() else act(BrowserAction.Show(BrowserFace.PAGE)) },
        extraHeight = if (ui.tall) screen else 0.dp,
        compact = typing != null,
        compactHeight = if (ui.tall) screen else TypingHeight,
        headerActions = { BrowserHeader(ui, typing, act) },
        headerHidden = bare,
    ) {
        Box(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize()) {
                LoadingLine(ui)
                if (ui.zooming) ZoomRow(ui.textZoom, act)
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    PageFrame(callbacks)
                    BrowserOverlay(state, ui, typing, block, act)
                }
                if (ui.selecting && block == null) SelectionRow(act)
                if (typing == null && ui.face == BrowserFace.PAGE && !bare) BottomBar(ui, act) { menu = !menu }
            }
            Scrimmed(menu && ui.face == BrowserFace.PAGE && typing == null, onDismiss = { menu = false }) {
                BrowserMenu(
                    ui = ui,
                    bookmarked = ui.tab?.let { tab -> state.settings.browser.bookmarks.any { it.url == tab.url } } == true,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(end = 6.dp, bottom = 46.dp, top = 6.dp),
                ) { action ->
                    menu = false
                    act(action)
                }
            }
            Scrimmed(ui.card != null, onDismiss = { act(BrowserAction.AnswerCard(false)) }) {
                ui.card?.let { AskCard(it, typing, Modifier.align(Alignment.Center), act) }
            }
            NoticePill(ui.notice, Modifier.align(Alignment.BottomCenter).padding(bottom = 52.dp)) { act(BrowserAction.DismissNotice) }
        }
    }
}

/** The page's own view. Nothing where there is no controller behind the panel: a theme's preview. */
@Composable
private fun PageFrame(callbacks: BrowserCallbacks) {
    val host = callbacks.host ?: return
    val dark = LocalKbTheme.current.popup.luminance() < DARK_BELOW
    key(dark) {
        AndroidView(
            factory = { BrowserPageFrame(it, host, dark) },
            modifier = Modifier.fillMaxSize().clipToBounds(),
        )
    }
}

/** What covers the page: another face of the panel, the list under the address bar, or why there is no page. */
@Composable
private fun BrowserOverlay(
    state: KeyboardUiState,
    ui: BrowserUi,
    typing: BrowserTextEntry?,
    block: BrowserBlock?,
    act: (BrowserAction) -> Unit,
) {
    val tab = ui.tab
    val failure = tab?.failure
    val bookmarks = state.settings.browser.bookmarks
    when {
        block != null -> Cover { BlockFace(block, act) }
        ui.face == BrowserFace.TABS -> Cover { TabsFace(ui, act) }
        ui.face == BrowserFace.HISTORY -> Cover { HistoryFace(ui, act) }
        ui.face == BrowserFace.BOOKMARKS -> Cover { BookmarksFace(bookmarks, act) }
        typing?.field == BrowserTextField.ADDRESS -> Cover { OffersFace(ui, tab, act) }
        failure != null -> Cover { FailureFace(failure, canBack = tab?.canBack == true, act = act) }
        tab == null || tab.blank -> Cover { StartFace(tab, bookmarks, act) }
    }
}

/** Opaque over the page, and takes its touches. */
@Composable
private fun Cover(content: @Composable () -> Unit) {
    val kb = LocalKbTheme.current
    Box(
        Modifier
            .fillMaxSize()
            .background(kb.popup.copy(alpha = 1f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
    ) { content() }
}

@Composable
private fun RowScope.BrowserHeader(ui: BrowserUi, typing: BrowserTextEntry?, act: (BrowserAction) -> Unit) {
    val find = ui.find
    when {
        ui.face == BrowserFace.TABS -> {
            FaceTitle(stringResource(R.string.ime_browser_tabs))
            PanelHeaderGap(crowded = true)
            PanelHeaderButton(Icons.Outlined.DeleteSweep, stringResource(R.string.ime_browser_tabs_close_all), crowded = true) {
                act(BrowserAction.AskCloseAll)
            }
            PanelHeaderGap(crowded = true)
            PanelHeaderButton(Icons.Outlined.VisibilityOff, stringResource(R.string.ime_browser_new_incognito), crowded = true) {
                act(BrowserAction.NewTab(incognito = true))
            }
            PanelHeaderGap(crowded = true)
            PanelHeaderButton(Icons.Outlined.Add, stringResource(R.string.ime_browser_new_tab), crowded = true) {
                act(BrowserAction.NewTab(incognito = false))
            }
            PanelHeaderGap()
        }
        ui.face == BrowserFace.BOOKMARKS -> FaceTitle(stringResource(R.string.ime_browser_bookmarks))
        ui.face == BrowserFace.HISTORY -> HistoryHeader(ui, typing, act)
        find != null && (typing == null || typing.field == BrowserTextField.FIND) -> FindHeader(ui, typing, act)
        typing?.field == BrowserTextField.ADDRESS -> {
            TypedField(typing.text, stringResource(R.string.ime_browser_address_hint))
            DoneChip(act)
        }
        else -> {
            AddressPill(ui, act)
            if (typing != null) DoneChip(act)
        }
    }
}

@Composable
private fun RowScope.FaceTitle(title: String) {
    Text(
        title,
        color = LocalKbTheme.current.suggestionText,
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        modifier = Modifier.weight(1f).padding(start = PanelMetrics.TitleInset),
    )
}

@Composable
private fun RowScope.HistoryHeader(ui: BrowserUi, typing: BrowserTextEntry?, act: (BrowserAction) -> Unit) {
    val query = typing?.text ?: ui.historyQuery
    if (query == null) {
        FaceTitle(stringResource(R.string.ime_browser_history))
        PanelHeaderGap(crowded = true)
        PanelHeaderButton(Icons.Outlined.Search, stringResource(R.string.ime_browser_history_search), crowded = true) {
            act(BrowserAction.SearchHistory)
        }
        PanelHeaderGap(crowded = true)
        PanelHeaderButton(Icons.Outlined.DeleteSweep, stringResource(R.string.ime_browser_clear_data), crowded = true) {
            act(BrowserAction.AskClearData)
        }
        PanelHeaderGap()
        return
    }
    TypedField(query, stringResource(R.string.ime_browser_history_search), active = typing != null) { act(BrowserAction.SearchHistory) }
    if (typing != null) DoneChip(act)
}

@Composable
private fun RowScope.TypedField(text: String, placeholder: String, active: Boolean = true, onClick: (() -> Unit)? = null) {
    val kb = LocalKbTheme.current
    PanelField(
        query = text,
        placeholder = placeholder,
        active = active,
        textColor = kb.suggestionText,
        placeholderColor = kb.secondaryText,
        modifier = panelHeaderField(),
        // The caret's own tap is the field's while it is typed into.
        onClick = onClick.takeUnless { active },
    )
}

@Composable
private fun DoneChip(act: (BrowserAction) -> Unit) {
    ToolPanelChip(stringResource(R.string.ime_browser_done), selected = true) { act(BrowserAction.TextDone) }
    PanelHeaderGap()
}

/** The address at rest: how the page travels, where it is from, and reload or stop. */
@Composable
private fun RowScope.AddressPill(ui: BrowserUi, act: (BrowserAction) -> Unit) {
    val kb = LocalKbTheme.current
    val tab = ui.tab
    val url = tab?.url.orEmpty()
    val open = BrowserAddress.securityOf(url) == PageSecurity.NOT_SECURE
    val shown = BrowserAddress.shown(url)
    PanelField(
        query = if (open) stringResource(R.string.ime_browser_not_secure) + " · " + shown else shown,
        placeholder = stringResource(R.string.ime_browser_address_hint),
        active = false,
        textColor = kb.suggestionText,
        placeholderColor = kb.secondaryText,
        modifier = panelHeaderField(),
        icon = when {
            tab?.incognito == true -> Icons.Outlined.VisibilityOff
            open -> Icons.Outlined.Warning
            url.isEmpty() -> Icons.Outlined.Search
            else -> Icons.Outlined.Lock
        },
        iconTint = if (open) kb.accent else kb.secondaryText,
        onClick = { act(BrowserAction.FocusAddress) },
        endInset = if (tab?.blank == false) PanelMetrics.FieldButtonInset else PanelMetrics.FieldInset,
        end = {
            if (tab?.blank == false) {
                if (tab.loading) {
                    PanelFieldButton(Icons.Outlined.Close, stringResource(R.string.ime_browser_stop), kb.secondaryText) { act(BrowserAction.Stop) }
                } else {
                    PanelFieldButton(Icons.Outlined.Refresh, stringResource(R.string.ime_browser_reload), kb.secondaryText) { act(BrowserAction.Reload) }
                }
            }
        },
    )
}

@Composable
private fun RowScope.FindHeader(ui: BrowserUi, typing: BrowserTextEntry?, act: (BrowserAction) -> Unit) {
    val kb = LocalKbTheme.current
    val find = ui.find ?: return
    PanelField(
        query = typing?.text ?: find.query,
        placeholder = stringResource(R.string.ime_browser_find_hint),
        active = typing != null,
        textColor = kb.suggestionText,
        placeholderColor = kb.secondaryText,
        modifier = panelHeaderField(),
        onClick = if (typing == null) ({ act(BrowserAction.OpenFind) }) else null,
    ) {
        if (find.searched && find.query.isNotEmpty()) {
            Text(
                if (find.total > 0) stringResource(R.string.ime_browser_find_count, find.match, find.total) else stringResource(R.string.ime_browser_find_none),
                color = kb.secondaryText,
                fontSize = 11.sp,
                maxLines = 1,
                modifier = Modifier.padding(start = 6.dp),
            )
        }
    }
    PanelHeaderButton(Icons.Outlined.KeyboardArrowUp, stringResource(R.string.ime_browser_find_previous), crowded = true) { act(BrowserAction.FindNext(false)) }
    PanelHeaderGap(crowded = true)
    PanelHeaderButton(Icons.Outlined.KeyboardArrowDown, stringResource(R.string.ime_browser_find_next), crowded = true) { act(BrowserAction.FindNext(true)) }
    PanelHeaderGap(crowded = true)
    PanelHeaderButton(Icons.Outlined.Close, stringResource(R.string.ime_browser_close), crowded = true) { act(BrowserAction.CloseFind) }
    PanelHeaderGap()
}

/** How far the page has come, as a thin line under the address bar; its room is kept so the page does not jump. */
@Composable
private fun LoadingLine(ui: BrowserUi) {
    val kb = LocalKbTheme.current
    val tab = ui.tab
    val loading = ui.face == BrowserFace.PAGE && tab?.loading == true
    val reached by animateFloatAsState((tab?.progress ?: 0).coerceIn(LEAST_PROGRESS, FULL) / FULL.toFloat(), label = "loading")
    Box(Modifier.fillMaxWidth().height(2.dp)) {
        if (loading) Box(Modifier.fillMaxHeight().fillMaxWidth(reached).background(kb.accent))
    }
}

@Composable
private fun ZoomRow(percent: Int, act: (BrowserAction) -> Unit) {
    val kb = LocalKbTheme.current
    Row(
        Modifier.fillMaxWidth().background(kb.popup).padding(horizontal = 10.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.ime_browser_text_size), color = kb.popupText, fontSize = 13.sp, modifier = Modifier.weight(1f))
        KitIconButton(
            Icons.Outlined.Remove,
            stringResource(R.string.ime_browser_smaller_text),
            onClick = { act(BrowserAction.Zoom(percent - BrowserSettings.ZOOM_STEP)) },
            tint = kb.popupText,
            enabled = percent > BrowserSettings.MIN_ZOOM,
        )
        Text(
            stringResource(R.string.ime_browser_zoom_value, percent),
            color = kb.popupText,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable { act(BrowserAction.Zoom(BrowserSettings.DEFAULT_ZOOM)) }
                .padding(horizontal = 8.dp, vertical = 6.dp),
        )
        KitIconButton(
            Icons.Outlined.Add,
            stringResource(R.string.ime_browser_larger_text),
            onClick = { act(BrowserAction.Zoom(percent + BrowserSettings.ZOOM_STEP)) },
            tint = kb.popupText,
            enabled = percent < BrowserSettings.MAX_ZOOM,
        )
        KitIconButton(
            Icons.Outlined.Close,
            stringResource(R.string.ime_browser_close),
            onClick = { act(BrowserAction.ShowZoom(false)) },
            tint = kb.popupText,
        )
    }
}

/** Text is selected on the page: what Android's own bar would offer, in the panel. */
@Composable
private fun SelectionRow(act: (BrowserAction) -> Unit) {
    val kb = LocalKbTheme.current
    Row(
        Modifier.fillMaxWidth().background(kb.popup).padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ToolPanelChip(stringResource(R.string.ime_browser_copy)) { act(BrowserAction.CopySelection) }
        ToolPanelChip(stringResource(R.string.ime_browser_insert), selected = true) { act(BrowserAction.InsertSelection) }
        Spacer(Modifier.weight(1f))
        KitIconButton(
            Icons.Outlined.Close,
            stringResource(R.string.ime_browser_close),
            onClick = { act(BrowserAction.EndSelection) },
            size = 30.dp,
            tint = kb.popupText,
        )
    }
}

@Composable
private fun BottomBar(ui: BrowserUi, act: (BrowserAction) -> Unit, onMenu: () -> Unit) {
    val kb = LocalKbTheme.current
    val tab = ui.tab
    Row(
        Modifier.fillMaxWidth().height(BottomBarHeight).background(kb.popup.copy(alpha = 1f)).padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BarButton(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.ime_browser_back), enabled = tab?.canBack == true) { act(BrowserAction.Back) }
        BarButton(Icons.AutoMirrored.Outlined.ArrowForward, stringResource(R.string.ime_browser_forward), enabled = tab?.canForward == true) {
            act(BrowserAction.Forward)
        }
        TabsButton(ui.tabs.size) { act(BrowserAction.Show(BrowserFace.TABS)) }
        BarButton(
            if (ui.tall) Icons.Outlined.UnfoldLess else Icons.Outlined.UnfoldMore,
            stringResource(if (ui.tall) R.string.ime_browser_shorter else R.string.ime_browser_taller),
        ) { act(BrowserAction.ToggleTall) }
        BarButton(Icons.Outlined.MoreVert, stringResource(R.string.ime_browser_more), onClick = onMenu)
    }
}

@Composable
private fun BarButton(icon: ImageVector, label: String, enabled: Boolean = true, onClick: () -> Unit) {
    KitIconButton(
        icon,
        label,
        onClick = onClick,
        size = 38.dp,
        iconSize = 20.dp,
        tint = LocalKbTheme.current.popupText.copy(alpha = if (enabled) 1f else DISABLED_ALPHA),
        enabled = enabled,
    )
}

/** How many tabs there are, in a box: what opens the list of them. */
@Composable
private fun TabsButton(count: Int, onClick: () -> Unit) {
    val kb = LocalKbTheme.current
    val label = pluralStringResource(R.plurals.ime_browser_tabs_desc, count, count)
    IconHint(label) {
        Box(
            Modifier.size(38.dp).clip(RoundedCornerShape(50)).clickable(onClickLabel = label, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier.size(width = 22.dp, height = 20.dp).border(1.5.dp, kb.popupText, RoundedCornerShape(5.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Text("$count", color = kb.popupText, fontSize = 11.sp, lineHeight = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
}

private val TypingHeight = 300.dp
private val BottomBarHeight = 40.dp
private const val DARK_BELOW = 0.5f
private const val DISABLED_ALPHA = 0.35f
private const val LEAST_PROGRESS = 5
private const val FULL = 100
