package com.wasimaster.wmkeyboard.ime.ui.gallery

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Check
import com.wasimaster.wmkeyboard.core.media.gallery.AlbumOrder
import com.wasimaster.wmkeyboard.core.media.gallery.AlbumSort
import com.wasimaster.wmkeyboard.core.media.gallery.GalleryAlbum
import com.wasimaster.wmkeyboard.core.theme.FrostSurface
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.ime.FocusRegion
import com.wasimaster.wmkeyboard.ime.KeyboardUiState
import com.wasimaster.wmkeyboard.ime.PanelMode
import com.wasimaster.wmkeyboard.ime.R
import com.wasimaster.wmkeyboard.ime.gallery.GalleryAction
import com.wasimaster.wmkeyboard.ime.gallery.GalleryUi
import com.wasimaster.wmkeyboard.ime.ui.LocalKbTheme
import com.wasimaster.wmkeyboard.ime.ui.PanelFocusTarget
import com.wasimaster.wmkeyboard.ime.ui.cardShape
import com.wasimaster.wmkeyboard.ime.ui.chipBorder
import com.wasimaster.wmkeyboard.ime.ui.focusRing
import com.wasimaster.wmkeyboard.ime.ui.frostGlass

/** The album list, dropped over the grid from the album chip: sorted, and narrowed to its search (#1638). */
@Composable
internal fun AlbumSheet(state: KeyboardUiState, ui: GalleryUi, act: (GalleryAction) -> Unit) {
    val kb = LocalKbTheme.current
    if (!ui.albumsOpen) PanelFocusTarget(PanelMode.GALLERY, count = 0, columns = 1) {}
    AnimatedVisibility(
        visible = ui.albumsOpen,
        enter = fadeIn(tween(if (kb.reduceMotion) 0 else 150)) + slideInVertically(tween(if (kb.reduceMotion) 0 else 200)) { -it / 8 },
        exit = fadeOut(tween(if (kb.reduceMotion) 0 else 120)),
    ) {
        val sort = state.settings.gallery.albumSort
        val query = ui.albumQuery.orEmpty()
        val albums = shownAlbums(ui.albums, sort, query)
        val grid = rememberLazyGridState()
        val columns by remember { derivedStateOf { grid.layoutInfo.maxSpan.coerceAtLeast(1) } }
        val focused = state.focusedIndex(FocusRegion.RESULTS)
        if (ui.albumsOpen) {
            PanelFocusTarget(PanelMode.GALLERY, count = if (state.galleryText == null) albums.size else 0, columns = columns) { index ->
                albums.getOrNull(index)?.let { act(GalleryAction.OpenAlbum(it)) }
            }
        }
        // Back to the top for another order or other words.
        LaunchedEffect(sort, query) { grid.scrollToItem(0) }
        LaunchedEffect(focused) {
            if (focused != null && focused in albums.indices && grid.layoutInfo.visibleItemsInfo.none { it.index == focused }) {
                grid.scrollToItem(focused)
            }
        }
        Box(Modifier.fillMaxSize().background(kb.board)) {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(104.dp),
                state = grid,
                contentPadding = PaddingValues(10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                itemsIndexed(albums, key = { _, album -> album.kind.name + ":" + album.id }) { index, album ->
                    AlbumTile(
                        album = album,
                        selected = album.kind == ui.album.kind && album.id == ui.album.id,
                        focused = index == focused,
                    ) { act(GalleryAction.OpenAlbum(album)) }
                }
            }
            if (albums.isEmpty() && query.isNotEmpty()) {
                Text(
                    stringResource(R.string.ime_gallery_search_albums_none),
                    color = kb.secondaryText,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.Center).padding(24.dp),
                )
            }
        }
    }
}

/** [albums] as the list shows them, by the names on screen; worked out again only when something it depends on changes. */
@Composable
private fun shownAlbums(albums: List<GalleryAlbum>, sort: AlbumSort, query: String): List<GalleryAlbum> {
    val names = albums.map { albumName(it) }
    val locale = LocalConfiguration.current.locales[0]
    return remember(albums, names, sort, query, locale) {
        AlbumOrder.shown(albums, names, sort, query, AlbumOrder.collator(locale))
    }
}

@Composable
private fun AlbumTile(album: GalleryAlbum, selected: Boolean, focused: Boolean, onClick: () -> Unit) {
    val kb = LocalKbTheme.current
    val shape = RoundedCornerShape(14.dp)
    Column(Modifier.clickable(onClick = onClick)) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(shape)
                .background(kb.chip)
                .focusRing(focused, shape),
        ) {
            album.cover?.let {
                AsyncImage(
                    model = MediaThumb(it, album.coverIsVideo, TILE_PX),
                    contentDescription = null,
                    imageLoader = rememberGalleryImageLoader(),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            if (selected) {
                Box(Modifier.fillMaxSize().background(kb.accent.copy(alpha = 0.25f)))
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            albumName(album),
            color = if (selected) kb.accent else kb.suggestionText,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(album.count.toString(), color = kb.secondaryText, fontSize = 11.sp)
    }
}

/**
 * The album list's orders, in a card under the header's sort button (#1638).
 * Drawn in the panel like the ⋮ menu. [focused] is the row the hardware focus
 * ring is on.
 */
@Composable
internal fun AlbumSortMenu(sort: AlbumSort, focused: Int?, modifier: Modifier, pick: (AlbumSort) -> Unit) {
    val kb = LocalKbTheme.current
    val shape = kb.cardShape()
    Column(
        modifier
            .widthIn(min = 200.dp, max = 280.dp)
            .clip(shape)
            .frostGlass(kb, shape, FrostSurface.CARDS)
            .background(kb.popup)
            .chipBorder(kb, shape)
            .verticalScroll(rememberScrollState())
            .selectableGroup()
            .padding(vertical = 4.dp),
    ) {
        AlbumSort.entries.forEachIndexed { index, order ->
            AlbumSortRow(stringResource(sortLabel(order)), selected = order == sort, focused = index == focused) { pick(order) }
        }
    }
}

@Composable
private fun AlbumSortRow(label: String, selected: Boolean, focused: Boolean, onClick: () -> Unit) {
    val kb = LocalKbTheme.current
    val color = if (selected) kb.accent else kb.popupText
    Row(
        Modifier
            .fillMaxWidth()
            .focusRing(focused, RectangleShape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            color = color,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(12.dp))
        // The mark's room is kept in every row, so the card is as wide whichever is picked.
        Box(Modifier.size(18.dp)) {
            if (selected) Icon(Icons.Outlined.Check, contentDescription = null, tint = color, modifier = Modifier.fillMaxSize())
        }
    }
}

private fun sortLabel(sort: AlbumSort): Int = when (sort) {
    AlbumSort.DEFAULT -> R.string.ime_gallery_sort_default
    AlbumSort.NAME -> R.string.ime_gallery_sort_name
    AlbumSort.DATE -> R.string.ime_gallery_sort_date
}

private const val TILE_PX = 320
