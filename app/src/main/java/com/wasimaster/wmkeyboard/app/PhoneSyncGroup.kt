package com.wasimaster.wmkeyboard.app

import android.content.Context
import android.text.format.DateUtils
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Checkbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Add
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Schedule
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Smartphone
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Tablet
import com.wasimaster.wmkeyboard.core.kdeconnect.KdeDevice
import com.wasimaster.wmkeyboard.core.kdeconnect.KdeDeviceType
import com.wasimaster.wmkeyboard.core.netlog.OfflineBuild
import com.wasimaster.wmkeyboard.core.settings.BackupDestination
import com.wasimaster.wmkeyboard.core.settings.BackupLocation
import com.wasimaster.wmkeyboard.core.settings.SettingsRepository
import com.wasimaster.wmkeyboard.core.settings.sink.NearbyPeer
import com.wasimaster.wmkeyboard.core.settings.sink.NearbySyncQueue
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.core.util.safeString
import com.wasimaster.wmkeyboard.ime.kdeconnect.KdeConnectHub
import kotlinx.coroutines.launch

/**
 * "Phones over KDE Connect" on the Sync devices screen (#308): the phones and
 * tablets paired over KDE Connect, each with a tick for syncing with it and
 * how things stand with it, a way to pair one, and the background look for
 * them.
 *
 * A ticked phone is a Nearby device location like a paired computer's, so the
 * sync pass, the merge and the mailbox are the ones every location uses; the
 * only thing new is the queue ([NearbySyncQueue]) that says what waits for
 * it. Listing the phones reads the paired devices as stored, and brings no
 * link up.
 */
@Composable
internal fun PhonesOverKdeConnectGroup(repository: SettingsRepository, settings: LiveSettings) {
    // A build with no network has no KDE Connect.
    if (OfflineBuild.isThisBuild) return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val navigate = LocalSettingsNavigate.current
    val kdeOn = settings.watch { it.kdeConnect.enabled }
    val hub by KdeConnectHub.state.collectAsState()
    // The running engine's list changes as devices pair and unpair; while it
    // is down the stored list is the answer, and does not change under us.
    val pairedIds = hub.paired.map { it.id }
    val phones = remember(pairedIds, kdeOn) {
        KdeConnectHub.attach(context)
        KdeConnectHub.pairedDevices().filter { it.type == KdeDeviceType.PHONE || it.type == KdeDeviceType.TABLET }
    }
    val inReach = hub.connected.mapTo(HashSet()) { it.id }
    val queue = remember { NearbySyncQueue.of(context) }
    val peers by queue.peers.collectAsState()
    val locations = settings.watch { it.autoBackup.locations }
    val syncIds = settings.watch { it.autoBackup.sync.locationIds }
    val background by repository.phoneSyncBackground.collectAsState(initial = false)

    fun pick(phone: KdeDevice, location: BackupLocation?, on: Boolean) {
        scope.launch {
            if (on) {
                // The same location pairing a computer makes, ticked, with
                // sync turned on: what ticking it here is asking for.
                val id = location?.id ?: BackupLocation(
                    id = BackupLocation.newId(),
                    type = BackupDestination.NEARBY,
                    name = phone.name,
                    backup = false,
                    nearbyDeviceId = phone.id,
                ).also { repository.upsertBackupLocation(it) }.id
                repository.setSyncLocation(id, true)
                repository.setSyncEnabled(true)
            } else if (location != null) {
                repository.setSyncLocation(location.id, false)
            }
        }
    }

    SettingsGroup(
        stringResource(R.string.phone_sync_title),
        info = stringResource(R.string.phone_sync_info),
        level = SettingLevel.STANDARD,
    ) {
        item(visible = !kdeOn, waitsOnSetting = false) {
            WmRow(title = stringResource(R.string.phone_sync_kde_off))
        }
        for (phone in phones) {
            item(key = phone.id) {
                val location = locations.firstOrNull { it.type == BackupDestination.NEARBY && it.nearbyDeviceId == phone.id }
                val ticked = location != null && location.id in syncIds
                WmRow(
                    title = phone.name,
                    subtitle = phoneSyncStatus(context, peers[phone.id], ticked, phone.id in inReach),
                    leading = {
                        WmIconTile(
                            icon = if (phone.type == KdeDeviceType.TABLET) Icons.Outlined.Tablet else Icons.Outlined.Smartphone,
                            accent = BackupDestination.NEARBY.accent,
                        )
                    },
                    trailing = { Checkbox(checked = ticked, onCheckedChange = { on -> pick(phone, location, on) }) },
                    onClick = { pick(phone, location, !ticked) },
                )
            }
        }
        item {
            WmRow(
                title = stringResource(R.string.phone_sync_pair_title),
                subtitle = stringResource(R.string.phone_sync_subtitle),
                icon = Icons.Outlined.Add,
                onClick = { navigate(KdeConnectHub.DEVICES_ROUTE) },
            )
        }
        item(visible = phones.isNotEmpty(), waitsOnSetting = false) {
            ToggleSetting(
                R.string.phone_sync_background_title,
                stringResource(R.string.phone_sync_background_subtitle),
                background,
                info = stringResource(R.string.phone_sync_background_info),
                icon = Icons.Outlined.Schedule,
                default = false,
            ) { on -> scope.launch { repository.setPhoneSyncBackground(on) } }
        }
    }
}

/** How things stand with one phone, from its queue record. */
private fun phoneSyncStatus(context: Context, peer: NearbyPeer?, ticked: Boolean, inReach: Boolean): String {
    fun ago(ms: Long) = DateUtils.getRelativeTimeSpanString(ms).toString()
    return when {
        !ticked -> context.getString(R.string.phone_sync_status_off)
        peer == null || (peer.pendingHash.isEmpty() && peer.lastExchangeMs == 0L) ->
            context.getString(R.string.phone_sync_status_new)
        peer.sentUnconfirmed -> context.safeString(R.string.phone_sync_status_sent, ago(peer.sentAtMs))
        peer.waiting -> context.safeString(R.string.phone_sync_status_waiting, ago(peer.queuedAtMs))
        inReach -> context.getString(R.string.phone_sync_status_reachable)
        else -> context.safeString(R.string.phone_sync_status_done, ago(peer.lastExchangeMs.takeIf { it > 0L } ?: peer.queuedAtMs))
    }
}
