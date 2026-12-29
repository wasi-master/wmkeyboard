package com.wasimaster.wmkeyboard.app

import android.content.Context
import android.net.ConnectivityManager
import com.wasimaster.wmkeyboard.core.ui.pluralStringResource
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.core.util.safeString
import com.wasimaster.wmkeyboard.core.util.AppToast as Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material3.AlertDialog
import com.wasimaster.wmkeyboard.core.gesture.GlideTolerances
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Close
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Delete
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Search
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.OpenInFull
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.SwapHoriz
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Stable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.common.R as CommonR
import com.wasimaster.wmkeyboard.core.layout.resolveLayoutKeyman
import com.wasimaster.wmkeyboard.core.layout.resolveLayoutName
import com.wasimaster.wmkeyboard.core.transliteration.BijoyAnsi
import com.wasimaster.wmkeyboard.core.transliteration.KhiproSpecs
import com.wasimaster.wmkeyboard.core.transliteration.LegacyFonts
import com.wasimaster.wmkeyboard.core.transliteration.Lipi
import com.wasimaster.wmkeyboard.core.dictionaries.AvroDictionaryDownloads
import com.wasimaster.wmkeyboard.core.dictionaries.DictionaryCatalog
import com.wasimaster.wmkeyboard.core.dictionaries.DictionaryEntry
import com.wasimaster.wmkeyboard.core.dictionaries.DictionaryStore
import com.wasimaster.wmkeyboard.core.dictionaries.DivvunSpellerDownloads
import com.wasimaster.wmkeyboard.core.dictionaries.NgramPackCatalog
import com.wasimaster.wmkeyboard.core.dictionaries.NgramPackDownloadManager
import com.wasimaster.wmkeyboard.core.dictionaries.NgramPackEntry
import com.wasimaster.wmkeyboard.core.dictionaries.VoikkoDictionaryDownloads
import com.wasimaster.wmkeyboard.core.dictionaries.WordlistDownloadManager
import com.wasimaster.wmkeyboard.core.emoji.EmojiDictCatalog
import com.wasimaster.wmkeyboard.core.emoji.EmojiDictDownloadManager
import com.wasimaster.wmkeyboard.core.emoji.EmojiDictEntry
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.wasimaster.wmkeyboard.core.input.composer.CjkDictCatalog
import com.wasimaster.wmkeyboard.core.input.composer.FlexLanguagePack
import com.wasimaster.wmkeyboard.core.input.BrailleContracted
import com.wasimaster.wmkeyboard.core.input.composer.ArabicTashkeel
import com.wasimaster.wmkeyboard.core.input.composer.HebrewNikud
import com.wasimaster.wmkeyboard.core.input.composer.HunspellRulesPack
import com.wasimaster.wmkeyboard.core.input.composer.KoreanSpacing
import com.wasimaster.wmkeyboard.core.modules.FeatureModules
import com.wasimaster.wmkeyboard.core.modules.ModuleState
import com.wasimaster.wmkeyboard.core.input.composer.CjkDictDownloadManager
import com.wasimaster.wmkeyboard.core.input.composer.CjkDictPack
import com.wasimaster.wmkeyboard.core.input.composer.CjkDictStore
import com.wasimaster.wmkeyboard.core.input.composer.DoublePinyin
import com.wasimaster.wmkeyboard.core.input.composer.DoublePinyinProfile
import com.wasimaster.wmkeyboard.core.input.composer.DoublePinyinScheme
import com.wasimaster.wmkeyboard.core.input.composer.PinyinFuzzy
import com.wasimaster.wmkeyboard.core.input.composer.HanVariant
import com.wasimaster.wmkeyboard.core.input.composer.VietnameseBareW
import com.wasimaster.wmkeyboard.core.input.rime.RimeSchemaCatalog
import com.wasimaster.wmkeyboard.core.layout.AssetLayouts
import com.wasimaster.wmkeyboard.core.layout.BuiltInLayouts
import com.wasimaster.wmkeyboard.core.layout.InputMethodKind
import com.wasimaster.wmkeyboard.core.layout.KeymanBinding
import com.wasimaster.wmkeyboard.core.layout.KhiproSemicolon
import com.wasimaster.wmkeyboard.core.layout.composerType
import com.wasimaster.wmkeyboard.core.layout.language
import com.wasimaster.wmkeyboard.core.layout.resolveLayout
import com.wasimaster.wmkeyboard.core.netlog.InternetPermission
import com.wasimaster.wmkeyboard.core.prediction.PhoneticSchemes
import com.wasimaster.wmkeyboard.core.prediction.HunspellRuntime
import com.wasimaster.wmkeyboard.core.prediction.PhoneticStripSource
import com.wasimaster.wmkeyboard.core.prediction.PhoneticCandidateList
import com.wasimaster.wmkeyboard.core.prediction.SpellingMap
import com.wasimaster.wmkeyboard.core.script.ComposerType
import com.wasimaster.wmkeyboard.core.script.DeviceLocales
import com.wasimaster.wmkeyboard.core.script.FancyStyles
import com.wasimaster.wmkeyboard.core.script.LanguageDef
import com.wasimaster.wmkeyboard.core.script.LanguageRegistry
import com.wasimaster.wmkeyboard.core.script.LanguageSuggestions
import com.wasimaster.wmkeyboard.core.script.NumeralSystem
import com.wasimaster.wmkeyboard.core.script.RomanizedSpeech
import com.wasimaster.wmkeyboard.core.script.ScriptId
import com.wasimaster.wmkeyboard.core.script.ScriptRegistry
import com.wasimaster.wmkeyboard.core.script.SuggestedLanguage
import com.wasimaster.wmkeyboard.core.script.SuggestionReason
import com.wasimaster.wmkeyboard.core.script.resolveNumeralDigits
import com.wasimaster.wmkeyboard.core.settings.DefaultSpaceAfterSuggestionOffLangs
import com.wasimaster.wmkeyboard.core.settings.GlideRadiusRange
import com.wasimaster.wmkeyboard.core.settings.LetterSwipeAction
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.core.settings.ReadingOnSwitch
import com.wasimaster.wmkeyboard.core.settings.SettingsDefaults
import com.wasimaster.wmkeyboard.core.settings.SettingsRepository
import com.wasimaster.wmkeyboard.core.settings.SuggestionTextScaleRange
import com.wasimaster.wmkeyboard.core.settings.TransliterationHintMode
import com.wasimaster.wmkeyboard.core.xlit.IndicXlitModels
import com.wasimaster.wmkeyboard.core.util.StartedActivities
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

/**
 * The screens that make the [LanguageRegistry] reachable: a searchable list to
 * add a language, and a per-language detail with its layouts, secondary
 * suggestion sources, dictionary status and a remove action. They live here
 * rather than in `MainActivity` both to keep that file's churn down and because
 * they are a self-contained feature; the reusable rows (`SettingsGroup`,
 * `NavRow`, `ToggleSetting`, `CaptionText`) are `internal` in the same package.
 *
 * Everything reads the registry, not the old static `LanguageCatalog`: the
 * "Your languages" list is [KeyboardSettings.enabledLanguages] (already deduped
 * in switch order by the repository), and a language's layouts come from
 * [LanguageDef.layoutIds] resolved for their display names.
 */

/**
 * A human label for a language's script, e.g. LATIN → "Latin". Script names are
 * proper nouns, like the language names beside them, so they are not translated.
 */
internal fun scriptLabel(lang: LanguageDef): String =
    lang.script.name.lowercase(Locale.ROOT).replaceFirstChar { it.uppercase(Locale.ROOT) }

/**
 * The one-line subtitle a language gets wherever it is offered for adding — here
 * and on the onboarding languages page, which browses the same registry.
 *
 * Composable so the text follows the app's language: it is read while the row is
 * drawn, not cached in a value that outlives a locale change.
 */
@Composable
internal fun languageRowSubtitle(lang: LanguageDef): String =
    if (lang.bundledDictionary) {
        stringResource(R.string.languages_row_subtitle_bundled, scriptLabel(lang))
    } else {
        scriptLabel(lang)
    }

/**
 * One language's search text, lowercased once: endonym, English name, id and
 * locale — so "german", "deutsch", "de" and "de-DE" all find it — plus its
 * layouts' names and ids, so "avro" or "bepo" finds the language that ships
 * that layout for someone who knows the input system but not what the app
 * files it under. An empty term matches everything.
 *
 * There are 843 languages in the registry, and filtering it runs per keystroke
 * in the search box; lowercasing every field on every call built and threw
 * away fourteen hundred strings per letter typed, which is why the strings are
 * built once here. The comparisons are kept field by field rather than
 * concatenated so a query cannot match across a boundary between two names.
 */
internal class LanguageSearchKey(language: LanguageDef) {
    private val displayName = language.displayName.lowercase()
    private val englishName = language.englishName.lowercase()
    private val id = language.id.lowercase()
    private val localeTag = language.localeTag.lowercase()

    /**
     * The layout names ("Avro phonetic", "প্রভাত (Probhat)") and the layout ids
     * minus their `builtin_`/`asset_` prefix ("avro", "fr_bepo"). The prefix is
     * dropped because "builtin" or "asset" would match every language at once.
     */
    private val layouts = language.layoutIds.flatMap { layoutId ->
        listOfNotNull(
            (BuiltInLayouts.byId(layoutId)?.name ?: AssetLayouts.nameOf(layoutId))?.lowercase(),
            layoutId.substringAfter('_').lowercase(),
        )
    }

    /** [query] must already be trimmed and lowercased. */
    fun matches(query: String): Boolean =
        query.isEmpty() ||
            displayName.contains(query) ||
            englishName.contains(query) ||
            id.contains(query) ||
            localeTag.contains(query) ||
            layouts.any { it.contains(query) }
}

/**
 * Every registry language paired with its search key. The registry is a
 * constant, but the asset layouts' names arrive only once their index is read
 * off the main thread — so the index is memoised on [AssetLayouts.generation]
 * rather than built once: an index built before the load would file every
 * asset layout under no name at all, forever.
 *
 * Kept while the settings app is in use and dropped once no screen of it has
 * been started for half a minute ([StartedActivities.onAllStopped]): 843 keys
 * of lowercased names and layout names, some 280 KB (estimate: about 330
 * bytes a language), held until then by the keyboard's process for days after
 * one search. The next search builds it again.
 */
private object LanguageSearchIndex {
    class Entry(val generation: Int, val index: List<Pair<LanguageDef, LanguageSearchKey>>)

    @Volatile
    var cache: Entry? = null

    fun get(): List<Pair<LanguageDef, LanguageSearchKey>> {
        val generation = AssetLayouts.generation
        cache?.let { if (it.generation == generation) return it.index }
        val built = LanguageRegistry.all.map { it to LanguageSearchKey(it) }
        cache = Entry(generation, built)
        StartedActivities.onAllStopped("settings.languageSearchIndex") { cache = null }
        return built
    }
}

/**
 * The registry languages matching an already-trimmed, lowercased [query], in
 * registry order — see [LanguageSearchKey] for what the query is compared
 * against. Shared by the settings and onboarding add-language searches.
 */
internal fun searchLanguages(query: String): List<LanguageDef> =
    if (query.isEmpty()) {
        LanguageRegistry.all
    } else {
        LanguageSearchIndex.get().mapNotNull { (language, key) ->
            language.takeIf { key.matches(query) }
        }
    }

/**
 * The enabled languages, for the one-line summary under the Languages row.
 *
 * Endonyms, in switch order, trimmed to the first few — the row is one line and
 * someone typing in eight languages does not need all eight recited at them.
 */
@Composable
internal fun enabledLanguagesSummary(settings: LiveSettings): String {
    val names = settings.watch { s -> s.enabledLanguages.map { it.displayName.substringBefore(" · ") } }
    val shown = names.take(LANGUAGE_SUMMARY_LIMIT).joinToString()
    val rest = names.size - LANGUAGE_SUMMARY_LIMIT
    return when {
        names.isEmpty() -> stringResource(R.string.languages_summary_empty)
        rest > 0 -> pluralStringResource(R.plurals.languages_summary_more, rest, shown, rest)
        else -> shown
    }
}

private const val LANGUAGE_SUMMARY_LIMIT = 3

/**
 * The languages this device suggests, minus whatever is already enabled.
 *
 * Read once and cached for as long as the screen lives: the phone's language
 * list and SIM don't change mid-screen, and re-reading them on every
 * recomposition would put a `TelephonyManager` call in the middle of a list
 * scroll. The already-enabled set is *not* part of the cache key — a language
 * disappearing from the list the instant it is tapped is the point.
 */
@Composable
internal fun rememberSuggestedLanguages(
    settings: LiveSettings,
    limit: Int = LanguageSuggestions.DEFAULT_LIMIT,
): List<SuggestedLanguage> {
    val context = LocalContext.current
    val signals = remember(context) { DeviceLocales.read(context) }
    val enabled = settings.watch { s -> s.enabledLanguages.mapTo(HashSet()) { it.id } }
    return remember(signals, enabled, limit) {
        LanguageSuggestions.suggest(signals, exclude = enabled, limit = limit)
    }
}

/**
 * Why a suggestion is being offered, in one line under its name. Region names
 * come from the platform, so they arrive in the user's own language.
 */
@Composable
internal fun suggestionReasonLabel(suggestion: SuggestedLanguage): String = when (suggestion.reason) {
    SuggestionReason.SYSTEM_LANGUAGE ->
        stringResource(R.string.languages_suggestion_reason_system)
    SuggestionReason.REGION -> {
        val region = suggestion.regionCode
            ?.let { Locale.Builder().setRegion(it).build().displayCountry }
            ?.takeIf { it.isNotBlank() }
        if (region != null) {
            stringResource(R.string.languages_suggestion_reason_region, region)
        } else {
            stringResource(R.string.languages_suggestion_reason_nearby)
        }
    }
    SuggestionReason.FALLBACK -> languageRowSubtitle(suggestion.language)
}

/**
 * The searchable add-language list, over every [LanguageRegistry] entry — see
 * [LanguageSearchKey] for what a search term is compared against. Tapping a
 * not-yet-added language enables its default layout, then opens its detail so
 * the user can pick others or a secondary.
 */
@Composable
internal fun AddLanguageScreen(
    repository: SettingsRepository,
    settings: LiveSettings,
    onOpenLanguage: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    // Decides the order the list is in, as well as each row's label.
    val enabledLangIds = settings.watch { s -> s.enabledLanguages.mapTo(HashSet()) { it.id } }
    val q = query.trim().lowercase()
    // Both remembered on the query: this whole screen recomposes on every
    // letter typed into the search box, and re-running the filter over 843
    // languages — and rebuilding the enabled-id set — for a query that has not
    // changed is work with no result to show for it.
    val matches = remember(q) { searchLanguages(q) }
    val suggested = rememberSuggestedLanguages(settings)
    // The language is enabled straight away either way; the prompt only decides
    // whether its data comes down now, so answering it is never load-bearing.
    val prompt = rememberLanguageDataPrompt()
    val context = LocalContext.current
    val add: (LanguageDef) -> Unit = { lang ->
        // Nothing is enabled until the dialog is answered, so its Cancel really
        // is a cancel and has nothing to undo.
        prompt.ask(lang) {
            addLanguage(scope, repository, settings.value, lang, onPaired = { pairs ->
                // One toast even if several links landed: the first pair is
                // the one the user just caused, and the detail screen lists
                // the full truth.
                val (a, b) = pairs.first()
                Toast.makeText(
                    context,
                    context.safeString(
                        R.string.languages_auto_pair_toast,
                        LanguageRegistry.byId(a).englishName,
                        LanguageRegistry.byId(b).englishName,
                    ),
                    Toast.LENGTH_LONG,
                ).show()
            })
            onOpenLanguage(lang.id)
        }
    }

    OutlinedTextField(
        value = query,
        onValueChange = { query = it },
        placeholder = { Text(stringResource(R.string.languages_search_hint)) },
        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
        singleLine = true,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    )
    // Only while browsing: once someone is searching, they know what they want
    // and a suggestion block above the results is in the way.
    if (q.isEmpty() && suggested.isNotEmpty()) {
        SettingsGroup(
            stringResource(R.string.languages_suggested_title),
            info = stringResource(R.string.languages_suggested_info),
        ) {
            for (suggestion in suggested) {
                item {
                    NavRow(
                        suggestion.language.displayName,
                        subtitle = suggestionReasonLabel(suggestion),
                    ) { add(suggestion.language) }
                }
            }
        }
    }
    val allTitle = stringResource(R.string.languages_all_title)
    val addedLabel = stringResource(R.string.languages_added_label)
    SettingsGroup(if (q.isEmpty() && suggested.isNotEmpty()) allTitle else null) {
        // Added languages first, then the rest in registry order: the ones
        // already on the keyboard are the ones someone comes back here for,
        // and past the limit below they would otherwise not be listed at all.
        val listed = matches.sortedByDescending { it.id in enabledLangIds }
        for (lang in listed.take(ADD_LANGUAGE_LIMIT)) {
            item {
                val added = lang.id in enabledLangIds
                NavRow(
                    lang.displayName,
                    subtitle = languageRowSubtitle(lang),
                    value = if (added) addedLabel else null,
                ) {
                    if (added) onOpenLanguage(lang.id) else add(lang)
                }
            }
        }
        if (matches.isEmpty()) {
            item { CaptionText(stringResource(R.string.languages_search_empty, query)) }
        } else if (matches.size > ADD_LANGUAGE_LIMIT) {
            val extra = matches.size - ADD_LANGUAGE_LIMIT
            item {
                CaptionText(pluralStringResource(R.plurals.languages_search_more_count, extra, extra))
            }
        }
    }
}

/**
 * Most languages listed at once before the rest are left to the search box.
 *
 * [SettingsGroup] composes every row it is given into a `Column` inside a
 * scrolling parent, so an uncapped list is a full compose-and-measure of the
 * whole registry on the way in. That was tolerable at 352 entries and is not at
 * 843, which is where the Keyman conversion left it.
 *
 * Higher than the onboarding page's 30 because this screen is also where
 * someone browses, and browsing wants more than a screenful. Anyone looking for
 * a specific language types, and typing is what the caption points at.
 */
private const val ADD_LANGUAGE_LIMIT = 80

/**
 * A cluster the reader will recognise, for the conjunct-backspace row. A script
 * with no sample here still gets the setting; the row just describes it in words
 * rather than showing one, which beats showing a Bengali cluster to someone
 * setting up Khmer. Null means "no sample": the caller puts
 * `languages_conjunct_sample_fallback` in its place.
 */
private fun conjunctSample(script: ScriptId): String? = when (script) {
    ScriptId.BENGALI -> "ক্ষ"
    ScriptId.DEVANAGARI -> "क्ष"
    ScriptId.GURMUKHI -> "ਕ੍ਸ਼"
    ScriptId.GUJARATI -> "ક્ષ"
    ScriptId.ORIYA -> "କ୍ଷ"
    ScriptId.TAMIL -> "க்ஷ"
    ScriptId.TELUGU -> "క్ష"
    ScriptId.KANNADA -> "ಕ್ಷ"
    ScriptId.MALAYALAM -> "ക്ഷ"
    ScriptId.SINHALA -> "ක්ෂ"
    ScriptId.KHMER -> "ក្ស"
    ScriptId.MYANMAR -> "က္ခ"
    ScriptId.TIBETAN -> "ཀྵ"
    // Every script with nothing to show, listed rather than left to an `else`
    // so a newly added ScriptId has to come here and pick a side. Most have no
    // conjuncts at all; the few Brahmic ones here have no cluster recognisable
    // enough to teach the setting, which is what the fallback wording is for.
    ScriptId.LATIN, ScriptId.CYRILLIC, ScriptId.GREEK, ScriptId.ARMENIAN, ScriptId.GEORGIAN, ScriptId.ARABIC, ScriptId.HEBREW,
    ScriptId.SYRIAC, ScriptId.THAI, ScriptId.LAO, ScriptId.HANGUL, ScriptId.ETHIOPIC, ScriptId.THAANA, ScriptId.JAPANESE, ScriptId.HAN,
    ScriptId.IPA, ScriptId.TIFINAGH, ScriptId.CHEROKEE, ScriptId.NKO, ScriptId.CANADIAN_ABORIGINAL_SYLLABICS, ScriptId.OL_CHIKI,
    ScriptId.MEETEI_MAYEK, ScriptId.TAI_LE, ScriptId.VAI, ScriptId.OSAGE, ScriptId.ADLAM, ScriptId.WARANG_CITI, ScriptId.AHOM,
    ScriptId.AVESTAN,
    ScriptId.BALINESE, ScriptId.BAMUM, ScriptId.BASSA_VAH, ScriptId.BATAK, ScriptId.BHAIKSUKI, ScriptId.BOPOMOFO, ScriptId.BRAHMI,
    ScriptId.BUGINESE, ScriptId.BUHID, ScriptId.CAUCASIAN_ALBANIAN, ScriptId.CHAKMA, ScriptId.CHAM, ScriptId.COPTIC, ScriptId.CYPRIOT,
    ScriptId.CYPRO_MINOAN, ScriptId.DESERET, ScriptId.DIVES_AKURU, ScriptId.DOGRA, ScriptId.ELBASAN, ScriptId.GLAGOLITIC,
    ScriptId.GOTHIC, ScriptId.GRANTHA, ScriptId.GUNJALA_GONDI, ScriptId.HANIFI_ROHINGYA, ScriptId.HANUNOO, ScriptId.HATRAN,
    ScriptId.INSCRIPTIONAL_PAHLAVI, ScriptId.INSCRIPTIONAL_PARTHIAN, ScriptId.JAVANESE, ScriptId.KAITHI, ScriptId.KAWI,
    ScriptId.KAYAH_LI, ScriptId.KHAROSHTHI, ScriptId.KHOJKI, ScriptId.KHUDAWADI, ScriptId.KIRAT_RAI, ScriptId.LEPCHA, ScriptId.LIMBU,
    ScriptId.LINEAR_B, ScriptId.LISU, ScriptId.LYCIAN, ScriptId.LYDIAN, ScriptId.MAHAJANI, ScriptId.MAKASAR, ScriptId.MANDAIC,
    ScriptId.MANICHAEAN, ScriptId.MARCHEN, ScriptId.MASARAM_GONDI, ScriptId.MEDEFAIDRIN, ScriptId.MENDE_KIKAKUI,
    ScriptId.MEROITIC_CURSIVE, ScriptId.MEROITIC_HIEROGLYPHS, ScriptId.MIAO, ScriptId.MODI, ScriptId.MONGOLIAN, ScriptId.MRO,
    ScriptId.MULTANI, ScriptId.NABATAEAN, ScriptId.NAG_MUNDARI, ScriptId.NANDINAGARI, ScriptId.NEWA, ScriptId.NEW_TAI_LUE,
    ScriptId.NYIAKENG_PUACHUE_HMONG, ScriptId.OGHAM, ScriptId.OLD_HUNGARIAN, ScriptId.OLD_ITALIC, ScriptId.OLD_PERMIC,
    ScriptId.OLD_PERSIAN, ScriptId.OLD_SOGDIAN, ScriptId.OLD_SOUTH_ARABIAN, ScriptId.OLD_UYGHUR, ScriptId.OSMANYA,
    ScriptId.PAHAWH_HMONG, ScriptId.PALMYRENE, ScriptId.PAU_CIN_HAU, ScriptId.PHAGS_PA, ScriptId.PHOENICIAN, ScriptId.PSALTER_PAHLAVI,
    ScriptId.REJANG, ScriptId.RUNIC, ScriptId.SAMARITAN, ScriptId.SAURASHTRA, ScriptId.SHARADA, ScriptId.SHAVIAN, ScriptId.SIDDHAM,
    ScriptId.SOGDIAN, ScriptId.SORA_SOMPENG, ScriptId.SOYOMBO, ScriptId.SUNDANESE, ScriptId.SYLOTI_NAGRI, ScriptId.TAGALOG,
    ScriptId.TAGBANWA, ScriptId.TAI_THAM, ScriptId.TAI_VIET, ScriptId.TAKRI, ScriptId.TIRHUTA, ScriptId.TODHRI, ScriptId.TOTO,
    ScriptId.UGARITIC, ScriptId.VITHKUQI, ScriptId.YEZIDI, ScriptId.YI, ScriptId.ZANABAZAR_SQUARE, ScriptId.MUSIC, ScriptId.BRAILLE,
    ScriptId.PIQAD, ScriptId.SIGNWRITING,
    -> null
}

/**
 * What a language can download: its word list, its emoji keywords, its
 * n-gram pack and the conversion packs its layouts type through, with a rough
 * size for all of it together. Any of them may be missing — most languages
 * have a word list, only 125 have keywords, two so far have an n-gram pack,
 * and only Chinese, Cantonese and Japanese convert.
 *
 * [cjkPacks] is the one a language cannot do without: a word list makes typing
 * better, but Pinyin with no pack never offers a single character.
 */
internal data class LanguageData(
    val wordlist: DictionaryEntry?,
    val emojiDict: EmojiDictEntry?,
    val ngram: NgramPackEntry?,
    val bytes: Long,
    val cjkPacks: List<CjkDictPack> = emptyList(),
) {
    val isEmpty: Boolean get() = wordlist == null && emojiDict == null && ngram == null && cjkPacks.isEmpty()

    /** Roughly what fetching all of it costs, with the word list at [size]. */
    fun approxBytes(size: DictionaryCatalog.DictionarySize): Long =
        (wordlist?.let { entryBytes(it, size) } ?: 0L) +
            (emojiDict?.approxGzBytes ?: 0L) + (ngram?.approxGzBytes ?: 0L) +
            cjkPacks.sumOf { it.sizeBytes }
}

/**
 * The conversion packs [langId]'s own layouts need, one per table however many
 * layouts share it (Pinyin, T9 and Zhuyin all read the pinyin pack), with what
 * comes along with each (the pinyin word pairs). The Traditional phrase pack is
 * an improvement nobody asked for yet, and stays a row on the language's page.
 */
internal fun requiredCjkPacks(langId: String): List<CjkDictPack> =
    LanguageRegistry.byId(langId).layoutIds
        .mapNotNull { id -> CjkDictCatalog.forComposer(resolveLayout(emptyList(), id).composerType()) }
        .filter { it.available }
        .flatMap { CjkDictCatalog.withCompanions(it) }
        .distinctBy { it.id }

/** Roughly what [entry] transfers at [size]; see [DictionaryCatalog.approxBytes]. */
internal fun entryBytes(entry: DictionaryEntry, size: DictionaryCatalog.DictionarySize): Long =
    DictionaryCatalog.approxBytes(entry, size)

/** Everything downloadable for [langId], sized for a prompt. */
internal fun languageData(langId: String): LanguageData {
    val wordlist = DictionaryCatalog.preferred(langId)
    val emojiDict = EmojiDictCatalog.forLanguage(langId)
    val ngram = NgramPackCatalog.forLanguage(langId)
    val data = LanguageData(
        wordlist = wordlist,
        emojiDict = emojiDict,
        ngram = ngram,
        bytes = 0L,
        cjkPacks = requiredCjkPacks(langId),
    )
    return data.copy(bytes = data.approxBytes(AUTO_DOWNLOAD_SIZE))
}


/**
 * Whether the connection in use right now is one Android counts as metered.
 *
 * Assumes not metered when the service is missing, which is the same direction
 * the platform errs: a wrong "metered" would block a download on a connection
 * that costs nothing, and the user has no way to see why.
 */
internal fun isMeteredNow(context: Context): Boolean = runCatching {
    context.getSystemService(ConnectivityManager::class.java)?.isActiveNetworkMetered
}.getOrNull() ?: false

/**
 * Fetches everything [data] offers, as the prompt's Download does, with the
 * word list at [size].
 *
 * The word list is fetched again even when one is on disk, so callers that
 * may meet a half-downloaded language pass only what is missing.
 */
internal fun startLanguageDataDownload(
    context: Context,
    data: LanguageData,
    notify: DownloadNotifier? = null,
    size: DictionaryCatalog.DictionarySize = AUTO_DOWNLOAD_SIZE,
) {
    val filesDir = context.filesDir
    data.wordlist?.let { entry ->
        WordlistDownloadManager.start(filesDir, entry, size)
        notify?.invoke(
            entry.id,
            context.safeString(
                R.string.notify_download_wordlist,
                LanguageRegistry.byId(entry.languageId).displayName,
            ),
            DownloadProgressFlows.wordlist(context, entry.id),
        )
    }
    data.emojiDict?.let { entry ->
        EmojiDictDownloadManager.start(filesDir, entry)
        notify?.invoke(
            entry.languageId,
            context.safeString(
                R.string.notify_download_emoji_names,
                LanguageRegistry.byId(entry.languageId).displayName,
            ),
            DownloadProgressFlows.emojiDict(context, entry.languageId),
        )
    }
    // The n-gram pack has no per-language progress to follow — the manager
    // publishes completions and nothing else — so it downloads unannounced.
    data.ngram?.let { NgramPackDownloadManager.start(filesDir, it.languageId) }
    // Only the packs not already here: one on disk would otherwise come up in
    // the shade as a download that finished before it started.
    val packs = data.cjkPacks.filterNot { CjkDictStore.isDownloaded(filesDir, it) }
    if (packs.isNotEmpty()) {
        CjkDictDownloadManager.startAll(filesDir, packs)
        for (pack in packs) {
            notify?.invoke(pack.id, context.getString(pack.displayNameRes), DownloadProgressFlows.cjkDict(context, pack.id))
        }
    }
}

/**
 * How much of a word list the add-a-language prompt fetches. The largest fixed
 * tier rather than [DictionaryCatalog.DictionarySize.ALL]: this download is one
 * tap on a dialog, so it should not be the one that pulls four million words.
 */
private val AUTO_DOWNLOAD_SIZE = DictionaryCatalog.DictionarySize.LARGE

/** IndicXlit's directory when [langId] is the last language on that has neural suggestions. */
private fun orphanedNeuralModel(context: Context, settings: KeyboardSettings, langId: String): File? {
    val neural = settings.suggestionStrip.neuralPhoneticLangs
    if (langId !in neural) return null
    // A language switched off (#1484) still has a use for it: its downloads
    // are kept for the moment it is back on.
    val othersUsing = (settings.enabledLayoutIds.map { resolveLayout(settings.customLayouts, it).language().id } +
        settings.languagesOff.keys)
        .any { it != langId && it in neural }
    if (othersUsing) return null
    // The pack's own directory, which holds nothing else.
    return IndicXlitModels.NATIVE.dir(context.noBackupFilesDir).parentFile?.takeIf { it.exists() }
}

/**
 * The download prompt, hoisted so every screen that can add a language asks the
 * same question in the same words — the add-language list, the shortlist on the
 * Languages screen and the setup wizard all go through this.
 *
 * Returns the holder; the dialog itself is rendered here, when there is one to
 * render. See [LanguageDataPrompt.ask] for how a row uses it.
 */
@Composable
internal fun rememberLanguageDataPrompt(): LanguageDataPrompt {
    val context = LocalContext.current
    val notifyDownload = rememberDownloadNotifier()
    val prompt = remember { LanguageDataPrompt() }
    prompt.pending?.let { (language, proceed) ->
        val data = remember(language.id) { languageData(language.id) }
        LanguageDataDownloadDialog(
            language = language,
            data = data,
            onCancel = { prompt.dismiss() },
            onSkip = {
                prompt.dismiss()
                proceed()
            },
            onDownload = {
                startLanguageDataDownload(context, data, notifyDownload)
                prompt.dismiss()
                proceed()
            },
        )
    }
    return prompt
}

/**
 * State for [rememberLanguageDataPrompt]: which language is being asked about,
 * and what to do once the question is answered.
 *
 * The "what to do" is per call rather than fixed on the holder because the
 * screens differ on it — one opens the language it just added, one clears its
 * search box, and the wizard's layout picker has already enabled a specific
 * layout by the time the prompt is asked.
 */
@Stable
internal class LanguageDataPrompt {

    /** The open dialog's language and its continuation, or null for none. */
    var pending by mutableStateOf<Pair<LanguageDef, () -> Unit>?>(null)
        private set

    /**
     * Asks whether to download [language]'s data, then runs [proceed] — which
     * is where the caller actually adds the language, on either answer.
     *
     * A language with nothing to download never shows the dialog: an empty
     * question is worse than no question.
     */
    fun ask(language: LanguageDef, proceed: () -> Unit) {
        if (languageData(language.id).isEmpty) proceed() else pending = language to proceed
    }

    fun dismiss() {
        pending = null
    }
}

/**
 * Asks once, as a language is added, whether to fetch the data that makes it
 * work properly. The alternative to asking is either a silent download on a
 * metered connection or a language that quietly predicts nothing.
 *
 * Three answers, because the dialog is the first thing between tapping a name
 * in a long list and having a new language: [onDownload] and [onSkip] both add
 * it, [onCancel] backs out of the whole thing for the tap that was a mistake.
 * All three are laid out in one flow row so a long label wraps instead of
 * pushing "Download" off the edge.
 */
@Composable
private fun LanguageDataDownloadDialog(
    language: LanguageDef,
    data: LanguageData,
    onCancel: () -> Unit,
    onSkip: () -> Unit,
    onDownload: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(R.string.languages_data_download_title)) },
        text = {
            Text(
                stringResource(
                    R.string.languages_data_download_body,
                    language.displayName,
                    formatBytes(data.bytes),
                ),
            )
        },
        confirmButton = {
            FlowRow(horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onCancel) {
                    Text(stringResource(CommonR.string.common_cancel))
                }
                TextButton(onClick = onSkip) {
                    Text(stringResource(R.string.languages_data_download_dismiss_action))
                }
                TextButton(onClick = onDownload) {
                    Text(stringResource(CommonR.string.common_download))
                }
            }
        },
    )
}

/**
 * Deletes every downloaded file only [langId] uses, each through its own store
 * so its screen hears of it: its word list and phonetic index, emoji keywords,
 * word pairs, spellers, CJK dictionaries and Bangla's Avro dictionary. The
 * neural model is shared, so it goes only when no language left on uses it.
 */
internal suspend fun deleteLanguageData(
    context: Context,
    repository: SettingsRepository,
    settings: KeyboardSettings,
    langId: String,
) {
    val filesDir = context.filesDir
    val neural = orphanedNeuralModel(context, settings, langId) != null
    DictionaryStore.delete(filesDir, langId)
    DictionaryStore.foldedPhoneticFile(context.cacheDir, langId).delete()
    WordlistDownloadManager.refresh(filesDir)
    // Leaves a "declined" mark behind, which is what stops the
    // automatic pass fetching the keywords straight back.
    EmojiDictDownloadManager.delete(filesDir, langId)
    NgramPackDownloadManager.delete(filesDir, langId)
    DivvunSpellerDownloads.delete(filesDir, langId)
    VoikkoDictionaryDownloads.delete(filesDir, langId)
    CjkDictCatalog.forLang(langId).forEach { CjkDictDownloadManager.delete(filesDir, it) }
    if (langId == PhoneticSchemes.BENGALI_LANGUAGE) AvroDictionaryDownloads.delete(filesDir)
    if (neural) deleteNeuralPhonetic(context, repository, settings)
    // Nothing kept any more, so nothing for a switched-off entry (#1484) to
    // bring back: the language is gone, not off.
    repository.setLanguageOff(langId, null)
}

/**
 * Takes every layout of [langId] out of the enabled set. Refuses (false) when
 * nothing would be left to type in.
 */
internal suspend fun removeLanguageLayouts(
    repository: SettingsRepository,
    settings: LiveSettings,
    langId: String,
): Boolean {
    val current = settings.value
    val next = current.enabledLayoutIds.filterNot {
        resolveLayout(current.customLayouts, it).language().id == langId
    }
    if (next.isEmpty()) return false
    repository.setEnabledLayoutIds(next.distinct())
    return true
}

/**
 * Removes [langId]: its layouts leave the enabled set, every other language
 * stops borrowing its words ("Also suggest from"), and what was downloaded
 * for it is deleted. False, with nothing changed, when it is the last language.
 *
 * Downloads go without asking: they can be fetched again, and a language that
 * is gone has no use for them. What the keyboard learned from the user's own
 * typing stays, because nothing could bring that back.
 */
internal suspend fun removeLanguage(
    context: Context,
    repository: SettingsRepository,
    settings: LiveSettings,
    langId: String,
): Boolean {
    // Read before the layouts go: whether the shared neural model is still
    // wanted depends on which languages were on.
    val before = settings.value
    if (!removeLanguageLayouts(repository, settings, langId)) return false
    forgetAsSecondary(repository, before, langId)
    deleteLanguageData(context, repository, before, langId)
    return true
}

/**
 * Drops [langId] from every language's "Also suggest from". Its switch is only
 * drawn while it is enabled, so a pick left behind could never be turned off.
 */
@Suppress("UNUSED_PARAMETER")
internal suspend fun forgetAsSecondary(repository: SettingsRepository, settings: KeyboardSettings, langId: String) {
    // On the stored map, not on [settings]: that one holds only the picks of
    // languages that are on, and writing it back lost every pick of a
    // language switched off (#1484).
    repository.forgetSecondaryLanguage(langId)
}

/**
 * Adds a language by enabling its first layout. The rest of its layouts, and any
 * secondary suggestion sources, are then a tap away on its detail screen — which
 * is where every caller sends the user next.
 *
 * Adding is also the moment romanized languages get cross-wired with their
 * same-script company (see [RomanizedPairing]), limited to [language]'s own
 * pairs so a link removed by hand elsewhere stays removed: [onPaired] fires with the new
 * links so the Languages screen can toast them, while onboarding leaves it at
 * its silent default.
 */
internal fun addLanguage(
    scope: CoroutineScope,
    repository: SettingsRepository,
    settings: KeyboardSettings,
    language: LanguageDef,
    onPaired: (List<Pair<String, String>>) -> Unit = {},
) {
    val first = language.layoutIds.firstOrNull() ?: return
    scope.launch {
        repository.setEnabledLayoutIds((settings.enabledLayoutIds + first).distinct())
        val paired = repository.autoPairRomanizedSecondaries(language.id)
        if (paired.isNotEmpty()) onPaired(paired)
    }
}

/**
 * The layouts of [lang] that the detail screen sends to [MoreLayoutsScreen]:
 * converted Keyman grids the user has not switched on.
 *
 * The Keyman conversion added 862 grids to languages that mostly had one or
 * three, and a language like Amharic or Arabic then opened on a wall of names
 * with its own layouts buried at the top of it. An enabled one stays on the
 * detail screen whatever its origin — a screen that lists what this language
 * types must not hide half of the answer behind a tap.
 */
internal fun overflowLayoutIds(lang: LanguageDef, settings: KeyboardSettings): List<String> =
    lang.layoutIds.filter { id ->
        id !in settings.enabledLayoutIds &&
            resolveLayoutKeyman(settings.customLayouts, id) != null
    }

/**
 * The layouts on [lang]'s shelf — the row of cards on its screen and the grid in
 * its gallery: the layouts written for it, less the [overflow] sent to More
 * layouts, plus the user's own.
 *
 * The user's own layouts for this language sit on the same shelf as the
 * shipped ones: a grid made in the editor or imported as a file used to be
 * reachable only from Layout & size, and "turn it on under Languages" sent
 * people to a screen that did not list it. An edited copy of a shipped layout
 * keeps the shipped id, so it is usually on the shelf already. It is not when
 * it is in another language than the shipped layout: its language was changed
 * in the editor, or an update moved the shipped layout after the edit. On, such
 * a copy put its language under Your languages, on a page that did not list it.
 * Secondary layouts have no on/off at all.
 */
internal fun shelfLayoutIds(lang: LanguageDef, settings: KeyboardSettings, overflow: List<String>): List<String> {
    val own = settings.customLayouts
        .filter { it.language().id == lang.id && !it.secondary && it.id !in lang.layoutIds }
        .map { it.id }
        .distinct()
    return (lang.layoutIds - overflow.toSet()) + own
}

/**
 * [ids] with the layouts that were on when the screen opened at the front, each
 * half in its own order (#1517).
 *
 * The user's own layouts come last on the shelf, so switching off a layout made
 * in the editor meant scrolling past every shipped one to reach it. What is on
 * is what someone opens the screen to change; the rest is browsing.
 *
 * Taken when the screen composes, not live: a card that jumped to the front
 * the moment it was tapped would leave the reader's finger over a different
 * card. Coming back to the screen puts whatever is on now first.
 */
@Composable
internal fun rememberOnFirst(ids: List<String>, settings: LiveSettings): List<String> {
    // Read once without subscribing: a plain read here would recompose the
    // caller on every settings change, which is what [LiveSettings.watch] is for.
    val onAtOpen = remember {
        androidx.compose.runtime.snapshots.Snapshot.withoutReadObservation {
            settings.value.enabledLayoutIds.toSet()
        }
    }
    return remember(ids, onAtOpen) { ids.sortedBy { it !in onAtOpen } }
}

/**
 * The Layouts group for one language: the layouts we wrote for it plus whichever
 * converted ones are switched on, as a row of keyboard cards (see
 * [LayoutCarousel]) that ends on a card down to the rest.
 *
 * The rules row a switched-on Keyman layout needs sits under the cards, named
 * for its layout, rather than under the layout's own card: a card is a picture
 * of a keyboard, and a download row squeezed under one would make that card
 * taller than its neighbours.
 *
 * Split out of [LanguageDetailScreen] rather than left inline. That function was
 * already past detekt's complexity ceiling before the Keyman rows went in, and
 * adding a prompt and a refresh counter to it made a bad number worse; this is
 * the piece that grew, so this is the piece that moves.
 */
@Composable
private fun LayoutsGroup(
    lang: LanguageDef,
    settings: LiveSettings,
    repository: SettingsRepository,
    scope: CoroutineScope,
    onNavigate: (String) -> Unit,
) {
    // Bumped when the enable prompt installs rules, so the row underneath stops
    // offering to download what it just got.
    var rulesRefresh by remember { mutableStateOf(0) }
    val toggle = rememberLayoutToggle(settings, repository, scope) { rulesRefresh++ }

    val overflow = settings.watch { overflowLayoutIds(lang, it) }
    val listed = rememberOnFirst(settings.watch { shelfLayoutIds(lang, it, overflow) }, settings)
    val title = stringResource(R.string.languages_layouts_title)
    // The whole shelf at once, as a grid the cards fly out to. Only once there
    // is more than the row shows at a glance.
    val galleryShown = listed.size + (if (overflow.isEmpty()) 0 else 1) > 2
    // The More layouts page, whose search box is pinned at its top, straight
    // from the heading (#1431). Its only other way in is the row's last card,
    // which on English is twenty-odd cards of sideways scrolling away.
    val searchShown = overflow.isNotEmpty()

    HighlightableRow(title, coarse = true) {
        Column {
            SectionHeader(
                title,
                info = stringResource(R.string.languages_layouts_info),
                modifier = Modifier.padding(start = 32.dp, end = 16.dp, top = 4.dp, bottom = 8.dp),
                action = if (galleryShown || searchShown) {
                    {
                        if (searchShown) {
                            IconButton(onClick = { onNavigate(moreLayoutsRoute(lang.id)) }) {
                                Icon(
                                    Icons.Outlined.Search,
                                    contentDescription = stringResource(R.string.languages_layouts_search_open),
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                        if (galleryShown) {
                            IconButton(onClick = { onNavigate(layoutGalleryRoute(lang.id)) }) {
                                Icon(
                                    Icons.Outlined.OpenInFull,
                                    contentDescription = stringResource(R.string.languages_layouts_gallery_open),
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                } else {
                    null
                },
            )
            LayoutCarousel(
                layoutIds = listed,
                settings = settings,
                onToggle = toggle,
                moreCount = overflow.size,
                onMore = { onNavigate(moreLayoutsRoute(lang.id)) },
            )
            Spacer(Modifier.height(16.dp))
        }
    }

    // Which rows the group below holds; each row reads its own state.
    val keymanListed = settings.watch { s ->
        listed.mapNotNull { id ->
            val spec = resolveLayout(s.customLayouts, id)
            spec.keyman?.let { it to spec.name }
        }
    }
    val named = settings.watch { s -> listed.filter { it in s.enabledLayoutIds } }
    // #464: QWERTZ for English. The way in used to be duplicating a layout in
    // the editor and changing its language there, which nobody found.
    var borrowing by remember { mutableStateOf(false) }
    val context = LocalContext.current
    SettingsGroup {
        // A converted Keyman layout can only type what its author wrote once
        // its rules are on the device, so each one on the cards gets the row
        // that fetches them, naming it.
        for ((binding, name) in keymanListed) {
            item { KeymanRulesRow(binding, name, rulesRefresh) }
        }
        // What each switched-on layout is called on the spacebar and in the
        // switcher, and the way to call it something else.
        for (layoutId in named) {
            item(key = "name:$layoutId") { LayoutNameRow(layoutId, settings, repository, scope) }
        }
        item(level = SettingLevel.STANDARD) {
            WmRow(
                title = stringResource(R.string.languages_borrow_layout_title),
                subtitle = stringResource(R.string.languages_borrow_layout_subtitle, lang.englishName),
                leading = { Icon(Icons.Outlined.SwapHoriz, contentDescription = null) },
                onClick = { borrowing = true },
            )
        }
    }
    if (borrowing) {
        BorrowLayoutDialog(
            target = lang,
            custom = settings.value.customLayouts,
            onDismiss = { borrowing = false },
            onPick = { picked ->
                borrowing = false
                borrowLayout(scope, repository, settings, lang, picked) { name ->
                    Toast.makeText(
                        context,
                        context.safeString(R.string.languages_borrow_layout_done, name),
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            },
        )
    }
}

/**
 * What a layout card does when it is tapped, for every screen that has them:
 * switch the layout, through the validation gate on the way on and the Keyman
 * rules prompt once it is on, and refuse, out loud, to switch off the last
 * layout left. Answers whether the switch happened.
 *
 * [onRulesInstalled] fires when the prompt installs a layout's rules, so the
 * screen can tell its rules rows to look again.
 */
@Composable
internal fun rememberLayoutToggle(
    settings: LiveSettings,
    repository: SettingsRepository,
    scope: CoroutineScope,
    onRulesInstalled: () -> Unit,
): (layoutId: String, enable: Boolean) -> Boolean {
    val context = LocalContext.current
    val enableGate = rememberLayoutEnableGate(settings)
    val promptForRules = rememberKeymanRulesPrompt(onRulesInstalled)
    val promptForPack = rememberCjkPackPrompt()
    return { layoutId, enable ->
        // At least one layout must stay enabled somewhere. Said out loud here,
        // where the old switch just sprang back.
        if (!enable && settings.value.enabledLayoutIds.all { it == layoutId }) {
            Toast.makeText(context, R.string.languages_layout_keep_one, Toast.LENGTH_SHORT).show()
            false
        } else {
            setLayoutEnabled(
                layoutId, enable, settings.value, repository, scope, enableGate, promptForRules, promptForPack,
            )
            true
        }
    }
}

/**
 * Switches [layoutId] on or off: through the validation gate on the way on,
 * never on the way off, and with the Keyman rules prompt at the moment a
 * converted layout is switched on, or the conversion pack prompt at the moment
 * a layout that converts is.
 */
private fun setLayoutEnabled(
    layoutId: String,
    enable: Boolean,
    settings: KeyboardSettings,
    repository: SettingsRepository,
    scope: CoroutineScope,
    enableGate: (String, () -> Unit) -> Unit,
    promptForRules: (KeymanBinding, String) -> Unit,
    promptForPack: (CjkDictPack, String) -> Unit,
) {
    fun write() {
        scope.launch {
            val next =
                if (enable) settings.enabledLayoutIds + layoutId
                else settings.enabledLayoutIds - layoutId
            // At least one layout must stay enabled somewhere.
            if (next.isNotEmpty()) repository.setEnabledLayoutIds(next.distinct())
        }
        // Asked at the moment of switching on, because that is when the user
        // is deciding to type in this language. Finding out later that the
        // keys produce Latin letters is the outcome this exists to prevent.
        if (enable) {
            val spec = resolveLayout(settings.customLayouts, layoutId)
            // From the index: a Keyman grid whose pack is still on its way
            // resolves to the default, which has no rules to offer.
            resolveLayoutKeyman(settings.customLayouts, layoutId)
                ?.let { promptForRules(it, resolveLayoutName(settings.customLayouts, layoutId)) }
            CjkDictCatalog.forComposer(spec.composerType())?.let { promptForPack(it, spec.name) }
        }
    }
    if (enable) enableGate(layoutId) { write() } else write()
}

/**
 * The three glide radii for one language (#1136): Japanese on Kana JIS wants a
 * tighter path than English on QWERTY, and one global value made the reporter
 * choose. Each slider shows what the language decodes with, its own value or
 * the global one; moving it pins the language's own, and the row's reset is
 * shown only for a value it has, and clears it rather than pinning the global
 * number. Hidden with the Advanced tuning fold's own condition: glide typing
 * on and swipes typing words.
 */
@Composable
private fun LanguageGlideRadiiGroup(
    langId: String,
    languageName: String,
    settings: LiveSettings,
    repository: SettingsRepository,
    scope: CoroutineScope,
) {
    val glideOn = settings.watch { it.gestureTyping && it.letterSwipeAction == LetterSwipeAction.TYPE_WORDS }
    val own = settings.watch { it.gesture.tolerancesByLanguage[langId] } ?: GlideTolerances.NONE
    val globalStart = settings.watch { it.gesture.startRadius }
    val globalEnd = settings.watch { it.gesture.endRadius }
    val globalNear = settings.watch { it.gesture.nearRadius }
    val valueFormat = stringResource(R.string.typing_value_multiplier_suffix)
    val ownSubtitle = stringResource(R.string.languages_glide_radius_own, languageName)
    val globalSubtitle = stringResource(R.string.languages_glide_radius_global)
    val info = stringResource(R.string.languages_glide_radius_info, languageName)
    val write: (GlideTolerances) -> Unit = { next ->
        scope.launch { repository.setGlideTolerancesForLanguage(langId, next) }
    }
    // One row per radius, all three built alike: the language's value where it
    // has one, the global one where it follows.
    val rows = listOf(
        GlideRadiusRow(R.string.typing_glide_start_radius_title, own.startRadius, globalStart) {
            own.copy(startRadius = it)
        },
        GlideRadiusRow(R.string.typing_glide_end_radius_title, own.endRadius, globalEnd) {
            own.copy(endRadius = it)
        },
        GlideRadiusRow(R.string.typing_glide_near_radius_title, own.nearRadius, globalNear) {
            own.copy(nearRadius = it)
        },
    )
    SettingsGroup(stringResource(R.string.languages_glide_group)) {
        for ((title, mine, fallback, edit) in rows) {
            item(visible = glideOn, level = SettingLevel.ADVANCED) {
                SliderSetting(
                    title,
                    subtitle = if (mine != null) ownSubtitle else globalSubtitle,
                    value = mine ?: fallback,
                    range = GlideRadiusRange,
                    display = { valueFormat.format("%.1f".format(it)) },
                    info = info,
                    default = fallback,
                    onReset = if (mine != null) ({ write(edit(null)) }) else null,
                ) { write(edit(it)) }
            }
        }
    }
}

/** One slider of [LanguageGlideRadiiGroup]: the language's value, the global one, and how to write it. */
private data class GlideRadiusRow(
    @StringRes val title: Int,
    val own: Float?,
    val global: Float,
    val edit: (Float?) -> GlideTolerances,
)

/**
 * One language: toggle its layouts on/off (at least one layout overall must stay
 * enabled), pick other enabled languages as secondary suggestion sources, see
 * its dictionary status, and remove it. [onRemoved] pops back to the list once
 * the language is gone.
 */
@Composable
internal fun LanguageDetailScreen(
    langId: String,
    repository: SettingsRepository,
    settings: LiveSettings,
    onNavigate: (String) -> Unit,
    onRemoved: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val filesDir = context.filesDir
    val notifyDownload = rememberDownloadNotifier()
    val lang = LanguageRegistry.byId(langId)
    val removeThisLanguage: () -> Unit = {
        scope.launch {
            if (removeLanguage(context, repository, settings, langId)) onRemoved()
        }
    }

    // A shipped layout always validates, but an *edited* one is stored under the
    // same id and resolves in its place, so this list can hold a broken layout
    // too. Same gate as the custom list; switching off is never gated.
    LayoutsGroup(lang, settings, repository, scope, onNavigate)

    // A language can be wanted only for its words, on the keyboard of
    // another one: Banglish on English (#473), English on Swedish (#618).
    // Hidden, it stays on and keeps lending them, and the switcher has one
    // stop fewer.
    // Off without losing the downloads (#1484): out of the switcher and out of
    // every language's suggestions, as if removed, until it is switched back
    // on here or on the Languages screen. Not for the last language on.
    val languageOff = settings.watch { langId in it.languagesOff }
    val othersOn = settings.watch { s -> s.enabledLanguages.any { it.id != langId } }
    SettingsGroup(stringResource(R.string.languages_picker_hidden_group)) {
        item(visible = othersOn || languageOff) {
            ToggleSetting(
                R.string.languages_off_title,
                stringResource(R.string.languages_off_subtitle),
                !languageOff,
                info = stringResource(R.string.languages_off_info, lang.englishName),
                default = true,
            ) { on ->
                scope.launch {
                    if (on) {
                        switchLanguageOn(repository, settings, langId)
                    } else if (switchLanguageOff(repository, settings, langId)) {
                        onRemoved()
                    }
                }
            }
        }
        item(level = SettingLevel.STANDARD) {
            ToggleSetting(
                R.string.languages_picker_hidden_title,
                stringResource(R.string.languages_picker_hidden_subtitle),
                settings.watch { langId in it.layoutBehavior.pickerHiddenLanguages },
                info = stringResource(R.string.languages_picker_hidden_info, lang.englishName),
                default = false,
            ) { scope.launch { repository.setLanguageHiddenFromPicker(langId, it) } }
        }
    }

    // Autocorrect per language (#802): English corrected and romanized
    // Bengali kept as typed, on the same phone. Hidden, group and all, while
    // the global switch is off, which still rules every language; the row
    // keeps its own answer for when that comes back on.
    val autocorrectOn = settings.watch { it.correction.enabled }
    SettingsGroup(stringResource(R.string.languages_autocorrect_group)) {
        item(visible = autocorrectOn) {
            ToggleSetting(
                R.string.languages_autocorrect_title,
                stringResource(R.string.languages_autocorrect_subtitle),
                settings.watch { langId !in it.correction.offLanguages },
                info = stringResource(R.string.languages_autocorrect_info, lang.englishName),
                default = true,
            ) { scope.launch { repository.setAutocorrectForLanguage(langId, it) } }
        }
    }

    // The space after a picked suggestion, per language the same way (#813):
    // Bangla words take their case markers and suffixes straight after the
    // pick, so the space only gets in the way there.
    val autoSpaceOn = settings.watch { it.suggestionStrip.autoSpaceAfterSuggestion }
    SettingsGroup(stringResource(R.string.languages_spacing_group)) {
        item(visible = autoSpaceOn, level = SettingLevel.STANDARD) {
            ToggleSetting(
                R.string.languages_space_after_suggestion_title,
                stringResource(R.string.languages_space_after_suggestion_subtitle),
                settings.watch { langId !in it.suggestionStrip.spaceAfterSuggestionOffLangs },
                info = stringResource(R.string.languages_space_after_suggestion_info, lang.englishName),
                default = langId !in DefaultSpaceAfterSuggestionOffLangs,
            ) { scope.launch { repository.setAutoSpaceAfterSuggestionForLanguage(langId, it) } }
        }
    }

    // The strip's text size, per language (#1480): Chinese read through a font
    // with Pinyin over the characters wants larger candidates than the English
    // typed beside it. Follows Appearance › Toolbar until moved; the row's
    // reset puts it back to following.
    val ownTextScale = settings.watch { it.suggestionStrip.textScaleByLang[langId] }
    val globalTextScale = settings.watch { it.suggestionStrip.textScale }
    val textScalePercent = stringResource(R.string.typing_value_percent)
    val followGlobalTextScale: () -> Unit = {
        scope.launch { repository.setSuggestionTextScaleForLanguage(langId, null) }
    }
    SettingsGroup(stringResource(R.string.languages_suggestion_text_group)) {
        item(level = SettingLevel.STANDARD) {
            SliderSetting(
                R.string.appearance_suggestion_text_size_title,
                subtitle = if (ownTextScale != null) {
                    stringResource(R.string.languages_suggestion_text_size_own, lang.englishName)
                } else {
                    stringResource(R.string.languages_suggestion_text_size_global)
                },
                value = ownTextScale ?: globalTextScale,
                range = SuggestionTextScaleRange,
                display = { textScalePercent.format((it * 100).roundToInt()) },
                info = stringResource(R.string.languages_suggestion_text_size_info, lang.englishName),
                default = globalTextScale,
                onReset = if (ownTextScale != null) followGlobalTextScale else null,
            ) { scope.launch { repository.setSuggestionTextScaleForLanguage(langId, it) } }
        }
    }

    // The smart punctuation key, per language the same way: the model reads
    // some languages thinly, and one it never saw gets a guess from the words
    // it half knows. Only while the Typing switch is on, which rules them all.
    val smartPunctuationOn = settings.watch { it.autoText.smartPunctuation }
    SettingsGroup(stringResource(R.string.languages_punctuation_group)) {
        item(visible = smartPunctuationOn, level = SettingLevel.STANDARD) {
            ToggleSetting(
                R.string.languages_smart_punctuation_title,
                stringResource(R.string.languages_smart_punctuation_subtitle),
                settings.watch { langId !in it.autoText.smartPunctuationOffLangs },
                info = stringResource(R.string.languages_smart_punctuation_info, lang.englishName),
                default = true,
            ) { scope.launch { repository.setSmartPunctuationForLanguage(langId, it) } }
        }
    }

    LanguageGlideRadiiGroup(langId, lang.englishName, settings, repository, scope)

    // Fancy Text: the style the one fancy layout draws and types. The strip
    // over the keys switches it too; this row makes it discoverable from
    // Settings and readable as a plain list.
    if (langId == "fancy") {
        SettingsGroup(stringResource(R.string.languages_fancy_style_title)) {
            item(level = SettingLevel.STANDARD) {
                // Read so the options are drawn again when a font of the
                // user's own is added; the table itself is not snapshot state.
                settings.watch { it.layoutBehavior.customFancyFonts }
                settings.watch { it.layoutBehavior.zalgoStyles }
                ChoiceSetting(
                    R.string.languages_fancy_style_row_title,
                    subtitle = stringResource(R.string.languages_fancy_style_row_subtitle),
                    options = FancyStyles.all.map { it to it.sample },
                    selected = FancyStyles.byId(settings.watch { it.layoutBehavior.fancyStyleId })
                        ?: FancyStyles.all.first(),
                    default = FancyStyles.byId(SettingsDefaults.layoutBehavior.fancyStyleId)
                        ?: FancyStyles.all.first(),
                    info = stringResource(R.string.languages_fancy_style_row_info),
                ) { scope.launch { repository.setFancyStyle(it.id) } }
            }
        }
        ZalgoStylesGroup(repository, settings)
        CustomFancyFontsGroup(repository, settings)
        FancyStyleArrangementGroup(repository, settings)
    }

    // Vietnamese tone marking. One answer for both boards: Telex and VNI are
    // two spellings of the same request, and someone switching between them
    // means the same thing by both.
    if (langId == "vi") {
        SettingsGroup(stringResource(R.string.languages_vietnamese_tones_title)) {
            item(level = SettingLevel.STANDARD) {
                ToggleSetting(
                    R.string.languages_vietnamese_old_tones_title,
                    stringResource(R.string.languages_vietnamese_old_tones_subtitle),
                    settings.watch { it.vietnamese.oldToneStyle },
                    info = stringResource(R.string.languages_vietnamese_old_tones_info),
                    default = SettingsDefaults.vietnamese.oldToneStyle,
                ) { scope.launch { repository.setVietnameseOldToneStyle(it) } }
            }
            item(level = SettingLevel.STANDARD) {
                ToggleSetting(
                    R.string.languages_vietnamese_strict_tones_title,
                    stringResource(R.string.languages_vietnamese_strict_tones_subtitle),
                    settings.watch { it.vietnamese.strictTones },
                    info = stringResource(R.string.languages_vietnamese_strict_tones_info),
                    default = SettingsDefaults.vietnamese.strictTones,
                ) { scope.launch { repository.setVietnameseStrictTones(it) } }
            }
            item(level = SettingLevel.ADVANCED) {
                ToggleSetting(
                    R.string.languages_vietnamese_restore_marks_title,
                    stringResource(R.string.languages_vietnamese_restore_marks_subtitle),
                    settings.watch { it.vietnamese.restoreMarks },
                    info = stringResource(R.string.languages_vietnamese_restore_marks_info),
                    default = SettingsDefaults.vietnamese.restoreMarks,
                ) { scope.launch { repository.setVietnameseRestoreMarks(it) } }
            }
            item(level = SettingLevel.STANDARD) {
                ChoiceSetting(
                    R.string.languages_vietnamese_bare_w_title,
                    subtitle = stringResource(R.string.languages_vietnamese_bare_w_subtitle),
                    info = stringResource(R.string.languages_vietnamese_bare_w_info),
                    options = VietnameseBareW.entries.map { it to stringResource(bareWLabelRes(it)) },
                    selected = settings.watch { it.vietnamese.bareW },
                    default = SettingsDefaults.vietnamese.bareW,
                    detail = { choice -> ChoiceDetail(stringResource(bareWDescRes(choice))) },
                ) { choice -> scope.launch { repository.setVietnameseBareW(choice) } }
            }
            item(level = SettingLevel.STANDARD) {
                ToggleSetting(
                    R.string.languages_vietnamese_forms_first_title,
                    stringResource(R.string.languages_vietnamese_forms_first_subtitle),
                    settings.watch { it.vietnamese.formsFirst },
                    info = stringResource(R.string.languages_vietnamese_forms_first_info),
                    default = SettingsDefaults.vietnamese.formsFirst,
                ) { scope.launch { repository.setVietnameseFormsFirst(it) } }
            }
        }
    }

    // Cluster deletion, for the languages whose script has clusters to delete.
    // Per language for the same reason numerals are: someone typing Bengali and
    // Hindi together may well want whole conjuncts gone in one and code points
    // in the other, and a single global switch made that impossible.
    if (ScriptRegistry[lang.script].composer == ComposerType.INDIC_CLUSTER) {
        val bengaliGlides = !settings.watch { it.suggestionStrip.bengaliVowelNoGlide }
        SettingsGroup(stringResource(R.string.languages_clusters_title)) {
            item(level = SettingLevel.STANDARD) {
                val sample = conjunctSample(lang.script)
                    ?: stringResource(R.string.languages_conjunct_sample_fallback)
                ToggleSetting(
                    R.string.languages_conjunct_backspace_title,
                    stringResource(R.string.languages_conjunct_backspace_subtitle, sample),
                    settings.watch { langId in it.conjunctBackspaceLanguages },
                    info = stringResource(
                        R.string.languages_conjunct_backspace_info,
                        lang.englishName,
                    ),
                    default = langId in SettingsDefaults.conjunctBackspaceLanguages,
                ) { scope.launch { repository.setConjunctBackspace(langId, it) } }
            }
            // Probhat and Jatiya give a vowel key the য়-glide after another
            // vowel; this makes a second press the independent vowel (#900).
            if (langId == "bn") {
                item(level = SettingLevel.ADVANCED) {
                    ToggleSetting(
                        R.string.languages_bengali_vowel_no_glide_title,
                        stringResource(R.string.languages_bengali_vowel_no_glide_subtitle),
                        settings.watch { it.suggestionStrip.bengaliVowelNoGlide },
                        info = stringResource(R.string.languages_bengali_vowel_no_glide_info),
                        default = SettingsDefaults.suggestionStrip.bengaliVowelNoGlide,
                    ) { scope.launch { repository.setBengaliVowelNoGlide(it) } }
                }
                item(visible = bengaliGlides, level = SettingLevel.ADVANCED) {
                    ToggleSetting(
                        R.string.languages_bengali_vowel_twice_title,
                        stringResource(R.string.languages_bengali_vowel_twice_subtitle),
                        settings.watch { it.suggestionStrip.bengaliVowelTwice },
                        info = stringResource(R.string.languages_bengali_vowel_twice_info),
                        default = SettingsDefaults.suggestionStrip.bengaliVowelTwice,
                    ) { scope.launch { repository.setBengaliVowelTwice(it) } }
                }
            }
        }
    }

    // A romanized language (Hinglish, Banglish) is dictated as the language
    // and written back in Latin letters (#948): the model that spells the
    // words its maps do not know is downloaded here, as well as beside
    // neural suggestions on the native language's page.
    if (RomanizedSpeech.spokenAs(langId)?.let(IndicXlitModels.LATIN::supports) == true) {
        SettingsGroup(stringResource(R.string.languages_romanized_dictation_group)) {
            item(level = SettingLevel.STANDARD) { RomanizedDictationModelRow(settings) }
        }
    }

    // Fixed spellings, for the languages that ship the lists. On by default:
    // it is what makes "table" commit টেবিল rather than তাবলে, and "tmr" তোমার
    // rather than ত্ম্র. Off is for the person who wants the letter-for-letter
    // reading and cannot otherwise get it, since the map outranks every other
    // suggestion source.
    //
    // The examples in these texts are Bengali, so the other languages get the
    // texts without them, and a word from their own list.
    val bengali = langId == PhoneticSchemes.BENGALI_LANGUAGE
    if (langId in SpellingMap.LANGUAGES) {
        SettingsGroup(stringResource(R.string.languages_spelling_map_title)) {
            item(level = SettingLevel.STANDARD) {
                ToggleSetting(
                    R.string.languages_spelling_map_row_title,
                    if (bengali) {
                        stringResource(R.string.languages_spelling_map_row_subtitle)
                    } else {
                        phoneSpelling(langId)?.let {
                            stringResource(R.string.languages_spelling_map_example_subtitle, SPELLING_EXAMPLE_WORD, it)
                        }
                    },
                    settings.watch { it.suggestionStrip.spellingMapEnabledFor(langId) },
                    info = stringResource(
                        if (bengali) R.string.languages_spelling_map_info else R.string.languages_spelling_map_other_info,
                        lang.englishName,
                    ),
                    default = SettingsDefaults.suggestionStrip.spellingMapEnabledFor(langId),
                ) { scope.launch { repository.setSpellingMapEnabled(langId, it) } }
            }
            // Sound-alike words from the dictionary: "asi" commits আছি. Off
            // commits exactly what the rules spell and leaves them in the strip.
            item(level = SettingLevel.ADVANCED) {
                ToggleSetting(
                    R.string.languages_phonetic_siblings_row_title,
                    stringResource(
                        if (bengali) {
                            R.string.languages_phonetic_siblings_row_subtitle
                        } else {
                            R.string.languages_phonetic_siblings_other_subtitle
                        },
                    ),
                    settings.watch { it.suggestionStrip.phoneticSiblingsEnabledFor(langId) },
                    info = stringResource(
                        if (bengali) R.string.languages_phonetic_siblings_info else R.string.languages_phonetic_siblings_other_info,
                        lang.englishName,
                    ),
                    default = SettingsDefaults.suggestionStrip.phoneticSiblingsEnabledFor(langId),
                ) { scope.launch { repository.setPhoneticSiblingsEnabled(langId, it) } }
            }
            // The words before: "kam" is کم or کام by what came before it.
            // Reads the user's own word pairs and the language's corpus pack;
            // off ranks a word the same anywhere in a sentence.
            item(level = SettingLevel.ADVANCED) {
                ToggleSetting(
                    R.string.languages_phonetic_context_row_title,
                    stringResource(R.string.languages_phonetic_context_row_subtitle),
                    settings.watch { it.suggestionStrip.phoneticContextEnabledFor(langId) },
                    info = stringResource(
                        R.string.languages_phonetic_context_info,
                        lang.englishName,
                    ),
                    default = SettingsDefaults.suggestionStrip.phoneticContextEnabledFor(langId),
                ) { scope.launch { repository.setPhoneticContextEnabled(langId, it) } }
            }
        }
    }

    // Key hints, for a language typed phonetically. Here rather than on the Key
    // press screen because it is the one setting on that screen that means
    // nothing to most boards: it exists because a phonetic layout wears a roman
    // grid, so its keys never say what they write, and that is a fact about the
    // language you picked rather than about how you press a key.
    //
    // Gated on an *enabled* transliterating layout rather than on the language:
    // someone typing Bengali on Probhat alone has Bengali keys in front of them
    // and nothing to hint.
    //
    // Khipro's grid is roman too, so it gets the hints; the key map and the
    // phonetic strip below are Avro's and stay with an Avro-style layout.
    val composers = settings.watch { s ->
        s.enabledLayoutIds.mapNotNullTo(HashSet()) { id ->
            resolveLayout(s.customLayouts, id).takeIf { it.langId == langId }?.composerType()
        }
    }
    val phonetic = ComposerType.TRANSLITERATE in composers
    // An imported m17n method (ITRANS, InScript, Tamil99) is a roman grid too,
    // and so is a jquery.ime method, shipped or imported (Mozhi, Nepali
    // transliteration); the hints are how it says what its keys write. Only
    // the hints: the key map and strip below are Avro's.
    val rulesMethod = settings.watch { s ->
        s.enabledLayoutIds.any { id ->
            resolveLayout(s.customLayouts, id).let {
                it.langId == langId &&
                    (it.inputMethod?.kind == InputMethodKind.RULES || it.inputMethod?.kind == InputMethodKind.REGEX)
            }
        }
    }
    val khipro = ComposerType.KHIPRO in composers || ComposerType.KHIPRO_DARK in composers
    val transliterating = phonetic || rulesMethod || khipro || ComposerType.BORNO_PHONETIC in composers
    if (transliterating) {
        SettingsGroup(stringResource(R.string.languages_translit_hints_title)) {
            item(level = SettingLevel.STANDARD) {
                ChoiceSetting(
                    R.string.languages_translit_hints_row_title,
                    subtitle = stringResource(
                        R.string.languages_translit_hints_row_subtitle,
                        lang.englishName,
                    ),
                    options = listOf(
                        TransliterationHintMode.OFF to
                            stringResource(R.string.languages_translit_hints_off_label),
                        TransliterationHintMode.ADDED to
                            stringResource(R.string.languages_translit_hints_added_label),
                        TransliterationHintMode.CLUSTER to
                            stringResource(R.string.languages_translit_hints_cluster_label),
                    ),
                    selected = settings.watch { it.layoutBehavior.transliterationHints },
                    info = stringResource(
                        if (bengali) R.string.languages_translit_hints_info else R.string.languages_translit_hints_other_info,
                        lang.englishName,
                    ),
                    default = SettingsDefaults.layoutBehavior.transliterationHints,
                    detail = { mode -> ChoiceDetail(stringResource(translitHintDescRes(mode))) },
                ) { scope.launch { repository.setTransliterationHints(it) } }
            }
        }
        // The whole key map, for the letters no hint can teach: a hint shows
        // what the next key writes, never which key writes ঁ.
        if (phonetic) PhoneticKeyMapGroup(langId) { uriHandler.openUri(it) }
        // The strip of a phonetic layout (Avro, Hindi phonetic) can keep the
        // word as typed and its transliteration in the first two chips, with
        // the suggestions after them. Other transliterating layouts (Hangul,
        // Telex) commit their composer's output directly and have no such
        // strip, so they get no row.
        if (phonetic && PhoneticSchemes.forLanguage(langId) != null) {
            PhoneticStripGroup(langId, lang.englishName, settings, repository, scope)
        }
        // Khipro's strip has a chip of its own: the keys as pressed (#772).
        if (khipro) {
            SettingsGroup(stringResource(R.string.languages_phonetic_strip_title)) {
                item(level = SettingLevel.ADVANCED) {
                    ToggleSetting(
                        R.string.languages_raw_keys_chip_title,
                        stringResource(R.string.languages_raw_keys_chip_subtitle),
                        settings.watch { it.suggestionStrip.rawKeysChipFor(langId) },
                        info = stringResource(R.string.languages_raw_keys_chip_info),
                        default = SettingsDefaults.suggestionStrip.rawKeysChipFor(langId),
                    ) { scope.launch { repository.setRawKeysChip(langId, it) } }
                }
            }
            KhiproSpecsGroup()
        }
    }

    // The `;` key moves on the two Khipro layouts as they ship. A layout of
    // the user's own that types through Khipro has its keys where the editor
    // put them, so alone it does not show the row. Composed on Bengali's page
    // whatever is turned on, and shown while one of the two is (#1112): a row
    // left out with an `if` was one that Show switched-off settings could not
    // grey in and the new settings walk could not find.
    if (langId == "bn") {
        val khiproGrid = settings.watch { s ->
            BuiltInLayouts.KHIPRO_ID in s.enabledLayoutIds || BuiltInLayouts.KHIPRO_DARK_ID in s.enabledLayoutIds
        }
        KhiproKeysGroup(khiproGrid, settings, repository, scope)
    }

    // Numerals are per language: Arabic can type ٠-٩ while English beside it
    // stays 0-9. Two options only — this language's own digits (stored as
    // [NumeralSystem.AUTO], which follows the language) or 0-9. The full list of
    // systems was there before and made no sense to offer: nobody writing
    // Bengali wants Persian digits, and every extra button was one more way to
    // get the keyboard into a state the user did not mean. A language whose own
    // digits are 0-9 has nothing to choose, so it gets no row at all.
    val nativeNumerals = lang.numeralSystem
    val numberRowOn = settings.watch { it.numberRow }
    if (nativeNumerals != NumeralSystem.LATIN) {
        SettingsGroup(stringResource(R.string.languages_numerals_title)) {
            item {
                val current = settings.watch { it.layoutBehavior.numeralSystemFor(langId) }
                ChoiceSetting(
                    R.string.languages_numeral_system_title,
                    subtitle = stringResource(
                        R.string.languages_numeral_system_subtitle,
                        lang.englishName,
                    ),
                    info = stringResource(
                        R.string.languages_numeral_system_info,
                        lang.englishName,
                        stringResource(nativeNumerals.labelRes),
                    ),
                    options = listOf(
                        NumeralSystem.AUTO to stringResource(nativeNumerals.labelRes),
                        NumeralSystem.LATIN to stringResource(NumeralSystem.LATIN.labelRes),
                    ),
                    // A value an older build stored (say Persian digits under
                    // Bengali) is not one of the two buttons. It reads as
                    // whichever of them it behaves like, so the row still shows
                    // the truth and one press writes a value from this list.
                    selected = if (resolveNumeralDigits(current, lang) == null) {
                        NumeralSystem.LATIN
                    } else {
                        NumeralSystem.AUTO
                    },
                    default = SettingsDefaults.layoutBehavior.numeralSystemFor(langId),
                ) { scope.launch { repository.setNumeralSystemForLanguage(langId, it) } }
            }
            // Gboard's Bangla: 0-9 over the letters, ০-৯ behind ?123.
            if (numberRowOn) {
                item(level = SettingLevel.STANDARD) {
                    ToggleSetting(
                        R.string.languages_other_digits_title,
                        stringResource(R.string.languages_other_digits_subtitle),
                        settings.watch { langId in it.layoutBehavior.otherDigitsOnSymbols },
                        info = stringResource(R.string.languages_other_digits_info),
                        default = langId in SettingsDefaults.layoutBehavior.otherDigitsOnSymbols,
                    ) { scope.launch { repository.setOtherDigitsOnSymbols(langId, it) } }
                }
            }
        }
    }

    // Which groups and rows these are depends on the other languages and on
    // which of them are picked; each row reads everything else itself.
    val others = settings.watch { s -> s.enabledLanguages.filter { it.id != langId } }
    if (others.isNotEmpty()) {
        val secondaries = settings.watch { it.secondaryLanguages[langId].orEmpty() }
        SettingsGroup(
            stringResource(R.string.languages_secondary_title),
            info = stringResource(R.string.languages_secondary_info, lang.englishName),
            level = SettingLevel.STANDARD,
        ) {
            for (other in others) {
                item {
                    ToggleSetting(other.displayName, null, other.id in secondaries) { on ->
                        scope.launch {
                            val secondaryLanguages = settings.value.secondaryLanguages
                            val cur = secondaryLanguages[langId].orEmpty()
                            val nextList = if (on) cur + other.id else cur - other.id
                            repository.setSecondaryLanguages(
                                secondaryLanguages + (langId to nextList.distinct()),
                            )
                        }
                    }
                }
            }
            // Only where the strip completes the letters typed: a phonetic
            // layout's readings are this language's words, and what it types.
            if (secondaries.isNotEmpty() && composers.any { it in SPELLING_COMPOSERS }) {
                item(level = SettingLevel.STANDARD) {
                    ToggleSetting(
                        R.string.languages_secondary_only_title,
                        stringResource(R.string.languages_secondary_only_subtitle),
                        settings.watch { langId in it.suggestionStrip.secondariesOnlyLangs },
                        info = stringResource(R.string.languages_secondary_only_info, lang.englishName),
                        default = langId in SettingsDefaults.suggestionStrip.secondariesOnlyLangs,
                    ) { scope.launch { repository.setSecondariesOnly(langId, it) } }
                }
            }
        }
        // English typed on this language's phonetic layout (Avro, Hindi
        // phonetic). Only with English picked just above: without it the rule
        // has no English to weigh, and these would be switches that do nothing.
        // Khipro has a switch of its own here (#986), shown while a Khipro
        // layout is on.
        val khiproEnglish = khipro && langId == "bn"
        if ((PhoneticSchemes.forLanguage(langId) != null || khiproEnglish) && "en" in secondaries) {
            SettingsGroup(stringResource(R.string.languages_phonetic_english_group)) {
                if (khiproEnglish) {
                    item(level = SettingLevel.STANDARD) {
                        ToggleSetting(
                            R.string.languages_khipro_english_title,
                            stringResource(R.string.languages_khipro_english_subtitle),
                            settings.watch { it.suggestionStrip.khiproEnglish },
                            info = stringResource(R.string.languages_khipro_english_info),
                            default = SettingsDefaults.suggestionStrip.khiproEnglish,
                        ) { scope.launch { repository.setKhiproEnglish(it) } }
                    }
                }
                item(level = SettingLevel.STANDARD) {
                    ToggleSetting(
                        R.string.languages_phonetic_english_title,
                        stringResource(R.string.languages_phonetic_english_subtitle),
                        settings.watch { it.suggestionStrip.phoneticEnglishFor(langId) },
                        info = stringResource(R.string.languages_phonetic_english_info, lang.englishName),
                        default = SettingsDefaults.suggestionStrip.phoneticEnglishFor(langId),
                    ) { scope.launch { repository.setPhoneticEnglish(langId, it) } }
                }
                item(level = SettingLevel.ADVANCED) {
                    ToggleSetting(
                        R.string.languages_phonetic_english_switch_title,
                        stringResource(R.string.languages_phonetic_english_switch_subtitle),
                        settings.watch { it.suggestionStrip.phoneticEnglishSwitch },
                        info = stringResource(R.string.languages_phonetic_english_switch_info),
                        default = SettingsDefaults.suggestionStrip.phoneticEnglishSwitch,
                    ) { scope.launch { repository.setPhoneticEnglishSwitch(it) } }
                }
            }
        }
    }

    // Bengali written as ANSI, the encoding of Bijoy and the SutonnyMJ fonts,
    // for fields set in one of those fonts. Allowing it puts the ANSI button
    // on the strip of every Bengali layout, and the button turns it on.
    if (langId == "bn") {
        val ansiAllowed = settings.watch { it.suggestionStrip.bengaliAnsiAllowed }
        SettingsGroup(stringResource(R.string.languages_ansi_group), level = SettingLevel.ADVANCED) {
            item {
                ToggleSetting(
                    R.string.languages_ansi_allowed_title,
                    stringResource(R.string.languages_ansi_allowed_subtitle),
                    ansiAllowed,
                    info = stringResource(R.string.languages_ansi_allowed_info),
                    default = SettingsDefaults.suggestionStrip.bengaliAnsiAllowed,
                ) { scope.launch { repository.setBengaliAnsiAllowed(it) } }
            }
            // Waits on the switch above like any dependent row, rather than
            // being left out, so Show switched-off settings can grey it in (#1112).
            item(visible = ansiAllowed) {
                ChoiceSetting(
                    R.string.languages_ansi_version_title,
                    subtitle = stringResource(R.string.languages_ansi_version_subtitle),
                    info = stringResource(R.string.languages_ansi_version_info),
                    options = BijoyAnsi.Version.entries.map {
                        it.number to stringResource(R.string.languages_ansi_version_option, it.number)
                    },
                    selected = BijoyAnsi.Version.of(settings.watch { it.suggestionStrip.bengaliAnsiVersion }).number,
                    default = SettingsDefaults.suggestionStrip.bengaliAnsiVersion,
                ) { scope.launch { repository.setBengaliAnsiVersion(it) } }
            }
        }
    }

    // Hindi in Kruti Dev, Tamil in Bamini, Punjabi in AnmolLipi (#1252): the
    // pre-Unicode fonts print and design work still runs on, offered the way
    // Bengali's ANSI is. Picking one puts its button on the language's strip.
    val legacyFonts = LegacyFonts.fontsFor(langId)
    if (legacyFonts.isNotEmpty()) {
        SettingsGroup(stringResource(R.string.languages_legacy_font_group), level = SettingLevel.ADVANCED) {
            item {
                ChoiceSetting(
                    R.string.languages_legacy_font_title,
                    subtitle = stringResource(R.string.languages_legacy_font_subtitle),
                    info = stringResource(R.string.languages_legacy_font_info),
                    options = listOf("" to stringResource(R.string.languages_legacy_font_off)) +
                        legacyFonts.map { font -> font.id to (legacyFontLabel(font)?.let { stringResource(it) } ?: font.title) },
                    // A script picked below shares the setting: Off here, then.
                    selected = settings.watch { s ->
                        s.suggestionStrip.legacyFonts[langId].orEmpty().takeIf { id -> LegacyFonts.Font.of(id)?.lipi == null }.orEmpty()
                    },
                    default = "",
                ) { id ->
                    // Off, while a script below holds the setting, is already true: leave that script be.
                    val held = LegacyFonts.Font.of(settings.value.suggestionStrip.legacyFonts[langId])
                    if (id.isNotEmpty() || held?.lipi == null) scope.launch { repository.setLegacyFont(langId, id) }
                }
            }
        }
    }

    // Sanskrit in IAST, Grantha, Kannada and the rest (vidyut-lipi): the same
    // output path, strip button and stored choice as the fonts above, so one
    // of the two is on at a time.
    val lipiScripts = LegacyFonts.scriptsFor(langId)
    if (lipiScripts.isNotEmpty() && Lipi.shipped) {
        SettingsGroup(stringResource(R.string.lipi_output_group), level = SettingLevel.ADVANCED) {
            item {
                ChoiceSetting(
                    R.string.lipi_output_title,
                    subtitle = stringResource(R.string.lipi_output_subtitle),
                    info = stringResource(R.string.lipi_output_info),
                    options = listOf("" to stringResource(R.string.lipi_output_off)) + lipiScripts.map { font -> font.id to font.title },
                    selected = settings.watch { s ->
                        s.suggestionStrip.legacyFonts[langId].orEmpty().takeIf { id -> LegacyFonts.Font.of(id)?.lipi != null }.orEmpty()
                    },
                    default = "",
                ) { id ->
                    // Devanagari, while a legacy font holds the setting, is the same: leave the font be.
                    val held = LegacyFonts.Font.of(settings.value.suggestionStrip.legacyFonts[langId])
                    if (id.isNotEmpty() || held == null || held.lipi != null) scope.launch { repository.setLegacyFont(langId, id) }
                }
            }
            item { LipiLibraryRow() }
        }
    }

    // Burmese written in Zawgyi, the font encoding much Burmese text is still
    // in, the same way: allowing it puts the Zawgyi button on the strip of
    // every Burmese layout, and the button turns it on. The key font is for
    // the phones Zawgyi users have, whose own Myanmar font may be a Zawgyi one.
    if (langId == "my") {
        val zawgyiAllowed = settings.watch { it.suggestionStrip.burmeseZawgyiAllowed }
        SettingsGroup(stringResource(R.string.languages_zawgyi_group)) {
            item(level = SettingLevel.STANDARD) {
                ToggleSetting(
                    R.string.languages_zawgyi_allowed_title,
                    stringResource(R.string.languages_zawgyi_allowed_subtitle),
                    zawgyiAllowed,
                    info = stringResource(R.string.languages_zawgyi_allowed_info),
                    default = SettingsDefaults.suggestionStrip.burmeseZawgyiAllowed,
                ) { scope.launch { repository.setBurmeseZawgyiAllowed(it) } }
            }
            // A dependent row, not one left out (#1112); see the ANSI version.
            item(visible = zawgyiAllowed, level = SettingLevel.ADVANCED) {
                ToggleSetting(
                    R.string.languages_zawgyi_key_font_title,
                    stringResource(R.string.languages_zawgyi_key_font_subtitle),
                    settings.watch { it.suggestionStrip.burmeseUnicodeKeyFont },
                    info = stringResource(R.string.languages_zawgyi_key_font_info),
                    default = SettingsDefaults.suggestionStrip.burmeseUnicodeKeyFont,
                ) { scope.launch { repository.setBurmeseUnicodeKeyFont(it) } }
            }
        }
    }

    // The word list, emoji keywords and word pairs, one row each, with the
    // Download all that fetches whatever of them is missing.
    DictionariesGroup(lang, settings, repository, scope, onNavigate)

    // Chinese/Japanese get a downloadable large conversion dictionary; Chinese
    // also gets fuzzy + Double Pinyin, all in one "… options" group.
    if (CjkDictCatalog.forLang(langId).isNotEmpty()) {
        CjkDictPackManager(langId, repository, settings, onNavigate)
    }

    // Chinese and Cantonese can convert on RIME instead (librime): the
    // engine choice, its library, schema packs, imports and compiling.
    if (RimeSchemaCatalog.forLang(langId).isNotEmpty()) {
        RimeEngineGroup(langId, repository, settings)
    }

    // Japanese can convert on Mozc instead: the engine choice, its library,
    // its dictionary and its learning.
    if (langId == "ja") {
        MozcEngineGroup(repository, settings)
    }

    // Chinese Zhuyin can convert on Chewing (libchewing) instead: the engine
    // choice, its library, its dictionary and its learning.
    if (langId == "zh") {
        ChewingEngineGroup(repository, settings)
    }

    // Removing the only language would leave nothing to type in, so it is only
    // offered when another language is enabled.
    if (settings.watch { it.enabledLanguages.size > 1 }) {
        SettingsGroup {
            item {
                OutlinedButton(
                    onClick = {
                        removeThisLanguage()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                ) { Text(stringResource(R.string.languages_remove_action, lang.englishName)) }
            }
        }
    }
}

/**
 * Download/delete row for one language's emoji dictionary.
 *
 * Simpler than [WordlistRow] because the payload is: no size tier (the whole
 * file is ~100 KB), and a determinate progress bar, since nothing stops the
 * transfer early. Shared with the Emoji keywords screen, so a language shows
 * the same state wherever it is looked at.
 */
@Composable
internal fun EmojiDictRow(entry: EmojiDictEntry) {
    val context = LocalContext.current
    val filesDir = context.filesDir
    val notifyDownload = rememberDownloadNotifier()
    val downloadName = stringResource(
        R.string.notify_download_emoji_names,
        LanguageRegistry.byId(entry.languageId).displayName,
    )
    val states by EmojiDictDownloadManager.states.collectAsState()
    LaunchedEffect(entry.languageId) { EmojiDictDownloadManager.refresh(filesDir) }
    val status = states[entry.languageId]
        ?: EmojiDictDownloadManager.DownloadStatus.NotDownloaded

    WmRow(
        title = stringResource(R.string.languages_emoji_keywords_title),
        icon = SettingsRowIcons[R.string.languages_emoji_keywords_title],
        supporting = {
            Text(
                when (status) {
                    is EmojiDictDownloadManager.DownloadStatus.Downloaded -> pluralStringResource(
                        R.plurals.languages_emoji_dict_downloaded,
                        status.emojiCount,
                        status.emojiCount,
                        formatBytes(status.sizeBytes),
                    )
                    EmojiDictDownloadManager.DownloadStatus.Queued ->
                        stringResource(R.string.languages_download_queued)
                    is EmojiDictDownloadManager.DownloadStatus.Downloading ->
                        stringResource(CommonR.string.common_downloading)
                    is EmojiDictDownloadManager.DownloadStatus.Failed ->
                        if (status.messageArg.isEmpty()) stringResource(status.messageRes)
                        else stringResource(status.messageRes, status.messageArg)
                    EmojiDictDownloadManager.DownloadStatus.NotDownloaded -> pluralStringResource(
                        R.plurals.languages_emoji_dict_download_size,
                        entry.emojiCount,
                        entry.emojiCount,
                        formatBytes(entry.approxGzBytes),
                    )
                },
                color = if (status is EmojiDictDownloadManager.DownloadStatus.Failed) {
                    MaterialTheme.colorScheme.error
                } else {
                    androidx.compose.ui.graphics.Color.Unspecified
                },
            )
        },
        swipeActions = if (status is EmojiDictDownloadManager.DownloadStatus.Downloaded) {
            listOf(
                deleteSwipeAction(stringResource(R.string.languages_emoji_dict_delete_desc)) {
                    EmojiDictDownloadManager.delete(filesDir, entry.languageId)
                },
            )
        } else {
            emptyList()
        },
        trailing = {
            when (status) {
                is EmojiDictDownloadManager.DownloadStatus.Downloaded ->
                    IconButton(
                        onClick = { EmojiDictDownloadManager.delete(filesDir, entry.languageId) },
                    ) {
                        Icon(
                            Icons.Outlined.Delete,
                            contentDescription = stringResource(
                                R.string.languages_emoji_dict_delete_desc,
                            ),
                        )
                    }
                EmojiDictDownloadManager.DownloadStatus.Queued,
                is EmojiDictDownloadManager.DownloadStatus.Downloading,
                ->
                    IconButton(
                        onClick = { EmojiDictDownloadManager.cancel(entry.languageId) },
                    ) {
                        Icon(
                            Icons.Outlined.Close,
                            contentDescription = stringResource(
                                R.string.languages_cancel_download_desc,
                            ),
                        )
                    }
                EmojiDictDownloadManager.DownloadStatus.NotDownloaded,
                is EmojiDictDownloadManager.DownloadStatus.Failed,
                -> if (InternetPermission.granted) TextButton(
                    onClick = {
                        EmojiDictDownloadManager.start(filesDir, entry)
                        notifyDownload(
                            entry.languageId,
                            downloadName,
                            DownloadProgressFlows.emojiDict(context, entry.languageId),
                        )
                    },
                ) {
                    Text(
                        if (status is EmojiDictDownloadManager.DownloadStatus.Failed) {
                            stringResource(CommonR.string.common_retry)
                        } else {
                            stringResource(CommonR.string.common_download)
                        },
                    )
                }
            }
        },
        modifier = Modifier.padding(horizontal = 4.dp),
    )
    val downloading = status as? EmojiDictDownloadManager.DownloadStatus.Downloading
    if (downloading != null) {
        LinearProgressIndicator(
            progress = {
                if (downloading.totalBytes > 0) {
                    (downloading.bytes.toFloat() / downloading.totalBytes).coerceIn(0f, 1f)
                } else {
                    0f
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
        )
    }
}

/**
 * The packs a FlorisBoard language pack can fill: the shape-based schemes this
 * app has composers for. Zhengma and the rest are in those files too and have
 * nowhere to go here.
 */
private val FLEX_FILLABLE_PACKS = setOf("cangjie", "stroke", "wubi")

/**
 * Download/delete rows for a language's [CjkDictCatalog] packs, driven by the
 * process-level [CjkDictDownloadManager] so progress survives navigation. The
 * pack replaces the small bundled dictionary once fetched (the service reloads
 * on the next field focus). A pack with no hosting URL yet shows "Not available
 * yet" with its download disabled.
 */
/** The composers that write the letters typed, whose strip completes them, rather than read them as another script. */
private val SPELLING_COMPOSERS = setOf(
    ComposerType.NONE, ComposerType.DEAD_KEY, ComposerType.INDIC_CLUSTER, ComposerType.HANGUL,
    ComposerType.TELEX, ComposerType.VNI,
)

/** Languages whose packs convert nothing as you type, so the candidate rows have nothing to do. */
private val NO_CONVERSION_LANGUAGES = setOf("ko", "braille", "he", "ar", "tr", "ru")

@Composable
private fun CjkDictPackManager(
    langId: String,
    repository: SettingsRepository,
    settings: LiveSettings,
    onNavigate: (String) -> Unit,
) {
    val context = LocalContext.current
    val filesDir = context.filesDir
    val scope = rememberCoroutineScope()
    val notifyDownload = rememberDownloadNotifier()
    val states by CjkDictDownloadManager.states.collectAsState()
    LaunchedEffect(langId) { CjkDictDownloadManager.refresh(filesDir) }

    // Whatever the last FlorisBoard language-pack import had to say, shown in
    // place of the row's subtitle. A pack is a large file and a silent button
    // would read as one that did nothing.
    var flexMessage by remember { mutableStateOf<String?>(null) }
    var flexBusy by remember { mutableStateOf(false) }
    val flexLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        flexBusy = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        FlexLanguagePack.import(input, filesDir, context.cacheDir)
                    }
                }.getOrNull() ?: FlexLanguagePack.Result.Unreadable
            }
            flexBusy = false
            flexMessage = when (result) {
                is FlexLanguagePack.Result.Imported -> context.safeString(
                    R.string.languages_cjk_flex_import_done,
                    result.schema,
                    result.rows,
                )
                is FlexLanguagePack.Result.NoUsableTable -> context.safeString(
                    R.string.languages_cjk_flex_import_unusable,
                    result.schemas.joinToString(", "),
                )
                FlexLanguagePack.Result.NotALanguagePack ->
                    context.getString(R.string.languages_cjk_flex_import_not_a_pack)
                FlexLanguagePack.Result.Unreadable ->
                    context.getString(R.string.languages_cjk_flex_import_unreadable)
            }
            // A new pack on disk changes the state token, and the row above has
            // to notice it without a trip out of the screen and back.
            CjkDictDownloadManager.refresh(filesDir)
        }
    }

    // Named from the registry rather than an if-chain, so a new CJK language
    // does not silently inherit another language's heading.
    val groupTitle = stringResource(
        R.string.languages_cjk_options_title,
        LanguageRegistry.byId(langId).englishName,
    )
    // What decides which rows the groups hold; each row reads its own value.
    val traditional = settings.watch { it.cjk.traditionalOutput }
    val fuzzyOn = settings.watch { it.cjk.pinyinFuzzy }
    val fuzzyPairsChanged = settings.watch { it.cjk.pinyinFuzzyPairs != PinyinFuzzy.ALL_PAIRS }
    val doublePinyinOn = settings.watch { it.cjk.pinyinDoublePinyin != DoublePinyinScheme.OFF }
    SettingsGroup(
        groupTitle,
        info = stringResource(
            when (langId) {
                "braille" -> R.string.languages_braille_download_info
                "he" -> R.string.languages_nikud_download_info
                "ar" -> if (ArabicTashkeel.supported) R.string.languages_ar_download_info else R.string.languages_hunspell_ar_download_info
                "tr" -> R.string.languages_hunspell_tr_download_info
                "ru" -> R.string.languages_ru_yo_download_info
                else -> R.string.languages_cjk_download_info
            },
        ),
    ) {
        for (pack in CjkDictCatalog.forLang(langId)) {
            // A model for a library this phone can't have is 88 MB of nothing.
            if (pack.id == KoreanSpacing.PACK_ID && !KoreanSpacing.supported) continue
            if (pack.id == HebrewNikud.PACK_ID && !HebrewNikud.supported) continue
            if (pack.id == ArabicTashkeel.PACK_ID && !ArabicTashkeel.supported) continue
            item {
                val status = states[pack.id] ?: CjkDictDownloadManager.DownloadStatus.NotDownloaded
                val packName = stringResource(pack.displayNameRes)
                WmRow(
                    title = stringResource(pack.displayNameRes),
                    subtitle = packStatusLabel(pack, status),
                    swipeActions = if (status == CjkDictDownloadManager.DownloadStatus.Downloaded) {
                        listOf(
                            deleteSwipeAction(stringResource(R.string.languages_cjk_delete_desc, packName)) {
                                CjkDictDownloadManager.delete(filesDir, pack)
                            },
                        )
                    } else {
                        emptyList()
                    },
                    trailing = {
                        when (status) {
                            is CjkDictDownloadManager.DownloadStatus.Downloading ->
                                IconButton(onClick = { CjkDictDownloadManager.cancel() }) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(24.dp),
                                        strokeWidth = 2.dp,
                                    )
                                }
                            CjkDictDownloadManager.DownloadStatus.Downloaded ->
                                IconButton(onClick = { CjkDictDownloadManager.delete(filesDir, pack) }) {
                                    Icon(
                                        Icons.Outlined.Delete,
                                        contentDescription = stringResource(
                                            R.string.languages_cjk_delete_desc,
                                            stringResource(pack.displayNameRes),
                                        ),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            // The three states with nothing on disk to act on, so
                            // all three offer the same button; the label below is
                            // what separates resuming from starting. Listed rather
                            // than left to an `else` so a new status has to say
                            // which button it belongs under.
                            CjkDictDownloadManager.DownloadStatus.NotDownloaded,
                            is CjkDictDownloadManager.DownloadStatus.Paused,
                            is CjkDictDownloadManager.DownloadStatus.Failed,
                            -> TextButton(
                                enabled = pack.available && InternetPermission.granted && !CjkDictDownloadManager.isBusy,
                                onClick = {
                                    CjkDictDownloadManager.start(filesDir, pack)
                                    notifyDownload(
                                        pack.id,
                                        packName,
                                        DownloadProgressFlows.cjkDict(context, pack.id),
                                    )
                                },
                            ) {
                                Text(
                                    if (status is CjkDictDownloadManager.DownloadStatus.Paused) {
                                        stringResource(R.string.languages_resume_action)
                                    } else {
                                        stringResource(CommonR.string.common_download)
                                    },
                                )
                            }
                        }
                    },
                )
            }
        }

        // A FlorisBoard language pack holds the same shape-based tables the
        // Cangjie, stroke and Wubi packs above do, so somebody arriving with one can
        // fill them without a download. Only offered for the language whose
        // packs those are.
        item(visible = CjkDictCatalog.forLang(langId).any { it.id in FLEX_FILLABLE_PACKS }, level = SettingLevel.STANDARD, waitsOnSetting = false) {
            WmRow(
                title = stringResource(R.string.languages_cjk_flex_import_title),
                icon = SettingsRowIcons[R.string.languages_cjk_flex_import_title],
                subtitle = flexMessage ?: stringResource(R.string.languages_cjk_flex_import_subtitle),
                trailing = {
                    TextButton(
                        enabled = !flexBusy,
                        onClick = { flexLauncher.launch(FlexLanguagePack.IMPORT_MIME_TYPES) },
                    ) { Text(stringResource(CommonR.string.common_import)) }
                },
            )
        }

        // Traditional output suits both Chinese (Taiwan) and Cantonese (Hong Kong),
        // so unlike the pinyin options below it is not gated to zh alone. Japanese
        // candidates never pass through the conversion, and the value is shared
        // with Chinese, so the row stays off its screen (#607).
        val hanLang = langId == "zh" || langId == "yue"
        item(visible = hanLang, level = SettingLevel.STANDARD, waitsOnSetting = false) {
            ToggleSetting(
                R.string.languages_cjk_traditional_title,
                stringResource(R.string.languages_cjk_traditional_subtitle),
                traditional,
                info = stringResource(R.string.languages_cjk_traditional_info),
                default = SettingsDefaults.cjk.traditionalOutput,
            ) { on -> scope.launch { repository.setCjkTraditionalOutput(on) } }
        }

        // The switch above, one tap from the keys (#962): for someone who
        // writes in both scripts, not only in the other one.
        item(visible = hanLang, level = SettingLevel.STANDARD, waitsOnSetting = false) {
            ToggleSetting(
                R.string.languages_cjk_traditional_button_title,
                stringResource(R.string.languages_cjk_traditional_button_subtitle),
                settings.watch { it.cjk.traditionalButton },
                default = SettingsDefaults.cjk.traditionalButton,
                info = stringResource(R.string.languages_cjk_traditional_button_info),
            ) { on -> scope.launch { repository.setCjkTraditionalButton(on) } }
        }

        // #973: the reading underlined in the app's field, as Gboard and
        // Sogou have it, or only on the strip, as fcitx5 has it. Shared by
        // Chinese and Cantonese, like the two rows above.
        item(visible = hanLang, level = SettingLevel.STANDARD, waitsOnSetting = false) {
            ToggleSetting(
                R.string.languages_cjk_reading_in_field_title,
                stringResource(R.string.languages_cjk_reading_in_field_subtitle),
                settings.watch { it.cjk.readingInField },
                info = stringResource(R.string.languages_cjk_reading_in_field_info),
                default = SettingsDefaults.cjk.readingInField,
            ) { on -> scope.launch { repository.setCjkReadingInField(on) } }
        }

        // #973: what a language switch does with a reading not yet converted.
        item(visible = hanLang, level = SettingLevel.ADVANCED, waitsOnSetting = false) {
            ChoiceSetting(
                R.string.languages_cjk_reading_on_switch_title,
                options = ReadingOnSwitch.entries.map { it to stringResource(readingOnSwitchLabelRes(it)) },
                selected = settings.watch { it.cjk.readingOnSwitch },
                default = SettingsDefaults.cjk.readingOnSwitch,
                detail = { choice -> ChoiceDetail(stringResource(readingOnSwitchDescRes(choice))) },
                info = stringResource(R.string.languages_cjk_reading_on_switch_info),
            ) { choice -> scope.launch { repository.setCjkReadingOnSwitch(choice) } }
        }

        // Taiwan and Hong Kong each prefer some character forms of their own
        // (為, 説). Taiwan wording also swaps vocabulary (出租車 → 計程車), so
        // it is a separate choice and never the plain Taiwan one (#641). Only
        // worth showing once the toggle above is on.
        item(visible = hanLang && traditional, level = SettingLevel.ADVANCED, waitsOnSetting = hanLang) {
            ChoiceSetting(
                R.string.languages_cjk_region_title,
                info = stringResource(R.string.languages_cjk_region_info),
                options = HanVariant.HanRegion.entries.map { it to stringResource(cjkRegionLabelRes(it)) },
                selected = settings.watch { it.cjk.hanRegion },
                default = SettingsDefaults.cjk.hanRegion,
                detail = { region -> ChoiceDetail(stringResource(cjkRegionDescRes(region))) },
            ) { region -> scope.launch { repository.setCjkHanRegion(region) } }
        }

        // Cantonese-only: the sound mergers most Hong Kong speakers have, and
        // therefore spell — without this, someone who says 你 as lei5 types `lei`
        // and the dictionary (which files it under nei5) offers nothing at all.
        item(visible = langId == "yue", waitsOnSetting = false) {
            ToggleSetting(
                R.string.languages_cjk_lazy_title,
                stringResource(R.string.languages_cjk_lazy_subtitle),
                settings.watch { it.cjk.jyutpingLazy },
                default = SettingsDefaults.cjk.jyutpingLazy,
                info = stringResource(R.string.languages_cjk_lazy_info),
            ) { on -> scope.launch { repository.setJyutpingLazy(on) } }
        }

        // Korean-only: the library behind Fix spacing, beside the model row above.
        item(visible = langId == "ko" && KoreanSpacing.supported, waitsOnSetting = false) {
            val module by FeatureModules.kiwi.state.collectAsState()
            WmRow(
                title = stringResource(R.string.languages_kiwi_library_title),
                icon = SettingsRowIcons[R.string.languages_kiwi_library_title],
                subtitle = stringResource(
                    when (module) {
                        ModuleState.Installed -> R.string.languages_kiwi_library_ready
                        is ModuleState.Installing -> R.string.languages_kiwi_library_installing
                        is ModuleState.Missing -> R.string.languages_kiwi_library_missing
                    },
                ),
                trailing = {
                    if (module is ModuleState.Missing && InternetPermission.granted) {
                        TextButton(onClick = { FeatureModules.kiwi.requestInstall() }) {
                            Text(stringResource(CommonR.string.common_download))
                        }
                    }
                },
            )
        }

        // Korean-only: Hanja is a second writing of the word, so it is asked for
        // rather than taking strip slots from everyone typing Hangul.
        item(visible = langId == "ko", waitsOnSetting = false) {
            ToggleSetting(
                R.string.languages_cjk_hanja_title,
                stringResource(R.string.languages_cjk_hanja_subtitle),
                settings.watch { it.cjk.hanjaSuggestions },
                info = stringResource(R.string.languages_cjk_hanja_info),
                default = SettingsDefaults.cjk.hanjaSuggestions,
            ) { on -> scope.launch { repository.setHanjaSuggestions(on) } }
        }

        // Turkish and Arabic: the library that reads their Hunspell pack, beside its row above.
        item(visible = HunspellRulesPack.forLang(langId) != null && HunspellRuntime.shipped, waitsOnSetting = false) {
            val module by HunspellRuntime.moduleState.collectAsState()
            WmRow(
                title = stringResource(R.string.languages_hunspell_tr_library_title),
                icon = SettingsRowIcons[R.string.languages_hunspell_tr_library_title],
                subtitle = stringResource(
                    when (module) {
                        ModuleState.Installed ->
                            if (langId == "ar") R.string.languages_hunspell_ar_library_ready else R.string.languages_hunspell_tr_library_ready
                        is ModuleState.Installing -> R.string.languages_kiwi_library_installing
                        is ModuleState.Missing ->
                            if (langId == "ar") R.string.languages_hunspell_ar_library_missing else R.string.languages_hunspell_tr_library_missing
                    },
                ),
                trailing = {
                    if (module is ModuleState.Missing && InternetPermission.granted) {
                        TextButton(onClick = { HunspellRuntime.requestModule() }) {
                            Text(stringResource(CommonR.string.common_download))
                        }
                    }
                },
            )
        }

        // Hebrew and Arabic: the runtime behind adding their marks, beside the model row above.
        item(visible = (langId == "he" && HebrewNikud.supported) || (langId == "ar" && ArabicTashkeel.supported), waitsOnSetting = false) {
            val module by FeatureModules.onnx.state.collectAsState()
            WmRow(
                title = stringResource(R.string.languages_nikud_library_title),
                icon = SettingsRowIcons[R.string.languages_nikud_library_title],
                subtitle = stringResource(
                    when (module) {
                        ModuleState.Installed ->
                            if (langId == "ar") R.string.languages_tashkeel_library_ready else R.string.languages_nikud_library_ready
                        is ModuleState.Installing -> R.string.languages_kiwi_library_installing
                        is ModuleState.Missing ->
                            if (langId == "ar") R.string.languages_tashkeel_library_missing else R.string.languages_nikud_library_missing
                    },
                ),
                trailing = {
                    if (module is ModuleState.Missing && InternetPermission.granted) {
                        TextButton(onClick = { FeatureModules.onnx.requestInstall() }) {
                            Text(stringResource(CommonR.string.common_download))
                        }
                    }
                },
            )
        }

        // Braille-only: which contractions a word's cells are read with.
        item(visible = langId == "braille", waitsOnSetting = false) {
            val uncontracted = stringResource(R.string.languages_braille_table_uncontracted)
            ChoiceSetting(
                R.string.languages_braille_table_title,
                subtitle = stringResource(R.string.languages_braille_table_subtitle),
                options = listOf("" to uncontracted) + BrailleContracted.tables.map { it.id to it.label },
                selected = settings.watch { it.cjk.brailleTable },
                default = SettingsDefaults.cjk.brailleTable,
                info = stringResource(R.string.languages_braille_table_info),
            ) { table -> scope.launch { repository.setBrailleTable(table) } }
        }

        // Japanese-only: on the flick pad every ゛, ゜ and small kana is an extra
        // key, so かつこう is how がっこう gets typed. Romaji never sees this.
        item(visible = langId == "ja", level = SettingLevel.STANDARD, waitsOnSetting = false) {
            ToggleSetting(
                R.string.languages_cjk_loose_marks_title,
                stringResource(R.string.languages_cjk_loose_marks_subtitle),
                settings.watch { it.cjk.kanaLooseMarks },
                info = stringResource(R.string.languages_cjk_loose_marks_info),
                default = SettingsDefaults.cjk.kanaLooseMarks,
            ) { on -> scope.launch { repository.setKanaLooseMarks(on) } }
        }

        // Japanese-only: the old character forms (kyujitai), and the strip
        // button that flips them, the 繁 button's setting under its own name
        // here (#962).
        item(visible = langId == "ja", level = SettingLevel.STANDARD, waitsOnSetting = false) {
            ToggleSetting(
                R.string.languages_cjk_kyujitai_title,
                stringResource(R.string.languages_cjk_kyujitai_subtitle),
                settings.watch { it.cjk.kyujitaiOutput },
                info = stringResource(R.string.languages_cjk_kyujitai_info),
                default = SettingsDefaults.cjk.kyujitaiOutput,
            ) { on -> scope.launch { repository.setCjkKyujitaiOutput(on) } }
        }
        item(visible = langId == "ja", level = SettingLevel.STANDARD, waitsOnSetting = false) {
            ToggleSetting(
                R.string.languages_cjk_kyujitai_button_title,
                stringResource(R.string.languages_cjk_kyujitai_button_subtitle),
                settings.watch { it.cjk.traditionalButton },
                default = SettingsDefaults.cjk.traditionalButton,
                info = stringResource(R.string.languages_cjk_kyujitai_button_info),
            ) { on -> scope.launch { repository.setCjkTraditionalButton(on) } }
        }

        // Japanese-only: Backspace on an unconverted romaji reading (#1338).
        item(visible = langId == "ja", level = SettingLevel.STANDARD, waitsOnSetting = false) {
            ToggleSetting(
                R.string.languages_cjk_kana_backspace_title,
                stringResource(R.string.languages_cjk_kana_backspace_subtitle),
                settings.watch { it.cjk.kanaBackspace },
                info = stringResource(R.string.languages_cjk_kana_backspace_info),
                default = SettingsDefaults.cjk.kanaBackspace,
            ) { on -> scope.launch { repository.setKanaBackspace(on) } }
        }

        // Japanese-only: the flick pad takes repeated taps (あ → い → う) as
        // well as flicks, the keitai way; this keeps it to flicks.
        item(visible = langId == "ja", level = SettingLevel.STANDARD, waitsOnSetting = false) {
            ToggleSetting(
                R.string.languages_cjk_flick_only_title,
                stringResource(R.string.languages_cjk_flick_only_subtitle),
                settings.watch { it.cjk.kanaFlickOnly },
                info = stringResource(R.string.languages_cjk_flick_only_info),
                default = SettingsDefaults.cjk.kanaFlickOnly,
            ) { on -> scope.launch { repository.setKanaFlickOnly(on) } }
        }

        // Issue #341: Japanese and Chinese are spaced with the ideographic
        // space, twice the width of an ASCII one. Per language, since the two
        // conventions differ, and off until asked for.
        item(visible = langId !in NO_CONVERSION_LANGUAGES, level = SettingLevel.ADVANCED, waitsOnSetting = false) {
            ToggleSetting(
                R.string.languages_cjk_full_width_space_title,
                stringResource(R.string.languages_cjk_full_width_space_subtitle),
                settings.watch { langId in it.cjk.fullWidthSpaceLanguages },
                info = stringResource(R.string.languages_cjk_full_width_space_info),
                default = langId in SettingsDefaults.cjk.fullWidthSpaceLanguages,
            ) { on -> scope.launch { repository.setFullWidthSpace(langId, on) } }
        }

        // Issue #419: Japanese IMEs step through the candidates with the space
        // bar and type the highlighted one with Enter. Per language, and off
        // until asked for, since space committing the top pick is the habit
        // everyone typing here already has.
        item(visible = langId !in NO_CONVERSION_LANGUAGES, level = SettingLevel.ADVANCED, waitsOnSetting = false) {
            ToggleSetting(
                R.string.languages_cjk_space_steps_title,
                stringResource(R.string.languages_cjk_space_steps_subtitle),
                settings.watch { langId in it.cjk.spaceStepsCandidatesLanguages },
                info = stringResource(R.string.languages_cjk_space_steps_info),
                default = langId in SettingsDefaults.cjk.spaceStepsCandidatesLanguages,
            ) { on -> scope.launch { repository.setSpaceStepsCandidates(langId, on) } }
        }

    }
    // Chinese-only: fuzzy pinyin + Double Pinyin scheme, in a card of their own.
    if (langId == "zh") {
        SettingsGroup(
            stringResource(R.string.languages_cjk_pinyin_group_title),
            info = stringResource(R.string.languages_cjk_double_pinyin_info),
        ) {
            // Jianpin (简拼): the first letter of each syllable is enough, so
            // `wm` finds 我们. Every shipping Chinese IME does this by default
            // (#405). Under a Double Pinyin scheme a syllable is always two
            // keys, so the switch has nothing to abbreviate there.
            item(level = SettingLevel.STANDARD) {
                ToggleSetting(
                    R.string.languages_cjk_jianpin_title,
                    stringResource(R.string.languages_cjk_jianpin_subtitle),
                    settings.watch { it.cjk.pinyinJianpin },
                    info = stringResource(R.string.languages_cjk_jianpin_info),
                    default = SettingsDefaults.cjk.pinyinJianpin,
                ) { on -> scope.launch { repository.setPinyinJianpin(on) } }
            }
            // 联想: once a conversion lands, the strip offers what usually
            // comes next, from the word pairs and from the user's own habits.
            item {
                ToggleSetting(
                    R.string.languages_cjk_prediction_title,
                    stringResource(R.string.languages_cjk_prediction_subtitle),
                    settings.watch { it.cjk.pinyinPrediction },
                    info = stringResource(R.string.languages_cjk_prediction_info),
                    default = SettingsDefaults.cjk.pinyinPrediction,
                ) { on -> scope.launch { repository.setPinyinPrediction(on) } }
            }
            // rq / sj / xq for the date, time and weekday, v + a number for
            // Chinese numerals, the way Sogou and fcitx take them.
            item(level = SettingLevel.STANDARD) {
                ToggleSetting(
                    R.string.languages_cjk_shortcuts_title,
                    stringResource(R.string.languages_cjk_shortcuts_subtitle),
                    settings.watch { it.cjk.pinyinShortcuts },
                    info = stringResource(R.string.languages_cjk_shortcuts_info),
                    default = SettingsDefaults.cjk.pinyinShortcuts,
                ) { on -> scope.launch { repository.setPinyinShortcuts(on) } }
            }
            item(level = SettingLevel.STANDARD) {
                ToggleSetting(
                    R.string.languages_cjk_fuzzy_title,
                    stringResource(R.string.languages_cjk_fuzzy_subtitle),
                    fuzzyOn,
                    info = stringResource(R.string.languages_cjk_fuzzy_pairs_info),
                    default = SettingsDefaults.cjk.pinyinFuzzy,
                ) { on -> scope.launch { repository.setPinyinFuzzy(on) } }
            }
            // The eleven groups, individually. They were all-or-nothing, and
            // they are not one preference: the nasal endings are a regional
            // accent, while n↔l costs precision on every syllable starting with
            // either. Only drawn while fuzzy is on — off, they decide nothing.
            if (fuzzyOn) {
                for (pair in PinyinFuzzy.PAIRS) {
                    item(level = SettingLevel.ADVANCED) {
                        val on = settings.watch { pair.id in it.cjk.pinyinFuzzyPairs }
                        val label = pair.members.joinToString(" ↔ ")
                        WmRow(
                            title = label,
                            subtitle = stringResource(
                                if (pair.initial) {
                                    R.string.languages_cjk_fuzzy_pair_initial
                                } else {
                                    R.string.languages_cjk_fuzzy_pair_final
                                },
                            ),
                            trailing = {
                                Switch(
                                    checked = on,
                                    onCheckedChange = { checked ->
                                        scope.launch {
                                            repository.setPinyinFuzzyPair(pair.id, checked)
                                        }
                                    },
                                )
                            },
                        )
                    }
                }
                item(visible = fuzzyPairsChanged, level = SettingLevel.ADVANCED, waitsOnSetting = false) {
                    ActionRow(
                        title = R.string.languages_cjk_fuzzy_pairs_reset_title,
                        subtitle = null,
                        action = stringResource(CommonR.string.common_reset),
                    ) { scope.launch { repository.resetPinyinFuzzyPairs() } }
                }
            }
            item(level = SettingLevel.STANDARD) {
                val current = settings.watch { it.cjk.pinyinDoublePinyin }
                val customText = settings.watch { it.cjk.pinyinDoublePinyinCustom }
                ChoiceSetting(
                    R.string.languages_cjk_double_pinyin_title,
                    options = DoublePinyinScheme.entries.map { it to stringResource(it.displayNameRes) },
                    selected = current,
                    default = SettingsDefaults.cjk.pinyinDoublePinyin,
                    info = stringResource(R.string.languages_cjk_double_pinyin_info),
                ) { scheme ->
                    scope.launch {
                        if (scheme == DoublePinyinScheme.CUSTOM && customText.isBlank()) {
                            // Nothing written yet (#502): open the editor on the
                            // scheme the user types with now, a working table to
                            // change, rather than on an empty page that would
                            // leave the keyboard typing full Pinyin.
                            val base = current.takeIf { DoublePinyin.tableFor(it) != null } ?: DoublePinyinScheme.XIAOHE
                            val start = doublePinyinStartText(base, context.getString(base.displayNameRes)).orEmpty()
                            repository.setPinyinDoublePinyinCustom(start, select = true)
                            onNavigate(DOUBLE_PINYIN_CUSTOM_ROUTE)
                        } else {
                            repository.setPinyinDoublePinyin(scheme)
                        }
                    }
                }
            }
            item(visible = doublePinyinOn, level = SettingLevel.STANDARD) {
                ToggleSetting(
                    R.string.languages_cjk_double_pinyin_backspace_title,
                    stringResource(R.string.languages_cjk_double_pinyin_backspace_subtitle),
                    settings.watch { it.cjk.pinyinDoublePinyinBackspace },
                    info = stringResource(R.string.languages_cjk_double_pinyin_backspace_info),
                    default = SettingsDefaults.cjk.pinyinDoublePinyinBackspace,
                ) { on -> scope.launch { repository.setPinyinDoublePinyinBackspace(on) } }
            }
            // Always offered, not only once Custom is picked: importing a scheme
            // file is as likely a first step as choosing the entry above, and
            // saving in the editor picks it.
            item(level = SettingLevel.ADVANCED) {
                val customName = settings.watch { all ->
                    all.cjk.pinyinDoublePinyinCustom.takeIf { it.isNotBlank() }
                        ?.let { DoublePinyinProfile.parse(it).name }
                }
                NavRow(
                    R.string.languages_cjk_double_pinyin_custom_title,
                    subtitle = stringResource(R.string.languages_cjk_double_pinyin_custom_subtitle),
                    value = customName,
                    route = DOUBLE_PINYIN_CUSTOM_ROUTE,
                ) { onNavigate(DOUBLE_PINYIN_CUSTOM_ROUTE) }
            }
        }
    }
}

/**
 * Supporting-line text for a pack's current download state. Composable so the
 * text follows the app's language: it is read only while the row is drawn.
 */
@Composable
internal fun packStatusLabel(
    pack: CjkDictPack,
    status: CjkDictDownloadManager.DownloadStatus,
): String = when (status) {
    CjkDictDownloadManager.DownloadStatus.NotDownloaded ->
        if (pack.available) {
            stringResource(pack.descriptionRes)
        } else {
            stringResource(R.string.languages_cjk_pack_unavailable)
        }
    is CjkDictDownloadManager.DownloadStatus.Downloading ->
        if (status.total > 0) {
            stringResource(
                R.string.languages_cjk_downloading_percent,
                (status.bytes * PERCENT / status.total).toInt(),
            )
        } else {
            stringResource(CommonR.string.common_downloading)
        }
    is CjkDictDownloadManager.DownloadStatus.Paused ->
        stringResource(R.string.languages_cjk_paused)
    CjkDictDownloadManager.DownloadStatus.Downloaded ->
        stringResource(R.string.languages_cjk_downloaded)
    is CjkDictDownloadManager.DownloadStatus.Failed ->
        status.messageArg?.let { stringResource(status.messageRes, it) }
            ?: stringResource(status.messageRes)
}

/** Turns a fraction into the whole-number percentage the pack row shows. */
private const val PERCENT = 100L

/** How much of the joined letter each hint mode draws, for the picker sheet. */
/**
 * The fixed-chip strip of a phonetic layout, and what fills it after the two
 * fixed chips. The second row only shows while the first is on: it chooses
 * nothing otherwise.
 */
@Composable
private fun PhoneticStripGroup(
    langId: String,
    languageName: String,
    settings: LiveSettings,
    repository: SettingsRepository,
    scope: CoroutineScope,
) {
    // Branched on by the builder below, so watched once here.
    val fixed = settings.watch { langId in it.suggestionStrip.phoneticFixedStripLangs }
    val candidateListOn = settings.watch {
        it.suggestionStrip.phoneticCandidateListFor(langId) != PhoneticCandidateList.OFF
    }
    val neuralOn = settings.watch { it.suggestionStrip.neuralPhoneticFor(langId) }
    val neuralLeads = settings.watch { langId in it.suggestionStrip.neuralLeadsLangs }
    SettingsGroup(stringResource(R.string.languages_phonetic_strip_title)) {
        item(level = SettingLevel.ADVANCED) {
            ToggleSetting(
                R.string.languages_phonetic_strip_fixed_title,
                stringResource(R.string.languages_phonetic_strip_fixed_subtitle, languageName),
                fixed,
                info = stringResource(R.string.languages_phonetic_strip_fixed_info, languageName),
                default = langId in SettingsDefaults.suggestionStrip.phoneticFixedStripLangs,
            ) { scope.launch { repository.setPhoneticFixedStrip(langId, it) } }
        }
        if (fixed) {
            item(level = SettingLevel.STANDARD) {
                ChoiceSetting(
                    R.string.languages_phonetic_strip_source_title,
                    subtitle = stringResource(R.string.languages_phonetic_strip_source_subtitle),
                    options = listOf(
                        PhoneticStripSource.SMART to
                            stringResource(R.string.languages_phonetic_strip_source_smart_label),
                        PhoneticStripSource.NATIVE to
                            stringResource(R.string.languages_phonetic_strip_source_native_label, languageName),
                        PhoneticStripSource.ENGLISH to
                            stringResource(R.string.languages_phonetic_strip_source_english_label),
                    ),
                    selected = settings.watch { it.suggestionStrip.phoneticStripSourceFor(langId) },
                    default = SettingsDefaults.suggestionStrip.phoneticStripSourceFor(langId),
                    detail = { source ->
                        ChoiceDetail(
                            when (source) {
                                PhoneticStripSource.SMART -> stringResource(
                                    R.string.languages_phonetic_strip_source_smart_desc,
                                    languageName,
                                )
                                PhoneticStripSource.NATIVE -> stringResource(
                                    R.string.languages_phonetic_strip_source_native_desc,
                                    languageName,
                                )
                                PhoneticStripSource.ENGLISH -> stringResource(
                                    R.string.languages_phonetic_strip_source_english_desc,
                                )
                            },
                        )
                    },
                    info = stringResource(R.string.languages_phonetic_strip_source_info),
                ) { scope.launch { repository.setPhoneticStripSource(langId, it) } }
            }
        }
        // Avro's own feature, so on Avro's language: the list is built the
        // way desktop Avro builds it, Bengali suffixes and all.
        if (langId == PhoneticSchemes.BENGALI_LANGUAGE) {
            item(level = SettingLevel.STANDARD) {
                ChoiceSetting(
                    R.string.languages_phonetic_candidates_title,
                    subtitle = stringResource(R.string.languages_phonetic_candidates_subtitle),
                    info = stringResource(R.string.languages_phonetic_candidates_info, languageName),
                    options = listOf(
                        PhoneticCandidateList.OFF to stringResource(R.string.languages_phonetic_candidates_off_label),
                        PhoneticCandidateList.STRIP to
                            stringResource(R.string.languages_phonetic_candidates_strip_label),
                        PhoneticCandidateList.BAR to stringResource(R.string.languages_phonetic_candidates_bar_label),
                    ),
                    selected = settings.watch { it.suggestionStrip.phoneticCandidateListFor(langId) },
                    default = SettingsDefaults.suggestionStrip.phoneticCandidateListFor(langId),
                    detail = { where ->
                        ChoiceDetail(
                            stringResource(
                                when (where) {
                                    PhoneticCandidateList.OFF -> R.string.languages_phonetic_candidates_off_desc
                                    PhoneticCandidateList.STRIP -> R.string.languages_phonetic_candidates_strip_desc
                                    PhoneticCandidateList.BAR -> R.string.languages_phonetic_candidates_bar_desc
                                },
                            ),
                        )
                    },
                ) { scope.launch { repository.setPhoneticCandidateList(langId, it) } }
            }
            item(visible = candidateListOn, level = SettingLevel.STANDARD) { AvroDictionaryRow() }
        }
        // IndicXlit's readings after the one the space bar writes: a small
        // neural network, one download shared by every language it writes.
        if (IndicXlitModels.supports(langId)) {
            item(level = SettingLevel.STANDARD) {
                NeuralPhoneticToggle(langId, languageName, settings, neuralOn) { on ->
                    scope.launch { repository.setNeuralPhonetic(langId, on) }
                }
            }
            item(visible = neuralOn, level = SettingLevel.STANDARD) { NeuralPhoneticModelRow(settings, repository) }
            // Only where it measured worth the swap it makes (IndicXlitModels.LEADS).
            if (IndicXlitModels.canLead(langId)) {
                item(visible = neuralOn, level = SettingLevel.ADVANCED) {
                    ToggleSetting(
                        R.string.languages_neural_leads_title,
                        stringResource(R.string.languages_neural_leads_subtitle),
                        neuralLeads,
                        info = stringResource(R.string.languages_neural_leads_info, languageName),
                        default = langId in SettingsDefaults.suggestionStrip.neuralLeadsLangs,
                    ) { scope.launch { repository.setNeuralLeads(langId, it) } }
                }
            }
        }
        // The same model family the other way round, for dictating this
        // language in Latin letters (#948). Its own download, no switch.
        if (IndicXlitModels.LATIN.supports(langId)) {
            item(level = SettingLevel.STANDARD) { RomanizedDictationModelRow(settings) }
        }
    }
}

/**
 * Desktop Avro's dictionary, which the candidate list searches besides the
 * keyboard's own words. The keyboard fetches it as the list is turned on; this
 * row says where that stands and fetches it again after a failure.
 */
@Composable
private fun AvroDictionaryRow() {
    val filesDir = LocalContext.current.filesDir
    val status by AvroDictionaryDownloads.status.collectAsState()
    LaunchedEffect(Unit) { AvroDictionaryDownloads.refresh(filesDir) }
    val value = when (val s = status) {
        is AvroDictionaryDownloads.Status.Downloaded ->
            stringResource(R.string.languages_avro_dictionary_downloaded, formatBytes(s.sizeBytes))
        AvroDictionaryDownloads.Status.Downloading -> stringResource(CommonR.string.common_downloading)
        AvroDictionaryDownloads.Status.Failed -> stringResource(R.string.languages_word_pairs_failed)
        AvroDictionaryDownloads.Status.NotDownloaded ->
            stringResource(R.string.languages_avro_dictionary_download, formatBytes(AvroDictionaryDownloads.APPROX_BYTES))
    }
    NavRow(R.string.languages_avro_dictionary_title, subtitle = value) {
        if (status !is AvroDictionaryDownloads.Status.Downloaded) AvroDictionaryDownloads.start(filesDir)
    }
}

/**
 * Where the `;` key sits on Khipro Classic and Khipro Dark (#1794), one setting
 * for both, shown while [shown]: one of the two is turned on.
 */
@Composable
private fun KhiproKeysGroup(shown: Boolean, settings: LiveSettings, repository: SettingsRepository, scope: CoroutineScope) {
    SettingsGroup(stringResource(R.string.languages_khipro_keys_group)) {
        item(visible = shown, level = SettingLevel.STANDARD) {
            ChoiceSetting(
                R.string.languages_khipro_semicolon_title,
                subtitle = stringResource(R.string.languages_khipro_semicolon_subtitle),
                info = stringResource(R.string.languages_khipro_semicolon_info),
                options = listOf(
                    KhiproSemicolon.RIGHT_OF_SPACE to
                        stringResource(R.string.languages_khipro_semicolon_right_label),
                    KhiproSemicolon.LEFT_OF_SPACE to
                        stringResource(R.string.languages_khipro_semicolon_left_label),
                    KhiproSemicolon.SWAPPED_WITH_DARI to
                        stringResource(R.string.languages_khipro_semicolon_dari_label),
                ),
                selected = settings.watch { it.layoutBehavior.khiproSemicolon },
                default = SettingsDefaults.layoutBehavior.khiproSemicolon,
            ) { scope.launch { repository.setKhiproSemicolon(it) } }
        }
    }
}

/**
 * Which of Khipro's rules type (#909): the ones this version came with, or a
 * newer set from the data repository, which the keyboard looks for once a day
 * while Khipro is in use. Check now looks at once; going back to the bundled
 * rules keeps the daily check from bringing the same set back.
 */
@Composable
private fun KhiproSpecsGroup() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by KhiproSpecs.state.collectAsState()
    var ready by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) { KhiproSpecs.activeRevision() }
        ready = true
    }
    val date = state.revision?.let(::khiproRevisionDate)
    val subtitle = when {
        !ready -> null
        date == null -> stringResource(R.string.languages_khipro_specs_unsupported)
        // The build with no internet: a check could only fail, and the reason
        // it gave was whichever gate stopped it first, data saving's included.
        !InternetPermission.granted -> stringResource(R.string.languages_khipro_specs_no_internet, date)
        state.checking -> stringResource(R.string.languages_khipro_specs_checking)
        state.failure != null -> stringResource(R.string.languages_khipro_specs_failed, date, state.failure.orEmpty())
        state.downloaded -> stringResource(R.string.languages_khipro_specs_downloaded, date)
        else -> stringResource(R.string.languages_khipro_specs_bundled, date)
    }
    SettingsGroup(stringResource(R.string.languages_khipro_specs_group)) {
        item(level = SettingLevel.STANDARD) {
            NavRow(R.string.languages_khipro_specs_title, subtitle = subtitle) {
                if (date == null || state.checking || !InternetPermission.granted) return@NavRow
                scope.launch {
                    val message = when (val outcome = withContext(Dispatchers.IO) { KhiproSpecs.refresh() }) {
                        is KhiproSpecs.Outcome.Installed -> context.safeString(
                            R.string.languages_khipro_specs_installed,
                            khiproRevisionDate(outcome.revision),
                        )
                        KhiproSpecs.Outcome.UpToDate -> context.getString(R.string.languages_khipro_specs_up_to_date)
                        // The row says why.
                        is KhiproSpecs.Outcome.Refused, KhiproSpecs.Outcome.Unsupported -> null
                    }
                    if (message != null) Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                }
            }
        }
        item(visible = state.downloaded, level = SettingLevel.ADVANCED, waitsOnSetting = false) {
            NavRow(
                R.string.languages_khipro_specs_bundled_title,
                subtitle = stringResource(R.string.languages_khipro_specs_bundled_subtitle),
            ) {
                scope.launch { withContext(Dispatchers.IO) { KhiproSpecs.useBundled() } }
            }
        }
    }
}

/** A spec revision (RFC 3339 UTC) as the date the user reads, or the revision itself if it does not parse. */
internal fun khiproRevisionDate(revision: String): String = runCatching {
    val utc = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", java.util.Locale.ROOT).apply {
        timeZone = java.util.TimeZone.getTimeZone("UTC")
    }
    java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM).format(utc.parse(revision)!!)
}.getOrDefault(revision)

private fun translitHintDescRes(mode: TransliterationHintMode): Int = when (mode) {
    TransliterationHintMode.OFF -> R.string.languages_translit_hints_off_desc
    TransliterationHintMode.ADDED -> R.string.languages_translit_hints_added_desc
    TransliterationHintMode.CLUSTER -> R.string.languages_translit_hints_cluster_desc
}

private fun bareWLabelRes(choice: VietnameseBareW): Int = when (choice) {
    VietnameseBareW.HORN -> R.string.languages_vietnamese_bare_w_horn_title
    VietnameseBareW.LETTER_AT_START -> R.string.languages_vietnamese_bare_w_start_title
    VietnameseBareW.LETTER -> R.string.languages_vietnamese_bare_w_letter_title
}

private fun bareWDescRes(choice: VietnameseBareW): Int = when (choice) {
    VietnameseBareW.HORN -> R.string.languages_vietnamese_bare_w_horn_subtitle
    VietnameseBareW.LETTER_AT_START -> R.string.languages_vietnamese_bare_w_start_subtitle
    VietnameseBareW.LETTER -> R.string.languages_vietnamese_bare_w_letter_subtitle
}

private fun cjkRegionDescRes(region: HanVariant.HanRegion): Int = when (region) {
    HanVariant.HanRegion.GENERIC -> R.string.languages_cjk_region_generic_subtitle
    HanVariant.HanRegion.TAIWAN -> R.string.languages_cjk_region_taiwan_subtitle
    HanVariant.HanRegion.TAIWAN_WORDING -> R.string.languages_cjk_region_taiwan_wording_subtitle
    HanVariant.HanRegion.HONG_KONG -> R.string.languages_cjk_region_hong_kong_subtitle
}

private fun cjkRegionLabelRes(region: HanVariant.HanRegion): Int = when (region) {
    HanVariant.HanRegion.GENERIC -> R.string.languages_cjk_region_generic_title
    HanVariant.HanRegion.TAIWAN -> R.string.languages_cjk_region_taiwan_title
    HanVariant.HanRegion.TAIWAN_WORDING -> R.string.languages_cjk_region_taiwan_wording_title
    HanVariant.HanRegion.HONG_KONG -> R.string.languages_cjk_region_hong_kong_title
}

private fun readingOnSwitchLabelRes(choice: ReadingOnSwitch): Int = when (choice) {
    ReadingOnSwitch.CONVERT -> R.string.languages_cjk_reading_on_switch_convert
    ReadingOnSwitch.TYPED -> R.string.languages_cjk_reading_on_switch_typed
    ReadingOnSwitch.DISCARD -> R.string.languages_cjk_reading_on_switch_discard
}

private fun readingOnSwitchDescRes(choice: ReadingOnSwitch): Int = when (choice) {
    ReadingOnSwitch.CONVERT -> R.string.languages_cjk_reading_on_switch_convert_desc
    ReadingOnSwitch.TYPED -> R.string.languages_cjk_reading_on_switch_typed_desc
    ReadingOnSwitch.DISCARD -> R.string.languages_cjk_reading_on_switch_discard_desc
}

/** The name a legacy font goes by in the settings (#1252); the glyph-table fonts go by their [LegacyFonts.Font.title]. */
private fun legacyFontLabel(font: LegacyFonts.Font): Int? = when (font) {
    LegacyFonts.Font.KRUTI_DEV -> R.string.languages_legacy_font_krutidev
    LegacyFonts.Font.CHANAKYA -> R.string.languages_legacy_font_chanakya
    LegacyFonts.Font.SANSKRIT_99 -> R.string.languages_legacy_font_sanskrit99
    LegacyFonts.Font.TSCII -> R.string.languages_legacy_font_tscii
    LegacyFonts.Font.NUDI -> R.string.languages_legacy_font_nudi
    LegacyFonts.Font.PREETI -> R.string.languages_legacy_font_preeti
    LegacyFonts.Font.BAMINI -> R.string.languages_legacy_font_bamini
    LegacyFonts.Font.ANMOL_LIPI -> R.string.languages_legacy_font_anmollipi
    LegacyFonts.Font.ML_TT -> R.string.languages_legacy_font_mltt
    LegacyFonts.Font.FML -> R.string.languages_legacy_font_fml
    LegacyFonts.Font.FM_ABHAYA -> R.string.languages_legacy_font_fmabhaya
    else -> null
}
