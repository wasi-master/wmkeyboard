package com.wasimaster.wmkeyboard.core.gesture

import com.wasimaster.wmkeyboard.core.prediction.GlideOutcomes
import com.wasimaster.wmkeyboard.core.prediction.NgramReranker
import com.wasimaster.wmkeyboard.core.prediction.PackedTrie
import com.wasimaster.wmkeyboard.core.prediction.SeedBigrams
import com.wasimaster.wmkeyboard.core.prediction.SuggestionEngine
import com.wasimaster.wmkeyboard.core.prediction.UserLexicon
import com.wasimaster.wmkeyboard.core.prediction.VietnameseForms
import com.wasimaster.wmkeyboard.core.prediction.VietnameseToneWords
import com.wasimaster.wmkeyboard.core.transliteration.BengaliPhoneticIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A stroke over the plain letters of a Telex or VNI board is a Vietnamese
 * word, and the words the same stroke draws are told apart by what is known
 * about them and by a tap, never by the stroke.
 */
class VietnameseGlideTest {

    private val keyWidth = 60f
    private val letters: List<KeyCenter> = buildList {
        "qwertyuiop".forEachIndexed { i, c -> add(KeyCenter(c, 30f + i * 60f, 30f)) }
        "asdfghjkl".forEachIndexed { i, c -> add(KeyCenter(c, 60f + i * 60f, 90f)) }
        "zxcvbnm".forEachIndexed { i, c -> add(KeyCenter(c, 90f + i * 60f, 150f)) }
    }
    private val centers = letters.associateBy { it.codePoint }
    private val keys = letters + VietnameseGlide.missingFrom(letters)
    private val grid = GlideKeyMap.of(keys, keyWidth)

    private val words = listOf(
        "việt" to 5_000, "viết" to 4_800, "viên" to 4_000, "việc" to 9_000, "đường" to 8_000, "dương" to 3_000,
        "hoa" to 800, "hòa" to 780, "đã" to 9_000, "xã" to 900, "is" to 9_000, "us" to 4_000,
    )

    private fun engine(
        seeds: String = "",
        outcomes: GlideOutcomes = GlideOutcomes(null),
        lexicon: UserLexicon = UserLexicon(null),
    ): SuggestionEngine {
        val pairs = SeedBigrams.load(seeds.byteInputStream())
        val list = VietnameseToneWords.beside(VietnameseForms.LANGUAGE, PackedTrie.of(words))
        return SuggestionEngine(
            PackedTrie.EMPTY, BengaliPhoneticIndex(emptyList()), lexicon,
            seedBigrams = pairs,
        ).apply {
            glideOutcomes = outcomes
            customDictionary = list
            primaryLanguageId = VietnameseForms.LANGUAGE
            englishSources = false
            oldToneStyle = false
            reranker = NgramReranker(lexicon, pairs, dictionaryFrequency = { list.frequencyOf(it) })
        }
    }

    /** Straight lines through the plain letters of [word], densely sampled. */
    private fun stroke(word: String): List<GesturePoint> {
        val anchors = VietnameseGlide.plain(word).map { centers.getValue(it.code) }
        return anchors.zipWithNext().flatMap { (a, b) ->
            (0..10).map { GesturePoint(a.x + it / 10f * (b.x - a.x), a.y + it / 10f * (b.y - a.y)) }
        }
    }

    private fun SuggestionEngine.read(word: String, after: String? = null): List<GlideBeam.Candidate> =
        glide(stroke(word), grid, keyWidth, limit = 16, previousWord = after)

    // ---- the letters ----

    @Test
    fun `every marked letter is on its plain letter's key`() {
        val added = VietnameseGlide.missingFrom(letters).associateBy { it.codePoint.toChar() }
        // Twelve vowels with five tones each, six of them with a mark as well, and đ.
        assertEquals(12 * 5 + 6 + 1, added.size)
        for ((marked, plain) in listOf('ệ' to 'e', 'đ' to 'd', 'ữ' to 'u', 'ơ' to 'o', 'ặ' to 'a', 'ỹ' to 'y', 'ĩ' to 'i')) {
            assertEquals(marked.toString(), centers.getValue(plain.code).x, added.getValue(marked).x, 0f)
            assertEquals(marked.toString(), grid.keyIndex(plain), grid.keyIndex(marked))
        }
        // A key's own letter is still the plain one, and no key was added.
        assertEquals('e'.code, grid.primaryCodePoint(grid.keyIndex('ệ')))
        assertEquals(GlideKeyMap.of(letters, keyWidth).keyCount, grid.keyCount)
    }

    @Test
    fun `a letter with a key of its own stays there, and one with no plain key is left out`() {
        val own = KeyCenter('đ', 600f, 90f)
        val added = VietnameseGlide.missingFrom(letters.filter { it.codePoint != 'y'.code } + own).map { it.codePoint.toChar() }
        assertFalse("đ is on a key already", 'đ' in added)
        assertFalse("there is no y to put it on", 'ý' in added)
        assertTrue('ế' in added)
    }

    @Test
    fun `the letters of a board count with the marked ones its strokes can mean`() {
        val few = setOf('d'.code, 'e'.code, 'x'.code)
        val all = VietnameseGlide.alphabet(few)
        assertTrue(all.containsAll(few + setOf('đ'.code, 'ê'.code, 'ễ'.code)))
        assertFalse('ô'.code in all)

        val engine = engine()
        val plain = letters.mapTo(HashSet()) { it.codePoint }
        assertTrue(engine.glideCoverage(plain) < GlideCoverage.THRESHOLD)
        assertEquals(1f, engine.glideCoverage(VietnameseGlide.alphabet(plain)).toFloat(), 1e-6f)
    }

    @Test
    fun `a word's plain letters keep its case`() {
        assertEquals("Duong", VietnameseGlide.plain("Đường"))
        assertEquals("VIET", VietnameseGlide.plain("VIỆT"))
        assertEquals("naïve", VietnameseGlide.plain("naïve"))
    }

    @Test
    fun `words are alike when only their marks differ`() {
        assertTrue(VietnameseGlide.alike("việt", "viết"))
        assertTrue(VietnameseGlide.alike("do", "Đó"))
        assertFalse("the same word", VietnameseGlide.alike("việt", "Việt"))
        assertFalse(VietnameseGlide.alike("việt", "việc"))
        assertFalse(VietnameseGlide.alike("the", "thee"))
    }

    @Test
    fun `a tone is taken off and the letter's own mark is not`() {
        assertEquals("viêt đương", VietnameseGlide.withoutTones("việt đường"))
        for (c in "ăâêôơư") assertTrue("$c", VietnameseGlide.takesTone(c.code))
        for (c in "aeđếx") assertFalse("$c", VietnameseGlide.takesTone(c.code))
    }

    // ---- the order on offer ----

    @Test
    fun `two words drawn alike come before the best one that is not`() {
        val read = listOf("việt", "việc", "viết", "viên", "viet", "viét")
        assertEquals(
            listOf("việt", "viết", "viet", "việc", "viét", "viên"),
            VietnameseGlide.stripOrder(read) { it },
        )
    }

    @Test
    fun `the order stays where no word is drawn like the best`() {
        val read = listOf("việc", "việt", "viết")
        assertEquals(read, VietnameseGlide.stripOrder(read) { it })
        assertEquals(emptyList<String>(), VietnameseGlide.stripOrder(emptyList<String>()) { it })
    }

    @Test
    fun `a guess in front keeps its place and the rest are held against the best reading`() {
        val read = listOf("nghiêng", "nghi", "ngủ", "nghĩ")
        assertEquals(
            listOf("nghiêng", "nghi", "nghĩ", "ngủ"),
            VietnameseGlide.stripOrder(read, best = 1) { it },
        )
    }

    // ---- what a stroke reads ----

    @Test
    fun `a stroke over plain letters reads the words with marks`() {
        val viet = engine().read("viet").map { it.word }
        assertEquals("việt", viet.first())
        assertTrue("$viet", "viết" in viet)
        assertFalse("the letters themselves are no word: $viet", "viet" in viet)
        assertEquals("đường", engine().read("duong").first().word)
    }

    @Test
    fun `nothing is read on the plain letters alone`() {
        val plain = GlideKeyMap.of(letters, keyWidth)
        val read = engine().glide(stroke("viet"), plain, keyWidth, limit = 16).map { it.word }
        assertFalse("$read", read.any { it == "việt" || it == "viết" })
    }

    @Test
    fun `the word before picks between words drawn alike`() {
        val engine = engine(seeds = "đã viết 90\n")
        assertEquals("việt", engine.read("viet").first().word)
        assertEquals("viết", engine.read("viet", after = "đã").first().word)
    }

    @Test
    fun `a pair counts under the other tone style too`() {
        val engine = engine(seeds = "xã hòa 90\n")
        assertEquals("hoa", engine.read("hoa").first().word)
        val after = engine.read("hoa", after = "xã").map { it.word }
        assertEquals("hoà", after.first())
        assertFalse("one spelling is offered: $after", "hòa" in after)
    }

    @Test
    fun `slips make room for the words the same stroke draws`() {
        val viet = engine().read("viet")
        assertTrue("${viet.map { it.word }}", viet.all { it.score.isFinite() })
        // Not where the stroke is one word's alone.
        val alone = engine().apply { tuneGlide(startRadius = 0.5f) }.read("is")
        assertEquals("is", alone.first().word)
        assertTrue("${alone.map { it.word }}", alone.any { it.word == "us" })
    }

    // ---- what a kept stroke teaches ----

    @Test
    fun `a kept word lies on the keys that were drawn`() {
        val engine = engine()
        val drawn = engine.alignGlide("viet", stroke("viet"), grid, keyWidth)
        val kept = engine.alignGlide("việt", stroke("viet"), grid, keyWidth)
        assertNotNull(kept)
        assertEquals(drawn!!.keys.toList(), kept!!.keys.toList())
        assertEquals("viet".map { grid.keyIndex(it) }, kept.keys.toList())
        // On the plain letters alone it is no word at all, and teaches nothing.
        assertNull(engine.alignGlide("việt", stroke("viet"), GlideKeyMap.of(letters, keyWidth), keyWidth))
    }

    @Test
    fun `a kept shape stands for every word the stroke draws`() {
        val layout = 0x5e1fL
        val shape = ByteArray(GlideShapeStore.POINTS) { 10 }
        val store = GlideShapeStore(null)
        store.learn(GlideShapeSample(layout, shape), "việt")

        val shared = store.forLayout(layout, vietnamese = true)!!
        assertEquals(1, shared.shapesOf("Viết").size)
        assertEquals(0f, shared.minDistance("viết", shape), 1e-6f)
        assertTrue(shared.shapesOf("việc").isEmpty())
        assertEquals(-1f, shared.minDistance("việc", shape), 0f)

        // It is still filed under the word that was kept, and shared nowhere else.
        assertTrue(store.forLayout(layout)!!.shapesOf("viết").isEmpty())
        assertEquals(1, store.countFor("việt"))
        assertEquals(0, store.countFor("viết"))
    }

    @Test
    fun `picks nudge a word and never decide it for every sentence`() {
        val outcomes = GlideOutcomes(null)
        repeat(4) { outcomes.observeAlternative("việt", "viết") }
        val pair = listOf("việt", "viết")
        assertEquals(GlideOutcomes.MAX_TAUGHT_LIFT_NATS, outcomes.view().adjustments(pair)!![1], 1e-9)
        assertEquals(
            GlideOutcomes.MAX_LIFT_NATS,
            outcomes.view().adjustments(pair, VietnameseGlide::alike)!![1],
            1e-9,
        )
        // The pick is heard where nothing else speaks, and the sentence still wins.
        val engine = engine(seeds = "đã việt 50000\n", outcomes = outcomes)
        assertEquals("viết", engine.read("viet").first().word)
        assertEquals("việt", engine.read("viet", after = "đã").first().word)
    }
}
