package com.wasimaster.wmkeyboard.docshots

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performSemanticsAction
import com.wasimaster.wmkeyboard.core.clock.Alarm
import com.wasimaster.wmkeyboard.core.clock.ClockConfig
import com.wasimaster.wmkeyboard.core.clock.ClockData
import com.wasimaster.wmkeyboard.core.clock.ClockEngine
import com.wasimaster.wmkeyboard.core.clock.ClockPrefs
import com.wasimaster.wmkeyboard.core.clock.InsertFormat
import com.wasimaster.wmkeyboard.core.clock.Weekdays
import com.wasimaster.wmkeyboard.core.clock.WorldZone
import com.wasimaster.wmkeyboard.core.layout.Key
import com.wasimaster.wmkeyboard.core.layout.KeyAction
import com.wasimaster.wmkeyboard.core.media.gallery.GalleryQuality
import com.wasimaster.wmkeyboard.core.media.gallery.GallerySentHistory
import com.wasimaster.wmkeyboard.core.music.MusicCardStyle
import com.wasimaster.wmkeyboard.core.music.MusicHistory
import com.wasimaster.wmkeyboard.core.music.MusicLink
import com.wasimaster.wmkeyboard.core.music.MusicTextFormat
import com.wasimaster.wmkeyboard.core.music.SongMatch
import com.wasimaster.wmkeyboard.core.providers.ProviderChain
import com.wasimaster.wmkeyboard.core.providers.ProviderCredential
import com.wasimaster.wmkeyboard.core.providers.ProviderEntry
import com.wasimaster.wmkeyboard.core.providers.ProviderTool
import com.wasimaster.wmkeyboard.core.providers.ProviderType
import com.wasimaster.wmkeyboard.core.providers.ProviderTypes
import com.wasimaster.wmkeyboard.core.settings.CalcPage
import com.wasimaster.wmkeyboard.core.settings.CursorWordSteps
import com.wasimaster.wmkeyboard.core.settings.DigitShuffle
import com.wasimaster.wmkeyboard.core.settings.GalleryCaption
import com.wasimaster.wmkeyboard.core.settings.GalleryFallback
import com.wasimaster.wmkeyboard.core.settings.GalleryTapAction
import com.wasimaster.wmkeyboard.core.settings.MediaOpenOn
import com.wasimaster.wmkeyboard.core.settings.ProviderEdits
import com.wasimaster.wmkeyboard.core.settings.SearchResultTap
import com.wasimaster.wmkeyboard.core.settings.SpaceSwipeAction
import com.wasimaster.wmkeyboard.core.settings.ToolbarTool
import com.wasimaster.wmkeyboard.core.settings.WikiPlace
import com.wasimaster.wmkeyboard.core.settings.WikiSource
import com.wasimaster.wmkeyboard.core.settings.toolKeysOf
import com.wasimaster.wmkeyboard.core.tools.TextRepeat
import com.wasimaster.wmkeyboard.core.tools.TypingTestMode
import com.wasimaster.wmkeyboard.core.tools.speedtest.SpeedCardLayout
import com.wasimaster.wmkeyboard.core.tools.speedtest.SpeedCardSize
import com.wasimaster.wmkeyboard.core.tools.speedtest.SpeedCardStyle
import com.wasimaster.wmkeyboard.core.tools.speedtest.SpeedTestResult
import com.wasimaster.wmkeyboard.core.tools.speedtest.SpeedUnit
import com.wasimaster.wmkeyboard.ime.DeepLWriteUi
import com.wasimaster.wmkeyboard.ime.FindHistoryPrefs
import com.wasimaster.wmkeyboard.ime.PanelMode
import com.wasimaster.wmkeyboard.ime.PermissionBars
import com.wasimaster.wmkeyboard.ime.WMKeyboardService
import com.wasimaster.wmkeyboard.ime.WikiTarget
import com.wasimaster.wmkeyboard.ime.WikiUi
import com.wasimaster.wmkeyboard.ime.music.MusicPhase
import com.wasimaster.wmkeyboard.ime.music.MusicUi
import kotlinx.coroutines.flow.MutableStateFlow
import org.robolectric.Shadows.shadowOf

/** A stand-in song, from no real record. */
private val toolsBSong = SongMatch(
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

/** Puts one provider of [type] on [tool]'s list, set up with a made-up key, and nothing else. */
internal suspend fun Seed.toolsBProvider(tool: ProviderTool, type: ProviderType, url: String = "") {
    repo.saveProviders(
        ProviderEdits.Change(
            tool,
            ProviderChain(listOf(ProviderEntry(type.id))),
            listOf(ProviderCredential(id = type.id, typeId = type.id, apiKey = "docs", url = url)),
        ),
    )
}

// ---- Gallery ----

private fun toolsBGallery(kind: KbShot = KbShot(""), steps: KbSteps.() -> Unit = {}) = kind.copy(
    steps = {
        panel(PanelMode.GALLERY)
        pause(1500)
        settle()
        steps()
    },
).seededWith {
    photoLibrary()
    GallerySentHistory.get(context).clear()
}

/** Three photos picked, so the send bar with its chips is up. */
private fun toolsBPicked(kind: KbShot = KbShot(""), count: Int = 3, after: KbSteps.() -> Unit = {}) = toolsBGallery(kind) {
    repeat(count) { tap("Photo") }
    pause(500)
    settle()
    after()
}.seededWith { repo.updateGallery { it.copy(tapAction = GalleryTapAction.SELECT, cameraTile = false) } }

/** An Immich server on this machine: a month of photos and two albums. */
private suspend fun Seed.toolsBImmich() {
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

/** The first photo tapped, on the Immich server: a photo of the phone's own stays black in the viewer here. */
private fun toolsBTapped(action: GalleryTapAction) = typed {
    panel(PanelMode.GALLERY)
    pause(2500)
    settle()
    tap("Photo")
    pause(1500)
}.seededWith {
    toolsBImmich()
    repo.updateGallery { it.copy(tapAction = action) }
}

private val TOOLSB_GALLERY: List<HelpShot> = listOf(
    gallery(
        "gallery_tap_title",
        "gallery_tap_open" to toolsBTapped(GalleryTapAction.OPEN),
        "gallery_tap_select" to toolsBTapped(GalleryTapAction.SELECT),
        crop = HelpCrop.SCREEN,
    ),
    // The Screenshots album was the last one open, before the keyboard last started; it holds one picture.
    compare(
        "gallery_remember_album_title",
        // Here the page of Recents is in before the album is restored, and the grid keeps it. A change in
        // the library makes the panel read the album its header names.
        toolsBGallery {
            service.applicationContext.contentResolver
                .notifyChange(android.provider.MediaStore.Files.getContentUri("external"), null)
            pause(2500)
            settle()
        },
        off = { repo.updateGallery { it.copy(rememberAlbum = false, lastAlbum = "SCREENSHOTS") } },
        on = { repo.updateGallery { it.copy(rememberAlbum = true, lastAlbum = "SCREENSHOTS") } },
        crop = HelpCrop.KEYBOARD,
    ),
    still("gallery_album_sort_title", toolsBGallery { tap("Recents"); pause(600); tap("Sort albums"); pause(400) }, crop = HelpCrop.SCREEN),
    gallery(
        "gallery_quality_title",
        // Every thumbnail drawn before the capture, or the cut takes in the one still loading.
        "gallery_quality_original" to toolsBPicked { pause(2000); settle() }.seededWith { repo.updateGallery { it.copy(quality = GalleryQuality.ORIGINAL) } },
        "gallery_quality_hd" to toolsBPicked { pause(2000); settle() }.seededWith { repo.updateGallery { it.copy(quality = GalleryQuality.HD) } },
        "gallery_quality_small" to toolsBPicked { pause(2000); settle() }.seededWith { repo.updateGallery { it.copy(quality = GalleryQuality.SMALL) } },
        crop = HelpCrop.DIFF,
    ),
    still("gallery_max_selection_title", toolsBPicked(count = 6).seededWith { repo.updateGallery { it.copy(maxSelection = 5, columns = 6) } }),
    compare(
        "gallery_caption_title",
        toolsBPicked(),
        off = { repo.updateGallery { it.copy(caption = GalleryCaption.OFF) } },
        on = { repo.updateGallery { it.copy(caption = GalleryCaption.AFTER) } },
        labels = "gallery_caption_off" to "gallery_caption_after",
        crop = HelpCrop.KEYBOARD,
    ),
    // A plain text box takes no pictures: with Ask, the panel offers the ways left.
    still(
        "gallery_fallback_title",
        toolsBPicked(count = 1) { tap("Send 1 item", substring = true); pause(2500); settle() }
            .seededWith { repo.updateGallery { it.copy(fallback = GalleryFallback.ASK) } },
    ),
    toggle(
        "gallery_close_after_send_title",
        // The button is described by what it sends: "Send 1 item. Hold for more ways to send."
        toolsBPicked(KbShot("", mode = "chat"), count = 1) { tap("Send 1 item", substring = true); pause(3000); settle() },
        crop = HelpCrop.SCREEN,
    ) { on -> updateGallery { it.copy(closeAfterSend = on) } },
    toggle(
        "gallery_history_title",
        toolsBGallery().seededWith { GallerySentHistory.get(context).record(listOf(101L, 104L, 106L)) },
        crop = HelpCrop.KEYBOARD,
    ) { on -> updateGallery { it.copy(keepHistory = on, cameraTile = false) } },
    still(
        "gallery_immich_group",
        typed { panel(PanelMode.GALLERY); pause(2500); settle(); tap("Immich"); pause(1500) }.seededWith { toolsBImmich() },
        crop = HelpCrop.SCREEN,
    ),
    toggle(
        "gallery_immich_allow_delete_title",
        typed { panel(PanelMode.GALLERY); pause(2500); settle(); tap("Photo"); pause(1500) }.seededWith { toolsBImmich() },
        crop = HelpCrop.SCREEN,
    ) { on -> updateGallery { it.copy(immichAllowDelete = on) } },
)

// ---- GIFs, song recognition and the speed test ----

/** The song just heard, back on the Listen tab of the Music ID panel. */
private fun toolsBSongShown(kind: KbShot = KbShot(""), after: KbSteps.() -> Unit = {}) = kind.copy(
    steps = {
        panel(PanelMode.MUSIC_ID)
        pause(800)
        settle()
        tap("History", substring = true)
        tap("Sunset Drive")
        pause(1200)
        settle()
        after()
    },
).seededWith {
    val api = FakeApi(listOf(FakeApi.image("/cover")))
    MusicHistory.get(context).clear()
    MusicHistory.get(context).add(toolsBSong.copy(artUrl = api.base + "/cover/sunset.png"))
}

private fun toolsBSongText(label: String, format: MusicTextFormat) =
    label to toolsBSongShown { tap("Insert"); pause(500) }.seededWith { repo.setMusicTextFormat(format) }

private fun toolsBSongPicture(label: String, style: MusicCardStyle) =
    "=$label" to toolsBSongShown(KbShot("", mode = "chat")) {
        tap("Picture")
        pause(500)
        tap(label)
        pause(3000)
        settle()
        // Back to the letters, which leave room for the tallest card.
        panel(PanelMode.NONE)
        pause(500)
        settle()
        toolsBOverBoard()
    }.seededWith { repo.setMusicCardStyle(style) }

/**
 * Lifts the app's page by the keyboard's height. The keyboard here lies over
 * the page and the page is not told, so the end of a chat, where a picture just
 * sent stands, is under it.
 */
private fun KbSteps.toolsBOverBoard() {
    val window = android.view.inspector.WindowInspector.getGlobalWindowViews()
        .first { it.findViewById<android.view.View>(android.R.id.content) != null } as android.view.ViewGroup
    val page = window.findViewById<android.view.View>(android.R.id.content)
    val board = window.getChildAt(window.childCount - 1)
    // Less the clear band the keyboard's window keeps over the board.
    page.translationY = 130 * page.resources.displayMetrics.density - board.height
    pause(300)
}

/** The microphone is allowed and one recogniser is set up, so Listen really listens. */
private suspend fun Seed.toolsBListener() {
    grant(android.Manifest.permission.RECORD_AUDIO)
    toolsBProvider(ProviderTool.MUSIC, ProviderTypes.AUDD)
}

/**
 * Listening, with the whole of its [seconds] still to go. The microphone here
 * hands over a full clip at once, so the count is over before it can be drawn
 * and is put up by hand instead.
 */
private fun toolsBListening(seconds: Int) = typed {
    panel(PanelMode.MUSIC_ID)
    pause(800)
    settle()
    val held = WMKeyboardService::class.java.getDeclaredField("musicToolDelegate").apply { isAccessible = true }.get(service)
    val tool = requireNotNull((held as Lazy<*>).value)
    @Suppress("UNCHECKED_CAST")
    val ui = tool.javaClass.getDeclaredField("_state").apply { isAccessible = true }.get(tool) as MutableStateFlow<MusicUi>
    ui.value = ui.value.copy(phase = MusicPhase.Listening(level = 0.5f, secondsLeft = seconds))
    settle()
}.seededWith {
    toolsBListener()
    repo.setMusicNowPlayingFirst(false)
    repo.setMusicClipSeconds(seconds)
}

/** Music playing in another app, told to the media tools the way Android tells them. */
internal fun KbSteps.toolsBPlaying() {
    val listener = android.content.ComponentName(service, com.wasimaster.wmkeyboard.core.media.MediaNotificationListener::class.java)
    android.provider.Settings.Secure.putString(service.contentResolver, "enabled_notification_listeners", listener.flattenToString())
    val art = android.graphics.Bitmap.createBitmap(300, 300, android.graphics.Bitmap.Config.ARGB_8888)
    android.graphics.Canvas(art).drawColor(0xFF8B5CF6.toInt())
    val metadata = android.media.MediaMetadata.Builder()
        .putString(android.media.MediaMetadata.METADATA_KEY_TITLE, toolsBSong.title)
        .putString(android.media.MediaMetadata.METADATA_KEY_ARTIST, toolsBSong.artist)
        .putString(android.media.MediaMetadata.METADATA_KEY_ALBUM, toolsBSong.album)
        .putLong(android.media.MediaMetadata.METADATA_KEY_DURATION, 214_000L)
        .putBitmap(android.media.MediaMetadata.METADATA_KEY_ALBUM_ART, art)
        .build()
    val playing = android.media.session.PlaybackState.Builder()
        .setState(android.media.session.PlaybackState.STATE_PLAYING, 63_000L, 1f)
        .setActions(
            android.media.session.PlaybackState.ACTION_PLAY_PAUSE or
                android.media.session.PlaybackState.ACTION_SKIP_TO_NEXT or
                android.media.session.PlaybackState.ACTION_SKIP_TO_PREVIOUS,
        )
        .build()
    val session = android.media.session.MediaSession(service, "help")
    session.setMetadata(metadata)
    session.setPlaybackState(playing)
    session.isActive = true
    val controller = session.controller
    // Robolectric's controller does not hear its session; tell it directly.
    shadowOf(controller).setMetadata(metadata)
    shadowOf(controller).setPlaybackState(playing)
    for (context in listOf(service, service.applicationContext)) {
        shadowOf(context.getSystemService(android.media.session.MediaSessionManager::class.java)).addController(controller)
    }
}

/** A finished run from a made-up network, with the samples the card draws. */
private fun toolsBSpeedResult(upload: Boolean = true) = SpeedTestResult(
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

private val toolsBSpeedCard = typed { panel(PanelMode.SPEED_TEST); pause(2500); settle() }
    .seededWith { repo.setSpeedTestLastResult(toolsBSpeedResult().encode()) }

private val toolsBSpeedIdle = typed { panel(PanelMode.SPEED_TEST); pause(500) }.seededWith { repo.setSpeedTestLastResult("") }

private val TOOLSB_MEDIA: List<HelpShot> = listOf(
    compare(
        "tooldetail_media_open_on_title",
        docs("emoji/gif-panel-trending"),
        off = { repo.setMediaOpenOn(MediaOpenOn.NOTHING) },
        on = { repo.setMediaOpenOn(MediaOpenOn.TRENDING) },
        labels = "tooldetail_media_open_on_nothing" to "tooldetail_media_open_on_trending",
        crop = HelpCrop.KEYBOARD,
    ),
    // A search, the panel shut and opened again.
    toggle(
        "tooldetail_media_remember_search_title",
        docs("emoji/gif-panel-trending").copy(
            steps = {
                panel(PanelMode.GIF)
                pause(2000)
                settle()
                tap("Search", substring = true)
                type("cat")
                key(Key(label = "", action = KeyAction.Enter))
                pause(1500)
                panel(PanelMode.NONE)
                panel(PanelMode.GIF)
                pause(2000)
                settle()
            },
        ),
        crop = HelpCrop.KEYBOARD,
    ) { setMediaRememberSearch(it) },
    gallery(
        "music_text_format_title",
        toolsBSongText("=Title – Artist", MusicTextFormat.TITLE_ARTIST),
        toolsBSongText("=With album", MusicTextFormat.WITH_ALBUM),
        toolsBSongText("=Link", MusicTextFormat.LINK),
        toolsBSongText("=Now playing", MusicTextFormat.NOW_PLAYING),
        crop = HelpCrop.TEXT,
    ),
    gallery(
        "music_card_style_title",
        toolsBSongPicture("Cover", MusicCardStyle.COVER),
        toolsBSongPicture("Card", MusicCardStyle.CARD),
        toolsBSongPicture("Banner", MusicCardStyle.BANNER),
        toolsBSongPicture("Story", MusicCardStyle.STORY),
        crop = HelpCrop.SCREEN,
    ),
    compare(
        "music_open_link_title",
        // The panel's own buttons for the services carry no names, so the link itself is typed.
        toolsBSongShown { tap("Insert"); pause(500) }.seededWith { repo.setMusicTextFormat(MusicTextFormat.LINK) },
        off = { repo.setMusicOpenLink(null) },
        on = { repo.setMusicOpenLink(MusicLink.YOUTUBE_MUSIC) },
        labels = "=Not set" to "=YouTube Music",
        crop = HelpCrop.TEXT,
    ),
    gallery("music_clip_seconds_title", "=5 s" to toolsBListening(5), "=15 s" to toolsBListening(15)),
    toggle(
        "music_now_playing_first_title",
        typed {
            toolsBPlaying()
            panel(PanelMode.MUSIC_ID)
            pause(800)
            settle()
            tap("Listen for the song that is playing")
        }.seededWith { toolsBListener() },
        crop = HelpCrop.KEYBOARD,
    ) { setMusicNowPlayingFirst(it) },
    compare(
        "music_keep_history_title",
        typed { panel(PanelMode.MUSIC_ID); pause(800); settle(); tap("History", substring = true); pause(300) },
        off = {
            MusicHistory.get(context).clear()
            repo.setMusicKeepHistory(false)
        },
        on = {
            val history = MusicHistory.get(context)
            history.clear()
            val now = System.currentTimeMillis()
            history.add(toolsBSong.copy(title = "Paper Lanterns", artist = "Harbour Lights"), now - 3 * 86_400_000L)
            history.add(toolsBSong.copy(title = "Blue Hour", artist = "Northfield"), now - 86_400_000L)
            history.add(toolsBSong, now - 3_600_000L)
            repo.setMusicKeepHistory(true)
        },
        crop = HelpCrop.KEYBOARD,
    ),
    still("tooldetail_speed_run_group", toolsBSpeedIdle),
    still("tooldetail_speed_card_group", toolsBSpeedCard),
    // The dial says what a run will cost: it grows with the seconds.
    gallery(
        "tooldetail_speed_duration_title",
        "=5 s" to toolsBSpeedIdle.seededWith { repo.setSpeedTestDuration(5) },
        "=30 s" to toolsBSpeedIdle.seededWith { repo.setSpeedTestDuration(30) },
    ),
    compare(
        "tooldetail_speed_upload_title",
        typed { panel(PanelMode.SPEED_TEST); pause(2500); settle() },
        off = {
            repo.setSpeedTestUpload(false)
            repo.setSpeedTestLastResult(toolsBSpeedResult(upload = false).encode())
        },
        on = {
            repo.setSpeedTestUpload(true)
            repo.setSpeedTestLastResult(toolsBSpeedResult().encode())
        },
        crop = HelpCrop.KEYBOARD,
    ),
    gallery(
        "tooldetail_speed_unit_title",
        "=Mbps" to toolsBSpeedCard.seededWith { repo.setSpeedTestUnit(SpeedUnit.MBPS) },
        "=MB/s" to toolsBSpeedCard.seededWith { repo.setSpeedTestUnit(SpeedUnit.MBYTES) },
    ),
    gallery(
        "tooldetail_speed_card_style_title",
        "tooldetail_speed_style_theme" to toolsBSpeedCard.seededWith { repo.setSpeedTestCardStyle(SpeedCardStyle.THEME) },
        "tooldetail_speed_style_dark" to toolsBSpeedCard.seededWith { repo.setSpeedTestCardStyle(SpeedCardStyle.DARK) },
        "tooldetail_speed_style_light" to toolsBSpeedCard.seededWith { repo.setSpeedTestCardStyle(SpeedCardStyle.LIGHT) },
        "tooldetail_speed_style_gradient" to toolsBSpeedCard.seededWith { repo.setSpeedTestCardStyle(SpeedCardStyle.GRADIENT) },
        "tooldetail_speed_style_mono" to toolsBSpeedCard.seededWith { repo.setSpeedTestCardStyle(SpeedCardStyle.MONO) },
    ),
    gallery(
        "tooldetail_speed_card_size_title",
        "tooldetail_speed_size_square" to toolsBSpeedCard.seededWith { repo.setSpeedTestCardSize(SpeedCardSize.SQUARE) },
        "tooldetail_speed_size_portrait" to toolsBSpeedCard.seededWith { repo.setSpeedTestCardSize(SpeedCardSize.PORTRAIT) },
        "tooldetail_speed_size_story" to toolsBSpeedCard.seededWith { repo.setSpeedTestCardSize(SpeedCardSize.STORY) },
        "tooldetail_speed_size_wide" to toolsBSpeedCard.seededWith { repo.setSpeedTestCardSize(SpeedCardSize.WIDE) },
        "tooldetail_speed_size_sticker" to toolsBSpeedCard.seededWith { repo.setSpeedTestCardSize(SpeedCardSize.STICKER) },
    ),
    gallery(
        "tooldetail_speed_card_layout_title",
        "tooldetail_speed_layout_full" to toolsBSpeedCard.seededWith { repo.setSpeedTestCardLayout(SpeedCardLayout.FULL) },
        "tooldetail_speed_layout_gauge" to toolsBSpeedCard.seededWith { repo.setSpeedTestCardLayout(SpeedCardLayout.GAUGE) },
        "tooldetail_speed_layout_compact" to toolsBSpeedCard.seededWith { repo.setSpeedTestCardLayout(SpeedCardLayout.COMPACT) },
        "tooldetail_speed_layout_minimal" to toolsBSpeedCard.seededWith { repo.setSpeedTestCardLayout(SpeedCardLayout.MINIMAL) },
    ),
    // The address is a few small letters at the card's foot, so the cut is of those.
    // The wide card prints them largest, and short names keep the cut narrow, so the letters come out big.
    // The four tiles end higher over the foot than the full card's numbers, which the cut would slice.
    toggle(
        "tooldetail_speed_show_ip_title",
        toolsBSpeedCard.seededWith {
            repo.setSpeedTestCardSize(SpeedCardSize.WIDE)
            repo.setSpeedTestCardLayout(SpeedCardLayout.COMPACT)
            repo.setSpeedTestLastResult(toolsBSpeedResult().copy(isp = "Fiber", serverName = "").encode())
        },
        crop = HelpCrop.DIFF,
    ) { setSpeedTestShowIp(it) },
)

// ---- Clock ----

private val toolsBCities = listOf(
    WorldZone("Europe/London", "London"),
    WorldZone("Asia/Tokyo", "Tokyo"),
    WorldZone("America/New_York", "New York"),
)

private fun Seed.toolsBClock(tab: String = "clocks", change: ClockConfig.() -> ClockConfig = { this }) {
    ClockPrefs.update(context) { ClockConfig(zones = toolsBCities, hour24 = false, lastTab = tab).change() }
}

private fun toolsBClockShot(kind: String = "text", steps: KbSteps.() -> Unit = {}) = KbShot(
    "", kind = kind,
    steps = {
        panel(PanelMode.CLOCK)
        pause(500)
        settle()
        steps()
    },
)

/** The time typed in [format] by a hold on the phone's own clock, the first card with " · " in its words (its date and city). */
private fun toolsBInsertAs(label: String, format: InsertFormat) =
    "=$label" to toolsBClockShot { longPress(" · "); settle() }.seededWith { toolsBClock { copy(insertFormat = format.id) } }

/** The timers tab on its Pomodoro side, before a run. */
private fun toolsBPomodoro(label: String, change: ClockConfig.() -> ClockConfig) =
    "=$label" to toolsBClockShot { tap("Pomodoro"); settle() }.seededWith { toolsBClock("timers", change) }

private suspend fun Seed.toolsBAlarms() {
    grant(android.Manifest.permission.POST_NOTIFICATIONS)
    // The bars that ask for Android's grants stand over the list; hushed, as "Don't ask again" does.
    for (bar in listOf(PermissionBars.CLOCK_EXACT, PermissionBars.CLOCK_FULL_SCREEN, PermissionBars.CLOCK_NOTIFICATIONS)) PermissionBars.silence(context, bar)
    ClockEngine.update(context) {
        ClockData(
            alarms = listOf(
                Alarm(id = 1, hour = 7, minute = 0, days = Weekdays.WORKDAYS, label = "Wake up"),
                Alarm(id = 2, hour = 9, minute = 30, days = Weekdays.WEEKEND, label = "Swimming"),
                Alarm(id = 3, hour = 21, minute = 45, days = Weekdays.ALL, label = "Water the plants", enabled = false),
            ),
            lastId = 3,
        )
    }
}

private val TOOLSB_CLOCK: List<HelpShot> = listOf(
    gallery(
        "clock_insert_format_title",
        toolsBInsertAs("Time", InsertFormat.TIME),
        toolsBInsertAs("Time and place", InsertFormat.TIME_PLACE),
        toolsBInsertAs("Full date", InsertFormat.DATE_LONG),
        toolsBInsertAs("ISO 8601", InsertFormat.ISO),
        crop = HelpCrop.TEXT,
    ),
    compare(
        "clock_all_format_title",
        toolsBClockShot("multiline") { tap("Insert all clocks"); pause(300) },
        off = { toolsBClock { copy(allClocksFormat = "") } },
        // The line break at its end is what keeps the cities apart.
        on = { toolsBClock { copy(customFormats = listOf("{city}: {time}\n"), allClocksFormat = "{city}: {time}\n") } },
        labels = "clock_all_format_line" to "=A line for each city",
        crop = HelpCrop.SCREEN,
    ),
    compare(
        "clock_all_relative_title",
        toolsBClockShot("multiline") { tap("Best time"); tap("Insert"); pause(300) },
        off = { toolsBClock("planner") { copy(allClocksRelative = false) } },
        on = { toolsBClock("planner") { copy(allClocksRelative = true) } },
        crop = HelpCrop.SCREEN,
    ),
    // An alarm's editor, scrolled along to the snooze it takes from the setting.
    gallery(
        "clock_snooze_title",
        "=5 min" to toolsBClockShot { tap("Wake up"); settle(); drag("Weekends", dx = -1500f) }
            .seededWith { toolsBAlarms(); toolsBClock("alarms") { copy(snoozeMinutes = 5) } },
        "=20 min" to toolsBClockShot { tap("Wake up"); settle(); drag("Weekends", dx = -1500f) }
            .seededWith { toolsBAlarms(); toolsBClock("alarms") { copy(snoozeMinutes = 20) } },
    ),
    still("clock_alarms_group", toolsBClockShot().seededWith { toolsBAlarms(); toolsBClock("alarms") }),
    gallery(
        "clock_short_break_title",
        toolsBPomodoro("3 min") { copy(shortBreakMinutes = 3) },
        toolsBPomodoro("10 min") { copy(shortBreakMinutes = 10) },
    ),
    gallery(
        "clock_long_break_title",
        toolsBPomodoro("15 min") { copy(longBreakMinutes = 15) },
        toolsBPomodoro("30 min") { copy(longBreakMinutes = 30) },
    ),
    gallery(
        "clock_long_every_title",
        toolsBPomodoro("2 rounds") { copy(longBreakEvery = 2) },
        toolsBPomodoro("6 rounds") { copy(longBreakEvery = 6) },
    ),
    still("clock_pomodoro_group", toolsBClockShot { tap("Pomodoro"); settle(); tap("Start focus"); pause(600) }.seededWith { toolsBAlarms(); toolsBClock("timers") }),
    still("clock_planner_group", toolsBClockShot().seededWith { toolsBClock("planner") }),
)

private val TOOLSB_SCREENS_1: List<HelpScreen> = listOf(
    screenStill("clock_random_group", "clock", steps = { tap("New random reminder") }),
    screenStill("clock_grants_group", "tool/CLOCK", steps = { tap("Allow exact alarms") }),
    screenStill("music_providers_title", "tool/MUSIC_ID", steps = { tap("Add a provider") }),
    screenStill("tooldetail_speed_servers_group", "tool/SPEED_TEST", steps = { tap("Add a provider") }),
)

// ---- Cursor, selection and typing tools ----

/** [words] in the box and the Select word tool pressed at their end. */
private fun toolsBSelectWord(words: String) = KbShot("", text = words, steps = { tool(ToolbarTool.SELECT_WORD); pause(400) })

/** A toolbar of the few tools a picture is about. */
private fun toolsBToolbar(vararg tools: ToolbarTool): suspend Seed.() -> Unit = { repo.setToolbarTools(toolKeysOf(*tools)) }

/** The Wikipedia panel after a search, and [then] what is done with it. */
private fun toolsBWikiSearch(then: KbSteps.() -> Unit) = typed {
    panel(PanelMode.WIKIPEDIA)
    type("kotlin")
    key(Key(label = "", action = KeyAction.Enter))
    pause(1500)
    settle()
    then()
}.seededWith { fakeWeb() }

private const val TOOLSB_TEXT = "See you at the park on Sunday"

private fun toolsBCopies(times: Int) = List(times) { "ha" }.joinToString(" ", postfix = " ")

/** The incognito colour the settings page starts from. */
private const val TOOLSB_INCOGNITO_TINT = 0x66512DA8L

/** Web results with a short answer over them. */
private val toolsBAnswered = typed {
    tool(ToolbarTool.WEB_SEARCH)
    pause(500)
    type("speed of light")
    key(Key(label = "", action = KeyAction.Enter))
    pause(2000)
    settle()
}.seededWith {
    val api = FakeApi(
        listOf(
            FakeApi.json(
                "/search",
                """{"query":"speed of light","answers":["The speed of light in a vacuum is 299,792,458 metres per second."],""" +
                    """"results":[{"title":"Speed of light","url":"https://example.com/speed-of-light",""" +
                    """"content":"How fast light travels, and how it was first measured."},""" +
                    """{"title":"Light in water and glass","url":"https://example.com/refraction",""" +
                    """"content":"Why light slows down when it leaves the vacuum."}]}""",
            ),
        ),
    )
    repo.setSearxUrl(api.base)
}

/** The first web result tapped. */
internal fun toolsBResultTapped(): KbShot = docs("tools/web-search-results").let { shot ->
    shot.copy(
        steps = {
            shot.steps(this)
            tap("Coroutines basics", substring = true)
            pause(600)
        },
    )
}

private val TOOLSB_CURSOR: List<HelpShot> = listOf(
    gallery(
        "tooldetail_word_steps_title",
        "tooldetail_word_steps_spaces" to toolsBSelectWord("example.com/holiday-photos").seededWith { repo.setCursorWordSteps(CursorWordSteps.SPACES) },
        "tooldetail_word_steps_punctuation" to toolsBSelectWord("example.com/holiday-photos").seededWith { repo.setCursorWordSteps(CursorWordSteps.PUNCTUATION) },
        crop = HelpCrop.TEXT,
    ),
    toggle(
        "tooldetail_word_steps_capitals_title",
        toolsBSelectWord("openWeatherPage").seededWith { repo.setCursorWordSteps(CursorWordSteps.PUNCTUATION) },
        crop = HelpCrop.TEXT,
    ) { setCursorWordStopsAtCapitals(it) },
    toggle(
        "tooldetail_word_steps_digits_title",
        toolsBSelectWord("holiday2026").seededWith { repo.setCursorWordSteps(CursorWordSteps.PUNCTUATION) },
        crop = HelpCrop.TEXT,
    ) { setCursorWordStopsAtDigits(it) },
    compare(
        "tooldetail_find_history_title",
        // Through the tool: the panel opened by itself does not read the searches.
        typed { tool(ToolbarTool.FIND_REPLACE); pause(400) },
        off = { FindHistoryPrefs(context).enabled = false },
        on = {
            val history = FindHistoryPrefs(context)
            history.enabled = true
            history.clear()
            listOf("invoice", "Sunday", "meeting").forEach { history.record(it) }
        },
        crop = HelpCrop.KEYBOARD,
    ),
    compare(
        "tooldetail_repeat_recents_title",
        typed { panel(PanelMode.TEXT_REPEAT); pause(400) },
        off = { FindHistoryPrefs(context, FindHistoryPrefs.TEXT_REPEAT_FILE).enabled = false },
        on = {
            val history = FindHistoryPrefs(context, FindHistoryPrefs.TEXT_REPEAT_FILE)
            history.enabled = true
            history.clear()
            listOf("congratulations!", "🎉", "ha").forEach { history.record(it) }
        },
        crop = HelpCrop.KEYBOARD,
    ),
    toggle(
        "tooldetail_copy_cut_whole_title",
        KbShot("", text = TOOLSB_TEXT, steps = { tool(ToolbarTool.CUT); pause(400) }),
        crop = HelpCrop.TEXT,
    ) { setCopyCutWholeField(it) },
    toggle(
        "tooldetail_select_mode_taps_title",
        // Straight after each other: [KbSteps.tool] waits too long between two taps for them to be a double one.
        KbShot("", text = TOOLSB_TEXT, steps = {
            typingCaret(TOOLSB_TEXT.length - 2)
            repeat(2) { service.onToolTap(ToolbarTool.SELECT_MODE) }
            settle()
            pause(400)
        }),
        crop = HelpCrop.TEXT,
    ) { setSelectionModeMultiTap(it) },
    // Held down, the tool is lit for as long as the finger stays.
    still(
        "tooldetail_select_mode_hold_title",
        KbShot("", text = TOOLSB_TEXT, steps = { holdDescription("Selection mode") })
            .seededWith(toolsBToolbar(ToolbarTool.SELECT_MODE, ToolbarTool.CURSOR_LEFT, ToolbarTool.CURSOR_RIGHT, ToolbarTool.COPY))
            .seededWith { repo.setSelectionModeHold(true) },
    ),
    // With selection mode on, every repeat takes one more letter.
    toggle(
        "tooldetail_cursor_repeat_title",
        KbShot("", text = TOOLSB_TEXT, steps = { tool(ToolbarTool.SELECT_MODE); holdDescription("Left", 1600) })
            .seededWith(toolsBToolbar(ToolbarTool.CURSOR_LEFT, ToolbarTool.CURSOR_RIGHT, ToolbarTool.SELECT_MODE)),
        crop = HelpCrop.TEXT,
    ) { setCursorToolsRepeatOnHold(it) },
    compare(
        "tooldetail_cursor_repeat_toolbox_title",
        // The tool first in the grid: further down it is off the screen, and the hold lands on nothing.
        KbShot("", text = TOOLSB_TEXT, steps = { tool(ToolbarTool.SELECT_MODE); panel(PanelMode.TOOLBOX); pause(400); hold("Left", 1600) })
            .seededWith {
                repo.setToolboxHintDismissed(true)
                // The whole order: tools left out of a short one go in ahead of the ones it names.
                val first = toolKeysOf(ToolbarTool.CURSOR_LEFT, ToolbarTool.CURSOR_RIGHT)
                repo.setToolboxOrder(first + (com.wasimaster.wmkeyboard.core.settings.DefaultToolOrderKeys - first.toSet()))
            },
        off = { repo.setToolboxRepeat(ToolbarTool.CURSOR_LEFT, false) },
        on = { repo.setToolboxRepeat(ToolbarTool.CURSOR_LEFT, true) },
        crop = HelpCrop.TEXT,
    ),
    gallery(
        "tooldetail_numpad_shuffle_title",
        "tooldetail_numpad_shuffle_off" to docs("tools/numpad-panel").seededWith { repo.setNumpadDigitShuffle(DigitShuffle.OFF) },
        "tooldetail_numpad_shuffle_open" to docs("tools/numpad-panel").seededWith { repo.setNumpadDigitShuffle(DigitShuffle.EACH_OPEN) },
    ),
    toggle(
        "tooldetail_incognito_clipboard_title",
        typed {
            tool(ToolbarTool.INCOGNITO)
            copy("Gate code for the garden: use the blue door")
            pause(600)
            panel(PanelMode.CLIPBOARD)
            pause(600)
        },
        crop = HelpCrop.KEYBOARD,
    ) { setIncognitoPausesClipboard(it) },
    compare(
        "tooldetail_incognito_tint_title",
        typed { tool(ToolbarTool.INCOGNITO); pause(500) },
        off = { repo.setIncognitoTint(null) },
        on = { repo.setIncognitoTint(TOOLSB_INCOGNITO_TINT) },
        crop = HelpCrop.KEYBOARD,
    ),
    // After the tool is turned on and off again: Fancy text is still among the languages, or gone.
    toggle(
        "tooldetail_fancy_keep_title",
        typed {
            tool(ToolbarTool.FANCY)
            pause(1000)
            tool(ToolbarTool.FANCY)
            pause(1000)
            hold("Space")
        }.seededWith {
            repo.setEnabledLayoutIds(listOf("builtin_qwerty", "builtin_spanish", "builtin_french"))
            repo.setActiveLayoutId("builtin_qwerty")
            repo.setSpaceLongSwipe(SpaceSwipeAction.LANGUAGE)
        },
        crop = HelpCrop.KEYBOARD,
    ) { setFancyToolKeepsLanguage(it) },
    // The tool pressed once: it puts the chosen layout up at a tap.
    still(
        "tooldetail_custom_layout_layout_title",
        typed { tool(ToolbarTool.CUSTOM_LAYOUT); pause(600) }.seededWith {
            repo.setEnabledLayoutIds(listOf("builtin_qwerty", "asset_music"))
            repo.setActiveLayoutId("builtin_qwerty")
            repo.setCustomLayoutToolLayout("asset_music")
        },
    ),
    compare(
        "tooldetail_repeat_max_chars_title",
        docs("tools/text-repeat-panel"),
        off = { repo.setTextRepeatCount(1000); repo.setTextRepeatMaxChars(500) },
        on = { repo.setTextRepeatCount(1000); repo.setTextRepeatMaxChars(5000) },
        labels = "=500 characters" to "=5,000 characters",
        crop = HelpCrop.KEYBOARD,
    ),
    gallery(
        "tooldetail_repeat_chip_insert_title",
        *listOf(
            "tooldetail_repeat_chip_insert_replace" to TextRepeat.ChipInsert.REPLACE_RUN,
            "tooldetail_repeat_chip_insert_append" to TextRepeat.ChipInsert.APPEND,
        ).map { (label, insert) ->
            label to typed {
                type(toolsBCopies(4))
                pause(1500)
                tap("Repeat", substring = true)
                pause(500)
                tap("Insert")
                pause(500)
            }.seededWith { repo.setTextRepeatCount(8); repo.setTextRepeatChipInsert(insert) }
        }.toTypedArray(),
        crop = HelpCrop.TEXT,
    ),
    compare(
        "tooldetail_repeat_chip_after_title",
        typed { type(toolsBCopies(3)); pause(1500) },
        off = { repo.setSmartChipRepeatAfter(5) },
        on = { repo.setSmartChipRepeatAfter(3) },
        labels = "=After 5 times" to "=After 3 times",
    ),
    gallery(
        "toolai_typing_words_label",
        *listOf(10, 50).map { words ->
            "=$words words" to docs("tools/typing-test-panel").seededWith {
                repo.setTypingTestMode(TypingTestMode.WORDS)
                repo.setTypingTestWordCount(words)
            }
        }.toTypedArray(),
    ),
    // One of the test's words swiped: a stroke that types, or a finger that does nothing.
    toggle(
        "toolai_typing_glide_title",
        typed {
            panel(PanelMode.TYPING_TEST)
            pause(1500)
            typingState { it.copy(typingTest = it.typingTest.copy(words = TOOLSB_PROMPT)) }
            type("${TOOLSB_PROMPT[0]} ${TOOLSB_PROMPT[1]} ")
            glideStroke(TOOLSB_PROMPT[2], lift = false)
        }.seededWith {
            // Without the picker of near words, which opens over the keys and takes the trail away.
            repo.setGestureTyping(true)
            repo.setGestureAmbiguityPicker(false)
            repo.setGesturePostTypeCooldownMs(0)
            repo.setGestureTrailDurationMs(900)
        },
        crop = HelpCrop.KEYBOARD,
    ) { setTypingTestGlide(it) },
)

private const val TOOLSB_REQUEST = "Can you send me the file when you have time for it"

/** The typing test's words, the same ones in every picture. */
private val TOOLSB_PROMPT = listOf(
    "the", "morning", "train", "left", "on", "time", "and", "we", "found", "good", "seats", "by", "the", "window",
    "with", "some", "tea", "to", "share", "before", "the", "long", "ride", "home",
)

private val TOOLSB_LOOKUP: List<HelpShot> = listOf(
    toggle(
        "tooldetail_mediactl_pin_title",
        typed {
            toolsBPlaying()
            panel(PanelMode.MEDIA_CONTROL)
            pause(500)
            panel(PanelMode.NONE)
            pause(800)
        }.seededWith { repo.setMusicApps(setOf(context.packageName)) },
        crop = HelpCrop.KEYBOARD,
    ) { setMediaPinWhilePlaying(it) },
    // With it off the chip only offers to ask.
    toggle(
        "tooldetail_weather_auto_fetch_title",
        typed { type("will it rain"); typingEcho(); pause(2500); settle() }.seededWith {
            fakeWeb()
            repo.setWeatherLocation(23.8103f, 90.4125f, "Dhaka")
        },
    ) { setWeatherAutoFetch(it) },
    // The moon is under the last row of figures, so the panel is scrolled to it.
    toggle(
        "tooldetail_weather_moon_title",
        docs("tools/weather-panel-ready").let { shot ->
            shot.copy(steps = {
                shot.steps(this)
                rule.onNode(hasScrollAction() and hasAnyDescendant(hasText("humidity")))
                    .performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 300f) }
                settle()
            })
        },
        crop = HelpCrop.KEYBOARD,
    ) { setWeatherShowMoon(it) },
    toggle("tooldetail_dictionary_auto_title", docs("tools/dictionary-entry"), crop = HelpCrop.KEYBOARD) { setDictionaryAutoLookup(it) },
    toggle("tooldetail_search_answer_title", toolsBAnswered, crop = HelpCrop.KEYBOARD) { setSearchShowAnswer(it) },
    gallery(
        "tooldetail_search_open_browser_title",
        "tooldetail_search_tap_menu" to toolsBResultTapped().seededWith { repo.setSearchResultTap(SearchResultTap.MENU) },
        "tooldetail_search_tap_insert" to toolsBResultTapped().seededWith { repo.setSearchResultTap(SearchResultTap.INSERT) },
        crop = HelpCrop.SCREEN,
    ),
    gallery(
        "tooldetail_wiki_source_title",
        "tooldetail_wiki_source_online" to toolsBWikiSearch { }.seededWith { repo.setWikiSource(WikiSource.ONLINE) },
        "tooldetail_wiki_source_files" to toolsBWikiSearch {
            // There is no offline file here, so what a search of one finds is put in by hand, as the search would.
            typingState {
                it.copy(
                    wiki = WikiUi.SearchResults(
                        listOf("Kotlin (programming language)", "Kotlin Island", "Kronstadt").map { title ->
                            WikiTarget(title, "", "Wikipedia, 2026-10-15")
                        },
                        "kotlin",
                        WikiPlace.FILES,
                    ),
                )
            }
        }.seededWith { repo.setWikiSource(WikiSource.FILES) },
    ),
    toggle(
        "tooldetail_wiki_markdown_title",
        // A field of several lines: one line would scroll to the end and hide where the link starts.
        docs("tools/wikipedia-article").let { shot ->
            shot.copy(kind = "multiline", steps = { shot.steps(this); tap("Insert link"); pause(500) })
        },
        crop = HelpCrop.TEXT,
    ) { setWikiLinksMarkdown(it) },
    toggle(
        "tooldetail_calc_paper_title",
        typed { panel(PanelMode.CALCULATOR); pause(400); type("(1+2)/(3+4)"); pause(500) }.seededWith { repo.setCalcOpenOn(CalcPage.SCIENTIFIC) },
        crop = HelpCrop.KEYBOARD,
    ) { setCalcPaper(it) },
    toggle(
        "tooldetail_calc_group_title",
        typed { panel(PanelMode.CALCULATOR); pause(400); type("1234567*2"); pause(500) },
        crop = HelpCrop.KEYBOARD,
    ) { setCalcGroupDigits(it) },
    gallery(
        "tooldetail_calc_open_on_title",
        *listOf(
            "=Calculator" to CalcPage.CALCULATOR,
            "=Scientific" to CalcPage.SCIENTIFIC,
            "=Graph" to CalcPage.GRAPH,
            "=Elements" to CalcPage.ELEMENTS,
        ).map { (label, page) ->
            label to typed { panel(PanelMode.CALCULATOR); pause(600) }.seededWith { repo.setCalcOpenOn(page) }
        }.toTypedArray(),
    ),
    toggle(
        "tooldetail_deepl_write_title",
        KbShot("", text = TOOLSB_REQUEST, steps = {
            panel(PanelMode.GRAMMAR)
            pause(1500)
            // What DeepL answers once it is asked, which only the setting lets happen.
            typingState { state ->
                val answer = DeepLWriteUi(TOOLSB_REQUEST, "Could you send me the file when you have a moment?", working = false)
                state.copy(
                    grammar = state.grammar.copy(
                        sourceText = TOOLSB_REQUEST, checking = false, checkedOnce = true, available = true,
                        moduleHint = null, notice = null,
                        rephrase = answer.takeIf { state.settings.translate.deepl.write },
                    ),
                )
            }
        }).seededWith { repo.setDeepLApiKey("test-key") },
        crop = HelpCrop.KEYBOARD,
    ) { setDeepLWrite(it) },
)

/** Help pictures for the rest of the tools: on the keyboard. */
internal val HELP_TOOLSB: List<HelpShot> = TOOLSB_GALLERY + TOOLSB_MEDIA + TOOLSB_CLOCK + TOOLSB_CURSOR +
    TOOLSB_LOOKUP + TOOLSB_LOCATION + TOOLSB_HOME + TOOLSB_KDE + TOOLSB_SEND + TOOLSB_BROWSER + TOOLSB_DAYS

/** Help pictures for the rest of the tools: in the settings app. */
internal val SCREENS_TOOLSB: List<HelpScreen> = TOOLSB_SCREENS_1 + TOOLSB_SCREENS_2 + TOOLSB_SCREENS_3
