package com.wasimaster.wmkeyboard.ime.calc

import com.wasimaster.wmkeyboard.core.tools.MathSheetDoc
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The calculator's equation page (#1574) while it is open: what is on it and
 * where the keys type. Lives in `KeyboardUiState`, like `ClockTextEntry`,
 * because the keyboard's shared capture path (caret, selection, a physical
 * keyboard) works on that state.
 */
data class CalcSheetEntry(
    val doc: MathSheetDoc,
    /** The number of the line being typed on. */
    val line: Int,
    /** The name being typed for that line, to save it under; null while the line itself is. */
    val naming: String? = null,
    /** What was kept has been read. Until then the page shows and takes nothing. */
    val ready: Boolean = false,
) {
    /** What the keys type into. */
    val text: String get() = naming ?: doc.text(line)

    /** Tells the line, or the name, from every other for the caret's sake. */
    val fieldId: String get() = if (naming != null) "name" else line.toString()

    fun withText(text: String): CalcSheetEntry = when {
        !ready -> this
        naming != null -> copy(naming = text.replace('\n', ' ').take(MathSheetDoc.MAX_NAME))
        else -> copy(doc = doc.withText(line, text))
    }
}

/** What the equation page asks for. */
sealed interface CalcSheetAction {
    /** The page came up, or went away. */
    data class Show(val shown: Boolean) : CalcSheetAction

    /**
     * A key of the page's own keypad. [apart] is a value of its own, such as x
     * or sin: after another name it gets a sign between them, or the two
     * would read as one longer name.
     */
    data class Type(val text: String, val apart: Boolean) : CalcSheetAction
    data object Backspace : CalcSheetAction
    data class MoveCaret(val by: Int) : CalcSheetAction
    data class MoveLine(val by: Int) : CalcSheetAction
    data class GoTo(val line: Int) : CalcSheetAction
    data object Enter : CalcSheetAction
    data class DeleteLine(val line: Int) : CalcSheetAction
    data object Clear : CalcSheetAction

    /** Starts typing a name for the line, or drops it. */
    data class Name(val on: Boolean) : CalcSheetAction
    data class UseFormula(val formula: MathSheetDoc.Formula) : CalcSheetAction
    data class ForgetFormula(val name: String) : CalcSheetAction
}

/**
 * Reads and keeps the equation page. [load] gives what was kept, "" where
 * nothing was, or null where storage cannot be read yet (before the first
 * unlock after a restart), and then nothing is written over it either.
 */
class CalcSheetController(
    private val scope: CoroutineScope,
    private val load: suspend () -> String?,
    private val save: suspend (String) -> Unit,
    private val entry: () -> CalcSheetEntry?,
    private val publish: (CalcSheetEntry?) -> Unit,
) {
    /** The page as it was last shown, so that it comes back on the same line. */
    private var last: CalcSheetEntry? = null

    /** What storage held when it was last read or written; null while it cannot be used. */
    private var stored: String? = null
    private var saving: Job? = null
    private var opening: Job? = null

    /** What the keys typed. */
    fun onText(text: String) {
        entry()?.let { change(it.withText(text)) }
    }

    /** Everything but [CalcSheetAction.Type] and its neighbours, which go through the caret. */
    fun on(action: CalcSheetAction) {
        if (action is CalcSheetAction.Show) {
            if (action.shown) open() else close()
            return
        }
        val now = entry()?.takeIf { it.ready } ?: return
        val doc = now.doc
        when (action) {
            is CalcSheetAction.MoveLine -> change(now.copy(line = doc.moved(now.line, action.by), naming = null))
            is CalcSheetAction.GoTo ->
                if (doc.lines.any { it.number == action.line }) change(now.copy(line = action.line, naming = null))
            CalcSheetAction.Enter -> enter(now)
            is CalcSheetAction.DeleteLine -> {
                val step = doc.without(action.line)
                val stays = now.line != action.line && step.doc.lines.any { it.number == now.line }
                change(now.copy(doc = step.doc, line = if (stays) now.line else step.line, naming = null))
            }
            CalcSheetAction.Clear -> change(now.to(doc.cleared()))
            is CalcSheetAction.Name ->
                change(now.copy(naming = if (action.on && doc.text(now.line).isNotBlank()) "" else null))
            is CalcSheetAction.UseFormula -> change(now.to(doc.put(now.line, action.formula.text)))
            is CalcSheetAction.ForgetFormula -> change(now.copy(doc = doc.withoutFormula(action.name)))
            is CalcSheetAction.Show, is CalcSheetAction.Type, CalcSheetAction.Backspace, is CalcSheetAction.MoveCaret -> Unit
        }
    }

    private fun CalcSheetEntry.to(step: MathSheetDoc.Step) = copy(doc = step.doc, line = step.line, naming = null)

    /** Enter saves a name being typed, and otherwise goes on to the next line. */
    private fun enter(now: CalcSheetEntry) {
        val name = now.naming
        if (name == null) {
            change(now.to(now.doc.below(now.line)))
        } else {
            change(now.copy(doc = now.doc.saved(name, now.doc.text(now.line)), naming = null))
        }
    }

    private fun open() {
        publish(last?.copy(naming = null) ?: CalcSheetEntry(MathSheetDoc(), 1))
        opening?.cancel()
        opening = scope.launch {
            // Its own last change first, so that is not taken for somebody else's.
            saving?.join()
            val found = load()
            val known = last
            if (known != null && (found == null || found == stored)) return@launch
            // The first time, or a restored backup put something else there.
            stored = found
            val doc = MathSheetDoc.decode(found)
            val fresh = CalcSheetEntry(doc, doc.lines.last().number, ready = true)
            last = fresh
            if (entry() != null) publish(fresh)
        }
    }

    private fun close() {
        opening?.cancel()
        publish(null)
    }

    private fun change(next: CalcSheetEntry) {
        if (!next.ready) return
        val changed = next.doc != last?.doc
        last = next
        publish(next)
        if (changed && stored != null) scheduleSave()
    }

    private fun scheduleSave() {
        saving?.cancel()
        saving = scope.launch {
            delay(SAVE_AFTER_MS)
            val text = last?.doc?.encoded() ?: return@launch
            stored = text
            save(text)
        }
    }

    private companion object {
        /** A pause in the typing, rather than every key. */
        const val SAVE_AFTER_MS = 600L
    }
}
