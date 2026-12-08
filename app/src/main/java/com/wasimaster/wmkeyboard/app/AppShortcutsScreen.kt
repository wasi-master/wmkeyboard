package com.wasimaster.wmkeyboard.app

import androidx.annotation.StringRes
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.common.R as CommonR
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Close
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Search
import com.wasimaster.wmkeyboard.core.settings.ToolbarTool
import java.text.Collator

/** Tools › Shortcuts to tools: every tool's home-screen icon, app-list entry and place in the icon's menu. */
internal const val APP_SHORTCUTS_ROUTE = "app_shortcuts"

/** Which picker the screen has open. */
private enum class ShortcutPick { HOME, MENU }

/**
 * The order of the App list group's tools (#1719): the Tools screen's, by
 * name, or the ones already in the app list first and then by name.
 */
private enum class AppListOrder(@StringRes val label: Int) {
    TOOLS(R.string.app_shortcuts_list_sort_tools),
    NAME(R.string.app_shortcuts_list_sort_name),
    LISTED(R.string.app_shortcuts_list_sort_listed),
}

/**
 * The three ways a tool opens without a field, on one page: an icon on the
 * home screen (a picker, then the launcher's own confirmation), the menu a
 * press and hold on the app icon opens (settings pages and tools, in the
 * user's order), and a tool's own entry in the app list (a switch each).
 * Each tool's page has the same three for that tool.
 */
@Composable
internal fun AppShortcutsScreen() {
    val context = LocalContext.current
    var menu by remember { mutableStateOf(AppIconMenu.entries(context)) }
    var listed by remember { mutableStateOf(ToolAppList.shown(context)) }
    var picking by remember { mutableStateOf<ShortcutPick?>(null) }
    val capacity = remember { AppIconMenu.capacity(context) }
    val labelOf: (AppIconMenu.Entry) -> String = { context.getString(AppIconMenu.label(it)) }

    SettingsGroup(
        stringResource(R.string.app_shortcuts_home_group),
        info = stringResource(R.string.app_shortcuts_home_info),
    ) {
        item {
            ActionRow(
                R.string.app_shortcuts_home_add_title,
                subtitle = stringResource(R.string.app_shortcuts_home_add_subtitle),
                action = stringResource(R.string.home_shortcut_add_action),
            ) { picking = ShortcutPick.HOME }
        }
    }

    SettingsGroup(
        stringResource(R.string.app_shortcuts_menu_group),
        info = stringResource(R.string.app_shortcuts_menu_info, capacity),
    ) {
        item {
            if (menu.isEmpty()) {
                CaptionText(stringResource(R.string.app_shortcuts_menu_empty))
            } else {
                ReorderableColumn(
                    items = menu,
                    label = labelOf,
                    onReorder = { order ->
                        menu = order
                        AppIconMenu.set(context, order)
                    },
                    onDelete = { gone ->
                        menu = menu - gone
                        AppIconMenu.set(context, menu)
                    },
                    keepLast = false,
                ) { entry ->
                    MenuEntryGlyph(entry)
                    Spacer(Modifier.width(12.dp))
                    Text(labelOf(entry), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                }
            }
        }
        item {
            ActionRow(
                R.string.app_shortcuts_menu_add_title,
                subtitle = stringResource(R.string.app_shortcuts_menu_add_subtitle),
                action = stringResource(R.string.app_shortcuts_menu_add_action),
            ) { picking = ShortcutPick.MENU }
        }
        item(visible = menu != AppIconMenu.Default, waitsOnSetting = false) {
            ActionRow(
                R.string.app_shortcuts_menu_reset_title,
                subtitle = stringResource(R.string.app_shortcuts_menu_reset_subtitle),
                action = stringResource(R.string.app_shortcuts_menu_reset_action),
            ) {
                AppIconMenu.reset(context)
                menu = AppIconMenu.entries(context)
            }
        }
    }

    // Sixty-odd switches (#1719): a field narrows them by name and chips
    // order them. The order is worked out when it is picked, not on every
    // switch, so a row does not jump away from the finger that turned it on.
    var query by rememberSaveable { mutableStateOf("") }
    var order by rememberSaveable { mutableStateOf(AppListOrder.TOOLS) }
    val names = remember { ToolLaunch.tools.associateWith { context.getString(toolTitle(it)) } }
    val ordered = remember(order) {
        val byName = compareBy(Collator.getInstance()) { tool: ToolbarTool -> names[tool].orEmpty() }
        when (order) {
            AppListOrder.TOOLS -> ToolLaunch.tools
            AppListOrder.NAME -> ToolLaunch.tools.sortedWith(byName)
            AppListOrder.LISTED -> ToolLaunch.tools.sortedWith(compareBy<ToolbarTool> { it !in listed }.then(byName))
        }
    }
    val tokens = remember(query) { normalizeForSearch(query).split(' ').filter { it.isNotEmpty() } }
    val rows = remember(ordered, tokens) {
        if (tokens.isEmpty()) {
            ordered
        } else {
            ordered.filter { tool -> normalizeForSearch(names[tool].orEmpty()).let { name -> tokens.all { name.contains(it) } } }
        }
    }
    SettingsGroup(
        stringResource(R.string.app_shortcuts_list_group),
        info = stringResource(R.string.app_shortcuts_list_info),
    ) {
        item(waitsOnSetting = false) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(stringResource(R.string.tools_search_hint)) },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Outlined.Close, contentDescription = stringResource(CommonR.string.common_clear))
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    for (choice in AppListOrder.entries) {
                        FilterChip(
                            selected = order == choice,
                            onClick = { order = choice },
                            label = { Text(stringResource(choice.label)) },
                        )
                    }
                }
            }
        }
        if (rows.isEmpty()) {
            item(waitsOnSetting = false) { CaptionText(stringResource(R.string.tools_search_empty, query)) }
        }
        for (tool in rows) {
            item {
                ToggleSetting(
                    title = stringResource(toolTitle(tool)),
                    subtitle = null,
                    checked = tool in listed,
                    icon = toolIconFor(tool),
                ) { on ->
                    ToolAppList.setShown(context, tool, on)
                    listed = if (on) listed + tool else listed - tool
                }
            }
        }
    }

    when (picking) {
        ShortcutPick.HOME -> ToolPickerDialog(
            title = stringResource(R.string.app_shortcuts_home_add_title),
            current = null,
            options = ToolLaunch.tools,
            onDismiss = { picking = null },
            onPick = { tool ->
                picking = null
                if (tool != null) pinTool(context, tool)
            },
        )
        ShortcutPick.MENU -> MenuPicker(
            menu = menu,
            onDismiss = { picking = null },
            onPick = { entry ->
                picking = null
                menu = (menu - entry) + entry
                AppIconMenu.set(context, menu)
            },
        )
        null -> Unit
    }
}

/** A line of the menu's glyph: the page's, or the tool's. */
@Composable
private fun MenuEntryGlyph(entry: AppIconMenu.Entry) {
    val tint = MaterialTheme.colorScheme.onSurfaceVariant
    when (entry) {
        is AppIconMenu.Entry.ToolEntry -> Icon(toolIconFor(entry.tool), contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        is AppIconMenu.Entry.PageEntry -> SettingsRouteIcons[entry.page.route]?.let {
            Icon(it, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        }
    }
}

/** What can join the icon's menu: the pages it does not hold, then the tools, grouped as the Tools screen groups them. */
@Composable
private fun MenuPicker(menu: List<AppIconMenu.Entry>, onDismiss: () -> Unit, onPick: (AppIconMenu.Entry) -> Unit) {
    val context = LocalContext.current
    val pages = AppIconMenu.Page.entries.map(AppIconMenu.Entry::PageEntry).filterNot { it in menu }
    val groups = buildList {
        if (pages.isNotEmpty()) {
            add(
                PickerGroup(
                    "pages",
                    stringResource(R.string.home_shortcut_picker_pages),
                    pages.map { entry ->
                        PickerRow(key = entry.token, title = context.getString(entry.page.longLabel)) { onPick(entry) }
                    },
                ),
            )
        }
        for ((title, tools) in ToolGroups) {
            val rows = tools.filter { ToolLaunch.launchable(it) && AppIconMenu.Entry.ToolEntry(it) !in menu }.map { tool ->
                PickerRow(
                    key = tool.name,
                    title = context.getString(toolTitle(tool)),
                    leading = { Icon(toolIconFor(tool), contentDescription = null, modifier = Modifier.size(20.dp)) },
                ) { onPick(AppIconMenu.Entry.ToolEntry(tool)) }
            }
            if (rows.isNotEmpty()) add(PickerGroup("group-$title", stringResource(title), rows))
        }
    }
    ActionPickerPage(
        memoryKey = "app_icon_menu",
        title = stringResource(R.string.app_shortcuts_menu_add_title),
        groups = groups,
        onDismiss = onDismiss,
        radios = false,
    )
}
