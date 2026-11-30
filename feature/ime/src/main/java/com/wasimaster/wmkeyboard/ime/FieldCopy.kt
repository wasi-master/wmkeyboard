package com.wasimaster.wmkeyboard.ime

import kotlin.math.abs

/**
 * What the keyboard can be sure of when it copies out of the app's field
 * (#1588).
 *
 * Android lets an editor answer with less text than it was asked for, and
 * answers for one that does not reply with null, the same null that means
 * nothing is selected. Text read that way is only good enough to keep, or to
 * delete from the field, when something else agrees about its length: the
 * selection the editor last reported, or its extracted text. Offsets that
 * are not known are -1 throughout.
 */
internal object FieldCopy {

    /** The editor's extracted text; the selection's offsets count from the start of [text]. */
    class Extracted(val text: CharSequence, startOffset: Int, private val selectionStart: Int, private val selectionEnd: Int) {

        /** Where [text] starts in the field; an editor that does not say gave all of it. */
        val start: Int = startOffset.coerceAtLeast(0)

        /** Where [text] ends in the field. */
        val end: Int get() = start + text.length

        /** How much it says is selected, or null when it does not say. */
        val selected: Int? get() = if (selectionStart < 0 || selectionEnd < 0) null else abs(selectionEnd - selectionStart)

        /** The selected text, or null for none, or when [text] does not hold all of it. */
        fun selection(): CharSequence? {
            val from = minOf(selectionStart, selectionEnd)
            val to = maxOf(selectionStart, selectionEnd)
            return if (from < 0 || from == to || to > text.length) null else text.subSequence(from, to)
        }
    }

    /** How many characters lie between two reported offsets, 0 when they are not known. */
    private fun length(start: Int, end: Int): Int = if (start < 0 || end < 0) 0 else abs(end - start)

    /**
     * Whether text is selected, for a Copy that takes the whole field when
     * nothing is: null when that cannot be told, which is never a "no".
     *
     * [read] is whether a read gave selected text. An [unanswered] one gave
     * nothing because the editor did not reply, so only the selection it last
     * reported counts. An editor that did reply, with nothing, over a
     * reported selection is either ahead of its own report or one that never
     * answers that read, and its [extracted] text says which.
     */
    fun selected(
        read: Boolean,
        unanswered: Boolean,
        reportedStart: Int,
        reportedEnd: Int,
        extracted: () -> Extracted?,
    ): Boolean? {
        if (read) return true
        val reported = length(reportedStart, reportedEnd) > 0
        if (unanswered) return if (reported) true else null
        if (!reported) return false
        return (extracted()?.selected ?: return true) > 0
    }

    /** Whether text read from both sides of the caret is the whole field. */
    enum class Reach { WHOLE, PART, UNKNOWN }

    /**
     * Whether [before] and [after] characters, read either side of [caret],
     * are all of the field. A part is one that something contradicts: the
     * caret is further in than the text before it goes, or the extracted text
     * goes further than both. UNKNOWN when nothing says either way.
     */
    fun reach(before: Int, after: Int, caret: Int, extracted: Extracted?): Reach {
        val total = before + after
        return when {
            caret > before -> Reach.PART
            extracted == null -> Reach.UNKNOWN
            extracted.end > total -> Reach.PART
            extracted.start == 0 && extracted.end == total -> Reach.WHOLE
            else -> Reach.UNKNOWN
        }
    }

    /**
     * The whole field as it was just selected. [text] is its text, read
     * before the selection and proved to be all of it, for an editor slow to
     * report the selection back. [atLeast] is the least the selection must
     * hold, 0 for no such limit. With [byApp] the editor's own Select all
     * made the selection, so the last one it reported is not this one.
     */
    class Field(val text: CharSequence?, val hasText: Boolean, val atLeast: Int = 0, val byApp: Boolean = false)

    /** What a read of the selection came to. */
    sealed interface Selection {
        /** All of it. */
        class All(val text: CharSequence) : Selection

        /** Only part of it, or nothing to show that it is all of it. */
        data object Part : Selection

        /** There is a selection, and no way to read it. */
        data object Unreadable : Selection

        data object None : Selection
    }

    /**
     * The selected text, when it is sure to be all there. [read] is what the
     * editor gave for the selection.
     *
     * A copy keeps a read that nothing contradicts. A [cut] deletes what it
     * read, so something has to agree with it: a reported selection of the
     * same length, or else the extracted text. A read shorter than the
     * reported selection is only right when the report is out of date, which
     * takes extracted text that reaches over all of the reported selection
     * and yet has less of it selected. Text that stops short of it is the
     * same part of the field again, and proves nothing.
     */
    fun selection(
        read: CharSequence?,
        reportedStart: Int,
        reportedEnd: Int,
        cut: Boolean,
        field: Field?,
        extracted: () -> Extracted?,
    ): Selection {
        val reported = length(reportedStart, reportedEnd)
        val atLeast = field?.atLeast ?: 0
        fun reportIsOld(text: Extracted) =
            minOf(reportedStart, reportedEnd) >= text.start && maxOf(reportedStart, reportedEnd) <= text.end
        if (!read.isNullOrEmpty()) {
            if (read.length < atLeast) return Selection.Part
            if (read.length == reported || !cut && read.length > reported) return Selection.All(read)
            val other = extracted()
            val selected = other?.selected ?: 0
            return when {
                other == null || selected == 0 -> Selection.Part
                read.length < reported && selected < reported && !reportIsOld(other) -> Selection.Part
                read.length == selected || !cut && read.length > selected -> Selection.All(read)
                else -> other.selection()?.takeIf { it.length > read.length }?.let { Selection.All(it) } ?: Selection.Part
            }
        }
        field?.text?.let { return Selection.All(it) }
        val other = extracted()
        val text = other?.selection()
        return when {
            other == null || text == null ->
                if (reported > 0 || field?.hasText == true) Selection.Unreadable else Selection.None
            text.length < atLeast -> Selection.Part
            text.length < reported && !reportIsOld(other) -> Selection.Part
            else -> Selection.All(text)
        }
    }
}
