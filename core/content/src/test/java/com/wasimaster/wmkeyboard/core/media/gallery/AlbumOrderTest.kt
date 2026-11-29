package com.wasimaster.wmkeyboard.core.media.gallery

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The gallery's album list: its sorts, its search, and the date a folder is sorted by (#1638). */
class AlbumOrderTest {

    private fun folder(name: String, modified: Long = 0, path: String = "", id: String = name) =
        GalleryAlbum(AlbumKind.BUCKET, id, name, 1, null, path = path, modifiedSec = modified)

    private fun immich(name: String, modified: Long = 0) =
        GalleryAlbum(AlbumKind.IMMICH_ALBUM, name, name, 1, null, modifiedSec = modified)

    private val recents = GalleryAlbum.of(AlbumKind.RECENTS)
    private val camera = GalleryAlbum.of(AlbumKind.CAMERA)
    private val timeline = GalleryAlbum.of(AlbumKind.IMMICH)

    private fun shown(
        albums: List<GalleryAlbum>,
        sort: AlbumSort,
        query: String = "",
        locale: Locale = Locale.ENGLISH,
        names: List<String> = albums.map { it.name ?: it.kind.name },
    ): List<String> = AlbumOrder.shown(albums, names, sort, query, AlbumOrder.collator(locale)).map { it.name ?: it.kind.name }

    @Test
    fun `the default order is the list's own`() {
        val albums = listOf(recents, folder("Zoo", 1), folder("apple", 9), timeline, immich("b", 1), immich("a", 2))
        assertEquals(albums.map { it.name ?: it.kind.name }, shown(albums, AlbumSort.DEFAULT))
        assertEquals(AlbumSort.DEFAULT, AlbumSort.entries.first())
    }

    @Test
    fun `sorting moves folders and Immich albums, each in their own part of the list`() {
        val albums = listOf(
            recents, camera, folder("Zoo", 5), folder("apple", 1), folder("Map", 9), timeline, immich("b", 3), immich("A", 8),
        )
        assertEquals(
            listOf("RECENTS", "CAMERA", "apple", "Map", "Zoo", "IMMICH", "A", "b"),
            shown(albums, AlbumSort.NAME),
        )
        assertEquals(
            listOf("RECENTS", "CAMERA", "Map", "Zoo", "apple", "IMMICH", "A", "b"),
            shown(albums, AlbumSort.DATE),
        )
    }

    @Test
    fun `names sort by the language's own alphabet, whatever their case`() {
        val albums = listOf("Zebra", "Äpple", "apple", "Öl").map { folder(it) }
        assertEquals(listOf("apple", "Äpple", "Öl", "Zebra"), shown(albums, AlbumSort.NAME, locale = Locale.GERMAN))
        // In Swedish ä and ö are letters of their own, after z.
        assertEquals(listOf("apple", "Zebra", "Äpple", "Öl"), shown(albums, AlbumSort.NAME, locale = Locale.forLanguageTag("sv")))
    }

    @Test
    fun `the order is the same whichever order the albums come in`() {
        val albums = listOf(
            folder("Camera", 5, "DCIM/Camera", "1"), folder("camera", 5, "Pictures/camera", "2"),
            folder("Camera", 5, "Backup/Camera", "3"), folder("Camera", 5, "Backup/Camera", "0"),
        )
        for (sort in listOf(AlbumSort.NAME, AlbumSort.DATE)) {
            for (given in listOf(albums, albums.reversed(), albums.drop(2) + albums.take(2))) {
                val ids = AlbumOrder.shown(given, given.map { it.name.orEmpty() }, sort, "", AlbumOrder.collator(Locale.ENGLISH))
                    .map { it.id }
                assertEquals(listOf("0", "3", "1", "2"), ids)
            }
        }
    }

    @Test
    fun `an album without a date comes last by date`() {
        assertEquals(
            listOf("new", "old", "none"),
            shown(listOf(folder("none", 0), folder("old", 10), folder("new", 20)), AlbumSort.DATE),
        )
    }

    @Test
    fun `the search goes by the names on screen and keeps the order`() {
        val albums = listOf(recents, camera, folder("Camera uploads", 1), folder("WhatsApp Images", 2), folder("camera old", 3))
        val names = listOf("Récents", "Kamera", "Camera uploads", "WhatsApp Images", "camera old")
        assertEquals(listOf("CAMERA"), shown(albums, AlbumSort.DEFAULT, "kam", names = names))
        assertEquals(listOf("RECENTS"), shown(albums, AlbumSort.DATE, "RÉC", names = names))
        assertEquals(listOf("camera old", "Camera uploads"), shown(albums, AlbumSort.DATE, "camera", names = names))
        assertEquals(listOf("WhatsApp Images"), shown(albums, AlbumSort.NAME, "images what", names = names))
        assertEquals(emptyList<String>(), shown(albums, AlbumSort.NAME, "zzz", names = names))
    }

    @Test
    fun `sorting is offered when it could change something`() {
        assertFalse(AlbumOrder.sortable(listOf(recents, camera, timeline)))
        assertFalse(AlbumOrder.sortable(listOf(recents, folder("a"), timeline, immich("b"))))
        assertTrue(AlbumOrder.sortable(listOf(recents, folder("a"), folder("b"))))
        assertTrue(AlbumOrder.sortable(listOf(timeline, immich("a"), immich("b"))))
    }

    @Test
    fun `a folder's date is the newest change to anything listed in it`() {
        val tally = AlbumTally()
        fun add(bucket: String, modified: Long) =
            tally.add(AlbumTally.Row(1, GalleryKind.IMAGE, bucket, bucket, "Pictures/$bucket/x.jpg", false, false, modified))
        // Rows come by the date a photo was taken, which says nothing of when the file changed.
        add("a", 10)
        add("a", 30)
        add("a", 20)
        add("b", 5)
        val dates = tally.albums(videos = true).filter { it.kind == AlbumKind.BUCKET }.associate { it.id to it.modifiedSec }
        assertEquals(mapOf("a" to 30L, "b" to 5L), dates)
    }
}
