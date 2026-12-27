package com.wasimaster.wmkeyboard.core.prediction

import com.wasimaster.wmkeyboard.core.transliteration.ArabicPhonetic
import com.wasimaster.wmkeyboard.core.transliteration.AssamesePhonetic
import com.wasimaster.wmkeyboard.core.transliteration.AssamesePhoneticIndex
import com.wasimaster.wmkeyboard.core.transliteration.AvroPhonetic
import com.wasimaster.wmkeyboard.core.transliteration.BengaliGraphemes
import com.wasimaster.wmkeyboard.core.transliteration.BengaliPhoneticIndex
import com.wasimaster.wmkeyboard.core.transliteration.BengaliRomanizer
import com.wasimaster.wmkeyboard.core.transliteration.BornoPhonetic
import com.wasimaster.wmkeyboard.core.transliteration.DevanagariRomanizer
import com.wasimaster.wmkeyboard.core.transliteration.DravidianRomanizer
import com.wasimaster.wmkeyboard.core.transliteration.GreekPhonetic
import com.wasimaster.wmkeyboard.core.transliteration.GreekPhoneticIndex
import com.wasimaster.wmkeyboard.core.transliteration.HindiPhonetic
import com.wasimaster.wmkeyboard.core.transliteration.HindiPhoneticIndex
import com.wasimaster.wmkeyboard.core.transliteration.IndicPhonetic
import com.wasimaster.wmkeyboard.core.transliteration.IndicPhoneticIndex
import com.wasimaster.wmkeyboard.core.transliteration.IndicProfile
import com.wasimaster.wmkeyboard.core.transliteration.IndicProfiles
import com.wasimaster.wmkeyboard.core.transliteration.MinorPhonetic
import com.wasimaster.wmkeyboard.core.transliteration.PersianPhonetic
import com.wasimaster.wmkeyboard.core.transliteration.PhoneticIndex
import com.wasimaster.wmkeyboard.core.transliteration.PhoneticTables
import com.wasimaster.wmkeyboard.core.transliteration.UrduPhonetic
import com.wasimaster.wmkeyboard.core.transliteration.UrduPhoneticIndex
import com.wasimaster.wmkeyboard.core.transliteration.UrduRomanizer
import java.text.Normalizer
import java.util.concurrent.ConcurrentHashMap

/**
 * Everything the prediction side needs to know about one phonetic input
 * method: a Latin grid whose text is another script, ranked against that
 * script's dictionary (Avro for Bengali).
 *
 * The composer says *which* scheme a layout types through
 * (`Composer.phoneticLanguage`); this says what that means — the rules, the
 * lenient index over the word list, and the curated spellings that outrank
 * both. Adding a language is one more entry here, not another branch in the
 * engine or the service.
 */
class PhoneticScheme(
    /** `LanguageDef.id` of the language typed, and of the word list it is ranked against. */
    val languageId: String,
    /** Id of the downloadable romanized word list a glide is decoded against. */
    val romanizedListId: String,
    /**
     * `spelling<TAB>native` assets under `assets/`, most trusted first — where
     * two disagree the earlier one leads ([SpellingMap.load]).
     */
    val spellingAssets: List<String>,
    /** The rules alone: one romanized word (or free text) in native script. */
    val transliterate: (String) -> String,
    /**
     * Every reading the rules think plausible, the literal one first. More than
     * one only where the rules are genuinely undecided and there may be no
     * dictionary to settle it.
     */
    val variants: (String) -> List<String>,
    /** The lenient index over `word to frequency` entries of the language's list. */
    val buildIndex: (List<Pair<String, Int>>) -> PhoneticIndex,
    /** Whether [Char] belongs to a word of the script — letters and signs, not digits or the danda. */
    val isNative: (Char) -> Boolean,
    /** The script's spelling variants folded to the one the word lists use, before [romanizeWord]. */
    val normalize: (String) -> String,
    /** The other direction: one native word as people would spell it in Latin letters. */
    val romanizeWord: (String) -> String,
    /**
     * Whether a spelling on the loanword list ([loanwordAssetCount]) is an
     * English word even when the bundled English list lacks it, as it does
     * `wifi` and `tiktok`. True of a list that holds English alone. Bangla's
     * also took in Avro's autodict, which is half Banglish, so it names its own.
     */
    val isEnglishLoanword: (String) -> Boolean = { true },
) {
    /**
     * How many of [spellingAssets], counted from the front, list another
     * language's words in this script (`en_bn.tsv`) rather than this language
     * romanized (`bn_rom.tsv`). What [SpellingMap.load] is told, so that
     * [SpellingMap.isLoanword] can tell the two apart.
     */
    val loanwordAssetCount: Int
        get() = spellingAssets.takeWhile { !it.substringAfterLast('/').startsWith(languageId) }.size
}

/** The phonetic schemes that ship, by language. */
object PhoneticSchemes {

    // For the code that only asks which language it has: a constant is copied
    // into the caller, so comparing with one builds no scheme.
    const val BENGALI_LANGUAGE = "bn"
    const val HINDI_LANGUAGE = "hi"

    /**
     * The languages [indic] and [minor] are built for, so that one that is in
     * neither (English, most of all) is told apart without setting up either
     * table: [IndicProfiles.all], [IndicProfiles.minor] and
     * [MinorPhonetic.languages], which PhoneticSchemesTest holds this to.
     */
    private const val TABLE_LANGUAGES = " mr gu pa or ta te kn ml ne sa " +
        "ahr awa bfy bgc bgq-Deva bhb bho bjj bns brx dhd doi gbm gdx gju-Deva gno hlb hne hoj kfq " +
        "knn kok kru ks-Deva lmn mag mai mjl mtr mup noe rkt-Deva rwr sck sd-Deva sjp swv vah wbr wry xnr " +
        "bpy brx-Beng ctg grt-Beng mni-Beng sat-Beng trp unr bhb-Gujr hlb-Orya kok-Knda lmn-Knda tcy gno-Telu lmn-Telu " +
        "bcc bft bgp bgq brh dcc doi-Arab gju hnd hno ks mve phr ps scl sd skr yi mn sat mni "

    /** The schemes of [TABLE_LANGUAGES] in use, one of each. */
    private val built = ConcurrentHashMap<String, PhoneticScheme>()

    /** The spellings of `en_bn.tsv` that are English and not on the bundled English list. */
    private val BENGALI_ENGLISH_LOANWORDS: Set<String> get() = setOf(
        "adapter", "adobe", "antivirus", "badminton", "biochemistry", "blogger", "bluetooth", "broadband",
        "browser", "calculator", "cashback", "clipboard", "dashboard", "desktop", "earphone", "gmail", "handset",
        "headphone", "keypad", "login", "logout", "microbiology", "microsoft", "motherboard", "multimedia",
        "notification", "offline", "photocopy", "photoshop", "playlist", "powerpoint", "processor", "reels",
        "router", "samsung", "simulator", "smartphone", "sms", "subscriber", "textile", "touchscreen", "tshirt",
        "usb", "webcam", "wifi", "wikipedia",
    )

    val BENGALI: PhoneticScheme by lazy {
        PhoneticScheme(
            languageId = BENGALI_LANGUAGE,
            romanizedListId = "bn_rom",
            spellingAssets = listOf("dictionaries/en_bn.tsv", "dictionaries/bn_rom.tsv"),
            transliterate = AvroPhonetic::transliterate,
            variants = { listOf(AvroPhonetic.transliterate(it)) },
            buildIndex = ::BengaliPhoneticIndex,
            isNative = BengaliGraphemes::isBengali,
            normalize = BengaliRomanizer::normalize,
            romanizeWord = BengaliRomanizer::romanizeWord,
            isEnglishLoanword = BENGALI_ENGLISH_LOANWORDS::contains,
        )
    }

    /** Bangla's list and index read through Borno Phonetic's rules: its literal reading, not Avro's. */
    val BENGALI_BORNO: PhoneticScheme by lazy {
        PhoneticScheme(
            languageId = BENGALI.languageId,
            romanizedListId = BENGALI.romanizedListId,
            spellingAssets = BENGALI.spellingAssets,
            transliterate = BornoPhonetic::transliterate,
            variants = { listOf(BornoPhonetic.transliterate(it)) },
            buildIndex = BENGALI.buildIndex,
            isNative = BENGALI.isNative,
            normalize = BENGALI.normalize,
            romanizeWord = BENGALI.romanizeWord,
            isEnglishLoanword = BENGALI.isEnglishLoanword,
        )
    }

    /**
     * Hindi has no bundled word list, so its index is built over whatever the
     * user downloaded or imported — and is empty until they have. That is why
     * its [PhoneticScheme.variants] carry more than one reading, and why its
     * spelling map is a vocabulary rather than a list of exceptions.
     */
    val HINDI: PhoneticScheme by lazy {
        PhoneticScheme(
            languageId = HINDI_LANGUAGE,
            romanizedListId = "hi_rom",
            spellingAssets = listOf("dictionaries/en_hi.tsv", "dictionaries/hi_rom.tsv"),
            transliterate = HindiPhonetic::transliterate,
            variants = HindiPhonetic::variants,
            buildIndex = ::HindiPhoneticIndex,
            isNative = DevanagariRomanizer::isDevanagari,
            normalize = DevanagariRomanizer::normalize,
            romanizeWord = DevanagariRomanizer::romanizeWord,
        )
    }

    /**
     * Urdu's word list is a download too, and a flat one — every word in it has
     * frequency 1 — so its spelling map carries more weight than either of the
     * others': it is the only thing that can rank one reading of a spelling
     * above another for the words people type most (see [UrduPhoneticIndex]).
     */
    val URDU: PhoneticScheme by lazy {
        PhoneticScheme(
            languageId = "ur",
            romanizedListId = "ur_rom",
            spellingAssets = listOf("dictionaries/en_ur.tsv", "dictionaries/ur_rom.tsv"),
            transliterate = UrduPhonetic::transliterate,
            variants = UrduPhonetic::variants,
            buildIndex = ::UrduPhoneticIndex,
            isNative = UrduRomanizer::isUrdu,
            normalize = UrduRomanizer::normalize,
            romanizeWord = UrduRomanizer::romanizeWord,
        )
    }

    /**
     * An [IndicPhonetic] language: its rules, the Hindi fold reached through
     * Devanagari ([IndicPhoneticIndex]) with the language's own romanization
     * habits rewritten first ([IndicProfiles.romanPrep]), and for the way back
     * the Hindi romanizer over the same Devanagari spelling, or for the four
     * Dravidian languages, which say the vowel Hindi drops, their own.
     */
    private fun indic(profile: IndicProfile): PhoneticScheme {
        val engine = IndicPhonetic(profile)
        val script = profile.script
        val id = profile.languageId
        return PhoneticScheme(
            languageId = id,
            romanizedListId = "${id}_rom",
            // Only the languages with rules of their own and chat spellings
            // to correct have curated spellings.
            spellingAssets = if (profile.curated) {
                listOf("dictionaries/en_$id.tsv", "dictionaries/${id}_rom.tsv")
            } else {
                emptyList()
            },
            transliterate = engine::transliterate,
            variants = engine::variants,
            buildIndex = { PhoneticTables.index(id, PhoneticTables.build(id, it)) },
            isNative = script::isNative,
            normalize = { Normalizer.normalize(it, Normalizer.Form.NFC) },
            romanizeWord = if (DravidianRomanizer.reads(script)) {
                { DravidianRomanizer.romanizeWord(script, it) }
            } else {
                { DevanagariRomanizer.romanizeWord(script.toDevanagari(it)) }
            },
        )
    }

    /** Assamese: Avro's rules with ৰ for র, and Bangla's index over the list in Bangla letters. */
    val ASSAMESE: PhoneticScheme by lazy {
        PhoneticScheme(
            languageId = "as",
            romanizedListId = "as_rom",
            spellingAssets = listOf("dictionaries/en_as.tsv", "dictionaries/as_rom.tsv"),
            transliterate = AssamesePhonetic::transliterate,
            variants = { listOf(AssamesePhonetic.transliterate(it)) },
            buildIndex = ::AssamesePhoneticIndex,
            isNative = AssamesePhonetic::isAssamese,
            normalize = { BengaliRomanizer.normalize(it) },
            romanizeWord = { BengaliRomanizer.romanizeWord(AssamesePhonetic.toBengali(it)) },
        )
    }

    /** Persian: Urdu's skeleton fold, with "gh" read as ق too. */
    val PERSIAN: PhoneticScheme by lazy {
        PhoneticScheme(
            languageId = "fa",
            romanizedListId = "fa_rom",
            spellingAssets = listOf("dictionaries/en_fa.tsv", "dictionaries/fa_rom.tsv"),
            transliterate = PersianPhonetic::transliterate,
            variants = PersianPhonetic::variants,
            buildIndex = { PhoneticTables.index("fa", PhoneticTables.build("fa", it)) },
            isNative = UrduRomanizer::isUrdu,
            normalize = UrduRomanizer::normalize,
            romanizeWord = UrduRomanizer::romanizeWord,
        )
    }

    /** Arabic: Urdu's skeleton fold, with the Arabizi digits read as letters. */
    val ARABIC: PhoneticScheme by lazy {
        PhoneticScheme(
            languageId = "ar",
            romanizedListId = "ar_rom",
            spellingAssets = listOf("dictionaries/en_ar.tsv", "dictionaries/ar_rom.tsv"),
            transliterate = ArabicPhonetic::transliterate,
            variants = ArabicPhonetic::variants,
            buildIndex = { PhoneticTables.index("ar", PhoneticTables.build("ar", it)) },
            isNative = UrduRomanizer::isUrdu,
            normalize = UrduRomanizer::normalize,
            romanizeWord = UrduRomanizer::romanizeWord,
        )
    }

    /** Greek: every spelling of a sound folds to one key, so the word list settles which it is. No curated spellings yet. */
    val GREEK: PhoneticScheme by lazy {
        PhoneticScheme(
            languageId = "el",
            romanizedListId = "el_rom",
            spellingAssets = emptyList(),
            transliterate = GreekPhonetic::transliterate,
            variants = { listOf(GreekPhonetic.transliterate(it)) },
            buildIndex = ::GreekPhoneticIndex,
            isNative = GreekPhonetic::isGreek,
            normalize = { Normalizer.normalize(it, Normalizer.Form.NFC) },
            romanizeWord = GreekPhonetic::romanize,
        )
    }

    /**
     * The table-only languages ([MinorPhonetic]): nothing curated, and most of
     * them no list to download, so a word list ranks them only where one exists
     * or the user imports one. The Arabic-script ones read a word through
     * Urdu's skeleton fold and the others through their alphabet's.
     */
    private fun minor(id: String, letters: IntRange) = PhoneticScheme(
        languageId = id,
        romanizedListId = "${id}_rom",
        spellingAssets = emptyList(),
        transliterate = { MinorPhonetic.transliterate(id, it) },
        variants = { MinorPhonetic.variants(id, it) },
        buildIndex = { PhoneticTables.index(id, PhoneticTables.build(id, it)) },
        isNative = { it.code in letters },
        normalize = { Normalizer.normalize(it, Normalizer.Form.NFC) },
        romanizeWord = { MinorPhonetic.romanize(id, it) },
    )

    /** The scheme of an [IndicProfiles] or [MinorPhonetic] language, built when it is first asked for; null for any other. */
    private fun tableScheme(languageId: String): PhoneticScheme? = built[languageId]
        ?: if (" $languageId " in TABLE_LANGUAGES) buildTableScheme(languageId) else null

    private fun buildTableScheme(languageId: String): PhoneticScheme? {
        val scheme = IndicProfiles.forLanguage(languageId)?.let(::indic)
            ?: MinorPhonetic.languages[languageId]?.let { minor(languageId, it) }
            ?: return null
        // Two threads can get here at once; both go away with the first one's.
        return built.putIfAbsent(languageId, scheme) ?: scheme
    }

    /**
     * Every scheme that ships. This builds them all, each a dozen small objects
     * and some with their transliterator, so it is not for the keyboard's own
     * use: ask [forLanguage].
     */
    val all: List<PhoneticScheme> by lazy {
        listOf(BENGALI, HINDI, URDU) + (IndicProfiles.all + IndicProfiles.minor).mapNotNull { tableScheme(it.languageId) } +
            listOf(ASSAMESE, PERSIAN, ARABIC, GREEK) + MinorPhonetic.languages.keys.mapNotNull(::tableScheme)
    }

    /** [languageId]'s scheme, the one [all] holds, or null when it is typed as it is written. Builds no other. */
    fun forLanguage(languageId: String?): PhoneticScheme? = when (languageId) {
        null -> null
        BENGALI_LANGUAGE -> BENGALI
        HINDI_LANGUAGE -> HINDI
        "ur" -> URDU
        "as" -> ASSAMESE
        "fa" -> PERSIAN
        "ar" -> ARABIC
        "el" -> GREEK
        else -> tableScheme(languageId)
    }
}

/**
 * One scheme with its data loaded: what the engine consults for a composing
 * buffer typed on that scheme's layout. [index] is a var because a word list
 * can arrive (a download, an import) under a running engine.
 */
class PhoneticBackend(
    @Volatile var scheme: PhoneticScheme,
    @Volatile var index: PhoneticIndex,
    val spellings: SpellingMap = SpellingMap.EMPTY,
) {
    /**
     * Whether a capital in [composing] changes what the rules spell. On Avro
     * `N` is ণ where `n` is ন, so `moN` asks for one exact letter: the map and
     * the word list, which both fold case, must not answer it as `mon`. A
     * capital that spells nothing of its own (`Mon`) does not count.
     */
    fun spellsExactly(composing: String): Boolean =
        composing.any(Char::isUpperCase) &&
            scheme.transliterate(composing) != scheme.transliterate(composing.lowercase())

    /** The spelling map's forms for [composing], best first; none for one that [spellsExactly]. */
    fun listedForms(composing: String): List<String> =
        if (spellsExactly(composing)) emptyList() else spellings.lookup(composing)
}
