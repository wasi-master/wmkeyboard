package com.wasimaster.wmkeyboard.core.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class WikiExploreTest {

    @Test
    fun `a topic of Wikipedia is its classifier's, narrowed by a word of the language`() {
        fun asked(lang: String, topic: WikiTopic) = WikiExplore.queries(WikiProject.WIKIPEDIA, lang, topic)
        assertEquals(listOf("articletopic:history"), asked("es", WikiTopic.HISTORY))
        assertEquals(listOf("articletopic:literature Poesía"), asked("es", WikiTopic.POETRY))
        assertEquals(listOf("articletopic:literature Poesía Amor"), asked("es", WikiTopic.LOVE_POEMS))
        assertEquals(listOf("articletopic:philosophy-and-religion Mitología"), asked("es", WikiTopic.MYTHOLOGY))
        // Not a language there is a wiki in: only what needs no word is left.
        assertEquals(emptyList<String>(), asked("xx", WikiTopic.POETRY))
        assertEquals(listOf("articletopic:books"), asked("xx", WikiTopic.BOOKS))
    }

    @Test
    fun `a topic of the other wikis is a category of theirs`() {
        val poems = WikiExplore.queries(WikiProject.WIKISOURCE, "es", WikiTopic.POETRY)
        assertTrue("deepcat:\"Poesías\"" in poems)
        // Spanish Wikisource keeps no love poems apart.
        assertTrue("deepcat:\"Poesías\" Amor" in WikiExplore.queries(WikiProject.WIKISOURCE, "es", WikiTopic.LOVE_POEMS))
        assertEquals(emptyList<String>(), WikiExplore.queries(WikiProject.WIKISOURCE, "xx", WikiTopic.POETRY))
    }

    @Test
    fun `only wikis and topics that are there are offered`() {
        assertEquals(WikiProject.entries.toList(), WikiExplore.projects("es"))
        assertEquals(WikiProject.entries.toList(), WikiExplore.projects(" ES "))
        assertEquals(listOf(WikiProject.WIKIPEDIA), WikiExplore.projects("xx"))
        assertEquals(WikiTopic.entries.toList(), WikiExplore.topics(WikiProject.WIKIPEDIA, "es"))
        assertTrue(WikiTopic.LOVE_POEMS in WikiExplore.topics(WikiProject.WIKISOURCE, "es"))
        assertFalse(WikiTopic.POETRY in WikiExplore.topics(WikiProject.WIKTIONARY, "es"))
        for (project in WikiProject.entries) assertEquals(WikiTopic.ANY, WikiExplore.topics(project, "es").first())
    }

    @Test
    fun `reads the titles of either list`() {
        val random = """{"batchcomplete":"","query":{"random":[{"id":1,"ns":0,"title":"Cat"},{"id":2,"ns":0,"title":"Dog"}]}}"""
        assertEquals(listOf("Cat", "Dog"), WikiExplore.parseTitles(random, "random"))
        val none = """{"batchcomplete":"","query":{"searchinfo":{"totalhits":0},"search":[]}}"""
        assertEquals(emptyList<String>(), WikiExplore.parseTitles(none, "search"))
        assertEquals(emptyList<String>(), WikiExplore.parseTitles("{}", "search"))
    }

    @Test
    fun `a page is its text, without the box over it`() {
        val html = "<div class=\\\"mw-parser-output\\\"><div class=\\\"noprint ws-noexport\\\"><a href=\\\"/wiki/Autor:Uno\\\">Uno</a> metadatos</div>" +
            "<p>Verso uno<br />Verso dos</p><p><a href=\\\"/wiki/Otra_p%C3%A1gina\\\" title=\\\"Otra página\\\">Otra</a> " +
            "<a href=\\\"/wiki/Ayuda:Contenidos\\\">Ayuda</a> <a href=\\\"/w/index.php?title=No&amp;redlink=1\\\">No</a></p></div>"
        val page = WikiExplore.parsePage("""{"parse":{"title":"A una pálida","pageid":1,"text":"$html"}}""", "asked", 50) { "at $it" }
        assertEquals("A una pálida", page.title)
        assertEquals("at A una pálida", page.url)
        assertTrue(page.text.startsWith("Verso uno\nVerso dos"))
        assertFalse("metadatos" in page.text)
        assertEquals(listOf("Otra página"), page.links)
        assertThrows(WikiExplore.NothingException::class.java) {
            WikiExplore.parsePage("""{"error":{"code":"missingtitle"}}""", "asked", 50) { it }
        }
    }

    @Test
    fun `a colon after a space is part of a title`() {
        assertTrue(WikiExplore.isContent("Historia XV:Guerra de Holanda"))
        assertTrue(WikiExplore.isContent("Obras: tomo I"))
        assertFalse(WikiExplore.isContent("Autor:Uno"))
    }
}
