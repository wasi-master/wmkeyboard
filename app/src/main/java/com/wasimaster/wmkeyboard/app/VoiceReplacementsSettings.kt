package com.wasimaster.wmkeyboard.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.common.R as CommonR
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Add
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Delete
import com.wasimaster.wmkeyboard.core.settings.SettingsRepository
import com.wasimaster.wmkeyboard.core.voice.VoiceReplacements
import com.wasimaster.wmkeyboard.core.voice.VoiceReplacements.Rule
import kotlinx.coroutines.launch

/**
 * The user's own word replacements for dictation (#1731): a row per pair,
 * pressed to change it, swiped or its bin pressed to delete it, and a row
 * that adds one. Every engine's words go through them, so the group shows
 * whichever engine is picked.
 */
@Composable
internal fun VoiceReplacementsGroup(repository: SettingsRepository, settings: LiveSettings) {
    val scope = rememberCoroutineScope()
    val stored = settings.watch { it.voiceBar.wordReplacements }
    val rules = remember(stored) { VoiceReplacements.parse(stored) }
    // The pair being edited; a blank one is a new pair.
    var editing by remember { mutableStateOf<Rule?>(null) }

    fun save(updated: List<Rule>) {
        scope.launch { repository.setVoiceWordReplacements(VoiceReplacements.format(updated)) }
    }

    SettingsGroup(
        stringResource(R.string.voice_replace_group),
        highlightKey = R.string.voice_replace_group,
        info = stringResource(R.string.voice_replace_info),
        foldKey = "voice_replace",
    ) {
        for (rule in rules) {
            item(key = rule.from) {
                val deleteDesc = stringResource(R.string.voice_replace_delete_desc, rule.from)
                WmRow(
                    title = rule.from,
                    subtitle = rule.to.ifEmpty { stringResource(R.string.voice_replace_dropped) },
                    swipeActions = listOf(deleteSwipeAction(deleteDesc) { save(rules - rule) }),
                    trailing = {
                        IconButton(onClick = { save(rules - rule) }) {
                            Icon(Icons.Outlined.Delete, contentDescription = deleteDesc)
                        }
                    },
                    onClick = { editing = rule },
                )
            }
        }
        if (rules.size < VoiceReplacements.MAX_RULES) {
            item {
                WmRow(
                    title = stringResource(R.string.voice_replace_add_title),
                    subtitle = stringResource(R.string.voice_replace_add_subtitle),
                    icon = Icons.Outlined.Add,
                    onClick = { editing = Rule("", "") },
                )
            }
        }
    }

    editing?.let { rule ->
        VoiceReplacementDialog(
            rule = rule,
            onSave = { edited ->
                // An edit keeps the pair's place; a new pair goes last. A pair
                // for the same words replaces the old one ([VoiceReplacements.parse]).
                val updated = if (rule.from.isEmpty()) rules + edited else rules.map { if (it == rule) edited else it }
                save(updated)
                editing = null
            },
            onDelete = if (rule.from.isEmpty()) {
                null
            } else {
                {
                    save(rules - rule)
                    editing = null
                }
            },
            onDismiss = { editing = null },
        )
    }
}

/** Adds or changes one pair; [onDelete] is null for a new one. */
@Composable
private fun VoiceReplacementDialog(
    rule: Rule,
    onSave: (Rule) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    var from by remember { mutableStateOf(rule.from) }
    var to by remember { mutableStateOf(rule.to) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(
                    if (rule.from.isEmpty()) R.string.voice_replace_new_title else R.string.voice_replace_edit_title,
                ),
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = from,
                    onValueChange = { from = it.replace('\n', ' ').replace('\t', ' ') },
                    label = { Text(stringResource(R.string.voice_replace_from_label)) },
                    supportingText = { Text(stringResource(R.string.voice_replace_from_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = to,
                    onValueChange = { to = it.replace('\n', ' ').replace('\t', ' ') },
                    label = { Text(stringResource(R.string.voice_replace_to_label)) },
                    supportingText = { Text(stringResource(R.string.voice_replace_to_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = from.isNotBlank(),
                onClick = { onSave(Rule(from.trim(), to.trim())) },
            ) { Text(stringResource(CommonR.string.common_save)) }
        },
        dismissButton = {
            Row {
                if (onDelete != null) {
                    TextButton(onClick = onDelete) { Text(stringResource(CommonR.string.common_delete)) }
                }
                TextButton(onClick = onDismiss) { Text(stringResource(CommonR.string.common_cancel)) }
            }
        },
    )
}
