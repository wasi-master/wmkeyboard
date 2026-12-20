package com.wasimaster.wmkeyboard.app

import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.core.util.AppToast as Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.common.R as CommonR
import com.wasimaster.wmkeyboard.core.settings.BrowserSettings
import com.wasimaster.wmkeyboard.core.settings.SettingsDefaults
import com.wasimaster.wmkeyboard.core.settings.SettingsRepository
import com.wasimaster.wmkeyboard.core.settings.ToolbarTool
import com.wasimaster.wmkeyboard.ime.browser.BrowserData
import com.wasimaster.wmkeyboard.ime.browser.BrowserLinkEntry
import com.wasimaster.wmkeyboard.ime.browser.BrowserStore
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/**
 * The Browser tool's page (#1783): how its panel opens, how big pages write,
 * where a search goes, and what it remembers of the pages opened in it.
 */
@Composable
internal fun BrowserToolSettings(repository: SettingsRepository, settings: LiveSettings, onNavigate: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    val percent = stringResource(R.string.typing_value_percent)
    val resultsHere = settings.watch { it.browser.openSearchResults }

    SettingsGroup(stringResource(R.string.tooldetail_browser_pages_group)) {
        item {
            ToggleSetting(
                R.string.tooldetail_browser_tall_title,
                stringResource(R.string.tooldetail_browser_tall_subtitle),
                settings.watch { it.browser.tall },
                info = stringResource(R.string.tooldetail_browser_tall_info),
                default = SettingsDefaults.browser.tall,
            ) { scope.launch { repository.setBrowserTall(it) } }
        }
        item {
            SliderSetting(
                R.string.tooldetail_browser_text_size_title,
                subtitle = stringResource(R.string.tooldetail_browser_text_size_subtitle),
                value = settings.watch { it.browser.textZoom }.toFloat(),
                range = BrowserSettings.MIN_ZOOM.toFloat()..BrowserSettings.MAX_ZOOM.toFloat(),
                steps = (BrowserSettings.MAX_ZOOM - BrowserSettings.MIN_ZOOM) / BrowserSettings.ZOOM_STEP - 1,
                display = { percent.format(it.roundToInt()) },
                info = stringResource(R.string.tooldetail_browser_text_size_info),
                default = SettingsDefaults.browser.textZoom.toFloat(),
            ) { scope.launch { repository.setBrowserTextZoom(it.roundToInt()) } }
        }
        item {
            ToggleSetting(
                R.string.tooldetail_browser_hide_bars_title,
                stringResource(R.string.tooldetail_browser_hide_bars_subtitle),
                settings.watch { it.browser.hideBarsOnScroll },
                info = stringResource(R.string.tooldetail_browser_hide_bars_info),
                default = SettingsDefaults.browser.hideBarsOnScroll,
            ) { scope.launch { repository.setBrowserHideBarsOnScroll(it) } }
        }
        item {
            ToggleSetting(
                R.string.tooldetail_browser_results_title,
                stringResource(R.string.tooldetail_browser_results_subtitle),
                settings.watch { it.browser.openSearchResults },
                info = stringResource(R.string.tooldetail_browser_results_info),
                default = SettingsDefaults.browser.openSearchResults,
            ) { scope.launch { repository.setBrowserOpenSearchResults(it) } }
        }
        item(visible = resultsHere) {
            ToggleSetting(
                R.string.tooldetail_browser_results_incognito_title,
                stringResource(R.string.tooldetail_browser_results_incognito_subtitle),
                settings.watch { it.browser.searchResultsIncognito },
                info = stringResource(R.string.tooldetail_browser_results_incognito_info),
                default = SettingsDefaults.browser.searchResultsIncognito,
            ) { scope.launch { repository.setBrowserSearchResultsIncognito(it) } }
        }
        // The component's state is the setting, as with a tool's app-list entry (Telegram 17696).
        item(visible = true, waitsOnSetting = false) {
            val context = LocalContext.current
            var links by remember { mutableStateOf(BrowserLinkEntry.isOn(context)) }
            ToggleSetting(
                R.string.tooldetail_browser_links_title,
                stringResource(R.string.tooldetail_browser_links_subtitle),
                links,
                info = stringResource(R.string.tooldetail_browser_links_info),
                default = false,
            ) { on ->
                BrowserLinkEntry.setOn(context, on)
                links = on
            }
        }
        item {
            NavRow(
                R.string.tooldetail_browser_engine_title,
                stringResource(R.string.tooldetail_browser_engine_subtitle),
            ) { onNavigate(toolRoute(ToolbarTool.WEB_SEARCH)) }
        }
    }
    BrowserPrivacyGroup(repository, settings)
}

/** What is remembered of the pages, and the two ways to be rid of it. */
@Composable
private fun BrowserPrivacyGroup(repository: SettingsRepository, settings: LiveSettings) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    // The panel and this page share the one list, so what is cleared here is gone there.
    val history by BrowserStore.history.collectAsState()
    LaunchedEffect(Unit) { BrowserStore.load(context) }

    SettingsGroup(
        stringResource(R.string.tooldetail_browser_privacy_group),
        info = stringResource(R.string.tooldetail_browser_privacy_info),
    ) {
        item {
            ToggleSetting(
                R.string.tooldetail_browser_keep_history_title,
                stringResource(R.string.tooldetail_browser_keep_history_subtitle),
                settings.watch { it.browser.keepHistory },
                info = stringResource(R.string.tooldetail_browser_keep_history_info),
                default = SettingsDefaults.browser.keepHistory,
            ) { scope.launch { repository.setBrowserKeepHistory(it) } }
        }
        item {
            ActionRow(
                R.string.tooldetail_browser_clear_history_title,
                subtitle = stringResource(R.string.tooldetail_browser_clear_history_subtitle),
                action = stringResource(CommonR.string.common_clear),
                confirm = stringResource(R.string.tooldetail_browser_clear_history_confirm),
                enabled = history.isNotEmpty(),
            ) { BrowserStore.clearHistory(context) }
        }
        item {
            ActionRow(
                R.string.tooldetail_browser_clear_data_title,
                subtitle = stringResource(R.string.tooldetail_browser_clear_data_subtitle),
                action = stringResource(CommonR.string.common_clear),
                confirm = stringResource(R.string.tooldetail_browser_clear_data_confirm),
            ) {
                BrowserData.clear(context)
                Toast.makeText(context, R.string.tooldetail_browser_cleared_toast, Toast.LENGTH_SHORT).show()
            }
        }
    }
}
