package com.wasimaster.wmkeyboard.app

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
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.VisibilityOff
import com.wasimaster.wmkeyboard.core.settings.SettingsRepository
import com.wasimaster.wmkeyboard.core.ui.ScrollRail
import com.wasimaster.wmkeyboard.core.ui.rememberScrollRailState
import com.wasimaster.wmkeyboard.core.ui.stringResource
import kotlinx.coroutines.launch

/*
 * Hidden settings (prototype): individual rows the user hid with a long press,
 * so a long settings list can be cut down to what they use. The pain is that
 * there are simply too many rows; depth (SettingsDepth.kt) trims by the
 * author's tiers, this trims by the user's own choice.
 *
 * Stored like a favourite (SettingsFavourites.kt): one `wmkeyboard://` link per
 * hidden row, plus the names it was drawn with for the list below. The store
 * holds ONLY what the user hid — never a visible-list — so a row a later
 * version adds is shown until the user hides it. A hidden row keeps its value
 * and is still reached by a search or a direct link: HighlightableRow draws it
 * in place while a DepthReveal is in force, exactly as a row above the depth is.
 */

/**
 * The hidden rows as the settings screens use them: the list, its links as a
 * set for the check every named row makes while composing, and the edits that
 * write it back. Each edit is the whole new list, written in one go, as
 * favourites are.
 */
@Stable
internal class SettingsHiddenState(
    val items: List<SettingsFavourite>,
    private val write: (List<SettingsFavourite>) -> Unit,
) {
    /** The hidden rows' links, for the O(1) membership check in [HighlightableRow]. */
    val links: Set<String> = items.mapTo(HashSet()) { it.link }

    fun contains(link: String): Boolean = link in links

    /** Hides [item] unless its link is already hidden. */
    fun hide(item: SettingsFavourite) {
        if (!contains(item.link)) write(items + item)
    }

    /** Brings the row named by [link] back. */
    fun show(link: String) = write(items.filterNot { it.link == link })
}

/**
 * The hidden rows, published by the settings root alongside the favourites
 * (see [LocalSettingsFavourites]). Null outside the settings host.
 */
internal val LocalSettingsHidden = compositionLocalOf<SettingsHiddenState?> { null }

/** The [SettingsHiddenState] over [stored], the repository's own form. */
@Composable
internal fun rememberSettingsHidden(stored: List<String>, repository: SettingsRepository): SettingsHiddenState {
    val scope = rememberCoroutineScope()
    return remember(stored, repository) {
        SettingsHiddenState(SettingsFavourites.decode(stored)) { items ->
            scope.launch { repository.setSettingsHidden(SettingsFavourites.encode(items)) }
        }
    }
}

/**
 * The row under About › App that opens the list of what the user has hidden.
 * Shown whatever the count, so the way back is there before anything is hidden
 * and after everything is shown again. Draws nothing where the feature is off.
 */
@Composable
internal fun HiddenSettingsRow() {
    val hidden = LocalSettingsHidden.current ?: return
    var open by remember { mutableStateOf(false) }
    val count = hidden.items.size
    WmRow(
        title = stringResource(R.string.hidden_manage_title),
        subtitle = if (count == 0) {
            stringResource(R.string.hidden_manage_empty_subtitle)
        } else {
            stringResource(R.string.hidden_manage_subtitle, count)
        },
        icon = Icons.Outlined.VisibilityOff,
        onClick = { open = true },
    )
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
