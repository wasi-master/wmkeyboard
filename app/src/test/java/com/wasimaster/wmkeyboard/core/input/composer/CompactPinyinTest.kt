package com.wasimaster.wmkeyboard.core.input.composer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** How the 14-key Pinyin board's presses are held in the buffer. */
class CompactPinyinTest {

    private fun String.allPrivate() = isNotEmpty() && all { it.category == CharCategory.PRIVATE_USE }

    @Test
    fun `the keys hold every letter once`() {
        assertEquals(14, CompactPinyin.GROUPS.size)
        assertEquals(('a'..'z').toList(), CompactPinyin.GROUPS.flatMap { it.toList() }.sorted())
    }

    @Test
    fun `a tap is one character that stands for both of its key's letters`() {
        val tap = CompactPinyin.tap("b", "bn")
        assertEquals(1, tap.length)
        assertTrue(tap.allPrivate())
        assertTrue(CompactPinyin.isOpen(tap[0]))
        assertEquals("bn", CompactPinyin.letters(tap[0]))
        // The same key is the same character, whichever way it was reached.
        assertEquals(tap, CompactPinyin.taps("n"))
        // A capital is still that key.
        assertEquals(tap, CompactPinyin.tap("B", "BN"))
    }

    @Test
    fun `a letter that was chosen stays that letter`() {
        // From a key's popup: the key that arrives stands for one letter.
        assertEquals("n", CompactPinyin.tap("n", null))
        // A flick to the key's other letter, which is not what a tap types.
        assertEquals("n", CompactPinyin.tap("n", "bn"))
        // A key of one letter leaves nothing open.
        assertEquals("m", CompactPinyin.tap("m", "m"))
        assertEquals("'", CompactPinyin.tap("'", null))
        assertEquals("n", CompactPinyin.letters('n'))
        assertEquals("n", CompactPinyin.letters('N'))
        assertEquals("", CompactPinyin.letters('\''))
        assertFalse(CompactPinyin.isOpen('n'))
    }

    @Test
    fun `a key of an edited layout keeps its own letters`() {
        val three = CompactPinyin.tap("a", "asz")
        assertTrue(three.allPrivate())
        assertEquals("asz", CompactPinyin.letters(three[0]))
        assertEquals("as", CompactPinyin.letters(CompactPinyin.tap("a", "as")[0]))
        // The board's own keys decide which one a spelled letter is on.
        assertEquals(three, CompactPinyin.taps("z", listOf("qw", "asz")))
        assertEquals("k", CompactPinyin.taps("k", listOf("qw", "asz")))
    }

    @Test
    fun `a key with more letters than a press can hold is its first letter`() {
        assertEquals("a", CompactPinyin.tap("a", "abcdefghi"))
        assertTrue(CompactPinyin.tap("a", "abcdefgh").allPrivate())
    }

    @Test
    fun `picking a letter is exact and can be taken back`() {
        val tap = CompactPinyin.taps("n")[0]
        val start = CompactPinyin.picked(tap, 'n', first = true)
        val inside = CompactPinyin.picked(tap, 'n', first = false)
        for (c in listOf(start, inside)) {
            assertTrue(CompactPinyin.isPicked(c))
            assertFalse(CompactPinyin.isOpen(c))
            assertEquals("n", CompactPinyin.letters(c))
            assertEquals(tap, CompactPinyin.unpicked(c))
        }
        assertTrue(CompactPinyin.startsPick(start))
        assertFalse(CompactPinyin.startsPick(inside))
        // A letter that was exact before it was picked is exact again after.
        assertEquals('n', CompactPinyin.unpicked(CompactPinyin.picked('n', 'n', first = true)))
        // Not one of the key's letters: nothing is picked.
        assertEquals(tap, CompactPinyin.picked(tap, 'x', first = true))
    }

    @Test
    fun `a picked syllable ends where the next one starts`() {
        val keys = CompactPinyin.taps("xian")
        val xi = "" + CompactPinyin.picked(keys[0], 'x', true) + CompactPinyin.picked(keys[1], 'i', false)
        val an = "" + CompactPinyin.picked(keys[2], 'a', true) + CompactPinyin.picked(keys[3], 'n', false)
        assertEquals(2, CompactPinyin.pickEnd(xi + an, 0))
        assertEquals(4, CompactPinyin.pickEnd(xi + an, 2))
        assertEquals(0, CompactPinyin.pickEnd(keys, 0))
        assertEquals(2, CompactPinyin.pickEnd(xi + keys.substring(2), 0))
        assertEquals(4, CompactPinyin.pickEnd(xi + an, 4))
    }

    @Test
    fun `a digit from the number row is the key under it`() {
        assertEquals("qw", CompactPinyin.letters('1'))
        assertEquals("ui", CompactPinyin.letters('8'))
        assertEquals("op", CompactPinyin.letters('0'))
    }

    @Test
    fun `what is spelled out has no private-use characters in it`() {
        val keys = CompactPinyin.taps("xian")
        val picked = CompactPinyin.picked(keys[0], 'x', true).toString()
        // zx ui as bn, each as its first letter, and the picked x as itself.
        assertEquals("zuab", CompactPinyin.spelled(keys))
        assertEquals("xuab", CompactPinyin.spelled(picked + keys.substring(1)))
        assertEquals("n'8z", CompactPinyin.spelled("n'8" + keys[0]))
    }
}
