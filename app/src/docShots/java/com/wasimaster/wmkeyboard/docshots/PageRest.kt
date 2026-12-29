package com.wasimaster.wmkeyboard.docshots

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.graphics.drawable.ShapeDrawable
import android.graphics.drawable.shapes.OvalShape
import android.net.Uri
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.FrameLayout
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.findViewTreeLifecycleOwner
import com.wasimaster.wmkeyboard.app.EggPrefs
import com.wasimaster.wmkeyboard.app.FeedbackForm
import com.wasimaster.wmkeyboard.app.PluginTemplate
import com.wasimaster.wmkeyboard.app.lock.AppLockSecret
import com.wasimaster.wmkeyboard.app.lock.AppLockSession
import com.wasimaster.wmkeyboard.app.lock.AppLockTargets
import com.wasimaster.wmkeyboard.app.newDraftFromTemplate
import com.wasimaster.wmkeyboard.core.fonts.FontAxesReader
import com.wasimaster.wmkeyboard.core.fonts.FontStore
import com.wasimaster.wmkeyboard.core.fonts.InstalledFont
import com.wasimaster.wmkeyboard.core.icons.IconLibrary
import com.wasimaster.wmkeyboard.core.icons.IconPackStore
import com.wasimaster.wmkeyboard.core.layout.BuiltInLayouts
import com.wasimaster.wmkeyboard.core.layout.Key
import com.wasimaster.wmkeyboard.core.layout.KeyAction
import com.wasimaster.wmkeyboard.core.plugins.PluginManifest
import com.wasimaster.wmkeyboard.core.plugins.PluginManifestCodec
import com.wasimaster.wmkeyboard.core.plugins.PluginManifestResult
import com.wasimaster.wmkeyboard.core.plugins.PluginPermission
import com.wasimaster.wmkeyboard.core.plugins.PluginProviderRef
import com.wasimaster.wmkeyboard.core.plugins.PluginProviderSpec
import com.wasimaster.wmkeyboard.core.plugins.PluginStore
import com.wasimaster.wmkeyboard.core.plugins.PluginWorkspace
import com.wasimaster.wmkeyboard.core.plugins.targets
import com.wasimaster.wmkeyboard.core.prediction.CorrectionMemory
import com.wasimaster.wmkeyboard.core.providers.PluginProviders
import com.wasimaster.wmkeyboard.core.providers.ProviderTool
import com.wasimaster.wmkeyboard.core.selection.SelectionMacro
import com.wasimaster.wmkeyboard.core.settings.AiProvider
import com.wasimaster.wmkeyboard.core.settings.AppLockMethod
import com.wasimaster.wmkeyboard.core.settings.AutomationPermission
import com.wasimaster.wmkeyboard.core.settings.LEARNED_CORRECTIONS_FILE
import com.wasimaster.wmkeyboard.core.settings.MeteredPolicy
import com.wasimaster.wmkeyboard.core.settings.PersonaDepth
import com.wasimaster.wmkeyboard.core.settings.PersonaLanguages
import com.wasimaster.wmkeyboard.core.settings.PluginToolPlace
import com.wasimaster.wmkeyboard.core.settings.PrivacyShadeSettings
import com.wasimaster.wmkeyboard.core.settings.ProviderEdits
import com.wasimaster.wmkeyboard.core.settings.RotationSourceKind
import com.wasimaster.wmkeyboard.core.settings.SettingsDepth
import com.wasimaster.wmkeyboard.core.settings.ThemeGalleryStyle
import com.wasimaster.wmkeyboard.core.settings.ToolbarTool
import com.wasimaster.wmkeyboard.core.settings.TopBarButton
import com.wasimaster.wmkeyboard.core.settings.toolKeysOf
import com.wasimaster.wmkeyboard.core.theme.BoardEffectSpec
import com.wasimaster.wmkeyboard.core.theme.DecalSpec
import com.wasimaster.wmkeyboard.core.theme.FontAxesSpec
import com.wasimaster.wmkeyboard.core.theme.FontMotionSpec
import com.wasimaster.wmkeyboard.core.theme.FrostPreset
import com.wasimaster.wmkeyboard.core.theme.GlideTrailSpec
import com.wasimaster.wmkeyboard.core.theme.GradientSpec
import com.wasimaster.wmkeyboard.core.theme.KeyLightingSpec
import com.wasimaster.wmkeyboard.core.theme.KeyMaterialSpec
import com.wasimaster.wmkeyboard.core.theme.KeyOverride
import com.wasimaster.wmkeyboard.core.theme.KeyShapeKind
import com.wasimaster.wmkeyboard.core.theme.KeySkinSpec
import com.wasimaster.wmkeyboard.core.theme.PaletteStyle
import com.wasimaster.wmkeyboard.core.theme.SkinLayer
import com.wasimaster.wmkeyboard.core.theme.SkinPaint
import com.wasimaster.wmkeyboard.core.theme.SkinSlot
import com.wasimaster.wmkeyboard.core.theme.ThemeAnimation
import com.wasimaster.wmkeyboard.core.theme.ThemeSpec
import com.wasimaster.wmkeyboard.core.theme.TouchBloomSpec
import com.wasimaster.wmkeyboard.core.theme.TrailPalette
import com.wasimaster.wmkeyboard.core.theme.appPalette
import com.wasimaster.wmkeyboard.core.theme.dressedForGlass
import com.wasimaster.wmkeyboard.core.theme.recoloredBy
import com.wasimaster.wmkeyboard.core.theme.themeFromSeed
import com.wasimaster.wmkeyboard.core.theme.withPictureOnKeys
import com.wasimaster.wmkeyboard.core.tools.SymbolSet
import com.wasimaster.wmkeyboard.core.tools.TypingStats
import com.wasimaster.wmkeyboard.core.tools.TypingStatsMath
import com.wasimaster.wmkeyboard.ime.PanelMode
import com.wasimaster.wmkeyboard.ime.PluginPanelUi
import com.wasimaster.wmkeyboard.ime.WMKeyboardService
import kotlinx.coroutines.flow.first
import org.json.JSONObject
import org.robolectric.Shadows.shadowOf
import java.io.File
import java.util.TimeZone

/*
 * Docs screenshots for start/, themes/, privacy/, reference/ and plugins/.
 *
 * The plugins shown are the ones the docs print: their manifests and scripts
 * are read out of the pages, so a picture always is of the code beside it.
 */

// ---------------------------------------------------------------- themes

/** The theme the theme pictures start from: plain dark keys, nothing set. */
private val siteTheme = ThemeSpec(id = "docs-theme", name = "Evening")

private val siteLight = siteTheme.copy(
    dark = false,
    boardBackground = 0xFFE4E7EC,
    keyBackground = 0xFFFFFFFF,
    keyText = 0xFF1B1C1E,
    modifierKeyBackground = 0xFFCBD0D8,
    accent = 0xFF2F6FDE,
)

/** [siteTheme] over a picture: a clear board and keys that let it through. */
private val siteGlassy = siteTheme.copy(
    boardBackground = 0x00000000,
    keyBackground = 0x80202126,
    modifierKeyBackground = 0x99181920,
)

/** Top and bottom of the sky, and the hills, of the pictures [sitePicture] draws. */
private val siteScenes: List<Triple<Long, Long, Long>> = listOf(
    Triple(0xFF3B2A6B, 0xFFF08A5D, 0xFF2A1E47),
    Triple(0xFF7FC8E8, 0xFFDDF3E4, 0xFF2F7D4F),
    Triple(0xFF0B3C6F, 0xFF38B6C9, 0xFF0A2744),
)

private suspend fun Seed.sitePut(theme: ThemeSpec) {
    repo.upsertCustomTheme(theme)
    repo.setKeyboardThemeId(theme.id)
}

private fun Seed.siteWrite(name: String, bitmap: Bitmap): String {
    val file = File(context.filesDir, "site/$name")
    file.parentFile?.mkdirs()
    file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    return file.absolutePath
}

/** Writes a drawn landscape to the app's files and returns its path: a sky, a sun and two hills. */
private fun Seed.sitePicture(scene: Int = 0): String {
    val (top, bottom, hills) = siteScenes[scene]
    val bitmap = Bitmap.createBitmap(1080, 780, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.shader = LinearGradient(0f, 0f, 0f, 624f, top.toInt(), bottom.toInt(), Shader.TileMode.CLAMP)
    canvas.drawRect(0f, 0f, 1080f, 780f, paint)
    paint.shader = null
    paint.color = 0xFFFFE9B0.toInt()
    canvas.drawCircle(760f, 300f, 110f, paint)
    paint.color = hills.toInt()
    paint.alpha = 190
    canvas.drawOval(300f, 430f, 1500f, 1200f, paint)
    paint.alpha = 255
    canvas.drawOval(-420f, 500f, 760f, 1300f, paint)
    return siteWrite("scene-$scene.png", bitmap)
}

/** A yellow star on nothing, for the stickers. */
private fun Seed.siteStar(): String {
    val bitmap = Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888)
    val path = Path()
    for (i in 0 until 10) {
        val radius = if (i % 2 == 0) 96.0 else 42.0
        val angle = Math.PI * i / 5 - Math.PI / 2
        val x = (100 + radius * Math.cos(angle)).toFloat()
        val y = (100 + radius * Math.sin(angle)).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.color = 0xFFFFC83D.toInt()
    Canvas(bitmap).drawPath(path, paint)
    return siteWrite("star.png", bitmap)
}

/** A key drawn as a picture: a wooden plate with a lighter rim. */
private fun Seed.sitePlate(): String {
    val bitmap = Bitmap.createBitmap(200, 260, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.color = 0xFFD9A566.toInt()
    canvas.drawRect(0f, 0f, 200f, 260f, paint)
    paint.color = 0xFF8A5A2B.toInt()
    canvas.drawRect(14f, 14f, 186f, 246f, paint)
    paint.color = 0xFF9C6A36.toInt()
    paint.strokeWidth = 8f
    for (y in 40..230 step 38) canvas.drawLine(24f, y.toFloat(), 176f, y + 10f, paint)
    return siteWrite("plate.png", bitmap)
}

/** Installs one of the repository's own variable fonts and returns the id a setting names it by. */
private fun Seed.siteFont(file: String, name: String): String {
    FontStore.attach(context)
    val store = FontStore.get(context)
    val id = "site" + file.lowercase()
    if (store.existingFileFor(id) == null) {
        val staged = File(context.cacheDir, "$id.ttf")
        File("../play/pipeline/fonts/$file.ttf").copyTo(staged, overwrite = true)
        val axes = FontAxesReader.read(staged)
        store.adoptFile(id, staged)
        store.adopt(InstalledFont(id = id, name = name, variations = axes))
        store.save()
    }
    return FontStore.fontIdFor(id)
}

/** The keyboard wearing [theme]. [more] is seeded on top. */
private fun siteWear(
    id: String,
    theme: ThemeSpec,
    more: suspend Seed.() -> Unit = {},
    steps: KbSteps.() -> Unit = {},
) = KbShot(id, seed = { sitePut(theme); more() }, steps = steps)

/** The keyboard wearing a theme over the picture [scene], changed by [edit]. */
private fun siteScene(
    id: String,
    scene: Int = 0,
    steps: KbSteps.() -> Unit = {},
    edit: ThemeSpec.() -> ThemeSpec = { this },
) = KbShot(id, seed = { sitePut(siteGlassy.copy(backgroundImage = sitePicture(scene)).edit()) }, steps = steps)

/** Glass over a picture. */
private fun siteGlass(id: String, preset: FrostPreset, scene: Int = 0) =
    siteScene(id, scene) { dressedForGlass(preset) }

private const val SITE_CAP = "M18 6 H82 Q94 6 94 18 V74 Q94 86 82 86 H18 Q6 86 6 74 V18 Q6 6 18 6 Z"
private const val SITE_CAP_BASE = "M18 14 H82 Q94 14 94 26 V82 Q94 94 82 94 H18 Q6 94 6 82 V26 Q6 14 18 14 Z"

/** A key as three shapes: the side, the face and a highlight along its top. */
private fun siteSlot(colour: String) = SkinSlot(
    stretchX = listOf(35f, 65f),
    layers = listOf(
        SkinLayer(d = SITE_CAP_BASE, fill = SkinPaint(color = "$colour:darken:0.5")),
        SkinLayer(d = SITE_CAP, fill = SkinPaint(color = colour)),
        SkinLayer(d = "M20 14 H80", stroke = SkinPaint(color = "#FFFFFF:alpha:0.55"), strokeWidth = 5f),
    ),
)

private const val SITE_HEART =
    "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 24 24\"><path fill=\"#FF5C8A\" d=\"M12 21 " +
        "C5 15 2 11.5 2 7.8 C2 5 4.2 3 7 3 C9 3 11 4.2 12 6 C13 4.2 15 3 17 3 C19.8 3 22 5 22 7.8 C22 11.5 19 15 12 21 Z\"/></svg>"

private const val SITE_DROP =
    "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 24 24\"><path fill=\"#4FC3F7\" d=\"M12 2 " +
        "C16 7 19 11 19 15 C19 19 16 22 12 22 C8 22 5 19 5 15 C5 11 8 7 12 2 Z\"/></svg>"

/** Two pictures of the user's own in the icon library, on the shift, delete and Enter keys. */
private suspend fun Seed.siteOwnIcons() {
    IconLibrary.attach(context)
    val library = IconLibrary.get(context)
    val slots = listOf("key.shift" to SITE_HEART, "key.backspace" to SITE_DROP, "key.enter" to SITE_HEART)
    for ((slot, svg) in slots) {
        val added = library.add(svg.toByteArray(), slot) as? com.wasimaster.wmkeyboard.core.icons.LibraryAddResult.Added ?: continue
        repo.setIconOverride(slot, com.wasimaster.wmkeyboard.core.icons.IconOverrides.librarySource(added.icon.id))
    }
}

/** Installs a small icon pack and picks it. */
private suspend fun Seed.siteIconPack() {
    IconPackStore.attach(context)
    val store = IconPackStore.get(context)
    val pack = store.createPack("Drops", id = "docs_drops") ?: store.pack("docs_drops") ?: return
    val slots = listOf("key.shift", "key.backspace", "key.enter", "key.emoji", "chrome.toolbox")
    for (slot in slots) store.setIcon(pack.id, slot, SITE_DROP)
    repo.setIconPack(pack.id)
}

/** The theme editor's features, each on the keyboard. */
private val siteThemeBoards: List<KbShot> = listOf(
    siteWear("themes/editor-board-gradient-live", siteTheme.copy(boardGradient = GradientSpec(listOf(0xFF7B2AB3, 0xFFFF8A5C)))),
    siteScene("themes/editor-see-through-keys") { copy(keyBackground = 0x33303338, modifierKeyBackground = 0x55222428) },
    siteWear("themes/editor-key-shapes", siteTheme.copy(keyShape = KeyShapeKind.HEXAGON)),
    siteWear("themes/editor-honeycomb", siteTheme.copy(honeycomb = true)),
    siteWear("themes/editor-key-shadow", siteLight.copy(keyElevationDp = 8f)),
    siteWear("themes/editor-no-key-shape", siteTheme.copy(keyShape = KeyShapeKind.NONE)),
    KbShot("themes/editor-key-textures", seed = { sitePut(siteTheme.copy(keyTexture = sitePlate())) }),
    siteWear(
        "themes/editor-single-key-styles",
        siteTheme.copy(
            keyOverrides = mapOf(
                "w" to KeyOverride(background = 0xFF2F9E8F, text = 0xFFFFFFFF),
                "a" to KeyOverride(background = 0xFF7B2AB3, text = 0xFFFFFFFF, shape = KeyShapeKind.CIRCLE.name),
                "s" to KeyOverride(background = 0xFF7B2AB3, text = 0xFFFFFFFF, shape = KeyShapeKind.CIRCLE.name),
                "d" to KeyOverride(background = 0xFF7B2AB3, text = 0xFFFFFFFF, shape = KeyShapeKind.CIRCLE.name),
                "SPACE" to KeyOverride(background = 0xFFD9822B, text = 0xFF1B1C1E),
            ),
        ),
    ),
    KbShot("themes/editor-stickers", seed = {
        val star = siteStar()
        sitePut(
            siteTheme.copy(
                decals = listOf(
                    DecalSpec(id = "a", image = star, x = 0.12f, y = 0.24f, scale = 0.2f, rotationDeg = -14f),
                    DecalSpec(id = "b", image = star, x = 0.86f, y = 0.66f, scale = 0.28f, rotationDeg = 18f),
                ),
            ),
        )
    }),
    siteWear(
        "themes/editor-key-press-effect",
        siteTheme.copy(keyEffect = "HEARTS", keyEffectIntensity = 2f, keyEffectSize = 1.5f),
        more = {
            repo.setKeyPopup(false)
            // Or the characters behind G come up over the hearts.
            repo.setLongPressDelayMs(3000)
        },
        // The hearts are born on the phone's clock and fly on Compose's.
    ) { looksOneClock(); press("g", 280) },
    siteWear("themes/editor-key-material", siteTheme.copy(keyMaterial = KeyMaterialSpec(kind = "WOOD"))),
    siteScene("themes/editor-key-caps-art", scene = 2) { withPictureOnKeys(true) },
    siteWear("themes/editor-moving-background", siteTheme.copy(boardEffect = BoardEffectSpec(kind = "SNOW", intensity = 0.9f))) { hold(2_600L) },
    siteWear(
        "themes/editor-key-lighting",
        siteTheme.copy(keyLighting = KeyLightingSpec(pattern = "WAVE", intensity = 1f, sizeDp = 12f, hueSpanDeg = 240f)),
    ) { hold(1_000L) },
    siteWear(
        "themes/editor-touch-bloom",
        siteTheme.copy(touchBloom = TouchBloomSpec(light = 1f, radiusDp = 130f, dip = 0.8f)),
        more = { repo.setKeyPopup(false) },
    ) { press("g", 200) },
    siteWear(
        "themes/editor-glide-trail",
        siteTheme.copy(
            glideTrail = GlideTrailSpec(colors = TrailPalette.RAINBOW.colors, glow = 0.8f, sparkles = "SPARKLES"),
            gestureTrailWidthDp = 10f,
        ),
        more = {
            repo.setGestureTyping(true)
            // The picker of close words opened over the keys and ended the stroke.
            repo.setGestureAmbiguityPicker(false)
            repo.setGesturePostTypeCooldownMs(0)
            repo.setGestureTrailDurationMs(900)
        },
        // The last stretch is drawn fresh: a sparkle is out in half a second.
    ) { glideStroke("he", lift = false); looksSweep("e", "l") },
    siteWear(
        "themes/editor-key-art",
        siteTheme.copy(
            keySkin = KeySkinSpec(
                slots = mapOf(
                    "letter" to siteSlot("face"),
                    "special" to siteSlot("face"),
                    "enter" to siteSlot("accent"),
                    "space" to siteSlot("accent"),
                ),
            ),
            keyBackground = 0xFF4B5563,
            modifierKeyBackground = 0xFF8A4B2F,
        ),
    ),
    KbShot("themes/editor-theme-font", seed = {
        sitePut(siteTheme.copy(fontId = siteFont("SpaceGrotesk", "Space Grotesk"), boldKeyLabels = true))
    }),
    KbShot("themes/editor-font-motion", seed = {
        repo.setKeyPopup(false)
        sitePut(
            siteTheme.copy(
                fontId = siteFont("Inter", "Inter"),
                fontMotions = listOf(FontMotionSpec(trigger = "TOUCH", axes = mapOf("wght" to 900f), radiusDp = 150f, scale = 1.3f)),
            ),
        )
    }, steps = { press("g", 200) }),
    // A field of several lines, or Enter is Done and draws its own mark.
    KbShot("themes/editor-theme-key-icons", kind = "multiline", seed = {
        val star = siteStar()
        sitePut(siteTheme.copy(keyIcons = mapOf("key.shift" to star, "key.backspace" to star, "key.enter" to star)))
    }),
    siteWear("themes/editor-accent", siteTheme.copy(accent = 0xFFFF7A59)) {
        key(Key(label = "", action = KeyAction.Shift))
        settle()
    },
    siteWear(
        "themes/editor-popups",
        siteTheme.copy(
            popupBackground = 0xFF23324A,
            popupText = 0xFFFFFFFF,
            popupSelectedBackground = 0xFFFFC83D,
            popupSelectedText = 0xFF1B1C1E,
        ),
    ) { hold("a") },
    siteWear(
        "themes/editor-toolbar-colors",
        siteTheme.copy(
            suggestionBarBackground = 0xFF23324A,
            toolbarBackground = 0xFF23324A,
            toolbarIcon = 0xFFFFD479,
            toolCircleBackground = 0xFF35507A,
        ),
    ),
    siteWear("themes/editor-panels", siteTheme.copy(secondaryText = 0xFFFFC83D, cardButtonBackground = 0xFFD9822B, cardButtonIcon = 0xFF1B1C1E)) {
        copy("Pick up milk and eggs on the way home")
        copy("https://example.com/recipes/pancakes")
        copy("Meeting moved to 3 pm, room 204")
        panel(PanelMode.CLIPBOARD)
    },
    siteWear(
        "themes/editor-chips",
        siteTheme.copy(
            chipBackground = 0xFF23324A,
            chipActiveBackground = 0xFFFFC83D,
            chipActiveText = 0xFF1B1C1E,
            chipBorderColor = 0xFFFFC83D,
            chipBorderWidthDp = 1.5f,
            chipCornerRadiusDp = 4,
        ),
    ) { panel(PanelMode.UNIT_CONVERT) },
    siteWear("themes/editor-layout", siteTheme.copy(keyHeightDp = 60, keyGapScale = 1.8f, fontScale = 1.3f)),
    siteWear(
        "themes/editor-corners-live",
        siteTheme.copy(keyCornerRadiusDp = 24, modifierKeyCornerRadiusDp = 24, actionKeyCornerRadiusDp = 24),
    ),
    siteWear(
        "themes/editor-animation",
        siteTheme.copy(
            boardGradient = GradientSpec(listOf(0xFF7B2AB3, 0xFF2979FF, 0xFFFF8A5C)),
            animation = ThemeAnimation.FLOW,
            animationSpeed = 3f,
        ),
    ) { hold(1_200L) },
)

/** Glass, families, fonts, icons and backgrounds, on the keyboard. */
private val siteThemeLooks: List<KbShot> = listOf(
    siteGlass("themes/glass-frosted", FrostPreset.FROSTED),
    siteGlass("themes/glass-clear", FrostPreset.CLEAR),
    siteGlass("themes/glass-smoked", FrostPreset.SMOKED, scene = 1),
    siteGlass("themes/glass-liquid", FrostPreset.LIQUID, scene = 2),
    siteScene("themes/background-dimmed", scene = 1) { copy(backgroundImageBrightness = 0.4f) },
    siteScene("themes/background-picture-on-keys", scene = 0) {
        copy(keyBackground = 0xFF303338, modifierKeyBackground = 0xFF222428, boardBackground = 0xFF17181C).withPictureOnKeys(true)
    },
    siteScene("themes/online-photos-matched-colors", scene = 1) {
        copy(keyBackground = 0xB32F7D4F, modifierKeyBackground = 0xB31F5636, accent = 0xFFBFEBD0)
    },
    KbShot("themes/expressive", seed = { repo.setKeyboardThemeId("builtin_expressive") }),
    KbShot("themes/keys-without-borders", seed = { repo.setKeyBorders(false) }),
    siteWear(
        "themes/app-colors-green",
        themeFromSeed("docs-theme", "Evening", 0xFF3B82C4, dark = true).recoloredBy(appPalette(0xFF1E9E54, PaletteStyle.TONAL_SPOT)),
    ),
    KbShot("themes/families-panel", seed = { repo.setThemeGalleryStyle(ThemeGalleryStyle.GROUPED) }, steps = { panel(PanelMode.THEMES) }),
    KbShot("themes/font-on-keys", seed = { repo.setKeyFontId(siteFont("SpaceGrotesk", "Space Grotesk")) }),
    KbShot("themes/font-weight-on-keys", seed = {
        val id = siteFont("Manrope", "Manrope")
        repo.setKeyFontId(id)
        repo.setFontAxes(id, FontAxesSpec(keys = mapOf("wght" to 800f)))
    }),
    // A field of many lines: in one line Enter means Done, whose icon is another slot.
    KbShot("themes/icons-own-on-keys", kind = "multiline", seed = { siteOwnIcons() }),
    KbShot("themes/icon-pack-on-keys", kind = "multiline", seed = { siteIconPack() }),
)

// ---------------------------------------------------------------- the settings app

/** A settings screen with every row shown, at the group or row titled by the string [setting]. */
private fun siteGroup(
    id: String,
    route: String,
    setting: String? = null,
    seed: suspend Seed.() -> Unit = {},
    steps: Steps.() -> Unit = {},
) = Shot(id, route, setting = setting, seed = { repo.setSettingsDepth(SettingsDepth.EVERYTHING); seed() }, steps = steps)

/** The theme editor at one of its sections, open on [theme]. */
private fun siteEditor(id: String, setting: String, theme: ThemeSpec = siteTheme) =
    siteGroup(id, "theme_edit/${siteTheme.id}", setting, seed = { sitePut(theme) })

/** Presses the first row showing [text] and holds it. */
private fun Steps.siteLongPress(text: String) {
    rule.onAllNodesWithText(text).onFirst().performTouchInput { longClick() }
    settle()
}

/** Presses the switch of the row titled [title]: a switch row answers on its switch alone, not on its words. */
internal fun Steps.siteSwitch(title: String) {
    rule.bringIntoView(rule.onAllNodesWithText(title).onFirst())
    settle()
    val row = rule.onAllNodesWithText(title).onFirst().fetchSemanticsNode()
    val middle = row.positionInRoot.y + row.size.height / 2f
    val nearest = rule.onAllNodes(isToggleable()).fetchSemanticsNodes()
        .minBy { kotlin.math.abs(it.positionInRoot.y + it.size.height / 2f - middle) }
    rule.onNode(SemanticsMatcher("the switch of $title") { it.id == nearest.id }).performClick()
    settle()
}

/** Asks for the lock's own sheet, where the locked screen did not raise it by itself. */
private fun Steps.siteUnlock() {
    if (rule.onAllNodesWithText("Cancel").fetchSemanticsNodes().isEmpty()) tap("Unlock")
    settle()
}

/** Lets [millis] of work on background threads finish on a screen whose clock is stopped. */
private fun Steps.siteWait(millis: Long) {
    val until = System.currentTimeMillis() + millis
    while (System.currentTimeMillis() < until) {
        Thread.sleep(50)
        shadowOf(Looper.getMainLooper()).idle()
        rule.mainClock.advanceTimeBy(50)
    }
}

/** Closes the feedback form along with the app: what is pending outlives a test. */
private fun Steps.siteForgetFeedback() {
    val view = (rule.onRoot().fetchSemanticsNode().root as ViewRootForTest).view
    view.findViewTreeLifecycleOwner()?.lifecycle?.addObserver(
        LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_DESTROY) FeedbackForm.pending.value = null
        },
    )
}

/** Two rows an update added, and the bar at the foot that leads to them. */
private suspend fun Seed.siteNewSettings() {
    val rows = setOf(
        "typing/corrections#typing_lm_strength_title",
        "typing/corrections#typing_context_revision_title",
    )
    val info = context.packageManager.getPackageInfo(context.packageName, 0)
    context.getSharedPreferences("new_settings", Context.MODE_PRIVATE).edit()
        .putLong("version_code", androidx.core.content.pm.PackageInfoCompat.getLongVersionCode(info))
        .putStringSet("fresh", rows)
        .putStringSet("last_added", rows)
        .putBoolean("bar_open", true)
        .commit()
    repo.setNeuralContext(true)
}

/** The app lock on, answered with [method] and [secret], nothing opened yet. */
private suspend fun Seed.siteLocked(method: AppLockMethod, secret: String) {
    AppLockSession.clear()
    AppLockSession.clearConfig()
    repo.setAppLockMethod(method, AppLockSecret.hash(secret))
    repo.setAppLockTargets(AppLockTargets.defaultIds)
    repo.setAppLockEnabled(true)
}

/** [siteLocked] with nothing left of an earlier shot's check, and no fingerprint asked for ahead of the secret. */
private suspend fun Seed.siteGate(method: AppLockMethod, secret: String) {
    siteLocked(method, secret)
    AppLockSession.prompting = null
    AppLockSession.promptingIn = null
    AppLockSession.secretEntry = false
    AppLockSession.sheet = null
    repo.setAppLockBiometricShortcut(false)
}

/** The app lock on, and its own screen already opened with the PIN. */
private suspend fun Seed.siteUnlocked() {
    siteLocked(AppLockMethod.PIN, "2580")
    AppLockSession.grantConfig()
    AppLockSession.grant(android.os.SystemClock.elapsedRealtime())
}

private const val SITE_PLACE = "a1b2c3d4"

/** A backup location on a server of the user's own. */
private suspend fun Seed.sitePlace() = repo.upsertBackupLocation(
    com.wasimaster.wmkeyboard.core.settings.BackupLocation(
        id = SITE_PLACE,
        type = com.wasimaster.wmkeyboard.core.settings.BackupDestination.WEBDAV,
        name = "Home server",
        webDavUrl = "https://cloud.example.com/dav",
    ),
)

private suspend fun Seed.siteSync() {
    sitePlace()
    repo.setSyncLocation(SITE_PLACE, true)
    repo.setSyncEnabled(true)
}

/** A few settings changed, and a restore point from before. */
private suspend fun Seed.siteChanges() {
    // The history outlives a test, and the app's own start-up writes land in it: both go first.
    repo.settleOnStart()
    repo.setSettingsHistory(false)
    repo.setKeySound(true)
    repo.setKeyPopup(false)
    repo.setSettingsHistory(true)
    repo.createRestorePoint("Before the new theme", "0.6.9")
    repo.setKeyboardThemeId("builtin_ocean")
    repo.setKeyBorders(true)
    repo.setNumberRow(true)
}

/** The commands other apps may send, a few of them allowed. */
private suspend fun Seed.siteAutomation() {
    repo.setAutomationEnabled(true)
    repo.setAutomationAllowed(AutomationPermission.LAYOUT, true)
    repo.setAutomationAllowed(AutomationPermission.THEME, true)
    repo.setAutomationAllowed(AutomationPermission.EXPORT_DATA, true)
    repo.setAutomationExportFolder("content://com.android.externalstorage.documents/tree/primary%3ADocuments%2FKeyboard")
}

private val siteAboutShots: List<Shot> = listOf(
    siteGroup("reference/settings/about-feedback-form", "about", seed = { FeedbackForm.pending.value = null }) {
        siteForgetFeedback()
        tap("Send feedback")
    },
    siteGroup("reference/settings/about-app-version", "about", "about_app_title"),
    siteGroup("reference/settings/about-data", "about", "about_data_title"),
    siteGroup("reference/settings/about-settings-app", "about", "about_settings_app_title"),
    siteGroup("reference/settings/about-top-bar", "about/top_bar", seed = {
        repo.setTopBarButton(TopBarButton.UNDO, true)
        repo.setTopBarButton(TopBarButton.REDO, true)
        repo.setTopBarButton(TopBarButton.HOME, true)
    }),
    siteGroup("reference/settings/about-storage", "storage", seed = { typingStats(); lexicon("tomorrow" to 210, "pancakes" to 12) }),
    siteGroup("reference/settings/about-third-party", "about", "about_third_party_title"),
    siteGroup("reference/settings/index-settings-depth", "about") { tap("How many settings to show") },
    siteGroup("reference/settings/index-new-settings", "typing", seed = { siteNewSettings() }) { tap("Show me") },
    siteGroup("reference/settings/index-row-menu", "accessibility") { siteLongPress("High contrast keys") },
    siteGroup("reference/settings/index-page-undo", "accessibility", seed = { repo.setPageUndoButton(true) }) {
        siteSwitch("High contrast keys")
        // The change is written and entered in the history off the main thread.
        siteWait(1_500)
        ringNode { onAllNodesWithContentDescription("made on this page", substring = true).onFirst() }
    },
    siteGroup("reference/settings/index-try-keyboard", "accessibility", seed = { repo.setKeyboardPreviewButton(true) }) {
        ringNode { onAllNodesWithContentDescription("Try the keyboard").onFirst() }
    },
    siteGroup("reference/settings/index-favourites", "typing", seed = { repo.setFavouritesButton(true) }) { tapIcon("Open favourites") },
    siteGroup("reference/settings/accessibility-motion-group", "accessibility", "accessibility_motion_title"),
    siteGroup("reference/settings/accessibility-settings-app-group", "accessibility", "accessibility_settings_app_title"),
    siteGroup("reference/settings/app-lock-pin", "dictionary", seed = { siteGate(AppLockMethod.PIN, "2580") }) { siteUnlock() },
    siteGroup("reference/settings/app-lock-pattern", "dictionary", seed = { siteGate(AppLockMethod.PATTERN, "0124678") }) { siteUnlock() },
    siteGroup("reference/settings/app-lock-method", "applock", "privacy_lock_method_group_title", seed = { siteUnlocked() }),
    siteGroup("reference/settings/app-lock-tools", "applock", "privacy_lock_tools_title", seed = { siteUnlocked() }),
    siteGroup("reference/settings/app-lock-behaviour", "applock", "privacy_lock_behaviour_group_title", seed = { siteUnlocked() }),
    siteGroup("reference/settings/appearance-strip-buttons", "appearance/toolbar", "appearance_strip_buttons_section_title"),
    siteGroup("reference/settings/appearance-second-toolbar", "appearance/toolbar", "appearance_second_toolbar_section_title", seed = {
        repo.setSecondToolbar(true)
        repo.setSecondToolbarTools(toolKeysOf(ToolbarTool.EMOJI, ToolbarTool.CLIPBOARD, ToolbarTool.NOTES, ToolbarTool.CALCULATOR))
    }),
    siteGroup("reference/settings/appearance-toolbox", "appearance/toolbox", "appearance_toolbox_section_title"),
    siteGroup("reference/settings/appearance-animations", "appearance/animations", "animations_typing_section_title"),
)

private val siteDataShots: List<Shot> = listOf(
    siteGroup("reference/settings/backup-locations", "backup", "backup_locations_title", seed = { sitePlace() }),
    siteGroup("reference/settings/backup-automatic", "backup/auto", "backup_auto_targets_title", seed = {
        sitePlace()
        repo.setAutoBackupEnabled(true)
    }),
    siteGroup("reference/settings/backup-one-location", "backup/location/$SITE_PLACE", seed = { sitePlace(); repo.setAutoBackupEnabled(true) }),
    siteGroup("reference/settings/backup-sync", "backup/sync", "backup_sync_targets_title", seed = { siteSync() }),
    siteGroup("reference/settings/backup-history", "backup/history", seed = { siteChanges() }),
    siteGroup("privacy/backup-automatic-protect", "backup/auto", "backup_auto_protect_title", seed = {
        sitePlace()
        repo.setAutoBackupEnabled(true)
        repo.setAutoBackupEncrypt(true)
        repo.setAutoBackupPassphrase("correct horse battery")
    }),
    siteGroup("privacy/backup-add-location", "backup") { tap("Add a location") },
    siteGroup("privacy/backup-sync-contents", "backup/sync", "backup_sync_contents_title", seed = { siteSync() }),
    siteGroup("reference/settings/data-saver-when", "datasaver", "datasaver_when_group", seed = { repo.setDataSaverManual(true) }),
    siteGroup("reference/settings/data-saver-background", "datasaver", "datasaver_background_group", seed = { repo.setDataSaverManual(true) }),
    siteGroup("reference/settings/data-saver-ondemand", "datasaver", "datasaver_ondemand_group", seed = { repo.setDataSaverManual(true) }),
    siteGroup("privacy/data-saver-offline", "datasaver", "datasaver_offline_group", seed = { repo.setDataSaverManual(true) }),
    siteGroup("privacy/delete-data-storage", "storage", seed = { typingStats(); lexicon("tomorrow" to 210, "pancakes" to 12) }) { scrollTo("Your data") },
    siteGroup("privacy/offline-feature-libraries", "feature_libraries"),
    siteGroup("privacy/offline-app-language", "about") { tap("App language") },
    siteGroup("privacy/permissions-explained", "typing/suggestions") { siteSwitch("Suggest contact names") },
    siteGroup("privacy/permissions-tools", "tool_dashboard"),
    siteGroup("privacy/privacy-shade-settings", "tool/PRIVACY_SHADE"),
    siteGroup("privacy/privacy-shade-apps", "tool/PRIVACY_SHADE", "tooldetail_privacy_shade_apps_title", seed = {
        siteShareApps("Messages", "Mail", "Bank")
        for (app in listOf("messages", "mail", "bank")) repo.setPrivacyShadeApp("com.example.share$app", true)
    }),
    siteGroup("privacy/privacy-shade-photo-settings", "tool/PRIVACY_SHADE", "tooldetail_privacy_shade_photo_group"),
    siteGroup("privacy/incognito-settings", "privacy", "privacy_incognito_group_title"),
    siteGroup("privacy/network-services", "servers", "servers_section_weather"),
    siteGroup("privacy/network-google-libraries", "privacy", "privacy_google_libraries_title"),
    siteGroup("reference/settings/permissions-special", "permissions", "privacy_permissions_special_group_title"),
    siteGroup("reference/settings/permissions-shell", "permissions", "shell_access_group_title"),
    siteGroup("reference/settings/permissions-install", "permissions", "privacy_permissions_install_group_title"),
    siteGroup("reference/settings/privacy-other-apps", "privacy", "privacy_other_apps_group_title"),
    siteGroup("reference/settings/privacy-downloads", "privacy", "privacy_downloads_group_title"),
    siteGroup("reference/settings/privacy-incognito", "privacy", "privacy_incognito_group_title", seed = { repo.setIncognito(true) }),
    siteGroup("reference/automation-screen", "automation", seed = { siteAutomation() }),
    siteGroup("reference/automation-export", "automation", "automation_export_group_title", seed = { siteAutomation() }),
    siteGroup("reference/import-hub", "import_hub"),
    siteGroup("start/migrating-import-page", "import_hub", "import_hub_screens_group"),
    siteGroup("reference/espanso-import", "expander") { scrollTo("Import"); tap("Import") },
    siteGroup("start/supporters-page", "supporters"),
)

private val siteLayoutShots: List<Shot> = listOf(
    siteGroup("reference/settings/emoji-suggestions-group", "emoji", "langemoji_emoji_suggestions_title"),
    siteGroup("reference/settings/emoji-skin-tone-group", "emoji", "langemoji_emoji_skin_tone_group_title"),
    siteGroup("reference/settings/emoji-added", "emojiadded"),
    Shot("reference/settings/fonts-axes", "", launch = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        val id = siteFont("Manrope", "Manrope")
        repo.setKeyFontId(id)
        repo.setFontAxes(id, FontAxesSpec(keys = mapOf("wght" to 700f)))
        link("wmkeyboard://settings/fonts/axes/LATIN/${Uri.encode(id)}")
    }),
    siteGroup("reference/settings/icons-library", "icons/library", seed = { siteOwnIcons() }),
    // The slots are folded away by group. The picker opens on a search field and never reads idle, so its clock is stopped.
    Shot("reference/settings/icons-slot-picker", "icons", freezeClock = true, steps = { tap("Keys"); siteWait(1_000); tap("Shift"); siteWait(1_500) }),
    siteGroup("reference/settings/keymap-identity", "keymap_edit/builtin_qwerty", "layout_editor_layout_section_title"),
    siteGroup("reference/settings/keymap-number-row", "global_row/NUMBER"),
    siteGroup("reference/settings/keypress-sound", "keypress/haptics", "hardware_sound_group_title", seed = { repo.setKeySound(true) }),
    siteGroup("reference/settings/keypress-popup", "keypress/popup", "keypress_popup_group_title"),
    siteGroup("reference/settings/keypress-delete-keys", "keypress/delete", "typing_group_backspace_title"),
    siteGroup("reference/settings/keypress-alternates", "keypress/alternates", "keypress_alternates_group_title"),
    siteGroup("reference/settings/keypress-timing", "keypress/timing", "keypress_timing_group_title"),
    // The group is drawn only for layouts that are the user's own.
    siteGroup("reference/settings/layout-your-layouts", "layout", "langemoji_lang_your_layouts_title", seed = {
        repo.upsertCustomLayout(requireNotNull(BuiltInLayouts.byId(BuiltInLayouts.QWERTY_ID)).copy(id = "custom_docs_qwerty", name = "My QWERTY"))
        repo.upsertCustomLayout(requireNotNull(BuiltInLayouts.byId(BuiltInLayouts.DVORAK_ID)).copy(id = "custom_docs_dvorak", name = "Dvorak for work"))
        repo.setEnabledLayoutIds(listOf(BuiltInLayouts.QWERTY_ID, "custom_docs_qwerty"))
    }),
    siteGroup("reference/settings/layout-number-row", "layout/numberrow", "layout_number_row_title", seed = { repo.setNumberRow(true) }),
    siteGroup("reference/settings/layout-arrow-row", "layout/arrowrow", "layout_arrow_row_title", seed = { repo.setArrowRow(true) }),
    siteGroup("reference/settings/layout-symbols", "layout/symbols", "layout_symbols_title"),
    siteGroup("reference/settings/layout-numerals", "layout/symbols", "layout_numerals_title"),
    siteGroup("reference/settings/layout-size", "layout/size"),
    siteGroup("reference/settings/modes-rearrange", "modes", "modes_rearrange_group_title", seed = { repo.setModesEnabled(true) }),
    siteGroup("reference/settings/rows-app-room", "rows", "rows_app_room_title"),
    siteGroup("reference/settings/rows-fancy-text", "rows", "rows_fancy_title"),
    siteGroup("reference/settings/rows-recent-words", "rows", "typing_recent_word_bar_title", seed = { repo.setRecentWordBar(true) }),
    siteGroup("reference/settings/rows-write-clip", "rows", "rows_bar_clip_write_title"),
    siteGroup("reference/settings/rows-dictionary-bar", "rows", "rows_dictionary_bar_title", seed = { repo.setDictionaryBarEnabled(true) }),
    siteGroup("reference/settings/rows-symbol-row", "rows", "rows_symbol_row_title", seed = { repo.setSymbolRowEnabled(true) }),
    siteGroup("reference/settings/rows-symbol-set-editor", "symbol_set_edit/docs-maths", seed = {
        repo.upsertSymbolSet(SymbolSet(id = "docs-maths", name = "Maths", chars = listOf("+", "−", "×", "÷", "=", "≠", "≤", "≥", "√", "π", "∞", "∑")))
    }),
    siteGroup("reference/settings/selection-actions-list", "selection_macros/actions", seed = { repo.setSelectionMacrosEnabled(true) }),
    siteGroup("reference/settings/selection-actions-icons", "selection_macros/icons", seed = { repo.setSelectionMacrosEnabled(true) }),
    siteGroup("reference/settings/selection-actions-ai", "selection_macros/ai", seed = {
        repo.setSelectionMacrosEnabled(true)
        repo.setSelectionMacroAiActions(listOf("builtin_fix_grammar", "builtin_shorter"))
    }),
    siteGroup("reference/settings/selection-actions-zones", "selection_macros/zones", seed = {
        repo.setSelectionMacrosEnabled(true)
        repo.setSelectionMacroTimeZones(listOf("Asia/Tokyo", "America/New_York", "UTC"))
    }),
    siteGroup("reference/settings/share-sheet-settings", "share_sheet", seed = { repo.setShareSheetEnabled(true) }),
    siteGroup("reference/settings/tools-permissions-space", "tool_dashboard"),
)

private val siteTypingShots: List<Shot> = listOf(
    siteGroup("reference/settings/typing-writing", "typing/writing", "typing_group_capitals_title"),
    siteGroup("reference/settings/typing-learned-corrections", "learnedcorrections", seed = { siteSlips() }),
    siteGroup("reference/settings/typing-autopilot", "typing/autopilot"),
    siteGroup("reference/settings/typing-words-on-keys", "typing/octopus", seed = { repo.setOctopusEnabled(true) }),
    siteGroup("reference/settings/typing-codes", "typing/codes", "typing_group_otp_title", seed = { repo.setOtpChipEnabled(true) }),
    siteGroup("reference/settings/typing-glide", "typing/gestures/glide", seed = { repo.setGestureTyping(true) }),
    siteGroup("reference/settings/typing-glide-tuning", "typing/gestures/glide", "typing_group_glide_tuning_title", seed = { repo.setGestureTyping(true) }),
    siteGroup("reference/settings/typing-glide-checkup", "typing/gestures/glide/checkup", seed = { repo.setGestureTyping(true) }),
    siteGroup("reference/settings/typing-flicks", "typing/gestures/flicks", "typing_group_flicks_title"),
    siteGroup("reference/settings/typing-enter-key", "typing", "typing_group_enter_title"),
    siteGroup("reference/gestures-finger-swipes", "typing/gestures/flicks", "typing_group_finger_swipes_title"),
    siteGroup("reference/gestures-pinch", "typing/gestures/flicks", "typing_group_pinch_title"),
    siteGroup("reference/gestures-shake", "typing/gestures/flicks", "typing_group_shake_title"),
    siteGroup("reference/gestures-one-finger", "typing/gestures/flicks", "typing_group_one_finger_title"),
)

// ---------------------------------------------------------------- the theme screens

private val siteThemeShots: List<Shot> = listOf(
    Shot("themes/file-import-confirm", "", launch = {
        openFile(file("Aurora.wmtheme.json", File("../docs/src/assets/themes/aurora.wmtheme.json").readText()))
    }),
    // The first family of the gallery: a card further down is not drawn until the page is scrolled near it.
    siteGroup("themes/families-card", "themes", seed = { repo.setThemeGalleryStyle(ThemeGalleryStyle.GROUPED) }) { scrollTo("Nightfall") },
    siteGroup("themes/families-separate", "themes", seed = { repo.setThemeGalleryStyle(ThemeGalleryStyle.FLAT) }) { scrollTo("Separate") },
    siteGroup("themes/families-looks-row", "theme_edit/${siteTheme.id}", "theme_variant_section_title", seed = {
        sitePut(siteTheme.copy(familyName = "My evening", variants = listOf(siteLight.copy(id = "docs-theme-day", name = "Daylight"))))
    }),
    siteGroup("themes/glass-section", "theme_edit/${siteTheme.id}", "theme_glass_section_title", seed = {
        sitePut(siteGlassy.copy(backgroundImage = sitePicture()).dressedForGlass(FrostPreset.FROSTED))
    }),
    siteGroup("themes/online-photos-picker", "theme_edit/${siteTheme.id}", seed = { sitePut(siteTheme) }) {
        // The editor's sections are folds, closed until their heading is pressed.
        tap("Board")
        tap("Background image")
    },
    siteGroup("themes/online-photos-browse", "photo_browse", seed = {
        fakeWeb()
        repo.setUnsplashApiKey("docs")
        repo.setPexelsApiKey("docs")
    }) { siteWait(3_000) },
    siteGroup("themes/online-photos-rotation", "photo_rotation", "photo_rotation_schedule_section_title", seed = {
        repo.setPhotoRotateEnabled(true)
        repo.setPhotoRotateSources(setOf(RotationSourceKind.SAVED, RotationSourceKind.ONLINE))
    }),
    siteGroup("themes/online-photos-rotation-look", "photo_rotation", "photo_rotation_look_section_title", seed = { repo.setPhotoRotateEnabled(true) }),
    siteGroup("themes/background-sizes", "theme_assets/${siteTheme.id}", seed = {
        sitePut(siteGlassy.copy(backgroundImage = sitePicture(), keyTexture = sitePlate()))
    }),
    siteGroup("themes/editor-rule-sheet", "theme_rules/${siteTheme.id}", seed = { sitePut(siteTheme) }, steps = { tap("Example") }),
    siteGroup("themes/editor-font-screen", "theme_fonts/${siteTheme.id}", seed = {
        sitePut(siteTheme.copy(fontId = siteFont("Inter", "Inter")))
    }),
    siteGroup("themes/app-colors-settings", "themes/modes", "theme_app_colors_section_title", seed = { repo.setAppColorsEnabled(true) }),
    siteGroup("themes/icons-library", "icons/library", seed = { siteOwnIcons() }),
)

/** The theme editor's sections, one picture each, for the page that lists them. */
private val siteEditorShots: List<Shot> = listOf(
    siteEditor("reference/settings/themes-looks", "theme_variant_section_title"),
    siteEditor("reference/settings/themes-seed", "theme_seed_section_title"),
    siteEditor("reference/settings/themes-board", "theme_board_section_title"),
    siteEditor("reference/settings/themes-glass", "theme_glass_section_title", siteTheme.dressedForGlass(FrostPreset.FROSTED)),
    siteEditor("reference/settings/themes-keys", "theme_keys_section_title"),
    siteEditor("reference/settings/themes-key-textures", "theme_texture_section_title"),
    siteEditor(
        "reference/settings/themes-single-key", "theme_key_override_section_title",
        siteTheme.copy(keyOverrides = mapOf("w" to KeyOverride(background = 0xFF2F9E8F, text = 0xFFFFFFFF))),
    ),
    siteEditor("reference/settings/themes-stickers", "theme_decal_section_title"),
    siteEditor("reference/settings/themes-accent", "theme_accent_section_title"),
    siteEditor("reference/settings/themes-toolbar-parts", "theme_parts_section_title"),
    siteEditor("reference/settings/themes-panels", "theme_panels_section_title"),
    siteEditor("reference/settings/themes-chips", "theme_chips_section_title"),
    siteEditor("reference/settings/themes-corners", "theme_corners_section_title", siteTheme.copy(keyCornerRadiusDp = 16)),
    siteEditor("reference/settings/themes-layout", "theme_layout_section_title", siteTheme.copy(keyGapScale = 1.4f)),
    siteEditor(
        "reference/settings/themes-animation", "theme_animation_section_title",
        siteTheme.copy(boardGradient = GradientSpec(listOf(0xFF7B2AB3, 0xFFFF8A5C))),
    ),
    siteEditor("reference/settings/themes-press-effect", "theme_effect_section_title", siteTheme.copy(keyEffect = "HEARTS")),
    siteEditor("reference/settings/themes-key-material", "theme_material_section_title", siteTheme.copy(keyMaterial = KeyMaterialSpec(kind = "WOOD"))),
    siteEditor("reference/settings/themes-key-caps-art", "theme_key_caps_art_section_title"),
    siteEditor("reference/settings/themes-moving-background", "theme_board_effect_section_title"),
    siteEditor("reference/settings/themes-key-lighting", "theme_lighting_section_title"),
    siteEditor("reference/settings/themes-touch-bloom", "theme_touch_bloom_section_title"),
    siteEditor("reference/settings/themes-glide-trail", "theme_glide_trail_section_title"),
    siteEditor("reference/settings/themes-key-art", "theme_skin_section_title"),
    siteEditor("reference/settings/themes-font-sound", "theme_font_sound_section_title"),
)

// ---------------------------------------------------------------- statistics

private const val SITE_QWERTY = "builtin_qwerty"

/** Slips and fixes the keyboard has learned from. */
private fun Seed.siteSlips() {
    val file = File(context.filesDir, LEARNED_CORRECTIONS_FILE)
    file.delete()
    file.parentFile?.mkdirs()
    val memory = CorrectionMemory(file)
    val slips = listOf(
        CorrectionMemory.Habit(CorrectionMemory.HabitKind.SUBSTITUTION, 'r', 'e', 12),
        CorrectionMemory.Habit(CorrectionMemory.HabitKind.SPACE_SLIP, 'b', null, 7),
        CorrectionMemory.Habit(CorrectionMemory.HabitKind.MISSING, null, 't', 4),
    )
    for (slip in slips) memory.setHabit(SITE_QWERTY, slip.key, slip.count)
    memory.setPair("tomorow", "tomorrow", 5)
    memory.setPair("recieve", "receive", 3)
    memory.save()
}

/** The tap map of a QWERTY board: common letters tapped more, each a little to every side of its middle. */
private fun siteHeatmap(): Map<String, Any> {
    val keys = listOf("qwertyuiop" to 0.0, "asdfghjkl" to 0.5, "zxcvbnm" to 1.5).flatMapIndexed { row, (letters, start) ->
        letters.mapIndexed { i, letter -> Triple(letter, start + i + 0.5, row + 0.5) }
    }
    val cells = HashMap<String, Int>()
    var taps = 0
    for ((letter, x, y) in keys) {
        val weight = 26 - "etaoinsrhldcumfpgwybvkxjqz".indexOf(letter)
        for (stepY in -1..1) for (stepX in -1..1) {
            val column = ((x + 0.1 + stepX * 0.25) / 0.25).toInt().coerceAtLeast(0)
            val line = ((y + 0.1 + stepY * 0.25) / 0.25).toInt().coerceAtLeast(0)
            val count = weight * (if (stepX == 0 && stepY == 0) 6 else 2)
            cells.merge((line * 512 + column).toString(), count, Int::plus)
            taps += count
        }
    }
    return mapOf(
        SITE_QWERTY to mapOf(
            "name" to "QWERTY",
            "taps" to taps,
            "cells" to cells,
            "keys" to keys.map { (letter, x, y) -> mapOf("label" to letter.toString(), "x" to x, "y" to y) },
        ),
    )
}

/** Half a year of everyday typing in the statistics, every part of the page filled. */
private fun siteCounts(days: Int = 120): Map<String, Any> {
    val today = TypingStatsMath.localEpochDay(System.currentTimeMillis(), TimeZone.getDefault())
    val perDay = (0 until days).filter { it % 13 != 9 }.associate { back ->
        val chars = 1_800 + back * 37 % 11 * 240
        (today - back).toString() to mapOf("chars" to chars, "words" to chars / 5, "backspaces" to chars / 12, "activeMs" to chars * 190)
    }
    val hours = listOf(40, 10, 0, 0, 0, 5, 60, 320, 540, 610, 480, 430, 520, 470, 390, 410, 450, 520, 640, 780, 910, 860, 520, 190)
    return mapOf(
        "days" to perDay,
        "totalChars" to 214_000,
        "totalWords" to 42_800,
        "totalBackspaces" to 17_000,
        "totalActiveMs" to 40_600_000L,
        "hourHistogram" to hours,
        "weekHourHistogram" to (0 until 7).flatMap { day -> hours.map { if (day < 5) it else it / 3 } },
        "keystrokesSaved" to 31_000,
        "wordsPredicted" to 5_200,
        "wordsCompleted" to 8_400,
        "glideWords" to 9_600,
        "glideDistanceMm" to 760_000.0,
        "voiceWords" to 6_400,
        "voicePhrases" to 520,
        "voiceMs" to 2_700_000L,
        "wordLetters" to 188_000,
        "peakBurstWpm" to 61.0,
        "autocorrects" to 1_300,
        "autocorrectsKept" to 1_180,
        "autocorrectsUndone" to 90,
        "offersTaken" to 64,
        "handFixes" to 410,
        "bestCleanRun" to 88,
        "punctuation" to mapOf("." to 1_400, "," to 900, "?" to 320, "!" to 260),
        "shoutedWords" to 42,
        "longestWordLetters" to 17,
        "longestGlideLetters" to 14,
        "longestBurstMs" to 94_000L,
        "longestBackspaceRun" to 46,
        "wordsDeletedWhole" to 380,
        "emojiSent" to 940,
        "wordsByLanguage" to mapOf("en" to 29_700, "es" to 12_288, "fr" to 812),
        "heatmaps" to siteHeatmap(),
    )
}

private suspend fun Seed.siteStats() {
    repo.setTypingStatsEnabled(true)
    siteWriteCounts(TypingStats.FILE_PATH, siteCounts())
}

/** The same counts from someone with habits: late evenings, weekdays, few backspaces, full stops. */
private suspend fun Seed.siteHabits() {
    siteStats()
    val hours = listOf(520, 260, 90, 10, 0, 0, 0, 60, 120, 180, 200, 190, 240, 210, 180, 190, 220, 260, 300, 360, 480, 640, 860, 820)
    val habits = mapOf(
        "hourHistogram" to hours,
        "weekHourHistogram" to (0 until 7).flatMap { day -> hours.map { if (day < 5) it else it / 8 } },
        "totalBackspaces" to 9_800,
        "punctuation" to mapOf("." to 2_600, "," to 900, "?" to 120, "!" to 90),
    )
    siteWriteCounts(TypingStats.FILE_PATH, siteCounts() + habits)
}

private fun Seed.siteWriteCounts(path: String, counts: Map<String, Any>) {
    val file = File(context.filesDir, path)
    file.delete()
    file.parentFile?.mkdirs()
    file.writeText(JSONObject(counts).toString())
}

/** This phone's counts and a tablet's, which sync brought. */
private suspend fun Seed.siteTwoDevices() {
    siteStats()
    Settings.Global.putString(context.contentResolver, "device_name", "Phone")
    val tablet = siteCounts(days = 9) + mapOf("totalChars" to 21_000, "totalWords" to 4_200, "deviceName" to "Tablet")
    siteWriteCounts(TypingStats.DEVICES_FILE_PATH, mapOf("0f1e2d3c4b5a69788796a5b4c3d2e1f0" to tablet))
}

/** The statistics page at the part headed [header]. */
private fun siteStatsPart(id: String, header: String, seed: suspend Seed.() -> Unit = { siteStats() }) =
    siteGroup("reference/settings/statistics-$id", "statistics", seed = seed) { scrollTo(header) }

private val siteStatsShots: List<Shot> = listOf(
    siteStatsPart("level", "Your level"),
    siteStatsPart("achievements", "Achievements"),
    siteStatsPart("streaks", "Streaks"),
    siteStatsPart("typos", "Typos"),
    siteStatsPart("heatmap", "Where you tap"),
    siteStatsPart("devices", "Your level") { siteTwoDevices() },
    siteStatsPart("sources", "Where your words come from"),
    siteStatsPart("persona", "Who you are when you type") { siteHabits() },
    siteStatsPart("punctuation", "Punctuation"),
    siteStatsPart("record-book", "Record book"),
    siteStatsPart("languages", "Languages"),
    siteStatsPart("voice", "Words spoken"),
    siteStatsPart("personal-bests", "Personal bests"),
    siteStatsPart("in-other-words", "In other words"),
    siteGroup("reference/easter-eggs-game-stats", "statistics", seed = {
        siteStats()
        EggPrefs(context).apply {
            gameFound = true
            gameHighScore = 1_840
            gameBestLevel = 7
            gameRounds = 23
            gamePlayMs = 41 * 60_000L
            gameKeysCaught = 2_310L
            gameWordsSpelled = 96
        }
    }) { scrollTo("Keycap catcher") },
    // Play stays dim for the first beat, so the taps that opened the game do not start it.
    Shot(
        "reference/easter-eggs-game", "egg_game", freezeClock = true,
        seed = { EggPrefs(context).gameFound = true }, steps = { siteWait(3_000) },
    ),
)

// ---------------------------------------------------------------- plugins

private class SitePlugin(val manifest: PluginManifest, val script: String)

/** The part of plugins/[page].mdx under [heading], up to the next heading of its level. */
private fun siteSection(page: String, heading: String): String {
    val text = File("../docs/src/content/docs/plugins/$page.mdx").readText()
    check("\n## $heading\n" in text) { "$page has no \"$heading\"" }
    return text.substringAfter("\n## $heading\n").substringBefore("\n## ")
}

/** The first block of [section] titled [title]. */
private fun siteBlock(section: String, title: String): String {
    val fence = Regex("```[a-z]+ title=\"" + Regex.escape(title) + "\"\n")
    val start = requireNotNull(fence.find(section)) { "no $title" }.range.last + 1
    return section.substring(start).substringBefore("\n```")
}

/** A plugin the docs print whole: its manifest and its script, as the page has them. */
private fun siteDocsPlugin(heading: String, page: String = "examples"): SitePlugin {
    val section = siteSection(page, heading)
    val read = PluginManifestCodec.read(siteBlock(section, "plugin.json"))
    check(read is PluginManifestResult.Ok) { "$heading: $read" }
    return SitePlugin(read.manifest, siteBlock(section, "main.py"))
}

/** A plugin made of [script] alone. */
private fun siteScript(name: String, script: String, api: Int = PluginManifestCodec.PACKAGE_API, permissions: List<String> = emptyList()) =
    SitePlugin(
        PluginManifest(
            format = PluginManifestCodec.FORMAT,
            id = "com.example." + name.lowercase().filter { it.isLetter() },
            name = name,
            pluginVersion = "1.0.0",
            author = "Example Studio",
            apiVersion = api,
            permissions = permissions,
        ),
        script,
    )

/** Installs [plugins] and nothing else. The store is the process's own, so what the test before left goes first. */
private fun Seed.siteInstall(vararg plugins: SitePlugin): PluginStore {
    PluginStore.attach(context)
    val store = PluginStore.get(context)
    store.reload()
    store.plugins().forEach { store.delete(it.id) }
    store.setSubsystemEnabled(true)
    store.setAllowRisky(true)
    for (plugin in plugins) store.adopt(plugin.manifest, plugin.script)
    return store
}

/** The keyboard with one plugin open, then [steps]. */
private fun sitePanel(
    id: String,
    plugin: () -> SitePlugin,
    seed: suspend Seed.(PluginStore) -> Unit = {},
    steps: KbSteps.() -> Unit = {},
) = KbShot(id, seed = { seed(siteInstall(plugin())) }, steps = {
    panel(PanelMode.PLUGINS)
    pause(1_000)
    service.onPluginOpen(plugin().manifest.id)
    pause(2_000)
    settle()
    steps()
})

/** Puts the caret in the open plugin's text box number [index], then types [text] there. */
private fun KbSteps.siteFill(index: Int, text: String) {
    val running = service.uiState.value.plugins as PluginPanelUi.Running
    service.onPluginInputFocus(running.ui.targets().inputs[index].id)
    settle()
    type(text)
    pause(1_000)
    settle()
}

/** Hands the keys back to the app's field, so the plugin's panel has the whole board to draw on. */
private fun KbSteps.siteLeaveBox() {
    service.onPluginInputFocus(null)
    settle()
}

/** Presses the plugin's [button] and gives its script time to answer. */
private fun KbSteps.sitePress(button: String) {
    tap(button)
    pause(1_000)
    settle()
}

private val siteExamplePlugins = listOf("Tip splitter", "Quick notes", "Unit converter", "Kaomoji board", "QR code maker", "Stopwatch")

private const val SITE_CARD_SCRIPT = """from wm import plugin, ui


def nothing():
    pass


def render():
    with ui.card(title="Today"):
        ui.stat("Now", "21°", caption="Dhaka")
        with ui.row():
            ui.button("Refresh", on_click=nothing)
            ui.button("Share", on_click=nothing)
"""

private const val SITE_LIST_SCRIPT = """from wm import plugin, ui

NOTES = [("Milk, eggs and bread", "Today"), ("Library books are due", "Friday"), ("Ask about the spare key", "Monday")]


def nothing(text=None):
    pass


def render():
    ui.list(
        [
            ui.item(text, subtitle=when, icon="sticky_note_2", on_click=nothing, actions={"Delete": nothing})
            for text, when in NOTES
        ],
        empty="No notes yet",
    )
"""

private const val SITE_NUMBERS_SCRIPT = """from wm import plugin, ui


def render():
    with ui.column():
        with ui.row():
            ui.ring(0.7, label="Water")
            ui.stat("Steps", "6,240", caption="Goal 8,000")
        ui.chart([3, 5, 2, 6, 4, 7, 5], kind="bar", labels=["M", "T", "W", "T", "F", "S", "S"])
"""

private const val SITE_COLOURS_SCRIPT = """from wm import plugin, ui


def nothing():
    pass


def render():
    with ui.column():
        ui.label("Saved", color="success")
        ui.label("Almost out of space", color="warning")
        ui.label("Could not connect", color="danger")
        with ui.row():
            ui.button("Keep", on_click=nothing, primary=True)
            ui.button("Delete all", on_click=nothing, color="danger")
"""

private const val SITE_DIALOG_SCRIPT = """from wm import plugin, ui


def answered(choice):
    pass


def ask_to_clear():
    ui.dialog("Delete every note?", "This cannot be undone.",
              buttons=("Delete", "Cancel"), on_result=answered)


def render():
    with ui.column():
        ui.title("Notes")
        ui.button("Clear", on_click=ask_to_clear)
"""

private const val SITE_PAGES_SCRIPT = """from wm import plugin, ui

NOTES = [
    {"title": "Pancakes", "text": "Two eggs, a cup of flour, a cup of milk. Rest the batter for ten minutes."},
    {"title": "Packing", "text": "Charger, umbrella, book."},
]

state = plugin.state(open_note=None)


def show_note(note):
    state.open_note = note
    plugin.push(note_page, title=note["title"])


def note_page():
    with ui.column():
        ui.label(state.open_note["text"])
        ui.button("Done", on_click=plugin.back)


@plugin.command("Refresh", icon="refresh")
def refresh_now():
    pass


def render():
    ui.list([ui.item(n["title"], on_click=lambda n=n: show_note(n)) for n in NOTES])
"""

/** A plugin with one setting of each kind, for its settings page. */
private fun siteSettingsPlugin(): SitePlugin {
    val read = PluginManifestCodec.read(
        """
        {
          "format": "wmkeyboard-plugin", "id": "com.example.weather", "name": "Weather", "pluginVersion": "1.3.0",
          "author": "Example Studio", "apiVersion": 5, "permissions": ["storage"],
          "settings": [
            {"key": "units", "type": "choice", "label": "Units", "default": "metric", "options": ["metric", "imperial"]},
            {"key": "examples", "type": "switch", "label": "Show examples", "default": "true"},
            {"key": "count", "type": "number", "label": "How many results", "default": "5"},
            {"key": "greeting", "type": "text", "label": "Greeting", "summary": "Said when the panel opens"},
            {"key": "token", "type": "secret", "label": "API token"}
          ]
        }
        """.trimIndent(),
    )
    check(read is PluginManifestResult.Ok) { "$read" }
    return SitePlugin(read.manifest, "from wm import ui\n\n\ndef render():\n    ui.title(\"Weather\")\n")
}

private val sitePluginBoards: List<KbShot> = listOf(
    sitePanel("plugins/example-stopwatch", { siteDocsPlugin("Stopwatch") }) {
        sitePress("Start")
        pause(2_500)
        sitePress("Lap")
    },
    sitePanel("plugins/example-qr-code", { siteDocsPlugin("QR code maker") }, seed = { repo.setFullBleedExtraHeightDp(180) }),
    sitePanel("plugins/example-unit-converter", { siteDocsPlugin("Unit converter") }, seed = { repo.setFullBleedExtraHeightDp(180) }),
    sitePanel("plugins/example-tip-splitter", { siteDocsPlugin("Tip splitter") }, seed = { repo.setFullBleedExtraHeightDp(120) }) {
        siteFill(0, "48")
        siteLeaveBox()
    },
    sitePanel("plugins/example-quick-notes", { siteDocsPlugin("Quick notes") }) {
        siteFill(0, "library books are due friday")
        sitePress("Add")
        siteFill(0, "milk and eggs")
        sitePress("Add")
        siteLeaveBox()
    },
    sitePanel("plugins/example-kaomoji", { siteDocsPlugin("Kaomoji board") }),
    KbShot("plugins/example-title-case", text = "the wind in the willows", seed = {
        siteInstall(siteDocsPlugin("Title Case"))
        repo.setSelectionMacrosEnabled(true)
        repo.setSelectionMacros(setOf(SelectionMacro.COPY))
    }, steps = { select("the wind in the willows"); pause(1_000); settle() }),
    sitePanel("plugins/example-reply-helper", { siteDocsPlugin("Reply helper") }, seed = { store ->
        val api = fakeWeb(siteAnswer("That sounds great, I will bring dessert. See you at seven!"))
        repo.setAiProvider(AiProvider.OPENAI_COMPATIBLE)
        repo.setAiCompatibleUrl(api.base)
        repo.setAiCompatibleModel("gpt-4o-mini")
        store.setGranted("com.example.replyhelper", PluginPermission.Ai, true)
        repo.setFullBleedExtraHeightDp(180)
    }) {
        siteFill(0, "dinner at ours on saturday?")
        tap("Write a reply")
        pause(3_000)
        settle()
        siteLeaveBox()
    },
    sitePanel("plugins/example-exchange-rates", { siteDocsPlugin("Exchange rates") }, seed = { repo.setFullBleedExtraHeightDp(180) }),
    sitePanel("plugins/example-tap-the-dot", { siteDocsPlugin("Tap the dot") }, seed = { repo.setFullBleedExtraHeightDp(200) }) { sitePress("Start") },
    sitePanel("plugins/quickstart-coin", { siteScript("Coin flip", siteBlock(siteSection("quickstart", "The whole plugin"), "main.py")) }) {
        sitePress("Flip")
    },
    sitePanel("plugins/tutorial-first-panel", { siteScript("Dictionary", siteBlock(siteSection("tutorial", "Step 1: Draw a panel"), "main.py")) }),
    sitePanel(
        "plugins/tutorial-remember-text",
        { siteScript("Dictionary", siteBlock(siteSection("tutorial", "Step 2: Remember what the user typed"), "main.py")) },
    ) {
        siteFill(0, "rain")
        sitePress("Look up")
        siteLeaveBox()
    },
    sitePanel("plugins/tutorial-header-button", { siteDocsPlugin("Step 7: Open it from anywhere", page = "tutorial") }),
    sitePanel(
        "plugins/getting-started-cipher",
        { siteScript("Cipher Tool", siteBlock(siteSection("getting-started", "The actual cipher"), "main.py"), api = 4) },
        seed = { repo.setFullBleedExtraHeightDp(180) },
    ) {
        siteFill(0, "meet me at noon")
        sitePress("Encode")
        siteLeaveBox()
    },
    KbShot("plugins/plugins-list", seed = { siteInstall(*siteExamplePlugins.map { siteDocsPlugin(it) }.toTypedArray()) }, steps = {
        panel(PanelMode.PLUGINS)
        pause(1_000)
        settle()
    }),
    KbShot("plugins/plugin-options", seed = { siteInstall(*siteExamplePlugins.map { siteDocsPlugin(it) }.toTypedArray()) }, steps = {
        panel(PanelMode.PLUGINS)
        pause(1_000)
        settle()
        tap("More options for Quick notes")
    }),
    KbShot("plugins/plugin-on-toolbar", seed = {
        siteInstall(siteDocsPlugin("Quick notes"))
        repo.setToolbarTools(toolKeysOf(ToolbarTool.EMOJI, ToolbarTool.CLIPBOARD))
        repo.setPluginToolPlace("com.example.notes", PluginToolPlace.TOOLBAR)
    }, steps = { pause(1_000); settle() }),
    sitePanel("plugins/drawing-card", { siteScript("Weather", SITE_CARD_SCRIPT) }),
    sitePanel("plugins/drawing-list", { siteScript("Notes", SITE_LIST_SCRIPT) }),
    sitePanel("plugins/drawing-numbers", { siteScript("Health", SITE_NUMBERS_SCRIPT) }, seed = { repo.setFullBleedExtraHeightDp(100) }),
    sitePanel("plugins/drawing-colours", { siteScript("Roles", SITE_COLOURS_SCRIPT) }),
    sitePanel("plugins/drawing-dialog", { siteScript("Notes", SITE_DIALOG_SCRIPT) }) { sitePress("Clear") },
    sitePanel("plugins/pages-pushed-page", { siteScript("Recipes", SITE_PAGES_SCRIPT) }) { sitePress("Pancakes") },
    sitePanel("plugins/pages-header-button", { siteScript("Recipes", SITE_PAGES_SCRIPT) }),
    KbShot("plugins/wm-package-widgets", seed = {
        val script = context.assets.open("plugin-templates/ui-kitchen-sink.py").bufferedReader().use { it.readText() }
        siteInstall(siteScript("UI Kitchen Sink", script))
    }, steps = {
        panel(PanelMode.PLUGINS)
        pause(1_000)
        service.onPluginOpen("com.example.uikitchensink")
        pause(2_000)
        settle()
    }),
    KbShot("plugins/selection-action-result", text = "the wind in the willows", seed = {
        siteInstall(siteDocsPlugin("Title Case"))
        repo.setSelectionMacrosEnabled(true)
        repo.setSelectionMacros(setOf(SelectionMacro.COPY))
    }, steps = {
        select("the wind in the willows")
        pause(1_000)
        settle()
        tap("Title Case")
        pause(2_500)
        settle()
    }),
)

/** An OpenAI-shaped [answer], streamed when the request asks for a stream. */
private fun siteAnswer(answer: String) = FakeApi.Route("/chat/completions", type = "text/event-stream") { req ->
    if (req.body.contains("\"stream\":true") || req.body.contains("\"stream\": true")) {
        answer.split(Regex("(?<= )")).map { piece ->
            "data: {\"choices\":[{\"delta\":{\"content\":\"$piece\"}}]}\n\n".toByteArray()
        } + "data: [DONE]\n\n".toByteArray()
    } else {
        listOf("{\"choices\":[{\"message\":{\"role\":\"assistant\",\"content\":\"$answer\"}}]}".toByteArray())
    }
}

/** The page of one installed plugin at the group titled by [setting]. */
private fun sitePluginPage(id: String, plugin: () -> SitePlugin, pluginId: String, setting: String? = null, steps: Steps.() -> Unit = {}) =
    siteGroup(id, "plugin/$pluginId", setting, seed = { siteInstall(plugin()) }, steps = steps)

/** Leaves [drafts] as the only plugins being written, by template, and returns the id of the first. */
private fun Seed.siteDrafts(vararg drafts: Pair<PluginTemplate, String>): String {
    val store = siteInstall()
    PluginWorkspace.attach(context)
    val workspace = PluginWorkspace.get(context)
    workspace.drafts().forEach { workspace.delete(it.draftId) }
    val made = drafts.map { (template, name) ->
        requireNotNull(newDraftFromTemplate(context, workspace, store, template, name)) { "$template" }
    }
    return made.first().draftId
}

/** The plugin editor open on a draft made from [template], then [steps]. Its cursor blinks, so the clock is stopped. */
private fun siteIde(id: String, template: PluginTemplate, name: String, steps: Steps.() -> Unit = {}) =
    Shot(id, "", freezeClock = true, launch = {
        repo.setSettingsDepth(SettingsDepth.EVERYTHING)
        link("wmkeyboard://settings/plugin_ide/${siteDrafts(template to name)}")
    }, steps = {
        siteWait(1_500)
        steps()
    })

private val sitePluginShots: List<Shot> = listOf(
    siteGroup("plugins/manage-plugins", "plugins", "plugins_installed_title", seed = {
        siteInstall(*siteExamplePlugins.map { siteDocsPlugin(it) }.toTypedArray())
    }),
    siteGroup("plugins/risky-permissions-confirm", "plugins", seed = {
        siteInstall(siteDocsPlugin("Exchange rates")).setAllowRisky(false)
    }) { siteSwitch("Allow risky permissions") },
    siteGroup("plugins/developer-mode", "plugins", "plugin_dev_group_title", seed = { siteInstall(siteDocsPlugin("Quick notes")) }),
    sitePluginPage("plugins/plugin-permissions", { siteDocsPlugin("Exchange rates") }, "com.example.exchange", "plugins_permissions_title"),
    sitePluginPage("plugins/plugin-network-warning", { siteDocsPlugin("Exchange rates") }, "com.example.exchange") {
        siteSwitch("Connect to the internet, to the websites it lists")
    },
    sitePluginPage("plugins/plugin-show-as-tool", { siteDocsPlugin("Quick notes") }, "com.example.notes", "plugins_tile_title"),
    sitePluginPage("plugins/plugin-settings-page", { siteSettingsPlugin() }, "com.example.weather", "plugins_settings_title"),
    sitePluginPage("plugins/plugin-selection-actions", { siteDocsPlugin("Title Case") }, "com.example.titlecase", "plugins_actions_title"),
    sitePluginPage(
        "plugins/plugin-file-types", { siteDocsPlugin("Declaring a preview", page = "guides/file-previews") },
        "com.example.tables", "plugins_file_types_title",
    ),
    sitePluginPage(
        "plugins/plugin-providers", { siteDocsPlugin("Declaring a provider", page = "guides/providers") },
        "com.example.wikisearch", "plugins_providers_title",
    ),
    siteGroup("plugins/provider-in-search-list", "tool/WEB_SEARCH", seed = {
        siteInstall(siteDocsPlugin("Declaring a provider", page = "guides/providers"))
        val row = PluginProviderRef.keyOf("com.example.wikisearch", "${PluginProviderSpec.TOOL_SEARCH}/wiki")
        repo.saveProviders(ProviderEdits.addEntry(repo.settings.first(), ProviderTool.SEARCH, PluginProviders.entry(row)))
    }) { scrollTo("Wikipedia titles", substring = true) },
    siteGroup("plugins/editor-start", "plugin_ide", seed = {
        siteDrafts(PluginTemplate.TODO to "Shopping list", PluginTemplate.TEXT_TOOLS to "Word counter")
    }),
    siteIde("plugins/editor-code", PluginTemplate.TEXT_TOOLS, "Word counter"),
    siteIde("plugins/editor-preview", PluginTemplate.TODO, "Shopping list") { tapIcon("Run the plugin"); siteWait(3_000) },
    siteIde("plugins/editor-outline", PluginTemplate.TEXT_TOOLS, "Word counter") { tap("Outline"); siteWait(1_000) },
    siteIde("plugins/editor-try", PluginTemplate.TEXT_ACTIONS, "Quote maker") { tap("Try"); siteWait(1_500) },
    siteIde("plugins/editor-details", PluginTemplate.TODO, "Shopping list") {
        tapIcon("More actions")
        siteWait(500)
        tap("Name and permissions")
        siteWait(1_000)
        // The permissions are under the fields.
        rule.bringIntoView(rule.onAllNodesWithText("Type, replace and delete text in the field you are typing in").onFirst())
        siteWait(500)
    },
)

// ---------------------------------------------------------------- the other keyboard pictures

/**
 * Puts the privacy shade over the app. It is a view in the keyboard's own
 * window, which a picture does not have: here it goes into the app's window,
 * over the chat, with the edge of the board where the keyboard starts.
 */
private fun KbSteps.siteShade() {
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
    settle()
    val board = IntArray(2).also { decor.getChildAt(decor.childCount - 1).getLocationInWindow(it) }[1]
    type.getDeclaredMethod("update", PrivacyShadeSettings::class.java, Boolean::class.javaPrimitiveType)
        .apply { isAccessible = true }
        .invoke(shade, service.uiState.value.settings.privacyShade, true)
    type.getDeclaredMethod("setBoardTop", Int::class.javaPrimitiveType).apply { isAccessible = true }.invoke(shade, board)
    view.invalidate()
    settle()
}

/** Made-up apps that take shared text, for the share sheet to list. */
private fun Seed.siteShareApps(vararg names: String) {
    val pm = shadowOf(context.packageManager)
    val colours = longArrayOf(0xFF4C8DF6, 0xFF10B981, 0xFFF59E0B, 0xFFEF4444, 0xFF8B5CF6, 0xFF06B6D4)
    names.forEachIndexed { i, label ->
        val pkg = "com.example.share" + label.lowercase()
        val app = ApplicationInfo().apply { packageName = pkg; name = label; nonLocalizedLabel = label }
        val activity = ActivityInfo().apply {
            packageName = pkg; name = "$pkg.Main"; applicationInfo = app; nonLocalizedLabel = label; exported = true
        }
        pm.installPackage(PackageInfo().apply { packageName = pkg; applicationInfo = app })
        val component = ComponentName(pkg, "$pkg.Main")
        // Installed on its own: an activity that came with the package takes no filter.
        pm.addOrUpdateActivity(activity)
        pm.addIntentFilterForActivity(
            component,
            IntentFilter(Intent.ACTION_SEND).apply {
                addCategory(Intent.CATEGORY_DEFAULT)
                addDataType("text/plain")
            },
        )
        val icon = ShapeDrawable(OvalShape()).apply {
            paint.color = colours[i % colours.size].toInt()
            intrinsicWidth = 144
            intrinsicHeight = 144
        }
        pm.setApplicationIcon(pkg, icon)
        runCatching { pm.addActivityIcon(component, icon) }
    }
}

private val siteOtherBoards: List<KbShot> = listOf(
    KbShot("reference/settings/share-sheet-panel", text = "Lunch at the corner cafe on Saturday?", seed = {
        siteShareApps("Messages", "Mail", "Notes", "Groups", "Reader", "Tasks")
        repo.setShareSheetEnabled(true)
        repo.setSelectionMacrosEnabled(true)
        repo.setSelectionMacros(setOf(SelectionMacro.SHARE, SelectionMacro.COPY))
    }, steps = {
        select("Lunch at the corner cafe")
        pause(800)
        settle()
        tap("Share")
        pause(1_500)
        settle()
    }),
    KbShot("privacy/privacy-shade-up", mode = "chat", seed = { repo.setPrivacyShadeOn(true) }, steps = { siteShade() }),
    KbShot("privacy/data-saver-gif-ask", mode = "chat", seed = {
        fakeWeb()
        repo.setKlipyApiKey("docs")
        repo.setGiphyApiKey("docs")
        repo.setDataSaverManual(true)
        repo.setDataSaverMediaSearch(MeteredPolicy.ASK)
    }, steps = { panel(PanelMode.GIF); pause(2_000); settle() }),
    KbShot("reference/settings/selection-actions-bar", text = "Lunch at the corner cafe", seed = { repo.setSelectionMacrosEnabled(true) }, steps = {
        select("corner cafe")
        pause(800)
        settle()
    }),
    KbShot("reference/settings/selection-actions-bar-zones", text = "Call at 6:30 PM", seed = {
        repo.setSelectionMacrosEnabled(true)
        repo.setSelectionMacros(setOf(SelectionMacro.TIME_ZONES, SelectionMacro.COPY))
        repo.setSelectionMacroTimeZones(listOf("Asia/Tokyo", "America/New_York", "UTC"))
    }, steps = {
        select("6:30 PM")
        pause(800)
        settle()
        tap("Zones")
    }),
    KbShot("start/tour-panel-replaces-keys", steps = {
        copy("Pick up milk and eggs on the way home")
        copy("https://example.com/recipes/pancakes")
        panel(PanelMode.CLIPBOARD)
    }),
    KbShot("reference/settings/appearance-second-toolbar-live", seed = {
        repo.setToolbarTools(toolKeysOf(ToolbarTool.EMOJI, ToolbarTool.CLIPBOARD, ToolbarTool.NOTES))
        repo.setSecondToolbar(true)
        repo.setSecondToolbarTools(toolKeysOf(ToolbarTool.CALCULATOR, ToolbarTool.TRANSLATE, ToolbarTool.TODO))
    }),
    KbShot("reference/gestures-long-press", steps = { hold("o") }),
)

/**
 * The setup wizard from its first page on, with the answers that bring out
 * every page: the languages page is for more than one language, the look and
 * the tools for "Show me everything".
 */
private fun siteWizard(id: String, page: String) = Shot(
    id, "", onboarding = true,
    seed = {
        keyboardReady()
        repo.setPersonaDepth(PersonaDepth.POWER)
        repo.setPersonaLanguages(PersonaLanguages.MANY)
    },
    launch = { link("wmkeyboard://settings") },
    steps = { tapUntil("Next", page) },
)

private val siteStartShots: List<Shot> = listOf(
    siteWizard("start/wizard-languages", "Your languages"),
    siteWizard("start/wizard-look", "Look and feel"),
    siteWizard("start/wizard-tools", "Your tools"),
)

/** Docs screenshots for every other page: on the keyboard. */
internal val KB_PAGE_REST: List<KbShot> = siteThemeBoards + siteThemeLooks + sitePluginBoards + siteOtherBoards

/** Docs screenshots for every other page: in the settings app. */
internal val PAGE_REST: List<Shot> =
    siteAboutShots + siteDataShots + siteLayoutShots + siteTypingShots + siteThemeShots + siteEditorShots +
        siteStatsShots + sitePluginShots + siteStartShots
