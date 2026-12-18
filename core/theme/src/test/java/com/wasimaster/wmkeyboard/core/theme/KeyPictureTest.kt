package com.wasimaster.wmkeyboard.core.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** A picture of the keys' own (#1675): the board it gives back, and what keeps it. */
class KeyPictureTest {

    private val picture = "/data/files/theme_images/t_keypic_1.img"

    /** A theme with a background image picked, so a see-through board, then cut. */
    private fun cut(): ThemeSpec = ThemeSpec(
        id = "t",
        name = "T",
        backgroundImage = "/data/files/theme_images/t.img",
        boardBackground = 0x0017181CL,
        keyBackground = 0xFF303338L,
    ).withPictureOnKeys(true)

    @Test
    fun `a picture of their own gives the board back its image, and taking it away covers it again`() {
        val theme = cut()
        assertEquals(0xFF17181CL, theme.boardBackground)

        val own = theme.withKeyPicture(picture)
        assertEquals(picture, own.frost!!.keyPicture)
        // The board colour from before the cut, see-through over its image.
        assertEquals(0x0017181CL, own.boardBackground)

        // Another picture leaves a board colour picked meanwhile alone.
        val tinted = own.copy(boardBackground = 0x80112233L).withKeyPicture("/x/other.img")
        assertEquals(0x80112233L, tinted.boardBackground)

        val gone = tinted.withKeyPicture(null)
        assertNull(gone.frost!!.keyPicture)
        assertEquals(0xFF112233L, gone.boardBackground)
    }

    @Test
    fun `turning the picture on with one already kept leaves the board showing its image`() {
        val kept = cut().withKeyPicture(picture).withPictureOnKeys(false)
        assertEquals(picture, kept.frost!!.keyPicture)
        val again = kept.withPictureOnKeys(true)
        assertEquals(picture, again.frost!!.keyPicture)
        assertEquals(kept.boardBackground, again.boardBackground)
        // Kept once: the glass put aside for later has none of its own.
        assertNull(again.frost!!.beforeCutout!!.glass?.keyPicture)
    }

    @Test
    fun `off the keys it changes nothing but the field`() {
        val plain = ThemeSpec(id = "t", name = "T", boardBackground = 0x40112233L)
        val set = plain.withKeyPicture(picture)
        assertEquals(0x40112233L, set.boardBackground)
        assertEquals(picture, set.frost!!.keyPicture)
    }

    @Test
    fun `it round-trips and outlasts a glass preset`() {
        val own = cut().withKeyPicture(picture)
        assertEquals(picture, ThemeCodec.decode(ThemeCodec.encode(own))?.frost?.keyPicture)
        assertEquals(picture, own.dressedForGlass(FrostPreset.FROSTED).frost!!.keyPicture)
    }

    @Test
    fun `swapping trades the board's picture and the keys', and twice puts them back`() {
        val own = cut().withKeyPicture(picture)
        val swapped = own.withPicturesSwapped()
        assertEquals(picture, swapped.backgroundImage)
        assertEquals("/data/files/theme_images/t.img", swapped.frost!!.keyPicture)
        assertEquals(own.boardBackground, swapped.boardBackground)
        assertEquals(own, swapped.withPicturesSwapped())
        // Nothing to trade without a picture of the keys' own.
        assertEquals(cut(), cut().withPicturesSwapped())
    }
}
