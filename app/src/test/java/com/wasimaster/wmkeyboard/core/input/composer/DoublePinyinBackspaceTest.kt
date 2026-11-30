package com.wasimaster.wmkeyboard.core.input.composer

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/** Backspace taking a whole Double Pinyin syllable, from the end and around a caret inside the reading. */
class DoublePinyinBackspaceTest {

    @Before
    fun setUp() {
        CjkConfig.doublePinyin = DoublePinyinScheme.XIAOHE
        CjkConfig.doublePinyinBackspace = true
    }

    @After
    fun reset() {
        CjkConfig.doublePinyin = DoublePinyinScheme.OFF
        CjkConfig.doublePinyinBackspace = false
        CjkConfig.customDoublePinyin = ""
        CjkConfig.pinyinShortcuts = true
    }

    private fun end(buffer: String) = PinyinComposer.backspaceBuffer(buffer)

    private fun at(buffer: String, caret: Int) = PinyinComposer.backspaceReading(buffer, caret)

    @Test
    fun aWholeSyllableGoesAndAnUnfinishedKeyGoesAlone() {
        assertEquals("ni", end("nihc"))
        assertEquals("ni", end("nih"))
        assertEquals("", end("ni"))
        assertEquals("", end("m"))
        assertEquals("", end(""))
    }

    @Test
    fun apostrophesGoWithTheSyllableAndNeverTakeAPressOfTheirOwn() {
        assertEquals("ni", end("ni'hc"))
        assertEquals("ni", end("ni'h"))
        assertEquals("ni", end("ni'hc'"))
        assertEquals("", end("ni''"))
        assertEquals("", end("'ni"))
        assertEquals("", end("''"))
    }

    @Test
    fun insideTheReadingTheSyllableBeforeTheCaretGoes() {
        assertEquals("nini" to 2, at("nihcni", 4))
        assertEquals("hcni" to 0, at("nihcni", 2))
        assertEquals("nihc" to 4, at("nihcni", 6))
        assertEquals("nihcni" to 0, at("nihcni", 0))
    }

    @Test
    fun betweenASyllablesKeysTheCaretTakesBoth() {
        // One key alone would leave "nicni", which reads as other syllables.
        assertEquals("nini" to 2, at("nihcni", 3))
        assertEquals("hcni" to 0, at("nihcni", 1))
        assertEquals("" to 0, at("ni", 1))
    }

    @Test
    fun anUnfinishedKeyBeforeTheCaretGoesAlone() {
        assertEquals("nihc" to 4, at("nihcm", 5))
    }

    @Test
    fun aSeparatorIsKeptOnlyBetweenTwoSyllables() {
        assertEquals("ni'ni" to 2, at("ni'hc'ni", 5))
        assertEquals("ni'ni" to 2, at("ni'hc'ni", 4))
        assertEquals("nini" to 2, at("ni'hc'ni", 6))
        assertEquals("hc" to 0, at("ni'hc", 2))
        assertEquals("hc" to 0, at("ni'hc", 3))
        assertEquals("ni" to 2, at("nihc'", 4))
        assertEquals("ni'hc" to 0, at("'ni'hc", 1))
    }

    @Test
    fun aStrokeFilterGoesOneStrokeAtATime() {
        assertEquals("nihc`h", end("nihc`hs"))
        assertEquals("nihc`", end("nihc`h"))
        assertEquals("nihc", end("nihc`"))
        assertEquals("nihc`s" to 5, at("nihc`hs", 6))
        assertEquals("nihchs" to 4, at("nihc`hs", 5))
    }

    @Test
    fun theReadingBeforeAStrokeFilterGoesASyllableAtATime() {
        assertEquals("ni`hs" to 2, at("nihc`hs", 4))
        assertEquals("hc`hs" to 0, at("nihc`hs", 2))
        // A filter with no reading in front of it would be plain letters.
        assertEquals("" to 0, at("ni`hs", 2))
    }

    @Test
    fun aNumberGoesOneDigitAtATime() {
        assertEquals("v12", end("v123"))
        assertEquals("v13" to 2, at("v123", 3))
        CjkConfig.pinyinShortcuts = false
        // Without the shortcuts it is four keys like any others.
        assertEquals("v1", end("v123"))
    }

    @Test
    fun aDigitSlipIsAKeyOfItsSyllable() {
        assertEquals("ni", end("nih0"))
        assertEquals("ni", end("ni6c"))
    }

    @Test
    fun aCustomSchemeGoesASyllableAtATimeAndAnEmptyOneDoesNot() {
        CjkConfig.doublePinyin = DoublePinyinScheme.CUSTOM
        CjkConfig.customDoublePinyin = "[声母]\nzh=;\n[韵母]\nao=k\ni=i"
        assertEquals("ni", end("ni;k"))
        assertEquals("ni" to 2, at("ni;k", 3))
        CjkConfig.customDoublePinyin = ""
        assertEquals("ni;", end("ni;k"))
    }

    @Test
    fun offOrInFullPinyinOneKeyGoes() {
        CjkConfig.doublePinyin = DoublePinyinScheme.OFF
        assertEquals("niha", end("nihao"))
        assertEquals("niao" to 2, at("nihao", 3))
        CjkConfig.doublePinyin = DoublePinyinScheme.XIAOHE
        CjkConfig.doublePinyinBackspace = false
        assertEquals("nih", end("nihc"))
        assertEquals("ni'", end("ni'h"))
        assertEquals("nicni" to 2, at("nihcni", 3))
    }

    @Test
    fun anotherComposersBackspaceIsWhatItWas() {
        assertEquals("niao" to 2, JyutpingComposer.backspaceReading("nihao", 3))
        assertEquals("niha" to 4, JyutpingComposer.backspaceReading("nihao", 5))
    }
}
