package com.wasimaster.wmkeyboard.core.selection

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.io.InputStream

/**
 * Brave's tracker list (#1470) on top of the built-in names: the file that
 * ships in the assets, read the way the app reads it.
 */
class BraveCleanUrlsTest {

    /** The app's reader, when a test that started the app left one; none here. */
    private var assets: ((String) -> InputStream?)? = null

    @Before
    fun shipped() {
        assets = BraveCleanUrls.assets
        BraveCleanUrls.assets = null
        BraveCleanUrls.useList(File("src/main/assets/${BraveCleanUrls.ASSET}").readText())
    }

    @After
    fun none() {
        BraveCleanUrls.useList(null)
        BraveCleanUrls.assets = assets
    }

    @Test
    fun `names Brave takes on every site come off`() {
        assertEquals("https://shop.example/p?id=3", SelectionMacros.stripTrackers("https://shop.example/p?id=3&sc_customer=9&et_rid=4"))
        assertTrue(SelectionMacros.detectContent("read this https://x.com/a?cm_mmca1=9 now").hasTrackers)
    }

    @Test
    fun `names Brave takes on one site come off only there`() {
        assertEquals(
            "https://www.theguardian.com/world/2026/a",
            SelectionMacros.stripTrackers("https://www.theguardian.com/world/2026/a?CMP=share_btn_link"),
        )
        assertEquals("theguardian.com/world/a", SelectionMacros.stripTrackers("theguardian.com/world/a?CMP=x"))
        assertNull(SelectionMacros.stripTrackers("https://example.com/a?CMP=x"))
        assertEquals("https://www.facebook.com/somebody", SelectionMacros.stripTrackers("https://www.facebook.com/somebody?idorvanity=12"))
    }

    @Test
    fun `an entry for some pages of a site leaves its other pages alone`() {
        assertEquals(
            "https://www.goodreads.com/book/show/5907.The_Hobbit",
            SelectionMacros.stripTrackers("https://www.goodreads.com/book/show/5907.The_Hobbit?from_search=true&from_srp=true&rank=1"),
        )
        assertNull(SelectionMacros.stripTrackers("https://www.goodreads.com/search?q=hobbit&rank=1"))
    }

    @Test
    fun `the links an entry excludes keep its names`() {
        assertTrue("cxt" in BraveCleanUrls.namesFor("https://x.com/home?cxt=1"))
        assertFalse("cxt" in BraveCleanUrls.namesFor("https://x.com/i/redirect?url=a&cxt=1"))
        assertTrue("sc_customer" in BraveCleanUrls.namesFor("https://example.com/v3/a"))
        assertFalse("sc_customer" in BraveCleanUrls.namesFor("https://urldefense.com/v3/a"))
        assertNull(SelectionMacros.stripTrackers("https://urldefense.com/v3/a?sc_customer=1"))
    }

    @Test
    fun `what is the page itself, and what the built-in list keeps on purpose, stays`() {
        // Brave takes keywords off every Amazon page; on a search it is the search.
        assertEquals(
            "https://www.amazon.com/s?keywords=lamp",
            SelectionMacros.stripTrackers("https://www.amazon.com/s?keywords=lamp&crid=X1"),
        )
        // The variant shown goes only when known pages keep only what they need.
        assertNull(SelectionMacros.stripTrackers("https://www.amazon.com/dp/B0ABCDEFGH?th=1"))
    }

    @Test
    fun `after the hash only the names for every site come off`() {
        val fragments = LinkCleaning(rewrites = setOf(LinkRewrite.FRAGMENT_TRACKERS))
        assertEquals("https://shop.example/p#tab=2", SelectionMacros.stripTrackers("https://shop.example/p#sc_customer=1&tab=2", fragments))
        assertNull(SelectionMacros.stripTrackers("https://www.theguardian.com/a#CMP=x", fragments))
        assertTrue("sc_customer" in BraveCleanUrls.namesFor("https://www.theguardian.com/a", everySiteOnly = true))
        assertFalse("cmp" in BraveCleanUrls.namesFor("https://www.theguardian.com/a", everySiteOnly = true))
    }

    @Test
    fun `without the list, or with one that can't be read, only the built-in names count`() {
        BraveCleanUrls.useList(null)
        assertNull(SelectionMacros.stripTrackers("https://shop.example/p?sc_customer=9"))
        assertTrue(BraveCleanUrls.namesFor("https://shop.example/p?sc_customer=9").isEmpty())
        BraveCleanUrls.useList("{ not a list")
        assertNull(SelectionMacros.stripTrackers("https://shop.example/p?sc_customer=9"))
        assertEquals("https://shop.example/p", SelectionMacros.stripTrackers("https://shop.example/p?utm_source=x"))
    }

    @Test
    fun `a pattern names the scheme, the host and the hosts under it`() {
        BraveCleanUrls.useList("""[{"include": ["https://*.example.org/*"], "exclude": [], "params": ["Zid"]}]""")
        assertEquals(setOf("zid"), BraveCleanUrls.namesFor("https://a.example.org/x?zid=1"))
        assertEquals(setOf("zid"), BraveCleanUrls.namesFor("example.org/x?zid=1"))
        assertTrue(BraveCleanUrls.namesFor("http://example.org/x?zid=1").isEmpty())
        assertTrue(BraveCleanUrls.namesFor("https://notexample.org/x?zid=1").isEmpty())
    }
}
