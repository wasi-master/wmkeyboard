package com.wasimaster.wmkeyboard.app

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ListItem
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.common.R as CommonR
import com.wasimaster.wmkeyboard.core.settings.EverythingTools
import com.wasimaster.wmkeyboard.core.settings.Extension
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.core.settings.OnboardingSettings
import com.wasimaster.wmkeyboard.core.settings.OptInOnlyTools
import com.wasimaster.wmkeyboard.core.settings.PersonaDepth
import com.wasimaster.wmkeyboard.core.settings.SettingsRepository
import com.wasimaster.wmkeyboard.core.settings.ToolbarTool
import com.wasimaster.wmkeyboard.core.settings.allows
import com.wasimaster.wmkeyboard.core.settings.extensionsResolved
import com.wasimaster.wmkeyboard.core.settings.isSupportedTool
import com.wasimaster.wmkeyboard.core.ui.pluralStringResource
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.core.util.PlayServices
import kotlinx.coroutines.launch

/**
 * The sets behind "Choose a set of tools" on the Tools screen (#2031). The
 * middle two are the setup wizard's own, under the names it gives them.
 */
internal enum class ToolSet(@StringRes val title: Int) {
    TYPING(R.string.tools_set_typing_title),
    SIMPLE(R.string.onboarding_persona_depth_minimal_title),
    MIDDLE(R.string.onboarding_persona_depth_balanced_title),
    EVERYTHING(R.string.tools_set_everything_title),
}

/** Tools that put text in the field or change what is there, and nothing that goes elsewhere. */
internal val TypingTools: Set<ToolbarTool> = setOf(
    ToolbarTool.EMOJI, ToolbarTool.CLIPBOARD, ToolbarTool.VOICE, ToolbarTool.TEXT_EDIT, ToolbarTool.UNDO,
    ToolbarTool.REDO, ToolbarTool.AUTOCORRECT, ToolbarTool.ONE_HANDED, ToolbarTool.SETTINGS,
)

/** The tools and the feature bundles that are on once a [ToolSet] is picked. */
internal data class ToolSetChange(val tools: Set<ToolbarTool>, val bundles: Set<Extension>)

/**
 * What picking [set] turns on over [settings].
 *
 * A bundle is on while one of its tools is, the rule the Tools page and
 * Extensions already share (#1067), so what a set leaves out goes from both.
 * Keyboard modes that are on stay on: they are rules the user wrote for their
 * apps, and tidying the toolbox should not stop them working.
 */
internal fun toolSetChange(
    set: ToolSet,
    settings: KeyboardSettings,
    playServices: Boolean,
    isSupported: (ToolbarTool) -> Boolean,
): ToolSetChange {
    val now = settings.enabledTools.toSet()
    fun wizard(depth: PersonaDepth) =
        starterTools(OnboardingSettings(personaDepth = depth), playServices, isSupported).orEmpty()
    val picked: Set<ToolbarTool> = when (set) {
        ToolSet.TYPING -> TypingTools.filterTo(LinkedHashSet(), isSupported)
        ToolSet.SIMPLE -> wizard(PersonaDepth.MINIMAL)
        ToolSet.MIDDLE -> wizard(PersonaDepth.BALANCED)
        // The ones no preset turns on stay if they were switched on by hand.
        ToolSet.EVERYTHING -> EverythingTools.toSet() + now.filter { it in OptInOnlyTools }
    }
    if (set == ToolSet.EVERYTHING) return ToolSetChange(picked, Extension.All)
    val modesOn = ToolbarTool.MODES in now && Extension.MODES in settings.extensionsResolved()
    val tools = if (modesOn) picked + ToolbarTool.MODES else picked
    return ToolSetChange(tools, Extension.entries.filterTo(LinkedHashSet()) { ext -> ext.tools.any { it in tools } })
}

/** The tools of [tools] that this build has and whose bundle is in [bundles]: what the keyboard shows. */
internal fun shownTools(
    tools: Collection<ToolbarTool>,
    bundles: Set<Extension>,
    isSupported: (ToolbarTool) -> Boolean,
): Set<ToolbarTool> = tools.filterTo(HashSet()) { isSupported(it) && bundles.allows(it) }

/** "Choose a set of tools": every tool switched at once, with the way back in the undo bar. */
@Composable
internal fun ToolSetRow(repository: SettingsRepository, settings: LiveSettings) {
    var open by rememberSaveable { mutableStateOf(false) }
    // Outside the dialog, which is gone by the time the write runs.
    val scope = rememberCoroutineScope()
    ActionRow(
        title = R.string.tools_set_title,
        subtitle = stringResource(R.string.tools_set_subtitle),
        action = stringResource(R.string.tools_set_action),
    ) { open = true }
    if (!open) return

    val snackbar = LocalSettingsSnackbar.current
    val undoLabel = stringResource(CommonR.string.common_undo)
    val done = stringResource(R.string.tools_set_done)
    val playServices = remember { PlayServices.available }
    val shown = settings.watch { shownTools(it.enabledTools, it.extensionsResolved(), ::isSupportedTool) }
    val changes = settings.watch { s ->
        ToolSet.entries.associateWith { toolSetChange(it, s, playServices, ::isSupportedTool) }
    }
    val pick = { set: ToolSet ->
        open = false
        val before = settings.value
        val change = changes.getValue(set)
        scope.launch {
            repository.setToolSet(change.tools, change.bundles)
            snackbar?.undo(done, undoLabel) {
                scope.launch { repository.setToolSet(before.enabledTools, before.extensionsResolved()) }
            }
        }
        Unit
    }
    AlertDialog(
        onDismissRequest = { open = false },
        title = { Text(stringResource(R.string.tools_set_title)) },
        text = {
            LazyColumn {
                items(ToolSet.entries) { set ->
                    val change = changes.getValue(set)
                    val tools = shownTools(change.tools, change.bundles, ::isSupportedTool)
                    val count = pluralStringResource(R.plurals.tools_set_count, tools.size, tools.size)
                    ListItem(
                        headlineContent = { Text(stringResource(set.title)) },
                        supportingContent = {
                            // Every tool by name would be a wall of a hundred.
                            if (set == ToolSet.EVERYTHING) {
                                Text(count)
                            } else {
                                val names = change.tools.filter { it in tools }.map { stringResource(toolTitle(it)) }
                                Text(count + "\n" + names.joinToString(", "))
                            }
                        },
                        leadingContent = { RadioButton(selected = tools == shown, onClick = { pick(set) }) },
                        colors = transparentListColors(),
                        modifier = Modifier.clickable { pick(set) },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { open = false }) { Text(stringResource(CommonR.string.common_cancel)) }
        },
    )
}
