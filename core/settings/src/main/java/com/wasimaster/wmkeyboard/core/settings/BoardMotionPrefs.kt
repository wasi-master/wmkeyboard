package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey

/**
 * The DataStore keys of how a spacebar swipe moves the cursor, of which Shift
 * selects, of a language swipe that stops at one language, and of the side
 * padding that moves only the letters. Their own object because
 * SettingsRepository's class initialiser, which holds most keys, is near its
 * size limit.
 */
internal object BoardMotionPrefs {
    private val CURSOR_MOTION = stringPreferencesKey("space_cursor_motion")
    private val CURSOR_FIVE_ZONE = booleanPreferencesKey("space_cursor_five_zone")
    private val CURSOR_STAYS_AT_EDGE = booleanPreferencesKey("space_cursor_stays_at_edge")
    private val ONLY_SHIFT_LOCK_SELECTS = booleanPreferencesKey("only_shift_lock_selects")
    private val ONE_LANGUAGE_PER_SWIPE = booleanPreferencesKey("one_language_per_swipe")
    private val SIDE_PAD_LETTERS_ONLY = booleanPreferencesKey("side_pad_letters_only")

    /** [TextEditingSettings.spaceCursorMotion] as stored, or null when it never was. */
    fun cursorMotion(p: Preferences): SpaceCursorMotion? =
        p[CURSOR_MOTION]?.let { name -> SpaceCursorMotion.entries.firstOrNull { it.name == name } }

    fun setCursorMotion(p: MutablePreferences, value: SpaceCursorMotion) {
        p[CURSOR_MOTION] = value.name
    }

    /** [TextEditingSettings.spaceCursorFiveZone] as stored, or null when it never was. */
    fun cursorFiveZone(p: Preferences): Boolean? = p[CURSOR_FIVE_ZONE]

    fun setCursorFiveZone(p: MutablePreferences, value: Boolean) {
        p[CURSOR_FIVE_ZONE] = value
    }

    /** [TextEditingSettings.spaceCursorStaysAtEdge] as stored, or null when it never was. */
    fun cursorStaysAtEdge(p: Preferences): Boolean? = p[CURSOR_STAYS_AT_EDGE]

    fun setCursorStaysAtEdge(p: MutablePreferences, value: Boolean) {
        p[CURSOR_STAYS_AT_EDGE] = value
    }

    /** [TextEditingSettings.onlyShiftLockSelects] as stored, or null when it never was. */
    fun onlyShiftLockSelects(p: Preferences): Boolean? = p[ONLY_SHIFT_LOCK_SELECTS]

    fun setOnlyShiftLockSelects(p: MutablePreferences, value: Boolean) {
        p[ONLY_SHIFT_LOCK_SELECTS] = value
    }

    /** [LayoutBehaviorSettings.oneLanguagePerSwipe] as stored, or null when it never was. */
    fun oneLanguagePerSwipe(p: Preferences): Boolean? = p[ONE_LANGUAGE_PER_SWIPE]

    fun setOneLanguagePerSwipe(p: MutablePreferences, value: Boolean) {
        p[ONE_LANGUAGE_PER_SWIPE] = value
    }

    /** [LayoutBehaviorSettings.sidePadLettersOnly] as stored, or null when it never was. */
    fun sidePadLettersOnly(p: Preferences): Boolean? = p[SIDE_PAD_LETTERS_ONLY]

    fun setSidePadLettersOnly(p: MutablePreferences, value: Boolean) {
        p[SIDE_PAD_LETTERS_ONLY] = value
    }
}
