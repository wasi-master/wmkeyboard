package com.wasimaster.wmkeyboard.core.media.gallery

import java.text.Collator
import java.util.Locale

/** How the gallery's album list is sorted (#1638). */
enum class AlbumSort {
    /** The phone's folders biggest first, and the Immich server's albums by name: the order the list is read in. */
    DEFAULT,

    /** By name, A to Z in the app's language. */
    NAME,

    /** By [GalleryAlbum.modifiedSec], the latest first. */
    DATE,
}

/**
 * The album list as it is shown: sorted, and narrowed to a search.
 *
 * Only albums with a name of their own move: the phone's folders among
 * themselves, and the Immich server's albums among themselves. The tool's
 * collections keep their places at the top, and the server's whole timeline
 * its place before the server's albums.
 */
object AlbumOrder {

    private val SORTED = setOf(AlbumKind.BUCKET, AlbumKind.IMMICH_ALBUM)

    /** Whether any sort could change the list: there are two folders, or two Immich albums. */
    fun sortable(albums: List<GalleryAlbum>): Boolean =
        SORTED.any { kind -> albums.count { it.kind == kind } > 1 }

    /** Compares names as [locale]'s readers expect, whatever their case. */
    fun collator(locale: Locale): Collator =
        Collator.getInstance(locale).apply { strength = Collator.SECONDARY }

    /**
     * [albums] in [sort]'s order, less those whose name [query] does not
     * match. [names] are the names on screen, one for each album: the
     * collections' come from the app's strings.
     *
     * Equal dates go by name, and equal names by how they are written, then
     * by path and id, so the order is the same every time.
     */
    fun shown(
        albums: List<GalleryAlbum>,
        names: List<String>,
        sort: AlbumSort,
        query: String,
        collator: Collator,
    ): List<GalleryAlbum> {
        class Row(val album: GalleryAlbum, val name: String) {
            val key by lazy(LazyThreadSafetyMode.NONE) { collator.getCollationKey(name) }
        }
        val match = NameMatch(query)
        val rows = albums.zip(names, ::Row).filter { match.isEmpty || match.matches(it.name) }
        val byName = compareBy<Row> { it.key }.thenBy { it.name }.thenBy { it.album.path }.thenBy { it.album.id }
        val order = when (sort) {
            AlbumSort.DEFAULT -> return rows.map { it.album }
            AlbumSort.NAME -> byName
            AlbumSort.DATE -> compareByDescending<Row> { it.album.modifiedSec }.then(byName)
        }
        val sorted = rows.filter { it.album.kind in SORTED }
            .groupBy { it.album.kind }
            .mapValues { (_, same) -> same.sortedWith(order).iterator() }
        return rows.map { row -> (sorted[row.album.kind]?.next() ?: row).album }
    }
}
