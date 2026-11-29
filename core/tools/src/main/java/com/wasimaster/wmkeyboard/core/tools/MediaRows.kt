package com.wasimaster.wmkeyboard.core.tools

import kotlin.math.roundToInt

/**
 * One row of the GIF and sticker grid in whole pixels: the [height] its cells
 * share, and each cell's [lefts] and [widths], from the side the row starts at.
 */
class MediaRowShape(val height: Int, val lefts: IntArray, val widths: IntArray) {
    /** Where the last cell ends. */
    val end: Int get() = if (lefts.isEmpty()) 0 else lefts.last() + widths.last()
}

/**
 * The sizes of the rows [GifSources.rows] makes (#1632).
 *
 * A row fills the width, so the gap on its left is the gap on its right. Two
 * rows do not. One whose cells are so tall that filling the width would make
 * them taller than the grid is wide stops there and is centred. And the last
 * row, while it has room for more, starts where the others start and is as
 * tall as the row above it, so its cells line up with that row's.
 *
 * Every other row depends on itself alone, so adding results at the end moves
 * nothing but that last row.
 */
object MediaRows {

    /**
     * The sizes of [row]'s cells, whose shapes (width over height) it lists.
     *
     * [above] is the row before it, or null for the first, and [last] is
     * whether it is the last. [perRow] is the most cells a row takes, and
     * [width] and [spacing] are in pixels.
     */
    fun shape(
        row: List<Float>,
        above: List<Float>?,
        last: Boolean,
        perRow: Int,
        width: Int,
        spacing: Int,
    ): MediaRowShape {
        if (row.isEmpty()) return MediaRowShape(0, IntArray(0), IntArray(0))
        val fill = fillHeight(row, width, spacing)
        val sum = row.sum()
        if (last && row.size < perRow && sum < GifSources.targetRowRatio(perRow)) {
            // The only row, with none above it to match: as tall as a full row of squares.
            val height = minOf(fill, fillHeight(above ?: List(perRow) { 1f }, width, spacing), width.toFloat())
            val left = width - (height * sum + spacing * (row.size - 1))
            // A sliver left over, too narrow for any cell, is an uneven edge and not room for one.
            if (left >= height * NO_ROOM) return place(row, height, start = 0, spacing)
        }
        val height = minOf(fill, width.toFloat())
        val start = if (height < fill) ((width - height * sum - spacing * (row.size - 1)) / 2f).roundToInt() else 0
        return place(row, height, start, spacing)
    }

    /** The height at which [row]'s cells and the gaps between them take up [width]. */
    private fun fillHeight(row: List<Float>, width: Int, spacing: Int): Float =
        (width - spacing * (row.size - 1)).coerceAtLeast(row.size) / row.sum()

    /**
     * [row]'s cells at [height]. Both edges of each are rounded from the
     * running width, so a filled row ends on the last pixel and no rounding
     * adds up along it.
     */
    private fun place(row: List<Float>, height: Float, start: Int, spacing: Int): MediaRowShape {
        val lefts = IntArray(row.size)
        val widths = IntArray(row.size)
        var before = 0f
        for (i in row.indices) {
            val from = (before * height).roundToInt()
            before += row[i]
            lefts[i] = start + from + spacing * i
            widths[i] = ((before * height).roundToInt() - from).coerceAtLeast(1)
        }
        return MediaRowShape(height.roundToInt().coerceAtLeast(1), lefts, widths)
    }

    /** A share of the row's height, under the narrowest cell's [GifSources.MIN_CELL_RATIO]. */
    private const val NO_ROOM = 0.4f
}
