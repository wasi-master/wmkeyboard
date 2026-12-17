package com.wasimaster.wmkeyboard.core.vocab

import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import kotlinx.serialization.json.Json

/**
 * Where vocabulary packs live on disk: `filesDir/vocab/<langId>/`, one
 * `<packId>.wmvocab.json` per pack, whether downloaded from the catalogue,
 * installed from an addon repository, imported from a file, or made in the
 * app (`user_<millis>`). Beside a pack sit its translation sidecars,
 * `<packId>.tr.<code>.json`, one per language downloaded.
 *
 * Same shape as `EmojiKeywordPacks` and `CustomDictionaries`: plain files,
 * a `.off` suffix to disable without deleting, and an import that enforces
 * its size cap while copying rather than trusting a size the caller was
 * told. The learning progress is not here — [VocabProgress] keeps it in one
 * file above the language folders, keyed by word, so it survives a pack
 * being deleted and downloaded again.
 */
object VocabPacks {

    const val DIR_NAME = "vocab"
    const val DISABLED_SUFFIX = ".off"

    /** The list "Add to my list" fills; created the first time it is needed. */
    const val MY_WORDS_ID = "user_mywords"

    private const val PART_SUFFIX = ".part"
    private const val USER_PREFIX = "user_"

    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

    fun root(filesDir: File): File = File(filesDir, DIR_NAME)

    // Every path here is made by the five functions below. A language, a pack
    // id and a code can each come out of a file someone was sent (a pack, a
    // backup, a Yomichan dictionary), so each goes in as one name and never
    // as a path: one that isn't a name is replaced, so none of these leaves
    // the folder it is for, whoever calls it.

    /** The folder of [langId]'s packs; English's for what can't be a folder's name. */
    fun languageDir(filesDir: File, langId: String): File =
        File(root(filesDir), langId.takeIf(::isSafeName) ?: VocabImportLanguage.DEFAULT)

    fun packFile(filesDir: File, langId: String, packId: String): File =
        File(languageDir(filesDir, langId), "${safeName(packId)}.${VocabPackFile.FILE_EXTENSION}")

    fun partFile(filesDir: File, langId: String, packId: String): File =
        File(languageDir(filesDir, langId), "${safeName(packId)}.${VocabPackFile.FILE_EXTENSION}$PART_SUFFIX")

    fun translationFile(filesDir: File, langId: String, packId: String, code: String): File =
        File(languageDir(filesDir, langId), "${safeName(packId)}.tr.${safeName(code)}.json")

    fun translationPartFile(filesDir: File, langId: String, packId: String, code: String): File =
        File(languageDir(filesDir, langId), "${safeName(packId)}.tr.${safeName(code)}.json$PART_SUFFIX")

    /**
     * Whether [name] can only name something in its own folder: no separator
     * of any system's, no climb (`..`) or hidden name, nothing unprintable,
     * and short enough for a file name once the endings are on it. Wider than
     * a language the app has, as a folder from an older version must still
     * be found.
     */
    fun isSafeName(name: String): Boolean =
        name.isNotBlank() && !name.startsWith('.') && name.none { it == '/' || it == '\\' || it.isISOControl() } &&
            name.toByteArray(Charsets.UTF_8).size <= MAX_NAME_BYTES

    /** Whether [fileName] is a pack's, on or off, with an id that is a safe name: what a restore may write. */
    fun isSafePackFileName(fileName: String): Boolean {
        val plain = fileName.removeSuffix(DISABLED_SUFFIX)
        val ending = ".${VocabPackFile.FILE_EXTENSION}"
        return plain.endsWith(ending) && isSafeName(plain.removeSuffix(ending))
    }

    /**
     * [name], or a name of its own for one that isn't safe. Not [name] with
     * the bad parts taken out, which could be another pack's.
     */
    private fun safeName(name: String): String {
        if (isSafeName(name)) return name
        val digest = MessageDigest.getInstance("SHA-256").digest(name.toByteArray(Charsets.UTF_8))
        return "unsafe_" + digest.take(16).joinToString("") { "%02x".format(it) }
    }

    /** A file name holds 255 bytes, and the longest ending takes some of them. */
    private const val MAX_NAME_BYTES = 200

    /** Whether [file] is a pack (enabled or not), by name. */
    fun isPackFile(file: File): Boolean =
        file.isFile && (
            file.name.endsWith(".${VocabPackFile.FILE_EXTENSION}") ||
                file.name.endsWith(".${VocabPackFile.FILE_EXTENSION}$DISABLED_SUFFIX")
            )

    /** Every pack file for one language, by name; disabled ones included unless [enabledOnly]. */
    fun files(filesDir: File, langId: String, enabledOnly: Boolean = false): List<File> =
        languageDir(filesDir, langId)
            .listFiles { f -> isPackFile(f) && (!enabledOnly || isEnabled(f)) }
            ?.sortedBy { it.name }
            .orEmpty()

    /** Every language with at least one pack on disk. */
    fun languages(filesDir: File): List<String> =
        root(filesDir)
            .listFiles { f -> f.isDirectory && isSafeName(f.name) }
            ?.filter { files(filesDir, it.name).isNotEmpty() }
            ?.map { it.name }
            ?.sorted()
            .orEmpty()

    fun isEnabled(file: File): Boolean = !file.name.endsWith(DISABLED_SUFFIX)

    /** Renames the pack on or off; returns the file it now lives at. */
    fun setEnabled(file: File, enabled: Boolean): File {
        if (isEnabled(file) == enabled) return file
        val target = if (enabled) {
            File(file.parentFile, file.name.removeSuffix(DISABLED_SUFFIX))
        } else {
            File(file.parentFile, file.name + DISABLED_SUFFIX)
        }
        return if (file.renameTo(target)) target else file
    }

    /** The pack id a file name carries, which is also the catalogue id for a download. */
    fun packIdOf(file: File): String =
        file.name
            .removeSuffix(DISABLED_SUFFIX)
            .removeSuffix(".${VocabPackFile.FILE_EXTENSION}")

    fun isUserPack(file: File): Boolean = packIdOf(file).startsWith(USER_PREFIX)

    /** Whether the pack at [file] is one the catalogue can download again. */
    fun isCatalogPack(file: File): Boolean = VocabCatalog.byId(packIdOf(file)) != null

    /** Language codes with a translation sidecar on disk for [packId]. */
    fun translationCodes(filesDir: File, langId: String, packId: String): List<String> {
        val prefix = "$packId.tr."
        return languageDir(filesDir, langId)
            .listFiles { f -> f.isFile && f.name.startsWith(prefix) && f.name.endsWith(".json") }
            ?.map { it.name.removePrefix(prefix).removeSuffix(".json") }
            ?.sorted()
            .orEmpty()
    }

    /** The packs of one language, sidecars folded in, in file order. */
    fun load(filesDir: File, langId: String, enabledOnly: Boolean = true): List<VocabPack> =
        files(filesDir, langId, enabledOnly).mapNotNull { loadFile(it) }

    /**
     * What [loadFile] would read for [file] as it stands, as one number: the
     * pack's size and time, and its sidecars'. Equal stamps mean the same
     * pack, so [VocabIndexCache] keeps the one it already parsed.
     */
    fun stamp(file: File): Long {
        var hash = file.name.hashCode().toLong()
        hash = hash * 31 + file.length()
        hash = hash * 31 + file.lastModified()
        val packId = packIdOf(file)
        file.parentFile
            ?.listFiles { f -> f.isFile && f.name.startsWith("$packId.tr.") && f.name.endsWith(".json") }
            ?.sortedBy { it.name }
            ?.forEach { sidecar ->
                hash = hash * 31 + sidecar.name.hashCode()
                hash = hash * 31 + sidecar.length()
                hash = hash * 31 + sidecar.lastModified()
            }
        return hash
    }

    /** One pack with its translation sidecars folded in, or null when unreadable. */
    fun loadFile(file: File): VocabPack? {
        val pack = runCatching { file.inputStream().use { VocabPackFile.decode(it) } }.getOrNull()
            ?: return null
        val enabled = isEnabled(file)
        val packId = packIdOf(file)
        val dir = file.parentFile
        // What it says inside can be anything, a path included. Where it is
        // can't, so that stands in for what isn't a name.
        val meta = pack.meta.copy(
            id = pack.meta.id.takeIf(::isSafeName) ?: packId,
            langId = pack.meta.langId.takeIf(::isSafeName) ?: dir?.name ?: VocabImportLanguage.DEFAULT,
        )
        if (dir == null) return pack.copy(meta = meta, file = file, enabled = enabled)
        val sidecars = dir.listFiles { f -> f.isFile && f.name.startsWith("$packId.tr.") && f.name.endsWith(".json") }
            .orEmpty()
        if (sidecars.isEmpty()) return pack.copy(meta = meta, file = file, enabled = enabled)
        val overlays = HashMap<String, MutableMap<String, VocabTranslation>>()
        for (sidecar in sidecars.sortedBy { it.name }) {
            val code = sidecar.name.removePrefix("$packId.tr.").removeSuffix(".json")
            val table = runCatching {
                json.decodeFromString<Map<String, VocabTranslation>>(sidecar.readText())
            }.getOrNull() ?: continue
            for ((word, translation) in table) {
                overlays.getOrPut(word) { HashMap() }[code] = translation
            }
        }
        if (overlays.isEmpty()) return pack.copy(meta = meta, file = file, enabled = enabled)
        val words = pack.words.map { word ->
            val extra = overlays[word.word] ?: return@map word
            word.copy(translations = word.translations + extra)
        }
        return pack.copy(meta = meta, words = words, file = file, enabled = enabled)
    }

    sealed interface ImportResult {
        data class Imported(val file: File, val wordCount: Int) : ImportResult
        data object TooLarge : ImportResult
        data object NotAPack : ImportResult
        data object Empty : ImportResult
    }

    /** What [read] made of a file, before [save] gives it a language. */
    sealed interface ReadResult {
        /**
         * [pack] came out of the file called [displayName]: a pack of ours
         * with [packFile], or cards turned into one. [stated] is what the
         * file says about its language, as locale tags or language names.
         */
        data class Read(
            val pack: VocabPack,
            val displayName: String,
            val packFile: Boolean,
            val stated: Set<String> = emptySet(),
        ) : ReadResult {
            /** The catalogue pack this is a download of, whose language is the catalogue's. */
            val catalogEntry: VocabCatalogEntry?
                get() = if (packFile) VocabCatalog.byId(baseName(displayName)) else null
        }

        data class Failed(val why: ImportResult) : ReadResult
    }

    /** [read] and [save] in one, for a caller that knows the language: a repository's entry names it. */
    fun import(filesDir: File, langId: String, displayName: String, stream: InputStream): ImportResult =
        when (val read = read(filesDir, displayName, stream)) {
            is ReadResult.Read -> save(filesDir, langId, read)
            is ReadResult.Failed -> read.why
        }

    /**
     * Reads the pack or the cards in [stream], saving nothing yet.
     *
     * Takes a `.wmvocab.json` (plain or gzipped), an Anki deck or collection
     * (`.apkg`, `.colpkg`, told apart by the zip header rather than the
     * name) or term/definition text — Quizlet's export, Anki's plain-text
     * notes, a CSV or TSV — read by [FlashcardImport].
     *
     * The size cap is enforced as the bytes come: a document provider may
     * report an unknown size and a URL may lie about one, but neither can
     * push more through this.
     */
    fun read(filesDir: File, displayName: String, stream: InputStream): ReadResult {
        val input = java.io.BufferedInputStream(stream)
        input.mark(4)
        val head = ByteArray(4)
        val headLength = input.read(head)
        input.reset()
        val read = if (headLength == 4 && AnkiPackage.isZip(head)) {
            readAnki(filesDir, displayName, input)
        } else {
            readBytes(displayName, input)
        }
        return if (read is ReadResult.Read && read.pack.words.isEmpty()) ReadResult.Failed(ImportResult.Empty) else read
    }

    private fun readBytes(displayName: String, input: InputStream): ReadResult {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            if (out.size() + count > VocabPackFile.MAX_BYTES) return ReadResult.Failed(ImportResult.TooLarge)
            out.write(buffer, 0, count)
        }
        val bytes = out.toByteArray()
        runCatching { VocabPackFile.decode(bytes.inputStream()) }.getOrNull()?.let {
            return ReadResult.Read(it, displayName, packFile = true, stated = setOf(it.meta.langId))
        }
        val cards = runCatching { FlashcardImport.readText(bytes.toString(Charsets.UTF_8), displayName) }.getOrNull()
            ?.takeIf { it.cards.isNotEmpty() }
            ?: return ReadResult.Failed(ImportResult.NotAPack)
        val pack = FlashcardImport.toPack(cards.cards, packName(displayName, null))
        return ReadResult.Read(pack, displayName, packFile = false, stated = setOfNotNull(cards.termColumn))
    }

    private fun readAnki(filesDir: File, displayName: String, input: InputStream): ReadResult {
        val scratch = File(root(filesDir).apply { mkdirs() }, "import-${System.nanoTime()}.anki$PART_SUFFIX")
        val deck = try {
            AnkiPackage.read(input, scratch)
        } catch (_: AnkiPackage.TooLargeException) {
            return ReadResult.Failed(ImportResult.TooLarge)
        } catch (_: Exception) {
            null
        } ?: return ReadResult.Failed(ImportResult.NotAPack)
        val cards = FlashcardImport.cardsFromAnki(deck.notes, deck.fieldNames)
        return ReadResult.Read(
            FlashcardImport.toPack(cards, packName(displayName, deck.name)),
            displayName,
            packFile = false,
            stated = FlashcardImport.statedLanguages(deck.notes, deck.fieldNames, deck.templates),
        )
    }

    /** The file's own name unless it is a generic export name, then the deck's, then a default. */
    private fun packName(displayName: String, deckName: String?): String =
        FlashcardImport.nameFromFile(displayName) ?: deckName ?: "Flashcards"

    /**
     * Saves what [read] read as a pack in [langId], named after its file.
     *
     * The pack says [langId] inside as well, whatever its file said, so the
     * folder it is in, the voice that reads it and an export of it agree. Its
     * own id is not trusted for the file name — two imports of the same pack
     * would otherwise overwrite each other.
     */
    fun save(filesDir: File, langId: String, read: ReadResult.Read): ImportResult {
        if (!isLanguageId(langId)) return ImportResult.NotAPack
        val dir = languageDir(filesDir, langId).apply { mkdirs() }
        val target = uniqueFile(filesDir, dir, read.displayName)
        val part = File(dir, target.name + PART_SUFFIX)
        // Encoded inflated and with the file's id set to its name, so every
        // later reader does one parse and the id on disk matches the id inside.
        val pack = read.pack.copy(meta = read.pack.meta.copy(id = packIdOf(target), langId = langId))
        part.writeText(VocabPackFile.encode(pack, appVersion = 0, appVersionName = ""))
        if (!part.renameTo(target)) {
            part.delete()
            return ImportResult.NotAPack
        }
        return ImportResult.Imported(target, pack.words.size)
    }

    /**
     * Whether [langId] can name a language's folder. It can come out of a
     * file someone was sent, so it must not be a path.
     */
    private fun isLanguageId(langId: String): Boolean =
        langId.length <= MAX_LANGUAGE_ID && LANGUAGE_ID.matches(langId)

    private val LANGUAGE_ID = Regex("[A-Za-z0-9]+([_-][A-Za-z0-9]+)*")

    /** Well over the longest id a language in the app has. */
    private const val MAX_LANGUAGE_ID = 40

    enum class LanguageChange {
        DONE,

        /** The language already has a pack with this one's id. */
        TAKEN,
        FAILED,
    }

    /**
     * Makes the imported pack at [file] one in [langId]: what it says inside,
     * and the folder it is in. Its id, its name, whether it is on and its
     * sidecars stay, and the learning record is kept by word, so nothing
     * learnt is lost. Not for a catalogue pack, whose language is the
     * catalogue's, nor one an add-on installed: the add-on's record is the
     * file's path, and its next update brings back the repository's language.
     *
     * The new file is whole before the old one goes.
     */
    fun setLanguage(filesDir: File, file: File, langId: String, appVersion: Int, appVersionName: String): LanguageChange {
        if (!isLanguageId(langId) || isCatalogPack(file)) return LanguageChange.FAILED
        val from = file.parentFile ?: return LanguageChange.FAILED
        // Not loadFile, which would write the sidecars' translations into it.
        val pack = runCatching { file.inputStream().use { VocabPackFile.decode(it) } }.getOrNull()
            ?: return LanguageChange.FAILED
        val packId = packIdOf(file)
        val dir = languageDir(filesDir, langId)
        val moves = dir.absoluteFile != from.absoluteFile
        if (moves && files(filesDir, langId).any { packIdOf(it) == packId }) return LanguageChange.TAKEN
        dir.mkdirs()
        val target = File(dir, file.name)
        val part = File(dir, file.name + PART_SUFFIX)
        val written = runCatching {
            part.writeText(VocabPackFile.encode(pack.copy(meta = pack.meta.copy(langId = langId)), appVersion, appVersionName))
            part.renameTo(target)
        }.getOrDefault(false)
        if (!written) {
            part.delete()
            return LanguageChange.FAILED
        }
        if (moves) {
            if (!file.delete()) {
                target.delete()
                return LanguageChange.FAILED
            }
            from.listFiles { f -> f.isFile && f.name.startsWith("$packId.tr.") }
                ?.forEach { it.renameTo(File(dir, it.name)) }
        }
        return LanguageChange.DONE
    }

    /**
     * Writes [pack] under its own id, replacing what was there: the way a
     * user-made list is created and every later edit is saved. Goes through
     * a `.part` file and a rename so a crash mid-write leaves the old pack.
     *
     * A language or id that can't be a name is replaced rather than refused,
     * so what the user made is kept: by English, and by the id of the pack's
     * file or else a free one, as any other could be a different pack's.
     */
    fun write(filesDir: File, pack: VocabPack, appVersion: Int, appVersionName: String): File {
        val langId = pack.langId.takeIf(::isSafeName) ?: VocabImportLanguage.DEFAULT
        val dir = languageDir(filesDir, langId).apply { mkdirs() }
        val existing = pack.file?.takeIf { it.parentFile == dir }
        val enabled = existing?.let { isEnabled(it) } ?: pack.enabled
        val id = pack.id.takeIf(::isSafeName)
            ?: existing?.let(::packIdOf)?.takeIf(::isSafeName)
            ?: packIdOf(uniqueFile(filesDir, dir, pack.name))
        val base = packFile(filesDir, langId, id)
        val target = if (enabled) base else File(dir, base.name + DISABLED_SUFFIX)
        val part = File(dir, base.name + PART_SUFFIX)
        val named = pack.copy(meta = pack.meta.copy(id = id, langId = langId))
        part.writeText(VocabPackFile.encode(named, appVersion, appVersionName))
        if (existing != null && existing != target) existing.delete()
        target.delete()
        if (!part.renameTo(target)) {
            part.delete()
            return existing ?: target
        }
        return target
    }

    /** Deletes the pack and its sidecars; the progress for its words stays. */
    fun remove(file: File): Boolean {
        val packId = packIdOf(file)
        file.parentFile
            ?.listFiles { f -> f.isFile && f.name.startsWith("$packId.tr.") }
            ?.forEach { it.delete() }
        return file.delete()
    }

    /** Copies the pack's bytes out, for a share or a CreateDocument export. */
    fun export(file: File, out: OutputStream) {
        file.inputStream().use { it.copyTo(out) }
    }

    /**
     * A number that changes whenever any pack or sidecar file does — the
     * keyboard compares it to decide whether to rebuild [VocabIndex] after
     * the settings app downloaded, imported, edited or removed something.
     */
    fun stateToken(filesDir: File): Int {
        var hash = 0
        val languages = root(filesDir).listFiles { f -> f.isDirectory }?.sortedBy { it.name }.orEmpty()
        for (dir in languages) {
            val files = dir.listFiles { f -> f.isFile && !f.name.endsWith(PART_SUFFIX) }?.sortedBy { it.name }.orEmpty()
            for (file in files) {
                hash = hash * 31 + file.name.hashCode()
                hash = hash * 31 + file.length().toInt()
                hash = hash * 31 + file.lastModified().toInt()
            }
        }
        return hash
    }

    fun newUserPack(name: String, langId: String, nowMillis: Long = System.currentTimeMillis()): VocabPackMeta =
        VocabPackMeta(
            id = "$USER_PREFIX$nowMillis",
            name = name.trim().take(MAX_NAME_LENGTH).ifEmpty { "Vocabulary" },
            langId = langId,
            userCreated = true,
        )

    /**
     * The "My words" list, made on first use: the one in [langId], else the
     * one there is. Every one has the same id, which is how its screen finds
     * it, so a word in another language joins the list rather than starting a
     * second one that can't be opened.
     */
    fun myWords(filesDir: File, langId: String, name: String): VocabPack {
        return myWordsFile(filesDir, langId)?.let { loadFile(it) }
            ?: VocabPack(
                meta = VocabPackMeta(id = MY_WORDS_ID, name = name, langId = langId, userCreated = true),
                words = emptyList(),
            )
    }

    private fun myWordsFile(filesDir: File, langId: String): File? =
        (listOf(langId) + languages(filesDir))
            .firstNotNullOfOrNull { lang -> files(filesDir, lang).firstOrNull { packIdOf(it) == MY_WORDS_ID } }

    /**
     * Adds [word] to the "My words" list, creating the list if needed.
     * Returns false when the word was already there. A [langId] that isn't
     * one, which an imported dictionary can have, is taken as English, so
     * the word is still kept.
     */
    fun addToMyWords(
        filesDir: File,
        langId: String,
        word: VocabWord,
        listName: String,
        appVersion: Int,
        appVersionName: String,
    ): Boolean {
        val language = langId.takeIf(::isLanguageId) ?: VocabImportLanguage.DEFAULT
        val pack = myWords(filesDir, language, listName)
        if (pack.words.any { it.word == word.word }) return false
        write(filesDir, pack.copy(words = pack.words + word.copy(triggers = word.triggers)), appVersion, appVersionName)
        return true
    }

    /** Whether "My words" already holds [lemma]. */
    fun isInMyWords(filesDir: File, langId: String, lemma: String): Boolean {
        val file = myWordsFile(filesDir, langId) ?: return false
        return loadFile(file)?.words?.any { it.word == lemma } == true
    }

    private const val MAX_NAME_LENGTH = 60

    /**
     * Picked names arrive straight from the document provider or a URL's last
     * path segment, so strip anything that could climb out of the language
     * folder.
     */
    private fun baseName(displayName: String): String =
        displayName
            .substringAfterLast('/')
            .replace(Regex("""\.(apkg|colpkg|csv|tsv|txt)$""", RegexOption.IGNORE_CASE), "")
            .removeSuffix(".gz")
            .removeSuffix(".json")
            .removeSuffix(".wmvocab")
            .replace(Regex("[^A-Za-z0-9 _-]"), "_")
            .trim()
            .take(48)
            .ifEmpty { "vocabulary" }

    /**
     * A file in [dir] for [displayName], a numeric suffix settling a clash. A
     * name in use in any language counts, as screens look a pack up by its id
     * alone and its language can change ([setLanguage]).
     */
    private fun uniqueFile(filesDir: File, dir: File, displayName: String): File {
        val base = baseName(displayName)
        val taken = languages(filesDir).flatMapTo(HashSet()) { lang -> files(filesDir, lang).map { packIdOf(it) } }
        var id = base
        var n = 2
        while (id in taken) id = "$base (${n++})"
        return File(dir, "$id.${VocabPackFile.FILE_EXTENSION}")
    }
}
