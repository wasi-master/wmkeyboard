package com.wasimaster.wmkeyboard.ime.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import org.junit.Assert.assertEquals
import org.junit.Test

/** Where a split bar row's buttons are drawn, against where they are laid out (#1256). */
class SplitGapCutoutTest {

    /** A 400 wide bar row over a key row cut from 150 to 250. */
    private fun cutout() = SplitGapCutout().apply {
        putBand("bar", Rect(0f, 0f, 400f, 40f))
        put("keys", Rect(150f, 40f, 250f, 100f))
    }

    @Test fun onlyTheRightHalfOfABarIsDrawnPastTheGap() {
        val cutout = cutout()
        assertEquals(IntOffset.Zero, cutout.shiftAt(149f, 20f))
        assertEquals(IntOffset(100, 0), cutout.shiftAt(150f, 20f))
        assertEquals(IntOffset(100, 0), cutout.shiftAt(299f, 20f))
    }

    /** The last row's hole runs down to the navigation bar; the row above a whole spacebar does not. */
    @Test fun theLastRowsHoleReachesTheFootOfTheBoard() {
        val cutout = SplitGapCutout(foot = BoardFoot(paddingPx = 20f, navigationPx = 30f))
        cutout.put("last", Rect(150f, 40f, 250f, 100f))
        cutout.putBoard(Offset.Zero, 150)
        assertEquals(120f, cutout.holes().single().bottom)
        cutout.putBoard(Offset.Zero, 210)
        assertEquals(100f, cutout.holes().single().bottom)
    }

    /** The navigation bar comes and goes without the holes being laid out again. */
    @Test fun aNewFootMovesTheHolesItAlreadyHas() {
        val cutout = SplitGapCutout(foot = BoardFoot(paddingPx = 20f, navigationPx = 30f))
        cutout.put("last", Rect(150f, 40f, 250f, 100f))
        cutout.putBoard(Offset.Zero, 150)
        cutout.foot = BoardFoot(paddingPx = 50f, navigationPx = 0f)
        assertEquals(150f, cutout.holes().single().bottom)
    }

    @Test fun nothingElseIsMoved() {
        val cutout = cutout()
        // The keys, and what stands beside the bar.
        assertEquals(0, cutout.gapAt(300f, 60f))
        assertEquals(0, cutout.gapAt(410f, 20f))
        // An open panel, with no key rows to cut the bar along.
        cutout.gaps.clear()
        assertEquals(0, cutout.gapAt(300f, 20f))
        assertEquals(Offset(300f, 20f), cutout.laidOutAt(Offset(300f, 20f)))
    }

    /** A hint is drawn where a touch on it would be moved back from, to the pixel. */
    @Test fun whatIsDrawnPastTheGapIsTouchedWhereItWasLaidOut() {
        val cutout = SplitGapCutout().apply {
            putBand("bar", Rect(0f, 0f, 400f, 40f))
            put("keys", Rect(150.4f, 40f, 250.6f, 100f))
        }
        val laidOut = Offset(220f, 20f)
        val drawn = laidOut + Offset(cutout.gapAt(laidOut.x, laidOut.y).toFloat(), 0f)
        val move = splitTouchMove(emptyList(), cutout.shifts(), drawn.x.toInt(), drawn.y.toInt())
        assertEquals(laidOut, drawn + Offset(move.x.toFloat(), move.y.toFloat()))
        assertEquals(laidOut, cutout.laidOutAt(drawn))
    }

    @Test fun aFingerCrossingTheGapIsTakenToTheBarAsLaidOut() {
        val cutout = cutout()
        assertEquals(Offset(100f, 20f), cutout.laidOutAt(Offset(100f, 20f)))
        // In the hole there is nothing to be on but the cut.
        assertEquals(Offset(150f, 20f), cutout.laidOutAt(Offset(200f, 20f)))
        assertEquals(Offset(150f, 20f), cutout.laidOutAt(Offset(250f, 20f)))
        assertEquals(Offset(200f, 20f), cutout.laidOutAt(Offset(300f, 20f)))
    }

    /** A drop counts a little past the bar's edges, and the finger does not jump as it leaves. */
    @Test fun theBarReachesPastItsEdgesForADrop() {
        val cutout = cutout()
        assertEquals(Offset(300f, -10f), cutout.laidOutAt(Offset(300f, -10f)))
        assertEquals(Offset(200f, -10f), cutout.laidOutAt(Offset(300f, -10f), reach = 30f))
        assertEquals(Offset(310f, 20f), cutout.laidOutAt(Offset(410f, 20f), reach = 30f))
        assertEquals(Offset(300f, -40f), cutout.laidOutAt(Offset(300f, -40f), reach = 30f))
    }

    /** A hint over a toolbar button, on the floating panel in one piece. */
    @Test fun aHintIsCarriedPastTheGapOnce() {
        val cutout = cutout()
        cutout.boardOrigin = Offset.Zero
        val from = Offset(0f, 0f)
        assertEquals(Offset.Zero, previewCarry(from, from, Offset(100f, 20f), cutout))
        assertEquals(Offset(100f, 0f), previewCarry(from, from, Offset(200f, 20f), cutout))
        assertEquals(Offset(130f, 5f), previewCarry(from, Offset(30f, 5f), Offset(200f, 20f), cutout))
        // With the halves apart, the gap is already in the half's own move.
        val halves = FloatingHalves(cutout).apply {
            panel = IntSize(400, 100)
            room = IntSize(400, 100)
        }
        assertEquals(Offset(100f, 0f), previewCarry(from, from, Offset(200f, 20f), halves))
    }
}
