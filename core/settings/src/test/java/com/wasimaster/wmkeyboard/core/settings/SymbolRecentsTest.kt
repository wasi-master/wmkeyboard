package com.wasimaster.wmkeyboard.core.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class SymbolRecentsTest {

    @Test fun theNewestPickGoesFirstAndEachSymbolOnce() {
        assertEquals(listOf("c", "b", "a"), withSymbolRecents(listOf("c"), listOf("b", "c", "a")))
        assertEquals(listOf("b", "x", "a"), withSymbolRecents(listOf("b", "x"), listOf("a", "b")))
    }

    @Test fun nothingPickedChangesNothing() {
        val stored = listOf("a", "b")
        assertSame(stored, withSymbolRecents(emptyList(), stored))
    }

    @Test fun theOldestDropOut() {
        val stored = (1..SYMBOL_RECENTS_MAX).map { "s$it" }
        val now = withSymbolRecents(listOf("new"), stored)
        assertEquals(SYMBOL_RECENTS_MAX, now.size)
        assertEquals("new", now.first())
        assertEquals("s${SYMBOL_RECENTS_MAX - 1}", now.last())
    }

    @Test fun picksShownBeforeTheWriteAreWhatTheWriteLeaves() {
        // One tap at a time, as the keyboard gathers them.
        val picks = listOf("a", "b", "a", "c").fold(emptyList<String>()) { now, pick -> withSymbolRecents(listOf(pick), now) }
        assertEquals(listOf("c", "a", "b"), picks)
        val stored = listOf("b", "z")
        val shown = withSymbolRecents(picks, stored)
        assertEquals(listOf("c", "a", "b", "z"), shown)
        // Written, and shown for a moment more with the picks still in front.
        assertEquals(shown, withSymbolRecents(picks, shown))
    }
}
