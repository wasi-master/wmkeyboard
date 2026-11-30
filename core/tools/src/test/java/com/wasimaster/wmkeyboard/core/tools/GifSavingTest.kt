package com.wasimaster.wmkeyboard.core.tools

import com.wasimaster.wmkeyboard.core.tools.offlinegif.OfflineGifPacks
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which GIFs the long-press menu can save among the offline GIFs (#1640). */
class GifSavingTest {

    private fun gif(source: GifSource, page: String = "https://commons.wikimedia.org/wiki/File:Cat.gif") = GifItem(
        id = "7",
        previewUrl = "https://example.com/small.gif",
        fullUrl = "https://example.com/full.gif",
        mime = "image/gif",
        aspectRatio = 1.25f,
        source = source,
        title = "Cat \"dance\"",
        credit = GifCredit("Someone", "CC BY 4.0", "https://example.com/license", page),
    )

    @Test
    fun `only a file on Wikimedia Commons itself can be saved`() {
        assertEquals("commons:7", GifSaving.key(gif(GifSource.COMMONS)))
        for (source in GifSource.entries - GifSource.COMMONS) assertNull(source.name, GifSaving.key(gif(source)))
        assertNull(GifSaving.key(gif(GifSource.COMMONS, page = "https://wiki.example/wiki/File:Cat.gif")))
        assertNull(GifSaving.key(gif(GifSource.COMMONS, page = "https://commons.wikimedia.org.example/wiki/File:Cat.gif")))
        assertNull(GifSaving.key(gif(GifSource.COMMONS).copy(credit = null)))
    }

    @Test
    fun `the menu adds, or removes what is saved, and offers nothing it cannot do`() {
        val commons = gif(GifSource.COMMONS)
        assertEquals(OfflineGifAction.ADD, GifSaving.action(commons, emptySet(), online = true))
        assertEquals(OfflineGifAction.REMOVE, GifSaving.action(commons, setOf("commons:7"), online = true))
        // A build that can never go online can still remove one.
        assertNull(GifSaving.action(commons, emptySet(), online = false))
        assertEquals(OfflineGifAction.REMOVE, GifSaving.action(commons, setOf("commons:7"), online = false))
        assertNull(GifSaving.action(gif(GifSource.KLIPY), setOf("commons:7"), online = true))
        assertNull(GifSaving.action(gif(GifSource.GIPHY), emptySet(), online = true))
        // The keyboard's own pack, but not a pack that was imported.
        val offline = gif(GifSource.OFFLINE)
        val own = offline.copy(id = "offline:${OfflineGifPacks.SAVED_PACK_ID}:12")
        assertEquals(OfflineGifAction.REMOVE, GifSaving.action(own, emptySet(), online = true))
        assertNull(GifSaving.action(offline.copy(id = "offline:discord:12"), emptySet(), online = true))
        assertNull(GifSaving.action(offline.copy(id = "offline:${OfflineGifPacks.SAVED_PACK_ID}-2:12"), emptySet(), online = true))
    }

    @Test
    fun `the page of a Commons file comes from its address`() {
        val files = "https://upload.wikimedia.org/wikipedia/commons/"
        assertEquals("https://commons.wikimedia.org/wiki/File:Thai_cat_%286%29.gif", GifSaving.commonsPage(files + "b/b8/Thai_cat_%286%29.gif?utm_source=x"))
        assertNull(GifSaving.commonsPage(files + "thumb/b/b8/Cat.gif/320px-Cat.gif"))
        assertNull(GifSaving.commonsPage("https://upload.wikimedia.org/wikipedia/en/b/b8/Cat.gif"))
        assertNull(GifSaving.commonsPage("b/b8/Cat.gif"))
        assertNull(GifSaving.commonsPage("file:///data/b/b8/Cat.gif"))
    }

    @Test
    fun `an item reads back as it was written`() {
        for (item in listOf(gif(GifSource.COMMONS), gif(GifSource.GIPHY).copy(creator = "someone", credit = null))) {
            assertEquals(item, GifItemJson.read(JsonObject(GifItemJson.write(item))))
        }
        assertNull(GifItemJson.read(JsonObject(mapOf("id" to JsonPrimitive("1")))))
        val unknown = GifItemJson.write(gif(GifSource.KLIPY)) + ("source" to JsonPrimitive("SOMETHING_NEWER"))
        assertNull(GifItemJson.read(JsonObject(unknown)))
        assertTrue(GifItemJson.write(gif(GifSource.KLIPY).copy(credit = null)).keys.none { it == "pageUrl" })
    }
}
