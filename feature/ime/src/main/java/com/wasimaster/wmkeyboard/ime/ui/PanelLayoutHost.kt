package com.wasimaster.wmkeyboard.ime.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import com.wasimaster.wmkeyboard.core.icons.symbols.filled.PushPin
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.PushPin
import com.wasimaster.wmkeyboard.core.settings.ClipHeaderItem
import com.wasimaster.wmkeyboard.core.settings.ToolbarTool
import com.wasimaster.wmkeyboard.core.settings.usableTools
import com.wasimaster.wmkeyboard.core.theme.FrostSurface
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import com.wasimaster.wmkeyboard.core.icons.IconSlots
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.wasimaster.wmkeyboard.core.handwriting.HwStroke
import com.wasimaster.wmkeyboard.core.layout.KeyboardLayout
import com.wasimaster.wmkeyboard.core.layout.BuiltInPanelLayouts
import com.wasimaster.wmkeyboard.core.layout.Key
import com.wasimaster.wmkeyboard.core.layout.KeyAction
import com.wasimaster.wmkeyboard.core.layout.LayerSpec
import com.wasimaster.wmkeyboard.core.layout.PanelFieldKind
import com.wasimaster.wmkeyboard.core.layout.PanelKind
import com.wasimaster.wmkeyboard.core.layout.PanelLayoutSpec
import com.wasimaster.wmkeyboard.core.settings.DigitShuffle
import com.wasimaster.wmkeyboard.core.settings.ClipPanelExtraHeightRange
import com.wasimaster.wmkeyboard.core.settings.EmojiBarMode
import com.wasimaster.wmkeyboard.core.settings.MediaPanelExtraHeightRange
import com.wasimaster.wmkeyboard.core.settings.PanelHeightKind
import com.wasimaster.wmkeyboard.core.settings.TextEditAction
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.ime.KeyboardUiState
import com.wasimaster.wmkeyboard.ime.PanelMode
import com.wasimaster.wmkeyboard.ime.layoutKind
import com.wasimaster.wmkeyboard.ime.R
import com.wasimaster.wmkeyboard.ime.ui.kit.LocalPanelHeader
import com.wasimaster.wmkeyboard.ime.ui.kit.PanelMetrics

/**
 * The panels that are layouts now (issue #63), each hosted here: the grid the
 * user laid out, filled to the key area's height, with the panel's own
 * components in its field cells and its search mode left exactly as it was.
 *
 * The callbacks ride in one object so `KeyboardBody` builds it once from the
 * lambdas it already has and nothing new travels through `KeyboardScreen`'s
 * argument list, which sits under the JVM's method-size ceiling.
 */
@Immutable
internal class PanelLayoutCallbacks(
    val onKey: (Key) -> Unit,
    val onText: (String) -> Unit,
    val onCursorMove: (Int) -> Unit,
    val onLayoutSelect: (String) -> Unit,
    val onPanelChange: (PanelMode) -> Unit,
    val emoji: EmojiFieldCallbacks,
    val clipboard: ClipboardFieldCallbacks,
    val trackpad: TrackpadFieldCallbacks,
    /** The GIF and sticker panels' height bar let go: dp over the keyboard's, for the three media panels (#537). */
    val onMediaPanelHeight: (Int) -> Unit = {},
)

/**
 * What the trackpad surface reaches (issue #39). Every caret move is an edit
 * key through [onKey], the path the text-editing panel's own keys take, so it
 * arrives at the service's `onTextEdit` with the selection mode it already
 * honours; the two-finger tap is a real space key for the same reason. The
 * hold rides the Selection mode tool's hold callback: on at the long press,
 * off at the release, the selection left standing. [onCaretDrag] brackets a
 * drag for the caret magnifier (discussion #303), the same way.
 */
@Immutable
internal class TrackpadFieldCallbacks(
    private val onKey: (Key) -> Unit,
    val onSelectionHold: (Boolean) -> Unit,
    val onCaretDrag: (Boolean) -> Unit = {},
    /** Mouse mode (#1411): the pointer and the switch between the two modes. */
    val mouse: TrackpadMouseSeam = TrackpadMouseSeam(),
) {
    fun onEdit(op: TextEditAction) = onKey(Key("", action = KeyAction.Edit(op)))
    fun onSpace() = onKey(Key(" ", action = KeyAction.Space))
}

/**
 * The Trackpad tool's mouse mode (#1411), from the service: the pointer the
 * surface drives, the mode switch (stored, so the panel opens in the mode it
 * was left in) and the way to the touch mouse service's disclosure when no
 * door is open for clicks. Rides [ToolHoldCallbacks] for the reason
 * [CaretMagnifierSeam] does.
 */
@Immutable
class TrackpadMouseSeam(
    val pointer: com.wasimaster.wmkeyboard.ime.pointer.PointerController? = null,
    val onMode: (Boolean) -> Unit = {},
    val onSetup: () -> Unit = {},
)

/**
 * The layout the keyboard draws for [kind]: the typing layout's own grid when
 * it carries one (issue #63, per layout), else the user's shared panel layout,
 * else the shipped set. The one place this is decided; the service's
 * persistence check reads it too.
 */
internal fun KeyboardUiState.panelLayout(kind: PanelKind): PanelLayoutSpec {
    layouts.panels[kind]?.let { return it }
    val shared = panelLayouts[kind]
    // The shared map carries the shipped grid for a panel the user never
    // edited; only a grid of the user's own outranks what follows.
    if (shared != null && shared != BuiltInPanelLayouts.default(kind)) return shared
    if (kind == PanelKind.NUMPAD) {
        // Issue #55 kept: a layout that authored its own Number layer is drawn
        // on the pad. Below that, the shipped pad in the digit order the
        // Numpad tool's setting asks for.
        layouts.number?.let { number ->
            return PanelLayoutSpec(
                PanelKind.NUMPAD,
                LayerSpec(
                    rows = number.rows,
                    rowHeights = number.rowHeights,
                    flickHints = number.flickHints,
                    shiftCornerHintMode = number.shiftCornerHintMode,
                    cornerHints = number.cornerHints,
                    cornerHintSource = number.cornerHintSource,
                ),
                appearance = number.appearance,
            )
        }
        return BuiltInPanelLayouts.numpad(calculator = settings.numpadCalculatorLayout)
    }
    // The shipped emoji panel with the switch to GIFs and stickers where the
    // setting puts it (issue #366), or left out while there is nowhere to switch.
    if (kind == PanelKind.EMOJI) return BuiltInPanelLayouts.emoji(mediaSwitcherPlacement(settings))
    // GIFs and stickers the user never laid out end the way the emoji panel
    // does, whatever shape that is (#538).
    if (kind == PanelKind.GIF || kind == PanelKind.STICKER || kind == PanelKind.EMOJI_MIX) {
        return mediaPanelLayout(kind, panelLayout(PanelKind.EMOJI), mediaSwitcherPlacement(settings))
    }
    return shared ?: BuiltInPanelLayouts.default(kind)
}

/**
 * [this] shipped field keypad with its backspace and enter moved to where the
 * user put them on their own Numpad (issue #508). A phone, number or date field
 * opens its own pad rather than the Numpad tool's, and someone who swapped
 * backspace and enter on the tool kept hitting the wrong one of the two the
 * moment a dialer field opened the stock pad.
 *
 * Only the two action keys travel, each by trading places with whatever key of
 * the pad sits where the user's has it; everything a field pad carries for its
 * kind (the dialer's * # +, a date's separators) stays on the pad. A Numpad
 * the user never laid out moves nothing, which keeps the Number pad's
 * deliberately low backspace where it is, and a key placed outside the pad's
 * four by four stays put too.
 */
internal fun KeyboardLayout.withNumpadActionKeys(state: KeyboardUiState): KeyboardLayout {
    val numpad = state.panelLayout(PanelKind.NUMPAD)
    if (numpad == BuiltInPanelLayouts.numpad(calculator = state.settings.numpadCalculatorLayout)) return this
    val grid = rows.map { it.toMutableList() }
    for (action in NumpadActionKeys) {
        val (row, col) = numpad.grid.rows.positionOf(action) ?: continue
        val (fromRow, fromCol) = grid.positionOf(action) ?: continue
        if (row !in grid.indices || col !in grid[row].indices) continue
        if (row == fromRow && col == fromCol) continue
        val moving = grid[fromRow][fromCol]
        grid[fromRow][fromCol] = grid[row][col]
        grid[row][col] = moving
    }
    return if (grid == rows) this else copy(rows = grid)
}

/** The keys [withNumpadActionKeys] moves, backspace first. */
private val NumpadActionKeys = listOf(KeyAction.Delete, KeyAction.Enter)

/** Row and column of the first key here firing [action], or null. */
private fun List<List<Key>>.positionOf(action: KeyAction): Pair<Int, Int>? {
    forEachIndexed { r, row ->
        val c = row.indexOfFirst { it.action == action }
        if (c >= 0) return r to c
    }
    return null
}

/**
 * The theme the grid on screen asks for (issue #61, and #63's panels): with
 * no panel open, the typing grid's — a layer's, else its layout's — else
 * null for whatever the settings say. With a panel open, the panel layout's
 * own theme, else the *layout's*, never the typing layer's: a panel with no
 * theme of its own draws in its layout's, so a themed layout's panels match
 * it unless told otherwise, but a theme given to the letters layer alone is
 * that layer's and stops at its edge (issue #196). That is the rule the
 * editor's panel tab previews with, and the keyboard has to agree with it.
 *
 * A tool's panel that is no layout (the calculator, the unit converter, the
 * toolbox and the rest) follows the same rule while it covers the keys: it
 * is drawn in the layout's theme, not the letters layer's (#1742). Only with
 * the typing rows still under it, which are the layer's, does the layer's
 * theme stay.
 *
 * [layout] is the typing grid when the caller already has it built; without
 * it the grid is built here.
 */
internal fun screenThemeId(state: KeyboardUiState, layout: KeyboardLayout? = null): String? {
    val panelKind = state.panel.layoutKind
    if (panelKind != null) return state.panelLayout(panelKind).grid.themeId ?: state.layouts.themeId
    if (state.panel != PanelMode.NONE && !keyRowsUnderPanel(state)) return state.layouts.themeId
    return (layout ?: currentLayout(state)).themeId
}

/**
 * The first row of a panel layout when it is nothing but [strip] components —
 * the emoji panel's tabs and search pill, the clipboard's search pill and view
 * switch — the row full-bleed lifts into its header; or null.
 */
internal fun PanelLayoutSpec.leadingStrip(
    strip: Set<PanelFieldKind> = EmojiHeaderFields,
): List<Key>? {
    val row = grid.rows.firstOrNull() ?: return null
    if (grid.rows.size < 2 || row.isEmpty()) return null
    val isStrip = row.all { key -> (key.action as? KeyAction.Field)?.kind in strip }
    return if (isStrip) row else null
}

/** This layout without its first row, for when full-bleed has lifted that row into the header. */
private fun PanelLayoutSpec.withoutLeadingRow(): PanelLayoutSpec = copy(
    grid = grid.copy(
        rows = grid.rows.drop(1),
        rowHeights = grid.rowHeights?.drop(1),
    ),
)

/** The emoji components a full-bleed header can carry. */
private val EmojiHeaderFields =
    setOf(PanelFieldKind.EMOJI_TABS, PanelFieldKind.EMOJI_SEARCH, PanelFieldKind.MEDIA_TABS)

/**
 * The sides of a component in the emoji panel's header. The search box starts
 * and ends where every header's does, so it stays put on the way to the GIFs
 * and stickers, whose header is the same box (#1634). The tabs keep the two dp
 * they have between them: they draw no edge for a header's gap to line up.
 */
@Composable
private fun Modifier.emojiHeaderCell(kind: PanelFieldKind, first: Boolean, last: Boolean): Modifier {
    val header = LocalPanelHeader.current
    val box = kind == PanelFieldKind.EMOJI_SEARCH
    return padding(
        start = if (box && first) header.lead else 2.dp,
        end = if (box && last) header.gap else 2.dp,
    )
}

/** The clipboard components a full-bleed header can carry. */
private val ClipboardHeaderFields = setOf(PanelFieldKind.CLIPBOARD_SEARCH, PanelFieldKind.CLIPBOARD_VIEW)

/**
 * The emoji panel. Search mode keeps its compact form — the key rows return
 * beneath it, they are how the query is typed — and the layout draws the rest
 * of the time, inside the full-bleed chrome when that setting is on.
 */
@Composable
internal fun EmojiPanelHost(state: KeyboardUiState, callbacks: PanelLayoutCallbacks) {
    val kaomoji by callbacks.emoji.kaomoji.state.collectAsState()
    val session = rememberEmojiPanelSession(state, kaomoji)
    // Toggling the open panel closes it — back to the keys.
    val onClose = { callbacks.onPanelChange(PanelMode.EMOJI) }
    // The search and the layout trade places at once, as the clipboard's do
    // (#612). A cross-fade held the outgoing layout's full height while the
    // keys came back underneath, so every search, face edit and tag rename
    // grew the keyboard by a whole panel for the length of the fade and then
    // dropped it again. The layout's cells still stagger back in on their own
    // clock (see [PanelLayoutGrid]). The kaomoji tab's own boxes (its search,
    // its editor) shrink the panel the same way.
    EmojiPanelPage(state, session, callbacks, onClose, emojiPanelTyping(state))
    // A Popup overlay, so opening it never reflows the fixed-height panel.
    if (session.reorderOpen) {
        FavouritesReorderPopup(
            favourites = state.emojiFavourites,
            onConfirm = {
                session.reorderOpen = false
                callbacks.emoji.onFavouritesReorder(it)
            },
            onDismiss = { session.reorderOpen = false },
        )
    }
}

/** One page of the emoji panel: its search, or the layout the user laid out. */
@Composable
private fun EmojiPanelPage(
    state: KeyboardUiState,
    session: EmojiPanelSession,
    callbacks: PanelLayoutCallbacks,
    onClose: () -> Unit,
    search: Boolean,
) {
    if (search && state.kaomojiText != null) {
        val kaomoji by callbacks.emoji.kaomoji.state.collectAsState()
        KaomojiTypingPanel(state, kaomoji, callbacks, onClose)
    } else if (search) {
        EmojiSearchPanel(state, session, callbacks, onClose)
    } else {
        val spec = state.panelLayout(PanelKind.EMOJI)
        val fields: @Composable (PanelFieldKind) -> Unit = { kind ->
            // The switch to GIFs and stickers changes panels, which is this
            // host's business rather than the emoji components'.
            if (kind == PanelFieldKind.MEDIA_TABS) {
                MediaTabsField(state, callbacks.onPanelChange)
            } else {
                EmojiField(kind, state, session, callbacks.emoji)
            }
        }
        if (state.settings.emojiFullBleed) {
            // The same height bar as the GIF and sticker panels, over the same
            // shared setting. Without one of its own the panel got the bar
            // every full-bleed tool shares, which moves a different setting
            // and adds to this one: dragging it left the emoji taller or
            // shorter than the GIFs beside it (Telegram 10316).
            val setting = panelExtraHeight(state, PanelHeightKind.MEDIA, state.settings.emoji.panelExtraHeightDp)
            val resize = rememberClipPanelResize(setting)
            val base = keyRowsHeight(state) + fullBleedHiddenRows(state, macroRowAtPanelOpen(state))
            val maxPanel = toolPanelHeight(state, wanted = base + MediaPanelExtraHeightRange.last.dp, floor = base)
            val maxExtra = (maxPanel - base).coerceAtLeast(0.dp)
            val extra = resize.shownDp(setting).dp.coerceIn(0.dp, maxExtra)
            val maxPanelPx = with(LocalDensity.current) { maxPanel.roundToPx() }
            SideEffect { resize.maxPanelPx = maxPanelPx }
            val probe = remember(resize) { Modifier.clipPanelHeightProbe(resize) }
            val barDescription = stringResource(R.string.ime_media_height_desc)
            val bar: @Composable () -> Unit = {
                ClipPanelHeightBar(resize, extra, maxExtra, callbacks.onMediaPanelHeight, barDescription)
            }
            // A handle of any kind keeps the shared full-bleed bar away; where
            // the screen leaves no room to grow it is an empty one.
            val handle: @Composable () -> Unit = if (maxExtra >= 1.dp) bar else ({})
            // Full-bleed spends the reclaimed toolbar row on the panel's own
            // strip, as it always has: a first row made only of the tabs and the
            // search pill moves up into the header beside the back button, and
            // the grid starts right under it. A layout that puts something else
            // in its first row keeps the plain header with the panel's name.
            val strip = spec.leadingStrip()
            if (strip != null) {
                val rest = spec.withoutLeadingRow()
                Box(modifier = probe) {
                    FullBleedTool(
                        state, title = "", onClose = onClose,
                        extraHeight = extra,
                        topHandle = handle,
                        headerActions = {
                            strip.forEachIndexed { index, key ->
                                val kind = (key.action as KeyAction.Field).kind
                                Box(
                                    modifier = Modifier
                                        .weight(key.width)
                                        .fillMaxHeight()
                                        .emojiHeaderCell(kind, first = index == 0, last = index == strip.lastIndex),
                                ) { fields(kind) }
                            }
                        },
                    ) {
                        PanelLayoutGrid(state, rest, callbacks, onClose, fields, Modifier.fillMaxSize())
                    }
                }
            } else {
                Box(modifier = probe) {
                    FullBleedTool(
                        state,
                        stringResource(R.string.ime_tool_emoji),
                        onClose = onClose,
                        extraHeight = extra,
                        topHandle = handle,
                    ) {
                        PanelLayoutGrid(state, spec, callbacks, onClose, fields, Modifier.fillMaxSize())
                    }
                }
            }
        } else {
            // The always-on emoji row hides while this panel is open; absorbing
            // its height keeps the keyboard from resizing on panel switches.
            val barCompensation =
                if (state.settings.emojiBarMode == EmojiBarMode.ALWAYS) EmojiBarHeight else 0.dp
            // The height bar the GIF and sticker panels carry, over the same
            // shared setting: without it, a panel grown from the GIFs could
            // not be made shorter again from the emoji (Telegram 5530).
            val setting = panelExtraHeight(state, PanelHeightKind.MEDIA, state.settings.emoji.panelExtraHeightDp)
            val resize = rememberClipPanelResize(setting)
            val base = keyRowsHeight(state) + barCompensation
            val maxPanel = toolPanelHeight(state, wanted = base + MediaPanelExtraHeightRange.last.dp, floor = base)
            val maxExtra = (maxPanel - base).coerceAtLeast(0.dp)
            val extra = resize.shownDp(setting).dp.coerceIn(0.dp, maxExtra)
            val maxPanelPx = with(LocalDensity.current) { maxPanel.roundToPx() }
            SideEffect { resize.maxPanelPx = maxPanelPx }
            val probe = remember(resize) { Modifier.clipPanelHeightProbe(resize) }
            val barDescription = stringResource(R.string.ime_media_height_desc)
            Column(
                modifier = probe
                    .fillMaxWidth()
                    .height(toolPanelHeight(state, wanted = base + extra, floor = base)),
            ) {
                if (maxExtra >= 1.dp) {
                    ClipPanelHeightBar(resize, extra, maxExtra, callbacks.onMediaPanelHeight, barDescription)
                }
                Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                    PanelLayoutGrid(state, spec, callbacks, onClose, fields, Modifier.fillMaxSize())
                }
            }
        }
    }
}

/**
 * The clipboard panel. Searching or editing a clip hands the key rows back
 * and steps out of full-bleed, as before; otherwise the layout fills the key
 * area, inside the full-bleed chrome when that setting is on, plus however
 * much taller the height bar on top has made it (#414).
 */
@Composable
internal fun ClipboardPanelHost(state: KeyboardUiState, callbacks: PanelLayoutCallbacks) {
    val session = rememberClipboardPanelSession(state)
    val onClose = { callbacks.onPanelChange(PanelMode.CLIPBOARD) }
    // Combine (#612) takes the panel the way the editor does, keys and all.
    val combine = state.clipCombine
    if (combine != null && state.clipCombineActive) {
        ClipCombineDialog(
            state, combine, callbacks.clipboard.actions,
            modifier = Modifier
                .fillMaxWidth()
                .height(clipEditPanelHeight(state)),
        )
        return
    }
    val edit = state.clipEdit
    if (edit != null && state.clipEditActive) {
        // The keys come back underneath, as for the search, but the editor
        // keeps the history's own height rather than the search's few rows
        // (#371): a clip is read and changed here, and a note needs the room.
        ClipEditDialog(
            state, edit, callbacks.clipboard.actions,
            modifier = Modifier
                .fillMaxWidth()
                .height(clipEditPanelHeight(state)),
        )
        return
    }
    // The shared board (#1201) stands in for the history while it is open.
    val board = callbacks.clipboard.actions.board
    val boardUi by board.state.collectAsState()
    if (boardUi.open) {
        ClipBoardPage(state, boardUi, board.onAction)
        return
    }
    // The search and the history trade places at once (#612). They used to
    // cross-fade like the emoji panel's, but the two pages are very different
    // heights, so the keyboard grew and shrank under the fade, and both grids
    // laid out at once: the worst jump of any panel. The editor above was
    // instant already.
    if (state.clipboardSearchActive) {
        ClipboardSearchPage(state, session, callbacks)
    } else {
        ClipboardHistoryPage(state, session, callbacks, onClose)
    }
}

/**
 * The clipboard's search page: the field and a couple of result rows, the
 * keys back underneath for typing the query.
 */
@Composable
private fun ClipboardSearchPage(
    state: KeyboardUiState,
    session: ClipboardPanelSession,
    callbacks: PanelLayoutCallbacks,
) {
    // The panel shrinks to its search field plus a couple of result rows,
    // and the bar on top drags it taller over the keys (#615). The toolbar
    // row is hidden too (see KeyboardBody), so the panel absorbs its
    // height the way the emoji panel's search mode does, less the row the
    // query's own suggestion strip takes below the panel (#161).
    // Stacked over the keys (#414) the history was already this short panel
    // with the keys under it, and the search keeps its height (#612): less
    // the query's strip, as the stacked history's own sizing does, and less
    // the rows the search leaves on screen that the stacked panel hid. It took
    // the search's own height before, and the keyboard shrank on the tap.
    val wanted = if (clipboardStacked(state)) {
        ClipStackedHeight - captureStripHeight(state) - clipboardSearchKeptRows(state)
    } else {
        ClipboardSearchHeight + topBarHeight(state.settings) - captureStripHeight(state)
    }
    val size = panelOverKeysSize(state, wanted = wanted, floor = FullBleedHeaderHeight)
    Column(modifier = size.probe.fillMaxWidth().height(size.height)) {
        size.bar?.invoke()
        ClipboardSearchPanel(
            state, session, callbacks.clipboard,
            modifier = Modifier.fillMaxWidth().weight(1f),
        )
    }
}

/** The clipboard's history page: the layout, filling the key area or stacked over the keys. */
@Composable
private fun ClipboardHistoryPage(
    state: KeyboardUiState,
    session: ClipboardPanelSession,
    callbacks: PanelLayoutCallbacks,
    onClose: () -> Unit,
) {
    // Stacked over the keys (#414): a short panel, the keys under it, and the
    // height bar of every panel over the keys rather than the clipboard's own.
    val stacked = clipboardStacked(state)
    // The key row setting's abc / space / enter go under the layout, the
    // shipped one or the user's own. They stand down while stacked: the real
    // keys are right under the panel, and the row was history's room.
    val laidOut = state.panelLayout(PanelKind.CLIPBOARD)
    val keyRow = state.settings.clipboard.keyRow && !stacked
    val spec = remember(laidOut, keyRow) {
        if (keyRow) BuiltInPanelLayouts.withClipboardKeyRow(laidOut) else laidOut
    }
    val keysToggle: @Composable () -> Unit = {
        ToolCircle(
            slot = IconSlots.KEY_INPUT_METHOD_PICKER,
            description = stringResource(
                if (stacked) R.string.ime_clipboard_keys_hide_desc else R.string.ime_clipboard_keys_show_desc,
            ),
            active = stacked,
            onClick = callbacks.clipboard.actions.onKeysToggle,
            modifier = Modifier.padding(start = 2.dp),
        )
    }
    // The search and the view switch put in the layout's last row, for the
    // thumb (#414): the keyboard button goes down there with them, at the
    // search's end, rather than staying alone in the header.
    val lastRow = laidOut.grid.rows.lastOrNull().orEmpty()
    val searchCell = lastRow.any { (it.action as? KeyAction.Field)?.kind == PanelFieldKind.CLIPBOARD_SEARCH }
    val viewCell = lastRow.any { (it.action as? KeyAction.Field)?.kind == PanelFieldKind.CLIPBOARD_VIEW }
    val keysBelow = state.settings.clipboard.fullBleed && laidOut.grid.rows.size >= 2 && (searchCell || viewCell)
    val keysIn = when {
        !keysBelow -> null
        searchCell && clipSearchCellParts(session).isNotEmpty() -> PanelFieldKind.CLIPBOARD_SEARCH
        viewCell && state.clipboardItems.isNotEmpty() -> PanelFieldKind.CLIPBOARD_VIEW
        else -> null
    }
    val fields: @Composable (PanelFieldKind) -> Unit = { kind ->
        if (kind == keysIn) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f).fillMaxHeight()) { ClipboardField(kind, state, session, callbacks.clipboard) }
                keysToggle()
            }
        } else {
            ClipboardField(kind, state, session, callbacks.clipboard)
        }
    }
    // The strips only exist when they have something to show, as before: a
    // row holding nothing but an empty strip takes no height.
    val collapsed = buildSet {
        if (clipSearchCellParts(session).isEmpty()) add(PanelFieldKind.CLIPBOARD_SEARCH)
        // Nor does the fragment strip while stacked (#615): it took a third of
        // the short panel, and with the tabs under it the history was down to
        // a single line. The fragments are a tap on the keys toggle away.
        if (session.entities.isEmpty() || stacked) add(PanelFieldKind.CLIPBOARD_ENTITIES)
        // Nothing to lay out either way until there is a clip.
        if (state.clipboardItems.isEmpty()) add(PanelFieldKind.CLIPBOARD_VIEW)
    }
    // The height bar (#414): the panel opens this much taller than the
    // keyboard, up to what the screen can give it, and the bar on top drags it.
    val clipboard = state.settings.clipboard
    // The clipboard's own height, or the clipboard tool's with heights per tool (#1381).
    val clipExtra = panelExtraHeight(state, PanelHeightKind.CLIPBOARD, clipboard.panelExtraHeightDp)
    val resize = rememberClipPanelResize(clipExtra)
    val base = if (clipboard.fullBleed) keyRowsHeight(state) + fullBleedHiddenRows(state, macroRowAtPanelOpen(state)) else keyRowsHeight(state)
    val maxPanel = toolPanelHeight(state, wanted = base + ClipPanelExtraHeightRange.last.dp, floor = base)
    val maxExtra = (maxPanel - base).coerceAtLeast(0.dp)
    val extra = resize.shownDp(clipExtra).dp.coerceIn(0.dp, maxExtra)
    val maxPanelPx = with(LocalDensity.current) { maxPanel.roundToPx() }
    SideEffect { resize.maxPanelPx = maxPanelPx }
    val probe = remember(resize) { Modifier.clipPanelHeightProbe(resize) }
    // No bar where the screen leaves no room to grow: it would drag nothing.
    val bar: (@Composable () -> Unit)? = if (maxExtra < 1.dp) null else {
        { ClipPanelHeightBar(resize, extra, maxExtra, callbacks.clipboard.actions.onPanelHeight) }
    }
    if (clipboard.fullBleed) CompositionLocalProvider(
        // The tabs' switch in the header (#1929) takes the place of their row.
        LocalClipHeaderTabs provides clipTabsInHeader(state),
    ) {
        // Full-bleed: the toolbar row becomes the back header and the
        // reclaimed rows go to the history. A first row of nothing but the
        // search pill and the view switch moves up into that header, as the
        // emoji panel's tabs do, so the history starts right under it. With
        // the pill hidden the header keeps the panel's name, and the switch
        // sits at its end.
        val strip = spec.leadingStrip(ClipboardHeaderFields)
        if (strip != null) {
            val shown = strip.filter { (it.action as KeyAction.Field).kind !in collapsed }
            // Only the pill, or the clipboard switcher (#1542), fills the row in
            // the name's place. The cell with neither is a few buttons, which
            // the name keeps at the end of the header.
            val searchFills = (session.showSearch || session.shelfChoices.isNotEmpty()) &&
                shown.any { (it.action as KeyAction.Field).kind == PanelFieldKind.CLIPBOARD_SEARCH }
            Box(modifier = probe) {
                FullBleedTool(
                    state,
                    title = "",
                    onClose = onClose,
                    extraHeight = extra,
                    compact = stacked,
                    compactHeight = ClipStackedHeight,
                    topHandle = if (stacked) null else bar,
                    headerActions = {
                        if (!searchFills) ClipHeaderName()
                        run {
                            for (key in shown) {
                                val kind = (key.action as KeyAction.Field).kind
                                // The pill takes its share of the width; the switch
                                // is a fixed square beside it, or alone at the end,
                                // and so is the clear button with the pill hidden.
                                val cell = when {
                                    kind != PanelFieldKind.CLIPBOARD_SEARCH -> Modifier.width(HeaderToggleWidth)
                                    // The clipboard switcher (#1542) needs room for a name.
                                    searchFills -> Modifier.weight(key.width)
                                    // The bin and the fragments button with no
                                    // pill: a square for each (#612), and room for
                                    // the count drawn before them. Without that
                                    // room the count took it from the squares,
                                    // and the bin shrank to a dot (#1771).
                                    else -> Modifier.width(
                                        HeaderToggleWidth * clipSearchCellParts(session).size +
                                            if (clipCountShown(state, session)) clipCountWidth(session.shownItems.size) else 0.dp,
                                    )
                                }
                                Box(
                                    modifier = cell
                                        .fillMaxHeight()
                                        // Clear of the header's edges the way its
                                        // circles are, so the pill no longer sits
                                        // on the cards scrolled up under it (#414).
                                        .padding(horizontal = 2.dp, vertical = 4.dp),
                                ) { fields(kind) }
                            }
                        }
                        ClipHeaderItems(state, session, callbacks, onClose)
                        if (keysIn == null) keysToggle()
                    },
                ) {
                    PanelLayoutGrid(
                        state, spec.withoutLeadingRow(), callbacks, onClose, fields, Modifier.fillMaxSize(), collapsed,
                    )
                }
            }
        } else {
            Box(modifier = probe) {
                FullBleedTool(
                    state,
                    title = "",
                    onClose = onClose,
                    extraHeight = extra,
                    compact = stacked,
                    compactHeight = ClipStackedHeight,
                    topHandle = if (stacked) null else bar,
                    headerActions = {
                        ClipHeaderName()
                        ClipHeaderItems(state, session, callbacks, onClose)
                        if (keysIn == null) keysToggle()
                    },
                ) {
                    PanelLayoutGrid(state, spec, callbacks, onClose, fields, Modifier.fillMaxSize(), collapsed)
                }
            }
        }
    } else {
        Column(
            modifier = probe
                .fillMaxWidth()
                .height(toolPanelHeight(state, wanted = base + extra, floor = base)),
        ) {
            bar?.invoke()
            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                PanelLayoutGrid(state, spec, callbacks, onClose, fields, Modifier.fillMaxSize(), collapsed)
            }
        }
    }
}

/**
 * The clipboard's height while stacked over the keys (#414): its header, the
 * Unpinned and Pinned tabs and about two rows of cards, which is what a paste
 * between sentences needs. The bar on top adds to it (#615).
 */
private val ClipStackedHeight = 220.dp

/**
 * The panel's name in the clipboard's header, as [FullBleedTool] draws a title,
 * but taking only the width the buttons after it leave: with a few of the
 * user's own up here (#1929), a long name pushed the last ones off the row.
 */
@Composable
private fun RowScope.ClipHeaderName() {
    Box(modifier = Modifier.weight(1f).padding(start = PanelMetrics.TitleInset)) {
        Text(
            stringResource(R.string.ime_tool_clipboard),
            color = LocalKbTheme.current.secondaryText,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = rememberPanelTitleMorph(),
        )
    }
}

/**
 * The buttons the user put in the clipboard's header (#1929), after the
 * search and before the keys button: the Unpinned and Pinned switch, which
 * stands in for the tabs' row while the tabs are on, abc back to the letters,
 * Enter, Backspace, Snippets while that tool is on, a space, a comma, Undo and
 * Redo. With them up here the
 * bottom key row and the tabs' row can give their room to the history.
 */
@Composable
private fun ClipHeaderItems(
    state: KeyboardUiState,
    session: ClipboardPanelSession,
    callbacks: PanelLayoutCallbacks,
    onClose: () -> Unit,
) {
    val items = state.settings.clipboard.headerItems
    if (items.isEmpty()) return
    for (item in ClipHeaderItem.entries) {
        if (item !in items) continue
        when (item) {
            ClipHeaderItem.TABS -> if (session.tabbed) {
                val pinned = session.tab.value == ClipTab.PINNED
                ClipHeaderButton(
                    description = stringResource(
                        if (pinned) R.string.ime_clip_header_show_unpinned_desc else R.string.ime_clip_header_show_pinned_desc,
                    ),
                    active = pinned,
                    onClick = { session.tab.value = if (pinned) ClipTab.UNPINNED else ClipTab.PINNED },
                ) { tint ->
                    Icon(
                        if (pinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            ClipHeaderItem.LETTERS -> ClipHeaderButton(
                description = stringResource(R.string.ime_clip_header_letters_desc),
                onClick = onClose,
            ) { tint ->
                Text(
                    ClipHeaderLettersLabel,
                    color = tint,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
            ClipHeaderItem.ENTER -> ToolCircle(
                slot = IconSlots.KEY_ENTER,
                description = stringResource(R.string.ime_clip_header_enter_desc),
                active = false,
                onClick = { callbacks.onKey(Key("", action = KeyAction.Enter)) },
                modifier = Modifier.padding(start = 2.dp),
            )
            ClipHeaderItem.BACKSPACE -> ClipHeaderBackspace { callbacks.onKey(Key("", action = KeyAction.Delete)) }
            ClipHeaderItem.SNIPPETS -> if (ToolbarTool.SNIPPETS in usableTools(state.settings)) {
                ToolCircle(
                    slot = IconSlots.forTool(ToolbarTool.SNIPPETS),
                    description = stringResource(R.string.ime_tool_snippets),
                    active = false,
                    onClick = { callbacks.onPanelChange(PanelMode.SNIPPETS) },
                    modifier = Modifier.padding(start = 2.dp),
                )
            }
            // What sits between two pastes, and the way back from one.
            ClipHeaderItem.SPACE -> ClipHeaderTextKey(stringResource(R.string.ime_key_space), ClipHeaderSpaceLabel) {
                callbacks.onKey(Key(" ", action = KeyAction.Space))
            }
            ClipHeaderItem.COMMA -> ClipHeaderTextKey(stringResource(R.string.ime_punct_comma), ClipHeaderCommaLabel) {
                callbacks.onKey(Key(ClipHeaderCommaLabel))
            }
            ClipHeaderItem.UNDO -> ClipHeaderTool(ToolbarTool.UNDO, stringResource(R.string.ime_tool_undo), callbacks)
            ClipHeaderItem.REDO -> ClipHeaderTool(ToolbarTool.REDO, stringResource(R.string.ime_tool_redo), callbacks)
        }
    }
}

/** A header button that types: its [face] is the character, or a mark that stands for it. */
@Composable
private fun ClipHeaderTextKey(description: String, face: String, onClick: () -> Unit) {
    ClipHeaderButton(description = description, onClick = onClick) { tint ->
        Text(face, color = tint, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** A header button that runs [tool] on the app's field, with that tool's own icon. */
@Composable
private fun ClipHeaderTool(tool: ToolbarTool, description: String, callbacks: PanelLayoutCallbacks) {
    ToolCircle(
        slot = IconSlots.forTool(tool),
        description = description,
        active = false,
        onClick = { callbacks.onKey(Key("", action = KeyAction.Tool(tool))) },
        modifier = Modifier.padding(start = 2.dp),
    )
}

/** The abc button's face (#1929), the key row's own word for the letters. */
private const val ClipHeaderLettersLabel = "ABC"

/** The space button's face: the open box, the usual mark for a space. */
private const val ClipHeaderSpaceLabel = "\u2423"

private const val ClipHeaderCommaLabel = ","

/**
 * A header button whose face is not an icon slot (#1929): the tabs' pin and
 * the letters' word. Drawn as [ToolCircle] draws its bare icon, so it sits
 * among the header's circles as one of them.
 */
@Composable
private fun ClipHeaderButton(
    description: String,
    onClick: () -> Unit,
    active: Boolean = false,
    face: @Composable (Color) -> Unit,
) {
    val kb = LocalKbTheme.current
    val shape = kb.toolShape()
    val background = when {
        active -> kb.toolCircleActive
        kb.toolRadiusDp > 0 -> kb.toolCircle
        else -> Color.Transparent
    }
    val edge = kb.toolBorder
    val border = if (edge != null && kb.toolBorderWidthDp > 0f) Modifier.border(kb.toolBorderWidthDp.dp, edge, shape) else Modifier
    Box(
        modifier = Modifier
            .padding(start = 2.dp)
            .size(38.dp)
            .clip(shape)
            .then(if (kb.toolRadiusDp > 0) Modifier.frostGlass(kb, shape, FrostSurface.TOOLS) else Modifier)
            .background(background, shape)
            .then(border)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        face(if (active) kb.toolCircleActiveIcon else kb.toolbarIcon)
    }
}

/**
 * Backspace in the clipboard's header (#1929): once on the press, then again
 * and again while it is held, as the key does.
 */
@Composable
private fun ClipHeaderBackspace(onDelete: () -> Unit) {
    val delete by rememberUpdatedState(onDelete)
    val description = stringResource(R.string.ime_clip_header_backspace_desc)
    Box(
        modifier = Modifier
            .padding(start = 2.dp)
            .clearAndSetSemantics {
                contentDescription = description
                role = Role.Button
                onClick { delete(); true }
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown().consume()
                    delete()
                    var wait = ClipHeaderRepeatDelayMs
                    while (true) {
                        // Null while the finger is still down when the time is up.
                        val ended = withTimeoutOrNull(wait) {
                            waitForUpOrCancellation()?.consume()
                            true
                        }
                        if (ended != null) break
                        delete()
                        wait = ClipHeaderRepeatEveryMs
                    }
                }
            },
    ) {
        ToolCircle(
            slot = IconSlots.KEY_BACKSPACE,
            description = description,
            active = false,
            interactive = false,
            onClick = {},
        )
    }
}

/** How long Backspace in the header waits before it repeats, and how often it then deletes. */
private const val ClipHeaderRepeatDelayMs = 400L
private const val ClipHeaderRepeatEveryMs = 50L

/** The text-editing pad: keys only, filling the key area. */
@Composable
internal fun TextEditPanelHost(state: KeyboardUiState, callbacks: PanelLayoutCallbacks) {
    val onClose = { callbacks.onPanelChange(PanelMode.TEXT_EDIT) }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(keyRowsHeight(state)),
    ) {
        PanelLayoutGrid(
            state, state.panelLayout(PanelKind.TEXT_EDIT), callbacks, onClose,
            fields = { _ -> },
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/**
 * The Numpad tool's pad, a keys-only panel layout like the text-editing pad
 * (issue #63): the layout's own tab, the shared pad, the layout's Number
 * layer or the shipped pad, in that order — see [panelLayout].
 */
@Composable
internal fun NumpadPanelHost(state: KeyboardUiState, callbacks: PanelLayoutCallbacks) {
    val onClose = { callbacks.onPanelChange(PanelMode.NUMPAD) }
    val spec = state.panelLayout(PanelKind.NUMPAD)
    // The shipped pad is five columns: across a tablet, or a phone on its
    // side, each key came out several times a letter's width (#1765). Held to
    // a phone's width there, in the middle. A pad the user laid out keeps the
    // whole width, since it may have the columns to use it.
    val shipped = spec == BuiltInPanelLayouts.numpad(calculator = state.settings.numpadCalculatorLayout)
    // The digits in the order Shuffle the digits drew (#1927), on any pad
    // drawn here, the user's own included.
    val drawn = if (state.digitShuffleSeed != 0 && state.settings.numpadDigitShuffle != DigitShuffle.OFF) {
        spec.copy(grid = spec.grid.copy(rows = shuffleDigitKeys(spec.grid.rows, state.digitShuffleSeed)))
    } else {
        spec
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(keyRowsHeight(state)),
        contentAlignment = Alignment.Center,
    ) {
        PanelLayoutGrid(
            state, drawn, callbacks, onClose,
            fields = { _ -> },
            modifier = if (shipped) {
                Modifier.fillMaxHeight().widthIn(max = ShippedNumpadMaxWidth).fillMaxWidth()
            } else {
                Modifier.fillMaxSize()
            },
        )
    }
}

/** The widest the shipped Numpad is drawn: about a large phone held upright. */
private val ShippedNumpadMaxWidth = 480.dp

/**
 * The trackpad panel (issue #39): the pointing surface over whatever keys the
 * layout puts beside it, filling the key area. Never full-bleed, because the
 * toolbar has to stay for the hold gesture that opened it.
 */
@Composable
internal fun TrackpadPanelHost(state: KeyboardUiState, callbacks: PanelLayoutCallbacks) {
    val onClose = { callbacks.onPanelChange(PanelMode.TRACKPAD) }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(keyRowsHeight(state)),
    ) {
        PanelLayoutGrid(
            state, state.panelLayout(PanelKind.TRACKPAD), callbacks, onClose,
            fields = { kind ->
                if (kind == PanelFieldKind.TRACKPAD) TrackpadField(state.settings.trackpad, callbacks.trackpad)
            },
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/**
 * The handwriting panel (#568): the writing canvas and whatever keys the
 * layout puts around it, filling the key area. The ink callbacks come straight
 * from the panel's call site rather than through [PanelLayoutCallbacks], which
 * every other panel would have to carry for this one.
 */
@Composable
internal fun HandwritingPanelHost(
    state: KeyboardUiState,
    callbacks: PanelLayoutCallbacks,
    onStroke: (HwStroke, IntSize) -> Unit,
    onUndoStroke: () -> Unit,
    onDownloadModel: () -> Unit,
) {
    val onClose = { callbacks.onPanelChange(PanelMode.HANDWRITING) }
    val base = keyRowsHeight(state)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(toolPanelHeight(state, wanted = base + state.settings.handwritingInk.panelExtraHeightDp.dp, floor = base)),
    ) {
        PanelLayoutGrid(
            state, state.panelLayout(PanelKind.HANDWRITING), callbacks, onClose,
            fields = { kind ->
                if (kind == PanelFieldKind.HANDWRITING_CANVAS) {
                    HandwritingCanvasField(state, onStroke, onUndoStroke, onDownloadModel, callbacks.onLayoutSelect)
                }
            },
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/**
 * How much taller than the keyboard the emoji, GIF and sticker panels open
 * (#537): the setting, which the three share so a switch between them never
 * moves the keyboard's top edge. A full-bleed panel fits it to the screen
 * itself; [mediaPanelHeight] does that for the others.
 */
internal fun mediaPanelExtraHeight(state: KeyboardUiState): Dp =
    panelExtraHeight(state, PanelHeightKind.MEDIA, state.settings.emoji.panelExtraHeightDp).coerceAtLeast(0).dp

/**
 * The height of an emoji, GIF or sticker panel that is not full-bleed: the
 * [base] it has always had, plus [mediaPanelExtraHeight], fitted to the
 * screen the way every taller tool panel is (#333), and never shorter than
 * [base], so the setting can only ever add room.
 */
@Composable
internal fun mediaPanelHeight(state: KeyboardUiState, base: Dp): Dp {
    val extra = mediaPanelExtraHeight(state)
    if (extra <= 0.dp) return base
    return toolPanelHeight(state, wanted = base + extra, floor = base)
}

/** The clipboard's view switch in a full-bleed header: its square plus a little air. */
private val HeaderToggleWidth = 44.dp

/** Panel height while the clipboard search bar is capturing the keys. */
internal val ClipboardSearchHeight = 132.dp

/**
 * The clip editor's height (#371): the key area the history filled plus the
 * toolbar row, less the editor's strip below, so the editor opens as tall as
 * the panel it replaces and the keys push the keyboard up underneath it. The
 * same fit to the screen as the search's (#333) keeps a phone held sideways
 * from losing its keys to it, and it is never shorter than the search.
 */
@Composable
private fun clipEditPanelHeight(state: KeyboardUiState): Dp {
    val strip = captureStripHeight(state)
    val bar = topBarHeight(state.settings)
    return toolPanelHeight(
        state,
        wanted = maxOf(keyRowsHeight(state), ClipboardSearchHeight) + bar - strip,
        floor = FullBleedHeaderHeight,
    )
}
