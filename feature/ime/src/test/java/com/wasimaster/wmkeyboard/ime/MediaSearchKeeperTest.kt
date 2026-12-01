package com.wasimaster.wmkeyboard.ime

import com.wasimaster.wmkeyboard.core.settings.DynamicStickerSettings
import com.wasimaster.wmkeyboard.core.settings.GifSettings
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.core.tools.MediaCategories
import com.wasimaster.wmkeyboard.ime.dynstickers.DynStickerController
import com.wasimaster.wmkeyboard.ime.ui.kit.PanelChipSize
import com.wasimaster.wmkeyboard.ime.ui.recentChipSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Which GIF and sticker searches are kept, and where they are offered (#1659). */
class MediaSearchKeeperTest {

    @get:Rule
    val temp = TemporaryFolder()

    private class FakeHost(override val store: RecentMediaSearches) : MediaSearchKeeper.Host {
        override var state = KeyboardUiState(panel = PanelMode.GIF, mediaSearchActive = true)
        override var paused = false
        override fun haptic() = Unit
        override fun search(query: String) {
            state = state.copy(mediaQuery = query, mediaSearchActive = false, gif = MediaUi.Loading)
        }
    }

    private lateinit var host: FakeHost
    private lateinit var keeper: MediaSearchKeeper

    @Before
    fun setUp() {
        host = FakeHost(RecentMediaSearches { File(temp.root, "searches.json") })
        host.store.setOn(true)
        keeper = MediaSearchKeeper(CoroutineScope(Dispatchers.Unconfined), host, io = Dispatchers.Unconfined)
        keeper.onPanelOpen()
    }

    /** Types [text] a letter at a time, after what is in the box. */
    private fun type(text: String) {
        for (letter in text) {
            val after = host.state.mediaQuery + letter
            keeper.onTyped(host.state.mediaQuery, after)
            host.state = host.state.copy(mediaQuery = after)
        }
    }

    /** The grid shows what a search for [query] found. */
    private fun found(query: String) {
        host.state = host.state.copy(gif = MediaUi.Ready(emptyList(), query))
    }

    private fun kept() = host.store.load().gifs

    @Test
    fun `typing and a search as you type keep nothing`() {
        type("ca")
        found("ca")
        type("ts")
        found("cats")
        assertTrue(kept().isEmpty())
    }

    @Test
    fun `Enter keeps a search once it has started`() {
        type("cats")
        host.state = host.state.copy(gif = MediaUi.Loading)
        keeper.onEnter()
        assertEquals(listOf("cats"), kept())
    }

    @Test
    fun `Enter keeps nothing that was held back`() {
        type("cats")
        for (held in listOf(MediaUi.NeedKey, MediaUi.Metered(canAllow = true), MediaUi.Error("no"))) {
            host.state = host.state.copy(gif = held)
            keeper.onEnter()
        }
        assertTrue(kept().isEmpty())
    }

    @Test
    fun `sending keeps the search that found it, and no other`() {
        type("cats")
        host.state = host.state.copy(gif = MediaUi.Loading)
        keeper.onSent()
        // The grid still has what the first letters found.
        found("ca")
        keeper.onSent()
        assertTrue(kept().isEmpty())
        found("cats")
        keeper.onSent()
        assertEquals(listOf("cats"), kept())
    }

    @Test
    fun `a category is never kept, even with more typed after it`() {
        host.state = host.state.copy(mediaQuery = "reactions", mediaCategory = "reactions")
        found("reactions")
        keeper.onSent()
        keeper.onEnter()
        host.state = host.state.copy(mediaCategory = null)
        type(" cat")
        found("reactions cat")
        keeper.onSent()
        keeper.onEnter()
        assertTrue(kept().isEmpty())
    }

    @Test
    fun `nor is a search the panel was opened with`() {
        host.state = host.state.copy(mediaQuery = "happy birthday")
        found("happy birthday")
        keeper.onSent()
        keeper.onEnter()
        assertTrue(kept().isEmpty())
        // Emptied, the box is the user's own again.
        host.state = host.state.copy(mediaQuery = "")
        type("cake")
        found("cake")
        keeper.onSent()
        assertEquals(listOf("cake"), kept())
    }

    @Test
    fun `a memes search is kept, and the memes chip by itself is not`() {
        host.state = host.state.copy(mediaCategory = MediaCategories.MEMES)
        found("")
        keeper.onSent()
        assertTrue(kept().isEmpty())
        type("monday")
        found("monday")
        keeper.onSent()
        assertEquals(listOf("monday"), kept())
    }

    @Test
    fun `nothing is kept while paused, or later of what was typed then`() {
        type("cat")
        host.paused = true
        found("cat")
        keeper.onSent()
        keeper.onEnter()
        type("s")
        host.paused = false
        found("cats")
        keeper.onSent()
        keeper.onEnter()
        type("!")
        found("cats!")
        keeper.onEnter()
        assertTrue(kept().isEmpty())
    }

    @Test
    fun `nothing is kept while it is off`() {
        host.store.setOn(false)
        type("cats")
        found("cats")
        keeper.onSent()
        assertTrue(kept().isEmpty())
    }

    @Test
    fun `running one again moves it to the front`() {
        for (search in listOf("cats", "dogs")) host.store.record(search, sticker = false)
        keeper.callbacks.onRun("cats")
        assertEquals("cats", host.state.mediaQuery)
        assertEquals(listOf("cats", "dogs"), kept())
    }

    @Test
    fun `the cross removes one and Clear removes both panels'`() {
        for (search in listOf("cats", "dogs")) host.store.record(search, sticker = false)
        host.store.record("hearts", sticker = true)
        keeper.callbacks.onRemove("cats")
        assertEquals(listOf("dogs"), kept())
        keeper.callbacks.onClear()
        assertEquals(RecentMediaSearches.Searches(on = true), host.store.load())
    }

    @Test
    fun `the words for a dynamic sticker are not a search`() {
        val state = textChip().copy(mediaQuery = "hello", sticker = MediaUi.Ready(emptyList(), "hello"))
        assertNull(MediaSearchKeeper.ranSearch(state, typed = "hello", entered = true))
        assertTrue(offered(state.copy(mediaQuery = "")).isEmpty())
    }

    private fun textChip() = KeyboardUiState(
        settings = KeyboardSettings(gif = GifSettings(dynamic = DynamicStickerSettings(enabled = true))),
        panel = PanelMode.STICKER,
        mediaSearchActive = true,
        mediaDownload = MediaDownloadUi(mediaProvider = DynStickerController.CHIP_KEY),
    )

    private val both = RecentMediaSearches.Searches(on = true, gifs = listOf("Cats", "dogs"), stickers = listOf("hearts"))

    private fun offered(
        state: KeyboardUiState,
        kept: RecentMediaSearches.Searches = both,
        openedOn: String = "",
    ) = MediaSearchKeeper.offered(state, kept, openedOn)

    @Test
    fun `each panel offers its own while its box has the keys`() {
        val state = KeyboardUiState(panel = PanelMode.GIF, mediaSearchActive = true)
        assertEquals(listOf("Cats", "dogs"), offered(state))
        assertEquals(listOf("hearts"), offered(state.copy(panel = PanelMode.STICKER)))
        assertTrue(offered(state.copy(mediaSearchActive = false)).isEmpty())
        assertTrue(offered(state.copy(panel = PanelMode.TRANSLATE)).isEmpty())
        assertTrue(offered(state, kept = both.copy(on = false)).isEmpty())
    }

    @Test
    fun `they go as soon as the box is edited`() {
        val state = KeyboardUiState(panel = PanelMode.GIF, mediaSearchActive = true, mediaQuery = "birds")
        assertEquals(listOf("Cats", "dogs"), offered(state, openedOn = "birds"))
        assertTrue(offered(state.copy(mediaQuery = "birdsong"), openedOn = "birds").isEmpty())
        assertEquals(listOf("Cats", "dogs"), offered(state.copy(mediaQuery = ""), openedOn = "birds"))
    }

    @Test
    fun `the search in the box is left out`() {
        val state = KeyboardUiState(panel = PanelMode.GIF, mediaSearchActive = true, mediaQuery = "cats")
        assertEquals(listOf("dogs"), offered(state, openedOn = "cats"))
    }

    @Test
    fun `none are offered in incognito or a password field`() {
        val state = KeyboardUiState(panel = PanelMode.GIF, mediaSearchActive = true)
        assertTrue(offered(state.copy(fieldIncognito = true)).isEmpty())
        assertTrue(offered(state.copy(settings = state.settings.copy(incognito = true))).isEmpty())
        assertTrue(offered(state.copy(secureField = true)).isEmpty())
    }

    @Test
    fun `the chips get smaller in a short panel`() {
        assertEquals(PanelChipSize.TAB, recentChipSize(room = 38.dp, tab = 34.dp))
        assertEquals(PanelChipSize.CHIP, recentChipSize(room = 30.dp, tab = 34.dp))
        assertEquals(PanelChipSize.COMPACT, recentChipSize(room = 24.dp, tab = 34.dp))
    }
}
