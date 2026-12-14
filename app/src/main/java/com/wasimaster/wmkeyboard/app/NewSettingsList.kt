package com.wasimaster.wmkeyboard.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Check
import com.wasimaster.wmkeyboard.core.ui.pluralStringResource
import com.wasimaster.wmkeyboard.core.ui.stringResource
import java.text.NumberFormat
import kotlinx.coroutines.launch

/*
 * Every setting the latest update added, in one list (#1673): the new
 * settings bar walks through them one at a time, and a long walk (141 of
 * them) left no way to see what else was there or to go straight to one.
 * A long press on the bar, or its list button, opens this.
 *
 * It is the bar's own list, [NewSettings.entries], in the bar's order, and a
 * pick is a step of the walk ([NewSettings.step]), so the bar carries on from
 * the one picked and Previous and Next go on from there. Nothing new is
 * stored: which ones have been on screen is the borders' own record.
 */

/** How the list marks one new setting. */
internal enum class NewSettingMark {
    /** The one the bar has open now. */
    OPEN,

    /** Been on screen, or tapped, since the update (the borders' day clock, #1242). */
    SEEN,

    /** Not come across yet. */
    NOT_SEEN,
}

/**
 * The mark of each of [count] new settings, in the bar's order: [at] is the
 * one the bar has open (-1 before it has opened one), and [seen] says, by
 * position, which have been on screen.
 */
internal fun newSettingMarks(count: Int, at: Int, seen: (Int) -> Boolean): List<NewSettingMark> =
    List(count) { index ->
        when {
            index == at -> NewSettingMark.OPEN
            seen(index) -> NewSettingMark.SEEN
            else -> NewSettingMark.NOT_SEEN
        }
    }

/**
 * Which way the walk goes when the list jumps from [at] to [to]: on, unless
 * the pick is behind the open one. A hidden row the walk then steps over
 * ([NewSettings.skipHidden]) is passed in that direction, as with Next and
 * Previous.
 */
internal fun newSettingJumpForward(at: Int, to: Int): Boolean = at < 0 || to >= at

/**
 * The list itself, as a sheet at full height. [onOpen] is the bar's: it arms
 * the row's flash and opens its screen. The sheet scrolls to the open one.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NewSettingsListSheet(onOpen: (SettingsSearchEntry) -> Unit, onDismiss: () -> Unit) {
    val entries = NewSettings.entries
    val at = NewSettings.at
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    // Read once per opening: the seen record is not Compose state, and a row
    // only comes on screen behind this sheet once the sheet is gone.
    val marks = remember(entries, at) {
        newSettingMarks(entries.size, at) { NewSettings.seen(entries[it]) }
    }
    val numbers = remember { NumberFormat.getIntegerInstance() }
    // The open one a couple of rows down, so the ones before it show too.
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = (at - 2).coerceAtLeast(0))
    fun pick(index: Int) {
        // Away first, so the screen it opens is not drawn under a sheet on
        // its way out.
        scope.launch { sheetState.hide() }.invokeOnCompletion {
            onDismiss()
            NewSettings.step(index, newSettingJumpForward(NewSettings.at, index))?.let(onOpen)
        }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Text(
            pluralStringResource(R.plurals.shell_new_settings_count, entries.size, entries.size),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 8.dp),
        )
        LazyColumn(state = listState, modifier = Modifier.fillMaxWidth()) {
            itemsIndexed(entries, key = { index, _ -> index }) { index, entry ->
                val mark = marks.getOrElse(index) { NewSettingMark.NOT_SEEN }
                val open = mark == NewSettingMark.OPEN
                ListItem(
                    headlineContent = {
                        Text(entry.title, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    },
                    supportingContent = entry.screen.takeIf { entry.screenPath.isNotEmpty() }?.let { path ->
                        { Text(stringResource(R.string.shell_new_settings_where, path)) }
                    },
                    leadingContent = {
                        // The number the bar counts it by: "New setting 9 of 141".
                        Text(
                            numbers.format(index + 1),
                            style = MaterialTheme.typography.labelLarge,
                            color = if (open) NewSettingGold else MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.End,
                            modifier = Modifier.widthIn(min = 28.dp),
                        )
                    },
                    trailingContent = when (mark) {
                        NewSettingMark.OPEN -> {
                            {
                                Text(
                                    stringResource(R.string.shell_new_settings_list_open),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = NewSettingGold,
                                )
                            }
                        }
                        NewSettingMark.SEEN -> {
                            {
                                Icon(
                                    Icons.Outlined.Check,
                                    contentDescription = stringResource(R.string.shell_new_settings_list_seen),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        NewSettingMark.NOT_SEEN -> null
                    },
                    colors = ListItemDefaults.colors(
                        containerColor = if (open) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                    ),
                    modifier = Modifier
                        .padding(horizontal = 8.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { pick(index) },
                )
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}
