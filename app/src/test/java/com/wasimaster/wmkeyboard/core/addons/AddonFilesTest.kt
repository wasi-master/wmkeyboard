package com.wasimaster.wmkeyboard.core.addons

import com.wasimaster.wmkeyboard.core.prediction.CustomDictionaries
import com.wasimaster.wmkeyboard.core.vocab.VocabPacks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** A word list or vocabulary pack from an add-on can be switched off and on and stay the add-on's. */
class AddonFilesTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val key = "repo/addon"

    private fun vocabulary(): File {
        val result = VocabPacks.import(temp.root, "es", "Verbs", "hablar\tto speak\n".byteInputStream())
        return (result as VocabPacks.ImportResult.Imported).file
    }

    private fun dictionary(): File =
        File(CustomDictionaries.languageDir(temp.root, "en").apply { mkdirs() }, "words.txt").apply { writeText("hello 5\n") }

    private fun record(type: AddonType, file: File) =
        InstalledAddon(version = "1.0.0", type = type, localRef = file.absolutePath)

    /** The sweep the Add-ons screens make, for the types that are files. */
    private fun AddonStore.sweep(): InstalledAddon? {
        reconcileInstalled { AddonFiles.find(it) != null }
        return installed(key)
    }

    private fun staysTheAddons(type: AddonType, installed: File, switch: (File, Boolean) -> File) {
        val dir = temp.newFolder()
        val store = AddonStore(dir)
        val record = record(type, installed)
        store.markInstalled(key, record)

        var file = installed
        repeat(2) {
            file = switch(file, false)
            assertFalse(installed.exists())
            assertEquals(record, store.sweep())
            assertTrue(AddonFiles.isOff(record))
            assertEquals(file, AddonFiles.find(record))
            assertEquals(AddonFiles.onPath(record.localRef), AddonFiles.onPath(file.absolutePath))

            file = switch(file, true)
            assertEquals(installed, file)
            assertEquals(record, store.sweep())
            assertFalse(AddonFiles.isOff(record))
            assertEquals(file, AddonFiles.find(record))
        }
        // Kept on disk too, with the version an update is measured against.
        assertEquals("1.0.0", AddonStore(dir).installed(key)?.version)

        // Deleted while off, it is gone.
        assertTrue(switch(file, false).delete())
        assertNull(AddonFiles.find(record))
        assertFalse(AddonFiles.isOff(record))
        assertNull(store.sweep())
    }

    @Test
    fun `a vocabulary pack switched off and on keeps its record`() =
        staysTheAddons(AddonType.Vocabulary, vocabulary(), VocabPacks::setEnabled)

    @Test
    fun `a word list switched off and on keeps its record`() =
        staysTheAddons(AddonType.Dictionary, dictionary(), CustomDictionaries::setEnabled)

    @Test
    fun `the file found for a switched-off pack can be removed`() {
        val file = vocabulary()
        val record = record(AddonType.Vocabulary, file)
        VocabPacks.setEnabled(file, false)
        // What an uninstall and an update used to try, which left the pack behind.
        assertFalse(VocabPacks.remove(File(record.localRef)))
        assertTrue(VocabPacks.remove(AddonFiles.find(record)!!))
        assertTrue(VocabPacks.languages(temp.root).isEmpty())
        // So the updated pack takes the same name, not "Verbs (2)".
        assertEquals(file, vocabulary())
    }

    @Test
    fun `a record made with the switched-off name finds its file`() {
        val file = vocabulary()
        val record = record(AddonType.Vocabulary, VocabPacks.setEnabled(file, false))
        assertTrue(AddonFiles.isOff(record))
        VocabPacks.setEnabled(AddonFiles.find(record)!!, true)
        assertEquals(file, AddonFiles.find(record))
    }

    @Test
    fun `only a type that is switched off by renaming is looked for there`() {
        val keywords = File(temp.root, "emoji.tsv")
        File(temp.root, "emoji.tsv.off").writeText("x")
        assertNull(AddonFiles.find(record(AddonType.EmojiKeywords, keywords)))
        keywords.writeText("x")
        assertNotNull(AddonFiles.find(record(AddonType.EmojiKeywords, keywords)))
        assertFalse(AddonFiles.isOff(record(AddonType.EmojiKeywords, keywords)))
        assertNull(AddonFiles.find(InstalledAddon(type = AddonType.Vocabulary)))
    }

    @Test
    fun `the stores switch off with the ending the records are read with`() {
        assertEquals(VocabPacks.DISABLED_SUFFIX, AddonFiles.OFF_SUFFIX)
        assertEquals(CustomDictionaries.DISABLED_SUFFIX, AddonFiles.OFF_SUFFIX)
    }
}
