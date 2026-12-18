package com.wasimaster.wmkeyboard.core.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NoteLinesTest {
    /** Reads [notes], name and text each, as notes numbered from 1. */
    private fun build(
        notes: List<Pair<String, String>>,
        marks: String = "",
        join: NoteLineJoin = NoteLineJoin.OWN_LINE,
        extras: Set<NoteLineExtra> = emptySet(),
    ) = NoteLines.build(
        notes.mapIndexed { index, (name, body) -> NoteLineText(name, body, id = index + 1L) },
        marks = marks,
        join = join,
        extras = extras,
    )

    private val lines = build(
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

    private val marked = build(release, marks = ". ;", join = NoteLineJoin.SAME_LINE)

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
        val lines = build(listOf("Two" to "First part here. Second part here."), marks = ".")
        assertEquals(".\nSecond part here.", lines.match("First part here", truncated = false)!!.insert)
        assertEquals("\nSecond part here.", lines.match("First part here.", truncated = false)!!.insert)
        assertEquals("Second part here.", lines.match("First part here.\n", truncated = false)!!.insert)
        assertNull(lines.match("First part here.\nSecond part here.", truncated = false))
    }

    @Test fun onTheSameLineWithNoMarksTheLastLineIsFoundAtTheEnd() {
        val lines = build(listOf("Poem" to "Roses are red today\nViolets are blue too\nSugar is sweet"), join = NoteLineJoin.SAME_LINE)
        assertEquals(" Violets are blue too", lines.match("Roses are red today", truncated = false)!!.insert)
        assertEquals(" Sugar is sweet", lines.match("Roses are red today Violets are blue too", truncated = false)!!.insert)
        assertEquals(" Sugar is sweet", lines.match("x Roses are red today Violets are blue too", truncated = true)!!.insert)
    }

    @Test fun asInTheNoteFollowsItsLines() {
        val lines = build(release, marks = ".;", join = NoteLineJoin.AS_IN_NOTE)
        assertEquals("; the strip offers the line", lines.match("type the first few words", truncated = false)!!.insert)
        assertEquals(".\nA new line here", lines.match("See wmkeyboard.pages.dev for tl;dr notes", truncated = false)!!.insert)
    }

    @Test fun listItemsAreLinesOfTheirOwn() {
        val lines = build(listOf("List" to "- First line\n- Second line\n- Third line"))
        assertEquals("\nSecond line", lines.match("First line", truncated = false)!!.insert)
        assertEquals("\nThird line", lines.match("First line\nSecond line", truncated = false)!!.insert)
    }

    @Test fun aShortLineFollowsOneAlreadyThere() {
        val lines = build(listOf("Poem" to "Once upon a midnight\nAlone\nI sat there waiting"))
        assertEquals("\nAlone", lines.match("Once upon a midnight", truncated = false)!!.insert)
        assertEquals("\nI sat there waiting", lines.match("Once upon a midnight\nAlone", truncated = false)!!.insert)
        assertNull(lines.match("Alone", truncated = false))
        assertNull(lines.match("Home\nAlone", truncated = false))
    }

    @Test fun anyLineCanStartIt() {
        val hit = lines.match("whether 'tis nobler", truncated = false)!!
        assertEquals("Whether 'tis nobler in the mind to suffer", hit.insert)
        assertEquals("whether 'tis nobler".length, hit.replaceSpan)
        assertEquals(1, hit.spot.line)
        assertFalse(hit.short)
    }

    @Test fun theFirstTextWinsATieAndThenItsFirstLine() {
        val notes = build(
            listOf(
                "A" to "One two three\nGood morning to you all",
                "B" to "Good morning everyone here",
                "C" to "Good evening zebra\nGood evening apple",
            ),
        )
        assertEquals("Good morning to you all", notes.match("good morning", truncated = false)!!.insert)
        assertEquals("Good evening zebra", notes.match("good evening", truncated = false)!!.insert)
        val both = NoteLines.build(
            listOf(
                NoteLineText("Note", "Good morning to you all\nBye", id = 7),
                NoteLineText("Clip", "Good morning all\nBye", id = 7, clip = true),
            ),
        )
        val hit = both.match("good morning", truncated = false)!!
        assertEquals("Note", hit.source)
        assertFalse(hit.spot.clip)
    }

    private val names = listOf("Names" to "right_chevron is an icon\nwmk bugs to fix today")

    private fun found(text: String, vararg extras: NoteLineExtra): NoteLines.Hit? =
        build(names, extras = extras.toSet()).match(text, truncated = false)

    @Test fun byDefaultItTakesTwoWordsAndTenCharacters() {
        assertNull(found("right_chevron"))
        assertNull(found("wmk bugs"))
        assertNull(found("wmk bugs "))
        assertEquals("wmk bugs to fix today", found("wmk bugs t")!!.insert)
        assertEquals(10, NoteLines.MIN_CHARS)
        // Reading clips and the list of lines don't change that.
        for (extra in listOf(NoteLineExtra.CLIPS, NoteLineExtra.PICK_LINE)) {
            assertNull(found("right_chevron", extra))
            assertNull(found("wmk bugs", extra))
        }
    }

    @Test fun oneWordIsEnoughOnlyWhenAskedFor() {
        val hit = found("right_chevron", NoteLineExtra.ONE_WORD)!!
        assertEquals("right_chevron is an icon", hit.insert)
        assertTrue(hit.short)
        assertEquals("right_chevron is an icon", found("right_chev", NoteLineExtra.ONE_WORD)!!.insert)
        // Still ten characters of it.
        assertNull(found("right_che", NoteLineExtra.ONE_WORD))
        assertNull(found("wmk bugs", NoteLineExtra.ONE_WORD))
        // What was enough already is no different.
        assertFalse(found("right_chevron is", NoteLineExtra.ONE_WORD)!!.short)
    }

    @Test fun eightCharactersAreEnoughOnlyWhenAskedFor() {
        val hit = found("wmk bugs", NoteLineExtra.SHORT_START)!!
        assertEquals("wmk bugs to fix today", hit.insert)
        assertTrue(hit.short)
        assertNull(found("wmk bug", NoteLineExtra.SHORT_START))
        // Still two words.
        assertNull(found("right_chevron", NoteLineExtra.SHORT_START))
        assertEquals(8, NoteLines.SHORT_CHARS)
    }

    @Test fun togetherOneWordOfEightCharactersIsEnough() {
        val both = arrayOf(NoteLineExtra.ONE_WORD, NoteLineExtra.SHORT_START)
        assertEquals("right_chevron is an icon", found("right_ch", *both)!!.insert)
        assertEquals("wmk bugs to fix today", found("wmk bugs", *both)!!.insert)
        assertNull(found("right_c", *both))
    }

    private val icons = listOf("Icons" to "right_chevron\nleft_chevron")

    @Test fun aWholeLineOfOneWordOffersTheNextOnlyWhenAskedFor() {
        assertNull(build(icons).match("right_chevron", truncated = false))
        val hit = build(icons, extras = setOf(NoteLineExtra.ONE_WORD)).match("right_chevron", truncated = false)!!
        assertEquals("\nleft_chevron", hit.insert)
        assertEquals(1, hit.spot.line)
        assertTrue(hit.short)
    }

    @Test fun onTheSameLineOneWordCountsOnlyWhereALineStarts() {
        val lines = build(icons, marks = ".", join = NoteLineJoin.SAME_LINE, extras = setOf(NoteLineExtra.ONE_WORD))
        assertEquals(" left_chevron", lines.match("right_chevron", truncated = false)!!.insert)
        assertEquals(" left_chevron", lines.match("Fine. right_chevron", truncated = false)!!.insert)
        assertNull(lines.match("use the right_chevron", truncated = false))
        assertNull(lines.match("Fine. Use the right_chevron", truncated = false))
    }

    private val song = listOf("Song" to "Sing along with me\nOh\nHey\nOh\nGoodbye")

    /** The song's first line, found by its first words. */
    private fun first(lines: NoteLines): NoteLines.Spot = lines.match("sing along", truncated = false)!!.spot

    @Test fun theListOfLinesIsOffUntilAskedFor() {
        assertFalse(first(build(song)).canPick)
        val spot = first(build(song, extras = setOf(NoteLineExtra.PICK_LINE)))
        assertTrue(spot.canPick)
        assertEquals(listOf("Sing along with me", "Oh", "Hey", "Oh", "Goodbye"), (0 until spot.size).map(spot::textAt))
        assertEquals(0, spot.line)
        assertEquals("Hey", spot.at(2).text)
        assertTrue(spot.at(2).canPick)
        assertEquals(1L, spot.id)
    }

    @Test fun itGoesOnFromTheVeryLineItPutIn() {
        val lines = build(song)
        val spot = first(lines)
        fun after(text: String, line: Int) = lines.match(text, truncated = false, taken = spot.at(line))?.insert
        // A line this short says nothing without it, and the note has it twice.
        assertNull(lines.match("Oh", truncated = false))
        assertEquals("\nHey", after("Oh", line = 1))
        assertEquals("\nGoodbye", after("Oh", line = 3))
        assertEquals("Goodbye", after("Oh\n", line = 3))
        assertEquals("\nGoodbye", after("Say Oh", line = 3))
        // Not once the text has moved on, and not after the last line.
        assertNull(after("Ohio", line = 3))
        assertNull(after("Oh no", line = 3))
        assertNull(after("Goodbye", line = 4))

        val verses = build(listOf("V" to "We sing it all again\nVerse one is here\nWe sing it all again\nVerse two is here"))
        val verse = verses.match("verse one is", truncated = false)!!
        assertEquals("\nVerse one is here", verses.match("We sing it all again", truncated = false)!!.insert)
        assertEquals(
            "\nVerse two is here",
            verses.match("We sing it all again", truncated = false, taken = verse.spot.at(2))!!.insert,
        )
    }

    @Test fun itGoesOnAcrossARereadWhileTheLineIsStillThere() {
        val spot = first(build(song)).at(3)
        val same = build(song)
        assertEquals("\nGoodbye", same.match("Oh", truncated = false, taken = spot)!!.insert)
        assertTrue(same.match("Oh", truncated = false, taken = spot)!!.spot.isAfter(spot))
        assertFalse(spot.isAfter(spot))
        assertFalse(spot.at(4).isAfter(spot.at(2)))
        val changed = build(listOf("Song" to "Sing along with me\nOh\nHey\nNo\nGoodbye"))
        assertNull(changed.match("Oh", truncated = false, taken = spot))
        assertNull(build(names).match("Oh", truncated = false, taken = spot))
    }

    @Test fun wordsInsideALineFindItToo() {
        val lines = build(
            listOf(
                "Dump" to "== unexpected stops ==\nsuggestible_text_like_this\nI don't think so, no",
                "Plan" to "unexpected guests came by",
            ),
            extras = setOf(NoteLineExtra.ONE_WORD, NoteLineExtra.SHORT_START),
        )
        fun found(text: String) = lines.match(text, truncated = false)?.insert
        // A line that starts with the words goes first, wherever it is.
        assertEquals("unexpected guests came by", found("unexpected"))
        assertEquals("== unexpected stops ==", found("unexpected st"))
        assertEquals("== unexpected stops ==", found("== unexp"))
        assertEquals("suggestible_text_like_this", found("suggestible"))
        assertEquals("suggestible_text_like_this", found("text_like"))
        assertEquals("suggestible_text_like_this", found("like_this"))
        val hit = lines.match("Look:\nText_Like", truncated = false)!!
        assertEquals("Text_Like", hit.typed)
        assertEquals("Text_Like".length, hit.replaceSpan)
        // Only from where a word, or a part of one, starts.
        assertNull(found("expected stops"))
        assertNull(found("ext_like_this"))
        assertNull(found("t think so"))
    }

    @Test fun wordsInsideALineTakeAsMuchAsItsFirstOnes() {
        val lines = build(listOf("Dump" to "== unexpected stops ==\nsuggestible_text_like_this"))
        assertNull(lines.match("unexpected", truncated = false))
        assertNull(lines.match("text_like_this", truncated = false))
        assertEquals("== unexpected stops ==", lines.match("unexpected s", truncated = false)!!.insert)
    }

    @Test fun aWordStartsAfterAMarkButNotInsideAWord() {
        fun starts(key: String) = key.indices.filter { NoteLines.startsPart(key, it) }
        assertEquals(listOf(0, 5, 10), starts("text_like-this"))
        assertEquals(listOf(0, 6, 7), starts("don't (go"))
        // Bengali vowel signs are part of the word.
        assertEquals(listOf(0), starts("\u0995\u09BF\u09A4\u09BE\u09AC"))
    }

    @Test fun aClipOfOneLineCounts() {
        fun clip(body: String, marks: String = "") =
            NoteLines.build(listOf(NoteLineText("Clip", body, id = 1, clip = true)), marks = marks)
        assertTrue(clip("\n  \n").isEmpty)
        assertEquals("Only one long line here", clip("Only one long line here").match("only one l", truncated = false)!!.insert)
        // Two once a mark cuts it.
        val hit = clip("First part here. Second part here.", marks = ".").match("first part", truncated = false)!!
        assertEquals("First part here", hit.insert)
        assertTrue(hit.spot.clip)
        assertEquals(2, hit.spot.size)
    }

    @Test fun theLimitOnLinesKeepsTheFirstTextsOfEachKind() {
        val many = (0 until NoteLines.MAX_LINES).joinToString("\n") { "line number $it of many" }
        val lines = NoteLines.build(
            listOf(
                NoteLineText("Note", many, id = 1),
                NoteLineText("Late", "Late note line one\nLate note line two", id = 3),
                NoteLineText("Clip", "Clip line one here\nClip line two here", id = 2, clip = true),
            ),
        )
        assertEquals("line number 59999 of many", lines.match("line number 59999", truncated = false)!!.insert)
        assertNull(lines.match("late note line", truncated = false))
        // The clips have a limit of their own, so many notes leave them read (#1099).
        assertEquals("Clip line one here", lines.match("clip line one", truncated = false)!!.insert)
    }

    @Test fun theChipStepsToTheOtherLinesThatFit() {
        val lines = build(
            listOf(
                "One" to "Meeting notes for Monday\nMeeting notes for Monday",
                "Two" to "Meeting notes for Friday",
                "Three" to "Old: meeting notes for June",
            ),
        )
        val first = lines.match("Meeting notes", truncated = false)!!
        assertEquals("Meeting notes for Monday", first.insert)
        // The same line twice is one line; the line with the words further in comes last.
        val second = lines.match("Meeting notes", truncated = false, skip = first.next)!!
        assertEquals("Meeting notes for Friday", second.insert)
        val third = lines.match("Meeting notes", truncated = false, skip = second.next)!!
        assertEquals("Old: meeting notes for June", third.insert)
        assertEquals("Meeting notes", third.typed)
        // Then back to the first.
        assertEquals("Meeting notes for Monday", lines.match("Meeting notes", truncated = false, skip = third.next)!!.insert)
        // Another start forgets the steps.
        assertEquals("Meeting notes for Monday", lines.match("Meeting notes f", truncated = false, skip = first.next)!!.insert)
        // One line that fits has nothing to step to.
        assertNull(lines.match("Meeting notes for Fri", truncated = false)!!.next)
    }

    @Test fun aSpotKnowsWhetherItsLineIsStillThere() {
        val spot = first(build(song)).at(2)
        assertTrue(build(song).holds(spot))
        // Edited, cut short, gone (a locked or deleted note is not read), or a clip with the same number.
        assertFalse(build(listOf("Song" to "Sing along with me\nOh\nHo")).holds(spot))
        assertFalse(build(listOf("Song" to "Sing along with me\nOh")).holds(spot))
        assertFalse(build(emptyList()).holds(spot))
        val (name, body) = song.single()
        val clips = NoteLines.build(listOf(NoteLineText(name, body, id = 1, clip = true)))
        assertFalse(clips.holds(spot))

        val clip = first(clips)
        assertTrue(clip.isFrom(body))
        assertFalse(clip.isFrom("$body!"))
        assertFalse("a note is never taken for a clip", spot.isFrom(body))
    }

    @Test fun spotsAreEqualForTheSameLineOfTheSameReading() {
        val lines = build(song)
        assertEquals(first(lines), lines.match("sing along with", truncated = false)!!.spot)
        assertNotEquals(first(lines), first(lines).at(1))
        assertNotEquals(first(lines), first(build(song)))
    }

    @Test fun aLongLineGoesInWhole() {
        val long = "word ".repeat(300).trim()
        val lines = build(listOf("Long" to "Start of a long one\n$long"))
        assertEquals("\n$long", lines.match("Start of a long one", truncated = false)!!.insert)
        val hit = lines.match(long.take(42), truncated = false)!!
        assertEquals(long, hit.insert)
        assertEquals(long, hit.line)
        assertEquals(42, hit.replaceSpan)
    }

    @Test fun keyFolds() {
        assertEquals("buy milk", NoteLines.keyOf("  - [ ]  Buy   Milk "))
        assertEquals("quote", NoteLines.keyOf(">> Quote"))
    }
}
