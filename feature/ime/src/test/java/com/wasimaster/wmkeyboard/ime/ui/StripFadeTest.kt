package com.wasimaster.wmkeyboard.ime.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** The suggestion strip's fades: how far in they are, and what a key going down does to them. */
class StripFadeTest {

    @Test
    fun `a fade runs straight from one end to the other`() {
        assertEquals(0f, stripFadeAt(0f, 1f, elapsedMs = 0, durationMs = 80, touched = false), DELTA)
        assertEquals(0.5f, stripFadeAt(0f, 1f, elapsedMs = 40, durationMs = 80, touched = false), DELTA)
        assertEquals(1f, stripFadeAt(0f, 1f, elapsedMs = 80, durationMs = 80, touched = false), DELTA)
        assertEquals(0.25f, stripFadeAt(1f, 0f, elapsedMs = 60, durationMs = 80, touched = false), DELTA)
    }

    @Test
    fun `a frame stamped before the fade began does not run it backwards`() {
        assertEquals(1f, stripFadeAt(1f, 0f, elapsedMs = -5, durationMs = 80, touched = false), DELTA)
    }

    @Test
    fun `a key going down ends a fade where it was headed`() {
        assertEquals(1f, stripFadeAt(0f, 1f, elapsedMs = 8, durationMs = 80, touched = true), DELTA)
        assertEquals(0f, stripFadeAt(1f, 0f, elapsedMs = 8, durationMs = 80, touched = true), DELTA)
    }

    @Test
    fun `the first words are simply there`() {
        val fade = StripWordFade()
        val run = fade.show(listOf("the"), animate = true)
        assertEquals(1f, fade.progress(run), DELTA)
    }

    @Test
    fun `changed words start from nothing and unchanged ones stay put`() {
        val fade = StripWordFade()
        val first = fade.show(listOf("the", "then"), animate = true)
        val second = fade.show(listOf("the", "they"), animate = true)
        assertNotEquals(first, second)
        assertEquals("a word that changed", 0f, fade.progress(second), DELTA)
        assertEquals("a word that did not", 1f, fade.progress(first), DELTA)
    }

    @Test
    fun `the same words again start nothing`() {
        val fade = StripWordFade()
        val run = fade.show(listOf("the"), animate = true)
        assertEquals(run, fade.show(listOf("the"), animate = true))
        assertEquals(1f, fade.progress(run), DELTA)
    }

    @Test
    fun `with the fade off changed words are there at once`() {
        val fade = StripWordFade()
        fade.show(listOf("the"), animate = true)
        val run = fade.show(listOf("they"), animate = false)
        assertEquals(1f, fade.progress(run), DELTA)
    }

    private companion object {
        const val DELTA = 0.001f
    }
}
