package com.wasimaster.wmkeyboard.core.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The keyless search providers' answers, as their APIs gave them on 2026-11-16. */
class KeylessSearchClientsTest {

    @Test
    fun `Wiby's results lose their HTML entities`() {
        val results = WibySearchClient.parse(
            """[{"URL":"http://catb.org/~esr/faqs/tactile-keyboard-faq.html","Title":"Tactile Keyboard FAQ",""" +
                """"Snippet":" Eric S. Raymond &lt; esr@thyrsus.com &gt; (&#34;tab","Description":"x"}]""",
        )
        assertEquals(1, results.size)
        assertEquals("Tactile Keyboard FAQ", results[0].title)
        assertEquals("Eric S. Raymond < esr@thyrsus.com > (\"tab", results[0].snippet)
        assertEquals("catb.org", results[0].displayUrl)
    }

    @Test
    fun `Openverse's pictures keep their page, and a drawing is left out`() {
        val results = OpenverseClient.parse(
            """{"result_count":3,"results":[""" +
                """{"title":"sword scan","foreign_landing_url":"https://www.flickr.com/photos/1/2",""" +
                """"url":"https://live.staticflickr.com/1/2_b.jpg","thumbnail":"https://api.openverse.org/v1/images/a/thumb/","filetype":null},""" +
                """{"title":"a sign","foreign_landing_url":"https://example.org/b","url":"https://example.org/b.PNG","filetype":null},""" +
                """{"title":"a drawing","foreign_landing_url":"https://example.org/c","url":"https://example.org/c.svg","filetype":"svg"}]}""",
        )
        assertEquals(2, results.size)
        assertEquals("image/jpeg", results[0].mime)
        assertEquals("https://api.openverse.org/v1/images/a/thumb/", results[0].thumbUrl)
        assertEquals("https://www.flickr.com/photos/1/2", results[0].contextUrl)
        assertEquals("image/png", results[1].mime)
        assertEquals("https://example.org/b.PNG", results[1].thumbUrl)
    }

    @Test
    fun `a picture search both libraries refused says so, and any other failure keeps its own words (#1769)`() {
        val limited = ToolHttpException(0, 429)
        val offline = java.net.UnknownHostException("commons.wikimedia.org")
        val said = MetaSearchClient.imageFailure(limited, limited) as ToolHttpException
        assertEquals(429, said.status)
        assertEquals(com.wasimaster.wmkeyboard.tools.R.string.core_tools_error_images_rate_limit, said.messageRes)
        assertEquals(offline, MetaSearchClient.imageFailure(offline, offline))
    }

    @Test
    fun `Marginalia's results come from the results array`() {
        val results = MarginaliaSearchClient.parse(
            """{"query":"linear b","license":"CC-BY-NC-SA 4.0","results":[""" +
                """{"url":"https://example.org/linear-b","title":"Linear B","description":"A syllabic script."}]}""",
        )
        assertEquals("https://example.org/linear-b", results.single().url)
        assertEquals("A syllabic script.", results.single().snippet)
    }

    @Test
    fun `Wikipedia's hits become article links without their highlight tags`() {
        val results = WikipediaSearchClient.parse(
            """{"query":{"search":[{"title":"Computer keyboard","snippet":"A <span class=\"searchmatch\">keyboard</span> &amp; more"}]}}""",
            "https://en.wikipedia.org",
        )
        val hit = results.single()
        assertEquals("https://en.wikipedia.org/wiki/Computer_keyboard", hit.url)
        assertEquals("A keyboard & more", hit.snippet)
        assertTrue(hit.displayUrl == "en.wikipedia.org")
    }
}
