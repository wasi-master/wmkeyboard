package com.wasimaster.wmkeyboard.core.notes.rich

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NoteOutlineTest {

    private val note = "intro\n# One\n- a\n- b\n## Under\ntext\n\n# Two\n```\n# not one\n```\n# Empty"

    @Test fun aSectionRunsToTheNextHeadingOfItsLevel() {
        val sections = NoteOutline.sections(NoteMarkup.lines(note))
        assertEquals(
            listOf(
                NoteOutline.Section(1, 6, 1),
                NoteOutline.Section(4, 6, 2),
                // A # in a code block is no heading, and a heading with nothing under it has no section.
                NoteOutline.Section(7, 10, 1),
            ),
            sections,
        )
        assertEquals(4, NoteOutline.sectionOf(sections, 5)?.line)
        assertEquals(1, NoteOutline.sectionOf(sections, 2)?.line)
        assertNull(NoteOutline.sectionOf(sections, 0))
    }

    @Test fun foldingHidesTheSectionButNotTheGapAfterIt() {
        val lines = NoteMarkup.lines(note)
        fun hidden(vararg folded: Int) = NoteOutline.hidden(lines, folded.toSet()).withIndex().filter { it.value }.map { it.index }
        assertEquals(listOf(5), hidden(4))
        assertEquals(listOf(2, 3, 4, 5), hidden(1))
        assertEquals(listOf(2, 3, 4, 5), hidden(1, 4))
        assertEquals(emptyList<Int>(), hidden(2, 11, 40))
    }

    @Test fun foldsFollowTheirHeadingsThroughAnEdit() {
        val before = "# One\na\n# Two\nb"
        // A line added above, and one below.
        assertEquals(setOf(1, 3), NoteOutline.carry(before, "new\n$before", setOf(0, 2)))
        assertEquals(setOf(0, 3), NoteOutline.carry(before, "# One\na\nmore\n# Two\nb", setOf(0, 2)))
        assertEquals(setOf(0, 2), NoteOutline.carry(before, "$before\nc", setOf(0, 2)))
        // Its words can be edited folded; made plain, or with a new line under it, it opens.
        assertEquals(setOf(0, 2), NoteOutline.carry(before, "# Won\na\n# Two\nb", setOf(0, 2)))
        assertEquals(setOf(0), NoteOutline.carry(before, "# One\na\nTwo\nb", setOf(0, 2)))
        assertEquals(setOf(3), NoteOutline.carry(before, "# One\n\na\n# Two\nb", setOf(0, 2)))
        assertEquals(setOf(1, 3), NoteOutline.carry(before, "\n$before", setOf(0, 2)))
    }

    @Test fun goingToAFoldedLineOpensWhatHidesIt() {
        val lines = NoteMarkup.lines(note)
        assertEquals(setOf(1, 4), NoteOutline.hiding(lines, setOf(1, 4, 7), 5))
        assertEquals(setOf(1), NoteOutline.hiding(lines, setOf(1, 7), 2))
        assertEquals(emptySet<Int>(), NoteOutline.hiding(lines, setOf(1, 7), 6))
        assertEquals(emptySet<Int>(), NoteOutline.hiding(lines, setOf(4), 2))
    }

    @Test fun foldsAreKeptByHeadingAndSurviveAnEditElsewhere() {
        val before = "# One\na\n# Same\nb\n# Same\nc"
        val keys = NoteOutline.foldKeys(before, NoteMarkup.lines(before), setOf(0, 4))
        val after = "first\n\n$before"
        assertEquals(setOf(2, 6), NoteOutline.foldedBy(after, NoteMarkup.lines(after), keys))
        assertEquals(emptySet<Int>(), NoteOutline.foldedBy("# Other", NoteMarkup.lines("# Other"), keys))
    }

    @Test fun aHeadingStaysOverItsLinesOrOnlyItsLists() {
        val text = "# One\nintro\n\n- a\n- b\n\n# Two\ntext\n## Under\n1. x\n\nafter\n\n* y"
        val lines = NoteMarkup.lines(text)
        assertEquals(
            listOf(NoteOutline.Sticky(0, 1, 5), NoteOutline.Sticky(6, 7, 7), NoteOutline.Sticky(8, 9, 13)),
            NoteOutline.stickies(text, lines, listsOnly = false),
        )
        assertEquals(
            listOf(NoteOutline.Sticky(0, 3, 4), NoteOutline.Sticky(8, 9, 9), NoteOutline.Sticky(8, 13, 13)),
            NoteOutline.stickies(text, lines, listsOnly = true),
        )
    }

    @Test fun aListIsItsItemsTheirTextAndTheBlankLinesBetween() {
        val text = "before\n\n- a\n  more of a\n\n- b\n  - nested\n\nafter\n\n1. x\n2. y\n\n- z"
        val lines = NoteMarkup.lines(text)
        fun list(line: Int) = NoteOutline.listAround(text, lines, line)
        assertEquals(2..6, list(2))
        assertEquals(2..6, list(3))
        assertEquals(2..6, list(6))
        assertNull(list(0))
        assertNull(list(8))
        assertEquals(10..11, list(11))
        // Another kind of list after a blank line is another list.
        assertEquals(13..13, list(13))
    }
}
