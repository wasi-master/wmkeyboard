package com.wasimaster.wmkeyboard.app

import android.content.ClipboardManager
import android.content.Context
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.core.util.AppToast as Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.core.settings.SettingsDefaults
import com.wasimaster.wmkeyboard.core.settings.SettingsRepository
import com.wasimaster.wmkeyboard.core.tools.OwnRates
import com.wasimaster.wmkeyboard.core.tools.PastedRatesStore
import com.wasimaster.wmkeyboard.core.tools.RatesImport
import com.wasimaster.wmkeyboard.core.tools.RatesText
import com.wasimaster.wmkeyboard.tools.R as ToolsR
import java.text.NumberFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Exchange rates by hand (#1590): the pages they are on, which the browser
 * opens, and the button that reads a copied one. On the offline build this is
 * the only way to rates, so it shows at every depth; elsewhere it is a
 * fallback for when nothing can be fetched, and sits with the details.
 */
@Composable
internal fun RatesPasteGroup() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val filesDir = remember { context.filesDir }
    val pasted by PastedRatesStore.current.collectAsState()
    var showLinks by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { PastedRatesStore.load(filesDir) } }

    SettingsGroup(
        stringResource(R.string.tooldetail_rates_paste_group),
        info = stringResource(R.string.tooldetail_rates_paste_info),
        level = offlineImportLevel,
    ) {
        item {
            WmRow(
                title = stringResource(R.string.tooldetail_rates_paste_title),
                icon = SettingsRowIcons[R.string.tooldetail_rates_paste_title],
                highlightKey = R.string.tooldetail_rates_paste_title,
                supporting = {
                    Column {
                        Text(
                            pasted?.let { RatesText.pasted(context, it) }
                                ?: stringResource(R.string.tooldetail_rates_paste_subtitle),
                        )
                        problem?.let {
                            Text(
                                it,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                    }
                },
                trailing = {
                    Column(horizontalAlignment = Alignment.End) {
                        TextButton(onClick = { showLinks = true }) {
                            Text(stringResource(R.string.tooldetail_rates_links_action))
                        }
                        TextButton(
                            onClick = {
                                val text = copiedText(context)
                                scope.launch { problem = pasteRates(context, text) }
                            },
                        ) {
                            Text(stringResource(R.string.tooldetail_rates_paste_action))
                        }
                    }
                },
            )
        }
        // Here because there is something to delete, not because a setting is on.
        item(visible = pasted != null, waitsOnSetting = false) {
            WmRow(
                title = stringResource(R.string.tooldetail_rates_delete_title),
                icon = SettingsRowIcons[R.string.tooldetail_rates_delete_title],
                trailing = {
                    TextButton(
                        onClick = {
                            problem = null
                            scope.launch(Dispatchers.IO) { PastedRatesStore.clear(filesDir) }
                        },
                    ) {
                        Text(stringResource(R.string.tooldetail_rates_delete_action))
                    }
                },
            )
        }
    }
    if (showLinks) {
        val links = RatesImport.sources().map { OfflineLink(stringResource(RatesText.sourceName(it.provider)), it.url, page = true) }
        OfflineLinksDialog(
            links = links,
            title = stringResource(R.string.tooldetail_rates_links_title),
            body = stringResource(R.string.tooldetail_rates_links_body),
        ) { showLinks = false }
    }
}

/** Reads and saves [text], the copied page. Null once saved, or what was wrong with it. */
private suspend fun pasteRates(context: Context, text: String?): String? {
    val result = withContext(Dispatchers.Default) { RatesImport.read(text, System.currentTimeMillis()) }
    if (result is RatesImport.Result.Refused) return RatesText.problem(context, result)
    val rates = (result as RatesImport.Result.Ok).rates
    val saved = withContext(Dispatchers.IO) { PastedRatesStore.save(context.filesDir, rates, text.orEmpty()) }
    if (!saved) return context.getString(ToolsR.string.core_tools_rates_problem_not_saved)
    Toast.makeText(context, ToolsR.string.core_tools_rates_saved, Toast.LENGTH_SHORT).show()
    return null
}

private fun copiedText(context: Context): String? = runCatching {
    (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
        .primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()
}.getOrNull()

/** Rates typed in by hand, with what was read out of them under the field. */
@Composable
internal fun OwnRatesRow(repository: SettingsRepository, settings: LiveSettings) {
    val text = settings.watch { it.rateSources.ownRates }
    val read = remember(text) {
        val numbers = NumberFormat.getNumberInstance()
        OwnRates.parse(text).entries.joinToString(", ") { (code, rate) -> "${numbers.format(rate)} $code" }
    }
    TextFieldSetting(
        label = stringResource(R.string.tooldetail_currency_own_rates_title),
        value = text,
        hint = if (read.isEmpty()) {
            stringResource(R.string.tooldetail_currency_own_rates_hint)
        } else {
            stringResource(R.string.tooldetail_currency_own_rates_read, read)
        },
        default = SettingsDefaults.rateSources.ownRates,
    ) { repository.setCurrencyOwnRates(it) }
}
