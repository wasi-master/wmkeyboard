package com.wasimaster.wmkeyboard.ime.stickers

import androidx.annotation.StringRes
import androidx.compose.runtime.staticCompositionLocalOf
import com.wasimaster.wmkeyboard.core.stickers.CustomSticker
import com.wasimaster.wmkeyboard.core.stickers.DetachedSticker
import com.wasimaster.wmkeyboard.core.stickers.StickerPack
import com.wasimaster.wmkeyboard.core.stickers.StickerPackStore
import com.wasimaster.wmkeyboard.core.tools.GifItem
import com.wasimaster.wmkeyboard.core.tools.GifSource
import com.wasimaster.wmkeyboard.ime.R
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** What the held sticker's menu is showing. */
internal enum class OwnStickerPage {
    MENU,

    /** The sticker as large as the panel lets it be. */
    PREVIEW,

    /** The packs it can move to. */
    MOVE,

    /** The packs it can be copied to. */
    COPY,
}

/** A pack in the list for Move or Copy. One that is [full] is listed and cannot be picked. */
internal data class StickerTarget(val id: String, val name: String, val full: Boolean)

/** What the menu of one of the user's own stickers offers beyond what every sticker has. */
internal data class StickerOptions(
    /** It can go to the start of its pack, as it is not there already. */
    val toStart: Boolean,
    /** The packs Move and Copy list; empty when there is none with room, and neither is offered. */
    val targets: List<StickerTarget>,
)

/**
 * What [sticker] of [pack] can do, with [packs] the packs there are.
 *
 * No pack is read-only: one from Signal, Telegram, WhatsApp or a file is a
 * copy that nothing updates. An add-on's pack ([addonPacks], by id) is the
 * exception. An update deletes it and installs the new one in its place, so
 * a sticker moved or copied into it would be deleted with it, and Move and
 * Copy leave it out. Taking a sticker out of one works like any other.
 */
internal fun stickerOptions(
    pack: StickerPack,
    sticker: CustomSticker,
    packs: List<StickerPack>,
    addonPacks: Set<String>,
): StickerOptions {
    val targets = packs
        .filter { it.id != pack.id && it.id !in addonPacks }
        .map { StickerTarget(it.id, it.name, full = it.stickers.size >= StickerPackStore.MAX_STICKERS_PER_PACK) }
    return StickerOptions(
        toStart = pack.stickers.indexOfFirst { it.id == sticker.id } > 0,
        targets = if (targets.all { it.full }) emptyList() else targets,
    )
}

/** The held sticker's menu beyond the grid's own state, and the Undo bar. */
internal data class OwnStickerUi(
    val page: OwnStickerPage = OwnStickerPage.MENU,
    /** The packs that came from add-ons, by id; see [stickerOptions]. */
    val addonPacks: Set<String> = emptySet(),
    /** The deleted stickers the Undo bar puts back, oldest first; empty, no bar. */
    val undo: List<DetachedSticker> = emptyList(),
    /** How long the Undo bar stays up. */
    val undoMs: Long = 0L,
)

internal sealed interface OwnStickerAction {
    data class Show(val page: OwnStickerPage) : OwnStickerAction

    /** The held sticker, to the start of its pack. */
    data object ToStart : OwnStickerAction
    data class MoveTo(val packId: String) : OwnStickerAction
    data class CopyTo(val packId: String) : OwnStickerAction
    data object Delete : OwnStickerAction

    /** The Undo bar's button, and the stickers it was showing for. */
    data class Undo(val offered: List<DetachedSticker>) : OwnStickerAction

    /** The Undo bar's time ran out, or it was swiped away. */
    data class UndoOver(val offered: List<DetachedSticker>) : OwnStickerAction

    /** The sticker panel came up: an Undo the keyboard closed on is offered again. */
    data object PanelShown : OwnStickerAction
}

internal class OwnStickerCallbacks(
    val state: StateFlow<OwnStickerUi> = MutableStateFlow(OwnStickerUi()),
    val onAction: (OwnStickerAction) -> Unit = {},
)

/**
 * Provided by the service as a local rather than passed down, as
 * KeyboardScreen takes no more parameters. The default does nothing, for
 * previews and the theme sandbox.
 */
internal val LocalOwnStickers = staticCompositionLocalOf { OwnStickerCallbacks() }

/**
 * The sticker panel's menu for one of the user's own stickers (#1650): its
 * preview, and the changes it makes to the packs without a trip to the app.
 *
 * Every change is [StickerPackStore]'s own, made off the main thread, one at a
 * time and in the order it was asked for. A change is for the sticker whose
 * menu is open, and asking for it closes that menu in the same turn, so a
 * second tap finds no menu and does nothing.
 *
 * A delete has an Undo bar, like the other panels'. The pack is saved without
 * the sticker at once, and its files are kept until the bar has been up for
 * its whole time. The bar's time only counts while it can be seen, so closing
 * the panel or the keyboard leaves the Undo for the next time the panel opens.
 */
internal class OwnStickerController(
    private val scope: CoroutineScope,
    private val host: Host,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    /** What the controller needs from the keyboard. Called on the main thread, but for [store]. */
    interface Host {
        val store: StickerPackStore

        /** The item whose menu is open, if one is. */
        val menuItem: GifItem?

        /** How long an Undo bar stays up. */
        val undoMs: Long

        /** The ids of the packs that came from add-ons. */
        fun addonPacks(): Set<String>
        fun closeMenu()
        fun haptic()

        /** Shows [message], with [pack] filled in when it is not blank. */
        fun toast(@StringRes message: Int, pack: String = "")

        /** A sticker waiting to be sent as [id] is [now] instead, or is gone (null). */
        fun onStickerMoved(id: String, now: GifItem?)

        /** The packs are not what they were: whatever shows or offers stickers reads them again. */
        fun onPacksChanged()
    }

    private val _ui = MutableStateFlow(OwnStickerUi())
    val callbacks = OwnStickerCallbacks(_ui.asStateFlow(), ::onAction)

    /** Held by the change being made, so they are made one at a time. */
    private val changing = Mutex()

    /** A menu opened on [item]. */
    fun onMenuOpened(item: GifItem) {
        val own = item.source == GifSource.LOCAL
        _ui.update {
            it.copy(page = OwnStickerPage.MENU, addonPacks = if (own) host.addonPacks() else emptySet())
        }
    }

    /** Back: from the preview or a list of packs to the menu. False on the menu itself. */
    fun back(): Boolean {
        if (_ui.value.page == OwnStickerPage.MENU) return false
        _ui.update { it.copy(page = OwnStickerPage.MENU) }
        return true
    }

    fun onAction(action: OwnStickerAction) {
        when (action) {
            is OwnStickerAction.Show -> {
                host.haptic()
                _ui.update { it.copy(page = action.page) }
            }
            OwnStickerAction.ToStart -> change(::toStart)
            is OwnStickerAction.MoveTo -> change { pack, sticker -> move(pack, sticker, action.packId) }
            is OwnStickerAction.CopyTo -> change { pack, sticker -> copy(pack, sticker, action.packId) }
            OwnStickerAction.Delete -> change(::delete)
            is OwnStickerAction.Undo -> undo(action.offered)
            is OwnStickerAction.UndoOver -> endUndo(action.offered)
            OwnStickerAction.PanelShown -> publishUndo()
        }
    }

    // ---- changes --------------------------------------------------------

    /**
     * What came of a change: what to say, if anything, and, when the sticker's
     * grid item is not what it was ([moved]), what it is now ([now], null once deleted).
     */
    private class Outcome(
        @get:StringRes val message: Int? = null,
        val pack: String = "",
        val moved: Boolean = false,
        val now: GifItem? = null,
    )

    private fun change(make: (StickerPack, CustomSticker) -> Outcome) {
        val item = host.menuItem?.takeIf { it.source == GifSource.LOCAL } ?: return
        host.haptic()
        host.closeMenu()
        scope.launch {
            val outcome = offMain {
                val found = host.store.findByItemId(item.id)
                if (found == null) {
                    Outcome(R.string.ime_service_sticker_missing_toast)
                } else {
                    make(found.first, found.second)
                }
            }
            if (outcome.moved) host.onStickerMoved(item.id, outcome.now)
            publishUndo()
            host.onPacksChanged()
            outcome.message?.let { host.toast(it, outcome.pack) }
        }
    }

    private fun toStart(pack: StickerPack, sticker: CustomSticker): Outcome {
        // As far as a pack can reach; the store stops at its start.
        host.store.reorderSticker(pack.id, sticker.id, -StickerPackStore.MAX_STICKERS_PER_PACK)
        return Outcome(R.string.ime_sticker_to_start_toast, pack.name)
    }

    private fun move(pack: StickerPack, sticker: CustomSticker, to: String): Outcome {
        val target = host.store.pack(to) ?: return Outcome(R.string.ime_service_sticker_pack_missing_toast)
        if (!host.store.moveSticker(pack.id, sticker.id, to)) return refused(to)
        return Outcome(
            R.string.ime_sticker_moved_toast,
            target.name,
            moved = true,
            now = host.store.asGifItem(to, sticker),
        )
    }

    private fun copy(pack: StickerPack, sticker: CustomSticker, to: String): Outcome {
        val target = host.store.pack(to) ?: return Outcome(R.string.ime_service_sticker_pack_missing_toast)
        if (host.store.copyStickers(pack.id, setOf(sticker.id), to) == 0) return refused(to)
        return Outcome(R.string.ime_sticker_copied_toast, target.name)
    }

    /** Why the store did not put the sticker in pack [to]. */
    private fun refused(to: String): Outcome {
        val size = host.store.pack(to)?.stickers?.size
            ?: return Outcome(R.string.ime_service_sticker_pack_missing_toast)
        val full = size >= StickerPackStore.MAX_STICKERS_PER_PACK
        return Outcome(if (full) R.string.ime_service_sticker_pack_full_toast else R.string.ime_sticker_change_failed_toast)
    }

    private fun delete(pack: StickerPack, sticker: CustomSticker): Outcome =
        if (host.store.detachSticker(pack.id, sticker.id) == null) {
            Outcome(R.string.ime_sticker_change_failed_toast)
        } else {
            // The Undo bar says the rest.
            Outcome(moved = true)
        }

    // ---- undo -----------------------------------------------------------

    private fun undo(offered: List<DetachedSticker>) {
        if (!takeOffer(offered)) return
        host.haptic()
        scope.launch {
            val back = offMain {
                // The last one out goes back first, so each place still means what it did.
                offered.asReversed().count { host.store.reattachSticker(it) }
            }
            publishUndo()
            host.onPacksChanged()
            if (back < offered.size) host.toast(R.string.ime_sticker_undo_failed_toast)
        }
    }

    private fun endUndo(offered: List<DetachedSticker>) {
        if (!takeOffer(offered)) return
        scope.launch {
            offMain { offered.forEach(host.store::discardSticker) }
            publishUndo()
        }
    }

    /**
     * Takes [offered] off the bar. False when it was already answered: a
     * second tap, or the time running out as Undo was tapped. A sticker
     * deleted since the bar was drawn is not in [offered] and keeps its Undo.
     */
    private fun takeOffer(offered: List<DetachedSticker>): Boolean {
        if (offered.isEmpty() || !_ui.value.undo.containsAll(offered)) return false
        _ui.update { it.copy(undo = it.undo - offered.toSet()) }
        return true
    }

    private fun publishUndo() {
        _ui.update { it.copy(undo = host.store.detachedStickers(), undoMs = host.undoMs) }
    }

    private suspend fun <T> offMain(work: () -> T): T = changing.withLock { withContext(io) { work() } }
}
