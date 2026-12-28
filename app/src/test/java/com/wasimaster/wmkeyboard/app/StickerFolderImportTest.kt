package com.wasimaster.wmkeyboard.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which files of a picked folder become stickers (#1947). */
class StickerFolderImportTest {

    @Test
    fun `a picture is known by its type or its name`() {
        assertTrue(isStickerPicture("image/png", "1.png"))
        assertTrue(isStickerPicture("image/webp", "sticker"))
        assertTrue(isStickerPicture("application/octet-stream", "Cat.WEBP"))
        assertTrue(isStickerPicture("", "happy.gif"))
    }

    @Test
    fun `other files are left alone`() {
        assertFalse(isStickerPicture("text/plain", "readme.txt"))
        assertFalse(isStickerPicture("video/mp4", "clip.mp4"))
        assertFalse(isStickerPicture("image/svg+xml", "logo.svg"))
        assertFalse(isStickerPicture("", "png"))
    }
}
