package com.wasimaster.wmkeyboard.core.emoji

import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.util.zip.DeflaterOutputStream
import java.util.zip.InflaterInputStream

/*
 * How the emoji tables are kept between uses. The keyboard holds them for as
 * long as it runs, and plain typing asks one question of them, "which emoji
 * does this word name", so they are bytes rather than tens of thousands of
 * strings: about 375 KB for what took 1.5 MB of heap with the English pack
 * merged in (ART object sizes modelled on a desktop JVM, 2026-12-28).
 */

/** Orders UTF-8 runs byte by byte, as code points; negative when the first comes first. */
private fun compareRuns(a: ByteArray, aFrom: Int, aLength: Int, b: ByteArray, bFrom: Int, bLength: Int): Int {
    val shared = minOf(aLength, bLength)
    for (i in 0 until shared) {
        val difference = (a[aFrom + i].toInt() and 0xFF) - (b[bFrom + i].toInt() and 0xFF)
        if (difference != 0) return difference
    }
    return aLength - bLength
}

/** The order [PackedWords] and [PackedStrings.indexOf] search by. */
private val BY_BYTES = Comparator<ByteArray> { a, b -> compareRuns(a, 0, a.size, b, 0, b.size) }

/** A list of strings as one run of UTF-8, each string made again when it is asked for. */
internal class PackedStrings private constructor(
    private val bytes: ByteArray,
    /** String `i` is `bytes[start[i] until start[i + 1]]`. */
    private val start: IntArray,
) {
    val size: Int get() = start.size - 1

    operator fun get(i: Int): String = String(bytes, start[i], start[i + 1] - start[i], Charsets.UTF_8)

    fun toList(): List<String> = List(size) { get(it) }

    /** Where [string] is, or -1. Only for a list made by [ofSorted]. */
    fun indexOf(string: String): Int {
        val query = string.toByteArray()
        var low = 0
        var high = size - 1
        while (low <= high) {
            val mid = (low + high) ushr 1
            val order = compareRuns(bytes, start[mid], start[mid + 1] - start[mid], query, 0, query.size)
            when {
                order < 0 -> low = mid + 1
                order > 0 -> high = mid - 1
                else -> return mid
            }
        }
        return -1
    }

    fun sameAs(other: PackedStrings): Boolean = start.contentEquals(other.start) && bytes.contentEquals(other.bytes)

    fun writeTo(out: DataOutputStream) {
        out.writeInt(size)
        for (i in 0 until size) out.writeInt(start[i + 1] - start[i])
        out.write(bytes)
    }

    companion object {
        val EMPTY = PackedStrings(ByteArray(0), IntArray(1))

        fun of(strings: List<String>): PackedStrings = ofBytes(strings.map { it.toByteArray() })

        /** [strings] in the order [indexOf] needs, whatever order they come in. */
        fun ofSorted(strings: Collection<String>): PackedStrings =
            ofBytes(strings.map { it.toByteArray() }.sortedWith(BY_BYTES))

        private fun ofBytes(runs: List<ByteArray>): PackedStrings {
            val start = IntArray(runs.size + 1)
            for ((i, run) in runs.withIndex()) start[i + 1] = start[i] + run.size
            val bytes = ByteArray(start[runs.size])
            for ((i, run) in runs.withIndex()) run.copyInto(bytes, start[i])
            return PackedStrings(bytes, start)
        }

        fun readFrom(input: DataInputStream): PackedStrings {
            val start = IntArray(input.readInt() + 1)
            for (i in 1 until start.size) start[i] = start[i - 1] + input.readInt()
            val bytes = ByteArray(start[start.size - 1])
            input.readFully(bytes)
            return PackedStrings(bytes, start)
        }
    }
}

/**
 * Words, each with the numbers filed under it: sorted, each spelled by what
 * it does not share with the word before, in blocks of [BLOCK] whose first
 * word is whole. A lookup is a binary search of the blocks and a read of one.
 */
internal class PackedWords private constructor(
    private val bytes: ByteArray,
    /** Where each block starts in [bytes]. */
    private val blocks: IntArray,
    val size: Int,
) {

    /** Reads words off [bytes] one after another; [length] bytes of [word] are the one it is on. */
    private class Reader(private val bytes: ByteArray, var at: Int) {
        var word = ByteArray(FIRST_WORD_BYTES)
        var length = 0

        val atEnd: Boolean get() = at >= bytes.size

        fun nextWord() {
            val shared = number()
            val rest = number()
            length = shared + rest
            if (length > word.size) word = word.copyOf(length * 2)
            bytes.copyInto(word, shared, at, at + rest)
            at += rest
        }

        fun numbers(): IntArray = IntArray(number()) { number() }

        fun skipNumbers() {
            repeat(number()) { number() }
        }

        /** Seven bits a byte, the low ones first; the top bit says another follows. */
        private fun number(): Int {
            var value = 0
            var shift = 0
            while (true) {
                val byte = bytes[at++].toInt()
                value = value or ((byte and 0x7F) shl shift)
                if (byte >= 0) return value
                shift += 7
            }
        }
    }

    operator fun contains(word: String): Boolean = find(word) != null

    /** What is filed under exactly [word], in the order it was filed, or null when it is not here. */
    fun find(word: String): IntArray? {
        if (size == 0) return null
        val query = word.toByteArray()
        val reader = Reader(bytes, blocks[blockOf(query)])
        // A block's first word is never past the query, bar the very first's,
        // so the search ends in this block: at a word past the query, or at
        // the head of the next one.
        while (!reader.atEnd) {
            reader.nextWord()
            val order = compareRuns(reader.word, 0, reader.length, query, 0, query.size)
            if (order == 0) return reader.numbers()
            if (order > 0) return null
            reader.skipNumbers()
        }
        return null
    }

    /** Every word starting with [prefix], in code point order, with what is filed under it. */
    fun forEachWithPrefix(prefix: String, action: (String, IntArray) -> Unit) {
        if (size == 0) return
        val query = prefix.toByteArray()
        val reader = Reader(bytes, blocks[blockOf(query)])
        while (!reader.atEnd) {
            reader.nextWord()
            val shared = minOf(reader.length, query.size)
            val order = compareRuns(reader.word, 0, shared, query, 0, query.size)
            if (order > 0) return
            if (order == 0) {
                action(String(reader.word, 0, reader.length, Charsets.UTF_8), reader.numbers())
            } else {
                reader.skipNumbers()
            }
        }
    }

    /** The last block whose first word is not past [query], or the first block. */
    private fun blockOf(query: ByteArray): Int {
        val head = Reader(bytes, 0)
        var low = 0
        var high = blocks.size - 1
        while (low < high) {
            val mid = (low + high + 1) ushr 1
            head.at = blocks[mid]
            head.nextWord()
            if (compareRuns(head.word, 0, head.length, query, 0, query.size) <= 0) low = mid else high = mid - 1
        }
        return low
    }

    companion object {
        private const val BLOCK = 16

        /** Room for nearly every word; [Reader] grows it for the rest. */
        private const val FIRST_WORD_BYTES = 64

        val EMPTY = PackedWords(ByteArray(0), IntArray(0), 0)

        fun of(words: Map<String, IntArray>): PackedWords {
            val sorted = words.entries.map { it.key.toByteArray() to it.value }.sortedWith(compareBy(BY_BYTES) { it.first })
            val out = ByteArrayOutputStream()
            val blocks = IntArray((sorted.size + BLOCK - 1) / BLOCK)
            var previous = ByteArray(0)
            for ((i, entry) in sorted.withIndex()) {
                val (word, numbers) = entry
                if (i % BLOCK == 0) {
                    blocks[i / BLOCK] = out.size()
                    previous = ByteArray(0)
                }
                var shared = 0
                while (shared < previous.size && shared < word.size && previous[shared] == word[shared]) shared++
                out.number(shared)
                out.number(word.size - shared)
                out.write(word, shared, word.size - shared)
                out.number(numbers.size)
                for (number in numbers) out.number(number)
                previous = word
            }
            return PackedWords(out.toByteArray(), blocks, sorted.size)
        }

        private fun ByteArrayOutputStream.number(value: Int) {
            var rest = value
            while (rest > 0x7F) {
                write((rest and 0x7F) or 0x80)
                rest = rest ushr 7
            }
            write(rest)
        }
    }
}

/** Gives each distinct string its place in [list], in the order they first come. */
internal class StringNumbers {
    private val numbers = HashMap<String, Int>()
    val list = ArrayList<String>()

    fun of(string: String): Int = numbers.getOrPut(string) {
        list.add(string)
        list.size - 1
    }
}

/**
 * A table kept deflated and decoded when something asks it a question, for
 * the ones only a long press or a skin tone needs. [release] drops the
 * decoded copy; whoever is reading it keeps it, and the next question makes
 * another. Safe from any thread.
 */
internal class StoredTable<T : Any>(write: (DataOutputStream) -> Unit, private val read: (DataInputStream) -> T) {

    private val stored: ByteArray =
        ByteArrayOutputStream().also { bytes -> DataOutputStream(DeflaterOutputStream(bytes)).use(write) }.toByteArray()

    @Volatile
    private var decoded: T? = null

    fun get(): T = decoded ?: synchronized(this) {
        decoded ?: DataInputStream(InflaterInputStream(stored.inputStream()).buffered()).use(read).also { decoded = it }
    }

    val isDecoded: Boolean get() = decoded != null

    fun release() {
        decoded = null
    }

    /** Whether both hold the same table; compares what is stored, so neither is decoded. */
    fun sameAs(other: StoredTable<T>): Boolean = stored.contentEquals(other.stored)
}
