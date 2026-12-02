package com.wasimaster.wmkeyboard.ime.ui

import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.wasimaster.wmkeyboard.core.settings.EmojiBarMode
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.core.settings.LayoutBehaviorSettings
import com.wasimaster.wmkeyboard.ime.KeyboardUiState
import com.wasimaster.wmkeyboard.ime.LayoutMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** Rows the keyboard leaves out while the app above it is short of room (#1551). */
class AppRoomTrimTest {

    private val emoji = RoomRowHeight(RoomRow.EMOJI, 40)
    private val symbol = RoomRowHeight(RoomRow.SYMBOL, 40)
    private val arrow = RoomRowHeight(RoomRow.ARROW, 50)
    private val all = listOf(emoji, symbol, arrow)
    private val margin = 24

    @Test
    fun `nothing goes while it is off`() {
        assertEquals(emptySet<RoomRow>(), roomRowsToHide(10, all, minRoomPx = 0, marginPx = margin, hiddenNow = emptySet()))
    }

    @Test
    fun `nothing goes when the app has the room`() {
        assertEquals(emptySet<RoomRow>(), roomRowsToHide(400, all, 300, margin, emptySet()))
        assertEquals(emptySet<RoomRow>(), roomRowsToHide(300, all, 300, margin, emptySet()))
    }

    @Test
    fun `nothing goes when no row is on`() {
        assertEquals(emptySet<RoomRow>(), roomRowsToHide(10, emptyList(), 300, margin, emptySet()))
    }

    @Test
    fun `rows go in order until the app has the room`() {
        assertEquals(setOf(RoomRow.EMOJI), roomRowsToHide(270, all, 300, margin, emptySet()))
        assertEquals(setOf(RoomRow.EMOJI, RoomRow.SYMBOL), roomRowsToHide(230, all, 300, margin, emptySet()))
        assertEquals(setOf(RoomRow.EMOJI, RoomRow.SYMBOL, RoomRow.ARROW), roomRowsToHide(200, all, 300, margin, emptySet()))
    }

    @Test
    fun `the first row on goes first, whichever it is`() {
        val noEmoji = listOf(symbol, arrow)
        assertEquals(setOf(RoomRow.SYMBOL), roomRowsToHide(270, noEmoji, 300, margin, emptySet()))
        assertEquals(setOf(RoomRow.ARROW), roomRowsToHide(270, listOf(arrow), 300, margin, emptySet()))
    }

    @Test
    fun `every row stays out when even that is not enough`() {
        assertEquals(setOf(RoomRow.EMOJI, RoomRow.SYMBOL, RoomRow.ARROW), roomRowsToHide(50, all, 300, margin, emptySet()))
    }

    @Test
    fun `a row comes back only with the margin to spare`() {
        val out = setOf(RoomRow.EMOJI)
        // Just enough for every row, but not the margin: the emoji row stays out.
        assertEquals(out, roomRowsToHide(305, all, 300, margin, out))
        assertEquals(out, roomRowsToHide(300 + margin - 1, all, 300, margin, out))
        // The margin and more: it comes back.
        assertEquals(emptySet<RoomRow>(), roomRowsToHide(300 + margin, all, 300, margin, out))
    }

    @Test
    fun `rows come back one at a time as the room grows`() {
        val out = setOf(RoomRow.EMOJI, RoomRow.SYMBOL, RoomRow.ARROW)
        // With the emoji and symbol rows out the app would have 300: enough,
        // but not the margin, so the arrow row stays out too.
        assertEquals(out, roomRowsToHide(220, all, 300, margin, out))
        // Room for the arrow row and the margin, not yet the symbol row.
        assertEquals(setOf(RoomRow.EMOJI, RoomRow.SYMBOL), roomRowsToHide(250, all, 300, margin, out))
        // The symbol row as well.
        assertEquals(setOf(RoomRow.EMOJI), roomRowsToHide(290, all, 300, margin, out))
    }

    @Test
    fun `the room with every row is the measured room less the rows left out`() {
        assertEquals(300, roomWithAllRows(300, all, emptySet()))
        assertEquals(220, roomWithAllRows(300, all, setOf(RoomRow.EMOJI, RoomRow.SYMBOL)))
        // A row that is not on is not counted, even when it was asked to be left out.
        assertEquals(300, roomWithAllRows(300, listOf(symbol), setOf(RoomRow.EMOJI)))
    }

    @Test
    fun `leaving rows out never changes the decision that left them out`() {
        // The loop the measurement would make if it fed itself: hide, measure
        // the taller room, decide again. It has to settle on the first answer.
        for (start in 150..360 step 7) {
            var hidden = emptySet<RoomRow>()
            var measured = start
            repeat(5) {
                val next = roomRowsToHide(roomWithAllRows(measured, all, hidden), all, 300, margin, hidden)
                measured = start + all.filter { it.row in next }.sumOf { it.px }
                if (it > 0) assertEquals("from $start", hidden, next)
                hidden = next
            }
        }
    }

    @Test
    fun `the settings leave out just the rows asked for`() {
        val on = KeyboardSettings(
            emojiBarMode = EmojiBarMode.ALWAYS,
            symbolRowEnabled = true,
            layoutBehavior = LayoutBehaviorSettings(arrowRow = true),
        )
        assertSame(on, on.withoutRoomRows(emptySet()))
        val noEmoji = on.withoutRoomRows(setOf(RoomRow.EMOJI))
        assertEquals(EmojiBarMode.OFF, noEmoji.emojiBarMode)
        assertTrue(noEmoji.symbolRowEnabled)
        assertTrue(noEmoji.layoutBehavior.arrowRow)
        val none = on.withoutRoomRows(setOf(RoomRow.EMOJI, RoomRow.SYMBOL, RoomRow.ARROW))
        assertEquals(EmojiBarMode.OFF, none.emojiBarMode)
        assertFalse(none.symbolRowEnabled)
        assertFalse(none.layoutBehavior.arrowRow)
        // The emoji button on the strip is not the row, and stays.
        val button = KeyboardSettings(emojiBarMode = EmojiBarMode.BUTTON)
        assertEquals(EmojiBarMode.BUTTON, button.withoutRoomRows(setOf(RoomRow.EMOJI)).emojiBarMode)
    }

    @Test
    fun `the rows are the ones on, in order, at their drawn heights`() {
        val density = Density(1f)
        assertEquals(emptyList<RoomRowHeight>(), roomRows(KeyboardUiState(settings = KeyboardSettings()), density))
        val settings = KeyboardSettings(
            emojiBarMode = EmojiBarMode.ALWAYS,
            symbolRowEnabled = true,
            layoutBehavior = LayoutBehaviorSettings(arrowRow = true),
        )
        val arrowPx = with(density) { (arrowRowHeightDp(settings).dp + keyGapV(settings) * 2).roundToPx() }
        assertEquals(
            listOf(
                RoomRowHeight(RoomRow.EMOJI, 40),
                RoomRowHeight(RoomRow.SYMBOL, with(density) { symbolRowHeight(settings.rows).roundToPx() }),
                RoomRowHeight(RoomRow.ARROW, arrowPx),
            ),
            roomRows(KeyboardUiState(settings = settings), density),
        )
        // A secondary layout is drawn as its author built it, with no arrow row.
        assertEquals(
            listOf(RoomRow.EMOJI, RoomRow.SYMBOL),
            roomRows(KeyboardUiState(settings = settings, layoutMode = LayoutMode.SECONDARY), density).map { it.row },
        )
    }
}
