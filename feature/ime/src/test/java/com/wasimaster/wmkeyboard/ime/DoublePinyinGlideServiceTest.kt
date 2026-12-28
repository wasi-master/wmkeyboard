package com.wasimaster.wmkeyboard.ime

import com.wasimaster.wmkeyboard.core.input.composer.CjkDictionaries
import com.wasimaster.wmkeyboard.core.input.composer.CompactPinyinComposer
import com.wasimaster.wmkeyboard.core.input.composer.Composer
import com.wasimaster.wmkeyboard.core.input.composer.ConversionDictionary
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

    /** What the field holds once `ni` is tapped under two-thumb typing and the all-thumbs-up pause runs out. */
    private fun pausedAfterTaps(composer: Composer, scheme: DoublePinyinScheme = DoublePinyinScheme.XIAOHE): String {
        val settings = TwoThumbKit.settings(allUp = true)
            .copy(cjk = CjkSettings(pinyinDoublePinyin = scheme))
        val (service, editor) = TwoThumbKit.keyboard(settings)
        seedState(service, glideReadyState(settings = settings).copy(composer = composer))
        TwoThumbKit.tap(service, "n")
        TwoThumbKit.tap(service, "i")
        TwoThumbKit.drain(service)
        TwoThumbKit.allUpPause(service)
        return editor.text.toString()
    }

    @Test
    fun `the two-thumb pause ends a word of letters`() {
        assertEquals("ni ", pausedAfterTaps(NoComposer))
    }

    @Test
    fun `the two-thumb pause leaves a Double Pinyin reading open`() {
        for (composer in listOf(PinyinComposer, CompactPinyinComposer)) {
            assertEquals("a space ended the reading", false, pausedAfterTaps(composer).endsWith(" "))
        }
    }

    @Test
    fun `the two-thumb pause leaves a full Pinyin reading open too`() {
        assertEquals("a space ended the reading", false, pausedAfterTaps(PinyinComposer, DoublePinyinScheme.OFF).endsWith(" "))
    }

    /** Whether glide is ready once the gate has been asked about [composer], with a word list whose letters are all on the keys. */
    private fun readyAfterGate(
        composer: Composer,
        before: Boolean,
        scheme: DoublePinyinScheme = DoublePinyinScheme.XIAOHE,
    ): Boolean {
        val settings = KeyboardSettings(
            learnFromTyping = false,
            // Off, so the gate builds no spellings of its own.
            gestureTyping = false,
            cjk = CjkSettings(pinyinDoublePinyin = scheme),
        )
        val (service, _) = TwoThumbKit.keyboard(settings)
        seedState(service, glideReadyState(glideReady = before, settings = settings).copy(composer = composer))
        TwoThumbKit.plantDictionary(service, "hello" to 200, "world" to 150, "keyboard" to 100, languageId = "en")
        WMKeyboardService::class.java.getDeclaredMethod("startGlideReadinessWatcher").apply {
            isAccessible = true
            invoke(service)
        }
        settle { service.uiState.value.glideReady != before }
        return service.uiState.value.glideReady
    }

    @Test
    fun `the gate is ready on those words for a layout of letters`() {
        assertEquals(true, readyAfterGate(NoComposer, before = false))
    }

    @Test
    fun `the gate is never ready on those words for Double Pinyin with no codes built`() {
        assertEquals(false, readyAfterGate(PinyinComposer, before = true))
        assertEquals(false, readyAfterGate(CompactPinyinComposer, before = true))
    }

    @Test
    fun `the gate is not ready on those words for full Pinyin whose spellings are still to be built`() {
        CjkDictionaries.pinyin = ConversionDictionary.parse(sequenceOf("ni\t你\t100"))
        try {
            assertEquals(false, readyAfterGate(PinyinComposer, before = true, scheme = DoublePinyinScheme.OFF))
        } finally {
            CjkDictionaries.pinyin = ConversionDictionary.EMPTY
        }
        // With no table there is nothing to wait for.
        assertEquals(true, readyAfterGate(PinyinComposer, before = false, scheme = DoublePinyinScheme.OFF))
    }

    /** Whether there are Double Pinyin keys to read a stroke by in [change]'s state. */
    private fun hasPlan(change: (KeyboardUiState) -> KeyboardUiState = { it }): Boolean {
        val settings = KeyboardSettings(cjk = CjkSettings(pinyinDoublePinyin = DoublePinyinScheme.XIAOHE))
        val (service, _) = TwoThumbKit.keyboard(settings)
        val state = change(glideReadyState(settings = settings).copy(composer = PinyinComposer))
        return WMKeyboardService::class.java.getDeclaredMethod("doublePinyinPlan", KeyboardUiState::class.java).run {
            isAccessible = true
            invoke(service, state) != null
        }
    }

    @Test
    fun `the typing test and the word card take no Double Pinyin strokes`() {
        assertEquals(true, hasPlan())
        assertEquals(false, hasPlan { it.copy(panel = PanelMode.TYPING_TEST) })
        assertEquals(false, hasPlan { it.copy(wordSpell = WordSpell(word = "ni", draft = "ni")) })
    }

    @Test
    fun `a stroke goes to the app when a box over the word card has handed it the keys`() {
        assertEquals(
            true,
            hasPlan { state ->
                val over = state.copy(wordSpell = WordSpell(word = "ni", draft = "ni"), panel = PanelMode.CALCULATOR)
                assertEquals(CaptureTarget.CALC, over.captureTarget())
                over.copy(captureToApp = over.panelFieldKey()).also { assertEquals(null, it.captureTarget()) }
            },
        )
    }

    @Test
    fun `a 14-key stroke types nothing in full pinyin, though glide was ready for the layout before`() {
        assertEquals("", glided(CompactPinyinComposer, DoublePinyinScheme.OFF))
    }
}
