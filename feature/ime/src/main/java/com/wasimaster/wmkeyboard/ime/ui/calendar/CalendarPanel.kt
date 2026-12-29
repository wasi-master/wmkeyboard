package com.wasimaster.wmkeyboard.ime.ui.calendar

import android.text.format.DateFormat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.DrawStyle
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wasimaster.wmkeyboard.core.icons.IconSlots
import com.wasimaster.wmkeyboard.core.icons.symbols.automirrored.outlined.ArrowBack
import com.wasimaster.wmkeyboard.core.icons.symbols.automirrored.outlined.KeyboardArrowLeft
import com.wasimaster.wmkeyboard.core.icons.symbols.automirrored.outlined.KeyboardArrowRight
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Add
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Today
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.ArrowDropDown
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.CalendarMonth
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Delete
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Edit
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.EditNote
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Event
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.EventRepeat
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Group
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.LocationOn
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Notes
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Notifications
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.OpenInNew
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Public
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.ViewAgenda
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.ViewDay
import com.wasimaster.wmkeyboard.core.settings.ToolbarTool
import com.wasimaster.wmkeyboard.core.theme.FrostSurface
import com.wasimaster.wmkeyboard.core.tools.AltCalendar
import com.wasimaster.wmkeyboard.core.tools.AltCalendars
import com.wasimaster.wmkeyboard.core.tools.CalendarSystems
import com.wasimaster.wmkeyboard.core.tools.DeviceCalendarEvent
import com.wasimaster.wmkeyboard.core.tools.StoredEvent
import com.wasimaster.wmkeyboard.core.tools.calendar.EditScope
import com.wasimaster.wmkeyboard.core.tools.calendar.EventDate
import com.wasimaster.wmkeyboard.core.tools.calendar.EventTimes
import com.wasimaster.wmkeyboard.core.tools.calendar.RRule
import com.wasimaster.wmkeyboard.core.tools.weekStartDay
import com.wasimaster.wmkeyboard.core.ui.pluralStringResource
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.ime.FocusRegion
import com.wasimaster.wmkeyboard.ime.KeyboardUiState
import com.wasimaster.wmkeyboard.ime.PanelMode
import com.wasimaster.wmkeyboard.ime.PermissionBars
import com.wasimaster.wmkeyboard.ime.R
import com.wasimaster.wmkeyboard.ime.calendar.CalendarAction
import com.wasimaster.wmkeyboard.ime.calendar.CalendarCallbacks
import com.wasimaster.wmkeyboard.ime.calendar.CalendarError
import com.wasimaster.wmkeyboard.ime.calendar.CalendarTextEntry
import com.wasimaster.wmkeyboard.ime.calendar.CalendarTextField
import com.wasimaster.wmkeyboard.ime.calendar.CalendarUi
import com.wasimaster.wmkeyboard.ime.calendar.CalendarUndo
import com.wasimaster.wmkeyboard.ime.calendar.CalendarView
import com.wasimaster.wmkeyboard.ime.calendar.DayLine
import com.wasimaster.wmkeyboard.ime.calendar.EventWeatherChip
import com.wasimaster.wmkeyboard.ime.calendar.HolidayMark
import com.wasimaster.wmkeyboard.ime.calendar.weatherKey
import com.wasimaster.wmkeyboard.ime.calendar.ScopePrompt
import com.wasimaster.wmkeyboard.ime.ui.FullBleedTool
import com.wasimaster.wmkeyboard.ime.ui.IconHint
import com.wasimaster.wmkeyboard.ime.ui.LocalKbTheme
import com.wasimaster.wmkeyboard.ime.ui.LocalKeyPressFeedback
import com.wasimaster.wmkeyboard.ime.ui.MotionCrossfade
import com.wasimaster.wmkeyboard.ime.ui.PanelFocusTarget
import com.wasimaster.wmkeyboard.ime.ui.PanelUndoBar
import com.wasimaster.wmkeyboard.ime.ui.ToolCircle
import com.wasimaster.wmkeyboard.ime.ui.ToolPanelChip
import com.wasimaster.wmkeyboard.ime.ui.blockTouches
import com.wasimaster.wmkeyboard.ime.ui.cardShape
import com.wasimaster.wmkeyboard.ime.ui.chipBorder
import com.wasimaster.wmkeyboard.ime.ui.chipShape
import com.wasimaster.wmkeyboard.ime.ui.clock.Banner
import com.wasimaster.wmkeyboard.ime.ui.clock.EmptyState
import com.wasimaster.wmkeyboard.ime.ui.clock.PillButton
import com.wasimaster.wmkeyboard.ime.ui.clock.PermissionBanner
import com.wasimaster.wmkeyboard.ime.ui.clock.RoundButton
import com.wasimaster.wmkeyboard.ime.ui.clock.clockChip
import com.wasimaster.wmkeyboard.ime.ui.clock.permissionBarQuiet
import com.wasimaster.wmkeyboard.ime.ui.focusRing
import com.wasimaster.wmkeyboard.ime.ui.frostGlass
import com.wasimaster.wmkeyboard.ime.ui.kit.ActionBar
import com.wasimaster.wmkeyboard.ime.ui.kit.KitAction
import com.wasimaster.wmkeyboard.ime.ui.kit.LocalPanelHeader
import com.wasimaster.wmkeyboard.ime.ui.kit.PanelField
import com.wasimaster.wmkeyboard.ime.ui.kit.PanelHeaderButton
import com.wasimaster.wmkeyboard.ime.ui.kit.PanelHeaderGap
import com.wasimaster.wmkeyboard.ime.ui.kit.PanelHeaderLead
import com.wasimaster.wmkeyboard.ime.ui.kit.PanelMetrics
import com.wasimaster.wmkeyboard.ime.ui.kit.SegmentedPill
import com.wasimaster.wmkeyboard.ime.ui.kit.kitSpringBouncy
import com.wasimaster.wmkeyboard.ime.ui.kit.kitSpringGentle
import com.wasimaster.wmkeyboard.ime.ui.kit.panelHeaderField
import com.wasimaster.wmkeyboard.ime.ui.kit.panelTabHeight
import com.wasimaster.wmkeyboard.ime.ui.kit.popIn
import com.wasimaster.wmkeyboard.ime.ui.kit.pressScale
import com.wasimaster.wmkeyboard.ime.ui.maxContrastOn
import com.wasimaster.wmkeyboard.ime.ui.swipeTabs
import java.text.DateFormatSymbols
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.launch

/**
 * The Calendar tool in the revamped panel language: the month as a grid with
 * an accent disc that springs between days and the day's events as a
 * carousel of tinted cards under it, the same month as an agenda down a day
 * rail, an event's own card with the ways to act on it along the bottom, and
 * the composer as a tray of chips that fill in. The state is
 * [com.wasimaster.wmkeyboard.ime.calendar.CalendarController]'s; this file
 * only draws it. Month or agenda is the panel's own choice, not the
 * controller's: both are the controller's `MONTH` view.
 *
 * While the keys type into the composer the panel folds down over them, as
 * the Clock's does, and the header becomes the text box.
 */
@Composable
internal fun CalendarPanel(
    state: KeyboardUiState,
    callbacks: CalendarCallbacks,
    onClose: () -> Unit,
) {
    val kb = LocalKbTheme.current
    val ui by callbacks.state.collectAsState()
    val act = callbacks.onAction
    val typing = state.calendarText
    val reduce = state.settings.reduceMotion
    val animate = kb.motion.any && !reduce
    val local = remember { CalendarPanelLocal() }
    val face = when {
        ui.view == CalendarView.COMPOSE -> Face.COMPOSE
        ui.view == CalendarView.DETAIL -> Face.DETAIL
        ui.view == CalendarView.INVITE -> Face.INVITE
        ui.view == CalendarView.ON_THIS_DAY -> Face.ON_THIS_DAY
        else -> local.face
    }
    // The faces with rows of their own publish the ring's targets; anywhere
    // else they are published empty, so a count left from the grid never steers it.
    if (typing != null || face == Face.COMPOSE || face == Face.DETAIL || face == Face.INVITE) {
        PanelFocusTarget(panel = PanelMode.CALENDAR, region = FocusRegion.ACTIONS, count = 0, columns = 3) {}
        PanelFocusTarget(panel = PanelMode.CALENDAR, region = FocusRegion.RESULTS, count = 0, columns = 7) {}
    }
    val weekStartSetting = state.settings.calendarTool.weekStart
    val weekStart = remember(weekStartSetting) { weekStartDay(weekStartSetting) }
    CompositionLocalProvider(LocalCalendarWeekStart provides weekStart) {
        FullBleedTool(
            state = state,
            title = "",
            onClose = onClose,
            // Grown a little, as the clock is: the month grid, the day's line and
            // its cards do not fit the key rows' height at cells one can tap.
            extraHeight = CalendarExtraHeight,
            compact = typing != null,
            compactHeight = 150.dp,
            headerActions = {
                when {
                    typing != null -> TypingHeader(typing, act)
                    face == Face.COMPOSE -> ComposeHeader(ui, act)
                    face == Face.DETAIL -> DetailHeader(ui, act)
                    face == Face.INVITE -> InviteHeader(act)
                    face == Face.ON_THIS_DAY -> OnThisDayHeader(ui.onThisDay, act)
                    else -> MonthHeader(state, ui, local, act)
                }
            },
        ) {
            Box(Modifier.fillMaxSize()) {
                if (typing != null) {
                    TypingBody(ui, typing, act)
                } else {
                    // With the setting on (#1445) a sideways swipe across a face
                    // moves to the view beside it, in the header pill's order,
                    // and the header's arrows step the date instead.
                    val order = pickedFaces(state.settings.calendarTool.agendaInMiddle)
                    val viewSwipe: ((Int) -> Unit)? = if (state.settings.calendarTool.swipeChangesView) {
                        { step ->
                            val at = order.indexOf(local.face)
                            val next = (at + step).coerceIn(0, order.lastIndex)
                            if (at >= 0 && next != at) local.face = order[next]
                        }
                    } else {
                        null
                    }
                    CompositionLocalProvider(LocalCalendarViewSwipe provides viewSwipe) {
                        MotionCrossfade(
                            target = face,
                            animate = kb.motion.panels && !reduce,
                            modifier = Modifier.fillMaxSize(),
                            label = "calendar-face",
                        ) { shown ->
                            Box(Modifier.fillMaxSize().blockTouches(shown != face)) {
                                when (shown) {
                                    Face.MONTH -> MonthFace(state, ui, animate, act)
                                    Face.AGENDA -> AgendaFace(state, ui, animate, act)
                                    Face.DAY -> DayFace(state, ui, act)
                                    Face.DETAIL -> ui.detail?.let { EventSheet(it, ui, animate, act) }
                                    Face.COMPOSE -> ui.draft?.let { CalendarComposer(it, ui, act) }
                                    Face.INVITE -> ui.invite?.let { InviteFace(it, ui, animate, act) }
                                    Face.ON_THIS_DAY -> ui.onThisDay?.let { OnThisDayFace(state, it, act) }
                                }
                            }
                        }
                    }
                    if (local.monthPicker && (face == Face.MONTH || face == Face.AGENDA || face == Face.DAY)) {
                        MonthPicker(ui, animate, onPick = { act(CalendarAction.Month(it)) }) { local.monthPicker = false }
                    }
                }
                ui.scopePrompt?.let {
                    ScopeSheet(it, animate, act, Modifier.align(Alignment.BottomCenter))
                }
                val undo = ui.undo
                PanelUndoBar(
                    text = undo?.let { undoText(it) }.orEmpty(),
                    visible = undo != null && typing == null,
                    key = undo,
                    reduceMotion = reduce,
                    onUndo = { act(CalendarAction.Undo) },
                    onDismiss = { act(CalendarAction.UndoDismiss) },
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
        }
    }
}

/**
 * The day every week in the tool starts on (#1717), 0 = Sunday to
 * 6 = Saturday: the month grid's, the composer's small months' and the
 * repeat editor's weekday row.
 */
internal val LocalCalendarWeekStart = compositionLocalOf { 0 }

/** What the panel shows: the controller's view, split where the panel adds a face of its own. */
private enum class Face { MONTH, DAY, AGENDA, DETAIL, COMPOSE, INVITE, ON_THIS_DAY }

/**
 * The faces the header's pill picks between, in its order: Month, Day,
 * Agenda, or with Agenda in the middle (#1445) Month, Agenda, Day. A swipe
 * between views walks the same order.
 */
private fun pickedFaces(agendaInMiddle: Boolean): List<Face> =
    if (agendaInMiddle) listOf(Face.MONTH, Face.AGENDA, Face.DAY) else listOf(Face.MONTH, Face.DAY, Face.AGENDA)

/**
 * Set while a sideways swipe across the month, day or agenda changes the view
 * (#1445): called with -1 for the view before and 1 for the one after. Null,
 * the default, leaves the swipe stepping the date.
 */
private val LocalCalendarViewSwipe = compositionLocalOf<((Int) -> Unit)?> { null }

/**
 * A sideways swipe across a face: [step] with -1 or 1 to move the date, or,
 * with swipes set to change the view (#1445), to the view beside instead.
 */
internal fun Modifier.calendarSwipe(step: (Int) -> Unit): Modifier = composed {
    val viewSwipe = LocalCalendarViewSwipe.current
    swipeTabs(index = 1, count = 3) {
        val dir = if (it == 0) -1 else 1
        if (viewSwipe != null) viewSwipe(dir) else step(dir)
    }
}

/** The panel's own state, which the controller has no reason to carry. */
private class CalendarPanelLocal {
    /** The month as a grid, the selected day as a timeline (#1210), or the month as a list down a day rail. */
    var face by mutableStateOf(Face.MONTH)

    /** The month picker dropped from the header's title. */
    var monthPicker by mutableStateOf(false)
}

@Composable
private fun undoText(undo: CalendarUndo): String = stringResource(
    when (undo.kind) {
        CalendarUndo.Kind.ADDED -> R.string.ime_calendar_undo_added
        CalendarUndo.Kind.CHANGED -> R.string.ime_calendar_undo_changed
        CalendarUndo.Kind.DELETED -> R.string.ime_calendar_undo_deleted
    },
)

@Composable
internal fun errorText(error: CalendarError): String = stringResource(
    when (error) {
        CalendarError.END_BEFORE_START -> R.string.ime_calendar_error_end
        CalendarError.NO_CALENDAR -> R.string.ime_calendar_error_no_calendar
        CalendarError.NO_ACCESS -> R.string.ime_calendar_error_no_access
        CalendarError.WRITE_FAILED -> R.string.ime_calendar_error_failed
        CalendarError.NO_APP -> R.string.ime_calendar_error_no_app
    },
)

// ---- Headers ----------------------------------------------------------------

/**
 * The month and year as the title, which drops a month picker; Today as a
 * chip; the views on one switch ([monthHeaderFit] says how it is drawn); a
 * new event and the settings as round buttons. The ring's three ACTIONS slots
 * are previous month, Today and next month, as they were: the first and last
 * light the title, since the arrows are now a swipe across the grid.
 */
@Composable
private fun RowScope.MonthHeader(state: KeyboardUiState, ui: CalendarUi, local: CalendarPanelLocal, act: (CalendarAction) -> Unit) {
    val focusedAction = state.focusedIndex(FocusRegion.ACTIONS)
    val tool = state.settings.calendarTool
    val order = pickedFaces(tool.agendaInMiddle)
    // The date a step moves: a day on the day's timeline, a month elsewhere (#1445).
    val stepDate: (Int) -> Unit = { by ->
        if (local.face == Face.DAY) act(CalendarAction.SelectDay(ui.selected.plusDays(by.toLong())))
        else act(CalendarAction.Month(by))
    }
    // What the back button, the pop-out button and the two at the end leave.
    BoxWithConstraints(Modifier.weight(1f)) {
        val gap = LocalPanelHeader.current.crowdedGap
        val title = monthTitle(ui, room = maxWidth - TITLE_CHROME - PanelMetrics.HeaderControlSmall - gap, gap = gap, swipes = tool.swipeChangesView)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            MonthTitle(title.text, tool.swipeChangesView, focusedAction == 0 || focusedAction == 2, local, stepDate)
            val onToday = ui.selected == ui.today && ui.shownYear == ui.today.year && ui.shownMonth == ui.today.month
            // A glyph, not a word: the header has five things in it and the month's
            // name was the one being cut short.
            PanelHeaderButton(
                Icons.Outlined.Today,
                stringResource(R.string.ime_calendar_today_label),
                primary = onToday,
                crowded = true,
                focused = focusedAction == 1,
            ) { act(CalendarAction.Today) }
            PanelHeaderGap(crowded = true)
            if (tool.swipeChangesView) {
                // The view is a swipe away (#1445), so the pill's room goes to arrows
                // that step the date: a month, or a day on the day's timeline.
                val day = local.face == Face.DAY
                PanelHeaderButton(
                    Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                    stringResource(if (day) R.string.ime_calendar_previous_day_desc else R.string.ime_calendar_previous_month_desc),
                    crowded = true,
                ) { stepDate(-1) }
                PanelHeaderGap(crowded = true)
                PanelHeaderButton(
                    Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                    stringResource(if (day) R.string.ime_calendar_next_day_desc else R.string.ime_calendar_next_month_desc),
                    crowded = true,
                ) { stepDate(1) }
            } else {
                ViewSwitch(title.switch, order, local)
            }
        }
    }
    PanelHeaderGap(crowded = true)
    PanelHeaderButton(Icons.Outlined.Add, stringResource(R.string.ime_calendar_new_event), primary = true, crowded = true) {
        act(CalendarAction.NewEvent())
    }
    PanelHeaderGap(crowded = true)
    ToolCircle(
        slot = IconSlots.forTool(ToolbarTool.SETTINGS),
        description = stringResource(R.string.ime_calendar_settings_desc),
        active = false,
    ) { act(CalendarAction.OpenSettings) }
}

/** The month at the header's start, with the arrow that says it opens the month picker. */
@Composable
private fun RowScope.MonthTitle(label: String, swipes: Boolean, focused: Boolean, local: CalendarPanelLocal, stepDate: (Int) -> Unit) {
    val kb = LocalKbTheme.current
    val feedback = LocalKeyPressFeedback.current
    val shape = kb.chipShape()
    Row(
        Modifier
            .weight(1f)
            .padding(start = 2.dp)
            .clip(shape)
            .focusRing(focused, shape)
            // With swipes changing the view, a swipe along the date still steps it (#1445).
            .swipeTabs(index = 1, count = 3, enabled = swipes) { stepDate(if (it == 0) -1 else 1) }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                feedback()
                local.monthPicker = !local.monthPicker
            }
            // Nothing at the end, where the arrow has room of its own. All of
            // this beside the name itself is TITLE_CHROME.
            .padding(start = 6.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            color = kb.modifierKeyText,
            fontSize = TITLE_SIZE,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        Icon(
            Icons.Outlined.ArrowDropDown,
            contentDescription = stringResource(R.string.ime_calendar_pick_month_desc),
            tint = kb.toolbarIcon,
            modifier = Modifier
                .size(18.dp)
                .rotate(if (local.monthPicker) 180f else 0f),
        )
    }
}

/** How the header draws the switch between the views: words, a glyph for each, or one button for the next view. */
internal enum class ViewSwitchForm { WORDS, ICONS, NEXT }

/** What the header's month and view switch come to: [year] is whether the month keeps its year. */
internal data class MonthHeaderFit(val switch: ViewSwitchForm, val year: Boolean)

/**
 * Divides [room] between the month and the view switch beside it. The switch
 * gives way first, from words to glyphs, then the year, and last the glyphs
 * for one button, so the month is the one thing never cut: in words the
 * switch left a phone 393 dp wide room for "…" alone.
 *
 * [full] and [short] are the month with and without its year; [words],
 * [icons] and [next] are the switch in each [ViewSwitchForm].
 */
internal fun monthHeaderFit(room: Dp, full: Dp, short: Dp, words: Dp, icons: Dp, next: Dp): MonthHeaderFit = when {
    room - words >= full -> MonthHeaderFit(ViewSwitchForm.WORDS, year = true)
    room - icons >= full -> MonthHeaderFit(ViewSwitchForm.ICONS, year = true)
    room - icons >= short -> MonthHeaderFit(ViewSwitchForm.ICONS, year = false)
    else -> MonthHeaderFit(ViewSwitchForm.NEXT, year = room - next >= full)
}

/** The header's month as it is written, and the view switch that fits beside it. */
private class MonthTitleText(val text: String, val switch: ViewSwitchForm)

/** Measures the shown month for [room], the width it shares with what steps or switches the view. */
@Composable
private fun monthTitle(ui: CalendarUi, room: Dp, gap: Dp, swipes: Boolean): MonthTitleText {
    val full = remember(ui.shownYear, ui.shownMonth) { CalendarText.monthShort(ui.shownYear, ui.shownMonth) }
    val short = remember(ui.shownMonth) { monthAlone(ui.shownMonth) }
    val measurer = rememberTextMeasurer(cacheSize = 2)
    val style = LocalTextStyle.current.merge(TextStyle(fontSize = TITLE_SIZE, fontWeight = FontWeight.SemiBold))
    val density = LocalDensity.current
    return remember(full, short, room, gap, swipes, style, density, measurer) {
        // A dp over, so rounding never costs the last letter.
        fun widthOf(text: String): Dp = with(density) { measurer.measure(text, style, maxLines = 1).size.width.toDp() } + 1.dp
        val button = PanelMetrics.HeaderControlSmall
        val arrows = button * 2 + gap
        val fit = monthHeaderFit(
            room = room,
            full = widthOf(full),
            short = widthOf(short),
            words = if (swipes) arrows else VIEW_SEGMENT * PICKED_FACES,
            icons = if (swipes) arrows else VIEW_ICON * PICKED_FACES,
            next = if (swipes) arrows else button,
        )
        MonthTitleText(if (fit.year) full else short, fit.switch)
    }
}

/** "Oct": the month with no year, for a header too narrow for both. */
private fun monthAlone(month: Int): String {
    val locale = Locale.getDefault()
    return SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, "LLL"), locale)
        .apply { timeZone = TimeZone.getTimeZone("UTC") }
        .format(Date(EventTimes.millis(EventDate(2000, month, 1), 0, TimeZone.getTimeZone("UTC"))))
}

/** Picks between [order]'s views, drawn as [form] says. */
@Composable
private fun ViewSwitch(form: ViewSwitchForm, order: List<Face>, local: CalendarPanelLocal) {
    val at = order.indexOf(local.face).coerceAtLeast(0)
    when (form) {
        ViewSwitchForm.WORDS -> SegmentedPill(
            labels = order.map { viewName(it) },
            selected = at,
            onSelect = { local.face = order[it] },
            segmentWidth = VIEW_SEGMENT,
            height = panelTabHeight(),
        )
        ViewSwitchForm.ICONS -> ViewIcons(order, at) { local.face = order[it] }
        ViewSwitchForm.NEXT -> {
            val next = order[(at + 1) % order.size]
            PanelHeaderButton(viewIcon(next), viewName(next), crowded = true) { local.face = next }
        }
    }
}

/** [SegmentedPill] with a glyph for each view in place of its name, which TalkBack and a hold still say. */
@Composable
private fun ViewIcons(order: List<Face>, at: Int, onSelect: (Int) -> Unit) {
    val kb = LocalKbTheme.current
    val feedback = LocalKeyPressFeedback.current
    val shape = kb.chipShape()
    val offset by animateDpAsState(
        targetValue = VIEW_ICON * at,
        animationSpec = if (kb.reduceMotion) tween(0) else tween(VIEW_SLIDE_MS),
        label = "calendar-view",
    )
    Box(
        Modifier
            .height(panelTabHeight())
            .width(VIEW_ICON * order.size)
            .clip(shape)
            .frostGlass(kb, shape, FrostSurface.CHIPS)
            .background(kb.chip)
            .chipBorder(kb, shape),
    ) {
        Box(
            Modifier
                .offset(x = offset)
                .width(VIEW_ICON)
                .fillMaxHeight()
                .padding(2.dp)
                .clip(shape)
                .background(kb.chipActive),
        )
        Row(Modifier.fillMaxSize()) {
            order.forEachIndexed { i, face ->
                val name = viewName(face)
                IconHint(name) {
                    Box(
                        Modifier
                            .width(VIEW_ICON)
                            .fillMaxHeight()
                            .semantics { selected = i == at }
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Tab) {
                                feedback()
                                onSelect(i)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            viewIcon(face),
                            contentDescription = name,
                            tint = if (i == at) kb.chipActiveText else kb.chipText,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun viewName(face: Face): String = stringResource(
    when (face) {
        Face.DAY -> R.string.ime_calendar_view_day
        Face.AGENDA -> R.string.ime_calendar_view_agenda
        else -> R.string.ime_calendar_view_month
    },
)

private fun viewIcon(face: Face): ImageVector = when (face) {
    Face.DAY -> Icons.Outlined.ViewDay
    Face.AGENDA -> Icons.Outlined.ViewAgenda
    else -> Icons.Outlined.CalendarMonth
}

/** Back to the month, and the calendar the open event is in. */
@Composable
private fun RowScope.DetailHeader(ui: CalendarUi, act: (CalendarAction) -> Unit) {
    val kb = LocalKbTheme.current
    PanelHeaderLead()
    PanelHeaderButton(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.ime_calendar_back_desc)) {
        act(CalendarAction.CloseDetail)
    }
    val event = ui.detail
    if (event != null && event.calendarName.isNotBlank()) {
        Spacer(Modifier.width(8.dp))
        ColorDot(event.color)
        Text(
            event.calendarName,
            color = kb.secondaryText,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
    Spacer(Modifier.weight(1f))
}

/** What the composer is for, and Cancel; Save lives on the bar along the bottom. */
@Composable
private fun RowScope.ComposeHeader(ui: CalendarUi, act: (CalendarAction) -> Unit) {
    val kb = LocalKbTheme.current
    Text(
        stringResource(if (ui.editing) R.string.ime_calendar_edit_event else R.string.ime_calendar_new_event),
        color = kb.modifierKeyText,
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        modifier = Modifier
            .weight(1f)
            .padding(start = PanelMetrics.TitleInset),
    )
    PillButton(stringResource(R.string.ime_calendar_cancel), height = panelTabHeight()) { act(CalendarAction.CancelCompose) }
    PanelHeaderGap()
}

/** While the keys type into the composer, the header is the text box and a Done. */
@Composable
private fun RowScope.TypingHeader(entry: CalendarTextEntry, act: (CalendarAction) -> Unit) {
    val kb = LocalKbTheme.current
    val placeholder = stringResource(
        when (entry.field) {
            CalendarTextField.TITLE -> R.string.ime_calendar_title_hint
            CalendarTextField.LOCATION -> R.string.ime_calendar_location_hint
            CalendarTextField.NOTES -> if (entry.invite) R.string.ime_invite_about_hint else R.string.ime_calendar_notes_hint
            CalendarTextField.GUEST -> R.string.ime_calendar_guest_hint
        },
    )
    PanelField(
        query = entry.text,
        placeholder = placeholder,
        active = true,
        textColor = kb.suggestionText,
        placeholderColor = kb.secondaryText,
        modifier = panelHeaderField(),
        icon = fieldIcon(entry.field),
    )
    PillButton(stringResource(R.string.ime_calendar_done), primary = true, height = panelTabHeight()) { act(CalendarAction.TextDone) }
    PanelHeaderGap()
}

private fun fieldIcon(field: CalendarTextField): ImageVector = when (field) {
    CalendarTextField.TITLE -> Icons.Outlined.Event
    CalendarTextField.LOCATION -> Icons.Outlined.LocationOn
    CalendarTextField.NOTES -> Icons.Outlined.Notes
    CalendarTextField.GUEST -> Icons.Outlined.Group
}

/**
 * What the folded panel shows while the keys type: contacts to pick as a
 * guest, or the draft's preview so the user keeps their bearings.
 */
@Composable
private fun TypingBody(ui: CalendarUi, entry: CalendarTextEntry, act: (CalendarAction) -> Unit) {
    val kb = LocalKbTheme.current
    if (entry.invite) {
        ui.invite?.let { InviteTypingPreview(it, ui.hour24) }
        return
    }
    val draft = ui.draft ?: return
    if (entry.field == CalendarTextField.GUEST) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            items(ui.guestSuggestions, key = { it.email }) { g ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clockChip(shape = kb.cardShape())
                        .clickable { act(CalendarAction.AddGuest(g)) }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(g.label, color = kb.suggestionText, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (g.name.isNotBlank()) {
                            Text(g.email, color = kb.secondaryText, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Icon(Icons.Outlined.Add, contentDescription = null, tint = kb.accent, modifier = Modifier.size(18.dp))
                }
            }
            if (ui.guestSuggestions.isEmpty()) {
                item {
                    GuestChips(draft.guests, act)
                    if (!ui.contactsAllowed) {
                        Text(
                            stringResource(R.string.ime_calendar_contacts_action),
                            color = kb.accent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .padding(top = 6.dp)
                                .clickable { act(CalendarAction.AskContacts) },
                        )
                    }
                }
            }
        }
        return
    }
    Box(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp)) {
        DraftPreview(draft, ui, animate = false, onTitle = null)
    }
}

// ---- Month ----------------------------------------------------------------

/**
 * The month: the weekday initials, the grid with a disc on the selected day
 * that springs to the next one tapped, a dot under every day with something
 * on (or its events' names, where the cells are tall enough), today outlined,
 * and under it the selected day in words and its events as a carousel of
 * cards, or a list of them on a whole screen. A swipe across the grid slides
 * to the month beside. A press selects a day; a long press starts an event on it.
 */
@Composable
private fun MonthFace(state: KeyboardUiState, ui: CalendarUi, animate: Boolean, act: (CalendarAction) -> Unit) {
    val kb = LocalKbTheme.current
    val shownYear = ui.shownYear
    val shownMonth = ui.shownMonth
    val tool = state.settings.calendarTool
    val altCalendars = listOf(tool.altOne, tool.altTwo).filter { it != AltCalendar.NONE }.distinct()
    val cellCalendar = altCalendars.firstOrNull { it.hasDayLabel }
    val hijriAdjust = tool.hijriAdjustDays
    val daysInMonth = CalendarSystems.gregorianMonthLength(shownYear, shownMonth)
    val spanLabel = remember(shownYear, shownMonth, altCalendars, hijriAdjust) {
        altCalendars
            .map { AltCalendars.monthSpan(it, shownYear, shownMonth, hijriAdjust) }
            .filter { it.isNotEmpty() }
            .joinToString("  ·  ")
    }

    // Ring regions: three fixed ACTIONS slots (Today no-ops while already on
    // today, rather than renumbering next); the day grid is seven columns, so
    // Up/Down walk weeks the way the eye does.
    PanelFocusTarget(panel = PanelMode.CALENDAR, region = FocusRegion.ACTIONS, count = 3, columns = 3) { index ->
        when (index) {
            0 -> act(CalendarAction.Month(-1))
            1 -> act(CalendarAction.Today)
            2 -> act(CalendarAction.Month(1))
        }
    }
    PanelFocusTarget(panel = PanelMode.CALENDAR, region = FocusRegion.RESULTS, count = daysInMonth, columns = 7) { index ->
        val day = index + 1
        if (day in 1..daysInMonth) act(CalendarAction.SelectDay(EventDate(shownYear, shownMonth, day)))
    }
    val focusedDay = state.focusedIndex(FocusRegion.RESULTS)?.plus(1)

    BoxWithConstraints(Modifier.fillMaxSize()) {
        // A whole screen of it (the home screen's icon, a tall floating panel):
        // the grid stops growing and the day's events get a list (#1571).
        val roomy = maxHeight >= ROOMY_HEIGHT
        Column(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp, vertical = 2.dp),
        ) {
            if (ui.resumable && ui.draft != null) {
                Banner(
                    stringResource(R.string.ime_calendar_resume_draft, ui.draft.title.ifBlank { stringResource(R.string.ime_calendar_untitled) }),
                    stringResource(R.string.ime_calendar_resume_action),
                ) { act(CalendarAction.ResumeDraft) }
                Spacer(Modifier.height(4.dp))
            }
            if (spanLabel.isNotEmpty()) {
                Text(
                    spanLabel,
                    color = kb.toolbarIcon,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            val weekStart = LocalCalendarWeekStart.current
            WeekdayRow(tool.weekend.days, weekStart)
            MonthGrid(
                ui = ui,
                weekStart = weekStart,
                cellCalendar = cellCalendar,
                hijriAdjust = hijriAdjust,
                focusedDay = focusedDay,
                titles = tool.monthTitles,
                animate = animate,
                act = act,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .calendarSwipe { act(CalendarAction.Month(it)) },
            )
            if (tool.monthHolidays) MonthHolidays(ui, act)
            DaySummary(ui, altCalendars, hijriAdjust, onThisDayAction(state, act))
            if (roomy) {
                DayList(
                    ui,
                    animate,
                    act,
                    Modifier
                        .fillMaxWidth()
                        .weight(DAY_LIST_WEIGHT),
                )
            } else {
                DayCards(ui, animate, act, Modifier.fillMaxWidth())
            }
        }
    }
}

/**
 * The shown month's holidays as a row of chips under the grid (#1716), the
 * selected day's lit; a press selects the day, so its card comes up below.
 * Nothing at all in a month without one.
 */
@Composable
private fun MonthHolidays(ui: CalendarUi, act: (CalendarAction) -> Unit) {
    val year = ui.shownYear
    val month = ui.shownMonth
    val days = remember(ui.holidays, year, month) {
        ui.holidays.entries
            .filter { it.key.year == year && it.key.month == month }
            .sortedBy { it.key.day }
            .map { it.key to it.value }
    }
    if (days.isEmpty()) return
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        items(days, key = { it.first.day }) { (day, marks) ->
            MonthHolidayChip(day.day, marks, selected = day == ui.selected) { act(CalendarAction.SelectDay(day)) }
        }
    }
}

/** The weekday initials from [weekStart] on (#1717), the weekend's in the accent. */
@Composable
private fun WeekdayRow(weekend: Set<Int>, weekStart: Int) {
    val kb = LocalKbTheme.current
    val initials = stringArrayResource(R.array.ime_calendar_weekday_initials)
    Row(Modifier.fillMaxWidth()) {
        for (column in 0 until 7) {
            val day = (weekStart + column) % 7
            Text(
                initials[day],
                color = if (day in weekend) kb.accent else kb.toolbarIcon,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/**
 * The grid for the shown month, sliding sideways to the next when the month
 * changes: forward slides in from the right, back from the left. Drawn
 * straight with motion off.
 */
@Composable
private fun MonthGrid(
    ui: CalendarUi,
    weekStart: Int,
    cellCalendar: AltCalendar?,
    hijriAdjust: Int,
    focusedDay: Int?,
    titles: Boolean,
    animate: Boolean,
    act: (CalendarAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val monthIndex = ui.shownYear * 12 + (ui.shownMonth - 1)
    if (!animate) {
        Box(modifier) { MonthCells(ui.shownYear, ui.shownMonth, ui, weekStart, cellCalendar, hijriAdjust, focusedDay, titles, animate, act) }
        return
    }
    AnimatedContent(
        targetState = monthIndex,
        modifier = modifier,
        transitionSpec = {
            val forward = targetState > initialState
            (slideInHorizontally(tween(MONTH_MS)) { if (forward) it / 4 else -it / 4 } + fadeIn(tween(MONTH_MS))) togetherWith
                (slideOutHorizontally(tween(MONTH_MS)) { if (forward) -it / 4 else it / 4 } + fadeOut(tween(MONTH_MS / 2)))
        },
        label = "calendar-month",
    ) { index ->
        // From the index, not the state: the month on its way out keeps its own days.
        MonthCells(Math.floorDiv(index, 12), Math.floorMod(index, 12) + 1, ui, weekStart, cellCalendar, hijriAdjust, focusedDay, titles, animate, act)
    }
}

@Composable
private fun MonthCells(
    year: Int,
    month: Int,
    ui: CalendarUi,
    weekStart: Int,
    cellCalendar: AltCalendar?,
    hijriAdjust: Int,
    focusedDay: Int?,
    titles: Boolean,
    animate: Boolean,
    act: (CalendarAction) -> Unit,
) {
    val kb = LocalKbTheme.current
    val today = ui.today
    val selected = ui.selected
    // The column the 1st falls in, counted from the week's first day (#1717).
    val firstDow = Math.floorMod(CalendarSystems.dayOfWeek(CalendarSystems.gregorianToJdn(year, month, 1)) - weekStart, 7)
    val daysInMonth = CalendarSystems.gregorianMonthLength(year, month)
    val weeks = (firstDow + daysInMonth + 6) / 7
    val current = year == ui.shownYear && month == ui.shownMonth
    val selectedHere = current && selected.year == year && selected.month == month
    // The selected day's own events colour its dots; every other busy day gets the accent.
    val selectedDots = remember(ui.dayEvents, kb.accent) {
        ui.dayEvents.orEmpty().take(MAX_DOTS).map { if (it.color != 0) Color(it.color) else kb.accent }.ifEmpty { listOf(kb.accent) }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val cellW = maxWidth / 7
        val cellH = maxHeight / weeks
        // A cell tall enough names its events under the number (#1790); one the
        // height of a row of keys has room for the number and its dots.
        val lineHeight = with(LocalDensity.current) { TITLE_LINE.toDp() } + TITLE_GAP
        val lines = if (titles) ((cellH - NUMBER_HEIGHT - TITLE_GAP) / lineHeight).toInt().coerceIn(0, MAX_TITLES) else 0
        val numberH = if (lines > 0) NUMBER_HEIGHT else cellH
        val index = if (selectedHere) firstDow + selected.day - 1 else -1
        SelectedDisc(cellW, cellH, numberH, col = index % 7, row = index / 7, visible = index >= 0, wide = cellCalendar != null, animate = animate)
        Column(Modifier.fillMaxSize()) {
            for (week in 0 until weeks) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f),
                ) {
                    for (dow in 0 until 7) {
                        val day = week * 7 + dow - firstDow + 1
                        if (day < 1 || day > daysInMonth) {
                            Spacer(Modifier.weight(1f))
                        } else {
                            val isSelected = selectedHere && selected.day == day
                            val busy = current && day in ui.busyDays
                            DayCell(
                                day = day,
                                isToday = today.year == year && today.month == month && today.day == day,
                                isSelected = isSelected,
                                dots = if (!busy || lines > 0) emptyList() else if (isSelected) selectedDots else listOf(kb.accent),
                                dotInset = dotInset(cellH),
                                numberHeight = numberH.takeIf { lines > 0 },
                                titles = if (current && lines > 0) ui.dayLines[day].orEmpty() else emptyList(),
                                maxTitles = lines,
                                focused = current && day == focusedDay,
                                altDay = cellCalendar?.let { AltCalendars.dayLabel(it, year, month, day, hijriAdjust) },
                                holidays = ui.holidaysOn(EventDate(year, month, day)),
                                animate = animate,
                                onClick = { act(CalendarAction.SelectDay(EventDate(year, month, day))) },
                                onLongClick = { act(CalendarAction.NewEvent(EventDate(year, month, day))) },
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * The accent disc under the selected day. It springs from the day it was on
 * to the one tapped, grows in when the selection enters the shown month and
 * shrinks away when it leaves; with motion off it is simply where it should
 * be. Its position and size are read in the draw alone, so a frame of the
 * spring redraws the disc and not the grid. [wide] is for a day with a second
 * calendar's number beside its own; see [drawDayMark].
 */
@Composable
private fun SelectedDisc(cellW: Dp, cellH: Dp, numberH: Dp, col: Int, row: Int, visible: Boolean, wide: Boolean, animate: Boolean) {
    val kb = LocalKbTheme.current
    val density = LocalDensity.current
    val target = with(density) {
        if (visible) Offset((cellW * col + cellW / 2).toPx(), (cellH * row + numberH / 2).toPx()) else Offset.Unspecified
    }
    val pos = remember { Animatable(if (target.isSpecified) target else Offset.Zero, Offset.VectorConverter) }
    val appear = remember { Animatable(if (visible) 1f else 0f) }
    LaunchedEffect(target, visible, animate) {
        if (!animate) {
            if (target.isSpecified) pos.snapTo(target)
            appear.snapTo(if (visible) 1f else 0f)
            return@LaunchedEffect
        }
        if (!visible) {
            appear.animateTo(0f, kitSpringGentle())
            return@LaunchedEffect
        }
        // Arriving from off the month: grow in place rather than fly from a stale spot.
        if (appear.value < 0.05f) pos.snapTo(target)
        launch { appear.animateTo(1f, kitSpringBouncy()) }
        pos.animateTo(target, kitSpringGentle())
    }
    val radius = ((minOf(cellW, numberH) - DISC_INSET) / 2).coerceAtLeast(8.dp)
    val halfWidth = with(density) { dayMarkHalfWidth(radius.toPx(), cellW.toPx(), wide) }
    val accent = kb.accent
    Canvas(Modifier.fillMaxSize()) {
        val a = appear.value.coerceIn(0f, 1f)
        if (a <= 0f) return@Canvas
        val grown = 0.85f + 0.15f * a
        // The cells are laid out from the right in a right to left language, and a canvas is not.
        val at = pos.value
        val x = if (layoutDirection == LayoutDirection.Rtl) size.width - at.x else at.x
        drawDayMark(accent.copy(alpha = accent.alpha * a), radius.toPx() * grown, halfWidth * grown, Offset(x, at.y))
    }
}

/**
 * Half the width of the mark behind a day, in pixels: a circle of [radius],
 * or [wide], room for a second calendar's number too, as far as the
 * [cellWidth] allows. That number ran out through the circle's side.
 */
private fun Density.dayMarkHalfWidth(radius: Float, cellWidth: Float, wide: Boolean): Float =
    if (wide) minOf(MARK_WIDTH.toPx(), cellWidth - DISC_INSET.toPx()).div(2f).coerceAtLeast(radius) else radius

/**
 * How far a day's dots stay from the bottom of its cell, [height] tall. Less
 * in a short one, a month with a row of holidays under it, where they
 * touched the number.
 */
private fun dotInset(height: Dp): Dp = ((height - 17.dp) / 2).coerceIn(1.dp, 3.dp)

/** The selected day's disc or today's ring round [at]: a circle, drawn out to [halfWidth] each side where that is more. */
private fun DrawScope.drawDayMark(color: Color, radius: Float, halfWidth: Float, at: Offset, style: DrawStyle = Fill) {
    drawRoundRect(
        color,
        topLeft = Offset(at.x - halfWidth, at.y - radius),
        size = Size(halfWidth * 2f, radius * 2f),
        cornerRadius = CornerRadius(radius),
        style = style,
    )
}

/**
 * One day: its number (with the alternate calendar's beside it), today as a
 * thin accent ring, the dots of what is on under it. The selected day's disc
 * is drawn by [SelectedDisc] behind the whole grid, so the cell only changes
 * its ink.
 *
 * With a [numberHeight] the number keeps to that much of the top and [titles]
 * follow under it, [maxTitles] lines at most (#1790).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RowScope.DayCell(
    day: Int,
    isToday: Boolean,
    isSelected: Boolean,
    dots: List<Color>,
    dotInset: Dp,
    numberHeight: Dp?,
    titles: List<DayLine>,
    maxTitles: Int,
    focused: Boolean,
    altDay: String?,
    holidays: List<HolidayMark>,
    animate: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val kb = LocalKbTheme.current
    val feedback = LocalKeyPressFeedback.current
    val source = remember { MutableInteractionSource() }
    val accent = kb.accent
    val inset = DISC_INSET
    val publicHoliday = holidays.any { it.public }
    val ink = when {
        isSelected -> maxContrastOn(accent)
        isToday -> accent
        else -> kb.modifierKeyText
    }
    Column(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .pressScale(source, animate)
            .focusRing(focused, if (numberHeight == null) CircleShape else kb.cardShape())
            .semantics { if (holidays.isNotEmpty()) stateDescription = holidays.joinToString { it.name } }
            .combinedClickable(
                interactionSource = source,
                indication = null,
                onClick = {
                    feedback()
                    onClick()
                },
                onLongClick = onLongClick,
            ),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .then(if (numberHeight == null) Modifier.fillMaxHeight() else Modifier.height(numberHeight))
                .drawBehind {
                    val r = (size.minDimension - inset.toPx()) / 2f
                    val halfWidth = dayMarkHalfWidth(r, size.width, wide = altDay != null)
                    if (isToday && !isSelected) drawDayMark(accent, r, halfWidth, center, Stroke(1.5.dp.toPx()))
                    // Off the mark's corner, which a second number moves out.
                    if (holidays.isNotEmpty()) translate(left = halfWidth - r) { drawHolidayMark(publicHoliday, accent, r) }
                },
            contentAlignment = Alignment.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    day.toString(),
                    color = ink,
                    fontSize = 11.sp,
                    fontWeight = if (isToday || isSelected) FontWeight.Bold else FontWeight.Normal,
                )
                if (altDay != null) {
                    Text(
                        altDay,
                        color = if (isSelected) ink.copy(alpha = 0.75f) else kb.toolbarIcon,
                        fontSize = 8.sp,
                        maxLines = 1,
                        modifier = Modifier.padding(start = 2.dp),
                    )
                }
            }
            if (dots.isNotEmpty()) {
                Row(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = dotInset),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    for (c in dots) {
                        Box(
                            Modifier
                                .size(3.dp)
                                .clip(CircleShape)
                                .background(if (isSelected) ink else c),
                        )
                    }
                }
            }
        }
        if (titles.isNotEmpty()) DayTitles(titles, maxTitles)
    }
}

/** A day's events by name in its cell, each on its calendar's colour; the last line counts what did not fit. */
@Composable
private fun DayTitles(titles: List<DayLine>, max: Int) {
    val kb = LocalKbTheme.current
    val height = with(LocalDensity.current) { TITLE_LINE.toDp() }
    // With one line the first event's name says more than a count would.
    val shown = if (titles.size <= max || max == 1) titles.take(max) else titles.take(max - 1)
    Column(Modifier.padding(horizontal = 1.dp), verticalArrangement = Arrangement.spacedBy(TITLE_GAP)) {
        for (line in shown) {
            val colour = if (line.color != 0) Color(line.color) else kb.accent
            Text(
                line.title,
                color = kb.suggestionText,
                fontSize = 9.sp,
                lineHeight = TITLE_LINE,
                maxLines = 1,
                softWrap = false,
                // Cut mid-letter rather than at dots: a cell holds seven letters or so.
                overflow = TextOverflow.Clip,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(height)
                    .clip(RoundedCornerShape(3.dp))
                    .background(colour.copy(alpha = TITLE_TINT))
                    .padding(horizontal = 2.dp),
            )
        }
        if (shown.size < titles.size && max > 1) {
            Text(
                "+${titles.size - shown.size}",
                color = kb.secondaryText,
                fontSize = 9.sp,
                lineHeight = TITLE_LINE,
                maxLines = 1,
                modifier = Modifier
                    .height(height)
                    .padding(horizontal = 2.dp),
            )
        }
    }
}

/**
 * The selected day in words: its date and how far off on one line, the
 * alternate calendars under. [onThisDay] puts its button at the end (#1589),
 * on every day alike, so the grid above keeps its height from one to the next.
 */
@Composable
internal fun DaySummary(
    ui: CalendarUi,
    altCalendars: List<AltCalendar>,
    hijriAdjust: Int,
    onThisDay: (() -> Unit)? = null,
) {
    val kb = LocalKbTheme.current
    val selected = ui.selected
    val dateText = remember(selected) { CalendarText.longDate(selected) }
    val relativeText = relativeDayText(ui.today, selected)
    val altText = remember(selected, altCalendars, hijriAdjust) {
        altCalendars
            .map { AltCalendars.fullDate(it, selected.year, selected.month, selected.day, hijriAdjust) }
            .filter { it.isNotEmpty() }
            .joinToString(" · ")
    }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                "$dateText · $relativeText",
                color = kb.modifierKeyText,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (altText.isNotEmpty()) {
                Text(altText, color = kb.secondaryText, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (onThisDay != null) OnThisDayPill(onThisDay, Modifier.padding(start = 6.dp))
    }
}

/** "Today", "Tomorrow", "in 3 days", "2 days ago". */
@Composable
private fun relativeDayText(today: EventDate, date: EventDate): String {
    val days = today.daysUntil(date).toInt()
    return when {
        days == 0 -> stringResource(R.string.ime_calendar_today_label)
        days == 1 -> stringResource(R.string.ime_calendar_tomorrow_label)
        days == -1 -> stringResource(R.string.ime_calendar_yesterday_label)
        days > 0 -> pluralStringResource(R.plurals.ime_calendar_in_days_info, days, days)
        else -> pluralStringResource(R.plurals.ime_calendar_days_ago_info, -days, -days)
    }
}

/**
 * The selected day's events as a carousel of tinted cards, popping in one
 * after another whenever the day changes; the prompt for calendar access
 * until it is granted; a quiet line and a way to add one when the day is
 * clear. A press opens the event.
 */
@Composable
private fun DayCards(ui: CalendarUi, animate: Boolean, act: (CalendarAction) -> Unit, modifier: Modifier = Modifier) {
    val kb = LocalKbTheme.current
    // One card for all the day's holidays (#1589), ahead of its events. It
    // needs no calendar access, so it shows beside the prompt for that too.
    val holidays = ui.holidaysOn(ui.selected)
    Box(modifier.height(CARD_ROW_HEIGHT), contentAlignment = Alignment.CenterStart) {
        if (!ui.canRead) {
            // "Don't ask again" (#1718) leaves the holidays and nothing else.
            val quiet = permissionBarQuiet(PermissionBars.CALENDAR_READ)
            if (holidays.isEmpty()) {
                PermissionBanner(
                    PermissionBars.CALENDAR_READ,
                    stringResource(R.string.ime_calendar_permission_info),
                    stringResource(R.string.ime_calendar_allow_action),
                ) { act(CalendarAction.AskRead) }
            } else if (quiet) {
                HolidayCard(holidays, Modifier.width(CARD_WIDTH).height(CARD_HEIGHT))
            } else {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    HolidayCard(holidays, Modifier.weight(1f).height(CARD_HEIGHT))
                    Spacer(Modifier.width(6.dp))
                    PillButton(stringResource(R.string.ime_calendar_allow_action), height = 28.dp) { act(CalendarAction.AskRead) }
                }
            }
            return@Box
        }
        val list = ui.dayEvents
        when {
            list == null && holidays.isEmpty() -> Unit
            list == null -> HolidayCard(holidays, Modifier.width(CARD_WIDTH).height(CARD_HEIGHT))
            // A free day shows its weather every few hours, to plan it by (#1368).
            list.isEmpty() && ui.dayForecast != null -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (holidays.isNotEmpty()) {
                    // The header's + still starts an event; the two need the pill's room.
                    HolidayCard(holidays, Modifier.weight(1f).height(CARD_HEIGHT))
                    Spacer(Modifier.width(6.dp))
                }
                DayForecastStrip(ui.dayForecast, ui.hour24, Modifier.weight(1f)) { act(CalendarAction.OpenDayWeather) }
                if (holidays.isEmpty()) {
                    Spacer(Modifier.width(6.dp))
                    PillButton(stringResource(R.string.ime_calendar_new_event), icon = Icons.Outlined.Add, height = 28.dp) {
                        act(CalendarAction.NewEvent())
                    }
                }
            }
            list.isEmpty() -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (holidays.isEmpty()) {
                    Text(
                        stringResource(R.string.ime_calendar_no_events_empty),
                        color = kb.secondaryText,
                        fontSize = 12.sp,
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    HolidayCard(holidays, Modifier.weight(1f).height(CARD_HEIGHT))
                    Spacer(Modifier.width(6.dp))
                }
                PillButton(stringResource(R.string.ime_calendar_new_event), icon = Icons.Outlined.Add, height = 28.dp) {
                    act(CalendarAction.NewEvent())
                }
            }
            else -> LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(end = 4.dp),
            ) {
                if (holidays.isNotEmpty()) {
                    item { HolidayCard(holidays, Modifier.width(CARD_WIDTH).height(CARD_HEIGHT)) }
                }
                // No key: EVENT_ID repeats across the instances of a recurring
                // event, and duplicate keys are a crash rather than a glitch.
                itemsIndexed(list) { i, event ->
                    EventCard(
                        event = event,
                        hour24 = ui.hour24,
                        animate = animate,
                        modifier = Modifier
                            .width(CARD_WIDTH)
                            .popIn(i.coerceAtMost(MAX_STAGGER), animate, key = ui.selected),
                        weather = ui.weather[weatherKey(event)],
                        onWeather = { act(CalendarAction.OpenWeather(event)) },
                    ) { act(CalendarAction.OpenEvent(event)) }
                }
            }
        }
    }
}

/**
 * The selected day's events down the page, where the panel has a whole screen
 * (#1571): the carousel's cards at the full width. A day with nothing on, or
 * no access yet, shows what the carousel shows for it.
 */
@Composable
private fun DayList(ui: CalendarUi, animate: Boolean, act: (CalendarAction) -> Unit, modifier: Modifier = Modifier) {
    val events = ui.dayEvents
    if (!ui.canRead || events.isNullOrEmpty()) {
        Box(modifier) { DayCards(ui, animate, act, Modifier.fillMaxWidth()) }
        return
    }
    val holidays = ui.holidaysOn(ui.selected)
    LazyColumn(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        contentPadding = PaddingValues(top = 4.dp, bottom = 8.dp),
    ) {
        if (holidays.isNotEmpty()) {
            item { HolidayCard(holidays, Modifier.fillMaxWidth().height(CARD_HEIGHT)) }
        }
        // No key, as in the carousel: an id repeats across a series' instances.
        itemsIndexed(events) { i, event ->
            EventCard(
                event = event,
                hour24 = ui.hour24,
                animate = animate,
                modifier = Modifier
                    .fillMaxWidth()
                    .popIn(i.coerceAtMost(MAX_STAGGER), animate, key = ui.selected),
                weather = ui.weather[weatherKey(event)],
                onWeather = { act(CalendarAction.OpenWeather(event)) },
            ) { act(CalendarAction.OpenEvent(event)) }
        }
    }
}

/**
 * One event as a card tinted with its calendar's colour: the time (or an
 * all-day badge) with the weather and the repeat mark, the title, and the
 * place. Squashes while pressed.
 */
@Composable
internal fun EventCard(
    event: DeviceCalendarEvent,
    hour24: Boolean,
    animate: Boolean,
    modifier: Modifier = Modifier,
    /** The forecast for the event's hour and place (#1212); null draws none. */
    weather: EventWeatherChip? = null,
    onWeather: () -> Unit = {},
    onClick: () -> Unit,
) {
    val kb = LocalKbTheme.current
    val feedback = LocalKeyPressFeedback.current
    val colour = if (event.color != 0) Color(event.color) else kb.accent
    val shape = kb.cardShape()
    val source = remember { MutableInteractionSource() }
    Column(
        modifier
            .height(CARD_HEIGHT)
            .pressScale(source, animate)
            .clip(shape)
            .frostGlass(kb, shape, FrostSurface.CARDS)
            .background(kb.chip.copy(alpha = kb.chip.alpha * 0.75f))
            .background(colour.copy(alpha = TINT_ALPHA))
            .chipBorder(kb, shape)
            .drawBehind { drawRect(colour, size = Size(STRIPE.toPx(), size.height)) }
            .clickable(interactionSource = source, indication = null) {
                feedback()
                onClick()
            }
            .padding(start = 11.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalArrangement = Arrangement.spacedBy(1.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // The whole of the row the badges leave: beside a spacer of the same
            // weight the time got half of it, and "9:00 – 10:30 AM" was cut.
            Box(
                Modifier
                    .weight(1f)
                    .padding(end = 4.dp),
            ) {
                if (event.allDay) {
                    AllDayBadge(colour)
                } else {
                    Text(
                        eventTimeText(event, hour24),
                        color = kb.secondaryText,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (weather != null) EventWeatherBadge(weather, onWeather)
            if (event.recurring) {
                Icon(Icons.Outlined.EventRepeat, contentDescription = null, tint = kb.secondaryText, modifier = Modifier.size(12.dp))
            }
        }
        Text(
            event.title.ifBlank { stringResource(R.string.ime_calendar_untitled) },
            color = kb.suggestionText,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        val place = event.location?.takeIf { it.isNotBlank() }
        if (place != null) {
            Text(place, color = kb.secondaryText, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/**
 * A day with nothing on, every few hours (#1368): "6 AM ☀️ 18°  9 AM ⛅ 21° …"
 * at the Weather tool's place. A tap opens the Weather panel on the day.
 *
 * A plain row that scrolls, not a LazyRow: the agenda asks each day for its
 * intrinsic height, to run the rail down beside it, and a lazy list throws
 * when it is asked. Opening the agenda on a free day took the keyboard down
 * with it (#1599). There are only ever a few hours to draw.
 */
@Composable
internal fun DayForecastStrip(
    forecast: com.wasimaster.wmkeyboard.ime.calendar.DayForecastUi,
    hour24: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val kb = LocalKbTheme.current
    val feedback = LocalKeyPressFeedback.current
    val zone = remember { java.util.TimeZone.getDefault() }
    val description = stringResource(R.string.ime_calendar_day_forecast_desc, com.wasimaster.wmkeyboard.ime.ui.forecastPlaceLabel(forecast.place))
    Row(
        modifier = modifier
            .clip(kb.cardShape())
            .semantics { contentDescription = description }
            .clickable {
                feedback()
                onClick()
            }
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 4.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        forecast.hours.forEach { hour ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    CalendarText.time(com.wasimaster.wmkeyboard.core.tools.calendar.EventTimes.minuteOfDay(hour.timeMillis, zone), hour24),
                    color = kb.secondaryText,
                    fontSize = 10.sp,
                    maxLines = 1,
                )
                Text(forecast.label(hour), color = kb.suggestionText, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                if (hour.precipProbabilityPercent > 0) {
                    Text("☔ ${hour.precipProbabilityPercent}%", color = kb.secondaryText, fontSize = 9.sp, maxLines = 1)
                }
            }
        }
    }
}

/**
 * "⛅ 21°" on an event card: the forecast for the event's hour where it is
 * (#1212). A tap opens the Weather panel on that day's hours.
 */
@Composable
internal fun EventWeatherBadge(weather: EventWeatherChip, onClick: () -> Unit) {
    val kb = LocalKbTheme.current
    val feedback = LocalKeyPressFeedback.current
    val conditions = stringResource(com.wasimaster.wmkeyboard.core.tools.WeatherClient.describeRes(weather.weatherCode))
    val unit = if (weather.fahrenheit) "°F" else "°C"
    val description = stringResource(
        R.string.ime_calendar_weather_desc,
        conditions,
        "${weather.temperature}$unit",
        com.wasimaster.wmkeyboard.ime.ui.forecastPlaceLabel(weather.place),
    )
    Row(
        Modifier
            .padding(end = 4.dp)
            .clip(CircleShape)
            .semantics(mergeDescendants = true) {
                contentDescription = description
                role = Role.Button
            }
            .clickable {
                feedback()
                onClick()
            }
            .padding(horizontal = 4.dp, vertical = 1.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(weather.emoji, fontSize = 11.sp, maxLines = 1)
        Spacer(Modifier.width(2.dp))
        Text(
            "${weather.temperature}°",
            color = kb.secondaryText,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

/** "Partly cloudy · 30% rain · Dhaka" beside the detail sheet's weather (#1368). */
@Composable
private fun detailWeatherText(weather: EventWeatherChip): String = listOfNotNull(
    stringResource(com.wasimaster.wmkeyboard.core.tools.WeatherClient.describeRes(weather.weatherCode)),
    weather.precipProbabilityPercent.takeIf { it >= 0 }?.let { stringResource(R.string.ime_calendar_weather_rain, it) },
    com.wasimaster.wmkeyboard.ime.ui.forecastPlaceLabel(weather.place),
).joinToString(" · ")

/** "9:00 – 10:00 AM", the start and end of a timed event on the device's clock. */
private fun eventTimeText(event: DeviceCalendarEvent, hour24: Boolean): String {
    val zone = TimeZone.getDefault()
    val start = CalendarText.time(EventTimes.minuteOfDay(event.begin, zone), hour24)
    if (event.end <= event.begin) return start
    val end = CalendarText.time(EventTimes.minuteOfDay(event.end, zone), hour24)
    return "$start – $end"
}

/** A small "All day" pill in the event's colour. */
@Composable
internal fun AllDayBadge(colour: Color) {
    val kb = LocalKbTheme.current
    Box(
        Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(colour.copy(alpha = 0.28f))
            .padding(horizontal = 6.dp, vertical = 1.dp),
    ) {
        Text(
            stringResource(R.string.ime_calendar_all_day_label),
            color = kb.suggestionText,
            fontSize = 9.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.4.sp,
            maxLines = 1,
        )
    }
}

/** A calendar's colour as a small dot, the accent where it has none. */
@Composable
internal fun ColorDot(color: Int, size: Dp = 10.dp) {
    val kb = LocalKbTheme.current
    Box(
        Modifier
            .padding(end = 8.dp)
            .size(size)
            .clip(CircleShape)
            .background(if (color != 0) Color(color) else kb.accent),
    )
}

// ---- Month picker -----------------------------------------------------------

/**
 * Dropped from the header's title: the year with arrows either side and the
 * twelve months as chips, the shown one filled and this month in the accent.
 * A pick moves the controller by the difference in months, so the busy days
 * reload as they do for a swipe. A tap outside puts it away.
 */
@Composable
private fun MonthPicker(ui: CalendarUi, animate: Boolean, onPick: (Int) -> Unit, onDismiss: () -> Unit) {
    val kb = LocalKbTheme.current
    val feedback = LocalKeyPressFeedback.current
    var year by remember(ui.shownYear) { mutableIntStateOf(ui.shownYear) }
    val names = remember { DateFormatSymbols.getInstance().shortMonths.take(12) }
    val shape = kb.cardShape()
    Box(
        Modifier
            .fillMaxSize()
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
    ) {
        Column(
            Modifier
                .align(Alignment.TopCenter)
                .padding(horizontal = 12.dp, vertical = 4.dp)
                .fillMaxWidth()
                .popIn(0, animate)
                .clip(shape)
                .frostGlass(kb, shape, FrostSurface.CARDS)
                .background(kb.chip)
                .chipBorder(kb, shape)
                // Taps on the card are the card's, not the scrim's.
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RoundButton(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, stringResource(R.string.ime_calendar_previous_year_desc), size = 28.dp) { year-- }
                Text(
                    year.toString(),
                    color = kb.suggestionText,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
                RoundButton(Icons.AutoMirrored.Outlined.KeyboardArrowRight, stringResource(R.string.ime_calendar_next_year_desc), size = 28.dp) { year++ }
            }
            for (row in 0 until 3) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (c in 0 until 4) {
                        val m = row * 4 + c + 1
                        val on = year == ui.shownYear && m == ui.shownMonth
                        val now = year == ui.today.year && m == ui.today.month
                        Box(
                            Modifier
                                .weight(1f)
                                .height(28.dp)
                                .clockChip(selected = on)
                                .clickable {
                                    feedback()
                                    onPick((year * 12 + m) - (ui.shownYear * 12 + ui.shownMonth))
                                    onDismiss()
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                names[m - 1],
                                color = when {
                                    on -> kb.chipActiveText
                                    now -> kb.accent
                                    else -> kb.chipText
                                },
                                fontSize = 12.sp,
                                fontWeight = if (on || now) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

// ---- Agenda -----------------------------------------------------------------

/**
 * The shown month as a list: a rail down the left with a dot and a name for
 * each day that has something on (Today, Tomorrow, or the date), the day's
 * events as cards to the right. The controller loads one day's events at a
 * time, so the open day's cards are live, days visited before keep theirs,
 * and a day not yet opened shows a quiet card that opens it. A swipe across
 * moves a month, as the grid does.
 */
@Composable
private fun AgendaFace(state: KeyboardUiState, ui: CalendarUi, animate: Boolean, act: (CalendarAction) -> Unit) {
    val kb = LocalKbTheme.current
    val year = ui.shownYear
    val month = ui.shownMonth
    val today = ui.today
    val list = ui.dayEvents
    val seen = remember { mutableStateMapOf<EventDate, List<DeviceCalendarEvent>>() }
    LaunchedEffect(ui.selected, list) { if (list != null) seen[ui.selected] = list }
    // The month's holidays (#1589) have a row each too. They are all there is
    // to list until calendar access is given.
    val days = remember(ui.busyDays, ui.selected, ui.holidays, ui.canRead, year, month, today) {
        buildList {
            (1..CalendarSystems.gregorianMonthLength(year, month))
                .map { EventDate(year, month, it) }
                .filterTo(this) { it in ui.holidays }
            if (ui.canRead) {
                ui.busyDays.forEach { add(EventDate(year, month, it)) }
                if (ui.selected.year == year && ui.selected.month == month) add(ui.selected)
                if (today.year == year && today.month == month) add(today)
            }
        }.distinct().sorted()
    }
    PanelFocusTarget(panel = PanelMode.CALENDAR, region = FocusRegion.ACTIONS, count = 3, columns = 3) { index ->
        when (index) {
            0 -> act(CalendarAction.Month(-1))
            1 -> act(CalendarAction.Today)
            2 -> act(CalendarAction.Month(1))
        }
    }
    PanelFocusTarget(panel = PanelMode.CALENDAR, region = FocusRegion.RESULTS, count = days.size, columns = 1) { index ->
        days.getOrNull(index)?.let { act(CalendarAction.SelectDay(it)) }
    }
    val focusedRow = state.focusedIndex(FocusRegion.RESULTS)
    val onThisDay = onThisDayAction(state, act)

    Box(
        Modifier
            .fillMaxSize()
            .calendarSwipe { act(CalendarAction.Month(it)) },
    ) {
        val readQuiet = permissionBarQuiet(PermissionBars.CALENDAR_READ)
        when {
            !ui.canRead && days.isEmpty() -> EmptyState(
                Icons.Outlined.Event,
                stringResource(R.string.ime_calendar_agenda_allow_title),
                stringResource(R.string.ime_calendar_permission_info),
                action = {
                    PillButton(stringResource(R.string.ime_calendar_allow_action), primary = true) { act(CalendarAction.AskRead) }
                },
            )
            days.isEmpty() -> EmptyState(
                Icons.Outlined.Event,
                stringResource(R.string.ime_calendar_agenda_empty_title),
                stringResource(R.string.ime_calendar_agenda_empty_body),
                action = {
                    PillButton(stringResource(R.string.ime_calendar_new_event), icon = Icons.Outlined.Add, primary = true) {
                        act(CalendarAction.NewEvent())
                    }
                },
            )
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 4.dp, end = 10.dp, top = 2.dp, bottom = 44.dp),
            ) {
                if (!ui.canRead && !readQuiet) {
                    item {
                        PermissionBanner(
                            PermissionBars.CALENDAR_READ,
                            stringResource(R.string.ime_calendar_permission_info),
                            stringResource(R.string.ime_calendar_allow_action),
                        ) { act(CalendarAction.AskRead) }
                        Spacer(Modifier.height(6.dp))
                    }
                }
                itemsIndexed(days, key = { _, d -> d.jdn }) { g, day ->
                    val open = day == ui.selected
                    val events = if (open) list else seen[day]
                    val holidays = ui.holidaysOn(day)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min),
                    ) {
                        AgendaRail(
                            label = when (day) {
                                today -> stringResource(R.string.ime_calendar_today_label)
                                today.plusDays(1) -> stringResource(R.string.ime_calendar_tomorrow_label)
                                today.plusDays(-1) -> stringResource(R.string.ime_calendar_yesterday_label)
                                else -> remember(day) { CalendarText.dayMonth(day) }
                            },
                            current = day == today,
                            open = open,
                            first = g == 0,
                            last = g == days.lastIndex,
                            modifier = Modifier
                                .width(RAIL_WIDTH)
                                .fillMaxHeight()
                                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                                    act(CalendarAction.SelectDay(day))
                                },
                        )
                        Column(
                            Modifier
                                .weight(1f)
                                .padding(bottom = 6.dp)
                                .focusRing(focusedRow == g, kb.cardShape()),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            holidays.forEach { mark -> HolidayLine(mark) { act(CalendarAction.SelectDay(day)) } }
                            when {
                                !ui.canRead -> Unit
                                // Listed for its holiday alone: there is nothing to open.
                                events == null && !open && holidays.isNotEmpty() && day.day !in ui.busyDays -> Unit
                                events == null && open -> Spacer(Modifier.height(CARD_HEIGHT))
                                events == null -> PeekCard(day, ui.today, animate) { act(CalendarAction.SelectDay(day)) }
                                events.isEmpty() -> Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    // The open free day's weather every few hours (#1368).
                                    val forecast = ui.dayForecast?.takeIf { open && it.day == day }
                                    if (forecast != null) {
                                        DayForecastStrip(forecast, ui.hour24, Modifier.weight(1f)) { act(CalendarAction.OpenDayWeather) }
                                    } else {
                                        Text(
                                            stringResource(R.string.ime_calendar_no_events_empty),
                                            color = kb.secondaryText,
                                            fontSize = 12.sp,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                    if (open) {
                                        PillButton(stringResource(R.string.ime_calendar_new_event), icon = Icons.Outlined.Add, height = 28.dp) {
                                            act(CalendarAction.NewEvent(day))
                                        }
                                    }
                                }
                                else -> events.forEachIndexed { i, e ->
                                    EventCard(
                                        event = e,
                                        hour24 = ui.hour24,
                                        animate = animate,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .popIn(i.coerceAtMost(MAX_STAGGER), animate, key = day),
                                        weather = ui.weather[weatherKey(e)],
                                        onWeather = { act(CalendarAction.OpenWeather(e)) },
                                    ) { act(CalendarAction.OpenEvent(e)) }
                                }
                            }
                            if (open && onThisDay != null) OnThisDayPill(onThisDay)
                        }
                    }
                }
            }
        }
    }
}

/**
 * One day on the rail: a dot (the accent for today, a ring around the open
 * day), its name under, and a line down the middle joining it to the days
 * before and after. The Notes timeline's rail, in the calendar's words.
 */
@Composable
private fun AgendaRail(label: String, current: Boolean, open: Boolean, first: Boolean, last: Boolean, modifier: Modifier = Modifier) {
    val kb = LocalKbTheme.current
    val line = kb.divider
    val dot = if (current) kb.accent else kb.secondaryText.copy(alpha = 0.5f)
    val ring = kb.accent
    Box(
        modifier.drawBehind {
            val x = size.width / 2f
            val top = if (first) RAIL_DOT_Y.toPx() else 0f
            val bottom = if (last) size.height * 0.6f else size.height + RAIL_JOIN.toPx()
            drawLine(line, Offset(x, top), Offset(x, bottom), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
            drawCircle(dot, 3.dp.toPx(), Offset(x, RAIL_DOT_Y.toPx()))
            if (open) drawCircle(ring, 6.dp.toPx(), Offset(x, RAIL_DOT_Y.toPx()), style = Stroke(1.5.dp.toPx()))
        },
    ) {
        Text(
            label.uppercase(),
            color = if (current || open) kb.accent else kb.secondaryText,
            fontSize = 8.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.4.sp,
            maxLines = 1,
            overflow = TextOverflow.Clip,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = RAIL_DOT_Y + 8.dp)
                .fillMaxWidth(),
        )
    }
}

/** A busy day the agenda has not opened yet: its date in full, and a line that a tap loads it. */
@Composable
private fun PeekCard(day: EventDate, today: EventDate, animate: Boolean, onClick: () -> Unit) {
    val kb = LocalKbTheme.current
    val feedback = LocalKeyPressFeedback.current
    val shape = kb.cardShape()
    val source = remember { MutableInteractionSource() }
    Column(
        Modifier
            .fillMaxWidth()
            .pressScale(source, animate)
            .clip(shape)
            .frostGlass(kb, shape, FrostSurface.CARDS)
            .background(kb.chip.copy(alpha = kb.chip.alpha * 0.5f))
            .chipBorder(kb, shape)
            .clickable(interactionSource = source, indication = null) {
                feedback()
                onClick()
            }
            .padding(horizontal = 11.dp, vertical = 8.dp),
    ) {
        Text(
            CalendarText.date(day, today),
            color = kb.suggestionText,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(stringResource(R.string.ime_calendar_agenda_peek), color = kb.secondaryText, fontSize = 11.sp, maxLines = 1)
    }
}

// ---- Event sheet ------------------------------------------------------------

/**
 * One event read whole: a card in its calendar's colour with the title and
 * when, then how it repeats, where, notes, guests and reminders as lines,
 * and along the bottom the ways to act on it: Edit as the pill where it can
 * be changed (else Insert as text), the rest as round buttons.
 */
@Composable
private fun EventSheet(event: StoredEvent, ui: CalendarUi, animate: Boolean, act: (CalendarAction) -> Unit) {
    val kb = LocalKbTheme.current
    val colour = if (event.color != 0) Color(event.color) else kb.accent
    val end = event.instanceEnd.takeIf { it > event.instanceBegin } ?: (event.dtEnd ?: event.instanceBegin)
    val zone = event.zone
    val start = EventDate.of(event.instanceBegin, zone)
    val shape = kb.cardShape()
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 2.dp),
    ) {
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .popIn(0, animate, key = event.id)
                    .clip(shape)
                    .frostGlass(kb, shape, FrostSurface.CARDS)
                    .background(kb.chip.copy(alpha = kb.chip.alpha * 0.75f))
                    .background(colour.copy(alpha = TINT_ALPHA))
                    .chipBorder(kb, shape)
                    .drawBehind { drawRect(colour, size = Size(STRIPE.toPx(), size.height)) }
                    .padding(start = 14.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (event.allDay) {
                        AllDayBadge(colour)
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        rangeText(event.instanceBegin, end, event.allDay, zone, ui.hour24),
                        color = kb.secondaryText,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    event.title.ifBlank { stringResource(R.string.ime_calendar_untitled) },
                    color = kb.suggestionText,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                // The weather inside the event (#1368): what its card shows, said in full.
                val weather = ui.detailWeather
                val source = ui.detailEvent
                if (weather != null && source != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        EventWeatherBadge(weather) { act(CalendarAction.OpenWeather(source)) }
                        Text(
                            detailWeatherText(weather),
                            color = kb.secondaryText,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            var line = 1
            ui.series?.let { s ->
                DetailLine(Icons.Outlined.EventRepeat, recurrenceText(RRule.decode(s.rule, start, zone), start, ui.today), index = line++, animate = animate, key = event.id)
            }
            if (event.location.isNotBlank()) DetailLine(Icons.Outlined.LocationOn, event.location, index = line++, animate = animate, key = event.id)
            if (event.notes.isNotBlank()) DetailLine(Icons.Outlined.Notes, event.notes, maxLines = 8, index = line++, animate = animate, key = event.id)
            val guests = event.invited
            if (guests.isNotEmpty()) {
                val yes = stringResource(R.string.ime_calendar_guest_yes)
                val no = stringResource(R.string.ime_calendar_guest_no)
                val maybe = stringResource(R.string.ime_calendar_guest_maybe)
                DetailLine(
                    Icons.Outlined.Group,
                    guests.joinToString("\n") { g ->
                        val status = when (g.status) {
                            android.provider.CalendarContract.Attendees.ATTENDEE_STATUS_ACCEPTED -> " · $yes"
                            android.provider.CalendarContract.Attendees.ATTENDEE_STATUS_DECLINED -> " · $no"
                            android.provider.CalendarContract.Attendees.ATTENDEE_STATUS_TENTATIVE -> " · $maybe"
                            else -> ""
                        }
                        g.name.ifBlank { g.email } + status
                    },
                    maxLines = 12,
                    index = line++,
                    animate = animate,
                    key = event.id,
                )
            }
            if (event.reminders.isNotEmpty()) {
                val texts = event.reminders.sorted().map { reminderText(it) }
                DetailLine(Icons.Outlined.Notifications, texts.joinToString(", "), index = line++, animate = animate, key = event.id)
            }
            if (!event.canModify) {
                Text(
                    stringResource(R.string.ime_calendar_read_only),
                    color = kb.secondaryText,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(start = 26.dp, top = 2.dp),
                )
            }
            ui.error?.let { e ->
                Banner(errorText(e), stringResource(R.string.ime_calendar_done)) { act(CalendarAction.ErrorDismiss) }
            }
        }
        ActionBar(
            buildList {
                if (event.canModify) {
                    add(KitAction(stringResource(R.string.ime_calendar_edit), Icons.Outlined.Edit, enabled = !ui.busy, primary = true) { act(CalendarAction.EditEvent) })
                    add(KitAction(stringResource(R.string.ime_calendar_insert), Icons.Outlined.EditNote) { act(CalendarAction.InsertEvent) })
                } else {
                    add(KitAction(stringResource(R.string.ime_calendar_insert), Icons.Outlined.EditNote, primary = true) { act(CalendarAction.InsertEvent) })
                }
                add(KitAction(stringResource(R.string.ime_calendar_open_app), Icons.Outlined.OpenInNew) { act(CalendarAction.OpenInApp) })
                // #1274: the event as a Mobilizon or Pretix page people sign up on.
                add(KitAction(stringResource(R.string.ime_invite_action), Icons.Outlined.Public) { act(CalendarAction.InviteOpen) })
                if (event.canModify) {
                    add(KitAction(stringResource(R.string.ime_calendar_delete), Icons.Outlined.Delete, enabled = !ui.busy) { act(CalendarAction.DeleteEvent) })
                }
            },
            Modifier.padding(vertical = 4.dp),
        )
    }
}

@Composable
private fun DetailLine(icon: ImageVector, text: String, maxLines: Int = 3, index: Int = 0, animate: Boolean = false, key: Any? = Unit) {
    val kb = LocalKbTheme.current
    Row(
        Modifier
            .popIn(index.coerceAtMost(MAX_STAGGER), animate, key)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = kb.secondaryText,
            modifier = Modifier
                .padding(top = 1.dp)
                .size(18.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(text, color = kb.suggestionText, fontSize = 13.sp, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
    }
}

/** The one question a repeating event's change or delete needs answered first. */
@Composable
private fun ScopeSheet(prompt: ScopePrompt, animate: Boolean, act: (CalendarAction) -> Unit, modifier: Modifier = Modifier) {
    val kb = LocalKbTheme.current
    val shape = kb.cardShape()
    AnimatedVisibility(visible = true, modifier = modifier) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(8.dp)
                .popIn(0, animate, key = prompt)
                .clip(shape)
                .frostGlass(kb, shape, FrostSurface.CARDS)
                .background(kb.chip)
                .chipBorder(kb, shape)
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                stringResource(if (prompt.delete) R.string.ime_calendar_scope_delete_title else R.string.ime_calendar_scope_edit_title),
                color = kb.suggestionText,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            )
            for (s in prompt.scopes) {
                PillButton(
                    stringResource(
                        when (s) {
                            EditScope.THIS -> R.string.ime_calendar_scope_this
                            EditScope.FOLLOWING -> R.string.ime_calendar_scope_following
                            EditScope.ALL -> R.string.ime_calendar_scope_all
                        },
                    ),
                    primary = s == prompt.scopes.first(),
                    height = 32.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) { act(CalendarAction.Scope(s)) }
            }
            PillButton(stringResource(R.string.ime_calendar_cancel), height = 32.dp, modifier = Modifier.fillMaxWidth()) {
                act(CalendarAction.CancelScope)
            }
        }
    }
}

/** How much of its colour a card wears over the chip fill. */
internal const val TINT_ALPHA = 0.16f

/** The colour stripe down a card's left edge. */
internal val STRIPE = 3.dp

/** The most neighbours that pop in one after another before the rest arrive together. */
internal const val MAX_STAGGER = 6

private val VIEW_SEGMENT = 52.dp

/** A segment of the switch drawn as glyphs, and how many views it picks between. */
private val VIEW_ICON = 34.dp
private const val PICKED_FACES = 3
private const val VIEW_SLIDE_MS = 180

/** The header's month: its size, and what [MonthTitle] draws beside it (its paddings and the arrow). */
private val TITLE_SIZE = 14.sp
private val TITLE_CHROME = 26.dp

/** Room the panel grows the keyboard by: a month of 30 dp cells plus the day's cards. */
private val CalendarExtraHeight = 48.dp
private val CARD_WIDTH = 190.dp
private val CARD_HEIGHT = 64.dp
private val CARD_ROW_HEIGHT = 68.dp
private val RAIL_WIDTH = 50.dp
private val RAIL_DOT_Y = 10.dp
private val RAIL_JOIN = 6.dp

/** Space between the selected day's disc (and today's ring) and the cell's edge. */
private val DISC_INSET = 6.dp

/** How wide the disc and the ring are round two numbers; in sp, as the numbers are. */
private val MARK_WIDTH = 42.sp
private const val MAX_DOTS = 3

/** From this height the month leaves room for a list of the day's events; the panel over the keys is under half of it. */
private val ROOMY_HEIGHT = 480.dp

/** The day list's share of the height beside the grid's 1. */
private const val DAY_LIST_WEIGHT = 0.6f

/** The number's part of a cell that names its events under it, and the lines there. */
private val NUMBER_HEIGHT = 26.dp
private val TITLE_LINE = 12.sp
private val TITLE_GAP = 1.dp
private const val MAX_TITLES = 3
private const val TITLE_TINT = 0.3f
private const val MONTH_MS = 220
