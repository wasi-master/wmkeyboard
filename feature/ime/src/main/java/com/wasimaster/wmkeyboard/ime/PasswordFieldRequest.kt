package com.wasimaster.wmkeyboard.ime

import android.view.inputmethod.EditorInfo

/**
 * What the strip's password manager button (#1003) offers in the field being
 * typed in.
 */
data class PasswordManagerUi(
    /**
     * The app of the phone's autofill service, by name, while the strip has a
     * button for it; null otherwise.
     */
    val app: String? = null,
    /** The button opens the keyboard's own WM Pass tool rather than the app. */
    val tool: Boolean = false,
    /** The Fill password tool was tapped in this field (#1627), and has it treated as a password field. */
    val asked: Boolean = false,
) {
    companion object {
        /**
         * The button for a password manager called [name], null for none.
         *
         * By itself it follows the settings: [chipOn] for the button, and
         * [wmPassTool] for WM Pass, which fills by itself, so a second way in
         * only clashes with it unless the button is set to open its tool here.
         * Once [asked] for, neither setting holds it back.
         */
        fun of(name: String?, isWmPass: Boolean, chipOn: Boolean, wmPassTool: Boolean, asked: Boolean): PasswordManagerUi {
            val shown = asked || (chipOn && (!isWmPass || wmPassTool))
            return PasswordManagerUi(
                app = name.takeIf { shown },
                tool = shown && isWmPass,
                asked = asked,
            )
        }
    }
}

/**
 * Enough about a text box to know it when focus comes back to it. A web page's
 * boxes all sit in one view, so two that declare themselves alike look the
 * same from here.
 */
internal data class AskedField(
    val packageName: String,
    val fieldId: Int,
    val inputType: Int,
    val hint: String?,
)

internal fun EditorInfo?.askedField(): AskedField? {
    val info = this ?: return null
    return AskedField(info.packageName ?: return null, info.fieldId, info.inputType, info.hintText?.toString())
}

/**
 * The text box the Fill password tool was tapped in (#1627), which the keyboard
 * treats as a password field from then on, whatever its app says it is.
 *
 * It outlives a trip to the password manager, where focus goes to that app's
 * own search box: what was copied there is pasted back here. It ends at
 * another text box of the same app, or once the box has been out of focus for
 * [awayMs], so a chat box is not left without suggestions the next day.
 */
internal class PasswordFieldRequest(private val awayMs: Long = AWAY_MS) {
    private var asked: AskedField? = null
    private var leftAt: Long? = null

    fun ask(field: AskedField) {
        asked = field
        leftAt = null
    }

    fun clear() {
        asked = null
        leftAt = null
    }

    fun covers(field: AskedField?): Boolean = field != null && field == asked

    /** The text box that had focus no longer does. */
    fun fieldLeft(now: Long) {
        if (asked != null && leftAt == null) leftAt = now
    }

    /**
     * [field] has focus. With [editable] false it is a window with no text box,
     * which an app shows for a moment as it comes back to the front.
     */
    fun fieldStarted(field: AskedField?, editable: Boolean, now: Long) {
        val current = asked ?: return
        when {
            field == current -> {
                val left = leftAt
                if (left != null && now - left > awayMs) clear() else leftAt = null
            }
            editable && field?.packageName == current.packageName -> clear()
            else -> fieldLeft(now)
        }
    }

    private companion object {
        /** Long enough to unlock a vault and find a login in it. */
        const val AWAY_MS = 5 * 60_000L
    }
}
