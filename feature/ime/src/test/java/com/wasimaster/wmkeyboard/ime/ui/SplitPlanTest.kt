package com.wasimaster.wmkeyboard.ime.ui

import com.wasimaster.wmkeyboard.core.layout.Key
import com.wasimaster.wmkeyboard.core.layout.KeyAction
import com.wasimaster.wmkeyboard.core.layout.Layouts
import com.wasimaster.wmkeyboard.core.layout.expandForTablet
import com.wasimaster.wmkeyboard.core.layout.sidePadFor
import com.wasimaster.wmkeyboard.core.layout.tabletGridWidth
import com.wasimaster.wmkeyboard.core.settings.DeviceForm
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.core.settings.SplitCut
import com.wasimaster.wmkeyboard.core.settings.SplitHalfUnit
import com.wasimaster.wmkeyboard.core.settings.SplitHalvesSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Halves of a set width ([SplitHalfUnit.DP]), row by row. */
class SplitPlanTest {

    /** Norwegian on a small tablet held sideways: eleven letters a row, Tab to backslash around them. */
    private val nordic = Layouts.QWERTY.copy(
        rows = Layouts.QWERTY.rows.mapIndexed { i, row ->
            when (i) {
                0 -> row + Key("å")
                1 -> row + Key("ø") + Key("æ")
                else -> row
            }
        },
    )
    private val tablet = nordic.expandForTablet(DeviceForm.SMALL_TABLET, numberRowShown = false)
    private val grid = tabletGridWidth(nordic, DeviceForm.SMALL_TABLET)!!

    private fun plan(
        halves: SplitHalvesSettings,
        boardDp: Float = 1000f,
        splitSpacebar: Boolean = true,
        floating: Boolean = false,
    ): SplitPlan {
        val settings = KeyboardSettings(splitKeyboard = true, floatingKeyboard = floating)
        val behavior = settings.layoutBehavior.copy(splitHalves = halves, splitSpacebar = splitSpacebar)
        return settings.copy(layoutBehavior = behavior).splitPlan(boardDp, tablet.rows, grid)!!
    }

    private val hands = SplitHalvesSettings(cut = SplitCut.HANDS, unit = SplitHalfUnit.DP, leftWidthDp = 300, rightWidthDp = 320)

    /** The left half, the gap and the right half of [row] as drawn, in shares of the board. */
    private fun SplitPlan.shares(row: List<Key>, weight: Float = grid, fills: Boolean = false): Triple<Float, Float, Float> {
        val cut = cutRow(row, weight, fills)
        val pad = sidePadFor(row, weight).coerceAtLeast(0f)
        val left = (pad + cut.left.sumOf { it.width.toDouble() }.toFloat()) * cut.leftScale
        val right = (pad + cut.right.sumOf { it.width.toDouble() }.toFloat()) * cut.rightScale
        val total = left + cut.gapWeight + right
        return Triple(left / total, cut.gapWeight / total, right / total)
    }

    @Test
    fun `the widest row of each half is as wide as was asked`() {
        val shares = tablet.rows.map { plan(hands).shares(it) }
        assertEquals(0.300f, shares.maxOf { it.first }, 0.001f)
        assertEquals(0.320f, shares.maxOf { it.third }, 0.001f)
        assertEquals(0.380f, shares.minOf { it.second }, 0.001f)
    }

    /** What the letter side padding (#1943) is worked out from. */
    @Test
    fun `a row weighs what its halves and its gap are drawn at`() {
        val percent = SplitPlan(gapPercent = 12, halves = SplitHalfScales(0.7f, 1f))
        for (row in tablet.rows) for (plan in listOf(plan(hands), percent)) {
            val cut = plan.cutRow(row, grid)
            val pad = sidePadFor(row, grid).coerceAtLeast(0f)
            val left = (pad + cut.left.sumOf { it.width.toDouble() }.toFloat()) * cut.leftScale
            val right = (pad + cut.right.sumOf { it.width.toDouble() }.toFloat()) * cut.rightScale
            assertEquals(left + cut.gapWeight + right, plan.rowWeight(row, grid), 0.01f)
        }
    }

    /** The odd key of a long row goes into the gap's side, not into the other letters' width. */
    @Test
    fun `a half's letters are equally wide on every row`() {
        val cuts = tablet.rows.map { plan(hands).cutRow(it, grid) }
        assertEquals(1, cuts.map { it.leftScale }.distinct().size)
        assertEquals(1, cuts.map { it.rightScale }.distinct().size)
    }

    @Test
    fun `a divided spacebar reaches the gap on both sides`() {
        val (left, gap, right) = plan(hands).shares(tablet.rows.last())
        assertEquals(0.300f, left, 0.001f)
        assertEquals(0.380f, gap, 0.001f)
        assertEquals(0.320f, right, 0.001f)
    }

    @Test
    fun `a spacebar kept whole takes all the room between the halves`() {
        val row = tablet.rows.last()
        val cut = plan(hands, splitSpacebar = false).cutRow(row, grid)
        assertEquals(KeyAction.Space, cut.left[cut.bridge].action)
        assertEquals(0f, cut.gapWeight, 0f)
        val drawn = cut.left.withIndex().sumOf { (i, key) ->
            val scale = if (i < cut.bridge) cut.leftScale else if (i > cut.bridge) cut.rightScale else 1f
            (key.width * scale).toDouble()
        }
        assertEquals(grid, drawn.toFloat(), 0.001f)
        assertTrue(cut.left[cut.bridge].width > grid * 0.38f)
    }

    /** The digits are laid out by their own count, and so take the whole of their half. */
    @Test
    fun `a row with a pitch of its own fills its halves`() {
        val digits = (1..9).map { Key("$it") } + Key("0")
        val (left, _, right) = plan(hands).shares(digits, weight = 10f, fills = true)
        assertEquals(0.300f, left, 0.001f)
        assertEquals(0.320f, right, 0.001f)
    }

    /** Shift z x c v b | n m æ å Backspace, twelve wide under rows of ten, narrows its own keys and no others. */
    @Test
    fun `a row too long for the grid fills its halves and leaves the others alone`() {
        fun row(labels: String) = labels.split(" ").map { Key(it) }
        val long = listOf(Key("⇧", action = KeyAction.Shift, width = 1.5f)) + row("z x c v b n m æ å") +
            Key("⌫", action = KeyAction.Delete, width = 1.5f)
        val top = row("q w e r t y u i o p")
        val fixed = FixedHalves.of(hands.copy(leftWidthDp = 240, rightWidthDp = 240), 1000f, listOf(top, long), 10f)
        val plan = SplitPlan(gapPercent = 50, splitSpacebar = true, cut = SplitCut.HANDS, fixed = fixed)
        for (each in listOf(top, long)) {
            val (left, gap, right) = plan.shares(each, weight = 10f)
            assertEquals(0.240f, left, 0.001f)
            assertEquals(0.520f, gap, 0.001f)
            assertEquals(0.240f, right, 0.001f)
        }
    }

    /** ?123 is ten wide on the letters' grid, and its keys stay the letters' size. */
    @Test
    fun `the symbols keep the letters' key width`() {
        val plan = plan(hands)
        val symbols = plan.cutRow(Layouts.SYMBOLS.rows[1], grid)
        val letters = plan.cutRow(tablet.rows[0], grid)
        assertEquals(letters.leftScale, symbols.leftScale, 0.001f)
        assertEquals(letters.rightScale, symbols.rightScale, 0.001f)
    }

    @Test
    fun `halves too wide for the screen narrow together and keep a gap`() {
        val narrow = plan(hands, boardDp = 400f)
        val (left, gap, right) = narrow.shares(tablet.rows.last())
        assertEquals(0.05f, gap, 0.001f)
        assertEquals(300f / 320f, left / right, 0.001f)
    }

    @Test
    fun `a floating panel keeps to the split gap`() {
        assertNotNull(plan(hands).fixed)
        assertNull(plan(hands, floating = true).fixed)
    }

    @Test
    fun `a row of one key stays whole`() {
        val cut = plan(hands).cutRow(listOf(Key("a")), grid)
        assertEquals(1, cut.left.size)
        assertEquals(0, cut.right.size)
        assertEquals(0f, cut.gapWeight, 0f)
    }

    /** Smart taps and glides measure in key widths, so they need the one that is drawn. */
    @Test
    fun `the key width is the drawn one`() {
        val plan = plan(hands.copy(rightWidthDp = 300))
        val row = plan.cutRow(tablet.rows[0], grid)
        assertEquals((row.leftScale + row.rightScale) / 2f, plan.keyScale(grid), 0.001f)
        // By shares: a gap of a quarter makes ten keys share 10 / 12.5 of the board.
        assertEquals(0.8f, SplitPlan(gapPercent = 25).keyScale(10f), 0.001f)
    }
}
