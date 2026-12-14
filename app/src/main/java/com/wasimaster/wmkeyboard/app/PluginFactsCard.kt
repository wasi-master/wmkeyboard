package com.wasimaster.wmkeyboard.app

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Block
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.CheckCircle
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.ToggleOn
import com.wasimaster.wmkeyboard.core.plugins.PluginPermission
import com.wasimaster.wmkeyboard.core.ui.stringResource

/**
 * What a plugin can and cannot do, built from [PluginPermission.all] so the
 * list cannot drift from what the sandbox enforces: what every plugin may do,
 * what one may do if it lists it before install, what waits for the user's
 * switch, and what none may do whatever it lists.
 *
 * Closed until asked for (#1676). It was four open groups above the user's
 * own plugins, a screen and a half of the same lines to scroll past on every
 * visit to manage them. Opened, it stays open while the screen is kept, and
 * the next visit starts closed again. Not at the Simple depth, where the
 * groups it replaces were not shown either.
 */
@Composable
internal fun PluginFactsCard() {
    if (!LocalSettingsDepth.current.depth.shows(SettingLevel.STANDARD)) return
    val listed = PluginPermission.all.filter { !it.isRisky }
    val risky = PluginPermission.all.filter { it.isRisky }
    val yes = MaterialTheme.colorScheme.primary
    ExpandableCard(title = stringResource(R.string.plugins_facts_title)) {
        Text(
            stringResource(R.string.plugins_facts_info_v5),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        PluginFact(stringResource(R.string.plugins_fact_always_panel), Icons.Outlined.CheckCircle, yes)
        PluginFact(stringResource(R.string.plugins_fact_always_tile), Icons.Outlined.CheckCircle, yes)
        FactsHeading(stringResource(R.string.plugins_facts_listed_title))
        for (permission in listed) PluginFact(stringResource(permission.labelRes), Icons.Outlined.CheckCircle, yes)
        FactsHeading(stringResource(R.string.plugins_facts_granted_title))
        for (permission in risky) {
            PluginFact(stringResource(permission.labelRes), Icons.Outlined.ToggleOn, MaterialTheme.colorScheme.tertiary)
        }
        FactsHeading(stringResource(R.string.plugins_facts_never_title))
        for (res in NeverFacts) PluginFact(stringResource(res), Icons.Outlined.Block, MaterialTheme.colorScheme.error)
    }
    Spacer(Modifier.height(12.dp))
}

private val NeverFacts = listOf(
    R.string.plugins_fact_never_typing,
    R.string.plugins_fact_never_watch,
    R.string.plugins_fact_never_private,
    R.string.plugins_fact_never_background,
    R.string.plugins_fact_never_code,
)

/** One list's heading inside the card, lined up with the rows' text. */
@Composable
private fun FactsHeading(text: String) {
    SectionHeader(text, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp))
}

@Composable
private fun PluginFact(text: String, icon: ImageVector, tint: Color) {
    WmRow(
        title = text,
        leading = { Icon(icon, contentDescription = null, tint = tint) },
    )
}
