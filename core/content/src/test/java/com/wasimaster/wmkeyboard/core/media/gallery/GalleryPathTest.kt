package com.wasimaster.wmkeyboard.core.media.gallery

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** When the gallery's details show a path, and when they show none (#1658). */
class GalleryPathTest {

    private val photo = "/storage/emulated/0/DCIM/Camera/IMG_1.jpg"
    private val camera = GalleryPath.Row(photo, "DCIM/Camera/", "IMG_1.jpg", "/storage/emulated/0")

    private fun known(row: GalleryPath.Row, vararg files: String) = GalleryPath.known(row) { it in files }

    @Test
    fun `the stored path is shown when the row agrees and the file is there`() {
        assertEquals(photo, known(camera, photo))
        val card = "/storage/1A2B-3C4D/Pictures/a b.png"
        assertEquals(card, known(GalleryPath.Row(card, "Pictures/", "a b.png", "/storage/1A2B-3C4D"), card))
        // Another profile's storage, which the volume list does not name.
        val clone = "/storage/emulated/999/DCIM/x.jpg"
        assertEquals(clone, known(GalleryPath.Row(clone, "DCIM/", "x.jpg", "/storage/emulated/0"), clone))
    }

    @Test
    fun `a file that is gone has no path`() {
        assertNull(known(camera))
        assertNull(known(camera.copy(data = null)))
    }

    @Test
    fun `a stored path its row disagrees with is not shown, and none is made up instead`() {
        assertNull(known(camera.copy(relativePath = "Pictures/"), photo, "/storage/emulated/0/Pictures/IMG_1.jpg"))
        assertNull(known(camera.copy(name = "IMG_2.jpg"), photo, "/storage/emulated/0/DCIM/Camera/IMG_2.jpg"))
        // The end of a name is not the name.
        val other = "/storage/emulated/0/my1.jpg"
        assertNull(known(GalleryPath.Row(other, "/", "1.jpg", null), other))
    }

    @Test
    fun `with nothing stored, a path is built and has to be there`() {
        assertEquals(photo, known(camera.copy(data = null), photo))
        val spelled = camera.copy(data = " ", relativePath = "/DCIM/Camera", volumeRoot = "/storage/emulated/0/")
        assertEquals(photo, known(spelled, photo))
        // The top of an SD card.
        val top = "/storage/1A2B-3C4D/1.png"
        assertEquals(top, known(GalleryPath.Row(null, "/", "1.png", "/storage/1A2B-3C4D"), top))
    }

    @Test
    fun `with nothing stored, a missing part means no path`() {
        val anything: (String) -> Boolean? = { true }
        val row = camera.copy(data = null)
        assertNull(GalleryPath.known(row.copy(volumeRoot = null), anything))
        assertNull(GalleryPath.known(row.copy(volumeRoot = "/"), anything))
        assertNull(GalleryPath.known(row.copy(relativePath = null), anything))
        assertNull(GalleryPath.known(row.copy(relativePath = ""), anything))
        assertNull(GalleryPath.known(row.copy(name = null), anything))
        assertNull(GalleryPath.known(row.copy(name = ""), anything))
    }

    @Test
    fun `before Android 10 the stored path is all there is`() {
        val row = GalleryPath.Row(photo, null, null, null)
        assertEquals(photo, known(row, photo))
        assertNull(known(row))
    }

    @Test
    fun `where the keyboard cannot look, the row has to vouch for the whole path`() {
        val unseen: (String) -> Boolean? = { null }
        assertEquals(photo, GalleryPath.known(camera, unseen))
        assertNull(GalleryPath.known(camera.copy(relativePath = null), unseen))
        assertNull(GalleryPath.known(camera.copy(data = null), unseen))
    }

    @Test
    fun `only a plain full path is a path`() {
        val anything: (String) -> Boolean? = { true }
        val odd = listOf(
            "content://media/external/1",
            "DCIM/1.jpg",
            "/storage/emulated/0/",
            "/storage/../data/1.jpg",
            "/storage/./1.jpg",
        )
        for (path in odd) assertNull(path, GalleryPath.known(GalleryPath.Row(path, null, null, null), anything))
        assertNull(GalleryPath.known(camera.copy(data = null, relativePath = "DCIM/../"), anything))
        // Two dots in a name are only a name.
        val dots = "/storage/emulated/0/a..b/c...jpg"
        assertEquals(dots, GalleryPath.known(GalleryPath.Row(dots, null, null, null), anything))
    }
}
