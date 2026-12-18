package com.wasimaster.wmkeyboard.ime.ui.browser

import android.text.format.Formatter
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wasimaster.wmkeyboard.core.icons.symbols.automirrored.outlined.Input
import com.wasimaster.wmkeyboard.core.icons.symbols.automirrored.outlined.OpenInNew
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Add
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Bookmark
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.BookmarkAdd
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Bookmarks
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Check
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Computer
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.ContentCopy
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Download
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Image
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.DeleteSweep
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.FindInPage
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.FormatSize
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.History
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Share
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Tune
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.VisibilityOff
import com.wasimaster.wmkeyboard.core.theme.FrostSurface
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.ime.R
import com.wasimaster.wmkeyboard.ime.browser.BrowserAction
import com.wasimaster.wmkeyboard.ime.browser.BrowserAddress
import com.wasimaster.wmkeyboard.ime.browser.BrowserCard
import com.wasimaster.wmkeyboard.ime.browser.BrowserFace
import com.wasimaster.wmkeyboard.ime.browser.BrowserNotice
import com.wasimaster.wmkeyboard.ime.browser.BrowserTextEntry
import com.wasimaster.wmkeyboard.ime.browser.BrowserTextField
import com.wasimaster.wmkeyboard.ime.browser.BrowserUi
import com.wasimaster.wmkeyboard.ime.browser.LinkUse
import com.wasimaster.wmkeyboard.ime.browser.PageChoice
import com.wasimaster.wmkeyboard.ime.browser.PromptHint
import com.wasimaster.wmkeyboard.ime.ui.LocalKbTheme
import com.wasimaster.wmkeyboard.ime.ui.cardShape
import com.wasimaster.wmkeyboard.ime.ui.chipBorder
import com.wasimaster.wmkeyboard.ime.ui.clock.PillButton
import com.wasimaster.wmkeyboard.ime.ui.frostGlass
import com.wasimaster.wmkeyboard.ime.ui.kit.PanelField

/** The menu over the bottom bar: the page, the tabs, the lists, and the browser's own. */
@Composable
internal fun BrowserMenu(ui: BrowserUi, bookmarked: Boolean, modifier: Modifier, pick: (BrowserAction) -> Unit) {
    val tab = ui.tab
    Sheet(modifier.widthIn(min = 210.dp, max = 290.dp)) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical = 4.dp)) {
            if (tab != null && !tab.blank) {
                MenuLine(
                    if (bookmarked) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkAdd,
                    stringResource(if (bookmarked) R.string.ime_browser_bookmark_remove else R.string.ime_browser_bookmark_add),
                    selected = bookmarked,
                ) { pick(BrowserAction.ToggleBookmark) }
                MenuLine(Icons.AutoMirrored.Outlined.Input, stringResource(R.string.ime_browser_insert_address)) { pick(BrowserAction.InsertAddress) }
                MenuLine(Icons.Outlined.ContentCopy, stringResource(R.string.ime_browser_copy_address)) { pick(BrowserAction.CopyAddress) }
                MenuLine(Icons.Outlined.Share, stringResource(R.string.ime_browser_share)) { pick(BrowserAction.ShareAddress) }
                MenuLine(Icons.AutoMirrored.Outlined.OpenInNew, stringResource(R.string.ime_browser_open_outside)) { pick(BrowserAction.OpenOutside) }
                MenuLine(Icons.Outlined.FindInPage, stringResource(R.string.ime_browser_find)) { pick(BrowserAction.OpenFind) }
                MenuLine(Icons.Outlined.FormatSize, stringResource(R.string.ime_browser_text_size)) { pick(BrowserAction.ShowZoom(true)) }
                MenuLine(Icons.Outlined.Computer, stringResource(R.string.ime_browser_desktop), selected = tab.desktop) { pick(BrowserAction.ToggleDesktop) }
            }
            MenuLine(Icons.Outlined.Add, stringResource(R.string.ime_browser_new_tab)) { pick(BrowserAction.NewTab(incognito = ui.incognito)) }
            if (!ui.incognito) {
                MenuLine(Icons.Outlined.VisibilityOff, stringResource(R.string.ime_browser_new_incognito)) { pick(BrowserAction.NewTab(incognito = true)) }
            }
            MenuLine(Icons.Outlined.Bookmarks, stringResource(R.string.ime_browser_bookmarks)) { pick(BrowserAction.Show(BrowserFace.BOOKMARKS)) }
            MenuLine(Icons.Outlined.History, stringResource(R.string.ime_browser_history)) { pick(BrowserAction.Show(BrowserFace.HISTORY)) }
            MenuLine(Icons.Outlined.DeleteSweep, stringResource(R.string.ime_browser_clear_data)) { pick(BrowserAction.AskClearData) }
            MenuLine(Icons.Outlined.Tune, stringResource(R.string.ime_browser_settings)) { pick(BrowserAction.Settings) }
        }
    }
}

/** A card's own ground: the theme's popup colour, its corners, and no touch let through to what is under it. */
@Composable
private fun Sheet(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    val kb = LocalKbTheme.current
    val shape = kb.cardShape()
    Column(
        modifier
            .clip(shape)
            .frostGlass(kb, shape, FrostSurface.CARDS)
            .background(kb.popup)
            .chipBorder(kb, shape)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
        content = content,
    )
}

@Composable
private fun MenuLine(icon: ImageVector, label: String, selected: Boolean = false, onClick: () -> Unit) {
    val kb = LocalKbTheme.current
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = if (selected) kb.accent else kb.popupText, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(12.dp))
        Text(
            label,
            color = if (selected) kb.accent else kb.popupText,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            modifier = Modifier.weight(1f),
        )
        if (selected) Icon(Icons.Outlined.Check, contentDescription = null, tint = kb.accent, modifier = Modifier.size(16.dp))
    }
}

/** What the page, or the panel, asks. A tap beside it is a No. */
@Composable
internal fun AskCard(card: BrowserCard, typing: BrowserTextEntry?, modifier: Modifier, act: (BrowserAction) -> Unit) {
    when (card) {
        is BrowserCard.LeaveForApp -> Question(
            title = stringResource(R.string.ime_browser_leave_title),
            body = card.app?.let { stringResource(R.string.ime_browser_leave_body_app, it) } ?: stringResource(R.string.ime_browser_leave_body),
            detail = card.url,
            yes = stringResource(R.string.ime_browser_leave_yes),
            modifier = modifier,
            act = act,
        )
        is BrowserCard.Download -> Question(
            title = stringResource(R.string.ime_browser_download_title),
            body = stringResource(R.string.ime_browser_download_body),
            detail = card.name + if (card.size > 0) " · " + Formatter.formatShortFileSize(LocalContext.current, card.size) else "",
            yes = stringResource(R.string.ime_browser_open_outside),
            modifier = modifier,
            act = act,
        )
        is BrowserCard.Message -> Question(
            title = stringResource(if (card.question) R.string.ime_browser_asks else R.string.ime_browser_says, hostName(card.host)),
            body = card.text,
            yes = stringResource(R.string.ime_browser_ok),
            no = card.question,
            modifier = modifier,
            act = act,
        )
        is BrowserCard.Prompt -> PromptCard(card, typing?.takeIf { it.field == BrowserTextField.PROMPT }, modifier, act)
        is BrowserCard.Choices -> ChoicesCard(card, modifier, act)
        is BrowserCard.Link -> LinkCard(card, modifier, act)
        BrowserCard.ClearData -> Question(
            title = stringResource(R.string.ime_browser_clear_title),
            body = stringResource(R.string.ime_browser_clear_body),
            yes = stringResource(R.string.ime_browser_clear_yes),
            modifier = modifier,
            act = act,
        )
        BrowserCard.CloseAll -> Question(
            title = stringResource(R.string.ime_browser_close_all_title),
            body = "",
            yes = stringResource(R.string.ime_browser_close_all_yes),
            modifier = modifier,
            act = act,
        )
    }
}

@Composable
private fun hostName(host: String): String = host.ifEmpty { stringResource(R.string.ime_browser_page) }

@Composable
private fun Question(
    title: String,
    body: String,
    yes: String,
    modifier: Modifier,
    act: (BrowserAction) -> Unit,
    detail: String = "",
    no: Boolean = true,
) {
    val kb = LocalKbTheme.current
    Sheet(modifier.padding(horizontal = 20.dp, vertical = 8.dp).widthIn(max = 420.dp)) {
        Column(Modifier.padding(16.dp)) {
            Text(title, color = kb.popupText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            // What a page wrote can run to any length; the buttons stay in reach.
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                if (body.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text(body, color = kb.popupText, fontSize = 13.sp)
                }
                if (detail.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text(detail, color = kb.secondaryText, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.MiddleEllipsis)
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.align(Alignment.End), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (no) PillButton(stringResource(R.string.ime_browser_cancel)) { act(BrowserAction.AnswerCard(false)) }
                PillButton(yes, primary = true) { act(BrowserAction.AnswerCard(true)) }
            }
        }
    }
}

/** A script's question with a box for the answer, or a date box's value written out. */
@Composable
private fun PromptCard(card: BrowserCard.Prompt, typing: BrowserTextEntry?, modifier: Modifier, act: (BrowserAction) -> Unit) {
    val kb = LocalKbTheme.current
    val (name, hint) = when (card.hint) {
        PromptHint.TEXT -> null to null
        PromptHint.DATE -> R.string.ime_browser_date_title to R.string.ime_browser_date_hint
        PromptHint.TIME -> R.string.ime_browser_time_title to R.string.ime_browser_time_hint
        PromptHint.DATE_TIME -> R.string.ime_browser_date_time_title to R.string.ime_browser_date_time_hint
        PromptHint.MONTH -> R.string.ime_browser_month_title to R.string.ime_browser_month_hint
        PromptHint.WEEK -> R.string.ime_browser_week_title to R.string.ime_browser_week_hint
        PromptHint.COLOR -> R.string.ime_browser_color_title to R.string.ime_browser_color_hint
    }
    Sheet(modifier.padding(horizontal = 20.dp, vertical = 8.dp).widthIn(max = 420.dp)) {
        Column(Modifier.padding(14.dp)) {
            Text(
                if (name != null) card.text.ifEmpty { stringResource(name) } else stringResource(R.string.ime_browser_asks, hostName(card.host)),
                color = kb.popupText,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (name == null && card.text.isNotEmpty()) {
                Text(
                    card.text,
                    color = kb.popupText,
                    fontSize = 13.sp,
                    modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(top = 4.dp),
                )
            }
            Spacer(Modifier.height(8.dp))
            PanelField(
                query = typing?.text.orEmpty(),
                placeholder = hint?.let { stringResource(it) }.orEmpty(),
                active = typing != null,
                textColor = kb.popupText,
                placeholderColor = kb.secondaryText,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))
            Row(Modifier.align(Alignment.End), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillButton(stringResource(R.string.ime_browser_cancel)) { act(BrowserAction.AnswerCard(false)) }
                PillButton(stringResource(R.string.ime_browser_ok), primary = true) { act(BrowserAction.AnswerCard(true)) }
            }
        }
    }
}

/** A drop-down list of the page's. */
@Composable
private fun ChoicesCard(card: BrowserCard.Choices, modifier: Modifier, act: (BrowserAction) -> Unit) {
    val kb = LocalKbTheme.current
    Sheet(modifier.padding(horizontal = 20.dp, vertical = 8.dp).widthIn(max = 420.dp)) {
        Text(
            card.title.ifEmpty { stringResource(if (card.multiple) R.string.ime_browser_pick_several else R.string.ime_browser_pick_one) },
            color = kb.popupText,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
        )
        LazyColumn(Modifier.weight(1f, fill = false).fillMaxWidth()) {
            items(card.choices, key = PageChoice::index) { choice ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable(enabled = choice.enabled) { act(BrowserAction.PickChoice(choice.index)) }
                        .heightIn(min = 42.dp)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        choice.label,
                        color = (if (choice.selected) kb.accent else kb.popupText).copy(alpha = if (choice.enabled) 1f else 0.4f),
                        fontSize = 14.sp,
                        modifier = Modifier.weight(1f),
                    )
                    if (choice.selected) Icon(Icons.Outlined.Check, contentDescription = null, tint = kb.accent, modifier = Modifier.size(18.dp))
                }
            }
        }
        if (card.multiple) {
            Row(Modifier.align(Alignment.End).padding(horizontal = 12.dp, vertical = 8.dp)) {
                PillButton(stringResource(R.string.ime_browser_done), primary = true) { act(BrowserAction.AnswerCard(true)) }
            }
        }
    }
}

/** A link held down: where it goes, and what to do with it. */
@Composable
private fun LinkCard(card: BrowserCard.Link, modifier: Modifier, act: (BrowserAction) -> Unit) {
    val kb = LocalKbTheme.current
    Sheet(modifier.padding(horizontal = 20.dp, vertical = 8.dp).widthIn(max = 420.dp)) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical = 6.dp)) {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 6.dp)) {
                if (card.text.isNotEmpty() && !card.picture) {
                    Text(card.text, color = kb.popupText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(BrowserAddress.shown(card.url), color = kb.secondaryText, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            MenuLine(Icons.Outlined.Add, stringResource(R.string.ime_browser_link_new_tab)) { act(BrowserAction.LinkTo(LinkUse.NEW_TAB)) }
            MenuLine(Icons.Outlined.VisibilityOff, stringResource(R.string.ime_browser_link_incognito)) { act(BrowserAction.LinkTo(LinkUse.INCOGNITO_TAB)) }
            MenuLine(Icons.Outlined.ContentCopy, stringResource(R.string.ime_browser_link_copy)) { act(BrowserAction.LinkTo(LinkUse.COPY)) }
            MenuLine(Icons.AutoMirrored.Outlined.Input, stringResource(R.string.ime_browser_link_insert)) { act(BrowserAction.LinkTo(LinkUse.INSERT)) }
            // A picture's own lines (Telegram 17609); with no link round it, the lines above are already its.
            if (card.image != null) {
                if (card.image != card.url) {
                    MenuLine(Icons.Outlined.Image, stringResource(R.string.ime_browser_image_new_tab)) { act(BrowserAction.LinkTo(LinkUse.IMAGE_TAB)) }
                    MenuLine(Icons.Outlined.ContentCopy, stringResource(R.string.ime_browser_image_copy)) { act(BrowserAction.LinkTo(LinkUse.IMAGE_COPY)) }
                }
                MenuLine(Icons.Outlined.Share, stringResource(R.string.ime_browser_image_share)) { act(BrowserAction.LinkTo(LinkUse.IMAGE_SHARE)) }
                MenuLine(Icons.Outlined.Download, stringResource(R.string.ime_browser_image_save)) { act(BrowserAction.LinkTo(LinkUse.IMAGE_OUTSIDE)) }
            }
        }
    }
}

/** A short line over the bottom bar, gone by itself or with a tap. */
@Composable
internal fun NoticePill(notice: BrowserNotice?, modifier: Modifier, onDismiss: () -> Unit) {
    val kb = LocalKbTheme.current
    val time = if (kb.reduceMotion) 0 else 150
    AnimatedVisibility(visible = notice != null, enter = fadeIn(tween(time)), exit = fadeOut(tween(time)), modifier = modifier) {
        // The words stay for the fade that takes them away.
        var last by remember { mutableStateOf(notice) }
        if (notice != null) last = notice
        val shape = RoundedCornerShape(50)
        Text(
            last?.let { stringResource(it.words) }.orEmpty(),
            color = kb.popupText,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .clip(shape)
                .background(kb.popup.copy(alpha = 1f))
                .chipBorder(kb, shape)
                .clickable(onClick = onDismiss)
                .padding(horizontal = 14.dp, vertical = 7.dp),
        )
    }
}

private val BrowserNotice.words: Int
    get() = when (this) {
        BrowserNotice.LINK_COPIED -> R.string.ime_browser_notice_link_copied
        BrowserNotice.TEXT_COPIED -> R.string.ime_browser_notice_text_copied
        BrowserNotice.BOOKMARKED -> R.string.ime_browser_notice_bookmarked
        BrowserNotice.BOOKMARK_REMOVED -> R.string.ime_browser_notice_bookmark_removed
        BrowserNotice.TAB_LIMIT -> R.string.ime_browser_notice_tab_limit
        BrowserNotice.NO_APP -> R.string.ime_browser_notice_no_app
        BrowserNotice.LINK_REFUSED -> R.string.ime_browser_notice_link_refused
        BrowserNotice.PERMISSION_REFUSED -> R.string.ime_browser_notice_permission
        BrowserNotice.LOCATION_REFUSED -> R.string.ime_browser_notice_location
        BrowserNotice.NO_UPLOADS -> R.string.ime_browser_notice_no_uploads
        BrowserNotice.NO_FILE_LINK -> R.string.ime_browser_notice_no_file_link
        BrowserNotice.LOGIN_REFUSED -> R.string.ime_browser_notice_login_refused
        BrowserNotice.NO_INCOGNITO -> R.string.ime_browser_notice_no_incognito
        BrowserNotice.FRAME_TEXT -> R.string.ime_browser_notice_frame_text
        BrowserNotice.CLEARED -> R.string.ime_browser_notice_cleared
        BrowserNotice.BAD_VALUE -> R.string.ime_browser_notice_bad_value
    }
