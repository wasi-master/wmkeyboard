package com.wasimaster.wmkeyboard.core.stickers

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.Rect
import com.wasimaster.wmkeyboard.core.media.AnimatedWebpEncoder
import com.wasimaster.wmkeyboard.core.media.AnimatedWebpReader
import com.wasimaster.wmkeyboard.core.media.AnimatedWebpToGif

/**
 * An animated sticker as WhatsApp takes one: a 512x512 animated WebP under
 * 500 KB, no longer than ten seconds.
 *
 * Anything past that WhatsApp refuses with "Couldn't share. Please try
 * again.", and stickers are kept well past it: an animated WebP is stored
 * byte for byte whatever its size and shape, a long Telegram video sticker can
 * come to 2 MB, and a GIF is no sticker at all. So a send to WhatsApp goes
 * through here, and what is stored stays as it is.
 *
 * Each rung of [LADDER] is a whole pass over the frames, at a lower quality or
 * keeping fewer of them, until one fits. Slow enough to keep off the main
 * thread; the caller keeps the result.
 */
object WhatsAppAnimation {

    private const val SIDE = StickerImage.TARGET_SIZE
    private const val BUDGET = StickerImage.ANIMATED_TARGET_BYTES
    private const val MAX_DURATION_MS = 10_000

    /** WhatsApp's shortest frame. */
    private const val MIN_FRAME_MS = 8

    /** What a frame that says it lasts no time at all is shown for. */
    private const val DEFAULT_FRAME_MS = 66

    /** How far apart a GIF is sampled, about 15 frames a second. */
    private const val GIF_STEP_MS = 66
    private const val MAX_CANVAS = 2048

    /** A quality, and every how many frames it keeps. */
    private class Rung(val quality: Int, val every: Int)

    private val LADDER = listOf(
        Rung(75, 1), Rung(50, 1), Rung(50, 2), Rung(30, 2), Rung(20, 3), Rung(10, 4),
    )

    /** Frames of a picture, each on the sticker's square canvas and only valid during the call. False when one did not decode. */
    private fun interface Frames {
        fun forEach(onFrame: (frame: Bitmap, durationMs: Int) -> Unit): Boolean
    }

    /** Whether [webp], an animated WebP, already is what WhatsApp takes. */
    fun fits(webp: ByteArray): Boolean {
        if (webp.size > BUDGET) return false
        val animation = AnimatedWebpReader.read(webp) ?: return false
        return animation.width == SIDE && animation.height == SIDE && animation.frames.size > 1 &&
            animation.frames.all { it.durationMs >= MIN_FRAME_MS } &&
            animation.frames.sumOf { it.durationMs } <= MAX_DURATION_MS
    }

    /** [bytes], an animated WebP or GIF, made to fit; null when it is neither, holds one frame, or fits at no setting. */
    fun convert(bytes: ByteArray): ByteArray? {
        if (!AnimatedWebpEncoder.available) return null
        val frames = webpFrames(bytes) ?: gifFrames(bytes) ?: return null
        // A file several times over the limit has no use for the best setting.
        val start = (bytes.size / (2 * BUDGET)).coerceAtMost(1)
        for (rung in LADDER.drop(start)) {
            val encoded = encode(frames, rung) ?: return null
            if (encoded.size <= BUDGET) return encoded
        }
        return null
    }

    private fun encode(frames: Frames, rung: Rung): ByteArray? =
        AnimatedWebpEncoder(SIDE, SIDE, quality = rung.quality.toFloat(), minimizeSize = false, keyFrames = false).use { encoder ->
            var index = 0
            var added = 0
            var clock = 0
            var failed = false
            val whole = frames.forEach { frame, durationMs ->
                if (!failed && clock < MAX_DURATION_MS) {
                    // A frame left out leaves the one before it on screen: a
                    // frame lasts until the next one's timestamp.
                    if (index % rung.every == 0) {
                        if (encoder.addFrame(frame, clock)) added++ else failed = true
                    }
                    index++
                    clock += if (durationMs < MIN_FRAME_MS) DEFAULT_FRAME_MS else durationMs
                }
            }
            if (!whole || failed || added < 2) null else encoder.finish(clock.coerceAtMost(MAX_DURATION_MS))
        }

    private fun webpFrames(bytes: ByteArray): Frames? {
        val animation = AnimatedWebpReader.read(bytes) ?: return null
        if (animation.frames.size < 2 || maxOf(animation.width, animation.height) > MAX_CANVAS) return null
        return Frames { onFrame ->
            val drawn = Bitmap.createBitmap(animation.width, animation.height, Bitmap.Config.ARGB_8888)
            val square = Bitmap.createBitmap(SIDE, SIDE, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(square)
            val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
            val into = centred(animation.width, animation.height)
            try {
                AnimatedWebpToGif.play(animation, drawn) { durationMs ->
                    canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
                    canvas.drawBitmap(drawn, null, into, paint)
                    onFrame(square, durationMs)
                }
            } finally {
                drawn.recycle()
                square.recycle()
            }
        }
    }

    /**
     * A GIF's frames. [android.graphics.Movie] is old and has no successor
     * that can be stepped: an AnimatedImageDrawable only plays.
     */
    @Suppress("DEPRECATION")
    private fun gifFrames(bytes: ByteArray): Frames? {
        val gif = bytes.size > GIF_MAGIC.length && String(bytes, 0, GIF_MAGIC.length, Charsets.US_ASCII) == GIF_MAGIC
        if (!gif) return null
        val movie = android.graphics.Movie.decodeByteArray(bytes, 0, bytes.size) ?: return null
        val width = movie.width()
        val height = movie.height()
        val total = movie.duration()
        if (width <= 0 || height <= 0 || maxOf(width, height) > MAX_CANVAS || total <= GIF_STEP_MS) return null
        return Frames { onFrame ->
            val square = Bitmap.createBitmap(SIDE, SIDE, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(square)
            val into = centred(width, height)
            try {
                var at = 0
                while (at < total && at < MAX_DURATION_MS) {
                    movie.setTime(at)
                    canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
                    canvas.save()
                    canvas.translate(into.left.toFloat(), into.top.toFloat())
                    canvas.scale(into.width() / width.toFloat(), into.height() / height.toFloat())
                    movie.draw(canvas, 0f, 0f)
                    canvas.restore()
                    onFrame(square, minOf(GIF_STEP_MS, total - at))
                    at += GIF_STEP_MS
                }
                true
            } finally {
                square.recycle()
            }
        }
    }

    /** Where a [width] by [height] picture sits in the square, as large as it goes. */
    private fun centred(width: Int, height: Int): Rect {
        val scale = SIDE.toFloat() / maxOf(width, height)
        val w = (width * scale).toInt().coerceIn(1, SIDE)
        val h = (height * scale).toInt().coerceIn(1, SIDE)
        val left = (SIDE - w) / 2
        val top = (SIDE - h) / 2
        return Rect(left, top, left + w, top + h)
    }

    private const val GIF_MAGIC = "GIF"
}
