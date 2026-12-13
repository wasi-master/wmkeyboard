package com.wasimaster.wmkeyboard.core.localllm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What a chat leaves out once it outgrows the window, and which models reason (#1799). */
class ChatWindowTest {

    @Test
    fun `a chat that fits leaves nothing out`() {
        assertEquals(0, ChatWindow.dropped(listOf(50, 200, 50, 200), already = 0, fixed = 800, window = 4096))
    }

    @Test
    fun `a chat that outgrew the window loses half of what it may take at once`() {
        // 4096 less 1000 fixed and 512 for the answer leaves 2584 for turns.
        val turns = List(12) { 250 }
        assertEquals(8, ChatWindow.dropped(turns, already = 0, fixed = 1000, window = 4096))
    }

    @Test
    fun `the next messages leave the same turns out`() {
        val turns = List(12) { 250 }
        val first = ChatWindow.dropped(turns, already = 0, fixed = 1000, window = 4096)
        assertEquals(first, ChatWindow.dropped(turns + listOf(250, 250), already = first, fixed = 1000, window = 4096))
    }

    @Test
    fun `a message that fills the window by itself leaves every turn out`() {
        assertEquals(3, ChatWindow.dropped(listOf(100, 100, 100), already = 0, fixed = 5000, window = 4096))
    }

    @Test
    fun `the answer keeps room, less of it in a small window`() {
        assertEquals(128, ChatWindow.answerRoom(1024))
        assertEquals(512, ChatWindow.answerRoom(32_768))
    }

    @Test
    fun `a model that is told not to reason opens on its answer`() {
        assertTrue(LocalLlmCatalog.opensThinking("gguf-bonsai2-4b", thinking = true))
        assertFalse(LocalLlmCatalog.opensThinking("gguf-bonsai2-4b", thinking = false))
        // DeepSeek R1's template opens the block whatever it is told.
        assertTrue(LocalLlmCatalog.opensThinking("deepseek-r1-qwen-1.5b", thinking = false))
        assertFalse(LocalLlmCatalog.opensThinking("gguf-gemma3-1b", thinking = true))
    }

    @Test
    fun `an imported file reasons by its name`() {
        assertTrue(LocalLlmCatalog.reasons(LocalLlmStore.CUSTOM_PREFIX + "Ternary-Bonsai-2-4B-Q2_0.gguf"))
        assertFalse(LocalLlmCatalog.reasons(LocalLlmStore.CUSTOM_PREFIX + "gemma-3-1b-it-Q4_0.gguf"))
        assertFalse(LocalLlmCatalog.reasons(null))
    }

    @Test
    fun `models with a running state are told from those with a cache`() {
        assertTrue(GgufFile.keepsRunningState("qwen35"))
        assertTrue(GgufFile.keepsRunningState("lfm2moe"))
        assertFalse(GgufFile.keepsRunningState("qwen3"))
        assertFalse(GgufFile.keepsRunningState("llama"))
        assertFalse(GgufFile.keepsRunningState(null))
    }
}
