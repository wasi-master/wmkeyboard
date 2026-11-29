package com.wasimaster.wmkeyboard.ime.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.roundToIntRect
import androidx.compose.ui.unit.toOffset
import androidx.compose.ui.window.PopupPositionProvider
import com.wasimaster.wmkeyboard.core.settings.FloatingHalvesPlace
import kotlin.math.round
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.filterNotNull

/**
 * One slice of a split panel, top to bottom, in the panel's own pixels: the
 * left half is what is left of [left], the right half what is right of
 * [right], and nothing between the two belongs to either.
 */
internal data class HalfSlice(val top: Float, val bottom: Float, val left: Float, val right: Float)

/**
 * The slices a panel of [size] is cut into by [holes] (the gaps of its key
 * rows and bar rows, in the panel's own pixels). They cover its whole height:
 * what lies between two holes goes with the lower one, and the panel's own
 * edges, the handle bar among them, with the hole nearest them. Empty when
 * nothing is cut, as under an open panel, which then stays in one piece.
 *
 * Whole pixels, so the same cut read from a panel that has moved by half a
 * pixel is still the same list.
 */
internal fun halfSlices(holes: List<Rect>, size: IntSize): List<HalfSlice> {
    val cut = holes
        .map { Rect(round(it.left), round(it.top), round(it.right), round(it.bottom)) }
        .filter { it.right > it.left && it.bottom > it.top && it.left > 0f && it.right < size.width }
        .sortedWith(compareBy({ it.top }, { it.bottom }))
    val slices = ArrayList<HalfSlice>(cut.size)
    var top = 0f
    cut.forEachIndexed { index, hole ->
        val bottom = if (index == cut.lastIndex) size.height.toFloat() else hole.bottom
        if (bottom > top) {
            slices += HalfSlice(top, bottom, hole.left, hole.right)
            top = bottom
        }
    }
    return slices
}

/** What a drag on the floating panel's handle bar moves. */
internal enum class FloatingPart { WHOLE, LEFT, RIGHT }

/**
 * A rectangle of one floating half as it is drawn, in window pixels, and how
 * far a touch in it moves to land on what the panel laid out there.
 */
data class FloatingHalfArea(val area: IntRect, val dx: Int, val dy: Int)

/**
 * A floating split keyboard whose halves each have a place of their own
 * (#1596).
 *
 * The keyboard is one panel, laid out in one piece somewhere on the screen.
 * Only its drawing comes apart: it is drawn twice, once cut to its left half
 * and once to its right, each moved to where that half was put (see
 * [floatingHalves]). The service leaves everything but the two halves out of
 * the touchable region, and [SplitBarTouchFrame] moves each touch from where
 * a half is drawn back to where the panel laid it out. So the keys, glide
 * typing and everything else on the board sees an ordinary keyboard. Popups
 * are placed from the layout too, and are moved over by [onItsHalf].
 *
 * The panel is laid out at the left half's place, or as near it as keeps the
 * whole panel on the screen: a touch moved to a place off the window would
 * never reach the keyboard.
 *
 * Places are in pixels from the top left of the room the panel floats in.
 *
 * @param host the view the panel is in. A popup is a view of its own, and what
 *   is anchored inside one is not on a half (see [onItsHalf]).
 */
@Stable
internal class FloatingHalves(val cutout: SplitGapCutout, val host: Any? = null) {
    /** The panel's size and the room's, as last laid out. */
    var panel by mutableStateOf(IntSize.Zero)
    var room by mutableStateOf(IntSize.Zero)

    /** Where the room's top-left corner is, in window pixels. */
    var roomOrigin by mutableStateOf(Offset.Zero)

    /** The stored place of the panel in one piece, where the halves start out, as shares of its free space. */
    var whole by mutableStateOf(Offset.Zero)

    /** The stored places of the halves; null until one has been moved. */
    var stored by mutableStateOf<FloatingHalvesPlace?>(null)
        private set

    /** Where the panel is cut; empty while it is in one piece. */
    val slices: List<HalfSlice> by derivedStateOf {
        val origin = cutout.boardOrigin
        halfSlices(cutout.holes().map { it.translate(-origin) }, panel)
    }

    private data class Pin(val left: Offset, val right: Offset, val roomWidth: Int)

    /**
     * Where the halves were last put by hand, ahead of [stored] catching up,
     * and only in the room they were put in: turned sideways, the stored
     * shares place them again.
     */
    private var pin by mutableStateOf<Pin?>(null)

    /** How far the finger has carried each half in the drag under way. Read while drawing only. */
    private var leftShift by mutableStateOf(Offset.Zero)
    private var rightShift by mutableStateOf(Offset.Zero)

    /**
     * The inner edges of the halves, as [slices] last had them: the left
     * half's width, and where the right half starts. Kept while the panel is
     * in one piece, whose place is read from the left half's.
     */
    private var edges by mutableStateOf<Pair<Float, Float>?>(null)

    /** The places last handed to the store and not yet read back from it. */
    private var pending: FloatingHalvesPlace? = null

    private fun edgesNow(): Pair<Float, Float> = edgesOf(slices) ?: edges ?: (panel.width / 2f to panel.width / 2f)

    fun rememberEdges() {
        edgesOf(slices)?.let { edges = it }
    }

    /** How far the top-left corner of something [width] wide and as tall as the panel can go. */
    private fun travel(width: Float) = Offset(
        (room.width - width).coerceAtLeast(0f),
        (room.height - panel.height).toFloat().coerceAtLeast(0f),
    )

    private fun pinned(): Pin? = pin?.takeIf { it.roomWidth == room.width }

    private fun wholeAt(): Offset = travel(panel.width.toFloat()).let { Offset(whole.x * it.x, whole.y * it.y) }

    /** The left half's top-left corner, which is also the panel's in one piece. */
    fun leftAt(): Offset {
        val travel = travel(edgesNow().first)
        val at = pinned()?.left
            ?: stored?.let { Offset(it.leftX * travel.x, it.leftY * travel.y) }
            ?: wholeAt()
        return at.within(travel)
    }

    /** The top-left corner of the right half, whose left edge is its widest row's. */
    fun rightAt(): Offset {
        val start = edgesNow().second
        val travel = travel(panel.width - start)
        val at = pinned()?.right
            ?: stored?.let { Offset(it.rightX * travel.x, it.rightY * travel.y) }
            ?: (wholeAt() + Offset(start, 0f))
        return at.within(travel)
    }

    /** Where the panel is laid out: at its left half, kept whole on the screen. */
    fun panelAt(): Offset = leftAt().within(travel(panel.width.toFloat()))

    private fun leftMove(): Offset = leftAt() - panelAt()

    private fun rightMove(): Offset = rightAt() - panelAt() - Offset(edgesNow().second, 0f)

    /** How far each half is drawn from where it is laid out, the drag under way included. */
    fun drawnLeftMove(): Offset = leftMove() + leftShift

    fun drawnRightMove(): Offset = rightMove() + rightShift

    /**
     * Pins both halves where they are drawn. At the start of any gesture, so
     * a half it does not move stays put whatever it does to the panel, and at
     * the end of one, to leave what it moved there. Each thumb can be moving
     * a half of its own, so this keeps the travel of the other one's drag.
     */
    fun hold() {
        pin = Pin(leftAt() + leftShift, rightAt() + rightShift, room.width)
        leftShift = Offset.Zero
        rightShift = Offset.Zero
    }

    /**
     * How much of a change in the panel's width the right half takes, which
     * is how far the resize grip on it moves.
     */
    fun rightShare(): Float =
        if (slices.isEmpty() || panel.width <= 0) 1f else (panel.width - edgesNow().second) / panel.width

    /**
     * The cut across the handle bar, in the panel's own pixels: where its left
     * piece ends and its right piece starts. Null while the panel is in one
     * piece.
     */
    fun handleCut(atBottom: Boolean): Pair<Float, Float>? =
        (if (atBottom) slices.lastOrNull() else slices.firstOrNull())?.let { it.left to it.right }

    /** Carries [part] by [delta] more, stopping at the edges of the room. */
    fun drag(part: FloatingPart, delta: Offset) {
        when (part) {
            FloatingPart.LEFT -> {
                val at = leftAt()
                leftShift = (at + leftShift + delta).inside(travel(edgesNow().first)) - at
            }
            FloatingPart.RIGHT -> {
                val at = rightAt()
                rightShift = (at + rightShift + delta).inside(travel(panel.width - edgesNow().second)) - at
            }
            FloatingPart.WHOLE -> Unit
        }
    }

    /** Moves the panel in one piece to [at]: the left half goes along, the right half keeps its place. */
    fun moveWholeTo(at: Offset) {
        pin = Pin(at, rightAt(), room.width)
    }

    /** The halves' places as shares of the room each can move in, to store. */
    fun toStore(): FloatingHalvesPlace {
        fun share(at: Float, travel: Float) = if (travel > 0f) (at / travel).coerceIn(0f, 1f) else 0.5f
        val (leftWidth, rightStart) = edgesNow()
        val left = leftAt()
        val right = rightAt()
        val leftTravel = travel(leftWidth)
        val rightTravel = travel(panel.width - rightStart)
        val place = FloatingHalvesPlace(
            leftX = share(left.x, leftTravel.x),
            leftY = share(left.y, leftTravel.y),
            rightX = share(right.x, rightTravel.x),
            rightY = share(right.y, rightTravel.y),
        )
        // An unchanged value is never written back, so it is not waited for.
        if (place != stored) pending = place
        return place
    }

    /**
     * Takes in the stored places. Our own writes keep the pin until the latest
     * comes back; one from anywhere else (a reset in settings) drops it.
     */
    fun onStored(place: FloatingHalvesPlace?, moving: Boolean) {
        if (place != stored) {
            when (pending) {
                null -> if (!moving) pin = null
                place -> pending = null
                else -> Unit
            }
        }
        stored = place
    }

    /**
     * Every rectangle of the two halves as drawn once no drag is under way,
     * the right half's first: where the halves overlap it is drawn on top, so
     * its touches win there. Empty while the panel is in one piece.
     */
    fun areas(): List<FloatingHalfArea> {
        val slices = slices
        if (slices.isEmpty()) return emptyList()
        val corner = roomOrigin + panelAt()
        val left = leftMove()
        val right = rightMove()
        fun area(rect: Rect, move: Offset) =
            FloatingHalfArea(rect.translate(corner + move).roundToIntRect(), -move.x.roundToInt(), -move.y.roundToInt())
        return slices.map { area(Rect(it.right, it.top, panel.width.toFloat(), it.bottom), right) } +
            slices.map { area(Rect(0f, it.top, it.left, it.bottom), left) }
    }

    /**
     * How far from its layout something laid out at [x], [y] in the window is
     * drawn. On a split bar row that includes the gap its right half is drawn
     * over by (see [SplitBarHalves]).
     */
    fun shiftAt(x: Float, y: Float): IntOffset {
        val slices = slices
        if (slices.isEmpty()) return IntOffset.Zero
        val bar = cutout.barHoleAt(y)
        val slice = slices.firstOrNull { y - cutout.boardOrigin.y < it.bottom } ?: slices.last()
        val onRight = if (bar != null) {
            x >= bar.left
        } else {
            x - cutout.boardOrigin.x >= (slice.left + slice.right) / 2f
        }
        val move = if (onRight) drawnRightMove() else drawnLeftMove()
        val gap = if (onRight && bar != null) bar.width else 0f
        return IntOffset((move.x + gap).roundToInt(), move.y.roundToInt())
    }

    private companion object {
        fun edgesOf(slices: List<HalfSlice>): Pair<Float, Float>? =
            if (slices.isEmpty()) null else slices.maxOf { it.left } to slices.minOf { it.right }

        /** Kept inside the room. */
        fun Offset.inside(travel: Offset) = Offset(x.coerceIn(0f, travel.x), y.coerceIn(0f, travel.y))

        /** The same on whole pixels, so a half at rest draws as sharp as the panel. */
        fun Offset.within(travel: Offset) = inside(travel).let { Offset(round(it.x), round(it.y)) }
    }
}

/** The halves of the floating keyboard while they are apart, for what is placed from its layout. */
internal val LocalFloatingHalves = staticCompositionLocalOf<FloatingHalves?> { null }

/**
 * Where the service hears where the two halves are, so it can give the rest
 * of the window's touches to the app and move the halves' own. An empty list
 * is a panel in one piece. A no-op outside the IME.
 */
val LocalFloatingHalvesReport = staticCompositionLocalOf<(List<FloatingHalfArea>) -> Unit> { {} }

/**
 * Passes the halves to the service as they come to rest, and takes them back
 * when they are gone. Not while [moving]: each report is a window layout
 * pass, and the finger is captured until it lifts anyway.
 */
@Composable
internal fun FloatingHalvesReporter(halves: FloatingHalves?, moving: () -> Boolean) {
    val report = LocalFloatingHalvesReport.current
    LaunchedEffect(halves, report) {
        if (halves == null) {
            report(emptyList())
            return@LaunchedEffect
        }
        snapshotFlow { if (moving()) null else halves.areas() }
            .filterNotNull()
            .collect { areas ->
                halves.rememberEdges()
                report(areas)
            }
    }
    DisposableEffect(report) {
        onDispose { report(emptyList()) }
    }
}

/**
 * Draws a panel's two halves where they were put, or the panel as it is while
 * it is in one piece. Both the cut and the places are read while drawing, so
 * a half following the finger redraws the panel and lays out nothing.
 */
internal fun Modifier.floatingHalves(halves: FloatingHalves): Modifier = this
    .onGloballyPositioned { halves.cutout.boardOrigin = it.positionInWindow() }
    .drawWithContent {
        val slices = halves.slices
        if (slices.isEmpty()) {
            drawContent()
        } else {
            // Open on every side but the cut, so each half keeps its shadow.
            val left = Path()
            val right = Path()
            slices.forEachIndexed { index, slice ->
                val top = if (index == 0) -OpenPx else slice.top
                val bottom = if (index == slices.lastIndex) OpenPx else slice.bottom
                left.addRect(Rect(-OpenPx, top, slice.left, bottom))
                right.addRect(Rect(slice.right, top, OpenPx, bottom))
            }
            drawHalf(halves.drawnLeftMove(), left)
            drawHalf(halves.drawnRightMove(), right)
        }
    }

private fun ContentDrawScope.drawHalf(move: Offset, half: Path) {
    translate(left = move.x, top = move.y) {
        clipPath(half) { this@drawHalf.drawContent() }
    }
}

/** This provider for a popup whose anchor may be on a half that is drawn away from its layout. */
@Composable
internal fun PopupPositionProvider.onItsHalf(): PopupPositionProvider {
    val halves = LocalFloatingHalves.current?.takeIf { it.host === LocalView.current } ?: return this
    return remember(this, halves) { HalfPopupPosition(this, halves) { it.center.toOffset() } }
}

/**
 * This provider for a popup over the whole key grid that belongs with the
 * half under [point], which is in the grid's own pixels. A stroke gives the
 * point it started from: its touches move with that half to the end, so that
 * is where the finger is, whatever it crosses.
 */
@Composable
internal fun PopupPositionProvider.onHalfAt(point: () -> Offset): PopupPositionProvider {
    val halves = LocalFloatingHalves.current?.takeIf { it.host === LocalView.current } ?: return this
    val at by rememberUpdatedState(point)
    return remember(this, halves) { HalfPopupPosition(this, halves) { it.topLeft.toOffset() + at() } }
}

private class HalfPopupPosition(
    private val inner: PopupPositionProvider,
    private val halves: FloatingHalves,
    /** What decides the half, in the window, from the anchor's bounds. */
    private val at: (IntRect) -> Offset,
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val point = at(anchorBounds)
        val shift = halves.shiftAt(point.x, point.y)
        return inner.calculatePosition(anchorBounds.translate(shift), windowSize, layoutDirection, popupContentSize)
    }
}

/**
 * How far a key preview's key has gone, on a floating panel, from where the
 * press read it: with the panel, which was at [carriedFrom] then and is drawn
 * at [panelAt] now (both in the compose root), and to where its half is drawn
 * while [halves] are apart. The half is told from [center], the key's centre
 * as the press read it, in the panel's own space, so it is the same half
 * however far the panel has gone since.
 */
internal fun previewCarry(
    carriedFrom: Offset?,
    panelAt: Offset,
    center: Offset,
    halves: FloatingHalves?,
): Offset {
    if (carriedFrom == null) return Offset.Zero
    val moved = panelAt - carriedFrom
    if (halves == null) return moved
    val at = center - carriedFrom + halves.cutout.boardOrigin
    return moved + halves.shiftAt(at.x, at.y).toOffset()
}

/** Far enough past the panel's edges that its shadow is inside. */
private const val OpenPx = 100_000f
