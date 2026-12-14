package com.wasimaster.wmkeyboard.core.layout

import com.wasimaster.wmkeyboard.core.settings.TextEditAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Editing a popup as the keyboard draws it (issue #1612): what lands on the
 * key, and when the key takes over what the keyboard added.
 */
class HoldEditsTest {

    private val copy = KeyAlternate(KeyAction.Edit(TextEditAction.COPY))
    private val cut = KeyAlternate(KeyAction.Edit(TextEditAction.CUT))

    private fun Key.order(): List<String> = alternateEntries().map {
        when (it) {
            is AlternateEntry.Character -> it.text
            is AlternateEntry.Action -> (it.alternate.action as KeyAction.Edit).op.name
        }
    }

    @Test
    fun `a key opens its Shift popup only while Shift is on`() {
        val e = Key("े", shiftLabel = "ए", longPress = listOf("ॅ"), shiftLongPress = listOf("ऍ", "ऎ"))
        assertSame(e, e.underShift(false))
        assertEquals(listOf("ऍ", "ऎ"), e.underShift(true).order())
        assertEquals(listOf("ॅ", "ऍ", "ऎ"), e.holdTexts())
        val plain = Key("a", longPress = listOf("à"))
        assertSame(plain, plain.underShift(true))
        val only = Key("a", shiftLongPress = listOf("Æ"))
        assertTrue(only.opensAlternatesPopup())
        assertEquals(listOf("Æ"), only.underShift(false).order())
    }

    @Test
    fun `an edit to the Shift popup leaves the other one alone`() {
        val e = Key("े", longPress = listOf("ॅ"), shiftLongPress = listOf("ऍ", "ऎ"))
        val shown = e.underShift(true)
        val edited = e.withShiftHold { it.withHoldMoved(shown, from = 1, to = 0) }
        assertEquals(listOf("ॅ"), edited.longPress)
        assertEquals(listOf("ऎ", "ऍ"), edited.shiftLongPress)
        val added = e.withShiftHold { it.withHoldText("ऐ") }
        assertEquals(listOf("ॅ"), added.longPress)
        assertEquals(listOf("ऍ", "ऎ", "ऐ"), added.shiftLongPress)
    }

    private val own = Key("a", longPress = listOf("@", "à", "á"))

    /** [own] as the keyboard draws it: an accent and a shortcut added after its entries. */
    private val shown = own.copy(longPress = own.longPress + "ā", actionAlternates = listOf(copy))

    @Test
    fun `what the keyboard added is told from what the key lists`() {
        assertEquals(listOf(false, false, false, true, true), own.holdAdditions(shown))
        assertEquals(listOf(false, false, false), own.holdAdditions(own))
        // The board names a mode key by its mode; it is still the same entry.
        val named = Key("a", actionAlternates = listOf(copy.copy(label = "Copy")))
        assertEquals(listOf(false), Key("a", actionAlternates = listOf(copy)).holdAdditions(named))
    }

    @Test
    fun `moving its own entries leaves the keyboard's where they are`() {
        val moved = own.withHoldMoved(shown, from = 2, to = 0)
        assertEquals(listOf("á", "@", "à"), moved.order())
        assertFalse(moved.holdAsLaidOut)
    }

    @Test
    fun `an entry the keyboard added, put first, makes the popup the key's own`() {
        val moved = own.withHoldMoved(shown, from = 3, to = 0)
        assertEquals(listOf("ā", "@", "à", "á", "COPY"), moved.order())
        assertTrue(moved.holdAsLaidOut)
    }

    @Test
    fun `an entry the keyboard put in front is taken over when one goes ahead of it`() {
        val lifted = own.copy(longPress = listOf("?") + own.longPress)
        val moved = own.withHoldMoved(lifted, from = 1, to = 0)
        assertEquals(listOf("@", "?", "à", "á"), moved.order())
        assertTrue(moved.holdAsLaidOut)
    }

    @Test
    fun `an entry the keyboard is leaving out keeps its place`() {
        val digit = Key("e", longPress = listOf("3", "è", "é"))
        // The number row is on, so the digit is not in the popup.
        val board = digit.copy(longPress = listOf("è", "é"))
        assertEquals(listOf("3", "é", "è"), digit.withHoldMoved(board, from = 1, to = 0).order())
        assertEquals(listOf("3", "é"), digit.withoutHoldEntry(board, 0).order())
    }

    @Test
    fun `removing its own entry removes only that`() {
        val without = own.withoutHoldEntry(shown, 1)
        assertEquals(listOf("@", "á"), without.order())
        assertFalse(without.holdAsLaidOut)
    }

    @Test
    fun `removing one the keyboard added keeps the rest as they are`() {
        val noShortcut = own.withoutHoldEntry(shown, 4)
        assertEquals(listOf("@", "à", "á", "ā"), noShortcut.order())
        assertTrue(noShortcut.holdAsLaidOut)
        // From then on the board draws the key as stored, and edits are to that.
        val next = noShortcut.withoutHoldEntry(noShortcut, 3)
        assertEquals(listOf("@", "à", "á"), next.order())
        assertTrue(next.holdAsLaidOut)
    }

    @Test
    fun `actions move as one block`() {
        val key = Key("c", longPress = listOf("ç", "ć", "č"), actionAlternates = listOf(copy, cut))
        // Cut to the front takes Copy with it.
        assertEquals(listOf("CUT", "COPY", "ç", "ć", "č"), key.withHoldMoved(key, from = 4, to = 0).order())
        assertEquals(0, key.withHoldMoved(key, from = 4, to = 0).actionAlternatesAt)
        // Copy to after the first character.
        assertEquals(listOf("ç", "COPY", "CUT", "ć", "č"), key.withHoldMoved(key, from = 3, to = 1).order())
        // A character dropped between them goes past them, either way round.
        assertEquals(listOf("ç", "ć", "COPY", "CUT", "č"), key.withHoldMoved(key, from = 2, to = 3).order())
        val first = key.copy(actionAlternatesAt = 0)
        assertEquals(listOf("ç", "COPY", "CUT", "ć", "č"), first.withHoldMoved(first, from = 2, to = 1).order())
        // Swapping the two actions is an order of their own.
        assertEquals(listOf("ç", "ć", "č", "CUT", "COPY"), key.withHoldMoved(key, from = 4, to = 3).order())
    }

    @Test
    fun `a place for the keyboard's actions outlives an edit to the characters`() {
        val key = own.copy(actionAlternatesAt = 1)
        assertEquals(1, key.withHoldMoved(key, from = 2, to = 0).actionAlternatesAt)
    }

    @Test
    fun `an order that does not fit changes nothing`() {
        assertSame(own, own.withHoldOrder(shown, listOf(0, 1)))
        assertSame(own, own.withHoldOrder(shown, listOf(0, 0, 1, 2, 3)))
        assertSame(own, own.withHoldMoved(shown, from = 0, to = 9))
        assertSame(own, own.withoutHoldEntry(shown, 9))
    }

    @Test
    fun `labels stay with their texts, and come along with an added one`() {
        val labelled = own.withTextLabel("à", "grave")
        assertEquals("grave", labelled.withHoldMoved(labelled, from = 2, to = 0).labelOf("à"))
        val board = own.copy(longPress = own.longPress + "Á").withTextLabel("Á", "capital")
        assertEquals("capital", own.withHoldMoved(board, from = 3, to = 0).labelOf("Á"))
    }

    @Test
    fun `an entry can be added once, with a label`() {
        val added = own.withHoldText("⁦", "LRI")
        assertEquals(listOf("@", "à", "á", "⁦"), added.longPress)
        assertEquals("LRI", added.labelOf("⁦"))
        assertSame(own, own.withHoldText("@"))
        assertSame(own, own.withHoldText(""))
    }

    @Test
    fun `an entry's text and label can be changed`() {
        val changed = own.withHoldTextChanged(shown, "à", "â", "hat")
        assertEquals(listOf("@", "â", "á"), changed.longPress)
        assertEquals("hat", changed.labelOf("â"))
        assertFalse(changed.holdAsLaidOut)
        // Typing something else leaves no label behind for the old text.
        val again = changed.withHoldTextChanged(changed, "â", "ä", null)
        assertNull(again.labelOf("â"))
        // One the keyboard added is written down with the rest.
        val taken = own.withHoldTextChanged(shown, "ā", "ā", "long a")
        assertEquals(listOf("@", "à", "á", "ā", "COPY"), taken.order())
        assertEquals("long a", taken.labelOf("ā"))
        assertTrue(taken.holdAsLaidOut)
        // A letter typed before the popup on screen caught up with the last.
        val typed = changed.withHoldTextChanged(shown, "â", "âb", null)
        assertEquals(listOf("@", "âb", "á"), typed.longPress)
        assertFalse(typed.holdAsLaidOut)
        // Not into a second copy of another entry, not empty, not one that is not there.
        assertSame(own, own.withHoldTextChanged(shown, "à", "@", null))
        assertSame(own, own.withHoldTextChanged(shown, "ā", "@", null))
        assertSame(own, own.withHoldTextChanged(shown, "à", "", null))
        assertSame(own, own.withHoldTextChanged(shown, "x", "y", null))
    }

    @Test
    fun `alternates are apart by spaces, tabs and line breaks`() {
        assertEquals(listOf("پ", "ڀ", "ٽ"), alternatesFromText("پ ڀ\nٽ\r\n"))
        assertEquals(listOf(".com", "https://"), alternatesFromText("  .com\t https://"))
        assertEquals(emptyList<String>(), alternatesFromText(" \n"))
        // A no-break space and a joiner are characters, not gaps.
        assertEquals(listOf(" ", "‍"), alternatesFromText("  ‍"))
    }

    @Test
    fun `right-to-left alternates go one to a line`() {
        assertEquals("پ\nڀ", alternatesText(listOf("پ", "ڀ")))
        assertEquals("à @", alternatesText(listOf("à", "@")))
        assertEquals("à\nא", alternatesText(listOf("à", "א")))
    }

    @Test
    fun `an entry with a space in it is read back whole`() {
        val current = listOf("good morning", "a", " ", "good")
        val text = alternatesText(current)
        assertEquals("good morning a good", text)
        assertEquals(current, alternatesFromText(text, current))
        assertEquals(listOf("b", "good morning", " ", "a"), alternatesFromText("b good morning a", current))
        // Taken out of the text, it is gone.
        assertEquals(listOf("a", " "), alternatesFromText("a", listOf("good morning", "a", " ")))
    }

    @Test
    fun `a key that keeps its popup does not stop the others borrowing a symbol`() {
        val grid = KeyboardLayout(
            name = "test",
            rows = listOf(listOf("q", "w", "e", "r", "t", "y").map { Key(it) }, listOf(Key("a"))),
        )
        assertEquals(listOf("@"), grid.withQwertyHolds().rows[1][0].longPress)
        val kept = Key("q", longPress = listOf("1"), holdAsLaidOut = true)
        val edited = grid.copy(rows = listOf(listOf(kept) + grid.rows[0].drop(1), grid.rows[1]))
        val drawn = edited.withQwertyHolds(keep = setOf(kept))
        assertEquals(kept, drawn.rows[0][0])
        assertEquals(listOf("@"), drawn.rows[1][0].longPress)
    }
}
