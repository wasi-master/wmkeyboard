package com.wasimaster.wmkeyboard.ime

import com.wasimaster.wmkeyboard.core.layout.BuiltInLayouts
import com.wasimaster.wmkeyboard.core.layout.LayoutSpec
import com.wasimaster.wmkeyboard.core.script.ComposerType
import com.wasimaster.wmkeyboard.core.script.FancyStyles
import com.wasimaster.wmkeyboard.core.script.LanguageRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The typing test keeps the user's layout whenever it can type the prompt (#1763). */
class TypingTestLayoutsTest {

    private val dvorak = BuiltInLayouts.DVORAK
    private val avro = BuiltInLayouts.AVRO

    /** The user's own keys for a language; only what decides the rule matters. */
    private fun layout(langId: String, composer: ComposerType? = null): LayoutSpec =
        dvorak.copy(id = "test_$langId", langId = langId, composer = composer)

    private fun language(id: String) = LanguageRegistry.byId(id)

    private fun canType(keys: LayoutSpec, id: String, own: LayoutSpec = layout(id)) =
        canTypeTestLanguage(keys, language(id), own)

    @Test
    fun `a latin layout types every language in latin letters`() {
        assertTrue(canType(dvorak, "en"))
        assertTrue(canType(dvorak, "es"))
        assertTrue(canType(dvorak, "hi_rom"))
    }

    @Test
    fun `a latin layout cannot type another script`() {
        assertFalse(canType(dvorak, "bn", own = avro))
        assertFalse(canType(dvorak, "ru"))
        assertFalse(canType(avro, "en"))
    }

    @Test
    fun `telex is for vietnamese and vietnamese is for telex`() {
        val telex = layout("vi", ComposerType.TELEX)
        assertTrue(canType(telex, "vi", own = telex))
        assertFalse(canType(telex, "en"))
        assertFalse(canType(dvorak, "vi", own = telex))
    }

    @Test
    fun `styled letters type no plain prompt`() {
        assertFalse(canType(layout(FancyStyles.LANG_ID), "en"))
    }

    @Test
    fun `the test leaves the layout alone until it has to switch`() {
        fun pick(id: String, home: LayoutSpec, current: LayoutSpec, own: LayoutSpec) =
            typingTestLayout(language(id), home, current, own).id

        val hinglish = layout("hi_rom")
        assertEquals(dvorak.id, pick("hi_rom", home = dvorak, current = dvorak, own = hinglish))
        // Bengali borrows its own layout, and the next language Dvorak can
        // type gives Dvorak back.
        assertEquals(avro.id, pick("bn", home = dvorak, current = dvorak, own = avro))
        assertEquals(dvorak.id, pick("hi_rom", home = dvorak, current = avro, own = hinglish))
    }

    @Test
    fun `the engine follows the prompt only while the test is open on another language`() {
        val open = KeyboardUiState(
            panel = PanelMode.TYPING_TEST,
            typingTest = TypingTestUi(languageId = "hi_rom", dealtLanguageId = "hi_rom"),
        )
        assertEquals("hi_rom", open.typingTestWordsLanguage)
        assertNull(open.copy(panel = PanelMode.NONE).typingTestWordsLanguage)
        assertNull(open.copy(language = language("hi_rom")).typingTestWordsLanguage)
        assertNull(open.copy(typingTest = TypingTestUi()).typingTestWordsLanguage)
    }
}
