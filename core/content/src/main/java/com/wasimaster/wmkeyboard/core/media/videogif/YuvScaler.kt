package com.wasimaster.wmkeyboard.core.media.videogif

import java.nio.ByteBuffer

/** One plane of a decoded frame, as Android's decoders give it. */
class YuvPlane(val data: ByteBuffer, val rowStride: Int, val pixelStride: Int)

/**
 * A decoded frame: full-size [y], and [u] and [v] at half its width and
 * height. The picture is [width] by [height] from ([left], [top]) of the
 * planes, which can be larger than it. [twoBytes] is 10-bit video (P010): two
 * bytes a sample, low byte first. Its high byte is the sample in 8 bits, and
 * that is all a GIF has use for.
 */
class YuvFrame(
    val y: YuvPlane,
    val u: YuvPlane,
    val v: YuvPlane,
    val left: Int,
    val top: Int,
    val width: Int,
    val height: Int,
    val twoBytes: Boolean,
)

/**
 * Draws decoded frames as [width] by [height] pictures, turned [rotation]
 * degrees clockwise (0, 90, 180 or 270) the way the video asks to be.
 *
 * Each pixel is the average of the part of the frame it covers, worked out
 * straight from the planes. So there is never a full-size picture in memory:
 * this keeps three small planes and one row, whatever the video's size.
 */
class YuvScaler(width: Int, height: Int, rotation: Int) {

    // The size before turning, and where its pixels go in the turned picture.
    private val across: Int
    private val down: Int
    private val first: Int
    private val stepAcross: Int
    private val stepDown: Int

    init {
        val sideways = rotation == 90 || rotation == 270
        across = if (sideways) height else width
        down = if (sideways) width else height
        when (rotation) {
            90 -> {
                first = width - 1
                stepAcross = width
                stepDown = -1
            }
            180 -> {
                first = width * height - 1
                stepAcross = -1
                stepDown = -width
            }
            270 -> {
                first = width * (height - 1)
                stepAcross = -width
                stepDown = 1
            }
            else -> {
                first = 0
                stepAcross = 1
                stepDown = width
            }
        }
    }

    private val luma = ByteArray(across * down)
    private val blue = ByteArray(across * down)
    private val red = ByteArray(across * down)
    private val sums = IntArray(across)
    private val starts = IntArray(across)
    private val ends = IntArray(across)
    private var row = ByteArray(0)
    private var converter: YuvToArgb? = null

    /** Draws [frame], whose colours are [color], into [out], a whole picture of ARGB pixels. */
    fun draw(frame: YuvFrame, color: VideoColor, out: IntArray) {
        require(out.size == across * down) { "a picture of ${out.size} pixels for ${across * down}" }
        require(frame.width > 0 && frame.height > 0) { "a frame of ${frame.width} x ${frame.height}" }
        val offset = if (frame.twoBytes) 1 else 0
        shrink(frame.y, frame.left, frame.top, frame.width, frame.height, offset, luma)
        val halfWidth = (frame.width + 1) / 2
        val halfHeight = (frame.height + 1) / 2
        shrink(frame.u, frame.left / 2, frame.top / 2, halfWidth, halfHeight, offset, blue)
        shrink(frame.v, frame.left / 2, frame.top / 2, halfWidth, halfHeight, offset, red)

        val convert = converter?.takeIf { it.color == color } ?: YuvToArgb(color).also { converter = it }
        var from = 0
        for (y in 0 until down) {
            var to = first + y * stepDown
            for (x in 0 until across) {
                out[to] = convert.convert(luma[from].toInt() and 0xFF, blue[from].toInt() and 0xFF, red[from].toInt() and 0xFF)
                from++
                to += stepAcross
            }
        }
    }

    /** Averages [plane]'s [width] by [height] samples from ([left], [top]) down to the size this draws, into [into]. */
    private fun shrink(plane: YuvPlane, left: Int, top: Int, width: Int, height: Int, offset: Int, into: ByteArray) {
        for (x in 0 until across) {
            starts[x] = edge(x, width, across) * plane.pixelStride
            ends[x] = maxOf(edge(x, width, across) + 1, edge(x + 1, width, across)) * plane.pixelStride
        }
        val data = plane.data.duplicate()
        val origin = data.position() + top * plane.rowStride + left * plane.pixelStride + offset
        val span = (width - 1) * plane.pixelStride + 1
        if (row.size < span) row = ByteArray(span)
        for (y in 0 until down) {
            val from = edge(y, height, down)
            val until = maxOf(from + 1, edge(y + 1, height, down))
            sums.fill(0)
            for (line in from until until) {
                val start = origin + line * plane.rowStride
                // A whole row at a time: a call for each byte is many times slower. The
                // last row of a plane can stop short, and then keeps the row above's end.
                val count = minOf(span, data.limit() - start)
                if (count > 0) {
                    data.position(start)
                    data.get(row, 0, count)
                }
                addRow(plane.pixelStride)
            }
            for (x in 0 until across) {
                val samples = (ends[x] - starts[x]) / plane.pixelStride * (until - from)
                into[y * across + x] = ((sums[x] + samples / 2) / samples).toByte()
            }
        }
    }

    private fun addRow(step: Int) {
        for (x in 0 until across) {
            var sum = 0
            var at = starts[x]
            while (at < ends[x]) {
                sum += row[at].toInt() and 0xFF
                at += step
            }
            sums[x] += sum
        }
    }

    /** Where the [index]th of [parts] equal parts of [size] samples starts. */
    private fun edge(index: Int, size: Int, parts: Int): Int = (index.toLong() * size / parts).toInt()
}
