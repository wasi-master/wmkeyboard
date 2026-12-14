package com.wasimaster.wmkeyboard.app.assistant

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.navigation.NavBackStackEntry
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.app.EntryWeight
import com.wasimaster.wmkeyboard.app.LiveSettings
import com.wasimaster.wmkeyboard.app.LocalRowLinkKey
import com.wasimaster.wmkeyboard.app.SettingLinks
import com.wasimaster.wmkeyboard.app.SettingsSearchEntry
import com.wasimaster.wmkeyboard.app.currentLinkRoute
import com.wasimaster.wmkeyboard.core.ui.stringResource
import kotlin.math.abs

/**
 * The settings page the assistant was opened from (#1798), and the row on it
 * whose "?" was open, if one was: what "this page" and "this setting" mean.
 */
internal data class AssistantPage(val route: String, @StringRes val rowRes: Int = 0) {

    /**
     * This page as [index] knows it, or null for one it has no rows of, such
     * as the home list. A page of one thing (a mode, a layout) is listed under
     * its pattern, so its rows are found through that.
     */
    fun on(index: List<SettingsSearchEntry>): Known? {
        val here = index.filter { entry ->
            entry.route == route || entry.screenPattern?.let { route.startsWith(it.substringBefore('{')) } == true
        }
        val rows = here.filter { it.isRow }
        val name = rows.firstOrNull()?.screen?.takeIf { it.isNotEmpty() } ?: here.firstOrNull()?.title ?: return null
        val row = if (rowRes == 0) null else (here + index).firstOrNull { it.titleRes == rowRes }
        return Known(name, row, rows)
    }

    class Known(val name: String, val row: SettingsSearchEntry?, val rows: List<SettingsSearchEntry>)

    companion object {
        /** The page [entry] shows, or null for one whose route cannot be written out. */
        fun of(entry: NavBackStackEntry): AssistantPage? {
            val route = SettingLinks.concreteRoute(entry.destination.route) { name ->
                @Suppress("DEPRECATION")
                entry.arguments?.get(name)?.toString()
            }
            return route?.let { AssistantPage(it) }
        }
    }
}

/** A row on a screen, as against a screen or a tool of its own. */
private val SettingsSearchEntry.isRow: Boolean
    get() = weight == EntryWeight.NORMAL || weight == EntryWeight.PRIMARY

/**
 * What to ask next (#1798): the rows beside the ones the last answer was
 * about, and their page. Worked out here from the index rather than asked of
 * the model, so it costs nothing and never names a row that is not there.
 */
internal data class AssistantFollowUps(val rows: List<SettingsSearchEntry>, val page: String) {
    companion object {
        private const val ROWS = 2
        private val LINK = Regex(SettingRefs.LINK_SCHEME + """s\d+""")

        /**
         * The follow-ups to the last exchange in [items], or null when it
         * failed or named no setting. [linked] is the key a link names.
         */
        fun to(
            items: List<SettingsAssistantSession.Item>,
            index: List<SettingsSearchEntry>,
            linked: (String) -> String?,
        ): AssistantFollowUps? {
            val answer = items.takeLastWhile { it !is SettingsAssistantSession.Item.User }
            if (answer.any { it is SettingsAssistantSession.Item.Reply && it.failed }) return null
            val named = answer.flatMap { item ->
                when (item) {
                    is SettingsAssistantSession.Item.Reply -> LINK.findAll(item.text).mapNotNull { linked(it.value) }.toList()
                    is SettingsAssistantSession.Item.Setting -> listOf(item.entryKey)
                    is SettingsAssistantSession.Item.Change ->
                        index.filter { it.isRow && it.titleRes == item.proposal.setting.titleRes }.map { it.key }
                    is SettingsAssistantSession.Item.User -> emptyList()
                }
            }.toSet()
            val about = index.indexOfFirst { it.key in named && it.isRow }
            if (about < 0) return null
            val row = index[about]
            val near = index.withIndex()
                .filter { (_, entry) -> entry.route == row.route && entry.isRow && entry.key !in named && entry.titleRes != 0 }
                .sortedBy { abs(it.index - about) }
                .map { it.value }
                .distinctBy { it.title }
                .take(ROWS)
            val page = row.screenPath.lastOrNull().orEmpty()
            return if (near.isEmpty() || page.isEmpty()) null else AssistantFollowUps(near, page)
        }
    }
}

/**
 * The way to the assistant from a row's "?" (#1798), published over every
 * settings screen as [LocalAssistantDoor].
 */
@Stable
internal class AssistantDoor(
    private val context: Context,
    private val settings: LiveSettings,
    private val open: () -> Unit,
) {
    /** Whether the assistant is offered and has a model to ask. Reads the model list, so not for a row to ask. */
    fun answers(): Boolean = SettingsAssistantGate.offered(settings.value) &&
        SettingsAssistantSession.choices(context, settings.value).isNotEmpty()

    /** Opens the assistant with [question] in its box and [page] as what it is about. */
    fun ask(question: String, page: AssistantPage?) {
        SettingsAssistantSession.hand(question, page)
        open()
    }
}

internal val LocalAssistantDoor = compositionLocalOf<AssistantDoor?> { null }

/**
 * Asks the assistant about the row around the caller, called [title], or null
 * when there is no assistant to ask. Looked up once, as a dialog opens.
 */
@Composable
internal fun rememberAskAbout(title: String): (() -> Unit)? {
    val door = LocalAssistantDoor.current ?: return null
    val answers = remember(door) { door.answers() }
    if (!answers) return null
    val route = currentLinkRoute()
    val row = LocalRowLinkKey.current?.key ?: 0
    val question = stringResource(R.string.settings_assistant_ask_about, title)
    return remember(door, route, row, question) {
        { door.ask(question, route?.let { AssistantPage(it, row) }) }
    }
}
