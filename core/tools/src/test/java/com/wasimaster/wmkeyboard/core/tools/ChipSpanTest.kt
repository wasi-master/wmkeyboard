package com.wasimaster.wmkeyboard.core.tools

import com.wasimaster.wmkeyboard.core.settings.ToolbarTool
import com.wasimaster.wmkeyboard.core.vocab.VocabIndex
import com.wasimaster.wmkeyboard.core.vocab.VocabPack
import com.wasimaster.wmkeyboard.core.vocab.VocabPackMeta
import com.wasimaster.wmkeyboard.core.vocab.VocabTrigger
import com.wasimaster.wmkeyboard.core.vocab.VocabWord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * What a chip deletes is counted back from the caret, so its text has to end
 * there. A pattern's `$` also matches before a last line break, and "2+4" and
 * Enter became "26".
 */
class ChipSpanTest {

    /** The line breaks `$` matches before, the last two only in Android's regexes. */
    private val breaks = listOf("\n", "\r\n", "\r", "\u0085", "\u2028", "\u2029", "\u000B", "\u000C")

    private val rates = CurrencyClient.Rates(base = "USD", rates = mapOf("USD" to 1.0, "BDT" to 120.0))

    /** Nothing on but what a test turns on. */
    private val off = SmartSuggest.Context(
        calcEnabled = false, currencyEnabled = false, unitsEnabled = false, keywordsEnabled = false,
        numberChips = false, dateChips = false, weatherChips = false, lookupChips = false,
        intentChips = false, vocabChips = false, repeatChips = false, rates = rates,
    )

    /** [text] after a tap on the chip's face, or as it was with no chip. */
    private fun tap(text: String, ctx: SmartSuggest.Context): String {
        val hit = SmartSuggest.detect(text, ctx) ?: return text
        return text.dropLast(hit.replaceSpan) + hit.insert.orEmpty()
    }

    /** The same for its other answer. */
    private fun tapOther(text: String, ctx: SmartSuggest.Context): String {
        val other = SmartSuggest.detect(text, ctx)?.other ?: return text
        return text.dropLast(other.replaceSpan) + other.insert
    }

    /** A tap turns [typed] into [answered], and changes nothing once a line break is typed after it. */
    private fun answers(typed: String, answered: String, ctx: SmartSuggest.Context) {
        assertEquals(answered, tap(typed, ctx))
        for (end in breaks) {
            assertEquals(typed + end, tap(typed + end, ctx))
            assertEquals(typed + end, tapOther(typed + end, ctx))
            assertNull(typed, SmartSuggest.detect(typed + end, ctx))
        }
    }

    // ---- sums ----

    @Test
    fun `a sum and Enter is not 26`() {
        for (ctx in listOf(off.copy(calcEnabled = true), off.copy(calcEnabled = true, twoForSums = true))) {
            assertEquals("6", tap("2+4", ctx))
            assertEquals("2+4=6", tapOther("2+4", ctx))
            assertEquals("2+4\n", tap("2+4\n", ctx))
            assertEquals("2+4\n", tapOther("2+4\n", ctx))
            assertNotEquals("26", tap("2+4\n", ctx))
            answers("2+4", "6", ctx)
            answers("so 2 + 4 ", "so 6", ctx)
        }
    }

    @Test
    fun `nor does a sum with its equals sign lose its start`() {
        for (ctx in listOf(off.copy(calcEnabled = true), off.copy(calcEnabled = true, twoForSums = true))) {
            assertEquals("6", tapOther("2+4=", ctx))
            // The face added its 6 on the new line, after "2+4=\n".
            answers("2+4=", "2+4=6", ctx)
        }
    }

    @Test
    fun `sums in words`() {
        val ctx = off.copy(calcEnabled = true)
        answers("15% of 200", "30", ctx)
        answers("20% off 1500", "1200", ctx)
        answers("split 4500 between 3", "1500", ctx)
        answers("4500 split 3 ways", "1500", ctx)
    }

    // ---- sums with units ----

    private val numbat = SmartSuggest.NumbatLookup { asked ->
        if (asked == "5 ft + 30 cm -> m") {
            Numbat.Outcome.Answer("1.824 m", Numbat.KIND_QUANTITY, 1.824, "m")
        } else {
            Numbat.Outcome.Failure("unknown")
        }
    }

    @Test
    fun `sums with units, whose pattern takes line breaks as spaces`() {
        for (two in listOf(false, true)) {
            val ctx = off.copy(calcEnabled = true, unitsEnabled = true, twoForSums = two, numbat = numbat)
            assertEquals("5 ft + 30 cm -> m = 1.824 m", tapOther("5 ft + 30 cm -> m", ctx))
            answers("5 ft + 30 cm -> m", "1.824 m", ctx)
            answers("5 ft + 30 cm -> m=", "5 ft + 30 cm -> m=1.824 m", ctx)
            for (text in listOf("5 ft + 30 cm -> m\n\n", "5 ft + 30 cm -> m\n ")) {
                assertEquals(text, tap(text, ctx))
            }
        }
    }

    // ---- conversions ----

    @Test
    fun currencies() {
        val ctx = off.copy(currencyEnabled = true, currencyFrom = "USD", currencyTo = "BDT", currencyDecimals = 2)
        answers("so 150 usd", "so 18,000.00 Taka", ctx)
        answers("so $150", "so 18,000.00 Taka", ctx)
        // Waiting on its rates there is nothing to type, but the button takes the text out.
        val waiting = ctx.copy(rates = null)
        assertEquals("so ", tap("so 150 usd", waiting))
        for (end in breaks) assertNull(SmartSuggest.detect("so 150 usd$end", waiting))
    }

    @Test
    fun units() {
        val ctx = off.copy(unitsEnabled = true)
        answers("it's 30c", "it's 86 °F", ctx)
        answers("it's -12C", "it's 10.4 °F", ctx)
        answers("it's -12c to f", "it's 10.4 °F", ctx)
    }

    // ---- colours and numbers ----

    @Test
    fun colours() {
        // WM Chroma writes the answer, in place of the code.
        val ctx = off.copy(colourChips = true)
        answers("use #3b82f6", "use ", ctx)
        answers("use rgb(59, 130, 246)", "use ", ctx)
    }

    @Test
    fun `long numbers, which were always read from the caret`() {
        val ctx = off.copy(numberChips = true)
        answers("so 1234567", "so 1,234,567", ctx)
        answers("so 1234567.89", "so 1,234,567.89", ctx)
    }

    // ---- dates ----

    @Test
    fun `a date is not typed on the next line`() {
        // Monday, 10 August 2026.
        val ctx = off.copy(
            dateChips = true,
            todayJdn = CalendarSystems.gregorianToJdn(2026, 8, 10),
            enabledTools = listOf(ToolbarTool.CALENDAR),
        )
        assertEquals("next friday\n", tap("next friday\n", ctx))
        answers("next friday", "next friday (14 Aug)", ctx)
        answers("aug 14", "aug 14 (Friday)", ctx)
        answers("14 aug", "14 aug (Friday)", ctx)
        answers("the 15th", "the 15th (Sat 15 Aug)", ctx)
        answers("next month", "next month (Thu 10 Sep)", ctx)
        // Not a pattern, so it was right already.
        answers("tomorrow", "tomorrow (Tue 11 Aug)", ctx)
    }

    // ---- what still works after Enter ----

    @Test
    fun `a keyword still opens its tool after Enter, and goes with the line break`() {
        val ctx = off.copy(keywordsEnabled = true, enabledTools = listOf(ToolbarTool.WIKIPEDIA))
        for (end in listOf("", " ", "\n", "\r\n", "\r", "\n\n")) {
            assertEquals(ToolbarTool.WIKIPEDIA, SmartSuggest.detect("see wiki$end", ctx)?.tool)
            assertEquals("see ", tap("see wiki$end", ctx))
        }
    }

    @Test
    fun `a word is swapped with all that comes after it kept`() {
        val abhor = VocabWord(word = "abhor", triggers = listOf(VocabTrigger("hate", emptyList(), 2.7)))
        val ctx = off.copy(
            vocabChips = true,
            enabledTools = listOf(ToolbarTool.VOCABULARY),
            vocab = VocabIndex.build(listOf(VocabPack(VocabPackMeta(id = "p", name = "P"), listOf(abhor)))),
        )
        assertEquals("I abhor", tap("I hate", ctx))
        assertEquals("I abhor\n", tap("I hate\n", ctx))
        assertEquals("I abhor. ", tap("I hate. ", ctx))
        // These lost part of the line break and kept part of the word.
        assertEquals("I abhor. \n", tap("I hate. \n", ctx))
        assertEquals("I abhor.\r\n", tap("I hate.\r\n", ctx))
        assertEquals("I abhor!?\u2028", tap("I hate!?\u2028", ctx))
        // The vocabulary word itself has only a card to open, then too.
        val card = SmartSuggest.detect("I abhor. \n", ctx)
        assertEquals(SmartSuggest.Kind.VOCAB, card?.kind)
        assertEquals(0, card?.replaceSpan)
    }

    @Test
    fun `the next line of a note is still offered after Enter`() {
        val notes = NoteLines.build(listOf(NoteLineText("Note", "The first line of it\nThe second line of it", id = 1)))
        val ctx = off.copy(calcEnabled = true, unitsEnabled = true, noteLines = notes)
        assertEquals("The first line of it\nThe second line of it", tap("The first line of it\n", ctx))
    }

    @Test
    fun `chips that only open a tool still show after Enter`() {
        val ctx = off.copy(
            lookupChips = true,
            intentChips = true,
            enabledTools = listOf(ToolbarTool.DICTIONARY, ToolbarTool.WIKIPEDIA, ToolbarTool.TRANSLATE),
        )
        for (text in listOf("define serendipity\n", "who is Tesla\n", "how do you say\n")) {
            assertNotNull(text, SmartSuggest.detect(text, ctx))
            assertEquals(text, tap(text, ctx))
        }
    }

    @Test
    fun `a translate hint's lengths reach the caret`() {
        val ctx = off.copy(intentChips = true, enabledTools = listOf(ToolbarTool.TRANSLATE))
        for (end in listOf("", "\n", "\r\n")) {
            val text = "good morning in spanish$end"
            val hint = SmartSuggest.detect(text, ctx)?.prefill as ToolPrefill.Translate
            assertEquals("good morning", text.dropLast(hint.hintLength).takeLast(hint.textLength))
        }
    }
}
