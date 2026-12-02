package com.wasimaster.wmkeyboard.ime

import com.wasimaster.wmkeyboard.core.input.composer.CompactPinyinComposer
import com.wasimaster.wmkeyboard.core.input.composer.NoComposer
import com.wasimaster.wmkeyboard.core.input.composer.PinyinComposer
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PinyinPauseTest {

    @Test
    fun `by default the pause leaves every Pinyin layout open`() {
        assertTrue(pinyinHoldsPause(PinyinComposer, null, pauseEndsPinyin = false))
        assertTrue(pinyinHoldsPause(CompactPinyinComposer, null, pauseEndsPinyin = false))
    }

    @Test
    fun `the switch lets the pause end a Pinyin word`() {
        assertFalse(pinyinHoldsPause(PinyinComposer, null, pauseEndsPinyin = true))
        assertFalse(pinyinHoldsPause(CompactPinyinComposer, null, pauseEndsPinyin = true))
    }

    @Test
    fun `a layout of letters is never held`() {
        assertFalse(pinyinHoldsPause(NoComposer, null, pauseEndsPinyin = false))
    }

    @Test
    fun `boxes that convert nothing are never held`() {
        assertFalse(pinyinHoldsPause(PinyinComposer, CaptureTarget.TYPING_TEST, pauseEndsPinyin = false))
        assertFalse(pinyinHoldsPause(CompactPinyinComposer, CaptureTarget.WORD_SPELL, pauseEndsPinyin = false))
    }
}
