package com.wasimaster.wmkeyboard.ime.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.roundToIntRect
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.filterNotNull

/**
 * The centre gap of a split keyboard as a hole in the board (#1256): the app
 * behind shows through it and takes the taps that land in it, the way it does
 * everywhere above the keyboard.
 *
 * Each split row's gap spacer reports its rectangle here, in window pixels
 * (the spacer's width, the row's height). The frame, docked or floating, cuts
 * the rectangles out of everything it draws, and the service cuts them out of
 * the window's touchable region. Floating, the halves can also be drawn away
 * from each other (see [FloatingHalves]). Rows are cut at their own
 * midpoints, so the holes are one per row and need not line up; a row whose
 * spacebar bridges the gap (#399) has no spacer and stays solid.
 *
 * The bar rows over (or under) the keys — the suggestion strip, the toolbar,
 * the tools' own row and the rest of the stack — are split too, around the
 * nearest key row's hole: each is laid out that much narrower and drawn in
 * two halves either side of it (see [rememberSplitBarHalves]), so the hole runs up
 * through them in one column. An open panel has no key rows and so no hole,
 * and the bars over it keep the whole width.
 */
@Stable
internal class SplitGapCutout(
    /**
     * How far apart a bar row and the key rows may be and still have their
     * holes joined: the board's own padding between them, which would
     * otherwise cross the column as a solid band.
     */
    private val bridgePx: Float = 0f,
    override val host: Any? = null,
    foot: BoardFoot? = null,
) : DrawnShift {
    /**
     * What is under the last row's keys, for the holes to run down through;
     * null keeps them to the rows. It changes with the navigation bar and the
     * bottom padding, and the cutout stays: a new one would have no holes
     * until the board was laid out again.
     */
    var foot by mutableStateOf(foot)

    /** Each spacer's hole in window pixels, keyed by the spacer. */
    val gaps = mutableStateMapOf<Any, Rect>()

    /** Each bar row's own bounds in window pixels, keyed by the row. */
    val bands = mutableStateMapOf<Any, Rect>()

    /** Where the board's top-left corner sits in the window, so a hole can be drawn in board space. */
    override var boardOrigin by mutableStateOf(Offset.Zero)

    /** The board's bottom edge in the window. */
    private var boardBottom by mutableStateOf(Float.NaN)

    /**
     * Told of every change to where the holes are, from inside the layout pass
     * that made it. See [SplitGapReporter].
     */
    var onMoved: () -> Unit = {}

    fun putBoard(origin: Offset, height: Int) {
        val bottom = origin.y + height
        if (boardOrigin == origin && boardBottom == bottom) return
        boardOrigin = origin
        boardBottom = bottom
        onMoved()
    }

    fun put(key: Any, rect: Rect) {
        if (gaps[key] == rect) return
        gaps[key] = rect
        onMoved()
    }

    fun putBand(key: Any, rect: Rect) {
        if (bands[key] == rect) return
        bands[key] = rect
        onMoved()
    }

    /** The key row hole a bar row lines up with: the one nearest it, up or down. */
    private fun columnFor(band: Rect): Rect? = gaps.values.minByOrNull { gap ->
        maxOf(0f, maxOf(band.top, gap.top) - minOf(band.bottom, gap.bottom))
    }

    /**
     * The hole across a bar row, in window pixels, or null while the row is
     * drawn whole: no key row has a hole, or the hole is not inside the row.
     * Stretched over the board's padding to the key rows when that is all
     * there is between them.
     */
    fun barHole(band: Rect): Rect? {
        if (band.width <= 0f || band.height <= 0f) return null
        val column = columnFor(band) ?: return null
        if (column.left <= band.left || column.right >= band.right) return null
        var top = band.top
        var bottom = band.bottom
        if (column.top >= bottom && column.top - bottom <= bridgePx) bottom = column.top
        if (top >= column.bottom && top - column.bottom <= bridgePx) top = column.bottom
        return Rect(column.left, top, column.right, bottom)
    }

    /**
     * The hole across the bar row at [x], [y] in the window, or null off one
     * or on one that is whole. [reach] counts a point that far off a row as
     * on it; the row nearest up or down wins.
     */
    fun barHoleAt(x: Float, y: Float, reach: Float = 0f): Rect? {
        fun off(band: Rect) = maxOf(band.top - y, y - band.bottom, 0f)
        return bands.values
            .filter { x >= it.left - reach && x < it.right + reach && y >= it.top - reach && y < it.bottom + reach }
            .minByOrNull(::off)
            ?.let(::barHole)
    }

    /**
     * How much further right than its layout something laid out at [x], [y]
     * in the window is drawn: the gap's width on the right half of a split
     * bar row, and nothing anywhere else. The same whole pixels
     * [SplitBarTouchFrame] takes off a touch there.
     */
    fun gapAt(x: Float, y: Float): Int {
        val hole = barHoleAt(x, y) ?: return 0
        return if (x >= hole.left) hole.right.roundToInt() - hole.left.roundToInt() else 0
    }

    override fun shiftAt(x: Float, y: Float): IntOffset = IntOffset(gapAt(x, y), 0)

    /**
     * The other way round: where [at] on the board as drawn, in the window,
     * is on it as laid out. In the hole itself it is at the cut. [reach] is
     * [barHoleAt]'s.
     */
    fun laidOutAt(at: Offset, reach: Float = 0f): Offset {
        val hole = barHoleAt(at.x, at.y, reach) ?: return at
        val gap = hole.right.roundToInt() - hole.left.roundToInt()
        return if (at.x < hole.left) at else Offset(maxOf(hole.left, at.x - gap), at.y)
    }

    /** Every hole in the board: the key rows' and the bar rows'. */
    fun holes(): List<Rect> = (gaps.values + bands.values.mapNotNull(::barHole)).map(::toFoot)

    /**
     * [hole], run down through the board's padding when it is in the last row,
     * so no strip of board is left across the bottom of the gap. A last row
     * whose spacebar bridges the gap has no hole, and the one over it ends a
     * whole row too high to be taken for it.
     */
    private fun toFoot(hole: Rect): Rect {
        val foot = this.foot
        if (foot == null || boardBottom.isNaN()) return hole
        val floor = boardBottom - foot.navigationPx
        val below = floor - hole.bottom
        return if (below > 0f && below <= foot.paddingPx + FootSlackPx) hole.copy(bottom = floor) else hole
    }

    /**
     * The right halves of the split bar rows, where a touch has to be moved
     * back by the hole's width to reach what is drawn there (see
     * [SplitBarTouchFrame]).
     */
    fun shifts(): List<SplitBarShift> = bands.values.mapNotNull { band ->
        val hole = barHole(band) ?: return@mapNotNull null
        SplitBarShift(
            Rect(hole.right, band.top, band.right, band.bottom).roundToIntRect(),
            -(hole.right.roundToInt() - hole.left.roundToInt()),
        )
    }
}

/**
 * What a docked board has under its last row, in pixels: [paddingPx] of its
 * own, and the navigation bar's [navigationPx] under that, which is painted
 * across the gap as it is across the keys.
 */
internal data class BoardFoot(val paddingPx: Float, val navigationPx: Float)

/** Rounding between the rows' weights and the board's own edge. */
private const val FootSlackPx = 4f

/**
 * The right half of a split bar row, in window pixels, and how far a touch
 * there moves sideways to land on what the row drew there: the row is laid
 * out [dx] narrower and its right half drawn [dx] further right.
 */
data class SplitBarShift(val area: IntRect, val dx: Int)

/** The cutout a frame keeps while its gaps are see-through; null draws every gap solid. */
internal val LocalSplitGapCutout = staticCompositionLocalOf<SplitGapCutout?> { null }

/**
 * Where what is laid out on the board is drawn, where that is somewhere else.
 *
 * A split bar row's right half and the halves of a floating keyboard are only
 * moved as they are drawn, so every position and anchor Compose gives is where
 * the layout has them. A touch needs that, since [SplitBarTouchFrame] moves
 * it there too. Whatever is drawn at such a position needs [shiftAt] added.
 *
 * One for the whole board: the [SplitGapCutout] with the board in one piece,
 * or the [FloatingHalves] with the halves apart, which adds the same gap to
 * its halves' moves. So nothing is moved twice.
 */
internal interface DrawnShift {
    /**
     * The view the board is in. A popup is a view of its own with positions
     * of its own, and what is in one is drawn where it is laid out.
     */
    val host: Any?

    /** Where the board's top-left corner is laid out, in window pixels. */
    val boardOrigin: Offset

    /** How far from its layout something laid out at [x], [y] in the window is drawn. */
    fun shiftAt(x: Float, y: Float): IntOffset
}

/** The board's [DrawnShift], or null where all of it is drawn where it is laid out. */
internal val LocalDrawnShift = staticCompositionLocalOf<DrawnShift?> { null }

/** [LocalDrawnShift] for what is on the board itself: null inside a popup. */
@Composable
internal fun currentDrawnShift(): DrawnShift? =
    LocalDrawnShift.current?.takeIf { it.host === LocalView.current }

/**
 * Anchors a menu to this box where it is drawn, for menus that place
 * themselves and leave no position provider to wrap (see [onItsHalf]).
 *
 * A popup is placed by its parent's bounds. Its parent here is an empty box
 * the size of this one, laid out where this one is drawn. It takes no touches
 * and draws nothing, so nothing else changes. Its left edge says which half
 * the box is on, as a menu on a whole row opens from there.
 */
@Composable
internal fun BoxScope.DrawnAnchor(content: @Composable () -> Unit) {
    val shift = currentDrawnShift()
    if (shift == null) {
        content()
        return
    }
    var at by remember { mutableStateOf(Offset.Zero) }
    Box(
        modifier = Modifier
            .matchParentSize()
            // Outside the offset, so it is this box's place and not the
            // moved one's. Known before the offset is read, so a menu is in
            // the right place the first time it is placed.
            .onPlaced { at = it.positionInWindow() + Offset(1f, it.size.height / 2f) }
            // Absolute: a right-to-left toolbar would turn it round.
            .absoluteOffset { shift.shiftAt(at.x, at.y) },
    ) { content() }
}

/**
 * A node's bounds in the compose root, where the gap leaves it on the board:
 * for what is compared with a touch that did not start on its bar row. Null
 * for [cutout] is a board with no see-through gap. A half's own move is left
 * out, as it is from the touch.
 */
internal fun LayoutCoordinates.boundsPastGap(cutout: SplitGapCutout?): Rect {
    val bounds = boundsInRoot()
    if (cutout == null) return bounds
    val centre = positionInWindow() + Offset(size.width / 2f, size.height / 2f)
    return bounds.translate(cutout.gapAt(centre.x, centre.y).toFloat(), 0f)
}

/**
 * Where the service hears about the holes, as window rectangles, so it can
 * leave them out of the touchable region, and about the split bar rows'
 * right halves, whose touches it moves to where the row laid them out. Empty
 * lists put the whole board back. A no-op outside the IME (the settings
 * previews).
 */
val LocalSplitGapReport = staticCompositionLocalOf<(List<IntRect>, List<SplitBarShift>) -> Unit> { { _, _ -> } }

/**
 * The gap between a split row's halves. With no cutout it is the plain spacer
 * it always was; with one it also reports its rectangle, and takes it back
 * when the row leaves.
 */
@Composable
internal fun RowScope.SplitGapSpacer(weight: Float) {
    val cutout = LocalSplitGapCutout.current
    // The spacer's own name in the cutout's map.
    val key = remember { Any() }
    // Remembered: the row recomposes on every keystroke, and a fresh
    // onGloballyPositioned lambda each time reads as a changed modifier.
    val modifier = remember(cutout, weight) {
        val base = Modifier.weight(weight)
        if (cutout == null) {
            base
        } else {
            base.onGloballyPositioned { spacer ->
                // The spacer has no height of its own; the row it sits in has.
                val row = spacer.parentLayoutCoordinates ?: return@onGloballyPositioned
                val x = spacer.positionInWindow().x
                val y = row.positionInWindow().y
                cutout.put(key, Rect(x, y, x + spacer.size.width, y + row.size.height))
            }
        }
    }
    if (cutout != null) {
        DisposableEffect(cutout) {
            onDispose { cutout.gaps.remove(key) }
        }
    }
    Spacer(modifier = modifier)
}

/**
 * Draws the board with the holes cut out of it, and records where the board
 * sits so the window rectangles can be moved into its space. Both reads are
 * in the draw phase, so a hole moving redraws the board and recomposes
 * nothing.
 */
internal fun Modifier.splitGapHoles(cutout: SplitGapCutout?): Modifier =
    if (cutout == null) {
        this
    } else {
        this
            .onGloballyPositioned { cutout.putBoard(it.positionInWindow(), it.size.height) }
            .drawWithContent {
                val holes = cutout.holes()
                if (holes.isEmpty()) {
                    drawContent()
                } else {
                    val origin = cutout.boardOrigin
                    val path = Path()
                    for (hole in holes) path.addRect(hole.translate(-origin))
                    clipPath(path, ClipOp.Difference) { this@drawWithContent.drawContent() }
                }
            }
    }

/**
 * Passes the holes to the service as they change, sorted so the same holes
 * always read the same, and clears them when the cutout goes away (the
 * setting turned off, a resize started, the keyboard left). Not while
 * [moving]: a dragged floating panel moves every hole with it, each report
 * costs a window layout pass, and where they settle is all that matters.
 *
 * Told from inside the layout pass too, since the flow delivers a frame later
 * and the window's insets are worked out at the end of the pass: a board that
 * lies over the app would otherwise make the
 * app smaller for the first frame of every showing (#1801 was the same).
 */
@Composable
internal fun SplitGapReporter(cutout: SplitGapCutout?, moving: () -> Boolean = { false }) {
    val report = LocalSplitGapReport.current
    if (cutout != null) {
        // Before the first layout of what is being composed here.
        SideEffect {
            cutout.onMoved = {
                if (!moving()) cutout.reported().let { (holes, shifts) -> report(holes, shifts) }
            }
        }
    }
    LaunchedEffect(cutout, report) {
        if (cutout == null) {
            report(emptyList(), emptyList())
            return@LaunchedEffect
        }
        snapshotFlow { if (moving()) null else cutout.reported() }.filterNotNull().collect { (holes, shifts) -> report(holes, shifts) }
    }
    DisposableEffect(report, cutout) {
        onDispose {
            cutout?.onMoved = {}
            report(emptyList(), emptyList())
        }
    }
}

/** The holes and the bar rows' moves as the service takes them: whole pixels, always in the same order. */
private fun SplitGapCutout.reported(): Pair<List<IntRect>, List<SplitBarShift>> {
    val holes = holes()
        .map { IntRect(it.left.toInt(), it.top.toInt(), it.right.toInt(), it.bottom.toInt()) }
        .filter { it.width > 0 && it.height > 0 }
        .sortedWith(compareBy({ it.top }, { it.left }))
    val shifts = shifts()
        .filter { it.area.width > 0 && it.area.height > 0 && it.dx != 0 }
        .sortedWith(compareBy({ it.area.top }, { it.area.left }))
    return holes to shifts
}

/**
 * Splits a bar row around the key rows' hole while the cutout has one under
 * or over it. The row is laid out the hole's width narrower, as if the keys'
 * gap were not there, and then drawn in two: the part left of the hole where
 * it was, the part right of it moved over by the hole's width. Nothing sits
 * in the hole, and a touch on the right half is moved back by the same width
 * before it reaches the row (see [SplitBarTouchFrame]).
 *
 * The cut itself falls wherever the hole does, so what is on the row has to
 * keep an edge there or be drawn half on each side. The row's halves are
 * provided as [LocalSplitBarHalves] for that: the suggestion strip's word
 * slots and the toolbar's spread-out buttons meet at the cut (see
 * [cellsAroundCut] and [insetToCut]).
 *
 * The row's bounds are read in the layout pass after it is placed, so the
 * first frame a row appears in is drawn whole, and the next one split.
 */
@Composable
internal fun rememberSplitBarHalves(cutout: SplitGapCutout?): SplitBarHalves? {
    if (cutout == null) return null
    val halves = remember(cutout) { SplitBarHalves(cutout) }
    DisposableEffect(halves) {
        onDispose { cutout.bands.remove(halves) }
    }
    return halves
}

/**
 * One bar row split around the hole: the [modifier] that lays it out and
 * draws it in two, and where it is cut, for what is on the row to keep clear
 * of (see [cutIn]).
 */
internal class SplitBarHalves(private val cutout: SplitGapCutout) {
    /**
     * Where the hole falls across the row, in the row's own pixels: its start
     * and its width. Read in the layout and draw phases, so a hole moving
     * re-lays out and redraws the row and recomposes nothing.
     */
    fun span(width: Int): Pair<Int, Int>? {
        val band = cutout.bands[this] ?: return null
        val hole = cutout.barHole(band) ?: return null
        val start = (hole.left - band.left).roundToInt()
        val gap = hole.right.roundToInt() - hole.left.roundToInt()
        return if (start <= 0 || gap <= 0 || start + gap >= width) null else start to gap
    }

    /**
     * Where the row is cut, in window pixels as the row lays out (its right
     * half is only drawn further over, so a node on it reads its own
     * position as if the hole were not there), or null while it is whole.
     */
    fun cutX(): Float? {
        val band = cutout.bands[this] ?: return null
        val (start, _) = span(band.width.roundToInt()) ?: return null
        return band.left + start
    }

    val modifier: Modifier = Modifier.splitBarHalves(cutout, this)
}

/**
 * The split bar row a node sits on, or null off one. Provided by the bar
 * stack (see [rememberSplitBarHalves]).
 */
internal val LocalSplitBarHalves = staticCompositionLocalOf<SplitBarHalves?> { null }

/**
 * Where the split bar row is cut across a node that reports its place
 * through [tracker], in the node's own pixels, or null when the cut is not
 * inside it (or nothing is split). Read in composition: what lays itself out
 * around the cut recomposes when it moves, which is only when the board does.
 */
internal class SplitCutTracker(private val halves: SplitBarHalves) {
    private var left by mutableStateOf(Float.NaN)
    private var width by mutableStateOf(0)

    val tracker: Modifier = Modifier.onGloballyPositioned {
        left = it.positionInWindow().x
        width = it.size.width
    }

    /** The cut from the node's start, strictly inside it, or null. */
    fun cutIn(): Float? {
        val x = halves.cutX() ?: return null
        if (left.isNaN()) return null
        val local = x - left
        return local.takeIf { it > 0f && it < width }
    }

    /** The node's width as last laid out. */
    val laidOutWidth: Int get() = width
}

/** A [SplitCutTracker] while the node is on a split bar row, else null. */
@Composable
internal fun rememberSplitCutTracker(): SplitCutTracker? {
    val halves = LocalSplitBarHalves.current ?: return null
    return remember(halves) { SplitCutTracker(halves) }
}

/**
 * Widths for [count] cells across [width] pixels, [divider] apart, that put
 * the edge between two cells on [cut]: the cells before it share what is left
 * of it, the rest what is right of it, so no cell is cut in two by the hole.
 * The second value is the index of the first cell after the cut. Null for a
 * single cell, which can only be cut.
 */
internal fun cellsAroundCut(count: Int, width: Float, cut: Float, divider: Float = 0f): Pair<List<Float>, Int>? {
    if (count < 2 || cut <= 0f || cut >= width) return null
    val before = (cut / width * count).roundToInt().coerceIn(1, count - 1)
    val after = count - before
    val left = (cut - divider * (before - 1)) / before
    val right = (width - cut - divider * after) / after
    if (left <= 0f || right <= 0f) return null
    return List(count) { if (it < before) left else right } to before
}

/**
 * The inset that moves a row of [count] equal cells, [width] pixels in all,
 * so that an edge between two of them lands on [cut]: first how much goes at
 * the left, then how much at the right; one of the two is always zero. The
 * cells stay equal, a little narrower, with the inset as empty bar at one
 * end. Null when [cut] is not inside the row or there is one cell.
 */
internal fun insetToCut(count: Int, width: Float, cut: Float): Pair<Float, Float>? {
    if (count < 2 || cut <= 0f || cut >= width) return null
    val cell = width / count
    val before = (cut / cell).roundToInt().coerceIn(1, count - 1)
    val miss = cut - before * cell
    return if (miss >= 0f) miss * count / (count - before) to 0f else 0f to -miss * count / before
}

private fun Modifier.splitBarHalves(cutout: SplitGapCutout, halves: SplitBarHalves): Modifier {
    val key = halves
    fun span(width: Int) = halves.span(width)
    return this
        .onGloballyPositioned { row ->
            val origin = row.positionInWindow()
            cutout.putBand(key, Rect(origin.x, origin.y, origin.x + row.size.width, origin.y + row.size.height))
        }
        .drawWithContent {
            val split = span(size.width.roundToInt())
            if (split == null) {
                drawContent()
            } else {
                val (start, gap) = split
                clipRect(left = -FarPx, top = -FarPx, right = start.toFloat(), bottom = FarPx) {
                    this@drawWithContent.drawContent()
                }
                translate(left = gap.toFloat()) {
                    clipRect(left = start.toFloat(), top = -FarPx, right = FarPx, bottom = FarPx) {
                        this@drawWithContent.drawContent()
                    }
                }
            }
        }
        .layout { measurable, constraints ->
            val split = if (constraints.hasBoundedWidth) span(constraints.maxWidth) else null
            if (split == null) {
                val placeable = measurable.measure(constraints)
                layout(placeable.width, placeable.height) { placeable.place(0, 0) }
            } else {
                val gap = split.second
                val placeable = measurable.measure(
                    constraints.copy(
                        minWidth = (constraints.minWidth - gap).coerceAtLeast(0),
                        maxWidth = constraints.maxWidth - gap,
                    ),
                )
                layout(placeable.width + gap, placeable.height) { placeable.place(0, 0) }
            }
        }
}

/**
 * The most board padding a bar row's hole is stretched over to meet the key
 * rows' (see [SplitGapCutout.barHole]): more than the padding, less than a row.
 */
internal val SplitGapBridge = 16.dp

/** Far enough past the row's edges that what it draws over them is kept. */
private const val FarPx = 100_000f
