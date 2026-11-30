package com.wasimaster.wmkeyboard.ime

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.os.PersistableBundle
import android.text.SpannableString
import android.text.Spanned
import android.text.style.StyleSpan
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** Trim copied text (#1647): what comes off a copy, and which copies are left alone. */
@RunWith(RobolectricTestRunner::class)
class CopyTrimTest {

    @After
    fun reset() = SelfWriteLedger.clear()

    private fun ends(text: String): String? = CopyTrim.ends(text)?.toString()

    @Test
    fun `spaces and line breaks around a text come off`() {
        assertEquals("hello world", ends("  hello world \n"))
        assertEquals("hello", ends("\n\t hello"))
        assertEquals("hello", ends("\u00A0hello\u00A0"))
        assertEquals("one\r\n\r\n  two", ends("\r\none\r\n\r\n  two\r\n"))
    }

    @Test
    fun `a copy with nothing to take off, or nothing else, is left alone`() {
        for (text in listOf("hello world", "a\n  b", "", " ", " \n\t\u00A0")) assertNull(ends(text))
    }

    @Test
    fun `several lines keep the first one's indentation`() {
        assertNull(ends("    if (x) {\n        go()\n    }"))
        assertEquals("    if (x) {\n        go()\n    }", ends("\n  \n    if (x) {\n        go()\n    }\n\n"))
        assertEquals("\treturn x\n}", ends("\treturn x\n}\n"))
        // A single line has nothing to line up with.
        assertEquals("go()", ends("    go()\n"))
    }

    @Test
    fun `styling inside the text stays`() {
        val text = SpannableString(" bold text ")
        val bold = StyleSpan(Typeface.BOLD)
        text.setSpan(bold, 1, 5, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        val trimmed = CopyTrim.of(ClipData.newPlainText("", text), null) as Spanned
        assertEquals("bold text", trimmed.toString())
        assertEquals(0 to 4, trimmed.getSpanStart(bold) to trimmed.getSpanEnd(bold))
    }

    @Test
    fun `only a copy of one plain text is trimmed`() {
        assertEquals("text", CopyTrim.of(ClipData.newPlainText("", " text "), null)?.toString())
        val plain = arrayOf(ClipDescription.MIMETYPE_TEXT_PLAIN)
        val link = Uri.parse("https://example.com/")
        val left = listOf(
            ClipData.newHtmlText("", " text ", " <b>text</b> "),
            ClipData("", plain, ClipData.Item(" text ", "<b>text</b>")),
            ClipData.newRawUri("", link),
            ClipData("", plain, ClipData.Item(" text ", null, link)),
            ClipData.newIntent("", Intent(Intent.ACTION_VIEW)),
            ClipData("", plain, ClipData.Item(" text ", Intent(Intent.ACTION_VIEW), null)),
            ClipData("", plain + "application/x-app-data", ClipData.Item(" text ")),
            ClipData.newPlainText("", " text ").apply { addItem(ClipData.Item(" more ")) },
        )
        for (clip in left) {
            assertNull(CopyTrim.of(clip, null))
            assertNull(CopyTrim.of(clip, " changed "))
        }
    }

    @Test
    fun `what the rules put back is trimmed in the copy's place`() {
        val clip = ClipData.newPlainText("", " https://example.com/?utm_source=x ")
        assertEquals("https://example.com/", CopyTrim.of(clip, " https://example.com/ ")?.toString())
        // Nothing around it: the rules' own write-back stands.
        assertNull(CopyTrim.of(clip, "https://example.com/"))
    }

    @Test
    fun `a trimmed write is the keyboard's own however often it is heard of`() {
        val context: Context = RuntimeEnvironment.getApplication()
        val system = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val copy = ClipData.newPlainText("Label", "copied \n")
        copy.description.extras = PersistableBundle().apply { putString("app.extra", "kept") }
        assertFalse(CopyTrim.wrote(copy))
        assertFalse(CopyTrim.wrote(null))

        assertTrue(CopyTrim.write(context, copy, CopyTrim.of(copy, null)!!))
        val back = system.primaryClip!!
        assertEquals("copied", back.getItemAt(0).text.toString())
        assertEquals("Label", back.description.label.toString())
        assertEquals("kept", back.description.extras?.getString("app.extra"))
        assertTrue(ClipboardWriteGate.consumeSelfWrite(back))
        // Android 12 and later tell the listener again: the token is gone, the mark is not.
        assertFalse(ClipboardWriteGate.consumeSelfWrite(back))
        assertTrue(CopyTrim.wrote(back))
        assertNull(CopyTrim.of(back, null))
        // The same text copied again by anyone else is a new copy.
        ClipboardWriteGate.writeText(context, "copied")
        assertFalse(CopyTrim.wrote(system.primaryClip))
    }
}
