package com.wasimaster.wmkeyboard.core.media.videogif

import android.media.MediaFormat
import kotlin.math.exp
import kotlin.math.pow

/**
 * How a video's YUV turns into colours: its matrix, its range and, for HDR
 * video, its brightness curve.
 */
data class VideoColor(val matrix: Matrix, val fullRange: Boolean, val curve: Curve) {

    /** A colour standard, by the share of red and of blue in its brightness. */
    enum class Matrix(val red: Double, val blue: Double) {
        BT601(0.299, 0.114),
        BT709(0.2126, 0.0722),
        BT2020(0.2627, 0.0593),
    }

    /** [SDR] is shown as it is. The two HDR curves are brought down to it ([HdrToSdr]). */
    enum class Curve { SDR, PQ, HLG }

    companion object {
        private const val SD_LONG = 720
        private const val SD_SHORT = 576

        /**
         * From [MediaFormat]'s `color-standard`, `color-range` and
         * `color-transfer` values, each null when the video does not say.
         * Then it is limited range, SDR, and BT.601 up to the size of
         * standard definition, BT.709 above it. HDR that names no standard is
         * BT.2020, the only one it is made in.
         */
        fun of(standard: Int?, range: Int?, transfer: Int?, width: Int, height: Int): VideoColor {
            val curve = when (transfer) {
                MediaFormat.COLOR_TRANSFER_ST2084 -> Curve.PQ
                MediaFormat.COLOR_TRANSFER_HLG -> Curve.HLG
                else -> Curve.SDR
            }
            val standardDefinition = maxOf(width, height) <= SD_LONG && minOf(width, height) <= SD_SHORT
            val matrix = when {
                standard == MediaFormat.COLOR_STANDARD_BT709 -> Matrix.BT709
                standard == MediaFormat.COLOR_STANDARD_BT601_PAL -> Matrix.BT601
                standard == MediaFormat.COLOR_STANDARD_BT601_NTSC -> Matrix.BT601
                standard == MediaFormat.COLOR_STANDARD_BT2020 -> Matrix.BT2020
                curve != Curve.SDR -> Matrix.BT2020
                standardDefinition -> Matrix.BT601
                else -> Matrix.BT709
            }
            return VideoColor(matrix, range == MediaFormat.COLOR_RANGE_FULL, curve)
        }
    }
}

/** Turns YUV bytes into ARGB colours, the way [color] says. Not for two threads at once. */
internal class YuvToArgb(val color: VideoColor) {

    private val black = if (color.fullRange) 0 else LIMITED_BLACK
    private val luma: Int
    private val redFromCr: Int
    private val greenFromCb: Int
    private val greenFromCr: Int
    private val blueFromCb: Int
    private val hdr = if (color.curve == VideoColor.Curve.SDR) null else HdrToSdr(color.curve)

    init {
        val red = color.matrix.red
        val blue = color.matrix.blue
        val green = 1 - red - blue
        val chroma = if (color.fullRange) 1.0 else MAX / LIMITED_CHROMA
        luma = fixed(if (color.fullRange) 1.0 else MAX / LIMITED_LUMA)
        redFromCr = fixed(2 * (1 - red) * chroma)
        blueFromCb = fixed(2 * (1 - blue) * chroma)
        greenFromCb = fixed(2 * (1 - blue) * blue / green * chroma)
        greenFromCr = fixed(2 * (1 - red) * red / green * chroma)
    }

    /** The opaque colour of [y], [cb] and [cr], each 0 to 255. */
    fun convert(y: Int, cb: Int, cr: Int): Int {
        val light = luma * (y - black) + HALF
        val u = cb - CENTRE
        val v = cr - CENTRE
        val red = clamp((light + redFromCr * v) shr SHIFT)
        val green = clamp((light - greenFromCb * u - greenFromCr * v) shr SHIFT)
        val blue = clamp((light + blueFromCb * u) shr SHIFT)
        return if (hdr == null) argb(red, green, blue) else hdr.map(red, green, blue)
    }

    private fun fixed(value: Double): Int = Math.round(value * (1 shl SHIFT)).toInt()

    private fun clamp(value: Int): Int = value.coerceIn(0, MAX.toInt())

    private companion object {
        const val SHIFT = 16
        const val HALF = 1 shl (SHIFT - 1)
        const val CENTRE = 128
        const val MAX = 255.0
        const val LIMITED_BLACK = 16
        const val LIMITED_LUMA = 219.0
        const val LIMITED_CHROMA = 224.0
    }
}

private fun argb(red: Int, green: Int, blue: Int): Int = OPAQUE or (red shl 16) or (green shl 8) or blue

private const val OPAQUE = 0xFF shl 24

/**
 * HDR colours as ordinary ones, for a GIF, which has no HDR.
 *
 * The light behind each value is worked out first. An ordinary white is 203
 * nits, as BT.2408 has it, so that becomes 1. Up to [KNEE] everything stays
 * as bright as it was, and what is brighter is eased in under full white, so
 * highlights keep some shape instead of clipping. All three channels are
 * scaled together, which keeps the colour. This is an approximation: a
 * phone's own player can adapt to its screen, and to each scene.
 */
internal class HdrToSdr(private val curve: VideoColor.Curve) {

    /** By a channel's value: for PQ its light with ordinary white as 1, for HLG the scene's light, 0 to 1. */
    private val light = FloatArray(LEVELS) { level ->
        val signal = level / (LEVELS - 1.0)
        (if (curve == VideoColor.Curve.PQ) pqNits(signal) / WHITE_NITS else hlgScene(signal)).toFloat()
    }

    /** sRGB values, by light from 0 to 1. */
    private val encoded = IntArray(STEPS + 1) { step ->
        val value = step.toDouble() / STEPS
        val srgb = if (value <= 0.0031308) value * 12.92 else 1.055 * value.pow(1 / 2.4) - 0.055
        Math.round(srgb * (LEVELS - 1)).toInt()
    }

    /** The ordinary colour of three HDR channel values, each 0 to 255. */
    fun map(red: Int, green: Int, blue: Int): Int {
        var r = light[red]
        var g = light[green]
        var b = light[blue]
        if (curve == VideoColor.Curve.HLG) {
            // How a 1000-nit screen shows the scene: brighter areas get a little more contrast.
            val scene = 0.2627f * r + 0.6780f * g + 0.0593f * b
            val display = HLG_PEAK * scene.pow(HLG_GAMMA - 1)
            r *= display
            g *= display
            b *= display
        }
        // From BT.2020's wider colours to the ordinary ones. What falls outside them is cut off.
        val red709 = (1.6605f * r - 0.5876f * g - 0.0728f * b).coerceAtLeast(0f)
        val green709 = (-0.1246f * r + 1.1329f * g - 0.0083f * b).coerceAtLeast(0f)
        val blue709 = (-0.0182f * r - 0.1006f * g + 1.1187f * b).coerceAtLeast(0f)
        val brightest = maxOf(red709, green709, blue709)
        val scale = if (brightest > KNEE) ease(brightest) / brightest else 1f
        return argb(encode(red709 * scale), encode(green709 * scale), encode(blue709 * scale))
    }

    private fun ease(value: Float): Float = KNEE + (1 - KNEE) * (1 - exp(-(value - KNEE) / (1 - KNEE)))

    private fun encode(value: Float): Int = encoded[(value * STEPS + 0.5f).toInt().coerceIn(0, STEPS)]

    private companion object {
        const val LEVELS = 256
        const val STEPS = 4095
        const val KNEE = 0.75f
        const val WHITE_NITS = 203.0
        const val HLG_PEAK = (1000 / WHITE_NITS).toFloat()
        const val HLG_GAMMA = 1.2f

        /** The nits a PQ [signal] stands for (SMPTE ST 2084). */
        fun pqNits(signal: Double): Double {
            val root = signal.pow(1 / 78.84375)
            return 10_000 * ((root - 0.8359375).coerceAtLeast(0.0) / (18.8515625 - 18.6875 * root)).pow(1 / 0.1593017578125)
        }

        /** The scene's light for an HLG [signal] (ARIB STD-B67). */
        fun hlgScene(signal: Double): Double =
            if (signal <= 0.5) signal * signal / 3 else (exp((signal - 0.55991073) / 0.17883277) + 0.28466892) / 12
    }
}
