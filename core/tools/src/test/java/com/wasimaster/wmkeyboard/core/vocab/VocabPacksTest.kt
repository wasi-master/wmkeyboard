package com.wasimaster.wmkeyboard.core.vocab

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class VocabPacksTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val filesDir: File get() = folder.root

    private fun read(name: String, text: String): VocabPacks.ReadResult =
        VocabPacks.read(filesDir, name, text.byteInputStream())

    private fun cards(name: String, text: String = "hablar\tto speak\ncomer\tto eat\n") =
        read(name, text) as VocabPacks.ReadResult.Read

    private fun save(langId: String, read: VocabPacks.ReadResult.Read): File =
        (VocabPacks.save(filesDir, langId, read) as VocabPacks.ImportResult.Imported).file

    private fun packText(langId: String, id: String = "x"): String = VocabPackFile.encode(
        VocabPack(VocabPackMeta(id = id, name = "Verbs", langId = langId), listOf(VocabWord("hablar"))),
        appVersion = 1,
        appVersionName = "1",
    )

    private fun setLanguage(file: File, langId: String) = VocabPacks.setLanguage(filesDir, file, langId, 1, "1")

    @Test
    fun `cards are saved under the chosen language, inside and out`() {
        val file = save("es", cards("Spanish 1.txt"))
        assertEquals("es", file.parentFile?.name)
        val pack = VocabPacks.loadFile(file)!!
        assertEquals("es", pack.langId)
        assertEquals("Spanish 1", pack.id)
        // What Export writes from it says so too.
        assertEquals("es", VocabPackFile.decode(VocabPackFile.encode(pack, 1, "1"))!!.langId)
    }

    @Test
    fun `a pack file says its language, and an answer changes what it says`() {
        val read = read("verbs.wmvocab.json", packText("es")) as VocabPacks.ReadResult.Read
        assertTrue(read.packFile)
        assertEquals(setOf("es"), read.stated)
        assertNull(read.catalogEntry)
        assertEquals("de", VocabPacks.loadFile(save("de", read))!!.langId)
    }

    @Test
    fun `an add-on's pack is in the language its repository says`() {
        val result = VocabPacks.import(filesDir, "es", "Verbs", packText("en").byteInputStream())
        assertEquals("es", VocabPacks.loadFile((result as VocabPacks.ImportResult.Imported).file)!!.langId)
    }

    @Test
    fun `a download of a catalogue pack is known by its name`() {
        val entry = VocabCatalog.entries.first()
        val read = read("${entry.id}.wmvocab.json.gz", packText("en", entry.id)) as VocabPacks.ReadResult.Read
        assertEquals(entry, read.catalogEntry)
        assertNull(cards("${entry.id}.txt").catalogEntry)
    }

    @Test
    fun `a language that is a path is refused`() {
        val read = cards("a.txt")
        for (langId in listOf("../../shared_prefs", "es/../..", "", ".", "es ")) {
            assertEquals(VocabPacks.ImportResult.NotAPack, VocabPacks.save(filesDir, langId, read))
        }
        assertEquals(VocabPacks.LanguageChange.FAILED, setLanguage(save("en", read), "../x"))
    }

    @Test
    fun `files with no words or no cards are refused`() {
        assertEquals(VocabPacks.ReadResult.Failed(VocabPacks.ImportResult.NotAPack), read("a.txt", "just one line"))
        val empty = VocabPackFile.encode(VocabPack(VocabPackMeta(), emptyList()), 1, "1")
        assertEquals(VocabPacks.ReadResult.Failed(VocabPacks.ImportResult.Empty), read("a.wmvocab.json", empty))
    }

    @Test
    fun `an id is used once over all languages`() {
        val english = save("en", cards("Verbs.txt"))
        val spanish = save("es", cards("Verbs.txt"))
        assertNotEquals(VocabPacks.packIdOf(english), VocabPacks.packIdOf(spanish))
    }

    @Test
    fun `a changed language keeps the id, the name, off and the sidecars`() {
        val file = VocabPacks.setEnabled(save("en", cards("Spanish 1.txt")), false)
        val id = VocabPacks.packIdOf(file)
        val before = VocabPacks.loadFile(file)!!
        VocabPacks.translationFile(filesDir, "en", id, "bn").writeText("{\"hablar\":{\"w\":[\"বলা\"]}}")

        assertEquals(VocabPacks.LanguageChange.DONE, setLanguage(file, "es"))

        assertFalse(file.exists())
        val moved = VocabPacks.files(filesDir, "es").single()
        assertEquals(id, VocabPacks.packIdOf(moved))
        assertFalse(VocabPacks.isEnabled(moved))
        val after = VocabPacks.loadFile(moved)!!
        assertEquals(before.meta.copy(langId = "es"), after.meta)
        assertEquals(before.words.map { it.word }, after.words.map { it.word })
        assertEquals(listOf("bn"), VocabPacks.translationCodes(filesDir, "es", id))
        // Folded in on reading, and not written into the pack itself.
        assertTrue(VocabPackFile.decode(moved.readText())!!.words.all { it.translations.isEmpty() })
        assertTrue(filesDir.walk().none { it.name.endsWith(".part") })
    }

    @Test
    fun `progress is by word, so a changed language keeps it`() {
        val record = File(filesDir, VocabProgress.FILE_PATH)
        val file = save("en", cards("Spanish 1.txt"))
        val progress = VocabProgress(record)
        progress.markLearnt("hablar", true, 1)
        progress.save()
        assertEquals(VocabPacks.LanguageChange.DONE, setLanguage(file, "es"))
        assertTrue(VocabProgress(record).isLearnt("hablar"))
    }

    @Test
    fun `a pack in the wrong folder is put right where it is`() {
        // What an import used to make of a Spanish pack: "es" inside, in the English folder.
        val file = VocabPacks.packFile(filesDir, "en", "verbs").apply { parentFile?.mkdirs() }
        file.writeText(packText("es", "verbs"))
        assertEquals(VocabPacks.LanguageChange.DONE, setLanguage(file, "en"))
        assertEquals("en", VocabPacks.loadFile(file)!!.langId)
        assertEquals(VocabPacks.LanguageChange.DONE, setLanguage(file, "es"))
        assertEquals("es", VocabPacks.loadFile(VocabPacks.packFile(filesDir, "es", "verbs"))!!.langId)
    }

    @Test
    fun `a taken id leaves both packs as they were`() {
        val file = save("en", cards("Verbs.txt"))
        val other = VocabPacks.packFile(filesDir, "es", "Verbs").apply { parentFile?.mkdirs() }
        other.writeText(packText("es", "Verbs"))
        val was = file.readText() to other.readText()
        assertEquals(VocabPacks.LanguageChange.TAKEN, setLanguage(file, "es"))
        assertEquals(was, file.readText() to other.readText())
    }

    @Test
    fun `a catalogue pack keeps its language`() {
        val entry = VocabCatalog.entries.first()
        val file = VocabPacks.packFile(filesDir, entry.langId, entry.id).apply { parentFile?.mkdirs() }
        file.writeText(packText(entry.langId, entry.id))
        assertEquals(VocabPacks.LanguageChange.FAILED, setLanguage(file, "es"))
        assertTrue(file.exists())
    }

    @Test
    fun `a word in another language joins the one My words`() {
        assertTrue(VocabPacks.addToMyWords(filesDir, "en", VocabWord("abhor"), "My words", 1, "1"))
        assertTrue(VocabPacks.addToMyWords(filesDir, "es", VocabWord("hablar"), "My words", 1, "1"))
        assertFalse(VocabPacks.addToMyWords(filesDir, "es", VocabWord("abhor"), "My words", 1, "1"))
        assertEquals(listOf("en"), VocabPacks.languages(filesDir))
        assertTrue(VocabPacks.isInMyWords(filesDir, "es", "hablar"))
    }
}
