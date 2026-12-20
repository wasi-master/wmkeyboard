package com.wasimaster.wmkeyboard.core.settings.foreign

import com.wasimaster.wmkeyboard.core.settings.ClipMaxItemsSteps
import com.wasimaster.wmkeyboard.core.settings.NextWordSuggestions
import com.wasimaster.wmkeyboard.core.settings.SettingsBackup
import com.wasimaster.wmkeyboard.core.settings.SettingsRepository
import com.wasimaster.wmkeyboard.core.settings.SpaceSwipeAction
import com.wasimaster.wmkeyboard.core.settings.ThemeMode
import com.wasimaster.wmkeyboard.core.settings.DefaultToolHoldActions
import com.wasimaster.wmkeyboard.core.settings.ToolHoldAction
import com.wasimaster.wmkeyboard.core.settings.ToolHoldActions
import com.wasimaster.wmkeyboard.core.settings.ToolbarTool
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlin.math.roundToInt

/** The keyboards whose backups this app can read. */
enum class ForeignKeyboard {
    HELIBOARD,
    LEANTYPE,
    FUTO,
    FLORISBOARD,
    CLEVERKEYS,
    ANYSOFTKEYBOARD,
    KINETICA,
}

/**
 * The settings of ours another keyboard's backup can set. Each is one
 * preference here, so the picker can offer it on its own line and the user can
 * leave any of them behind.
 */
enum class ForeignSettingKind(
    /** The preference it writes. */
    val key: String,
    /** The [SettingsBackup.Entry.type] of that preference. */
    val type: String,
) {
    NUMBER_ROW("number_row", "boolean"),
    KEY_POPUP("key_popup", "boolean"),
    HAPTICS("haptic", "boolean"),
    HAPTIC_STRENGTH("haptic_strength", "int"),
    KEY_SOUND("key_sound", "boolean"),
    SOUND_VOLUME("key_sound_volume", "float"),
    AUTOCORRECT("autocorrect", "boolean"),
    AUTO_CAPITALIZE("auto_capitalize", "boolean"),
    DOUBLE_SPACE_PERIOD("double_space_period", "boolean"),
    SUGGESTIONS("suggestions", "boolean"),
    EMOJI_SUGGESTIONS("emoji_prediction", "boolean"),
    GESTURE_TYPING("gesture_typing", "boolean"),
    LONG_PRESS_DELAY("long_press_delay", "int"),
    KEY_HEIGHT("key_height", "int"),
    SPLIT_KEYBOARD("split_keyboard", "boolean"),
    THEME_MODE("theme_mode", "string"),
    /** What a press and hold on each toolbar tool runs, as the [ToolHoldActions] CSV. */
    TOOL_HOLD_ACTIONS("toolbar_hold_actions", "string"),
    LONG_PRESS_HINTS("long_press_hints", "boolean"),
    NUMBER_ROW_HINTS("number_row_hints", "boolean"),
    ARROW_ROW("arrow_row", "boolean"),
    HAPTIC_ON_LONG_PRESS("haptic_on_long_press", "boolean"),
    VIBRATE_ON_REPEAT("feedback_vibrate_repeat", "boolean"),
    SOUND_ON_REPEAT("feedback_sound_repeat", "boolean"),
    /** Inverted on the way in: the other keyboards ask whether to vibrate in Do Not Disturb. */
    HAPTICS_RESPECT_DND("feedback_haptics_respect_dnd", "boolean"),
    /** A [SpaceSwipeAction] name: a swipe along the space bar that starts at once. */
    SPACE_SWIPE("space_short_swipe", "string"),
    /** A [SpaceSwipeAction] name: a swipe along the space bar after a hold. */
    SPACE_HOLD_SWIPE("space_long_swipe", "string"),
    /** True when a swipe from backspace deletes whole words, false when letters. */
    BACKSPACE_SWIPE_WORDS("backspace_swipe_delete", "boolean"),
    SYMBOLS_RETURN_ON_SPACE("symbols_return_on_space", "boolean"),
    VOLUME_CURSOR("volume_cursor", "boolean"),
    SPACE_AFTER_SUGGESTION("auto_space_after_suggestion", "boolean"),
    /** A [NextWordSuggestions] name. */
    NEXT_WORDS("next_word_suggestions", "string"),
    BLOCK_OFFENSIVE("block_offensive_words", "boolean"),
    INLINE_EMOJI_SEARCH("inline_emoji_search", "boolean"),
    APP_NAMES("app_name_suggestions", "boolean"),
    INLINE_AUTOFILL("inline_autofill", "boolean"),
    SPACE_AFTER_GLIDE("gesture_auto_space", "boolean"),
    GLIDE_SPACE_WORDS("gesture_space_multi_word", "boolean"),
    GLIDE_PREVIEW("gesture_word_preview", "boolean"),
    CLIPBOARD_HISTORY("clipboard_history", "boolean"),
    /** Minutes an unpinned clip is kept; 0 keeps it for good. */
    CLIPBOARD_EXPIRY("clipboard_expiry_minutes", "int"),
    /** How many unpinned clips are kept; 0 keeps every one. */
    CLIPBOARD_MAX_ITEMS("clipboard_max_items", "int"),
    CLIPBOARD_SUGGEST("clipboard_suggest_recent", "boolean"),
}

/**
 * One setting the backup states, translated: what it will write here, and the
 * value in our terms. [value] is what the picker shows, so it is already on our
 * scale (milliseconds, dp, a [ThemeMode] name).
 */
data class MappedSetting(
    val kind: ForeignSettingKind,
    val value: Any,
    /** The other keyboard's own key, for the record. */
    val foreignKey: String,
) {
    val entry: SettingsBackup.Entry get() = SettingsBackup.Entry(kind.key, kind.type, value)
}

/**
 * Which of another keyboard's settings mean the same thing as one of ours, and
 * how its value converts.
 *
 * Only the settings that mean *exactly* the same thing are here. A keyboard's
 * "autocorrect confidence" is a threshold on its own scorer, and copying the
 * number across would set ours to something nobody chose; those are left out
 * rather than guessed at. A value that only means "follow the system" (HeliBoard
 * writes −1 for the system vibration length) is left out too, since ours
 * already does that when nothing is set.
 */
object ForeignSettingsMap {

    // Our own ranges, the setters' limits, so a converted value never lands
    // somewhere a slider cannot reach. Declared first: the rule tables below
    // are built when the object is, in file order.
    private const val DEFAULT_KEY_HEIGHT_DP = 48
    private const val MIN_KEY_HEIGHT_DP = SettingsRepository.KEY_HEIGHT_MIN_DP
    private const val MAX_KEY_HEIGHT_DP = SettingsRepository.KEY_HEIGHT_MAX_DP
    private val HAPTIC_RANGE = 5..60
    private val LONG_PRESS_RANGE = 100..3000
    private const val MIN_VOLUME = 0.01f
    private const val SCALE_EPSILON = 0.01
    private const val PERCENT = 100f
    private const val MAX_CLIP_EXPIRY_MINUTES = 24 * 7 * 60
    private val CLIP_ITEMS_RANGE = 5..ClipMaxItemsSteps.max()
    private const val HELI_RETENTION_MAX = 120
    private const val ASK_VIBRATION = "settings_key_vibrate_on_key_press_duration_int"
    private const val ASK_LONG_PRESS_NEVER = 1_000_000

    // The other keyboards' choice values, as ours. Declared before the rule
    // tables for the same reason as the ranges above.

    /** HeliBoard's `SwipeAction` names; older versions wrote them in lower case. */
    private val HELI_SPACE_SWIPES = mapOf(
        "MOVE_CURSOR" to SpaceSwipeAction.CURSOR.name,
        "SWITCH_LANGUAGE" to SpaceSwipeAction.LANGUAGE.name,
        "TOGGLE_NUMPAD" to SpaceSwipeAction.NUMPAD.name,
        "NONE" to SpaceSwipeAction.NONE.name,
    )

    /** HeliBoard's delete swipe: 0 off, 1 letters, 2 words. Off has no counterpart here. */
    private val HELI_DELETE_SWIPES = mapOf("1" to false, "2" to true)

    /** FUTO's `SPACEBAR_MODE_*`: 0 off, 1 cursor, 2 language. */
    private val FUTO_SPACE_SWIPES = mapOf(
        "0" to SpaceSwipeAction.NONE.name,
        "1" to SpaceSwipeAction.CURSOR.name,
        "2" to SpaceSwipeAction.LANGUAGE.name,
    )

    /**
     * The same numbers for a hold on the space bar. Its "language" there is a
     * hold that switches language, not a drag, so it has no counterpart.
     */
    private val FUTO_SPACE_HOLDS = mapOf(
        "0" to SpaceSwipeAction.NONE.name,
        "1" to SpaceSwipeAction.CURSOR.name,
    )

    /** FUTO's `BACKSPACE_MODE_*`: 0 letters, 1 words, 2 off. Off has no counterpart here. */
    private val FUTO_DELETE_SWIPES = mapOf("0" to false, "1" to true)

    /** FlorisBoard's swipe left on backspace, where it deletes or selects letters or words. */
    private val FLORIS_DELETE_SWIPES = mapOf(
        "DELETE_CHARACTERS_PRECISELY" to false,
        "SELECT_CHARACTERS_PRECISELY" to false,
        "DELETE_WORDS_PRECISELY" to true,
        "SELECT_WORDS_PRECISELY" to true,
    )

    /** A rule: the setting it fills, the keys that may hold it, and the conversion. */
    private class Rule(
        val kind: ForeignSettingKind,
        val keys: List<String>,
        /** Whether the backup's other settings let this one count at all. */
        val gate: (Map<String, Any>) -> Boolean = { true },
        val convert: (Any) -> Any?,
    )

    private fun boolOf(raw: Any): Boolean? = raw as? Boolean ?: (raw as? String)?.toBooleanStrictOrNull()

    private fun bool(kind: ForeignSettingKind, vararg keys: String) = Rule(kind, keys.toList(), convert = ::boolOf)

    /** A switch the other keyboard words the other way round. */
    private fun inverted(kind: ForeignSettingKind, vararg keys: String) =
        Rule(kind, keys.toList()) { boolOf(it)?.not() }

    private fun intIn(
        kind: ForeignSettingKind,
        range: IntRange,
        vararg keys: String,
        gate: (Map<String, Any>) -> Boolean = { true },
    ) = Rule(kind, keys.toList(), gate) { raw ->
        val n = number(raw)?.roundToInt() ?: return@Rule null
        if (n < 0) null else n.coerceIn(range)
    }

    /**
     * One of a fixed set of values, looked up in [table] by its name in upper
     * case, or by its number. A value the table does not hold has no
     * counterpart here and is left out.
     */
    private fun choice(kind: ForeignSettingKind, vararg keys: String, table: Map<String, Any>) =
        Rule(kind, keys.toList()) { raw ->
            val name = when (raw) {
                is Number -> raw.toInt().toString()
                else -> raw.toString().trim().uppercase()
            }
            table[name]
        }

    /** Next-word suggestions turned off. On says nothing ours does not already do. */
    private fun nextWordsOff(vararg keys: String) =
        Rule(ForeignSettingKind.NEXT_WORDS, keys.toList()) { raw ->
            if (boolOf(raw) == false) NextWordSuggestions.OFF.name else null
        }

    /** A volume the other keyboard keeps in percent, 0 to 100. */
    private fun percentVolume(vararg keys: String, gate: (Map<String, Any>) -> Boolean = { true }) =
        Rule(ForeignSettingKind.SOUND_VOLUME, keys.toList(), gate) { raw ->
            val v = number(raw)?.toFloat() ?: return@Rule null
            if (v < 0f) null else (v / PERCENT).coerceIn(MIN_VOLUME, 1f)
        }

    /** A clip count, where 0 keeps every clip, as ours does. */
    private fun clipItems(raw: Any): Int? {
        val n = number(raw)?.roundToInt() ?: return null
        return when {
            n < 0 -> null
            n == 0 -> 0
            else -> n.coerceIn(CLIP_ITEMS_RANGE)
        }
    }

    private fun volume(vararg keys: String) =
        Rule(ForeignSettingKind.SOUND_VOLUME, keys.toList()) { raw ->
            val v = number(raw)?.toFloat() ?: return@Rule null
            // HeliBoard writes −1 for "the system volume"; FUTO writes 0..1.
            when {
                v < 0f -> null
                v > 1f -> (v / 100f).coerceIn(MIN_VOLUME, 1f)
                else -> v.coerceIn(MIN_VOLUME, 1f)
            }
        }

    /** A height multiplier on the other keyboard, as a key height here. */
    private fun heightScale(vararg keys: String) =
        Rule(ForeignSettingKind.KEY_HEIGHT, keys.toList()) { raw ->
            val scale = number(raw) ?: return@Rule null
            if (scale <= 0.0) null else heightFromScale(scale)
        }

    private fun heightFromScale(scale: Double): Int? {
        // A multiplier of exactly 1 says nothing the default does not.
        if (kotlin.math.abs(scale - 1.0) < SCALE_EPSILON) return null
        return (DEFAULT_KEY_HEIGHT_DP * scale).roundToInt().coerceIn(MIN_KEY_HEIGHT_DP, MAX_KEY_HEIGHT_DP)
    }

    private fun number(raw: Any): Double? = when (raw) {
        is Number -> raw.toDouble()
        is String -> raw.trim().toDoubleOrNull()
        else -> null
    }

    private val heli = listOf(
        bool(ForeignSettingKind.NUMBER_ROW, "show_number_row"),
        bool(ForeignSettingKind.KEY_POPUP, "popup_on"),
        bool(ForeignSettingKind.HAPTICS, "vibrate_on"),
        intIn(ForeignSettingKind.HAPTIC_STRENGTH, HAPTIC_RANGE, "vibration_duration_settings"),
        bool(ForeignSettingKind.KEY_SOUND, "sound_on"),
        volume("keypress_sound_volume"),
        bool(ForeignSettingKind.AUTOCORRECT, "auto_correction"),
        bool(ForeignSettingKind.AUTO_CAPITALIZE, "auto_cap"),
        bool(ForeignSettingKind.DOUBLE_SPACE_PERIOD, "use_double_space_period"),
        bool(ForeignSettingKind.SUGGESTIONS, "show_suggestions"),
        // `suggest_emojis` is the current name; the others are older builds'.
        bool(ForeignSettingKind.EMOJI_SUGGESTIONS, "suggest_emojis", "show_emoji_suggestions", "emoji_suggestions"),
        bool(ForeignSettingKind.GESTURE_TYPING, "gesture_input"),
        intIn(ForeignSettingKind.LONG_PRESS_DELAY, LONG_PRESS_RANGE, "key_longpress_timeout"),
        // HeliBoard suffixes sizing keys with `_<landscape>_<folded>`, LeanType
        // with `_<landscape>` only. Portrait, unfolded, either way.
        heightScale("keyboard_height_scale_false_false", "keyboard_height_scale_false", "keyboard_height_scale"),
        bool(ForeignSettingKind.SPLIT_KEYBOARD, "split_keyboard"),
        bool(ForeignSettingKind.LONG_PRESS_HINTS, "show_hints"),
        bool(ForeignSettingKind.NUMBER_ROW_HINTS, "show_number_row_hints"),
        inverted(ForeignSettingKind.HAPTICS_RESPECT_DND, "vibrate_in_dnd_mode"),
        // The horizontal swipe starts at once; its vertical swipe goes either
        // way, where ours only hides on a swipe down, so it stays behind.
        choice(ForeignSettingKind.SPACE_SWIPE, "horizontal_space_swipe", table = HELI_SPACE_SWIPES),
        choice(ForeignSettingKind.BACKSPACE_SWIPE_WORDS, "delete_swipe_type", table = HELI_DELETE_SWIPES),
        bool(ForeignSettingKind.SYMBOLS_RETURN_ON_SPACE, "abc_after_symbol_space"),
        bool(ForeignSettingKind.SPACE_AFTER_SUGGESTION, "autospace_after_suggestion"),
        nextWordsOff("next_word_prediction"),
        bool(ForeignSettingKind.BLOCK_OFFENSIVE, "block_potentially_offensive"),
        bool(ForeignSettingKind.INLINE_EMOJI_SEARCH, "inline_emoji_search"),
        bool(ForeignSettingKind.APP_NAMES, "use_apps"),
        bool(ForeignSettingKind.SPACE_AFTER_GLIDE, "autospace_after_gesture_typing"),
        bool(ForeignSettingKind.GLIDE_SPACE_WORDS, "gesture_space_aware"),
        bool(ForeignSettingKind.GLIDE_PREVIEW, "gesture_floating_preview_text"),
        bool(ForeignSettingKind.CLIPBOARD_HISTORY, "enable_clipboard_history"),
        // Minutes, 1 to 120; past 120 is its "no limit".
        Rule(ForeignSettingKind.CLIPBOARD_EXPIRY, listOf("clipboard_history_retention_time")) { raw ->
            val n = number(raw)?.roundToInt() ?: return@Rule null
            when {
                n > HELI_RETENTION_MAX -> 0
                n >= 1 -> n
                else -> null
            }
        },
        bool(ForeignSettingKind.CLIPBOARD_SUGGEST, "suggest_clipboard_content"),
    )

    private val futo = listOf(
        bool(ForeignSettingKind.NUMBER_ROW, "pref_enable_number_row"),
        bool(ForeignSettingKind.KEY_POPUP, "popup_on"),
        bool(ForeignSettingKind.HAPTICS, "vibrate_on"),
        intIn(ForeignSettingKind.HAPTIC_STRENGTH, HAPTIC_RANGE, "vibration_duration"),
        bool(ForeignSettingKind.KEY_SOUND, "sound_on"),
        volume("key_sound_volume", "pref_keypress_sound_volume"),
        bool(ForeignSettingKind.AUTOCORRECT, "pref_key_auto_correction"),
        bool(ForeignSettingKind.AUTO_CAPITALIZE, "auto_cap"),
        bool(ForeignSettingKind.DOUBLE_SPACE_PERIOD, "pref_key_use_double_space_period"),
        bool(ForeignSettingKind.SUGGESTIONS, "show_suggestions"),
        bool(ForeignSettingKind.EMOJI_SUGGESTIONS, "suggestEmojis"),
        bool(ForeignSettingKind.GESTURE_TYPING, "gesture_input"),
        intIn(ForeignSettingKind.LONG_PRESS_DELAY, LONG_PRESS_RANGE, "pref_key_longpress_timeout"),
        bool(ForeignSettingKind.ARROW_ROW, "pref_enable_arrow_row"),
        // Its swipe and its hold each name a mode; an older build kept one
        // mode for both, read in [futoLegacySpace] when these are missing.
        choice(ForeignSettingKind.SPACE_SWIPE, "pref_spacebar_swipe_mode", table = FUTO_SPACE_SWIPES),
        choice(ForeignSettingKind.SPACE_HOLD_SWIPE, "pref_spacebar_hold_mode", table = FUTO_SPACE_HOLDS),
        choice(ForeignSettingKind.BACKSPACE_SWIPE_WORDS, "pref_backspace_mode", table = FUTO_DELETE_SWIPES),
        nextWordsOff("next_word_prediction"),
        bool(ForeignSettingKind.INLINE_AUTOFILL, "inline_autofill"),
    )

    /**
     * FlorisBoard's settings. Its long-press delay counts only when it was
     * told not to follow the system's; before that it was always its own,
     * under an older name. Its clipboard limits, space-bar swipes and emoji
     * suggestions each take two settings, and are read in [map].
     */
    private val floris = listOf(
        bool(ForeignSettingKind.NUMBER_ROW, "keyboard__number_row"),
        bool(ForeignSettingKind.KEY_POPUP, "keyboard__popup_enabled"),
        bool(ForeignSettingKind.HAPTICS, "input_feedback__haptic_enabled"),
        bool(ForeignSettingKind.KEY_SOUND, "input_feedback__audio_enabled"),
        percentVolume("input_feedback__audio_volume"),
        bool(ForeignSettingKind.AUTO_CAPITALIZE, "correction__auto_capitalization", "typing__auto_capitalization"),
        bool(ForeignSettingKind.DOUBLE_SPACE_PERIOD, "correction__double_space_period"),
        bool(ForeignSettingKind.SUGGESTIONS, "suggestion__enabled"),
        bool(ForeignSettingKind.GESTURE_TYPING, "glide__enabled"),
        intIn(
            ForeignSettingKind.LONG_PRESS_DELAY,
            LONG_PRESS_RANGE,
            "keyboard__long_press_timeout",
            gate = { it["keyboard__long_press_timeout_use_system"] == false },
        ),
        intIn(ForeignSettingKind.LONG_PRESS_DELAY, LONG_PRESS_RANGE, "keyboard__long_press_delay"),
        bool(ForeignSettingKind.LONG_PRESS_HINTS, "keyboard__long_press_key_hint_enabled"),
        bool(ForeignSettingKind.HAPTIC_ON_LONG_PRESS, "input_feedback__haptic_feat_key_long_press"),
        bool(ForeignSettingKind.VIBRATE_ON_REPEAT, "input_feedback__haptic_feat_key_repeated_action"),
        bool(ForeignSettingKind.SOUND_ON_REPEAT, "input_feedback__audio_feat_key_repeated_action"),
        choice(ForeignSettingKind.BACKSPACE_SWIPE_WORDS, "gestures__delete_key_swipe_left", table = FLORIS_DELETE_SWIPES),
        bool(ForeignSettingKind.SYMBOLS_RETURN_ON_SPACE, "keyboard__space_bar_switches_to_characters"),
        bool(ForeignSettingKind.BLOCK_OFFENSIVE, "suggestion__block_possibly_offensive"),
        bool(ForeignSettingKind.GLIDE_PREVIEW, "glide__show_preview"),
        bool(ForeignSettingKind.CLIPBOARD_HISTORY, "clipboard__history_enabled"),
        bool(ForeignSettingKind.CLIPBOARD_SUGGEST, "clipboard__suggestion_enabled", "suggestion__clipboard_content_enabled"),
    )

    /**
     * CleverKeys' settings. Its number row was a switch and is now one of
     * `no_number_row`, `no_symbols` or `symbols`, which all but the first
     * mean a number row. Its vibration length counts only when it was told
     * not to follow the system's, and its clip count only when it limits by
     * count rather than by size.
     */
    private val cleverKeys = listOf(
        Rule(ForeignSettingKind.NUMBER_ROW, listOf("number_row")) { raw ->
            when (raw) {
                "no_number_row" -> false
                "no_symbols", "symbols" -> true
                else -> boolOf(raw)
            }
        },
        bool(ForeignSettingKind.HAPTICS, "vibration_enabled"),
        intIn(ForeignSettingKind.HAPTIC_STRENGTH, HAPTIC_RANGE, "vibrate_duration", gate = { it["vibrate_custom"] == true }),
        bool(ForeignSettingKind.AUTOCORRECT, "autocorrect_enabled"),
        bool(ForeignSettingKind.AUTO_CAPITALIZE, "autocapitalisation"),
        bool(ForeignSettingKind.DOUBLE_SPACE_PERIOD, "double_space_to_period"),
        bool(ForeignSettingKind.SUGGESTIONS, "word_prediction_enabled"),
        bool(ForeignSettingKind.GESTURE_TYPING, "swipe_typing_enabled"),
        intIn(ForeignSettingKind.LONG_PRESS_DELAY, LONG_PRESS_RANGE, "longpress_timeout"),
        bool(ForeignSettingKind.HAPTIC_ON_LONG_PRESS, "haptic_long_press"),
        bool(ForeignSettingKind.CLIPBOARD_HISTORY, "clipboard_history_enabled"),
        // Minutes, kept as text; −1 never expires, as our 0 does.
        Rule(ForeignSettingKind.CLIPBOARD_EXPIRY, listOf("clipboard_history_duration")) { raw ->
            val n = number(raw)?.roundToInt() ?: return@Rule null
            when {
                n < 0 -> 0
                n == 0 -> null
                else -> n.coerceAtMost(MAX_CLIP_EXPIRY_MINUTES)
            }
        },
        Rule(
            ForeignSettingKind.CLIPBOARD_MAX_ITEMS,
            listOf("clipboard_history_limit"),
            gate = { (it["clipboard_limit_type"] ?: "count") == "count" },
            convert = ::clipItems,
        ),
    )

    /**
     * AnySoftKeyboard's settings. Its vibration is a length, 0 for none,
     * unless it was told to use the system's; its volume is a percentage,
     * used only when it was told to use its own; and its slowest long-press
     * delay is a sentinel for "never".
     */
    private val anySoftKeyboard = listOf(
        bool(ForeignSettingKind.KEY_POPUP, "key_press_preview_popup"),
        Rule(ForeignSettingKind.HAPTICS, listOf(ASK_VIBRATION), gate = ::askOwnVibration) { raw ->
            number(raw)?.let { it > 0 }
        },
        Rule(ForeignSettingKind.HAPTIC_STRENGTH, listOf(ASK_VIBRATION), gate = ::askOwnVibration) { raw ->
            number(raw)?.roundToInt()?.takeIf { it > 0 }?.coerceIn(HAPTIC_RANGE)
        },
        bool(ForeignSettingKind.KEY_SOUND, "sound_on"),
        percentVolume("custom_sound_volume", gate = { it["use_custom_sound_volume"] == true }),
        bool(ForeignSettingKind.AUTO_CAPITALIZE, "auto_caps"),
        bool(ForeignSettingKind.DOUBLE_SPACE_PERIOD, "double_space_to_period"),
        bool(ForeignSettingKind.SUGGESTIONS, "candidates_on"),
        bool(ForeignSettingKind.GESTURE_TYPING, "settings_key_gesture_typing"),
        Rule(ForeignSettingKind.LONG_PRESS_DELAY, listOf("settings_key_long_press_timeout")) { raw ->
            number(raw)?.roundToInt()?.takeIf { it in 1 until ASK_LONG_PRESS_NEVER }?.coerceIn(LONG_PRESS_RANGE)
        },
        bool(ForeignSettingKind.LONG_PRESS_HINTS, "settings_key_show_hint_text_key"),
        bool(ForeignSettingKind.HAPTIC_ON_LONG_PRESS, "settings_key_vibrate_on_long_press"),
        bool(ForeignSettingKind.SYMBOLS_RETURN_ON_SPACE, "settings_key_switch_keyboard_on_space"),
        bool(ForeignSettingKind.VOLUME_CURSOR, "settings_key_use_volume_key_for_left_right"),
        bool(ForeignSettingKind.SPACE_AFTER_SUGGESTION, "insert_space_after_word_suggestion_selection"),
    )

    private fun askOwnVibration(prefs: Map<String, Any>) = prefs["settings_key_use_system_vibration"] != true

    /**
     * Kinetica's settings, as its backup's `pref` records name them. Its
     * autocorrect is a level (`off`, `normal`, `aggressive`), of which only
     * off and on mean the same thing here; its layout mode places the board
     * (`full`, `left`, `right`, `split`, `one_handed`…), of which only split
     * and full width say whether the board is split.
     */
    private val kinetica = listOf(
        bool(ForeignSettingKind.NUMBER_ROW, "pref_number_row"),
        bool(ForeignSettingKind.HAPTICS, "pref_vibration"),
        Rule(ForeignSettingKind.AUTOCORRECT, listOf("pref_autocorrect_level")) { raw ->
            when (raw as? String) {
                "off" -> false
                "normal", "aggressive" -> true
                else -> null
            }
        },
        bool(ForeignSettingKind.AUTO_CAPITALIZE, "pref_auto_capitalize"),
        bool(ForeignSettingKind.DOUBLE_SPACE_PERIOD, "pref_double_space_period"),
        intIn(ForeignSettingKind.LONG_PRESS_DELAY, LONG_PRESS_RANGE, "pref_long_press_ms"),
        Rule(ForeignSettingKind.SPLIT_KEYBOARD, listOf("pref_layout_mode")) { raw ->
            when (raw as? String) {
                "split" -> true
                "full" -> false
                else -> null
            }
        },
    )

    /**
     * Every setting in [prefs] that has a counterpart here, in the order the
     * picker lists them. A kind appears at most once.
     */
    fun map(keyboard: ForeignKeyboard, prefs: Map<String, Any>): List<MappedSetting> {
        val rules = when (keyboard) {
            ForeignKeyboard.HELIBOARD, ForeignKeyboard.LEANTYPE -> heli
            ForeignKeyboard.FUTO -> futo
            ForeignKeyboard.FLORISBOARD -> floris
            ForeignKeyboard.CLEVERKEYS -> cleverKeys
            ForeignKeyboard.ANYSOFTKEYBOARD -> anySoftKeyboard
            ForeignKeyboard.KINETICA -> kinetica
        }
        val out = LinkedHashMap<ForeignSettingKind, MappedSetting>()
        for (rule in rules) {
            if (rule.kind in out || !rule.gate(prefs)) continue
            for (key in rule.keys) {
                val raw = prefs[key] ?: continue
                val value = rule.convert(raw) ?: continue
                out[rule.kind] = MappedSetting(rule.kind, value, key)
                break
            }
        }
        // The extras no single rule can express.
        if (ForeignSettingKind.KEY_HEIGHT !in out && keyboard == ForeignKeyboard.FUTO) {
            futoHeight(prefs)?.let { out[ForeignSettingKind.KEY_HEIGHT] = it }
        }
        if (ForeignSettingKind.SPLIT_KEYBOARD !in out && keyboard == ForeignKeyboard.FUTO) {
            futoSplit(prefs)?.let { out[ForeignSettingKind.SPLIT_KEYBOARD] = it }
        }
        if (keyboard == ForeignKeyboard.FUTO) {
            for (setting in futoLegacySpace(prefs)) out.putIfAbsent(setting.kind, setting)
        }
        if (keyboard == ForeignKeyboard.FLORISBOARD) {
            for (setting in florisPairs(prefs)) out.putIfAbsent(setting.kind, setting)
        }
        themeMode(keyboard, prefs)?.let { out[ForeignSettingKind.THEME_MODE] = it }
        if (keyboard == ForeignKeyboard.HELIBOARD || keyboard == ForeignKeyboard.LEANTYPE) {
            heliToolHolds(prefs)?.let { out[ForeignSettingKind.TOOL_HOLD_ACTIONS] = it }
        }
        return ForeignSettingKind.entries.mapNotNull { out[it] }
    }

    /**
     * FUTO's sizing is one JSON object per orientation, `keyboard_settings_portrait`,
     * holding a `heightMultiplier` among much else.
     */
    private fun futoHeight(prefs: Map<String, Any>): MappedSetting? {
        val obj = futoSizing(prefs) ?: return null
        val scale = (obj["heightMultiplier"] as? JsonPrimitive)?.doubleOrNull ?: return null
        val height = heightFromScale(scale) ?: return null
        return MappedSetting(ForeignSettingKind.KEY_HEIGHT, height, FUTO_SIZING)
    }

    private fun futoSplit(prefs: Map<String, Any>): MappedSetting? {
        val obj = futoSizing(prefs) ?: return null
        val prefersSplit = (obj["prefersSplit"] as? JsonPrimitive)?.content?.toBooleanStrictOrNull() ?: return null
        return MappedSetting(ForeignSettingKind.SPLIT_KEYBOARD, prefersSplit, FUTO_SIZING)
    }

    /**
     * FUTO's space bar before it split the swipe from the hold: one mode,
     * `pref_spacebar_mode`, where 0 swiped the cursor and held for the
     * language, 1 swiped the language and held to drag the cursor, and 2
     * moved the cursor either way.
     */
    private fun futoLegacySpace(prefs: Map<String, Any>): List<MappedSetting> {
        val mode = prefs[FUTO_LEGACY_SPACE]?.let(::number)?.roundToInt() ?: return emptyList()
        val (swipe, hold) = when (mode) {
            0 -> SpaceSwipeAction.CURSOR to null
            1 -> SpaceSwipeAction.LANGUAGE to SpaceSwipeAction.CURSOR
            2 -> SpaceSwipeAction.CURSOR to SpaceSwipeAction.CURSOR
            else -> return emptyList()
        }
        return listOfNotNull(
            MappedSetting(ForeignSettingKind.SPACE_SWIPE, swipe.name, FUTO_LEGACY_SPACE),
            hold?.let { MappedSetting(ForeignSettingKind.SPACE_HOLD_SWIPE, it.name, FUTO_LEGACY_SPACE) },
        )
    }

    /**
     * FlorisBoard's settings that take two of its own each:
     *
     * - The space bar's swipe left and swipe right, which say something here
     *   only as a pair: both moving the cursor, both switching language one
     *   way and the other, or both doing nothing. A side the backup does not
     *   hold is FlorisBoard's default for it, the cursor.
     * - Clipboard cleanup: a switch and a number of minutes (1 to 120), the
     *   switch off meaning clips are kept for good.
     * - The history's size: a switch and a count, off meaning no limit.
     * - Emoji suggestions, which follow a colon unless told to follow any
     *   word, and so are either the inline emoji search here or the emoji
     *   suggestions.
     */
    private fun florisPairs(prefs: Map<String, Any>): List<MappedSetting> = buildList {
        val left = prefs[FLORIS_SPACE_LEFT] as? String
        val right = prefs[FLORIS_SPACE_RIGHT] as? String
        if (left != null || right != null) {
            val swipe = when ((left ?: "MOVE_CURSOR_LEFT") to (right ?: "MOVE_CURSOR_RIGHT")) {
                "MOVE_CURSOR_LEFT" to "MOVE_CURSOR_RIGHT" -> SpaceSwipeAction.CURSOR
                "SWITCH_TO_PREV_SUBTYPE" to "SWITCH_TO_NEXT_SUBTYPE" -> SpaceSwipeAction.LANGUAGE
                "NO_ACTION" to "NO_ACTION" -> SpaceSwipeAction.NONE
                else -> null
            }
            val key = if (left != null) FLORIS_SPACE_LEFT else FLORIS_SPACE_RIGHT
            swipe?.let { add(MappedSetting(ForeignSettingKind.SPACE_SWIPE, it.name, key)) }
        }
        florisSwitchAndNumber(prefs, FLORIS_CLEAN_OLD, FLORIS_CLEAN_AFTER, FLORIS_CLEAN_AFTER_DEFAULT)?.let { (on, key, n) ->
            val minutes = if (!on) 0 else n.takeIf { it in 1..MAX_CLIP_EXPIRY_MINUTES }
            minutes?.let { add(MappedSetting(ForeignSettingKind.CLIPBOARD_EXPIRY, it, key)) }
        }
        florisSwitchAndNumber(prefs, FLORIS_SIZE_LIMITED, FLORIS_SIZE_LIMIT, FLORIS_SIZE_LIMIT_DEFAULT)?.let { (on, key, n) ->
            val count = if (!on) 0 else clipItems(n)?.takeIf { it > 0 }
            count?.let { add(MappedSetting(ForeignSettingKind.CLIPBOARD_MAX_ITEMS, it, key)) }
        }
        (prefs[FLORIS_EMOJI_SUGGESTIONS]?.let(::boolOf))?.let { on ->
            val kind = if (prefs[FLORIS_EMOJI_TYPE] == "INLINE_TEXT") {
                ForeignSettingKind.EMOJI_SUGGESTIONS
            } else {
                ForeignSettingKind.INLINE_EMOJI_SEARCH
            }
            add(MappedSetting(kind, on, FLORIS_EMOJI_SUGGESTIONS))
        }
    }

    /**
     * A FlorisBoard switch and the number it enables, under their current
     * names or the ones before its rename. Null when the backup holds
     * neither; a missing half is FlorisBoard's default. The key returned is
     * the one that decided it.
     */
    private fun florisSwitchAndNumber(
        prefs: Map<String, Any>,
        switch: List<String>,
        number: List<String>,
        defaultNumber: Int,
    ): Triple<Boolean, String, Int>? {
        val switchKey = switch.firstOrNull { it in prefs }
        val numberKey = number.firstOrNull { it in prefs }
        if (switchKey == null && numberKey == null) return null
        val on = switchKey?.let { prefs[it]?.let(::boolOf) } ?: true
        val n = numberKey?.let { prefs[it]?.let(::number)?.roundToInt() } ?: defaultNumber
        // Off, the switch alone decided it; on, the number did, if there was one.
        val key = if (on) numberKey ?: switchKey else switchKey
        return key?.let { Triple(on, it, n) }
    }

    private fun futoSizing(prefs: Map<String, Any>): JsonObject? {
        val text = prefs[FUTO_SIZING] as? String ?: return null
        return runCatching { Json.parseToJsonElement(text) }.getOrNull() as? JsonObject
    }

    /**
     * Light, dark or following the system, where the backup says so plainly.
     *
     * HeliBoard names its colour set: `light`, `dark` and `black` say which
     * mode outright, and `theme_auto_day_night` means it followed the system.
     * Any other name is a colour theme of its own, which comes across as a
     * theme rather than as a mode.
     */
    private fun themeMode(keyboard: ForeignKeyboard, prefs: Map<String, Any>): MappedSetting? {
        val mode: Pair<ThemeMode, String>? = when (keyboard) {
            ForeignKeyboard.HELIBOARD, ForeignKeyboard.LEANTYPE -> when {
                prefs["theme_auto_day_night"] == true -> ThemeMode.SYSTEM to "theme_auto_day_night"
                else -> when (prefs["theme_colors"] as? String) {
                    "light", "holo_white" -> ThemeMode.LIGHT to "theme_colors"
                    "dark", "darker" -> ThemeMode.DARK to "theme_colors"
                    "black" -> ThemeMode.AMOLED to "theme_colors"
                    "dynamic" -> ThemeMode.SYSTEM to "theme_colors"
                    else -> null
                }
            }
            ForeignKeyboard.FLORISBOARD -> when (prefs["theme__mode"] as? String) {
                "ALWAYS_DAY" -> ThemeMode.LIGHT to "theme__mode"
                "ALWAYS_NIGHT" -> ThemeMode.DARK to "theme__mode"
                "FOLLOW_SYSTEM", "FOLLOW_TIME" -> ThemeMode.SYSTEM to "theme__mode"
                else -> null
            }
            // Kinetica's brightness, which its theme comes across with too.
            ForeignKeyboard.KINETICA -> when (prefs["pref_theme_brightness"] as? String) {
                "light" -> ThemeMode.LIGHT to "pref_theme_brightness"
                "dark" -> ThemeMode.DARK to "pref_theme_brightness"
                "system" -> ThemeMode.SYSTEM to "pref_theme_brightness"
                else -> null
            }
            else -> null
        }
        return mode?.let { (value, key) -> MappedSetting(ForeignSettingKind.THEME_MODE, value.name, key) }
    }

    /**
     * The toolbar long presses a HeliBoard user changed (issue #639), as hold
     * bindings here.
     *
     * HeliBoard keeps them in `toolbar_custom_key_codes`, one
     * `KEY,tapCode,longPressCode` entry per customised key, `;`-separated, with
     * `null` for a code left alone (see its `readCustomKeyCodes`). Only the
     * long-press half has a home here: a tool's tap is the tool. A key nobody
     * customised holds to HeliBoard's built-in pairing, and those are the
     * pairings [DefaultToolHoldActions] already gives, so they need nothing
     * written.
     *
     * A code with no tool here (clear clipboard history, page start, the
     * gesture-data toggle) is left out, and so is HeliBoard's "repeat the key",
     * which here is the caret tools' own repeat setting rather than a binding.
     */
    internal fun heliToolHolds(prefs: Map<String, Any>): MappedSetting? {
        val text = prefs[HELI_TOOLBAR_CODES] as? String ?: return null
        val holds = LinkedHashMap<ToolbarTool, ToolHoldAction>()
        for (entry in text.split(';')) {
            val parts = entry.split(',')
            if (parts.size < 3) continue
            val tool = HELI_TOOLBAR_KEYS[parts[0].trim()] ?: continue
            val code = parts[2].trim().toIntOrNull() ?: continue
            val action = when (code) {
                HELI_UNSPECIFIED -> ToolHoldAction.None
                else -> HELI_KEY_CODES[code]?.let(ToolHoldAction::Run) ?: continue
            }
            // A tool holding to itself is a slow tap, and the pairing it
            // already has here needs no entry.
            if (action is ToolHoldAction.Run && (action.tool == tool || DefaultToolHoldActions[tool] == action.tool)) {
                continue
            }
            holds[tool] = action
        }
        if (holds.isEmpty()) return null
        return MappedSetting(ForeignSettingKind.TOOL_HOLD_ACTIONS, ToolHoldActions.encode(holds), HELI_TOOLBAR_CODES)
    }

    private const val FUTO_SIZING = "keyboard_settings_portrait"
    private const val FUTO_LEGACY_SPACE = "pref_spacebar_mode"

    private const val FLORIS_SPACE_LEFT = "gestures__space_bar_swipe_left"
    private const val FLORIS_SPACE_RIGHT = "gestures__space_bar_swipe_right"
    private val FLORIS_CLEAN_OLD = listOf("clipboard__history_auto_clean_old_enabled", "clipboard__clean_up_old")
    private val FLORIS_CLEAN_AFTER = listOf("clipboard__history_auto_clean_old_after", "clipboard__clean_up_after")
    private const val FLORIS_CLEAN_AFTER_DEFAULT = 20
    private val FLORIS_SIZE_LIMITED = listOf("clipboard__history_size_limit_enabled", "clipboard__limit_history_size")
    private val FLORIS_SIZE_LIMIT = listOf("clipboard__history_size_limit", "clipboard__max_history_size")
    private const val FLORIS_SIZE_LIMIT_DEFAULT = 20
    private const val FLORIS_EMOJI_SUGGESTIONS = "emoji__suggestion_enabled"
    private const val FLORIS_EMOJI_TYPE = "emoji__suggestion_type"

    private const val HELI_TOOLBAR_CODES = "toolbar_custom_key_codes"

    /** HeliBoard's `KeyCode.UNSPECIFIED`: a long press that does nothing. */
    private const val HELI_UNSPECIFIED = 0

    /** HeliBoard's `ToolbarKey` names that have a tool here. */
    private val HELI_TOOLBAR_KEYS: Map<String, ToolbarTool> = mapOf(
        "VOICE" to ToolbarTool.VOICE,
        "CLIPBOARD" to ToolbarTool.CLIPBOARD,
        "NUMPAD" to ToolbarTool.NUMPAD,
        "DPAD" to ToolbarTool.TEXT_EDIT,
        "UNDO" to ToolbarTool.UNDO,
        "REDO" to ToolbarTool.REDO,
        "SETTINGS" to ToolbarTool.SETTINGS,
        "SELECT_ALL" to ToolbarTool.SELECT_ALL,
        "SELECT_WORD" to ToolbarTool.SELECT_WORD,
        "COPY" to ToolbarTool.COPY,
        "CUT" to ToolbarTool.CUT,
        "PASTE" to ToolbarTool.PASTE,
        "ONE_HANDED" to ToolbarTool.ONE_HANDED,
        "FLOATING" to ToolbarTool.FLOATING,
        "SPLIT" to ToolbarTool.SPLIT,
        "INCOGNITO" to ToolbarTool.INCOGNITO,
        "AUTOCORRECT" to ToolbarTool.AUTOCORRECT,
        "EMOJI" to ToolbarTool.EMOJI,
        "LEFT" to ToolbarTool.CURSOR_LEFT,
        "RIGHT" to ToolbarTool.CURSOR_RIGHT,
        "UP" to ToolbarTool.CURSOR_UP,
        "DOWN" to ToolbarTool.CURSOR_DOWN,
        "WORD_LEFT" to ToolbarTool.CURSOR_WORD_LEFT,
        "WORD_RIGHT" to ToolbarTool.CURSOR_WORD_RIGHT,
        "PAGE_UP" to ToolbarTool.PAGE_UP,
        "PAGE_DOWN" to ToolbarTool.PAGE_DOWN,
        "FULL_LEFT" to ToolbarTool.CURSOR_HOME,
        "FULL_RIGHT" to ToolbarTool.CURSOR_END,
    )

    /** HeliBoard's `KeyCode` values a hold can name that have a tool here. */
    private val HELI_KEY_CODES: Map<Int, ToolbarTool> = mapOf(
        -233 to ToolbarTool.VOICE,
        -213 to ToolbarTool.CLIPBOARD,
        -205 to ToolbarTool.NUMPAD,
        -10054 to ToolbarTool.TEXT_EDIT,
        -131 to ToolbarTool.UNDO,
        -132 to ToolbarTool.REDO,
        -301 to ToolbarTool.SETTINGS,
        -35 to ToolbarTool.SELECT_ALL,
        -34 to ToolbarTool.SELECT_WORD,
        -31 to ToolbarTool.COPY,
        -32 to ToolbarTool.CUT,
        -33 to ToolbarTool.PASTE,
        -10002 to ToolbarTool.ONE_HANDED,
        -109 to ToolbarTool.FLOATING,
        -113 to ToolbarTool.SPLIT,
        -244 to ToolbarTool.INCOGNITO,
        -245 to ToolbarTool.AUTOCORRECT,
        -212 to ToolbarTool.EMOJI,
        -232 to ToolbarTool.HIDE_KEYBOARD,
        -21 to ToolbarTool.CURSOR_LEFT,
        -22 to ToolbarTool.CURSOR_RIGHT,
        -23 to ToolbarTool.CURSOR_UP,
        -24 to ToolbarTool.CURSOR_DOWN,
        -10015 to ToolbarTool.CURSOR_WORD_LEFT,
        -10016 to ToolbarTool.CURSOR_WORD_RIGHT,
        -10010 to ToolbarTool.PAGE_UP,
        -10011 to ToolbarTool.PAGE_DOWN,
        -27 to ToolbarTool.CURSOR_HOME,
        -28 to ToolbarTool.CURSOR_END,
    )
}
