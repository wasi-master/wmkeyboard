package com.wasimaster.wmkeyboard.core.vocab

import com.wasimaster.wmkeyboard.core.vocab.VocabImportLanguage.Item
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VocabImportLanguageTest {

    private fun deck(language: String? = null) = Item(packFile = false, language = language)
    private fun pack(language: String?) = Item(packFile = true, language = language)

    private fun languages(items: List<Item>, chosen: String): List<String> =
        VocabImportLanguage.plan(items).let { plan -> items.indices.map { plan.languageOf(it, chosen) } }

    @Test
    fun `one answer is for every deck`() {
        val decks = List(5) { deck() }
        assertEquals("en", VocabImportLanguage.plan(decks).start)
        assertEquals(List(5) { "es" }, languages(decks, "es"))
    }

    @Test
    fun `the question starts at what the decks say when they agree`() {
        assertEquals("es", VocabImportLanguage.plan(listOf(deck("es"), deck(), deck("es"))).start)
        assertEquals("en", VocabImportLanguage.plan(listOf(deck("es"), deck("fr"))).start)
        assertEquals(listOf("de", "de"), languages(listOf(deck("es"), deck()), "de"))
    }

    @Test
    fun `a pack that knows its language keeps it beside decks`() {
        val items = listOf(deck(), pack("de"), pack(null))
        val plan = VocabImportLanguage.plan(items)
        assertEquals("en", plan.start)
        assertTrue(plan.someKeepTheirs)
        assertEquals(listOf("es", "de", "es"), languages(items, "es"))
    }

    @Test
    fun `packs in one language can be changed and packs in several are kept`() {
        assertEquals("es", VocabImportLanguage.plan(listOf(pack("es"), pack("es"))).start)
        assertEquals(listOf("fr", "fr"), languages(listOf(pack("es"), pack("es")), "fr"))
        val mixed = listOf(pack("es"), pack("de"))
        assertNull(VocabImportLanguage.plan(mixed).start)
        assertEquals(listOf("es", "de"), languages(mixed, "fr"))
    }

    @Test
    fun `a catalogue pack is never asked about`() {
        val catalogue = Item(packFile = true, language = "en", fixed = true)
        assertNull(VocabImportLanguage.plan(listOf(catalogue)).start)
        assertEquals(listOf("en", "es"), languages(listOf(catalogue, deck()), "es"))
        assertNull(VocabImportLanguage.plan(emptyList()).start)
        assertFalse(VocabImportLanguage.plan(listOf(deck())).someKeepTheirs)
    }

    @Test
    fun `what is said counts only when it comes to one language`() {
        val ids = mapOf("es_ES" to "es", "es_MX" to "es", "Spanish" to "es", "fr_FR" to "fr")
        fun resolve(vararg stated: String) = VocabImportLanguage.resolve(stated.toSet(), ids::get)
        assertEquals("es", resolve("es_ES", "es_MX", "Palabra"))
        assertEquals("es", resolve("Spanish"))
        assertNull(resolve("es_ES", "fr_FR"))
        assertNull(resolve("Palabra"))
        assertNull(resolve())
    }
}
