package com.wasimaster.wmkeyboard.ime

import com.wasimaster.wmkeyboard.core.tools.GifItem
import com.wasimaster.wmkeyboard.core.tools.GifSaving
import com.wasimaster.wmkeyboard.core.tools.GifSources

/**
 * The GIF panel's favourites and recent GIFs as the grid shows them.
 *
 * The store keeps a GIPHY GIF by its id alone ([GifSaving.keptById]), so its
 * GIFs are asked for again here, all in one go, each time the list is shown.
 * One GIPHY no longer has, or that cannot be asked for now (no GIPHY row with
 * a key, no connection, an error), is left off the grid and stays in the
 * list for the next time. Then each provider's GIFs are put together
 * ([GifSources.bySource]), so no row of the grid mixes providers.
 */
internal object LiveGifCollections {

    /**
     * [stored], a list as the store has it, ready for the grid. [giphyKey] is
     * the key of the user's GIPHY row, or null when GIPHY cannot be asked;
     * [fetch] is [com.wasimaster.wmkeyboard.core.tools.GiphyClient.byIds].
     * Blocking; call off the main thread. Never throws.
     */
    fun forGrid(
        stored: List<GifItem>,
        giphyKey: String?,
        fetch: (List<String>, String) -> List<GifItem>,
    ): List<GifItem> {
        val wanted = stored.filter(GifSaving::needsLookup)
        if (wanted.isEmpty()) return GifSources.bySource(stored)
        val found = if (giphyKey.isNullOrBlank()) {
            emptyMap()
        } else {
            runCatching { fetch(wanted.map { it.id }, giphyKey) }.getOrDefault(emptyList()).associateBy { it.id }
        }
        val shown = stored.mapNotNull { item -> if (GifSaving.needsLookup(item)) found[item.id] else item }
        return GifSources.bySource(shown)
    }
}
