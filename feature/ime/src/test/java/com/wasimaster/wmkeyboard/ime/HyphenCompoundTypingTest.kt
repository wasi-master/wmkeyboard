package com.wasimaster.wmkeyboard.ime

import android.text.Editable
import android.text.Selection
import android.view.View
import android.view.inputmethod.BaseInputConnection
import com.wasimaster.wmkeyboard.core.layout.Key
import com.wasimaster.wmkeyboard.core.layout.KeyAction
import com.wasimaster.wmkeyboard.core.prediction.CompoundParts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/**
 * A hyphen typed after a letter joins the word being composed, so the strip
 * completes the compound ("well-pai" to *well-paid*) instead of starting over
 * on the part after it — and a hyphen the word ends on still lands as typed.
 *
 * The editor is `BaseInputConnection` over a real `Editable`, so the composing
 * region arithmetic is AOSP's own.
 */
@RunWith(RobolectricTestRunner::class)
class HyphenCompoundTypingTest {

    private class FieldEditor : BaseInputConnection(View(RuntimeEnvironment.getApplication()), true) {
        private val content: Editable = Editable.Factory.getInstance().newEditable("")
            .also { Selection.setSelection(it, 0) }
        override fun getEditable(): Editable = content
        val text: String get() = content.toString()
    }

    private fun typing(parts: Boolean = false): Pair<FieldEditor, GlideKeyboard> {
        val editor = FieldEditor()
        val service = GlideKeyboard(editor)
        plantPersonalStores(service)
        // Composing needs the strip on; learning stays off (see glideReadyState).
        val state = glideReadyState(fieldNoSuggestions = false)
        val sources = state.settings.suggestionSources.copy(compoundParts = parts)
        seedState(service, state.copy(settings = state.settings.copy(suggestionSources = sources)))
        return editor to service
    }

    /** Puts [word] on the strip, shown by [part] alone (#413). */
    private fun GlideKeyboard.offerPart(word: String, part: String, shift: ShiftState = ShiftState.OFF) {
        val words = listOf(word)
        val state = uiState.value
        seedState(
            this,
            state.copy(
                suggestions = words,
                shiftState = shift,
                stripOffers = state.stripOffers.withParts(CompoundParts(words, mapOf(word to part))),
            ),
        )
    }

    private fun GlideKeyboard.type(text: String) = text.forEach { onText(it.toString()) }

    private val space = Key(label = " ", action = KeyAction.Space)

    @Test
    fun `a hyphen after a letter keeps the word composing`() {
        val (editor, service) = typing()
        service.type("Well-pai")
        assertEquals("Well-pai", editor.text)
        assertEquals("Well-pai", service.uiState.value.composingPreview)
    }

    @Test
    fun `a pick replaces the whole compound`() {
        val (editor, service) = typing()
        service.type("Well-pai")
        service.onSuggestionTapped("Well-paid")
        assertEquals("Well-paid ", editor.text)
    }

    @Test
    fun `a pick shown by its part keeps the parts before it`() {
        val (editor, service) = typing(parts = true)
        service.type("iOS-pau")
        service.offerPart("iOS-pause", "pause")
        assertEquals("pause", service.uiState.value.partShown("iOS-pause"))
        service.onSuggestionTapped("iOS-pause")
        assertEquals("iOS-pause ", editor.text)
    }

    @Test
    fun `shift changes only the part that is shown`() {
        val (editor, service) = typing(parts = true)
        service.type("auto-pau")
        service.offerPart("auto-pause", "pause", ShiftState.ON)
        service.onSuggestionTapped("auto-pause")
        assertEquals("auto-Pause ", editor.text)
    }

    @Test
    fun `a label belongs to the list it was made for`() {
        val (_, service) = typing(parts = true)
        service.offerPart("auto-pause", "pause")
        val state = service.uiState.value
        assertNull(state.copy(suggestions = listOf("auto-pause", "auto")).partShown("auto-pause"))
    }

    @Test
    fun `a pick in an earlier part adds no space before the hyphen`() {
        for ((parts, expected) in listOf(true to "auto-pause", false to "auto -pause")) {
            val (editor, service) = typing(parts)
            editor.commitText("-pause", 1)
            editor.setSelection(0, 0)
            service.type("aut")
            service.onSuggestionTapped("auto")
            assertEquals(expected, editor.text)
        }
    }

    @Test
    fun `a hyphen the word ends on commits after it`() {
        val (editor, service) = typing()
        service.type("well-")
        service.onKey(space)
        assertEquals("well- ", editor.text)
        assertEquals("", service.uiState.value.composingPreview)
    }

    @Test
    fun `a second hyphen is a dash and ends the word`() {
        val (editor, service) = typing()
        service.type("well--")
        assertEquals("well--", editor.text)
        assertEquals("", service.uiState.value.composingPreview)
    }

    @Test
    fun `a hyphen with no word in front of it is only a hyphen`() {
        val (editor, service) = typing()
        service.type("-a")
        assertEquals("-a", editor.text)
        assertEquals("a", service.uiState.value.composingPreview)
    }
}
