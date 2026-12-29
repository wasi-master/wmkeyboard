package com.wasimaster.wmkeyboard.app

import com.wasimaster.wmkeyboard.core.layout.Key
import com.wasimaster.wmkeyboard.core.layout.KeyboardLayout
import com.wasimaster.wmkeyboard.core.layout.LayoutAppearance
import com.wasimaster.wmkeyboard.core.layout.LetterRowPads
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.core.settings.ScreenVariant
import com.wasimaster.wmkeyboard.core.settings.SizingOverride
import org.junit.Assert.assertEquals
import org.junit.Test

/** The side padding the layout editor's grid draws (#1943). */
class EditorSidePadsTest {

    private val plain = KeyboardLayout(name = "test", rows = listOf(listOf(Key("a"), Key("b"))))
    private val padded = plain.copy(appearance = LayoutAppearance(sidePadLeftScale = 0.1f))

    private fun settings(lettersOnly: Boolean = false) = KeyboardSettings().let {
        it.copy(
            layoutBehavior = it.layoutBehavior.copy(
                sidePadLeftScale = 0.02f,
                sidePadRightScale = 0.04f,
                sidePadLettersOnly = lettersOnly,
            ),
        )
    }

    private fun KeyboardSettings.pads(layout: KeyboardLayout, panel: Boolean = false) =
        editorSidePads(layout, panel, dark = false, variant = ScreenVariant.LANDSCAPE)

    @Test
    fun `a layout's own padding wins over the global one, side by side`() {
        assertEquals(EditorSidePads(LetterRowPads(0.02f, 0.04f), LetterRowPads.None), settings().pads(plain))
        assertEquals(EditorSidePads(LetterRowPads(0.1f, 0.04f), LetterRowPads.None), settings().pads(padded))
    }

    @Test
    fun `a size for this screen shape wins over the layout's`() {
        val sized = settings().copy(
            sizingOverrides = mapOf(ScreenVariant.LANDSCAPE to SizingOverride(sidePadLeftScale = 0.2f)),
        )
        assertEquals(EditorSidePads(LetterRowPads(0.2f, 0.04f), LetterRowPads.None), sized.pads(padded))
    }

    @Test
    fun `on letters only the rows take it and a panel does not`() {
        val letters = settings(lettersOnly = true)
        assertEquals(EditorSidePads(LetterRowPads.None, LetterRowPads(0.1f, 0.04f)), letters.pads(padded))
        assertEquals(EditorSidePads(LetterRowPads.None, LetterRowPads.None), letters.pads(padded, panel = true))
    }

    @Test
    fun `a honeycomb is narrowed whole`() {
        val hex = padded.copy(hex = true)
        assertEquals(
            EditorSidePads(LetterRowPads(0.1f, 0.04f), LetterRowPads.None),
            settings(lettersOnly = true).pads(hex),
        )
    }
}
