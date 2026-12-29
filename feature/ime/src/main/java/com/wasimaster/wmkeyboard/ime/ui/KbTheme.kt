package com.wasimaster.wmkeyboard.ime.ui

import android.content.Context
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.produceState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.withFrameMillis
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.foundation.layout.fillMaxSize
import android.content.res.Configuration
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import com.wasimaster.wmkeyboard.core.script.ScriptId
import com.wasimaster.wmkeyboard.core.layout.language
import com.wasimaster.wmkeyboard.core.layout.resolveLayout
import com.wasimaster.wmkeyboard.core.fonts.LayoutFonts
import com.wasimaster.wmkeyboard.core.emoji.EmojiFontShaping
import com.wasimaster.wmkeyboard.core.settings.AnimationSettings
import com.wasimaster.wmkeyboard.core.settings.withRotation
import com.wasimaster.wmkeyboard.core.settings.axesFor
import com.wasimaster.wmkeyboard.core.theme.FontRole
import com.wasimaster.wmkeyboard.core.settings.rotates
import com.wasimaster.wmkeyboard.core.settings.RotationState
import com.wasimaster.wmkeyboard.core.settings.AutoThemeTrigger
import com.wasimaster.wmkeyboard.core.settings.AppColorScope
import com.wasimaster.wmkeyboard.core.theme.AppColorSample
import com.wasimaster.wmkeyboard.core.theme.colorScheme
import com.wasimaster.wmkeyboard.core.theme.recoloredBy
import com.wasimaster.wmkeyboard.ime.AppColors
import com.wasimaster.wmkeyboard.core.settings.ColorVisionFilter
import com.wasimaster.wmkeyboard.core.settings.GlideTrailColor
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.core.settings.ThemeMode
import com.wasimaster.wmkeyboard.core.settings.activeThemeSpec
import com.wasimaster.wmkeyboard.core.theme.deviceWallpaperPalette
import com.wasimaster.wmkeyboard.core.theme.followingWallpaper
import com.wasimaster.wmkeyboard.core.settings.effectiveThemeId
import com.wasimaster.wmkeyboard.core.tools.SolarCalculator
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.wasimaster.wmkeyboard.core.theme.ColorVision
import com.wasimaster.wmkeyboard.core.theme.GradientSpec
import com.wasimaster.wmkeyboard.core.theme.DecalSpec
import com.wasimaster.wmkeyboard.core.theme.FROST_BACKDROP_BLUR_RANGE
import com.wasimaster.wmkeyboard.core.theme.FROST_BRIGHTNESS_RANGE
import com.wasimaster.wmkeyboard.core.theme.FROST_FALLBACK_OPACITY_RANGE
import com.wasimaster.wmkeyboard.core.theme.FROST_GRAIN_RANGE
import com.wasimaster.wmkeyboard.core.theme.FROST_RIM_RANGE
import com.wasimaster.wmkeyboard.core.theme.FROST_SATURATION_RANGE
import com.wasimaster.wmkeyboard.core.theme.FROST_DISPERSION_RANGE
import com.wasimaster.wmkeyboard.core.theme.FROST_REFRACTION_RANGE
import com.wasimaster.wmkeyboard.core.theme.FrostBackdropSource
import com.wasimaster.wmkeyboard.core.theme.FrostSpec
import com.wasimaster.wmkeyboard.core.theme.FrostStyle
import com.wasimaster.wmkeyboard.core.theme.FrostSurface
import com.wasimaster.wmkeyboard.core.theme.WallpaperBand
import com.wasimaster.wmkeyboard.core.theme.WINDOW_BLUR_RADIUS_RANGE
import com.wasimaster.wmkeyboard.core.theme.KeyEffectColorMode
import com.wasimaster.wmkeyboard.core.theme.KeyEffectKind
import com.wasimaster.wmkeyboard.core.theme.KeyOverride
import com.wasimaster.wmkeyboard.core.theme.KEY_OVERRIDE_RADIUS_RANGE
import com.wasimaster.wmkeyboard.core.theme.ORB_SPOT_POSITION_RANGE
import com.wasimaster.wmkeyboard.core.theme.ORB_SPOT_RADIUS_RANGE
import com.wasimaster.wmkeyboard.core.theme.OrbSpot
import com.wasimaster.wmkeyboard.core.theme.keyEffectKindOrNull
import com.wasimaster.wmkeyboard.core.theme.KeyShapeKind
import com.wasimaster.wmkeyboard.core.theme.MAX_DECALS
import com.wasimaster.wmkeyboard.core.theme.DEFAULT_EFFECT_DURATION_MS
import com.wasimaster.wmkeyboard.core.theme.EFFECT_DURATION_RANGE
import com.wasimaster.wmkeyboard.core.theme.EFFECT_GRAVITY_RANGE
import com.wasimaster.wmkeyboard.core.theme.EFFECT_SIZE_RANGE
import com.wasimaster.wmkeyboard.core.theme.EFFECT_SPEED_RANGE
import com.wasimaster.wmkeyboard.core.theme.EFFECT_SPREAD_RANGE
import com.wasimaster.wmkeyboard.core.theme.MAX_EFFECT_IMAGES
import com.wasimaster.wmkeyboard.core.theme.SECONDARY_SUGGESTION_SCALE_RANGE
import com.wasimaster.wmkeyboard.core.theme.keyEffectColorMode
import com.wasimaster.wmkeyboard.core.theme.KeyTextureScale
import com.wasimaster.wmkeyboard.core.theme.TextureSlice
import com.wasimaster.wmkeyboard.core.theme.ThemeAnimation
import com.wasimaster.wmkeyboard.core.theme.ThemeBackgroundImage
import com.wasimaster.wmkeyboard.core.theme.IMAGE_BRIGHTNESS_MIN
import com.wasimaster.wmkeyboard.core.theme.imageBrightnessFilter
import com.wasimaster.wmkeyboard.core.theme.ThemeSpec
import com.wasimaster.wmkeyboard.core.theme.BOARD_EFFECT_DENSITY_RANGE
import com.wasimaster.wmkeyboard.core.theme.BOARD_EFFECT_HALF_LIFE_RANGE
import com.wasimaster.wmkeyboard.core.theme.BOARD_EFFECT_INTENSITY_RANGE
import com.wasimaster.wmkeyboard.core.theme.BOARD_EFFECT_REACTIVE_RANGE
import com.wasimaster.wmkeyboard.core.theme.BOARD_EFFECT_SCALE_RANGE
import com.wasimaster.wmkeyboard.core.theme.BOARD_EFFECT_SPEED_RANGE
import com.wasimaster.wmkeyboard.core.theme.BoardEffectKind
import com.wasimaster.wmkeyboard.core.theme.BoardEffectSpec
import com.wasimaster.wmkeyboard.core.theme.TOUCH_BLOOM_DIP_RANGE
import com.wasimaster.wmkeyboard.core.theme.TOUCH_BLOOM_LIGHT_RANGE
import com.wasimaster.wmkeyboard.core.theme.TOUCH_BLOOM_RADIUS_RANGE
import com.wasimaster.wmkeyboard.core.theme.TOUCH_BLOOM_WOBBLE_RANGE
import com.wasimaster.wmkeyboard.core.theme.TouchBloomSpec
import com.wasimaster.wmkeyboard.core.theme.GlideTrailSpec
import com.wasimaster.wmkeyboard.core.theme.MAX_TRAIL_COLORS
import com.wasimaster.wmkeyboard.core.theme.TRAIL_FLOW_RANGE
import com.wasimaster.wmkeyboard.core.theme.TRAIL_GLOW_RANGE
import com.wasimaster.wmkeyboard.core.theme.TRAIL_RING_SIZE_RANGE
import com.wasimaster.wmkeyboard.core.theme.TRAIL_SPARKLE_AMOUNT_RANGE
import com.wasimaster.wmkeyboard.core.theme.TouchRingMode
import com.wasimaster.wmkeyboard.core.theme.TrailPalette
import com.wasimaster.wmkeyboard.core.theme.TrailSparkleKind
import com.wasimaster.wmkeyboard.core.theme.touchRingModeOrNull
import com.wasimaster.wmkeyboard.core.theme.trailSparkleKindOrNull
import com.wasimaster.wmkeyboard.core.theme.KeyLightingColorMode
import com.wasimaster.wmkeyboard.core.theme.KeyPressMotion
import com.wasimaster.wmkeyboard.core.theme.keyLightingColorModeOrNull
import com.wasimaster.wmkeyboard.core.theme.MAX_LIGHTING_COLORS
import com.wasimaster.wmkeyboard.core.theme.keyPressMotionOrNull
import com.wasimaster.wmkeyboard.core.theme.KeyLightingPattern
import com.wasimaster.wmkeyboard.core.theme.KeyLightingSpec
import com.wasimaster.wmkeyboard.core.theme.KeyLightingTarget
import com.wasimaster.wmkeyboard.core.theme.KeySkinSpec
import com.wasimaster.wmkeyboard.core.theme.LIGHTING_DECAY_RANGE
import com.wasimaster.wmkeyboard.core.theme.LIGHTING_HUE_SPAN_RANGE
import com.wasimaster.wmkeyboard.core.theme.LIGHTING_INTENSITY_RANGE
import com.wasimaster.wmkeyboard.core.theme.LIGHTING_SIZE_RANGE
import com.wasimaster.wmkeyboard.core.theme.LIGHTING_SPEED_RANGE
import com.wasimaster.wmkeyboard.core.theme.MAX_BOARD_EFFECT_COLORS
import com.wasimaster.wmkeyboard.core.theme.ResolvedMaterial
import com.wasimaster.wmkeyboard.core.theme.boardEffectKindOrNull
import com.wasimaster.wmkeyboard.core.theme.bounded
import com.wasimaster.wmkeyboard.core.theme.keyLightingPatternOrNull
import com.wasimaster.wmkeyboard.core.theme.keyLightingTargetOrNull
import com.wasimaster.wmkeyboard.core.theme.resolveMaterial
import com.wasimaster.wmkeyboard.core.theme.bareLabels
import com.wasimaster.wmkeyboard.core.theme.withRuleSheet
import com.wasimaster.wmkeyboard.core.theme.pictureOnKeys
import com.wasimaster.wmkeyboard.core.theme.withPictureOnKeys
import com.wasimaster.wmkeyboard.core.theme.withoutKeyFaces
import com.wasimaster.wmkeyboard.core.theme.brush
import com.wasimaster.wmkeyboard.core.theme.castsElevationShadow
import com.wasimaster.wmkeyboard.core.theme.chipOutlineKind
import com.wasimaster.wmkeyboard.core.theme.hueShift
import com.wasimaster.wmkeyboard.core.theme.keyShapeFor
import com.wasimaster.wmkeyboard.core.theme.keyShapeKindOrNull
import com.wasimaster.wmkeyboard.core.theme.toolShapeKindOrNull
import com.wasimaster.wmkeyboard.core.theme.keyTextureScaleOrDefault
import com.wasimaster.wmkeyboard.core.theme.popupGlass
import com.wasimaster.wmkeyboard.core.theme.popupKey
import com.wasimaster.wmkeyboard.core.theme.popupKeyUnlessBlurred
import com.wasimaster.wmkeyboard.core.theme.pictureKeyShows
import com.wasimaster.wmkeyboard.core.theme.popupOnKeyOrNull
import com.wasimaster.wmkeyboard.core.theme.safeContainerKind
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import java.io.File
import kotlinx.coroutines.Dispatchers
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Fully resolved keyboard theme: every color the keyboard UI draws with,
 * plus the effective radii. Nullable [ThemeSpec] fields have been collapsed
 * into derived values by [resolveKbTheme].
 */
data class KbTheme(
    val dark: Boolean,
    val board: Color,
    val boardGradient: GradientSpec?,
    /**
     * Fill behind every bar row around the keys, the suggestion strip first
     * among them; null inherits the board, so nothing is painted there and the
     * board's own gradient, image or animation carries on through the bars.
     */
    val suggestionBar: Color?,
    /**
     * Fill behind the tools — their own row, and the strip while it shows
     * them; null follows [suggestionBar], so the draw sites fall back to it.
     */
    val toolbar: Color?,
    /** Fill for the system navigation bar's band; null inherits the board. */
    val navigationBar: Color?,
    /**
     * One-handed side rail: its fill, and the two glyphs on it.
     *
     * The fill is transparent unless a theme names one, so the board's own
     * gradient, image or animation runs on behind the rail as it always did.
     */
    val oneHandedPanel: Color,
    val oneHandedPanelIcon: Color,
    val backgroundImage: String?,
    /** Landscape override for [backgroundImage]; null falls back to it. */
    val backgroundImageLandscape: String?,
    val backgroundImageOpacity: Float,
    /** The picture's brightness; see [ThemeSpec.backgroundImageBrightness]. */
    val backgroundImageBrightness: Float = 1f,
    val backgroundImageBlur: Float,
    /** Play the background as an animated image; see [ThemeSpec.backgroundAnimated]. */
    val backgroundAnimated: Boolean,
    val keyShapeKind: KeyShapeKind,
    val keyGradient: GradientSpec?,
    /** [keyGradient] on every key with a face; see [ThemeSpec.keyGradientEveryKey]. */
    val keyGradientEveryKey: Boolean = false,
    /** Image drawn over the letter-key colour, clipped to the key shape. */
    val keyTexture: String?,
    /** Modifier-key texture; null falls back to [keyTexture]. */
    val keyTextureModifier: String?,
    /** Enter-key texture; null falls back to [keyTextureModifier]'s chain. */
    val keyTextureEnter: String?,
    /** Space-bar texture; null falls back to [keyTexture]. */
    val keyTextureSpace: String?,
    /** Texture drawn while a key is held; null keeps the pressed colour. */
    val keyTexturePressed: String?,
    /** How a texture fits its key. */
    val keyTextureScale: KeyTextureScale,
    /** Alpha the textures draw with. */
    val keyTextureOpacity: Float,
    /** Single-key style overrides, keyed as [ThemeSpec.keyOverrides] is. */
    val keyOverrides: Map<String, KeyOverride>,
    /** Decorative stickers over the key grid. */
    val decals: List<DecalSpec>,
    /** Particle burst on key press; null for none. Gated by [reduceMotion]. */
    val keyEffect: KeyEffectKind?,
    /** Glyphs the EMOJI effect throws. */
    val keyEffectParam: String,
    /** Scales the burst's particle count. */
    val keyEffectIntensity: Float,
    /** Image paths the CUSTOM_IMAGE effect throws. */
    val keyEffectImages: List<String>,
    /**
     * The colour every particle tints to, already resolved against this
     * theme's palette; null draws the glyph or image in its own colours.
     * [keyEffectRandomTint] takes precedence when set.
     */
    val keyEffectTint: Color?,
    /** Whether each particle picks its own colour, which no single tint can express. */
    val keyEffectRandomTint: Boolean,
    /** Scales a particle's size. */
    val keyEffectSize: Float,
    /** Scales how fast a particle leaves the key. */
    val keyEffectSpeed: Float,
    /** How wide the burst fans out. */
    val keyEffectSpread: Float,
    /** Scales gravity; negative floats particles upward. */
    val keyEffectGravity: Float,
    /** How long a particle lives, in milliseconds. */
    val keyEffectDurationMs: Int,
    val key: Color,
    val keyText: Color,
    val modifierKey: Color,
    val modifierKeyText: Color,
    /** Corner-hint colour; null draws the key's label colour at 55% alpha. */
    val hintText: Color?,
    val enterKey: Color,
    val enterKeyText: Color,
    val pressedKey: Color,
    /** Label colours while a letter, a function key and Enter are held; null keeps the label's own. */
    val pressedKeyText: Color? = null,
    val pressedModifierKeyText: Color? = null,
    val pressedEnterKeyText: Color? = null,
    val keyBorder: Color?,
    val keyBorderWidthDp: Float,
    /** Lift under each key; already 0 for a shape that must not cast one. */
    val keyElevation: Dp,
    /** Colour of that lift's shadow; null draws the platform's black. */
    val keyShadow: Color?,
    /** The halo round key letters over a photo (#1222); null draws none. */
    val labelOutline: Color? = null,
    val accent: Color,
    /** Colour of the glide-typing trail; defaults to [accent] when a theme leaves it unset. */
    val gestureTrail: Color,
    val popup: Color,
    val popupText: Color,
    /** Preview-bubble placement override: true on-key, false floating, null follows the setting. */
    val popupOnKey: Boolean?,
    /** Outline around the preview bubble; null draws none. */
    val popupBorder: Color?,
    val popupBorderWidthDp: Float,
    val popupElevation: Dp,
    /** Highlight under a focused alternate or a selected menu row. */
    val popupSelected: Color,
    val popupSelectedText: Color,
    /** Image painted inside the preview bubble, clipped to its shape. */
    val popupTexture: String?,
    /** Nine-slice cuts of the key pictures, as [ThemeSpec.textureSlices]. */
    val textureSlices: Map<String, TextureSlice> = emptyMap(),
    val toolbarIcon: Color,
    val toolCircle: Color,
    val toolCircleActive: Color,
    val toolCircleActiveIcon: Color,
    /** Outline around a tool's background; null draws none. */
    val toolBorder: Color?,
    val toolBorderWidthDp: Float,
    val toolElevation: Dp,
    val chip: Color,
    /** Text on an unselected chip. */
    val chipText: Color,
    /** A selected chip's fill and its text. */
    val chipActive: Color,
    val chipActiveText: Color,
    /** Outline around every chip; null draws none. */
    val chipBorder: Color?,
    val chipBorderWidthDp: Float,
    val cardElevation: Dp,
    val suggestionText: Color,
    /** The strip's suggestions other than the primary one, and their size against it. */
    val secondarySuggestionText: Color,
    val secondarySuggestionScale: Float,
    /**
     * The pills under the strip's words while Coloured suggestions is on
     * (#510): every word's, and the primary word's deeper one. Resolved by
     * [suggestionPillFill] and [primarySuggestionPillFill].
     */
    val suggestionPill: Color,
    val primarySuggestionPill: Color,
    val secondaryText: Color,
    val divider: Color,
    /**
     * The emoji search bar's fill and text, and the recently-copied chip's
     * (gap list item 28); null draws each the way it always drew, off the
     * card colour, the accent and the strip text. Read through
     * [emojiSearchFill] and friends, which hold the fallbacks.
     */
    val emojiSearch: Color? = null,
    val emojiSearchText: Color? = null,
    val clipChip: Color? = null,
    val clipChipText: Color? = null,
    /** The round buttons on a clipboard card and their icons; null draws them as [cardButtonFill] and [cardButtonInk] say. */
    val cardButton: Color? = null,
    val cardButtonIcon: Color? = null,
    val keyRadiusDp: Int,
    /**
     * The function keys' and the action keys' (Enter, space) own corner
     * radii (gap list item 29); null follows [keyRadiusDp]. Carried into the
     * grid by [KeyPalette], so a key's own radius is resolved once per palette.
     */
    val modifierKeyRadiusDp: Int? = null,
    val actionKeyRadiusDp: Int? = null,
    val popupRadiusDp: Int,
    val popupShapeKind: KeyShapeKind,
    /** Shape of the list-menu popups; a safe derivative of the popup shape. */
    val menuShapeKind: KeyShapeKind,
    /** Height of the key-preview bubble; a theme may override the setting. */
    val popupHeightDp: Int,
    val toolRadiusDp: Int,
    val toolShapeKind: KeyShapeKind,
    val chipRadiusDp: Int,
    val chipShapeKind: KeyShapeKind,
    /** Shape of the panel cards and search bars; a safe derivative of the chip shape. */
    val cardShapeKind: KeyShapeKind,
    val toolWidthDp: Int,
    /** Height of a bar button (#1264); a user setting, which no theme sets. */
    val toolHeightDp: Int = 38,
    /** Glyph size inside a tool button; a user setting a theme doesn't override. */
    val toolIconSizeDp: Int,
    /** Side of a keyboard-owned field's small buttons (#1153); a user setting, which no theme sets. */
    val fieldButtonDp: Int = 32,
    val animation: ThemeAnimation,
    val animationSpeed: Float,
    /**
     * The accessibility setting, carried on the theme rather than threaded
     * through every composable that animates. It is not a colour, but neither
     * are the radii or [animation] beside it — this object is already the
     * "how the keyboard presents itself" bundle, and it is the one thing
     * every drawing composable can reach through [LocalKbTheme]. The blinking
     * carets in particular sit four call sites deep in panels that never
     * otherwise see settings.
     */
    val reduceMotion: Boolean,
    /**
     * Which of the optional keyboard animations are on, already folded with
     * [reduceMotion]: every flag reads false while motion is reduced, so a
     * caller checks one boolean and never both. Carried here for the same
     * reason [reduceMotion] is.
     */
    val motion: KbMotion = KbMotion(),
    /** Frosted glass, resolved; null is no glass. See [KbFrost]. */
    val frost: KbFrost? = null,
    /** What the keys are made of, resolved; null is a plain key. */
    val material: ResolvedMaterial? = null,
    /** What moves on the board; null is a still board. Gated by [reduceMotion] where it is drawn. */
    val boardEffect: KbBoardEffect? = null,
    /** How the keys light up; null is no lighting. */
    val keyLighting: KbLighting? = null,
    /** Light from the finger and keys dipping under it; null is off. Read through [liveTouchBloom]. */
    val touchBloom: KbTouchBloom? = null,
    /** The glide trail's colours, glow and sparkles, and the touch rings. Read through [liveTrail]. */
    val trail: KbTrail = KbTrail.Plain,
    /** Hand-drawn key art that replaces the faces; null draws them from the colours. */
    val keySkin: KeySkinSpec? = null,
    /** How the key labels' font moves, resolved; null is still. Read through [liveFontMotion]. */
    val fontMotion: KbFontMotion? = null,
    /**
     * Draw [boardEffect] as one frame and stop its clock, as reduce motion
     * does, without stilling anything else. Set by power saving's moving-theme
     * drop (#1160) through [accessibilityAdjusted].
     */
    val boardEffectStill: Boolean = false,
    /** Every layout drawn as a honeycomb; see [ThemeSpec.honeycomb]. */
    val honeycomb: Boolean = false,
    /** A honeycomb's corners kept pointed; see [ThemeSpec.honeycombPointed]. */
    val honeycombPointed: Boolean = false,
    /** [honeycomb] stops above the bottom row; see [ThemeSpec.honeycombPlainBottomRow]. */
    val honeycombPlainBottomRow: Boolean = false,
    /** The labels' colours while the Key borders setting took the keys' faces; null keeps the theme's. */
    val bareLabels: KbBareLabels? = null,
)

/** A [BoardEffectSpec] with its kind known, its colours chosen and its ranges enforced. */
@Immutable
data class KbBoardEffect(
    val kind: BoardEffectKind,
    val colors: List<Color>,
    val density: Float,
    val speed: Float,
    val intensity: Float,
    val scale: Float,
    val reactive: Float,
    val halfLifeMs: Int,
    /**
     * Whether [colors] are the theme's own choice rather than the accent and
     * label fallback. A press kind with no colours chosen gives every press a
     * colour of its own instead of the fallback.
     */
    val ownColors: Boolean = true,
    /** The ORBS pools' own places, held to their ranges; empty scatters them. See [BoardEffectSpec.orbSpots]. */
    val orbSpots: List<OrbSpot> = emptyList(),
    /** Whether WATERCOLOR / WATERCOLOR_WAVE also wash the pressed keycap behind its label. */
    val keycapWash: Boolean = false,
    /** Opacity ceiling of [keycapWash], independent of the underlay's [intensity]. 0..1. */
    val keycapWashIntensity: Float = 0.85f,
)

/** A [KeyLightingSpec] resolved the same way. */
@Immutable
data class KbLighting(
    val pattern: KeyLightingPattern,
    val target: KeyLightingTarget,
    val color: Color,
    val intensity: Float,
    val sizeDp: Float,
    val speed: Float,
    val hueSpanDeg: Float,
    val decayMs: Int,
    val colorMode: KeyLightingColorMode = KeyLightingColorMode.FIXED,
    /** [KeyLightingSpec.palette] resolved; read only under [KeyLightingColorMode.PALETTE]. */
    val palette: List<Color> = emptyList(),
)

/**
 * [spec] ready to draw, or null for a kind this build does not know. The
 * colours fall back to the accent and then the label colour, which are the
 * two a theme always has.
 */
internal fun resolveBoardEffect(spec: BoardEffectSpec, accent: Color, keyText: Color): KbBoardEffect? {
    val kind = boardEffectKindOrNull(spec.kind) ?: return null
    val colors = spec.colors.take(MAX_BOARD_EFFECT_COLORS).map { Color(it.toInt()) }
        .ifEmpty { listOf(accent, keyText) }
    return KbBoardEffect(
        kind = kind,
        colors = colors,
        density = spec.density.coerceIn(BOARD_EFFECT_DENSITY_RANGE),
        speed = spec.speed.coerceIn(BOARD_EFFECT_SPEED_RANGE),
        intensity = spec.intensity.coerceIn(BOARD_EFFECT_INTENSITY_RANGE),
        scale = spec.scale.coerceIn(BOARD_EFFECT_SCALE_RANGE),
        reactive = spec.reactive.coerceIn(BOARD_EFFECT_REACTIVE_RANGE),
        halfLifeMs = spec.halfLifeMs.coerceIn(BOARD_EFFECT_HALF_LIFE_RANGE),
        ownColors = spec.colors.isNotEmpty(),
        orbSpots = spec.orbSpots.take(MAX_BOARD_EFFECT_COLORS).map {
            OrbSpot(
                x = it.x.finiteOr(0.5f).coerceIn(ORB_SPOT_POSITION_RANGE),
                y = it.y.finiteOr(0.5f).coerceIn(ORB_SPOT_POSITION_RANGE),
                radius = it.radius.finiteOr(0.3f).coerceIn(ORB_SPOT_RADIUS_RANGE),
            )
        },
        keycapWash = spec.keycapWash,
        keycapWashIntensity = spec.keycapWashIntensity.coerceIn(BOARD_EFFECT_INTENSITY_RANGE),
    )
}

private fun Float.finiteOr(fallback: Float): Float = if (isFinite()) this else fallback

/** A [TouchBloomSpec] resolved the same way. */
@Immutable
data class KbTouchBloom(
    val color: Color,
    val light: Float,
    val radiusDp: Float,
    val dip: Float,
    val wobble: Float,
    val motion: KeyPressMotion = KeyPressMotion.SINK,
    /** Each touch moves its key in a way picked for it, and [motion] is not read (Appearance > Animations' Random). */
    val random: Boolean = false,
)

/** [spec] ready to draw, or null when both halves are turned down to nothing. */
internal fun resolveTouchBloom(spec: TouchBloomSpec, accent: Color): KbTouchBloom? {
    val light = spec.light.coerceIn(TOUCH_BLOOM_LIGHT_RANGE)
    val dip = spec.dip.coerceIn(TOUCH_BLOOM_DIP_RANGE)
    if (light == 0f && dip == 0f) return null
    return KbTouchBloom(
        color = spec.color?.let { Color(it.toInt()) } ?: accent,
        light = light,
        radiusDp = spec.radiusDp.coerceIn(TOUCH_BLOOM_RADIUS_RANGE),
        dip = dip,
        wobble = spec.wobble.coerceIn(TOUCH_BLOOM_WOBBLE_RANGE),
        motion = keyPressMotionOrNull(spec.motion) ?: KeyPressMotion.SINK,
    )
}

/**
 * A [GlideTrailSpec] resolved: its kinds known and its ranges held. [colors]
 * run tail to head; empty draws the theme's one trail colour.
 */
@Immutable
data class KbTrail(
    val colors: List<Color> = emptyList(),
    val flow: Float = 0f,
    val glow: Float = 0f,
    val sparkles: TrailSparkleKind? = null,
    val sparkleAmount: Float = 1f,
    val liftBurst: Boolean = false,
    val ring: TouchRingMode? = null,
    val ringSizeDp: Float = 72f,
    val lightsKeys: Boolean = true,
    /**
     * The theme's own head colour, kept for the touch rings while [rainbow]
     * has taken [colors] over. Null when [colors] are the theme's.
     */
    val themeHead: Color? = null,
    /**
     * [colors] are the user's rainbow rather than the theme's, so a straight
     * line runs through them too ([drawTrailBand]); see [rainbow].
     */
    val bandInColors: Boolean = false,
) {
    /** Whether a glide throws anything off, along the line or where it ends. */
    val sheds: Boolean get() = sparkles != null || liftBurst

    /**
     * This trail with its moving parts taken away and its look kept: the
     * colours stand still and nothing is thrown or ringed. What reduce motion
     * and power saving's moving-theme drop leave of it.
     */
    fun still(): KbTrail = copy(flow = 0f, sparkles = null, liftBurst = false, ring = null)

    /**
     * This trail drawn as a rainbow ([GlideTrailColor.RAINBOW]), tail to head.
     * [solid] is the theme's one trail colour, which the rings keep when the
     * theme gave the trail no colours of its own.
     */
    fun rainbow(solid: Color): KbTrail =
        copy(colors = RainbowTrail, themeHead = colors.lastOrNull() ?: solid, bandInColors = true)

    companion object {
        /** The theme editor's rainbow palette, built once. */
        private val RainbowTrail: List<Color> = TrailPalette.RAINBOW.colors.map { Color(it.toInt()) }

        /** The one-colour trail, lighting the keys a glide crosses. */
        val Plain = KbTrail()
    }
}

internal fun resolveTrail(spec: GlideTrailSpec): KbTrail = KbTrail(
    colors = spec.colors.take(MAX_TRAIL_COLORS).map { Color(it.toInt()) },
    flow = spec.flow.finiteOr(0f).coerceIn(TRAIL_FLOW_RANGE),
    glow = spec.glow.finiteOr(0f).coerceIn(TRAIL_GLOW_RANGE),
    sparkles = trailSparkleKindOrNull(spec.sparkles),
    sparkleAmount = spec.sparkleAmount.finiteOr(1f).coerceIn(TRAIL_SPARKLE_AMOUNT_RANGE),
    liftBurst = spec.liftBurst,
    ring = touchRingModeOrNull(spec.ring),
    ringSizeDp = spec.ringSizeDp.finiteOr(72f).coerceIn(TRAIL_RING_SIZE_RANGE),
    lightsKeys = spec.lightsKeys,
)

/**
 * The glide trail as the keyboard draws it: its moving parts only while the
 * theme's effects play, its colours and glow always.
 */
internal val KbTheme.liveTrail: KbTrail
    get() = if (motion.themeEffects) trail else trail.still()

/**
 * The colour at the trail's head when it holds still: the last of its colours,
 * or its one colour. What a chord's straight band and a touch ring are drawn
 * in. The theme's, whatever colours the user draws the trail in.
 */
internal val KbTheme.trailHead: Color
    get() = trail.themeHead ?: trail.colors.lastOrNull() ?: gestureTrail

/** The colours a straight trail line runs through, or none for [trailHead] alone. */
internal val KbTheme.trailBandColors: List<Color>
    get() = if (trail.bandInColors) trail.colors else emptyList()

/** This theme with the glide trail in the colours the user picked for it. */
internal fun KbTheme.withTrailColor(color: GlideTrailColor): KbTheme = when (color) {
    GlideTrailColor.THEME -> this
    GlideTrailColor.RAINBOW -> copy(trail = trail.rainbow(gestureTrail))
}

/**
 * The touch bloom as the keyboard draws it: off under reduce motion and power
 * saving (which sets it), since there is no still picture of a touch. The key
 * motion picked under Appearance > Animations goes over the theme's.
 */
internal val KbTheme.liveTouchBloom: KbTouchBloom?
    get() = withOwnKeyPress(touchBloom?.takeIf { motion.themeEffects }, motion.animations)

/**
 * The font motion as the keyboard runs it: off under reduce motion and power
 * saving, like the touch bloom, and under power saving's moving-theme drop.
 * The rest axes still apply; only the moving stops.
 */
internal val KbTheme.liveFontMotion: KbFontMotion?
    get() = fontMotion?.takeIf { motion.themeEffects && !boardEffectStill }

internal fun resolveLighting(spec: KeyLightingSpec, accent: Color): KbLighting? {
    val pattern = keyLightingPatternOrNull(spec.pattern) ?: return null
    return KbLighting(
        pattern = pattern,
        target = keyLightingTargetOrNull(spec.target) ?: KeyLightingTarget.GLOW,
        color = spec.color?.let { Color(it.toInt()) } ?: accent,
        intensity = spec.intensity.coerceIn(LIGHTING_INTENSITY_RANGE),
        sizeDp = spec.sizeDp.coerceIn(LIGHTING_SIZE_RANGE),
        speed = spec.speed.coerceIn(LIGHTING_SPEED_RANGE),
        hueSpanDeg = spec.hueSpanDeg.coerceIn(LIGHTING_HUE_SPAN_RANGE),
        decayMs = spec.decayMs.coerceIn(LIGHTING_DECAY_RANGE),
        colorMode = keyLightingColorModeOrNull(spec.colorMode) ?: KeyLightingColorMode.FIXED,
        palette = spec.palette.take(MAX_LIGHTING_COLORS).map { Color(it.toInt()) },
    )
}

/**
 * A theme's frosted glass as the drawing code reads it: the surfaces that are
 * glass, the window blur it asks for, the bake it samples, and the rim and
 * grain colours already resolved against the theme. See `FrostSpec` for what
 * each field means; the ranges are enforced here so no surface has to.
 */
@Immutable
data class KbFrost(
    val windowBlur: Boolean,
    val windowBlurRadiusDp: Int,
    val fallbackOpacity: Float,
    val surfaces: Set<FrostSurface>,
    val backdropBlur: Float,
    val saturation: Float,
    val brightness: Float,
    val rim: Float,
    val rimLight: Color,
    val rimShadow: Color,
    val grain: Float,
    /** What the glass stands on when the app is not blurred behind it. */
    val backdrop: FrostBackdropSource,
    val wallpaperBand: WallpaperBand,
    /** Liquid glass: the backdrop bent at the edge; see `FrostStyle`. */
    val liquid: Boolean,
    /** The board shows its image frosted too, not only the panes; see `FrostSpec.blurBoard`. */
    val blurBoard: Boolean,
    val refraction: Float,
    val dispersion: Float,
    /** The picture shows only on the panes, the board hiding it; see `FrostSpec.cutout`. */
    val cutout: Boolean = false,
    /** What popups and menus wear over that picture instead of this; see `FrostSpec.popupGlass`. */
    val popupGlass: KbFrost? = null,
    /** The colour they lay over the board there, or null for the popup colour; see `FrostSpec.popupKey`. */
    val popupKey: Color? = null,
    /** [popupKey] only where the app behind cannot be blurred; see `FrostSpec.popupKeyUnlessBlurred`. */
    val popupKeyUnlessBlurred: Boolean = false,
    /** The keys kept off the picture on the keys, and how they look; null when every key shows it. */
    val uncut: KbUncut? = null,
    /** The keys' own picture while the picture is on them, or null for the background image; see `FrostSpec.keyPicture`. */
    val keyPicture: String? = null,
    /** The board softens under an open glass popup; see `FrostSpec.blurBehindPopups`. */
    val blurBehindPopups: Boolean = true,
) {
    fun has(surface: FrostSurface): Boolean = surface in surfaces

    /**
     * Which picture the glass samples right now — the theme's own image, the
     * wallpaper, or nothing — given whether the theme [hasImage] and whether
     * the window is [blurLive] behind the board. `AUTO` only reaches for the
     * wallpaper while no live blur is showing the app, since a backdrop
     * painted over that blur would hide the very thing the theme asked for.
     */
    fun backdropKind(hasImage: Boolean, blurLive: Boolean): BackdropKind? = when (backdrop) {
        FrostBackdropSource.NONE -> null
        FrostBackdropSource.IMAGE -> if (hasImage) BackdropKind.IMAGE else null
        FrostBackdropSource.WALLPAPER -> BackdropKind.WALLPAPER
        FrostBackdropSource.AUTO -> when {
            hasImage -> BackdropKind.IMAGE
            windowBlur && blurLive -> null
            else -> BackdropKind.WALLPAPER
        }
    }
}

/**
 * The keys that keep the theme's own look while its picture is on the others
 * (#1675; `FrostSpec.pictureKeys`), and that look: the fills, gradient and
 * glass the theme had before the picture went on its keys (`CutoutColors`).
 * Null fills are a theme cut by a build that kept nothing; such a key is its
 * class's fill made opaque.
 */
@Immutable
data class KbUncut(
    val pictureKeys: List<String>,
    val key: Color?,
    val modifierKey: Color?,
    val keyGradient: GradientSpec?,
    /** The theme's own glass, for the rim and grain; null for a theme that had none. */
    val glass: KbFrost?,
) {
    /** Whether the key named [ids], most specific first, of [surface] shows the picture. */
    fun showsPicture(ids: List<String>, surface: FrostSurface): Boolean = pictureKeyShows(pictureKeys, ids, surface)
}

/** The picture a glass theme is sampling; see [KbFrost.backdropKind]. */
enum class BackdropKind { IMAGE, WALLPAPER }

/**
 * The optional keyboard animations, each already gated on reduce motion (see
 * [KbTheme.motion]). [any] is plain "motion allowed at all" for the surfaces
 * that have no switch of their own and only follow reduce motion.
 */
@Immutable
data class KbMotion(
    /** Motion allowed at all: the inverse of [KbTheme.reduceMotion]. */
    val any: Boolean = true,
    /** Panels grow from their opener and fold back into it. */
    val panels: Boolean = true,
    /** Selection overlay and selection bar animate. */
    val selection: Boolean = true,
    /** A language switch flips the keys whose label changes. */
    val languageSwitch: Boolean = false,
    /** Autopilot's visual overlay eases between sizes. */
    val autopilot: Boolean = false,
    /** Grammar fixes and translations animate into place. Opt-in. */
    val toolResults: Boolean = false,
    /**
     * The theme's own moving looks play: the moving background and Reacts to
     * typing, key lighting and the touch bloom. Off under reduce motion unless
     * the user let them play anyway (#1129), since reduce motion is mostly
     * about the keyboard's transitions. Power saving's moving-theme drop still
     * stops them, through [KbTheme.boardEffectStill] and the nulled looks.
     */
    val themeEffects: Boolean = true,
    /**
     * The animations picked under Appearance > Animations (#1860). All off here
     * is off everywhere. Every one of them but the panels' is off until the user
     * picks it, so a pick is an answer of its own: reduce motion, the phone's
     * Remove animations and the heavy-load trim leave them playing (#1885,
     * #1894). Power saving's Drop animations is the one that stills them, in
     * the settings object (underPowerSaving).
     */
    val animations: AnimationSettings = AnimationSettings(),
) {
    companion object {
        /** Everything still. */
        val None = KbMotion(
            any = false,
            panels = false,
            selection = false,
            languageSwitch = false,
            autopilot = false,
            toolResults = false,
            themeEffects = false,
        )

        /**
         * The flags [settings] asks for, all off under reduce motion but the
         * theme's own effects, which have a switch to play through it, and the
         * animations picked by hand, which play through it whatever it is.
         * The panels keep the motion they have always had and so stay still.
         */
        fun of(settings: KeyboardSettings): KbMotion =
            if (settings.reduceMotion) {
                None.copy(
                    themeEffects = settings.accessibility.themeEffectsWithReduceMotion,
                    animations = settings.accessibility.animations,
                )
            } else {
                KbMotion(
                    any = true,
                    panels = settings.accessibility.panelMotion,
                    selection = settings.accessibility.selectionMotion,
                    languageSwitch = settings.accessibility.languageSwitchMotion,
                    autopilot = settings.layoutBehavior.autopilotAnimate,
                    toolResults = settings.accessibility.toolResultMotion,
                    animations = settings.accessibility.animations,
                )
            }
    }
}

/**
 * The resolved outline every key draws with.
 *
 * [bleedDp] is how far a leaning shape may spill into the gap around the key —
 * pass the horizontal gap where there is one, so a slanted key keeps its full
 * width; leave it at zero where the key has no gap of its own to lean into.
 * [radiusDp] is one key's own radius (`KeyOverride.cornerRadiusDp`); null
 * takes the board's.
 */
fun KbTheme.keyShape(bleedDp: Float = 0f, kind: KeyShapeKind? = null, radiusDp: Int? = null) =
    keyShapeFor(kind ?: keyShapeKind, radiusDp ?: keyRadiusDp, bleedDp)

/**
 * Whether a key at rest draws a face at all. False only when the theme's key
 * shape is [KeyShapeKind.NONE] (issue #149): the labels then sit on the bare
 * board, and a face shows only where it carries state, such as a press or a
 * latched modifier. The panel keypads follow the same rule as the key grid.
 */
val KbTheme.keysHaveFaces: Boolean get() = keyShapeKind != KeyShapeKind.NONE

/** [color] as the resting face of a panel key, or no fill when [keysHaveFaces] is false. */
fun KbTheme.keyFace(color: Color): Color = if (keysHaveFaces) color else Color.Transparent

/**
 * Label colours picked to read on the board, for keys whose faces the Key
 * borders setting took away (#356); see `ThemeSpec.bareLabels`. Kept apart
 * from [KbTheme.keyText] and [KbTheme.modifierKeyText], which the panels also
 * draw on chips and cards that still have their fills.
 */
@Immutable
data class KbBareLabels(val key: Color, val modifierKey: Color)

/** The label colour of a letter key, or of a panel key drawn with [keyFace]. */
val KbTheme.keyLabel: Color get() = bareLabels?.key ?: keyText

/** [keyLabel] for the function keys. */
val KbTheme.modifierKeyLabel: Color get() = bareLabels?.modifierKey ?: modifierKeyText

/**
 * The resolved outline every popup surface draws with — the preview bubble, the
 * long-press alternates, the language picker and the panel menus.
 */
fun KbTheme.popupShape() = keyShapeFor(popupShapeKind, popupRadiusDp)

/**
 * The resolved outline behind a toolbar tool — the toolbox launcher, every
 * pinned tool, and the two buttons on the floating panel's handle. A radius of
 * 0 still means no background at all, so the shape only shows above it.
 */
fun KbTheme.toolShape() = keyShapeFor(toolShapeKind, toolRadiusDp)

/**
 * The resolved outline behind a chip — the tool-panel buttons, the style
 * strips, the plugin buttons. Defaults to the 12dp soft rectangle every chip
 * drew before a theme could say otherwise. A circle is a pill here; see
 * [chipOutlineKind].
 */
fun KbTheme.chipShape() = keyShapeFor(chipOutlineKind(chipShapeKind), chipRadiusDp)

/**
 * The emoji search bar's fill (gap list item 28): the theme's own, else
 * [fallback], the card colour it always drew with.
 */
fun KbTheme.emojiSearchFill(fallback: Color): Color = emojiSearch ?: fallback

/** Text on the emoji search bar; [fallback] is the strip text it always used. */
fun KbTheme.emojiSearchInk(fallback: Color): Color = emojiSearchText ?: fallback

/**
 * The recently-copied chip's fill: the theme's own, else the accent tint the
 * chip always drew with. A fragment chip is an outline and asks for no fill.
 */
fun KbTheme.clipChipFill(): Color = clipChip ?: accent.copy(alpha = if (dark) 0.20f else 0.11f)

/** Text and glyphs on the recently-copied chip, and its outline's hue. */
fun KbTheme.clipChipInk(): Color = clipChipText ?: accent

/** The fill of the round buttons on a clipboard card: the theme's own, else the key colour laid on the board. */
fun KbTheme.cardButtonFill(): Color = cardButton ?: key.compositeOver(board.copy(alpha = 1f))

/**
 * The icon on those buttons: the theme's own, else [ink], the colour it has
 * by its job (the accent while pinned, the quieter text otherwise). The fill
 * is a key's and the ink is the panel's, and nothing keeps the two apart: a
 * theme with dark keys on a bright board drew black on near-black (Telegram
 * 17037). An ink that cannot be told from the fill gives way to the keys' own
 * text, and then to black or white.
 */
internal fun KbTheme.cardButtonInk(ink: Color): Color {
    cardButtonIcon?.let { return it }
    val fill = cardButtonFill().compositeOver(board.copy(alpha = 1f))
    return when {
        contrastRatio(ink.compositeOver(fill), fill) >= CardButtonMinContrast -> ink
        contrastRatio(keyText.compositeOver(fill), fill) >= CardButtonMinContrast -> keyText
        else -> maxContrastOn(fill)
    }
}

/**
 * The colour of a panel's main text, which lies on the board with no key under
 * it. It is the keys' text where that reads there. A theme with dark letters
 * on light keys over a dark board had its symbols panel drawn near-black on
 * dark red (Telegram), so an ink made for the keys gives way to the panel's
 * quieter text, and then to black or white.
 */
internal fun KbTheme.boardInk(): Color {
    val under = board.copy(alpha = 1f)
    return when {
        contrastRatio(keyText.compositeOver(under), under) >= CardButtonMinContrast -> keyText
        contrastRatio(secondaryText.compositeOver(under), under) >= CardButtonMinContrast -> secondaryText
        else -> maxContrastOn(under)
    }
}

/** The least an icon on a card's button may stand out from it. Low: only what cannot be seen is replaced. */
private const val CardButtonMinContrast = 1.8f

/**
 * The resolved outline of the list-menu popups — the language picker, the
 * clipboard and emoji menus. Unless the theme names one, it is the popup
 * shape passed through [safeContainerKind], so a slanted or circular bubble
 * never turns a menu unreadable.
 */
fun KbTheme.menuShape() = keyShapeFor(menuShapeKind, popupRadiusDp)

/**
 * The resolved outline of the panel cards and search bars, derived from the
 * chip shape under the same safety rule as [menuShape].
 */
fun KbTheme.cardShape() = keyShapeFor(cardShapeKind, chipRadiusDp)

/**
 * [elevation], or none when [kind] is an outline that cannot cast a shadow
 * without hanging the RenderThread — see [castsElevationShadow], which is
 * where the reasoning lives. Pass the shape kind the surface is drawing with,
 * not the resolved [Shape]: the decision is about the outline's geometry and a
 * Shape cannot be asked what it is.
 */
fun elevationFor(kind: KeyShapeKind, elevation: Dp): Dp =
    if (castsElevationShadow(kind)) elevation else 0.dp

/** The most a theme may lift anything. Past this a shadow reads as a blur. */
const val MAX_ELEVATION_DP = 16f

/** What every popup drew before a theme could say otherwise. */
const val DEFAULT_POPUP_ELEVATION_DP = 6f
val DEFAULT_POPUP_ELEVATION = DEFAULT_POPUP_ELEVATION_DP.dp

/**
 * Whether a key is solid enough to cast a shadow.
 *
 * A borderless theme's keys are transparent and its board shows through, so a
 * shadow would be a smudge with nothing above it. A theme with no key shape
 * draws no face at all, same reasoning.
 */
private fun keyCastsShadow(spec: ThemeSpec): Boolean =
    spec.keyShape != KeyShapeKind.NONE && ((spec.keyBackground ushr 24) and 0xFFL) > 0x20L

private fun lerpDp(a: Dp, b: Dp, t: Float): Dp = a + (b - a) * t

/**
 * The popup outline a theme asked for, as a Surface border; null draws none.
 * Every popup surface — the preview bubble, the long-press alternates, the
 * language picker, the clip and emoji menus — wears the same one.
 */
fun KbTheme.popupSurfaceBorder(): BorderStroke? =
    popupBorder?.takeIf { popupBorderWidthDp > 0f }
        ?.let { BorderStroke(popupBorderWidthDp.dp, it) }

/** [popupSurfaceBorder] as a modifier, for popup containers that are not Surfaces. */
fun Modifier.popupBorder(kb: KbTheme, shape: Shape): Modifier =
    if (kb.popupBorder != null && kb.popupBorderWidthDp > 0f) {
        border(kb.popupBorderWidthDp.dp, kb.popupBorder, shape)
    } else {
        this
    }

/** The chip outline a theme asked for, or nothing — chips default to none. */
fun Modifier.chipBorder(kb: KbTheme, shape: Shape): Modifier =
    if (kb.chipBorder != null && kb.chipBorderWidthDp > 0f) {
        border(kb.chipBorderWidthDp.dp, kb.chipBorder, shape)
    } else {
        this
    }

/**
 * The key outline a theme asked for, or nothing — so the panel keypads
 * (calculator, numpad, the handwriting and voice rails) match the key grid,
 * which draws no border at all when the keys have no shape.
 */
fun Modifier.panelKeyBorder(kb: KbTheme, shape: Shape): Modifier =
    if (kb.keysHaveFaces && kb.keyBorder != null && kb.keyBorderWidthDp > 0f) {
        border(kb.keyBorderWidthDp.dp, kb.keyBorder, shape)
    } else {
        this
    }

/** Added text and deleted text, for the AI tool's comparison view. */
internal data class DiffColors(val added: Color, val deleted: Color)

/**
 * Colours for the AI comparison, legible on this theme.
 *
 * [KbTheme] carries no add/remove pair, so these start from fixed light and
 * dark values — the same approach the grammar panel already takes for its lint
 * categories — and are then pushed until they stand out from the box they are
 * drawn on. That box can be translucent over a photo, so the background is the
 * chip composited onto the board rather than the chip alone.
 *
 * Over an arbitrary photo no colour can be guaranteed, which is exactly why the
 * spans also carry a strikethrough and an underline: the decoration is what
 * says which is which, and the colour is a help rather than the whole signal.
 */
internal fun KbTheme.diffColors(): DiffColors {
    val background = chip.compositeOver(board)
    val added = if (dark) Color(0xFF43C593) else Color(0xFF15845D)
    val deleted = if (dark) Color(0xFFF08A8A) else Color(0xFFC62828)
    return DiffColors(
        added = added.readableOn(background),
        deleted = deleted.readableOn(background),
    )
}

/** Minimum contrast ratio to aim for, the WCAG bar for ordinary text. */
private const val DIFF_MIN_CONTRAST = 4.5f

/**
 * Moves a colour towards white or black, whichever the background is further
 * from, until it is readable on it. Gives up after a bounded number of steps
 * rather than looping: on a mid-grey background nothing reaches the bar, and a
 * colour that is as far as it gets is better than a hang.
 */
private fun Color.readableOn(background: Color): Color {
    val target = if (background.luminance() > 0.5f) Color.Black else Color.White
    var candidate = this
    var step = 0
    while (contrastWith(candidate, background) < DIFF_MIN_CONTRAST && step < 10) {
        candidate = lerp(candidate, target, 0.1f)
        step++
    }
    return candidate
}

private fun contrastWith(a: Color, b: Color): Float {
    val first = a.luminance() + 0.05f
    val second = b.luminance() + 0.05f
    return if (first > second) first / second else second / first
}

val LocalKbTheme = staticCompositionLocalOf<KbTheme> {
    error("LocalKbTheme not provided")
}

/**
 * Emoji font for the keyboard's own emoji rendering (panel, row, strip);
 * null uses the system emoji font. Kept separate from the text font — a
 * display face has no emoji glyphs and vice versa.
 */
val LocalEmojiFontFamily = staticCompositionLocalOf<FontFamily?> { null }

/**
 * The face a label written in a given script is drawn in, whatever layout is
 * active. The Material typography carries the *active* layout's face, so a
 * strip of language names drawn with it changed face on every switch: each
 * chip re-measured, the strip slid, and a Bengali name sat in a Latin face
 * until it was the active one. The language switcher draws each name with
 * this instead, so every chip keeps one face, its own script's, throughout.
 *
 * Same order as the key font, minus the active layout's own face (that one
 * belongs to a single grid): the user's per-script pick, the theme's face for
 * the script, the script's Noto face; then, for the scripts that ride the
 * Latin faces, the user's key font and the theme's; then the system face, named
 * outright. Not null: a Text given no family takes the typography's, which is
 * the active layout's face again, and on a script board that face changes a
 * frame after the switch (script face alone, then chained Latin-first).
 */
/**
 * The scripts that draw in the user's English font already, so have no script
 * face to chain it in front of (see [KeyboardFonts.latinFirstFamily]).
 */
private val LATIN_FONT_SCRIPTS = setOf(ScriptId.LATIN, ScriptId.CYRILLIC, ScriptId.GREEK, ScriptId.IPA)

/**
 * The Latin font and the script face [KeyboardFonts.latinFirstFamily] chains for
 * a board in [scriptId], or null where the board draws in one face: a script
 * that rides the Latin faces, no script face, or the two being one font.
 */
private fun latinFirstIds(
    context: Context,
    settings: KeyboardSettings,
    scriptId: ScriptId,
    layoutFontId: String?,
    themeFontId: String?,
    themeScriptFontId: String?,
    unicodeMyanmar: Boolean,
): Pair<String, String>? {
    if (scriptId in LATIN_FONT_SCRIPTS) return null
    val latinId = settings.keyFontId.takeIf {
        it != KeyboardFonts.DEFAULT_ID && KeyboardFonts.family(context, it) != null
    } ?: themeFontId?.takeIf { KeyboardFonts.family(context, it) != null }
        ?: KeyboardFonts.DEFAULT_ID
    val scriptFontId = KeyboardFonts.scriptFontId(
        context,
        scriptId,
        settings.scriptFontIds[scriptId.name] ?: KeyboardFonts.DEFAULT_ID,
        layoutFontId,
        themeScriptFontId,
        unicodeMyanmar,
    ) ?: return null
    return (latinId to scriptFontId).takeIf { latinId != scriptFontId }
}

internal val LocalScriptLabelFont = staticCompositionLocalOf<(ScriptId) -> FontFamily?> { { null } }

/** A Latin-first chain ([KeyboardFonts.latinFirstFamily]) with the axes each half draws at. */
internal data class ChainSpec(
    val latinId: String,
    val scriptId: String,
    val latinAxes: Map<String, Float>,
    val scriptAxes: Map<String, Float>,
) {
    /** Blocking; a Google half is a provider round trip. */
    fun build(context: Context): FontFamily? =
        KeyboardFonts.latinFirstFamily(context, latinId, scriptId, latinAxes, scriptAxes)
}

/**
 * [chain] if it is cached or can be had now: both halves local files, a few
 * milliseconds. Null for a pair with a Google half not yet built.
 */
internal fun buildChainNow(context: Context, chain: ChainSpec): FontFamily? =
    KeyboardFonts.cachedLatinFirstFamily(chain.latinId, chain.scriptId, chain.latinAxes, chain.scriptAxes)
        ?: if (KeyboardFonts.isLocal(chain.latinId) && KeyboardFonts.isLocal(chain.scriptId)) {
            chain.build(context)
        } else {
            null
        }

/**
 * Respells an emoji for whatever [LocalEmojiFontFamily] resolves to — see
 * [EmojiShaper]. Only ever applied to text being *drawn*; what is committed to
 * the field is the catalog's own standard spelling.
 */
val LocalEmojiShaper = staticCompositionLocalOf { EmojiFontShaping.Identity }

/**
 * The family to draw [emoji] with: the chosen emoji font, or null — the system
 * font — for the ones that font cannot draw.
 *
 * Letting a font it half-covers draw an emoji is worse than not using it at
 * all: Android keeps the run in the chosen font and, finding no ligature to
 * collapse it with, draws 😶‍🌫️ as a face followed by a separate cloud. One
 * emoji in the system font's style is the better of the two.
 *
 * Pair with `LocalEmojiShaper.current.shape(emoji)` for the text itself; the
 * shaper computes both answers together and caches them.
 */
@Composable
fun emojiFamilyFor(emoji: String): FontFamily? =
    if (LocalEmojiShaper.current.drawsWithSystemFont(emoji)) null else LocalEmojiFontFamily.current

/** Every Material text style re-based onto [family]; null keeps the defaults. */
private fun typographyWith(family: FontFamily?): Typography {
    val base = Typography()
    if (family == null) return base
    // Lining figures (#1203): Merriweather and Playfair draw old-style digits
    // by default, whose 3, 4, 5, 7 and 9 drop below the line, so the number
    // row looked misaligned. A font without old-style figures ignores this.
    return typographyOf(base, family)
}

private fun typographyOf(base: Typography, family: FontFamily): Typography {
    fun androidx.compose.ui.text.TextStyle.inFamily() = copy(fontFamily = family, fontFeatureSettings = "lnum")
    return Typography(
        displayLarge = base.displayLarge.inFamily(),
        displayMedium = base.displayMedium.inFamily(),
        displaySmall = base.displaySmall.inFamily(),
        headlineLarge = base.headlineLarge.inFamily(),
        headlineMedium = base.headlineMedium.inFamily(),
        headlineSmall = base.headlineSmall.inFamily(),
        titleLarge = base.titleLarge.inFamily(),
        titleMedium = base.titleMedium.inFamily(),
        titleSmall = base.titleSmall.inFamily(),
        bodyLarge = base.bodyLarge.inFamily(),
        bodyMedium = base.bodyMedium.inFamily(),
        bodySmall = base.bodySmall.inFamily(),
        labelLarge = base.labelLarge.inFamily(),
        labelMedium = base.labelMedium.inFamily(),
        labelSmall = base.labelSmall.inFamily(),
    )
}

private fun colorOf(argb: Long): Color = Color(argb.toInt())

/** Blend of [top] at [alpha] flattened over [base] — guaranteed-contrast trick. */
private fun blendOver(top: Color, base: Color, alpha: Float): Color =
    top.copy(alpha = alpha).compositeOver(base)

/** WCAG-style contrast ratio between two (assumed opaque) colors. */
internal fun contrastRatio(a: Color, b: Color): Float {
    val la = a.luminance() + 0.05f
    val lb = b.luminance() + 0.05f
    return max(la, lb) / min(la, lb)
}

/**
 * First of [candidates] that actually reads on [background] (≥ 3:1, the
 * large-text/UI-component threshold), else plain black/white. Lets active
 * chips keep the theme's accent personality when it's legible and fall
 * back to guaranteed contrast when it isn't — accent text on an
 * accent-tinted chip was unreadable in most light themes.
 */
private fun legibleOn(background: Color, candidates: List<Color>, minRatio: Float = 3f): Color =
    candidates.firstOrNull { contrastRatio(it, background) >= minRatio }
        ?: if (background.luminance() > 0.5f) Color.Black else Color.White

/** The contrast a popup's chosen alternate keeps against its highlight. */
private const val SELECTED_GLYPH_CONTRAST = 4.5f

/**
 * The default (system) theme, derived from the Material scheme. In dark
 * mode the key/circle colors are blends of onSurface over a darkened board
 * instead of the scheme's surfaceContainer roles: dynamic dark palettes
 * often flatten those to near-identical tones, which is exactly the washed
 * out look this replaces.
 */
internal fun defaultKbTheme(
    scheme: ColorScheme,
    dark: Boolean,
    amoled: Boolean,
    settings: KeyboardSettings,
): KbTheme {
    // Newer Android versions put the lowest container of a dark wallpaper
    // palette at pure black. A board derived from that has none of the
    // wallpaper left in it, nor have the greys laid over it, and Material You
    // looked like AMOLED (#2012). The board is then the next container up, and
    // the greys take some of the accent.
    val lost = dark && !amoled && scheme.surfaceContainerLowest.luminance() < 0.001f
    val board = when {
        amoled -> Color.Black
        lost -> scheme.surfaceContainerLow
        dark -> lerp(scheme.surfaceContainerLowest, Color.Black, 0.35f)
        else -> scheme.surfaceContainerLow
    }
    val lift = if (lost) lerp(scheme.onSurface, scheme.primary, 0.5f) else scheme.onSurface
    val key = if (dark) blendOver(lift, board, 0.15f) else scheme.surfaceContainerHighest
    val modifier = if (dark) blendOver(lift, board, 0.08f) else scheme.surfaceContainerHigh
    val toolCircle = if (dark) blendOver(lift, board, 0.14f) else scheme.surfaceContainerHighest
    val popup = if (dark) blendOver(lift, board, 0.20f) else scheme.surfaceContainerHighest
    val chip = if (dark) blendOver(lift, board, 0.10f) else scheme.surfaceContainer
    // Pressed keys darken/lighten neutrally instead of flashing the accent
    // (primaryContainer) — a themed highlight on every keystroke reads as
    // noise, a grayscale shift reads as depression.
    val pressed = if (dark) blendOver(lift, board, 0.32f)
        else blendOver(scheme.onSurface, key, 0.14f)
    return KbTheme(
        dark = dark,
        board = board,
        boardGradient = null,
        // The dynamic theme has no palette of its own to spend here: both bars
        // are the board, which is exactly what null means.
        suggestionBar = null,
        toolbar = null,
        navigationBar = null,
        oneHandedPanel = Color.Transparent,
        oneHandedPanelIcon = scheme.onSurfaceVariant,
        backgroundImage = null,
        backgroundImageLandscape = null,
        backgroundImageOpacity = 1f,
        backgroundImageBlur = 0f,
        backgroundAnimated = false,
        keyShapeKind = if (settings.accessibility.bareKeys) KeyShapeKind.NONE else KeyShapeKind.ROUNDED,
        keyGradient = null,
        keyTexture = null,
        keyTextureModifier = null,
        keyTextureEnter = null,
        keyTextureSpace = null,
        keyTexturePressed = null,
        keyTextureScale = KeyTextureScale.CROP,
        keyTextureOpacity = 1f,
        keyOverrides = emptyMap(),
        decals = emptyList(),
        keyEffect = null,
        keyEffectParam = "",
        keyEffectIntensity = 1f,
        keyEffectImages = emptyList(),
        keyEffectTint = null,
        keyEffectRandomTint = false,
        keyEffectSize = 1f,
        keyEffectSpeed = 1f,
        keyEffectSpread = 1f,
        keyEffectGravity = 1f,
        keyEffectDurationMs = DEFAULT_EFFECT_DURATION_MS,
        key = key,
        keyText = scheme.onSurface,
        modifierKey = modifier,
        modifierKeyText = scheme.onSurface,
        hintText = null,
        enterKey = scheme.primary,
        enterKeyText = scheme.onPrimary,
        pressedKey = pressed,
        keyBorder = null,
        keyBorderWidthDp = 0f,
        keyElevation = 0.dp,
        keyShadow = null,
        accent = scheme.primary,
        gestureTrail = scheme.primary,
        popup = popup,
        popupText = scheme.onSurface,
        popupOnKey = null,
        popupBorder = null,
        popupBorderWidthDp = 0f,
        popupElevation = DEFAULT_POPUP_ELEVATION,
        popupSelected = scheme.primary,
        // onPrimary, not onSurface: in a dark scheme both onSurface and
        // primary are light, and the chosen alternate came out pale on pale.
        popupSelectedText = scheme.onPrimary,
        popupTexture = null,
        toolbarIcon = scheme.onSurfaceVariant,
        toolCircle = toolCircle,
        toolCircleActive = scheme.primaryContainer,
        // onPrimaryContainer, not primary: primary-on-primaryContainer is
        // tone-on-tone (blue text on light blue) and fails contrast in
        // most light palettes.
        toolCircleActiveIcon = legibleOn(
            scheme.primaryContainer,
            listOf(scheme.onPrimaryContainer, scheme.primary),
        ),
        toolBorder = null,
        toolBorderWidthDp = 0f,
        toolElevation = 0.dp,
        chip = chip,
        chipText = scheme.onSurface,
        chipActive = scheme.primaryContainer,
        chipActiveText = legibleOn(
            scheme.primaryContainer,
            listOf(scheme.onPrimaryContainer, scheme.primary),
        ),
        chipBorder = null,
        chipBorderWidthDp = 0f,
        cardElevation = 0.dp,
        suggestionText = scheme.onSurface,
        secondarySuggestionText = scheme.onSurface,
        secondarySuggestionScale = 1f,
        suggestionPill = suggestionPillFill(scheme.primary, dark, null),
        primarySuggestionPill = primarySuggestionPillFill(scheme.primary, dark, null, null),
        secondaryText = scheme.onSurfaceVariant,
        divider = scheme.outlineVariant,
        keyRadiusDp = settings.keyCornerRadiusDp,
        popupRadiusDp = settings.popup.cornerRadiusDp,
        popupShapeKind = settings.popup.shape,
        menuShapeKind = safeContainerKind(settings.popup.shape),
        popupHeightDp = settings.popup.heightDp,
        // No shape is no background, which a radius of 0 already means everywhere.
        toolRadiusDp = if (settings.toolShape == KeyShapeKind.NONE) 0 else settings.toolCircleRadiusDp,
        toolShapeKind = settings.toolShape,
        chipRadiusDp = DEFAULT_CHIP_RADIUS_DP,
        chipShapeKind = KeyShapeKind.ROUNDED,
        cardShapeKind = KeyShapeKind.ROUNDED,
        toolWidthDp = settings.toolbarBehavior.toolWidthDp,
        toolHeightDp = settings.toolbarBehavior.toolHeightDp,
        toolIconSizeDp = settings.toolbarBehavior.iconSizeDp,
        fieldButtonDp = settings.toolbarBehavior.fieldButtonDp,
        animation = ThemeAnimation.NONE,
        animationSpeed = 1f,
        reduceMotion = settings.reduceMotion,
        motion = KbMotion.of(settings),
    )
}

/** What the rounded and cut chip shapes use when a theme sets no chip radius. */
private const val DEFAULT_CHIP_RADIUS_DP = 12

/**
 * The popups' colour: the theme's own, or the board lifted toward the key
 * label.
 *
 * A light theme's keyText is dark, so a heavy blend produced a dark popup,
 * and popupText also falls back to keyText (dark), giving an unreadable
 * dark-on-dark key preview. A light theme needs a subtle lift (like the dark
 * branch) so the dark popupText stays legible.
 *
 * Over a background image it is the board at full strength, which is also
 * what lies under the picture. Picking an image makes the board colour
 * see-through, so the lift was all that was left of the popup: a faint sheet
 * with the keys' own letters showing through its own (#1631). A glass theme's
 * popups are see-through on purpose, over keys that blur behind them.
 */
private fun popupColor(spec: ThemeSpec, board: Color, keyText: Color): Color {
    spec.popupBackground?.let { return colorOf(it) }
    val pictured = spec.backgroundImage != null || spec.backgroundImageLandscape != null
    val base = if (pictured && spec.frost?.enabled != true) board.copy(alpha = 1f) else board
    return blendOver(keyText, base, if (spec.dark) 0.20f else 0.06f)
}

/**
 * [spec] resolved the way the Key borders setting wants it (#356): as it is,
 * or with only the labels on the board.
 */
internal fun borderedKbTheme(spec: ThemeSpec, settings: KeyboardSettings): KbTheme {
    if (!settings.accessibility.bareKeys || spec.keyShape == KeyShapeKind.NONE) return specKbTheme(spec, settings)
    val bare = spec.withoutKeyFaces()
    val labels = bare.bareLabels()
    return specKbTheme(bare, settings).copy(
        hintText = labels.hint?.let(::colorOf),
        bareLabels = KbBareLabels(colorOf(labels.key), colorOf(labels.modifierKey)),
    )
}

/**
 * This theme with a picture meant for its keys on the board instead, where Key
 * borders being off leaves no keys to show it. Done before the rotating photo
 * goes in, since only a photo on the board gets the tint that keeps labels
 * readable on it.
 */
private fun ThemeSpec.withPictureOffBareKeys(settings: KeyboardSettings): ThemeSpec {
    val bare = settings.accessibility.bareKeys && keyShape != KeyShapeKind.NONE
    return if (bare && pictureOnKeys) withPictureOnKeys(false) else this
}

/** Resolves a stored [ThemeSpec] into a [KbTheme], deriving nullable fields. */
private fun specKbTheme(spec: ThemeSpec, settings: KeyboardSettings): KbTheme {
    val board = colorOf(spec.boardBackground)
    val key = colorOf(spec.keyBackground)
    val keyText = colorOf(spec.keyText)
    val accent = colorOf(spec.accent)
    // Derived pressed state shifts toward the text color (a neutral
    // darken/lighten of the key), not the accent — same reasoning as the
    // default theme. Themes that want a colored press set it explicitly.
    val pressed = spec.pressedKeyBackground?.let(::colorOf) ?: lerp(key, keyText, 0.25f)
    // Board-level text: what the suggestion strip, the dividers and the panel
    // chrome draw with. A theme may invert its keys against its board (dark
    // ink on cream keys over a dark board), so the keyText fallback is
    // contrast-guarded against the board; an explicit suggestionText is
    // honoured as written.
    val stripText = spec.suggestionText?.let(::colorOf) ?: legibleOn(board, listOf(keyText))
    val secondary = stripText.copy(alpha = 0.65f)
    val toolActive = spec.toolCircleActiveBackground?.let(::colorOf) ?: pressed
    val chipActive = spec.chipActiveBackground?.let(::colorOf) ?: toolActive
    // The bubble style in force — the theme's own placement, else the
    // setting's — and its height: the theme's for that style where it sets
    // one, else the setting's own value for that style. Never the setting's
    // "current" height, which belongs to whichever style the *setting* is in;
    // a theme pinning the other placement would size its bubble by it (#87).
    val popupOnKey = popupOnKeyOrNull(spec.popupPlacement)
    val popupStyleOnKey = popupOnKey ?: settings.popup.onKey
    val popupHeightDp = (if (popupStyleOnKey) spec.popupHeightDp else spec.popupFloatingHeightDp)
        ?: settings.popup.heightFor(popupStyleOnKey)
    return KbTheme(
        dark = spec.dark,
        board = board,
        boardGradient = spec.boardGradient,
        suggestionBar = spec.suggestionBarBackground?.let(::colorOf),
        toolbar = spec.toolbarBackground?.let(::colorOf),
        navigationBar = spec.navigationBarBackground?.let(::colorOf),
        // Transparent, not the board colour: the rail sits *on* the board, and
        // painting a flat fill over it would cover a board gradient, image or
        // animation. Only a theme that asks for a fill gets one.
        oneHandedPanel = spec.oneHandedPanelBackground?.let(::colorOf) ?: Color.Transparent,
        // `secondary`, which is exactly what the rail drew through the Material
        // bridge before it had a field of its own.
        oneHandedPanelIcon = spec.oneHandedPanelIcon?.let(::colorOf) ?: secondary,
        backgroundImage = spec.backgroundImage,
        backgroundImageLandscape = spec.backgroundImageLandscape,
        backgroundImageOpacity = spec.backgroundImageOpacity,
        backgroundImageBrightness = spec.backgroundImageBrightness.coerceIn(IMAGE_BRIGHTNESS_MIN, 1f),
        backgroundImageBlur = spec.backgroundImageBlur,
        // Blur wins when a theme file claims both: playing a blurred animation
        // re-renders the effect every frame, which the editor already forbids.
        backgroundAnimated = spec.backgroundAnimated && spec.backgroundImageBlur == 0f,
        keyShapeKind = spec.keyShape,
        keyGradient = spec.keyGradient,
        keyGradientEveryKey = spec.keyGradientEveryKey,
        keyTexture = spec.keyTexture,
        keyTextureModifier = spec.keyTextureModifier,
        keyTextureEnter = spec.keyTextureEnter,
        keyTextureSpace = spec.keyTextureSpace,
        keyTexturePressed = spec.keyTexturePressed,
        keyTextureScale = keyTextureScaleOrDefault(spec.keyTextureScale),
        keyTextureOpacity = spec.keyTextureOpacity,
        keyOverrides = spec.keyOverrides,
        decals = spec.decals.take(MAX_DECALS),
        keyEffect = keyEffectKindOrNull(spec.keyEffect),
        keyEffectParam = spec.keyEffectParam.orEmpty(),
        keyEffectIntensity = spec.keyEffectIntensity,
        keyEffectImages = spec.keyEffectImages.take(MAX_EFFECT_IMAGES),
        // The tint resolves here, against this theme's own palette, so the
        // draw never has to know which mode produced the colour. GESTURE_TRAIL
        // follows the same accent fallback the trail itself uses.
        keyEffectTint = when (keyEffectColorMode(spec.keyEffectColor)) {
            KeyEffectColorMode.NATURAL, KeyEffectColorMode.RANDOM -> null
            KeyEffectColorMode.KEY_TEXT -> keyText
            KeyEffectColorMode.ACCENT -> accent
            KeyEffectColorMode.GESTURE_TRAIL -> spec.gestureTrailColor?.let(::colorOf) ?: accent
            KeyEffectColorMode.CUSTOM -> spec.keyEffectCustomColor?.let(::colorOf) ?: accent
        },
        keyEffectRandomTint = keyEffectColorMode(spec.keyEffectColor) == KeyEffectColorMode.RANDOM,
        keyEffectSize = spec.keyEffectSize.coerceIn(EFFECT_SIZE_RANGE),
        keyEffectSpeed = spec.keyEffectSpeed.coerceIn(EFFECT_SPEED_RANGE),
        keyEffectSpread = spec.keyEffectSpread.coerceIn(EFFECT_SPREAD_RANGE),
        keyEffectGravity = spec.keyEffectGravity.coerceIn(EFFECT_GRAVITY_RANGE),
        keyEffectDurationMs = spec.keyEffectDurationMs.coerceIn(EFFECT_DURATION_RANGE),
        key = key,
        keyText = keyText,
        modifierKey = colorOf(spec.modifierKeyBackground),
        modifierKeyText = spec.modifierKeyText?.let(::colorOf) ?: keyText,
        hintText = spec.hintText?.let(::colorOf),
        enterKey = colorOf(spec.enterKeyBackground),
        enterKeyText = colorOf(spec.enterKeyText),
        pressedKey = pressed,
        pressedKeyText = spec.pressedKeyText?.let(::colorOf),
        pressedModifierKeyText = spec.pressedModifierKeyText?.let(::colorOf),
        pressedEnterKeyText = spec.pressedEnterKeyText?.let(::colorOf),
        keyBorder = spec.keyBorderColor?.let(::colorOf),
        keyBorderWidthDp = spec.keyBorderWidthDp,
        // Guarded twice: a shape that cannot tessellate a shadow gets none,
        // and a key with no face or a see-through fill has nothing to lift.
        keyElevation = elevationFor(
            spec.keyShape,
            spec.keyElevationDp.coerceIn(0f, MAX_ELEVATION_DP).dp,
        ).takeIf { keyCastsShadow(spec) } ?: 0.dp,
        keyShadow = spec.keyShadowColor?.let(::colorOf),
        labelOutline = spec.keyTextOutline?.let(::colorOf),
        accent = accent,
        gestureTrail = spec.gestureTrailColor?.let(::colorOf) ?: accent,
        popup = popupColor(spec, board, keyText),
        popupText = spec.popupText?.let(::colorOf) ?: keyText,
        popupOnKey = popupOnKey,
        popupBorder = spec.popupBorderColor?.let(::colorOf),
        popupBorderWidthDp = spec.popupBorderWidthDp,
        popupElevation = (spec.popupElevationDp?.coerceIn(0f, MAX_ELEVATION_DP)?.dp
            ?: DEFAULT_POPUP_ELEVATION),
        popupSelected = spec.popupSelectedBackground?.let(::colorOf) ?: accent,
        popupSelectedText = spec.popupSelectedText?.let(::colorOf)
            // A single glyph on the highlight, so body-text contrast (4.5:1)
            // rather than the 3:1 a large label gets by with.
            ?: legibleOn(
                spec.popupSelectedBackground?.let(::colorOf) ?: accent,
                listOf(keyText),
                minRatio = SELECTED_GLYPH_CONTRAST,
            ),
        popupTexture = spec.popupTexture,
        textureSlices = spec.textureSlices,
        toolbarIcon = spec.toolbarIcon?.let(::colorOf) ?: secondary,
        toolCircle = spec.toolCircleBackground?.let(::colorOf)
            ?: blendOver(keyText, board, 0.14f),
        toolCircleActive = toolActive,
        toolCircleActiveIcon = spec.toolCircleActiveIcon?.let(::colorOf)
            ?: legibleOn(toolActive, listOf(accent, keyText)),
        toolBorder = spec.toolBorderColor?.let(::colorOf),
        toolBorderWidthDp = spec.toolBorderWidthDp,
        toolElevation = spec.toolElevationDp.coerceIn(0f, MAX_ELEVATION_DP).dp,
        chip = spec.chipBackground?.let(::colorOf) ?: colorOf(spec.modifierKeyBackground),
        chipText = spec.chipText?.let(::colorOf)
            ?: spec.modifierKeyText?.let(::colorOf) ?: keyText,
        chipActive = chipActive,
        chipActiveText = spec.chipActiveText?.let(::colorOf)
            ?: legibleOn(chipActive, listOf(accent, keyText)),
        chipBorder = spec.chipBorderColor?.let(::colorOf),
        chipBorderWidthDp = spec.chipBorderWidthDp,
        cardElevation = spec.cardElevationDp.coerceIn(0f, MAX_ELEVATION_DP).dp,
        suggestionText = stripText,
        secondarySuggestionText = spec.secondarySuggestionText?.let(::colorOf) ?: stripText,
        secondarySuggestionScale = (spec.secondarySuggestionScale ?: 1f)
            .coerceIn(SECONDARY_SUGGESTION_SCALE_RANGE),
        suggestionPill = suggestionPillFill(accent, spec.dark, spec.suggestionPillBackground?.let(::colorOf)),
        primarySuggestionPill = primarySuggestionPillFill(
            accent,
            spec.dark,
            spec.suggestionPillBackground?.let(::colorOf),
            spec.primarySuggestionPillBackground?.let(::colorOf),
        ),
        secondaryText = spec.secondaryText?.let(::colorOf) ?: secondary,
        divider = spec.dividerColor?.let(::colorOf) ?: stripText.copy(alpha = 0.25f),
        emojiSearch = spec.emojiSearchBackground?.let(::colorOf),
        emojiSearchText = spec.emojiSearchText?.let(::colorOf),
        clipChip = spec.clipboardChipBackground?.let(::colorOf),
        clipChipText = spec.clipboardChipText?.let(::colorOf),
        cardButton = spec.cardButtonBackground?.let(::colorOf),
        cardButtonIcon = spec.cardButtonIcon?.let(::colorOf),
        keyRadiusDp = spec.keyCornerRadiusDp ?: settings.keyCornerRadiusDp,
        honeycomb = spec.honeycomb,
        honeycombPointed = spec.honeycombPointed,
        honeycombPlainBottomRow = spec.honeycombPlainBottomRow,
        modifierKeyRadiusDp = spec.modifierKeyCornerRadiusDp?.coerceIn(KEY_OVERRIDE_RADIUS_RANGE),
        actionKeyRadiusDp = spec.actionKeyCornerRadiusDp?.coerceIn(KEY_OVERRIDE_RADIUS_RANGE),
        popupRadiusDp = spec.popupCornerRadiusDp ?: settings.popup.cornerRadiusDp,
        popupShapeKind = keyShapeKindOrNull(spec.popupShape) ?: settings.popup.shape,
        menuShapeKind = keyShapeKindOrNull(spec.menuShape)
            ?: safeContainerKind(keyShapeKindOrNull(spec.popupShape) ?: settings.popup.shape),
        popupHeightDp = popupHeightDp,
        toolRadiusDp = if ((toolShapeKindOrNull(spec.toolShape) ?: settings.toolShape) == KeyShapeKind.NONE) {
            0
        } else {
            spec.toolCircleRadiusDp ?: settings.toolCircleRadiusDp
        },
        toolShapeKind = toolShapeKindOrNull(spec.toolShape) ?: settings.toolShape,
        chipRadiusDp = spec.chipCornerRadiusDp ?: DEFAULT_CHIP_RADIUS_DP,
        chipShapeKind = keyShapeKindOrNull(spec.chipShape) ?: KeyShapeKind.ROUNDED,
        cardShapeKind = keyShapeKindOrNull(spec.cardShape)
            ?: safeContainerKind(keyShapeKindOrNull(spec.chipShape) ?: KeyShapeKind.ROUNDED),
        toolWidthDp = spec.toolWidthDp?.takeUnless { settings.toolbarBehavior.sizeOverTheme }
            ?: settings.toolbarBehavior.toolWidthDp,
        toolHeightDp = settings.toolbarBehavior.toolHeightDp,
        toolIconSizeDp = settings.toolbarBehavior.iconSizeDp,
        fieldButtonDp = settings.toolbarBehavior.fieldButtonDp,
        animation = spec.animation,
        animationSpeed = spec.animationSpeed,
        reduceMotion = settings.reduceMotion,
        motion = KbMotion.of(settings),
        frost = spec.frost?.let { resolveFrost(it, spec.dark) },
        material = spec.keyMaterial?.let(::resolveMaterial)?.takeUnless { it.isPlain },
        boardEffect = spec.boardEffect?.let { resolveBoardEffect(it, accent, keyText) },
        keyLighting = spec.keyLighting?.let { resolveLighting(it, accent) },
        touchBloom = spec.touchBloom?.let { resolveTouchBloom(it, accent) },
        trail = spec.glideTrail?.let(::resolveTrail) ?: KbTrail.Plain,
        fontMotion = resolveFontMotion(spec.fontMotions),
        keySkin = spec.keySkin?.bounded()?.takeIf { it.slots.isNotEmpty() || it.board != null },
    )
}

/**
 * [spec] with its ranges enforced and its rim colours chosen: the lit edge is
 * the theme's own colour or a white — brighter on a light theme, whose panes
 * are pale and need the edge to stand out — and the shadowed edge a
 * translucent black on either. Null for a frost field switched off.
 */
internal fun resolveFrost(spec: FrostSpec, dark: Boolean): KbFrost? {
    if (!spec.enabled) return null
    return KbFrost(
        windowBlur = spec.windowBlur,
        windowBlurRadiusDp = spec.windowBlurRadiusDp.coerceIn(WINDOW_BLUR_RADIUS_RANGE),
        fallbackOpacity = spec.fallbackOpacity.coerceIn(FROST_FALLBACK_OPACITY_RANGE),
        surfaces = spec.surfaceSet,
        backdropBlur = spec.backdropBlur.coerceIn(FROST_BACKDROP_BLUR_RANGE),
        saturation = spec.saturation.coerceIn(FROST_SATURATION_RANGE),
        brightness = spec.brightness.coerceIn(FROST_BRIGHTNESS_RANGE),
        rim = spec.rim.coerceIn(FROST_RIM_RANGE),
        rimLight = spec.rimColor?.let(::colorOf) ?: if (dark) Color(0xB3FFFFFF) else Color(0xE6FFFFFF),
        rimShadow = if (dark) Color(0x66000000) else Color(0x33000000),
        grain = spec.grain.coerceIn(FROST_GRAIN_RANGE),
        backdrop = spec.backdropSource,
        wallpaperBand = spec.band,
        liquid = spec.glassStyle == FrostStyle.LIQUID,
        blurBoard = spec.blurBoard,
        refraction = spec.refraction.coerceIn(FROST_REFRACTION_RANGE),
        dispersion = spec.dispersion.coerceIn(FROST_DISPERSION_RANGE),
        cutout = spec.cutout,
        // Not cut itself, so this resolves one level deep whatever a file says.
        popupGlass = spec.popupGlass?.let { resolveFrost(it.copy(cutout = false), dark) },
        popupKey = spec.popupKey?.let(::colorOf),
        popupKeyUnlessBlurred = spec.popupKeyUnlessBlurred,
        uncut = spec.pictureKeys?.takeIf { spec.cutout }?.let { keys ->
            val before = spec.beforeCutout
            KbUncut(
                pictureKeys = keys,
                key = before?.key?.let(::colorOf),
                modifierKey = before?.modifierKey?.let(::colorOf),
                keyGradient = before?.keyGradient,
                // Not cut itself, as for the popups.
                glass = before?.glass?.takeIf { it.enabled }?.let { resolveFrost(it.copy(cutout = false), dark) },
            )
        },
        keyPicture = spec.keyPicture?.takeIf { spec.cutout },
        blurBehindPopups = spec.blurBehindPopups,
    )
}

/**
 * Material scheme for M3 components inside the keyboard (tabs, buttons,
 * list bits in the panels), mapped from the resolved theme so everything
 * follows the theme's colors. Surfaces are flattened to opaque so text on
 * them stays readable even when the board itself is translucent.
 *
 * The containers are the theme's fills laid over that opaque board, not the
 * fills with their alpha dropped: a glass theme's chip is a pale tint at a
 * quarter alpha, and at full alpha it became a solid pale blue or white under
 * the white text meant for the board (every menu, the voice language one
 * first).
 */
private fun schemeFor(kb: KbTheme): ColorScheme {
    val base = if (kb.dark) darkColorScheme() else lightColorScheme()
    val opaqueBoard = kb.board.copy(alpha = 1f)
    fun onBoard(fill: Color) = fill.compositeOver(opaqueBoard)
    return base.copy(
        primary = kb.accent,
        onPrimary = kb.enterKeyText,
        primaryContainer = onBoard(kb.pressedKey),
        onPrimaryContainer = kb.keyText,
        // The selected chip's fill. Left at the baseline, every theme's undo
        // and correction chip on the strip (and every selected filter chip in
        // a panel) was Material's stock purple, green theme or not (Telegram
        // 5463).
        secondary = kb.accent,
        onSecondary = kb.enterKeyText,
        secondaryContainer = onBoard(kb.chipActive),
        onSecondaryContainer = kb.chipActiveText,
        tertiary = kb.accent,
        onTertiary = kb.enterKeyText,
        tertiaryContainer = onBoard(kb.chipActive),
        onTertiaryContainer = kb.chipActiveText,
        background = opaqueBoard,
        // suggestionText, not keyText: this is the "text on the board" role
        // (the strip, panel bodies), and a theme may invert its keys against
        // its board — dark ink on cream keys over a near-black board. keyText
        // belongs on keys, which have their own colour.
        onBackground = kb.suggestionText,
        surface = opaqueBoard,
        onSurface = kb.suggestionText,
        surfaceContainerLowest = opaqueBoard,
        surfaceContainerLow = opaqueBoard,
        surfaceContainer = onBoard(kb.chip),
        surfaceContainerHigh = onBoard(kb.modifierKey),
        surfaceContainerHighest = onBoard(kb.key),
        onSurfaceVariant = kb.secondaryText,
        outlineVariant = kb.divider,
    )
}

private fun Color.argbLong(): Long = toArgb().toLong() and 0xFFFFFFFFL

private fun GradientSpec.mapColors(f: (Color) -> Color): GradientSpec =
    copy(colors = colors.map { f(Color(it.toInt())).argbLong() })

/**
 * A single-key style's own colours put through [f]. Without this a
 * colour-vision filter corrected the whole board except the keys the theme
 * had picked out by hand — which are the keys picked out *because* they have
 * to be told apart.
 */
private fun KeyOverride.mapColors(f: (Color) -> Color): KeyOverride {
    fun map(value: Long?): Long? = value?.let { f(Color(it.toInt())).argbLong() }
    return copy(
        background = map(background),
        pressedBackground = map(pressedBackground),
        text = map(text),
        border = map(border),
        popupBackground = map(popupBackground),
        popupText = map(popupText),
        hint = map(hint),
        gradient = gradient?.mapColors(f),
        glow = map(glow),
    )
}

/** The glass's rim colours put through [f], and its popups' own colours. */
private fun KbFrost.mapColors(f: (Color) -> Color): KbFrost = copy(
    rimLight = f(rimLight),
    rimShadow = f(rimShadow),
    popupGlass = popupGlass?.mapColors(f),
    popupKey = popupKey?.let(f),
)

/** Every colour in the theme put through [f]; non-colour fields untouched. */
private fun KbTheme.mapColors(f: (Color) -> Color): KbTheme = copy(
    board = f(board),
    boardGradient = boardGradient?.mapColors(f),
    suggestionBar = suggestionBar?.let(f),
    toolbar = toolbar?.let(f),
    navigationBar = navigationBar?.let(f),
    keyGradient = keyGradient?.mapColors(f),
    key = f(key),
    keyText = f(keyText),
    modifierKey = f(modifierKey),
    modifierKeyText = f(modifierKeyText),
    hintText = hintText?.let(f),
    bareLabels = bareLabels?.let { KbBareLabels(f(it.key), f(it.modifierKey)) },
    enterKey = f(enterKey),
    enterKeyText = f(enterKeyText),
    pressedKey = f(pressedKey),
    pressedKeyText = pressedKeyText?.let(f),
    pressedModifierKeyText = pressedModifierKeyText?.let(f),
    pressedEnterKeyText = pressedEnterKeyText?.let(f),
    keyBorder = keyBorder?.let(f),
    accent = f(accent),
    gestureTrail = f(gestureTrail),
    popup = f(popup),
    popupText = f(popupText),
    popupBorder = popupBorder?.let(f),
    toolbarIcon = f(toolbarIcon),
    toolCircle = f(toolCircle),
    toolCircleActive = f(toolCircleActive),
    toolCircleActiveIcon = f(toolCircleActiveIcon),
    chip = f(chip),
    chipText = f(chipText),
    chipActive = f(chipActive),
    chipActiveText = f(chipActiveText),
    chipBorder = chipBorder?.let(f),
    suggestionText = f(suggestionText),
    secondarySuggestionText = f(secondarySuggestionText),
    suggestionPill = f(suggestionPill),
    primarySuggestionPill = f(primarySuggestionPill),
    secondaryText = f(secondaryText),
    divider = f(divider),
    emojiSearch = emojiSearch?.let(f),
    emojiSearchText = emojiSearchText?.let(f),
    clipChip = clipChip?.let(f),
    clipChipText = clipChipText?.let(f),
    cardButton = cardButton?.let(f),
    cardButtonIcon = cardButtonIcon?.let(f),
    keyOverrides = if (keyOverrides.isEmpty()) {
        keyOverrides
    } else {
        keyOverrides.mapValues { (_, override) -> override.mapColors(f) }
    },
    frost = frost?.mapColors(f),
    material = material?.copy(
        edgeColor = material.edgeColor?.let { f(Color(it.toInt())).argbLong() },
        labelColor = material.labelColor?.let { f(Color(it.toInt())).argbLong() },
    ),
    boardEffect = boardEffect?.copy(colors = boardEffect.colors.map(f)),
    keyLighting = keyLighting?.copy(color = f(keyLighting.color), palette = keyLighting.palette.map(f)),
    touchBloom = touchBloom?.copy(color = f(touchBloom.color)),
    trail = if (trail.colors.isEmpty()) {
        trail
    } else {
        trail.copy(colors = trail.colors.map(f), themeHead = trail.themeHead?.let(f))
    },
)

/** Near-black or near-white, whichever reads on [background]. */
internal fun maxContrastOn(background: Color): Color =
    if (background.luminance() > 0.45f) Color(0xFF000000) else Color(0xFFFFFFFF)

/**
 * Applies the accessibility settings that are palette-level: colour-vision
 * correction, forced contrast and key outlines. Doing it here — after the
 * theme (default or stored) has fully resolved — means every drawing site
 * downstream reads the adjusted values through [LocalKbTheme] without
 * knowing accessibility exists, and it works identically for built-in,
 * custom and dynamic-colour themes.
 */
internal fun KbTheme.accessibilityAdjusted(settings: KeyboardSettings): KbTheme {
    // Correction runs first so the contrast pass gets the last word: after
    // daltonization shifts hues, the text/background relationship is what
    // matters and it must not be re-broken.
    var kb = if (settings.accessibility.colorVision == ColorVisionFilter.NONE) {
        this
    } else {
        mapColors { ColorVision.correct(it, settings.accessibility.colorVision) }
    }

    if (settings.accessibility.highContrast) {
        // Push the board away from the keys as well as fixing the text: a
        // high-contrast palette that only touches labels still leaves the
        // key *shapes* indistinct, which is the harder problem for low vision.
        val board = if (kb.dark) Color(0xFF000000) else Color(0xFFFFFFFF)
        val key = if (kb.dark) Color(0xFF2A2A2A) else Color(0xFFEDEDED)
        val modifier = if (kb.dark) Color(0xFF141414) else Color(0xFFD2D2D2)
        kb = kb.copy(
            board = board,
            // Gradients, images and motion all fight legibility — drop them.
            boardGradient = null,
            // Both bar fills go with them: the strip's own text is recoloured
            // against the board just below, so a bar painted in the theme's
            // colour would be the one surface that contrast pass never saw.
            suggestionBar = null,
            toolbar = null,
            navigationBar = null,
            keyGradient = null,
            backgroundImage = null,
            backgroundImageLandscape = null,
            backgroundAnimated = false,
            keyTexture = null,
            keyTextureModifier = null,
            keyTextureEnter = null,
            keyTextureSpace = null,
            keyTexturePressed = null,
            popupTexture = null,
            keyOverrides = emptyMap(),
            decals = emptyList(),
            keyEffect = null,
            animation = ThemeAnimation.NONE,
            // Glass is see-through by definition; the high-contrast board is not.
            frost = null,
            // Grain, glow and motion behind or across the keys are exactly
            // what this mode is there to take away.
            material = null,
            boardEffect = null,
            keyLighting = null,
            touchBloom = null,
            // The one colour the trail always had, which the contrast pass
            // left alone; a glide still lights nothing, the lighting being gone.
            trail = KbTrail.Plain,
            fontMotion = null,
            keySkin = null,
            key = key,
            modifierKey = modifier,
            keyText = maxContrastOn(key),
            modifierKeyText = maxContrastOn(modifier),
            // As legible as the label it sits beside. A theme's own hint hue
            // was picked against faces this mode has just repainted, and the
            // label faded to half, the fallback everywhere else, is the one
            // thing on the key a low-vision reader cannot make out (#493).
            hintText = maxContrastOn(key),
            enterKeyText = maxContrastOn(kb.enterKey),
            // Picked against the theme's pressed faces, which this mode repaints.
            pressedKeyText = null,
            pressedModifierKeyText = null,
            pressedEnterKeyText = null,
            popupText = maxContrastOn(kb.popup),
            chipText = maxContrastOn(kb.chip),
            chipActiveText = maxContrastOn(kb.chipActive),
            suggestionText = maxContrastOn(board),
            secondarySuggestionText = maxContrastOn(board),
            toolbarIcon = maxContrastOn(board),
            secondaryText = maxContrastOn(board).copy(alpha = 0.75f),
            divider = maxContrastOn(board).copy(alpha = 0.4f),
            // Back to the chip and strip colours this mode has just made legible.
            emojiSearch = null,
            emojiSearchText = null,
            clipChip = null,
            clipChipText = null,
            cardButton = null,
            cardButtonIcon = null,
        )
    }

    // Power saving's moving-theme drop (#1160): everything a theme redraws
    // per frame stops, and everything it paints once stays. The animated
    // background shows its first frame as a plain image, the board effect
    // holds one frame, and the effects that exist only as motion (lighting,
    // the touch bloom, press particles, the trail's sparkles, rings and
    // flowing colours, the colour cycle) go.
    if (!settings.accessibility.themeMotion) {
        kb = kb.copy(
            backgroundAnimated = false,
            animation = ThemeAnimation.NONE,
            keyEffect = null,
            keyLighting = null,
            touchBloom = null,
            trail = kb.trail.still(),
            fontMotion = null,
            boardEffectStill = true,
        )
    }

    // Both settings are there to make the key edges easy to see, and a theme with
    // no key shape has no edges to show. While either is on, its keys come back
    // as plain rounded ones, the way high contrast drops a texture or a gradient.
    if (kb.keyShapeKind == KeyShapeKind.NONE &&
        (settings.accessibility.highContrast || settings.accessibility.keyOutlines)
    ) {
        kb = kb.copy(keyShapeKind = KeyShapeKind.ROUNDED)
    }

    if (settings.accessibility.keyOutlines) {
        val alpha = if (settings.accessibility.highContrast) 0.9f else 0.45f
        // Only where the theme has drawn no outline of its own: a theme that
        // carries a border has already answered this question, for the keys and
        // for the tools separately.
        if (kb.keyBorderWidthDp <= 0f) {
            kb = kb.copy(
                keyBorder = maxContrastOn(kb.key).copy(alpha = alpha),
                keyBorderWidthDp = 1.5f,
            )
        }
        if (kb.toolBorderWidthDp <= 0f && kb.toolRadiusDp > 0) {
            kb = kb.copy(
                toolBorder = maxContrastOn(kb.toolCircle).copy(alpha = alpha),
                toolBorderWidthDp = 1.5f,
            )
        }
    }
    return kb
}

/**
 * Which half of the auto-theme pair is due right now, kept current while the
 * keyboard is on screen.
 *
 * The system trigger needs no clock — `isSystemInDarkTheme()` recomposes on its
 * own when the setting flips. The other two are answers about *the time*, so
 * they are re-asked once a minute: a keyboard is on screen in bursts, and a
 * board that changed theme only on the next open would sit in yesterday's
 * colours through the whole message being typed at sunset.
 *
 * The sun times are computed once per day per location rather than per tick —
 * they only change when the date does.
 */
@Composable
internal fun rememberAutoThemeDarkSlot(settings: KeyboardSettings, systemDark: Boolean): Boolean {
    val auto = settings.autoTheme
    if (!auto.enabled || auto.trigger == AutoThemeTrigger.SYSTEM) return systemDark

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val minutesOfDay by produceState(currentMinutesOfDay(), auto.trigger, lifecycle) {
        // Only while the window is shown, so a hidden keyboard is not woken
        // every minute. Each show starts with the minute it is then: a wait
        // carried over a hide would not have counted the phone's sleep.
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                value = currentMinutesOfDay()
                // Land just after the next whole minute rather than every 60s from
                // whenever this started, so a switchover happens on the minute.
                delay(60_000L - System.currentTimeMillis() % 60_000L + 500L)
            }
        }
    }
    val sun = if (auto.trigger == AutoThemeTrigger.SUN) {
        val latitude = settings.weather.latitude
        val longitude = settings.weather.longitude
        // Recomputed when the day rolls over, which minutesOfDay wrapping to a
        // small number is the visible sign of.
        remember(latitude, longitude, minutesOfDay / 60) {
            if (latitude == null || longitude == null) {
                null
            } else {
                SolarCalculator.forDate(
                    latitude.toDouble(),
                    longitude.toDouble(),
                    System.currentTimeMillis(),
                )
            }
        }
    } else {
        null
    }
    return auto.usesDarkSlot(systemDark, minutesOfDay, sun)
}

private fun currentMinutesOfDay(): Int {
    val calendar = java.util.Calendar.getInstance()
    return calendar.get(java.util.Calendar.HOUR_OF_DAY) * 60 + calendar.get(java.util.Calendar.MINUTE)
}

/**
 * Resolves the selected theme and provides [LocalKbTheme] plus a matching
 * MaterialTheme to [content]. The default theme follows the theme mode
 * (system/light/dark/AMOLED) and dynamic color like before; stored themes
 * are fixed palettes.
 */
@Composable
fun KeyboardThemeProvider(
    settings: KeyboardSettings,
    rotationStates: Map<String, RotationState> = emptyMap(),
    /**
     * The face the layout on screen asked for (`LayoutAppearance.fontId`), which
     * sits between the user's per-script pick and the theme's — see
     * [KeyboardFonts.scriptFamily] for the order and why. Null, the default, is
     * every shipped layout, and is also what the callers that have no layout in
     * hand (the layout editor's own preview picks its own) pass.
     */
    layoutFontId: String? = null,
    /**
     * The colours of the app being typed into ([AppColors]), which the theme
     * wears when [KeyboardSettings.appColors] says so. Null, the default, is
     * every caller but the keyboard itself: a preview in the settings app shows
     * the theme as it is.
     */
    appColors: AppColorSample? = null,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val systemDark = isSystemInDarkTheme()
    // Auto-theme, when on, picks the id from whichever half of its pair is
    // currently due and ignores the manually-selected keyboardThemeId (the
    // theme tool is read-only while it's active). Off, the selected id wins.
    // Resolution lives in effectiveThemeId/activeThemeSpec so the settings
    // overlay (applyThemeOverrides) can never pick a different spec.
    val auto = settings.autoTheme
    val darkSlot = rememberAutoThemeDarkSlot(settings, systemDark)
    val effectiveId = settings.effectiveThemeId(darkSlot)
    // Everything below is a pure function of the keys listed here, and all of
    // it is expensive enough to matter: dynamicDark/LightColorScheme reads
    // forty system colours out of resources, and the two builders derive a
    // full palette (contrast blends included) from them. This composable
    // recomposes on every keystroke — the content lambda closes over the ui
    // state — so without the memo the whole palette was rebuilt per letter
    // typed. `configuration` is a key so a wallpaper or ui-mode change, which
    // is what moves the dynamic palette underneath us, still re-resolves it.
    val configuration = LocalConfiguration.current
    // Growing a palette from one colour is a few hundred colour conversions,
    // so it is remembered on its own: only the app and the app colour settings
    // move it, not every settings emission the resolve below re-runs for.
    val appPalette = remember(settings.appColors, appColors) {
        settings.appColors.paletteFor(appColors)
    }
    val resolved = remember(
        settings, systemDark, darkSlot, rotationStates, context, configuration, appPalette,
    ) {
        // A theme that follows the wallpaper is moved onto it here, on the way
        // to the screen, the same way the rotating photo is laid over below:
        // the stored theme keeps its own colours, so turning the switch off
        // gives them back. `configuration` in the keys is what re-runs this
        // when the wallpaper changes (issue #357).
        //
        // The app's colours take the wallpaper's place the same way, for the
        // themes the scope covers: the ones that follow the wallpaper already
        // (and Default, below), or every theme.
        // The theme's own rule sheet is laid over it first, so the colours it
        // sets follow the wallpaper or the app like any other.
        val spec = settings.activeThemeSpec(darkSlot)?.withRuleSheet()?.let { stored ->
            when {
                appPalette != null &&
                    (stored.followWallpaper || settings.appColors.scope == AppColorScope.ALL) ->
                    stored.recoloredBy(appPalette)
                stored.followWallpaper -> stored.followingWallpaper(deviceWallpaperPalette(context))
                else -> stored
            }
        }
        if (spec == null) {
            // Under auto-theme the chosen slot decides light vs dark directly;
            // otherwise the theme mode does.
            val dark = if (auto.enabled) darkSlot else when (settings.themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.LIGHT -> false
                ThemeMode.DARK, ThemeMode.AMOLED -> true
            }
            // AMOLED is a dark-only variant; gating on `dark` keeps a light slot
            // (or Light mode) from turning the board black.
            val amoled = dark && settings.themeMode == ThemeMode.AMOLED
            val supportsDynamic =
                settings.dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
            val scheme = when {
                // Default is the theme that takes its colours from outside by
                // definition, so it wears the app's in either scope.
                appPalette != null -> appPalette.roles.colorScheme(dark)
                supportsDynamic && dark -> dynamicDarkColorScheme(context)
                supportsDynamic -> dynamicLightColorScheme(context)
                dark -> darkColorScheme()
                else -> lightColorScheme()
            }
            defaultKbTheme(scheme, dark, amoled = amoled, settings)
        } else {
            // The rotating photo is laid over the theme here, on the way to the
            // screen, rather than written into the stored theme. That is what
            // keeps a rotation from rewriting something the user made -- and it
            // is also what lets a built-in theme rotate, since a built-in has
            // nowhere of its own to keep an image.
            val shown =
                if (settings.photoBackground.rotates(effectiveId, settings.keyboardThemeId)) {
                    spec.withPictureOffBareKeys(settings).withRotation(rotationStates[effectiveId], settings.photoBackground)
                } else {
                    spec
                }
            borderedKbTheme(shown, settings)
        }.withTrailColor(settings.gesture.trailColor).accessibilityAdjusted(settings)
    }
    val kb = animatedKbTheme(resolved)
    // The chosen font rides in through the Material typography, so every
    // Text on the keyboard — key labels, suggestions, panels — follows it
    // without per-call plumbing. Emojis get their own family via
    // LocalEmojiFontFamily at the few places emojis are drawn.
    // Per-script font: every non-Latin script draws with the face the user
    // picked for it, or its dedicated Noto face, so its glyphs stay correct even
    // when the key font is a Latin-only display face. Latin (and Cyrillic/Greek,
    // which ride the Latin faces) use the user's key font. Bengali is no
    // different from the rest. Its faces also carry Latin glyphs, but the Latin
    // on such a board (Avro's romanized keys, an English suggestion) still comes
    // from the English font, chained in front below.
    val scriptId = settings.script.id
    // A theme may carry its own key font, by id. It sits below both the
    // per-script face and the user's own English pick: script correctness still
    // beats the theme's display face, a font the user chose beats a font a skin
    // shipped with, and an id the device has no font for (the font is its own
    // addon, which the user may not have installed) resolves to null in
    // KeyboardFonts.family and falls through to the system face.
    // A theme may also name a face per script, which does beat the automatic
    // Noto one — a pixel theme with a pixel Bengali font asked for those glyphs,
    // it is not a Latin-only display face about to blank the board. The user's
    // own per-script pick still wins over both.
    // A *layout* may carry a face too (layoutFontId), and it goes above the
    // theme's: a theme is a skin over the whole keyboard, a layout is one grid
    // whose author picked type for the labels on it.
    val themeFontId = remember(settings, darkSlot) {
        settings.activeThemeSpec(darkSlot)?.fontId
    }
    val themeScriptFontId = remember(settings, darkSlot, scriptId) {
        settings.activeThemeSpec(darkSlot)?.scriptFontIds?.get(scriptId.name)
    }
    // A layout's own face may still be on its way ([LayoutFonts]): when it
    // lands the id is the same, so this is what tells the face to resolve again.
    val layoutFontsInstalled by LayoutFonts.installs.collectAsState()
    // Burmese's Unicode key font: Myanmar in the keyboard's own Noto face, for
    // a phone whose Myanmar font is a Zawgyi one.
    val unicodeMyanmar = settings.suggestionStrip.burmeseUnicodeKeysOn
    // The font that wins, by id: the script's face where the board has one,
    // else the Latin side — the user's own pick, then the layout's face, then
    // the theme's. Only a deliberate pick counts: "default" is the absence of
    // one and lets the layout and theme speak. The user's face used to sit last
    // there, so any theme or layout carrying a font silently overruled the
    // English font setting while the per-script ones kept winning (#561).
    // An id rather than a family, because a variable font's axes are looked up
    // for the font that actually draws ([boardFontAxes]).
    val boardPick = remember(
        scriptId,
        layoutFontId,
        layoutFontsInstalled,
        themeFontId,
        themeScriptFontId,
        settings.keyFontId,
        settings.scriptFontIds,
        settings.customFontName,
        settings.customScriptFontNames,
        unicodeMyanmar,
    ) {
        boardFontPick(context, settings, scriptId, layoutFontId, themeFontId, themeScriptFontId, unicodeMyanmar)
    }
    // The theme the font axes come from: its own, and its per-script ones.
    val fontTheme = remember(settings, darkSlot) { settings.activeThemeSpec(darkSlot) }
    // The long-press highlight's shape, from the same theme; see [LocalPopupHighlight].
    val popupHighlight = remember(fontTheme) { popupHighlightOf(fontTheme) }
    // And the held key's shape and highlight; see [LocalPressedKey].
    val pressedKey = remember(fontTheme) { pressedKeyOf(fontTheme) }
    val axesOf: (String, Boolean, FontRole) -> Map<String, Float> = remember(settings.fontAxes, fontTheme, scriptId) {
        { id, latinSide, role -> boardFontAxes(settings, fontTheme, scriptId, id, latinSide, role) }
    }
    val keyAxes = remember(boardPick, axesOf) { axesOf(boardPick.id, boardPick.latinSide, FontRole.KEYS) }
    val keyFontFamily = remember(boardPick, keyAxes) {
        KeyboardFonts.family(context, boardPick.id, keyAxes)
    }
    // A non-Latin board draws in its script's face, and a FontFamily never
    // looks for a glyph in another font, so every Latin character on it — an
    // English suggestion, a copied word in the clipboard chip — lost the user's
    // English font (#591). Where there is both a Latin pick (the user's, else
    // the theme's, else the system's own Latin font) and a script face, the two
    // are chained per glyph instead, Latin first. System default counts too: a
    // ROM or font app may have replaced the system's Latin font, and an Avro
    // board drew its keys in the Bengali face's Latin instead (#670). Below
    // Android 10 (12 for the system font), the script face alone.
    val latinFirstIds = remember(
        scriptId,
        layoutFontId,
        layoutFontsInstalled,
        themeFontId,
        themeScriptFontId,
        settings.keyFontId,
        settings.scriptFontIds,
        settings.customFontName,
        settings.customScriptFontNames,
        unicodeMyanmar,
    ) {
        latinFirstIds(context, settings, scriptId, layoutFontId, themeFontId, themeScriptFontId, unicodeMyanmar)
    }
    // The same pair for every other enabled layout, built ahead off the main
    // thread. Bengali's face is a Google one, a provider round trip: built on
    // the switch itself, the first Avro board of a process drew its Latin keys
    // in the Bengali face's Latin for a third of a second, then jumped.
    LaunchedEffect(
        settings.enabledLayoutIds,
        settings.customLayouts,
        themeFontId,
        settings.fontAxes,
        settings.keyFontId,
        settings.scriptFontIds,
        settings.customFontName,
        settings.customScriptFontNames,
        darkSlot,
        unicodeMyanmar,
    ) {
        val themeSpec = settings.activeThemeSpec(darkSlot)
        withContext(Dispatchers.IO) {
            for (id in settings.enabledLayoutIds) {
                val layout = resolveLayout(settings.customLayouts, id)
                val script = layout.language().script
                val (latinId, scriptFontId) = latinFirstIds(
                    context,
                    settings,
                    script,
                    layout.appearance?.fontId,
                    themeFontId,
                    themeSpec?.scriptFontIds?.get(script.name),
                    unicodeMyanmar,
                ) ?: continue
                KeyboardFonts.latinFirstFamily(
                    context,
                    latinId,
                    scriptFontId,
                    boardFontAxes(settings, themeSpec, script, latinId, true, FontRole.KEYS),
                    boardFontAxes(settings, themeSpec, script, scriptFontId, false, FontRole.KEYS),
                )
            }
        }
    }
    // Settled in the very composition that switched the board whenever it can
    // be: one frame in the script face alone, then the chain, made every Latin
    // label jump on a switch to Avro. Built from local files that takes a few
    // milliseconds, once per process. A Google face is a provider round trip,
    // so that pair alone is built off the main thread and lands a frame late.
    // The pair with the axes each half draws at, per place on the board. The
    // Latin half takes the Latin side's axes, the script half its own.
    val chains = remember(latinFirstIds, axesOf) {
        latinFirstIds?.let { (latinId, scriptFontId) ->
            FontRole.entries.associateWith { role ->
                ChainSpec(latinId, scriptFontId, axesOf(latinId, true, role), axesOf(scriptFontId, false, role))
            }
        }
    }
    val keyChain = chains?.get(FontRole.KEYS)
    val chainNow = remember(keyChain) { keyChain?.let { buildChainNow(context, it) } }
    // Keyed by the pair it was built for: produceState keeps its last value
    // until the effect runs, and a chain for the previous board must not draw
    // a frame of this one.
    val chainLate by produceState<Pair<ChainSpec, FontFamily?>?>(null, keyChain) {
        val chain = keyChain ?: return@produceState
        if (chainNow != null) return@produceState
        value = chain to withContext(Dispatchers.IO) { chain.build(context) }
    }
    val chainedFontFamily = chainNow ?: chainLate?.takeIf { it.first == keyChain }?.second
    val boardFontFamily = chainedFontFamily ?: keyFontFamily
    // The hints', the strip's and the bubbles' faces, where their axes were
    // pulled apart from the keys'; null follows the typography. A chained
    // board's Google half is a provider round trip, so those are built off the
    // main thread and arrive a frame late; every other face is local or a
    // Compose download, and is had here.
    val roleFamilies by produceState<Map<FontRole, FontFamily?>>(emptyMap(), boardPick, chains, axesOf) {
        val out = HashMap<FontRole, FontFamily?>()
        for (role in listOf(FontRole.HINTS, FontRole.STRIP, FontRole.POPUP)) {
            val chain = chains?.get(role)
            out[role] = if (chain != null) {
                if (chain == keyChain) null else withContext(Dispatchers.IO) { chain.build(context) }
            } else {
                val axes = axesOf(boardPick.id, boardPick.latinSide, role)
                if (axes == keyAxes) null else KeyboardFonts.family(context, boardPick.id, axes)
            }
        }
        value = out
    }
    val boardFonts = remember(boardPick, keyAxes, keyChain, roleFamilies, chainedFontFamily != null) {
        val labelId = keyChain?.latinId ?: boardPick.id
        val variations = KeyboardFonts.variations(context, labelId)
            ?: keyChain?.let { KeyboardFonts.variations(context, it.scriptId) }
        if (variations == null && roleFamilies.values.all { it == null }) {
            BoardFonts.None
        } else {
            val build: (Map<String, Float>) -> FontFamily? = if (keyChain != null && chainedFontFamily != null) {
                { axes -> buildChainNow(context, keyChain.copy(latinAxes = axes, scriptAxes = keyChain.scriptAxes + axes)) }
            } else {
                { axes -> KeyboardFonts.family(context, boardPick.id, axes) }
            }
            BoardFonts(
                hint = roleFamilies[FontRole.HINTS],
                strip = roleFamilies[FontRole.STRIP],
                popup = roleFamilies[FontRole.POPUP],
                variations = variations,
                keyAxes = variations?.clamp(keyChain?.latinAxes ?: keyAxes).orEmpty(),
                build = build,
            )
        }
    }
    // See [LocalScriptLabelFont]. Resolved per script on first ask, then kept
    // for as long as the font settings and the theme stay what they are.
    val themeScriptFonts = remember(settings, darkSlot) {
        settings.activeThemeSpec(darkSlot)?.scriptFontIds.orEmpty()
    }
    val scriptLabelFont = remember(
        themeFontId,
        themeScriptFonts,
        settings.fontAxes,
        axesOf,
        settings.keyFontId,
        settings.scriptFontIds,
        settings.customFontName,
        settings.customScriptFontNames,
        unicodeMyanmar,
        layoutFontsInstalled,
    ) {
        val latin by lazy {
            settings.keyFontId.takeIf { it != KeyboardFonts.DEFAULT_ID }
                ?.let { KeyboardFonts.family(context, it, settings.axesFor(it)?.keys.orEmpty()) }
                ?: themeFontId?.let { KeyboardFonts.family(context, it, axesOf(it, true, FontRole.KEYS)) }
        }
        val resolved = HashMap<ScriptId, FontFamily?>()
        val resolve: (ScriptId) -> FontFamily? = { script ->
            if (script in resolved) {
                resolved[script]
            } else {
                (
                    KeyboardFonts.scriptFamily(
                        context,
                        script,
                        settings.scriptFontIds[script.name] ?: KeyboardFonts.DEFAULT_ID,
                        null,
                        themeScriptFonts[script.name],
                        unicodeMyanmar,
                        axesOf = { id -> settings.axesFor(id)?.keys.orEmpty() },
                    ) ?: latin ?: FontFamily.Default
                ).also { resolved[script] = it }
            }
        }
        resolve
    }
    val emojiFontFamily = remember(settings.emojiFont, settings.emojiFontInstalled.installedId) {
        KeyboardFonts.emojiFamily(
            context,
            settings.emojiFont,
            settings.emojiFontInstalled.installedId,
        )
    }
    // Built from the font file, not the FontFamily: the decision is made by
    // reading the font's own cmap and GSUB tables. Identity for the system
    // font, so the default keyboard pays nothing for this, and the tables of a
    // chosen font are only read when an emoji is first drawn.
    val emojiShaper = remember(settings.emojiFont, settings.emojiFontInstalled.installedId) {
        EmojiFontShaping.forFontFile(
            KeyboardFonts.emojiFontFile(
                context,
                settings.emojiFont,
                settings.emojiFontInstalled.installedId,
            ),
        )
    }
    MaterialTheme(
        // Two whole ColorSchemes per call (the Material base, then the copy
        // with this theme's colours over it) — remembered for the same reason
        // the palette above is, since `kb` only moves on a theme change.
        colorScheme = remember(kb) { schemeFor(kb) },
        typography = remember(boardFontFamily) { typographyWith(boardFontFamily) },
    ) {
        CompositionLocalProvider(
            LocalKbTheme provides kb,
            LocalKeyTextures provides rememberKeyTextures(kb),
            // The glass backdrop, filled by the board once it knows its image
            // and size; the surfaces sample it through this one holder.
            LocalFrostBackdrop provides remember { FrostBackdrop() },
            // Open glass popups, which soften the board under them.
            LocalPopupBackdrop provides remember { PopupBackdrop() },
            LocalEmojiFontFamily provides emojiFontFamily,
            LocalEmojiShaper provides emojiShaper,
            LocalScriptLabelFont provides scriptLabelFont,
            LocalBoardFonts provides boardFonts,
            LocalPopupHighlight provides popupHighlight,
            LocalPressedKey provides pressedKey,
            content = content,
        )
    }
}

/** How long a theme switch eases from the old palette to the new one. */
private const val THEME_TRANSITION_MS = 320

/**
 * Crossfades whole themes: whenever the resolved [target] changes while the
 * keyboard is composed — the user tapping a theme, or the AI theme tool
 * swapping one in — every colour, gradient and radius eases from what was on
 * screen to the new values instead of snapping. The first composition and
 * reduce-motion return [target] outright, so opening the keyboard and
 * accessibility users see no fade.
 *
 * An interrupted switch (tapping a second theme mid-fade) restarts from the
 * currently blended colours, so rapid taps stay smooth instead of jumping
 * back to a stale endpoint.
 */
@Composable
fun animatedKbTheme(target: KbTheme): KbTheme {
    val progress = remember { Animatable(1f) }
    var from by remember { mutableStateOf(target) }
    var to by remember { mutableStateOf(target) }
    LaunchedEffect(target) {
        if (target == to) return@LaunchedEffect
        if (target.reduceMotion) {
            // Accessibility: jump straight to the new theme, no crossfade.
            from = target
            to = target
            progress.snapTo(1f)
            return@LaunchedEffect
        }
        // Snapshot what is on screen now so an interrupted fade continues from
        // the blend rather than from the previous target.
        from = lerpKbTheme(from, to, progress.value)
        to = target
        progress.snapTo(0f)
        progress.animateTo(1f, tween(THEME_TRANSITION_MS, easing = FastOutSlowInEasing))
    }
    val p = progress.value
    return if (p >= 1f || from == to) to else lerpKbTheme(from, to, p)
}

private fun lerpF(a: Float, b: Float, t: Float): Float = a + (b - a) * t

private fun lerpI(a: Int, b: Int, t: Float): Int = Math.round(a + (b - a) * t)

/** Blend two ARGB longs (theme's storage form) through [Color] space. */
private fun lerpLong(a: Long, b: Long, t: Float): Long =
    lerp(Color(a.toInt()), Color(b.toInt()), t).toArgb().toLong() and 0xFFFFFFFFL

private fun Color.toArgbLong(): Long = toArgb().toLong() and 0xFFFFFFFFL

/**
 * Two optional colours whose null means "the fallback", not "nothing": both
 * set blend, and otherwise the side that holds at [t] wins, since a fallback
 * is a colour this function cannot see.
 */
private fun lerpOptional(a: Color?, b: Color?, t: Float): Color? =
    if (a != null && b != null) lerp(a, b, t) else if (t >= 0.5f) b else a

private fun lerpColorOrNull(a: Color?, b: Color?, t: Float): Color? {
    // A null border means "no outline"; fade it in/out via a transparent stand-in.
    // Either elvis falling all the way through means both sides were absent.
    val from = a ?: b?.copy(alpha = 0f) ?: return null
    val to = b ?: a?.copy(alpha = 0f) ?: return null
    return lerp(from, to, t)
}

/**
 * Interpolate two gradients. Same type and stop count blend stop-for-stop; a
 * missing gradient is promoted to a flat gradient of its side's solid colour
 * ([aSolid]/[bSolid]) so a solid⇆gradient switch still eases. Mismatched
 * shapes (different type or stop count) can't blend, so they flip at the
 * midpoint.
 */
private fun lerpGradient(
    a: GradientSpec?,
    b: GradientSpec?,
    t: Float,
    aSolid: Color,
    bSolid: Color,
): GradientSpec? {
    if (a == null && b == null) return null
    if (a != null && b != null && (a.type != b.type || a.colors.size != b.colors.size)) {
        return if (t >= 0.5f) b else a
    }
    val shape = a ?: b ?: return null
    val flatSolid = (if (a == null) aSolid else bSolid).toArgbLong()
    val flat = List(shape.colors.size) { flatSolid }
    val fromColors = a?.colors ?: flat
    val toColors = b?.colors ?: flat
    return GradientSpec(
        colors = fromColors.indices.map { lerpLong(fromColors[it], toColors[it], t) },
        type = shape.type,
        angleDeg = lerpF(a?.angleDeg ?: shape.angleDeg, b?.angleDeg ?: shape.angleDeg, t),
    )
}

/**
 * Every drawable field of two themes blended at [t] (0 = [a], 1 = [b]).
 * Colours, gradients, radii and widths interpolate; discrete fields (shape
 * kind, animation, background image, dark flag) flip at the midpoint since
 * they can't be tweened.
 */
private fun lerpKbTheme(a: KbTheme, b: KbTheme, t: Float): KbTheme {
    if (t <= 0f) return a
    if (t >= 1f) return b
    val past = t >= 0.5f
    return KbTheme(
        dark = if (past) b.dark else a.dark,
        board = lerp(a.board, b.board, t),
        boardGradient = lerpGradient(a.boardGradient, b.boardGradient, t, a.board, b.board),
        backgroundImage = if (past) b.backgroundImage else a.backgroundImage,
        backgroundImageLandscape = if (past) b.backgroundImageLandscape else a.backgroundImageLandscape,
        backgroundImageOpacity = lerpF(a.backgroundImageOpacity, b.backgroundImageOpacity, t),
        // Discrete, like the blur below: it is part of the glass bake's key.
        backgroundImageBrightness = if (past) b.backgroundImageBrightness else a.backgroundImageBrightness,
        // Discrete, like the image path it belongs to. Interpolating it meant
        // every frame of the crossfade asked for a blur radius no cached decode
        // had, so switching between two themes whose blurs differed re-decoded
        // the photo about twenty times in a third of a second. Blending image
        // A's pixels with image B's blur radius was never meaningful anyway —
        // the image itself snaps at the midpoint. Opacity still interpolates:
        // it is a draw-time alpha, it costs nothing, and it is what makes the
        // swap look smooth.
        backgroundImageBlur = if (past) b.backgroundImageBlur else a.backgroundImageBlur,
        backgroundAnimated = if (past) b.backgroundAnimated else a.backgroundAnimated,
        keyShapeKind = if (past) b.keyShapeKind else a.keyShapeKind,
        suggestionBar = lerpColorOrNull(a.suggestionBar, b.suggestionBar, t),
        toolbar = lerpColorOrNull(a.toolbar, b.toolbar, t),
        navigationBar = lerpColorOrNull(a.navigationBar, b.navigationBar, t),
        keyGradient = lerpGradient(a.keyGradient, b.keyGradient, t, a.key, b.key),
        keyGradientEveryKey = if (past) b.keyGradientEveryKey else a.keyGradientEveryKey,
        // Discrete like the background image: a texture is a decoded file.
        keyTexture = if (past) b.keyTexture else a.keyTexture,
        keyTextureModifier = if (past) b.keyTextureModifier else a.keyTextureModifier,
        keyTextureEnter = if (past) b.keyTextureEnter else a.keyTextureEnter,
        keyTextureSpace = if (past) b.keyTextureSpace else a.keyTextureSpace,
        keyTexturePressed = if (past) b.keyTexturePressed else a.keyTexturePressed,
        keyTextureScale = if (past) b.keyTextureScale else a.keyTextureScale,
        keyTextureOpacity = lerpF(a.keyTextureOpacity, b.keyTextureOpacity, t),
        keyOverrides = if (past) b.keyOverrides else a.keyOverrides,
        decals = if (past) b.decals else a.decals,
        keyEffect = if (past) b.keyEffect else a.keyEffect,
        keyEffectParam = if (past) b.keyEffectParam else a.keyEffectParam,
        keyEffectIntensity = lerpF(a.keyEffectIntensity, b.keyEffectIntensity, t),
        keyEffectImages = if (past) b.keyEffectImages else a.keyEffectImages,
        keyEffectTint = lerpColorOrNull(a.keyEffectTint, b.keyEffectTint, t),
        keyEffectRandomTint = if (past) b.keyEffectRandomTint else a.keyEffectRandomTint,
        keyEffectSize = lerpF(a.keyEffectSize, b.keyEffectSize, t),
        keyEffectSpeed = lerpF(a.keyEffectSpeed, b.keyEffectSpeed, t),
        keyEffectSpread = lerpF(a.keyEffectSpread, b.keyEffectSpread, t),
        keyEffectGravity = lerpF(a.keyEffectGravity, b.keyEffectGravity, t),
        keyEffectDurationMs =
            lerpF(a.keyEffectDurationMs.toFloat(), b.keyEffectDurationMs.toFloat(), t).roundToInt(),
        key = lerp(a.key, b.key, t),
        keyText = lerp(a.keyText, b.keyText, t),
        modifierKey = lerp(a.modifierKey, b.modifierKey, t),
        modifierKeyText = lerp(a.modifierKeyText, b.modifierKeyText, t),
        hintText = lerpColorOrNull(a.hintText, b.hintText, t),
        enterKey = lerp(a.enterKey, b.enterKey, t),
        enterKeyText = lerp(a.enterKeyText, b.enterKeyText, t),
        pressedKey = lerp(a.pressedKey, b.pressedKey, t),
        pressedKeyText = lerpColorOrNull(a.pressedKeyText, b.pressedKeyText, t),
        pressedModifierKeyText = lerpColorOrNull(a.pressedModifierKeyText, b.pressedModifierKeyText, t),
        pressedEnterKeyText = lerpColorOrNull(a.pressedEnterKeyText, b.pressedEnterKeyText, t),
        keyBorder = lerpColorOrNull(a.keyBorder, b.keyBorder, t),
        keyBorderWidthDp = lerpF(a.keyBorderWidthDp, b.keyBorderWidthDp, t),
        keyElevation = lerpDp(a.keyElevation, b.keyElevation, t),
        keyShadow = lerpColorOrNull(a.keyShadow, b.keyShadow, t),
        labelOutline = lerpColorOrNull(a.labelOutline, b.labelOutline, t),
        accent = lerp(a.accent, b.accent, t),
        gestureTrail = lerp(a.gestureTrail, b.gestureTrail, t),
        popup = lerp(a.popup, b.popup, t),
        popupText = lerp(a.popupText, b.popupText, t),
        // Discrete, like the shape kind beside it: a placement is either.
        popupOnKey = if (past) b.popupOnKey else a.popupOnKey,
        popupBorder = lerpColorOrNull(a.popupBorder, b.popupBorder, t),
        popupBorderWidthDp = lerpF(a.popupBorderWidthDp, b.popupBorderWidthDp, t),
        popupElevation = lerpDp(a.popupElevation, b.popupElevation, t),
        popupSelected = lerp(a.popupSelected, b.popupSelected, t),
        popupSelectedText = lerp(a.popupSelectedText, b.popupSelectedText, t),
        popupTexture = if (past) b.popupTexture else a.popupTexture,
        textureSlices = if (past) b.textureSlices else a.textureSlices,
        toolbarIcon = lerp(a.toolbarIcon, b.toolbarIcon, t),
        toolCircle = lerp(a.toolCircle, b.toolCircle, t),
        toolCircleActive = lerp(a.toolCircleActive, b.toolCircleActive, t),
        toolCircleActiveIcon = lerp(a.toolCircleActiveIcon, b.toolCircleActiveIcon, t),
        toolBorder = lerpColorOrNull(a.toolBorder, b.toolBorder, t),
        toolBorderWidthDp = lerpF(a.toolBorderWidthDp, b.toolBorderWidthDp, t),
        toolElevation = lerpDp(a.toolElevation, b.toolElevation, t),
        chip = lerp(a.chip, b.chip, t),
        chipText = lerp(a.chipText, b.chipText, t),
        chipActive = lerp(a.chipActive, b.chipActive, t),
        chipActiveText = lerp(a.chipActiveText, b.chipActiveText, t),
        chipBorder = lerpColorOrNull(a.chipBorder, b.chipBorder, t),
        chipBorderWidthDp = lerpF(a.chipBorderWidthDp, b.chipBorderWidthDp, t),
        cardElevation = lerpDp(a.cardElevation, b.cardElevation, t),
        suggestionText = lerp(a.suggestionText, b.suggestionText, t),
        secondarySuggestionText = lerp(a.secondarySuggestionText, b.secondarySuggestionText, t),
        secondarySuggestionScale = lerpF(a.secondarySuggestionScale, b.secondarySuggestionScale, t),
        suggestionPill = lerp(a.suggestionPill, b.suggestionPill, t),
        primarySuggestionPill = lerp(a.primarySuggestionPill, b.primarySuggestionPill, t),
        secondaryText = lerp(a.secondaryText, b.secondaryText, t),
        divider = lerp(a.divider, b.divider, t),
        emojiSearch = lerpOptional(a.emojiSearch, b.emojiSearch, t),
        emojiSearchText = lerpOptional(a.emojiSearchText, b.emojiSearchText, t),
        clipChip = lerpOptional(a.clipChip, b.clipChip, t),
        clipChipText = lerpOptional(a.clipChipText, b.clipChipText, t),
        cardButton = lerpOptional(a.cardButton, b.cardButton, t),
        cardButtonIcon = lerpOptional(a.cardButtonIcon, b.cardButtonIcon, t),
        oneHandedPanel = lerp(a.oneHandedPanel, b.oneHandedPanel, t),
        oneHandedPanelIcon = lerp(a.oneHandedPanelIcon, b.oneHandedPanelIcon, t),
        keyRadiusDp = lerpI(a.keyRadiusDp, b.keyRadiusDp, t),
        honeycomb = if (past) b.honeycomb else a.honeycomb,
        honeycombPointed = if (past) b.honeycombPointed else a.honeycombPointed,
        honeycombPlainBottomRow = if (past) b.honeycombPlainBottomRow else a.honeycombPlainBottomRow,
        // With the faces, which the shape above drops at the same moment.
        bareLabels = if (past) b.bareLabels else a.bareLabels,
        modifierKeyRadiusDp = lerpI(a.modifierKeyRadiusDp ?: a.keyRadiusDp, b.modifierKeyRadiusDp ?: b.keyRadiusDp, t)
            .takeIf { a.modifierKeyRadiusDp != null || b.modifierKeyRadiusDp != null },
        actionKeyRadiusDp = lerpI(a.actionKeyRadiusDp ?: a.keyRadiusDp, b.actionKeyRadiusDp ?: b.keyRadiusDp, t)
            .takeIf { a.actionKeyRadiusDp != null || b.actionKeyRadiusDp != null },
        popupRadiusDp = lerpI(a.popupRadiusDp, b.popupRadiusDp, t),
        popupShapeKind = if (past) b.popupShapeKind else a.popupShapeKind,
        menuShapeKind = if (past) b.menuShapeKind else a.menuShapeKind,
        popupHeightDp = lerpI(a.popupHeightDp, b.popupHeightDp, t),
        toolRadiusDp = lerpI(a.toolRadiusDp, b.toolRadiusDp, t),
        toolShapeKind = if (past) b.toolShapeKind else a.toolShapeKind,
        chipRadiusDp = lerpI(a.chipRadiusDp, b.chipRadiusDp, t),
        chipShapeKind = if (past) b.chipShapeKind else a.chipShapeKind,
        cardShapeKind = if (past) b.cardShapeKind else a.cardShapeKind,
        // Width is measured, not painted — tweening it would re-measure the
        // toolbar every crossfade frame, which the top bar forbids (a width
        // animation restarts every icon's placement spring). Snap at midpoint.
        toolWidthDp = if (past) b.toolWidthDp else a.toolWidthDp,
        toolHeightDp = if (past) b.toolHeightDp else a.toolHeightDp,
        toolIconSizeDp = if (past) b.toolIconSizeDp else a.toolIconSizeDp,
        fieldButtonDp = if (past) b.fieldButtonDp else a.fieldButtonDp,
        animation = if (past) b.animation else a.animation,
        animationSpeed = lerpF(a.animationSpeed, b.animationSpeed, t),
        reduceMotion = b.reduceMotion,
        motion = b.motion,
        frost = lerpFrost(a.frost, b.frost, t),
        // Discrete: each is a renderer with state of its own, not a colour.
        material = if (past) b.material else a.material,
        boardEffect = if (past) b.boardEffect else a.boardEffect,
        keyLighting = if (past) b.keyLighting else a.keyLighting,
        touchBloom = if (past) b.touchBloom else a.touchBloom,
        trail = if (past) b.trail else a.trail,
        keySkin = if (past) b.keySkin else a.keySkin,
        fontMotion = if (past) b.fontMotion else a.fontMotion,
        boardEffectStill = if (past) b.boardEffectStill else a.boardEffectStill,
    )
}

/**
 * Glass between two themes. The rim, grain and fallback opacity ease; the
 * bake's inputs (blur, saturation, brightness), the window blur and its
 * radius, and the surface set snap at the midpoint — each of those would
 * otherwise ask for a new bake or a new window relayout on every frame of
 * the fade. A theme with no glass against one with it snaps too: there is
 * nothing on the other side to blend from.
 */
private fun lerpFrost(a: KbFrost?, b: KbFrost?, t: Float): KbFrost? {
    if (a == null || b == null) return if (t >= 0.5f) b else a
    val past = t >= 0.5f
    val snapped = if (past) b else a
    return snapped.copy(
        fallbackOpacity = lerpF(a.fallbackOpacity, b.fallbackOpacity, t),
        rim = lerpF(a.rim, b.rim, t),
        rimLight = lerp(a.rimLight, b.rimLight, t),
        rimShadow = lerp(a.rimShadow, b.rimShadow, t),
        grain = lerpF(a.grain, b.grain, t),
        refraction = lerpF(a.refraction, b.refraction, t),
        dispersion = lerpF(a.dispersion, b.dispersion, t),
    )
}

/**
 * The theme the default ("Auto") id resolves to right now — dynamic device
 * colors in the current light/dark mode. The themes panel uses this for the
 * Auto swatch, so it previews the device palette instead of parroting
 * whatever theme happens to be active.
 */
@Composable
fun autoKbTheme(settings: KeyboardSettings): KbTheme {
    val context = LocalContext.current
    val systemDark = isSystemInDarkTheme()
    val dark = when (settings.themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK, ThemeMode.AMOLED -> true
    }
    val supportsDynamic = settings.dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val scheme = when {
        supportsDynamic && dark -> dynamicDarkColorScheme(context)
        supportsDynamic -> dynamicLightColorScheme(context)
        dark -> darkColorScheme()
        else -> lightColorScheme()
    }
    return defaultKbTheme(scheme, dark, amoled = settings.themeMode == ThemeMode.AMOLED, settings)
}

/**
 * The animation clock: 0..1 phase looping while the keyboard is composed.
 * Returns a static 0 for NONE, and for reduce-motion, so no infinite
 * transition runs at all — this one loops for as long as the keyboard is on
 * screen, so leaving it running was the single largest thing the setting
 * failed to stop.
 */
@Composable
fun themeAnimationPhase(animation: ThemeAnimation, speed: Float, reduceMotion: Boolean): () -> Float {
    if (animation == ThemeAnimation.NONE || reduceMotion) return NoThemePhase
    val periodMs = (16000f / speed.coerceIn(0.25f, 3f)).toLong().coerceAtLeast(1L)
    val phase = remember { mutableFloatStateOf(0f) }
    // A frame loop of its own rather than an infinite transition, so it can
    // be paced (see ThemeFramePacing): the flow takes many seconds to go
    // round, and drawing it at the display's 90 or 120 Hz redrew the whole
    // board that often for a change nobody could see between two frames.
    LaunchedEffect(periodMs) {
        val start = withFrameMillis { it } - (phase.floatValue * periodMs).toLong()
        while (true) {
            paceThemeFlowFrame()
            withFrameMillis { now -> phase.floatValue = ((now - start) % periodMs) / periodMs.toFloat() }
        }
    }
    // Handed out as a reader rather than the value, so the frame-by-frame
    // change lands in the draw that asks for it. Read here, it recomposed
    // [BoardBackground] on every frame for as long as the keyboard was up.
    return remember(phase) { { phase.floatValue } }
}

private val NoThemePhase: () -> Float = { 0f }

/**
 * The most of the screen the board is ever assumed to take, used to size the
 * background decode. A full-bleed tool panel is the tallest the board gets.
 */
private const val BOARD_HEIGHT_SHARE = 0.6f

/**
 * Board background: optional image (center-cropped, with its own opacity and
 * blur) under the board layer. The board layer is the gradient when one is
 * set, else the solid board color; either can be translucent to act as a
 * scrim over the image (or, with no image, to let the app behind shine
 * through). FLOW/HUE_CYCLE animate the board layer.
 */
@Composable
fun BoxScope.BoardBackground(
    kb: KbTheme,
    /** The share of the screen's width the board takes, for sizing the photo's decode. */
    widthShare: Float = 1f,
) {
    // In landscape prefer the theme's landscape image, falling back to the
    // portrait one when it has none — so a theme with a single image still
    // shows it in both orientations, exactly as before this split existed.
    val configuration = LocalConfiguration.current
    val landscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val imagePath = if (landscape) kb.backgroundImageLandscape ?: kb.backgroundImage else kb.backgroundImage
    val density = LocalDensity.current
    // Estimated rather than measured: a measured size would stall on a layout
    // pass, and BackgroundBitmapCache buckets what it is given anyway, so a
    // font-scale nudge or a floating-resize drag does not throw the decode
    // away. Over-estimating costs a little memory; under-estimating costs
    // sharpness, so the board is assumed to be a generous share of the screen.
    val targetW = with(density) { (configuration.screenWidthDp * widthShare.coerceIn(0.1f, 1f)).dp.roundToPx() }
    val targetH = with(density) { (configuration.screenHeightDp * BOARD_HEIGHT_SHARE).dp.roundToPx() }
    // Under a picture, the board's own colour at full strength (#1222). The
    // colour layer drawn over the picture is a scrim, and picking a photo
    // clears it so the photo shows; with nothing under the picture, its
    // opacity faded it into the app behind instead of into the board, which
    // read as a keyboard that ignored every opacity it was given. A theme that
    // asked for the app behind, blurred, keeps it.
    if (imagePath != null && kb.frost?.windowBlur != true && !boardHidesImage(kb, imagePath)) {
        val solid = kb.board.copy(alpha = 1f)
        Box(modifier = Modifier.matchParentSize().drawBehind { drawRect(solid) })
    }
    // A preview in the settings app crops the picture to the shape the real
    // board last had, not to its own shorter box (#1379); see
    // FrostBackdrop.imageAspect. The keyboard itself keeps its own box.
    val backdrop = LocalFrostBackdrop.current
    val previewHost = LocalKeyboardPreviewHost.current
    val boardContext = LocalContext.current
    val previewAspect = if (previewHost) {
        remember(boardContext, landscape) { KeyboardBoardShape.aspect(boardContext, landscape) }
    } else {
        null
    }
    SideEffect { backdrop.imageAspect = previewAspect }
    // Animated backgrounds play through Coil (its loader already carries the
    // GIF/animated-WebP decoders for the media tools) and stop by themselves
    // when the keyboard leaves the screen. Reduce motion — which power saving
    // also sets — falls back to the still path below, whose BitmapFactory
    // decode of the same file is its first frame. Blur is structurally
    // excluded (editor + specKbTheme), so the two paths never fight.
    if (kb.backgroundAnimated && !kb.reduceMotion && imagePath != null && !boardHidesImage(kb, imagePath)) {
        PictureFrame(previewAspect) {
            AsyncImage(
                model = remember(imagePath) { File(imagePath) },
                contentDescription = null,
                imageLoader = rememberMediaImageLoader(),
                contentScale = ContentScale.Crop,
                alpha = kb.backgroundImageOpacity,
                colorFilter = imageBrightnessFilter(kb.backgroundImageBrightness),
                modifier = Modifier.matchParentSize(),
            )
        }
    } else if (!boardShowsFrostedImage(kb, imagePath) && !boardHidesImage(kb, imagePath)) {
        PictureFrame(previewAspect) {
            ThemeBackgroundImage(
                path = imagePath,
                blur = kb.backgroundImageBlur,
                opacity = kb.backgroundImageOpacity,
                targetW = targetW,
                targetH = targetH,
                brightness = kb.backgroundImageBrightness,
            )
        }
    }
    // The glass: what the surfaces sample — the image above, baked blurred,
    // or the wallpaper's band — and the board's own place for them to sample
    // it against. Nothing is composed for a theme without glass.
    val frost = kb.frost
    val blurLive = windowFrostLive(kb)
    // The keys' own picture, where the theme gives them one (#1675): the glass
    // samples it, and the board keeps the image above.
    val glassImage = frost?.keyPicture ?: imagePath
    val kind = frost?.backdropKind(hasImage = glassImage != null, blurLive = blurLive)
    if (frost != null) FrostBackdropLoader(kb, glassImage, kind, targetW, targetH)
    // The wallpaper backdrop is the board's picture, under the tint: what a
    // theme that wanted the app blurred gets instead where it cannot be, and
    // what a theme that asked for the wallpaper gets everywhere. A theme image
    // is drawn the same way, frosted, when the theme asks for the board to be
    // glass too: then the panes and the board between them are one material,
    // and the backdrop sliders visibly reach the picture. Until the bake
    // lands the sharp image above stands in.
    val frostedBoard = kind == BackdropKind.WALLPAPER ||
        (kind == BackdropKind.IMAGE && frost?.blurBoard == true && !frost.cutout)
    if (frostedBoard) {
        val picture = backdrop.bitmap
        if (picture != null) {
            PictureFrame(previewAspect) {
                Image(
                    bitmap = picture,
                    contentDescription = null,
                    modifier = Modifier.matchParentSize(),
                    contentScale = ContentScale.Crop,
                    alpha = if (kind == BackdropKind.IMAGE) kb.backgroundImageOpacity else 1f,
                )
            }
        } else if (kind == BackdropKind.IMAGE) {
            PictureFrame(previewAspect) {
                ThemeBackgroundImage(
                    path = imagePath,
                    blur = kb.backgroundImageBlur,
                    opacity = kb.backgroundImageOpacity,
                    targetW = targetW,
                    targetH = targetH,
                    brightness = kb.backgroundImageBrightness,
                )
            }
        }
    }
    val boardModifier = if (frost != null) {
        Modifier.matchParentSize().frostBoardBounds(backdrop)
    } else {
        Modifier.matchParentSize()
    }
    // A theme that asked for the app behind to be blurred, with nothing to
    // stand on where it cannot be, is drawn at least its fallback opacity:
    // the keys were designed over a blur, not over a sharp app.
    val opacityFloor = frost?.takeIf { it.windowBlur && !blurLive && kind == null }?.fallbackOpacity
    val phase = themeAnimationPhase(kb.animation, kb.animationSpeed, kb.reduceMotion)
    val gradient = kb.boardGradient?.let { if (opacityFloor == null) it else it.withAlphaFloor(opacityFloor) }
    val animation = kb.animation
    if (gradient != null) {
        Box(
            modifier = boardModifier.drawBehind { drawRect(gradient.brush(animation, phase())) },
        )
    } else {
        val base = kb.board
        Box(
            modifier = boardModifier.drawBehind {
                val tinted = if (animation == ThemeAnimation.HUE_CYCLE) {
                    hueShift(base, phase() * 360f)
                } else {
                    base
                }
                drawRect(if (opacityFloor == null) tinted else tinted.copy(alpha = max(tinted.alpha, opacityFloor)))
            },
        )
    }
    // The skin's own board art, over the board colour.
    kb.keySkin?.board?.let { slot ->
        Box(
            modifier = Modifier.matchParentSize().drawWithCache {
                val art = KeySkinDrawing.of(slot, size, SkinRoles(kb.skinPalette(), kb.board, kb.keyText))
                onDrawBehind { art.draw(this, false) }
            },
        )
    }
    // What moves on the board. Reduce motion (and power saving, which sets
    // it) keeps the picture and stops the clock, unless the user let the
    // theme's effects play through it (#1129); power saving's moving-theme
    // drop stops it either way. A press splash is drawn over the keys
    // instead, by the key grid ([PressEffectOverlay]).
    kb.boardEffect?.takeUnless { it.kind.onPress }?.let {
        BoardEffectLayer(it, Modifier.matchParentSize(), still = !kb.motion.themeEffects || kb.boardEffectStill)
    }
}

/**
 * Whether the board draws its image through the glass bake instead of sharp:
 * a still image under a glass theme that asks for the board to be frosted.
 * Decided before the backdrop is known, so the sharp image is never drawn
 * under the frosted one. The live window blur does not matter here: an image
 * hides the app either way.
 */
private fun boardShowsFrostedImage(kb: KbTheme, imagePath: String?): Boolean {
    val frost = kb.frost ?: return false
    if (imagePath == null || !frost.blurBoard) return false
    if (kb.backgroundAnimated && !kb.reduceMotion) return false
    return frost.backdrop == com.wasimaster.wmkeyboard.core.theme.FrostBackdropSource.AUTO ||
        frost.backdrop == com.wasimaster.wmkeyboard.core.theme.FrostBackdropSource.IMAGE
}

/**
 * Whether the board leaves its image to the keys: a theme that shows its
 * picture on the keys only (`FrostSpec.cutout`). The board is then its own
 * colour between the keys, and each key draws its slice of the picture
 * through the glass: a still one baked, a playing one sliced from the moving
 * drawable (see FrostBackdrop.animated). Before #1394 a playing picture stayed
 * on the board, under a board colour the cut had made opaque, so neither the
 * keys nor the board showed it. Keys with a picture of their own (#1675)
 * leave the board its image.
 */
private fun boardHidesImage(kb: KbTheme, imagePath: String?): Boolean {
    val frost = kb.frost ?: return false
    if (imagePath == null || !frost.cutout || frost.keyPicture != null) return false
    return frost.backdrop == com.wasimaster.wmkeyboard.core.theme.FrostBackdropSource.AUTO ||
        frost.backdrop == com.wasimaster.wmkeyboard.core.theme.FrostBackdropSource.IMAGE
}

/**
 * [content], a picture filling its box, laid into a frame of [aspect] (width
 * over height) as wide as the board and running from its top, clipped to the
 * board: the crop the real board gives the picture, on a preview whose own box
 * is shorter (#1379). Null draws [content] in the board's own box.
 */
@Composable
private fun BoxScope.PictureFrame(aspect: Float?, content: @Composable BoxScope.() -> Unit) {
    if (aspect == null || aspect <= 0f) {
        content()
        return
    }
    Box(modifier = Modifier.matchParentSize().clipToBounds()) {
        Box(
            modifier = Modifier.fillMaxSize().layout { measurable, constraints ->
                val width = constraints.maxWidth
                val height = constraints.maxHeight
                val frameHeight = maxOf(height, (width / aspect).roundToInt())
                val placeable = measurable.measure(Constraints.fixed(width, frameHeight))
                layout(width, height) { placeable.place(0, 0) }
            },
            content = content,
        )
    }
}

/** Every stop at least [floor] opaque; see the fallback note in [BoardBackground]. */
private fun GradientSpec.withAlphaFloor(floor: Float): GradientSpec = mapColors { color ->
    if (color.alpha >= floor) color else color.copy(alpha = floor)
}

/**
 * The bands the system navigation bar sits on, painted in the theme's own
 * colour when it names one.
 *
 * Drawn straight after [BoardBackground] and under everything else in the
 * keyboard box, so the keys — which hold themselves clear of the bar with
 * [navigationBarInsets] — never sit on top of it. A theme that leaves
 * [KbTheme.navigationBar] unset draws nothing at all here, which is what keeps
 * the board's gradient, image and animation running to the edges exactly as
 * they did before this existed (issue #109).
 *
 * All three edges the bar can take, not only the bottom one: in landscape a
 * three-button bar is a rail down one side, and a keyboard that coloured the
 * bottom and left that rail on the board would look like the feature was half
 * finished. The rails stop short of the bottom band so a translucent colour
 * composites once in the corner rather than twice.
 *
 * Only the system's own inset is covered. The bottom-padding setting adds
 * breathing room above the bar, and that room is the keyboard's, so it stays
 * on the board.
 */
@Composable
fun BoxScope.NavigationBarBackground(kb: KbTheme) {
    val color = kb.navigationBar ?: return
    val insets = navigationBarInsets()
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val bottom = insets.getBottom(density).toFloat()
    val left = insets.getLeft(density, layoutDirection).toFloat()
    val right = insets.getRight(density, layoutDirection).toFloat()
    if (bottom <= 0f && left <= 0f && right <= 0f) return
    // matchParentSize and a draw, rather than three sized children: the bands
    // must not get a say in how tall the keyboard box is.
    Box(
        modifier = Modifier
            .matchParentSize()
            .drawBehind {
                val railHeight = size.height - bottom
                if (bottom > 0f) {
                    drawRect(color, Offset(0f, railHeight), Size(size.width, bottom))
                }
                if (left > 0f) drawRect(color, Offset.Zero, Size(left, railHeight))
                if (right > 0f) {
                    drawRect(color, Offset(size.width - right, 0f), Size(right, railHeight))
                }
            },
    )
}

/**
 * A word's pill on a Coloured suggestions strip (#510): the theme's own
 * [pill] colour when it names one, else the accent washed thin enough that
 * the word on it stays legible.
 */
internal fun suggestionPillFill(accent: Color, dark: Boolean, pill: Color?): Color =
    pill ?: accent.copy(alpha = if (dark) 0.16f else 0.10f)

/**
 * The primary word's pill, the deepest on the strip. A theme that names only
 * the plain [pill] gets that colour laid over itself, so the primary word
 * still reads deeper without the theme having to pick a second colour.
 */
internal fun primarySuggestionPillFill(accent: Color, dark: Boolean, pill: Color?, primary: Color?): Color = when {
    primary != null -> primary
    pill != null -> pill.copy(alpha = 1f - (1f - pill.alpha) * (1f - pill.alpha))
    else -> accent.copy(alpha = if (dark) 0.34f else 0.24f)
}
