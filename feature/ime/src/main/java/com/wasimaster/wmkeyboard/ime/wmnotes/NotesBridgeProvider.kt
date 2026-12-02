package com.wasimaster.wmkeyboard.ime.wmnotes

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import com.wasimaster.wmkeyboard.core.notes.NoteAttachments
import com.wasimaster.wmkeyboard.core.notes.NoteStore
import com.wasimaster.wmkeyboard.core.notes.NoteTagPalette
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.core.settings.ThemeMode
import com.wasimaster.wmkeyboard.ime.suite.SuiteTrust
import com.wasimaster.wmkeyboard.ime.wmcalendar.ImageText
import com.wasimaster.wmkeyboard.ime.wmcalendar.WmCalendarLink
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.File

/**
 * WM Notes' live way into the keyboard's notes (WM Notes' BRIDGES.md, Path 2), at
 * `content://com.wasimaster.wmkeyboard.notes`, through `call()` only.
 *
 * Only the real WM Notes is answered, by package name and signing certificate ([SuiteTrust]);
 * anyone else gets `code=untrusted`. Every method but `status` waits for the person's choice
 * under the Notes tool's settings ([WmNotesLink]); until then it answers `state=off`. A reply is
 * a Bundle with `state` and `v`, a failure adds `code`, and a body is JSON text in `values`. It
 * never throws: a failure is a state.
 *
 * Writes go through [NoteStore] as any save does, then the running keyboard is told the file
 * changed under it ([com.wasimaster.wmkeyboard.core.settings.SettingsRepository.bumpNotesVersion]),
 * so it re-reads the file rather than saving its own list over the change.
 */
class NotesBridgeProvider : ContentProvider() {
    override fun onCreate() = true

    /** Never throws: a file that will not read, a URI that will not open, is `code=failed`. */
    override fun call(method: String, arg: String?, extras: Bundle?): Bundle =
        runCatching { answer(method, arg, extras) }.getOrElse { error(NotesWire.FAILED) }

    private fun answer(method: String, arg: String?, extras: Bundle?): Bundle {
        val context = context ?: return error(NotesWire.FAILED)
        if (!SuiteTrust.callerIs(context, WmNotesLink.APP_PACKAGE)) return error(NotesWire.UNTRUSTED)
        if (method == NotesWire.STATUS) {
            return ok(NotesBridgeCore.status(readFile(context), WmNotesLink.share(context)))
        }
        if (method !in SERVED) return error(NotesWire.UNKNOWN_CALL)
        if (!WmNotesLink.admits(context, method)) return reply(NotesWire.OFF)
        return when (method) {
            NotesWire.SNAPSHOT -> snapshot(context, extras)
            NotesWire.APPLY -> applyChange(context, arg)
            NotesWire.ATTACHMENT -> attachment(context, extras)
            NotesWire.ATTACHMENT_PUT -> attachmentPut(context, extras)
            NotesWire.AI_CONFIG -> WmCalendarLink.aiConfig()?.let(::ok) ?: error(NotesWire.FAILED)
            NotesWire.READ_IMAGE -> readImage(context, extras)
            NotesWire.APPEARANCE -> WmCalendarLink.settings()?.let { ok(appearance(it)) } ?: error(NotesWire.FAILED)
            else -> error(NotesWire.UNKNOWN_CALL)
        }
    }

    private fun snapshot(context: Context, extras: Bundle?): Bundle {
        val since = extras?.takeIf { it.containsKey(NotesWire.SINCE) }?.getLong(NotesWire.SINCE)
        val bytes = synchronized(LOCK) { readFile(context) }
        return when (val s = NotesBridgeCore.snapshot(bytes, since, com.wasimaster.wmkeyboard.core.notes.NoteSeal.DEFAULT.value)) {
            is NotesBridgeCore.Snapshot.Failed -> error(s.code)
            is NotesBridgeCore.Snapshot.Values -> {
                WmNotesLink.snapshotTaken(context, s.revision)
                ok(s.json)
            }
        }
    }

    private fun applyChange(context: Context, arg: String?): Bundle {
        val change = when (val p = NotesBridgeCore.parse(arg)) {
            is NotesBridgeCore.Parsed.Failed -> return error(p.code)
            is NotesBridgeCore.Parsed.Ok -> p.change
        }
        val revision = synchronized(LOCK) {
            val now = NotesBridgeCore.revision(readFile(context))
            if (change.base != now || !WmNotesLink.onceBaseMatches(context, change.base)) return error(NotesWire.STALE)
            val store = NoteStore(notesFile(context))
            // The store purged the trash as it opened, by the default time; the person's own
            // (perhaps "never") decides what this save keeps.
            val days = WmCalendarLink.settings()?.notes?.trashDays
            store.trashRetentionMillis = if (days == null) 0L else days * DAY_MS
            store.reload()
            NotesBridgeCore.applyTo(store, change)
            store.save()
            NotesBridgeCore.revision(readFile(context))
        }
        WmNotesLink.applied(context)
        // The keyboard holds the notes in memory; without this it saves its list over the change.
        runCatching { runBlocking { withTimeoutOrNull(SETTINGS_WAIT_MS) { WmNotesLink.repository(context).bumpNotesVersion() } } }
        return ok(buildJsonObject { put("revision", revision) }.toString())
    }

    /** The picture [name] written into the URI WM Notes granted for writing. */
    private fun attachment(context: Context, extras: Bundle?): Bundle {
        val e = extras ?: return error(NotesWire.INVALID)
        val name = e.getString(NotesWire.NAME)?.takeIf(NoteAttachments::isName) ?: return error(NotesWire.INVALID)
        val target = e.getString(NotesWire.URI)?.let(Uri::parse)?.takeIf { fromWmNotes(context, it) } ?: return error(NotesWire.INVALID)
        val file = NoteAttachments.file(context.filesDir, name)?.takeIf { it.isFile } ?: return error(NotesWire.NOT_FOUND)
        if (file.length() > NotesWire.MAX_PICTURE) return error(NotesWire.TOO_LARGE)
        val out = context.contentResolver.openOutputStream(target, "wt") ?: return error(NotesWire.FAILED)
        out.use { o -> file.inputStream().use { it.copyTo(o) } }
        return reply(NotesWire.OK)
    }

    /** The picture WM Notes lends at `uri`, kept among the notes' pictures as [NotesWire.NAME]. */
    private fun attachmentPut(context: Context, extras: Bundle?): Bundle {
        val e = extras ?: return error(NotesWire.INVALID)
        val name = e.getString(NotesWire.NAME)?.takeIf(NoteAttachments::isName) ?: return error(NotesWire.INVALID)
        val source = e.getString(NotesWire.URI)?.let(Uri::parse)
            ?.takeIf { it.scheme == "content" && it.authority == NotesWire.FILES_AUTHORITY } ?: return error(NotesWire.INVALID)
        val bytes = context.contentResolver.openInputStream(source)?.use { input ->
            val buffer = java.io.ByteArrayOutputStream()
            val chunk = ByteArray(64 * 1024)
            var total = 0L
            while (true) {
                val read = input.read(chunk)
                if (read < 0) break
                total += read
                if (total > NotesWire.MAX_PICTURE) return error(NotesWire.TOO_LARGE)
                buffer.write(chunk, 0, read)
            }
            buffer.toByteArray()
        } ?: return error(NotesWire.NOT_FOUND)
        if (bytes.isEmpty()) return error(NotesWire.INVALID)
        // A name already here is the same picture (names are random), so it is left as it is.
        return if (NoteAttachments.restore(context.filesDir, name, bytes)) reply(NotesWire.OK) else error(NotesWire.FAILED)
    }

    /** WM Notes waits on a background thread; the read blocks this binder thread, as WM Calendar's does. */
    private fun readImage(context: Context, extras: Bundle?): Bundle {
        val uri = extras?.getString(NotesWire.URI)?.let(Uri::parse) ?: return error(NotesWire.INVALID)
        val settings = WmCalendarLink.settings() ?: return error(NotesWire.FAILED)
        val result = runCatching { runBlocking { ImageText.read(context, uri, settings, NotesWire.FILES_AUTHORITY) } }
            .getOrDefault(ImageText.Result.Failed)
        return when (result) {
            is ImageText.Result.Text -> ok(buildJsonObject { put(NotesWire.TEXT, result.text) }.toString())
            ImageText.Result.NoText -> error(NotesWire.NO_TEXT)
            ImageText.Result.Failed -> error(NotesWire.FAILED)
        }
    }

    /**
     * `{accent, dark, tag_colours}`: the settings app's accent as `#rrggbb`, or `system` while it
     * wears the wallpaper's colours; `dark` as `system`, `light` or `dark`; and the nine tag
     * colours in palette order, the first (the theme's accent) given as the accent is.
     */
    private fun appearance(s: KeyboardSettings): String {
        val accent = if (s.dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) "system" else BRAND_ACCENT
        val dark = when (s.themeMode) {
            ThemeMode.SYSTEM -> "system"
            ThemeMode.LIGHT -> "light"
            ThemeMode.DARK, ThemeMode.AMOLED -> "dark"
        }
        val colours = NoteTagPalette.ARGB.mapIndexed { i, argb ->
            JsonPrimitive(if (i == 0) accent else "#%06x".format(argb and 0xFFFFFF))
        }
        return buildJsonObject {
            put("accent", accent)
            put("dark", dark)
            put("tag_colours", JsonArray(colours))
        }.toString()
    }

    /** A content URI served by WM Notes itself, so the keyboard never writes into another app's files for it. */
    private fun fromWmNotes(context: Context, uri: Uri): Boolean {
        if (uri.scheme != "content") return false
        val authority = uri.authority ?: return false
        val owner = runCatching { context.packageManager.resolveContentProvider(authority, 0)?.packageName }.getOrNull()
        return owner == WmNotesLink.APP_PACKAGE
    }

    private fun notesFile(context: Context) = File(context.filesDir, NoteStore.FILE_PATH)

    private fun readFile(context: Context): ByteArray? = notesFile(context).takeIf { it.isFile }?.readBytes()

    private fun reply(state: String) = Bundle().apply {
        putString(NotesWire.STATE, state)
        putInt(NotesWire.V, NotesWire.VERSION)
    }

    private fun ok(values: String) = reply(NotesWire.OK).apply { putString(NotesWire.VALUES, values) }

    private fun error(code: String) = reply(NotesWire.ERROR).apply { putString(NotesWire.CODE, code) }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0

    private companion object {
        /** One apply at a time, and no snapshot read halfway through one. */
        val LOCK = Any()

        val SERVED = setOf(
            NotesWire.SNAPSHOT, NotesWire.APPLY, NotesWire.ATTACHMENT, NotesWire.ATTACHMENT_PUT,
            NotesWire.AI_CONFIG, NotesWire.READ_IMAGE, NotesWire.APPEARANCE,
        )

        /** The settings app's own primary in its light scheme (SettingsColors.kt, Primary40). */
        const val BRAND_ACCENT = "#5751b7"

        const val DAY_MS = 24L * 60 * 60 * 1000
        const val SETTINGS_WAIT_MS = 3_000L
    }
}
