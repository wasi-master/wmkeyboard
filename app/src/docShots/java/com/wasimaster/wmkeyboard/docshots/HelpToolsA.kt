package com.wasimaster.wmkeyboard.docshots

import android.app.Activity
import android.content.ContentProvider
import android.content.ContentValues
import android.content.ContextWrapper
import android.database.Cursor
import android.database.MatrixCursor
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.provider.CalendarContract
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.FrameLayout
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import com.wasimaster.wmkeyboard.core.endpoints.ServiceEndpoint
import com.wasimaster.wmkeyboard.core.endpoints.ServiceEndpoints
import com.wasimaster.wmkeyboard.core.settings.LauncherOpenMode
import com.wasimaster.wmkeyboard.core.settings.PhotoSearchTarget
import com.wasimaster.wmkeyboard.core.settings.PowerSavingPreset
import com.wasimaster.wmkeyboard.core.settings.PrivacyShadeSettings
import com.wasimaster.wmkeyboard.core.settings.PrivacyShadeStyle
import com.wasimaster.wmkeyboard.core.settings.SettingsDepth
import com.wasimaster.wmkeyboard.core.settings.ToolbarTool
import com.wasimaster.wmkeyboard.core.settings.toolKeysOf
import com.wasimaster.wmkeyboard.core.tools.AltCalendar
import com.wasimaster.wmkeyboard.ime.KeyboardUiState
import com.wasimaster.wmkeyboard.ime.LauncherActivity
import com.wasimaster.wmkeyboard.ime.LauncherApp
import com.wasimaster.wmkeyboard.ime.LauncherDetailUi
import com.wasimaster.wmkeyboard.ime.PanelMode
import com.wasimaster.wmkeyboard.ime.WMKeyboardService
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowNetworkCapabilities
import java.io.File
import java.util.Calendar

// ---------------------------------------------------------------- what the pictures are made of

/** Every settings row showing, whatever its level. */
internal val toolsAEverything: suspend Seed.() -> Unit = { repo.setSettingsDepth(SettingsDepth.EVERYTHING) }

/** What the keyboard shows now. */
internal fun KbSteps.toolsANow(): KeyboardUiState = service.uiState.value

/** The sheet that "Add a provider" opens on a tool's page at [route]. */
private fun toolsAProviders(key: String, route: String) =
    screenStill(key, route, seed = toolsAEverything) { tap("Add a provider") }

// ---- apps

/** The screens of the sample app Messages, two of them its own only. */
private val toolsAMessages = LauncherApp("com.example.messages", "Messages", "com.example.messages.Main")

private fun toolsAScreen(name: String, label: String, exported: Boolean) =
    LauncherActivity("com.example.messages", "com.example.messages.$name", label, exported = exported, enabled = true)

// The panel has room for three rows, so a private screen comes second.
private val toolsAScreens = listOf(
    toolsAScreen("Main", "Messages", exported = true),
    toolsAScreen("Setup", "Setup", exported = false),
    toolsAScreen("Compose", "New message", exported = true),
    toolsAScreen("Archive", "Archived chats", exported = true),
    toolsAScreen("Debug", "Debug options", exported = false),
)

/** The page of the app Messages, open in the app launcher. */
private val toolsAAppPage = docs("tools/app-launcher-grid").copy(steps = {
    panel(PanelMode.APP_LAUNCHER)
    settle()
    typingState { it.copy(launcherDetail = LauncherDetailUi(toolsAMessages, toolsAScreens, loading = false)) }
})

// ---- calendars

/** A calendar provider with two calendars, and the events a picture puts in [events]. */
class ToolsACalendars : ContentProvider() {
    class Event(val id: Long, val title: String, val begin: Long, val end: Long, val color: Int)

    companion object {
        val events = mutableListOf<Event>()
        private const val BLUE = 0xFF4285F4.toInt()
        private const val GREEN = 0xFF33B679.toInt()
    }

    override fun onCreate() = true

    override fun query(uri: Uri, projection: Array<String>?, selection: String?, args: Array<String>?, sort: String?): Cursor {
        if ("calendars" in uri.path.orEmpty()) return calendars(projection ?: arrayOf(CalendarContract.Calendars._ID))
        val columns = projection ?: arrayOf(CalendarContract.Instances.EVENT_ID, CalendarContract.Instances.TITLE)
        val cursor = MatrixCursor(columns)
        for (event in events.sortedBy { it.begin }) {
            val row = columns.map { column ->
                when (column) {
                    CalendarContract.Instances.EVENT_ID, "_id" -> event.id
                    CalendarContract.Instances.TITLE -> event.title
                    CalendarContract.Instances.BEGIN, CalendarContract.Instances.DTSTART -> event.begin
                    CalendarContract.Instances.END, CalendarContract.Instances.DTEND -> event.end
                    CalendarContract.Instances.ALL_DAY -> 0
                    CalendarContract.Instances.DISPLAY_COLOR, CalendarContract.Instances.CALENDAR_COLOR -> event.color
                    else -> null
                }
            }
            cursor.addRow(row.toTypedArray<Any?>())
        }
        return cursor
    }

    private fun calendars(columns: Array<String>): Cursor {
        val cursor = MatrixCursor(columns)
        for ((id, name) in listOf(1L to "Personal", 2L to "Work")) {
            val row = columns.map { column ->
                when (column) {
                    CalendarContract.Calendars._ID -> id
                    CalendarContract.Calendars.CALENDAR_DISPLAY_NAME -> name
                    CalendarContract.Calendars.ACCOUNT_NAME -> "me@example.com"
                    CalendarContract.Calendars.ACCOUNT_TYPE -> "com.example"
                    CalendarContract.Calendars.IS_PRIMARY -> if (id == 1L) 1 else 0
                    CalendarContract.Calendars.CALENDAR_COLOR -> if (id == 1L) BLUE else GREEN
                    CalendarContract.Calendars.MAX_REMINDERS -> 5
                    else -> null
                }
            }
            cursor.addRow(row.toTypedArray<Any?>())
        }
        return cursor
    }

    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, args: Array<String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<String>?) = 0
}

private const val TOOLS_A_HOUR = 3_600_000L

/** Midnight today, in this phone's time. */
private fun toolsAMidnight(): Long = Calendar.getInstance().apply {
    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
}.timeInMillis

/** Two calendars with a few events today and on the days around it. */
private fun Seed.toolsACalendar() {
    grant(android.Manifest.permission.READ_CALENDAR)
    grant(android.Manifest.permission.WRITE_CALENDAR)
    val today = toolsAMidnight()
    val colors = listOf(0xFF4285F4.toInt(), 0xFF33B679.toInt(), 0xFFF6BF26.toInt(), 0xFFE67C73.toInt())
    val planned = listOf(
        Triple(0, 10, "Team call"), Triple(0, 13, "Lunch"), Triple(0, 17, "Dentist"),
        Triple(-9, 9, "Gym"), Triple(-6, 18, "Dinner"), Triple(-3, 11, "Haircut"),
        Triple(2, 15, "Library"), Triple(5, 12, "Picnic"), Triple(8, 19, "Concert"),
    )
    ToolsACalendars.events.clear()
    planned.forEachIndexed { index, (day, hour, title) ->
        val begin = today + (day * 24L + hour) * TOOLS_A_HOUR
        ToolsACalendars.events += ToolsACalendars.Event(index + 1L, title, begin, begin + TOOLS_A_HOUR, colors[index % colors.size])
    }
    Robolectric.buildContentProvider(ToolsACalendars::class.java).create(CalendarContract.AUTHORITY)
}

private val toolsACalendarOpen = typed { panel(PanelMode.CALENDAR); pause(1000); settle() }.seededWith { toolsACalendar() }

/** The form for a new event, open. */
private val toolsANewEvent = typed {
    panel(PanelMode.CALENDAR)
    pause(1000)
    settle()
    tap("New event")
    pause(500)
    settle()
}.seededWith { toolsACalendar() }

/** [toolsANewEvent] with the keys put away: until then the form is folded to its preview, without its chips. */
private val toolsAEventChips = toolsANewEvent.let { shot ->
    shot.copy(steps = { shot.steps(this); tap("Done"); pause(800); settle() })
}

/** The phone on Wi-Fi: Robolectric's own network has no way to the internet, and what asks first then never fetches. */
internal fun Seed.toolsAOnline() {
    val manager = context.getSystemService(ConnectivityManager::class.java) ?: return
    val network = manager.activeNetwork ?: return
    val capabilities = ShadowNetworkCapabilities.newInstance()
    val shadow = shadowOf(capabilities)
    shadow.addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    shadow.addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_ROAMING)
    shadow.addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    shadowOf(manager).setNetworkCapabilities(network, capabilities)
}

/** An hourly forecast for the days the events are on. */
private suspend fun Seed.toolsAForecast() {
    toolsAOnline()
    val start = toolsAMidnight() / 1000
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

// ---- camera

private const val TOOLS_A_PHOTO = 900

/** A drawn street scene with a sign on it, so a mirrored one gives itself away. */
private fun toolsAScene(): Bitmap {
    val size = TOOLS_A_PHOTO.toFloat()
    val bitmap = Bitmap.createBitmap(TOOLS_A_PHOTO, TOOLS_A_PHOTO * 4 / 3, Bitmap.Config.ARGB_8888)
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

private const val TOOLS_A_PLACE = "Greenwich Park, London"
private const val TOOLS_A_SPOT = "51.4769, -0.0005"

/** [bitmap] with the band the camera prints when it stamps the place on a photo. */
private fun toolsAStamped(bitmap: Bitmap): Bitmap {
    val type = Class.forName("com.wasimaster.wmkeyboard.ime.location.LocationStamp")
    val stamp = type.getDeclaredField("INSTANCE").apply { isAccessible = true }.get(null)
    val draw = type.getDeclaredMethod("draw", Bitmap::class.java, String::class.java, String::class.java)
    draw.isAccessible = true
    return draw.invoke(stamp, bitmap, TOOLS_A_PLACE, "$TOOLS_A_SPOT  ·  14:30  ·  9C3XFXGX+QR") as Bitmap
}

/** Opens the camera on a photo already taken: [change] is what the camera did to it. */
private fun KbSteps.toolsAPhoto(change: (Bitmap) -> Bitmap = { it }) {
    val file = File(service.cacheDir, "docshots/photo.jpg")
    file.parentFile?.mkdirs()
    val photo = change(toolsAScene())
    file.outputStream().use { photo.compress(Bitmap.CompressFormat.JPEG, 92, it) }
    panel(PanelMode.CAMERA)
    typingState { it.copy(pictures = it.pictures.copy(cameraImage = file.path)) }
    pause(1500)
    settle()
}

/** The part of the scene with the sign, wider than tall, stamped: large enough on the panel to read the band. */
private fun toolsAStampedWide(photo: Bitmap, stamp: Boolean = true): Bitmap {
    val wide = Bitmap.createBitmap(photo, 0, photo.height / 3, photo.width, photo.width * 3 / 4)
    return if (stamp) toolsAStamped(wide) else wide
}

private val toolsAPhotoTaken = KbShot("", mode = "chat", steps = { toolsAPhoto() })

/**
 * Gives the app only the room above the keyboard, which nothing tells it to
 * keep to here, so a chat's field and last messages are not under the keys.
 * Returns where the drawn keyboard starts, in pixels from the window's top.
 */
internal fun KbSteps.toolsALiftApp(): Int {
    val roots = rule.onAllNodes(isRoot()).fetchSemanticsNodes().mapNotNull { (it.root as? ViewRootForTest)?.view?.rootView }
    val decor = roots.first { it.findViewById<View>(android.R.id.content) is FrameLayout } as ViewGroup
    val content = decor.findViewById<FrameLayout>(android.R.id.content)
    // The keyboard's view starts with an empty band for the key bubbles: the board is under it.
    val band = WMKeyboardService::class.java.getDeclaredField("windowHeadroomPx").apply { isAccessible = true }.getInt(service)
    val board = IntArray(2).also { decor.getChildAt(decor.childCount - 1).getLocationInWindow(it) }[1] + band
    val top = IntArray(2).also { content.getLocationInWindow(it) }[1]
    content.getChildAt(0).setPadding(0, 0, 0, (top + content.height - board).coerceAtLeast(0))
    settle()
    return board
}

// ---- privacy shade

/**
 * Puts the privacy shade over the app. It is a view in the keyboard's own
 * window, which a picture does not have: here it goes into the app's window,
 * over the chat, with its lower edge where the drawn keyboard starts. The chat
 * is given the room above the keys, so there is something to cover.
 */
internal fun KbSteps.toolsAShade() {
    val shade = requireNotNull(WMKeyboardService::class.java.getDeclaredField("privacyShade").apply { isAccessible = true }.get(service))
    val type = shade.javaClass
    val roots = rule.onAllNodes(isRoot()).fetchSemanticsNodes().mapNotNull { (it.root as? ViewRootForTest)?.view?.rootView }
    val decor = roots.first { it.findViewById<View>(android.R.id.content) is FrameLayout } as ViewGroup
    val content = decor.findViewById<FrameLayout>(android.R.id.content)
    val viewField = type.getDeclaredField("view").apply { isAccessible = true }
    if (viewField.get(shade) == null) {
        val activity = generateSequence(content.context) { (it as? ContextWrapper)?.baseContext }.first { it is Activity } as Activity
        type.getDeclaredMethod("attach", Window::class.java).apply { isAccessible = true }.invoke(shade, activity.window)
    }
    val view = viewField.get(shade) as View
    (view.parent as? ViewGroup)?.removeView(view)
    content.addView(view, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    val board = toolsALiftApp()
    val wanted = toolsANow().settings.privacyShade
    // An app on the list brings the shade up by itself.
    val here = service.currentInputEditorInfo?.packageName in wanted.apps
    type.getDeclaredMethod("update", PrivacyShadeSettings::class.java, Boolean::class.javaPrimitiveType)
        .apply { isAccessible = true }
        .invoke(shade, if (here) wanted.copy(on = true) else wanted, true)
    type.getDeclaredMethod("setBoardTop", Int::class.javaPrimitiveType).apply { isAccessible = true }.invoke(shade, board)
    view.invalidate()
    settle()
}

private val toolsAShaded = KbShot("", mode = "chat", seed = { repo.setPrivacyShadeOn(true) }, steps = { toolsAShade() })

private fun toolsAShadeIn(style: PrivacyShadeStyle) = toolsAShaded.seededWith { repo.setPrivacyShadeStyle(style) }

// ---------------------------------------------------------------- the pictures

/** App launcher and calendar. */
private fun toolsAAppsAndDays(): List<HelpShot> = listOf(
    still(
        "tooldetail_launcher_open_mode_title",
        docs("tools/app-launcher-grid").copy(steps = {
            panel(PanelMode.APP_LAUNCHER)
            settle()
            drag("Messages", 0f, 0f, holdMillis = 700)
        }).seededWith { repo.setLauncherOpenMode(LauncherOpenMode.NORMAL) },
        crop = HelpCrop.SCREEN,
    ),
    toggle("tooldetail_launcher_drilldown_title", toolsAAppPage, crop = HelpCrop.KEYBOARD) { setLauncherActivityDrilldown(it) },
    toggle(
        "tooldetail_launcher_non_exported_title",
        toolsAAppPage.seededWith { repo.setLauncherActivityDrilldown(true) },
        crop = HelpCrop.KEYBOARD,
    ) { setLauncherShowNonExported(it) },
    toggle(
        "tooldetail_launcher_work_title",
        docs("tools/app-launcher-grid").copy(steps = {
            panel(PanelMode.APP_LAUNCHER)
            settle()
            // Robolectric has no work profile, so its apps are put in by hand, as the setting would.
            if (toolsANow().settings.launcher.showWorkApps) {
                typingState { state ->
                    val work = state.launcherApps.filter { it.label in listOf("Calendar", "Camera", "Files", "Maps") }
                    state.copy(launcherApps = (state.launcherApps + work.map { it.copy(profile = 10L) }).sortedBy { it.label })
                }
            }
        }),
        crop = HelpCrop.KEYBOARD,
    ) { setLauncherShowWorkApps(it) },
    gallery(
        "tooldetail_calendar_week_start_title",
        "=Sunday" to toolsACalendarOpen.seededWith { repo.setCalendarWeekStart(0) },
        "=Monday" to toolsACalendarOpen.seededWith { repo.setCalendarWeekStart(1) },
        "=Saturday" to toolsACalendarOpen.seededWith { repo.setCalendarWeekStart(6) },
    ),
    compare(
        "tooldetail_calendar_group",
        toolsACalendarOpen,
        off = { repo.setCalendarAltOne(AltCalendar.NONE); repo.setCalendarAltTwo(AltCalendar.NONE) },
        on = { repo.setCalendarAltOne(AltCalendar.HIJRI); repo.setCalendarAltTwo(AltCalendar.NONE) },
        crop = HelpCrop.KEYBOARD,
        labels = "common_none" to "core_tools_calendar_hijri_label",
    ),
    // The names want the room the full-screen calendar has: tall keys give the panel as much.
    toggle("tooldetail_calendar_month_titles_title", toolsACalendarOpen.seededWith { repo.setKeyHeightDp(100) }, crop = HelpCrop.KEYBOARD) {
        setCalendarMonthTitles(it)
    },
    toggle("tooldetail_calendar_swipe_view_title", toolsACalendarOpen, crop = HelpCrop.KEYBOARD) { setCalendarSwipeChangesView(it) },
    toggle(
        "tooldetail_calendar_weather_title",
        typed {
            panel(PanelMode.CALENDAR)
            pause(1000)
            settle()
            tap("Day")
            pause(2500)
            settle()
        }.seededWith { toolsACalendar(); toolsAForecast() },
        crop = HelpCrop.KEYBOARD,
    ) { setCalendarWeatherOnEvents(it) },
    gallery(
        "tooldetail_calendar_default_calendar_title",
        "=Personal" to toolsAEventChips.seededWith { repo.setCalendarDefaultCalendar(1L) },
        "=Work" to toolsAEventChips.seededWith { repo.setCalendarDefaultCalendar(2L) },
    ),
    compare(
        "tooldetail_calendar_default_length_title", toolsANewEvent,
        off = { repo.setCalendarDefaultDuration(30) }, on = { repo.setCalendarDefaultDuration(120) },
        crop = HelpCrop.KEYBOARD, labels = "=30 min" to "=2 h",
    ),
    compare(
        "tooldetail_calendar_default_reminder_title", toolsAEventChips,
        off = { repo.setCalendarDefaultReminder(-1) }, on = { repo.setCalendarDefaultReminder(30) },
        crop = HelpCrop.KEYBOARD, labels = "common_none" to "=30 min",
    ),
)

/** The camera, on a photo just taken. */
private fun toolsACamera(): List<HelpShot> = listOf(
    toggle(
        "tooldetail_camera_mirror_title",
        KbShot("", mode = "chat", steps = {
            val mirrored = toolsANow().settings.camera.mirrorFront
            toolsAPhoto { photo ->
                val flip = Matrix().apply { setScale(-1f, 1f) }
                if (mirrored) Bitmap.createBitmap(photo, 0, 0, photo.width, photo.height, flip, true) else photo
            }
        }),
        crop = HelpCrop.KEYBOARD,
    ) { setCameraMirrorFront(it) },
    toggle(
        "tooldetail_camera_fullframe_title",
        KbShot("", mode = "chat", steps = {
            val whole = toolsANow().settings.camera.fullFrame
            toolsAPhoto { photo ->
                val slice = photo.width * 2 / 3
                if (whole) photo else Bitmap.createBitmap(photo, 0, (photo.height - slice) / 2, photo.width, slice)
            }
        }),
        crop = HelpCrop.KEYBOARD,
    ) { setCameraFullFrame(it) },
    // Without the location tool the chip that adds the place as text, which lies on the band, is not there.
    still(
        "location_camera_group",
        KbShot("", mode = "chat", seed = { repo.setToolEnabled(ToolbarTool.LOCATION, false) }, steps = {
            toolsAPhoto { toolsAStampedWide(it) }
        }),
    ),
    toggle(
        "location_camera_stamp_title",
        KbShot("", mode = "chat", seed = { repo.setToolEnabled(ToolbarTool.LOCATION, false) }, steps = {
            val stamped = toolsANow().settings.camera.locationStamp
            toolsAPhoto { toolsAStampedWide(it, stamped) }
        }),
        crop = HelpCrop.KEYBOARD,
    ) { setCameraLocationStamp(it) },
    toggle(
        "location_camera_caption_title",
        KbShot("", steps = {
            // What Send puts in the box before the photo follows it.
            if (toolsANow().settings.camera.locationCaption) service.currentInputConnection?.commitText("$TOOLS_A_PLACE\n$TOOLS_A_SPOT", 1)
            toolsAPhoto()
        }),
        crop = HelpCrop.TEXT,
    ) { setCameraLocationCaption(it) },
    still("tooldetail_camera_search_group", toolsAPhotoTaken.seededWith { repo.setCameraSearchButton(true) }),
    toggle("tooldetail_camera_search_button_title", toolsAPhotoTaken, crop = HelpCrop.KEYBOARD) { setCameraSearchButton(it) },
)

/** The privacy shade over a chat. */
private fun toolsAShades(): List<HelpShot> = listOf(
    toggle("tooldetail_privacy_shade_on_title", KbShot("", mode = "chat", steps = { toolsAShade() }), crop = HelpCrop.SCREEN) { setPrivacyShadeOn(it) },
    gallery(
        "tooldetail_privacy_shade_style_title",
        "tooldetail_privacy_shade_style_dark" to toolsAShadeIn(PrivacyShadeStyle.DARK),
        "tooldetail_privacy_shade_style_black" to toolsAShadeIn(PrivacyShadeStyle.BLACK),
        "tooldetail_privacy_shade_style_grey" to toolsAShadeIn(PrivacyShadeStyle.GREY),
        "tooldetail_privacy_shade_style_light" to toolsAShadeIn(PrivacyShadeStyle.LIGHT),
        "tooldetail_privacy_shade_style_warm" to toolsAShadeIn(PrivacyShadeStyle.WARM),
        crop = HelpCrop.SCREEN,
    ),
    compare(
        "tooldetail_privacy_shade_opacity_title", toolsAShaded,
        off = { repo.setPrivacyShadeOpacity(0.6f) }, on = { repo.setPrivacyShadeOpacity(0.97f) },
        crop = HelpCrop.SCREEN, labels = "=60%" to "=97%",
    ),
    toggle("tooldetail_privacy_shade_opacity_slider_title", toolsAShaded, crop = HelpCrop.SCREEN) { setPrivacyShadeOpacitySlider(it) },
)

/** Power saving and the media tool. */
private fun toolsAPower(): List<HelpShot> = listOf(
    compare(
        "tooldetail_power_drop_group",
        typed { press("g") }.seededWith { repo.setKeyPopup(true); repo.setPowerSavingDropKeyPopup(true) },
        off = { repo.setPowerSavingManual(false) },
        on = { repo.setPowerSavingManual(true) },
        crop = HelpCrop.KEYBOARD,
        aboveDp = 72,
    ),
    toggle(
        "tooldetail_power_drop_trail_title",
        // Without the picker of near words, which comes up under a resting finger and takes the trail away.
        typed { glideStroke("hello", lift = false) }.seededWith {
            repo.setGestureTyping(true)
            repo.setGestureAmbiguityPicker(false)
            repo.setGestureTrailDurationMs(900)
            repo.setPowerSavingManual(true)
        },
        crop = HelpCrop.KEYBOARD,
    ) { setPowerSavingDropGlideTrail(it) },
    toggle(
        "tooldetail_power_drop_media_pin_title",
        KbShot("", seed = {
            repo.setPowerSavingManual(true)
            repo.setMediaPinWhilePlaying(true)
            repo.setToolbarTools(toolKeysOf(ToolbarTool.CLIPBOARD, ToolbarTool.EMOJI, ToolbarTool.NOTES))
        }, steps = {
            // Music playing: the pin is what the setting, as power saving leaves it, says.
            typingState { it.copy(mediaPinned = it.settings.mediaControl.pinWhilePlaying) }
        }),
        crop = HelpCrop.KEYBOARD,
    ) { setPowerSavingDropMediaPin(it) },
    still("tooldetail_mediactl_group", docs("tools/media-now-playing")),
)

/** Help pictures for the tools with the most settings: on the keyboard. */
internal val HELP_TOOLSA: List<HelpShot> =
    toolsAAppsAndDays() + toolsACamera() + toolsAShades() + toolsAPower() + HELP_TOOLSA_2

/** One frame of the switches power saving drops, as [preset] sets them. */
private fun toolsAPreset(label: String, preset: PowerSavingPreset) = HelpScreenFrame(
    label, "tool/POWER_SAVING",
    seed = { repo.setSettingsDepth(SettingsDepth.EVERYTHING); repo.setPowerSavingPreset(preset) },
    // The group the three differ in: the effects over it are the same in all of them.
    setting = "tooldetail_power_drop_background_group",
)

/** Help pictures for the tools with the most settings: in the settings app. */
internal val SCREENS_TOOLSA: List<HelpScreen> = listOf(
    screenStill("tooldetail_launcher_float_fallback_title", "tool/APP_LAUNCHER", seed = toolsAEverything) {
        tap("When a floating window isn't possible")
    },
    screenStill(
        "tooldetail_camera_search_engine_title", "tool/CAMERA",
        seed = { repo.setSettingsDepth(SettingsDepth.EVERYTHING); repo.setCameraSearchWith(PhotoSearchTarget.WEB) },
    ) { tap("Search site") },
    toolsAProviders("tooldetail_camera_translate_group", "tool/CAMERA"),
    HelpScreen(
        "tooldetail_power_preset_title", HelpShot.GALLERY,
        listOf(
            toolsAPreset("tooldetail_power_preset_light", PowerSavingPreset.LIGHT),
            toolsAPreset("tooldetail_power_preset_balanced", PowerSavingPreset.BALANCED),
            toolsAPreset("tooldetail_power_preset_aggressive", PowerSavingPreset.AGGRESSIVE),
        ),
        HelpCrop.ROWS,
    ),
    screenStill("tooldetail_power_trigger_title", "tool/POWER_SAVING", seed = toolsAEverything) { tap("Turn on by itself") },
    toolsAProviders("tooldetail_ocr_readers_group", "tool/OCR"),
    toolsAProviders("tooldetail_grammar_providers_group", "tool/GRAMMAR"),
    toolsAProviders("tooldetail_currency_source_title", "tool/CURRENCY"),
    // The same sheet for the coins' own list, which is the last one on the page.
    screenStill(
        "tooldetail_crypto_source_title", "tool/CURRENCY",
        seed = { repo.setSettingsDepth(SettingsDepth.EVERYTHING); repo.setCryptoEnabled(true) },
    ) {
        val add = rule.onAllNodesWithText("Add a provider").onLast()
        rule.bringIntoView(add)
        add.performClick()
        settle()
    },
    screenStill(
        "tooldetail_deepl_style_title", "provider/translate/deepl",
        seed = {
            repo.setSettingsDepth(SettingsDepth.EVERYTHING)
            repo.setDeepLApiKey("test-key")
            repo.setDeepLWrite(true)
        },
    ) { tap("Writing style") },
)
