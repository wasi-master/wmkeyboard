package com.wasimaster.wmkeyboard.ime.ui

import com.wasimaster.wmkeyboard.core.clipboard.ClipItem
import org.junit.Assert.assertEquals
import org.junit.Test

/** The order of the clipboard's tag chips (#612): dragged, and matched to what is typed. */
class ClipTagOrderTest {

    private fun clip(id: Long, vararg tags: String) = ClipItem(id = id, text = "c$id", timestamp = id, tags = tags.toList())

    @Test fun `a dragged order goes first and the rest follow by use`() {
        val items = listOf(clip(1, "work", "links"), clip(2, "links"), clip(3, "read"))
        assertEquals(listOf("links", "work", "read"), clipTagsIn(items))
        assertEquals(listOf("read", "work", "links"), clipTagsIn(items, listOf("READ", "work")))
    }

    @Test fun `what is typed of the tag at the caret comes first`() {
        val offered = listOf("work", "homework", "links", "worries")
        assertEquals(listOf("work", "worries", "homework", "links"), clipTagsForTyping(offered, "a, wor", 6))
        // Only up to the caret: the tag after it is not the one being typed.
        assertEquals(offered, clipTagsForTyping(offered, "a, wor", 3))
        assertEquals(offered, clipTagsForTyping(offered, "", 0))
    }

    @Test fun `a search for a hashtag asks about the tag`() {
        assertEquals("chi", clipTagQuery("#Chi", regex = false))
        assertEquals(null, clipTagQuery("#chi", regex = true))
        assertEquals(null, clipTagQuery("#", regex = false))
        assertEquals(null, clipTagQuery("#two words", regex = false))
        assertEquals(null, clipTagQuery("chi", regex = false))
    }

    @Test fun `a picked tag takes the place of what is typed of it`() {
        fun pick(draft: String, caret: Int, tag: String) = clipTagInsert(draft, caret, tag)?.let { it.text to it.caret }
        // chi then #chip is chip, not chi, chip (#612).
        assertEquals("chip, " to 6, pick("chi", 3, "chip"))
        assertEquals("a, chip, " to 9, pick("a, chi", 6, "chip"))
        // In front of the tag after the caret, which stays whole.
        assertEquals("new, chips" to 5, pick("chips", 0, "new"))
        assertEquals("new, chips" to 5, pick("nechips", 2, "new"))
        assertEquals("a, new, chips" to 8, pick("a, chips", 3, "new"))
        // Into the empty place a comma left, with the tags after it kept.
        assertEquals("a, chip, b" to 9, pick("a, chi, b", 6, "chip"))
        assertEquals("a, chip, " to 9, pick("a, ", 3, "chip"))
        // Never twice.
        assertEquals(null, pick("chip, ne", 8, "chip"))
    }
}
