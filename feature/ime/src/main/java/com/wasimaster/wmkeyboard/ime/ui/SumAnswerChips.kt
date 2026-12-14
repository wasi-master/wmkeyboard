package com.wasimaster.wmkeyboard.ime.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Tune
import com.wasimaster.wmkeyboard.core.tools.SmartSuggest
import com.wasimaster.wmkeyboard.core.tools.SumAnswers
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.ime.R

/**
 * A sum's two chips (#1651), in the place of the one chip that shows the sum
 * and both its answers: "=6" adds the answer after the sum, and "→6" puts it
 * in the sum's place. The button after them opens the tool, as on the one
 * chip, and goes when the answers need its room.
 *
 * The two share the width evenly. A strip that reads from the right puts Add
 * on the right and turns the arrow to the left, at its answer.
 */
@Composable
internal fun SumAnswerChips(
    hit: SmartSuggest.SmartHit,
    sum: SumAnswers,
    reduceMotion: Boolean,
    canOpen: Boolean,
    modifier: Modifier,
    onOpen: () -> Unit,
    /** A hold on either chip: the sum's chips go for this sum (#1715). */
    onLongPress: (() -> Unit)? = null,
) {
    val feedback = LocalKeyPressFeedback.current
    val onSum = LocalAiSuggest.current.onSumChip
    val hold = onLongPress?.let { held -> { feedback(); held() } }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    // Scale-in on arrival only; another sum changes the chips in place.
    val appear = remember { Animatable(if (reduceMotion) 1f else 0.92f) }
    LaunchedEffect(Unit) {
        if (!reduceMotion) appear.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
    }
    // The whole answer, then one with two decimals, marked "~", where it has more.
    val answers = remember(hit) { hit.tiers.map { it.result }.distinct().ifEmpty { listOf(sum.answer) } }
    StripChipFrame(modifier) { m ->
        BoxWithConstraints(Modifier.fillMaxHeight(), propagateMinConstraints = true) {
            val opens = canOpen && maxWidth >= SumOpenMinWidth
            val taken = if (opens) SumOpenWidth + SumChipGap * 2 else SumChipGap
            val room = (maxWidth - taken) / 2 - SumChipPadding * 2
            Row(
                modifier = Modifier
                    .fillMaxHeight()
                    .padding(vertical = m.padding)
                    .graphicsLayer {
                        scaleX = appear.value
                        scaleY = appear.value
                        alpha = appear.value
                    },
                horizontalArrangement = Arrangement.spacedBy(SumChipGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SumChip(
                    mark = sum.addMark,
                    answers = answers,
                    room = room,
                    textScale = m.textScale,
                    description = stringResource(R.string.ime_smart_sum_add_desc, sum.addMark + sum.answer),
                    modifier = Modifier.weight(1f),
                    onLongClick = hold,
                ) {
                    feedback()
                    onSum(sum, true)
                }
                SumChip(
                    mark = SumAnswers.replaceMark(rtl),
                    answers = answers,
                    room = room,
                    textScale = m.textScale,
                    description = stringResource(R.string.ime_smart_sum_replace_desc, sum.answer),
                    modifier = Modifier.weight(1f),
                    onLongClick = hold,
                ) {
                    feedback()
                    onSum(sum, false)
                }
                if (opens) {
                    Row(
                        modifier = Modifier
                            .width(SumOpenWidth)
                            .sumChipFace(LocalKbTheme.current)
                            .clickable {
                                feedback()
                                onOpen()
                            },
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Outlined.Tune,
                            contentDescription = stringResource(R.string.ime_smart_open_tool, toolLabel(hit.tool)),
                            tint = LocalKbTheme.current.accent.copy(alpha = 0.85f),
                            modifier = Modifier.size(m.close + 2.dp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * One of them: [mark], then the first of [answers] that fits in [room], each
 * tried at full size before any is tried smaller. When none fits, the last
 * one is cut off at its end and the mark stays. [description] is all a screen
 * reader says, so it never reads out the arrow.
 */
@Composable
private fun SumChip(
    mark: String,
    answers: List<String>,
    room: Dp,
    textScale: Float,
    description: String,
    modifier: Modifier,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val kb = LocalKbTheme.current
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    // Left to right whatever the strip does, so a minus stays in front of its
    // number. The mark is a text of its own, which the row puts on its side.
    val style = LocalTextStyle.current.copy(fontWeight = FontWeight.SemiBold, textDirection = TextDirection.Ltr)
    val (answer, shownStyle) = remember(mark, answers, room, textScale, style, density) {
        val width = with(density) { room.toPx() }
        fun fits(text: String, sized: TextStyle): Boolean {
            val marked = measurer.measure(AnnotatedString(mark), sized, maxLines = 1).size.width
            return marked + measurer.measure(AnnotatedString(text), sized, maxLines = 1).size.width <= width
        }
        val sizes = SumTextSizes.map { style.copy(fontSize = (it * textScale).sp) }
        sizes.firstNotNullOfOrNull { sized -> answers.firstOrNull { fits(it, sized) }?.let { it to sized } }
            ?: (answers.last() to sizes.last())
    }
    Row(
        modifier = modifier
            .sumChipFace(kb)
            .combinedClickable(role = Role.Button, onLongClick = onLongClick, onClick = onClick)
            .semantics { contentDescription = description }
            .padding(horizontal = SumChipPadding),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (mark.isNotEmpty()) {
            Text(mark, color = kb.accent, style = shownStyle, maxLines = 1, modifier = Modifier.clearAndSetSemantics { })
        }
        Text(
            text = answer,
            color = kb.accent,
            style = shownStyle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false).clearAndSetSemantics { },
        )
    }
}

/** The fill and outline the other answer chips have. */
private fun Modifier.sumChipFace(kb: KbTheme): Modifier {
    val shape = kb.chipShape()
    return fillMaxHeight()
        .clip(shape)
        .background(kb.accent.copy(alpha = if (kb.dark) 0.20f else 0.11f))
        .border(1.dp, kb.accent.copy(alpha = 0.32f), shape)
}

private val SumChipGap = 4.dp
private val SumChipPadding = 8.dp
private val SumOpenWidth = 35.dp

/** Narrower than this, the two answers have the room to themselves. */
private val SumOpenMinWidth = 170.dp

/** The answer's size on the one chip, and the size that one falls back to. */
private val SumTextSizes = listOf(15f, 13f)
