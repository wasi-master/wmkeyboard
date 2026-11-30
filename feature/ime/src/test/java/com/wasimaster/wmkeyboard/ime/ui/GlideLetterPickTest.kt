package com.wasimaster.wmkeyboard.ime.ui

import com.wasimaster.wmkeyboard.core.gesture.GesturePoint
import com.wasimaster.wmkeyboard.core.layout.FlickDirection
import com.wasimaster.wmkeyboard.core.layout.Key
import com.wasimaster.wmkeyboard.core.settings.GlidePauseLetters
import com.wasimaster.wmkeyboard.ime.GlidePins
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The screen's half of picking letters mid-glide (#1519): which letters a
 * pause offers, which one the finger is on, and the walk out to a pick cut
 * from the stroke the decoder reads.
 */
class GlideLetterPickTest {

    @Test
    fun `flick letters are offered where they point, letters only`() {
        val key = Key(
            "u",
            flick = mapOf(
                FlickDirection.UP_RIGHT to "ü",
                FlickDirection.DOWN to "€",
                FlickDirection.LEFT to "U",
                FlickDirection.DOWN_RIGHT to "7",
            ),
        )
        val letters = pauseLettersOf(key, GlidePauseLetters.FLICKS)
        assertEquals(listOf(PauseLetter("ü", 'ü'.code, FlickDirection.UP_RIGHT)), letters)
    }

    @Test
    fun `long-press letters fill the cells above the finger first`() {
        val key = Key("a", longPress = listOf("à", "@", "á", "ä", "a"))
        val letters = pauseLettersOf(key, GlidePauseLetters.ALTERNATES)
        assertEquals(listOf("à", "á", "ä"), letters.map { it.text })
        assertEquals(
            listOf(FlickDirection.UP, FlickDirection.UP_LEFT, FlickDirection.UP_RIGHT),
            letters.map { it.direction },
        )
    }

    @Test
    fun `a key that types no letter offers nothing`() {
        val comma = Key(",", flick = mapOf(FlickDirection.UP to "é"))
        assertTrue(pauseLettersOf(comma, GlidePauseLetters.FLICKS).isEmpty())
        assertTrue(pauseLettersOf(Key("u"), GlidePauseLetters.FLICKS).isEmpty())
        assertTrue(pauseLettersOf(null, GlidePauseLetters.ALTERNATES).isEmpty())
    }

    @Test
    fun `the cell under the finger picks its letter`() {
        val laid = listOf(FlickDirection.UP_RIGHT, FlickDirection.DOWN)
        assertEquals(PAD_CHOOSING, pauseLetterAt(laid, 0f, 0f, 100f, 100f))
        assertEquals(0, pauseLetterAt(laid, 90f, -95f, 100f, 100f))
        assertEquals(1, pauseLetterAt(laid, 0f, 100f, 100f, 100f))
        // An empty cell is still choosing; past the pad's edge is leaving it.
        assertEquals(PAD_CHOOSING, pauseLetterAt(laid, -100f, 0f, 100f, 100f))
        assertEquals(PAD_LEFT, pauseLetterAt(laid, 160f, 0f, 100f, 100f))
        assertEquals(PAD_LEFT, pauseLetterAt(laid, 0f, -151f, 100f, 100f))
    }

    // Along to the key at (100, 0), a pause there, the pick up at (100, -90),
    // a straight walk on to (300, -90) and a turn down: the next letters.
    private val stroke = listOf(
        GesturePoint(0f, 0f, 0),
        GesturePoint(50f, 0f, 100),
        GesturePoint(100f, 0f, 200),
        GesturePoint(100f, 0f, 700),
        GesturePoint(100f, -90f, 2_000),
        GesturePoint(150f, -90f, 2_050),
        GesturePoint(200f, -90f, 2_100),
        GesturePoint(250f, -90f, 2_150),
        GesturePoint(300f, -90f, 2_200),
        GesturePoint(300f, 0f, 2_250),
        GesturePoint(300f, 50f, 2_300),
    )
    private val pick = GesturePoint(100f, -90f)

    @Test
    fun `the walk out to a letter is cut up to its first bend`() {
        val (out, _) = cutPickExits(stroke, intArrayOf(4), listOf(pick), emptyList(), 35f)
        assertEquals(7, out.size)
        // The pause stays, and so does the turn toward the next letter.
        assertEquals(stroke[3], out[3])
        assertEquals(300f, out[4].x)
        assertEquals(-90f, out[4].y)
        // The time spent choosing is gone.
        assertTrue(out[4].t < stroke[8].t)
        assertTrue(out[4].t > out[3].t)
    }

    @Test
    fun `a shift crossing inside a cut lands where the cut ends`() {
        val (_, cuts) = cutPickExits(stroke, intArrayOf(4), listOf(pick), listOf(2, 6, 9), 35f)
        assertEquals(listOf(2, 4, 5), cuts)
    }

    @Test
    fun `a pick with nothing drawn after it cuts nothing`() {
        val drawn = stroke.take(4)
        val (out, _) = cutPickExits(drawn, intArrayOf(4), listOf(pick), emptyList(), 35f)
        assertEquals(drawn, out)
    }

    private val held = Key("s", flick = mapOf(FlickDirection.UP to "š", FlickDirection.RIGHT to "ß"))

    private fun padOver(key: Key, starts: Boolean) = GlideLetterPadState().apply {
        offersAt(1L, GlidePauseLetters.FLICKS) { key }
        open(500f, 250f, 100f, 100f, starts)
    }

    @Test
    fun `a stroke begun with a letter keeps its start and drops the walk off it`() {
        val pad = padOver(held, starts = true)
        val choice = FirstLetterChoice(pad.letters, pad.anchorX, pad.anchorY, pad.cellW, pad.cellH)
        // Onto š, then straight on and lifted: the least there can be of one.
        choice.move(500f, 160f, 4_000L)
        choice.move(600f, 160f, 4_020L)
        val seg = ArrayList(choice.start())
        val from = choice.walk.first()
        val picks = GlideLetterPicks()
        val letter = choice.letter ?: error("fixture: nothing was picked")
        val keys = picks.pick(seg, letter, pad, from.x, from.y, emptyList(), leads = true)
        seg.addAll(choice.walk)
        seg.add(GesturePoint(700f, 160f, 4_040L))
        seg.add(GesturePoint(800f, 160f, 4_060L))

        val (out, _) = picks.cut(seg, emptyList(), 100f)
        // The lift counts what is left after the cut, and drops anything shorter.
        assertEquals(COMMIT_MIN_POINTS, out.size)
        assertEquals(choice.start(), out.dropLast(1))
        assertEquals(800f, out.last().x)
        // The cut stroke is still known to begin with it.
        assertEquals('š'.code, GlidePins.lead(keys, out))
    }

    @Test
    fun `a picked letter's tile is the only one left up`() {
        val pad = padOver(held, starts = true)
        assertEquals(2, pad.letters.size)
        assertTrue(pad.starts)
        pad.keepOnly(pad.letters[1])
        assertTrue(pad.isOpen)
        assertEquals(listOf("ß"), pad.letters.map { it.text })
        pad.close()
        assertFalse(pad.isOpen)
        // A pause's own pad has the stroke's start to go by.
        assertFalse(padOver(held, starts = false).starts)
    }
}
