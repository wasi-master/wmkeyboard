package com.wasimaster.wmkeyboard.app

import android.text.format.Formatter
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
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.common.R as CommonR
import com.wasimaster.wmkeyboard.core.input.composer.CjkDictDownloadManager
import com.wasimaster.wmkeyboard.core.input.composer.CjkDictPack
import com.wasimaster.wmkeyboard.core.input.composer.CjkDictStore
import com.wasimaster.wmkeyboard.core.input.mozc.MozcData
import com.wasimaster.wmkeyboard.core.input.mozc.MozcRuntime
import com.wasimaster.wmkeyboard.core.modules.DownloadedModuleGate
import com.wasimaster.wmkeyboard.core.modules.FeatureModules
import com.wasimaster.wmkeyboard.core.modules.ModuleState
import com.wasimaster.wmkeyboard.core.settings.MeteredDecision
import com.wasimaster.wmkeyboard.core.settings.SettingsDefaults
import com.wasimaster.wmkeyboard.core.settings.SettingsRepository
import kotlinx.coroutines.launch

/** The two engines Japanese can convert on. */
private enum class JapaneseEngine { BUILT_IN, MOZC }

/** Mozc's two dictionaries. */
private enum class MozcDictionary { STANDARD, EXTENDED }

/**
 * The Japanese screen's engine group: Built-in or Mozc, and with Mozc its
 * library, its dictionary, where it stands, and forgetting what it learnt.
 * Mozc opens by itself once both downloads are here; until then, and before
 * the first unlock, the keyboard keeps converting on the built-in engine.
 * Then which of its two dictionaries it converts with, whether digits join
 * the reading, and "Neural conversion", with zenz's model and llama.cpp's
 * library, which it needs.
 */
@Composable
internal fun MozcEngineGroup(
    repository: SettingsRepository,
    settings: LiveSettings,
) {
    val context = LocalContext.current
    val filesDir = context.filesDir
    val scope = rememberCoroutineScope()
    val notifyDownload = rememberDownloadNotifier()
    val mozcOn = settings.watch { it.cjk.mozcJapanese }
    // A pack that is not published can't be downloaded, so what needs one
    // reads as off whatever is stored (a backup from a newer version).
    val extended = settings.watch { it.cjk.mozcExtended } && MozcData.extendedPack.available
    val zenzOn = settings.watch { it.cjk.mozcZenz } && MozcData.zenzPack.available
    val module by FeatureModules.mozc.state.collectAsState()
    val llama by FeatureModules.llama.state.collectAsState()
    val status by MozcRuntime.status.collectAsState()
    val downloads by CjkDictDownloadManager.states.collectAsState()
    fun statusOf(pack: CjkDictPack) = downloads[pack.id] ?: CjkDictDownloadManager.DownloadStatus.NotDownloaded
    val chosenPack = if (extended) MozcData.extendedPack else MozcData.pack
    val otherPack = if (extended) MozcData.pack else MozcData.extendedPack
    val dataStatus = statusOf(chosenPack)
    val zenzStatus = statusOf(MozcData.zenzPack)
    var meteredFor by remember { mutableStateOf<(() -> Unit)?>(null) }
    var blocked by remember { mutableStateOf(false) }
    var cleared by remember { mutableStateOf(false) }

    /** Runs [start] now, after the metered-network question, or not at all. */
    fun download(start: () -> Unit) {
        when (downloadDecisionNow(context, settings.value)) {
            MeteredDecision.ALLOWED -> start()
            MeteredDecision.ASK -> meteredFor = start
            MeteredDecision.BLOCKED -> blocked = true
        }
    }

    fun downloadPack(pack: CjkDictPack) = download {
        CjkDictDownloadManager.startAll(filesDir, listOf(pack))
        notifyDownload(pack.id, context.getString(pack.displayNameRes), DownloadProgressFlows.cjkDict(context, pack.id))
    }

    fun downloadData() = downloadPack(chosenPack)

    /** What "Neural conversion" needs and is not here yet: the model, and llama.cpp. */
    fun downloadZenz() {
        if (MozcData.zenzFile(filesDir) == null && zenzStatus !is CjkDictDownloadManager.DownloadStatus.Downloading) {
            downloadPack(MozcData.zenzPack)
        }
        if (!FeatureModules.llama.installed) download { FeatureModules.llama.requestInstall() }
    }

    LaunchedEffect(Unit) { CjkDictDownloadManager.refresh(filesDir) }
    // The dictionary landing or going, or the library arriving, changes what
    // Mozc can do; the runtime re-reads the disk and says so through [status].
    LaunchedEffect(dataStatus == CjkDictDownloadManager.DownloadStatus.Downloaded, module, mozcOn, extended) {
        if (mozcOn) MozcRuntime.recheck(context)
    }

    if (mozcOn) MozcLibraryBanner(module) { download { FeatureModules.mozc.requestInstall() } }

    SettingsGroup(
        stringResource(R.string.languages_mozc_group_title),
        info = stringResource(R.string.languages_mozc_group_info),
    ) {
        item {
            ChoiceSetting(
                R.string.languages_mozc_engine_title,
                subtitle = stringResource(R.string.languages_mozc_engine_subtitle),
                options = listOf(
                    JapaneseEngine.BUILT_IN to stringResource(R.string.languages_rime_engine_builtin),
                    JapaneseEngine.MOZC to stringResource(R.string.languages_mozc_engine_mozc),
                ),
                selected = if (mozcOn) JapaneseEngine.MOZC else JapaneseEngine.BUILT_IN,
                default = JapaneseEngine.BUILT_IN,
                info = stringResource(R.string.languages_mozc_engine_info),
            ) { engine ->
                val on = engine == JapaneseEngine.MOZC
                scope.launch { repository.setMozcJapanese(on) }
                if (on) {
                    if (module != ModuleState.Installed) download { FeatureModules.mozc.requestInstall() }
                    if (MozcData.file(filesDir) == null && dataStatus !is CjkDictDownloadManager.DownloadStatus.Downloading) downloadData()
                    if (zenzOn) downloadZenz()
                }
            }
        }

        item(visible = mozcOn && MozcData.extendedPack.available, waitsOnSetting = MozcData.extendedPack.available) {
            ChoiceSetting(
                R.string.languages_mozc_dictionary_title,
                subtitle = stringResource(R.string.languages_mozc_dictionary_subtitle),
                options = listOf(
                    MozcDictionary.STANDARD to stringResource(R.string.languages_mozc_dictionary_standard),
                    MozcDictionary.EXTENDED to stringResource(R.string.languages_mozc_dictionary_extended),
                ),
                selected = if (extended) MozcDictionary.EXTENDED else MozcDictionary.STANDARD,
                default = if (SettingsDefaults.cjk.mozcExtended) MozcDictionary.EXTENDED else MozcDictionary.STANDARD,
                info = stringResource(R.string.languages_mozc_dictionary_info),
            ) { picked ->
                val wantExtended = picked == MozcDictionary.EXTENDED
                scope.launch { repository.setMozcExtended(wantExtended) }
                val pack = if (wantExtended) MozcData.extendedPack else MozcData.pack
                if (!CjkDictStore.isDownloaded(filesDir, pack) && statusOf(pack) !is CjkDictDownloadManager.DownloadStatus.Downloading) {
                    downloadPack(pack)
                }
            }
        }

        item(visible = mozcOn) {
            ToggleSetting(
                R.string.languages_mozc_numbers_title,
                stringResource(R.string.languages_mozc_numbers_subtitle),
                settings.watch { it.cjk.mozcNumbers },
                info = stringResource(R.string.languages_mozc_numbers_info),
                default = SettingsDefaults.cjk.mozcNumbers,
            ) { on -> scope.launch { repository.setMozcNumbers(on) } }
        }

        item(visible = mozcOn && MozcData.zenzPack.available, waitsOnSetting = MozcData.zenzPack.available) {
            ToggleSetting(
                R.string.languages_mozc_zenz_title,
                stringResource(R.string.languages_mozc_zenz_subtitle),
                zenzOn,
                info = stringResource(R.string.languages_mozc_zenz_info),
                default = SettingsDefaults.cjk.mozcZenz,
            ) { on ->
                scope.launch { repository.setMozcZenz(on) }
                if (on) downloadZenz()
            }
        }

        item(
            visible = mozcOn && zenzOn && llama != ModuleState.Installed,
            waitsOnSetting = llama != ModuleState.Installed,
        ) {
            LlamaLibraryRow(llama) { download { FeatureModules.llama.requestInstall() } }
        }

        item(visible = mozcOn && zenzOn, key = MozcData.zenzPack.id) {
            EnginePackRow(MozcData.zenzPack, zenzStatus, onDeleted = {}) { downloadPack(MozcData.zenzPack) }
        }

        item(visible = mozcOn) {
            WmRow(
                title = stringResource(R.string.languages_mozc_status_title),
                icon = SettingsRowIcons[R.string.languages_mozc_status_title],
                subtitle = when (val s = status) {
                    MozcRuntime.Status.Off -> stringResource(R.string.languages_mozc_status_off)
                    MozcRuntime.Status.Locked -> stringResource(R.string.languages_mozc_status_locked)
                    MozcRuntime.Status.NeedsLibrary -> stringResource(R.string.languages_mozc_status_needs_library)
                    MozcRuntime.Status.NeedsData -> stringResource(R.string.languages_mozc_status_needs_data)
                    MozcRuntime.Status.Starting -> stringResource(R.string.languages_mozc_status_starting)
                    is MozcRuntime.Status.Ready -> stringResource(R.string.languages_mozc_status_ready, s.dataVersion)
                    is MozcRuntime.Status.Failed -> stringResource(R.string.languages_mozc_status_failed, s.detail)
                },
            )
        }

        item(visible = mozcOn, key = chosenPack.id) {
            EnginePackRow(chosenPack, dataStatus, onDeleted = { MozcRuntime.recheck(context) }) { downloadData() }
        }

        // The dictionary not picked, while a copy is still here: Mozc converts
        // with it until the picked one lands, and this is where it is deleted.
        val otherHere = statusOf(otherPack) == CjkDictDownloadManager.DownloadStatus.Downloaded
        item(visible = mozcOn && otherHere, key = otherPack.id, waitsOnSetting = otherHere) {
            EnginePackRow(otherPack, statusOf(otherPack), onDeleted = { MozcRuntime.recheck(context) }) { downloadPack(otherPack) }
        }

        // For a phone that cannot download (#1006): the same file, fetched
        // elsewhere and imported here. The library has its own row in its banner.
        val dataMissing = dataStatus != CjkDictDownloadManager.DownloadStatus.Downloaded
        item(visible = mozcOn && dataMissing, waitsOnSetting = dataMissing) {
            OfflineImportRow(
                subtitle = stringResource(R.string.offline_import_mozc_subtitle),
                links = remember(chosenPack) { listOf(OfflineLink(chosenPack.fileName, chosenPack.url)) },
                onImported = { scope.launch { CjkDictDownloadManager.refresh(filesDir) } },
            )
        }

        item(visible = mozcOn) {
            WmRow(
                title = stringResource(R.string.languages_mozc_clear_title),
                icon = SettingsRowIcons[R.string.languages_mozc_clear_title],
                subtitle = stringResource(if (cleared) R.string.languages_mozc_clear_done else R.string.languages_mozc_clear_subtitle),
                onClick = {
                    MozcRuntime.clearHistory(context)
                    cleared = true
                },
            )
        }
    }

    meteredFor?.let { start ->
        MeteredDownloadDialog(
            detail = null,
            onConfirm = {
                meteredFor = null
                start()
            },
            onDismiss = { meteredFor = null },
        )
    }
    if (blocked) MeteredBlockedDialog(onDismiss = { blocked = false })
}

/** llama.cpp's own download, while "Neural conversion" is on and the library is not here. */
@Composable
private fun LlamaLibraryRow(module: ModuleState, onDownload: () -> Unit) {
    val context = LocalContext.current
    when (module) {
        ModuleState.Installed -> Unit
        is ModuleState.Installing -> StateBanner(
            if (module.totalBytes > 0L) {
                stringResource(
                    R.string.languages_mozc_zenz_library_installing,
                    Formatter.formatShortFileSize(context, module.bytes),
                    Formatter.formatShortFileSize(context, module.totalBytes),
                )
            } else {
                stringResource(R.string.languages_mozc_zenz_library_installing_unsized)
            },
        )
        is ModuleState.Missing if module.consent != null -> NativeConsentBanner(module.consent.orEmpty(), "llama")
        is ModuleState.Missing -> StateBanner(
            stringResource(if (module.failed) R.string.languages_mozc_zenz_library_failed else R.string.languages_mozc_zenz_library_missing),
            action = stringResource(if (module.failed) CommonR.string.common_retry else CommonR.string.common_download),
            tone = if (module.failed) BannerTone.WARNING else BannerTone.INFO,
            onAction = onDownload,
        )
    }
}

/** The library's own download, while Mozc is picked and the library is not here. */
@Composable
private fun MozcLibraryBanner(module: ModuleState, onDownload: () -> Unit) {
    val context = LocalContext.current
    when (module) {
        ModuleState.Installed -> Unit
        is ModuleState.Installing -> StateBanner(
            if (module.totalBytes > 0L) {
                stringResource(
                    R.string.languages_mozc_library_installing,
                    Formatter.formatShortFileSize(context, module.bytes),
                    Formatter.formatShortFileSize(context, module.totalBytes),
                )
            } else {
                stringResource(R.string.languages_mozc_library_installing_unsized)
            },
        )
        // F-Droid, before the user has opted in to library downloads.
        is ModuleState.Missing if module.consent != null -> NativeConsentBanner(module.consent.orEmpty(), "mozc")
        is ModuleState.Missing -> {
            val size = (FeatureModules.mozc as? DownloadedModuleGate)?.missingBytes ?: 0L
            StateBanner(
                when {
                    module.failed -> stringResource(R.string.languages_mozc_library_failed)
                    size > 0L -> stringResource(R.string.languages_mozc_library_missing, Formatter.formatShortFileSize(context, size))
                    else -> stringResource(R.string.languages_mozc_library_missing_unsized)
                },
                action = stringResource(if (module.failed) CommonR.string.common_retry else CommonR.string.common_download),
                tone = if (module.failed) BannerTone.WARNING else BannerTone.INFO,
                onAction = onDownload,
            )
        }
    }
}
