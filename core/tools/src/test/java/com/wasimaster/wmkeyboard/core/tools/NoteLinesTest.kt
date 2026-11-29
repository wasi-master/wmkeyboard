package com.wasimaster.wmkeyboard.core.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NoteLinesTest {
    private val lines = NoteLines.build(
        listOf(
            "Hamlet" to "To be, or not to be, that is the question:\nWhether 'tis nobler in the mind to suffer\n\nThe slings and arrows of outrageous fortune,",
            "List" to "- Buy milk and eggs today\n- Call the plumber about the sink",
            "Short" to "Hi\nok then",
        ),
    )

    @Test fun firstWordsOfALineOfferTheWholeLine() {
        val hit = lines.match("Quote: \nto be, or not", truncated = false)!!
        assertEquals("To be, or not to be, that is the question:", hit.insert)
        assertEquals("to be, or not".length, hit.replaceSpan)
        assertEquals("Hamlet", hit.source)
    }

    @Test fun aWholeLineOffersTheNextOnALineOfItsOwn() {
        val hit = lines.match("To be, or not to be, that is the question:", truncated = false)!!
        assertEquals("\nWhether 'tis nobler in the mind to suffer", hit.insert)
        assertEquals(0, hit.replaceSpan)
        assertEquals("", hit.typed)
    }

    @Test fun aBlankLineSkipsInTheNote() {
        val hit = lines.match("x\nWhether 'tis nobler in the mind to suffer", truncated = false)!!
        assertEquals("\nThe slings and arrows of outrageous fortune,", hit.insert)
    }

    @Test fun afterEnterTheNextLineComesWithoutABreak() {
        val hit = lines.match("To be, or not to be, that is the question:\n", truncated = false)!!
        assertEquals("Whether 'tis nobler in the mind to suffer", hit.insert)
    }

    @Test fun listMarksAndCaseAndSpacesDoNotCount() {
        val hit = lines.match("buy  MILK and", truncated = false)!!
        assertEquals("Buy milk and eggs today", hit.insert)
        assertEquals("\nCall the plumber about the sink", lines.match("Buy milk and eggs today ", truncated = false)!!.insert)
    }

    @Test fun shortTextNeverRaisesIt() {
        assertNull(lines.match("Hi", truncated = false))
        assertNull(lines.match("to be,", truncated = false))
        assertNull(lines.match("tobeornottobe", truncated = false))
    }

    @Test fun theLastLineHasNothingAfterIt() {
        assertNull(lines.match("The slings and arrows of outrageous fortune,", truncated = false))
    }

    @Test fun aLineWhoseStartWasNotReadIsLeftAlone() {
        assertNull(lines.match("be, or not to be, that is the question:", truncated = true))
    }

    private val release = listOf(
        "Reply" to "Good idea, and it's in the next version (off by default). Type the first few words; the strip offers the line. See wmkeyboard.pages.dev for tl;dr notes.\nA new line here",
    )

    private val marked = NoteLines.build(release, marks = ". ;", join = NoteLineJoin.SAME_LINE)

    @Test fun marksEndALineOnlyBeforeASpaceOrTheEnd() {
        assertEquals("Good idea, and it's in the next version (off by default)", marked.match("good idea, and", truncated = false)!!.insert)
        assertEquals("See wmkeyboard.pages.dev for tl;dr notes", marked.match("see wmkeyboard.pages", truncated = false)!!.insert)
    }

    @Test fun theMarkGoesInWithTheNextLineOnTheSameLine() {
        val first = "Good idea, and it's in the next version (off by default)"
        assertEquals(". Type the first few words", marked.match(first, truncated = false)!!.insert)
        val two = "$first. Type the first few words"
        assertEquals("; the strip offers the line", marked.match(two, truncated = false)!!.insert)
        // A mark typed already is not typed again, and a space after the words gives way.
        val typed = marked.match("$two; ", truncated = false)!!
        assertEquals(" the strip offers the line", typed.insert)
        assertEquals(1, typed.replaceSpan)
        assertEquals("; the strip offers the line", marked.match("$two ", truncated = false)!!.insert)
        // Known even when where the field's line starts is not.
        assertEquals(". See wmkeyboard.pages.dev for tl;dr notes", marked.match("$two; the strip offers the line", truncated = true)!!.insert)
    }

    @Test fun theLastLineKeepsItsMark() {
        val lines = NoteLines.build(listOf("Two" to "First part here. Second part here."), marks = ".")
        assertEquals(".\nSecond part here.", lines.match("First part here", truncated = false)!!.insert)
        assertEquals("\nSecond part here.", lines.match("First part here.", truncated = false)!!.insert)
        assertEquals("Second part here.", lines.match("First part here.\n", truncated = false)!!.insert)
        assertNull(lines.match("First part here.\nSecond part here.", truncated = false))
    }

    @Test fun onTheSameLineWithNoMarksTheLastLineIsFoundAtTheEnd() {
        val lines = NoteLines.build(listOf("Poem" to "Roses are red today\nViolets are blue too\nSugar is sweet"), join = NoteLineJoin.SAME_LINE)
        assertEquals(" Violets are blue too", lines.match("Roses are red today", truncated = false)!!.insert)
        assertEquals(" Sugar is sweet", lines.match("Roses are red today Violets are blue too", truncated = false)!!.insert)
        assertEquals(" Sugar is sweet", lines.match("x Roses are red today Violets are blue too", truncated = true)!!.insert)
    }

    @Test fun asInTheNoteFollowsItsLines() {
        val lines = NoteLines.build(release, marks = ".;", join = NoteLineJoin.AS_IN_NOTE)
        assertEquals("; the strip offers the line", lines.match("type the first few words", truncated = false)!!.insert)
        assertEquals(".\nA new line here", lines.match("See wmkeyboard.pages.dev for tl;dr notes", truncated = false)!!.insert)
    }

    @Test fun listItemsAreLinesOfTheirOwn() {
        val lines = NoteLines.build(listOf("List" to "- First line\n- Second line\n- Third line"))
        assertEquals("\nSecond line", lines.match("First line", truncated = false)!!.insert)
        assertEquals("\nThird line", lines.match("First line\nSecond line", truncated = false)!!.insert)
    }

    @Test fun aShortLineFollowsOneAlreadyThere() {
        val lines = NoteLines.build(listOf("Poem" to "Once upon a midnight\nAlone\nI sat there waiting"))
        assertEquals("\nAlone", lines.match("Once upon a midnight", truncated = false)!!.insert)
        assertEquals("\nI sat there waiting", lines.match("Once upon a midnight\nAlone", truncated = false)!!.insert)
        assertNull(lines.match("Alone", truncated = false))
        assertNull(lines.match("Home\nAlone", truncated = false))
    }

    @Test fun keyFolds() {
        assertEquals("buy milk", NoteLines.keyOf("  - [ ]  Buy   Milk "))
        assertEquals("quote", NoteLines.keyOf(">> Quote"))
    }
}
