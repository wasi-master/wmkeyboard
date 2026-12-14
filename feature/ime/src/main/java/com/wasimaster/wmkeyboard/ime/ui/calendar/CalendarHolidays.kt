package com.wasimaster.wmkeyboard.ime.ui.calendar

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Celebration
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.ime.R
import com.wasimaster.wmkeyboard.ime.calendar.HolidayMark
import com.wasimaster.wmkeyboard.ime.ui.LocalKbTheme
import com.wasimaster.wmkeyboard.ime.ui.cardShape

/*
 * Holidays in the Calendar panel (#1589). They must never read as something
 * in the user's own calendar, so nothing here has an event's look: an event
 * is a filled card in its calendar's colour with a stripe down its side, and
 * a holiday is an outline with nothing in it and the same icon everywhere. In
 * the grid events are dots under the number, and a holiday is a diamond over it.
 */

/**
 * The selected day's holidays in one card, first in the month's row of
 * events: what kind of day it is, the names, and whether the date may be out
 * by a day. The caller gives it its width and height.
 */
@Composable
internal fun HolidayCard(marks: List<HolidayMark>, modifier: Modifier = Modifier) {
    val kb = LocalKbTheme.current
    Column(
        modifier
            .border(1.dp, kb.accent.copy(alpha = OUTLINE_ALPHA), kb.cardShape())
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(1.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Celebration, contentDescription = null, tint = kb.accent, modifier = Modifier.size(12.dp))
            Text(
                holidayKind(marks.any { it.public }),
                color = kb.secondaryText,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 4.dp),
            )
        }
        val shifts = marks.any { it.mayShift }
        Text(
            marks.joinToString(" · ") { it.name },
            color = kb.suggestionText,
            fontSize = 13.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = if (shifts) 1 else 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (shifts) {
            Text(
                stringResource(R.string.ime_calendar_holiday_may_shift),
                color = kb.secondaryText,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** One holiday beside the day view's all-day events. */
@Composable
internal fun HolidayChip(mark: HolidayMark) {
    val kb = LocalKbTheme.current
    Row(
        Modifier
            .height(26.dp)
            .border(1.dp, kb.accent.copy(alpha = OUTLINE_ALPHA), kb.cardShape())
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Outlined.Celebration,
            contentDescription = holidayKind(mark.public),
            tint = kb.accent,
            modifier = Modifier.size(14.dp),
        )
        Text(
            if (mark.mayShift) "${mark.name} · ${stringResource(R.string.ime_calendar_holiday_may_shift)}" else mark.name,
            color = kb.suggestionText,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .padding(start = 6.dp)
                .widthIn(max = 240.dp),
        )
    }
}

/**
 * One day of the month's holidays under the grid (#1716): the day number,
 * then the names. The selected day's has a stronger outline.
 */
@Composable
internal fun MonthHolidayChip(day: Int, marks: List<HolidayMark>, selected: Boolean, onClick: () -> Unit) {
    val kb = LocalKbTheme.current
    val shape = kb.cardShape()
    val kind = holidayKind(marks.any { it.public })
    Row(
        Modifier
            .height(26.dp)
            .clip(shape)
            .border(if (selected) 2.dp else 1.dp, kb.accent.copy(alpha = if (selected) 1f else OUTLINE_ALPHA), shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Celebration, contentDescription = kind, tint = kb.accent, modifier = Modifier.size(14.dp))
        Text(
            day.toString(),
            color = kb.accent,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier.padding(start = 6.dp),
        )
        Text(
            marks.joinToString(" · ") { it.name },
            color = kb.suggestionText,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .padding(start = 6.dp)
                .widthIn(max = 200.dp),
        )
    }
}

/**
 * One holiday in the agenda, above its day's events. Only plain layouts here:
 * the agenda asks each day for its intrinsic height, which a lazy list cannot
 * answer (#1599).
 */
@Composable
internal fun HolidayLine(mark: HolidayMark, onClick: () -> Unit) {
    val kb = LocalKbTheme.current
    val shape = kb.cardShape()
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .border(1.dp, kb.accent.copy(alpha = OUTLINE_ALPHA), shape)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Celebration, contentDescription = null, tint = kb.accent, modifier = Modifier.size(14.dp))
        Column(
            Modifier
                .weight(1f)
                .padding(start = 8.dp),
        ) {
            Text(
                mark.name,
                color = kb.suggestionText,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val kind = holidayKind(mark.public)
            Text(
                if (mark.mayShift) "$kind · ${stringResource(R.string.ime_calendar_holiday_may_shift)}" else kind,
                color = kb.secondaryText,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun holidayKind(public: Boolean): String =
    stringResource(if (public) R.string.ime_calendar_holiday_public else R.string.ime_calendar_holiday_other)

/**
 * The grid's mark on a holiday: a diamond off the number's top right corner,
 * just clear of the selected day's disc, filled for a public holiday and
 * hollow for any other. [radius] is the disc's.
 */
internal fun DrawScope.drawHolidayMark(public: Boolean, color: Color, radius: Float) {
    val at = Offset(center.x + radius * MARK_OFFSET, center.y - radius * MARK_OFFSET)
    val half = MARK_HALF.toPx()
    val diamond = Path().apply {
        moveTo(at.x, at.y - half)
        lineTo(at.x + half, at.y)
        lineTo(at.x, at.y + half)
        lineTo(at.x - half, at.y)
        close()
    }
    if (public) drawPath(diamond, color) else drawPath(diamond, color, style = Stroke(1.dp.toPx()))
}

private const val OUTLINE_ALPHA = 0.6f
private const val MARK_OFFSET = 0.9f
private val MARK_HALF = 2.5.dp
