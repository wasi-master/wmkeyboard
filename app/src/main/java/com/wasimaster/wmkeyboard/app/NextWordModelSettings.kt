package com.wasimaster.wmkeyboard.app

import android.content.Context
import android.text.format.Formatter
import androidx.annotation.StringRes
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
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.common.R as CommonR
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Delete
import com.wasimaster.wmkeyboard.core.localllm.LocalLlmCatalog
import com.wasimaster.wmkeyboard.core.localllm.LocalLlmDownloadManager
import com.wasimaster.wmkeyboard.core.localllm.LocalLlmStore
import com.wasimaster.wmkeyboard.core.localllm.NextWordModel
import com.wasimaster.wmkeyboard.core.localllm.NextWordModelDownloads
import com.wasimaster.wmkeyboard.core.localllm.NextWordModels
import com.wasimaster.wmkeyboard.core.modules.FeatureModules
import com.wasimaster.wmkeyboard.core.modules.ModuleState
import com.wasimaster.wmkeyboard.core.netlog.InternetPermission
import com.wasimaster.wmkeyboard.core.settings.MeteredDecision
import com.wasimaster.wmkeyboard.core.settings.NextWordModelChoice
import com.wasimaster.wmkeyboard.core.settings.SettingsDefaults
import com.wasimaster.wmkeyboard.core.settings.SettingsRepository
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** "Larger next-word model". Turning it on fetches what it needs: the chosen model and llama.cpp. */
@Composable
internal fun LargeNextWordsToggle(repository: SettingsRepository, settings: LiveSettings) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ask = remember { DownloadAsk() }
    val lowMemory = settings.watch { it.powerSaving.lowMemory }
    ToggleSetting(
        R.string.typing_large_next_words_title,
        lowMemorySubtitle(lowMemory, R.string.typing_large_next_words_subtitle),
        settings.watch { it.suggestionStrip.largeNextWords },
        info = stringResource(R.string.typing_large_next_words_info),
        enabled = !lowMemory,
        disabledReason = lowMemoryReason(),
        default = SettingsDefaults.suggestionStrip.largeNextWords,
    ) { on ->
        scope.launch { repository.setLargeNextWords(on) }
        // One of AI chat's models has no download here.
        val model = NextWordModelChoice.of(settings.value.suggestionStrip.nextWordModel)
            ?.takeIf { !NextWordModelDownloads.modelFile(context.filesDir, it).isFile }
        if (on && (model != null || !FeatureModules.llama.installed) && InternetPermission.granted) {
            ask.run(context, settings) {
                if (model != null) NextWordModelDownloads.start(context.filesDir, model)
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

/** Counts the models imported from this page, so its rows look at the disk again. */
private val chatModelImports = MutableStateFlow(0)

/** Which model to ask, AI chat's GGUF models included. Picking one downloads nothing: the row below has the button. */
@Composable
internal fun LargeNextWordsChoice(repository: SettingsRepository, settings: LiveSettings) {
    val scope = rememberCoroutineScope()
    val filesDir = LocalContext.current.filesDir
    val selected = settings.watch { it.suggestionStrip.nextWordModel }
    val chatDownloads by LocalLlmDownloadManager.states.collectAsState()
    val imports by chatModelImports.collectAsState()
    val chatModels by produceState(emptyList<NextWordModels.ChatModel>(), chatDownloads, imports) {
        value = withContext(Dispatchers.IO) { NextWordModels.chatModels(filesDir) }
    }
    val options = NextWordModelChoice.entries.map { it.name to it.label } + chatModels.map { it.id to it.name }
    ChoiceSetting(
        R.string.typing_large_next_words_choice_title,
        info = stringResource(
            R.string.typing_large_next_words_choice_info,
            Formatter.formatShortFileSize(LocalContext.current, NextWordModels.MAX_CHAT_BYTES),
        ),
        // A chat model deleted since keeps its place, or the row would show nothing picked.
        options = if (options.any { it.first == selected }) {
            options
        } else {
            options + (selected to selected.removePrefix(LocalLlmStore.CUSTOM_PREFIX))
        },
        selected = selected,
        default = SettingsDefaults.suggestionStrip.nextWordModel,
        detail = { id ->
            ChoiceDetail(
                stringResource(
                    when (NextWordModelChoice.of(id)) {
                        NextWordModelChoice.SMOLLM2_135M -> R.string.typing_large_next_words_smollm2_135m_desc
                        NextWordModelChoice.GPT2 -> R.string.typing_large_next_words_gpt2_desc
                        NextWordModelChoice.GEMMA3_270M -> R.string.typing_large_next_words_gemma3_270m_desc
                        NextWordModelChoice.SMOLLM2_360M -> R.string.typing_large_next_words_smollm2_360m_desc
                        NextWordModelChoice.QWEN3_06B -> R.string.typing_large_next_words_qwen3_06b_desc
                        null -> R.string.typing_large_next_words_chat_desc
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
    val id = settings.watch { it.suggestionStrip.nextWordModel }
    val model = NextWordModelChoice.of(id)
    if (model == null) {
        ChatModelRow(id, settings)
        return
    }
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

/** How a chat model picked for next words stands. */
private enum class ChatModelStatus(@StringRes val text: Int) {
    CHECKING(R.string.typing_large_next_words_chat_checking),
    READY(R.string.typing_large_next_words_chat_ready),
    UNREADABLE(R.string.typing_large_next_words_chat_unreadable),
    MISSING(R.string.typing_large_next_words_chat_missing),

    /** llama.cpp is not here to ask. */
    UNKNOWN(R.string.typing_large_next_words_chat_desc),
}

/** The picked chat model, and whether the word search can read it. AI chat downloads and deletes it. */
@Composable
private fun ChatModelRow(id: String, settings: LiveSettings) {
    val context = LocalContext.current.applicationContext
    val module by FeatureModules.llama.state.collectAsState()
    val chatDownloads by LocalLlmDownloadManager.states.collectAsState()
    val imports by chatModelImports.collectAsState()
    // Keyed on whether its file is there, not on every step of a chat download.
    val file by produceState<Pair<String, File?>?>(null, id, chatDownloads, imports) {
        value = withContext(Dispatchers.IO) { id to NextWordModels.file(context.filesDir, id) }
    }
    val found = file?.takeIf { it.first == id }
    val status by produceState(ChatModelStatus.CHECKING, found, module is ModuleState.Installed, imports) {
        value = ChatModelStatus.CHECKING
        if (found == null) return@produceState
        val model = found.second
        value = if (model == null) {
            ChatModelStatus.MISSING
        } else {
            when (withContext(Dispatchers.IO) { NextWordModel.canRead(context, model, settings.value.ai.localBackend) }) {
                true -> ChatModelStatus.READY
                false -> ChatModelStatus.UNREADABLE
                null -> ChatModelStatus.UNKNOWN
            }
        }
    }
    WmRow(
        title = LocalLlmCatalog.byId(id)?.displayName ?: id.removePrefix(LocalLlmStore.CUSTOM_PREFIX),
        icon = SettingsRowIcons[R.string.typing_large_next_words_choice_title],
        subtitle = stringResource(status.text),
    )
}

/** Adds a GGUF of the user's own, as AI chat's import does, so it can be picked above and in AI chat. */
@Composable
internal fun LargeNextWordsImport() {
    var importing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    ImportModelButton(
        importing = importing,
        onStart = {
            importing = true
            error = null
        },
        onDone = {
            importing = false
            error = it
            chatModelImports.update { count -> count + 1 }
        },
    )
    error?.let { CaptionText(it, error = true) }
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
