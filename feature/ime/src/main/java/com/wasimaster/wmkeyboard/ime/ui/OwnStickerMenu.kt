package com.wasimaster.wmkeyboard.ime.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import coil3.compose.AsyncImage
import com.wasimaster.wmkeyboard.core.stickers.CustomSticker
import com.wasimaster.wmkeyboard.core.stickers.StickerKeywords
import com.wasimaster.wmkeyboard.core.stickers.StickerPack
import com.wasimaster.wmkeyboard.core.stickers.StickerPackStore
import com.wasimaster.wmkeyboard.core.tools.GifItem
import com.wasimaster.wmkeyboard.core.tools.GifSource
import com.wasimaster.wmkeyboard.core.tools.GifSources
import com.wasimaster.wmkeyboard.core.tools.MediaProviders
import com.wasimaster.wmkeyboard.core.ui.pluralStringResource
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.ime.KeyboardUiState
import com.wasimaster.wmkeyboard.ime.PanelMode
import com.wasimaster.wmkeyboard.ime.R
import com.wasimaster.wmkeyboard.ime.stickers.LocalOwnStickers
import com.wasimaster.wmkeyboard.ime.stickers.OwnStickerAction
import com.wasimaster.wmkeyboard.ime.stickers.OwnStickerPage
import com.wasimaster.wmkeyboard.ime.stickers.StickerOptions
import com.wasimaster.wmkeyboard.ime.stickers.StickerTarget
import com.wasimaster.wmkeyboard.ime.stickers.stickerOptions
import kotlinx.coroutines.delay
import com.wasimaster.wmkeyboard.common.R as CommonR

/** Whether the sticker panel's grid is the user's own stickers: nothing else has them in it. */
internal fun ownStickerGrid(state: KeyboardUiState): Boolean {
    if (state.panel != PanelMode.STICKER || dynamicGrid(state, stickers = true)) return false
    val shown = GifSources.targets(
        MediaProviders.targets(state.settings, true),
        state.mediaProvider,
        MediaProviders.mode(state.settings, true),
    )
    return shown.singleOrNull()?.source == GifSource.LOCAL
}

/** The pack and sticker behind a `local_…` grid item, from the packs the panel already holds. */
internal fun ownSticker(item: GifItem, packs: List<StickerPack>): Pair<StickerPack, CustomSticker>? {
    if (item.source != GifSource.LOCAL) return null
    return packs.firstNotNullOfOrNull { pack ->
        val prefix = StickerPackStore.ITEM_PREFIX + pack.id + "_"
        if (!item.id.startsWith(prefix)) return@firstNotNullOfOrNull null
        pack.stickers.firstOrNull { it.id == item.id.removePrefix(prefix) }?.let { pack to it }
    }
}

/**
 * The menu over the grid for one of the user's own stickers (#1650), its
 * preview, and the lists of packs it can move or be copied to. It closes
 * before anything changes, so none of it outlives the sticker it is for.
 *
 * Drawn in the panel like the other media menus, the preview included. A
 * window over the app, which is how the tray shows a sticker while a finger
 * holds it, is no good for one that stays up: it either takes the app's
 * touches, or makes Android 12 and 13 block them.
 */
@Composable
internal fun OwnStickerSheet(
    item: GifItem,
    own: Pair<StickerPack, CustomSticker>,
    packs: List<StickerPack>,
    onCopy: (GifItem) -> Unit,
    onOpenRoute: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val callbacks = LocalOwnStickers.current
    val ui by callbacks.state.collectAsState()
    val act = callbacks.onAction
    val (pack, sticker) = own
    val options = remember(pack, sticker, packs, ui.addonPacks) { stickerOptions(pack, sticker, packs, ui.addonPacks) }
    val toMenu = { act(OwnStickerAction.Show(OwnStickerPage.MENU)) }
    when (ui.page) {
        OwnStickerPage.MENU -> StickerCard(
            title = sticker.name.ifBlank { stringResource(R.string.ime_sticker_info_untitled) },
            closeLabel = stringResource(CommonR.string.common_close),
            onClose = onDismiss,
        ) {
            OwnStickerInfo(pack, sticker)
            OwnStickerRows(options, act)
            // Its title and keywords, straight to the editor (#1157).
            MediaActionRow(stringResource(R.string.ime_sticker_edit_keywords_action)) {
                onOpenRoute(stickerEditRoute(pack.id, sticker.id))
            }
            MediaActionRow(stringResource(R.string.ime_sticker_manage_packs_action)) {
                onOpenRoute(STICKER_PACKS_ROUTE)
            }
            MediaActionRow(stringResource(CommonR.string.common_copy)) { onCopy(item) }
            MediaActionRow(stringResource(CommonR.string.common_delete)) { act(OwnStickerAction.Delete) }
        }
        OwnStickerPage.PREVIEW -> StickerPreview(item, sticker, toMenu)
        OwnStickerPage.MOVE -> StickerTargets(
            title = stringResource(R.string.ime_sticker_move_action),
            targets = options.targets,
            row = { stringResource(R.string.ime_sticker_move_to_pack_action, it) },
            onPick = { act(OwnStickerAction.MoveTo(it)) },
            onClose = toMenu,
        )
        OwnStickerPage.COPY -> StickerTargets(
            title = stringResource(R.string.ime_sticker_copy_action),
            targets = options.targets,
            row = { stringResource(R.string.ime_sticker_copy_to_pack_action, it) },
            onPick = { act(OwnStickerAction.CopyTo(it)) },
            onClose = toMenu,
        )
    }
}

/** The menu's rows for the preview and for where the sticker is kept, leaving out what it cannot do. */
@Composable
private fun OwnStickerRows(options: StickerOptions, act: (OwnStickerAction) -> Unit) {
    MediaActionRow(stringResource(R.string.ime_sticker_preview_action)) {
        act(OwnStickerAction.Show(OwnStickerPage.PREVIEW))
    }
    if (options.toStart) {
        MediaActionRow(stringResource(R.string.ime_sticker_to_start_action)) { act(OwnStickerAction.ToStart) }
    }
    if (options.targets.isNotEmpty()) {
        MediaActionRow(stringResource(R.string.ime_sticker_move_action)) {
            act(OwnStickerAction.Show(OwnStickerPage.MOVE))
        }
        MediaActionRow(stringResource(R.string.ime_sticker_copy_action)) {
            act(OwnStickerAction.Show(OwnStickerPage.COPY))
        }
    }
}

/** The packs to pick from, [row] wording each one. */
@Composable
private fun StickerTargets(
    title: String,
    targets: List<StickerTarget>,
    row: @Composable (String) -> String,
    onPick: (String) -> Unit,
    onClose: () -> Unit,
) {
    StickerCard(title = title, closeLabel = stringResource(CommonR.string.common_back), onClose = onClose) {
        Text(
            title,
            color = LocalKbTheme.current.secondaryText,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { heading() }
                .padding(horizontal = 18.dp, vertical = 10.dp),
        )
        for (target in targets) {
            if (target.full) {
                MediaActionRow(stringResource(R.string.ime_sticker_target_full, target.name), enabled = false) {}
            } else {
                MediaActionRow(row(target.name)) { onPick(target.id) }
            }
        }
    }
}

/**
 * The card the menu and the lists of packs are drawn on, over the dimmed
 * grid. It is never taller than the panel and scrolls, so it fits a short
 * keyboard. The dimmed part is beside the card and not around it: around it,
 * a screen reader would read the sticker's details and the way out as one.
 */
@Composable
private fun StickerCard(
    title: String,
    closeLabel: String,
    onClose: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(Color.Black.copy(alpha = 0.45f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    role = Role.Button,
                    onClick = onClose,
                )
                .semantics { contentDescription = closeLabel },
        )
        Column(
            modifier = Modifier
                .padding(horizontal = 24.dp, vertical = 8.dp)
                .widthIn(max = 320.dp)
                .semantics { paneTitle = title }
                .clip(RoundedCornerShape(14.dp))
                .background(LocalKbTheme.current.popup)
                .verticalScroll(rememberScrollState())
                .padding(vertical = 6.dp),
            content = content,
        )
    }
}

/**
 * The sticker as large as the panel lets it be, with its title under it. A
 * tap anywhere goes back to the menu, as Back does. The picture comes from
 * the loader the grid uses, which decodes it off the main thread and plays an
 * animated one the way the grid does.
 */
@Composable
private fun StickerPreview(item: GifItem, sticker: CustomSticker, onClose: () -> Unit) {
    val motion = LocalKbTheme.current.motion.any
    val scale = remember { Animatable(if (motion) PREVIEW_FROM else 1f) }
    LaunchedEffect(scale) {
        if (scale.value < 1f) scale.animateTo(1f, tween(PREVIEW_MS, easing = FastOutSlowInEasing))
    }
    val description = if (sticker.name.isBlank()) {
        stringResource(R.string.ime_sticker_preview_untitled_desc)
    } else {
        stringResource(R.string.ime_sticker_preview_desc, sticker.name)
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.75f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClickLabel = stringResource(CommonR.string.common_back),
                onClick = onClose,
            )
            .semantics {
                paneTitle = description
                contentDescription = description
            }
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AsyncImage(
            model = item.fullUrl,
            contentDescription = null,
            imageLoader = rememberMediaImageLoader(),
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .graphicsLayer {
                    scaleX = scale.value
                    scaleY = scale.value
                },
        )
        if (sticker.name.isNotBlank()) {
            Text(
                sticker.name,
                color = Color.White,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                // Already in the preview's own description.
                modifier = Modifier
                    .clearAndSetSemantics { }
                    .padding(top = 4.dp),
            )
        }
    }
}

/** The preview grows to its size from this share of it, over this long. */
private const val PREVIEW_FROM = 0.85f
private const val PREVIEW_MS = 160

/**
 * "Sticker deleted · Undo" at the bottom of the panel. Its time is counted
 * here rather than in the service, and only while the keyboard is on screen
 * with the bar up: an Undo the keyboard closed on is there, with all its
 * time, when the panel is next open. [hidden] keeps the bar down, and its
 * time from counting, while the search box has the keys.
 */
@Composable
internal fun BoxScope.OwnStickerUndoBar(hidden: Boolean) {
    val callbacks = LocalOwnStickers.current
    val ui by callbacks.state.collectAsState()
    val offered = ui.undo
    val visible = offered.isNotEmpty() && !hidden
    LaunchedEffect(callbacks) { callbacks.onAction(OwnStickerAction.PanelShown) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(callbacks, lifecycle, offered, visible) {
        if (!visible) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            delay(ui.undoMs)
            callbacks.onAction(OwnStickerAction.UndoOver(offered))
        }
    }
    // Kept for the bar's way out, when there is nothing left to count.
    var count by remember { mutableIntStateOf(1) }
    if (offered.isNotEmpty()) count = offered.size
    PanelUndoBar(
        text = pluralStringResource(R.plurals.ime_sticker_deleted, count, count),
        visible = visible,
        key = offered,
        reduceMotion = LocalKbTheme.current.reduceMotion,
        onUndo = { callbacks.onAction(OwnStickerAction.Undo(offered)) },
        onDismiss = { callbacks.onAction(OwnStickerAction.UndoOver(offered)) },
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(bottom = 8.dp),
    )
}

/**
 * The head of the menu: the title (or that it has none), the pack, then the
 * word keywords and the emoji on lines of their own, since those are two
 * different ways of calling it up.
 */
@Composable
private fun OwnStickerInfo(pack: StickerPack, sticker: CustomSticker) {
    val kb = LocalKbTheme.current
    val (emoji, words) = sticker.keywords.partition { StickerKeywords.isEmoji(it) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(
            sticker.name.ifBlank { stringResource(R.string.ime_sticker_info_untitled) },
            color = kb.popupText,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.semantics { heading() },
        )
        OwnStickerInfoLine(stringResource(R.string.ime_sticker_info_pack, pack.name))
        if (words.isNotEmpty()) {
            OwnStickerInfoLine(stringResource(R.string.ime_sticker_info_keywords, words.joinToString(", ")))
        }
        if (emoji.isNotEmpty()) {
            OwnStickerInfoLine(stringResource(R.string.ime_sticker_info_emoji, emoji.joinToString(" ")))
        }
    }
}

@Composable
private fun OwnStickerInfoLine(text: String) {
    Text(
        text,
        color = LocalKbTheme.current.secondaryText,
        fontSize = 12.sp,
        maxLines = 3,
        overflow = TextOverflow.Ellipsis,
    )
}
