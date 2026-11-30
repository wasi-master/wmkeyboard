package com.wasimaster.wmkeyboard.core.media.gallery

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Rect
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import java.io.ByteArrayInputStream
import java.io.Closeable
import java.io.InputStream
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor

/** A part of a picture, in its own pixels; [right] and [bottom] are just past it. */
data class PicturePart(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width: Int get() = right - left
    val height: Int get() = bottom - top

    operator fun contains(other: PicturePart): Boolean =
        left <= other.left && top <= other.top && right >= other.right && bottom >= other.bottom
}

/** The [part] of a zoomed picture that is on screen, and the power of two it is decoded down by. */
data class PictureView(val part: PicturePart, val sample: Int) {

    /** Whether this, once decoded, already shows [other] as sharply. */
    fun covers(other: PictureView): Boolean = other.part in part && sample <= other.sample
}

/** The sums behind [PictureReader], apart from Android so they can be tested. */
object PictureZoom {

    /**
     * The most pixels decoded at once, 32 MB of them. A screenful is 2 to 5
     * million; the slack is for a sample that lands just short of the next
     * power of two.
     */
    const val MAX_PIXELS = 8_000_000L

    /** How much sharper than the picture already drawn a decode has to be. */
    private const val WORTH_IT = 1.05

    /** How far apart two shapes may be and still be the same picture, rounded. */
    private const val SHAPE_SLACK = 0.05

    /**
     * What to decode of a [width] by [height] picture that is fitted in the
     * middle of a [viewWidth] by [viewHeight] view, drawn [scale] times as
     * big about the view's centre and moved by [panX], [panY]. Null when
     * none of it is on screen, or when the picture already drawn,
     * [shownWidth] across, is as sharp as a decode would be.
     */
    fun visible(
        width: Int,
        height: Int,
        viewWidth: Int,
        viewHeight: Int,
        scale: Float,
        panX: Float,
        panY: Float,
        shownWidth: Int,
    ): PictureView? {
        if (minOf(width, height, viewWidth, viewHeight) <= 0 || scale <= 0f) return null
        val perPixel = minOf(viewWidth.toDouble() / width, viewHeight.toDouble() / height) * scale
        // The centres line up at rest, so each edge of the view is measured from there.
        fun start(size: Int, view: Int, pan: Float) = floor(size / 2.0 + (-view / 2.0 - pan) / perPixel).toInt().coerceIn(0, size)
        fun end(size: Int, view: Int, pan: Float) = ceil(size / 2.0 + (view / 2.0 - pan) / perPixel).toInt().coerceIn(0, size)
        val part = PicturePart(
            left = start(width, viewWidth, panX),
            top = start(height, viewHeight, panY),
            right = end(width, viewWidth, panX),
            bottom = end(height, viewHeight, panY),
        )
        if (part.width <= 0 || part.height <= 0) return null
        var sample = 1
        while (sample * 2 <= 1 / perPixel) sample *= 2
        while ((part.width.toLong() / sample) * (part.height / sample) > MAX_PIXELS) sample *= 2
        return PictureView(part, sample).takeIf { width > shownWidth.toDouble() * sample * WORTH_IT }
    }

    /**
     * Where [part] of an upright [width] by [height] picture is in the
     * file's own pixels, which [turn] makes upright.
     */
    fun inFile(part: PicturePart, width: Int, height: Int, turn: MediaPrep.Orientation): PicturePart {
        val unturned = when (turn.degrees) {
            QUARTER -> PicturePart(part.top, width - part.right, part.bottom, width - part.left)
            HALF -> PicturePart(width - part.right, height - part.bottom, width - part.left, height - part.top)
            THREE_QUARTERS -> PicturePart(height - part.bottom, part.left, height - part.top, part.right)
            else -> part
        }
        if (!turn.mirror) return unturned
        val fileWidth = if (turn.degrees % HALF == 0) width else height
        return unturned.copy(left = fileWidth - unturned.right, right = fileWidth - unturned.left)
    }

    /** Whether the two sizes are the same shape, give or take the rounding of a smaller copy. */
    fun sameShape(width: Int, height: Int, otherWidth: Int, otherHeight: Int): Boolean {
        if (minOf(width, height, otherWidth, otherHeight) <= 0) return false
        val ratio = (width.toDouble() * otherHeight) / (height.toDouble() * otherWidth)
        return abs(ratio - 1) <= SHAPE_SLACK
    }

    private const val QUARTER = 90
    private const val HALF = 180
    private const val THREE_QUARTERS = 270
}

/**
 * Decodes parts of one picture at full detail, for a viewer that is zoomed
 * into it (#1644). A viewer decodes a picture to the size it is shown at, and
 * zooming only makes those pixels bigger; the whole picture at full size
 * would be 48 MB for 12 megapixels and 800 MB for 200, so only what is on
 * screen is read.
 *
 * Every function blocks and belongs on a background thread, one at a time.
 */
class PictureReader private constructor(
    private val decoder: BitmapRegionDecoder,
    private val turn: MediaPrep.Orientation,
) : Closeable {

    private val sideways = turn.degrees % 180 != 0

    /** The picture's size as it is seen, turned upright. */
    val width: Int = if (sideways) decoder.height else decoder.width
    val height: Int = if (sideways) decoder.width else decoder.height

    /** [view] of the picture, upright, or null when it cannot be decoded. */
    fun read(view: PictureView): Bitmap? = runCatching {
        val at = PictureZoom.inFile(view.part, width, height, turn)
        val options = BitmapFactory.Options().apply { inSampleSize = view.sample }
        decoder.decodeRegion(Rect(at.left, at.top, at.right, at.bottom), options)?.let { MediaPrep.upright(it, turn) }
    }.getOrNull()

    override fun close() = decoder.recycle()

    companion object {

        private const val JPEG = "image/jpeg"

        /**
         * A reader for the picture at [uri], or in [bytes] when given. Null
         * for a format Android reads only whole (a GIF, say), and for a
         * turned picture that is not a JPEG: which turns Android itself
         * makes there depends on its version, so the part could come out
         * the wrong way round.
         */
        fun open(context: Context, uri: Uri, bytes: ByteArray? = null): PictureReader? = runCatching {
            fun stream(): InputStream? = bytes?.let { ByteArrayInputStream(it) } ?: context.contentResolver.openInputStream(uri)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            stream()?.use { BitmapFactory.decodeStream(it, null, bounds) }
            val turn = stream()?.use {
                MediaPrep.rotationOf(ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL))
            } ?: return@runCatching null
            if (turn != MediaPrep.Orientation() && bounds.outMimeType != JPEG) return@runCatching null
            (if (bytes != null) ofBytes(bytes) else ofFile(context, uri))?.let { PictureReader(it, turn) }
        }.getOrNull()

        // The call without `isShareable` is Android 12's; the flag has done nothing for longer than that.
        @Suppress("DEPRECATION")
        private fun ofBytes(bytes: ByteArray): BitmapRegionDecoder? = BitmapRegionDecoder.newInstance(bytes, 0, bytes.size, false)

        /** Through a file descriptor, which is read as it is needed; a stream would be copied into memory whole. */
        @Suppress("DEPRECATION")
        private fun ofFile(context: Context, uri: Uri): BitmapRegionDecoder? =
            runCatching {
                context.contentResolver.openFileDescriptor(uri, "r")?.use { BitmapRegionDecoder.newInstance(it.fileDescriptor, false) }
            }.getOrNull()
                ?: context.contentResolver.openInputStream(uri)?.use { BitmapRegionDecoder.newInstance(it, false) }
    }
}
