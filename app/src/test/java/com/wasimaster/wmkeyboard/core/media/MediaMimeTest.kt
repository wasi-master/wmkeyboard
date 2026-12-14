package com.wasimaster.wmkeyboard.core.media

import com.wasimaster.wmkeyboard.core.settings.MediaSendMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Which type a sticker is offered under, and when an animated one gives up on
 * being a WebP.
 *
 * The second half is what device testing decided: WhatsApp played an animated
 * WebP sent under its sticker type, while Messenger and Telegram both accepted
 * `image/webp` and showed one frame. Nothing a field advertises tells those
 * two kinds of app apart, so the rule goes by the one type that is a promise.
 */
class MediaMimeTest {

    @Test
    fun `a type that only says a file is worth looking into`() {
        for (vague in listOf("application/octet-stream", "Application/Octet-Stream; charset=binary", "*/*", "image/*", "")) {
            assertTrue(vague, MediaMime.isUnspecific(vague))
        }
        for (stated in listOf("image/png", "application/pdf", "video/mp4", "text/plain")) {
            assertFalse(stated, MediaMime.isUnspecific(stated))
        }
    }

    @Test
    fun `a picture is told from the few bytes that are read`() {
        val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A) + ByteArray(8)
        assertEquals(MediaMime.SNIFF_BYTES, png.size)
        assertEquals(MediaMime.PNG, MetadataStrip.sniff(png)?.mime)
        assertNull(MetadataStrip.sniff(ByteArray(MediaMime.SNIFF_BYTES)))
    }

    @Test
    fun `a WebP sent as a sticker offers WhatsApp's type first and the plain one second`() {
        assertEquals(
            listOf(MediaMime.WHATSAPP_STICKER, MediaMime.WEBP),
            MediaMime.candidates(MediaMime.WEBP, MediaSendMode.STICKER),
        )
        assertEquals(listOf(MediaMime.WEBP), MediaMime.candidates(MediaMime.WEBP, MediaSendMode.IMAGE))
        assertEquals(listOf(MediaMime.GIF), MediaMime.candidates(MediaMime.GIF, MediaSendMode.STICKER))
    }

    /** [MediaMime.choose] for a sticker; the platform's wildcard match is a stub off Android. */
    private fun chooseSticker(vararg accepted: String): String? =
        MediaMime.choose(MediaMime.WEBP, MediaSendMode.STICKER, accepted.toList()) { mime ->
            accepted.any { it == mime || it.endsWith("/*") && mime.startsWith(it.removeSuffix("*")) }
        }

    @Test
    fun `Telegram's wildcard is not WhatsApp's sticker type, so an animated sticker is a GIF there`() {
        // What Telegram 13.3.1 lists.
        val chosen = chooseSticker("image/gif", "image/*", "image/jpg", "image/png", "image/webp")
        assertEquals(MediaMime.WEBP, chosen)
        assertTrue(MediaMime.animatedGoesAsGif(chosen, fieldTakesGif = true))
    }

    @Test
    fun `WhatsApp names its sticker type and gets it`() {
        val chosen = chooseSticker(
            "image/gif", "video/x.looping_mp4", "image/jpeg", "image/jpg", "image/png", "image/webp.wasticker",
        )
        assertEquals(MediaMime.WHATSAPP_STICKER, chosen)
        assertFalse(MediaMime.animatedGoesAsGif(chosen, fieldTakesGif = true))
    }

    @Test
    fun `a field that names neither type goes by the order of preference`() {
        assertEquals(MediaMime.WHATSAPP_STICKER, chooseSticker("image/*"))
        assertEquals(MediaMime.WEBP, chooseSticker("image/gif", "image/webp"))
        assertNull(chooseSticker("image/gif", "image/png"))
    }

    @Test
    fun `under WhatsApp's sticker type an animated sticker stays a WebP`() {
        assertFalse(MediaMime.animatedGoesAsGif(MediaMime.WHATSAPP_STICKER, fieldTakesGif = true))
    }

    @Test
    fun `a field that only lists plain WebP gets a GIF, because listing it is not playing it`() {
        assertTrue(MediaMime.animatedGoesAsGif(MediaMime.WEBP, fieldTakesGif = true))
    }

    @Test
    fun `a field that takes no WebP at all gets a GIF too`() {
        assertTrue(MediaMime.animatedGoesAsGif(null, fieldTakesGif = true))
    }

    @Test
    fun `only an app that names WhatsApp's type gets an animation made into a sticker`() {
        val whatsApp = listOf("image/gif", "image/png", "image/webp.wasticker")
        assertTrue(MediaMime.animatedGoesAsSticker(MediaMime.WEBP, MediaSendMode.STICKER, whatsApp))
        assertTrue(MediaMime.animatedGoesAsSticker(MediaMime.GIF, MediaSendMode.STICKER, whatsApp))
        assertFalse(MediaMime.animatedGoesAsSticker(MediaMime.GIF, MediaSendMode.IMAGE, whatsApp))
        assertFalse(MediaMime.animatedGoesAsSticker(MediaMime.PNG, MediaSendMode.STICKER, whatsApp))
        assertFalse(MediaMime.animatedGoesAsSticker(MediaMime.GIF, MediaSendMode.STICKER, listOf("image/*")))
    }

    @Test
    fun `a big still sticker is made smaller for Telegram alone`() {
        val telegram = listOf("image/gif", "image/*", "image/jpg", "image/png", "image/webp")
        assertTrue(MediaMime.bigStickerIsPhoto(MediaMime.WEBP, MediaSendMode.STICKER, telegram))
        assertFalse(MediaMime.bigStickerIsPhoto(MediaMime.WEBP, MediaSendMode.IMAGE, telegram))
        assertFalse(MediaMime.bigStickerIsPhoto(MediaMime.WEBP, MediaSendMode.STICKER, listOf("image/gif", "image/webp")))
    }

    @Test
    fun `with no GIF on offer there is nothing to change to`() {
        assertFalse(MediaMime.animatedGoesAsGif(MediaMime.WEBP, fieldTakesGif = false))
        assertFalse(MediaMime.animatedGoesAsGif(null, fieldTakesGif = false))
    }
}
