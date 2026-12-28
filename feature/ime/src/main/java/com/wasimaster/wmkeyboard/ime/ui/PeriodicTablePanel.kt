package com.wasimaster.wmkeyboard.ime.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wasimaster.wmkeyboard.core.icons.symbols.automirrored.outlined.ArrowBack
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Calculate
import com.wasimaster.wmkeyboard.core.tools.PeriodicTable
import com.wasimaster.wmkeyboard.core.tools.PeriodicTable.Category
import com.wasimaster.wmkeyboard.core.tools.PeriodicTable.Element
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.ime.R

private val CellMinWidth = 40.dp
private val CellMinHeight = 26.dp
private val CellMaxHeight = 52.dp

/** A cell shorter than this has room for the symbol alone. */
private val NumberMinHeight = 36.dp

/** What sets the lanthanides and actinides off from the table over them. */
private val RowGap = 6.dp
private val CellShape = RoundedCornerShape(4.dp)

/** How much of its category's colour a cell takes, over the theme's chip colour. */
private const val TINT = 0.35f

/** The key to the colours sits in the table's own gap, between beryllium and boron. */
private const val LEGEND_COLUMN = 2
private const val LEGEND_COLUMNS = 10
private const val LEGEND_PER_ROW = 4

private fun Category.hue(): Color = when (this) {
    Category.NONMETAL -> Color(0xFF43A047)
    Category.NOBLE_GAS -> Color(0xFF8E24AA)
    Category.ALKALI_METAL -> Color(0xFFE53935)
    Category.ALKALINE_EARTH_METAL -> Color(0xFFFB8C00)
    Category.METALLOID -> Color(0xFF00897B)
    Category.HALOGEN -> Color(0xFF00ACC1)
    Category.POST_TRANSITION_METAL -> Color(0xFF6D8B9C)
    Category.TRANSITION_METAL -> Color(0xFF1E88E5)
    Category.LANTHANIDE -> Color(0xFFD81B60)
    Category.ACTINIDE -> Color(0xFF8D6E63)
}

/** The periodic table (#1574), or the element that was tapped in it. */
@Composable
internal fun ElementsPage(onInsert: (String) -> Unit, onUse: (String) -> Unit) {
    val mem = MathToolMemory
    // Held here, so the table comes back where it was after an element.
    val across = rememberScrollState()
    val down = rememberScrollState()
    val element = mem.element?.let(PeriodicTable::byNumber)
    if (element == null) {
        BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 4.dp)) {
            val width = (maxWidth / PeriodicTable.COLUMNS).coerceAtLeast(CellMinWidth)
            val height = ((maxHeight - RowGap) / PeriodicTable.ROWS).coerceIn(CellMinHeight, CellMaxHeight)
            Box(Modifier.fillMaxSize().verticalScroll(down).horizontalScroll(across)) {
                ElementTable(width, height) { mem.element = it }
            }
        }
    } else {
        ElementDetail(element, onBack = { mem.element = null }, onInsert, onUse)
    }
}

@Composable
private fun ElementTable(width: Dp, height: Dp, onOpen: (Int) -> Unit) {
    Box(Modifier.size(width * PeriodicTable.COLUMNS, height * PeriodicTable.ROWS + RowGap)) {
        for (element in PeriodicTable.all) {
            val row = PeriodicTable.row(element.number)
            ElementCell(
                element,
                Modifier
                    .offset(
                        x = width * PeriodicTable.column(element.number),
                        y = height * row + if (row >= PeriodicTable.FIRST_F_ROW) RowGap else 0.dp,
                    )
                    .size(width, height),
                showNumber = height >= NumberMinHeight,
                onOpen,
            )
        }
        // Where the last two rows belong.
        for (category in listOf(Category.LANTHANIDE, Category.ACTINIDE)) {
            val row = if (category == Category.LANTHANIDE) 0 else 1
            SeriesCell(
                category,
                Modifier
                    .offset(width * PeriodicTable.F_COLUMN, height * (PeriodicTable.FIRST_F_ROW - 2 + row))
                    .size(width, height),
            )
        }
        ElementLegend(width * LEGEND_COLUMNS, height, Modifier.offset(x = width * LEGEND_COLUMN))
    }
}

@Composable
private fun ElementCell(element: Element, modifier: Modifier, showNumber: Boolean, onOpen: (Int) -> Unit) {
    val kb = LocalKbTheme.current
    val label = stringResource(
        R.string.ime_math_element_desc,
        stringResource(element.nameRes),
        element.number,
        stringResource(element.category.nameRes),
    )
    val text = remember(element, showNumber) {
        buildAnnotatedString {
            if (showNumber) withStyle(SpanStyle(fontSize = 9.sp, fontWeight = FontWeight.Normal)) { append("${element.number}\n") }
            append(element.symbol)
        }
    }
    Box(
        modifier
            .padding(1.dp)
            .clip(CellShape)
            .background(lerp(kb.chip, element.category.hue(), TINT))
            .clickable { onOpen(element.number) }
            .clearAndSetSemantics {
                contentDescription = label
                role = Role.Button
                onClick {
                    onOpen(element.number)
                    true
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = kb.chipText,
            fontSize = 14.sp,
            lineHeight = 14.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            softWrap = false,
        )
    }
}

/** `57–71`, for the row of them under the table. */
@Composable
private fun SeriesCell(category: Category, modifier: Modifier) {
    val kb = LocalKbTheme.current
    val numbers = remember(category) {
        PeriodicTable.all.filter { it.category == category }.let { "${it.first().number}–${it.last().number}" }
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        Text(numbers, color = kb.secondaryText, fontSize = 9.sp, softWrap = false)
    }
}

@Composable
private fun ElementLegend(width: Dp, rowHeight: Dp, modifier: Modifier) {
    val kb = LocalKbTheme.current
    Column(modifier) {
        for (row in Category.entries.chunked(LEGEND_PER_ROW)) {
            Row(Modifier.size(width, rowHeight), verticalAlignment = Alignment.CenterVertically) {
                for (category in row) {
                    Row(
                        Modifier.size(width / LEGEND_PER_ROW, rowHeight).padding(start = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(category.hue()))
                        Text(
                            stringResource(category.nameRes),
                            color = kb.secondaryText,
                            fontSize = 9.sp,
                            lineHeight = 10.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

// ---- one element ----

/** Everything about [element]. A tap on a value types it into the app. */
@Composable
private fun ElementDetail(element: Element, onBack: () -> Unit, onInsert: (String) -> Unit, onUse: (String) -> Unit) {
    val kb = LocalKbTheme.current
    Column(Modifier.fillMaxSize()) {
        ElementHeader(element, onBack, onInsert)
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
        ) {
            Text(
                stringResource(element.aboutRes),
                color = kb.boardInk(),
                fontSize = 13.sp,
                lineHeight = 17.sp,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            )
            ElementValues(element, onInsert, onUse)
        }
    }
}

@Composable
private fun ElementHeader(element: Element, onBack: () -> Unit, onInsert: (String) -> Unit) {
    val kb = LocalKbTheme.current
    val name = stringResource(element.nameRes)
    Row(
        Modifier.fillMaxWidth().padding(end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        IconButton(onClick = onBack, modifier = Modifier.size(36.dp)) {
            Icon(
                Icons.AutoMirrored.Outlined.ArrowBack,
                contentDescription = stringResource(R.string.ime_math_element_back_desc),
                tint = kb.toolbarIcon,
                modifier = Modifier.size(18.dp),
            )
        }
        Column(Modifier.weight(1f)) {
            Text(
                "${element.number}  ${element.symbol}  $name",
                color = kb.boardInk(),
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(element.category.hue()))
                Text(stringResource(element.category.nameRes), color = kb.secondaryText, fontSize = 11.sp, maxLines = 1)
            }
        }
        ToolPanelChip(stringResource(R.string.ime_math_element_insert_symbol)) { onInsert(element.symbol) }
        ToolPanelChip(stringResource(R.string.ime_math_element_insert_name)) { onInsert(name) }
    }
}

@Composable
private fun ElementValues(element: Element, onInsert: (String) -> Unit, onUse: (String) -> Unit) {
    ElementValue(R.string.ime_math_element_number, element.number.toString(), onInsert)
    ElementValue(R.string.ime_math_element_weight, element.weight, onInsert, onUse)
    if (element.massNumber != null) {
        ElementValue(R.string.ime_math_element_mass_number, element.massNumber.toString(), onInsert, onUse)
    }
    ElementValue(
        if (element.predicted) R.string.ime_math_element_configuration_predicted else R.string.ime_math_element_configuration,
        element.configuration?.let(PeriodicTable::raised),
        onInsert,
    )
    ElementValue(R.string.ime_math_element_electronegativity, element.electronegativity, onInsert, onUse)
    ElementValue(
        if (element.sublimes) R.string.ime_math_element_melting_pressure else R.string.ime_math_element_melting,
        element.melting?.let(PeriodicTable::temperature),
        onInsert,
    )
    ElementValue(
        if (element.sublimes) R.string.ime_math_element_sublimation else R.string.ime_math_element_boiling,
        element.boiling?.let(PeriodicTable::temperature),
        onInsert,
    )
    ElementValue(R.string.ime_math_element_density, PeriodicTable.density(element), onInsert)
}

/** One value with its name; [value] is null where nobody gives one. [onUse] puts it into the calculator. */
@Composable
private fun ElementValue(
    labelRes: Int,
    value: String?,
    onInsert: (String) -> Unit,
    onUse: ((String) -> Unit)? = null,
) {
    val kb = LocalKbTheme.current
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (value != null) Modifier.clickable { onInsert(value) } else Modifier)
            .padding(start = 12.dp, end = 4.dp, top = 3.dp, bottom = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(labelRes), color = kb.secondaryText, fontSize = 11.sp)
            Text(
                value ?: stringResource(R.string.ime_math_element_no_value),
                color = if (value != null) kb.boardInk() else kb.secondaryText,
                fontSize = 14.sp,
            )
        }
        if (value != null && onUse != null) {
            IconButton(onClick = { onUse(value) }, modifier = Modifier.size(36.dp)) {
                Icon(
                    Icons.Outlined.Calculate,
                    contentDescription = stringResource(R.string.ime_math_constants_use_desc),
                    tint = kb.toolbarIcon,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}
