package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.wasimaster.wmkeyboard.core.theme.KeyPressMotion
import com.wasimaster.wmkeyboard.core.theme.keyPressMotionOrNull
import kotlin.random.Random

/**
 * The keyboard's optional animations (#1860): the words of the suggestion
 * strip, the keyboard opening, a key and its popup under the finger, the keys
 * changing layer and the panels. Every one is off until it is picked, but the
 * panels, which keep the motion they have always had
 * ([AccessibilitySettings.panelMotion] is their switch).
 *
 * What is picked here plays through [KeyboardSettings.reduceMotion], and so
 * through a phone set to remove animations and the heavy-load trim, which
 * arrive as that one flag (#1885, #1894): every one of them is off until it is
 * picked, so a pick is the user asking for it. The panels are the exception,
 * since they move without being asked and follow reduce motion. Power
 * saving's Drop animations turns them all off ([stilled]).
 */
data class AnimationSettings(
    /** How the words of the suggestion strip come in when they change. */
    val suggestions: SuggestionMotion = SuggestionMotion.OFF,
    /** How the keys come in when the keyboard opens. One of [OpeningMotions]. */
    val opening: BoardMotion = BoardMotion.OFF,
    /**
     * How a key moves under the finger on every theme, or null to leave it to
     * the theme, whose touch bloom may carry a motion of its own.
     */
    val keyPress: KeyPressMotion? = null,
    /**
     * A different motion on each press (#1404), with [keyPress] null. A flag
     * of its own and no [KeyPressMotion], which is also what a theme's touch
     * bloom can name.
     */
    val keyPressRandom: Boolean = false,
    /** How far [keyPress] moves a key, in [KeyPressStrengthRange]. */
    val keyPressStrength: Float = 0.5f,
    /** How the bubble over a pressed key opens. */
    val keyPopup: KeyPopupMotion = KeyPopupMotion.OFF,
    /** How the keys come in when the board changes layer. One of [LayerMotions]. */
    val layers: BoardMotion = BoardMotion.OFF,
    /** How a panel opens while [AccessibilitySettings.panelMotion] is on. */
    val panels: PanelMotionStyle = PanelMotionStyle.GROW,
    /**
     * How fast each of them runs, as a multiple of its own pace, in
     * [AnimationSpeedRange]. One each (#1860): a quick suggestion and a slow
     * opening are both reasonable. The key press has none; it follows the
     * finger.
     */
    val suggestionsSpeed: Float = 1f,
    val openingSpeed: Float = 1f,
    val keyPopupSpeed: Float = 1f,
    val layersSpeed: Float = 1f,
    val panelsSpeed: Float = 1f,
)

/**
 * These animations with every one the user picks off, and the panels as they
 * are (they follow reduce motion like the rest of the keyboard). For power
 * saving, the one thing that takes a pick away.
 */
fun AnimationSettings.stilled(): AnimationSettings = copy(
    suggestions = SuggestionMotion.OFF,
    opening = BoardMotion.OFF,
    keyPress = null,
    keyPressRandom = false,
    keyPopup = KeyPopupMotion.OFF,
    layers = BoardMotion.OFF,
)

/** How a suggestion comes in. Each word of the strip starts a little after the one before it. */
enum class SuggestionMotion {
    OFF,

    /** A different one of the rest each time the words change. */
    RANDOM,

    /** Each word grows in from a little small and a little low, fading in, one after the other. */
    WAVE,

    /** Each word drops in from above, dips past its place and settles. */
    BOUNCE,

    /** Each word grows from small, a little past its size, and settles. */
    SHRINK_POP,

    /** Each word shrinks from large, a little under its size, and settles. */
    ZOOM_POP,

    /** Each word swings upright from a tilt, the words beside it tilted the other way. */
    WOBBLE,

    /** The words slide in from the side as they fade in, one after the other. */
    SLIDE_WAVE,
}

/** How the keys of the board come in, when it opens or when it changes layer. */
enum class BoardMotion {
    OFF,

    /** A different one of the rest offered there each time ([RandomOpeningMotions], [RandomLayerMotions]). */
    RANDOM,

    /** The keys rise from below as they grow, the bottom row first. */
    SPRING,

    /** The keys turn over into place in a wave from the top left. */
    DOMINO,

    /** The keys are thrown out from the middle to their places. */
    SHOCKWAVE,

    /** The rows rise into place one after the other. */
    ROWS,

    /** The two halves of the board close in from the sides. */
    CURTAIN,

    /** The board unfolds upright from lying flat. */
    ORIGAMI,

    /** The keys drop in from above, each column in its own time. */
    RAIN,

    /** The keys grow out from the middle of the board, the middle first. */
    CENTER_OUT,

    /** The rows flip up into place, the bottom row first. */
    FLIP,

    /** The keys rise into place as they fade in, in a wave from the top left. */
    WAVE,

    /** [WAVE], with each key growing as it comes in. */
    WAVE_ZOOM,

    /** The rows slide in from the side one after the other. */
    SWEEP,

    /** The whole board grows into place from a little under its size. */
    ZOOM,

    /** The whole board slides up into place. */
    SLIDE,

    /** The whole board fades in. */
    FADE,
}

/** The motions the keyboard can open with, in the order they are offered. */
val OpeningMotions: List<BoardMotion> = listOf(
    BoardMotion.OFF,
    BoardMotion.RANDOM,
    BoardMotion.SPRING,
    BoardMotion.DOMINO,
    BoardMotion.SHOCKWAVE,
    BoardMotion.ROWS,
    BoardMotion.CURTAIN,
    BoardMotion.ORIGAMI,
    BoardMotion.RAIN,
    BoardMotion.ZOOM,
    BoardMotion.SLIDE,
    BoardMotion.FADE,
)

/** The motions the keys can change layer with, in the order they are offered. */
val LayerMotions: List<BoardMotion> = listOf(
    BoardMotion.OFF,
    BoardMotion.RANDOM,
    BoardMotion.WAVE,
    BoardMotion.WAVE_ZOOM,
    BoardMotion.CENTER_OUT,
    BoardMotion.CURTAIN,
    BoardMotion.FLIP,
    BoardMotion.ROWS,
    BoardMotion.SWEEP,
    BoardMotion.ZOOM,
    BoardMotion.SLIDE,
    BoardMotion.FADE,
)

/** How the bubble over a pressed key opens. */
enum class KeyPopupMotion {
    OFF,

    /** A different one of the rest on each press. */
    RANDOM,

    /** It grows past its size and settles back. */
    BOUNCE,

    /** It grows out of the key, from a point. */
    ZOOM,

    /** It slides up from the key. */
    SLIDE,

    /** It fades in. */
    FADE,
}

/** How a panel comes in over the keys. */
enum class PanelMotionStyle {
    /** A different one of the rest each time a panel opens; it closes the way it came. */
    RANDOM,

    /** Out of the button that opened it, and back into it on close. */
    GROW,

    /** It slides up over the keys, and back down on close. */
    SLIDE,

    /** It grows from the middle of the board. */
    ZOOM,

    /** It turns over like a page. */
    FLIP,

    /** It fades in, and nothing moves. */
    FADE,
}

/** What each Random picks from (#1404): everything offered beside it that moves. */
val RandomSuggestionMotions: List<SuggestionMotion> = SuggestionMotion.entries - SuggestionMotion.OFF - SuggestionMotion.RANDOM
val RandomOpeningMotions: List<BoardMotion> = OpeningMotions - BoardMotion.OFF - BoardMotion.RANDOM
val RandomLayerMotions: List<BoardMotion> = LayerMotions - BoardMotion.OFF - BoardMotion.RANDOM
val RandomKeyPopupMotions: List<KeyPopupMotion> = KeyPopupMotion.entries - KeyPopupMotion.OFF - KeyPopupMotion.RANDOM
val RandomPanelMotions: List<PanelMotionStyle> = PanelMotionStyle.entries - PanelMotionStyle.RANDOM

/** One Random's picks from [pool]: never the same twice in a row, which would look like it had stopped choosing. */
class RandomMotion<T>(private val pool: List<T>, private val random: Random = Random) {
    private var last: T? = null

    fun next(): T {
        val others = if (pool.size > 1) pool.filter { it != last } else pool
        return others.random(random).also { last = it }
    }
}

/** [AnimationSettings.keyPressStrength]'s reach. */
val KeyPressStrengthRange: ClosedFloatingPointRange<Float> = 0.1f..1f

/** The reach of each of [AnimationSettings]' speeds, as a multiple. */
val AnimationSpeedRange: ClosedFloatingPointRange<Float> = 0.5f..2f

/**
 * The animations' DataStore keys. Their own object because
 * SettingsRepository's class initialiser, which holds the rest, is near its
 * size limit.
 */
internal object AnimationPrefs {
    private val SUGGESTIONS = stringPreferencesKey("animation_suggestions")
    private val OPENING = stringPreferencesKey("animation_opening")
    private val KEY_PRESS = stringPreferencesKey("animation_key_press")
    private val KEY_PRESS_STRENGTH = floatPreferencesKey("animation_key_press_strength")
    private val KEY_POPUP = stringPreferencesKey("animation_key_popup")
    private val LAYERS = stringPreferencesKey("animation_layers")
    private val PANELS = stringPreferencesKey("animation_panels")

    /** What [KEY_PRESS] holds for [AnimationSettings.keyPressRandom]; no [KeyPressMotion] has the name. */
    private const val RANDOM_PRESS = "RANDOM"

    /** The one speed 0.6.9 had for all of them: what each reads until it has its own. */
    private val SPEED = floatPreferencesKey("animation_speed")
    private val SUGGESTIONS_SPEED = floatPreferencesKey("animation_suggestions_speed")
    private val OPENING_SPEED = floatPreferencesKey("animation_opening_speed")
    private val KEY_POPUP_SPEED = floatPreferencesKey("animation_key_popup_speed")
    private val LAYERS_SPEED = floatPreferencesKey("animation_layers_speed")
    private val PANELS_SPEED = floatPreferencesKey("animation_panels_speed")

    /** What is stored, with [defaults] for what is not or no longer means anything. */
    fun read(p: Preferences, defaults: AnimationSettings): AnimationSettings {
        val shared = within(p[SPEED], AnimationSpeedRange)
        return AnimationSettings(
            suggestions = entry(p[SUGGESTIONS], SuggestionMotion.entries) ?: defaults.suggestions,
            opening = entry(p[OPENING], OpeningMotions) ?: defaults.opening,
            keyPress = keyPressMotionOrNull(p[KEY_PRESS]) ?: defaults.keyPress,
            keyPressRandom = p[KEY_PRESS] == RANDOM_PRESS,
            keyPressStrength = within(p[KEY_PRESS_STRENGTH], KeyPressStrengthRange) ?: defaults.keyPressStrength,
            keyPopup = entry(p[KEY_POPUP], KeyPopupMotion.entries) ?: defaults.keyPopup,
            layers = entry(p[LAYERS], LayerMotions) ?: defaults.layers,
            panels = entry(p[PANELS], PanelMotionStyle.entries) ?: defaults.panels,
            suggestionsSpeed = within(p[SUGGESTIONS_SPEED], AnimationSpeedRange) ?: shared ?: defaults.suggestionsSpeed,
            openingSpeed = within(p[OPENING_SPEED], AnimationSpeedRange) ?: shared ?: defaults.openingSpeed,
            keyPopupSpeed = within(p[KEY_POPUP_SPEED], AnimationSpeedRange) ?: shared ?: defaults.keyPopupSpeed,
            layersSpeed = within(p[LAYERS_SPEED], AnimationSpeedRange) ?: shared ?: defaults.layersSpeed,
            panelsSpeed = within(p[PANELS_SPEED], AnimationSpeedRange) ?: shared ?: defaults.panelsSpeed,
        )
    }

    /**
     * Stores what [change] makes of the stored settings. Only what it changed
     * is written, so the settings history lists the one row that was touched.
     */
    fun update(p: MutablePreferences, change: (AnimationSettings) -> AnimationSettings) {
        val old = read(p, AnimationSettings())
        val new = change(old)
        if (new.suggestions != old.suggestions) p[SUGGESTIONS] = new.suggestions.name
        if (new.opening != old.opening) p[OPENING] = new.opening.name
        if (new.keyPress != old.keyPress || new.keyPressRandom != old.keyPressRandom) {
            val press = if (new.keyPressRandom) RANDOM_PRESS else new.keyPress?.name
            if (press == null) p.remove(KEY_PRESS) else p[KEY_PRESS] = press
        }
        if (new.keyPressStrength != old.keyPressStrength) {
            p[KEY_PRESS_STRENGTH] = new.keyPressStrength.coerceIn(KeyPressStrengthRange)
        }
        if (new.keyPopup != old.keyPopup) p[KEY_POPUP] = new.keyPopup.name
        if (new.layers != old.layers) p[LAYERS] = new.layers.name
        if (new.panels != old.panels) p[PANELS] = new.panels.name
        speed(p, SUGGESTIONS_SPEED, old.suggestionsSpeed, new.suggestionsSpeed)
        speed(p, OPENING_SPEED, old.openingSpeed, new.openingSpeed)
        speed(p, KEY_POPUP_SPEED, old.keyPopupSpeed, new.keyPopupSpeed)
        speed(p, LAYERS_SPEED, old.layersSpeed, new.layersSpeed)
        speed(p, PANELS_SPEED, old.panelsSpeed, new.panelsSpeed)
    }

    private fun speed(p: MutablePreferences, key: Preferences.Key<Float>, old: Float, new: Float) {
        if (new != old) p[key] = new.coerceIn(AnimationSpeedRange)
    }

    private fun <T : Enum<T>> entry(name: String?, offered: List<T>): T? =
        name?.let { offered.firstOrNull { entry -> entry.name == it } }

    private fun within(value: Float?, range: ClosedFloatingPointRange<Float>): Float? =
        value?.takeIf { it.isFinite() }?.coerceIn(range)
}
