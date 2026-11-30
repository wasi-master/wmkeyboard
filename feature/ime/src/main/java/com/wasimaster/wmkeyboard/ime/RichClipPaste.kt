package com.wasimaster.wmkeyboard.ime

import android.text.InputType
import com.wasimaster.wmkeyboard.core.clipboard.ClipItem
import com.wasimaster.wmkeyboard.core.clipboard.ClipKind

/**
 * Whether a clip tapped in the history goes in with its formatting
 * ([com.wasimaster.wmkeyboard.core.settings.ClipboardSettings.keepRichText]).
 *
 * A keyboard can only type plain text. The formatting goes in through the
 * app's own paste, which reads the system clipboard, so the clip has to be
 * there first. That is worth it only where formatting can show, and only for
 * a clip any app may read.
 */
internal object RichClipPaste {

    /**
     * Only into text fields of several lines: a search box, an address bar
     * and a name have no formatting to take, and a field with no type at all
     * is a terminal's. Never into a password field ([secureField]), for a
     * hidden clip, or while the keyboard's clipboard is private, where putting
     * the clip on the system clipboard is the leak that mode exists to stop.
     */
    fun wanted(
        item: ClipItem,
        keepFormatting: Boolean,
        secureField: Boolean,
        privateClipboard: Boolean,
        inputType: Int,
    ): Boolean = keepFormatting && !secureField && !privateClipboard &&
        item.kind == ClipKind.HTML && !item.sensitive && !item.htmlText.isNullOrBlank() &&
        takesFormatting(inputType)

    private fun takesFormatting(inputType: Int): Boolean =
        inputType and InputType.TYPE_MASK_CLASS == InputType.TYPE_CLASS_TEXT &&
            inputType and MULTI_LINE != 0

    private const val MULTI_LINE =
        InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_IME_MULTI_LINE
}
