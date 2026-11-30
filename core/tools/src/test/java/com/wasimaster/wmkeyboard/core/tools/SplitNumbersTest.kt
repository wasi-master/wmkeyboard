package com.wasimaster.wmkeyboard.core.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

/** A sum with a number that can't be read in it is not answered from its middle. */
class SplitNumbersTest {

    private val one = SmartSuggest.Context()
    private val both = listOf(one, one.copy(twoForSums = true))

    /** [text] after a tap on the chip's face, or as it was with no chip. */
    private fun tap(text: String, ctx: SmartSuggest.Context = one): String {
        val hit = SmartSuggest.detect(text, ctx) ?: return text
        return text.dropLast(hit.replaceSpan) + hit.insert.orEmpty()
    }

    private fun assertLeftAlone(vararg texts: String) {
        for (ctx in both) {
            for (text in texts) {
                assertNull(text, SmartSuggest.detect(text, ctx))
                assertNull("$text=", SmartSuggest.detect("$text=", ctx))
                assertEquals(text, tap(text, ctx))
            }
        }
    }

    private fun assertTapped(vararg texts: Pair<String, String>) {
        for (ctx in both) {
            for ((typed, answered) in texts) assertEquals(answered, tap(typed, ctx))
        }
    }

    // ---- commas ----

    @Test
    fun `nothing is answered from the middle of a number with a comma`() {
        // These became "1,5" and "1,7".
        assertEquals("1,000+5", tap("1,000+5"))
        assertEquals("1,5+2", tap("1,5+2"))
        assertLeftAlone("1,000+5", "1,5+2", "1,00,000+5", "1,000.50+5", "2+1,000*3", "3,-5+2", "3,(5+2)")
    }

    @Test
    fun `nor from further along the same sum`() {
        assertLeftAlone(
            "1,000*2+3", "1,000 * 2+3", "1,000-5+2", "1,000 - 5+2", "1,000 -5+2",
            "1,000*(2+3)", "(1,000*2+3", "1,000+5+6",
        )
    }

    @Test
    fun `lists and arguments are as they were`() {
        assertTapped(
            "3, 5+2" to "3, 7",
            "3, -5+2" to "3, -3",
            "3,x*2+3" to "3,x*5",
            "max(3,5+2" to "max(3,7",
            "max(3,-5+2" to "max(3,-3",
            "max(1, 2,5*2" to "max(1, 2,10",
            "max(a + b, 2,5*2" to "max(a + b, 2,10",
            "SUM(A1:A3,5+2" to "SUM(A1:A3,7",
        )
        // A bracket is not a call, and neither is one left open in a sentence.
        assertLeftAlone("max((1,000+5", "see f(x for 1,000+5")
    }

    @Test
    fun `a sum of its own still has its answer`() {
        assertTapped(
            "12*5=60 5*5=" to "12*5=60 5*5=25",
            "12*5=60 5*5" to "12*5=60 25",
            "1,000+5=1005 2+3" to "1,000+5=1005 5",
            "1,000+5 3+4" to "1,000+5 7",
            "cost 1,000 then 2+3" to "cost 1,000 then 5",
            "1,000*(2+3" to "1,000*(5",
            "1,000\n2+3" to "1,000\n5",
            "x + 5*2" to "x + 10",
            "1.000+5" to "6",
        )
    }

    // ---- other separators ----

    @Test
    fun `other marks that clearly split a number`() {
        assertEquals("1'000+5", tap("1'000+5"))
        assertEquals("1 000+5", tap("1 000+5"))
        assertLeftAlone(
            "1'000+5", "1’000+5", "1'000'500+5", "1'000*2+3",
            "1_000+5", "1_000*2+3",
            "1 000+5", "1 000*2+3", "1 000 500+5", "1 00 000+5", "1\u00A0000+5",
            "1\u202F500+5", "1\u2009500+5",
            // Arabic thousands and decimal marks, and the Arabic and full-width commas.
            "1\u066C000+5", "1\u066B5+2", "1\u060C000+5", "1\uFF0C000+5",
        )
    }

    @Test
    fun `the same marks where they may mean something else are as they were`() {
        assertTapped(
            "60 500+5" to "60 505",
            "60 0.5*2" to "60 1",
            "5'6+2" to "5'8",
            "3\u060C5+2" to "3\u060C7",
            "a_b*2+3" to "a_b*5",
        )
    }

    @Test
    fun `sums in other digits still have no chip`() {
        assertLeftAlone("২+৪", "১,০০০+৫", "۱\u066C۰۰۰+۵", "۱\u066B۵+۲", "١\u066C٠٠٠+٥")
    }

    // ---- sums with units ----

    private val asked = mutableListOf<String>()

    private val numbat = SmartSuggest.NumbatLookup { expression ->
        asked += expression
        if (expression == "1500 m + 2 km") {
            Numbat.Outcome.Answer("3500 m", Numbat.KIND_QUANTITY, 3500.0, "m")
        } else {
            Numbat.Outcome.Failure("dimensions")
        }
    }

    @Test
    fun `Numbat still reads a comma between thousands`() {
        for (ctx in both) {
            assertEquals("3500 m", tap("1,500 m + 2 km", ctx.copy(numbat = numbat)))
            assertEquals("it is 3500 m", tap("it is 1,500 m + 2 km", ctx.copy(numbat = numbat)))
        }
    }

    @Test
    fun `what Numbat turns down is not read from its middle`() {
        for (ctx in both) {
            for (text in listOf("1,5 m * 2+3", "1,500 m * 2+3", "1,500 m*2+3")) {
                assertNull(text, SmartSuggest.detect(text, ctx.copy(numbat = numbat)))
                // Or while its library is not on the phone.
                assertNull(text, SmartSuggest.detect(text, ctx))
            }
        }
    }

    @Test
    fun `Numbat is not asked for the end of such a number either`() {
        val hit = SmartSuggest.detect("1'000 m + 2 km", one.copy(numbat = numbat))
        assertFalse("000 m + 2 km" in asked)
        // The distance at the end is converted by itself, as without Numbat.
        assertEquals(SmartSuggest.Kind.UNIT, hit?.kind)
        assertEquals("2 km", hit?.query)
    }
}
