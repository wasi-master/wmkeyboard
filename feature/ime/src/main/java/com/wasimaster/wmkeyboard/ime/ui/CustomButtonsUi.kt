package com.wasimaster.wmkeyboard.ime.ui

import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Memory
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.graphics.BitmapFactory
import android.os.Build
import android.os.Process
import android.util.LruCache
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.wasimaster.wmkeyboard.core.icons.IconLibrary
import com.wasimaster.wmkeyboard.core.icons.IconOverrides
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.AppShortcut
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.AutoFixHigh
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Bookmarks
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.ContentPaste
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.EmojiSymbols
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Extension
import com.wasimaster.wmkeyboard.core.plugins.displayName
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Gesture
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Handyman
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Home
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Keyboard
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.KeyboardCapslock
import com.wasimaster.wmkeyboard.core.icons.symbols.automirrored.outlined.Label
import com.wasimaster.wmkeyboard.core.icons.symbols.automirrored.outlined.ShortText
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Language
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Lightbulb
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.MotionPhotosOff
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Numbers
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Palette
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Password
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Search
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.SmartButton
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Subtitles
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.TableRows
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.TextIncrease
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.TouchApp
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Vibration
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.ViewDay
import com.wasimaster.wmkeyboard.core.icons.symbols.automirrored.outlined.VolumeUp
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Accessibility
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.AutoAwesome
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Backup
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.BarChart
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Brush
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.DarkMode
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Dashboard
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.EmojiEmotions
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Height
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.KeyboardDoubleArrowRight
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Mic
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Shield
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.SmartToy
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.SpaceBar
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Spellcheck
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Swipe
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.TextFields
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.TextFormat
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.VerticalSplit
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.VisibilityOff
import com.wasimaster.wmkeyboard.core.settings.CUSTOM_LAUNCHER_SHORTCUT_PREFIX
import com.wasimaster.wmkeyboard.core.settings.CustomButton
import com.wasimaster.wmkeyboard.core.settings.CustomButtonKind
import com.wasimaster.wmkeyboard.core.settings.CustomPage
import com.wasimaster.wmkeyboard.core.settings.CustomToggle
import com.wasimaster.wmkeyboard.core.settings.GeneratorPreset
import com.wasimaster.wmkeyboard.core.settings.ToolbarTool
import com.wasimaster.wmkeyboard.core.settings.customButtonById
import com.wasimaster.wmkeyboard.core.util.safeString
import com.wasimaster.wmkeyboard.ime.AppCatalog
import com.wasimaster.wmkeyboard.ime.R
import com.wasimaster.wmkeyboard.ime.floating.FloatingAppIcons
import java.io.File

/**
 * The user's own buttons (#1213, #1236), handed down from the service with
 * the other toolbar callbacks. [onTap] runs one by its id: opens the
 * shortcut, flips the setting or opens the page. [onSettings] is a hold that
 * picks nothing up: the buttons' page in Settings.
 */
@Immutable
class CustomButtonCallbacks(
    val onTap: (String) -> Unit = {},
    val onSettings: (String) -> Unit = {},
)

/** The icon slot a custom button draws with, so an icon pack can dress it too. */
fun customButtonSlot(button: CustomButton): String = when (button.kind) {
    CustomButtonKind.SHORTCUT -> CUSTOM_SHORTCUT_SLOT
    CustomButtonKind.SETTING -> button.toggle?.let(::customToggleSlot) ?: CUSTOM_SHORTCUT_SLOT
    CustomButtonKind.PAGE -> button.page?.let(::customPageSlot) ?: CUSTOM_SHORTCUT_SLOT
    CustomButtonKind.PLUGIN -> CUSTOM_PLUGIN_SLOT
    CustomButtonKind.TEXT -> CUSTOM_TEXT_SLOT
    CustomButtonKind.AI -> CUSTOM_AI_SLOT
    CustomButtonKind.GENERATE -> CUSTOM_GENERATE_SLOT
    CustomButtonKind.KEYBOARD -> CUSTOM_KEYBOARD_SLOT
}

/** A button that runs one AI action and puts its answer in place (#1890). */
const val CUSTOM_AI_SLOT = "custom.ai"

/** A button that types a new password, PIN or passphrase (#1882). */
const val CUSTOM_GENERATE_SLOT = "custom.generate"

/** A button that switches to another keyboard app (#993). */
const val CUSTOM_KEYBOARD_SLOT = "custom.keyboard"

/** A plugin's tile. */
const val CUSTOM_PLUGIN_SLOT = "custom.plugin"

/** A button that types a text (#1739). */
const val CUSTOM_TEXT_SLOT = "custom.text"

/**
 * The name a text button goes by when it was given none: the start of its
 * first line that is not blank, cut at [TEXT_NAME_MAX] with an ellipsis.
 */
fun customTextName(text: String): String {
    val line = text.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() } ?: return ""
    return if (line.length <= TEXT_NAME_MAX) line else line.take(TEXT_NAME_MAX - 1).trimEnd() + "\u2026"
}

private const val TEXT_NAME_MAX = 20

fun customToggleSlot(toggle: CustomToggle): String = "custom.toggle.${toggle.name.lowercase()}"

fun customPageSlot(page: CustomPage): String = "custom.page.${page.name.lowercase()}"

/** A shortcut whose own picture is gone, and the fallback for anything unknown. */
const val CUSTOM_SHORTCUT_SLOT = "custom.shortcut"

/** Where the slot of one shortcut button, drawn with its own picture, starts; see [customToolSlot]. */
private const val CUSTOM_PICTURE_SLOT_PREFIX = "custom.button."

/**
 * The slot custom button [id] draws through as a tool (#1345): a switch's or a
 * page's glyph slot, which an icon pack can dress, or for a shortcut, or any
 * button given an icon of its own (#1375), a slot of its own that [SlotIcon]
 * draws with that picture. Reads [CustomButtonFaces], which is snapshot state,
 * so a cell redraws when the button changes.
 */
fun customToolSlot(id: String): String {
    val button = CustomButtonFaces.byId(id) ?: return CUSTOM_SHORTCUT_SLOT
    return if (button.kind == CustomButtonKind.SHORTCUT || button.icon.isNotEmpty()) {
        CUSTOM_PICTURE_SLOT_PREFIX + id
    } else {
        customButtonSlot(button)
    }
}

/** The shortcut button a slot from [customToolSlot] draws the picture of, or null for any other slot. */
internal fun customPictureOfSlot(slot: String): String? =
    if (slot.startsWith(CUSTOM_PICTURE_SLOT_PREFIX)) slot.removePrefix(CUSTOM_PICTURE_SLOT_PREFIX) else null

/** The built-in glyphs of the custom-button slots, for [IconDefaults]' table. */
internal fun customButtonSlotIcons(): Map<String, ImageVector> = buildMap {
    put(CUSTOM_SHORTCUT_SLOT, Icons.Outlined.AppShortcut)
    put(CUSTOM_PLUGIN_SLOT, Icons.Outlined.Extension)
    put(CUSTOM_TEXT_SLOT, Icons.AutoMirrored.Outlined.ShortText)
    put(CUSTOM_AI_SLOT, Icons.Outlined.AutoFixHigh)
    put(CUSTOM_GENERATE_SLOT, Icons.Outlined.Password)
    put(CUSTOM_KEYBOARD_SLOT, Icons.Outlined.Keyboard)
    for (toggle in CustomToggle.entries) put(customToggleSlot(toggle), customToggleIcon(toggle))
    for (page in CustomPage.entries) put(customPageSlot(page), customPageIcon(page))
}

fun customToggleIcon(toggle: CustomToggle): ImageVector = when (toggle) {
    CustomToggle.NUMBER_ROW -> Icons.Outlined.Numbers
    CustomToggle.KEY_HINTS -> Icons.Outlined.Subtitles
    CustomToggle.SYMBOL_ROW -> Icons.Outlined.EmojiSymbols
    CustomToggle.SUGGESTIONS -> Icons.Outlined.Lightbulb
    CustomToggle.GLIDE_TYPING -> Icons.Outlined.Gesture
    CustomToggle.AUTO_CAPITALIZE -> Icons.Outlined.KeyboardCapslock
    CustomToggle.KEY_SOUND -> Icons.AutoMirrored.Outlined.VolumeUp
    CustomToggle.VIBRATION -> Icons.Outlined.Vibration
    CustomToggle.KEY_POPUP -> Icons.Outlined.TextIncrease
    CustomToggle.TOOLBAR_LABELS -> Icons.AutoMirrored.Outlined.Label
    CustomToggle.REDUCE_MOTION -> Icons.Outlined.MotionPhotosOff
    CustomToggle.SECOND_TOOLBAR -> Icons.Outlined.TableRows
    CustomToggle.AUTOCORRECT -> Icons.Outlined.Spellcheck
    CustomToggle.DOUBLE_SPACE_PERIOD -> Icons.Outlined.SpaceBar
    CustomToggle.SPACE_AFTER_PUNCTUATION -> Icons.Outlined.TextFormat
    CustomToggle.ARROW_ROW -> Icons.Outlined.KeyboardDoubleArrowRight
    CustomToggle.SPLIT_KEYBOARD -> Icons.Outlined.VerticalSplit
    CustomToggle.INCOGNITO -> Icons.Outlined.VisibilityOff
    CustomToggle.DARK_THEME -> Icons.Outlined.DarkMode
    CustomToggle.PLAIN_LETTERS -> Icons.Outlined.TextFields
    CustomToggle.EMOJI_ROW -> Icons.Outlined.EmojiEmotions
}

fun customPageIcon(page: CustomPage): ImageVector = when (page) {
    CustomPage.FAVOURITES -> Icons.Outlined.Bookmarks
    CustomPage.HOME -> Icons.Outlined.Home
    CustomPage.SEARCH -> Icons.Outlined.Search
    CustomPage.THEMES -> Icons.Outlined.Palette
    CustomPage.LANGUAGES -> Icons.Outlined.Language
    CustomPage.TYPING -> Icons.Outlined.Keyboard
    CustomPage.DICTIONARY -> IconDefaults.forTool(ToolbarTool.DICTIONARY)
    CustomPage.CLIPBOARD -> Icons.Outlined.ContentPaste
    CustomPage.TOOLS -> Icons.Outlined.Handyman
    CustomPage.TOOLBAR -> Icons.Outlined.ViewDay
    CustomPage.KEYPRESS -> Icons.Outlined.TouchApp
    CustomPage.CUSTOM_BUTTONS -> Icons.Outlined.SmartButton
    CustomPage.APPEARANCE -> Icons.Outlined.Brush
    CustomPage.LAYOUT -> Icons.Outlined.Dashboard
    CustomPage.LAYOUT_SIZE -> Icons.Outlined.Height
    CustomPage.CORRECTIONS -> Icons.Outlined.Spellcheck
    CustomPage.SUGGESTIONS -> Icons.Outlined.AutoAwesome
    CustomPage.GESTURES -> Icons.Outlined.Swipe
    CustomPage.HAPTICS -> Icons.Outlined.Vibration
    CustomPage.EMOJI -> Icons.Outlined.EmojiEmotions
    CustomPage.VOICE -> Icons.Outlined.Mic
    CustomPage.AI -> Icons.Outlined.SmartToy
    CustomPage.PRIVACY -> Icons.Outlined.Shield
    CustomPage.BACKUP -> Icons.Outlined.Backup
    CustomPage.ACCESSIBILITY -> Icons.Outlined.Accessibility
    CustomPage.STATISTICS -> Icons.Outlined.BarChart
    CustomPage.RESOURCES -> Icons.Outlined.Memory
}

@StringRes
fun customToggleLabelRes(toggle: CustomToggle): Int = when (toggle) {
    CustomToggle.NUMBER_ROW -> R.string.ime_custom_toggle_number_row
    CustomToggle.KEY_HINTS -> R.string.ime_custom_toggle_key_hints
    CustomToggle.SYMBOL_ROW -> R.string.ime_custom_toggle_symbol_row
    CustomToggle.SUGGESTIONS -> R.string.ime_custom_toggle_suggestions
    CustomToggle.GLIDE_TYPING -> R.string.ime_custom_toggle_glide
    CustomToggle.AUTO_CAPITALIZE -> R.string.ime_custom_toggle_auto_caps
    CustomToggle.KEY_SOUND -> R.string.ime_custom_toggle_sound
    CustomToggle.VIBRATION -> R.string.ime_custom_toggle_vibration
    CustomToggle.KEY_POPUP -> R.string.ime_custom_toggle_key_popup
    CustomToggle.TOOLBAR_LABELS -> R.string.ime_custom_toggle_toolbar_labels
    CustomToggle.REDUCE_MOTION -> R.string.ime_custom_toggle_reduce_motion
    CustomToggle.SECOND_TOOLBAR -> R.string.ime_custom_toggle_second_toolbar
    CustomToggle.AUTOCORRECT -> R.string.ime_custom_toggle_autocorrect
    CustomToggle.DOUBLE_SPACE_PERIOD -> R.string.ime_custom_toggle_double_space
    CustomToggle.SPACE_AFTER_PUNCTUATION -> R.string.ime_custom_toggle_space_after_punctuation
    CustomToggle.ARROW_ROW -> R.string.ime_custom_toggle_arrow_row
    CustomToggle.SPLIT_KEYBOARD -> R.string.ime_custom_toggle_split
    CustomToggle.INCOGNITO -> R.string.ime_custom_toggle_incognito
    CustomToggle.DARK_THEME -> R.string.ime_custom_toggle_dark_theme
    CustomToggle.PLAIN_LETTERS -> R.string.ime_custom_toggle_plain_letters
    CustomToggle.EMOJI_ROW -> R.string.ime_custom_toggle_emoji_row
}

@StringRes
fun customPageLabelRes(page: CustomPage): Int = when (page) {
    CustomPage.FAVOURITES -> R.string.ime_custom_page_favourites
    CustomPage.HOME -> R.string.ime_custom_page_home
    CustomPage.SEARCH -> R.string.ime_custom_page_search
    CustomPage.THEMES -> R.string.ime_custom_page_themes
    CustomPage.LANGUAGES -> R.string.ime_custom_page_languages
    CustomPage.TYPING -> R.string.ime_custom_page_typing
    CustomPage.DICTIONARY -> R.string.ime_custom_page_dictionary
    CustomPage.CLIPBOARD -> R.string.ime_custom_page_clipboard
    CustomPage.TOOLS -> R.string.ime_custom_page_tools
    CustomPage.TOOLBAR -> R.string.ime_custom_page_toolbar
    CustomPage.KEYPRESS -> R.string.ime_custom_page_keypress
    CustomPage.CUSTOM_BUTTONS -> R.string.ime_custom_page_custom_buttons
    CustomPage.APPEARANCE -> R.string.ime_custom_page_appearance
    CustomPage.LAYOUT -> R.string.ime_custom_page_layout
    CustomPage.LAYOUT_SIZE -> R.string.ime_custom_page_layout_size
    CustomPage.CORRECTIONS -> R.string.ime_custom_page_corrections
    CustomPage.SUGGESTIONS -> R.string.ime_custom_page_suggestions
    CustomPage.GESTURES -> R.string.ime_custom_page_gestures
    CustomPage.HAPTICS -> R.string.ime_custom_page_haptics
    CustomPage.EMOJI -> R.string.ime_custom_page_emoji
    CustomPage.VOICE -> R.string.ime_custom_page_voice
    CustomPage.AI -> R.string.ime_custom_page_ai
    CustomPage.PRIVACY -> R.string.ime_custom_page_privacy
    CustomPage.BACKUP -> R.string.ime_custom_page_backup
    CustomPage.ACCESSIBILITY -> R.string.ime_custom_page_accessibility
    CustomPage.STATISTICS -> R.string.ime_custom_page_statistics
    CustomPage.RESOURCES -> R.string.ime_custom_page_resources
}

/**
 * Names and pictures of the custom buttons, for the places that draw one
 * without the keyboard's state at hand: the floating button's rings and the
 * settings app's pickers. [buttons] is the latest list; the keyboard service
 * and the settings screens that show buttons write it as the settings arrive.
 */
object CustomButtonFaces {
    /**
     * Snapshot state, so the keyboard's tool cells (which find a button's
     * slot here, see [customToolSlot]) redraw when the list changes.
     */
    var buttons: List<CustomButton> by mutableStateOf(emptyList())

    private val icons = LruCache<String, ResolvedIcon>(ICON_CACHE)

    fun byId(id: String): CustomButton? = buttons.customButtonById(id)

    /** Where a picked shortcut's own picture is kept, under the app's files. */
    fun iconFile(context: Context, id: String): File = File(File(context.filesDir, ICON_DIR), "$id.png")

    /** The button's name: the one it was given, else its switch's, its page's, its app's or its text's start. */
    fun name(context: Context, button: CustomButton): String =
        button.label.takeIf { it.isNotBlank() } ?: when (button.kind) {
            CustomButtonKind.SETTING -> button.toggle?.let { context.getString(customToggleLabelRes(it)) }
            CustomButtonKind.PAGE -> button.page?.let { context.getString(customPageLabelRes(it)) }
            CustomButtonKind.PLUGIN -> com.wasimaster.wmkeyboard.core.plugins.PluginStore.get(context).plugin(button.target)?.displayName
            CustomButtonKind.SHORTCUT -> FloatingAppIcons.label(context, button.packageName)
            CustomButtonKind.TEXT -> customTextName(button.target).ifEmpty { null }
            // A shipped action by its own name; one of the user's was named when the button was made.
            CustomButtonKind.AI -> com.wasimaster.wmkeyboard.core.tools.BuiltInAiActions.byId(button.target)
                ?.let { com.wasimaster.wmkeyboard.core.tools.BuiltInAiActions.labelRes(it) }
                ?.let { context.getString(it) }
            CustomButtonKind.GENERATE -> button.generator?.let { generatorName(context, it) }
            // Named after the keyboard when it was made; with that cleared, after its app.
            CustomButtonKind.KEYBOARD -> FloatingAppIcons.label(context, button.target.substringBefore('/'))
        } ?: context.getString(R.string.ime_custom_button_label)

    /** A generator button's name (#1882): what it makes and how long, "Password (5)". */
    fun generatorName(context: Context, preset: GeneratorPreset): String = when (preset.mode) {
        GeneratorPreset.Mode.PASSWORD -> context.safeString(R.string.ime_custom_generate_password, preset.length)
        GeneratorPreset.Mode.PIN -> context.safeString(R.string.ime_custom_generate_pin, preset.length)
        GeneratorPreset.Mode.PASSPHRASE -> context.safeString(R.string.ime_custom_generate_passphrase, preset.words)
    }

    /**
     * The picture a button wears: the icon picked for it on its page, else a
     * shortcut's own at [sizePx], the one saved when it was added or its
     * app's icon. Null for a switch or a page left alone (they draw a glyph),
     * and for a shortcut whose app is gone. A [ResolvedIcon.monochrome] one is
     * a glyph and takes the colour of where it is drawn. Reads files, so off
     * the main thread where the caller can.
     */
    fun picture(context: Context, button: CustomButton, sizePx: Int): ResolvedIcon? {
        // An icon picked for it (#1375), on any kind of button; one whose pack
        // or picture is gone falls back to its own.
        if (button.icon.isNotEmpty()) pickedIcon(context, button.icon)?.let { return it }
        if (button.kind != CustomButtonKind.SHORTCUT) return null
        val file = iconFile(context, button.id)
        val stamp = runCatching { file.lastModified() }.getOrDefault(0L)
        val key = "${button.id}@$stamp@$sizePx"
        icons.get(key)?.let { return it }
        val own = if (stamp > 0L) {
            runCatching {
                BitmapFactory.decodeFile(file.path)?.let { bitmap ->
                    android.graphics.Bitmap.createScaledBitmap(bitmap, sizePx, sizePx, true).asImageBitmap()
                }
            }.getOrNull()
        } else {
            null
        }
        val bitmap = own ?: button.packageName.takeIf { it.isNotEmpty() }
            ?.let { FloatingAppIcons.icon(context, it, sizePx) } ?: return null
        val picture = ResolvedIcon(bitmap = bitmap, monochrome = false)
        icons.put(key, picture)
        return picture
    }

    /**
     * The icon [source] names, as the Icons screen writes it: a bundled glyph
     * (`b:`), one of the user's own pictures (`u:`) or a drawable out of an
     * installed launcher icon pack (`s:`). Null when it is gone.
     */
    private fun pickedIcon(context: Context, source: String): ResolvedIcon? {
        if (source.startsWith(IconOverrides.BUILTIN_PREFIX)) {
            return BuiltinIcons.byName(source.removePrefix(IconOverrides.BUILTIN_PREFIX))?.let { ResolvedIcon(vector = it) }
        }
        val libraryId = IconOverrides.libraryIdOf(source)
        val library = IconLibrary.get(context)
        // The revision, because a picture keeps its id when its colours or its size change.
        val key = if (libraryId == null) source else "$source@${library.revision.value}"
        icons.get(key)?.let { return it }
        val picked = if (libraryId == null) resolveSystemPackIcon(context, source) else resolveLibraryIcon(library, libraryId)
        if (picked != null) icons.put(key, picked)
        return picked
    }

    private const val ICON_DIR = "custom_buttons"
    private const val ICON_CACHE = 32
}

/**
 * Starts a shortcut button's target. A launcher shortcut goes through
 * [LauncherApps], which only answers while the keyboard may read shortcuts;
 * an intent goes out as an ordinary start, never at the keyboard itself and
 * never carrying a grant of the keyboard's own files. False when it could not
 * be started: the app is gone, or only the home screen may open it.
 */
object CustomShortcuts {
    /**
     * [launch], and for an app screen only the shell can open (#1405) the
     * shell's `am start`: through Shizuku or root, only while Settings ›
     * Permissions › Shizuku or root is on. The target was checked to name a
     * plain component before it gets near the command line.
     */
    suspend fun start(context: Context, button: CustomButton): Boolean {
        if (!button.target.startsWith(com.wasimaster.wmkeyboard.core.settings.CUSTOM_SHELL_ACTIVITY_PREFIX)) {
            return launch(context, button)
        }
        val (pkg, cls) = com.wasimaster.wmkeyboard.core.settings.shellActivityOf(button.target) ?: return false
        if (pkg == context.packageName) return false
        if (!com.wasimaster.wmkeyboard.core.shell.ShellFeatures.isEnabled(context)) return false
        val result = com.wasimaster.wmkeyboard.core.shell.ShellAccess.exec(
            context,
            "am start --user current -n '$pkg/$cls'",
        ) ?: return false
        // am prints its refusals ("Error: Activity not started…") and still exits 0.
        return result.ok && !result.output.contains("Error", ignoreCase = false)
    }

    fun launch(context: Context, button: CustomButton): Boolean = runCatching {
        val target = button.target
        if (target.startsWith(CUSTOM_LAUNCHER_SHORTCUT_PREFIX)) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N_MR1) return@runCatching false
            val rest = target.removePrefix(CUSTOM_LAUNCHER_SHORTCUT_PREFIX)
            val serial = rest.substringBefore(':').toLongOrNull()
            val pkg = rest.substringAfter(':').substringBefore('/')
            val id = rest.substringAfter(':').substringAfter('/')
            val apps = context.getSystemService(LauncherApps::class.java) ?: return@runCatching false
            if (!apps.hasShortcutHostPermission()) return@runCatching false
            val user = serial?.let { AppCatalog.profileHandle(context, it) } ?: Process.myUserHandle()
            apps.startShortcut(pkg, id, null, null, user)
            true
        } else {
            val intent = safeIntent(context, target) ?: return@runCatching false
            context.startActivity(intent)
            true
        }
    }.getOrDefault(false)

    /**
     * [uri] as an intent the keyboard can start for the user: in a task of
     * its own, with no selector, clip or URI grant, and refused when it would
     * open one of the keyboard's own screens (a backup could carry any URI).
     */
    fun safeIntent(context: Context, uri: String): Intent? {
        val intent = runCatching { Intent.parseUri(uri, Intent.URI_INTENT_SCHEME) }.getOrNull() ?: return null
        intent.selector = null
        intent.clipData = null
        intent.flags = intent.flags and GRANT_FLAGS.inv()
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val own = context.packageName
        val named = intent.component?.packageName ?: intent.`package`
        if (named == own) return null
        val resolved = runCatching { context.packageManager.resolveActivity(intent, 0) }.getOrNull()
        if (resolved?.activityInfo?.packageName == own) return null
        return intent
    }

    private const val GRANT_FLAGS = Intent.FLAG_GRANT_READ_URI_PERMISSION or
        Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
        Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or
        Intent.FLAG_GRANT_PREFIX_URI_PERMISSION
}

/**
 * A shortcut button's own picture, or the icon picked for a button, where a
 * tool's glyph goes (#1345): on the toolbar, in the toolbox grid, a folder's
 * face, the dragged ghost. A picture is drawn as it is, not tinted, as an app's
 * icon on the toolbar is (#1159), with the alpha of [tint] to keep a ghost
 * faint; a one-colour icon is a glyph like the tools' own, and takes [tint] or
 * [brush]. The button's glyph while the picture loads or when it is gone.
 */
@Composable
internal fun CustomShortcutPicture(
    id: String,
    contentDescription: String?,
    modifier: Modifier,
    tint: Color,
    brush: Brush? = null,
) {
    val shown = rememberCustomPicture(id)
    val painter = shown?.let { resolvedPainter(it) }
    if (shown == null || painter == null) {
        SlotIcon(customGlyphSlot(id), contentDescription = contentDescription, modifier = modifier, tint = tint, brush = brush)
        return
    }
    if (shown.monochrome) {
        Icon(
            painter,
            contentDescription = contentDescription,
            modifier = if (brush != null) modifier.paintedWith(brush) else modifier,
            tint = tint,
        )
        return
    }
    Image(
        painter,
        contentDescription = contentDescription,
        modifier = modifier,
        alpha = if (tint.isSpecified) tint.alpha else 1f,
    )
}

/** [icon] as a painter, for a place that draws pictures and glyphs alike. Null when it holds neither. */
@Composable
fun resolvedPainter(icon: ResolvedIcon): Painter? {
    val bitmap = icon.bitmap
    if (bitmap != null) return remember(bitmap) { BitmapPainter(bitmap) }
    return icon.vector?.let { rememberVectorPainter(it) }
}

/** Button [id]'s own picture, or null while it loads, when it is gone, and for a button that has none. */
@Composable
private fun rememberCustomPicture(id: String): ResolvedIcon? = rememberCustomPicture(CustomButtonFaces.byId(id))

/** [button]'s own picture or the icon picked for it, redrawn when one of the user's own pictures changes. */
@Composable
fun rememberCustomPicture(button: CustomButton?): ResolvedIcon? {
    val context = LocalContext.current
    val library = remember(context) { IconLibrary.get(context) }
    val revision by library.revision.collectAsState()
    val px = with(LocalDensity.current) { CUSTOM_PICTURE_DP.dp.roundToPx() }.coerceAtLeast(1)
    val picture by produceState<ResolvedIcon?>(null, button, px, revision) {
        value = if (button == null) {
            null
        } else {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { CustomButtonFaces.picture(context, button, px) }
        }
    }
    return picture
}

/** What button [id] wears while its picture is not there (yet): a switch's or a page's own glyph, else the shortcut's. */
private fun customGlyphSlot(id: String): String =
    CustomButtonFaces.byId(id)?.takeIf { it.kind != CustomButtonKind.SHORTCUT }?.let(::customButtonSlot) ?: CUSTOM_SHORTCUT_SLOT

/** A custom button's face as a painter, and whether it takes the colour of what it is drawn with. */
internal class CustomButtonFace(val painter: Painter, val tinted: Boolean)

/**
 * The face [SlotIcon] draws for custom button [id], for a place that draws in
 * the draw phase and needs a painter: a flick arm on a key (#1840).
 */
@Composable
internal fun rememberCustomButtonFace(id: String): CustomButtonFace {
    val slot = customToolSlot(id)
    val pictured = customPictureOfSlot(slot) != null
    val picture = if (pictured) rememberCustomPicture(id) else null
    val drawn = picture?.let { resolvedPainter(it) }
    if (picture != null && drawn != null) return remember(drawn) { CustomButtonFace(drawn, picture.monochrome) }
    val glyphSlot = if (pictured) customGlyphSlot(id) else slot
    val resolved = LocalIconSet.current.resolve(glyphSlot)
    val bitmap = resolved?.bitmap
    val tinted = resolved?.monochrome != false
    if (bitmap != null) return remember(bitmap, tinted) { CustomButtonFace(BitmapPainter(bitmap), tinted) }
    val vector = resolved?.vector ?: IconDefaults.forSlot(glyphSlot) ?: Icons.Outlined.SmartButton
    val painter = rememberVectorPainter(vector)
    return remember(painter, tinted) { CustomButtonFace(painter, tinted) }
}

/** The name custom button [id] goes by as a tool, or the generic one for a button since deleted. */
fun customToolName(context: Context, buttons: List<CustomButton>, id: String): String =
    buttons.customButtonById(id)?.let { CustomButtonFaces.name(context, it) }
        ?: context.getString(R.string.ime_custom_button_label)

/** Sized once for every place a tool's icon is drawn; [Image] scales it to the cell. */
private const val CUSTOM_PICTURE_DP = 32
