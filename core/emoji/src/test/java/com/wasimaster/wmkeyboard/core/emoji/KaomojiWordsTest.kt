package com.wasimaster.wmkeyboard.core.emoji

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Faces are found by what they are called, not only by the tag they are filed under. */
class KaomojiWordsTest {

    private val library = KaomojiLibrary.builtIn()

    private fun find(query: String): List<String> = library.search(query, null).map { it.text }

    @Test
    fun `everyday words find the faces that ship`() {
        assertEquals("¯\\_(ツ)_/¯", find("shrug").first())
        assertTrue("(^_^)" in find("smile"))
        assertTrue(":)" in find("smile"))
        assertTrue("( ͡° ͜ʖ ͡°)" in find("lenny"))
        assertTrue("(⌐■_■)" in find("glasses"))
        assertTrue("ʕ•ᴥ•ʔ" in find("bear"))
        assertTrue("(╥﹏╥)" in find("cry"))
        assertTrue("(づ￣ ³￣)づ" in find("hug"))
        assertTrue("(╯°□°）╯︵ ┻━┻" in find("tableflip"))
        assertTrue("m(_ _)m" in find("sorry"))
    }

    @Test
    fun `case and a half typed word do not matter`() {
        assertEquals(find("smile"), find(" Smile "))
        assertTrue("¯\\_(ツ)_/¯" in find("shru"))
        assertTrue("凸(￣ヘ￣)" in find("finger"))
    }

    @Test
    fun `two letters have to be the whole word`() {
        assertTrue("(^_^)/" in find("hi"))
        assertFalse(KaomojiWords.matches("sh", listOf("shrug")))
    }

    @Test
    fun `tags and the face itself still come first`() {
        val mine = KaomojiLibrary(
            items = listOf(
                Kaomoji(1, "(^_^)", tags = listOf("Happy")),
                Kaomoji(2, "¯\\_(ツ)_/¯", tags = listOf("Confused")),
                Kaomoji(3, "smile!", tags = emptyList()),
                Kaomoji(4, "(x)", tags = listOf("Smile")),
                Kaomoji(5, "(y_y)", tags = listOf("shrug")),
            ),
            tags = listOf("Happy", "Confused", "Smile", "shrug"),
        )
        assertEquals(listOf(4L, 3L, 1L), mine.search("smile", null).map { it.id })
        assertEquals(listOf(5L, 2L), mine.search("shrug", null).map { it.id })
    }

    @Test
    fun `a short emoticon is not read out of a longer face`() {
        assertEquals(listOf("( ͡~ ͜ʖ ͡°)", ";)", ";-)", "^_-", ";D").sorted(), find("wink").sorted())
        assertFalse("☆*:.｡.o(≧▽≦)o.｡.:*☆" in find("kiss"))
    }

    @Test
    fun `a face with no tags is found by what it shows`() {
        val mine = KaomojiLibrary(listOf(Kaomoji(1, "¯\\(°_o)/¯")), emptyList())
        assertEquals(listOf(1L), mine.search("idk", null).map { it.id })
    }

    @Test
    fun `nothing matches a word no face goes by`() {
        assertTrue(find("spreadsheet").isEmpty())
    }
}
