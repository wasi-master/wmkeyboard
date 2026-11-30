package com.wasimaster.wmkeyboard.ime

import com.wasimaster.wmkeyboard.core.input.composer.composerFor
import com.wasimaster.wmkeyboard.core.layout.Key
import com.wasimaster.wmkeyboard.core.layout.KeyAction
import com.wasimaster.wmkeyboard.core.prediction.CorrectionMemory
import com.wasimaster.wmkeyboard.core.prediction.SuggestionEngine
import com.wasimaster.wmkeyboard.core.prediction.Trie
import com.wasimaster.wmkeyboard.core.prediction.UserLexicon
import com.wasimaster.wmkeyboard.core.script.ComposerType
import com.wasimaster.wmkeyboard.core.script.LanguageRegistry
import com.wasimaster.wmkeyboard.core.script.ScriptId
import com.wasimaster.wmkeyboard.core.script.ScriptRegistry
import com.wasimaster.wmkeyboard.core.settings.AutocorrectSettings
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.core.transliteration.BengaliPhoneticIndex
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The word on the spacebar and the word the space puts in are the same word.
 *
 * Every fix here is one the engine has been taught, so a test does not hang on
 * how sure the gate is of it. What may be shown at all is
 * [SpacebarCorrectionTest]'s.
 */
@RunWith(RobolectricTestRunner::class)
class SpacebarCorrectionServiceTest {

    /** The readout is the process's, as the keyboard is. */
    @After
    fun clearReadout() {
        SpacebarCorrectionReadout.shown.value = null
    }

    private fun field(name: String) =
        WMKeyboardService::class.java.getDeclaredField(name).also { it.isAccessible = true }

    private fun keyboardOn(
        editor: RecordingEditor,
        preview: Boolean = true,
        autocorrect: Boolean = true,
        secureField: Boolean = false,
        telex: Boolean = false,
    ): GlideKeyboard {
        val service = GlideKeyboard(editor)
        plantPersonalStores(service)
        field("suggestionEngine").set(
            service,
            SuggestionEngine(
                Trie().apply { for (word in listOf("the", "tech", "test")) insert(word, 5000) },
                BengaliPhoneticIndex(emptyList()),
                UserLexicon(null),
            ),
        )
        val state = glideReadyState(
            settings = KeyboardSettings(
                learnFromTyping = false,
                correction = AutocorrectSettings(enabled = autocorrect, spacebarPreview = preview),
            ),
            secureField = secureField,
            fieldNoSuggestions = false,
        )
        val latin = ScriptRegistry[ScriptId.LATIN]
        seedState(
            service,
            if (telex) {
                state.copy(
                    language = LanguageRegistry.byId("vi"),
                    script = latin,
                    composer = composerFor(latin, ComposerType.TELEX),
                )
            } else {
                state
            },
        )
        return service
    }

    private fun memory(service: GlideKeyboard): CorrectionMemory =
        (field("suggestionEngine").get(service) as SuggestionEngine).correctionMemory

    private fun teach(service: GlideKeyboard, typed: String, fixed: String) =
        memory(service).setPair(typed, fixed, CorrectionMemory.APPLY_AT)

    private fun type(service: GlideKeyboard, keys: String) {
        for (key in keys) service.onKey(Key(label = key.toString()))
    }

    private fun space(service: GlideKeyboard) = service.onKey(Key(label = "space", action = KeyAction.Space))

    /** What the field's echoes tell the keyboard: the word stands alone, outside any address. */
    private fun standsAlone(service: GlideKeyboard) {
        val word = field("composing").get(service)
        field("addressFreeWord").set(service, word)
        field("cleanStartWord").set(service, word)
    }

    /** The word the spacebar draws now, as `spacebarCorrection` reads it. */
    private fun drawn(service: GlideKeyboard): String? =
        SpacebarCorrectionReadout.shown.value?.takeIf { it.context.matches(service.uiState.value) }?.text

    /** Types [keys] and waits for [expected] on the spacebar. */
    private fun typeUntilShown(service: GlideKeyboard, keys: String, expected: String) {
        type(service, keys)
        standsAlone(service)
        settle { drawn(service) == expected }
        assertEquals(expected, drawn(service))
    }

    /** Waits until the decision about [keys] is in, for a test that nothing is shown for it. */
    private fun awaitDecision(service: GlideKeyboard, keys: String) {
        fun decided(): Any? = field("commitResolution").get(service)?.let { resolution ->
            resolution.javaClass.getDeclaredField("typed").also { it.isAccessible = true }.get(resolution)
        }
        settle { decided() == keys }
        assertEquals("no decision was made", keys, decided())
        // The decision is told to the main thread after it lands.
        Thread.sleep(50)
        settle { true }
    }

    @Test
    fun `the word shown is the word that goes in`() {
        val editor = RecordingEditor()
        val service = keyboardOn(editor)
        teach(service, "teh", "the")

        typeUntilShown(service, "teh", "the")
        space(service)

        assertEquals("the ", editor.text.toString())
        assertNull(drawn(service))
    }

    /** A decision made afresh would leave the word alone; the one shown still goes in. */
    @Test
    fun `nothing newer takes the place of the word shown`() {
        val editor = RecordingEditor()
        val service = keyboardOn(editor)
        teach(service, "tezh", "the")
        typeUntilShown(service, "tezh", "the")

        memory(service).removePair("tezh", "the")
        field("commitResolution").set(service, null)
        space(service)

        assertEquals("the ", editor.text.toString())
    }

    /** With no pause for anything to run: the old word's fix is gone with the key. */
    @Test
    fun `the next letter takes the word off at once`() {
        val service = keyboardOn(RecordingEditor())
        teach(service, "teh", "the")
        typeUntilShown(service, "teh", "the")

        type(service, "x")

        assertNull(drawn(service))
        assertNull(SpacebarCorrectionReadout.shown.value)
    }

    @Test
    fun `a word that may be glued to another shows nothing`() {
        val service = keyboardOn(RecordingEditor())
        teach(service, "teh", "the")

        type(service, "teh")
        field("cleanStartWord").set(service, null)
        awaitDecision(service, "teh")

        assertNull(drawn(service))
    }

    /** Ctrl and Space is a shortcut. Letting go of Ctrl brings the word back. */
    @Test
    fun `a held modifier hides the word and letting go shows it again`() {
        val service = keyboardOn(RecordingEditor())
        teach(service, "teh", "the")
        typeUntilShown(service, "teh", "the")
        val plain = service.uiState.value

        val context = SpacebarCorrectionReadout.shown.value!!.context
        assertFalse(context.matches(plain.copy(modifiers = Modifiers(ctrl = ModifierState.ARMED))))
        assertTrue(context.matches(plain))
    }

    @Test
    fun `a change in what decides the word takes it off`() {
        val service = keyboardOn(RecordingEditor())
        teach(service, "teh", "the")
        typeUntilShown(service, "teh", "the")
        val plain = service.uiState.value

        val context = SpacebarCorrectionReadout.shown.value!!.context
        assertFalse(context.matches(plain.copy(composingPreview = "tehn")))
        assertFalse(context.matches(plain.copy(language = LanguageRegistry.byId("de"))))
        assertFalse(context.matches(plain.copy(secureField = true)))
        assertFalse(context.matches(plain.copy(morsePending = ".")))
        val settings = plain.settings
        val off = settings.copy(correction = settings.correction.copy(enabled = false))
        assertFalse(context.matches(plain.copy(settings = off)))
        val moreSure = settings.copy(correction = settings.correction.copy(confidence = 9f))
        assertFalse(context.matches(plain.copy(settings = moreSure)))
    }

    /** The keys are compared with nothing: `test` spells tét, and "test" changes it (#1334). */
    @Test
    fun `on telex the word shown is compared with the composed one`() {
        val editor = RecordingEditor()
        val service = keyboardOn(editor, telex = true)
        teach(service, "tét", "test")

        typeUntilShown(service, "test", "test")
        assertEquals("tét", service.uiState.value.composingPreview)
        space(service)

        assertEquals("test ", editor.text.toString())
    }

    @Test
    fun `with the setting off nothing is shown and the fix still goes in`() {
        val editor = RecordingEditor()
        val service = keyboardOn(editor, preview = false)
        teach(service, "teh", "the")

        type(service, "teh")
        standsAlone(service)
        awaitDecision(service, "teh")
        assertNull(SpacebarCorrectionReadout.shown.value)
        space(service)

        assertEquals("the ", editor.text.toString())
    }

    @Test
    fun `nothing is shown with autocorrect off or in a password field`() {
        for (service in listOf(
            keyboardOn(RecordingEditor(), autocorrect = false),
            keyboardOn(RecordingEditor(), secureField = true),
        )) {
            teach(service, "teh", "the")
            type(service, "teh")
            standsAlone(service)
            Thread.sleep(200)
            settle { true }
            assertNull(SpacebarCorrectionReadout.shown.value)
        }
    }
}
