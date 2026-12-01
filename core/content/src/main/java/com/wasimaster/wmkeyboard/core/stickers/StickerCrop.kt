package com.wasimaster.wmkeyboard.core.stickers

import com.wasimaster.wmkeyboard.core.media.gallery.edit.CropAspect
import com.wasimaster.wmkeyboard.core.media.gallery.edit.CropHandle
import com.wasimaster.wmkeyboard.core.media.gallery.edit.CropMath
import com.wasimaster.wmkeyboard.core.media.gallery.edit.CropRect
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The sticker editor's crop frame while it is held to a shape (#1657).
 *
 * The geometry is the gallery editor's, [CropMath]. What is here is what a
 * sticker adds to it: a smallest size in pixels, a frame that already has the
 * shape left where it is, and whole pixels that come out exactly the shape.
 *
 * Frames are fractions of the picture, which is `width` by `height` pixels.
 */
object StickerCrop {

    /** The smallest crop, in source pixels: a few pixels is not a sticker. */
    const val MIN_SIDE_PX = 32f

    /** How far from a shape, in pixels, a frame rounded to whole ones can be. */
    private const val ROUNDING_PX = 1f

    /** A crop in whole pixels of the picture. */
    data class Pixels(val left: Int, val top: Int, val width: Int, val height: Int)

    /**
     * [frame] once [shape] is picked for it. A frame that already has the
     * shape, give or take the pixel a kept crop was rounded by, stays where it
     * is. Any other becomes the largest frame of that shape, centred on it as
     * nearly as the picture's edges allow, as in the gallery's editor.
     */
    fun shaped(frame: CropRect, shape: CropAspect, width: Int, height: Int): CropRect {
        val picture = CropMath.turnedRatio(width, height, 0)
        val ratio = shape.ratio(picture) ?: return frame
        val across = frame.width * width
        val down = frame.height * height
        val hasShape = abs(across - down * ratio) <= ROUNDING_PX || abs(down - across / ratio) <= ROUNDING_PX
        if (!hasShape) return CropMath.fit(ratio, picture, frame)
        val fr = ratio / picture
        val w = min(frame.width, frame.height * fr)
        val h = min(frame.height, w / fr)
        val left = frame.left + (frame.width - w) / 2f
        val top = frame.top + (frame.height - h) / 2f
        return CropRect(left, top, left + w, top + h)
    }

    /** [frame] after a drag of ([dx], [dy]), fractions too, on [handle], still of [shape]. */
    fun dragged(
        frame: CropRect,
        handle: CropHandle,
        dx: Float,
        dy: Float,
        shape: CropAspect,
        width: Int,
        height: Int,
    ): CropRect {
        val picture = CropMath.turnedRatio(width, height, 0)
        val smallest = min(MIN_SIDE_PX, min(width, height).toFloat())
        return CropMath.drag(
            frame, handle, dx, dy, shape.ratio(picture), picture,
            minWidth = smallest / width,
            minHeight = smallest / height,
        )
    }

    /**
     * [frame] in whole pixels, at least one each way and inside the picture.
     *
     * Rounding each edge by itself can make a square 500 by 501. With a
     * [shape], the longer side is rounded and the shorter one worked out from
     * it: a square comes out square, and the whole picture as Original comes
     * out whole.
     */
    fun pixels(frame: CropRect, shape: CropAspect, width: Int, height: Int): Pixels {
        var w = (frame.width * width).roundToInt().coerceIn(1, width)
        var h = (frame.height * height).roundToInt().coerceIn(1, height)
        val shapeW = if (shape == CropAspect.ORIGINAL) width else shape.w
        val shapeH = if (shape == CropAspect.ORIGINAL) height else shape.h
        if (shapeW > 0 && shapeH > 0) {
            if (shapeW >= shapeH) {
                w = min(w, (height.toLong() * shapeW / shapeH).coerceIn(1L, width.toLong()).toInt())
                h = (w.toDouble() * shapeH / shapeW).roundToInt().coerceIn(1, height)
            } else {
                h = min(h, (width.toLong() * shapeH / shapeW).coerceIn(1L, height.toLong()).toInt())
                w = (h.toDouble() * shapeW / shapeH).roundToInt().coerceIn(1, width)
            }
        }
        return Pixels(
            left = (frame.left * width).roundToInt().coerceIn(0, width - w),
            top = (frame.top * height).roundToInt().coerceIn(0, height - h),
            width = w,
            height = h,
        )
    }
}
