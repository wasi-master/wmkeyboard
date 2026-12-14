package com.wasimaster.wmkeyboard.ime.ui.gallery

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.wasimaster.wmkeyboard.core.ui.pluralStringResource
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.ime.ui.frostGlass
import com.wasimaster.wmkeyboard.core.theme.FrostSurface
import com.wasimaster.wmkeyboard.core.icons.symbols.automirrored.outlined.Sort
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Close
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.ExpandMore
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.FileOpen
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.MoreVert
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.PhotoLibrary
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Search
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Settings
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.UnfoldLess
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.UnfoldMore
import com.wasimaster.wmkeyboard.core.media.gallery.AlbumKind
import com.wasimaster.wmkeyboard.core.media.gallery.AlbumSort
import com.wasimaster.wmkeyboard.core.media.gallery.GalleryAlbum
import com.wasimaster.wmkeyboard.core.media.gallery.GalleryFilter
import com.wasimaster.wmkeyboard.core.media.gallery.GalleryStore
import com.wasimaster.wmkeyboard.core.settings.GalleryCaption
import com.wasimaster.wmkeyboard.ime.FocusRegion
import com.wasimaster.wmkeyboard.ime.KeyboardUiState
import com.wasimaster.wmkeyboard.ime.PanelMode
import com.wasimaster.wmkeyboard.ime.PermissionBars
import com.wasimaster.wmkeyboard.ime.R
import com.wasimaster.wmkeyboard.ime.gallery.GalleryAction
import com.wasimaster.wmkeyboard.ime.gallery.GalleryCallbacks
import com.wasimaster.wmkeyboard.ime.gallery.GalleryNotice
import com.wasimaster.wmkeyboard.ime.gallery.GalleryTextField
import com.wasimaster.wmkeyboard.ime.gallery.GalleryUi
import com.wasimaster.wmkeyboard.ime.gallery.immich.ImmichLibrary
import com.wasimaster.wmkeyboard.ime.ui.FullBleedTool
import com.wasimaster.wmkeyboard.ime.ui.LocalKbTheme
import com.wasimaster.wmkeyboard.ime.ui.PanelFocusTarget
import com.wasimaster.wmkeyboard.ime.ui.ToolPanelChip
import com.wasimaster.wmkeyboard.ime.ui.cardShape
import com.wasimaster.wmkeyboard.ime.ui.chipBorder
import com.wasimaster.wmkeyboard.ime.ui.clock.PermissionBanner
import com.wasimaster.wmkeyboard.ime.ui.clock.EmptyState
import com.wasimaster.wmkeyboard.ime.ui.clock.PillButton
import com.wasimaster.wmkeyboard.ime.ui.clock.clockChip
import com.wasimaster.wmkeyboard.ime.ui.clock.permissionBarQuiet
import com.wasimaster.wmkeyboard.ime.ui.kit.PanelField
import com.wasimaster.wmkeyboard.ime.ui.kit.PanelHeaderButton
import com.wasimaster.wmkeyboard.ime.ui.kit.PanelHeaderChips
import com.wasimaster.wmkeyboard.ime.ui.kit.PanelHeaderGap
import com.wasimaster.wmkeyboard.ime.ui.kit.panelHeaderField
import com.wasimaster.wmkeyboard.ime.ui.kit.panelTabHeight

/**
 * The gallery tool (#708): the phone's photos and videos in a sheet that
 * opens at the keyboard's height and grows to nearly the whole screen, like
 * Telegram's attach sheet. Albums and a filter up top, the grid, and once
 * something is picked a bar to caption, size and send it. The viewer and the
 * editor take the whole sheet at its tallest.
 */
@Composable
internal fun GalleryPanel(
    state: KeyboardUiState,
    callbacks: GalleryCallbacks,
    onClose: () -> Unit,
) {
    val ui by callbacks.state.collectAsState()
    val act = callbacks.onAction
    val settings = state.settings.gallery
    val typing = state.galleryText
    val tall = ui.expanded || ui.viewer != null || ui.editor != null
    val screen = LocalConfiguration.current.screenHeightDp.dp

    // The header's ⋮ menu and the album list's sort menu, drawn inside the
    // sheet rather than as popup windows, which would sit over the app behind
    // the keyboard.
    var overflow by remember { mutableStateOf(false) }
    var sorting by remember(ui.canSortAlbums) { mutableStateOf(false) }
    val sortAlbums = { sort: AlbumSort ->
        sorting = false
        act(GalleryAction.SortAlbums(sort))
    }

    DisposableEffect(Unit) { onDispose { trimGalleryImageMemory() } }

    PanelFocusTarget(
        panel = PanelMode.GALLERY,
        region = FocusRegion.CHIPS,
        count = if (ui.showsFilters) GalleryFilter.entries.size else 0,
        columns = GalleryFilter.entries.size,
    ) { index -> GalleryFilter.entries.getOrNull(index)?.let { act(GalleryAction.SetFilter(it)) } }
    HeaderFocus(ui, typing == null, sorting, openSort = { sorting = true }, sort = sortAlbums, act = act)

    FullBleedTool(
        state = state,
        title = "",
        onClose = onClose,
        extraHeight = if (tall) screen else 0.dp,
        compact = typing != null,
        compactHeight = typingHeight(ui, typing?.field),
        headerHidden = ui.viewer != null || ui.editor != null,
        headerActions = {
            when (typing?.field) {
                GalleryTextField.CAPTION -> TypingHeader(typing.text, stringResource(R.string.ime_gallery_caption_hint), act)
                GalleryTextField.SEARCH ->
                    TypingHeader(typing.text, stringResource(searchHint(ui)), act, pending = ui.search?.pending == true)
                GalleryTextField.ALBUMS ->
                    TypingHeader(typing.text, stringResource(R.string.ime_gallery_search_albums_hint), act)
                GalleryTextField.LAYER, null ->
                    Header(state, ui, act, onSort = { sorting = !sorting }) { overflow = !overflow }
            }
        },
    ) {
        Box(Modifier.fillMaxSize()) {
            // An Immich server is browsable without the phone's photos (#1205).
            if (ui.access == GalleryStore.Access.NONE && !ui.immich) {
                NoAccess(act)
            } else {
                Column(Modifier.fillMaxSize()) {
                    // Either can be told "Don't ask again" (#1718).
                    if (ui.access == GalleryStore.Access.PARTIAL && !permissionBarQuiet(PermissionBars.GALLERY_PARTIAL)) {
                        Box(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                            PermissionBanner(
                                id = PermissionBars.GALLERY_PARTIAL,
                                text = stringResource(R.string.ime_gallery_partial_body),
                                action = stringResource(R.string.ime_gallery_partial_action),
                            ) { act(GalleryAction.AskPermission) }
                        }
                    } else if (ui.access != GalleryStore.Access.PARTIAL && ui.videosWithheld &&
                        !permissionBarQuiet(PermissionBars.GALLERY_VIDEOS)
                    ) {
                        Box(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                            PermissionBanner(
                                id = PermissionBars.GALLERY_VIDEOS,
                                text = stringResource(R.string.ime_gallery_videos_body),
                                action = stringResource(R.string.ime_gallery_videos_action),
                            ) { act(GalleryAction.AskPermission) }
                        }
                    }
                    if (choosesSearch(ui, typing?.field)) SearchByRow(ui.searchBy, act)
                    GalleryGrid(
                        ui = ui,
                        settings = settings,
                        act = act,
                        bottomPadding = if (ui.selection.isNotEmpty()) SendBarHeight else 0.dp,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            AnimatedVisibility(
                visible = ui.selection.isNotEmpty(),
                enter = slideInVertically(tween(motion(state, 220))) { it } + fadeIn(tween(motion(state, 160))),
                exit = slideOutVertically(tween(motion(state, 180))) { it } + fadeOut(tween(motion(state, 140))),
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                GallerySelectionBar(ui, typing, settings.caption, act)
            }

            Scrimmed(ui.sendMenuOpen, onDismiss = { act(GalleryAction.SendMenu(false)) }) {
                SendMenu(
                    hasCaption = ui.caption.isNotBlank() && settings.caption != GalleryCaption.OFF,
                    canShareToApp = true,
                    canUploadToImmich = ui.immich && ui.selection.any { !it.isRemote && it.bucketId != ImmichLibrary.REMOTE_BUCKET },
                    act = act,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 8.dp, bottom = SendBarHeight - 40.dp),
                )
            }

            AlbumSheet(state, ui, act)

            Scrimmed(sorting, onDismiss = { sorting = false }) {
                AlbumSortMenu(
                    sort = settings.albumSort,
                    focused = state.focusedIndex(FocusRegion.ACTIONS),
                    modifier = Modifier.align(Alignment.TopEnd).padding(end = 6.dp, top = 2.dp),
                    pick = sortAlbums,
                )
            }

            Scrimmed(overflow, onDismiss = { overflow = false }) {
                OverflowMenu(Modifier.align(Alignment.TopEnd).padding(end = 6.dp, top = 2.dp)) { action ->
                    overflow = false
                    act(action)
                }
            }

            ui.peek?.let { Peek(it) }

            Scrimmed(ui.askFallback > 0, onDismiss = { act(GalleryAction.FallbackChoice(null)) }) {
                FallbackCard(ui.askFallback, act, Modifier.align(Alignment.Center))
            }

            ui.viewer?.let { GalleryViewer(ui, it, showPath = !state.deviceLocked, act = act) }
            ui.editor?.let { GalleryEditor(state, ui, it, callbacks) }

            // Over the viewer and the editor too, which say "saved" as well;
            // clear of their top bars there.
            val fullSheet = ui.viewer != null || ui.editor != null
            NoticeLine(ui.notice, Modifier.align(Alignment.TopCenter).padding(top = if (fullSheet) 56.dp else 8.dp)) {
                act(GalleryAction.NoticeDismiss)
            }
        }
    }
}

private fun motion(state: KeyboardUiState, ms: Int): Int = if (state.settings.reduceMotion) 0 else ms

/**
 * What the hardware focus ring reaches in the header: the search, and the
 * album list's sort button or, while it is open, its menu (#1638). Nothing
 * while a text box has the keys.
 */
@Composable
private fun HeaderFocus(
    ui: GalleryUi,
    keysFree: Boolean,
    sorting: Boolean,
    openSort: () -> Unit,
    sort: (AlbumSort) -> Unit,
    act: (GalleryAction) -> Unit,
) {
    PanelFocusTarget(PanelMode.GALLERY, count = if (keysFree && ui.canSearch) 1 else 0, columns = 1, region = FocusRegion.SEARCH) {
        act(GalleryAction.SearchFocus)
    }
    val actions = when {
        !keysFree || !ui.canSortAlbums -> 0
        sorting -> AlbumSort.entries.size
        else -> 1
    }
    PanelFocusTarget(PanelMode.GALLERY, count = actions, columns = 1, region = FocusRegion.ACTIONS) { index ->
        if (sorting) AlbumSort.entries.getOrNull(index)?.let(sort) else openSort()
    }
}

/** The header: the album picker, the kind filter, and the sheet's own buttons. */
@Composable
private fun RowScope.Header(
    state: KeyboardUiState,
    ui: GalleryUi,
    act: (GalleryAction) -> Unit,
    onSort: () -> Unit,
    onMore: () -> Unit,
) {
    PanelHeaderChips {
        val query = ui.headerQuery
        // Beside the album list's own search it still closes the list.
        if (query == null || ui.albumsOpen) AlbumChip(ui.album, ui.albumsOpen) { act(GalleryAction.ToggleAlbums) }
        if (query != null) {
            // The query stays up top while its results are shown: a tap
            // types into it again, the cross gives back what was there.
            SearchChip(query, onClick = { act(GalleryAction.SearchFocus) }) { act(GalleryAction.ClearSearch) }
        }
        if (ui.showsFilters) FilterChips(ui, act)
    }
    if (ui.canSearch && ui.headerQuery == null) {
        PanelHeaderButton(
            Icons.Outlined.Search,
            stringResource(if (ui.albumsOpen) R.string.ime_gallery_search_albums_desc else R.string.ime_gallery_search_desc),
            focused = state.focusedIndex(FocusRegion.SEARCH) != null,
        ) { act(GalleryAction.SearchFocus) }
        PanelHeaderGap()
    }
    if (ui.canSortAlbums) {
        PanelHeaderButton(
            Icons.AutoMirrored.Outlined.Sort,
            stringResource(R.string.ime_gallery_sort_desc),
            focused = state.focusedIndex(FocusRegion.ACTIONS) != null,
            onClick = onSort,
        )
        PanelHeaderGap()
    }
    PanelHeaderButton(
        if (ui.expanded) Icons.Outlined.UnfoldLess else Icons.Outlined.UnfoldMore,
        stringResource(if (ui.expanded) R.string.ime_gallery_collapse_desc else R.string.ime_gallery_expand_desc),
    ) { act(GalleryAction.ToggleExpanded) }
    PanelHeaderGap()
    PanelHeaderButton(Icons.Outlined.MoreVert, stringResource(R.string.ime_gallery_more_desc)) { onMore() }
}

@Composable
private fun FilterChips(ui: GalleryUi, act: (GalleryAction) -> Unit) {
    GalleryFilter.entries.forEach { f ->
        if (f == GalleryFilter.VIDEOS && !ui.albums.any { it.kind == AlbumKind.VIDEOS }) return@forEach
        ToolPanelChip(stringResource(filterLabel(f)), selected = ui.filter == f) { act(GalleryAction.SetFilter(f)) }
    }
}

@Composable
private fun OverflowMenu(modifier: Modifier, pick: (GalleryAction) -> Unit) {
    val kb = LocalKbTheme.current
    val shape = kb.cardShape()
    Column(
        modifier
            .widthIn(min = 200.dp)
            .clip(shape)
            .frostGlass(kb, shape, FrostSurface.CARDS)
            .background(kb.popup)
            .chipBorder(kb, shape)
            .padding(vertical = 4.dp),
    ) {
        OverflowRow(Icons.Outlined.PhotoLibrary, stringResource(R.string.ime_gallery_browse_all)) { pick(GalleryAction.PickWithSystem) }
        OverflowRow(Icons.Outlined.FileOpen, stringResource(R.string.ime_gallery_files)) { pick(GalleryAction.PickFiles) }
        OverflowRow(Icons.Outlined.Settings, stringResource(R.string.ime_gallery_settings)) { pick(GalleryAction.OpenSettings) }
    }
}

@Composable
private fun OverflowRow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    val kb = LocalKbTheme.current
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = kb.popupText, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(12.dp))
        Text(label, color = kb.popupText, fontSize = 14.sp)
    }
}

/**
 * While the caption or the search has the keys, the header is the box and a
 * Done. [pending]: a search is still being answered.
 */
@Composable
private fun RowScope.TypingHeader(text: String, placeholder: String, act: (GalleryAction) -> Unit, pending: Boolean = false) {
    val kb = LocalKbTheme.current
    PanelField(
        query = text,
        placeholder = placeholder,
        active = true,
        textColor = kb.suggestionText,
        placeholderColor = kb.secondaryText,
        modifier = panelHeaderField(),
    ) {
        if (pending) {
            CircularProgressIndicator(
                Modifier.padding(start = 6.dp).size(14.dp),
                color = kb.secondaryText,
                strokeWidth = 1.5.dp,
            )
        }
    }
    ToolPanelChip(stringResource(R.string.ime_gallery_done), selected = true) { act(GalleryAction.TextDone) }
    PanelHeaderGap()
}

/** A search's query, in place of the album and the filters, with a cross to end it. */
@Composable
private fun SearchChip(query: String, onClick: () -> Unit, onClear: () -> Unit) {
    val kb = LocalKbTheme.current
    Row(
        Modifier
            .clockChip(selected = true)
            .clickable(onClick = onClick)
            .heightIn(min = panelTabHeight())
            .padding(start = 8.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Search, contentDescription = null, tint = kb.chipActiveText, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(
            query,
            color = kb.chipActiveText,
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 180.dp),
        )
        Spacer(Modifier.width(2.dp))
        Icon(
            Icons.Outlined.Close,
            contentDescription = stringResource(R.string.ime_gallery_search_clear_desc),
            tint = kb.chipActiveText,
            modifier = Modifier
                .size(26.dp)
                .clip(RoundedCornerShape(50))
                .clickable(onClick = onClear)
                .padding(5.dp),
        )
    }
}

@Composable
private fun AlbumChip(album: GalleryAlbum, open: Boolean, onClick: () -> Unit) {
    val kb = LocalKbTheme.current
    Row(
        Modifier
            .clockChip(selected = open)
            .clickable(onClick = onClick)
            .heightIn(min = panelTabHeight())
            .padding(start = 6.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val cover = album.cover
        if (cover != null) {
            AsyncImage(
                model = MediaThumb(cover, album.coverIsVideo, COVER_PX),
                contentDescription = null,
                imageLoader = rememberGalleryImageLoader(),
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(22.dp).clip(RoundedCornerShape(6.dp)),
            )
            Spacer(Modifier.width(6.dp))
        }
        val fg = if (open) kb.chipActiveText else kb.chipText
        Text(albumName(album), color = fg, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        Icon(Icons.Outlined.ExpandMore, contentDescription = null, tint = fg, modifier = Modifier.size(16.dp))
    }
}

@Composable
internal fun albumName(album: GalleryAlbum): String = when (album.kind) {
    AlbumKind.RECENTS -> stringResource(R.string.ime_gallery_album_recents)
    AlbumKind.FAVORITES -> stringResource(R.string.ime_gallery_album_favorites)
    AlbumKind.VIDEOS -> stringResource(R.string.ime_gallery_album_videos)
    AlbumKind.GIFS -> stringResource(R.string.ime_gallery_album_gifs)
    AlbumKind.SCREENSHOTS -> stringResource(R.string.ime_gallery_album_screenshots)
    AlbumKind.CAMERA -> stringResource(R.string.ime_gallery_album_camera)
    AlbumKind.SENT -> stringResource(R.string.ime_gallery_album_sent)
    AlbumKind.BUCKET -> album.name?.ifBlank { null } ?: stringResource(R.string.ime_gallery_album_unnamed)
    AlbumKind.IMMICH -> stringResource(R.string.ime_gallery_album_immich)
    AlbumKind.IMMICH_ALBUM -> album.name?.ifBlank { null } ?: stringResource(R.string.ime_gallery_album_unnamed)
}

private fun filterLabel(f: GalleryFilter): Int = when (f) {
    GalleryFilter.ALL -> R.string.ime_gallery_filter_all
    GalleryFilter.PHOTOS -> R.string.ime_gallery_filter_photos
    GalleryFilter.VIDEOS -> R.string.ime_gallery_filter_videos
    GalleryFilter.GIFS -> R.string.ime_gallery_filter_gifs
}

/** No grant yet: what the tool does, the grant, and the picker that needs none. */
@Composable
private fun NoAccess(act: (GalleryAction) -> Unit) {
    EmptyState(
        icon = Icons.Outlined.PhotoLibrary,
        title = stringResource(R.string.ime_gallery_access_title),
        body = stringResource(R.string.ime_gallery_access_body),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PillButton(stringResource(R.string.ime_gallery_access_allow), primary = true) { act(GalleryAction.AskPermission) }
            PillButton(stringResource(R.string.ime_gallery_access_pick)) { act(GalleryAction.PickWithSystem) }
        }
    }
}

/** The picture under a held finger, big, until it lifts. */
@Composable
private fun Peek(item: com.wasimaster.wmkeyboard.core.media.gallery.GalleryItem) {
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.72f)),
        contentAlignment = Alignment.Center,
    ) {
        AsyncImage(
            model = if (item.isVideo) MediaThumb(item.uri, true, PEEK_PX) else item.uri,
            contentDescription = null,
            imageLoader = rememberGalleryImageLoader(),
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize().padding(16.dp).clip(RoundedCornerShape(14.dp)),
        )
        if (item.isVideo) PhotoPill(durationText(item.durationMs), Modifier.align(Alignment.BottomCenter).padding(24.dp))
    }
}

/** Something to dismiss behind a card: a soft scrim that a tap clears. */
@Composable
private fun Scrimmed(visible: Boolean, onDismiss: () -> Unit, content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit) {
    val kb = LocalKbTheme.current
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(if (kb.reduceMotion) 0 else 120)) + scaleIn(tween(if (kb.reduceMotion) 0 else 160), initialScale = 0.96f),
        exit = fadeOut(tween(if (kb.reduceMotion) 0 else 100)) + scaleOut(tween(if (kb.reduceMotion) 0 else 100), targetScale = 0.98f),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.28f))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
            content = content,
        )
    }
}

@Composable
private fun NoticeLine(notice: GalleryNotice?, modifier: Modifier, onDismiss: () -> Unit) {
    val kb = LocalKbTheme.current
    AnimatedVisibility(
        visible = notice != null,
        enter = fadeIn(tween(if (kb.reduceMotion) 0 else 150)) + slideInVertically(tween(if (kb.reduceMotion) 0 else 180)) { -it },
        exit = fadeOut(tween(if (kb.reduceMotion) 0 else 150)),
        modifier = modifier,
    ) {
        var last by remember { mutableStateOf(notice) }
        if (notice != null) last = notice
        val n = last ?: return@AnimatedVisibility
        Text(
            noticeText(n),
            color = kb.popupText,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(kb.popup)
                .clickable(onClick = onDismiss)
                .padding(horizontal = 14.dp, vertical = 7.dp),
        )
    }
}

@Composable
private fun noticeText(n: GalleryNotice): String = when (n.kind) {
    GalleryNotice.Kind.LIMIT -> pluralStringResource(R.plurals.ime_gallery_notice_limit, n.count, n.count)
    GalleryNotice.Kind.NOT_ACCEPTED -> stringResource(R.string.ime_gallery_notice_not_accepted)
    GalleryNotice.Kind.SHARED -> pluralStringResource(R.plurals.ime_gallery_notice_shared, n.count, n.count)
    GalleryNotice.Kind.COPIED -> pluralStringResource(R.plurals.ime_gallery_notice_copied, n.count, n.count)
    GalleryNotice.Kind.PATH_COPIED -> stringResource(R.string.ime_files_notice_path_copied)
    GalleryNotice.Kind.SAVED -> pluralStringResource(R.plurals.ime_gallery_notice_saved, n.count, n.count)
    GalleryNotice.Kind.FAILED -> pluralStringResource(R.plurals.ime_gallery_notice_failed, n.count, n.count)
    GalleryNotice.Kind.SENT -> pluralStringResource(R.plurals.ime_gallery_notice_sent, n.count, n.count)
    GalleryNotice.Kind.NO_VIDEOS -> stringResource(R.string.ime_gallery_notice_no_videos)
    GalleryNotice.Kind.REPLACED -> stringResource(R.string.ime_gallery_notice_replaced)
    GalleryNotice.Kind.NOT_REPLACED -> stringResource(R.string.ime_gallery_notice_not_replaced)
    GalleryNotice.Kind.SAVE_FAILED -> stringResource(R.string.ime_gallery_notice_save_failed)
    GalleryNotice.Kind.IMMICH_FAILED -> stringResource(R.string.ime_gallery_notice_immich_failed)
    GalleryNotice.Kind.IMMICH_REFUSED -> stringResource(R.string.ime_gallery_notice_immich_refused)
    GalleryNotice.Kind.UPLOADED -> pluralStringResource(R.plurals.ime_gallery_notice_uploaded, n.count, n.count)
    GalleryNotice.Kind.ALREADY_UPLOADED -> pluralStringResource(R.plurals.ime_gallery_notice_already_uploaded, n.count, n.count)
    GalleryNotice.Kind.UPLOAD_FAILED -> pluralStringResource(R.plurals.ime_gallery_notice_upload_failed, n.count, n.count)
    GalleryNotice.Kind.IMMICH_DELETED -> stringResource(R.string.ime_gallery_notice_immich_deleted)
    GalleryNotice.Kind.IMMICH_DELETE_REFUSED -> stringResource(R.string.ime_gallery_notice_immich_delete_refused)
    GalleryNotice.Kind.IMMICH_UPLOAD_WAITS -> stringResource(R.string.ime_gallery_notice_immich_upload_waits)
    GalleryNotice.Kind.IMMICH_VIDEO_WAITS -> stringResource(R.string.ime_gallery_notice_immich_video_waits)
}

private const val COVER_PX = 96
private const val PEEK_PX = 720
