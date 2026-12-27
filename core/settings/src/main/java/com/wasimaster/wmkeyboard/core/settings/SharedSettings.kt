package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.Preferences
import com.wasimaster.wmkeyboard.core.debug.DebugLog
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.shareIn

/** One read of a settings store, and whether it was the real one or the lock screen's copy. */
internal class StoredSnapshot(val preferences: Preferences, val unlocked: Boolean)

/** [StoredSnapshot], mapped. */
class LiveSettings internal constructor(val settings: KeyboardSettings, val unlocked: Boolean)

/**
 * The one mapping of the settings that everything living as long as the
 * process reads ([SettingsRepository.sharedSettings]). Each collector of the
 * cold flow maps for itself, and with a dozen watchers beside the keyboard
 * that was thirteen full mappings for every write and every process start.
 */
internal object SharedSettings {

    private var scope: CoroutineScope? = null
    private var shared: SharedFlow<LiveSettings>? = null

    /** The shared flow, made from [live] by whoever asks first. */
    @Synchronized
    fun flow(live: () -> Flow<LiveSettings>): SharedFlow<LiveSettings> = shared ?: run {
        val scope = CoroutineScope(
            SupervisorJob() + Dispatchers.Default + CoroutineExceptionHandler { _, failure -> log(failure) },
        )
        live().sharedIn(scope, ::log).also {
            this.scope = scope
            shared = it
        }
    }

    /** Stops the flow, so the next test starts from the store as it finds it. */
    @Synchronized
    fun reset() {
        scope?.cancel()
        scope = null
        shared = null
    }

    private fun log(failure: Throwable) = DebugLog.e("settings", "shared settings failed", failure)
}

private const val RETRY_FIRST_MS = 1_000L
private const val RETRY_LONGEST_MS = 60_000L

/**
 * This flow collected once in [scope], its newest value handed to every
 * collector.
 *
 * Not a StateFlow: that drops a value equal to the one before it, and both the
 * unlock and the arrival of the Keyman layouts have to reach the collectors
 * when the settings themselves are unchanged. Conflated, so a collector busy
 * with the package manager holds none of the others up. A failure would end
 * the flow for all of them at once, so it is reported and the flow collected
 * again after a wait.
 */
internal fun <T> Flow<T>.sharedIn(
    scope: CoroutineScope,
    onFailure: (Throwable) -> Unit,
    retryFirstMs: Long = RETRY_FIRST_MS,
): SharedFlow<T> =
    retryWhen { failure, attempt ->
        onFailure(failure)
        delay((retryFirstMs * (attempt + 1)).coerceAtMost(RETRY_LONGEST_MS))
        true
    }
        .conflate()
        .shareIn(scope, SharingStarted.Lazily, replay = 1)
