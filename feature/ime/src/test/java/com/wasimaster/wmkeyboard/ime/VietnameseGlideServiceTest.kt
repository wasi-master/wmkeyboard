package com.wasimaster.wmkeyboard.ime

import com.wasimaster.wmkeyboard.core.input.composer.Composer
import com.wasimaster.wmkeyboard.core.input.composer.VietnameseTelexComposer
import com.wasimaster.wmkeyboard.core.input.composer.VietnameseVniComposer
import com.wasimaster.wmkeyboard.core.layout.Key
import com.wasimaster.wmkeyboard.core.layout.KeyAction
import com.wasimaster.wmkeyboard.core.script.LanguageRegistry
import com.wasimaster.wmkeyboard.core.settings.GestureSettings
import com.wasimaster.wmkeyboard.core.settings.HapticSettings
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.ime.ui.GlideVerdict
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * A word glided on Telex or VNI is the word, and never keys that spell one.
 *
 * Their buffer holds keys (`test` is tét), so a glided word that went into it
 * would come out as another. What is glided here comes from an explicit
 * [GlideVerdict.Word], since this module has no word list to decode against;
 * what a stroke reads is `VietnameseGlideTest`'s, in `:app`.
 */
@RunWith(RobolectricTestRunner::class)
class VietnameseGlideServiceTest {

    private fun state(composer: Composer, spaceAfter: Boolean = true) = glideReadyState(
        settings = KeyboardSettings(
            learnFromTyping = false,
            haptics = HapticSettings(enabled = false),
            gesture = GestureSettings(autoSpaceAfterGlide = spaceAfter),
        ),
    ).copy(composer = composer, language = LanguageRegistry.byId("vi"))

    /** Glides [word] and waits for the commit's last line, which publishes the strip. */
    private fun WMKeyboardService.glide(word: String) {
        onGesture(straightStroke(), glideKeyGrid(), GLIDE_KEY_WIDTH, GlideVerdict.Word(word))
        settle { uiState.value.suggestions.isNotEmpty() }
    }

    private fun WMKeyboardService.press(key: Char) = onKey(Key(label = key.toString(), action = KeyAction.Text))

    @Test
    fun `a glided word goes in as it is`() {
        for (composer in listOf(VietnameseTelexComposer, VietnameseVniComposer)) {
            // Typed letter by letter on Telex, the second is tét.
            for (word in listOf("việt", "test", "were")) {
                val (service, editor, _) = glideKeyboard(state(composer))
                service.glide(word)
                assertEquals("$word ", editor.text.toString())
            }
        }
    }

    @Test
    fun `a tone key after a glide starts a word of its own`() {
        val (telex, telexField, _) = glideKeyboard(state(VietnameseTelexComposer))
        telex.glide("việt")
        telex.press('s')
        assertEquals("việt s", telexField.text.toString())

        // With no space after the glide either, the word stands.
        val (spaceless, spacelessField, _) = glideKeyboard(state(VietnameseTelexComposer, spaceAfter = false))
        spaceless.glide("việt")
        spaceless.press('s')
        assertEquals("việts", spacelessField.text.toString())
    }

    @Test
    fun `a backspace after a glide takes the word back whole`() {
        val (service, editor, _) = glideKeyboard(state(VietnameseTelexComposer))
        service.glide("việt")
        service.onKey(Key(label = "⌫", action = KeyAction.Delete))
        assertEquals("", editor.text.toString())
    }

    @Test
    fun `letters typed before a glide end as the word they spell`() {
        val (service, editor, _) = glideKeyboard(state(VietnameseTelexComposer))
        for (key in "ddax") service.press(key)
        assertEquals("đã", editor.text.toString())
        service.glide("viết")
        assertEquals("đã viết ", editor.text.toString())
    }
}
