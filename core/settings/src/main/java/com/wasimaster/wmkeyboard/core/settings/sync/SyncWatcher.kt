package com.wasimaster.wmkeyboard.core.settings.sync

import android.content.Context
import com.wasimaster.wmkeyboard.core.settings.AutoBackupSettings
import com.wasimaster.wmkeyboard.core.settings.BackupDestination
import com.wasimaster.wmkeyboard.core.settings.SettingsRepository
import com.wasimaster.wmkeyboard.core.settings.SyncMode
import com.wasimaster.wmkeyboard.core.settings.SyncSettings
import com.wasimaster.wmkeyboard.core.settings.sink.ProfileCode
import com.wasimaster.wmkeyboard.core.settings.sink.ProfileLink
import com.wasimaster.wmkeyboard.core.settings.targets
import com.wasimaster.wmkeyboard.core.settings.keepLocalGroups
import com.wasimaster.wmkeyboard.core.directboot.DirectBoot
import com.wasimaster.wmkeyboard.core.settings.sink.BackupLog
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * The process-wide half of "soon after a change": keeps the jobs in line with
 * the settings, pushes a minute after a synced setting changes, and pulls
 * when the process starts if the last pass, or the last try at one, is old.
 *
 * Started once from the application, so it covers the keyboard and the
 * settings app alike: they share one process. What it watches is the settings
 * store only. Stores kept in files (the dictionary, snippets) are caught by
 * the hourly pull and by the pull at start.
 */
object SyncWatcher {

    /** A process start this long after the last pass pulls straight away. */
    private const val STALE_MS = 5L * 60L * 1000L

    /**
     * A handler, because this starts in `Application.onCreate`, and that runs
     * before the first unlock too: the keyboard is direct-boot aware. Anything
     * that throws in here must cost a log line, never the keyboard's process.
     */
    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.Default +
            CoroutineExceptionHandler { _, failure -> BackupLog.w("sync watcher", failure) },
    )

    @Volatile
    private var started = false

    @OptIn(ExperimentalCoroutinesApi::class)
    fun start(context: Context, repository: SettingsRepository) {
        if (started) return
        started = true
        val app = context.applicationContext
        scope.launch {
            repository.sharedSettings
                .map { it.autoBackup }
                .distinctUntilChanged { a, b -> a.sync == b.sync && a.locations == b.locations }
                .collect { SyncScheduler.sync(app, it) }
        }
        scope.launch {
            // The background look for devices over KDE Connect (#308), while
            // it is switched on and one of them is ticked under Sync through.
            combine(repository.sharedSettings, repository.phoneSyncBackground) { s, on ->
                NearbySyncScheduler.wanted(s.autoBackup, on)
            }
                .distinctUntilChanged()
                .collect { on -> NearbySyncScheduler.sync(app, on) }
        }
        scope.launch {
            // The fingerprint reads the credential-protected store, which is not
            // there before the first unlock. The settings flow re-emits when the
            // repository moves to the real store, which is when this starts.
            // Only while a change is pushed soon after it: in any other mode
            // [SyncScheduler.requestSoon] does nothing, and the fingerprint is a
            // walk over the whole store for every write. Switching sync on asks
            // for its own first pass, so nothing changed meanwhile is missed.
            repository.sharedSettings
                .map { it.autoBackup.sync.watched(DirectBoot.isUserUnlocked(app)) }
                .distinctUntilChanged()
                .flatMapLatest { watched ->
                    if (watched == null) {
                        emptyFlow()
                    } else {
                        repository.syncFingerprint(watched.includeSecrets, watched.keepLocal).drop(1)
                    }
                }
                .catch { BackupLog.w("sync fingerprint", it) }
                .collect { SyncScheduler.requestSoon(app, repository.settings.first().autoBackup) }
        }
        scope.launch {
            val auto = repository.sharedSettings.first().autoBackup
            // The last attempt counts too: a pass that keeps failing, or that
            // took the process down, would otherwise run again at every start
            // and take it down again each time (#1508). The hourly pull is
            // still there to retry it.
            val last = maxOf(auto.sync.lastRunAtMs, auto.sync.lastAttemptAtMs)
            if (System.currentTimeMillis() - last > STALE_MS) {
                SyncScheduler.requestSoon(app, auto, delayMs = 0L)
            }
        }
        scope.launch {
            // The link to the copy in another profile (#1017), while sync goes
            // through one. After the unlock only: its mailbox is in
            // credential-protected storage, as the settings it carries are.
            repository.sharedSettings
                .map { if (DirectBoot.isUserUnlocked(app)) it.autoBackup.profileCode() else null }
                .distinctUntilChanged()
                .collect { code -> ProfileLink.update(app, code) { SyncRunner.run(app, repository) } }
        }
    }

    /** What the fingerprint is taken over. */
    internal data class Watched(val includeSecrets: Boolean, val keepLocal: Set<SyncKeys.LocalGroup>)

    /** Null while a change would push nothing: locked, sync off, or in a mode that waits for its schedule. */
    internal fun SyncSettings.watched(unlocked: Boolean): Watched? =
        if (unlocked && enabled && mode == SyncMode.SOON) Watched(includeSecrets, keepLocalGroups) else null

    /** The code of the Other profile location sync goes through, or null when it goes through none. */
    private fun AutoBackupSettings.profileCode(): String? =
        if (!sync.enabled) {
            null
        } else {
            sync.targets(locations).firstOrNull { it.type == BackupDestination.PROFILE }
                ?.let { ProfileCode.normalize(it.profileCode) }
        }
}
