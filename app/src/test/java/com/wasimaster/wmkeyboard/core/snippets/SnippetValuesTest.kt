package com.wasimaster.wmkeyboard.core.snippets

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.Locale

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

    @Test
    fun `an answer to a fill-in field is saved once the row is done`() {
        val text = expand("{set:amount={ask:Amount}}Paid {get:amount}")
        // The get reads the field, so the answer lands there too.
        assertEquals("Paid {ask:Amount}", text)
        assertEquals(listOf(SnippetAsk("Amount")), values.asks(text))
        val answers = mapOf("Amount" to "30")
        val typed = SnippetStore.fillAsks(text, answers)
        assertEquals("Paid 30", typed)
        values.commit(text, answers, typedAs = typed)
        assertEquals("30", values.value("amount"))
    }

    @Test
    fun `a field only inside a set is still asked, and the text after it does not undo the answer`() {
        val text = expand("{set:note={ask:Note}}Noted.")
        assertEquals("Noted.", text)
        assertTrue(SnippetStore.asks(text).isEmpty())
        assertEquals(listOf(SnippetAsk("Note")), values.asks(text))
        values.commit(text, mapOf("Note" to "milk"), typedAs = text)
        // The keyboard sees the same insertion again once it is typed, with no answers.
        values.commit(text)
        assertEquals("milk", values.value("note"))
    }

    @Test
    fun `with no row to ask in, a field saves its default`() {
        val text = expand("{set:day={ask:Day:Friday}}ok")
        values.commit(text)
        assertEquals("Friday", values.value("day"))
        val bare = expand("{set:who={ask:Who}}hi")
        values.commit(bare)
        assertNull(values.value("who"))
    }

    @Test
    fun `a balance takes off an amount that was asked for, and a backspace puts it back`() {
        values.put("balance", "1000")
        val text = expand("{set:balance={= {get:balance} - {ask:Amount}}}Spent {ask:Amount}, {get:balance} left")
        val answers = mapOf("amount" to "30")
        val typed = SnippetStore.fillAsks(text, answers)
        assertEquals("Spent 30, 970 left", typed)
        values.commit(text, answers, typedAs = typed)
        assertEquals("970", values.value("balance"))
        values.commit(typed)
        assertEquals("970", values.value("balance"))
        values.undo("$typed ")
        assertEquals("1000", values.value("balance"))
    }

    @Test
    fun `a pattern's capture and an answer go into one saved sum`() {
        values.put("balance", "1000")
        val spent = Snippet(
            id = 1,
            label = "Spent",
            text = "{set:balance={= {get:balance} - \$1 - {ask:Tip}}}Left {get:balance}",
            triggerPattern = "^spent (\\d+)$",
            triggerWords = 2,
        )
        val hit = SnippetIndex.of(listOf(spent)).matchPattern("spent 20", atFieldStart = true, context = context)
        val text = hit?.text.orEmpty()
        val answers = mapOf("Tip" to "5")
        assertEquals("Left 975", SnippetStore.fillAsks(text, answers))
        values.commit(text, answers)
        assertEquals("975", values.value("balance"))
    }

    @Test
    fun `a sum reads an answer as a number and nothing else`() {
        val text = "Tip: {= {ask:Bill} * 0.15 : 2}"
        assertEquals("Tip: 6.00", SnippetStore.fillAsks(text, mapOf("Bill" to "40")))
        assertEquals("Tip: ", SnippetStore.fillAsks(text, emptyMap()))
        // An answer that is not a number is never worked out as part of the sum.
        assertTrue(SnippetStore.fillAsks(text, mapOf("Bill" to "2) * (100")).startsWith("Tip: {="))
    }

    @Test
    fun `numbers with thousands separators are read where they can only be that`() {
        fun twice(number: String) = SnippetMath.evaluate("\$1 * 2", group = { number })
        val before = Locale.getDefault()
        try {
            Locale.setDefault(Locale.US)
            assertEquals("2000", twice("1,000"))
            assertEquals("2001", twice("1,000.50"))
            assertEquals("2000000", twice("1,000,000"))
            assertEquals("200000", twice("1,00,000"))
            assertEquals("2000", twice("1 000"))
            assertEquals("2000", twice("1'000"))
            assertEquals("-2000", twice("-1,000"))
            // A single full stop is a decimal mark, and so is a comma before anything but three digits.
            assertEquals("2", twice("1.000"))
            assertEquals("25", twice("12,5"))
            assertEquals("0.25", twice("0,125"))
            assertNull(twice("1,2,3"))
            assertNull(twice("1,000.5.0"))
            values.put("balance", "1,000")
            assertEquals("999", expand("{= {get:balance} - 1}"))
            Locale.setDefault(Locale.GERMANY)
            // Where a comma is the decimal mark, a lone one stays that.
            assertEquals("2", twice("1,000"))
            assertEquals("2001", twice("1.000,50"))
            assertEquals("2000000", twice("1.000.000"))
        } finally {
            Locale.setDefault(before)
        }
    }

    @Test
    fun `values travel in a backup, and a merge keeps the ones here`() {
        val json = SnippetValues.toJson(mapOf("balance" to "970", "n" to "3"))
        assertEquals(mapOf("balance" to "970", "n" to "3"), SnippetValues.fromJson(json))
        assertNull(SnippetValues.fromJson(null))
        // Only text, under names a snippet could use.
        val odd = JsonObject(mapOf("Total" to JsonPrimitive("1"), "two words" to JsonPrimitive("x"), "k" to JsonPrimitive(5)))
        assertEquals(mapOf("total" to "1"), SnippetValues.fromJson(odd))
        assertEquals(
            mapOf("balance" to "970", "n" to "3"),
            SnippetValues.merged(here = mapOf("balance" to "970"), file = mapOf("Balance" to "1000", "n" to "3")),
        )
        val dir = Files.createTempDirectory("values").toFile()
        val file = File(dir, SnippetValues.FILE_PATH)
        SnippetValues(file).put("old", "1")
        SnippetValues(file).restore(mapOf("Balance" to "1000"))
        assertEquals(mapOf("balance" to "1000"), SnippetValues(file).all())
        dir.deleteRecursively()
    }
}
