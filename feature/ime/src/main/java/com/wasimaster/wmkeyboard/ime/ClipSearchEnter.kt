package com.wasimaster.wmkeyboard.ime

/**
 * Where Enter goes while the clipboard's search has the keys (#1178).
 *
 * The search filters as it is typed, so its Enter has nothing to run, and the
 * press is spent rather than breaking a line in the app behind. Once a result
 * has been put into the app that is the wrong way round: the next thing
 * wanted is that field's own Go or Send, which is what the key shows. So from
 * a result going in, until the search is typed in again or opened afresh,
 * Enter is the app's. Every other key stays with the search.
 */
internal class ClipSearchEnter {

    /** What the search said when a result last went into the app; null once the search was opened after it. */
    private var query: String? = null

    /** The search was opened: what went in before is over. */
    fun opened() {
        query = null
    }

    /** Something from the clipboard went into the app's field. */
    fun inserted(state: KeyboardUiState) {
        query = state.clipboardQuery.takeIf { searching(state) }
    }

    /** Whether an Enter pressed now is the app's. */
    fun goesToApp(state: KeyboardUiState): Boolean =
        query != null && searching(state) && query == state.clipboardQuery

    private fun searching(state: KeyboardUiState): Boolean =
        state.captureTarget() == CaptureTarget.CLIPBOARD_SEARCH
}
