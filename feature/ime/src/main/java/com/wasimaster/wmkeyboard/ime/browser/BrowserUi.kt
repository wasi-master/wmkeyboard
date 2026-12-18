package com.wasimaster.wmkeyboard.ime.browser

import androidx.compose.runtime.Immutable
import com.wasimaster.wmkeyboard.core.settings.BrowserSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Which of the Browser panel's boxes is being typed into. */
enum class BrowserTextField {
    ADDRESS,

    /** Find in page. */
    FIND,

    /** A field inside the page that holds words. */
    PAGE,

    /** A field inside the page that holds something else: a password, a number, an address. */
    PLAIN,

    /** An answer to a question the page asks, drawn by the panel. */
    PROMPT,
}

/**
 * The box with the keys and what is in it. For a page's own field [text] is
 * the keyboard's copy of it: every edit of the copy is played to the page,
 * and the copy is read back from there now and then.
 */
data class BrowserTextEntry(
    val field: BrowserTextField,
    val text: String,
    /** Tells one page field from the next, so the caret and the undo steps of one never land in another. */
    val id: Int = 0,
    val multiline: Boolean = false,
    /** A password box in a page, whose text comes back from the page as dots. */
    val secret: Boolean = false,
)

/** Which face the panel shows. */
enum class BrowserFace { PAGE, TABS, HISTORY, BOOKMARKS }

/** Why there is no page to show at all. */
enum class BrowserBlock {
    /** The phone has no WebView, or it is switched off. */
    NO_WEBVIEW,

    /** The app's field is a password, so nothing of the web opens over it. */
    PASSWORD_FIELD,

    /** Data saver: the user is asked first. */
    DATA_ASK,

    /** Data saver: not on this connection. */
    DATA_OFF,
}

@Immutable
data class BrowserTabUi(
    val id: Int,
    val title: String = "",
    val url: String = "",
    val incognito: Boolean = false,
    val loading: Boolean = false,
    /** How far the page has come, out of 100. */
    val progress: Int = 0,
    val canBack: Boolean = false,
    val canForward: Boolean = false,
    val desktop: Boolean = false,
    val failure: BrowserFailure? = null,
) {
    val blank: Boolean get() = BrowserAddress.isBlank(url)
}

/** A page that did not come, drawn over where it would have been. */
@Immutable
data class BrowserFailure(val kind: Kind, val host: String = "", val detail: String = "") {
    enum class Kind { OFFLINE, NO_PERMISSION, NOT_FOUND, NO_ANSWER, CERTIFICATE, UNSAFE, CRASHED, OTHER }
}

/** Find in page: which match is marked, of how many. */
@Immutable
data class FindUi(val query: String = "", val match: Int = 0, val total: Int = 0, val searched: Boolean = false)

/** One line of a page's drop-down list. */
@Immutable
data class PageChoice(val index: Int, val label: String, val selected: Boolean, val enabled: Boolean)

/** Something asked over the page. Nothing else happens until it is answered or tapped away. */
sealed interface BrowserCard {
    /** A link to another app: [app] is its name when the phone knows who would take it. */
    data class LeaveForApp(val url: String, val app: String?) : BrowserCard
    data class Download(val url: String, val name: String, val size: Long) : BrowserCard

    /** What the page's script says or asks. */
    data class Message(val host: String, val text: String, val question: Boolean) : BrowserCard

    /** A question with a box to type the answer in, or a date field's value. */
    data class Prompt(val host: String, val text: String, val hint: PromptHint) : BrowserCard

    /** A drop-down list of the page. */
    data class Choices(val title: String, val multiple: Boolean, val choices: List<PageChoice>) : BrowserCard

    /**
     * A link held down, or a picture: [image] is the picture's own address
     * (Telegram 17609), which for a picture with no link round it is [url] too.
     */
    data class Link(val url: String, val text: String, val picture: Boolean, val image: String? = null) : BrowserCard
    data object ClearData : BrowserCard
    data object CloseAll : BrowserCard
}

/** What a [BrowserCard.Prompt]'s box is for. */
enum class PromptHint { TEXT, DATE, TIME, DATE_TIME, MONTH, WEEK, COLOR }

/** A short line about what just happened, or did not. */
enum class BrowserNotice {
    LINK_COPIED, TEXT_COPIED, BOOKMARKED, BOOKMARK_REMOVED, TAB_LIMIT, NO_APP, LINK_REFUSED, PERMISSION_REFUSED,
    LOCATION_REFUSED, NO_UPLOADS, NO_FILE_LINK, LOGIN_REFUSED, NO_INCOGNITO, FRAME_TEXT, CLEARED, BAD_VALUE,
}

@Immutable
data class BrowserUi(
    val face: BrowserFace = BrowserFace.PAGE,
    val tabs: List<BrowserTabUi> = emptyList(),
    val activeId: Int = 0,
    val tall: Boolean = true,
    val block: BrowserBlock? = null,
    val textZoom: Int = BrowserSettings.DEFAULT_ZOOM,
    /** The text size row is open under the header. */
    val zooming: Boolean = false,
    val find: FindUi? = null,
    /** Whether there is text selected on the page, for the bar that copies and inserts it. */
    val selecting: Boolean = false,
    val card: BrowserCard? = null,
    val notice: BrowserNotice? = null,
    val offers: List<AddressOffer> = emptyList(),
    /** The history face's list, as its box narrows it. */
    val history: List<HistoryEntry> = emptyList(),
    val historyQuery: String? = null,
    /** New tabs are incognito ones, because the keyboard is. */
    val incognito: Boolean = false,
    /** The page scrolled down with Hide the bars while scrolling on: the address bar and the bottom bar are folded away. */
    val barsHidden: Boolean = false,
) {
    val tab: BrowserTabUi? get() = tabs.firstOrNull { it.id == activeId }
}

/** Everything the panel can ask for. */
sealed interface BrowserAction {
    data object FocusAddress : BrowserAction
    data class Open(val url: String) : BrowserAction
    data object Back : BrowserAction
    data object Forward : BrowserAction
    data object Reload : BrowserAction
    data object Stop : BrowserAction
    data object TextDone : BrowserAction
    data class Show(val face: BrowserFace) : BrowserAction
    data class NewTab(val incognito: Boolean) : BrowserAction
    data class PickTab(val id: Int) : BrowserAction
    data class CloseTab(val id: Int) : BrowserAction
    data object AskCloseAll : BrowserAction
    data object ToggleBookmark : BrowserAction
    data class RemoveBookmark(val url: String) : BrowserAction
    data class ForgetPage(val url: String) : BrowserAction
    data object SearchHistory : BrowserAction
    data object OpenFind : BrowserAction
    data class FindNext(val forward: Boolean) : BrowserAction
    data object CloseFind : BrowserAction
    data object ToggleDesktop : BrowserAction
    data class ShowZoom(val on: Boolean) : BrowserAction
    data class Zoom(val percent: Int) : BrowserAction
    data object ToggleTall : BrowserAction
    data object InsertAddress : BrowserAction
    data object CopyAddress : BrowserAction
    data object ShareAddress : BrowserAction
    data object OpenOutside : BrowserAction
    data object CopySelection : BrowserAction
    data object InsertSelection : BrowserAction
    data object EndSelection : BrowserAction
    data object AskClearData : BrowserAction
    data object Settings : BrowserAction
    data object UseData : BrowserAction
    data object DismissNotice : BrowserAction

    /** The card's own answers. */
    data class AnswerCard(val yes: Boolean) : BrowserAction
    data class PickChoice(val index: Int) : BrowserAction
    data class LinkTo(val what: LinkUse) : BrowserAction
}

/** What a held link can be put to. */
enum class LinkUse {
    NEW_TAB, INCOGNITO_TAB, COPY, INSERT,

    /** A held picture's own address (Telegram 17609): opened in a tab, copied, shared, or opened in the phone's browser to save. */
    IMAGE_TAB, IMAGE_COPY, IMAGE_SHARE, IMAGE_OUTSIDE,
}

/** What the panel is given: its state, the way to act, and the view of the page to put up. */
class BrowserCallbacks(
    val state: StateFlow<BrowserUi> = MutableStateFlow(BrowserUi()),
    val onAction: (BrowserAction) -> Unit = {},
    /** Called with the frame the page goes in, each time the panel is put together. Null in a preview. */
    val host: BrowserPageHost? = null,
)
