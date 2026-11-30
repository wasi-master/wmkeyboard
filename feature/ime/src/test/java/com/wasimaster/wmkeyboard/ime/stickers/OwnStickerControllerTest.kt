package com.wasimaster.wmkeyboard.ime.stickers

import com.wasimaster.wmkeyboard.core.stickers.CustomSticker
import com.wasimaster.wmkeyboard.core.stickers.ProcessedSticker
import com.wasimaster.wmkeyboard.core.stickers.StickerAddResult
import com.wasimaster.wmkeyboard.core.stickers.StickerPack
import com.wasimaster.wmkeyboard.core.stickers.StickerPackStore
import com.wasimaster.wmkeyboard.core.tools.GifItem
import com.wasimaster.wmkeyboard.core.tools.GifSource
import com.wasimaster.wmkeyboard.ime.R
import com.wasimaster.wmkeyboard.ime.ui.ownSticker
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Runnable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import kotlin.coroutines.CoroutineContext

/** The sticker panel's menu for one of the user's own stickers (#1650). */
class OwnStickerControllerTest {

    @get:Rule
    val temp = TemporaryFolder()

    /** The store's work, run only when a test says so: the time a second tap could come in. */
    private class HeldDispatcher : CoroutineDispatcher() {
        private val waiting = ArrayDeque<Runnable>()

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            waiting.addLast(block)
        }

        fun runAll() {
            while (true) (waiting.removeFirstOrNull() ?: return).run()
        }
    }

    private class FakeHost(override val store: StickerPackStore) : OwnStickerController.Host {
        override var menuItem: GifItem? = null
        override val undoMs = 5_000L
        var fromAddons = emptySet<String>()
        val toasts = ArrayList<Pair<Int, String>>()
        val moves = ArrayList<Pair<String, GifItem?>>()
        var changes = 0

        override fun addonPacks() = fromAddons
        override fun closeMenu() {
            menuItem = null
        }

        override fun haptic() = Unit
        override fun toast(message: Int, pack: String) {
            toasts += message to pack
        }

        override fun onStickerMoved(id: String, now: GifItem?) {
            moves += id to now
        }

        override fun onPacksChanged() {
            changes++
        }
    }

    private lateinit var store: StickerPackStore
    private lateinit var cats: StickerPack
    private lateinit var dogs: StickerPack
    private lateinit var host: FakeHost
    private val io = HeldDispatcher()
    private lateinit var menu: OwnStickerController

    @Before
    fun setUp() {
        store = StickerPackStore(temp.root)
        cats = store.createPack("Cats")!!
        dogs = store.createPack("Dogs")!!
        host = FakeHost(store)
        menu = OwnStickerController(CoroutineScope(Dispatchers.Unconfined), host, io)
    }

    private fun add(pack: StickerPack, name: String): CustomSticker {
        val picture = ProcessedSticker(byteArrayOf(1, 2, 3), "image/webp", animated = false, aspectRatio = 1f)
        return (store.addSticker(pack.id, picture, name = name) as StickerAddResult.Added).sticker
    }

    private fun names(pack: StickerPack) = store.pack(pack.id)!!.stickers.map { it.name }

    private fun hold(pack: StickerPack, sticker: CustomSticker): GifItem {
        val item = store.asGifItem(pack.id, sticker)!!
        menu.onMenuOpened(item)
        host.menuItem = item
        return item
    }

    private fun act(action: OwnStickerAction) {
        menu.onAction(action)
        io.runAll()
    }

    private val undo get() = menu.callbacks.state.value.undo

    // ---- what the menu offers -------------------------------------------

    private fun pack(id: String, size: Int) =
        StickerPack(id, "Pack $id", List(size) { CustomSticker("$id$it", "$id$it.webp", "image/webp") })

    @Test
    fun `a lone pack offers no other, and its first sticker no start`() {
        val only = pack("a", 2)
        val first = stickerOptions(only, only.stickers[0], listOf(only), emptySet())
        assertFalse(first.toStart)
        assertTrue(first.targets.isEmpty())
        assertTrue(stickerOptions(only, only.stickers[1], listOf(only), emptySet()).toStart)
    }

    @Test
    fun `a full pack is listed but cannot be picked, and full packs alone offer nothing`() {
        val mine = pack("a", 1)
        val full = pack("b", StickerPackStore.MAX_STICKERS_PER_PACK)
        val room = pack("c", 0)
        assertEquals(
            listOf(StickerTarget("b", "Pack b", full = true), StickerTarget("c", "Pack c", full = false)),
            stickerOptions(mine, mine.stickers[0], listOf(mine, full, room), emptySet()).targets,
        )
        assertTrue(stickerOptions(mine, mine.stickers[0], listOf(mine, full), emptySet()).targets.isEmpty())
    }

    @Test
    fun `nothing goes into an add-on's pack, but a sticker can leave one`() {
        val mine = pack("a", 1)
        val addon = pack("b", 2)
        val packs = listOf(mine, addon)
        assertTrue(stickerOptions(mine, mine.stickers[0], packs, setOf("b")).targets.isEmpty())
        val out = stickerOptions(addon, addon.stickers[1], packs, setOf("b"))
        assertEquals(listOf("a"), out.targets.map { it.id })
        assertTrue(out.toStart)
    }

    @Test
    fun `an imported pack is offered like one of the user's own`() {
        val mine = pack("a", 1)
        val signal = pack("b", 1).copy(source = StickerPack.signalSource("f00"))
        assertEquals(listOf("b"), stickerOptions(mine, mine.stickers[0], listOf(mine, signal), emptySet()).targets.map { it.id })
        assertEquals(listOf("a"), stickerOptions(signal, signal.stickers[0], listOf(mine, signal), emptySet()).targets.map { it.id })
    }

    @Test
    fun `only a grid item of the user's own has this menu, while its sticker is there`() {
        val sticker = add(cats, "grumpy")
        val item = store.asGifItem(cats.id, sticker)!!
        assertEquals(sticker, ownSticker(item, store.packs())!!.second)
        assertNull(ownSticker(item.copy(source = GifSource.KLIPY), store.packs()))
        assertNull(ownSticker(item, listOf(cats)))
    }

    @Test
    fun `add-on packs are asked for as the menu opens`() {
        host.fromAddons = setOf(dogs.id)
        hold(cats, add(cats, "grumpy"))
        assertEquals(setOf(dogs.id), menu.callbacks.state.value.addonPacks)
    }

    // ---- pages ----------------------------------------------------------

    @Test
    fun `back leaves the preview and a list of packs for the menu, and only those`() {
        val sticker = add(cats, "grumpy")
        hold(cats, sticker)
        assertFalse(menu.back())
        for (page in listOf(OwnStickerPage.PREVIEW, OwnStickerPage.MOVE, OwnStickerPage.COPY)) {
            act(OwnStickerAction.Show(page))
            assertTrue(menu.back())
            assertEquals(OwnStickerPage.MENU, menu.callbacks.state.value.page)
        }
        assertFalse(menu.back())
        // A menu closed from its preview opens as the menu again.
        act(OwnStickerAction.Show(OwnStickerPage.PREVIEW))
        hold(cats, sticker)
        assertEquals(OwnStickerPage.MENU, menu.callbacks.state.value.page)
    }

    // ---- changes --------------------------------------------------------

    @Test
    fun `to the start puts it first in its own pack`() {
        add(cats, "one")
        add(cats, "two")
        val three = add(cats, "three")
        hold(cats, three)
        act(OwnStickerAction.ToStart)
        assertEquals(listOf("three", "one", "two"), names(cats))
        assertEquals(listOf(R.string.ime_sticker_to_start_toast to "Cats"), host.toasts)
        assertNull(host.menuItem)
        assertEquals(1, host.changes)
        assertTrue(host.moves.isEmpty())
    }

    @Test
    fun `a move tells a waiting send where the sticker is now`() {
        val sticker = add(cats, "grumpy")
        val item = hold(cats, sticker)
        act(OwnStickerAction.MoveTo(dogs.id))
        assertTrue(names(cats).isEmpty())
        assertEquals(listOf("grumpy"), names(dogs))
        assertEquals(listOf(R.string.ime_sticker_moved_toast to "Dogs"), host.toasts)
        val (was, now) = host.moves.single()
        assertEquals(item.id, was)
        assertEquals(sticker.id, store.findByItemId(now!!.id)!!.second.id)
        assertNotEquals(was, now.id)
    }

    @Test
    fun `two quick taps copy once`() {
        val sticker = add(cats, "grumpy")
        hold(cats, sticker)
        menu.onAction(OwnStickerAction.CopyTo(dogs.id))
        menu.onAction(OwnStickerAction.CopyTo(dogs.id))
        io.runAll()
        menu.onAction(OwnStickerAction.CopyTo(dogs.id))
        io.runAll()
        assertEquals(listOf("grumpy"), names(cats))
        assertEquals(listOf("grumpy"), names(dogs))
        assertEquals(listOf(R.string.ime_sticker_copied_toast to "Dogs"), host.toasts)
    }

    @Test
    fun `a pack that filled up or went since the menu opened changes nothing`() {
        val sticker = add(cats, "grumpy")
        repeat(StickerPackStore.MAX_STICKERS_PER_PACK) { add(dogs, "") }
        hold(cats, sticker)
        act(OwnStickerAction.MoveTo(dogs.id))
        hold(cats, sticker)
        act(OwnStickerAction.CopyTo(dogs.id))
        store.deletePack(dogs.id)
        hold(cats, sticker)
        act(OwnStickerAction.MoveTo(dogs.id))
        assertEquals(listOf("grumpy"), names(cats))
        assertTrue(host.moves.isEmpty())
        assertEquals(
            listOf(
                R.string.ime_service_sticker_pack_full_toast,
                R.string.ime_service_sticker_pack_full_toast,
                R.string.ime_service_sticker_pack_missing_toast,
            ),
            host.toasts.map { it.first },
        )
    }

    @Test
    fun `a sticker that went since the menu opened says so`() {
        val sticker = add(cats, "grumpy")
        hold(cats, sticker)
        store.removeSticker(cats.id, sticker.id)
        act(OwnStickerAction.Delete)
        assertEquals(listOf(R.string.ime_service_sticker_missing_toast), host.toasts.map { it.first })
        assertTrue(undo.isEmpty())
    }

    @Test
    fun `nothing changes with no menu open, or over a sticker from a provider`() {
        val sticker = add(cats, "grumpy")
        act(OwnStickerAction.Delete)
        host.menuItem = store.asGifItem(cats.id, sticker)!!.copy(source = GifSource.KLIPY)
        act(OwnStickerAction.Delete)
        assertEquals(listOf("grumpy"), names(cats))
        assertEquals(0, host.changes)
    }

    // ---- delete and undo ------------------------------------------------

    @Test
    fun `a delete offers an undo, which puts the sticker back once`() {
        add(cats, "one")
        val two = add(cats, "two")
        add(cats, "three")
        val item = hold(cats, two)
        menu.onAction(OwnStickerAction.Delete)
        menu.onAction(OwnStickerAction.Delete)
        io.runAll()
        assertEquals(listOf("one", "three"), names(cats))
        assertEquals(listOf(two), undo.map { it.sticker })
        assertEquals(listOf<Pair<String, GifItem?>>(item.id to null), host.moves)
        assertTrue(host.toasts.isEmpty())

        val offered = undo
        menu.onAction(OwnStickerAction.Undo(offered))
        assertTrue(undo.isEmpty())
        menu.onAction(OwnStickerAction.Undo(offered))
        menu.onAction(OwnStickerAction.UndoOver(offered))
        io.runAll()
        assertEquals(listOf("one", "two", "three"), names(cats))
        assertTrue(store.fileFor(cats.id, two)!!.isFile)
        assertTrue(undo.isEmpty())
        assertTrue(host.toasts.isEmpty())
        assertEquals(2, host.changes)
    }

    @Test
    fun `one undo puts back every sticker the bar counts`() {
        val stickers = listOf("one", "two", "three").map { add(cats, it) }
        for (sticker in stickers.take(2)) {
            hold(cats, sticker)
            act(OwnStickerAction.Delete)
        }
        assertEquals(2, undo.size)
        act(OwnStickerAction.Undo(undo))
        assertEquals(listOf("one", "two", "three"), names(cats))
    }

    @Test
    fun `the time running out deletes what the bar counted and nothing deleted since`() {
        val one = add(cats, "one")
        val two = add(cats, "two")
        hold(cats, one)
        act(OwnStickerAction.Delete)
        val offered = undo
        hold(cats, two)
        act(OwnStickerAction.Delete)
        // The bar that asks was drawn before the second delete.
        act(OwnStickerAction.UndoOver(offered))
        assertFalse(store.fileFor(cats.id, one)!!.exists())
        assertTrue(store.fileFor(cats.id, two)!!.isFile)
        assertEquals(listOf(two), undo.map { it.sticker })
        act(OwnStickerAction.UndoOver(undo))
        assertFalse(store.fileFor(cats.id, two)!!.exists())
        assertTrue(store.detachedStickers().isEmpty())
    }

    @Test
    fun `an undo the keyboard closed on is offered by the next keyboard`() {
        val sticker = add(cats, "grumpy")
        hold(cats, sticker)
        act(OwnStickerAction.Delete)
        menu = OwnStickerController(CoroutineScope(Dispatchers.Unconfined), host, io)
        assertTrue(undo.isEmpty())
        act(OwnStickerAction.PanelShown)
        assertEquals(listOf(sticker), undo.map { it.sticker })
        act(OwnStickerAction.Undo(undo))
        assertEquals(listOf("grumpy"), names(cats))
    }

    @Test
    fun `an undo with no pack to go back to says so`() {
        hold(cats, add(cats, "grumpy"))
        act(OwnStickerAction.Delete)
        val offered = undo
        store.deletePack(cats.id)
        act(OwnStickerAction.Undo(offered))
        assertEquals(listOf(R.string.ime_sticker_undo_failed_toast), host.toasts.map { it.first })
        assertTrue(undo.isEmpty())
    }
}
