package com.wasimaster.wmkeyboard.docshots

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentProvider
import android.content.ContentValues
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.res.AssetFileDescriptor
import android.database.Cursor
import android.database.MatrixCursor
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.ShapeDrawable
import android.graphics.drawable.shapes.OvalShape
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performTouchInput
import com.wasimaster.wmkeyboard.core.clipboard.ClipboardStore
import com.wasimaster.wmkeyboard.core.clock.ClockPrefs
import com.wasimaster.wmkeyboard.core.layout.Key
import com.wasimaster.wmkeyboard.core.layout.KeyAction
import com.wasimaster.wmkeyboard.core.settings.BoardCorner
import com.wasimaster.wmkeyboard.core.settings.GlideCommitColor
import com.wasimaster.wmkeyboard.core.settings.GlideCommitColorScope
import com.wasimaster.wmkeyboard.core.settings.GlideDrawnLetters
import com.wasimaster.wmkeyboard.core.settings.LanguageDetectionStrength
import com.wasimaster.wmkeyboard.core.settings.NextWordAmount
import com.wasimaster.wmkeyboard.core.settings.NextWordSuggestions
import com.wasimaster.wmkeyboard.core.settings.RecentWordPlacement
import com.wasimaster.wmkeyboard.core.settings.SettingsDepth
import com.wasimaster.wmkeyboard.core.settings.ToolbarPlacement
import com.wasimaster.wmkeyboard.core.settings.ToolbarTool
import com.wasimaster.wmkeyboard.core.theme.GradientSpec
import com.wasimaster.wmkeyboard.core.theme.ThemeSpec
import com.wasimaster.wmkeyboard.core.ui.LongWordFit
import com.wasimaster.wmkeyboard.ime.PanelMode
import com.wasimaster.wmkeyboard.ime.PasswordManagerUi
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import java.io.File

/*
 * Help pictures whose first try came out the same in both frames. What was
 * missing was mostly one of two things: the time the engine needs to load and
 * answer on its own threads ([retryWords]), or a theme in which the board can
 * be told from the app behind it ([retryBold]).
 */

// ---------------------------------------------------------------- what the shots are made of

/** Types [text] once the dictionary has loaded, and waits for the strip to answer it. */
private fun retryWords(text: String, kind: String = "text", then: KbSteps.() -> Unit = {}) = KbShot("", kind = kind, steps = {
    pause(1500)
    type(text)
    pause(1500)
    settle()
    then()
})

/** [retryWords] with the caret reported behind [text], as an app does: until then the strip stands aside for the toolbar. */
private fun retryAnswered(text: String, then: KbSteps.() -> Unit = {}) = KbShot("", steps = {
    pause(1500)
    type(text)
    typingEcho()
    pause(1500)
    settle()
    then()
})

/** A board, a bar and tool buttons in colours that cannot be taken for the page behind. */
private val retryTheme = ThemeSpec(id = "docs-theme-retry", name = "Harbour").copy(
    dark = true,
    boardBackground = 0xFF3E6FB0,
    keyBackground = 0xFFFFFFFF,
    keyText = 0xFF1B1C1E,
    modifierKeyBackground = 0xFFD5E3F7,
    modifierKeyText = 0xFF1B3B66,
    toolCircleBackground = 0xFFFFFFFF,
    toolbarIcon = 0xFF1B3B66,
    suggestionText = 0xFFFFFFFF,
    secondarySuggestionText = 0xFFFFFFFF,
)

/** Five slots on the strip, and words too long for a fifth of it. */
private suspend fun Seed.retryLongWords() {
    lexicon(
        "internationalization" to 300, "internationalizations" to 250,
        "internationalizing" to 220, "internationalized" to 200,
    )
    repo.setSuggestionSlotCount(5)
}

/** [base] in [retryTheme]. */
private fun retryBold(base: KbShot = KbShot("", mode = "blank")): KbShot = base.seededWith {
    repo.upsertCustomTheme(retryTheme)
    repo.setKeyboardThemeId(retryTheme.id)
}

/** Glide typing on, without the wait or the question that a picture of one stroke has no time for. */
private fun retryGlide(steps: KbSteps.() -> Unit) = KbShot("", seed = {
    repo.setGestureTyping(true)
    repo.setGestureAmbiguityPicker(false)
    repo.setGesturePostTypeCooldownMs(0)
    repo.setGestureTrailDurationMs(900)
}, steps = steps)

/** A glide of "hello" with the finger still down, the colour it would commit in being red. */
private val retryGliding = retryGlide { glideStroke("hello", lift = false) }
    .seededWith { repo.setSuggestionPrimaryColor(0xFFE53935) }

/** A stroke that spells no word, lifted. */
private const val RETRY_LETTERS = "plok"

/** An app with a plain round icon in [colour], so a clip has somewhere to say it came from. */
private fun Seed.retryApp(label: String, pkg: String, colour: Int) {
    val packages = shadowOf(context.packageManager)
    packages.installPackage(
        PackageInfo().apply {
            packageName = pkg
            applicationInfo = ApplicationInfo().apply {
                packageName = pkg
                name = label
                nonLocalizedLabel = label
            }
        },
    )
    packages.setApplicationIcon(
        pkg,
        ShapeDrawable(OvalShape()).apply {
            paint.color = colour
            intrinsicWidth = 144
            intrinsicHeight = 144
        },
    )
}

/**
 * Three clips copied in other apps. The keyboard looks up the app while it
 * takes a clip in, and with [sources] off it keeps none, so the history is
 * written here the way each choice would have left it.
 */
private suspend fun Seed.retryClips(sources: Boolean) {
    repo.setClipboardTrackSource(sources)
    retryApp("Messages", "com.example.messages", 0xFF10B981.toInt())
    retryApp("Notes", "com.example.notes", 0xFFF59E0B.toInt())
    retryApp("Maps", "com.example.maps", 0xFF4C8DF6.toInt())
    val file = File(context.filesDir, "clipboard/history.json")
    file.delete()
    file.parentFile?.mkdirs()
    val store = ClipboardStore(file)
    val now = System.currentTimeMillis()
    fun clip(text: String, label: String, pkg: String, minutesAgo: Int) {
        store.add(
            text,
            sourceApp = label.takeIf { sources },
            now = now - minutesAgo * 60_000L,
            sourcePackage = pkg.takeIf { sources },
        )
    }
    clip("14 Station Road, second floor", "Maps", "com.example.maps", 12)
    clip("Milk, bread, two lemons", "Notes", "com.example.notes", 8)
    clip("See you at the station at six", "Messages", "com.example.messages", 3)
    store.save()
}

/** Ten results for one search: more than the four every other picture searches in. */
private val RETRY_RESULTS: String = listOf(
    "A guide to growing tomatoes" to "Sow indoors in early spring and plant out after the last frost.",
    "Tomato varieties compared" to "Cherry, plum and beefsteak side by side.",
    "Watering tomatoes" to "Water the soil and not the leaves, in the morning.",
    "Why tomato leaves curl" to "Heat, wind and too much water are the usual reasons.",
    "Tomatoes in pots" to "A pot of thirty centimetres is enough for one plant.",
    "Feeding tomatoes" to "Start with a weekly feed once the first fruit has set.",
    "Pruning tomatoes" to "Pinch out the side shoots of cordon plants.",
    "Greenhouse tomatoes" to "Open the vents on warm days.",
    "Saving tomato seed" to "Rinse, dry on paper and store somewhere cool.",
    "When to pick tomatoes" to "Pick when the colour is even and the fruit gives a little.",
).withIndex().joinToString(",", """{"results":[""", "]}") { (i, result) ->
    """{"title":"${result.first}","url":"https://garden$i.example.com/tomatoes","content":"${result.second}"}"""
}

/** A library long enough to need the scroll handle: plain coloured photos, one for every day back from today. */
class RetryMediaProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun query(uri: Uri, projection: Array<out String>?, queryArgs: Bundle?, cancellationSignal: CancellationSignal?): Cursor =
        rows(uri, projection)

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor =
        rows(uri, projection)

    private fun rows(uri: Uri, projection: Array<out String>?): Cursor {
        val columns = projection?.takeIf { it.isNotEmpty() }?.map { it }?.toTypedArray()
            ?: arrayOf(MediaStore.Files.FileColumns._ID)
        val cursor = MatrixCursor(columns)
        val one = uri.lastPathSegment?.toLongOrNull()
        val now = System.currentTimeMillis()
        for (id in FIRST until FIRST + COUNT) {
            if (one != null && one != id) continue
            val taken = now - (id - FIRST) * 86_400_000L
            cursor.addRow(
                columns.map<String, Any?> { column ->
                    when (column) {
                        "_id" -> id
                        "media_type" -> 1
                        "mime_type" -> "image/jpeg"
                        "_display_name" -> "IMG_$id.jpg"
                        "width", "height" -> 1200
                        "_size" -> 2_400_000L
                        "date_added", "date_modified" -> taken / 1000
                        "datetaken" -> taken
                        "orientation", "is_favorite" -> 0
                        "bucket_id" -> "1"
                        "bucket_display_name" -> "Camera"
                        "relative_path" -> "DCIM/Camera/"
                        "_data" -> "/storage/emulated/0/DCIM/IMG_$id.jpg"
                        else -> null
                    }
                }.toTypedArray(),
            )
        }
        return cursor
    }

    override fun openTypedAssetFile(uri: Uri, mimeTypeFilter: String, opts: Bundle?, signal: CancellationSignal?): AssetFileDescriptor =
        AssetFileDescriptor(openFile(uri, "r"), 0, AssetFileDescriptor.UNKNOWN_LENGTH)

    override fun openTypedAssetFile(uri: Uri, mimeTypeFilter: String, opts: Bundle?): AssetFileDescriptor =
        openTypedAssetFile(uri, mimeTypeFilter, opts, null)

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val id = uri.lastPathSegment?.toLongOrNull() ?: FIRST
        val file = File(context!!.cacheDir, "retry-media-$id.jpg")
        if (!file.exists()) file.outputStream().use { draw(id).compress(Bitmap.CompressFormat.JPEG, 85, it) }
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun getType(uri: Uri): String = "image/jpeg"
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0

    /** A ball on a plain ground, both in a hue of [id]'s own. */
    private fun draw(id: Long): Bitmap {
        val hue = (id * 47 % 360).toFloat()
        val bitmap = Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.HSVToColor(floatArrayOf(hue, 0.35f, 0.95f)))
        val ball = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.HSVToColor(floatArrayOf((hue + 40) % 360, 0.6f, 0.7f)) }
        canvas.drawCircle(110f + (id % 4) * 28f, 170f, 74f, ball)
        return bitmap
    }

    companion object {
        const val FIRST = 501L
        const val COUNT = 90L
    }
}

private fun Seed.retryPhotos() {
    shadowOf(context.applicationContext as Application).grantPermissions(
        android.Manifest.permission.READ_MEDIA_IMAGES,
        android.Manifest.permission.READ_MEDIA_VIDEO,
        android.Manifest.permission.READ_EXTERNAL_STORAGE,
    )
    Robolectric.setupContentProvider(RetryMediaProvider::class.java, MediaStore.AUTHORITY)
}

/** Drags the open gallery up by its first photo and keeps the finger down: the scroll handle shows only while it moves. */
private fun KbSteps.retryScrollPhotos() {
    rule.onAllNodesWithContentDescription("Photo").onFirst().performTouchInput {
        down(center)
        repeat(12) { moveBy(Offset(0f, -40f)) }
    }
    settle()
}

/** Puts photo 101 of [photoLibrary] on the clipboard, as an app's own Copy does. */
private fun KbSteps.retryCopyPhoto() {
    val photo = Uri.parse("content://${MediaStore.AUTHORITY}/external/images/media/101")
    service.getSystemService(ClipboardManager::class.java)
        .setPrimaryClip(ClipData("", arrayOf("image/jpeg"), ClipData.Item(photo)))
    pause(1500)
    settle()
}

// ---------------------------------------------------------------- the bar, the board, the panels

private val RETRY_BOARD: List<HelpShot> = listOf(
    // Seen only when a word outgrows its slot: five slots, and one way of fitting at a time.
    compare(
        "appearance_narrowest_letters_title",
        retryWords("internationaliz").seededWith {
            retryLongWords()
            repo.setSuggestionLongWords(LongWordFit.NARROW_ONLY)
        },
        off = { repo.setSuggestionNarrowestLetters(0.5f) },
        on = { repo.setSuggestionNarrowestLetters(1f) },
        labels = "=50%" to "=100%",
    ),
    compare(
        "appearance_smallest_text_title",
        retryWords("internationaliz").seededWith {
            retryLongWords()
            repo.setSuggestionLongWords(LongWordFit.SHRINK_ONLY)
        },
        off = { repo.setSuggestionSmallestText(0.5f) },
        on = { repo.setSuggestionSmallestText(1f) },
        labels = "=50%" to "=100%",
    ),
    // Slots of equal width swallow the spacing; a strip that scrolls shows it.
    compare(
        "appearance_suggestion_spacing_title",
        retryWords("cons").seededWith { repo.setSuggestionScrollable(true) },
        off = { repo.setSuggestionChipPadding(0) },
        on = { repo.setSuggestionChipPadding(24) },
        labels = "=0 dp" to "=24 dp",
    ),
    compare(
        "appearance_tool_circle_title", retryBold(),
        off = { repo.setToolCircleRadiusDp(0) },
        on = { repo.setToolCircleRadiusDp(20) },
        labels = "common_off" to "=20 dp",
    ),
    // Off alone moves the button to the strip when there is no other: the picture is of having none.
    compare(
        "appearance_toolbar_bar_toolbox_title",
        off = { repo.setToolbarBarToolbox(false, onlyOne = true) },
        on = { repo.setToolbarBarToolbox(true) },
    ),
    compare(
        "appearance_toolbar_padding_top_title",
        // Rows of one flat colour over the tools are cut off as empty, the padding with them; a gradient's are not.
        retryBold().seededWith {
            repo.upsertCustomTheme(retryTheme.copy(boardGradient = GradientSpec(listOf(0xFF3E6FB0, 0xFF24528F), angleDeg = 0f)))
        },
        off = { repo.setToolbarPaddingTopDp(0) },
        on = { repo.setToolbarPaddingTopDp(24) },
        crop = HelpCrop.KEYBOARD, labels = "=0 dp" to "=24 dp", aboveDp = 24,
    ),
    // Asked only where the tools have a row of their own.
    toggle(
        "appearance_toolbar_show_strip_title",
        retryWords("hello").seededWith { repo.setToolbarPlacement(ToolbarPlacement.ALWAYS_ROW) },
        crop = HelpCrop.KEYBOARD,
    ) { setToolbarShowStrip(it) },
    compare(
        "appearance_toolbox_page_size_title",
        KbShot("", seed = {
            repo.setToolboxPaginate(true)
            repo.setToolboxHintDismissed(true)
        }, steps = { panel(PanelMode.TOOLBOX); settle() }),
        off = { repo.setToolboxPageSize(8) },
        on = { repo.setToolboxPageSize(16) },
        crop = HelpCrop.KEYBOARD, labels = "=8" to "=16",
    ),
    // Only a picture tells the two apart: text is kept either way.
    toggle(
        "clipboard_text_only_title",
        KbShot("", seed = { photoLibrary() }, steps = {
            copy("See you at the station at six")
            retryCopyPhoto()
            panel(PanelMode.CLIPBOARD)
            pause(1500)
            settle()
        }),
        crop = HelpCrop.KEYBOARD,
    ) { setClipboardTextOnly(it) },
    compare(
        "clipboard_track_source_title",
        typed { panel(PanelMode.CLIPBOARD); pause(1000); settle() },
        off = { retryClips(sources = false) },
        on = { retryClips(sources = true) },
        crop = HelpCrop.KEYBOARD,
    ),
    // The countdown shows in the Pomodoro mode of the timers, not in the plain timer.
    compare(
        "clock_focus_title", docs("tools/clock-pomodoro"),
        off = { ClockPrefs.update(context) { it.copy(focusMinutes = 25) } },
        on = { ClockPrefs.update(context) { it.copy(focusMinutes = 50) } },
        crop = HelpCrop.KEYBOARD, labels = "=25 min" to "=50 min",
    ),
    toggle(
        "gallery_scrubber_title",
        KbShot("", mode = "blank", seed = { retryPhotos() }, steps = {
            panel(PanelMode.GALLERY)
            pause(1500)
            settle()
            retryScrollPhotos()
        }),
        crop = HelpCrop.KEYBOARD,
    ) { on -> updateGallery { it.copy(dateScrubber = on) } },
    // Rows that come out uneven, and an order that several rows make visible.
    toggle(
        "keypress_alternates_balanced_title",
        typed { hold("a") }.seededWith { repo.setAlternatesColumns(6) },
        crop = HelpCrop.KEYBOARD, aboveDp = 140,
    ) { setAlternatesBalanced(it) },
    toggle(
        "keypress_alternates_nearest_title",
        typed { hold("a") }.seededWith { repo.setAlternatesColumns(3) },
        crop = HelpCrop.KEYBOARD, aboveDp = 140,
    ) { setAlternatesNearestFirst(it) },
    // The band matters to the top row of a board with nothing above it.
    toggle(
        "keypress_popup_window_band_title",
        typed { press("5") }.seededWith {
            repo.setToolbarEnabled(false)
            repo.setNumberRow(true)
            repo.setKeyPopup(true)
        },
        crop = HelpCrop.KEYBOARD, aboveDp = 72,
    ) { setKeyPopupWindowBand(it) },
    compare(
        "layout_board_corner_top_title", retryBold(),
        off = { repo.setBoardCornerTopDp(0) },
        on = { repo.setBoardCornerTopDp(28) },
        crop = HelpCrop.KEYBOARD, labels = "=0 dp" to "=28 dp",
    ),
    compare(
        "layout_board_corner_bottom_title", retryBold(),
        off = { repo.setBoardCornerBottomDp(0) },
        on = { repo.setBoardCornerBottomDp(28) },
        crop = HelpCrop.KEYBOARD, labels = "=0 dp" to "=28 dp",
    ),
    compare(
        "layout_board_corners_title",
        retryBold().seededWith {
            repo.setBoardCornerTopDp(28)
            repo.setBoardCornerBottomDp(28)
        },
        off = { repo.setBoardCorners(BoardCorner.entries.toSet()) },
        on = { repo.setBoardCorners(setOf(BoardCorner.TOP_LEFT, BoardCorner.TOP_RIGHT)) },
        crop = HelpCrop.KEYBOARD, labels = "=All four" to "=Top two",
    ),
    compare(
        "layout_board_inverse_corner_title", retryBold(),
        off = { repo.setBoardInverseCornerDp(0) },
        on = { repo.setBoardInverseCornerDp(24) },
        crop = HelpCrop.KEYBOARD, labels = "common_off" to "=24 dp", aboveDp = 40,
    ),
    // QWERTY has its globe in that place already; this layout puts it right of the spacebar.
    toggle(
        "layout_globe_in_one_place_title",
        KbShot("", seed = {
            layout("asset_kmn_sil_colombia_venezuela")
            repo.setGlobeAsEmoji(false)
            repo.setShowGlobeKey(true)
        }),
        crop = HelpCrop.KEYBOARD,
    ) { setGlobeInOnePlace(it) },
    toggle(
        "layout_symbols_return_title",
        typed { type("ready"); typingPress(KeyAction.Symbols); type("?"); settle() },
        crop = HelpCrop.KEYBOARD,
    ) { setSymbolsReturnToLetters(it) },
    // With no words yet, the row keeps its place or gives it up. The round corners
    // mark the board's top: a flat empty row there would be cut from the picture.
    toggle(
        "rows_recent_words_steady_title",
        retryBold().seededWith {
            repo.setBoardCornerTopDp(24)
            repo.setRecentWordBar(true)
            repo.setRecentWordPlacement(RecentWordPlacement.OWN_ROW)
        },
        crop = HelpCrop.KEYBOARD, aboveDp = 24,
    ) { setRecentWordSteady(it) },
)

// ---------------------------------------------------------------- the tools

private val RETRY_TOOLS: List<HelpShot> = listOf(
    // A third of something, which no number of places finishes; the answer shows before "=".
    compare(
        "tooldetail_calc_precision_title",
        typed { panel(PanelMode.CALCULATOR); type("2/3"); settle() },
        off = { repo.setCalcPrecision(2) },
        on = { repo.setCalcPrecision(10) },
        crop = HelpCrop.KEYBOARD, labels = "=2" to "=10",
    ),
    // The bar draws its tools plain unless it is told to use their colours.
    compare(
        "tooldetail_icon_colour_start_title",
        KbShot("", seed = { repo.setToolbarPinnedToolColors(true) }),
        off = { },
        on = {
            repo.setToolColor(ToolbarTool.CLIPBOARD, 0xFFE53935)
            repo.setToolColor(ToolbarTool.EMOJI, 0xFF43A047)
        },
        crop = HelpCrop.KEYBOARD, labels = "common_default" to "common_custom",
    ),
    compare(
        "tooldetail_icon_colour_end_title",
        KbShot("", seed = {
            repo.setToolbarPinnedToolColors(true)
            repo.setToolIconGradients(true)
            repo.setToolColor(ToolbarTool.CLIPBOARD, 0xFFE53935)
        }),
        off = { },
        on = { repo.setToolColorEnd(ToolbarTool.CLIPBOARD, 0xFF1E88E5) },
        crop = HelpCrop.KEYBOARD, labels = "common_default" to "common_custom",
    ),
    // Apps have to have been opened: turning the setting on after them would forget none.
    compare(
        "tooldetail_launcher_recents_title", docs("tools/app-launcher-grid"),
        off = { repo.setLauncherRecentsEnabled(false) },
        on = {
            repo.setLauncherRecentsEnabled(true)
            for (app in listOf("weather", "music", "notes")) repo.addLauncherRecent("com.example.$app")
        },
        crop = HelpCrop.KEYBOARD,
    ),
    // On a light board the lit and the dark side of the moon are nearly one colour.
    // The moon is today's: on a night of full or new moon both frames are the same, so render it on another.
    toggle(
        "tooldetail_moon_southern_title",
        docs("tools/moon-phase-panel").seededWith {
            repo.upsertCustomTheme(retryNight)
            repo.setKeyboardThemeId(retryNight.id)
        },
        crop = HelpCrop.KEYBOARD,
    ) { setMoonSouthernHemisphere(it) },
    // QWERTY brings a number pad of its own, which this setting does not change; Colemak does not.
    toggle(
        "tooldetail_numpad_calc_title",
        KbShot("", seed = { layout("builtin_colemak") }, steps = { panel(PanelMode.NUMPAD); settle() }),
        crop = HelpCrop.KEYBOARD,
    ) { setNumpadCalculatorLayout(it) },
    compare(
        "tooldetail_search_count_title",
        KbShot("", seed = {
            fakeWeb()
            repo.setSearxUrl(FakeApi(listOf(FakeApi.json("/search", RETRY_RESULTS))).base)
        }, steps = {
            panel(PanelMode.WEB_SEARCH)
            type("growing tomatoes")
            key(Key(label = "", action = KeyAction.Enter))
            pause(1500)
            settle()
        }),
        off = { repo.setSearchResultCount(1) },
        on = { repo.setSearchResultCount(10) },
        crop = HelpCrop.KEYBOARD, labels = "=1" to "=10",
    ),
    // Feet have inches to go into; the units the panel opens on have no smaller one.
    toggle(
        "tooldetail_units_compound_title",
        KbShot("", seed = { repo.setUnitConvertLast("Length|m|ft") }, steps = {
            panel(PanelMode.UNIT_CONVERT)
            type("2")
            pause(500)
            settle()
        }),
        crop = HelpCrop.KEYBOARD,
    ) { setCompoundUnits(it) },
)

/** [retryTheme] at night, for what is drawn in light on dark. */
private val retryNight: ThemeSpec
    get() = retryTheme.copy(
        id = "docs-theme-night",
        name = "Night",
        boardBackground = 0xFF101318,
        keyBackground = 0xFF2A2F38,
        keyText = 0xFFF2F4F8,
        modifierKeyBackground = 0xFF1C2028,
        modifierKeyText = 0xFFF2F4F8,
        toolCircleBackground = 0xFF2A2F38,
        toolbarIcon = 0xFFF2F4F8,
        suggestionText = 0xFFF2F4F8,
        secondarySuggestionText = 0xFFF2F4F8,
    )

// ---------------------------------------------------------------- typing and glide

/** The caret after the last letter, where a real field has it: here the first mark typed lands behind it. */
private fun KbSteps.retryCaretToEnd() {
    val ic = requireNotNull(service.currentInputConnection)
    val before = ic.getTextBeforeCursor(4000, 0)?.length ?: 0
    typingCaret(before + (ic.getTextAfterCursor(4000, 0)?.length ?: 0))
}

private val RETRY_TYPING: List<HelpShot> = listOf(
    // The field answers each mark before the next word, as an app does.
    toggle(
        "typing_auto_space_punctuation_title",
        typed {
            pause(1500)
            type("yes,")
            retryCaretToEnd()
            type("no,")
            retryCaretToEnd()
            type("maybe")
            settle()
        },
        crop = HelpCrop.TEXT,
    ) { setAutoSpaceAfterPunctuation(it) },
    // A field of several lines, where Enter writes a line and does not send.
    toggle("typing_autocorrect_on_enter_title", retryWords("wprld\n", kind = "multiline"), crop = HelpCrop.TEXT) { setAutocorrectOnEnter(it) },
    toggle("typing_autocorrect_splits_title", retryWords("ofthe "), crop = HelpCrop.TEXT) { setAutocorrectSplits(it) },
    // With Caps lock on, which is how a word is typed in capitals.
    toggle(
        "typing_skip_all_caps_title",
        typed {
            pause(1500)
            typingPress(KeyAction.CapsLock)
            type("WPRLD ")
            pause(1500)
            settle()
        }.seededWith { typingPlainRule() },
        crop = HelpCrop.TEXT,
    ) { setAutocorrectSkipAllCaps(it) },
    // Counts only while the number row is there to be hit by mistake.
    toggle(
        "typing_number_row_corrections_title",
        retryWords("h3llo ").seededWith { repo.setNumberRow(true); typingPlainRule() },
        crop = HelpCrop.TEXT,
    ) { setNumberRowCorrections(it) },
    toggle("typing_fit_more_words_title", retryWords("we a")) { setFitMoreWords(it) },
    toggle("typing_skip_typed_word_title", retryWords("hel")) { setSkipTypedWord(it) },
    toggle(
        "typing_typed_word_first_title",
        retryWords("teh").seededWith { repo.setSuggestionPrimaryCenter(false) },
        crop = HelpCrop.KEYBOARD,
    ) { setTypedWordFirst(it) },
    toggle(
        "typing_language_detection_title",
        typingBanglish().seededWith {
            repo.setAutocorrect(false)
            repo.setLanguageDetectionStrength(LanguageDetectionStrength.AGGRESSIVE)
        },
    ) { setLanguageDetection(it) },
    compare(
        "typing_next_word_amount_title", retryAnswered("see you "),
        off = { repo.setNextWordAmount(NextWordAmount.FEWER) },
        on = { repo.setNextWordAmount(NextWordAmount.MORE) },
        labels = "typing_next_word_amount_fewer" to "typing_next_word_amount_more",
    ),
    gallery(
        "typing_next_words_title",
        // Emoji off: with any on the strip, the punctuation marks stay away.
        "typing_next_words_off" to retryAnswered("good ").seededWith { repo.setEmojiPrediction(false); repo.setNextWordSuggestions(NextWordSuggestions.OFF) },
        "typing_next_words_words" to retryAnswered("good ").seededWith { repo.setEmojiPrediction(false); repo.setNextWordSuggestions(NextWordSuggestions.WORDS) },
        "typing_next_words_punct" to retryAnswered("good ").seededWith { repo.setEmojiPrediction(false); repo.setNextWordSuggestions(NextWordSuggestions.WORDS_AND_PUNCTUATION) },
        crop = HelpCrop.DIFF,
    ),
    // Phrases come from weeks of typing or a downloaded model: the harness has neither, so the last slot is filled by hand.
    toggle(
        "typing_phrase_completion_title",
        retryAnswered("see you ") {
            if (service.uiState.value.settings.suggestionStrip.phraseCompletion) {
                typingState { it.copy(suggestions = it.suggestions.take(2) + "in the morning") }
            }
            // Emoji off, so that the phrase has the width to be read.
        }.seededWith { repo.setEmojiPrediction(false) },
    ) { setPhraseCompletion(it) },
    // Offered for a word autocorrect left alone, a moment after the space.
    toggle(
        "typing_offer_near_miss_title",
        retryAnswered("I recieved ") {
            if (service.uiState.value.settings.suggestionStrip.offerNearMissCorrections) {
                typingState { it.copy(correctionOffer = "received") }
            }
        }.seededWith { repo.setAutocorrect(false) },
    ) { setOfferNearMissCorrections(it) },
    // The chip names the phone's autofill app, and the harness has none.
    toggle(
        "typing_password_manager_chip_title",
        KbShot("", kind = "password", steps = {
            if (service.uiState.value.settings.suggestionSources.passwordManagerChip) {
                typingState { it.copy(passwordManager = PasswordManagerUi(app = "Passwords")) }
            }
        }),
        crop = HelpCrop.KEYBOARD,
    ) { setPasswordManagerChip(it) },
    compare(
        "typing_glide_commit_color_title", retryGliding,
        off = { repo.setGestureCommitColor(GlideCommitColor.OFF) },
        on = { repo.setGestureCommitColor(GlideCommitColor.ALWAYS) },
        crop = HelpCrop.KEYBOARD,
        labels = "core_settings_glide_commit_color_off_label" to "core_settings_glide_commit_color_always_label",
        aboveDp = 40,
    ),
    compare(
        "typing_glide_commit_scope_title",
        retryGliding.seededWith { repo.setGestureCommitColor(GlideCommitColor.ALWAYS) },
        off = { repo.setGestureCommitColorScope(GlideCommitColorScope.STRIP) },
        on = { repo.setGestureCommitColorScope(GlideCommitColorScope.STRIP_AND_PILL) },
        crop = HelpCrop.KEYBOARD,
        labels = "core_settings_glide_commit_scope_strip_label" to "core_settings_glide_commit_scope_pill_label",
        aboveDp = 40,
    ),
    // Whether the letters are offered hangs on how badly the best word fits; put in by hand where the decoder likes its word.
    compare(
        "typing_glide_drawn_letters_title",
        retryGlide {
            type("say ")
            typingEcho()
            glideStroke(RETRY_LETTERS)
            val now = service.uiState.value
            if (now.settings.gesture.drawnLetters == GlideDrawnLetters.WHEN_UNSURE && RETRY_LETTERS !in now.suggestions) {
                typingState { it.copy(suggestions = it.suggestions.take(2) + RETRY_LETTERS) }
            }
        },
        off = { repo.setGestureDrawnLetters(GlideDrawnLetters.OFF) },
        on = { repo.setGestureDrawnLetters(GlideDrawnLetters.WHEN_UNSURE) },
        crop = HelpCrop.KEYBOARD,
        labels = "core_settings_glide_drawn_letters_off_label" to "core_settings_glide_drawn_letters_when_unsure_label",
    ),
)

/** Second tries at help pictures, on the keyboard. */
internal val HELP_RETRY: List<HelpShot> = RETRY_BOARD + RETRY_TOOLS + RETRY_TYPING

// ---------------------------------------------------------------- in the settings app

private val RETRY_SCREENS: List<HelpScreen> = listOf(
    // A page a link opened shows its waiting rows whatever the setting says, so the page is walked to.
    screenToggle(
        "settings_switched_off_rows_title", "advanced",
        base = {
            repo.setSettingsDepth(SettingsDepth.EVERYTHING)
            repo.setSelectionMacrosEnabled(false)
        },
        steps = { tap("Selection actions"); settle() },
        // Cut to what differs, the first frame is an empty page without the switch the rows wait for.
        crop = HelpCrop.SCREEN,
    ) { setSwitchedOffRows(it) },
    // It splits a group of the Tools screen, not of the toolbox.
    screenToggle(
        "tools_split_panels_title", "tools",
        steps = { scrollTo("Split the Panels group") },
    ) { setSplitToolPanels(it) },
)

/** Second tries at help pictures, in the settings app. */
internal val SCREENS_RETRY: List<HelpScreen> = RETRY_SCREENS
