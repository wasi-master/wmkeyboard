package com.wasimaster.wmkeyboard.core.settings

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.buildClassSerialDescriptor
import kotlinx.serialization.encoding.CompositeDecoder
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.decodeStructure
import kotlinx.serialization.json.DecodeSequenceMode
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeToSequence
import kotlinx.serialization.json.encodeToStream
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject

/**
 * Full-config backup: one file that can bundle several independent parts of
 * the app — settings, custom themes, the learned dictionary, clipboard
 * history, snippets, sticker packs, icon packs, imported word lists and the
 * emoji history — each an opt-in [Section].
 *
 * This is the umbrella container. The pieces keep their own on-disk shapes:
 * a section's value is just the JSON that store already writes (the settings
 * map from [SettingsBackup.encodeSettings], a [core.prediction.UserLexicon]
 * snapshot, a clipboard/snippets snapshot, the custom-themes array), embedded
 * verbatim. That keeps this codec ignorant of each store's internals — a new
 * field in any of them rides along without a change here.
 *
 * Distinct from [SettingsBackup]'s standalone `wmsettings.json`, which stays
 * as-is; the import screen accepts both.
 */
object ConfigBackup {

    const val FORMAT = "wmkeyboard-config"
    const val VERSION = 1
    const val FILE_EXTENSION = "wmconfig.json"
    const val MIME_TYPE = "application/json"

    /**
     * The same bundle, encrypted under a passphrase by
     * [com.wasimaster.wmkeyboard.core.settings.BackupCrypto].
     *
     * A separate extension rather than a flag inside the JSON, because the
     * whole file is ciphertext: there is no JSON left to put a flag in. The
     * MIME type is deliberately not `application/json` — a provider handed a
     * `.enc` name with a JSON type will helpfully append `.json` to it.
     */
    const val ENCRYPTED_FILE_EXTENSION = "wmconfig.enc"
    const val ENCRYPTED_MIME_TYPE = "application/octet-stream"

    /** A selectable part of the bundle. [id] is its JSON key, stable on disk. */
    enum class Section(val id: String) {
        SETTINGS("settings"),
        THEMES("themes"),
        DICTIONARY("dictionary"),
        CLIPBOARD("clipboard"),
        SNIPPETS("snippets"),
        STICKERS("stickers"),
        ICONS("icons"),
        WORDLISTS("wordlists"),

        /**
         * Emoji history: recents, use counts, favourites and the skin tone
         * picked per emoji. Small, personal, and the one part of the keyboard's
         * memory that cannot be rebuilt by re-downloading anything.
         */
        EMOJI("emoji"),

        /**
         * The list of addon repositories the user added — not the addons
         * themselves, which are already covered by the sections above (an
         * installed theme is in THEMES, an installed pack in ICONS). This is
         * the bookmark list, which is otherwise the one thing a restore would
         * silently lose.
         */
        ADDONS("addons"),

        /**
         * The typing counts behind the Statistics screen. Like [EMOJI],
         * nothing here can be rebuilt: a new phone starts at zero and the
         * old totals are gone unless they travelled in a bundle.
         */
        STATISTICS("statistics"),

        /**
         * Vocabulary: the packs the catalogue cannot download again (imported
         * files and the user's own lists) and the learning record — which
         * words are learnt, which are due, and when. Appended last, after
         * STATISTICS: the encoder writes sections in declaration order and
         * an older build reads bundles positionally in its tests.
         */
        VOCAB("vocab"),

        /**
         * The swipe style: where this hand lands when it glides, the readings
         * the user corrected, and the shape they draw each word in. Everything
         * the "learn my swipe style" switch governs, which is the same set its
         * Forget deletes.
         *
         * A section of its own rather than a ride inside [DICTIONARY], the way
         * the tap model rides: this one is a few hundred bytes a word across up
         * to a thousand words, so it is worth its own switch. Off by default
         * for [DICTIONARY]'s reason as well, since the shapes are filed under
         * the words they were drawn for.
         *
         * Appended after [VOCAB] for the reason given there: sections encode in
         * declaration order.
         */
        SWIPE("swipe"),

        /**
         * The Notes tool (#560): every note, its tags, and what is in the
         * trash. Like [EMOJI], nothing here can be rebuilt. Locked notes leave
         * only when the bundle carries secrets; see `NotesBackup`. Appended
         * after [SWIPE] for the reason given on [VOCAB].
         */
        NOTES("notes"),

        /**
         * The Clock tool: alarms, timer presets, countdowns and its settings.
         * Not what is running and not the history; see `ClockBackup`.
         * Appended after [NOTES] for the reason given on [VOCAB].
         */
        CLOCK("clock"),

        /**
         * The kaomoji library: every face, its tags, the tag order, the stars
         * and how often each was used. Only once the library was changed or
         * used; an untouched one is the built-in catalog and has no file.
         * Appended after [CLOCK] for the reason given on [VOCAB].
         */
        KAOMOJI("kaomoji"),

        /**
         * What the AI remembers about the user: the facts on Settings › AI ›
         * Memory. Off by default everywhere, and never in sync (see
         * [syncable]): the list is gathered from the user's chats, and it
         * leaves the phone only in a backup the user told to carry it.
         * Appended after [KAOMOJI] for the reason given on [VOCAB].
         */
        AI_MEMORY("ai_memory"),

        /**
         * The To-do tool (#920): every task and step, and the task-app
         * deletes still to make. Typed by hand, so nothing rebuilds it. The
         * task-app sync's own record stays on the phone. Appended after
         * [AI_MEMORY] for the reason given on [VOCAB].
         */
        TODO("todo"),

        /**
         * Dynamic sticker templates the user made or imported: every file of
         * each pack of their own, and which templates are on, starred and
         * recent. Packs from a feed or the addon store stay out (they
         * download again), as does the built-in pack. Appended after [TODO]
         * for the reason given on [VOCAB].
         */
        DYNAMIC_STICKERS("dynamic_stickers"),
        ;

        /**
         * Whether sync may carry this section between devices. Everything but
         * [AI_MEMORY], which goes into a backup or nowhere.
         */
        val syncable: Boolean get() = this != AI_MEMORY
    }

    // Compact: the bundle is written a section at a time (#1080), and a
    // pretty printer indents each one as if it were the whole document.
    private val json = Json
    private val parser = Json { ignoreUnknownKeys = true }

    private val byId = Section.entries.associateBy { it.id }

    fun encode(
        appVersion: Int,
        appVersionName: String,
        sections: Map<Section, JsonElement>,
    ): String = ByteArrayOutputStream().also { encodeTo(it, appVersion, appVersionName, sections) }
        .toString(Charsets.UTF_8.name())

    /**
     * [encode], written straight to [out]. A bundle carrying sticker packs
     * runs to tens of megabytes; as a string it is held once in the builder,
     * again as the finished string, and a third time as the bytes written out,
     * which was enough to run a 256 MB heap out of memory (#693).
     */
    fun encodeTo(
        out: OutputStream,
        appVersion: Int,
        appVersionName: String,
        sections: Map<Section, JsonElement>,
    ) {
        val writer = Writer(out, appVersion, appVersionName)
        // Stable order, independent of the caller's map.
        for (section in Section.entries) {
            sections[section]?.let { writer.section(section, it) }
        }
        writer.finish()
    }

    /**
     * The bundle of [sections], each built by [build] only when its turn
     * comes and written out before the next is built, so the heap holds one
     * section's tree at a time rather than the whole bundle's (#1080). A
     * section [build] answers null for is left out, as an empty store is.
     *
     * [files] are the files of a section [build] left out of it: they are
     * written under its `files` key, name to base64, one at a time, so they
     * never have to fit in the heap ([BackupFiles]).
     */
    suspend fun encodeSectionsTo(
        out: OutputStream,
        appVersion: Int,
        appVersionName: String,
        sections: Set<Section>,
        files: (Section) -> Map<String, File> = { emptyMap() },
        build: suspend (Section) -> JsonElement?,
    ) {
        val writer = Writer(out, appVersion, appVersionName)
        for (section in Section.entries) {
            if (section !in sections) continue
            build(section)?.let { writer.section(section, it, files(section)) }
        }
        writer.finish()
    }

    /** Writes the root object by hand, around sections encoded one by one. */
    private class Writer(private val out: OutputStream, appVersion: Int, appVersionName: String) {
        private var first = true

        init {
            out.write(
                (
                    "{\"format\":\"$FORMAT\",\"version\":$VERSION,\"appVersion\":$appVersion," +
                        "\"appVersionName\":${JsonPrimitive(appVersionName)},\"sections\":{"
                    ).toByteArray(Charsets.UTF_8),
            )
        }

        @OptIn(ExperimentalSerializationApi::class)
        fun section(section: Section, element: JsonElement, files: Map<String, File> = emptyMap()) {
            out.write((if (first) "\"" else ",\"").toByteArray(Charsets.UTF_8))
            out.write("${section.id}\":".toByteArray(Charsets.UTF_8))
            if (files.isEmpty() || element !is JsonObject) {
                json.encodeToStream(JsonElement.serializer(), element, out)
            } else {
                withFiles(element, files)
            }
            first = false
        }

        @OptIn(ExperimentalSerializationApi::class)
        private fun withFiles(element: JsonObject, files: Map<String, File>) {
            out.write("{".toByteArray(Charsets.UTF_8))
            for ((key, value) in element) {
                out.write("${JsonPrimitive(key)}:".toByteArray(Charsets.UTF_8))
                json.encodeToStream(JsonElement.serializer(), value, out)
                out.write(",".toByteArray(Charsets.UTF_8))
            }
            out.write("\"${BackupFiles.KEY}\":{".toByteArray(Charsets.UTF_8))
            var firstFile = true
            for ((path, file) in files) {
                // One that is gone since it was listed is left out.
                val input = runCatching { file.inputStream() }.getOrNull() ?: continue
                input.use {
                    out.write("${if (firstFile) "" else ","}${JsonPrimitive(path)}:\"".toByteArray(Charsets.UTF_8))
                    BackupFiles.writeBase64(it, out)
                    out.write("\"".toByteArray(Charsets.UTF_8))
                }
                firstFile = false
            }
            out.write("}}".toByteArray(Charsets.UTF_8))
        }

        fun finish() {
            out.write("}}".toByteArray(Charsets.UTF_8))
            out.flush()
        }
    }

    /** The two fields [isComplete] reads; everything else is skipped, not built. */
    @Serializable
    private data class BundleHead(val format: String = "", val version: Int = VERSION)

    /**
     * Whether [input] is a bundle this build can read, whole to its last
     * brace, without building the bundle: a parsed copy costs far more heap
     * than the file (#1080). A truncated file fails on the missing end of the
     * document. Whatever follows the document is not read, as
     * `firstJsonDocument` allows for the text path. The caller closes the
     * stream.
     */
    @OptIn(ExperimentalSerializationApi::class)
    fun isComplete(input: InputStream): Boolean = runCatching {
        val head = parser.decodeToSequence(input, BundleHead.serializer(), DecodeSequenceMode.WHITESPACE_SEPARATED)
            .firstOrNull() ?: return@runCatching false
        head.format == FORMAT && head.version <= VERSION
    }.getOrElse { failure ->
        // Not this file's fault, and it should be reported as what it is.
        if (failure is OutOfMemoryError) throw failure
        false
    }

    /**
     * Reads the bundle in [input] one section at a time, handing each to
     * [onSection] and letting go of it before the next is parsed, so a
     * restore never holds more than the largest section (#1080). Answers the
     * app version the bundle was made by, or null when it is not a bundle
     * this build reads; [onSection] has then not been called, unless the
     * file named its format after its sections, which this app never writes.
     *
     * A file cut short throws partway, after earlier sections were handed
     * over: a caller that applies what it is given checks [isComplete] first.
     * The caller closes the stream.
     *
     * With [files], each entry of the `files` map of a section that has one
     * ([BackupFiles.SECTIONS]) goes through it as it is read, and the section
     * carries what it answers instead of the file itself.
     */
    @OptIn(ExperimentalSerializationApi::class)
    fun readSections(
        input: InputStream,
        files: BackupFileValues? = null,
        onSection: (Section, JsonElement) -> Unit,
    ): Int? =
        parser.decodeToSequence(input, BundleReader(files, onSection), DecodeSequenceMode.WHITESPACE_SEPARATED)
            .firstOrNull()
            ?.appVersion

    private class Read(val appVersion: Int)

    /**
     * The root object, read key by key. The sections are handed over as soon
     * as the format and version before them say the file is ours; a file
     * that puts them first has its sections held until the end.
     */
    private class BundleReader(
        private val files: BackupFileValues?,
        private val onSection: (Section, JsonElement) -> Unit,
    ) : DeserializationStrategy<Read?> {
        override val descriptor: SerialDescriptor = buildClassSerialDescriptor("wmkeyboard-config") {
            element("format", JsonElement.serializer().descriptor, isOptional = true)
            element("version", JsonElement.serializer().descriptor, isOptional = true)
            element("appVersion", JsonElement.serializer().descriptor, isOptional = true)
            element("sections", SECTIONS_DESCRIPTOR, isOptional = true)
        }

        override fun deserialize(decoder: Decoder): Read? {
            var format: String? = null
            var version: Int? = null
            var appVersion = 0
            var sawSections = false
            val held = LinkedHashMap<Section, JsonElement>()
            decoder.decodeStructure(descriptor) {
                while (true) {
                    when (val index = decodeElementIndex(descriptor)) {
                        CompositeDecoder.DECODE_DONE -> break
                        FORMAT_INDEX -> format = primitive(index)?.contentOrNull
                        VERSION_INDEX -> version = primitive(index)?.intOrNull ?: VERSION
                        APP_VERSION_INDEX -> appVersion = primitive(index)?.intOrNull ?: 0
                        SECTIONS_INDEX -> {
                            sawSections = true
                            val known = format != null && version != null
                            val readable = format == FORMAT && (version ?: VERSION) <= VERSION
                            decodeSerializableElement(
                                descriptor,
                                index,
                                SectionsReader(files) { section, element ->
                                    when {
                                        // Not known yet: held, and handed over
                                        // once the rest of the root says it may be.
                                        !known -> held[section] = element
                                        readable -> onSection(section, element)
                                        else -> Unit
                                    }
                                },
                            )
                        }
                        else -> throw SerializationException("unexpected key $index")
                    }
                }
            }
            if (format != FORMAT || (version ?: VERSION) > VERSION || !sawSections) return null
            held.forEach(onSection)
            return Read(appVersion)
        }

        private fun CompositeDecoder.primitive(index: Int): JsonPrimitive? =
            decodeSerializableElement(descriptor, index, JsonElement.serializer()) as? JsonPrimitive
    }

    /** The `sections` object, one key and value at a time. */
    private class SectionsReader(
        private val files: BackupFileValues?,
        private val onSection: (Section, JsonElement) -> Unit,
    ) : DeserializationStrategy<Unit> {
        override val descriptor: SerialDescriptor = SECTIONS_DESCRIPTOR

        override fun deserialize(decoder: Decoder) {
            val composite = decoder.beginStructure(descriptor)
            while (true) {
                val keyIndex = composite.decodeElementIndex(descriptor)
                if (keyIndex == CompositeDecoder.DECODE_DONE) break
                val id = composite.decodeStringElement(descriptor, keyIndex)
                val valueIndex = composite.decodeElementIndex(descriptor)
                val section = byId[id]
                val reader = if (files != null && section in BackupFiles.SECTIONS) {
                    FileSectionReader(files)
                } else {
                    JsonElement.serializer()
                }
                val element = composite.decodeSerializableElement(descriptor, valueIndex, reader)
                // A section this app has never heard of is dropped, not fatal.
                section?.let { onSection(it, element) }
            }
            composite.endStructure(descriptor)
        }
    }

    /** A section with files: an object read key by key, its `files` through [files] one at a time. */
    private class FileSectionReader(private val files: BackupFileValues) : DeserializationStrategy<JsonElement> {
        override val descriptor: SerialDescriptor = SECTIONS_DESCRIPTOR

        override fun deserialize(decoder: Decoder): JsonElement = JsonObject(
            decoder.entries(reader = { key -> if (key == BackupFiles.KEY) FilesReader(files) else JsonElement.serializer() }),
        )
    }

    private class FilesReader(private val files: BackupFileValues) : DeserializationStrategy<JsonElement> {
        override val descriptor: SerialDescriptor = SECTIONS_DESCRIPTOR

        override fun deserialize(decoder: Decoder): JsonElement = JsonObject(
            decoder.entries({ JsonElement.serializer() }) { path, value ->
                (value as? JsonPrimitive)?.contentOrNull?.let { JsonPrimitive(files.keep(path, it)) } ?: JsonNull
            },
        )
    }

    /** An object's entries, each value read with what [reader] gives for its key and passed through [map] at once. */
    private fun Decoder.entries(
        reader: (String) -> DeserializationStrategy<JsonElement>,
        map: (String, JsonElement) -> JsonElement = { _, value -> value },
    ): Map<String, JsonElement> {
        val out = LinkedHashMap<String, JsonElement>()
        val composite = beginStructure(SECTIONS_DESCRIPTOR)
        while (true) {
            val keyIndex = composite.decodeElementIndex(SECTIONS_DESCRIPTOR)
            if (keyIndex == CompositeDecoder.DECODE_DONE) break
            val key = composite.decodeStringElement(SECTIONS_DESCRIPTOR, keyIndex)
            val valueIndex = composite.decodeElementIndex(SECTIONS_DESCRIPTOR)
            out[key] = map(key, composite.decodeSerializableElement(SECTIONS_DESCRIPTOR, valueIndex, reader(key)))
        }
        composite.endStructure(SECTIONS_DESCRIPTOR)
        return out
    }

    private const val FORMAT_INDEX = 0
    private const val VERSION_INDEX = 1
    private const val APP_VERSION_INDEX = 2
    private const val SECTIONS_INDEX = 3

    private val SECTIONS_DESCRIPTOR: SerialDescriptor =
        MapSerializer(String.serializer(), JsonElement.serializer()).descriptor

    /**
     * A list section's decoded contents, or null when the decode plainly failed.
     *
     * Codecs in this app answer an empty list for every kind of failure alike —
     * malformed JSON, a field a newer app added and made required, a file that
     * arrived truncated. An empty list is also a legitimate answer, so the two
     * can only be told apart by looking at what went in: nothing decoded out of
     * something is a failure, and it must not be mistaken for a section that
     * says "the user has none of these".
     *
     * It matters because these sections restore by replacing. Read the failure
     * as an empty list and the restore reports success while deleting
     * everything the section was supposed to be carrying.
     */
    fun <T> decodedList(decoded: List<T>?, encodedSize: Int): List<T>? =
        decoded?.takeIf { it.isNotEmpty() || encodedSize == 0 }

    /** A decoded bundle: which sections it carried and their raw payloads. */
    data class Parsed(
        val appVersion: Int,
        val sections: Map<Section, JsonElement>,
    ) {
        fun has(section: Section): Boolean = section in sections
    }

    /**
     * What a bundle read from a stream holds, for the confirmation dialog:
     * the item count per section and whether it carries API keys, with none
     * of the sections themselves kept (#1080).
     */
    data class Summary(
        val appVersion: Int,
        val counts: Map<Section, Int>,
        val hasSecrets: Boolean,
    )

    /**
     * Parses [text], or null when it is not a full-config bundle this app can
     * read.
     *
     * A bundle whose [VERSION] is newer than ours is refused rather than
     * half-applied. Most sections restore by replacing what is there, and only
     * the settings section can roll itself back, so there is no safe way to
     * discover halfway through that the file was not meant for us.
     */
    fun decode(text: String): Parsed? {
        val root = runCatching { parser.parseToJsonElement(text).jsonObject }.getOrNull() ?: return null
        if ((root["format"] as? JsonPrimitive)?.contentOrNull != FORMAT) return null
        val version = (root["version"] as? JsonPrimitive)?.intOrNull ?: VERSION
        if (version > VERSION) return null
        val sectionsObj = runCatching { root.getValue("sections").jsonObject }.getOrNull() ?: return null
        val sections = LinkedHashMap<Section, JsonElement>()
        for ((id, element) in sectionsObj) {
            byId[id]?.let { sections[it] = element }
        }
        return Parsed(
            appVersion = (root["appVersion"] as? JsonPrimitive)?.intOrNull ?: 0,
            sections = sections,
        )
    }
}
