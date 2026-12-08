package com.wasimaster.wmkeyboard.core.snippets

import org.junit.Assert.assertEquals
import org.junit.Test

/** Triggers inside a dictated phrase (#1731). */
class SnippetWordsTest {

    private val swaps = mapOf("yah" to "ye", "vahaan" to "wahan", "afaik" to "as far as I know")

    private fun expand(text: String) = SnippetWords.expandEach(text) { swaps[it.lowercase()] }

    @Test
    fun `whole words are expanded and everything around them stays`() {
        assertEquals("ye bilkul theek hai, wahan chalenge.", expand("yah bilkul theek hai, vahaan chalenge."))
        assertEquals("as far as I know it works", expand("afaik it works"))
    }

    @Test
    fun `a word inside another word is left alone`() {
        assertEquals("yahoo yahs", expand("yahoo yahs"))
    }

    @Test
    fun `quote marks around a word are kept and not looked up`() {
        assertEquals("'ye' and yah's", expand("'yah' and yah's"))
    }

    @Test
    fun `an answer is never looked up again`() {
        val chain = mapOf("a" to "b c", "b" to "x")
        assertEquals("b c c b c", SnippetWords.expandEach("a c a") { chain[it] })
    }

    @Test
    fun `the snippets index answers for its expanding triggers`() {
        val store = SnippetStore(null)
        store.add(Snippet(id = 0, label = "ye", text = "ye", trigger = "yah"))
        val out = SnippetWords.expandEach("Yah, vahaan") { word -> store.matchTrigger(word)?.text }
        assertEquals("ye, vahaan", out)
    }
}
