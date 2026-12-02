package com.wasimaster.wmkeyboard.core.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which keys show the picture on the keys (#1675): the names, the taps, the presets, and what travels. */
class PictureKeysTest {

    private val q = listOf("q")
    private val numpadFive = listOf("NUMPAD_5", "5")

    @Test
    fun `no list is every key, as before keys could be picked`() {
        for (surface in FrostSurface.entries) assertTrue(pictureKeyShows(null, q, surface))
    }

    @Test
    fun `a key's own name decides before its class`() {
        val keys = listOf("*KEYS", "-q", "SPACE")
        assertFalse(pictureKeyShows(keys, q, FrostSurface.KEYS))
        assertTrue(pictureKeyShows(keys, listOf("w"), FrostSurface.KEYS))
        assertTrue(pictureKeyShows(keys, listOf("SPACE"), FrostSurface.SPACE_BAR))
        assertFalse(pictureKeyShows(keys, listOf("SHIFT"), FrostSurface.MODIFIER_KEYS))
        // The most specific name first: the Numpad's own 5 over every 5.
        assertTrue(pictureKeyShows(listOf("-5", "NUMPAD_5"), numpadFive, FrostSurface.KEYS))
        assertFalse(pictureKeyShows(listOf("-NUMPAD_5", "5"), numpadFive, FrostSurface.KEYS))
    }

    @Test
    fun `a tap always turns the key over, and only that key`() {
        val starts = listOf(null, emptyList(), listOf("*KEYS"), listOf("*KEYS", "-q"), listOf("q"), listOf("5"))
        for (start in starts) {
            for ((ids, surface) in listOf(q to FrostSurface.KEYS, numpadFive to FrostSurface.KEYS)) {
                val before = pictureKeyShows(start, ids, surface)
                val after = withPictureKeyToggled(start, ids, surface)
                assertEquals("$start $ids", !before, pictureKeyShows(after, ids, surface))
                // A neighbour is left as it was.
                val w = listOf("w")
                assertEquals("$start", pictureKeyShows(start, w, FrostSurface.KEYS), pictureKeyShows(after, w, FrostSurface.KEYS))
            }
        }
    }

    @Test
    fun `tapping a key off and on again is every key once more`() {
        val off = withPictureKeyToggled(null, q, FrostSurface.KEYS)
        assertEquals(PICTURE_ON_KEYS_SURFACES.map { "*$it" } + "-q", off)
        assertNull(withPictureKeyToggled(off, q, FrostSurface.KEYS))
        // From no keys, a tap names the key alone.
        assertEquals(listOf("SPACE"), withPictureKeyToggled(emptyList(), listOf("SPACE"), FrostSurface.SPACE_BAR))
    }

    @Test
    fun `the presets are told back from the list`() {
        assertEquals(PictureKeysPreset.ALL, PictureKeysPreset.of(null))
        assertEquals(PictureKeysPreset.LETTERS, PictureKeysPreset.of(listOf("*KEYS")))
        assertEquals(PictureKeysPreset.NONE, PictureKeysPreset.of(emptyList()))
        assertNull(PictureKeysPreset.of(listOf("*KEYS", "SPACE")))
        assertFalse(pictureKeyShows(PictureKeysPreset.LETTERS.keys, listOf("SHIFT"), FrostSurface.MODIFIER_KEYS))
        assertTrue(pictureKeyShows(PictureKeysPreset.LETTERS.keys, q, FrostSurface.KEYS))
    }

    @Test
    fun `the picked keys round-trip and outlast the picture going off and on`() {
        val glass = FrostSpec(rim = 0.8f, grain = 0.1f)
        val theme = ThemeSpec(id = "t", name = "T", frost = glass).withPictureOnKeys(true)
        val picked = theme.withPictureKeys(listOf("*KEYS", "SPACE"))
        assertEquals(picked.frost, ThemeCodec.decode(ThemeCodec.encode(picked))?.frost)

        // Not kept twice: the glass put aside for later has none of its own.
        assertNull(picked.frost!!.beforeCutout!!.glass!!.pictureKeys)

        val off = picked.withPictureOnKeys(false)
        assertEquals(listOf("*KEYS", "SPACE"), off.frost!!.pictureKeys)
        assertEquals(listOf("*KEYS", "SPACE"), off.withPictureOnKeys(true).frost!!.pictureKeys)
        assertNull(off.withPictureOnKeys(true).frost!!.beforeCutout!!.glass!!.pictureKeys)

        // A theme that had no glass keeps them too, and so does a glass preset.
        val bare = ThemeSpec(id = "b", name = "B").withPictureOnKeys(true).withPictureKeys(emptyList())
        assertEquals(emptyList<String>(), bare.withPictureOnKeys(false).frost!!.pictureKeys)
        assertEquals(emptyList<String>(), bare.dressedForGlass(FrostPreset.CLEAR).frost!!.pictureKeys)
    }

    @Test
    fun `a theme with no glass at all is left alone`() {
        val theme = ThemeSpec(id = "t", name = "T")
        assertEquals(theme, theme.withPictureKeys(emptyList()))
    }
}
