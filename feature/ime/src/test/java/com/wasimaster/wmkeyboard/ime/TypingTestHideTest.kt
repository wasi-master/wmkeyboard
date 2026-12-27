package com.wasimaster.wmkeyboard.ime

import android.os.SystemClock
import android.text.InputType
import android.view.inputmethod.EditorInfo
import com.wasimaster.wmkeyboard.core.settings.SettingsRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/**
 * An open typing test and the keyboard going away. A physical keyboard goes on
 * typing with the keys hidden, so a test left open there took the text meant
 * for the app.
 */
@RunWith(RobolectricTestRunner::class)
class TypingTestHideTest {

    private val running = glideReadyState().copy(
        panel = PanelMode.TYPING_TEST,
        typingTest = TypingTestUi(words = listOf("one", "two"), dealtLanguageId = "en"),
    )

    private fun plant(service: WMKeyboardService, name: String, value: Any) {
        val field = WMKeyboardService::class.java.getDeclaredField(name)
        field.isAccessible = true
        field.set(service, value)
    }

    /** As the floating button leaves it: the test has only just opened on a summoned keyboard. */
    private fun justOpened(service: WMKeyboardService) =
        plant(service, "floatingToolOpenedAt", SystemClock.uptimeMillis())

    @Test
    fun `a hide mid-run gives the keys back to the app`() {
        val (service, editor) = glideKeyboard(running)
        plantWindowStores(service)
        service.onText("o")
        assertEquals("fixture: the test takes the key", "o", service.uiState.value.typingTest.current)
        assertEquals("", editor.text.toString())

        service.onFinishInputView(true)
        assertEquals(PanelMode.NONE, service.uiState.value.panel)
        assertNull(service.uiState.value.captureTarget())
        service.onText("a")
        assertEquals("a", editor.text.toString())
    }

    @Test
    fun `a test the floating button just opened stays, with a prompt`() {
        val (service) = glideKeyboard(running)
        plantWindowStores(service)
        plant(service, "settingsRepository", SettingsRepository(RuntimeEnvironment.getApplication()))
        justOpened(service)
        // What the summon's own field report does with the keyboard up.
        service.onFinishInputView(true)
        assertEquals(PanelMode.TYPING_TEST, service.uiState.value.panel)
        val field = EditorInfo().also {
            it.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        service.onStartInputView(field, false)
        assertEquals(PanelMode.TYPING_TEST, service.uiState.value.panel)
        settle { service.uiState.value.typingTest.words.isNotEmpty() }
        assertTrue("a prompt is dealt again", service.uiState.value.typingTest.words.isNotEmpty())
    }
}
