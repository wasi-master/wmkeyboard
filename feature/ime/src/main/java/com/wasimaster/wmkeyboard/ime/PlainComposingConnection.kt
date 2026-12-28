package com.wasimaster.wmkeyboard.ime

import android.graphics.Color
import android.text.SpannableString
import android.text.Spanned
import android.text.style.BackgroundColorSpan
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputConnectionWrapper

/**
 * Hands the field the word being typed without its composing underline, while
 * [hide] says so (Typing → Capitals, punctuation and spacing → "Hide the
 * underline under the word being typed").
 *
 * The underline is not the keyboard's. `BaseInputConnection.replaceText`
 * gives a plain-String composition the theme's default composing spans
 * (`candidatesTextStyleSpans`, an underline), and skips that for anything
 * already Spannable. The Spanned kind survives the binder trip
 * (`TextUtils.writeToParcel`), so an empty [SpannableString] lands in the
 * app as a SpannableString with nothing on it, and nothing is drawn.
 *
 * Text that already carries spans is passed through untouched: Mozc's segment
 * underline marks what the arrow keys move between and has to stay.
 *
 * Chromium, in a browser or a WebView, underlines a composition that came with
 * no span it knows (`ImeAdapterAndroid::SetComposingText`), so in a text box of
 * a web page ([web]) the text carries one: a see-through background, which
 * draws nothing and takes the underline's place (#2011). An editor that draws
 * its own marker whatever it is sent, as some code editors do, still draws it;
 * only committing as you type would avoid that.
 */
internal class PlainComposingConnection(
    base: InputConnection,
    private val web: () -> Boolean = { false },
    private val hide: () -> Boolean,
) : InputConnectionWrapper(base, true) {

    override fun setComposingText(text: CharSequence?, newCursorPosition: Int): Boolean =
        super.setComposingText(plain(text), newCursorPosition)

    private fun plain(text: CharSequence?): CharSequence? {
        if (text == null || text.isEmpty() || text is Spanned || !hide()) return text
        return SpannableString(text).also {
            if (web()) {
                it.setSpan(BackgroundColorSpan(Color.TRANSPARENT), 0, it.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
    }
}
