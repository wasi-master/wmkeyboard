package com.wasimaster.wmkeyboard.core.stickers

import android.graphics.Bitmap
import kotlin.math.sqrt

/**
 * Background removal by colour: everything close enough to one colour goes.
 *
 * Made for the stickers the subject finder is worst at, which are also the
 * easiest ones there are: a drawing on flat white, a pack exported onto
 * black. A network guesses at what the subject is and leaves specks and
 * bitten edges; a colour key has nothing to guess, so it gives the same
 * clean result on every sticker of a pack.
 *
 * Distance is plain RGB distance as a share of the largest there is (black to
 * white), so a [Spec.tolerance] of 0.1 means "within a tenth of the way to
 * the opposite colour". Past the tolerance a thin [SOFT_BAND] fades from
 * erased to kept, which is what keeps an antialiased outline from coming out
 * jagged, or with a ring of the old background round it at full strength.
 *
 * With [Spec.edgesOnly] only background that reaches the picture's edge goes,
 * spreading inward from the border, so the white of an eye or a white shirt
 * inside a black outline stays. Off, every pixel of that colour goes, which
 * is what a background showing through between an arm and a body needs.
 *
 * Plain arrays in and out, like [CutoutMask], so none of it needs a device to
 * be tested; [mask] and [edgeColor] are the bitmap doors into it.
 */
object ColorKey {

    /** Where the threshold starts: wide enough for a JPEG's ripples on white. */
    const val DEFAULT_TOLERANCE = 0.12f

    /** Past this, a key starts eating any light or dark subject whole. */
    const val MAX_TOLERANCE = 0.6f

    /** How far past the tolerance the fade from erased to kept runs. */
    const val SOFT_BAND = 0.06f

    /** A pixel this transparent already is background, whatever its colour. */
    private const val CLEAR_ALPHA = 16

    /** Black to white, the longest distance in the RGB cube. */
    private val MAX_DISTANCE = sqrt(3f * 255f * 255f)

    /** Half of the kept range: a pixel kept less than this still lets the edge spread through it. */
    private const val SPREAD_BELOW = 128

    /**
     * Under this share of the border opaque, the picture is already cut out
     * and there is no background colour to find.
     */
    private const val MIN_OPAQUE_BORDER = 0.25f

    /** Bits kept per channel when counting the border's colours. */
    private const val BUCKET_BITS = 5

    data class Spec(
        /** The background colour, as ARGB; its alpha is ignored. */
        val color: Int,
        /** 0 to 1, as a share of the black-to-white distance. */
        val tolerance: Float = DEFAULT_TOLERANCE,
        val edgesOnly: Boolean = true,
    )

    /**
     * How much of each of [pixels] to keep, 0 (erased) to 255, row by row.
     * [out] may be [pixels] itself, which is how [mask] saves a copy.
     */
    fun alpha(
        pixels: IntArray,
        width: Int,
        height: Int,
        spec: Spec,
        out: IntArray = IntArray(pixels.size),
    ): IntArray {
        require(pixels.size == width * height) { "pixels must be width × height" }
        require(out.size == pixels.size) { "out must be as large as pixels" }
        val tolerance = spec.tolerance.coerceIn(0f, 1f)
        val r = (spec.color shr 16) and 0xFF
        val g = (spec.color shr 8) and 0xFF
        val b = spec.color and 0xFF
        // The level each pixel would get if the key reached it, before the
        // spread decides whether it does. Written into [out] first, so the
        // spread reads one array and [out] can be [pixels].
        for (i in pixels.indices) {
            val pixel = pixels[i]
            out[i] = if ((pixel ushr 24) < CLEAR_ALPHA) {
                0
            } else {
                val dr = ((pixel shr 16) and 0xFF) - r
                val dg = ((pixel shr 8) and 0xFF) - g
                val db = (pixel and 0xFF) - b
                val distance = sqrt((dr * dr + dg * dg + db * db).toFloat()) / MAX_DISTANCE
                levelFor(distance, tolerance)
            }
        }
        if (!spec.edgesOnly || pixels.isEmpty()) return out
        spreadFromEdges(out, width, height)
        return out
    }

    /**
     * The magic wand: how much of each of [pixels] to keep when the patch of
     * colour at ([x], [y]) goes, and only that patch. The colour is the one
     * under the point; the patch is every pixel within [tolerance] of it that
     * a path of such pixels joins to the point, so the same colour elsewhere
     * in the picture stays. Levels and the soft band are as in [alpha].
     * A point off the picture keeps everything.
     */
    fun floodAlpha(
        pixels: IntArray,
        width: Int,
        height: Int,
        x: Int,
        y: Int,
        tolerance: Float = DEFAULT_TOLERANCE,
    ): IntArray {
        require(pixels.size == width * height) { "pixels must be width × height" }
        val out = IntArray(pixels.size)
        if (x !in 0 until width || y !in 0 until height) {
            out.fill(255)
            return out
        }
        val seed = y * width + x
        alpha(pixels, width, height, Spec(pixels[seed], tolerance, edgesOnly = false), out)
        spreadFrom(out, width, height, intArrayOf(seed))
        return out
    }

    /** [levels] from [floodAlpha] as white pixels at the alpha to paint back, for Restore. In place. */
    fun asRestorePixels(levels: IntArray): IntArray {
        for (i in levels.indices) levels[i] = ((255 - levels[i]) shl 24) or 0xFFFFFF
        return levels
    }

    /** 0 inside the tolerance, 255 past the soft band, a straight fade between. */
    private fun levelFor(distance: Float, tolerance: Float): Int = when {
        distance <= tolerance -> 0
        distance >= tolerance + SOFT_BAND -> 255
        else -> ((distance - tolerance) / SOFT_BAND * 255f + 0.5f).toInt().coerceIn(0, 255)
    }

    /**
     * Keeps every pixel that no path of background joins to the border.
     *
     * A pixel in the soft band is reached, so an outline's antialiasing fades
     * as it should, but only one that is mostly background passes the spread
     * on: a fade that let it through would leak along a soft edge into a
     * subject of a near colour.
     */
    private fun spreadFromEdges(levels: IntArray, width: Int, height: Int) {
        val border = IntArray(2 * width + 2 * height)
        var n = 0
        for (x in 0 until width) {
            border[n++] = x
            border[n++] = (height - 1) * width + x
        }
        for (y in 0 until height) {
            border[n++] = y * width
            border[n++] = y * width + width - 1
        }
        spreadFrom(levels, width, height, border)
    }

    /** Keeps every pixel that no path of background joins to one of [seeds]; see [spreadFromEdges]. */
    private fun spreadFrom(levels: IntArray, width: Int, height: Int, seeds: IntArray) {
        val reached = BooleanArray(levels.size)
        val queue = IntArray(levels.size)
        var head = 0
        var tail = 0
        fun seed(index: Int) {
            if (!reached[index] && levels[index] < 255) {
                reached[index] = true
                queue[tail++] = index
            }
        }
        for (index in seeds) seed(index)
        while (head < tail) {
            val index = queue[head++]
            if (levels[index] >= SPREAD_BELOW) continue
            val x = index % width
            if (x > 0) seed(index - 1)
            if (x < width - 1) seed(index + 1)
            if (index >= width) seed(index - width)
            if (index + width < levels.size) seed(index + width)
        }
        for (i in levels.indices) if (!reached[i]) levels[i] = 255
    }

    /** Share of [alpha]'s pixels kept at least half. */
    fun coverage(alpha: IntArray): Float {
        if (alpha.isEmpty()) return 0f
        var kept = 0
        for (level in alpha) if (level >= SPREAD_BELOW) kept++
        return kept.toFloat() / alpha.size
    }

    /**
     * The colour most of the picture's border is, as opaque ARGB, or null
     * when the border is mostly transparent already: a sticker that has been
     * cut out has no background colour left to find.
     *
     * Counted in buckets of [BUCKET_BITS] bits a channel, so the ripples a
     * JPEG leaves in a flat colour still count as one colour; the answer is
     * the average of the pixels in the biggest bucket, not the bucket's
     * corner.
     */
    fun edgeColor(pixels: IntArray, width: Int, height: Int): Int? {
        if (width <= 0 || height <= 0 || pixels.size != width * height) return null
        val shift = 8 - BUCKET_BITS
        val buckets = 1 shl (BUCKET_BITS * 3)
        val counts = IntArray(buckets)
        val sumR = LongArray(buckets)
        val sumG = LongArray(buckets)
        val sumB = LongArray(buckets)
        var border = 0
        var opaque = 0
        fun count(pixel: Int) {
            border++
            if ((pixel ushr 24) < CLEAR_ALPHA) return
            opaque++
            val r = (pixel shr 16) and 0xFF
            val g = (pixel shr 8) and 0xFF
            val b = pixel and 0xFF
            val bucket = ((r shr shift) shl (BUCKET_BITS * 2)) or ((g shr shift) shl BUCKET_BITS) or (b shr shift)
            counts[bucket]++
            sumR[bucket] += r.toLong()
            sumG[bucket] += g.toLong()
            sumB[bucket] += b.toLong()
        }
        for (x in 0 until width) {
            count(pixels[x])
            if (height > 1) count(pixels[(height - 1) * width + x])
        }
        for (y in 1 until height - 1) {
            count(pixels[y * width])
            if (width > 1) count(pixels[y * width + width - 1])
        }
        if (opaque == 0 || opaque < border * MIN_OPAQUE_BORDER) return null
        var best = 0
        for (bucket in 1 until buckets) if (counts[bucket] > counts[best]) best = bucket
        val n = counts[best]
        return (0xFF shl 24) or
            ((sumR[best] / n).toInt() shl 16) or
            ((sumG[best] / n).toInt() shl 8) or
            (sumB[best] / n).toInt()
    }

    /** [alpha] levels as white pixels of that alpha, the form a mask is drawn from. In place. */
    fun asMaskPixels(alpha: IntArray): IntArray {
        for (i in alpha.indices) alpha[i] = (alpha[i] shl 24) or 0xFFFFFF
        return alpha
    }

    /** Every pixel of [image], row by row. */
    fun pixelsOf(image: Bitmap): IntArray {
        val pixels = IntArray(image.width * image.height)
        image.getPixels(pixels, 0, image.width, 0, 0, image.width, image.height)
        return pixels
    }

    /** [ColorKey.edgeColor] of a bitmap. */
    fun edgeColor(image: Bitmap): Int? = edgeColor(pixelsOf(image), image.width, image.height)

    /**
     * The key of [image] as a mask the size of it: white, at the alpha to
     * keep each pixel at. The caller owns it.
     */
    fun mask(image: Bitmap, spec: Spec): Bitmap {
        val pixels = pixelsOf(image)
        asMaskPixels(alpha(pixels, image.width, image.height, spec, out = pixels))
        return Bitmap.createBitmap(pixels, image.width, image.height, Bitmap.Config.ARGB_8888)
    }
}
