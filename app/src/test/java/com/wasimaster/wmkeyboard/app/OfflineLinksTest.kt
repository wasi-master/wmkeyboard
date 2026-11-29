package com.wasimaster.wmkeyboard.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineLinksTest {

    @Test
    fun addressesAreTheFilesInOrderAndOnce() {
        val links = listOf(
            OfflineLink("Release page", "https://example.com/releases/v1", page = true),
            OfflineLink("Model", "https://example.com/a.bin"),
            OfflineLink("Vocabulary, shared", "https://example.com/v.bin"),
            OfflineLink("Vocabulary, shared", "https://example.com/v.bin"),
        )
        assertEquals(listOf("https://example.com/a.bin", "https://example.com/v.bin"), links.fileAddresses())
    }

    @Test
    fun onlyPagesGiveNoAddresses() {
        assertTrue(listOf(OfflineLink("Packs", "https://example.com/packs", page = true)).fileAddresses().isEmpty())
    }
}
