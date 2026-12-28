package com.wasimaster.wmkeyboard.ime.aichat

import com.wasimaster.wmkeyboard.core.aichat.AiChatConversation
import com.wasimaster.wmkeyboard.core.aichat.AiChatMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The passages of a long text that go to a model with a small window (#1880). */
class LongTextsTest {

    private val filler = (1..60).joinToString("\n\n") {
        "Section $it speaks of the harbour, its boats and the weather there in year $it, at some length and to no end."
    }
    private val article = "Wikipedia article: Port Vell\nA town by the sea.\n\n$filler\n\n" +
        "Economía\nLos artículos de cerámica se exportan desde 1890 a toda Europa.\n\n$filler"

    private fun user(content: String, attachment: String = "") =
        AiChatMessage(role = AiChatMessage.ROLE_USER, content = content, timestamp = 0, attachment = attachment)

    private fun answer(content: String) = AiChatMessage(role = AiChatMessage.ROLE_ASSISTANT, content = content, timestamp = 0)

    private fun chat(vararg messages: AiChatMessage) =
        AiChatConversation(id = 1, createdAt = 0, updatedAt = 0, messages = messages.toList())

    @Test
    fun `a text that fits goes whole`() {
        assertEquals("Short.", LongTexts.pick("Short.", "what?", room = 100))
        val message = user("What is it?", "A short text.")
        val sent = LongTexts.fit(chat(message), message.promptText(), room = 1_000)
        assertEquals(message.promptText(), sent.text)
        assertFalse(sent.cut)
    }

    @Test
    fun `the passage the question is about is in, with the opening and in order`() {
        val picked = LongTexts.pick(article, "¿Desde cuándo se exporta la ceramica?", room = 600)
        assertTrue("1890" in picked)
        // Its heading comes with it.
        assertTrue("Economía\nLos artículos" in picked)
        assertTrue("Port Vell" in picked)
        assertTrue(picked.indexOf("Port Vell") < picked.indexOf("1890"))
        assertTrue("[…]" in picked)
        assertTrue(LongTexts.tokens(picked) <= 600)
    }

    @Test
    fun `a question that shares no word gets passages from all through the text`() {
        val text = (1..80).joinToString("\n") { "Paragraph number $it holds a few plain words, and then it stops here." }
        val picked = LongTexts.pick(text, "Resume esto", room = 400)
        val numbers = Regex("number (\\d+)").findAll(picked).map { it.groupValues[1].toInt() }.toList()
        assertEquals(numbers.sorted(), numbers)
        assertEquals(1, numbers.first())
        assertTrue(numbers.last() > 40)
    }

    @Test
    fun `only the attached text is cut, not the question or its frame`() {
        val message = user("When did the ceramics start to be exported?", article)
        val sent = LongTexts.fit(chat(message), message.promptText(), room = 700)
        assertTrue(sent.cut)
        assertTrue(sent.text.startsWith("When did the ceramics start to be exported?\n\n<text>\n"))
        assertTrue(sent.text.endsWith("\n</text>"))
        assertTrue(LongTexts.tokens(sent.text) <= 700)
        assertTrue(sent.leftOut.isEmpty())
    }

    @Test
    fun `a later question gets the earlier text's passages for itself`() {
        val chat = chat(user("Who lives there?", article), answer("Nobody says."), user("¿Y la cerámica?"))
        val sent = LongTexts.fit(chat, "¿Y la cerámica?", room = 700)
        assertEquals(setOf(0), sent.leftOut)
        assertTrue("1890" in sent.text)
        val seeded = LongTexts.withoutTexts(chat.messages[0]).promptText()
        assertTrue(seeded.startsWith("Who lives there?"))
        assertFalse("harbour" in seeded)
        // With room for the whole of it, nothing moves.
        assertTrue(LongTexts.fit(chat, "¿Y la cerámica?", room = 50_000).leftOut.isEmpty())
    }

    @Test
    fun `a text with no spaces or line breaks is still cut and matched`() {
        val text = "これは港の町です。".repeat(200) + "陶器は一八九〇年から輸出された。" + "これは港の町です。".repeat(200)
        val picked = LongTexts.pick(text, "陶器の輸出はいつから？", room = 1_500)
        assertTrue("一八九〇年" in picked)
        assertTrue(LongTexts.tokens(picked) <= 1_500)
        // One run of letters with nothing to split at.
        assertTrue(LongTexts.pick("x".repeat(9_000), "?", room = 300).length < 1_100)
    }

    @Test
    fun `the window is the setting, or less where the file was built for less`() {
        assertEquals(4_096, LongTexts.window("qwen3-0.6b.gguf", 0, 4_096))
        assertEquals(8_192, LongTexts.window("qwen3-0.6b.gguf", 8_192, 4_096))
        assertEquals(1_280, LongTexts.window("Gemma3-1B-IT_q4_ekv1280.litertlm", 0, 4_096))
        assertTrue(LongTexts.room(4_096, system = "x".repeat(40_000)) >= 600)
    }
}
