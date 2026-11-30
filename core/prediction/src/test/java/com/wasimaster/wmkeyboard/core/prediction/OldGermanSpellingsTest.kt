package com.wasimaster.wmkeyboard.core.prediction

import com.wasimaster.wmkeyboard.core.gesture.GesturePoint
import com.wasimaster.wmkeyboard.core.gesture.GlideKeyMap
import com.wasimaster.wmkeyboard.core.gesture.KeyCenter
import com.wasimaster.wmkeyboard.core.transliteration.BengaliPhoneticIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The German word lists and pairs hold `daß`, which is *dass* since 1996 (#481). */
class OldGermanSpellingsTest {

    /** The spellings that are right today and come close to one that is not. */
    private val right = listOf(
        "dass", "das", "muss", "bisschen", "schluss", "prozess", "kuss", "missbrauch",
        "straße", "groß", "größe", "weiß", "fuß", "füße", "außer", "draußen", "heißen", "heiß", "ließ", "maß",
        "maßnahme", "gemäß", "spaß", "reißen", "schließen", "schließlich", "gießen", "genießen", "dreißig",
        "strauß", "soße", "kloß", "gruß", "süß", "müßig", "muße", "verschleiß", "großbritannien",
        // Right in Austria, other words, names.
        "geschoß", "erdgeschoß", "löß", "schoß", "floß", "haß", "roß", "voß", "heß", "elsaß",
    )

    private fun german(
        words: List<Pair<String, Int>>,
        lexicon: UserLexicon = UserLexicon(null),
        language: String = "de",
    ): SuggestionEngine = SuggestionEngine(PackedTrie.EMPTY, BengaliPhoneticIndex(emptyList()), lexicon).apply {
        englishSources = false
        primaryLanguageId = language
        customDictionary = PackedTrie.of(words)
    }

    @Test fun everyWordIsWrittenInLowerCaseWithItsEszett() {
        assertTrue(OldGermanSpellings.words.size > 400)
        for (word in OldGermanSpellings.words) {
            assertTrue(word, 'ß' in word && word == word.lowercase())
        }
        for (word in right) assertFalse(word, word in OldGermanSpellings)
    }

    @Test fun noneIsOffered() {
        val engine = german(OldGermanSpellings.words.map { it to 5000 })
        for (word in OldGermanSpellings.words) {
            assertTrue(word, engine.suppresses(word))
            val strip = engine.suggest(word.dropLast(1), previousWord = null)
            assertFalse("$word in $strip", strip.any { it.equals(word, ignoreCase = true) })
        }
    }

    @Test fun theSpellingsOfTodayStillComeUp() {
        val engine = german(right.map { it to 1000 } + listOf("daß" to 5000, "muß" to 5000, "schluß" to 5000))
        for (word in right) {
            assertFalse(word, engine.suppresses(word))
            assertTrue(word, word in engine.suggest(word, previousWord = null, limit = 12))
        }
        assertTrue("schluss" in engine.suggest("schlu", previousWord = null))
        assertFalse("schluß" in engine.suggest("schlu", previousWord = null))
        assertFalse("daß" in engine.suggest("dass", previousWord = null))
    }

    @Test fun noneIsANextWord() {
        val lexicon = UserLexicon(null)
        repeat(3) {
            lexicon.learnBigram("ich", "muß")
            lexicon.learnBigram("ich", "muss")
        }
        val next = german(listOf("muss" to 100, "muß" to 100), lexicon).suggest("", previousWord = "ich")
        assertTrue("$next", "muss" in next)
        assertFalse("$next", "muß" in next)
    }

    @Test fun noneIsWhatAutocorrectWrites() {
        assertNull(german(listOf("mißbrauch" to 100_000)).decideCorrection("mißbrauvh").apply)
        assertNull(german(listOf("mißbrauch" to 100_000)).decideCorrection("mißbrauvh").offer)
    }

    /** Typed, it stays, however far its modern spelling outnumbers it and whether or not a list holds it. */
    @Test fun typedItStands() {
        val modern = OldGermanSpellings.words.map { it.replace('ß', 's') to 1_000_000 }
        val listed = german(modern + OldGermanSpellings.words.map { it to 1 })
        val unlisted = german(modern)
        for (word in OldGermanSpellings.words) {
            assertEquals(word, SuggestionEngine.NO_CORRECTION, listed.decideCorrection(word))
            assertEquals(word, SuggestionEngine.NO_CORRECTION, unlisted.decideCorrection(word))
            assertTrue(word, unlisted.keepsOldSpelling(word))
        }
    }

    @Test fun oneTheUserAddedIsOfferedAgain() {
        val lexicon = UserLexicon(null).apply { addWord("daß") }
        val engine = german(listOf("daß" to 100, "das" to 100), lexicon)
        assertFalse(engine.suppresses("daß"))
        assertTrue("daß" in engine.suggest("da", previousWord = null))

        val platform = german(listOf("muß" to 100))
        platform.systemDictionary = PackedTrie.of(listOf("muß" to 250))
        assertFalse(platform.suppresses("muß"))
    }

    /** Autocorrect's own words are learned like any other, so having learned one is not asking for it. */
    @Test fun oneOnlyLearnedIsNot() {
        val lexicon = UserLexicon(null).apply { learnWord("daß", count = 20, langId = "de") }
        assertTrue(german(listOf("daß" to 100), lexicon).suppresses("daß"))
    }

    @Test fun aFixTaughtIntoOneIsStillApplied() {
        val engine = german(listOf("das" to 100))
        repeat(2) { engine.correctionMemory.teach("dss", "daß", "qwertz", CorrectionMemory.Kind.PAIR_ONLY) }
        assertEquals("daß", engine.shouldAutocorrect("dss"))
    }

    @Test fun onlyGermanIsAsked() {
        val words = listOf("muß" to 100)
        assertFalse(german(words, language = "nl").suppresses("muß"))
        // Riding beside a language that does not have the word, German is what it is.
        val beside = german(listOf("moet" to 100), language = "nl").apply {
            secondaryDictionaries = listOf(SecondaryDictionary("de", PackedTrie.of(words)))
        }
        assertTrue(beside.suppresses("muß"))
        // Beside one that does, it is that language's word.
        val shared = german(words, language = "nds").apply {
            secondaryDictionaries = listOf(SecondaryDictionary("de", PackedTrie.of(words)))
        }
        assertFalse(shared.suppresses("muß"))
    }

    @Test fun noneIsWhatAGlideWrites() {
        val keyWidth = 60f
        val keys = buildList {
            "qwertzuiopß".forEachIndexed { i, c -> add(KeyCenter(c, 30f + i * 60f, 30f)) }
            "asdfghjkl".forEachIndexed { i, c -> add(KeyCenter(c, 60f + i * 60f, 90f)) }
            "yxcvbnm".forEachIndexed { i, c -> add(KeyCenter(c, 90f + i * 60f, 150f)) }
        }
        val centers = keys.associateBy { it.codePoint }
        val anchors = "daß".map { centers.getValue(it.code) }
        val stroke = anchors.zipWithNext().flatMap { (a, b) ->
            (0..10).map { GesturePoint(a.x + it / 10f * (b.x - a.x), a.y + it / 10f * (b.y - a.y)) }
        }
        val read = german(listOf("daß" to 5000, "das" to 5000))
            .glide(stroke, GlideKeyMap.of(keys, keyWidth), keyWidth, limit = 6)
        assertFalse(read.any { it.word == "daß" })
    }
}
