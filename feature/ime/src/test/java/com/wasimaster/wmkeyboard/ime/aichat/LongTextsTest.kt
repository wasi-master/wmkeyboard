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
        assertTrue(LongTexts.tokens(sent.text) <= 700)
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

    @Test
    fun `what was said before takes its part of the room`() {
        val talk = (1..12).flatMap { listOf(user("Question $it?"), answer("A long answer. ".repeat(40))) }
        val messages = arrayOf(user("Who lives there?", article), answer("Nobody says."), *talk.toTypedArray(), user("¿Y la cerámica?"))
        val chat = chat(*messages)
        val room = 1_600
        val sent = LongTexts.fit(chat, "¿Y la cerámica?", room)
        assertTrue("1890" in sent.text)
        assertTrue(sent.from > 0)
        assertEquals(AiChatMessage.ROLE_USER, chat.messages[sent.from].role)
        val replayed = (sent.from until chat.messages.lastIndex).sumOf { LongTexts.tokens(chat.messages[it].promptText()) }
        assertTrue(replayed + LongTexts.tokens(sent.text) <= room)
        // A long talk with no long text in it is the engine's to shorten, as ever.
        val plain = LongTexts.fit(chat(*talk.toTypedArray(), user("And?")), "And?", room)
        assertFalse(plain.cut)
        assertEquals(0, plain.from)
    }

    @Test
    fun `a question with a text of its own still gets the earlier one's passages`() {
        val asked = user("Does this match what it says of the cerámica?", "My paragraph: ceramics left the port in 1890.")
        val chat = chat(user("Who lives there?", article), answer("Nobody says."), asked)
        val sent = LongTexts.fit(chat, asked.promptText(), room = 900)
        assertTrue("My paragraph" in sent.text)
        assertTrue("se exportan desde 1890" in sent.text)
        assertTrue(LongTexts.tokens(sent.text) <= 900)
    }

    @Test
    fun `two texts attached earlier both send their passages`() {
        val other = "$filler\n\nThe lighthouse of Cap Gris burned down in 1911 and was not rebuilt.\n\n$filler"
        val chat = chat(
            user("Read this", article), answer("Done."), user("And this", other), answer("Done."),
            user("Compare the cerámica and the lighthouse"),
        )
        val sent = LongTexts.fit(chat, "Compare the cerámica and the lighthouse", room = 1_400)
        assertEquals(setOf(0, 2), sent.leftOut)
        assertTrue("1890" in sent.text)
        assertTrue("1911" in sent.text)
    }

    @Test
    fun `a later question reaches the part of the text its message did not keep`() {
        val kept = article.take(3_000)
        val chat = chat(user("Who sails the boats?", kept), answer("Nobody says."), user("¿Y la cerámica?"))
        val full = { part: String -> if (part == kept) article else part }
        assertTrue("1890" in LongTexts.fit(chat, "¿Y la cerámica?", room = 700, full).text)
        // With room for all that was kept, only what is new goes along.
        val roomy = LongTexts.fit(chat, "¿Y la cerámica?", room = 9_000, full)
        assertTrue(roomy.leftOut.isEmpty())
        assertTrue("1890" in roomy.text)
        assertTrue("1890" in LongTexts.more(chat, full, 8_000, String::length))
        assertEquals("", LongTexts.more(chat, { it }, 8_000, String::length))
    }

    @Test
    fun `the opening goes even when its first paragraph is long`() {
        val text = "Port Vell is a town by the sea. " + "It has a harbour with boats in it. ".repeat(15) + "\n\n" + filler
        val picked = LongTexts.pick(text, "Resume esto", room = 400)
        assertTrue("Port Vell is a town" in picked)
        assertTrue(LongTexts.tokens(picked) <= 400)
    }

    @Test
    fun `words found all through the text do not say where to look`() {
        // "speaks", "boats" and "the" are in every passage of it.
        val picked = LongTexts.pick(filler, "Give me the boats this speaks of", room = 500)
        val sections = Regex("Section (\\d+)").findAll(picked).map { it.groupValues[1].toInt() }.toList()
        assertEquals(1, sections.first())
        assertTrue(sections.last() > 30)
    }

    @Test
    fun `the question before says who he is`() {
        val text = "$filler\n\nMaurice Gibb was the bass player. He died in Miami in 2003.\n\n$filler"
        val alone = LongTexts.pick(text, "And when did this happen?", room = 300)
        val talked = LongTexts.pick(text, "And when did this happen?", room = 300, context = "Who was Maurice Gibb?")
        assertFalse("2003" in alone)
        assertTrue("2003" in talked)
    }

    @Test
    fun `vowel marks and hamzas left out still match`() {
        assertEquals(LongTexts.terms("احمد"), LongTexts.terms("أحمد"))
        assertEquals(LongTexts.terms("محمد"), LongTexts.terms("مُحَمَّد"))
        assertEquals(LongTexts.terms("שלום"), LongTexts.terms("שָׁלוֹם"))
        // A vowel sign in Bengali is part of the word.
        assertFalse(LongTexts.terms("কাল") == LongTexts.terms("কল"))
    }

    @Test
    fun `Burmese, Khmer and Lao are matched inside a run of text`() {
        assertTrue(LongTexts.terms("ကျွန်တော်မြန်မာစကားပြော").containsAll(LongTexts.terms("မြန်မာ")))
        assertTrue(LongTexts.terms("ខ្ញុំនិយាយភាសាខ្មែរ").containsAll(LongTexts.terms("ភាសា")))
        assertTrue(LongTexts.terms("ຂ້ອຍເວົ້າພາສາລາວ").containsAll(LongTexts.terms("ພາສາ")))
    }

    @Test
    fun `a long question about a long text is quick`() {
        val text = (0 until 200_000).map { '\u4E00' + (it * 7_919L % 20_000).toInt() }.joinToString("")
        val question = text.substring(50_000, 70_000)
        val started = System.nanoTime()
        LongTexts.pick(text, question, 20_000, String::length)
        assertTrue((System.nanoTime() - started) / 1_000_000 < 10_000)
    }

    @Test
    fun `whole texts are found by the part a message kept`() {
        val texts = WholeTexts()
        texts.keep(1, "abc", "abcdef")
        texts.keep(1, "bcd", "abcdef")
        assertEquals("abcdef", texts.of("abc"))
        assertEquals("abcdef", texts.of("bcd"))
        assertEquals("other", texts.of("other"))
        texts.forget(1)
        assertEquals("abc", texts.of("abc"))
        (1L..5L).forEach { texts.keep(it, "part $it", "part $it and more") }
        assertEquals("part 1", texts.of("part 1"))
        assertEquals("part 5 and more", texts.of("part 5"))
    }

    @Test
    fun `a short text's own section is found by the word it is about`() {
        fun passage(about: String) = "This paragraph is on $about and goes on for a while, " + "with more to say of it. ".repeat(18)
        val text = listOf("phones", "screens", "sound", "cases", "the battery one", "the battery two", "the battery three", "price", "colour", "boxes")
            .joinToString("\n") { passage(it) }
        val picked = LongTexts.pick(text, "What about the battery?", room = 700)
        assertTrue("battery" in picked)
    }

    @Test
    fun `two texts share what goes along from them`() {
        val a = "Cap Gris\n\n$filler\n\n" + "The climate of Cap Gris is mild.\n\n" + filler
        val b = filler + "\n\n" + (1..12).joinToString("\n") { "In town $it the climate is dry, and " + "it seldom rains there. ".repeat(20) } + "\n\n" + filler
        val whole = mapOf(a.take(3_000) to a, b.take(3_000) to b)
        val chat = chat(
            user("Read this", a.take(3_000)), answer("Done."), user("And this", b.take(3_000)), answer("Done."),
            user("How does the climate compare?"),
        )
        val more = LongTexts.more(chat, { whole[it] ?: it }, 6_000, String::length)
        assertTrue("Cap Gris is mild" in more)
        assertTrue("In town" in more)
        assertTrue(more.length <= 6_000)
    }
}
