package com.wasimaster.wmkeyboard.ime.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wasimaster.wmkeyboard.core.ui.pluralStringResource
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.common.R as CommonR
import com.wasimaster.wmkeyboard.core.icons.symbols.automirrored.outlined.ArrowBack
import com.wasimaster.wmkeyboard.core.icons.symbols.automirrored.outlined.Backspace
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Close
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Delete
import com.wasimaster.wmkeyboard.core.tools.CalcEngine
import com.wasimaster.wmkeyboard.core.tools.MathNotation
import com.wasimaster.wmkeyboard.core.tools.MathSheet
import com.wasimaster.wmkeyboard.core.tools.MathSheetDoc
import com.wasimaster.wmkeyboard.ime.CaptureTarget
import com.wasimaster.wmkeyboard.ime.KeyboardUiState
import com.wasimaster.wmkeyboard.ime.R
import com.wasimaster.wmkeyboard.ime.calc.CalcSheetAction
import com.wasimaster.wmkeyboard.ime.calc.CalcSheetEntry
import com.wasimaster.wmkeyboard.ime.ui.kit.panelFieldBox
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** The page's answers, with the lines they are the answers to. */
private class SheetAnswers(private val lines: List<MathSheetDoc.Line>, val result: MathSheet.Result) {
    val names: MathNotation.Names = result.scope.names

    /** [line]'s answer, or null while what is there is for what it said before. */
    fun of(line: MathSheetDoc.Line): MathSheet.Answer? =
        if (lines.any { it == line }) result.answers[line.number] else null
}

/**
 * The lines worked out, off the main thread and stopped as soon as they
 * change: a solve takes thousands of looks at its equation. The answers
 * before stay up until the new ones are in.
 */
@Composable
private fun rememberSheetAnswers(lines: List<MathSheetDoc.Line>, degrees: Boolean): State<SheetAnswers?> =
    produceState<SheetAnswers?>(null, lines, degrees) {
        value = withContext(Dispatchers.Default) {
            SheetAnswers(
                lines,
                MathSheet.answers(lines.map { MathSheet.Line(it.number, it.text) }, degrees) { ensureActive() },
            )
        }
    }

/**
 * The equation page (#1574): lines that can use each other, each with its
 * answer under it, over a keypad of its own. See [MathSheet] for what a line
 * can say. The lines are the service's (`CalcSheetController`), so a physical
 * keyboard types on them too; what is worked out from them is the page's.
 */
@Composable
internal fun EquationsPage(
    state: KeyboardUiState,
    onInsert: (String) -> Unit,
    callbacks: ConverterCallbacks,
    onGraph: () -> Unit,
) {
    val act by rememberUpdatedState(callbacks.onCalcSheet)
    // The floating box and the keyboard can both be on this page: when one
    // goes and takes the page with it, the other asks for it back.
    val missing = state.toolText.calcSheet == null
    LaunchedEffect(missing) { if (missing) act(CalcSheetAction.Show(true)) }
    DisposableEffect(Unit) {
        onDispose { act(CalcSheetAction.Show(false)) }
    }
    var saved by rememberSaveable { mutableStateOf(false) }
    val entry = state.toolText.calcSheet?.takeIf { it.ready } ?: return
    val answers by rememberSheetAnswers(entry.doc.lines, state.settings.calcDegrees)
    if (saved) {
        SavedFormulas(
            entry.doc.formulas,
            onBack = { saved = false },
            onUse = {
                act(CalcSheetAction.UseFormula(it))
                saved = false
            },
            onDelete = { act(CalcSheetAction.ForgetFormula(it)) },
        )
        return
    }
    val lines = @Composable { modifier: Modifier ->
        SheetLines(entry, answers, state, act, modifier)
    }
    // With the key rows up for the app's field, they have the keypad's place.
    val keypad = !state.captureHandedToApp
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        if (entry.naming != null) {
            NameBar(entry.naming, state, act)
        } else {
            SheetChips(entry, answers, state, callbacks, onInsert, onGraph, onSaved = { saved = true })
        }
        if (keypad && shortLandscape()) {
            Row(Modifier.weight(1f).fillMaxWidth()) {
                lines(Modifier.weight(1f).fillMaxHeight())
                SheetKeypad(entry, act, Modifier.weight(1.3f).fillMaxHeight())
            }
        } else {
            lines(Modifier.weight(1f).fillMaxWidth())
            if (keypad) SheetKeypad(entry, act, Modifier.weight(1.25f).fillMaxWidth())
        }
    }
}

// ---- above the lines ----

/** What can be done with the line the keys are on, and with the page. */
@Composable
private fun SheetChips(
    entry: CalcSheetEntry,
    answers: SheetAnswers?,
    state: KeyboardUiState,
    callbacks: ConverterCallbacks,
    onInsert: (String) -> Unit,
    onGraph: () -> Unit,
    onSaved: () -> Unit,
) {
    val act = callbacks.onCalcSheet
    val precision = state.settings.calcPrecision
    val line = entry.doc.lines.firstOrNull { it.number == entry.line }
    val answer = line?.let { answers?.of(it) }
    val answerText = answer?.let { MathSheet.answerText(it, precision) }
    val canGraph = answer != null && line != null && answers != null && MathSheet.canGraph(answer)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(bottom = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FieldFocusSwitch(LocalCaptureCaret.current, Modifier.fieldButtonRoom(), rowButtonSide())
        ToolPanelChip(stringResource(R.string.ime_calc_insert_action), enabled = answerText != null) {
            answerText?.let(onInsert)
        }
        ToolPanelChip(stringResource(R.string.ime_math_sheet_insert_all), enabled = answers != null) {
            val page = entry.doc.lines.filter { it.text.isNotBlank() }.joinToString("\n") { each ->
                MathSheet.lineText(each.text, answers?.of(each), precision)
            }
            if (page.isNotEmpty()) onInsert(page)
        }
        ToolPanelChip(stringResource(R.string.ime_math_tab_graph), enabled = canGraph) {
            if (answer != null && line != null && answers != null) {
                MathToolMemory.graph(answer, line.text, answers.result.scope)
                onGraph()
            }
        }
        ToolPanelChip(
            stringResource(if (state.settings.calcDegrees) R.string.ime_calc_degrees_label else R.string.ime_calc_radians_label),
            selected = true,
        ) { callbacks.onCalcToggleDegrees() }
        ToolPanelChip(stringResource(CommonR.string.common_save), enabled = !line?.text.isNullOrBlank()) {
            act(CalcSheetAction.Name(true))
        }
        ToolPanelChip(stringResource(R.string.ime_math_sheet_saved), onClick = onSaved)
        ToolPanelChip(stringResource(CommonR.string.common_clear), enabled = entry.doc.lines.any { it.text.isNotBlank() }) {
            act(CalcSheetAction.Clear)
        }
    }
}

/** The name a formula is saved under, while it is typed. */
@Composable
private fun NameBar(name: String, state: KeyboardUiState, act: (CalcSheetAction) -> Unit) {
    val kb = LocalKbTheme.current
    val shape = kb.cardShape()
    Row(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Row(
            Modifier
                .weight(1f)
                .panelFieldBox()
                .clip(shape)
                .background(kb.modifierKey)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SearchQueryText(
                query = name,
                placeholder = stringResource(R.string.ime_math_sheet_name_hint),
                active = state.panelFieldTarget() == CaptureTarget.CALC_SHEET,
                textColor = kb.modifierKeyText,
                placeholderColor = kb.toolbarIcon,
                fontSize = 13.sp,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        ToolPanelChip(stringResource(CommonR.string.common_cancel)) { act(CalcSheetAction.Name(false)) }
        ToolPanelChip(stringResource(CommonR.string.common_save), selected = true, enabled = name.isNotBlank()) {
            act(CalcSheetAction.Enter)
        }
    }
}

// ---- the lines ----

@Composable
private fun SheetLines(
    entry: CalcSheetEntry,
    answers: SheetAnswers?,
    state: KeyboardUiState,
    act: (CalcSheetAction) -> Unit,
    modifier: Modifier,
) {
    val lines = entry.doc.lines
    val list = rememberLazyListState()
    val at = lines.indexOfFirst { it.number == entry.line }
    // The line the keys are on stays in view, its answer too as it comes in.
    LaunchedEffect(at, lines.size, answers) {
        if (at < 0) return@LaunchedEffect
        val view = list.layoutInfo
        val row = view.visibleItemsInfo.firstOrNull { it.index == at }
        if (row == null || row.offset < 0 || row.offset + row.size > view.viewportEndOffset) list.animateScrollToItem(at)
    }
    LazyColumn(modifier, state = list) {
        items(lines, key = { it.number }) { line ->
            SheetLine(line, answers?.of(line), answers?.names ?: NoSheetNames, line.number == entry.line, state, act)
        }
    }
}

private val NoSheetNames = MathNotation.Names(sheet = true)

/**
 * One line: its answer's name (tapped, it types that on the line the keys are
 * on), what it says, and its answer. Tapping the rest of it moves the keys there.
 */
@Composable
private fun SheetLine(
    line: MathSheetDoc.Line,
    answer: MathSheet.Answer?,
    names: MathNotation.Names,
    focused: Boolean,
    state: KeyboardUiState,
    act: (CalcSheetAction) -> Unit,
) {
    val kb = LocalKbTheme.current
    val shape = kb.cardShape()
    val name = MathSheet.resultName(line.number)
    val use = stringResource(R.string.ime_math_sheet_use_desc, name)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 1.dp)
            .clip(shape)
            .then(if (focused) Modifier.background(kb.chip) else Modifier.clickable { act(CalcSheetAction.GoTo(line.number)) })
            .padding(start = 4.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            name,
            color = if (focused) kb.chipText.copy(alpha = 0.6f) else kb.secondaryText,
            fontSize = 11.sp,
            maxLines = 1,
            modifier = Modifier
                .then(
                    if (focused) {
                        Modifier
                    } else {
                        Modifier
                            .clickable { act(CalcSheetAction.Type(name, apart = true)) }
                            .semantics { contentDescription = use }
                    },
                )
                .widthIn(min = 30.dp)
                .padding(horizontal = 4.dp, vertical = 6.dp),
        )
        Column(Modifier.weight(1f)) {
            if (focused) SheetField(line, names, state) else SheetText(line, names, state.settings.toolbox.calcPaper)
            if (answer != null) SheetAnswer(answer, names, state, if (focused) kb.chipText else kb.secondaryText)
        }
        if (focused) {
            IconButton(onClick = { act(CalcSheetAction.DeleteLine(line.number)) }, modifier = Modifier.size(32.dp)) {
                Icon(
                    Icons.Outlined.Close,
                    contentDescription = stringResource(R.string.ime_math_sheet_delete_desc),
                    tint = kb.chipText,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

/** The line the keys are on, with its caret. */
@Composable
private fun SheetField(line: MathSheetDoc.Line, names: MathNotation.Names, state: KeyboardUiState) {
    val kb = LocalKbTheme.current
    // While the line's name is typed, the keys are up there.
    val active = state.panelFieldTarget() == CaptureTarget.CALC_SHEET && state.toolText.calcSheet?.naming == null
    val hint = stringResource(R.string.ime_math_sheet_hint)
    if (state.settings.toolbox.calcPaper && line.text.isNotEmpty()) {
        PaperExpression(
            text = line.text,
            active = active,
            placeholder = hint,
            textColor = kb.chipText,
            fontSize = 17.sp,
            height = 38.dp,
            modifier = Modifier.fillMaxWidth(),
            alignEnd = false,
            names = names,
        )
    } else {
        SearchQueryText(
            query = line.text,
            placeholder = hint,
            active = active,
            textColor = kb.chipText,
            placeholderColor = kb.chipText.copy(alpha = 0.5f),
            fontSize = 15.sp,
            modifier = Modifier.fillMaxWidth(),
            focusSwitch = false,
        )
    }
}

@Composable
private fun SheetText(line: MathSheetDoc.Line, names: MathNotation.Names, paper: Boolean) {
    val kb = LocalKbTheme.current
    if (paper && line.text.isNotBlank()) {
        PaperText(line.text, kb.boardInk(), 16.sp, maxHeight = 34.dp, names = names)
    } else {
        Text(
            line.text.ifEmpty { " " },
            color = kb.boardInk(),
            fontSize = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** An answer: the numbers, and in smaller words how sure they are. */
@Composable
private fun SheetAnswer(
    answer: MathSheet.Answer,
    names: MathNotation.Names,
    state: KeyboardUiState,
    noteColor: Color,
) {
    val kb = LocalKbTheme.current
    val precision = state.settings.calcPrecision
    val numbers = when (answer) {
        is MathSheet.Value -> listOf("= ${CalcEngine.format(answer.value, precision)}")
        is MathSheet.Solved -> answer.solutions.map { MathSheet.solutionText(answer.unknown, it, precision) }
        else -> emptyList()
    }
    for (number in numbers) {
        if (state.settings.toolbox.calcPaper) {
            PaperText(number, kb.accent, 15.sp, maxHeight = 32.dp, names = names)
        } else {
            Text(
                number,
                color = kb.accent,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
    sheetNote(answer, precision)?.let { note ->
        Text(note, color = noteColor, fontSize = 11.sp, lineHeight = 14.sp)
    }
}

/** What there is to say about [answer] besides its numbers. */
@Composable
private fun sheetNote(answer: MathSheet.Answer, precision: Int): String? {
    fun number(value: Double) = CalcEngine.format(value, precision)
    return when (answer) {
        MathSheet.Blank, is MathSheet.Value -> null
        is MathSheet.Defined -> stringResource(R.string.ime_math_sheet_function, answer.params.joinToString(", "))
        is MathSheet.Failed -> stringResource(answer.messageRes, answer.detail)
        is MathSheet.Compared ->
            if (answer.equal) {
                stringResource(R.string.ime_math_sheet_true, number(answer.left))
            } else {
                stringResource(R.string.ime_math_sheet_false, number(answer.left), number(answer.right))
            }
        is MathSheet.Always -> {
            val from = answer.from
            val to = answer.to
            if (from == null || to == null) {
                stringResource(R.string.ime_math_sheet_always, answer.unknown)
            } else {
                val stretch = stringResource(R.string.ime_math_sheet_always_between, answer.unknown, number(from), number(to))
                if (answer.more) "$stretch. ${stringResource(R.string.ime_math_sheet_always_more)}" else stretch
            }
        }
        is MathSheet.Solved -> solvedNote(answer, ::number)
    }
}

/** How many solutions there are, and where they were looked for. */
@Composable
private fun solvedNote(answer: MathSheet.Solved, number: (Double) -> String): String {
    val counted = when (val looked = answer.looked) {
        MathSheet.Everywhere -> when {
            answer.realOnly -> stringResource(R.string.ime_math_sheet_none_real)
            answer.total == 0 -> stringResource(R.string.ime_math_sheet_none, answer.unknown)
            answer.twice -> stringResource(R.string.ime_math_sheet_only_twice)
            else -> stringResource(R.string.ime_math_sheet_only)
        }
        is MathSheet.Between -> {
            val from = number(looked.from)
            val to = number(looked.to)
            when {
                answer.total == 0 && looked.beyond -> stringResource(R.string.ime_math_sheet_none_beyond, from, to)
                answer.total == 0 -> stringResource(R.string.ime_math_sheet_none_between, from, to)
                looked.beyond -> stringResource(R.string.ime_math_sheet_found_beyond, from, to)
                looked.asked -> pluralStringResource(R.plurals.ime_math_sheet_found_in_range, answer.total, answer.total, from, to)
                else -> pluralStringResource(R.plurals.ime_math_sheet_found, answer.total, answer.total, from, to)
            }
        }
    }
    return if (answer.total > answer.solutions.size) "$counted. ${stringResource(R.string.ime_math_sheet_nearest)}" else counted
}

// ---- saved formulas ----

@Composable
private fun SavedFormulas(
    formulas: List<MathSheetDoc.Formula>,
    onBack: () -> Unit,
    onUse: (MathSheetDoc.Formula) -> Unit,
    onDelete: (String) -> Unit,
) {
    val kb = LocalKbTheme.current
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.size(36.dp)) {
                Icon(
                    Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = stringResource(R.string.ime_math_sheet_back_desc),
                    tint = kb.toolbarIcon,
                    modifier = Modifier.size(18.dp),
                )
            }
            Text(stringResource(R.string.ime_math_sheet_saved_title), color = kb.boardInk(), fontSize = 14.sp)
        }
        if (formulas.isEmpty()) {
            Text(
                stringResource(R.string.ime_math_sheet_saved_empty),
                color = kb.secondaryText,
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(16.dp),
            )
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            items(formulas, key = { it.name }) { formula ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { onUse(formula) }
                        .padding(start = 12.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f).padding(vertical = 4.dp)) {
                        Text(formula.name, color = kb.boardInk(), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(formula.text, color = kb.secondaryText, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    IconButton(onClick = { onDelete(formula.name) }, modifier = Modifier.size(36.dp)) {
                        Icon(
                            Icons.Outlined.Delete,
                            contentDescription = stringResource(R.string.ime_math_sheet_forget_desc, formula.name),
                            tint = kb.toolbarIcon,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

// ---- keypad ----

private const val KEY_LETTERS = "abc"
private const val KEY_NUMBERS = "123"
private const val KEY_SHIFT = "⇧"
private const val KEY_ENTER = "↵"
private const val KEY_SPACE = "␣"
private const val KEY_RANGE = "[ ]"
private const val KEY_LINE_UP = "↑"
private const val KEY_LINE_DOWN = "↓"
private const val KEY_LEFT = "←"
private const val KEY_RIGHT = "→"

/** The names and functions on the left, the calculator's digits and signs on the right. */
private val SheetKeys = listOf(
    listOf("x", "y", "=", "(", ")", ",", KEY_RANGE, MATH_BACKSPACE),
    listOf(KEY_LETTERS, "^", "√", "x²", "7", "8", "9", "÷"),
    listOf("sin", "cos", "tan", "π", "4", "5", "6", "×"),
    listOf("ln", "e", "|x|", "!", "1", "2", "3", "−"),
    listOf(KEY_LINE_UP, KEY_LINE_DOWN, KEY_LEFT, KEY_RIGHT, "0", ".", KEY_ENTER, "+"),
)

private val SheetLetters = listOf(
    listOf("a", "b", "c", "d", "e", "f", "g", MATH_BACKSPACE),
    listOf("h", "i", "j", "k", "l", "m", "n", KEY_SHIFT),
    listOf("o", "p", "q", "r", "s", "t", "u", "="),
    listOf("v", "w", "x", "y", "z", "_", "(", ")"),
    listOf(KEY_NUMBERS, "θ", "λ", "ω", KEY_SPACE, ",", ".", KEY_ENTER),
)

/** What a key of [SheetKeys] types, where that is not its label. */
private fun sheetToken(label: String, text: String): String = when (label) {
    "sin", "cos", "tan", "ln", "log" -> "$label("
    "|x|" -> "abs("
    "x²" -> "^2"
    KEY_SPACE -> " "
    // One key for both: it closes the bracket it opened.
    KEY_RANGE -> if (text.lastIndexOf('[') > text.lastIndexOf(']')) "]" else "["
    else -> label
}

/**
 * The page's own keys, so that the floating box has them too. The first page
 * has the sums, where each key is a value of its own (x then y is x·y); the
 * letters page spells names.
 */
@Composable
private fun SheetKeypad(entry: CalcSheetEntry, act: (CalcSheetAction) -> Unit, modifier: Modifier) {
    var lettersOn by rememberSaveable { mutableStateOf(false) }
    var capital by remember { mutableStateOf(false) }
    val naming = entry.naming != null
    // A name is letters to begin with, and the line after it sums again.
    LaunchedEffect(naming) { lettersOn = naming }
    // The box's field has no caret to move.
    val inBox = LocalInFloatingBox.current
    val rows = remember(lettersOn, inBox) {
        val page = if (lettersOn) SheetLetters else SheetKeys
        if (inBox) page.map { row -> row.map { if (it == KEY_LEFT) "log" else if (it == KEY_RIGHT) "%" else it } } else page
    }
    MathKeyGrid(rows, modifier) { label, keyModifier ->
        val letter = lettersOn && label.length == 1 && label[0].isLetter()
        MathKey(
            label = if (letter && capital) label.uppercase() else label,
            modifier = keyModifier,
            accent = label == KEY_ENTER,
            lit = label == KEY_SHIFT && capital,
            icon = if (label == MATH_BACKSPACE) Icons.AutoMirrored.Outlined.Backspace else null,
            description = sheetKeyDescription(label, naming),
        ) {
            when (label) {
                MATH_BACKSPACE -> act(CalcSheetAction.Backspace)
                KEY_ENTER -> act(CalcSheetAction.Enter)
                KEY_LETTERS -> lettersOn = true
                KEY_NUMBERS -> lettersOn = false
                KEY_SHIFT -> capital = !capital
                KEY_LINE_UP -> act(CalcSheetAction.MoveLine(-1))
                KEY_LINE_DOWN -> act(CalcSheetAction.MoveLine(1))
                KEY_LEFT -> act(CalcSheetAction.MoveCaret(-1))
                KEY_RIGHT -> act(CalcSheetAction.MoveCaret(1))
                else -> {
                    val token = if (letter && capital) label.uppercase() else sheetToken(label, entry.text)
                    act(CalcSheetAction.Type(token, apart = !lettersOn && !naming))
                    capital = false
                }
            }
        }
    }
}

@Composable
private fun sheetKeyDescription(label: String, naming: Boolean): String? = when (label) {
    MATH_BACKSPACE -> stringResource(CommonR.string.common_delete)
    KEY_ENTER -> stringResource(if (naming) CommonR.string.common_save else R.string.ime_math_sheet_enter_desc)
    KEY_LETTERS -> stringResource(R.string.ime_math_sheet_letters_desc)
    KEY_NUMBERS -> stringResource(R.string.ime_math_sheet_numbers_desc)
    KEY_SHIFT -> stringResource(R.string.ime_math_sheet_shift_desc)
    KEY_SPACE -> stringResource(R.string.ime_math_sheet_space_desc)
    KEY_RANGE -> stringResource(R.string.ime_math_sheet_range_desc)
    KEY_LINE_UP -> stringResource(R.string.ime_math_sheet_up_desc)
    KEY_LINE_DOWN -> stringResource(R.string.ime_math_sheet_down_desc)
    KEY_LEFT -> stringResource(R.string.ime_math_caret_back_desc)
    KEY_RIGHT -> stringResource(R.string.ime_math_caret_forward_desc)
    else -> null
}

/** How far out from zero the graph of [answer] has to start to show every solution, or null for its own choice. */
internal fun graphReach(answer: MathSheet.Answer): Double? =
    (answer as? MathSheet.Solved)?.solutions?.maxOfOrNull { abs(it.value) }?.takeIf { it > 0 }?.let { it * 1.4 }
