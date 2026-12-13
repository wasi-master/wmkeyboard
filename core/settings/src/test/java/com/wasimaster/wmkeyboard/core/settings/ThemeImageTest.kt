package com.wasimaster.wmkeyboard.core.settings

import com.wasimaster.wmkeyboard.core.theme.BeforeImage
import com.wasimaster.wmkeyboard.core.theme.FrostSpec
import com.wasimaster.wmkeyboard.core.theme.GradientSpec
import com.wasimaster.wmkeyboard.core.theme.PhotoAttribution
import com.wasimaster.wmkeyboard.core.theme.ThemeCodec
import com.wasimaster.wmkeyboard.core.theme.ThemeSpec
import com.wasimaster.wmkeyboard.core.theme.pictureOnKeys
import com.wasimaster.wmkeyboard.core.theme.withKeyPicture
import com.wasimaster.wmkeyboard.core.theme.withPictureOnKeys
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A background image put on a theme and taken off again (#1631). */
class ThemeImageTest {

    private val plain = ThemeSpec(
        id = "t",
        name = "T",
        boardBackground = 0xFF17181CL,
        keyBackground = 0xFF303338L,
        modifierKeyBackground = 0x80222428L,
    )

    private fun ThemeSpec.pick(path: String = "/a.img", keyOpacity: Float = PHOTO_KEY_ALPHA) =
        withBackgroundImage(path, credit = null, keyOpacity)

    private fun ThemeSpec.pickForKeys(path: String = "/a.img", animated: Boolean? = null) =
        withPickedImage(path, credit = null, keyOpacity = PHOTO_KEY_ALPHA, animated = animated, onKeys = true)

    private fun ThemeSpec.stored() = ThemeCodec.decode(ThemeCodec.encode(this))!!

    @Test
    fun `picking an image clears the board and softens only opaque keys`() {
        val picked = plain.pick()
        assertEquals("/a.img", picked.backgroundImage)
        assertEquals(0x0017181CL, picked.boardBackground)
        assertEquals(0x9E303338L, picked.keyBackground)
        assertEquals(0x80222428L, picked.modifierKeyBackground)
        // No glass comes with it.
        assertFalse(picked.frost!!.enabled)
    }

    @Test
    fun `removing the image gives the whole theme back`() {
        assertEquals(plain, plain.pick().stored().withoutBackgroundImage(landscape = false))
        // A second image over the first still gives back what was there before either.
        val twice = plain.pick().pick("/b.img", keyOpacity = 0.4f)
        assertEquals(plain, twice.withoutBackgroundImage(landscape = false))
        // A glass theme's see-through board too, which came back opaque and hid its blur.
        val glass = plain.copy(boardBackground = 0x50243653L, frost = FrostSpec(windowBlur = true))
        assertEquals(glass, glass.pick().withoutBackgroundImage(landscape = false))
    }

    @Test
    fun `a picture picked for the keys replaces the one they had of their own`() {
        val own = plain.pickForKeys().withKeyPicture("/keys.img")
        val picked = own.pickForKeys("/b.img")
        assertEquals("/b.img", picked.backgroundImage)
        assertNull(picked.frost!!.keyPicture)
        assertTrue(picked.pictureOnKeys)
        assertEquals(0xFF17181CL, picked.boardBackground)
        // Kept while the picture is off the keys, it gives way as well.
        val off = own.withPictureOnKeys(false)
        assertEquals("/keys.img", off.frost!!.keyPicture)
        assertNull(off.pickForKeys("/b.img").frost!!.keyPicture)
    }

    @Test
    fun `a board picture shows under keys with a picture of their own`() {
        // Both glass and the keys' picture came first, so the board is solid.
        val own = plain.withPictureOnKeys(true).withKeyPicture("/keys.img").copy(boardBackground = 0xFF17181CL)
        val picked = own.pick("/b.img")
        assertEquals("/b.img", picked.backgroundImage)
        assertEquals("/keys.img", picked.frost!!.keyPicture)
        assertEquals(0x0017181CL, picked.boardBackground)
        // A tint the user gave the board is theirs.
        assertEquals(0x8017181CL, own.copy(boardBackground = 0x8017181CL).pick("/b.img").boardBackground)
    }

    @Test
    fun `removing the image takes the picture off the keys with it`() {
        val glass = plain.copy(
            frost = FrostSpec(windowBlur = true, rim = 0.8f),
            keyGradient = GradientSpec(listOf(0x2EFFFFFF, 0x00FFFFFF)),
        )
        for (theme in listOf(plain, glass)) {
            val cut = theme.pick().withPictureOnKeys(true).stored()
            assertTrue(cut.pictureOnKeys)
            val off = cut.withoutBackgroundImage(landscape = false)
            assertEquals(theme.copy(frost = off.frost), off)
            // No glass comes back as no glass.
            assertEquals(theme.frost?.enabled ?: false, off.frost?.enabled ?: false)
        }
        assertEquals(glass, glass.pick().withPictureOnKeys(true).withoutBackgroundImage(landscape = false))
    }

    @Test
    fun `what the user changed after picking the image stays`() {
        val tuned = plain.pick().copy(
            boardBackground = 0x4017181CL,
            keyBackground = 0x55AABBCCL,
        )
        val off = tuned.withoutBackgroundImage(landscape = false)
        assertEquals(0x4017181CL, off.boardBackground)
        assertEquals(0x55AABBCCL, off.keyBackground)
        // A new colour at the opacity the image left goes back to solid.
        val recoloured = plain.pick().copy(keyBackground = 0x9EAABBCCL)
        assertEquals(0xFFAABBCCL, recoloured.withoutBackgroundImage(landscape = false).keyBackground)
    }

    @Test
    fun `an image picked by an older build leaves a solid board`() {
        val old = plain.copy(backgroundImage = "/a.img", boardBackground = 0x0017181CL, keyBackground = 0x9E303338L)
        val off = old.withoutBackgroundImage(landscape = false)
        assertEquals(0xFF17181CL, off.boardBackground)
        assertEquals(0x9E303338L, off.keyBackground)
        // Replaced by this build first, it is the same.
        assertEquals(0xFF17181CL, old.pick("/b.img").withoutBackgroundImage(landscape = false).boardBackground)
    }

    @Test
    fun `a new image on the keys leaves the gaps between them solid`() {
        val cut = plain.pick().withPictureOnKeys(true)
        val replaced = cut.pick("/b.img")
        assertEquals(cut.copy(backgroundImage = "/b.img"), replaced)
        assertEquals(0xFF17181CL, replaced.boardBackground)
    }

    @Test
    fun `an image picked for the keys is the same as one put there from the board`() {
        val glass = plain.copy(
            frost = FrostSpec(windowBlur = true, rim = 0.8f),
            keyGradient = GradientSpec(listOf(0x2EFFFFFF, 0x00FFFFFF)),
            backgroundImageLandscape = "/l.img",
        )
        for (theme in listOf(plain, glass)) {
            val cut = theme.pickForKeys()
            assertTrue(cut.pictureOnKeys)
            assertEquals(theme.pick().withPictureOnKeys(true), cut)
            assertEquals(theme.backgroundImageLandscape, cut.backgroundImageLandscape)
            // Switched off, it is an ordinary background image.
            assertEquals(theme.pick(), cut.withPictureOnKeys(false))
            assertEquals(theme, cut.withoutBackgroundImage(landscape = false))
        }
        // Over an image that was only on the board, too.
        val replaced = plain.pick().pickForKeys("/b.img")
        assertEquals(plain.pick().pick("/b.img"), replaced.withPictureOnKeys(false))
        assertEquals(plain, replaced.withoutBackgroundImage(landscape = false))
    }

    @Test
    fun `another image picked for the keys keeps the glass changed since`() {
        val cut = plain.pickForKeys()
        val tuned = cut.copy(frost = cut.frost!!.copy(rim = 0.4f, saturation = 1.5f), keyBackground = 0x40FF0000L)
        assertEquals(tuned.copy(backgroundImage = "/b.img"), tuned.pickForKeys("/b.img"))
    }

    @Test
    fun `an image picked for the keys takes its blur there unless it plays`() {
        val blurred = plain.copy(backgroundImageBlur = 9f)
        val still = blurred.pickForKeys(animated = false)
        assertFalse(still.backgroundAnimated)
        assertEquals(9f, still.backgroundImageBlur)
        assertEquals(9f, still.frost!!.backdropBlur)
        val playing = blurred.pickForKeys(animated = true)
        assertTrue(playing.backgroundAnimated)
        assertEquals(0f, playing.backgroundImageBlur)
        assertEquals(0f, playing.frost!!.backdropBlur)
        // A photo from a service or the collection changes neither.
        assertEquals(9f, blurred.pickForKeys().backgroundImageBlur)
        assertTrue(playing.pickForKeys("/b.img").backgroundAnimated)
    }

    @Test
    fun `an image picked for the board only goes on the board`() {
        val picked = plain.withPickedImage("/a.img", credit = null, keyOpacity = PHOTO_KEY_ALPHA)
        assertEquals(plain.pick(), picked)
        assertFalse(picked.pictureOnKeys)
    }

    @Test
    fun `the landscape image goes on its own`() {
        val both = plain.pick().copy(backgroundImageLandscape = "/l.img")
        assertEquals(plain.pick(), both.withoutBackgroundImage(landscape = true))
        // Not the last one: the portrait image is still cut across the keys.
        val cut = both.withPictureOnKeys(true)
        assertTrue(cut.withoutBackgroundImage(landscape = true).pictureOnKeys)
    }

    @Test
    fun `the credit goes with its image`() {
        val credit = PhotoAttribution(provider = "unsplash", photoId = "1", photographer = "A")
        val picked = plain.withBackgroundImage("/a.img", credit, PHOTO_KEY_ALPHA)
        assertEquals(credit, picked.backgroundPhoto)
        assertNull(picked.withoutBackgroundImage(landscape = false).backgroundPhoto)
        assertEquals(BeforeImage(boardAlpha = 0xFF, keyAlpha = 0x9E), picked.frost!!.beforeImage)
    }
}
