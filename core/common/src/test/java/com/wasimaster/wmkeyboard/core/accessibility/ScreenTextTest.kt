package com.wasimaster.wmkeyboard.core.accessibility

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which pieces of a screen's text Translate the screen draws over (#1592). */
class ScreenTextTest {

    private fun box(left: Int, top: Int, width: Int, height: Int) = ScreenBox(left, top, left + width, top + height)

    private fun texts(nodes: List<ScreenNode>) = ScreenText.pieces(nodes).map { it.text }

    @Test
    fun `boxes cut, join and overlap`() {
        val a = box(0, 0, 100, 100)
        assertEquals(box(50, 50, 50, 50), a.within(box(50, 50, 100, 100)))
        assertEquals(0L, a.within(box(200, 0, 10, 10)).area)
        assertEquals(0L, a.within(box(100, 0, 10, 10)).area)
        assertEquals(ScreenBox(0, 0, 210, 100), a.with(box(200, 0, 10, 10)))
        assertEquals(1f, a.overlap(box(10, 10, 10, 10)), 0f)
        assertEquals(0f, a.overlap(box(0, 100, 100, 100)), 0f)
        assertEquals(0f, a.overlap(box(0, 0, 0, 50)), 0f)
    }

    @Test
    fun `only words are worth translating`() {
        assertTrue(ScreenText.translatable("Settings"))
        assertTrue(ScreenText.translatable("漢"))
        assertTrue(ScreenText.translatable("Write to me@example.com"))
        assertFalse(ScreenText.translatable(""))
        assertFalse(ScreenText.translatable("12:45"))
        assertFalse(ScreenText.translatable("A"))
        assertFalse(ScreenText.translatable("https://example.com/page"))
        assertFalse(ScreenText.translatable("me@example.com"))
        assertFalse(ScreenText.translatable("@someone"))
    }

    @Test
    fun `cleaning drops picture placeholders and the space round the text`() {
        assertEquals("Hello", ScreenText.clean(" ￼ Hello\n"))
    }

    @Test
    fun `a row's text that its label repeats is kept once, where the label is`() {
        val label = box(20, 10, 100, 30)
        val pieces = ScreenText.pieces(
            listOf(
                ScreenNode("Inbox", box(0, 0, 400, 50), parent = 0, owner = -1),
                ScreenNode("Inbox", label, parent = 1, owner = 0),
            ),
        )
        assertEquals(listOf(ScreenPiece("Inbox", label)), pieces)
    }

    @Test
    fun `a row that says all its labels say gives way to them`() {
        assertEquals(
            listOf("Anna", "See you tomorrow"),
            texts(
                listOf(
                    ScreenNode("Anna\n See you  tomorrow", box(0, 0, 400, 80), parent = 0, owner = -1),
                    ScreenNode("Anna", box(0, 0, 100, 30), parent = 1, owner = 0),
                    ScreenNode("See you tomorrow", box(0, 40, 300, 30), parent = 1, owner = 0),
                ),
            ),
        )
    }

    @Test
    fun `a link inside a paragraph gives way to the paragraph`() {
        assertEquals(
            listOf("Read the terms of use before you go on"),
            texts(
                listOf(
                    ScreenNode("Read the terms of use before you go on", box(0, 0, 400, 60), parent = 0, owner = -1),
                    ScreenNode("terms of use", box(60, 0, 120, 30), parent = 1, owner = 0),
                ),
            ),
        )
    }

    @Test
    fun `repeats are told through more than one layer, and what is not one stays`() {
        assertEquals(
            listOf("Music", "New today"),
            texts(
                listOf(
                    ScreenNode("Music", box(0, 0, 400, 200), parent = 0, owner = -1),
                    ScreenNode("Music", box(0, 0, 400, 100), parent = 1, owner = 0),
                    ScreenNode("Music", box(0, 0, 100, 40), parent = 2, owner = 1),
                    ScreenNode("New today", box(0, 120, 100, 40), parent = 1, owner = 0),
                ),
            ),
        )
    }

    @Test
    fun `two labels that happen to say the same are both kept`() {
        assertEquals(
            listOf("Follow", "Follow"),
            texts(
                listOf(
                    ScreenNode("Follow", box(0, 0, 100, 40), parent = 1, owner = -1),
                    ScreenNode("Follow", box(0, 100, 100, 40), parent = 2, owner = -1),
                ),
            ),
        )
    }

    @Test
    fun `parts of one paragraph that lie over each other become one piece`() {
        val pieces = ScreenText.pieces(
            listOf(
                ScreenNode("This is", box(0, 0, 400, 60), parent = 7, owner = -1),
                ScreenNode("a link", box(50, 30, 100, 30), parent = 7, owner = -1),
                ScreenNode("in a sentence.", box(0, 30, 400, 60), parent = 7, owner = -1),
            ),
        )
        assertEquals(listOf(ScreenPiece("This is a link in a sentence.", box(0, 0, 400, 90))), pieces)
    }

    @Test
    fun `joined parts get no space where the script has none`() {
        assertEquals(
            listOf("これは漢字です"),
            texts(
                listOf(
                    ScreenNode("これは", box(0, 0, 100, 30), parent = 1, owner = -1),
                    ScreenNode("漢字です", box(10, 0, 100, 30), parent = 1, owner = -1),
                ),
            ),
        )
    }

    @Test
    fun `neighbours that only touch, and overlaps of different parents, stay apart`() {
        assertEquals(
            listOf("Cancel", "Delete", "Badge"),
            texts(
                listOf(
                    ScreenNode("Cancel", box(0, 0, 100, 48), parent = 1, owner = -1),
                    ScreenNode("Delete", box(100, 0, 100, 48), parent = 1, owner = -1),
                    ScreenNode("Badge", box(120, 0, 40, 48), parent = 2, owner = -1),
                ),
            ),
        )
    }

    @Test
    fun `descriptions count only where they are the text`() {
        val described = ScreenNode("Open the navigation drawer", box(0, 0, 400, 48), parent = 1, owner = -1, described = true)
        assertEquals(
            listOf("A long headline that is shown as ordinary text"),
            texts(
                listOf(
                    described,
                    ScreenNode("A long headline that is shown as ordinary text", box(0, 100, 400, 48), parent = 1, owner = -1),
                ),
            ),
        )
        // An app that puts all its text there, as Flutter does.
        assertEquals(
            listOf("Open the navigation drawer", "OK"),
            texts(listOf(described, ScreenNode("OK", box(0, 100, 100, 48), parent = 2, owner = -1))),
        )
    }

    @Test
    fun `a left out description still hands its parts on`() {
        assertEquals(
            listOf("A label long enough to outweigh it"),
            texts(
                listOf(
                    ScreenNode("Card", box(0, 0, 400, 100), parent = 0, owner = -1, described = true),
                    ScreenNode("A label long enough to outweigh it", box(0, 0, 400, 40), parent = 1, owner = 0),
                ),
            ),
        )
    }

    @Test
    fun `a window beside the one in front is read, one behind it is not`() {
        val left = box(0, 0, 500, 1000)
        val right = box(500, 0, 500, 1000)
        assertEquals(listOf(0), ScreenText.beside(left, listOf(right)))
        val dialog = box(100, 300, 300, 300)
        // The dialog's own page is behind it; the other half is beside both.
        assertEquals(listOf(1), ScreenText.beside(dialog, listOf(left, right)))
        assertEquals(emptyList<Int>(), ScreenText.beside(dialog, listOf(box(0, 0, 1000, 1000), box(0, 0, 0, 0))))
    }

    @Test
    fun `the limits keep the first pieces and say that some were left out`() {
        val pieces = List(5) { ScreenPiece("x".repeat(10), box(0, it * 10, 10, 10)) }
        assertEquals(3, ScreenText.limited(pieces, maxPieces = 3).pieces.size)
        assertTrue(ScreenText.limited(pieces, maxPieces = 3).cut)
        assertEquals(2, ScreenText.limited(pieces, maxChars = 25).pieces.size)
        assertTrue(ScreenText.limited(pieces, maxChars = 25).cut)
        assertEquals(pieces, ScreenText.limited(pieces, maxPieces = 5, maxChars = 50).pieces)
        assertFalse(ScreenText.limited(pieces, maxPieces = 5, maxChars = 50).cut)
    }

    @Test
    fun `a very long text is cut after a word`() {
        val text = "word ".repeat(1_000)
        val capped = ScreenText.capped(text)
        assertTrue(capped.length <= ScreenText.MAX_PIECE_CHARS)
        assertTrue(capped.endsWith("word"))
        // Nothing to cut after: at the limit, and never through a character.
        val emoji = "😀".repeat(1_000)
        assertFalse(ScreenText.capped(emoji).last().isHighSurrogate())
        assertFalse(ScreenText.capped("x$emoji").last().isHighSurrogate())
        assertEquals("short", ScreenText.capped("short"))
    }

    @Test
    fun `only the paragraphs in sight of a long text are taken, each in its place`() {
        val text = "Out of sight\nFirst shown\n\nSecond shown"
        val area = box(0, 0, 1000, 1000)
        val first = text.indexOf("First")
        val second = text.indexOf("Second")
        val boxes = text.indices.map { index ->
            when {
                index < first || text[index] == '\n' -> null
                index < second -> box((index - first) * 10, 100, 10, 40)
                else -> box((index - second) * 10, 200, 10, 40)
            }
        }
        assertEquals(
            listOf(
                ScreenPiece("First shown", box(0, 100, 110, 40), 40),
                ScreenPiece("Second shown", box(0, 200, 120, 40), 40),
            ),
            ScreenText.paragraphs(text, boxes, area),
        )
    }

    @Test
    fun `a paragraph cut by the edge is whole words, and its box is what shows`() {
        val text = "hidden start visible end"
        val from = text.indexOf("sible")
        val boxes = text.indices.map { index -> if (index < from) null else box((index - from) * 10, 0, 10, 40) }
        val pieces = ScreenText.paragraphs(text, boxes, box(0, 10, 1000, 1000))
        assertEquals(listOf(ScreenPiece("visible end", ScreenBox(0, 10, 90, 40), 40)), pieces)
        // Measured for only the start of the text.
        assertEquals(emptyList<ScreenPiece>(), ScreenText.paragraphs(text, boxes.take(3), box(0, 0, 1000, 1000)))
    }
}
