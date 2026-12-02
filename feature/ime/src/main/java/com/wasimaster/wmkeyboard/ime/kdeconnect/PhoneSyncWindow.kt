package com.wasimaster.wmkeyboard.ime.kdeconnect

import android.content.Context
import com.wasimaster.wmkeyboard.core.directboot.DirectBoot
import com.wasimaster.wmkeyboard.core.settings.BackupDestination
import com.wasimaster.wmkeyboard.core.settings.SettingsRepository
import com.wasimaster.wmkeyboard.core.settings.paused
import com.wasimaster.wmkeyboard.core.settings.sink.NearbySyncQueue
import com.wasimaster.wmkeyboard.core.settings.sync.NearbySyncScheduler
import com.wasimaster.wmkeyboard.core.settings.targets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * One background look for the devices this phone syncs with over KDE Connect
 * (#308), run from [NearbySyncScheduler]'s job while "Look for them in the
 * background" is on.
 *
 * The link comes up under [KdeConnectHub.Reason.SYNC], announces itself, and
 * listens for [WINDOW_MS]. A device that is listening too, because its
 * keyboard is open or its own window is running, links up; the hub then does
 * what it always does when a device with WM Keyboard comes within reach: each
 * side sends its file and asks for the other's, and a sync pass merges them.
 * The window stays open until every device met has kept our file and sent its
 * own, or [EXCHANGE_MS] has passed, then lets the link go.
 *
 * Nothing crosses when the other device is not listening at that moment.
 * Whatever waits for it stays queued ([NearbySyncQueue]) for the next time.
 */
object PhoneSyncWindow {

    /** How long the link waits for a device to turn up. */
    const val WINDOW_MS = 45_000L

    /** Once one has, how long the files have to cross both ways. */
    const val EXCHANGE_MS = 20_000L

    /** After they have, for the pass that merges them to write and send this phone's answer. */
    private const val PASS_GRACE_MS = 5_000L

    /** True when a device was met. */
    suspend fun run(context: Context): Boolean {
        val app = context.applicationContext
        // The paired devices, the mailboxes and the settings are all in
        // credential-protected storage.
        if (!DirectBoot.isUserUnlocked(app)) return false
        val repository = SettingsRepository(app)
        val settings = repository.settings.first()
        val auto = settings.autoBackup
        if (!NearbySyncScheduler.wanted(auto, repository.phoneSyncBackground.first())) return false
        if (auto.sync.paused() || !settings.kdeConnect.enabled) return false
        val devices = auto.sync.targets(auto.locations)
            .filter { it.type == BackupDestination.NEARBY && it.nearbyDeviceId.isNotEmpty() }
            .mapTo(HashSet()) { it.nearbyDeviceId }
        if (devices.isEmpty()) return false

        val startedAt = System.currentTimeMillis()
        withContext(Dispatchers.Main) {
            KdeConnectHub.attach(app)
            // A process started for this job has not been given the settings
            // by the keyboard: a switched-off tool must stay off.
            KdeConnectHub.applySettings(settings.kdeConnect)
            KdeConnectHub.hold(KdeConnectHub.Reason.SYNC)
        }
        try {
            val met = withTimeoutOrNull(WINDOW_MS) {
                KdeConnectHub.state.first { state -> state.connected.any { it.id in devices } }
            }?.connected.orEmpty().map { it.id }.filter { it in devices }
            if (met.isEmpty()) return false
            val queue = NearbySyncQueue.of(app)
            withTimeoutOrNull(EXCHANGE_MS) {
                queue.peers.first { peers ->
                    met.all { id -> peers[id]?.let { !it.waiting && it.receivedAtMs >= startedAt } == true }
                }
            }
            delay(PASS_GRACE_MS)
            return true
        } finally {
            withContext(NonCancellable + Dispatchers.Main) { KdeConnectHub.release(KdeConnectHub.Reason.SYNC) }
        }
    }
}
