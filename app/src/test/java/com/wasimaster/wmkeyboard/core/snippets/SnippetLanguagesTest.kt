package com.wasimaster.wmkeyboard.core.snippets

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** A snippet kept to some languages ([Snippet.languages]): `be` is `me` in Spanish and stays `be` in English. */
class SnippetLanguagesTest {

    private val store = SnippetStore(null).apply {
        add(Snippet(id = 0, label = "me", text = "me", trigger = "be", languages = listOf("es")))
        add(Snippet(id = 0, label = "omw", text = "on my way", trigger = "omw"))
    }

    @Test fun aTriggerWorksInItsOwnLanguagesOnly() {
        store.setLanguage("es")
        assertEquals("me", store.matchTrigger("be")?.text)
        store.setLanguage("en")
        assertNull(store.matchTrigger("be"))
        assertEquals("on my way", store.matchTrigger("omw")?.text)
        store.setLanguage("es")
        assertEquals("me", store.matchTrigger("be")?.text)
    }

    @Test fun withNoLanguageToldEverySnippetWorks() {
        assertEquals("me", store.matchTrigger("be")?.text)
    }

    @Test fun aFolderIsKeptToALanguageAtOnce() {
        store.editFolder(0, SnippetBulkEdit(languages = listOf("en")))
        store.setLanguage("es")
        assertNull(store.matchTrigger("omw"))
    }
}
