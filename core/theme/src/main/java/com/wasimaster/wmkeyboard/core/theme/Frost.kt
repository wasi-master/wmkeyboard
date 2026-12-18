package com.wasimaster.wmkeyboard.core.theme

import kotlinx.serialization.Serializable

/**
 * A theme's frosted glass: translucent surfaces that show what is behind them
 * blurred, dressed with a rim of light and a little grain so they read as
 * glass rather than as a see-through colour.
 *
 * Two independent mechanisms share the one vocabulary:
 *
 * - [windowBlur] asks the system to blur the app behind the keyboard's window
 *   (Android 12 and later, and only where the phone has not switched window
 *   blur off). The board's own colour is then the tint over that blur. Where
 *   the blur cannot run the board is drawn at least [fallbackOpacity] opaque
 *   instead, so the keys never sit on an unblurred app.
 * - Every surface named in [surfaces] draws, under its own colour, the slice
 *   of the theme's *background image* that lies beneath it — baked once into
 *   a blurred, re-saturated copy by [backdropBlur], [saturation] and
 *   [brightness]. The board stays sharp, so a key reads as frosted glass over
 *   the photo. A board with no image has nothing to sample, and the surface
 *   is its translucent colour alone.
 *
 * [rim] and [grain] apply to every glass surface whichever mechanism is at
 * work: the rim is a hairline that is light where the light would catch the
 * top-left edge and dark along the bottom-right, the grain a faint tiled
 * noise. Both are what separates glass from a plain transparent fill.
 *
 * A nested, nullable class rather than a dozen fields on [ThemeSpec]: a build
 * from before this existed drops the one unknown key and imports the theme
 * as a plain translucent one, which is the right degradation. [surfaces]
 * travels as names so a surface added later costs itself, not the theme.
 */
@Serializable
data class FrostSpec(
    val enabled: Boolean = true,
    /** Blur the app behind the keyboard window. Android 12+; see the class note. */
    val windowBlur: Boolean = false,
    /** Radius of that blur, in dp; see [WINDOW_BLUR_RADIUS_RANGE]. */
    val windowBlurRadiusDp: Int = 24,
    /**
     * The least opaque the board may be while [windowBlur] is wanted but
     * cannot run. Applied to the board colour and every stop of the board
     * gradient on the way to the screen, never written back.
     */
    val fallbackOpacity: Float = 0.92f,
    /** The surfaces that are glass, as [FrostSurface] names. */
    val surfaces: List<String> = FrostSurface.DEFAULT_NAMES,
    /** Blur baked into the backdrop the glass samples, on the image slider's 0..25 scale. */
    val backdropBlur: Float = 14f,
    /** Saturation of that backdrop, 1 leaving the photo's colours alone. */
    val saturation: Float = 1.25f,
    /** Lifts or darkens the backdrop, as a fraction of white. */
    val brightness: Float = 0f,
    /** Strength of the rim of light around each surface, 0 for none. */
    val rim: Float = 0.5f,
    /**
     * Colour of the rim's lit edge, alpha honoured; null picks white for a
     * dark theme and a brighter white for a light one. The shadowed edge is
     * always a translucent black.
     */
    val rimColor: Long? = null,
    /** Opacity of the grain over each surface, 0 for a clean pane. */
    val grain: Float = 0.06f,
    /**
     * What the glass stands on when the app behind is not being blurred, as
     * a [FrostBackdropSource] name: `AUTO` (the theme's image, else the
     * wallpaper), `IMAGE`, `WALLPAPER` or `NONE`. A string for the usual
     * forward-compat reason; read through [backdropSource].
     */
    val backdrop: String = "AUTO",
    /** Which part of the wallpaper, as a [WallpaperBand] name; read through [band]. */
    val wallpaperBand: String = "BOTTOM",
    /**
     * The look of the glass, as a [FrostStyle] name: `FROSTED`, a pane of
     * milky glass, or `LIQUID`, a thick lens that bends the backdrop at its
     * edge, splits its colours there and catches the light along it. A
     * string for the usual forward-compat reason; read through [glassStyle].
     */
    val style: String = "FROSTED",
    /** How strongly a liquid pane bends the backdrop at its edge; see [FROST_REFRACTION_RANGE]. */
    val refraction: Float = 0.6f,
    /** How far a liquid pane splits the backdrop's colours at that edge; see [FROST_DISPERSION_RANGE]. */
    val dispersion: Float = 0.25f,
    /**
     * Whether the board shows its background image frosted too — through the
     * same bake the panes sample — rather than sharp between them. On by
     * default: with the board sharp and the panes blurred, every pane and the
     * toolbar read as a different tint from the board, and the backdrop
     * sliders seemed to do nothing to the picture. The image's own blur
     * slider still applies when this is off.
     */
    val blurBoard: Boolean = true,
    /**
     * Whether a theme that follows the wallpaper by role draws its board in
     * the wallpaper's accent (FrostKeys' saturated tint) or keeps the board's
     * own lightness and takes only the wallpaper's hue (a quieter, near
     * neutral tint). Only matters to a theme with wallpaper roles, Frost among
     * them; see `followingWallpaper`.
     */
    val accentBoard: Boolean = true,
    /**
     * The picture shows only through the glass surfaces: the board hides its
     * image and paints its own colour between the keys, and each pane shows
     * its slice of the picture without the board's colour laid over it. One
     * photo cut up across the keys, the look people used to make by slicing
     * an image into per-key textures by hand. Set by [withPictureOnKeys].
     */
    val cutout: Boolean = false,
    /**
     * What [withPictureOnKeys] changed when it turned [cutout] on, the colours
     * and the theme's own glass, so turning it off puts them back
     * (#1394, #1395). Null on a theme that never had the picture on its keys,
     * or one from a build before this was kept.
     */
    val beforeCutout: CutoutColors? = null,
    /**
     * What picking a background image changed, so removing it puts it back
     * (#1631). Nothing to do with glass: it is here because [ThemeSpec] has no
     * room for another field of its own. A theme with no glass carries a
     * switched-off [FrostSpec] for as long as it has the image.
     */
    val beforeImage: BeforeImage? = null,
    /**
     * The shape of the long-press popup's highlight, as a [PopupHighlight]
     * name; null is the round fill every theme had before. Nothing to do with
     * glass either, and here for the same reason as [beforeImage]. Read and
     * written through [popupHighlightShape] and [withPopupHighlight].
     */
    val popupHighlight: String? = null,
    /**
     * Which keys show the picture while it is on the keys (#1675). Null is
     * every key, as before this existed. Otherwise only the keys it names do:
     * a key by its single-key style name (`q`, `SHIFT`, `SPACE`), a whole
     * class by [PICTURE_KEYS_CLASS] and its [FrostSurface] name (`*KEYS` for
     * the letter keys), and a key taken out of a named class by
     * [PICTURE_KEYS_EXCEPT] and its name (`-q`). See [pictureKeyShows]. The
     * rest look as the theme drew them before the picture went on its keys.
     * Kept while the picture is off the keys, for when it goes back on.
     */
    val pictureKeys: List<String>? = null,
    /**
     * A picture of the keys' own while the picture is on the keys (#1675),
     * its local path; null cuts the background image across them, as before.
     * With one, the board keeps the background image and the keys show this.
     * Its bytes travel in `ThemeSpec.assets` under [ASSET_KEY_PICTURE]. Here
     * rather than on [ThemeSpec], which has no room for another field. Kept
     * while the picture is off the keys, like [pictureKeys].
     */
    val keyPicture: String? = null,
    /**
     * How a key looks while it is held: its shape and the highlight round it
     * (#1855). Null is the press every theme had before, a change of colour
     * only. Nothing to do with glass, and here for the same reason as
     * [beforeImage]. Read and written through [pressedKeyLook] and
     * [withPressedKey].
     */
    val pressedKey: PressedKeySpec? = null,
    /**
     * Whether the board softens while a glass popup or menu is open over it
     * (#1855), so the popup reads as a pane over blurred keys. Off leaves the
     * keys sharp, and the popup is drawn at least [fallbackOpacity] opaque to
     * stay readable over them.
     */
    val blurBehindPopups: Boolean = true,
) {
    val glassStyle: FrostStyle
        get() = FrostStyle.entries.firstOrNull { it.name.equals(style, ignoreCase = true) } ?: FrostStyle.FROSTED

    val backdropSource: FrostBackdropSource
        get() = FrostBackdropSource.entries.firstOrNull { it.name.equals(backdrop, ignoreCase = true) }
            ?: FrostBackdropSource.AUTO

    val band: WallpaperBand
        get() = wallpaperBandOrDefault(wallpaperBand)

    /** The surfaces that are glass; a name this build does not know is dropped. */
    val surfaceSet: Set<FrostSurface>
        get() = surfaces.mapNotNullTo(HashSet()) { name ->
            FrostSurface.entries.firstOrNull { it.name.equals(name, ignoreCase = true) }
        }

    fun has(surface: FrostSurface): Boolean = enabled && surface in surfaceSet
}

/**
 * The parts of the keyboard that can be glass. Each is one toggle in the
 * editor; the four key classes are split the way the key textures and
 * colours already are.
 */
enum class FrostSurface {
    KEYS,
    MODIFIER_KEYS,
    ENTER_KEY,
    SPACE_BAR,
    /** The suggestion strip and every bar row stacked with it, the tools' row included. */
    BARS,
    /** The background behind each toolbar tool. */
    TOOLS,
    CHIPS,
    /** Panel cards and search bars. */
    CARDS,
    /** The long-press alternates and the key-preview bubble. */
    POPUPS,
    /** The list menus: the language picker, the clipboard and emoji menus. */
    MENUS,
    ;

    companion object {
        /** Everything but the enter key, whose solid accent is what makes it findable. */
        val DEFAULT: List<FrostSurface> = entries.filter { it != ENTER_KEY }
        val DEFAULT_NAMES: List<String> = DEFAULT.map { it.name }
        val ALL_NAMES: List<String> = entries.map { it.name }
    }
}

/**
 * What a glass surface shows blurred behind it when the app itself is not
 * blurred through the window. Never serialized — travels as a string.
 *
 * `AUTO` is the theme's background image where it has one, and otherwise the
 * wallpaper (see `WallpaperBackdrop`), but only while the window is not
 * already blurring the app: a backdrop painted over a live blur would hide it.
 * `WALLPAPER` paints the wallpaper regardless, a steady backdrop that never
 * changes with the app. `IMAGE` is the theme's image or nothing. `NONE` is
 * tint, rim and grain alone.
 */
enum class FrostBackdropSource { AUTO, IMAGE, WALLPAPER, NONE }

/**
 * How a glass surface draws what it samples. `FROSTED` is the blurred slice
 * under a tint. `LIQUID` is the look Apple calls liquid glass: the slice
 * refracted — pulled inward near the edge as a thick lens magnifies — with
 * its colours split a little where it bends and a band of light where the
 * edge faces the light. Liquid needs a per-pixel shader, which Android has
 * from 13 (`RuntimeShader`); below that, and over the live window blur
 * (whose pixels the keyboard cannot read), a liquid pane draws frosted.
 * Never serialized — travels as a string.
 */
enum class FrostStyle { FROSTED, LIQUID }

/** Bounds the editor's sliders and the renderer hold the glass fields to. */
val WINDOW_BLUR_RADIUS_RANGE = 4..64
val FROST_FALLBACK_OPACITY_RANGE = 0.25f..1f
val FROST_BACKDROP_BLUR_RANGE = 0f..25f
val FROST_SATURATION_RANGE = 0.5f..2f
val FROST_BRIGHTNESS_RANGE = -0.3f..0.3f
val FROST_RIM_RANGE = 0f..1f
val FROST_GRAIN_RANGE = 0f..0.25f
val FROST_REFRACTION_RANGE = 0f..1f
val FROST_DISPERSION_RANGE = 0f..1f

/**
 * Ready-made glass looks. Each is a [FrostSpec] plus the opacities it dresses
 * the theme's fills to, so one tap turns an opaque theme into a glass one. The
 * values are ordinary theme fields afterwards: nothing remembers which preset
 * was picked, and every slider still moves.
 */
enum class FrostPreset(
    val spec: FrostSpec,
    /** Alpha, 0..255, the key, modifier, chip, tool and popup fills are brought down to. */
    val keyAlpha: Int,
    val modifierAlpha: Int,
    val chipAlpha: Int,
    val toolAlpha: Int,
    val popupAlpha: Int,
    /** The sheen laid over the letter keys where the theme has none. */
    val sheen: GradientSpec,
) {
    /** Milky glass: a soft blur, colours lifted a little, a quiet rim. */
    FROSTED(
        spec = FrostSpec(backdropBlur = 14f, saturation = 1.25f, brightness = 0f, rim = 0.5f, grain = 0.06f),
        keyAlpha = 0x40, modifierAlpha = 0x2B, chipAlpha = 0x40, toolAlpha = 0x40, popupAlpha = 0xB3,
        sheen = GradientSpec(listOf(0x2EFFFFFF, 0x00FFFFFF), GradientType.LINEAR, 90f),
    ),

    /** Nearly transparent panes with a bright rim, the way polished glass catches light. */
    CLEAR(
        spec = FrostSpec(backdropBlur = 6f, saturation = 1.1f, brightness = 0.05f, rim = 0.85f, grain = 0.02f),
        keyAlpha = 0x26, modifierAlpha = 0x1A, chipAlpha = 0x26, toolAlpha = 0x26, popupAlpha = 0x99,
        sheen = GradientSpec(listOf(0x40FFFFFF, 0x00FFFFFF), GradientType.LINEAR, 90f),
    ),

    /** Heavy blur and muted colour, the look of a wall of frosted acrylic. */
    MICA(
        spec = FrostSpec(backdropBlur = 25f, saturation = 0.8f, brightness = -0.05f, rim = 0.25f, grain = 0.1f),
        keyAlpha = 0x66, modifierAlpha = 0x4D, chipAlpha = 0x66, toolAlpha = 0x66, popupAlpha = 0xCC,
        sheen = GradientSpec(listOf(0x1AFFFFFF, 0x00FFFFFF), GradientType.LINEAR, 90f),
    ),

    /** Tinted dark: the backdrop dimmed, a low rim, a touch more grain. */
    SMOKED(
        spec = FrostSpec(backdropBlur = 18f, saturation = 1f, brightness = -0.2f, rim = 0.3f, grain = 0.08f),
        keyAlpha = 0x59, modifierAlpha = 0x40, chipAlpha = 0x59, toolAlpha = 0x59, popupAlpha = 0xCC,
        sheen = GradientSpec(listOf(0x14FFFFFF, 0x26000000), GradientType.LINEAR, 90f),
    ),

    /**
     * Thick, clear lenses: barely blurred, the backdrop bent and colour-split
     * at the edge, a bright rim, no grain. Android 13 and later draw the lens;
     * older phones draw this as very clear frosted glass.
     */
    LIQUID(
        spec = FrostSpec(
            style = "LIQUID", backdropBlur = 5f, saturation = 1.15f, brightness = 0.03f,
            rim = 0.9f, grain = 0f, refraction = 0.7f, dispersion = 0.3f,
        ),
        keyAlpha = 0x2E, modifierAlpha = 0x1F, chipAlpha = 0x2E, toolAlpha = 0x2E, popupAlpha = 0x99,
        sheen = GradientSpec(listOf(0x33FFFFFF, 0x00FFFFFF), GradientType.LINEAR, 90f),
    ),
}

/** The surfaces [withPictureOnKeys] cuts the picture into: every key. */
val PICTURE_ON_KEYS_SURFACES: List<String> = listOf(
    FrostSurface.KEYS,
    FrostSurface.MODIFIER_KEYS,
    FrostSurface.ENTER_KEY,
    FrostSurface.SPACE_BAR,
).map { it.name }

/**
 * The surfaces that stay glass while the picture is on the keys, if they were
 * before: they open over the keys, so they soften the board and never show a
 * piece of the picture themselves.
 */
private val POPUP_SURFACES: List<String> = listOf(FrostSurface.POPUPS, FrostSurface.MENUS).map { it.name }

/** Names a whole class of key in [FrostSpec.pictureKeys]: `*KEYS`, `*SPACE_BAR`. */
const val PICTURE_KEYS_CLASS = "*"

/** Names a key taken out of its class in [FrostSpec.pictureKeys]: `-q`. */
const val PICTURE_KEYS_EXCEPT = "-"

/** Every class of key, as [FrostSpec.pictureKeys] names it: what null means. */
private val ALL_PICTURE_KEY_CLASSES: List<String> = PICTURE_ON_KEYS_SURFACES.map { PICTURE_KEYS_CLASS + it }

/**
 * Whether a key shows the picture under [pictureKeys] ([FrostSpec.pictureKeys]).
 * [ids] are the names the key answers to, most specific first, and [surface]
 * is its class. Null shows it on every key. A key's own name decides before
 * its class does, and its most specific name before the others.
 */
fun pictureKeyShows(pictureKeys: List<String>?, ids: List<String>, surface: FrostSurface): Boolean {
    if (pictureKeys == null) return true
    for (id in ids) {
        if (PICTURE_KEYS_EXCEPT + id in pictureKeys) return false
        if (id in pictureKeys) return true
    }
    return PICTURE_KEYS_CLASS + surface.name in pictureKeys
}

/**
 * [pictureKeys] with one key turned over: one that shows the picture stops,
 * and one that does not starts. [ids] and [surface] are as in
 * [pictureKeyShows]; only the first, most specific name is written. A list
 * that comes out naming every class is null again, every key.
 */
fun withPictureKeyToggled(pictureKeys: List<String>?, ids: List<String>, surface: FrostSurface): List<String>? {
    val id = ids.firstOrNull() ?: return pictureKeys
    val shows = pictureKeyShows(pictureKeys, ids, surface)
    val rest = (pictureKeys ?: ALL_PICTURE_KEY_CLASSES).filter { it != id && it != PICTURE_KEYS_EXCEPT + id }
    val next = when {
        pictureKeyShows(rest, ids, surface) != shows -> rest
        shows -> rest + (PICTURE_KEYS_EXCEPT + id)
        else -> rest + id
    }
    return next.takeUnless { it.toSet() == ALL_PICTURE_KEY_CLASSES.toSet() }
}

/** One-tap answers to which keys show the picture; see [FrostSpec.pictureKeys]. */
enum class PictureKeysPreset(val keys: List<String>?) {
    /** Every key, as before the keys could be picked. */
    ALL(null),

    /** The letter keys, every other key as the theme drew it. */
    LETTERS(listOf(PICTURE_KEYS_CLASS + FrostSurface.KEYS.name)),

    /** No key yet, to pick the few that should. */
    NONE(emptyList()),
    ;

    companion object {
        /** The preset [keys] is, or null for keys picked one by one. */
        fun of(keys: List<String>?): PictureKeysPreset? = entries.firstOrNull { it.keys == keys }
    }
}

/** The theme with [keys] showing its picture while it is on the keys; see [FrostSpec.pictureKeys]. */
fun ThemeSpec.withPictureKeys(keys: List<String>?): ThemeSpec {
    val current = frost ?: return this
    return copy(frost = current.copy(pictureKeys = keys))
}

/** Whether the theme shows its background image only on the keys; see [FrostSpec.cutout]. */
val ThemeSpec.pictureOnKeys: Boolean
    get() = frost?.let { it.enabled && it.cutout } == true

/** What [withPictureOnKeys] changes, kept to give back; see [FrostSpec.beforeCutout]. */
@Serializable
data class CutoutColors(
    val board: Long,
    val key: Long,
    val modifierKey: Long,
    /** The letter keys' gradient, which would be painted over their pieces. */
    val keyGradient: GradientSpec? = null,
    /** The theme's glass, or null for a theme that had none, or one cut by a build that kept only the colours. */
    val glass: FrostSpec? = null,
)

/**
 * The opacities, 0..255, that picking a background image changed. Only the
 * opacities, because the colours themselves stay the user's: a theme
 * recoloured while it had the image keeps its new colours when it goes.
 */
@Serializable
data class BeforeImage(
    /** How opaque the board was. */
    val boardAlpha: Int,
    /** What the opaque letter keys were lowered to; null if they were left alone. */
    val keyAlpha: Int? = null,
    /** The same for the function keys. */
    val modifierKeyAlpha: Int? = null,
)

/**
 * This glass with everything [withPictureOnKeys] set on it back at its
 * default, and off. For a theme that had no glass, or whose own glass an
 * older build did not keep: left as the picture set it, it was glass on the
 * four kinds of key and nothing else, so switching Glass on again never
 * brought the popups' glass or their blur back (#1631).
 */
private fun FrostSpec.withoutPictureDressing(): FrostSpec {
    val default = FrostSpec()
    return copy(
        enabled = false,
        cutout = false,
        beforeCutout = null,
        surfaces = default.surfaces,
        backdrop = default.backdrop,
        backdropBlur = default.backdropBlur,
        saturation = default.saturation,
        brightness = default.brightness,
        rim = default.rim,
        grain = default.grain,
        blurBoard = default.blurBoard,
    )
}

/** The theme's own glass while the picture is on the keys, where it had any switched on. */
private val FrostSpec.glassBeforeCutout: FrostSpec?
    get() = beforeCutout?.glass?.takeIf { cutout && it.enabled }

/**
 * The glass popups and menus wear while the picture is on the keys: the
 * theme's own, rather than the bare pane the keys need, which took the rim
 * and grain off every popup (#1631). Null for a theme that had none, and once
 * the user gives the keys a rim or grain, which the popups then wear too.
 */
val FrostSpec.popupGlass: FrostSpec?
    get() = glassBeforeCutout?.takeIf { rim <= 0f && grain <= 0f }

/**
 * The colour popups and menus lay over the board while the picture is on the
 * keys: the letter keys' own, which glass popups take wherever the glass has
 * a picture or the wallpaper behind it. The keys' is fully see-through now,
 * and the popup colour drawn instead was another look altogether, a flat grey
 * sheet where the popup had been nearly the colour of the board (#1631).
 *
 * Solid if picking the image is what made the keys see-through. Null for a
 * theme that had no glass, or nothing behind it: its popups were in the
 * popup colour all along. See also [popupKeyUnlessBlurred].
 */
val FrostSpec.popupKey: Long?
    get() {
        val key = beforeCutout?.key ?: return null
        if ((glassBeforeCutout ?: return null).backdropSource == FrostBackdropSource.NONE) return null
        val softenedTo = beforeImage?.keyAlpha?.toLong()
        return if (((key ushr 24) and 0xFFL) == softenedTo) key or 0xFF000000L else key
    }

/**
 * Whether the glass that [popupKey] is from shows the live blur of the app
 * where the phone can blur it. Its popups were in the popup colour there, as
 * the blur is not a picture they can show.
 */
val FrostSpec.popupKeyUnlessBlurred: Boolean
    get() = glassBeforeCutout?.let { it.windowBlur && it.backdropSource == FrostBackdropSource.AUTO } == true

/**
 * The theme with its background image spread across the keys ([on]) or back
 * on the board. On, the glass samples the image on the four key surfaces
 * only, at the image's own blur and with no colour change, rim or grain; the
 * letter and modifier fills go fully see-through so the picture shows as it
 * is (the Enter key keeps its colour, lower it to put the picture there too),
 * and the key gradient goes, which dimmed the letters' pieces and left
 * Shift's and Backspace's bright; and the board colour goes opaque, since it
 * is now the colour of the gaps. Popups and menus that were glass stay it,
 * with their own rim, grain and colour ([popupGlass], [popupKey]).
 * What it changes is kept in [FrostSpec.beforeCutout].
 *
 * Off clears the flag and puts the colours and the theme's own glass back
 * (no glass where it had none), so
 * the picture shows on the board again exactly as it did before (#1394,
 * #1395): the board used to stay opaque and hide it. A theme turned on by a
 * build that kept nothing gets the board's opacity back as picking a picture
 * sets it, see-through, and keys at full opacity.
 */
fun ThemeSpec.withPictureOnKeys(on: Boolean): ThemeSpec {
    fun Long.opaque(): Long = this or 0xFF000000L
    fun Long.clear(): Long = this and 0x00FFFFFFL
    fun Long.restored(): Long = if ((this ushr 24) == 0L) opaque() else this
    val current = frost ?: FrostSpec()
    return if (on) {
        // Kept only on the way in: a second "on" must not overwrite the
        // colours from before the first with the see-through ones.
        val before = current.beforeCutout?.takeIf { current.cutout }
            ?: CutoutColors(
                board = boardBackground,
                key = keyBackground,
                modifierKey = modifierKeyBackground,
                keyGradient = keyGradient,
                glass = frost?.copy(
                    cutout = false,
                    beforeCutout = null,
                    beforeImage = null,
                    pictureKeys = null,
                    keyPicture = null,
                    popupHighlight = null,
                    pressedKey = null,
                ),
            )
        val popups = if (frost?.enabled == true) POPUP_SURFACES.filter { it in current.surfaces } else emptyList()
        copy(
            frost = current.copy(
                enabled = true,
                cutout = true,
                windowBlur = false,
                surfaces = PICTURE_ON_KEYS_SURFACES + popups,
                backdrop = FrostBackdropSource.IMAGE.name,
                style = FrostStyle.FROSTED.name,
                // The image's own blur slider reaches the keys (#1395).
                backdropBlur = backgroundImageBlur.coerceIn(FROST_BACKDROP_BLUR_RANGE),
                saturation = 1f,
                brightness = 0f,
                rim = 0f,
                grain = 0f,
                blurBoard = false,
                beforeCutout = before,
            ),
            keyBackground = keyBackground.clear(),
            modifierKeyBackground = modifierKeyBackground.clear(),
            keyGradient = null,
            // With a picture of the keys' own the board keeps the background
            // image, under its colour as it is (#1675).
            boardBackground = if (current.keyPicture != null) boardBackground else boardBackground.opaque(),
        )
    } else {
        val before = current.beforeCutout
        val hasImage = backgroundImage != null || backgroundImageLandscape != null
        copy(
            // The image can still be there, or be replaced meanwhile, so what
            // picking it changed is not part of the glass given back. Nor are
            // the keys picked to show the picture, kept for the next time.
            frost = before?.glass?.copy(
                beforeImage = current.beforeImage,
                pictureKeys = current.pictureKeys,
                keyPicture = current.keyPicture,
                popupHighlight = current.popupHighlight,
                pressedKey = current.pressedKey,
                blurBehindPopups = current.blurBehindPopups,
            ) ?: current.withoutPictureDressing(),
            keyBackground = before?.key ?: keyBackground.restored(),
            modifierKeyBackground = before?.modifierKey ?: modifierKeyBackground.restored(),
            // One picked while the picture was on the keys stays.
            keyGradient = keyGradient ?: before?.keyGradient,
            boardBackground = before?.board ?: if (hasImage) boardBackground.clear() else boardBackground,
        )
    }
}

/**
 * The theme with [path] as the keys' own picture (#1675), or with none, so
 * the background image is cut across them again. While the picture is on the
 * keys, giving them one of their own puts the background image back on the
 * board, under the board colour from before the cut, which picking the image
 * made see-through; taking it away makes the board the opaque colour of the
 * gaps again. Replacing one picture with another leaves the board alone.
 */
fun ThemeSpec.withKeyPicture(path: String?): ThemeSpec {
    val current = frost ?: FrostSpec(enabled = false)
    val board = when {
        !current.cutout || (path == null) == (current.keyPicture == null) -> boardBackground
        path == null -> boardBackground or 0xFF000000L
        else -> current.beforeCutout?.board ?: (boardBackground and 0x00FFFFFFL)
    }
    return copy(frost = current.copy(keyPicture = path), boardBackground = board)
}

/**
 * The theme with its two pictures traded (#1912): the keys' own picture
 * ([FrostSpec.keyPicture]) goes on the board as its background image, and the
 * board's goes on the keys. Unchanged unless both are set. The landscape
 * image, the sliders and the photo credit stay where they are; the board's
 * new picture starts still, as the keys' picture always was.
 */
fun ThemeSpec.withPicturesSwapped(): ThemeSpec {
    val current = frost ?: return this
    val keys = current.keyPicture ?: return this
    val board = backgroundImage ?: return this
    return copy(backgroundImage = keys, backgroundAnimated = false, frost = current.copy(keyPicture = board))
}

/**
 * The theme with its image blur set to [blur], on the board and, while the
 * picture is on the keys, on the keys' slices too (#1395): the slider is the
 * one blur the user sees, whichever of the two the picture is on.
 */
fun ThemeSpec.withImageBlur(blur: Float): ThemeSpec {
    val current = frost
    return copy(
        backgroundImageBlur = blur,
        backgroundAnimated = false,
        frost = if (current != null && pictureOnKeys) {
            current.copy(backdropBlur = blur.coerceIn(FROST_BACKDROP_BLUR_RANGE))
        } else {
            current
        },
    )
}

/**
 * The theme dressed for [preset]: its glass fields set, and every fill that
 * is more opaque than the preset wants brought down to it. A fill the user
 * has already made more see-through than that is left alone — the preset is
 * a floor on transparency, not a replacement for a choice. Letter keys get
 * the preset's sheen only where the theme carries none.
 *
 * The window-blur fields are kept as they are: whether the app behind shows
 * through is a separate decision from how the glass looks.
 *
 * A preset takes the picture off the keys, the way the switch does, so the
 * board, the keys and the glass surfaces are the theme's own again before
 * they are dressed. Only the flag used to go: the board stayed opaque over
 * the picture, and the popups stayed off the glass (#1631).
 */
fun ThemeSpec.dressedForGlass(preset: FrostPreset): ThemeSpec {
    if (frost?.cutout == true) return withPictureOnKeys(false).dressedForGlass(preset)
    val current = frost ?: FrostSpec()
    fun Long.atMost(alpha: Int): Long =
        if (((this ushr 24) and 0xFFL) > alpha) (this and 0x00FFFFFFL) or (alpha.toLong() shl 24) else this
    return copy(
        frost = preset.spec.copy(
            enabled = true,
            windowBlur = current.windowBlur,
            windowBlurRadiusDp = current.windowBlurRadiusDp,
            fallbackOpacity = current.fallbackOpacity,
            surfaces = current.surfaces,
            rimColor = current.rimColor,
            backdrop = current.backdrop,
            wallpaperBand = current.wallpaperBand,
            blurBoard = current.blurBoard,
            accentBoard = current.accentBoard,
            beforeImage = current.beforeImage,
            pictureKeys = current.pictureKeys,
            keyPicture = current.keyPicture,
            popupHighlight = current.popupHighlight,
            pressedKey = current.pressedKey,
            blurBehindPopups = current.blurBehindPopups,
        ),
        keyBackground = keyBackground.atMost(preset.keyAlpha),
        modifierKeyBackground = modifierKeyBackground.atMost(preset.modifierAlpha),
        chipBackground = chipBackground?.atMost(preset.chipAlpha),
        toolCircleBackground = toolCircleBackground?.atMost(preset.toolAlpha),
        popupBackground = popupBackground?.atMost(preset.popupAlpha),
        keyGradient = keyGradient ?: preset.sheen,
    )
}

