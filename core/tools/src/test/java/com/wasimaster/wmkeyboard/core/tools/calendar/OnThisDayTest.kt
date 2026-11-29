package com.wasimaster.wmkeyboard.core.tools.calendar

import com.wasimaster.wmkeyboard.core.tools.ToolHttp
import java.io.File
import java.net.URLDecoder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** The Calendar tool's "On this day" (#1589): reading Wikimedia's feed, crediting it, and keeping it. */
class OnThisDayTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val feed = """
        {"selected":[
          {"text":" The first thing. ","year":1901,"pages":[
            {"titles":{"canonical":"First_thing","normalized":"First thing","display":"<i>First thing</i>"},
             "content_urls":{"desktop":{"page":"https://en.wikipedia.org/wiki/First_thing"},
                             "mobile":{"page":"https://en.m.wikipedia.org/wiki/First_thing"}},
             "extract":"Not kept."},
            {"titles":{"normalized":"Desktop only"},
             "content_urls":{"desktop":{"page":"https://en.wikipedia.org/wiki/Desktop_only"}}},
            {"titles":{"normalized":"Not a web address"},
             "content_urls":{"mobile":{"page":"intent://example"}}},
            {"titles":{"normalized":"No address"}}
          ]},
          {"text":"Long ago.","year":-44,"pages":[]},
          {"text":"The newest.","year":2012},
          {"text":"No year."},
          {"text":"","year":1990,"pages":[]},
          "not an event"
        ]}
    """.trimIndent()

    @Test
    fun `events are read newest first, and broken ones left out`() {
        val events = OnThisDayClient.parse(feed, OnThisDayClient.SELECTED)
        assertEquals(listOf(2012, 1901, -44), events.map { it.year })
        assertEquals("The first thing.", events[1].text)
    }

    @Test
    fun `an event keeps the articles that have a web address`() {
        val event = OnThisDayClient.parse(feed, OnThisDayClient.SELECTED).first { it.year == 1901 }
        assertEquals(
            listOf(
                OnThisDayArticle("First thing", "https://en.m.wikipedia.org/wiki/First_thing"),
                OnThisDayArticle("Desktop only", "https://en.wikipedia.org/wiki/Desktop_only"),
            ),
            event.articles,
        )
    }

    @Test
    fun `an answer without the list asked for has no events`() {
        assertTrue(OnThisDayClient.parse(feed, OnThisDayClient.EVENTS).isEmpty())
        assertTrue(OnThisDayClient.parse("{}", OnThisDayClient.SELECTED).isEmpty())
        assertTrue(OnThisDayClient.parse("[]", OnThisDayClient.SELECTED).isEmpty())
    }

    @Test
    fun `the address holds the language and the date and nothing else`() {
        assertEquals(
            "https://de.wikipedia.org/api/rest_v1/feed/onthisday/selected/03/09",
            OnThisDayClient.url(OnThisDayClient.SELECTED, "de", 3, 9),
        )
    }

    @Test
    fun `the language is the picked one, else the phone's, else English`() {
        assertEquals("fr", OnThisDayClient.languageFor("fr", "de"))
        assertEquals("de", OnThisDayClient.languageFor("", "de"))
        assertEquals("zh", OnThisDayClient.languageFor("", "ZH"))
        assertEquals("en", OnThisDayClient.languageFor("", "bn"))
        assertEquals("en", OnThisDayClient.languageFor("xx", "de"))
    }

    @Test
    fun `a refusal is waited out for the time the server names, within limits`() {
        fun refused(status: Int, after: String?) =
            ToolHttp.httpFailure(status, null, after?.let { mapOf("Retry-After" to it) }.orEmpty())
        assertEquals(30_000L, OnThisDayClient.waitAfter(refused(429, "30")))
        assertEquals(5_000L, OnThisDayClient.waitAfter(refused(429, "1")))
        assertEquals(5_000L, OnThisDayClient.waitAfter(refused(503, null)))
        assertEquals(5_000L, OnThisDayClient.waitAfter(refused(429, "Wed, 21 Oct 2026 07:28:00 GMT")))
        assertEquals(3_600_000L, OnThisDayClient.waitAfter(refused(429, Long.MAX_VALUE.toString())))
        assertNull(OnThisDayClient.waitAfter(refused(404, "30")))
        assertNull(OnThisDayClient.waitAfter(refused(500, null)))
    }

    private fun page(language: String, month: Int, day: Int, selected: Boolean): String =
        URLDecoder.decode(OnThisDayPages.url(language, month, day, selected), "UTF-8")

    @Test
    fun `each list is credited to the page it is on`() {
        assertEquals(
            "https://en.wikipedia.org/wiki/Wikipedia:Selected_anniversaries/November_29",
            OnThisDayPages.url("en", 11, 29, selected = true),
        )
        assertEquals("https://en.wikipedia.org/wiki/November_29", OnThisDayPages.url("en", 11, 29, selected = false))
        assertEquals("https://de.wikipedia.org/wiki/Wikipedia:Hauptseite/Jahrestage/März/1", page("de", 3, 1, true))
        assertEquals("https://de.wikipedia.org/wiki/1._März", page("de", 3, 1, false))
        assertEquals("https://es.wikipedia.org/wiki/Plantilla:Efemérides_-_22_de_mayo", page("es", 5, 22, true))
        assertEquals("https://ru.wikipedia.org/wiki/Шаблон:События_дня/05-3", page("ru", 5, 3, true))
        assertEquals("https://zh.wikipedia.org/wiki/5月22日", page("zh", 5, 22, false))
    }

    @Test
    fun `the first of a month follows each French page's own spelling`() {
        assertEquals("https://fr.wikipedia.org/wiki/1er_avril", page("fr", 4, 1, false))
        assertEquals("https://fr.wikipedia.org/wiki/Wikipédia:Éphéméride/1_avril", page("fr", 4, 1, true))
        assertEquals("https://fr.wikipedia.org/wiki/Wikipédia:Éphéméride/1er_mai", page("fr", 5, 1, true))
        assertEquals("https://fr.wikipedia.org/wiki/Wikipédia:Éphéméride/2_mai", page("fr", 5, 2, true))
    }

    @Test
    fun `every language has a page for every month`() {
        assertEquals(14, OnThisDayClient.LANGUAGES.size)
        assertTrue(OnThisDayClient.FALLBACK_LANGUAGE in OnThisDayClient.LANGUAGES)
        for (language in OnThisDayClient.LANGUAGES) {
            for (selected in listOf(true, false)) {
                val pages = (1..12).map { OnThisDayPages.url(language, it, 5, selected) }
                assertEquals("$language has a page for two months", 12, pages.toSet().size)
                assertTrue(pages.all { it.startsWith("https://$language.wikipedia.org/wiki/") && ' ' !in it && '+' !in it })
            }
        }
    }

    private fun kept(day: Int, fetchedAt: Long) = OnThisDay(
        language = "en",
        month = 2,
        day = day,
        selected = true,
        events = listOf(OnThisDayEvent(1999, "Text", listOf(OnThisDayArticle("Title", "https://en.wikipedia.org/wiki/Title")))),
        fetchedAt = fetchedAt,
    )

    @Test
    fun `a day is kept for its language and read back whole`() {
        val cache = OnThisDayCache(File(folder.root, OnThisDayCache.DIR))
        assertNull(cache.read("en", 2, 29))
        val found = kept(29, System.currentTimeMillis())
        cache.write(found)
        assertEquals(found, cache.read("en", 2, 29))
        assertNull(cache.read("de", 2, 29))
        assertNull(cache.read("en", 2, 28))
    }

    @Test
    fun `days past their time are cleared out as another is kept`() {
        val dir = File(folder.root, OnThisDayCache.DIR)
        val cache = OnThisDayCache(dir)
        val now = System.currentTimeMillis()
        cache.write(kept(1, now))
        assertTrue(dir.listFiles()!!.single().setLastModified(now - OnThisDayCache.KEEP_MS - 60_000L))
        cache.write(kept(2, now))
        assertNull(cache.read("en", 2, 1))
        assertEquals(kept(2, now), cache.read("en", 2, 2))
    }

    @Test
    fun `a file that cannot be read is no list`() {
        val dir = folder.newFolder(OnThisDayCache.DIR)
        File(dir, "en-0229.json").writeText("not json")
        assertNull(OnThisDayCache(dir).read("en", 2, 29))
    }

    @Test
    fun `a list is fresh for its time, and not when it is from the future`() {
        val now = 1_800_000_000_000L
        assertTrue(OnThisDayCache.isFresh(kept(1, now), now))
        assertTrue(OnThisDayCache.isFresh(kept(1, now - OnThisDayCache.KEEP_MS), now))
        assertFalse(OnThisDayCache.isFresh(kept(1, now - OnThisDayCache.KEEP_MS - 1), now))
        assertFalse(OnThisDayCache.isFresh(kept(1, now + 1), now))
    }
}
