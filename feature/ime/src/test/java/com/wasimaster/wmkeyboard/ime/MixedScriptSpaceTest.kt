package com.wasimaster.wmkeyboard.ime

import com.wasimaster.wmkeyboard.core.layout.BuiltInLayouts
import com.wasimaster.wmkeyboard.core.layout.LayoutLayer
import com.wasimaster.wmkeyboard.core.layout.compile
import com.wasimaster.wmkeyboard.core.settings.AutoTextSettings
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MixedScriptSpaceTest {
    @Test
    fun addsOneSpaceAtTheStartOfLatinText() {
        assertEquals("\u4f7f\u7528 WM", typed("\u4f7f\u7528", "WM", enabled = true))
        assertEquals("\u4f7f\u7528 WM", typed("\u4f7f\u7528 ", "WM", enabled = true))
        assertEquals("\u4f7f\u7528\uff0cWM", typed("\u4f7f\u7528\uff0c", "WM", enabled = true))
        assertEquals("\u4f7f\u7528WM", typed("\u4f7f\u7528", "WM", enabled = false))
        assertEquals("\u4f7f\u7528WM", typed("\u4f7f\u7528", "WM", enabled = true, secure = true))
    }

    @Test
    fun startsLatinCompositionOnTheFirstKeyAfterResumedChinese() {
        val chinese = "\u4f7f\u7528"
        val editor = RecordingEditor(initial = chinese)
        val (service, _, _) = glideKeyboard(
            state = glideReadyState(
                settings = KeyboardSettings(
                    suggestions = true,
                    learnFromTyping = false,
                    autoText = AutoTextSettings(mixedScriptAutoSpace = true),
                ),
                fieldNoSuggestions = false,
            ),
            editor = editor,
        )
        val type = WMKeyboardService::class.java
        val buffer = type.getDeclaredField("composing").apply { isAccessible = true }.get(service) as StringBuilder
        buffer.append(chinese)
        type.getDeclaredField("resumedWord").apply { isAccessible = true }.set(service, chinese)
        editor.setComposingRegion(0, chinese.length)

        service.onText("w")

        assertEquals("$chinese w", editor.text.toString())
        assertEquals("w", type.getDeclaredField("composing").apply { isAccessible = true }.get(service).toString())
    }

    @Test
    fun startsCompactLatinCompositionWithOneSpaceBeforeCandidateSelection() {
        val chinese = "\u4f7f\u7528"
        val editor = RecordingEditor(initial = chinese)
        val state = glideReadyState(
            settings = KeyboardSettings(
                suggestions = true,
                learnFromTyping = false,
                autoText = AutoTextSettings(mixedScriptAutoSpace = true),
            ),
            fieldNoSuggestions = false,
        )
        val layouts = state.layouts.copy(letters = BuiltInLayouts.COMPACT.compile(LayoutLayer.LETTERS))
        val (service, _, _) = glideKeyboard(state.copy(layouts = layouts), editor)
        val keys = layouts.letters.rows.flatten()

        service.onKey(keys.first { it.letters == "qw" })

        assertEquals("$chinese q", editor.text.toString())
        assertEquals(listOf(" "), editor.commits)

        service.onKey(keys.first { it.letters == "ui" })

        assertEquals("$chinese qu", editor.text.toString())
        assertEquals(listOf(" "), editor.commits)
    }

    @Test
    fun recognizesCodePointsAndWordCharacters() {
        assertTrue(endsWithCjkLetter("\uD840\uDC00")) // Supplementary Han character.
        assertTrue(endsWithCjkLetter("\u30ab\u30fc"))
        assertTrue(endsWithCjkLetter("\ud55c"))
        assertTrue(startsWithLatinLetter("\u00e9"))
        assertFalse(startsWithLatinLetter("2D"))
        assertFalse(startsWithLatinLetter("."))
        assertFalse(endsWithCjkLetter("\u3001"))
        assertFalse(endsWithCjkLetter("\u4f7f "))
    }

    private fun typed(initial: String, keys: String, enabled: Boolean, secure: Boolean = false): String {
        val editor = RecordingEditor(initial = initial)
        val (service, _, _) = glideKeyboard(
            state = glideReadyState(
                settings = KeyboardSettings(
                    learnFromTyping = false,
                    autoText = AutoTextSettings(mixedScriptAutoSpace = enabled),
                ),
                secureField = secure,
            ),
            editor = editor,
        )
        for (key in keys) {
            val before = editor.text.length
            service.onText(key.toString())
            val after = editor.text.length
            service.onUpdateSelection(before, before, after, after, -1, -1)
            settle { false }
        }
        return editor.text.toString()
    }
}
