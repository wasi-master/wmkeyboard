package com.wasimaster.wmkeyboard.core.snippets

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** `{get:name}` and `{set:name=value}` (#1913). */
class SnippetValuesTest {

    private val values = SnippetValues(null)

    private val context = SnippetStore.Companion.Context(values = values.access)

    private fun expand(text: String) = SnippetStore.expandWithCursor(text, context = context).text

    @Test
    fun `a value is saved once the text is typed, not when it is worked out`() {
        val counter = "{set:n={= {get:n} + 1}}Visit {get:n}"
        assertEquals("Visit 1", expand(counter))
        assertNull(values.value("n"))
        values.commit("Visit 1")
        assertEquals("1", values.value("n"))
        assertEquals("Visit 2", expand(counter))
        // With the space that ended the trigger after it, and in other capitals.
        values.commit("VISIT 2 ")
        assertEquals("2", values.value("N"))
    }

    @Test
    fun `a pattern keeps a running balance, and the last change can be taken back`() {
        values.put("balance", "1000")
        val spent = Snippet(
            id = 1,
            label = "Spent",
            text = "{set:balance={= {get:balance} - \$1}}Left: {get:balance}",
            triggerPattern = "^spent (\\d+)$",
            triggerWords = 2,
        )
        val hit = SnippetIndex.of(listOf(spent)).matchPattern("spent 20", atFieldStart = true, context = context)
        assertEquals("Left: 980", hit?.text)
        values.commit("Left: 980")
        assertEquals("980", values.value("balance"))
        values.undo("Left: 980")
        assertEquals("1000", values.value("balance"))
    }

    @Test
    fun `a value never saved is nothing in the text and 0 in a sum`() {
        assertEquals("[] 2", expand("[{get:missing}] {= {get:missing} + 2}"))
        // Without saved values at all, the tokens still go.
        assertEquals("ab", SnippetStore.expand("a{set:x=1}{get:x}b"))
    }

    @Test
    fun `a value that comes out empty or unworked is not saved`() {
        expand("{set:a=}{set:b={= 1 / 0}}{set:c=ok}")
        values.commit("")
        assertNull(values.value("a"))
        assertNull(values.value("b"))
        assertEquals("ok", values.value("c"))
    }

    @Test
    fun `a panel tap with blank captures saves nothing`() {
        values.put("balance", "1000")
        val blank = SnippetMatcher.blankTemplate("{set:balance={= {get:balance} - \$1}}Left: {get:balance}", context = context)
        values.commit(blank.text)
        assertEquals("1000", values.value("balance"))
    }

    @Test
    fun `values outlive the store that wrote them`() {
        val dir = Files.createTempDirectory("values").toFile()
        val file = File(dir, SnippetValues.FILE_PATH)
        SnippetValues(file).put("Total", "12.5")
        assertEquals(mapOf("total" to "12.5"), SnippetValues(file).all())
        SnippetValues(file).clear()
        assertEquals(emptyMap<String, String>(), SnippetValues(file).all())
        dir.deleteRecursively()
    }
}
