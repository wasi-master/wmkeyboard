package com.wasimaster.wmkeyboard.ime

import com.wasimaster.wmkeyboard.core.input.composer.CompactPinyinComposer
import com.wasimaster.wmkeyboard.core.input.composer.Composer
import com.wasimaster.wmkeyboard.core.input.composer.PinyinComposer

/**
 * Whether the two-thumb pause leaves the word alone on a Pinyin layout:
 * full Pinyin, Double Pinyin and 14-key Pinyin. A reading there has no end
 * the pause could know, so it goes on until a candidate or a space takes it
 * (45ec65bda), unless [pauseEndsPinyin] lets the pause end it as it ends a
 * word of letters.
 *
 * The typing test and the word card's spelling bar convert nothing, so a
 * pause there ends a word on any layout.
 */
internal fun pinyinHoldsPause(composer: Composer, box: CaptureTarget?, pauseEndsPinyin: Boolean): Boolean {
    if (pauseEndsPinyin) return false
    if (box == CaptureTarget.TYPING_TEST || box == CaptureTarget.WORD_SPELL) return false
    return composer === PinyinComposer || composer === CompactPinyinComposer
}
