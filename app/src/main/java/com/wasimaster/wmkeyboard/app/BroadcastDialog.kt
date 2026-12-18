package com.wasimaster.wmkeyboard.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.common.R as CommonR
import com.wasimaster.wmkeyboard.core.layout.KeyAction
import com.wasimaster.wmkeyboard.core.layout.formatBroadcastExtras
import com.wasimaster.wmkeyboard.core.layout.parseBroadcastExtras
import com.wasimaster.wmkeyboard.core.ui.stringResource

/**
 * What a broadcast key, flick, hold entry or swipe sends (#1911): the intent
 * action, its extras one `name=value` a line, and a package to send it to
 * alone. Save stays off without an action, and while an extras line has no
 * name before its `=`, rather than dropping that line on the floor.
 */
@Composable
internal fun BroadcastDialog(
    initial: KeyAction.Broadcast?,
    onDismiss: () -> Unit,
    onDone: (KeyAction.Broadcast) -> Unit,
) {
    var action by remember { mutableStateOf(initial?.action.orEmpty()) }
    var extras by remember { mutableStateOf(initial?.extras?.let(::formatBroadcastExtras).orEmpty()) }
    var target by remember { mutableStateOf(initial?.target.orEmpty()) }
    val parsed = parseBroadcastExtras(extras)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.typing_finger_swipe_broadcast_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = action,
                    onValueChange = { action = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.layout_editor_broadcast_field_label)) },
                )
                OutlinedTextField(
                    value = extras,
                    onValueChange = { extras = it },
                    minLines = 2,
                    isError = parsed == null,
                    label = { Text(stringResource(R.string.layout_editor_broadcast_extras_label)) },
                    supportingText = {
                        Text(
                            stringResource(
                                if (parsed == null) {
                                    R.string.layout_editor_broadcast_extras_error
                                } else {
                                    R.string.layout_editor_broadcast_extras_hint
                                },
                            ),
                        )
                    },
                )
                OutlinedTextField(
                    value = target,
                    onValueChange = { target = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.layout_editor_broadcast_package_label)) },
                    supportingText = { Text(stringResource(R.string.layout_editor_broadcast_package_hint)) },
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { parsed?.let { onDone(KeyAction.Broadcast(action.trim(), it, target.trim())) } },
                enabled = action.isNotBlank() && parsed != null,
            ) {
                Text(stringResource(CommonR.string.common_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(CommonR.string.common_cancel)) }
        },
    )
}
