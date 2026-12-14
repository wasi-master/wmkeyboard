package com.wasimaster.wmkeyboard.ime.ui.files

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Autorenew
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Check
import com.wasimaster.wmkeyboard.core.plugins.PluginSettingSpec
import com.wasimaster.wmkeyboard.core.theme.FrostSurface
import com.wasimaster.wmkeyboard.core.ui.pluralStringResource
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.ime.R
import com.wasimaster.wmkeyboard.ime.files.ConvertChoice
import com.wasimaster.wmkeyboard.ime.files.ConvertUi
import com.wasimaster.wmkeyboard.ime.files.FileAction
import com.wasimaster.wmkeyboard.ime.ui.LocalKbTheme
import com.wasimaster.wmkeyboard.ime.ui.ToolPanelChip
import com.wasimaster.wmkeyboard.ime.ui.cardShape
import com.wasimaster.wmkeyboard.ime.ui.chipBorder
import com.wasimaster.wmkeyboard.ime.ui.clock.PillButton
import com.wasimaster.wmkeyboard.ime.ui.frostGlass
import com.wasimaster.wmkeyboard.ime.ui.maxContrastOn

/** The Convert card over the files (#1663), behind a scrim that a tap clears. */
@Composable
internal fun ConvertOverlay(convert: ConvertUi?, act: (FileAction) -> Unit) {
    Scrimmed(convert != null, onDismiss = { act(FileAction.CloseConvert) }) {
        convert?.let { ConvertCard(it, Modifier.align(Alignment.Center), act) }
    }
}

/**
 * The plugin converters that take every picked file, one row each: a tap
 * converts, or first shows the converter's options when it has some.
 */
@Composable
private fun ConvertCard(ui: ConvertUi, modifier: Modifier, act: (FileAction) -> Unit) {
    val kb = LocalKbTheme.current
    val shape = kb.cardShape()
    val picked = ui.choices.getOrNull(ui.picked)
    Column(
        modifier
            .padding(horizontal = 18.dp)
            .clip(shape)
            .frostGlass(kb, shape, FrostSurface.CARDS)
            .background(kb.popup)
            .chipBorder(kb, shape)
            // A tap on the card is not a tap on the scrim behind it.
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
            .padding(16.dp),
    ) {
        val title = picked?.name ?: pluralStringResource(R.plurals.ime_files_convert_title, ui.files, ui.files)
        Text(title, color = kb.popupText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(6.dp))
        Column(Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState())) {
            when {
                picked != null -> picked.options.forEach { option -> OptionRow(option, ui.values[option.key].orEmpty(), act) }
                ui.choices.isEmpty() -> Text(stringResource(R.string.ime_files_convert_none), color = kb.popupText, fontSize = 13.sp)
                else -> ui.choices.forEachIndexed { index, choice -> ChoiceRow(choice) { act(FileAction.PickConverter(index)) } }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.align(Alignment.End), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PillButton(stringResource(R.string.ime_files_convert_cancel)) { act(FileAction.CloseConvert) }
            if (picked != null) {
                PillButton(stringResource(R.string.ime_files_convert), primary = true) { act(FileAction.RunConvert) }
            }
        }
    }
}

@Composable
private fun ChoiceRow(choice: ConvertChoice, onClick: () -> Unit) {
    val kb = LocalKbTheme.current
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick).padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Autorenew, contentDescription = null, tint = kb.accent, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(choice.name, color = kb.popupText, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                stringResource(R.string.ime_files_convert_row, choice.to, choice.plugin),
                color = kb.secondaryText,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** One option: a switch as a tick box, a choice as a row of chips. */
@Composable
private fun OptionRow(option: PluginSettingSpec, value: String, act: (FileAction) -> Unit) {
    val kb = LocalKbTheme.current
    if (option.type == PluginSettingSpec.TYPE_SWITCH) {
        val on = value == "true"
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp))
                .clickable { act(FileAction.SetConvertOption(option.key, (!on).toString())) }
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(18.dp).clip(RoundedCornerShape(4.dp)).background(if (on) kb.accent else kb.chip),
                contentAlignment = Alignment.Center,
            ) {
                if (on) Icon(Icons.Outlined.Check, contentDescription = null, tint = maxContrastOn(kb.accent), modifier = Modifier.size(13.dp))
            }
            Spacer(Modifier.width(8.dp))
            OptionLabel(option, Modifier.weight(1f))
        }
        return
    }
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        OptionLabel(option, Modifier)
        Spacer(Modifier.height(4.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            option.options.forEach { choice ->
                ToolPanelChip(choice, selected = choice == value) { act(FileAction.SetConvertOption(option.key, choice)) }
            }
        }
    }
}

@Composable
private fun OptionLabel(option: PluginSettingSpec, modifier: Modifier) {
    val kb = LocalKbTheme.current
    Column(modifier) {
        Text(option.label, color = kb.popupText, fontSize = 13.sp)
        if (option.summary.isNotBlank()) Text(option.summary, color = kb.secondaryText, fontSize = 11.5.sp)
    }
}
