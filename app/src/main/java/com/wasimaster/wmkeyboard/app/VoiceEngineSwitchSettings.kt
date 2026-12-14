package com.wasimaster.wmkeyboard.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.core.settings.SettingsDefaults
import com.wasimaster.wmkeyboard.core.settings.SettingsRepository
import com.wasimaster.wmkeyboard.core.settings.geminiVoice
import com.wasimaster.wmkeyboard.core.settings.isWhisperEnabled
import com.wasimaster.wmkeyboard.core.settings.serverFor
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.core.voice.VoiceChoices
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The engines that can take at least one of the user's dictation languages
 * now, in the order engines are listed everywhere. Off the main thread, since
 * it walks the model folders; only the phone's recognizer until it is back.
 */
@Composable
private fun rememberReadyVoiceEngines(settings: LiveSettings): List<String> {
    val filesDir = LocalContext.current.filesDir
    val languages = settings.watch { voiceLanguages(it.enabledLanguages).map { language -> language.id } }
    val servers = settings.watch { s ->
        voiceLanguages(s.enabledLanguages).map { it.id }.filter { s.whisper.serverFor(it).url.isNotBlank() }
    }
    val gemini = settings.watch { it.geminiVoice() != null }
    val engines by produceState(listOf(VoiceChoices.SYSTEM), languages, servers, gemini) {
        value = withContext(Dispatchers.IO) {
            val ready = languages.flatMap { id ->
                VoiceChoices.choices(
                    filesDir, id,
                    whisperEnabled = isWhisperEnabled(),
                    serverConfigured = id in servers,
                    geminiConfigured = gemini,
                )
            }.mapTo(HashSet()) { it.engine }
            VoiceChoices.ENGINE_ORDER.filter { it in ready }
        }
    }
    return engines
}

/**
 * The cases in which dictation runs in another engine than the one picked
 * (#1812): the microphone pressed and held, no connection, and incognito. No
 * connection is the Data saver screen's switch, shared with the AI tool and
 * Translate, so only the engine it brings in is picked here.
 */
@Composable
internal fun VoiceEngineSwitchGroup(repository: SettingsRepository, settings: LiveSettings) {
    val scope = rememberCoroutineScope()
    val ready = rememberReadyVoiceEngines(settings)
    val holdEngine = settings.watch { it.voiceBar.holdEngine }
    val offlineEngine = settings.watch { it.voiceBar.offlineEngine }
    // A pick whose model was deleted since stays on the list, or the row
    // would show nothing picked.
    val holdEngines = ready + listOf(holdEngine).filter { it.isNotEmpty() && it !in ready }
    val onDevice = ready.filter { it in VoiceChoices.ON_DEVICE }
        .let { engines -> engines + listOf(offlineEngine).filter { it.isNotEmpty() && it !in engines } }
    val standsIn = settings.watch { it.dataSaver.offlineFallback || it.voiceBar.incognitoOnDevice }
    SettingsGroup(stringResource(R.string.voice_engine_switch_group)) {
        item(level = SettingLevel.STANDARD) {
            // map, not a transform argument: only an inline lambda may call
            // the composable title.
            val options = listOf("" to stringResource(R.string.voice_hold_engine_same)) +
                holdEngines.map { it to voiceEngineTitle(it) }
            ChoiceSetting(
                R.string.voice_hold_engine_title,
                subtitle = stringResource(R.string.voice_hold_engine_subtitle),
                info = stringResource(R.string.voice_hold_engine_info),
                options = options,
                selected = holdEngine,
                default = SettingsDefaults.voiceBar.holdEngine,
            ) { scope.launch { repository.setVoiceHoldEngine(it) } }
        }
        item(visible = onDevice.isNotEmpty(), level = SettingLevel.STANDARD, waitsOnSetting = false) {
            val options = listOf("" to stringResource(R.string.voice_offline_engine_auto)) +
                onDevice.map { it to voiceEngineTitle(it) }
            ChoiceSetting(
                R.string.voice_offline_engine_title,
                subtitle = stringResource(
                    if (standsIn) R.string.voice_offline_engine_subtitle else R.string.voice_offline_engine_unused_subtitle,
                ),
                info = stringResource(R.string.voice_offline_engine_info),
                options = options,
                selected = offlineEngine,
                default = SettingsDefaults.voiceBar.offlineEngine,
            ) { scope.launch { repository.setVoiceOfflineEngine(it) } }
        }
        item(level = SettingLevel.STANDARD) {
            ToggleSetting(
                R.string.voice_incognito_device_title,
                stringResource(R.string.voice_incognito_device_subtitle),
                settings.watch { it.voiceBar.incognitoOnDevice },
                info = stringResource(R.string.voice_incognito_device_info),
                default = SettingsDefaults.voiceBar.incognitoOnDevice,
            ) { scope.launch { repository.setVoiceIncognitoOnDevice(it) } }
        }
    }
}
