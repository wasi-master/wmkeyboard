package com.wasimaster.wmkeyboard.core.settings

import com.wasimaster.wmkeyboard.core.notes.NoteKeys
import com.wasimaster.wmkeyboard.core.notes.NoteSeal
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** Locked notes through an encrypted backup (#560): opened on the way out, sealed again on the way in. */
class NotesBackupSealTest {

    private class OneKey(private val held: SecretKey = newKey()) : NoteKeys {
        override fun key(create: Boolean): SecretKey = held
    }

    private val oldPhone = NoteSeal(OneKey())
    private val newPhone = NoteSeal(OneKey())

    private fun file(vararg notes: String): JsonObject =
        Json.parseToJsonElement("""{"version":1,"notes":[${notes.joinToString(",")}],"tags":[]}""").jsonObject

    private val plain = """{"id":1,"body":"a","createdAt":1,"updatedAt":1}"""
    private fun sealedLocked(seal: NoteSeal) =
        """{"id":2,"body":"","locked":true,"createdAt":2,"updatedAt":2,"sealedBody":"${seal.seal("secret")}"}"""

    private fun JsonObject.note(id: Long): JsonObject =
        this["notes"]!!.jsonArray.map { it.jsonObject }.first { it["id"]!!.jsonPrimitive.content.toLong() == id }

    @Test
    fun `an export with secrets carries a locked note opened, and a restore seals it with the new phone's key`() {
        val local = file(plain, sealedLocked(oldPhone))
        val out = NotesBackup.portable(local, includeSecrets = true, seal = oldPhone).jsonObject
        assertEquals("secret", out.note(2)["body"]!!.jsonPrimitive.content)
        assertNull(out.note(2)[NoteSeal.FIELD])
        assertEquals(local.note(1), out.note(1))

        val restored = NotesBackup.sealLocked(out, newPhone, lock = null)
        assertEquals("", restored.note(2)["body"]!!.jsonPrimitive.content)
        assertEquals("secret", newPhone.open(restored.note(2)[NoteSeal.FIELD]!!.jsonPrimitive.content))
        assertNull(oldPhone.open(restored.note(2)[NoteSeal.FIELD]!!.jsonPrimitive.content))
        // A note that is not locked is written as it came.
        assertEquals(out.note(1), restored.note(1))
    }

    @Test
    fun `without secrets a locked note stays out, sealed or not`() {
        val out = NotesBackup.portable(file(plain, sealedLocked(oldPhone)), includeSecrets = false, seal = oldPhone).jsonObject
        assertEquals(listOf(1L), out["notes"]!!.jsonArray.map { it.jsonObject["id"]!!.jsonPrimitive.content.toLong() })
    }

    @Test
    fun `a locked note this phone can't open travels as it is`() {
        val local = file(plain, sealedLocked(newPhone))
        val out = NotesBackup.portable(local, includeSecrets = true, seal = oldPhone).jsonObject
        assertEquals(local.note(2), out.note(2))
        // And a restore leaves sealed text alone rather than sealing it twice.
        assertEquals(out.note(2), NotesBackup.sealLocked(out, oldPhone, lock = null).note(2))
    }

    @Test
    fun `with no seal both ways pass the file through`() {
        val local = file(plain, """{"id":2,"body":"secret","locked":true,"createdAt":2,"updatedAt":2}""")
        assertSame(local, NotesBackup.portable(local, includeSecrets = true, seal = null))
        assertSame(local, NotesBackup.sealLocked(local, seal = null, lock = null))
        assertTrue(NotesBackup.hasLocked(local))
    }

    private companion object {
        fun newKey(): SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    }
}
