package com.wasimaster.wmkeyboard.app

import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Add
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Delete
import com.wasimaster.wmkeyboard.core.settings.SettingsRepository
import com.wasimaster.wmkeyboard.core.ui.stringResource
import kotlinx.coroutines.launch

/**
 * Apps Continue lists stays out of (#1738): an editor that carries a list on
 * by itself, where the keyboard's marker would be a second one. Google Keep is
 * on the list out of the box. Same shape as [CapitalsAppsGroup], with nothing
 * to switch per app: an app is on the list or it is not.
 */
@Composable
internal fun ContinueListsAppsGroup(repository: SettingsRepository, settings: LiveSettings) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val apps = settings.watch { it.autoText.continueListsSkipApps }
    // Names, not package ids, wherever the app is still installed.
    val labels = remember(apps) {
        val pm = context.packageManager
        apps.associateWith { pkg ->
            runCatching { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() }.getOrDefault(pkg)
        }
    }
    var picking by remember { mutableStateOf(false) }
    SettingsGroup(
        stringResource(R.string.typing_continue_lists_apps_title),
        info = stringResource(R.string.typing_continue_lists_apps_info),
    ) {
        for (pkg in apps.sortedBy { labels[it]?.lowercase() }) {
            item(key = "continue-lists:$pkg", level = SettingLevel.STANDARD) {
                WmRow(
                    title = labels[pkg] ?: pkg,
                    subtitle = pkg,
                    trailing = {
                        IconButton(onClick = { scope.launch { repository.setContinueListsSkipped(pkg, false) } }) {
                            Icon(Icons.Outlined.Delete, contentDescription = stringResource(R.string.typing_continue_lists_apps_remove_desc))
                        }
                    },
                )
            }
        }
        item(level = SettingLevel.STANDARD) {
            WmRow(
                title = stringResource(R.string.typing_continue_lists_apps_add),
                icon = Icons.Outlined.Add,
                onClick = { picking = true },
            )
        }
    }
    if (picking) {
        AppPickerDialog(
            exclude = apps.toList(),
            onPick = { pkg ->
                picking = false
                scope.launch { repository.setContinueListsSkipped(pkg, true) }
            },
            onDismiss = { picking = false },
        )
    }
}
