package com.wasimaster.wmkeyboard.ime.wmnotes

import com.wasimaster.wmkeyboard.core.notes.Note
import com.wasimaster.wmkeyboard.core.notes.NoteStore
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class NotesBridgeCoreTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun store(): Pair<NoteStore, java.io.File> {
        val file = java.io.File(tmp.root, "notes/notes.json")
        return NoteStore(file).apply { trashRetentionMillis = 0 } to file
    }

    private fun failed(arg: String) = (NotesBridgeCore.parse(arg) as NotesBridgeCore.Parsed.Failed).code
    private fun change(arg: String) = (NotesBridgeCore.parse(arg) as NotesBridgeCore.Parsed.Ok).change

    @Test fun noFileIsRevisionZeroAndAnEmptySnapshot() {
        assertEquals(0L, NotesBridgeCore.revision(null))
        val s = NotesBridgeCore.snapshot(null, since = null) as NotesBridgeCore.Snapshot.Values
        assertEquals("""{"revision":0,"notes":[],"tags":[]}""", s.json)
    }

    @Test fun theSnapshotIsTheFilesListsAsTheyAre() {
        val bytes = """{"version":1,"notes":[{"id":5,"body":"a","createdAt":1,"updatedAt":2,"futureField":true}],"tags":[{"name":"x","colour":3}]}""".toByteArray()
        val s = NotesBridgeCore.snapshot(bytes, since = null) as NotesBridgeCore.Snapshot.Values
        val v = Json.parseToJsonElement(s.json).jsonObject
        // A field a newer build wrote goes along untouched.
        assertTrue(v["notes"].toString().contains("\"futureField\":true"))
        assertEquals("""[{"name":"x","colour":3}]""", v["tags"].toString())
        assertTrue(s.revision > 0)
        val again = NotesBridgeCore.snapshot(bytes, since = s.revision) as NotesBridgeCore.Snapshot.Values
        assertEquals("""{"revision":${s.revision},"unchanged":true}""", again.json)
    }

    @Test fun badChangesAreInvalid() {
        assertEquals(NotesWire.INVALID, failed("not json"))
        assertEquals(NotesWire.INVALID, failed("""{"upserts":[]}"""))
        assertEquals(NotesWire.INVALID, failed("""{"base":"1"}"""))
        assertEquals(NotesWire.INVALID, failed("""{"base":1,"upserts":[{"id":0,"body":"a","createdAt":1}]}"""))
        assertEquals(NotesWire.INVALID, failed("""{"base":1,"removes":["12"]}"""))
    }

    @Test fun aNotePastTheLimitsIsTooLarge() {
        val long = "a".repeat(NoteStore.MAX_BODY_CHARS + 1)
        assertEquals(NotesWire.TOO_LARGE, failed("""{"base":1,"upserts":[{"id":2,"body":"$long","createdAt":1}]}"""))
        assertEquals(NotesWire.TOO_LARGE, failed("""{"base":1,"upserts":[{"id":2,"body":"a","title":"a\nb","createdAt":1}]}"""))
        val tags = (1..17).joinToString(",") { "\"t$it\"" }
        assertEquals(NotesWire.TOO_LARGE, failed("""{"base":1,"upserts":[{"id":2,"body":"a","tags":[$tags],"createdAt":1}]}"""))
    }

    @Test fun anApplyUpsertsByIdAndCreationRemovesOnlyItsKeysAndKeepsTags() {
        val (s, file) = store()
        val kept = s.put(Note(id = 10, body = "kept", createdAt = 100, updatedAt = 100))
        s.put(Note(id = 11, body = "old", createdAt = 110, updatedAt = 110))
        s.put(Note(id = 12, body = "gone", createdAt = 120, updatedAt = 120))
        s.addTag("Work", colour = 6)
        s.save()
        val before = NotesBridgeCore.revision(file.readBytes())
        val c = change(
            """{"base":$before,"upserts":[{"id":11,"body":"new","createdAt":110,"updatedAt":999,"pinned":true},""" +
                """{"id":13,"body":"added","tags":["home"],"createdAt":130,"updatedAt":130}],""" +
                """"removes":["12@120","10@1"],"tags":[{"name":"home","colour":2}]}""",
        )
        NotesBridgeCore.applyTo(s, c)
        s.save()
        val after = NoteStore(file).apply { trashRetentionMillis = 0; reload() }
        assertEquals(kept, after.item(10))
        assertEquals(Note(id = 11, body = "new", pinned = true, createdAt = 110, updatedAt = 999), after.item(11))
        assertNull(after.item(12))
        assertEquals(listOf("home"), after.item(13)?.tags)
        assertEquals(listOf("home" to 2, "Work" to 6), after.tags().map { it.name to it.colour })
        assertNotEquals(before, NotesBridgeCore.revision(file.readBytes()))
    }

    @Test fun theStatusNamesTheLimits() {
        val v = Json.parseToJsonElement(NotesBridgeCore.status(null, NotesWire.SHARE_FOLLOW)).jsonObject
        assertEquals("follow", v["share"]!!.jsonPrimitive.content)
        assertEquals("""{"body":100000,"title":200,"tags_per_note":16,"tag":40,"tags":200}""", v["limits"].toString())
    }
}
