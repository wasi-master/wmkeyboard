package com.wasimaster.wmkeyboard.ime

import com.wasimaster.wmkeyboard.core.settings.MediaOpenOn
import com.wasimaster.wmkeyboard.core.tools.MediaCategories
import com.wasimaster.wmkeyboard.core.tools.MediaTarget

/** What a GIF or sticker panel is on: the text in its search box and the lit chip. */
internal data class MediaSpot(val query: String = "", val category: String? = null)

/**
 * What the GIF and sticker panels open on, and go back to when their search
 * box is emptied (#1660, #1661), by [MediaOpenOn].
 *
 * Trending is never left out of an answer, only not asked for. Every request
 * made with nothing searched for passes [holdsBack] first, or
 * [asksForCategories] for the chips.
 */
internal object MediaLanding {

    /** Whether the panels show Trending: its chip, and its GIFs while nothing is searched for. */
    fun showsTrending(openOn: MediaOpenOn): Boolean = openOn == MediaOpenOn.TRENDING

    /**
     * The chip the panel goes back to with nothing searched for, or null for
     * none. Not in a [secure] field, which shows nothing of what was sent
     * before until it is asked to.
     */
    fun home(openOn: MediaOpenOn, sticker: Boolean, secure: Boolean): String? =
        MediaCategories.RECENT.takeIf { openOn == MediaOpenOn.RECENT_GIFS && !sticker && !secure }

    /**
     * What the panel opens on. [kept] is what it was left on, empty when that
     * is not remembered. [staged] is the search of the chip that opened it,
     * which wins over both.
     */
    fun opening(
        openOn: MediaOpenOn,
        sticker: Boolean,
        secure: Boolean,
        kept: MediaSpot,
        staged: String?,
    ): MediaSpot = when (openOn) {
        MediaOpenOn.TRENDING -> if (staged == null) kept else kept.copy(query = staged)
        MediaOpenOn.RECENT_GIFS ->
            if (staged == null) MediaSpot(category = home(openOn, sticker, secure)) else MediaSpot(staged)
        MediaOpenOn.NOTHING -> when {
            staged != null -> MediaSpot(staged)
            // A chip whose search was cleared: there is nothing to go back to.
            kept.query.isBlank() && !MediaCategories.isOwnChip(kept.category) -> MediaSpot()
            else -> kept
        }
    }

    /**
     * Whether fetching [query] is held back: nothing is searched for, so a
     * provider would answer with its trending, or with what it has in place of
     * one, and the panel doesn't show that. Packs on the phone always show.
     */
    fun holdsBack(openOn: MediaOpenOn, query: String, onDevice: Boolean): Boolean =
        !showsTrending(openOn) && query.isBlank() && !onDevice

    /** [holdsBack] for a grid that asks [targets]. */
    fun holdsBack(openOn: MediaOpenOn, query: String, targets: List<MediaTarget>): Boolean =
        holdsBack(openOn, query, targets.all { it.onDevice })

    /**
     * Whether [target] is asked for its categories. They are asked for as the
     * panel opens, and GIPHY's for stickers are its trending searches, so
     * without Trending the built-in ones are shown instead.
     */
    fun asksForCategories(openOn: MediaOpenOn, target: MediaTarget): Boolean =
        showsTrending(openOn) || target.onDevice
}

/** [MediaLanding.home] for the panel and the field of this state. */
internal fun KeyboardUiState.mediaHome(): String? =
    MediaLanding.home(settings.gif.openOn, sticker = panel == PanelMode.STICKER, secure = secureField)
