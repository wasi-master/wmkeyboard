package com.wasimaster.wmkeyboard.core.notes

import com.wasimaster.wmkeyboard.core.notes.rich.NoteMarkup
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Notes as files: one note to Markdown or plain text and back, and a whole
 * set as a zip of such files.
 *
 * The shape is deliberately not front matter. A `.md` opened in any editor
 * should read as the note, not as a configuration block followed by the note:
 *
 * ```
 * # Title                 (only when the user typed a title the body does not already open with)
 *
 * the body, verbatim
 *
 * Tags: work, school stuff   (only when the note has tags; always the last line)
 * ```
 *
 * Tags are comma-separated rather than `#work #school`, because a tag may hold
 * spaces and a `#` at the start of a line turns into a heading the moment the
 * text is moved around. The store strips commas from tag names, so the line
 * splits without ambiguity. Reading a file leaves a leading heading in the
 * body: [Note.displayTitle] derives the same words from it, so the round trip
 * is lossless for the text and the list looks the same.
 *
 * An Obsidian vault is the exception ([toObsidian]): tags only work there in
 * front matter, so that is what it gets, and [fromText] reads the same block back.
 *
 * Policy-free on purpose: the caller decides which notes travel (a locked
 * note does not leave the app without the user passing its lock first).
 */
object NoteFiles {

    enum class Format(val extension: String, val mimeType: String) {
        MARKDOWN("md", "text/markdown"),
        TEXT("txt", "text/plain"),
    }

    const val ZIP_MIME = "application/zip"

    /**
     * Most notes one long file becomes. A note holds [NoteStore.MAX_BODY_CHARS];
     * a book imported whole was cut at that length and lost the rest, so a
     * longer file is split into numbered parts instead ([fromTextParts]).
     */
    const val MAX_IMPORT_PARTS = 40

    /** Most files one zip import reads, and most bytes one entry may hold: both zip-bomb guards. */
    const val MAX_IMPORT_FILES = 1_000
    const val MAX_IMPORT_BYTES = 4L * MAX_IMPORT_PARTS * NoteStore.MAX_BODY_CHARS

    /** File names this reads as notes, by extension, ignoring case. */
    val IMPORT_EXTENSIONS: Set<String> = setOf("md", "markdown", "txt", "text")

    // Built on first use: each compiled Regex holds native ICU sets for the
    // life of the process, about 126 KB across this file's patterns.
    private val TAGS_LINE by lazy { Regex("""^tags:\s*(.+)$""", RegexOption.IGNORE_CASE) }
    private val HEADING by lazy { Regex("""^#{1,6}\s+(.*?)(\s+#+\s*)?$""") }
    private val SLUG_KEEP by lazy { Regex("""[^\p{L}\p{N}]+""") }
    private val OBSIDIAN_TAG_DROP by lazy { Regex("""[^\p{L}\p{N}_/-]+""") }
    private val FRONT_KEY by lazy { Regex("""^(\w+):\s*(.*)$""") }
    private val FRONT_ITEM by lazy { Regex("""^\s*-\s+(.+)$""") }
    private const val FRONT_DATE = "yyyy-MM-dd'T'HH:mm:ss"

    /** [note] as text, see the class note for the shape. */
    fun toText(note: Note): String {
        val out = StringBuilder()
        val body = note.body.trim()
        val firstLine = body.lineSequence().firstOrNull { it.isNotBlank() }
        val headingAlreadyThere = firstLine != null &&
            HEADING.matchEntire(firstLine)?.groupValues?.get(1)?.trim() == note.title.trim()
        if (note.title.isNotBlank() && !headingAlreadyThere) {
            out.append("# ").append(note.title.trim()).append("\n\n")
        }
        out.append(body)
        if (note.tags.isNotEmpty()) {
            if (out.isNotEmpty()) out.append("\n\n")
            out.append("Tags: ").append(note.tags.joinToString(", "))
        }
        out.append('\n')
        return out.toString()
    }

    /**
     * [note] for an Obsidian vault: tags and dates in front matter, the body as
     * it is. Obsidian takes letters, digits, `_`, `-` and `/` in a tag, so a space
     * in one becomes a dash; the app's own tag is unchanged.
     */
    fun toObsidian(note: Note): String = toObsidian(note, picture = null)

    /**
     * [toObsidian] with the note's pictures (#1586) pointed where [picture]
     * says the vault keeps each one, by file name; an address it gives null
     * for stays as the note has it.
     */
    fun toObsidian(note: Note, picture: ((String) -> String?)?): String {
        if (picture != null) return toObsidianText(note.copy(body = NoteAttachments.relink(note.body, picture)))
        return toObsidianText(note)
    }

    private fun toObsidianText(note: Note): String {
        val out = StringBuilder("---\n")
        val tags = note.tags.map { it.replace(OBSIDIAN_TAG_DROP, "-").trim('-') }.filter { it.isNotEmpty() }
        if (tags.isNotEmpty()) {
            out.append("tags:\n")
            tags.forEach { out.append("  - ").append(it).append('\n') }
        }
        val dates = SimpleDateFormat(FRONT_DATE, Locale.ROOT)
        if (note.createdAt > 0) out.append("created: ").append(dates.format(Date(note.createdAt))).append('\n')
        if (note.updatedAt > 0) out.append("updated: ").append(dates.format(Date(note.updatedAt))).append('\n')
        out.append("---\n\n")
        out.append(toText(note.copy(tags = emptyList())))
        return out.toString()
    }

    /** What [frontMatter] found: the tags and dates, and the text after the block. */
    private class FrontMatter(val tags: List<String>, val created: Long?, val updated: Long?, val rest: String)

    /**
     * The block [toObsidian] writes, or null when [text] does not open with one
     * holding only those keys. Any other key (an alias, a publish date) belongs to
     * the user's own note, so that text stays in the body whole rather than losing
     * the part the app has no field for.
     */
    private fun frontMatter(text: String): FrontMatter? {
        if (!text.startsWith("---\n")) return null
        val end = text.indexOf("\n---", 3)
        if (end < 0 || text.getOrNull(end + 4).let { it != null && it != '\n' }) return null
        val tags = ArrayList<String>()
        var created: Long? = null
        var updated: Long? = null
        var inTags = false
        for (line in text.substring(4, maxOf(4, end)).lineSequence()) {
            if (line.isBlank()) continue
            val item = FRONT_ITEM.matchEntire(line)
            if (item != null) {
                if (!inTags) return null
                tags += item.groupValues[1].trim().trim('"', '\'')
                continue
            }
            val key = FRONT_KEY.matchEntire(line) ?: return null
            val value = key.groupValues[2].trim()
            inTags = false
            when (key.groupValues[1].lowercase(Locale.ROOT)) {
                "tags" -> {
                    inTags = value.isEmpty()
                    tags += value.removeSurrounding("[", "]").split(',')
                        .map { it.trim().trim('"', '\'') }.filter { it.isNotEmpty() }
                }
                "created" -> created = frontDate(value)
                "updated" -> updated = frontDate(value)
                else -> return null
            }
        }
        return FrontMatter(tags, created, updated, text.substring(end + 4).trim())
    }

    private fun frontDate(value: String): Long? =
        runCatching { SimpleDateFormat(FRONT_DATE, Locale.ROOT).parse(value)?.time }.getOrNull()

    /**
     * A note read from [text], not yet stored (id 0; hand it to
     * [NoteStore.add]). A trailing `Tags:` line, or the front matter an Obsidian
     * vault holds, becomes the tags. [modifiedAt] is the file's time when the
     * picker gives one, so an imported note keeps the date it was written rather
     * than the date it was imported.
     */
    fun fromText(fileName: String, text: String, modifiedAt: Long = System.currentTimeMillis()): Note {
        var body = text.removePrefix("\uFEFF").replace("\r\n", "\n").replace('\r', '\n').trim()
        var tags: List<String> = emptyList()
        val front = frontMatter(body)
        if (front != null) {
            body = front.rest
            tags = front.tags
        }
        val lastLine = body.lineSequence().lastOrNull { it.isNotBlank() }
        if (lastLine != null && tags.isEmpty()) {
            TAGS_LINE.matchEntire(lastLine.trim())?.let { match ->
                tags = match.groupValues[1].split(',').map { it.trim() }.filter { it.isNotEmpty() }
                body = body.substring(0, body.lastIndexOf(lastLine)).trimEnd()
            }
        }
        val title = importedTitle(stem(fileName), body)
        return Note(
            id = 0,
            body = body,
            title = title,
            tags = tags,
            createdAt = front?.created ?: modifiedAt,
            updatedAt = front?.updated ?: modifiedAt,
        )
    }

    /**
     * [fromText], split into numbered parts when the body is longer than a
     * note holds: "Moby Dick (1/3)", "(2/3)", "(3/3)", each with the file's
     * tags, cut at a blank line where one falls near the limit, else at a
     * line break, else at a space. Past [MAX_IMPORT_PARTS] parts the rest is
     * left out, as the store would have cut it.
     */
    fun fromTextParts(fileName: String, text: String, modifiedAt: Long = System.currentTimeMillis()): List<Note> =
        split(fromText(fileName, text, modifiedAt))

    /** [note] as parts no longer than [limit] each; the note itself when it fits. */
    fun split(note: Note, limit: Int = NoteStore.MAX_BODY_CHARS): List<Note> = parts(note, limit).first

    /**
     * [split], or null when [MAX_IMPORT_PARTS] parts would leave some of the
     * text out: for text that is kept whole or not at all (#1588).
     */
    fun splitWhole(note: Note, limit: Int = NoteStore.MAX_BODY_CHARS): List<Note>? =
        parts(note, limit).takeIf { (_, whole) -> whole }?.first

    /** The parts [split] makes, and whether they hold all of the text. */
    private fun parts(note: Note, limit: Int): Pair<List<Note>, Boolean> {
        if (note.body.length <= limit) return listOf(note) to true
        val chunks = ArrayList<String>()
        var rest = note.body
        while (rest.isNotEmpty() && chunks.size < MAX_IMPORT_PARTS) {
            if (rest.length <= limit) {
                chunks += rest
                rest = ""
                break
            }
            val cut = cutPoint(rest, limit)
            chunks += rest.substring(0, cut).trimEnd()
            rest = rest.substring(cut).trimStart('\n', ' ')
        }
        val base = note.title.ifBlank { note.displayTitle() }.trim()
        val parts = chunks.mapIndexed { i, body ->
            val part = "(${i + 1}/${chunks.size})"
            note.copy(
                body = body,
                title = (if (base.isEmpty()) part else "$base $part").take(NoteStore.MAX_TITLE_LENGTH),
            )
        }
        return parts to rest.isEmpty()
    }

    /**
     * Where to end a part of [text] at most [limit] long: the last blank line
     * in the last quarter, else the last line break there, else the last
     * space, else [limit] itself, moved off the middle of a surrogate pair.
     */
    private fun cutPoint(text: String, limit: Int): Int {
        val floor = limit - limit / 4
        val window = text.substring(0, limit)
        window.lastIndexOf("\n\n").takeIf { it >= floor }?.let { return it + 2 }
        window.lastIndexOf('\n').takeIf { it >= floor }?.let { return it + 1 }
        window.lastIndexOf(' ').takeIf { it >= floor }?.let { return it + 1 }
        return if (Character.isHighSurrogate(text[limit - 1])) limit - 1 else limit
    }

    /**
     * A file name for [note]: the title as a slug, the id when the title gives
     * nothing, and a `-2`, `-3` suffix while [taken] already holds the name.
     * The chosen name is added to [taken].
     */
    fun fileName(note: Note, format: Format, taken: MutableSet<String>): String {
        val base = slug(note.displayTitle()).ifEmpty { "note-${note.id}" }
        var candidate = "$base.${format.extension}"
        var n = 2
        while (!taken.add(candidate.lowercase(Locale.ROOT))) {
            candidate = "$base-$n.${format.extension}"
            n++
        }
        return candidate
    }

    /**
     * [notes] as one zip, one file each, named by [fileName]. As Markdown,
     * the pictures the notes show (#1586) go along in an `attachments/`
     * folder beside them, where the notes' own addresses point, when
     * [attachment] finds their files; as plain text, the rich editor's tags
     * are taken out and a picture is its description.
     */
    fun writeZip(notes: List<Note>, format: Format, out: OutputStream, attachment: ((String) -> File?)? = null) {
        val taken = HashSet<String>()
        ZipOutputStream(out).use { zip ->
            for (note in notes) {
                val entry = ZipEntry(fileName(note, format, taken))
                if (note.updatedAt > 0) entry.time = note.updatedAt
                zip.putNextEntry(entry)
                val written = if (format == Format.TEXT) note.copy(body = NoteMarkup.strip(note.body)) else note
                zip.write(toText(written).toByteArray())
                zip.closeEntry()
            }
            if (format == Format.MARKDOWN && attachment != null) {
                val names = notes.flatMapTo(sortedSetOf()) { NoteAttachments.referenced(it.body) }
                for (name in names) {
                    val file = attachment(name)?.takeIf { it.isFile && it.length() <= NoteAttachments.MAX_BYTES } ?: continue
                    val bytes = runCatching { file.readBytes() }.getOrNull() ?: continue
                    zip.putNextEntry(ZipEntry(NoteAttachments.URL_PREFIX + name).apply { time = file.lastModified() })
                    zip.write(bytes)
                    zip.closeEntry()
                }
            }
        }
    }

    /**
     * The notes in a zip: every `.md`/`.txt` entry at any depth, folders and
     * other files skipped, capped by [MAX_IMPORT_FILES] and [MAX_IMPORT_BYTES].
     *
     * With [onAttachment], the pictures in an `attachments/` folder at any
     * depth (#1586) go to it, which keeps each one and says the name it went
     * under; a note's address of a picture kept under another name is
     * rewritten to it, so the note still shows it. A zip this app wrote
     * carries its own names and comes back unchanged.
     */
    fun readZip(input: InputStream, onAttachment: ((name: String, bytes: ByteArray) -> String?)? = null): List<Note> {
        val out = ArrayList<Note>()
        val renamed = HashMap<String, String>()
        ZipInputStream(input).use { zip ->
            var pictures = 0
            while (true) {
                val entry = zip.nextEntry ?: break
                if (entry.isDirectory) continue
                val name = entry.name.substringAfterLast('/')
                if (onAttachment != null && entry.name.substringBeforeLast('/', "").substringAfterLast('/') == "attachments" &&
                    name.substringAfterLast('.', "").lowercase(Locale.ROOT) in NoteAttachments.IMAGE_EXTENSIONS
                ) {
                    if (pictures++ >= MAX_IMPORT_FILES) continue
                    val bytes = readCapped(zip, NoteAttachments.MAX_BYTES) ?: continue
                    onAttachment(name, bytes)?.let { kept -> if (kept != name) renamed[name] = kept }
                    continue
                }
                if (!isNoteFile(name)) continue
                if (out.size >= MAX_IMPORT_FILES) break
                val bytes = readCapped(zip, MAX_IMPORT_BYTES) ?: continue
                val time = entry.time.takeIf { it > 0 } ?: System.currentTimeMillis()
                out += fromTextParts(name, String(bytes), time)
            }
        }
        if (renamed.isEmpty()) return out
        return out.map { note ->
            val body = NoteAttachments.relink(note.body) { name -> renamed[name]?.let { NoteAttachments.URL_PREFIX + it } }
            if (body == note.body) note else note.copy(body = body)
        }
    }

    /** Whether [fileName] is one this reads as a note. */
    fun isNoteFile(fileName: String): Boolean =
        fileName.substringAfterLast('.', "").lowercase(Locale.ROOT) in IMPORT_EXTENSIONS && '.' in fileName

    /** Letters and digits kept, everything else one dash, at most 60 characters. */
    fun slug(text: String): String =
        text.replace(SLUG_KEEP, "-").trim('-').take(60).trim('-')

    /**
     * The title a file named [stem] gives a note of [body] (#1099): the file's
     * name, since that is what a text file is called, and what an Obsidian note
     * is titled by. Not when the body opens on a heading, which is already the
     * title the note shows, and not for a name this app wrote itself from the
     * note's first line ([fileName]), so an exported note comes back as it went
     * out and the import still knows it for a duplicate.
     */
    private fun importedTitle(stem: String, body: String): String {
        if (body.isBlank()) return stem
        val firstLine = body.lineSequence().firstOrNull { it.isNotBlank() }?.trim()
        if (firstLine != null && HEADING.matches(firstLine)) return ""
        val written = slug(Note(0, body).displayTitle())
        val ours = stem.equals(written, ignoreCase = true) ||
            (written.isNotEmpty() && Regex(Regex.escape(written) + "-\\d+", RegexOption.IGNORE_CASE).matches(stem)) ||
            NOTE_ID_NAME.matches(stem)
        return if (ours) "" else stem
    }

    /** The name [fileName] gives a note whose title spells nothing: `note-12`. */
    private val NOTE_ID_NAME by lazy { Regex("note-\\d+(-\\d+)?") }

    private fun stem(fileName: String): String =
        fileName.substringAfterLast('/').substringBeforeLast('.').trim()

    /** The stream up to [max] bytes, or null when it holds more. */
    private fun readCapped(input: InputStream, max: Long): ByteArray? {
        val buffer = java.io.ByteArrayOutputStream()
        val chunk = ByteArray(8192)
        var total = 0L
        while (true) {
            val read = input.read(chunk)
            if (read < 0) break
            total += read
            if (total > max) return null
            buffer.write(chunk, 0, read)
        }
        return buffer.toByteArray()
    }
}
