package com.wasimaster.wmkeyboard.core.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A sum's two chips (#1651): what they say, what each types, and when they may not. */
class SumAnswersTest {

    private val two = SmartSuggest.Context(twoForSums = true)

    private fun sum(text: String): SumAnswers? = SmartSuggest.detect(text, two)?.sum

    /** What the field says after a tap, with the caret at the end of [text]. */
    private fun tap(text: String, add: Boolean): String {
        val sum = sum(text)
        assertNotNull("no two chips for \"$text\"", sum)
        val edit = if (add) sum!!.add() else sum!!.replace()
        return text.dropLast(edit.remove) + edit.insert
    }

    // ---- the setting ----

    @Test
    fun `a sum has one chip until two are asked for`() {
        assertFalse(SmartSuggest.Context().twoForSums)
        for (text in listOf("2+4", "2+4=", "2 + 4 ", "x + 5*2", "1,000+5")) {
            val one = SmartSuggest.detect(text, SmartSuggest.Context())!!
            assertNull(text, one.sum)
            assertNotNull(text, one.other)
            // With two, everything else about the chip is as it was.
            assertEquals(text, one, SmartSuggest.detect(text, two)!!.copy(sum = null))
        }
    }

    @Test
    fun `only sums have two`() {
        for (text in listOf("15% of 200", "20% off 1500", "split 4500 3 ways", "30c", "1234567", "#3b82f6")) {
            val context = two.copy(colourChips = true)
            val hit = SmartSuggest.detect(text, context)
            assertNotNull(text, hit)
            assertEquals(text, SmartSuggest.detect(text, context.copy(twoForSums = false)), hit)
            assertNull(text, hit!!.sum)
        }
    }

    // ---- labels ----

    @Test
    fun `the labels leave the sum out`() {
        val plain = sum("2+4")!!
        assertEquals("=6", plain.addMark + plain.answer)
        assertEquals("→6", SumAnswers.replaceMark(rtl = false) + plain.answer)
        assertEquals("←6", SumAnswers.replaceMark(rtl = true) + plain.answer)
        // A typed "=" is not on the label either, since it is not added again.
        val asked = sum("2+4=")!!
        assertEquals("6", asked.addMark + asked.answer)
    }

    // ---- Add ----

    @Test
    fun `add only ever adds`() {
        for (text in listOf("2+4", "so 2 + 4", "2+4 ", "2+4=", "2 + 4 =")) {
            assertEquals(text, 0, sum(text)!!.add().remove)
            assertTrue(text, tap(text, add = true).startsWith(text))
        }
    }

    @Test
    fun `add puts the answer right after the sum`() {
        assertEquals("2+4=6", tap("2+4", add = true))
        assertEquals("so 2+4=6", tap("so 2+4", add = true))
        assertEquals("2-6=-4", tap("2-6", add = true))
        assertEquals("100+20%=120", tap("100+20%", add = true))
        // The second sum on a line, past the first one's answer.
        assertEquals("12*5=60 5*5=25", tap("12*5=60 5*5", add = true))
        // In full, however few decimals the label has room for.
        assertEquals("2/3=0.66666667", tap("2/3", add = true))
    }

    @Test
    fun `add is spaced the way the sum is, and keeps a space after it`() {
        assertEquals("2 + 4 = 6", tap("2 + 4", add = true))
        assertEquals("2 + 4 = 6", tap("2 + 4 ", add = true))
        assertEquals("2+4 = 6", tap("2+4 ", add = true))
    }

    @Test
    fun `a typed equals sign is not added again`() {
        assertEquals("2+4=6", tap("2+4=", add = true))
        assertEquals("2 + 4=6", tap("2 + 4=", add = true))
        assertEquals("2 + 4 = 6", tap("2 + 4 =", add = true))
    }

    @Test
    fun `add stays out of the text after the caret it would run into`() {
        val sum = sum("2+4")!!
        for (after in listOf(null, "", " ", "\n", " apples", "apples", ")", ".", ". Then", ", so")) {
            assertTrue("\"$after\"", sum.canAdd(after))
        }
        for (after in listOf("=", "  = 6", "5", ".5", ",000", "*3", "−1", "%")) {
            assertFalse("\"$after\"", sum.canAdd(after))
        }
        // Already answered.
        assertFalse(sum("2+4=")!!.canAdd("6"))
    }

    // ---- Replace ----

    @Test
    fun `replace takes the sum's place, exactly as the one chip does`() {
        assertEquals("so 6", tap("so 2+4", add = false))
        assertEquals("6", tap("2+4 ", add = false))
        for (text in listOf("2+4", "so 2 + 4", "2+4 ")) {
            val hit = SmartSuggest.detect(text, two)!!
            assertEquals(text, SumAnswers.Edit(hit.replaceSpan, hit.insert!!), hit.sum!!.replace())
        }
        // After a typed "=" that is the one chip's other part.
        for (text in listOf("2+4=", "so 2 + 4 =")) {
            val hit = SmartSuggest.detect(text, two)!!
            assertEquals(text, SumAnswers.Edit(hit.other!!.replaceSpan, hit.other!!.insert), hit.sum!!.replace())
        }
        assertEquals("so 6", tap("so 2 + 4 =", add = false))
    }

    // ---- text that has changed ----

    @Test
    fun `the chips answer only the text they were read from`() {
        val sum = sum("2+4")!!
        assertTrue(sum.standsAt("2+4"))
        for (now in listOf(null, "", "2+", "2+45", "12+4", "2+4 ", "2+4=", "2+4=6", "so 2+4")) {
            assertFalse("\"$now\"", sum.standsAt(now))
        }
    }

    @Test
    fun `text longer than the window is compared by its end`() {
        val text = "word ".repeat(30) + "2+4"
        assertTrue(sum(text)!!.standsAt(text))
        assertTrue(sum(text)!!.standsAt(text.takeLast(SmartSuggest.LOOKBEHIND)))
        assertFalse(sum(text)!!.standsAt(text + "5"))
    }

    @Test
    fun `a sum with a line break after it has no chips`() {
        for (text in listOf("2+4\n", "2+4=\n", "2 + 4 \n")) {
            assertNull(text, SmartSuggest.detect(text, two)?.takeIf { it.kind == SmartSuggest.Kind.CALC })
        }
    }

    // ---- only the end of a sum ----

    @Test
    fun `the end of a longer sum keeps the chip that shows what it read`() {
        for ((text, read) in listOf("x + 5*2" to "5*2", "1,000+5" to "000+5", "1,5+2" to "5+2")) {
            val hit = SmartSuggest.detect(text, two)
            assertEquals(text, read, hit?.query)
            assertNull(text, hit!!.sum)
        }
    }

    // ---- sums with units ----

    private fun units(text: String): SmartSuggest.SmartHit? {
        val numbat = SmartSuggest.NumbatLookup { asked ->
            if (asked == "5 ft + 30 cm -> m") {
                Numbat.Outcome.Answer("1.824 m", Numbat.KIND_QUANTITY, 1.824, "m")
            } else {
                Numbat.Outcome.Failure("unknown")
            }
        }
        return SmartSuggest.detect(text, two.copy(numbat = numbat))
    }

    @Test
    fun `sums with units have two as well`() {
        val text = "it is 5 ft + 30 cm -> m"
        val sum = units(text)!!.sum!!
        assertEquals(SumAnswers.Edit(0, " = 1.824 m"), sum.add())
        assertEquals(SumAnswers.Edit("5 ft + 30 cm -> m".length, "1.824 m"), sum.replace())
        assertEquals(SumAnswers.Edit(0, "1.824 m"), units("$text=")!!.sum!!.add())
        // The unit would go on past the caret.
        assertFalse(sum.canAdd("m"))
        assertTrue(sum.canAdd(" more"))
    }
}
