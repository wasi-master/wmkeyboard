package com.wasimaster.wmkeyboard.core.media.videogif

import kotlin.math.sqrt

/**
 * How big a GIF made from a video may get (#1652), and how big a video it may
 * be made from.
 *
 * GIF stores every frame whole, at about a byte a pixel, so a GIF's size is
 * its frames times their pixels. [MAX_PIXELS] caps the two together: a short
 * clip gets the full [MAX_SIDE], and a longer one gets smaller frames instead
 * of a bigger file. That keeps the worst case near 12 MB. Nothing in the
 * keyboard limits what it sends, but chat apps do, and the GIF panel plays
 * the whole file in its grid.
 */
object VideoGifLimits {
    /** The longest part of a video one GIF can show. */
    const val MAX_LENGTH_MS = 10_000L

    /** The shortest part that can be picked out of a longer video. */
    const val MIN_LENGTH_MS = 500L

    /**
     * How long each frame shows: ten a second. GIF counts time in hundredths
     * of a second, so this is exact, and it is well clear of the very short
     * delays that some viewers slow down.
     */
    const val FRAME_MS = 100

    /** The longest side of the GIF, in pixels. A smaller video is never enlarged. */
    const val MAX_SIDE = 480

    /** The most pixels in a whole GIF, all its frames together. */
    const val MAX_PIXELS = 8_000_000L

    /**
     * The largest video picture that is decoded: 4K, with a little to spare.
     * A decoder keeps several whole frames at once, about 12 MB each at 4K
     * and twice that for 10-bit video. An 8K frame is four times as big.
     */
    const val MAX_SOURCE_PIXELS = 4096L * 2304

    /** The same on a phone short of memory: 1080p, at the height it is stored with. */
    const val MAX_SOURCE_PIXELS_TIGHT = 1920L * 1088

    /** Whether a video picture of [pixels] is too large to decode; [tight] is a phone short of memory. */
    fun tooLarge(pixels: Long, tight: Boolean): Boolean =
        pixels > if (tight) MAX_SOURCE_PIXELS_TIGHT else MAX_SOURCE_PIXELS
}

/**
 * What a video is, read without decoding it. [durationMs] is how long its
 * picture runs, 0 when the file does not say. [width] and [height] are of the
 * picture as it is shown, turned upright. [codedPixels] is the size it is
 * decoded at.
 */
data class VideoInfo(val durationMs: Long, val width: Int, val height: Int, val codedPixels: Long)

/**
 * The part of a video a GIF is made from. [wantedMs] is the length that was
 * asked for. [lengthMs] is what there is room for after [startMs], so moving
 * the start to the end of the video and back keeps the length.
 *
 * A video that does not say how long it is ([totalMs] 0) can only be used
 * from its start.
 */
data class VideoPart(
    val totalMs: Long,
    val startMs: Long = 0,
    val wantedMs: Long = VideoGifLimits.MAX_LENGTH_MS,
) {
    private val known: Boolean get() = totalMs > 0

    /** The latest the part can start. 0 when there is no choice to make. */
    val lastStartMs: Long
        get() = if (known) (totalMs - VideoGifLimits.MIN_LENGTH_MS).coerceAtLeast(0) / STEP_MS * STEP_MS else 0

    /** The longest the part can be from where it starts. */
    val longestMs: Long
        get() = if (known) minOf(totalMs - startMs, VideoGifLimits.MAX_LENGTH_MS) else VideoGifLimits.MAX_LENGTH_MS

    val lengthMs: Long get() = minOf(wantedMs, longestMs)

    val endMs: Long get() = startMs + lengthMs

    /** Whether the part is the whole video, with nothing left out. */
    val whole: Boolean get() = known && lengthMs == totalMs

    /** The same part starting at [ms], to the nearest tenth of a second the video allows. */
    fun startingAt(ms: Long): VideoPart = copy(startMs = toStep(ms).coerceIn(0, lastStartMs))

    /** The same part [ms] long, to the nearest tenth of a second that a GIF allows. */
    fun lasting(ms: Long): VideoPart =
        copy(wantedMs = toStep(ms).coerceIn(VideoGifLimits.MIN_LENGTH_MS, VideoGifLimits.MAX_LENGTH_MS))

    private fun toStep(ms: Long): Long = (ms + STEP_MS / 2) / STEP_MS * STEP_MS

    private companion object {
        const val STEP_MS = 100L
    }
}

/**
 * What a video becomes. A GIF plays in every app. An animated WebP stores
 * each frame as what changed since the last, compressed like a photo, so it
 * usually comes out several times smaller; some apps send it as a still.
 */
enum class VideoGifFormat(val extension: String) {
    GIF("gif"),
    WEBP("webp"),
}

/**
 * The GIF that will be made: [frames] pictures of [width] by [height], each
 * shown for [VideoGifLimits.FRAME_MS], from [startMs] of the video on.
 * [toTheEnd] is false when the video's length is not known, and then the GIF
 * ends where the video does. [format] is the kind of file.
 */
data class VideoGifPlan(
    val startMs: Long,
    val frames: Int,
    val width: Int,
    val height: Int,
    val toTheEnd: Boolean,
    val format: VideoGifFormat = VideoGifFormat.GIF,
) {
    /**
     * More than the file can ever come to, as a GIF; an animated WebP of the
     * same frames, lossy, comes to less. Each pixel costs the GIF encoder
     * at most one 12-bit code. The start-again codes and the length byte on
     * every 255 bytes add less than one per cent to that, and a frame's
     * palette and headers come to under 1 KB.
     */
    val maxBytes: Long
        get() = FILE_BYTES + frames * (FRAME_BYTES + width.toLong() * height * BYTES_PER_1000_PIXELS / 1000)

    companion object {
        private const val FILE_BYTES = 64L
        private const val FRAME_BYTES = 1024L
        private const val BYTES_PER_1000_PIXELS = 1510L

        /** The GIF [part] of the video [info] describes makes. */
        fun of(info: VideoInfo, part: VideoPart): VideoGifPlan {
            val frameMs = VideoGifLimits.FRAME_MS
            val most = (VideoGifLimits.MAX_LENGTH_MS / frameMs).toInt()
            val frames = ((part.lengthMs + frameMs / 2) / frameMs).toInt().coerceIn(1, most)
            val (width, height) = fit(info.width, info.height, frames)
            return VideoGifPlan(part.startMs, frames, width, height, toTheEnd = info.durationMs > 0)
        }

        /**
         * [width] by [height] made smaller, keeping its shape, until it is
         * within [VideoGifLimits.MAX_SIDE] and [frames] pictures of it are
         * within [VideoGifLimits.MAX_PIXELS]. Never larger than it was.
         */
        fun fit(width: Int, height: Int, frames: Int): Pair<Int, Int> {
            val bySide = VideoGifLimits.MAX_SIDE.toDouble() / maxOf(width, height)
            val byPixels = sqrt(VideoGifLimits.MAX_PIXELS.toDouble() / frames / (width.toDouble() * height))
            val scale = minOf(1.0, bySide, byPixels)
            return (width * scale).toInt().coerceAtLeast(1) to (height * scale).toInt().coerceAtLeast(1)
        }
    }
}

/** Why a video did not become a GIF. */
class VideoGifException(val reason: Reason, cause: Throwable? = null) : Exception(reason.name, cause) {
    enum class Reason {
        /** The file could not be opened or read, or its picture could not be decoded. */
        UNREADABLE,

        /** It has no video track: a sound recording in a video file, say. */
        NO_VIDEO,

        /** Its picture is encrypted. */
        PROTECTED,

        /** Nothing on this phone decodes its kind of video. */
        NO_DECODER,

        /** Its picture is larger than this phone decodes here ([VideoGifLimits.tooLarge]). */
        TOO_LARGE,

        /** There is not enough free space to be sure the GIF fits. */
        NO_SPACE,

        /** The phone ran out of memory. */
        NO_MEMORY,

        /** The GIF could not be written or added. */
        NOT_SAVED,
    }
}

/** Tells the videos among picked files from what the GIF pack import already takes. */
object VideoFiles {

    /**
     * Whether a file of [mime] type called [name] is a video. The name only
     * decides when the provider gives no real type. A picture or a zip by
     * name stays one whatever type it comes as, since that is how the import
     * has always told those.
     */
    fun isVideo(mime: String?, name: String): Boolean {
        val extension = name.substringAfterLast('.', "").lowercase()
        if (extension in IMPORTED) return false
        val type = mime?.substringBefore(';')?.trim()?.lowercase().orEmpty()
        return type.startsWith("video/") || (type in UNKNOWN_TYPES && extension in EXTENSIONS)
    }

    private val IMPORTED = setOf("gif", "webp", "zip")
    private val UNKNOWN_TYPES = setOf("", "application/octet-stream", "application/mp4", "*/*")
    private val EXTENSIONS = setOf("mp4", "m4v", "mov", "3gp", "3gpp", "webm", "mkv")
}
