package com.wasimaster.wmkeyboard.ime.wmnotes

import com.wasimaster.wmkeyboard.core.notes.NoteKeys
import com.wasimaster.wmkeyboard.core.notes.NoteSeal
import com.wasimaster.wmkeyboard.core.notes.NoteStore
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** WM Notes gets a locked note's text as it always did, though the file seals it (#560). */
class NotesBridgeSealTest {
    @get:Rule val tmp = TemporaryFolder()

    private class OneKey(private val held: SecretKey) : NoteKeys {
        override fun key(create: Boolean): SecretKey = held
    }

    private val seal = NoteSeal(OneKey(KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()))

    @Test fun theSnapshotOpensSealedBodiesAndTheRevisionStaysTheFiles() {
        val file = java.io.File(tmp.root, "notes/notes.json")
        val store = NoteStore(file, lazyOf(seal))
        val note = store.add("private words", locked = true)
        store.save()
        val bytes = file.readBytes()
        assertFalse(bytes.decodeToString().contains("private words"))

        val s = NotesBridgeCore.snapshot(bytes, since = null, seal = seal) as NotesBridgeCore.Snapshot.Values
        val sent = Json.parseToJsonElement(s.json).jsonObject["notes"]!!.jsonArray.single().jsonObject
        assertEquals(note.id, sent["id"]!!.jsonPrimitive.content.toLong())
        assertEquals("private words", sent["body"]!!.jsonPrimitive.content)
        assertNull(sent[NoteSeal.FIELD])
        assertEquals(NotesBridgeCore.revision(bytes), s.revision)

        // Without a seal the file's lists go as they are.
        val raw = NotesBridgeCore.snapshot(bytes, since = null) as NotesBridgeCore.Snapshot.Values
        val kept = Json.parseToJsonElement(raw.json).jsonObject["notes"]!!.jsonArray.single().jsonObject
        assertEquals("", kept["body"]!!.jsonPrimitive.content)
    }
}
