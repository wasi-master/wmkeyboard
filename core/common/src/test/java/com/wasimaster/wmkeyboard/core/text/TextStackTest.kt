package com.wasimaster.wmkeyboard.core.text

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** [TextStack] gives back exactly what a plain list of whole texts would. */
class TextStackTest {

    @Test
    fun `an empty stack has nothing to give`() {
        val stack = TextStack<Int>()
        assertTrue(stack.isEmpty())
        assertNull(stack.pop())
        stack.dropOldest()
        assertEquals(0, stack.size)
        assertEquals(emptyList<Pair<String, Int>>(), stack.newestFirst().toList())
    }

    @Test
    fun `texts come back newest first with what went with them`() {
        val stack = TextStack<Int>()
        stack.push("", 0)
        stack.push("one", 3)
        stack.push("one two", 7)
        stack.push("one two", 2)
        stack.push("won too", 1)
        assertEquals(listOf("won too" to 1, "one two" to 2, "one two" to 7, "one" to 3, "" to 0), stack.newestFirst().toList())
        assertEquals("won too" to 1, stack.pop())
        assertEquals("one two" to 2, stack.pop())
        assertEquals(3, stack.size)
        stack.dropOldest()
        assertEquals("one two" to 7, stack.pop())
        assertEquals("one" to 3, stack.pop())
        assertFalse(stack.isNotEmpty())
    }

    @Test
    fun `dropping the only text empties the stack`() {
        val stack = TextStack<Unit>()
        stack.push("a", Unit)
        stack.dropOldest()
        assertTrue(stack.isEmpty())
        assertNull(stack.pop())
    }

    @Test
    fun `random edits match a plain list`() {
        // Few letters, so an edit can be read at several places, and halves of
        // one emoji and its neighbour, so a difference can start inside a pair.
        val letters = listOf("a", "a", "b", "\n", "\u0995", "\uD83D\uDE00", "\uD83D\uDE01", "\uD83D", "\uDE00")
        val random = Random(41)
        repeat(400) {
            val stack = TextStack<Int>()
            val plain = ArrayList<Pair<String, Int>>()
            var text = ""
            repeat(60) { step ->
                when (random.nextInt(10)) {
                    in 0..5 -> {
                        val from = random.nextInt(text.length + 1)
                        val far = random.nextInt(8) == 0
                        val to = if (far) random.nextInt(from, text.length + 1) else minOf(from + random.nextInt(3), text.length)
                        val put = (0 until random.nextInt(4)).joinToString("") { letters.random(random) }
                        text = text.replaceRange(from, to, put)
                        stack.push(text, step)
                        plain += text to step
                    }
                    6, 7 -> {
                        val expected = plain.removeLastOrNull()
                        assertEquals(expected, stack.pop())
                        expected?.let { text = it.first }
                    }
                    8 -> {
                        plain.removeFirstOrNull()
                        stack.dropOldest()
                    }
                    else -> if (random.nextInt(6) == 0) {
                        plain.clear()
                        stack.clear()
                    }
                }
                assertEquals(plain.size, stack.size)
                assertEquals(plain.isEmpty(), stack.isEmpty())
                assertEquals(plain.asReversed().toList(), stack.newestFirst().toList())
            }
        }
    }
}
