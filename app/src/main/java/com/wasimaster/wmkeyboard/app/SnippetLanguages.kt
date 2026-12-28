package com.wasimaster.wmkeyboard.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.core.script.LanguageRegistry
import com.wasimaster.wmkeyboard.core.ui.stringResource

/**
 * The languages to choose from: the ones switched on, and any in [kept] that no
 * longer is, so a snippet's choice can always be seen and taken back.
 */
@Composable
private fun languageOptions(settings: LiveSettings, kept: List<String>): List<Pair<String, String>> {
    val enabled = settings.watch { s -> s.enabledLanguages.map { it.id to it.displayName.substringBefore(" · ") } }
    val gone = kept.filter { id -> enabled.none { it.first == id } }
    return enabled + gone.map { it to LanguageRegistry.byId(it).displayName.substringBefore(" · ") }
}

/**
 * Which languages a snippet's trigger works in, on its editor. None chosen is
 * every language. Shown once there is more than one language to tell apart.
 */
@Composable
internal fun SnippetLanguagesGroup(settings: LiveSettings, languages: List<String>, onChange: (List<String>) -> Unit) {
    val options = languageOptions(settings, languages)
    if (options.size < 2 && languages.isEmpty()) return
    SettingsGroup(stringResource(R.string.rows_snippet_languages_label), level = SettingLevel.STANDARD) {
        item {
            SettingsBlock {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for ((id, name) in options) {
                        val on = id in languages
                        FilterChip(
                            selected = on,
                            onClick = { onChange(if (on) languages - id else languages + id) },
                            label = { Text(name) },
                        )
                    }
                }
                DialogNote(stringResource(R.string.rows_snippet_languages_body))
            }
        }
    }
}

/** The same choice for every snippet of a folder: left alone ([leave]), every language, or one. */
@Composable
internal fun SnippetLanguageChoice(
    settings: LiveSettings,
    selected: List<String>?,
    leave: String,
    onChange: (List<String>?) -> Unit,
) {
    val options = languageOptions(settings, emptyList())
    if (options.size < 2) return
    val every = stringResource(R.string.rows_snippet_languages_all_label)
    val choices = buildList<Pair<List<String>?, String>> {
        add(null to leave)
        add(emptyList<String>() to every)
        for ((id, name) in options) add(listOf(id) to name)
    }
    ChoiceControl(
        options = choices,
        selected = selected,
        label = stringResource(R.string.rows_snippet_languages_label),
        modifier = Modifier.padding(vertical = 6.dp),
        onChange = onChange,
    )
}
