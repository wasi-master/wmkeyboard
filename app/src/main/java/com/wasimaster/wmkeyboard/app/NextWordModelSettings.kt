package com.wasimaster.wmkeyboard.app

import android.content.Context
import android.text.format.Formatter
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.common.R as CommonR
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Delete
import com.wasimaster.wmkeyboard.core.localllm.NextWordModelDownloads
import com.wasimaster.wmkeyboard.core.modules.FeatureModules
import com.wasimaster.wmkeyboard.core.modules.ModuleState
import com.wasimaster.wmkeyboard.core.netlog.InternetPermission
import com.wasimaster.wmkeyboard.core.settings.MeteredDecision
import com.wasimaster.wmkeyboard.core.settings.NextWordModelChoice
import com.wasimaster.wmkeyboard.core.settings.SettingsDefaults
import com.wasimaster.wmkeyboard.core.settings.SettingsRepository
import kotlinx.coroutines.launch

/** "Larger next-word model". Turning it on fetches what it needs: the chosen model and llama.cpp. */
@Composable
internal fun LargeNextWordsToggle(repository: SettingsRepository, settings: LiveSettings) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ask = remember { DownloadAsk() }
    ToggleSetting(
        R.string.typing_large_next_words_title,
        stringResource(R.string.typing_large_next_words_subtitle),
        settings.watch { it.suggestionStrip.largeNextWords },
        info = stringResource(R.string.typing_large_next_words_info),
        default = SettingsDefaults.suggestionStrip.largeNextWords,
    ) { on ->
        scope.launch { repository.setLargeNextWords(on) }
        val model = settings.value.suggestionStrip.nextWordModel
        val missing = !NextWordModelDownloads.modelFile(context.filesDir, model).isFile || !FeatureModules.llama.installed
        if (on && missing && InternetPermission.granted) {
            ask.run(context, settings) {
                NextWordModelDownloads.start(context.filesDir, model)
                if (!FeatureModules.llama.installed) FeatureModules.llama.requestInstall()
            }
        }
    }
    DownloadAskDialogs(ask)
}

/** llama.cpp's own download, while "Larger next-word model" is on and the library is not here. */
@Composable
internal fun LargeNextWordsLibraryRow(module: ModuleState, settings: LiveSettings) {
    val context = LocalContext.current
    val ask = remember { DownloadAsk() }
    when (module) {
        ModuleState.Installed -> Unit
        is ModuleState.Installing -> StateBanner(stringResource(R.string.typing_large_next_words_library_installing))
        is ModuleState.Missing if module.consent != null -> NativeConsentBanner(module.consent.orEmpty(), "llama")
        is ModuleState.Missing -> StateBanner(
            stringResource(
                if (module.failed) {
                    R.string.typing_large_next_words_library_failed
                } else {
                    R.string.typing_large_next_words_library_missing
                },
            ),
            action = stringResource(if (module.failed) CommonR.string.common_retry else CommonR.string.common_download),
            tone = if (module.failed) BannerTone.WARNING else BannerTone.INFO,
            onAction = { ask.run(context, settings) { FeatureModules.llama.requestInstall() } },
        )
    }
    DownloadAskDialogs(ask)
}

/** Which model to ask. Picking one downloads nothing: the row below has the button. */
@Composable
internal fun LargeNextWordsChoice(repository: SettingsRepository, settings: LiveSettings) {
    val scope = rememberCoroutineScope()
    ChoiceSetting(
        R.string.typing_large_next_words_choice_title,
        options = NextWordModelChoice.entries.map { it to it.label },
        selected = settings.watch { it.suggestionStrip.nextWordModel },
        default = SettingsDefaults.suggestionStrip.nextWordModel,
        detail = { model ->
            ChoiceDetail(
                stringResource(
                    when (model) {
                        NextWordModelChoice.SMOLLM2_135M -> R.string.typing_large_next_words_smollm2_135m_desc
                        NextWordModelChoice.GPT2 -> R.string.typing_large_next_words_gpt2_desc
                        NextWordModelChoice.SMOLLM2_360M -> R.string.typing_large_next_words_smollm2_360m_desc
                    },
                ),
            )
        },
    ) { scope.launch { repository.setNextWordModel(it) } }
}

/** The chosen model: its size or how its download is going, and a button to fetch, stop or delete it. */
@Composable
internal fun LargeNextWordsModelRow(settings: LiveSettings) {
    val context = LocalContext.current
    val filesDir = context.filesDir
    val ask = remember { DownloadAsk() }
    val model = settings.watch { it.suggestionStrip.nextWordModel }
    val states by NextWordModelDownloads.state.collectAsState()
    val status = states[model] ?: NextWordModelDownloads.Status.NotDownloaded
    val deleteLabel = stringResource(R.string.typing_large_next_words_delete_desc, model.label)
    LaunchedEffect(Unit) { NextWordModelDownloads.refresh(filesDir) }
    val size = Formatter.formatShortFileSize(context, NextWordModelDownloads.sizeBytes(model))
    WmRow(
        title = model.label,
        icon = SettingsRowIcons[R.string.typing_large_next_words_choice_title],
        subtitle = when (status) {
            is NextWordModelDownloads.Status.Downloading -> stringResource(
                R.string.typing_large_next_words_model_downloading,
                Formatter.formatShortFileSize(context, status.bytes),
                size,
            )
            NextWordModelDownloads.Status.Downloaded -> stringResource(R.string.typing_large_next_words_model_ready, size)
            NextWordModelDownloads.Status.Failed -> stringResource(R.string.typing_large_next_words_model_failed)
            NextWordModelDownloads.Status.NotDownloaded -> stringResource(R.string.typing_large_next_words_model_missing, size)
        },
        trailing = {
            when (status) {
                is NextWordModelDownloads.Status.Downloading -> TextButton(onClick = { NextWordModelDownloads.cancel(model) }) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text(" " + stringResource(CommonR.string.common_cancel))
                }
                NextWordModelDownloads.Status.Downloaded -> IconButton(onClick = { NextWordModelDownloads.delete(filesDir, model) }) {
                    Icon(Icons.Outlined.Delete, contentDescription = deleteLabel, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                NextWordModelDownloads.Status.Failed, NextWordModelDownloads.Status.NotDownloaded -> TextButton(
                    enabled = InternetPermission.granted,
                    onClick = { ask.run(context, settings) { NextWordModelDownloads.start(filesDir, model) } },
                ) {
                    Text(
                        stringResource(
                            if (status == NextWordModelDownloads.Status.Failed) {
                                CommonR.string.common_retry
                            } else {
                                CommonR.string.common_download
                            },
                        ),
                    )
                }
            }
        },
    )
    DownloadAskDialogs(ask)
}

/** A download held back by the metered-network settings: waiting for a yes, or refused. */
private class DownloadAsk {
    var pending by mutableStateOf<(() -> Unit)?>(null)
    var blocked by mutableStateOf(false)

    /** Runs [start] now, after the question, or not at all. */
    fun run(context: Context, settings: LiveSettings, start: () -> Unit) {
        when (downloadDecisionNow(context, settings.value)) {
            MeteredDecision.ALLOWED -> start()
            MeteredDecision.ASK -> pending = start
            MeteredDecision.BLOCKED -> blocked = true
        }
    }
}

@Composable
private fun DownloadAskDialogs(ask: DownloadAsk) {
    ask.pending?.let { start ->
        MeteredDownloadDialog(
            detail = null,
            onConfirm = {
                ask.pending = null
                start()
            },
            onDismiss = { ask.pending = null },
        )
    }
    if (ask.blocked) MeteredBlockedDialog(onDismiss = { ask.blocked = false })
}
