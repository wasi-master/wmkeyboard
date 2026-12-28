package com.wasimaster.wmkeyboard.core.theme

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.os.Build
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Decoded background images, shared by the keyboard and the settings preview.
 *
 * Both used to decode the file at full size, with no sampling and no cache. A
 * photo straight off a phone camera or a photo service is commonly 6000x4000,
 * which is about 96 MB of ARGB_8888 — inside an input method, which the system
 * is already quick to kill, and repeated for every theme in the settings list.
 *
 * Sizes are bucketed rather than exact so a font-scale nudge, a one-dp width
 * change or a floating-keyboard resize drag does not invalidate everything.
 */
object BackgroundBitmapCache {

    /**
     * [stamp] is the file's modified time, so a rewritten image at the same
     * path is never served from an entry made before it was rewritten — which
     * is what happens every time the user crops.
     */
    data class Key(
        val path: String,
        val stamp: Long,
        val blurStep: Int,
        val targetW: Int,
        val targetH: Int,
        /**
         * A glass backdrop (see [loadFrosted]) rather than a board image: the
         * blur is baked into the pixels on every API level, with the
         * saturation and brightness steps beside it. Separate entries from the
         * sharp decode, which the board keeps drawing.
         */
        val frost: Boolean = false,
        val saturationStep: Int = 0,
        val brightnessStep: Int = 0,
        /** The theme's image brightness, in hundredths; see [ThemeSpec.backgroundImageBrightness]. */
        val imageBrightnessStep: Int = 100,
        /** How many times smaller than usual a picture that is only drawn blurred is kept; see [shrinkFor]. */
        val shrink: Int = 1,
    )

    private const val BUCKET_PX = 128
    private const val MIN_BUDGET_BYTES = 4 * 1024 * 1024
    private const val MAX_BUDGET_BYTES = 24 * 1024 * 1024

    private val cache: LruCache<Key, Bitmap> = run {
        // Half on a low-memory phone or television (see DeviceMemory).
        val budget = com.wasimaster.wmkeyboard.core.perf.DeviceMemory
            .cacheBudget(16, MIN_BUDGET_BYTES.toLong(), MAX_BUDGET_BYTES.toLong())
        object : LruCache<Key, Bitmap>(budget) {
            override fun sizeOf(key: Key, value: Bitmap): Int = value.byteCount

            // Deliberately no recycle() here. An evicted bitmap may still be
            // held by a live ImageBitmap in composition, or by the outgoing
            // half of a theme crossfade, and drawing a recycled bitmap is a
            // hard crash rather than a blank frame. Letting the collector take
            // it is correct; this override exists to say so, because removing
            // it is exactly the "cleanup" somebody will try.
        }
    }

    /** Rounds a pixel size up to the nearest bucket. */
    fun bucket(px: Int): Int = max(BUCKET_PX, ((px + BUCKET_PX - 1) / BUCKET_PX) * BUCKET_PX)

    /**
     * The image at [path], sampled down to cover [targetW] x [targetH] and
     * blurred by [blur] on the editor's 0..25 scale. Null when the file is
     * missing or cannot be read, which is what a theme whose image was deleted
     * behind its back looks like.
     */
    suspend fun load(path: String, blur: Float, targetW: Int, targetH: Int): Bitmap? {
        val stamp = File(path).lastModified().takeIf { it != 0L } ?: return null
        // Quantised, so dragging the blur slider reuses a decode instead of
        // starting a new one on every frame.
        val step = blur.roundToInt()
        // From API 31 the draw blurs, and only the size kept follows the slider.
        val drawBlurs = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        val key = Key(
            path = path,
            stamp = stamp,
            blurStep = if (drawBlurs) 0 else step,
            targetW = bucket(targetW),
            targetH = bucket(targetH),
            shrink = if (drawBlurs) shrinkFor(step) else 1,
        )
        cache.get(key)?.let { return it }
        val decoded = withContext(Dispatchers.IO) {
            runCatching { decode(path, key) }.getOrNull()
        } ?: return null
        cache.put(key, decoded)
        return decoded
    }

    /**
     * The backdrop the glass surfaces sample: the image at [path], sampled to
     * cover [targetW] x [targetH] like [load], then put through [FrostBake]
     * with [blur], [saturation] and [brightness], darkened to the theme's
     * [imageBrightness]. Baked on every API level —
     * the surfaces need the blurred pixels, not a draw-time effect — and
     * cached under its own key, so the sharp board and its glass backdrop are
     * two entries that never evict each other by accident.
     */
    suspend fun loadFrosted(
        path: String,
        blur: Float,
        saturation: Float,
        brightness: Float,
        targetW: Int,
        targetH: Int,
        imageBrightness: Float = 1f,
    ): Bitmap? {
        val stamp = File(path).lastModified().takeIf { it != 0L } ?: return null
        val key = frostedKey(path, stamp, blur, saturation, brightness, targetW, targetH)
            .copy(imageBrightnessStep = (imageBrightness.coerceIn(IMAGE_BRIGHTNESS_MIN, 1f) * 100).roundToInt())
        return loadBaked(key) {
            decodeSharp(path, key)?.let { sharp ->
                val baked = FrostBake.bake(
                    sharp,
                    blur = key.blurStep.toFloat(),
                    saturation = key.saturationStep / SATURATION_STEPS,
                    brightness = key.brightnessStep / BRIGHTNESS_STEPS,
                    scale = key.imageBrightnessStep / 100f,
                )
                // Nobody else has this decode, and the bake is always a bitmap of its own.
                sharp.recycle()
                // Unblurred (the picture-on-keys look) it is as big as the
                // decode, and the keys only draw it; see [decodeSharp].
                val whole = key.blurStep == 0 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                if (whole) baked.inGraphicsMemory() else baked
            }
        }
    }

    /** The cache key of a glass bake, with its sliders quantised the way [loadFrosted] reads them back. */
    fun frostedKey(
        path: String,
        stamp: Long,
        blur: Float,
        saturation: Float,
        brightness: Float,
        targetW: Int,
        targetH: Int,
    ): Key = Key(
        path = path,
        stamp = stamp,
        blurStep = blur.roundToInt(),
        targetW = bucket(targetW),
        targetH = bucket(targetH),
        frost = true,
        saturationStep = (saturation * SATURATION_STEPS).roundToInt(),
        brightnessStep = (brightness * BRIGHTNESS_STEPS).roundToInt(),
    )

    /**
     * The bitmap under [key], or [produce]'s result put there: the one entry
     * point for a backdrop that is not a file on disk (the wallpaper bake).
     * [produce] runs on the IO dispatcher; a failure is a null, never a throw.
     */
    suspend fun loadBaked(key: Key, produce: suspend () -> Bitmap?): Bitmap? {
        cache.get(key)?.let { return it }
        val baked = withContext(Dispatchers.IO) { runCatching { produce() }.getOrNull() } ?: return null
        cache.put(key, baked)
        return baked
    }

    /** Slider quantisation for the glass bake's cache key; finer is only more decodes. */
    const val SATURATION_STEPS = 20f
    const val BRIGHTNESS_STEPS = 100f

    /** Drops entries for one path, for when its file is replaced or deleted. */
    fun invalidate(path: String) {
        cache.snapshot().keys.filter { it.path == path }.forEach { cache.remove(it) }
    }

    /** Frees memory under pressure. Called from the keyboard's trim callbacks. */
    fun trim(level: Int) {
        if (level >= TRIM_LEVEL_EVICT_ALL) evictAll() else cache.trimToSize(cache.size() / 2)
    }

    fun evictAll() = cache.evictAll()

    private fun decode(path: String, key: Key): Bitmap? {
        // Below API 31 the blur is baked in, so it belongs to the cache key.
        // From 31 the draw applies it on the GPU, and the sharp bitmap is
        // cached in at most three sizes for all the radii (see [shrinkFor]).
        // Nothing reads its pixels on the CPU after that, so it ends up where
        // the GPU draws it from.
        return if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            decodeSharp(path, key)?.blurredBy(key.blurStep.toFloat())
        } else if (key.shrink == 1) {
            decodeSharp(path, key, hardware = true)
        } else {
            decodeSharp(path, key)?.shrunkFor(key)?.inGraphicsMemory()
        }
    }

    /**
     * How many times smaller a picture drawn under a blur of [blurStep] is
     * kept. The blur (a sigma of about 5 px at step 4 and 10 px at step 8)
     * takes out far more than halving the picture once or twice does, so the
     * board looks the same from a quarter or a sixteenth of the pixels. The
     * weakest steps leave enough detail to show the difference.
     */
    fun shrinkFor(blurStep: Int): Int = when {
        blurStep >= 8 -> 4
        blurStep >= 4 -> 2
        else -> 1
    }

    /**
     * How often a [width] x [height] decode is halved to be [shrink] times
     * smaller. Less often for a photo that did not cover the target to begin
     * with, so that no picture is magnified more than [shrink] times.
     */
    fun halvingsFor(width: Int, height: Int, targetW: Int, targetH: Int, shrink: Int): Int {
        var halvings = 0
        var by = 2
        while (by <= shrink && width / by >= targetW / shrink && height / by >= targetH / shrink) {
            halvings++
            by *= 2
        }
        return halvings
    }

    /** This fresh decode made smaller for [key], itself let go. By halves, so that filtering averages every pixel. */
    private fun Bitmap.shrunkFor(key: Key): Bitmap {
        var small = this
        repeat(halvingsFor(width, height, key.targetW, key.targetH, key.shrink)) {
            val half = Bitmap.createScaledBitmap(small, small.width / 2, small.height / 2, true)
            small.recycle()
            small = half
        }
        return small
    }

    /**
     * The image at [path], sampled to the key's target and nothing else done to it.
     *
     * [hardware] lets the decoder put the pixels straight into graphics memory
     * (`ALLOCATOR_DEFAULT`, a HARDWARE bitmap wherever the format allows it),
     * for a bitmap that is only ever drawn. A software bitmap is held twice
     * while the keyboard shows it: once in the heap, where this cache keeps it,
     * and once as the texture the renderer uploads it to. A phone photo is
     * commonly 1500 to 2000 pixels a side at the board's size, 7 to 13 MB a
     * copy. Nothing that takes [hardware] may read the pixels back or draw
     * them on a software canvas: [FrostBake], [blurredBy] and [shrunkFor] do,
     * so they are given software decodes. An unblurred glass bake and a shrunk
     * picture move to graphics memory once they are finished.
     *
     * The decoder only halves; the rest of the way to [decodeSizeFor] is a
     * filtered step of its own. Asked for a third of a JPEG, or for any
     * fraction of a PNG, the decoder skips pixels to get there, which shows as
     * jagged detail.
     */
    private fun decodeSharp(path: String, key: Key, hardware: Boolean = false): Bitmap? {
        // A blur baked on the CPU counts in the pixels of what it is given, so
        // its source keeps the size it always had or the blur would look
        // stronger. What it hands the glass is a quarter of that size anyway.
        val fit = hardware || key.blurStep == 0
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            // ImageDecoder samples in one pass and applies the EXIF rotation,
            // which BitmapFactory.decodeFile does not — so a portrait photo
            // from some phones used to draw on its side.
            var fitted: DecodeSize? = null
            val decoded = ImageDecoder.decodeBitmap(ImageDecoder.createSource(File(path))) { decoder, info, _ ->
                // Already the turned size for a photo with a rotation in it.
                val width = info.size.width
                val height = info.size.height
                val sample = sampleSizeFor(width, height, key.targetW, key.targetH)
                val sampled = DecodeSize(max(1, width / sample), max(1, height / sample))
                val size = decodeSizeFor(width, height, key.targetW, key.targetH, fit)
                fitted = size.takeIf { it != sampled }
                decoder.setTargetSize(sampled.width, sampled.height)
                // A picture still to be scaled is read by the CPU first.
                decoder.allocator = if (hardware && size == sampled) ImageDecoder.ALLOCATOR_DEFAULT else ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.isMutableRequired = false
            }
            fitted?.let { decoded.fittedTo(it, hardware) } ?: decoded
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            val options = BitmapFactory.Options().apply {
                inSampleSize = sampleSizeFor(bounds.outWidth, bounds.outHeight, key.targetW, key.targetH)
            }
            val sampled = BitmapFactory.decodeFile(path, options) ?: return null
            // There is no sized decode here, only a second copy, so it has to be worth one.
            val size = decodeSizeFor(sampled.width, sampled.height, key.targetW, key.targetH, fit)
            if (sampled.width < size.width * LEGACY_SCALE_MARGIN) sampled else sampled.fittedTo(size, hardware = false)
        }
    }

    /** This fresh decode at [size], itself let go; in graphics memory when [hardware]. */
    private fun Bitmap.fittedTo(size: DecodeSize, hardware: Boolean): Bitmap {
        val scaled = Bitmap.createScaledBitmap(this, size.width, size.height, true)
        if (scaled !== this) recycle()
        return if (hardware) scaled.inGraphicsMemory() else scaled
    }

    /** This bitmap where the GPU draws it from, itself let go; unchanged where it cannot be moved there. */
    private fun Bitmap.inGraphicsMemory(): Bitmap {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return this
        val drawn = copy(Bitmap.Config.HARDWARE, false) ?: return this
        recycle()
        return drawn
    }

    /** A decoded picture's size in pixels. */
    data class DecodeSize(val width: Int, val height: Int)

    /**
     * The size to keep a [width] x [height] picture at for a target: with
     * [fit], the smallest one of the picture's own shape that still covers the
     * target on both axes, never larger than the picture. [sampleSizeFor] only
     * halves, so a 4032x3024 photo missing the target by a few rows stayed at
     * all its 48.8 MB, where 2048x1536 draws the same.
     *
     * Plain halving is kept without [fit], for a small target (a key's texture
     * or a decal, where there is nothing to save and pixel art would smear),
     * and where fitting saves too little to filter the picture once more.
     */
    fun decodeSizeFor(width: Int, height: Int, targetW: Int, targetH: Int, fit: Boolean = true): DecodeSize {
        val sample = sampleSizeFor(width, height, targetW, targetH)
        val sampled = DecodeSize(max(1, width / sample), max(1, height / sample))
        if (!fit || min(targetW, targetH) < FIT_MIN_TARGET_PX) return sampled
        if (width <= targetW || height <= targetH) return sampled
        val w = width.toLong()
        val h = height.toLong()
        // Whole numbers: the side that decides is the target exactly, the other is rounded up.
        val fitted = if (targetW * h >= targetH * w) {
            DecodeSize(targetW, ((h * targetW + w - 1) / w).toInt())
        } else {
            DecodeSize(((w * targetH + h - 1) / h).toInt(), targetH)
        }
        val saves = fitted.width.toLong() * fitted.height < sampled.width.toLong() * sampled.height * FIT_WORTH_SHARE
        return if (saves) fitted else sampled
    }

    /** The shorter side a target needs before a picture is fitted to it: a board, not a key. */
    private const val FIT_MIN_TARGET_PX = 512

    /** The share of the halved picture's pixels a fitted one has to stay under. */
    private const val FIT_WORTH_SHARE = 0.9

    /** How much wider than needed a decode has to be, below API 28, to be scaled afterwards. */
    private const val LEGACY_SCALE_MARGIN = 1.3f

    /**
     * The largest power-of-two sample that still leaves the image covering the
     * target on both axes. Never smaller than the target: the background is
     * drawn with [ContentScale.Crop], and upscaling a sub-target bitmap is
     * visibly soft.
     */
    fun sampleSizeFor(width: Int, height: Int, targetW: Int, targetH: Int): Int {
        if (width <= 0 || height <= 0 || targetW <= 0 || targetH <= 0) return 1
        var sample = 1
        while (width / (sample * 2) >= targetW && height / (sample * 2) >= targetH) {
            sample *= 2
        }
        return sample
    }

    /** `TRIM_MEMORY_RUNNING_LOW`; anything at or above this empties the cache. */
    private const val TRIM_LEVEL_EVICT_ALL = 10
}

/**
 * Draws a theme's background image, sampled to the size it is being shown at.
 *
 * The one implementation behind both the keyboard's board and the settings
 * app's theme preview, which used to carry their own copies of this and drift.
 */
@Composable
fun BoxScope.ThemeBackgroundImage(
    path: String?,
    blur: Float,
    opacity: Float,
    targetW: Int,
    targetH: Int,
    brightness: Float = 1f,
) {
    val resolved = path?.takeIf { it.isNotBlank() } ?: return
    val blurStep = blur.roundToInt()
    val bitmap by produceState<ImageBitmap?>(
        initialValue = null,
        resolved,
        blurStep,
        targetW,
        targetH,
    ) {
        value = BackgroundBitmapCache
            .load(resolved, blurStep.toFloat(), targetW, targetH)
            ?.asImageBitmap()
    }
    val image = bitmap ?: return
    Image(
        bitmap = image,
        contentDescription = null,
        // The opacity is the paint's, not a layer's: a graphics layer below
        // full alpha is promoted by the renderer to an offscreen texture of
        // its own size, kept for as long as it is drawn. Here that was the
        // whole board, 1080x900 or more, 3.9 MB of GPU memory under every
        // picture set below full opacity (and one per theme card in the
        // gallery). One picture drawn once looks the same either way.
        modifier = Modifier
            .matchParentSize()
            .then(
                // From API 31 the blur is a draw-time GPU effect, so the cache
                // holds at most three sizes of the sharp picture however many
                // radii are in play, and the editor's blur slider decodes only
                // where [BackgroundBitmapCache.shrinkFor] changes as it is dragged.
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && blurStep > 0) {
                    val radiusPx = blurStep * BLUR_RADIUS_PX_PER_STEP
                    // Clipped outside the layer: the effect paints its radius
                    // past the picture's own edges, and the board's top edge has
                    // the app right above it. Unclipped, a heavy blur covered a
                    // strip of the app and looked like a taller keyboard (#1881).
                    Modifier
                        .clipToBounds()
                        .graphicsLayer { renderEffect = BlurEffect(radiusPx, radiusPx) }
                } else {
                    Modifier
                }
            ),
        contentScale = ContentScale.Crop,
        alpha = opacity,
        colorFilter = imageBrightnessFilter(brightness),
    )
}

/** The darkest a theme's background image may be drawn; see [ThemeSpec.backgroundImageBrightness]. */
const val IMAGE_BRIGHTNESS_MIN = 0.2f

/**
 * The filter that draws a picture at [brightness] (#1222): every colour
 * channel scaled, alpha left alone, so the picture darkens without anything
 * behind it showing through. Null at full brightness, which draws nothing
 * extra.
 */
fun imageBrightnessFilter(brightness: Float): ColorFilter? {
    val b = brightness.coerceIn(IMAGE_BRIGHTNESS_MIN, 1f)
    if (b >= 0.995f) return null
    return ColorFilter.colorMatrix(ColorMatrix().apply { setToScale(b, b, b, 1f) })
}

/**
 * Maps the editor's 0..25 blur scale onto a pixel radius for [BlurEffect].
 *
 * Approximate rather than exact: below API 31 the same scale drives
 * [blurredBy], which blurs by downscaling and upscaling again, and the two
 * cannot be made to match pixel for pixel. Worth a look on both sides of that
 * version boundary before changing it.
 */
private const val BLUR_RADIUS_PX_PER_STEP = 2f
