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
        // A heading written again, or made plain, opens.
        assertEquals(setOf(2), NoteOutline.carry(before, "# Won\na\n# Two\nb", setOf(0, 2)))
        assertEquals(setOf(0), NoteOutline.carry(before, "# One\na\nTwo\nb", setOf(0, 2)))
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
