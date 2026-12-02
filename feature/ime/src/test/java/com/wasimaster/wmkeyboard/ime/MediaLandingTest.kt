package com.wasimaster.wmkeyboard.ime

import com.wasimaster.wmkeyboard.core.settings.GifSettings
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.core.settings.MediaOpenOn
import com.wasimaster.wmkeyboard.core.tools.GifSource
import com.wasimaster.wmkeyboard.core.tools.MediaCategories
import com.wasimaster.wmkeyboard.core.tools.MediaTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the GIF and sticker panels open on, and who is asked for it (#1660, #1661). */
class MediaLandingTest {

    private val search = MediaSpot(query = "cats")
    private val category = MediaSpot(query = "love", category = "love")
    private val withoutTrending = listOf(MediaOpenOn.RECENT_GIFS, MediaOpenOn.NOTHING)

    private fun opening(
        openOn: MediaOpenOn,
        kept: MediaSpot = MediaSpot(),
        staged: String? = null,
        sticker: Boolean = false,
        secure: Boolean = false,
    ) = MediaLanding.opening(openOn, sticker, secure, kept, staged)

    @Test
    fun `trending is the default`() {
        assertEquals(MediaOpenOn.TRENDING, GifSettings().openOn)
    }

    @Test
    fun `trending opens as it always has`() {
        assertEquals(MediaSpot(), opening(MediaOpenOn.TRENDING))
        assertEquals(search, opening(MediaOpenOn.TRENDING, kept = search))
        assertEquals(category, opening(MediaOpenOn.TRENDING, kept = category))
    }

    @Test
    fun `recent GIFs opens on them, whatever was searched for last`() {
        val recent = MediaSpot(category = MediaCategories.RECENT)
        assertEquals(recent, opening(MediaOpenOn.RECENT_GIFS))
        assertEquals(recent, opening(MediaOpenOn.RECENT_GIFS, kept = search))
        assertEquals(recent, opening(MediaOpenOn.RECENT_GIFS, kept = category))
    }

    @Test
    fun `with recent GIFs the sticker panel opens on nothing`() {
        assertEquals(MediaSpot(), opening(MediaOpenOn.RECENT_GIFS, sticker = true))
        assertEquals(MediaSpot(), opening(MediaOpenOn.RECENT_GIFS, kept = search, sticker = true))
    }

    @Test
    fun `a password field does not open on the recent GIFs`() {
        assertEquals(MediaSpot(), opening(MediaOpenOn.RECENT_GIFS, secure = true))
        assertNull(MediaLanding.home(MediaOpenOn.RECENT_GIFS, sticker = false, secure = true))
    }

    @Test
    fun `nothing opens on the last search, or on nothing`() {
        assertEquals(MediaSpot(), opening(MediaOpenOn.NOTHING))
        assertEquals(search, opening(MediaOpenOn.NOTHING, kept = search))
        assertEquals(category, opening(MediaOpenOn.NOTHING, kept = category))
        val favourites = MediaSpot(category = MediaCategories.FAVOURITES)
        assertEquals(favourites, opening(MediaOpenOn.NOTHING, kept = favourites))
    }

    @Test
    fun `a category whose search was cleared is not gone back to`() {
        assertEquals(MediaSpot(), opening(MediaOpenOn.NOTHING, kept = MediaSpot(category = "love")))
    }

    @Test
    fun `a chip that brings a search opens on that search`() {
        for (openOn in MediaOpenOn.entries) {
            assertEquals(MediaSpot("birthday"), opening(openOn, kept = category, staged = "birthday"))
        }
    }

    @Test
    fun `a remembered recent or favourites chip does not hide a chip's search`() {
        // Lit, either one showed its own list and the search never ran.
        for (kept in listOf(MediaCategories.RECENT, MediaCategories.FAVOURITES, MediaCategories.MEMES)) {
            for (openOn in MediaOpenOn.entries) {
                val spot = opening(openOn, kept = MediaSpot(category = kept), staged = "birthday")
                assertEquals("$openOn $kept", MediaSpot("birthday"), spot)
                assertFalse("$openOn $kept", MediaCategories.isCollection(spot.category))
            }
        }
    }

    @Test
    fun `clearing a category's search puts its chip out`() {
        assertNull(MediaLanding.litAfterClear("love"))
        assertNull(MediaLanding.litAfterClear(null))
        // The panel's own chips have no search of theirs in the box.
        assertEquals(MediaCategories.MEMES, MediaLanding.litAfterClear(MediaCategories.MEMES))
        assertEquals(MediaCategories.RECENT, MediaLanding.litAfterClear(MediaCategories.RECENT))
        assertEquals(MediaCategories.FAVOURITES, MediaLanding.litAfterClear(MediaCategories.FAVOURITES))
    }

    @Test
    fun `only trending fetches before a search`() {
        val online = GifSource.entries.filterNot { it.onDevice }
        assertTrue(GifSource.PLUGIN in online)
        for (source in online) {
            val target = listOf(MediaTarget(source))
            assertFalse(MediaLanding.holdsBack(MediaOpenOn.TRENDING, "", target))
            for (openOn in withoutTrending) {
                assertTrue("$openOn $source", MediaLanding.holdsBack(openOn, "", target))
                assertTrue("$openOn $source", MediaLanding.holdsBack(openOn, "  ", target))
                assertFalse("$openOn $source", MediaLanding.holdsBack(openOn, "cats", target))
            }
        }
    }

    @Test
    fun `a mixed grid is held back whole`() {
        val mixed = listOf(MediaTarget(GifSource.KLIPY), MediaTarget(GifSource.COMMONS))
        for (openOn in withoutTrending) assertTrue(MediaLanding.holdsBack(openOn, "", mixed))
    }

    @Test
    fun `packs on the phone always show`() {
        for (openOn in MediaOpenOn.entries) {
            for (source in listOf(GifSource.LOCAL, GifSource.OFFLINE)) {
                assertFalse(MediaLanding.holdsBack(openOn, "", listOf(MediaTarget(source))))
                assertTrue(MediaLanding.asksForCategories(openOn, MediaTarget(source)))
            }
        }
    }

    @Test
    fun `only trending asks a provider for its categories`() {
        // GIPHY's for stickers are its trending searches.
        val giphy = MediaTarget(GifSource.GIPHY)
        assertTrue(MediaLanding.asksForCategories(MediaOpenOn.TRENDING, giphy))
        for (openOn in withoutTrending) assertFalse(MediaLanding.asksForCategories(openOn, giphy))
    }

    @Test
    fun `the state goes back to what its own panel opens on`() {
        val state = KeyboardUiState(
            settings = KeyboardSettings(gif = GifSettings(openOn = MediaOpenOn.RECENT_GIFS)),
            panel = PanelMode.GIF,
        )
        assertEquals(MediaCategories.RECENT, state.mediaHome())
        assertNull(state.copy(panel = PanelMode.STICKER).mediaHome())
        assertNull(state.copy(secureField = true).mediaHome())
        assertNull(KeyboardUiState(panel = PanelMode.GIF).mediaHome())
    }
}
