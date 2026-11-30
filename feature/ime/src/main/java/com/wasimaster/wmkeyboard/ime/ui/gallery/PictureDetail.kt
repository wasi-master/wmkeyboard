package com.wasimaster.wmkeyboard.ime.ui.gallery

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import coil3.BitmapImage
import coil3.compose.AsyncImagePainter
import com.wasimaster.wmkeyboard.core.media.gallery.GalleryItem
import com.wasimaster.wmkeyboard.core.media.gallery.MediaPrep
import com.wasimaster.wmkeyboard.core.media.gallery.PicturePart
import com.wasimaster.wmkeyboard.core.media.gallery.PictureReader
import com.wasimaster.wmkeyboard.core.media.gallery.PictureView
import com.wasimaster.wmkeyboard.core.media.gallery.PictureZoom
import com.wasimaster.wmkeyboard.ime.gallery.immich.ImmichLibrary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext

/**
 * The size of the picture Coil decoded, for [PictureDetail]; null for one
 * that moves, where a still part drawn over it would stop it.
 */
fun stillSize(state: AsyncImagePainter.State.Success): IntSize? =
    (state.result.image as? BitmapImage)?.let { IntSize(it.width, it.height) }

/** Part of a [width] by [height] picture, decoded. */
private class Sharp(val image: ImageBitmap, val part: PicturePart, val width: Int, val height: Int)

/** Where a viewer is looking. */
private data class Look(val view: IntSize, val scale: Float, val pan: Offset)

/**
 * The part of a zoomed picture that is on screen, at full detail (#1644).
 *
 * Goes over the `AsyncImage` showing [uri], filling the same space under the
 * same zoom, and only while zoomed in. That picture was decoded to the size
 * it has at rest, [shown], so it goes soft as it grows; once the fingers stop,
 * the part in view is decoded from the file and drawn over it. [scale] and
 * [pan] are read as they change. [version] tells a rewritten file from the
 * one before it.
 */
@Composable
fun PictureDetail(uri: Uri, shown: IntSize, scale: () -> Float, pan: () -> Offset, modifier: Modifier = Modifier, version: Long = 0) {
    val context = LocalContext.current.applicationContext
    val currentScale by rememberUpdatedState(scale)
    val currentPan by rememberUpdatedState(pan)
    var view by remember { mutableStateOf(IntSize.Zero) }
    var sharp by remember(uri, version) { mutableStateOf<Sharp?>(null) }
    LaunchedEffect(uri, version, shown) {
        withContext(Dispatchers.IO) {
            follow(context, uri, shown, look = { Look(view, currentScale(), currentPan()) }, show = { sharp = it })
        }
    }
    Canvas(modifier.fillMaxSize().onSizeChanged { view = it }) {
        val s = sharp ?: return@Canvas
        val fit = minOf(size.width / s.width, size.height / s.height)
        withTransform({
            // Not drawImage's whole-pixel rectangle: the zoom would turn its rounding into a visible jump.
            translate(
                left = (size.width - s.width * fit) / 2 + s.part.left * fit,
                top = (size.height - s.height * fit) / 2 + s.part.top * fit,
            )
            scale(s.part.width * fit / s.image.width, s.part.height * fit / s.image.height, pivot = Offset.Zero)
        }) {
            drawImage(s.image)
        }
    }
}

/** Shows what [look] is on at full detail each time it settles, until cancelled. */
private suspend fun follow(context: Context, uri: Uri, shown: IntSize, look: () -> Look, show: (Sharp?) -> Unit) {
    // A server picture (#1205) has only its preview here: as sharp as it gets without fetching the original.
    val remote = uri.scheme == GalleryItem.REMOTE_SCHEME
    val bytes = if (remote) runCatching { ImmichLibrary.picture(uri, preview = true) }.getOrNull() ?: return else null
    val reader = PictureReader.open(context, uri, bytes)
    if (reader == null || !PictureZoom.sameShape(reader.width, reader.height, shown.width, shown.height)) {
        reader?.close()
        if (!remote) whole(context, uri, shown, show)
        return
    }
    reader.use {
        var drawn: PictureView? = null
        snapshotFlow(look).collectLatest { at ->
            delay(SETTLE_MS)
            val next = PictureZoom.visible(
                width = reader.width,
                height = reader.height,
                viewWidth = at.view.width,
                viewHeight = at.view.height,
                scale = at.scale,
                panX = at.pan.x,
                panY = at.pan.y,
                shownWidth = shown.width,
            )
            if (next == null) {
                drawn = null
                show(null)
                return@collectLatest
            }
            if (drawn?.covers(next) == true) return@collectLatest
            val bitmap = reader.read(next) ?: return@collectLatest
            currentCoroutineContext().ensureActive()
            drawn = next
            show(Sharp(bitmap.asImageBitmap(), next.part, reader.width, reader.height))
        }
    }
}

/** A picture Android cannot read in parts: all of it, as large as the memory for it allows. */
private suspend fun whole(context: Context, uri: Uri, shown: IntSize, show: (Sharp?) -> Unit) {
    delay(SETTLE_MS)
    val bitmap = MediaPrep.decode(context, uri, WHOLE_EDGE) ?: return
    currentCoroutineContext().ensureActive()
    if (bitmap.width <= shown.width || !PictureZoom.sameShape(bitmap.width, bitmap.height, shown.width, shown.height)) return
    show(Sharp(bitmap.asImageBitmap(), PicturePart(0, 0, bitmap.width, bitmap.height), bitmap.width, bitmap.height))
}

/** How long the zoom and the pan have to be still before anything is decoded. */
private const val SETTLE_MS = 120L

/** The longest side of a picture decoded whole: 36 MB when it is square. */
private const val WHOLE_EDGE = 3072
