package com.wasimaster.wmkeyboard.core.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey

/**
 * The DataStore key of [AutoTextSettings.smartPunctuationQuestionWords]
 * (#1858). Its own object because SettingsRepository's class initialiser,
 * which holds most keys, is near its size limit.
 */
internal object QuestionWordsPrefs {
    private val WORDS = stringPreferencesKey("smart_punctuation_question_words")

    /** As stored, or null when it never was. */
    fun words(p: Preferences): String? = p[WORDS]

    fun setWords(p: MutablePreferences, value: String) {
        p[WORDS] = tidy(value)
    }

    /** One word after another, lower case, each once, split at spaces and commas. */
    fun tidy(value: String): String =
        value.split(',', ' ', '\n', '\t', '،').map { it.trim().lowercase() }.filter { it.isNotEmpty() }
            .distinct().joinToString(" ")
}
