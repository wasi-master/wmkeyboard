package com.wasimaster.wmkeyboard.ime

import android.text.InputType
import com.wasimaster.wmkeyboard.core.clipboard.ClipItem
import com.wasimaster.wmkeyboard.core.clipboard.ClipKind
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RichClipPasteTest {

    private val message = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
    private val table = ClipItem(
        id = 1L,
        text = "a\tb",
        timestamp = 0L,
        kind = ClipKind.HTML,
        htmlText = "<table><tr><td>a</td><td>b</td></tr></table>",
    )

    private fun wanted(
        item: ClipItem = table,
        keep: Boolean = true,
        secure: Boolean = false,
        private: Boolean = false,
        inputType: Int = message,
    ) = RichClipPaste.wanted(item, keep, secure, private, inputType)

    @Test
    fun `a formatted clip keeps its formatting in a message`() {
        assertTrue(wanted())
        assertTrue(wanted(inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_IME_MULTI_LINE))
        val webEditor = message or InputType.TYPE_TEXT_VARIATION_WEB_EDIT_TEXT
        assertTrue(wanted(inputType = webEditor))
    }

    @Test
    fun `a field with no room for formatting gets plain text`() {
        assertFalse("one line", wanted(inputType = InputType.TYPE_CLASS_TEXT))
        assertFalse(
            "an address bar",
            wanted(inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI),
        )
        assertFalse("a number", wanted(inputType = InputType.TYPE_CLASS_NUMBER))
        assertFalse("a terminal", wanted(inputType = InputType.TYPE_NULL))
        // The flag bits mean something else outside the text class.
        assertFalse(wanted(inputType = InputType.TYPE_CLASS_PHONE or InputType.TYPE_TEXT_FLAG_MULTI_LINE))
    }

    @Test
    fun `nothing other apps must not read goes on the system clipboard`() {
        assertFalse("a password field", wanted(secure = true))
        assertFalse("a private clipboard", wanted(private = true))
        assertFalse("a hidden clip", wanted(item = table.copy(sensitive = true)))
    }

    @Test
    fun `plain clips and the setting off stay plain`() {
        assertFalse("Keep formatting is off", wanted(keep = false))
        assertFalse("an edited clip", wanted(item = table.copy(kind = ClipKind.TEXT)))
        assertFalse(wanted(item = table.copy(htmlText = null)))
        assertFalse(wanted(item = table.copy(htmlText = "  ")))
    }
}
