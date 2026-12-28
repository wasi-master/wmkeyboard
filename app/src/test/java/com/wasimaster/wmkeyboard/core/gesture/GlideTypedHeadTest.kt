package com.wasimaster.wmkeyboard.core.gesture

import com.wasimaster.wmkeyboard.core.prediction.SuggestionEngine
import com.wasimaster.wmkeyboard.core.prediction.Trie
import com.wasimaster.wmkeyboard.core.prediction.UserLexicon
import com.wasimaster.wmkeyboard.core.transliteration.BengaliPhoneticIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** A swipe that finishes typed letters keeps them (#595): `wor` and l to d is *world*, not *could*. */
class GlideTypedHeadTest {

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

    private fun taps(word: String): List<GlideToken> = word.mapIndexed { i, c ->
        val key = centers.getValue(c.code)
        GlideToken.Tap(key.x, key.y, 1L + i * 200L, c.toString())
    }

    private fun SuggestionEngine.read(tokens: List<GlideToken>): List<String> =
        glideTokens(tokens, grid, keyWidth, limit = 4, typedHead = GlideToken.typedHead(tokens)).map { it.word }

    @Test
    fun `the typed letters lead whatever is commoner`() {
        val e = engine("would" to 5_000_000, "world" to 900, "wield" to 40)
        val tokens = taps("wor") + GlideToken.Swipe(gestureFor("ld", t0 = 1_000L))
        assertEquals("world", e.read(tokens).first())
    }

    @Test
    fun `mistyped letters are still read over`() {
        val e = engine("world" to 900)
        val tokens = taps("wpr") + GlideToken.Swipe(gestureFor("ld", t0 = 1_000L))
        assertEquals("world", e.read(tokens).first())
    }

    @Test
    fun `the head is the taps in front of the first swipe`() {
        val swipe = GlideToken.Swipe(gestureFor("ld"))
        assertEquals("wor", GlideToken.typedHead(taps("wor") + swipe))
        assertNull(GlideToken.typedHead(listOf(swipe) + taps("s")))
        assertNull(GlideToken.typedHead(taps("wor")))
        // A tap nobody named, as the two-thumb corpus replays them.
        assertNull(GlideToken.typedHead(listOf(GlideToken.Tap(0f, 0f, 1L), swipe)))
    }
}
