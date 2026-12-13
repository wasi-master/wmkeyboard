package com.wasimaster.wmkeyboard.ime.browser

import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.ExtractedText
import android.view.inputmethod.ExtractedTextRequest
import android.view.inputmethod.InputConnection
import com.wasimaster.wmkeyboard.ime.CaretText
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/** A field in the page that has the page's caret, as the page describes it. */
internal data class PageField(
    val text: CaretText,
    val inputType: Int,
    val imeOptions: Int,
    val multiline: Boolean,
) {
    /** A password box: it hands its text over as dots, one for each letter. */
    val secret: Boolean
        get() = inputType and InputType.TYPE_MASK_CLASS == InputType.TYPE_CLASS_TEXT &&
            inputType and InputType.TYPE_MASK_VARIATION in PasswordVariations

    /** Whether what goes in is words, for the suggestions over the keys. */
    val takesWords: Boolean
        get() = inputType and InputType.TYPE_MASK_CLASS == InputType.TYPE_CLASS_TEXT &&
            inputType and InputType.TYPE_MASK_VARIATION !in PlainVariations

    private companion object {
        val PasswordVariations = setOf(
            InputType.TYPE_TEXT_VARIATION_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
        )
        val PlainVariations = PasswordVariations + setOf(
            InputType.TYPE_TEXT_VARIATION_URI,
            InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
            InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS,
        )
    }
}

/** What asking the page about its caret came to. */
internal sealed interface PageReading {
    /** No field of the page has it. */
    data object None : PageReading

    /** One does, but the page was too busy to say what is in it; nothing is known to have changed. */
    data object Busy : PageReading
    data class At(val field: PageField) : PageReading
}

/**
 * Typing into a field of the page. The page has an input connection like any
 * editor, and [BrowserWebView] hands it out when asked; but Android only ever
 * asks for the view in the *focused window*, and the keyboard's window is
 * never that, or the app behind would lose its own field. So the keyboard
 * asks for itself: `onCreateInputConnection` on the view, which answers null
 * when no field in the page has the caret.
 *
 * The connection of Chromium's WebView is the same object for as long as the
 * view lives, and asking again only resets its state, so it is asked whenever
 * the keyboard wants to know where the caret is. Reading from it has to
 * happen on the connection's own thread, and waits there for the page to
 * answer; what is written goes through the same thread so that it all
 * arrives in the order it was sent.
 */
internal class PageFieldBridge {

    private var connection: InputConnection? = null
    private var options = 0
    private val main = Handler(Looper.getMainLooper())

    /** The field the page's caret is in. */
    suspend fun read(view: BrowserWebView): PageReading {
        val info = EditorInfo()
        val ic = runCatching { view.onCreateInputConnection(info) }.getOrNull()
        if (ic == null || info.inputType == InputType.TYPE_NULL) {
            connection = null
            return PageReading.None
        }
        connection = ic
        options = info.imeOptions
        val extracted = withTimeoutOrNull(READ_TIMEOUT_MS) { extract(ic) } ?: return PageReading.Busy
        val text = extracted.text?.toString() ?: return PageReading.Busy
        // Chromium gives the whole text. Anything less could not be kept a copy of.
        if (extracted.startOffset > 0) return PageReading.None
        return PageReading.At(
            PageField(
                text = CaretText(text, extracted.selectionEnd.coerceIn(0, text.length), extracted.selectionStart.coerceIn(0, text.length)),
                inputType = info.inputType,
                imeOptions = info.imeOptions,
                multiline = info.inputType and InputType.TYPE_TEXT_FLAG_MULTI_LINE != 0 &&
                    extracted.flags and ExtractedText.FLAG_SINGLE_LINE == 0,
            ),
        )
    }

    private suspend fun extract(ic: InputConnection): ExtractedText? = suspendCancellableCoroutine { waiting ->
        val posted = (ic.handler ?: main).post {
            val read = runCatching { ic.getExtractedText(ExtractedTextRequest(), 0) }.getOrNull()
            if (waiting.isActive) waiting.resume(read)
        }
        if (!posted && waiting.isActive) waiting.resume(null)
    }

    /** Plays an edit of the keyboard's copy to the page. */
    fun play(steps: List<PageFieldStep>) {
        if (steps.isEmpty()) return
        send { ic ->
            for (step in steps) {
                when (step) {
                    is PageFieldStep.Select -> ic.setSelection(step.start, step.end)
                    is PageFieldStep.Type -> ic.commitText(step.text, 1)
                    is PageFieldStep.Delete -> ic.deleteSurroundingText(step.count, 0)
                    PageFieldStep.Backspace -> {
                        ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DEL))
                        ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DEL))
                    }
                }
            }
        }
    }

    /** Enter in a box of one line: Search, Go or Next where the page has one, and the key itself where it has none. */
    fun enter() {
        val action = options and EditorInfo.IME_MASK_ACTION
        val acts = action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED &&
            options and EditorInfo.IME_FLAG_NO_ENTER_ACTION == 0
        send { ic -> if (acts) ic.performEditorAction(action) else ic.commitText("\n", 1) }
    }

    fun forget() {
        connection = null
    }

    private fun send(what: (InputConnection) -> Unit) {
        val ic = connection ?: return
        (ic.handler ?: main).post { runCatching { what(ic) } }
    }

    private companion object {
        /** The page answers in a few milliseconds; one that is busy is asked again later. */
        const val READ_TIMEOUT_MS = 600L
    }
}
