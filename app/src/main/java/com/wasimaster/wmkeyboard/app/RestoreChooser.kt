package com.wasimaster.wmkeyboard.app

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.core.util.safeQuantityString
import com.wasimaster.wmkeyboard.core.util.safeString
import com.wasimaster.wmkeyboard.common.R as CommonR
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Close
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.ExpandLess
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.ExpandMore
import com.wasimaster.wmkeyboard.core.script.LanguageRegistry
import com.wasimaster.wmkeyboard.core.settings.ConfigBackup
import com.wasimaster.wmkeyboard.core.settings.SelectiveRestore
import com.wasimaster.wmkeyboard.core.settings.SelectiveRestore.Mode
import com.wasimaster.wmkeyboard.core.settings.SelectiveRestore.Part
import com.wasimaster.wmkeyboard.core.settings.SelectiveRestore.Shelf
import com.wasimaster.wmkeyboard.core.settings.SettingGroup
import com.wasimaster.wmkeyboard.core.settings.SettingsRepository
import com.wasimaster.wmkeyboard.core.util.runCancellable
import kotlinx.coroutines.launch
import java.io.InputStream

/**
 * A backup to choose from, opened only while it is read: once to list what is
 * in it and once to restore. An encrypted one is decrypted for each and the
 * plain copy deleted after, so none lies in the cache while somebody reads
 * down the list.
 */
internal fun interface RestoreSource {
    /** Runs [block] with a way to open the bundle. Returns null, or why it could not be opened. */
    suspend fun read(block: suspend (open: () -> InputStream) -> Unit): String?
}

/** The older settings-only file, [text], to choose from like a whole backup. */
internal fun settingsFileSource(context: Context, text: String): RestoreSource = RestoreSource { read ->
    val bundle = SelectiveRestore.bundleOfSettings(text)
    if (bundle == null) {
        context.getString(R.string.backup_not_a_settings_backup)
    } else {
        read { bundle.byteInputStream() }
        null
    }
}

/** What a chosen restore did. [result] is null when the file stopped reading. */
internal class ChosenRestore(
    val result: SettingsRepository.ConfigImportResult?,
    val choice: SelectiveRestore.Choice,
)

/**
 * What to take from a backup (#1796): its parts, each with what is inside to
 * tick, and for the ones that can, whether they go in beside what is here or
 * in its place. A part left unticked is left alone.
 *
 * Everything is ticked to start with and added rather than replaced, so going
 * straight to Restore loses nothing here. The look is [ForeignBackupDialog]'s,
 * but the rows come in as they are scrolled to: a backup can hold a thousand
 * snippets.
 */
@Composable
internal fun RestoreChooserDialog(
    source: RestoreSource,
    repository: SettingsRepository,
    onDone: (ChosenRestore) -> Unit,
    /** The backup could not be read; the text says why. */
    onFailed: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var listed by remember(source) { mutableStateOf<List<SelectiveRestore.Listed>?>(null) }
    var picks by remember(source) { mutableStateOf(RestorePicks()) }
    var working by remember(source) { mutableStateOf(false) }

    LaunchedEffect(source) {
        var found: List<SelectiveRestore.Listed>? = null
        val problem = source.read { open -> found = repository.listConfig(open) }
        val parts = found
        if (problem != null || parts == null) {
            onFailed(problem ?: context.getString(R.string.backup_import_read_error))
        } else {
            picks = RestorePicks.everything(parts)
            listed = parts
        }
    }

    Dialog(
        onDismissRequest = { if (!working) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 4.dp),
                ) {
                    IconButton(onClick = onDismiss, enabled = !working) {
                        Icon(Icons.Outlined.Close, contentDescription = stringResource(CommonR.string.common_cancel))
                    }
                    Text(stringResource(R.string.restore_choose_title), style = MaterialTheme.typography.titleLarge)
                }
                val parts = listed
                if (parts == null) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                    return@Column
                }
                RestoreChoiceList(
                    parts = parts,
                    picks = picks,
                    onPicks = { if (!working) picks = it },
                    modifier = Modifier.weight(1f),
                )
                HorizontalDivider()
                Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                ) {
                    Button(
                        enabled = !working && !picks.empty,
                        onClick = {
                            working = true
                            scope.launch {
                                val choice = picks.choice(parts)
                                var result: SettingsRepository.ConfigImportResult? = null
                                val problem = source.read { open ->
                                    result = runCancellable { repository.importConfig(choice, open) }.getOrNull()
                                }
                                working = false
                                if (problem != null) onFailed(problem) else onDone(ChosenRestore(result, choice))
                            }
                        },
                    ) {
                        RunGlyph(if (working) RunPhase.RUNNING else RunPhase.IDLE)
                        Text(stringResource(R.string.restore_choose_action))
                    }
                }
            }
        }
    }
}

/**
 * What is ticked: for each part the keys of its items, or [WHOLE] for a part
 * that goes back in one piece. A part with nothing ticked is not here.
 */
internal data class RestorePicks(
    val ticked: Map<Part, Set<String>> = emptyMap(),
    val modes: Map<Part, Mode> = emptyMap(),
) {
    val empty: Boolean get() = ticked.isEmpty()

    fun with(part: Part, keys: Set<String>): RestorePicks =
        copy(ticked = if (keys.isEmpty()) ticked - part else ticked + (part to keys))

    fun mode(part: Part): Mode = modes[part] ?: part.modes.first()

    fun choice(parts: List<SelectiveRestore.Listed>): SelectiveRestore.Choice = SelectiveRestore.Choice(
        parts.mapNotNull { listed ->
            val keys = ticked[listed.part] ?: return@mapNotNull null
            val left = listed.items.mapNotNullTo(HashSet()) { item -> item.key.takeIf { it !in keys } }
            listed.part to SelectiveRestore.PartChoice(mode(listed.part), left)
        }.toMap(),
    )

    companion object {
        const val WHOLE = ""

        fun allOf(listed: SelectiveRestore.Listed): Set<String> =
            if (listed.items.isEmpty()) setOf(WHOLE) else listed.items.mapTo(HashSet()) { it.key }

        fun everything(parts: List<SelectiveRestore.Listed>): RestorePicks =
            RestorePicks(ticked = parts.associate { it.part to allOf(it) })
    }
}

/** A one-tap way to tick a lot at once; what it ticks of a part, none of it being empty. */
private enum class RestorePreset(val labelRes: Int, val of: (SelectiveRestore.Listed) -> Set<String>) {
    EVERYTHING(R.string.restore_choose_preset_everything, { RestorePicks.allOf(it) }),
    NOTHING(R.string.restore_choose_preset_nothing, { emptySet() }),
    NEW(R.string.restore_choose_preset_new, { listed ->
        when {
            listed.items.isEmpty() -> setOf(RestorePicks.WHOLE)
            listed.part == Part.SETTINGS -> listed.items.filter { it.different > 0 }.mapTo(HashSet()) { it.key }
            else -> listed.items.filter { !it.onDevice }.mapTo(HashSet()) { it.key }
        }
    }),
    SETTINGS(R.string.restore_choose_preset_settings, { if (it.part == Part.SETTINGS) RestorePicks.allOf(it) else emptySet() }),
    CONTENT(R.string.restore_choose_preset_content, { if (it.part == Part.SETTINGS) emptySet() else RestorePicks.allOf(it) }),
}

@Composable
private fun RestoreChoiceList(
    parts: List<SelectiveRestore.Listed>,
    picks: RestorePicks,
    onPicks: (RestorePicks) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var opened by remember(parts) { mutableStateOf<Set<Part>>(emptySet()) }
    LazyColumn(modifier.fillMaxWidth()) {
        item(key = "intro") {
            Text(
                stringResource(R.string.restore_choose_intro),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
        item(key = "presets") {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            ) {
                for (preset in RestorePreset.entries) {
                    AssistChip(
                        onClick = {
                            onPicks(
                                picks.copy(
                                    ticked = parts.associate { it.part to preset.of(it) }.filterValues { it.isNotEmpty() },
                                ),
                            )
                        },
                        label = { Text(stringResource(preset.labelRes)) },
                    )
                }
            }
        }
        for (listed in parts) {
            val part = listed.part
            val ticked = picks.ticked[part].orEmpty()
            val open = part in opened && listed.items.isNotEmpty()
            item(key = "part:${part.name}") {
                RestorePartHeader(
                    listed = listed,
                    ticked = ticked,
                    mode = picks.mode(part),
                    open = open,
                    onOpen = { opened = if (part in opened) opened - part else opened + part },
                    onTicked = { onPicks(picks.with(part, it)) },
                    onMode = { onPicks(picks.copy(modes = picks.modes + (part to it))) },
                )
            }
            if (!open) continue
            for ((group, inGroup) in listed.items.groupBy { it.group }.toList().sortedBy { (group, _) -> group != null }) {
                if (group != null) {
                    item(key = "group:${part.name}:${group.shelf.name}:${group.name}") {
                        val keys = inGroup.map { it.key }.toSet()
                        ForeignSectionHeader(
                            title = shelfTitle(context, group),
                            state = tickState(keys.count { it in ticked }, keys.size),
                            onToggle = { on -> onPicks(picks.with(part, if (on) ticked + keys else ticked - keys)) },
                            modifier = Modifier.padding(start = 16.dp),
                        )
                    }
                }
                items(inGroup, key = { "item:${part.name}:${it.key}" }) { item ->
                    PickItemRow(
                        title = itemTitle(context, part, item),
                        subtitle = itemDetail(context, part, item),
                        swatch = item.colours,
                        checked = item.key in ticked,
                        onChecked = { on -> onPicks(picks.with(part, if (on) ticked + item.key else ticked - item.key)) },
                    )
                }
            }
        }
    }
}

internal fun tickState(on: Int, of: Int): ToggleableState = when (on) {
    0 -> ToggleableState.Off
    of -> ToggleableState.On
    else -> ToggleableState.Indeterminate
}

/** A part: its tick, its name and size, a way to see inside, and how it goes back. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RestorePartHeader(
    listed: SelectiveRestore.Listed,
    ticked: Set<String>,
    mode: Mode,
    open: Boolean,
    onOpen: () -> Unit,
    onTicked: (Set<String>) -> Unit,
    onMode: (Mode) -> Unit,
) {
    val context = LocalContext.current
    val part = listed.part
    val title = partTitle(context, part)
    val all = RestorePicks.allOf(listed)
    val state = tickState(ticked.size, all.size)
    val toggle = { onTicked(if (state == ToggleableState.On) emptySet() else all) }
    val description = stringResource(R.string.foreign_backup_section_toggle_desc, title)
    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clickable { if (listed.items.isEmpty()) toggle() else onOpen() }
                .padding(start = 4.dp, end = 4.dp),
        ) {
            TriStateCheckbox(
                state = state,
                onClick = toggle,
                modifier = Modifier.semantics { contentDescription = description },
            )
            Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(
                    partSize(context, listed, ticked.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (listed.items.isNotEmpty()) {
                IconButton(onClick = onOpen) {
                    Icon(
                        if (open) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                        contentDescription = stringResource(
                            if (open) R.string.restore_choose_hide_desc else R.string.restore_choose_show_desc,
                            title,
                        ),
                    )
                }
            }
        }
        if (ticked.isEmpty()) return@Column
        if (part.modes.size > 1) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(start = 52.dp, end = 16.dp),
            ) {
                for (each in part.modes) {
                    FilterChip(
                        selected = each == mode,
                        onClick = { onMode(each) },
                        label = {
                            Text(
                                stringResource(
                                    when (each) {
                                        Mode.MERGE -> R.string.restore_choose_merge
                                        Mode.REPLACE -> R.string.restore_choose_replace
                                    },
                                ),
                            )
                        },
                    )
                }
            }
        }
        // Another device's typing counts go in beside this one's, not over them.
        if (mode == Mode.REPLACE && part != Part.STATISTICS) {
            Text(
                stringResource(R.string.restore_choose_replace_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(start = 52.dp, end = 16.dp, bottom = 4.dp),
            )
        }
    }
}

private fun partTitle(context: Context, part: Part): String =
    if (part == Part.LAYOUTS) context.getString(R.string.restore_choose_layouts) else sectionLabel(context, part.section)

/** "12 snippets", and how many of them are ticked when some are not. */
private fun partSize(context: Context, listed: SelectiveRestore.Listed, ticked: Int): String {
    val size = if (listed.part == Part.LAYOUTS) {
        context.resources.safeQuantityString(R.plurals.restore_choose_layouts_count, listed.count, listed.count)
    } else {
        sectionSummary(context, listed.part.section, listed.count)
    }
    val here = listed.items.count { it.onDevice }
    return listOfNotNull(
        size,
        context.safeString(R.string.restore_choose_here_count, here).takeIf { here > 0 },
        context.safeString(R.string.restore_choose_ticked_count, ticked, listed.items.size)
            .takeIf { ticked > 0 && ticked < listed.items.size },
    ).joinToString(" · ")
}

private fun itemTitle(context: Context, part: Part, item: SelectiveRestore.Item): String = when {
    part == Part.SETTINGS -> context.getString(settingGroupTitle(SettingGroup.entries.first { it.id == item.key }))
    part == Part.CLOCK && item.key == SelectiveRestore.CLOCK_OPTIONS -> context.getString(R.string.restore_choose_clock_options)
    part == Part.ICONS && item.key == SelectiveRestore.ICON_LIBRARY -> context.getString(R.string.restore_choose_own_icons)
    item.title.isBlank() -> context.getString(R.string.restore_choose_unnamed)
    else -> item.title
}

private fun itemDetail(context: Context, part: Part, item: SelectiveRestore.Item): String? {
    fun counted(plural: Int) = context.resources.safeQuantityString(plural, item.count, item.count).takeIf { item.count > 0 }
    return listOfNotNull(
        when (part) {
            Part.LAYOUTS, Part.WORDLISTS -> item.detail.takeIf { it.isNotEmpty() }?.let { LanguageRegistry.byId(it).displayName }
            else -> item.detail.takeIf { it.isNotEmpty() }
        },
        when (part) {
            Part.SETTINGS -> counted(R.plurals.backup_section_settings_count)
            Part.TODO -> counted(R.plurals.restore_choose_steps_count)
            Part.STICKERS -> counted(R.plurals.restore_choose_stickers_count)
            Part.ICONS -> counted(R.plurals.restore_choose_icons_count)
            else -> null
        },
        when {
            part != Part.SETTINGS -> null
            item.different == 0 -> context.getString(R.string.restore_choose_settings_same)
            else -> context.safeString(R.string.restore_choose_settings_different, item.different)
        },
        context.getString(R.string.restore_choose_here).takeIf { item.onDevice },
    ).joinToString(" · ").ifEmpty { null }
}

private fun shelfTitle(context: Context, group: SelectiveRestore.Group): String = when (group.shelf) {
    Shelf.FOLDER -> group.name.ifBlank { context.getString(R.string.restore_choose_unnamed) }
    Shelf.ARCHIVED -> context.getString(R.string.restore_choose_shelf_archived)
    Shelf.TRASH -> context.getString(R.string.restore_choose_shelf_trash)
    Shelf.DONE -> context.getString(R.string.restore_choose_shelf_done)
    Shelf.ALARMS -> context.getString(R.string.restore_choose_shelf_alarms)
    Shelf.PRESETS -> context.getString(R.string.restore_choose_shelf_presets)
    Shelf.COUNTDOWNS -> context.getString(R.string.restore_choose_shelf_countdowns)
}

/** The home screen's own names where a group is one of its pages. */
internal fun settingGroupTitle(group: SettingGroup): Int = when (group) {
    SettingGroup.TYPING -> R.string.home_typing_title
    SettingGroup.KEYPRESS -> R.string.home_keypress_title
    SettingGroup.LANGUAGES -> R.string.home_languages_title
    SettingGroup.APPEARANCE -> R.string.home_appearance_title
    SettingGroup.SIZE -> R.string.home_layout_title
    SettingGroup.TOOLBAR -> R.string.restore_choose_group_toolbar
    SettingGroup.EMOJI -> R.string.restore_choose_group_emoji
    SettingGroup.CLIPBOARD -> R.string.restore_choose_group_clipboard
    SettingGroup.VOICE -> R.string.home_voice_title
    SettingGroup.AI -> R.string.home_ai_title
    SettingGroup.TOOLS -> R.string.home_tools_title
    SettingGroup.PRIVACY -> R.string.restore_choose_group_privacy
    SettingGroup.APP -> R.string.restore_choose_group_app
    SettingGroup.ACCOUNTS -> R.string.restore_choose_group_accounts
    SettingGroup.OTHER -> R.string.restore_choose_group_other
}

/**
 * The restored [sections] by name for the middle of a sentence. The layouts
 * are stored in the settings, so with a [choice] they are told apart from them.
 */
internal fun restoredNames(
    context: Context,
    sections: List<ConfigBackup.Section>,
    choice: SelectiveRestore.Choice?,
): String = sections.flatMap { section ->
    val label = sectionLabelLowercase(context, section)
    if (choice == null || section != ConfigBackup.Section.SETTINGS) return@flatMap listOf(label)
    listOfNotNull(
        label.takeIf { Part.SETTINGS in choice.parts },
        context.getString(R.string.restore_choose_layouts_lowercase).takeIf { Part.LAYOUTS in choice.parts },
    )
}.joinToString()
