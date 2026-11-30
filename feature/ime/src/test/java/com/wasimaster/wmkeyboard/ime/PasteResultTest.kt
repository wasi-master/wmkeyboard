package com.wasimaster.wmkeyboard.ime

import android.view.View
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.InputConnection
import com.wasimaster.wmkeyboard.core.script.FancyStyles
import com.wasimaster.wmkeyboard.core.transliteration.LegacyFonts
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/**
 * A paste that could not be sent is not counted as pasted (#1588), which
 * goes by what the platform's connection answers. Each connection of the
 * keyboard's own passes that answer on as it is.
 */
@RunWith(RobolectricTestRunner::class)
class PasteResultTest {

    /** Stands in for the platform's connection. */
    private class Platform(private val sends: Boolean) : BaseInputConnection(View(RuntimeEnvironment.getApplication()), true) {
        override fun commitText(text: CharSequence?, newCursorPosition: Int): Boolean = sends
    }

    /** Plain text, an apostrophe to curl, and Hindi to write in a legacy font's encoding. */
    private val texts = listOf("plain text", "it's", "\u0939\u093F\u0928\u094D\u0926\u0940 it's \u0939\u093F\u0928\u094D\u0926\u0940")

    /** What each of the keyboard's own connections answers over a platform that [sends] or not. */
    private fun answers(sends: Boolean, text: String): Map<String, Boolean> {
        fun platform(): InputConnection = Platform(sends)
        return mapOf(
            "stall guard" to FieldStallGuard(platform(), clock = { 0L }, afterQueued = {}),
            "plain composing" to PlainComposingConnection(platform()) { true },
            "tracing" to TracingInputConnection(platform()),
            "curly" to CurlyApostropheConnection(platform()),
            "fancy" to FancyOutputConnection(platform(), FancyStyles.byId("bold")!!),
            "legacy font" to LegacyOutputConnection(platform(), OutputEncoding.LegacyFont(LegacyFonts.Font.KRUTI_DEV)),
        ).mapValues { (_, connection) -> connection.commitText(text, 1) }
    }

    @Test
    fun `every connection passes on that the text was not sent`() {
        for (text in texts) {
            assertEquals(text, emptyMap<String, Boolean>(), answers(sends = false, text).filterValues { it })
        }
    }

    @Test
    fun `every connection passes on that it was`() {
        for (text in texts) {
            assertEquals(text, emptyMap<String, Boolean>(), answers(sends = true, text).filterValues { !it })
        }
    }
}
