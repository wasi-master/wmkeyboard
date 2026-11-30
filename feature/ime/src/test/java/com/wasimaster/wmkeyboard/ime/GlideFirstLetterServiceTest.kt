package com.wasimaster.wmkeyboard.ime

import com.wasimaster.wmkeyboard.core.gesture.GesturePoint
import com.wasimaster.wmkeyboard.core.gesture.KeyCenter
import com.wasimaster.wmkeyboard.core.input.composer.BengaliTransliterateComposer
import com.wasimaster.wmkeyboard.core.input.composer.PinyinComposer
import com.wasimaster.wmkeyboard.core.input.composer.VietnameseTelexComposer
import com.wasimaster.wmkeyboard.core.settings.GestureSettings
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.ime.TwoThumbKit.drain
import com.wasimaster.wmkeyboard.ime.ui.COMMIT_MIN_POINTS
import com.wasimaster.wmkeyboard.ime.ui.GlideVerdict
import com.wasimaster.wmkeyboard.ime.ui.holdsFirstLetter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * A stroke whose first letter was picked by holding its key (#1519), as the
 * service types it, and the fields a hold may pick one in.
 *
 * The planted word starts with the key's own letter, so no word has the pick
 * and every stroke here is typed as the letters it marked, led by the pick.
 * Which letters those are in between is `GlideLiteral`'s business, so only the
 * first is asserted.
 */
@RunWith(RobolectricTestRunner::class)
class GlideFirstLetterServiceTest {

    /** The grid with š picked off Q, for strokes whose first sample is at 0 ms. */
    private val keys: List<KeyCenter> = GlidePins.pinned(
        glideKeyGrid(),
        listOf(GlidePin('š'.code, 'q'.code, 0f, 0f, segmentStart = 0L, t = 0L, leads = true)),
    )

    /** As the screen sends it. */
    private val lifted = GlideVerdict.Leader(carried = true)

    private fun keyboard(
        gesture: (GestureSettings) -> GestureSettings = { it },
    ): Pair<WMKeyboardService, RecordingEditor> {
        val base = TwoThumbKit.settings(twoThumb = false)
        return TwoThumbKit.keyboard(base.copy(gesture = gesture(base.gesture)))
            .also { (service, _) -> TwoThumbKit.plantDictionary(service, "qwerty" to 100) }
    }

    private fun assertOneWord(text: String, first: Char) {
        assertTrue("not one word begun with $first: '$text'", text.matches(Regex("$first\\p{L}* ")))
        assertEquals("the letter was typed twice: '$text'", 1, text.count { it.equals('š', ignoreCase = true) })
    }

    @Test
    fun `the word begins with the picked letter, typed once`() {
        val (service, editor) = keyboard()
        service.onGesture(straightStroke(), keys, GLIDE_KEY_WIDTH, lifted)
        drain(service)
        assertOneWord(editor.text.toString(), 'š')
    }

    @Test
    fun `shift capitalises it`() {
        val (service, editor) = keyboard()
        seedState(service, service.uiState.value.copy(shiftState = ShiftState.ON))
        service.onGesture(straightStroke(), keys, GLIDE_KEY_WIDTH, lifted)
        drain(service)
        assertOneWord(editor.text.toString(), 'Š')
    }

    @Test
    fun `it never finishes typed letters`() {
        val (service, editor) = keyboard { it.copy(swipeContinuesTyped = true) }
        TwoThumbKit.tap(service, "h")
        TwoThumbKit.tap(service, "i")
        drain(service)
        service.onGesture(straightStroke(), keys, GLIDE_KEY_WIDTH, lifted)
        drain(service)
        val text = editor.text.toString()
        assertTrue("the stroke joined the typed letters: '$text'", text.startsWith("hi "))
        assertOneWord(text.removePrefix("hi "), 'š')
    }

    @Test
    fun `a cancelled stroke types nothing`() {
        val (service, editor) = keyboard()
        service.onGesture(straightStroke(), keys, GLIDE_KEY_WIDTH, GlideVerdict.Cancel)
        drain(service)
        assertEquals("", editor.text.toString())
    }

    @Test
    fun `straight on to the spacebar it is a word of its own`() {
        // No word list, so the second word is the one named.
        val (service, editor) = TwoThumbKit.keyboard(TwoThumbKit.settings(twoThumb = false))
        // As the screen sends it: the samples it starts with, and the cut walk's one.
        val held = List(COMMIT_MIN_POINTS - 1) { GesturePoint(0f, 0f, it * 10L) }
        val alone = held + GesturePoint(60f, 120f, 60L)
        val next = straightStroke(1).map { GesturePoint(it.x, it.y, it.t + 1_000L) }
        service.onGestureWords(listOf(alone, next), keys, GLIDE_KEY_WIDTH, GlideVerdict.Word("hello"))
        drain(service)
        assertEquals("š hello ", editor.text.toString())
    }

    // ---- where a hold may pick a letter ----

    private val on = KeyboardSettings(gesture = GestureSettings(pauseLetters = true, holdFirstLetter = true))
    private val text = KeyboardUiState(settings = on)

    private fun KeyboardUiState.with(gesture: GestureSettings) = copy(settings = settings.copy(gesture = gesture))

    @Test
    fun `it is off until both settings are on`() {
        assertFalse(GestureSettings().holdFirstLetter)
        assertFalse(holdsFirstLetter(KeyboardUiState()))
        assertFalse(holdsFirstLetter(text.with(GestureSettings(pauseLetters = true))))
        assertFalse(holdsFirstLetter(text.with(GestureSettings(holdFirstLetter = true))))
        assertTrue(holdsFirstLetter(text))
    }

    @Test
    fun `it is off under two-thumb typing`() {
        assertFalse(holdsFirstLetter(text.with(on.gesture.copy(twoThumbGlide = true))))
    }

    @Test
    fun `it is off where nothing is glided`() {
        assertFalse(holdsFirstLetter(text.copy(secureField = true)))
        assertFalse(holdsFirstLetter(text.copy(fieldKind = FieldKind.EMAIL)))
        assertTrue(holdsFirstLetter(text.copy(fieldKind = FieldKind.URI)))
    }

    @Test
    fun `it is off where letters are converted, and not on Telex`() {
        assertFalse(holdsFirstLetter(text.copy(composer = PinyinComposer)))
        assertFalse(holdsFirstLetter(text.copy(composer = BengaliTransliterateComposer)))
        assertTrue(holdsFirstLetter(text.copy(composer = VietnameseTelexComposer)))
    }

    /** A search over a password box is the keyboard's own field, and the box behind it is not. */
    @Test
    fun `the keyboard's own boxes answer for themselves`() {
        val search = text.copy(emojiQuery = "", emojiSearchActive = true, secureField = true)
        assertEquals(CaptureTarget.EMOJI_SEARCH, search.captureTarget())
        assertTrue(holdsFirstLetter(search))
        val sums = text.copy(panel = PanelMode.CALCULATOR)
        assertEquals(CaptureTarget.CALC, sums.captureTarget())
        assertFalse(holdsFirstLetter(sums))
    }
}
