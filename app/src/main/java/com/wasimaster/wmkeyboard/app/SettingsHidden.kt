package com.wasimaster.wmkeyboard.app

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Tune
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Visibility
import com.wasimaster.wmkeyboard.core.settings.SettingsRepository
import com.wasimaster.wmkeyboard.core.ui.ScrollRail
import com.wasimaster.wmkeyboard.core.ui.pluralStringResource
import com.wasimaster.wmkeyboard.core.ui.rememberScrollRailState
import com.wasimaster.wmkeyboard.core.ui.stringResource
import kotlinx.coroutines.launch

/*
 * Hidden settings (#2015): individual rows the user hid with a long press, so
 * a long settings list can be cut down to what they use. Depth
 * (SettingsDepth.kt) trims by the author's tiers, this trims by the user's own
 * choice.
 *
 * Stored like a favourite (SettingsFavourites.kt): one `wmkeyboard://` link per
 * hidden row, plus the names it was drawn with for the list below. The store
 * holds ONLY what the user hid — never a visible-list — so a row a later
 * version adds is shown until the user hides it. A hidden row keeps its value
 * and is still reached by a search or a direct link: HighlightableRow draws it
 * in place while a DepthReveal is in force, exactly as a row above the depth is.
 *
 * It does not hang on the favourites button, and the row that opens the list
 * can't be hidden itself: either would leave rows missing with no way back.
 */

/**
 * The hidden rows as the settings screens use them: the list, the check every
 * named row makes while composing, and the edits that write it back. Each edit
 * is the whole new list, written in one go, as favourites are.
 *
 * [titles] is what the rows are called in today's language, where that is
 * known; the names they were hidden with count too.
 */
@Stable
internal class SettingsHiddenState(
    val items: List<SettingsFavourite>,
    titles: Set<String> = emptySet(),
    private val write: (List<SettingsFavourite>) -> Unit,
) {
    /** The hidden rows' links. */
    val links: Set<String> = items.mapTo(HashSet()) { it.link }

    /** The title resources the hidden rows are named by. */
    private val names: Set<String> = items.mapNotNullTo(HashSet()) { item ->
        SettingsDeepLink.parse(item.link)?.setting?.takeIf { it.isNotEmpty() }
    }

    private val titles: Set<String> = items.mapTo(HashSet(titles)) { it.label }

    fun contains(link: String): Boolean = link in links

    /**
     * Whether a row could be a hidden one, going by its title resource [name],
     * or by its drawn [title] when it has none. Every row on a page asks, and
     * the full answer builds the search index for a row that has only a title,
     * so this turns away all but the rows that share a name with a hidden one.
     */
    fun mayHide(name: String?, title: String?): Boolean =
        if (name != null) name != MANAGE_ROW && name in names else title != null && title in titles

    /**
     * Whether the row named by [key] or [title] on [route] is hidden. The link
     * is made the way the hold menu makes the one it stores, so the two match
     * for any row that has one.
     */
    fun hides(links: SettingLinkContext, route: String?, title: String?, @StringRes key: Int): Boolean =
        mayHide(links.nameOf(key), title) &&
            links.target(route, title, key)?.let { contains(SettingsFavourites.rowLink(it)) } == true

    /** Hides [item] unless its link is already hidden. */
    fun hide(item: SettingsFavourite) {
        if (!contains(item.link)) write(items + item)
    }

    /** Brings the row named by [link] back. */
    fun show(link: String) = write(items.filterNot { it.link == link })

    companion object {
        /** [HiddenSettingsRow]'s title resource. */
        private const val MANAGE_ROW = "hidden_manage_title"

        /** Whether the menu may offer to hide [target]: any row but the one that opens the list. */
        fun canHide(target: SettingLinkTarget): Boolean = target.name != MANAGE_ROW
    }
}

/**
 * The hidden rows, published by the settings root alongside the favourites
 * (see [LocalSettingsFavourites]), and there whether or not those are. Null
 * outside the settings host.
 */
internal val LocalSettingsHidden = compositionLocalOf<SettingsHiddenState?> { null }

/** The [SettingsHiddenState] over [stored], the repository's own form. */
@Composable
internal fun rememberSettingsHidden(stored: List<String>, repository: SettingsRepository): SettingsHiddenState {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val resources = context.resources
    return remember(stored, repository, resources) {
        val hidden = SettingsFavourites.decode(stored)
        val titles = hidden.mapTo(HashSet()) { SettingsFavourites.title(it, null, resources, context.packageName) }
        SettingsHiddenState(hidden, titles) { items ->
            scope.launch { repository.setSettingsHidden(SettingsFavourites.encode(items)) }
        }
    }
}

/**
 * Whether the user hid the row being composed, named as [HighlightableRow]
 * names it. Asks nothing at all until something is hidden.
 */
@Composable
internal fun rowIsHidden(title: String?, @StringRes key: Int): Boolean {
    val hidden = LocalSettingsHidden.current?.takeIf { it.items.isNotEmpty() } ?: return false
    val links = LocalSettingLinks.current ?: return false
    val route = currentLinkRoute()
    return remember(hidden, links, route, title, key) { hidden.hides(links, route, title, key) }
}

/**
 * The row under About › App that opens the list of what the user has hidden.
 * Shown whatever the count, so the way back is there before anything is hidden
 * and after everything is shown again.
 */
@Composable
internal fun HiddenSettingsRow() {
    val hidden = LocalSettingsHidden.current ?: return
    var open by remember { mutableStateOf(false) }
    val count = hidden.items.size
    NavRow(
        R.string.hidden_manage_title,
        if (count == 0) {
            stringResource(R.string.hidden_manage_empty_subtitle)
        } else {
            pluralStringResource(R.plurals.hidden_manage_count, count, count)
        },
    ) { open = true }
    if (open) HiddenSettingsSheet(onDismiss = { open = false })
}

/**
 * The list of hidden rows, opened by [HiddenSettingsRow]. A press on an entry's
 * Show brings that row back; the sheet stays open so several can be shown in a
 * row. Each is named the way a favourite is, by its own title resource read in
 * today's language, falling back to the name it was hidden with.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HiddenSettingsSheet(onDismiss: () -> Unit) {
    val hidden = LocalSettingsHidden.current ?: return
    val links = LocalSettingLinks.current
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val items = hidden.items
    val titles = remember(items, links, context) {
        items.associate { it.link to SettingsFavourites.title(it, links, context.resources, context.packageName) }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        ScrollRail(state = rememberScrollRailState(), fadeColor = BottomSheetDefaults.ContainerColor) {
            Text(
                stringResource(R.string.hidden_manage_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 4.dp),
            )
            if (items.isEmpty()) {
                Text(
                    stringResource(R.string.hidden_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
                )
            } else {
                for (item in items) {
                    key(item.link) {
                        ListItem(
                            headlineContent = { Text(titles[item.link].orEmpty()) },
                            supportingContent = item.path.takeIf { it.isNotEmpty() }?.let { path ->
                                { Text(path.joinToString(" › ")) }
                            },
                            leadingContent = { Icon(Icons.Outlined.Tune, contentDescription = null) },
                            // The whole row brings the setting back; the eye is a
                            // hint, not a second control. A press anywhere on the
                            // row shows it again and leaves the sheet open so
                            // several can be brought back in a row.
                            trailingContent = {
                                // Decorative: the row itself carries the action and
                                // its label for TalkBack, so the eye stays silent.
                                Icon(
                                    Icons.Outlined.Visibility,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            modifier = Modifier
                                .padding(horizontal = 8.dp)
                                .clickable(
                                    onClickLabel = stringResource(R.string.hidden_show_action),
                                ) { hidden.show(item.link) },
                        )
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
