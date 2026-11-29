package com.wasimaster.wmkeyboard.core.vocab

import com.wasimaster.wmkeyboard.core.script.LanguageRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Every language the app has can hold vocabulary: the path checks turn none of them away. */
class VocabLanguageIdsTest {

    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun `a pack can be saved, found and moved in every language`() {
        val cards = VocabPacks.read(folder.root, "deck.txt", "hablar\tto speak\n".byteInputStream()) as VocabPacks.ReadResult.Read
        val ids = LanguageRegistry.all.map { it.id }
        assertTrue(ids.containsAll(listOf("en", "sr-Latn")))
        for (langId in ids + listOf("nan-Latn-035", "bn_rom", "zh-Hant-TW")) {
            // A folder each, as a save looks through every language's packs.
            val filesDir = folder.newFolder()
            assertEquals(langId, VocabPacks.languageDir(filesDir, langId).name)
            val saved = VocabPacks.save(filesDir, langId, cards)
            assertTrue(langId, saved is VocabPacks.ImportResult.Imported)
            val file = (saved as VocabPacks.ImportResult.Imported).file
            assertEquals(langId, VocabPacks.loadFile(file)!!.langId)
            val away = if (langId == "en") "de" else "en"
            assertEquals(langId, VocabPacks.LanguageChange.DONE, VocabPacks.setLanguage(filesDir, file, away, 1, "1"))
            val moved = VocabPacks.files(filesDir, away).single()
            assertEquals(langId, VocabPacks.LanguageChange.DONE, VocabPacks.setLanguage(filesDir, moved, langId, 1, "1"))
            assertEquals(listOf(langId), VocabPacks.languages(filesDir))
        }
    }
}
