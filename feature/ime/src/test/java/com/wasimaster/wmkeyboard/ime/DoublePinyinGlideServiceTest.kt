package com.wasimaster.wmkeyboard.ime

import com.wasimaster.wmkeyboard.core.input.composer.CompactPinyinComposer
import com.wasimaster.wmkeyboard.core.input.composer.Composer
import com.wasimaster.wmkeyboard.core.input.composer.DoublePinyinScheme
import com.wasimaster.wmkeyboard.core.input.composer.NoComposer
import com.wasimaster.wmkeyboard.core.input.composer.PinyinComposer
import com.wasimaster.wmkeyboard.core.settings.CjkSettings
import com.wasimaster.wmkeyboard.core.settings.HapticSettings
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.ime.ui.GlideVerdict
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * A stroke over Double Pinyin's keys, or over the 14-key board's, is never
 * typed as a word. Each stroke here names its word ([GlideVerdict.Word]), so
 * any path that writes words writes this one. What a stroke is read as is
 * `DoublePinyinGlideCorpusTest`'s, in `:app`.
 */
@RunWith(RobolectricTestRunner::class)
class DoublePinyinGlideServiceTest {

    /** What the field holds after two strokes, one of them across the spacebar, with glide still ready. */
    private fun glided(composer: Composer, scheme: DoublePinyinScheme): String {
        val state = glideReadyState(
            settings = KeyboardSettings(
                learnFromTyping = false,
                haptics = HapticSettings(enabled = false),
                cjk = CjkSettings(pinyinDoublePinyin = scheme),
            ),
        ).copy(composer = composer)
        val (service, editor, _) = glideKeyboard(state)
        service.onGesture(straightStroke(), glideKeyGrid(), GLIDE_KEY_WIDTH, GlideVerdict.Word("word"))
        settle { editor.text.isNotEmpty() }
        service.onGestureWords(
            listOf(straightStroke(), straightStroke()), glideKeyGrid(), GLIDE_KEY_WIDTH, GlideVerdict.Word("word"),
        )
        settle { editor.text.length > "word ".length }
        return editor.text.toString()
    }

    @Test
    fun `the strokes type their word on a layout of letters`() {
        assertEquals(true, "word" in glided(NoComposer, DoublePinyinScheme.XIAOHE))
    }

    @Test
    fun `a Double Pinyin stroke types no word`() {
        assertEquals("", glided(PinyinComposer, DoublePinyinScheme.XIAOHE))
        assertEquals("", glided(CompactPinyinComposer, DoublePinyinScheme.XIAOHE))
    }

    @Test
    fun `a 14-key stroke types nothing in full pinyin, though glide was ready for the layout before`() {
        assertEquals("", glided(CompactPinyinComposer, DoublePinyinScheme.OFF))
    }
}
