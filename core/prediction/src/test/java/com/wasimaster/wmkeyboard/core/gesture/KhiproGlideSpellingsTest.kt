package com.wasimaster.wmkeyboard.core.gesture

import com.wasimaster.wmkeyboard.core.prediction.WordSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The user's own Khipro words: spelled once each, and kept between calls. */
class KhiproGlideSpellingsTest {

    private fun contents(source: WordSource) =
        ('a'..'z').flatMap { source.complete(it.toString(), limit = 100) }.associate { it.word to it.frequency }

    @Test
    fun `a second call with one more word gives what a fresh one gives`() {
        for (dark in listOf(false, true)) {
            val known = HashMap<String, List<String>>()
            val before = listOf("আমি" to 9, "এখন" to 3, "হবে" to 5)
            KhiproGlideSpellings.ofWords(before, dark, known)
            assertEquals(before.map { it.first }.toSet(), known.keys)
            // A count that moved comes from the new list, not from what is kept.
            val after = listOf("আমি" to 40, "এখন" to 3, "হবে" to 5, "চাঁদ" to 2)
            val kept = contents(KhiproGlideSpellings.ofWords(after, dark, known))
            assertEquals(contents(KhiproGlideSpellings.ofWords(after, dark)), kept)
            assertTrue(kept.isNotEmpty())
            assertEquals(after.map { it.first }.toSet(), known.keys)
        }
    }

    @Test
    fun `a kept spelling is not worked out again, one with no spelling included`() {
        val known = hashMapOf("আমি" to listOf("kept"), "এখন" to emptyList())
        val source = KhiproGlideSpellings.ofWords(listOf("আমি" to 7, "এখন" to 3), known = known)
        assertEquals(setOf("kept"), contents(source).keys)
    }

    @Test
    fun `a forgotten word leaves the kept spellings and the index`() {
        val known = HashMap<String, List<String>>()
        KhiproGlideSpellings.ofWords(listOf("আমি" to 7, "এখন" to 3), known = known)
        val left = contents(KhiproGlideSpellings.ofWords(listOf("আমি" to 7), known = known))
        assertEquals(setOf("আমি"), known.keys)
        assertEquals(contents(KhiproGlideSpellings.ofWords(listOf("আমি" to 7))), left)
    }
}
