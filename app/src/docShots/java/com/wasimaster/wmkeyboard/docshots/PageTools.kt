package com.wasimaster.wmkeyboard.docshots

import android.app.AppOpsManager
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.os.Bundle
import android.os.Environment
import android.os.Process
import android.os.storage.StorageManager
import android.provider.CalendarContract
import android.speech.SpeechRecognizer
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.wasimaster.wmkeyboard.core.addons.AddonStore
import com.wasimaster.wmkeyboard.core.addons.AddonType
import com.wasimaster.wmkeyboard.core.addons.InstalledAddon
import com.wasimaster.wmkeyboard.core.aichat.AiChatMessage
import com.wasimaster.wmkeyboard.core.aichat.AiChatStore
import com.wasimaster.wmkeyboard.core.aihistory.AiHistoryEntry
import com.wasimaster.wmkeyboard.core.aihistory.AiHistoryStore
import com.wasimaster.wmkeyboard.core.aimemory.AiMemoryStore
import com.wasimaster.wmkeyboard.core.clipboard.ClipCopyRule
import com.wasimaster.wmkeyboard.core.clipboard.ClipDetect
import com.wasimaster.wmkeyboard.core.clipboard.ClipItem
import com.wasimaster.wmkeyboard.core.clipboard.ClipboardStore
import com.wasimaster.wmkeyboard.core.clock.Alarm
import com.wasimaster.wmkeyboard.core.clock.ClockConfig
import com.wasimaster.wmkeyboard.core.clock.ClockData
import com.wasimaster.wmkeyboard.core.clock.ClockEngine
import com.wasimaster.wmkeyboard.core.clock.ClockPrefs
import com.wasimaster.wmkeyboard.core.clock.ClockTab
import com.wasimaster.wmkeyboard.core.clock.Countdown
import com.wasimaster.wmkeyboard.core.clock.HistoryKind
import com.wasimaster.wmkeyboard.core.clock.HistoryOutcome
import com.wasimaster.wmkeyboard.core.clock.RandomReminder
import com.wasimaster.wmkeyboard.core.clock.RunningTimer
import com.wasimaster.wmkeyboard.core.clock.Stopwatch
import com.wasimaster.wmkeyboard.core.clock.Weekdays
import com.wasimaster.wmkeyboard.core.clock.WorldZone
import com.wasimaster.wmkeyboard.core.endpoints.ServiceEndpoint
import com.wasimaster.wmkeyboard.core.endpoints.ServiceEndpoints
import com.wasimaster.wmkeyboard.core.files.FileEntry
import com.wasimaster.wmkeyboard.core.handwriting.HwPoint
import com.wasimaster.wmkeyboard.core.handwriting.HwStroke
import com.wasimaster.wmkeyboard.core.kdeconnect.KdeBattery
import com.wasimaster.wmkeyboard.core.kdeconnect.KdeDevice
import com.wasimaster.wmkeyboard.core.kdeconnect.KdeDeviceType
import com.wasimaster.wmkeyboard.core.kdeconnect.KdePairState
import com.wasimaster.wmkeyboard.core.kdeconnect.KdeState
import com.wasimaster.wmkeyboard.core.kdeconnect.KdeTypes
import com.wasimaster.wmkeyboard.core.layout.Key
import com.wasimaster.wmkeyboard.core.layout.KeyAction
import com.wasimaster.wmkeyboard.core.location.GeoPoint
import com.wasimaster.wmkeyboard.core.location.SavedPlace
import com.wasimaster.wmkeyboard.core.media.gallery.GallerySentHistory
import com.wasimaster.wmkeyboard.core.modules.GatedLibrary
import com.wasimaster.wmkeyboard.core.music.MusicHistory
import com.wasimaster.wmkeyboard.core.music.MusicLink
import com.wasimaster.wmkeyboard.core.music.SongMatch
import com.wasimaster.wmkeyboard.core.notes.NoteStore
import com.wasimaster.wmkeyboard.core.notes.assist.NoteAssistCache
import com.wasimaster.wmkeyboard.core.providers.ProviderChain
import com.wasimaster.wmkeyboard.core.providers.ProviderCredential
import com.wasimaster.wmkeyboard.core.providers.ProviderEntry
import com.wasimaster.wmkeyboard.core.providers.ProviderTool
import com.wasimaster.wmkeyboard.core.providers.ProviderTypes
import com.wasimaster.wmkeyboard.core.send.SendFileEntry
import com.wasimaster.wmkeyboard.core.send.SendStore
import com.wasimaster.wmkeyboard.core.send.SendUpload
import com.wasimaster.wmkeyboard.core.settings.AiProvider
import com.wasimaster.wmkeyboard.core.settings.AiSuggestDisplay
import com.wasimaster.wmkeyboard.core.settings.CalcPage
import com.wasimaster.wmkeyboard.core.settings.ClipboardView
import com.wasimaster.wmkeyboard.core.settings.CustomButton
import com.wasimaster.wmkeyboard.core.settings.CustomButtonKind
import com.wasimaster.wmkeyboard.core.settings.CustomPage
import com.wasimaster.wmkeyboard.core.settings.CustomToggle
import com.wasimaster.wmkeyboard.core.settings.Extension
import com.wasimaster.wmkeyboard.core.settings.FilesRecycleBin
import com.wasimaster.wmkeyboard.core.settings.FlickDirection
import com.wasimaster.wmkeyboard.core.settings.FloatingAction
import com.wasimaster.wmkeyboard.core.settings.FloatingButtonShape
import com.wasimaster.wmkeyboard.core.settings.FloatingButtonStyle
import com.wasimaster.wmkeyboard.core.settings.FloatingCategory
import com.wasimaster.wmkeyboard.core.settings.GalleryTapAction
import com.wasimaster.wmkeyboard.core.settings.LauncherFolder
import com.wasimaster.wmkeyboard.core.settings.LauncherSplitCombo
import com.wasimaster.wmkeyboard.core.settings.NoteEditorKind
import com.wasimaster.wmkeyboard.core.settings.NotesAssistSettings
import com.wasimaster.wmkeyboard.core.settings.NotesPanelLayout
import com.wasimaster.wmkeyboard.core.settings.OcrEngine
import com.wasimaster.wmkeyboard.core.settings.ProviderEdits
import com.wasimaster.wmkeyboard.core.settings.SendMode
import com.wasimaster.wmkeyboard.core.settings.SensitiveClipHandling
import com.wasimaster.wmkeyboard.core.settings.SettingsDepth
import com.wasimaster.wmkeyboard.core.settings.ToolbarTool
import com.wasimaster.wmkeyboard.core.settings.ToolboxFolder
import com.wasimaster.wmkeyboard.core.settings.ToolboxLayout
import com.wasimaster.wmkeyboard.core.settings.TranslateEngine
import com.wasimaster.wmkeyboard.core.settings.VoiceBarSettings
import com.wasimaster.wmkeyboard.core.settings.toolKeysOf
import com.wasimaster.wmkeyboard.core.snippets.MultiExpandMode
import com.wasimaster.wmkeyboard.core.snippets.Snippet
import com.wasimaster.wmkeyboard.core.snippets.SnippetStore
import com.wasimaster.wmkeyboard.core.todo.TodoRepeat
import com.wasimaster.wmkeyboard.core.todo.TodoRepeatUnit
import com.wasimaster.wmkeyboard.core.todo.TodoStore
import com.wasimaster.wmkeyboard.core.tools.AiActionSpec
import com.wasimaster.wmkeyboard.core.tools.AiToolActivity
import com.wasimaster.wmkeyboard.core.tools.AiToolSource
import com.wasimaster.wmkeyboard.core.tools.AiTools
import com.wasimaster.wmkeyboard.core.tools.BuiltInAiActions
import com.wasimaster.wmkeyboard.core.tools.McpCatalogEntry
import com.wasimaster.wmkeyboard.core.tools.McpCatalogStore
import com.wasimaster.wmkeyboard.core.tools.McpEra
import com.wasimaster.wmkeyboard.core.tools.McpHeader
import com.wasimaster.wmkeyboard.core.tools.McpServerSpec
import com.wasimaster.wmkeyboard.core.tools.McpTool
import com.wasimaster.wmkeyboard.core.tools.McpToolPolicy
import com.wasimaster.wmkeyboard.core.tools.ReplySource
import com.wasimaster.wmkeyboard.core.tools.TextRepeat
import com.wasimaster.wmkeyboard.core.tools.speedtest.SpeedTestResult
import com.wasimaster.wmkeyboard.core.translate.OfflineModelState
import com.wasimaster.wmkeyboard.core.vocab.VocabFamily
import com.wasimaster.wmkeyboard.core.vocab.VocabOrigin
import com.wasimaster.wmkeyboard.core.vocab.VocabPack
import com.wasimaster.wmkeyboard.core.vocab.VocabPackMeta
import com.wasimaster.wmkeyboard.core.vocab.VocabPacks
import com.wasimaster.wmkeyboard.core.vocab.VocabProgress
import com.wasimaster.wmkeyboard.core.vocab.VocabSense
import com.wasimaster.wmkeyboard.core.vocab.VocabTrigger
import com.wasimaster.wmkeyboard.core.vocab.VocabWord
import com.wasimaster.wmkeyboard.core.voice.executorch.EtNative
import com.wasimaster.wmkeyboard.core.voice.sherpa.SherpaNative
import com.wasimaster.wmkeyboard.core.voice.vosk.VoskNative
import com.wasimaster.wmkeyboard.core.voice.whistle.WhistleEngine
import com.wasimaster.wmkeyboard.ime.AiChatAction
import com.wasimaster.wmkeyboard.ime.AiUi
import com.wasimaster.wmkeyboard.ime.ClipImageViewer
import com.wasimaster.wmkeyboard.ime.FindHistoryPrefs
import com.wasimaster.wmkeyboard.ime.HandwritingStatus
import com.wasimaster.wmkeyboard.ime.KdeAction
import com.wasimaster.wmkeyboard.ime.KdeTab
import com.wasimaster.wmkeyboard.ime.LauncherActivity
import com.wasimaster.wmkeyboard.ime.LauncherApp
import com.wasimaster.wmkeyboard.ime.LauncherDetailUi
import com.wasimaster.wmkeyboard.ime.PanelMode
import com.wasimaster.wmkeyboard.ime.PermissionBars
import com.wasimaster.wmkeyboard.ime.ReplyEntry
import com.wasimaster.wmkeyboard.ime.VoiceModelState
import com.wasimaster.wmkeyboard.ime.WMKeyboardService
import com.wasimaster.wmkeyboard.ime.aichat.AiChatController
import com.wasimaster.wmkeyboard.ime.browser.BrowserHistory
import com.wasimaster.wmkeyboard.ime.browser.BrowserStore
import com.wasimaster.wmkeyboard.ime.browser.HistoryEntry
import com.wasimaster.wmkeyboard.ime.clock.ClockAction
import com.wasimaster.wmkeyboard.ime.clock.ClockCallbacks
import com.wasimaster.wmkeyboard.ime.clock.DateField
import com.wasimaster.wmkeyboard.ime.clock.DatesMode
import com.wasimaster.wmkeyboard.ime.files.FileAction
import com.wasimaster.wmkeyboard.ime.files.FileManagerCallbacks
import com.wasimaster.wmkeyboard.ime.gallery.EditorTool
import com.wasimaster.wmkeyboard.ime.gallery.GalleryAction
import com.wasimaster.wmkeyboard.ime.gallery.GalleryCallbacks
import com.wasimaster.wmkeyboard.ime.kdeconnect.KdeConnectHub
import com.wasimaster.wmkeyboard.ime.remote.RemoteDevice
import com.wasimaster.wmkeyboard.ime.remote.RemoteKey
import com.wasimaster.wmkeyboard.ime.remote.RemoteKind
import com.wasimaster.wmkeyboard.ime.remote.RemoteStatus
import com.wasimaster.wmkeyboard.ime.remote.RemoteStore
import com.wasimaster.wmkeyboard.ime.remote.RemoteUi
import com.wasimaster.wmkeyboard.ime.send.SendAction
import com.wasimaster.wmkeyboard.ime.send.SendCallbacks
import com.wasimaster.wmkeyboard.ime.send.SendSheet
import com.wasimaster.wmkeyboard.ime.todo.TodoAction
import com.wasimaster.wmkeyboard.ime.todo.TodoCallbacks
import java.io.File
import java.net.URLEncoder
import java.util.Calendar
import kotlinx.coroutines.flow.MutableStateFlow
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.StorageVolumeBuilder

/** Two saved places, both landmarks. */
private suspend fun Seed.pageToolsPlaces() {
    repo.updateLocationPlaces {
        listOf(
            SavedPlace(1L, "Eiffel Tower", GeoPoint(48.858370, 2.294481), "Champ de Mars, Paris"),
            SavedPlace(2L, "Tower Bridge", GeoPoint(51.505456, -0.075356), "Tower Bridge Road, London"),
        )
    }
}

/** The map tiles of the running shot's own server. */
private var pageToolsTiles = ""

/** The phone knows where it is, and the address book on this machine knows the street. */
private suspend fun Seed.pageToolsPosition(address: Boolean = true) {
    grant(android.Manifest.permission.ACCESS_FINE_LOCATION)
    grant(android.Manifest.permission.ACCESS_COARSE_LOCATION)
    val manager = context.getSystemService(android.location.LocationManager::class.java)
    val shadow = shadowOf(manager)
    shadow.setLocationEnabled(true)
    for (provider in listOf(android.location.LocationManager.GPS_PROVIDER, android.location.LocationManager.NETWORK_PROVIDER)) {
        shadow.setProviderEnabled(provider, true)
        shadow.setLastKnownLocation(
            provider,
            android.location.Location(provider).apply {
                latitude = 48.858370
                longitude = 2.294481
                accuracy = 12f
                time = System.currentTimeMillis()
                elapsedRealtimeNanos = android.os.SystemClock.elapsedRealtimeNanos()
            },
        )
    }
    val routes = buildList {
        if (address) {
            add(
                FakeApi.json(
                    "/reverse",
                    """{"display_name":"Champ de Mars, Paris","address":{"road":"Champ de Mars","suburb":"Gros-Caillou","city":"Paris"}}""",
                ),
            )
        }
        add(FakeApi.image("/tiles"))
    }
    val api = FakeApi(routes)
    ServiceEndpoints.overridesEverywhere = true
    repo.setServiceEndpoint(ServiceEndpoint.NOMINATIM, api.base)
    ServiceEndpoints.update(mapOf(ServiceEndpoint.NOMINATIM.id to api.base), emptyMap())
    pageToolsTiles = api.base + "/tiles/{z}/{x}/{y}.png"
}

/** An openHAB server on this machine: three rooms of made-up devices, held open like the real one. */
private suspend fun Seed.pageToolsHome(vararg favourites: String) {
    fun room(name: String, label: String, tag: String) =
        """{"name":"$name","label":"$label","type":"Group","state":"NULL","tags":["$tag"],"groupNames":[]}"""
    fun item(name: String, label: String, type: String, state: String, room: String, vararg tags: String) =
        """{"name":"$name","label":"$label","type":"$type","state":"$state","tags":[${tags.joinToString(",") { "\"$it\"" }}],"groupNames":["$room"]}"""
    val items = listOf(
        room("living", "Living room", "LivingRoom"),
        room("kitchen", "Kitchen", "Kitchen"),
        room("hall", "Hall", "Hall"),
        item("living_lamp", "Reading lamp", "Dimmer", "60", "living", "Light"),
        item("living_blinds", "Blinds", "Rollershutter", "0", "living", "Blinds"),
        item("living_temp", "Temperature", "Number:Temperature", "21.5 °C", "living", "Temperature"),
        item("living_speaker", "Speaker", "Player", "PAUSE", "living"),
        item("kitchen_light", "Kitchen light", "Switch", "ON", "kitchen", "Light"),
        item("kitchen_kettle", "Kettle", "Switch", "OFF", "kitchen"),
        item("hall_lock", "Front door", "Switch", "ON", "hall", "Lock"),
        item("hall_light", "Hall light", "Switch", "OFF", "hall", "Light"),
    )
    val api = FakeApi(
        listOf(
            FakeApi.Route("/rest/events", type = "text/event-stream", chunkDelayMs = 60_000) { listOf(": hello\n\n".toByteArray()) },
            FakeApi.json("/rest/items", items.joinToString(",", "[", "]")),
            FakeApi.json("/rest/", """{"version":"5"}"""),
        ),
    )
    toolsBProvider(ProviderTool.SMART_HOME, ProviderTypes.OPENHAB, api.base)
    repo.setHaEnabled(true)
    repo.updateHaFavourites { favourites.map { "openhab|$it" } }
}

private val pageToolsFavourites = arrayOf("light.oh_living_lamp", "light.oh_kitchen_light", "sensor.oh_living_temp", "lock.oh_hall_lock")

/** A Home Assistant on this machine that answers over plain requests; its assistant takes sentences. */
private suspend fun Seed.pageToolsAssistHome() {
    fun entity(id: String, name: String, state: String) =
        """{"entity_id":"$id","state":"$state","attributes":{"friendly_name":"$name"},""" +
            """"last_changed":"2026-11-20T09:00:00+00:00","last_updated":"2026-11-20T09:00:00+00:00"}"""
    val states = listOf(
        entity("light.kitchen", "Kitchen light", "on"),
        entity("light.lamp", "Reading lamp", "off"),
        entity("switch.kettle", "Kettle", "off"),
        entity("lock.front", "Front door", "locked"),
    )
    val api = FakeApi(
        listOf(
            FakeApi.json("/api/states", states.joinToString(",", "[", "]")),
            FakeApi.json("/api/config", """{"location_name":"Home","version":"2026.11.1"}"""),
            FakeApi.json(
                "/api/conversation/process",
                """{"response":{"response_type":"action_done","speech":{"plain":{"speech":"Turned off the lights"}}},"conversation_id":"1"}""",
            ),
        ),
    )
    toolsBProvider(ProviderTool.SMART_HOME, ProviderTypes.HOME_ASSISTANT, api.base)
    repo.setHaEnabled(true)
    repo.updateHaFavourites { listOf("light.kitchen", "light.lamp", "switch.kettle", "lock.front").map { "home_assistant|$it" } }
}

private val pageToolsOfficePc = KdeDevice(
    id = "office_pc",
    name = "Office PC",
    type = KdeDeviceType.DESKTOP,
    paired = true,
    reachable = true,
    pairState = KdePairState.PAIRED,
    address = "192.0.2.10",
    accepts = setOf(
        KdeTypes.MOUSEPAD_REQUEST, KdeTypes.MPRIS_REQUEST, KdeTypes.SYSTEMVOLUME_REQUEST, KdeTypes.RUNCOMMAND_REQUEST,
        KdeTypes.PRESENTER, KdeTypes.SHARE_REQUEST, KdeTypes.CLIPBOARD, KdeTypes.PING,
    ),
    battery = KdeBattery(charge = 82, charging = false, low = false),
)

private val pageToolsLaptop = KdeDevice(
    id = "living_room_laptop",
    name = "Living room laptop",
    type = KdeDeviceType.LAPTOP,
    reachable = true,
    address = "192.0.2.24",
)

/** Puts [devices] on the network the panel shows, as if the engine had found them. */
@Suppress("UNCHECKED_CAST")
private fun KbSteps.pageToolsComputers(vararg devices: KdeDevice) {
    // The connected face draws nothing without an engine: fail rather than shoot an empty panel.
    checkNotNull(KdeConnectHub.engine) { "KDE Connect did not start" }
    val field = KdeConnectHub::class.java.getDeclaredField("_state")
    field.isAccessible = true
    (field.get(KdeConnectHub) as MutableStateFlow<KdeState>).value = KdeState(running = true, devices = devices.toList())
    pause(600)
    settle()
}

private fun Seed.pageToolsSentFiles() {
    val store = SendStore(File(context.filesDir, SendStore.DIR))
    val now = System.currentTimeMillis()
    val hour = 3_600_000L
    listOf(
        Triple("Trip photos.zip", 48_300_000L, "application/zip"),
        Triple("Meeting notes.pdf", 1_240_000L, "application/pdf"),
    ).forEachIndexed { index, (name, size, type) ->
        store.add(
            SendUpload(
                id = "4f1c2a9b7d3e605$index",
                url = "https://send.example.com/download/4f1c2a9b7d3e605$index/#AAECAwQFBgcICQoLDA0ODw",
                ownerToken = "docs",
                instance = "https://send.example.com",
                name = name,
                size = size,
                type = type,
                files = listOf(SendFileEntry(name, size, type)),
                createdAt = now - (index + 1) * hour,
                expiresAt = now + (20 - 8 * index) * hour,
                downloadLimit = 5,
                password = index == 0,
            ),
        )
    }
}

/** A WebView for the browser to find: Robolectric has none, and the panel then only says that the phone has none. */
private fun pageToolsWebView() {
    org.robolectric.shadows.ShadowWebView.setCurrentWebViewPackage(
        android.content.pm.PackageInfo().apply { packageName = "com.google.android.webview"; versionName = "140.0" },
    )
    undoAfterShot.add { org.robolectric.shadows.ShadowWebView.reset() }
}

/** Three pages in the browser's history file, the way it keeps them. */
private fun Seed.pageToolsPagesVisited() {
    val now = System.currentTimeMillis()
    val pages = listOf(
        HistoryEntry("https://en.wikipedia.org/wiki/Tea", "Tea", now - 5 * 60_000L),
        HistoryEntry("https://example.com/recipes/pancakes", "Pancakes in ten minutes", now - 3_600_000L),
        HistoryEntry("https://example.org/trains", "Train times", now - 86_400_000L),
    )
    val folder = File(context.filesDir, BrowserStore.DIR)
    folder.mkdirs()
    File(folder, "history.tsv").writeText(BrowserHistory.encode(pages))
}

/** A stand-in song, from no real record. */
private val pageToolsSong = SongMatch(
    title = "Sunset Drive",
    artist = "The Aurora Keys",
    album = "Nightfall",
    year = "2024",
    links = mapOf(
        MusicLink.SPOTIFY.id to "https://example.com/spotify/sunset-drive",
        MusicLink.APPLE_MUSIC.id to "https://example.com/apple/sunset-drive",
        MusicLink.YOUTUBE_MUSIC.id to "https://example.com/youtube/sunset-drive",
    ),
    via = "audd",
)

/** A finished run from a made-up network, with the samples the card draws. */
private fun pageToolsSpeedResult(upload: Boolean = true) = SpeedTestResult(
    downMbps = 184.6,
    upMbps = if (upload) 42.3 else null,
    pingMs = 14.0,
    jitterMs = 2.1,
    downSamples = List(40) { 184f - 120f / (1 + it) + 9f * (it % 4) },
    upSamples = if (upload) List(40) { 42f - 26f / (1 + it) + 3f * (it % 3) } else emptyList(),
    isp = "Example Fiber",
    ip = "203.0.113.7",
    serverName = "Cloudflare",
    serverCity = "LHR",
    at = System.currentTimeMillis() - 5 * 60_000L,
)

/** An Immich server on this machine: a month of photos and two albums. */
private suspend fun Seed.pageToolsImmich() {
    val ids = (1..8).map { "00000000-0000-4000-8000-00000000000$it" }
    fun <T> list(value: (Int) -> T) = ids.indices.joinToString(",") { value(it).toString() }
    val bucket = """{"id":[${list { "\"${ids[it]}\"" }}],"isImage":[${list { true }}],"ratio":[${list { 1.33 }}],""" +
        """"isTrashed":[${list { false }}],"isFavorite":[${list { false }}],"visibility":[${list { "\"timeline\"" }}],""" +
        """"fileCreatedAt":[${list { "\"2026-11-${20 - it}T09:00:00.000Z\"" }}],"duration":[${list { "null" }}]}"""
    val albums = """[{"id":"a1","albumName":"Summer trip","assetCount":42,"albumThumbnailAssetId":"${ids[0]}","updatedAt":"2026-11-20T09:00:00.000Z"},""" +
        """{"id":"a2","albumName":"Garden","assetCount":17,"albumThumbnailAssetId":"${ids[3]}","updatedAt":"2026-10-02T09:00:00.000Z"}]"""
    val api = FakeApi(
        listOf(
            FakeApi.json("/api/timeline/buckets", """[{"timeBucket":"2026-11-01T00:00:00.000Z","count":8}]"""),
            FakeApi.json("/api/timeline/bucket", bucket),
            FakeApi.json("/api/albums", albums),
            FakeApi.image("/api/assets/", "jpeg"),
        ),
    )
    repo.updateGallery { it.copy(immichUrl = api.base, immichKey = "docs") }
}

private const val PAGE_TOOLS_HOUR = 3_600_000L

private const val PAGE_TOOLS_PHOTO = 900

/** The screens of the sample app Messages, two of them its own only. */
private val pageToolsMessages = LauncherApp("com.example.messages", "Messages", "com.example.messages.Main")

private fun pageToolsScreen(name: String, label: String, exported: Boolean) =
    LauncherActivity("com.example.messages", "com.example.messages.$name", label, exported = exported, enabled = true)

private val pageToolsScreens = listOf(
    pageToolsScreen("Main", "Messages", exported = true),
    pageToolsScreen("Compose", "New message", exported = true),
    pageToolsScreen("Archive", "Archived chats", exported = true),
    pageToolsScreen("Setup", "Setup", exported = false),
    pageToolsScreen("Debug", "Debug options", exported = false),
)

/** Midnight today, in this phone's time. */
private fun pageToolsMidnight(): Long = Calendar.getInstance().apply {
    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
}.timeInMillis

/** Two calendars with a few events today and on the days around it. */
private fun Seed.pageToolsCalendar() {
    grant(android.Manifest.permission.READ_CALENDAR)
    grant(android.Manifest.permission.WRITE_CALENDAR)
    val today = pageToolsMidnight()
    val colors = listOf(0xFF4285F4.toInt(), 0xFF33B679.toInt(), 0xFFF6BF26.toInt(), 0xFFE67C73.toInt())
    val planned = listOf(
        Triple(0, 10, "Team call"), Triple(0, 13, "Lunch"), Triple(0, 17, "Dentist"),
        Triple(-9, 9, "Gym"), Triple(-6, 18, "Dinner"), Triple(-3, 11, "Haircut"),
        Triple(2, 15, "Library"), Triple(5, 12, "Picnic"), Triple(8, 19, "Concert"),
    )
    ToolsACalendars.events.clear()
    planned.forEachIndexed { index, (day, hour, title) ->
        val begin = today + (day * 24L + hour) * PAGE_TOOLS_HOUR
        ToolsACalendars.events += ToolsACalendars.Event(index + 1L, title, begin, begin + PAGE_TOOLS_HOUR, colors[index % colors.size])
    }
    Robolectric.buildContentProvider(ToolsACalendars::class.java).create(CalendarContract.AUTHORITY)
}

/**
 * The calendar as a card that opens one event needs it: each event read by its
 * own id, with a place, notes and a reminder. [ToolsACalendars] answers every
 * question about an event with all of them.
 */
class PageToolsWholeEvents : android.content.ContentProvider() {
    private val calendars = ToolsACalendars()

    override fun onCreate() = true

    override fun query(
        uri: android.net.Uri,
        projection: Array<String>?,
        selection: String?,
        args: Array<String>?,
        sort: String?,
    ): android.database.Cursor? {
        val path = uri.path.orEmpty()
        if ("calendars" in path) return calendars.query(uri, projection, selection, args, sort)
        val columns = projection ?: arrayOf(CalendarContract.Instances.EVENT_ID, CalendarContract.Instances.TITLE)
        val cursor = android.database.MatrixCursor(columns)
        if ("reminders" in path) cursor.addRow(columns.map { if (it == CalendarContract.Reminders.MINUTES) 10 else null }.toTypedArray<Any?>())
        val asked = uri.lastPathSegment?.toLongOrNull()?.takeIf { path.startsWith("/events") }
        val shown = when {
            asked != null -> ToolsACalendars.events.filter { it.id == asked }
            "instances" in path -> ToolsACalendars.events.sortedBy { it.begin }
            else -> emptyList()
        }
        for (event in shown) {
            val row = columns.map { column ->
                when (column) {
                    CalendarContract.Instances.EVENT_ID, "_id" -> event.id
                    CalendarContract.Instances.TITLE -> event.title
                    CalendarContract.Instances.BEGIN, CalendarContract.Instances.DTSTART -> event.begin
                    CalendarContract.Instances.END, CalendarContract.Instances.DTEND -> event.end
                    CalendarContract.Instances.ALL_DAY -> 0
                    CalendarContract.Instances.DISPLAY_COLOR -> event.color
                    CalendarContract.Instances.CALENDAR_ID -> 1L
                    CalendarContract.Instances.CALENDAR_ACCESS_LEVEL -> CalendarContract.Calendars.CAL_ACCESS_OWNER
                    CalendarContract.Instances.EVENT_LOCATION -> "Room 204, second floor"
                    CalendarContract.Instances.DESCRIPTION -> "Bring the plan for the garden beds."
                    else -> null
                }
            }
            cursor.addRow(row.toTypedArray<Any?>())
        }
        return cursor
    }

    override fun getType(uri: android.net.Uri): String? = null
    override fun insert(uri: android.net.Uri, values: android.content.ContentValues?): android.net.Uri? = null
    override fun delete(uri: android.net.Uri, selection: String?, args: Array<String>?) = 0
    override fun update(uri: android.net.Uri, values: android.content.ContentValues?, selection: String?, args: Array<String>?) = 0
}

/** Puts [PageToolsWholeEvents] in front of the events [pageToolsCalendar] planned. */
private fun pageToolsWholeEvents() {
    Robolectric.buildContentProvider(PageToolsWholeEvents::class.java).create(CalendarContract.AUTHORITY)
}

/** Three events tomorrow: today's are over by the evening, and an event that is over has no weather. */
private fun pageToolsTomorrow() {
    val tomorrow = pageToolsMidnight() + 24L * PAGE_TOOLS_HOUR
    val planned = listOf(
        Triple(10, "Team call", 0xFF4285F4.toInt()),
        Triple(13, "Lunch", 0xFF33B679.toInt()),
        Triple(17, "Dentist", 0xFFF6BF26.toInt()),
    )
    planned.forEachIndexed { index, (hour, title, color) ->
        val begin = tomorrow + hour * PAGE_TOOLS_HOUR
        ToolsACalendars.events += ToolsACalendars.Event(20L + index, title, begin, begin + PAGE_TOOLS_HOUR, color)
    }
}

/** An hourly forecast for the days the events are on. */
private suspend fun Seed.pageToolsForecast() {
    // The cards ask for no weather while the phone is offline, as it is here.
    toolsAOnline()
    val start = pageToolsMidnight() / 1000
    val hours = 0 until 48
    val json = """{"hourly":{"time":[${hours.joinToString(",") { (start + it * 3600L).toString() }}],""" +
        """"temperature_2m":[${hours.joinToString(",") { (12 + minOf(it % 24, 24 - it % 24)).toString() }}],""" +
        """"precipitation_probability":[${hours.joinToString(",") { if (it % 24 >= 16) "80" else "5" }}],""" +
        """"weather_code":[${hours.joinToString(",") { if (it % 24 >= 16) "61" else "1" }}],""" +
        """"is_day":[${hours.joinToString(",") { if (it % 24 in 6..20) "1" else "0" }}]}}"""
    val api = FakeApi(listOf(FakeApi.json("/v1/forecast", json)))
    ServiceEndpoints.overridesEverywhere = true
    repo.setServiceEndpoint(ServiceEndpoint.OPEN_METEO, api.base)
    ServiceEndpoints.update(mapOf(ServiceEndpoint.OPEN_METEO.id to api.base), emptyMap())
    repo.setWeatherLocation(51.4769f, 0f, "Greenwich")
}

/** A drawn street scene with a sign on it, so a mirrored one gives itself away. */
private fun pageToolsScene(): Bitmap {
    val size = PAGE_TOOLS_PHOTO.toFloat()
    val bitmap = Bitmap.createBitmap(PAGE_TOOLS_PHOTO, PAGE_TOOLS_PHOTO * 4 / 3, Bitmap.Config.ARGB_8888)
    val height = bitmap.height.toFloat()
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.shader = LinearGradient(0f, 0f, 0f, height, 0xFF7EC8F2.toInt(), 0xFFFCE8C8.toInt(), Shader.TileMode.CLAMP)
    canvas.drawPaint(paint)
    paint.shader = null
    paint.color = 0xFFFFD54F.toInt()
    canvas.drawCircle(size * 0.8f, height * 0.12f, 80f, paint)
    paint.color = 0xFF66A86A.toInt()
    canvas.drawRect(0f, height * 0.78f, size, height, paint)
    paint.color = 0xFFC8553D.toInt()
    canvas.drawRect(size * 0.12f, height * 0.36f, size * 0.7f, height * 0.8f, paint)
    paint.color = 0xFFFFF8E7.toInt()
    canvas.drawRect(size * 0.18f, height * 0.42f, size * 0.64f, height * 0.53f, paint)
    paint.color = 0xFF3B2F2F.toInt()
    paint.textSize = 116f
    paint.isFakeBoldText = true
    paint.textAlign = Paint.Align.CENTER
    canvas.drawText("CAFE", size * 0.41f, height * 0.51f, paint)
    canvas.drawRect(size * 0.34f, height * 0.6f, size * 0.48f, height * 0.8f, paint)
    return bitmap
}

/** Opens the camera on a photo already taken: [change] is what the camera did to it. */
private fun KbSteps.pageToolsPhoto(change: (Bitmap) -> Bitmap = { it }) {
    val file = File(service.cacheDir, "docshots/photo.jpg")
    file.parentFile?.mkdirs()
    val photo = change(pageToolsScene())
    file.outputStream().use { photo.compress(Bitmap.CompressFormat.JPEG, 92, it) }
    panel(PanelMode.CAMERA)
    typingState { it.copy(pictures = it.pictures.copy(cameraImage = file.path)) }
    pause(1500)
    settle()
}

private const val PAGE_TOOLS_PLACE = "Greenwich Park, London"

private const val PAGE_TOOLS_SPOT = "51.4769, -0.0005"

/** [bitmap] with the band the camera prints when it stamps the place on a photo. */
private fun pageToolsStamped(bitmap: Bitmap): Bitmap {
    val type = Class.forName("com.wasimaster.wmkeyboard.ime.location.LocationStamp")
    val stamp = type.getDeclaredField("INSTANCE").apply { isAccessible = true }.get(null)
    val draw = type.getDeclaredMethod("draw", Bitmap::class.java, String::class.java, String::class.java)
    draw.isAccessible = true
    return draw.invoke(stamp, bitmap, PAGE_TOOLS_PLACE, "$PAGE_TOOLS_SPOT  ·  14:30  ·  9C3XFXGX+QR") as Bitmap
}

private fun pageToolsStroke(vararg points: Pair<Int, Int>): HwStroke =
    HwStroke(points.mapIndexed { index, (x, y) -> HwPoint(x.toFloat(), y.toFloat(), index * 16L) })

/** "hi!" by hand, in the canvas's pixels. */
private val pageToolsHello = listOf(
    pageToolsStroke(300 to 90, 298 to 160, 296 to 230, 295 to 300, 294 to 360),
    pageToolsStroke(295 to 270, 320 to 235, 355 to 215, 390 to 225, 405 to 260, 408 to 310, 412 to 360),
    pageToolsStroke(520 to 225, 518 to 270, 518 to 315, 524 to 360),
    pageToolsStroke(520 to 150, 524 to 154),
    pageToolsStroke(650 to 90, 647 to 160, 644 to 230, 642 to 290),
    pageToolsStroke(641 to 350, 645 to 356),
)

/** Opens the writing canvas with a model on the phone and [strokes] on it. */
private fun KbSteps.pageToolsInk(strokes: List<HwStroke> = pageToolsHello) {
    panel(PanelMode.HANDWRITING)
    pause(800)
    settle()
    typingState { it.copy(handwriting = it.handwriting.copy(status = HandwritingStatus.READY, strokes = strokes)) }
}

private const val PAGE_TOOLS_ASKED = "Where is the station?"

private const val PAGE_TOOLS_ANSWER = "¿Dónde está la estación?"

/** The Translate panel with a sentence and its Spanish in it, as if a provider had answered. */
private fun KbSteps.pageToolsTranslated(asked: String = PAGE_TOOLS_ASKED, answer: String = PAGE_TOOLS_ANSWER, typing: Boolean = false, quiet: Boolean = false) {
    panel(PanelMode.TRANSLATE)
    pause(800)
    typingState {
        it.copy(
            mediaQuery = asked,
            mediaSearchActive = typing,
            translate = it.translate.copy(
                translated = answer, detectedSource = "en", translating = false, error = null, liveTyping = quiet,
            ),
        )
    }
}

private fun pageToolsFolder() = File(Environment.getExternalStorageDirectory(), "Trip")

/** A folder of a trip: two folders, two photos, two texts and a hidden file. */
private fun Seed.pageToolsTrip() {
    shadowOf(context.getSystemService(AppOpsManager::class.java))
        .setMode("android:manage_external_storage", Process.myUid(), context.packageName, AppOpsManager.MODE_ALLOWED)
    val trip = pageToolsFolder()
    File(trip, "Maps").mkdirs()
    File(trip, "Tickets").mkdirs()
    File(trip, "Beach.jpg").writeBytes(FakeApi.tile(3, "jpg"))
    File(trip, "Harbour.jpg").writeBytes(FakeApi.tile(12, "jpg"))
    File(trip, "Notes.txt").writeText("Train at nine from platform four.\nThe room is booked for two nights.\nAsk at the desk for the garden key.")
    File(trip, "Packing list.txt").writeText("Raincoat\nCharger\nBook")
    File(trip, ".places").writeText("cache")
}

/** Shared storage under the path it has on a phone, beside the folder it really is here. */
private fun Seed.pageToolsPhoneVolume() {
    val owner = Process.myUserHandle()
    shadowOf(context.getSystemService(StorageManager::class.java)).addStorageVolume(
        StorageVolumeBuilder("phone", File("/storage/emulated/0"), "Internal shared storage", owner, Environment.MEDIA_MOUNTED).build(),
    )
}

/** Does [action] in the Files tool, as a tap in its panel would. */
private fun KbSteps.pageToolsFile(action: FileAction) {
    val held = WMKeyboardService::class.java.getDeclaredField("filesToolDelegate").apply { isAccessible = true }.get(service) as Lazy<*>
    val controller = requireNotNull(held.value)
    val callbacks = controller.javaClass.getMethod("getCallbacks").apply { isAccessible = true }.invoke(controller) as FileManagerCallbacks
    callbacks.onAction(action)
    pause(1200)
    settle()
}

private fun pageToolsEntry(name: String): FileEntry {
    val file = File(pageToolsFolder(), name)
    return FileEntry(file.path, file.name, isDirectory = false, size = file.length(), modifiedMs = file.lastModified(), mime = "text/plain")
}

private val pageToolsAbhor = VocabWord(
    word = "abhor",
    pos = listOf("verb"),
    ipa = mapOf("us" to "/əbˈhɔɹ/", "uk" to "/əbˈhɔː/"),
    respelling = "ab-HOR",
    senses = listOf(
        VocabSense(
            pos = "verb",
            definition = "To regard with horror or loathing; to hate deeply.",
            example = "She abhors cruelty in any form.",
            synonyms = listOf("detest", "loathe"),
        ),
    ),
    synonyms = listOf("hate", "detest", "loathe", "despise"),
    antonyms = listOf("love", "admire"),
    family = VocabFamily(derived = listOf("abhorrence", "abhorrent"), related = listOf("horror")),
    etymology = "From Latin abhorrēre, \"to shrink back from\".",
    origin = listOf(VocabOrigin("Middle English", "abhorren"), VocabOrigin("Latin", "abhorreō")),
    triggers = listOf(VocabTrigger("hate", forms = listOf("hated", "hates", "hating"), gap = 2.5)),
)

private val pageToolsLoathe = VocabWord(
    word = "loathe",
    pos = listOf("verb"),
    ipa = mapOf("us" to "/loʊð/", "uk" to "/ləʊð/"),
    senses = listOf(VocabSense(pos = "verb", definition = "To dislike somebody or something very much.", example = "I loathe waiting in line.")),
    synonyms = listOf("abhor", "detest"),
)

/** Enough words for a day's flashcards at any goal the picture shows. */
private val pageToolsStudyWords = listOf(
    "abate" to "To become less strong.",
    "brevity" to "The quality of using few words.",
    "candid" to "Honest and direct.",
    "diligent" to "Careful and hard-working.",
    "elated" to "Very happy and excited.",
    "frugal" to "Careful with money and food.",
    "gregarious" to "Fond of company.",
    "hinder" to "To make it hard for something to happen.",
    "impartial" to "Fair to every side.",
    "jovial" to "Cheerful and friendly.",
    "keen" to "Eager, or very sharp.",
    "lucid" to "Clear and easy to understand.",
    "meticulous" to "Very careful about small details.",
    "novice" to "Somebody new to a skill.",
    "obsolete" to "No longer used.",
    "placid" to "Calm and peaceful.",
    "quaint" to "Pleasantly old-fashioned.",
    "resilient" to "Quick to recover.",
    "serene" to "Calm and untroubled.",
    "tenacious" to "Not giving up easily.",
    "urbane" to "Polite and confident.",
    "vivid" to "Bright and full of detail.",
    "wary" to "Careful about danger.",
    "zealous" to "Full of energy for a cause.",
).map { (word, meaning) -> VocabWord(word = word, senses = listOf(VocabSense(definition = meaning))) }

/** One installed pack and nothing learnt yet: both live in files, which the test before may have written. */
private suspend fun Seed.pageToolsWords(
    words: List<VocabWord> = listOf(pageToolsAbhor, pageToolsLoathe),
    id: String = "ws1",
    name: String = "Word Smart 1",
    learnt: List<String> = emptyList(),
) {
    repo.setExtensionEnabled(Extension.VOCABULARY, true)
    // The word of the day has a chip of its own, in the nudge's place.
    repo.setVocabWordOfTheDayChip(false)
    VocabPacks.root(context.filesDir).deleteRecursively()
    val progressFile = File(context.filesDir, VocabProgress.FILE_PATH)
    progressFile.delete()
    VocabPacks.write(context.filesDir, VocabPack(meta = VocabPackMeta(id = id, name = name, langId = "en"), words = words), 1, "docs")
    if (learnt.isNotEmpty()) {
        progressFile.parentFile?.mkdirs()
        val progress = VocabProgress(progressFile)
        val today = (System.currentTimeMillis() / 86_400_000L).toInt()
        learnt.forEach { progress.markLearnt(it, true, today) }
        progress.save()
    }
}

/** The notes file written fresh, as the user's phone would hold it, and what the assistant remembers of it dropped. */
private fun Seed.pageToolsNotes(fill: NoteStore.() -> Unit) {
    NoteAssistCache.fileIn(context.noBackupFilesDir).delete()
    val file = File(context.filesDir, NoteStore.FILE_PATH)
    file.delete()
    file.parentFile?.mkdirs()
    NoteStore(file).apply {
        fill()
        save()
    }
}

/** A whole article's worth of text, in our own words. */
private const val PAGE_TOOLS_ARTICLE =
    "Kotlin is a programming language with static types that runs on the Java virtual machine and can also be compiled to JavaScript or to native code.\n\n" +
        "JetBrains, the company behind several popular code editors, started the project and showed it to the public in 2011. The first stable " +
        "version followed in 2016.\n\n" +
        "The language is best known from Android. Google announced support for it in 2017 and has recommended it for new apps since 2019.\n\n" +
        "Code in Kotlin can call Java code and be called from it, so the two are often mixed in one project. The compiler works out most types " +
        "by itself, and it keeps apart values that may be missing from values that may not."

private const val PAGE_TOOLS_MEETING =
    "We talked about the garden project and agreed to plant the tomatoes first. The beds need new soil before the end of the month. " +
        "Somebody has to order the seeds, and the watering plan still needs a second person for the weekends. We meet again in two weeks " +
        "to look at the budget and to choose the paint for the shed."

private val pageToolsTripNote = """
    ## Packing
    - [x] Passport
    - [ ] Charger
    - [ ] Rain jacket

    ## Train
    Leaves at **7:40** from platform 3.
""".trimIndent()

private val pageToolsQuietAssist = NotesAssistSettings(
    enabled = true, headings = false, summaries = false, highlights = false,
    reminders = false, related = false, decks = false, organise = false, tags = false,
)

/** An OpenAI-shaped [answer], streamed when the request asks for a stream. */
private fun pageToolsAnswer(answer: String) = FakeApi.Route("/chat/completions", type = "text/event-stream") { req ->
    fun escaped(text: String) = text.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n")
    if (req.body.contains("\"stream\":true") || req.body.contains("\"stream\": true")) {
        answer.split(Regex("(?<= )")).map { piece ->
            "data: {\"choices\":[{\"delta\":{\"content\":\"${escaped(piece)}\"}}]}\n\n".toByteArray()
        } + "data: [DONE]\n\n".toByteArray()
    } else {
        listOf("{\"choices\":[{\"message\":{\"role\":\"assistant\",\"content\":\"${escaped(answer)}\"}}]}".toByteArray())
    }
}

/** The AI tool set up with a server that always says [answer]; web searches go to the same server. */
private suspend fun Seed.pageToolsAi(answer: String = "") {
    val api = fakeWeb(pageToolsAnswer(answer))
    repo.setAiProvider(AiProvider.OPENAI_COMPATIBLE)
    repo.setAiCompatibleUrl(api.base)
    repo.setAiCompatibleModel("gpt-4o-mini")
    repo.setSearxUrl(api.base)
}

/** The chat store written fresh. The controller keeps the one it opened for the whole process, so it is let go first. */
private fun Seed.pageToolsChatStore(fill: AiChatStore.() -> Unit) {
    val controller = AiChatController
    controller::class.java.getDeclaredField("storeInstance").apply { isAccessible = true }.set(controller, null)
    val file = File(context.filesDir, AiChatStore.FILE_PATH)
    file.delete()
    file.parentFile?.mkdirs()
    AiChatStore(file).apply {
        fill()
        save()
    }
}

private fun AiChatStore.pageToolsExchange(question: String, answer: AiChatMessage, at: Long) {
    val chat = newConversation(at)
    appendMessage(chat.id, AiChatMessage(role = AiChatMessage.ROLE_USER, content = question, timestamp = at))
    appendMessage(chat.id, answer)
}

private fun pageToolsReply(
    text: String,
    tools: List<AiToolActivity> = emptyList(),
    followUps: List<String> = emptyList(),
    reasoning: String = "",
) = AiChatMessage(
    role = AiChatMessage.ROLE_ASSISTANT,
    content = text,
    timestamp = System.currentTimeMillis() - 60_000,
    provider = "OPENAI_COMPATIBLE",
    model = "gpt-4o-mini",
    toolUses = tools,
    followUps = followUps,
    reasoning = reasoning,
)

/** The keyboard's chat, open on one question and its [answer]. */
private fun pageToolsChat(question: String, answer: () -> AiChatMessage) = KbShot("", seed = {
    pageToolsAi()
    pageToolsChatStore { pageToolsExchange(question, answer(), System.currentTimeMillis() - 120_000) }
}, steps = {
    panel(PanelMode.AI)
    service.onAiChatAction(AiChatAction.SetMode(true)); settle()
    service.onAiChatAction(AiChatAction.Open(1L)); pause(500); settle()
})

private val pageToolsTrainSources = listOf(
    AiToolSource("Winter timetable", "https://example.com/timetable"),
    AiToolSource("Night train changes", "https://example.org/night-train"),
)

private fun pageToolsSearchStep(target: String) = AiToolActivity(tool = AiTools.WEB_SEARCH, target = target, sources = pageToolsTrainSources)

private val pageToolsFetchStep = AiToolActivity(
    tool = AiTools.WEB_FETCH, target = "example.com",
    sources = listOf(AiToolSource("Winter timetable", "https://example.com/timetable")),
)

private val pageToolsHistoryRecords = listOf(
    Triple("Rewrite", "cant make it tmrw", "I can't make it tomorrow."),
    Triple("Fix grammar", "Their going to the store", "They're going to the store."),
    Triple("Summarize", "The meeting covered the garden, the budget and the paint.", "Garden, budget and paint."),
)

private fun Seed.pageToolsAiHistory(records: Boolean) {
    val file = File(context.filesDir, AiHistoryStore.FILE_PATH)
    file.delete()
    file.parentFile?.mkdirs()
    if (!records) return
    val now = System.currentTimeMillis()
    AiHistoryStore(file).apply {
        pageToolsHistoryRecords.forEachIndexed { i, (name, input, output) ->
            add(
                AiHistoryEntry(
                    id = i + 1L, timestamp = now - (pageToolsHistoryRecords.size - i) * 600_000L,
                    actionId = BuiltInAiActions.REWRITE_ID, actionName = name,
                    provider = AiProvider.OPENAI_COMPATIBLE.name, model = "gpt-4o-mini",
                    input = input, output = output, durationMs = 900,
                ),
            )
        }
        save()
    }
}

private fun Seed.pageToolsMemories(vararg facts: String) {
    val store = AiMemoryStore.shared(context) ?: return
    store.clear()
    facts.forEach { store.remember(it, System.currentTimeMillis()) }
    store.save()
}

private const val PAGE_TOOLS_MCP_ID = McpServerSpec.ID_PREFIX + "1"

private const val PAGE_TOOLS_MCP_URL = "https://mcp.example.com/notes"

private val pageToolsMcpTools = listOf(
    McpTool(name = "search_notes", title = "Search notes", description = "Finds notes by their words.", readOnly = true),
    McpTool(name = "create_note", title = "Create a note", description = "Adds a new note."),
    McpTool(name = "delete_note", title = "Delete a note", description = "Removes a note for good.", destructive = true),
)

private suspend fun Seed.pageToolsMcp() {
    repo.setSettingsDepth(SettingsDepth.EVERYTHING)
    repo.upsertMcpServer(
        McpServerSpec(
            id = PAGE_TOOLS_MCP_ID, name = "Team notes", url = PAGE_TOOLS_MCP_URL,
            toolPolicies = mapOf("search_notes" to McpToolPolicy.ALLOW, "create_note" to McpToolPolicy.ASK, "delete_note" to McpToolPolicy.OFF),
        ),
        listOf(McpHeader("X-Workspace", "garden-club"), McpHeader("X-Client", "keyboard")),
    )
    McpCatalogStore.put(
        context, PAGE_TOOLS_MCP_ID,
        McpCatalogEntry(url = PAGE_TOOLS_MCP_URL, era = McpEra.MODERN, version = "2025-06-18", serverName = "Team notes", tools = pageToolsMcpTools, fetchedAt = System.currentTimeMillis()),
    )
}

/** Two services on the AI list, each with a key and a month's use behind it, the second of them in use. */
private suspend fun Seed.pageToolsTwoProviders() {
    val types = listOf(ProviderTypes.ANTHROPIC.id, ProviderTypes.OPENAI.id)
    repo.saveProviders(
        ProviderEdits.Change(
            ProviderTool.AI,
            ProviderChain(types.map { ProviderEntry(it) }),
            types.map { ProviderCredential(id = it, typeId = it, apiKey = "docs") },
        ),
    )
    // The key of a row on that list, not an API key.
    repo.setAiProviderKey(ProviderTypes.OPENAI.id, AiProvider.OPENAI)
    val usage = com.wasimaster.wmkeyboard.core.tools.ServiceUsage
    types.forEach { type ->
        usage.reset(type)
        repeat(38) { usage.record(type, inputTokens = 640, outputTokens = 210) }
    }
}

private const val PAGE_TOOLS_PLUGIN_ID = "com.example.unitpal"

private val PAGE_TOOLS_PLUGIN_SCRIPT = """
    import wm

    def transform(text, action_id):
        return text.title()
""".trimIndent()


private val pageToolsPlanQuestions = listOf(
    "How much power does each kind of heater use?",
    "What does each one cost to run for a month?",
    "Which kind is safest in a small room?",
    "How long does each kind last?",
    "Which kinds are the quietest?",
    "What do buyers complain about most?",
)

private const val PAGE_TOOLS_ADDON_URL = "https://example.com/addons/wmkeyboard-repo.json"

/** The repository's address as the route carries it. */
private const val PAGE_TOOLS_ADDON_ROUTE_ARG = "https%3A%2F%2Fexample.com%2Faddons%2Fwmkeyboard-repo.json"

/** A repository already fetched, listing [addons] as type and name. */
private fun Seed.pageToolsRepo(vararg addons: Pair<String, String>) {
    check(URLEncoder.encode(PAGE_TOOLS_ADDON_URL, "UTF-8") == PAGE_TOOLS_ADDON_ROUTE_ARG)
    AddonStore.attach(context)
    val store = AddonStore.get(context)
    val ref = requireNotNull(store.addRepo(PAGE_TOOLS_ADDON_URL)) { "the repository was refused" }
    val rows = addons.joinToString(",") { (type, name) ->
        val id = name.lowercase().replace(' ', '-')
        """{"id":"$id","type":"$type","name":"$name","version":"1.0.0","author":"Example Studio",""" +
            """"description":"${pageToolsAddonWords[type].orEmpty()}","path":"$type/$id.zip","sizeBytes":4200,"license":"CC0-1.0"}"""
    }
    store.cacheManifest(
        ref.manifestUrl,
        """{"format":"wmkeyboard-repo","version":1,"repo":{"id":"com.example.addons","name":"Example add-ons",""" +
            """"description":"A small collection to try.","author":"Example Studio"},"addons":[$rows]}""",
    )
}

private val pageToolsAddonWords = mapOf(
    "plugin" to "A small tool that runs in the keyboard.",
    "theme" to "Colours and key shapes.",
    "layout" to "Another arrangement of the keys.",
    "snippets" to "Ready-made shortcuts for longer text.",
)

/** The recognizer's answer: [text] as its best guess. */
private fun pageToolsHeard(text: String): Bundle = Bundle().apply {
    putStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION, arrayListOf(text))
}

/** Fills the clipboard history before the keyboard starts; [fill] gets the store and the time now. */
private fun Seed.pageToolsClipHistory(fill: ClipboardStore.(now: Long) -> Unit) {
    val file = File(context.filesDir, "clipboard/history.json")
    file.delete()
    file.parentFile?.mkdirs()
    val store = ClipboardStore(file, imagesDir = File(context.filesDir, ClipImageViewer.IMAGES_DIR))
    store.fill(System.currentTimeMillis())
    store.save()
}

/** One pinned address, a link, an errand and a meeting, newest last. */
private fun Seed.pageToolsClips() = pageToolsClipHistory { now ->
    add("42 Example Street, Springfield", now = now - 90 * PAGE_TOOLS_MINUTE)?.let { setPinned(it.id, true) }
    add(PAGE_TOOLS_RECIPE, now = now - 40 * PAGE_TOOLS_MINUTE)
    add(PAGE_TOOLS_ERRAND, now = now - 20 * PAGE_TOOLS_MINUTE)
    add(PAGE_TOOLS_CLIP_MEETING, now = now - 10 * PAGE_TOOLS_MINUTE)
}

private const val PAGE_TOOLS_MINUTE = 60_000L

private const val PAGE_TOOLS_RECIPE = "https://example.com/recipes/apple-pie"

private const val PAGE_TOOLS_ERRAND = "Pick up milk and eggs on the way home"

private const val PAGE_TOOLS_CLIP_MEETING = "Meeting moved to 3 pm, room 204 on the second floor"

/** Apps on the launcher, with a plain coloured icon each. */
private suspend fun Seed.pageToolsLauncherApps(vararg apps: Pair<String, String>, pinned: List<String> = emptyList()) {
    val pm = shadowOf(context.packageManager)
    val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    apps.forEachIndexed { i, (label, pkg) ->
        val app = android.content.pm.ApplicationInfo().apply {
            packageName = pkg; name = label; nonLocalizedLabel = label
        }
        val activity = android.content.pm.ActivityInfo().apply {
            packageName = pkg; name = "$pkg.Main"; applicationInfo = app; nonLocalizedLabel = label; exported = true
        }
        val info = android.content.pm.ResolveInfo().apply { activityInfo = activity; nonLocalizedLabel = label }
        pm.addResolveInfoForIntent(launcher, info)
        pm.installPackage(android.content.pm.PackageInfo().apply { packageName = pkg; applicationInfo = app; activities = arrayOf(activity) })
        val colors = intArrayOf(0xFF4C8DF6.toInt(), 0xFF10B981.toInt(), 0xFFF59E0B.toInt(), 0xFFEF4444.toInt(), 0xFF8B5CF6.toInt(), 0xFF06B6D4.toInt(), 0xFFEC4899.toInt(), 0xFF84CC16.toInt())
        // A bitmap and not a ShapeDrawable: the pinned row and the grid read one icon at once and fought over its bounds.
        val picture = Bitmap.createBitmap(144, 144, Bitmap.Config.ARGB_8888)
        Canvas(picture).drawCircle(72f, 72f, 72f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colors[i % colors.size] })
        val icon = android.graphics.drawable.BitmapDrawable(context.resources, picture)
        pm.setApplicationIcon(pkg, icon)
        runCatching { pm.addActivityIcon(android.content.ComponentName(pkg, "$pkg.Main"), icon) }
    }
    for (pkg in pinned) repo.toggleLauncherPin(pkg)
}

private fun Seed.pageToolsSnippets(vararg items: Pair<String, String>) {
    val file = File(context.filesDir, "snippets/snippets.json")
    file.delete()
    file.parentFile?.mkdirs()
    val store = com.wasimaster.wmkeyboard.core.snippets.SnippetStore(file)
    items.forEach { (label, text) -> store.add(label, text) }
    store.save()
}

// ---------------------------------------------------------------- the pages' own seeds and steps

/** Every row of a screen, the rarely used ones included. */
private suspend fun Seed.pageToolsEverything() = repo.setSettingsDepth(SettingsDepth.EVERYTHING)

private val pageToolsDeep: suspend Seed.() -> Unit = { pageToolsEverything() }

/** Opens [mode] and gives what it loads the time to arrive. */
private fun KbSteps.pageToolsOpen(mode: PanelMode, wait: Long = 1500) {
    panel(mode)
    pause(wait)
    settle()
}

/** The callbacks of a tool whose controller the service holds lazily in [field]. */
@Suppress("UNCHECKED_CAST")
private fun <T> KbSteps.pageToolsCallbacks(field: String): T {
    val held = WMKeyboardService::class.java.getDeclaredField(field).apply { isAccessible = true }.get(service) as Lazy<*>
    val controller = requireNotNull(held.value)
    return controller.javaClass.getMethod("getCallbacks").apply { isAccessible = true }.invoke(controller) as T
}

private val pageToolsCities = listOf(
    WorldZone("Europe/London", "London"),
    WorldZone("Asia/Tokyo", "Tokyo"),
    WorldZone("America/New_York", "New York"),
)

private const val PAGE_TOOLS_DAY = 86_400_000L

private val pageToolsAlarms = ClockData(
    alarms = listOf(
        Alarm(id = 1, hour = 7, minute = 0, days = Weekdays.WORKDAYS, label = "Wake up"),
        Alarm(id = 2, hour = 9, minute = 30, days = Weekdays.WEEKEND, label = "Swimming"),
        Alarm(id = 3, hour = 21, minute = 45, days = Weekdays.ALL, label = "Water the plants", enabled = false),
    ),
    lastId = 3,
)

/** The clock's settings and its data, both written fresh: they are files, and outlive a shot. */
private suspend fun Seed.pageToolsClockSeed(tab: ClockTab, data: ClockData, config: ClockConfig.() -> ClockConfig = { this }) {
    grant(android.Manifest.permission.POST_NOTIFICATIONS)
    // The bars that ask for Android's grants stand over the list; hushed, as "Don't ask again" does.
    for (bar in listOf(PermissionBars.CLOCK_EXACT, PermissionBars.CLOCK_FULL_SCREEN, PermissionBars.CLOCK_NOTIFICATIONS)) {
        PermissionBars.silence(context, bar)
    }
    ClockPrefs.update(context) { ClockConfig(zones = pageToolsCities, hour24 = false, lastTab = tab.id).config() }
    ClockEngine.update(context) { data }
}

/** The Clock tool on [tab] with [data] in it. */
private fun pageToolsClock(tab: ClockTab, data: () -> ClockData = { ClockData() }, steps: KbSteps.() -> Unit = {}) =
    KbShot("", seed = { pageToolsClockSeed(tab, data()) }, steps = {
        pageToolsOpen(PanelMode.CLOCK, 500)
        steps()
    })

private fun KbSteps.pageToolsClockDo(vararg actions: ClockAction) {
    val callbacks = pageToolsCallbacks<ClockCallbacks>("clockToolDelegate")
    actions.forEach { callbacks.onAction(it); pause(300) }
    settle()
}

/** A week's tasks: one overdue, one for today, one with steps and one ticked off. */
private fun Seed.pageToolsTasks() {
    val file = File(context.filesDir, TodoStore.FILE_PATH)
    file.delete()
    file.parentFile?.mkdirs()
    val now = System.currentTimeMillis()
    val store = TodoStore(file)
    store.add("Return the library books", due = now - 2 * PAGE_TOOLS_HOUR)
    store.add("Water the plants", due = now + 2 * PAGE_TOOLS_HOUR)?.let { store.setRepeat(it.id, TodoRepeat(1, TodoRepeatUnit.DAY)) }
    val trip = requireNotNull(store.add("Plan the weekend trip"))
    store.add("Book the train", parentId = trip.id)?.let { store.setDone(it.id, true) }
    store.add("Find a place to stay", parentId = trip.id)
    store.add("Pack the rain jackets", parentId = trip.id)
    store.add("Order new soil for the garden")
    store.add("Buy milk")?.let { store.setDone(it.id, true) }
    store.save()
}

/** The one task with steps, alone: under the cards of what is due its steps are below the panel. */
private fun Seed.pageToolsTripTask() {
    val file = File(context.filesDir, TodoStore.FILE_PATH)
    file.delete()
    file.parentFile?.mkdirs()
    val store = TodoStore(file)
    val trip = requireNotNull(store.add("Plan the weekend trip"))
    store.add("Book the train", parentId = trip.id)?.let { store.setDone(it.id, true) }
    store.add("Find a place to stay", parentId = trip.id)
    store.add("Pack the rain jackets", parentId = trip.id)
    store.save()
}

/** The Music ID panel part way through a clip: no microphone here ever hears one. */
private fun KbSteps.pageToolsListening() {
    val ui = pageToolsCallbacks<com.wasimaster.wmkeyboard.ime.music.MusicCallbacks>("musicToolDelegate").state
        as MutableStateFlow<com.wasimaster.wmkeyboard.ime.music.MusicUi>
    ui.value = ui.value.copy(phase = com.wasimaster.wmkeyboard.ime.music.MusicPhase.Listening(level = 0.6f, secondsLeft = 7))
    settle()
}

/** The Location panel with its reading in and its address looked up: neither is ever answered here. */
private fun KbSteps.pageToolsLocated() {
    val ui = pageToolsCallbacks<com.wasimaster.wmkeyboard.ime.ui.LocationCallbacks>("locationTool\$delegate").state
        as MutableStateFlow<com.wasimaster.wmkeyboard.ime.location.LocationUi>
    val exact = com.wasimaster.wmkeyboard.core.location.LocationPrecision.EXACT
    val fix = requireNotNull(ui.value.fix) { "the last known position was never read" }
    ui.value = ui.value.copy(
        status = com.wasimaster.wmkeyboard.ime.location.LocationStatus.READY,
        address = "Champ de Mars, Gros-Caillou, Paris",
        addressPoint = exact.apply(fix.point),
        addressPrecision = exact,
        addressState = com.wasimaster.wmkeyboard.ime.location.AddressState.DONE,
    )
    settle()
}

/** The service that moves the pointer, as if it were on in Android's settings. */
private fun pageToolsMouseService() {
    val owner = com.wasimaster.wmkeyboard.core.accessibility.TouchMouseService::class.java
    val slot = owner.getDeclaredField("current").apply { isAccessible = true }
    val part = owner.getDeclaredField("part").apply { isAccessible = true }
    slot.set(null, part.get(com.wasimaster.wmkeyboard.core.accessibility.TouchMouseService()))
    undoAfterShot.add { slot.set(null, null) }
}

/** The office PC playing a song, with one pair of speakers. */
private fun pageToolsPlayingPc() = pageToolsOfficePc.copy(
    mpris = com.wasimaster.wmkeyboard.core.kdeconnect.KdeMpris(
        players = listOf("Music player"),
        selected = "Music player",
        status = mapOf(
            "Music player" to com.wasimaster.wmkeyboard.core.kdeconnect.KdePlayer(
                name = "Music player", title = "Sunset Drive", artist = "The Aurora Keys", album = "Nightfall", playing = true,
                positionMs = 64_000, positionAtMs = System.currentTimeMillis(), lengthMs = 214_000,
                loop = com.wasimaster.wmkeyboard.core.kdeconnect.KdeLoop.NONE, shuffle = false,
            ),
        ),
    ),
    volume = com.wasimaster.wmkeyboard.core.kdeconnect.KdeVolume(
        listOf(com.wasimaster.wmkeyboard.core.kdeconnect.KdeSink("out", "Speakers", volume = 60, maxVolume = 100, muted = false, isDefault = true)),
        loaded = true,
    ),
)

/** Opens the Nearby radar from its card, the last one in the row of destinations. */
private fun KbSteps.pageToolsRadar() {
    // By key and not by text: looking for a text walks every list on the screen to its end, and one of them has none.
    val lists = rule.onAllNodes(androidx.compose.ui.test.hasScrollToKeyAction())
    for (index in lists.fetchSemanticsNodes().indices) runCatching { lists[index].performScrollToKey("radar") }
    pause(600)
    tap("Nearby")
    pause(800)
    settle()
}

/** The To-do panel over [pageToolsTasks], then [action] on the task that reads [task]. */
private fun pageToolsTodo(task: String? = null, action: (Long) -> TodoAction = { TodoAction.Expand(it) }) =
    KbShot("", seed = { pageToolsTasks() }, steps = {
        pageToolsOpen(PanelMode.TODO, 800)
        if (task != null) {
            val callbacks = pageToolsCallbacks<TodoCallbacks>("todoToolDelegate")
            val row = TodoStore(File(service.filesDir, TodoStore.FILE_PATH)).all().first { it.text == task }
            callbacks.onAction(action(row.id))
            pause(600)
            settle()
        }
    })

/** The Files tool on the trip's folder, then [then]. */
private fun pageToolsFiles(then: KbSteps.() -> Unit = {}) = KbShot("", seed = { pageToolsTrip() }, steps = {
    // Opened as its button does: the panel alone is there for another tool's pick, and lists nothing.
    tool(ToolbarTool.FILES)
    pause(800)
    pageToolsFile(FileAction.OpenFolder(pageToolsFolder().path))
    then()
})

/** The smart home panel over a made-up openHAB, once its things are in. */
private fun pageToolsHomePanel(after: KbSteps.() -> Unit = {}) =
    KbShot("", seed = { pageToolsHome(*pageToolsFavourites) }, steps = {
        pageToolsOpen(PanelMode.HOME_ASSISTANT, 2500)
        after()
    })

/** The song just heard, back on the Listen tab of the Music ID panel. */
private fun pageToolsSongShown(mode: String = "field", after: KbSteps.() -> Unit = {}) = KbShot("", mode = mode, seed = {
    val api = FakeApi(listOf(FakeApi.image("/cover")))
    MusicHistory.get(context).clear()
    MusicHistory.get(context).add(pageToolsSong.copy(artUrl = api.base + "/cover/sunset.png"))
}, steps = {
    pageToolsOpen(PanelMode.MUSIC_ID, 800)
    tap("History", substring = true)
    tap("Sunset Drive")
    pause(1200)
    settle()
    after()
})

/** Three songs heard over three days. */
private fun Seed.pageToolsSongs() {
    val history = MusicHistory.get(context)
    history.clear()
    val now = System.currentTimeMillis()
    history.add(pageToolsSong.copy(title = "Paper Lanterns", artist = "Harbour Lights"), now - 3 * PAGE_TOOLS_DAY)
    history.add(pageToolsSong.copy(title = "Blue Hour", artist = "Northfield"), now - PAGE_TOOLS_DAY)
    history.add(pageToolsSong, now - PAGE_TOOLS_HOUR)
}

/** A shelf of notes: one pinned, three tagged, one in the trash. */
private fun Seed.pageToolsShelf() = pageToolsNotes {
    val now = System.currentTimeMillis()
    add("Milk, eggs, flour, two lemons.", title = "Shopping", tags = listOf("Home"), now = now - 3 * PAGE_TOOLS_DAY)
    add("The mist lifts off the lake just after seven. Bring the long lens.", title = "Photo spots", tags = listOf("Ideas"), now = now - 2 * PAGE_TOOLS_DAY)
    add(PAGE_TOOLS_MEETING, title = "Garden meeting", tags = listOf("Garden"), now = now - PAGE_TOOLS_DAY)
    val trip = add(pageToolsTripNote, title = "Weekend trip", tags = listOf("Travel"), now = now - 2 * PAGE_TOOLS_HOUR)
    setPinned(trip.id, true)
    add("Ask about the spare key.", title = "Landlord", now = now - PAGE_TOOLS_HOUR)
    trash(add("Old shopping list: bread, butter.", title = "Old list", now = now - 5 * PAGE_TOOLS_DAY).id, now)
}

/** The notes panel with the note called [title] open. */
private fun pageToolsNote(title: String, editor: Boolean = false, then: KbSteps.() -> Unit = {}, fill: NoteStore.() -> Unit) =
    KbShot("", seed = {
        repo.setNotesOpenInEditor(editor)
        pageToolsNotes(fill)
    }, steps = {
        pageToolsOpen(PanelMode.NOTES, 1000)
        tap(title, substring = true)
        pause(1000)
        settle()
        then()
    })

/** An AI that is set up and never asked: what it says is put in by hand. */
private suspend fun Seed.pageToolsQuietAi() {
    repo.setAiProvider(AiProvider.OPENAI_COMPATIBLE)
    repo.setAiCompatibleUrl("http://127.0.0.1:9")
    repo.setAiCompatibleModel("gpt-4o-mini")
}

/** The AI reply panel holding [entries] and the drafted [replies]. */
private fun pageToolsReplies(entries: List<ReplyEntry>, replies: List<String> = emptyList()) =
    KbShot("", mode = "chat", seed = { pageToolsQuietAi() }, steps = {
        panel(PanelMode.AI_REPLY)
        pause(1000)
        typingState { it.copy(ai = AiUi.Idle, aiReply = it.aiReply.copy(entries = entries, candidates = replies, notice = null)) }
    })

private val pageToolsTheirs = ReplyEntry("Are you free for lunch on Friday?", source = ReplySource.CLIPBOARD)

/** Four buttons of the user's own, a kind each. */
private suspend fun Seed.pageToolsButtons() = repo.updateCustomButtons {
    listOf(
        CustomButton(id = "c1", kind = CustomButtonKind.SETTING, target = CustomToggle.NUMBER_ROW.name),
        CustomButton(id = "c2", kind = CustomButtonKind.TEXT, target = "Best wishes,\nSam", label = "Sign-off"),
        CustomButton(id = "c3", kind = CustomButtonKind.PAGE, target = CustomPage.THEMES.name),
        CustomButton(id = "c4", kind = CustomButtonKind.GENERATE, target = "password;len=5;upper=1;digits=1;symbols=0", label = "Short password"),
    )
}

/** Twelve sample apps, three of them pinned. */
private suspend fun Seed.pageToolsApps() = pageToolsLauncherApps(
    "Messages" to "com.example.messages", "Camera" to "com.example.camera", "Maps" to "com.example.maps",
    "Notes" to "com.example.notes", "Music" to "com.example.music", "Photos" to "com.example.photos",
    "Calendar" to "com.example.calendar", "Clock" to "com.example.clock", "Files" to "com.example.files",
    "Weather" to "com.example.weather", "Wallet" to "com.example.wallet", "Podcasts" to "com.example.podcasts",
    pinned = listOf("com.example.messages", "com.example.camera", "com.example.maps"),
)

private fun pageToolsCalendarPanel(steps: KbSteps.() -> Unit = {}) = KbShot("", seed = { pageToolsCalendar() }, steps = {
    pageToolsOpen(PanelMode.CALENDAR, 1000)
    steps()
})

/**
 * A new event with its chips in view, and then [steps]. It opens with the keys
 * typing its title, and folded to a preview until they are put away.
 */
private fun pageToolsNewEvent(steps: KbSteps.() -> Unit) = pageToolsCalendarPanel {
    tap("New event")
    pause(500)
    type("garden lunch")
    tap("Done")
    pause(500)
    steps()
    pause(400)
    settle()
}

/** The gallery over the sample photos. */
private fun pageToolsGallery(tapAction: GalleryTapAction, mode: String = "chat", steps: KbSteps.() -> Unit = {}) =
    KbShot("", mode = mode, seed = {
        photoLibrary()
        GallerySentHistory.get(context).clear()
        repo.updateGallery { it.copy(tapAction = tapAction, cameraTile = false) }
    }, steps = {
        pageToolsOpen(PanelMode.GALLERY)
        steps()
    })

/** The clipboard panel over a few everyday clips. */
private fun pageToolsClipboard(steps: KbSteps.() -> Unit = {}) = KbShot("", seed = { pageToolsClips() }, steps = {
    panel(PanelMode.CLIPBOARD)
    pause(500)
    settle()
    steps()
})

/** The same clips, three of them pinned and tagged. */
private fun Seed.pageToolsTaggedClips() = pageToolsClipHistory { now ->
    val kept = listOf(
        "42 Example Street, Springfield" to "Addresses",
        "Booking code GH4K2" to "Travel",
        PAGE_TOOLS_RECIPE to "Recipes",
    )
    kept.forEachIndexed { index, (text, tag) ->
        add(text, now = now - (90 - index) * PAGE_TOOLS_MINUTE)?.let {
            setPinned(it.id, true)
            setTags(it.id, listOf(tag))
        }
    }
    add(PAGE_TOOLS_ERRAND, now = now - 20 * PAGE_TOOLS_MINUTE)
    add(PAGE_TOOLS_CLIP_MEETING, now = now - 10 * PAGE_TOOLS_MINUTE)
}

/** KDE Connect with the office PC connected, then [steps]. */
private fun pageToolsKde(device: KdeDevice = pageToolsOfficePc, steps: KbSteps.() -> Unit = {}) =
    KbShot("", seed = { repo.setKdeEnabled(true) }, steps = {
        panel(PanelMode.KDE_CONNECT)
        pause(2500)
        pageToolsComputers(device)
        steps()
    })

/** The Send files panel with the text of the box in its tray. */
private fun pageToolsTray(steps: KbSteps.() -> Unit = {}) =
    KbShot("", text = "Packing list: passports, chargers, sun cream", steps = {
        panel(PanelMode.SEND_FILES)
        pause(1500)
        tap("Field")
        pause(1000)
        settle()
        steps()
    })

private fun KbSteps.pageToolsSend(vararg actions: SendAction) {
    val callbacks = pageToolsCallbacks<SendCallbacks>("sendToolDelegate")
    actions.forEach { callbacks.onAction(it); pause(800) }
    settle()
}

/** The voice panel with half a sentence heard, on the surface the seed picked. */
private fun pageToolsDictating(seed: suspend Seed.() -> Unit = {}, after: KbSteps.() -> Unit = {}) = KbShot("", seed = {
    grant(android.Manifest.permission.RECORD_AUDIO)
    seed()
}, steps = {
    panel(PanelMode.VOICE)
    speech { triggerOnReadyForSpeech(Bundle()); triggerOnRmsChanged(8f) }
    speech { triggerOnPartialResults(pageToolsHeard("see you at the station")) }
    after()
})

/** A TV on the remote's list, answering. */
private fun Seed.pageToolsTelevision() {
    RemoteStore.load(context)
    RemoteStore.flow.value.devices.forEach { RemoteStore.remove(context, it.id) }
    RemoteStore.add(context, RemoteDevice(id = "tv", kind = RemoteKind.ROKU.id, name = "Living room TV", host = "192.0.2.30"))
}

/** The Remote panel as if the TV had answered: nothing on this machine does. */
@Suppress("UNCHECKED_CAST")
private fun KbSteps.pageToolsTelevisionAnswers() {
    val held = WMKeyboardService::class.java.getDeclaredField("remoteToolDelegate").apply { isAccessible = true }.get(service) as Lazy<*>
    val controller = requireNotNull(held.value)
    val state = controller.javaClass.getDeclaredField("state").apply { isAccessible = true }.get(controller) as MutableStateFlow<RemoteUi>
    // The attempt still under way would say it failed: with no session of its own left it says nothing.
    controller.javaClass.getDeclaredField("session").apply { isAccessible = true }.set(controller, null)
    state.value = state.value.copy(status = RemoteStatus.READY, keys = RemoteKey.entries.toSet())
    settle()
}

/** The floating button's screen with the button on. */
private suspend fun Seed.pageToolsFloatingButton() {
    pageToolsEverything()
    repo.setSummonButton(true)
    repo.setFloatingButtonStyle(FloatingButtonStyle.ACCENT)
}

/** The sample repository, and Midnight from it installed one version back. */
private suspend fun Seed.pageToolsOldMidnight() {
    val midnight = theme("midnight")
    pageToolsRepo("theme" to "Midnight", "layout" to "Braille", "snippets" to "Email Phrases", "plugin" to "Unit Pal")
    AddonStore.get(context).markInstalled(
        "com.example.addons/midnight",
        InstalledAddon(
            version = "0.9.0", type = AddonType.Theme, localRef = midnight.id, installedAt = System.currentTimeMillis() - PAGE_TOOLS_DAY,
            name = "Midnight", repoName = "Example add-ons",
        ),
    )
}

/** The OCR reader set to a model on this machine that always reads the same sign. */
private suspend fun Seed.pageToolsSignReader() {
    val api = fakeWeb(pageToolsAnswer("Opening hours\nMonday to Friday 9:00 to 18:00\nSaturday 10:00 to 16:00"))
    repo.setOcrEngine(OcrEngine.ONLINE)
    repo.saveProviders(
        ProviderEdits.Change(
            ProviderTool.OCR,
            ProviderChain(listOf(ProviderEntry(ProviderTypes.VISION_OCR.id))),
            listOf(
                ProviderCredential(
                    id = ProviderTypes.VISION_OCR.id, typeId = ProviderTypes.VISION_OCR.id,
                    apiKey = "docs", url = api.base, model = "gpt-4o-mini",
                ),
            ),
        ),
    )
}

/** The same reader at an address a reader of the page could have, not this machine's. */
private suspend fun Seed.pageToolsOnlineReader() {
    repo.setOcrEngine(OcrEngine.ONLINE)
    repo.saveProviders(
        ProviderEdits.Change(
            ProviderTool.OCR,
            ProviderChain(listOf(ProviderEntry(ProviderTypes.VISION_OCR.id))),
            listOf(
                ProviderCredential(
                    id = ProviderTypes.VISION_OCR.id, typeId = ProviderTypes.VISION_OCR.id,
                    apiKey = "docs", url = "https://vision.example.com/v1", model = "gpt-4o-mini",
                ),
            ),
        ),
    )
}

/** On-device translation's own part in the app: the page says nothing else until it is. */
private fun pageToolsTranslatorShips() {
    val module = com.wasimaster.wmkeyboard.core.translate.TranslateModule
    val before = module.gate
    module.gate = object : com.wasimaster.wmkeyboard.core.translate.TranslateModuleGate {
        override val state = MutableStateFlow<com.wasimaster.wmkeyboard.core.translate.TranslateModuleState>(
            com.wasimaster.wmkeyboard.core.translate.TranslateModuleState.Installed,
        )

        override fun requestInstall() = Unit
    }
    undoAfterShot.add { module.gate = before }
}

/** Opens Text scan on a photo of the sign, as if the camera had just taken it. */
private fun KbSteps.pageToolsReadSign() {
    val file = File(service.cacheDir, "docshots/sign.jpg")
    file.parentFile?.mkdirs()
    file.outputStream().use { pageToolsScene().compress(Bitmap.CompressFormat.JPEG, 92, it) }
    panel(PanelMode.OCR)
    typingState { it.copy(pictures = it.pictures.copy(ocrImage = file.path)) }
    pause(3000)
    settle()
}

/** A reminder that comes at a moment nobody knows, after the alarms. */
private val pageToolsReminders = pageToolsAlarms.copy(
    reminders = listOf(RandomReminder(id = 4, startMinutes = 600, endMinutes = 1080, count = 3, label = "Stretch")),
    lastId = 4,
)

/** Two timers on their way. */
private fun pageToolsTimers(): ClockData {
    val now = System.currentTimeMillis()
    return ClockData(
        timers = listOf(
            RunningTimer(id = 1, label = "Pasta", totalMs = 600_000, endsAt = now + 372_000, startedAt = now - 228_000),
            RunningTimer(id = 2, label = "Laundry", totalMs = 2_700_000, endsAt = now + 1_980_000, startedAt = now - 720_000),
        ),
        lastId = 2,
    )
}

/** Two days to look forward to, counted from noon so that no change of the clocks moves them. */
private fun pageToolsCountdowns(): ClockData {
    val today = pageToolsMidnight() + 12 * PAGE_TOOLS_HOUR
    return ClockData(
        countdowns = listOf(
            Countdown(id = 1, title = "Garden party", target = today + 12 * PAGE_TOOLS_DAY),
            Countdown(id = 2, title = "Train trip", target = today + 47 * PAGE_TOOLS_DAY),
        ),
        lastId = 2,
    )
}

/** What rang and what was timed, today and yesterday. */
private fun pageToolsRang(): ClockData {
    val today = pageToolsMidnight()
    return ClockData(
        history = listOf(
            com.wasimaster.wmkeyboard.core.clock.HistoryEntry(id = 4, kind = HistoryKind.TIMER, at = today + 60_000, label = "Tea", durationMs = 240_000),
            com.wasimaster.wmkeyboard.core.clock.HistoryEntry(id = 3, kind = HistoryKind.POMODORO, at = today - 6 * PAGE_TOOLS_HOUR, label = "Focus", durationMs = 1_500_000),
            com.wasimaster.wmkeyboard.core.clock.HistoryEntry(id = 2, kind = HistoryKind.TIMER, at = today - 9 * PAGE_TOOLS_HOUR, label = "Pasta", durationMs = 600_000, outcome = HistoryOutcome.CANCELLED),
            com.wasimaster.wmkeyboard.core.clock.HistoryEntry(id = 1, kind = HistoryKind.ALARM, at = today - 17 * PAGE_TOOLS_HOUR, label = "Wake up", outcome = HistoryOutcome.SNOOZED),
        ),
        lastId = 4,
    )
}

/** A category of three actions in the quick menu, between two actions of its own. */
private suspend fun Seed.pageToolsWritingCategory() {
    val writing = requireNotNull(repo.addFloatingButtonCategory("Writing"))
    repo.setFloatingButtonCategory(
        FloatingCategory(
            id = writing, name = "Writing",
            items = listOf(FloatingAction.Tool(ToolbarTool.NOTES), FloatingAction.Tool(ToolbarTool.CLIPBOARD), FloatingAction.Tool(ToolbarTool.TRANSLATE)),
        ),
    )
    repo.setFloatingButtonMenu(listOf(FloatingAction.Keyboard, FloatingAction.Category(writing), FloatingAction.AskAi))
}

private const val PAGE_TOOLS_LIBRARY = "Return the books, due tomorrow at 5 pm. Late fee is \$12.50, ask at desk@example.com."

/** What the assistant made of [note], kept as it keeps it: no model runs on this machine. */
private fun Seed.pageToolsAssistKept(keep: NoteAssistCache.() -> Unit) {
    NoteAssistCache(NoteAssistCache.fileIn(context.noBackupFilesDir)).apply {
        keep()
        save()
    }
}

/** The note about the garden meeting, with a suggested heading or a summary over it. */
private fun pageToolsAssisted(summary: Boolean) = KbShot("", seed = {
    repo.setNotesOpenInEditor(false)
    repo.updateNotesAssist { pageToolsQuietAssist.copy(headings = !summary, summaries = summary) }
    pageToolsNotes {
        val note = add(PAGE_TOOLS_MEETING, title = if (summary) "Garden meeting" else "")
        pageToolsAssistKept {
            if (summary) {
                putSummary(note, "Tomatoes go in first, once the beds have new soil. Seeds and weekend watering still need somebody.")
            } else {
                putHeading(note, "Garden project plan")
            }
        }
    }
}, steps = {
    pageToolsOpen(PanelMode.NOTES, 1000)
    tap(if (summary) "Garden meeting" else "We talked about", substring = true)
    pause(1000)
    settle()
})

/** What another app sends when a word is selected and Look up is picked. */
private fun Seed.pageToolsLookUp(word: String): Intent = Intent(Intent.ACTION_PROCESS_TEXT)
    .setClass(context, com.wasimaster.wmkeyboard.app.LookupActivity::class.java)
    .setType("text/plain")
    .putExtra(Intent.EXTRA_PROCESS_TEXT, word)

/** The same shot, with [more] done once it is set up. */
private fun KbShot.pageToolsThen(more: KbSteps.() -> Unit): KbShot {
    val first = steps
    return copy(steps = { first(); more() })
}

private fun pageToolsPhotoShot() = KbShot("", mode = "chat", steps = { pageToolsPhoto() })

/** An action of the user's own. */
private suspend fun Seed.pageToolsHaiku() {
    val id = BuiltInAiActions.CUSTOM_PREFIX + "haiku"
    repo.upsertAiAction(AiActionSpec(id = id, name = "Make a haiku", task = "Turn the text into a haiku about the same thing."))
}

private fun Seed.pageToolsThreeChats() = pageToolsChatStore {
    val now = System.currentTimeMillis()
    val chats = listOf(
        Triple("Night train times", "When does the night train run?", "On Fridays and Saturdays, at 23:10."),
        Triple("Small room heater", "Which heater suits a small room?", "An oil-filled radiator: it holds its heat."),
        Triple("Repotting the fern", "How do I repot a fern?", "Water it first, then move it one size up."),
    )
    chats.forEachIndexed { index, (title, question, answer) ->
        pageToolsExchange(question, pageToolsReply(answer), now - (3 - index) * PAGE_TOOLS_HOUR)
        rename(index + 1L, title, false)
    }
}

/** The clip whose text starts with [start], as the history file holds it. */
private fun KbSteps.pageToolsClip(start: String): ClipItem =
    ClipboardStore(File(service.filesDir, "clipboard/history.json"), imagesDir = File(service.filesDir, ClipImageViewer.IMAGES_DIR))
        .items().first { it.text.startsWith(start) }

private fun KbSteps.pageToolsGalleryDo(vararg actions: GalleryAction) {
    val callbacks = pageToolsCallbacks<GalleryCallbacks>("galleryToolDelegate")
    actions.forEach { callbacks.onAction(it); pause(1500) }
    settle()
}

/** Notes, To-do and Snippets, in a folder of the toolbox: the first cell, since a folder sits where its first tool does. */
private suspend fun Seed.pageToolsWritingFolder() {
    val tools = toolKeysOf(ToolbarTool.NOTES, ToolbarTool.TODO, ToolbarTool.SNIPPETS)
    repo.setToolboxOrder(tools + (com.wasimaster.wmkeyboard.core.settings.DefaultToolOrderKeys - tools.toSet()))
    repo.updateToolboxFolders { listOf(ToolboxFolder("f1", "Writing", tools)) }
}

/** The snippets file written fresh. */
private fun Seed.pageToolsSnippetFile(fill: SnippetStore.() -> Unit) {
    val file = File(context.filesDir, "snippets/snippets.json")
    file.delete()
    file.parentFile?.mkdirs()
    SnippetStore(file).apply {
        fill()
        save()
    }
}

/** Puts [id] in the place of the random id the store gave, so that a route can name what it opens. */
private fun Seed.pageToolsSnippetId(given: Long, id: Int) {
    val file = File(context.filesDir, "snippets/snippets.json")
    file.writeText(file.readText().replace(given.toString(), id.toString()))
}

/** Two folders of snippets, and two snippets in none. */
private fun Seed.pageToolsSnippetShelf() {
    var work = 0L
    pageToolsSnippetFile { work = pageToolsSnippetShelfIn(this) }
    pageToolsSnippetId(work, 1)
}

private fun pageToolsSnippetShelfIn(store: SnippetStore): Long = with(store) {
    val work = addFolder("Work").id
    val replies = addFolder("Replies").id
    add(Snippet(id = 0, label = "Out of office", text = "I'm out of the office until Monday.", trigger = "ooo", folderId = work))
    add(Snippet(id = 0, label = "Meeting link", text = "https://meet.example.com/garden", trigger = "meet", folderId = work))
    add(Snippet(id = 0, label = "Thanks", text = "Thanks so much, that helps a lot!", trigger = "ty", folderId = replies))
    add(Snippet(id = 0, label = "Address", text = "42 Example Street, Springfield", trigger = "addr"))
    add(Snippet(id = 0, label = "Sent on", text = "Sent on {date} at {time}", trigger = "sent"))
    work
}

/** One snippet that can end in three ways. */
private fun Seed.pageToolsSnippetOfThree() {
    var added = 0L
    pageToolsSnippetFile {
        added = add(Snippet(id = 0, label = "Sign-off", text = "Best wishes, Sam", trigger = "sig", alternates = listOf("Thanks, Sam", "See you soon, Sam"))).id
    }
    pageToolsSnippetId(added, 1)
}

/** A snippet that counts, so that the saved values have a group. */
private fun Seed.pageToolsSnippetWithValue() = pageToolsSnippetFile {
    add(Snippet(id = 0, label = "Ticket", text = "{set:ticket={= {get:ticket} + 1}}Ticket {get:ticket}", trigger = "tkt"))
}

/**
 * Lets the screens say what they say on a phone, where the native library that
 * each of [owners] holds is in the app: none of them loads on this machine.
 */
private fun pageToolsShips(vararg owners: Any) = owners.forEach { owner ->
    val held = owner.javaClass.declaredFields.first { it.type == GatedLibrary::class.java }.apply { isAccessible = true }.get(owner)
    GatedLibrary::class.java.getDeclaredField("loaded").apply { isAccessible = true }.setBoolean(held, true)
}

/** Sets the lazy value [name] of the object [owner] until the shot is over. */
private fun pageToolsLazy(owner: Any, name: String, value: Any) {
    val held = requireNotNull(owner.javaClass.getDeclaredField("$name\$delegate").apply { isAccessible = true }.get(owner))
    val slot = held.javaClass.getDeclaredField("_value").apply { isAccessible = true }
    val before = slot.get(held)
    slot.set(held, value)
    undoAfterShot.add { slot.set(held, before) }
}

/** A phone with Google Play services, which Robolectric's has none of. */
private fun pageToolsPlayServices() {
    val slot = com.wasimaster.wmkeyboard.core.util.PlayServices::class.java.getDeclaredField("installed").apply { isAccessible = true }
    val before = slot.get(null)
    slot.set(null, true)
    undoAfterShot.add { slot.set(null, before) }
}

/**
 * A whisper.cpp model on a phone with an Adreno GPU: only that shows where the
 * models run. The catalog leaves whisper.cpp's models out on this machine,
 * where its library does not load, so they are put back for the shot.
 */
@Suppress("UNCHECKED_CAST")
private fun Seed.pageToolsWhisperCpp() {
    val catalog = com.wasimaster.wmkeyboard.core.voice.whisper.WhisperCatalog
    val listed = catalog.javaClass.getDeclaredField("builtIn").apply { isAccessible = true }.get(catalog)
        as MutableList<com.wasimaster.wmkeyboard.core.voice.whisper.WhisperModel>
    if (listed.none { it.ggml }) {
        val models = catalog.javaClass.getDeclaredMethod("ggmlModels").apply { isAccessible = true }.invoke(catalog)
            as List<com.wasimaster.wmkeyboard.core.voice.whisper.WhisperModel>
        listed.addAll(0, models)
        undoAfterShot.add { listed.removeAll(models.toSet()) }
    }
    val file = com.wasimaster.wmkeyboard.core.voice.whisper.WhisperStore.modelFile(context.filesDir, listed.first { it.id == "cpp-small" })
    file.parentFile?.mkdirs()
    file.writeBytes(ByteArray(16))
    com.wasimaster.wmkeyboard.core.voice.whisper.WhisperDownloadManager.refresh(context.filesDir)
    com.wasimaster.wmkeyboard.core.modules.FeatureModules.speech = com.wasimaster.wmkeyboard.core.modules.AlwaysInstalled
    pageToolsLazy(com.wasimaster.wmkeyboard.core.util.PhoneGpu, "adreno", true)
    pageToolsLazy(com.wasimaster.wmkeyboard.core.voice.whisper.WhisperCppGpu, "armV82", true)
}

/** An everyday clip, and a password copied a moment ago. */
private suspend fun Seed.pageToolsHiddenClip() {
    repo.setClipboardSensitiveHandling(SensitiveClipHandling.SHORT_LIVED)
    pageToolsClipHistory { now ->
        add(PAGE_TOOLS_CLIP_MEETING, now = now - 10 * PAGE_TOOLS_MINUTE)
        add("orange-lamp-42", now = now - 5_000, sensitive = true)
    }
}

private fun pageToolsPanels1(): List<KbShot> = listOf(
    pageToolsClock(ClockTab.CLOCKS).copy(id = "tools/clock-world"),
    // Dragged taller, so that what the picture is of is not under the bar at the bottom.
    pageToolsClock(ClockTab.CLOCKS) { pageToolsClockDo(ClockAction.InsertSheet("Europe/London")) }.seededWith { repo.setFullBleedExtraHeightDp(180) }.copy(id = "tools/clock-insert-chips"),
    pageToolsClock(ClockTab.ALARMS, { pageToolsAlarms }).seededWith { repo.setFullBleedExtraHeightDp(120) }.copy(id = "tools/clock-alarms"),
    pageToolsClock(ClockTab.ALARMS, { pageToolsAlarms }) { pageToolsClockDo(ClockAction.EditAlarm(1)) }.copy(id = "tools/clock-alarm-editor"),
    // One alarm only: the reminders come after them, and three push it off the panel.
    pageToolsClock(ClockTab.ALARMS, { pageToolsReminders.copy(alarms = pageToolsReminders.alarms.take(1)) }).copy(id = "tools/clock-random-reminder"),
    pageToolsClock(ClockTab.TIMERS) { pageToolsClockDo(ClockAction.TimerDigit('1'), ClockAction.TimerDigit('3'), ClockAction.TimerDigit('0')) }.copy(id = "tools/clock-timer-keypad"),
    pageToolsClock(ClockTab.TIMERS, { pageToolsTimers() }).copy(id = "tools/clock-timers-running"),
    pageToolsClock(ClockTab.TIMERS) { pageToolsClockDo(ClockAction.PomodoroMode(true)) }.copy(id = "tools/clock-pomodoro"),
    pageToolsClock(ClockTab.STOPWATCH, { ClockData(stopwatch = Stopwatch(accumulatedMs = 254_310, laps = listOf(61_200, 121_890, 183_420, 243_900))) }).copy(id = "tools/clock-stopwatch"),
    // Cities whose working hours meet; with Tokyo and New York both on the list there is no best hour to mark.
    pageToolsClock(ClockTab.PLANNER) { pageToolsClockDo(ClockAction.PlannerBest) }.copy(id = "tools/clock-planner", seed = {
        pageToolsClockSeed(ClockTab.PLANNER, ClockData()) {
            copy(zones = listOf(WorldZone("Europe/London", "London"), WorldZone("Europe/Berlin", "Berlin"), WorldZone("America/New_York", "New York")))
        }
    }),
    pageToolsClock(ClockTab.DATES) { pageToolsClockDo(ClockAction.DatesModeSet(DatesMode.BETWEEN), ClockAction.DateStep(DateField.TO, 42)) }.copy(id = "tools/clock-dates-between"),
    pageToolsClock(ClockTab.DATES, { pageToolsCountdowns() }) { pageToolsClockDo(ClockAction.DatesModeSet(DatesMode.COUNTDOWNS)) }.copy(id = "tools/clock-countdowns"),
    pageToolsClock(ClockTab.HISTORY, { pageToolsRang() }).copy(id = "tools/clock-history"),
    pageToolsTodo().copy(id = "tools/todo-panel"),
    pageToolsTodo("Water the plants") { TodoAction.Edit(it) }.copy(id = "tools/todo-edit"),
    pageToolsTodo("Plan the weekend trip") { TodoAction.Expand(it) }.copy(id = "tools/todo-steps", seed = { pageToolsTripTask() }),
    pageToolsTodo("Plan the weekend trip") { TodoAction.AskAi(it) }.seededWith { pageToolsQuietAi() }.copy(id = "tools/todo-ai"),
    // Dragged taller, from the storage at the top of the list down to the servers.
    pageToolsFiles { pageToolsFile(FileAction.OpenPlaces) }.seededWith { repo.setFullBleedExtraHeightDp(300) }.copy(id = "tools/files-places"),
    KbShot("tools/files-first-time", steps = { pageToolsOpen(PanelMode.FILES, 1000) }),
    pageToolsFiles().seededWith { repo.setFilesGrid(true) }.copy(id = "tools/files-folder"),
    pageToolsFiles { pageToolsFile(FileAction.SearchFocus); type("notes"); pause(1500); settle() }.copy(id = "tools/files-search"),
    pageToolsFiles { pageToolsFile(FileAction.Preview(pageToolsEntry("Notes.txt"))) }.copy(id = "tools/files-preview"),
    pageToolsFiles {
        pageToolsFile(FileAction.Hold(pageToolsEntry("Notes.txt")))
        pageToolsFile(FileAction.Tap(pageToolsEntry("Packing list.txt")))
    }.seededWith { repo.setFullBleedExtraHeightDp(120) }.copy(id = "tools/files-selection"),
    // The card names the whole path, so it is opened from a file at the path a phone has, not this machine's temporary folder.
    pageToolsFiles {
        pageToolsFile(FileAction.Preview(pageToolsEntry("Notes.txt").copy(path = "/storage/emulated/0/Trip/Notes.txt")))
        pageToolsFile(FileAction.Info)
    }.seededWith { pageToolsPhoneVolume() }.copy(id = "tools/files-properties"),
    pageToolsFiles().seededWith { repo.setFilesTwoPanes(true) }.copy(id = "tools/files-two-lists"),
    KbShot("tools/find-replace-match", kind = "multiline", text = "The cat sat by the door. Our cat likes the garden.", steps = {
        pageToolsOpen(PanelMode.FIND_REPLACE, 500)
        type("cat")
        pause(1000)
        settle()
    }),
    KbShot("tools/find-replace-replace", kind = "multiline", text = "The cat sat by the door. Our cat likes the garden.", steps = {
        pageToolsOpen(PanelMode.FIND_REPLACE, 500)
        type("cat")
        pause(500)
        tap("Replace with")
        type("dog")
        pause(500)
        settle()
    }),
    KbShot("tools/find-replace-recent", kind = "multiline", text = "The invoice for the garden tools came today.", seed = { FindHistoryPrefs(context).apply {
        enabled = true
        clear()
        record("garden")
        record("tools")
        record("invoice")
    } }, steps = {
        // The tool's own button reads the history in, and puts the last search back in the field; opened this way it does neither.
        pageToolsOpen(PanelMode.FIND_REPLACE, 500)
        typingState { it.copy(findReplace = it.findReplace?.copy(history = listOf("invoice", "tools", "garden"))) }
    }),
    // Dragged taller, so that all eight tiles are in the picture.
    pageToolsHomePanel { tap("All"); pause(500); settle() }.seededWith { repo.setFullBleedExtraHeightDp(240) }.copy(id = "tools/home-assistant-tiles"),
    pageToolsHomePanel { hold("Reading lamp"); pause(800); settle() }.copy(id = "tools/home-assistant-card"),
)

private fun pageToolsPanels2(): List<KbShot> = listOf(
    KbShot("tools/home-assistant-assist", seed = { pageToolsAssistHome() }, steps = {
        pageToolsOpen(PanelMode.HOME_ASSISTANT, 4000)
        tap("Ask your home…")
        pause(400)
        type("turn off the lights")
        pause(400)
    }),
    KbShot("tools/location-here", seed = {
        pageToolsPosition()
        repo.setLocationLocateOnOpen(true)
    }, steps = {
        pageToolsOpen(PanelMode.LOCATION, 2500)
        pageToolsLocated()
    }),
    KbShot("tools/location-places", seed = { pageToolsPlaces() }, steps = {
        pageToolsOpen(PanelMode.LOCATION, 400)
        tap("Places", substring = true)
        pause(400)
        settle()
    }),
    KbShot("tools/location-found", kind = "multiline", text = "Meet here: https://www.openstreetmap.org/?mlat=48.85837&mlon=2.294481#map=17/48.85837/2.294481", steps = {
        pageToolsOpen(PanelMode.LOCATION, 800)
        tap("Found", substring = true)
        pause(500)
        settle()
    }),
    KbShot("tools/music-id-listening", seed = {
        grant(android.Manifest.permission.RECORD_AUDIO)
        toolsBProvider(ProviderTool.MUSIC, ProviderTypes.AUDD)
        repo.setMusicNowPlayingFirst(false)
    }, steps = {
        pageToolsOpen(PanelMode.MUSIC_ID, 800)
        pageToolsListening()
    }),
    pageToolsSongShown().copy(id = "tools/music-id-result"),
    KbShot("tools/music-id-history", seed = { pageToolsSongs() }, steps = {
        pageToolsOpen(PanelMode.MUSIC_ID, 800)
        tap("History", substring = true)
        pause(500)
        settle()
    }),
    KbShot("tools/notes-shelf", seed = { pageToolsShelf() }, steps = { pageToolsOpen(PanelMode.NOTES, 1000) }),
    KbShot("tools/notes-held-card", seed = { pageToolsShelf() }, steps = {
        pageToolsOpen(PanelMode.NOTES, 1000)
        // The pinned card: the ones under it open their actions behind the box at the bottom.
        longPress("Weekend trip")
        pause(500)
        settle()
    }),
    KbShot("tools/notes-timeline", seed = {
        pageToolsShelf()
        repo.setNotesPanelLayout(NotesPanelLayout.TIMELINE)
    }, steps = { pageToolsOpen(PanelMode.NOTES, 1000) }),
    pageToolsNote("Weekend trip", editor = true) { add(pageToolsTripNote, title = "Weekend trip") }.seededWith { repo.setNotesEditor(NoteEditorKind.RICH) }.copy(id = "tools/notes-rich-editor"),
    pageToolsNote("Weekend trip", editor = true) { add(pageToolsTripNote, title = "Weekend trip") }.seededWith { repo.setNotesEditor(NoteEditorKind.MARKDOWN) }.copy(id = "tools/notes-markdown-editor"),
    pageToolsNote("Weekend trip", then = {
        tap("Fold this section")
        pause(500)
        settle()
    }) { add(pageToolsTripNote, title = "Weekend trip") }.seededWith { repo.setNotesFoldHeadings(true) }.copy(id = "tools/notes-folded"),
    pageToolsNote("Weekend trip") { add(pageToolsTripNote, title = "Weekend trip") }.copy(id = "tools/notes-reading"),
    pageToolsAssisted(summary = false).copy(id = "tools/notes-assistant-heading"),
    pageToolsAssisted(summary = true).copy(id = "tools/notes-assistant-summary"),
    pageToolsNote("Library books") { add(PAGE_TOOLS_LIBRARY, title = "Library books") }.seededWith { repo.updateNotesAssist { pageToolsQuietAssist.copy(highlights = true) } }.copy(id = "tools/notes-assistant-details"),
    pageToolsNote("Library books") { add(PAGE_TOOLS_LIBRARY, title = "Library books") }.seededWith { repo.updateNotesAssist { pageToolsQuietAssist.copy(reminders = true) } }.copy(id = "tools/notes-assistant-reminder"),
    pageToolsNote("Garden meeting") {
        add(PAGE_TOOLS_MEETING, title = "Garden meeting")
        add("Tomatoes, beans and basil. New soil for the garden beds before the seeds go in.", title = "Garden plan")
        add("Order garden seeds, soil and paint for the shed.", title = "Garden shopping")
    }.seededWith { repo.updateNotesAssist { pageToolsQuietAssist.copy(related = true) } }.copy(id = "tools/notes-assistant-related"),
    pageToolsNote("Garden meeting") {
        addTag("Garden")
        addTag("Seeds")
        add("Order seeds for the garden and paint the shed.", title = "Garden shopping", tags = listOf("Garden"))
        add(PAGE_TOOLS_MEETING, title = "Garden meeting")
    }.seededWith { repo.updateNotesAssist { pageToolsQuietAssist.copy(tags = true) } }.copy(id = "tools/notes-assistant-tags"),
    pageToolsNote("Spanish words") { add("casa - house\nperro - dog\nlibro - book\nagua - water\npan - bread\nluz - light", title = "Spanish words") }.seededWith { repo.updateNotesAssist { pageToolsQuietAssist.copy(decks = true) } }.copy(id = "tools/notes-assistant-deck"),
    KbShot("tools/remote-pad", mode = "blank", seed = { pageToolsTelevision() }, steps = {
        pageToolsOpen(PanelMode.REMOTE, 1000)
        pageToolsTelevisionAnswers()
    }),
    KbShot("tools/speed-test-dial", mode = "blank", seed = { repo.setSpeedTestLastResult("") }, steps = { pageToolsOpen(PanelMode.SPEED_TEST, 500) }),
    KbShot("tools/speed-test-card", mode = "chat", seed = { repo.setSpeedTestLastResult(pageToolsSpeedResult().encode()) }, steps = { pageToolsOpen(PanelMode.SPEED_TEST, 2500) }),
    KbShot("tools/browser-start", mode = "chat", seed = {
        pageToolsWebView()
        // With no page visited before, there is nothing between the address bar and the keys.
        pageToolsPagesVisited()
        repo.setBrowserKeepHistory(true)
    }, steps = { pageToolsOpen(PanelMode.BROWSER) }),
    KbShot("tools/browser-history", mode = "chat", seed = {
        pageToolsWebView()
        pageToolsPagesVisited()
        repo.setBrowserKeepHistory(true)
    }, steps = {
        pageToolsOpen(PanelMode.BROWSER)
        // What History in the browser's menu does; the menu is away while the address is being typed.
        pageToolsCallbacks<com.wasimaster.wmkeyboard.ime.browser.BrowserCallbacks>("browserToolDelegate").onAction(
            com.wasimaster.wmkeyboard.ime.browser.BrowserAction.Show(com.wasimaster.wmkeyboard.ime.browser.BrowserFace.HISTORY),
        )
        pause(800)
        settle()
    }),
    pageToolsReplies(listOf(pageToolsTheirs, ReplyEntry("Which day suits you?", fromMe = true, source = ReplySource.CLIPBOARD), ReplyEntry("Friday, around one?", source = ReplySource.CLIPBOARD))).copy(id = "tools/ai-reply-messages", mode = "chat"),
    pageToolsReplies(listOf(pageToolsTheirs)).copy(id = "tools/ai-reply-tones", mode = "chat"),
    pageToolsReplies(listOf(pageToolsTheirs), listOf("Friday works for me. Where shall we meet?", "Sorry, Friday is full. How about Monday?", "Yes! One o'clock?")).copy(id = "tools/ai-reply-drafts", mode = "chat"),
    KbShot("tools/custom-buttons-toolbar", seed = {
        pageToolsButtons()
        repo.setToolbarTools(toolKeysOf(ToolbarTool.CLIPBOARD, ToolbarTool.EMOJI))
        for (id in listOf("c1", "c2", "c4")) repo.setCustomButtonOnToolbar(id, true)
    }, steps = {
        pause(800)
        settle()
    }),
)

private fun pageToolsPanels3(): List<KbShot> = listOf(
    // The Location tool off, here and for the stamp: its "Add the place as text" lies over the photo.
    pageToolsPhotoShot().seededWith {
        repo.setToolEnabled(ToolbarTool.LOCATION, false)
        // Retake is offered only when the camera may be used.
        grant(android.Manifest.permission.CAMERA)
    }.copy(id = "tools/camera-confirm", mode = "chat"),
    KbShot("tools/handwriting-panel-writing", mode = "chat", steps = { pageToolsInk() }),
    KbShot("tools/translate-panel", mode = "chat", seed = { repo.setTranslateTargetLang("es") }, steps = { pageToolsTranslated() }),
    KbShot("tools/voice-undo", seed = {
        grant(android.Manifest.permission.RECORD_AUDIO)
        repo.setVoiceContinuous(false)
    }, steps = {
        panel(PanelMode.VOICE)
        speech { triggerOnReadyForSpeech(Bundle()) }
        speech { triggerOnResults(pageToolsHeard("see you at the station")) }
        settle()
    }),
    KbShot("tools/voice-offline-model-chip", seed = { grant(android.Manifest.permission.RECORD_AUDIO) }, steps = {
        panel(PanelMode.VOICE)
        pause(500)
        typingState { it.copy(voice = it.voice.copy(modelState = VoiceModelState.DOWNLOADABLE)) }
    }),
    KbShot("tools/ocr-result-chips", kind = "multiline", seed = { pageToolsSignReader() }, steps = { pageToolsReadSign() }),
    pageToolsGallery(GalleryTapAction.SELECT) { repeat(2) { tap("Photo") }; pause(500); settle() }.copy(id = "tools/gallery-grid", mode = "chat"),
    pageToolsGallery(GalleryTapAction.OPEN) {
        // A photo with an edit is drawn by the app itself; one without goes to the image loader, which reads no content address here.
        pageToolsGalleryDo(
            GalleryAction.OpenEditor(101L),
            GalleryAction.EditCommit(com.wasimaster.wmkeyboard.core.media.gallery.edit.PhotoEdit(straighten = 0.5f)),
            GalleryAction.CloseEditor,
        )
        val photos = pageToolsCallbacks<GalleryCallbacks>("galleryToolDelegate").state.value.items
        pageToolsGalleryDo(GalleryAction.Toggle(photos.first { it.id == 104L }), GalleryAction.OpenViewer(photos.indexOfFirst { it.id == 101L }))
    }.copy(id = "tools/gallery-viewer", mode = "chat"),
    pageToolsGallery(GalleryTapAction.OPEN) { pageToolsGalleryDo(GalleryAction.OpenEditor(101L), GalleryAction.Tool(EditorTool.DRAW)) }.copy(id = "tools/gallery-editor", mode = "chat"),
    pageToolsKde { service.onKdeAction(KdeAction.SetTab(KdeTab.INPUT)); settle() }.copy(id = "tools/kde-connect-input"),
    pageToolsTray().copy(id = "tools/send-compose"),
    pageToolsTray {
        pageToolsSend(SendAction.SetMode(SendMode.NEARBY))
        pageToolsComputers(pageToolsOfficePc, pageToolsLaptop)
        pageToolsRadar()
        pageToolsComputers(pageToolsOfficePc, pageToolsLaptop)
    }.seededWith {
        repo.setKdeEnabled(true)
        repo.updateSend { it.copy(nearby = true) }
        // The radar's sweep never ends, and a render that waits for quiet never got past it.
        repo.setReduceMotion(true)
    }.copy(id = "tools/send-nearby"),
    pageToolsDictating({
        repo.setVoiceUiMode(VoiceBarSettings.MODE_STRIP)
        repo.setVoiceTypingMode(VoiceBarSettings.TYPING_INTERACTIVE)
    }).copy(id = "tools/voice-mic-chip"),
    pageToolsDictating { typingState { it.copy(panel = PanelMode.NONE, voice = it.voice.copy(strip = false, bar = true, barInline = true)) } }.copy(id = "tools/voice-collapsed-bar", mode = "chat"),
    KbShot("tools/ai-hold-menu", seed = {
        pageToolsQuietAi()
        repo.setToolbarTools(toolKeysOf(ToolbarTool.AI, ToolbarTool.CLIPBOARD, ToolbarTool.EMOJI))
        repo.setAiHoldPicksAction(true)
    }, steps = {
        holdDescription("AI")
        // The menu opens as the finger lifts.
        keysNode("AI").performTouchInput { up() }
        settle()
    }),
    pageToolsChat("Are there night trains in winter?") { pageToolsReply("Yes. From 12 December the night train runs every Friday and Saturday, and leaves at 23:10.", listOf(pageToolsSearchStep("winter timetable night train"), pageToolsFetchStep)) }.copy(id = "tools/ai-lookup-steps"),
    KbShot("tools/ai-strip-suggestion", seed = {
        pageToolsAi("about ten minutes")
        repo.setAiStripSuggest(true)
        repo.setAiStripSuggestDisplay(AiSuggestDisplay.STRIP)
    }, steps = {
        pause(500)
        type("i will be there in ")
        // Until the field says where its caret is, the strip rests behind the toolbar.
        typingEcho()
        pause(2500)
        settle()
        // Said again by hand: the clocks here run ahead, and the request gives up before the server answers.
        typingState { it.copy(suggestions = listOf("the", "a", "my"), aiSuggest = "about ten minutes") }
    }),
    pageToolsChat("How do I repot a plant?") { pageToolsReply("## Repotting a plant\n\n1. **Water it** an hour before.\n2. Ease it out and loosen the roots.\n3. Set it in a pot **one size up**.\n4. Fill with new soil and water again.") }.copy(id = "tools/ai-chat-formatted"),
    pageToolsChat("How do I repot a plant?") { pageToolsReply("Water it first, then move it to a pot one size up with new soil.") }.pageToolsThen {
        service.onAiChatAction(AiChatAction.FocusComposer)
        settle()
        type("which soil is best")
        settle()
    }.copy(id = "tools/ai-chat-composer"),
    pageToolsChat("How do I repot a plant?") { pageToolsReply("Water it first, then move it to a pot one size up with new soil.") }.pageToolsThen {
        service.onAiChatAction(AiChatAction.ToggleAttachMenu)
        settle()
    }.copy(id = "tools/ai-chat-attach-menu"),
    pageToolsChat("How do I repot a plant?") { pageToolsReply("Water it first, then move it to a pot one size up with new soil.") }.pageToolsThen {
        service.onAiChatAction(AiChatAction.ToggleOptions)
        settle()
    }.copy(id = "tools/ai-chat-modes"),
    pageToolsChat("Which heater is best for a small room?") { pageToolsReply("An oil-filled radiator suits a small room best: it holds its heat and makes no noise.", listOf(AiToolActivity(tool = AiTools.RESEARCH_PLAN, output = pageToolsPlanQuestions.take(4).joinToString("\n") { "[x] $it" }))) }.copy(id = "tools/ai-research-plan"),
    pageToolsChat("How do I repot a plant?") { pageToolsReply("Water it first, then move it to a pot one size up with new soil.", followUps = listOf("Which soil is best?", "When should I do it?", "Does it need sun after?")) }.copy(id = "tools/ai-chat-next-questions"),
    KbShot("tools/app-launcher-hold-menu", seed = {
        pageToolsApps()
        // Room for the menu down to the folder; it is drawn inside the panel.
        repo.setFullBleedExtraHeightDp(200)
    }, steps = {
        pageToolsOpen(PanelMode.APP_LAUNCHER, 1000)
        drag("Messages", 0f, 0f, holdMillis = 700)
    }),
    KbShot("tools/app-launcher-folder", seed = {
        pageToolsApps()
        repo.updateLauncherFolders { listOf(LauncherFolder("a1", "Travel", listOf("com.example.maps", "com.example.wallet"))) }
    }, steps = { pageToolsOpen(PanelMode.APP_LAUNCHER, 1000) }),
    KbShot("tools/app-launcher-app-page", seed = {
        pageToolsApps()
        repo.setLauncherActivityDrilldown(true)
        repo.setLauncherShowNonExported(true)
        // All five screens in view, the two dimmed ones being the last.
        repo.setFullBleedExtraHeightDp(120)
    }, steps = {
        pageToolsOpen(PanelMode.APP_LAUNCHER, 1000)
        typingState { it.copy(launcherDetail = LauncherDetailUi(pageToolsMessages, pageToolsScreens, loading = false)) }
    }),
    pageToolsCalendarPanel { tap("Team call"); pause(500); settle() }.seededWith { pageToolsWholeEvents() }.copy(id = "tools/calendar-event-card"),
    pageToolsCalendarPanel().seededWith {
        repo.setCalendarHolidayCountry("US")
        repo.setCalendarMonthHolidays(true)
        repo.setCalendarHolidays(true)
    }.copy(id = "tools/calendar-holidays"),
    pageToolsCalendarPanel {
        val zone = java.util.TimeZone.getDefault()
        val tomorrow = com.wasimaster.wmkeyboard.core.tools.calendar.EventDate.of(System.currentTimeMillis(), zone).plusDays(1)
        pageToolsCallbacks<com.wasimaster.wmkeyboard.ime.calendar.CalendarCallbacks>("calendarToolDelegate")
            .onAction(com.wasimaster.wmkeyboard.ime.calendar.CalendarAction.SelectDay(tomorrow))
        pause(500)
        // The day view has the room for a whole time and the weather beside it.
        tap("Day")
        pause(2500)
        settle()
    }.seededWith {
        pageToolsTomorrow()
        pageToolsForecast()
        repo.setCalendarWeatherOnEvents(true)
    }.copy(id = "tools/calendar-event-weather"),
    pageToolsCalendarPanel {
        tap("Team call")
        tap("Invite online")
        pause(800)
        settle()
    }.seededWith { pageToolsWholeEvents(); repo.updateInvites { it.copy(pretixUrl = "https://tickets.example.com", pretixOrganizer = "garden-club", pretixToken = "docs") } }.copy(id = "tools/calendar-invite"),
)

private fun pageToolsPanels4(): List<KbShot> = listOf(
    pageToolsCalendarPanel { tap("Agenda"); pause(500); settle() }.copy(id = "tools/calendar-agenda"),
    pageToolsCalendarPanel { tap("Day"); pause(500); settle() }.copy(id = "tools/calendar-day"),
    pageToolsCalendarPanel { tap("New event"); pause(500); type("garden lunch"); settle() }.copy(id = "tools/calendar-new-event"),
    // The default reminder is on the event already, so its chip names it.
    // The choices open under the chips, below the part of the panel in view.
    pageToolsNewEvent {
        tap("10 minutes before")
        rule.bringIntoView(rule.onAllNodesWithText("7 days before").onLast())
    }.copy(id = "tools/calendar-reminders"),
    pageToolsNewEvent {
        tap("Doesn't repeat")
        rule.bringIntoView(rule.onAllNodesWithText("More options").onLast())
    }.copy(id = "tools/calendar-repeat"),
    pageToolsNewEvent {
        tap("Add guest")
        // The chip unfolds the guest list, whose own button of the same name opens the box.
        val add = rule.onAllNodesWithText("Add guest").onLast()
        rule.bringIntoView(add)
        add.performClick()
    }.copy(id = "tools/calendar-guests"),
    KbShot("tools/camera-stamp", mode = "chat", seed = { repo.setToolEnabled(ToolbarTool.LOCATION, false) }, steps = { pageToolsPhoto(::pageToolsStamped) }),
    pageToolsClipboard { service.onClipboardKeysToggle(); pause(500); settle() }.copy(id = "tools/clipboard-with-keys"),
    pageToolsClipboard().seededWith { repo.setClipboardView(ClipboardView.LIST) }.copy(id = "tools/clipboard-list"),
    pageToolsClipboard().seededWith {
        repo.setClipboardView(ClipboardView.LIST)
        repo.setClipboardShowNumbers(true)
    }.copy(id = "tools/clipboard-numbers"),
    pageToolsClipboard().seededWith { repo.setClipboardPinnedTabs(true); pageToolsTaggedClips() }.copy(id = "tools/clipboard-pinned-tabs"),
    pageToolsClipboard { service.onClipEditStart(pageToolsClip("Meeting")); pause(500); settle() }.copy(id = "tools/clipboard-edit"),
    pageToolsClipboard().seededWith { pageToolsTaggedClips() }.copy(id = "tools/clipboard-tags"),
    pageToolsClipboard().seededWith { repo.setClipboardPinnedFolders(true); pageToolsTaggedClips() }.copy(id = "tools/clipboard-folders"),
    pageToolsClipboard { hold(PAGE_TOOLS_ERRAND); tap("Select"); pause(400); settle() }.copy(id = "tools/clipboard-select"),
    pageToolsClipboard {
        service.onClipCombineStart(listOf(pageToolsClip("Meeting").id, pageToolsClip("Pick up").id))
        pause(500)
        settle()
    }.copy(id = "tools/clipboard-combine"),
    pageToolsClipboard { tap("Clipboard, switch clipboard") }.seededWith {
        repo.addNamedClipboard("Work", "work")
        repo.addNamedClipboard("Recipes", "recipes")
    }.copy(id = "tools/clipboard-named"),
    pageToolsClipboard {
        service.onClipboardSearchToggle()
        settle()
        type("meeting")
        pause(500)
        settle()
    }.seededWith { repo.setClipboardSearch(true) }.copy(id = "tools/clipboard-search"),
    pageToolsClipboard {
        tap("Filter and sort the clips")
        pause(400)
        settle()
    }.seededWith { repo.setClipboardSearch(true) }.copy(id = "tools/clipboard-filters"),
    pageToolsClipboard {
        service.onClipboardSearchToggle()
        settle()
        type("^https")
        pause(500)
        settle()
    }.seededWith {
        repo.setClipboardSearch(true)
        repo.setClipboardSearchRegex(true)
    }.copy(id = "tools/clipboard-regex"),
    pageToolsClipboard().seededWith { pageToolsHiddenClip() }.copy(id = "tools/clipboard-hidden-clip"),
    pageToolsGallery(GalleryTapAction.SELECT) { tap("Recents"); pause(500); settle() }.copy(id = "tools/gallery-albums", mode = "chat"),
    KbShot("tools/gallery-immich", mode = "chat", seed = {
        photoLibrary()
        pageToolsImmich()
    }, steps = {
        pageToolsOpen(PanelMode.GALLERY, 2500)
        // What a tap on Immich in the album list does; it is below the phone's own albums there.
        val albums = pageToolsCallbacks<GalleryCallbacks>("galleryToolDelegate").state.value.albums
        pageToolsGalleryDo(GalleryAction.OpenAlbum(albums.first { it.kind == com.wasimaster.wmkeyboard.core.media.gallery.AlbumKind.IMMICH }))
    }),
    KbShot("tools/handwriting-full-screen", mode = "chat", steps = {
        pageToolsInk(emptyList())
        typingState { it.copy(handwriting = it.handwriting.copy(fullScreen = true, strokes = pageToolsHello)) }
    }),
    pageToolsKde(pageToolsLaptop).copy(id = "tools/kde-connect-devices"),
    pageToolsKde {
        service.onKdeAction(KdeAction.SetTab(KdeTab.MEDIA))
        settle()
        pageToolsComputers(pageToolsPlayingPc())
    }.copy(id = "tools/kde-connect-media"),
    pageToolsKde { service.onKdeAction(KdeAction.SetTab(KdeTab.SEND)); settle() }.copy(id = "tools/kde-connect-send"),
    pageToolsKde { service.onKdeAction(KdeAction.SetTab(KdeTab.SLIDES)); settle() }.copy(id = "tools/kde-connect-slides"),
    pageToolsKde(pageToolsOfficePc.copy(accepts = pageToolsOfficePc.accepts + KdeTypes.FINDMYPHONE_REQUEST + KdeTypes.LOCK_REQUEST)) {
        service.onKdeAction(KdeAction.SetTab(KdeTab.DEVICE))
        settle()
    }.copy(id = "tools/kde-connect-device"),
    KbShot("tools/overview-pills", seed = { repo.setToolboxLayout(ToolboxLayout.PILLS); repo.setToolboxHintDismissed(true) }, steps = { pageToolsOpen(PanelMode.TOOLBOX, 500) }),
)

private fun pageToolsPanels5(): List<KbShot> = listOf(
    KbShot("tools/overview-pages", seed = { repo.setToolboxPaginate(true); repo.setToolboxHintDismissed(true) }, steps = { pageToolsOpen(PanelMode.TOOLBOX, 500) }),
    KbShot("tools/overview-folder", seed = { pageToolsWritingFolder() }, steps = { pageToolsOpen(PanelMode.TOOLBOX, 500) }),
    KbShot("tools/overview-folder-open", seed = { pageToolsWritingFolder() }, steps = {
        pageToolsOpen(PanelMode.TOOLBOX, 500)
        // Read out with the number of tools in it.
        tap("Writing, folder", substring = true)
        pause(500)
        settle()
    }),
    KbShot("tools/overview-search", steps = {
        pageToolsOpen(PanelMode.TOOLBOX, 500)
        service.onToolboxSearchToggle()
        settle()
        type("note")
        pause(400)
        settle()
    }),
    KbShot("tools/overview-status-icons", seed = { pageToolsClockSeed(ClockTab.TIMERS, pageToolsTimers()) }, steps = { pause(1200); settle() }),
    KbShot("tools/search-wikipedia-full", seed = { pageToolsAi() }, steps = {
        panel(PanelMode.WIKIPEDIA)
        type("kotlin")
        key(Key(label = "", action = KeyAction.Enter))
        pause(1500)
        settle()
        tap("Kotlin (programming language)")
        pause(1000)
        settle()
        tap("Full article")
        pause(1000)
        settle()
        typingState { state ->
            val article = requireNotNull(state.wiki as? com.wasimaster.wmkeyboard.ime.WikiUi.Article) { "the article never opened" }
            state.copy(wiki = article.copy(fullText = PAGE_TOOLS_ARTICLE, loadingExtra = false))
        }
    }),
    KbShot("tools/send-history", mode = "chat", seed = { pageToolsSentFiles() }, steps = {
        pageToolsOpen(PanelMode.SEND_FILES)
        tap("History")
        pause(800)
        settle()
    }),
    KbShot("tools/send-receive", mode = "chat", steps = { pageToolsOpen(PanelMode.SEND_FILES); tap("Receive"); pause(800); settle() }),
    KbShot("tools/send-servers", mode = "chat", steps = {
        pageToolsOpen(PanelMode.SEND_FILES)
        pageToolsSend(SendAction.OpenSheet(SendSheet.INSTANCES))
    }),
    KbShot("tools/snippets-folders", seed = { pageToolsSnippetShelf() }, steps = { pageToolsOpen(PanelMode.SNIPPETS, 500) }),
    KbShot("tools/snippets-expansion-chips", seed = {
        pageToolsSnippetOfThree()
        repo.setSnippetMultiExpand(MultiExpandMode.CHIPS_ONLY)
    }, steps = {
        pause(1000)
        type("sig")
        pause(1000)
        settle()
    }),
    // QWERTY brings a number layer of its own, which the numpad draws in place of the pad this setting turns over.
    KbShot("tools/text-editing-numpad-calculator", seed = {
        repo.setNumpadCalculatorLayout(true)
        repo.setEnabledLayoutIds(listOf("builtin_azerty"))
    }, steps = { pageToolsOpen(PanelMode.NUMPAD, 500) }),
    KbShot("tools/trackpad-mouse", seed = {
        repo.setTrackpadMouseEnabled(true)
        repo.setTrackpadMouseMode(true)
        ClockEngine.update(context) { ClockData() }
        pageToolsMouseService()
    }, steps = {
        // Mouse mode is offered only with room for a pointer over the board, which no window here ever measures.
        WMKeyboardService::class.java.getDeclaredField("boardTopInWindow").apply { isAccessible = true }.setInt(service, 1200)
        pageToolsOpen(PanelMode.TRACKPAD, 500)
    }),
    KbShot("tools/translate-small-panel", mode = "chat", seed = {
        repo.setTranslateTargetLang("es")
        repo.setTranslateSmallPanel(true)
    }, steps = { pageToolsTranslated(typing = true) }),
    KbShot("tools/translate-languages", seed = { repo.setTranslateEngine(TranslateEngine.ON_DEVICE) }, steps = {
        pageToolsTranslated(asked = "", answer = "")
        typingState { it.copy(translate = it.translate.copy(models = listOf("es", "ja", "sv").associateWith { OfflineModelState.Downloaded })) }
        tap("Select the language")
        pause(500)
        settle()
    }),
    KbShot("tools/calculator-scientific", seed = { repo.setCalcOpenOn(CalcPage.SCIENTIFIC) }, steps = { pageToolsOpen(PanelMode.CALCULATOR, 500) }),
    KbShot("tools/calculator-paper", seed = {
        repo.setCalcPaper(true)
        repo.setCalcOpenOn(CalcPage.SCIENTIFIC)
    }, steps = {
        pageToolsOpen(PanelMode.CALCULATOR, 500)
        typingState { it.copy(calcExpression = "(3+4)/5+2^3") }
    }),
    KbShot("tools/calculator-constants", seed = { repo.setCalcOpenOn(CalcPage.CONSTANTS) }, steps = { pageToolsOpen(PanelMode.CALCULATOR, 500) }),
    KbShot("tools/calculator-formulas", seed = { repo.setCalcOpenOn(CalcPage.FORMULAS) }, steps = { pageToolsOpen(PanelMode.CALCULATOR, 500) }),
    KbShot("tools/calculator-graph", seed = { repo.setCalcOpenOn(CalcPage.GRAPH) }, steps = { pageToolsOpen(PanelMode.CALCULATOR, 800) }),
    KbShot("tools/calculator-elements", seed = { repo.setCalcOpenOn(CalcPage.ELEMENTS) }, steps = { pageToolsOpen(PanelMode.CALCULATOR, 500) }),
    KbShot("tools/calculator-element", seed = { repo.setCalcOpenOn(CalcPage.ELEMENTS) }, steps = {
        pageToolsOpen(PanelMode.CALCULATOR, 500)
        // A cell is read out as "Iron, 26, Transition metal", its symbol left to the eye.
        tap("Iron, 26", substring = true)
        pause(500)
        settle()
    }),
    KbShot("tools/symbols-relatives", steps = { pageToolsOpen(PanelMode.SYMBOLS, 500); tap("Arrows"); pause(400); hold("→") }),
    KbShot("tools/password-passphrase", seed = { repo.setPwPassphraseMode(true) }, steps = { pageToolsOpen(PanelMode.PASSWORD_GEN, 500) }),
    KbShot("tools/text-repeat-stairs", kind = "multiline", text = "ha", seed = {
        repo.setTextRepeatMode(TextRepeat.Mode.STAIRS)
        repo.setTextRepeatSeparator(TextRepeat.Separator.NEWLINE)
    }, steps = { pageToolsOpen(PanelMode.TEXT_REPEAT, 500) }),
    KbShot("tools/vocabulary-nudge", seed = { pageToolsWords() }, steps = { pause(1000); type("i hate "); pause(1500); settle() }),
    KbShot("tools/vocabulary-review", seed = { pageToolsWords(pageToolsStudyWords) }, steps = {
        pageToolsOpen(PanelMode.VOCABULARY, 1000)
        tap("Review")
        pause(500)
        settle()
    }),
    KbShot("tools/wm-chroma-missing", steps = { pageToolsOpen(PanelMode.WM_CHROMA, 800) }),
    pageToolsDictating({ repo.setVoiceUiMode(VoiceBarSettings.MODE_STRIP) }).copy(id = "tools/voice-compact-bar"),
    KbShot("tools/voice-hold-modes", seed = {
        repo.setToolbarTools(toolKeysOf(ToolbarTool.CLIPBOARD, ToolbarTool.EMOJI, ToolbarTool.VOICE, ToolbarTool.TRANSLATE))
        // The compact bar leaves the keys up, which is what gives the hold more than one mode to offer.
        repo.setVoiceUiMode(VoiceBarSettings.MODE_STRIP)
    }, steps = {
        holdDescription("Voice")
        // The menu opens as the finger lifts.
        rule.onAllNodesWithContentDescription("Voice", substring = true).onFirst().performTouchInput { up() }
        settle()
    }),
)

private fun pageToolsScreens1(): List<Shot> = listOf(
    Shot("addons/add-repository-dialog", "", freezeClock = true, launch = { link("wmkeyboard://repo?url=github.com/wasi-master/wmkeyboard-addon-repository") }),
    Shot("addons/update-chip-catalogue", "addon_repo/$PAGE_TOOLS_ADDON_ROUTE_ARG", seed = { pageToolsOldMidnight() }),
    Shot("addons/detail-page-actions", "addon/$PAGE_TOOLS_ADDON_ROUTE_ARG/midnight", seed = { pageToolsOldMidnight() }),
    Shot("addons/community-share-theme", "themes", seed = { theme("aurora") }, steps = { tapIcon("Share Aurora with everyone") }),
    Shot("addons/community-share-snippets", "expander", seed = {
        pageToolsEverything()
        pageToolsSnippets("Address" to "42 Example Street", "Sign-off" to "Best wishes,\nSam")
    }, steps = {
        scrollTo("Export")
        tap("Export")
        tap("Share with everyone")
    }),
    Shot("addons/plugins-switch", "plugins", setting = "plugins_allow_title", seed = pageToolsDeep),
    Shot("addons/repository-options", "addons", setting = "addon_auto_refresh_title", seed = pageToolsDeep),
    Shot("addons/github-token", "addons", setting = "import_link_token_title", seed = pageToolsDeep),
    Shot("reference/settings/extensions-list", "extensions"),
    Shot("reference/settings/extension-page", "extension/SCANNERS"),
    Shot("reference/settings/extensions-tool-usage", "tool_dashboard", setting = "tool_dashboard_tools_group", seed = {
        val now = System.currentTimeMillis()
        val file = java.io.File(context.filesDir, com.wasimaster.wmkeyboard.ime.ToolUsage.FILE_PATH)
        file.parentFile?.mkdirs()
        file.writeText(
            """{"recents":["CAMERA","CLIPBOARD","TRANSLATE"],"counts":{"CAMERA":4,"CLIPBOARD":61,"TRANSLATE":17},""" +
                """"lastUsed":{"CAMERA":${now - 600_000},"CLIPBOARD":${now - 5_400_000},"TRANSLATE":${now - 90_000_000}}}""",
        )
    }),
    Shot("reference/settings/floating-button-overview", "floating_button", seed = { pageToolsFloatingButton() }),
    Shot("reference/settings/floating-button-gesture", "floating_button", seed = { pageToolsFloatingButton() }, steps = {
        scrollTo("Tap")
        tap("Tap")
    }),
    Shot("reference/settings/floating-button-flicks", "floating_button", setting = "floating_button_flick_up_title", seed = {
        pageToolsEverything()
        pageToolsFloatingButton()
        repo.setFloatingButtonDocked(true)
        repo.setFloatingButtonFlick(FlickDirection.UP, FloatingAction.Tool(ToolbarTool.CLIPBOARD))
    }),
    Shot("reference/settings/floating-button-while-open", "floating_button", setting = "floating_button_tap_typing_title", seed = {
        pageToolsEverything()
        pageToolsFloatingButton()
        repo.setFloatingButtonWhileTyping(true)
    }),
    Shot("reference/settings/floating-button-menu", "floating_button", setting = "floating_button_menu_group", seed = {
        pageToolsEverything()
        pageToolsFloatingButton()
        repo.setFloatingButtonMenu(listOf(FloatingAction.Keyboard, FloatingAction.AskAi, FloatingAction.Tool(ToolbarTool.NOTES)))
    }),
    Shot("reference/settings/floating-button-category", "floating_button", setting = "floating_button_menu_group", seed = {
        pageToolsEverything()
        pageToolsFloatingButton()
        pageToolsWritingCategory()
    }),
    Shot("reference/settings/floating-button-shape", "floating_button", setting = "floating_button_shape_title", seed = {
        pageToolsEverything()
        pageToolsFloatingButton()
        repo.setFloatingButtonShape(FloatingButtonShape.HEXAGON)
    }),
    Shot("reference/settings/floating-button-pill", "floating_button", setting = "floating_button_pill_title", seed = {
        pageToolsEverything()
        pageToolsFloatingButton()
        repo.setFloatingButtonPill(true)
    }),
    Shot("reference/settings/floating-button-behaviour", "floating_button", setting = "floating_button_while_typing_title", seed = {
        pageToolsEverything()
        pageToolsFloatingButton()
    }),
    Shot("reference/settings/servers-note", "servers"),
    Shot("tools/clock-app", "clock", seed = { pageToolsClockSeed(ClockTab.ALARMS, pageToolsAlarms) }),
    Shot("tools/clock-own-formats", "tool/CLOCK", setting = "clock_own_formats_title", seed = {
        pageToolsEverything()
        ClockPrefs.update(context) { ClockConfig(zones = pageToolsCities, hour24 = false, customFormats = listOf("{city}: {time}")) }
    }, steps = {
        tap("Your own formats")
        // The list opens over the row, so the row's ring goes.
        (this as SettingsSteps).ring = null
    }),
    Shot("tools/clock-options", "tool/CLOCK", setting = "clock_hour_format_title", seed = pageToolsDeep),
    Shot("tools/todo-app", "todo", seed = { pageToolsTasks() }),
    Shot("tools/todo-reminders-setting", "tool/TODO", setting = "tooldetail_todo_keep_reminders_title", seed = pageToolsDeep),
    Shot("tools/todo-sync-setting", "tool/TODO", setting = "tooldetail_todo_sync_title", seed = pageToolsDeep),
    Shot("tools/files-servers", "files/servers", steps = { tap("Add a server or cloud") }),
    Shot("tools/files-recycle-bin-setting", "tool/FILES", setting = "files_tool_recycle_bin_title", seed = {
        pageToolsEverything()
        repo.setFilesRecycleBin(FilesRecycleBin.MONTH)
    }),
    Shot("tools/find-replace-setting", "tool/FIND_REPLACE", setting = "tooldetail_find_history_title", seed = pageToolsDeep),
)

private fun pageToolsScreens2(): List<Shot> = listOf(
    Shot("tools/home-assistant-add", "tool/HOME_ASSISTANT", steps = { tap("Add a provider") }),
    Shot("tools/home-assistant-favourites", "homeassistant/entities", seed = { pageToolsHome(*pageToolsFavourites) }, steps = { settle() }),
    Shot("tools/home-assistant-options", "tool/HOME_ASSISTANT", setting = "ha_open_on_title", seed = {
        pageToolsEverything()
        pageToolsHome(*pageToolsFavourites)
    }),
    Shot("tools/location-options", "tool/LOCATION", setting = "location_format_title", seed = pageToolsDeep),
    Shot("tools/look-up-card", "", seed = { fakeWeb() }, launch = { pageToolsLookUp("serendipity") }),
    Shot("tools/look-up-style", "tool/DICTIONARY", setting = "lookup_settings_style_title", seed = pageToolsDeep),
    Shot("tools/look-up-anki", "tool/DICTIONARY", setting = "lookup_settings_anki_title", seed = pageToolsDeep),
    Shot("tools/look-up-options", "tool/DICTIONARY", setting = "lookup_settings_group", seed = pageToolsDeep),
    Shot("tools/music-id-recognisers", "tool/MUSIC_ID", setting = "music_providers_title", seed = pageToolsDeep),
    Shot("tools/music-id-options", "tool/MUSIC_ID", setting = "music_text_format_title", seed = pageToolsDeep),
    Shot("tools/notes-app-list", "notes", seed = { pageToolsShelf() }),
    Shot("tools/notes-app-editor", "notes", freezeClock = true, steps = { tap("Weekend trip", substring = true) }, seed = {
        pageToolsNotes { add(pageToolsTripNote, title = "Weekend trip") }
        repo.setNotesEditor(NoteEditorKind.RICH)
    }),
    Shot("tools/notes-trash", "notes/trash", seed = { pageToolsShelf() }),
    Shot("tools/notes-assistant-switch", "tool/NOTES", setting = "tooldetail_notes_assist_title", seed = {
        pageToolsEverything()
        repo.updateNotesAssist { it.copy(enabled = true) }
    }),
    Shot("tools/notes-export", "notes", setting = "notes_export_all_action", seed = { pageToolsEverything(); pageToolsShelf() }),
    Shot("tools/notes-assistant-parts", "tool/NOTES", setting = "tooldetail_notes_assist_headings_title", seed = {
        pageToolsEverything()
        repo.updateNotesAssist { it.copy(enabled = true) }
    }),
    Shot("tools/provider-list", "tool/TRANSLATE", setting = "providers_group_title", seed = pageToolsDeep),
    Shot("tools/provider-add", "tool/TRANSLATE", steps = { tap("Add a provider") }),
    Shot("tools/provider-screen", "provider/translate/deepl", seed = { toolsBProvider(ProviderTool.TRANSLATE, ProviderTypes.DEEPL) }),
    Shot("tools/provider-usage", "provider/ai/anthropic", seed = { pageToolsTwoProviders() }),
    Shot("tools/provider-credits", "provider_credits", seed = { pageToolsTwoProviders() }),
    Shot("tools/provider-search", "search", steps = { type("DeepL") }),
    Shot("tools/read-back-kokoro", "tool/READ_BACK", setting = "speech_kokoro_group", seed = { pageToolsEverything(); pageToolsShips(SherpaNative) }),
    Shot("tools/read-back-offline-voices", "tool/READ_BACK", setting = "speech_voices_group", seed = {
        pageToolsEverything()
        pageToolsShips(SherpaNative)
        repo.setEnabledLayoutIds(listOf("builtin_qwerty", "asset_bn_unijoy"))
    }),
    Shot("tools/remote-page", "tool/REMOTE", seed = { pageToolsTelevision() }, steps = { scrollTo("Your remotes") }),
    Shot("tools/remote-find", "tool/REMOTE", setting = "tooldetail_remote_find_title", seed = { pageToolsEverything(); pageToolsTelevision() }),
    Shot("tools/speed-test-servers", "tool/SPEED_TEST", setting = "tooldetail_speed_servers_group", seed = pageToolsDeep),
    Shot("tools/speed-test-options", "tool/SPEED_TEST", setting = "tooldetail_speed_duration_title", seed = pageToolsDeep),
    Shot("tools/browser-options", "tool/BROWSER", setting = "tooldetail_browser_tall_title", seed = pageToolsDeep),
    Shot("tools/browser-clear-data", "tool/BROWSER", setting = "tooldetail_browser_clear_data_title", seed = pageToolsDeep),
)

private fun pageToolsScreens3(): List<Shot> = listOf(
    Shot("tools/ai-memory-screen", "ai_memory", seed = {
        pageToolsMemories("Lives near a lake", "Is learning Spanish", "Prefers short answers")
        repo.setAiMemoryEnabled(true)
    }),
    Shot("tools/ai-reply-tone-list", "ai_reply_tones"),
    Shot("tools/ai-reply-options", "tool/AI_REPLY", setting = "toolai_reply_count_title", seed = pageToolsDeep),
    Shot("tools/custom-buttons-list", "custom_buttons", seed = { pageToolsButtons() }),
    Shot("tools/custom-buttons-kinds", "custom_buttons", setting = "custombuttons_add_shortcut_title", seed = pageToolsDeep),
    Shot("tools/custom-buttons-switches", "custom_buttons", steps = { tap("Setting switch") }),
    Shot("tools/custom-buttons-pages", "custom_buttons", steps = { tap("Settings page") }),
    Shot("tools/custom-buttons-text", "custom_buttons", freezeClock = true, steps = { tap("Type text") }),
    Shot("tools/custom-buttons-password", "custom_buttons", freezeClock = true, steps = { tap("Generated password") }),
    Shot("tools/ai-home-page", "ai"),
    Shot("tools/ai-usage", "provider/ai/anthropic", setting = "providers_usage_title", seed = { pageToolsEverything(); pageToolsTwoProviders() }),
    Shot("tools/ai-describe-pictures", "tool/AI", setting = "toolai_ai_picture_describer_title", seed = {
        pageToolsEverything()
        pageToolsTwoProviders()
    }),
    Shot("tools/ai-actions-list", "ai_actions"),
    Shot("tools/ai-action-editor", "ai_action_edit/${BuiltInAiActions.CUSTOM_PREFIX}haiku", freezeClock = true, seed = { pageToolsHaiku() }),
    Shot("tools/ai-lookups-settings", "tool/AI", setting = "toolai_ai_tool_search_title", seed = { pageToolsEverything(); pageToolsAi() }),
    Shot("tools/ai-keyboard-tools", "ai_tools"),
    Shot("tools/ai-calendar-tool", "ai_tools", setting = "toolai_ai_builtin_calendar_mode_title", seed = pageToolsDeep),
    Shot("tools/ai-mcp-servers", "ai_mcp", seed = { pageToolsMcp() }),
    Shot("tools/ai-mcp-tools", "ai_mcp_edit/$PAGE_TOOLS_MCP_ID", setting = "toolai_ai_mcp_tools_title", seed = {
        pageToolsEverything()
        pageToolsMcp()
    }),
    Shot("tools/ai-memory-row", "ai", setting = "toolai_memory_screen_title", seed = pageToolsDeep),
    Shot("tools/ai-history", "ai_history", seed = {
        pageToolsAiHistory(true)
        repo.setAiHistoryEnabled(true)
    }, steps = { scrollTo("Search the history") }),
    Shot("tools/ai-chat-app-list", "ai_chat", seed = { pageToolsAi(); pageToolsThreeChats() }),
    Shot("tools/ai-chat-auto-rename", "tool/AI", setting = "toolai_chat_auto_rename_title", seed = pageToolsDeep),
    Shot("tools/ai-settings-assistant", "settings_assistant", freezeClock = true, seed = { pageToolsAi() }),
    Shot("tools/ai-chat-app", "ai_chat/1", freezeClock = true, seed = {
        pageToolsAi()
        pageToolsChatStore { pageToolsExchange("How do I repot a plant?", pageToolsReply("## Repotting a plant\n\n1. **Water it** an hour before.\n2. Ease it out and loosen the roots.\n3. Set it in a pot **one size up**.\n4. Fill with new soil and water again."), System.currentTimeMillis() - 120_000) }
    }),
    Shot("tools/app-launcher-pairs", "launchercombos", seed = {
        pageToolsApps()
        repo.addLauncherCombo(LauncherSplitCombo("com.example.maps", "com.example.messages", "Trip"))
    }),
    Shot("tools/app-launcher-icons", "launcherappicons", seed = {
        pageToolsApps()
        // An icon pack on the phone: without one the screen has no list of apps.
        val pack = android.content.pm.ActivityInfo().apply {
            packageName = "com.example.lineicons"
            name = "com.example.lineicons.Main"
            nonLocalizedLabel = "Line icons"
            applicationInfo = android.content.pm.ApplicationInfo().apply { packageName = "com.example.lineicons"; nonLocalizedLabel = "Line icons" }
        }
        shadowOf(context.packageManager).addResolveInfoForIntent(
            Intent("com.novalauncher.THEME"),
            android.content.pm.ResolveInfo().apply { activityInfo = pack; nonLocalizedLabel = "Line icons" },
        )
    }),
    Shot("tools/app-launcher-options", "tool/APP_LAUNCHER", setting = "tooldetail_launcher_open_mode_title", seed = pageToolsDeep),
    Shot("tools/calendar-on-this-day", "tool/CALENDAR", setting = "tooldetail_calendar_otd_title", seed = pageToolsDeep),
    Shot("tools/calendar-event-defaults", "tool/CALENDAR", setting = "tooldetail_calendar_default_length_title", seed = pageToolsDeep),
)

private fun pageToolsScreens4(): List<Shot> = listOf(
    Shot("tools/calendar-import", "tool/CALENDAR", setting = "tooldetail_calendar_import_title", seed = pageToolsDeep),
    Shot("tools/calendar-settings", "tool/CALENDAR", setting = "tooldetail_calendar_save_mode_title", seed = pageToolsDeep),
    Shot("tools/camera-translate-settings", "tool/CAMERA", setting = "tooldetail_camera_translate_group", seed = pageToolsDeep),
    Shot("tools/camera-search-with", "tool/CAMERA", setting = "tooldetail_camera_search_with_title", seed = pageToolsDeep),
    Shot("tools/clipboard-copy-rules", "cliprules", seed = { repo.setClipboardCopyRules(listOf(ClipCopyRule("^https://www\\.", "https://", true))) }, steps = { scrollTo("^https://www\\.") }),
    Shot("tools/clipboard-own-detects", "clipdetects", seed = { repo.setClipboardDetects(listOf(ClipDetect("Booking code", "\\b[A-Z]{2}\\d[A-Z]\\d\\b", true))) }),
    Shot("tools/clipboard-history-settings", "clipboard/history", setting = "clipboard_max_title", seed = pageToolsDeep),
    Shot("tools/clipboard-chip-settings", "clipboard/chips", setting = "clipboard_suggest_recent_title", seed = pageToolsDeep),
    Shot("tools/clipboard-privacy-settings", "clipboard/rules", setting = "clipboard_sensitive_title", seed = pageToolsDeep),
    Shot("tools/gallery-settings", "tool/GALLERY", setting = "gallery_tap_title", seed = { pageToolsEverything(); photoLibrary() }),
    Shot("tools/handwriting-draw-setting", "tool/HANDWRITING", setting = "tooldetail_handwriting_draw_title", seed = pageToolsDeep),
    Shot("tools/instruments-flashlight-options", "tool/FLASHLIGHT"),
    Shot("tools/instruments-compass-options", "tool/COMPASS"),
    Shot("tools/instruments-level-options", "tool/LEVEL"),
    Shot("tools/instruments-moon-options", "tool/MOON_PHASE", setting = "tooldetail_moon_southern_title", seed = pageToolsDeep),
    Shot("tools/instruments-weather-options", "tool/WEATHER", seed = { repo.setWeatherLocation(51.4769f, 0f, "Greenwich") }, steps = { scrollTo("Fahrenheit") }),
    Shot("tools/kde-connect-options", "tool/KDE_CONNECT", setting = "kdeconnect_clipboard_send_title", seed = {
        pageToolsEverything()
        repo.setKdeEnabled(true)
    }),
    Shot("tools/media-options", "tool/MEDIA_CONTROL", setting = "tooldetail_mediactl_pin_title", seed = pageToolsDeep),
    Shot("tools/media-apps", "musicapps", seed = {
        pageToolsApps()
        repo.setMusicApps(setOf("com.example.music", "com.example.podcasts"))
        repo.setMediaPinWhilePlaying(true)
    }),
    Shot("tools/overview-hold-row", "tool/TEXT_EDIT", setting = "tooldetail_hold_title", seed = pageToolsDeep),
    Shot("tools/overview-hold-picker", "tool/TEXT_EDIT", seed = { pageToolsEverything() }, steps = {
        // The group is folded until its heading is tapped.
        scrollTo("Toolbar and toolbox")
        tap("Toolbar and toolbox")
        scrollTo("Press and hold on the toolbar")
        tap("Press and hold on the toolbar")
    }),
    Shot("tools/overview-swipe-row", "tool/CALCULATOR", setting = "tooldetail_swipe_up_title", seed = pageToolsDeep),
    Shot("tools/overview-floating-options", "tools", setting = "tools_box_gestures_title", seed = pageToolsDeep, steps = { ringHigh() }),
    Shot("tools/overview-order", "appearance/toolbox", setting = "appearance_toolbox_sort_title", seed = pageToolsDeep),
    Shot("tools/overview-tool-heights", "tools", setting = "tools_height_per_tool_title", seed = pageToolsDeep, steps = { ringHigh() }),
    Shot("tools/overview-shortcuts", "app_shortcuts"),
    Shot("tools/overview-keep-open", "appearance/toolbar", setting = "appearance_toolbar_keep_tools_title", seed = pageToolsDeep, steps = { ringHigh() }),
    Shot("tools/scanner-readers", "tool/OCR", steps = { scrollTo("Readers") }),
    Shot("tools/scanner-qr-options", "tool/QR_SCAN", setting = "tooldetail_qr_scan_auto_title", seed = pageToolsDeep),
    Shot("tools/scanner-online-reader", "provider/ocr/vision_ocr", freezeClock = true, seed = { pageToolsOnlineReader() }, steps = { tap("Setup") }),
)

private fun pageToolsScreens5(): List<Shot> = listOf(
    Shot("tools/scanner-document-options", "tool/DOC_SCAN", setting = "tooldetail_doc_scan_builtin_title", seed = {
        pageToolsEverything()
        pageToolsPlayServices()
    }),
    Shot("tools/search-options", "tool/WEB_SEARCH", setting = "tooldetail_search_open_browser_title", seed = pageToolsDeep),
    Shot("tools/search-categories", "provider/search/searxng", setting = "tooldetail_searx_categories_title", seed = {
        pageToolsEverything()
        toolsBProvider(ProviderTool.SEARCH, ProviderTypes.SEARXNG, "https://search.example.com")
    }),
    Shot("tools/search-tavily", "provider/search/tavily", setting = "tooldetail_tavily_advanced_title", seed = {
        pageToolsEverything()
        toolsBProvider(ProviderTool.SEARCH, ProviderTypes.TAVILY)
    }),
    Shot("tools/search-wikipedia-files", "tool/WIKIPEDIA", setting = "tooldetail_wiki_files_add_title", seed = pageToolsDeep),
    Shot("tools/search-wikipedia-source", "tool/WIKIPEDIA", setting = "tooldetail_wiki_source_title", seed = pageToolsDeep),
    Shot("tools/dictionary-translations", "tool/DICTIONARY", setting = "tooldetail_dictionary_translations_title", seed = pageToolsDeep),
    Shot("tools/dictionary-sources", "tool/DICTIONARY", setting = "tooldetail_dictionary_sources_title", seed = pageToolsDeep),
    Shot("tools/dictionary-offline", "provider/dictionary/offline_wiktionary"),
    Shot("tools/dictionary-imported", "provider/dictionary/imported_dictionaries"),
    Shot("tools/send-options", "tool/SEND_FILES", setting = "send_expire_title", seed = pageToolsDeep),
    Shot("tools/snippets-expansions", "expander/edit/1", freezeClock = true, seed = { pageToolsSnippetOfThree() }),
    Shot("tools/snippets-saved-values", "expander", setting = "expander_values_add_title", seed = {
        pageToolsEverything()
        pageToolsSnippetWithValue()
    }),
    Shot("tools/snippets-folder-page", "expander/folder/1", seed = { pageToolsSnippetShelf() }),
    Shot("tools/snippets-import", "expander", seed = {
        pageToolsEverything()
        pageToolsSnippetShelf()
    }, steps = {
        scrollTo("Import")
        tap("Import")
    }),
    Shot("tools/snippets-export", "expander", seed = {
        pageToolsEverything()
        pageToolsSnippetShelf()
    }, steps = {
        scrollTo("Export")
        tap("Export")
    }),
    Shot("tools/snippets-as-text", "expander/text", freezeClock = true, seed = { pageToolsSnippetShelf() }),
    Shot("tools/snippets-options", "expander", setting = "expander_multi_expand_title", seed = { pageToolsEverything(); pageToolsSnippetShelf() }),
    Shot("tools/text-editing-word-steps", "tool/CURSOR_WORD_LEFT", setting = "tooldetail_word_steps_title", seed = pageToolsDeep),
    Shot("tools/text-editing-repeat", "tool/TEXT_EDIT", setting = "tooldetail_text_edit_repeat_title", seed = pageToolsDeep),
    Shot("tools/text-editing-layout", "tool/TEXT_EDIT", setting = "panel_layout_row_title", seed = pageToolsDeep),
    Shot("tools/text-editing-hold-repeat", "tool/CURSOR_LEFT", setting = "tooldetail_cursor_repeat_title", seed = pageToolsDeep),
    Shot("tools/text-editing-select-hold", "tool/SELECT_MODE", setting = "tooldetail_select_mode_hold_title", seed = pageToolsDeep),
    Shot("tools/text-editing-redo", "tool/UNDO", setting = "tooldetail_redo_ctrl_y_title", seed = pageToolsDeep),
    Shot("tools/trackpad-options", "tool/TRACKPAD", setting = "tooldetail_trackpad_step_x_title", seed = pageToolsDeep),
    Shot("tools/translate-into-field", "tool/TRANSLATE", setting = "tooldetail_translate_type_into_field_title", seed = pageToolsDeep),
    Shot("tools/translate-models", "provider/translate/mlkit", seed = { pageToolsTranslatorShips() }),
    Shot("tools/translate-providers", "tool/TRANSLATE", setting = "providers_group_title", seed = pageToolsDeep, steps = { ringHigh() }),
    Shot("tools/translate-deepl", "provider/translate/deepl", setting = "tooldetail_deepl_write_title", seed = {
        pageToolsEverything()
        toolsBProvider(ProviderTool.TRANSLATE, ProviderTypes.DEEPL)
    }),
    Shot("tools/translate-options", "tool/TRANSLATE", setting = "tooldetail_translate_small_panel_title", seed = pageToolsDeep),
)

private fun pageToolsScreens6(): List<Shot> = listOf(
    Shot("tools/calculator-options", "tool/CALCULATOR", setting = "tooldetail_calc_paper_title", seed = pageToolsDeep),
    Shot("tools/currency-pasted-rates", "tool/CURRENCY", setting = "tooldetail_rates_paste_title", seed = pageToolsDeep),
    Shot("tools/currency-crypto", "tool/CURRENCY", setting = "tooldetail_crypto_enable_title", seed = pageToolsDeep),
    Shot("tools/qr-generator-options", "tool/QR_GEN", setting = "tooldetail_qr_gen_size_title", seed = pageToolsDeep),
    Shot("tools/password-options", "tool/PASSWORD_GEN", setting = "tooldetail_password_length_title", seed = pageToolsDeep),
    Shot("tools/typing-test-options", "tool/TYPING_TEST", setting = "toolai_typing_glide_title", seed = pageToolsDeep),
    Shot("tools/vocabulary-packs", "vocab/packs", seed = { pageToolsWords() }),
    Shot("tools/vocabulary-browse", "vocab/browse", seed = { pageToolsWords(pageToolsStudyWords, learnt = listOf("candid")) }),
    Shot("tools/vocabulary-word", "vocab/word/ws1/abhor", seed = { pageToolsWords() }),
    Shot("tools/vocabulary-lists", "vocab/lists", seed = { pageToolsWords() }),
    Shot("tools/wm-calendar-row", "tool/CALENDAR", setting = "tooldetail_wmcalendar_group", seed = pageToolsDeep),
    Shot("tools/voice-typing-mode", "voice", setting = "voice_typing_title", seed = { pageToolsEverything(); repo.setVoiceUiMode(VoiceBarSettings.MODE_STRIP) }),
    Shot("tools/voice-keep-listening", "voice", setting = "voice_continuous_title", seed = pageToolsDeep),
    Shot("tools/voice-clip-length", "voice", setting = "voice_clip_length_title", seed = {
        pageToolsEverything()
        toolsBProvider(ProviderTool.VOICE, ProviderTypes.WHISPER)
    }),
    Shot("tools/voice-end-silence", "voice", setting = "voice_end_silence_title", seed = { pageToolsEverything(); repo.setVoiceContinuous(true) }),
    Shot("tools/voice-send-after", "voice", setting = "voice_send_after_title", seed = pageToolsDeep),
    Shot("tools/voice-phrase-end", "voice", setting = "voice_vad_title", seed = {
        pageToolsEverything()
        pageToolsShips(SherpaNative)
        toolsBProvider(ProviderTool.VOICE, ProviderTypes.SHERPA)
    }, steps = { ringHigh() }),
    Shot("tools/voice-spoken-punctuation", "voice", setting = "voice_punctuation_title", seed = pageToolsDeep),
    Shot("tools/voice-add-punctuation", "voice", setting = "voice_auto_punctuation_title", seed = {
        pageToolsEverything()
        pageToolsShips(SherpaNative)
        toolsBProvider(ProviderTool.VOICE, ProviderTypes.SHERPA)
    }, steps = { ringHigh() }),
    Shot("tools/voice-language", "voice", setting = "voice_languages_title", seed = pageToolsDeep),
    Shot("tools/voice-engine-languages", "voice", setting = "voice_engine_languages_title", seed = pageToolsDeep),
    Shot("tools/voice-hold-engine", "voice", setting = "voice_hold_engine_title", seed = pageToolsDeep),
    Shot("tools/voice-microphone", "voice", setting = "voice_mic_title", seed = pageToolsDeep),
    Shot("tools/voice-audio-source", "voice", setting = "voice_mic_source_title", seed = {
        pageToolsEverything()
        toolsBProvider(ProviderTool.VOICE, ProviderTypes.WHISPER)
    }),
    Shot("tools/voice-settings", "voice"),
    Shot("tools/voice-keep-models", "voice", setting = "voice_model_keep_title", seed = {
        pageToolsEverything()
        toolsBProvider(ProviderTool.VOICE, ProviderTypes.WHISPER)
    }),
    Shot("tools/voice-other-apps", "voice", setting = "voice_system_input_title", seed = pageToolsDeep),
    Shot("tools/asr4all-models", "provider/voice/asr4all", seed = { pageToolsShips(EtNative) }),
    Shot("tools/moonshine-model", "provider/voice/moonshine", seed = { pageToolsShips(EtNative) }),
    Shot("tools/omnilingual-models", "provider/voice/omnilingual", seed = { pageToolsShips(SherpaNative) }),
)

private fun pageToolsScreens7(): List<Shot> = listOf(
    Shot("tools/parakeet-models", "provider/voice/parakeet", seed = {
        pageToolsShips(EtNative)
        // Asked for before the shot had the internet permission, the library's gate still answers as the offline build's.
        val gate = com.wasimaster.wmkeyboard.core.modules.NativeDelivery.gate("executorch")
        (gate as? com.wasimaster.wmkeyboard.core.modules.DownloadedModuleGate)?.refresh()
    }),
    Shot("tools/qwen3-asr-model", "provider/voice/qwen3", seed = { pageToolsShips(SherpaNative) }),
    Shot("tools/sherpa-models", "provider/voice/sherpa", seed = { pageToolsShips(SherpaNative) }),
    Shot("tools/vosk-models", "provider/voice/vosk", seed = { pageToolsShips(VoskNative) }),
    Shot("tools/whistle-model", "provider/voice/whistle", seed = {
        pageToolsShips(WhistleEngine)
        toolsBProvider(ProviderTool.VOICE, ProviderTypes.WHISTLE)
        // The library is offered on 64-bit phones only, and the machine says it is another kind.
        val abis = android.os.Build.SUPPORTED_ABIS
        undoAfterShot.add { org.robolectric.shadows.ShadowBuild.setSupportedAbis(abis) }
        org.robolectric.shadows.ShadowBuild.setSupportedAbis(arrayOf("arm64-v8a"))
    }),
    Shot("tools/transcription-server-screen", "provider/voice/transcription_server", setting = "voice_server_language_title", seed = {
        pageToolsEverything()
        toolsBProvider(ProviderTool.VOICE, ProviderTypes.TRANSCRIPTION_SERVER, "https://voice.example.com")
    }),
    Shot("tools/whisper-compute", "provider/voice/whisper", setting = "models_whisper_compute_title", seed = {
        pageToolsEverything()
        pageToolsWhisperCpp()
    }),
)

/** Panels and the keyboard, for the pages under tools and addons. */
internal val KB_PAGE_TOOLS: List<KbShot> = pageToolsPanels1() + pageToolsPanels2() + pageToolsPanels3() + pageToolsPanels4() + pageToolsPanels5()

/** Screens of the settings app, for the same pages. */
internal val PAGE_TOOLS: List<Shot> = pageToolsScreens1() + pageToolsScreens2() + pageToolsScreens3() + pageToolsScreens4() + pageToolsScreens5() + pageToolsScreens6() + pageToolsScreens7()
