package com.wasimaster.wmkeyboard.core.prediction

import com.wasimaster.wmkeyboard.core.input.composer.Composer
import com.wasimaster.wmkeyboard.core.input.composer.VietnameseOrthography
import com.wasimaster.wmkeyboard.core.input.composer.VietnameseTelexComposer
import com.wasimaster.wmkeyboard.core.input.composer.VietnameseVniComposer
import com.wasimaster.wmkeyboard.core.layout.BuiltInLayouts
import com.wasimaster.wmkeyboard.core.transliteration.BengaliPhoneticIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A Vietnamese word no syllable is spelled like, put right from its keys:
 * which words that may be asked of, what they become, and all the times
 * nothing may happen.
 */
class VietnameseSlipTest {

    private val words = listOf(
        "ông" to 77_125, "cùng" to 24_903, "đông" to 6_921, "nghiêng" to 420, "nghe" to 1_200, "người" to 113_164,
        "gà" to 900, "ghế" to 400, "các" to 205_308, "cạc" to 20, "đường" to 10_498, "tiếng" to 11_897,
        "được" to 300_059, "hoạch" to 39, "khuếch" to 35, "chuyện" to 1_916, "phải" to 9_000, "tải" to 800,
        "méo" to 60, "không" to 71_862, "giống" to 11_428, "bệnh" to 3_028, "bện" to 40,
    )

    private fun engine(
        list: List<Pair<String, Int>> = words,
        lexicon: UserLexicon = UserLexicon(null),
    ) = SuggestionEngine(PackedTrie.EMPTY, BengaliPhoneticIndex(emptyList()), lexicon).apply {
        customDictionary = PackedTrie.of(list)
        primaryLanguageId = VietnameseForms.LANGUAGE
        englishSources = false
    }

    private fun keysOf(buffer: String, composer: Composer) = VietnameseKeys(
        buffer,
        compose = composer::composeBuffer,
        isSyllable = VietnameseOrthography::isSyllable,
        respelled = VietnameseOrthography.respelled(composer.composeBuffer(buffer)),
        retoned = VietnameseOrthography.retoned(composer.composeBuffer(buffer)),
    )

    /** What the keyboard does: the engine is only asked about a slip. */
    private fun SuggestionEngine.decide(
        buffer: String,
        composer: Composer = VietnameseTelexComposer,
        previousWord: String? = null,
        ownCapital: Boolean = false,
    ): SuggestionEngine.CorrectionDecision {
        val composed = composer.composeBuffer(buffer)
        if (!VietnameseOrthography.isSlip(composed)) return SuggestionEngine.NO_CORRECTION
        return decideVietnameseSlip(
            composed, keysOf(buffer, composer), previousWord = previousWord, ownCapital = ownCapital,
        )
    }

    private fun assertLeftAlone(decision: SuggestionEngine.CorrectionDecision, what: String) {
        assertNull("$what became ${decision.apply}", decision.apply)
        assertNull("$what was offered ${decision.offer}", decision.offer)
    }

    @Test
    fun `only a marked word with Vietnamese parts and no syllable is a slip`() {
        for (slip in listOf("ônh", "cùnh", "ngiêng", "ghà", "gế", "càc", "hoặch", "đuòng", "nguòi", "Ônh")) {
            assertTrue(slip, VietnameseOrthography.isSlip(slip))
        }
        for (word in listOf(
            // Real syllables, listed or not.
            "ông", "mèo", "gì", "gìn", "chưn", "týp",
            // No mark: typed without them, or not Vietnamese at all.
            "tieng", "onh", "nghieng", "king", "dies", "",
            // Teen-code, abbreviations and the currency.
            "fải", "khôg", "zậy", "đkm", "đc", "đt", "đ", "dzô",
            // đ and no other mark, which some people type.
            "đuong", "đuoc",
        )) {
            assertFalse(word, VietnameseOrthography.isSlip(word))
        }
    }

    @Test
    fun `an onset or a tone that breaks a rule of spelling has another`() {
        for ((wrong, right) in listOf(
            "ngiêng" to "nghiêng", "Nge" to "nghe", "nghười" to "người", "ghà" to "gà", "gế" to "ghế", "gìm" to "ghìm",
        )) {
            assertEquals(wrong, right, VietnameseOrthography.respelled(wrong))
        }
        assertEquals(listOf("các", "cạc"), VietnameseOrthography.retoned("càc"))
        assertEquals(listOf("ghét", "ghẹt"), VietnameseOrthography.retoned("ghẻt"))
        for (word in listOf("ông", "gì", "gìn", "ônh", "fải", "đc", "")) {
            assertNull(word, VietnameseOrthography.respelled(word))
            assertEquals(word, emptyList<String>(), VietnameseOrthography.retoned(word))
        }
    }

    @Test
    fun `a rule of spelling competes with a key too many`() {
        // lafc is là and a stray c far oftener than lạc, whose tone is nowhere
        // near the key, and nghaats may be nhất with a stray g, so ngất is
        // not put in however well it follows the rule.
        val e = engine(listOf("là" to 274_244, "lạc" to 835, "lác" to 40, "nhất" to 32_342, "ngất" to 40))
        assertEquals("là", e.decide("lafc").apply)
        assertFalse("ngất" == e.decide("nghaats").apply)
    }

    @Test
    fun `one wrong, extra or swapped Telex key is put back`() {
        val e = engine()
        // h for g, twice over, and a tone key in the middle of it.
        assertEquals("ông", e.decide("oonh").apply)
        assertEquals("đông", e.decide("ddoonh").apply)
        assertEquals("cùng", e.decide("cufnh").apply)
        // A key too many, and the y that khuếch is often given.
        assertEquals("được", e.decide("dduwowchj").apply)
        assertEquals("khuếch", e.decide("khuyeechs").apply)
    }

    @Test
    fun `VNI keys are read the same way`() {
        val e = engine()
        assertEquals("ông", e.decide("o6nh", VietnameseVniComposer).apply)
        assertEquals("cùng", e.decide("cu2nh", VietnameseVniComposer).apply)
        assertEquals("nghiêng", e.decide("ngie6ng", VietnameseVniComposer).apply)
        assertEquals("các", e.decide("cac2", VietnameseVniComposer).apply)
        // With the number row up, a digit has neighbours too: 3 is hỏi, which
        // a stop cannot carry, and 5 and 1 beside it can.
        e.proximity = KeyProximity.forLayout(BuiltInLayouts.QWERTY, numberRow = true)
        assertEquals("được", e.decide("d9u7o7c4", VietnameseVniComposer).apply)
    }

    @Test
    fun `spelling rules and marks left off under a tone are put right`() {
        val e = engine()
        assertEquals("nghiêng", e.decide("ngieeng").apply)
        assertEquals("gà", e.decide("ghaf").apply)
        assertEquals("ghế", e.decide("gees").apply)
        assertEquals("người", e.decide("nghuwowif").apply)
        assertEquals("các", e.decide("cacf").apply)
        assertEquals("đường", e.decide("dduongf").apply)
        assertEquals("người", e.decide("nguoif").apply)
    }

    @Test
    fun `the capitals of the word are kept, and capitals the rule protects are left`() {
        val e = engine()
        assertEquals("Ông", e.decide("Oonh").apply)
        e.skipAllCapsAutocorrect = false
        assertEquals("ÔNG", e.decide("OONH").apply)
        e.skipAllCapsAutocorrect = true
        assertLeftAlone(e.decide("OONH"), "ÔNH")
        // Shift pressed away from the start of a sentence reads as a name.
        val name = e.decide("Oonh", ownCapital = true)
        assertNull(name.apply)
        assertEquals("Ông", name.offer)
    }

    @Test
    fun `what is no slip is never touched`() {
        val e = engine()
        for (buffer in listOf("fair", "meof", "ddkm", "ddc", "dd", "tieng", "khong", "duong", "dduong", "oong", "gif")) {
            assertLeftAlone(e.decide(buffer), buffer)
        }
    }

    @Test
    fun `nothing is made up without a word to make`() {
        // No list at all, and a list with nothing near.
        assertLeftAlone(engine(emptyList()).decide("oonh"), "ônh")
        assertLeftAlone(engine(listOf("trường" to 9_000)).decide("oonh"), "ônh")
        // A list that only holds the near word as another typo.
        assertLeftAlone(engine(listOf("ôngh" to 9_000)).decide("oonh"), "ônh")
        // A buffer too long to be one slip away from a word.
        assertTrue(VietnameseSlips.readings(keysOf("cufnhcufnhcufnh", VietnameseTelexComposer), KeyProximity.QWERTY).isEmpty())
    }

    @Test
    fun `readings as likely as each other are at most offered`() {
        val two = engine(listOf("bệnh" to 3_000, "bện" to 2_900, "bệch" to 3_000))
        // beejgh: bệnh, bệch and bện are all one key away, and as common.
        val decision = two.decide("beejnhh")
        assertNull(decision.apply)
        // Told apart by how common they are, one of them may go in.
        assertEquals("ông", engine(listOf("ông" to 77_125, "ôn" to 30)).decide("oonh").apply)
    }

    @Test
    fun `the words before can settle a close call and not make one`() {
        val list = listOf("cùng" to 3_000, "cùn" to 1_500)
        fun decided(pairs: Int): SuggestionEngine.CorrectionDecision {
            val lexicon = UserLexicon(null)
            repeat(pairs) { lexicon.learnBigram("cuối", "cùn") }
            return engine(list, lexicon).decide("cufnh", previousWord = "cuối")
        }
        // Seen once after the word before, a rarer reading still does not go
        // in on the strength of it.
        assertFalse("cùn" == decided(1).apply)
    }

    @Test
    fun `the user's own words, undos, blacklist and taught fixes come first`() {
        val lexicon = UserLexicon(null)
        lexicon.addWord("ônh", boost = 1)
        assertLeftAlone(engine(lexicon = lexicon).decide("oonh"), "an added word")

        val undone = engine()
        undone.rejectCorrection("ônh", "ông")
        assertNull(undone.decide("oonh").apply)

        val blocked = engine()
        blocked.blacklist = setOf("ông")
        assertFalse(blocked.decide("oonh").apply == "ông")

        val taught = engine()
        repeat(CorrectionMemory.APPLY_AT) {
            taught.correctionMemory.teach("ônh", "ôn", "qwerty", CorrectionMemory.Kind.PAIR_AND_HABITS)
        }
        assertEquals("ôn", taught.decide("oonh").apply)
    }

    @Test
    fun `the confidence setting is the bar`() {
        // A fix with a rival a few times rarer: in at the eager end, not at
        // the careful one.
        val list = listOf("ông" to 4_000, "ôn" to 900)
        val eager = engine(list).apply { autocorrectConfidence = SuggestionEngine.MIN_AUTOCORRECT_CONFIDENCE }
        val careful = engine(list).apply { autocorrectConfidence = SuggestionEngine.MAX_AUTOCORRECT_CONFIDENCE }
        assertEquals("ông", eager.decide("oonh").apply)
        assertNull(careful.decide("oonh").apply)
    }

    @Test
    fun `a list that counted the slip does not protect it, and one the user keeps does`() {
        // The downloaded list has real text in it, slips included.
        val filler = (0 until 60_000).map { i -> "x" + i.toString(26).map { 'a' + Character.digit(it, 26) }.joinToString("") + "q" to 50 }
        assertEquals("ông", engine(words + filler + ("ônh" to 3)).decide("oonh").apply)
        // A short list holds only words somebody meant.
        assertLeftAlone(engine(words + ("ônh" to 3)).decide("oonh"), "a listed word")
    }

    @Test
    fun `a word of another language they type is at most asked about`() {
        // "dies" is díe on Telex. Giving back a Vietnamese word is no help.
        val e = engine(listOf("dí" to 5_000)).apply {
            secondaryDictionaries = listOf(
                SecondaryDictionary("fr", PackedTrie.of(listOf("dies" to 500))),
            )
        }
        assertNull(e.decide("dies").apply)
    }

    @Test
    fun `slips are read off the layout on screen`() {
        // m and n are neighbours on QWERTY and not on Dvorak.
        val qwerty = VietnameseSlips.readings(keysOf("oomg", VietnameseTelexComposer), KeyProximity.QWERTY)
        assertEquals(FuzzyBeamSearch.COST_SUB_ADJACENT, qwerty.getValue("ông"), 0.0)
        val dvorak = KeyProximity.forLayout(BuiltInLayouts.DVORAK)
        assertFalse("ông" in VietnameseSlips.readings(keysOf("oomg", VietnameseTelexComposer), dvorak))
    }

    @Test
    fun `a tap that leaned towards the key makes its reading cheaper`() {
        val centers = mapOf('g' to TouchPoint(5f, 1.5f), 'h' to TouchPoint(6f, 1.5f))
        val model = KeyTouchModel(centers)
        fun cost(x: Float) = VietnameseSlips.readings(
            keysOf("oonh", VietnameseTelexComposer),
            KeyProximity.QWERTY,
            touch = listOf(null, null, null, TouchPoint(x, 1.5f)),
            model = model,
        ).getValue("ông")
        assertEquals(FuzzyBeamSearch.COST_SUB_ADJACENT, cost(5.5f), 1e-9)
        assertTrue(cost(6f) > cost(5.7f))
    }
}
