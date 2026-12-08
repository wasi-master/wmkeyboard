package com.wasimaster.wmkeyboard.core.voice.whistle

import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// After the tests in PR #548 by @Guillermode20.
class WhistleTest {

    @Test fun mapsKeyboardLanguagesToWhistleCodes() {
        assertEquals("de", WhistleLanguages.codeFor("DE-de"))
        assertEquals("en", WhistleLanguages.codeFor("en_GB"))
        assertEquals("pl", WhistleLanguages.codeFor("pl"))
        assertNull(WhistleLanguages.codeFor("bn"))
        assertNull(WhistleLanguages.codeFor("ja"))
    }

    @Test fun aRightSizedFileCountsAsDownloaded() = withTempDir { root ->
        val model = WhistleModelStore.modelFile(root)
        model.parentFile?.mkdirs()
        model.writeBytes(byteArrayOf(1, 2, 3))
        assertFalse(WhistleModelStore.isDownloaded(root))
        RandomAccessFile(model, "rw").use { it.setLength(WhistleModelStore.MODEL_BYTES) }
        assertTrue(WhistleModelStore.isDownloaded(root))
    }

    @Test fun importRefusesAFileWithTheWrongHash() = withTempDir { root ->
        val source = File(root, "incoming.cact")
        RandomAccessFile(source, "rw").use { it.setLength(WhistleModelStore.MODEL_BYTES) }
        assertFalse(WhistleModelStore.install(root, source))
        assertFalse(WhistleModelStore.modelFile(root).exists())
        assertFalse(WhistleModelStore.partialFile(root).exists())
    }

    // #1748: a fine-tune of Whistle goes in as the user's own model.
    @Test fun aCactusFileOfTheUsersOwnIsImportedBesideTheDownload() = withTempDir { root ->
        val source = File(root, "whistle-hinglish.cact")
        RandomAccessFile(source, "rw").use { file ->
            file.setLength(2_000_000L)
            file.write(byteArrayOf(0x84.toByte(), 0x2a, 0xe1.toByte(), 0x05))
        }
        assertFalse(WhistleModelStore.isReady(root))
        assertFalse(WhistleModelStore.covers(root, "hi_rom"))
        assertTrue(WhistleModelStore.installCustom(root, source, source.name))
        assertTrue(WhistleModelStore.isReady(root))
        assertEquals(WhistleModelStore.customFile(root), WhistleModelStore.activeFile(root))
        assertTrue(WhistleModelStore.isCustom(WhistleModelStore.activeFile(root)))
        assertTrue(WhistleModelStore.isUsable(WhistleModelStore.activeFile(root)))
        assertEquals("whistle-hinglish.cact", WhistleModelStore.customName(root))
        assertTrue(WhistleModelStore.covers(root, "hi_rom"))
        // Deleting the download leaves it; deleting it goes back to the download.
        WhistleModelStore.delete(root)
        assertTrue(WhistleModelStore.hasCustom(root))
        WhistleModelStore.deleteCustom(root)
        assertFalse(WhistleModelStore.hasCustom(root))
        assertNull(WhistleModelStore.customName(root))
        assertEquals(WhistleModelStore.modelFile(root), WhistleModelStore.activeFile(root))
    }

    @Test fun aFileThatIsNoCactusModelIsRefused() = withTempDir { root ->
        val source = File(root, "notes.cact")
        RandomAccessFile(source, "rw").use { it.setLength(2_000_000L) }
        assertFalse(WhistleModelStore.installCustom(root, source, source.name))
        assertFalse(WhistleModelStore.hasCustom(root))
        assertFalse(WhistleModelStore.covers(root, "bn"))
    }

    private fun withTempDir(block: (File) -> Unit) {
        val root = Files.createTempDirectory("whistle-").toFile()
        try {
            block(root)
        } finally {
            root.deleteRecursively()
        }
    }
}
