package com.wasimaster.wmkeyboard.ime

import com.wasimaster.wmkeyboard.core.snippets.Snippet
import com.wasimaster.wmkeyboard.core.snippets.SnippetStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Snippet triggers in the keyboard's own boxes (#1847), read off the box's text. */
class CaptureSnippetsTest {

    private val store = SnippetStore(null).apply {
        add("way", "by the way", trigger = "btw")
        add("shrug", "oh well", trigger = ":shrug")
        add("letter", "Dear {cursor},", trigger = "dear")
        add(Snippet(id = 0, label = "sig", text = "Best regards", trigger = "sgn", immediate = true))
        add(Snippet(id = 0, label = "mail", text = "me@example.com", trigger = "eml", confirm = true))
        add(Snippet(id = 0, label = "cat", text = "cat", trigger = "pic", image = "0123456789abcdef.png"))
    }
    private val context = { SnippetStore.Companion.Context() }

    private fun ended(head: String) = CaptureSnippets.atWordEnd(store, head, context) { true }

    @Test
    fun aTriggerExpandsAsItsWordEnds() {
        val hit = ended("so btw")
        assertNotNull(hit)
        assertEquals("by the way", hit!!.text)
        assertEquals("so by the way", CaptureSnippets.applied(CaretText("so btw"), hit).text)
        assertEquals(":shrug", ended("x :shrug")?.consumed)
        assertNull(ended("abtw"))
        assertNull(ended("so "))
    }

    @Test
    fun theCaretParksWhereTheSnippetWantsIt() {
        val hit = ended("dear")!!
        assertTrue(hit.parked)
        val after = CaptureSnippets.applied(CaretText("dear!", 4), hit)
        assertEquals("Dear ,!", after.text)
        assertEquals(5, after.at)
    }

    @Test
    fun picturesAndAskingTriggersStayAsTyped() {
        assertNull(ended("pic"))
        assertNull(ended("eml"))
        assertEquals("me@example.com", CaptureSnippets.offer(store, "to eml", context)?.choices?.single()?.text)
        assertNull(CaptureSnippets.offer(store, "to btw", context))
    }

    @Test
    fun anImmediateTriggerFiresOnItsLastLetterUnlessEscaped() {
        assertEquals("Best regards", CaptureSnippets.asTyped(store, "ok sgn", '\\', context)?.text)
        val escaped = CaptureSnippets.asTyped(store, "ok \\sgn", '\\', context)!!
        assertEquals("sgn", escaped.text)
        assertFalse(escaped.undoable)
        assertNull(CaptureSnippets.asTyped(store, "ok btw", '\\', context))
    }
}
