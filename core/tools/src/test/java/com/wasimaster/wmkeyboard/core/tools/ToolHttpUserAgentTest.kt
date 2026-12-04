package com.wasimaster.wmkeyboard.core.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Wikimedia's hosts get the app's own agent; everything else keeps the browser one. */
class ToolHttpUserAgentTest {

    @Test
    fun wikimediaHostsGetTheAppAgent() {
        listOf(
            "https://en.wikipedia.org/w/api.php?action=query",
            "https://bn.m.wikipedia.org/wiki/Foo",
            "https://upload.wikimedia.org/wikipedia/commons/a/ab/x.jpg",
            "https://commons.wikimedia.org/w/api.php",
            "https://en.wiktionary.org/api/rest_v1/page",
            "https://www.wikidata.org/wiki/Q42",
            "https://WIKIPEDIA.ORG./",
            "https://user@de.wikipedia.org:443/w/api.php",
        ).forEach { url ->
            assertTrue(url, ToolHttp.isWikimedia(url))
            assertEquals(url, ToolHttp.WIKIMEDIA_USER_AGENT, ToolHttp.userAgentFor(url))
        }
    }

    @Test
    fun otherHostsKeepTheBrowserAgent() {
        listOf(
            "https://api.mwmbl.org/search?s=x",
            "https://notwikipedia.org/",
            "https://wikipedia.org.evil.example/",
            "https://example.com/?u=https://en.wikipedia.org/",
            "not a url",
        ).forEach { url ->
            assertFalse(url, ToolHttp.isWikimedia(url))
            assertEquals(url, ToolHttp.USER_AGENT, ToolHttp.userAgentFor(url))
        }
    }

    @Test
    fun theAppAgentNamesTheAppNotABrowser() {
        assertTrue(ToolHttp.WIKIMEDIA_USER_AGENT.startsWith("WMKeyboard/"))
        assertFalse("Mozilla" in ToolHttp.WIKIMEDIA_USER_AGENT)
    }
}
