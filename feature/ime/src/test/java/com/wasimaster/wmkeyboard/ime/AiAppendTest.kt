package com.wasimaster.wmkeyboard.ime

import org.junit.Assert.assertEquals
import org.junit.Test

/** What an AI action that adds to the text puts between the text and its answer. */
class AiAppendTest {

    private fun joined(before: String, answer: String) = before + aiAppended(before.takeLast(2), answer)

    @Test
    fun `an answer that carries the text on starts a word of its own`() {
        assertEquals("I baked bread. It was good.", joined("I baked bread.", "It was good."))
        assertEquals("I baked bread", joined("I baked", "bread"))
        assertEquals("Done? \"Yes\"", joined("Done?", "\"Yes\""))
        assertEquals("خبزت الخبز. كان لذيذا", joined("خبزت الخبز.", "كان لذيذا"))
    }

    @Test
    fun `a space, a line break or an empty field needs none`() {
        assertEquals("I baked bread", joined("I baked ", "bread"))
        assertEquals("One.\nTwo.", joined("One.\n", "Two."))
        assertEquals("Two.", joined("", "Two."))
        assertEquals("One.\n\nTwo.", joined("One.", "\n\nTwo."))
    }

    @Test
    fun `an answer that starts with a closing mark follows the word directly`() {
        assertEquals("I baked, then ate", joined("I baked", ", then ate"))
        assertEquals("I baked.", joined("I baked", "."))
        assertEquals("(I baked)", joined("(I baked", ")"))
        assertEquals("“I baked”", joined("“I baked", "”"))
    }

    @Test
    fun `an opened bracket or quote is followed directly, a closed one is not`() {
        assertEquals("(and more", joined("(", "and more"))
        assertEquals("He said “yes", joined("He said “", "yes"))
        assertEquals("He said \"yes", joined("He said \"", "yes"))
        assertEquals("\"yes", joined("\"", "yes"))
        assertEquals("(\"yes", joined("(\"", "yes"))
        assertEquals("\"Hello.\" She left", joined("\"Hello.\"", "She left"))
    }

    @Test
    fun `a list or a heading starts on a line of its own`() {
        assertEquals("I baked bread.\n• Rye", joined("I baked bread.", "• Rye"))
        assertEquals("I baked bread.\n- Rye\n- Oat", joined("I baked bread.", "- Rye\n- Oat"))
        assertEquals("I baked bread.\n1. Rye\n2. Oat", joined("I baked bread.", "1. Rye\n2. Oat"))
        assertEquals("I baked bread.\n## Rye", joined("I baked bread.", "## Rye"))
        assertEquals("你好。\n• 世界", joined("你好。", "• 世界"))
        // Nothing to break where the line is new already.
        assertEquals("Bread:\n• Rye", joined("Bread:\n", "• Rye"))
        assertEquals("• Rye", joined("", "• Rye"))
        // A hashtag and a number are words.
        assertEquals("I baked bread. #rye", joined("I baked bread.", "#rye"))
        assertEquals("I baked 1. Then 2.", joined("I baked", "1. Then 2."))
    }

    @Test
    fun `a dash that stands apart and an emphasised word take a space`() {
        assertEquals("I baked bread — and ate it", joined("I baked bread", "— and ate it"))
        assertEquals("I baked bread—and ate it", joined("I baked bread", "—and ate it"))
        assertEquals("I baked bread — and", joined("I baked bread ", "— and"))
        assertEquals("I baked bread. **Then** I ate", joined("I baked bread.", "**Then** I ate"))
        assertEquals("I baked bread. _Then_ I ate", joined("I baked bread.", "_Then_ I ate"))
        assertEquals("I baked bread. `rye`", joined("I baked bread.", "`rye`"))
        assertEquals("你好**世界**", joined("你好", "**世界**"))
        assertEquals("(**rye**", joined("(", "**rye**"))
    }

    @Test
    fun `scripts written without spaces get none`() {
        assertEquals("你好世界", joined("你好", "世界"))
        assertEquals("今日は晴れ。明日も晴れ。", joined("今日は晴れ。", "明日も晴れ。"))
        assertEquals("コーヒーを飲む", joined("コーヒー", "を飲む"))
        assertEquals("สวัสดีครับ", joined("สวัสดี", "ครับ"))
        assertEquals("សួស្តីបង", joined("សួស្តី", "បង"))
        assertEquals("ສະບາຍດີເຈົ້າ", joined("ສະບາຍດີ", "ເຈົ້າ"))
    }
}
