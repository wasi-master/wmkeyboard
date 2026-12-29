package com.wasimaster.wmkeyboard.docshots

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.CalendarContract
import android.view.ViewGroup
import android.widget.TextView
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.wasimaster.wmkeyboard.core.endpoints.ServiceEndpoint
import com.wasimaster.wmkeyboard.core.endpoints.ServiceEndpoints
import com.wasimaster.wmkeyboard.core.kdeconnect.KdeBattery
import com.wasimaster.wmkeyboard.core.kdeconnect.KdeDevice
import com.wasimaster.wmkeyboard.core.kdeconnect.KdeDeviceType
import com.wasimaster.wmkeyboard.core.kdeconnect.KdePairState
import com.wasimaster.wmkeyboard.core.kdeconnect.KdeState
import com.wasimaster.wmkeyboard.core.kdeconnect.KdeTransfer
import com.wasimaster.wmkeyboard.core.kdeconnect.KdeTransferState
import com.wasimaster.wmkeyboard.core.kdeconnect.KdeTypes
import com.wasimaster.wmkeyboard.core.location.GeoPoint
import com.wasimaster.wmkeyboard.core.location.LocationFormat
import com.wasimaster.wmkeyboard.core.location.LocationPrecision
import com.wasimaster.wmkeyboard.core.location.MapLink
import com.wasimaster.wmkeyboard.core.location.SavedPlace
import com.wasimaster.wmkeyboard.core.providers.ProviderTool
import com.wasimaster.wmkeyboard.core.providers.ProviderTypes
import com.wasimaster.wmkeyboard.core.send.SendFileEntry
import com.wasimaster.wmkeyboard.core.send.SendStore
import com.wasimaster.wmkeyboard.core.send.SendUpload
import com.wasimaster.wmkeyboard.core.settings.BackupDestination
import com.wasimaster.wmkeyboard.core.settings.BackupLocation
import com.wasimaster.wmkeyboard.core.settings.BrowserBookmark
import com.wasimaster.wmkeyboard.core.settings.DriveSpace
import com.wasimaster.wmkeyboard.core.settings.FtpConfig
import com.wasimaster.wmkeyboard.core.settings.GitConfig
import com.wasimaster.wmkeyboard.core.settings.GitProvider
import com.wasimaster.wmkeyboard.core.settings.HaOpenOn
import com.wasimaster.wmkeyboard.core.settings.HaTileSize
import com.wasimaster.wmkeyboard.core.settings.ImapConfig
import com.wasimaster.wmkeyboard.core.settings.ImapSecurity
import com.wasimaster.wmkeyboard.core.settings.LocationContents
import com.wasimaster.wmkeyboard.core.settings.LocationSchedule
import com.wasimaster.wmkeyboard.core.settings.S3Config
import com.wasimaster.wmkeyboard.core.settings.S3Preset
import com.wasimaster.wmkeyboard.core.settings.SearchResultTap
import com.wasimaster.wmkeyboard.core.settings.SendPasswordMode
import com.wasimaster.wmkeyboard.core.settings.SettingsDepth
import com.wasimaster.wmkeyboard.core.settings.SmbConfig
import com.wasimaster.wmkeyboard.core.settings.WebDavPreset
import com.wasimaster.wmkeyboard.ime.PanelMode
import com.wasimaster.wmkeyboard.ime.WMKeyboardService
import com.wasimaster.wmkeyboard.ime.browser.BrowserController
import com.wasimaster.wmkeyboard.ime.browser.BrowserHistory
import com.wasimaster.wmkeyboard.ime.browser.BrowserPageFrame
import com.wasimaster.wmkeyboard.ime.browser.BrowserStore
import com.wasimaster.wmkeyboard.ime.browser.BrowserUi
import com.wasimaster.wmkeyboard.ime.browser.HistoryEntry
import com.wasimaster.wmkeyboard.ime.kdeconnect.KdeConnectHub
import com.wasimaster.wmkeyboard.ime.paperless.PaperlessClient
import com.wasimaster.wmkeyboard.ime.paperless.PaperlessLists
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf

// ---- Location ----

/** Two saved places, both landmarks. */
private suspend fun Seed.toolsBPlaces() {
    repo.updateLocationPlaces {
        listOf(
            SavedPlace(1L, "Eiffel Tower", GeoPoint(48.858370, 2.294481), "Champ de Mars, Paris"),
            SavedPlace(2L, "Tower Bridge", GeoPoint(51.505456, -0.075356), "Tower Bridge Road, London"),
        )
    }
}

/** The Places tab, and with [insert] the first place tapped into the text. */
private fun toolsBPlacesTab(insert: Boolean) = typed {
    panel(PanelMode.LOCATION)
    pause(400)
    tap("Places", substring = true)
    pause(400)
    if (insert) {
        tap("Eiffel Tower")
        pause(400)
    }
}.seededWith { toolsBPlaces() }.copy(kind = if (insert) "multiline" else "text")

/** One map tile: streets, houses and a green that carry on from one tile into the next. */
private fun toolsBStreets(): ByteArray {
    val image = java.awt.image.BufferedImage(512, 512, java.awt.image.BufferedImage.TYPE_INT_RGB)
    val g = image.createGraphics()
    fun fill(rgb: Int, x: Int, y: Int, width: Int, height: Int) {
        g.color = java.awt.Color(rgb)
        g.fillRect(x, y, width, height)
    }
    fill(0xEFEAE2, 0, 0, 512, 512)
    for (row in 0..1) {
        for (col in 0..1) {
            val x = col * 256
            val y = row * 256
            if (row == col) {
                fill(0xC9BEB2, x + 66, y + 66, 72, 64)
                fill(0xC9BEB2, x + 154, y + 66, 84, 96)
                fill(0xC9BEB2, x + 66, y + 146, 72, 92)
                fill(0xC9BEB2, x + 154, y + 178, 84, 60)
            } else {
                fill(0xB5DB9E, x + 60, y + 60, 184, 184)
                fill(0x93CBEA, x + 110, y + 116, 84, 66)
            }
            fill(0xFFFFFF, x + 6, y, 38, 256)
            fill(if (row == 0) 0xF7C65B else 0xFFFFFF, x, y + 6, 256, 38)
        }
    }
    g.dispose()
    return java.io.ByteArrayOutputStream().also { javax.imageio.ImageIO.write(image, "png", it) }.toByteArray()
}

/** The phone knows where it is, and the address book on this machine knows the street. */
private suspend fun Seed.toolsBPosition(address: Boolean = true) {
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
        add(FakeApi.Route("/tiles", type = "image/png") { listOf(toolsBStreets()) })
    }
    val api = FakeApi(routes)
    ServiceEndpoints.overridesEverywhere = true
    repo.setServiceEndpoint(ServiceEndpoint.NOMINATIM, api.base)
    ServiceEndpoints.update(mapOf(ServiceEndpoint.NOMINATIM.id to api.base), emptyMap())
    toolsBTiles = api.base + "/tiles/{z}/{x}/{y}.png"
}

/** The map tiles of the running shot's own server. */
private var toolsBTiles = ""

private val toolsBHere = typed { panel(PanelMode.LOCATION); pause(2500); settle() }.seededWith { toolsBPosition() }

/** The same with the satellites' answer in: the panel asks for an address only once it has stopped measuring. */
private val toolsBHereRead = typed {
    panel(PanelMode.LOCATION)
    pause(1500)
    shadowOf(service.applicationContext.getSystemService(android.location.LocationManager::class.java)).simulateLocation(
        android.location.Location(android.location.LocationManager.GPS_PROVIDER).apply {
            latitude = 48.858370
            longitude = 2.294481
            accuracy = 8f
            time = System.currentTimeMillis()
            elapsedRealtimeNanos = android.os.SystemClock.elapsedRealtimeNanos()
        },
    )
    pause(3000)
    settle()
}.seededWith { toolsBPosition() }

internal val TOOLSB_LOCATION: List<HelpShot> = listOf(
    gallery(
        "location_format_title",
        *listOf(
            "=Message" to LocationFormat.MESSAGE,
            "=Coordinates" to LocationFormat.COORDINATES,
            "=Plus code" to LocationFormat.PLUS_CODE,
            "=Address" to LocationFormat.ADDRESS,
        ).map { (label, format) -> label to toolsBPlacesTab(insert = true).seededWith { repo.setLocationFormat(format) } }.toTypedArray(),
        crop = HelpCrop.TEXT,
    ),
    gallery(
        "location_map_link_title",
        *listOf(
            "=Google Maps" to MapLink.GOOGLE,
            "=OpenStreetMap" to MapLink.OSM,
            "=Apple Maps" to MapLink.APPLE,
        ).map { (label, link) ->
            label to toolsBPlacesTab(insert = true).seededWith {
                repo.setLocationFormat(LocationFormat.LINK)
                repo.setLocationMapLink(link)
            }
        }.toTypedArray(),
        crop = HelpCrop.TEXT,
    ),
    still("location_places_group", toolsBPlacesTab(insert = false)),
    gallery(
        "location_template_group",
        "=Message" to toolsBPlacesTab(insert = true).seededWith { repo.setLocationFormat(LocationFormat.MESSAGE) },
        "=Custom" to toolsBPlacesTab(insert = true).seededWith {
            repo.setLocationFormat(LocationFormat.CUSTOM)
            repo.setLocationTemplate("Meet me at {name}\nPlus code: {plus}\n{osm}")
        },
        crop = HelpCrop.TEXT,
    ),
    gallery(
        "location_precision_title",
        "=Exact" to toolsBHere.seededWith { repo.setLocationLocateOnOpen(true); repo.setLocationPrecision(LocationPrecision.EXACT) },
        "=About 1 km" to toolsBHere.seededWith { repo.setLocationLocateOnOpen(true); repo.setLocationPrecision(LocationPrecision.AREA) },
    ),
    toggle(
        "location_lookup_address_title",
        toolsBHereRead.seededWith { repo.setLocationLocateOnOpen(true) },
        crop = HelpCrop.KEYBOARD,
    ) { setLocationLookupAddress(it) },
    toggle("location_locate_on_open_title", toolsBHere, crop = HelpCrop.KEYBOARD) { setLocationLocateOnOpen(it) },
    compare(
        "location_tiles_group",
        toolsBHere.seededWith { repo.setLocationLocateOnOpen(true) },
        off = { repo.setLocationTileUrl("") },
        on = { repo.setLocationTileUrl(toolsBTiles) },
        crop = HelpCrop.KEYBOARD,
    ),
)

// ---- Smart home ----

/** An openHAB server on this machine: three rooms of made-up devices, held open like the real one. */
private suspend fun Seed.toolsBHome(vararg favourites: String) {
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

private val toolsBFavourites = arrayOf("light.oh_living_lamp", "light.oh_kitchen_light", "sensor.oh_living_temp", "lock.oh_hall_lock")

private fun toolsBHomePanel(kind: KbShot = KbShot(""), after: KbSteps.() -> Unit = {}) =
    kind.copy(steps = { panel(PanelMode.HOME_ASSISTANT); pause(2500); settle(); after() }).seededWith { toolsBHome(*toolsBFavourites) }

/** A Home Assistant on this machine that answers over plain requests; its assistant takes sentences. */
private suspend fun Seed.toolsBAssistHome() {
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

private val toolsBAssistPanel = typed { panel(PanelMode.HOME_ASSISTANT); pause(4000); settle() }.seededWith { toolsBAssistHome() }

internal val TOOLSB_HOME: List<HelpShot> = listOf(
    still("ha_enabled_title", toolsBHomePanel()),
    still("ha_group_connection", toolsBHomePanel { tap("All"); pause(400) }),
    gallery(
        "ha_open_on_title",
        "ha_open_on_favourites" to toolsBHomePanel { tap("Kitchen"); pause(300); panel(PanelMode.NONE); panel(PanelMode.HOME_ASSISTANT); pause(2500) }
            .seededWith { repo.setHaOpenOn(HaOpenOn.FAVOURITES) },
        "ha_open_on_last" to toolsBHomePanel { tap("Kitchen"); pause(300); panel(PanelMode.NONE); panel(PanelMode.HOME_ASSISTANT); pause(2500) }
            .seededWith { repo.setHaOpenOn(HaOpenOn.LAST_TAB) },
    ),
    toggle("ha_areas_tabs_title", toolsBHomePanel(), crop = HelpCrop.KEYBOARD) { setHaAreasAsTabs(it) },
    gallery(
        "ha_tile_size_title",
        "ha_tile_comfortable" to toolsBHomePanel { tap("All"); pause(400) }.seededWith { repo.setHaTileSize(HaTileSize.COMFORTABLE) },
        "ha_tile_compact" to toolsBHomePanel { tap("All"); pause(400) }.seededWith { repo.setHaTileSize(HaTileSize.COMPACT) },
    ),
    // The finger is on Unlock in both, caught halfway: off, a tap does it; on, the ring has to fill first.
    toggle("ha_confirm_risky_title", toolsBHomePanel {
        tap("Front door")
        pause(600)
        // Not press(): a button that asks to be held takes no click, so its word reads as the whole card's.
        rule.onAllNodesWithText("Unlock", useUnmergedTree = true).onFirst().performTouchInput { down(center) }
        hold(480L)
        glideFreeze()
    }, crop = HelpCrop.KEYBOARD) {
        setHaConfirmRisky(it)
    },
    gallery(
        "ha_insert_format_title",
        *listOf("ha_insert_value" to "value", "ha_insert_value_unit" to "value_unit", "ha_insert_name_value" to "name_value").map { (label, format) ->
            label to toolsBHomePanel { tap("Temperature"); pause(400) }.seededWith { repo.setHaInsertFormat(format) }
        }.toTypedArray(),
        crop = HelpCrop.TEXT,
    ),
    toggle("ha_assist_enabled_title", toolsBAssistPanel, crop = HelpCrop.KEYBOARD) { setHaAssistEnabled(it) },
    // A sentence typed into the command bar.
    still(
        "ha_group_assist",
        typed { panel(PanelMode.HOME_ASSISTANT); pause(4000); settle(); tap("Ask your home…"); pause(400); type("turn off the lights"); pause(400) }
            .seededWith { toolsBAssistHome() },
    ),
    toggle("ha_smart_chip_title", typed { type("turn off the lights"); pause(2000) }.seededWith { toolsBAssistHome() }) { setHaSmartChip(it) },
    compare(
        "ha_entities_domains_group",
        toolsBHomePanel { tap("All"); pause(400) },
        off = { repo.setHaHiddenDomains(emptySet()) },
        on = { repo.setHaHiddenDomains(setOf("light", "media_player")) },
        labels = "=All kinds" to "=No lights or media",
        crop = HelpCrop.KEYBOARD,
    ),
    still("ha_entities_favourites_group", toolsBHomePanel { tap("Favourites"); pause(300) }),
)

internal val TOOLSB_SCREENS_2: List<HelpScreen> = listOf(
    screenStill("tooldetail_wiki_files_group", "tool/WIKIPEDIA", steps = { tap("Get files") }),
    screenStill("smarthome_homes_title", "tool/HOME_ASSISTANT", steps = { tap("Add a provider") }),
)

// ---- KDE Connect ----

private val toolsBOfficePc = KdeDevice(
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

private val toolsBLaptop = KdeDevice(
    id = "living_room_laptop",
    name = "Living room laptop",
    type = KdeDeviceType.LAPTOP,
    reachable = true,
    address = "192.0.2.24",
)

/** Puts [devices] on the network the panel shows, as if the engine had found them. */
@Suppress("UNCHECKED_CAST")
private fun KbSteps.toolsBComputers(vararg devices: KdeDevice) {
    // The connected face draws nothing without an engine: fail rather than shoot an empty panel.
    checkNotNull(KdeConnectHub.engine) { "KDE Connect did not start" }
    // The engine makes its keys first, and says it runs when they are done: that would wipe devices put here before it.
    val until = System.currentTimeMillis() + 20_000
    while (!KdeConnectHub.state.value.running && System.currentTimeMillis() < until) {
        pause(200)
        Thread.sleep(50)
    }
    val field = KdeConnectHub::class.java.getDeclaredField("_state")
    field.isAccessible = true
    (field.get(KdeConnectHub) as MutableStateFlow<KdeState>).value = KdeState(running = true, devices = devices.toList())
    pause(600)
    settle()
}

private fun toolsBKde(steps: KbSteps.() -> Unit) = typed {
    panel(PanelMode.KDE_CONNECT)
    pause(2500)
    steps()
}.seededWith { repo.setKdeEnabled(true) }

internal val TOOLSB_KDE: List<HelpShot> = listOf(
    still("kdeconnect_group_main", toolsBKde { toolsBComputers(toolsBOfficePc) }),
    toggle("kdeconnect_enabled_title", typed { panel(PanelMode.KDE_CONNECT); pause(2000) }, crop = HelpCrop.KEYBOARD) { setKdeEnabled(it) },
    still("kdeconnect_devices_nearby", toolsBKde { toolsBComputers(toolsBLaptop) }),
    // The panel's own box for the same list of addresses.
    still(
        "kdeconnect_hosts_title",
        toolsBKde { tap("Add by address"); pause(400); type("desk.example.com"); pause(300) },
    ),
    // Two files from the computer, on the Send tab's list.
    still(
        "kdeconnect_receive_files_title",
        toolsBKde {
            toolsBComputers(
                toolsBOfficePc.copy(
                    transfers = listOf(
                        KdeTransfer(1L, "Holiday plan.pdf", outgoing = false, size = 1_240_000L, done = 1_240_000L, state = KdeTransferState.DONE, location = "content://docs/1"),
                        KdeTransfer(2L, "Garden photos.zip", outgoing = false, size = 48_000_000L, done = 31_000_000L, state = KdeTransferState.RUNNING),
                    ),
                ),
            )
            tap("Send")
            pause(500)
        },
    ),
)

// ---- Send files ----

/** The Send files panel with the text of the box in its tray. */
private val toolsBTray = KbShot(
    "",
    text = "Packing list: passports, chargers, sun cream",
    steps = {
        panel(PanelMode.SEND_FILES)
        pause(1500)
        tap("Field")
        pause(1000)
        settle()
    },
)

private fun Seed.toolsBSentFiles() {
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

internal val TOOLSB_SEND: List<HelpShot> = listOf(
    gallery(
        "send_expire_title",
        "send_expire_1hour" to toolsBTray.seededWith { repo.updateSend { it.copy(expireSeconds = 3_600L) } },
        "send_expire_7days" to toolsBTray.seededWith { repo.updateSend { it.copy(expireSeconds = 604_800L) } },
    ),
    gallery(
        "send_downloads_title",
        "=1 download" to toolsBTray.seededWith { repo.updateSend { it.copy(downloads = 1) } },
        "=20 downloads" to toolsBTray.seededWith { repo.updateSend { it.copy(downloads = 20) } },
    ),
    gallery(
        "send_password_title",
        "send_password_off" to toolsBTray.seededWith { repo.updateSend { it.copy(password = SendPasswordMode.OFF) } },
        "send_password_ask" to toolsBTray.seededWith { repo.updateSend { it.copy(password = SendPasswordMode.ASK) } },
    ),
    toggle(
        "send_detect_title",
        typed { copy("https://send.example.com/download/4f1c2a9b7d3e6058/#AAECAwQFBgcICQoLDA0ODw"); pause(1500) },
    ) { on -> updateSend { it.copy(detectLinks = on) } },
    // On, the row of places to send to has the devices around as well as a link.
    toggle(
        "send_nearby_title",
        typed { panel(PanelMode.SEND_FILES); pause(1500); settle() },
        crop = HelpCrop.KEYBOARD,
    ) { on -> updateSend { it.copy(nearby = on) } },
    still(
        "send_history_title",
        typed { panel(PanelMode.SEND_FILES); pause(1500); tap("History"); pause(1000); settle() }.seededWith { toolsBSentFiles() },
        crop = HelpCrop.SCREEN,
    ),
    // The Link card is chosen from the start; a tap on it opens the list of servers.
    still(
        "send_instances_public_group",
        typed { panel(PanelMode.SEND_FILES); pause(1500); tap("Link"); pause(1500); settle() },
        crop = HelpCrop.SCREEN,
    ),
)

// ---- Browser ----

/** Three pages the browser went to. */
private fun toolsBPages(): List<HistoryEntry> {
    val now = System.currentTimeMillis()
    return listOf(
        HistoryEntry("https://en.wikipedia.org/wiki/Tea", "Tea", now - 5 * 60_000L),
        HistoryEntry("https://example.com/recipes/pancakes", "Pancakes in ten minutes", now - 3_600_000L),
        HistoryEntry("https://example.org/trains", "Train times", now - 86_400_000L),
    )
}

/** [toolsBPages] in the browser's history file, the way it keeps them. */
private fun Seed.toolsBPagesVisited() {
    val folder = File(context.filesDir, BrowserStore.DIR)
    folder.mkdirs()
    File(folder, "history.tsv").writeText(BrowserHistory.encode(toolsBPages()))
}

private val toolsBBrowserHistory = typed {
    panel(PanelMode.BROWSER)
    pause(1500)
    tap("More")
    pause(500)
    tap("History")
    pause(800)
    settle()
    // The store reads its file once a process, so the list it holds may be another picture's.
    val kept = toolsANow().settings.browser.keepHistory
    toolsBBrowserShows { it.copy(history = if (kept) toolsBPages() else emptyList()) }
}

/** The browser behind the panel, which has no pages here: there is no WebView to load them. */
private fun KbSteps.toolsBBrowser(): BrowserController {
    val delegate = WMKeyboardService::class.java.getDeclaredField("browserToolDelegate").apply { isAccessible = true }
    return (delegate.get(service) as Lazy<*>).value as BrowserController
}

/** Shows the browser as [change] leaves it, without the note that the phone has no WebView. */
private fun KbSteps.toolsBBrowserShows(change: (BrowserUi) -> BrowserUi) {
    val field = BrowserController::class.java.getDeclaredField("_state").apply { isAccessible = true }
    @Suppress("UNCHECKED_CAST")
    val state = field.get(toolsBBrowser()) as MutableStateFlow<BrowserUi>
    rule.runOnUiThread { state.value = change(state.value.copy(block = null)) }
    settle()
}

/** Lays a short page of text where the web page goes. */
private fun KbSteps.toolsBBrowserPage() {
    val field = BrowserController::class.java.getDeclaredField("frame").apply { isAccessible = true }
    val frame = field.get(toolsBBrowser()) as BrowserPageFrame
    rule.runOnUiThread {
        val page = TextView(frame.context).apply {
            text = "Coroutines basics\n\nA coroutine is a piece of work that can stop and carry on later. " +
                "It does not hold a thread while it waits, so an app can have thousands of them.\n\n" +
                "Your first coroutine\n\nStart one with launch. The code after it goes on at once, " +
                "and the coroutine finishes in its own time."
            textSize = 17f
            setTextColor(if (frame.dark) 0xFFE6E1E5.toInt() else 0xFF1C1B1F.toInt())
            setBackgroundColor(if (frame.dark) 0xFF1C1B1F.toInt() else 0xFFFFFFFF.toInt())
            val edge = (20 * resources.displayMetrics.density).toInt()
            setPadding(edge, edge, edge, edge)
        }
        frame.removeAllViews()
        frame.addView(page, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
    }
    settle()
}

internal val TOOLSB_BROWSER: List<HelpShot> = listOf(
    toggle(
        "tooldetail_browser_tall_title",
        typed { panel(PanelMode.BROWSER); pause(1500); toolsBBrowserShows { it } }.seededWith {
            repo.setBrowserBookmarks(
                listOf(
                    BrowserBookmark("https://en.wikipedia.org/", "Wikipedia"),
                    BrowserBookmark("https://example.com/recipes", "Recipes"),
                    BrowserBookmark("https://example.org/trains", "Train times"),
                ),
            )
        },
        crop = HelpCrop.SCREEN,
    ) { setBrowserTall(it) },
    // Off, the page goes to the phone's browser and the results stay where they are.
    toggle(
        "tooldetail_browser_results_title",
        toolsBResultTapped().let { shot ->
            shot.copy(
                steps = {
                    shot.steps(this)
                    if (toolsANow().panel == PanelMode.BROWSER) {
                        pause(1000)
                        toolsBBrowserShows { ui ->
                            ui.copy(tabs = ui.tabs.map { it.copy(title = "Coroutines basics", loading = false, failure = null) })
                        }
                        toolsBBrowserPage()
                    }
                },
            )
        }.seededWith { repo.setSearchResultTap(SearchResultTap.OPEN) },
        crop = HelpCrop.SCREEN,
    ) { setBrowserOpenSearchResults(it) },
    compare(
        "tooldetail_browser_keep_history_title",
        toolsBBrowserHistory,
        off = { repo.setBrowserKeepHistory(false) },
        on = { toolsBPagesVisited(); repo.setBrowserKeepHistory(true) },
        crop = HelpCrop.SCREEN,
    ),
    still(
        "tooldetail_browser_privacy_group",
        typed { panel(PanelMode.BROWSER); pause(1500); tap("More"); pause(500); tap("Clear browsing data"); pause(600) },
        crop = HelpCrop.SCREEN,
    ),
)

// ---- Calendar and music players ----

internal val TOOLSB_DAYS: List<HelpShot> = listOf(
    toggle(
        "tooldetail_calendar_holidays_title",
        docs("tools/calendar-month-grid").seededWith {
            repo.setCalendarHolidayCountry("US")
            repo.setCalendarMonthHolidays(true)
        },
        crop = HelpCrop.KEYBOARD,
    ) { setCalendarHolidays(it) },
    toggle("tooldetail_calendar_otd_title", docs("tools/calendar-month-grid"), crop = HelpCrop.KEYBOARD) { setCalendarOnThisDay(it) },
    // An event of the day on its way to becoming a page people sign up on.
    still(
        "invite_group",
        docs("tools/calendar-day-events").let { shot ->
            shot.copy(
                steps = {
                    shot.steps(this)
                    pause(600)
                    tap("Lunch with Rafi")
                    pause(600)
                    tap("Invite online")
                    pause(800)
                    settle()
                },
            )
        }.seededWith {
            repo.updateInvites { it.copy(pretixUrl = "https://tickets.example.com", pretixOrganizer = "garden-club", pretixToken = "docs") }
        },
        crop = HelpCrop.SCREEN,
    ),
    // A player on the list has the media tool lead the toolbar while it plays.
    still(
        "musicapps_players_group",
        typed {
            toolsBPlaying()
            panel(PanelMode.MEDIA_CONTROL)
            pause(800)
            settle()
        }.seededWith {
            repo.setMusicApps(setOf(context.packageName))
            repo.setMediaPinWhilePlaying(true)
        },
    ),
)

/** The phone's calendars, for the pages that ask which one. */
class ToolsBCalendars : ContentProvider() {
    override fun onCreate() = true

    override fun query(uri: Uri, projection: Array<String>?, selection: String?, args: Array<String>?, sort: String?): Cursor {
        val columns = projection ?: arrayOf(CalendarContract.Calendars._ID, CalendarContract.Calendars.CALENDAR_DISPLAY_NAME)
        val cursor = MatrixCursor(columns)
        val calendars = listOf("Personal" to 0xFF4285F4.toInt(), "Family" to 0xFF33B679.toInt(), "Garden club" to 0xFFF6BF26.toInt())
        calendars.forEachIndexed { index, (name, color) ->
            cursor.addRow(
                columns.map { column ->
                    when (column) {
                        CalendarContract.Calendars._ID -> index + 1L
                        CalendarContract.Calendars.CALENDAR_DISPLAY_NAME, CalendarContract.Calendars.NAME -> name
                        CalendarContract.Calendars.ACCOUNT_NAME, CalendarContract.Calendars.OWNER_ACCOUNT -> "me@example.com"
                        CalendarContract.Calendars.ACCOUNT_TYPE -> "com.example"
                        CalendarContract.Calendars.CALENDAR_COLOR -> color
                        CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL -> CalendarContract.Calendars.CAL_ACCESS_OWNER
                        CalendarContract.Calendars.VISIBLE, CalendarContract.Calendars.SYNC_EVENTS -> 1
                        else -> null
                    }
                }.toTypedArray<Any?>(),
            )
        }
        return cursor
    }

    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, args: Array<String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<String>?) = 0
}

// ---- Backup locations, Paperless, shortcuts: in the settings app ----

private const val TOOLSB_LOCATION_ID = "a1b2c3d4"

private fun toolsBServer(type: BackupDestination, name: String) = BackupLocation(id = TOOLSB_LOCATION_ID, type = type, name = name)

private val toolsBDav = toolsBServer(BackupDestination.WEBDAV, "Home server").copy(
    webDavPreset = WebDavPreset.NEXTCLOUD.id,
    webDavServer = "cloud.example.com",
    webDavFolder = "Keyboard",
    webDavUrl = "https://cloud.example.com/remote.php/webdav/Keyboard",
    webDavUser = "me",
    webDavPassword = "docs",
)

private val toolsBBucket = toolsBServer(BackupDestination.S3, "Backup bucket")
    .copy(s3 = S3Config(preset = S3Preset.AWS.id, bucket = "keyboard-backups", accessKeyId = "docs", secretAccessKey = "docs"))

private val toolsBFtp = toolsBServer(BackupDestination.FTP, "Old NAS")
    .copy(ftp = FtpConfig(host = "nas.example.com", user = "me", password = "docs", path = "backups"))

private val toolsBShare = toolsBServer(BackupDestination.SMB, "Shared folder")
    .copy(smb = SmbConfig(host = "nas.example.com", share = "family", user = "me", password = "docs"))

private val toolsBRepo = toolsBServer(BackupDestination.GIT, "Backup repository")
    .copy(git = GitConfig(repository = "me/keyboard-backups", token = "docs"))

private val toolsBMail = toolsBServer(BackupDestination.IMAP, "Mail backups")
    .copy(imap = ImapConfig(host = "imap.example.com", user = "me@example.com", password = "docs"))

/** One frame of [location]'s editor, scrolled to [row]. */
private fun toolsBEditor(label: String?, location: BackupLocation, row: String) = HelpScreenFrame(
    label, "backup",
    seed = { repo.upsertBackupLocation(location) },
    steps = { tap(location.name); scrollTo(row) },
)

private fun toolsBEditors(key: String, kind: String, vararg frames: HelpScreenFrame) = HelpScreen(key, kind, frames.toList(), HelpCrop.SCREEN)

/** A Paperless server set up, with the lists it would have sent. */
private suspend fun Seed.toolsBPaperless() {
    fun named(vararg names: String) = names.mapIndexed { index, name -> PaperlessClient.Named(index + 1, name) }
    PaperlessLists.remember(
        PaperlessClient.Lists(
            tags = named("Home", "Tax", "Car"),
            correspondents = named("City Water", "Example Bank", "Garden Club"),
            documentTypes = named("Invoice", "Letter", "Receipt"),
        ),
    )
    repo.updatePaperless { it.copy(url = "https://paperless.example.com", token = "docs") }
}

internal val TOOLSB_SCREENS_3: List<HelpScreen> = listOf(
    screenStill("backup_locations_title", "backup", steps = { tap("Add a location") }),
    screenStill("files_servers_group", "files/servers", steps = { tap("Add a server or cloud") }),
    screenStill(
        "backup_webdav_preset_title", "backup",
        seed = { repo.upsertBackupLocation(toolsBDav) },
        steps = { tap(toolsBDav.name); tap("Service") },
    ),
    screenStill(
        "backup_s3_preset_title", "backup",
        seed = { repo.upsertBackupLocation(toolsBBucket) },
        steps = { tap(toolsBBucket.name); tap("Service") },
    ),
    toolsBEditors(
        "backup_auto_ftp_secure_title", HelpShot.COMPARE,
        toolsBEditor("common_off", toolsBFtp.copy(ftp = toolsBFtp.ftp.copy(secure = false)), "Use TLS"),
        toolsBEditor("common_on", toolsBFtp, "Use TLS"),
    ),
    toolsBEditors(
        "backup_smb_encrypt_title", HelpShot.COMPARE,
        toolsBEditor("common_off", toolsBShare.copy(smb = toolsBShare.smb.copy(encrypt = false)), "Encrypt the connection"),
        toolsBEditor("common_on", toolsBShare, "Encrypt the connection"),
    ),
    toolsBEditors(
        "backup_git_provider_title", HelpShot.GALLERY,
        toolsBEditor("backup_git_provider_github", toolsBRepo, "Repository"),
        toolsBEditor("backup_git_provider_gitlab", toolsBRepo.copy(git = toolsBRepo.git.copy(provider = GitProvider.GITLAB)), "Repository"),
        toolsBEditor(
            "backup_git_provider_gitea",
            toolsBRepo.copy(git = toolsBRepo.git.copy(provider = GitProvider.GITEA, server = "git.example.com")),
            "Repository",
        ),
    ),
    toolsBEditors(
        "backup_git_allow_public_title", HelpShot.COMPARE,
        toolsBEditor("common_off", toolsBRepo, "Allow a public repository"),
        toolsBEditor("common_on", toolsBRepo.copy(git = toolsBRepo.git.copy(allowPublic = true)), "Allow a public repository"),
    ),
    toolsBEditors(
        "backup_imap_security_title", HelpShot.GALLERY,
        toolsBEditor("backup_imap_security_tls", toolsBMail, "Mail folder"),
        toolsBEditor("backup_imap_security_none", toolsBMail.copy(imap = toolsBMail.imap.copy(security = ImapSecurity.NONE, port = ImapSecurity.NONE.defaultPort)), "Mail folder"),
    ),
    toolsBEditors(
        "backup_drive_space_title", HelpShot.GALLERY,
        toolsBEditor("backup_drive_space_hidden", toolsBServer(BackupDestination.DRIVE, "My Drive"), "Where in Drive"),
        toolsBEditor(
            "backup_drive_space_folder",
            toolsBServer(BackupDestination.DRIVE, "My Drive").copy(driveSpace = DriveSpace.FOLDER),
            "Where in Drive",
        ),
    ),
    // The tick on the Automatic backup screen's list says the same thing.
    screenToggle(
        "backup_location_backup_here_title", "backup/auto",
        base = { repo.setAutoBackupEnabled(true); repo.upsertBackupLocation(toolsBDav) },
        crop = HelpCrop.ROWS,
        setting = "backup_auto_targets_title",
    ) { on -> updateBackupLocation(TOOLSB_LOCATION_ID) { it.copy(backup = on) } },
    screenToggle(
        "backup_location_own_schedule_title", "backup/location/$TOOLSB_LOCATION_ID",
        base = { repo.upsertBackupLocation(toolsBDav) },
        crop = HelpCrop.SCREEN,
    ) { on -> updateBackupLocation(TOOLSB_LOCATION_ID) { it.copy(schedule = if (on) LocationSchedule(intervalHours = 168, keep = 3) else null) } },
    screenToggle(
        "backup_location_own_contents_title", "backup/location/$TOOLSB_LOCATION_ID",
        // Not scrolled: only the longer of the two screens can, and they would no longer line up.
        base = { repo.upsertBackupLocation(toolsBDav); repo.setKeyboardPreviewButton(false) },
        crop = HelpCrop.SCREEN,
    ) { on -> updateBackupLocation(TOOLSB_LOCATION_ID) { it.copy(contents = if (on) LocationContents() else null) } },
    // On the list, each location says when it runs and whether it has contents of its own.
    screenStill(
        "backup_location_schedule_group", "backup/auto",
        seed = {
            repo.setAutoBackupEnabled(true)
            repo.upsertBackupLocation(toolsBDav.copy(schedule = LocationSchedule(intervalHours = 24, keep = 7)))
            repo.upsertBackupLocation(toolsBFtp.copy(id = "b1b2c3d4", schedule = LocationSchedule(intervalHours = 168, keep = 2)))
        },
        setting = "backup_auto_targets_title",
    ),
    screenStill(
        "backup_location_contents_group", "backup/auto",
        seed = {
            repo.setAutoBackupEnabled(true)
            repo.upsertBackupLocation(toolsBDav)
            repo.upsertBackupLocation(toolsBBucket.copy(id = "b1b2c3d4", contents = LocationContents()))
        },
        setting = "backup_auto_targets_title",
    ),
    screenStill("paperless_correspondent_title", "tool/DOC_SCAN", seed = { toolsBPaperless() }, steps = { tap("Default correspondent") }),
    screenStill("paperless_type_title", "tool/DOC_SCAN", seed = { toolsBPaperless() }, steps = { tap("Default document type") }),
    // A row for the details depth, at the end of a long page.
    screenStill(
        "tooldetail_rates_paste_group", "tool/CURRENCY",
        seed = { repo.setSettingsDepth(SettingsDepth.EVERYTHING) },
        setting = "tooldetail_rates_paste_title", crop = HelpCrop.SCREEN,
        steps = { tap("Get the links") },
    ),
    screenStill(
        "tooldetail_calendar_files_group", "tool/CALENDAR",
        seed = {
            grant(android.Manifest.permission.READ_CALENDAR)
            Robolectric.buildContentProvider(ToolsBCalendars::class.java).create(CalendarContract.AUTHORITY)
        },
        steps = { tap("Export to an .ics file"); settle() },
    ),
    screenStill("app_shortcuts_home_group", "app_shortcuts", steps = { tap("Add") }),
    // The second Add button is the menu's.
    screenStill(
        "app_shortcuts_menu_group", "app_shortcuts",
        steps = {
            val add = rule.onAllNodesWithText("Add")[1]
            rule.bringIntoView(add)
            add.performClick()
            settle()
        },
    ),
)
