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
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Add
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Delete
import com.wasimaster.wmkeyboard.core.layout.AlternateEntry
import com.wasimaster.wmkeyboard.core.layout.Key
import com.wasimaster.wmkeyboard.core.layout.alternateEntries
import com.wasimaster.wmkeyboard.core.layout.labelOf
import com.wasimaster.wmkeyboard.core.settings.KeyPopupSettings
import com.wasimaster.wmkeyboard.ime.shiftCased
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
 * above the popup, which says Add until then, to remove it. Without them the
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
    EditorAlternatesBoard(
        key = key,
        popup = popup,
        added = added,
        labels = labels,
        modifier = modifier,
        shifted = shifted,
        actions = actions,
        centred = popup.alternatesCentred && !popup.alternatesClassic,
        mirrored = false,
        onFirst = {},
    )
}

/**
 * [EditorAlternates] in a window over the key this is called in, where the
 * keyboard would put it: its first entry over the key where that fits on the
 * screen, by the rules `AlternatesPopup` places the real one by.
 *
 * Not focusable and never dismissed by a touch elsewhere: the grid under it
 * stays live, so a tap on another key moves on to that one's popup.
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
    val centredFits = remember(key, popup) { mutableStateOf(true) }
    val centred = popup.alternatesCentred && !classic && centredFits.value
    val mirror = mirrored.value && !centred
    val firstAt = first.value.takeIf { !classic }
    val provider = remember(above, marginPx, firstAt, centredFits) {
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
                return IntOffset(alternatesPopupX(wanted, windowSize.width - width, marginPx), at.y)
            }
        }
    }
    Popup(popupPositionProvider = provider, properties = EditorPopupProperties) {
        CompositionLocalProvider(LocalDensity provides density) {
            EditorAlternatesBoard(
                key = key,
                popup = popup,
                added = added,
                labels = labels,
                shifted = shifted,
                actions = actions,
                centred = centred,
                mirrored = mirror,
                onFirst = { x -> first.value = FirstAlternate(x, mirror, centred) },
            )
        }
    }
}

private val EditorPopupProperties = PopupProperties(dismissOnBackPress = false, dismissOnClickOutside = false)

@Composable
private fun EditorAlternatesBoard(
    key: Key,
    popup: KeyPopupSettings,
    added: List<Boolean>,
    labels: EditorAlternatesLabels,
    shifted: Boolean,
    actions: EditorAlternatesActions?,
    centred: Boolean,
    mirrored: Boolean,
    /** Where the first entry's centre is across the window, each time the grid is placed. */
    onFirst: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val kb = LocalKbTheme.current
    val configuration = LocalConfiguration.current
    val haptics = LocalHapticFeedback.current
    val entries = remember(key) { key.alternateEntries() }
    // Each entry's place in the grid; the grid's, the strip's and this box's
    // in the window. Read in gestures and in the draw and layout phases.
    val rects = remember { mutableStateOf(emptyList<Rect>()) }
    val grid = remember { mutableStateOf(Offset.Zero) }
    val strip = remember { mutableStateOf(Rect.Zero) }
    val origin = remember { mutableStateOf(Offset.Zero) }
    val gridX = remember { FloatArray(1) }
    val publishFirst = { rects.value.firstOrNull()?.let { onFirst(gridX[0] + it.center.x) } }
    // The entry in the air, or -1; the finger, in the grid; and the point of
    // the entry it holds.
    val dragged = remember { mutableIntStateOf(-1) }
    val finger = remember { mutableStateOf(Offset.Zero) }
    var grab by remember { mutableStateOf(Offset.Zero) }
    val removing = remember {
        derivedStateOf { dragged.intValue >= 0 && onRemoveStrip(grid.value + finger.value, strip.value) }
    }
    // The place the entry in the air would take.
    val target = remember {
        derivedStateOf { if (dragged.intValue < 0 || removing.value) -1 else alternateAt(rects.value, finger.value) }
    }
    val currentActions by rememberUpdatedState(actions)
    // Wears the highlight the way the entry under a holding finger does.
    val lit = remember { AlternatesHold().apply { selected.intValue = 0 } }
    val tiles = remember(popup.alternatesTiles) {
        if (popup.alternatesTiles) AlternateTiles(rects) { rects.value.firstOrNull() } else null
    }

    fun drop() {
        val from = dragged.intValue
        val to = target.value
        val remove = removing.value
        dragged.intValue = -1
        when {
            from < 0 -> Unit
            remove -> currentActions?.onRemove?.invoke(from)
            to >= 0 && to != from -> currentActions?.onMove?.invoke(from, to)
        }
    }

    Box(modifier.onGloballyPositioned { origin.value = it.positionInRoot() }) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (actions != null) {
                EditorAlternatesStrip(
                    labels = labels,
                    dragging = dragged.intValue >= 0,
                    removing = removing.value,
                    onAdd = actions.onAdd,
                    modifier = Modifier.onGloballyPositioned { strip.value = it.boundsInRoot() },
                )
            }
            if (entries.isNotEmpty()) {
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
                            rects.value = it
                            publishFirst()
                        },
                        modifier = Modifier
                            .widthIn(max = (configuration.screenWidthDp - PopupSideMarginDp * 2).dp)
                            .heightIn(max = (configuration.screenHeightDp * MaxPopupHeightFraction).dp)
                            .verticalScroll(rememberScrollState())
                            .padding(4.dp)
                            .onGloballyPositioned {
                                grid.value = it.positionInRoot()
                                gridX[0] = it.positionInWindow().x
                                publishFirst()
                            }
                            .drawWithContent {
                                val outline = { size: Size ->
                                    kb.popupShape().createOutline(size, layoutDirection, this)
                                }
                                val lead = rects.value.firstOrNull()
                                if (lead != null && tiles == null) {
                                    drawPopupHighlight(highlightShape, kb.popupShape(), lead, kb.popupSelected)
                                }
                                drawContent()
                                rects.value.getOrNull(target.value)?.let { at ->
                                    translate(at.left, at.top) {
                                        drawOutline(outline(at.size), kb.accent, style = Stroke(2.dp.toPx()))
                                    }
                                }
                            },
                    ) {
                        entries.forEachIndexed { index, entry ->
                            val pick = if (actions == null) {
                                Modifier
                            } else {
                                Modifier
                                    .pointerInput(index) {
                                        detectDragGesturesAfterLongPress(
                                            onDragStart = { at ->
                                                grab = at
                                                finger.value = (rects.value.getOrNull(index)?.topLeft ?: Offset.Zero) + at
                                                dragged.intValue = index
                                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            },
                                            onDragEnd = { drop() },
                                            onDragCancel = { dragged.intValue = -1 },
                                        ) { change, _ ->
                                            change.consume()
                                            // Another finger may have picked up another entry since.
                                            if (dragged.intValue == index) {
                                                val seat = rects.value.getOrNull(index)?.topLeft ?: Offset.Zero
                                                finger.value = seat + change.position
                                            }
                                        }
                                    }
                                    .semantics {
                                        customActions = listOfNotNull(
                                            CustomAccessibilityAction(labels.moveEarlier) {
                                                currentActions?.onMove?.invoke(index, index - 1)
                                                true
                                            }.takeIf { index > 0 },
                                            CustomAccessibilityAction(labels.moveLater) {
                                                currentActions?.onMove?.invoke(index, index + 1)
                                                true
                                            }.takeIf { index < entries.lastIndex },
                                            CustomAccessibilityAction(labels.remove) {
                                                currentActions?.onRemove?.invoke(index)
                                                true
                                            },
                                        )
                                    }
                            }
                            val tap: (() -> Unit)? = if (actions == null) {
                                null
                            } else {
                                { if (index > 0) actions.onDefault(index) }
                            }
                            EditorAlternate(
                                key = key,
                                entry = entry,
                                index = index,
                                lit = lit,
                                popup = popup,
                                shifted = shifted,
                                tiles = tiles,
                                faded = added.getOrElse(index) { false } || dragged.intValue == index,
                                clickLabel = labels.makeDefault.takeIf { index > 0 },
                                onClick = tap,
                                modifier = pick,
                            )
                        }
                    }
                }
            }
        }
        // The entry in the air, drawn again under the finger and above the
        // bubble, which clips what is inside it.
        val up = dragged.intValue
        val seat = rects.value.getOrNull(up)
        if (up in entries.indices && seat != null) {
            val density = LocalDensity.current
            Surface(
                modifier = Modifier
                    .offset {
                        val at = grid.value + finger.value - grab - origin.value
                        IntOffset(at.x.roundToInt(), at.y.roundToInt())
                    }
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
                        key = key,
                        entry = entries[up],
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
    val mirrorBrackets = LocalMirrorBrackets.current
    val fade = if (faded) Modifier.alpha(EditorAlternateFade) else Modifier
    when (entry) {
        is AlternateEntry.Character -> AlternateCharacter(
            text = key.labelOf(entry.text)
                ?: rtlMirrored(visibleAlternate(shiftCased(entry.text, shifted)), mirrorBrackets),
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
 * The strip over the popup: Add, and while an entry is in the air, the place
 * to drop it to remove it. Above the popup, so the popup itself keeps the
 * place over its key that the keyboard gives it.
 */
@Composable
private fun EditorAlternatesStrip(
    labels: EditorAlternatesLabels,
    dragging: Boolean,
    removing: Boolean,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = if (removing) colors.error else colors.surfaceContainerHighest,
        contentColor = if (removing) colors.onError else colors.onSurface,
        shadowElevation = 4.dp,
    ) {
        Row(
            modifier = Modifier
                .clickable(enabled = !dragging, onClick = onAdd)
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
 * it, or up to its height above it, where a drag upwards overshoots to. Any
 * distance to the side, since the strip is short and the popup may be wide.
 */
internal fun onRemoveStrip(at: Offset, strip: Rect): Boolean =
    strip.height > 0f && at.y <= strip.bottom && at.y >= strip.top - strip.height

/** The entry at [at], else the nearest one, among entries drawn at [rects]; -1 with none. */
internal fun alternateAt(rects: List<Rect>, at: Offset): Int =
    rects.indices.firstOrNull { rects[it].contains(at) }
        ?: rects.indices.minByOrNull { (rects[it].center - at).getDistanceSquared() }
        ?: -1

/** How strongly an entry the keyboard added, or the place of one in the air, is drawn. */
private const val EditorAlternateFade = 0.5f

/** How much bigger than its place an entry in the air is drawn. */
private const val EditorAlternateLift = 1.15f
