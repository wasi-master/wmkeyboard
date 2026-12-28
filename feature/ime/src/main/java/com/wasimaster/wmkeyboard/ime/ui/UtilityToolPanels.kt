package com.wasimaster.wmkeyboard.ime.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.widthIn
import androidx.annotation.StringRes
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import com.wasimaster.wmkeyboard.core.icons.symbols.automirrored.outlined.Backspace
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Close
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.ContentPaste
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Refresh
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Search
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import com.wasimaster.wmkeyboard.core.ui.stringResource
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.graphicsLayer
import com.wasimaster.wmkeyboard.core.settings.inOrder
import com.wasimaster.wmkeyboard.core.tools.CalcEngine
import com.wasimaster.wmkeyboard.core.tools.CalcRouting
import com.wasimaster.wmkeyboard.core.modules.ModuleFailure
import com.wasimaster.wmkeyboard.core.modules.ModuleState
import com.wasimaster.wmkeyboard.tools.R as ToolsR
import com.wasimaster.wmkeyboard.core.tools.Numbat
import com.wasimaster.wmkeyboard.core.tools.CompoundUnits
import com.wasimaster.wmkeyboard.core.tools.CryptoCatalog
import com.wasimaster.wmkeyboard.core.netlog.OfflineBuild
import com.wasimaster.wmkeyboard.core.tools.CurrencyClient
import com.wasimaster.wmkeyboard.core.tools.CurrencySearch
import com.wasimaster.wmkeyboard.core.tools.RatesText
import com.wasimaster.wmkeyboard.core.tools.SymbolCatalog
import com.wasimaster.wmkeyboard.core.tools.UnicodeSearch
import androidx.compose.ui.graphics.Color
import com.wasimaster.wmkeyboard.core.tools.ToolPrefill
import com.wasimaster.wmkeyboard.core.tools.UnitConvert
import com.wasimaster.wmkeyboard.common.R as CommonR
import com.wasimaster.wmkeyboard.ime.CaptureTarget
import com.wasimaster.wmkeyboard.ime.CurrencySearchEntry
import com.wasimaster.wmkeyboard.ime.CurrencyUi
import com.wasimaster.wmkeyboard.ime.FocusRegion
import com.wasimaster.wmkeyboard.ime.KeyboardUiState
import com.wasimaster.wmkeyboard.ime.PanelMode
import com.wasimaster.wmkeyboard.core.theme.FrostSurface
import com.wasimaster.wmkeyboard.ime.R
import com.wasimaster.wmkeyboard.ime.ui.kit.KitIconButton
import com.wasimaster.wmkeyboard.ime.ui.kit.LocalPanelChipSize
import com.wasimaster.wmkeyboard.ime.ui.kit.PanelChipSize
import com.wasimaster.wmkeyboard.ime.ui.kit.PanelField
import com.wasimaster.wmkeyboard.ime.ui.kit.PanelFieldButton
import com.wasimaster.wmkeyboard.ime.ui.kit.PanelHeaderChips
import com.wasimaster.wmkeyboard.ime.ui.kit.PanelMetrics
import com.wasimaster.wmkeyboard.ime.ui.kit.panelChipHeight
import com.wasimaster.wmkeyboard.ime.ui.kit.panelHeaderField
import com.wasimaster.wmkeyboard.core.ui.DisabledReason

// Shared building blocks for the utility tool panels (symbols, calculator,
// unit & currency converters): a pill chip and a compact keypad button.

@Composable
internal fun ToolPanelChip(
    label: String,
    selected: Boolean = false,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    // Drawn in place of the words, which are then what TalkBack reads.
    icon: ImageVector? = null,
    // What holding the chip says while it is greyed out; see [IconHint].
    disabledReason: DisabledReason? = null,
    // A small mark after the words, read out as [markLabel]: a model that reads pictures.
    mark: ImageVector? = null,
    markLabel: String? = null,
    // Null for a chip whose row takes the press, to tell a tap from a drag.
    onClick: (() -> Unit)?,
) {
    val kb = LocalKbTheme.current
    // Dimmed by scaling whatever alpha the theme already chose, not by pinning
    // a new one: some themes draw chips translucent to begin with, and no theme
    // defines a "disabled" colour pair that would stay legible across all of them.
    fun Color.dim() = if (enabled) this else copy(alpha = alpha * DISABLED_ALPHA)
    val shape = kb.chipShape()
    // A fixed height with a set line height, as the clipboard's filter chips
    // have (#1536): sized by the text alone, a theme font with tall ascents
    // made these the larger of the two. Smaller while the panel is short, and
    // a header's size in a header or a row of tabs.
    val chipSize = LocalPanelChipSize.current
    val compact = chipSize == PanelChipSize.COMPACT
    val fontSize = if (compact) 11.sp else 12.sp
    val lineHeight = if (compact) 13.sp else 14.sp
    IconHint(null, modifier, disabledReason = disabledReason.takeUnless { enabled }) {
        Box(
            modifier = Modifier
                .height(panelChipHeight(chipSize))
                .widthIn(min = if (chipSize == PanelChipSize.TAB && icon == null) PanelMetrics.TabMinWidth else 0.dp)
                .clip(shape)
                .frostGlass(kb, shape, FrostSurface.CHIPS)
                .background((if (selected) kb.chipActive else kb.chip).dim())
                .chipBorder(kb, shape)
                .then(if (onClick != null) Modifier.clickable(enabled = enabled, onClick = onClick) else Modifier)
                .padding(horizontal = if (compact) 8.dp else 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            val content = (if (selected) kb.chipActiveText else kb.chipText).dim()
            if (icon != null) {
                Icon(icon, contentDescription = label, tint = content, modifier = Modifier.size(if (compact) 14.dp else 16.dp))
            } else if (mark != null) {
                androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text(
                        label,
                        color = content,
                        fontSize = fontSize,
                        lineHeight = lineHeight,
                        fontWeight = FontWeight.Medium,
                        // No weight: in a row that scrolls sideways there is no
                        // width to share, and it would get none.
                        maxLines = 1,
                    )
                    Icon(
                        mark,
                        contentDescription = markLabel,
                        tint = content,
                        modifier = Modifier.padding(start = 4.dp).size(12.dp),
                    )
                }
            } else {
                Text(
                    label,
                    color = content,
                    fontSize = fontSize,
                    lineHeight = lineHeight,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** How far [ToolPanelChip] fades a chip that cannot be tapped. */
private const val DISABLED_ALPHA = 0.4f

/**
 * Lays out a panel whose chip rows sit over a keypad (#1536). The keypad
 * takes what the rows leave, so in a short panel (the key rows back under a
 * tool while its focus switch is on, a short keyboard, landscape) it alone
 * shrank, down to keys too small to hit, while the chips kept their size.
 * When [chrome], the room the rows above it take at full size, would leave
 * the keypad's [keypadRows] less than [KeypadRowMin] each, the chips and the
 * gaps between their rows draw compact, so the two share the squeeze.
 * What is in it groups its long numbers where the setting asks.
 */
@Composable
private fun ChipsShareTheSqueeze(state: KeyboardUiState, chrome: Dp, keypadRows: Int, content: @Composable () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val compact = maxHeight - chrome < KeypadRowMin * keypadRows
        CompositionLocalProvider(
            LocalPanelChipSize provides if (compact) PanelChipSize.COMPACT else PanelChipSize.CHIP,
        ) {
            WithDigitGroups(state, content)
        }
    }
}

/** The keypad row height below which a panel's chips go compact; see [ChipsShareTheSqueeze]. */
private val KeypadRowMin = 36.dp

/** The gap above a chip row and around the amount row, smaller while the chips are compact. */
@Composable
private fun chipRowGap(): Dp = if (LocalPanelChipSize.current == PanelChipSize.COMPACT) 1.dp else 3.dp

@Composable
private fun KeypadButton(
    label: String,
    modifier: Modifier = Modifier,
    accent: Boolean = false,
    onClick: () -> Unit,
) {
    val kb = LocalKbTheme.current
    val feedback = LocalKeyPressFeedback.current
    // These are keys, so they dress like the key grid: the theme's key
    // shape and border, not the chip pair the panel buttons wear. With no key
    // shape that means no face, the accented = key included, the way the
    // grid's own enter key loses its colour.
    val shape = kb.keyShape()
    val lit = accent && kb.keysHaveFaces
    Box(
        modifier = modifier
            .padding(2.dp)
            .clip(shape)
            // Glass like the board's own keys, and only where those have faces.
            .then(if (kb.keysHaveFaces) Modifier.frostGlass(kb, shape, FrostSurface.KEYS) else Modifier)
            .background(if (lit) kb.toolCircleActive else kb.keyFace(kb.key))
            .panelKeyBorder(kb, shape)
            .clickable { feedback(); onClick() },
        contentAlignment = Alignment.Center,
    ) {
        val content = if (lit) kb.toolCircleActiveIcon else kb.keyLabel
        // The keypads spell backspace as ⌫ so their `when` can match it; drawn,
        // it is the same glyph the key grid's backspace wears.
        if (label == KEYPAD_BACKSPACE) {
            Icon(
                Icons.AutoMirrored.Outlined.Backspace,
                contentDescription = stringResource(CommonR.string.common_delete),
                tint = content,
                modifier = Modifier.size(22.dp),
            )
        } else {
            Text(
                label,
                color = content,
                fontSize = 17.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

/** The label a keypad gives its backspace key; [KeypadButton] draws it as an icon. */
private const val KEYPAD_BACKSPACE = "⌫"

// ---- symbols tool ----

/**
 * The id of the pseudo-category that holds the symbols used most recently.
 * It is a stored selection key, never shown, and never translated.
 */
internal const val SYMBOL_RECENTS_ID = "Recents"

/** The category ids the picker shows, with Recents first when it has any. */
private fun symbolCategoryIds(hasRecents: Boolean): List<String> = buildList {
    if (hasRecents) add(SYMBOL_RECENTS_ID)
    SymbolCatalog.categories.forEach { add(it.id) }
    add(SYMBOL_UNICODE_ID)
}

/** The category that is every character there is (#1038), browsed by block. */
internal const val SYMBOL_UNICODE_ID = "Unicode"

/** [id]'s symbols: the user's own where they gave some, else the built-in ones. */
private fun symbolsOf(state: KeyboardUiState, id: String): List<String> {
    if (id == SYMBOL_RECENTS_ID) return state.symbolRecents
    state.settings.symbolOverrides[id]?.let { own -> return own.split(' ').filter(String::isNotEmpty) }
    return SymbolCatalog.categories.firstOrNull { it.id == id }?.symbols.orEmpty()
}

/** The chip label for a category id. */
@Composable
private fun symbolCategoryName(id: String): String {
    if (id == SYMBOL_RECENTS_ID) return stringResource(R.string.ime_symbols_recents_label)
    if (id == SYMBOL_UNICODE_ID) return stringResource(R.string.ime_symbols_unicode_label)
    val category = SymbolCatalog.categories.firstOrNull { it.id == id } ?: return id
    return stringResource(category.nameRes)
}

/**
 * One-tap picker for the special characters people otherwise hunt down
 * online — fractions, math operators, Greek, arrows and friends. Tapping a
 * symbol types it and files it under Recents.
 */
/**
 * Category chips for the symbols tool, living in the [FullBleedTool] header
 * next to the back button (the reclaimed toolbar row's blank space does the
 * navigation work).
 */
@Composable
internal fun RowScope.SymbolCategoryChips(
    state: KeyboardUiState,
    selected: String,
    onSelect: (String) -> Unit,
) {
    val categoryIds = symbolCategoryIds(state.symbolRecents.isNotEmpty())
    val focusedChip = state.focusedIndex(FocusRegion.CHIPS)
    val shape = LocalKbTheme.current.chipShape()
    PanelHeaderChips {
        categoryIds.forEachIndexed { index, id ->
            ToolPanelChip(
                symbolCategoryName(id),
                selected = id == selected,
                modifier = Modifier.focusRing(index == focusedChip, shape),
            ) { onSelect(id) }
        }
    }
}

@Composable
internal fun SymbolsPanel(
    state: KeyboardUiState,
    onSymbol: (String) -> Unit,
    selectedCategory: String,
    onSelectCategory: (String) -> Unit = {},
    onUnicodeSearch: () -> Unit = {},
) {
    val recents = state.symbolRecents
    val symbols = symbolsOf(state, selectedCategory)

    val gridState = rememberLazyGridState()
    // The grid is Adaptive, so its width in cells is only knowable after layout.
    val columns by remember {
        derivedStateOf {
            gridState.layoutInfo.visibleItemsInfo.maxOfOrNull { it.column }?.plus(1) ?: 1
        }
    }
    PanelFocusTarget(
        panel = PanelMode.SYMBOLS,
        count = symbols.size,
        columns = columns,
        onActivate = { index -> symbols.getOrNull(index)?.let { onSymbol(SymbolCatalog.face(it)) } },
    )
    // Tab reaches the category chips, which are drawn in the panel header by
    // [SymbolCategoryChips] — the ids are recomputed here rather than hoisted,
    // so the header keeps owning its own selection.
    val categoryIds = symbolCategoryIds(recents.isNotEmpty())
    PanelFocusTarget(
        panel = PanelMode.SYMBOLS,
        region = FocusRegion.CHIPS,
        count = categoryIds.size,
        columns = categoryIds.size.coerceAtLeast(1),
        onActivate = { index -> categoryIds.getOrNull(index)?.let(onSelectCategory) },
    )
    val focused = state.focusedIndex()
    ScrollFocusIntoView(focused) { gridState.animateScrollToItem(it) }

    // A swipe sideways is the next category, and the chips follow it (#1038).
    val pager = rememberPagerState(
        initialPage = categoryIds.indexOf(selectedCategory).coerceAtLeast(0),
        pageCount = { categoryIds.size },
    )
    LaunchedEffect(selectedCategory) {
        val page = categoryIds.indexOf(selectedCategory)
        if (page >= 0 && page != pager.currentPage) pager.animateScrollToPage(page)
    }
    LaunchedEffect(pager, categoryIds) {
        snapshotFlow { pager.settledPage }.collect { page ->
            categoryIds.getOrNull(page)?.let { if (it != selectedCategory) onSelectCategory(it) }
        }
    }
    val hold = remember { SymbolHold() }
    Box(Modifier.fillMaxSize().onPlaced { hold.panel = it }) {
        HorizontalPager(state = pager, modifier = Modifier.fillMaxSize()) { page ->
            val id = categoryIds[page]
            if (id == SYMBOL_UNICODE_ID) {
                UnicodeBrowser(state.unicodeQuery, hold, onSymbol, onUnicodeSearch)
                return@HorizontalPager
            }
            val shown = id == selectedCategory
            val pageSymbols = symbolsOf(state, id)
            LazyVerticalGrid(
                state = if (shown) gridState else rememberLazyGridState(),
                columns = GridCells.Adaptive(minSize = 44.dp),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
            ) {
                itemsIndexed(pageSymbols, key = { _, symbol -> symbol }) { index, symbol ->
                    SymbolCell(symbol, shown && index == focused, hold, onSymbol)
                }
            }
        }
        SymbolHoldRow(hold)
    }
}

/** The width and height of one choice in [SymbolHoldRow]. */
private val SymbolHoldCell: Dp = 44.dp

/**
 * The symbol being held, and what it offers. [options] start with the symbol
 * itself and read away from where it sits: rightward, or leftward near the
 * panel's right edge, so the finger starts on the symbol wherever the row is.
 * Empty between holds.
 */
@Stable
private class SymbolHold {
    var options by mutableStateOf(emptyList<String>())
    var highlighted by mutableIntStateOf(0)
    var leftward by mutableStateOf(false)
    var offset by mutableStateOf(IntOffset.Zero)

    /** The held character's code and name, on the Unicode tab. */
    var caption by mutableStateOf<String?>(null)

    /** The panel, which [offset] is measured from. Written at layout, read at a hold. */
    var panel: LayoutCoordinates? = null

    /** Opens over [cell], or under it where the panel has no room above. */
    fun open(token: String, cell: LayoutCoordinates, cellPx: Int) {
        val panel = panel ?: return
        val shown = listOf(SymbolCatalog.face(token)) + SymbolCatalog.alternates(token)
        val at = panel.localPositionOf(cell, Offset.Zero)
        val rowWidth = shown.size * cellPx
        val left = at.x.toInt() - (cellPx - cell.size.width) / 2
        leftward = left + rowWidth > panel.size.width
        offset = IntOffset(
            (if (leftward) left + cellPx - rowWidth else left).coerceAtLeast(0),
            (at.y.toInt() - cellPx).takeIf { it >= 0 } ?: (at.y.toInt() + cell.size.height),
        )
        highlighted = 0
        options = shown
    }

    /** The choice under a finger [movedPx] sideways of where the hold began. */
    fun moveTo(movedPx: Float, cellPx: Int) {
        val steps = ((if (leftward) -movedPx else movedPx) / cellPx).roundToInt()
        highlighted = steps.coerceIn(0, options.lastIndex.coerceAtLeast(0))
    }

    fun close() {
        options = emptyList()
        caption = null
    }
}

/**
 * One symbol: a tap types it, and holding it opens [SymbolHoldRow] to slide
 * along (#1038). A plain flick would fight the grid, which scrolls that way and
 * pages sideways, so the row waits for the finger to stop.
 */
@Composable
private fun SymbolCell(
    token: String,
    focused: Boolean,
    hold: SymbolHold,
    onSymbol: (String) -> Unit,
    /** Whether holding it also says which character it is. */
    named: Boolean = false,
) {
    val kb = LocalKbTheme.current
    val face = SymbolCatalog.face(token)
    val type by rememberUpdatedState(onSymbol)
    val placed = remember { arrayOfNulls<LayoutCoordinates>(1) }
    Box(
        modifier = Modifier
            .height(42.dp)
            .clip(RoundedCornerShape(8.dp))
            .focusRing(focused)
            .onPlaced { placed[0] = it }
            .semantics {
                onClick {
                    type(face)
                    true
                }
            }
            .pointerInput(token) {
                val cellPx = SymbolHoldCell.roundToPx()
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var finished = false
                    var up: PointerInputChange? = null
                    withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                        up = waitForUpOrCancellation()
                        finished = true
                    }
                    if (finished) {
                        // Null when the grid or the pager took the finger.
                        up?.let {
                            it.consume()
                            type(face)
                        }
                        return@awaitEachGesture
                    }
                    val cell = placed[0] ?: return@awaitEachGesture
                    hold.open(token, cell, cellPx)
                    if (named) hold.caption = UnicodeSearch.caption(face.codePointAt(0))
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        change.consume()
                        if (!change.pressed) {
                            hold.options.getOrNull(hold.highlighted)?.let(type)
                            break
                        }
                        hold.moveTo(change.position.x - down.position.x, cellPx)
                    }
                    hold.close()
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        val label = SymbolCatalog.label(face)
        Text(
            label,
            color = kb.boardInk(),
            fontSize = if (label.length > 2) 11.sp else 20.sp,
        )
    }
}

/** What the held symbol offers, the one the finger is on picked out. */
@Composable
private fun BoxScope.SymbolHoldRow(hold: SymbolHold) {
    val options = hold.options
    if (options.isEmpty()) return
    val kb = LocalKbTheme.current
    hold.caption?.let { caption ->
        Text(
            caption,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(kb.popup)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            color = kb.popupText,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
    Row(
        modifier = Modifier
            .offset { hold.offset }
            .clip(RoundedCornerShape(10.dp))
            .background(kb.popup),
    ) {
        for (i in options.indices) {
            val index = if (hold.leftward) options.lastIndex - i else i
            val picked = index == hold.highlighted
            Box(
                modifier = Modifier
                    .size(SymbolHoldCell)
                    .background(if (picked) kb.popupSelected else Color.Transparent),
                contentAlignment = Alignment.Center,
            ) {
                val label = SymbolCatalog.label(options[index])
                Text(
                    label,
                    color = if (picked) kb.popupSelectedText else kb.popupText,
                    fontSize = if (label.length > 2) 11.sp else 20.sp,
                )
            }
        }
    }
}

/** One Unicode block in [UnicodeBrowser]: its name, and where it starts in the list of characters. */
private class UnicodeBlockStart(val name: String, val index: Int)

private class UnicodeTable(val codePoints: IntArray, val blocks: List<UnicodeBlockStart>)

/** Every character this phone's Java knows, in order, with no controls, surrogates or private use. */
private fun unicodeTable(): UnicodeTable {
    val points = ArrayList<Int>(160_000)
    val blocks = ArrayList<UnicodeBlockStart>(340)
    var block: Character.UnicodeBlock? = null
    for (cp in 0x20..0x3FFFF) {
        if (!Character.isDefined(cp)) continue
        when (Character.getType(cp).toByte()) {
            Character.CONTROL, Character.SURROGATE, Character.PRIVATE_USE -> continue
        }
        val here = Character.UnicodeBlock.of(cp)
        if (here != null && here != block) {
            block = here
            val name = here.toString().split('_').joinToString(" ") { it.lowercase().replaceFirstChar(Char::uppercase) }
            blocks.add(UnicodeBlockStart(name, points.size))
        }
        points.add(cp)
    }
    return UnicodeTable(points.toIntArray(), blocks)
}

/**
 * The Unicode tab: a chip per block over a grid of everything, loaded off the
 * main thread, or what [query] finds while the search is open.
 */
@Composable
private fun UnicodeBrowser(query: String?, hold: SymbolHold, onSymbol: (String) -> Unit, onSearch: () -> Unit) {
    val table by produceState<UnicodeTable?>(null) { value = withContext(Dispatchers.Default) { unicodeTable() } }
    val loaded = table ?: return
    if (query != null) {
        UnicodeResults(query, loaded, hold, onSymbol)
        return
    }
    val grid = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize()) {
        // The gap under the chips is theirs, so it stays when the characters
        // scroll up to it (#1656).
        LazyRow(
            modifier = Modifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp, top = 2.dp, bottom = PanelMetrics.RowGap),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            item { ToolPanelChip(stringResource(R.string.ime_symbols_unicode_search), selected = false, onClick = onSearch) }
            items(loaded.blocks.size) { i ->
                val block = loaded.blocks[i]
                ToolPanelChip(block.name, selected = false) { scope.launch { grid.scrollToItem(block.index) } }
            }
        }
        LazyVerticalGrid(
            state = grid,
            columns = GridCells.Adaptive(minSize = 44.dp),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 8.dp, end = 8.dp, bottom = 2.dp),
        ) {
            items(loaded.codePoints.size) { i ->
                SymbolCell(String(Character.toChars(loaded.codePoints[i])), false, hold, onSymbol, named = true)
            }
        }
    }
}

/** What the search found. Reads the names off the main thread, a moment after the last key. */
@Composable
private fun UnicodeResults(query: String, table: UnicodeTable, hold: SymbolHold, onSymbol: (String) -> Unit) {
    val found by produceState(emptyList<Int>(), query) {
        delay(UNICODE_SEARCH_DELAY_MS)
        value = withContext(Dispatchers.Default) { UnicodeSearch.search(query, table.codePoints) { ensureActive() } }
    }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 44.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
    ) {
        items(found.size) { i ->
            SymbolCell(String(Character.toChars(found[i])), false, hold, onSymbol, named = true)
        }
    }
}

private const val UNICODE_SEARCH_DELAY_MS = 150L

/** The Unicode search's box, in the panel's header where the category chips were. */
@Composable
internal fun RowScope.UnicodeSearchBar(state: KeyboardUiState, onClose: () -> Unit) {
    val kb = LocalKbTheme.current
    PanelField(
        query = state.unicodeQuery.orEmpty(),
        placeholder = stringResource(R.string.ime_symbols_unicode_search_hint),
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
            stringResource(R.string.ime_symbols_unicode_search_close),
            tint = kb.toolbarIcon,
            onClick = onClose,
        )
    }
}

// ---- calculator tool ----

/**
 * The calculator/converter panels' service callbacks, bundled into one
 * [KeyboardScreen] parameter on purpose: its caller sits against the JVM's
 * 64K method-size ceiling, where every added parameter costs bytecode.
 */
data class ConverterCallbacks(
    /** The calculator expression changed — soft keypad edits route here. */
    val onCalcEdit: (String) -> Unit = {},
    val onCalcToggleDegrees: () -> Unit = {},
    /**
     * A key of the calculator's keypad (#1536): typed at the expression's
     * caret, over a selection if there is one, as a physical key would be.
     */
    val onCalcType: (String) -> Unit = {},
    /** The keypad's backspace: the character before the caret, or the selection. */
    val onCalcBackspace: () -> Unit = {},
    /** The calculator's equation page (#1574). */
    val onCalcSheet: (com.wasimaster.wmkeyboard.ime.calc.CalcSheetAction) -> Unit = {},
    /** The converters' typed amount changed. */
    val onConverterEdit: (String) -> Unit = {},
    /** A digit or the point from the converters' keypad, typed at the amount's caret (#1536). */
    val onConverterType: (String) -> Unit = {},
    /** The converters' backspace, at the amount's caret. */
    val onConverterBackspace: () -> Unit = {},
    val onUnitSelection: (String) -> Unit = {},
    val onCurrencyPairChange: (String, String) -> Unit = { _, _ -> },
    val onCurrencyRefresh: () -> Unit = {},
    /** Opens the search for a currency, for one side of the pair; null shuts it. */
    val onCurrencySearch: (CurrencySearchEntry?) -> Unit = {},
    /** A currency the search found, for the side it was opened for. */
    val onCurrencyFound: (String) -> Unit = {},
    /**
     * Reads the rates page on the clipboard (#1590). Called back with null
     * once its rates are saved, or with what was wrong with it.
     */
    val onRatesPaste: ((String?) -> Unit) -> Unit = {},
    /** Opens a rates page in the browser. */
    val onRatesOpen: (String) -> Unit = {},
    val onRatesCopyLink: (String) -> Unit = {},
    /** One of the rows or keypads of [CalcRows] put in another order (#1536), or back as shipped with null. */
    val onArrange: (String, List<String>?) -> Unit = { _, _ -> },
)

/**
 * Scientific calculator in the tool viewbox. The result is evaluated live
 * as the expression grows; `=` collapses the expression to its result and
 * Insert types the result at the cursor.
 *
 * The expression lives on [KeyboardUiState.calcExpression], not in panel
 * memory: a physical keyboard types into it through the service's buffer
 * routing, and the chip prefill is seeded there by the service on open.
 */
@Composable
internal fun CalculatorPanel(
    state: KeyboardUiState,
    onInsert: (String) -> Unit,
    callbacks: ConverterCallbacks = ConverterCallbacks(),
) {
    val kb = LocalKbTheme.current
    val expression = state.calcExpression
    val degrees = state.settings.calcDegrees
    val precision = state.settings.calcPrecision
    // A sum CalcEngine cannot read but Numbat might ("5 ft + 30 cm -> m")
    // asks for Numbat's library the first time one is typed, and is answered
    // off the main thread once it is here. Plain sums never wait for it.
    val route = remember(expression, degrees) { CalcRouting.route(expression, degrees) }
    val numbatState by Numbat.gate.state.collectAsState()
    val rates = (state.currency as? CurrencyUi.Ready)?.rates
    // The sum the library was last asked for; see below. Not state: nothing redraws on it.
    val numbatAskedFor = remember { arrayOfNulls<String>(1) }
    val numbatOutcome by produceState<Numbat.Outcome?>(null, route, expression, numbatState, rates) {
        value = null
        if (route != CalcRouting.Route.NUMBAT) return@produceState
        if (numbatState != ModuleState.Installed) {
            // Not asked again on the failure it ends in: that would turn the
            // reason back into "getting the library" and ask on and on
            // (Telegram 12443). The next change to the sum asks afresh.
            val failed = (numbatState as? ModuleState.Missing)?.failed == true
            if (!failed || numbatAskedFor[0] != expression) {
                numbatAskedFor[0] = expression
                Numbat.requestLibrary()
            }
            return@produceState
        }
        value = withContext(Dispatchers.Default) {
            Numbat.evaluate(CalcRouting.forNumbat(expression), Numbat.DEFAULT_DIGITS, rates)
        }
    }
    val result = remember(expression, degrees, precision, numbatOutcome, numbatState) {
        if (expression.isBlank()) return@remember null
        val calc = runCatching { CalcEngine.format(CalcEngine.evaluate(expression, degrees), precision) }
        if (calc.isSuccess || route != CalcRouting.Route.NUMBAT) return@remember calc
        when (val outcome = numbatOutcome) {
            is Numbat.Outcome.Answer -> Result.success(Numbat.format(outcome, precision))
            is Numbat.Outcome.Failure -> Numbat.error(outcome)?.let { Result.failure(it) } ?: calc
            null -> when (val module = numbatState) {
                is ModuleState.Installing -> Result.failure(CalcEngine.CalcException(ToolsR.string.core_tools_calc_error_units_fetching))
                is ModuleState.Missing -> if (module.failed || module.consent != null) {
                    // Why it did not come: Play's refusal, no space, the connection.
                    val reason = ModuleFailure.message(module, ToolsR.string.core_tools_calc_error_units_missing)
                    Result.failure(CalcEngine.CalcException(reason.res, reason.arg))
                } else {
                    calc
                }
                // Installed, and the answer is on its way.
                ModuleState.Installed -> calc
            }
        }
    }

    // Every key goes in at the caret (#1536), the same caret a tap on the
    // display, the arrow keys or a physical keyboard moves.
    fun append(text: String) {
        callbacks.onCalcType(text)
    }

    // The keypad has no focus region on purpose — physical keys type the
    // expression directly. The ring covers the scientific row and Insert.
    // C, the functions and the trig unit, in the order the user dragged them into (#1536).
    val orders = state.settings.toolbox.calc.order
    val functions = remember(orders) { CalcFunctions.inOrder(orders[CalcRows.FUNCTIONS]) { it } }
    val runFunction: (String) -> Unit = { id ->
        when (id) {
            CALC_CLEAR -> callbacks.onCalcEdit("")
            CALC_TRIG_UNIT -> callbacks.onCalcToggleDegrees()
            else -> append(id)
        }
    }
    PanelFocusTarget(
        panel = PanelMode.CALCULATOR,
        region = FocusRegion.CHIPS,
        count = functions.size,
        columns = functions.size,
    ) { index -> functions.getOrNull(index)?.let(runFunction) }
    PanelFocusTarget(
        panel = PanelMode.CALCULATOR,
        region = FocusRegion.ACTIONS,
        count = if (result?.isSuccess == true) 1 else 0,
        columns = 1,
    ) { result?.getOrNull()?.let(onInsert) }
    val focusedChip = state.focusedIndex(FocusRegion.CHIPS)

    // The display and the function row over four keypad rows; sideways the
    // functions are keys beside the keypad and nothing needs to share.
    ChipsShareTheSqueeze(state, chrome = CalcChrome, keypadRows = 4) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        // Display: expression, live result, insert.
        val displayShape = kb.cardShape()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(displayShape)
                .frostGlass(kb, displayShape, FrostSurface.CHIPS)
                .background(kb.chip)
                .chipBorder(kb, displayShape)
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // The focus switch (#665): the physical keys and the key rows type
            // into the app's field while it is on; this keypad still edits here.
            val caretHandle = LocalCaptureCaret.current
            FieldFocusSwitch(caretHandle, Modifier.padding(end = 6.dp))
            Column(Modifier.weight(1f)) {
                // The expression with its caret (#1536): a tap puts the caret
                // between two characters, so a digit early in a long sum can be
                // fixed without deleting back to it. Only while this is the
                // field with the keys; the floating box's copy just appends.
                SearchQueryText(
                    query = expression,
                    placeholder = "0",
                    active = state.panelFieldTarget() == CaptureTarget.CALC,
                    textColor = kb.chipText,
                    placeholderColor = kb.chipText,
                    fontSize = 16.sp,
                    modifier = Modifier.fillMaxWidth(),
                    alignEnd = true,
                    focusSwitch = false,
                )
                // The engine reports a failure as a string resource plus the
                // piece of the expression it names, so the wording follows the
                // language the keyboard is read in.
                val failure = result?.exceptionOrNull() as? CalcEngine.CalcException
                val failureText = failure?.let {
                    stringResource(it.messageRes, it.detail)
                }
                val resultText = result?.fold(
                    onSuccess = { "= ${groupedNumbers(it)}" },
                    onFailure = { failureText ?: "…" },
                )
                // The line is always laid out, blank on an empty expression,
                // so the first key pressed does not grow the display and push
                // the keypad down (issue #546).
                Text(
                    resultText ?: " ",
                    color = if (result?.isSuccess == true) kb.accent else kb.secondaryText,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.End,
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (caretHandle.toApp) Modifier.alpha(FieldToAppAlpha) else Modifier),
                )
            }
            if (result?.isSuccess == true) {
                Spacer(Modifier.width(8.dp))
                ToolPanelChip(
                    stringResource(R.string.ime_calc_insert_action),
                    modifier = Modifier.focusRing(
                        state.focusedIndex(FocusRegion.ACTIONS) == 0,
                    ),
                ) {
                    onInsert(result.getOrThrow())
                }
            }
        }
        // Tapping the unit chip flips the trig unit and persists it — the
        // same switch the tool's settings page carries, within reach of `sin(`.
        val trigUnit = if (degrees) {
            stringResource(R.string.ime_calc_degrees_label)
        } else {
            stringResource(R.string.ime_calc_radians_label)
        }
        // Keypad. Desk-calculator order by default; the phone layout puts
        // 1 2 3 on top to match the numpad's dialer order (issue #294).
        // Only the digits swap — the operator columns stay where they are.
        val phone = state.settings.calcPhoneLayout
        val rows = listOf(
            listOf(if (phone) "1" else "7", if (phone) "2" else "8", if (phone) "3" else "9", "÷", "⌫"),
            listOf("4", "5", "6", "×", "("),
            listOf(if (phone) "7" else "1", if (phone) "8" else "2", if (phone) "9" else "3", "−", ")"),
            listOf("0", ".", "%", "+", "="),
        )
        val keyOrder = orders[CalcRows.KEYPAD]
        // Sideways there is no row for the chip that ends the arranging.
        val sideways = shortLandscape()
        val swap: (Int, Int) -> Unit = { a, b ->
            callbacks.onArrange(CalcRows.KEYPAD, swappedPlaces(keyOrder, rows.sumOf { it.size }, a, b))
        }
        val keypad = @Composable { modifier: Modifier ->
            MathKeyGrid(rows.arranged(keyOrder), modifier, onSwap = swap.takeIf { MathToolMemory.arranging && !sideways }) { label, keyModifier ->
                KeypadButton(label, modifier = keyModifier, accent = label == "=") {
                    when (label) {
                        "⌫" -> callbacks.onCalcBackspace()
                        "=" -> result?.onSuccess { callbacks.onCalcEdit(it) }
                        else -> append(label)
                    }
                }
            }
        }
        if (sideways) {
            // Sideways the panel is wide and short, and a row of chips over
            // the keypad cost it a row it could not spare (issue #370): the
            // functions go beside the keypad instead, as keys in rows of
            // their own. Ring indices as in the chip row.
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(top = 3.dp),
            ) {
                Column(Modifier.weight(CalcFunctionsWeight)) {
                    functions.chunked(CalcFunctionColumns).forEachIndexed { rowIndex, row ->
                        Row(Modifier.weight(1f)) {
                            row.forEachIndexed { column, id ->
                                val index = rowIndex * CalcFunctionColumns + column
                                KeypadButton(
                                    if (id == CALC_TRIG_UNIT) trigUnit else id.trimEnd('(', ' '),
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .focusRing(focusedChip == index),
                                ) { runFunction(id) }
                            }
                        }
                    }
                }
                keypad(Modifier.weight(1f))
            }
        } else {
            // Scientific row. Ring indices mirror the CHIPS publisher above.
            // A chip held and dragged takes another place (#1536).
            val arranging = MathToolMemory.arranging
            DragTagRow(
                tags = if (arranging) emptyList() else functions,
                onMove = { callbacks.onArrange(CalcRows.FUNCTIONS, it) },
                modifier = Modifier.fillMaxWidth().padding(vertical = chipRowGap()),
                spacing = 5.dp,
                onTap = runFunction,
                trailing = {
                    ArrangeChips(custom = keyOrder != null || CalcRows.FUNCTIONS in orders) {
                        callbacks.onArrange(CalcRows.KEYPAD, null)
                        callbacks.onArrange(CalcRows.FUNCTIONS, null)
                    }
                },
            ) { id, _ ->
                ToolPanelChip(
                    if (id == CALC_TRIG_UNIT) trigUnit else id.trimEnd('(', ' '),
                    selected = id == CALC_TRIG_UNIT,
                    modifier = Modifier.focusRing(focusedChip == functions.indexOf(id)),
                    onClick = null,
                )
            }
            keypad(Modifier.weight(1f))
        }
    }
    }
}

/** The function row's chips that type nothing: clear, and degrees or radians. */
private const val CALC_CLEAR = "C"
private const val CALC_TRIG_UNIT = "deg"

/** The function row as shipped, each chip by what it types. */
private val CalcFunctions = listOf(
    CALC_CLEAR, "sin(", "cos(", "tan(", "π", "e", "^", "√", "ln(", "log(", "abs(", "mod ", CALC_TRIG_UNIT,
)

/** The calculator's display and function row at full size, over its keypad. */
private val CalcChrome = 88.dp

/**
 * Sideways, the calculator's functions sit beside its keypad in rows of this
 * many — C, eleven functions and the trig unit make four rows, the keypad's
 * own four.
 */
private const val CalcFunctionColumns = 4

/** The functions' share of the row beside the keypad, whose share is 1. */
private const val CalcFunctionsWeight = 0.8f

// ---- shared converter scaffolding ----

/** Digits-and-dot keypad used by the unit and currency converters. */
@Composable
private fun ConverterKeypad(
    modifier: Modifier = Modifier,
    callbacks: ConverterCallbacks,
    /** Turns the amount's sign round, on a ± key; null where no amount goes below zero. */
    onSign: (() -> Unit)? = null,
) {
    val rows = listOf(
        listOf("7", "8", "9"),
        listOf("4", "5", "6"),
        listOf("1", "2", "3"),
        if (onSign == null) listOf(".", "0", "⌫") else listOf("±", "0", ".", "⌫"),
    )
    Column(modifier) {
        for (row in rows) {
            Row(Modifier.weight(1f)) {
                for (label in row) {
                    KeypadButton(
                        label,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    ) {
                        // At the amount's caret (#1536). The service keeps the
                        // rules: one point, and no more than the field holds.
                        when (label) {
                            "⌫" -> callbacks.onConverterBackspace()
                            "±" -> onSign?.invoke()
                            else -> callbacks.onConverterType(label)
                        }
                    }
                }
            }
        }
    }
}

/**
 * The converters' typed amount and its unit (#1536): the amount with a caret
 * that a tap places, so one digit of it can be changed without retyping the
 * rest; the unit after it, outside the field, since it is not typed.
 */
@Composable
private fun ConverterAmount(state: KeyboardUiState, value: String, unit: String, modifier: Modifier = Modifier) {
    val kb = LocalKbTheme.current
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        SearchQueryText(
            query = value,
            placeholder = "",
            active = state.panelFieldTarget() == CaptureTarget.CONVERTER,
            textColor = kb.modifierKeyText,
            placeholderColor = kb.secondaryText,
            fontSize = 14.sp,
            modifier = Modifier.weight(1f),
            alignEnd = true,
            focusSwitch = false,
        )
        Text(
            " $unit",
            color = kb.modifierKeyText,
            fontSize = 14.sp,
            maxLines = 1,
        )
    }
}

// ---- unit converter tool ----

/**
 * Unit converter: pick a category, a from/to unit pair, type a value on
 * the keypad and insert the result. Everything converts locally. The
 * selection persists (via [onSelectionChange]) so the panel reopens on
 * whatever was converted last.
 */
@Composable
internal fun UnitConverterPanel(
    state: KeyboardUiState,
    onInsert: (String) -> Unit,
    callbacks: ConverterCallbacks = ConverterCallbacks(),
    onPrefillConsumed: () -> Unit = {},
) {
    val onSelectionChange = callbacks.onUnitSelection
    val kb = LocalKbTheme.current
    // "Cat|from|to;Cat|from|to;…" — every category keeps its own unit pair,
    // and the last-used category leads the list (it's what the panel reopens
    // on). Matching is by name/symbol, not index, so a units-list change in
    // an update degrades to the defaults instead of picking a wrong unit.
    val savedEntries = state.settings.unitConvertLast.split(';').mapNotNull { entry ->
        val parts = entry.split('|')
        if (parts.size == 3) Triple(parts[0], parts[1], parts[2]) else null
    }
    // Opened from a "1 ft" chip: the category, pair and amount all arrive
    // together and outrank the remembered selection. Snapshotted at first
    // composition because the service clears the prefill immediately after.
    val prefill = remember { state.toolPrefill as? ToolPrefill.Units }
    LaunchedEffect(Unit) { if (prefill != null) onPrefillConsumed() }
    var categoryIndex by rememberSaveable {
        mutableIntStateOf(
            UnitConvert.categories
                .indexOfFirst { it.id == (prefill?.category ?: savedEntries.firstOrNull()?.first) }
                .takeIf { it >= 0 } ?: 0
        )
    }
    val category = UnitConvert.categories[categoryIndex.coerceIn(UnitConvert.categories.indices)]
    fun savedUnit(pick: (Triple<String, String, String>) -> String, fallback: Int): Int =
        savedEntries.firstOrNull { it.first == category.id }?.let { entry ->
            category.units.indexOfFirst { it.symbol == pick(entry) }.takeIf { it >= 0 }
        } ?: fallback
    /** The prefilled unit, but only while the panel is on its category. */
    fun prefilledUnit(pick: (ToolPrefill.Units) -> String): Int? =
        prefill?.takeIf { it.category == category.id }
            ?.let { category.units.indexOfFirst { unit -> unit.symbol == pick(it) } }
            ?.takeIf { it >= 0 }
    var fromIndex by rememberSaveable(categoryIndex) {
        mutableIntStateOf(prefilledUnit { it.from } ?: savedUnit({ it.second }, 0))
    }
    var toIndex by rememberSaveable(categoryIndex) {
        mutableIntStateOf(prefilledUnit { it.to } ?: savedUnit({ it.third }, 1))
    }
    // The amount lives on the service (physical keys type into it); the
    // prefill's value is seeded there by onPanelChange, not here.
    val value = state.converterValue

    val from = category.units.getOrElse(fromIndex) { category.units.first() }
    val to = category.units.getOrElse(toIndex) { category.units.last() }
    LaunchedEffect(category.id, from.symbol, to.symbol) {
        val others = savedEntries.filter { it.first != category.id }
        val encoded = (listOf(Triple(category.id, from.symbol, to.symbol)) + others)
            .joinToString(";") { "${it.first}|${it.second}|${it.third}" }
        onSelectionChange(encoded)
    }
    val amount = value.toDoubleOrNull()
    val converted = amount?.let { UnitConvert.convert(it, from, to) }
    val finite = converted?.takeIf { !it.isNaN() && !it.isInfinite() }
    // A length in feet reads as feet and inches unless the setting says
    // otherwise. A compound reading is inserted whole — "3 ft 3.37 in" means
    // nothing without its two units — where a plain result still inserts the
    // bare number, which is what a field being converted into wants.
    val compound = finite?.takeIf { state.settings.compoundUnits }?.let {
        CompoundUnits.format(
            it,
            to.symbol,
            CompoundUnits.Style.SYMBOL,
            state.settings.calcPrecision.coerceAtMost(2),
        )
    }
    val plainText = finite?.let { CalcEngine.format(it, state.settings.calcPrecision) }
    val resultText = compound ?: plainText?.let { "$it ${to.symbol}" }
    val insertText = compound ?: plainText

    // Ring regions. From and to publish as one 2×n grid so Down/Up crosses
    // between the rows; the keypad stays ring-free (physical digits type).
    // The chips in the order the user dragged them into (#1536), as places in
    // the catalogue, which is what the panel remembers its picks by.
    val orders = state.settings.toolbox.calc.order
    val shownCategories = remember(orders) {
        UnitConvert.categories.indices.toList().inOrder(orders[CalcRows.CATEGORIES]) { UnitConvert.categories[it].id }
    }
    val shownUnits = remember(orders, category) {
        category.units.indices.toList().inOrder(orders[CalcRows.units(category.id)]) { category.units[it].symbol }
    }
    val onMoveUnits: (List<String>) -> Unit = { callbacks.onArrange(CalcRows.units(category.id), it) }
    val unitCount = category.units.size
    PanelFocusTarget(
        panel = PanelMode.UNIT_CONVERT,
        region = FocusRegion.CATEGORIES,
        count = UnitConvert.categories.size,
        columns = UnitConvert.categories.size,
    ) { index -> shownCategories.getOrNull(index)?.let { categoryIndex = it } }
    PanelFocusTarget(
        panel = PanelMode.UNIT_CONVERT,
        region = FocusRegion.CHIPS,
        count = unitCount * 2,
        columns = unitCount.coerceAtLeast(1),
    ) { index ->
        when {
            index < unitCount -> fromIndex = shownUnits[index]
            index < unitCount * 2 -> toIndex = shownUnits[index - unitCount]
        }
    }
    PanelFocusTarget(
        panel = PanelMode.UNIT_CONVERT,
        region = FocusRegion.ACTIONS,
        count = if (resultText != null) 2 else 1,
        columns = 2,
    ) { index ->
        when (index) {
            0 -> { val tmp = fromIndex; fromIndex = toIndex; toIndex = tmp }
            1 -> insertText?.let(onInsert)
        }
    }
    val focusedCategory = state.focusedIndex(FocusRegion.CATEGORIES)
    val focusedChip = state.focusedIndex(FocusRegion.CHIPS)
    val focusedAction = state.focusedIndex(FocusRegion.ACTIONS)

    ChipsShareTheSqueeze(state, chrome = UnitChrome, keypadRows = 4) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        DragTagRow(
            tags = shownCategories.map { UnitConvert.categories[it].id },
            onMove = { callbacks.onArrange(CalcRows.CATEGORIES, it) },
            modifier = Modifier.fillMaxWidth(),
            spacing = 5.dp,
            onTap = { id -> UnitConvert.categories.indexOfFirst { it.id == id }.takeIf { it >= 0 }?.let { categoryIndex = it } },
        ) { id, _ ->
            val index = UnitConvert.categories.indexOfFirst { it.id == id }
            ToolPanelChip(
                stringResource(UnitConvert.categories[index].nameRes),
                selected = index == categoryIndex,
                modifier = Modifier.focusRing(focusedCategory != null && shownCategories.getOrNull(focusedCategory) == index),
                onClick = null,
            )
        }
        UnitChipRow(
            label = stringResource(R.string.ime_converter_from_label),
            units = category.units,
            shown = shownUnits,
            selected = fromIndex,
            focused = focusedChip?.takeIf { it < unitCount },
            onMove = onMoveUnits,
        ) { fromIndex = it }
        UnitChipRow(
            label = stringResource(R.string.ime_converter_to_label),
            units = category.units,
            shown = shownUnits,
            selected = toIndex,
            focused = focusedChip?.takeIf { it >= unitCount }?.minus(unitCount),
            onMove = onMoveUnits,
        ) { toIndex = it }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = chipRowGap()),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FieldFocusSwitch(LocalCaptureCaret.current, Modifier.fieldButtonRoom(), rowButtonSide())
            ConverterAmount(state, value, from.symbol, Modifier.weight(1f))
            KitIconButton(
                Icons.Outlined.SwapHoriz,
                stringResource(R.string.ime_units_swap_desc),
                onClick = { val tmp = fromIndex; fromIndex = toIndex; toIndex = tmp },
                size = 30.dp,
                tint = kb.accent,
                focused = focusedAction == 0,
            )
            Text(
                groupedNumbers(resultText.orEmpty()),
                color = kb.accent,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (resultText != null) {
                ToolPanelChip(
                    stringResource(R.string.ime_units_insert_action),
                    modifier = Modifier.focusRing(focusedAction == 1),
                ) {
                    insertText?.let(onInsert)
                }
            }
        }
        // Still there for a minus carried over to another category, to take it off.
        val signed = category.id == UnitConvert.TEMPERATURE || value.startsWith('-')
        ConverterKeypad(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            callbacks = callbacks,
            onSign = if (signed) {
                { callbacks.onConverterEdit(if (value.startsWith('-')) value.drop(1) else "-$value") }
            } else {
                null
            },
        )
    }
    }
}

/** The unit converter's category, from and to rows and its amount row at full size. */
private val UnitChrome = 134.dp

/** The currency converter's from and to rows, its amount row and the rates' age at full size. */
private val CurrencyChrome = 117.dp

@Composable
private fun UnitChipRow(
    label: String,
    units: List<UnitConvert.ConvUnit>,
    /** The order they are in, as places in [units]. */
    shown: List<Int>,
    selected: Int,
    /** The one the hardware ring is on, counted along the row. */
    focused: Int? = null,
    onMove: (List<String>) -> Unit,
    onSelect: (Int) -> Unit,
) {
    val kb = LocalKbTheme.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = chipRowGap()),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = kb.secondaryText, fontSize = 10.sp, modifier = Modifier.width(34.dp))
        val symbols = shown.map { units[it].symbol }
        DragTagRow(
            tags = symbols,
            onMove = onMove,
            modifier = Modifier.weight(1f),
            spacing = 4.dp,
            onTap = { symbol -> units.indexOfFirst { it.symbol == symbol }.takeIf { it >= 0 }?.let(onSelect) },
        ) { symbol, _ ->
            ToolPanelChip(
                symbol,
                selected = symbol == units.getOrNull(selected)?.symbol,
                modifier = Modifier.focusRing(focused != null && symbols.getOrNull(focused) == symbol),
                onClick = null,
            )
        }
    }
}

// ---- currency converter tool ----

/**
 * Currency converter on free keyless rate APIs. Rates come as one
 * USD-based table and cross-convert locally; the from/to pair persists
 * via [onPairChange].
 */
@Composable
internal fun CurrencyPanel(
    state: KeyboardUiState,
    callbacks: ConverterCallbacks = ConverterCallbacks(),
    onInsert: (String) -> Unit,
    onPrefillConsumed: () -> Unit = {},
) {
    val kb = LocalKbTheme.current
    val onPairChange = callbacks.onCurrencyPairChange
    val onRefresh = callbacks.onCurrencyRefresh
    // Opened from a "150 usd" chip: push its pair into settings (which is
    // where the panel reads from/to) before the first conversion is drawn.
    // The amount half of the prefill is seeded onto the service's buffer by
    // onPanelChange — physical keys type into it there.
    val prefill = remember { state.toolPrefill as? ToolPrefill.Currency }
    val amountText = state.converterValue
    LaunchedEffect(Unit) {
        prefill?.let {
            if (it.from != state.settings.currencyFrom || it.to != state.settings.currencyTo) {
                onPairChange(it.from, it.to)
            }
            onPrefillConsumed()
        }
    }
    val from = state.settings.currencyFrom
    val to = state.settings.currencyTo
    // Where a fetch has nothing to offer, the rates come by paste (#1590).
    var pasting by remember { mutableStateOf(false) }
    if (pasting) {
        RatesPasteFace(state, callbacks) { pasting = false }
        return
    }
    val offline = OfflineBuild.isThisBuild
    val context = LocalContext.current

    ChipsShareTheSqueeze(state, chrome = CurrencyChrome, keypadRows = 4) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        when (val currency = state.currency) {
            CurrencyUi.Loading -> ConverterMessage(stringResource(R.string.ime_currency_progress))
            is CurrencyUi.Error -> Column(
                Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                // Retry, then the way round it; only the second on the
                // offline build, where trying again can only fail.
                val retries = if (offline) 0 else 1
                PanelFocusTarget(
                    panel = PanelMode.CURRENCY,
                    region = FocusRegion.ACTIONS,
                    count = retries + 1,
                    columns = retries + 1,
                ) { index -> if (index < retries) onRefresh() else pasting = true }
                Text(
                    currency.message,
                    color = kb.secondaryText,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 24.dp),
                )
                Spacer(Modifier.height(8.dp))
                val focused = state.focusedIndex(FocusRegion.ACTIONS)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (!offline) {
                        ToolPanelChip(
                            stringResource(CommonR.string.common_retry),
                            modifier = Modifier.focusRing(focused == 0),
                        ) { onRefresh() }
                    }
                    ToolPanelChip(
                        stringResource(R.string.ime_currency_paste_action),
                        modifier = Modifier.focusRing(focused == retries),
                    ) { pasting = true }
                }
            }
            is CurrencyUi.Ready -> {
                val firstCodes = state.settings.toolbox.calc.order[CalcRows.CURRENCIES]
                val sections = remember(currency.rates, firstCodes) { codeSections(currency.rates, firstCodes) }
                val onMoveCodes: (List<String>) -> Unit = { callbacks.onArrange(CalcRows.CURRENCIES, it) }
                // The search types on the keyboard's own keys, which the box
                // and the full screen do not have.
                val searchable = state.panel == PanelMode.CURRENCY && !LocalInFloatingBox.current
                val search = state.toolText.currencySearch?.takeIf { searchable }
                if (search != null) {
                    CurrencyResults(state, search, currency.rates, callbacks.onCurrencyFound)
                    return@Column
                }
                val openSearch: ((Boolean) -> Unit)? = if (searchable) {
                    { forTo -> callbacks.onCurrencySearch(CurrencySearchEntry(forTo)) }
                } else {
                    null
                }
                val coinsShown = currency.rates.crypto.isNotEmpty()
                // A saved pair can name a coin that has since been switched
                // off, and a code the table no longer holds converts to
                // nothing at all; fall back rather than show a blank panel.
                val fromCode = inTableOr(from, currency.rates)
                val toCode = inTableOr(to, currency.rates, avoid = fromCode)
                // From and to publish as one 2×n grid over the flattened code
                // list, so Down crosses from the from-row into the to-row.
                val flatCodes = remember(sections) { sections.flatMap { it.codes } }
                val codeCount = flatCodes.size
                PanelFocusTarget(
                    panel = PanelMode.CURRENCY,
                    region = FocusRegion.CHIPS,
                    count = codeCount * 2,
                    columns = codeCount.coerceAtLeast(1),
                ) { index ->
                    when {
                        index < codeCount ->
                            flatCodes.getOrNull(index)?.let { onPairChange(it, toCode) }
                        else ->
                            flatCodes.getOrNull(index - codeCount)
                                ?.let { onPairChange(fromCode, it) }
                    }
                }
                val focusedChip = state.focusedIndex(FocusRegion.CHIPS)
                CurrencyChipRow(
                    stringResource(R.string.ime_converter_from_label),
                    sections,
                    fromCode,
                    coinsShown,
                    focusedCode = focusedChip?.takeIf { it < codeCount }
                        ?.let { flatCodes.getOrNull(it) },
                    onSearch = openSearch?.let { open -> { open(false) } },
                    onMove = onMoveCodes,
                ) { onPairChange(it, toCode) }
                CurrencyChipRow(
                    stringResource(R.string.ime_converter_to_label),
                    sections,
                    toCode,
                    coinsShown,
                    focusedCode = focusedChip?.takeIf { it >= codeCount }
                        ?.let { flatCodes.getOrNull(it - codeCount) },
                    onSearch = openSearch?.let { open -> { open(true) } },
                    onMove = onMoveCodes,
                ) { onPairChange(fromCode, it) }
                val amount = amountText.toDoubleOrNull()
                val converted = amount?.let {
                    CurrencyClient.convert(it, fromCode, toCode, currency.rates)
                }
                // Two decimals turn a fraction of a coin into "0", so a coin
                // result keeps its digits unless the user asked for a count.
                val resultText = converted?.let {
                    val coinDecimals = state.settings.rateSources.cryptoDecimals
                    when {
                        !currency.rates.isCrypto(toCode) ->
                            CalcEngine.format(it, state.settings.currencyDecimals)
                        coinDecimals > 0 -> CalcEngine.format(it, coinDecimals)
                        else -> CalcEngine.format(it, COIN_DECIMALS)
                    }
                }
                // The third button: newer rates, the way this build gets them.
                val onNewRates: () -> Unit = { if (offline) pasting = true else onRefresh() }
                val newRatesLabel = stringResource(
                    if (offline) R.string.ime_currency_paste_desc else R.string.ime_currency_refresh_desc,
                )
                // Fixed three slots — swap, Insert, refresh — so the ring's
                // index cannot shift when the result's validity flips; the
                // Insert slot just no-ops while there is nothing to insert.
                PanelFocusTarget(
                    panel = PanelMode.CURRENCY,
                    region = FocusRegion.ACTIONS,
                    count = 3,
                    columns = 3,
                ) { index ->
                    when (index) {
                        0 -> onPairChange(toCode, fromCode)
                        1 -> resultText?.let(onInsert)
                        2 -> onNewRates()
                    }
                }
                val focusedAction = state.focusedIndex(FocusRegion.ACTIONS)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = chipRowGap()),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FieldFocusSwitch(LocalCaptureCaret.current, Modifier.fieldButtonRoom(), rowButtonSide())
                    ConverterAmount(state, amountText, fromCode, Modifier.weight(1f))
                    KitIconButton(
                        Icons.Outlined.SwapHoriz,
                        stringResource(R.string.ime_currency_swap_desc),
                        onClick = { onPairChange(toCode, fromCode) },
                        size = 30.dp,
                        tint = kb.accent,
                        focused = focusedAction == 0,
                    )
                    Text(
                        if (resultText != null) "${groupedNumbers(resultText)} $toCode" else "",
                        color = kb.accent,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (resultText != null) {
                        ToolPanelChip(
                            stringResource(R.string.ime_currency_insert_action),
                            modifier = Modifier.focusRing(focusedAction == 1),
                        ) {
                            onInsert(resultText)
                        }
                    }
                    KitIconButton(
                        if (offline) Icons.Outlined.ContentPaste else Icons.Outlined.Refresh,
                        newRatesLabel,
                        onClick = onNewRates,
                        size = 30.dp,
                        focused = focusedAction == 2,
                    )
                }
                // How old the rates are, read again as the amount changes. On
                // pasted rates it opens the way to newer ones.
                val age = remember(currency, amountText) {
                    currency.pasted?.let { RatesText.pasted(context, it) } ?: RatesText.fetched(context, currency.fetchedAtMs)
                }
                Text(
                    age,
                    color = kb.secondaryText,
                    fontSize = 10.sp,
                    lineHeight = 13.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (currency.pasted != null) Modifier.clickable { pasting = true } else Modifier),
                )
                ConverterKeypad(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    callbacks = callbacks,
                )
            }
        }
    }
    }
}

/** Coin amounts keep enough places that a fraction of one never reads as zero. */
private const val COIN_DECIMALS = 12

/** One run of codes in the picker, under its own heading. */
private data class CodeSection(@StringRes val label: Int, val codes: List<String>)

/**
 * The picker list: the pinned favourites, then the coins in catalogue
 * order, then every other code alphabetically. With no coins in the table
 * the two remaining sections read as one flat list, exactly as before.
 * [first] is the user's own list for the pinned ones (#1536), coins and all.
 */
private fun codeSections(rates: CurrencyClient.Rates, first: List<String>? = null): List<CodeSection> {
    val pinned = first?.distinct() ?: CurrencyClient.popular
    val coins = if (first == null) rates.crypto else rates.crypto.filterNot { it in pinned }
    val popular = pinned.filter { it in rates.rates }
    val rest = rates.rates.keys
        .filterNot { it in pinned || it in coins }
        .sorted()
    return buildList {
        add(CodeSection(R.string.ime_currency_section_popular, popular))
        if (coins.isNotEmpty()) {
            val ordered = CryptoCatalog.coins.map { it.code }.filter { it in coins } +
                coins.filterNot { CryptoCatalog.isKnown(it) }.sorted()
            add(CodeSection(R.string.ime_currency_section_crypto, ordered))
        }
        add(CodeSection(R.string.ime_currency_section_all, rest))
    }
}

/** Every code in the order the picker lists them, which is the order its search answers in. */
internal fun currencyPickerCodes(rates: CurrencyClient.Rates): List<String> = codeSections(rates).flatMap { it.codes }

/** [code] if the table still carries it, else the first pinned code that it does. */
private fun inTableOr(
    code: String,
    rates: CurrencyClient.Rates,
    avoid: String? = null,
): String {
    if (rates.rates.containsKey(code) && code != avoid) return code
    return CurrencyClient.popular.firstOrNull { it in rates.rates && it != avoid }
        ?: rates.rates.keys.firstOrNull { it != avoid }
        ?: code
}

@Composable
private fun CurrencyChipRow(
    label: String,
    sections: List<CodeSection>,
    selected: String,
    showHeadings: Boolean,
    focusedCode: String? = null,
    onSearch: (() -> Unit)? = null,
    /** The user's own first currencies, after one was held and moved (#1536). */
    onMove: (List<String>) -> Unit,
    onSelect: (String) -> Unit,
) {
    val kb = LocalKbTheme.current
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    var lifted by remember { mutableStateOf<String?>(null) }
    var shift by remember { mutableFloatStateOf(0f) }
    val first by rememberUpdatedState(sections.first().codes)
    val latestMove by rememberUpdatedState(onMove)
    val latestSelect by rememberUpdatedState(onSelect)
    // Held and let go, a currency goes to the front; held and dragged, to
    // where it is dropped among the first ones, or out of them.
    val moveLabel = stringResource(R.string.ime_currency_to_front)
    val toFront: (String) -> Unit = { code ->
        latestMove(listOf(code) + first.filter { it != code })
        scope.launch { listState.scrollToItem(0) }
    }
    val drop: (String, Float) -> Unit = drop@{ code, travelled ->
        val onScreen = listState.layoutInfo.visibleItemsInfo
        val own = onScreen.firstOrNull { it.key == code } ?: return@drop
        val middle = own.offset + own.size / 2f + travelled
        val others = first.filter { it != code }
        // The one it was dropped after. Nothing, or the first heading, is the
        // left end: in front of the first one showing.
        val after = onScreen.lastOrNull { it.key != code && it.offset + it.size / 2f < middle }
        val at = if (after == null || after.key == sections.first().label) {
            val next = onScreen.mapNotNull { it.key as? String }.firstOrNull { it in others }
            others.indexOf(next).coerceAtLeast(0)
        } else {
            others.indexOf(after.key as? String) + 1
        }
        if (at > 0 || after == null || after.key == sections.first().label) {
            latestMove(others.toMutableList().apply { add(at, code) })
        } else if (code in first && others.isNotEmpty()) {
            // Past the first ones: a currency of theirs goes back to the rest.
            latestMove(others)
        }
    }
    // The coin section sits between the favourites and the long alphabetical
    // tail, so without this the chip that is actually selected is usually
    // scrolled off the row.
    // Not after one is moved, which would jump away from where it was put.
    LaunchedEffect(selected, sections.sumOf { it.codes.size }, showHeadings) {
        val index = flatIndexOf(selected, sections, showHeadings)
        if (index >= 0) listState.scrollToItem(index)
    }
    // Same again for the hardware ring, which walks the row chip by chip.
    LaunchedEffect(focusedCode) {
        val index = focusedCode?.let { flatIndexOf(it, sections, showHeadings) } ?: -1
        if (index >= 0) listState.scrollToItem(index)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = chipRowGap()),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = kb.secondaryText, fontSize = 10.sp, modifier = Modifier.width(34.dp))
        androidx.compose.foundation.lazy.LazyRow(
            modifier = Modifier.weight(1f),
            state = listState,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            for (section in sections) {
                if (showHeadings) {
                    item(key = section.label) {
                        Text(
                            stringResource(section.label),
                            color = kb.secondaryText,
                            fontSize = 9.sp,
                        )
                    }
                }
                items(section.codes.size, key = { section.codes[it] }) { index ->
                    val code = section.codes[index]
                    val up = lifted == code
                    ToolPanelChip(
                        code,
                        selected = code == selected,
                        modifier = Modifier
                            .zIndex(if (up) 1f else 0f)
                            .graphicsLayer {
                                translationX = if (up) shift else 0f
                                if (up) {
                                    scaleX = 1.06f
                                    scaleY = 1.06f
                                }
                            }
                            .focusRing(code == focusedCode)
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                onClick { latestSelect(code); true }
                                onLongClick(moveLabel) { toFront(code); true }
                            }
                            .pointerInput(code) {
                                tapHoldOrDrag(
                                    haptic = haptic,
                                    onTap = { latestSelect(code) },
                                    onHold = { toFront(code) },
                                    onDrag = { travel ->
                                        lifted = code
                                        shift = travel
                                    },
                                    onDrop = { travelled ->
                                        lifted = null
                                        shift = 0f
                                        drop(code, travelled)
                                    },
                                )
                            },
                        onClick = null,
                    )
                }
            }
        }
        if (onSearch != null) {
            KitIconButton(
                Icons.Outlined.Search,
                stringResource(R.string.ime_currency_search_desc),
                onClick = onSearch,
                size = 28.dp,
            )
        }
    }
}

/**
 * What the search found (Telegram 16493), a row each with the code and the
 * name, the currency on that side marked. The first is what Enter takes.
 */
@Composable
private fun CurrencyResults(
    state: KeyboardUiState,
    search: CurrencySearchEntry,
    rates: CurrencyClient.Rates,
    onPick: (String) -> Unit,
) {
    val kb = LocalKbTheme.current
    val index = remember(rates) { CurrencySearch(currencyPickerCodes(rates)) }
    val found = remember(index, search.text) { index.find(search.text) }
    val current = if (search.forTo) state.settings.currencyTo else state.settings.currencyFrom
    if (found.isEmpty()) {
        ConverterMessage(stringResource(R.string.ime_currency_search_empty))
        return
    }
    PanelFocusTarget(
        panel = PanelMode.CURRENCY,
        region = FocusRegion.CHIPS,
        count = found.size,
        columns = 1,
    ) { at -> found.getOrNull(at)?.let { onPick(it.code) } }
    // The converter's own buttons are not on screen while it searches.
    PanelFocusTarget(panel = PanelMode.CURRENCY, region = FocusRegion.ACTIONS, count = 0, columns = 1) {}
    val focused = state.focusedIndex(FocusRegion.CHIPS)
    val list = rememberLazyListState()
    // A new query starts at its best match; the ring brings its row along.
    LaunchedEffect(search.text) { list.scrollToItem(0) }
    LaunchedEffect(focused) { focused?.takeIf { it in found.indices }?.let { list.scrollToItem(it) } }
    androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxSize(), state = list) {
        items(found.size) { at ->
            val entry = found[at]
            val selected = entry.code == current
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp)
                    .clip(kb.chipShape())
                    .focusRing(at == focused)
                    .clickable { onPick(entry.code) }
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    entry.code,
                    color = if (selected) kb.accent else kb.suggestionText,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    modifier = Modifier.widthIn(min = 56.dp),
                )
                Text(
                    entry.name,
                    color = kb.secondaryText,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/** Where [selected] sits once the sections and their headings are laid end to end. */
private fun flatIndexOf(
    selected: String,
    sections: List<CodeSection>,
    showHeadings: Boolean,
): Int {
    var index = 0
    for (section in sections) {
        if (showHeadings) index++
        val at = section.codes.indexOf(selected)
        if (at >= 0) return index + at
        index += section.codes.size
    }
    return -1
}

@Composable
private fun ConverterMessage(text: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            text,
            color = LocalKbTheme.current.secondaryText,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 24.dp),
        )
    }
}
