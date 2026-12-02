package com.wasimaster.wmkeyboard.ime.wmnotes

import com.wasimaster.wmkeyboard.core.notes.Note
import com.wasimaster.wmkeyboard.core.notes.NoteSeal
import com.wasimaster.wmkeyboard.core.notes.NoteStore
import com.wasimaster.wmkeyboard.core.notes.NoteTag
import com.wasimaster.wmkeyboard.core.notes.NoteTagPalette
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.security.MessageDigest

/**
 * The notes side of WM Notes' live bridge, as plain functions over `notes.json`'s bytes and a
 * [NoteStore], so it runs on the JVM under test; [NotesBridgeProvider] does the Android part.
 *
 * The revision is the file's content: the first 63 bits of its SHA-256, 0 with no file. Every
 * save that changes a note moves it, whichever process made the save, without a counter that
 * would have to live in the file or beside it, and a stale `base` is caught however two saves
 * fall inside one modification-time tick.
 */
internal object NotesBridgeCore {
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    /**
     * The most UTF-16 units one snapshot sends. A binder reply holds about 1 MB, two bytes a
     * unit, shared with whatever else is in flight; past this the reply would never arrive, so
     * the snapshot answers `too_large` instead.
     */
    const val MAX_SNAPSHOT_CHARS = 400_000

    /** The key of an `apply`'s tag list (BRIDGES.md names it; the wire has `tags` only as a method). */
    private const val TAGS = "tags"

    fun revision(bytes: ByteArray?): Long {
        if (bytes == null || bytes.isEmpty()) return 0L
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        var out = 0L
        for (i in 0 until 8) out = (out shl 8) or (digest[i].toLong() and 0xFF)
        return out and Long.MAX_VALUE
    }

    /** The file as an object, or an empty one for no file; null when it does not parse. */
    private fun file(bytes: ByteArray?): JsonObject? {
        if (bytes == null || bytes.isEmpty()) return JsonObject(emptyMap())
        return runCatching { json.parseToJsonElement(bytes.decodeToString()).jsonObject }.getOrNull()
    }

    fun count(bytes: ByteArray?): Int = (file(bytes)?.get("notes") as? JsonArray)?.size ?: 0

    fun status(bytes: ByteArray?, share: String): String = buildJsonObject {
        put("revision", revision(bytes))
        put("count", count(bytes))
        put("share", share)
        put(
            "limits",
            buildJsonObject {
                put("body", NoteStore.MAX_BODY_CHARS)
                put("title", NoteStore.MAX_TITLE_LENGTH)
                put("tags_per_note", NoteStore.MAX_TAGS_PER_NOTE)
                put("tag", NoteStore.MAX_TAG_LENGTH)
                put("tags", NoteStore.MAX_TAGS)
            },
        )
    }.toString()

    sealed interface Snapshot {
        data class Values(val revision: Long, val json: String) : Snapshot
        data class Failed(val code: String) : Snapshot
    }

    /**
     * `{revision, notes, tags}`, the two lists exactly as the file holds them (a newer build's
     * fields included), or `{revision, unchanged: true}` when [since] is the revision now.
     *
     * A locked note's body goes opened by [seal], as WM Notes always had it: the file seals it
     * (#560), and an app that does not know the sealed field would otherwise read the note as
     * empty and could send it back that way.
     */
    fun snapshot(bytes: ByteArray?, since: Long?, seal: NoteSeal? = null): Snapshot {
        val revision = revision(bytes)
        if (since != null && since == revision) {
            return Snapshot.Values(revision, buildJsonObject { put("revision", revision); put("unchanged", true) }.toString())
        }
        val obj = file(bytes) ?: return Snapshot.Failed(NotesWire.FAILED)
        val values = buildJsonObject {
            put("revision", revision)
            put("notes", (obj["notes"] as? JsonArray)?.let { opened(it, seal) } ?: JsonArray(emptyList()))
            put("tags", obj["tags"] as? JsonArray ?: JsonArray(emptyList()))
        }.toString()
        if (values.length > MAX_SNAPSHOT_CHARS) return Snapshot.Failed(NotesWire.TOO_LARGE)
        return Snapshot.Values(revision, values)
    }

    /** [notes] with each sealed body [seal] can open in `body`, the sealed field gone; the rest as they are. */
    private fun opened(notes: JsonArray, seal: NoteSeal?): JsonArray {
        if (seal == null) return notes
        return JsonArray(
            notes.map { e ->
                val note = e as? JsonObject ?: return@map e
                val sealed = (note[NoteSeal.FIELD] as? JsonPrimitive)?.takeIf { it.isString }?.content ?: return@map e
                val text = seal.open(sealed) ?: return@map e
                JsonObject(note - NoteSeal.FIELD + ("body" to JsonPrimitive(text)))
            },
        )
    }

    /** What an `apply` asks for, read and checked against the limits. */
    data class Change(
        val base: Long,
        val upserts: List<Note>,
        val removes: List<Pair<Long, Long>>,
        /** The whole tag list, or null when the change leaves tags alone. */
        val tags: List<NoteTag>?,
    )

    sealed interface Parsed {
        data class Ok(val change: Change) : Parsed
        data class Failed(val code: String) : Parsed
    }

    fun parse(arg: String?): Parsed {
        val obj = arg?.let { runCatching { json.parseToJsonElement(it).jsonObject }.getOrNull() } ?: return invalid()
        val base = (obj[NotesWire.BASE] as? JsonPrimitive)?.takeIf { !it.isString }?.longOrNull ?: return invalid()
        val upserts = when (val u = obj[NotesWire.UPSERTS]) {
            null -> emptyList()
            is JsonArray -> u.map { e ->
                val note = runCatching { json.decodeFromJsonElement(Note.serializer(), e) }.getOrNull() ?: return invalid()
                if (note.id <= 0 || note.createdAt <= 0) return invalid()
                note
            }
            else -> return invalid()
        }
        val removes = when (val r = obj[NotesWire.REMOVES]) {
            null -> emptyList()
            is JsonArray -> r.map { e -> key((e as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull) ?: return invalid() }
            else -> return invalid()
        }
        val tags = when (val t = obj[TAGS]) {
            null, is kotlinx.serialization.json.JsonNull -> null
            is JsonArray -> t.map { e ->
                val tag = runCatching { json.decodeFromJsonElement(NoteTag.serializer(), e) }.getOrNull() ?: return invalid()
                if (tag.name.isBlank()) return invalid()
                tag
            }
            else -> return invalid()
        }
        val change = Change(base, upserts, removes, tags)
        if (tooLarge(change)) return Parsed.Failed(NotesWire.TOO_LARGE)
        return Parsed.Ok(change)
    }

    private fun invalid() = Parsed.Failed(NotesWire.INVALID)

    /** `id@createdAt`, the key a sync names a note by. */
    private fun key(text: String?): Pair<Long, Long>? {
        if (text == null) return null
        val at = text.indexOf('@').takeIf { it > 0 } ?: return null
        val id = text.substring(0, at).toLongOrNull()?.takeIf { it > 0 } ?: return null
        val created = text.substring(at + 1).toLongOrNull()?.takeIf { it > 0 } ?: return null
        return id to created
    }

    /** Past what the store keeps: it would cut the text, so nothing is saved instead. */
    private fun tooLarge(change: Change): Boolean {
        for (note in change.upserts) {
            if (note.body.length > NoteStore.MAX_BODY_CHARS) return true
            if (note.title.length > NoteStore.MAX_TITLE_LENGTH || note.title.any { it == '\n' || it == '\r' }) return true
            if (note.tags.size > NoteStore.MAX_TAGS_PER_NOTE) return true
            if (note.tags.any { it.length > NoteStore.MAX_TAG_LENGTH }) return true
        }
        val tags = change.tags ?: return false
        return tags.size > NoteStore.MAX_TAGS || tags.any { it.name.length > NoteStore.MAX_TAG_LENGTH }
    }

    /**
     * [change] made in [store]: the tag list first, so the notes take its casing and colours,
     * then the notes, then the removals. Tags missing from the list are kept; only the keys in
     * `removes` are deleted. The caller saves.
     */
    fun applyTo(store: NoteStore, change: Change) {
        change.tags?.forEach { tag ->
            val known = store.tag(tag.name)
            if (known == null) {
                store.addTag(tag.name, tag.colour, tag.createdAt.takeIf { it > 0 } ?: System.currentTimeMillis())
            } else if (known.colour != NoteTagPalette.clamp(tag.colour)) {
                store.setTagColour(known.name, tag.colour)
            }
        }
        for (note in change.upserts) store.put(note)
        for ((id, created) in change.removes) store.deleteForever(id, created)
    }
}
