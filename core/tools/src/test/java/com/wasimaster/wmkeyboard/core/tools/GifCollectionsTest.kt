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
        store.toggleFavourite(gif("a"))
        store.recordSent(gif("a"))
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
        assertEquals(listOf(gif("a")), GifCollections(root).recents())
    }

    @Test
    fun `dropping the copies keeps the favourites`() {
        val root = dir()
        val store = GifCollections(root)
        store.toggleFavourite(gif("a"))
        store.keepCopy("a", File(root, "download.gif").apply { writeText("GIF89a") })
        store.dropCopies()
        assertEquals(listOf(gif("a")), store.favourites())
        assertEquals(listOf(gif("a")), store.missingCopies())
        assertEquals(0L, store.copiesSize())
    }

    @Test
    fun `removing a favourite deletes its copy`() {
        val root = dir()
        val store = GifCollections(root)
        store.toggleFavourite(gif("a"))
        store.keepCopy("a", File(root, "download.gif").apply { writeText("GIF89a") })
        store.toggleFavourite(gif("a"))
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
        // It gets its file from there, so no second copy is fetched for it.
        assertEquals(listOf("klipy", "before"), store.missingCopies().map { it.id })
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

    @Test
    fun `a broken file reads as empty lists`() {
        val root = dir()
        File(root, "collections.json").writeText("{not json")
        val store = GifCollections(root)
        assertTrue(store.favourites().isEmpty())
        assertTrue(store.recents().isEmpty())
    }
}
