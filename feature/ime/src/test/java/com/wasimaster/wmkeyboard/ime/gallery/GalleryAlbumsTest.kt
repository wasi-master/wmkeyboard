package com.wasimaster.wmkeyboard.ime.gallery

import com.wasimaster.wmkeyboard.core.media.gallery.AlbumKind
import com.wasimaster.wmkeyboard.core.media.gallery.GalleryAlbum
import com.wasimaster.wmkeyboard.core.media.gallery.GalleryItem
import com.wasimaster.wmkeyboard.core.media.gallery.GalleryKind
import com.wasimaster.wmkeyboard.core.media.gallery.GalleryStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which album the gallery opens on, and whose photos are under its name. */
class GalleryAlbumsTest {

    private val camera = GalleryAlbum(AlbumKind.BUCKET, "7", "Camera", 3, null)
    private val server = GalleryAlbum.of(AlbumKind.IMMICH)
    private val albums = listOf(GalleryAlbum.Recents.copy(count = 9), camera)

    private val photo = GalleryItem(
        id = 1, mime = "image/jpeg", kind = GalleryKind.IMAGE, name = "a.jpg", width = 1, height = 1, orientation = 0,
        size = 1, durationMs = 0, dateMs = 0, bucketId = "b", bucketName = "B", favorite = false,
    )

    /** Recents, with its first page in before the albums were read. */
    private val recents = GalleryUi(access = GalleryStore.Access.FULL, items = listOf(photo), endReached = true)

    @Test
    fun `going to the remembered album leaves the rows of Recents behind`() {
        val ui = recents.withAlbums(albums, remote = null, remembered = camera.key)
        assertEquals(camera, ui.album)
        assertEquals(albums, ui.albums)
        assertTrue(ui.items.isEmpty())
        assertFalse(ui.endReached)
    }

    @Test
    fun `an album that did not change keeps its rows and takes its new count`() {
        for (remembered in listOf(null, GalleryAlbum.Recents.key, "bucket:gone")) {
            val ui = recents.withAlbums(albums, remote = null, remembered = remembered)
            assertEquals(9, ui.album.count)
            assertEquals(listOf(photo), ui.items)
        }
    }

    @Test
    fun `a search or an open photo is not taken to another album`() {
        val searching = recents.copy(search = GallerySearch("cat"))
        assertEquals(GalleryAlbum.Recents.key, searching.withAlbums(albums, null, camera.key).album.key)
        val viewing = recents.copy(viewer = ViewerUi(fromSelection = false, index = 0))
        val ui = viewing.withAlbums(albums, null, camera.key)
        assertEquals(GalleryAlbum.Recents.key, ui.album.key)
        assertEquals(listOf(photo), ui.items)
    }

    @Test
    fun `without the phone's photos the server's first album shows, over a search's hits too`() {
        val none = recents.copy(access = GalleryStore.Access.NONE)
        val ui = none.withAlbums(listOf(server), remote = server, remembered = null)
        assertEquals(server, ui.album)
        assertTrue(ui.items.isEmpty())
        val hits = none.copy(search = GallerySearch("cat", showing = true)).withAlbums(listOf(server), server, null)
        assertEquals(server, hits.album)
        assertEquals(listOf(photo), hits.items)
    }

    @Test
    fun `with remembering off the panel opens on Recents, whatever it was left on`() {
        val left = recents.copy(album = camera)
        assertEquals(left, left.openedAt(remember = true))
        val ui = left.openedAt(remember = false)
        assertEquals(GalleryAlbum.Recents.key, ui.album.key)
        assertTrue(ui.items.isEmpty())
        // On Recents already, its rows stay while the fresh page loads.
        assertEquals(recents, recents.openedAt(remember = false))
    }
}
