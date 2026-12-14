package com.wasimaster.wmkeyboard.ime.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Close
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.FirstPage
import com.wasimaster.wmkeyboard.core.tools.NoteLines
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.ime.R
import kotlinx.coroutines.launch

/**
 * Every line of the note or clip a note-line chip's line is from (#1099), in
 * the chip's place, so a quote can start from its first line when a later one
 * is all that was remembered. It opens at the chip's own line, which is
 * marked; a press on any line types that one instead, and the chip goes on
 * from there. One button goes back to the first line, as a note can have
 * hundreds, and the other closes the list.
 */
@Composable
internal fun NoteLinePicker(spot: NoteLines.Spot, modifier: Modifier = Modifier, onClose: () -> Unit) {
    val kb = LocalKbTheme.current
    val feedback = LocalKeyPressFeedback.current
    val onPick = LocalAiSuggest.current.onSmartLine
    val scope = rememberCoroutineScope()
    val list = rememberLazyListState(initialFirstVisibleItemIndex = spot.line)
    val tint = kb.accent
    val shape = kb.chipShape()
    StripChipFrame(modifier) { m ->
        Row(modifier = Modifier.fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
            PickerButton(
                icon = Icons.Outlined.FirstPage,
                description = stringResource(R.string.ime_smart_lines_first_desc),
                size = m.close + 2.dp,
                // The first line is at the right where the strip reads from there.
                flipped = LocalLayoutDirection.current == LayoutDirection.Rtl,
            ) {
                feedback()
                scope.launch { list.scrollToItem(0) }
            }
            LazyRow(
                state = list,
                modifier = Modifier.weight(1f).fillMaxHeight(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items(spot.size) { index ->
                    val own = index == spot.line
                    Row(
                        modifier = Modifier
                            .fillMaxHeight()
                            .padding(vertical = m.padding)
                            .widthIn(max = 240.dp)
                            .clip(shape)
                            .background(tint.copy(alpha = if (kb.dark) 0.20f else 0.11f))
                            .border(if (own) 2.dp else 1.dp, tint.copy(alpha = if (own) 0.8f else 0.32f), shape)
                            .semantics { selected = own }
                            .clickable {
                                feedback()
                                onPick(spot, index)
                            }
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = (index + 1).toString(),
                            color = kb.secondaryText,
                            fontSize = (11f * m.textScale).sp,
                            maxLines = 1,
                        )
                        Text(
                            // The start of it is all that fits, and all that is laid out.
                            text = spot.textAt(index).take(PICKER_LINE_CHARS),
                            color = tint,
                            fontSize = (13f * m.textScale).sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            PickerButton(Icons.Outlined.Close, stringResource(R.string.ime_smart_lines_close_desc), m.close + 2.dp) {
                feedback()
                onClose()
            }
        }
    }
}

@Composable
private fun PickerButton(
    icon: ImageVector,
    description: String,
    size: Dp,
    flipped: Boolean = false,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxHeight()
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = description,
            tint = LocalKbTheme.current.accent.copy(alpha = 0.85f),
            modifier = Modifier.size(size).scale(scaleX = if (flipped) -1f else 1f, scaleY = 1f),
        )
    }
}

/** More of a line than its 240dp can show. */
private const val PICKER_LINE_CHARS = 120
