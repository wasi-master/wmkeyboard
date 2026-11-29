package com.wasimaster.wmkeyboard.core.tools.zim

import java.io.ByteArrayOutputStream

/** A file held in memory, with whether it was closed. */
class MemoryBytes(val data: ByteArray) : ZimBytes {
    var closed = false
    override val size: Long get() = data.size.toLong()

    override fun read(position: Long, into: ByteArray, offset: Int, length: Int): Int {
        if (position >= data.size) return 0
        val count = minOf(length, data.size - position.toInt())
        System.arraycopy(data, position.toInt(), into, offset, count)
        return count
    }

    override fun close() {
        closed = true
    }
}

/** Little-endian fields, written in order. */
class Fields : ByteArrayOutputStream() {
    fun u8(value: Int) = apply { write(value) }
    fun u16(value: Int) = apply { repeat(2) { write(value ushr (8 * it)) } }
    fun u32(value: Long) = apply { repeat(4) { write((value ushr (8 * it)).toInt()) } }
    fun u64(value: Long) = apply { repeat(8) { write((value ushr (8 * it)).toInt()) } }
    fun text(value: String) = apply { write(value.toByteArray()); write(0) }
    fun raw(value: ByteArray) = apply { write(value) }
}

/** Builds small ZIM files, well made unless told otherwise. */
class TestZim(
    private val minor: Int = 1,
    private val listing: Listing = Listing.ARTICLES,
    private val compression: Int = PLAIN,
    private val wideOffsets: Boolean = false,
) {
    enum class Listing { HEADER, EVERYTHING, ARTICLES, NONE }

    private class Item(
        val namespace: Char,
        val path: String,
        val title: String,
        val mime: Int,
        val content: ByteArray?,
        val redirect: Pair<Char, String>?,
        val ownCluster: Boolean = false,
    )

    private val items = ArrayList<Item>()
    private val articles = if (minor >= 1) 'C' else 'A'
    private val mimes = listOf("text/html", "image/png", "text/plain", "application/octet-stream+zimlisting")

    /** Changes to where the cluster of the articles says its items are. */
    var clusterOffsets: (LongArray) -> LongArray = { it }

    fun article(path: String, title: String = path.replace('_', ' '), html: String = "<p>About $title.</p>") = apply {
        items += Item(articles, path, if (title == path) "" else title, 0, html.toByteArray(), null)
    }

    fun picture(path: String) = apply {
        items += Item(if (minor >= 1) 'C' else 'I', path, "", 1, byteArrayOf(1, 2, 3), null)
    }

    fun redirect(path: String, to: String, title: String = path.replace('_', ' ')) = apply {
        items += Item(articles, path, title, 0xFFFF, null, articles to to)
    }

    fun note(name: String, value: String) = apply {
        items += Item('M', name, "", 2, value.toByteArray(), null)
    }

    fun build(): ByteArray {
        val all = ArrayList(items)
        val byTitle = compareBy<Item>({ it.namespace })
            .thenComparator { a, b -> bytes(a.title.ifEmpty { a.path }, b.title.ifEmpty { b.path }) }
        val byPath = compareBy<Item>({ it.namespace }).thenComparator { a, b -> bytes(a.path, b.path) }
        val listPath = when (listing) {
            Listing.ARTICLES -> "listing/titleOrdered/v1"
            Listing.EVERYTHING -> "listing/titleOrdered/v0"
            else -> null
        }
        // The list's own entry sorts after the rest and is in neither list by title.
        val sorted = (all + listOfNotNull(listPath?.let { Item('X', it, "", 3, byteArrayOf(), null, ownCluster = true) }))
            .sortedWith(byPath)
        val titleOrder = sorted.filter { it.namespace != 'X' }.sortedWith(byTitle)
        val listed = if (listing == Listing.ARTICLES) titleOrder.filter { it.namespace == 'C' && it.mime == 0 } else titleOrder
        val list = Fields().also { out -> listed.forEach { out.u32(sorted.indexOf(it).toLong()) } }.toByteArray()

        val contents = sorted.filter { it.content != null && !it.ownCluster }
        val clusters = listOf(cluster(contents.map { it.content!! }, compression, changed = true), cluster(listOf(list), PLAIN))

        val mimeList = Fields().also { out -> mimes.forEach { out.text(it) } }.u8(0).toByteArray()
        val entries = sorted.map { item ->
            val out = Fields().u16(item.mime).u8(0).u8(item.namespace.code).u32(0)
            if (item.redirect != null) {
                out.u32(sorted.indexOfFirst { it.namespace == item.redirect.first && it.path == item.redirect.second }.toLong())
            } else {
                out.u32(if (item.ownCluster) 1 else 0).u32(if (item.ownCluster) 0 else contents.indexOf(item).toLong())
            }
            out.text(item.path).text(item.title).toByteArray()
        }

        val entriesAt = HEADER + mimeList.size
        val pathsAt = entriesAt + entries.sumOf { it.size }
        val titlesAt = pathsAt + sorted.size * 8
        val titles = if (listing == Listing.HEADER) list else byteArrayOf()
        val clusterListAt = titlesAt + titles.size
        val clustersAt = clusterListAt + clusters.size * 8
        val checksumAt = clustersAt + clusters.sumOf { it.size }

        val out = Fields()
            .u32(72173914).u16(6).u16(minor).raw(ByteArray(16) { it.toByte() })
            .u32(sorted.size.toLong()).u32(clusters.size.toLong())
            .u64(pathsAt.toLong()).u64(if (listing == Listing.HEADER) titlesAt.toLong() else -1L)
            .u64(clusterListAt.toLong()).u64(HEADER.toLong())
            .u32(0xFFFFFFFFL).u32(0xFFFFFFFFL).u64(checksumAt.toLong())
            .raw(mimeList)
        entries.forEach { out.raw(it) }
        var at = entriesAt.toLong()
        for (entry in entries) {
            out.u64(at)
            at += entry.size
        }
        out.raw(titles)
        at = clustersAt.toLong()
        for (cluster in clusters) {
            out.u64(at)
            at += cluster.size
        }
        clusters.forEach { out.raw(it) }
        return out.raw(ByteArray(16)).toByteArray()
    }

    private fun cluster(blobs: List<ByteArray>, compression: Int, changed: Boolean = false): ByteArray {
        val width = if (wideOffsets) 8 else 4
        var at = (blobs.size + 1) * width.toLong()
        val offsets = LongArray(blobs.size + 1)
        for (i in blobs.indices) {
            offsets[i] = at
            at += blobs[i].size
        }
        offsets[blobs.size] = at
        val inside = Fields()
        val written = if (changed) clusterOffsets(offsets) else offsets
        written.forEach { if (wideOffsets) inside.u64(it) else inside.u32(it) }
        blobs.forEach { inside.raw(it) }
        val packed = when (compression) {
            ZSTD -> zstd(inside.toByteArray())
            XZ -> xz(inside.toByteArray())
            else -> inside.toByteArray()
        }
        return byteArrayOf((compression or if (wideOffsets) 0x10 else 0).toByte()) + packed
    }

    companion object {
        const val HEADER = 80
        const val PLAIN = 1
        const val XZ = 4
        const val ZSTD = 5

        /** Where a built file's header keeps its fields. */
        const val ENTRY_COUNT_AT = 24
        const val PATHS_AT = 32
        const val TITLES_AT = 40
        const val CLUSTERS_AT = 48
        const val TYPES_AT = 56

        fun open(data: ByteArray): ZimFile = ZimFile.open(MemoryBytes(data))

        fun u64(data: ByteArray, at: Int): Long = (0 until 8).sumOf { (data[at + it].toLong() and 0xFF) shl (8 * it) }

        fun put(data: ByteArray, at: Int, value: ByteArray) = value.copyInto(data, at)

        /** A zstd frame that names no size and stores [data] as it is, after a 128 MB window. */
        fun zstd(data: ByteArray): ByteArray {
            val out = Fields().u32(0xFD2FB528L).u8(0).u8((27 - 10) shl 3)
            val blocks = data.asList().chunked(100_000)
            blocks.forEachIndexed { index, block ->
                val header = (block.size shl 3) or if (index == blocks.lastIndex) 1 else 0
                out.u16(header).u8(header ushr 16).raw(block.toByteArray())
            }
            return out.toByteArray()
        }

        /** An xz stream that stores [data] as it is. */
        fun xz(data: ByteArray): ByteArray {
            val out = Fields().raw(byteArrayOf(0xFD.toByte(), 0x37, 0x7A, 0x58, 0x5A, 0)).u8(0).u8(0).u32(0)
            out.u8(2).u8(0).u8(0x21).u8(1).u8(40).raw(ByteArray(3)).u32(0)
            data.asList().chunked(60_000).forEachIndexed { index, block ->
                val size = block.size - 1
                out.u8(if (index == 0) 1 else 2).u8(size ushr 8).u8(size and 0xFF).raw(block.toByteArray())
            }
            // The end of the block, up to three bytes of padding, and the start of the index.
            return out.raw(ByteArray(8)).toByteArray()
        }

        private fun bytes(a: String, b: String): Int {
            val left = a.toByteArray()
            val right = b.toByteArray()
            for (i in 0 until minOf(left.size, right.size)) {
                val order = (left[i].toInt() and 0xFF) - (right[i].toInt() and 0xFF)
                if (order != 0) return order
            }
            return left.size - right.size
        }
    }
}
