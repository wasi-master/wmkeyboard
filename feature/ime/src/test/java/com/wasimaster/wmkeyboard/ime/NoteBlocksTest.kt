package com.wasimaster.wmkeyboard.ime

import com.wasimaster.wmkeyboard.core.notes.rich.NoteDraft
import com.wasimaster.wmkeyboard.core.notes.rich.NoteMark
import com.wasimaster.wmkeyboard.core.notes.rich.NoteMarkKind
import com.wasimaster.wmkeyboard.core.notes.rich.NoteMarkup
import com.wasimaster.wmkeyboard.core.notes.rich.NoteRichEdits
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** A long note as blocks in the keyboard's editor (#1588): the cut, the ids, the offsets, and the edits read by window. */
class NoteBlocksTest {

    private fun texts(list: NoteBlockList) = list.blocks.map { it.text }

    private fun ids(list: NoteBlockList) = list.blocks.map { it.id }

    /** Everything a block list promises about [source]. */
    private fun assertWhole(list: NoteBlockList, source: String) {
        assertEquals(source, list.source)
        assertEquals(source, list.blocks.joinToString("\n") { it.text })
        var at = 0
        var line = 0
        for (block in list.blocks) {
            assertEquals(at, block.start)
            assertEquals(line, block.firstLine)
            assertEquals(source.substring(block.start, block.end), block.text)
            at = block.end + 1
            line += block.lineCount
        }
        assertEquals(list.blocks.size, list.blocks.map { it.id }.toSet().size)
        assertEquals(NoteMarkup.lines(source), list.lines)
    }

    @Test
    fun aBlockIsALine() {
        val source = "# Title\n- one\n- [ ] two\n\nplain"
        val list = NoteBlocks.of(source)
        assertEquals(listOf("# Title", "- one", "- [ ] two", "", "plain"), texts(list))
        assertWhole(list, source)
    }

    @Test
    fun emptyAndTrailingLineBreak() {
        assertEquals(listOf(""), texts(NoteBlocks.of("")))
        assertEquals(listOf("a", ""), texts(NoteBlocks.of("a\n")))
        assertEquals(listOf("", "", ""), texts(NoteBlocks.of("\n\n")))
        assertWhole(NoteBlocks.of("a\n"), "a\n")
    }

    @Test
    fun aFenceStaysWhole() {
        val source = "a\n```\ncode\n\n# not a heading\n```\nb"
        val list = NoteBlocks.of(source)
        assertEquals(listOf("a", "```\ncode\n\n# not a heading\n```", "b"), texts(list))
        assertWhole(list, source)
    }

    @Test
    fun aFenceNeverClosedRunsToTheEnd() {
        val source = "a\n  ~~~\ncode\n\nmore"
        val list = NoteBlocks.of(source)
        assertEquals(listOf("a", "  ~~~\ncode\n\nmore"), texts(list))
        assertWhole(list, source)
    }

    @Test
    fun aTableStaysWhole() {
        val source = "x\n| a | b |\n|---|:-:|\n| 1 | 2 |\n| 3 | 4 |\n\nafter | bar"
        val list = NoteBlocks.of(source)
        assertEquals(listOf("x", "| a | b |\n|---|:-:|\n| 1 | 2 |\n| 3 | 4 |", "", "after | bar"), texts(list))
        assertWhole(list, source)
    }

    @Test
    fun aPipeWithoutADelimiterIsALine() {
        val source = "a | b\nc | d"
        assertEquals(listOf("a | b", "c | d"), texts(NoteBlocks.of(source)))
    }

    @Test
    fun offsetsAndLines() {
        val source = "ab\n```\nx\ny\n```\ncd"
        val list = NoteBlocks.of(source)
        // "ab" holds 0..2, its end included; the fence 3..14; "cd" 15..17.
        assertEquals(0, list.indexAt(0))
        assertEquals(0, list.indexAt(2))
        assertEquals(1, list.indexAt(3))
        assertEquals(1, list.indexAt(14))
        assertEquals(2, list.indexAt(15))
        assertEquals(2, list.indexAt(17))
        assertEquals(0, list.lineAt(2))
        assertEquals(1, list.lineAt(3))
        assertEquals(2, list.lineAt(7))
        assertEquals(3, list.lineAt(9))
        assertEquals(4, list.lineAt(11))
        assertEquals(5, list.lineAt(16))
        assertEquals(1, list.indexOfLine(3))
        assertEquals(2, list.indexOfLine(5))
        assertEquals(6, list.lineCount)
    }

    @Test
    fun typingKeepsEveryId() {
        val first = NoteBlocks.of("one\ntwo\nthree\nfour\nfive")
        val typed = NoteBlocks.of("one\ntwox\nthree\nfour\nfive", first)
        assertEquals(ids(first), ids(typed))
        assertWhole(typed, "one\ntwox\nthree\nfour\nfive")
        // The blocks the edit did not touch are the same ones, read once.
        assertTrue(first.blocks[0] === typed.blocks[0])
        assertTrue(first.blocks[4].body === typed.blocks[4].body)
    }

    @Test
    fun enterSplitsABlockAndTheFirstPartKeepsItsId() {
        val first = NoteBlocks.of("one\ntwo\nthree\nfour\nfive")
        val split = NoteBlocks.of("one\ntwo\nthr\nee\nfour\nfive", first)
        assertEquals(listOf("one", "two", "thr", "ee", "four", "five"), texts(split))
        val before = ids(first)
        assertEquals(listOf(before[0], before[1], before[2], first.nextId, before[3], before[4]), ids(split))
        assertWhole(split, "one\ntwo\nthr\nee\nfour\nfive")
    }

    @Test
    fun backspaceJoinsABlockToTheOneBefore() {
        val first = NoteBlocks.of("one\ntwo\nthree\nfour")
        val joined = NoteBlocks.of("one\ntwothree\nfour", first)
        assertEquals(listOf("one", "twothree", "four"), texts(joined))
        val before = ids(first)
        assertEquals(listOf(before[0], before[1], before[3]), ids(joined))
        assertWhole(joined, "one\ntwothree\nfour")
    }

    @Test
    fun openingAFenceGluesWhatFollows() {
        val first = NoteBlocks.of("a\nb\nc\n```")
        val fenced = NoteBlocks.of("a\n```\nb\nc\n```", first)
        assertEquals(listOf("a", "```\nb\nc\n```"), texts(fenced))
        assertWhole(fenced, "a\n```\nb\nc\n```")
    }

    @Test
    fun randomEditsKeepTheBlocksWhole() {
        val random = Random(1588)
        val alphabet = "ab x\n\n`~|-:#*_>[]()!"
        var source = "start\n| h | i |\n|---|---|\n| 1 | 2 |\n```\ncode\n```\n# head\n- item"
        var list = NoteBlocks.of(source)
        repeat(400) {
            val at = random.nextInt(source.length + 1)
            source = if (source.isNotEmpty() && random.nextInt(3) == 0) {
                val end = (at + 1 + random.nextInt(4)).coerceAtMost(source.length)
                if (at < end) source.removeRange(at, end) else source
            } else {
                val piece = buildString { repeat(1 + random.nextInt(3)) { append(alphabet[random.nextInt(alphabet.length)]) } }
                source.substring(0, at) + piece + source.substring(at)
            }
            list = NoteBlocks.of(source, list)
            assertWhole(list, source)
        }
    }

    @Test
    fun eachBlockReadsAsItDoesInTheNote() {
        val source = longNote(3)
        val whole = NoteMarkup.read(source)
        val hidden = ArrayList<NoteMarkup.Hidden>()
        val marks = ArrayList<NoteMarkup.Range>()
        for (block in NoteBlocks.of(source).blocks) {
            val read = NoteMarkup.read(block.text)
            read.hidden.mapTo(hidden) { it.copy(start = it.start + block.start, end = it.end + block.start) }
            read.marks.mapTo(marks) { it.copy(start = it.start + block.start, end = it.end + block.start) }
        }
        assertEquals(whole.hidden, hidden.sortedBy { it.start })
        assertEquals(whole.marks.toSet(), marks.toSet())
    }

    @Test
    fun aWindowIsWholeBlocksWithOneMoreEachSide() {
        val source = "one\ntwo\n```\nx\n```\nfour\nfive"
        // Inside "four": "```\nx\n```" before it and "five" after.
        val w = NoteBlocks.window(source, source.indexOf("four") + 1, source.indexOf("four") + 1)
        assertEquals("```\nx\n```\nfour\nfive", source.substring(w.first, w.last + 1))
        val top = NoteBlocks.window(source, 0, 0)
        assertEquals("one\ntwo", source.substring(top.first, top.last + 1))
    }

    // ---- the rich edits, read by window, answer as they do read whole ----

    private val section = """
        # Heading
        Some **bold** and _italic_ text with `code` and a [link](https://example.com).
        - bullet item
          - nested item
        - [ ] task open
        - [x] task done
        1. numbered
        > a quote
        ---
        ![](attachments/p.png)
        | a | b |
        |---|---|
        | 1 | 2 |

        ```
        val x = **not bold**
        ```
        plain line ~~struck~~ <u>under</u> end
    """.trimIndent()

    private fun longNote(times: Int = 80): String = List(times) { section }.joinToString("\n")

    private fun assertSettles(before: NoteDraft, after: NoteDraft, pending: List<NoteMark> = emptyList()) {
        assertEquals(NoteRichEdits.settle(before, after, pending), NoteBlocks.settle(before, after, pending))
    }

    private fun typed(source: String, at: Int, text: String) =
        NoteDraft(source, at) to NoteDraft(source.substring(0, at) + text + source.substring(at), at + text.length)

    private fun backspaced(source: String, at: Int) =
        NoteDraft(source, at) to NoteDraft(source.removeRange(at - 1, at), at - 1)

    private fun deleted(source: String, at: Int) =
        NoteDraft(source, at) to NoteDraft(source.removeRange(at, at + 1), at)

    @Test
    fun settleByWindowIsSettleWhole() {
        val source = longNote()
        assertTrue(source.length > NoteBlocks.LONG_NOTE)
        val middle = source.length / 2
        val bold = source.indexOf("**bold**", middle)
        val bullet = source.indexOf("- bullet", middle)
        val task = source.indexOf("- [ ] task", middle)
        val divider = source.indexOf("\n---\n", middle) + 1
        val picture = source.indexOf("![](", middle)
        val table = source.indexOf("| 1 |", middle)
        val fence = source.indexOf("val x", middle)
        val cases = listOf(
            typed(source, bold + 1, "z"),
            typed(source, bold + 8, "z"),
            typed(source, bullet + 1, "z"),
            typed(source, bullet + 2, "\n"),
            typed(source, task + 6, "z"),
            typed(source, divider, "z"),
            typed(source, divider + 3, "z"),
            typed(source, picture + 3, "z"),
            typed(source, table + 2, "z"),
            typed(source, fence, "z\nw"),
            typed(source, bold, "pasted\n- two\nlines"),
            typed(source, 0, "z"),
            typed(source, source.length, "z"),
            backspaced(source, bold + 3),
            backspaced(source, bold + 2),
            backspaced(source, bullet + 2),
            backspaced(source, bullet),
            backspaced(source, divider),
            backspaced(source, divider + 4),
            backspaced(source, picture),
            backspaced(source, source.length),
            deleted(source, bold),
            deleted(source, divider - 1),
            deleted(source, 0),
        )
        for ((before, after) in cases) assertSettles(before, after)
        val (before, after) = typed(source, bullet + 2, "w")
        assertSettles(before, after, listOf(NoteMark(NoteMarkKind.BOLD)))
        // A selection typed over.
        val selected = NoteDraft(source, bold, bold + 30)
        assertSettles(selected, NoteDraft(source.removeRange(bold, bold + 30), bold))
        assertSettles(selected, NoteDraft(source.substring(0, bold) + "q" + source.substring(bold + 30), bold + 1))
        // The same letter twice: the caret says where it was typed.
        val twice = source.indexOf("ll", middle)
        assertSettles(NoteDraft(source, twice + 2), NoteDraft(source.substring(0, twice + 2) + "l" + source.substring(twice + 2), twice + 3))
    }

    @Test
    fun randomKeysSettleByWindowAsWhole() {
        val random = Random(586)
        val keys = "a *_~`\n#->|[]"
        var text = longNote(30)
        var caret = text.length / 2
        repeat(150) {
            caret = (caret + random.nextInt(-40, 41)).coerceIn(0, text.length)
            val before = NoteDraft(text, caret)
            val after = if (caret > 0 && random.nextInt(3) == 0) {
                NoteDraft(text.removeRange(caret - 1, caret), caret - 1)
            } else {
                val key = keys[random.nextInt(keys.length)]
                NoteDraft(text.substring(0, caret) + key + text.substring(caret), caret + 1)
            }
            val whole = NoteRichEdits.settle(before, after)
            assertEquals(whole, NoteBlocks.settle(before, after))
            text = whole.draft.text
            caret = whole.draft.start
        }
    }

    @Test
    fun enterByWindowIsEnterWhole() {
        val source = longNote()
        val middle = source.length / 2
        val spots = listOf(
            source.indexOf("- bullet item", middle) + 13,
            source.indexOf("- [x] task done", middle) + 15,
            source.indexOf("1. numbered", middle) + 11,
            source.indexOf("> a quote", middle) + 9,
            source.indexOf("plain line", middle) + 5,
            source.indexOf("val x", middle),
            0,
            source.length,
        )
        for (at in spots) assertEquals(NoteRichEdits.enter(NoteDraft(source, at)), NoteBlocks.enter(NoteDraft(source, at)))
        val emptyItem = source.substring(0, middle) + "\n- \n" + source.substring(middle)
        val at = middle + 3
        assertEquals(NoteRichEdits.enter(NoteDraft(emptyItem, at)), NoteBlocks.enter(NoteDraft(emptyItem, at)))
        val selected = NoteDraft(source, middle, middle + 20)
        assertEquals(NoteRichEdits.enter(selected), NoteBlocks.enter(selected))
    }

    @Test
    fun theBarAsksTheWindowWhatItAsksTheNote() {
        val source = longNote()
        val middle = source.length / 2
        for (at in listOf(source.indexOf("**bold**", middle) + 4, source.indexOf("- [ ] task", middle) + 8, source.indexOf("# Heading", middle) + 4, middle)) {
            val whole = NoteDraft(source, at)
            val window = NoteBlocks.around(whole)
            assertEquals(NoteRichEdits.marksAt(whole), NoteRichEdits.marksAt(window))
            assertEquals(NoteRichEdits.blockAt(whole), NoteRichEdits.blockAt(window))
        }
        val bold = source.indexOf("**bold**", middle)
        val selection = NoteDraft(source, bold + 2, bold + 6)
        assertEquals(NoteRichEdits.marksAt(selection), NoteRichEdits.marksAt(NoteBlocks.around(selection)))
    }
}
