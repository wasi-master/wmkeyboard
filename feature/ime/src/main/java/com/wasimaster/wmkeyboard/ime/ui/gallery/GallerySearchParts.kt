package com.wasimaster.wmkeyboard.ime.ui.gallery

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wasimaster.wmkeyboard.core.media.gallery.AlbumKind
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.ime.R
import com.wasimaster.wmkeyboard.ime.gallery.GalleryAction
import com.wasimaster.wmkeyboard.ime.gallery.GallerySearchBy
import com.wasimaster.wmkeyboard.ime.gallery.GalleryTextField
import com.wasimaster.wmkeyboard.ime.gallery.GalleryUi
import com.wasimaster.wmkeyboard.ime.ui.LocalKbTheme
import com.wasimaster.wmkeyboard.ime.ui.ToolPanelChip
import com.wasimaster.wmkeyboard.ime.ui.clock.PillButton
import com.wasimaster.wmkeyboard.ime.ui.kit.PanelMetrics

/** Whether the two photo searches are there to choose between: in a photo search, where both work (#1638). */
internal fun choosesSearch(ui: GalleryUi, typing: GalleryTextField?): Boolean =
    ui.canSearchMeaning && !ui.albumsOpen && (typing == GalleryTextField.SEARCH || ui.search != null)

/** How tall the panel is over the keys while [field] is typed into. */
internal fun typingHeight(ui: GalleryUi, field: GalleryTextField?): Dp = when (field) {
    // A row or two of what the search finds, over the keys, and the choice of search where there is one.
    GalleryTextField.SEARCH -> 240.dp + if (choosesSearch(ui, field)) SearchByHeight else 0.dp
    // A row of albums, with their names.
    GalleryTextField.LAYER, GalleryTextField.ALBUMS -> 300.dp
    GalleryTextField.CAPTION, null -> 200.dp
}

/** What the empty search box says: what is looked at, and where. */
internal fun searchHint(ui: GalleryUi): Int = when {
    ui.searchBy == GallerySearchBy.MEANING -> R.string.ime_gallery_search_hint
    ui.album.kind == AlbumKind.RECENTS -> R.string.ime_gallery_search_name_hint
    ui.album.kind == AlbumKind.IMMICH -> R.string.ime_gallery_search_name_immich_hint
    else -> R.string.ime_gallery_search_name_album_hint
}

/** What a photo search looks at: what photos show, or file names. */
@Composable
internal fun SearchByRow(by: GallerySearchBy, act: (GalleryAction) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = PanelMetrics.RowInset, vertical = PanelMetrics.RowGap),
        horizontalArrangement = Arrangement.spacedBy(PanelMetrics.ChipGap),
    ) {
        ToolPanelChip(stringResource(R.string.ime_gallery_search_by_meaning), selected = by == GallerySearchBy.MEANING) {
            act(GalleryAction.SearchBy(GallerySearchBy.MEANING))
        }
        ToolPanelChip(stringResource(R.string.ime_gallery_search_by_name), selected = by == GallerySearchBy.NAME) {
            act(GalleryAction.SearchBy(GallerySearchBy.NAME))
        }
    }
}

/** The grid with nothing in it: why, and after a search by name in one album, the offer to look in all of them. */
@Composable
internal fun EmptyGrid(ui: GalleryUi, act: (GalleryAction) -> Unit, modifier: Modifier) {
    val kb = LocalKbTheme.current
    Column(
        modifier.padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            stringResource(emptyGridText(ui)),
            color = kb.secondaryText,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
        )
        if (ui.canSearchEverywhere) {
            PillButton(stringResource(R.string.ime_gallery_search_name_everywhere)) { act(GalleryAction.SearchEverywhere) }
        }
    }
}

private fun emptyGridText(ui: GalleryUi): Int {
    val search = ui.search
    return when {
        search?.showing != true -> R.string.ime_gallery_empty_album
        search.failed -> R.string.ime_gallery_notice_immich_failed
        search.by == GallerySearchBy.NAME -> R.string.ime_gallery_search_name_none
        else -> R.string.ime_gallery_search_none
    }
}

/** [SearchByRow]'s height. */
private val SearchByHeight = PanelMetrics.Chip + PanelMetrics.RowGap * 2
