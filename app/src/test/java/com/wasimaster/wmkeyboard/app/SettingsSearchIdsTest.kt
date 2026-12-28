package com.wasimaster.wmkeyboard.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The search index built without its words ([SearchStringIds]), which is what
 * every launch of the settings app reads to find an update's new rows: the
 * same rows, keys and routes, and each field one string's id and no more, so
 * [withWords] gives back the row the full index has.
 */
class SettingsSearchIdsTest {

    private val strings = XmlSearchStrings.forApp()
    private val ids = settingsSearchIndex(SearchStringIds(strings))
    private val words = settingsSearchIndex(strings)

    @Test fun `the rows filled in are the rows of the full index`() {
        assertTrue(words.size > 1000)
        assertEquals(words, ids.map { it.withWords(strings) })
    }

    @Test fun `the keys and the title resources need no words`() {
        assertEquals(words.map { it.key to it.titleRes }, ids.map { it.key to it.titleRes })
        // What NewSettings.wholeIndex reads a destination's name by.
        assertTrue(ids.none { it.titleRes == 0 })
        assertEquals(ids.map { it.titleRes.toString() }, ids.map { it.title })
    }

    @Test fun `the tools with options are the same`() {
        val marks = ToolOptionMarks.derive(ids)
        assertTrue(marks.isNotEmpty())
        assertEquals(ToolOptionMarks.derive(words), marks)
    }
}
