package com.wasimaster.wmkeyboard.ime.ui

import com.wasimaster.wmkeyboard.core.layout.FlickDirection
import com.wasimaster.wmkeyboard.core.layout.Key
import com.wasimaster.wmkeyboard.core.layout.KeyAction
import com.wasimaster.wmkeyboard.core.layout.KeyAlternate
import com.wasimaster.wmkeyboard.core.settings.GlidePauseLetters
import com.wasimaster.wmkeyboard.ime.ui.FirstLetterChoice.End
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Holding a stroke's first key to pick its letter (#1519): when the hold is
 * the key's and when it is the letters', and where the finger goes from there.
 */
class GlideFirstLetterTest {

    private val flicked = Key(
        "s",
        flick = mapOf(FlickDirection.UP to "š", FlickDirection.RIGHT to "ß"),
        flickShift = mapOf(FlickDirection.UP to "Ś"),
    )
    private val accented = Key("s", longPress = listOf("š", "ß"))

    private fun FirstLetterHold.landOn(key: Key?, source: GlidePauseLetters = GlidePauseLetters.FLICKS) =
        land(FINGER, 100f, 100f, 1_000L, key, source, HOLD_MS)

    private fun held(key: Key? = flicked, source: GlidePauseLetters = GlidePauseLetters.FLICKS) =
        FirstLetterHold().apply {
            on = true
            landOn(key, source)
        }

    // ---- whose hold it is ----

    @Test
    fun `with the setting off no hold is ever taken`() {
        val hold = FirstLetterHold()
        hold.landOn(flicked)
        assertFalse(hold.waiting)
        assertFalse(hold.takes(FINGER))
        assertFalse(hold.due(10_000L))
        assertFalse(hold.dueOn(null, 30f, 10_000L))
        assertFalse(hold.went)
    }

    @Test
    fun `only a key with letters to offer is waited on`() {
        assertTrue(held(flicked).waiting)
        assertTrue(held(accented, GlidePauseLetters.ALTERNATES).waiting)
        // Nothing of the kind asked for, no letter, and no key at all.
        assertFalse(held(accented).waiting)
        assertFalse(held(flicked, GlidePauseLetters.ALTERNATES).waiting)
        assertFalse(held(Key(".", flick = mapOf(FlickDirection.UP to "é"))).waiting)
        assertFalse(held(null).waiting)
    }

    @Test
    fun `a hold that repeats the key or runs an action is left to it`() {
        assertFalse(flicked.copy(repeatOnHold = true).holdIsFree())
        assertFalse(accented.copy(repeatOnHold = true).holdIsFree())
        val cuts = accented.copy(holdAction = KeyAlternate(KeyAction.Delete))
        assertFalse(cuts.holdIsFree())
        assertFalse(held(cuts, GlidePauseLetters.ALTERNATES).waiting)
        // A flick key never runs one, so its hold is free.
        assertTrue(flicked.copy(holdAction = KeyAlternate(KeyAction.Delete)).holdIsFree())
        assertTrue(accented.holdIsFree())
    }

    @Test
    fun `a still finger is due when the key's own long press is`() {
        val hold = held()
        hold.follow(110f, 95f, alone = true, radiusPx = 30f)
        assertFalse(hold.dueOn(null, 30f, 1_000L + HOLD_MS - 1))
        assertTrue(hold.waiting)
        assertTrue(hold.takes(FINGER))
        assertTrue(hold.dueOn(null, 30f, 1_000L + HOLD_MS))
        // Once, and the key's long press stays quiet for that finger alone.
        assertFalse(hold.waiting)
        assertFalse(hold.due(10_000L))
        assertTrue(hold.takes(FINGER))
        assertFalse(hold.takes(FINGER + 1))
        // The letters go up where the finger is, not where it landed.
        assertEquals(110f, hold.x)
        assertEquals(95f, hold.y)
    }

    @Test
    fun `moving off, a second finger or a lift gives the hold back`() {
        val moved = held()
        // From where it landed, so a slow drift adds up.
        moved.follow(120f, 100f, alone = true, radiusPx = 30f)
        assertTrue(moved.waiting)
        moved.follow(140f, 100f, alone = true, radiusPx = 30f)
        val joined = held()
        joined.follow(100f, 100f, alone = false, radiusPx = 30f)
        for (hold in listOf(moved, joined)) {
            assertFalse(hold.waiting)
            assertFalse(hold.takes(FINGER))
            assertFalse(hold.due(10_000L))
        }
    }

    @Test
    fun `a hold that came due is not given back`() {
        val hold = held()
        assertTrue(hold.due(1_000L + HOLD_MS))
        hold.letGo()
        assertTrue(hold.takes(FINGER))
    }

    @Test
    fun `the next touch keeps nothing of the last one's`() {
        val hold = held()
        hold.due(1_000L + HOLD_MS)
        hold.went = true
        hold.letter = pauseLettersOf(flicked, GlidePauseLetters.FLICKS).first()
        hold.landOn(Key("x"))
        assertFalse(hold.went)
        assertNull(hold.letter)
        assertFalse(hold.takes(FINGER))
    }

    // ---- the letter alone ----

    @Test
    fun `a flick letter is typed as its arm, shifted form and all`() {
        val arm = held().armOf(above)
        assertEquals("š", arm?.output)
        assertEquals("Ś", arm?.shiftLabel)
    }

    @Test
    fun `a popup letter has no arm`() {
        val hold = held(accented, GlidePauseLetters.ALTERNATES)
        val letter = pauseLettersOf(accented, GlidePauseLetters.ALTERNATES).first()
        assertNull(hold.armOf(letter))
    }

    // ---- where the finger goes: š above the held key, ß to its right ----

    private val letters = pauseLettersOf(flicked, GlidePauseLetters.FLICKS)
    private val above = letters.first { it.text == "š" }

    /** Held at 500, [y], on cells 100 each way. */
    private fun choice(y: Float = 250f) = FirstLetterChoice(letters, 500f, y, 100f, 100f)

    @Test
    fun `nothing is decided on the held key`() {
        val choice = choice()
        assertFalse(choice.move(510f, 240f, 0L))
        assertNull(choice.end)
        assertNull(choice.letter)
        choice.lift(510f, 240f)
        assertEquals(End.TYPES, choice.end)
        assertNull("the key's own letter, not its first extra one", choice.letter)
    }

    @Test
    fun `a letter landed on and lifted from is typed alone`() {
        val choice = choice()
        assertTrue(choice.move(500f, 160f, 0L))
        assertNull(choice.end)
        // Drifting about on it, and a little way off it, is still on it.
        assertFalse(choice.move(530f, 140f, 10L))
        assertFalse(choice.move(574f, 150f, 20L))
        assertNull(choice.end)
        choice.lift(574f, 150f)
        assertEquals(End.TYPES, choice.end)
        assertSame(above, choice.letter)
    }

    @Test
    fun `a letter first reached on the lift is picked too`() {
        val choice = choice()
        choice.lift(500f, 160f)
        assertEquals(End.TYPES, choice.end)
        assertSame(above, choice.letter)
    }

    @Test
    fun `back on the held key the letter is still picked`() {
        val choice = choice()
        choice.move(500f, 150f, 0L)
        assertFalse(choice.move(500f, 250f, 10L))
        assertNull(choice.end)
        choice.lift(500f, 250f)
        assertEquals(End.TYPES, choice.end)
        assertSame(above, choice.letter)
    }

    @Test
    fun `going on across another letter keeps the first and starts a glide inside the pad`() {
        val choice = choice()
        choice.move(500f, 150f, 0L)
        choice.move(500f, 250f, 10L)
        assertNull(choice.end)
        assertFalse("ß was picked on the way", choice.move(600f, 250f, 20L))
        assertEquals(End.GLIDES, choice.end)
        assertSame(above, choice.letter)
        // From the last point on the letter.
        assertEquals(listOf(0L, 10L, 20L), choice.walk.map { it.t })
    }

    @Test
    fun `the walk starts over while the finger is on its letter`() {
        val choice = choice()
        choice.move(500f, 170f, 0L)
        choice.move(490f, 150f, 400L)
        choice.move(700f, 150f, 420L)
        assertEquals(End.GLIDES, choice.end)
        assertEquals(listOf(400L, 420L), choice.walk.map { it.t })
    }

    @Test
    fun `leaving with no letter is a glide off the held key`() {
        val choice = choice()
        assertFalse(choice.move(460f, 250f, 0L))
        // The empty cell on the left is still choosing.
        assertFalse(choice.move(400f, 250f, 10L))
        assertNull(choice.end)
        assertFalse(choice.move(340f, 250f, 20L))
        assertEquals(End.GLIDES, choice.end)
        assertNull(choice.letter)
        assertEquals(listOf(10L, 20L), choice.walk.map { it.t })
    }

    @Test
    fun `the stroke starts where the finger was held, just before it left`() {
        val choice = choice()
        choice.move(500f, 150f, 5_000L)
        choice.move(700f, 150f, 5_020L)
        val start = choice.start()
        // With one point of the walk, enough samples for the lift to send.
        assertEquals(COMMIT_MIN_POINTS, start.size + 1)
        assertTrue(start.all { it.x == 500f && it.y == 250f })
        assertTrue((start + choice.walk).zipWithNext().all { (a, b) -> a.t < b.t })
        assertTrue("the hold counts as drawing", choice.walk.first().t - start[0].t < 50L)
    }

    @Test
    fun `on the top row the letters over the edge are picked and typed`() {
        val choice = choice(y = 50f)
        assertTrue(choice.move(500f, -50f, 0L))
        choice.lift(500f, -60f)
        assertEquals(End.TYPES, choice.end)
        assertSame(above, choice.letter)
    }

    @Test
    fun `off the top nothing starts, and a lift there types nothing`() {
        val picked = choice(y = 50f)
        picked.move(500f, -50f, 0L)
        picked.move(500f, -200f, 10L)
        val unpicked = choice(y = 50f)
        unpicked.move(600f, -200f, 10L)
        for (choice in listOf(picked, unpicked)) {
            assertNull(choice.end)
            choice.lift(600f, -200f)
            assertEquals(End.NOTHING, choice.end)
        }
        // Lower down the letters are over the keys, and so is the edge.
        val lower = choice()
        lower.move(500f, -1f, 0L)
        assertNull(lower.end)
        lower.lift(500f, -1f)
        assertEquals(End.NOTHING, lower.end)
    }

    @Test
    fun `coming back down from off the top carries on`() {
        val choice = choice(y = 50f)
        choice.move(500f, -50f, 0L)
        choice.move(700f, -20f, 10L)
        assertNull(choice.end)
        choice.move(700f, 50f, 20L)
        assertEquals(End.GLIDES, choice.end)
        assertSame(above, choice.letter)
    }

    @Test
    fun `a cancelled touch types nothing, picked or not`() {
        val choice = choice()
        choice.move(500f, 150f, 0L)
        choice.cancel()
        assertEquals(End.NOTHING, choice.end)
    }

    private companion object {
        const val FINGER = 7L
        const val HOLD_MS = 300L
    }
}
