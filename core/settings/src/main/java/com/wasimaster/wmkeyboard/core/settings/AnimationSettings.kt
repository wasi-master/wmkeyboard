package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.wasimaster.wmkeyboard.core.theme.KeyPressMotion
import com.wasimaster.wmkeyboard.core.theme.keyPressMotionOrNull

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
    /** How far [keyPress] moves a key, in [KeyPressStrengthRange]. */
    val keyPressStrength: Float = 0.5f,
    /** How the bubble over a pressed key opens. */
    val keyPopup: KeyPopupMotion = KeyPopupMotion.OFF,
    /** How the keys come in when the board changes layer. One of [LayerMotions]. */
    val layers: BoardMotion = BoardMotion.OFF,
    /** How a panel opens while [AccessibilitySettings.panelMotion] is on. */
    val panels: PanelMotionStyle = PanelMotionStyle.GROW,
    /** How fast all of the above run but the key press, which follows the finger. */
    val speed: Float = 1f,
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
    keyPopup = KeyPopupMotion.OFF,
    layers = BoardMotion.OFF,
)

/** How a suggestion comes in. Each word of the strip starts a little after the one before it. */
enum class SuggestionMotion {
    OFF,

    /** The words rise and fall once, one after the other. */
    WAVE,

    /** Each word drops in and bounces twice. */
    BOUNCE,

    /** Each word starts large and settles. */
    SHRINK_POP,

    /** Each word springs up from half its size. */
    ZOOM_POP,

    /** Each word rocks from side to side. */
    WOBBLE,

    /** The words slide in from the side, one after the other. */
    SLIDE_WAVE,
}

/** How the keys of the board come in, when it opens or when it changes layer. */
enum class BoardMotion {
    OFF,

    /** The keys spring up from below, the middle first. */
    SPRING,

    /** The keys turn upright one column after the other. */
    DOMINO,

    /** The keys pop up in a ring that runs out from the middle. */
    SHOCKWAVE,

    /** The rows come in one after the other, from the top. */
    ROWS,

    /** The board opens from its middle to both sides. */
    CURTAIN,

    /** The rows fold down one after the other. */
    ORIGAMI,

    /** The keys fall into place, each column in its own time. */
    RAIN,

    /** The keys grow, the middle first. */
    CENTER_OUT,

    /** Every key turns over. */
    FLIP,

    /** The keys rise and fall once, left to right. */
    WAVE,

    /** [WAVE], with each key growing as it rises. */
    WAVE_ZOOM,

    /** The rows slide in from alternate sides. */
    SWEEP,

    /** The whole board grows into place. */
    ZOOM,

    /** The whole board slides up into place. */
    SLIDE,

    /** The whole board fades in. */
    FADE,
}

/** The motions the keyboard can open with, in the order they are offered. */
val OpeningMotions: List<BoardMotion> = listOf(
    BoardMotion.OFF,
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

/** [AnimationSettings.keyPressStrength]'s reach. */
val KeyPressStrengthRange: ClosedFloatingPointRange<Float> = 0.1f..1f

/** [AnimationSettings.speed]'s reach, as a multiple. */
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
    private val SPEED = floatPreferencesKey("animation_speed")

    /** What is stored, with [defaults] for what is not or no longer means anything. */
    fun read(p: Preferences, defaults: AnimationSettings): AnimationSettings = AnimationSettings(
        suggestions = entry(p[SUGGESTIONS], SuggestionMotion.entries) ?: defaults.suggestions,
        opening = entry(p[OPENING], OpeningMotions) ?: defaults.opening,
        keyPress = keyPressMotionOrNull(p[KEY_PRESS]) ?: defaults.keyPress,
        keyPressStrength = within(p[KEY_PRESS_STRENGTH], KeyPressStrengthRange) ?: defaults.keyPressStrength,
        keyPopup = entry(p[KEY_POPUP], KeyPopupMotion.entries) ?: defaults.keyPopup,
        layers = entry(p[LAYERS], LayerMotions) ?: defaults.layers,
        panels = entry(p[PANELS], PanelMotionStyle.entries) ?: defaults.panels,
        speed = within(p[SPEED], AnimationSpeedRange) ?: defaults.speed,
    )

    /**
     * Stores what [change] makes of the stored settings. Only what it changed
     * is written, so the settings history lists the one row that was touched.
     */
    fun update(p: MutablePreferences, change: (AnimationSettings) -> AnimationSettings) {
        val old = read(p, AnimationSettings())
        val new = change(old)
        if (new.suggestions != old.suggestions) p[SUGGESTIONS] = new.suggestions.name
        if (new.opening != old.opening) p[OPENING] = new.opening.name
        if (new.keyPress != old.keyPress) {
            val press = new.keyPress
            if (press == null) p.remove(KEY_PRESS) else p[KEY_PRESS] = press.name
        }
        if (new.keyPressStrength != old.keyPressStrength) {
            p[KEY_PRESS_STRENGTH] = new.keyPressStrength.coerceIn(KeyPressStrengthRange)
        }
        if (new.keyPopup != old.keyPopup) p[KEY_POPUP] = new.keyPopup.name
        if (new.layers != old.layers) p[LAYERS] = new.layers.name
        if (new.panels != old.panels) p[PANELS] = new.panels.name
        if (new.speed != old.speed) p[SPEED] = new.speed.coerceIn(AnimationSpeedRange)
    }

    private fun <T : Enum<T>> entry(name: String?, offered: List<T>): T? =
        name?.let { offered.firstOrNull { entry -> entry.name == it } }

    private fun within(value: Float?, range: ClosedFloatingPointRange<Float>): Float? =
        value?.takeIf { it.isFinite() }?.coerceIn(range)
}
