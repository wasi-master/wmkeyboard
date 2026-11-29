package com.wasimaster.wmkeyboard.core.tools.zim

import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/**
 * An xz decompressor, decode side only, in plain Kotlin.
 *
 * ZIM files made before about 2021 compress their articles with it; newer
 * ones use zstd. Written from the public domain descriptions of the `.xz`
 * container and of LZMA. Only the one filter xz uses by itself, LZMA2, is
 * read: the branch filters are for machine code. The checksums are skipped,
 * not verified.
 *
 * Every byte of the output stays in one buffer that grows as it comes, with
 * the caller's limit as its ceiling. The dictionary size a stream names is
 * therefore never allocated, and a ZIM file's streams name 64 MB for a
 * cluster of one.
 */
internal object Xz {

    private val MAGIC = byteArrayOf(0xFD.toByte(), '7'.code.toByte(), 'z'.code.toByte(), 'X'.code.toByte(), 'Z'.code.toByte(), 0)
    private const val LZMA2 = 0x21L
    private const val FIRST_BUFFER = 256 * 1024

    /** The bytes of check after a block, by the stream's check type. */
    private val CHECK_SIZES = intArrayOf(0, 4, 4, 4, 8, 8, 8, 16, 16, 16, 32, 32, 32, 64, 64, 64)

    /**
     * Inflates the one stream [input] starts with into [output], and stops at
     * the end of its last block: the index and whatever follows are not read.
     * Each LZMA2 chunk reaches [output] as it is decoded, so an output that
     * has all it wants can stop it there by throwing.
     *
     * Throws [IOException] on corrupt data, or once more than [maxOutput]
     * bytes would come out.
     */
    fun decompressStream(input: InputStream, output: OutputStream, maxOutput: Int) {
        try {
            val source = Source(input)
            val header = source.bytes(12)
            if (!MAGIC.indices.all { header[it] == MAGIC[it] } || header[6].toInt() != 0) {
                throw IOException("Not an xz stream")
            }
            val checkSize = CHECK_SIZES[header[7].toInt() and 0xF]
            val decoder = Lzma2(source, output, maxOutput)
            while (blockHeader(source)) {
                source.count = 0
                decoder.block()
                source.bytes(((4 - source.count % 4) % 4).toInt())
                source.bytes(checkSize)
            }
        } catch (e: IndexOutOfBoundsException) {
            throw IOException("Corrupt xz data", e)
        }
    }

    /** Reads a block header; false at the index, which comes after the last block. */
    private fun blockHeader(source: Source): Boolean {
        val sizeByte = source.byte()
        if (sizeByte == 0) return false
        val header = Source(source.bytes((sizeByte + 1) * 4 - 1).inputStream())
        val flags = header.byte()
        if (flags and 3 != 0 || flags and 0x3C != 0) throw IOException("xz filters are not supported")
        if (flags and 0x40 != 0) header.variableLong()
        if (flags and 0x80 != 0) header.variableLong()
        if (header.variableLong() != LZMA2 || header.variableLong() != 1L) {
            throw IOException("xz filters are not supported")
        }
        return true
    }

    private class Source(private val input: InputStream) {
        var count = 0L

        fun byte(): Int {
            val b = input.read()
            if (b < 0) throw IOException("Truncated xz data")
            count++
            return b
        }

        fun bytes(n: Int): ByteArray = ByteArray(n).also { fill(it, 0, n) }

        fun fill(into: ByteArray, at: Int, n: Int) {
            var read = 0
            while (read < n) {
                val r = input.read(into, at + read, n - read)
                if (r < 0) throw IOException("Truncated xz data")
                read += r
            }
            count += n
        }

        fun uint16(): Int = (byte() shl 8) or byte()

        fun variableLong(): Long {
            var value = 0L
            for (shift in 0 until 63 step 7) {
                val b = byte()
                value = value or ((b and 0x7F).toLong() shl shift)
                if (b and 0x80 == 0) return value
            }
            throw IOException("Corrupt xz number")
        }
    }

    /** The LZMA2 chunks of a block, and the LZMA decoder inside them. */
    private class Lzma2(private val source: Source, private val output: OutputStream, private val maxOutput: Int) {
        private var out = ByteArray(minOf(FIRST_BUFFER, maxOf(maxOutput, 1)))
        private var pos = 0

        /** Where the dictionary starts: no match reaches back past it. */
        private var dictionary = 0
        private var needsDictionary = true
        private var needsState = true
        private var needsProperties = true

        private val packed = ByteArray(1 shl 16)
        private var packedPos = 0
        private var packedEnd = 0
        private var range = 0
        private var code = 0

        private var lc = 0
        private var lpMask = 0
        private var pbMask = 0
        private var state = 0
        private var rep0 = 0
        private var rep1 = 0
        private var rep2 = 0
        private var rep3 = 0

        private var literals = ShortArray(0)
        private val isMatch = ShortArray(STATES shl 4)
        private val isRep = ShortArray(STATES)
        private val isRepG0 = ShortArray(STATES)
        private val isRepG1 = ShortArray(STATES)
        private val isRepG2 = ShortArray(STATES)
        private val isRep0Long = ShortArray(STATES shl 4)
        private val slots = Array(4) { ShortArray(64) }
        private val distances = ShortArray(115)
        private val align = ShortArray(16)
        private val matchLength = Lengths()
        private val repLength = Lengths()

        private class Lengths {
            val choice = ShortArray(2)
            val low = Array(16) { ShortArray(8) }
            val mid = Array(16) { ShortArray(8) }
            val high = ShortArray(256)

            fun reset() {
                choice.fill(HALF)
                low.forEach { it.fill(HALF) }
                mid.forEach { it.fill(HALF) }
                high.fill(HALF)
            }
        }

        fun block() {
            needsDictionary = true
            needsProperties = true
            while (true) {
                val control = source.byte()
                if (control == 0) return
                val start = pos
                if (control >= 0x80) lzmaChunk(control) else rawChunk(control)
                output.write(out, start, pos - start)
            }
        }

        private fun rawChunk(control: Int) {
            if (control > 2) throw IOException("Corrupt xz chunk")
            if (control == 1) resetDictionary() else if (needsDictionary) throw IOException("Corrupt xz chunk")
            val size = source.uint16() + 1
            room(size)
            source.fill(out, pos, size)
            pos += size
            needsState = true
        }

        private fun lzmaChunk(control: Int) {
            val size = ((control and 0x1F) shl 16) + source.uint16() + 1
            val packedSize = source.uint16() + 1
            val reset = (control ushr 5) and 3
            if (reset == 3) resetDictionary() else if (needsDictionary) throw IOException("Corrupt xz chunk")
            if (reset >= 2) properties(source.byte()) else if (needsProperties) throw IOException("Corrupt xz chunk")
            if (reset >= 1) resetState() else if (needsState) throw IOException("Corrupt xz chunk")
            room(size)
            source.fill(packed, 0, packedSize)
            packedPos = 0
            packedEnd = packedSize
            decode(pos + size)
            if (packedPos != packedEnd) throw IOException("Corrupt xz chunk")
        }

        private fun resetDictionary() {
            dictionary = pos
            needsDictionary = false
            needsState = true
        }

        private fun properties(value: Int) {
            if (value >= 9 * 5 * 5) throw IOException("Corrupt xz properties")
            lc = value % 9
            val lp = value / 9 % 5
            val pb = value / 45
            if (lc + lp > 4) throw IOException("Corrupt xz properties")
            lpMask = (1 shl lp) - 1
            pbMask = (1 shl pb) - 1
            val size = 0x300 shl (lc + lp)
            if (literals.size != size) literals = ShortArray(size)
            needsProperties = false
        }

        private fun resetState() {
            state = 0
            rep0 = 0
            rep1 = 0
            rep2 = 0
            rep3 = 0
            literals.fill(HALF)
            for (table in arrayOf(isMatch, isRep, isRepG0, isRepG1, isRepG2, isRep0Long, distances, align)) {
                table.fill(HALF)
            }
            slots.forEach { it.fill(HALF) }
            matchLength.reset()
            repLength.reset()
            needsState = false
        }

        private fun room(size: Int) {
            val need = pos.toLong() + size
            if (need > maxOutput) throw IOException("xz output past the limit")
            if (need > out.size) out = out.copyOf(minOf(maxOutput.toLong(), maxOf(need, out.size * 2L)).toInt())
        }

        // ------------------------------------------------- range decoder

        private fun nextPacked(): Int {
            if (packedPos >= packedEnd) throw IOException("Corrupt xz chunk")
            return packed[packedPos++].toInt() and 0xFF
        }

        private fun normalize() {
            if (range ushr 24 == 0) {
                range = range shl 8
                code = (code shl 8) or nextPacked()
            }
        }

        private fun bit(probs: ShortArray, index: Int): Int {
            val prob = probs[index].toInt()
            val bound = (range ushr 11) * prob
            val bit: Int
            if (code xor Int.MIN_VALUE < bound xor Int.MIN_VALUE) {
                range = bound
                probs[index] = (prob + ((2048 - prob) ushr 5)).toShort()
                bit = 0
            } else {
                range -= bound
                code -= bound
                probs[index] = (prob - (prob ushr 5)).toShort()
                bit = 1
            }
            normalize()
            return bit
        }

        private fun directBits(count: Int): Int {
            var value = 0
            repeat(count) {
                range = range ushr 1
                val under = code xor Int.MIN_VALUE < range xor Int.MIN_VALUE
                if (!under) code -= range
                value = (value shl 1) or if (under) 0 else 1
                normalize()
            }
            return value
        }

        private fun tree(probs: ShortArray, bits: Int): Int {
            var m = 1
            repeat(bits) { m = (m shl 1) or bit(probs, m) }
            return m - (1 shl bits)
        }

        private fun reverseTree(probs: ShortArray, base: Int, bits: Int): Int {
            var m = 1
            var value = 0
            for (i in 0 until bits) {
                val b = bit(probs, base + m)
                m = (m shl 1) or b
                value = value or (b shl i)
            }
            return value
        }

        private fun length(lengths: Lengths, posState: Int): Int = when {
            bit(lengths.choice, 0) == 0 -> 2 + tree(lengths.low[posState], 3)
            bit(lengths.choice, 1) == 0 -> 10 + tree(lengths.mid[posState], 3)
            else -> 18 + tree(lengths.high, 8)
        }

        private fun distance(length: Int): Int {
            val slot = tree(slots[minOf(length - 2, 3)], 6)
            if (slot < 4) return slot
            val bits = (slot ushr 1) - 1
            val base = (2 or (slot and 1)) shl bits
            return if (slot < 14) {
                base + reverseTree(distances, base - slot, bits)
            } else {
                base + (directBits(bits - 4) shl 4) + reverseTree(align, 0, 4)
            }
        }

        // -------------------------------------------------------- decode

        private fun decode(end: Int) {
            if (nextPacked() != 0) throw IOException("Corrupt xz chunk")
            code = 0
            repeat(4) { code = (code shl 8) or nextPacked() }
            range = -1
            while (pos < end) {
                val at = pos - dictionary
                val posState = at and pbMask
                if (bit(isMatch, (state shl 4) + posState) == 0) {
                    literal(at)
                    continue
                }
                copy(if (bit(isRep, state) == 0) match(posState) else repeated(posState), end)
            }
        }

        /** A match at a new distance, left in [rep0]; returns its length. */
        private fun match(posState: Int): Int {
            rep3 = rep2
            rep2 = rep1
            rep1 = rep0
            val length = length(matchLength, posState)
            rep0 = distance(length)
            state = if (state < 7) 7 else 10
            return length
        }

        /** A match at one of the last four distances, moved to [rep0]; returns its length. */
        private fun repeated(posState: Int): Int {
            if (bit(isRepG0, state) == 0) {
                if (bit(isRep0Long, (state shl 4) + posState) == 0) {
                    state = if (state < 7) 9 else 11
                    return 1
                }
            } else {
                val distance: Int
                if (bit(isRepG1, state) == 0) {
                    distance = rep1
                } else {
                    if (bit(isRepG2, state) == 0) {
                        distance = rep2
                    } else {
                        distance = rep3
                        rep3 = rep2
                    }
                    rep2 = rep1
                }
                rep1 = rep0
                rep0 = distance
            }
            val length = length(repLength, posState)
            state = if (state < 7) 8 else 11
            return length
        }

        private fun literal(at: Int) {
            val previous = if (at == 0) 0 else out[pos - 1].toInt() and 0xFF
            val base = 0x300 * (((at and lpMask) shl lc) + (previous ushr (8 - lc)))
            var symbol = 1
            if (state >= 7) {
                if (rep0 < 0 || rep0 >= at) throw IOException("Corrupt xz distance")
                var match = out[pos - rep0 - 1].toInt() and 0xFF
                while (symbol < 0x100) {
                    val matchBit = (match ushr 7) and 1
                    match = match shl 1
                    val b = bit(literals, base + ((1 + matchBit) shl 8) + symbol)
                    symbol = (symbol shl 1) or b
                    if (matchBit != b) break
                }
            }
            while (symbol < 0x100) symbol = (symbol shl 1) or bit(literals, base + symbol)
            out[pos++] = symbol.toByte()
            state = when {
                state < 4 -> 0
                state < 10 -> state - 3
                else -> state - 6
            }
        }

        private fun copy(length: Int, end: Int) {
            if (rep0 < 0 || rep0 >= pos - dictionary || length > end - pos) throw IOException("Corrupt xz match")
            var from = pos - rep0 - 1
            repeat(length) { out[pos++] = out[from++] }
        }
    }

    private const val STATES = 12
    private const val HALF: Short = 1024
}
