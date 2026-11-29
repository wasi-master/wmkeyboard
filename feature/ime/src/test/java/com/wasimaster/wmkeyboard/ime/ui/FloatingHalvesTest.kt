package com.wasimaster.wmkeyboard.ime.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The floating split keyboard's halves, each with a place of its own (#1596). */
class FloatingHalvesTest {

    private val panel = IntSize(400, 200)

    /** A 400 by 200 panel at 100, 100 in the window, two rows cut from 150 to 250, in a 1000 by 800 room. */
    private fun halves(): FloatingHalves {
        val cutout = SplitGapCutout()
        cutout.boardOrigin = Offset(100f, 100f)
        cutout.put("top", Rect(250f, 100f, 350f, 180f))
        cutout.put("bottom", Rect(250f, 180f, 350f, 260f))
        return FloatingHalves(cutout).apply {
            panel = this@FloatingHalvesTest.panel
            room = IntSize(1000, 800)
            whole = Offset(0.5f, 0.5f)
        }
    }

    @Test fun slicesCoverThePanelFromTopToBottom() {
        val holes = listOf(
            Rect(160f, 90f, 240f, 150f),
            Rect(150f, 20f, 250f, 80f),
        )
        assertEquals(
            listOf(HalfSlice(0f, 80f, 150f, 250f), HalfSlice(80f, 200f, 160f, 240f)),
            halfSlices(holes, panel),
        )
    }

    @Test fun aPanelWithNoHoleInsideItIsInOnePiece() {
        assertTrue(halfSlices(emptyList(), panel).isEmpty())
        assertTrue(halfSlices(listOf(Rect(0f, 0f, 100f, 50f), Rect(300f, 0f, 400f, 50f)), panel).isEmpty())
        assertTrue(halfSlices(listOf(Rect(150f, 0f, 250f, 50f)), IntSize.Zero).isEmpty())
    }

    @Test fun halvesStartOutWhereThePanelIs() {
        val halves = halves()
        assertEquals(Offset(300f, 300f), halves.leftAt())
        assertEquals(Offset(550f, 300f), halves.rightAt())
        assertEquals(Offset(300f, 300f), halves.panelAt())
        assertEquals(Offset.Zero, halves.drawnLeftMove())
        assertEquals(Offset.Zero, halves.drawnRightMove())
        assertEquals(150f to 250f, halves.handleCut(atBottom = true))
    }

    @Test fun aHalfMovesWithoutTheOther() {
        val halves = halves()
        halves.hold()
        halves.drag(FloatingPart.RIGHT, Offset(100f, -200f))
        assertEquals(Offset(100f, -200f), halves.drawnRightMove())
        assertEquals(Offset.Zero, halves.drawnLeftMove())
        halves.hold()
        assertEquals(Offset(650f, 100f), halves.rightAt())
        assertEquals(Offset(300f, 300f), halves.leftAt())
        assertEquals(
            listOf(
                FloatingHalfArea(IntRect(650, 100, 800, 180), -100, 200),
                FloatingHalfArea(IntRect(650, 180, 800, 300), -100, 200),
                FloatingHalfArea(IntRect(300, 300, 450, 380), 0, 0),
                FloatingHalfArea(IntRect(300, 380, 450, 500), 0, 0),
            ),
            halves.areas(),
        )
    }

    /** The panel is laid out on the screen even where its left half leaves it no room. */
    @Test fun aHalfReachesTheEdgeThePanelCannot() {
        val halves = halves()
        halves.hold()
        halves.drag(FloatingPart.LEFT, Offset(10_000f, 0f))
        halves.hold()
        assertEquals(Offset(850f, 300f), halves.leftAt())
        assertEquals(Offset(600f, 300f), halves.panelAt())
        assertEquals(Offset(250f, 0f), halves.drawnLeftMove())
        assertEquals(Offset(550f, 300f), halves.rightAt())
        assertEquals(Offset(-300f, 0f), halves.drawnRightMove())
    }

    /** Both thumbs at once: the second gesture's start keeps what the first has travelled. */
    @Test fun aSecondDragKeepsTheFirst() {
        val halves = halves()
        halves.hold()
        halves.drag(FloatingPart.LEFT, Offset(-50f, 0f))
        halves.hold()
        halves.drag(FloatingPart.RIGHT, Offset(50f, 0f))
        halves.drag(FloatingPart.LEFT, Offset(-50f, 0f))
        halves.hold()
        assertEquals(Offset(200f, 300f), halves.leftAt())
        assertEquals(Offset(600f, 300f), halves.rightAt())
    }

    @Test fun onlyAPlaceFromElsewhereDropsOneSetByHand() {
        val halves = halves()
        halves.hold()
        halves.drag(FloatingPart.LEFT, Offset(-300f, -300f))
        halves.hold()
        val first = halves.toStore()
        halves.hold()
        halves.drag(FloatingPart.LEFT, Offset(85f, 60f))
        halves.hold()
        val second = halves.toStore()
        assertEquals(0.1f, second.leftX, 0.0001f)
        assertEquals(0.1f, second.leftY, 0.0001f)
        // Our own writes coming back, the older one after the newer was made.
        halves.onStored(first, moving = false)
        assertEquals(Offset(85f, 60f), halves.leftAt())
        halves.onStored(second, moving = false)
        assertEquals(Offset(85f, 60f), halves.leftAt())
        // The Layout screen's reset.
        halves.onStored(null, moving = false)
        assertEquals(Offset(300f, 300f), halves.leftAt())
        assertEquals(Offset(550f, 300f), halves.rightAt())
    }

    @Test fun aPanelInOnePieceKeepsTheHalvesPlaces() {
        val halves = halves()
        halves.hold()
        halves.drag(FloatingPart.RIGHT, Offset(100f, 100f))
        halves.hold()
        halves.rememberEdges()
        halves.cutout.gaps.clear()
        assertTrue(halves.areas().isEmpty())
        assertNull(halves.handleCut(atBottom = true))
        assertEquals(1f, halves.rightShare(), 0f)
        assertEquals(IntOffset.Zero, halves.shiftAt(380f, 110f))
        halves.moveWholeTo(Offset(40f, 50f))
        assertEquals(Offset(40f, 50f), halves.panelAt())
        assertEquals(Offset(650f, 400f), halves.rightAt())
    }

    @Test fun whatIsAnchoredOnAHalfMovesWithIt() {
        val halves = halves()
        halves.hold()
        halves.drag(FloatingPart.RIGHT, Offset(100f, -200f))
        halves.hold()
        assertEquals(IntOffset.Zero, halves.shiftAt(120f, 110f))
        assertEquals(IntOffset(100, -200), halves.shiftAt(380f, 110f))
        // Below the last row, on the handle bar, too.
        assertEquals(IntOffset(100, -200), halves.shiftAt(380f, 290f))
        assertEquals(150f / 400f, halves.rightShare(), 0.0001f)
    }

    /** A bar row's right half is drawn the gap's width over, on top of its half's own move. */
    @Test fun aSplitBarRowAddsItsGap() {
        val halves = halves()
        halves.cutout.boardOrigin = Offset(100f, 60f)
        halves.cutout.putBand("bar", Rect(100f, 60f, 500f, 100f))
        halves.hold()
        halves.drag(FloatingPart.RIGHT, Offset(0f, -50f))
        assertEquals(IntOffset.Zero, halves.shiftAt(249f, 80f))
        assertEquals(IntOffset(100, -50), halves.shiftAt(251f, 80f))
    }

    @Test fun aKeyPreviewFollowsItsPanel() {
        val from = Offset(100f, 100f)
        val key = Offset(120f, 110f)
        // A frame that stays put has nothing to follow.
        assertEquals(Offset.Zero, previewCarry(null, Offset(300f, 50f), key, null))
        assertEquals(Offset.Zero, previewCarry(from, from, key, null))
        assertEquals(Offset(200f, -50f), previewCarry(from, Offset(300f, 50f), key, null))
    }

    @Test fun aKeyPreviewFollowsItsHalf() {
        val halves = halves()
        halves.hold()
        halves.drag(FloatingPart.RIGHT, Offset(100f, -200f))
        val from = Offset(100f, 100f)
        val left = Offset(120f, 110f)
        val right = Offset(380f, 110f)
        assertEquals(Offset.Zero, previewCarry(from, from, left, halves))
        assertEquals(Offset(100f, -200f), previewCarry(from, from, right, halves))
        // The panel laid out somewhere else since the press: the same halves,
        // and the window's own offset from the compose root makes no difference.
        halves.cutout.boardOrigin = Offset(100f, 130f)
        halves.cutout.put("top", Rect(250f, 130f, 350f, 210f))
        halves.cutout.put("bottom", Rect(250f, 210f, 350f, 290f))
        assertEquals(Offset(40f, 0f), previewCarry(from, Offset(140f, 100f), left, halves))
        assertEquals(Offset(140f, -200f), previewCarry(from, Offset(140f, 100f), right, halves))
    }

    @Test fun touchesGoBackToWhereTheyWereLaidOut() {
        val areas = listOf(
            FloatingHalfArea(IntRect(650, 100, 800, 300), -100, 200),
            FloatingHalfArea(IntRect(300, 300, 450, 500), 0, 0),
        )
        val bars = listOf(SplitBarShift(IntRect(550, 300, 700, 340), -100))
        // Outside both halves nothing moves, though the window does not get such a touch.
        assertEquals(IntOffset.Zero, splitTouchMove(areas, bars, 10, 10))
        assertEquals(IntOffset.Zero, splitTouchMove(areas, bars, 310, 310))
        // On the right half's keys: its move alone.
        assertEquals(IntOffset(-100, 200), splitTouchMove(areas, bars, 700, 200))
        // On its bar row, looked up where the panel laid it out: the gap as well.
        assertEquals(IntOffset(-200, 200), splitTouchMove(areas, bars, 700, 110))
        // In one piece, the bar rows on their own.
        assertEquals(IntOffset(-100, 0), splitTouchMove(emptyList(), bars, 600, 310))
    }

    @Test fun whereHalvesOverlapTheOneOnTopTakesTheTouch() {
        val areas = listOf(
            FloatingHalfArea(IntRect(0, 0, 100, 100), 7, 0),
            FloatingHalfArea(IntRect(50, 50, 150, 150), 9, 0),
        )
        assertEquals(IntOffset(7, 0), splitTouchMove(areas, emptyList(), 60, 60))
        assertEquals(IntOffset(9, 0), splitTouchMove(areas, emptyList(), 120, 120))
    }
}
