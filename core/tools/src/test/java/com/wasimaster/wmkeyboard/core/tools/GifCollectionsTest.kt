package com.wasimaster.wmkeyboard.core.tools

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The GIF panel's favourites and recent GIFs (#597). */
class GifCollectionsTest {

    private fun dir(): File = Files.createTempDirectory("gifcollections").toFile()

    private fun gif(id: String) = GifItem(
        id = id,
        previewUrl = "https://example.com/$id-small.gif",
        fullUrl = "https://example.com/$id.gif",
        mime = "image/gif",
        aspectRatio = 1.5f,
        source = GifSource.KLIPY,
        title = "Title $id",
    )

    /** A GIF from a source that lets the phone keep a copy; KLIPY's and GIPHY's never get one. */
    private fun kept(id: String) = gif(id).copy(source = GifSource.GIFCITIES)

    @Test
    fun `a toggle adds, a second toggle removes`() {
        val store = GifCollections(dir())
        assertTrue(store.toggleFavourite(gif("a")))
        assertEquals(setOf("a"), store.favouriteIds())
        assertFalse(store.toggleFavourite(gif("a")))
        assertTrue(store.favourites().isEmpty())
    }

    @Test
    fun `favourites and recent GIFs are newest first and survive a reload`() {
        val root = dir()
        val store = GifCollections(root)
        store.toggleFavourite(gif("a"))
        store.toggleFavourite(gif("b"))
        store.recordSent(gif("x"))
        store.recordSent(gif("y"))
        store.recordSent(gif("x"))
        val again = GifCollections(root)
        assertEquals(listOf("b", "a"), again.favourites().map { it.id })
        assertEquals(listOf("x", "y"), again.recents().map { it.id })
        assertEquals(gif("a"), again.favourites().last())
    }

    @Test
    fun `recent GIFs stop at the cap`() {
        val store = GifCollections(dir())
        repeat(GifCollections.MAX_RECENTS + 5) { store.recordSent(gif("g$it")) }
        val recents = store.recents()
        assertEquals(GifCollections.MAX_RECENTS, recents.size)
        assertEquals("g${GifCollections.MAX_RECENTS + 4}", recents.first().id)
    }

    @Test
    fun `a kept copy stands in for the provider, in favourites and in recent`() {
        val root = dir()
        val store = GifCollections(root)
        store.toggleFavourite(kept("a"))
        store.recordSent(kept("a"))
        val download = File(root, "download.gif").apply { writeText("GIF89a") }
        assertTrue(store.keepCopy("a", download))
        assertTrue(store.missingCopies().isEmpty())
        val shown = store.favourites().single()
        assertTrue(shown.fullUrl.startsWith("file://"))
        assertEquals(shown.fullUrl, shown.previewUrl)
        assertEquals(shown, store.recents().single())
        // Sending the copy records the provider's GIF, not the file: once the
        // favourite and its copy are gone, recent still has the GIF.
        store.recordSent(shown)
        store.toggleFavourite(shown)
        assertEquals(listOf(kept("a")), GifCollections(root).recents())
    }

    @Test
    fun `dropping the copies keeps the favourites`() {
        val root = dir()
        val store = GifCollections(root)
        store.toggleFavourite(kept("a"))
        store.keepCopy("a", File(root, "download.gif").apply { writeText("GIF89a") })
        store.dropCopies()
        assertEquals(listOf(kept("a")), store.favourites())
        assertEquals(listOf(kept("a")), store.missingCopies())
        assertEquals(0L, store.copiesSize())
    }

    @Test
    fun `removing a favourite deletes its copy`() {
        val root = dir()
        val store = GifCollections(root)
        store.toggleFavourite(kept("a"))
        assertTrue(store.keepCopy("a", File(root, "download.gif").apply { writeText("GIF89a") }))
        store.toggleFavourite(kept("a"))
        assertEquals(0L, store.copiesSize())
    }

    @Test
    fun `a pack GIF on the phone needs no copy`() {
        val store = GifCollections(dir())
        store.toggleFavourite(gif("p").copy(source = GifSource.OFFLINE, fullUrl = "file:///x.gif"))
        assertTrue(store.missingCopies().isEmpty())
    }

    private fun commons(id: String) = gif(id).copy(
        source = GifSource.COMMONS,
        credit = GifCredit("Someone", "CC BY-SA 4.0", "https://example.com/license", "https://commons.wikimedia.org/wiki/File:$id.gif"),
    )

    @Test
    fun `a favourite waits for the offline GIFs only when asked, and only where that is allowed`() {
        val root = dir()
        val store = GifCollections(root)
        store.toggleFavourite(commons("before"))
        store.toggleFavourite(gif("klipy"), saveOffline = true)
        store.toggleFavourite(commons("new"), saveOffline = true)
        assertEquals(listOf("new"), GifCollections(root).wantedOffline().map { it.id })
        // It gets its file from there, so no second copy is fetched for it,
        // and a KLIPY GIF never gets one.
        assertEquals(listOf("before"), store.missingCopies().map { it.id })
        store.doneOffline("new")
        assertTrue(GifCollections(root).wantedOffline().isEmpty())
        assertEquals(setOf("new", "klipy", "before"), store.favouriteIds())
    }

    @Test
    fun `a favourite taken out, or the setting turned off, ends the wait`() {
        val root = dir()
        val store = GifCollections(root)
        store.toggleFavourite(commons("a"), saveOffline = true)
        assertTrue(store.isWantedOffline("a"))
        store.toggleFavourite(commons("a"))
        assertFalse(store.isWantedOffline("a"))
        store.toggleFavourite(commons("b"), saveOffline = true)
        store.clearWantedOffline()
        assertFalse(GifCollections(root).isWantedOffline("b"))
        assertEquals(setOf("b"), store.favouriteIds())
    }

    @Test
    fun `a GIF among the offline GIFs lends favourites and recent its file`() {
        val root = dir()
        val file = File(root, "000001.webp").apply { writeText("picture") }
        val store = GifCollections(root) { item -> file.takeIf { item.id == "a" } }
        store.toggleFavourite(commons("a"), saveOffline = true)
        store.recordSent(commons("a"))
        assertFalse(store.isWantedOffline("a"))
        assertTrue(store.missingCopies().isEmpty())
        val shown = store.favourites().single()
        assertEquals("file://" + file.absolutePath, shown.fullUrl)
        assertEquals("image/webp", shown.mime)
        assertEquals(shown, store.recents().single())
        // Out of the favourites, recent still has the provider's GIF behind
        // the file, whether it is sent again or made a favourite again.
        store.toggleFavourite(shown)
        val recent = store.recents().single()
        assertTrue(recent.fullUrl.startsWith("file://"))
        assertEquals(commons("a"), store.provided(recent))
        store.recordSent(recent)
        store.toggleFavourite(recent)
        val again = GifCollections(root)
        assertEquals(listOf(commons("a")), again.favourites())
        assertEquals(listOf(commons("a")), again.recents())
    }

    @Test
    fun `an offline favourite goes back to its provider when the offline GIF is removed`() {
        val root = dir()
        val store = GifCollections(root)
        val offline = commons("a").copy(id = "offline:saved-gifs:1", source = GifSource.OFFLINE, fullUrl = "file:///gone.gif")
        store.toggleFavourite(gif("b"))
        store.toggleFavourite(offline)
        store.recordSent(offline)
        store.offlineRemoved(offline.id, commons("a"))
        val again = GifCollections(root)
        assertEquals(listOf(commons("a"), gif("b")), again.favourites())
        assertEquals(listOf(commons("a")), again.recents())
    }

    @Test
    fun `an offline favourite whose provider's GIF is one too just goes`() {
        val store = GifCollections(dir())
        val offline = commons("a").copy(id = "offline:saved-gifs:1", source = GifSource.OFFLINE, fullUrl = "file:///gone.gif")
        store.toggleFavourite(commons("a"))
        store.toggleFavourite(offline)
        store.offlineRemoved(offline.id, commons("a"))
        assertEquals(listOf(commons("a")), store.favourites())
    }

    @Test
    fun `a Commons favourite from before GIFs kept their credit still knows its page`() {
        val root = dir()
        File(root, "collections.json").writeText(
            """
            {"favourites":[
              {"id":"1","fullUrl":"https://upload.wikimedia.org/wikipedia/commons/8/81/Cat.gif?utm_source=x","mime":"image/gif",
               "aspectRatio":1.0,"source":"COMMONS","title":"Cat","creator":"","local":"1.gif"},
              {"id":"2","fullUrl":"https://wiki.example/images/8/81/Cat.gif","source":"COMMONS"}
            ],"recent":[]}
            """.trimIndent(),
        )
        val favourites = GifCollections(root).favourites()
        assertEquals(listOf("1", "2"), favourites.map { it.id })
        assertEquals(GifCredit(pageUrl = "https://commons.wikimedia.org/wiki/File:Cat.gif"), favourites[0].credit)
        assertEquals(null, favourites[1].credit)
    }

    private fun giphy(id: String) = gif(id).copy(id = "giphy_$id", source = GifSource.GIPHY, creator = "someone")

    @Test
    fun `KLIPY and GIPHY favourites never get a copy`() {
        val root = dir()
        val store = GifCollections(root)
        store.toggleFavourite(gif("k"))
        store.toggleFavourite(giphy("g"))
        assertTrue(store.missingCopies().isEmpty())
        assertFalse(store.keepCopy("k", File(root, "download.gif").apply { writeText("GIF89a") }))
        assertEquals(0L, store.copiesSize())
        // A KLIPY GIF keeps its address, which KLIPY allows.
        assertEquals(gif("k"), GifCollections(root).favourites().last())
    }

    @Test
    fun `a GIPHY GIF is kept by its id alone, in favourites and in recent`() {
        val root = dir()
        val store = GifCollections(root)
        store.toggleFavourite(giphy("g"))
        store.recordSent(giphy("r"))
        val bare = GifItem("giphy_g", "", "", "image/gif", 1f, GifSource.GIPHY)
        val again = GifCollections(root)
        assertEquals(listOf(bare), again.favourites())
        assertEquals(listOf(bare.copy(id = "giphy_r")), again.recents())
        assertTrue(GifSaving.needsLookup(again.favourites().single()))
        assertEquals(setOf("giphy_g"), again.favouriteIds())
        // The GIF as GIPHY gave it again is still the same favourite.
        assertFalse(again.toggleFavourite(giphy("g")))
        assertTrue(File(root, "collections.json").readText().contains("giphy_r"))
        assertFalse(File(root, "collections.json").readText().contains("example.com/g"))
    }

    @Test
    fun `what an older version kept of KLIPY and GIPHY is put right as it is read`() {
        val root = dir()
        val copy = File(File(root, "files").apply { mkdirs() }, "k.gif").apply { writeText("GIF89a") }
        File(root, "collections.json").writeText(
            """
            {"favourites":[
              {"id":"k","previewUrl":"https://example.com/k-small.gif","fullUrl":"https://example.com/k.gif","mime":"image/gif",
               "aspectRatio":1.5,"source":"KLIPY","title":"Title k","creator":"","local":"k.gif"},
              {"id":"giphy_g","previewUrl":"https://media.giphy.com/g-small.gif","fullUrl":"https://media.giphy.com/g.gif",
               "source":"GIPHY","title":"G"}
            ],"recent":[
              {"id":"giphy_r","fullUrl":"https://media.giphy.com/r.gif","source":"GIPHY"}
            ]}
            """.trimIndent(),
        )
        val store = GifCollections(root)
        assertEquals(listOf(gif("k"), GifItem("giphy_g", "", "", "image/gif", 1f, GifSource.GIPHY)), store.favourites())
        assertEquals(listOf(GifItem("giphy_r", "", "", "image/gif", 1f, GifSource.GIPHY)), store.recents())
        assertFalse(copy.exists())
        val written = File(root, "collections.json").readText()
        assertFalse(written.contains("giphy.com"))
        assertFalse(written.contains("\"local\""))
    }

    @Test
    fun `a broken file reads as empty lists`() {
        val root = dir()
        File(root, "collections.json").writeText("{not json")
        val store = GifCollections(root)
        assertTrue(store.favourites().isEmpty())
        assertTrue(store.recents().isEmpty())
    }
}
