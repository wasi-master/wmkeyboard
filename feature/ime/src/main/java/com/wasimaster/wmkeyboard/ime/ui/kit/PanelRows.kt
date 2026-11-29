package com.wasimaster.wmkeyboard.ime.ui.kit

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wasimaster.wmkeyboard.core.theme.FrostSurface
import com.wasimaster.wmkeyboard.ime.ui.LocalInFloatingBox
import com.wasimaster.wmkeyboard.ime.ui.LocalKbTheme
import com.wasimaster.wmkeyboard.ime.ui.SearchQueryText
import com.wasimaster.wmkeyboard.ime.ui.cardShape
import com.wasimaster.wmkeyboard.ime.ui.chipBorder
import com.wasimaster.wmkeyboard.ime.ui.clock.RoundButton
import com.wasimaster.wmkeyboard.ime.ui.focusRing
import com.wasimaster.wmkeyboard.ime.ui.frostGlass

/*
 * The rows of controls at the top and bottom of a tool panel (#1634): their
 * sizes, and the parts every panel builds them from. Each panel had numbers of
 * its own, so the same search box was 26, 34 or 38 dp tall and started in four
 * places, and one header held buttons of three sizes.
 *
 * A panel takes its sizes from here rather than writing its own. What it puts
 * in its rows, and in what order, is still its own business.
 */

/**
 * The sizes. Three heights cover the controls: [HeaderControl] for a text box
 * or a button in the header, [Tab] for a chip that picks what the panel shows
 * and for any chip in the header, and [Chip] for a panel's other chips.
 */
internal object PanelMetrics {
    /**
     * A panel's header row: four dp clear of its 38 dp controls above and
     * below. At 40 the back button sat on the keyboard's top edge with one dp
     * to spare, which read as no gap at all (#414).
     */
    val HeaderHeight = 46.dp

    /** The header's start and end: the same four dp its controls have above and below. */
    val HeaderInset = 4.dp

    /** A text box, or a button, in the header: as tall as the back button, so their edges line up. */
    val HeaderControl = 38.dp

    /**
     * The chip-coloured buttons of a header with more than it has room for at
     * [HeaderControl] (the calendar's, the file manager's, the AI chat's), and of every header
     * on a narrow keyboard. As tall as [Tab], so they match the pills beside them.
     */
    val HeaderControlSmall = 34.dp

    /** Below this a header is narrow: one-handed, a small floating keyboard, half a split one. */
    val NarrowHeader = 340.dp

    /** Below this, as on a 360 dp phone, a crowded header's controls sit closer. */
    val RoomyHeader = 400.dp

    /** The start of a title in the header, after the back button. */
    val TitleInset = 8.dp

    /** A tab, a source, provider or language picker, and any chip in the header; see [panelTabHeight]. */
    val Tab = 34.dp

    /** The narrowest [Tab] with words in it, so "All" is still a pill beside longer ones. */
    val TabMinWidth = 44.dp

    /** Every other chip: options, filters. The clipboard's filter chips' height (#1536). */
    val Chip = 28.dp

    /** A [Chip] in a panel short of room. */
    val ChipCompact = 22.dp

    /** Between two chips in a row. */
    val ChipGap = 6.dp

    /** The start and end of a row of controls under the header. */
    val RowInset = 8.dp

    /** Between two rows of controls. */
    val RowGap = 4.dp

    /** A text box's start, and its end where no button is in it. */
    val FieldInset = 12.dp

    /** A text box's end where a [PanelFieldButton] is in it, whose own edge is part of the gap. */
    val FieldButtonInset = 4.dp

    /** A [PanelFieldButton]. */
    val FieldButton = 30.dp

    /** The icon at the start of a text box, and in a [PanelFieldButton]. */
    val FieldIcon = 18.dp

    /** The text of a header's text box. */
    val FieldText = 14.sp

    /** A button along the bottom of a panel: Insert, Replace, an [ActionBar]. */
    val Action = 40.dp
}

/**
 * The line the keyboard's text is set on: Material's body line, which every
 * `Text` gets unless it says otherwise. Rows sized by it grew with the font
 * size, so the fixed sizes here still grow by the same amount.
 */
private val PanelLine = 24.sp

/**
 * How tall a [PanelMetrics.Tab] is when its line of text is [line] tall: its
 * own height, and more only for a font size whose text needs the room. It
 * never outgrows the header.
 */
internal fun panelTabHeight(line: Dp): Dp = (line + 10.dp).coerceIn(PanelMetrics.Tab, PanelMetrics.HeaderHeight)

/**
 * How tall a header's text box is when its line of text is [line] tall; as
 * [panelTabHeight]. [button] is the focus switch it makes room for, 0 where
 * there is none.
 */
internal fun panelFieldHeight(line: Dp, button: Dp): Dp =
    maxOf(line + 12.dp, button).coerceIn(PanelMetrics.HeaderControl, PanelMetrics.HeaderHeight)

/** [panelTabHeight] at the font size in use. */
@Composable
internal fun panelTabHeight(): Dp = panelTabHeight(PanelLine.inDp())

/**
 * [panelFieldHeight] at the font and field button sizes in use. Room for the
 * focus switch is kept before it shows, so the box doesn't grow when it does.
 * [focusSwitch] is false for a box whose keys can't go to the app's field (see
 * [com.wasimaster.wmkeyboard.ime.CaptureTarget.handsKeysToApp]); outside the
 * keyboard no box has the switch.
 */
@Composable
internal fun panelFieldHeight(focusSwitch: Boolean = true): Dp {
    val button = if (focusSwitch && !LocalInFloatingBox.current) LocalKbTheme.current.fieldButtonDp.dp else 0.dp
    return panelFieldHeight(PanelLine.inDp(), button)
}

@Composable
private fun TextUnit.inDp(): Dp = with(LocalDensity.current) { toDp() }

/**
 * How big a header's buttons are and how far apart its controls sit. A narrow
 * keyboard draws its buttons smaller and closer, so a row that fits beside a
 * full-width keyboard's does not push its last button off the edge there.
 */
@Immutable
internal data class PanelHeaderSizes(
    /** A chip-coloured button ([PanelHeaderButton]). */
    val control: Dp,
    /** Between the back button and the first control after it. */
    val lead: Dp,
    /** Between two controls. */
    val gap: Dp,
    /** Between two controls in a crowded header, where the title gives way to the buttons. */
    val crowdedGap: Dp,
) {
    companion object {
        val Full = PanelHeaderSizes(control = PanelMetrics.HeaderControl, lead = 6.dp, gap = 4.dp, crowdedGap = 4.dp)
        val Snug = Full.copy(crowdedGap = 2.dp)
        val Narrow = PanelHeaderSizes(control = PanelMetrics.HeaderControlSmall, lead = 2.dp, gap = 2.dp, crowdedGap = 2.dp)

        /** The sizes for a header [width] wide. */
        fun forWidth(width: Dp): PanelHeaderSizes = when {
            width < PanelMetrics.NarrowHeader -> Narrow
            width < PanelMetrics.RoomyHeader -> Snug
            else -> Full
        }
    }
}

/** The sizes of the header being drawn, set by [PanelHeaderRow]. */
internal val LocalPanelHeader = compositionLocalOf { PanelHeaderSizes.Full }

/**
 * The last header's sizes, so the next one starts at them rather than being
 * drawn once at full size on a narrow keyboard. Plain: read once, when a header
 * is first composed. The keyboard, the floating box and a full-screen tool can
 * be open together at three widths, so each has its own.
 */
internal class PanelHeaderMemory {
    var sizes = PanelHeaderSizes.Full

    companion object {
        val Box = PanelHeaderMemory()
        val Screen = PanelHeaderMemory()
    }
}

/** The [PanelHeaderMemory] of the place a header is in: the keyboard's, unless the box or the screen says. */
internal val LocalPanelHeaderMemory = staticCompositionLocalOf { PanelHeaderMemory() }

/** How a tool chip is drawn; see [LocalPanelChipSize]. */
internal enum class PanelChipSize {
    /** A [PanelMetrics.Chip] in a panel short of room. */
    COMPACT,

    /** [PanelMetrics.Chip] tall. */
    CHIP,

    /** [PanelMetrics.Tab] tall. */
    TAB,
}

/** The size of the tool chips inside: a header's are tabs, and a row of tabs under it says so. */
internal val LocalPanelChipSize = compositionLocalOf { PanelChipSize.CHIP }

/** How tall a tool chip of [size] is. */
@Composable
internal fun panelChipHeight(size: PanelChipSize): Dp = when (size) {
    PanelChipSize.COMPACT -> PanelMetrics.ChipCompact
    PanelChipSize.CHIP -> PanelMetrics.Chip
    PanelChipSize.TAB -> panelTabHeight()
}

/** Draws the tool chips in [content] as tabs: a row under the header that picks what the panel shows. */
@Composable
internal fun PanelTabs(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalPanelChipSize provides PanelChipSize.TAB, content = content)
}

/**
 * A panel's header row. Every header is one, the searches that draw their own
 * included, so the back button stays put as one gives way to another.
 */
@Composable
internal fun PanelHeaderRow(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    val density = LocalDensity.current
    val memory = LocalPanelHeaderMemory.current
    var sizes by remember(memory) { mutableStateOf(memory.sizes) }
    CompositionLocalProvider(
        LocalPanelHeader provides sizes,
        LocalPanelChipSize provides PanelChipSize.TAB,
    ) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .height(PanelMetrics.HeaderHeight)
                .onSizeChanged {
                    val now = PanelHeaderSizes.forWidth(with(density) { it.width.toDp() })
                    memory.sizes = now
                    sizes = now
                }
                .padding(horizontal = PanelMetrics.HeaderInset),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

/** The gap after the back button, before a control that does not bring its own. */
@Composable
internal fun PanelHeaderLead() {
    Spacer(Modifier.width(LocalPanelHeader.current.lead))
}

/** The gap between two controls in a header; [crowded] as for [PanelHeaderButton]. */
@Composable
internal fun PanelHeaderGap(crowded: Boolean = false) {
    val header = LocalPanelHeader.current
    Spacer(Modifier.width(if (crowded) header.crowdedGap else header.gap))
}

/**
 * A header's chips, taking the width the rest of it leaves and scrolling
 * sideways in it. The first is [PanelHeaderSizes.lead] from the back button,
 * and a chip cut off by the end stops short of the button there.
 */
@Composable
internal fun RowScope.PanelHeaderChips(content: @Composable RowScope.() -> Unit) {
    val header = LocalPanelHeader.current
    Row(
        modifier = Modifier
            .weight(1f)
            .padding(end = header.gap)
            .horizontalScroll(rememberScrollState())
            .padding(start = header.lead),
        horizontalArrangement = Arrangement.spacedBy(PanelMetrics.ChipGap),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/**
 * A [RoundButton] at a header's size. [crowded] is for a header with more than
 * it has room for; see [PanelMetrics.HeaderControlSmall].
 */
@Composable
internal fun PanelHeaderButton(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    crowded: Boolean = false,
    /** The hardware focus ring is on this one; see [focusRing]. */
    focused: Boolean = false,
    onClick: () -> Unit,
) {
    RoundButton(
        icon,
        label,
        modifier = modifier,
        primary = primary,
        size = if (crowded) PanelMetrics.HeaderControlSmall else LocalPanelHeader.current.control,
        focused = focused,
        onClick = onClick,
    )
}

/**
 * A text box as a panel's header draws it: the theme's search-bar outline
 * (#1501), [icon] when there is one, the text, then whatever [end] adds. Where
 * that ends in a [PanelFieldButton], [endInset] is
 * [PanelMetrics.FieldButtonInset].
 *
 * Its height is set ([panelFieldHeight]) rather than padded out round the
 * text, so it is the same before and after it gets the keys, when the focus
 * switch joins the text.
 */
@Composable
internal fun PanelField(
    query: String,
    placeholder: String,
    active: Boolean,
    textColor: Color,
    placeholderColor: Color,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    iconTint: Color = placeholderColor,
    fill: Color = LocalKbTheme.current.chip,
    /** The hardware focus ring is on this one; see [focusRing]. */
    focused: Boolean = false,
    onClick: (() -> Unit)? = null,
    endInset: Dp = PanelMetrics.FieldInset,
    /** False where the focus switch never shows; see [panelFieldHeight]. */
    focusSwitch: Boolean = true,
    end: (@Composable RowScope.() -> Unit)? = null,
) {
    val kb = LocalKbTheme.current
    val shape = kb.cardShape()
    Row(
        modifier = modifier
            .height(panelFieldHeight(focusSwitch))
            .clip(shape)
            .frostGlass(kb, shape, FrostSurface.CHIPS)
            .background(fill)
            .chipBorder(kb, shape)
            .focusRing(focused, shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(start = PanelMetrics.FieldInset, end = endInset),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(PanelMetrics.FieldIcon))
            Spacer(Modifier.width(8.dp))
        }
        SearchQueryText(
            query = query,
            placeholder = placeholder,
            active = active,
            textColor = textColor,
            placeholderColor = placeholderColor,
            fontSize = PanelMetrics.FieldText,
            modifier = Modifier.weight(1f),
        )
        end?.invoke(this)
    }
}

/** Where a header's text box goes: it takes the width left, clear of the back button and of what follows. */
@Composable
internal fun RowScope.panelHeaderField(): Modifier {
    val header = LocalPanelHeader.current
    return Modifier
        .weight(1f)
        .padding(start = header.lead, end = header.gap)
}

/** A button inside a text box: a glyph and no fill, naming itself on a hold. */
@Composable
internal fun PanelFieldButton(icon: ImageVector, label: String, tint: Color, onClick: () -> Unit) {
    KitIconButton(
        icon,
        label,
        onClick = onClick,
        size = PanelMetrics.FieldButton,
        iconSize = PanelMetrics.FieldIcon,
        tint = tint,
    )
}
