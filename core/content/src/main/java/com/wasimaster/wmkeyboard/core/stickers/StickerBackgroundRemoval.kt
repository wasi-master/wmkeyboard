package com.wasimaster.wmkeyboard.core.stickers

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import java.io.ByteArrayOutputStream
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Removes the background from stickers already in a pack, several at a time:
 * what an imported pack on a flat white or black needs, where opening the
 * editor once a sticker would be a hundred trips.
 *
 * Each sticker goes through the same steps the editor would take, so the
 * result is an edit like any other and opens in the editor afterwards with
 * the background already erased, ready to touch up with Restore. It starts
 * from the kept original and its saved crop and mask where the sticker has
 * them, and from the sticker itself where it has none, which
 * [StickerPackStore.replaceStickerImage] then keeps as the original.
 */
object StickerBackgroundRemoval {

    /** How a sticker's background is found. */
    sealed interface Method {
        /**
         * Every pixel near [color], or near each sticker's own border colour
         * when [color] is null (see [ColorKey.edgeColor]).
         */
        data class Colour(
            val color: Int?,
            val tolerance: Float = ColorKey.DEFAULT_TOLERANCE,
            val edgesOnly: Boolean = true,
        ) : Method

        /** The subject finder the editor's Remove the background runs; see [SubjectCutout]. */
        data object Subject : Method
    }

    enum class Outcome {
        DONE,

        /** Animated: there is no encoder to put the frames back together. */
        ANIMATED,

        /** Nothing to remove, or the key would have removed all of it. */
        NOTHING_FOUND,

        FAILED,
    }

    /** Above this share kept, the key removed nothing worth a new file. */
    private const val MAX_KEPT = 0.995f

    /** Under this share kept, the key took the subject with the background. */
    private const val MIN_KEPT = 0.01f

    /**
     * Removes [sticker]'s background in place. Call off the main thread; the
     * [Method.Subject] model must already be on the device (see
     * [SubjectCutout.ensureModel]).
     */
    suspend fun removeFrom(context: Context, store: StickerPackStore, packId: String, sticker: CustomSticker, method: Method): Outcome {
        if (sticker.animated) return Outcome.ANIMATED
        val original = store.originalFor(sticker.id)
        val bytes = runCatching { (original ?: store.fileFor(packId, sticker))?.readBytes() }.getOrNull()
            ?: return Outcome.FAILED
        val source = StickerImage.decodeForEditing(bytes) ?: return Outcome.FAILED
        // A kept edit belongs to the kept original; a sticker without one is
        // its own source and starts with nothing cropped or erased.
        val edit = if (original != null) store.editStateFor(sticker.id) else null
        val base = cropped(source, edit)
        if (base !== source) source.recycle()
        val mask = startingMask(store, sticker.id, edit, base.width, base.height)
        try {
            val key = keyFor(context, base, method) ?: return Outcome.NOTHING_FOUND
            when (key) {
                is Key.Failed -> return Outcome.FAILED
                is Key.Mask -> {
                    Canvas(mask).drawBitmap(
                        key.alpha,
                        null,
                        Rect(0, 0, mask.width, mask.height),
                        Paint(Paint.FILTER_BITMAP_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) },
                    )
                    key.alpha.recycle()
                }
            }
            val subject = Bitmap.createBitmap(base.width, base.height, Bitmap.Config.ARGB_8888)
            Canvas(subject).apply {
                drawBitmap(base, 0f, 0f, null)
                drawBitmap(mask, 0f, 0f, Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) })
            }
            val border = edit?.border ?: OutlineSpec()
            val unit = maxOf(base.width, base.height) / StickerImage.TARGET_SIZE.toFloat()
            val flat = StickerOutline.render(subject, border.copy(widthPx = border.widthPx * unit))
            subject.recycle()
            val processed = StickerImage.encodeStill(flat)
            flat.recycle()
            processed ?: return Outcome.FAILED
            val saved = store.replaceStickerImage(packId, sticker.id, processed)
            if (saved !is StickerAddResult.Added) return Outcome.FAILED
            val png = ByteArrayOutputStream().also { mask.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
            store.writeEditState(sticker.id, (edit ?: StickerEditState()).copy(hasMask = true), png)
            return Outcome.DONE
        } finally {
            base.recycle()
            mask.recycle()
        }
    }

    private sealed interface Key {
        /** What to keep: alpha, the size of the picture or scaled to it. */
        class Mask(val alpha: Bitmap) : Key
        data object Failed : Key
    }

    /** The key for [base], or null when there is no background to take away. */
    private suspend fun keyFor(context: Context, base: Bitmap, method: Method): Key? = when (method) {
        is Method.Colour -> {
            val pixels = ColorKey.pixelsOf(base)
            val color = method.color ?: ColorKey.edgeColor(pixels, base.width, base.height)
            if (color == null) {
                null
            } else {
                val alpha = ColorKey.alpha(
                    pixels,
                    base.width,
                    base.height,
                    ColorKey.Spec(color, method.tolerance, method.edgesOnly),
                    out = pixels,
                )
                val kept = ColorKey.coverage(alpha)
                if (kept > MAX_KEPT || kept < MIN_KEPT) {
                    null
                } else {
                    ColorKey.asMaskPixels(alpha)
                    Key.Mask(Bitmap.createBitmap(alpha, base.width, base.height, Bitmap.Config.ARGB_8888))
                }
            }
        }
        Method.Subject -> when (val result = SubjectCutout.cutOut(context, base)) {
            is SubjectCutout.Result.Ok -> Key.Mask(result.alpha)
            SubjectCutout.Result.NoSubject -> null
            else -> Key.Failed
        }
    }

    /**
     * The part of [source] [edit] kept, worked out as the editor works it out
     * for a free frame, so a resumed edit lines up pixel for pixel. [source]
     * itself when nothing was cropped.
     */
    private fun cropped(source: Bitmap, edit: StickerEditState?): Bitmap {
        edit ?: return source
        val w = source.width
        val h = source.height
        val leftF = (edit.cropLeft * w).coerceIn(0f, w - 1f)
        val topF = (edit.cropTop * h).coerceIn(0f, h - 1f)
        val rightF = ((edit.cropLeft + edit.cropWidth) * w).coerceIn(leftF + 1f, w.toFloat())
        val bottomF = ((edit.cropTop + edit.cropHeight) * h).coerceIn(topF + 1f, h.toFloat())
        val left = leftF.roundToInt().coerceIn(0, w - 1)
        val top = topF.roundToInt().coerceIn(0, h - 1)
        val right = rightF.roundToInt().coerceIn(left + 1, w)
        val bottom = bottomF.roundToInt().coerceIn(top + 1, h)
        if (left == 0 && top == 0 && right == w && bottom == h) return source
        val out = Bitmap.createBitmap(right - left, bottom - top, Bitmap.Config.ARGB_8888)
        Canvas(out).drawBitmap(source, Rect(left, top, right, bottom), Rect(0, 0, out.width, out.height), null)
        return out
    }

    /**
     * The mask the last edit left, or one that keeps everything. A mask kept
     * before stickers took their own shape is the crop letterboxed into a
     * square; only its middle is this crop, as the editor reads it.
     */
    private fun startingMask(store: StickerPackStore, stickerId: String, edit: StickerEditState?, width: Int, height: Int): Bitmap {
        val mask = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(mask)
        val kept = if (edit?.hasMask == true) {
            store.maskFor(stickerId)?.let { runCatching { BitmapFactory.decodeFile(it.absolutePath) }.getOrNull() }
        } else {
            null
        }
        if (kept == null) {
            canvas.drawColor(Color.WHITE, PorterDuff.Mode.SRC)
            return mask
        }
        val scale = min(kept.width / width.toFloat(), kept.height / height.toFloat())
        val shownWidth = width * scale
        val shownHeight = height * scale
        val left = (kept.width - shownWidth) / 2f
        val top = (kept.height - shownHeight) / 2f
        val from = Rect(
            left.roundToInt(),
            top.roundToInt(),
            (left + shownWidth).roundToInt(),
            (top + shownHeight).roundToInt(),
        )
        canvas.drawBitmap(kept, from, Rect(0, 0, width, height), null)
        kept.recycle()
        return mask
    }
}
