package com.wasimaster.wmkeyboard.core.todo

import org.junit.Assert.assertEquals
import org.junit.Test

class TodoLinesTest {

    @Test
    fun `a list becomes a task per line without its marks`() {
        val copied = "- milk\n* eggs\n\n1. bread\n- [ ] butter\n[x] jam\n"
        assertEquals(listOf("milk", "eggs", "bread", "butter", "jam"), TodoLines.tasksIn(copied))
    }

    @Test
    fun `one line is one task`() {
        assertEquals(listOf("Call the bank"), TodoLines.tasksIn("  Call the bank "))
        assertEquals(listOf("2026 report"), TodoLines.tasksIn("2026 report"))
    }

    @Test
    fun `a text with a long line is one task`() {
        val paragraph = "word ".repeat(40).trim()
        assertEquals(listOf("$paragraph Thanks"), TodoLines.tasksIn("$paragraph\nThanks"))
    }

    @Test
    fun `blank text is no task`() {
        assertEquals(emptyList<String>(), TodoLines.tasksIn(" \n \n"))
    }
}
