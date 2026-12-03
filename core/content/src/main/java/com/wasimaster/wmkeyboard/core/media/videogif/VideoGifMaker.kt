package com.wasimaster.wmkeyboard.core.media.videogif

import android.content.res.AssetFileDescriptor
import android.media.Image
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import com.wasimaster.wmkeyboard.core.media.AnimatedWebpEncoder
import com.wasimaster.wmkeyboard.core.media.GifEncoder
import com.wasimaster.wmkeyboard.core.media.isSoftwareCodec
import com.wasimaster.wmkeyboard.core.media.videogif.VideoGifException.Reason
import java.io.Closeable
import java.io.IOException
import java.util.concurrent.CancellationException
import kotlin.math.roundToInt

/**
 * Makes a GIF, or an animated WebP, from part of a video (#1652), all on the phone, with Android's
 * own file reader and decoders. Nothing is downloaded, so every build and
 * every Android version the app runs on can do it. Which kinds of video play
 * is up to the phone.
 *
 * The video is decoded once, in order, from the key frame before the part.
 * Asking `MediaMetadataRetriever` for each frame instead would start again
 * from a key frame every time, and can be given a different frame from the
 * one asked for. Each frame the GIF shows goes from the decoder's own memory
 * to [YuvScaler] to [GifEncoder] to the file, one at a time, so the length of
 * the GIF makes no difference to the memory it takes.
 *
 * The file is only ever read, and its sound is left out. Both functions block
 * and belong on a background thread. Both throw [VideoGifException].
 */
object VideoGifMaker {

    /** What the video in [file] is. [tight] is a phone short of memory ([VideoGifLimits.tooLarge]). */
    fun inspect(file: AssetFileDescriptor, tight: Boolean): VideoInfo =
        VideoTrack.open(file, tight).use { track ->
            if (track.decoders().isEmpty()) throw VideoGifException(Reason.NO_DECODER)
            track.info
        }

    /**
     * Writes the GIF [plan] describes to [scratch] and returns how long it
     * runs, in milliseconds. [check] runs all the way through, and stops the
     * work by throwing. [onProgress] hears how many of the GIF's frame times
     * are filled, out of how many. When a decoder fails the next one starts
     * the file again, so that can go back to 0. Throws an [IOException] when
     * [scratch] cannot be written.
     */
    fun make(
        file: AssetFileDescriptor,
        tight: Boolean,
        plan: VideoGifPlan,
        scratch: ScratchFile,
        check: () -> Unit,
        onProgress: (done: Int, total: Int) -> Unit,
    ): Int = VideoTrack.open(file, tight).use { track ->
        var failure: DecoderException? = null
        for (name in track.decoders()) {
            scratch.reset()
            try {
                val shown = track.write(name, plan, scratch, check, onProgress)
                return@use shown * VideoGifLimits.FRAME_MS
            } catch (e: DecoderException) {
                failure = e
            }
        }
        throw VideoGifException(if (failure == null) Reason.NO_DECODER else Reason.UNREADABLE, failure)
    }
}

/** Where the frames go, one at a time, each shown for its time, and the file they make in the scratch file. */
private interface FrameSink : Closeable {
    fun add(argb: IntArray, durationMs: Int)

    /** Ends the file. */
    fun finish()

    companion object {
        fun of(plan: VideoGifPlan, scratch: ScratchFile): FrameSink = when (plan.format) {
            VideoGifFormat.GIF -> GifSink(GifEncoder(scratch.out, plan.width, plan.height))
            VideoGifFormat.WEBP -> {
                // In every build's base APK; only a failed load leaves it out.
                if (!AnimatedWebpEncoder.available) throw VideoGifException(Reason.NOT_SAVED)
                WebpSink(AnimatedWebpEncoder(plan.width, plan.height, quality = WEBP_QUALITY, minimizeSize = false), scratch)
            }
        }

        /** libwebp's lossy quality: video is already lossy, and past this the file grows faster than the picture improves. */
        private const val WEBP_QUALITY = 75f
    }
}

/** A GIF, written to the scratch file a frame at a time. */
private class GifSink(private val gif: GifEncoder) : FrameSink {
    override fun add(argb: IntArray, durationMs: Int) = gif.addFrame(argb, durationMs)

    override fun finish() = gif.finish()

    override fun close() = Unit
}

/**
 * An animated WebP. libwebp keeps each frame, encoded, as the part that
 * changed since the one before, and puts the file together at the end, so
 * that is when it is written. Not trying every way of storing each frame
 * ([AnimatedWebpEncoder]'s minimizeSize) keeps a ten-second clip to seconds.
 */
private class WebpSink(private val webp: AnimatedWebpEncoder, private val scratch: ScratchFile) : FrameSink {
    private var atMs = 0

    override fun add(argb: IntArray, durationMs: Int) {
        if (!webp.addFrame(argb, atMs)) throw IOException("a frame could not be encoded")
        atMs += durationMs
    }

    override fun finish() {
        val bytes = webp.finish(atMs) ?: throw IOException("the animation could not be put together")
        scratch.out.write(bytes)
    }

    override fun close() = webp.close()
}

/** One decoder could not do it. Another may. */
private class DecoderException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** The video track of an open file. */
private class VideoTrack private constructor(
    private val extractor: MediaExtractor,
    private val format: MediaFormat,
    private val rotation: Int,
    val info: VideoInfo,
) : Closeable {

    private val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()

    /** This phone's decoders for the track, in the order to try them: those that say they can, software first. */
    fun decoders(): List<String> =
        MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
            .filter { codec -> !codec.isEncoder && codec.supportedTypes.any { it.equals(mime, ignoreCase = true) } }
            .sortedWith(compareBy({ !supports(it) }, { !isSoftwareCodec(it) }))
            .map { it.name }
            .distinct()

    private fun supports(codec: MediaCodecInfo): Boolean =
        runCatching { codec.getCapabilitiesForType(mime).isFormatSupported(format) }.getOrDefault(false)

    /** Writes the GIF with the decoder called [name], and returns how many frame times it fills. */
    fun write(
        name: String,
        plan: VideoGifPlan,
        scratch: ScratchFile,
        check: () -> Unit,
        onProgress: (Int, Int) -> Unit,
    ): Int {
        val startUs = plan.startMs * US_PER_MS
        onProgress(0, plan.frames)
        val scaler = YuvScaler(plan.width, plan.height, rotation)
        val pixels = IntArray(plan.width * plan.height)
        return FrameSink.of(plan, scratch).use { sink ->
            val shown = writeFrames(name, plan, startUs, scaler, pixels, sink, check, onProgress)
            sink.finish()
            shown
        }
    }

    @Suppress("LongParameterList")
    private fun writeFrames(
        name: String,
        plan: VideoGifPlan,
        startUs: Long,
        scaler: YuvScaler,
        pixels: IntArray,
        sink: FrameSink,
        check: () -> Unit,
        onProgress: (Int, Int) -> Unit,
    ): Int = decoding {
        extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
        if (extractor.sampleTrackIndex < 0) extractor.seekTo(startUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
        Decoder(name, format).use { decoder ->
            var done = 0
            val picker = FramePicker<Int>(
                startUs = startUs,
                slotUs = VideoGifLimits.FRAME_MS * US_PER_MS,
                slots = plan.frames,
                show = { slot, turns ->
                    check()
                    decoder.read(slot) { frame, color -> scaler.draw(frame, color, pixels) }
                    sink.add(pixels, turns * VideoGifLimits.FRAME_MS)
                    done += turns
                    onProgress(done, plan.frames)
                },
                release = decoder::release,
            )
            decoder.decode(extractor, check) { slot, timeUs ->
                picker.add(slot, timeUs)
                !picker.full
            }
            if (!picker.finish(plan.toTheEnd)) throw DecoderException("$name gave no frames")
            picker.given
        }
    }

    override fun close() = extractor.release()

    companion object {
        private const val US_PER_MS = 1_000L
        private const val FULL_TURN = 360
        private const val QUARTER_TURN = 90

        // MediaFormat's own names for these, which are only public from API 30.
        private const val KEY_PIXEL_WIDTH = "sar-width"
        private const val KEY_PIXEL_HEIGHT = "sar-height"

        fun open(file: AssetFileDescriptor, tight: Boolean): VideoTrack {
            val extractor = MediaExtractor()
            var opened: VideoTrack? = null
            try {
                extractor.setDataSource(file)
                return read(extractor, tight).also { opened = it }
            } catch (e: IOException) {
                throw VideoGifException(Reason.UNREADABLE, e)
            } catch (e: RuntimeException) {
                throw VideoGifException(Reason.UNREADABLE, e)
            } finally {
                if (opened == null) extractor.release()
            }
        }

        private fun read(extractor: MediaExtractor, tight: Boolean): VideoTrack {
            // A Dolby Vision video can carry an ordinary track that plays
            // where there is no Dolby Vision decoder, so that one comes first.
            val track = (0 until extractor.trackCount)
                .filter { mimeOf(extractor, it).startsWith("video/") }
                .minByOrNull { if (mimeOf(extractor, it) == MediaFormat.MIMETYPE_VIDEO_DOLBY_VISION) 1 else 0 }
                ?: throw VideoGifException(Reason.NO_VIDEO)
            extractor.selectTrack(track)
            if (!extractor.psshInfo.isNullOrEmpty() || extractor.isEncrypted) throw VideoGifException(Reason.PROTECTED)
            val format = extractor.getTrackFormat(track)
            val codedWidth = format.number(MediaFormat.KEY_WIDTH) ?: 0
            val codedHeight = format.number(MediaFormat.KEY_HEIGHT) ?: 0
            if (codedWidth <= 0 || codedHeight <= 0) throw VideoGifException(Reason.UNREADABLE)
            val pixels = codedWidth.toLong() * codedHeight
            if (VideoGifLimits.tooLarge(pixels, tight)) throw VideoGifException(Reason.TOO_LARGE)

            // Pixels that are not square, as DVD-size video has, are evened out by the width.
            val pixelWidth = format.number(KEY_PIXEL_WIDTH)?.takeIf { it > 0 } ?: 1
            val pixelHeight = format.number(KEY_PIXEL_HEIGHT)?.takeIf { it > 0 } ?: 1
            val width = (codedWidth.toDouble() * pixelWidth / pixelHeight).roundToInt().coerceAtLeast(1)
            val turn = Math.floorMod(format.number(MediaFormat.KEY_ROTATION) ?: 0, FULL_TURN)
            val rotation = if (turn % QUARTER_TURN == 0) turn else 0
            val upright = rotation % (2 * QUARTER_TURN) == 0
            val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) {
                format.getLong(MediaFormat.KEY_DURATION).coerceAtLeast(0)
            } else {
                0L
            }
            val info = VideoInfo(
                durationMs = durationUs / US_PER_MS,
                width = if (upright) width else codedHeight,
                height = if (upright) codedHeight else width,
                codedPixels = pixels,
            )
            return VideoTrack(extractor, format, rotation, info)
        }

        private fun mimeOf(extractor: MediaExtractor, track: Int): String =
            extractor.getTrackFormat(track).getString(MediaFormat.KEY_MIME).orEmpty()
    }
}

private val MediaExtractor.isEncrypted: Boolean
    get() = sampleTrackIndex >= 0 && sampleFlags and MediaExtractor.SAMPLE_FLAG_ENCRYPTED != 0

private fun MediaFormat.number(key: String): Int? =
    if (containsKey(key)) runCatching { getInteger(key) }.getOrNull() else null

/**
 * Runs [block], which works a decoder. Whatever Android throws from it is
 * that decoder's failure. A cancel is not, though it is an
 * [IllegalStateException] like most of those.
 */
private inline fun <T> decoding(block: () -> T): T =
    try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: RuntimeException) {
        throw DecoderException("the decoder failed", e)
    }

/**
 * One of the phone's decoders, started on [trackFormat]. A frame it gives is
 * one of its output slots, whose planes are read in place and not copied, and
 * stays readable until [release].
 */
private class Decoder(name: String, private val trackFormat: MediaFormat) : Closeable {

    private val codec: MediaCodec = try {
        MediaCodec.createByCodecName(name)
    } catch (e: IOException) {
        throw DecoderException("$name cannot be opened", e)
    }
    private val buffer = MediaCodec.BufferInfo()
    private var outputFormat = trackFormat

    init {
        var started = false
        try {
            trackFormat.setInteger(
                MediaFormat.KEY_COLOR_FORMAT,
                MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible,
            )
            codec.configure(trackFormat, null, null, 0)
            codec.start()
            started = true
        } finally {
            if (!started) codec.release()
        }
    }

    /**
     * Decodes from where [extractor] is. Hands each frame, as its slot and the
     * time it is shown from, to [onFrame], until that answers false or the
     * video ends. Every frame handed over is for the caller to [release].
     */
    fun decode(extractor: MediaExtractor, check: () -> Unit, onFrame: (slot: Int, timeUs: Long) -> Boolean) {
        var fed = false
        var idle = 0
        while (true) {
            check()
            val took = !fed && feed(extractor) { fed = true }
            val slot = codec.dequeueOutputBuffer(buffer, WAIT_US)
            when {
                slot >= 0 -> {
                    idle = 0
                    val last = buffer.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                    if (buffer.size > 0 || !last) {
                        if (!onFrame(slot, buffer.presentationTimeUs)) return
                    } else {
                        release(slot)
                    }
                    if (last) return
                }
                slot == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    idle = 0
                    outputFormat = codec.outputFormat
                }
                took -> idle = 0
                ++idle > MOST_IDLE -> throw DecoderException("the decoder stalled")
            }
        }
    }

    /** Gives the decoder the video's next piece, when it has room for one. [onEnd] runs when there is no more. */
    private inline fun feed(extractor: MediaExtractor, onEnd: () -> Unit): Boolean {
        val slot = codec.dequeueInputBuffer(0)
        if (slot < 0) return false
        val input = codec.getInputBuffer(slot) ?: throw DecoderException("no input buffer")
        if (extractor.isEncrypted) throw VideoGifException(Reason.PROTECTED)
        val size = extractor.readSampleData(input, 0)
        if (size < 0) {
            codec.queueInputBuffer(slot, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            onEnd()
        } else {
            codec.queueInputBuffer(slot, 0, size, extractor.sampleTime, 0)
            extractor.advance()
        }
        return true
    }

    /** Hands [onFrame] the frame in [slot] and its colours. Both are only good until it returns. */
    fun read(slot: Int, onFrame: (YuvFrame, VideoColor) -> Unit) {
        val image = codec.getOutputImage(slot) ?: throw DecoderException("the frame cannot be read")
        image.use { onFrame(frameOf(it), colorOf(it)) }
    }

    private fun frameOf(image: Image): YuvFrame {
        val planes = image.planes.map { YuvPlane(it.buffer, it.rowStride, it.pixelStride) }
        if (planes.size != PLANES || (image.format != YUV_420_888 && image.format != YCBCR_P010)) {
            throw DecoderException("frames in format ${image.format}")
        }
        val crop = image.cropRect
        return YuvFrame(
            planes[0], planes[1], planes[2],
            crop.left, crop.top, crop.width(), crop.height(),
            twoBytes = image.format == YCBCR_P010,
        )
    }

    /** What the decoder says the colours are. What it does not say comes from the file. */
    private fun colorOf(image: Image): VideoColor {
        fun value(key: String) = outputFormat.number(key)?.takeIf { it > 0 } ?: trackFormat.number(key)
        return VideoColor.of(
            standard = value(MediaFormat.KEY_COLOR_STANDARD),
            range = value(MediaFormat.KEY_COLOR_RANGE),
            transfer = value(MediaFormat.KEY_COLOR_TRANSFER),
            width = image.cropRect.width(),
            height = image.cropRect.height(),
        )
    }

    fun release(slot: Int) = codec.releaseOutputBuffer(slot, false)

    override fun close() {
        runCatching { codec.stop() }
        codec.release()
    }

    private companion object {
        const val WAIT_US = 10_000L

        /** Ten seconds in which the decoder neither takes nor gives anything. */
        const val MOST_IDLE = 1_000
        const val PLANES = 3

        // ImageFormat's values. P010, what 10-bit video decodes to, is only named there from API 31.
        const val YUV_420_888 = 0x23
        const val YCBCR_P010 = 0x36
    }
}
