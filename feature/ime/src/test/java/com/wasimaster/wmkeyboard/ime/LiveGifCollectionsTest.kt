package com.wasimaster.wmkeyboard.ime

import com.wasimaster.wmkeyboard.core.tools.GifItem
import com.wasimaster.wmkeyboard.core.tools.GifSource
import java.io.File
import java.io.IOException
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Favourites and recent GIFs with no KLIPY or GIPHY copies, and the files sent from those two. */
class LiveGifCollectionsTest {

    private fun gif(id: String, source: GifSource) =
        GifItem(id, "https://example.com/$id-small.gif", "https://example.com/$id.gif", "image/gif", 1.5f, source)

    /** A GIPHY GIF as the store keeps it: its id alone. */
    private fun bare(id: String) = GifItem(id, "", "", "image/gif", 1f, GifSource.GIPHY)

    @Test
    fun `GIPHY GIFs kept by id are asked for in one go, and each provider's GIFs come together`() {
        val asked = ArrayList<List<String>>()
        val stored = listOf(bare("giphy_a"), gif("k", GifSource.KLIPY), bare("giphy_b"), gif("c", GifSource.COMMONS))
        val shown = LiveGifCollections.forGrid(stored, "key") { ids, key ->
            asked += ids
            assertEquals("key", key)
            ids.map { gif(it, GifSource.GIPHY) }
        }
        assertEquals(listOf(listOf("giphy_a", "giphy_b")), asked)
        assertEquals(listOf("giphy_a", "giphy_b", "k", "c"), shown.map { it.id })
        assertTrue(shown.none { it.fullUrl.isEmpty() })
    }

    @Test
    fun `a GIPHY GIF that cannot be had now is left off the grid`() {
        val stored = listOf(bare("giphy_a"), gif("k", GifSource.KLIPY), bare("giphy_gone"))
        val some = LiveGifCollections.forGrid(stored, "key") { _, _ -> listOf(gif("giphy_a", GifSource.GIPHY)) }
        assertEquals(listOf("giphy_a", "k"), some.map { it.id })
        val failing = LiveGifCollections.forGrid(stored, "key") { _, _ -> throw IOException("offline") }
        assertEquals(listOf("k"), failing.map { it.id })
        var called = false
        val noKey = LiveGifCollections.forGrid(stored, null) { _, _ -> called = true; emptyList() }
        assertEquals(listOf("k"), noKey.map { it.id })
        assertFalse(called)
    }

    @Test
    fun `a list with nothing kept by id asks nobody`() {
        val stored = listOf(gif("k", GifSource.KLIPY), gif("c", GifSource.COMMONS))
        val shown = LiveGifCollections.forGrid(stored, "key") { _, _ -> error("not asked") }
        assertEquals(stored, shown)
    }

    @Test
    fun `a file sent once goes after its hour, and the cache's own files stay`() {
        val dir = Files.createTempDirectory("media").toFile()
        val now = 10L * ProviderMediaCleanup.ONCE_LIFE_MS
        fun file(name: String, age: Long) = File(dir, name).apply {
            writeText("GIF89a")
            setLastModified(now - age)
        }
        val old = file(ProviderMediaCleanup.ONCE_PREFIX + "1.gif", ProviderMediaCleanup.ONCE_LIFE_MS + 1)
        val fresh = file(ProviderMediaCleanup.ONCE_PREFIX + "2.gif", ProviderMediaCleanup.ONCE_LIFE_MS / 2)
        val kept = file("media_3.gif", ProviderMediaCleanup.ONCE_LIFE_MS * 2)
        ProviderMediaCleanup.sweep(dir, now)
        assertFalse(old.exists())
        assertTrue(fresh.exists())
        assertTrue(kept.exists())
    }
}
