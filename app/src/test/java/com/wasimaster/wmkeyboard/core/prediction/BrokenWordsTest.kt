package com.wasimaster.wmkeyboard.core.prediction

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A long word no list holds is not read as the short words inside it. */
class BrokenWordsTest {

    private val pairs = setOf("muito" to "obrigado", "por" to "favor")

    private fun broken(typed: String, reading: String, barTaps: Set<Int> = emptySet()) =
        BrokenWords.isBroken(typed, reading, { a, b -> (a to b) in pairs }, { it in barTaps })

    @Test
    fun aLongWordIsNotItsPieces() {
        assertTrue(broken("desproporcionalmente", "des proporcional mente"))
        assertTrue(broken("incontestavelmente", "incontestável mente"))
        // One pair seen does not vouch for the next.
        assertTrue(broken("muitoobrigadomente", "muito obrigado mente"))
    }

    @Test
    fun wordsSeenTogetherAreSeparated() {
        assertFalse(broken("muitoobrigado", "muito obrigado"))
    }

    @Test
    fun aTapAimedAtTheBarIsASpace() {
        val typed = "estavabchegando"
        assertFalse(broken(typed, "estava chegando", barTaps = setOf(typed.indexOf('b'))))
        assertTrue(broken(typed, "estava chegando"))
    }

    @Test
    fun shortRunsAreLeftToTheReading() {
        assertFalse(broken("apartir", "a partir"))
        assertFalse(broken("desproporcionalmente", "desproporcionalmente"))
    }
}
