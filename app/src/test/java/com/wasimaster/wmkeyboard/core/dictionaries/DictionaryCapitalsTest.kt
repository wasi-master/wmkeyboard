package com.wasimaster.wmkeyboard.core.dictionaries

import com.wasimaster.wmkeyboard.core.prediction.MappedTrie
import com.wasimaster.wmkeyboard.core.prediction.PackedTrie
import com.wasimaster.wmkeyboard.core.prediction.PackedTrieCodec
import com.wasimaster.wmkeyboard.core.prediction.SecondaryDictionary
import com.wasimaster.wmkeyboard.core.prediction.SuggestionEngine
import com.wasimaster.wmkeyboard.core.prediction.UserLexicon
import com.wasimaster.wmkeyboard.core.prediction.WordKey
import com.wasimaster.wmkeyboard.core.transliteration.BengaliPhoneticIndex
import java.io.File
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Issue #481: a list's capitals are folded out of its keys and kept beside it. */
class DictionaryCapitalsTest {

    private fun fold(vararg words: String): Pair<Array<String?>, PackedTrie?> {
        val array = arrayOfNulls<String>(words.size)
        words.forEachIndexed { i, word -> array[i] = word }
        return array to DictionaryCapitals.fold(array, words.size).capitals
    }

    @Test fun capitalizedWordsAreKeyedInLowerCase() {
        val (words, _) = fold("der", "Zeit", "Haus", "USA")
        assertArrayEquals(arrayOf("der", "zeit", "haus", "usa"), words)
    }

    @Test fun theCapitalComesBackFromTheKey() {
        val (_, capitals) = fold("der", "Zeit", "USA", "iPhone", "McDonald", "Österreich")
        capitals!!
        assertEquals("Zeit", DictionaryCapitals.spelling(capitals, "zeit"))
        assertEquals("USA", DictionaryCapitals.spelling(capitals, "usa"))
        assertEquals("iPhone", DictionaryCapitals.spelling(capitals, "iphone"))
        assertEquals("McDonald", DictionaryCapitals.spelling(capitals, "mcdonald"))
        assertEquals("Österreich", DictionaryCapitals.spelling(capitals, "österreich"))
        assertNull(DictionaryCapitals.spelling(capitals, "der"))
    }

    @Test fun aWordListedBothWaysKeepsNoCapital() {
        val (_, capitals) = fold("Essen", "essen", "may", "May", "Berlin")
        capitals!!
        assertNull(DictionaryCapitals.spelling(capitals, "essen"))
        assertNull(DictionaryCapitals.spelling(capitals, "may"))
        assertEquals("Berlin", DictionaryCapitals.spelling(capitals, "berlin"))
    }

    @Test fun aLowerCaseListHasNoCapitals() {
        assertNull(fold("ich", "sie", "das").second)
    }

    @Test fun aCountedListTakesTheCuratedListsCapitals() {
        val curated = arrayOf<String?>("Haus", "Zeit", "Essen", "essen", "Zypern")
        val own = arrayOf<String?>("haus", "zeit", "essen", "McDonald")
        val ownShapes = DictionaryCapitals.shapesOf(own, own.size)
        val list = PackedTrie.of(own.map { it!! to 10 })

        val lent = DictionaryCapitals.lent(curated, curated.size) { list.contains(it) }

        val capitals = DictionaryCapitals.trieOf(lent + ownShapes)!!

        assertEquals("Haus", DictionaryCapitals.spelling(capitals, "haus"))
        assertEquals("Zeit", DictionaryCapitals.spelling(capitals, "zeit"))
        assertEquals("McDonald", DictionaryCapitals.spelling(capitals, "mcdonald"))
        // Both ways in the curated list, and not in the counted one at all.
        assertNull(DictionaryCapitals.spelling(capitals, "essen"))
        assertNull(DictionaryCapitals.spelling(capitals, "zypern"))
    }

    private fun engine(): SuggestionEngine {
        val (words, capitals) = fold("der", "Haus", "Zeit", "essen", "Essen", "haben")
        val list = PackedTrie.of(words.map { it!! to 100 })
        return SuggestionEngine(PackedTrie.EMPTY, BengaliPhoneticIndex(emptyList()), UserLexicon(null)).apply {
            englishSources = false
            primaryLanguageId = "de"
            customDictionary = list
            dictionaryCapitals = mapOf("de" to capitals!!)
        }
    }

    @Test fun aNounTypedInLowerCaseCommitsWithItsCapital() {
        val engine = engine()
        assertEquals("Haus", engine.shouldAutocorrect("haus"))
        assertNull(engine.shouldAutocorrect("haben"))
        assertNull(engine.shouldAutocorrect("essen"))
        // Shifted by hand, or by the start of a sentence: already as wanted.
        assertNull(engine.shouldAutocorrect("Haus"))
    }

    /** #1539: a noun typed without its umlauts is corrected to the noun, capital and all. */
    @Test fun aCorrectionToANounTakesTheNounsCapital() {
        val (words, capitals) = fold("der", "Frühstück", "Tür", "früh")
        val list = PackedTrie.of(words.map { it!! to 100 })
        val engine = SuggestionEngine(PackedTrie.EMPTY, BengaliPhoneticIndex(emptyList()), UserLexicon(null)).apply {
            englishSources = false
            primaryLanguageId = "de"
            customDictionary = list
            dictionaryCapitals = mapOf("de" to capitals!!)
        }
        assertEquals("Frühstück", engine.shouldAutocorrect("fruhstuck"))
        // A shifted word keeps the case it was given.
        assertEquals("Frühstück", engine.shouldAutocorrect("Fruhstuck"))
        engine.dictionaryCapitalsEnabled = false
        assertEquals("frühstück", engine.shouldAutocorrect("fruhstuck"))
    }

    /** The Vietnamese list quotes "Hell" as a name; English, also typed, has the word. */
    @Test fun aForeignWordOfTheVietnameseListIsSpelledByTheLanguageItIsFrom() {
        val (words, capitals) = fold("Hell", "London", "Hà", "Vaughan")
        fun vietnamese(withEnglish: Boolean) =
            SuggestionEngine(PackedTrie.EMPTY, BengaliPhoneticIndex(emptyList()), UserLexicon(null)).apply {
                englishSources = false
                primaryLanguageId = "vi"
                customDictionary = PackedTrie.of(words.map { it!! to 100 })
                dictionaryCapitals = mapOf("vi" to capitals!!, "en" to fold("London").second!!)
                if (withEnglish) {
                    secondaryDictionaries = listOf(
                        SecondaryDictionary("en", PackedTrie.of(listOf("hell" to 100, "london" to 100))),
                    )
                }
            }
        val both = vietnamese(withEnglish = true)
        assertEquals("hell", both.displayOf("hell"))
        assertEquals("London", both.displayOf("london"))
        assertEquals("Hà", both.displayOf("hà"))
        assertEquals("English does not have it", "Vaughan", both.displayOf("vaughan"))
        assertEquals("Hell", vietnamese(withEnglish = false).displayOf("hell"))
    }

    /** #1341: an app on No automatic capitals gets none from the strip or the space bar either. */
    @Test fun anAppWithoutAutomaticCapitalsGetsNone() {
        val engine = engine().apply { automaticCapitals = false }
        assertEquals("haus", engine.displayOf("haus"))
        assertEquals("haus", engine.displayOf("Haus"))
        assertNull(engine.spaceCapital("haus", apostrophes = true, corrects = true))
        assertNull(engine.shouldAutocorrect("haus"))
        assertEquals("an address is stored text", "Haus@Zeit.de", engine.displayOf("Haus@Zeit.de"))
        engine.automaticCapitals = true
        assertEquals("Haus", engine.displayOf("haus"))
    }

    @Test fun aSpellingKeptOnPurposeOutlivesAnAppWithoutCapitals() {
        val words = UserLexicon(null)
        words.addWord("Haus")
        words.pinCase("haus", true)
        val engine = SuggestionEngine(PackedTrie.EMPTY, BengaliPhoneticIndex(emptyList()), words).apply {
            primaryLanguageId = "de"
            automaticCapitals = false
        }
        assertEquals("Haus", engine.displayOf("haus"))
    }

    @Test fun theSwitchTurnsItOff() {
        val engine = engine().apply { dictionaryCapitalsEnabled = false }
        assertNull(engine.shouldAutocorrect("haus"))
    }

    /**
     * #1359: with Autocorrect off, a Space asks for the capital alone, the
     * way the strip already asks, and gets the list's. The switch still rules
     * it, and a capital taken back is not given again straight away.
     */
    @Test fun aNounTakesItsCapitalAtASpaceWithAutocorrectOff() {
        val engine = engine()
        assertEquals("Haus", engine.spaceCapital("haus", apostrophes = false, corrects = true))
        assertNull(engine.spaceCapital("haben", apostrophes = false, corrects = true))
        assertNull(engine.spaceCapital("essen", apostrophes = false, corrects = true))
        assertNull(engine.spaceCapital("Haus", apostrophes = false, corrects = true))
        engine.rejectCorrection("haus", "Haus")
        assertNull(engine.spaceCapital("haus", apostrophes = false, corrects = true))
        val off = engine().apply { dictionaryCapitalsEnabled = false }
        assertNull(off.spaceCapital("haus", apostrophes = false, corrects = true))
    }

    @Test fun aSecondLanguageDoesNotCapitalizeThePrimarysWords() {
        val (_, german) = fold("Gift", "Haus")
        val english = PackedTrie.of(listOf("gift" to 100, "house" to 100))
        val engine = SuggestionEngine(english, BengaliPhoneticIndex(emptyList()), UserLexicon(null)).apply {
            dictionaryCapitals = mapOf("de" to german!!)
            secondaryDictionaries = listOf(
                SecondaryDictionary("de", PackedTrie.of(listOf("gift" to 100, "haus" to 100))),
            )
        }
        assertNull(engine.shouldAutocorrect("gift"))
        assertEquals("Haus", engine.shouldAutocorrect("haus"))
    }

    /** AOSP's Polish list spells `pan` only as the acronym `PAN`; the word is lower case. */
    @Test fun aCommonWordTheListOnlySpellsInCapitalsStaysLowerCase() {
        val (folded, polish) = fold("PAN", "FBI", "dom")
        val list = PackedTrie.of(folded.filterNotNull().map { it.lowercase() to 100 })
        val engine = SuggestionEngine(list, BengaliPhoneticIndex(emptyList()), UserLexicon(null)).apply {
            primaryLanguageId = "pl"
            customDictionary = list
            dictionaryCapitals = mapOf("pl" to polish!!)
        }
        assertNull(engine.shouldAutocorrect("pan"))
        assertEquals("FBI", engine.shouldAutocorrect("fbi"))
        assertEquals(true, DictionaryCapitals.writtenLowerCase("pl", "pan"))
        assertEquals(false, DictionaryCapitals.writtenLowerCase("en", "pan"))
    }

    /** An English engine over [words], spelled as a downloaded list spells them. */
    private fun downloadedEnglish(vararg words: String, lexicon: UserLexicon = UserLexicon(null)): SuggestionEngine {
        val (folded, capitals) = fold(*words)
        val list = PackedTrie.of(folded.filterNotNull().distinct().map { it to 100 })
        return SuggestionEngine(list, BengaliPhoneticIndex(emptyList()), lexicon).apply {
            primaryLanguageId = "en"
            dictionaryCapitals = mapOf("en" to capitals!!)
        }
    }

    /** #1359: AOSP lists `separation` small and `Separation's` only with a capital. */
    @Test fun aPossessiveOfAnOrdinaryWordStaysSmall() {
        val engine = downloadedEnglish(
            "separation", "Separation's", "ultimatum", "ULTIMATUM's", "ALSO-RANS", "NUTRITIOUSNESS",
        )
        assertEquals("separation's", engine.displayOf("separation's"))
        assertEquals("ultimatum's", engine.displayOf("ultimatum's"))
        assertEquals("also-rans", engine.displayOf("also-rans"))
        assertEquals("nutritiousness", engine.displayOf("nutritiousness"))
        assertNotEquals("Separation's", engine.shouldAutocorrect("separation's"))
        assertNotEquals("ALSO-RANS", engine.shouldAutocorrect("also-rans"))
    }

    /** The names written the same way keep theirs, whether or not their base is listed in capitals. */
    @Test fun aPossessiveOfANameKeepsItsCapital() {
        val engine = downloadedEnglish(
            "apple", "Apple", "Apple's", "NASA", "NASA's", "john", "John", "John's", "iPhone", "iPhone's",
            "may", "May", "May's", "marvel", "Marvel's", "musk", "Musk's", "surrey", "Surrey's", "UK",
        )
        for (name in listOf("Apple's", "NASA's", "John's", "iPhone's", "May's", "Marvel's", "Musk's", "Surrey's", "UK")) {
            assertEquals(name, engine.displayOf(name.lowercase()))
        }
    }

    /** A capital the user pinned on such a possessive is theirs, and a name of the user's own stays one. */
    @Test fun aPossessivesOwnCapitalIsKept() {
        val lexicon = UserLexicon(null).apply { addWord("Separation's") }
        assertEquals(
            "Separation's",
            downloadedEnglish("separation", "Separation's", lexicon = lexicon).displayOf("separation's"),
        )
    }

    /** The possessives are English's: nothing else about the word, or another language, is asked. */
    @Test fun onlyEnglishPossessivesAreAnswered() {
        assertEquals(true, DictionaryCapitals.writtenLowerCase("en", "separation's"))
        assertEquals(true, DictionaryCapitals.writtenLowerCase("en_gb", "damage's"))
        assertEquals(false, DictionaryCapitals.writtenLowerCase("en", "separation"))
        assertEquals(false, DictionaryCapitals.writtenLowerCase("en", "'s"))
        assertEquals(false, DictionaryCapitals.writtenLowerCase("de", "separation's"))
    }

    /** Polish `si` is się far oftener than the acronym SI the list also holds. */
    @Test fun anAcronymTypedInSmallLettersGivesWayToTheWordItBegins() {
        val (folded, polish) = fold("SI", "się", "sierpnia")
        val list = PackedTrie.of(listOf("si" to 106, "się" to 202, "sierpnia" to 150))
        val engine = SuggestionEngine(list, BengaliPhoneticIndex(emptyList()), UserLexicon(null)).apply {
            primaryLanguageId = "pl"
            customDictionary = list
            dictionaryCapitals = mapOf("pl" to polish!!)
        }
        val strip = engine.suggest("si", previousWord = null)
        assertEquals("się", strip.first())
        assertEquals(true, "SI" in strip)
        assertEquals(3, folded.size)
    }

    /** #517: English's bundled list is lower case, so its capitals ship beside it. */
    @Test fun theBundledCapitalsNameTheDaysForTheBundledList() {
        val english = PackedTrie.of(listOf("monday" to 100, "london" to 100, "will" to 100))
        val shipped = DictionaryCapitals.ofSpellings(sequenceOf("# comment", "Monday", "London", ""))!!
        val engine = SuggestionEngine(english, BengaliPhoneticIndex(emptyList()), UserLexicon(null)).apply {
            primaryLanguageId = "en"
            bundledCapitals = mapOf("en" to shipped)
        }
        assertEquals("Monday", engine.shouldAutocorrect("monday"))
        assertEquals("London", engine.shouldAutocorrect("london"))
        assertNull(engine.shouldAutocorrect("will"))
        engine.dictionaryCapitalsEnabled = false
        assertNull(engine.shouldAutocorrect("monday"))
    }

    /** They are packed into a file at the first start, and mapped from it after that. */
    @Test fun theBundledCapitalsSpellTheSameFromAFile() {
        val text = File("src/main/assets/dictionaries/en_caps.txt")
        val heap = text.bufferedReader().useLines(DictionaryCapitals::ofSpellings)!!
        val file = File.createTempFile("en_caps", ".wmdict").apply { deleteOnExit() }
        file.outputStream().use { PackedTrieCodec.write(heap, it) }
        val mapped = MappedTrie.open(file)!!
        assertEquals(heap.wordCount, mapped.wordCount)
        for (line in text.readLines()) {
            val key = WordKey.of(line.trim())
            if (key.isEmpty() || key.startsWith("#")) continue
            for (word in listOf(key, key + "q", key.dropLast(1))) {
                assertEquals(word, DictionaryCapitals.spelling(heap, word), DictionaryCapitals.spelling(mapped, word))
            }
        }
    }

    private fun english(lexicon: UserLexicon = UserLexicon(null)): SuggestionEngine {
        val list = PackedTrie.of(listOf("i" to 100, "will" to 100, "the" to 100))
        val shipped = DictionaryCapitals.ofSpellings(sequenceOf("I", "I'm"))!!
        return SuggestionEngine(list, BengaliPhoneticIndex(emptyList()), lexicon).apply {
            primaryLanguageId = "en"
            bundledCapitals = mapOf("en" to shipped)
        }
    }

    /** #620: the lone "i" is in the bundled capitals, so autocorrect writes "I". */
    @Test fun aLoneIIsCapitalized() {
        assertEquals("I", english().shouldAutocorrect("i"))
        assertNull(english().shouldAutocorrect("the"))
    }

    /** #620: adding "I" by hand pinned it, and a pinned word used to be skipped. */
    @Test fun aCapitalAddedByHandStillCommits() {
        val lexicon = UserLexicon(null).apply { addWord("I") }
        assertEquals("I", english(lexicon).shouldAutocorrect("i"))
        // A name the user added does not capitalize a word the list writes in small letters.
        lexicon.addWord("Will")
        assertNull(english(lexicon).shouldAutocorrect("will"))
        // One no list knows is the user's to spell.
        lexicon.addWord("Wasi")
        assertEquals("Wasi", english(lexicon).shouldAutocorrect("wasi"))
    }

    /** A lone "i" learned in small letters is the word as typed, not a choice to keep it small. */
    @Test fun aLoneILearnedInSmallLettersIsStillCapitalized() {
        val lexicon = UserLexicon(null).apply { learnWord("i", count = 3) }
        assertEquals("I", english(lexicon).shouldAutocorrect("i"))
    }

    /**
     * An undo holds for the run of typing that earned it. Remembered past it,
     * one undo only handicaps the capital, so it fires again and can be kept.
     */
    @Test fun oneUndoOfTheCapitalHoldsForItsRunOnly() {
        val engine = english()
        engine.rejectCorrection("i", "I")
        assertNull(engine.shouldAutocorrect("i"))
        engine.correctionStats.endFieldSession()
        assertEquals("I", engine.shouldAutocorrect("i"))
    }

    @Test fun aCapitalFromAndroidsDictionaryCommitsForAnUnlistedWord() {
        val engine = english().apply {
            systemWordCases = mapOf("wasi" to "Wasi", "will" to "Will")
        }
        assertEquals("Wasi", engine.shouldAutocorrect("wasi"))
        assertNull(engine.shouldAutocorrect("will"))
    }
}
