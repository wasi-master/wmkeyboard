package com.wasimaster.wmkeyboard.core.tools

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.cancellation.CancellationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Many texts in few requests, each translation still matched to its own text (#1592). */
class TranslateBatchesTest {

    private fun translated(text: String) = text.lines().joinToString("\n") { "<$it>" }

    @Test
    fun `texts share a request until it is full, in order`() {
        assertEquals(emptyList<List<Int>>(), TranslateBatches.batches(emptyList()))
        assertEquals(listOf(listOf(0, 1, 2)), TranslateBatches.batches(listOf("a", "b", "c")))
        val long = "x".repeat(TranslateBatches.MAX_CHARS - 10)
        assertEquals(listOf(listOf(0), listOf(1, 2)), TranslateBatches.batches(listOf(long, "twenty characters...", "c")))
        val many = List(TranslateBatches.MAX_TEXTS + 1) { "a" }
        assertEquals(listOf(TranslateBatches.MAX_TEXTS, 1), TranslateBatches.batches(many).map { it.size })
        assertEquals(many.indices.toList(), TranslateBatches.batches(many).flatten())
    }

    @Test
    fun `a script of three bytes a letter fills a request sooner`() {
        val texts = List(6) { "ক".repeat(300) }
        val batches = TranslateBatches.batches(texts)
        assertTrue(batches.all { batch -> batch.sumOf { texts[it].encodeToByteArray().size } <= TranslateBatches.MAX_BYTES })
        assertEquals(listOf(4, 2), batches.map { it.size })
    }

    @Test
    fun `a text too long to share still gets its own request`() {
        val long = "x".repeat(TranslateBatches.MAX_CHARS + 100)
        assertEquals(listOf(listOf(0), listOf(1), listOf(2)), TranslateBatches.batches(listOf("a", long, "b")))
    }

    @Test
    fun `texts of several lines come back as they went`() {
        val joined = TranslateBatches.join(listOf("one\n\n two ", "three"))
        assertEquals("one\ntwo\nthree", joined.text)
        assertEquals(listOf("<one>\n<two>", "<three>"), TranslateBatches.split(joined, translated(joined.text)))
    }

    @Test
    fun `blank lines put between are passed over, a missing line is not`() {
        val joined = TranslateBatches.join(listOf("one", "two"))
        assertEquals(listOf("1", "2"), TranslateBatches.split(joined, "\n1\n\n2\n"))
        assertNull(TranslateBatches.split(joined, "1 2"))
        assertNull(TranslateBatches.split(joined, "1\n2\n3"))
    }

    @Test
    fun `one request does when the lines match`() {
        var asked = 0
        val found = TranslateBatches.matched(listOf("a", "b", "c")) {
            asked++
            translated(it)
        }
        assertEquals(listOf("<a>", "<b>", "<c>"), found)
        assertEquals(1, asked)
        assertEquals(emptyList<String?>(), TranslateBatches.matched(emptyList()) { error("nothing to ask") })
    }

    @Test
    fun `an answer that lost its lines is asked again by halves`() {
        // Runs any two lines together, so each text has to go alone.
        val found = TranslateBatches.matched(listOf("a", "b", "c")) { it.replace("\n", " ").uppercase() }
        assertEquals(listOf("A", "B", "C"), found)
    }

    @Test
    fun `extra requests run out, and what is left has no translation`() {
        var asked = 0
        val spare = TranslateBatches.Spare(left = 3)
        val found = TranslateBatches.matched(List(8) { "text$it" }, spare) {
            asked++
            it.replace("\n", " ")
        }
        assertEquals(1 + 3, asked)
        assertEquals(8, found.size)
        // Never another text's: only what went alone came back.
        found.forEachIndexed { index, text -> assertTrue(text == null || text == "text$index") }
        // The same budget for the next request of the same screen.
        assertEquals(listOf<String?>(null, null), TranslateBatches.matched(listOf("x", "y"), spare) { "one line" })
    }

    @Test
    fun `one text takes any number of lines`() {
        assertEquals(listOf("1\n2"), TranslateBatches.matched(listOf("a")) { " 1\n2 " })
        assertEquals(listOf<String?>(null), TranslateBatches.matched(listOf("a")) { " " })
    }

    @Test
    fun `the first failure is thrown, a later one leaves its texts out`() {
        assertThrows(IOException::class.java) { TranslateBatches.matched(listOf("a", "b")) { throw IOException("down") } }
        val found = TranslateBatches.matched(listOf("a", "b")) { if (it == "b") throw IOException("down") else "only one line" }
        assertEquals(listOf("only one line", null), found)
    }

    @Test
    fun `a cancelled one always stops the rest`() {
        assertThrows(CancellationException::class.java) {
            TranslateBatches.matched(listOf("a", "b")) { if (it == "a") throw CancellationException("stop") else "one line" }
        }
    }

    @Test
    fun `list answers are read in order and refused when one is missing`() {
        assertEquals(
            listOf("Eins", "Zwei"),
            DeepLClient.parseTranslations("""{"translations":[{"detected_source_language":"EN","text":"Eins"},{"text":"Zwei"}]}""", 2),
        )
        assertThrows(TextCountException::class.java) {
            DeepLClient.parseTranslations("""{"translations":[{"text":"Eins"}]}""", 2)
        }
        assertEquals(listOf("uno", "dos"), LibreTranslateClient.parseAll("""{"translatedText":["uno","dos"]}""", 2))
        assertThrows(TextCountException::class.java) { LibreTranslateClient.parseAll("""{"translatedText":"uno"}""", 2) }
        assertEquals(
            listOf("un", "deux"),
            TranslateClient.parseOfficialAll("""{"data":{"translations":[{"translatedText":"un"},{"translatedText":"deux"}]}}""", 2),
        )
        assertThrows(TextCountException::class.java) {
            TranslateClient.parseOfficialAll("""{"data":{"translations":[{"translatedText":"un"}]}}""", 2)
        }
    }

    private class FakeConnection : HttpURLConnection(URL("https://example.com/")) {
        var closed = 0
        override fun connect() = Unit
        override fun usingProxy() = false
        override fun disconnect() {
            closed++
        }
    }

    @Test
    fun `a stop closes what is open and refuses what comes after`() {
        val stop = HttpStop()
        val done = FakeConnection()
        val open = FakeConnection()
        stop.hold(done)
        stop.release(done)
        stop.hold(open)
        stop.stop()
        assertEquals(0, done.closed)
        assertEquals(1, open.closed)
        assertThrows(IOException::class.java) { stop.hold(FakeConnection()) }
    }

    @Test
    fun `a stop covers its own work only`() {
        val outer = HttpStop()
        val inner = HttpStop()
        assertNull(HttpStop.current.get())
        outer.during {
            assertEquals(outer, HttpStop.current.get())
            inner.during { assertEquals(inner, HttpStop.current.get()) }
            assertEquals(outer, HttpStop.current.get())
        }
        assertNull(HttpStop.current.get())
    }
}
