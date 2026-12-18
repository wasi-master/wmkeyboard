package com.wasimaster.wmkeyboard.core.text

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Select word press by press, with the word stops the user set (#1296). */
class SelectWordPressesTest {

    private val everyStop = WordBreaks(punctuation = true, capitals = true, digits = true)

    private fun presses(text: String, at: Int, breaks: WordBreaks?, count: Int): List<String> {
        val presses = SelectWordPresses()
        val seen = ArrayList<String>()
        var range = presses.first(text, at, breaks) ?: return seen
        seen += text.substring(range)
        while (seen.size < count) {
            range = presses.grow(text, breaks) ?: break
            seen += text.substring(range)
        }
        return seen
    }

    @Test
    fun growingStopsAtCapitalsAndDigitsBeforeTheMarks() {
        assertEquals(
            listOf("OS", "GrapheneOS2", "MyGrapheneOS2Go", "MyGrapheneOS2Go_x"),
            presses("MyGrapheneOS2Go_x", "MyGraphene".length + 1, everyStop, 4),
        )
        assertEquals(
            listOf("word", "word1", "word1.com", "word1.com www.word1.com"),
            presses("word1.com www.word1.com", 2, everyStop, 4),
        )
    }

    @Test
    fun withoutThoseStopsTheWordIsWholeAlready() {
        val marks = WordBreaks(punctuation = true, capitals = false)
        assertEquals(listOf("GrapheneOS", "GrapheneOS_x"), presses("GrapheneOS_x", 3, marks, 2))
        assertEquals(listOf("GrapheneOS_x", "GrapheneOS_x.y"), presses("GrapheneOS_x.y", 3, null, 2))
    }

    @Test
    fun vowelSignsStayInTheWord() {
        assertEquals(listOf("\u0995\u09BE\u099C"), presses("\u0995\u09BE\u099C", 1, null, 1))
    }

    @Test
    fun shiftGoesBackAsFarAsTheFirstWord() {
        val presses = SelectWordPresses()
        val text = "see git.example"
        assertEquals(104 until 107, presses.first(text, 5, everyStop, origin = 100))
        assertTrue(presses.made(104, 107))
        assertFalse(presses.made(104, 106))
        assertEquals(104 until 115, presses.grow(text, everyStop, origin = 100))
        assertTrue(presses.made(104, 115))
        assertEquals(104 until 107, presses.back())
        assertNull(presses.back())
    }

    @Test
    fun aPressBetweenSpacesForgetsTheOnesBefore() {
        val presses = SelectWordPresses()
        presses.first("a  b", 0, everyStop)
        assertNull(presses.first("a  b", 2, everyStop))
        assertFalse(presses.made(0, 1))
        assertNull(presses.grow("a  b", everyStop))
    }

    @Test
    fun marksAgainstTheCaretTakeTheWordBehindThemNotTheWholeRun() {
        val marks = WordBreaks(punctuation = true, capitals = false)
        val url = "github.com/normal_"
        assertEquals(listOf("normal_"), presses(url, url.length, marks, 1))
        assertEquals(listOf("_normal"), presses("see _normal", 4, marks, 1))
        assertEquals(listOf("example@"), presses("example@", 8, marks, 1))
        assertEquals(listOf("("), presses("a (", 3, marks, 1))
    }

    @Test
    fun aSpaceBeforeTheLineEndTakesTheWordBeforeIt() {
        val marks = WordBreaks(punctuation = true, capitals = false)
        assertEquals(listOf("after"), presses("space after ", 12, marks, 1))
        assertEquals(listOf("after"), presses("space after \nnext", 12, marks, 1))
        assertEquals(emptyList<String>(), presses("a  b", 2, marks, 1))
    }
}
