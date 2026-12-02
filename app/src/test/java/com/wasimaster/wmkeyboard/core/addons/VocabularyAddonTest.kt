package com.wasimaster.wmkeyboard.core.addons

import com.wasimaster.wmkeyboard.core.vocab.VocabPack
import com.wasimaster.wmkeyboard.core.vocab.VocabPackFile
import com.wasimaster.wmkeyboard.core.vocab.VocabPackMeta
import com.wasimaster.wmkeyboard.core.vocab.VocabPacks
import com.wasimaster.wmkeyboard.core.vocab.VocabSense
import com.wasimaster.wmkeyboard.core.vocab.VocabWord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream

/**
 * A vocabulary pack someone exported from the app and published in an addon
 * repository (#1594): the manifest entry decodes as the vocabulary type, and
 * the payload goes through the same importer the installer hands it to, into
 * the language the entry names.
 */
class VocabularyAddonTest {

    @get:Rule
    val temp = TemporaryFolder()

    /** What Export in a pack's menu writes: the pack still says the language it was made in. */
    private fun exported(): String = VocabPackFile.encode(
        VocabPack(
            meta = VocabPackMeta(id = "user_1", name = "Spanish verbs", langId = "en"),
            words = listOf(
                VocabWord(word = "hablar", pos = listOf("verb"), senses = listOf(VocabSense(pos = "verb", definition = "to speak"))),
                VocabWord(word = "comer", pos = listOf("verb"), senses = listOf(VocabSense(pos = "verb", definition = "to eat"))),
            ),
        ),
        appVersion = 0,
        appVersionName = "",
    )

    private fun gzipped(text: String): ByteArray {
        val out = ByteArrayOutputStream()
        GZIPOutputStream(out).use { it.write(text.toByteArray(Charsets.UTF_8)) }
        return out.toByteArray()
    }

    @Test
    fun `a vocabulary entry decodes as a per-language type with a preview`() {
        val text = """
            {"format":"wmkeyboard-repo","version":1,
             "repo":{"id":"x","name":"X"},
             "addons":[
               {"id":"es-verbs","type":"vocabulary","name":"Spanish verbs","version":"1.0.0",
                "author":"Someone","path":"vocabulary/es-verbs.wmvocab.json",
                "langId":"es","license":"CC-BY-4.0","minAppVersion":14}
             ]}
        """.trimIndent()
        val entry = AddonRepoCodec.decode(text)!!.addons.single()
        assertEquals(AddonType.Vocabulary, entry.type)
        assertEquals("es", entry.langId)
        assertEquals(14, entry.minAppVersion)
        assertTrue(entry.type.perLanguage)
        assertTrue(entry.type.previewable)
    }

    @Test
    fun `the download cap is the importer's own`() {
        // A bigger download would only be refused by VocabPacks after it came.
        assertEquals(VocabPackFile.MAX_BYTES, AddonType.Vocabulary.maxBytes)
    }

    @Test
    fun `an exported pack installs in the entry's language`() {
        val imported = VocabPacks.import(temp.root, "es", "Spanish verbs", exported().byteInputStream())
            as VocabPacks.ImportResult.Imported
        assertEquals(2, imported.wordCount)
        assertEquals(VocabPacks.languageDir(temp.root, "es"), imported.file.parentFile)
        val pack = VocabPacks.loadFile(imported.file)
        assertNotNull(pack)
        pack!!
        assertEquals("es", pack.langId)
        assertEquals(listOf("hablar", "comer"), pack.words.map { it.word })
    }

    @Test
    fun `a gzipped pack installs the same as a plain one`() {
        val result = VocabPacks.import(temp.root, "es", "Spanish verbs", gzipped(exported()).inputStream())
        val file = (result as VocabPacks.ImportResult.Imported).file
        assertEquals(listOf("hablar", "comer"), VocabPacks.loadFile(file)!!.words.map { it.word })
    }

    @Test
    fun `uninstalling removes the pack`() {
        val file = (VocabPacks.import(temp.root, "es", "Spanish verbs", exported().byteInputStream()) as VocabPacks.ImportResult.Imported).file
        assertTrue(VocabPacks.remove(file))
        assertTrue(VocabPacks.files(temp.root, "es").isEmpty())
    }
}
