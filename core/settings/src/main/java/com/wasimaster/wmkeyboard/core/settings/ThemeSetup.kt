package com.wasimaster.wmkeyboard.core.settings

import com.wasimaster.wmkeyboard.core.fonts.FontFile
import com.wasimaster.wmkeyboard.core.fonts.FontImportResult
import com.wasimaster.wmkeyboard.core.fonts.FontStore
import com.wasimaster.wmkeyboard.core.theme.ASSET_KEY_ICON_PREFIX
import com.wasimaster.wmkeyboard.core.theme.KeyShapeKind
import com.wasimaster.wmkeyboard.core.theme.ThemeSpec
import com.wasimaster.wmkeyboard.core.theme.selfAndVariants
import com.wasimaster.wmkeyboard.core.theme.withBareKeys
import com.wasimaster.wmkeyboard.core.theme.withRuleSheet
import java.io.InputStream
import kotlin.io.encoding.Base64

/** The font setting's "no font picked", `KeyboardFonts.DEFAULT_ID` where this module can see it. */
private const val NO_FONT = "default"

/**
 * What the user's own settings draw on top of a theme, as a theme file can
 * carry it: the second half of "share my whole setup". A theme leaves a field
 * empty to follow the settings, so on another phone it follows somebody
 * else's, and the keyboard it was shared from is not the one that arrives.
 *
 * [icons] and [fonts] are read by the caller, since an icon pack and a font
 * library need a context.
 */
class ThemeSetup(
    private val settings: KeyboardSettings,
    /** Icon slot to the bytes of the picture or SVG drawn there, for every icon the user changed. */
    val icons: Map<String, ByteArray> = emptyMap(),
    /** The fonts the keyboard draws in, by the font id in the settings or the theme. */
    val fonts: Map<String, Font> = emptyMap(),
    /** The name the key sound in the settings is installed under, for one that is a file of its own. */
    private val soundName: String? = null,
) {
    /** One font: the [name] another phone finds it by, and its file when it may go along. */
    class Font(val name: String, val bytes: (() -> ByteArray?)?)

    /** [theme] and its looks with every field they leave to the settings filled from them. */
    fun filled(theme: ThemeSpec): ThemeSpec = fill(theme).let { base ->
        base.copy(variants = base.variants.map(::fill))
    }

    /** Whether the file would hold anything the theme alone does not. */
    fun addsTo(theme: ThemeSpec): Boolean = icons.isNotEmpty() || fonts.isNotEmpty() || filled(theme) != theme

    /** Whether Key borders being off takes the keys' backgrounds out of the file, in any look of [theme]. */
    fun dropsKeyFaces(theme: ThemeSpec): Boolean = theme.selfAndVariants().any { it.withBordersOf(settings) !== it }

    /**
     * [packed], a theme out of `withEmbeddedImages`, with the icons and font
     * files in it too. Icons go into every look, as a theme's own do; a font
     * once, into the first, since it is installed beside the theme.
     */
    fun embedInto(packed: ThemeSpec): ThemeSpec {
        val drawn = icons.entries.associate { (slot, bytes) -> ASSET_KEY_ICON_PREFIX + slot to Base64.encode(bytes) }
        val files = buildMap {
            for (font in fonts.values) {
                font.bytes?.invoke()?.let { put(ThemeFonts.ASSET_PREFIX + font.name, Base64.encode(it)) }
            }
        }
        return packed.copy(
            assets = packed.assets + drawn + files,
            variants = packed.variants.map { it.copy(assets = it.assets + drawn) },
        )
    }

    private fun fill(theme: ThemeSpec): ThemeSpec =
        theme.withShapesOf(settings).withSizesOf(settings).withBordersOf(settings).withFonts().withSound()

    /** The user's font picks beat a theme's on the board, so they do here. */
    private fun ThemeSpec.withFonts(): ThemeSpec {
        val picked = settings.keyFontId.takeIf { it != NO_FONT }
        val drawn = picked ?: fontId
        val scripts = scriptFontIds + settings.scriptFontIds.filterValues { it != NO_FONT }
        return copy(
            fontId = drawn?.let(::portable),
            fontAxes = settings.axesFor(drawn ?: NO_FONT) ?: fontAxes.takeIf { picked == null || picked == fontId },
            scriptFontIds = scripts.mapValues { (_, id) -> portable(id) },
            scriptFontAxes = scripts.mapNotNull { (script, id) ->
                val axes = settings.axesFor(id) ?: scriptFontAxes[script].takeIf { scriptFontIds[script] == id }
                axes?.let { script to it }
            }.toMap(),
        )
    }

    /** A font id as another phone can follow it: by name, since ids are handed out per phone. */
    private fun portable(id: String): String = fonts[id]?.let { FontStore.fontIdFor(it.name) } ?: id

    private fun ThemeSpec.withSound(): ThemeSpec {
        if (keySound() != null || !settings.sound.enabled) return this
        val style = settings.sound.style
        if (style == KeySoundSettings().style) return this
        if (style == KeySoundStyle.CUSTOM || style == KeySoundStyle.PACK) {
            return if (soundName == null) this else copy(soundStyle = style.name, soundCustomId = soundName)
        }
        return copy(soundStyle = style.name)
    }
}

/** The outlines and corners the theme leaves to the settings, where the user has moved them. */
private fun ThemeSpec.withShapesOf(settings: KeyboardSettings): ThemeSpec {
    val stock = KeyboardSettings()
    val popup = settings.popup
    return copy(
        keyCornerRadiusDp = keyCornerRadiusDp ?: settings.keyCornerRadiusDp.takeIf { it != stock.keyCornerRadiusDp },
        popupShape = popupShape ?: popup.shape.name.takeIf { popup.shape != stock.popup.shape },
        popupCornerRadiusDp = popupCornerRadiusDp
            ?: popup.cornerRadiusDp.takeIf { it != stock.popup.cornerRadiusDp },
        popupPlacement = popupPlacement
            ?: (if (popup.onKey) "key" else "float").takeIf { popup.onKey != stock.popup.onKey },
        toolShape = toolShape ?: settings.toolShape.name.takeIf { settings.toolShape != stock.toolShape },
        toolCircleRadiusDp = toolCircleRadiusDp
            ?: settings.toolCircleRadiusDp.takeIf { it != stock.toolCircleRadiusDp },
    )
}

/**
 * The keys as the board draws them while Key borders is off. The theme's own
 * rule sheet is written into it first: it can give the keys a shape and colours
 * of its own, and laid over the bare theme later it would bring them back.
 */
private fun ThemeSpec.withBordersOf(settings: KeyboardSettings): ThemeSpec {
    if (!settings.accessibility.bareKeys) return this
    val drawn = withRuleSheet()
    return if (drawn.keyShape == KeyShapeKind.NONE) this else drawn.withBareKeys().copy(ruleSheet = null)
}

/**
 * The type and spacing. The keyboard's own height and its side margins stay
 * out: they are set for one hand and one screen, and a shared look that
 * resized somebody's keyboard would not be a look any more.
 */
private fun ThemeSpec.withSizesOf(settings: KeyboardSettings): ThemeSpec {
    val stock = KeyboardSettings()
    return copy(
        toolWidthDp = toolWidthDp
            ?: settings.toolbarBehavior.toolWidthDp.takeIf { it != stock.toolbarBehavior.toolWidthDp },
        keyGapScale = keyGapScale ?: settings.keyGapScale.takeIf { it != stock.keyGapScale },
        fontScale = fontScale ?: settings.fontScale.takeIf { it != stock.fontScale },
        hintFontScale = hintFontScale
            ?: settings.layoutBehavior.hintFontScale.takeIf { it != stock.layoutBehavior.hintFontScale },
        boldKeyLabels = boldKeyLabels
            ?: settings.accessibility.boldLabels.takeIf { it != stock.accessibility.boldLabels },
        gestureTrailWidthDp = gestureTrailWidthDp
            ?: settings.gesture.trailWidthDp.takeIf { it != stock.gesture.trailWidthDp },
        gestureTrailOpacity = gestureTrailOpacity
            ?: settings.gesture.trailOpacity.takeIf { it != stock.gesture.trailOpacity },
    )
}

/**
 * Fonts inside a theme file ([ThemeSetup.embedInto]): the bytes ride in
 * [ThemeSpec.assets] under [ASSET_PREFIX] and the font's name, and the theme
 * names the same font as `installed:<name>`. A version that does not know the
 * prefix drops the bytes and draws the theme in its own font, as for any font
 * it does not have.
 */
object ThemeFonts {

    const val ASSET_PREFIX = "font:"

    /**
     * [spec] with the fonts it carries installed and taken out of it, ready
     * for `withExtractedImages`. A font this phone already has, byte for byte,
     * is used as it is; one that does not load is left out, and the theme
     * falls back as for any missing font. Blocking.
     */
    fun install(spec: ThemeSpec, store: FontStore): ThemeSpec = install(spec) { name, bytes ->
        val result = runCatching {
            bytes.use { FontFile.import(input = it, store = store, name = name, reuseSame = true) }
        }.getOrNull()
        (result as? FontImportResult.Imported)?.font?.id?.let(FontStore::fontIdFor)
    }

    /** [install] with the store as [add]: a font's name and file in, its id on this phone out. */
    fun install(spec: ThemeSpec, add: (String, InputStream) -> String?): ThemeSpec {
        val looks = listOf(spec) + spec.variants
        if (looks.none { look -> look.assets.keys.any { it.startsWith(ASSET_PREFIX) } }) return spec
        val ids = HashMap<String, String>()
        for (look in looks) {
            for ((slot, data) in look.assets) {
                val name = slot.takeIf { it.startsWith(ASSET_PREFIX) }?.removePrefix(ASSET_PREFIX) ?: continue
                if (FontStore.fontIdFor(name) in ids) continue
                val bytes = runCatching { Base64.Mime.decode(data) }.getOrNull() ?: continue
                add(name, bytes.inputStream())?.let { ids[FontStore.fontIdFor(name)] = it }
            }
        }
        fun ThemeSpec.settled(): ThemeSpec = copy(
            fontId = fontId?.let { ids[it] ?: it },
            scriptFontIds = scriptFontIds.mapValues { (_, id) -> ids[id] ?: id },
            assets = assets.filterKeys { !it.startsWith(ASSET_PREFIX) },
        )
        return spec.settled().copy(variants = spec.variants.map { it.settled() })
    }
}
