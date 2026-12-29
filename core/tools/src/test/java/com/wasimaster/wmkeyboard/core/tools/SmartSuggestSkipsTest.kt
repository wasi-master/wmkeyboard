package com.wasimaster.wmkeyboard.core.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The checks that keep the sum, amount and unit patterns away from text they
 * cannot match: what they let through, and that the longest forms still get
 * their chip.
 */
class SmartSuggestSkipsTest {

    /** Five in the mathematical bold digits, which are outside the BMP. */
    private val boldFive = String(Character.toChars(0x1D7D3))

    @Test
    fun `runs of space after the last digit`() {
        assertEquals(0, gapsSinceDigit(""))
        assertEquals(0, gapsSinceDigit("a 1 b 5"))
        assertEquals(0, gapsSinceDigit("5kg"))
        assertEquals(1, gapsSinceDigit("5 kg"))
        assertEquals(1, gapsSinceDigit("5 \t kg"))
        assertEquals(4, gapsSinceDigit("5 lakh bdt to usd"))
        assertEquals(5, gapsSinceDigit("5 lakh bdt to usd "))
        assertEquals(2, gapsSinceDigit("৫ লাখ টাকা"))
        assertEquals(1, gapsSinceDigit("1 $boldFive kg"))
        // No-break, ideographic and next-line spaces, as ICU's \s has them.
        assertEquals(3, gapsSinceDigit("5\u00A0kg\u3000to\u0085lb"))
        assertEquals(1, gapsSinceDigit("5 \u0085 kg"))
    }

    @Test
    fun `only text that ends in a sum's characters can be a sum`() {
        for (sum in listOf("12*4", "√9", "√(", "2π", "5p3", "(1+2)", "2 × 3 =", "it is ৫", "x $boldFive", "5 e", "7!")) {
            assertTrue(sum, endsInSum(sum))
        }
        for (prose in listOf("", "=", "()", "cc", "wow!", "5 apples", "5 pm", "5\n", "$boldFive a", "5\u00A0", "5 😀")) {
            assertFalse(prose, endsInSum(prose))
        }
    }

    private val rates = CurrencyClient.Rates("USD", mapOf("USD" to 1.0, "BDT" to 125.0))

    private fun kindOf(text: String): SmartSuggest.Kind? = SmartSuggest.detect(text, SmartSuggest.Context(rates = rates))?.kind

    @Test
    fun `the longest forms still get their chip`() {
        for (text in listOf("5 lakh bdt to usd", "I paid 5 lakh bdt to usd", "$20 in bdt", "150 dollars")) {
            assertEquals(text, SmartSuggest.Kind.CURRENCY, kindOf(text))
        }
        for (text in listOf("5 kg to lb", "5 lakh kg to lb", "in 2020 5 kg", "30 cm")) {
            assertEquals(text, SmartSuggest.Kind.UNIT, kindOf(text))
        }
        for (text in listOf("split 4500 3 ways", "4500 split between 3 friends", "15% tip on 4500", "√9", "5p3", "(1+2)", "2 × 3 =")) {
            assertEquals(text, SmartSuggest.Kind.CALC, kindOf(text))
        }
    }

    @Test
    fun `text without an operator or an arrow is no sum with units`() {
        val sentence = "I bought 5 apples and"
        for (end in 1..sentence.length) assertFalse(SmartSuggest.hasSumJoin(sentence.take(end)))
        // The words that ask for a unit do nothing without an operator before them.
        for (text in listOf("5 kg to lb", "5 ft in m", "5 ft into m", "3 kWh as MJ", "(5 ft) to m")) {
            assertFalse(text, SmartSuggest.hasSumJoin(text))
            assertFalse(text, CalcRouting.chipShaped(CalcRouting.forNumbat(text)))
        }
    }

    /** Fails when a sign is added to the patterns of [CalcRouting] but not to the check ahead of them, or the reverse. */
    @Test
    fun `the signs looked for are those a sum with units is joined by`() {
        for (c in Char.MIN_VALUE..Char.MAX_VALUE) {
            val text = "3 m $c s"
            assertEquals("U+%04X".format(c.code), CalcRouting.chipShaped(text), SmartSuggest.hasSumJoin(text))
        }
    }

    @Test
    fun `a sum with units reaches Numbat whatever joins it`() {
        val asked = mutableListOf<String>()
        val numbat = SmartSuggest.NumbatLookup { expression ->
            asked += expression
            Numbat.Outcome.Answer("1.824 m", Numbat.KIND_QUANTITY, 1.824, "m")
        }
        val context = SmartSuggest.Context(numbat = numbat)
        for (sum in "+-*/×÷−·".map { "5 m $it 2 s" } + listOf("5 m^2", "5 ft → m", "5 ft -> m")) {
            asked.clear()
            assertEquals(sum, "1.824 m", SmartSuggest.detect(sum, context)?.result)
            assertEquals(listOf(sum), asked)
        }
        asked.clear()
        assertEquals("1.824 m", SmartSuggest.detect("5 ft + 30 cm in m", context)?.result)
        assertEquals(listOf("5 ft + 30 cm -> m"), asked)
    }
}
