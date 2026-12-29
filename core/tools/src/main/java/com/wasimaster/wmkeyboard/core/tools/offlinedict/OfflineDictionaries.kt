package com.wasimaster.wmkeyboard.core.tools.offlinedict

import com.wasimaster.wmkeyboard.core.endpoints.ServiceEndpoints
import com.wasimaster.wmkeyboard.core.endpoints.ServiceRepo
import com.wasimaster.wmkeyboard.core.tools.DictDefinition
import com.wasimaster.wmkeyboard.core.tools.DictEntry
import com.wasimaster.wmkeyboard.core.tools.DictMeaning
import java.io.BufferedInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.Locale
import java.util.zip.GZIPInputStream

/**
 * One offline dictionary the data repository publishes, under
 * `dictionary/<langId>/<id>.wmdict.gz`. Counts and sizes are display and
 * progress hints, not checksums: the file's own header is what an install
 * checks.
 */
data class OfflineDictionaryPack(
    val id: String,
    val name: String,
    val langId: String,
    val headwords: Int,
    /** Compressed size: the progress denominator. */
    val approxGzBytes: Long,
    val license: String,
    /**
     * The `source` line the current build of the pack carries in its header,
     * or null to not check. An installed copy with another one is an older
     * build, which settings offers to replace.
     */
    val source: String? = null,
) {
    /** The name it is published under, which is also how an import recognises it. */
    val fileName: String get() = "$id.wmdict.gz"

    val url: String get() = ServiceEndpoints.repo(ServiceRepo.DATA).rawUrl("dictionary/$langId/$fileName")
}

/** The packs `scripts/build_dictionary_packs.py` builds. */
object OfflineDictionaryCatalog {

    /**
     * Every English entry but proper nouns, phrases and compounds included
     * (#1085). Its first build held only the common single words: 64,778 of
     * them, 5 MB.
     */
    val WIKTIONARY = OfflineDictionaryPack(
        "wiktionary", "Wiktionary (offline)", "en", 608_612, 24_120_479L, "CC BY-SA 4.0, GFDL",
        source = "kaikki-English.jsonl.gz sha256:7b7b0c560f971883",
    )

    val OEWN = OfflineDictionaryPack(
        "oewn", "Open English WordNet", "en", 78_928, 5_027_668L, "CC BY 4.0",
    )

    /**
     * Bengali words with their English meanings (Telegram group): English
     * Wiktionary's Bengali entries, inflected forms pointing at their entry.
     */
    val BENGALI_WIKTIONARY = OfflineDictionaryPack(
        "bn_wiktionary", "Bengali–English Wiktionary (offline)", "bn", 7_481, 494_548L, "CC BY-SA 4.0, GFDL",
    )

    /**
     * Other languages' words with their English meanings (#1085), one download
     * each: English Wiktionary's entries for the language. The source that
     * reads them asks whichever are on the device.
     */
    val ENGLISH_MEANINGS: List<OfflineDictionaryPack> = listOf(
        language("sq", "Albanian", 9_562, 411_287L),
        language("ar", "Arabic", 16_933, 890_656L),
        language("eu", "Basque", 3_925, 123_283L),
        language("bg", "Bulgarian", 16_443, 1_004_214L),
        language("ca", "Catalan", 25_542, 1_340_396L),
        language("cs", "Czech", 33_085, 1_154_466L),
        language("da", "Danish", 20_410, 842_591L),
        language("nl", "Dutch", 48_830, 2_246_816L),
        language("et", "Estonian", 6_120, 290_317L),
        language("fi", "Finnish", 153_557, 5_413_419L),
        language("fr", "French", 62_998, 2_803_478L),
        language("gl", "Galician", 16_589, 1_222_542L),
        language("de", "German", 75_065, 4_012_187L),
        language("el", "Greek", 25_056, 1_487_536L),
        language("he", "Hebrew", 9_147, 530_656L),
        language("hu", "Hungarian", 31_726, 1_604_207L),
        language("is", "Icelandic", 15_217, 663_405L),
        language("it", "Italian", 125_224, 4_417_343L),
        language("lv", "Latvian", 14_504, 933_965L),
        language("lt", "Lithuanian", 6_512, 327_173L),
        language("fa", "Persian", 10_359, 571_236L),
        language("pl", "Polish", 61_905, 3_104_337L),
        language("pt", "Portuguese", 53_074, 3_153_170L),
        language("ro", "Romanian", 65_340, 1_556_540L),
        language("ru", "Russian", 46_823, 2_233_215L),
        language("sk", "Slovak", 7_420, 311_940L),
        language("sl", "Slovene", 3_897, 131_752L),
        language("es", "Spanish", 82_312, 4_402_899L),
        language("sv", "Swedish", 50_557, 2_656_296L),
        language("tr", "Turkish", 16_940, 788_915L),
        language("uk", "Ukrainian", 24_649, 1_089_187L),
    )

    private fun language(langId: String, name: String, headwords: Int, gzBytes: Long) = OfflineDictionaryPack(
        "${langId}_wiktionary", "$name–English Wiktionary (offline)", langId, headwords, gzBytes, "CC BY-SA 4.0, GFDL",
    )

    /**
     * Definitions in the language itself (#1085): the language's own edition
     * of Wiktionary, so German words are explained in German. Named in the
     * language, the way its edition names itself.
     */
    val NATIVE: List<OfflineDictionaryPack> = listOf(
        native("zh", "中文", 53_213, 2_548_757L, "kaikki-zhwiktionary.jsonl.gz sha256:600f8dd8050369d6"),
        native("cs", "čeština", 40_612, 2_073_435L, "kaikki-cswiktionary.jsonl.gz sha256:e0087651ae40f982"),
        native("nl", "Nederlands", 163_709, 10_669_043L, "kaikki-nlwiktionary.jsonl.gz sha256:1657c961242ca63c"),
        native("fr", "français", 235_491, 18_214_171L, "kaikki-frwiktionary.jsonl.gz sha256:33c7b73bc11d2533"),
        native("de", "Deutsch", 151_568, 13_520_969L, "kaikki-dewiktionary.jsonl.gz sha256:3405adc801ae6840"),
        native("el", "Ελληνικά", 397_804, 9_265_599L, "kaikki-elwiktionary.jsonl.gz sha256:80c83cbfb0701a4c"),
        native("id", "Bahasa Indonesia", 38_963, 946_750L, "kaikki-idwiktionary.jsonl.gz sha256:c8133eeb262b48cb"),
        native("it", "italiano", 55_830, 3_627_056L, "kaikki-itwiktionary.jsonl.gz sha256:075c981ca609a66d"),
        native("ja", "日本語", 107_998, 4_874_826L, "kaikki-jawiktionary.jsonl.gz sha256:728782429f82dcb5"),
        native("ko", "한국어", 75_321, 2_479_966L, "kaikki-kowiktionary.jsonl.gz sha256:09d515e5f601058d"),
        native("ku", "Kurdî", 212_791, 4_200_045L, "kaikki-kuwiktionary.jsonl.gz sha256:698523dde054d0ba"),
        native("ms", "Bahasa Melayu", 8_172, 272_945L, "kaikki-mswiktionary.jsonl.gz sha256:1f983559a1cd7cd6"),
        native("pl", "polski", 90_373, 4_419_285L, "kaikki-plwiktionary.jsonl.gz sha256:30fda85e7309d8c3"),
        native("pt", "português", 71_231, 4_145_910L, "kaikki-ptwiktionary.jsonl.gz sha256:0990ec2517efca42"),
        native("ru", "русский", 398_551, 16_582_090L, "kaikki-ruwiktionary.jsonl.gz sha256:98bebfb8013064d2"),
        native("es", "español", 96_362, 6_280_370L, "kaikki-eswiktionary.jsonl.gz sha256:206001cbdfc783cf"),
        native("th", "ไทย", 18_799, 1_217_310L, "kaikki-thwiktionary.jsonl.gz sha256:2b1b114094f05558"),
        native("tr", "Türkçe", 133_766, 3_338_412L, "kaikki-trwiktionary.jsonl.gz sha256:8404795fcb0e7a67"),
        native("vi", "Tiếng Việt", 30_987, 1_715_351L, "kaikki-viwiktionary.jsonl.gz sha256:1f0abd21982660b5"),
    )

    private fun native(langId: String, ownName: String, headwords: Int, gzBytes: Long, source: String) = OfflineDictionaryPack(
        "${langId}_native", "$ownName Wiktionary (offline)", langId, headwords, gzBytes, "CC BY-SA 4.0, GFDL",
        source = source,
    )

    /** Every pack the language source asks: English meanings, then the languages' own definitions. */
    val LANGUAGES: List<OfflineDictionaryPack> = ENGLISH_MEANINGS + NATIVE

    val entries: List<OfflineDictionaryPack> = listOf(WIKTIONARY, OEWN, BENGALI_WIKTIONARY) + LANGUAGES

    fun byId(id: String): OfflineDictionaryPack? = entries.firstOrNull { it.id == id }
}

/**
 * The offline dictionaries on the device (#665): what lets the Dictionary
 * tool define an ordinary word with no network, where the vocabulary packs
 * know only their study lists.
 *
 * Each pack lives inflated in `filesDir/dictionaries/<id>.wmdict`, and a
 * look-up binary-searches it in place ([WmDictFile]). The keyboard and the
 * settings app share one process, so the application [attach]es the folder
 * once at start-up, as the GIF packs do; a look-up before that, or before
 * the device is unlocked, finds nothing.
 */
object OfflineDictionaries {

    const val DIR_NAME = "dictionaries"
    private const val EXTENSION = ".wmdict"
    private const val PART_SUFFIX = ".part"

    /** Far above the largest pack (Wiktionary, about 73 MB inflated); a file past it is not one of ours. */
    private const val MAX_INFLATED_BYTES = 160L * 1024 * 1024

    @Volatile
    private var dir: File? = null

    fun attach(filesDir: File) {
        dir = File(filesDir, DIR_NAME)
    }

    fun file(filesDir: File, id: String): File = File(File(filesDir, DIR_NAME), id + EXTENSION)

    fun isInstalled(filesDir: File, id: String): Boolean = file(filesDir, id).isFile

    /** Whether [name] is a published pack's name, gzipped or not. */
    fun recognises(name: String): Boolean = name.endsWith("$EXTENSION.gz") || name.endsWith(EXTENSION)

    fun delete(filesDir: File, id: String) {
        file(filesDir, id).delete()
    }

    /**
     * Whether the copy of [pack] on the device is an older build than the
     * one published: its header's `source` is not [OfflineDictionaryPack.source].
     * Reads only the header.
     */
    fun isOutdated(filesDir: File, pack: OfflineDictionaryPack): Boolean {
        val expected = pack.source ?: return false
        val installed = runCatching { WmDictFile.open(file(filesDir, pack.id))?.use { it.header["source"] } }.getOrNull()
            ?: return false
        return installed != expected
    }

    /**
     * [packId]'s entries for [word], empty when the pack is not installed or
     * does not know the word. An inflection the pack lists ("mice") and one
     * the English rules undo ("houses", "running") both find their lemma.
     */
    fun lookup(packId: String, word: String): List<DictEntry> {
        val folder = dir ?: return emptyList()
        val file = File(folder, packId + EXTENSION)
        if (!file.isFile) return emptyList()
        val dict = runCatching { WmDictFile.open(file) }.getOrNull() ?: return emptyList()
        // A dict.cc pack made on the phone is in no catalogue; its header says whose words it holds.
        val langId = OfflineDictionaryCatalog.byId(packId)?.langId ?: dict.header["lang"].orEmpty()
        val english = langId == "en"
        // The source that reads the language packs is named for Wiktionary,
        // which wrote none of a dict.cc list: its entries name the list.
        val origin = if (packId.startsWith(DictCc.ID_PREFIX)) dict.header["name"] ?: "dict.cc" else ""
        // Whose word it is goes on the entry (#1085): the card names it, and
        // the speaker reads it in that language rather than in English.
        return dict.use { lookup(it, word, englishRules = english) }.map { it.copy(language = langId, origin = origin) }
    }

    /**
     * [word] in every language pack on the device (#1085). The same spelling
     * can be a word in several ("hand"), and an entry does not say whose it is,
     * so when more than one answers each part of speech names its language.
     *
     * With [credit] every entry names its pack as its origin, for entries put
     * after another source's, which would be credited for them.
     */
    fun lookupLanguages(word: String, credit: Boolean = false): List<DictEntry> {
        val packs = OfflineDictionaryCatalog.LANGUAGES.map { it.id to it.langId } + userPacks()
        val answers = packs.mapNotNull { (id, langId) ->
            lookup(id, word).takeIf { it.isNotEmpty() }?.let { Triple(id, langId, it) }
        }
        fun packName(id: String) = OfflineDictionaryCatalog.byId(id)?.name.orEmpty()
        if (answers.size <= 1) {
            val (id, _, entries) = answers.firstOrNull() ?: return emptyList()
            return if (credit) entries.map { it.copy(origin = it.origin.ifEmpty { packName(id) }) } else entries
        }
        // The card credits the entries' own origins in place of the source as
        // soon as one has any, so beside a dict.cc list each pack names itself.
        val named = credit || answers.any { (id) -> id.startsWith(DictCc.ID_PREFIX) }
        return answers.flatMap { (id, langId, entries) ->
            val locale = Locale.forLanguageTag(langId)
            // The same language can answer twice: in English, and in its own
            // words, or from a dict.cc list; each says which it is.
            val language = when {
                id.endsWith(NATIVE_SUFFIX) -> locale.getDisplayLanguage(locale).replaceFirstChar { it.titlecase(locale) }
                id.startsWith(DictCc.ID_PREFIX) -> "dict.cc"
                else -> locale.displayLanguage
            }
            val name = if (named) packName(id) else ""
            entries.map { entry ->
                entry.copy(
                    meanings = entry.meanings.map { it.copy(partOfSpeech = "$language: ${it.partOfSpeech}") },
                    origin = entry.origin.ifEmpty { name },
                )
            }
        }
    }

    /** The dict.cc lists made on this phone (#1085): id and the language of their headwords' first side. */
    fun userPacks(): List<Pair<String, String>> {
        val folder = dir ?: return emptyList()
        return userPackFiles(folder).mapNotNull { file ->
            val lang = runCatching { WmDictFile.open(file)?.use { it.header["lang"] } }.getOrNull() ?: return@mapNotNull null
            file.name.removeSuffix(EXTENSION) to lang
        }
    }

    /** The dict.cc packs in [folder], by file. */
    fun userPackFiles(folder: File): List<File> =
        folder.listFiles { f -> f.isFile && f.name.startsWith(DictCc.ID_PREFIX) && f.name.endsWith(EXTENSION) }
            ?.sortedBy { it.name }.orEmpty()

    private const val NATIVE_SUFFIX = "_native"

    /**
     * Headwords that start with [prefix] in the packs on the device, for the
     * search box's suggestions (#1085): the English ones first, then the
     * language packs. Phrases and idioms are headwords of their own in the
     * Wiktionary pack, so "take o" offers "take off", "take on", "take out".
     * Shortest first within a pack, at most [limit] in all.
     */
    fun complete(prefix: String, limit: Int = 8): List<String> {
        val key = normalize(prefix)
        if (key.length < MIN_COMPLETION_PREFIX) return emptyList()
        val folder = dir ?: return emptyList()
        val packs = (
            listOf(OfflineDictionaryCatalog.WIKTIONARY, OfflineDictionaryCatalog.OEWN) +
                OfflineDictionaryCatalog.LANGUAGES + OfflineDictionaryCatalog.BENGALI_WIKTIONARY
            ).map { it.id } + userPackFiles(folder).map { it.name.removeSuffix(EXTENSION) }
        val out = LinkedHashMap<String, String>()
        for (id in packs) {
            if (out.size >= limit) break
            val file = File(folder, id + EXTENSION)
            if (!file.isFile) continue
            val words = runCatching { WmDictFile.open(file)?.use { it.complete(key, COMPLETION_SCAN) } }.getOrNull().orEmpty()
            for (word in completionOrder(words, key)) {
                if (out.size >= limit) break
                out.putIfAbsent(word.lowercase(Locale.ROOT), word)
            }
        }
        return out.values.toList()
    }

    /**
     * [words] in the order the suggestions show them: the word typed itself,
     * then fewer words before more, shorter before longer, the file's order
     * breaking ties.
     */
    internal fun completionOrder(words: List<String>, key: String): List<String> =
        words.withIndex()
            .sortedWith(
                compareBy<IndexedValue<String>>(
                    { if (it.value.lowercase(Locale.ROOT) == key) 0 else 1 },
                    { it.value.count { c -> c == ' ' } },
                    { it.value.length },
                    { it.index },
                ),
            )
            .map { it.value }

    /** How a typed word becomes a key: trimmed, curly apostrophes straightened, runs of spaces one, lower case. */
    internal fun normalize(word: String): String =
        word.trim().replace('’', '\'').replace(WHITESPACE, " ").lowercase(Locale.ROOT)

    private val WHITESPACE = Regex("\\s+")

    /** Letters typed before the search box suggests anything: one letter would list half a pack. */
    private const val MIN_COMPLETION_PREFIX = 2

    /** Lines read past the prefix's first per pack, for [complete] to choose from. */
    private const val COMPLETION_SCAN = 120

    /** The look-up itself, on an open file: for [lookup] and the tests. */
    internal fun lookup(dict: WmDictFile, word: String, englishRules: Boolean = true): List<DictEntry> {
        val key = normalize(word)
        if (key.isEmpty()) return emptyList()
        val lines = dict.find(key)
        lines.entries().takeIf { it.isNotEmpty() }?.let { return it.map(::toDictEntry) }
        val targets = lines.filterIsInstance<WmDictFile.Redirect>().flatMap { it.targets }.distinct()
        for (target in targets) {
            val found = dict.find(target.lowercase(Locale.ROOT)).entries()
            if (found.isNotEmpty()) return found.map(::toDictEntry)
        }
        // A compound written another way than the pack writes it (#1085):
        // Wiktionary has "antibacterial", not "anti-bacterial", and "faux pas"
        // with a space, not "faux-pas".
        for (variant in spellingVariants(key)) {
            val found = dict.find(variant).entries()
            if (found.isNotEmpty()) return found.map(::toDictEntry)
        }
        if (!englishRules) return emptyList()
        for (candidate in EnglishLemmas.candidates(key)) {
            val found = dict.find(candidate).entries()
            if (found.isNotEmpty()) return found.map(::toDictEntry)
        }
        // A phrase whose first word is inflected (#1085): "taking off" and
        // "took off" are under "take off". The first word's own redirects
        // (took → take), then the rules (taking → take).
        val space = key.indexOf(' ')
        if (space > 0) {
            val head = key.substring(0, space)
            val rest = key.substring(space)
            val heads = dict.find(head).filterIsInstance<WmDictFile.Redirect>().flatMap { it.targets }
                .map { it.lowercase(Locale.ROOT) } + EnglishLemmas.candidates(head)
            for (lemma in heads.distinct()) {
                val found = dict.find(lemma + rest).entries()
                if (found.isNotEmpty()) return found.map(::toDictEntry)
            }
        }
        return emptyList()
    }

    private fun List<WmDictFile.Line>.entries(): List<WmDictFile.Entry> = filterIsInstance<WmDictFile.Entry>()

    /**
     * [key]'s parts joined up, hyphened and spaced, other than [key] itself:
     * "anti-bacterial" is also "antibacterial" and "anti bacterial". Empty
     * for a key of one part, "anti-" included.
     */
    internal fun spellingVariants(key: String): List<String> {
        if ('-' !in key && ' ' !in key) return emptyList()
        val parts = key.split('-', ' ').filter { it.isNotEmpty() }
        if (parts.size < 2) return emptyList()
        return listOf(parts.joinToString(""), parts.joinToString("-"), parts.joinToString(" "))
            .distinct()
            .filter { it != key }
    }

    /** A line as the panel's entry: its senses grouped by part of speech, in the file's order. */
    internal fun toDictEntry(entry: WmDictFile.Entry): DictEntry {
        val byPos = LinkedHashMap<String, MutableList<WmDictFile.Sense>>()
        for (sense in entry.senses) byPos.getOrPut(sense.pos) { ArrayList() } += sense
        return DictEntry(
            word = entry.word,
            phonetic = entry.ipa.takeIf { it.isNotEmpty() }?.let { if (it.startsWith("/") || it.startsWith("[")) it else "/$it/" }.orEmpty(),
            audioUrl = null,
            meanings = byPos.map { (pos, senses) ->
                DictMeaning(
                    partOfSpeech = pos,
                    definitions = senses.map {
                        DictDefinition(it.definition, it.example.takeIf { e -> e.isNotEmpty() }, it.synonyms)
                    },
                    synonyms = emptyList(),
                    antonyms = senses.flatMap { it.antonyms }.distinct(),
                )
            },
        )
    }

    /** What an install put in place. */
    data class Installed(val pack: OfflineDictionaryPack, val sizeBytes: Long)

    class NotAPackException : IOException("not an offline dictionary")

    /**
     * Installs [source], a published pack gzipped or already inflated: the
     * import route, for a file fetched on another device.
     */
    fun install(filesDir: File, source: File): Installed =
        source.inputStream().use { install(filesDir, it, expectedId = null) }

    /**
     * Inflates [input] (gzip or plain, told apart by its first bytes) beside
     * its final place, checks the header names a pack this build knows (and
     * [expectedId], for a download), and only then moves it into place, so a
     * broken file never replaces a working one.
     */
    fun install(filesDir: File, input: InputStream, expectedId: String?, onBytes: (Long) -> Unit = {}): Installed {
        val folder = File(filesDir, DIR_NAME).apply { mkdirs() }
        // Its own name per install: a download and an import may run at once.
        val part = File.createTempFile("incoming", EXTENSION + PART_SUFFIX, folder)
        try {
            val buffered = BufferedInputStream(input, 64 * 1024)
            buffered.mark(2)
            val gzipped = buffered.read() == 0x1f && buffered.read() == 0x8b
            buffered.reset()
            val stream = if (gzipped) GZIPInputStream(buffered, 64 * 1024) else buffered
            part.outputStream().use { out ->
                val chunk = ByteArray(64 * 1024)
                var total = 0L
                while (true) {
                    val read = stream.read(chunk)
                    if (read < 0) break
                    total += read
                    if (total > MAX_INFLATED_BYTES) throw NotAPackException()
                    out.write(chunk, 0, read)
                    onBytes(total)
                }
            }
            val id = WmDictFile.open(part)?.use { it.id } ?: throw NotAPackException()
            val pack = OfflineDictionaryCatalog.byId(id) ?: throw NotAPackException()
            if (expectedId != null && id != expectedId) throw NotAPackException()
            val target = file(filesDir, id)
            target.delete()
            if (!part.renameTo(target)) throw IOException("could not move $target into place")
            return Installed(pack, target.length())
        } finally {
            part.delete()
        }
    }
}

/**
 * The lemmas an English word form could be, for a pack that lists only the
 * irregular forms: WordNet's detachment rules ("houses" → house, "cried" →
 * cry), plus the doubled consonant before -ing, -ed, -er and -est
 * ("running" → run, "bigger" → big). Every candidate is only a guess the
 * pack then confirms or not.
 */
internal object EnglishLemmas {

    private val RULES = listOf(
        "'s" to "", "s'" to "s",
        "ies" to "y", "ses" to "s", "xes" to "x", "zes" to "z", "ches" to "ch", "shes" to "sh",
        "men" to "man", "es" to "e", "es" to "", "s" to "",
        "ied" to "y", "ed" to "e", "ed" to "",
        "ing" to "e", "ing" to "",
        "iest" to "y", "ier" to "y", "est" to "e", "est" to "", "er" to "e", "er" to "",
        "ly" to "",
    )

    private val DOUBLED = listOf("ing", "ed", "er", "est")

    fun candidates(word: String): List<String> {
        val out = LinkedHashSet<String>()
        for ((suffix, replacement) in RULES) {
            if (word.length > suffix.length + 1 && word.endsWith(suffix)) {
                out += word.dropLast(suffix.length) + replacement
            }
        }
        for (suffix in DOUBLED) {
            if (!word.endsWith(suffix)) continue
            val stem = word.dropLast(suffix.length)
            if (stem.length >= 3 && stem[stem.length - 1] == stem[stem.length - 2] && stem.last() !in "aeiouls") {
                out += stem.dropLast(1)
            }
        }
        out.remove(word)
        return out.filter { it.length >= 2 }
    }
}
