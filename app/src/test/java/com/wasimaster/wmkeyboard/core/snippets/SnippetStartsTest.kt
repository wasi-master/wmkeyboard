package com.wasimaster.wmkeyboard.core.snippets

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Snippets offered by how their text starts (#1714, #1740): [SnippetStarts]. */
class SnippetStartsTest {

    private val phone = Snippet(id = 1, label = "Phone", text = "9876-54321", trigger = "ph", offerFrom = 3)
    private val tags = Snippet(
        id = 2,
        label = "Tags",
        text = "#learning",
        alternates = listOf("#todo", "#timely", "#tomorrow"),
        offerFrom = 1,
    )
    private val quiet = Snippet(id = 3, label = "Plain", text = "987 is not offered", trigger = "q")

    private fun texts(typed: String, snippets: List<Snippet>) =
        SnippetStarts.find(snippets, typed).map { it.expansion }

    private fun texts(typed: String, vararg snippets: Snippet) =
        texts(typed, if (snippets.isEmpty()) listOf(phone, tags, quiet) else snippets.toList())

    @Test fun aNumberIsOfferedFromItsFirstDigits() {
        assertEquals(listOf("9876-54321"), texts("987"))
        // Past the point where a trigger of 987 would have had nothing more to say.
        assertEquals(listOf("9876-54321"), texts("98765"))
    }

    @Test fun notBeforeTheSnippetAsks() {
        assertTrue(texts("98").isEmpty())
    }

    @Test fun aSnippetThatDoesNotAskIsNeverOffered() {
        assertTrue(texts("987 ").isEmpty())
        assertTrue(SnippetStarts.find(listOf(quiet), "987").isEmpty())
    }

    @Test fun oneHashOffersEveryTagAndALetterNarrowsThem() {
        assertEquals(listOf("#learning", "#todo", "#timely", "#tomorrow"), texts("#"))
        assertEquals(listOf("#todo", "#timely", "#tomorrow"), texts("#t"))
        assertEquals(listOf("#todo", "#tomorrow"), texts("#to"))
        assertEquals(listOf("#todo", "#tomorrow"), texts("#TO"))
    }

    @Test fun whatIsAlreadyTypedInFullIsNotOffered() {
        assertTrue(texts("#todo").isEmpty())
        assertTrue(texts("9876-54321").isEmpty())
    }

    @Test fun aNumberMatchesWithoutItsMarks() {
        val id = Snippet(id = 4, label = "ID", text = "123.456.789-00", offerFrom = 3)
        assertEquals(listOf("123.456.789-00"), texts("12345", id))
        assertEquals(listOf("123.456.789-00"), texts("123.4", id))
        val intl = Snippet(id = 5, label = "Intl", text = "+44 (20) 7946 0000", offerFrom = 2)
        assertEquals(listOf("+44 (20) 7946 0000"), texts("+4420", intl))
    }

    @Test fun picturesAndTemplatesAreLeftOut() {
        val picture = Snippet(id = 6, label = "Cat", text = "#cat", image = "s_cat.png", offerFrom = 1)
        val dated = Snippet(id = 7, label = "Date", text = "#{date}", offerFrom = 1)
        assertTrue(texts("#", picture, dated).isEmpty())
    }

    @Test fun theOfferIsCapped() {
        val many = Snippet(
            id = 8,
            label = "Many",
            text = "#a0",
            alternates = (1..20).map { "#a$it" },
            offerFrom = 1,
        )
        assertEquals(SnippetStarts.MAX_OFFERS, SnippetStarts.find(listOf(many), "#a").size)
    }
}
