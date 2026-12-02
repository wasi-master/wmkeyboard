package com.wasimaster.wmkeyboard.core.notes

import java.io.File
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Locked notes sealed in the file (#560), with a plain JCE key standing in for
 * the Keystore's: the AES-GCM and the store's handling run as they do on a phone.
 */
class NoteSealTest {

    @get:Rule
    val tmp = TemporaryFolder()

    /** A key store holding at most one key, made on the first ask that may make one. */
    private class TestKeys(var present: SecretKey? = null) : NoteKeys {
        var made = 0

        override fun key(create: Boolean): SecretKey? {
            present?.let { return it }
            if (!create) return null
            made++
            return newKey().also { present = it }
        }
    }

    private class BrokenKeys : NoteKeys {
        override fun key(create: Boolean): SecretKey? = error("keystore down")
    }

    private val seal = NoteSeal(TestKeys())

    private fun file(): File = File(tmp.root, "notes/notes.json")

    private fun store(file: File, with: NoteSeal? = seal) = NoteStore(file, lazyOf(with))

    /** The note with [id] as the file holds it. */
    private fun stored(file: File, id: Long): JsonObject =
        Json.parseToJsonElement(file.readText()).jsonObject["notes"]!!.jsonArray
            .map { it.jsonObject }.first { it["id"]!!.jsonPrimitive.content.toLong() == id }

    private fun JsonObject.text(key: String): String? = this[key]?.jsonPrimitive?.content

    @Test
    fun `a sealed body opens again and does not show its text`() {
        val sealed = seal.seal("Bank PIN 1234")!!
        assertTrue(NoteSeal.isSealed(sealed))
        assertFalse(sealed.contains("1234"))
        assertEquals("Bank PIN 1234", seal.open(sealed))
        // A fresh IV each time: the same text never seals the same way twice.
        assertNotEquals(sealed, seal.seal("Bank PIN 1234"))
        val long = "ক".repeat(NoteStore.MAX_BODY_CHARS)
        assertEquals(long, seal.open(seal.seal(long)!!))
        assertEquals("", seal.open(seal.seal("")!!))
    }

    @Test
    fun `another phone's key, no key, or text that is not sealed opens nothing`() {
        val sealed = seal.seal("secret")!!
        assertNull(NoteSeal(TestKeys(newKey())).open(sealed))
        assertNull(NoteSeal(TestKeys()).open(sealed))
        assertNull(seal.open("secret"))
        assertNull(seal.open(NoteSeal.PREFIX + "not base64!"))
        assertNull(seal.open(NoteSeal.PREFIX + "QUJD"))
        // One changed character fails the tag rather than opening to other text.
        val at = NoteSeal.PREFIX.length + 20
        val flipped = sealed.substring(0, at) + (if (sealed[at] == 'A') 'B' else 'A') + sealed.substring(at + 1)
        assertNull(seal.open(flipped))
    }

    @Test
    fun `a key store that fails seals and opens nothing`() {
        val broken = NoteSeal(BrokenKeys())
        assertNull(broken.seal("secret"))
        assertNull(broken.open(seal.seal("secret")!!))
    }

    @Test
    fun `the key is made once, under the lock file`() {
        val keys = TestKeys()
        val lock = NoteSeal.lockFor(file())
        val s = NoteSeal(keys)
        s.seal("one", lock)
        s.seal("two", lock)
        assertEquals(1, keys.made)
        assertTrue(lock.exists())
    }

    @Test
    fun `a locked note is sealed in the file and open in memory`() {
        val file = file()
        val store = store(file)
        val plain = store.add("shopping list")
        val locked = store.add("my diary", title = "Diary", locked = true)
        store.save()

        assertEquals("shopping list", stored(file, plain.id).text("body"))
        assertNull(stored(file, plain.id)["sealedBody"])
        val row = stored(file, locked.id)
        assertEquals("", row.text("body") ?: "")
        assertEquals("Diary", row.text("title"))
        assertFalse(file.readText().contains("my diary"))
        assertEquals("my diary", seal.open(row.text("sealedBody")!!))
        // Still open in this store's memory.
        assertEquals("my diary", store.item(locked.id)!!.body)

        val again = store(file).item(locked.id)!!
        assertEquals("my diary", again.body)
        assertEquals("", again.sealedBody)
        assertFalse(again.unreadable)
    }

    @Test
    fun `a locked note an older version stored plain is sealed as the file loads`() {
        val file = file()
        val old = store(file, with = null)
        val locked = old.add("old secret", locked = true)
        old.save()
        assertTrue(file.readText().contains("old secret"))

        val store = store(file)
        assertFalse(file.readText().contains("old secret"))
        assertEquals("old secret", store.item(locked.id)!!.body)
        assertEquals("old secret", store(file).item(locked.id)!!.body)
    }

    @Test
    fun `a phone that can't seal leaves the file as it was`() {
        val file = file()
        val old = store(file, with = null)
        old.add("old secret", locked = true)
        old.save()
        file.setLastModified(file.lastModified() - 10_000)
        val stamp = file.lastModified()
        store(file, with = NoteSeal(BrokenKeys()))
        assertEquals(stamp, file.lastModified())
        assertTrue(file.readText().contains("old secret"))
    }

    @Test
    fun `a note whose key is gone reads empty, keeps its sealed text and stays locked`() {
        val file = file()
        val first = store(file)
        val note = first.add("lost on reset", locked = true)
        first.add("plain")
        first.save()
        val sealedText = stored(file, note.id).text("sealedBody")

        val otherPhone = store(file, with = NoteSeal(TestKeys(newKey())))
        val shown = otherPhone.item(note.id)!!
        assertTrue(shown.unreadable)
        assertEquals("", shown.body)
        assertTrue(otherPhone.search("lost").isEmpty())
        // Unlocking it would keep nothing: it stays locked.
        assertTrue(otherPhone.setLocked(note.id, false)!!.locked)
        // A flag flip or an edit of the title keeps the sealed text.
        otherPhone.setPinned(note.id, true)
        otherPhone.update(otherPhone.item(note.id)!!.copy(title = "Old diary"))
        otherPhone.save()
        assertEquals(sealedText, stored(file, note.id).text("sealedBody"))

        // Back with the right key, the note opens again.
        assertEquals("lost on reset", store(file).item(note.id)!!.body)

        // Writing over it replaces what can't be read.
        otherPhone.update(otherPhone.item(note.id)!!.copy(body = "new text"))
        assertFalse(otherPhone.item(note.id)!!.unreadable)
        assertTrue(otherPhone.deleteForever(note.id))
    }

    @Test
    fun `another app sending an unreadable note back empty does not lose its sealed text`() {
        val file = file()
        val first = store(file)
        val note = first.add("kept", locked = true)
        first.save()
        val otherPhone = store(file, with = NoteSeal(TestKeys(newKey())))
        val back = otherPhone.item(note.id)!!.copy(sealedBody = "", pinned = true)
        assertTrue(otherPhone.put(back).unreadable)
    }

    @Test
    fun `taking the lock off stores the note plain again`() {
        val file = file()
        val store = store(file)
        val note = store.add("was private", locked = true)
        store.save()
        assertFalse(file.readText().contains("was private"))
        store.setLocked(note.id, false)
        store.save()
        assertEquals("was private", stored(file, note.id).text("body"))
        assertNull(stored(file, note.id)["sealedBody"])
    }

    @Test
    fun `an unchanged locked note keeps its sealed text from save to save`() {
        val file = file()
        val keys = TestKeys()
        val store = NoteStore(file, lazyOf(NoteSeal(keys)))
        val note = store.add("same", locked = true)
        val other = store.add("other")
        store.save()
        val first = stored(file, note.id).text("sealedBody")
        store.setPinned(other.id, true)
        store.save()
        assertEquals(first, stored(file, note.id).text("sealedBody"))
        // A store that loaded the file writes the text it read back.
        val reader = NoteStore(file, lazyOf(NoteSeal(keys)))
        reader.setPinned(other.id, false)
        reader.save()
        assertEquals(first, stored(file, note.id).text("sealedBody"))
        // An edit seals anew.
        store.update(store.item(note.id)!!.copy(body = "changed"))
        store.save()
        assertNotEquals(first, stored(file, note.id).text("sealedBody"))
        assertNotNull(stored(file, note.id).text("sealedBody"))
    }

    private companion object {
        fun newKey(): SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    }
}
