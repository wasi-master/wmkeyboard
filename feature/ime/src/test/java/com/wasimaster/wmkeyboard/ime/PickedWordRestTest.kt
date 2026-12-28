package com.wasimaster.wmkeyboard.ime

import android.text.Editable
import android.text.InputType
import android.text.Selection
import android.view.View
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import com.wasimaster.wmkeyboard.core.layout.Key
import com.wasimaster.wmkeyboard.core.layout.KeyAction
import com.wasimaster.wmkeyboard.core.prediction.SuggestionEngine
import com.wasimaster.wmkeyboard.core.prediction.Trie
import com.wasimaster.wmkeyboard.core.prediction.UserLexicon
import com.wasimaster.wmkeyboard.core.transliteration.BengaliPhoneticIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/**
 * A word picked in front of an ending that is already there is finished with
 * it (#679): "regular" picked in `regu⌶ly` is *regularly*, not `regular ly`.
 *
 * The editor is `BaseInputConnection` over a real `Editable`, so the text and
 * the caret are AOSP's own arithmetic.
 */
@RunWith(RobolectricTestRunner::class)
class PickedWordRestTest {

    private class FieldEditor(initial: String, caret: Int) :
        BaseInputConnection(View(RuntimeEnvironment.getApplication()), true) {
        private val content: Editable = Editable.Factory.getInstance().newEditable(initial)
            .also { Selection.setSelection(it, caret) }
        override fun getEditable(): Editable = content

        /** The text, with the caret drawn in it. */
        val shown: String
            get() = StringBuilder(content.toString()).insert(Selection.getSelectionStart(content), CARET).toString()
    }

    private class FieldKeyboard(private val editor: InputConnection, private val type: Int) : WMKeyboardService() {
        init { attachBaseContext(RuntimeEnvironment.getApplication()) }
        override fun getCurrentInputConnection(): InputConnection = editor
        override fun getCurrentInputEditorInfo(): EditorInfo = EditorInfo().also { it.inputType = type }
    }

    /** A keyboard on [field], text with `|` where the caret is. */
    private fun on(
        field: String,
        language: String = "en",
        web: Boolean = false,
        lexicon: UserLexicon = UserLexicon(null),
    ): Pair<FieldEditor, WMKeyboardService> {
        val editor = FieldEditor(field.replace(CARET, ""), field.indexOf(CARET))
        val variation = if (web) InputType.TYPE_TEXT_VARIATION_WEB_EDIT_TEXT else 0
        val service = FieldKeyboard(editor, InputType.TYPE_CLASS_TEXT or variation)
        plantPersonalStores(service)
        val words = Trie().apply {
            for (word in WORDS) insert(word, 2_000)
        }
        TwoThumbKit.plantEngine(
            service,
            SuggestionEngine(words, BengaliPhoneticIndex(emptyList()), lexicon).apply { primaryLanguageId = language },
        )
        seedState(service, glideReadyState())
        return editor to service
    }

    private fun WMKeyboardService.type(text: String) = text.forEach { onText(it.toString()) }

    private val backspace = Key("", action = KeyAction.Delete)

    private fun picked(field: String, typed: String, pick: String): String {
        val (editor, service) = on(field)
        service.type(typed)
        service.onSuggestionTapped(pick)
        return editor.shown
    }

    @Test
    fun chinesePunctuationTakesBackTheSpaceAfterAnEnglishPick() {
        for (mark in "，。！？；：、") {
            val (editor, service) = on("|")
            service.type("regu")
            service.onSuggestionTapped("regular")
            assertEquals("regular |", editor.shown)
            service.onText(mark.toString())
            assertEquals("regular$mark|", editor.shown)
        }
    }

    @Test
    fun chinesePunctuationLeavesAManualSpaceAlone() {
        val (editor, service) = on("regular |")
        service.onText("，")
        assertEquals("regular ，|", editor.shown)
    }

    // ---- Each place the caret can be ----

    @Test
    fun `an ending after the caret finishes the word`() {
        assertEquals("regularly|", picked("|ly", "regu", "regular"))
        assertEquals("She is regularly|.", picked("She is |ly.", "regu", "regular"))
        assertEquals("walking|", picked("|ing", "wal", "walk"))
    }

    @Test
    fun `the caret goes past a space that is already there`() {
        assertEquals("She regularly |visits", picked("She |ly visits", "regu", "regular"))
    }

    @Test
    fun `the next letter gets the space the word went without`() {
        val (editor, service) = on("|ly")
        service.type("regu")
        service.onSuggestionTapped("regular")
        service.type("x")
        assertEquals("regularly x|", editor.shown)
    }

    @Test
    fun `a word of its own after the caret is left as one`() {
        assertEquals("in |to", picked("|to", "in", "in"))
        // Not in the list, as most rare words are not.
        assertEquals("the |rapist", picked("|rapist", "the", "the"))
        // Nor is a word made that no list holds.
        assertEquals("walk |ly", picked("|ly", "wal", "walk"))
    }

    @Test
    fun `the end, the middle, a mark and an apostrophe are as they were`() {
        assertEquals("regular |", picked("|", "regu", "regular"))
        assertEquals("unregular|ly", picked("un|ly", "regu", "regular"))
        assertEquals("regular|?", picked("|?", "regu", "regular"))
        assertEquals("dog|'s", picked("|'s", "do", "dog"))
    }

    // ---- Capitals ----

    @Test
    fun `capitals`() {
        assertEquals("Regularly|", picked("|ly", "Regu", "Regular"))
        assertEquals("REGULARLY|", picked("|LY", "REGU", "REGULAR"))
        // A capital opens a word of its own: the name.
        assertEquals("walk |Ed", picked("|Ed", "wal", "walk"))
    }

    // ---- Taking it back ----

    @Test
    fun `one backspace puts back the typed letters and keeps the ending`() {
        val (editor, service) = on("She |ly visits")
        service.type("regu")
        service.onSuggestionTapped("regular")
        assertEquals("She regularly |visits", editor.shown)
        service.onKey(backspace)
        assertEquals("She reguly |visits", editor.shown)
        // The space the pick went past is the user's, and nothing is owed.
        service.type("x")
        assertEquals("She reguly x|visits", editor.shown)
    }

    @Test
    fun `nothing is owed once it is taken back`() {
        val (editor, service) = on("|ly")
        service.type("regu")
        service.onSuggestionTapped("regular")
        service.onKey(backspace)
        assertEquals("reguly|", editor.shown)
        service.type("x")
        assertEquals("regulyx|", editor.shown)
    }

    @Test
    fun `a word off the keys is finished and taken back the same way`() {
        val (editor, service) = on("|ly")
        service.type("regu")
        service.onOctopusPick("regular", OctopusSource.TAP)
        assertEquals("regularly|", editor.shown)
        service.onKey(backspace)
        assertEquals("reguly|", editor.shown)
    }

    // ---- What is learned ----

    @Test
    fun `the whole word is the one the next word follows`() {
        val (_, service) = on("|ly")
        service.type("regu")
        service.onSuggestionTapped("regular")
        val previous = WMKeyboardService::class.java.getDeclaredField("previousWord")
            .apply { isAccessible = true }.get(service)
        assertEquals("regularly", previous)
    }

    // ---- Where it stays out ----

    @Test
    fun `other languages, and an ending the user has as a word, are as they were`() {
        for (language in listOf("de", "es")) {
            val (editor, service) = on("|ly", language = language)
            service.type("regu")
            service.onSuggestionTapped("regular")
            assertEquals(language, "regular |ly", editor.shown)
        }
        val (editor, service) = on("|ly", lexicon = UserLexicon(null).apply { addWord("ly") })
        service.type("regu")
        service.onSuggestionTapped("regular")
        assertEquals("regular |ly", editor.shown)
    }

    @Test
    fun `a vowel sign, and a script without spaces, are as they were`() {
        // Bengali: কর in front of a stray vowel sign.
        assertEquals("কর |া", picked("|া", "k", "কর"))
        // Thai takes no space after a word, and the caret stays at its end.
        assertEquals("ดี|ly", picked("|ly", "d", "ดี"))
    }

    @Test
    fun `a password box, an address and spaces turned off are as they were`() {
        fun inState(change: (KeyboardUiState) -> KeyboardUiState): String {
            val (editor, service) = on("|ly")
            service.type("regu")
            seedState(service, change(service.uiState.value))
            service.onSuggestionTapped("regular")
            return editor.shown
        }
        assertEquals("regular |ly", inState { it.copy(secureField = true) })
        assertEquals("regular |ly", inState { it.copy(fieldKind = FieldKind.URI) })
        assertEquals(
            "regular|ly",
            inState {
                val strip = it.settings.suggestionStrip.copy(autoSpaceAfterSuggestion = false)
                it.copy(settings = it.settings.copy(suggestionStrip = strip))
            },
        )
        assertEquals("regular|ly", inState { it.copy(noSpaceArmed = true) })
    }

    @Test
    fun `a web page's caret stays, and only letters there from the start count`() {
        // Seen before the word was begun: the pick goes without its space.
        val (seen, service) = on("|ly", web = true)
        service.parkCaretBefore("ly")
        service.type("regu")
        service.onSuggestionTapped("regular")
        assertEquals("regular|ly", seen.shown)
        // Not seen, so it may be a suggestion the page drew.
        val (unseen, other) = on("|ly", web = true)
        other.type("regu")
        other.onSuggestionTapped("regular")
        assertEquals("regular |ly", unseen.shown)
    }

    /** The state the caret's own settle builds in front of [word]; nothing here moves a caret. */
    private fun WMKeyboardService.parkCaretBefore(word: String) {
        val type = Class.forName("com.wasimaster.wmkeyboard.ime.WMKeyboardService\$CaretWord")
        val ctor = type.getDeclaredConstructor(
            String::class.java, String::class.java, Int::class.javaPrimitiveType,
        )
        ctor.isAccessible = true
        WMKeyboardService::class.java.getDeclaredField("caretWord").apply { isAccessible = true }
            .set(this, ctor.newInstance("", word, 0))
    }

    // ---- Reading what is there ----

    @Test
    fun `the letters, a possessive after them, and what follows`() {
        fun read(after: String) = wordRestAfter(after)?.let { Triple(it.letters, it.text, it.next.toString()) }
        assertEquals(Triple("ly", "ly", ""), read("ly"))
        assertEquals(Triple("ly", "ly", " "), read("ly now"))
        assertEquals(Triple("ers", "ers's", "."), read("ers's."))
        // A closing quote is not part of the word.
        assertEquals(Triple("ly", "ly", "'"), read("ly' he"))
        // A combining mark belongs to the letter before it.
        assertEquals(Triple("তি", "তি", " "), read("তি "))
        for (none in listOf("", " ly", "'s", "ly2", "ly_x", "a".repeat(WORD_REST_LOOKAHEAD))) {
            assertNull(none, wordRestAfter(none))
        }
        assertNull(wordRestAfter(null))
    }

    private companion object {
        const val CARET = "|"

        val WORDS = listOf(
            "regular", "regularly", "walk", "walking", "walked", "in", "to", "into", "the", "therapist", "dog",
        )
    }
}
