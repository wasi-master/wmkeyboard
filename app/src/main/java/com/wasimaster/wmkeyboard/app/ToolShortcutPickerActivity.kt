package com.wasimaster.wmkeyboard.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.AdaptiveIconDrawable
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.core.content.ContextCompat
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.wasimaster.wmkeyboard.R
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wasimaster.wmkeyboard.core.settings.DeviceForm
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.core.settings.SettingsRepository
import com.wasimaster.wmkeyboard.core.settings.ToolbarTool
import com.wasimaster.wmkeyboard.core.ui.stringResource
import java.text.Collator

/**
 * A launcher's own "add a shortcut" list (#970): the only way a secondary
 * launcher can add one, since it never sees a pin request. Lists the tools with
 * a panel and hands back what [ToolHomeScreenShortcutRow] would have pinned.
 *
 * The settings pages the app icon's menu can hold come first (#1288). A
 * launcher that is not the default home app may not start an app's shortcuts,
 * so one it copied from that menu opened the app on its home page instead.
 * Handed back from here, the shortcut is a plain intent the launcher starts
 * itself, and lands on the page it names.
 *
 * Sixty-odd rows to scroll, so a search field and an A to Z order sit above
 * them (#1719), as over the App list switches of Tools › Shortcuts to tools.
 */
class ToolShortcutPickerActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val repository = SettingsRepository(applicationContext)
        val tools = ToolLaunch.tools
        setContent {
            val stored = repository.settings
                .collectAsStateWithLifecycle(null as KeyboardSettings?)
            val deviceForm = DeviceForm.of(LocalConfiguration.current.smallestScreenWidthDp)
            val settings = rememberLiveSettings(stored, deviceForm) ?: return@setContent
            AppTheme(settings) {
                var query by rememberSaveable { mutableStateOf("") }
                var byName by rememberSaveable { mutableStateOf(false) }
                val pageNames = AppIconMenu.Page.entries.associateWith { stringResource(it.shortLabel) }
                val toolNames = tools.associateWith { stringResource(toolTitle(it)) }
                val pages = remember(query, byName, pageNames) { pageNames.shown(query, byName) }
                val shown = remember(query, byName, toolNames) { toolNames.shown(query, byName) }
                Surface(Modifier.fillMaxSize()) {
                    LazyColumn(Modifier.safeDrawingPadding()) {
                        item(key = "filter") {
                            ToolListFilter(
                                query = query,
                                onQuery = { query = it },
                                orders = listOf(
                                    false to stringResource(R.string.app_shortcuts_list_sort_tools),
                                    true to stringResource(R.string.app_shortcuts_list_sort_name),
                                ),
                                order = byName,
                                onOrder = { byName = it },
                            )
                        }
                        if (pages.isEmpty() && shown.isEmpty()) {
                            item(key = "empty") { CaptionText(stringResource(R.string.tools_search_empty, query)) }
                        }
                        if (pages.isNotEmpty()) {
                            item(key = "pages_header") { SectionHeader(stringResource(R.string.home_shortcut_picker_pages)) }
                        }
                        items(pages, key = { "page_${it.route}" }) { page ->
                            val name = stringResource(page.shortLabel)
                            WmRow(title = name, icon = SettingsRouteIcons[page.route], onClick = { handBack(page, name) })
                        }
                        if (shown.isNotEmpty()) {
                            item(key = "tools_header") { SectionHeader(stringResource(R.string.shortcut_tools_long)) }
                        }
                        items(shown, key = { it.name }) { tool ->
                            val name = stringResource(toolTitle(tool))
                            WmRow(title = name, icon = toolIconFor(tool), onClick = {
                                val context = this@ToolShortcutPickerActivity
                                val shortcut = ShortcutInfoCompat.Builder(context, "panel_${tool.name}")
                                    .setShortLabel(name)
                                    .setIcon(handBackIcon(context, tool))
                                    .setIntent(ToolLaunch.intent(context, tool))
                                    .build()
                                setResult(
                                    RESULT_OK,
                                    ShortcutManagerCompat.createShortcutResultIntent(this@ToolShortcutPickerActivity, shortcut),
                                )
                                finish()
                            })
                        }
                    }
                }
            }
        }
    }

    /**
     * [tool]'s app-list icon drawn into a picture (#1571). A launcher that
     * reads the shortcut the old way gets the icon as a resource of this app
     * to load itself, and an adaptive icon, which every tool's is, comes out
     * blank in some of them; a picture travels with the shortcut. Drawn as an
     * adaptive one, the background and the glyph over the whole canvas, so the
     * launchers that mask icons get their own shape.
     */
    private fun handBackIcon(context: Context, tool: ToolbarTool): IconCompat = runCatching {
        val drawable = checkNotNull(ContextCompat.getDrawable(context, ToolAppIcons[tool] ?: R.drawable.ic_shortcut_tools))
        val bitmap = Bitmap.createBitmap(HAND_BACK_ICON_PX, HAND_BACK_ICON_PX, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val layers = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && drawable is AdaptiveIconDrawable) {
            listOfNotNull(drawable.background, drawable.foreground)
        } else {
            listOf(drawable)
        }
        for (layer in layers) {
            layer.setBounds(0, 0, HAND_BACK_ICON_PX, HAND_BACK_ICON_PX)
            layer.draw(canvas)
        }
        IconCompat.createWithAdaptiveBitmap(bitmap)
    }.getOrElse { ToolLaunch.icon(context, tool) }

    /** Hands back a shortcut to [page], the same address its line in the app icon's menu opens. */
    private fun handBack(page: AppIconMenu.Page, name: String) {
        val shortcut = ShortcutInfoCompat.Builder(this, "page_${page.route}")
            .setShortLabel(name)
            .setIcon(IconCompat.createWithResource(this, page.icon))
            .setIntent(ToolLaunch.pageIntent(this, page.route))
            .build()
        setResult(RESULT_OK, ShortcutManagerCompat.createShortcutResultIntent(this, shortcut))
        finish()
    }

    /** The keys whose name [query] finds, in their own order or [byName]. */
    private fun <T> Map<T, String>.shown(query: String, byName: Boolean): List<T> {
        val found = entries.filter { matchesToolSearch(it.value, query) }
        val ordered = if (byName) found.sortedWith(compareBy(Collator.getInstance()) { row: Map.Entry<T, String> -> row.value }) else found
        return ordered.map { it.key }
    }

    private companion object {
        /** An adaptive icon's 108 dp canvas at 4x, as the 0.6.7 icons were drawn. */
        const val HAND_BACK_ICON_PX = 432
    }
}
