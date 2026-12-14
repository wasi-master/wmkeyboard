package com.wasimaster.wmkeyboard.ime.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Add
import com.wasimaster.wmkeyboard.core.settings.ToolKey
import com.wasimaster.wmkeyboard.core.theme.FrostSurface
import com.wasimaster.wmkeyboard.core.ui.FitWordsText
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.ime.KeyboardUiState
import com.wasimaster.wmkeyboard.ime.R

/**
 * Whether the toolbox grid ends in the "+" (#1475): at its top level only,
 * with no search, open folder or drag ([busy]), and only while the grid leaves
 * out a tool it could show and the cell is not switched off.
 */
internal fun toolboxAddCellShown(state: KeyboardUiState, busy: Boolean): Boolean =
    !busy && state.settings.toolbox.addCell && toolboxLeavesToolsOut(state)

/**
 * Whether a tool is out of the toolbox grid only because it was hidden from
 * it ([com.wasimaster.wmkeyboard.core.settings.ToolboxSettings.hiddenTools]):
 * switched on, usable here and not pinned to a bar. Those are the tools
 * Arrange the toolbox lists switched off, so the "+" that opens it has
 * something to put back. Tools switched off under Tools do not count, since
 * that page does not list them.
 */
internal fun toolboxLeavesToolsOut(state: KeyboardUiState): Boolean {
    val settings = state.settings
    val hidden = settings.toolbox.hiddenTools
    if (hidden.isEmpty()) return false
    val pinned = settings.toolbarTools.toSet() +
        (if (settings.toolbarBehavior.secondRow) settings.toolbarBehavior.secondRowTools else emptyList())
    return settings.toolboxOrder.any {
        it in hidden && it !is ToolKey.Folder && it !in pinned && toolShown(it, state)
    }
}

/** A toolbox pill's height: the tools' own pills are drawn at the same. */
private val AddPillHeight = 44.dp

/** The round tool button's side in the grid, as [ToolCircle] draws it there when bare. */
private val AddCircleSide = 38.dp

/**
 * The "+" after the last toolbox cell (#1475): opens Arrange the toolbox in
 * Settings, where a tool left out of the grid is switched back on. Drawn as a
 * resting tool in the grid's own shape, icon and caption or pill, so it lines
 * up with the cells before it. The grid's gesture handler finds no tool under
 * it, so the tap is this cell's own, and it cannot be dragged.
 */
@Composable
internal fun ToolboxAddCell(
    pills: Boolean,
    /** The caption size the tools' names use. */
    labelSize: TextUnit,
    /** The vertical room every icon cell keeps around itself. */
    cellSpacing: Dp,
    /** The pills' corner radius. */
    pillRadius: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val kb = LocalKbTheme.current
    val label = stringResource(R.string.ime_toolbox_add_label)
    if (pills) {
        val shape = RoundedCornerShape(pillRadius)
        Row(
            modifier = modifier
                .padding(horizontal = 3.dp, vertical = 3.dp)
                .fillMaxWidth()
                .height(AddPillHeight)
                .clip(shape)
                .frostGlass(kb, shape, FrostSurface.TOOLS)
                .background(kb.toolCircle, shape)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(start = 10.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Outlined.Add,
                contentDescription = null,
                tint = kb.toolbarIcon,
                modifier = Modifier.size(22.dp),
            )
            Text(
                label,
                fontSize = labelSize,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = kb.toolbarIcon,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 8.dp),
            )
        }
        return
    }
    val shape = kb.toolShape()
    val outline = if (kb.toolBorder != null && kb.toolBorderWidthDp > 0f) {
        Modifier.border(kb.toolBorderWidthDp.dp, kb.toolBorder, shape)
    } else {
        Modifier
    }
    Column(
        modifier = modifier
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = cellSpacing),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(AddCircleSide)
                .clip(shape)
                .then(if (kb.toolRadiusDp > 0) Modifier.frostGlass(kb, shape, FrostSurface.TOOLS) else Modifier)
                .background(if (kb.toolRadiusDp > 0) kb.toolCircle else Color.Transparent, shape)
                .then(outline),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Outlined.Add,
                contentDescription = null,
                tint = kb.toolbarIcon,
                modifier = Modifier.size(kb.toolIconSizeDp.dp),
            )
        }
        FitWordsText(
            label,
            style = LocalTextStyle.current.copy(fontSize = labelSize),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            lines = 2,
            modifier = Modifier
                .padding(top = 4.dp, start = 2.dp, end = 2.dp)
                .fillMaxWidth(),
        )
    }
}
