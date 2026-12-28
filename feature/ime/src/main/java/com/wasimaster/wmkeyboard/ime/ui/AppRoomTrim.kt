package com.wasimaster.wmkeyboard.ime.ui

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.wasimaster.wmkeyboard.core.settings.AppRoomPercentRange
import com.wasimaster.wmkeyboard.core.settings.EmojiBarMode
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.core.settings.LayoutBehaviorSettings
import com.wasimaster.wmkeyboard.ime.KeyboardUiState
import com.wasimaster.wmkeyboard.ime.LayoutMode
import com.wasimaster.wmkeyboard.ime.PanelMode

/**
 * A row the docked keyboard gives up while the app above it is short of room
 * (#1551), in the order they go: the emoji row first, the arrow row last.
 *
 * Google Messages keeps its message box at full height however little room
 * the keyboard leaves, so with a few extra rows on, the line being typed and
 * the Send button ended up behind the keys. The keyboard cannot make the app
 * shrink its box; it can be shorter.
 *
 * The number row is not one of them: the key grid is built for it (on a
 * tablet the digit row is where backspace goes, see `compileLayoutSet`), so it
 * cannot be dropped from the drawing alone. Nor is the toolbar.
 */
internal enum class RoomRow { EMOJI, SYMBOL, ARROW }

/**
 * Whether the line being typed has got behind the keyboard, for
 * [com.wasimaster.wmkeyboard.core.settings.RowSettings.appRoomWhenNeeded]. The
 * service says so, from the field's own report of its caret, and takes it back
 * when the text is gone or the field is another one.
 */
internal object AppRoomCaret {
    var behindKeys by mutableStateOf(false)
}

/** [row] and its height in px, as the keyboard draws it. */
internal data class RoomRowHeight(val row: RoomRow, val px: Int)

/**
 * The rows to leave out so the app keeps [minRoomPx] above the keyboard.
 *
 * [roomWithAllPx] is the room the app would have with every row in [rows]
 * drawn; [rows] are the rows that are on, in the order they go. A row goes
 * while the rows still drawn leave less than [minRoomPx]. Bringing back a row
 * that is out now ([hiddenNow]) takes [marginPx] more than that, so a room
 * that sits right at the line, or a height a pixel off, cannot flip a row in
 * and out. When every row is out and the room is still short, they all stay
 * out: there is nothing more the keyboard can give.
 */
internal fun roomRowsToHide(
    roomWithAllPx: Int,
    rows: List<RoomRowHeight>,
    minRoomPx: Int,
    marginPx: Int,
    hiddenNow: Set<RoomRow>,
): Set<RoomRow> {
    if (minRoomPx <= 0 || rows.isEmpty()) return emptySet()
    var room = roomWithAllPx
    val hide = LinkedHashSet<RoomRow>()
    for (i in rows.indices) {
        // Drawing rows i.. is a change if any of them is out right now.
        var returning = false
        for (j in i until rows.size) if (rows[j].row in hiddenNow) returning = true
        val need = if (returning) minRoomPx + marginPx else minRoomPx
        if (room >= need) break
        hide += rows[i].row
        room += rows[i].px
    }
    return hide
}

/**
 * The room the app would have with every row in [rows] drawn, from [roomPx]
 * measured while the rows in [measuredWithout] were left out. Worked out from
 * the rows' own heights rather than measured, so leaving a row out never
 * changes the number that decided it.
 */
internal fun roomWithAllRows(roomPx: Int, rows: List<RoomRowHeight>, measuredWithout: Set<RoomRow>): Int {
    var room = roomPx
    for (r in rows) if (r.row in measuredWithout) room -= r.px
    return room
}

/** The rows the body draws, on and drawn on this layer, in the order they go, at their drawn heights. */
internal fun roomRows(state: KeyboardUiState, density: Density): List<RoomRowHeight> {
    val settings = state.settings
    val rows = ArrayList<RoomRowHeight>(3)
    with(density) {
        if (settings.emojiBarMode == EmojiBarMode.ALWAYS) {
            rows += RoomRowHeight(RoomRow.EMOJI, EmojiBarHeight.roundToPx())
        }
        if (settings.symbolRowEnabled) {
            rows += RoomRowHeight(RoomRow.SYMBOL, symbolRowHeight(settings.rows).roundToPx())
        }
        // As [keyRowsHeight] reserves it.
        if (arrowRowShown(state)) {
            rows += RoomRowHeight(RoomRow.ARROW, (arrowRowHeightDp(settings).dp + keyGapV(settings) * 2).roundToPx())
        }
    }
    return rows
}

/** These settings with [rows] switched off, for the drawing only. */
internal fun KeyboardSettings.withoutRoomRows(rows: Set<RoomRow>): KeyboardSettings {
    if (rows.isEmpty()) return this
    // Worked out before the one copy: computed inside its argument list, they
    // pushed the method's frame past ART's 3072-byte limit.
    val emoji = if (RoomRow.EMOJI in rows && emojiBarMode == EmojiBarMode.ALWAYS) EmojiBarMode.OFF else emojiBarMode
    val symbols = symbolRowEnabled && RoomRow.SYMBOL !in rows
    val behavior = if (RoomRow.ARROW in rows && layoutBehavior.arrowRow) layoutBehavior.withoutArrowRow() else layoutBehavior
    return copy(emojiBarMode = emoji, symbolRowEnabled = symbols, layoutBehavior = behavior)
}

/**
 * On its own: its copy's arguments took registers of their own beside the
 * settings copy's in [withoutRoomRows], 320 in all, past ART's frame limit.
 */
private fun LayoutBehaviorSettings.withoutArrowRow(): LayoutBehaviorSettings = copy(arrowRow = false)

/**
 * A copy of the state on its own, so the caller's frame does not have to hold
 * every field of it as well as its own work (see app/dex-method-budget.txt).
 */
private fun KeyboardUiState.withRoomSettings(settings: KeyboardSettings): KeyboardUiState = copy(settings = settings)

/**
 * The docked frame's half of [RoomRow]: it watches where the board's top
 * lands on the screen and keeps [hidden], the rows the body is drawn without.
 *
 * The top is the window's bottom on screen less the board's laid-out height,
 * since the board sits at the bottom of its window. Not the board's drawn
 * position: that moves while the keyboard slides back in from the voice bar,
 * and a room read off the slide would bring rows back and take them away
 * again on the way.
 *
 * Measured against the whole screen less the status bar, which is all an
 * input method can see: an app in split screen or a pop-up window may have
 * less than that. Only while no panel is open and the layout is not a
 * secondary one; under either the rows stay as they were, so opening a tool
 * never brings a row back or takes one away.
 */
internal class AppRoomTrim {
    /** The rows the body is drawn without right now. */
    var hidden by mutableStateOf<Set<RoomRow>>(emptySet())
        private set

    /** Set in composition: the setting is on and this frame may leave rows out. */
    var active = false

    /** Set in composition: the keyboard window's root view, whose bottom the board sits on. */
    var host: android.view.View? = null

    private var minRoomPx = 0
    private var marginPx = 0

    /** False while the rows wait for the text to get behind the keyboard ([AppRoomCaret]). */
    private var wanted = true
    private var screenTopPx = 0
    private var screenBottomPx = 0
    private var rows: List<RoomRowHeight> = emptyList()
    private var rowsFor: KeyboardSettings? = null
    private var rowsLayer: LayoutMode? = null
    private var rowsDensity: Density? = null
    private var frozen = false

    /** The board's top on screen when last placed, or -1, and the rows it was drawn without. */
    private var boardTopPx = -1
    private var measuredWithout: Set<RoomRow> = emptySet()

    /** What the last composition drew the body without: the layout that follows is of that. */
    private var composedWithout: Set<RoomRow> = emptySet()

    private var lastIn: KeyboardSettings? = null
    private var lastOut: KeyboardSettings? = null
    private var lastRows: Set<RoomRow> = emptySet()

    /** On the board's box: where its top is on screen after each layout. */
    val probe: Modifier = Modifier.onGloballyPositioned(::placed)

    /**
     * [state] as the body should draw it. Called in composition with the
     * body's own state (one-handed mode's scaled one included), so the rows'
     * heights are the drawn ones. The same settings instance comes back while
     * nothing changes, so the body's remembered work keyed on it holds.
     */
    fun trimmed(state: KeyboardUiState, density: Density): KeyboardUiState {
        if (!active) {
            composedWithout = emptySet()
            return state
        }
        val settings = state.settings
        frozen = state.panel != PanelMode.NONE || state.layoutMode == LayoutMode.SECONDARY
        // Worked out again only when what they depend on changes: this runs on
        // every keystroke's composition of the frame.
        if (!frozen && (settings !== rowsFor || state.layoutMode != rowsLayer || density != rowsDensity)) {
            rowsFor = settings
            rowsLayer = state.layoutMode
            rowsDensity = density
            rows = roomRows(state, density)
        }
        val out = hidden
        composedWithout = out
        if (out.isEmpty()) return state
        if (settings !== lastIn || out != lastRows) {
            lastIn = settings
            lastRows = out
            lastOut = settings.withoutRoomRows(out)
        }
        return state.withRoomSettings(lastOut ?: settings)
    }

    /** The setting and the screen, after each composition of the frame. */
    fun setUp(on: Boolean, percent: Int, screen: IntArray, margin: Int, wanted: Boolean) {
        this.wanted = wanted
        if (!on) {
            boardTopPx = -1
            if (hidden.isNotEmpty()) hidden = emptySet()
            return
        }
        // A new screen shape (a rotation, a fold) makes the last measurement
        // one of another screen; the next layout measures again.
        if (screen[0] != screenTopPx || screen[1] != screenBottomPx) boardTopPx = -1
        screenTopPx = screen[0]
        screenBottomPx = screen[1]
        minRoomPx = (screenBottomPx - screenTopPx) * percent / 100
        marginPx = margin
        decide()
    }

    private fun placed(coordinates: LayoutCoordinates) {
        val root = host ?: return
        if (!active || !coordinates.isAttached || !root.isAttachedToWindow) return
        val at = IntArray(2)
        root.getLocationOnScreen(at)
        boardTopPx = at[1] + root.height - coordinates.size.height
        measuredWithout = composedWithout
        decide()
    }

    private fun decide() {
        if (!active || frozen || boardTopPx < 0 || screenBottomPx <= screenTopPx) return
        val all = roomWithAllRows(boardTopPx - screenTopPx, rows, measuredWithout)
        val next = if (wanted) roomRowsToHide(all, rows, minRoomPx, marginPx, hidden) else emptySet()
        if (next != hidden) hidden = next
    }
}

/**
 * The frame's [AppRoomTrim], set up for [state]'s setting. [allowed] is false
 * where nothing may be left out: resize mode, whose outline is of the whole
 * keyboard, a television and a settings preview.
 */
@Composable
internal fun rememberAppRoomTrim(state: KeyboardUiState, allowed: Boolean): AppRoomTrim {
    val trim = remember { AppRoomTrim() }
    val percent = state.settings.rows.appRoomPercent
    val on = allowed && percent >= AppRoomPercentRange.first
    val wanted = !state.settings.rows.appRoomWhenNeeded || AppRoomCaret.behindKeys
    // Read by [AppRoomTrim.trimmed] further down this same composition.
    trim.active = on
    trim.host = LocalView.current.rootView
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val screen = remember(context, configuration) { screenSpanPx(context) }
    val marginPx = with(LocalDensity.current) { AppRoomMargin.roundToPx() }
    SideEffect { trim.setUp(on, percent, screen, marginPx, wanted) }
    return trim
}

/** How much more room than the setting asks for a row needs to come back. */
private val AppRoomMargin = 24.dp

/**
 * The part of the screen an app can be laid out in, as screen rows [top,
 * bottom): below the status bar and any cutout across the top, down to the
 * screen's edge. The same reading as [rememberImeWindowMaxHeightPx].
 */
@SuppressLint("DiscouragedApi", "InternalInsetResource")
internal fun screenSpanPx(context: Context): IntArray = runCatching {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val metrics = context.getSystemService(WindowManager::class.java).currentWindowMetrics
        val top = metrics.windowInsets.getInsetsIgnoringVisibility(
            android.view.WindowInsets.Type.statusBars() or android.view.WindowInsets.Type.displayCutout(),
        ).top
        intArrayOf(metrics.bounds.top + top, metrics.bounds.bottom)
    } else {
        val resources = context.resources
        val id = resources.getIdentifier("status_bar_height", "dimen", "android")
        val statusBar = if (id == 0) 0 else resources.getDimensionPixelSize(id)
        intArrayOf(statusBar, resources.displayMetrics.heightPixels)
    }
}.getOrDefault(intArrayOf(0, 0))
