package com.wasimaster.wmkeyboard.ime.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import com.wasimaster.wmkeyboard.core.clipboard.ClipEntities
import com.wasimaster.wmkeyboard.core.clipboard.ClipEntity
import com.wasimaster.wmkeyboard.core.clipboard.ClipEntityKind
import com.wasimaster.wmkeyboard.core.clipboard.ClipItem
import com.wasimaster.wmkeyboard.core.clipboard.PhoneFormats
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The code the paste chip offers in place of [clip], or null for no clip
 * and for one with no code in it.
 *
 * The whole text is looked through, and one as long as a book held the
 * keyboard up for all of it (#1588), so past [ClipChipCode.AT_ONCE_CHARS]
 * that is done off the main thread, and the answer is null until it is
 * done. A shorter clip, such as a message with a code in it, has its answer
 * straight away: a chip that showed the message first could be tapped for
 * the code and paste all of it.
 */
@Composable
internal fun rememberClipChipCode(clip: ClipItem?): ClipEntity? {
    val long = clip != null && clip.text.length > ClipChipCode.AT_ONCE_CHARS
    val atOnce = remember(clip?.id, clip?.text) { clip?.takeUnless { long }?.let { ClipChipCode.find(it) } }
    val found by produceState<ClipChipCode?>(initialValue = null, clip?.id, clip?.text) {
        value = clip?.takeIf { long }?.let { ClipChipCode(it.id, it.text, withContext(Dispatchers.Default) { ClipChipCode.find(it) }) }
    }
    // The last clip's answer is still here until this one's is in.
    return if (long) found?.codeFor(clip) else atOnce
}

/** What a clip was found to hold, kept with the clip it was found in. */
internal class ClipChipCode(private val id: Long, private val text: String, private val code: ClipEntity?) {

    /** The code, when [clip] is the one it was found in. */
    fun codeFor(clip: ClipItem?): ClipEntity? = code?.takeIf { clip != null && clip.id == id && clip.text == text }

    companion object {

        /** The longest clip that is looked through as soon as it shows; a long text message is well inside it. */
        const val AT_ONCE_CHARS = 4_000

        /**
         * A phone format to go by, whatever it is, so that the phone pass does
         * not read the numbering plans, which would be on the main thread.
         * Codes are found before phone numbers are, so the pass itself makes
         * no difference here.
         */
        private val NoPhones = PhoneFormats.parseAll(listOf("0000"))

        /** The first code in [clip], unless the code is all there is to it. */
        fun find(clip: ClipItem): ClipEntity? =
            ClipEntities.extract(clip.text, clip.id, NoPhones)
                .firstOrNull { it.kind == ClipEntityKind.OTP }
                ?.takeIf { it.value != clip.text.trim() }
    }
}
