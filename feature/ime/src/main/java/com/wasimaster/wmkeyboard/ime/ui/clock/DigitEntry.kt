package com.wasimaster.wmkeyboard.ime.ui.clock

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wasimaster.wmkeyboard.core.clock.DigitBoxes
import com.wasimaster.wmkeyboard.core.icons.symbols.automirrored.outlined.Backspace
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Check
import com.wasimaster.wmkeyboard.core.theme.FrostSurface
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.ime.R
import com.wasimaster.wmkeyboard.ime.ui.LocalKbTheme
import com.wasimaster.wmkeyboard.ime.ui.LocalKeyPressFeedback
import com.wasimaster.wmkeyboard.ime.ui.chipShape
import com.wasimaster.wmkeyboard.ime.ui.frostGlass
import com.wasimaster.wmkeyboard.ime.ui.keyFace
import com.wasimaster.wmkeyboard.ime.ui.keyLabel
import com.wasimaster.wmkeyboard.ime.ui.keyShape
import com.wasimaster.wmkeyboard.ime.ui.keysHaveFaces
import com.wasimaster.wmkeyboard.ime.ui.panelKeyBorder

/**
 * The digits of a dial typed where they stand (#1571): the boxes on the left,
 * the one in hand lit, and number keys beside them, in the height the drums
 * had. The tick goes back to the drums.
 *
 * [between] is what stands after each box: a colon, or a unit.
 */
@Composable
internal fun DigitEntry(
    boxes: DigitBoxes,
    descriptions: List<String>,
    between: (Int) -> String,
    padFirst: Boolean,
    onChange: (DigitBoxes) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: @Composable () -> Unit = {},
) {
    val kb = LocalKbTheme.current
    val feedback = LocalKeyPressFeedback.current
    Row(modifier.height(ENTRY_HEIGHT), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            boxes.values.indices.forEach { i ->
                val on = i == boxes.box
                Text(
                    boxes.text(i, pad = i > 0 || padFirst),
                    color = if (on) kb.suggestionText else kb.secondaryText,
                    style = digits(if (boxes.values.size > 2) 22.sp else 30.sp, FontWeight.Normal),
                    maxLines = 1,
                    modifier = Modifier
                        .clip(kb.chipShape())
                        .background(kb.accent.copy(alpha = if (on) 0.24f else 0.08f))
                        .semantics {
                            contentDescription = descriptions[i]
                            stateDescription = boxes.text(i)
                            selected = on
                        }
                        .clickable {
                            feedback()
                            onChange(boxes.select(i))
                        }
                        .padding(horizontal = 6.dp, vertical = 5.dp),
                )
                Text(
                    between(i),
                    color = kb.secondaryText,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(horizontal = 2.dp),
                )
            }
            trailing()
        }
        Spacer(Modifier.width(8.dp))
        DigitPad(
            onDigit = { onChange(boxes.type(it)) },
            onBackspace = { onChange(boxes.backspace()) },
            onClear = { onChange(boxes.clear()) },
            onCorner = onDone,
            accepts = boxes::accepts,
            modifier = Modifier.width(PAD_WIDTH),
        ) {
            Icon(
                Icons.Outlined.Check,
                contentDescription = stringResource(R.string.ime_clock_back_to_dial_desc),
                tint = kb.keyLabel,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/**
 * Number keys: 1 to 9, then a corner of the caller's, 0 and backspace. A hold
 * on backspace clears. These are keys, so they dress like the key grid, as the
 * calculator's do: the theme's key shape, glass and outline, and no face at
 * all where the theme's keys have none. A digit [accepts] turns down is faint
 * and does nothing.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun DigitPad(
    onDigit: (Int) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onCorner: () -> Unit,
    modifier: Modifier = Modifier,
    accepts: (Int) -> Boolean = { true },
    corner: @Composable () -> Unit,
) {
    val kb = LocalKbTheme.current
    val feedback = LocalKeyPressFeedback.current
    val shape = kb.keyShape()
    val backspace = stringResource(R.string.ime_clock_backspace_desc)
    Column(modifier.fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        listOf("123", "456", "789", "#0<").forEach { row ->
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                row.forEach { c ->
                    val live = !c.isDigit() || accepts(c.digitToInt())
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .alpha(if (live) 1f else 0.35f)
                            .clip(shape)
                            .then(if (kb.keysHaveFaces) Modifier.frostGlass(kb, shape, FrostSurface.KEYS) else Modifier)
                            .background(kb.keyFace(kb.key))
                            .panelKeyBorder(kb, shape)
                            .combinedClickable(
                                enabled = live,
                                onClick = {
                                    feedback()
                                    when (c) {
                                        '<' -> onBackspace()
                                        '#' -> onCorner()
                                        else -> onDigit(c.digitToInt())
                                    }
                                },
                                onLongClick = if (c == '<') onClear else null,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        when (c) {
                            '<' -> Icon(Icons.AutoMirrored.Outlined.Backspace, contentDescription = backspace, tint = kb.keyLabel, modifier = Modifier.size(18.dp))
                            '#' -> corner()
                            else -> Text(c.toString(), color = kb.keyLabel, style = digits(18.sp, FontWeight.Normal))
                        }
                    }
                }
            }
        }
    }
}

/** A little over the drums' height, so four rows of keys have room for a finger. */
private val ENTRY_HEIGHT = 136.dp
internal val PAD_WIDTH = 150.dp
