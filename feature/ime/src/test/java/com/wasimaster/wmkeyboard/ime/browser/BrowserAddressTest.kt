package com.wasimaster.wmkeyboard.ime.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the address bar makes of the words in it, and which links the browser follows (#1783). */
class BrowserAddressTest {

    private fun page(url: String) = AddressInput.Page(url)
    private fun search(words: String) = AddressInput.Search(words)

    @Test
    fun `an address keeps its scheme, and one without gets https`() {
        assertEquals(page("https://example.com/a?b=c"), BrowserAddress.parse("https://example.com/a?b=c"))
        assertEquals(page("http://example.com"), BrowserAddress.parse(" http://example.com "))
        assertEquals(page("http://example.com"), BrowserAddress.parse("HTTP://example.com"))
        assertEquals(page("https://example.com"), BrowserAddress.parse("example.com"))
        assertEquals(page("https://en.wikipedia.org/wiki/Keyboard"), BrowserAddress.parse("en.wikipedia.org/wiki/Keyboard"))
        assertEquals(page("https://example.com:443"), BrowserAddress.parse("example.com:443"))
    }

    @Test
    fun `a host on the user's own network opens over http`() {
        assertEquals(page("http://localhost:3000"), BrowserAddress.parse("localhost:3000"))
        assertEquals(page("http://192.168.1.1"), BrowserAddress.parse("192.168.1.1"))
        assertEquals(page("http://nas:8080"), BrowserAddress.parse("nas:8080"))
        assertEquals(page("http://router/status"), BrowserAddress.parse("router/status"))
        assertEquals(page("http://printer.local"), BrowserAddress.parse("printer.local"))
        assertEquals(page("http://[::1]:8080"), BrowserAddress.parse("[::1]:8080"))
        assertEquals(page("https://9.9.9.9"), BrowserAddress.parse("9.9.9.9"))
    }

    @Test
    fun `words are a search`() {
        for (words in listOf("weather", "what is example.com", "3.14", "me@example.com", "e.g", "1.2.3", "http:// hello")) {
            assertEquals(words, search(words), BrowserAddress.parse(words))
        }
        assertEquals(search("two lines"), BrowserAddress.parse("two\nlines"))
        assertEquals(AddressInput.Empty, BrowserAddress.parse("  "))
    }

    @Test
    fun `a file or a script typed in is refused, and words with a colon are not`() {
        assertEquals(AddressInput.Refused("file"), BrowserAddress.parse("file:///sdcard/a.html"))
        assertEquals(AddressInput.Refused("content"), BrowserAddress.parse("content://media/1"))
        assertEquals(AddressInput.Refused("javascript"), BrowserAddress.parse("javascript:alert(1)"))
        assertEquals(AddressInput.Refused("intent"), BrowserAddress.parse("intent://scan/#Intent;end"))
        assertEquals(search("data: structures"), BrowserAddress.parse("data: structures"))
    }

    @Test
    fun `the web opens, other apps are asked about, the phone's files never open`() {
        for (url in listOf("https://example.com", "http://example.com", "about:blank")) {
            assertEquals(url, LinkVerdict.OPEN, BrowserAddress.gate(url))
        }
        for (url in listOf("intent://scan/#Intent;end", "market://details?id=x", "tel:123", "mailto:me@example.com")) {
            assertEquals(url, LinkVerdict.ASK, BrowserAddress.gate(url))
        }
        for (url in listOf("file:///etc/hosts", "content://media/1", "javascript:alert(1)", "java\nscript:alert(1)", " FILE:///a", "nothing")) {
            assertEquals(url, LinkVerdict.REFUSE, BrowserAddress.gate(url))
        }
    }

    @Test
    fun `the host is read past a login and a port`() {
        assertEquals("example.com", BrowserAddress.hostOf("https://example.org@Example.com:8443/a@b"))
        assertEquals(8443, BrowserAddress.portOf("https://me@example.com:8443/a"))
        assertEquals(-1, BrowserAddress.portOf("https://example.com/a:1"))
        assertEquals("", BrowserAddress.hostOf("mailto:me@example.com"))
    }

    @Test
    fun `the mark follows the scheme`() {
        assertEquals(PageSecurity.SECURE, BrowserAddress.securityOf("https://example.com"))
        assertEquals(PageSecurity.NOT_SECURE, BrowserAddress.securityOf("http://example.com"))
        assertEquals(PageSecurity.NONE, BrowserAddress.securityOf("about:blank"))
    }

    @Test
    fun `an address at rest is shown short`() {
        assertEquals("example.com", BrowserAddress.shown("https://www.example.com/"))
        assertEquals("example.com/a/", BrowserAddress.shown("https://example.com/a/"))
        assertEquals("", BrowserAddress.shown("about:blank"))
    }

    @Test
    fun `the desktop agent keeps the engine's version and drops the phone`() {
        val agent = BrowserAddress.desktopAgent(
            "Mozilla/5.0 (Linux; Android 15; Phone; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/131.0.6778.39 Mobile Safari/537.36",
        )
        assertTrue(agent, "Chrome/131.0.6778.39 " in agent)
        assertFalse(agent, "Mobile" in agent || "Android" in agent || "wv" in agent)
    }
}
