package com.wasimaster.wmkeyboard.ime.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toOffset
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Add
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Delete
import com.wasimaster.wmkeyboard.core.layout.AlternateEntry
import com.wasimaster.wmkeyboard.core.layout.Key
import com.wasimaster.wmkeyboard.core.layout.alternateEntries
import com.wasimaster.wmkeyboard.core.layout.labelOf
import com.wasimaster.wmkeyboard.core.layout.withHoldMoved
import com.wasimaster.wmkeyboard.core.layout.withoutHoldEntry
import com.wasimaster.wmkeyboard.core.settings.KeyPopupSettings
import com.wasimaster.wmkeyboard.ime.shiftCased
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/** What the layout editor does about a popup it shows; entries are named by their place in it. */
@Immutable
class EditorAlternatesActions(
    /** An entry was tapped: make it what a plain press and hold types. */
    val onDefault: (Int) -> Unit,
    /** An entry was dropped on another one's place. */
    val onMove: (from: Int, to: Int) -> Unit,
    /** An entry was dropped on Remove. */
    val onRemove: (Int) -> Unit,
    val onAdd: () -> Unit,
)

/** The words the editor's popup shows and speaks, from the app's own strings. */
@Immutable
class EditorAlternatesLabels(
    val add: String,
    val remove: String,
    val makeDefault: String,
    val moveEarlier: String,
    val moveLater: String,
)

/**
 * The popup a press and hold opens on [key], drawn by the keyboard's own grid
 * ([AlternatesGrid]) in its theme and sizes, for the layout editor to show and
 * edit (issue #1612). The first entry wears the highlight, since it is what a
 * plain press and hold types. Those [added] by the keyboard are faded.
 *
 * With [actions], a tap on an entry makes it the first, and a press and hold
 * picks it up: onto another entry's place to move it there, or onto the strip
 * under the popup, which says Add until then, to remove it. Without them the
 * popup is only a picture.
 */
@Composable
fun EditorAlternates(
    key: Key,
    popup: KeyPopupSettings,
    added: List<Boolean>,
    labels: EditorAlternatesLabels,
    modifier: Modifier = Modifier,
    shifted: Boolean = false,
    actions: EditorAlternatesActions? = null,
) {
    val edit = rememberPopupEdit(key, added, actions)
    Box(modifier.onGloballyPositioned { edit.boxAt = it.positionInRoot() }) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(EditorStripGap),
        ) {
            EditorAlternatesBoard(
                edit = edit,
                editable = actions != null,
                popup = popup,
                labels = labels,
                shifted = shifted,
                centred = popup.alternatesCentred && !popup.alternatesClassic,
                mirrored = false,
                onFirst = {},
            )
            if (actions != null) EditorAlternatesStrip(edit, labels)
        }
        // The entry in the air, drawn again above the bubble, which clips
        // what is inside it.
        LiftedAlternate(edit, popup, shifted) { size ->
            Modifier.offset { (edit.liftedAt(size.value) - edit.boxAt).round() }
        }
    }
}

/**
 * A popup being edited: the key it shows, the entry in the air and where
 * everything is. Places are all in one space: the page's root for a popup on
 * the page, the window the popups are placed in for one over the grid.
 */
@Stable
private class PopupEdit {
    private val dragged = mutableIntStateOf(-1)

    /** The key drawn: with the last change already made, until the key comes back from the store with it. */
    var key by mutableStateOf(Key(""))
    var entries by mutableStateOf(emptyList<AlternateEntry>())

    /** Each entry's: the keyboard added it. */
    var added by mutableStateOf(emptyList<Boolean>())

    /** A change is on its way to the store, and the next one waits for it. */
    var pending by mutableStateOf(false)
    var actions: EditorAlternatesActions? = null

    /** Each entry's place in the grid. */
    val places = mutableStateOf(emptyList<Rect>())
    var rects by places

    /** Where the popup's own window is, zero for one on the page. */
    var windowAt by mutableStateOf(Offset.Zero)

    /** The grid in that window, and the box the popup on a page is in. */
    var gridInWindow by mutableStateOf(Offset.Zero)
    var boxAt by mutableStateOf(Offset.Zero)

    /** The strip's window and the strip in it. */
    var stripWindowAt by mutableStateOf(Offset.Zero)
    var stripInWindow by mutableStateOf(Rect.Zero)

    /** The finger in the grid, the point of the entry it holds, and how far over it the entry is held. */
    var finger by mutableStateOf(Offset.Zero)
    var grab by mutableStateOf(Offset.Zero)
    var clear = 0f

    /** The entry in the air, or -1. */
    var up: Int
        get() = dragged.intValue
        set(value) {
            dragged.intValue = value
        }

    private val gridAt: Offset get() = windowAt + gridInWindow

    val removing by derivedStateOf {
        up >= 0 && onRemoveStrip(gridAt + finger, stripInWindow.translate(stripWindowAt))
    }

    /** The place the entry in the air would take. */
    val target by derivedStateOf { if (up < 0 || removing) -1 else alternateAt(rects, finger) }

    /** Where an entry of [size] in the air is drawn: clear of the finger that has it, as a key of the grid is (#1612). */
    fun liftedAt(size: Size): Offset = gridAt + finger - grab - Offset(0f, size.height - grab.y + clear)

    /** Ends the drag, dropping the entry where it is. */
    fun drop() {
        val from = up
        val to = target
        val off = removing
        up = -1
        when {
            from < 0 -> Unit
            off -> remove(from)
            to >= 0 && to != from -> move(from, to)
        }
    }

    fun move(from: Int, to: Int) = change(key.withHoldMoved(key, from, to)) { it.onMove(from, to) }

    fun makeFirst(index: Int) = change(key.withHoldMoved(key, index, 0)) { it.onDefault(index) }

    fun remove(index: Int) = change(key.withoutHoldEntry(key, index)) { it.onRemove(index) }

    /**
     * Sends a change and draws [next], what it makes of the popup, right away.
     * The layout comes back from the store some frames later, and until then
     * the entry used to jump back to where it had been (#1612).
     */
    private fun change(next: Key, send: (EditorAlternatesActions) -> Unit) {
        val to = actions ?: return
        if (pending) return
        send(to)
        if (next == key) return
        val faded = entries.filterIndexed { index, _ -> added.getOrElse(index) { false } }
        pending = true
        key = next
        entries = next.alternateEntries()
        added = entries.map { it in faded }
    }

    fun show(key: Key, added: List<Boolean>) {
        pending = false
        this.key = key
        entries = key.alternateEntries()
        this.added = added
    }
}

@Composable
private fun rememberPopupEdit(key: Key, added: List<Boolean>, actions: EditorAlternatesActions?): PopupEdit {
    val clear = LocalResources.current.displayMetrics.density * EditorFingerClearDp
    val edit = remember { PopupEdit() }
    // Ahead of the drawing below it, so a key that comes back is drawn in the
    // frame it comes back in.
    remember(key, added) { edit.show(key, added) }
    SideEffect {
        edit.actions = actions
        edit.clear = clear
    }
    // A change the key already had never comes back.
    LaunchedEffect(edit.pending, key, added) {
        if (edit.pending) {
            delay(EditorPendingMs)
            edit.show(key, added)
        }
    }
    return edit
}

/**
 * [EditorAlternates] in a window over the key this is called in, where the
 * keyboard would put it: its first entry over the key where that fits on the
 * screen, by the rules `AlternatesPopup` places the real one by.
 *
 * Not focusable and never dismissed by a touch elsewhere: the grid under it
 * stays live, so a tap on another key moves on to that one's popup. The strip
 * is a window of its own under the key, and the entry in the air another, for
 * the same reason: one window around all three would take the taps on the keys
 * between them.
 */
@Composable
fun EditorAlternatesPopup(
    key: Key,
    popup: KeyPopupSettings,
    added: List<Boolean>,
    labels: EditorAlternatesLabels,
    shifted: Boolean = false,
    actions: EditorAlternatesActions? = null,
) {
    // A window starts over at the display's own density. The preview may be
    // drawn at a smaller one, and its popup belongs to it.
    val density = LocalDensity.current
    val marginPx = with(density) { PopupSideMarginDp.dp.roundToPx() }
    val above = rememberAboveAnchorPopup()
    val classic = popup.alternatesClassic
    val first = remember { mutableStateOf<FirstAlternate?>(null) }
    val mirrored = remember { mutableStateOf(false) }
    // Asked again for each popup: one entry fewer may be what makes it fit.
    // Not for each change of one, since the popup is drawn centred until it
    // is found not to fit.
    val centredFits = remember(key.alternateEntries().size, popup) { mutableStateOf(true) }
    val centred = popup.alternatesCentred && !classic && centredFits.value
    val mirror = mirrored.value && !centred
    val firstAt = first.value.takeIf { !classic }
    val edit = rememberPopupEdit(key, added, actions)
    val entryPlace = remember { mutableStateOf<IntRect?>(null) }
    val provider = remember(above, marginPx, firstAt, centredFits, edit) {
        object : PopupPositionProvider {
            override fun calculatePosition(
                anchorBounds: IntRect,
                windowSize: IntSize,
                layoutDirection: LayoutDirection,
                popupContentSize: IntSize,
            ): IntOffset {
                val at = above.calculatePosition(anchorBounds, windowSize, layoutDirection, popupContentSize)
                val keyX = anchorBounds.center.x
                val width = popupContentSize.width
                val wanted = when {
                    firstAt == null -> at.x
                    firstAt.centred -> (keyX - firstAt.x.roundToInt()).also { x ->
                        if (x < marginPx || x + width > windowSize.width - marginPx) centredFits.value = false
                    }
                    else -> {
                        val lead = (if (firstAt.mirrored) width - firstAt.x else firstAt.x).roundToInt()
                        val (x, leftward) = alternatesAnchoredX(keyX, lead, width, windowSize.width, marginPx)
                        mirrored.value = leftward
                        x
                    }
                }
                val placed = IntOffset(alternatesPopupX(wanted, windowSize.width - width, marginPx), at.y)
                entryPlace.value = IntRect(placed, popupContentSize)
                edit.windowAt = placed.toOffset()
                return placed
            }
        }
    }
    if (edit.entries.isNotEmpty()) {
        Popup(popupPositionProvider = provider, properties = EditorPopupProperties) {
            CompositionLocalProvider(LocalDensity provides density) {
                EditorAlternatesBoard(
                    edit = edit,
                    editable = actions != null,
                    popup = popup,
                    labels = labels,
                    shifted = shifted,
                    centred = centred,
                    mirrored = mirror,
                    onFirst = { x -> first.value = FirstAlternate(x, mirror, centred) },
                )
            }
        }
    }
    if (actions != null) {
        val gapPx = with(density) { EditorStripGap.roundToPx() }
        val under = remember(gapPx, marginPx, edit) {
            object : PopupPositionProvider {
                override fun calculatePosition(
                    anchorBounds: IntRect,
                    windowSize: IntSize,
                    layoutDirection: LayoutDirection,
                    popupContentSize: IntSize,
                ): IntOffset {
                    // Under the key, or under the popup where that had no room over the key and covers it.
                    val bottom = maxOf(anchorBounds.bottom, entryPlace.value?.bottom ?: 0)
                    val placed = IntOffset(
                        alternatesPopupX(
                            anchorBounds.center.x - popupContentSize.width / 2,
                            windowSize.width - popupContentSize.width,
                            marginPx,
                        ),
                        (bottom + gapPx).coerceAtMost((windowSize.height - popupContentSize.height).coerceAtLeast(0)),
                    )
                    edit.stripWindowAt = placed.toOffset()
                    return placed
                }
            }
        }
        Popup(popupPositionProvider = under, properties = EditorPopupProperties) {
            CompositionLocalProvider(LocalDensity provides density) { EditorAlternatesStrip(edit, labels) }
        }
    }
    if (edit.up >= 0) {
        val lifted = remember(edit) {
            object : PopupPositionProvider {
                override fun calculatePosition(
                    anchorBounds: IntRect,
                    windowSize: IntSize,
                    layoutDirection: LayoutDirection,
                    popupContentSize: IntSize,
                ): IntOffset {
                    val seat = edit.rects.getOrNull(edit.up)?.size ?: return IntOffset.Zero
                    // The window has room around the entry for its lift and shadow.
                    val room = Offset((popupContentSize.width - seat.width) / 2f, (popupContentSize.height - seat.height) / 2f)
                    return (edit.liftedAt(seat) - room).round()
                }
            }
        }
        Popup(popupPositionProvider = lifted, properties = LiftedPopupProperties) {
            CompositionLocalProvider(LocalDensity provides density) {
                LiftedAlternate(edit, popup, shifted) { Modifier.padding(EditorLiftRoom) }
            }
        }
    }
}

private val EditorPopupProperties = PopupProperties(dismissOnBackPress = false, dismissOnClickOutside = false)

/** The entry in the air may be held past the screen's edge. */
private val LiftedPopupProperties =
    PopupProperties(dismissOnBackPress = false, dismissOnClickOutside = false, clippingEnabled = false)

@Composable
private fun EditorAlternatesBoard(
    edit: PopupEdit,
    editable: Boolean,
    popup: KeyPopupSettings,
    labels: EditorAlternatesLabels,
    shifted: Boolean,
    centred: Boolean,
    mirrored: Boolean,
    /** Where the first entry's centre is across the window, each time the grid is placed. */
    onFirst: (Float) -> Unit,
) {
    val key = edit.key
    val entries = edit.entries
    if (entries.isEmpty()) return
    val kb = LocalKbTheme.current
    val configuration = LocalConfiguration.current
    val haptics = LocalHapticFeedback.current
    val gridX = remember { FloatArray(1) }
    val publishFirst = { edit.rects.firstOrNull()?.let { onFirst(gridX[0] + it.center.x) } }
    // Wears the highlight the way the entry under a holding finger does.
    val lit = remember { AlternatesHold().apply { selected.intValue = 0 } }
    val tiles = remember(popup.alternatesTiles, edit) {
        if (popup.alternatesTiles) AlternateTiles(edit.places) { edit.rects.firstOrNull() } else null
    }

    Surface(
        modifier = Modifier.alternatesBubble(kb, popup.alternatesTiles),
        shape = if (tiles != null) RectangleShape else kb.popupShape(),
        color = if (tiles != null) Color.Transparent else kb.popupSurfaceColor(),
        border = if (tiles != null) null else kb.popupSurfaceBorder(),
        shadowElevation = if (tiles != null) 0.dp else kb.popupSurfaceElevation(elevationFor(kb.popupShapeKind, 8.dp)),
    ) {
        val highlightShape = LocalPopupHighlight.current
        AlternatesGrid(
            columns = key.alternateColumns.takeIf { it > 0 } ?: popup.alternatesColumns,
            balanced = popup.alternatesBalanced,
            nearestFirst = popup.alternatesNearestFirst,
            centred = centred,
            mirrored = mirrored,
            onRects = {
                edit.rects = it
                publishFirst()
            },
            modifier = Modifier
                .widthIn(max = (configuration.screenWidthDp - PopupSideMarginDp * 2).dp)
                .heightIn(max = (configuration.screenHeightDp * MaxPopupHeightFraction).dp)
                .verticalScroll(rememberScrollState())
                .padding(4.dp)
                .onGloballyPositioned {
                    edit.gridInWindow = it.positionInRoot()
                    gridX[0] = it.positionInWindow().x
                    publishFirst()
                }
                .drawWithContent {
                    val outline = { size: Size ->
                        kb.popupShape().createOutline(size, layoutDirection, this)
                    }
                    val lead = edit.rects.firstOrNull()
                    if (lead != null && tiles == null) {
                        drawPopupHighlight(highlightShape, kb.popupShape(), lead, kb.popupSelected)
                    }
                    drawContent()
                    edit.rects.getOrNull(edit.target)?.let { at ->
                        translate(at.left, at.top) {
                            drawOutline(outline(at.size), kb.accent, style = Stroke(2.dp.toPx()))
                        }
                    }
                },
        ) {
            entries.forEachIndexed { index, entry ->
                val pick = if (!editable) {
                    Modifier
                } else {
                    Modifier
                        .pointerInput(index) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { at ->
                                    if (!edit.pending) {
                                        edit.grab = at
                                        edit.finger = (edit.rects.getOrNull(index)?.topLeft ?: Offset.Zero) + at
                                        edit.up = index
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    }
                                },
                                onDragEnd = { edit.drop() },
                                onDragCancel = { edit.up = -1 },
                            ) { change, _ ->
                                change.consume()
                                // Another finger may have picked up another entry since.
                                if (edit.up == index) {
                                    val seat = edit.rects.getOrNull(index)?.topLeft ?: Offset.Zero
                                    edit.finger = seat + change.position
                                }
                            }
                        }
                        .semantics {
                            customActions = listOfNotNull(
                                CustomAccessibilityAction(labels.moveEarlier) {
                                    edit.move(index, index - 1)
                                    true
                                }.takeIf { index > 0 },
                                CustomAccessibilityAction(labels.moveLater) {
                                    edit.move(index, index + 1)
                                    true
                                }.takeIf { index < entries.lastIndex },
                                CustomAccessibilityAction(labels.remove) {
                                    edit.remove(index)
                                    true
                                },
                            )
                        }
                }
                val tap: (() -> Unit)? = if (!editable) {
                    null
                } else {
                    { if (index > 0) edit.makeFirst(index) }
                }
                EditorAlternate(
                    key = key,
                    entry = entry,
                    index = index,
                    lit = lit,
                    popup = popup,
                    shifted = shifted,
                    tiles = tiles,
                    faded = edit.added.getOrElse(index) { false } || edit.up == index,
                    clickLabel = labels.makeDefault.takeIf { index > 0 },
                    onClick = tap,
                    modifier = pick,
                )
            }
        }
    }
}

/**
 * The entry in the air, drawn once more at the size of its place and a little
 * bigger; [at] puts it where it is held, given that size. Nothing while none is.
 */
@Composable
private fun LiftedAlternate(
    edit: PopupEdit,
    popup: KeyPopupSettings,
    shifted: Boolean,
    at: (State<Size>) -> Modifier,
) {
    val kb = LocalKbTheme.current
    val up = edit.up
    val entry = edit.entries.getOrNull(up) ?: return
    val seat = edit.rects.getOrNull(up)?.size ?: return
    val size = rememberUpdatedState(seat)
    val density = LocalDensity.current
    Surface(
        modifier = at(size)
            .size(with(density) { seat.width.toDp() }, with(density) { seat.height.toDp() })
            .graphicsLayer {
                scaleX = EditorAlternateLift
                scaleY = EditorAlternateLift
            },
        shape = kb.popupShape(),
        color = kb.popupSurfaceColor(onPane = false),
        border = BorderStroke(1.dp, kb.accent),
        shadowElevation = kb.popupSurfaceElevation(elevationFor(kb.popupShapeKind, 8.dp)),
    ) {
        Box(contentAlignment = Alignment.Center) {
            EditorAlternate(
                key = edit.key,
                entry = entry,
                index = up,
                lit = null,
                popup = popup,
                shifted = shifted,
                tiles = null,
                faded = false,
                clickLabel = null,
                onClick = null,
            )
        }
    }
}

/** One entry, with the faces, padding and tile the keyboard's popup gives it. */
@Composable
private fun EditorAlternate(
    key: Key,
    entry: AlternateEntry,
    index: Int,
    lit: AlternatesHold?,
    popup: KeyPopupSettings,
    shifted: Boolean,
    tiles: AlternateTiles?,
    faded: Boolean,
    clickLabel: String?,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val fade = if (faded) Modifier.alpha(EditorAlternateFade) else Modifier
    when (entry) {
        is AlternateEntry.Character -> AlternateCharacter(
            text = key.labelOf(entry.text)
                ?: visibleAlternate(shiftCased(entry.text, shifted)),
            index = index,
            hold = lit,
            fontSize = (18 * popup.alternatesFontScale).sp,
            modifier = fade
                .alternateTile(index, tiles)
                .then(if (onClick == null) Modifier else Modifier.clickable(onClickLabel = clickLabel, onClick = onClick))
                .then(modifier)
                .alternatePadding(popup.alternatesPaddingDp.dp),
        )
        is AlternateEntry.Action -> AlternateActionEntry(
            alternate = entry.alternate,
            index = index,
            hold = lit,
            fontScale = popup.alternatesFontScale,
            padding = popup.alternatesPaddingDp.dp,
            modifier = fade.alternateTile(index, tiles).then(modifier),
            onClick = onClick ?: {},
        )
    }
}

/**
 * The strip under the popup: Add, and while an entry is in the air, the place
 * to drop it to remove it. Below and not above, where it sat on the chips over
 * the grid for a key of the top rows, and was further to reach (#1612).
 */
@Composable
private fun EditorAlternatesStrip(edit: PopupEdit, labels: EditorAlternatesLabels) {
    val dragging = edit.up >= 0
    val removing = edit.removing
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.onGloballyPositioned { edit.stripInWindow = it.boundsInRoot() },
        shape = CircleShape,
        color = if (removing) colors.error else colors.surfaceContainerHighest,
        contentColor = if (removing) colors.onError else colors.onSurface,
        shadowElevation = 4.dp,
    ) {
        Row(
            modifier = Modifier
                .clickable(enabled = !dragging) { edit.actions?.onAdd?.invoke() }
                .heightIn(min = 36.dp)
                .padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                if (dragging) Icons.Outlined.Delete else Icons.Outlined.Add,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Text(if (dragging) labels.remove else labels.add, fontSize = 13.sp, maxLines = 1)
        }
    }
}

/**
 * Whether a finger at [at] has an entry over the strip drawn at [strip]: on
 * it, or up to its height below it, where a drag downwards overshoots to. Any
 * distance to the side, since the strip is short and the popup may be wide.
 */
internal fun onRemoveStrip(at: Offset, strip: Rect): Boolean =
    strip.height > 0f && at.y >= strip.top && at.y <= strip.bottom + strip.height

/** The entry at [at], else the nearest one, among entries drawn at [rects]; -1 with none. */
internal fun alternateAt(rects: List<Rect>, at: Offset): Int =
    rects.indices.firstOrNull { rects[it].contains(at) }
        ?: rects.indices.minByOrNull { (rects[it].center - at).getDistanceSquared() }
        ?: -1

/** How strongly an entry the keyboard added, or the place of one in the air, is drawn. */
private const val EditorAlternateFade = 0.5f

/** How much bigger than its place an entry in the air is drawn. */
private const val EditorAlternateLift = 1.15f

/** The room the window of an entry in the air leaves around it, for its lift and its shadow. */
private val EditorLiftRoom = 20.dp

/** How far over the finger's centre the lower edge of an entry in the air is, in the screen's own dp. */
private const val EditorFingerClearDp = 28f

/** Between the strip and what is above it. */
private val EditorStripGap = 6.dp

/** How long a change is drawn before the layout has it, when the layout turns out not to take it. */
private const val EditorPendingMs = 800L
