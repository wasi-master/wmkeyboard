package com.wasimaster.wmkeyboard.core.util

import org.junit.Assert.assertEquals
import org.junit.Test

class UnsavedWorkTest {

    @Test
    fun `only what is there now is named, and one that fails to say is`() {
        var chat = false
        UnsavedWork.watch("a chat") { chat }
        assertEquals(emptyList<String>(), UnsavedWork.names())
        chat = true
        assertEquals(listOf("a chat"), UnsavedWork.names())
        UnsavedWork.watch("a chat") { error("gone") }
        assertEquals(listOf("a chat"), UnsavedWork.names())
        UnsavedWork.watch("a chat") { false }
        assertEquals(emptyList<String>(), UnsavedWork.names())
    }
}
