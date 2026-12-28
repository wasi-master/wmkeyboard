package com.wasimaster.wmkeyboard.ime

import android.os.Looper
import android.text.InputType
import android.text.TextUtils
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.SurroundingText
import com.wasimaster.wmkeyboard.core.input.composer.composerFor
import com.wasimaster.wmkeyboard.core.layout.BuiltInLayouts
import com.wasimaster.wmkeyboard.core.layout.Key
import com.wasimaster.wmkeyboard.core.layout.KeyAction
import com.wasimaster.wmkeyboard.core.layout.composerType
import com.wasimaster.wmkeyboard.core.layout.language
import com.wasimaster.wmkeyboard.core.layout.script
import com.wasimaster.wmkeyboard.core.prediction.SuggestionEngine
import com.wasimaster.wmkeyboard.core.prediction.Trie
import com.wasimaster.wmkeyboard.core.prediction.UserLexicon
import com.wasimaster.wmkeyboard.core.settings.HapticSettings
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.core.settings.RecentWordPlacement
import com.wasimaster.wmkeyboard.core.settings.TextEditingSettings
import com.wasimaster.wmkeyboard.core.text.AddressToken
import com.wasimaster.wmkeyboard.core.tools.SmartSuggest
import com.wasimaster.wmkeyboard.core.transliteration.BengaliPhoneticIndex
import com.wasimaster.wmkeyboard.ime.ui.GlideVerdict
import java.time.Duration
import java.util.Collections
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowSystemClock

/**
 * What the keyboard asks the app for around a word, counted. Each question is
 * two trips into the app and a wait, so one whose answer is known already is
 * not asked, and what the user sees is the same with it left out.
 */
@RunWith(RobolectricTestRunner::class)
class FieldReadsServiceTest {

    /** A field that writes down every question. */
    private class AskedField(initial: String = "", after: String = "") :
        RecordingEditor(initial = initial, after = after) {
        var capsAsked = 0

        /** Lengths asked for in front of the caret, and whether the main thread waited. */
        val before = Collections.synchronizedList(mutableListOf<Pair<Int, Boolean>>())

        /** Lengths asked for behind the caret. */
        val behindAsked = Collections.synchronizedList(mutableListOf<Int>())

        /** What [caretTo] left behind the caret. */
        private var tail = ""

        private fun onMain() = Looper.getMainLooper().isCurrentThread

        fun forget() {
            capsAsked = 0
            before.clear()
            behindAsked.clear()
        }

        /** Puts the caret at [at], with the rest of the text behind it. */
        fun caretTo(at: Int) {
            tail = text.substring(at) + tail
            text.setLength(at)
        }

        override fun getTextAfterCursor(n: Int, flags: Int): CharSequence {
            behindAsked += n
            return (super.getTextAfterCursor(n, flags).toString() + tail).take(n)
        }

        override fun getCursorCapsMode(reqModes: Int): Int {
            capsAsked++
            return TextUtils.getCapsMode(text, text.length, reqModes)
        }

        override fun getTextBeforeCursor(n: Int, flags: Int): CharSequence {
            before += n to onMain()
            // A copy: this is read from another thread than the one that types.
            return super.getTextBeforeCursor(n, flags).toString()
        }

        override fun getSurroundingText(beforeLength: Int, afterLength: Int, flags: Int): SurroundingText? = null
    }

    private class Keyboard(private val editor: InputConnection, inputType: Int) : WMKeyboardService() {
        init { attachBaseContext(RuntimeEnvironment.getApplication()) }
        private val info = EditorInfo().also { it.inputType = inputType }
        override fun getCurrentInputConnection(): InputConnection = editor
        override fun getCurrentInputEditorInfo(): EditorInfo = info
    }

    private fun keyboardOn(
        editor: RecordingEditor,
        inputType: Int = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES,
        settings: KeyboardSettings = plain,
        avro: Boolean = false,
    ): Keyboard {
        val service = Keyboard(editor, inputType)
        plantPersonalStores(service)
        // No Bengali words: the field then shows what the keys spell, and
        // nothing the strip ranks rewrites it.
        plant(
            service,
            "suggestionEngine",
            SuggestionEngine(
                Trie().apply {
                    insert("hello", 900)
                    insert("there", 800)
                },
                BengaliPhoneticIndex(emptyList()),
                UserLexicon(null),
            ),
        )
        val state = glideReadyState(settings = settings, fieldNoSuggestions = false)
        val layout = BuiltInLayouts.AVRO
        seedState(
            service,
            if (!avro) {
                state
            } else {
                state.copy(
                    language = layout.language(),
                    script = layout.script(),
                    composer = composerFor(layout.script(), layout.composerType()),
                    layoutId = layout.id,
                )
            },
        )
        ShadowSystemClock.advanceBy(Duration.ofSeconds(2))
        val at = editor.text.length
        service.onUpdateSelection(at, at, at, at, -1, -1)
        settleReads()
        return service
    }

    /** A keyboard for a swipe, whose word is given: no engine, as in the other tests of a swipe. */
    private fun glideOn(editor: RecordingEditor, inputType: Int): Keyboard {
        val service = Keyboard(editor, inputType)
        plantPersonalStores(service)
        seedState(service, glideReadyState(settings = plain))
        return service
    }

    private fun plant(service: WMKeyboardService, name: String, value: Any) =
        WMKeyboardService::class.java.getDeclaredField(name).apply { isAccessible = true }.set(service, value)

    /** Lets the debounced reads run and their answers come home. */
    private fun settleReads() = repeat(ROUNDS) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(20))
        Thread.sleep(2)
    }

    /** Types [letters] one at a time, each followed by the report a real field sends. */
    private fun type(service: Keyboard, editor: RecordingEditor, letters: String, start: Int) {
        for (letter in letters) {
            val was = editor.text.length
            service.onKey(Key(label = letter.toString()))
            val at = editor.text.length
            service.onUpdateSelection(was, was, at, at, start, at)
            settleReads()
        }
    }

    private fun space(service: Keyboard, editor: RecordingEditor) {
        val was = editor.text.length
        service.onKey(Key(label = " ", action = KeyAction.Space))
        val at = editor.text.length
        service.onUpdateSelection(was, was, at, at, -1, -1)
        settleReads()
    }

    private fun smartReads(editor: AskedField) = editor.before.count { (n, main) -> !main && n in SMART_LENGTHS }

    // ---- A pick from the strip ----

    /** "say hel", then "hello" off the strip, with its echo. */
    private fun picked(settings: KeyboardSettings = plain): Pair<Keyboard, AskedField> {
        val editor = AskedField("say ")
        val service = keyboardOn(editor, settings = settings)
        type(service, editor, "hel", start = 4)
        editor.forget()
        service.onSuggestionTapped("hello")
        assertEquals("say hello ", editor.text.toString())
        editor.before.clear()
        service.onUpdateSelection(7, 7, 10, 10, -1, -1)
        return service to editor
    }

    @Test
    fun `a pick and its echo ask for no caps mode and make the main thread wait for no look around the caret`() {
        val (service, editor) = picked()
        assertEquals(0, editor.capsAsked)
        assertEquals(ShiftState.OFF, service.uiState.value.shiftState)
        assertTrue("${editor.before}", editor.before.none { (n, main) -> main && n == RESUME_LOOKBEHIND })
        settleReads()
        assertTrue("fixture: the echo was never answered", editor.before.any { (n, _) -> n == RESUME_LOOKBEHIND })
    }

    @Test
    fun `an echo anywhere else is asked about as before`() {
        val editor = AskedField("say ")
        val service = keyboardOn(editor)
        type(service, editor, "hel", start = 4)
        service.onSuggestionTapped("hello")
        editor.forget()
        service.onUpdateSelection(7, 7, 9, 9, -1, -1)
        assertTrue(editor.capsAsked > 0)
    }

    @Test
    fun `a mark after a pick still takes the space back`() {
        val (service, editor) = picked()
        service.onText(",")
        assertEquals("say hello,", editor.text.toString().trimEnd())
    }

    @Test
    fun `Shift after a pick does not re-case the picked word`() {
        val (service, editor) = picked(plain.copy(textEditing = TextEditingSettings(shiftRecasesWordBeforeSpace = true)))
        settleReads()
        service.onKey(Key("⇧", action = KeyAction.Shift))
        assertEquals("say hello ", editor.text.toString())
        assertEquals(ShiftState.ON, service.uiState.value.shiftState)
    }

    // ---- A swiped word ----

    @Test
    fun `a swipe in front of a space steps over it`() {
        val editor = AskedField(after = " there")
        val service = glideOn(editor, InputType.TYPE_CLASS_TEXT)
        service.onGesture(straightStroke(), glideKeyGrid(), GLIDE_KEY_WIDTH, GlideVerdict.Word("world"))
        settle { editor.text.endsWith(" ") }
        assertEquals("world ", editor.text.toString().lowercase())
        assertEquals("there", editor.textAfter)
    }

    @Test
    fun `a swipe over a selection in a web page steps over the space there too`() {
        val editor = AskedField(after = " there")
        val service = glideOn(editor, InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_WEB_EDIT_TEXT)
        plant(service, "expectedSelStart", 0)
        plant(service, "expectedSelEnd", 3)
        service.onGesture(straightStroke(), glideKeyGrid(), GLIDE_KEY_WIDTH, GlideVerdict.Word("world"))
        settle { editor.text.endsWith(" ") }
        assertEquals("world ", editor.text.toString().lowercase())
        assertEquals("there", editor.textAfter)
    }

    // ---- Letters and the space bar ----

    @Test
    fun `behind a typed space nothing asks whether an address ends there`() {
        val editor = AskedField("say ")
        val service = keyboardOn(editor)
        type(service, editor, "hello", start = 4)
        editor.forget()
        space(service, editor)
        assertTrue("${editor.before}", editor.before.none { (n, _) -> n == AddressToken.LOOKBACK })
    }

    @Test
    fun `the smart chip reads behind the space and for no letter after it`() {
        val editor = AskedField("say ")
        val service = keyboardOn(editor)
        type(service, editor, "hello", start = 4)
        editor.forget()
        space(service, editor)
        assertTrue("fixture: the chip never looked", smartReads(editor) > 0)
        editor.forget()
        type(service, editor, "there", start = 10)
        assertEquals(0, smartReads(editor))
    }

    @Test
    fun `nor does it for a letter on Avro`() {
        val editor = AskedField()
        val service = keyboardOn(editor, avro = true)
        type(service, editor, "k", start = 0)
        editor.forget()
        type(service, editor, "emon", start = 0)
        assertEquals("কেমন", editor.text.toString())
        assertEquals(0, smartReads(editor))
    }

    @Test
    fun `the space after a word ending in a vowel sign is the keyboard's own`() {
        val editor = AskedField()
        val service = keyboardOn(editor, avro = true)
        type(service, editor, "ki", start = 0)
        service.onKey(Key(label = " ", action = KeyAction.Space))
        assertEquals("কি ", editor.text.toString())
        editor.before.clear()
        service.onUpdateSelection(2, 2, 3, 3, -1, -1)
        assertTrue("${editor.before}", editor.before.none { (n, main) -> main && n == RESUME_LOOKBEHIND })
    }

    // ---- The recent words stacked in the strip ----

    /** "say hello " with the second word written here, so the stacked strip holds it. */
    private fun stacked(): Pair<Keyboard, AskedField> {
        val editor = AskedField("say ")
        val service = keyboardOn(editor, settings = stackedWords)
        type(service, editor, "hello", start = 4)
        editor.forget()
        space(service, editor)
        assertTrue("fixture: the strip never read the field", stackReads(editor) > 0)
        assertEquals(listOf("hello"), service.uiState.value.recentBar.map { it.word })
        editor.forget()
        return service to editor
    }

    private fun stackReads(editor: AskedField) =
        editor.before.count { (n, _) -> n == STACK_READ } + editor.behindAsked.count { it == STACK_READ }

    @Test
    fun `the stacked words are not read again for the letters of the next word`() {
        val (service, editor) = stacked()
        type(service, editor, "there", start = 10)
        assertEquals(0, stackReads(editor))
        assertEquals(listOf("hello"), service.uiState.value.recentBar.map { it.word })
        space(service, editor)
        assertEquals(listOf("hello", "there"), service.uiState.value.recentBar.map { it.word })
    }

    @Test
    fun `a stacked word Shift re-cases without a report is read again at the next letter`() {
        val editor = AskedField("say ")
        val service = keyboardOn(
            editor,
            settings = stackedWords.copy(textEditing = TextEditingSettings(shiftRecasesWordBeforeSpace = true)),
        )
        type(service, editor, "hello", start = 4)
        space(service, editor)
        assertEquals(listOf("hello"), service.uiState.value.recentBar.map { it.word })
        service.onKey(Key("⇧", action = KeyAction.Shift))
        assertEquals("say Hello ", editor.text.toString())
        type(service, editor, "t", start = 10)
        assertTrue(service.uiState.value.recentBar.none { it.word == "hello" })
    }

    @Test
    fun `a stacked correction undone without a report is read again at the next letter`() {
        val editor = AskedField("say ")
        val service = keyboardOn(
            editor,
            settings = stackedWords.copy(suggestionStrip = stackedWords.suggestionStrip.copy(undoChipObviousness = 1f)),
        )
        val words = Trie().apply {
            insert("the", 9000)
            insert("cat", 6000)
        }
        plant(service, "suggestionEngine", SuggestionEngine(words, BengaliPhoneticIndex(emptyList()), UserLexicon(null)))
        type(service, editor, "teh", start = 4)
        space(service, editor)
        assertEquals("fixture: nothing was corrected", "say the ", editor.text.toString())
        assertEquals(listOf("the"), service.uiState.value.recentBar.map { it.word })
        // The strip's own refresh offers the chip a moment later.
        seedState(service, service.uiState.value.copy(undoChips = UndoChips(correctionUndo = "teh")))
        service.onRevisionSuggestionTapped()
        assertEquals("say teh ", editor.text.toString())
        type(service, editor, "c", start = 8)
        assertTrue(service.uiState.value.recentBar.none { it.word == "the" })
    }

    @Test
    fun `a word Backspace takes up again leaves the stacked words`() {
        val (service, editor) = stacked()
        service.onKey(Key(label = "", action = KeyAction.Delete))
        assertEquals("say hello", editor.text.toString())
        service.onUpdateSelection(10, 10, 9, 9, -1, -1)
        settleReads()
        service.onUpdateSelection(9, 9, 9, 9, 4, 9)
        settleReads()
        assertEquals(emptyList<String>(), service.uiState.value.recentBar.map { it.word })
    }

    @Test
    fun `a stacked word behind the caret is followed at every letter`() {
        val (service, editor) = stacked()
        editor.caretTo(4)
        service.onUpdateSelection(10, 10, 4, 4, -1, -1)
        settleReads()
        assertEquals(listOf(4 to "hello"), service.uiState.value.recentBarAfter.map { it.start to it.word })
        for ((typed, letter) in "so".withIndex()) {
            editor.forget()
            type(service, editor, letter.toString(), start = 4)
            assertTrue(stackReads(editor) > 0)
            assertEquals(listOf(5 + typed to "hello"), service.uiState.value.recentBarAfter.map { it.start to it.word })
        }
    }

    private companion object {
        val plain = KeyboardSettings(learnFromTyping = false, haptics = HapticSettings(enabled = false))

        /** [plain] with the recent words stacked in the strip. */
        val stackedWords = plain.copy(
            suggestionStrip = plain.suggestionStrip.copy(recentWordBar = true),
            rows = plain.rows.copy(recentWordPlacement = RecentWordPlacement.STACKED),
        )

        /** How much the stacked strip asks for on each side of the caret; nothing else asks for as much. */
        const val STACK_READ = 600

        /** What the smart chip asks for, with and without the room for taking letters back. */
        val SMART_LENGTHS = listOf(SmartSuggest.LOOKBEHIND, SmartSuggest.LINK_LOOKBEHIND).flatMap {
            listOf(it, it + SmartTextAhead.SLACK)
        }

        /** Rounds of [settleReads], past every debounce there is after a key. */
        const val ROUNDS = 12
    }
}
