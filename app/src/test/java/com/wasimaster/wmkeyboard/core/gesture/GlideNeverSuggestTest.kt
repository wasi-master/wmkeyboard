package com.wasimaster.wmkeyboard.core.gesture

import com.wasimaster.wmkeyboard.core.prediction.SuggestionEngine
import com.wasimaster.wmkeyboard.core.prediction.Trie
import com.wasimaster.wmkeyboard.core.prediction.UserLexicon
import com.wasimaster.wmkeyboard.core.transliteration.BengaliPhoneticIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A word on Never suggest is never what a stroke types, and the next one down is (#1669). */
class GlideNeverSuggestTest {

    private val keyWidth = 60f
    private val keys: List<KeyCenter> = buildList {
        "qwertyuiop".forEachIndexed { i, c -> add(KeyCenter(c, 30f + i * 60f, 30f)) }
        "asdfghjkl".forEachIndexed { i, c -> add(KeyCenter(c, 60f + i * 60f, 90f)) }
        "zxcvbnm".forEachIndexed { i, c -> add(KeyCenter(c, 90f + i * 60f, 150f)) }
    }
    private val centers = keys.associateBy { it.codePoint }
    private val grid = GlideKeyMap.of(keys, keyWidth)

    /** Straight lines through the word's key centres, densely sampled. */
    private fun gestureFor(word: String, t0: Long = 0L): List<GesturePoint> {
        val anchors = word.map { centers.getValue(it.code) }
        val points = ArrayList<GesturePoint>()
        for (i in 0 until anchors.size - 1) {
            val a = anchors[i]
            val b = anchors[i + 1]
            for (step in 0..10) {
                val f = step / 10f
                points.add(
                    GesturePoint(a.x + f * (b.x - a.x), a.y + f * (b.y - a.y), t0 + i * 150L + (f * 150f).toLong()),
                )
            }
        }
        return points
    }

    private fun engine(vararg words: Pair<String, Int>): SuggestionEngine {
        val list = Trie().apply { words.forEach { (word, frequency) -> insert(word, frequency) } }
        return SuggestionEngine(list, BengaliPhoneticIndex(emptyList()), UserLexicon(null)).apply {
            englishSources = true
            primaryLanguageId = "en"
        }
    }

    private fun SuggestionEngine.read(stroke: List<GesturePoint>): List<String> =
        glide(stroke, grid, keyWidth, limit = 4).map { it.word }

    @Test
    fun `a blocked word gives way to the next one`() {
        val e = engine("god" to 5000, "good" to 100)
        assertEquals("god", e.read(gestureFor("god")).first())
        e.blacklist = setOf("god")
        assertEquals(listOf("good"), e.read(gestureFor("god")))
    }

    @Test
    fun `a pattern that blocks every word in the first decode does not leave the stroke with nothing`() {
        // Every word below lies on the one straight line from q to p, and the
        // 36 blocked ones are all far commoner than the one that isn't.
        val between = "wertyuio"
        val blocked = between.map { "q${it}p" } +
            between.indices.flatMap { i -> (i + 1 until between.length).map { j -> "q${between[i]}${between[j]}p" } }
        val words = blocked.map { it to 1_000_000 } + ("qetup" to 1)
        val e = engine(*words.toTypedArray())
        e.blacklist = setOf("/q..?p/")
        assertEquals(listOf("qetup"), e.read(gestureFor("qp")))
    }

    @Test
    fun `a blocked contraction is not typed, with its apostrophe or without`() {
        val e = engine("don't" to 5000)
        assertTrue("dont" in e.read(gestureFor("dont")))
        assertEquals("don't", e.elide("dont"))
        e.blacklist = setOf("don't")
        val words = e.read(gestureFor("dont"))
        assertFalse("$words", "dont" in words)
        assertFalse("$words", "don't" in words)
    }

    @Test
    fun `the bare spelling still glides when a list holds it as a word`() {
        val e = engine("don't" to 5000, "dont" to 40)
        e.blacklist = setOf("don't")
        assertEquals("dont", e.read(gestureFor("dont")).first())
        assertEquals(null, e.elide("dont"))
    }

    @Test
    fun `an unfinished two-thumb word never shows a blocked word`() {
        val e = engine("something" to 800)
        val tap = centers.getValue('s'.code).let { GlideToken.Tap(it.x, it.y, 0L) }
        val tokens = listOf(tap, GlideToken.Swipe(gestureFor("om", t0 = 40L)))
        fun started() = e.glideTokens(tokens, grid, keyWidth, partial = true).map { it.word }
        assertTrue("som" in started())
        e.blacklist = setOf("som")
        assertFalse("som" in started())
    }
}
