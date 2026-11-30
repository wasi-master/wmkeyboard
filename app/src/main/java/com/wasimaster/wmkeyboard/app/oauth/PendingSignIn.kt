package com.wasimaster.wmkeyboard.app.oauth

import com.wasimaster.wmkeyboard.core.settings.BackupDestination
import java.security.MessageDigest

/**
 * A backup sign-in waiting for the browser to come back, and the location its
 * token is for. See [BackupOAuth].
 *
 * [state] is what ties the answer to this sign-in. Any page or app can open
 * `wmkeyboard://oauth` with a code of its own. PKCE stops Dropbox and OneDrive
 * from trading such a code, but Box has no PKCE: without the check, a link
 * opened at the right moment signed the location in to somebody else's Box
 * account, and the backups went there.
 */
internal data class PendingSignIn(
    val destination: BackupDestination,
    val verifier: String,
    val state: String,
    val locationId: String,
) {
    /** Whether a redirect carrying [returned] as its `state` is the answer to this sign-in. */
    fun answeredBy(returned: String?): Boolean =
        state.isNotEmpty() && returned != null &&
            MessageDigest.isEqual(state.toByteArray(Charsets.UTF_8), returned.toByteArray(Charsets.UTF_8))

    /** One field to a line; none of them can hold a line break. */
    fun encode(): String = listOf(destination.name, locationId, verifier, state).joinToString("\n")

    companion object {
        private const val FIELDS = 4

        /**
         * What [encode] wrote, or null. Null too for the three lines an older
         * version wrote: that sign-in sent no state this could check.
         */
        fun decode(text: String): PendingSignIn? {
            val fields = text.split('\n')
            if (fields.size != FIELDS || fields.any { it.isEmpty() }) return null
            val (destination, locationId, verifier, state) = fields
            val known = BackupDestination.entries.firstOrNull { it.name == destination } ?: return null
            return PendingSignIn(known, verifier, state, locationId)
        }
    }
}
