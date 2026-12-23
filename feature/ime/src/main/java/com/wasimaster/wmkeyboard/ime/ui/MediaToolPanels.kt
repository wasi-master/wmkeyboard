package com.wasimaster.wmkeyboard.ime.ui

import com.wasimaster.wmkeyboard.core.providers.ProviderTool
import android.content.Context
import android.os.Build
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import com.wasimaster.wmkeyboard.core.icons.symbols.automirrored.outlined.Input
import com.wasimaster.wmkeyboard.core.icons.symbols.automirrored.outlined.OpenInNew
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.ContentCopy
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.AddLink
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.AutoAwesome
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Add
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Close
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Info
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Search
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import com.wasimaster.wmkeyboard.core.net.InternetGate
import com.wasimaster.wmkeyboard.core.net.NetLogInterceptor
import com.wasimaster.wmkeyboard.core.netlog.InternetPermission
import com.wasimaster.wmkeyboard.core.netlog.NetSource
import com.wasimaster.wmkeyboard.core.theme.FrostSurface
import com.wasimaster.wmkeyboard.core.ui.EmptyFieldCaret
import com.wasimaster.wmkeyboard.core.ui.FieldCaretWidth
import com.wasimaster.wmkeyboard.core.ui.fieldCaret
import com.wasimaster.wmkeyboard.core.ui.rememberCaretBlink
import com.wasimaster.wmkeyboard.core.ui.scrollToShowCaret
import coil3.ImageLoader
import coil3.compose.AsyncImage
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.gif.AnimatedImageDecoder
import coil3.gif.GifDecoder
import coil3.memory.MemoryCache
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.common.R as CommonR
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.core.settings.SearchResultTap
import com.wasimaster.wmkeyboard.core.icons.IconSlots
import com.wasimaster.wmkeyboard.core.settings.ToolbarTool
import com.wasimaster.wmkeyboard.core.tools.GifCredit
import com.wasimaster.wmkeyboard.core.tools.GifItem
import com.wasimaster.wmkeyboard.core.tools.GifSaving
import com.wasimaster.wmkeyboard.core.tools.OfflineGifAction
import com.wasimaster.wmkeyboard.core.tools.ServiceUsage
import com.wasimaster.wmkeyboard.core.providers.ProviderTypes as UsageTypes
import com.wasimaster.wmkeyboard.core.settings.providerCredential
import com.wasimaster.wmkeyboard.core.tools.GifSource
import com.wasimaster.wmkeyboard.core.tools.GifSources
import com.wasimaster.wmkeyboard.ime.dynstickers.DynAction
import com.wasimaster.wmkeyboard.ime.dynstickers.DynEmptyNotice
import com.wasimaster.wmkeyboard.ime.dynstickers.DynFillSheet
import com.wasimaster.wmkeyboard.ime.dynstickers.DynFilterRow
import com.wasimaster.wmkeyboard.ime.dynstickers.DynStickerCallbacks
import com.wasimaster.wmkeyboard.ime.dynstickers.DynStickerController
import com.wasimaster.wmkeyboard.ime.dynstickers.DynThumbFetcher
import com.wasimaster.wmkeyboard.core.tools.MediaCategories
import com.wasimaster.wmkeyboard.core.tools.MediaCategory
import com.wasimaster.wmkeyboard.core.tools.MediaRows
import com.wasimaster.wmkeyboard.core.tools.SearchBackend
import com.wasimaster.wmkeyboard.core.tools.MediaProviders
import com.wasimaster.wmkeyboard.core.tools.MediaTarget
import com.wasimaster.wmkeyboard.core.tools.ToolApiKeys
import com.wasimaster.wmkeyboard.core.tools.SearchProviders
import com.wasimaster.wmkeyboard.core.tools.SearxClient
import com.wasimaster.wmkeyboard.ime.ProviderPicks
import androidx.compose.runtime.collectAsState
import com.wasimaster.wmkeyboard.core.tools.ToolHttp
import com.wasimaster.wmkeyboard.core.tools.ImageResult
import com.wasimaster.wmkeyboard.core.tools.WebResult
import com.wasimaster.wmkeyboard.core.tools.AiMarkdown
import com.wasimaster.wmkeyboard.ime.ImageSearchUi
import com.wasimaster.wmkeyboard.ime.FocusRegion
import com.wasimaster.wmkeyboard.ime.KeyboardUiState
import com.wasimaster.wmkeyboard.ime.PanelMode
import com.wasimaster.wmkeyboard.ime.MediaLanding
import com.wasimaster.wmkeyboard.ime.MediaUi
import com.wasimaster.wmkeyboard.ime.R
import com.wasimaster.wmkeyboard.ime.SearchTab
import com.wasimaster.wmkeyboard.ime.WebSearchUi
import com.wasimaster.wmkeyboard.ime.mediaHome
import com.wasimaster.wmkeyboard.ime.ui.kit.PanelField
import com.wasimaster.wmkeyboard.ime.ui.kit.PanelFieldButton
import com.wasimaster.wmkeyboard.ime.ui.kit.PanelMetrics
import com.wasimaster.wmkeyboard.ime.ui.kit.PanelTabs
import com.wasimaster.wmkeyboard.ime.ui.kit.panelHeaderField
import okhttp3.OkHttpClient

// ---- shared bits ----

/**
 * Shortest panel that still gets a category row: the search bar, the source
 * chips, the row itself and one whole row of results. Below this the row would
 * be taking the last of the grid, and a browsing aid that hides what it browses
 * is worse than no aid. A three-row layout at the default key height falls
 * under it; a four-row layout clears it, as does a three-row layout with the
 * number row (which ships on) adding its height.
 */
private val MediaCategoryMinPanelHeight = 190.dp

/**
 * Whether the GIF/sticker panel shows its category row.
 *
 * Pure and separate from the composable so every rule here is a unit test
 * rather than a device check.
 *
 * The row is a default-view thing: it starts a search, it does not refine one,
 * so a typed query replaces it. It survives a category tap, though — otherwise
 * you could enter a category and never pick another. Local packs have pack
 * chips instead, and a field that takes no rich media has a notice to show in
 * the same space.
 */
internal fun showMediaCategories(
    state: KeyboardUiState,
    localGrid: Boolean,
    fullBleed: Boolean,
    /** Passed in rather than read off [state]: the state's own getter needs a
     *  framework call, and this rule is worth having under a plain JVM test. */
    acceptsRichMedia: Boolean,
    /** The height the panel's body is given, when the keys of its layout take some of the key area (#538). */
    available: Dp? = null,
): Boolean {
    // A provider with no categories still has the panel's own lists to offer
    // (#597): without them the favourites had no way in at all.
    if (state.mediaCategories.isEmpty() && gifCollectionChips(state, state.panel == PanelMode.STICKER).isEmpty()) return false
    if (state.mediaSearchActive || localGrid || !acceptsRichMedia) return false
    if (state.mediaQuery.isNotBlank() && state.mediaCategory == null) return false
    return fullBleed || (available ?: keyRowsHeight(state)) >= MediaCategoryMinPanelHeight
}

/**
 * Query text with a caret in it, for the in-panel search fields.
 *
 * None of those are real text fields — keys are rerouted into panel state
 * instead of the focused editor — so the platform draws no cursor for them and
 * typing looked dead. This draws one, and since #161 it draws it *where the
 * caret actually is*: these fields have a movable caret now, a tap in the
 * middle of the text puts it there, and typing, backspace and a glide all land
 * at it.
 *
 * The text scrolls to keep the caret in view rather than ellipsizing, because
 * an ellipsis at the end of a query is an ellipsis over the part being typed.
 */
@Composable
internal fun SearchQueryText(
    query: String,
    placeholder: String,
    active: Boolean,
    textColor: Color,
    placeholderColor: Color,
    fontSize: TextUnit,
    modifier: Modifier = Modifier,
    /**
     * The whole query drawn selected, with no caret: a term left from last
     * time that the first key replaces (#970), shown the way a real field
     * shows text it is about to type over.
     */
    selectedAll: Boolean = false,
    /**
     * The text sits at the field's right end, the way a calculator's display
     * reads (#1536); the empty field's placeholder with it.
     */
    alignEnd: Boolean = false,
    /** False where the panel draws the [FieldFocusSwitch] somewhere of its own. */
    focusSwitch: Boolean = true,
) {
    val handle = LocalCaptureCaret.current
    // The focus switch sent this field's keys to the app's field (#665): no
    // caret, faded, and a tap anywhere on it is a tap to type here again,
    // taken before the pill's own press can close the search.
    val toApp = active && handle.toApp
    val caret = if (active && !toApp) handle.at.coerceIn(0, query.length) else -1
    // Empty field: no text to press on, so the whole box takes the long press
    // that offers Paste at the caret (#434). Otherwise the one-line text
    // below does, where the press can also land on a word.
    val emptyActive = caret >= 0 && query.isEmpty()
    val overlay = LocalSelectionOverlay.current
    val owner = remember { SelectionAnchor() }
    var caretBar by remember(query, active) { mutableStateOf(false) }
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        SearchQueryLine(
            query = query,
            placeholder = placeholder,
            active = active,
            toApp = toApp,
            caret = caret,
            textColor = textColor,
            placeholderColor = placeholderColor,
            fontSize = fontSize,
            handle = handle,
            emptyActive = emptyActive,
            owner = owner,
            overlay = overlay,
            caretBar = caretBar,
            setCaretBar = { caretBar = it },
            selectedAll = selectedAll,
            alignEnd = alignEnd,
        )
        // Only on the field that has the keys, or had them until the switch
        // sent them to the app: one switch on screen, beside its field.
        if (active && focusSwitch) FieldFocusSwitch(handle, side = lineButtonSide())
    }
}

/** [SearchQueryText] less the focus switch: the line itself, as wide as the field leaves it. */
@Composable
private fun RowScope.SearchQueryLine(
    query: String,
    placeholder: String,
    active: Boolean,
    toApp: Boolean,
    caret: Int,
    textColor: Color,
    placeholderColor: Color,
    fontSize: TextUnit,
    handle: CaptureCaretHandle,
    emptyActive: Boolean,
    owner: SelectionAnchor,
    overlay: SelectionOverlayState?,
    caretBar: Boolean,
    setCaretBar: (Boolean) -> Unit,
    selectedAll: Boolean = false,
    alignEnd: Boolean = false,
) {
    val line = Modifier.weight(1f)
    // The gesture outlives the keys being put down, which changes the handle
    // and neither of the gesture's keys.
    val latestHandle by androidx.compose.runtime.rememberUpdatedState(handle)
    Row(
        modifier = when {
            toApp -> line
                .alpha(FieldToAppAlpha)
                .pointerInput(handle.onFocusSwitch) {
                    detectTapGestures { handle.onFocusSwitch?.invoke() }
                }
            emptyActive -> line
                .onGloballyPositioned {
                    owner.coordinates = it
                    overlay?.moved(owner)
                }
                .pointerInput(query, active) {
                    detectTapGestures(
                        onLongPress = { setCaretBar(true) },
                        onTap = {
                            setCaretBar(false)
                            latestHandle.tapEmpty()
                        },
                    )
                }
            else -> line
        },
        horizontalArrangement = if (alignEnd) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PublishFieldSelection(
            owner = owner,
            text = "",
            active = emptyActive,
            handle = handle,
            coordinates = { owner.coordinates },
            layout = { null },
            caretBar = caretBar,
            onCaretBarDismiss = { setCaretBar(false) },
        )
        // Empty field: the caret sits in front of the placeholder, where the
        // first character will land. Nothing to scroll, and nowhere else to put it.
        // A display that reads from the right end has it after the "0" (#1536):
        // that is where the digits grow from, the way a calculator shows it.
        if (emptyActive && !alignEnd) {
            EmptyFieldCaret(textColor, fontSize, LocalKbTheme.current.reduceMotion)
            Spacer(Modifier.width(4.dp))
        }
        if (query.isEmpty()) {
            Text(
                text = if (toApp) stringResource(R.string.ime_capture_focus_app_hint) else placeholder,
                color = placeholderColor,
                fontSize = fontSize,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (emptyActive && alignEnd) {
                Spacer(Modifier.width(2.dp))
                EmptyFieldCaret(textColor, fontSize, LocalKbTheme.current.reduceMotion)
            }
        } else {
            CaretQueryText(
                query = query,
                caret = caret,
                textColor = textColor,
                fontSize = fontSize,
                handle = handle,
                modifier = Modifier.weight(1f, fill = false),
                selectedAll = selectedAll,
            )
        }
    }
}

/**
 * The query itself, with the caret drawn inside it and a tap that moves it.
 *
 * The caret's x comes from the text's own layout, so it lands between the same
 * two glyphs the index names in any script and at any font scale, and the tap
 * is the inverse of that — `getOffsetForPosition`, which is what a real text
 * field uses. Both work in the *content's* coordinates: the scroll modifier is
 * applied outside them, so a query scrolled halfway along still maps a touch
 * to the character under the finger.
 */
@Composable
private fun CaretQueryText(
    query: String,
    caret: Int,
    textColor: Color,
    fontSize: TextUnit,
    handle: CaptureCaretHandle,
    modifier: Modifier = Modifier,
    selectedAll: Boolean = false,
) {
    val scroll = rememberScrollState()
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val density = LocalDensity.current
    // A selection in this field (#352): drawn here, its handles and bar by the
    // body's overlay, which needs to know where this text is as it scrolls.
    val overlay = LocalSelectionOverlay.current
    val owner = remember { SelectionAnchor() }
    val active = caret >= 0
    val selecting = active && handle.hasSelection && !selectedAll
    val latestHandle by androidx.compose.runtime.rememberUpdatedState(handle)
    // Paste offered at the caret by a long press on no word (#434).
    var caretBar by remember(query) { mutableStateOf(false) }
    val setCaretBar by androidx.compose.runtime.rememberUpdatedState<(Boolean) -> Unit>({ caretBar = it })
    val latestQuery by androidx.compose.runtime.rememberUpdatedState(query)
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    // No caret while a span is selected: the highlight marks where typing lands.
    val caretShown = active && !selecting && !selectedAll
    val lit = rememberCaretBlink(caret to query, LocalKbTheme.current.reduceMotion, caretShown)
    Box(
        modifier = modifier
            .horizontalScroll(scroll)
            // A tap, a double tap, a hold and a drag on either end of a
            // selection, each the way a real field takes it (#612).
            .then(
                if (active) {
                    Modifier.fieldTextGestures(
                        key = Unit,
                        text = { latestQuery },
                        layout = { layout },
                        handle = { latestHandle },
                        setCaretBar = { setCaretBar(it) },
                        onHold = { haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress) },
                        overlay = overlay,
                    )
                } else {
                    Modifier
                },
            ),
    ) {
        Text(
            text = query,
            color = textColor,
            fontSize = fontSize,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
            onTextLayout = {
                layout = it
                overlay?.moved(owner)
            },
            modifier = Modifier
                .onGloballyPositioned {
                    owner.coordinates = it
                    overlay?.moved(owner)
                }
                .selectionHighlight(
                    query,
                    if (selecting) handle.selectionStart else 0,
                    when {
                        selectedAll -> query.length
                        selecting -> handle.selectionEnd
                        else -> 0
                    },
                    LocalKbTheme.current.accent.copy(alpha = HighlightAlpha),
                ) { layout }
                .fieldCaret(if (caretShown) caret else -1, query, textColor, lit) { layout }
                // Room for a caret at the end: the scroll above clips to the text's own width.
                .absolutePadding(right = FieldCaretWidth),
        )
        PublishFieldSelection(
            owner = owner,
            text = query,
            active = active,
            handle = handle,
            coordinates = { owner.coordinates },
            layout = { layout?.takeIf { it.layoutInput.text.text == query } },
            caretBar = caretBar,
            onCaretBarDismiss = { caretBar = false },
        )
        // Only a layout of *this* text can say where the caret goes. `Text`
        // reports its layout during the layout phase, which runs after the
        // composition that changed the text, so the first composition to see a
        // new query still holds the layout of the old one — and asking that one
        // for an offset past its end threw `offset(2) is out of bounds [0, 1]`
        // on the second keystroke in every one of these boxes (#252). Scrolling
        // to it waits the one frame instead: writing `layout` in `onTextLayout`
        // schedules the recomposition that runs this.
        val result = layout?.takeIf { it.layoutInput.text.text == query }
        if (caretShown && result != null) {
            // Clamped against the layout's own text and not against [query]:
            // they are the same string here, and it is the layout that defines
            // the legal range.
            val offset = caret.coerceIn(0, result.layoutInput.text.length)
            val x = result.getHorizontalPosition(offset, usePrimaryDirection = true)
            // Keep the caret on screen: typing at the end of a long query used
            // to run off the edge behind an ellipsis.
            LaunchedEffect(caret, query, scroll.maxValue, scroll.viewportSize) {
                val margin = with(density) { CaretScrollMarginDp.dp.toPx() }
                val to = scrollToShowCaret(x, margin, scroll.value, scroll.viewportSize, scroll.maxValue)
                if (to != scroll.value) scroll.scrollTo(to)
            }
        }
    }
}

/** How much text is kept visible either side of the caret when it scrolls. */
private const val CaretScrollMarginDp = 12

@Volatile
private var sharedMediaLoader: ImageLoader? = null
private val mediaLoaderLock = Any()

/**
 * The one image loader for the whole process, with animated GIF/WebP support.
 *
 * A singleton for two reasons. A disk cache directory can have exactly one
 * owner — Coil refuses two live loaders pointing at the same one — so building
 * a loader per call site is what had been keeping the disk cache from existing
 * at all, and every thumbnail was re-fetched on every scroll back. And a dozen
 * loaders each holding their own memory cache is a lot of heap for an input
 * method, which the system already kills early.
 *
 * The keyboard service declares no `android:process`, so the settings app and
 * the keyboard really do share one process and one loader.
 */
fun mediaImageLoader(context: Context): ImageLoader =
    sharedMediaLoader ?: synchronized(mediaLoaderLock) {
        sharedMediaLoader ?: ImageLoader.Builder(context.applicationContext)
            .components {
                // Every thumbnail and animation goes in the network activity
                // log. Image hosts are arbitrary third-party CDNs, so the rows
                // show the host and no path.
                add(
                    OkHttpNetworkFetcherFactory(
                        callFactory = {
                            OkHttpClient.Builder()
                                .addInterceptor(InternetGate)
                                // OkHttp's own `okhttp/x.y` agent is refused
                                // outright by Wikimedia's image hosts, which
                                // left every Commons preview blank. Same agent
                                // the downloads send, so the preview and the
                                // file it stands for are fetched alike: the
                                // app's own name for Wikimedia, a browser's
                                // for the rest.
                                .addInterceptor { chain ->
                                    chain.proceed(
                                        chain.request().newBuilder()
                                            .header("User-Agent", ToolHttp.userAgentFor(chain.request().url.toString()))
                                            .build(),
                                    )
                                }
                                .addNetworkInterceptor(NetLogInterceptor(NetSource.MEDIA_IMAGES))
                                .build()
                        },
                    ),
                )
                if (Build.VERSION.SDK_INT >= 28) {
                    add(AnimatedImageDecoder.Factory())
                } else {
                    add(GifDecoder.Factory())
                }
                // Dynamic stickers' cells: drawn on the device when a cell asks.
                add(DynThumbFetcher.Factory())
            }
            // A twentieth of the app's heap class, a quarter of Coil's 20%
            // default: some 19 MB on a 384 MB phone, two hundred grid cells.
            // The cache only holds what has scrolled away; a cell on screen
            // keeps its own picture whatever the cache lets go of. At 12% it
            // was 46 MB of thumbnails in the process that draws the keyboard
            // (CPH2481, 2026-11-26).
            .memoryCache { MemoryCache.Builder().maxSizePercent(context, MEDIA_MEMORY_SHARE).build() }
            // Under cacheDir, so the system can reclaim it under storage
            // pressure — correct for content that is trivially fetched again.
            .diskCache {
                DiskCache.Builder()
                    .directory(context.applicationContext.cacheDir.resolve(MEDIA_DISK_CACHE_DIR))
                    .maxSizeBytes(MEDIA_DISK_CACHE_BYTES)
                    .build()
            }
            .build()
            .also { sharedMediaLoader = it }
    }

/**
 * Empties the media loader's in-memory thumbnails, if one was ever built.
 *
 * Coil 3.2 has no notion of "the UI is not on screen" — the background
 * trimming its 3.3 release added keys off a process lifecycle an input method
 * never drives — so nothing here ever gave these back on its own. A
 * twentieth of the heap in GIF and sticker thumbnails is worth holding while the
 * panel is open and worth nothing at all once the keyboard is a text field's
 * keyboard again, and the disk cache behind it makes a re-scroll a decode
 * rather than a download. Deliberately does not touch the loader itself:
 * shutting it down would close the disk cache the next panel wants.
 */
fun trimMediaImageMemory() {
    sharedMediaLoader?.memoryCache?.clear()
}

/**
 * Empties the previews' cache on the disk, through the loader when there is
 * one, so it is not left pointing at files that are gone. Run once, for the
 * KLIPY and GIPHY previews older versions kept there (ProviderMediaCleanup).
 */
fun clearMediaImageDiskCache(context: Context) {
    val loader = sharedMediaLoader
    if (loader != null) {
        loader.diskCache?.clear()
    } else {
        context.applicationContext.cacheDir.resolve(MEDIA_DISK_CACHE_DIR).deleteRecursively()
    }
}

/** The process-wide media loader; see [mediaImageLoader]. */
@Composable
fun rememberMediaImageLoader(): ImageLoader {
    val context = LocalContext.current.applicationContext
    return remember(context) { mediaImageLoader(context) }
}

private const val MEDIA_DISK_CACHE_BYTES = 64L * 1024 * 1024

/** The previews' cache on the disk, under cacheDir. */
private const val MEDIA_DISK_CACHE_DIR = "image_cache"

/** The media loader's memory cache, as a share of the app's heap class; see [mediaImageLoader]. */
private const val MEDIA_MEMORY_SHARE = 0.05

/**
 * Header-row variant of the media search field, for full-bleed panels: it
 * sits next to the back button in the [FullBleedTool] header and takes the
 * row's free width. Same key-rerouting trick as emoji search — typing goes
 * into [KeyboardUiState.mediaQuery], never the focused field.
 */
@Composable
internal fun RowScope.MediaHeaderSearchBar(
    state: KeyboardUiState,
    placeholder: String,
    onQueryTap: () -> Unit,
    attribution: String? = null,
    // A provider's "Powered by" mark at the end of the box, while it answers.
    logo: GifSource? = null,
    // Prompt shown once the field is typed into. Null falls back to the search
    // wording; tools that aren't searching (e.g. translate) pass their own.
    // A default argument cannot hold a resource, hence the null.
    activePlaceholder: String? = null,
    focused: Boolean = false,
    // Shown while there is a query: starts a new search. Null hides it.
    onClear: (() -> Unit)? = null,
    // The buffer the bar draws. The media query by default; a panel with a
    // search box of its own (the Notes panel, #560) passes its own pair.
    query: String = state.mediaQuery,
    active: Boolean = state.mediaSearchActive,
    // A long press on the credit readout opens the settings app's overview
    // of every paid service's credit (#1382); a tap still focuses the box.
    attributionOpensCredits: Boolean = false,
) {
    val kb = LocalKbTheme.current
    val activeHint = activePlaceholder ?: stringResource(R.string.ime_media_search_active_hint)
    val onCredits = LocalSearchActions.current.onCredits
    val clear = onClear?.takeIf { query.isNotEmpty() }
    PanelField(
        query = query,
        placeholder = if (active) activeHint else placeholder,
        active = active,
        textColor = kb.suggestionText,
        placeholderColor = kb.secondaryText,
        modifier = panelHeaderField(),
        icon = Icons.Outlined.Search,
        iconTint = kb.toolbarIcon,
        focused = focused,
        onClick = onQueryTap,
        endInset = if (clear != null) PanelMetrics.FieldButtonInset else PanelMetrics.FieldInset,
    ) {
        // While typing the query needs the whole box. Otherwise the credit
        // is capped, on one line: uncapped, it was measured before the text
        // and the metasearch's four names took the lot, leaving nothing to
        // show the query or the hint in.
        if (attribution != null && !active) {
            Text(
                attribution,
                color = kb.secondaryText,
                fontSize = 9.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .padding(start = 6.dp)
                    .widthIn(max = SEARCH_CREDIT_MAX_WIDTH)
                    .then(
                        if (attributionOpensCredits) {
                            Modifier.combinedClickable(onClick = onQueryTap, onLongClick = onCredits)
                        } else {
                            Modifier
                        },
                    ),
            )
        }
        if (logo != null) ProviderLogo(logo, height = 8.dp, modifier = Modifier.padding(start = 6.dp))
        if (clear != null) FieldClearButton(clear)
    }
}

/** The most a search box's "via …" credit may take, so the query keeps the rest. */
private val SEARCH_CREDIT_MAX_WIDTH = 112.dp

/** The ✕ at the end of a search box, which empties it. */
@Composable
internal fun FieldClearButton(onClear: () -> Unit) {
    PanelFieldButton(
        Icons.Outlined.Close,
        stringResource(R.string.ime_clipboard_search_clear_desc),
        tint = LocalKbTheme.current.toolbarIcon,
        onClick = onClear,
    )
}

/**
 * The tappable search field at the top of the media panels — same
 * key-rerouting trick as emoji search: tapping it keeps the key rows on
 * screen and typing goes into [KeyboardUiState.mediaQuery].
 */
@Composable
private fun MediaSearchBar(
    state: KeyboardUiState,
    placeholder: String,
    onQueryTap: () -> Unit,
    attribution: String? = null,
    // A provider's "Powered by" mark beside the box, while it answers.
    logo: GifSource? = null,
    focused: Boolean = false,
    // Drawn after the box and its credit: the switch to the emoji and the
    // other media panel, when it sits up here (issue #366).
    trailing: (@Composable () -> Unit)? = null,
    // The ✕ that empties the query, while there is one (#907).
    onClear: (() -> Unit)? = null,
) {
    val kb = LocalKbTheme.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            // Nothing under it: [MediaHeaderReveal] spaces what follows.
            .padding(start = PanelMetrics.RowInset, top = PanelMetrics.RowGap, end = PanelMetrics.RowInset),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val clear = onClear?.takeIf { state.mediaQuery.isNotEmpty() }
        PanelField(
            query = state.mediaQuery,
            placeholder = if (state.mediaSearchActive) {
                stringResource(R.string.ime_media_search_active_hint)
            } else {
                placeholder
            },
            active = state.mediaSearchActive,
            textColor = kb.suggestionText,
            placeholderColor = kb.secondaryText,
            modifier = Modifier.weight(1f),
            icon = Icons.Outlined.Search,
            iconTint = kb.toolbarIcon,
            focused = focused,
            onClick = onQueryTap,
            endInset = if (clear != null) PanelMetrics.FieldButtonInset else PanelMetrics.FieldInset,
            end = clear?.let { { FieldClearButton(it) } },
        )
        if (attribution != null) {
            // Capped, so a long credit never squeezes the box shut.
            Text(
                attribution,
                color = kb.secondaryText,
                fontSize = 9.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 8.dp).widthIn(max = SEARCH_CREDIT_MAX_WIDTH),
            )
        }
        if (logo != null) ProviderLogo(logo, height = 9.dp, modifier = Modifier.padding(start = 8.dp))
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        }
    }
}

/**
 * Centered message with an optional action chip, in panel theme colors.
 * [secondaryLabel] adds a second chip beside the first.
 */
@Composable
private fun PanelNotice(
    message: String,
    actionLabel: String? = null,
    onAction: () -> Unit = {},
    secondaryLabel: String? = null,
    onSecondary: () -> Unit = {},
) {
    val kb = LocalKbTheme.current
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            message,
            color = kb.toolbarIcon,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 24.dp),
        )
        if (actionLabel != null) {
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PanelNoticeChip(actionLabel, active = true, onClick = onAction)
                if (secondaryLabel != null) PanelNoticeChip(secondaryLabel, active = false, onClick = onSecondary)
            }
        }
    }
}

@Composable
private fun PanelNoticeChip(label: String, active: Boolean, onClick: () -> Unit) {
    val kb = LocalKbTheme.current
    Text(
        label,
        color = if (active) kb.chipActiveText else kb.chipText,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .clip(kb.chipShape())
            .frostGlass(kb, kb.chipShape(), FrostSurface.CHIPS)
            .background(if (active) kb.chipActive else kb.chip)
            .chipBorder(kb, kb.chipShape())
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

/**
 * The panel is empty because data saving is holding the fetch.
 *
 * Two shapes, from the two answers the user can have given: "ask each time"
 * offers the fetch here, and a tap on that chip allows this feature for the
 * rest of the session; "turn off" says so and offers nothing, because they
 * have already answered. Both name the connection rather than blaming the
 * network, so an empty grid never reads as a bug.
 */
@Composable
private fun MeteredNotice(canAllow: Boolean, onAllow: () -> Unit) {
    PanelNotice(
        message = stringResource(
            if (canAllow) R.string.ime_metered_ask_body else R.string.ime_metered_off_body,
        ),
        actionLabel = stringResource(R.string.ime_metered_allow_action).takeIf { canAllow },
        onAction = onAllow,
    )
}

/**
 * Standing bar across the top of a media grid: this field takes no rich
 * content, so nothing here can be sent into it. Deliberately not a toast —
 * the limitation belongs to the field, not to the tap, so it stays visible
 * for as long as that field is focused.
 */
@Composable
private fun MediaUnsupportedNotice(stickers: Boolean) {
    val kb = LocalKbTheme.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            // The rows over it leave their own gap; this one's stays while they are folded.
            .padding(start = PanelMetrics.RowInset, end = PanelMetrics.RowInset, bottom = PanelMetrics.RowGap)
            .clip(kb.cardShape())
            .frostGlass(kb, kb.cardShape(), FrostSurface.CARDS)
            .background(kb.chip)
            .chipBorder(kb, kb.cardShape())
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Outlined.Info,
            contentDescription = null,
            modifier = Modifier.size(14.dp),
            tint = kb.toolbarIcon,
        )
        Spacer(Modifier.width(6.dp))
        Text(
            if (stickers) {
                stringResource(R.string.ime_sticker_unsupported_field_notice)
            } else {
                stringResource(R.string.ime_gif_unsupported_field_notice)
            },
            color = kb.toolbarIcon,
            fontSize = 11.sp,
            maxLines = 2,
        )
    }
}

@Composable
private fun PanelSpinner() {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(
            modifier = Modifier.size(28.dp),
            strokeWidth = 3.dp,
            color = LocalKbTheme.current.accent,
        )
    }
}

// ---- GIF & sticker panels ----

// GIF/sticker picker: trending on open unless it is turned off (MediaLanding),
// live search from the search bar,
// animated previews, tap to download & commit into the editor. With
// several providers configured, either a chip per source or one
// evenly-mixed grid, per the tool's settings.

/**
 * The hint in the search box. A grid from KLIPY or GIPHY names it: "Search
 * KLIPY" is a condition of KLIPY's production key, and GIPHY's own search
 * boxes read "Search GIPHY". Otherwise GIFs and stickers each have their own
 * wording.
 */
@Composable
private fun gifSearchHint(state: KeyboardUiState, stickers: Boolean): String {
    if (dynamicGrid(state, stickers)) return stringResource(R.string.ime_dynsticker_search_hint)
    val brand = gifBrand(state, stickers)
    if (brand != null) {
        return stringResource(R.string.ime_media_search_provider, stringResource(GifSources.displayNameRes(brand)))
    }
    return stringResource(if (stickers) R.string.ime_sticker_search_hint else R.string.ime_gif_search_hint)
}

/**
 * "from Wikimedia Commons": the providers this grid is pulling from that have
 * no mark of their own. KLIPY and GIPHY get theirs from [ProviderLogo].
 */
@Composable
private fun gifAttribution(state: KeyboardUiState, stickers: Boolean = false): String? {
    // Nothing to credit for packs on the device, or for stickers drawn on it.
    if (dynamicGrid(state, stickers)) return null
    val credited = gifTargets(state, stickers).filter { !it.onDevice && it.source !in BRANDED_SOURCES }
    if (credited.isEmpty()) return null
    val names = StringBuilder()
    for (target in credited) {
        if (names.isNotEmpty()) names.append(" · ")
        names.append(target.name.ifBlank { stringResource(GifSources.displayNameRes(target.source)) })
    }
    return stringResource(R.string.ime_media_attribution, names.toString())
}

/**
 * KLIPY or GIPHY, when the grid pulls from one: the search bar then carries
 * its "Powered by" mark. GIPHY is never mixed with anything
 * ([GifSource.ownGrid]), so a grid has at most one of the two.
 */
private fun gifBrand(state: KeyboardUiState, stickers: Boolean): GifSource? =
    if (dynamicGrid(state, stickers)) null else gifTargets(state, stickers).firstOrNull { it.source in BRANDED_SOURCES }?.source

/** Whether the stickers panel is on its Text chip: dynamic stickers, drawn from the words in the search box. */
internal fun dynamicGrid(state: KeyboardUiState, stickers: Boolean): Boolean =
    stickers && state.settings.gif.dynamic.enabled && state.mediaProvider == DynStickerController.CHIP_KEY

/** The Text chip after the providers' own, on the stickers panel with dynamic stickers on. */
private fun extraChips(state: KeyboardUiState, stickers: Boolean): List<com.wasimaster.wmkeyboard.core.tools.SourceChip> =
    if (stickers && state.settings.gif.dynamic.enabled) listOf(GifSources.dynamicChip(DynStickerController.CHIP_KEY)) else emptyList()

private fun gifTargets(state: KeyboardUiState, stickers: Boolean): List<MediaTarget> = GifSources.targets(
    gifSourcesFor(state, stickers),
    state.mediaProvider,
    MediaProviders.mode(state.settings, stickers),
)

/** The tool's providers as the service asks them; see [MediaProviders]. */
private fun gifSourcesFor(state: KeyboardUiState, stickers: Boolean): List<MediaTarget> =
    MediaProviders.targets(state.settings, stickers)

/** The providers whose terms ask for their own "Powered by" mark rather than a line of text. */
private val BRANDED_SOURCES = setOf(GifSource.KLIPY, GifSource.GIPHY)

/**
 * The provider's "Powered by" mark at the end of the search box, from the kit
 * each one hands to API partners. Both make it a condition of a production key.
 *
 * KLIPY's is one colour, so it takes the panel's secondary text, as KLIPY
 * ships it in grey, black and white for exactly that. GIPHY's carries its
 * coloured logo and cannot be tinted: white lettering on a dark panel, and on
 * a light one the black plate GIPHY's kit gives for light backgrounds.
 */
@Composable
private fun ProviderLogo(source: GifSource, height: Dp, modifier: Modifier = Modifier) {
    val kb = LocalKbTheme.current
    if (source == GifSource.KLIPY) {
        Icon(
            painterResource(R.drawable.ime_powered_by_klipy),
            contentDescription = stringResource(R.string.ime_media_powered_by_klipy),
            modifier = modifier
                .height(height)
                .aspectRatio(KLIPY_LOGO_ASPECT),
            tint = kb.secondaryText,
        )
        return
    }
    // Light text means a dark panel.
    val darkPanel = kb.suggestionText.luminance() > 0.5f
    val art = if (darkPanel) R.drawable.ime_powered_by_giphy_on_dark else R.drawable.ime_powered_by_giphy_on_light
    Image(
        painterResource(art),
        contentDescription = stringResource(R.string.ime_media_powered_by_giphy),
        // The plate has its own margin round the lettering, so it stands a little taller.
        modifier = modifier
            .height(if (darkPanel) height else height * GIPHY_PLATE_SCALE)
            .aspectRatio(if (darkPanel) GIPHY_LOGO_ASPECT else GIPHY_PLATE_ASPECT),
    )
}

/** Width over height of each "Powered by" artwork, so it sizes from a height alone. */
private const val KLIPY_LOGO_ASPECT = 2335.63f / 396.67f
private const val GIPHY_LOGO_ASPECT = 578f / 77f
private const val GIPHY_PLATE_ASPECT = 641f / 136f
private const val GIPHY_PLATE_SCALE = 1.5f

/**
 * "via Brave" or "via Tavily" in the web and image search bars, for whichever
 * service answers. Brave's terms ask for the credit. A SearXNG instance is the
 * user's own server, so it gets none.
 */
@Composable
internal fun searchAttribution(settings: KeyboardSettings): String? {
    val (via, usageKey) = when (ToolApiKeys.searchBackend(settings)) {
        SearchBackend.BRAVE -> stringResource(R.string.ime_search_attribution_brave) to
            // The build's own key is shared by everyone: its quota is not the user's.
            "brave".takeIf { settings.providerCredential(UsageTypes.BRAVE.id)?.apiKey?.isNotBlank() == true }
        SearchBackend.TAVILY -> stringResource(R.string.ime_search_attribution_tavily) to "tavily"
        SearchBackend.KEENABLE -> return stringResource(R.string.ime_search_attribution_keenable)
        SearchBackend.MWMBL -> return stringResource(R.string.ime_search_attribution_mwmbl)
        SearchBackend.WIBY -> return stringResource(R.string.ime_search_attribution_wiby)
        // Its results are CC BY-NC-SA: the credit is a condition, not a courtesy.
        SearchBackend.MARGINALIA -> return stringResource(R.string.ime_search_attribution_marginalia)
        SearchBackend.WIKIPEDIA -> return stringResource(R.string.ime_search_attribution_wikipedia)
        // Each result also names its engines, Marginalia's credit among them.
        SearchBackend.METASEARCH -> return stringResource(R.string.ime_search_attribution_metasearch)
        // Each result names the plugin as its engine.
        SearchBackend.PLUGIN -> return null
        SearchBackend.SEARXNG, SearchBackend.BROWSER, null -> return null
    }
    // What the service last said is left this month (#1135), when it said;
    // on Brave's prepaid plans, which report no balance, the free credit
    // less this phone's searches, marked as an estimate (#1385).
    val left = usageKey?.let { key ->
        val version by ServiceUsage.version.collectAsState()
        remember(version, key) { ServiceUsage.left(key) }
    } ?: return via
    val amount = java.text.NumberFormat.getIntegerInstance().format(left.amount)
    return if (left.estimate) {
        stringResource(R.string.ime_search_attribution_free_left, via, amount)
    } else {
        stringResource(R.string.ime_search_attribution_left, via, amount)
    }
}

/** The GIF/sticker search box sized for a [FullBleedTool] header row. */
@Composable
internal fun RowScope.GifHeaderSearchBar(
    state: KeyboardUiState,
    stickers: Boolean,
    onQueryTap: () -> Unit,
    onClear: (() -> Unit)? = null,
) {
    MediaHeaderSearchBar(
        state = state,
        placeholder = gifSearchHint(state, stickers),
        onQueryTap = onQueryTap,
        attribution = gifAttribution(state, stickers),
        logo = gifBrand(state, stickers),
        onClear = onClear,
    )
}

/**
 * @param state the live keyboard UI state, read for the gif/sticker tab.
 * @param stickers true for the sticker tab, false for gif.
 * @param onQueryTap the search box was tapped.
 * @param onRetry the failed load should be retried.
 * @param onSelect a result was picked for sending.
 * @param onSourceSelect the gif/sticker source was switched.
 * @param onOpenToolSettings the panel's own settings row was tapped.
 * @param fullBleed the panel is inside a [FullBleedTool], which owns the
 *   height and hosts the search box in its header — so the body draws
 *   neither.
 * @param onCategorySelect a category chip was tapped.
 * @param onLongPress a result was long-pressed.
 * @param onPackFilter the sticker-pack filter changed, or was cleared.
 * @param onSaveToPack a result should be saved into a local pack: a sticker
 *   into one of the user's, a GIF into the offline GIFs, or out of them when
 *   it is there already (#1640).
 * @param onFavouriteToggle a GIF should go into the favourites, or come out (#597).
 * @param onCopy a result should be copied to the clipboard.
 * @param onReport a result should be reported.
 * @param onDismissAction the open long-press action sheet should close.
 * @param onOpenRoute a settings route should open.
 * @param switcher the switch to the emoji and the other media panel, drawn at
 *   the end of the search bar (issue #366). Unused in [fullBleed], whose
 *   header is the host's to fill.
 * @param inGrid the panel is the browser cell of its layout (#538), or a
 *   search under the toolbar. Whichever it is owns the height, as the
 *   full-bleed chrome does, so the body fills what it is given.
 * @param onQueryClear the ✕ in the search box was tapped (#907).
 */
@Composable
internal fun GifPanel(
    state: KeyboardUiState,
    stickers: Boolean,
    onQueryTap: () -> Unit,
    onRetry: () -> Unit,
    onSelect: (GifItem) -> Unit,
    onSourceSelect: (String) -> Unit,
    onOpenToolSettings: (ToolbarTool) -> Unit,
    fullBleed: Boolean = false,
    onCategorySelect: (String) -> Unit = {},
    onLongPress: (GifItem) -> Unit = {},
    onPackFilter: (String?) -> Unit = {},
    onSaveToPack: (GifItem, String?) -> Unit = { _, _ -> },
    onFavouriteToggle: (GifItem) -> Unit = {},
    onCopy: (GifItem) -> Unit = {},
    onReport: (GifItem) -> Unit = {},
    onDismissAction: () -> Unit = {},
    onOpenRoute: (String) -> Unit = {},
    switcher: (@Composable () -> Unit)? = null,
    inGrid: Boolean = false,
    onQueryClear: (() -> Unit)? = null,
    /** The Text chip's grid (dynamic stickers): its filter, its fill sheet and its menu rows. */
    dynamic: DynStickerCallbacks = DynStickerCallbacks(),
) {
    val ui = if (stickers) state.sticker else state.gif
    val tool = if (stickers) ToolbarTool.STICKER else ToolbarTool.GIF
    val sources = gifSourcesFor(state, stickers)
    val mode = MediaProviders.mode(state.settings, stickers)
    val chips = GifSources.chips(sources, mode, extraChips(state, stickers))
    val textGrid = dynamicGrid(state, stickers)
    val dynUi by dynamic.state.collectAsState()
    val localGrid = !textGrid &&
        GifSources.targets(sources, state.mediaProvider, mode).map { it.source } == listOf(GifSource.LOCAL)
    // "Add to which pack?", up when the add chip is pressed under All with
    // more than one pack to choose from. Panel-local: nothing else reads it.
    var choosingAddPack by remember { mutableStateOf(false) }
    // With no packs at all the empty grid has its own way in, so the add
    // chip waits for the first one.
    val canAdd = localGrid && state.stickerPacks.isNotEmpty() && !state.mediaSearchActive
    val onAdd: () -> Unit = {
        val target = stickerAddTarget(state.stickerPacks, state.stickerPackId)
        if (target == null) {
            choosingAddPack = true
        } else {
            onOpenRoute(stickerPackAddRoute(target))
        }
    }
    // The sticker generator, into the same pack the add chip would pick; with
    // several and none chosen, the generator asks.
    val onCreate: () -> Unit = {
        onOpenRoute(stickerGeneratorRoute(stickerAddTarget(state.stickerPacks, state.stickerPackId)))
    }
    // The search box and the chip rows fold away while the results scroll
    // down, when the setting asks (see [MediaChrome]).
    val chrome = LocalMediaChrome.current
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        // In a layout cell the keys around it have taken some of the key area.
        val available = if (inGrid) maxHeight else null
        val categoryRow = showMediaCategories(state, localGrid || textGrid, fullBleed, state.acceptsRichMedia, available)
        // The favourites live on the category row, which a short panel, or a
        // field that takes no images, does not draw. A star in the search bar
        // is then their way in, and costs no height (#597).
        val favouritesStar = !stickers && !categoryRow && !state.mediaSearchActive &&
            (state.gifFavouriteIds.isNotEmpty() || state.mediaCategory == MediaCategories.FAVOURITES)
        val trailing: (@Composable () -> Unit)? = if (favouritesStar) {
            {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FavouritesStar(
                        on = state.mediaCategory == MediaCategories.FAVOURITES,
                        onClick = { onCategorySelect(MediaCategories.FAVOURITES) },
                    )
                    if (switcher != null) {
                        Spacer(Modifier.width(8.dp))
                        switcher()
                    }
                }
            }
        } else {
            switcher
        }
        Column(modifier = Modifier.fillMaxSize()) {
            PanelFocusTarget(
                panel = state.panel,
                region = FocusRegion.SEARCH,
                count = 1,
                columns = 1,
                onActivate = { onQueryTap() },
            )
            // The field publishes the MIME types it accepts; when none of them
            // is an image, nothing this panel can send will ever arrive. Say so
            // once, up front, instead of letting every tap end in a download
            // and a "copied, paste it instead" toast.
            val unsupported = !state.acceptsRichMedia
            // Not while the search box is up — the panel is squeezed to a couple
            // of rows there, and the notice is waiting when the results land.
            val notice = unsupported && !state.mediaSearchActive
            val searches = recentSearchesShown(state)
            val searchRoom = recentSearchRoom(this@BoxWithConstraints.maxHeight, fullBleed)
            val rows = mediaRowsShown(
                fullBleed = fullBleed,
                searching = state.mediaSearchActive,
                chips = chips.isNotEmpty() || textGrid || canAdd,
                // The recent searches take the category row's place while the box has the keys.
                categories = categoryRow || searches.isNotEmpty(),
            )
            // Outside the list, so scrolled results stop short of what is over them.
            MediaHeaderReveal(
                collapsed = chrome?.collapsed(state) == true,
                gapBelow = if (rows) PanelMetrics.RowGap else 0.dp,
            ) {
                if (!fullBleed) {
                    MediaSearchBar(
                        state = state,
                        placeholder = gifSearchHint(state, stickers),
                        onQueryTap = onQueryTap,
                        attribution = gifAttribution(state, stickers),
                        logo = gifBrand(state, stickers),
                        focused = state.focusedIndex(FocusRegion.SEARCH) == 0,
                        trailing = trailing,
                        onClear = onQueryClear,
                    )
                }
                if (searches.isNotEmpty()) RecentSearchChips(state, searches, searchRoom)
                if (chips.isNotEmpty() && !state.mediaSearchActive) {
                    // Tab reaches the source chips: results are useless if the
                    // keyboard can browse them but not switch where they come from.
                    PanelFocusTarget(
                        panel = state.panel,
                        region = FocusRegion.CHIPS,
                        count = chips.size,
                        columns = chips.size,
                        onActivate = { index -> chips.getOrNull(index)?.let { onSourceSelect(it.key) } },
                    )
                    // The add chip ends this row rather than taking a row of its
                    // own under it: with one pack there is nothing else to put
                    // there, and a row for one small chip was a row of stickers.
                    GifSourceChips(
                        chips = chips,
                        selectedIndex = GifSources.selectedChip(chips, state.mediaProvider, sources, mode),
                        onSelect = onSourceSelect,
                        focused = state.focusedIndex(FocusRegion.CHIPS),
                        onAdd = if (canAdd) onAdd else null,
                        onCreate = if (canAdd) onCreate else null,
                    )
                }
                // The pack filter, from two packs up; with no source chips to sit
                // beside, the add chip leads it, alone for a single pack.
                // The Text grid's own row: all, stickers or memes, favourites, packs.
                if (textGrid && !state.mediaSearchActive) DynFilterRow(dynUi, dynamic.onAction)
                if (canAdd && (chips.isEmpty() || state.stickerPacks.size > 1)) {
                    StickerPackChips(
                        packs = state.stickerPacks,
                        selected = state.stickerPackId,
                        onSelect = onPackFilter,
                        onAdd = if (chips.isEmpty()) onAdd else null,
                        onCreate = if (chips.isEmpty()) onCreate else null,
                    )
                }
                if (categoryRow) {
                    // Trending first, so there is always a way back out of a
                    // category — and somewhere for the focus ring to sit when no
                    // category is on. The GIF panel's own lists lead it (#597):
                    // favourites once there are any, recent when turned on.
                    val entries = gifCollectionChips(state, stickers) +
                        listOfNotNull(unsearchedChip(state, stickers)) + state.mediaCategories
                    PanelFocusTarget(
                        panel = state.panel,
                        region = FocusRegion.CATEGORIES,
                        count = entries.size,
                        columns = entries.size,
                        onActivate = { index ->
                            entries.getOrNull(index)?.let { onCategorySelect(it.term) }
                        },
                    )
                    GifCategoryChips(
                        categories = entries,
                        selected = state.mediaCategory,
                        onSelect = onCategorySelect,
                        focused = state.focusedIndex(FocusRegion.CATEGORIES),
                    )
                }
            }
            if (notice) MediaUnsupportedNotice(stickers)
            // Weighted, so the results, the notices and the spinner fill
            // whatever the rows above leave.
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                // The recent searches can take all the room there is over the keys.
                if (searches.isEmpty() || resultsFitUnderSearches(searchRoom)) when (ui) {
                    MediaUi.NeedKey -> PanelNotice(
                        if (stickers) {
                            stringResource(R.string.ime_sticker_need_key_body)
                        } else {
                            stringResource(R.string.ime_gif_need_key_body)
                        },
                        actionLabel = stringResource(R.string.ime_open_settings_action),
                        onAction = { onOpenToolSettings(tool) },
                    )
                    MediaUi.Loading -> PanelSpinner()
                    is MediaUi.Error -> {
                        val keyRoute = ui.keyRoute
                        if (keyRoute != null) {
                            // GIPHY limited the build's shared key: the way out is a
                            // key of the user's own, so that is the chip, with Retry
                            // beside it for when the hour turns over.
                            PanelNotice(
                                ui.message,
                                actionLabel = stringResource(R.string.ime_media_add_own_key_action),
                                onAction = { onOpenRoute(keyRoute) },
                                secondaryLabel = stringResource(CommonR.string.common_retry),
                                onSecondary = onRetry,
                            )
                        } else {
                            PanelNotice(
                                ui.message,
                                actionLabel = stringResource(CommonR.string.common_retry),
                                onAction = onRetry,
                            )
                        }
                    }
                    is MediaUi.Metered -> MeteredNotice(ui.canAllow, onRetry)
                    is MediaUi.Ready -> {
                        if (ui.items.isEmpty() && textGrid) {
                            DynEmptyNotice(filtered = dynUi.filter != null || ui.query.isNotBlank(), onAction = dynamic.onAction)
                        } else if (ui.items.isEmpty()) {
                            LocalStickerEmptyNotice(
                                category = state.mediaCategory,
                                localGrid = localGrid,
                                state = state,
                                query = ui.query,
                                stickers = stickers,
                                onOpenRoute = onOpenRoute,
                                onOpenSettings = { onOpenToolSettings(tool) },
                            )
                        } else {
                            // Dimmed rather than removed when the field can't take
                            // them: long-press (save, copy, report) still works, and
                            // the user can see what they'd get in a field that
                            // accepts it.
                            Box(modifier = Modifier.alpha(if (unsupported) 0.45f else 1f)) {
                                val gif = state.settings.gif
                                GifGrid(
                                    items = ui.items,
                                    downloadingId = state.mediaDownloadingId,
                                    progress = state.mediaDownloadProgress,
                                    queue = state.mediaQueue,
                                    onSelect = onSelect,
                                    onLongPress = onLongPress,
                                    panel = state.panel,
                                    focused = state.focusedIndex(),
                                    perRow = if (stickers) gif.stickerPerRow else gif.gifPerRow,
                                    spacing = gif.gridSpacing.dp,
                                    gapAbove = if (rows || notice) PanelMetrics.RowGap else 0.dp,
                                    scroll = chrome?.connection,
                                )
                            }
                        }
                    }
                }
            }
        }
        if (choosingAddPack) {
            StickerAddPackSheet(
                packs = state.stickerPacks,
                onPick = { packId ->
                    choosingAddPack = false
                    onOpenRoute(stickerPackAddRoute(packId))
                },
                onDismiss = { choosingAddPack = false },
            )
        }
        if (stickers) OwnStickerUndoBar(hidden = state.mediaSearchActive)
        val action = state.mediaAction
        val own = action?.let { ownSticker(it, state.stickerPacks) }
        if (action != null && own != null) {
            OwnStickerSheet(
                item = action,
                own = own,
                packs = state.stickerPacks,
                onCopy = onCopy,
                onOpenRoute = onOpenRoute,
                onDismiss = onDismissAction,
            )
        } else if (action != null) {
            MediaActionSheet(
                item = action,
                stickers = stickers,
                packs = state.stickerPacks,
                favourite = action.id in state.gifFavouriteIds,
                offline = if (stickers) null else GifSaving.action(action, state.savedGifs, online = InternetPermission.granted),
                onSaveToPack = onSaveToPack,
                onFavouriteToggle = onFavouriteToggle,
                onCopy = onCopy,
                onReport = onReport,
                onOpenRoute = onOpenRoute,
                onDismiss = onDismissAction,
                dynamic = dynamic,
            )
        }
        // The fill sheet over the Text grid: several texts, a photo, a face or a colour.
        val sheet = dynUi.sheet
        if (stickers && sheet != null) DynFillSheet(sheet, rememberMediaImageLoader(), dynamic.onAction)
    }
}

/**
 * The chips for the GIF panel's own lists (#597), ahead of Trending.
 * Favourites waits for the first one, so a user who never stars a GIF never
 * sees an empty chip; it stays while it is the one selected, so taking the
 * last one out does not pull the chip out from under the finger.
 */
internal fun gifCollectionChips(state: KeyboardUiState, stickers: Boolean): List<MediaCategory> {
    if (stickers) return emptyList()
    val chips = ArrayList<MediaCategory>(2)
    if (state.gifFavouriteIds.isNotEmpty() || state.mediaCategory == MediaCategories.FAVOURITES) {
        chips += MediaCategory(term = MediaCategories.FAVOURITES, labelRes = R.string.ime_gif_favourites_label)
    }
    // Also where the panel opens on it with the list off, which the grid then says.
    if (state.settings.gif.recentGifs || state.mediaHome() == MediaCategories.RECENT) {
        chips += MediaCategory(term = MediaCategories.RECENT, labelRes = R.string.ime_gif_recent_label)
    }
    return chips
}

/**
 * The chip for the grid with nothing searched for, with the blank term:
 * Trending. With that turned off (#1660) it is All where the grid is packs on
 * the phone, which always show, and there is no such chip for a provider.
 */
internal fun unsearchedChip(state: KeyboardUiState, stickers: Boolean): MediaCategory? {
    if (MediaLanding.showsTrending(state.settings.gif.openOn)) {
        return MediaCategory(term = "", labelRes = R.string.ime_media_category_trending_label)
    }
    val targets = gifTargets(state, stickers)
    if (targets.isEmpty() || targets.any { !it.onDevice }) return null
    return MediaCategory(term = "", labelRes = R.string.ime_sticker_pack_all_label)
}

/** The search bar's way into the GIF favourites, for when the category row is not drawn; lit while they show. */
@Composable
private fun FavouritesStar(on: Boolean, onClick: () -> Unit) {
    val kb = LocalKbTheme.current
    val shape = kb.chipShape()
    Box(
        modifier = Modifier
            .size(PanelMetrics.HeaderControl)
            .clip(shape)
            .frostGlass(kb, shape, FrostSurface.CHIPS)
            .background(if (on) kb.chipActive else kb.chip)
            .chipBorder(kb, shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Outlined.Star,
            contentDescription = stringResource(R.string.ime_gif_favourites_label),
            modifier = Modifier.size(20.dp),
            tint = if (on) kb.chipActiveText else kb.toolbarIcon,
        )
    }
}

/** The empty grid: local packs have their own way of being empty, and so do favourites and recent GIFs. */
@Composable
private fun LocalStickerEmptyNotice(
    category: String?,
    localGrid: Boolean,
    state: KeyboardUiState,
    query: String,
    stickers: Boolean,
    onOpenRoute: (String) -> Unit,
    onOpenSettings: () -> Unit,
) {
    when {
        !stickers && category == MediaCategories.FAVOURITES ->
            PanelNotice(stringResource(R.string.ime_gif_favourites_empty))
        !stickers && category == MediaCategories.RECENT ->
            RecentGifsEmptyNotice(state, onOpenSettings)
        !localGrid -> PanelNotice(
            when {
                query.isBlank() && !MediaLanding.showsTrending(state.settings.gif.openOn) -> stringResource(
                    when {
                        stickers -> R.string.ime_sticker_home_empty
                        category == MediaCategories.MEMES -> R.string.ime_meme_home_empty
                        else -> R.string.ime_gif_home_empty
                    },
                )
                query.isBlank() -> stringResource(R.string.ime_media_trending_empty)
                stickers -> stringResource(R.string.ime_sticker_search_empty, query)