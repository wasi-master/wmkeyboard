package com.wasimaster.wmkeyboard.ime.ui.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.common.R as CommonR
import com.wasimaster.wmkeyboard.core.icons.symbols.automirrored.outlined.ArrowBack
import com.wasimaster.wmkeyboard.core.icons.symbols.automirrored.outlined.KeyboardArrowLeft
import com.wasimaster.wmkeyboard.core.icons.symbols.automirrored.outlined.KeyboardArrowRight
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.CloudOff
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.DataSaverOn
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.EditNote
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.ErrorOutline
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.History
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.OpenInNew
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.VisibilityOff
import com.wasimaster.wmkeyboard.core.netlog.OfflineBuild
import com.wasimaster.wmkeyboard.core.theme.FrostSurface
import com.wasimaster.wmkeyboard.core.tools.calendar.OnThisDay
import com.wasimaster.wmkeyboard.core.tools.calendar.OnThisDayClient
import com.wasimaster.wmkeyboard.core.tools.calendar.OnThisDayEvent
import com.wasimaster.wmkeyboard.ime.FocusRegion
import com.wasimaster.wmkeyboard.ime.KeyboardUiState
import com.wasimaster.wmkeyboard.ime.PanelMode
import com.wasimaster.wmkeyboard.ime.R
import com.wasimaster.wmkeyboard.ime.calendar.CalendarAction
import com.wasimaster.wmkeyboard.ime.calendar.OnThisDayHeld
import com.wasimaster.wmkeyboard.ime.calendar.OnThisDayUi
import com.wasimaster.wmkeyboard.ime.ui.LocalKbTheme
import com.wasimaster.wmkeyboard.ime.ui.LocalKeyPressFeedback
import com.wasimaster.wmkeyboard.ime.ui.PanelFocusTarget
import com.wasimaster.wmkeyboard.ime.ui.cardShape
import com.wasimaster.wmkeyboard.ime.ui.chipBorder
import com.wasimaster.wmkeyboard.ime.ui.clock.EmptyState
import com.wasimaster.wmkeyboard.ime.ui.clock.PillButton
import com.wasimaster.wmkeyboard.ime.ui.focusRing
import com.wasimaster.wmkeyboard.ime.ui.frostGlass
import com.wasimaster.wmkeyboard.ime.ui.kit.PanelHeaderButton
import com.wasimaster.wmkeyboard.ime.ui.kit.PanelHeaderGap
import com.wasimaster.wmkeyboard.ime.ui.kit.PanelHeaderLead

/**
 * What opens the selected day's "On this day" (#1589), or null while it is
 * off. The offline build could never fetch it, so it has no button there.
 */
internal fun onThisDayAction(state: KeyboardUiState, act: (CalendarAction) -> Unit): (() -> Unit)? =
    if (state.settings.calendarTool.onThisDay && !OfflineBuild.isThisBuild) {
        { act(CalendarAction.OnThisDayOpen) }
    } else {
        null
    }

/**
 * The button on the selected day. Only plain layouts inside: the agenda,
 * which has it under its open day, asks for the day's intrinsic height
 * (#1599).
 */
@Composable
internal fun OnThisDayPill(onClick: () -> Unit, modifier: Modifier = Modifier) {
    PillButton(stringResource(R.string.ime_calendar_otd_title), modifier, icon = Icons.Outlined.History, height = 28.dp, onClick = onClick)
}

/** Back to the calendar, the day, and the days beside it. */
@Composable
internal fun RowScope.OnThisDayHeader(shown: OnThisDayUi?, act: (CalendarAction) -> Unit) {
    val kb = LocalKbTheme.current
    PanelHeaderLead()
    PanelHeaderButton(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.ime_calendar_back_desc)) {
        act(CalendarAction.OnThisDayBack)
    }
    Spacer(Modifier.width(8.dp))
    val title = stringResource(R.string.ime_calendar_otd_title)
    val day = shown?.date?.let { remember(it) { CalendarText.dayMonth(it) } }
    Text(
        listOfNotNull(title, day).joinToString(" · "),
        color = kb.modifierKeyText,
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
    )
    PanelHeaderButton(
        Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
        stringResource(R.string.ime_calendar_previous_day_desc),
    ) { act(CalendarAction.OnThisDayStep(-1)) }
    PanelHeaderGap()
    PanelHeaderButton(
        Icons.AutoMirrored.Outlined.KeyboardArrowRight,
        stringResource(R.string.ime_calendar_next_day_desc),
    ) { act(CalendarAction.OnThisDayStep(1)) }
}

/**
 * What happened on the day in other years, newest first, with the year down
 * the side. A press opens an event's buttons under it: Insert as text, and
 * the Wikipedia articles it is about. The page the text is from and its
 * licence are named along the bottom for as long as any of it is shown.
 */
@Composable
internal fun OnThisDayFace(state: KeyboardUiState, shown: OnThisDayUi, act: (CalendarAction) -> Unit) {
    val found = shown.found
    val events = found?.events.orEmpty()
    var open by remember(shown.date, found) { mutableIntStateOf(-1) }
    val toggle: (Int) -> Unit = { open = if (open == it) -1 else it }
    PanelFocusTarget(panel = PanelMode.CALENDAR, region = FocusRegion.ACTIONS, count = 0, columns = 3) {}
    PanelFocusTarget(panel = PanelMode.CALENDAR, region = FocusRegion.RESULTS, count = events.size, columns = 1) { index ->
        if (index in events.indices) toggle(index)
    }
    val focused = state.focusedIndex(FocusRegion.RESULTS)
    when {
        found != null && events.isEmpty() -> EmptyState(
            Icons.Outlined.History,
            stringResource(R.string.ime_calendar_otd_empty_title),
            stringResource(R.string.ime_calendar_otd_empty_body),
        )
        found != null -> Column(Modifier.fillMaxSize()) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                itemsIndexed(events) { index, event ->
                    PastEvent(event, open = index == open, focused = index == focused, act = act) { toggle(index) }
                }
            }
            Credit(found, act)
        }
        shown.held != null -> HeldState(shown.held, act)
        shown.error != null -> EmptyState(
            Icons.Outlined.ErrorOutline,
            stringResource(R.string.ime_calendar_otd_error_title),
            shown.error,
            action = { RetryButton(act) },
        )
        else -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(stringResource(CommonR.string.common_loading), color = LocalKbTheme.current.secondaryText, fontSize = 13.sp)
        }
    }
}

/** Why the day was not fetched, with the way past it where there is one. */
@Composable
private fun HeldState(held: OnThisDayHeld, act: (CalendarAction) -> Unit) {
    when (held) {
        OnThisDayHeld.OFFLINE -> EmptyState(
            Icons.Outlined.CloudOff,
            stringResource(R.string.ime_calendar_otd_offline_title),
            stringResource(R.string.ime_calendar_otd_offline_body),
            action = { RetryButton(act) },
        )
        OnThisDayHeld.DATA_SAVING -> EmptyState(
            Icons.Outlined.DataSaverOn,
            stringResource(R.string.ime_calendar_otd_data_title),
            stringResource(R.string.ime_calendar_otd_data_body),
            action = {
                PillButton(stringResource(R.string.ime_invite_go_ahead), primary = true) { act(CalendarAction.OnThisDayAllowData) }
            },
        )
        OnThisDayHeld.INCOGNITO -> EmptyState(
            Icons.Outlined.VisibilityOff,
            stringResource(R.string.ime_calendar_otd_incognito_title),
            stringResource(R.string.ime_calendar_otd_incognito_body),
        )
    }
}

@Composable
private fun RetryButton(act: (CalendarAction) -> Unit) {
    PillButton(stringResource(CommonR.string.common_retry), primary = true) { act(CalendarAction.OnThisDayRetry) }
}

/** One event: its year, what happened, and while it is [open] what can be done with it. */
@Composable
private fun PastEvent(
    event: OnThisDayEvent,
    open: Boolean,
    focused: Boolean,
    act: (CalendarAction) -> Unit,
    onClick: () -> Unit,
) {
    val kb = LocalKbTheme.current
    val feedback = LocalKeyPressFeedback.current
    val context = LocalContext.current
    val shape = kb.cardShape()
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .frostGlass(kb, shape, FrostSurface.CARDS)
            .background(kb.chip.copy(alpha = kb.chip.alpha * 0.5f))
            .chipBorder(kb, shape)
            .focusRing(focused, shape)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button) {
                feedback()
                onClick()
            }
            .padding(vertical = 8.dp),
    ) {
        Row(Modifier.padding(horizontal = 10.dp)) {
            Text(
                CalendarText.pastYear(context, event.year),
                color = kb.accent,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                modifier = Modifier.widthIn(min = YEAR_WIDTH),
            )
            Spacer(Modifier.width(8.dp))
            Text(event.text, color = kb.suggestionText, fontSize = 13.sp, lineHeight = 17.sp, modifier = Modifier.weight(1f))
        }
        if (open) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(start = 10.dp, end = 10.dp, top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                EventButton(stringResource(R.string.ime_calendar_insert), Icons.Outlined.EditNote) {
                    act(CalendarAction.OnThisDayInsert(event))
                }
                for (article in event.articles) {
                    EventButton(article.title, Icons.Outlined.OpenInNew) { act(CalendarAction.OnThisDayLink(article.url)) }
                }
            }
        }
    }
}

@Composable
private fun EventButton(label: String, icon: ImageVector, onClick: () -> Unit) {
    PillButton(label, Modifier.widthIn(max = ARTICLE_WIDTH), icon = icon, height = 30.dp, onClick = onClick)
}

/** "From Wikipedia · CC BY-SA 4.0": the page the text was taken from, and the licence it is under. */
@Composable
private fun Credit(found: OnThisDay, act: (CalendarAction) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CreditLink(stringResource(R.string.ime_calendar_otd_source)) { act(CalendarAction.OnThisDayLink(found.sourceUrl)) }
        Text(" · ", color = LocalKbTheme.current.secondaryText, fontSize = 11.sp)
        CreditLink(stringResource(R.string.ime_calendar_otd_license)) { act(CalendarAction.OnThisDayLink(OnThisDayClient.LICENSE_URL)) }
    }
}

@Composable
private fun CreditLink(text: String, onClick: () -> Unit) {
    Text(
        text,
        color = LocalKbTheme.current.secondaryText,
        fontSize = 11.sp,
        textDecoration = TextDecoration.Underline,
        maxLines = 1,
        modifier = Modifier
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 5.dp),
    )
}

/** Wide enough for four digits, so the text beside them lines up down the list. */
private val YEAR_WIDTH = 36.dp

/** The most room one article's button takes; a longer title is cut short. */
private val ARTICLE_WIDTH = 220.dp
