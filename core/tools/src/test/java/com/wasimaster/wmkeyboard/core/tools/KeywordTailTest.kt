package com.wasimaster.wmkeyboard.core.tools

import com.wasimaster.wmkeyboard.core.settings.ToolbarTool
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Random

/** The hand-read end of a keyword chip's text against the pattern it stands for, and the table the word is looked up in. */
class KeywordTailTest {

    /** What [SmartSuggest.keywordTail] replaced; `(?U)` gives `\w` and `\s` the meaning Android's ICU gives them. */
    private val pattern = Regex(
        """(?U)(?<![\w])(\p{L}(?:[\p{M}\u200C\u200D]*\p{L}){0,15}[\p{M}\u200C\u200D]*)\s*\z""",
    )

    private fun compare(text: String) {
        // One letter alone is no word.
        val match = pattern.find(text)?.takeIf { it.groupValues[1].length >= 2 }
        val found = SmartSuggest.keywordTail(text)
        assertEquals("[$text]", match?.groupValues?.get(1), found?.let { text.substring(it.start, it.end) })
        if (match != null && found != null) {
            // What the chip takes out counts the space after the word.
            assertEquals("[$text]", match.value.length, text.length - found.start)
        }
    }

    @Test
    fun `reads what the pattern read`() {
        listOf(
            "", " ", "calculator", "open calculator ", "a", "ab", "x_calculator", "2calculator", "it's", "don’t \n",
            "abcdefghijklmnop", "abcdefghijklmnopq", "বাংলা", "বাং", "नोट ", "我的笔记", "notes.", "(notes", "notes\u00A0",
            "\u200Dnotes", "notes\u001C", "notes\u0085",
        ).forEach(::compare)
        // No letter past the BMP here: the JVM's lookbehind sees half of one, where ICU's sees the letter.
        val pieces = listOf(
            "a", "note", "শ", "া", "é", "e\u0301", "7", "٣", "_", "-", "'", "’", " ", "  ", "\n", "\t", "\u00A0", "\u2003",
            "\u200C", "Ⅳ", "½", "😀", "笔记", ".",
        )
        val random = Random(11)
        repeat(20_000) { compare(buildString { repeat(1 + random.nextInt(8)) { append(pieces[random.nextInt(pieces.size)]) } }) }
    }

    @Test
    fun `a language's own word opens the tool while the language is on`() {
        val persian = SmartSuggest.Context(
            enabledTools = ToolbarTool.entries,
            keywordScripts = SmartSuggest.KeywordScripts(languages = setOf("fa", "bn")),
        )
        // With the joiner and without it, and with a word that has vowel signs.
        for (word in listOf("دست\u200Cنویس", "دستنویس")) {
            assertEquals(ToolbarTool.HANDWRITING, SmartSuggest.detect(word, persian)?.tool)
        }
        assertEquals(ToolbarTool.WEATHER, SmartSuggest.detect("আবহাওয়া ", persian)?.tool)
        assertEquals(ToolbarTool.WEATHER, tool("weather", persian))
        assertNull(tool("আবহাওয়া", persian.copy(keywordScripts = SmartSuggest.KeywordScripts(languages = setOf("en")))))
    }

    @Test
    fun `every shipped word of a language can be typed, and belongs to one tool`() {
        for (language in ToolWords.languages) {
            val owner = HashMap<String, ToolbarTool>()
            for (tool in ToolbarTool.entries) {
                for (word in ToolWords.of(tool, setOf(language))) {
                    val found = SmartSuggest.keywordTail(word)
                    assertEquals("$language $word", word, found?.let { word.substring(it.start, it.end) })
                    assertNull("$language $word", owner.put(word, tool))
                }
            }
            assertFalse("no words for $language", owner.isEmpty())
        }
    }

    @Test
    fun `a language's words are defaults, so an unedited list stores nothing`() {
        val scripts = SmartSuggest.KeywordScripts(languages = setOf("en", "fa"))
        val shown = SmartSuggest.defaultKeywordsFor(ToolbarTool.HANDWRITING, scripts)
        assertEquals(listOf("handwrite", "دست\u200Cنویس"), shown)
        assertEquals("", SmartSuggest.withKeywords("", ToolbarTool.HANDWRITING, shown, scripts))
        // An edited list is the user's: another language adds nothing to it.
        val own = SmartSuggest.withKeywords("", ToolbarTool.HANDWRITING, listOf("ink"), scripts)
        assertEquals(listOf("ink"), SmartSuggest.keywordsFor(ToolbarTool.HANDWRITING, own, scripts))
    }

    private fun tool(word: String, ctx: SmartSuggest.Context) = SmartSuggest.keywordTool(word, ctx)

    @Test
    fun `the first tool to claim a word keeps it, whatever its case rule`() {
        val (first, second) = ToolbarTool.entries.filter { it == ToolbarTool.AI || it == ToolbarTool.TRANSLATE }
        val ctx = SmartSuggest.Context(
            enabledTools = ToolbarTool.entries,
            keywordOverrides = "${first.name}=Ask,only;${second.name}=ask,Tr",
        )
        assertEquals(first, tool("ask", ctx))
        assertEquals(first, tool("ASK", ctx))
        // Marked case-sensitive, the first one answers to its own capitals only.
        val exact = ctx.copy(caseSensitiveKeywords = first.name)
        assertEquals(first, tool("Ask", exact))
        assertEquals(second, tool("ask", exact))
        assertNull(tool("ONLY", exact))
        assertEquals(second, tool("tr", exact))
    }

    @Test
    fun `a change of tools, words or scripts is seen at once`() {
        val ctx = SmartSuggest.Context(enabledTools = setOf(ToolbarTool.TRANSLATE), keywordOverrides = "TRANSLATE=tr")
        assertEquals(ToolbarTool.TRANSLATE, tool("tr", ctx))
        assertNull(tool("tr", ctx.copy(enabledTools = setOf(ToolbarTool.AI))))
        assertEquals(ToolbarTool.TRANSLATE, tool("tr", ctx.copy(enabledTools = setOf(ToolbarTool.TRANSLATE, ToolbarTool.AI))))
        assertNull(tool("tr", ctx.copy(keywordOverrides = "TRANSLATE=other")))
        val shipped = ctx.copy(keywordOverrides = "")
        assertEquals(ToolbarTool.TRANSLATE, tool("翻译", shipped))
        assertNull(tool("翻译", shipped.copy(keywordScripts = SmartSuggest.KeywordScripts())))
    }

    @Test
    fun `letting the patterns go changes no chip`() {
        val ctx = SmartSuggest.Context(enabledTools = ToolbarTool.entries, todayJdn = 2461402)
        val texts = listOf("12*4", "see you on friday", "aug 14", "5 ft", "what song is this", "open calculator", "sale 20% of 50")
        val before = texts.map { SmartSuggest.detect(it, ctx) }
        SmartSuggest.releasePatterns()
        assertEquals(before, texts.map { SmartSuggest.detect(it, ctx) })
    }
}
