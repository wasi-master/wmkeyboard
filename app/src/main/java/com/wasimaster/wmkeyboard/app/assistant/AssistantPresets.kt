package com.wasimaster.wmkeyboard.app.assistant

import androidx.annotation.StringRes
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings

/**
 * The ready-made requests an empty conversation offers (#1798), each with the
 * settings it usually comes down to and the value that would suit.
 *
 * The list is a starting point for the model, which reads it beside what the
 * settings hold now and proposes the ones that fit. It is also the whole
 * answer when no model can give one: the same changes are put up as cards, so
 * "Maximise privacy" works offline and with no AI set up. Either way they are
 * proposals, and only the user's Apply writes one.
 */
internal enum class AssistantPreset(@StringRes val titleRes: Int, private vararg val wants: Pair<String, String>) {
    /** Fewer rows, fewer marks on the keys, fewer tools on the bar. */
    SIMPLIFY(
        R.string.settings_assistant_preset_simplify,
        "number_row" to "false",
        "arrow_row" to "false",
        "symbol_row_enabled" to "false",
        "dictionary_bar_enabled" to "false",
        "recent_word_bar" to "false",
        "emoji_bar_mode" to "OFF",
        "second_toolbar" to "false",
        "long_press_hints" to "false",
        "live_wpm_on_spacebar" to "false",
        "suggestion_slot_count" to "3",
        "toolbar_tools" to "EMOJI, CLIPBOARD, SETTINGS",
    ),

    /** Nothing learned, nothing kept that need not be, nothing fetched that was not asked for. */
    PRIVACY(
        R.string.settings_assistant_preset_privacy,
        "auto_incognito" to "true",
        "learn_from_typing" to "false",
        "secure_window" to "true",
        "clipboard_detect_sensitive" to "true",
        "clipboard_sensitive_handling" to "NEVER_SAVE",
        "incognito_pauses_clipboard" to "true",
        "clipboard_strip_media_metadata" to "true",
        "clipboard_link_previews" to "false",
        "qr_scan_link_previews" to "false",
        "typing_stats_enabled" to "false",
        "ai_memory_enabled" to "false",
        "ai_strip_suggest" to "false",
        "camera_location_stamp" to "false",
        "location_lookup_address" to "false",
        "dictionary_auto_lookup" to "false",
        "weather_auto_fetch" to "false",
        "currency_auto_fetch" to "false",
        "voice_system_on_device" to "true",
        "add_words_to_system_dictionary" to "false",
    ),

    /** Keys within a thumb's reach, and words without reaching for each letter. */
    ONE_HANDED(
        R.string.settings_assistant_preset_one_handed,
        "one_handed_mode" to "RIGHT",
        "one_handed_portrait_only" to "true",
        "glide_typing" to "true",
        "two_thumb_typing" to "false",
        "number_row" to "false",
    ),

    /** The characters code is made of at hand, and nothing rewriting it. */
    CODING(
        R.string.settings_assistant_preset_coding,
        "number_row" to "true",
        "symbol_row_enabled" to "true",
        "arrow_row" to "true",
        "auto_close_brackets" to "true",
        "autocorrect" to "false",
        "auto_capitalize" to "false",
        "space_after_punctuation" to "false",
        "space_after_suggestion" to "false",
        "auto_apostrophe" to "false",
        "curly_apostrophe" to "false",
    ),
    ;

    /** The settings this request comes down to that [settings] do not already hold, with the value each would get. */
    fun wanting(settings: KeyboardSettings): List<Pair<AssistantSetting, String>> = wants.mapNotNull { (name, raw) ->
        val setting = AssistantSetting.byName(name) ?: return@mapNotNull null
        val value = setting.parse(raw) ?: return@mapNotNull null
        (setting to value).takeIf { setting.read(settings) != value }
    }

    /** Every name this request lists, for the test that holds them to real settings. */
    internal val names: List<Pair<String, String>> get() = wants.toList()
}
