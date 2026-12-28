package com.wasimaster.wmkeyboard.ime.ui.gallery

import android.media.MediaPlayer
import android.widget.VideoView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil3.compose.AsyncImage
import com.wasimaster.wmkeyboard.core.icons.symbols.automirrored.outlined.ArrowBack
import com.wasimaster.wmkeyboard.core.icons.symbols.automirrored.outlined.Send
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Add
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Edit
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Delete
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Info
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Pause
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.PlayArrow
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Remove
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.ZoomIn
import com.wasimaster.wmkeyboard.core.media.gallery.GalleryItem
import com.wasimaster.wmkeyboard.core.media.gallery.GalleryKind
import com.wasimaster.wmkeyboard.core.media.gallery.GalleryPath
import com.wasimaster.wmkeyboard.core.media.gallery.MediaPrep
import com.wasimaster.wmkeyboard.core.media.gallery.edit.PhotoEdit
import com.wasimaster.wmkeyboard.core.media.gallery.edit.PhotoEditRenderer
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.ime.R
import com.wasimaster.wmkeyboard.ime.gallery.GalleryAction
import com.wasimaster.wmkeyboard.ime.gallery.GalleryUi
import com.wasimaster.wmkeyboard.ime.gallery.SendMode
import com.wasimaster.wmkeyboard.ime.gallery.ViewerUi
import com.wasimaster.wmkeyboard.ime.ui.FilePathLine
import com.wasimaster.wmkeyboard.ime.ui.LocalKbTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow

/**
 * A photo or video full size, at the sheet's full height: swipe between
 * them, pinch, double-tap or use the zoom slider, drag down to put it away. The bars over
 * it pick it, open it in the editor, and send; a tap on the picture hides
 * them for an unobstructed look. [showPath] is off on the lock screen, where
 * the details leave out the path.
 */
@Composable
internal fun GalleryViewer(ui: GalleryUi, viewer: ViewerUi, showPath: Boolean, act: (GalleryAction) -> Unit) {
    val items = ui.viewerItems
    if (items.isEmpty()) {
        LaunchedEffect(Unit) { act(GalleryAction.CloseViewer) }
        return
    }
    val pager = rememberPagerState(initialPage = viewer.index.coerceIn(0, items.lastIndex)) { items.size }
    LaunchedEffect(pager) {
        snapshotFlow { pager.currentPage }.collect { act(GalleryAction.ViewerPage(it)) }
    }
    // The grid behind keeps paging in as the viewer nears its end.
    LaunchedEffect(pager.currentPage, items.size) {
        if (!viewer.fromSelection && pager.currentPage >= items.size - 8) act(GalleryAction.LoadMore)
    }
    val scope = rememberCoroutineScope()
    val drop = remember { Animatable(0f) }
    val density = LocalDensity.current
    val dismissPx = with(density) { 140.dp.toPx() }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    LaunchedEffect(pager.currentPage) {
        scale = 1f
        offset = Offset.Zero
    }
    val zoomed = scale > 1f + ZOOM_EPSILON
    // Stays open from one picture to the next, so a row of them can be read closely.
    var zoomOpen by remember { mutableStateOf(false) }
    // Zooms about the middle of the screen: what is there stays there.
    fun zoomTo(to: Float) {
        val next = to.coerceIn(1f, MAX_ZOOM)
        offset = if (next <= 1f + ZOOM_EPSILON) Offset.Zero else clamp(offset * (next / scale), next, viewport)
        scale = next
    }
    val fade = (1f - abs(drop.value) / (dismissPx * 2.5f)).coerceIn(0.3f, 1f)

    Box(
        Modifier
            .fillMaxSize()
            .background(PhotoBackdrop.copy(alpha = fade))
            .onSizeChanged { viewport = it }
            .pointerInput(zoomed) {
                if (zoomed) return@pointerInput
                detectVerticalDragGestures(
                    onDragEnd = {
                        scope.launch {
                            if (abs(drop.value) > dismissPx) {
                                act(GalleryAction.CloseViewer)
                            } else {
                                drop.animateTo(0f, tween(180))
                            }
                        }
                    },
                ) { change, amount ->
                    change.consume()
                    scope.launch { drop.snapTo(drop.value + amount) }
                }
            },
    ) {
        HorizontalPager(
            state = pager,
            userScrollEnabled = !zoomed,
            key = { items.getOrNull(it)?.id ?: it.toLong() },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationY = drop.value
                    val s = 1f - (abs(drop.value) / (dismissPx * 6f)).coerceIn(0f, 0.15f)
                    scaleX = s
                    scaleY = s
                },
        ) { page ->
            val item = items[page]
            val current = page == pager.currentPage
            if (item.kind == GalleryKind.VIDEO) {
                VideoPage(item, current, viewer.muted, onTap = { act(GalleryAction.ViewerChrome) })
            } else {
                var still by remember(item.id, item.modifiedSec) { mutableStateOf<IntSize?>(null) }
                Box(
                    Modifier
                        .fillMaxSize()
                        .zoomAndPan(
                            zoomed = current && zoomed,
                            onTransform = { z, pan ->
                                if (!current) return@zoomAndPan
                                val next = (scale * z).coerceIn(1f, MAX_ZOOM)
                                scale = next
                                offset = if (next <= 1f + ZOOM_EPSILON) Offset.Zero else clamp(offset + pan, next, viewport)
                            },
                            onDoubleTap = {
                                if (scale > 1f + ZOOM_EPSILON) {
                                    scale = 1f
                                    offset = Offset.Zero
                                } else {
                                    scale = DOUBLE_TAP_ZOOM
                                    offset = Offset.Zero
                                }
                            },
                            onTap = { act(GalleryAction.ViewerChrome) },
                        )
                        .graphicsLayer {
                            if (current) {
                                scaleX = scale
                                scaleY = scale
                                translationX = offset.x
                                translationY = offset.y
                            }
                        },
                ) {
                    val edit = ui.editOf(item.id)
                    if (edit.isEmpty) {
                        AsyncImage(
                            model = item.uri,
                            contentDescription = null,
                            imageLoader = rememberGalleryImageLoader(),
                            contentScale = ContentScale.Fit,
                            onSuccess = { still = stillSize(it) },
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        EditedPhoto(item, edit)
                    }
                    val shown = still
                    // The full-resolution detail is the original's: an edited photo zooms its own picture.
                    if (current && zoomed && shown != null && edit.isEmpty) {
                        PictureDetail(item.uri, shown, scale = { scale }, pan = { offset }, version = item.modifiedSec)
                    }
                }
            }
        }

        val item = items.getOrNull(pager.currentPage) ?: items.first()
        AnimatedVisibility(viewer.chrome && drop.value == 0f, enter = fadeIn(tween(150)), exit = fadeOut(tween(150))) {
            Box(Modifier.fillMaxSize()) {
                TopBar(ui, viewer, item, pager.currentPage, items.size, act, Modifier.align(Alignment.TopCenter))
                BottomBar(
                    ui,
                    item,
                    act,
                    Modifier.align(Alignment.BottomCenter),
                    zoomOpen = zoomOpen,
                    onZoomOpen = { zoomOpen = !zoomOpen },
                    zoomRow = { ZoomRow(scale) { zoomTo(it) } },
                ) { index ->
                    scope.launch { pager.animateScrollToPage(index) }
                }
            }
        }
        if (viewer.infoOpen) InfoCard(item, showPath, act, Modifier.align(Alignment.Center)) { act(GalleryAction.ViewerInfo) }
        ui.confirmDelete?.let { DeleteWarning(ui.deleting, act, Modifier.align(Alignment.Center)) }
    }
}

/**
 * The warning before a server picture is deleted (#1366), drawn in the panel
 * like the info card rather than as a dialog the keyboard window cannot host.
 */
@Composable
private fun DeleteWarning(deleting: Boolean, act: (GalleryAction) -> Unit, modifier: Modifier) {
    Column(
        modifier
            .padding(24.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color.Black.copy(alpha = 0.9f))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(stringResource(R.string.ime_gallery_immich_delete_title), color = OnPhoto, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Text(stringResource(R.string.ime_gallery_immich_delete_body), color = OnPhoto.copy(alpha = 0.85f), fontSize = 12.sp)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.ime_gallery_immich_delete_cancel),
                color = OnPhoto,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable(enabled = !deleting) { act(GalleryAction.DeleteRemote(confirm = false)) }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                stringResource(if (deleting) R.string.ime_gallery_immich_deleting else R.string.ime_gallery_immich_delete_confirm),
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Color(0xFFC62828))
                    .clickable(enabled = !deleting) { act(GalleryAction.DeleteRemote(confirm = true)) }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
    }
}

private fun clamp(candidate: Offset, scale: Float, viewport: IntSize): Offset {
    val slackX = (viewport.width * (scale - 1f) / 2f).coerceAtLeast(0f)
    val slackY = (viewport.height * (scale - 1f) / 2f).coerceAtLeast(0f)
    return Offset(candidate.x.coerceIn(-slackX, slackX), candidate.y.coerceIn(-slackY, slackY))
}

@Composable
private fun TopBar(
    ui: GalleryUi,
    viewer: ViewerUi,
    item: GalleryItem,
    page: Int,
    count: Int,
    act: (GalleryAction) -> Unit,
    modifier: Modifier,
) {
    Row(
        modifier
            .fillMaxWidth()
            .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent)))
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PhotoButton(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.ime_gallery_viewer_close)) {
            act(GalleryAction.CloseViewer)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(R.string.ime_gallery_viewer_counter, page + 1, count),
                color = OnPhoto,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            )
            if (item.dateMs > 0) Text(takenText(item.dateMs), color = OnPhoto.copy(alpha = 0.75f), fontSize = 11.sp, maxLines = 1)
        }
        // Deleting from the server, when the setting allows it (#1366).
        if (item.isRemote && ui.immichDelete) {
            PhotoButton(Icons.Outlined.Delete, stringResource(R.string.ime_gallery_immich_delete_desc)) {
                act(GalleryAction.AskDeleteRemote(item))
            }
            Spacer(Modifier.width(8.dp))
        }
        PhotoButton(Icons.Outlined.Info, stringResource(R.string.ime_gallery_viewer_info), active = viewer.infoOpen) {
            act(GalleryAction.ViewerInfo)
        }
        Spacer(Modifier.width(8.dp))
        Box(Modifier.size(38.dp).clickable { act(GalleryAction.Toggle(item)) }, contentAlignment = Alignment.Center) {
            SelectRing(ui.orderOf(item.id), size = 28.dp)
        }
    }
}

@Composable
private fun BottomBar(
    ui: GalleryUi,
    item: GalleryItem,
    act: (GalleryAction) -> Unit,
    modifier: Modifier,
    zoomOpen: Boolean,
    onZoomOpen: () -> Unit,
    zoomRow: @Composable () -> Unit,
    jump: (Int) -> Unit,
) {
    val kb = LocalKbTheme.current
    Column(
        modifier
            .fillMaxWidth()
            .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f))))
            .padding(bottom = 10.dp, top = 24.dp),
    ) {
        if (ui.selection.size > 1 || ui.viewer?.fromSelection == true) {
            val loader = rememberGalleryImageLoader()
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth().height(50.dp),
            ) {
                itemsIndexed(ui.selection, key = { _, it -> it.id }) { i, s ->
                    val on = s.id == item.id
                    // Drawn with its edit, like the strip under the grid: a cropped pick shows cropped.
                    Box(
                        Modifier
                            .size(if (on) 50.dp else 42.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .then(if (on) Modifier.background(kb.accent) else Modifier)
                            .clickable {
                                val inList = ui.viewerItems.indexOfFirst { it.id == s.id }
                                if (inList >= 0) jump(inList) else act(GalleryAction.OpenViewer(i, fromSelection = true))
                            },
                    ) { PickThumb(s, ui.editOf(s.id), loader) }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        // A video has no zoom.
        val zooms = item.kind != GalleryKind.VIDEO
        if (zooms && zoomOpen) {
            zoomRow()
            Spacer(Modifier.height(8.dp))
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (item.kind == GalleryKind.IMAGE) {
                PhotoButton(Icons.Outlined.Edit, stringResource(R.string.ime_gallery_edit)) { act(GalleryAction.OpenEditor(item.id)) }
                Spacer(Modifier.width(8.dp))
            }
            if (zooms) {
                PhotoButton(Icons.Outlined.ZoomIn, stringResource(R.string.ime_gallery_zoom), active = zoomOpen, onClick = onZoomOpen)
                Spacer(Modifier.width(8.dp))
            }
            Text(
                stringResource(qualityLabel(ui.quality)),
                color = OnPhoto,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.42f))
                    .clickable {
                        val all = com.wasimaster.wmkeyboard.core.media.gallery.GalleryQuality.entries
                        act(GalleryAction.SetQuality(all[(ui.quality.ordinal + 1) % all.size]))
                    }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            )
            Spacer(Modifier.weight(1f))
            val count = ui.selection.size
            Row(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(kb.accent)
                    .clickable {
                        // Nothing picked: Send means this one.
                        if (count == 0) act(GalleryAction.Toggle(item))
                        act(GalleryAction.Send(SendMode.NORMAL))
                    }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = null, tint = onAccent(kb.accent), modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    if (count > 1) stringResource(R.string.ime_gallery_send_count, count) else stringResource(R.string.ime_gallery_send),
                    color = onAccent(kb.accent),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

/**
 * The zoom by one finger or a mouse (#1937): minus, a slider and plus, and
 * how far in the picture is, which a tap takes back to the whole picture. The
 * slider runs on the logarithm of the zoom, so every step along it grows the
 * picture by as much as the one before; pinching moves it too.
 */
@Composable
private fun ZoomRow(scale: Float, onZoom: (Float) -> Unit) {
    val to = { at: Float -> onZoom(MAX_ZOOM.pow(at)) }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .clip(RoundedCornerShape(50))
            .background(Color.Black.copy(alpha = 0.42f))
            .padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PhotoButton(
            Icons.Outlined.Remove,
            stringResource(R.string.ime_gallery_zoom_out),
            enabled = scale > 1f + ZOOM_EPSILON,
        ) { onZoom(scale / ZOOM_STEP) }
        GallerySlider(
            value = ln(scale.coerceAtLeast(1f)) / ln(MAX_ZOOM),
            range = 0f..1f,
            modifier = Modifier.weight(1f).padding(horizontal = 14.dp),
            description = stringResource(R.string.ime_gallery_zoom),
            onChange = to,
            onDone = to,
        )
        PhotoButton(
            Icons.Outlined.Add,
            stringResource(R.string.ime_gallery_zoom_in),
            enabled = scale < MAX_ZOOM - ZOOM_EPSILON,
        ) { onZoom(scale * ZOOM_STEP) }
        val fit = stringResource(R.string.ime_gallery_zoom_fit)
        Text(
            stringResource(R.string.ime_camera_zoom_label, scale),
            color = OnPhoto,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .clickable(onClickLabel = fit) { onZoom(1f) }
                .padding(horizontal = 10.dp, vertical = 10.dp),
        )
    }
}

/** How much one press of plus or minus changes the zoom: six of them from the whole picture to nearly four times. */
private const val ZOOM_STEP = 1.25f

/**
 * An edited photo as it will be sent, drawn by the renderer that draws the
 * sent copy: the viewer showed the untouched original, so a crop made in
 * the editor seemed not to have taken. The last drawing stays up while the
 * next renders.
 */
@Composable
private fun EditedPhoto(item: GalleryItem, edit: PhotoEdit) {
    val context = LocalContext.current
    var rendered by remember(item.id) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(item.uri, edit) {
        rendered = withContext(Dispatchers.Default) {
            val src = MediaPrep.decode(context, item.uri, EDITED_VIEW_EDGE) ?: return@withContext null
            runCatching { PhotoEditRenderer.render(src, edit, PreviewStickers()).asImageBitmap() }.getOrNull()
        } ?: rendered
    }
    val shown = rendered
    if (shown == null) {
        // The original until the edit is drawn, and for good if it cannot be.
        AsyncImage(
            model = item.uri,
            contentDescription = null,
            imageLoader = rememberGalleryImageLoader(),
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize(),
        )
    } else {
        Image(shown, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
    }
}

/** The longest side an edited photo is drawn at in the viewer, in px. */
private const val EDITED_VIEW_EDGE = 2048

/**
 * A video page: plays while it is the page on screen, loops, and pauses the
 * moment it is swiped away. Preview only: what is sent is the file itself.
 */
@Composable
private fun VideoPage(item: GalleryItem, current: Boolean, muted: Boolean, onTap: () -> Unit) {
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var view by remember { mutableStateOf<VideoView?>(null) }
    var playing by remember { mutableStateOf(false) }
    var position by remember { mutableIntStateOf(0) }
    var length by remember { mutableIntStateOf(item.durationMs.toInt()) }
    var scrubWidth by remember { mutableFloatStateOf(1f) }
    LaunchedEffect(current, view) {
        val v = view ?: return@LaunchedEffect
        if (current) {
            v.start()
            playing = true
        } else {
            v.pause()
            playing = false
        }
    }
    LaunchedEffect(muted, player) {
        val vol = if (muted) 0f else 1f
        runCatching { player?.setVolume(vol, vol) }
    }
    LaunchedEffect(playing, view) {
        while (playing) {
            view?.let {
                position = it.currentPosition
                if (it.duration > 0) length = it.duration
            }
            delay(200)
            // A hidden keyboard draws no frames, so the clock waits here while it is away.
            withFrameNanos {}
        }
    }
    DisposableEffect(item.id) { onDispose { runCatching { view?.stopPlayback() } } }
    // An Immich video (#1205) plays from its original, fetched first; its
    // server picture stands in, with a spinner, until it is here.
    val appContext = androidx.compose.ui.platform.LocalContext.current.applicationContext
    val playUri by androidx.compose.runtime.produceState(if (item.isRemote) null else item.uri, item.id) {
        if (item.isRemote) {
            value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                com.wasimaster.wmkeyboard.ime.gallery.immich.ImmichLibrary.fetchFromServer(appContext, item)?.uri
            }
        }
    }
    val source = playUri
    if (source == null) {
        Box(Modifier.fillMaxSize().clickable(onClick = onTap), contentAlignment = Alignment.Center) {
            AsyncImage(
                model = MediaThumb.of(item, REMOTE_VIDEO_STILL_PX),
                contentDescription = null,
                imageLoader = rememberGalleryImageLoader(),
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
            // Saving data (#1374): a server video is its original, so it waits for Wi-Fi.
            if (item.isRemote && com.wasimaster.wmkeyboard.ime.gallery.immich.ImmichLibrary.lean) {
                Text(
                    stringResource(R.string.ime_gallery_notice_immich_video_waits),
                    color = OnPhoto,
                    fontSize = 13.sp,
                    modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(Color.Black.copy(alpha = 0.6f)).padding(12.dp),
                )
            } else {
                androidx.compose.material3.CircularProgressIndicator(color = OnPhoto)
            }
        }
        return
    }
    Box(Modifier.fillMaxSize()) {
        AndroidView(
            factory = { ctx ->
                VideoView(ctx).apply {
                    setVideoURI(source)
                    setOnPreparedListener { mp ->
                        mp.isLooping = true
                        player = mp
                        val vol = if (muted) 0f else 1f
                        mp.setVolume(vol, vol)
                        if (current) start()
                    }
                    view = this
                }
            },
            modifier = Modifier.align(Alignment.Center),
        )
        Box(Modifier.fillMaxSize().clickable(onClick = onTap))
        Row(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 132.dp, start = 16.dp, end = 16.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PhotoButton(
                if (playing) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                stringResource(if (playing) R.string.ime_gallery_pause else R.string.ime_gallery_play),
                size = 34.dp,
            ) {
                val v = view ?: return@PhotoButton
                if (playing) v.pause() else v.start()
                playing = !playing
            }
            Spacer(Modifier.width(8.dp))
            Text(durationText(position.toLong()), color = OnPhoto, fontSize = 11.sp)
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier
                    .weight(1f)
                    .height(24.dp)
                    .onSizeChanged { scrubWidth = it.width.toFloat().coerceAtLeast(1f) }
                    .pointerInput(length) {
                        detectHorizontalDragGestures { change, _ ->
                            change.consume()
                            val to = ((change.position.x / scrubWidth).coerceIn(0f, 1f) * length).toInt()
                            position = to
                            view?.seekTo(to)
                        }
                    },
                contentAlignment = Alignment.CenterStart,
            ) {
                Box(Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)).background(OnPhoto.copy(alpha = 0.3f)))
                val f = if (length > 0) (position.toFloat() / length).coerceIn(0f, 1f) else 0f
                Box(Modifier.fillMaxWidth(f).height(3.dp).clip(RoundedCornerShape(2.dp)).background(OnPhoto))
            }
            Spacer(Modifier.width(8.dp))
            Text(durationText(length.toLong()), color = OnPhoto, fontSize = 11.sp)
        }
    }
}

/** What is known about the picture, and what will and will not travel with it. */
@Composable
private fun InfoCard(
    item: GalleryItem,
    showPath: Boolean,
    act: (GalleryAction) -> Unit,
    modifier: Modifier,
    onDismiss: () -> Unit,
) {
    // A long path in a short keyboard is taller than the card can be. It scrolls
    // only then, so a drag down on a card that fits still puts the viewer away.
    val scroll = rememberScrollState()
    Column(
        modifier
            .padding(24.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color.Black.copy(alpha = 0.82f))
            .clickable(onClick = onDismiss)
            .verticalScroll(scroll, enabled = scroll.canScrollForward || scroll.canScrollBackward)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (item.name.isNotBlank()) Text(item.name, color = OnPhoto, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        if (item.dateMs > 0) InfoLine(R.string.ime_gallery_info_taken, takenText(item.dateMs))
        if (item.width > 0) InfoLine(R.string.ime_gallery_info_size, stringResource(R.string.ime_gallery_info_dimensions, item.shownWidth, item.shownHeight))
        if (item.size > 0) InfoLine(R.string.ime_gallery_info_bytes, sizeText(item.size))
        if (item.isVideo && item.durationMs > 0) InfoLine(R.string.ime_gallery_info_length, durationText(item.durationMs))
        if (item.bucketName.isNotBlank()) InfoLine(R.string.ime_gallery_info_album, item.bucketName)
        if (showPath) key(item.id, item.modifiedSec) { InfoPath(item, act, onDismiss) }
        Spacer(Modifier.height(4.dp))
        Text(stringResource(R.string.ime_gallery_info_privacy), color = OnPhoto.copy(alpha = 0.75f), fontSize = 11.sp)
    }
}

/**
 * [item]'s full path, once it has been looked up; nothing when it isn't known
 * (#1658). Called under a key of the item, so a swipe to the next one never
 * shows it the last one's path.
 */
@Composable
private fun InfoPath(item: GalleryItem, act: (GalleryAction) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val found by produceState<String?>(null) {
        value = withContext(Dispatchers.IO) { GalleryPath.of(context, item) }
    }
    val path = found ?: return
    FilePathLine(
        path,
        labelColor = OnPhoto.copy(alpha = 0.7f),
        color = OnPhoto,
        onTap = onDismiss,
        onCopy = { act(GalleryAction.CopyPath(path)) },
    )
}

@Composable
private fun InfoLine(label: Int, value: String) {
    Row {
        Text(stringResource(label), color = OnPhoto.copy(alpha = 0.7f), fontSize = 12.sp, modifier = Modifier.width(96.dp))
        Text(value, color = OnPhoto, fontSize = 12.sp)
    }
}

/** The size of the server picture an Immich video shows while it downloads (#1205). */
private const val REMOTE_VIDEO_STILL_PX = 1440
