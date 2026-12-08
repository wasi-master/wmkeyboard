package com.wasimaster.wmkeyboard.core.feedback

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.tanh

/** Decoded audio: interleaved signed 16-bit samples. */
class Pcm(val samples: ShortArray, val sampleRate: Int, val channels: Int) {
    val frames: Int get() = if (channels > 0) samples.size / channels else 0
}

/**
 * Turns any audio file the platform can decode into a short 16-bit PCM WAV,
 * the one format `SoundPool` loads without surprises.
 *
 * `SoundPool` decodes a sample whole into a buffer of about a megabyte and
 * refuses the sample outright when the decoded audio does not fit, with no
 * error anyone sees: the key simply falls back to the system click. That is
 * three seconds of stereo at 44.1 kHz, which a key sound downloaded as an MP3
 * (stereo, a tail of silence, an encoder's padding in front) passes easily,
 * while the short mono OGG files a phone ships never come near it (#1773).
 * Decoding here, once, at import, also cuts the silence in front of the sound,
 * which every keystroke would otherwise wait through, and keeps no more than
 * [MAX_SECONDS] of it.
 *
 * The same decode gives the player its louder copies for a volume past 100%
 * ([writeWav]'s gain): `SoundPool` cannot play a sample louder than it was
 * recorded.
 *
 * Every entry point returns null rather than throwing when the platform cannot
 * decode the file, and callers keep the file as it was: the old behaviour,
 * never a worse one.
 */
object SoundDecoder {

    /** The most of a key sound that is kept; a keystroke is over long before. */
    const val MAX_SECONDS = 2

    /** The highest rate `SoundPool` plays; a higher one is brought down to it. */
    private const val MAX_RATE = 48_000

    private const val TIMEOUT_US = 10_000L

    /** A bound on the decode loop, so a codec that never signals the end cannot hang an import. */
    private const val MAX_SPINS = 20_000

    /** Quieter than this (about -48 dBFS) counts as silence in front of the sound. */
    private const val SILENCE = 128

    /** Kept ahead of the first audible sample, so the attack is never clipped. */
    private const val PRE_ROLL_MS = 2

    /** Fade at a cut end, so a sound kept to [MAX_SECONDS] does not stop on a click. */
    private const val FADE_MS = 20

    /** Where the soft limiter starts bending a boosted sample, as a fraction of full scale. */
    private const val KNEE = 0.8f

    /** [file] decoded, trimmed and shortened, or null when it cannot be decoded at all. */
    fun decode(file: File, maxSeconds: Int = MAX_SECONDS): Pcm? =
        runCatching { decodeRaw(file, maxSeconds) }.getOrNull()
            ?.let { tidy(it, maxSeconds) }
            ?.takeIf { it.frames > 0 }

    /**
     * Decodes [source] and writes it to [target] as a WAV, scaled by [gain].
     * False when [source] could not be decoded or [target] not written; the
     * caller then keeps what it had.
     */
    fun toWav(source: File, target: File, gain: Float = 1f): Boolean {
        val pcm = decode(source) ?: return false
        return runCatching { writeWav(target, pcm, gain) }.isSuccess
    }

    @Suppress("CyclomaticComplexMethod", "LongMethod", "NestedBlockDepth")
    private fun decodeRaw(file: File, maxSeconds: Int): Pcm? {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(file.path)
            val track = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: return null
            extractor.selectTrack(track)
            val format = extractor.getTrackFormat(track)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return null
            var rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            var encoding = AudioFormat.ENCODING_PCM_16BIT
            val c = MediaCodec.createDecoderByType(mime)
            codec = c
            c.configure(format, null, null, 0)
            c.start()
            val info = MediaCodec.BufferInfo()
            val out = ByteArrayOutputStream()
            // A second past the keep, for the silence the trim takes off the front.
            fun capBytes(): Long = (maxSeconds + 1L) * rate * channels * bytesPer(encoding)
            var inputDone = false
            var outputDone = false
            var spins = 0
            while (!outputDone && spins++ < MAX_SPINS) {
                if (!inputDone) {
                    val inIndex = c.dequeueInputBuffer(TIMEOUT_US)
                    if (inIndex >= 0) {
                        val buffer = c.getInputBuffer(inIndex) ?: return null
                        val size = extractor.readSampleData(buffer, 0)
                        if (size < 0) {
                            c.queueInputBuffer(inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            c.queueInputBuffer(inIndex, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val outIndex = c.dequeueOutputBuffer(info, TIMEOUT_US)
                if (outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val actual = c.outputFormat
                    rate = actual.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    channels = actual.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    if (actual.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                        encoding = actual.getInteger(MediaFormat.KEY_PCM_ENCODING)
                    }
                } else if (outIndex >= 0) {
                    val buffer = c.getOutputBuffer(outIndex)
                    if (buffer != null && info.size > 0) {
                        buffer.position(info.offset)
                        buffer.limit(info.offset + info.size)
                        val bytes = ByteArray(info.size)
                        buffer.get(bytes)
                        out.write(bytes)
                    }
                    c.releaseOutputBuffer(outIndex, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                    if (out.size() >= capBytes()) outputDone = true
                }
            }
            if (rate <= 0 || channels <= 0) return null
            val samples = toShorts(out.toByteArray(), encoding) ?: return null
            return Pcm(samples, rate, channels)
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun bytesPer(encoding: Int): Int = when (encoding) {
        AudioFormat.ENCODING_PCM_8BIT -> 1
        AudioFormat.ENCODING_PCM_FLOAT -> 4
        else -> 2
    }

    /** The decoder's bytes as 16-bit samples, or null for an encoding this does not read. */
    private fun toShorts(bytes: ByteArray, encoding: Int): ShortArray? {
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        return when (encoding) {
            AudioFormat.ENCODING_PCM_16BIT -> ShortArray(bytes.size / 2) { buffer.getShort(it * 2) }
            AudioFormat.ENCODING_PCM_8BIT -> ShortArray(bytes.size) { (((bytes[it].toInt() and 0xFF) - 128) shl 8).toShort() }
            AudioFormat.ENCODING_PCM_FLOAT -> ShortArray(bytes.size / 4) {
                (buffer.getFloat(it * 4).coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort()
            }
            else -> null
        }
    }

    /**
     * Two channels at most, [MAX_RATE] at most, the silence in front cut to
     * [PRE_ROLL_MS], and no longer than [maxSeconds], faded where it was cut.
     */
    private fun tidy(pcm: Pcm, maxSeconds: Int): Pcm {
        var channels = pcm.channels
        var samples = pcm.samples
        var rate = pcm.sampleRate
        if (channels > 2) {
            val frames = samples.size / channels
            val src = samples
            val from = channels
            samples = ShortArray(frames * 2) { src[(it / 2) * from + (it % 2)] }
            channels = 2
        }
        if (rate > MAX_RATE) {
            // Averaged down by a whole factor: crude, but a key sound has
            // nothing up there worth a proper resampler.
            val factor = (rate + MAX_RATE - 1) / MAX_RATE
            val frames = samples.size / channels / factor
            val src = samples
            val ch = channels
            samples = ShortArray(frames * ch) { i ->
                val frame = i / ch
                val channel = i % ch
                var sum = 0
                for (k in 0 until factor) sum += src[((frame * factor + k) * ch) + channel]
                (sum / factor).toShort()
            }
            rate /= factor
        }
        val totalFrames = samples.size / channels
        var first = 0
        while (first < totalFrames && (0 until channels).all { abs(samples[first * channels + it].toInt()) < SILENCE }) first++
        if (first >= totalFrames) return Pcm(ShortArray(0), rate, channels)
        val start = (first - rate * PRE_ROLL_MS / 1000).coerceAtLeast(0)
        val keep = minOf(totalFrames - start, rate * maxSeconds)
        val cut = keep < totalFrames - start
        val trimmed = samples.copyOfRange(start * channels, (start + keep) * channels)
        if (cut) {
            val fade = minOf(keep, rate * FADE_MS / 1000)
            for (f in 0 until fade) {
                val frame = keep - fade + f
                val scale = 1f - (f + 1).toFloat() / fade
                for (c in 0 until channels) {
                    val i = frame * channels + c
                    trimmed[i] = (trimmed[i] * scale).toInt().toShort()
                }
            }
        }
        return Pcm(trimmed, rate, channels)
    }

    /**
     * [pcm] as a 16-bit PCM WAV at [target], every sample scaled by [gain].
     * Past full scale a boosted sample is bent by a soft limiter rather than
     * clipped flat, which would crackle.
     *
     * Written to a sibling and renamed into place, so a reader (the player
     * loading it) sees the old file or the whole new one, never half of it.
     */
    fun writeWav(target: File, pcm: Pcm, gain: Float = 1f) {
        val dataSize = pcm.samples.size * 2
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray(Charsets.ISO_8859_1))
        header.putInt(36 + dataSize)
        header.put("WAVE".toByteArray(Charsets.ISO_8859_1))
        header.put("fmt ".toByteArray(Charsets.ISO_8859_1))
        header.putInt(16)
        header.putShort(1)
        header.putShort(pcm.channels.toShort())
        header.putInt(pcm.sampleRate)
        header.putInt(pcm.sampleRate * pcm.channels * 2)
        header.putShort((pcm.channels * 2).toShort())
        header.putShort(16)
        header.put("data".toByteArray(Charsets.ISO_8859_1))
        header.putInt(dataSize)
        val body = ByteBuffer.allocate(dataSize).order(ByteOrder.LITTLE_ENDIAN)
        if (gain == 1f) {
            pcm.samples.forEach { body.putShort(it) }
        } else {
            pcm.samples.forEach { body.putShort((limit(it * gain / Short.MAX_VALUE) * Short.MAX_VALUE).toInt().toShort()) }
        }
        val dir = target.parentFile ?: throw IOException("no directory for $target")
        dir.mkdirs()
        val tmp = File.createTempFile(target.nameWithoutExtension, ".tmp", dir)
        try {
            tmp.outputStream().use {
                it.write(header.array())
                it.write(body.array())
            }
            if (!tmp.renameTo(target)) {
                tmp.delete()
                throw IOException("could not move $tmp to $target")
            }
        } catch (e: IOException) {
            tmp.delete()
            throw e
        }
    }

    /** Full scale is 1; anything past [KNEE] is bent towards it instead of clipped. */
    private fun limit(x: Float): Float {
        val a = abs(x)
        if (a <= KNEE) return x
        val y = KNEE + (1f - KNEE) * tanh((a - KNEE) / (1f - KNEE))
        return if (x < 0f) -y else y
    }
}
