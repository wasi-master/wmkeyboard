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

    @Test fun `a favourite screen has the name the full index gives it`() {
        // The order the names were taken in when the index had its words: by title.
        val byTitle = words.groupBy { it.title }.values.flatten()
        val expected = byTitle.filter { it.weight == EntryWeight.TOOL }.associate { it.route to it.title } +
            byTitle.filter { it.weight == EntryWeight.SECTION }.associate { it.route to it.title }
        assertTrue(expected.size > 300)
        assertEquals(expected, screenTitleIds(settingsSearchRows(strings)).mapValues { strings.getString(it.value) })
    }

    @Test fun `the rows with no words answer a link like the full index`() {
        val rows = settingsSearchRows(strings)
        assertEquals(
            words.map { listOf(it.key, it.route, it.weight, it.titleRes, it.screenPattern) },
            rows.map { listOf(it.key, it.route, it.weight, it.titleRes, it.screenPattern) },
        )
        assertTrue(rows.all { it.title.isEmpty() && it.subtitle.isEmpty() && it.keywords.isEmpty() && it.screenPath.isEmpty() })
    }

    @Test fun `the pages beside a step are the same`() {
        val index = crumbIndex(strings)
        fun beside(path: List<String>, from: List<SettingsSearchEntry>) =
            crumbSiblings(path, from, homeTitle = "Home", rootTitle = "Settings").map { it.route to it.title }
        val steps = words.filter { it.weight == EntryWeight.SECTION }.map { listOf("Home") + (it.screenPath - "Settings") + it.title } +
            words.filter { it.weight == EntryWeight.TOOL }.map { listOf("Home") + it.screenPath }
        assertTrue(steps.any { beside(it, words).size > 1 })
        for (path in steps.distinct()) assertEquals(path.toString(), beside(path, words), beside(path, index))
    }
}
