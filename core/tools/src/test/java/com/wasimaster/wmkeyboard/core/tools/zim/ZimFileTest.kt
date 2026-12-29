package com.wasimaster.wmkeyboard.core.tools.zim

import com.wasimaster.wmkeyboard.core.tools.WikiTopic
import java.io.IOException
import java.util.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ZimFileTest {

    private fun wiki(
        minor: Int = 1,
        listing: TestZim.Listing = TestZim.Listing.ARTICLES,
        compression: Int = TestZim.PLAIN,
        wideOffsets: Boolean = false,
    ) = TestZim(minor, listing, compression, wideOffsets)
        .note("Title", "Small Wikipedia")
        .note("Language", "eng")
        .note("Date", "2026-10-15")
        .note("Name", "wikipedia_en_small")
        .note("Counter", "image/png=1;text/html=6")
        .article("Cat")
        .article("Catalonia")
        .article("IPhone")
        .article("New_York_City")
        .article("New_Zealand")
        .article("Élan", "Élan")
        .picture("Cat.png")
        .redirect("NYC", "New_York_City")
        .redirect("Kitty", "Cat")

    private fun titles(zim: ZimFile, query: String) = zim.search(query, 10).map { it.title }

    @Test
    fun `reads what a file says about itself`() {
        val info = TestZim.open(wiki().build()).info()
        assertEquals("Small Wikipedia", info.title)
        assertEquals("eng", info.language)
        assertEquals("2026-10-15", info.date)
        assertEquals("wikipedia_en_small", info.name)
        assertEquals(6, info.articles)
        assertEquals("000102030405060708090a0b0c0d0e0f", info.uuid)
        assertEquals("", info.license)
    }

    @Test
    fun `finds and opens articles in every layout`() {
        for (listing in TestZim.Listing.entries) {
            for (compression in listOf(TestZim.PLAIN, TestZim.XZ, TestZim.ZSTD)) {
                for (wide in listOf(false, true)) {
                    for (minor in if (listing == TestZim.Listing.HEADER) listOf(0, 1) else listOf(1)) {
                        val label = "$listing $compression $wide $minor"
                        val zim = TestZim.open(wiki(minor, listing, compression, wide).build())
                        assertEquals(label, listOf("Cat", "Catalonia"), titles(zim, "cat"))
                        assertEquals(label, "<p>About New Zealand.</p>", zim.page("New_Zealand").html)
                        assertEquals(label, "Small Wikipedia", zim.info().title)
                        assertEquals(label, minor == 0, zim.linksNameNamespace)
                    }
                }
            }
        }
    }

    @Test
    fun `search takes either case and spaces between words`() {
        val zim = TestZim.open(wiki().build())
        assertEquals(listOf("IPhone"), titles(zim, "iphone"))
        assertEquals(listOf("New York City", "New Zealand"), titles(zim, "NEW "))
        assertEquals(listOf("New York City"), titles(zim, "  new   york "))
        assertEquals(listOf("Élan"), titles(zim, "élan"))
        assertEquals(emptyList<String>(), titles(zim, "dog"))
        assertEquals(emptyList<String>(), titles(zim, "   "))
    }

    @Test
    fun `an article named in full comes first`() {
        val zim = TestZim().article("Use").article("Used").article("Useful").article("US").article("USB")
        val found = TestZim.open(zim.build()).search("us", 4).map { it.title }
        assertEquals("US", found.first())
        assertEquals(4, found.size)
    }

    @Test
    fun `a redirect is shown as the article it leads to`() {
        val zim = TestZim.open(wiki().build())
        assertEquals(ZimFile.Hit("New_York_City", "New York City", "NYC"), zim.search("nyc", 5).single())
        assertEquals("New_York_City", zim.page("NYC").path)
    }

    @Test
    fun `redirects that lead round and round end`() {
        val data = wiki().redirect("Loop_A", "Loop_B").redirect("Loop_B", "Loop_A").build()
        val zim = TestZim.open(data)
        assertEquals(emptyList<String>(), titles(zim, "loop"))
        assertThrows(ZimFormatException::class.java) { zim.page("Loop_A") }
    }

    @Test
    fun `pictures are neither found nor opened`() {
        val zim = TestZim.open(wiki(listing = TestZim.Listing.EVERYTHING).build())
        assertFalse(zim.search("cat", 10).any { it.path == "Cat.png" })
        assertThrows(ZimNotFoundException::class.java) { zim.page("Cat.png") }
        assertThrows(ZimNotFoundException::class.java) { zim.page("Dog") }
    }

    @Test
    fun `a search no one waits for stops`() {
        val zim = TestZim.open(wiki().build())
        assertEquals(emptyList<ZimFile.Hit>(), zim.search("cat", 10) { false })
    }

    @Test
    fun `a search of a long list looks at few entries`() {
        val many = TestZim()
        for (i in 0 until 3000) many.article("Word_%04d".format(i))
        many.article("word_small")
        val bytes = MemoryBytes(many.build())
        val zim = ZimFile.open(bytes)
        val steps = intArrayOf(0)
        val found = zim.search("word 12", 5) {
            steps[0]++
            true
        }
        assertEquals(List(5) { "Word %04d".format(1200 + it) }, found.map { it.title })
        assertTrue("${steps[0]} entries", steps[0] < 800)
    }

    @Test
    fun `what is not a ZIM file is refused and closed`() {
        for (data in listOf(ByteArray(0), ByteArray(79), ByteArray(500), "PK\u0003\u0004".toByteArray() + ByteArray(500))) {
            val bytes = MemoryBytes(data)
            assertThrows(ZimFormatException::class.java) { ZimFile.open(bytes) }
            assertTrue(bytes.closed)
        }
        val version = wiki().build().also { it[4] = 9 }
        assertThrows(ZimFormatException::class.java) { TestZim.open(version) }
    }

    @Test
    fun `a download that stopped early is refused`() {
        val data = wiki().build()
        assertNotNull(TestZim.open(data))
        assertThrows(ZimFormatException::class.java) { TestZim.open(data.copyOf(data.size - 40)) }
        assertThrows(ZimFormatException::class.java) { TestZim.open(data.copyOf(data.size / 2)) }
    }

    @Test
    fun `offsets outside the file are refused`() {
        val good = wiki().build()
        val far = listOf(good.size.toLong(), 1L shl 40, Long.MAX_VALUE, Long.MAX_VALUE - 7, -1L, 0L, 5L)
        for (field in listOf(TestZim.PATHS_AT, TestZim.CLUSTERS_AT, TestZim.TYPES_AT)) {
            for (value in far) {
                val data = good.copyOf().also { TestZim.put(it, field, Fields().u64(value).toByteArray()) }
                assertThrows(ZimFormatException::class.java) { TestZim.open(data) }
            }
        }
        // More entries than the file could hold pointers to.
        val count = good.copyOf().also { TestZim.put(it, TestZim.ENTRY_COUNT_AT, Fields().u32(0xFFFFFFFFL).toByteArray()) }
        assertThrows(ZimFormatException::class.java) { TestZim.open(count) }
        // An entry, then the cluster of the articles, somewhere else.
        for (value in far) {
            val entry = good.copyOf()
            TestZim.put(entry, TestZim.u64(entry, TestZim.PATHS_AT).toInt(), Fields().u64(value).toByteArray())
            assertThrows(IOException::class.java) { TestZim.open(entry).run { search("cat", 5); page("Cat"); page("A") } }
            val cluster = good.copyOf()
            TestZim.put(cluster, TestZim.u64(cluster, TestZim.CLUSTERS_AT).toInt(), Fields().u64(value).toByteArray())
            val zim = TestZim.open(cluster)
            assertThrows(IOException::class.java) { zim.page("Cat") }
            // What the file says about itself is in the same cluster: blank, not a failure.
            assertEquals("", zim.info().title)
        }
    }

    @Test
    fun `a list by title that is no good is passed over`() {
        val data = wiki(listing = TestZim.Listing.HEADER).build()
        for (value in listOf(-1L, 3L, Long.MAX_VALUE, data.size - 4L)) {
            val bad = data.copyOf().also { TestZim.put(it, TestZim.TITLES_AT, Fields().u64(value).toByteArray()) }
            assertEquals(listOf("Cat", "Catalonia"), titles(TestZim.open(bad), "cat"))
        }
    }

    @Test
    fun `items outside their cluster are refused`() {
        // Cat is the first item of its cluster, Cat.png the second and Catalonia the third.
        val wrong = listOf<Pair<String, (LongArray) -> LongArray>>(
            "Cat" to { it.copyOf().also { o -> o[0] = 0 } },
            "Cat" to { it.copyOf().also { o -> o[0] = 3 } },
            "Cat" to { it.copyOf().also { o -> o[0] = 4 } },
            "Cat" to { it.copyOf().also { o -> o[0] = 0xFFFFFFF0L } },
            "Cat" to { it.copyOf().also { o -> o.fill(0xFFFFFFF0L, 1) } },
            "Catalonia" to { it.copyOf().also { o -> o.fill(o.last() + 10, 3) } },
            "Catalonia" to { o -> LongArray(o.size) { if (it == 0) o[0] else o[0] - 1 } },
            "Catalonia" to { o -> LongArray(o.size) { if (it == 0) o[0] else o[o.size - it] } },
        )
        for (compression in listOf(TestZim.XZ, TestZim.ZSTD)) {
            for ((page, change) in wrong) {
                val zim = TestZim.open(wiki(compression = compression).apply { clusterOffsets = change }.build())
                assertThrows(IOException::class.java) { zim.page(page) }
            }
        }
    }

    @Test
    fun `an article too long to hold is refused before it is read`() {
        for (compression in listOf(TestZim.PLAIN, TestZim.ZSTD)) {
            val long = TestZim(compression = compression).article("Long", html = "x".repeat(8 * 1024 * 1024 + 1)).article("Short")
            val zim = TestZim.open(long.build())
            assertThrows(ZimTooLargeException::class.java) { zim.page("Long") }
            assertEquals("<p>About Short.</p>", zim.page("Short").html)
        }
    }

    @Test
    fun `a cluster that swells past the limit is refused`() {
        // A table that puts the first article 40 MB in, and one byte repeated for longer than that.
        val table = Fields().u32(8).u32(8).u32(40L * 1024 * 1024).toByteArray()
        val packed = Fields().u32(0xFD2FB528L).u8(0).u8((27 - 10) shl 3)
        packed.u16(table.size shl 3).u8(0).raw(table)
        repeat(400) {
            val header = (128 * 1024 shl 3) or (1 shl 1)
            packed.u16(header and 0xFFFF).u8(header ushr 16).u8('x'.code)
        }
        val out = java.io.ByteArrayOutputStream()
        assertThrows(IOException::class.java) {
            com.wasimaster.wmkeyboard.core.vocab.Zstd.decompressFrame(
                packed.toByteArray().inputStream(), out, 32L * 1024 * 1024,
            )
        }
        assertTrue(out.size() <= 32 * 1024 * 1024)
    }

    @Test
    fun `entries with no end are refused`() {
        val data = wiki().build()
        // From the entries to the end, not one zero byte to end a path with.
        val entries = TestZim.u64(data, TestZim.u64(data, TestZim.PATHS_AT).toInt()).toInt()
        val paths = TestZim.u64(data, TestZim.PATHS_AT).toInt()
        val bad = data.copyOf().also { it.fill('a'.code.toByte(), entries, paths) }
        assertThrows(IOException::class.java) { TestZim.open(bad).run { page("Cat") } }
    }

    @Test
    fun `no damage does worse than an error`() {
        val random = Random(1589)
        for (compression in listOf(TestZim.PLAIN, TestZim.XZ, TestZim.ZSTD)) {
            for (listing in TestZim.Listing.entries) {
                val good = wiki(listing = listing, compression = compression).build()
                repeat(400) {
                    val bad = good.copyOf(if (random.nextInt(5) == 0) random.nextInt(good.size) else good.size)
                    if (bad.isEmpty()) return@repeat
                    repeat(1 + random.nextInt(6)) {
                        // Half of them in the header, where the offsets are.
                        val at = if (random.nextBoolean()) random.nextInt(minOf(bad.size, 80)) else random.nextInt(bad.size)
                        bad[at] = random.nextInt(256).toByte()
                    }
                    try {
                        val zim = TestZim.open(bad)
                        zim.info()
                        zim.search("cat", 5)
                        zim.search("new", 5)
                        zim.page("New_York_City")
                    } catch (_: IOException) {
                        // What a damaged file is meant to end in.
                    }
                }
            }
        }
    }

    @Test
    fun `an article at random is an article, in every layout`() {
        val all = setOf("Cat", "Catalonia", "IPhone", "New_York_City", "New_Zealand", "Élan")
        val random = kotlin.random.Random(2023)
        for (listing in TestZim.Listing.entries) {
            val zim = TestZim.open(wiki(listing = listing).build())
            val drawn = List(200) { zim.random(random) { true } }.toSet()
            assertEquals("$listing", all, drawn)
            assertEquals("$listing", setOf("Cat"), List(20) { zim.random(random) { it == "Cat" } }.toSet())
            assertNull(zim.random(random) { false })
        }
    }

    private fun library(name: String) = TestZim()
        .note("Name", name)
        .article("Verso")
        .article("Soneto")
        .article("Tratado")
        .article("Categoría:Poesías", html = "<a href=\"./Categor%C3%ADa%3ASonetos\">Sonetos</a> <a href=\"./Verso\">Verso</a> <a href=\"./Ayuda:Uno\">?</a>")
        .article("Categoría:Sonetos", html = "<a href=\"./Soneto\">Soneto</a>")

    @Test
    fun `a topic is drawn from the file's own category pages`() {
        val random = kotlin.random.Random(2023)
        val explore = ZimExplore(TestZim.open(library("wikisource_es_all").build()))
        assertEquals(listOf(WikiTopic.ANY, WikiTopic.POETRY), explore.topics())
        assertEquals(setOf<String?>("Verso", "Soneto"), List(60) { explore.random(WikiTopic.POETRY, random) }.toSet())
        assertEquals(setOf<String?>("Verso", "Soneto", "Tratado"), List(100) { explore.random(WikiTopic.ANY, random) }.toSet())
        assertNull(explore.random(WikiTopic.SCIENCE, random))
    }

    @Test
    fun `a long category is drawn from all its parts`() {
        val zim = library("wikisource_es_all")
        for (part in 1..3) {
            zim.article("Parte_$part")
            zim.article("_categories_partials_/Categoría:Poesías_pages_$part", html = "<a href=\"../Parte_$part\">x</a>")
        }
        val explore = ZimExplore(TestZim.open(zim.build()))
        val random = kotlin.random.Random(2023)
        assertEquals(setOf<String?>("Parte_1", "Parte_2", "Parte_3"), List(100) { explore.random(WikiTopic.POETRY, random) }.toSet())
    }

    @Test
    fun `a file that says nothing of topics is offered none`() {
        for (name in listOf("gutenberg_es_all", "wikisource_en_all", "", "wikisource")) {
            assertEquals(name, listOf(WikiTopic.ANY), ZimExplore(TestZim.open(library(name).build())).topics())
        }
    }

    @Test
    fun `older files say how many pages they have in a note`() {
        val info = TestZim.open(wiki(listing = TestZim.Listing.NONE).build()).info()
        assertEquals(6, info.articles)
        val odd = TestZim(listing = TestZim.Listing.NONE).note("Counter", "text/html=99999999999999999999999").article("Cat").build()
        assertEquals(2, TestZim.open(odd).info().articles)
    }

    @Test
    fun `a link leads to a page of the same file`() {
        fun path(href: String, from: String = "Cat", namespaced: Boolean = false) = ZimArticle.linkPath(from, href, namespaced)
        assertEquals("New_York", path("New_York#History"))
        assertEquals("New_York", path("./New_York?x=1"))
        assertEquals("Élan", path("%C3%89lan"))
        assertEquals("AC/DC", path("AC%2FDC"))
        assertEquals("100%", path("100%"))
        assertEquals("Node.js", path("Node.js"))
        assertEquals("Help:Contents", path("Help:Contents"))
        assertEquals("Sub/Two", path("Two", from = "Sub/One"))
        assertEquals("Two", path("../Two", from = "Sub/One"))
        assertEquals("Two", path("../../../../Two"))
        assertEquals("Dog", path("Dog", namespaced = true))
        assertEquals("Dog", path("../A/Dog", namespaced = true))
        assertNull(path("../I/Dog.html", namespaced = true))
        val outside = listOf(
            "https://example.org/", "//example.org/x", "mailto:a@b.c", "javascript:alert(1)", "#top", "", "Cat", "a.png",
        )
        for (href in outside) {
            assertNull(href, path(href))
        }
    }
}
