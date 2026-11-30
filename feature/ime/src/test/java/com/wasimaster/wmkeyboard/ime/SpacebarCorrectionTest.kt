package com.wasimaster.wmkeyboard.ime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** When a change is certain enough for the spacebar, and which one it is ([spaceOutput]). */
class SpacebarCorrectionTest {

    private fun word(
        board: SpaceBoard = SpaceBoard.PLAIN,
        fieldWord: String = "teh",
        correction: String? = null,
        apostrophe: String? = null,
        stripHead: String? = null,
        knownPlain: Boolean = true,
        slip: Boolean = false,
        mayBeDeclined: Boolean = false,
    ) = SpaceDecision(board, fieldWord, correction, apostrophe, stripHead, knownPlain, slip, mayBeDeclined)

    @Test
    fun `a word nothing changes shows nothing`() {
        assertNull(spaceOutput(word()))
    }

    @Test
    fun `a fix is what goes in`() {
        assertEquals("the", spaceOutput(word(correction = "the")))
        // Split words, accents and capitals are all fixes by the time they get here.
        assertEquals("the same", spaceOutput(word(fieldWord = "thesame", correction = "the same")))
        assertEquals("café", spaceOutput(word(fieldWord = "cafe", correction = "café")))
        assertEquals("Paris", spaceOutput(word(fieldWord = "paris", correction = "Paris")))
    }

    @Test
    fun `a missing apostrophe goes in ahead of a fix`() {
        assertEquals("don't", spaceOutput(word(fieldWord = "dont", correction = "font", apostrophe = "don't")))
    }

    @Test
    fun `the strip's word goes in only where there is no fix`() {
        assertEquals("tomorrow", spaceOutput(word(fieldWord = "tomorr", stripHead = "tomorrow")))
        assertEquals("the", spaceOutput(word(correction = "the", stripHead = "tech")))
    }

    @Test
    fun `a word the commit would look up in the field shows nothing`() {
        assertNull(spaceOutput(word(correction = "the", knownPlain = false)))
        assertNull(spaceOutput(word(fieldWord = "dont", apostrophe = "don't", knownPlain = false)))
        assertNull(spaceOutput(word(stripHead = "tech", knownPlain = false)))
    }

    @Test
    fun `a fix turned down before may not be made, but an apostrophe is`() {
        assertNull(spaceOutput(word(correction = "the", mayBeDeclined = true)))
        assertNull(spaceOutput(word(stripHead = "tech", mayBeDeclined = true)))
        assertEquals("don't", spaceOutput(word(fieldWord = "dont", apostrophe = "don't", mayBeDeclined = true)))
    }

    @Test
    fun `vietnamese is compared with the word the keys spell`() {
        // test spells tét, and a taught fix may spell the keys again.
        val taught = word(SpaceBoard.VIETNAMESE, fieldWord = "tét", correction = "test", knownPlain = false)
        assertEquals("test", spaceOutput(taught))
        assertNull(spaceOutput(taught.copy(correction = "tét")))
    }

    @Test
    fun `only a vietnamese slip has the field read for it`() {
        val slip = word(SpaceBoard.VIETNAMESE, fieldWord = "ngiêng", correction = "nghiêng", slip = true)
        assertEquals("nghiêng", spaceOutput(slip))
        assertNull(spaceOutput(slip.copy(knownPlain = false)))
    }

    @Test
    fun `a phonetic board asks the field nothing`() {
        val fixed = word(SpaceBoard.PHONETIC, fieldWord = "আমর", correction = "আমার", knownPlain = false)
        assertEquals("আমার", spaceOutput(fixed))
        assertNull(spaceOutput(fixed.copy(mayBeDeclined = true)))
        assertNull(spaceOutput(fixed.copy(correction = "আমর")))
    }

    @Test
    fun `an apostrophe and the strip's word belong to plain boards only`() {
        for (board in listOf(SpaceBoard.VIETNAMESE, SpaceBoard.PHONETIC)) {
            assertNull(spaceOutput(word(board, apostrophe = "don't", stripHead = "tech")))
        }
    }

    @Test
    fun `other boards show nothing`() {
        val everything = word(SpaceBoard.OTHER, correction = "the", apostrophe = "don't", stripHead = "tech")
        assertNull(spaceOutput(everything))
    }
}
