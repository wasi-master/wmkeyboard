package com.wasimaster.wmkeyboard.core.settings

/**
 * The stored settings in the groups a person thinks of them in, for restoring
 * some of a backup (#1796): "the languages, not the sizes".
 *
 * A list of name starts, not a flag on every setting, for the reason
 * [com.wasimaster.wmkeyboard.core.settings.sync.SyncKeys] gives: settings are
 * added weekly. The longest start that fits decides, so `font_scale` and
 * `floating_button_` need no order between the groups, and a name nothing fits
 * is [OTHER], still offered and still restored.
 */
enum class SettingGroup(val id: String, private vararg val starts: String) {
    /** Corrections, suggestions, learning, glide and the gestures on the keys. */
    TYPING(
        "typing",
        "adapt_to_taps", "add_words_to_system_dictionary", "address_bar_space", "app_name_suggestions",
        "ask_before_learning", "auto_apostrophe", "auto_capitalize", "auto_close_", "auto_space_", "autocorrect",
        "autopilot_", "backspace_", "block_offensive_words", "capital_flick", "capitals_by_app", "caps_lock_",
        "compound_units", "contact_", "context_", "continue_lists", "copy_cut_whole_field", "corrections_version",
        "curly_apostrophe", "cursor_word_", "custom_dict_version", "default_wordlist_size", "delete_", "dictionary_",
        "divided_flick_keys", "double_space_", "edge_swipe_back", "expand_user_dict_shortcuts", "flick_",
        "forward_delete_swipe", "gesture_", "grammar_", "hug_punctuation", "hw_", "hardware_keyboard_input",
        "imported_only_langs", "inline_autofill", "large_next_words", "learn_", "learned_", "letter_swipe_action",
        "lexicon_version", "lm_strength", "lowercase_flick", "mistype_tolerance", "neural_", "new_word_sightings",
        "next_word_",
        "no_letter_accents", "no_letter_symbols", "number_prediction", "octopus_", "offer_near_miss_corrections", "otp_",
        "password_manager_chip", "phrase_completion", "punctuation_", "recapitalize_", "recase_",
        "recent_word_", "register_priors", "remember_punctuation_pick", "rest_words", "retype_button",
        "revert_autocorrect_", "shift_", "show_suggestions_all_fields", "skip_typed_word", "slip_fixes", "smart_",
        "space_", "spacebar_cursor", "spell_checker_", "spelling_map_", "strip_", "suggestion", "suggestions",
        "synonym_sources", "system_smart_replies", "text_edit_", "timing_signal_strength", "typed_",
        "undo_", "use_system_dictionary", "volume_cursor", "word_", "wrap_selection_with_pair", "top_row_holds",
        "tool_keyword", "swipe_only_", "hide_composing_underline", "selection_m",
        "next_words_", "email_domain_suggestions", "one_language_per_swipe", "only_shift_lock_selects",
    ),

    /** What one key press does and feels like: vibration, sound, popups, timing. */
    KEYPRESS(
        "keypress",
        "alternate", "enter_", "feedback_", "fill_rows", "haptic", "hold_", "key_debounce", "key_popup",
        "key_repeat_", "key_sound", "layer_drag", "long_press_", "modifier_drag", "multitap_", "popup_font_scale",
        "shifted_popup_keys", "show_all_popup_keys", "cursor_tools_repeat", "redo_uses_ctrl_y", "raw_clipboard_shortcuts",
        "web_backspace_key_events", "back_hides_keyboard_first", "back_leaves_symbols",
    ),

    /** Which languages and layouts are on, and how each script types. */
    LANGUAGES(
        "languages",
        "active_layout_id", "auto_download_language_data", "auto_pair_romanized", "bengali_", "braille_table",
        "burmese_", "carry_word_on_language_switch", "chewing_", "cjk_", "conjunct_backspace", "custom_layout",
        "enabled_layout_ids", "full_width_space_languages", "globe_", "hanja_", "input_mode", "jyutping_", "kana_",
        "khipro_", "language", "layout_", "morse_", "mozc_", "native_letters_first", "numeral_", "os_language_switcher",
        "other_digits_on_symbols", "other_languages_letters", "panel_layouts", "per_app_la", "phonetic_", "picker_hidden_languages", "pinyin_",
        "raw_keys_chip_off_langs", "recent_layout_ids", "rime_", "rtl_words_from_right", "secondary_languages",
        "shortcuts_while_converting", "show_globe_key", "spacebar_language_arrows", "subtype_", "swap_comma_globe",
        "switcher_extra_stop", "transliteration_hints", "vi_",
    ),

    /** The theme in use, fonts, icons and colours. The user's own themes are a part of their own. */
    APPEARANCE(
        "appearance",
        "animation_",
        "app_colors_", "auto_theme_", "board_corner", "board_inverse_corner", "bold_key_labels", "color_vision_filter",
        "colored_tool_icons", "custom_bengali_font_name", "custom_font_name", "custom_script_font_names",
        "custom_themes", "dynamic_color", "font_axes", "font_scale", "high_contrast_keys", "hint_", "icon_",
        "key_borders", "key_corner_radius", "key_font_id", "key_label_case", "key_outlines", "keyboard_theme_id",
        "label_offset_", "legacy_font", "panel_motion", "photo_", "reduce_motion", "script_font_ids", "selection_motion",
        "spacebar_display", "spacebar_label", "spacebar_live_wpm", "theme", "tool_circle_", "tool_color_",
        "tool_icon_gradients", "tool_result_motion",
    ),

    /** Sizes, rows, where the keyboard sits, and the one-handed, split and floating forms. */
    SIZE(
        "size",
        "allow_one_handed", "allow_split", "arrow_row", "bar_order", "bottom_padding", "bottom_row_", "custom_arrow_row",
        "custom_number_row", "custom_symbol_sets", "extend_edge_keys", "fit_more_words", "floating_dock_press",
        "floating_handle_position", "floating_height_scale", "floating_keyboard", "floating_width", "floating_x",
        "floating_y", "full_bleed_", "full_height_ime_window", "full_width_bars", "hide_system_keyboard_bar",
        "key_gap_", "key_height", "keyboard_alignment", "keyboard_scale", "keyboard_width_percent", "landscape_fullscreen",
        "number_row", "numpad_", "one_handed_", "panel_height_per_tool", "panel_over_keys_", "panel_tool_heights",
        "password_symbols", "persistent_keyboard", "portrait_fullscreen", "rows_app_room_", "side_pad_", "split_",
        "symbol", "field_button_size", "web_comma_key",
    ),

    /** The toolbar, the toolbox, the floating button and the keyboard modes. */
    TOOLBAR(
        "toolbar",
        "custom_buttons", "disabled_tools", "enabled_modes", "floating_box_", "floating_button_", "keyboard_modes",
        "manual_mode_duration", "mode_", "modes_", "status_icon_", "summon_button", "toolbar_", "toolbox_",
        "tools_", "reverse_toolbar_rtl",
    ),

    /** Emoji, kaomoji, stickers and GIFs. */
    EMOJI(
        "emoji",
        "comma_as_emoji", "dynsticker_", "emoji_", "gif_", "inline_emoji_search", "kaomoji_", "media_", "semantic_",
        "sticker_", "video_gif_share_entry",
    ),

    /** The clipboard, and text expansion. The clips and the snippets are parts of their own. */
    CLIPBOARD("clipboard", "backspace_undoes_snippet", "clip_", "clipboard_", "snippet", "text_repeat_"),

    VOICE("voice", "voice_", "whisper_"),

    AI("ai", "ai_"),

    /** The options of the single tools. */
    TOOLS(
        "tools",
        "browser_", "built_in_file_manager", "calc_", "calendar_", "camera_", "compass_", "crypto_", "currency_",
        "deepl_",
        "doc_scan_", "extensions_enabled", "fancy_", "fiat_rate_providers", "files_", "flashlight_", "gallery_", "ha_",
        "handwriting_", "hijri_", "invite_", "kde_", "launcher_", "level_", "location_", "lookup_", "magnifier_", "moon_",
        "music_", "notes_", "ocr_", "offline_fallback", "paperless_", "pin_", "pp_", "provider_chains", "pw_", "qr_",
        "search_", "self_hosted_", "send_", "share_sheet_", "spd_", "todo_", "trackpad_", "translate_", "tt_",
        "unit_convert_last", "vocab_", "weather_", "wiki_",
    ),

    /** Privacy, the app lock, and what the keyboard may download. */
    PRIVACY(
        "privacy",
        "app_lock_", "auto_incognito", "automation_", "cloud_backup", "confirm_metered_downloads", "data_saver_",
        "download_mirror", "incognito", "network_log_", "password_letter_shuffle", "power_saving_", "privacy_", "screen_reader_mode",
        "secure_window", "typing_stats_enabled", "stats_version", "verify_checksums",
    ),

    /** What goes into a backup or an export and how often, and how the settings app itself behaves. */
    APP(
        "app",
        "advanced_open", "auto_backup_", "export_sections", "frequent_backup_", "onboarding_", "open_folds_limit",
        "settings_",
    ),

    /** API keys, passwords and sign-ins: [SettingsBackup.SECRET_KEYS], whatever else they belong to. */
    ACCOUNTS("accounts"),

    OTHER("other"),
    ;

    companion object {
        fun of(key: String): SettingGroup {
            if (key in SettingsBackup.SECRET_KEYS) return ACCOUNTS
            var best = OTHER
            var length = 0
            for (group in entries) {
                for (start in group.starts) {
                    if (start.length > length && key.startsWith(start)) {
                        best = group
                        length = start.length
                    }
                }
            }
            return best
        }
    }
}
