package com.wasimaster.wmkeyboard.ime.ui.browser

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Bookmark
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Bookmarks
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Close
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.CloudOff
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.DataSaverOn
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.History
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Info
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Lock
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Search
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Tab
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.VisibilityOff
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Warning
import com.wasimaster.wmkeyboard.core.settings.BrowserBookmark
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.ime.R
import com.wasimaster.wmkeyboard.ime.browser.AddressOffer
import com.wasimaster.wmkeyboard.ime.browser.BrowserAction
import com.wasimaster.wmkeyboard.ime.browser.BrowserAddress
import com.wasimaster.wmkeyboard.ime.browser.BrowserBlock
import com.wasimaster.wmkeyboard.ime.browser.BrowserFailure
import com.wasimaster.wmkeyboard.ime.browser.BrowserTabUi
import com.wasimaster.wmkeyboard.ime.browser.BrowserUi
import com.wasimaster.wmkeyboard.ime.ui.LocalKbTheme
import com.wasimaster.wmkeyboard.ime.ui.clock.EmptyState
import com.wasimaster.wmkeyboard.ime.ui.clock.PillButton
import com.wasimaster.wmkeyboard.ime.ui.kit.KitIconButton

/** A page in a list: its title over its address, and at the end a way to take it out of the list. */
@Composable
private fun PageRow(
    icon: ImageVector,
    title: String,
    url: String,
    current: Boolean = false,
    removeLabel: String? = null,
    onRemove: () -> Unit = {},
    onClick: () -> Unit,
) {
    val kb = LocalKbTheme.current
    val shape = RoundedCornerShape(10.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 2.dp)
            .clip(shape)
            .then(if (current) Modifier.background(kb.accent.copy(alpha = 0.14f)).border(1.dp, kb.accent.copy(alpha = 0.6f), shape) else Modifier)
            .clickable(onClick = onClick)
            .heightIn(min = 46.dp)
            .padding(start = 10.dp, end = 4.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = if (current) kb.accent else kb.secondaryText, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            val address = BrowserAddress.shown(url)
            Text(
                title.ifBlank { address.ifEmpty { stringResource(R.string.ime_browser_tab_untitled) } },
                color = kb.popupText,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (title.isNotBlank() && address.isNotEmpty()) {
                Text(address, color = kb.secondaryText, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (removeLabel != null) {
            KitIconButton(Icons.Outlined.Close, removeLabel, onClick = onRemove, size = 34.dp, iconSize = 16.dp, tint = kb.secondaryText)
        }
    }
}

@Composable
internal fun TabsFace(ui: BrowserUi, act: (BrowserAction) -> Unit) {
    LazyColumn(Modifier.fillMaxSize().padding(vertical = 2.dp)) {
        items(ui.tabs, key = BrowserTabUi::id) { tab ->
            PageRow(
                icon = if (tab.incognito) Icons.Outlined.VisibilityOff else Icons.Outlined.Tab,
                title = tab.title,
                url = tab.url,
                current = tab.id == ui.activeId,
                removeLabel = stringResource(R.string.ime_browser_tab_close),
                onRemove = { act(BrowserAction.CloseTab(tab.id)) },
            ) { act(BrowserAction.PickTab(tab.id)) }
        }
    }
}

@Composable
internal fun HistoryFace(ui: BrowserUi, act: (BrowserAction) -> Unit) {
    if (ui.history.isEmpty()) {
        val searching = !ui.historyQuery.isNullOrBlank()
        EmptyState(
            icon = Icons.Outlined.History,
            title = stringResource(if (searching) R.string.ime_browser_history_none else R.string.ime_browser_history_empty_title),
            body = if (searching) "" else stringResource(R.string.ime_browser_history_empty_body),
        )
        return
    }
    LazyColumn(Modifier.fillMaxSize().padding(vertical = 2.dp)) {
        items(ui.history, key = { it.url }) { page ->
            PageRow(
                icon = Icons.Outlined.History,
                title = page.title,
                url = page.url,
                removeLabel = stringResource(R.string.ime_browser_forget_page),
                onRemove = { act(BrowserAction.ForgetPage(page.url)) },
            ) { act(BrowserAction.Open(page.url)) }
        }
    }
}

@Composable
internal fun BookmarksFace(bookmarks: List<BrowserBookmark>, act: (BrowserAction) -> Unit) {
    if (bookmarks.isEmpty()) {
        EmptyState(
            icon = Icons.Outlined.Bookmarks,
            title = stringResource(R.string.ime_browser_bookmarks_empty_title),
            body = stringResource(R.string.ime_browser_bookmarks_empty_body),
        )
    } else {
        BookmarkList(bookmarks, act, removable = true)
    }
}

@Composable
private fun BookmarkList(bookmarks: List<BrowserBookmark>, act: (BrowserAction) -> Unit, removable: Boolean) {
    LazyColumn(Modifier.fillMaxSize().padding(vertical = 2.dp)) {
        items(bookmarks, key = BrowserBookmark::url) { page ->
            PageRow(
                icon = Icons.Outlined.Bookmark,
                title = page.title,
                url = page.url,
                removeLabel = stringResource(R.string.ime_browser_bookmark_remove).takeIf { removable },
                onRemove = { act(BrowserAction.RemoveBookmark(page.url)) },
            ) { act(BrowserAction.Open(page.url)) }
        }
    }
}

/** Under the address bar while it is typed in: bookmarks and pages visited that fit, best first. */
@Composable
internal fun OffersFace(ui: BrowserUi, tab: BrowserTabUi?, act: (BrowserAction) -> Unit) {
    if (ui.offers.isEmpty()) {
        if (tab?.incognito == true) IncognitoNote()
        return
    }
    LazyColumn(Modifier.fillMaxSize().padding(vertical = 2.dp)) {
        items(ui.offers, key = AddressOffer::url) { offer ->
            PageRow(
                icon = if (offer.bookmarked) Icons.Outlined.Bookmark else Icons.Outlined.History,
                title = offer.title,
                url = offer.url,
            ) { act(BrowserAction.Open(offer.url)) }
        }
    }
}

/** A tab with nothing in it yet: the bookmarks, or what to do. */
@Composable
internal fun StartFace(tab: BrowserTabUi?, bookmarks: List<BrowserBookmark>, act: (BrowserAction) -> Unit) {
    when {
        tab?.incognito == true -> IncognitoNote()
        bookmarks.isNotEmpty() -> BookmarkList(bookmarks, act, removable = false)
        else -> EmptyState(
            icon = Icons.Outlined.Search,
            title = stringResource(R.string.ime_browser_start_title),
            body = stringResource(R.string.ime_browser_start_body),
        )
    }
}

@Composable
private fun IncognitoNote() {
    EmptyState(
        icon = Icons.Outlined.VisibilityOff,
        title = stringResource(R.string.ime_browser_incognito),
        body = stringResource(R.string.ime_browser_incognito_body),
    )
}

/** Why the page did not come, and the way on. A wrong certificate has no way past it, only back. */
@Composable
internal fun FailureFace(failure: BrowserFailure, canBack: Boolean, act: (BrowserAction) -> Unit) {
    val (icon, title, body) = when (failure.kind) {
        BrowserFailure.Kind.OFFLINE ->
            Triple(Icons.Outlined.CloudOff, R.string.ime_browser_fail_offline_title, stringResource(R.string.ime_browser_fail_offline_body))
        BrowserFailure.Kind.NO_PERMISSION ->
            Triple(Icons.Outlined.CloudOff, R.string.ime_browser_fail_permission_title, stringResource(R.string.ime_browser_fail_permission_body))
        BrowserFailure.Kind.NOT_FOUND ->
            Triple(Icons.Outlined.Search, R.string.ime_browser_fail_not_found_title, stringResource(R.string.ime_browser_fail_not_found_body, failure.host))
        BrowserFailure.Kind.NO_ANSWER ->
            Triple(Icons.Outlined.CloudOff, R.string.ime_browser_fail_no_answer_title, stringResource(R.string.ime_browser_fail_no_answer_body, failure.host))
        BrowserFailure.Kind.CERTIFICATE -> Triple(
            Icons.Outlined.Warning,
            R.string.ime_browser_fail_certificate_title,
            stringResource(R.string.ime_browser_fail_certificate_body, failure.host),
        )
        BrowserFailure.Kind.UNSAFE ->
            Triple(Icons.Outlined.Warning, R.string.ime_browser_fail_unsafe_title, stringResource(R.string.ime_browser_fail_unsafe_body, failure.host))
        BrowserFailure.Kind.CRASHED ->
            Triple(Icons.Outlined.Info, R.string.ime_browser_fail_crashed_title, stringResource(R.string.ime_browser_fail_crashed_body))
        BrowserFailure.Kind.OTHER -> Triple(Icons.Outlined.Info, R.string.ime_browser_fail_other_title, failure.detail)
    }
    val retry = failure.kind != BrowserFailure.Kind.UNSAFE && failure.kind != BrowserFailure.Kind.CERTIFICATE
    EmptyState(icon = icon, title = stringResource(title), body = body) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (canBack) PillButton(stringResource(R.string.ime_browser_go_back), primary = !retry) { act(BrowserAction.Back) }
            if (retry) PillButton(stringResource(R.string.ime_browser_retry), primary = true) { act(BrowserAction.Reload) }
        }
    }
}

@Composable
internal fun BlockFace(block: BrowserBlock, act: (BrowserAction) -> Unit) {
    when (block) {
        BrowserBlock.NO_WEBVIEW -> EmptyState(
            icon = Icons.Outlined.Info,
            title = stringResource(R.string.ime_browser_block_webview_title),
            body = stringResource(R.string.ime_browser_block_webview_body),
        )
        BrowserBlock.PASSWORD_FIELD -> EmptyState(
            icon = Icons.Outlined.Lock,
            title = stringResource(R.string.ime_browser_block_password_title),
            body = stringResource(R.string.ime_browser_block_password_body),
        )
        BrowserBlock.DATA_ASK -> EmptyState(
            icon = Icons.Outlined.DataSaverOn,
            title = stringResource(R.string.ime_browser_block_data_title),
            body = stringResource(R.string.ime_metered_ask_body),
        ) {
            PillButton(stringResource(R.string.ime_metered_allow_action), primary = true) { act(BrowserAction.UseData) }
        }
        BrowserBlock.DATA_OFF -> EmptyState(
            icon = Icons.Outlined.DataSaverOn,
            title = stringResource(R.string.ime_browser_block_data_title),
            body = stringResource(R.string.ime_metered_off_body),
        )
    }
}
