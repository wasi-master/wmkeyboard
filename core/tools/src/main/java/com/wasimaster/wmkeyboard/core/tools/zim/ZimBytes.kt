package com.wasimaster.wmkeyboard.core.tools.zim

import java.io.Closeable
import java.io.IOException
import java.io.InputStream

/** A file read from any place in it: what [ZimFile] needs, and all it needs. */
interface ZimBytes : Closeable {
    val size: Long

    /** Reads up to [length] bytes at [position] into [into]; returns how many, or 0 at the end. */
    fun read(position: Long, into: ByteArray, offset: Int, length: Int): Int
}

/** Something in a ZIM file that cannot be what the format says: the file is cut short, damaged or not one. */
class ZimFormatException(message: String, cause: Throwable? = null) : IOException(message, cause)

/** An article past what the keyboard will hold in memory. */
class ZimTooLargeException(message: String) : IOException(message)

/** The article asked for is not in the file. */
class ZimNotFoundException(message: String) : IOException(message)

/**
 * The small reads of a title search through a cache of [BLOCK]-byte pieces,
 * the most recently used [BLOCKS] of them kept. A search reads four bytes
 * here and forty there, and its first steps are the same places every time.
 */
internal class ZimBlockCache(private val bytes: ZimBytes) {
    private val blocks = object : LinkedHashMap<Long, ByteArray>(BLOCKS * 2, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, ByteArray>): Boolean = size > BLOCKS
    }

    /** Exactly [length] bytes at [position]; a [ZimFormatException] when the file does not have them. */
    fun bytes(position: Long, length: Int): ByteArray {
        val out = ByteArray(length)
        if (available(position, out) < length) throw ZimFormatException("Read past the end of the file")
        return out
    }

    /** Fills [out] from [position] as far as the file goes; returns how much of it that was. */
    fun available(position: Long, out: ByteArray): Int {
        if (position < 0 || position > bytes.size) throw ZimFormatException("Offset outside the file")
        val end = minOf(position + out.size, bytes.size)
        var at = position
        while (at < end) {
            val block = block(at / BLOCK)
            val from = (at % BLOCK).toInt()
            val count = minOf((end - at).toInt(), block.size - from)
            if (count <= 0) break
            System.arraycopy(block, from, out, (at - position).toInt(), count)
            at += count
        }
        return (at - position).toInt()
    }

    fun clear() = blocks.clear()

    private fun block(number: Long): ByteArray = blocks[number] ?: run {
        val start = number * BLOCK
        val buffer = ByteArray(minOf(BLOCK.toLong(), bytes.size - start).toInt())
        var read = 0
        while (read < buffer.size) {
            val r = bytes.read(start + read, buffer, read, buffer.size - read)
            if (r <= 0) break
            read += r
        }
        (if (read == buffer.size) buffer else buffer.copyOf(read)).also { blocks[number] = it }
    }

    private companion object {
        const val BLOCK = 4096
        const val BLOCKS = 192
    }
}

/** The [limit] bytes of [bytes] from [start], as a stream read in larger pieces, past [ZimBlockCache]. */
internal class ZimStream(private val bytes: ZimBytes, start: Long, limit: Long) : InputStream() {
    private var next = start
    private val end = minOf(bytes.size, start + limit)
    private val buffer = ByteArray(BUFFER)
    private var at = 0
    private var held = 0

    /** Why the file could not be read, when it could not: not the same thing as what was read being wrong. */
    var failure: IOException? = null
        private set

    override fun read(): Int = if (more()) buffer[at++].toInt() and 0xFF else -1

    override fun read(b: ByteArray, off: Int, len: Int): Int {
        if (len == 0) return 0
        if (!more()) return -1
        val count = minOf(len, held - at)
        System.arraycopy(buffer, at, b, off, count)
        at += count
        return count
    }

    private fun more(): Boolean {
        if (at < held) return true
        val wanted = minOf(BUFFER.toLong(), end - next).toInt()
        if (wanted <= 0) return false
        val read = try {
            bytes.read(next, buffer, 0, wanted)
        } catch (e: IOException) {
            failure = e
            throw e
        }
        if (read <= 0) return false
        next += read
        at = 0
        held = read
        return true
    }

    private companion object {
        const val BUFFER = 32 * 1024
    }
}
