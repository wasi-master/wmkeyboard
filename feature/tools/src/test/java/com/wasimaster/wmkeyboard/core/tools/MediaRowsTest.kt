package com.wasimaster.wmkeyboard.core.tools

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * The GIF and sticker grid's rows end where they should (#1632).
 *
 * [WIDTH] and [GAP] are the grid in #1632's screenshots, which are 720 px
 * wide with the grid from 17 to 703 and four to a row. Its cells were up to
 * 157 px tall, and the shapes below are their widths over that.
 */
class MediaRowsTest {

    private fun shape(
        row: List<Float>,
        above: List<Float>? = null,
        last: Boolean = false,
        perRow: Int = 4,
        width: Int = WIDTH,
        spacing: Int = GAP,
    ) = MediaRows.shape(row, above, last, perRow, width, spacing)

    private fun assertFills(shape: MediaRowShape, width: Int = WIDTH, spacing: Int = GAP) {
        assertEquals(0, shape.lefts.first())
        assertEquals(width, shape.end)
        for (i in 1 until shape.lefts.size) {
            assertEquals(spacing, shape.lefts[i] - shape.lefts[i - 1] - shape.widths[i - 1])
        }
    }

    private fun items(ratios: List<Float>) =
        ratios.mapIndexed { i, ratio -> GifItem("i$i", "p", "f", "image/gif", ratio, GifSource.KLIPY) }

    private fun ratios(rows: List<List<GifItem>>) = rows.map { row -> row.map(GifSources::cellRatio) }

    @Test
    fun `four square stickers reach both edges`() {
        val row = shape(List(4) { 1f })
        assertFills(row)
        assertEquals(166, row.height)
        assertTrue(row.widths.all { abs(it - row.height) <= 1 })
    }

    @Test
    fun `the rows in the screenshots reach both edges`() {
        // The GIF row that ended at 557, and the sticker row that ended at 621.
        assertFills(shape(listOf(156f, 118f, 88f, 157f).map { it / 157f }))
        assertFills(shape(listOf(157f, 118f, 118f, 189f).map { it / 157f }))
        // Two GIF rows that already reached 703.
        assertFills(shape(listOf(195f, 195f, 126f, 147f).map { it / 127f }))
        assertFills(shape(listOf(245f, 165f, 145f, 110f).map { it / 138f }))
    }

    @Test
    fun `a full last row reaches both edges`() {
        assertFills(shape(List(4) { 1f }, above = List(4) { 1f }, last = true))
        assertFills(shape(listOf(2.2f, 2.2f), above = List(4) { 1f }, last = true))
    }

    @Test
    fun `a short last row lines up with the row above it`() {
        for (ratio in listOf(0.5625f, 0.75f, 1f, 1.1f)) {
            for (perRow in 2..6) {
                val above = List(perRow) { ratio }
                val full = shape(above, perRow = perRow)
                for (count in 1 until perRow) {
                    if (count * ratio >= GifSources.targetRowRatio(perRow)) continue
                    val end = shape(List(count) { ratio }, above, last = true, perRow = perRow)
                    val where = "$count of $perRow at $ratio"
                    assertEquals(where, full.height, end.height)
                    assertArrayEquals(where, full.lefts.copyOf(count), end.lefts)
                    assertArrayEquals(where, full.widths.copyOf(count), end.widths)
                }
            }
        }
    }

    @Test
    fun `a few results on their own are the size of a full row's`() {
        val full = shape(List(4) { 1f })
        val only = shape(List(2) { 1f }, last = true)
        assertEquals(full.height, only.height)
        assertArrayEquals(full.lefts.copyOf(2), only.lefts)
    }

    @Test
    fun `a last row with no room for another cell reaches both edges`() {
        // 4.1 of four squares' width: what is left over is no cell's width.
        assertFills(shape(listOf(1.9f, 1f, 1f), above = List(4) { 1f }, last = true))
    }

    @Test
    fun `a tall cell on its own is centred and no taller than the grid is wide`() {
        for (last in listOf(false, true)) {
            val row = shape(listOf(0.5f), last = last, perRow = 1)
            assertEquals(WIDTH, row.height)
            assertTrue(abs(row.lefts[0] - (WIDTH - row.end)) <= 1)
            assertTrue(row.lefts[0] > 0)
        }
        assertFills(shape(listOf(1.8f), perRow = 1))
    }

    @Test
    fun `every row but the last has even edges at every setting`() {
        for (perRow in 1..6) {
            for (width in listOf(300, WIDTH, 1440, 2960)) {
                for (spacing in listOf(0, 7, 42)) {
                    val rows = ratios(GifSources.rows(items(MIXED), perRow))
                    rows.dropLast(1).forEachIndexed { i, row ->
                        val shape = shape(row, rows.getOrNull(i - 1), perRow = perRow, width = width, spacing = spacing)
                        val where = "$row of $perRow in $width"
                        assertTrue(where, abs(shape.lefts.first() - (width - shape.end)) <= 1)
                        assertTrue(where, shape.height <= width)
                        // Centred only where a cell has the row to itself.
                        if (row.size > 1) assertFills(shape, width, spacing)
                    }
                    val last = shape(rows.last(), rows.getOrNull(rows.size - 2), last = true, perRow = perRow, width = width, spacing = spacing)
                    assertTrue(last.lefts.first() >= 0 && last.end <= width)
                }
            }
        }
    }

    @Test
    fun `a wide cell joins a row that would stretch further without it`() {
        // One square of two alone would be twice the height of its
        // neighbours, and with the banner the row is two thirds of it.
        val rows = GifSources.rows(items(listOf(1f, 2.6f, 1f, 1f)), perRow = 2)
        assertEquals(listOf(2, 2), rows.map { it.size })
    }

    @Test
    fun `no filled row is much taller than its neighbours`() {
        for (perRow in 2..6) {
            val rows = GifSources.rows(items(MIXED), perRow)
            for (row in ratios(rows).dropLast(1)) {
                // A full row of tall cells is as tall as those cells make it.
                if (row.size < perRow) assertTrue("$row of $perRow", GifSources.targetRowRatio(perRow) / row.sum() < 1.8f)
            }
        }
    }

    @Test
    fun `more results leave every row but the last where it was`() {
        for (perRow in 1..6) {
            val all = GifSources.rows(items(MIXED), perRow)
            for (count in 1..MIXED.size) {
                val some = GifSources.rows(items(MIXED).take(count), perRow).dropLast(1)
                assertEquals("$count at $perRow", all.take(some.size), some)
            }
        }
    }

    @Test
    fun `nothing in a row is nothing to place`() {
        assertEquals(0, shape(emptyList()).end)
    }

    private companion object {
        const val WIDTH = 686
        const val GAP = 7

        /** Every pairing of these shapes, next to each other somewhere in the list. */
        val MIXED = listOf(0.5f, 0.5625f, 0.75f, 1f, 1.3f, 1.78f, 2.6f).let { shapes ->
            shapes.flatMap { a -> shapes.flatMap { b -> listOf(a, b) } } + listOf(1f, 1f, 2.6f, 1f, 1f)
        }
    }
}
