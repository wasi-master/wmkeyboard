package com.wasimaster.wmkeyboard.docshots

import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import com.wasimaster.wmkeyboard.core.clipboard.ClipboardStore
import com.wasimaster.wmkeyboard.core.kdeconnect.KdeDeviceType
import com.wasimaster.wmkeyboard.core.kdeconnect.KdeIdentityStore
import com.wasimaster.wmkeyboard.core.kdeconnect.KdeTrustStore
import com.wasimaster.wmkeyboard.core.kdeconnect.KdeTrustedDevice
import com.wasimaster.wmkeyboard.core.netlog.NetLog
import com.wasimaster.wmkeyboard.core.netlog.NetSource
import com.wasimaster.wmkeyboard.core.settings.BackupDestination
import com.wasimaster.wmkeyboard.core.settings.BackupLocation
import com.wasimaster.wmkeyboard.core.settings.ConfigBackup
import com.wasimaster.wmkeyboard.core.settings.DataSaverTrigger
import com.wasimaster.wmkeyboard.core.settings.MeteredPolicy
import com.wasimaster.wmkeyboard.core.settings.NasConfig
import com.wasimaster.wmkeyboard.core.settings.SettingsDepth
import com.wasimaster.wmkeyboard.core.settings.ToolbarTool
import com.wasimaster.wmkeyboard.core.settings.toolKeysOf
import com.wasimaster.wmkeyboard.ime.PanelMode
import com.wasimaster.wmkeyboard.ime.kdeconnect.KdeConnectHub
import com.wasimaster.wmkeyboard.ime.remote.RemoteDevice
import com.wasimaster.wmkeyboard.ime.remote.RemoteKind
import com.wasimaster.wmkeyboard.ime.remote.RemoteStore
import java.io.File
import kotlin.math.abs
import org.json.JSONArray
import org.json.JSONObject
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowNetworkCapabilities

// ---------------------------------------------------------------- Shared by this area's files

/** A place to back up to and sync through, set up and never really reached. */
internal val restServer = BackupLocation(
    id = "a1b2c3d4",
    type = BackupDestination.WEBDAV,
    name = "Home server",
    webDavUrl = "https://cloud.example.com/dav",
)

/** Every row shown, with [restServer] among the locations. */
internal suspend fun Seed.restPlace() {
    repo.setSettingsDepth(SettingsDepth.EVERYTHING)
    repo.upsertBackupLocation(restServer)
}

/** [route] seeded with [off] beside [route] seeded with [on]. */
internal fun restPair(
    key: String,
    route: String,
    off: suspend Seed.() -> Unit,
    on: suspend Seed.() -> Unit,
    labels: Pair<String, String> = "common_off" to "common_on",
    crop: HelpCrop = HelpCrop.DIFF,
    setting: String? = null,
    offSteps: Steps.() -> Unit = {},
    onSteps: Steps.() -> Unit = offSteps,
) = HelpScreen(
    key, HelpShot.COMPARE,
    listOf(
        HelpScreenFrame(labels.first, route, seed = off, steps = offSteps, setting = setting),
        HelpScreenFrame(labels.second, route, seed = on, steps = onSteps, setting = setting),
    ),
    crop,
)

// ---------------------------------------------------------------- On the keyboard

private val restGifs = docs("emoji/gif-panel-trending")

/** The phone on Wi-Fi, or on mobile data that is paid for by the megabyte. */
private fun Seed.restNetwork(metered: Boolean) {
    val manager = context.getSystemService(ConnectivityManager::class.java) ?: return
    val network = manager.activeNetwork ?: return
    val capabilities = ShadowNetworkCapabilities.newInstance()
    val shadow = shadowOf(capabilities)
    shadow.addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    shadow.addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_ROAMING)
    if (!metered) shadow.addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    shadowOf(manager).setNetworkCapabilities(network, capabilities)
}

private fun restMeteredGifs(metered: Boolean) = restGifs.seededWith {
    restNetwork(metered)
    repo.setDataSaverTrigger(DataSaverTrigger.METERED)
    repo.setDataSaverMediaSearch(MeteredPolicy.ASK)
}

private fun restSavingGifs(policy: MeteredPolicy) = restGifs.seededWith {
    repo.setDataSaverManual(true)
    repo.setDataSaverMediaSearch(policy)
}

/** A request still under way, for the dot to stand for. */
private suspend fun Seed.restRequestUnderWay(dot: Boolean) {
    NetLog.attach(context)
    NetLog.clear()
    NetLog.enabled = true
    repo.setNetworkLogKeep(true)
    repo.setNetworkLogOnKeyboard(dot)
    restRequest()
}

private fun restRequest() = NetLog.callTo(NetSource.GIF, "GET", "https", "api.example.com", route = "/v1/search")

private fun Seed.restRemotes() {
    // The store outlives a test, so the ones an earlier frame added go first.
    RemoteStore.load(context)
    for (device in RemoteStore.flow.value.devices) RemoteStore.remove(context, device.id)
    RemoteStore.add(
        context,
        RemoteDevice(id = RemoteStore.newId(), kind = RemoteKind.ROKU.id, name = "Bedroom TV", host = "192.0.2.11"),
    )
    RemoteStore.add(
        context,
        RemoteDevice(id = RemoteStore.newId(), kind = RemoteKind.ROKU.id, name = "Living room TV", host = "192.0.2.10"),
    )
}

/** This phone's clips, and three more waiting on the shared board. */
private suspend fun Seed.restBoard(on: Boolean) {
    val history = File(context.filesDir, "clipboard/history.json")
    history.delete()
    history.parentFile?.mkdirs()
    val now = System.currentTimeMillis()
    val store = ClipboardStore(history)
    store.add("Meeting moved to 3pm, same room", now = now - 120_000)
    store.add("Pick up milk and eggs on the way home", now = now - 60_000)
    store.save()
    val entries = listOf("Order number 48213", "https://example.com/recipes", "Gate code is on the fridge").mapIndexed { i, text ->
        JSONObject()
            .put("id", "00000000000000a$i")
            .put("text", text)
            .put("from", "Tablet")
            .put("createdAtMs", now - i * 60_000L)
            .put("stampMs", now - i * 60_000L)
            .put("stampBy", "tablet")
    }
    // The copy is known by its place: the location's id and its address hashed (ClipBoardSync.boardKey).
    val key = restServer.id + ":" + restServer.webDavUrl.trimEnd('/').hashCode().toUInt().toString(16)
    File(context.filesDir, "clipboard/board.json").writeText(
        JSONObject().put("board", key).put("entries", JSONArray(entries)).put("syncedAtMs", now).toString(),
    )
    repo.upsertBackupLocation(restServer)
    repo.setClipboardBoardLocation(if (on) restServer.id else "")
}

private suspend fun Seed.restOtherTheme() {
    repo.setKeyboardThemeId("builtin_ocean")
}

private suspend fun Seed.restOtherToolbar() {
    repo.setToolbarTools(
        toolKeysOf(ToolbarTool.CALCULATOR, ToolbarTool.TRANSLATE, ToolbarTool.GIF, ToolbarTool.WEATHER, ToolbarTool.NOTES),
    )
}

private suspend fun Seed.restOwnToolbar() {
    repo.setToolbarTools(
        toolKeysOf(ToolbarTool.CLIPBOARD, ToolbarTool.EMOJI, ToolbarTool.VOICE, ToolbarTool.TEXT_EDIT, ToolbarTool.UNDO),
    )
}

private suspend fun Seed.restOtherLayout() = layout("builtin_dvorak")

private val REST_KEYBOARD: List<HelpShot> = listOf(
    gallery(
        "datasaver_ondemand_group",
        "core_settings_metered_policy_allow_label" to restSavingGifs(MeteredPolicy.ALLOW),
        "core_settings_metered_policy_ask_label" to restSavingGifs(MeteredPolicy.ASK),
        "core_settings_metered_policy_block_label" to restSavingGifs(MeteredPolicy.BLOCK),
    ),
    toggle(
        "datasaver_manual_title",
        docs("tools/web-search-results").seededWith { repo.setDataSaverWebSearch(MeteredPolicy.ASK) },
        crop = HelpCrop.KEYBOARD,
    ) { setDataSaverManual(it) },
    HelpShot(
        "datasaver_trigger_title", HelpShot.COMPARE,
        listOf(
            HelpFrameSpec("=On Wi-Fi", restMeteredGifs(metered = false)),
            HelpFrameSpec("=On mobile data", restMeteredGifs(metered = true)),
        ),
        HelpCrop.KEYBOARD,
    ),
    HelpShot(
        "netlog_keyboard_dot_title", HelpShot.COMPARE,
        listOf(
            HelpFrameSpec("common_off", KbShot("", seed = { restRequestUnderWay(dot = false) })),
            // Holding the dot names who the keyboard is talking to: the newest
            // request, so one starts here, after any of the keyboard's own.
            HelpFrameSpec(
                "common_on",
                KbShot("", seed = { restRequestUnderWay(dot = true) }, steps = {
                    settle()
                    restRequest()
                    hold(300)
                    holdDescription("api.example.com")
                }),
            ),
        ),
        HelpCrop.KEYBOARD,
    ),
    still(
        "tooldetail_remote_devices_group",
        typed { panel(PanelMode.REMOTE); pause(800); settle() }.seededWith { restRemotes() },
    ),
    compare(
        "clipboard_board_title",
        typed { panel(PanelMode.CLIPBOARD); pause(800); settle() },
        off = { restBoard(on = false) },
        on = { restBoard(on = true) },
        crop = HelpCrop.KEYBOARD,
    ),
    // Off, the other device's choice has come over; on, this one keeps its own.
    compare(
        "backup_sync_keep_theme_title",
        off = { restOtherTheme() },
        on = {},
        crop = HelpCrop.KEYBOARD,
    ),
    compare(
        "backup_sync_keep_toolbar_title",
        off = { restOtherToolbar() },
        on = { restOwnToolbar() },
        crop = HelpCrop.KEYBOARD,
    ),
    compare(
        "backup_sync_keep_layouts_title",
        off = { restOtherLayout() },
        on = {},
        crop = HelpCrop.KEYBOARD,
    ),
    compare(
        "backup_sync_keep_local_title",
        off = { restOtherTheme(); restOtherToolbar(); restOtherLayout() },
        on = { restOwnToolbar() },
        crop = HelpCrop.KEYBOARD,
        labels = "=Other device" to "=This device",
    ),
)

/** Help pictures for backup, statistics, notifications and the settings app: on the keyboard. */
internal val HELP_REST: List<HelpShot> = REST_KEYBOARD

// ---------------------------------------------------------------- Backup and sync, in the settings app

/** The sections the warning about an unprotected backup is for, among others. */
private suspend fun Seed.restAutoBackup() {
    restPlace()
    repo.setAutoBackupEnabled(true)
    repo.setAutoBackupSections(
        setOf(
            ConfigBackup.Section.SETTINGS,
            ConfigBackup.Section.THEMES,
            ConfigBackup.Section.DICTIONARY,
            ConfigBackup.Section.CLIPBOARD,
        ),
    )
}

private suspend fun Seed.restProtected(on: Boolean) {
    repo.setAutoBackupEncrypt(on)
    repo.setAutoBackupPassphrase(if (on) "correct horse battery" else "")
}

private suspend fun Seed.restSync() {
    restPlace()
    repo.setSyncLocation(restServer.id, true)
    repo.setSyncEnabled(true)
}

private suspend fun Seed.restNas(ownCertificate: Boolean) {
    repo.setSettingsDepth(SettingsDepth.EVERYTHING)
    repo.upsertBackupLocation(
        BackupLocation(
            id = "b2c3d4e5",
            type = BackupDestination.SYNOLOGY,
            name = "Home NAS",
            nas = NasConfig(
                server = "nas.example.com",
                user = "backup",
                password = "example",
                ownCertificate = ownCertificate,
            ),
        ),
    )
}

/** Two phones paired over KDE Connect, the first of them ticked to sync with. */
private suspend fun Seed.restPairedPhones() {
    restPlace()
    repo.setKdeEnabled(true)
    val store = KdeTrustStore(File(context.filesDir, KdeConnectHub.DIR))
    store.clear()
    val ids = listOf("Pixel tablet" to KdeDeviceType.TABLET, "Old phone" to KdeDeviceType.PHONE).map { (name, type) ->
        val identity = KdeIdentityStore(null).loadOrCreate().identity
        store.put(
            KdeTrustedDevice(
                id = identity.deviceId,
                name = name,
                type = type.wire,
                certificate = KdeTrustStore.encode(identity.certificate),
            ),
        )
        identity.deviceId
    }
    // The hub outlives a test: without this it still holds an earlier frame's list.
    val hub = KdeConnectHub::class.java
    for (field in listOf("app", "engine")) hub.getDeclaredField(field).apply { isAccessible = true }.set(null, null)
    hub.getDeclaredField("foundNothingPaired").apply { isAccessible = true }.setBoolean(null, false)
    repo.upsertBackupLocation(
        BackupLocation(
            id = "c3d4e5f6",
            type = BackupDestination.NEARBY,
            name = "Pixel tablet",
            backup = false,
            nearbyDeviceId = ids.first(),
        ),
    )
    repo.setSyncLocation("c3d4e5f6", true)
    repo.setSyncEnabled(true)
}

private suspend fun Seed.restSyncPlaces(withPaired: Boolean) {
    restSync()
    repo.setSyncWithPairedDevices(withPaired)
    if (!withPaired) return
    repo.upsertBackupLocation(
        BackupLocation(
            id = "d4e5f6a7",
            type = BackupDestination.NEARBY,
            name = "Desk PC",
            backup = false,
            nearbyDeviceId = "0123456789abcdef0123456789abcdef",
        ),
    )
    repo.setSyncLocation("d4e5f6a7", true)
}

/** Presses the switch on the row named [title]: the row itself takes no press. */
private fun Steps.restSwitch(title: String) {
    scrollTo(title)
    val row = rule.onAllNodesWithText(title).onFirst().fetchSemanticsNode().boundsInRoot.center.y
    val switches = rule.onAllNodes(isToggleable())
    val nodes = switches.fetchSemanticsNodes()
    switches[nodes.indices.minBy { abs(nodes[it].boundsInRoot.center.y - row) }].performClick()
    settle()
}

private val REST_BACKUP: List<HelpScreen> = listOf(
    screenToggle("backup_auto_enabled_title", "backup", base = { restPlace() }) { setAutoBackupEnabled(it) },
    screenToggle(
        "backup_frequent_enabled_title", "backup/auto",
        base = { restAutoBackup() },
        crop = HelpCrop.ROWS,
        setting = "backup_auto_contents_title",
    ) { setFrequentBackupEnabled(it) },
    screenToggle(
        "backup_frequent_title", "backup/auto",
        base = { restAutoBackup() },
        crop = HelpCrop.ROWS,
        setting = "backup_frequent_title",
    ) { setFrequentBackupEnabled(it) },
    restPair(
        "backup_auto_encrypt_title", "backup/auto",
        off = { restAutoBackup(); restProtected(false) },
        on = { restAutoBackup(); restProtected(true) },
        crop = HelpCrop.ROWS,
        setting = "backup_auto_protect_title",
        offSteps = { ring("This backup holds words", substring = true) },
        onSteps = {},
    ),
    restPair(
        "backup_auto_protect_title", "backup",
        off = { restAutoBackup(); restProtected(false) },
        on = { restAutoBackup(); restProtected(true) },
        crop = HelpCrop.ROWS,
        setting = "backup_files_title",
    ),
    screenStill("backup_files_title", "backup/contents", seed = { restPlace() }),
    // The row's place, opened: what it holds and when it last ran.
    screenStill("backup_auto_targets_title", "backup/auto", seed = { restAutoBackup() }) { tap("Home server") },
    screenStill("backup_sync_targets_title", "backup", seed = { restPlace() }) { tap("Add a location") },
    // What the switch asks before it goes on with no passphrase set.
    screenStill("backup_include_secrets_title", "backup/auto", seed = { restAutoBackup() }) { restSwitch("Include API keys") },
    screenStill("backup_sync_secrets_title", "backup/sync", seed = { restSync() }) { restSwitch("Sync API keys and passwords") },
    screenToggle(
        "backup_sync_enabled_title", "backup",
        base = { restPlace(); repo.setSyncLocation(restServer.id, true) },
    ) { setSyncEnabled(it) },
    screenStill("backup_sync_mode_title", "backup/sync", seed = { restSync() }) { tap("When to sync") },
    restPair(
        "backup_sync_paired_title", "backup/sync",
        off = { restSyncPlaces(withPaired = false) },
        on = { restSyncPlaces(withPaired = true) },
        crop = HelpCrop.ROWS,
        setting = "backup_sync_targets_title",
    ),
    screenStill("phone_sync_title", "backup/sync", seed = { restPairedPhones() }, setting = "phone_sync_title"),
    screenStill(
        "backup_pcloud_region_title", "backup",
        seed = {
            repo.setSettingsDepth(SettingsDepth.EVERYTHING)
            repo.upsertBackupLocation(BackupLocation(id = "e5f6a7b8", type = BackupDestination.PCLOUD, name = "pCloud"))
        },
    ) { tap("pCloud") },
    restPair(
        "backup_nas_own_cert_title", "backup",
        off = { restNas(ownCertificate = false) },
        on = { restNas(ownCertificate = true) },
        offSteps = { tap("Home NAS") },
    ),
    screenStill(
        "restore_points_group", "backup/history",
        seed = {
            repo.setSettingsDepth(SettingsDepth.EVERYTHING)
            repo.setSettingsHistory(true)
            repo.createRestorePoint("Before new theme", "0.6.9")
            repo.setKeyboardThemeId("builtin_ocean")
            repo.setKeyBorders(true)
            restOtherToolbar()
        },
    ) { tap("Before new theme") },
    restPair(
        "restore_history_keep_title", "backup/history",
        off = { restChanges(kept = false) },
        on = { restChanges(kept = true) },
    ),
)

/** A few settings changed with the history [kept] or not. */
private suspend fun Seed.restChanges(kept: Boolean) {
    repo.setSettingsDepth(SettingsDepth.EVERYTHING)
    repo.setSettingsHistory(kept)
    repo.setKeyboardThemeId("builtin_ocean")
    repo.setKeyBorders(true)
    restOtherToolbar()
}

// ---------------------------------------------------------------- Privacy, permissions and tools, in the settings app

/** The network log with a morning's requests in it, or switched off and empty. */
private suspend fun Seed.restNetworkLog(keep: Boolean) {
    NetLog.attach(context)
    NetLog.clear()
    repo.setNetworkLogKeep(keep)
    NetLog.enabled = keep
    if (!keep) return
    listOf(
        Triple(NetSource.WEATHER, "api.open-meteo.com", "/v1/forecast"),
        Triple(NetSource.TRANSLATE, "translate.googleapis.com", "/translate_a/single"),
        Triple(NetSource.GIF, "api.klipy.com", "/api/v1/{key}/gifs/search"),
        Triple(NetSource.DICTIONARY, "api.dictionaryapi.dev", "/api/v2/entries"),
        Triple(NetSource.CURRENCY, "open.er-api.com", "/v6/latest/USD"),
    ).forEachIndexed { i, (source, host, route) ->
        NetLog.callTo(source, "GET", "https", host, route = route).apply {
            status = 200
            sent(420L + i * 30)
            received(18_000L + i * 7_400)
            end()
        }
    }
}

private val REST_PRIVACY: List<HelpScreen> = listOf(
    restPair(
        "netlog_keep_title", "network_activity",
        off = { restNetworkLog(keep = false) },
        on = { restNetworkLog(keep = true) },
        crop = HelpCrop.SCREEN,
    ),
    restPair(
        "shell_access_enabled_title", "permissions",
        off = { restShell(on = false) },
        on = { restShell(on = true) },
        crop = HelpCrop.ROWS,
        setting = "shell_access_group_title",
    ),
    screenStill("shell_access_group_title", "permissions", seed = { restShell(on = true) }, setting = "shell_access_group_title"),
    screenStill("privacy_google_libraries_title", "privacy", seed = { repo.setSettingsDepth(SettingsDepth.EVERYTHING) }) {
        // Far down a long page, and a press on a row off the screen does nothing.
        scrollTo("No analytics")
        restPickOff()
    },
    screenToggle(
        "tooldetail_power_low_memory_title", "typing/corrections",
        // Without the keyboard button, which floats over the switch.
        base = {
            repo.setSettingsDepth(SettingsDepth.EVERYTHING)
            repo.setNeuralContext(true)
            repo.setKeyboardPreviewButton(false)
        },
        steps = { ring("Language model strength") },
        crop = HelpCrop.ROWS,
        setting = "typing_neural_context_title",
    ) { setPowerSavingLowMemory(it) },
    screenStill("tooldetail_remote_add_group", "tool/REMOTE") { tap("Add by address") },
)

/** Help pictures for backup, statistics, notifications and the settings app: in the settings app. */
internal val SCREENS_REST: List<HelpScreen> = REST_BACKUP + REST_PRIVACY + REST_ABOUT + REST_STATISTICS
