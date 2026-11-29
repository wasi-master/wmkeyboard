package com.wasimaster.wmkeyboard.ime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** How Translate rewrites what it typed into the field (#1624). */
class LiveTranslationTest {

    private fun applied(typed: String, wanted: String): String {
        val edit = liveTranslationEdit(typed, wanted) ?: return typed
        return typed.dropLast(edit.delete) + edit.insert
    }

    @Test
    fun `the first translation is typed and an unchanged one is not`() {
        assertEquals(LiveTranslationEdit(0, "Hola"), liveTranslationEdit("", "Hola"))
        assertNull(liveTranslationEdit("Hola", "Hola"))
        assertNull(liveTranslationEdit("", ""))
    }

    @Test
    fun `the words that stayed are not typed again`() {
        assertEquals(LiveTranslationEdit(5, "bonita"), liveTranslationEdit("una casa chica", "una casa bonita"))
        assertEquals(LiveTranslationEdit(4, "casa chica"), liveTranslationEdit("una casa", "una casa chica"))
    }

    @Test
    fun `emptying the box takes all of it out`() {
        assertEquals(LiveTranslationEdit(9, ""), liveTranslationEdit("una casa.", ""))
    }

    @Test
    fun `every change ends on the wanted text`() {
        val steps = listOf(
            "", "Hello", "Hello my", "Hello, my friend", "Hello", "Good day 👨‍👩‍👧", "Good day 👨‍👩‍👦", "こんにちは", "こんばんは", "",
        )
        for ((typed, wanted) in steps.zipWithNext()) assertEquals(wanted, applied(typed, wanted))
    }
}
