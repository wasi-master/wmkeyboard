package com.wasimaster.wmkeyboard.core.tools.offlinegif

import android.database.SQLException
import android.database.sqlite.SQLiteDatabase
import com.wasimaster.wmkeyboard.core.tools.GifCredit
import com.wasimaster.wmkeyboard.core.tools.GifItem
import com.wasimaster.wmkeyboard.core.tools.GifSource
import com.wasimaster.wmkeyboard.core.tools.offlinegif.OfflineGifPacks.SaveResult
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.util.Locale
import java.util.concurrent.CancellationException
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowStatFs

/**
 * Importing and searching CleverKeys-format GIF packs.
 *
 * Every fixture is built here from the published format (the manifest's
 * fields, the three tables' columns, the `full/<id / 1000>/<id>.webp` layout),
 * never taken from a real pack.
 */
// Native graphics, so BitmapFactory reads a picture's real size and refuses
// bytes that are not one, as it does on a phone.
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class OfflineGifPacksTest {

    private lateinit var filesDir: File
    private lateinit var work: File

    @Before
    fun setUp() {
        val context = RuntimeEnvironment.getApplication()
        filesDir = File(context.filesDir, "giftest").apply { deleteRecursively(); mkdirs() }
        work = File(context.cacheDir, "giftest").apply { deleteRecursively(); mkdirs() }
        // Robolectric's StatFs reports nothing free unless told otherwise.
        ShadowStatFs.registerStats(File(filesDir, "gif_packs").apply { mkdirs() }, 1_000_000, 1_000_000, 1_000_000)
        OfflineGifPacks.attach(filesDir)
    }

    @After
    fun tearDown() {
        OfflineGifPacks.packs().forEach { OfflineGifPacks.delete(it.id) }
    }

    private data class Row(val id: Long, val text: String, val category: String?, val animated: Boolean)

    private fun pack(id: String, rows: List<Row>, name: String = "Test $id"): File {
        val db = File(work, "$id.db").apply { delete() }
        SQLiteDatabase.openOrCreateDatabase(db, null).use { database ->
            database.execSQL("CREATE TABLE categories (category_id INTEGER PRIMARY KEY, name TEXT, icon TEXT, sort_order INTEGER)")
            database.execSQL(
                "CREATE TABLE gifs (gif_id INTEGER PRIMARY KEY, width INTEGER, height INTEGER, " +
                    "duration_ms INTEGER, file_size INTEGER, pack_id INTEGER, search_text TEXT, created_at INTEGER)",
            )
            database.execSQL("CREATE TABLE gif_category_map (category_id INTEGER, gif_id INTEGER, PRIMARY KEY (category_id, gif_id))")
            val categories = rows.mapNotNull { it.category }.distinct()
            categories.forEachIndexed { index, category ->
                database.execSQL("INSERT INTO categories VALUES (?, ?, '', ?)", arrayOf<Any>(index + 1, category, index + 1))
            }
            for (row in rows) {
                database.execSQL(
                    "INSERT INTO gifs VALUES (?, 200, 100, 0, 0, 0, ?, 0)",
                    arrayOf<Any>(row.id, row.text),
                )
                row.category?.let {
                    database.execSQL(
                        "INSERT INTO gif_category_map VALUES (?, ?)",
                        arrayOf<Any>(categories.indexOf(it) + 1, row.id),
                    )
                }
            }
        }
        val zip = File(work, "$id.zip")
        ZipOutputStream(zip.outputStream()).use { out ->
            out.putNextEntry(ZipEntry("manifest.json"))
            out.write("""{"pack_id":"$id","name":"$name","version":1,"gif_count":${rows.size}}""".toByteArray())
            out.putNextEntry(ZipEntry("pack.db"))
            out.write(db.readBytes())
            for (row in rows) {
                val path = "%03d/%06d.webp".format(row.id / 1000, row.id)
                out.putNextEntry(ZipEntry("thumbs/$path"))
                out.write(byteArrayOf(1, 2, 3))
                if (row.animated) {
                    out.putNextEntry(ZipEntry("full/$path"))
                    out.write(byteArrayOf(4, 5, 6))
                }
            }
        }
        return zip
    }

    @Test
    fun `keeps only the GIFs that have an animated file`() {
        val zip = pack(
            "discord-test",
            listOf(
                Row(1001, "cat happy dance", "Happy", animated = true),
                Row(1002, "dog sad rain", "Sad", animated = true),
                Row(1003, "still only", "Sad", animated = false),
            ),
        )
        assertTrue(ZipFile(zip).use { OfflineGifPacks.isPack(it) })
        val result = OfflineGifPacks.import(filesDir, zip)
        assertTrue(result is OfflineGifPacks.ImportResult.Imported)
        assertEquals(2, (result as OfflineGifPacks.ImportResult.Imported).pack.gifCount)
        assertTrue(OfflineGifPacks.hasPacks)
        assertEquals(listOf(1001L, 1002L), OfflineGifPacks.search("", 10).map { it.id.substringAfterLast(':').toLong() })
    }

    @Test
    fun `a thumbnail-only pack is refused and leaves nothing behind`() {
        val zip = pack("thumbs-test", listOf(Row(5, "wave", null, animated = false)))
        val result = OfflineGifPacks.import(filesDir, zip)
        assertTrue(result is OfflineGifPacks.ImportResult.PreviewsOnly)
        assertFalse(OfflineGifPacks.hasPacks)
        assertEquals(listOf("gif_packs"), filesDir.list()!!.toList())
        assertEquals(0, File(filesDir, "gif_packs").list()!!.size)
    }

    @Test
    fun `search needs every word, or a category name`() {
        OfflineGifPacks.import(
            filesDir,
            pack(
                "discord-search",
                listOf(
                    Row(1, "cat happy dance", "Happy", animated = true),
                    Row(2, "cat sleeping", null, animated = true),
                    Row(3, "dog party", "Happy", animated = true),
                ),
            ),
        )
        assertEquals(listOf(1L, 2L), ids(OfflineGifPacks.search("cat", 10)))
        assertEquals(listOf(1L), ids(OfflineGifPacks.search("Cat DANCE", 10)))
        assertEquals(listOf(1L, 3L), ids(OfflineGifPacks.search("happy", 10)))
        assertEquals(emptyList<Long>(), ids(OfflineGifPacks.search("100%", 10)))
        assertEquals(listOf("happy"), OfflineGifPacks.categories().map { it.term })
    }

    @Test
    fun `results point at the animated file and come from the offline source`() {
        OfflineGifPacks.import(filesDir, pack("discord-files", listOf(Row(42, "wave", null, animated = true))))
        val item = OfflineGifPacks.search("wave", 10).single()
        assertEquals(GifSource.OFFLINE, item.source)
        assertEquals("image/webp", item.mime)
        assertEquals(2f, item.aspectRatio)
        val file = File(java.net.URI(item.fullUrl))
        assertTrue(file.isFile)
        assertEquals(listOf<Byte>(4, 5, 6), file.readBytes().toList())
    }

    @Test
    fun `importing again replaces the pack, and delete removes it`() {
        OfflineGifPacks.import(filesDir, pack("discord-again", listOf(Row(1, "one", null, animated = true))))
        OfflineGifPacks.import(
            filesDir,
            pack("discord-again", listOf(Row(1, "one", null, true), Row(2, "two", null, true)), name = "Renamed"),
        )
        val packs = OfflineGifPacks.packs()
        assertEquals(1, packs.size)
        assertEquals("Renamed", packs.single().name)
        assertEquals(2, packs.single().gifCount)
        OfflineGifPacks.delete("discord-again")
        assertFalse(OfflineGifPacks.hasPacks)
        assertEquals(emptyList<Any>(), OfflineGifPacks.search("", 10))
    }

    @Test
    fun `a zip without a manifest and database is not a pack`() {
        val zip = File(work, "other.zip")
        ZipOutputStream(zip.outputStream()).use { out ->
            out.putNextEntry(ZipEntry("data/en/en_full.txt.gz"))
            out.write(byteArrayOf(1))
        }
        assertFalse(ZipFile(zip).use { OfflineGifPacks.isPack(it) })
        assertEquals(OfflineGifPacks.ImportResult.NotAPack, OfflineGifPacks.import(filesDir, zip))
    }

    /** A 2 x 1 GIF89a: the header is all the import reads of it. */
    private val tinyGif = byteArrayOf(
        0x47, 0x49, 0x46, 0x38, 0x39, 0x61, 0x02, 0x00, 0x01, 0x00, 0x80.toByte(), 0x00, 0x00,
        0x00, 0x00, 0x00, 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(),
        0x2C, 0x00, 0x00, 0x00, 0x00, 0x02, 0x00, 0x01, 0x00, 0x00, 0x02, 0x02, 0x44, 0x01, 0x00, 0x3B,
    )

    private fun pictureZip(name: String, entries: Map<String, ByteArray>): File {
        val zip = File(work, name)
        ZipOutputStream(zip.outputStream()).use { out ->
            for ((entry, bytes) in entries) {
                out.putNextEntry(ZipEntry(entry))
                out.write(bytes)
            }
        }
        return zip
    }

    @Test
    fun `a zip of plain GIF files becomes a pack, with folders as categories`() {
        val zip = pictureZip(
            "Reactions.zip",
            mapOf(
                "Reactions/Happy/cat_dance.gif" to tinyGif,
                "Reactions/Sad/rainyDay.gif" to tinyGif,
                "Reactions/notes.txt" to byteArrayOf(1),
                "Reactions/broken.gif" to byteArrayOf(1, 2, 3),
            ),
        )
        val result = OfflineGifPacks.importImageZip(filesDir, zip, "Reactions")
        assertTrue(result is OfflineGifPacks.ImportResult.Imported)
        val pack = (result as OfflineGifPacks.ImportResult.Imported).pack
        assertEquals("Reactions", pack.name)
        assertEquals(2, pack.gifCount)
        val item = OfflineGifPacks.search("dance", 10).single()
        assertEquals("image/gif", item.mime)
        assertEquals(2f, item.aspectRatio)
        assertTrue(item.fullUrl.endsWith(".gif"))
        assertEquals(tinyGif.toList(), File(java.net.URI(item.fullUrl)).readBytes().toList())
        assertEquals(1, OfflineGifPacks.search("rainy day", 10).size)
        assertEquals(listOf("happy", "sad"), OfflineGifPacks.categories().map { it.term })
    }

    @Test
    fun `loose pictures added to a pack join it`() {
        fun source(name: String) = OfflineGifPacks.ImageSource(name, tinyGif.size.toLong()) { tinyGif.inputStream() }
        OfflineGifPacks.importImages(filesDir, "own-mine", "Mine", listOf(source("one.gif")), append = true)
        val second = OfflineGifPacks.importImages(filesDir, "own-mine", "Mine", listOf(source("two.gif")), append = true)
        assertEquals(1, (second as OfflineGifPacks.ImportResult.Imported).added)
        assertEquals(2, second.pack.gifCount)
        assertEquals(listOf(1L, 2L), ids(OfflineGifPacks.search("", 10)))
    }

    @Test
    fun `only a zip of nothing but GIFs counts outside the GIF screen`() {
        assertTrue(OfflineGifPacks.isImageArchive(listOf("a/", "a/x.gif", "__MACOSX/a/._x.gif", ".DS_Store"), lenient = false))
        assertFalse(OfflineGifPacks.isImageArchive(listOf("x.webp", "title.txt"), lenient = false))
        assertFalse(OfflineGifPacks.isImageArchive(listOf("x.gif", "contents.json"), lenient = false))
        assertTrue(OfflineGifPacks.isImageArchive(listOf("x.webp", "contents.json"), lenient = true))
        assertFalse(OfflineGifPacks.isImageArchive(listOf("x.png"), lenient = true))
    }

    @Test
    fun `a gif in a CleverKeys pack is kept`() {
        val zip = pack("discord-gif", listOf(Row(7, "wave", null, animated = false)))
        val withGif = File(work, "discord-gif-2.zip")
        ZipOutputStream(withGif.outputStream()).use { out ->
            ZipFile(zip).use { source ->
                for (entry in source.entries()) {
                    out.putNextEntry(ZipEntry(entry.name))
                    source.getInputStream(entry).use { it.copyTo(out) }
                }
            }
            out.putNextEntry(ZipEntry("full/000/000007.gif"))
            out.write(tinyGif)
        }
        assertTrue(OfflineGifPacks.import(filesDir, withGif) is OfflineGifPacks.ImportResult.Imported)
        assertEquals("image/gif", OfflineGifPacks.search("wave", 10).single().mime)
    }

    // ---- GIFs saved one at a time (#1640) ----

    private val savedDir get() = File(filesDir, "gif_packs/${OfflineGifPacks.SAVED_PACK_ID}")

    private fun online(id: String, title: String = "Rotating Earth $id") = GifItem(
        id = id,
        previewUrl = "https://example.com/$id-small.gif",
        fullUrl = "https://example.com/$id.gif",
        mime = "image/gif",
        aspectRatio = 1f,
        source = GifSource.COMMONS,
        title = title,
        credit = GifCredit("Someone", "CC BY-SA 4.0", "https://example.com/license", "https://commons.wikimedia.org/wiki/File:$id.gif"),
    )

    private fun download(bytes: ByteArray = tinyGif) = File(work, "download").apply { writeBytes(bytes) }

    private fun save(item: GifItem, file: File = download()) = OfflineGifPacks.saveGif(filesDir, item, file, "Saved GIFs")

    private fun savedCount() = OfflineGifPacks.packs().single { it.id == OfflineGifPacks.SAVED_PACK_ID }.gifCount

    /** Forgets everything read so far, as a new process would. */
    private fun restart() {
        OfflineGifPacks.attach(File(work, "elsewhere"))
        OfflineGifPacks.attach(filesDir)
    }

    private fun leftovers() = filesDir.walk().filter { it.name.endsWith(".part") || it.name.contains("-journal") || it.name.contains("-wal") }.toList()

    @Test
    fun `a saved GIF is found by its title and keeps its credit`() {
        assertFalse(OfflineGifPacks.hasPacks)
        assertEquals(SaveResult.SAVED, save(online("1")))
        assertTrue(OfflineGifPacks.hasPacks)
        restart()
        val pack = OfflineGifPacks.packs().single()
        assertEquals("Saved GIFs", pack.name)
        assertEquals(1, pack.gifCount)
        val item = OfflineGifPacks.search("rotating EARTH", 10).single()
        assertTrue(OfflineGifPacks.isSavedItem(item.id))
        assertEquals(GifSource.OFFLINE, item.source)
        assertEquals("image/gif", item.mime)
        assertEquals(2f, item.aspectRatio)
        assertEquals("Rotating Earth 1", item.title)
        assertEquals(online("1").credit, item.credit)
        assertEquals(tinyGif.toList(), File(java.net.URI(item.fullUrl)).readBytes().toList())
        assertEquals(setOf("commons:1"), OfflineGifPacks.savedKeys())
        assertEquals(item.fullUrl, "file://" + OfflineGifPacks.savedFile(online("1"))!!.absolutePath)
        assertNull(OfflineGifPacks.savedFile(online("2")))
        assertEquals(emptyList<File>(), leftovers())
    }

    @Test
    fun `the same GIF is saved once, and one that may not be saved never is`() {
        assertEquals(SaveResult.SAVED, save(online("1")))
        assertEquals(SaveResult.ALREADY_SAVED, save(online("1", title = "Another title")))
        restart()
        assertEquals(SaveResult.ALREADY_SAVED, save(online("1")))
        assertEquals(1, savedCount())
        assertEquals(1, OfflineGifPacks.search("", 10).size)
        assertEquals(SaveResult.FAILED, save(online("2").copy(source = GifSource.GIPHY)))
        assertEquals(SaveResult.FAILED, save(online("2").copy(credit = null)))
        assertEquals(1, savedCount())
    }

    @Test
    fun `what a saved file is comes from its bytes`() {
        // A lossless WebP, 2 x 1, that its provider called a GIF.
        val webp = byteArrayOf(
            0x52, 0x49, 0x46, 0x46, 0x16, 0x00, 0x00, 0x00, 0x57, 0x45, 0x42, 0x50,
            0x56, 0x50, 0x38, 0x58, 0x0A, 0x00, 0x00, 0x00, 0x02, 0x00, 0x00, 0x00,
            0x01, 0x00, 0x00, 0x00, 0x00, 0x00,
        )
        assertEquals(SaveResult.SAVED, save(online("1"), download(webp)))
        assertEquals("image/webp", OfflineGifPacks.search("", 10).single().mime)
        for (other in listOf("<!DOCTYPE html><html>", "GIF", "\u0000\u0000\u0000\u0018ftypmp42aaaa")) {
            assertEquals(SaveResult.NOT_A_GIF, save(online("2"), download(other.toByteArray())))
        }
        assertEquals(SaveResult.NOT_A_GIF, save(online("2"), File(work, "missing")))
        assertEquals(1, savedCount())
    }

    @Test
    fun `the GIF saved last comes first, beside the packs already there`() {
        OfflineGifPacks.import(filesDir, pack("discord-there", listOf(Row(1, "earth day", null, animated = true))))
        val before = File(filesDir, "gif_packs/discord-there").walk().filter { it.isFile }.associate { it.name to it.readBytes().toList() }
        assertEquals(SaveResult.SAVED, save(online("1")))
        Thread.sleep(5)
        assertEquals(SaveResult.SAVED, save(online("2")))
        val saved = OfflineGifPacks.search("earth", 10).filter { OfflineGifPacks.isSavedItem(it.id) }
        assertEquals(listOf("Rotating Earth 2", "Rotating Earth 1"), saved.map { it.title })
        assertEquals(3, OfflineGifPacks.search("earth", 10).size)
        val after = File(filesDir, "gif_packs/discord-there").walk().filter { it.isFile }.associate { it.name to it.readBytes().toList() }
        assertEquals(before, after)
    }

    @Test
    fun `no space saves nothing and leaves what is there`() {
        assertEquals(SaveResult.SAVED, save(online("1")))
        assertTrue(OfflineGifPacks.roomForGif(filesDir) > 0)
        ShadowStatFs.registerStats(File(filesDir, "gif_packs"), 1_000_000, 10, 10)
        assertEquals(0, OfflineGifPacks.roomForGif(filesDir))
        assertEquals(SaveResult.NO_SPACE, save(online("2")))
        assertEquals(setOf("commons:1"), OfflineGifPacks.savedKeys())
        assertEquals(1, OfflineGifPacks.search("", 10).size)
    }

    @Test
    fun `a save that cannot be written leaves what is there`() {
        assertEquals(SaveResult.SAVED, save(online("1")))
        val database = File(savedDir, "pack.db").readBytes().toList()
        val manifest = File(savedDir, "manifest.json").readText()
        // A folder where the new manifest has to be written.
        val blocked = File(savedDir, "manifest.json.part").apply { mkdirs() }
        assertEquals(SaveResult.FAILED, save(online("2")))
        assertEquals(database, File(savedDir, "pack.db").readBytes().toList())
        assertEquals(manifest, File(savedDir, "manifest.json").readText())
        assertEquals(1, File(savedDir, "full").walk().count { it.isFile })
        restart()
        assertEquals(setOf("commons:1"), OfflineGifPacks.savedKeys())
        blocked.delete()
        assertEquals(SaveResult.SAVED, save(online("2")))
        assertEquals(2, savedCount())
    }

    @Test
    fun `what an interrupted save left behind does no harm`() {
        assertEquals(SaveResult.SAVED, save(online("1")))
        File(savedDir, "pack.db.part").writeText("half a database")
        File(savedDir, "picture.part").writeText("half a picture")
        File(savedDir, "manifest.json.part").writeText("{")
        restart()
        assertEquals(1, OfflineGifPacks.search("", 10).size)
        assertEquals(SaveResult.SAVED, save(online("2")))
        assertEquals(setOf("commons:1", "commons:2"), OfflineGifPacks.savedKeys())
        assertEquals(emptyList<File>(), leftovers())
        // And a first save cut short is not a pack.
        OfflineGifPacks.delete(OfflineGifPacks.SAVED_PACK_ID)
        File(filesDir, "gif_packs/.${OfflineGifPacks.SAVED_PACK_ID}.part/full").mkdirs()
        restart()
        assertFalse(OfflineGifPacks.hasPacks)
        assertEquals(SaveResult.SAVED, save(online("1")))
        assertEquals(1, savedCount())
    }

    @Test
    fun `a broken database is never replaced by an empty one`() {
        assertEquals(SaveResult.SAVED, save(online("1")))
        val broken = ByteArray(4096) { 7 }
        OfflineGifPacks.releaseDatabases()
        // Read already, so it is the save that meets the broken file.
        File(savedDir, "pack.db").writeBytes(broken)
        assertEquals(SaveResult.FAILED, save(online("2")))
        assertEquals(1, File(savedDir, "full").walk().count { it.isFile })
        // Nor is it deleted by the search that cannot read it.
        assertEquals(emptyList<GifItem>(), OfflineGifPacks.search("", 10))
        assertEquals(broken.toList(), File(savedDir, "pack.db").readBytes().toList())
    }

    @Test
    fun `a pack's id can't be a path out of its folder`() {
        val bystander = File(filesDir, "keep.txt").apply { writeText("mine") }
        for (id in listOf("..", ".", ".hidden")) {
            val zip = pack("odd", listOf(Row(1, "wave", null, animated = true))).let { made ->
                val renamed = File(work, "renamed.zip")
                ZipOutputStream(renamed.outputStream()).use { out ->
                    ZipFile(made).use { source ->
                        for (entry in source.entries()) {
                            out.putNextEntry(ZipEntry(entry.name))
                            if (entry.name == "manifest.json") {
                                out.write("""{"pack_id":"$id","name":"Odd","gif_count":1}""".toByteArray())
                            } else {
                                source.getInputStream(entry).use { it.copyTo(out) }
                            }
                        }
                    }
                }
                renamed
            }
            assertEquals(OfflineGifPacks.ImportResult.NotAPack, OfflineGifPacks.import(filesDir, zip))
            OfflineGifPacks.delete(id)
        }
        assertEquals("mine", bystander.readText())
    }

    @Test
    fun `a GIF whose file went missing can be saved again`() {
        assertEquals(SaveResult.SAVED, save(online("1")))
        assertTrue(OfflineGifPacks.savedFile(online("1"))!!.delete())
        assertEquals(SaveResult.SAVED, save(online("1")))
        assertEquals(1, savedCount())
        assertNotNull(OfflineGifPacks.savedFile(online("1")))
    }

    @Test
    fun `a saved GIF can be removed from either side, and the pack goes with the last`() {
        for (id in listOf("1", "2", "3")) assertEquals(SaveResult.SAVED, save(online(id)))
        val file = OfflineGifPacks.savedFile(online("1"))!!
        val first = OfflineGifPacks.removeSaved(online("1"))!!
        assertEquals(online("1"), first.item)
        assertTrue(OfflineGifPacks.isSavedItem(first.itemId))
        assertFalse(file.exists())
        assertNull(OfflineGifPacks.removeSaved(online("1")))
        assertEquals(2, savedCount())
        restart()
        assertEquals("Saved GIFs", OfflineGifPacks.packs().single().name)

        val shown = OfflineGifPacks.search("earth 2", 10).single()
        val second = OfflineGifPacks.removeSaved(shown)!!
        assertEquals(shown.id, second.itemId)
        assertEquals(online("2"), second.item)
        assertEquals(setOf("commons:3"), OfflineGifPacks.savedKeys())

        assertNotNull(OfflineGifPacks.removeSaved(online("3")))
        assertFalse(OfflineGifPacks.hasPacks)
        assertFalse(savedDir.exists())
        assertEquals(emptySet<String>(), OfflineGifPacks.savedKeys())
        // Saved again, it has the id it had; another GIF never gets it.
        assertEquals(SaveResult.SAVED, save(online("4")))
        assertEquals(SaveResult.SAVED, save(online("1")))
        assertEquals(first.itemId, OfflineGifPacks.search("earth 1", 10).single().id)
    }

    @Test
    fun `a saved GIF this version cannot read still counts, shows and can be removed`() {
        for (id in listOf("1", "2", "3")) assertEquals(SaveResult.SAVED, save(online(id)))
        OfflineGifPacks.releaseDatabases()
        SQLiteDatabase.openOrCreateDatabase(File(savedDir, "pack.db"), null).use { db ->
            db.execSQL("UPDATE saved SET item = replace(item, 'COMMONS', 'SOMETHING_NEWER') WHERE origin = 'commons:1'")
            db.execSQL("UPDATE saved SET item = 'not json' WHERE origin = 'commons:2'")
        }
        restart()
        assertEquals(setOf("commons:1", "commons:2", "commons:3"), OfflineGifPacks.savedKeys())
        assertEquals(SaveResult.ALREADY_SAVED, save(online("1")))
        // The only one it can read goes; the two it cannot stay.
        assertEquals(online("3"), OfflineGifPacks.removeSaved(online("3"))!!.item)
        assertEquals(2, savedCount())
        val shown = OfflineGifPacks.search("", 10)
        assertEquals(2, shown.count { File(java.net.URI(it.fullUrl)).isFile })
        assertNull(OfflineGifPacks.removeSaved(shown[0])!!.item)
        assertEquals(1, savedCount())
        assertNotNull(OfflineGifPacks.removeSaved(shown[1]))
        assertFalse(savedDir.exists())
    }

    @Test
    fun `no import can replace the saved GIFs`() {
        assertEquals(SaveResult.SAVED, save(online("1")))
        val same = pack(OfflineGifPacks.SAVED_PACK_ID, listOf(Row(1, "other", null, animated = true)))
        assertEquals(OfflineGifPacks.ImportResult.NotAPack, OfflineGifPacks.import(filesDir, same))
        val picture = OfflineGifPacks.ImageSource("one.gif", tinyGif.size.toLong()) { tinyGif.inputStream() }
        for (append in listOf(true, false)) {
            assertEquals(
                OfflineGifPacks.ImportResult.NotAPack,
                OfflineGifPacks.importImages(filesDir, OfflineGifPacks.SAVED_PACK_ID, "Mine", listOf(picture), append),
            )
        }
        assertFalse(OfflineGifPacks.ownPackId(OfflineGifPacks.SAVED_PACK_ID) == OfflineGifPacks.SAVED_PACK_ID)
        assertEquals(setOf("commons:1"), OfflineGifPacks.savedKeys())
        assertEquals(1, savedCount())
    }

    // ---- GIFs made from videos (#1652) ----

    private val ownDir get() = File(filesDir, "gif_packs/picked-gifs")

    private fun addGif(
        title: String,
        bytes: Long = tinyGif.size.toLong(),
        id: String = "picked-gifs",
        write: (OutputStream) -> Unit = { it.write(tinyGif) },
    ) = OfflineGifPacks.addGif(filesDir, id, "My GIFs", OfflineGifPacks.NewGif(title, bytes, 1_200, write))

    private fun pickGif(name: String) = OfflineGifPacks.importImages(
        filesDir,
        "picked-gifs",
        "My GIFs",
        listOf(OfflineGifPacks.ImageSource(name, tinyGif.size.toLong()) { tinyGif.inputStream() }),
        append = true,
    )

    /** Every GIF listed, by its title, with its file there and whole. */
    private fun listed() = OfflineGifPacks.search("", 10).map { item ->
        assertEquals(tinyGif.toList(), File(java.net.URI(item.fullUrl)).readBytes().toList())
        item.title
    }

    private fun ownFiles() = ownDir.walk().filter { it.isFile }.associate { it.name to it.readBytes().toList() }

    @Test
    fun `a made GIF joins the pictures that were picked, and they still join it`() {
        pickGif("one.gif")
        val result = addGif("VID_20261130 catJump") as OfflineGifPacks.ImportResult.Imported
        assertEquals(1, result.added)
        assertEquals(2, result.pack.gifCount)
        restart()
        val item = OfflineGifPacks.search("cat jump", 10).single()
        assertEquals("image/gif", item.mime)
        assertEquals(2f, item.aspectRatio)
        assertEquals(1, (pickGif("three.gif") as OfflineGifPacks.ImportResult.Imported).added)
        assertEquals(listOf("one", "vid 20261130 cat jump", "three"), listed())
        assertEquals(3, OfflineGifPacks.packs().single().gifCount)
        assertEquals(emptyList<File>(), leftovers())
    }

    @Test
    fun `the first made GIF makes the pack`() {
        val result = addGif("cat") as OfflineGifPacks.ImportResult.Imported
        assertEquals("My GIFs", result.pack.name)
        assertEquals(1, result.pack.gifCount)
        restart()
        assertEquals(listOf("cat"), listed())
        assertEquals(emptyList<File>(), leftovers())
        assertEquals(listOf("picked-gifs"), File(filesDir, "gif_packs").list()!!.toList())
    }

    @Test
    fun `one cancelled halfway adds nothing`() {
        fun cancelled() = assertThrows(CancellationException::class.java) {
            addGif("cat") { out ->
                out.write(tinyGif, 0, 10)
                throw CancellationException()
            }
        }
        cancelled()
        assertFalse(OfflineGifPacks.hasPacks)
        assertEquals(0, File(filesDir, "gif_packs").list()!!.size)

        pickGif("one.gif")
        OfflineGifPacks.releaseDatabases()
        val before = ownFiles()
        cancelled()
        assertEquals(before, ownFiles())
        assertEquals(listOf("one"), listed())
    }

    @Test
    fun `one that is cut short or no GIF is refused`() {
        pickGif("one.gif")
        val none = OfflineGifPacks.ImportResult.NoPictures
        assertEquals(none, addGif("cat", bytes = tinyGif.size + 1L))
        assertEquals(none, addGif("cat", bytes = 20) { it.write(ByteArray(20)) })
        assertEquals(none, addGif("cat", bytes = 0) {})
        assertEquals(listOf("one"), listed())
        assertEquals(1, OfflineGifPacks.packs().single().gifCount)
        assertEquals(emptyList<File>(), leftovers())
    }

    @Test
    fun `one there is no room for is not written at all`() {
        pickGif("one.gif")
        ShadowStatFs.registerStats(File(filesDir, "gif_packs"), 1_000_000, 10, 10)
        assertEquals(OfflineGifPacks.ImportResult.NoSpace, addGif("cat") { throw IOException("written") })
        assertEquals(listOf("one"), listed())
    }

    @Test
    fun `one that cannot be finished leaves the pack as it was`() {
        pickGif("one.gif")
        // A folder, with something in it, where the new manifest has to be written.
        val blocked = File(ownDir, "manifest.json.part/in the way").apply { mkdirs() }
        assertThrows(IOException::class.java) { addGif("cat") }
        assertEquals(1, File(ownDir, "full").walk().count { it.isFile })
        assertFalse(File(ownDir, "picture.part").exists())
        blocked.parentFile!!.deleteRecursively()
        restart()
        assertEquals(listOf("one"), listed())
        assertEquals(1, OfflineGifPacks.packs().single().gifCount)
        addGif("cat")
        assertEquals(listOf("one", "cat"), listed())
    }

    @Test
    fun `what is left when the app closes goes the next time it runs`() {
        pickGif("one.gif")
        OfflineGifPacks.releaseDatabases()
        File(ownDir, "picture.part").writeText("half a GIF")
        File(ownDir, "manifest.json.part").writeText("{")
        File(filesDir, "gif_packs/.picked-gifs.new.part/full").mkdirs()
        // A picture in the next GIF's place that was never listed.
        File(ownDir, "full/000/000002.webp").writeText("half a picture")
        restart()
        assertEquals(emptyList<File>(), leftovers())
        assertEquals(listOf("one"), listed())
        addGif("cat")
        assertEquals(listOf("one", "cat"), listed())
        assertEquals("image/gif", OfflineGifPacks.search("cat", 10).single().mime)
    }

    @Test
    fun `a pack named like an unfinished one stays`() {
        val id = OfflineGifPacks.ownPackId("cats.new.part")
        assertEquals("own-cats.new.part", id)
        OfflineGifPacks.importImages(
            filesDir, id, "cats.new.part",
            listOf(OfflineGifPacks.ImageSource("one.gif", tinyGif.size.toLong()) { tinyGif.inputStream() }),
        )
        restart()
        assertEquals(listOf(id), OfflineGifPacks.packs().map { it.id })
        assertEquals(listOf("one"), listed())
    }

    @Test
    fun `a pack whose manifest was lost gets it back, with its GIFs`() {
        pickGif("one.gif")
        assertTrue(File(ownDir, "manifest.json").delete())
        restart()
        assertFalse(OfflineGifPacks.hasPacks)
        addGif("cat")
        assertEquals(listOf("one", "cat"), listed())
        assertEquals(2, OfflineGifPacks.packs().single().gifCount)
    }

    @Test
    fun `adding never replaces a broken database, and never adds to the saved GIFs`() {
        pickGif("one.gif")
        OfflineGifPacks.releaseDatabases()
        val broken = ByteArray(4096) { 7 }
        File(ownDir, "pack.db").writeBytes(broken)
        assertThrows(SQLException::class.java) { addGif("cat") }
        assertEquals(broken.toList(), File(ownDir, "pack.db").readBytes().toList())
        assertEquals(1, File(ownDir, "full").walk().count { it.isFile })

        assertEquals(SaveResult.SAVED, save(online("1")))
        assertEquals(OfflineGifPacks.ImportResult.NotAPack, addGif("cat", id = OfflineGifPacks.SAVED_PACK_ID))
        assertEquals(OfflineGifPacks.ImportResult.NotAPack, addGif("cat", id = ".."))
        assertEquals(1, savedCount())
    }

    @Test
    fun `a pack's files are found whatever the phone's language counts in`() {
        val zip = pack("discord-digits", listOf(Row(1042, "wave", null, animated = true)))
        val arabic = Locale.forLanguageTag("ar-EG-u-nu-arab")
        val before = Locale.getDefault()
        try {
            Locale.setDefault(arabic)
            OfflineGifPacks.import(filesDir, zip)
            assertEquals(SaveResult.SAVED, save(online("1")))
            Locale.setDefault(Locale.ENGLISH)
            restart()
            assertEquals(2, OfflineGifPacks.search("", 10).count { File(java.net.URI(it.fullUrl)).isFile })

            // Imported before names were in plain digits, a pack still shows in the language it was imported in.
            val plain = File(filesDir, "gif_packs/discord-digits/full/001/001042.webp")
            val localised = File(filesDir, "gif_packs/discord-digits/full/%03d/%06d.webp".format(arabic, 1, 1042))
            assertFalse(plain == localised)
            localised.parentFile!!.mkdirs()
            assertTrue(plain.renameTo(localised))
            Locale.setDefault(arabic)
            assertEquals("file://" + localised.absolutePath, OfflineGifPacks.search("wave", 10).single().fullUrl)
        } finally {
            Locale.setDefault(before)
        }
    }

    private fun ids(items: List<com.wasimaster.wmkeyboard.core.tools.GifItem>) =
        items.map { it.id.substringAfterLast(':').toLong() }
}
