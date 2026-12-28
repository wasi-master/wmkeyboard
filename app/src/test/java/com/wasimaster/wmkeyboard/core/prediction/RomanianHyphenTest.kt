package com.wasimaster.wmkeyboard.core.prediction

import com.wasimaster.wmkeyboard.core.transliteration.BengaliPhoneticIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Romanian typed and swiped without its hyphens (#1990). Counts are the `ro_full` list's own. */
class RomanianHyphenTest {

    private fun romanian(languageId: String = "ro"): SuggestionEngine {
        val e = SuggestionEngine(PackedTrie.EMPTY, BengaliPhoneticIndex(emptyList()), UserLexicon(null))
        e.customDictionary = PackedTrie.of(
            listOf(
                "m-am" to 287_116, "mam" to 544,
                "l-am" to 213_577, "lam" to 623,
                "n-am" to 264_703, "nam" to 756,
                "dă-mi" to 78_738, "da-mi" to 13_916, "dami" to 146,
                "ți-o" to 17_257,
                "ne-am" to 117_612, "neam" to 563,
                "să-i" to 269_515, "săi" to 10_126, "sai" to 2_197,
                "s-a" to 604_547, "sa" to 1_344_576,
                "i-ar" to 5_000, "iar" to 400_000,
            ),
        )
        e.primaryLanguageId = languageId
        return e
    }

    @Test fun theHyphenIsPutBack() {
        val e = romanian()
        for ((typed, written) in listOf(
            "mam" to "m-am", "lam" to "l-am", "nam" to "n-am", "dami" to "dă-mi", "tio" to "ți-o", "Mam" to "M-am",
        )) {
            assertEquals(typed, written, e.elide(typed))
        }
    }

    @Test fun aWordOfItsOwnIsOnlyOffered() {
        val e = romanian()
        for ((typed, offer) in listOf("neam" to "ne-am", "sai" to "să-i")) {
            assertNull(typed, e.elide(typed))
            assertEquals(typed, offer, e.apostropheOffer(typed))
        }
        assertNull(e.elide("iar"))
        assertNull(e.apostropheOffer("iar"))
    }

    @Test fun theStripLeadsWithWhatTheSpaceBarWrites() {
        assertEquals("m-am", romanian().suggest("mam", previousWord = null).first())
        assertTrue("ne-am" in romanian().suggest("neam", previousWord = null))
    }

    @Test fun noOtherLanguageIsReadThisWay() {
        assertNull(romanian("pl").elide("mam"))
    }
}
