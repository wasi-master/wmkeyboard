package com.wasimaster.wmkeyboard.core.prediction

import com.wasimaster.wmkeyboard.core.dictionaries.DictionaryCapitals
import com.wasimaster.wmkeyboard.core.gesture.DuetBeam
import com.wasimaster.wmkeyboard.core.gesture.DuetWorkspace
import com.wasimaster.wmkeyboard.core.gesture.GesturePoint
import com.wasimaster.wmkeyboard.core.gesture.KeyCenter
import com.wasimaster.wmkeyboard.core.gesture.GlideBeam
import com.wasimaster.wmkeyboard.core.gesture.GlideLanguageProfiles
import com.wasimaster.wmkeyboard.core.gesture.GlideTolerances
import com.wasimaster.wmkeyboard.core.gesture.GlideShapeSource
import com.wasimaster.wmkeyboard.core.gesture.GlideToken
import com.wasimaster.wmkeyboard.core.gesture.GlideCoverage
import com.wasimaster.wmkeyboard.core.gesture.GlideKeyMap
import com.wasimaster.wmkeyboard.core.gesture.GlideOverhang
import com.wasimaster.wmkeyboard.core.gesture.GlideEndLoop
import com.wasimaster.wmkeyboard.core.gesture.GlideWorkspace
import com.wasimaster.wmkeyboard.core.gesture.GlideDecoder
import com.wasimaster.wmkeyboard.core.gesture.RomanizedIndex
import com.wasimaster.wmkeyboard.core.gesture.VietnameseGlide
import com.wasimaster.wmkeyboard.core.script.LanguageRegistry
import com.wasimaster.wmkeyboard.core.text.VietnameseTones
import com.wasimaster.wmkeyboard.core.transliteration.PhoneticIndex
import com.wasimaster.wmkeyboard.core.transliteration.VarnamSchemes
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.ln1p

/**
 * A secondary-language word list paired with the id of the language it belongs
 * to, so [SuggestionEngine] can attribute committed words back to a language and
 * adapt how strongly that language participates in the mix.
 */
data class SecondaryDictionary(val langId: String, val source: WordSource)

/**
 * Produces the suggestion-bar candidates for the word being composed.
 *
 * Sources, merged and ranked by frequency:
 *  - prefix completions and trie-guided fuzzy corrections (one shared
 *    [FuzzyBeamSearch] walk over every dictionary and the user lexicon)
 *    when the typed word is not in the dictionary;
 *  - learned bigrams (backed by bundled seed pairs) for next-word
 *    prediction when composition is empty;
 *  - Bengali transliteration of the romanized composition when the Avro
 *    input mode is active, ranked against the Bengali dictionary so that
 *    common words (আছি) outrank raw phonetics (আসি).
 */
class SuggestionEngine(
    dictionary: WordSource,
    bengaliIndex: PhoneticIndex,
    private val userLexicon: UserLexicon,
    private val spellings: SpellingMap = SpellingMap.EMPTY,
    private val seedBigrams: SeedBigrams = SeedBigrams.EMPTY,
    private val mixConfidence: LanguageMixConfidence = LanguageMixConfidence(),
) {

    /**
     * Epoch for every input the fuzzy walk depends on. Any setter below that
     * changes what the walk would return bumps it, invalidating [rankedWalk].
     */
    private val generation = java.util.concurrent.atomic.AtomicLong()

    /**
     * The primary (bundled or downloaded) dictionary. A var so the IME can
     * swap in a bigger downloaded English list the moment its download
     * finishes, without rebuilding the engine.
     */
    @Volatile
    private var dictionaryField: WordSource = dictionary
    var dictionary: WordSource
        get() = dictionaryField
        set(value) {
            dictionaryField = value
            generation.incrementAndGet()
        }

    /**
     * Contact-name words, swapped in whenever the contacts permission and
     * setting allow (loaded async, cleared when the setting turns off).
     */
    @Volatile
    var contacts: ContactNames = ContactNames.EMPTY

    /**
     * Contact email addresses, completed as whole tokens ("john" →
     * john.doe@gmail.com) when the user opts in. Fed from the service on the
     * same Contacts permission as [contacts]; cleared when the setting is off.
     */
    @Volatile
    var contactEmails: ContactEmails = ContactEmails.EMPTY

    /**
     * Words from the labels of installed apps, so app names complete while
     * typing ("sign" → Signal). Swapped in when the setting allows, cleared
     * when it turns off.
     */
    @Volatile
    var apps: AppNames = AppNames.EMPTY

    /**
     * The words of recent clipboard items and notes (#1453), when the user
     * turned those sources on: they complete like contact names, and a
     * passage's words follow one another on the strip. Swapped in by the IME
     * as the texts change, empty in incognito.
     */
    @Volatile
    var passages: PassageWords = PassageWords.EMPTY

    /**
     * Adjacency map for typo weighting, following the active Latin layout
     * (set by the IME on input-mode changes; AZERTY/Dvorak fat-fingers land
     * on different neighbours than QWERTY's).
     */
    /**
     * Key-center model of the live layout in key-width units, fed by the IME
     * alongside proximity. Null (or a tap list of nulls) falls back to the
     * discrete adjacency weights, so hardware keyboards, pasted text and
     * re-armed words behave exactly as before.
     */
    /**
     * Whether a reading that mixes slips with a real edit may be applied
     * ([SlipFixes]). [SlipFixes.OFF] is the touch model's business (no slip
     * reach at all); here it reads like [SlipFixes.CAREFUL].
     */
    @Volatile
    var slipFixes: SlipFixes = SlipFixes.CAREFUL

    @Volatile
    private var touchModelField: KeyTouchModel? = null
    var touchModel: KeyTouchModel?
        get() = touchModelField
        set(value) {
            touchModelField = value
            generation.incrementAndGet()
        }

    @Volatile
    private var proximityField: KeyProximity = KeyProximity.QWERTY
    var proximity: KeyProximity
        get() = proximityField
        set(value) {
            // The IME rebuilds KeyProximity on every settings emission; only a
            // genuinely different layout invalidates cached walk results.
            if (value == proximityField) return
            proximityField = value
            generation.incrementAndGet()
        }

    /**
     * Whether the bundled English word list and seed bigrams participate.
     * Off for Latin languages without a bundled dictionary (French, German,
     * Spanish): completions and corrections then come only from the user's
     * learned lexicon and contacts, and English autocorrect never mangles
     * their words.
     */
    @Volatile
    private var englishSourcesField: Boolean = true
    var englishSources: Boolean
        get() = englishSourcesField
        set(value) {
            englishSourcesField = value
            generation.incrementAndGet()
        }

    /**
     * Word list the user imported for the language now being typed (empty
     * when they have imported none). Swapped by the IME on every input-mode
     * change, so an imported French list never leaks into English.
     *
     * Unlike [dictionary] this is not gated by [englishSources]: it is the
     * whole point of the feature that French, German and Spanish — which
     * ship no bundled list — can get completions this way.
     */
    @Volatile
    private var customDictionaryField: WordSource = PackedTrie.EMPTY
    var customDictionary: WordSource
        get() = customDictionaryField
        set(value) {
            customDictionaryField = value
            generation.incrementAndGet()
        }

    /**
     * Android's personal dictionary — the list under System settings →
     * Languages & input → Dictionary — read in as one more known-word source
     * (#45). Fed by the IME from [SystemUserDictionary.words] and refreshed
     * when the platform reports a change; empty when the setting is off.
     *
     * Weighted and tiered like the personal lexicon rather than a dictionary:
     * these are the user's own words, so they should win against the bundled
     * list the way a learned word does, and — like the lexicon — they do not
     * vote on glide coverage. Not gated by [englishSources] or by language:
     * a locale-less entry is valid everywhere, and a name or acronym the user
     * added under one locale is not something to unlearn under another.
     */
    @Volatile
    private var systemDictionaryField: WordSource = PackedTrie.EMPTY
    var systemDictionary: WordSource
        get() = systemDictionaryField
        set(value) {
            systemDictionaryField = value
            generation.incrementAndGet()
        }

    /**
     * Surface spellings for the platform dictionary's capitalized entries
     * ("boston" -> "Boston"), from [SystemUserDictionary.Entries.shapes].
     *
     * Set alongside [systemDictionary] and deliberately outside the walk's
     * [generation]: casing decides how a candidate is *written*, never which
     * candidates the walk finds, so a change here must not throw away cached
     * walk results.
     */
    @Volatile
    var systemWordCases: Map<String, String> = emptyMap()

    /**
     * Text-expansion triggers — snippet triggers and the platform dictionary's
     * shortcuts — that a glide may decode to (#170). Build with
     * [triggerSource].
     *
     * Walked by [glide] only. A trigger is not a word: typing "omw" must not
     * complete to it or keep it from being corrected, and the typed path
     * already reaches the trigger through the composing buffer. A stroke has
     * no buffer, so without this the decoder could never read "omw" at all.
     * Rides the user tier at the lexicon's weight, like [systemDictionary], so
     * a learned-words-only glide still finds it.
     */
    @Volatile
    private var glideTriggersField: WordSource = PackedTrie.EMPTY
    var glideTriggers: WordSource
        get() = glideTriggersField
        set(value) {
            glideTriggersField = value
            generation.incrementAndGet()
        }

    /**
     * Dictionaries for the user's secondary languages, consulted alongside the
     * primary so a bilingual typist gets both without switching. Imported
     * freq-1 lists or downloaded ones with real counts, weighted below the
     * primary (see [SourceScales]); a word valid
     * in one is never autocorrected away. Each is tagged with its language id so
     * its share of the strip adapts to how much the user actually types it (see
     * [mixConfidence] / [recordUsage]).
     */
    @Volatile
    private var secondaryDictionariesField: List<SecondaryDictionary> = emptyList()
    var secondaryDictionaries: List<SecondaryDictionary>
        get() = secondaryDictionariesField
        set(value) {
            secondaryDictionariesField = value
            generation.incrementAndGet()
            retuneGlide()
        }

    /**
     * Language id of the primary (on-screen) language, so a committed word the
     * primary already covers is attributed to it rather than mistaken for
     * secondary-language use, and so learned words tagged with a different
     * language are damped (see [rankedFor]). Blank when no language is set
     * (tests). Bumps the walk generation: the damp is applied inside the
     * cached walk, so a language switch must invalidate it.
     */
    @Volatile
    private var primaryLanguageIdField: String = ""
    var primaryLanguageId: String
        get() = primaryLanguageIdField
        set(value) {
            if (value == primaryLanguageIdField) return
            primaryLanguageIdField = value
            generation.incrementAndGet()
            // The glide decoders carry the language's own weights (#966).
            retuneGlide()
        }

    /**
     * Each language's sentence openers ([SentenceOpeners]), by language id: what
     * an empty field, or one just past a full stop, offers in
     * [primaryLanguageId] when it is not English. English's are the `<s>`
     * rows of the seed pairs.
     */
    @Volatile
    var sentenceOpeners: SentenceOpeners = SentenceOpeners.EMPTY

    /**
     * The spellings a joined glide reading of [languageId] must be found in, or
     * null when there are none to check against, which leaves that language
     * without joins ([retuneGlide]). Asked on a language switch and by
     * [refreshCompoundLexicon], and only for a language that joins.
     */
    @Volatile
    var compoundLexiconFor: (String) -> WordSource? = { null }
        set(value) {
            field = value
            retuneGlide()
        }

    @Volatile
    private var compoundLexicon: WordSource? = null

    /** A lexicon has landed for the language being typed. */
    fun refreshCompoundLexicon() = retuneGlide()

    /**
     * The spelling checker for the language being typed: Hunspell over the
     * `.aff` and `.dic` the user imported for it, a GiellaLT speller
     * downloaded or imported for it, or both, when the library is here, and
     * [WordChecker.NONE] otherwise, which leaves every decision to the word
     * lists exactly as before.
     *
     * A word it accepts is never autocorrected away and keeps the strip's
     * corrections off, like a listed word; that is what lets German, Dutch,
     * Hungarian and Finnish compounds stand, and North Sámi or Greenlandic
     * inflections. Its spellings of a word it does
     * not accept join the strip on the background pass (see [suggest]).
     * Outside the walk's [generation]: the walk never reads it.
     */
    @Volatile
    var wordChecker: WordChecker = WordChecker.NONE

    /**
     * True when English is a secondary language and the primary is not: the
     * bundled English list then participates at a fraction of its frequency
     * (it carries real frequencies, unlike the freq-1 [secondaryDictionaries]),
     * covering the common "native language + English" pairing. Its share is
     * scaled by the adaptive confidence for "en" like any other secondary.
     */
    @Volatile
    private var englishAsSecondaryField: Boolean = false
    var englishAsSecondary: Boolean
        get() = englishAsSecondaryField
        set(value) {
            englishAsSecondaryField = value
            generation.incrementAndGet()
            retuneGlide()
        }

    /**
     * How far the per-field language detection may shift the mix, as the
     * maximum log-space handicap/boost (see [FieldLanguageMix]). 0 turns
     * detection off entirely; the FIELD_SHIFT_* companion constants are the
     * calibrated strengths the settings screen offers. At full evidence a
     * language the field is clearly written in gains up to `e^shift` weight
     * while the others lose the same, so at the stronger settings a
     * detected secondary language genuinely takes over ranking — and with
     * it the autocorrect targets — from the on-screen primary.
     */
    @Volatile
    private var fieldDetectionShiftField: Double = 0.0
    var fieldDetectionShift: Double
        get() = fieldDetectionShiftField
        set(value) {
            if (value == fieldDetectionShiftField) return
            fieldDetectionShiftField = value
            generation.incrementAndGet()
        }

    /**
     * The words already sitting in the field the user just entered, and every
     * word committed there since. Owned by the engine (not injected) because
     * classifying a word needs the very dictionaries the engine holds.
     */
    private val fieldMix = FieldLanguageMix()

    /**
     * Seed the per-field language mix from the words already in the field —
     * oldest first, so the decay leaves the words nearest the caret in
     * charge. Called by the IME when it enters a field; a field it cannot
     * read seeds empty, which keeps the mix neutral until the user types.
     */
    fun seedFieldContext(words: List<String>, prior: FieldLanguageMix.Prior? = null) {
        fieldMix.reset()
        if (secondaryDictionaries.isNotEmpty() || englishAsSecondary) {
            // The app's habit goes in first, so the field's own words decay
            // it the way they decay any older word (see AppLanguageMix).
            if (prior != null) fieldMix.seedPrior(prior)
            for (word in words) {
                val lower = word.lowered()
                if (lower.isNotEmpty()) fieldMix.record(languagesOwning(lower))
            }
        }
        generation.incrementAndGet()
    }

    /** Forget the field mix (leaving the field, or detection turned off). */
    fun clearFieldContext() {
        fieldMix.reset()
        generation.incrementAndGet()
    }

    /**
     * Words recently committed in the app now being typed in — an in-memory
     * recency overlay from the IME, giving each app's own vocabulary a small
     * ranking edge there. Read post-cache, so no generation bump.
     */
    @Volatile
    var contextWords: Set<String> = emptySet()

    /**
     * What usually comes after a word in the app being typed in, best first
     * ([AppNextWords]), or null while the user keeps no such count. These go in
     * front of every other next word; the filters after them still apply.
     */
    @Volatile
    var appNextWords: ((previous: String) -> List<String>)? = null

    /**
     * Optional reordering model over the ranked top candidates; see
     * [CandidateReranker]. Applied only when the caller passes
     * `allowRerank = true` — the synchronous main-thread call sites never do.
     */
    @Volatile
    var reranker: CandidateReranker = CandidateReranker.NONE

    /**
     * The neural context model for the language being typed ([ContextModel]),
     * null until the service opens one: the strip's next words, the context
     * rerank (through [reranker]), the learned gate's context features, the
     * phrase chip and the context revision all read it. Fed the sentence so
     * far by [setSentenceContext] at every commit.
     */
    @Volatile
    private var contextModelField: ContextModel? = null
    var contextModel: ContextModel?
        get() = contextModelField
        set(value) {
            if (value === contextModelField) return
            contextModelField = value
            revisionReads = emptyList()
            // A model changes which frequency weight the glide decodes with.
            retuneGlide()
        }

    /**
     * What a slower model expects after the sentence so far, set when its
     * answer lands and read only while that sentence stands. Next words
     * alone: ranking, corrections and phrases never read it.
     */
    @Volatile
    var largeNextWords: LargeNextWords? = null

    /** The conditioning the model is read under; see [setSentenceContext]. */
    @Volatile
    private var contextField: ContextField = ContextField.OTHER

    /**
     * This user's record with the model ([ContextAdapter]), which scales the
     * model's say in [suggest] and is told where it disagreed with the engine.
     * Null keeps the shipped weight and records nothing.
     */
    @Volatile
    var contextAdapter: ContextAdapter? = null

    /**
     * Whether [decideCorrection] judges a fix by the learned gate
     * ([Confidence]) rather than the margin rule. From the user's setting.
     */
    @Volatile
    var learnedGate: Boolean = false

    /**
     * Whether [decideCorrection] first reads the buffer's taps whole
     * ([wholeReading]): any sequence of listed words, a space bar tap that
     * landed on a letter, letters left out, doubled or swapped. From the
     * user's setting. Off keeps the one-word rules alone.
     */
    @Volatile
    var readWholePhrases: Boolean = false

    /**
     * Whether a two-letter word goes through the ordinary correction rules
     * once the short-word readings ([shortWholeReading], [shortAccentFix])
     * find nothing (#1541). Off, as always before: two letters are as often a
     * whole word as a slip of one. From the user's setting.
     */
    @Volatile
    var correctTwoLetterWords: Boolean = false

    /**
     * How many typos a correction may fix, as a percentage of the typed
     * word's length (#1541): 25 lets an eight-letter word have two and a
     * twelve-letter one three, never fewer than one or more than
     * [MAX_TYPO_EDITS]. 0, the default, keeps the classic shapes: one edit,
     * two below [TWO_EDIT_FIXES_BELOW]. From the user's setting.
     */
    @Volatile
    var typoPercent: Int = 0
        set(value) {
            if (field == value) return
            field = value
            // The cached walk was made under the old edit budget.
            rankedWalk = null
        }

    /** The edit budget [typoPercent] gives a [length]-letter word, or 0 when it is off. */
    private fun typoAllowance(length: Int): Int =
        if (typoPercent <= 0) 0 else (length * typoPercent / 100).coerceIn(1, MAX_TYPO_EDITS)

    /**
     * English words [wholeReading] may read a buffer as besides the walk's
     * own lists: the bundled AOSP list (160k words), which knows the plurals,
     * verb forms and everyday words the 17k list leaves out. Read only there,
     * and only while English is in the mix, so the strip and glide keep the
     * list they had. Measured on the sentence harness it took the share of
     * correctly typed words the reading changed from 0.6% to 0.1%.
     */
    @Volatile
    var phraseList: WordSource = PackedTrie.EMPTY

    /**
     * The words of the sentence before the caret, oldest first, as last set
     * by [setSentenceContext]; what the phrase chip and the context revision
     * read.
     */
    @Volatile
    private var sentence: List<String> = emptyList()

    /**
     * The last few words committed through the strip or the space bar, each
     * with the other readings the engine had for it at the time, newest last:
     * what the context revision judges ([contextRevision]). Replaced whole,
     * never edited: the main thread writes it while the suggestion dispatcher
     * reads it, and clearing a deque under a reader mid-walk crashed the
     * keyboard with an index of -4 (#1031).
     */
    @Volatile
    private var commits: List<Commit> = emptyList()

    private class Commit(val word: String, val alternatives: List<String>, val taps: ReadTaps? = null) {
        /** Where the space that ended it landed ([noteSpaceAfter]), for [rejoinPrevious]. */
        @Volatile
        var spaceAfter: TouchPoint? = null
    }

    /**
     * The taps of a buffer [wholeReading] read, kept so [recheckPrevious] can
     * read them again once the next word lands: the buffer, an x, y per
     * letter (NaN unknown) and the typing-speed factor it was read under.
     */
    private class ReadTaps(val typed: String, val points: FloatArray?, val timingMultiplier: Double)

    /** The taps [wholeReading] read last, until [noteCommit] claims them. */
    @Volatile
    private var pendingTaps: ReadTaps? = null

    /** The commit [recheckPrevious] last judged, so it is judged once. */
    @Volatile
    private var recheckedCommit: Commit? = null

    /** The same for the look two commits back. */
    @Volatile
    private var recheckedCommit2: Commit? = null

    /** The commit [rejoinPrevious] last read with the one before it. */
    @Volatile
    private var rejoinedCommit: Commit? = null

    /**
     * Hands the context model the sentence so far, oldest first, under the
     * field it is being written in ([register] and [field]). Called by the
     * service at each commit and whenever the caret lands somewhere new;
     * cheap when the sentence grew by a word.
     */
    fun setSentenceContext(words: List<String>, field: ContextField = ContextField.OTHER) {
        sentence = words
        contextField = field
        rereadSentence()
    }

    /**
     * Hands the context model the same sentence again, for a caller that has
     * changed what it is read under: [primaryLanguageId] decides which of its
     * languages a model for two reads it as, and it keeps the one it was given
     * last. On the thread [setSentenceContext] is called on.
     */
    fun rereadSentence() {
        val model = contextModel ?: return
        model.setContext(sentence, register, contextField, contextSlot(model))
    }

    /**
     * Which of its languages [model] reads the sentence as. A model for two
     * languages follows the words just typed, whichever layout they are typed
     * on, so a sentence in English is never read as Banglish for having
     * Banglish under "Also suggest from", nor one on the Banglish layout for
     * being typed there. Until the words say otherwise it is the layout's. Not
     * tied to the detection setting: the model has to read it as something.
     */
    private fun contextSlot(model: ContextModel): Int =
        model.slotOf(FieldLanguageMix.readingLanguage(model.languages, primaryLanguageId, fieldMix.shares(), DETECTED_MARGIN))

    /**
     * Remembers that [word] was committed with [alternatives] on offer, for
     * [contextRevision]. The service calls it where it commits a composing
     * word; glides and picks arrive the same way.
     */
    fun noteCommit(word: String, alternatives: List<String>, typed: String? = null) {
        val taps = pendingTaps
        pendingTaps = null
        if (word.isEmpty()) return
        val commit = Commit(
            word,
            alternatives.filter { it != word && ' ' !in it }.take(REVISION_ALTERNATIVES),
            taps?.takeIf { typed != null && it.typed == typed.lowercase() },
        )
        commits = (commits + commit).takeLast(REVISION_DEPTH)
    }

    /**
     * The space that ended the word committed last landed at [point] (key
     * widths, like the letters' taps): kept with that commit, so that once
     * the next word lands the two can be read as one word whose letter hit
     * the bar ([rejoinPrevious]).
     */
    fun noteSpaceAfter(point: TouchPoint) {
        commits.lastOrNull()?.takeIf { it.taps != null }?.spaceAfter = point
    }

    /** Forgets the remembered commits: a new field, a caret jump. */
    fun clearCommits() {
        commits = emptyList()
        pendingTaps = null
        revisionReads = emptyList()
    }

    /**
     * What [contextRevision] or [recheckPrevious] found: the word standing
     * wrong, its replacement, and the words after it. [sure] is a re-read
     * clear enough to put in place without asking.
     */
    class Revision(
        val wrong: String,
        val replacement: String,
        val followers: List<String>,
        val sure: Boolean = false,
        /** [replacement] stands for [wrong] and its followers together ([rejoinPrevious]). */
        val join: Boolean = false,
    )

    /**
     * The buffer committed before the newest one, its taps read again with
     * the newest one's words after it ("I live on London": `on` is `in` once
     * `London` lands). The decoder reads the taps as at commit time, then
     * weighs each reading by the pairs it makes with the words after it and,
     * when the context model is open, by the model reading the whole tail.
     * Measured on the sentence harness (1,000 sentences, careful hand) this
     * took the words left wrong from 9.9% to 9.0%, and from 7.3% to 6.5%
     * with the context model, fixing 62 to 126 words per hand for none to
     * four it broke.
     *
     * When that finds nothing, the commit before it is read the same way
     * with both buffers after it, and what it finds is only offered (on the
     * sentence harness's recorded taps the second look took the words left
     * wrong from 5.58% to 5.38% applied, breaking none more).

     *
     * Each commit is judged once at each depth. Null when [readWholePhrases] is off, the
     * primary language is not English, the buffer was not read whole (a
     * glide, a pick from the strip), the field no longer ends in those words,
     * or nothing reads clearly better. A reading the user undid, or with a
     * word they never want suggested, is not returned.
     */
    fun recheckPrevious(): Revision? {
        if (!readWholePhrases || !readsWhole()) return null
        val commits = commits
        val sentence = sentence
        if (commits.size < 2) return null
        rejoinPrevious(commits, sentence)?.let { return it }
        recheckAt(commits, sentence, 1)?.let { return it }
        // Two back, with both buffers after it in sight: offered on the chip,
        // never put in place, since the word has stood for two words already.
        if (commits.size < 3) return null
        return recheckAt(commits, sentence, 2)?.let { Revision(it.wrong, it.replacement, it.followers, sure = false) }
    }

    /**
     * [recheckPrevious] for the commit [back] places before the newest: its
     * taps read again with every commit after it as the words that follow.
     * Each commit is judged once at each depth.
     */
    private fun recheckAt(commits: List<Commit>, sentence: List<String>, back: Int): Revision? {
        val judged = commits[commits.size - 1 - back]
        val marker = if (back == 1) recheckedCommit else recheckedCommit2
        if (judged === marker) return null
        val taps = judged.taps ?: return null
        val wrong = judged.word.trim()
        if (wrong.isEmpty() || wrong.any { !WordContext.isWordChar(it) && it != '\'' && it != ' ' }) return null
        val followers = commits.takeLast(back).flatMap { c ->
            c.word.trim().trimEnd { !it.isLetterOrDigit() }.split(' ').filter { it.isNotEmpty() }
        }
        if (followers.isEmpty()) return null
        val judgedWords = wrong.split(' ').map { WordKey.of(it) }
        val afterWords = followers.map { WordKey.of(it) }
        val tailSize = judgedWords.size + afterWords.size
        if (sentence.size < tailSize) return null
        val tail = sentence.takeLast(tailSize).map { WordKey.of(it) }
        if (tail != judgedWords + afterWords) return null
        // Marked only now: a refresh that ran before the sentence caught up
        // with the commit must not use up the one reading.
        if (back == 1) recheckedCommit = judged else recheckedCommit2 = judged
        // A word the user vouched for, or one only another of their languages
        // holds, is no slip on a second look either ([standsAsTyped]).
        if (standsAsTyped(taps.typed) || judgedWords.any(::standsAsTyped)) return null
        val before = sentence.dropLast(tailSize).takeLast(WHOLE_READING_CONTEXT).map { WordKey.of(it) }
        val call = decoderCall(taps.timingMultiplier) ?: return null
        val model = touchModelField ?: return null
        val committed = judgedWords.joinToString(" ")
        val found = try {
            PredictionNative.decoderRecheck(
                call.handles, call.kinds, taps.typed,
                model.keyOrder, model.centerPairs, taps.points, null,
                model.sigmaValue / KeyTouchModel.SIGMA, model.decoderSpread,
                before.toTypedArray(), committed, afterWords.toTypedArray(), ngramPack.nativeHandles(),
                call.seeds,
                call.lm?.sessionHandle ?: 0L, if (call.lm != null) WHOLE_READING_MODEL_WEIGHT else 0.0,
                register.ordinal, contextField.ordinal, call.lm?.let(::contextSlot) ?: 0,
                RECHECK_MARGIN * call.held, RECHECK_KNOWN_MARGIN * call.held,
                // The fixed margins: the fitted re-check gate
                // (`decoder::RecheckGate`, the harness's `RECHECK_GATE`) cut
                // re-reads that trade one wrong word for another but did not
                // lower the words left wrong on recorded taps (2026-11-13).
                back, 0.0,
            )
        } catch (_: UnsatisfiedLinkError) {
            return null
        }
        // In the keyboard's own capitals, and never a case change alone (#1358).
        fun usable(text: String): Boolean = text.isNotEmpty() && text.lowered() != committed &&
            text.split(' ').none { suppressed(it) } &&
            correctionStats.penalty(taps.typed, text) == CorrectionStats.Penalty.NONE
        val apply = found.getOrNull(0)?.let(::readingCase)?.takeIf(::usable)
        val text = apply ?: found.getOrNull(1)?.let(::readingCase)?.takeIf(::usable) ?: return null
        // A word left whole at the space is not broken up here either.
        val broken = apply != null && ' ' in apply && judgedWords.size == 1 &&
            (writesCompounds() || breaksUp(taps.typed, apply, taps.points))
        return Revision(wrong, matchCase(wrong, text), followers, sure = apply != null && !broken)
    }

    /**
     * The newest commit and the one before it, one space apart, read as one
     * word whose letter landed on the bar (`decoder::rejoin`): "feeli g" is
     * "feeling", "u real" "unreal". The decoder reads a space tap as a letter
     * only at the edge of a buffer, so a word broken in the middle stayed
     * broken; on recorded phone taps 67 of 71 such words did.
     *
     * Sure or nothing: a reading that replaces two words is never offered on
     * the chip. Each pair is read once. Null when either commit was not read
     * whole, the space's position is unknown, or the field no longer ends in
     * the two.
     */
    private fun rejoinPrevious(commits: List<Commit>, sentence: List<String>): Revision? {
        val second = commits.last()
        val first = commits[commits.size - 2]
        if (second === rejoinedCommit) return null
        val bar = first.spaceAfter ?: return null
        val taps1 = first.taps ?: return null
        val taps2 = second.taps ?: return null
        val points1 = taps1.points ?: return null
        val points2 = taps2.points ?: return null
        val w1 = first.word.trim()
        val w2 = second.word.trim().trimEnd { !it.isLetterOrDigit() }
        if (w1.isEmpty() || w2.isEmpty() || (w1 + w2).any { !WordContext.isWordChar(it) && it != ' ' && it != '\'' }) return null
        val words1 = w1.split(' ').map { WordKey.of(it) }
        val words2 = w2.split(' ').map { WordKey.of(it) }
        val tailSize = words1.size + words2.size
        if (sentence.size < tailSize) return null
        if (sentence.takeLast(tailSize).map { WordKey.of(it) } != words1 + words2) return null
        rejoinedCommit = second
        // Only where a half reads as no word as typed: under three letters,
        // or in no list.
        if (listOf(taps1.typed, taps2.typed).none { it.length < 3 || !inDictionaries(it) }) return null
        // Nor where either half is a word [standsAsTyped]: an added `abt` is
        // in no list, and is still no broken word.
        if ((words1 + words2 + taps1.typed + taps2.typed).any(::standsAsTyped)) return null
        val before = sentence.dropLast(tailSize).takeLast(WHOLE_READING_CONTEXT).map { WordKey.of(it) }
        val call = decoderCall(taps2.timingMultiplier) ?: return null
        val model = touchModelField ?: return null
        val typed = "${taps1.typed} ${taps2.typed}"
        val found = try {
            PredictionNative.decoderRejoin(
                call.handles, call.kinds, typed,
                model.keyOrder, model.centerPairs, points1 + floatArrayOf(bar.x, bar.y) + points2, null,
                model.sigmaValue / KeyTouchModel.SIGMA, model.decoderSpread,
                before.toTypedArray(), words1.joinToString(" "), words2.joinToString(" "), ngramPack.nativeHandles(),
                call.seeds,
                call.lm?.sessionHandle ?: 0L, if (call.lm != null) WHOLE_READING_MODEL_WEIGHT else 0.0,
                register.ordinal, contextField.ordinal, call.lm?.let(::contextSlot) ?: 0,
                REJOIN_MARGIN * call.held,
            )
        } catch (_: UnsatisfiedLinkError) {
            return null
        }
        val apply = found.getOrNull(0)?.takeIf { text ->
            text.isNotEmpty() && text.split(' ').none { suppressed(it) } &&
                correctionStats.penalty(typed, text) == CorrectionStats.Penalty.NONE
        } ?: return null
        return Revision(w1, matchCase(w1, readingCase(apply)), listOf(w2), sure = true, join = true)
    }

    /**
     * What a letter that landed on the space bar meant: the word committed
     * last, its taps read again with the two space taps that followed it
     * ([first], [second], key widths like the letters'). Two space taps in a
     * row mid-sentence say one of them was not a space, and a tap at the top
     * of the bar under `n` was usually the `n` of `in` or `on`. Measured on
     * recorded phone taps (Vertanen & Kristensson's test set and TSI's test
     * people), reading them this way was right 30 times in 34 and changed no
     * correctly typed word.
     *
     * Returns the word committed and what it should read, the latter always
     * the former plus one letter (in small letters when the word was the
     * pronoun `I`), or null. Null when [readWholePhrases] is off,
     * the word was not read whole, or the reading does not clear the bar.
     */
    fun edgeLetter(first: TouchPoint, second: TouchPoint): Pair<String, String>? {
        if (!readWholePhrases || !readsWhole()) return null
        val last = commits.lastOrNull() ?: return null
        val taps = last.taps ?: return null
        val points = taps.points ?: return null
        val word = last.word.trim()
        if (word.isEmpty() || ' ' in word || word.any { !WordContext.isWordChar(it) }) return null
        val sentence = sentence
        if (sentence.isEmpty() || WordKey.of(sentence.last()) != WordKey.of(word)) return null
        if (standsAsTyped(taps.typed) || standsAsTyped(WordKey.of(word))) return null
        val model = touchModelField ?: return null
        val call = decoderCall(taps.timingMultiplier) ?: return null
        val before = sentence.dropLast(1).takeLast(WHOLE_READING_CONTEXT).map { WordKey.of(it) }
        val all = points + floatArrayOf(first.x, first.y, second.x, second.y)
        val verdict = try {
            PredictionNative.decoderDecide(
                call.handles, call.kinds, taps.typed + "  ",
                model.keyOrder, model.centerPairs, all, null,
                model.sigmaValue / KeyTouchModel.SIGMA, model.decoderSpread,
                before.toTypedArray(), ngramPack.nativeHandles(),
                call.seeds,
                call.lm?.sessionHandle ?: 0L, if (call.lm != null) WHOLE_READING_MODEL_WEIGHT else 0.0,
                register.ordinal, contextField.ordinal, call.lm?.let(::contextSlot) ?: 0,
                WHOLE_READING_MARGIN * call.held, WHOLE_READING_KNOWN_MARGIN * call.held,
                gateConfidence(call), DoubleArray(5),
            )
        } catch (_: UnsatisfiedLinkError) {
            return null
        }
        val fixed = verdict.getOrNull(0)?.takeIf {
            it.length == taps.typed.length + 1 && it.startsWith(taps.typed, ignoreCase = true) &&
                !suppressed(it) && correctionStats.penalty(taps.typed, it) == CorrectionStats.Penalty.NONE
        } ?: return null
        // A lone `i` stands as `I` for the pronoun's sake, not the user's: its
        // capital says nothing about `in`. The service capitalises a sentence's
        // first word itself.
        val shown = if (word == "I") readingCase(fixed) else matchCase(word, readingCase(fixed))
        if (shown == word) return null
        return word to shown
    }

    /**
     * The service put [now] where [was] stood ([edgeLetter]): the last commit
     * reads that way from here on, and its taps are spent.
     */
    fun noteEdgeLetter(was: String, now: String) {
        val last = commits.lastOrNull() ?: return
        if (last.word.trim() != was) return
        commits = commits.dropLast(1) + Commit(now, emptyList(), null)
    }

    /**
     * A committed word re-read with the words after it in sight: "I want to
     * by a car" has `by` wrong once `a car` lands. Each of the last [maxBack]
     * commits before the newest is judged by the context model over the
     * readings the engine had for it when it was committed, with every word
     * after it as context on the right; the reading that fits best replaces
     * it when it beats the typed word by [REVISION_MARGIN] nats, the best
     * such swap over all positions winning. Null when there is no model, no
     * alternatives, or nothing clearly better. Chip-only by contract, like
     * [RevisionAdvisor]: the caller offers, the user applies.
     *
     * [maxBack] 1 is the commit-time question about the previous word; the
     * pause rescoring asks about the last few.
     */
    fun contextRevision(maxBack: Int = 1): Revision? {
        val model = contextModel ?: return null
        // One reading of each for the whole walk: either can be replaced from
        // another thread between two lines of it.
        val commits = commits
        val sentence = sentence
        if (commits.size < 2 || sentence.size < 2) return null
        var best: Revision? = null
        var bestGain = REVISION_MARGIN
        for (back in 1..minOf(maxBack, commits.size - 1, sentence.size - 1)) {
            val judged = commits[commits.size - 1 - back]
            if (judged.alternatives.isEmpty()) continue
            val followers = commits.subList(commits.size - back, commits.size).map { it.word }
            // The sentence as set must end in the judged word and its
            // followers, or the commits no longer describe the field.
            val tail = sentence.subList(sentence.size - 1 - back, sentence.size)
            if (!tail.first().equals(judged.word, ignoreCase = true)) break
            if (tail.drop(1).zip(followers).any { (a, b) -> !a.equals(b, ignoreCase = true) }) break
            val context = sentence.subList(0, sentence.size - 1 - back)
            val candidates = listOf(judged.word) + judged.alternatives
            val scores = revisionScores(model, context, candidates, followers)
            val own = scores.getOrNull(0)?.takeIf { !it.isNaN() } ?: continue
            for (i in 1 until candidates.size) {
                val score = scores.getOrNull(i) ?: continue
                if (score.isNaN()) continue
                val gain = (score - own).toDouble()
                if (gain >= bestGain && !suppressed(candidates[i])) {
                    bestGain = gain
                    best = Revision(judged.word, matchCase(judged.word, displayForm(candidates[i])), followers)
                }
            }
        }
        return best
    }

    /**
     * [ContextModel.revise], answered from [revisionReads] when this very
     * question was asked for the words now standing. The strip asks it up to
     * three times a word (after the commit, after its space, and when the
     * field echoes that space), and each time the model stepped through every
     * reading again. Everything the scores depend on is compared, so a word,
     * a field, a language or a model that changed is asked afresh; what is
     * suppressed is still checked by the caller each time.
     */
    private fun revisionScores(
        model: ContextModel,
        context: List<String>,
        candidates: List<String>,
        followers: List<String>,
    ): FloatArray {
        val question = RevisionQuestion(
            model, context.toList(), candidates, followers, register, contextField, contextSlot(model),
        )
        val known = revisionReads
        known.firstOrNull { it.first == question }?.let { return it.second }
        val scores = model.revise(
            question.context, question.candidates, question.followers, REVISION_MARGIN.toFloat(),
            question.register, question.field, question.slot,
        )
        revisionReads = (listOf(question to scores) + known).take(REVISION_PAUSE_BACK)
        return scores
    }

    /** All [ContextModel.revise] reads. The model has no equality of its own, so it is compared as the object it is. */
    private data class RevisionQuestion(
        val model: ContextModel,
        val context: List<String>,
        val candidates: List<String>,
        val followers: List<String>,
        val register: Register,
        val field: ContextField,
        val slot: Int,
    )

    /**
     * The last few answers of [revisionScores], newest first: one per word the
     * pause rescoring looks back over. Replaced whole, never edited.
     */
    @Volatile
    private var revisionReads: List<Pair<RevisionQuestion, FloatArray>> = emptyList()

    /**
     * The next few words as one chip, joined with spaces: first what this user
     * has written after [previousWord] (and [previousWord2]) often enough to
     * offer whole (#1291, see [LearnedPhrase]), else what the context model
     * would write next, up to [maxWords] words each at least
     * [ContextModel.PHRASE_MIN_PROB] likely at its step. Null when neither is
     * sure of at least two words. Read after [setSentenceContext].
     */
    fun phraseCompletion(
        maxWords: Int = PHRASE_WORDS,
        previousWord: String? = null,
        previousWord2: String? = null,
    ): String? {
        learnedPhrase(previousWord, previousWord2, maxWords)?.let { return it }
        val model = contextModel ?: return null
        val (words, _) = model.phrase(maxWords)
        if (words.size < 2) return null
        if (words.any { suppressed(it) || WordContext.isSentinel(it) }) return null
        return words.joinToString(" ") { displayForm(it) }
    }

    /**
     * The user's own phrase after [previousWord] and [previousWord2], from the
     * pairs and triples they have typed, or null (#1291). Stops at a word that
     * is never to be offered, and at one with no letter in it (a learned
     * emoji follower belongs in the emoji slot, not in a phrase).
     */
    private fun learnedPhrase(previousWord: String?, previousWord2: String?, maxWords: Int): String? {
        val back1 = previousWord?.lowered() ?: return null
        val words = LearnedPhrase.chain(
            back1 = back1,
            back2 = previousWord2?.lowered(),
            maxWords = maxWords,
            triples = { b2, b1 ->
                userLexicon.nextWordsAfter(b2, b1, LearnedPhrase.POOL)
                    .map { LearnedPhrase.Follower(it, userLexicon.trigramCount(b2, b1, it)) }
            },
            pairs = { b1 ->
                userLexicon.nextWords(b1, LearnedPhrase.POOL)
                    .map { LearnedPhrase.Follower(it, userLexicon.bigramCount(b1, it)) }
            },
            accepts = { word ->
                !WordContext.isSentinel(word) && !suppressed(word) && word.any(Char::isLetter)
            },
        )
        if (words.isEmpty()) return null
        return words.joinToString(" ") { displayForm(it) }
    }

    /**
     * Downloaded corpus n-grams for the active language ([NgramPack.EMPTY]
     * until a pack lands). Corpus context: consulted below every personal
     * store, and its counts are damped so one habitual personal pair beats
     * any population prior.
     */
    @Volatile
    var ngramPack: NgramPack = NgramPack.EMPTY

    /**
     * Avro's backend. Bengali is the one phonetic language whose index and
     * spelling map arrive through the constructor, which is history rather than
     * design: every other scheme lives in [extraPhonetic]. Built when Bangla is
     * first typed; until then [bengaliIndexField] and [bornoField] hold what it
     * will be built from. Writes to the three are under [bengaliLock].
     */
    private val bengaliBackend: PhoneticBackend
        get() = bengaliBackendField ?: synchronized(bengaliLock) {
            bengaliBackendField
                ?: PhoneticBackend(bengaliScheme(), bengaliIndexField, spellings).also { bengaliBackendField = it }
        }

    @Volatile
    private var bengaliBackendField: PhoneticBackend? = null

    @Volatile
    private var bengaliIndexField: PhoneticIndex = bengaliIndex

    @Volatile
    private var bornoField = false

    private val bengaliLock = Any()

    private fun bengaliScheme(): PhoneticScheme =
        if (bornoField) PhoneticSchemes.BENGALI_BORNO else PhoneticSchemes.BENGALI

    /**
     * Bengali index, rebuilt when an imported Bengali list arrives so its
     * words become reachable by transliteration too.
     */
    var bengaliIndex: PhoneticIndex
        get() = bengaliIndexField
        set(value) = synchronized(bengaliLock) {
            bengaliIndexField = value
            bengaliBackendField?.index = value
        }

    /**
     * Backends of the phonetic languages other than Bengali that are loaded,
     * by language id. Replaced whole when one is added, dropped or rebuilt; a
     * backend's own index can also be swapped in place when only its word list
     * changed.
     */
    @Volatile
    var extraPhonetic: Map<String, PhoneticBackend> = emptyMap()

    /**
     * What a buffer typed on [languageId]'s phonetic layout is resolved
     * through, or null when [languageId] names no phonetic scheme. A scheme
     * whose data has not been loaded still answers — with its rules alone —
     * because a phonetic layout that commits Latin is never what was asked for.
     */
    /** Whether Bangla is being typed on Borno Phonetic, whose literal reading is not Avro's. */
    var bornoRules: Boolean
        get() = bornoField
        set(value) = synchronized(bengaliLock) {
            bornoField = value
            bengaliBackendField?.scheme = bengaliScheme()
        }

    fun phoneticBackend(languageId: String?): PhoneticBackend? = when (languageId) {
        null -> null
        PhoneticSchemes.BENGALI_LANGUAGE -> bengaliBackend
        else -> extraPhonetic[languageId]
            ?: PhoneticSchemes.forLanguage(languageId)?.let { PhoneticBackend(it, PhoneticIndex.EMPTY) }
    }

    /**
     * The phonetic languages among the primary's secondaries ("Also suggest
     * from"), by language id. On a Latin layout that is not phonetic itself, a
     * word typed in Latin letters is also read through each one's scheme and
     * its readings join the strip in that language's script: `marathi` typed
     * on English offers मराठी (see [withPhoneticSecondaries]). Empty leaves
     * the strip as it was. Not part of the walk, so no generation.
     */
    @Volatile
    var phoneticSecondaries: List<String> = emptyList()

    /**
     * Whether a phonetic layout may commit an English word as English: `hello`
     * typed on Avro stays hello, where it used to come out হ্যালো. Decided per
     * buffer by [PhoneticScriptVerdict]; off, the layout only ever commits its
     * own script and English is something the strip offers. Inert unless
     * English is a secondary language of the layout's ([englishAsSecondary]).
     */
    @Volatile
    private var phoneticAutoEnglishField: Boolean = false
    var phoneticAutoEnglish: Boolean
        get() = phoneticAutoEnglishField
        set(value) {
            if (value == phoneticAutoEnglishField) return
            phoneticAutoEnglishField = value
            generation.incrementAndGet()
        }

    /**
     * Phonetic languages whose space bar commits the letter-for-letter reading
     * rather than a dictionary word that sounds like it. Siblings still fill
     * the strip behind the literal, so "asi" commits আসি and offers আছি; the
     * fixed-spelling map has its own switch and is not affected.
     */
    @Volatile
    private var phoneticSiblingsOffField: Set<String> = emptySet()
    var phoneticSiblingsOff: Set<String>
        get() = phoneticSiblingsOffField
        set(value) {
            if (value == phoneticSiblingsOffField) return
            phoneticSiblingsOffField = value
            generation.incrementAndGet()
        }

    /**
     * Phonetic languages whose readings ignore the words before the one being
     * typed ([inContext]): the strip and the space bar rank a buffer exactly
     * as they would at the start of a sentence. Stored as the switched-off set,
     * so a language nobody has touched reads its context.
     */
    @Volatile
    private var phoneticContextOffField: Set<String> = emptySet()
    var phoneticContextOff: Set<String>
        get() = phoneticContextOffField
        set(value) {
            if (value == phoneticContextOffField) return
            phoneticContextOffField = value
            generation.incrementAndGet()
        }

    /**
     * Whether a space on a phonetic layout may replace a mistyped word with the
     * one its keys were aiming at ([PhoneticCorrection]). Off, the fix still
     * reaches the strip behind the head, as a Latin correction does.
     */
    @Volatile
    private var phoneticAutocorrectField: Boolean = true
    var phoneticAutocorrect: Boolean
        get() = phoneticAutocorrectField
        set(value) {
            if (value == phoneticAutocorrectField) return
            phoneticAutocorrectField = value
            generation.incrementAndGet()
        }

    /**
     * Each phonetic language's romanized spellings, by language id, for
     * [phoneticFix]. The same indexes a glide decodes through, whichever layout
     * is showing, where [glideRomanization] is only ever the current glide's.
     */
    @Volatile
    private var phoneticRomanizedField: Map<String, RomanizedIndex> = emptyMap()
    var phoneticRomanized: Map<String, RomanizedIndex>
        get() = phoneticRomanizedField
        set(value) {
            if (value === phoneticRomanizedField) return
            phoneticRomanizedField = value
            generation.incrementAndGet()
        }

    /**
     * Whether a phonetic layout's strip keeps its first two chips fixed — the
     * buffer as typed in Latin letters, then the rules' reading of it — and
     * what fills the rest; null is the ordinary strip, whose head is whatever
     * a space commits. Only the strip moves: a space commits exactly what it
     * would have ([phoneticCommit]). Not part of the walk, so no generation.
     */
    @Volatile
    var phoneticFixedStrip: PhoneticStripSource? = null

    /**
     * Where each phonetic language shows desktop Avro's candidate list
     * ([PhoneticCandidates]), by language id; a language with no entry shows
     * none. Only [PhoneticCandidateList.STRIP] changes what [suggest] returns:
     * the bar is drawn from [phoneticCandidates] by the caller. The head of the
     * strip, and so what a space commits, never moves. Not part of the walk.
     */
    @Volatile
    var phoneticCandidateLists: Map<String, PhoneticCandidateList> = emptyMap()

    /**
     * Desktop Avro's data, which the candidate list is built from while it is
     * loaded; null until the caller loads it (only while a candidate list is
     * on, since its dictionary is a few megabytes), and the list falls back
     * to the keyboard's own search.
     */
    @Volatile
    var avroDesktop: AvroDesktop? = null

    /** The spellings the user has overruled the script of; see [recordScriptChoice]. */
    @Volatile
    var scriptChoices: PhoneticScriptChoices = PhoneticScriptChoices()

    /**
     * English's corpus n-grams while English rides as a secondary language,
     * so the word after `hello` on Avro is predicted from English rather than
     * from a Bengali pack that has never seen it. [NgramPack.EMPTY] otherwise.
     */
    @Volatile
    var secondaryEnglishNgramPack: NgramPack = NgramPack.EMPTY

    /** Whether English takes part on a phonetic layout at all. */
    private val phoneticMixing: Boolean get() = englishAsSecondary && !englishSources

    /**
     * How much the winning candidate must outscore the runner-up before
     * autocorrect fires, set from the user's confidence slider. Higher is
     * stricter: fewer corrections, but fewer wrong ones. Defaults to
     * [DEFAULT_AUTOCORRECT_CONFIDENCE].
     */
    @Volatile
    var autocorrectConfidence: Double = DEFAULT_AUTOCORRECT_CONFIDENCE

    /**
     * When on, [shouldAutocorrect] may return a two-word split ("kortehobe" →
     * "korte hobe") when no single-word correction fires and both halves are
     * known words that clear the same confidence gate, and [suggest] offers
     * such splits as candidates for an unknown word (#413). Off by default —
     * the IME turns it on from the user's setting; the standalone spell
     * checker judges isolated words and leaves it off.
     */
    @Volatile
    var autocorrectSplits: Boolean = false

    /**
     * Whether [suggest] offers two-word splits on the strip, apart from
     * [autocorrectSplits] (#413). Off by default for the same reason.
     */
    @Volatile
    var stripSplits: Boolean = false

    /**
     * Whether the words a Vietnamese syllable could be with its marks on
     * ([VietnameseForms]) come before the longer words it starts. Off by
     * default: they are on the strip either way, ranked with everything else.
     */
    @Volatile
    var toneFormsFirst: Boolean = false

    /**
     * Whether the strip leaves out the words of the language typed and offers
     * only the ones its other languages have (#1685). The lists stay loaded,
     * so what is typed still counts as a word and is left alone; only
     * [suggest] answers differently.
     */
    @Volatile
    var ownWordsHidden: Boolean = false

    /** Whether [word], offered for [composing], is another language's, the user's own, or no word at all. */
    private fun offeredWithoutOwn(word: String, composing: String): Boolean {
        if (word.isEmpty() || word == composing || word.none(Char::isLetter)) return true
        if (' ' in word) return word.split(' ').all { offeredWithoutOwn(it, composing) }
        val lower = word.lowered()
        if (languagesOwning(lower).any { it != primaryLanguageId }) return true
        if (userLexicon.isAddedByHand(word) || contacts.contains(lower) || apps.contains(lower)) return true
        // A reading of another language's phonetic scheme (मराठी for `marathi`).
        return composing.isNotEmpty() && Character.UnicodeScript.of(word.codePointAt(0)) !=
            Character.UnicodeScript.of(composing.codePointAt(0))
    }

    /**
     * The tone style Vietnamese words are offered in while Vietnamese is the
     * language typed ([VietnameseTones]): true for the old one (hòa), false
     * for the new one (hoà). Both spellings count as one word then. Null, the
     * default, offers every word as its list spells it.
     */
    @Volatile
    private var oldToneStyleField: Boolean? = null
    var oldToneStyle: Boolean?
        get() = oldToneStyleField
        set(value) {
            if (value == oldToneStyleField) return
            oldToneStyleField = value
            generation.incrementAndGet()
        }

    /** [oldToneStyle], when the language typed is one it is about. */
    private fun toneStyle(): Boolean? = oldToneStyleField?.takeIf { primaryLanguageId == VietnameseForms.LANGUAGE }

    /** [word] under the other tone style, or null when it has no other spelling or the styles do not count. */
    private fun toneTwin(word: String): String? = if (toneStyle() == null) null else VietnameseTones.other(word)

    /**
     * [word] in the tone style in use, except that the word [typed] stays as
     * it was typed: somebody who went back to a hòa is not offered hoà for it.
     */
    private fun inToneStyle(word: String, typed: String = ""): String {
        val old = toneStyle() ?: return word
        if (typed.isNotEmpty() && (word == typed || VietnameseTones.other(word) == typed)) return typed
        return VietnameseTones.place(word, old)
    }

    /**
     * [walked] with each word that came back in both tone styles made one, in
     * the style to offer ([inToneStyle]). Left as two, they would be each
     * other's closest rival, and no correction to either could clear the gate.
     */
    private fun mergeToneStyles(
        lower: String,
        walked: List<FuzzyBeamSearch.ScoredCandidate>,
    ): List<FuzzyBeamSearch.ScoredCandidate> {
        if (toneStyle() == null || walked.none { VietnameseTones.other(it.word) != null }) return walked
        val merged = LinkedHashMap<String, FuzzyBeamSearch.ScoredCandidate>(walked.size)
        // Best first, so the spelling met first is the one kept.
        for (c in walked) {
            val word = inToneStyle(c.word, lower)
            val kept = merged[word]
            if (kept == null && word == c.word) {
                merged[word] = c
                continue
            }
            val best = kept ?: c
            merged[word] = FuzzyBeamSearch.ScoredCandidate(
                word, best.score, best.editCost, best.edits, best.completedChars, best.tier,
                maxOf(best.dictScore, c.dictScore), maxOf(best.userScore, c.userScore),
                best.accents, best.slips,
            )
        }
        return merged.values.toList()
    }

    /**
     * When on, a composing word carrying exactly one digit may be corrected
     * by a same-length substitution at that digit ("as3" → "ase", a
     * number-row slip above the intended letter). Off by default: only the
     * IME path that actually buffers number-row digits into words sets it,
     * so the spell checker never rewrites genuine alphanumerics.
     */
    @Volatile
    var digitSlipCorrections: Boolean = false

    /**
     * Whether a word typed without its apostrophe may be read as the word
     * that has one — "Fix missing apostrophes", from the settings.
     *
     * Read here rather than only at the call that commits, because the strip
     * has to agree with the space bar: with the setting off the reading is
     * not offered either, and with it on it leads. Defaults to on, which is
     * the setting's own default and the right answer for the spell checker,
     * which never reaches the IME's settings at all.
     */
    @Volatile
    var apostropheFixes: Boolean = true

    /**
     * Letters flanking the spacebar on the active layout's bottom row: a
     * stray one of these between two known words is read as a fat-fingered
     * space by [splitCandidates]. Defaults to the QWERTY family's set.
     */
    @Volatile
    var spaceAdjacentKeys: String = SPACE_ADJACENT_DEFAULT

    /**
     * Words the user never wants offered. Stored lowercased; any candidate
     * whose lowercase form is in here is dropped from the strip and never used
     * as an autocorrect target. This only suppresses *suggesting* the word —
     * the user can still type and commit it. Empty by default.
     *
     * An entry between slashes is a pattern ([BlacklistPatterns]), matched
     * against the whole candidate. Setting the list builds [blacklistMatcher]
     * once, so a keystroke never compiles anything.
     */
    @Volatile
    var blacklist: Set<String> = emptySet()
        set(value) {
            field = value
            blacklistMatcher = BlacklistMatcher.of(value)
        }

    /** [blacklist] split into a word set and compiled patterns; see [BlacklistMatcher]. */
    @Volatile
    private var blacklistMatcher: BlacklistMatcher = BlacklistMatcher.NONE

    /**
     * American spellings English's word list in use has respelled (#999): set
     * while that list is a Canadian, British or Australian one, empty
     * otherwise. The list itself never offers `color`, but the word pairs and
     * the context model learned their English from American text and did, at
     * the top of the strip. Such a word is held back like a blacklisted one,
     * unless the list in use has it after all or the user added it by hand.
     */
    @Volatile
    var regionalAvoid: Set<String> = emptySet()
        set(value) {
            // Read as a hash set of 726 spellings; packed it is a seventh.
            field = PackedWordSet.of(value)
        }

    /**
     * The languages whose word list in use was put together by hand rather
     * than counted from text: the list bundled for English, and AOSP's lists
     * ([com.wasimaster.wmkeyboard.core.dictionaries.WordlistSource.AOSP]).
     * Fed by the IME from what is on disk for each language.
     *
     * A counted list holds the typos and the accentless spellings of the text
     * it was counted from, which is what [typoShadowed] and [accentShadowed]
     * are for. A curated list holds neither: every entry is a word somebody
     * meant to be there, however rare it is next to its neighbour. Read with
     * those two rules anyway, AOSP's English list lost `gay` (kept at the
     * bottom of its scale on purpose) to `may`, its Portuguese list `formula`
     * to `fórmula` and its Turkish list `söyle` to `şöyle`, each typed right
     * and rewritten at the space.
     */
    @Volatile
    var curatedLists: Set<String> = emptySet()

    /**
     * Per-word rank adjustments from the word card (#99): key -> steps in
     * [WordRanks.MIN_STEPS]..[WordRanks.MAX_STEPS], fed from
     * [WordRanks.snapshot]. Each step moves the word by [RANK_OFFSET_STEP]
     * in log-score — the unit one engine rank is worth to the reranker
     * ([NgramReranker.RANK_STEP]) — so +1 is roughly "one place up against
     * equals". It re-ranks and never hides: a word pushed to the bottom still
     * surfaces when nothing else matches, and the blacklist is what hides
     * one. Autocorrect never reads it: a rank the user asked for on the strip
     * is not a licence to rewrite what they typed.
     */
    @Volatile
    var rankOffsets: Map<String, Int> = emptyMap()

    /** [word]'s adjustment in log-score, 0.0 for the common case of none. */
    private fun rankOffset(word: String): Double {
        if (rankOffsets.isEmpty()) return 0.0
        val lower = word.lowercase()
        val steps = rankOffsets[lower] ?: toneTwin(lower)?.let(rankOffsets::get) ?: return 0.0
        return steps * RANK_OFFSET_STEP
    }

    /**
     * When on, words on the bundled [offensiveByLanguage] lists are treated like the
     * blacklist: never offered in the strip and never used as an autocorrect
     * target, so the keyboard won't suggest or "correct" a neutral typo into a
     * slur. The user can still type and commit any of them verbatim — this only
     * suppresses *suggesting* them. Off lets them suggest like any other word.
     */
    @Volatile
    var blockOffensiveWords: Boolean = false

    /**
     * The bundled lists of potentially-offensive words, lowercased, by the
     * language whose list flags them. Only consulted when
     * [blockOffensiveWords] is on. Empty until the service loads them.
     *
     * By language so that a flag can be weighed against the language a word
     * actually belongs to (#465). English's list holds `wel`, `nog` and
     * `ging`, which are harmless everyday Dutch; read as one set, they
     * vanished from a Dutch keyboard that had English on too.
     *
     * Kept packed ([PackedWordSet]) whatever sets are handed in: English's
     * list alone is 7,748 words, 530 KB as the hash set the service reads them
     * into and 94 KB packed. Ukrainian, Polish and Russian lists are as long
     * again each. And kept once: the union of them all, which the first look
     * used to be made in, was a second copy of every word.
     */
    @Volatile
    var offensiveByLanguage: Map<String, Set<String>> = emptyMap()
        set(value) {
            val packed = value.mapValues { (_, words) -> PackedWordSet.of(words) }
            field = packed
            // After the map, which has the last word on a flag found here.
            offensiveLists = packed.values.toTypedArray()
        }

    /** The lists of [offensiveByLanguage] alone: asked for every candidate the strip weighs, without an iterator each time. */
    @Volatile
    private var offensiveLists: Array<PackedWordSet> = emptyArray()

    /**
     * When on, a word typed entirely in capitals (SHOUTING, or an acronym like
     * ASAP, OFC) is never autocorrected — those are deliberate, and "fixing"
     * them to a lowercase dictionary word is almost always wrong. Off treats
     * all-caps like any other word. Set from the user's setting.
     */
    @Volatile
    var skipAllCapsAutocorrect: Boolean = true

    /**
     * The capitals each loaded word list spells its words with, by language
     * id (#481); see [DictionaryCapitals]. Read for the language being typed
     * and its secondaries, so the IME hands over every language's once and
     * a language switch needs no second call.
     *
     * Outside the walk's [generation] for the reason [systemWordCases] is:
     * this decides how a word is written, never which words are found.
     */
    @Volatile
    var dictionaryCapitals: Map<String, WordSource> = emptyMap()

    /**
     * Capitals shipped with the app for a language whose bundled list has
     * none (#517): English's is all lower case, so without a download "monday"
     * and "london" never got their capital. Asked after [dictionaryCapitals],
     * so a downloaded list that spells a word its own way still decides it.
     */
    @Volatile
    var bundledCapitals: Map<String, WordSource> = emptyMap()

    /** The user's switch over [dictionaryCapitals]. */
    @Volatile
    var dictionaryCapitalsEnabled: Boolean = true

    /**
     * Whether a contact's capitals may be written ([contactCapital]), on top
     * of [dictionaryCapitalsEnabled]. The IME turns it off in incognito.
     */
    @Volatile
    var contactCapitalsEnabled: Boolean = true

    /**
     * Off while typing in an app, or under a mode, set to no automatic
     * capitals (#1341): every word is then offered, glided and corrected to in
     * small letters, whoever spells it with a capital, the lists, the openers
     * of a sentence, a contact and the user's own memory alike. Two things
     * still give one: a capital typed in the word itself ([matchCase]), and a
     * spelling the user pinned. The IME sets it per field.
     */
    @Volatile
    var automaticCapitals: Boolean = true

    /**
     * Every cased spelling of the loaded word lists whose language writes its
     * capitals as letters of their own, by language id
     * ([DictionaryCapitals.spellingsOf]). Klingon's `qaH` and `QaH` are two
     * words under one key, which one shape per key in [dictionaryCapitals]
     * cannot hold. Outside [generation] for the same reason that is.
     */
    @Volatile
    var dictionarySpellings: Map<String, WordSource> = emptyMap()

    /**
     * Whether the language being typed spells with its capitals (Klingon):
     * a candidate is then offered in the spellings [caseExactForms] allows and
     * never re-cased to follow what was typed, since a capital there is a
     * different letter rather than a different position in the sentence.
     */
    private val caseExact: Boolean
        get() = primaryLanguageId.isNotEmpty() && LanguageRegistry.byId(primaryLanguageId).letterCaseIsSpelling

    /**
     * How many times a word has to be typed before being learned protects it
     * from autocorrect. Set from the user's setting.
     *
     * 1 is what the keyboard always did: one committed word was permanently
     * exempt, which is fine for a name and wrong for a typo. Raising it means
     * a word has to be typed more than once before autocorrect leaves it
     * alone. Ranking is unaffected either way.
     */
    @Volatile
    var learnedWordMinCount: Int = 1

    /**
     * How far the strip reaches for the next word: off, the user's own
     * followers only, everything (the default), or everything with the
     * corpus followers carried into typed words too. Set from the user's
     * next-word settings; see [NextWordReach].
     */
    @Volatile
    var nextWordReach: NextWordReach = NextWordReach.NORMAL

    /**
     * The user's "Language model strength", a factor on [LM_BLEND] and
     * [LM_BLEND_CAP] in [blendContextModel]: 1 is the shipped blend, 0 keeps
     * the context model out of a typed word's ranking (it still predicts the
     * next word and re-reads the last one), 2 doubles both its weight and the
     * most it may move a word.
     */
    @Volatile
    var lmStrength: Double = 1.0

    /**
     * Autocorrect's memory of its own mistakes: per-pair revert penalties and
     * the fired/reverted ratio behind [adaptiveConfidence]. The default is a
     * memory-only instance (null file), so tests and locked-boot sessions get
     * the session-scoped guarantees with no storage; the IME swaps in the
     * persisted store from attachPersonalStores.
     */
    @Volatile
    var correctionStats: CorrectionStats = CorrectionStats(null)

    /**
     * What the user's own fixes have taught: the pairs [decideCorrection]
     * consults first, and the slips behind them, which reach the walk as
     * [editHabits]. Read after the walk, so no generation bump. Memory-only by
     * default; the IME swaps in the persisted store from attachPersonalStores.
     */
    @Volatile
    var correctionMemory: CorrectionMemory = CorrectionMemory(null)

    /**
     * This user's learned slips, pricing the walk's edits ([EditHabits]).
     * Structural equality on the setter: the IME rebuilds the snapshot every
     * time a fix settles, and only a changed one may invalidate the cached
     * walk.
     */
    @Volatile
    private var editHabitsField: EditHabits = EditHabits.NONE
    var editHabits: EditHabits
        get() = editHabitsField
        set(value) {
            if (value == editHabitsField) return
            editHabitsField = value
            generation.incrementAndGet()
        }

    /**
     * Bigram witness for a taught fix of a real word ("form" → "from"): built
     * over the same personal, corpus and seed counts the revision chip uses.
     */
    private val contextAdvisor: RevisionAdvisor by lazy {
        RevisionAdvisor(userLexicon, seedBigrams) { ngramPack }
    }

    /**
     * What the user did with the words earlier glides gave them, as a nudge
     * on a decode's scores (issue #52). Memory-only by default, like
     * [correctionStats]; the IME swaps in the persisted store.
     */
    @Volatile
    var glideOutcomes: GlideOutcomes = GlideOutcomes(null)

    /**
     * When on, the effective confidence gate is scaled by the user's recent
     * revert rate — a keyboard being corrected-then-undone often demands more
     * certainty before forcing anything. The slider setting stays the anchor.
     */
    @Volatile
    var adaptiveConfidence: Boolean = true

    /**
     * Register of the field being typed into, set by the IME from the target
     * app and field kind when the user enables register priors. CASUAL nudges
     * chat-speak up, FORMAL pushes it down; NEUTRAL (always, when the setting
     * is off) changes nothing. Ranking only — never gates what commits.
     */
    @Volatile
    var register: Register = Register.NEUTRAL

    /**
     * Records that the user undid the autocorrect of [typed] into [corrected].
     * The exact pair is blocked for the run of typing and penalized across
     * sessions; other corrections of the same typed word are untouched.
     *
     * [deliberate] is false for a verdict read back off the field once the text
     * settled, rather than a backspace pressed on the correction itself. Those
     * carry a trap: a user who never noticed the fix, went back to correct
     * their own typo and produced the same typo again leaves the field looking
     * exactly like a rejection. So an indirect verdict whose surviving spelling
     * is not a word at all is thrown away rather than believed — nobody stands
     * by a spelling no dictionary and no personal store has ever seen, and the
     * one reading that fits is that the typo was reproduced. A genuinely
     * personal word (a name, a nickname, a transliteration) reaches
     * [isKnownWord] on its own through [PendingLearn] after a few sightings,
     * and its rejections count in full from then on.
     *
     * [survivor] is the spelling actually standing where the fix was. It is
     * [typed] for the settle verdict above; when the user rewrote the fix into
     * a *third* word by hand it is that word, and being a real word it passes
     * the gate — the correction was wrong, whatever the original typo was.
     */
    fun rejectCorrection(
        typed: String,
        corrected: String,
        deliberate: Boolean = true,
        survivor: String = typed,
    ) {
        if (typed.isEmpty() || corrected.isEmpty()) return
        if (!deliberate && correctionStats.memory != UndoMemory.STRICT && !isKnownWord(survivor)) {
            return
        }
        correctionStats.recordRevert(typed, corrected, deliberate = deliberate)
        // A fix the user taught and has now undone: the penalty above stops it
        // firing, and this keeps the memory (and its viewer) honest about it.
        correctionMemory.unteach(typed, corrected)
    }

    private val emptyTrie: WordSource = PackedTrie.EMPTY

    /** True when [word] is on the suggestion blacklist, as a word or by a pattern (case-insensitive). */
    private fun blacklisted(word: String): Boolean {
        if (blacklist.isEmpty()) return false
        val lower = word.lowercase()
        // Blocked in one Vietnamese tone style, it would come back in the other.
        return blacklistMatcher.matches(lower) || toneTwin(lower)?.let(blacklistMatcher::matches) == true
    }

    /** True when the offensive filter is on and [word] is a blocked word. */
    private fun offensive(word: String): Boolean {
        val lists = offensiveLists
        if (!blockOffensiveWords || lists.isEmpty()) return false
        val lower = word.lowered()
        if (lists.none { lower in it }) return false
        // A word the user added by hand is one they asked for by name.
        if (userLexicon.isAddedByHand(lower)) return false
        return !clearedByItsLanguage(lower)
    }

    /**
     * Whether [lower], flagged by some language's list, is really a word of a
     * language that does not flag it (#465): the mix knows it, and none of the
     * languages that flag it does. A flagging language outside the mix cannot
     * be asked, so its flag stands, and so does the flag on a word nobody's
     * list knows.
     */
    private fun clearedByItsLanguage(lower: String): Boolean {
        val byLanguage = offensiveByLanguage
        if (byLanguage.isEmpty()) return false
        val owners = languagesOwning(lower)
        if (owners.isEmpty()) return false
        val mix = mixLanguageIds()
        return byLanguage.none { (langId, words) ->
            lower in words && (langId in owners || langId !in mix)
        }
    }

    /**
     * True when [word] must not be offered or used as an autocorrect target:
     * [withheld], or a German spelling nothing but a counted list vouches for
     * ([outdated]).
     */
    private fun suppressed(word: String): Boolean = withheld(word) || outdated(word)

    /** [suppressed] for a reason of the user's own or of their settings. */
    private fun withheld(word: String): Boolean = blacklisted(word) || offensive(word) || regionallyAvoided(word)

    /**
     * Whether [word] is an [oldGerman] spelling the user has not asked for: one
     * added by hand, in Android's dictionary, or the name of a contact or an
     * app is theirs, and so is a word of a clip or note they have suggested.
     *
     * Having learned it is not asking for it. Autocorrect put *daß* in for
     * people who never wrote it, and what it puts in is learned like anything
     * else. Typed, it stays as it is either way ([decideCorrectionOf]).
     */
    private fun outdated(word: String): Boolean {
        if (word.none { it == 'ß' || it == 'ẞ' }) return false
        val lower = word.lowered()
        if (!oldGerman(lower)) return false
        return !userLexicon.isAddedByHand(lower) && !systemDictionary.contains(lower) &&
            !contacts.contains(lower) && !apps.contains(lower) && !passages.contains(lower)
    }

    /**
     * Whether [lower] is one of [OldGermanSpellings] and German is what it is
     * written in: the language being typed, or one riding beside it whose list
     * is the only one in use to hold the word.
     */
    private fun oldGerman(lower: String): Boolean {
        if (lower !in OldGermanSpellings) return false
        if (baseLanguage(primaryLanguageId) == OldGermanSpellings.LANGUAGE) return true
        val (german, others) = secondaryDictionaries.partition {
            baseLanguage(it.langId) == OldGermanSpellings.LANGUAGE
        }
        return german.isNotEmpty() && others.none { it.source.contains(lower) } &&
            !activeDictionary.contains(lower) && !customDictionary.contains(lower)
    }

    /**
     * Whether [word] is an old German spelling ([OldGermanSpellings]) being
     * typed as German: never offered, and never replaced once typed. For the
     * rules that act on a typed word without asking [decideCorrection].
     */
    fun keepsOldSpelling(word: String): Boolean = oldGerman(word.lowered())

    /** Whether [word] is an American spelling the English list in use replaced; see [regionalAvoid]. */
    private fun regionallyAvoided(word: String): Boolean {
        if (regionalAvoid.isEmpty()) return false
        val lower = word.lowered()
        return lower in regionalAvoid && !dictionary.contains(lower) && !userLexicon.isAddedByHand(lower)
    }

    /** Whether the strip would hold [word] back: on the blacklist, or a blocked offensive word. */
    fun suppresses(word: String): Boolean = suppressed(word)

    /**
     * Whether a list the user imported holds a word. Only asked about a
     * [ContractionStubs] word, which such a list keeps: it is the user's own.
     */
    @Volatile
    var importedHolds: (String) -> Boolean = { false }

    /**
     * Whether [word], found for [typed], is an English contraction a word list
     * cut at its apostrophe (`that'`, #240), which is never offered. Kept when
     * the user learned, added or imported it, when a list of a language
     * [ContractionStubs] was not read for holds it, and when [typed] ends on
     * an apostrophe too, so what was typed always stands.
     *
     * Asked where words are offered, not in [rankedFor]: [knownWordSlips]
     * takes a walk short of [WALK_K] for one that ran out of words.
     */
    private fun contractionStub(word: String, typed: String): Boolean {
        if (!ContractionStubs.isStub(word)) return false
        if (typed.isNotEmpty() && WordContext.isApostrophe(typed.last())) return false
        val lower = word.lowered()
        if (userLexicon.contains(lower) || systemDictionary.contains(lower) || importedHolds(lower)) return false
        fun elsewhere(langId: String, source: WordSource): Boolean =
            !ContractionStubs.coversLanguage(baseLanguage(langId)) && source.contains(lower)
        return !elsewhere(primaryLanguageId, activeDictionary) && !elsewhere(primaryLanguageId, customDictionary) &&
            secondaryDictionaries.none { elsewhere(it.langId, it.source) }
    }

    /** The bundled dictionary, or an empty one when [englishSources] is off. */
    private val activeDictionary: WordSource
        get() = if (englishSources) dictionary else emptyTrie

    /**
     * Fraction of its real frequency at which bundled English participates as a
     * secondary language: the base [SECONDARY_ENGLISH_DIVISOR] scaled by how
     * much the user actually mixes English in. At the neutral (untrained)
     * confidence this is exactly `1 / SECONDARY_ENGLISH_DIVISOR`, matching the
     * old fixed behaviour. A downloaded English list is first brought down to
     * the bundled one's scale (see [SourceScales]).
     */
    private fun englishSecondaryFactor(): Double =
        sourceScales().english * mixConfidence.confidenceFor(EN) * fieldFactorFor(EN)

    /** Adaptive weight for a secondary language's imported list. */
    private fun secondaryWeightOf(langId: String): Double =
        (sourceScales().secondary[langId] ?: SECONDARY_WORD_WEIGHT.toDouble()) *
            mixConfidence.confidenceFor(langId) * fieldFactorFor(langId)

    /** [englishSecondaryFactor] for the list's counts as the walk reads them ([RankScale]). */
    private fun englishSecondaryRankFactor(): Double =
        sourceScales().englishRank * mixConfidence.confidenceFor(EN) * fieldFactorFor(EN)

    /** [secondaryWeightOf] for the list's counts as the walk reads them ([RankScale]). */
    private fun secondaryRankWeightOf(langId: String): Double =
        (sourceScales().secondaryRank[langId] ?: SECONDARY_WORD_WEIGHT.toDouble()) *
            mixConfidence.confidenceFor(langId) * fieldFactorFor(langId)

    /**
     * The multiplier each word list is read at, before the mix adapts it.
     *
     * Every weight and threshold in this engine was tuned against the bundled
     * English list, whose commonest word is [REFERENCE_TOP_FREQUENCY]: user
     * words at ×500, contacts at ×3000, the lone-candidate autocorrect floor,
     * a flat imported list lifted ×100 to mid-dictionary. A downloaded list is
     * on another scale entirely. It carries corpus counts with its commonest
     * word in the tens of millions, so read as is it outweighed everything
     * else, and an unopposed correction cleared [SOLO_RUNNER_UP_SCORE] by ten
     * nats whatever it reached: a Greek list corrected every word it did not
     * know (#403). As a secondary language it put Italian `visita` over the
     * English `visit` typed in full (#653).
     *
     * So any list whose commonest word, at its usual weight, lands above the
     * reference is scaled down to land on it, which moves every word of it by
     * the same amount in log space and keeps its own ranking intact. A list
     * already on the reference scale, or a flat one, keeps exactly its old
     * weight. Secondaries are put at [SECONDARY_SCALE_SHARE] of the primary's
     * commonest word, English as a secondary at the same share of the
     * reference, which is what the bundled list there always had.
     */
    private class SourceScales(
        val active: Double,
        val custom: Double,
        val english: Double,
        val secondary: Map<String, Double>,
        /** The same multipliers for the counts as the walk reads them, through [RankScale]. */
        val activeRank: Double = active,
        val customRank: Double = custom,
        val englishRank: Double = english,
        val secondaryRank: Map<String, Double> = secondary,
        val activeScale: RankScale = RankScale.RAW,
        val customScale: RankScale = RankScale.RAW,
        val englishScale: RankScale = RankScale.RAW,
        val secondaryScale: Map<String, RankScale> = emptyMap(),
    )

    private fun sourceScales(): SourceScales {
        val gen = generation.get()
        sourceScalesCache?.let { (cachedGen, scales) -> if (cachedGen == gen) return scales }
        val tops = SourceTops(
            active = topFrequency(activeDictionary),
            custom = topFrequency(customDictionary),
            english = topFrequency(dictionary),
            secondary = secondaryDictionaries.associate { it.langId to topFrequency(it.source) },
        )
        val anchors = SourceTops(
            active = countAtAnchor(activeDictionary),
            custom = countAtAnchor(customDictionary),
            english = countAtAnchor(dictionary),
            secondary = secondaryDictionaries.associate { it.langId to countAtAnchor(it.source) },
        )
        val raw = weightsFor(tops)
        val ranked = weightsFor(tops.zip(anchors, ::rankedTop))
        return SourceScales(
            active = raw.active, custom = raw.custom, english = raw.english, secondary = raw.secondary,
            activeRank = ranked.active, customRank = ranked.custom, englishRank = ranked.english,
            secondaryRank = ranked.secondary,
            activeScale = rankScaleOf(tops.active, anchors.active),
            customScale = rankScaleOf(tops.custom, anchors.custom),
            englishScale = rankScaleOf(tops.english, anchors.english),
            secondaryScale = tops.secondary.mapValues { (langId, top) -> rankScaleOf(top, anchors.secondary[langId] ?: 0) },
        ).also { sourceScalesCache = gen to it }
    }

    /** Each word list's commonest count: what its multiplier is worked out from. */
    private class SourceTops(
        val active: Int,
        val custom: Int,
        val english: Int,
        val secondary: Map<String, Int>,
    ) {
        /** Each list's count beside the same list's in [other], through [f]. */
        fun zip(other: SourceTops, f: (Int, Int) -> Int) = SourceTops(
            f(active, other.active),
            f(custom, other.custom),
            f(english, other.english),
            secondary.mapValues { (langId, top) -> f(top, other.secondary[langId] ?: 0) },
        )
    }

    /** [SourceScales]' multipliers for lists whose commonest counts are [tops]. */
    private fun weightsFor(tops: SourceTops): SourceScales {
        val active = scaledWeight(tops.active, 1.0, REFERENCE_TOP_FREQUENCY)
        val custom = scaledWeight(tops.custom, CUSTOM_WORD_WEIGHT.toDouble(), REFERENCE_TOP_FREQUENCY)
        val primaryTop = maxOf(tops.active * active, tops.custom * custom)
            .takeIf { it > 0.0 } ?: REFERENCE_TOP_FREQUENCY
        val english = if (englishAsSecondary && !englishSources) {
            scaledWeight(
                tops.english,
                1.0 / SECONDARY_ENGLISH_DIVISOR,
                REFERENCE_TOP_FREQUENCY / SECONDARY_ENGLISH_DIVISOR,
            )
        } else {
            1.0 / SECONDARY_ENGLISH_DIVISOR
        }
        val secondary = HashMap<String, Double>(tops.secondary.size * 2)
        for ((langId, top) in tops.secondary) {
            secondary[langId] = scaledWeight(top, SECONDARY_WORD_WEIGHT.toDouble(), primaryTop * SECONDARY_SCALE_SHARE)
        }
        return SourceScales(active, custom, english, secondary)
    }

    /**
     * How the walk reads a list whose commonest count is [top] and whose
     * count at [RankScale.ANCHOR_RANK] is [atAnchor] ([RankScale.forList]):
     * on a log line pinned to the bundled list's by rank when it carries
     * corpus counts, whether its top lands above the reference the engine is
     * tuned on or, for a small corpus, under it; as stored otherwise: the
     * bundled lists themselves, a flat list, a list too short to rank.
     */
    private fun rankScaleOf(top: Int, atAnchor: Int): RankScale =
        RankScale.forList(top, atAnchor, REFERENCE_TOP_FREQUENCY, SCALE_TOLERANCE)

    /**
     * [source]'s count at [RankScale.ANCHOR_RANK], read from the walker that
     * holds its commonest word; 0 when it has none to give.
     */
    private fun countAtAnchor(source: WordSource): Int =
        source.walkers().maxByOrNull { it.maxSubtree(it.root) }?.countAtRank(RankScale.ANCHOR_RANK) ?: 0

    /** [top] as the walk reads it: the reference itself on any log line. */
    private fun rankedTop(top: Int, atAnchor: Int): Int =
        if (rankScaleOf(top, atAnchor).isRaw) top else REFERENCE_TOP_FREQUENCY.toInt()

    @Volatile
    private var sourceScalesCache: Pair<Long, SourceScales>? = null

    /**
     * [weight], lowered just enough that a list whose commonest word is [top]
     * tops out at [target]. Never raised: a flat list stays where its weight
     * puts it. The small tolerance keeps the bundled list, whose stored top
     * is rounded by the file format, at exactly its old weight.
     */
    private fun scaledWeight(top: Int, weight: Double, target: Double): Double {
        val effective = top * weight
        return if (top <= 0 || effective <= target * SCALE_TOLERANCE) weight else target / top
    }

    /** The highest frequency anywhere in [source]: its walkers' root bound. */
    private fun topFrequency(source: WordSource): Int =
        source.walkers().maxOfOrNull { it.maxSubtree(it.root) } ?: 0

    /**
     * The languages taking part in the current mix: the primary, bundled
     * English when it rides as a secondary, and each secondary list.
     */
    private fun mixLanguageIds(): List<String> {
        val ids = ArrayList<String>(secondaryDictionaries.size + 2)
        if (primaryLanguageId.isNotEmpty()) ids.add(primaryLanguageId)
        if (englishAsSecondary && !englishSources && EN !in ids) ids.add(EN)
        for (t in secondaryDictionaries) if (t.langId !in ids) ids.add(t.langId)
        return ids
    }

    /**
     * Every language of the mix whose dictionary knows [lower], including the
     * language a learned word is tagged with. A word valid in several is
     * evidence for all of them at once — which is exactly why it moves the
     * field mix nowhere.
     */
    /**
     * The languages of the mix that know [word] — the same classification the
     * field mix uses, for callers keeping a tally of their own (the per-app
     * habit). Empty with no mix configured, so a monolingual keyboard records
     * nothing.
     */
    fun owningLanguages(word: String): Set<String> =
        if (secondaryDictionaries.isEmpty() && !englishAsSecondary) emptySet() else languagesOwning(word.lowercase())

    private fun languagesOwning(lower: String): Set<String> {
        // Each list that has the word, with the word's count as a share of
        // that list's commonest: lists count on different scales, so only
        // shares can be compared.
        val listed = HashMap<String, Double>(4)
        fun listedIn(langId: String, source: WordSource) {
            val frequency = source.frequencyOf(lower)
            if (frequency <= 0) return
            val top = topFrequency(source)
            // A flat list (an import, every word at 1) says nothing about how
            // common the word is: it owns the word but can neither outrank
            // another list's claim nor lose its own.
            val share = if (top <= 1) FLAT_LIST_SHARE else frequency.toDouble() / top
            listed.merge(langId, share, ::maxOf)
        }
        if (primaryLanguageId.isNotEmpty()) {
            listedIn(primaryLanguageId, activeDictionary)
            listedIn(primaryLanguageId, customDictionary)
        }
        if (englishAsSecondary && !englishSources) listedIn(EN, dictionary)
        for (t in secondaryDictionaries) listedIn(t.langId, t.source)
        // A big list knows most of its neighbour's words at a count of a few:
        // the Hinglish list has good, morning and you, the English one has
        // hai and ki. Counted as owned by both, every English word typed in
        // Hinglish voted Hinglish too, so the field could never lean English
        // and English sank under Hinglish's completions (#1292). A list owns
        // the word only where it is within OWNERSHIP_RATIO of the best share.
        val best = listed.values.filter { it != FLAT_LIST_SHARE }.maxOrNull() ?: 0.0
        val owners = HashSet<String>(4)
        for ((langId, share) in listed) {
            if (share == FLAT_LIST_SHARE || share * OWNERSHIP_RATIO >= best) owners.add(langId)
        }
        // A learned word's tag is only the layout it was typed on, so where a
        // list knows the word the list says whose it is. Counted on top, a
        // German word once typed on the English layout was English as well,
        // every German word after two English ones was a word of both, and
        // the field never leaned German again until the layout was switched
        // (#1874, #1876). A tag set by hand still counts.
        userLexicon.languageOf(lower)?.let { tag ->
            if (listed.isEmpty() || userLexicon.isLanguagePinned(lower)) owners.add(tag)
        }
        if (primaryLanguageId.isNotEmpty() && primaryLanguageId !in owners && primaryLanguageId !in listed) {
            val backend = phoneticBackend(primaryLanguageId)
            when {
                backend == null -> Unit
                // The language's own list. For Bangla and Hindi that list
                // reaches the engine as the phonetic index and as nothing
                // else — there is no trie of it among the walk sources — so
                // without this no Bangla word typed on Avro was ever counted
                // as Bangla, and the field could only be seen leaning English.
                backend.index.frequencyOf(lower) > 0 -> owners.add(primaryLanguageId)
                // A listed loanword is a word of both: `ok` and `phone` are as
                // much Banglish as English, so writing one says nothing about
                // which language the sentence is in. Counted for English alone,
                // `ok to bolo` had তো coming out as "to".
                backend.spellings.isLoanword(lower) -> owners.add(primaryLanguageId)
                // A language running on its rules with nothing downloaded has
                // no list to know its own words by, so its script stands in.
                // Only then: with a list, a native word the list does not have
                // is as likely a collision the keyboard just got wrong (ঈ for
                // "I"), and counting it would have the mistake vote for itself.
                backend.index.isEmpty && lower.any(backend.scheme.isNative) -> owners.add(primaryLanguageId)
            }
        }
        // A word in a phonetic secondary's script, picked from the strip of a
        // Latin layout: the layout's own words are never in that script, so
        // the script alone says whose word it is.
        for (id in phoneticSecondaries) {
            val scheme = phoneticBackend(id)?.scheme ?: continue
            if (lower.any(scheme.isNative)) owners.add(id)
        }
        return owners
    }

    /**
     * Weight multiplier the field's own words earn [langId]: above 1 when the
     * field is being written in it, below 1 when it is clearly being written
     * in another language of the mix, exactly 1 while there is no evidence —
     * so an empty field behaves as if detection did not exist. Cached per
     * walk generation; every mutation of the field mix bumps the generation.
     */
    private fun fieldFactorFor(langId: String): Double {
        if (langId.isEmpty()) return 1.0
        val gen = generation.get()
        fieldFactorCache?.let { (cachedGen, factors) ->
            if (cachedGen == gen) return factors[langId] ?: 1.0
        }
        val factors = computeFieldFactors()
        fieldFactorCache = gen to factors
        return factors[langId] ?: 1.0
    }

    @Volatile
    private var fieldFactorCache: Pair<Long, Map<String, Double>>? = null

    /**
     * One multiplier per mix language, from each one's share of the field's
     * classified words relative to its strongest rival: `e^(shift·ramp·delta)`
     * with delta in [-1, 1]. A pure-Banglish field at full evidence boosts
     * bn_rom by `e^shift` and damps English by the same, bridging the raw
     * frequency gap between a freq-1 romanized list and the bundled English
     * corpus; a 50/50 field moves nothing.
     */
    private fun computeFieldFactors(): Map<String, Double> {
        val shift = fieldDetectionShift
        if (shift <= 0.0) return emptyMap()
        val shares = fieldMix.shares() ?: return emptyMap()
        val langs = mixLanguageIds()
        if (langs.size < 2) return emptyMap()
        val factors = HashMap<String, Double>(langs.size * 2)
        for (lang in langs) {
            var rival = 0.0
            for (other in langs) {
                if (other != lang) rival = maxOf(rival, shares.shareOf(other))
            }
            val delta = shares.shareOf(lang) - rival
            if (delta != 0.0) factors[lang] = exp(shift * shares.ramp * delta)
        }
        return factors
    }

    /**
     * The language the field is being written in right now: the primary
     * unless detection is on and another mix language clearly dominates the
     * field's words. This is what the learned-word damp treats as "active",
     * so the user's Banglish habits stop being handicapped the moment the
     * field itself turns Banglish.
     */
    private fun detectedLanguageId(): String {
        val active = primaryLanguageId
        if (active.isEmpty() || fieldDetectionShift <= 0.0) return active
        val shares = fieldMix.shares() ?: return active
        var top = active
        var topShare = shares.shareOf(active)
        for (lang in mixLanguageIds()) {
            val share = shares.shareOf(lang)
            if (share > topShare) {
                top = lang
                topShare = share
            }
        }
        return if (topShare - shares.shareOf(active) >= DETECTED_MARGIN) top else active
    }

    /** English's bundled frequency when it is a secondary language, else 0. */
    private fun secondaryEnglishFrequencyOf(word: String): Int =
        if (englishAsSecondary && !englishSources) {
            (dictionary.frequencyOf(word) * englishSecondaryFactor()).toInt()
        } else {
            0
        }

    private val beam = FuzzyBeamSearch()
    private val beamWorkspace = ThreadLocal.withInitial { BeamWorkspace() }

    /**
     * The weights the user asked for — the shipped [GlideBeam.Tuning] with
     * whatever they have moved on top. The decoders are built from
     * [languageTuning], which is this with the language's profile applied.
     *
     * Held rather than read per stroke because [GlideBeam] takes its tuning at
     * construction. It holds nothing else (the workspace is the caller's), so
     * replacing one costs an allocation and no state, which is what makes a
     * setting that changes a weight cheap enough to apply this way.
     */
    @Volatile
    private var glideTuning = GlideBeam.Tuning.DEFAULT

    /**
     * [glideTuning] with the primary language's profile on top
     * ([GlideLanguageProfiles], issue #966): the weights no setting
     * reaches, set per language because a word list's frequencies mean
     * something different in each. What every glide decoder is built from.
     */
    @Volatile
    private var languageTuning = GlideLanguageProfiles.tune(glideTuning, primaryLanguageIdField)

    /**
     * The frequency weight the user's own swipes fitted (the glide check-up,
     * issue #966 §5.5), or null for the language's own. Layered over the
     * profile, under nothing: the one weight the check-up may move that no
     * setting row reaches.
     */
    @Volatile
    var glideFreqWeightOverride: Double? = null
        set(value) {
            if (value == field) return
            field = value
            retuneGlide()
        }

    /**
     * The radii each language decodes with in place of the global ones, keyed
     * by language id (issue #1136). [retuneGlide] lays the primary language's
     * entry over [glideTuning] before its profile, so a language switch picks
     * them up the same way it picks up the profile.
     */
    @Volatile
    var glideTolerancesByLanguage: Map<String, GlideTolerances> = emptyMap()
        set(value) {
            if (value == field) return
            field = value
            retuneGlide()
        }

    /**
     * The weights every glide decoder runs with right now: the user's
     * tuning with the language's own radii, its profile and the check-up's
     * override on it.
     * What a replay ([glide] with a `tuning`) should start from.
     */
    val glideTuningInForce: GlideBeam.Tuning get() = languageTuning

    /**
     * Words in the largest list a swipe decodes against, or 0 when none
     * carries a count — what decides whether a vocabulary cap cuts anything
     * (the check-up skips a cap that would not).
     */
    fun glideVocabularySize(): Int =
        walkSources().maxOfOrNull { it.walker.vocabularySize() } ?: 0

    @Volatile
    private var glideBeam = GlideBeam(languageTuning)
    private val glideWorkspace = ThreadLocal.withInitial { GlideWorkspace() }

    /**
     * The decoder a deep search runs on: the same weights with the vocabulary
     * cap off, so a stroke the capped decode read wrongly gets a second look
     * at every word the dictionary holds (issue #52). Never the default: the
     * cap exists because the tail costs common words their accuracy, and a
     * deep search is the one moment the user has said the common word was
     * not what they meant.
     */
    @Volatile
    private var deepGlideBeam = GlideBeam(languageTuning.copy(vocabularyRank = 0))

    /**
     * The same weights with a smaller per-decode budget, for a stroke still
     * being drawn: a preview frame is redrawn every few frames, so it may stop
     * its walk earlier than the lift. Only [glide]'s `preview` path uses it.
     */
    @Volatile
    private var previewGlideBeam = GlideBeam(
        languageTuning.copy(maxPops = GLIDE_PREVIEW_POPS, maxStates = GLIDE_PREVIEW_STATES),
    )

    /**
     * The glide engine the user picked in place of [glideBeam] (FUTO Swipe
     * for English on QWERTY, or Google's gesture library they imported), or
     * null for the built-in decoder. The keyboard service sets it before each
     * decode from the setting, the language and whether the engine's files
     * are here, so it is null whenever the engine does not apply; [glide]
     * still falls back to [glideBeam] for a stroke it cannot read (a layout
     * that is not QWERTY, a dictionary still being built, a model error).
     */
    @Volatile
    var externalGlide: GlideDecoder? = null

    /**
     * The two-thumb decoder (issue #638), on the same stroke weights as
     * [glideBeam] so a setting that moves a radius moves both.
     */
    @Volatile
    private var duetBeam = DuetBeam(languageTuning)
    /**
     * [duetBeam] with the preview budget, for the mid-swipe prefix path of
     * [glideTokens] (`partial`). The lift keeps the full [duetBeam].
     */
    @Volatile
    private var previewDuetBeam = DuetBeam(
        languageTuning.copy(maxPops = GLIDE_PREVIEW_POPS, maxStates = GLIDE_PREVIEW_STATES),
    )
    private val duetWorkspace = ThreadLocal.withInitial { DuetWorkspace() }

    /**
     * Point both decoders at [next], rebuilding them only when something
     * actually moved.
     *
     * The whole tuning at once, because the settings that reach here arrive
     * together: the caller reads one `GestureSettings` and turns it into one
     * set of weights (`GestureSettings.glideTuning()` in :core:settings). The
     * deep decoder takes the same weights with the vocabulary cap dropped,
     * which is the one thing it deliberately ignores.
     */
    fun tuneGlide(next: GlideBeam.Tuning) {
        if (next == glideTuning) return
        glideTuning = next
        retuneGlide()
    }

    /**
     * Rebuilds the decoders from [glideTuning] with [primaryLanguageId]'s
     * own radii (#1136) and profile on it (#966), when that changed anything: a switch between
     * two languages with the same weights costs nothing. [retuneGlideForContext]
     * reads whether a context model is open unless the caller says otherwise.
     */
    private fun retuneGlide() = retuneGlideForContext(contextModelField != null)

    internal fun retuneGlideForContext(hasContext: Boolean) {
        val mixed = secondaryDictionariesField.isNotEmpty() || englishAsSecondaryField
        val ownRadii = GlideTolerances.resolve(glideTuning, glideTolerancesByLanguage, primaryLanguageId)
        val forLanguage = GlideLanguageProfiles.tune(ownRadii, primaryLanguageId, mixed, hasContext)
        // Joining needs something to check the joined spelling against, so with
        // no lexicon it is off, and the decoder never offers one (#1014).
        val joins = forLanguage.joinCost.isFinite()
        compoundLexicon = if (joins) compoundLexiconFor(primaryLanguageId) else null
        val profiled = if (joins && compoundLexicon == null) {
            forLanguage.copy(joinCost = Double.POSITIVE_INFINITY)
        } else {
            forLanguage
        }
        val override = glideFreqWeightOverride
        val tuned = if (override == null || override == profiled.freqWeight) profiled else profiled.copy(freqWeight = override)
        if (tuned == languageTuning) return
        languageTuning = tuned
        glideBeam = GlideBeam(tuned)
        deepGlideBeam = GlideBeam(tuned.copy(vocabularyRank = 0))
        previewGlideBeam = GlideBeam(
            tuned.copy(maxPops = GLIDE_PREVIEW_POPS, maxStates = GLIDE_PREVIEW_STATES),
        )
        duetBeam = DuetBeam(tuned)
        previewDuetBeam = DuetBeam(
            tuned.copy(maxPops = GLIDE_PREVIEW_POPS, maxStates = GLIDE_PREVIEW_STATES),
        )
    }

    /**
     * The same, one weight at a time: every argument defaults to what the
     * engine is already using, so a caller that knows about one setting does
     * not have to know about the others. The three radii are the decoder's
     * tolerances, exposed as settings by #222; [vocabularyRank] is how much of
     * the dictionary a swipe may answer with.
     */
    fun tuneGlide(
        startRadius: Float = glideTuning.startRadius,
        endRadius: Float = glideTuning.endRadius,
        nearRadius: Float = glideTuning.nearRadius,
        vocabularyRank: Int = glideTuning.vocabularyRank,
    ) {
        tuneGlide(
            glideTuning.copy(
                startRadius = startRadius,
                endRadius = endRadius,
                nearRadius = nearRadius,
                vocabularyRank = vocabularyRank,
            ),
        )
    }

    /**
     * How many of a dictionary's commonest words a swipe may decode to, 0 for
     * all of them — [GlideBeam.Tuning.vocabularyRank]. A shorthand for
     * [tuneGlide], kept because it reads as a property at the call sites.
     */
    var glideVocabularyRank: Int
        get() = glideTuning.vocabularyRank
        set(value) {
            tuneGlide(vocabularyRank = value)
        }

    /**
     * The romanization a glide is decoded through, when the layout's keys and
     * its output are different alphabets — Avro, where the grid is QWERTY and
     * the text is Bengali. [RomanizedIndex.EMPTY] everywhere else, which is the
     * ordinary case of decoding the language's own word lists directly.
     */
    @Volatile
    var glideRomanization: RomanizedIndex = RomanizedIndex.EMPTY

    /** The curated Bengali spelling map this engine was built with, so the IME
     * can rebuild the romanization without reloading the assets behind it. */
    val spellingMap: SpellingMap get() = spellings

    /**
     * Whether the language being typed has a word list at all — bundled or
     * downloaded and imported — as opposed to enough of one for a layout. A
     * language without one cannot glide whatever the grid, and the keyboard
     * says so rather than staying silent (#219). Secondary languages and the
     * personal lexicon do not count: a French keyboard with no French list is
     * the case being asked about, however many English words are loaded.
     */
    fun hasLanguageWords(): Boolean =
        (activeDictionary.walkers() + customDictionary.walkers()).any { it.maxSubtree(it.root) > 0 }

    /**
     * Whether [alphabet] can spell enough of the language now being typed for a
     * glide to mean anything. Only the dictionary tier is asked: the personal
     * lexicon is small and can hold words from whatever the user typed last, so
     * letting it vote would have a handful of leftover English words decide
     * whether Bengali is glidable.
     *
     * And only the language's own lists, not its secondaries' (#272). Each
     * source is sampled at its own top, so a secondary language used to vote
     * with as many words as the primary: Polish riding on English put 1,500
     * words full of ł, ą and ż in front of a grid with no keys for them, the
     * share fell under the threshold, and a swipe on a layout that spells
     * English perfectly came out as a tap. A secondary's words the grid cannot
     * draw are simply not decoded, which is all it costs. The secondaries are
     * asked only when the language has no list of its own, where readiness
     * earned on their words is what lets the missing-list chip say so (#219).
     *
     * Nor the lists the user imported, while the language has a bundled or
     * downloaded list to answer for it (#288). An import voted the same way a
     * secondary did, with 1,500 words of its own: a compiled dictionary an
     * older version had copied in unread, or an English list kept under
     * Arabic, put that many words no Arabic grid can draw beside a list the
     * grid spells 99.7 % of, and glide went off with nothing on screen to say
     * why. It cuts both ways on purpose: a handful of imported Latin words
     * does not switch glide on for a grid that cannot spell the language
     * either. With no list of its own, or set to its imported lists alone
     * (#28), the imports are all that is known of the language and they
     * answer, as before. See [GlideCoverage] for the rule in one place.
     */
    fun glideCoverage(alphabet: Set<Int>): Float {
        val romanization = glideRomanization
        // Through the romanization when there is one: on Avro the question is
        // whether the Latin grid spells the *romanized* vocabulary, and asking
        // it of the Bengali word list would answer zero and switch off a layout
        // that decodes perfectly well.
        if (!romanization.isEmpty) {
            return GlideCoverage.measure(romanization.walkSources().map { it.walker }, alphabet)
        }
        val own = (activeDictionary.ownWalkers() + customDictionary.ownWalkers())
            .filter { it.maxSubtree(it.root) > 0 }
        val voters = when {
            own.isNotEmpty() -> own
            hasLanguageWords() -> dictionarySources(primaryLanguageId).map { it.walker }
            else -> dictionarySources(null).map { it.walker }
        }
        // The keyboard asks again whenever its settings pass runs, and that
        // runs on every field it opens on: 1,500 words a list read
        // and sorted for the same answer, a quarter of the background work of
        // opening the keyboard on a G99. Kept only over lists that cannot
        // change under the same object; a personal list walks through a new
        // walker every time it is asked, so it is always measured afresh.
        coverageMemo?.let { memo ->
            if (memo.alphabet == alphabet && memo.voters.size == voters.size &&
                memo.voters.indices.all { memo.voters[it] === voters[it] }
            ) {
                return memo.coverage
            }
        }
        val coverage = GlideCoverage.measure(voters, alphabet)
        if (voters.all { it is PackedTrie || it is MappedTrie }) {
            coverageMemo = CoverageMemo(voters, alphabet, coverage)
        }
        return coverage
    }

    /** The last [glideCoverage] answer over immutable lists, and what it was asked of. */
    private class CoverageMemo(val voters: List<TrieWalker>, val alphabet: Set<Int>, val coverage: Float)

    @Volatile
    private var coverageMemo: CoverageMemo? = null

    /**
     * Decodes a glide stroke against exactly the word sources typing already
     * uses — bundled, imported, secondaries and the personal lexicon, at the
     * same weights.
     *
     * Glide used to run off its own flat English word list, which is why a
     * learned word reached the strip immediately but the swipe decoder only
     * after a cache rebuild, and why nothing but English could be glided at all.
     * Sharing [walkSources] retires both problems: whatever the user can type,
     * they can now swipe, in whatever language and script the sources hold.
     *
     * The result then goes through the same [reranker] the strip uses, so a
     * swipe gets the full context model — trigrams, the downloaded corpus pack,
     * seed pairs and recency — where it previously had only the user lexicon's
     * follower counts for the immediately preceding word.
     *
     * [deep] is the second look a user asks for by undoing the word the first
     * decode gave them: the vocabulary cap comes off and the search keeps
     * [GLIDE_DEEP_POOL] words instead of [GLIDE_RERANK_POOL], so the walk runs
     * further down the lattice before its floor closes. Slower and noisier
     * than the ordinary decode, which is why it waits to be asked.
     *
     * [tiers] narrows which word sources answer at all, for the sandbox
     * policies (see `GlideSandboxPolicy`): null is every source, the ordinary
     * decode. A stroke decoded against
     * [FuzzyBeamSearch.Tier.USER] alone is answering out of the words this
     * user has actually written, which is the whole point — a dictionary that
     * is not in the search cannot out-fit the word that was meant. Ignored on
     * a romanized layout, where the sources are the romanization's own and the
     * tiers of the word lists behind it are not a distinction the index keeps.
     */
    @Suppress("LongParameterList")
    fun glide(
        path: List<GesturePoint>,
        keys: GlideKeyMap,
        keyWidth: Float,
        limit: Int = 4,
        previousWord: String? = null,
        previousWord2: String? = null,
        recentWords: List<String> = emptyList(),
        deep: Boolean = false,
        /**
         * The stroke is still being drawn, so this decode may stop at the
         * preview budget ([GLIDE_PREVIEW_POPS] / [GLIDE_PREVIEW_STATES])
         * instead of the lift's [GlideBeam.MAX_POPS] /
         * [GlideWorkspace.MAX_STATES]. Ignored by a [tuning] replay and by the
         * external engine, which have no preview budget.
         */
        preview: Boolean = false,
        /**
         * With [preview]: the finger is up and the word read here can be typed
         * as it stands (a two-thumb word between its gestures), so it is read
         * exactly as a lift would be, only on the smaller budget.
         */
        mayType: Boolean = false,
        previousWord3: String? = null,
        shapes: GlideShapeSource? = null,
        tiers: Set<FuzzyBeamSearch.Tier>? = null,
        lookAhead: Int = 0,
        /** Leading and trailing samples that are a walk from or to the spacebar (#968); see [GlideBeam.decode]. */
        openHead: Int = 0,
        openTail: Int = 0,
        /**
         * A segment of a stroke that crossed the spacebar, whose context is
         * read over the whole phrase by [readGlidePhrase]: scores stay the
         * decoder's own, with no context blended in and no rerank.
         */
        phrase: Boolean = false,
        /**
         * Weights to replay the stroke under instead of the ones in force
         * (the glide check-up, #966 §5.5): the built-in decoder only, since
         * the weights are its, through the same sources, blacklist and
         * rerank as the decode that typed the word. Null for an ordinary
         * decode.
         */
        tuning: GlideBeam.Tuning? = null,
    ): List<GlideBeam.Candidate> {
        // A stroke that overshot into the number row reads as the top row it
        // was reaching for (#970), whichever engine decodes it. And one that
        // ends on a circle the lift cut short reads as a circle on its last
        // letter (#1727); not one that ends in a walk to the spacebar.
        val folded = GlideOverhang.fold(path, keys, keyWidth)
        val loops = tuning ?: languageTuning
        val stroke = if (openTail == 0) {
            GlideEndLoop.settle(folded, keyWidth, loops.loopExtent, loops.loopMinArc)
        } else {
            folded
        }
        val romanization = glideRomanization
        val sources = if (romanization.isEmpty) {
            (walkSources() + glideTriggerSources() + glideContractionSources() + glideApostropheSources())
                .let { all -> if (tiers == null) all else all.filter { it.tier in tiers } }
        } else {
            romanization.walkSources()
        }
        if (sources.isEmpty()) return emptyList()
        // The leader's slips (#979) are for the strip after an ordinary
        // decode. A deep search is the stroke's own longer list, a sandboxed
        // one must not reach past the user's words, and a check-up replay
        // compares readings, not strips.
        val slips = !deep && tiers == null && tuning == null
        // The other engines read the layout's own spellings only, so never
        // on a phonetic layout, where the answer is the romanization's own.
        // These engines have no open ends: a walk from or to the spacebar is
        // cut off for them, or they would read it as letters (#968).
        val walkless = if (openHead + openTail in 1 until stroke.size) {
            stroke.subList(openHead, stroke.size - openTail)
        } else {
            stroke
        }
        val neural = externalGlide?.takeIf { romanization.isEmpty && tuning == null }?.decode(
            path = walkless,
            keys = keys,
            keyWidth = keyWidth,
            sources = sources,
            limit = maxOf(limit, if (deep) GLIDE_DEEP_POOL else GLIDE_RERANK_POOL),
            deep = deep,
            vocabularyRank = languageTuning.vocabularyRank,
            lookAhead = lookAhead,
            shapes = shapes,
            tuning = languageTuning,
        )
        fun finish(readings: List<GlideBeam.Candidate>) = finishGlide(
            withApostrophes(readings, romanization), romanization, limit,
            previousWord, previousWord2, previousWord3, recentWords, slips, phrase,
        )
        if (neural != null) {
            val read = finish(neural)
            // Nothing left but hidden words: the built-in decoder reads the
            // stroke, and reads further down it.
            if (read.isNotEmpty() || !holdsHidden(neural, romanization)) return read
        }
        val beam = when {
            tuning != null -> GlideBeam(tuning)
            deep -> deepGlideBeam
            preview -> previewGlideBeam
            else -> glideBeam
        }
        fun decodeTo(pool: Int) = beam.decode(
            path = stroke,
            keys = keys,
            keyWidth = keyWidth,
            sources = sources,
            ws = glideWorkspace.get(),
            limit = maxOf(limit, pool),
            shapes = shapes,
            // Never on a phonetic layout. There the stroke spells a
            // romanization and the answer is Bengali, so a guess would be
            // counted in Latin characters the user never sees and applied to a
            // word whose length has nothing to do with them. Guessing ahead in
            // that pipeline needs its own design, not this one bolted on.
            lookAhead = if (romanization.isEmpty) lookAhead else 0,
            openHead = openHead,
            openTail = openTail,
        )
        val freqWeight = (tuning ?: languageTuning).freqWeight
        // Learned words held to a bounded lift over their listed frequency
        // whenever the lists compete at all (#1584); a sandboxed decode is
        // the user's words alone and has nothing to lift them over.
        fun capped(list: List<GlideBeam.Candidate>) =
            if (tiers == null && romanization.isEmpty) capLearnedLift(list, sources, freqWeight) else list
        // A close call is where the context model can still change the answer,
        // so only those pay for the wider pool (#1016). About half the
        // previews of an unfinished stroke are close, so a preview reads the
        // wide pool once and is cut back when the call is clear, in place of
        // two decodes. Not with guesses in the list, which a cut could drop,
        // and never for a read that is typed.
        val widens = !deep && contextModel != null
        val wideFirst = widens && preview && !mayType && tuning == null && lookAhead == 0
        val first = capped(decodeTo(if (deep || wideFirst) GLIDE_DEEP_POOL else GLIDE_RERANK_POOL))
        val decoded = when {
            !widens -> first
            glideIsClose(first) -> if (wideFirst) first else capped(decodeTo(GLIDE_DEEP_POOL))
            wideFirst -> first.take(maxOf(limit, GLIDE_RERANK_POOL))
            else -> first
        }
        val read = finish(decoded)
        if (read.isNotEmpty() || !holdsHidden(decoded, romanization)) return read
        return finish(capped(decodeTo(GLIDE_HIDDEN_POOL)))
    }

    /**
     * Whether [decoded] has a word the user has hidden among its readings: why
     * [finishGlide] can come back with nothing. A pool is a few words deep,
     * and one blocked pattern can match all of them, so the stroke typed
     * nothing at all where the next word down was a good one (#1669).
     */
    private fun holdsHidden(decoded: List<GlideBeam.Candidate>, romanization: RomanizedIndex): Boolean {
        val words = if (romanization.isEmpty) withApostrophes(decoded, romanization) else romanization.resolve(decoded)
        return words.any { hiddenFromGlide(it.word) }
    }

    /**
     * [suppressed], or a spelling that is only drawn for a contraction that
     * is ([standsForHidden]), or a learned word moved by hand to a language
     * not in use ([filedElsewhere]).
     */
    private fun hiddenFromGlide(word: String): Boolean =
        suppressed(word) || standsForHidden(word) || filedElsewhere(word)

    /**
     * Whether [word] is only read so that it can be written as a contraction
     * the user has hidden: `dont` ([glideContractionSources]) with *don't* on
     * Never suggest. With nothing to put the apostrophe back, the stroke would
     * type the bare spelling, a word the user never wrote. One that a list,
     * the user or a snippet holds is a word of its own, and stays.
     */
    private fun standsForHidden(word: String): Boolean {
        val lower = word.lowered()
        return hiddenContraction(lower) && !glideTriggers.contains(lower) && !isKnownWord(word)
    }

    /**
     * The words a stroke that crossed the spacebar spells, reading its
     * segments' [slots] as one phrase ([GlidePhraseLattice]) after the two
     * words before the stroke. For each slot, its word first and then its
     * other readings. The context model, when there is one, has its say on the
     * phrases close enough for it to change the answer, unless [useModel] says
     * not to: a preview runs this every few frames, and the model's forward
     * steps belong to the lift.
     */
    fun readGlidePhrase(
        slots: List<GlidePhraseLattice.Slot>,
        previousWord: String?,
        previousWord2: String?,
        useModel: Boolean = true,
    ): List<List<String>> = readGlidePhraseWithRunnerUp(slots, previousWord, previousWord2, useModel).first

    /**
     * [readGlidePhrase], and beside it the runner-up phrase to offer on the
     * strip ([GlidePhraseLattice.runnerUp]), one word per slot, or null when
     * no other reading of an earlier word came close.
     */
    fun readGlidePhraseWithRunnerUp(
        slots: List<GlidePhraseLattice.Slot>,
        previousWord: String?,
        previousWord2: String?,
        useModel: Boolean = true,
    ): Pair<List<List<String>>, List<String>?> {
        val lift = glideContextLift()
        val back1 = previousWord?.takeUnless(WordContext::isSentinel)
        val back2 = previousWord2?.takeUnless(WordContext::isSentinel).takeIf { back1 != null }
        val phrases = GlidePhraseLattice.read(slots, back2, back1, lift = lift).let {
            if (useModel) withPhraseModel(it) else it
        }
        val best = phrases.firstOrNull() ?: return slots.map { it.words } to null
        val runnerUp = GlidePhraseLattice.runnerUp(phrases)?.words?.takeIf { words -> words.all { it != null } }
        return GlidePhraseLattice.slotOrders(slots, best, back2, back1, lift) to runnerUp?.map { it.orEmpty() }
    }

    /**
     * What the n-grams say of a word after the two before it, in the
     * decoder's nats ([GlidePhraseLattice.lift]): the user's own trigrams and
     * pairs, the corpus pack's, and the bundled seed pairs. One reading of
     * the evidence for a stroke that crossed the spacebar ([readGlidePhrase])
     * and for a single one ([liftGlideByContext]). Holds its answers for the
     * call that asked for it.
     */
    private fun glideContextLift(): GlidePhraseLattice.Lift {
        val followers = HashMap<String, Boolean>()
        // The same three words come up on many paths, and each asks the stores
        // across the native boundary several times.
        val lifts = HashMap<Triple<String?, String?, String>, Double>()
        return GlidePhraseLattice.Lift { back2, back1, word ->
            if (back1 == null) return@Lift 0.0
            lifts[Triple(back2, back1, word)]?.let { return@Lift it }
            val w = word.lowercase()
            val w1 = back1.lowercase()
            val trigram = if (back2 == null) {
                0
            } else {
                val w2 = back2.lowercase()
                inEitherToneStyle(w1, w) { prev, next ->
                    maxOf(userLexicon.trigramCount(w2, prev, next) * PACK_COUNT_SCALE, ngramPack.trigramCount(w2, prev, next))
                }
            }
            // A personal pair counts as what it is worth in [contextCount]:
            // once typed, it outranks a population prior seen dozens of times.
            val bigram = if (trigram > 0) {
                0
            } else {
                inEitherToneStyle(w1, w) { prev, next ->
                    maxOf(
                        userLexicon.bigramCount(prev, next) * PACK_COUNT_SCALE,
                        ngramPack.bigramCount(prev, next),
                        seedBigrams.count(prev, next),
                    )
                }
            }
            val known = trigram == 0 && bigram == 0 && followers.getOrPut(w1) {
                ngramPack.nextWords(w1, 1).isNotEmpty() ||
                    toneTwin(w1)?.let { ngramPack.nextWords(it, 1).isNotEmpty() } == true
            }
            GlidePhraseLattice.lift(trigram, bigram, known).also { lifts[Triple(back2, back1, word)] = it }
        }
    }

    /**
     * The one-letter word a chained segment that only turned at [turn] stands
     * for, with its score on the decoder's scale (`ln(1 + frequency)`), less
     * [GLIDE_ONE_LETTER_COST] so a two-letter word that fits as well still
     * leads until the words around it say otherwise, and the squared distance
     * in key widths to the key. Null on a phonetic layout, whose answers are
     * not its letters, or with no such word within a key's width.
     */
    fun glideOneLetter(turn: GesturePoint, keys: List<KeyCenter>, keyWidth: Float): Pair<String, Double>? {
        if (!glideRomanization.isEmpty || keyWidth <= 0f) return null
        var best: Pair<String, Double>? = null
        for (key in keys) {
            val d = hypot(key.x - turn.x, key.y - turn.y) / keyWidth
            if (d > 1f) continue
            val word = String(Character.toChars(key.codePoint)).lowercase()
            val frequency = dictionaryFrequencyOf(word)
            if (frequency <= 0 || suppressed(word)) continue
            val score = ln1p(frequency.toDouble()) - GLIDE_ONE_LETTER_COST - d * d
            if (best == null || score > best.second) best = word to score
        }
        return best?.let { (word, score) -> displayForm(word) to score }
    }

    /** [GlidePhraseLattice.blendModel] over the phrases its cap could still bring level with the leader. */
    private fun withPhraseModel(phrases: List<GlidePhraseLattice.Phrase>): List<GlidePhraseLattice.Phrase> {
        val model = contextModel ?: return phrases
        val leader = phrases.firstOrNull() ?: return phrases
        val reach = 2 * GlidePhraseLattice.MODEL_CAP_PER_WORD * leader.words.count { it != null }
        val close = phrases.filter { leader.score - it.score <= reach }
        if (close.size < 2) return phrases
        val context = sentence
        val slot = contextSlot(model)
        val logProbs = close.map { phrase ->
            val words = phrase.words.filterNotNull().map { it.lowercase() }
            if (words.isEmpty()) return@map Float.NaN
            // One reading at a time and its score is wanted whatever it is, so nothing is cut short.
            model.revise(context, words.take(1), words.drop(1), Float.NEGATIVE_INFINITY, register, contextField, slot)
                .firstOrNull() ?: Float.NaN
        }
        return GlidePhraseLattice.blendModel(close, logProbs)
    }

    /**
     * Decodes a word built from several gestures — taps and swipes from both
     * thumbs, overlapping in time (issue #638), or typed letters a swipe
     * finished (#595) — against the same sources and through the same
     * blacklist, rank shifts, context rerank and casing as [glide].
     *
     * The caller routes: a lone swipe belongs to [glide], which reads its
     * pauses and loops too, and taps alone are typing. See
     * [DuetBeam.needsDuet].
     *
     * [partial] asks instead for the spellings the gestures *begin*, for a word
     * still being built that finishes no word yet (#640). Those are not words,
     * so they skip the rerank and the casing; best first. One that is a hidden
     * word from start to end is left out all the same: the field shows the
     * best of them, and a space types what it shows (#1669).
     *
     * [preview] marks a frame of a stroke still being drawn, which is not the
     * same as [partial]: a mid-swipe frame reads whole spellings too, but must
     * not spend the full duet budget. A settled read keeps [duetBeam].
     *
     * [typedHead] is what was typed before the swipe that finishes it (#595).
     * Those letters are on the screen already, pressed one at a time, so the
     * words that begin with them come first and the readings that change them
     * wait behind: `wor` and a swipe from l to d is *world*, not *could*. With
     * no such word in the pool the letters were mistyped, and the readings
     * stand as the decoder ranked them.
     */
    @Suppress("LongParameterList")
    fun glideTokens(
        tokens: List<GlideToken>,
        keys: GlideKeyMap,
        keyWidth: Float,
        limit: Int = 4,
        previousWord: String? = null,
        previousWord2: String? = null,
        previousWord3: String? = null,
        recentWords: List<String> = emptyList(),
        partial: Boolean = false,
        preview: Boolean = false,
        typedHead: String? = null,
    ): List<GlideBeam.Candidate> {
        val romanization = glideRomanization
        val sources = if (romanization.isEmpty) {
            walkSources() + glideTriggerSources() + glideContractionSources() + glideApostropheSources()
        } else {
            romanization.walkSources()
        }
        if (sources.isEmpty()) return emptyList()
        fun decodeTo(pool: Int) = (if (preview || partial) previewDuetBeam else duetBeam).decode(
            tokens = tokens,
            keys = keys,
            keyWidth = keyWidth,
            sources = sources,
            ws = duetWorkspace.get(),
            limit = maxOf(limit, pool),
            partial = partial,
        )
        val decoded = decodeTo(if (typedHead == null) GLIDE_RERANK_POOL else GLIDE_HEAD_POOL)
        if (partial) {
            // On a phonetic layout these are romanizations, which aren't what's hidden.
            return decoded.filterNot { unprovenJoin(it) || romanization.isEmpty && suppressed(it.word) }.take(limit)
        }
        fun finish(readings: List<GlideBeam.Candidate>): List<GlideBeam.Candidate> {
            val capped = if (romanization.isEmpty) capLearnedLift(readings, sources, languageTuning.freqWeight) else readings
            return finishGlide(
                withApostrophes(capped, romanization), romanization, limit,
                previousWord, previousWord2, previousWord3, recentWords, slips = true,
            )
        }
        if (typedHead != null && romanization.isEmpty) {
            // Only words the swipe itself could draw: a tapped "I" and a
            // swiped "play" are two words, and the caller only splits them when
            // the reading gives the "I" up (#1291).
            val fit = decoded.minOfOrNull { it.shapeCost } ?: 0.0
            val kept = finish(
                decoded.filter { it.shapeCost <= fit + GLIDE_HEAD_SLACK && keepsHead(it.word, typedHead) },
            )
            if (kept.isNotEmpty()) {
                // No score above the last word kept, so nothing that reads the
                // scores puts one of these back in front.
                val floor = kept.map { it.score }.filter { it.isFinite() }.minOrNull() ?: Double.NEGATIVE_INFINITY
                val rest = finish(decoded.take(GLIDE_RERANK_POOL)).filter { r -> kept.none { it.word == r.word } }
                    .map { GlideBeam.Candidate(it.word, minOf(it.score, floor), it.shapeCost, it.tier, it.ahead) }
                return (kept + rest).take(limit)
            }
        }
        val read = finish(decoded)
        if (read.isNotEmpty() || !holdsHidden(decoded, romanization)) return read
        return finish(decodeTo(GLIDE_HIDDEN_POOL))
    }

    /** Whether [word] begins with the letters of [head], accents and marks between letters aside. */
    private fun keepsHead(word: String, head: String): Boolean {
        val letters = word.lowered().filter { it.isLetter() }
        return letters.length > head.length &&
            head.indices.all { letters[it] == head[it] || Accents.isAccentOf(letters[it], head[it]) }
    }

    /**
     * Whether [candidate] can only have come from joining listed words, and its
     * whole spelling is nowhere to be found (#1014): `fragenroot` for `garagentor`.
     * The decoder does not say which readings it joined, and need not: a reading
     * every source but the lexicon has never heard of is one. A look-ahead guess
     * is a listed word that the stroke has not finished.
     */
    private fun unprovenJoin(candidate: GlideBeam.Candidate): Boolean {
        val lexicon = compoundLexicon ?: return false
        if (candidate.ahead > 0) return false
        val word = candidate.word
        if (word.length < MIN_JOINED_LENGTH || !word.all(Char::isLetter)) return false
        val lower = word.lowered()
        return !lexicon.contains(lower) && !glideTriggers.contains(lower) && !isKnownWord(word)
    }

    /**
     * [decoded] with each learned word held to [GLIDE_LEARNED_LIFT] nats over
     * the score the word lists give it (#1584).
     *
     * Glide shares [walkSources] with typing, and there the personal lexicon
     * rides at [USER_WORD_WEIGHT], ln 500 ≈ 6.2 nats over a list's own count,
     * so that a typed prefix completes to the user's word at once. A stroke
     * is far weaker evidence than a prefix, and on the decoder's scale (the
     * real-swipe fit put shape at 0.5 nats per unit) that lift outvoted a
     * clearly better fit: with "very" written often, a clean "cry" stroke
     * came back "very", and "resulted" came back as the learned "results".
     * Every word then read like Prefer my words, whose whole difference is
     * putting the user's words first. A word the lists also hold now keeps
     * its listed score plus a nudge that settles a near tie its way; a word
     * only the user has (a name, a snippet trigger) keeps its weight, or it
     * could not be glided at all. Look-ahead guesses are held the same way.
     *
     * The hold is never under what the user's own count earns
     * ([learnedGlideStanding]): a word a big list holds in its tail,
     * "lmao" 23 times in the 1.6M-word English list, read 0.02 nats there,
     * so 51 uses of it were held to about one nat against "lamp"'s 7.6
     * and the stroke could never type it (Telegram, 0.6.8). Written often
     * enough, a word now stands like one of the lists' common words.
     */
    private fun capLearnedLift(
        decoded: List<GlideBeam.Candidate>,
        sources: List<FuzzyBeamSearch.WalkSource>,
        freqWeight: Double,
    ): List<GlideBeam.Candidate> {
        if (decoded.none { it.tier == FuzzyBeamSearch.Tier.USER }) return decoded
        var moved = false
        val common by lazy(LazyThreadSafetyMode.NONE) { commonGlideTerm(sources, freqWeight) }
        val held = decoded.map { c ->
            if (c.tier != FuzzyBeamSearch.Tier.USER || c.score.isInfinite()) return@map c
            var learned = Double.NEGATIVE_INFINITY
            var listed = Double.NEGATIVE_INFINITY
            var uses = 0
            for (src in sources) {
                val frequency = wordFrequencyIn(src.walker, c.word)
                if (frequency <= 0) continue
                // The decoder's own frequency term for this source.
                val term = src.rankWeight + freqWeight * src.scale.ln1p(frequency)
                if (src.tier == FuzzyBeamSearch.Tier.USER) {
                    learned = maxOf(learned, term)
                    uses = maxOf(uses, frequency)
                } else {
                    listed = maxOf(listed, term)
                }
            }
            val ceiling = listed + GLIDE_LEARNED_LIFT
            val excess = if (learned > ceiling) learned - maxOf(ceiling, learnedGlideStanding(uses, common)) else 0.0
            if (listed.isInfinite() || learned.isInfinite() || excess <= 0.0) {
                c
            } else {
                moved = true
                GlideBeam.Candidate(c.word, c.score - excess, c.shapeCost, c.tier, c.ahead)
            }
        }
        return if (moved) held.sortedByDescending { it.score } else decoded
    }

    /**
     * The decoder's frequency term for a common word of the lists in
     * [sources]: the best of each ranked list's word at
     * [RankScale.ANCHOR_RANK], at the weight and scale the walk reads it.
     * Negative infinity when no list ranks that deep (a short or imported
     * list), and then a learned word is held as it always was.
     */
    private fun commonGlideTerm(sources: List<FuzzyBeamSearch.WalkSource>, freqWeight: Double): Double {
        var best = Double.NEGATIVE_INFINITY
        for (src in sources) {
            if (src.tier != FuzzyBeamSearch.Tier.DICTIONARY) continue
            val anchor = src.walker.countAtRank(RankScale.ANCHOR_RANK)
            if (anchor > 0) best = maxOf(best, src.rankWeight + freqWeight * src.scale.ln1p(anchor))
        }
        return best
    }

    /**
     * The least a learned word written [uses] times scores on a stroke
     * ([capLearnedLift]): a share of [common], the term for a common word of
     * the lists, that grows with the logarithm of the count and is whole at
     * [GLIDE_COMMON_USES]. Nothing for a word written once, which may be the
     * slip of a single stroke; each doubling after that moves the word the
     * same distance up. A word the lists already rank higher keeps its own
     * hold, so a common word written often gains nothing here (#1584).
     */
    private fun learnedGlideStanding(uses: Int, common: Double): Double {
        if (uses < 2 || common.isInfinite() || common <= 0.0) return Double.NEGATIVE_INFINITY
        val share = minOf(1.0, ln(uses.toDouble()) / ln(GLIDE_COMMON_USES.toDouble()))
        return common * share
    }

    /** [word]'s stored frequency in [walker], 0 when it is not a word there. */
    private fun wordFrequencyIn(walker: TrieWalker, word: String): Int {
        var node = walker.root
        for (ch in word) {
            node = walker.child(node, ch)
            if (node < 0) return 0
        }
        return if (walker.isWord(node)) walker.frequency(node) else 0
    }

    /** Whether the decoder's top two readings of a stroke sit within [GLIDE_CLOSE_GAP]. */
    private fun glideIsClose(decoded: List<GlideBeam.Candidate>): Boolean =
        decoded.size >= 2 && decoded[0].score - decoded[1].score < GLIDE_CLOSE_GAP

    /** What [glide] and [glideTokens] do with a decoder's raw readings. */
    @Suppress("LongParameterList")
    private fun finishGlide(
        decoded: List<GlideBeam.Candidate>,
        romanization: RomanizedIndex,
        limit: Int,
        previousWord: String?,
        previousWord2: String?,
        previousWord3: String?,
        recentWords: List<String>,
        /** Whether the leader's nearest slips join the strip ([withLeaderSlips]). */
        slips: Boolean,
        /** Whether [readGlidePhrase] will read the context instead; see [glide]. */
        phrase: Boolean = false,
    ): List<GlideBeam.Candidate> {
        // On a phonetic layout the stroke spelled a romanization; the words it
        // stands for are what the rest of this — the blacklist, the reranker,
        // the caller — should ever see.
        val words = if (romanization.isEmpty) gliddenInToneStyle(decoded) else romanization.resolve(decoded)
        val filtered = words.filterNot { hiddenFromGlide(it.word) || unprovenJoin(it) }
        if (filtered.isEmpty()) return filtered
        val reranked = if (phrase) {
            filtered
        } else {
            val blended = blendGlideContextModel(filtered)
            // The n-grams speak in the decoder's own nats (#1250). Any other
            // reranker, a measurement's oracle say, still reorders the list.
            if (reranker is NgramReranker) {
                liftGlideByContext(blended, previousWord, previousWord2)
            } else {
                rerankGlide(blended, previousWord, previousWord2, previousWord3, recentWords)
            }
        }
        val ranked = shiftGlideScores(reranked)
            // One word per spelling, whatever source it came from (#172). The
            // decoder keys its results on each trie's own spelling, and the
            // platform dictionary stores "boston" where a word list may store
            // "Boston"; both walk the same stroke, and `displayForm` below
            // would then put the platform capital back on the lower one — two
            // identical chips. Folded here, before the slice, so the strip is
            // not left a word short; first wins, which is the better score.
            .distinctBy { WordKey.of(it.word) }
        // Never on a phonetic layout, where the leader is a word in another
        // script and a slip of it is not a key the finger was near.
        val sliced = if (slips && romanization.isEmpty) withLeaderSlips(ranked, limit) else ranked.take(limit)
        return sliced
            // The whole complaint behind #44: a swipe knew the word but not
            // the capital, so every proper noun had to be re-picked off the
            // strip. Applied after the rerank, which — like the decoder and
            // the blacklist above it — matches on keys.
            .map { c ->
                val display = displayForm(c.word)
                if (display == c.word) {
                    c
                } else {
                    GlideBeam.Candidate(display, c.score, c.shapeCost, c.tier, c.ahead)
                }
            }
            // A phrase's words are not settled yet, so nor is what stands
            // before each: its reader asks [spellingAfter] once they are.
            .let { if (phrase) it else glidesInContext(it, previousWord, limit) }
    }

    /**
     * [decoded] with each Vietnamese word in the tone style in use. One stroke
     * draws both, so they come out side by side, and only the better is kept.
     */
    private fun gliddenInToneStyle(decoded: List<GlideBeam.Candidate>): List<GlideBeam.Candidate> {
        if (toneStyle() == null || decoded.none { VietnameseTones.other(it.word) != null }) return decoded
        return decoded.map { c ->
            val word = inToneStyle(c.word)
            if (word == c.word) c else GlideBeam.Candidate(word, c.score, c.shapeCost, c.tier, c.ahead)
        }.distinctBy { it.word }
    }

    /** Whether one stroke draws both [a] and [b]: two Vietnamese words that differ only in their marks. */
    private fun drawnAlike(a: String, b: String): Boolean =
        primaryLanguageId == VietnameseForms.LANGUAGE && VietnameseGlide.alike(a, b)

    /**
     * [ranked] cut to [limit], with the leader's nearest slips from
     * [GLIDE_SLIP_SLOT] on (#979): a gliding `is` also offers `us`.
     *
     * A confident stroke filled the strip with its own readings, and a word
     * one key off the leader never got a slot. The decoder anchors a word's
     * first and last letters to where the finger went down and lifted, so a
     * start or end one key over, the commonest miss on a short word, is what
     * it ranks lowest or cannot read at all. Typing has kept a known word's
     * nearest slips since [knownWordSlips]; this is the same walk on the
     * leader, kept to words of its own length, the ones a key off.
     *
     * The leader and the decoder's runner-up keep their places. A slip has no
     * decoder score: it carries negative infinity, so neither the lift nor
     * the preview's steadiness gate can ever type one, and the ambiguity
     * picker's gap is measured as before. Not after a guess the decoder made
     * ahead of the stroke, whose letters were never drawn, and not while
     * [limit] words hold another one the same stroke draws ([drawnAlike]).
     */
    private fun withLeaderSlips(ranked: List<GlideBeam.Candidate>, limit: Int): List<GlideBeam.Candidate> {
        val top = ranked.take(limit)
        val leader = top.firstOrNull() ?: return top
        val at = minOf(GLIDE_SLIP_SLOT, top.size)
        if (at >= limit || leader.ahead != 0) return top
        // The words the same stroke draws are likelier than a slip of one.
        if (top.any { drawnAlike(leader.word, it.word) }) return top
        val lower = leader.word.lowercase()
        val shown = top.mapTo(HashSet()) { WordKey.of(it.word) }
        val slips = slipsOf(lower, rankedFor(lower, limit, touch = null))
            .filter { it.word.length == leader.word.length && WordKey.of(it.word) !in shown }
            .take(KNOWN_WORD_SLIPS)
            .map { GlideBeam.Candidate(it.word, Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY, it.tier) }
            .toList()
        if (slips.isEmpty()) return top
        return (top.take(at) + slips + top.drop(at)).take(limit)
    }

    /**
     * Applies the user's rank adjustments ([rankOffsets]) — the same flat
     * shift [suggest] gives typed candidates — and what they did with earlier
     * readings of a stroke ([glideOutcomes]) to a stroke's candidates, and
     * puts them back in score order. Matches on keys, like the blacklist.
     *
     * In nats on the decoder's own scores rather than as a reorder after the
     * context rerank, so a preference the user has taught also widens the
     * gap the ambiguity picker measures: a stroke they have corrected three
     * times stops asking. Where the user put a word by hand always wins: a
     * word with a rank adjustment takes that and no outcome nudge, since a
     * taught pair lifts by [GlideOutcomes.MAX_TAUGHT_LIFT_NATS], more than a
     * couple of rank steps.
     */
    private fun shiftGlideScores(decoded: List<GlideBeam.Candidate>): List<GlideBeam.Candidate> {
        if (decoded.isEmpty()) return decoded
        val nudges = glideOutcomes.view().adjustments(decoded.map { it.word }, ::drawnAlike)
        if (rankOffsets.isEmpty() && nudges == null) return decoded
        var moved = false
        val shifted = decoded.mapIndexed { i, c ->
            val hand = rankOffset(c.word)
            val shift = if (hand != 0.0) hand else nudges?.get(i) ?: 0.0
            if (shift == 0.0) {
                c
            } else {
                moved = true
                GlideBeam.Candidate(c.word, c.score + shift, c.shapeCost, c.tier, c.ahead)
            }
        }
        return if (moved) shifted.sortedByDescending { it.score } else decoded
    }

    /**
     * The words that start with [drawn], nearest in spelling to [word] first —
     * what the strip offers beside a word a lift finished early (issue #168).
     *
     * A finger that lifts part way through a word, on the strength of a
     * guess, has done the same thing as a tap on a suggestion: it took the
     * word it was shown. The stroke's other readings are then no use to it —
     * they are words that end where the finger stopped, and the finger did
     * not stop at the end of anything — while what it may still want is a
     * neighbour of the word it took: the plural, the possessive, the verb
     * form, the word one letter shorter that the guess ran past. All of
     * those share the letters the stroke drew, and the longer the run of
     * letters they share with the word itself, the nearer they are to it, so
     * that is the order: shared prefix with [word] first, then the same
     * weight the decoder gives a word. [word] itself is left out.
     *
     * Empty on a phonetic layout, where a guess is never made.
     */
    fun glideKin(drawn: String, word: String, limit: Int): List<String> {
        if (drawn.isEmpty() || limit <= 0 || !glideRomanization.isEmpty) return emptyList()
        val self = WordKey.of(word)
        val best = HashMap<String, Double>()
        val spelling = HashMap<String, String>()
        for (src in walkSources()) {
            for (s in TrieCompleter.complete(src.walker, drawn, GLIDE_KIN_SCAN)) {
                val key = WordKey.of(s.word)
                if (key.isEmpty() || key == self || suppressed(s.word)) continue
                val score = src.rankScore(s.frequency) + rankOffset(s.word)
                val prior = best[key]
                if (prior == null || score > prior) {
                    best[key] = score
                    spelling[key] = s.word
                }
            }
        }
        val lower = word.lowered()
        return best.entries
            .sortedWith(
                compareByDescending<Map.Entry<String, Double>> {
                    spelling.getValue(it.key).lowercase().commonPrefixWith(lower).length
                }.thenByDescending { it.value }.thenBy { it.key }
            )
            .take(limit)
            .map { displayForm(spelling.getValue(it.key)) }
    }

    /**
     * [word]'s plural, possessive and other close forms ([WordForms]), likeliest
     * first: what stays on the strip in front of the next words when a lift
     * finished [word] early (#1587). Narrower than [glideKin], whose shorter
     * and looser neighbours would take those words' places. Empty on a
     * phonetic layout, where a guess is never made.
     */
    fun glideForms(word: String, limit: Int): List<String> {
        if (word.isEmpty() || limit <= 0 || !glideRomanization.isEmpty) return emptyList()
        val lower = word.lowered()
        val english = englishSources
        val best = HashMap<String, Double>()
        val stem = WordForms.stem(lower)
        for (src in walkSources()) {
            for (s in TrieCompleter.complete(src.walker, stem, GLIDE_KIN_SCAN)) {
                val form = s.word.lowered()
                if (!WordForms.isFormOf(form, lower, english) || suppressed(s.word)) continue
                best.merge(s.word, src.rankScore(s.frequency) + rankOffset(s.word), ::maxOf)
            }
        }
        return best.entries
            .sortedWith(compareByDescending<Map.Entry<String, Double>> { it.value }.thenBy { it.key })
            .map { displayForm(it.key) }
            .distinct()
            .take(limit)
    }

    /**
     * Lays [word] over [path] the way the decoder would and says where along
     * the stroke each of its keys was visited — what the hand model learns
     * from (issue #52). Against [keys] as handed in, which the caller makes
     * the grid *as drawn* so a consistent miss reads as the same offset
     * whatever the decode was already correcting for. Null when the word
     * cannot be laid on that grid: a romanized stroke's Bengali answer, a
     * restored apostrophe the grid has no key for.
     */
    fun alignGlide(
        word: String,
        path: List<GesturePoint>,
        keys: GlideKeyMap,
        keyWidth: Float,
    ): GlideBeam.Alignment? = glideBeam.align(word, path, keys, keyWidth, glideWorkspace.get())

    /**
     * How well [word] alone explains [path]: the built-in decoder's alignment
     * cost for it ([GlideBeam.Candidate.shapeCost]), read through a list
     * holding nothing else, or null when the stroke cannot be read as it at
     * all. Comparable with the costs of the readings [glide] returns from the
     * built-in decoder, which is what a glide's literal reading is weighed
     * against (`GlideLiteral.offerBeside`, #1291).
     */
    fun glideFitOf(
        word: String,
        path: List<GesturePoint>,
        keys: GlideKeyMap,
        keyWidth: Float,
    ): Double? {
        if (word.length < 2) return null
        val only = PackedTrie.of(listOf(word.lowercase() to 1))
        val sources = only.walkers().map { FuzzyBeamSearch.WalkSource(it, 0.0, FuzzyBeamSearch.Tier.USER) }
        // Folded the way [glide] folds it, so both costs are of one stroke.
        val stroke = GlideOverhang.fold(path, keys, keyWidth)
        return glideBeam.decode(stroke, keys, keyWidth, sources, glideWorkspace.get(), limit = 1)
            .firstOrNull { it.ahead == 0 && it.word.equals(word, ignoreCase = true) }
            ?.shapeCost
    }

    /**
     * [path] as the shape store keeps a stroke, for the learning buffer to
     * carry until its word settles (issue #52). Null for a stroke too short
     * to be a glide.
     */
    fun glideShapeOf(path: List<GesturePoint>, keyWidth: Float): ByteArray? =
        glideBeam.sampleShape(path, keyWidth, glideWorkspace.get())

    /**
     * The context model's say on a stroke's candidates, in the decoder's
     * own nats (#966): each moves by the language's
     * [GlideLanguageProfiles.Profile.glideLmBlend] per nat the model prefers it
     * over the reference, at most
     * [GlideLanguageProfiles.Profile.glideLmBlendCap] either way. The blend is
     * opt-in per measured language and list size: English reads +4.9 top-1 on
     * the 17k bundled list at 0.7/3.0; on the 160k AOSP list over 26,523 public
     * strokes, spelling unlisted candidates reads 79.57 % against 80.55 %
     * without the blend, but scoring listed candidates only reads 80.74 % with
     * top-4 unchanged at 88.50 %, at no piece pass. German's compounds keep
     * the spelling. The reference is the first candidate the model can read,
     * and never moves; a word it cannot read keeps its decoder score. Before
     * [liftGlideByContext], which adds the n-grams' say on top.
     *
     * Pieces cost a forward step each, so only the pool the strip can show is
     * spelled (8 ordinarily, 16 after a deep search), never the whole walk.
     * Within that pool, an unlisted candidate further than the blend cap
     * behind the leader is not spelled at all: even a full cap cannot lift it
     * over the leader. On 2,588 German swipes over the shipped AOSP list, with
     * the German profile and the downloaded context model, that cut the
     * spelled candidates from 10,260 to 2,571 (75 %) with top-1 unchanged at
     * 81.68 % and top-4 87.64 % to 87.56 %. Heavier than typing's because a
     * stroke says less than taps do.
     */
    private fun blendGlideContextModel(decoded: List<GlideBeam.Candidate>): List<GlideBeam.Candidate> {
        val model = contextModel ?: return decoded
        if (decoded.size < 2) return decoded
        // A mixed field judged the decoder with the default weights, so the
        // blend must use the same profile: the primary language's blend was
        // fitted on one language's candidates, not on a mixed sentence.
        val mixed = secondaryDictionariesField.isNotEmpty() || englishAsSecondaryField
        val profile = if (mixed) GlideLanguageProfiles.DEFAULT else GlideLanguageProfiles.forLanguage(primaryLanguageId)
        val large = activeDictionary.wordCount > GlideLanguageProfiles.GLIDE_LM_BLEND_LIST_LIMIT
        val blend = if (large) profile.glideLmBlendLargeList else profile.glideLmBlend
        val cap = if (large) profile.glideLmBlendCapLargeList else profile.glideLmBlendCap
        if (blend == 0.0 || cap <= 0.0) return decoded
        val spellOov = if (large) profile.glideLmSpellOovLargeList else profile.glideLmSpellOov
        val scored = decoded.take(GLIDE_LM_SPELLED)
        val words = scored.map { it.word.lowercase() }
        // A listed word is a lookup; only an unlisted one costs a piece pass.
        val listed = model.scores(words)
        val scores = FloatArray(words.size) { Float.NaN }
        for (i in words.indices) {
            val lp = listed[i]
            if (lp.isFinite()) scores[i] = lp
        }
        if (spellOov && !listed[0].isFinite()) {
            // The leader is unlisted. Spelling it sets the reference when it
            // can be read; if it cannot, the first finite listed candidate is
            // the reference and the leader keeps its decoder score.
            val leaderScore = model.scoresSpelled(listOf(words[0]))[0]
            if (leaderScore.isFinite()) {
                scores[0] = leaderScore
            } else if (scores.none { it.isFinite() }) {
                val all = model.scoresSpelled(words)
                val fallback = all.firstOrNull { it.isFinite() } ?: return decoded
                return shiftGlideContextScores(decoded, all, fallback, blend, cap)
            }
        }
        val reference = scores.firstOrNull { it.isFinite() } ?: return decoded
        if (spellOov) {
            val leader = scored[0].score
            val spell = ArrayList<Int>(words.size)
            for (i in 1 until words.size) {
                if (scores[i].isFinite()) continue
                if (leader - scored[i].score <= cap) spell.add(i)
            }
            if (spell.isNotEmpty()) {
                val spelled = model.scoresSpelled(spell.map { words[it] })
                spell.forEachIndexed { k, i -> scores[i] = spelled[k] }
            }
        }
        return shiftGlideContextScores(decoded, scores, reference, blend, cap)
    }

    /** [blendGlideContextModel]'s score shift and stable sort, over [scores]. */
    private fun shiftGlideContextScores(
        decoded: List<GlideBeam.Candidate>,
        scores: FloatArray,
        reference: Float,
        blend: Double,
        cap: Double,
    ): List<GlideBeam.Candidate> {
        var moved = false
        val shifted = decoded.mapIndexed { i, c ->
            val lp = scores.getOrNull(i)
            if (lp == null || !lp.isFinite()) return@mapIndexed c
            val shift = (blend * (lp - reference)).coerceIn(-cap, cap)
            if (shift == 0.0) {
                c
            } else {
                moved = true
                GlideBeam.Candidate(c.word, c.score + shift, c.shapeCost, c.tier, c.ahead)
            }
        }
        if (!moved) return decoded
        // Stable, so ties keep the decoder's order.
        return shifted.sortedByDescending { it.score }
    }

    /**
     * The n-grams' say on a single stroke's candidates, added to the decoder's
     * scores: [glideContextLift], the same evidence at the same weights a
     * stroke across the spacebar is read with.
     *
     * Until #1250 this was [rerankGlide] through the strip's [NgramReranker],
     * which works in ranks: a candidate's place in the list plus its
     * evidence, and never how far apart the decoder scored two of them. That
     * suits typed candidates, whose scores it was built on. On a stroke it
     * let a word four nats and more behind take the lead for being a common follower,
     * which is how a carefully drawn word lost to a commoner one that fit the
     * sentence. On 34,007 real swipes with a word before them
     * (swipe.futo.org's test split, the bundled list, the English pack;
     * `glide_context_eval` in `native/wm-engine`), top-1 and the right
     * readings the step took away, by how far the right word had led:
     *
     *                                     no model            with the context model
     *     no n-gram step                  .8650               .9095
     *     in ranks (until now)            .8797  139 (49)     .9017  380 (245)
     *     in nats                         .8940  141 (0)      .9103  216 (19)
     *
     * (in brackets, those where the right word led by four nats or more).
     * With the model the ranked step was worse than no step at all. With only
     * the bundled seed pairs the two read alike, .8681 and .8676.
     *
     * Only readings are moved. A guess at a word the stroke has not finished
     * ([GlideBeam.Candidate.ahead]) keeps its score, so the tier it has to
     * clear is the one `glide_ahead_eval` measured. Nothing moves with
     * **Context-aware suggestions** off, when [reranker] is not the n-gram
     * one, or at the start of a sentence.
     */
    private fun liftGlideByContext(
        decoded: List<GlideBeam.Candidate>,
        previousWord: String?,
        previousWord2: String?,
    ): List<GlideBeam.Candidate> {
        if (decoded.size < 2) return decoded
        // Sentence weight (#1250): 0 leaves the stroke's own order.
        val weight = glideTuning.contextWeight.toDouble()
        if (weight <= 0.0) return decoded
        val back1 = previousWord?.takeUnless(WordContext::isSentinel) ?: return decoded
        val back2 = previousWord2?.takeUnless(WordContext::isSentinel)
        val lift = glideContextLift()
        var moved = false
        val lifted = decoded.map { c ->
            val by = if (c.ahead == 0 && c.score.isFinite()) lift.of(back2, back1, c.word) * weight else 0.0
            if (by == 0.0) {
                c
            } else {
                moved = true
                GlideBeam.Candidate(c.word, c.score + by, c.shapeCost, c.tier, c.ahead)
            }
        }
        // Stable, so ties keep the order the blend left.
        return if (moved) lifted.sortedByDescending { it.score } else decoded
    }

    /**
     * Reorders a decoded stroke's candidates by context, defended the way
     * [suggest] defends its own rerank: only words the decoder actually
     * produced may appear, and anything the model does not mention keeps its
     * decoded order behind those it does. For a [reranker] that is not the
     * n-gram one, whose evidence [liftGlideByContext] reads instead.
     *
     * Autocorrect-style caution does not apply here — a glide has no "what the
     * user literally typed" to preserve. Every candidate is already the
     * decoder's guess, so reordering guesses costs nothing that was ever
     * certain.
     */
    private fun rerankGlide(
        decoded: List<GlideBeam.Candidate>,
        previousWord: String?,
        previousWord2: String?,
        previousWord3: String?,
        recentWords: List<String>,
    ): List<GlideBeam.Candidate> {
        if (reranker === CandidateReranker.NONE || decoded.size < 2) return decoded
        val pool = decoded.map { it.word }
        val reordered = reranker.rerank(
            RerankContext(composing = "", previousWord, recentWords, previousWord2, previousWord3), pool,
        ) ?: return decoded
        val byWord = decoded.associateBy { it.word }
        val moved = reordered.mapNotNull(byWord::get)
        return moved + decoded.filterNot { it.word in reordered }
    }

    /**
     * The last walk's ranked result and everything it depended on. One
     * keystroke asks the same question twice — [suggest] builds the strip,
     * then [shouldAutocorrect] (precomputing what a space would commit) asks
     * for the same word moments later — so answering the second ask from the
     * first halves the per-keystroke walk cost. Single @Volatile slot: racing
     * threads at worst both recompute the same immutable value.
     */
    private class RankedWalk(
        val word: String,
        val generation: Long,
        val lexMutations: Long,
        val k: Int,
        /** Defensive copy of the tap list; compared structurally (element
         * identity) so in-place mutation of the caller's buffer misses. */
        val touch: List<TouchPoint?>?,
        /** The key sets the walk read, compared by value for the same reason. */
        val keys: KeySets?,
        val ranked: List<FuzzyBeamSearch.ScoredCandidate>,
    )

    @Volatile
    private var rankedWalk: RankedWalk? = null

    private fun rankedFor(
        lower: String,
        limit: Int,
        touch: List<TouchPoint?>?,
        keys: KeySets? = null,
    ): List<FuzzyBeamSearch.ScoredCandidate> {
        val k = maxOf(limit * 2, WALK_K)
        val gen = generation.get()
        val lexGen = userLexicon.mutationCount()
        rankedWalk?.let { cached ->
            if (cached.word == lower && cached.generation == gen &&
                cached.lexMutations == lexGen && cached.k >= k && cached.touch == touch &&
                cached.keys == keys
            ) {
                return cached.ranked
            }
        }
        val model = touchModelField
        val scoring = if (model != null && touch != null && touch.any { it != null }) {
            FuzzyBeamSearch.TouchScoring(model, touch)
        } else {
            null
        }
        // search() sizes its own result list as max(limit * 2, AUTOCORRECT_K);
        // k / 2 makes that exactly k.
        val walked = beam.search(
            walkSources(), lower, proximity, k / 2, beamWorkspace.get(),
            maxEdits = maxOf(FuzzyBeamSearch.defaultMaxEdits(lower.length), typoAllowance(lower.length)),
            touch = scoring, habits = editHabitsField, keys = keys,
        )
        val ranked = mergeToneStyles(lower, dampMismatchedLanguages(walked))
        rankedWalk = RankedWalk(lower, gen, lexGen, k, touch?.let(::ArrayList), keys, ranked)
        return ranked
    }

    /**
     * Damp learned-only words tagged with a language other than the active
     * one, so Bengali-romanized habits learned under bn_rom stop crowding the
     * English strip (and vice versa). Applies only to pure-user candidates —
     * anything a dictionary also knows is a real word of the active language
     * — and only to tagged words: untagged (legacy, settings-app) words
     * belong to every language. The damp is a ranking handicap, not a ban;
     * a strong habit still surfaces when nothing else fits.
     *
     * A learned word the user filed under its language by hand is left out
     * instead ([filedElsewhere]): moving "richtig" to German in the personal
     * dictionary says it is not an English word, so the English strip stops
     * offering it, not just offers it less.
     */
    private fun dampMismatchedLanguages(
        ranked: List<FuzzyBeamSearch.ScoredCandidate>,
    ): List<FuzzyBeamSearch.ScoredCandidate> {
        // Relative to the *detected* language, not the on-screen one: in a
        // field the mix says is Banglish, it is the English-tagged habits
        // that crowd, and the Banglish ones that belong.
        val active = detectedLanguageId()
        if (active.isEmpty() || ranked.isEmpty()) return ranked
        val anyNeedDamp = ranked.any { c ->
            c.dictScore == Double.NEGATIVE_INFINITY &&
                c.userScore != Double.NEGATIVE_INFINITY &&
                userLexicon.languageOf(c.word).let { it != null && it != active }
        }
        if (!anyNeedDamp) return ranked
        var changed = false
        val damped = ranked.mapNotNull { c ->
            val pureUser = c.dictScore == Double.NEGATIVE_INFINITY &&
                c.userScore != Double.NEGATIVE_INFINITY
            if (!pureUser) return@mapNotNull c
            val tag = userLexicon.languageOf(c.word) ?: return@mapNotNull c
            if (tag == active) return@mapNotNull c
            changed = true
            if (filedElsewhere(c.word)) return@mapNotNull null
            FuzzyBeamSearch.ScoredCandidate(
                c.word, c.score - LANG_MISMATCH_DAMP, c.editCost, c.edits,
                c.completedChars, c.tier, c.dictScore, c.userScore - LANG_MISMATCH_DAMP,
                c.accents, c.slips,
            )
        }
        if (!changed) return ranked
        return damped.sortedWith(
            compareByDescending<FuzzyBeamSearch.ScoredCandidate> { it.score }.thenBy { it.word }
        )
    }

    /**
     * The weighted trie sources one fuzzy walk covers. Rebuilt on
     * invalidation, not every call: keyed on [generation] and the user
     * lexicon's mutation count, the same keys [glideContractionSources] and
     * [glideApostropheSources] use. Each language's mix confidence is read
     * once per build, not once per candidate (LanguageMixConfidence is
     * synchronized; per-candidate reads were the one real lock-contention
     * point on the hot path).
     */
    private fun walkSources(): List<FuzzyBeamSearch.WalkSource> {
        val stamp = generation.get() to userLexicon.mutationCount()
        walkSourcesCache?.takeIf { it.stamp == stamp }?.let { return it.sources }
        val sources = ArrayList<FuzzyBeamSearch.WalkSource>()
        fun add(wordSource: WordSource, logWeight: Double, tier: FuzzyBeamSearch.Tier) {
            for (walker in wordSource.walkers()) {
                sources.add(FuzzyBeamSearch.WalkSource(walker, logWeight, tier))
            }
        }
        sources.addAll(dictionarySources(null))
        for (walker in userLexicon.walkers()) {
            sources.add(
                FuzzyBeamSearch.WalkSource(walker, LOG_USER_WORD_WEIGHT, FuzzyBeamSearch.Tier.USER)
            )
        }
        // The platform's personal dictionary rides the user tier at the
        // lexicon's weight: every entry is frequency 1, i.e. a word the user
        // typed once.
        for (walker in systemDictionary.walkers()) {
            sources.add(
                FuzzyBeamSearch.WalkSource(walker, LOG_USER_WORD_WEIGHT, FuzzyBeamSearch.Tier.USER)
            )
        }
        // The user's words in the other Vietnamese tone style, so a name kept
        // as Thuý is found under thúy too.
        if (toneStyle() != null) {
            val own = sources.filter { it.tier == FuzzyBeamSearch.Tier.USER }.map { it.walker }
            VietnameseToneWords.twins { word -> own.maxOfOrNull { wordFrequencyIn(it, word) } ?: 0 }
                ?.walkers()
                ?.mapTo(sources) {
                    FuzzyBeamSearch.WalkSource(it, LOG_USER_WORD_WEIGHT, FuzzyBeamSearch.Tier.USER)
                }
        }
        // A read-only copy: the local ArrayList is never handed to callers,
        // so the cached list cannot be mutated behind the cache's back.
        return sources.toList().also { walkSourcesCache = CachedWalkSources(stamp, it) }
    }

    /** [walkSources]' list with the keys it was built from. */
    private class CachedWalkSources(
        val stamp: Pair<Long, Long>,
        val sources: List<FuzzyBeamSearch.WalkSource>,
    )

    @Volatile
    private var walkSourcesCache: CachedWalkSources? = null

    /**
     * For a keyboard off screen: the copy of the learned words the walks read
     * and the user's own phonetic words, each made again by the next pass.
     */
    fun releaseWalks() {
        walkSourcesCache = null
        ownPhoneticWords = null
        userLexicon.releaseWalk()
    }

    /**
     * The dictionary tier of [walkSources], at the weights the mix gives it,
     * narrowed to [onlyLang] when that is not null.
     *
     * One place owns those weights so a narrowed lookup and the full walk
     * cannot drift apart: an elision's ratio weighs the word after the prefix
     * against the fused spelling, and the two have to be measured on the same
     * scale or a secondary language's reading quietly outranks a primary's.
     */
    private fun dictionarySources(onlyLang: String?): List<FuzzyBeamSearch.WalkSource> {
        val sources = ArrayList<FuzzyBeamSearch.WalkSource>()
        fun add(wordSource: WordSource, logWeight: Double, rankWeight: Double, scale: RankScale) {
            for (walker in wordSource.walkers()) {
                sources.add(
                    FuzzyBeamSearch.WalkSource(walker, logWeight, FuzzyBeamSearch.Tier.DICTIONARY, rankWeight, scale),
                )
            }
        }
        // ln(1.0) = 0 while the field mix is neutral, keeping the primary's
        // weights bit-identical to the pre-detection engine.
        val primaryShift = ln(fieldFactorFor(primaryLanguageId))
        val scales = sourceScales()
        if (onlyLang == null || onlyLang == primaryLanguageId) {
            add(
                activeDictionary, ln(scales.active) + primaryShift, ln(scales.activeRank) + primaryShift,
                scales.activeScale,
            )
            add(
                customDictionary, ln(scales.custom) + primaryShift, ln(scales.customRank) + primaryShift,
                scales.customScale,
            )
        }
        if (englishAsSecondary && !englishSources && (onlyLang == null || onlyLang == EN)) {
            val factor = englishSecondaryFactor()
            if (factor > 0) add(dictionary, ln(factor), ln(englishSecondaryRankFactor()), scales.englishScale)
        }
        for (t in secondaryDictionaries) {
            if (onlyLang != null && t.langId != onlyLang) continue
            val weight = secondaryWeightOf(t.langId)
            if (weight > 0) {
                add(
                    t.source, ln(weight), ln(secondaryRankWeightOf(t.langId)),
                    scales.secondaryScale[t.langId] ?: RankScale.RAW,
                )
            }
        }
        return sources
    }

    /**
     * The contractions a stroke could not otherwise reach (#451).
     *
     * The glide grid has no apostrophe, so a contraction is drawn without one
     * and repaired afterwards, the way a typed one is: `dont` decodes and
     * becomes `don't`. That only ever worked for the spellings a word list
     * happens to hold. The shipped English list has `dont` and `didnt` and no
     * `doesnt`, `isnt` or `wasnt`, so those strokes found nothing at all.
     *
     * Here each such spelling stands in the walk at the count of the
     * contraction it is drawn for. Only the unambiguous table, so `its` and
     * `were` are still read as themselves, and only while the repair is on:
     * without it the stroke would commit `doesnt`.
     *
     * A bare spelling the list does hold stands here too when the
     * contraction outnumbers it (#784). `ill` is a word, but a rare one next
     * to *I'll*, and the stroke commits *I'll* either way; walked at `ill`'s
     * own count it lost to whatever commoner word the stroke also passed. The walk
     * keeps the better of the two counts for a spelling in both.
     */
    private fun glideContractionSources(): List<FuzzyBeamSearch.WalkSource> {
        if (!apostropheFixes || mixLanguageIds().none(Apostrophes::servesLanguage)) return emptyList()
        val stamp = generation.get()
        val cached = glideContractions?.takeIf { it.first == stamp }?.second ?: run {
            val repairs = mixLanguageIds().flatMap { Apostrophes.repairs(it).entries }
            val entries = repairs.mapNotNull { (bare, fixed) ->
                val count = dictionaryFrequencyOf(fixed.lowercase()).takeIf { it > 0 } ?: return@mapNotNull null
                if (inDictionaries(bare) && dictionaryFrequencyOf(bare) >= count) return@mapNotNull null
                bare to count
            }
            (if (entries.isEmpty()) PackedTrie.EMPTY else PackedTrie.of(entries))
                .also { glideContractions = stamp to it }
        }
        return cached.walkers().map {
            FuzzyBeamSearch.WalkSource(it, 0.0, FuzzyBeamSearch.Tier.DICTIONARY)
        }
    }

    /** [glideContractionSources]' trie, with the [generation] it was built at. */
    @Volatile
    private var glideContractions: Pair<Long, WordSource>? = null

    /**
     * The user's own words with an apostrophe in them, in the walk without it
     * (#854). A word saved as *Jenny's* could only be glided through an
     * apostrophe key, while the contractions #451 and #784 read without one;
     * a saved name's possessive is no more ambiguous than *doesn't*. So
     * `jennys` stands in the walk at *Jenny's*'s count, and a reading of it
     * is handed back as *Jenny's* ([withApostrophes]).
     *
     * Only where the bare spelling is no word of its own, in any list or in
     * the lexicon: `its` against *it's* and `were` against *we're* stay the
     * coin tosses the docs say they are, and keep their own key.
     *
     * A bare spelling a list holds only as the word with its apostrophe left
     * off is no word of its own, though (#1051): German lists count `gehts`
     * far above *geht's*, and [Apostrophes] repairs one to the other. Kept
     * out, the user's own *geht's*, learned three times over, never reached
     * the walk, and the stroke went on reading `gehe`. Such a spelling stands
     * in at the user's count like any other.
     */
    private fun glideApostropheSources(): List<FuzzyBeamSearch.WalkSource> =
        apostropheFree().trie.walkers().map {
            FuzzyBeamSearch.WalkSource(it, LOG_USER_WORD_WEIGHT, FuzzyBeamSearch.Tier.USER)
        }

    /** [glideApostropheSources]' trie and the words it stands for, by the state it was built from. */
    private class ApostropheFree(val stamp: Pair<Long, Long>, val trie: WordSource, val words: Map<String, String>)

    @Volatile
    private var apostropheFreeCache: ApostropheFree? = null

    private fun apostropheFree(): ApostropheFree {
        val stamp = generation.get() to userLexicon.mutationCount()
        apostropheFreeCache?.takeIf { it.stamp == stamp }?.let { return it }
        val words = HashMap<String, String>()
        val entries = ArrayList<Pair<String, Int>>()
        val repairs = mixLanguageIds().map { Apostrophes.repairs(it) }.filter { it.isNotEmpty() }
        for ((word, count) in userLexicon.wordsWithApostrophe()) {
            val bare = word.filterNot(WordContext::isApostrophe).lowercase()
            if (bare.length < 2 || bare.none { it.isLetter() }) continue
            if (userLexicon.contains(bare)) continue
            if (inDictionaries(bare) && repairs.none { bare in it }) continue
            if (words.putIfAbsent(bare, word) == null) entries += bare to count.coerceAtLeast(1)
        }
        return ApostropheFree(stamp, if (entries.isEmpty()) PackedTrie.EMPTY else PackedTrie.of(entries), words)
            .also { apostropheFreeCache = it }
    }

    /** [decoded] with each reading of an apostrophe-free stand-in spelled as the word it stands for (#854). */
    private fun withApostrophes(decoded: List<GlideBeam.Candidate>, romanization: RomanizedIndex): List<GlideBeam.Candidate> {
        if (!romanization.isEmpty) return decoded
        val words = apostropheFreeCache?.words?.takeIf { it.isNotEmpty() } ?: return decoded
        return decoded.map { c ->
            words[c.word.lowercase()]?.let { GlideBeam.Candidate(it, c.score, c.shapeCost, c.tier, c.ahead) } ?: c
        }
    }

    /** [glideTriggers] as walk sources, at the user tier. */
    private fun glideTriggerSources(): List<FuzzyBeamSearch.WalkSource> =
        glideTriggers.walkers().map {
            FuzzyBeamSearch.WalkSource(it, LOG_USER_WORD_WEIGHT, FuzzyBeamSearch.Tier.USER)
        }

    /**
     * Whether anything at all could complete a word in the language now being
     * typed: a bundled list that participates, an imported one, a secondary
     * language's, or words the user has learned.
     *
     * Asked by the IME before it re-arms a word the caret landed on as the
     * composing region — an underline that no source can ever complete is worse
     * than leaving the text alone. Built on exactly the sources [walkSources]
     * walks, so it can never promise completions the walk would not produce:
     * every language ships the same empty imported trie until a download lands,
     * and a source with no words is not a source.
     *
     * A walker's root bound is the emptiness test the fuzzy walk itself uses —
     * a subtree whose best frequency is zero holds nothing the beam would keep.
     */
    val hasWordSources: Boolean
        get() = walkSources().any { it.walker.maxSubtree(it.walker.root) > 0 }

    /** Best frequency for a word across the primary, secondary and platform lists. */
    private fun dictionaryFrequencyOf(word: String): Int = maxOf(
        scaled(activeDictionary.frequencyOf(word), sourceScales().active),
        scaled(customDictionary.frequencyOf(word), sourceScales().custom),
        weighted(systemDictionary.frequencyOf(word), USER_WORD_WEIGHT),
        secondaryEnglishFrequencyOf(word),
        secondaryDictionaries.maxOfOrNull {
            scaled(it.source.frequencyOf(word), secondaryWeightOf(it.langId))
        } ?: 0,
    )

    /**
     * Frequency × a fractional weight, clamped to the Int range. A listed word
     * never scales down to 0, which callers read as "not in any list".
     */
    private fun scaled(frequency: Int, weight: Double): Int = when {
        frequency <= 0 || weight <= 0.0 -> 0
        else -> (frequency * weight).coerceIn(1.0, Int.MAX_VALUE.toDouble()).toInt()
    }

    /**
     * Frequency × weight, widened to Long and clamped to the Int range.
     * Imported frequency lists (OpenSubtitles-style raw counts) can carry
     * tens of millions; a plain Int×Int would overflow negative and sink the
     * most common words to the bottom of the suggestions.
     */
    private fun weighted(frequency: Int, weight: Int): Int =
        (frequency.toLong() * weight).coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()

    /**
     * Whether a lower-case [word] is in any list the keyboard cannot edit —
     * the active, imported, platform and secondary dictionaries — as opposed
     * to the personal lexicon. The strip's delete action asks this to know
     * whether forgetting a word is enough or the never-suggest list has to
     * finish the job (#99) — with [includePlatform] off, since it can take a
     * word out of Android's dictionary itself.
     */
    fun inDictionaries(word: String, includePlatform: Boolean = true): Boolean =
        activeDictionary.contains(word) || customDictionary.contains(word) ||
            (includePlatform && systemDictionary.contains(word)) ||
            (englishAsSecondary && !englishSources && dictionary.contains(word)) ||
            secondaryDictionaries.any { it.source.contains(word) }

    /**
     * Whether a language other than English, among those being typed, lists
     * [word]. English's own list counts web words ("com", "net"), so the full
     * stop's domain-ending join asks only the others: Portuguese "com" and
     * Dutch "net" start sentences, and stay apart from the full stop before them.
     */
    fun listedOutsideEnglish(word: String): Boolean {
        val lower = word.lowered()
        fun english(langId: String) = langId.substringBefore('_').substringBefore('-') == EN
        if (primaryLanguageId.isNotEmpty() && !english(primaryLanguageId) &&
            (activeDictionary.contains(lower) || customDictionary.contains(lower))
        ) {
            return true
        }
        return secondaryDictionaries.any { !english(it.langId) && it.source.contains(lower) }
    }

    /**
     * Whether [word] is one the keyboard already knows — from any loaded
     * dictionary, Android's personal dictionary, the user's own lexicon,
     * their contacts or their installed apps.
     *
     * This is the gate in front of learning: a known word committed once is
     * ordinary evidence and is counted straight away, while an unknown one has
     * to earn its place (see [PendingLearn]). Same membership the autocorrect
     * exemption in [shouldAutocorrect] asks about, which is the point — a word
     * that would not be corrected is a word there is nothing to be careful
     * about.
     */
    fun isKnownWord(word: String): Boolean {
        val lower = word.lowered()
        return inDictionaries(lower) || learnedInEitherStyle(lower) ||
            contacts.contains(lower) || apps.contains(lower) || spellAccepted(word) ||
            '-' in lower && writesPortuguese() && PortugueseClitics.isEnclitic(lower, ::listedOrLearned)
    }

    /** Whether the user's own words hold [lower], in either Vietnamese tone style. */
    private fun learnedInEitherStyle(lower: String): Boolean {
        if (userLexicon.contains(lower)) return true
        val twin = toneTwin(lower) ?: return false
        return userLexicon.contains(twin) || systemDictionary.contains(twin)
    }

    /**
     * Whether [wordChecker] accepts [word] as typed, case and all: Hunspell
     * knows German `Haus` and not `haus`. Short words are left to the lists,
     * which answer them better than rules do. On Arabic, also a known stem
     * with a pronoun ending ([ArabicClitics.hasKnownStem]), checker or none.
     */
    private fun spellAccepted(word: String): Boolean {
        val checker = wordChecker
        if (word.length < MIN_SPELL_CHECK_LENGTH) return false
        if (checker !== WordChecker.NONE && checker.accepts(word)) return true
        // Arabic's own rule for a pronoun ending on a known stem (#1311),
        // which Ayaspell and the lists both cover only in part.
        return primaryLanguageId == ArabicClitics.LANGUAGE && ArabicClitics.hasKnownStem(word.lowered()) { stem ->
            inDictionaries(stem) || userLexicon.contains(stem) ||
                checker !== WordChecker.NONE && stem.length >= MIN_SPELL_CHECK_LENGTH && checker.accepts(stem)
        }
    }

    /**
     * [wordChecker]'s spellings of [composing], which it does not accept,
     * merged into [merged]. A spelling a list holds scores as that list word
     * reached by one far substitution, so it ranks with the walk's own
     * corrections; one no list holds (a compound, mostly) scores as an
     * imported Hunspell stem the same distance away, below the counted words
     * and above nothing. Each later spelling steps down a little, keeping
     * Hunspell's own order. A word still on its way to a listed one is not
     * asked about: the completions are what the strip wants then, and
     * Hunspell's run takes up to a quarter of a second.
     */
    private fun spellCandidates(composing: String, lower: String, merged: HashMap<String, Double>) {
        val checker = wordChecker
        if (checker === WordChecker.NONE || composing.length < MIN_SPELL_CHECK_LENGTH) return
        if (isLivePrefix(lower)) return
        val sources = walkSources()
        val unlisted = ln(CUSTOM_WORD_WEIGHT.toDouble()) + ln(1.0 + Hunspell.STEM_FREQUENCY) -
            FuzzyBeamSearch.COST_SUB_FAR
        checker.suggestions(composing, SPELL_SUGGESTIONS).forEachIndexed { i, spelling ->
            // A split ("Donau dampfschiff") only where the user wants splits offered at all.
            if (' ' in spelling && !stripSplits) return@forEachIndexed
            val listed = rankedDictionaryScore(spelling.lowercase(), sources)
            val score = (if (listed.isFinite()) listed - FuzzyBeamSearch.COST_SUB_FAR else unlisted) -
                i * SPELL_SUGGESTION_STEP
            merged.merge(spelling, score, ::maxOf)
        }
    }

    /**
     * Whether some word the keyboard knows starts with [prefix], or is it: the
     * loaded dictionaries and the personal lexicon. The two-thumb keyboard asks
     * it before taking back the space it typed after a word, so a letter typed
     * straight after "car" carries the word on only when "car" and that letter
     * still lead somewhere ("carp…" does, "cardo…" does not) (#747).
     *
     * One descent per source and no completion walk, so it is cheap enough for
     * the main thread on every keystroke. A source without walkers is asked
     * for one completion instead.
     */
    fun isLivePrefix(prefix: String): Boolean {
        if (prefix.isEmpty()) return false
        val lower = prefix.lowered()
        fun descends(walkers: List<TrieWalker>): Boolean = walkers.any { walker ->
            var node = walker.root
            for (ch in lower) {
                node = walker.child(node, ch)
                if (node < 0) return@any false
            }
            true
        }
        fun leads(source: WordSource): Boolean {
            val walkers = source.walkers()
            if (walkers.isEmpty()) return source.contains(lower) || source.complete(lower, 1).isNotEmpty()
            return descends(walkers)
        }
        return leads(activeDictionary) || leads(customDictionary) || leads(systemDictionary) ||
            (englishAsSecondary && !englishSources && leads(dictionary)) ||
            secondaryDictionaries.any { leads(it.source) } ||
            descends(userLexicon.walkers())
    }

    /**
     * Whether a loaded wordlist spells [word] in lower case, which is what
     * lets the case vote treat it as a known lower-case word rather than a new
     * one waiting for its first capital (#154). A platform dictionary entry
     * the user typed with a capital ("Boston") says the opposite, so it does
     * not count; contacts and app labels are left out for the same reason
     * [displayForm] leaves them out.
     */
    fun spellsInLowerCase(word: String): Boolean {
        val lower = word.lowered()
        if (!inDictionaries(lower) || listSpelling(lower) != null) return false
        // Android's capital counts only where [displayForm] would write it.
        return platformCapital(lower, null) == null
    }

    /** The capital a loaded word list spells [word] with ("Haus" for "haus"), or null when none does. */
    fun listCapital(word: String): String? = listSpelling(word.lowered())

    /**
     * Where [word] comes from, for the word card (#99). Reads every source
     * once and ranks the word in each frequency list it is in; the first rank
     * query on a list builds that list's histogram (see [RankFloorCache]), so
     * call it off the main thread. Pure lookup: it neither walks nor caches.
     */
    fun describe(word: String): WordFacts {
        val key = word.lowercase()
        fun pack(langId: String, source: WordSource): PackFact? {
            val frequency = source.frequencyOf(key)
            if (frequency <= 0) return null
            val walkers = source.walkers()
            val rank = walkers.mapNotNull { w -> w.rankOfFrequency(frequency).takeIf { it > 0 } }
                .minOrNull() ?: 0
            val size = walkers.maxOfOrNull { it.vocabularySize() } ?: 0
            return PackFact(langId, frequency, rank, size)
        }
        val primary = pack(primaryLanguageId.ifBlank { EN }, activeDictionary)
        val secondaryEnglish = if (englishAsSecondary && !englishSources) pack(EN, dictionary) else null
        val secondary = secondaryDictionaries.mapNotNull { pack(it.langId, it.source) } +
            listOfNotNull(secondaryEnglish)
        val learned = if (userLexicon.contains(key)) {
            LearnedFact(
                count = userLexicon.frequencyOf(key),
                langId = userLexicon.languageOf(key),
                display = userLexicon.displayOf(key),
                casePinned = userLexicon.isCasePinned(key),
            )
        } else {
            null
        }
        return WordFacts(
            key = key,
            primary = primary,
            secondary = secondary,
            customFrequency = customDictionary.frequencyOf(key),
            system = systemDictionary.contains(key),
            learned = learned,
            contact = contacts.contains(key),
            app = apps.contains(key),
            blacklisted = blacklisted(key),
            rankOffset = rankOffsets[key] ?: 0,
        )
    }

    /**
     * Attribute one committed [word] to the language in the active mix that owns
     * it, feeding [mixConfidence] so the secondary tier's weighting tracks real
     * use. A no-op unless a secondary mix is configured, so a monolingual user
     * pays nothing. Words the primary already covers count toward the primary,
     * which is how a lightly-used secondary ends up damped relative to it.
     *
     * [learn] off, with learning switched off or in a private field, keeps
     * only the field's own mix up to date: that is held in memory and gone
     * with the field, and without it a field read as English once (words it
     * held when it opened, or before the cursor moved) stayed English however
     * much German was typed after.
     */
    fun recordUsage(word: String, learn: Boolean = true) {
        if (secondaryDictionaries.isEmpty() && !englishAsSecondary) return
        val lower = word.lowered()
        // The field mix takes every owner at once — an ambiguous word is
        // evidence for each of its languages and so moves the mix nowhere —
        // while the long-term confidence keeps its exclusive attribution.
        val owners = languagesOwning(lower)
        fieldMix.record(owners)
        // Same owners, so a word the primary's list holds only at a count of
        // a few (Hinglish's `good`) credits the language it really belongs to.
        val langId = when {
            primaryLanguageId in owners -> primaryLanguageId
            englishAsSecondary && !englishSources && EN in owners -> EN
            else -> secondaryDictionaries.firstOrNull { it.langId in owners }?.langId
                ?: primaryLanguageId
        }
        if (learn) mixConfidence.record(langId)
        // Confidences weight the walk sources; recorded use invalidates
        // cached walk results.
        generation.incrementAndGet()
    }

    companion object {
        /** Digits a word typed at full speed may have slipped onto the number row for. */
        const val EAGER_DIGIT_SLIPS = 2

        /** The shortest word a digit in it can be a plain slip in; see [digitSlipClear]. */
        private const val MIN_CLEAR_DIGIT_SLIP = 4

        /** Words people spell with a digit, which their endings follow: "sk8ing", "co2s". */
        private val DIGIT_STEMS = setOf("sk8", "gr8", "str8", "h8", "l8", "m8", "w8", "co2", "h2o", "mp3", "mp4", "k9")

        /** The endings [DIGIT_STEMS] are written with. */
        private val DIGIT_STEM_ENDINGS = setOf("s", "d", "r", "ed", "er", "ers", "ing")

        /** The most spellings [fastDigitReading] tries before giving up. */
        private const val MAX_DIGIT_READINGS = 64

        /** Factor on the confidence gate for a digit-carrying word typed at full speed. */
        const val EAGER_DIGIT_CONFIDENCE = 0.5

        /**
         * What follows a number on purpose: ordinals, times, units. A digit
         * in front of one of these is the number it says.
         */
        val NUMBER_SUFFIXES = setOf(
            "st", "nd", "rd", "th", "am", "pm", "s", "k", "m", "g", "h", "d", "p", "x", "km", "kg", "cm",
            "mm", "ml", "mg", "gb", "mb", "kb", "tb", "hz", "fps", "mp", "px", "pt", "min", "hr", "hrs",
            "yr", "yrs", "mo", "wk", "ft", "in", "lb", "lbs", "oz", "ms", "sec", "secs", "mins", "kw",
        )

        /** Language id of bundled English, the only special-cased secondary. */
        private const val EN = "en"

        /** German, whose word-making endings join like English's (#679). */
        private const val DE = "de"

        /** How many suffixed forms of a whole Klingon word the strip is offered. */
        private const val KLINGON_SUFFIX_OFFERS = 3

        /**
         * How far below the root its first suffixed form ranks, in nats: about
         * a quarter of the root's own weight, so a common root's endings sit
         * under the completions the list really has for it and above its tail.
         */
        private const val KLINGON_SUFFIX_DAMP = 1.4

        /** How far below a direct completion a prefix-and-stem one sits (#1311). */
        private const val ARABIC_PREFIX_DAMP = 0.8

        /** How far below its stem a pronoun ending nobody has begun to type sits (#1311). */
        private const val ARABIC_ENDING_DAMP = 1.5

        /** How far a Portuguese verb-and-pronoun form sits below the verb itself. */
        private const val PT_CLITIC_DAMP = 0.6

        /** The most of them offered for one input. */
        private const val PT_CLITIC_MAX = 6

        /** The further step down for each later ending. */
        private const val KLINGON_SUFFIX_STEP = 0.2

        /** Shorter words are left to the word lists; see [spellAccepted]. */
        private const val MIN_SPELL_CHECK_LENGTH = 3

        /** How many of [wordChecker]'s spellings a word may add to the strip. */
        private const val SPELL_SUGGESTIONS = 4

        /** The step down between consecutive spellings, keeping Hunspell's order. */
        private const val SPELL_SUGGESTION_STEP = 0.1

        /**
         * Log-score worth of one step of [rankOffsets]. One nat, the same
         * unit the reranker treats one engine rank as
         * ([NgramReranker.RANK_STEP]): ten steps span e^10, which reaches
         * from the rarest word in a downloaded list to its commonest.
         */
        private const val RANK_OFFSET_STEP = 1.0
        /**
         * [triggers] as a [glideTriggers] source: lowercased the way
         * snippet triggers are matched, flat frequency 1 like every user-tier
         * entry, and nothing shorter than two characters, which a stroke
         * cannot tell from a tap.
         */
        fun triggerSource(triggers: Iterable<String>): WordSource {
            val keys = triggers.map { it.trim().lowercase() }.filter { it.length >= 2 }.distinct()
            return if (keys.isEmpty()) PackedTrie.EMPTY else PackedTrie.of(keys.map { it to 1 })
        }

        /** Learned words get a large boost so personalization wins quickly. */
        private const val USER_WORD_WEIGHT = 500

        /**
         * The most a learned word's glide score may stand over the word
         * lists' score for the same word, in nats (#1584): about e times its
         * listed frequency, two units of alignment cost at the fitted shape
         * weight. Enough to settle a near tie for the user's word, never a
         * stroke that fits another word clearly better.
         */
        private const val GLIDE_LEARNED_LIFT = 1.0

        /**
         * Uses after which a learned word glides like a common word of the
         * lists, one at [RankScale.ANCHOR_RANK] ([learnedGlideStanding]),
         * however deep in a list's tail it sits.
         */
        private const val GLIDE_COMMON_USES = 20

        /**
         * Imported word lists usually carry no frequency column, so every
         * word lands at 1 and would rank below the bundled list's rarest
         * tail. This lifts them to roughly mid-dictionary — present and
         * correctable, without outranking words the user actually types.
         */
        private const val CUSTOM_WORD_WEIGHT = 100

        /** Imported secondary-language lists rank below the primary custom list. */
        private const val SECONDARY_WORD_WEIGHT = 40

        /** How many one-edit words a known word keeps on the strip ([knownWordSlips]). */
        private const val KNOWN_WORD_SLIPS = 2

        /**
         * One-edit words of a known word the context chooses its
         * [KNOWN_WORD_SLIPS] from, when a word came before it ([byContext]).
         */
        private const val KNOWN_WORD_SLIP_POOL = 6

        /** Chips it takes to show a completion, the word typed and its slip ([slipKeepsItsPlace]). */
        private const val TYPED_AND_SLIP_CHIPS = 3

        /** Nats a known word's slip stays under it at best: ln 2, half as likely. */
        private val KNOWN_WORD_SLIP_GAP = ln(2.0)

        /** Nats between two known-word slips held at the ceiling, to keep their order. */
        private const val KNOWN_WORD_SLIP_STEP = 1e-6

        /**
         * One-edit words [directSlips] asks for: more than [KNOWN_WORD_SLIPS],
         * so the hidden ones and the walk's own can be dropped and two remain.
         */
        private const val DIRECT_SLIP_POOL = 8

        /**
         * Where a glided leader's slips go on the strip ([withLeaderSlips]):
         * after the leader and the decoder's runner-up.
         */
        private const val GLIDE_SLIP_SLOT = 2

        /**
         * Where a secondary list with real frequencies tops out, as a share of
         * the primary's commonest word (see [SourceScales]). Half, like
         * English as a secondary at [SECONDARY_ENGLISH_DIVISOR].
         */
        private const val SECONDARY_SCALE_SHARE = 0.5

        /**
         * How far below the best list's share a word may sit in another list
         * and still count as that language's word ([languagesOwning]).
         * Measured on Hinglish and English: `good` is 120 times commoner in
         * English's list and goes to English alone; `me`, `is`, `the`, `to`,
         * `office` and `file` stay within it and count for both; `hai`, `ki`
         * and `bhai` go to Hinglish alone. 10 and 20 split the test sentences
         * the same way.
         */
        private const val OWNERSHIP_RATIO = 20.0

        /** [languagesOwning]'s share for a flat list, which takes no part in the comparison. */
        private const val FLAT_LIST_SHARE = -1.0

        /**
         * The commonest word's frequency in the bundled English list: the
         * scale every weight here was tuned on, and the one a downloaded list
         * is brought onto (see [SourceScales]).
         */
        private const val REFERENCE_TOP_FREQUENCY = 10_000.0

        /** Slack above a target before a list counts as on another scale. */
        private const val SCALE_TOLERANCE = 1.01

        /** English-as-secondary participates at a fraction of its real frequency. */
        private const val SECONDARY_ENGLISH_DIVISOR = 2
        /** Per-occurrence weight of a contact-name word (counts are tiny). */
        private const val CONTACT_WEIGHT = 3000

        /**
         * A matched contact email is an exact prefix of one of the user's
         * contacts' addresses. Its score only orders it among the other
         * addresses: [emailsAfterWords] places it behind the words.
         */
        private const val CONTACT_EMAIL_WEIGHT = 4000

        /**
         * Don't offer email completions for a prefix shorter than this — two
         * letters started half the address book and most names.
         */
        private const val CONTACT_EMAIL_MIN_PREFIX = 3

        /** The first strip place a contact email may take in ordinary text: after the two best words. */
        private const val CONTACT_EMAIL_FIRST_PLACE = 2

        /**
         * App-label words rank below contacts: you type a friend's name far
         * more often than an app's, and app labels contain ordinary words
         * ("Files", "Photos", "Clock") that must not outrank the dictionary.
         */
        private const val APP_WEIGHT = 400

        /**
         * Words of recent clips and notes (#1453) rank between app names and
         * contacts: they were copied or written by the user, but running text
         * holds ordinary words the lists already weigh better.
         */
        private const val PASSAGE_WEIGHT = 1500

        /** One letter would offer every word of every note; two narrow it. */
        private const val PASSAGE_MIN_PREFIX = 2
        /** Split suggestions score slightly under their rarer half. */
        private const val WEIGHT_SPLIT = 0.8

        /** Split weight when a stray boundary letter had to be dropped: ~1
         * nat under [WEIGHT_SPLIT], pricing the dropped letter like a far
         * substitution rather than a plain deletion. Tuned against the eval
         * harness — at deletion-cost pricing (0.55) these splits crowded
         * genuine one-edit corrections out of the strip's top-1 (-0.45pt);
         * the halves must together be ~3x more frequent than the correction
         * they outrank, which is what "both halves are clearly words" means. */
        private const val WEIGHT_SPLIT_DROPPED = 0.3

        /** Letters that flank the spacebar on a QWERTY-family bottom row. */
        const val SPACE_ADJACENT_DEFAULT = "cvbnm"

        /** How far below its key's centre, in key widths, a tap must land
         * before the letter it typed may be read as a spacebar miss. A quarter
         * key: the lower third of a phone row, where a finger reaching for the
         * spacebar catches the row above, and outside the scatter of a tap
         * aimed at the letter itself. */
        const val SPACE_SLIP_MIN_DROP = 0.25f

        /** How far below its key's centre a tap must land for its letter to be
         * offered, not applied, as a spacebar miss (#1107): anywhere in the
         * lower half. A thumb aimed at the spacebar that falls a row short
         * lands there nine times in ten, at a scatter of half a key, against
         * seven in ten below [SPACE_SLIP_MIN_DROP]; half the taps aimed at
         * the letter land there too, which is why it only asks. */
        const val SPACE_SLIP_OFFER_DROP = 0f

        /** Shortest typed run a split autocorrect may rewrite: two 2-letter
         * halves plus margin — below this, splits stay strip suggestions. */
        private const val SPLIT_AUTOCORRECT_MIN_LENGTH = 5

        /** Times the user must have typed a pair themselves before it may
         * vouch for a split autocorrect; see [knownPhrase]. */
        private const val SPLIT_PAIR_MIN_USES = 2

        /** How common a two-letter word has to be to be half of a split nobody has typed; see [scrapSplit]. */
        private const val SPLIT_SHORT_HALF_RANK = 2_000

        /**
         * Autocorrect fires only when the best candidate outscores the
         * runner-up by this factor; anything closer is ambiguous and only
         * suggested, never forced.
         */
        const val DEFAULT_AUTOCORRECT_CONFIDENCE = 4.0

        /**
         * How far, in nats, the best whole reading must lead the buffer as
         * typed to replace it at the default confidence; `decoder::APPLY_MARGIN`.
         */
        const val WHOLE_READING_MARGIN = 2.0

        /** The same for a buffer some list holds as a word; `decoder::KNOWN_MARGIN`. */
        const val WHOLE_READING_KNOWN_MARGIN = 6.0

        /**
         * How far a re-read of the word before must lead what was committed
         * before [recheckPrevious] puts it in place; `decoder::RECHECK_MARGIN`.
         */
        const val RECHECK_MARGIN = 3.0

        /** The same when the word stands as typed and a list holds it; `decoder::RECHECK_KNOWN_MARGIN`. */
        const val RECHECK_KNOWN_MARGIN = 5.0

        /**
         * How far two words read as one must lead what the field holds for
         * them before [rejoinPrevious] puts the one in; `decoder::REJOIN_MARGIN`.
         */
        const val REJOIN_MARGIN = 3.0

        /** How much the context model counts when one is open; `decoder::MODEL_WEIGHT`. */
        const val WHOLE_READING_MODEL_WEIGHT = 0.7

        /**
         * The languages the whole reading runs for, each measured on the
         * sentence harness with its own layout, lists and pairs (Tatoeba
         * sentences, accents left to the keyboard): words left wrong on the
         * careful hand came to 6.9% in German, 9.1% Spanish, 14.8% French,
         * 9.9% Italian and 11.0% Portuguese.
         */
        private val WHOLE_READING_LANGUAGES = setOf("en", "de", "es", "fr", "it", "pt")

        /**
         * Words of the sentence the whole reading's context sees. At least as
         * many as the service keeps (`RECENT_WORDS` in WMKeyboardService), so
         * the decoder and the strip ask the context model about one and the
         * same sentence: at 6, each letter of a longer one had it read twice.
         */
        private const val WHOLE_READING_CONTEXT = 8

        /**
         * Words under three letters people text on purpose (`u` for "you",
         * `n` for "and"), which [shortWholeReading] never rewrites: most are
         * in no list, so a reading one slip away (`u` as `i`) would beat them
         * every time. The sentence harness's `TEXTING_SHORT_FORMS`.
         */
        private val TEXTING_SHORT_FORMS = setOf(
            "u", "r", "k", "n", "y", "c", "b", "x", "ur", "ya", "yo", "ok", "kk", "np", "ty", "bf", "gf", "ik", "ig",
            "rn", "bc", "b4", "gn", "gm", "hb", "jk", "nm", "dm", "ft", "tf", "wb",
        )

        /**
         * The longest buffer read whole. Its cost grows with the taps, and a
         * run past this is a pasted string or a URL, not a sentence typed
         * without spaces.
         */
        private const val WHOLE_READING_MAX_LENGTH = 40

        /** Slider bounds: 1 takes the best candidate whatever the runner-up, 10 only near-certainty. */
        const val MIN_AUTOCORRECT_CONFIDENCE = 1.0

        /** Below this the slider also lets a two-edit word fire, for hands that often miss twice (#1055). */
        private const val TWO_EDIT_FIXES_BELOW = 1.5

        /** The most typos [typoPercent] lets one correction fix, whatever the word's length. */
        const val MAX_TYPO_EDITS = 3

        /**
         * How much rarer than the strip's best word a swapped-back word may be
         * and still be applied ([swapFix]). `want` against `what` for `wnat` is
         * a few times over; a word twenty times rarer than a slip's is more
         * likely a word nobody meant.
         */
        private const val SWAP_FIX_RIVAL_RATIO = 20.0

        /**
         * What a swap fix is sure of, for the undo chip: it applied where the
         * margin rule would not, so it is never past the middle.
         */
        private const val SWAP_FIX_CERTAINTY = 0.5
        const val MAX_AUTOCORRECT_CONFIDENCE = 10.0

        /** Nothing to do: neither applied nor offered. */
        val NO_CORRECTION = CorrectionDecision()

        /**
         * A Bengali phonetic sibling only outranks the literal
         * transliteration (which is what the composing preview shows) when
         * it is at least this many times more frequent. আছি (6900) beats
         * আসি (2300) for "asi", but হল (1986) never steals "holO" from
         * হলো (1900).
         */
        private const val SIBLING_CONFIDENCE = 2.0

        /** How many of Varnam's words a buffer offers: the first leads, the rest follow the rules' readings. */
        private const val VARNAM_WORDS = 3

        /** Chips a strip is assumed to show when the caller does not say. */
        const val DEFAULT_PHONETIC_SLOTS = 3

        /** Shortest Latin word read through a secondary's scheme: one letter is every scheme's vowel. */
        private const val PHONETIC_SECONDARY_MIN_LENGTH = 2

        /** Readings one secondary may put on the strip when the word reads as its own. */
        private const val PHONETIC_SECONDARY_READINGS = 2

        /** How deep the candidate list is read when it is folded into the strip. */
        private const val PHONETIC_CANDIDATE_STRIP_DEPTH = 12

        /** How many completions [nativeCompletions] draws from each source before ranking. */
        private const val NATIVE_COMPLETION_POOL = 24

        /**
         * Where a word the user taught the keyboard starts on
         * [nativeCompletions]' 0..1 dictionary scale, and how fast its own count
         * lifts it: a word typed and kept outranks all but the list's commonest,
         * and a few more uses carry it past those too.
         */
        private const val LEARNED_COMPLETION_FLOOR = 0.9
        private const val LEARNED_COMPLETION_SCALE = 10.0

        /**
         * How common a word the user taught the keyboard under English counts
         * as, on [PhoneticScriptVerdict]'s scale. It has no corpus frequency,
         * but it was typed and kept several times, which no rare word was.
         */
        private const val LEARNED_LATIN_COMMONNESS = 0.6

        private val NATIVE_UNCONTESTED =
            PhoneticScriptVerdict.Verdict(PhoneticScript.NATIVE, contested = false)

        /** Log-space forms of the source weights, fed to the fuzzy walk. */
        private val LOG_USER_WORD_WEIGHT = ln(USER_WORD_WEIGHT.toDouble())

        /**
         * Synthetic runner-up score when a correction has no competition at
         * all: an unopposed but weak candidate — a rare word reached by an
         * expensive edit — must clear `SOLO_RUNNER_UP_SCORE + ln(confidence)`
         * or stay a suggestion. Tuned so a mid-frequency word one far slip
         * away (hallo -> hello at frequency 70) still fires at the default
         * confidence, while a lone two-edit hit on a rare word does not.
         */
        private const val SOLO_RUNNER_UP_SCORE = 1.0

        /**
         * How many times commoner an accented twin must be before the
         * accentless spelling stops counting as a word of its own; see
         * [accentShadowed]. The Polish stand-ins sit at 50 to 90 times (`juz`,
         * `sie`, `moze`). The real pairs sit well under 20: `ze`/`że` at 7,
         * Spanish `mas`/`más` at 15.
         */
        private const val ACCENT_SHADOW_RATIO = 20.0

        /** The languages whose `е` may be a `ё` written without its dots; see [yoFix]. */
        private val YO_LANGUAGES = setOf("ru", "be")
        private const val CYRILLIC_IE = 'е'
        private const val CYRILLIC_IO = 'ё'

        /**
         * How many times the best one-edit fix must outscore a listed spelling,
         * edit cost included, before that spelling counts as a typo the corpus
         * kept (#244); see [typoShadowed]. The English list's typos sit far
         * above it in raw counts: `wheee` against `where` at 22,000, `thw`
         * against `the` at 690,000, `teh` at 180,000. At 100 it would take
         * real rare words as well: `cress` (`dress`), `votive` (`motive`).
         */
        private const val TYPO_SHADOW_RATIO = 1_000.0

        /** The chip's bar for the same comparison; see [rareSpellingFix]. A guess, not measured. */
        private const val RARE_SPELLING_RATIO = 100.0

        /** Shorter spellings are too often an abbreviation to ask about. */
        private const val RARE_SPELLING_MIN_LENGTH = 4

        /**
         * Languages that write a compound as one word whatever its length:
         * German, Dutch, the Scandinavian languages, Icelandic, Faroese,
         * Afrikaans, Frisian, Luxembourgish, Finnish, Estonian and Hungarian.
         */
        private val COMPOUNDING_LANGUAGES = setOf(
            "de", "nl", "sv", "da", "nb", "nn", "no", "is", "fo", "af", "fy", "lb", "fi", "et", "hu",
        )

        /** How far towards the key read each tap of a several-slip reading must lean; see [slipsLean]. */
        private const val SLIP_LEAN_SEVERAL = 0.25

        /** The same for a reading with one slip: the tap may sit on the centre, not past it. */
        private const val SLIP_LEAN_ONE = 0.0

        /**
         * How far down its list a word must rank before [typoShadowed] may call
         * it a typo: the size of the Small download. The Small list does not
         * hold a word ranked below this at all, so it was corrected like any
         * unknown word, and the larger lists stop protecting it only where it
         * is a thousand times rarer than its fix. Every word the Small list
         * and the bundled one hold stays a word.
         */
        private const val TYPO_SHADOW_MIN_RANK = 50_000

        /**
         * How many times commoner a word one key over must be, in the same
         * romanized list, before [romanizedSlipShadowed] reads a spelling as
         * its slip. On the Banglish list 993 of 130,606 words fall under it;
         * of a random 30, about two in three were plain slips (`eltu`,
         * `dekbe`, `oira`), the rest rare spellings no other list held.
         */
        private const val ROMANIZED_SLIP_RATIO = 100.0

        /** Two letters are too often a whole abbreviation to read as a slip. */
        private const val ROMANIZED_SLIP_MIN_LENGTH = 3

        /** The language-id ending of a romanized list (`bn_rom`, `hi_rom`). */
        private const val ROMANIZED_SUFFIX = "_rom"

        /**
         * How many times commoner the word after an elided prefix must be
         * than the fused spelling before that spelling stops counting as a
         * word of its own and reads as the elision (#215); see
         * [elisionReading]. The French list's fused stand-ins sit far above
         * it — `cest` against `est` at 5,000, `jai` against `ai` at 1,400,
         * `quil` against `il` at 15,000 — while the real words that happen to
         * split sit well under: `lune` against `une` at 136, `mont` against
         * `ont` at 181, `tas` against `as` at 48. Also the price a known
         * fused spelling's elided reading pays in the strip, so that `tas`
         * leads `t'as` and `cest` trails `c'est` by the same margin.
         */
        private const val ELISION_SHADOW_RATIO = 200.0

        /**
         * How many times commoner a hyphenated compound has to be than its
         * fused spelling for the strip to offer it over a fused spelling some
         * list holds; see [hyphenReading]. `что-то` against `чтото` is 1,800,
         * `well-paid` against `wellpaid` about 64; `on-line` against `online` is far
         * under 1 and is never offered.
         */
        private const val HYPHEN_SHADOW_RATIO = 50.0

        /** Shortest fused spelling [hyphenReading] tries to split. */
        private const val HYPHEN_READING_MIN_LENGTH = 4

        /** The one-letter ending [joinCandidate] puts back on the word before it. */
        private const val PLURAL_SUFFIX = "s"

        /** What a compound completed a part at a time gives up against one the lists hold whole. */
        private const val COMPOUND_TAIL_DAMP = 0.5

        /** How far a compound known whole sits over the best made-up one; see [mergeCompoundTails]. */
        private const val COMPOUND_FOUNDED_LEAD = 0.25

        /** Most parts [knownCompound] vouches for: `mother-in-law`, not a sentence of hyphens. */
        private const val MAX_COMPOUND_PARTS = 4

        /**
         * How many times commoner than the word after its prefix a fused
         * spelling may be and still have the elision offered on the strip.
         * `lune` at 20,000 keeps *l'une* (`une` at 2.7 million) and `deux`
         * at 300,000 keeps *d'eux* (`eux` at 92,000); `quand` at a million
         * loses *qu'and* (an English `and` at a few thousand).
         */
        private const val ELISION_OFFER_FLOOR = 10.0

        /**
         * How far an English contraction leads the spelling it repairs in
         * the strip; see [contractionReading].
         *
         * A margin rather than a ranking, because there is nothing to rank:
         * [Apostrophes] answers from a table that already refuses every form
         * with a second reading, and the space bar is going to commit that
         * answer whatever the lists think of it. The number only has to be
         * bigger than the gap a frequency list can open between the two
         * spellings — the downloadable English list has `thats` at 3,866 and
         * `that's` at 2,116 — and it is `ln` of a factor, so this is a
         * thousandfold.
         */
        private const val CONTRACTION_LEAD = 7.0

        /**
         * The furthest behind the typed word an ambiguous contraction (`ill`
         * as *I'll*) sits on the strip, as a factor; see [declaredReading].
         */
        private const val DECLARED_TRAIL = 2.0

        /** How far short of the typed word that reading stops, in log units. */
        private const val DECLARED_BEHIND = 1e-3

        /**
         * Share of the silent-replacement margin a candidate has to clear to
         * be *offered* instead.
         *
         * Well under half, because the two decisions are not the same
         * question. Applying a correction has to be nearly certain, since
         * being wrong rewrites what somebody wrote and they may not notice.
         * Offering one costs a chip they can ignore, so it is worth doing on
         * much weaker evidence — everything in this band used to be discarded
         * silently. It is a fraction of the *effective* margin rather than a
         * constant so that every knob above it (the confidence slider, the
         * adaptive multiplier, typing rhythm) moves this bar with it.
         */
        const val OFFER_MARGIN_FRACTION = 0.35

        /**
         * A word at most this long wears its correction on its face: three or
         * four letters, one of them different, and the eye catches it.
         */
        private const val PLAIN_WORD_LENGTH = 4

        /**
         * ...and this many letters past that hides one completely. A swapped
         * letter in the middle of "accommodation" goes by unread in a way it
         * never does in "teh".
         */
        private const val PLAIN_WORD_SPAN = 6.0

        /**
         * How much of [CorrectionDecision.complexity] the edit's own cost is
         * worth, the rest going to word length. Weighted towards the edit
         * because it answers the sharper question: whether the keyboard can
         * explain the slip at all.
         */
        private const val COMPLEXITY_SHAPE_WEIGHT = 0.7

        /** Shape of the learned-bigram context boost on completions. */
        private const val CONTEXT_BIGRAM_BETA = 0.5

        /** Cap: habitual pairs may re-rank the strip, never bury an exact
         * high-frequency match (ln 4 — a 4x multiplicative equivalent). */
        private val MAX_CONTEXT_BOOST = ln(4.0)

        /** Seed pairs are weaker evidence than the user's own habits. */
        private val SEED_CONTEXT_BOOST = ln(1.5)

        /** Times a pair has to have been typed before it leads the corpus's followers; see [followerOrder]. */
        private const val PERSONAL_PAIR_HABIT = 2

        /** As many followers as the lexicon keeps for one context (its `MAX_FOLLOWERS`). */
        private const val TRIPLE_POOL = 32

        /** Shape of the lift a listed word gets per use: 0.24 at one, 0.84 at ten. */
        private const val HABIT_BETA = 0.35

        /** Cap on that lift, the context boost's own (ln 4). */
        private val MAX_HABIT_BOOST = ln(4.0)

        /** How many of a phonetic buffer's readings context may reorder ([inContext]). */
        private const val PHONETIC_CONTEXT_POOL = 6

        /**
         * What one place up a phonetic buffer's readings costs in context
         * boost: a single sighting of the pair (≈0.30) lifts a reading one
         * place, a habit (≈0.8 at ten) three, the cap (ln 4) five.
         */
        private const val PHONETIC_CONTEXT_RANK_STEP = 0.25

        /** What one edit away from the literal reading costs a Bangla sibling, in log frequency; see [nearestLiteral]. */
        const val PHONETIC_LITERAL_PULL = 1.5

        /** How much commoner a completion must be to go ahead of a reading; see [byFrequency]. */
        private const val PHONETIC_COMPLETION_LEAD = 1.0

        /** How many words the buffer is the start of a phonetic strip offers. */
        private const val PHONETIC_COMPLETIONS = 2

        /**
         * Uses that make a learned word the user's own on a phonetic strip
         * (#1557): typed twice, or added by hand, and it completes right after
         * the head. Once is every word ever committed.
         */
        private const val PHONETIC_OWN_WORD_MIN_COUNT = 2

        /** Keys typed before a phonetic strip offers words the buffer begins. */
        private const val PHONETIC_COMPLETION_MIN_KEYS = 2

        /** Letters a reading must have to be looked up as the start of a word. */
        private const val PHONETIC_COMPLETION_MIN_LETTERS = 2

        /** Bangla letters romanized typing does not tell apart, each to the one it stands in for; see [typedApart]. */
        private val TYPED_ALIKE: Map<Char, Char> = mapOf(
            '\u09DC' to 'র', '\u09DD' to 'র', 'ণ' to 'ন', 'ঙ' to 'ং', 'ৎ' to 'ত',
            'চ' to 'স', 'ছ' to 'স', 'শ' to 'স', 'ষ' to 'স', 'য' to 'জ', 'ঝ' to 'জ',
            'ট' to 'ত', 'ঠ' to 'ত', 'থ' to 'ত', 'ড' to 'দ', 'ঢ' to 'দ', 'ধ' to 'দ',
            'খ' to 'ক', 'ঘ' to 'গ',
            'ী' to 'ি', 'ঈ' to 'ই', 'ূ' to 'ু', 'ঊ' to 'উ',
        )

        /** Keeps the fold's own order (its aspiration handicaps) among siblings that score alike. */
        private const val LITERAL_ORDER_TIE = 1e-3

        /** How many spellings [phoneticWalk] asks for; the search returns up to twice this. */
        private const val PHONETIC_FIX_WALK = 16

        /** Readings asked of the walk behind [phoneticKeyedSpelling]: it keeps the first. */
        private const val KEYED_SPELLING_WALK = 4

        /** Corrections shown behind the head when none of them takes the space. */
        private const val PHONETIC_FIX_OFFERS = 2

        /** Handicap on a once-reverted pair: the x0.25 of the old design. */
        private val PAIR_PENALTY = ln(4.0)

        /** Recency edge for words typed recently in the same app. */
        private val APP_RECENCY_BOOST = ln(1.3)

        /**
         * Handicap on a word of the Vietnamese list that is not spelled as
         * Vietnamese is ([foreignShapeDamp]): ten thousandfold, so every
         * Vietnamese reading leads it and it only fills a strip nothing
         * Vietnamese would.
         */
        private val FOREIGN_SHAPE_DAMP = ln(10_000.0)

        /** Handicap on a learned-only word tagged with another language: a
         * 3x frequency disadvantage, enough to stop cross-language crowding
         * without ever hiding a genuinely strong habit. */
        private val LANG_MISMATCH_DAMP = ln(3.0)

        /**
         * Calibrated [fieldDetectionShift] strengths. Each is the maximum
         * log-space swing per language; the detected and rival languages
         * move in opposite directions, so the effective bridge between them
         * is `e^(2·shift)`. Gentle re-orders the strip without letting the
         * detected language's typo targets overtake the primary's common
         * words; balanced hands ranking over for all but the most common
         * rival words while the ×4 autocorrect confidence gate absorbs the
         * contested middle; aggressive is a full role swap that out-bridges
         * even top-frequency English against a freq-1 romanized list.
         */
        const val FIELD_SHIFT_OFF = 0.0
        const val FIELD_SHIFT_GENTLE = 1.4
        const val FIELD_SHIFT_BALANCED = 2.6
        const val FIELD_SHIFT_AGGRESSIVE = 4.0

        /**
         * Share lead over the primary a mix language needs before the
         * learned-word damp treats it as the field's language. A third keeps
         * a genuinely mixed field on the primary's side.
         */
        private const val DETECTED_MARGIN = 0.34

        /** Register prior shifts: chat-speak's edge in casual fields, and its
         * (heavier) handicap in formal ones — misranking "lol" upward in an
         * email costs more than missing it in a chat. */
        private val CASUAL_INFORMAL_BOOST = ln(1.5)
        private val FORMAL_INFORMAL_DAMP = ln(2.5)

        // Join-chip guards: the joined word must be a reasonably common word
        // and clearly beat the rarer of its parts (mirror of WEIGHT_SPLIT's
        // conservatism, inverted).
        private const val JOIN_MAX_LENGTH = 24
        private const val JOIN_MIN_FREQ = 50
        private const val JOIN_CONFIDENCE = 1.25

        /** How much commoner a [bridgedJoin] word must be than the fragment
         * typed after the space. On a downloaded list's raw counts that is
         * ten times; on the bundled list's log scale, around two hundred for
         * a word as common as *enough*. */
        private const val BRIDGE_FRAGMENT_RATIO = 10

        /** How many ranked candidates a reranker may reorder. */
        private const val RERANK_POOL = 8

        /** How deep [carryFollowers] reads the follower list. */
        private const val FOLLOWER_POOL = 24

        /**
         * How many next words the empty strip is taken to have asked for when
         * [carryFollowers] rebuilds what it showed: the keyboard's own ask.
         */
        private const val SHOWN_FOLLOWER_ASK = 5

        /** What a capitals-only word typed in small letters gives up to the words it begins; see [suggest]. */
        private val ACRONYM_TYPED_SMALL = ln(16.0)

        /** How far a carried follower sits above the best other candidate, in log-score. */
        private const val FOLLOWER_LEAD = 0.5

        /**
         * How far under the best other candidate a word typed in full may
         * score and still be lifted over the carried followers; see
         * [carryFollowers]. A word an eighth as likely is still in the running.
         */
        private val TYPED_NEAR_LEAD = ln(8.0)

        /** The gap between one carried follower and the next. */
        private const val FOLLOWER_STEP = 0.05

        /** How many committed words [contextRevision] keeps, with their readings. */
        private const val REVISION_DEPTH = 6

        /** How far back the pause rescoring looks; see [contextRevision]. */
        const val REVISION_PAUSE_BACK = 4

        /** How many other readings of a committed word are kept for it. */
        private const val REVISION_ALTERNATIVES = 6

        /**
         * How far, in nats, an alternative reading has to beat the committed
         * word with the next word in sight before the chip names it: about
         * twenty to one, which is where a wrong "by" before "a car" lands and
         * an unusual but intended pair does not.
         */
        const val REVISION_MARGIN = 3.0

        /** Most words the phrase chip offers at once. */
        const val PHRASE_WORDS = 3

        /**
         * The context model's weight in [blendContextModel], engine nats per
         * nat of its preference over the leader, and the most it may move a
         * candidate: `rerank.rs`'s `LM_BLEND` and `LM_BLEND_CAP`, number for
         * number. The engine's unit is the compressed frequency scale, so one
         * of its nats is worth several of the model's; 0.2 and 1.0 won the
         * 2026-10-26 sweep on the typing harness.
         */
        const val LM_BLEND = 0.2
        const val LM_BLEND_CAP = 1.0

        /** Two parts of four letters, the least a joined reading can be. */
        private const val MIN_JOINED_LENGTH = 8

        /**
         * How many of a stroke's candidates [blendGlideContextModel] asks the
         * model about, the rest keeping their decoder scores: each unlisted one
         * costs a few forward steps (#1016). Sixteen is reached only by a stroke
         * [glideIsClose] widened, or by a deep decode.
         */
        const val GLIDE_LM_SPELLED = 16

        /**
         * Unlisted words spelled per keystroke when typing. Each one steps the
         * model once per piece, on every letter, so this is far below the
         * glide's [GLIDE_LM_SPELLED], which runs once a stroke.
         */
        const val LM_SPELLED = 4

        /**
         * How close, in nats, a stroke's top two readings are for it to decode
         * wider. On FUTO's 2,588 German strokes the right word sits at rank 9 to
         * 16 on 18 of them: this gap widens 21% of strokes and reaches 12 of the
         * 18, half a nat widens 11% and reaches 7, and three widen 59% for 17.
         * Few strokes, and no German context model to say how many then win.
         */
        const val GLIDE_CLOSE_GAP = 1.0

        /** What a one-letter reading of a chained segment gives up; see [glideOneLetter]. */
        const val GLIDE_ONE_LETTER_COST = 1.0

        /**
         * How the blend grows with the taps' spread (mean distance to the
         * nearest key centre, in key widths) over a careful typist's
         * [LM_BLEND_SPREAD_REF], within half and twice the base: `rerank.rs`'s
         * `LM_BLEND_SLOPE` and friends, number for number.
         */
        const val LM_BLEND_SLOPE = 0.0
        const val LM_BLEND_SPREAD_REF = 0.35
        const val LM_BLEND_MIN_FACTOR = 0.5
        const val LM_BLEND_MAX_FACTOR = 2.0

        /**
         * How deep a glide decodes before reranking. Deeper than the four
         * candidates the strip shows, so context has something to reorder —
         * a swipe's right answer is regularly the decoder's second or third
         * guess, which is exactly the case a context model is there to fix.
         */
        private const val GLIDE_RERANK_POOL = 8

        /**
         * Pops a mid-swipe preview frame may spend. A preview is redrawn every
         * few frames, so it does not need the final lift's [GlideBeam.MAX_POPS];
         * the smaller backstop keeps a preview from competing with the
         * keystroke it precedes. The lift always uses the full budget.
         */
        private const val GLIDE_PREVIEW_POPS = 2000

        /**
         * Frontier states a mid-swipe preview frame may hold, against the
         * lift's [GlideWorkspace.MAX_STATES]. See [GLIDE_PREVIEW_POPS].
         */
        private const val GLIDE_PREVIEW_STATES = 8192

        /**
         * Completions read per source when a lift finishes a word early
         * ([glideKin]). The commonest words under a prefix, of which the
         * strip then shows the few nearest the word taken; wide enough that
         * a plural or possessive ranked well below the word itself is still
         * in the pool, narrow enough to stay a bounded walk.
         */
        private const val GLIDE_KIN_SCAN = 32

        /**
         * The pool a deep search keeps. Twice the ordinary one: the decoder's
         * internal K is twice its limit, so this holds the walk's floor open
         * for 32 words rather than 16 and lets the words behind the leaders
         * — the ones a first decode pruned as not worth finishing — through.
         */
        private const val GLIDE_DEEP_POOL = 16

        /**
         * The pool of the second decode a stroke gets when every word in its
         * first was hidden ([holdsHidden]). Deep enough to get past a blocked
         * pattern's words, and only ever paid for by such a stroke.
         */
        private const val GLIDE_HIDDEN_POOL = 64

        /**
         * Readings asked for when a swipe finishes typed letters. Every word
         * that keeps the letters has to be among them, behind whatever common
         * words the swipe alone could be.
         */
        private const val GLIDE_HEAD_POOL = 48

        /** How much worse than the best reading, in shape cost, a word that keeps the typed letters may fit. */
        private const val GLIDE_HEAD_SLACK = 2.0

        /**
         * How far ahead the best candidate has to be before a swipe commits it
         * without asking, in nats. About a factor of three. The default for
         * [glideIsAmbiguous], and the one tier of the user's sensitivity
         * setting that reads exactly as every stroke was judged before there
         * was a setting.
         */
        const val AMBIGUOUS_MARGIN = 1.1

        /**
         * Whether a decoded stroke is a close enough call to be worth asking about.
         *
         * The measure is the gap between the best candidate and the runner-up, in
         * the same log units everything else is scored in — so it reads directly as
         * a likelihood ratio, and a gap of [AMBIGUOUS_MARGIN] means the two words
         * are within about a factor of three of each other. Below that, calling it
         * for the leader is a coin toss dressed up as a decision.
         *
         * [margin] is the user's tier. `Double.POSITIVE_INFINITY` means any stroke
         * with two readings at all is a close call; it needs no special case,
         * because every finite gap is under it.
         *
         * Deliberately not a function of the shape cost. A stroke can be drawn
         * beautifully and still be ambiguous — ক and খ are the same stroke however
         * carefully it is made — and a scruffy stroke with only one word anywhere
         * near it is not ambiguous at all.
         */
        fun glideIsAmbiguous(
            decoded: List<GlideBeam.Candidate>,
            margin: Double = AMBIGUOUS_MARGIN,
        ): Boolean = decoded.size >= 2 && decoded[0].score - decoded[1].score < margin

        /**
         * Whether the leader has a twin among the first [reach] readings that
         * differs from it only by a doubled letter, "to" and "too", "god" and
         * "good", scoring within [DOUBLING_TWIN_MARGIN] of it (#1726). A glide
         * draws both as the same line, so however far apart the lists and the
         * sentence put them, nothing the finger did chose between them: that
         * is a close call whatever the score gap says, and the one a pause is
         * most often asking about. A loop on the key is how a stroke says the
         * letter is double; without one the commoner word leads by a margin no
         * sensitivity tier reached.
         */
        fun glideHasDoublingTwin(decoded: List<GlideBeam.Candidate>, reach: Int): Boolean {
            val leader = decoded.firstOrNull()?.takeIf { it.ahead == 0 } ?: return false
            val single = undoubled(leader.word)
            for (i in 1 until minOf(decoded.size, reach)) {
                val other = decoded[i]
                if (other.ahead != 0 || leader.score - other.score >= DOUBLING_TWIN_MARGIN) continue
                if (!other.word.equals(leader.word, ignoreCase = true) && undoubled(other.word) == single) return true
            }
            return false
        }

        /** [word] lowercased, every run of one letter cut to a single letter. */
        private fun undoubled(word: String): String {
            val out = StringBuilder(word.length)
            var previous = -1
            var i = 0
            while (i < word.length) {
                val cp = Character.toLowerCase(word.codePointAt(i))
                if (cp != previous) out.appendCodePoint(cp)
                previous = cp
                i += Character.charCount(cp)
            }
            return out.toString()
        }

        /**
         * How far behind the leader a doubling twin may score and still make
         * the stroke a close call ([glideHasDoublingTwin]): about a factor of
         * 150, which "too" behind "to" and "off" behind "of" stay within, and
         * a spelling the lists barely hold does not.
         */
        const val DOUBLING_TWIN_MARGIN = 5.0

        /**
         * How deep the fuzzy walk ranks for the suggest path. The post-walk
         * context boosts can only promote candidates the walk emitted, and
         * ContextMissRateTest measured that single-error targets land in the
         * walk's ranks 9-32 often enough to matter (11% of rarest-quartile
         * targets fall outside the top-8; under 1.2% fall outside the top-32).
         * Autocorrect deliberately still judges only the top
         * [FuzzyBeamSearch.AUTOCORRECT_K]: its confidence gate compares the
         * top pair, and deeper candidates should neither become silent
         * replacements nor stand in as runner-ups.
         */
        private const val WALK_K = 32

        /** Corpus n-gram counts divided by this before joining the personal
         * evidence scale: one personal use ~ this many corpus sightings. */
        private const val PACK_COUNT_SCALE = 50

        /**
         * No octopus until this much has been typed. After a single letter the
         * completions are essentially the unigram list, so every key lights up
         * with a word that says nothing about what the user is writing.
         */
        private const val OCTOPUS_MIN_PREFIX = 2

        /** The strip's words arrive order-ranked, not scored; this is the
         * synthetic step between consecutive places. */
        private const val OCTOPUS_STRIP_STEP = 0.5

        /**
         * How far down the ranked list a *correction* may still float. The
         * strip's own depth: past it the engine is no longer offering a
         * plausible reading of the buffer, it is offering its next-best guess,
         * and those read as noise sitting beside real completions.
         */
        private const val OCTOPUS_CORRECTION_DEPTH = 5

        /** How much deeper a list is asked for when [ownWordsHidden] cuts most of it. */
        private const val OWN_WORDS_DEPTH = 6

        /** How many readings of an ambiguous buffer dense mode fans out from. */
        private const val OCTOPUS_AMBIGUOUS_HEADS = 3

        /** Dense-mode filler sits this far below the worst ranked candidate, so
         * the words the engine actually ranked keep their own keys and the fan
         * only fills what is left. */
        private const val OCTOPUS_DENSE_GAP = 1.0

        /** The step between consecutive filler words, which preserves their
         * order inside the band [OCTOPUS_DENSE_GAP] opens. */
        private const val OCTOPUS_DENSE_STEP = 0.01
    }

    /**
     * @param composing the word currently being typed (may be empty)
     * @param previousWord last committed word, used for next-word prediction
     * @param phoneticLanguage the language of the phonetic layout [composing]
     *        was typed on (`"bn"` for Avro), when there is one: [composing] is
     *        then a romanization and the suggestions are that language's words
     * @param limit how many candidates to return
     * @param touch per-character tap positions (null entries fall back to
     *        the discrete adjacency model)
     * @param previousWord2 the word before [previousWord], for trigram context
     * @param recentWords the last few committed words, a topical recency bag
     *        for the reranker
     * @param allowRerank whether [reranker] may reorder the head of the list
     *        (never set on the synchronous main-thread call sites)
     * @param keys which letters each keystroke could have meant, on a keyboard
     *        that puts several on a key (null on every 1:1 board)
     * @param previousWord3 the word before [previousWord2], for the reranker's
     *        2-skip bigrams (#195)
     * @param phoneticSlots how many chips the strip shows, on a phonetic layout
     *        that mixes English in: the other script's best is pinned to the
     *        last of them rather than left somewhere off the end
     * @param spellSuggestions whether [wordChecker] may add its spellings,
     *        which can take a quarter of a second. Off wherever [allowRerank]
     *        is, the synchronous main-thread call sites.
     */
    fun suggest(
        composing: String,
        previousWord: String?,
        phoneticLanguage: String? = null,
        limit: Int = 5,
        touch: List<TouchPoint?>? = null,
        previousWord2: String? = null,
        recentWords: List<String> = emptyList(),
        allowRerank: Boolean = false,
        keys: KeySets? = null,
        previousWord3: String? = null,
        phoneticSlots: Int = DEFAULT_PHONETIC_SLOTS,
        completionLanguage: String? = null,
        spellSuggestions: Boolean = allowRerank,
    ): List<String> {
        // A phonetic layout's readings and the words a set of keys spells are
        // what a space commits, so those lists are never cut.
        val cut = ownWordsHidden && completionLanguage == null && keys?.isAmbiguous != true &&
            phoneticBackend(phoneticLanguage) == null
        val ranked = suggestAll(
            composing, previousWord, phoneticLanguage, if (cut) limit * OWN_WORDS_DEPTH else limit, touch,
            previousWord2, recentWords, allowRerank, keys, previousWord3, phoneticSlots, completionLanguage,
            spellSuggestions,
        )
        return if (cut) ranked.filter { offeredWithoutOwn(it, composing) }.take(limit) else ranked
    }

    /** [suggest] before [ownWordsHidden] has its say. */
    private fun suggestAll(
        composing: String,
        previousWord: String?,
        phoneticLanguage: String? = null,
        limit: Int,
        touch: List<TouchPoint?>? = null,
        previousWord2: String? = null,
        recentWords: List<String> = emptyList(),
        allowRerank: Boolean = false,
        keys: KeySets? = null,
        previousWord3: String? = null,
        phoneticSlots: Int = DEFAULT_PHONETIC_SLOTS,
        completionLanguage: String? = null,
        spellSuggestions: Boolean = allowRerank,
    ): List<String> {
        if (composing.isEmpty()) {
            return nextWords(previousWord, previousWord2, limit, previousWord3)
        }
        if (completionLanguage != null) {
            return nativeCompletions(completionLanguage, composing, previousWord, limit)
        }
        phoneticBackend(phoneticLanguage)?.let { backend ->
            val latinCompletions = {
                suggestAll(
                    composing, previousWord, phoneticLanguage = null, limit = limit, touch = touch,
                    previousWord2 = previousWord2, recentWords = recentWords, keys = keys,
                    previousWord3 = previousWord3,
                )
            }
            phoneticFixedStrip?.let { source ->
                return fixedPhoneticStrip(
                    backend, composing, previousWord, previousWord2, limit, phoneticSlots, source, latinCompletions,
                )
            }
            if (!phoneticMixing) return nativeReadings(backend, composing, limit, previousWord, previousWord2)
            return phoneticStrip(
                backend, composing, previousWord, previousWord2, limit, phoneticSlots, latinCompletions,
            )
        }
        if (keys?.isAmbiguous != true) {
            quoted(composing)?.let { q ->
                // Asked first and again, not merged: only a word that itself
                // opens with the mark (`'twas` for `'tw`) belongs in front.
                val inside = suggestAll(
                    q.word, previousWord, limit = limit, touch = touch?.drop(q.open.length)?.take(q.word.length),
                    previousWord2 = previousWord2, recentWords = recentWords, allowRerank = allowRerank,
                    previousWord3 = previousWord3, phoneticSlots = phoneticSlots, spellSuggestions = spellSuggestions,
                ).map(q::around)
                val own = if (q.close.isNotEmpty()) {
                    emptyList()
                } else {
                    rankedFor(composing.lowered(), limit, touch, keys)
                        .filter { it.edits == 0 && WordContext.isApostrophe(it.word[0]) && !suppressed(it.word) }
                        .map { matchCase(composing, displayForm(it.word)) }
                }
                return (own + inside).distinct().take(limit)
            }
        }

        val lower = composing.lowered()
        // On an ambiguous board the buffer holds anchor letters, not what the
        // user spelled: `adg` is three keypresses, not a word, and asking the
        // dictionary about it would answer a question nobody asked. Nothing is
        // ever "known as typed" there, so every reading the walk finds — all of
        // which come back at zero edits — reaches the strip.
        val ambiguous = keys?.isAmbiguous == true
        // A typo the corpus kept is not known: the strip has to show the fix
        // the space bar is about to make (#244).
        // A word the spelling checker accepts is known too, which is what
        // keeps a made-up German compound from being offered corrections.
        val known = !ambiguous && (
            (inDictionaries(lower) || learnedInEitherStyle(lower)) && !typoShadowed(lower, touch, keys) &&
                !romanizedSlipShadowed(lower) ||
                knownCompound(lower) || spellAccepted(composing)
            )
        val merged = HashMap<String, Double>()

        // A compound typed a part at a time ("auto-sp", "seventy-ni"): the
        // lists hold only the commonest compounds whole, so the part after the
        // last hyphen is completed as a word of its own and offered behind the
        // parts already typed (#679). Walked before the whole word, so the
        // memoised walk [octopusWords] reads afterwards is the whole word's.
        val tails = if (ambiguous) emptyList() else compoundTailCandidates(lower, limit, touch)
        // An Arabic word typed with its prefix (#1311): the stem completes
        // from the lists and the prefix goes back on. Walked before the whole
        // word for the same reason as the compound tail.
        if (!ambiguous && primaryLanguageId == ArabicClitics.LANGUAGE) arabicPrefixCandidates(lower, limit, merged)
        // And with a pronoun ending (#1311), where Ayaspell can vouch for it.
        if (!ambiguous && primaryLanguageId == ArabicClitics.LANGUAGE) arabicEndingCandidates(lower, merged)
        if (!ambiguous && writesPortuguese()) portugueseCliticCandidates(lower, merged)

        // One fuzzy walk covers completions AND corrections over every trie
        // source. Corrections (edited paths) are admitted in full only when the
        // typed word is unknown, matching the historical gate; pure completions
        // (edits == 0) always participate, and a known word keeps its nearest
        // slips ([knownWordSlips]).
        val walked = rankedFor(lower, limit, touch, keys)
        // The keys as pressed, with only accents left off, spelling a listed
        // word: `chale` is chalé, `caminhao` caminhão (#215). That word is
        // what was typed as much as a known word is, and autocorrect already
        // lets no edited reading rival it (#200), so the strip treats it as
        // known too: edits and splits stay behind it. Ranked on frequency
        // alone, a pt_BR list's commoner `chave` (a far slip) and `caminho` (a
        // dropped letter) led, and `chulé` fell off the strip altogether.
        val accented = if (known || ambiguous) null else accentedSpelling(lower, walked)
        val spelled = known || accented != null
        // The letters typed with an accent put back, where that spells another
        // listed word: `e` is also *é*, `so` *só*, `pe` *pé* (#215). It stands
        // beside the word typed on the strip ([accentTwinBeside]).
        // A word that is no word already leads with its accents back
        // ([accentedSpelling]); this is for the one typed right.
        // Nor a spelling that only lacks the apostrophe offered below: the
        // Italian list keeps the slip `cè`, and beside `ce` it took the place
        // of *c'è*.
        val apostrophe = if (ambiguous) null else apostropheReading(lower)
        val accentTwin = if (known && !ambiguous && primaryLanguageId != VietnameseForms.LANGUAGE) {
            accentTwinOf(lower, walked)?.takeUnless { twin ->
                apostrophe != null && apostrophe.spelling.length > twin.length &&
                    apostrophe.spelling.filter(Char::isLetter).equals(twin, ignoreCase = true)
            }
        } else {
            null
        }
        // A compound some source vouches for whole, before the walk's words
        // go in: the clitic and prefix forms above.
        val foundedCompounds = if (tails.isEmpty()) emptyList() else merged.keys.toList()
        for (c in walked) {
            if (c.edits > 0 && spelled) continue
            if (contractionStub(c.word, lower)) continue
            merged.merge(c.word, c.score - foreignShapeDamp(c, lower), ::maxOf)
        }
        if (tails.isNotEmpty()) mergeCompoundTails(lower, tails, foundedCompounds, walked, merged)
        if (accented != null) merged.merge(accented.first, accented.second, ::maxOf)
        // What a Vietnamese syllable could be with more marks on it (#1593):
        // the walk has no place for the rarer ones, and does not read a letter
        // with one mark as the same letter with two.
        val toneForms = if (!ambiguous && primaryLanguageId == VietnameseForms.LANGUAGE) {
            val forms = HashMap<String, Double>()
            for ((form, score) in VietnameseForms.of(lower, walkSources())) {
                forms.merge(inToneStyle(form, lower), score, ::maxOf)
            }
            forms
        } else {
            emptyMap()
        }
        for ((word, score) in toneForms) merged.merge(word, score, ::maxOf)
        val formsLead = toneFormsFirst && lower.length >= 2 && toneForms.isNotEmpty()
        val isForm = { word: String -> word.lowercase() in toneForms }
        // A word the lists spell only in capitals, typed in small letters, is
        // more likely the start of a longer word than the acronym: Polish
        // `si` is się far oftener than SI, `ce` celu than CE. It stays on the
        // strip, behind the completions it used to block.
        if (known && composing.none(Char::isUpperCase) && lower.length >= 2) {
            val shape = listSpelling(lower)
            if (shape != null && shape.length == lower.length && shape.all { !it.isLetter() || it.isUpperCase() }) {
                merged.computeIfPresent(lower) { _, score -> score - ACRONYM_TYPED_SMALL }
            }
        }
        val slips = when {
            known -> knownWordSlips(lower, walked, merged, touch, previous = previousWord, previous2 = previousWord2)
            accented != null -> knownWordSlips(
                lower, walked, merged, touch, accented.second, previous = previousWord, previous2 = previousWord2,
            )
            else -> emptySet()
        }
        // A word typed without its apostrophe — "thats" for that's, "cest"
        // for c'est — reads as the spelling that has one. The lists cannot
        // offer it themselves: they were tokenised at the apostrophe, so they
        // hold the fused misspelling as a word and the real spelling hardly
        // at all (#215, #240).
        var recased: String? = null
        if (!ambiguous) {
            apostrophe?.let {
                merged.merge(it.spelling, it.score, ::maxOf)
                it.typedScore?.let { lifted -> merged.merge(lower, lifted, ::maxOf) }
                if (it.shadowed && it.spelling.equals(lower, ignoreCase = true)) recased = it.spelling
            }
            // The same for a compound typed without its hyphen: "чтото" is
            // *что-то*, "wellpaid" is *well-paid*.
            hyphenReading(lower)?.let { (spelling, score) -> merged.merge(spelling, score, ::maxOf) }
            // Hunspell's spellings, for a word it does not accept and no list
            // leads to: a misspelt compound has nothing else to offer it.
            if (!spelled && spellSuggestions) spellCandidates(composing, lower, merged)
        }
        // The prefix sources read the buffer literally, so they sit out an
        // ambiguous decode: `adg` is not the start of anybody's name, and
        // completing it would be answering about characters the user never
        // chose. (Reaching contacts and app names through the key sets wants
        // the walk, not a prefix probe — they are not walk sources yet.)
        if (!ambiguous) {
            for (s in contacts.complete(lower, limit)) {
                merged.merge(s.word, flatScore(s.frequency, CONTACT_WEIGHT), ::maxOf)
            }
            // Whole contact emails complete from their local part; short prefixes
            // are ignored so a couple of letters don't dump the address book.
            if (lower.length >= CONTACT_EMAIL_MIN_PREFIX || '@' in lower) {
                for (email in contactEmails.complete(lower, limit)) {
                    merged.merge(email, flatScore(1, CONTACT_EMAIL_WEIGHT), ::maxOf)
                }
            }
            for (s in apps.complete(lower, limit)) {
                merged.merge(s.word, flatScore(s.frequency, APP_WEIGHT), ::maxOf)
            }
            if (lower.length >= PASSAGE_MIN_PREFIX) {
                for (s in passages.complete(lower, limit)) {
                    merged.merge(s.word, flatScore(s.frequency, PASSAGE_WEIGHT), ::maxOf)
                }
            }
            // Offered only while their own switch is on (#413), apart from
            // "Add missing spaces", which decides what space does. The join
            // the other way round is a different candidate that stays.
            if (!spelled && stripSplits) {
                for (split in splitCandidates(lower, touch)) {
                    // A letter tapped only half low reaches the strip on a
                    // pair the keyboard knows, the one it could be asked about.
                    if (split.dropped && !split.leaned && !knownPhrase(split.left, split.right)) continue
                    if (scrapSplit(split)) continue
                    merged.merge(split.text, split.score, ::maxOf)
                }
            }
            // A whole Klingon word: its likeliest endings, below the list's own
            // words for it and in the case it was typed (see [KlingonSuffixes]).
            if (known && primaryLanguageId == KlingonSuffixes.LANGUAGE) {
                val root = rankedDictionaryScore(lower)
                if (root.isFinite()) {
                    KlingonSuffixes.offers(composing, KLINGON_SUFFIX_OFFERS) { inDictionaries(WordKey.of(it)) }
                        .forEachIndexed { i, word ->
                            merged.merge(word, root - KLINGON_SUFFIX_DAMP - i * KLINGON_SUFFIX_STEP, ::maxOf)
                        }
                }
            }
        }

        // The context model, in score space: every candidate it knows moves
        // by its preference over the engine's current leader, [LM_BLEND]
        // engine nats per nat and at most [LM_BLEND_CAP], so a "by" the keys
        // explain as well as "buy" gives way after "want to" while a
        // far-fetched word the model likes cannot climb over the keys'
        // evidence. Silent when the leader is a word the model does not know.
        // Measured against the rank-unit term the reranker could carry
        // instead, this won on every typing profile (rerank.rs, LM_BLEND).
        if (!ambiguous) blendContextModel(merged, touch)

        // Context re-rank: a candidate the user has typed after [previousWord]
        // before (or that the seed pairs know as a follower) gets a bounded
        // log-space boost. Completions historically ignored context entirely;
        // this is one map hit per candidate on the async path.
        val prev = previousWord?.lowered()
        if (prev != null) {
            val prev2 = previousWord2?.lowered()
            for (entry in merged.entries) {
                val candidate = entry.key.lowercase()
                val count = contextCount(prev, prev2, candidate)
                val boost = when {
                    count > 0 -> contextBoost(count)
                    englishSources && seedBigrams.follows(prev, candidate) -> SEED_CONTEXT_BOOST
                    else -> 0.0
                }
                if (boost > 0.0) entry.setValue(entry.value + boost)
            }
        }

        // The user's own use of a word the lists hold. The walk takes the
        // better of a word's list score and its learned score, so a listed
        // word gained nothing from being typed until its count outgrew the
        // list's: `Mary` typed thirty times still trailed `Me, My, Man` at
        // `M`. Each use now lifts it a little, bounded like the other boosts.
        if (!ambiguous) {
            val listed = HashSet<String>()
            for (c in walked) if (c.dictScore.isFinite()) listed.add(c.word)
            for (entry in merged.entries) {
                if (entry.key !in listed) continue
                val uses = maxOf(
                    userLexicon.frequencyOf(entry.key),
                    toneTwin(entry.key)?.let(userLexicon::frequencyOf) ?: 0,
                )
                if (uses > 0) entry.setValue(entry.value + minOf(HABIT_BETA * ln(1.0 + uses), MAX_HABIT_BOOST))
            }
        }

        // Words recently typed in this very app get a small recency edge.
        if (contextWords.isNotEmpty()) {
            for (entry in merged.entries) {
                if (entry.key.lowercase() in contextWords) {
                    entry.setValue(entry.value + APP_RECENCY_BOOST)
                }
            }
        }

        // Register prior: chat-speak rises in messaging fields, sinks in
        // formal ones. Bounded like every other boost — it re-ranks, never
        // hides; "lol" still surfaces in an email if nothing else matches.
        if (register != Register.NEUTRAL) {
            val shift = if (register == Register.CASUAL) {
                CASUAL_INFORMAL_BOOST
            } else {
                -FORMAL_INFORMAL_DAMP
            }
            for (entry in merged.entries) {
                if (entry.key.lowercase() in RegisterVocabulary.informal) {
                    entry.setValue(entry.value + shift)
                }
            }
        }

        // The words predicted before any letter was typed, while the letters
        // still lead to them; after every boost, so their place is fixed.
        if (!ambiguous) carryFollowers(lower, known, merged, previousWord, previousWord2, previousWord3, phoneticSlots)

        // The user's own say (#99), after every evidence-based boost so it
        // is worth the same wherever the word came from.
        applyRankOffsets(merged)

        // The space writes a lone `i` as `I`, so the small letter is no other
        // word: typed often enough, it outscored the capital and took its
        // place below, and the strip never showed what the space writes (#620).
        recased?.let { shown -> merged.remove(lower)?.let { score -> merged.merge(shown, score, ::maxOf) } }

        // Contact words carry their own capitalization ("Wasi"), so the
        // same word can arrive in two cases; keep the better-scored one.
        // Folded through [WordKey] rather than a bare lowercase: a word list
        // and the platform dictionary can spell the same Bengali word with
        // and without the nukta composed, and those render as one word (#172).
        val byLower = HashMap<String, Pair<String, Double>>()
        for ((word, score) in merged) {
            val key = WordKey.of(inToneStyle(word, lower))
            val current = byLower[key]
            if (current == null || score > current.second) byLower[key] = word to score
        }
        val sorted = byLower.values
            .sortedWith(
                // Deterministic: score, then word — HashMap iteration order
                // must never decide a tie.
                compareByDescending<Pair<String, Double>> { it.second }.thenBy { it.first }
            )
        val ranked = (if (formsLead) sorted.partition { isForm(it.first) }.let { it.first + it.second } else sorted)
            .asSequence()
            .map { it.first }
            .filterNot(::suppressed)
            .take(maxOf(limit, RERANK_POOL))
            .toList()
        // The likeliest word the letters typed so far simply begin, for
        // [completionStaysShown]: read off the walk, so a completion that
        // also puts an accent back counts, and a carried follower does too.
        val completion = if (spelled || ambiguous) {
            null
        } else {
            val begun = HashSet<String>()
            for (c in walked) if (c.edits == 0 && c.completedChars > 0) begun.add(c.word.lowercase())
            val typedKey = WordKey.of(lower)
            sorted.firstOrNull { (word, _) ->
                (word.lowercase() in begun || WordKey.of(word).let { it.length > typedKey.length && it.startsWith(typedKey) }) &&
                    ' ' !in word && !suppressed(word)
            }?.first
        }

        // Optional model pass over the head of the list; null keeps our order.
        val reordered = if (allowRerank && reranker !== CandidateReranker.NONE) {
            val pool = ranked.take(RERANK_POOL)
            reranker.rerank(
                RerankContext(composing, previousWord, recentWords, previousWord2, previousWord3), pool,
            )
                ?.filter { it in pool }
                ?.let { it + ranked.filterNot(it::contains) }
        } else {
            null
        }

        val typedWord = accented?.first?.lowercase() ?: lower
        val slipped = slipKeepsItsPlace(
            reordered ?: ranked, sorted.map { it.first }, typedWord, slips, minOf(limit, phoneticSlots),
        )
        val order = completionStaysShown(
            slipsStayBelow(slipped, typedWord, slips, limit, phoneticSlots),
            completion,
            phoneticSlots,
        ).let { list ->
            // Again after the model's pass, which may have moved them.
            if (formsLead) list.partition(isForm).let { it.first + it.second } else list
        }.let { emailsAfterWords(it, lower) }
            .let { accentTwinBeside(it, lower, accentTwin, minOf(limit, phoneticSlots)) }
        if (caseExact) {
            // Expanded before the slice: one key can be two words here, and a
            // key whose spellings all disagree with what was typed is none.
            return order.asSequence()
                .flatMap { if (it.contains('@')) sequenceOf(it) else caseExactForms(it, composing).asSequence() }
                .distinct()
                .take(limit)
                .toList()
        }
        val latin = order
            .take(limit)
            // Emails are stored verbatim; case-matching the typed prefix would
            // corrupt the address ("John" -> "John.doe@..."). Commit as stored.
            // Everything else is written the way the user writes it, then
            // re-cased to follow what they have typed so far — the typed
            // pattern still wins, so a deliberate "BOSTON" is not undone.
            .map { if (it.contains('@')) it else matchCase(composing, displayForm(it, lower)) }
            // A capital typed in the word itself is the word's case; with
            // none, the word before says which of the user's spellings it is.
            .let { if (composing == lower) spelledInContext(it, previousWord, limit) else it }
        if (ambiguous) return latin
        return withPhoneticSecondaries(latin, composing, previousWord, previousWord2, limit, phoneticSlots)
    }

    /**
     * [latin], a Latin layout's strip, with the readings of
     * [phoneticSecondaries] joined in: what [composing] spells in each such
     * language's script, placed by how the word reads ([readScript], the
     * check that tells Banglish from English on Avro, asked the other way).
     *
     *  - English alone knows it (`because`): nothing joins.
     *  - Only the language's list or spelling map knows it: its readings come
     *    straight after the head, best first.
     *  - Both know it (`to`, तो), or neither does and English has no word
     *    starting with it: the best reading sits on the last visible chip, as
     *    the Latin word does on Avro's mixed strip.
     *
     * The head never moves. On a Latin layout it is what the space bar and
     * autocorrect work from, and a space keeps writing Latin letters here
     * whatever the strip offers; a reading goes in with a tap.
     */
    private fun withPhoneticSecondaries(
        latin: List<String>,
        composing: String,
        previousWord: String?,
        previousWord2: String?,
        limit: Int,
        slots: Int,
    ): List<String> {
        val languages = phoneticSecondaries
        if (languages.isEmpty() || composing.length < PHONETIC_SECONDARY_MIN_LENGTH) return latin
        // A romanization is letters, and a capital past the first is a
        // scheme's notation nobody types on an English keyboard. The first is
        // the sentence's, not Avro's T or D.
        if (!composing.all { it in 'a'..'z' || it in 'A'..'Z' }) return latin
        if (composing.drop(1).any { it.isUpperCase() }) return latin
        val roman = composing.lowercase()
        val leading = ArrayList<String>()
        val trailing = ArrayList<String>()
        for (id in languages) {
            val backend = phoneticBackend(id) ?: continue
            val verdict = readScript(backend, roman, previousWord)
            if (verdict.script == PhoneticScript.LATIN && !verdict.contested) continue
            val readings = phoneticSuggestions(backend, roman, PHONETIC_SECONDARY_READINGS, previousWord, previousWord2)
            if (readings.isEmpty()) continue
            val known = backend.spellings.contains(roman) || readings.any { knownPhoneticWord(backend, it) }
            when {
                // Uncontested: English does not know it. A collision leans
                // native on a phonetic layout, which was chosen to write the
                // language; this one was chosen to write English.
                verdict.script == PhoneticScript.NATIVE && !verdict.contested && known -> leading.addAll(readings)
                // Nobody knows it, and English could still be on its way to a
                // word: every prefix of `because` would offer its reading.
                !known && dictionary.complete(roman, 1).isNotEmpty() -> Unit
                else -> trailing.add(readings.first())
            }
        }
        if (leading.isEmpty() && trailing.isEmpty()) return latin
        val joined = (latin.take(1) + leading + latin.drop(1)).distinct()
        if (trailing.isEmpty()) return joined.take(limit)
        val rest = joined.filterNot(trailing::contains)
        val at = (slots - 1).coerceIn(1, maxOf(1, limit - 1)).coerceAtMost(rest.size)
        return (rest.subList(0, at) + trailing + rest.subList(at, rest.size)).distinct().take(limit)
    }

    /**
     * A known word's nearest slips, on the strip below it (#979).
     *
     * A word typed in full that some list holds used to close the strip to
     * corrections outright: `is` never showed `us`, one key over, however
     * common `us` is. That is the wrong trade on a big list. A 210,000-word
     * Arabic download holds so many spellings that a one-letter slip is a word
     * more often than not, so the word meant, in a secondary language's list or
     * the primary's, never got a slot.
     *
     * So up to [KNOWN_WORD_SLIPS] one-edit words come back, best first, each at
     * its own score but never above [KNOWN_WORD_SLIP_GAP] under the word typed.
     * Only the strip changes. Autocorrect still leaves a known word alone.
     * [typedScore] is the word the keys spell: [lower] itself, or its
     * accented spelling when only that is listed (#215).
     *
     * A rare word the lists hold, `tnr` on the Full English download, is
     * outscored by its own neighbours' completions: the walk's top ranks fill
     * with `try`, `three` and `through`, and neither the word nor any plain
     * one-edit word makes them. Its score is then read from the lists
     * directly and its one-edit words from the tries ([OneEditWords]), so
     * the strip still offers the slip it was most likely typed for instead
     * of the typed word alone. The walk's own slips come first, and the
     * tries are read only when it has fewer than [KNOWN_WORD_SLIPS] and was
     * cut short, so an ordinary word pays nothing more per keystroke.
     */
    private fun knownWordSlips(
        lower: String,
        walked: List<FuzzyBeamSearch.ScoredCandidate>,
        merged: HashMap<String, Double>,
        touch: List<TouchPoint?>?,
        typedScore: Double? = null,
        previous: String? = null,
        previous2: String? = null,
    ): Set<String> {
        val typed = typedScore
            ?: walked.firstOrNull { it.edits == 0 && it.completedChars == 0 && it.word.lowercase() == lower }?.score
            ?: listedScore(lower)?.also { merged.merge(lower, it, ::maxOf) }
            ?: return emptySet()
        val ceiling = typed - KNOWN_WORD_SLIP_GAP
        val prev = previous?.lowered()?.takeIf { it.isNotEmpty() }
        val prev2 = previous2?.lowered()?.takeIf { it.isNotEmpty() }
        // With a word before it, more one-edit words stand for the two places
        // than fit in them, and the sentence picks (see [slipContext]).
        val fromWalk = slipsOf(lower, walked)
            .take(if (prev != null) KNOWN_WORD_SLIP_POOL else KNOWN_WORD_SLIPS)
            .map { it.word to it.score }
            .toList()
        // A walk that came back short of [WALK_K] ran out of words rather than
        // room, so it already holds every one-edit word there is. Cut short,
        // the tries are read too: for want of two slips, or for a word the
        // walk had no room for that the sentence may be asking for.
        val pool = if (walked.size < WALK_K || (prev == null && fromWalk.size >= KNOWN_WORD_SLIPS)) {
            fromWalk
        } else {
            fromWalk + directSlips(lower, touch, fromWalk.map { it.first })
        }
        val slips = byContext(pool, prev, prev2).take(KNOWN_WORD_SLIPS)
        // A step under the ceiling per place, so two slips that both reach it
        // keep their order rather than falling back to the alphabet's.
        slips.forEachIndexed { i, (word, score) ->
            merged.merge(word, minOf(score, ceiling - i * KNOWN_WORD_SLIP_STEP), ::maxOf)
        }
        return slips.mapTo(HashSet()) { it.first.lowercase() }
    }

    /**
     * [pool], a known word's one-edit words best first, reordered by what the
     * words before say of each (#979): the class of slip where one key
     * stands for its neighbour between two common words, `is` for `us`,
     * `in` for `on`. The walk ranks them on frequency and key distance
     * alone, so after "tell" the slips of `is` were `it` and `in`, and `us`
     * never got a place; the sentence is what tells them apart. Each word's
     * score is lifted by the same bounded [contextBoost] the strip gives
     * every candidate, then sorted; with no evidence for any of them the
     * walk's order stands as it was.
     */
    private fun byContext(
        pool: List<Pair<String, Double>>,
        prev: String?,
        prev2: String?,
    ): List<Pair<String, Double>> {
        if (prev == null || pool.size < 2) return pool
        val lifts = pool.map { (word, _) -> slipContext(prev, prev2, word.lowercase()) }
        if (lifts.all { it == 0.0 }) return pool
        return pool.indices.sortedByDescending { pool[it].second + lifts[it] }.map { pool[it] }
    }

    /** The context lift [suggest] gives [candidate] after [prev] and [prev2]; see [byContext]. */
    private fun slipContext(prev: String, prev2: String?, candidate: String): Double {
        val count = contextCount(prev, prev2, candidate)
        return when {
            count > 0 -> contextBoost(count)
            englishSources && seedBigrams.follows(prev, candidate) -> SEED_CONTEXT_BOOST
            else -> 0.0
        }
    }

    /**
     * [lower]'s best score in any walk source, the user's own tier included,
     * on the walk's scale before taps are priced; null when none holds it.
     */
    private fun listedScore(lower: String): Double? {
        var best = Double.NEGATIVE_INFINITY
        for (src in walkSources()) {
            val walker = src.walker
            var node = walker.root
            for (ch in lower) {
                node = walker.child(node, ch)
                if (node < 0) break
            }
            if (node >= 0 && walker.isWord(node)) {
                best = maxOf(best, src.rankScore(walker.frequency(node)))
            }
        }
        return best.takeIf { it.isFinite() }
    }

    /**
     * [lower]'s one-edit words read off the tries ([OneEditWords]), best
     * first, less [have] and what [slipsOf] would leave out: the word itself,
     * its hyphenated spelling and anything the user has hidden.
     */
    private fun directSlips(
        lower: String,
        touch: List<TouchPoint?>?,
        have: List<String>,
    ): List<Pair<String, Double>> {
        val key = WordKey.of(lower)
        val seen = have.mapTo(HashSet()) { WordKey.of(it) }
        return OneEditWords.of(lower, walkSources(), proximity, touchModelField, touch, DIRECT_SLIP_POOL)
            .asSequence()
            .filter { WordKey.of(it.word).let { k -> k != key && k !in seen && !k.startsWith(key) } }
            .filterNot { it.word.replace("-", "").lowercase() == lower }
            .filterNot { suppressed(it.word) || contractionStub(it.word, lower) }
            .map { it.word to it.score }
            .toList()
    }

    /**
     * The listed word [lower]'s keys spell with only accents left off, and its
     * score on the walk's scale; null when there is none (#215).
     *
     * The walk's own reading first. A rare word misses the walk's top ranks
     * once commoner edits fill them, though: `chule` reaches dozens of words
     * a slip or two away before `chulé`, 53 on the pt_BR list's 0 to 255. So
     * the lists are then read directly, as [accentShadowed] reads a stand-in,
     * and the accents are priced as the walk prices them.
     */
    private fun accentedSpelling(
        lower: String,
        walked: List<FuzzyBeamSearch.ScoredCandidate>,
    ): Pair<String, Double>? {
        walked.firstOrNull { it.edits == 0 && it.completedChars == 0 && it.accents > 0 && !suppressed(it.word) }
            ?.let { return it.word to it.score }
        val (word, score) = accentedLookup(lower, ranked = true) ?: return null
        if (word == lower || word.length != lower.length || suppressed(word)) return null
        val accents = word.indices.count { word[it] != lower[it] }
        return word to score - accents * FuzzyBeamSearch.COST_ACCENT
    }

    /**
     * Another listed word [lower]'s letters spell once an accent is put back,
     * for a word typed that is a word itself: Portuguese `e` is *é* as often
     * as it is *e*, `so` is *só*, `pe` *pé* (#215). Null when there is none.
     *
     * The walk's own reading first. A short word's walk fills with the
     * longer words its letters begin, though: `e` starts thousands of them,
     * and AOSP's pt_BR list rates *é* 30 out of 255, so the twin never made
     * the walk's ranks and the strip never showed it. The lists are then read
     * directly, as [accentedSpelling] reads them for a word that is no word.
     */
    private fun accentTwinOf(lower: String, walked: List<FuzzyBeamSearch.ScoredCandidate>): String? {
        // A word of the language in front: with French beside English, `the`
        // typed in English is not offered *thé*.
        val own = languageSources(primaryLanguageId).ifEmpty { walkSources() }
        walked.firstOrNull {
            it.edits == 0 && it.completedChars == 0 && it.accents > 0 &&
                !it.word.equals(lower, ignoreCase = true) && !suppressed(it.word) &&
                dictionaryScore(it.word.lowercase(), own) > Double.NEGATIVE_INFINITY
        }?.let { return it.word }
        val word = accentedLookup(lower, own, ranked = true, other = true)?.first ?: return null
        return word.takeIf { it.length == lower.length && !it.equals(lower, ignoreCase = true) && !suppressed(it) }
    }

    /**
     * [order] with [twin], the word typed with its accents put back (#215),
     * right behind the word typed, the way FUTO's keyboard offers `e` then
     * *é*; in the last slot shown when the word typed is not on the strip.
     * Left where it is when it already stands there or ahead: the Polish
     * *się* outranks the `sie` its list keeps, and stays first.
     */
    private fun accentTwinBeside(order: List<String>, lower: String, twin: String?, visible: Int): List<String> {
        if (twin == null) return order
        val shown = visible.coerceAtLeast(1)
        val at = order.indexOfFirst { it.equals(twin, ignoreCase = true) }
        val typedAt = order.indexOfFirst { it.lowercase() == lower }
        val want = if (typedAt in 0 until shown) typedAt + 1 else shown - 1
        if (at in 0..want) return order
        val word = if (at >= 0) order[at] else twin
        val rest = if (at >= 0) order.filterIndexed { i, _ -> i != at } else order
        val slot = want.coerceAtMost(rest.size)
        return rest.subList(0, slot) + word + rest.subList(slot, rest.size)
    }

    /**
     * [order], cut from [all], with a known word's best slip back on it when
     * the words that start with it filled the list (#979): `mist` starts
     * *mistake*, *mistakes* and *mister*, so neither it nor `most` was among
     * the words kept, and the slip a shorter or commoner word always shows
     * was missing for no reason but that.
     *
     * A slip has to stand behind the word typed ([slipsStayBelow]), so a word
     * typed that missed all [visible] chips goes second, where the strip puts
     * it anyway when the list has no chip for it. That takes three chips.
     */
    private fun slipKeepsItsPlace(
        order: List<String>,
        all: List<String>,
        lower: String,
        slips: Set<String>,
        visible: Int,
    ): List<String> {
        if (slips.isEmpty()) return order
        val placed = if (order.indexOfFirst { it.lowercase() == lower } in 0 until visible) {
            order
        } else {
            val typed = all.firstOrNull { it.lowercase() == lower }
            if (typed == null || visible < TYPED_AND_SLIP_CHIPS) return order
            val rest = order.filterNot { it.lowercase() == lower }
            rest.take(1) + typed + rest.drop(1)
        }
        if (placed.any { it.lowercase() in slips }) return placed
        val slip = all.firstOrNull { it.lowercase() in slips && !suppressed(it) } ?: return placed
        return placed + slip
    }

    /**
     * [order] with [slips] behind the word typed. A slip is on the strip as a
     * second thought, so context may not put it first: after `hello`, the word
     * `words` typed in full stays ahead of `world`, one letter off. The typed
     * letters with an apostrophe put back are no slip: `that's` still leads
     * `thats` (#215).
     *
     * Nor ahead of the words that start with what was typed (#979): a slip
     * waits in the last slot the strip shows, so `is` offers `us` where a
     * glance finds it without it pushing `isn't` or `issue` aside. That is
     * the last of [visible] chips, not of [limit] words asked for: with a
     * swipe for more suggestions on, [limit] is the whole pool the pages read,
     * and the slip went to the end of it, off the strip: a `thr` known as a
     * word showed *three* and *through* on three chips, never *the*.
     *
     * And behind a contraction that stands on those chips, the same letters
     * with the apostrophe put back ([declaredReading]): two slips take two of
     * three chips, which left `its` offering `it` and `is` but not `it's`,
     * and `wed` no `we'd`.
     */
    private fun slipsStayBelow(
        order: List<String>,
        lower: String,
        slips: Set<String>,
        limit: Int,
        visible: Int,
    ): List<String> {
        if (slips.isEmpty()) return order
        val sameLetters = { word: String -> word.filter(Char::isLetterOrDigit).lowercase() == lower }
        val isSlip = { word: String -> word.lowercase() in slips && !sameLetters(word) }
        val moved = order.filter(isSlip)
        if (moved.isEmpty()) return order
        val rest = order.filterNot(isSlip)
        val typedAt = rest.indexOfFirst { it.lowercase() == lower }
        val shown = minOf(limit, visible.coerceAtLeast(1))
        val offerAt = rest.take(shown).indexOfFirst { it.lowercase() != lower && sameLetters(it) }
        val at = maxOf(shown - moved.size, typedAt + 1, offerAt + 1).coerceIn(0, rest.size)
        return rest.subList(0, at) + moved + rest.subList(at, rest.size)
    }

    /**
     * [order] with [completion], the likeliest word the typed letters begin,
     * inside the [visible] chips.
     *
     * Letters that are not yet a word are either the start of one or a typo,
     * and the walk weighs both. Nearly every keystroke of ordinary typing is
     * the first kind, yet a few common words one edit away could fill every
     * chip: `whe` showed *we, he, the* and neither *when* nor *where*,
     * `resched` showed *reached, rescued, reaches* a keystroke after it had
     * offered *reschedule*. The word being typed left the strip while its
     * letters were still going in, which reads as the strip changing its mind.
     * So when no chip holds a word the letters begin, the best one takes the
     * last chip. The first chips, where a correction leads, are not touched,
     * and a strip of one chip is left as ranked.
     */
    private fun completionStaysShown(order: List<String>, completion: String?, visible: Int): List<String> {
        if (completion == null || visible < 2) return order
        val at = order.indexOf(completion)
        if (at in 0 until visible) return order
        val rest = if (at >= 0) order.filterNot { it == completion } else order
        val slot = (visible - 1).coerceAtMost(rest.size)
        return rest.subList(0, slot) + completion + rest.subList(slot, rest.size)
    }

    /**
     * The words one edit from [lower] in [walked], best first, less [lower]
     * itself and anything the user has hidden: what [knownWordSlips] and a
     * glide's [withLeaderSlips] offer beside a word already known.
     */
    private fun slipsOf(
        lower: String,
        walked: List<FuzzyBeamSearch.ScoredCandidate>,
    ): Sequence<FuzzyBeamSearch.ScoredCandidate> {
        val key = WordKey.of(lower)
        return walked.asSequence()
            // A word the letters typed begin is a completion however the walk
            // reached it: Swedish `till` is `til` with a letter added, and as
            // a slip it was held under the rare `til` and pushed to the
            // strip's last chip, behind *tillsammans* and *tillbaka*.
            .filter { it.edits == 1 && it.completedChars == 0 && WordKey.of(it.word).let { k -> k != key && !k.startsWith(key) } }
            // The word with a hyphen in it is not a slip: [hyphenReading] decides that.
            .filterNot { it.word.replace("-", "").lowercase() == lower }
            .filterNot { suppressed(it.word) || contractionStub(it.word, lower) }
    }

    /**
     * The context model's score-space shift on [merged]; see [suggest]. The
     * weight grows with how far the word's [touch] taps landed from their
     * keys: the keys say less, so the sentence says more (`rerank.rs`'s
     * `lm_blend_for`).
     */
    private fun blendContextModel(merged: HashMap<String, Double>, touch: List<TouchPoint?>?) {
        val model = contextModel ?: return
        if (merged.size < 2) return
        // The user's strength at zero: the model has no say here at all, so
        // it is not asked.
        val strength = lmStrength
        if (strength <= 0.0) return
        val cap = LM_BLEND_CAP * strength
        val spread = touchModelField?.let { keys ->
            val distances = touch.orEmpty().mapNotNull { tap -> tap?.let(keys::nearestDistance) }
            if (distances.isEmpty()) null else distances.average()
        }
        val words = merged.keys.toList()
        val leader = words.maxByOrNull { merged.getValue(it) } ?: return
        val scores = model.scores(words.map { it.lowercase() })
        // An unlisted leader is spelled, or the whole blend would sit out every
        // word the model holds only in pieces (#1016). So is anything the shift
        // could lift past the leader: a word further back than the cap can't
        // get there, so spelling it would buy nothing.
        val leading = merged.getValue(leader)
        val unlisted = words.indices
            .filter { scores[it].isNaN() && leading - merged.getValue(words[it]) < cap }
            .sortedByDescending { merged.getValue(words[it]) }
            .take(LM_SPELLED)
        if (unlisted.isNotEmpty()) {
            val spelled = model.scoresSpelled(unlisted.map { words[it].lowercase() })
            unlisted.forEachIndexed { at, i -> scores[i] = spelled[at] }
        }
        val reference = scores[words.indexOf(leader)]
        if (reference.isNaN()) return
        var best = -1
        for (i in scores.indices) {
            if (!scores[i].isNaN() && (best < 0 || scores[i] > scores[best])) best = i
        }
        val adapter = contextAdapter
        if (adapter != null) {
            adapter.disagreement = if (best >= 0 && words[best] != leader) words[best] to leader else null
        }
        val base = LM_BLEND * strength * (adapter?.weightFactor() ?: 1.0)
        val weight = if (spread == null) {
            base
        } else {
            base * (1.0 + LM_BLEND_SLOPE * (spread - LM_BLEND_SPREAD_REF)).coerceIn(LM_BLEND_MIN_FACTOR, LM_BLEND_MAX_FACTOR)
        }
        for (i in words.indices) {
            val lp = scores[i]
            if (lp.isNaN()) continue
            val shift = (weight * (lp - reference)).coerceIn(-cap, cap)
            if (shift != 0.0) merged[words[i]] = merged.getValue(words[i]) + shift
        }
    }

    /** Adds each candidate's [rankOffsets] shift to its score in place. */
    private fun applyRankOffsets(merged: HashMap<String, Double>) {
        if (rankOffsets.isEmpty()) return
        for (entry in merged.entries) {
            val shift = rankOffset(entry.key)
            if (shift != 0.0) entry.setValue(entry.value + shift)
        }
    }

    /**
     * [order] with every contact email behind the best words (Telegram: a
     * contact's address came first wherever a name was typed). A name or a
     * word is far likelier than the address that starts with it, and the
     * first place is what the space bar and autocorrect write, so an address
     * never takes it while a word is there; it sits from the third place on,
     * still in reach. Typing the `@` says it is an address, and then it keeps
     * its own place.
     */
    private fun emailsAfterWords(order: List<String>, typed: String): List<String> {
        if ('@' in typed) return order
        val (emails, words) = order.partition { '@' in it && contactEmails.contains(it.lowercase()) }
        if (emails.isEmpty() || words.isEmpty()) return order
        val head = minOf(CONTACT_EMAIL_FIRST_PLACE, words.size)
        return words.take(head) + emails + words.drop(head)
    }

    /** Log-space score for the flat (non-trie) sources, comparable with the
     * beam's `logWeight + ln(1 + freq)` shape. */
    private fun flatScore(frequency: Int, weight: Int): Double =
        ln(1.0 + frequency.toDouble() * weight)

    /**
     * A distribution over the character most likely to be typed next, given the
     * word-so-far [prefix]. Each edge leaving [prefix]'s node scores the
     * frequency of the best word under it (the stored maxSubtree), so a letter
     * weighs what its likeliest word does, not the sum of every word it leads
     * to; the personal lexicon counts extra so learned habits bias the
     * keyboard. Values are normalised to 0..1 with the top letter at 1.0.
     * Empty when the prefix is blank or completes to nothing.
     *
     * Deliberately cheap and approximate — one descent and one edge read per
     * source, no completion walk — because it runs every keystroke and feeds
     * smart key-hit detection, which only nudges boundary taps.
     */
    fun nextLetterWeights(prefix: String): Map<Char, Float> {
        if (prefix.isEmpty()) return emptyMap()
        val lower = prefix.lowered()
        val tally = HashMap<Char, Double>()
        val buf = ChildBuffer()
        fun fold(weight: Double, walkers: List<TrieWalker>) {
            for (walker in walkers) {
                var node = walker.root
                var found = true
                for (i in 0 until lower.length) {
                    node = walker.child(node, lower[i])
                    if (node < 0) {
                        found = false
                        break
                    }
                }
                if (!found) continue
                val count = walker.childrenInto(node, buf)
                for (i in 0 until count) {
                    val ch = buf.labels[i].lowercaseChar()
                    if (!ch.isLetter()) continue
                    val childNode = buf.nodes[i]
                    val freq = walker.maxSubtree(childNode)
                    if (freq > 0) {
                        tally.merge(ch, freq.toDouble() * weight, Double::plus)
                    }
                }
            }
        }
        val scales = sourceScales()
        fold(scales.active, activeDictionary.walkers())
        fold(USER_WORD_WEIGHT.toDouble(), userLexicon.walkers())
        fold(USER_WORD_WEIGHT.toDouble(), systemDictionary.walkers())
        fold(scales.custom, customDictionary.walkers())
        val max = tally.values.maxOrNull() ?: return emptyMap()
        if (max <= 0.0) return emptyMap()
        return tally.mapValues { (it.value / max).toFloat() }
    }

    /**
     * The words that float over the keys: discussion #102's octopus, the
     * BlackBerry Z10's "In-Letter" prediction.
     *
     * Every word is hung off *the key you would press next to reach it*, so
     * flicking up on that key is the same gesture as pressing it, only
     * finished. That one rule covers all three kinds — a completion of what is
     * typed, a correction of it, and, on an empty buffer, a prediction of the
     * whole next word over its first letter — because all three are "the first
     * place this word stops agreeing with the buffer" (see [assignOctopus]).
     *
     * Deliberately *not* a branch inside [suggest]. It is off by default, and
     * folding it in would charge every user for it and put dense mode's
     * fan-out under `suggest`'s latency ceiling. Sparse mode is close to free
     * anyway: called right after [suggest] with the same `touch` and `keys`, it
     * reads the memoised ranked walk rather than repeating it.
     *
     * @param composing the word currently being typed (may be empty)
     * @param previousWord last committed word, for the empty-buffer case
     * @param previousWord2 the word before it, for trigram context
     * @param keys which letters each keystroke could have meant, on a board
     *        that puts several on a key
     * @param limit how many words may float at once — the density setting, 3
     *        for a Z10-sparse board and up to one per key
     * @param kinds which of [OctopusKind] the user allows on the keys
     * @param dense whether to fan the tries for keys the ranked candidates
     *        left empty
     * @param pool the strip's own final words, best first — the candidates
     *        this hangs off keys before it considers any of its own
     * @param keyOf code point to the anchor code point of the key that types
     *        it, or -1 when this board cannot type it in one press
     * @param perKey how many words one key may carry, stacked (#136)
     */
    fun octopusWords(
        composing: String,
        previousWord: String?,
        previousWord2: String? = null,
        keys: KeySets? = null,
        limit: Int = 4,
        kinds: Set<OctopusKind> = OctopusKind.entries.toSet(),
        dense: Boolean = false,
        pool: List<String> = emptyList(),
        keyOf: (Int) -> Int,
        perKey: Int = 1,
    ): List<OctopusWord> {
        if (limit <= 0 || kinds.isEmpty()) return emptyList()
        // No floor. The scores here are places in a list the engine has already
        // ranked, so a floor on them is a cap on the place: it stopped at the
        // ninth word, and a board whose first nine wanted the same few keys, or
        // were corrections, went bare while good words sat tenth and after.
        // [limit] and the length of the list are what keep a board quiet.
        val spread = Double.POSITIVE_INFINITY

        if (composing.isEmpty()) {
            if (OctopusKind.NEXT_WORD !in kinds) return emptyList()
            val words = pool.ifEmpty { nextWords(previousWord, previousWord2, limit * 2) }
            return assignOctopus(
                "", ranked(words, OctopusKind.NEXT_WORD), keys, keyOf, limit, spread, perKey,
            )
        }

        val lower = composing.lowered()
        // The strip's own words first, in the strip's own order. They are the
        // answer the whole engine worked out — the fuzzy walk plus every
        // context boost, the personal ranks, contacts and app names, and the
        // reranker — and the walk alone is only its raw first half. Ranking the
        // keys off that half was the bug: the board disagreed with the strip
        // beside it, and the strip was the one that was right.
        // With several letters to a key the buffer is anchor letters, so the
        // keys say how much of a word is typed. The readings as long as the
        // keys come out first: they have no next key, there are many of them,
        // and their places counted against the words that do have one (#1572).
        val ambiguous = keys?.isAmbiguous == true
        val offered = if (ambiguous) {
            pool.filter { octopusDivergence(composing, it, keys) < it.length }
        } else {
            pool
        }
        val candidates = ArrayList<OctopusCandidate>()
        for ((place, word) in offered.withIndex()) {
            // A word that carries on from the buffer is a completion; one that
            // does not is the engine offering a fix. Compared with the anchor
            // letters, every word on such a board read as a fix: only the first
            // five could float, and none with corrections off.
            val continues = if (ambiguous) {
                octopusDivergence(composing, word, keys) >= composing.length
            } else {
                word.lowercase().startsWith(lower)
            }
            val kind = if (continues) {
                OctopusKind.COMPLETION
            } else {
                OctopusKind.CORRECTION
            }
            if (kind !in kinds) continue
            // A completion is worth floating however far down the list it sits:
            // it genuinely does carry on from what has been typed, and the key
            // it lands on is a key nothing better wanted. A correction is not.
            // It is the engine's guess at what was *meant*, and its twentieth
            // guess is noise — that is where "cop" came from beside four good
            // completions of "comp". So corrections only float from the head of
            // the list, the part the strip itself would have shown.
            if (kind == OctopusKind.CORRECTION && place >= OCTOPUS_CORRECTION_DEPTH) continue
            candidates.add(OctopusCandidate(word, -place * OCTOPUS_STRIP_STEP, kind))
        }
        // Nothing else is added. The raw walk was tried here, to fill the keys
        // the strip's words left bare, and it is what made the feature feel
        // useless: beside "help" and "held" it hung "helen", "helicopter" and
        // "helmet" on the free keys, and for "comp" it offered "cop" — a
        // correction — next to four good completions. Those are words the
        // ranking had already decided against.
        //
        // So the board goes quiet instead. The density is a cap on how many
        // words may float, never a quota to be met: three good words and room
        // for six means three words. The way to fill more keys is to look
        // further down the *same* ranked list, which is what the caller does by
        // asking [suggest] for a deeper one — every word in it has been through
        // the whole engine. Dense mode is the one exception, and it is asking
        // for the board to be filled in so many words.
        if (dense && OctopusKind.COMPLETION in kinds && lower.length >= OCTOPUS_MIN_PREFIX) {
            if (ambiguous) {
                // Fanned from what the keys most likely spell, since the anchor
                // letters are seldom the start of any word.
                candidates.filter { it.kind == OctopusKind.COMPLETION }
                    .mapTo(LinkedHashSet()) { it.word.take(lower.length).lowercase() }
                    .take(OCTOPUS_AMBIGUOUS_HEADS)
                    .forEach { head -> candidates.addAll(octopusFan(head, candidates)) }
            } else {
                candidates.addAll(octopusFan(lower, candidates))
            }
        }
        if (candidates.isEmpty()) return emptyList()
        return assignOctopus(composing, candidates, keys, keyOf, limit, spread, perKey)
            // Written the way the user writes it, then re-cased to follow what
            // they have typed — the same treatment the strip gives, so the word
            // drawn over the key is character-for-character the word that will
            // be committed and the two-tone split lands on the right glyph.
            .map { it.copy(word = matchCase(composing, displayForm(it.word))) }
    }

    /** An order-ranked list as scored candidates. */
    private fun ranked(words: List<String>, kind: OctopusKind): List<OctopusCandidate> =
        words.mapIndexed { place, word ->
            OctopusCandidate(word, -place * OCTOPUS_STRIP_STEP, kind)
        }

    /**
     * Dense mode's filler: the best word under every key that could extend
     * [lower], scored below everything [ranked] already claimed so the words
     * the engine really ranked keep their own keys and the fan only fills what
     * is left.
     */
    private fun octopusFan(
        lower: String,
        ranked: List<OctopusCandidate>,
    ): List<OctopusCandidate> {
        val best = HashMap<String, Double>()
        for (source in walkSources()) {
            for ((_, found) in octopusTrieFan(source.walker, lower)) {
                if (suppressed(found.word) || contractionStub(found.word, lower)) continue
                // The beam's own shape, so a filler word from the personal
                // lexicon outranks a rarer one from the bundled list for the
                // same reason it would in a walk.
                val score = source.rankScore(found.frequency)
                best.merge(found.word, score, ::maxOf)
            }
        }
        if (best.isEmpty()) return emptyList()
        val claimed = ranked.mapTo(HashSet()) { it.word.lowercase() }
        val ceiling = (ranked.minOfOrNull { it.score } ?: 0.0) - OCTOPUS_DENSE_GAP
        return best.entries
            .filterNot { it.key.lowercase() in claimed }
            .sortedWith(compareByDescending<Map.Entry<String, Double>> { it.value }.thenBy { it.key })
            .mapIndexed { place, entry ->
                OctopusCandidate(
                    entry.key, ceiling - place * OCTOPUS_DENSE_STEP, OctopusKind.COMPLETION,
                )
            }
    }

    /**
     * The inverse of a split: the previous word and the word being composed
     * concatenate into something more plausible than the parts — "some" +
     * "thing" -> "something". Chip-only (never an autocorrect: it rewrites
     * text already committed to the field) and deliberately conservative:
     * the joined word must be reasonably common and beat the rarer part by a
     * clear margin, so "a" + "nd" doesn't offer "and" on every stumble.
     * An ending left off before the space has rules of its own: `s` below,
     * and the rest of English's in [endingLeftOff] once nothing else joins,
     * or German's when German is being typed.
     */
    fun joinCandidate(previousWord: String?, composing: String): String? {
        val prev = previousWord?.lowered() ?: return null
        if (WordContext.isSentinel(prev)) return null
        val lower = composing.lowered()
        if (prev.isEmpty()) return null
        if (!prev.all(WordContext::isWordChar) || !lower.all(WordContext::isWordChar)) return null
        val joined = prev + lower
        if (joined.length > JOIN_MAX_LENGTH || suppressed(joined)) return null
        fun freqOf(word: String) = maxOf(
            dictionaryFrequencyOf(word),
            weighted(userLexicon.frequencyOf(word), USER_WORD_WEIGHT),
        )
        // A lone "s" after a word is that word's plural left off before the
        // space: "capital s" offers "capitals" (#679). No margin over the
        // parts, since "s" is no word to weigh against; the plural only has to
        // be one the lists or the user know, and so does the word it is of.
        if (lower == PLURAL_SUFFIX) {
            return joined.takeIf { prev.length >= 2 && freqOf(prev) > 0 && freqOf(joined) > 0 }
        }
        if (lower.length < 2) return endingLeftOff(prev, composing)
        val joinedFreq = freqOf(joined)
        val rarerPart = minOf(freqOf(prev), freqOf(lower))
        if (joinedFreq >= JOIN_MIN_FREQ && joinedFreq * JOIN_CONFIDENCE > rarerPart) return joined
        return bridgedJoin(prev, lower, ::freqOf) ?: endingLeftOff(prev, composing)
    }

    /**
     * [prev] with [composing] back on it, when that is an English ending left
     * off before the space: the `d` of *loved*, the `ed` of *walked*, the
     * `es` of *boxes*, the `ing` of *running*, the `ly` of *happily*, the
     * `ness` of *happiness* ([Inflections.withEnding], #679). Most of them can
     * change the end of [prev]. With German the one language being typed, a
     * German one instead: the `heit` of *Freiheit*, the `ung` of *Zeitung*
     * ([GermanEndings]). Null for anything else.
     *
     * Only where English is the one language being typed. `es` is among the
     * commonest words of Spanish and German, `ed` is Italian for *and*, and
     * Catalan writes its elided `d`. Never for a capital, which is a word's
     * own ("Ed", "D"), nor for an `ed` the user added or has as a contact.
     *
     * Each list is read by its own counts: the weights that put lists on one
     * scale leave most of a full list at 1.
     */
    private fun endingLeftOff(prev: String, composing: String): String? {
        val joined = when {
            composing in Inflections.JOINED_ENDINGS && englishEndingsJoin(composing) ->
                Inflections.withEnding(prev, composing, activeDictionary::frequencyOf)
                    ?: Inflections.withEnding(prev, composing, customDictionary::frequencyOf)
            // German keeps its nouns' capitals, which the lists key in small letters.
            composing in GermanEndings.ENDINGS && germanEndingsJoin(composing) ->
                (
                    GermanEndings.withEnding(prev, composing, activeDictionary::frequencyOf)
                        ?: GermanEndings.withEnding(prev, composing, customDictionary::frequencyOf)
                    )?.let(::displayOf)
            else -> null
        }
        return joined?.takeUnless { it.length > JOIN_MAX_LENGTH || suppressed(it.lowercase()) }
    }

    /**
     * Whether [rest], letters that stand right after the caret, finish [pick]
     * as one word: `regular` in front of `ly` (#679). The two have to spell a
     * word of the lists' or of the user's own, and [rest] has to be an ending
     * no one writes by itself, so `in` in front of `to` stays two words.
     *
     * English alone, as for [endingLeftOff]. Whether a word's last letters
     * are a word too cannot be read off a list: the bundled one leaves out
     * most rare words (*rapist*, after `the`), and a full one counts nearly
     * any letters a few times.
     */
    fun finishesWord(pick: String, rest: String): Boolean {
        val head = pick.lowered()
        val ending = rest.lowered()
        val english = ending in Inflections.WRITTEN_ENDINGS && englishEndingsJoin(ending)
        if (!english && !(ending in GermanEndings.ENDINGS && germanEndingsJoin(ending))) return false
        val word = head + ending
        if (head.length < 2 || word.length > JOIN_MAX_LENGTH || !head.all(WordContext::isWordChar)) return false
        if (suppressed(word)) return false
        return userLexicon.isAddedByHand(word) || systemDictionary.contains(word) ||
            Inflections.holdsBeside(head, word, activeDictionary::frequencyOf) ||
            Inflections.holdsBeside(head, word, customDictionary::frequencyOf)
    }

    /**
     * Whether [ending] can be read as an English ending here: English is the
     * one language being typed, and [ending] is no word or name of the user's.
     */
    private fun englishEndingsJoin(ending: String): Boolean = onlyLanguageIs(EN) && endingIsNoWordOfTheUser(ending)

    /** [englishEndingsJoin] for German's endings ([GermanEndings]). */
    private fun germanEndingsJoin(ending: String): Boolean = onlyLanguageIs(DE) && endingIsNoWordOfTheUser(ending)

    private fun onlyLanguageIs(language: String): Boolean =
        baseLanguage(primaryLanguageId) == language && phoneticSecondaries.isEmpty() &&
            secondaryDictionaries.all { baseLanguage(it.langId) == language }

    private fun endingIsNoWordOfTheUser(ending: String): Boolean =
        !userLexicon.isAddedByHand(ending) && !systemDictionary.contains(ending) && !contacts.contains(ending)

    /**
     * [joinCandidate] across a space that took the place of a letter (#1107):
     * the thumb meant the `n` above the space bar, so `e ough` is *enough*.
     * Only while what is being typed is no word worth the name, since a space
     * in front of a real word was most likely a space; and the word that comes
     * out must be as common as a plain join's. The commonest of the letters
     * next to the space bar wins.
     *
     * "No word worth the name" is a word at least [BRIDGE_FRAGMENT_RATIO]
     * times rarer than the bridged one, not a word no list holds: a
     * downloaded list counts `ough` from the text it was built on, and typing
     * the slip a few times teaches it to the personal dictionary, and either
     * one used to take the chip away for good. `i to` stays two words, `to`
     * being far commoner than *into*.
     */
    private fun bridgedJoin(prev: String, lower: String, freqOf: (String) -> Int): String? {
        var best: String? = null
        var bestFreq = JOIN_MIN_FREQ - 1
        for (letter in spaceAdjacentKeys) {
            if (!letter.isLetter()) continue
            val joined = prev + letter.lowercaseChar() + lower
            if (joined.length > JOIN_MAX_LENGTH || suppressed(joined)) continue
            val freq = freqOf(joined)
            if (freq > bestFreq) {
                best = joined
                bestFreq = freq
            }
        }
        return best?.takeIf { freqOf(lower).toLong() * BRIDGE_FRAGMENT_RATIO < bestFreq }
    }

    /**
     * [joinCandidate] across the full stop a double space put in (#1107): two
     * thumbs that meant `bb` hit the space bar twice, the keyboard read that
     * as the end of a sentence, and `lo. y` stands where *lobby* was meant.
     * Each space is tried as one of the letters next to the space bar, so the
     * word that comes out has two letters between the halves. Held to
     * [bridgedJoin]'s terms: a common enough word, and what is being typed no
     * more than a fragment beside it. Null unless both halves are letters.
     * Chip only, like every join.
     */
    fun periodSlipJoin(previousWord: String?, composing: String): String? {
        val prev = previousWord?.lowered() ?: return null
        val lower = composing.lowered()
        if (prev.isEmpty() || lower.isEmpty() || WordContext.isSentinel(prev)) return null
        if (!prev.all(WordContext::isWordChar) || !lower.all(WordContext::isWordChar)) return null
        fun freqOf(word: String) = maxOf(
            dictionaryFrequencyOf(word),
            weighted(userLexicon.frequencyOf(word), USER_WORD_WEIGHT),
        )
        var best: String? = null
        var bestFreq = JOIN_MIN_FREQ - 1
        for (first in spaceAdjacentKeys) {
            if (!first.isLetter()) continue
            for (second in spaceAdjacentKeys) {
                if (!second.isLetter()) continue
                val joined = prev + first.lowercaseChar() + second.lowercaseChar() + lower
                if (joined.length > JOIN_MAX_LENGTH || suppressed(joined)) continue
                val freq = freqOf(joined)
                if (freq > bestFreq) {
                    best = joined
                    bestFreq = freq
                }
            }
        }
        // A lone letter is a fragment whatever a downloaded list counts for it
        // (`y` is a Spanish word); the joined word still has to be listed.
        return best?.takeIf { lower.length == 1 || freqOf(lower).toLong() * BRIDGE_FRAGMENT_RATIO < bestFreq }
    }

    /** One reading of a typed run as two words; [dropped] when a boundary
     * letter had to go to get there, and [leaned] when that letter's tap sat
     * low enough on its key ([SPACE_SLIP_MIN_DROP]) to vouch for it. */
    private class SplitReading(
        val text: String,
        val score: Double,
        val dropped: Boolean,
        val leaned: Boolean = false,
    ) {
        val left: String get() = text.substringBefore(' ')
        val right: String get() = text.substringAfter(' ')
    }

    /**
     * Missing-space fixes: "ofthe" → "of the", scored by the rarer half so
     * two genuinely common words outrank a coincidental split.
     *
     * Also covers the fat-fingered spacebar: a stray [spaceAdjacentKeys]
     * letter between two known words ("amibtomake") may have been a space
     * press that landed on the bottom row, so the split that drops it is
     * offered too — at a discount that mirrors the walk's deletion cost, so
     * an exact split of the same material always outranks a dropped-letter
     * reading of it. That reading is a claim about where a finger landed,
     * and it is only made when the tap says so ([spacebarDrop]): the word
     * lists have gaps ("config", "inbox"), and with no tap to consult the
     * reading fired on every unlisted word that happened to break into two
     * listed ones around a bottom-row letter ("co fig", "in ox"). A letter
     * with no tap behind it — a glide, a hardware key, pasted text — was not
     * fat-fingered onto the bottom row either. A tap in the lower half of the
     * key but not as low as that is half the evidence: the reading is made,
     * not [SplitReading.leaned], and only ever offered (#1107).
     *
     * A learned word anchors a half only once it is established: a spelling
     * seen once is not evidence that the user meant it here.
     */
    private fun splitCandidates(word: String, touch: List<TouchPoint?>?): List<SplitReading> {
        if (word.length < 4 || !word.all(WordContext::isWordChar)) return emptyList()
        val results = ArrayList<SplitReading>()
        val taps = touch?.takeIf { it.size == word.length }
        fun freqOf(part: String): Int {
            val learned = if (userLexicon.isEstablished(part, learnedWordMinCount)) {
                userLexicon.frequencyOf(part) * USER_WORD_WEIGHT
            } else {
                0
            }
            return maxOf(dictionaryFrequencyOf(part), learned)
        }
        for (i in 1 until word.length) {
            val left = word.substring(0, i)
            val leftFreq = freqOf(left)
            if (leftFreq <= 0) continue
            val right = word.substring(i)
            // A one-letter second half is not a word the user meant to
            // separate, it is what a corpus tokenised at the apostrophe left
            // behind. The downloadable English list has `'s` as its sixth
            // commonest token and a bare `s` at 110,000, `t` at 72,000 and
            // `don` at four million; the Italian one has `s` at 28,000. With
            // any of them loaded, "thats" reads as `that` + `s` and comes
            // back as "that s" — which is what #240 reported after adding
            // the contraction to their dictionary by hand. No split in any
            // language ends on a single letter, while the left half must
            // stay open to one ("alot" is *a lot*), so the rule goes here.
            val rightFreq = if (right.length >= 2) freqOf(right) else 0
            if (rightFreq > 0) {
                val score = ln(1.0 + minOf(leftFreq, rightFreq) * WEIGHT_SPLIT)
                results.add(SplitReading("$left $right", score, dropped = false))
            }
            // Boundary char dropped: both halves must be real words of some
            // substance — a list keeps every letter as a word, and a stray
            // one explains nearly any string. A one-letter first half only
            // where it is at least as common as the word after it, which is
            // what `i` and `a` are and a letter the list merely kept is not:
            // "ibwant" is *i want* (#1107).
            val drop = if (i + 1 < word.length - 1 && word[i] in spaceAdjacentKeys) {
                spacebarDrop(word[i], taps?.get(i))
            } else {
                null
            }
            if (drop != null && drop > SPACE_SLIP_OFFER_DROP) {
                val tail = word.substring(i + 1)
                if (tail.length >= 2) {
                    val tailFreq = freqOf(tail)
                    if (tailFreq > 0 && (left.length >= 2 || leftFreq >= tailFreq)) {
                        // A key this hand is known to hit for the space bar
                        // prices the dropped letter closer to an exact split.
                        val slip = editHabitsField.spaceSlip(word[i]) / EditHabits.MAX_SHRINK
                        val weight = WEIGHT_SPLIT_DROPPED + (WEIGHT_SPLIT - WEIGHT_SPLIT_DROPPED) * slip
                        val score = ln(1.0 + minOf(leftFreq, tailFreq) * weight)
                        results.add(
                            SplitReading("$left $tail", score, dropped = true, leaned = drop >= SPACE_SLIP_MIN_DROP),
                        )
                    }
                }
            }
        }
        return results
    }

    /**
     * Whether [split] only works because a list counts a pair of letters as a
     * word: "Frye" as *fr* + *ye*, where the big English list has `fr` from
     * abbreviations. A two-letter half has to be one of the everyday ones
     * ("of the", "to go"), or the two a pair the keyboard has seen.
     */
    private fun scrapSplit(split: SplitReading): Boolean {
        fun scrap(half: String): Boolean = half.length == 2 &&
            !userLexicon.isEstablished(half, learnedWordMinCount) &&
            walkSources().none {
                it.tier == FuzzyBeamSearch.Tier.DICTIONARY && ranksWithin(it.walker, half, SPLIT_SHORT_HALF_RANK)
            }
        return (scrap(split.left) || scrap(split.right)) && !knownPhrase(split.left, split.right)
    }

    /**
     * How far below its key's centre, toward the spacebar, the tap that typed
     * [ch] landed, in key widths (negative above it). A finger aimed at the
     * spacebar that caught the row above lands in the lower half of that row,
     * most of the time well down it ([SPACE_SLIP_MIN_DROP]); one aimed at the
     * letter lands around its centre. Centres are the touch model's, so a hand
     * whose taps sit low on every key (adapt to taps) is measured against
     * where it actually types. Null with no model, no tap for this letter, or
     * a letter the model does not know.
     */
    private fun spacebarDrop(ch: Char, tap: TouchPoint?): Float? {
        if (tap == null) return null
        val center = touchModelField?.center(ch) ?: return null
        return tap.y - center.y
    }

    /**
     * Whether [left] followed by [right] is a pair the keyboard has seen —
     * in the language's n-gram pack, the bundled English seed pairs, or the
     * user's own typing at least [SPLIT_PAIR_MIN_USES] times. Once is not
     * enough on the user's side: a split the keyboard applied and the user
     * let stand is learned as a pair too, so a single sighting would let one
     * bad split vouch for every repeat of it.
     */
    private fun knownPhrase(left: String, right: String): Boolean =
        ngramPack.bigramCount(left, right) > 0 ||
            (englishSources && seedBigrams.follows(left, right)) ||
            userLexicon.bigramCount(left, right) >= SPLIT_PAIR_MIN_USES

    /**
     * The fixed-spelling map's answer for exactly [composing], or null.
     *
     * The composing preview calls this so a listed spelling shows up while the
     * word is still being typed — "tmr" reads তোমার at the r, not at the
     * space. Only the map layer, deliberately: it is keyed on the whole buffer,
     * so it either hits or it doesn't and the preview never flickers between
     * dictionary siblings on its way to the end of a word. It is also the layer
     * that wins [phoneticSuggestions] outright, so what the preview shows is
     * what a space would commit.
     *
     * @param languageId the language of the phonetic layout being typed on
     */
    fun phoneticSpelling(
        languageId: String,
        composing: String,
        previousWord: String? = null,
        previousWord2: String? = null,
    ): String? {
        phoneticPick(languageId, composing)?.let { return it }
        val forms = phoneticBackend(languageId)?.listedForms(composing) ?: return null
        return inContext(forms, languageId, previousWord, previousWord2).firstOrNull { !suppressed(it) }
    }

    /**
     * The strip of a layout whose keys already spell the word (Khipro, see
     * `Composer.completionLanguage`): [composed] itself first, since that is
     * exactly what a space commits, then [languageId]'s words that begin with
     * it. Dictionary words rank by frequency, the user's own words ride near
     * the top of them, and a word the user or the corpus has seen after [previousWord]
     * gets the same bounded lift [suggest] gives it. Nothing here corrects:
     * the keys are not a guess.
     */
    private fun nativeCompletions(
        languageId: String,
        composed: String,
        previousWord: String?,
        limit: Int,
    ): List<String> {
        val index = phoneticBackend(languageId)?.index ?: PhoneticIndex.EMPTY
        val scores = HashMap<String, Double>()
        val scale = ln(1.0 + index.maxFrequency.coerceAtLeast(1))
        // The keys write ড় ঢ় য় precomposed and a word list may hold them
        // decomposed ([WordKey] explains why both exist), so a prefix with one
        // in it is asked both ways.
        for (prefix in listOf(composed, WordKey.surface(composed)).distinct()) {
            for (word in index.completions(prefix, NATIVE_COMPLETION_POOL)) {
                scores[word] = ln(1.0 + index.frequencyOf(word)) / scale
            }
        }
        for (learned in userLexicon.complete(WordKey.of(composed), NATIVE_COMPLETION_POOL)) {
            val score = LEARNED_COMPLETION_FLOOR + ln(1.0 + learned.frequency) / LEARNED_COMPLETION_SCALE
            scores.merge(displayForm(learned.word), score, ::maxOf)
        }
        val prev = previousWord?.takeIf { it.isNotEmpty() }
        if (prev != null) {
            for (entry in scores.entries) {
                val count = maxOf(
                    userLexicon.bigramCount(prev, entry.key),
                    ngramPack.bigramCount(prev, entry.key) / PACK_COUNT_SCALE,
                )
                if (count > 0) {
                    entry.setValue(
                        entry.value + minOf(ln(1.0 + CONTEXT_BIGRAM_BETA * ln(1.0 + count)), MAX_CONTEXT_BOOST),
                    )
                }
            }
        }
        applyRankOffsets(scores)
        // One chip per word however it is composed, and never the typed word twice.
        val seen = hashSetOf(WordKey.of(composed))
        val rest = scores.entries
            .sortedWith(compareByDescending<Map.Entry<String, Double>> { it.value }.thenBy { it.key })
            .asSequence()
            .map { it.key }
            .filter { !suppressed(it) && seen.add(WordKey.of(it)) }
        return (sequenceOf(composed) + rest).take(limit).toList()
    }

    /**
     * How strongly [candidate] is expected after [prev] (and [prev2] before
     * it): the learned pair or triple, or the downloaded corpus's, whichever
     * says more. The two-word context is rarer and stronger evidence, so its
     * raw count rides the same curve doubled; corpus counts are damped so a
     * personal pair typed once outranks a population prior seen dozens of
     * times. 0 when nothing has seen it there.
     */
    private fun contextCount(prev: String, prev2: String?, candidate: String): Int =
        inEitherToneStyle(prev, candidate) { before, word -> contextCountOf(before, prev2, word) }

    /**
     * The most [count] finds of [word] after [prev], each in either Vietnamese
     * tone style while one is in use: a pair is kept under the style it was
     * written in.
     */
    private inline fun inEitherToneStyle(prev: String, word: String, count: (String, String) -> Int): Int {
        val found = count(prev, word)
        if (toneStyle() == null) return found
        val prevTwin = VietnameseTones.other(prev)
        val twin = VietnameseTones.other(word)
        return maxOf(
            found,
            if (prevTwin != null) count(prevTwin, word) else 0,
            if (twin != null) count(prev, twin) else 0,
            if (prevTwin != null && twin != null) count(prevTwin, twin) else 0,
        )
    }

    private fun contextCountOf(prev: String, prev2: String?, candidate: String): Int = maxOf(
        userLexicon.bigramCount(prev, candidate),
        if (prev2 != null) userLexicon.trigramCount(prev2, prev, candidate) * 2 else 0,
        ngramPack.bigramCount(prev, candidate) / PACK_COUNT_SCALE,
        if (prev2 != null) ngramPack.trigramCount(prev2, prev, candidate) * 2 / PACK_COUNT_SCALE else 0,
    )

    /** The bounded log-space lift a [contextCount] is worth. */
    private fun contextBoost(count: Int): Double =
        if (count > 0) minOf(ln(1.0 + CONTEXT_BIGRAM_BETA * ln(1.0 + count)), MAX_CONTEXT_BOOST) else 0.0

    /**
     * [words] — readings of one buffer, best first — reordered by what came
     * before them, for [languageId]'s phonetic layout.
     *
     * The Latin strip has always weighed the words before the one being typed;
     * the phonetic layouts ranked a buffer the same at the start of a sentence
     * as after any word, so "kam" was the same word after "mera" as after
     * "bahut". The evidence is the one [suggest] reads: the user's own pairs
     * and triples, and the language's corpus pack where one is installed.
     *
     * Only the head moves, and it moves by steps: each place a word has to
     * climb costs [PHONETIC_CONTEXT_RANK_STEP] of boost, so one sighting lifts
     * a reading one place and a habit a few, and a reading deep in the fold's
     * list — a poor match for what was typed — cannot jump the queue however
     * common it is after the word before. Stable where nothing has been seen.
     */
    private fun inContext(
        words: List<String>,
        languageId: String,
        previousWord: String?,
        previousWord2: String?,
    ): List<String> {
        if (words.size < 2 || languageId in phoneticContextOff) return words
        val prev = previousWord?.lowered()?.takeIf { it.isNotEmpty() } ?: return words
        val prev2 = previousWord2?.lowered()?.takeIf { it.isNotEmpty() }
        val head = words.take(PHONETIC_CONTEXT_POOL)
        val boosts = head.map { contextBoost(contextCount(prev, prev2, it.lowercase())) }
        if (boosts.all { it == 0.0 }) return words
        val order = head.indices.sortedWith(
            compareByDescending<Int> { boosts[it] - it * PHONETIC_CONTEXT_RANK_STEP }.thenBy { it },
        )
        return order.map { head[it] } + words.drop(PHONETIC_CONTEXT_POOL)
    }

    /**
     * The reading the user last picked from the list for [composing] typed on
     * [languageId]'s phonetic layout, keyed `language\u0000typed`, as desktop
     * Avro keeps its `candidate-selections.json`. Set by the IME from its
     * store; see [phoneticPick].
     */
    @Volatile
    var phoneticPicks: Map<String, String> = emptyMap()

    /**
     * The several ways the user capitalises one word, told apart by the word
     * before (#1823). Set by the IME; null leaves every word to the one
     * spelling [displayOf] gives it.
     */
    @Volatile
    var wordSpellings: WordSpellings? = null

    /**
     * [word] as the user writes it after [previousWord], or as it is when
     * they have shown no habit there. A spelling the user pinned is the only
     * one that word has, and where no capital is to be put in by the keyboard
     * ([automaticCapitals]) this puts in none either.
     */
    fun spellingAfter(previousWord: String?, word: String): String {
        val store = wordSpellings ?: return word
        if (!spelledSeveralWays(word)) return word
        return store.after(previousWord, word)?.takeIf {
            it == word || (!userLexicon.isCasePinned(word.lowercase()) && !shoutsEverydayWord(it))
        } ?: word
    }

    /** The other way the user writes [word], offered beside it, or null; see [WordSpellings.other]. */
    private fun otherSpelling(previousWord: String?, word: String): String? {
        val store = wordSpellings ?: return null
        if (!spelledSeveralWays(word)) return null
        return store.other(previousWord, word)
            ?.takeUnless { userLexicon.isCasePinned(word.lowercase()) || shoutsEverydayWord(it) }
    }

    /** Whether the user writes a word as [spelling], capitals and all, beside another way of writing it. */
    fun writesAs(spelling: String): Boolean =
        spelledSeveralWays(spelling) && wordSpellings?.holds(spelling) == true && !shoutsEverydayWord(spelling)

    /**
     * Whether [spelling] is a word the lists write in small letters, held in
     * capitals throughout ("ESTÃO"), with no capitals kept on purpose. The
     * #1433 rule for the personal dictionary, asked of the spellings too: a
     * few words typed with caps lock on, or picked once off a strip that
     * showed them shouted, made "estao" come out as "ESTÃO" mid-sentence,
     * on the strip and through the space bar, after the word they followed
     * (Telegram 17387, 17449).
     */
    fun shoutsEverydayWord(spelling: String): Boolean = shoutedEverydayWord(spelling.lowercase(), spelling)

    private fun spelledSeveralWays(word: String): Boolean = automaticCapitals && !caseExact && '@' !in word

    /**
     * A strip's [words] spelled for the place after [previousWord], with the
     * other spelling of the first word that has one right behind it. Only the
     * two words in front are asked, so the strip never fills with pairs.
     */
    private fun spelledInContext(words: List<String>, previousWord: String?, limit: Int): List<String> {
        if (wordSpellings == null) return words
        val spelled = words.mapTo(LinkedHashSet()) { spellingAfter(previousWord, it) }.toList()
        for (i in 0 until minOf(2, spelled.size)) {
            val other = otherSpelling(previousWord, spelled[i]) ?: continue
            if (other in spelled) break
            return (spelled.take(i + 1) + other + spelled.drop(i + 1)).take(limit)
        }
        return spelled
    }

    /**
     * [spelledInContext] for a glide. The other spelling takes the place a
     * slip of the leader does ([withLeaderSlips]) and carries no score, so
     * only a tap or the picker can ever type it.
     */
    private fun glidesInContext(
        words: List<GlideBeam.Candidate>,
        previousWord: String?,
        limit: Int,
    ): List<GlideBeam.Candidate> {
        if (wordSpellings == null) return words
        val spelled = words.map { c ->
            val word = spellingAfter(previousWord, c.word)
            if (word == c.word) c else GlideBeam.Candidate(word, c.score, c.shapeCost, c.tier, c.ahead)
        }
        val leader = spelled.firstOrNull()?.takeIf { it.ahead == 0 } ?: return spelled
        val other = otherSpelling(previousWord, leader.word) ?: return spelled
        if (spelled.any { it.word == other }) return spelled
        val at = minOf(GLIDE_SLIP_SLOT, spelled.size)
        val offered = GlideBeam.Candidate(other, Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY, leader.tier)
        return (spelled.take(at) + offered + spelled.drop(at)).take(limit)
    }

    /**
     * Desktop Avro's 737 endings, romanized ending to its Bengali, which the
     * Bangla strip joins onto a known stem ([BengaliSuffixes.joinTable]).
     * Set by the IME from `assets/avro/suffix.json`; empty joins nothing.
     */
    @Volatile
    var bengaliEndings: Map<String, String> = emptyMap()

    /**
     * The remembered pick for [composing] (Telegram group): it leads the list
     * and is what a space commits, until another pick from the list replaces
     * it. Never one the strip holds back.
     */
    fun phoneticPick(languageId: String, composing: String): String? =
        if (composing.isEmpty() || phoneticPicks.isEmpty()) {
            null
        } else {
            phoneticPicks[phoneticPickKey(languageId, composing)]?.takeIf { !suppressed(it) }
        }

    private fun phoneticSuggestions(
        backend: PhoneticBackend,
        composing: String,
        limit: Int,
        previousWord: String? = null,
        previousWord2: String? = null,
    ): List<String> = phoneticReadings(backend, composing, limit, previousWord, previousWord2).words

    /**
     * [words], best first, at most the limit asked for; [uncorrected] is what
     * would lead them had [phoneticFix] not stepped in, and null when it didn't.
     */
    private class PhoneticReadings(val words: List<String>, val uncorrected: String?)

    private fun phoneticReadings(
        backend: PhoneticBackend,
        composing: String,
        limit: Int,
        previousWord: String?,
        previousWord2: String?,
    ): PhoneticReadings {
        // A mark the rules write as it is (Borno's lone comma) is no part of
        // the word to look up: ranked without it and given back after.
        val tail = PhoneticTail.of(composing, backend.scheme.transliterate)
        if (tail.isNotEmpty()) {
            val word = phoneticReadings(backend, composing.dropLast(tail.length), limit, previousWord, previousWord2)
            return PhoneticReadings(word.words.map { it + tail }, word.uncorrected?.let { it + tail })
        }
        val spellings = backend.spellings
        val index = backend.index
        val phonetic = backend.scheme.transliterate(composing)
        val language = backend.scheme.languageId
        val ordered = LinkedHashSet<String>()
        // A reading the user picked for this spelling before leads, ahead of
        // even the spelling map: it is the one answer they gave by hand.
        phoneticPick(language, composing)?.let(ordered::add)
        // Listed spellings win outright — loanwords like "keyboard" → কিবোর্ড,
        // and chat shorthand like "tmr" → তোমার whose vowels were never typed.
        // Neither is reachable from the rules, so the map goes first. Context
        // may reorder a spelling's listed forms among themselves — "pora" is
        // পৰা or পঢ়া by what came before — but never lifts anything above
        // them, so the preview ([phoneticSpelling]) is still what a space
        // commits.
        val exact = backend.spellsExactly(composing)
        val listed = inContext(backend.listedForms(composing), language, previousWord, previousWord2)
        ordered.addAll(listed)
        // Phonetic siblings from the dictionary (আছি for "asi") outrank the
        // literal transliteration only when clearly more common — the commit
        // path takes the first entry, and the preview showed the literal, so
        // a near-tie sibling silently replacing it reads as a bug (হলো
        // becoming হল). A literal that isn't a dictionary word at all always
        // yields to siblings.
        // Switched off for the language, the literal always leads and the
        // siblings are only offered.
        // When the fold finds nothing, the spelling may be one of the other
        // ways people romanize the language (`byabohar` for ব্যবহার); see
        // PhoneticIndex.lookupSpelledOtherwise. A transliteration the list
        // holds still leads unless such a word is far commoner, by the rule
        // below: the bundled list has the misspelling ব্যাবহার too.
        // The fold's siblings are reordered by the literal reading; the other
        // romanizations' words come ranked by what each respelling cost.
        val siblings = nearestLiteral(language, composing, phonetic, index, index.lookup(composing)).ifEmpty {
            if (!exact && listed.isEmpty()) index.lookupSpelledOtherwise(composing) else emptyList()
        }
        // Varnam's reading of the spelling (Malayalam, Tamil, Telugu,
        // Kannada): the commonest word of the list that its table's
        // alternatives spell, ahead of the siblings, which find fewer of the
        // intended words on those four (see VarnamScheme). Malayalam's top-1
        // went from 23.1% to 30.9% on held-out words.
        val walked = varnamWords(backend, composing)
        val literalFreq = index.frequencyOf(phonetic)
        val topSiblingFreq = maxOf(
            siblings.maxOfOrNull { index.frequencyOf(it) } ?: 0,
            walked.firstOrNull()?.let { index.frequencyOf(it) } ?: 0,
        )
        if (exact || backend.scheme.languageId in phoneticSiblingsOff ||
            (literalFreq > 0 && topSiblingFreq < literalFreq * SIBLING_CONFIDENCE)
        ) {
            ordered.add(phonetic)
        }
        walked.firstOrNull()?.let(ordered::add)
        ordered.addAll(siblings)
        // An inflected form no list holds, recognised as a known stem plus a
        // Bengali ending: ছেলেগুলো from ছেলে, so the whole ranks and commits as
        // a word rather than a bare transliteration. Avro and Borno both (bn);
        // the join desktop Avro's candidate list and Borno do. See [BengaliSuffixes].
        var hasEnding = false
        if (language == PhoneticSchemes.BENGALI_LANGUAGE) {
            BengaliSuffixes.join(composing, { bengaliStemReading(backend, it) }, backend.scheme.transliterate)
                .forEach {
                    hasEnding = true
                    ordered.add(it)
                }
            // Desktop Avro's whole table of endings, vowel-initial ones joined
            // with its য়/ত/ঙ seams: offered after the dictionary's words, but
            // not settling the word the way the common endings above do, since
            // a one-letter ending like `e` or `r` fits almost any spelling.
            ordered.addAll(
                BengaliSuffixes.joinTable(composing, bengaliEndings, { bengaliStemReading(backend, it) }, phonetic),
            )
        }
        // The literal reading, then whatever else the rules think the spelling
        // could mean. For a scheme whose rules are never undecided (Avro) that
        // is the literal again and adds nothing; for one that may be running
        // with no word list behind it, the other readings are all there is to
        // offer in place of the siblings a dictionary would have found.
        ordered.add(phonetic)
        ordered.addAll(backend.scheme.variants(composing))
        ordered.addAll(walked.drop(1))
        // The readings after the listed ones, reordered by context the same
        // way: the dictionary siblings and the rules' own, which is where the
        // word list's ambiguity lives ("kam" کم or کام).
        val rest = inContext(ordered.filterNot(listed.toSet()::contains), language, previousWord, previousWord2)
            // Letters chosen one by one: only the user's own earlier pick goes ahead of them.
            .let { words ->
                if (exact && phoneticPick(language, composing) == null) words.sortedByDescending { it == phonetic } else words
            }
        val ruled = (listed.asSequence() + rest.asSequence()).filterNot(::suppressed).toList()
        // #1567: the user's own words the spelling folds to. A word they
        // taught in a spelling the rules do not write (রহমাতুল্লাহি where
        // "rohmatullahi" reads রহ্মাতুল্লাহি) is in no list, so the fold above
        // never met it, and only a prefix of the reading found the user's
        // words: the word came back once the commit was reopened in Bangla,
        // never while it was being typed. Offered after the head; it is the
        // head itself when the head is no word of the list and the user has
        // used theirs more (or moved it up).
        val own = if (exact || listed.isNotEmpty()) emptyList() else ownPhoneticSiblings(backend, composing, rebuild = limit > 1)
        val ownLeads = own.isNotEmpty() && phoneticPick(language, composing) == null &&
            ruled.firstOrNull().let { head ->
                head == null || (
                    index.frequencyOf(head) == 0 &&
                        userLexicon.isEstablished(own[0], PHONETIC_OWN_WORD_MIN_COUNT) &&
                        ownWordScore(own[0]) > ownWordScore(head)
                    )
            }
        val plain = when {
            own.isEmpty() -> ruled
            ownLeads -> (own + ruled).distinct()
            else -> (ruled.take(1) + own + ruled.drop(1)).distinct()
        }
        // Whatever the map or an earlier pick says about the buffer is an
        // answer, and so is a recognised ending or the user's own word.
        // Nothing there to correct.
        val settled = exact || listed.isNotEmpty() || hasEnding || ownLeads || phoneticPick(language, composing) != null
        val fix = if (settled) {
            null
        } else {
            phoneticFix(backend, composing, plain.firstOrNull(), maxOf(literalFreq, topSiblingFreq), previousWord, previousWord2)
        }
        val words = when {
            fix == null -> plain
            fix.lead != null -> listOf(fix.lead) + plain
            else -> plain.take(1) + fix.offers + plain.drop(1)
        }
        return PhoneticReadings(words.distinct().take(limit), plain.firstOrNull().takeIf { fix?.lead != null })
    }

    /**
     * Bangla [siblings] reordered by how close each is to [phonetic], the
     * letter-for-letter reading of what was typed, as well as by how common it
     * is: the log of its [PhoneticIndex.weightOf] less [phoneticLiteralPull]
     * per edit.
     *
     * The fold makes ব and ভ, র and ড়, ত and ট, ি and ী one letter, so a key
     * holds words the typing argues against, and frequency alone picked among
     * them: "bharater" came back as ভাড়াটের over ভারতের, "pore" as পরে over
     * পড়ে. Desktop Avro sorts its dictionary words by edit distance to the
     * literal reading for the same reason. Distance alone would hand every
     * key to its rarest exact spelling, so the two are weighed together.
     */
    private fun nearestLiteral(
        language: String,
        composing: String,
        phonetic: String,
        index: PhoneticIndex,
        siblings: List<String>,
    ): List<String> {
        if (language != PhoneticSchemes.BENGALI_LANGUAGE || siblings.size < 2 || phoneticLiteralPull <= 0.0) return siblings
        val literal = typedApart(phonetic)
        val pull = phoneticLiteralPull
        // Each word is weighed once, not on both sides of every comparison.
        val scores = DoubleArray(siblings.size) { i ->
            ln(index.weightOf(composing, siblings[i]) + 1.0) -
                pull * PhoneticCandidates.levenshtein(typedApart(siblings[i]), literal) -
                i * LITERAL_ORDER_TIE
        }
        return siblings.indices.sortedByDescending { scores[it] }.map { siblings[it] }
    }

    /**
     * [word] with the letters romanized typing does not tell apart made one:
     * ণ is typed n like ন, ী i like ি, ট t like ত, য j like জ, ড় r like র;
     * চ ছ শ ষ স are all some s or ch (`asi` is আছি), and ঁ is not typed at
     * all. Measured on Dakshina, counting those as edits put the list's
     * common misspellings (আক্রমন, প্রশিক্ষন) over the right words. An h is
     * left out too: [PhoneticIndex.weightOf] has weighed it already, and
     * twice would hand `tik` to টিক over ঠিক. What stays is what a spelling
     * does say: ভ against ব, ফ against প, a vowel written or not.
     */
    private fun typedApart(word: String): String {
        val out = StringBuilder(word.length)
        var i = 0
        while (i < word.length) {
            val c = word[i]
            val nukta = word.getOrNull(i + 1) == '\u09BC'
            when {
                nukta && (c == 'ড' || c == 'ঢ') -> out.append('র').also { i++ }
                nukta && c == 'য' -> out.append('\u09DF').also { i++ }
                c == '\u0981' -> Unit
                else -> out.append(TYPED_ALIKE[c] ?: c)
            }
            i++
        }
        return out.toString()
    }

    /** The user's native-script words of one phonetic language, filed by the index's key. */
    private class OwnPhoneticWords(
        val language: String,
        val index: PhoneticIndex,
        val wordsVersion: Long,
        val byKey: Map<String, List<String>>,
    )

    @Volatile
    private var ownPhoneticWords: OwnPhoneticWords? = null

    /**
     * The user's own words in [backend]'s script that [composing] folds to the
     * same key as ([PhoneticIndex.wordKey]), most used first: the siblings a
     * word list would have given, had it held them (#1567). Empty for an index
     * with no such key.
     *
     * Filed once per change to the words themselves, not per keystroke or per
     * use of one: how often a word was used, and whether it is suppressed, is
     * asked when it is offered. [rebuild] false
     * (the main thread's commit preview) takes the filing as it stands, since
     * the strip's own pass on the worker refiles it first.
     */
    private fun ownPhoneticSiblings(backend: PhoneticBackend, composing: String, rebuild: Boolean): List<String> {
        val index = backend.index
        val key = index.inputKey(composing)?.takeIf { it.isNotEmpty() } ?: return emptyList()
        val language = backend.scheme.languageId
        // Before the words are read: a change in between has them filed again.
        val version = userLexicon.wordsVersion()
        var filed = ownPhoneticWords?.takeIf { it.language == language && it.index === index }
        if (filed == null || (rebuild && filed.wordsVersion != version)) {
            if (!rebuild && filed == null) return emptyList()
            filed = fileOwnPhoneticWords(backend, version).also { ownPhoneticWords = it }
        }
        val words = filed.byKey[key] ?: return emptyList()
        return words.filterNot(::suppressed)
            .sortedWith(compareByDescending<String> { ownWordScore(it) }.thenBy { it })
    }

    private fun fileOwnPhoneticWords(backend: PhoneticBackend, wordsVersion: Long): OwnPhoneticWords {
        val index = backend.index
        val isNative = backend.scheme.isNative
        val byKey = HashMap<String, MutableList<String>>()
        for ((word, _) in userLexicon.allWords()) {
            if (word.isEmpty() || !word.all { isNative(it) || it == '‌' || it == '‍' }) continue
            val key = index.wordKey(word)?.takeIf { it.isNotEmpty() } ?: continue
            byKey.getOrPut(key) { ArrayList(1) }.add(word)
        }
        return OwnPhoneticWords(backend.scheme.languageId, index, wordsVersion, byKey)
    }

    /** How strongly the user holds [word] as their own: its uses, moved by its rank adjustment. */
    private fun ownWordScore(word: String): Double {
        val count = userLexicon.frequencyOf(word)
        return if (count <= 0) Double.NEGATIVE_INFINITY else ln(1.0 + count) + rankOffset(word)
    }

    /** Tuning hook for [nearestLiteral]'s weight per edit. */
    @Volatile
    var phoneticLiteralPull: Double = PHONETIC_LITERAL_PULL

    /**
     * The words [VarnamScheme] reads [composing] as, best first, or none for a
     * language without a Varnam table or a list to walk. A capital the
     * sentence start gave the first letter is tried without it too, since the
     * tables' capitals are letters of their own (`L` is ള).
     */
    private fun varnamWords(backend: PhoneticBackend, composing: String): List<String> {
        val scheme = VarnamSchemes.forLanguage(backend.scheme.languageId) ?: return emptyList()
        val words = backend.index.sortedWords ?: return emptyList()
        val found = scheme.words(composing, words, VARNAM_WORDS)
        if (found.isNotEmpty() || composing.isEmpty() || !composing[0].isUpperCase()) return found
        return scheme.words(composing[0].lowercaseChar() + composing.substring(1), words, VARNAM_WORDS)
    }

    /** What [phoneticWalk] found for one buffer: its nearby spellings, none of them completions. */
    private class PhoneticWalk(
        val language: String,
        val typed: String,
        val generation: Long,
        val spellings: List<FuzzyBeamSearch.ScoredCandidate>,
    )

    @Volatile
    private var lastPhoneticWalk: PhoneticWalk? = null

    /**
     * The walk behind [phoneticFix], kept for the buffer it was last run on: the
     * strip and the space bar ask about one buffer several times over, and the
     * space bar may be asking on the main thread.
     */
    private fun phoneticWalk(romanized: RomanizedIndex, language: String, typed: String): PhoneticWalk {
        val gen = generation.get()
        lastPhoneticWalk?.takeIf { it.generation == gen && it.typed == typed && it.language == language }
            ?.let { return it }
        val found = beam.search(
            romanized.walkSources(), typed, proximity, PHONETIC_FIX_WALK, beamWorkspace.get(),
            maxEdits = 1, habits = editHabitsField,
        )
        return PhoneticWalk(language, typed, gen, found.filter { it.edits > 0 && it.completedChars == 0 })
            .also { lastPhoneticWalk = it }
    }

    /**
     * What a phonetic layout's keystrokes spelled, when its keys stand for
     * several letters each: the romanized spelling the key sets and taps most
     * likely meant, read against [phoneticRomanized]'s spellings the way a T9
     * buffer is read against a word list. [composing] holds only the anchor of
     * each key, so everything downstream — Avro's rules, the reading, the
     * strip, the commit — runs on this instead, as if the spelling had been
     * typed key for key. One-row Avro is the board that needs it.
     *
     * A completion's head counts: mid-word, `valo` is the best reading of
     * `vak` (keys v, a, k) only because the word goes on. A letter typed in
     * capitals keeps its case, since Avro reads `T` and `t` as two letters.
     * [composing] itself when the keys are not ambiguous, the language has no
     * spellings, or nothing decodes.
     */
    fun phoneticKeyedSpelling(
        language: String,
        composing: String,
        touch: List<TouchPoint?>?,
        keys: KeySets?,
    ): String {
        if (keys?.isAmbiguous != true || composing.isEmpty()) return composing
        val romanized = phoneticRomanized[language]?.takeUnless { it.isEmpty } ?: return composing
        val gen = generation.get()
        lastKeyedSpelling?.takeIf {
            it.generation == gen && it.language == language && it.typed == composing && it.touch == touch &&
                it.keys == keys
        }?.let { return it.spelled }
        val model = touchModelField
        val scoring = if (model != null && touch != null && touch.any { it != null }) {
            FuzzyBeamSearch.TouchScoring(model, touch)
        } else {
            null
        }
        val best = beam.search(
            romanized.walkSources(), composing.lowercase(), proximity, KEYED_SPELLING_WALK, beamWorkspace.get(),
            maxEdits = 1, touch = scoring, habits = editHabitsField, keys = keys,
        ).firstOrNull()
        val head = best?.let { it.word.substring(0, it.word.length - it.completedChars) }
        val spelled = when {
            head.isNullOrEmpty() -> composing
            head.length != composing.length -> head
            else -> String(CharArray(head.length) { i ->
                if (composing[i].isUpperCase() && composing[i].lowercaseChar() == head[i]) composing[i] else head[i]
            })
        }
        lastKeyedSpelling = KeyedSpelling(language, composing, touch, keys, gen, spelled)
        return spelled
    }

    private class KeyedSpelling(
        val language: String,
        val typed: String,
        val touch: List<TouchPoint?>?,
        val keys: KeySets?,
        val generation: Long,
        val spelled: String,
    )

    @Volatile
    private var lastKeyedSpelling: KeyedSpelling? = null

    /** See [phoneticFix]: the word that may take a space, and what else to offer. */
    private class PhoneticFix(val lead: String?, val offers: List<String>)

    /**
     * English-style autocorrect for a phonetic layout: [composing] read as a
     * mistyped romanized spelling, so `vako` finds `valo` and through it ভালো,
     * which no fold would reach. Null when there is nothing to say: too short
     * for a verdict, not letters, or a spelling somebody really writes.
     *
     * [head] is the reading it would replace and [rivalFrequency] the best the
     * word list can say for this buffer as typed. See [PhoneticCorrection] for
     * the verdict; this supplies the walk, the words before ([contextCount]:
     * pairs and triples, the user's and the corpus pack's) and what the verdict
     * has no way to know: that the buffer is an English word or one of the
     * user's own, or that the user took this correction back before.
     */
    @Suppress("ReturnCount")
    private fun phoneticFix(
        backend: PhoneticBackend,
        composing: String,
        head: String?,
        rivalFrequency: Int,
        previousWord: String?,
        previousWord2: String?,
    ): PhoneticFix? {
        val language = backend.scheme.languageId
        if (composing.length < PhoneticCorrection.MIN_LENGTH) return null
        if (!composing.all { it in 'a'..'z' || it in 'A'..'Z' }) return null
        val romanized = phoneticRomanized[language]?.takeUnless { it.isEmpty } ?: return null
        val typed = composing.lowercase()
        if (romanized.spells(typed)) return null
        val prev = previousWord?.lowered()?.takeIf { it.isNotEmpty() && language !in phoneticContextOff }
        val prev2 = previousWord2?.lowered()?.takeIf { it.isNotEmpty() }
        fun context(word: String) =
            prev?.let { contextBoost(contextCount(it, prev2, word.lowercase())) * PhoneticCorrection.CONTEXT_WEIGHT } ?: 0.0
        val ranked = PhoneticCorrection.merged(
            phoneticWalk(romanized, language, typed).spellings.mapNotNull { found ->
                val word = inContext(romanized.readingsOf(found.word), language, prev, prev2)
                    .firstOrNull { !suppressed(it) } ?: return@mapNotNull null
                PhoneticCorrection.Candidate(
                    word,
                    PhoneticCorrection.rank(romanized.spellingEvidence(found.word), found.editCost, context(word)),
                    found.editCost,
                    backend.index.frequencyOf(word),
                )
            },
        )
        val offers = ranked.asSequence().map { it.word }.filter { it != head }.take(PHONETIC_FIX_OFFERS).toList()
        val mayLead = phoneticAutocorrect && language !in phoneticSiblingsOff && head != null &&
            !dictionary.contains(typed) && !userLexicon.contains(typed) && !userLexicon.contains(head)
        val rival = PhoneticCorrection.rivalRank(rivalFrequency, head?.let(::context) ?: 0.0)
        val lead = PhoneticCorrection.leader(ranked, rival)?.word?.takeIf {
            mayLead && it != head && correctionStats.penalty(head.orEmpty(), it) == CorrectionStats.Penalty.NONE
        }
        return PhoneticFix(lead, offers)
    }

    /**
     * A Bengali stem's best native reading for [BengaliSuffixes.join], or null
     * when the stem is not a known word — a listed spelling, then a dictionary
     * sibling, then its literal reading only if the list holds it. The null is
     * what keeps an ending from being joined onto nonsense.
     */
    private fun bengaliStemReading(backend: PhoneticBackend, stem: String): String? {
        backend.listedForms(stem).firstOrNull()?.let { return it }
        backend.index.lookup(stem).firstOrNull()?.let { return it }
        val literal = backend.scheme.transliterate(stem)
        return literal.takeIf { backend.index.frequencyOf(it) > 0 }
    }

    /**
     * Desktop Avro's candidate list for [composing] typed on [languageId]'s
     * phonetic layout, at most [limit] words; see [PhoneticCandidates]. Empty
     * when [languageId] has no phonetic scheme.
     */
    fun phoneticCandidates(languageId: String, composing: String, limit: Int): List<String> {
        val backend = phoneticBackend(languageId) ?: return emptyList()
        val list = PhoneticCandidates.build(backend, composing, limit, avroDesktop, ::suppressed)
        val pick = phoneticPick(languageId, composing) ?: return list
        return (listOf(pick) + list).distinct().take(limit)
    }

    /**
     * [strip], a phonetic layout's list for a word typed on [languageId], with
     * a neural model's [readings] of that word joined in after the reading a
     * space commits; see [NeuralReadings]. The readings are put in the form
     * the language's word lists use, and any the user blacklisted or the
     * offensive filter holds back are left out. [strip] itself when
     * [languageId] has no phonetic scheme.
     *
     * With [lead] (the language's setting that lets the model choose the space
     * bar's word), a listed reading also takes the first place from a head
     * that is not a known word, unless the spelling map has an entry for
     * [composing]: see [NeuralReadings.leader].
     */
    fun withNeuralReadings(
        languageId: String,
        strip: List<String>,
        readings: List<String>,
        composing: String = "",
        lead: Boolean = false,
    ): List<String> {
        if (readings.isEmpty()) return strip
        val backend = phoneticBackend(languageId) ?: return strip
        val scheme = backend.scheme
        val words = readings.map(scheme.normalize).filterNot(::suppressed)
        return NeuralReadings.merge(
            strip,
            words,
            isNative = { w -> w.isNotEmpty() && w.all { scheme.isNative(it) || it == '\u200C' || it == '\u200D' } },
            isListed = { knownPhoneticWord(backend, it) },
            lead = lead && composing.isNotEmpty() && !backend.spellings.contains(composing) && !backend.spellsExactly(composing),
        )
    }

    /**
     * What a space writes for [composing] in place of [head], the reading it
     * was about to commit: the reading [withNeuralReadings] would have led the
     * strip with, or null to keep [head]. [readings] is asked for only when
     * the model could change anything (a native [head] that is not a known
     * word, and no spelling map entry), since getting them may mean waiting.
     * For the commit that comes before the strip was drawn with the model's
     * answer, so both agree.
     */
    fun neuralCommit(languageId: String, composing: String, head: String, readings: () -> List<String>): String? {
        if (composing.isEmpty() || head.isEmpty()) return null
        val backend = phoneticBackend(languageId) ?: return null
        if (backend.spellings.contains(composing) || backend.spellsExactly(composing) || knownPhoneticWord(backend, head)) return null
        val scheme = backend.scheme
        if (!head.all { scheme.isNative(it) || it == '\u200C' || it == '\u200D' }) return null
        val words = readings().map(scheme.normalize).filterNot(::suppressed)
        return NeuralReadings.leader(head, words) { knownPhoneticWord(backend, it) }
    }

    /** In [backend]'s word list, or one of the user's own words. */
    private fun knownPhoneticWord(backend: PhoneticBackend, word: String): Boolean =
        backend.index.frequencyOf(word) > 0 || userLexicon.contains(word)

    /**
     * The layout's own words for the strip: [phoneticSuggestions] with the
     * words the buffer is the start of ([phoneticCompletions]), or — with
     * the candidate list folded into the strip — its head (what a space
     * commits) followed by the candidate list in Avro's order.
     */
    private fun nativeReadings(
        backend: PhoneticBackend,
        composing: String,
        limit: Int,
        previousWord: String? = null,
        previousWord2: String? = null,
    ): List<String> {
        val ours = phoneticSuggestions(backend, composing, limit, previousWord, previousWord2)
        if (phoneticCandidateLists[backend.scheme.languageId] != PhoneticCandidateList.STRIP) {
            val completions = phoneticCompletions(backend, composing, ours, previousWord, previousWord2)
            if (completions.isEmpty()) return ours
            // #1557: a word the user has typed again and again (or added by
            // hand) comes straight after the head, the way a learned English
            // word completes from its first letters. Ranked by the list
            // alone it waited behind every reading of the buffer, and a word
            // the list lacks never got past them at all.
            val own = completions.filter { userLexicon.isEstablished(it, PHONETIC_OWN_WORD_MIN_COUNT) }
            val rest = if (own.isEmpty()) completions else completions.filterNot { it in own }
            return (ours.take(1) + own + byFrequency(backend.index, ours.drop(1), rest)).distinct().take(limit)
        }
        val depth = maxOf(limit, PHONETIC_CANDIDATE_STRIP_DEPTH)
        val avro = PhoneticCandidates.build(backend, composing, depth, avroDesktop, ::suppressed)
        return (ours.take(1) + avro + ours).distinct().take(limit)
    }

    /**
     * Words [composing] is the start of, for a phonetic layout's strip: those
     * of the list that begin with the buffer's reading (the rules' own and the
     * strip's head), and the user's own, commonest first and lifted by the
     * words before them the way [nativeCompletions] lifts them.
     *
     * The phonetic strip only ever read the buffer as a whole word, so a long
     * word had to be typed to its last letter: "bangl" offered nothing that
     * starts বাংল. On Dakshina's romanized Bengali the right word now shows a
     * letter or more early far more often; see `smart/suggestions.mdx`. The
     * head, what a space commits, never changes for it.
     */
    private fun phoneticCompletions(
        backend: PhoneticBackend,
        composing: String,
        readings: List<String>,
        previousWord: String?,
        previousWord2: String?,
    ): List<String> {
        val count = phoneticCompletionCount
        if (count <= 0 || readings.isEmpty() || composing.length < PHONETIC_COMPLETION_MIN_KEYS) return emptyList()
        val index = backend.index
        // A flat list (every word at one count) has nothing to rank by: its
        // completions would come in word order, a guess, not an offer. The
        // user's own words still have their counts (#1557).
        val listRanked = index.maxFrequency > 1
        val prefixes = LinkedHashSet<String>()
        prefixes.add(backend.scheme.transliterate(composing))
        prefixes.add(readings.first())
        val shown = readings.mapTo(HashSet()) { bengaliPrecomposed(it) }
        val scale = ln(1.0 + index.maxFrequency.coerceAtLeast(1))
        val scores = HashMap<String, Double>()
        for (prefix in prefixes) {
            if (prefix.length < PHONETIC_COMPLETION_MIN_LETTERS) continue
            // A list may hold ড় ঢ় য় either way; ask with both.
            for (form in listOf(prefix, bengaliPrecomposed(prefix), bengaliDecomposed(prefix)).distinct()) {
                if (listRanked) {
                    for (word in index.completions(form, NATIVE_COMPLETION_POOL)) {
                        if (word.length <= form.length) continue
                        scores.merge(word, ln(1.0 + index.frequencyOf(word)) / scale, ::maxOf)
                    }
                }
                for (learned in userLexicon.complete(WordKey.of(form), NATIVE_COMPLETION_POOL)) {
                    if (learned.word.length <= form.length) continue
                    val score = LEARNED_COMPLETION_FLOOR + ln(1.0 + learned.frequency) / LEARNED_COMPLETION_SCALE
                    scores.merge(displayForm(learned.word), score, ::maxOf)
                }
            }
        }
        if (scores.isEmpty()) return emptyList()
        val prev = previousWord?.lowered()?.takeIf { it.isNotEmpty() && !WordContext.isSentinel(it) }
        if (prev != null) {
            val prev2 = previousWord2?.lowered()?.takeIf { it.isNotEmpty() && !WordContext.isSentinel(it) }
            for (entry in scores.entries) {
                entry.setValue(entry.value + contextBoost(contextCount(prev, prev2, entry.key)))
            }
        }
        return scores.entries
            .sortedWith(compareByDescending<Map.Entry<String, Double>> { it.value }.thenBy { it.key })
            .asSequence()
            .map { it.key }
            .filter { bengaliPrecomposed(it) !in shown && !suppressed(it) }
            .take(count)
            .toList()
    }

    /**
     * [readings] and [completions] in one list, each keeping its own order: a
     * reading goes first unless the completion waiting is more than
     * [phoneticCompletionLead] times commoner. A reading of the whole buffer
     * that is a common word (তাঁর beside তার) keeps its chip; a bare
     * transliteration no list holds yields to any word the buffer begins.
     */
    private fun byFrequency(index: PhoneticIndex, readings: List<String>, completions: List<String>): List<String> {
        val out = ArrayList<String>(readings.size + completions.size)
        var r = 0
        var c = 0
        while (r < readings.size || c < completions.size) {
            val takeReading = c >= completions.size || (
                r < readings.size &&
                    index.frequencyOf(readings[r]) * phoneticCompletionLead >= index.frequencyOf(completions[c])
                )
            if (takeReading) out.add(readings[r++]) else out.add(completions[c++])
        }
        return out
    }

    /** [word] with ড় ঢ় য় as consonant and nukta, the other way a list may spell them. */
    private fun bengaliDecomposed(word: String): String = word
        .replace("\u09DC", "\u09A1\u09BC")
        .replace("\u09DD", "\u09A2\u09BC")
        .replace("\u09DF", "\u09AF\u09BC")

    /** [word] with ড় ঢ় য় as one code point each, the way Avro writes them. */
    private fun bengaliPrecomposed(word: String): String = word
        .replace("\u09A1\u09BC", "\u09DC")
        .replace("\u09A2\u09BC", "\u09DD")
        .replace("\u09AF\u09BC", "\u09DF")

    /** How many words [phoneticCompletions] offers; 0 offers none. */
    @Volatile
    var phoneticCompletionCount: Int = PHONETIC_COMPLETIONS

    /** Tuning hook for [byFrequency]'s lead. */
    @Volatile
    var phoneticCompletionLead: Double = PHONETIC_COMPLETION_LEAD

    /**
     * What a space commits for [composing] on [languageId]'s phonetic layout,
     * and what it would have committed in the other script.
     *
     * @param output the text the space bar writes
     * @param script the script [output] is in
     * @param alternate the other script's best, or null when there is none
     *        worth a flip (see [PhoneticScriptVerdict.Verdict.contested])
     * @param uncorrected what [output] stands in for when it is a correction
     *        ([phoneticFix]): the reading that goes in if the correction may
     *        not, and what the field holds until the space. Null otherwise.
     */
    class PhoneticCommit(
        val output: String,
        val script: PhoneticScript,
        val alternate: String?,
        val uncorrected: String? = null,
    )

    /**
     * The commit for [composing], without the strip around it: no fuzzy walk,
     * so it is cheap enough for the composing preview and a synchronous commit.
     * The head of [suggest]'s list for the same buffer is always [PhoneticCommit.output]
     * — both ask [scriptVerdict] — which is what lets the preview show it early.
     */
    fun phoneticCommit(
        languageId: String,
        composing: String,
        previousWord: String? = null,
        previousWord2: String? = null,
    ): PhoneticCommit? {
        val backend = phoneticBackend(languageId) ?: return null
        if (composing.isEmpty()) return null
        val readings = phoneticReadings(backend, composing, 1, previousWord, previousWord2)
        val native = readings.words.firstOrNull() ?: backend.scheme.transliterate(composing)
        if (!phoneticMixing) {
            return PhoneticCommit(native, PhoneticScript.NATIVE, alternate = null, uncorrected = readings.uncorrected)
        }
        val verdict = scriptVerdict(backend, composing, previousWord)
        val latin = latinForm(composing)
        return if (verdict.script == PhoneticScript.LATIN) {
            PhoneticCommit(latin, PhoneticScript.LATIN, native.takeIf { verdict.contested })
        } else {
            PhoneticCommit(native, PhoneticScript.NATIVE, latin.takeIf { verdict.contested }, readings.uncorrected)
        }
    }

    /** Which script a space would commit [composing] in; see [phoneticCommit]. */
    fun phoneticScript(languageId: String, composing: String, previousWord: String? = null): PhoneticScript {
        val backend = phoneticBackend(languageId) ?: return PhoneticScript.NATIVE
        if (!phoneticMixing || composing.isEmpty()) return PhoneticScript.NATIVE
        return scriptVerdict(backend, composing, previousWord).script
    }

    /**
     * The English a space would commit for [composing], or null when it would
     * commit the layout's own script. The composing preview's question, asked
     * on the main thread at every keystroke, so it stops at the verdict and
     * never builds the native list [phoneticCommit] needs for its alternate.
     */
    fun phoneticLatinPreview(languageId: String, composing: String, previousWord: String? = null): String? =
        if (phoneticScript(languageId, composing, previousWord) == PhoneticScript.LATIN) {
            latinForm(composing)
        } else {
            null
        }

    /**
     * The keys of a word on a layout that spells its words outright (Khipro),
     * written as typed, for a strip chip of their own (#594): an English word
     * no list knows (a name, a brand, slang) can still go in as typed. Null
     * when the keys are not letters alone, or when English is not mixed in on
     * this layout ([phoneticAutoEnglish], with English among the language's
     * secondaries), which keeps the strip as it was for everyone else.
     */
    fun completionLiteral(roman: String): String? {
        if (!phoneticMixing || !phoneticAutoEnglish) return null
        if (roman.isEmpty() || !roman.all { it in 'a'..'z' || it in 'A'..'Z' }) return null
        return latinForm(roman)
    }

    /**
     * The English a space should commit for [roman] on a layout whose keys
     * spell the word outright (Khipro, #487), or null when it should commit
     * [composed], the layout's own reading.
     *
     * Such a layout has no reading to weigh, so this is a plain rule and not
     * [PhoneticScriptVerdict]: the keys are an English word, and what they
     * spell in the layout's script is no word its list or the user knows.
     * `hello` is English and হেল্লো is nothing; `ami` is আমি and stays.
     * Under the same switches as the phonetic layouts' ([phoneticAutoEnglish],
     * with English among the language's secondaries).
     */
    fun completionLatin(languageId: String, roman: String, composed: String): String? {
        if (!phoneticMixing || !phoneticAutoEnglish) return null
        if (roman.length < 2 || !roman.all { it in 'a'..'z' || it in 'A'..'Z' }) return null
        if (roman.drop(1).any { it.isUpperCase() }) return null
        val lower = roman.lowercase()
        if (suppressed(lower)) return null
        val english = dictionary.contains(lower) ||
            (userLexicon.contains(lower) && userLexicon.languageOf(lower) == EN)
        if (!english) return null
        val index = phoneticBackend(languageId)?.index ?: return null
        val native = index.frequencyOf(composed) > 0 || index.frequencyOf(WordKey.surface(composed)) > 0 ||
            userLexicon.contains(WordKey.of(composed))
        return if (native) null else latinForm(roman)
    }

    /**
     * English words that begin with [roman], for a conversion layout's
     * candidate strip (#633): pinyin and romaji are typed on the same letters
     * as English, so with English among the language's secondaries the strip
     * can offer `hello` beside what the reading converts to.
     *
     * Completions only, from the English list alone. The letters are a reading
     * first, so a correction of them into English would be a guess about a
     * word nobody was spelling. Best first, the word itself ahead of longer
     * ones; empty unless English is mixed in on this language.
     */
    fun englishCompletions(roman: String, limit: Int): List<String> {
        if (!phoneticMixing || limit <= 0) return emptyList()
        if (roman.length < 2 || !roman.all { it in 'a'..'z' || it in 'A'..'Z' }) return emptyList()
        val lower = roman.lowercase()
        val found = beam.search(dictionarySources(EN), lower, proximity, limit, beamWorkspace.get(), maxEdits = 0)
            .asSequence()
            .filter { it.edits == 0 && !suppressed(it.word) }
            .map { it.word }
            .toMutableList()
        // What this user taught the English layout: a name, a brand, slang no
        // list holds. Ahead of the list, whose words they never asked for by
        // name (#1033). Untagged words belong to every language.
        val own = userLexicon.complete(lower, limit).map { it.word }.filter { word ->
            !suppressed(word) && userLexicon.languageOf(word).let { it == null || it == EN }
        }
        found.addAll(0, own)
        // The word as typed is the likeliest reading of an English word, and
        // the walk ranks it by frequency like any other.
        if (found.removeAll { it.equals(lower, ignoreCase = true) }) found.add(0, lower)
        return found.distinctBy { it.lowercase() }.take(limit).map { displayForm(it) }
    }

    /** An English chip on a conversion strip was picked: the pick counts, once, as an English word (#1033). */
    fun learnEnglishPick(word: String) {
        if (userLexicon.learnWord(word, count = 1, langId = EN)) generation.incrementAndGet()
    }

    /**
     * The user took [script] for [spelling] where the verdict had chosen the
     * other one: the chip, or the backspace that flips a commit. Remembered
     * per spelling, so the same word is not got wrong the same way twice.
     */
    fun recordScriptChoice(languageId: String, spelling: String, script: PhoneticScript) {
        scriptChoices.record(languageId, spelling, script)
        generation.incrementAndGet()
    }

    /** The buffer as an English word: as typed, or in the case the user's own lexicon keeps it in. */
    private fun latinForm(composing: String): String = displayForm(composing)

    @Volatile
    private var scriptVerdictCache: Pair<String, PhoneticScriptVerdict.Verdict>? = null

    private fun scriptVerdict(
        backend: PhoneticBackend,
        composing: String,
        previousWord: String?,
    ): PhoneticScriptVerdict.Verdict {
        if (!phoneticAutoEnglish) return NATIVE_UNCONTESTED
        return readScript(backend, composing, previousWord)
    }

    /**
     * Which script [composing] reads as, whether or not a space is allowed to
     * act on it: [scriptVerdict] without the auto-English gate. The fixed strip
     * asks it to decide which language leads its suggestions, which is a
     * question about the word, not about what the space bar may do.
     */
    private fun readScript(
        backend: PhoneticBackend,
        composing: String,
        previousWord: String?,
    ): PhoneticScriptVerdict.Verdict {
        // A romanization is letters. Anything else in the buffer is the
        // scheme's own notation, and so is a capital past the first: Avro's T,
        // D, N and O are letters in their own right, and nobody reaches for
        // shift in the middle of an English word.
        if (!composing.all { it in 'a'..'z' || it in 'A'..'Z' }) return NATIVE_UNCONTESTED
        if (composing.drop(1).any { it.isUpperCase() }) return NATIVE_UNCONTESTED
        val cacheKey = "${backend.scheme.languageId}:${generation.get()}:$composing:${previousWord.orEmpty()}"
        scriptVerdictCache?.let { (key, verdict) -> if (key == cacheKey) return verdict }
        val verdict = PhoneticScriptVerdict.decide(scriptEvidence(backend, composing, previousWord))
        scriptVerdictCache = cacheKey to verdict
        return verdict
    }

    private fun scriptEvidence(
        backend: PhoneticBackend,
        composing: String,
        previousWord: String?,
    ): PhoneticScriptVerdict.Evidence {
        val lower = composing.lowered()
        val languageId = backend.scheme.languageId
        val index = backend.index
        // The language's own: a listed spelling or the rules' reading being a
        // dictionary word is exact; a fold sibling is a looser claim.
        val forms = backend.spellings.lookup(composing).filterNot(::suppressed)
        val loanword = forms.isNotEmpty() && backend.spellings.isLoanword(composing)
        // English: the bundled list, or a word the user has taught the
        // keyboard under English. A word on the never-suggest list is not one
        // the keyboard volunteers in either script.
        val latin = when {
            suppressed(lower) -> null
            dictionary.contains(lower) ->
                PhoneticScriptVerdict.commonness(dictionary.frequencyOf(lower), englishMaxFrequency())
            userLexicon.contains(lower) && userLexicon.languageOf(lower) == EN -> LEARNED_LATIN_COMMONNESS
            // A loanword the bundled list is too old to have (`wifi`): its
            // place on the loanword list says it is English, and about as
            // common as the others there, which is what a taught word gets.
            loanword && backend.scheme.isEnglishLoanword(lower) -> LEARNED_LATIN_COMMONNESS
            else -> null
        }
        val exact = maxOf(
            forms.maxOfOrNull { index.frequencyOf(it) } ?: 0,
            index.frequencyOf(backend.scheme.transliterate(composing)),
        )
        val folded = index.matchStrength(composing)
        val native = when {
            exact > 0 || folded > 0 -> maxOf(
                PhoneticScriptVerdict.commonness(exact, index.maxFrequency),
                PhoneticScriptVerdict.foldOnly(PhoneticScriptVerdict.commonness(folded, index.maxFrequency)),
            )
            forms.isNotEmpty() && !loanword -> PhoneticScriptVerdict.UNRANKED_LISTED
            else -> null
        }
        val shares = if (fieldDetectionShift > 0.0) fieldMix.shares() else null
        val context = shares?.let {
            (it.shareOf(EN) - it.shareOf(languageId)) * it.ramp *
                (fieldDetectionShift / FIELD_SHIFT_BALANCED).coerceAtMost(1.0)
        } ?: 0.0
        val prev = previousWord?.lowered()?.takeIf { it.isNotEmpty() }
        // Which way the word before pulls. A pair English writes (`i am`,
        // `how are`) against a pair the language's own context knows for the
        // reading it would commit; both known and they cancel. The sentence
        // start counts only through the user's own habit: the bundled openers
        // list `Are` and `So`, and আরে opens a Bangla message as readily.
        var pair = 0
        if (prev != null && latin != null && englishPair(prev, lower)) pair++
        if (prev != null && native != null) {
            val reading = phoneticSuggestions(backend, composing, 1, previousWord).firstOrNull()
            if (reading != null && nativePair(prev, reading)) pair--
        }
        return PhoneticScriptVerdict.Evidence(
            latinCommonness = latin,
            nativeCommonness = native,
            loanword = loanword,
            contextDelta = context,
            choice = scriptChoices.choiceFor(languageId, lower),
            pair = pair,
            afterEnglish = prev != null && !WordContext.isSentinel(prev) &&
                dictionary.contains(prev) && !backend.spellings.isLoanword(prev),
            pronoun = composing == "I",
        )
    }

    private fun englishPair(prev: String, word: String): Boolean {
        if (userLexicon.bigramCount(prev, word) > 0) return true
        if (WordContext.isSentinel(prev)) return false
        return seedBigrams.nextWords(prev).any { it.equals(word, ignoreCase = true) } ||
            secondaryEnglishNgramPack.bigramCount(prev, word) > 0
    }

    private fun nativePair(prev: String, reading: String): Boolean =
        userLexicon.bigramCount(prev, reading) > 0 ||
            (!WordContext.isSentinel(prev) && ngramPack.bigramCount(prev, reading) > 0)

    @Volatile
    private var englishMaxCache: Pair<WordSource, Int>? = null

    /** The top frequency of the English list, the scale its words are read against. */
    private fun englishMaxFrequency(): Int {
        val source = dictionary
        englishMaxCache?.let { (cached, max) -> if (cached === source) return max }
        val max = source.walkers().maxOfOrNull { it.maxSubtree(it.root) } ?: 0
        englishMaxCache = source to max
        return max
    }

    /**
     * The strip of a phonetic layout that English is mixed into. Its head is
     * always what a space commits ([phoneticCommit]); the rest follows the
     * language the field is being written in.
     *
     *  - The layout's own script leads and the field is not English: the list
     *    is what it always was, with the buffer as typed pinned to the last
     *    visible chip. One tap writes any word in Latin letters, and the
     *    siblings a Bengali typist actually reaches for keep their places.
     *  - The field has turned English but the commit has not (auto-English is
     *    off): the native word stays first, because that is what the space bar
     *    does, and English takes the rest.
     *  - English leads: the buffer, its completions, and the native word pinned
     *    where the Latin one would have been.
     *
     * [latinCompletions] is the ordinary walk, and is only run where English
     * has chips to fill — a Bengali sentence costs what it always cost.
     */
    private fun phoneticStrip(
        backend: PhoneticBackend,
        composing: String,
        previousWord: String?,
        previousWord2: String?,
        limit: Int,
        slots: Int,
        latinCompletions: () -> List<String>,
    ): List<String> {
        // Never empty: with every reading on the never-suggest list the rules'
        // own is still what a space commits, and the head has to say so.
        val native = nativeReadings(backend, composing, limit, previousWord, previousWord2)
            .ifEmpty { listOf(backend.scheme.transliterate(composing)) }
        val literal = latinForm(composing)
        val latinLeads = scriptVerdict(backend, composing, previousWord).script == PhoneticScript.LATIN
        val pin = (slots - 1).coerceIn(1, maxOf(1, limit - 1))
        if (!latinLeads && detectedLanguageId() != EN) {
            return pinned(native, literal, pin).take(limit)
        }
        val latin = LinkedHashSet<String>()
        latin.add(literal)
        for (word in latinCompletions()) {
            if (!word.equals(literal, ignoreCase = true)) latin.add(word)
        }
        val ordered = if (latinLeads) {
            val top = native.firstOrNull()
            val head = if (top == null) latin.toList() else pinned(latin.toList(), top, pin)
            head + native.drop(1)
        } else {
            native.take(1) + latin + native.drop(1)
        }
        return ordered.distinct().take(limit)
    }

    /**
     * The strip of a phonetic layout set to keep its first two chips still:
     * the buffer as typed in Latin letters, then the rules' own reading of it
     * (Avro's `ami` → আমি, letter for letter, before any dictionary has a
     * say), then [source]'s suggestions. The two never trade places and never
     * leave, so a tap on the left is always the English and the one beside it
     * always the transliteration.
     *
     * The head is therefore not what a space commits here; the caller asks
     * [phoneticCommit] for that instead of reading it off the list.
     */
    private fun fixedPhoneticStrip(
        backend: PhoneticBackend,
        composing: String,
        previousWord: String?,
        previousWord2: String?,
        limit: Int,
        slots: Int,
        source: PhoneticStripSource,
        latinCompletions: () -> List<String>,
    ): List<String> {
        val literal = latinForm(composing)
        val reading = backend.scheme.transliterate(composing)
        val fixed = listOf(literal, reading).distinct()
        fun isFixed(word: String) = word == reading || word.equals(literal, ignoreCase = true)
        val want = limit + fixed.size
        val native = { nativeReadings(backend, composing, want, previousWord, previousWord2).filterNot(::isFixed) }
        val english = { englishCompletions(composing, want, latinCompletions).filterNot(::isFixed) }
        val rest = when (source) {
            PhoneticStripSource.NATIVE -> native()
            PhoneticStripSource.ENGLISH -> english()
            PhoneticStripSource.SMART -> {
                val englishLeads = detectedLanguageId() == EN ||
                    readScript(backend, composing, previousWord).script == PhoneticScript.LATIN
                val (lead, other) = if (englishLeads) english() to native() else native() to english()
                // The other language's best on the last chip on screen, as the
                // ordinary mixed strip pins it; with a single free chip there
                // is no room, and the leader keeps it.
                val visible = slots - fixed.size
                val top = other.firstOrNull()
                if (top != null && visible >= 2) {
                    pinned(lead, top, visible - 1) + other.drop(1)
                } else {
                    lead + other
                }
            }
        }
        return (fixed + rest).distinct().take(limit)
    }

    /**
     * English words for [composing] typed on a phonetic layout: [walk], the
     * ordinary fuzzy walk, and — when English is not among the layout's
     * secondary languages, so the walk has only the user's own words to read —
     * the bundled English list by prefix, so that picking English for the
     * fixed strip is never picking an empty one.
     */
    private fun englishCompletions(composing: String, limit: Int, walk: () -> List<String>): List<String> {
        // Avro's own notation (`,,` for a hasant, `^` for a chandrabindu) and
        // digits spell no English word; asking the dictionary would only
        // answer a question nobody typed.
        if (!composing.all { it in 'a'..'z' || it in 'A'..'Z' }) return emptyList()
        val words = LinkedHashSet<String>()
        words.addAll(walk())
        if (!phoneticMixing) {
            for (s in dictionary.complete(composing.lowercase(), limit)) {
                words.add(matchCase(composing, displayForm(s.word)))
            }
        }
        return words.asSequence().filterNot(::suppressed).take(limit).toList()
    }

    /** [list] with [item] at index [at], or at the end when the list is shorter. */
    private fun pinned(list: List<String>, item: String, at: Int): List<String> {
        val rest = list.filterNot { it == item }
        val index = at.coerceAtMost(rest.size)
        return rest.subList(0, index) + item + rest.subList(index, rest.size)
    }

    /**
     * [word] is the user's own, learned under a language that is neither the
     * one being typed nor one riding beside it, and no list in use holds it.
     * Untagged words belong to every language.
     */
    private fun learnedElsewhere(word: String): Boolean {
        val tag = userLexicon.languageOf(word) ?: return false
        if (tag == primaryLanguageId || tag == detectedLanguageId()) return false
        if (secondaryDictionaries.any { it.langId == tag }) return false
        if (tag == EN && (englishSources || englishAsSecondary)) return false
        return !inDictionaries(word.lowercase())
    }

    /**
     * [word] is [learnedElsewhere], a word the keyboard learned from typing,
     * under a language the user then chose for it by hand
     * ([UserLexicon.setLanguage], the personal dictionary's Move to
     * language). That is the user saying whose word it is, so the other
     * languages do not offer it at all: where a word merely typed under
     * another language is damped, this one is left out of the strip, the
     * glide and the next-word guesses until its own language is in use.
     *
     * Not a word the user added: the keyboard's own Add files that under
     * the language on screen without asking, and a name added on the
     * English keyboard is still wanted on the German one. Those keep the
     * damp.
     */
    private fun filedElsewhere(word: String): Boolean =
        learnedElsewhere(word) && userLexicon.isLanguagePinned(word) && !userLexicon.isAddedByHand(word)

    private fun nextWords(
        previousWord: String?,
        previousWord2: String?,
        limit: Int,
        previousWord3: String? = null,
    ): List<String> {
        val reach = nextWordReach
        if (reach == NextWordReach.OFF) return emptyList()
        val ordered = LinkedHashSet<String>()
        if (previousWord != null) appNextWords?.let { ordered.addAll(it(previousWord)) }
        ordered.addAll(followerOrder(previousWord, previousWord2, previousWord3, limit, personal = reach.personalOnly))
        // What follows the last word in its other Vietnamese tone style.
        previousWord?.lowered()?.let(::toneTwin)?.let { twin ->
            ordered.addAll(followerOrder(twin, previousWord2, previousWord3, limit, personal = reach.personalOnly))
        }
        if (ordered.isEmpty()) return emptyList()
        val atStart = WordContext.isSentinel(previousWord)
        var result = ordered.asSequence()
            .filterNot(::suppressed)
            // Belt and braces: the sentence-start sentinel is context, never
            // an offer — nothing should ever have learned it as a follower.
            .filterNot { WordContext.isSentinel(it) }
            // A sentence start has no words to say which language comes
            // next, so the one on screen does: a sentence opener learned
            // while typing a language not in use now waits for that
            // language (#1337: "don't" and "Home" on an empty German field).
            // Anywhere else, only a word filed under its language by hand.
            .filterNot { if (atStart) learnedElsewhere(it) else filedElsewhere(it) }
            .take(limit)
            .toList()
        // Formal fields: chat-speak yields its slot when anything else is
        // on offer (order-based here — this path carries no scores).
        if (register == Register.FORMAL) {
            result = result.sortedBy { it.lowercase() in RegisterVocabulary.informal }
        }
        // The user's rank adjustments (#99), order-based like the register
        // above: a lifted follower leads, a sunk one trails, ties keep their
        // source order.
        if (rankOffsets.isNotEmpty()) {
            result = result.sortedByDescending { rankOffsets[it.lowercase()] ?: 0 }
        }
        // Last, so nothing above has to reason about case: the ordering, the
        // sentinel filter and the blacklist all work on keys. The set above
        // holds keys from the lexicon beside surface spellings from the
        // contacts ("boston" and "Boston"), and restoring the capital makes
        // them one word — so the fold comes after the restore (#172).
        return result.map { spellingAfter(previousWord, displayForm(it)) }.distinctBy(WordKey::of)
    }

    /**
     * Every word expected after [previousWord], best evidence first and
     * unfiltered: what [nextWords] offers on an empty buffer, and what
     * [carryFollowers] keeps on the strip once letters are typed. Empty with
     * no word before. [personal] keeps the user's own pairs and triples,
     * contacts, the context model and [largeNextWords], leaving out
     * skip-grams, the corpus pack and the seed pairs. [large] false leaves
     * [largeNextWords] out too.
     */
    private fun followerOrder(
        previousWord: String?,
        previousWord2: String?,
        previousWord3: String?,
        limit: Int,
        personal: Boolean = false,
        large: Boolean = true,
    ): LinkedHashSet<String> {
        val prev = previousWord?.lowered() ?: return LinkedHashSet()
        val opening = WordContext.isSentinel(prev)
        // What the user's own typing expects, best first.
        val habits = LinkedHashSet<String>()
        var lead: String? = null
        // Most specific first: the two-word context, when known, beats the
        // bigram tail ("I was" -> "going" over everything "was" alone knows).
        previousWord2?.lowered()?.let { prev2 ->
            // All of them, so the share [NextWordOrder.lead] needs is of everything typed there.
            val triples = userLexicon.nextWordsAfter(prev2, prev, maxOf(limit, TRIPLE_POOL))
            lead = NextWordOrder.lead(triples) { userLexicon.trigramCount(prev2, prev, it) }
            habits.addAll(triples.take(limit))
        }
        // Learned bigrams next — the user's own phrases beat the corpus and
        // the bundled seed pairs. A pair typed once is not a phrase yet: it
        // waits behind what the corpus expects ([once], below), or every word
        // ever typed after `the` would lead the strip after `the` for good.
        // Typing with learning on, the strip named the next word less often
        // than with it off (23% against 28% of words) until this held them
        // back. A triple typed once stays ahead of the pairs: two words of
        // context are seldom a coincidence.
        val once = ArrayList<String>()
        for (word in userLexicon.nextWords(prev, limit)) {
            if (word in habits || userLexicon.bigramCount(prev, word) >= PERSONAL_PAIR_HABIT) {
                habits.add(word)
            } else {
                once.add(word)
            }
        }
        // A contact's name chains through the strip: "Wasi" offers "Mollik".
        habits.addAll(contacts.nextWords(prev))
        // So does a passage from the clipboard or a note (#1453), once two of
        // its words are typed, or one no list holds.
        if (!passages.isEmpty) habits.addAll(passages.nextWords(previousWord2?.lowered(), prev) { inDictionaries(it) })
        // What the models expect after the sentence so far. The larger one's
        // first, when it has answered for this sentence: it beat the context
        // model on sentences neither had seen.
        val model = LinkedHashSet<String>()
        if (large) largeNextWords?.let { model.addAll(it.after(sentence, prev)) }
        var modelSure = false
        contextModel?.let {
            for ((word, logprob) in it.topWords(limit)) {
                model.add(word)
                if (logprob >= CommonEndings.SURE) modelSure = true
            }
        }
        // The two take turns ([NextWordOrder]). A sentence's first word has
        // nothing for a model to read, so there the habits stay in front.
        val blended = if (opening) habits else NextWordOrder.blend(lead, habits, model)
        // An English phrase nearly everyone ends one way ("I love you" ->
        // "too") goes first while the context model is unsure, behind the
        // user's own strong habit ([CommonEndings]).
        val ordered = if (opening || personal || modelSure || !englishSources) {
            blended
        } else {
            CommonEndings.ahead(blended, lead, CommonEndings.after(previousWord3?.lowered(), previousWord2?.lowered(), prev))
        }
        // The user's own gappy habits (#195): what has followed the word two
        // back one word later, then the word three back two words later —
        // "how can someone" still offers "help". Personal, so above the
        // corpus and the seeds; gappy, so below every direct follower, and
        // never carried into a typed word's strip.
        if (!personal) {
            previousWord2?.lowered()?.let { prev2 ->
                ordered.addAll(userLexicon.skip1Followers(prev2, limit))
            }
            previousWord3?.lowered()?.let { prev3 ->
                ordered.addAll(userLexicon.skip2Followers(prev3, limit))
            }
        }
        // At a sentence's start, the models' words come here. Either way they
        // are before the corpus pack, which the context model reads the same
        // text as, and reads further back into the sentence than.
        ordered.addAll(model)
        if (personal) {
            ordered.addAll(once)
            return ordered
        }
        // Corpus n-grams (downloaded pack): below the user's habits, above
        // the bundled seeds they supersede. The trigram context first.
        if (!ngramPack.isEmpty) {
            previousWord2?.lowered()?.let { prev2 ->
                ordered.addAll(ngramPack.nextWordsAfter(prev2, prev, limit))
            }
            ordered.addAll(ngramPack.nextWords(prev, limit))
        }
        // Seed bigrams are English pairs; they only cold-start English modes.
        // A sentence's first word has no pack to speak for it, so there the
        // seeds are the corpus and go in ahead of the pairs typed once; every
        // other language has its own openers for the same place. Without
        // them the first word of every French, Portuguese or Turkish sentence
        // was predicted 0% of the time on the typing test.
        if (opening) {
            if (englishSources) {
                ordered.addAll(seedBigrams.nextWords(prev))
            } else {
                ordered.addAll(sentenceOpeners[primaryLanguageId])
            }
        }
        ordered.addAll(once)
        if (englishSources && !opening) ordered.addAll(seedBigrams.nextWords(prev))
        // English riding as a secondary: after one of its words the primary's
        // pack has nothing to say (`hello` on Avro), so English's own context
        // answers instead. Only after a word English owns, so it never talks
        // over the primary's followers.
        if (englishAsSecondary && !englishSources && dictionary.contains(prev)) {
            val englishPack = secondaryEnglishNgramPack
            if (!englishPack.isEmpty) {
                previousWord2?.lowered()?.let { prev2 ->
                    ordered.addAll(englishPack.nextWordsAfter(prev2, prev, limit))
                }
                ordered.addAll(englishPack.nextWords(prev, limit))
            }
            ordered.addAll(seedBigrams.nextWords(prev))
        }
        // A word joined with hyphens that no pair knows whole (French
        // `fais-moi`, `pourrait-il`) is followed by what follows its last
        // part: the pairs were counted over `moi` and `il`.
        if (ordered.size < limit && '-' in prev) {
            val tail = prev.substringAfterLast('-')
            if (tail.isNotEmpty()) {
                ordered.addAll(userLexicon.nextWords(tail, limit))
                if (!ngramPack.isEmpty) ordered.addAll(ngramPack.nextWords(tail, limit))
            }
        }
        // Skip-gram rescue: an unknown prev (a just-typed name, a typo) has
        // no followers anywhere and the strip would go quiet. Treat it as
        // transparent and backfill from the word before it — "met Priya"
        // still offers what tends to follow "met". Appended after every
        // direct source, so genuine followers of prev always rank first.
        if (ordered.size < limit && previousWord2 != null) {
            val prev2 = previousWord2.lowered()
            ordered.addAll(userLexicon.nextWords(prev2, limit))
            if (!ngramPack.isEmpty) ordered.addAll(ngramPack.nextWords(prev2, limit))
        }
        return ordered
    }

    /**
     * Keeps the words the empty strip predicted on the strip while the keys
     * still spell their start: `dujon` offered after `cholo` stays once `d`
     * is typed. The walk ranks a one- or two-letter prefix by frequency
     * alone, so a follower outside its top [WALK_K] never reached [merged],
     * and no context boost could bring back a word that was not there.
     *
     * Up to [NextWordReach.carry] (3 by default) of the first
     * [FOLLOWER_POOL] followers that continue [lower] go in, in the
     * followers' own order, [FOLLOWER_LEAD] above the best of the rest. Only
     * the user's own pairs and triples, contacts and the context model are
     * carried, short of [NextWordReach.MORE]. On the typing harness the corpus pack's
     * followers, right about one time in eight, cost a new user up to 2 of
     * every 100 keystrokes the strip saved; the user's own saved up to 2 more
     * and cost nothing anywhere. A word typed in full that a list knows
     * keeps its place ahead of them. Strip only: autocorrect never reads
     * [merged].
     */
    private fun carryFollowers(
        lower: String,
        known: Boolean,
        merged: HashMap<String, Double>,
        previousWord: String?,
        previousWord2: String?,
        previousWord3: String?,
        visible: Int = 0,
    ) {
        if (previousWord == null) return
        // The user's next-word reach moves the two knobs this has
        // always had: how many followers carry, and whether the corpus pack's
        // are among them. NORMAL is the measured default described above.
        val reach = nextWordReach
        if (reach.carry == 0) return
        val key = WordKey.of(lower)
        if (key.isEmpty()) return
        // The words the empty strip was showing a keystroke ago come first,
        // whichever source predicted them: a word offered before any letter
        // and then taken away by the first letter of it reads as the strip
        // changing its mind for no reason. The corpus pack's deeper followers
        // still stay out below MORE; only its [visible] best, the ones the
        // user was looking at, ride along.
        val shown = if (visible > 0) {
            nextWords(previousWord, previousWord2, maxOf(visible, SHOWN_FOLLOWER_ASK), previousWord3).take(visible)
        } else {
            emptyList()
        }
        val carried = (
            shown.asSequence() + followerOrder(
                previousWord, previousWord2, previousWord3, FOLLOWER_POOL,
                // The larger model's words ride along only where they were shown.
                personal = reach.carryPersonalOnly, large = false,
            ).asSequence().map { inToneStyle(it) }
            )
            .filter { val k = WordKey.of(it); k.length > key.length && k.startsWith(key) }
            .filterNot { WordContext.isSentinel(it) || suppressed(it) }
            .distinctBy(WordKey::of)
            .take(reach.carry)
            .toList()
        if (carried.isEmpty()) return
        var typedScore = Double.NEGATIVE_INFINITY
        var anchor = Double.NEGATIVE_INFINITY
        for ((word, score) in merged) {
            if (WordKey.of(word) == key) typedScore = maxOf(typedScore, score) else anchor = maxOf(anchor, score)
        }
        if (anchor == Double.NEGATIVE_INFINITY) anchor = if (typedScore.isFinite()) typedScore else 0.0
        carried.forEachIndexed { i, word ->
            merged.merge(word, anchor + FOLLOWER_LEAD - i * FOLLOWER_STEP, ::maxOf)
        }
        // A word typed in full that a list knows keeps its place ahead of
        // them. It is lifted over the followers rather than the followers
        // held under it: letters that happen to spell a rare word on the way
        // to a common one (`su` on the way to *suis*, `pou` to *pouvez*) rank
        // under a dozen completions, and a follower held below that left the
        // strip one keystroke after the strip itself had predicted it.
        //
        // Only a word in the running, though: one within [TYPED_NEAR_LEAD] of
        // the best of the rest. Letters that spell a rare listed word on the
        // way to a common one (Polish `si`, an acronym, on the way to *się*;
        // Romanian `n` on the way to *nu*) are a prefix first, and lifting
        // them put the acronym ahead of the word the strip had just
        // predicted. Such a word goes in right behind the first follower.
        if (known && typedScore.isFinite()) {
            val first = anchor + FOLLOWER_LEAD
            val lead = if (typedScore >= anchor - TYPED_NEAR_LEAD) first + FOLLOWER_STEP else first - FOLLOWER_STEP / 2
            for (entry in merged.entries) {
                if (entry.value < lead && WordKey.of(entry.key) == key) entry.setValue(lead)
            }
        }
    }

    /**
     * What should happen to a word on commit.
     *
     * [apply] is a silent replacement, the only outcome autocorrect had before.
     * [offer] is a candidate that came close to that bar without clearing it,
     * for the caller to put on the strip as a chip. The two are never both set:
     * a correction confident enough to apply is not also asked about.
     *
     * An offer costs a wrong guess nothing, which is the point. The silent
     * gate has to be conservative because getting it wrong rewrites what
     * somebody wrote, so everything just short of it used to be thrown away.
     */
    data class CorrectionDecision(
        val apply: String? = null,
        val offer: String? = null,
        /**
         * How far [apply] cleared the confidence gate, 0 (sitting exactly on
         * the bar) to 1 (two independent sources naming the same word, or a
         * margin far past what was asked for). 0 when nothing is applied.
         */
        val certainty: Double = 0.0,
        /**
         * How far [apply] strays from what was typed, 0 (a neighbouring-key
         * slip in a short word) to 1 (a letter no fat finger explains, or a
         * word split in two). 0 when nothing is applied.
         */
        val complexity: Double = 0.0,
    ) {
        /**
         * How unremarkable this correction is: near 1 for one the user will
         * not think twice about, near 0 for one worth a second look.
         *
         * The two halves are independent reasons to look twice, so they
         * multiply rather than average: a sure fix to a plain typo is
         * obvious, and either an unsure one *or* a far-reaching one stops
         * being obvious no matter how good the other half is.
         *
         * 0 when nothing was applied, which is what the callers that only
         * ever ask about a correction that fired want anyway.
         */
        val obviousness: Double get() = certainty * (1.0 - complexity)
    }

    /**
     * The correction [word] should be silently replaced with on commit, or
     * null when it should be left alone. [decideCorrection] without the offer.
     */
    fun shouldAutocorrect(
        word: String,
        touch: List<TouchPoint?>? = null,
        timingMultiplier: Double = 1.0,
    ): String? = decideCorrection(word, touch, timingMultiplier).apply

    /**
     * What to do with [word], which a space or enter is about to commit.
     *
     * Nothing at all when the word is known (a known word — bundled, imported
     * or learned — is never corrected away). Otherwise a candidate is applied
     * only if the dictionaries and the user's lexicon independently agree on
     * it, or its score beats the runner-up by `AutocorrectSettings.confidence`. A
     * candidate that clears [OFFER_MARGIN_FRACTION] of that same margin
     * without reaching it is offered instead.
     *
     * @param word the composing word a space or enter is about to commit
     * @param touch per-character tap positions, as in [suggest]
     * @param timingMultiplier scales the confidence gate from the typing
     *        rhythm of this word: fast, sloppy bursts (< 1.0) correct more
     *        eagerly, slow deliberate typing (> 1.0) demands near-certainty.
     *        1.0 — the default, and always when the setting is off — keeps
     *        the gate exactly at the slider value.
     * @param previousWord the word before this one, for the one case that
     *        needs it: a fix the user has taught for a spelling that is itself
     *        a word ("form" → "from"), which only fires when the context
     *        agrees. Null — a sentence start, or a caller without it — never
     *        applies such a fix.
     * @param fastTyping the word was typed at full speed, where a digit in it
     *        is far more likely a thumb landing on the number row than a
     *        number: up to [EAGER_DIGIT_SLIPS] digits may then be read as the
     *        letters under them ("y97" → "you"), and each digit fix counts as
     *        one slip rather than a full edit.
     * @param ownCapital the user pressed shift for this word's capital
     *        themselves, away from the start of a sentence. A word no list
     *        or learned word holds, capitalised that way, is a name: what
     *        would replace it is offered, never applied.
     */
    fun decideCorrection(
        word: String,
        touch: List<TouchPoint?>? = null,
        timingMultiplier: Double = 1.0,
        previousWord: String? = null,
        keys: KeySets? = null,
        fastTyping: Boolean = false,
        ownCapital: Boolean = false,
    ): CorrectionDecision {
        if (keys?.isAmbiguous != true) {
            quoted(word)?.let { q ->
                val inside = decideCorrection(
                    q.word, touch?.drop(q.open.length)?.take(q.word.length), timingMultiplier, previousWord,
                    fastTyping = fastTyping, ownCapital = ownCapital,
                )
                return inside.copy(apply = inside.apply?.let(q::around), offer = inside.offer?.let(q::around))
            }
        }
        val decision = spelledFix(
            word,
            withListCapital(
                word,
                decideCorrectionOf(word, touch, timingMultiplier, previousWord, keys, fastTyping),
            ),
            previousWord,
        )
        val fixed = decision.apply ?: return decision
        if (!ownCapital || word.firstOrNull()?.isUpperCase() != true) return decision
        val lower = word.lowered()
        if (inDictionaries(lower) || userLexicon.isEstablished(lower, learnedWordMinCount)) return decision
        return CorrectionDecision(offer = fixed)
    }

    /**
     * [decision] with the fix spelled as the user writes it after
     * [previousWord] (#1823), as the strip shows it. Only a fix of the
     * letters: a word typed right keeps the case it was typed in, whatever
     * the habit, and one typed with a capital keeps that.
     */
    private fun spelledFix(word: String, decision: CorrectionDecision, previousWord: String?): CorrectionDecision {
        val fix = decision.apply ?: return decision
        if (word != word.lowered() || fix.equals(word, ignoreCase = true)) return decision
        val spelled = spellingAfter(previousWord, fix)
        return if (spelled == fix) decision else decision.copy(apply = spelled)
    }

    private fun decideCorrectionOf(
        word: String,
        touch: List<TouchPoint?>?,
        timingMultiplier: Double,
        previousWord: String?,
        keys: KeySets?,
        fastTyping: Boolean,
    ): CorrectionDecision {
        val lower = word.lowered()
        if (caseExact) {
            caseRepair(word, lower)?.let { return it }
        } else if (word == lower) {
            dictionaryCapital(lower)?.let { return it }
        }
        // Never offered, and never respelled either: whoever types *daß*
        // writes it that way, unless they have taught a fix for it (#481).
        if (oldGerman(lower)) return withTaughtFix(word, lower, previousWord, NO_CORRECTION)
        // `dont` with *don't* hidden: the repair that would have had it is
        // gone, and any other word (`done`) is further from what was meant.
        if (hiddenContraction(lower)) return withTaughtFix(word, lower, previousWord, NO_CORRECTION)
        yoFix(word, lower)?.let { return it }
        // An all-caps word is a deliberate acronym or shout, not a typo of a
        // lowercase word — don't "correct" it away when the user asked us not to.
        if (lower.length < 3) {
            if (skipAllCapsAutocorrect && isAllCaps(word)) return NO_CORRECTION
            // The taps read whole first (`pn` is `on`, `mr` is `me`), then the
            // word's accents put back when the decoder found nothing to do.
            val whole = shortWholeReading(word, lower, touch, timingMultiplier)
            if (whole?.apply != null) return whole
            val accent = shortAccentFix(word, lower, touch)
            if (accent.apply != null || accent.offer != null) return accent
            // Two letters may go on to the ordinary rules when the user asked
            // for it (#1541): Russian `yf` for *на*, `ub` for *но*.
            if (!correctTwoLetterWords || lower.codePointCount(0, lower.length) != 2 || whole?.offer != null) {
                return whole ?: accent
            }
        }
        if (skipAllCapsAutocorrect && isAllCaps(word)) return NO_CORRECTION
        val ordinary = keepHead(lower, decideOrdinary(word, lower, touch, timingMultiplier, keys, fastTyping))
        return withTaughtFix(word, lower, previousWord, ordinary)
    }

    /**
     * [decision] without a fix that throws away the first letters of [lower]
     * ([DroppedHead]): `unintereste` stays as typed rather than becoming
     * *interested*. A fix the user taught is laid over this afterwards and
     * keeps whatever they taught.
     */
    private fun keepHead(lower: String, decision: CorrectionDecision): CorrectionDecision {
        val apply = decision.apply?.takeUnless { DroppedHead.drops(lower, it) }
        val offer = decision.offer?.takeUnless { DroppedHead.drops(lower, it) }
        if (apply == decision.apply && offer == decision.offer) return decision
        return if (apply != null) decision.copy(offer = offer) else CorrectionDecision(offer = offer)
    }

    /**
     * The capital a word list gives [lower], as a correction (#481): "haus"
     * commits as "Haus". Only a word typed with no capital at all is asked
     * about, so one the user shifted themselves is never touched.
     *
     * Not a guess, so it carries full certainty and shows no undo chip. A
     * backspace still takes it back, and the undo is remembered against the
     * pair like any other. A spelling the user has pinned or keeps their own
     * way in the personal dictionary is theirs.
     *
     * Theirs both ways (#620). A capital the user wrote into a dialog — a
     * spelling pinned in the personal dictionary, or a row in Android's — is
     * asked for as surely as a list's, so it commits the same way, provided
     * no list writes the word in small letters: adding the name "Will" must
     * not capitalize every "will". A list that agrees ("I") is no objection.
     * Adding "I" by hand used to pin it, and a pinned word was skipped, so the
     * one fix offered for a lower-case "i" was the thing that kept it there.
     */
    private fun dictionaryCapital(lower: String): CorrectionDecision? {
        val spelling = capitalOf(lower) ?: return null
        if (suppressed(lower)) return null
        // An undo blocks it for the run of typing that earned it, and two
        // retire it. One remembered undo only handicaps: a capital the list
        // asks for has no rival to lose to, so treating that as a block left it
        // no way to fire again and be kept, which is how the pair is forgiven.
        when (correctionStats.penalty(lower, spelling)) {
            CorrectionStats.Penalty.BLOCKED, CorrectionStats.Penalty.PROBATION -> return null
            CorrectionStats.Penalty.PENALIZED, CorrectionStats.Penalty.NONE -> Unit
        }
        return CorrectionDecision(apply = spelling, certainty = 1.0)
    }

    /**
     * The capital [dictionaryCapital] gives [lower], or null when the word is
     * written in small letters. See there for whose capital counts.
     */
    private fun capitalOf(lower: String): String? {
        val listed = listSpelling(lower)
        val own = userLexicon.displayOf(lower)
        fun asked(spelling: String?): String? =
            spelling?.takeIf { it == listed || !inDictionaries(lower, includePlatform = false) }
        val spelling = when {
            userLexicon.isCasePinned(lower) -> asked(own)
            // No automatic capitals in this app (#1341).
            !automaticCapitals -> null
            // A word learned in small letters is the word as typed, not a
            // choice of case: it is how a lone "i" got learned the one time
            // its capital was held back, and from then on it outvoted the
            // list's "I" for good.
            own != null && own != lower -> own.takeIf { it == listed || it == contactCapital(lower) }
            else -> listed ?: asked(systemWordCases[lower]) ?: contactCapital(lower)
        }
        return spelling?.takeIf { it != lower }
    }

    /**
     * The capitals the user's contacts write [lower] with ("McKay"), or null.
     *
     * The last one asked, after the lists and Android's dictionary, since a
     * name in the address book is the weakest of the three: nothing says the
     * word typed is that person. So it counts only for a word nothing writes
     * in small letters, no list, no row of Android's dictionary, no spelling
     * checker and no word the user added themselves. A contact called Will or
     * Mark leaves "will" and "mark" alone. One taken back once stays back
     * while the undo is remembered, whichever way the name is saved.
     */
    private fun contactCapital(lower: String): String? {
        if (!dictionaryCapitalsEnabled || !contactCapitalsEnabled) return null
        // The index files names the common way, so a Turkish `İsmail` is
        // under the key its capital folds to rather than under `ismail`.
        val saved = contacts.capitalsOf(if (turkicCase) TurkicCase.capitalized(lower).lowercase() else lower)
        val spelling = saved.firstOrNull()?.takeIf { it.lowered() == lower } ?: return null
        if (inDictionaries(lower) || spellAccepted(lower)) return null
        if (userLexicon.isAddedByHand(lower) && userLexicon.displayOf(lower) == null) return null
        if (saved.any { correctionStats.penalty(lower, it) != CorrectionStats.Penalty.NONE }) return null
        return spelling
    }

    /**
     * [decision] with its fix spelled the way [dictionaryCapital] spells a word
     * typed right (#1539): `fruhstuck` corrects to *Frühstück*, the noun's
     * capital included, exactly as `frühstück` typed with its umlauts commits
     * as *Frühstück*. Only for a [word] typed with no capital at all, since a
     * shifted or shouted one has already given the fix its case, and only for
     * a fix that came out in small letters; a language whose capitals are
     * letters ([caseExact]) picks its spelling elsewhere.
     */
    private fun withListCapital(word: String, decision: CorrectionDecision): CorrectionDecision {
        if (caseExact || word != word.lowered()) return decision
        fun cased(fix: String?): String? {
            if (fix == null || ' ' in fix || fix != fix.lowered()) return fix
            return capitalOf(fix)?.takeUnless { suppressed(fix) } ?: fix
        }
        val apply = cased(decision.apply)
        val offer = cased(decision.offer)
        if (apply == decision.apply && offer == decision.offer) return decision
        return decision.copy(apply = apply, offer = offer)
    }

    /**
     * [dictionaryCapital] for a language whose capitals are letters (Klingon):
     * [word] typed with the right letters in the wrong case — `qapla'` — is
     * fixed to the list's spelling, `Qapla'`, whichever case was typed. A
     * spelling the list has is left alone, however it is cased, since there
     * `qaH` and `QaH` are both words. When several spellings would do, the one
     * that changes fewest letters. Null when the list knows the key in no
     * cased spelling, which leaves the word to the ordinary checks.
     */
    private fun caseRepair(word: String, lower: String): CorrectionDecision? {
        val spellings = caseSpellings(lower)
        if (spellings.isEmpty()) return null
        if (word in spellings) return NO_CORRECTION
        if (userLexicon.isCasePinned(lower) || userLexicon.displayOf(lower) == word) return NO_CORRECTION
        if (suppressed(lower)) return null
        val spelling = spellings.minBy { caseDisagreements(it, word) }
        if (correctionStats.penalty(word, spelling) != CorrectionStats.Penalty.NONE) return NO_CORRECTION
        return CorrectionDecision(apply = spelling, certainty = 1.0)
    }

    /** The cased spellings the language being typed gives [key]; see [DictionaryCapitals.spellings]. */
    private fun caseSpellings(key: String): List<String> {
        val source = dictionarySpellings[primaryLanguageId] ?: return emptyList()
        return DictionaryCapitals.spellings(source, key)
    }

    /**
     * The spellings [candidate] is offered in while [typed] is being written,
     * in a language whose capitals are letters ([caseExact]).
     *
     * Every spelling that agrees with each letter typed so far, commonest
     * first: typed `qa` keeps `qaH` and drops `QaH`, which is another word.
     * A completion none agrees with is not offered at all. A correction (one
     * that does not start with what was typed) is offered in the spelling that
     * agrees best, since its letters already differ. A word the list writes
     * only in lower case, or does not have, comes as [displayForm] gives it,
     * under the same agreement rule.
     */
    private fun caseExactForms(candidate: String, typed: String): List<String> {
        val key = WordKey.of(candidate)
        val completes = typed.isNotEmpty() && key.startsWith(WordKey.of(typed))
        val spellings = caseSpellings(key)
        if (spellings.isEmpty()) {
            val form = displayForm(candidate)
            return if (completes && caseDisagreements(form, typed) > 0) emptyList() else listOf(form)
        }
        if (typed.isEmpty()) return spellings
        val agreeing = spellings.filter { caseDisagreements(it, typed) == 0 }
        return when {
            agreeing.isNotEmpty() -> agreeing
            completes -> emptyList()
            else -> listOf(spellings.minBy { caseDisagreements(it, typed) })
        }
    }

    /** How many places [spelling] and [typed] hold the same letter in different cases. */
    private fun caseDisagreements(spelling: String, typed: String): Int {
        var count = 0
        for (i in 0 until minOf(spelling.length, typed.length)) {
            val a = spelling[i]
            val b = typed[i]
            if (a != b && a.lowercaseChar() == b.lowercaseChar()) count++
        }
        return count
    }

    /**
     * How the word lists in use spell [key], when that is with a capital.
     *
     * The language being typed answers first. Its secondaries are asked only
     * about a word it does not have: German's `Gift` and `Art` are nouns, and
     * with German as a second language they must not capitalize the English
     * words typed on an English layout.
     *
     * The Vietnamese list is the exception. It is counted from web text, where
     * a foreign word is mostly a name being quoted, so it has Hell and no
     * hell. Another language of the mix that has the word spells it instead.
     */
    private fun listSpelling(key: String): String? {
        val spelling = listSpellingOf(key) ?: return null
        // One word in two tone styles has one case, and a capital only one of
        // them has says less than the other's small letter: the Vietnamese
        // list has Thuỷ oftener than thuỷ, and thủy far oftener than Thủy.
        return if (toneTwin(key)?.let { listSpellingOf(it) == null } == true) null else spelling
    }

    private fun listSpellingOf(key: String): String? {
        val all = dictionaryCapitals
        val bundled = bundledCapitals
        if (!dictionaryCapitalsEnabled || (all.isEmpty() && bundled.isEmpty())) return null
        fun spelled(lang: String): String? =
            if (DictionaryCapitals.writtenLowerCase(lang, key)) {
                null
            } else {
                all[lang]?.let { DictionaryCapitals.spelling(it, key, TurkicCase.applies(lang)) }
                    ?: bundled[lang]?.let { DictionaryCapitals.spelling(it, key) }
            }
        if (primaryLanguageId == VietnameseForms.LANGUAGE && !VietnameseForms.spellsVietnamese(key)) {
            val others = if (mixLanguageIds().size > 1) languagesOwning(key) - VietnameseForms.LANGUAGE else emptySet()
            if (others.isNotEmpty()) {
                val spellings = others.map { spelled(it) }
                return if (spellings.any { it == null }) null else spellings.first()
            }
        }
        spelled(primaryLanguageId.ifBlank { EN })?.let { return it }
        if (activeDictionary.contains(key) || customDictionary.contains(key)) return null
        for (secondary in secondaryDictionaries) {
            spelled(secondary.langId)?.let { return it }
        }
        if (englishAsSecondary) spelled(EN)?.let { return it }
        return null
    }

    /**
     * Lays what the user has taught about [lower] over the engine's own
     * decision [ordinary].
     *
     * A fix made by hand [CorrectionMemory.APPLY_AT] times is applied outright;
     * one made once is offered, and nothing *else* is applied over it — the
     * user has shown what they meant, and a different guess is the mistake
     * they were correcting. The engine's own decision stands when it agrees.
     * A spelling that is itself a word gives way only after
     * [CorrectionMemory.APPLY_KNOWN_AT] fixes and with the bigram context as a
     * second witness ([RevisionAdvisor.precedes]), unless the user has put it
     * on Never suggest; a pair the user has since
     * undone is the penalty memory's to hold back, and is left to it.
     */
    /**
     * Only what the user has taught about [word], for a commit that runs no
     * correction of its own: Vietnamese composed with its marks left as typed
     * (#1334). The user's own pairs are theirs whatever the language does.
     */
    fun decideTaughtFix(word: String, previousWord: String? = null): CorrectionDecision {
        val lower = word.lowered()
        if (lower.length < CorrectionMemory.MIN_TYPED_LENGTH) return NO_CORRECTION
        return withTaughtFix(word, lower, previousWord, NO_CORRECTION)
    }

    private fun withTaughtFix(
        word: String,
        lower: String,
        previousWord: String?,
        ordinary: CorrectionDecision,
    ): CorrectionDecision {
        val taught = correctionMemory.fixFor(lower) ?: return ordinary
        val fixed = taught.fixed
        // [withheld] and not [suppressed]: a fix to *daß* is one the user taught.
        if (fixed == lower || fixed.split(' ').any { withheld(it) }) return ordinary
        if (correctionStats.penalty(lower, fixed) != CorrectionStats.Penalty.NONE) return ordinary
        // A spelling the user put on Never suggest is one they do not mean,
        // whatever list holds it (#881): their fix is taught as for a typo.
        // Nor is one only the learned words hold, once it has been fixed
        // enough to apply (#1334): typing a slip over and over is how it got
        // learned, and the fixes say what it was.
        val learnedOnly = !inDictionaries(lower) && userLexicon.isEstablished(lower, learnedWordMinCount)
        val knownTyped = !blacklisted(lower) && (
            inDictionaries(lower) ||
                (learnedOnly && taught.count < CorrectionMemory.APPLY_AT) ||
                contacts.contains(lower) || apps.contains(lower) || spellAccepted(word)
            )
        fun applied() = CorrectionDecision(
            apply = matchCase(word, fixed),
            // Two fixes is sure enough to act on and unsure enough to show the
            // undo chip for; the certainty climbs with every fix after.
            certainty = taught.count.toDouble() / (taught.count + 1),
            complexity = complexityOfEdit(lower, fixed),
        )
        if (knownTyped) {
            // Fixed this often, the user means it wherever it stands, the
            // start of a line included, where there is no context to ask
            // (#1334).
            if (taught.count >= CorrectionMemory.APPLY_KNOWN_ANYWHERE_AT) return applied()
            if (taught.count < CorrectionMemory.APPLY_AT ||
                !contextAdvisor.precedes(previousWord, lower, fixed)
            ) {
                return ordinary
            }
            return if (taught.count >= CorrectionMemory.APPLY_KNOWN_AT) {
                applied()
            } else {
                CorrectionDecision(offer = matchCase(word, fixed))
            }
        }
        if (taught.count >= CorrectionMemory.APPLY_AT) return applied()
        if (ordinary.apply?.equals(fixed, ignoreCase = true) == true) return ordinary
        return CorrectionDecision(offer = matchCase(word, fixed))
    }

    /**
     * What to do with [word], which Telex or VNI composed and Vietnamese
     * cannot spell: `ônh` from `oonh`, `ngiêng` from `ngieeng`.
     *
     * Only for a word the caller knows to be such a slip. It carries a mark,
     * so it was meant as Vietnamese, and it is no syllable, so it went wrong:
     * fixing it adds nothing the user left out on purpose, which is what
     * restoring marks is asked about first. Everything else a commit owes the
     * user holds as it does in [decideCorrection]: their own words, names,
     * taught fixes, undos and blacklist, the all-caps rule, a capital they
     * pressed themselves, and the confidence slider.
     */
    fun decideVietnameseSlip(
        word: String,
        keys: VietnameseKeys,
        touch: List<TouchPoint?>? = null,
        timingMultiplier: Double = 1.0,
        previousWord: String? = null,
        previousWord2: String? = null,
        ownCapital: Boolean = false,
    ): CorrectionDecision {
        val lower = word.lowered()
        val ordinary = if (skipAllCapsAutocorrect && isAllCaps(word)) {
            NO_CORRECTION
        } else {
            keepHead(lower, readSlip(word, lower, keys, touch, timingMultiplier, previousWord, previousWord2))
        }
        val decision = withListCapital(word, withTaughtFix(word, lower, previousWord, ordinary))
        val fixed = decision.apply ?: return decision
        val name = ownCapital && word.firstOrNull()?.isUpperCase() == true && !inDictionaries(lower)
        return if (name) CorrectionDecision(offer = fixed) else decision
    }

    /** One word a slip may have been meant as; see [readSlip]. */
    private class SlipReading(val word: String, val score: Double, val penalty: CorrectionStats.Penalty)

    /**
     * The engine's own verdict on a slip, for [decideVietnameseSlip].
     *
     * A word that only lacks hats or horns under its tone (`đuòng` for đường)
     * spends every key as pressed, so as with accents in [decideOrdinary] no
     * other reading rivals it. Otherwise four kinds compete: a key gone wrong
     * ([VietnameseSlips]), the walk's one-edit words, which know about a key
     * left out, the onset spelled right (`ngiêng` for nghiêng), and a tone the
     * ending can carry. The last two break a rule of spelling and still have
     * to compete. Put first, as a rule seems to deserve, they made `lafc` lạc
     * when it is là with a stray c, and `nghaats` ngất when it is nhất with a
     * stray g. Over random slips in words drawn by how common they are, 99% of
     * the fixes applied to an extra Telex key were right with the two
     * competing, and 64% with them first. The onset is free, and a tone costs
     * a far key, since the keys of two tones are seldom neighbours.
     *
     * Each reading is a listed word, or one the user has learned, that is
     * spelled like a syllable. It scores as the walk would score it, with the
     * lift the words before it earn on the strip ([contextBoost]). One
     * sighting of a pair is worth a fifth of the default gate, so context
     * settles a close call and does not make one.
     */
    private fun readSlip(
        word: String,
        lower: String,
        keys: VietnameseKeys,
        touch: List<TouchPoint?>?,
        timingMultiplier: Double,
        previousWord: String?,
        previousWord2: String?,
    ): CorrectionDecision {
        if (lower.length < 2 || slipIsTheirs(word, lower)) return NO_CORRECTION
        val sources = walkSources()
        val prev = previousWord?.lowered()?.takeIf { it.isNotEmpty() }
        val prev2 = previousWord2?.lowered()?.takeIf { it.isNotEmpty() }
        val found = HashMap<String, Double>()
        fun add(candidate: String, score: Double) {
            if (candidate == lower || !score.isFinite() || suppressed(candidate) || !keys.isSyllable(candidate)) return
            found.merge(inToneStyle(candidate), score, ::maxOf)
        }

        for ((form, score) in VietnameseForms.of(lower, sources)) add(form, score)
        val formed = found.isNotEmpty()
        keys.respelled?.let { add(it, slipScore(it, sources)) }
        // Two letters are too few to guess a slip from, as everywhere else.
        if (!formed && lower.length >= 3) {
            for ((reading, cost) in VietnameseSlips.readings(keys, proximity, touch, touchModelField, editHabitsField)) {
                add(reading, slipScore(reading, sources) - cost)
            }
            for (spelling in keys.retoned) add(spelling, slipScore(spelling, sources) - FuzzyBeamSearch.COST_SUB_FAR)
            for (c in rankedFor(lower, FuzzyBeamSearch.AUTOCORRECT_K / 2, null).take(FuzzyBeamSearch.AUTOCORRECT_K)) {
                if (c.slips > 0 || !(inDictionaries(c.word) || userLexicon.isEstablished(c.word, learnedWordMinCount))) continue
                when {
                    c.edits == 1 && c.completedChars == 0 -> add(c.word, c.score)
                    c.edits == 0 && c.accents == 0 && c.completedChars == 1 ->
                        add(c.word, c.score - FuzzyBeamSearch.COST_INSERT_ADJACENT)
                }
            }
        }

        val readings = found.mapNotNull { (reading, score) ->
            val lifted = score + if (prev == null) 0.0 else contextBoost(contextCount(prev, prev2, reading))
            when (val penalty = correctionStats.penalty(lower, reading)) {
                CorrectionStats.Penalty.BLOCKED -> null
                CorrectionStats.Penalty.PENALIZED -> SlipReading(reading, lifted - PAIR_PENALTY, penalty)
                else -> SlipReading(reading, lifted, penalty)
            }
        }.sortedWith(compareByDescending<SlipReading> { it.score }.thenBy { it.word })
        val top = readings.firstOrNull() ?: return NO_CORRECTION
        if (listStandsBy(lower, top.word, sources)) return NO_CORRECTION

        val confidence = (
            autocorrectConfidence *
                (if (adaptiveConfidence) correctionStats.confidenceMultiplier() else 1.0) *
                timingMultiplier
            ).coerceIn(MIN_AUTOCORRECT_CONFIDENCE, MAX_AUTOCORRECT_CONFIDENCE)
        val gate = ln(confidence)
        val margin = top.score - (readings.getOrNull(1)?.score ?: SOLO_RUNNER_UP_SCORE)
        val fixed = matchCase(word, top.word)
        // Typed for a word of another language they write: English "dies" is
        // `díe` on Telex, and no fix to the Vietnamese gives it back.
        val foreign = languagesOwning(keys.keys.lowered()).any { it != primaryLanguageId }
        val mayApply = top.penalty == CorrectionStats.Penalty.NONE && !foreign
        return when {
            margin >= gate && mayApply -> CorrectionDecision(
                apply = fixed,
                certainty = certaintyOf(margin, gate),
                complexity = complexityOfEdit(lower, top.word),
            )
            top.penalty == CorrectionStats.Penalty.PENALIZED -> NO_CORRECTION
            margin >= gate * OFFER_MARGIN_FRACTION -> CorrectionDecision(offer = fixed)
            else -> NO_CORRECTION
        }
    }

    /** Whether [lower] is the user's own word, a name or one a spelling checker accepts, slip or not. */
    private fun slipIsTheirs(word: String, lower: String): Boolean =
        systemDictionary.contains(lower) || userLexicon.isAddedByHand(lower) || curatedHolds(lower) ||
            userLexicon.isEstablished(lower, learnedWordMinCount) ||
            contacts.contains(lower) || apps.contains(lower) || passages.contains(lower) || spellAccepted(word)

    /** [candidate]'s score on the walk's scale with every key as typed; not finite unless it is listed or learned. */
    private fun slipScore(candidate: String, sources: List<FuzzyBeamSearch.WalkSource>): Double {
        val listed = rankedDictionaryScore(candidate, sources)
        if (listed.isFinite() || !userLexicon.isEstablished(candidate, learnedWordMinCount)) return listed
        return flatScore(userLexicon.frequencyOf(candidate), USER_WORD_WEIGHT)
    }

    /**
     * Whether a word list is a reason to leave the slip [lower] alone rather
     * than make it [fix].
     *
     * The downloadable list is counted from text people typed, typos
     * included: it holds `đợc` four times beside được's 301,963, and
     * `ngyên` beside nguyên. A spelling no syllable has needs less against it
     * than [typoShadowed] asks of one that could be a word, so the ratio is
     * the accent rule's. The rank is the same: a word among the first
     * [TYPO_SHADOW_MIN_RANK] of any list that has it stands, which is every
     * word of a list the user imported themselves, short of a very long one.
     */
    private fun listStandsBy(lower: String, fix: String, sources: List<FuzzyBeamSearch.WalkSource>): Boolean {
        var typed = Double.NEGATIVE_INFINITY
        val holders = ArrayList<Pair<TrieWalker, Int>>(2)
        for (src in sources) {
            if (src.tier != FuzzyBeamSearch.Tier.DICTIONARY) continue
            val frequency = wordFrequencyIn(src.walker, lower)
            if (frequency <= 0) continue
            typed = maxOf(typed, src.rawScore(frequency))
            holders += src.walker to frequency
        }
        if (holders.isEmpty()) return false
        return dictionaryScore(fix, sources) - typed < ln(ACCENT_SHADOW_RATIO) ||
            holders.any { (walker, frequency) -> walker.rankOfFrequency(frequency) <= TYPO_SHADOW_MIN_RANK }
    }

    /**
     * A word under three letters read whole by the decoder ([wholeReading]),
     * in the languages it covers: `pn` is `on`, `tp` is `to`, `mr` after
     * "call" is `me`. The edit rules never guessed at this length, since a
     * slip in two letters reaches half the language; the decoder has where
     * each tap landed and the words around it, and its gate holds a listed
     * word to the same bar as a long one. On recorded phone taps 1,022 of
     * 7,052 mistyped words were typed as one or two letters.
     *
     * The taps are kept for [recheckPrevious] either way, so "I live on
     * London" can still become "in" once "London" lands. Never a texting
     * form ([TEXTING_SHORT_FORMS]) or a word that [standsAsTyped]: Indonesian
     * `ia` beside English `is`, or a `bg` the user added for "background".
     * Null when the decoder does not run.
     */
    private fun shortWholeReading(
        word: String,
        lower: String,
        touch: List<TouchPoint?>?,
        timingMultiplier: Double,
    ): CorrectionDecision? {
        if (!readWholePhrases || lower.isEmpty() || !lower.all(WordContext::isWordChar)) return null
        noteTaps(lower, touch, timingMultiplier)
        if (lower in TEXTING_SHORT_FORMS || standsAsTyped(lower)) return null
        val whole = wholeReading(lower, touch, timingMultiplier) ?: return null
        whole.apply?.let { fixed ->
            return CorrectionDecision(
                apply = matchCase(word, fixed),
                certainty = whole.certainty,
                complexity = if (' ' in fixed) 1.0 else complexityOfEdit(lower, fixed),
            )
        }
        return whole.offer?.let { CorrectionDecision(offer = matchCase(word, it)) }
    }

    /**
     * Whether [lower] is a word the decoder must leave as typed, at the space
     * ([wholeReading]) and on a second look ([recheckPrevious],
     * [rejoinPrevious], [edgeLetter]).
     *
     * Always so for a word the user vouched for: one added by hand or put in
     * Android's personal dictionary, a contact, an app, a word of a clip or
     * note they asked to have suggested. The decoder weighs a word by its
     * counts, so an `abt` the user added lost to `bat`, a swap away and far
     * commoner, though the one-word rules never touch an added word.
     *
     * And so for a word the primary language's lists do not hold but the user
     * has learned, or another of their languages holds: Indonesian `ia` typed
     * beside English is a word, not `is` with a slip, as the one-word rules
     * have always treated it. The decoder reads every list alike and weighs
     * the words around it on English pairs, so on its own it read such words
     * as English slips. A word the primary's lists hold is still read, at the
     * higher bar for a listed word: real words typed for others (`on` for
     * `in`) are what it is there to catch. An old German spelling stands
     * wherever it is listed ([oldGerman]).
     */
    private fun standsAsTyped(lower: String): Boolean {
        if (lower.isEmpty()) return false
        if (oldGerman(lower)) return true
        if (userLexicon.isAddedByHand(lower) || systemDictionary.contains(lower)) return true
        if (contacts.contains(lower) || apps.contains(lower) || passages.contains(lower)) return true
        if (activeDictionary.contains(lower) || customDictionary.contains(lower)) return false
        return userLexicon.isEstablished(lower, learnedWordMinCount) ||
            secondaryDictionaries.any { it.source.contains(lower) } ||
            (englishAsSecondary && !englishSources && dictionary.contains(lower))
    }

    /**
     * The fix a word under three letters gets when the decoder has none, or
     * does not run for the language (#1182): its accents put back. Romanian
     * writes `în` and `și` dozens of times a page, and with every two-letter
     * word off limits `in` and `si` were never fixed.
     *
     * The edit rules guess nothing else at that length. An accent twin spends every key as pressed,
     * so it is safe: it applies when the typed spelling is no word of its own,
     * or is one only as the twin typed without its accents ([accentShadowed]).
     * Two twins within [ACCENT_SHADOW_RATIO] of each other are offered, not
     * applied, and an undone pair is left to the penalty memory as usual.
     */
    private fun shortAccentFix(word: String, lower: String, touch: List<TouchPoint?>?): CorrectionDecision {
        if (lower.length != 2 || lower.any { !it.isLetter() }) return NO_CORRECTION
        val known = inDictionaries(lower) || userLexicon.isEstablished(lower, learnedWordMinCount)
        if (known && !accentShadowed(lower, touch)) return NO_CORRECTION
        if (spellAccepted(word)) return NO_CORRECTION
        val twins = rankedFor(lower, FuzzyBeamSearch.AUTOCORRECT_K / 2, touch)
            .filter { it.edits == 0 && it.completedChars == 0 && it.accents > 0 && !suppressed(it.word) }
            .filter { correctionStats.penalty(lower, it.word) != CorrectionStats.Penalty.BLOCKED }
            .sortedByDescending { rawDictScore(it) + it.accents * FuzzyBeamSearch.COST_ACCENT }
        val best = twins.firstOrNull() ?: return NO_CORRECTION
        val fixed = matchCase(word, best.word)
        val bestScore = rawDictScore(best) + best.accents * FuzzyBeamSearch.COST_ACCENT
        val rival = twins.getOrNull(1)?.let { rawDictScore(it) + it.accents * FuzzyBeamSearch.COST_ACCENT }
        val clear = rival == null || bestScore - rival >= ln(ACCENT_SHADOW_RATIO)
        if (!clear || correctionStats.penalty(lower, best.word) != CorrectionStats.Penalty.NONE) {
            return CorrectionDecision(offer = fixed)
        }
        return CorrectionDecision(apply = fixed, certainty = 1.0)
    }

    /**
     * [word] with the `ё` its `е` stands for put back, in Russian and
     * Belarusian (#1541): `еще` is *ещё*, `ее` is *её*. Most people never type
     * `ё`, it hides on a long press, and a list that only writes the word
     * with it left the typed spelling unknown, or corrected it to something
     * else a key away.
     *
     * Only for those two languages. [Accents] stays Latin and Greek, and the
     * walk with it, because elsewhere in Cyrillic a letter with a mark is a
     * letter of its own (`й` is not `и`). Applied the way an accent twin is:
     * when the typed spelling is no word of its own, or only a rare stand-in
     * for the `ё` spelling ([ACCENT_SHADOW_RATIO]); a word both ways that is
     * common as typed (`все` and `всё`) stands. A word the user added, one in
     * Android's dictionary or one a hand-made list holds is theirs as typed.
     * Null when there is nothing to put back.
     */
    private fun yoFix(word: String, lower: String): CorrectionDecision? {
        if (baseLanguage(primaryLanguageId) !in YO_LANGUAGES || CYRILLIC_IE !in lower || CYRILLIC_IO in lower) {
            return null
        }
        val (twin, twinScore) = accentedLookup(lower, twin = { label, expected ->
            label == CYRILLIC_IO && expected == CYRILLIC_IE
        }) ?: return null
        if (twin == lower || suppressed(twin)) return null
        val typed = dictionaryScore(lower)
        val known = typed != Double.NEGATIVE_INFINITY || userLexicon.isEstablished(lower, learnedWordMinCount)
        if (known) {
            if (systemDictionary.contains(lower) || userLexicon.isAddedByHand(lower) || curatedHolds(lower)) return null
            if (typed == Double.NEGATIVE_INFINITY || twinScore - typed < ln(ACCENT_SHADOW_RATIO)) return null
        }
        val fixed = matchCase(word, twin)
        return when (correctionStats.penalty(lower, twin)) {
            CorrectionStats.Penalty.NONE -> CorrectionDecision(apply = fixed, certainty = 1.0)
            CorrectionStats.Penalty.BLOCKED -> null
            else -> CorrectionDecision(offer = fixed)
        }
    }

    /**
     * Whether the word lists hold [lower] only as the accentless spelling of a
     * far commoner word (#200).
     *
     * Frequency lists come from real text, and real text is full of Polish
     * typed without its accents. The Polish list holds `juz` 12,683 times
     * beside `już` 690,940 times, and `sie` beside `się`. As known words those
     * spellings stopped the fix from ever firing. A spelling that its accented
     * twin outnumbers [ACCENT_SHADOW_RATIO] times over is that twin typed
     * without the long-press. Under the ratio both spellings are words people
     * mean: Polish `ze` and `że`, Spanish `mas` and `más`.
     *
     * A word in Android's personal dictionary, or one added by hand to the
     * keyboard's own, was put there by the user, and is never shadowed.
     * [customDictionary] earns no such exemption: for every
     * language but English and Bengali it is where the *downloaded* list
     * lives, beside anything imported, so exempting it exempted the very list
     * that holds `juz`.
     */
    private fun accentShadowed(lower: String, touch: List<TouchPoint?>?): Boolean {
        if (systemDictionary.contains(lower) || userLexicon.isAddedByHand(lower) || curatedHolds(lower)) return false
        // A word typed with marks of its own was typed by someone who writes
        // them: Vietnamese `đen` (black) is not `đến` (to arrive) with its
        // tone left off, however much commoner `đến` is.
        if (Accents.hasMarks(lower)) return false
        // The same walk decideOrdinary ranks, so this reads the memoised result.
        val ranked = rankedFor(lower, FuzzyBeamSearch.AUTOCORRECT_K / 2, touch)
        val twin = ranked
            .filter { it.edits == 0 && it.completedChars == 0 && it.accents > 0 }
            // The accent price given back, so the ratio is between the two
            // frequencies alone.
            .maxOfOrNull { rawDictScore(it) + it.accents * FuzzyBeamSearch.COST_ACCENT }
            ?: return false
        // Read from the lists directly. A stand-in is rare next to its twin,
        // and the walk's top ranks fill with the twin's own inflections long
        // before they reach it: `mowie` never makes the top 32 for `mówię`.
        val typed = dictionaryScore(lower)
        if (typed == Double.NEGATIVE_INFINITY) return false
        return twin - typed >= ln(ACCENT_SHADOW_RATIO)
    }

    /**
     * Whether the word lists hold [lower] only as a typo the corpus kept (#244).
     *
     * The downloadable lists are counted from subtitles, and subtitles are
     * full of typos. The English one holds `wheee` 60 times, `thw` 33 times
     * and `teh` 124 times, so on anything bigger than the Small download
     * those spellings were known words and were never corrected. The bundled
     * list and the Small one stop above them, which is why only a bigger
     * download broke the fix.
     *
     * A spelling is such a typo when it ranks below [TYPO_SHADOW_MIN_RANK] in
     * every list that holds it and a one-edit fix outscores it
     * [TYPO_SHADOW_RATIO] times over. A word in Android's personal dictionary,
     * or one added by hand to the keyboard's own, was put there by the user,
     * and is never shadowed: an `abt` the user added stays `abt` even on a
     * list that counts it as a slip.
     */
    private fun typoShadowed(
        lower: String,
        touch: List<TouchPoint?>?,
        keys: KeySets? = null,
        ratio: Double = TYPO_SHADOW_RATIO,
    ): Boolean {
        if (systemDictionary.contains(lower) || userLexicon.isAddedByHand(lower) || curatedHolds(lower)) return false
        var typed = Double.NEGATIVE_INFINITY
        val holders = ArrayList<Pair<TrieWalker, Int>>(2)
        for (src in walkSources()) {
            if (src.tier != FuzzyBeamSearch.Tier.DICTIONARY) continue
            val walker = src.walker
            var node = walker.root
            for (ch in lower) {
                node = walker.child(node, ch)
                if (node < 0) break
            }
            if (node < 0 || !walker.isWord(node)) continue
            val frequency = walker.frequency(node)
            typed = maxOf(typed, src.logWeight + ln(1.0 + frequency))
            holders.add(walker to frequency)
        }
        if (holders.isEmpty()) return false
        // The same walk the strip and decideOrdinary rank, so this reads the
        // memoised result.
        val fix = rankedFor(lower, FuzzyBeamSearch.AUTOCORRECT_K / 2, touch, keys)
            .take(FuzzyBeamSearch.AUTOCORRECT_K)
            .filter { it.edits == 1 && it.completedChars == 0 && !suppressed(it.word) && !contractionStub(it.word, lower) }
            .maxOfOrNull { rawDictScore(it) }
            ?: return false
        if (fix - typed < ln(ratio)) return false
        // Last, because the first rank asked of a list builds its histogram.
        return holders.all { (walker, frequency) -> walker.rankOfFrequency(frequency) > TYPO_SHADOW_MIN_RANK }
    }

    /** Whether a list of [curatedLists] holds [lower]: a word in its own right, whatever outnumbers it. */
    private fun curatedHolds(lower: String): Boolean {
        val curated = curatedLists
        if (curated.isEmpty()) return false
        return wordListsByLanguage().any { (langId, source) -> langId in curated && source.contains(lower) }
    }

    /**
     * Whether a romanized list holds [lower] only as a slip of a far commoner
     * word one key over: `tnr` in the Banglish list, 67 times against `tmr`'s
     * 10,130, `n` next to `m`.
     *
     * [typoShadowed] cannot see these. It trusts every word above the Small
     * download's 50,000, which suits a language with a standard spelling: on
     * the English lists a word 100 times rarer than its neighbour one key over
     * is still a word (`hood` and `good`, `bet` and `get`, `worm` and `work`).
     * A romanized list is counted from chat, which has no standard spelling
     * and plenty of slips, and they rank high in it: `aki` for `ami`, `kote`
     * for `kore` and `tnr` all sit in the Banglish list's first 4,000. Read
     * the same way over that list, the rule's first 40 hits are mostly such
     * slips.
     *
     * So in a `_rom` list a word stops counting as known when a word one
     * adjacent key away in the same list is [ROMANIZED_SLIP_RATIO] times
     * commoner. Every other list that holds it must leave it unprotected too:
     * one with a standard spelling protects it within its first
     * [TYPO_SHADOW_MIN_RANK] words, so `bit`, `far` and `ate` stay words
     * whatever the Banglish list says of them. A word the user added by hand,
     * one in Android's personal dictionary and a romanized spelling the
     * language's own spelling map lists all stand.
     */
    private fun romanizedSlipShadowed(lower: String): Boolean {
        if (lower.length < ROMANIZED_SLIP_MIN_LENGTH) return false
        val lists = wordListsByLanguage()
        if (lists.none { (langId, _) -> langId.endsWith(ROMANIZED_SUFFIX) }) return false
        var shadowed = false
        for ((langId, source) in lists) {
            for (walker in source.walkers()) {
                var node = walker.root
                for (ch in lower) {
                    node = walker.child(node, ch)
                    if (node < 0) break
                }
                if (node < 0 || !walker.isWord(node)) continue
                val frequency = walker.frequency(node)
                if (langId.endsWith(ROMANIZED_SUFFIX)) {
                    val slip = commonestKeySlip(walker, lower)
                    if (slip < ROMANIZED_SLIP_RATIO * (frequency + 1.0)) return false
                    shadowed = true
                } else if (walker.rankOfFrequency(frequency) <= TYPO_SHADOW_MIN_RANK) {
                    return false
                }
            }
        }
        if (!shadowed) return false
        if (systemDictionary.contains(lower) || userLexicon.isAddedByHand(lower)) return false
        val backends = (phoneticSecondaries + primaryLanguageId).mapNotNull(::phoneticBackend)
        return backends.none { it.spellings.contains(lower) }
    }

    /** Every dictionary-tier list with the language it is for; see [dictionarySources]. */
    private fun wordListsByLanguage(): List<Pair<String, WordSource>> = buildList {
        add(primaryLanguageId to activeDictionary)
        add(primaryLanguageId to customDictionary)
        if (englishAsSecondary && !englishSources) add(EN to dictionary)
        for (t in secondaryDictionaries) add(t.langId to t.source)
    }

    /**
     * The highest count in [walker] among the words [lower] becomes when one
     * letter is swapped for a key next to it; 0 when there is none.
     */
    private fun commonestKeySlip(walker: TrieWalker, lower: String): Int {
        val buffer = ChildBuffer()
        var best = 0
        var node = walker.root
        for (pos in lower.indices) {
            val count = walker.childrenInto(node, buffer)
            for (i in 0 until count) {
                val label = buffer.labels[i]
                if (label == lower[pos] || !proximity.areAdjacent(lower[pos], label)) continue
                var at = buffer.nodes[i]
                for (rest in pos + 1 until lower.length) {
                    at = walker.child(at, lower[rest])
                    if (at < 0) break
                }
                if (at >= 0 && walker.isWord(at)) best = maxOf(best, walker.frequency(at))
            }
            node = walker.child(node, lower[pos])
            if (node < 0) break
        }
        return best
    }

    /**
     * The fix to ask about for a listed spelling too near a typo to rewrite and
     * too near one to wave through: `verg` for `very`, rarer than [typoShadowed]
     * needs by a tenth of its ratio (#1047). The word stands, so `cress` and
     * `votive` lose nothing, and the chip comes with this word rather than a
     * word later, when the context model would get to it. Null for a word the
     * user or a spelling checker has vouched for.
     */
    private fun rareSpellingFix(
        word: String,
        lower: String,
        touch: List<TouchPoint?>?,
        keys: KeySets?,
    ): String? {
        if (lower.length < RARE_SPELLING_MIN_LENGTH || userLexicon.isEstablished(lower, learnedWordMinCount)) return null
        if (contacts.contains(lower) || apps.contains(lower) || knownCompound(lower) || spellAccepted(word)) return null
        if (!typoShadowed(lower, touch, keys, RARE_SPELLING_RATIO)) return null
        val fix = rankedFor(lower, FuzzyBeamSearch.AUTOCORRECT_K / 2, touch, keys)
            .take(FuzzyBeamSearch.AUTOCORRECT_K)
            .filter { it.edits == 1 && it.completedChars == 0 && !suppressed(it.word) && !contractionStub(it.word, lower) }
            .maxByOrNull { it.dictScore }
            ?.word
            ?: return null
        if (correctionStats.penalty(lower, fix) != CorrectionStats.Penalty.NONE) return null
        return matchCase(word, fix)
    }

    /**
     * Just [langId]'s own dictionary sources, out of the mix's.
     *
     * An elision is a fact about one language: `d'` in front of an Italian
     * word. Asked against every list at once, the Italian grammar reads the
     * English *dart* as `d'art`, because the mix happens to hold an English
     * *art* for it to point at. So the word after the prefix is looked up
     * here, in the language whose grammar admitted the split, while whether
     * the fused spelling is a *word* stays a question for the whole mix —
     * English knowing `dart` is exactly the reason not to rewrite it (#240).
     */
    private fun languageSources(langId: String): List<FuzzyBeamSearch.WalkSource> =
        dictionarySources(langId)

    /**
     * [lower]'s best score in the dictionary-tier walk sources on their
     * counts as stored ([FuzzyBeamSearch.WalkSource.rawScore]); NEGATIVE_INFINITY
     * when no list holds it. What the rules measured as "N times commoner" on
     * raw counts compare; a score put on the strip beside the walk's own
     * words is [rankedDictionaryScore].
     */
    private fun dictionaryScore(lower: String): Double = dictionaryScore(lower, walkSources())

    /** [dictionaryScore] on the walk's ranking scale ([RankScale]): what a reading put on the strip scores. */
    private fun rankedDictionaryScore(
        lower: String,
        sources: List<FuzzyBeamSearch.WalkSource> = walkSources(),
    ): Double = dictionaryScore(lower, sources, ranked = true)

    /**
     * A walk candidate's dictionary score with its list's counts read as
     * stored, for the rules measured on raw counts (the typo and accent
     * shadows): the walk's frequency term swapped for the raw one, every
     * price it paid kept. The candidate's own score when every list is read
     * as stored, which is the bundled list's case.
     */
    private fun rawDictScore(c: FuzzyBeamSearch.ScoredCandidate): Double {
        if (!c.dictScore.isFinite()) return c.dictScore
        val sources = walkSources()
        if (sources.all { it.scale.isRaw && it.rankWeight == it.logWeight }) return c.dictScore
        return c.dictScore - dictionaryScore(c.word, sources, ranked = true) + dictionaryScore(c.word, sources)
    }

    private fun dictionaryScore(
        lower: String,
        sources: List<FuzzyBeamSearch.WalkSource>,
        ranked: Boolean = false,
    ): Double {
        var best = Double.NEGATIVE_INFINITY
        for (src in sources) {
            if (src.tier != FuzzyBeamSearch.Tier.DICTIONARY) continue
            val walker = src.walker
            var node = walker.root
            for (ch in lower) {
                node = walker.child(node, ch)
                if (node < 0) break
            }
            if (node >= 0 && walker.isWord(node)) {
                val frequency = walker.frequency(node)
                best = maxOf(best, if (ranked) src.rankScore(frequency) else src.rawScore(frequency))
            }
        }
        return best
    }

    /**
     * [lower]'s best reading in the dictionary tier with any accents the
     * typist left off put back, and its score on the walk's scale: "etait"
     * finds "était" as readily as "était" does. Null when no list holds
     * either. A direct descent rather than a walk: it is asked once per
     * keystroke for the word after an elided prefix, and the only branching
     * is a letter's accented twins.
     */
    private fun accentedLookup(
        lower: String,
        sources: List<FuzzyBeamSearch.WalkSource> = walkSources(),
        ranked: Boolean = false,
        /** Whether the list's letter `label` may stand where `expected` was typed; see [yoFix]. */
        twin: (label: Char, expected: Char) -> Boolean = Accents::isAccentOf,
        /** Only a reading with an accent put back: [lower] as typed is not one ([accentTwinOf]). */
        other: Boolean = false,
    ): Pair<String, Double>? {
        var bestWord: String? = null
        var best = Double.NEGATIVE_INFINITY
        val children = ChildBuffer()
        val spelled = StringBuilder(lower.length)
        for (src in sources) {
            if (src.tier != FuzzyBeamSearch.Tier.DICTIONARY) continue
            val walker = src.walker
            fun descend(node: Int, pos: Int) {
                if (pos == lower.length) {
                    if (!walker.isWord(node)) return
                    if (other && spelled.toString() == lower) return
                    val frequency = walker.frequency(node)
                    val score = if (ranked) src.rankScore(frequency) else src.rawScore(frequency)
                    if (score > best) {
                        best = score
                        bestWord = spelled.toString()
                    }
                    return
                }
                val expected = lower[pos]
                // The matching edges are gathered before any descent, since
                // the child buffer is shared down the recursion.
                val count = walker.childrenInto(node, children)
                var next: ArrayList<Pair<Char, Int>>? = null
                for (i in 0 until count) {
                    val label = children.labels[i]
                    if (label != expected && !twin(label, expected)) continue
                    (next ?: ArrayList<Pair<Char, Int>>(2).also { next = it }).add(label to children.nodes[i])
                }
                for ((label, child) in next ?: return) {
                    spelled.append(label)
                    descend(child, pos + 1)
                    spelled.setLength(pos)
                }
            }
            spelled.setLength(0)
            descend(walker.root, 0)
        }
        return bestWord?.let { it to best }
    }

    /**
     * How far [candidate], a word the walk found for [lower], falls behind on
     * a Vietnamese strip for not being spelled as Vietnamese is
     * ([VietnameseForms.spellsVietnamese]): `vau` completed to *Vault*,
     * *Vaughan* and *Vauban* ahead of every Vietnamese reading, because the
     * downloaded list, counted from web text, holds the names and words that
     * text quotes (#1685). They stay, behind, for the word nothing Vietnamese
     * starts with.
     *
     * Not the word as typed, not one the user's own words hold, and not one
     * another language of the mix lists: that language's words are offered at
     * their own strength, which is how English words come back in full.
     */
    private fun foreignShapeDamp(candidate: FuzzyBeamSearch.ScoredCandidate, lower: String): Double {
        if (primaryLanguageId != VietnameseForms.LANGUAGE) return 0.0
        if (candidate.dictScore == Double.NEGATIVE_INFINITY || candidate.userScore != Double.NEGATIVE_INFINITY) return 0.0
        val word = candidate.word.lowercase()
        if (word == lower || VietnameseForms.spellsVietnamese(word)) return 0.0
        if (mixLanguageIds().size > 1 && languagesOwning(word).any { it != VietnameseForms.LANGUAGE }) return 0.0
        return FOREIGN_SHAPE_DAMP
    }

    /**
     * [lower] read as a word whose apostrophe was left out, whichever way
     * this language forms one: an English contraction from [Apostrophes]'
     * table, an elision from the word lists and [Elisions]' grammar (#215).
     * Null when the language has neither route, or neither route fires.
     *
     * One entry point for both, because both answer the same question and
     * both have to be asked in the same places. They were not: the table was
     * read at commit and nowhere else, so the strip went on showing `thats`
     * while the space bar was about to type `that's`, and the user — who
     * watches the strip — read that as the fix not working at all (#240).
     */
    /**
     * [lower] read as a compound typed without its hyphen — `чтото` for
     * *что-то*, `wellpaid` for *well-paid* — with its score on the walk's
     * scale, or null.
     *
     * The walk cannot be left to find it. It would, as a one-letter insertion,
     * but only for a spelling no list holds, and the big lists hold the fused
     * form as a word: the Russian one counts `чтото` 89 times against
     * `что-то`'s 162,833, so the typed spelling was "known", corrections were
     * never asked for, and the strip had nothing to offer but what was typed.
     * So this asks for itself, one split at a time, and offers the compound
     * when the fused spelling is unknown or a stand-in the compound outnumbers
     * [HYPHEN_SHADOW_RATIO] times over — `online` stays itself, never
     * *on-line*.
     *
     * The strip only. Whether the space bar rewrites it is the corrector's
     * call, made the way it makes every other ([typoShadowed]).
     */
    private fun hyphenReading(lower: String): Pair<String, Double>? {
        if (lower.length < HYPHEN_READING_MIN_LENGTH || lower.length > JOIN_MAX_LENGTH) return null
        if (!lower.all { WordContext.isWordChar(it) }) return null
        val typed = dictionaryScore(lower)
        var best: Pair<String, Double>? = null
        for (at in 1 until lower.length) {
            val compound = lower.substring(0, at) + '-' + lower.substring(at)
            val score = dictionaryScore(compound)
            if (score == Double.NEGATIVE_INFINITY || suppressed(compound)) continue
            if (typed != Double.NEGATIVE_INFINITY && score - typed < ln(HYPHEN_SHADOW_RATIO)) continue
            if (best == null || score > best.second) best = compound to score
        }
        // The ratio on the counts as stored; the strip's score on its own
        // scale, the same distance from the typed spelling's as the counts put it.
        val (compound, score) = best ?: return null
        val shown = if (typed == Double.NEGATIVE_INFINITY) {
            rankedDictionaryScore(compound)
        } else {
            rankedDictionaryScore(lower) + (score - typed)
        }
        return compound to shown
    }

    /**
     * Whether [lower] is a hyphenated compound every part of which is a word:
     * `hello-world`, `красно-белый`. Not a typo to correct, whatever the lists
     * say about the whole — they hold only the compounds common enough to
     * have been counted, and a compound is made up on the spot far more often
     * than it is looked up.
     */
    private fun knownCompound(lower: String): Boolean {
        if ('-' !in lower) return false
        val parts = lower.split('-')
        return parts.size in 2..MAX_COMPOUND_PARTS &&
            parts.all { it.isNotEmpty() && (inDictionaries(it) || userLexicon.contains(it)) } ||
            writesPortuguese() && PortugueseClitics.isEnclitic(lower, ::listedOrLearned)
    }

    private fun listedOrLearned(word: String): Boolean = inDictionaries(word) || userLexicon.contains(word)

    /** Whether Portuguese is one of the languages being typed. */
    private fun writesPortuguese(): Boolean =
        mixLanguageIds().any { it.substringBefore('_').substringBefore('-') == PortugueseClitics.LANGUAGE }

    /**
     * A Portuguese verb with its pronoun hyphened on (#215), typed in full,
     * begun after the hyphen or typed with no hyphen at all: `cortá-l`,
     * `cortar-`, `cortalo` and `cortarse` offer cortá-lo, cortar-se and the
     * rest. Each scores as the verb it hangs on, a little below it, so the
     * verb typed alone still leads its own forms.
     */
    private fun portugueseCliticCandidates(lower: String, merged: HashMap<String, Double>) {
        for (reading in PortugueseClitics.readings(lower, ::listedOrLearned).take(PT_CLITIC_MAX)) {
            val score = rankedDictionaryScore(reading.host).takeIf { it.isFinite() } ?: continue
            merged.merge(reading.word, score - PT_CLITIC_DAMP, ::maxOf)
        }
    }

    /**
     * The completions of the stem after [lower]'s Arabic prefix (#1311), with
     * the prefix put back, a little below the words the lists complete [lower]
     * to directly. Completions only: a correction of the stem is a guess on
     * top of a guess.
     */
    private fun arabicPrefixCandidates(lower: String, limit: Int, merged: HashMap<String, Double>) {
        val (prefix, stem) = ArabicClitics.split(lower) ?: return
        val walked = beam.search(walkSources(), stem, proximity, maxOf(limit * 2, WALK_K) / 2, beamWorkspace.get())
        for (c in dampMismatchedLanguages(walked)) {
            if (c.edits > 0 || ' ' in c.word) continue
            val word = WordKey.of(c.word)
            // A stem that already carries the article does not take it twice.
            if (prefix.endsWith("ال") && word.startsWith("ال")) continue
            // With Ayaspell installed its rules have the last word on the pair.
            val whole = prefix + word
            if (wordChecker !== WordChecker.NONE && !wordChecker.accepts(whole)) continue
            merged.merge(whole, c.score - ARABIC_PREFIX_DAMP, ::maxOf)
        }
    }

    /**
     * [lower] read as a listed stem and a pronoun ending, finished or just
     * begun (#1311): كتاب offers كتابها and كتابهم, مدرستك offers مدرستكم
     * ([ArabicClitics.endings]). A stem and ending are a guess the lists can't
     * check, so only with a spell checker installed (Ayaspell for Arabic),
     * and only the forms it vouches for ([ArabicClitics.takes]). At the stem's own score, less
     * [ARABIC_PREFIX_DAMP] once some of the ending is typed and
     * [ARABIC_ENDING_DAMP] while none is, which keeps them behind the words
     * the lists complete to.
     */
    private fun arabicEndingCandidates(lower: String, merged: HashMap<String, Double>) {
        if (wordChecker === WordChecker.NONE) return
        val sources = walkSources()
        for (e in ArabicClitics.endings(lower)) {
            if (e.whole == lower) continue
            val stem = rankedDictionaryScore(e.stem, sources)
            if (!stem.isFinite() || !ArabicClitics.takes(e, wordChecker::accepts)) continue
            val damp = if (e.typedEnding > 0) ARABIC_PREFIX_DAMP else ARABIC_ENDING_DAMP
            merged.merge(e.whole, stem - damp, ::maxOf)
        }
    }

    /**
     * Completions of the part after [lower]'s last hyphen, each put back
     * behind the parts in front of it, into [merged]. Only when every part in
     * front is a word, so a dash inside a code or an address completes nothing,
     * and corrections of the last part only when it is not a word already.
     * Damped by [COMPOUND_TAIL_DAMP], and lifted by how often the word
     * follows the part before the hyphen where the pairs have seen the two
     * together (`avez-v` is *avez-vous* long before it is *avez-ville*).
     * Returned rather than merged: [mergeCompoundTails] puts them in once the
     * whole word's own completions are known.
     */
    private fun compoundTailCandidates(
        lower: String,
        limit: Int,
        touch: List<TouchPoint?>?,
    ): List<Pair<String, Double>> {
        val cut = lower.lastIndexOf('-')
        if (cut <= 0 || cut == lower.length - 1) return emptyList()
        val head = lower.substring(0, cut + 1)
        val tail = lower.substring(cut + 1)
        val parts = head.dropLast(1).split('-')
        if (parts.size >= MAX_COMPOUND_PARTS) return emptyList()
        if (!parts.all { it.isNotEmpty() && (inDictionaries(it) || userLexicon.contains(it)) }) return emptyList()
        val tailKnown = inDictionaries(tail) || userLexicon.contains(tail)
        val tailTouch = touch?.takeIf { it.size == lower.length }?.subList(cut + 1, lower.length)
        val k = maxOf(limit * 2, WALK_K)
        val model = touchModelField
        val scoring = if (model != null && tailTouch != null && tailTouch.any { it != null }) {
            FuzzyBeamSearch.TouchScoring(model, tailTouch)
        } else {
            null
        }
        val walked = beam.search(
            walkSources(), tail, proximity, k / 2, beamWorkspace.get(),
            touch = scoring, habits = editHabitsField,
        )
        val before = parts.last()
        val out = ArrayList<Pair<String, Double>>()
        for (c in dampMismatchedLanguages(walked)) {
            if (c.edits > 0 && tailKnown) continue
            if ('-' in c.word || ' ' in c.word || contractionStub(c.word, tail)) continue
            val word = WordKey.of(c.word)
            out.add(head + word to c.score - COMPOUND_TAIL_DAMP + contextBoost(contextCount(before, null, word)))
        }
        return out
    }

    /**
     * Puts [tails], the made-up compounds of [compoundTailCandidates], into
     * [merged], behind every compound a source vouches for whole.
     *
     * A made-up compound scores as its last part does, and that part is
     * often one of the commonest words there are: `grands-p` offered
     * *grands-par*, *grands-pour* and *grands-plus* over the listed
     * *grands-parents*, which the strip had been showing until the `p` went
     * in, and Portuguese `conhecê-l` put *conhecê-localizada* over
     * *conhecê-la*. So the compounds that are known whole, the lists' own
     * ([walked]) and the clitic forms already in [merged] ([founded]), are
     * lifted just over the best made-up one, in their own order.
     */
    private fun mergeCompoundTails(
        lower: String,
        tails: List<Pair<String, Double>>,
        founded: List<String>,
        walked: List<FuzzyBeamSearch.ScoredCandidate>,
        merged: HashMap<String, Double>,
    ) {
        val top = tails.maxOf { it.second }
        val whole = LinkedHashSet<String>()
        for (word in founded) if ('-' in word && word.lowercase().startsWith(lower)) whole.add(word)
        for (c in walked) {
            if (c.edits == 0 && c.completedChars > 0 && '-' in c.word && c.word.lowercase().startsWith(lower)) whole.add(c.word)
        }
        whole.sortedByDescending { merged[it] ?: Double.NEGATIVE_INFINITY }.forEachIndexed { i, word ->
            merged.merge(word, top + COMPOUND_FOUNDED_LEAD - i * FOLLOWER_STEP, ::maxOf)
        }
        for ((word, score) in tails) merged.merge(word, score, ::maxOf)
    }

    /**
     * [words], the suggestions for [typed], read a part at a time (#413):
     * every made-up compound keeps the parts before the last hyphen exactly as
     * they were typed, its last part is cased the way the part being typed is,
     * and that part is its label. A word known whole
     * ([isWholeCompound]), one that changes an earlier part, an address and a
     * phrase come back as they are, with no label.
     *
     * A part that is blocked or offensive on its own is left out, unless it is
     * what was typed: it reads as that word once it stands alone.
     *
     * Null when [typed] has no part after a hyphen yet, when nothing in
     * [words] is shown by its part, and in a language whose capitals are
     * letters.
     */
    fun compoundParts(typed: String, words: List<String>): CompoundParts? {
        val cut = typed.lastIndexOf('-')
        if (cut <= 0 || cut == typed.length - 1 || caseExact) return null
        val head = typed.substring(0, cut + 1)
        val tail = typed.substring(cut + 1)
        // One letter in capitals is the start of a name or of a word in
        // capitals, and only the rest of what was typed tells which.
        val caseModel = if (tail.length == 1 && lettersAllUpper(typed)) typed else tail
        val labels = HashMap<String, String>()
        val shown = LinkedHashSet<String>()
        for (word in words) {
            val rest = madeUpPart(head, word)
            if (rest == null) {
                shown.add(word)
                continue
            }
            // What was typed stays exactly that, whatever case its list has it in.
            val part = if (word.equals(typed, ignoreCase = true)) {
                tail
            } else {
                matchCase(caseModel, displayForm(rest.lowered())).takeUnless(::suppressed) ?: continue
            }
            shown.add(head + part)
            labels[head + part] = part
        }
        return if (labels.isEmpty()) null else CompoundParts(shown.toList(), labels)
    }

    /** What follows [head] in [word], when [word] only goes on from it and nothing knows it whole. */
    private fun madeUpPart(head: String, word: String): String? {
        if (word.length <= head.length || !word.startsWith(head, ignoreCase = true)) return null
        val rest = word.substring(head.length)
        if ('-' in rest || rest.any { it == '@' || it.isWhitespace() }) return null
        return rest.takeUnless { isWholeCompound(word) }
    }

    /**
     * Whether something knows [word], a hyphenated one, as a whole: a word
     * list, the user's own words, a contact, an app, their clips and notes, or
     * a Portuguese verb with its pronoun. Its parts being words is not enough
     * ([knownCompound]), and neither is the spelling checker, which accepts
     * any compound of words it knows.
     */
    fun isWholeCompound(word: String): Boolean {
        val lower = word.lowered()
        return inDictionaries(lower) || userLexicon.isEstablished(lower, learnedWordMinCount) ||
            contacts.contains(lower) || apps.contains(lower) || passages.contains(lower) ||
            writesPortuguese() && PortugueseClitics.isEnclitic(lower, ::listedOrLearned)
    }

    private fun apostropheReading(lower: String): ElisionReading? {
        if (!apostropheFixes) return null
        var best: ElisionReading? = null
        for (langId in mixLanguageIds()) {
            val reading = (contractionReading(lower, langId) ?: elisionReading(lower, langId) ?: romanianHyphenReading(lower, langId))
                ?.takeUnless { hidesRepair(lower, it.spelling) } ?: continue
            if (best == null || reading.score > best.score) best = reading
        }
        return best
    }

    /**
     * Whether [spelling], an apostrophe repair of [lower], is one the user has
     * hidden. An elision asked this already ([elisionReading]); the tables of
     * contractions did not, so with *don't* on Never suggest a swipe over
     * `dont`, or `dont` typed and spaced, still wrote it (#1669). The lone `i`
     * and `i'm` only take a capital, which puts in no other word.
     */
    private fun hidesRepair(lower: String, spelling: String): Boolean =
        !spelling.equals(lower, ignoreCase = true) && suppressed(spelling)

    /** Whether [lower] is spelled like a contraction that would be put right but for being hidden. */
    private fun hiddenContraction(lower: String): Boolean = apostropheFixes &&
        mixLanguageIds().any { langId -> Apostrophes.fix(lower, langId)?.let { hidesRepair(lower, it) } == true }

    /**
     * [lower] read as an English contraction typed without its apostrophe:
     * `thats` is *that's*, `dont` is *don't* (#128, #240).
     *
     * A table rather than the lists, because the lists cannot answer it —
     * they are tokenised at the apostrophe like every other corpus, so they
     * hold `thats` as a word and `that's` as a rarer one, and the commoner
     * spelling is the wrong one. [Apostrophes] already refuses every form
     * that is a word in its own right (*its*, *were*, *well*), so a hit here
     * is certain in a way an elision reading never is: it leads the typed
     * spelling in the strip, by [CONTRACTION_LEAD], exactly as it overrides
     * it at commit. A strip that disagreed with the space bar would be the
     * bug this fixes.
     *
     * Certain in English, that is. The table only knows which spellings are
     * English words; `im` is not one, but it is one of the commonest German
     * words there are. So where the field is being written in another
     * language of the mix and that language has the typed spelling, the
     * contraction drops to an offer behind it, exactly as an ambiguous
     * English form does (#425).
     */
    private fun contractionReading(lower: String, langId: String): ElisionReading? {
        if (!Apostrophes.servesLanguage(langId)) return null
        val fixed = Apostrophes.fix(lower, langId)
            ?: return declaredReading(lower, Apostrophes.offer(lower, langId))
        // A repair the user took back with backspace is held back the way any
        // undone correction is (#402): offered on the strip behind what was
        // typed, never committed over it, for as long as the undo memory says.
        // One undo is enough. An ordinary correction's first undo is a
        // handicap on its score, but a table repair has no score to weigh
        // against anything, so a handicap would leave it firing exactly as
        // before once the in-process block ran out (#425).
        val undone = when (correctionStats.penalty(lower, fixed)) {
            CorrectionStats.Penalty.PENALIZED,
            CorrectionStats.Penalty.PROBATION,
            CorrectionStats.Penalty.BLOCKED,
            -> true
            CorrectionStats.Penalty.NONE -> false
        }
        if (undone || wordOfWrittenLanguage(lower, langId)) return declaredReading(lower, fixed)
        val scored = maxOf(finiteScore(fixed.lowercase()), finiteScore(lower))
        return ElisionReading(fixed, scored + CONTRACTION_LEAD, shadowed = true)
    }

    /**
     * Whether [lower] is a word of the language the field is being written
     * in, when that language is not [tableLang], the one whose table made the
     * repair: `im` typed into German (#425), `wars` typed into English (#518).
     *
     * The written language rather than every language of the mix, so an
     * English keyboard carrying German as a secondary still repairs `im`
     * while its field is English, and stops the moment detection sees the
     * field has turned German. Only that language's own words count — the
     * classification the field mix itself makes ([languagesOwning]).
     */
    private fun wordOfWrittenLanguage(lower: String, tableLang: String): Boolean {
        val written = detectedLanguageId()
        if (written.isEmpty() || baseLanguage(written) == baseLanguage(tableLang)) return false
        return written in languagesOwning(lower)
    }

    private fun baseLanguage(id: String): String = id.substringBefore('-').substringBefore('_')

    /**
     * [lower] read as the contraction it spells when it is also a word of its
     * own: `ill` is *I'll* as often as it is ill (#384).
     *
     * Offered, never committed, and never ahead of what was typed: the
     * contraction takes its own count, or [DECLARED_TRAIL] behind the typed
     * word's where the list has it lower (the downloadable list, tokenised at
     * the apostrophe, barely has it at all), and stops just short of the typed
     * word either way. That keeps it on the strip above the long tail of
     * completions without the strip preferring a reading the space bar will
     * not make.
     *
     * The pair stands on the commoner of the two. `id` is rarer than
     * *identify*, *idiot* and *ideas*, but *I'd* is commoner than all three;
     * held behind `id`'s own count it fell off a three-slot strip with `id`.
     * So where the contraction outranks the typed word, the typed word is
     * lifted to the contraction's standing ([ElisionReading.typedScore]) and
     * the contraction sits just behind it.
     *
     * [fixed] is the table's own answer for a repair the user has undone,
     * which drops to exactly this standing.
     */
    private fun declaredReading(lower: String, fixed: String? = Apostrophes.offer(lower)): ElisionReading? {
        if (fixed == null) return null
        // Strip scores, beside the walk's own words.
        val typed = rankedDictionaryScore(lower)
        val own = rankedDictionaryScore(fixed.lowercase())
        if (typed == Double.NEGATIVE_INFINITY) {
            if (own == Double.NEGATIVE_INFINITY) return null
            return ElisionReading(fixed, own, shadowed = false)
        }
        val standing = maxOf(typed, own)
        val score = minOf(maxOf(own, standing - ln(DECLARED_TRAIL)), standing - DECLARED_BEHIND)
        return ElisionReading(fixed, score, shadowed = false, typedScore = standing.takeIf { it > typed })
    }

    /** [rankedDictionaryScore] with an unknown word's negative infinity read as zero. */
    private fun finiteScore(word: String): Double =
        rankedDictionaryScore(word).takeIf { it > Double.NEGATIVE_INFINITY } ?: 0.0

    /**
     * [lower] read as an elision typed without its apostrophe (#215): the
     * spelling with the apostrophe, its score for the strip, and whether it
     * is the reading to *commit* — the fused spelling is unknown to every
     * list, or known only as a stand-in the word after the prefix outnumbers
     * [ELISION_SHADOW_RATIO] times over, the way an accentless stand-in is
     * judged. Null where the language does not elide, or the grammar
     * ([Elisions]) admits no split, or the lists hold no word for the rest.
     *
     * The score is the rest's own when the fused spelling is unknown — an
     * elision explains every key pressed, and an edit that drops the prefix
     * does not — and that minus the ratio's log when it is a word, so a real
     * word that happens to split (`tas`, `lune`) leads its elided reading in
     * the strip by the same margin that keeps it from being corrected.
     */
    private fun elisionReading(lower: String, langId: String): ElisionReading? {
        val rules = Elisions.rulesFor(langId) ?: return null
        val splits = rules.splits(lower)
        if (splits.isEmpty()) return null
        // The word after the prefix has to be a word of *this* language; the
        // fused spelling being a word is a question for the whole mix. See
        // [languageSources].
        val own = languageSources(langId)
        if (own.isEmpty()) return null
        // The fused spelling counts as the word it is with its accents back:
        // `meme` is *même* with the accents left off, not an unknown spelling
        // for *m'ème*, and `tete` is *tête* before it is *t'été* (#1520). The
        // lookup finds the typed spelling itself too, whichever scores higher.
        val typed = accentedLookup(lower)?.second ?: Double.NEGATIVE_INFINITY
        val typedRank = accentedLookup(lower, ranked = true)?.second ?: Double.NEGATIVE_INFINITY
        val price = ln(ELISION_SHADOW_RATIO)
        var best: ElisionReading? = null
        // A list a person put together holds the fused spelling because it is
        // a word (`ma`, `ta`, `jeté`), not because a tokenizer cut `m'a` at
        // its apostrophe: it is offered the elision and never rewritten to it.
        val vouched = typed != Double.NEGATIVE_INFINITY && curatedHolds(lower)
        // A word the user put in their dictionary, Android's personal
        // dictionary or the grammar's own list of fused spellings that are
        // words (`ta`, `ma`) is a word they mean: the elision is offered on
        // the strip and never committed over it (#1520).
        val kept = userLexicon.isAddedByHand(lower) || systemDictionary.contains(lower) || rules.isWordToo(lower)
        for (split in splits) {
            // `ta` is *t'a*: a function word whose accented twin is another
            // word keeps the spelling typed unless [Elisions] respells it.
            val bare = rules.keepsBare(split)
            val (word, score) = rules.respelled(split)
                ?.let { spelled ->
                    dictionaryScore(spelled, own).takeIf { it > Double.NEGATIVE_INFINITY }?.let { spelled to it }
                }
                ?: listedElision(split, own, accents = !bare)
                ?: (if (bare) dictionaryScore(split.rest, own).takeIf { it > Double.NEGATIVE_INFINITY }?.let { split.rest to it } else null)
                ?: accentedLookup(split.rest, own)
                ?: continue
            val spelling = split.spell(word)
            // The blacklist names what the strip shows, the whole elision.
            if (suppressed(word) || suppressed(spelling)) continue
            // An elision the user took back, or set to Never under Corrections
            // you undid, is held back the way an undone contraction is
            // ([contractionReading]): offered, never committed (#1520).
            val undone = correctionStats.penalty(lower, spelling) != CorrectionStats.Penalty.NONE
            // A spelling no word begins with is an elision whatever a list
            // has counted: `aujourdhui` is never a word, and `hui` is never
            // anything else, so the ratio between them says nothing.
            val known = typed != Double.NEGATIVE_INFINITY && !rules.alwaysElides(split.prefix)
            // A word far commoner than what follows it is not offered the
            // split at all: `quand` is not shown *qu'and* because a list has
            // an English "and" in it somewhere.
            if (known && typed - score > ln(ELISION_OFFER_FLOOR)) continue
            // The ratios above on the counts as stored. On the strip, the
            // reading stands as far from the typed spelling as the counts put
            // it, so a spelling the ratio rewrites still leads and a real word
            // that splits still trails; unknown, it scores as its word does.
            val shown = if (known) {
                val apart = typedRank + (score - typed) - price
                // Held back, it trails what was typed, the way the space bar
                // leaves it: a strip leading with it would be the bug again.
                if (kept || undone) minOf(apart, typedRank - DECLARED_BEHIND) else apart
            } else {
                dictionaryScore(word.lowercase(), own, ranked = true).takeIf { it.isFinite() } ?: score
            }
            val reading = ElisionReading(
                spelling = spelling,
                score = shown,
                shadowed = !kept && !undone && (!known || (!vouched && score - typed >= price)),
            )
            if (best == null || reading.score > best.score) best = reading
        }
        return best
    }

    /** Whether [walker] holds [word] among its [rank] commonest; true too for a word of a list that ranks none. */
    private fun ranksWithin(walker: TrieWalker, word: String, rank: Int): Boolean {
        var node = walker.root
        for (ch in word) {
            node = walker.child(node, ch)
            if (node < 0) return false
        }
        return walker.isWord(node) && walker.rankOfFrequency(walker.frequency(node)) <= rank
    }

    /**
     * [lower] read as a Romanian word typed without its hyphen: `mam` is
     * *m-am*, `dami` is *dă-mi* (#1990). See [RomanianHyphens] for the rule.
     * Null when the lists hold no such spelling, or the fused one is the
     * commoner of the two.
     */
    private fun romanianHyphenReading(lower: String, langId: String): ElisionReading? {
        if (baseLanguage(langId) != RomanianHyphens.LANGUAGE) return null
        if (lower.length !in RomanianHyphens.MIN_LENGTH..RomanianHyphens.MAX_LENGTH) return null
        if (!lower.all { it.isLetter() }) return null
        val own = languageSources(langId)
        if (own.isEmpty()) return null
        // The whole mix is asked about the fused spelling, as for an elision:
        // `team` is a word while English is typed too.
        val typed = accentedLookup(lower)?.second ?: Double.NEGATIVE_INFINITY
        var spelling: String? = null
        var score = Double.NEGATIVE_INFINITY
        // A spelling the user has typed often enough to be theirs needs only
        // to be the commoner one: *fa-il* is hardly in any list.
        var theirs = false
        for (at in 1 until lower.length) {
            val whole = lower.substring(0, at) + '-' + lower.substring(at)
            val (word, found) = accentedLookup(whole, own) ?: continue
            if (found <= score || suppressed(word)) continue
            spelling = word
            score = found
            theirs = userLexicon.isEstablished(word, learnedWordMinCount)
        }
        val word = spelling ?: return null
        val known = typed != Double.NEGATIVE_INFINITY
        if (known && score <= typed) return null
        val kept = userLexicon.isAddedByHand(lower) || systemDictionary.contains(lower) ||
            RomanianHyphens.isWordToo(lower) || curatedHolds(lower)
        val undone = correctionStats.penalty(lower, word) != CorrectionStats.Penalty.NONE
        val shadowed = !kept && !undone && when {
            theirs -> true
            known -> score - typed >= ln(RomanianHyphens.SHADOW_RATIO)
            // Nothing to measure it against, so it has to be a common one:
            // the tail of the list is slips the corpus kept.
            else -> own.any { it.tier == FuzzyBeamSearch.Tier.DICTIONARY && ranksWithin(it.walker, word, RomanianHyphens.COMMON_RANK) }
        }
        val ranked = dictionaryScore(word, own, ranked = true).takeIf { it.isFinite() } ?: score
        val typedRank = accentedLookup(lower, ranked = true)?.second ?: Double.NEGATIVE_INFINITY
        // Written unasked, it leads the strip; only offered, it stands behind
        // what was typed, so the strip shows what the space bar does.
        val shown = when {
            !known -> ranked
            shadowed -> maxOf(ranked, typedRank + CONTRACTION_LEAD)
            else -> minOf(ranked, typedRank - DECLARED_BEHIND)
        }
        return ElisionReading(word, shown, shadowed)
    }

    /**
     * The word after [split]'s prefix as the lists themselves write the
     * elision, with that word's score: `ma` is *m'a* where a list holds
     * `m'a`, never *m'à* because `à` outnumbers `a`. The rest as typed and
     * its accented twin are both asked; the elision listed higher wins. Null
     * when no list holds either elision whole, which leaves the choice to
     * the rest's own counts.
     */
    private fun listedElision(
        split: Elisions.Split,
        own: List<FuzzyBeamSearch.WalkSource>,
        accents: Boolean = true,
    ): Pair<String, Double>? {
        val rests = if (accents) {
            listOfNotNull(split.rest, accentedLookup(split.rest, own)?.first).distinct()
        } else {
            listOf(split.rest)
        }
        var best: Pair<String, Double>? = null
        var bestWhole = Double.NEGATIVE_INFINITY
        for (rest in rests) {
            val whole = dictionaryScore(split.spell(rest).lowercase(), own)
            if (whole == Double.NEGATIVE_INFINITY || whole <= bestWhole) continue
            val score = dictionaryScore(rest, own).takeIf { it > Double.NEGATIVE_INFINITY } ?: whole
            bestWhole = whole
            best = rest to score
        }
        return best
    }

    private class ElisionReading(
        val spelling: String,
        val score: Double,
        val shadowed: Boolean,
        /** The strip score the typed word is lifted to, when this reading holds it up; see [declaredReading]. */
        val typedScore: Double? = null,
    )

    /**
     * The apostrophe [word] was typed without, or null when it needs none:
     * "thats" → "that's", "cest" → "c'est", "quil" → "qu'il" (#215, #240).
     *
     * Every language's route in one call — the English table, an elision
     * language's word lists — so its callers do not have to know which one
     * the keyboard is on. Applied at commit, ahead of autocorrect, and to a
     * glide's readings. Only a spelling that is not vouched for as a word of
     * its own is rewritten; see [apostropheReading].
     */
    fun elide(word: String): String? {
        val reading = apostropheReading(word.lowered()) ?: return null
        if (!reading.shadowed) return null
        return matchCase(word, apostropheCase(reading.spelling)).takeIf { it != word }
    }

    /** An apostrophe [spelling] as this field wants it: `i'm` where [automaticCapitals] are off. */
    private fun apostropheCase(spelling: String): String =
        if (automaticCapitals || caseExact) spelling else spelling.lowered()

    /**
     * The apostrophe spelling [word] may have been meant as, when it is a
     * word of its own and so is left alone: "id" → "I'd", "lune" → "l'une"
     * (#384). The other half of [elide]: the reading the strip offers right
     * behind what was typed, and the space bar never commits.
     */
    fun apostropheOffer(word: String): String? {
        val reading = apostropheReading(word.lowered()) ?: return null
        if (reading.shadowed) return null
        return matchCase(word, apostropheCase(reading.spelling)).takeIf { it != word }
    }

    /**
     * [word] with the capital a space gives it, when its case is all the space
     * changes (#620): `i` is written `I` by the apostrophe repair, when
     * [apostrophes] are fixed, or by [dictionaryCapital] where the space
     * [corrects]. Null when it stays as typed, or another word goes in.
     */
    fun spaceCapital(word: String, apostrophes: Boolean, corrects: Boolean): String? {
        if (word.isEmpty()) return null
        val lower = word.lowered()
        val fixed = (if (apostrophes) elide(word) else null)
            ?: (if (corrects && !caseExact && word == lower) dictionaryCapital(lower)?.apply else null)
        return fixed?.takeIf { it != word && it.equals(word, ignoreCase = true) }
    }

    /** [Apostrophes.fixExplicit] for a glided [word], less a contraction the user has hidden (#1669). */
    fun declaredContraction(word: String): String? =
        Apostrophes.fixExplicit(word)?.takeUnless { hidesRepair(word.lowered(), it) }?.let(::apostropheCase)

    /** [Apostrophes.leadsAfter] for a glided [word], less a contraction the user has hidden (#1669). */
    fun leadingContraction(word: String, previousWord: String?): String? =
        Apostrophes.leadsAfter(word, previousWord)?.takeUnless { hidesRepair(word.lowered(), it) }?.let(::apostropheCase)

    /**
     * The engine's own verdict on [word], from the dictionaries and the walk
     * alone; see [decideCorrection] for the contract.
     */
    private fun decideOrdinary(
        word: String,
        lower: String,
        touch: List<TouchPoint?>?,
        timingMultiplier: Double,
        keys: KeySets? = null,
        fastTyping: Boolean = false,
    ): CorrectionDecision {
        // A shadowed spelling is protected by neither the lists nor the
        // lexicon. The lexicon learned it only because a list vouched for it.
        val known = inDictionaries(lower) || userLexicon.isEstablished(lower, learnedWordMinCount)
        // Kept for [recheckPrevious] whatever happens below: a real word typed
        // for another ("on" for "in") is exactly what the next word gives away.
        if (readWholePhrases) noteTaps(lower, touch, timingMultiplier)
        if (known && !accentShadowed(lower, touch) && !typoShadowed(lower, touch, keys) &&
            !romanizedSlipShadowed(lower)
        ) {
            val rare = rareSpellingFix(word, lower, touch, keys)
            // A listed word is read whole too, held to the decoder's far higher
            // bar for a word a list holds: the last word of a message has no
            // next word to give it away. Never a word the user vouched for or
            // only another of their languages holds ([standsAsTyped]), and
            // never one with digits.
            if (rare == null && readWholePhrases && inDictionaries(lower) && lower.none { it.isDigit() } &&
                !standsAsTyped(lower)
            ) {
                val listed = wholeReading(lower, touch, timingMultiplier)
                listed?.apply?.let { fixed ->
                    return CorrectionDecision(
                        apply = matchCase(word, fixed),
                        certainty = listed.certainty,
                        complexity = if (' ' in fixed) 1.0 else complexityOfEdit(lower, fixed),
                    )
                }
            }
            return CorrectionDecision(offer = rare)
        }
        // A word the spelling checker accepts stands, shadowed or not: its
        // rules vouch for it where a frequency list only counted it.
        if (spellAccepted(word)) return NO_CORRECTION
        // A verb form (-s, -ed, -ing) the list left out while keeping the verb (#395).
        if (!known && (englishSources || englishAsSecondary) &&
            Inflections.isVerbForm(lower) { inDictionaries(it) }
        ) {
            return NO_CORRECTION
        }
        if (knownCompound(lower)) return NO_CORRECTION
        // Contact and app names are known words too — never "corrected" away.
        // So is a word of a clip or a note the user asked to have suggested
        // (#1453): a name copied a moment ago is typed on purpose.
        if (contacts.contains(lower) || apps.contains(lower) || passages.contains(lower)) return NO_CORRECTION
        // Digits: exactly one digit may be a number-row slip (when the IME
        // buffers those); anything more digit-heavy is deliberate input —
        // codes, model numbers — and is never rewritten.
        val digits = lower.count { it.isDigit() }
        if (digits > 0 && !digitSlipsPossible(lower, digits, fastTyping)) return NO_CORRECTION
        // Two slipped digits in a short word are two edits, past the one a
        // walk of under five letters is allowed, so "y97" never reached "you".
        // Read them directly instead: each digit as the letters under it.
        if (fastTyping && digits >= 2) {
            fastDigitReading(lower)?.let { return CorrectionDecision(apply = matchCase(word, it), certainty = 1.0) }
        }

        // The taps read whole first: a reading that clearly beats what was
        // typed is applied; one that only comes close waits for the rules
        // below to find nothing better, and is offered then.
        val whole = if (readWholePhrases && digits == 0) {
            wholeReading(lower, touch, timingMultiplier)
        } else {
            null
        }
        whole?.apply?.let { fixed ->
            return CorrectionDecision(
                apply = matchCase(word, fixed),
                certainty = whole.certainty,
                complexity = if (' ' in fixed) 1.0 else complexityOfEdit(lower, fixed),
            )
        }

        // The walk ranks WALK_K deep for the strip's context boosts, but the
        // silent-replacement decision stays on the same top-8 it has always
        // judged: a rank-20 word must never fire as a correction, nor may it
        // appear as the runner-up that tightens (or loosens) the gate.
        val typos = typoAllowance(lower.length)
        val shaped = rankedFor(
            lower, FuzzyBeamSearch.AUTOCORRECT_K / 2, touch, keys,
        ).take(FuzzyBeamSearch.AUTOCORRECT_K).filter { c ->
            // Silent replacement only trusts classic one-edit shapes: a single
            // edit within one character of the typed length, or the
            // one-extra-letter completion the old insert-at-end edit produced.
            // Two-edit words and edited-then-completed words stay in the strip
            // — and, crucially, they don't stand in as runner-ups that block
            // an otherwise-unopposed correction. A suppressed word
            // (blacklisted or offensive) is never a target either.
            // Exact shapes only: a pure edit with no completion tail, or the
            // one-extra-letter pure completion. An edited-then-completed
            // inflection ("questiom" -> "questions") must be neither a target
            // nor the runner-up that blocks the real fix.
            // Slips are the exception to "one edit": a word whose taps each
            // landed a little wide ("rgw" for "the") is one kind of error made
            // several times, so any number of slips plus at most one real
            // edit is a fix in place, as long as nothing was completed.
            // Slips mixed with a real edit apply only when eager: that mix
            // is what rewrites a correctly typed new word (see [SlipFixes]).
            // A word whose only changes are its digits put back as the
            // letters under them is one kind of slip made once per digit, the
            // way a run of wide taps is; at full speed it counts as such
            // whatever the number of digits allowed.
            val digitFix = fastTyping && digits > 0 && c.completedChars == 0 &&
                c.edits <= digits && digitSubShape(lower, c.word)
            val correctionShaped = if (digitFix) {
                true
            } else if (c.slips > 0) {
                c.completedChars == 0 && c.edits - c.slips <= maxOf(1, typos) &&
                    (slipFixes == SlipFixes.EAGER || !mixesSlips(c)) && slipsLean(lower, c, touch)
            } else when (c.edits) {
                // The typed word with its accents put back is a fix in place:
                // same letters, same length.
                0 -> if (c.accents > 0) {
                    c.completedChars == 0
                } else {
                    c.completedChars == 1 && c.word != lower
                }
                1 -> c.completedChars == 0
                // A typo budget from the user's setting replaces the classic
                // two-edit rule outright (#1541).
                else -> c.completedChars == 0 && if (typos > 0) {
                    c.edits <= typos
                } else {
                    c.edits == 2 && autocorrectConfidence < TWO_EDIT_FIXES_BELOW
                }
            }
            // A digit-carrying word is only ever fixed in place: same length,
            // letters untouched, the digit swapped for a letter. A deletion
            // ("room3" -> "room") or completion reading would rewrite text
            // the user typed on purpose.
            correctionShaped && !suppressed(c.word) && !contractionStub(c.word, lower) &&
                (digits == 0 || digitSubShape(lower, c.word))
        }.map { c ->
            // A one-extra-letter completion rides the walk at zero cost, but
            // as a *correction* it is the old insert-at-end edit and must
            // carry that edit's weight — both as a target and as the
            // runner-up that gates someone else's correction.
            if (c.edits == 0 && c.accents == 0) {
                FuzzyBeamSearch.ScoredCandidate(
                    c.word, c.score - FuzzyBeamSearch.COST_INSERT_ADJACENT,
                    FuzzyBeamSearch.COST_INSERT_ADJACENT, 1, 0, c.tier,
                    c.dictScore - FuzzyBeamSearch.COST_INSERT_ADJACENT,
                    c.userScore - FuzzyBeamSearch.COST_INSERT_ADJACENT,
                )
            } else {
                c
            }
        }.mapNotNull { c ->
            // Pair penalties: an exact correction the user undid is blocked
            // (never a target, never the runner-up that gates another fix);
            // a once-reverted pair fights with a heavy handicap and loses
            // its shortcut privileges.
            when (correctionStats.penalty(lower, c.word)) {
                CorrectionStats.Penalty.BLOCKED -> null
                CorrectionStats.Penalty.PENALIZED -> FuzzyBeamSearch.ScoredCandidate(
                    c.word, c.score - PAIR_PENALTY, c.editCost, c.edits,
                    c.completedChars, c.tier,
                    Double.NEGATIVE_INFINITY, Double.NEGATIVE_INFINITY, c.accents, c.slips,
                )
                // A pair on probation keeps its honest score, because the only
                // thing it is here to do is clear the offer margin, and a
                // handicap would quietly make sure it never did. What stops it
                // applying itself is the explicit bar below; what stops the
                // two-source shortcut is the same pair of dead scores the
                // penalized case uses.
                CorrectionStats.Penalty.PROBATION -> FuzzyBeamSearch.ScoredCandidate(
                    c.word, c.score, c.editCost, c.edits,
                    c.completedChars, c.tier,
                    Double.NEGATIVE_INFINITY, Double.NEGATIVE_INFINITY, c.accents, c.slips,
                )
                CorrectionStats.Penalty.NONE -> c
            }
        }.sortedWith(
            compareByDescending<FuzzyBeamSearch.ScoredCandidate> { it.score }.thenBy { it.word }
        )
        // A reading that spends every keystroke as pressed and only puts
        // accents back explains the word completely, and one that calls a key
        // mistyped does not. So an edited reading is no rival to it, however
        // common: `sie` is `się`, not a slip for `nie`, and `zona` is `żona`,
        // not `ona` with a stray letter (#200). Accent readings still compete
        // among themselves, so `zle` stays open between `źle` and `żle`.
        val candidates = shaped.filter { it.edits == 0 && it.accents > 0 }.ifEmpty { shaped }

        // Two independent sources naming the same word is confidence enough
        // on its own.
        var bestDict: String? = null
        var bestDictScore = Double.NEGATIVE_INFINITY
        var bestUser: String? = null
        var bestUserScore = Double.NEGATIVE_INFINITY
        for (c in candidates) {
            if (c.dictScore > bestDictScore) {
                bestDictScore = c.dictScore
                bestDict = c.word
            }
            if (c.userScore > bestUserScore) {
                bestUserScore = c.userScore
                bestUser = c.word
            }
        }
        val twoSources = bestDict != null && bestUser != null && bestDict == bestUser
        // Under the learned gate the agreement is one feature among the rest.
        if (twoSources && !learnedGate && bestDict != null) {
            return CorrectionDecision(
                apply = matchCase(word, bestDict),
                // Nothing this engine can say is more certain than the
                // bundled dictionaries and the user's own lexicon arriving at
                // the same word independently.
                certainty = 1.0,
                complexity = complexityOf(lower, candidates.first { it.word == bestDict }),
            )
        }

        val effectiveConfidence = (
            autocorrectConfidence *
                (if (adaptiveConfidence) correctionStats.confidenceMultiplier() else 1.0) *
                timingMultiplier *
                // A digit between letters at full speed is a thumb on the
                // number row far more often than a code, so its fix needs
                // less of a lead.
                (if (fastTyping && digits > 0) EAGER_DIGIT_CONFIDENCE else 1.0)
            ).coerceIn(MIN_AUTOCORRECT_CONFIDENCE, MAX_AUTOCORRECT_CONFIDENCE)
        val gate = ln(effectiveConfidence)
        val top = candidates.firstOrNull()
        // With no runner-up, a synthetic floor stands in: an unopposed but weak
        // candidate (rare word reached by an expensive edit) must not fire just
        // because nothing else was nearby.
        // An eager mixed reading never stands as the runner-up that blocks a
        // cleaner fix: it is the speculative one of the two.
        val runnerUp = if (top != null && !mixesSlips(top)) {
            candidates.drop(1).firstOrNull { !mixesSlips(it) }
        } else {
            candidates.getOrNull(1)
        }
        val margin = if (top == null) {
            Double.NEGATIVE_INFINITY
        } else {
            top.score - (runnerUp?.score ?: SOLO_RUNNER_UP_SCORE)
        }
        // The learned gate ([Confidence]): one probability over everything
        // the margin rule and its shapes weigh one by one, when the user has
        // it on. Null keeps the margin rule, and so does a slip onto the
        // number row: the gate was fitted on words without a digit in them, so
        // it reads one as any other changed letter and never clears it.
        val probability = if (learnedGate && top != null && !digitSlipClear(lower, digits, top.word, fastTyping)) {
            val lmScores = contextModel?.scores(candidates.map { it.word })
            val lmTop = lmScores?.getOrNull(0) ?: Float.NaN
            val lmSorted = lmScores?.filterNot { it.isNaN() }?.sortedDescending().orEmpty()
            val lmBest = lmSorted.firstOrNull() ?: Float.NaN
            val lmView = contextModel?.gateView(lower)
            Confidence.probability(
                Confidence.Case(
                    margin = margin,
                    topScore = top.score,
                    topEditCost = top.editCost,
                    topEdits = top.edits,
                    topSlips = top.slips,
                    topAccents = top.accents,
                    topCompleted = top.completedChars,
                    topInDictionary = top.dictScore.isFinite(),
                    topInLexicon = top.userScore.isFinite(),
                    twoSources = twoSources,
                    mixesSlips = mixesSlips(top),
                    typedLength = lower.length,
                    hasRunner = runnerUp != null,
                    runnerEditCost = runnerUp?.editCost ?: 0.0,
                    candidates = candidates.size,
                    lmTop = lmTop,
                    lmBest = lmBest,
                    timing = Confidence.timingFeature(timingMultiplier),
                    typedShadowed = known,
                    lmTyped = lmView?.logprob ?: Float.NaN,
                    lmTypedRank = lmView?.rank ?: -1,
                    lmEntropy = lmView?.entropy ?: Float.NaN,
                    lmSecond = lmSorted.getOrNull(1) ?: Float.NaN,
                    lmTypedPieces = lmView?.piecesLogprob ?: Float.NaN,
                ),
            )
        } else {
            null
        }
        val applyBar = Confidence.applyThreshold(effectiveConfidence)
        // A candidate the user has already rejected once. It still ranks, but
        // it neither fires nor gets asked about: being told twice is worse
        // than not being helped.
        val topPenalty = if (top == null) {
            CorrectionStats.Penalty.NONE
        } else {
            correctionStats.penalty(lower, top.word)
        }
        val penalized = topPenalty != CorrectionStats.Penalty.NONE
        // A retired pair on probation is the one exception to "rejected once,
        // never asked again": it has been quiet for months of saves, and the
        // alternative is a word that stays wrong forever with nothing ever
        // saying why.
        val probation = topPenalty == CorrectionStats.Penalty.PROBATION
        val single = when {
            top == null -> null
            // Probation buys a question, never an answer. This pair is still
            // retired; it may only reach the offer below.
            probation -> null
            // A penalized candidate with no competition stays a suggestion:
            // the user already told us once that this exact fix was wrong.
            candidates.size == 1 && penalized -> null
            probability != null -> top.word.takeIf { probability >= applyBar }
            margin < gate -> null
            else -> top.word
        }
        if (single != null && top != null) {
            return CorrectionDecision(
                apply = matchCase(word, single),
                certainty = if (probability != null) {
                    ((probability - applyBar) / (1.0 - applyBar)).coerceIn(0.0, 1.0)
                } else {
                    certaintyOf(margin, gate)
                },
                complexity = complexityOf(lower, top),
            )
        }
        // Two letters typed the wrong way round (#1105).
        if (single == null && !probation) {
            swapFix(lower, candidates, top, gate)?.let { fix ->
                return CorrectionDecision(
                    apply = matchCase(word, fix.word),
                    certainty = SWAP_FIX_CERTAINTY,
                    complexity = complexityOf(lower, fix),
                )
            }
        }
        // No single word explains the typed string; a missing space might.
        val split = splitCorrection(lower, top?.score, effectiveConfidence, touch)?.let { reading ->
            // A compounding language writes a long word nobody listed as one
            // word more often than it drops a space: Dutch `aankan` is not
            // *aan kan*. The split is asked about, never put in.
            if (reading.apply != null && writesCompounds()) SplitVerdict(offer = reading.apply) else reading
        }
        split?.apply?.let {
            return CorrectionDecision(
                apply = matchCase(word, it),
                // A split held to the same margin as any other correction, so
                // it is as certain as they come — but it is also the one
                // correction that changes how many words the sentence has,
                // which no reader misses and no finger slip explains. The
                // complexity carries the whole verdict here.
                certainty = 1.0,
                complexity = 1.0,
            )
        }
        // Nothing was confident enough to apply. Something may still be worth
        // asking about: this is where a correction that was probably right
        // used to be dropped on the floor because "probably" is not enough to
        // rewrite somebody's word behind their back.
        // Being rejected once keeps a pair off the chip. Probation is the one
        // way back onto it.
        val mayBeOffered = probation || !penalized
        val clearsOffer = if (probability != null) {
            probability >= Confidence.offerThreshold(effectiveConfidence)
        } else {
            margin >= gate * OFFER_MARGIN_FRACTION
        }
        // A space slip the tap only half vouched for already beat every word
        // by the full margin, so it is asked about ahead of a word that only
        // came close.
        val offer = split?.offer ?: top
            ?.takeIf { mayBeOffered }
            ?.takeIf { clearsOffer }
            ?.word
            ?: whole?.offer
        return CorrectionDecision(offer = offer?.let { matchCase(word, it) })
    }

    /** What [wholeReading] made of a buffer: a reading to apply or to offer, and how sure. */
    private class WholeReading(val apply: String?, val offer: String?, val certainty: Double)

    /**
     * The buffer's taps read whole by `wm-engine`'s decoder: every way of
     * spelling them as listed words, priced by where each tap landed, by the
     * letters left out, doubled or swapped and by a space typed on a letter
     * or not at all, with each word weighed by how likely it is after the ones
     * before it (the pair packs, the bundled pairs, the user's own pairs and
     * the context model when one is open). Measured on whole sentences typed
     * by a hand fitted to real phone taps, it is what cut the words left wrong
     * from about a third to under a tenth.
     *
     * Null when it cannot run: a primary language other than English, no
     * touch model, a letter the layout's keys do not carry, or a source with
     * no Rust twin. The apply margin follows the
     * confidence slider, so the slider still decides how bold autocorrect is.
     * A reading the user has undone, or one with a word they never want
     * suggested, is neither applied nor offered.
     */
    private fun wholeReading(lower: String, touch: List<TouchPoint?>?, timingMultiplier: Double): WholeReading? {
        // Measured on the languages in [WHOLE_READING_LANGUAGES] only, and it
        // weighs every list alike where the rules damp a secondary language:
        // the others keep the rules.
        if (!readsWhole()) return null
        val model = touchModelField ?: return null
        if (lower.length !in 1..WHOLE_READING_MAX_LENGTH || lower.any { !model.knows(it) }) return null
        val call = decoderCall(timingMultiplier) ?: return null
        val points = pointsOf(lower, touch)
        val scale = call.scale
        val before = sentence.takeLast(WHOLE_READING_CONTEXT).map { WordKey.of(it) }
        val lm = call.lm
        val out = DoubleArray(5)
        // A library older than this engine has no decoder: the rules carry on.
        val verdict = try { PredictionNative.decoderDecide(
            call.handles, call.kinds, lower,
            model.keyOrder, model.centerPairs, points, null,
            model.sigmaValue / KeyTouchModel.SIGMA, model.decoderSpread,
            before.toTypedArray(), ngramPack.nativeHandles(),
            call.seeds,
            lm?.sessionHandle ?: 0L, if (lm != null) WHOLE_READING_MODEL_WEIGHT else 0.0,
            register.ordinal, contextField.ordinal, lm?.let(::contextSlot) ?: 0,
            WHOLE_READING_MARGIN * scale, WHOLE_READING_KNOWN_MARGIN * call.held,
            gateConfidence(call), out,
        ) } catch (_: UnsatisfiedLinkError) {
            return null
        }
        // A reading that only changes the case of what was typed is no
        // correction: the capital came from a list's spelling, which is
        // [dictionaryCapital]'s question, asked before this one (#1358).
        fun usable(text: String): Boolean = text.isNotEmpty() && text.lowered() != lower &&
            text.split(' ').none { suppressed(it) || contractionStub(it, lower) } &&
            correctionStats.penalty(lower, text) == CorrectionStats.Penalty.NONE
        var apply = verdict.getOrNull(0)?.let(::readingCase)?.takeIf(::usable)
        var offer = verdict.getOrNull(1)?.let(::readingCase)?.takeIf(::usable)
        // German writes `hierhergestellt` and `zweihundertachtundneunzig` as
        // one word whether or not a list holds it; read as words with the
        // spaces put back they came out as *hier hergestellt* and, a letter
        // changed on the way, *zweihundert achtundzwanzig*. In a compounding
        // language a reading that splits the buffer is offered, not applied.
        // So is one that breaks up a long word with nothing to show for it.
        if (apply != null && ' ' in apply && (writesCompounds() || breaksUp(lower, apply, points))) {
            offer = apply
            apply = null
        }
        val margin = WHOLE_READING_MARGIN * scale
        return WholeReading(apply, offer, if (apply != null) certaintyOf(out[0], margin.coerceAtLeast(1e-6)) else 0.0)
    }

    /**
     * A decoder reading in the capitals the keyboard writes its words with
     * (#1358). The decoder reads a capital on its own lower-case key for free
     * and hands each word back as the list it came from spells it, and the
     * bundled AOSP list ([phraseList]) keeps thousands of words with a
     * capital: `Will`, `Mark`, `Ham`, `Curry`, and names that are everyday
     * words in a language typed in Latin letters. Those capitals were put in
     * mid-sentence on the space bar, while the strip and a glide, which never
     * read that list, gave the same word in small letters.
     *
     * Each word is decided as [displayForm] decides every other: the user's
     * own spelling, Android's dictionary, then a list's capital under
     * "Capitals from the word list". A word that no list or learned word holds
     * in small letters keeps the capital the decoder found, since a name is
     * all it is known as.
     */
    private fun readingCase(text: String): String {
        if (text.isEmpty()) return text
        return text.split(' ').joinToString(" ") { word ->
            val key = word.lowered()
            if (key == word) return@joinToString displayForm(word)
            val shown = displayForm(key)
            when {
                shown != key -> shown
                !automaticCapitals || inDictionaries(key) || userLexicon.contains(key) -> key
                else -> word
            }
        }
    }

    /**
     * Whether the language in front is one [wholeReading] was measured on
     * ([WHOLE_READING_LANGUAGES]); English whenever its lists are in the mix.
     */
    private fun readsWhole(): Boolean = englishSources ||
        primaryLanguageId.substringBefore('-').substringBefore('_').lowercase() in WHOLE_READING_LANGUAGES

    /** An x, y per letter of [lower] (NaN where a tap has none), or null without taps for each. */
    private fun pointsOf(lower: String, touch: List<TouchPoint?>?): FloatArray? =
        touch?.takeIf { it.size == lower.length }?.let { taps ->
            FloatArray(taps.size * 2) { i ->
                val tap = taps[i / 2]
                when {
                    tap == null -> Float.NaN
                    i % 2 == 0 -> tap.x
                    else -> tap.y
                }
            }
        }

    /** Keeps the taps of [lower] for [noteCommit] to hand to [recheckPrevious]. */
    private fun noteTaps(lower: String, touch: List<TouchPoint?>?, timingMultiplier: Double) {
        val model = touchModelField
        pendingTaps = if (readsWhole() && model != null && lower.length in 1..WHOLE_READING_MAX_LENGTH &&
            lower.all { model.knows(it) }
        ) {
            ReadTaps(lower, pointsOf(lower, touch), timingMultiplier)
        } else {
            null
        }
    }

    /** What a decoder call needs besides the taps: its sources, the slider's scale on the margins, the pairs and the model. */
    private class DecoderCall(
        val handles: LongArray,
        val kinds: IntArray,
        val scale: Double,
        /** The slider's ratio after the adaptive and typing-speed factors, for the fitted gate. */
        val confidence: Double,
        /** The bundled pairs' handle ([SeedBigrams.nativeHandle]). */
        val seeds: Long,
        val lm: ContextModel?,
    ) {
        /**
         * [scale] never below the default slider's, for the bars a lower
         * slider must not lower (Telegram 14840): a word a list holds,
         * replaced at the space, and a word already committed, rewritten
         * behind the caret. Scaled straight, a slider at its lowest end made
         * those bars 0, so any reading a hair ahead rewrote a correctly typed
         * word, and the previous one with it. The one-word rules never
         * touched a listed word at any setting, and the slider's text says
         * so; the slider still raises these bars.
         */
        val held: Double get() = maxOf(scale, 1.0)
    }

    /**
     * The walk's sources and the bundled AOSP list as decoder handles, with
     * the margin scale the confidence slider sets; null when a source has no
     * Rust twin or there is none.
     */
    private fun decoderCall(timingMultiplier: Double): DecoderCall? {
        // The AOSP English list is English's: typed German must not read as
        // English words because the list happened to be loaded.
        val extra = if (englishSources) {
            phraseList.walkers().map { FuzzyBeamSearch.WalkSource(it, 0.0, FuzzyBeamSearch.Tier.DICTIONARY) }
        } else {
            emptyList()
        }
        val sources = walkSources() + extra
        val handles = LongArray(sources.size)
        val kinds = IntArray(sources.size)
        var count = 0
        val scratch = ChildBuffer()
        for (src in sources) {
            val handle = NativeFuzzySearch.handleOf(src.walker, scratch)
            if (handle == NativeFuzzySearch.SKIP) continue
            if (handle == 0L) return null
            handles[count] = handle
            kinds[count] = NativeFuzzySearch.kindOf(src.walker)
            count++
        }
        // A word list to read against, not only what the user has typed: with
        // the lexicon alone every word it lacks would look like a typo of one
        // it holds.
        if (count == 0 || (0 until count).all { kinds[it] == NativeFuzzySearch.KIND_LEXICON }) return null
        val effective = (
            autocorrectConfidence *
                (if (adaptiveConfidence) correctionStats.confidenceMultiplier() else 1.0) *
                timingMultiplier
            ).coerceIn(MIN_AUTOCORRECT_CONFIDENCE, MAX_AUTOCORRECT_CONFIDENCE)
        // First asked here: a library from before the handle has decoder
        // calls that take other arguments, so none of them may be made.
        val seeds = try {
            seedBigrams.nativeHandle
        } catch (_: UnsatisfiedLinkError) {
            return null
        }
        return DecoderCall(
            handles.copyOf(count),
            kinds.copyOf(count),
            ln(effective) / ln(DEFAULT_AUTOCORRECT_CONFIDENCE),
            effective,
            seeds,
            contextModelField,
        )
    }

    /**
     * The confidence the decoder's fitted gate decides at (`decoder::Gate`),
     * or 0 for its fixed margins: the gate under the learned-gate setting. It
     * carries one set of weights for readings the context model weighed and
     * one for readings made without it, and picks between them itself.
     */
    private fun gateConfidence(call: DecoderCall): Double = if (learnedGate) call.confidence else 0.0

    /**
     * Whether the taps leave room for [c]'s slips: each tap it reads as the
     * key next door has to have landed on that key's side of the key it hit.
     *
     * The walk prices a slip on a tempered spread, half a key wide, so a tap
     * dead on the middle of `t` still reads as a slip of `y` for two nats, and
     * a short word nobody has listed, typed exactly, became the commoner word
     * two keys over: the name `Tom` to `Yok` on a Turkish list, `grey` to
     * `feet` on a US one. A finger that meant the other key and landed here
     * came down near the edge between the two, almost never past the middle
     * of this one. So a reading made of several slips needs every one of its
     * taps at least [SLIP_LEAN_SEVERAL] of the way from the centre of the key
     * hit towards the key read, and a single slip only needs its tap not to
     * lean away. On a hand scattering 0.27 of a key that gives up about one
     * true slip in twelve of the first kind and none to speak of in the
     * second, and turns away most readings the taps never pointed at.
     *
     * True without taps, for a reading with a real edit beside its slips, and
     * for a letter the layout has no key for: nothing to measure.
     */
    private fun slipsLean(lower: String, c: FuzzyBeamSearch.ScoredCandidate, touch: List<TouchPoint?>?): Boolean {
        val model = touchModelField ?: return true
        if (touch == null || touch.size != lower.length) return true
        if (c.edits != c.slips || c.word.length != lower.length) return true
        val need = if (c.slips >= 2) SLIP_LEAN_SEVERAL else SLIP_LEAN_ONE
        for (i in lower.indices) {
            val typed = lower[i]
            val read = c.word[i].lowercaseChar()
            if (typed == read) continue
            val tap = touch[i] ?: continue
            val from = model.center(typed) ?: continue
            val to = model.center(read) ?: continue
            val dx = to.x - from.x
            val dy = to.y - from.y
            val span = dx * dx + dy * dy
            if (span <= 0f) continue
            val lean = ((tap.x - from.x) * dx + (tap.y - from.y) * dy) / span
            if (lean < need) return false
        }
        return true
    }

    /**
     * Whether the language in front writes its compounds as one word
     * ([COMPOUNDING_LANGUAGES]): there an unknown long word is a compound far
     * more often than two words with the space left out.
     */
    private fun writesCompounds(): Boolean = baseLanguage(primaryLanguageId) in COMPOUNDING_LANGUAGES

    /**
     * Whether [reading] breaks the long word [typed] into pieces nothing
     * vouches for ([BrokenWords]), [points] being its taps as [pointsOf] has
     * them. Only in the languages that build their long words from endings.
     */
    private fun breaksUp(typed: String, reading: String, points: FloatArray?): Boolean {
        if (baseLanguage(primaryLanguageId) !in BrokenWords.LANGUAGES) return false
        return BrokenWords.isBroken(
            typed,
            reading,
            knownPair = { left, right -> knownPhrase(left.lowered(), right.lowered()) },
            barTap = { at ->
                val y = points?.getOrNull(at * 2 + 1)
                val center = touchModelField?.center(typed[at])
                y != null && center != null && typed[at] in spaceAdjacentKeys && y - center.y >= SPACE_SLIP_MIN_DROP
            },
        )
    }

    /** A reading that spends slips and a real edit together. */
    private fun mixesSlips(c: FuzzyBeamSearch.ScoredCandidate): Boolean = c.slips > 0 && c.edits > c.slips

    /**
     * The word [lower] spells with one neighbouring pair of letters swapped
     * back, when the margin rule found no word clear enough to apply (#1105).
     *
     * A swap keeps every letter the user typed, so it is the better account of
     * `wnat` than `what` with the `n` a slip for `h`, though `what` is the
     * commoner word and ranks first; and the margin rule, seeing two close
     * words, applied neither. So: the best listed word one swap away, applied
     * when it is not far rarer than the strip's best ([SWAP_FIX_RIVAL_RATIO]),
     * and when no second swap reads nearly as well — `hwo` is `who` and `how`,
     * and stays as typed. Not at the slider's most careful end. Only listed
     * words: a pair the user undid has lost its list score in [candidates].
     */
    private fun swapFix(
        lower: String,
        candidates: List<FuzzyBeamSearch.ScoredCandidate>,
        top: FuzzyBeamSearch.ScoredCandidate?,
        gate: Double,
    ): FuzzyBeamSearch.ScoredCandidate? {
        if (top == null || autocorrectConfidence >= MAX_AUTOCORRECT_CONFIDENCE) return null
        val swaps = candidates.filter {
            it.edits == 1 && it.slips == 0 && it.completedChars == 0 && it.accents == 0 &&
                it.dictScore.isFinite() && EditOps.isOneSwap(lower, it.word.lowercase())
        }
        val fix = swaps.firstOrNull() ?: return null
        val rival = swaps.getOrNull(1)
        if (rival != null && fix.score - rival.score < gate) return null
        if (fix.score < top.score - ln(SWAP_FIX_RIVAL_RATIO)) return null
        return fix
    }

    /**
     * How far a correction cleared its bar, mapped onto 0..1.
     *
     * 0 sits exactly on the gate; half the scale is one whole extra gate's
     * worth of margin, and it flattens towards 1 from there. A ratio rather
     * than a fixed scale so that moving the confidence slider moves what
     * counts as "sure" with it — a correction that scraped past a demanding
     * gate is no surer than one that scraped past a lenient one.
     */
    private fun certaintyOf(margin: Double, gate: Double): Double {
        val surplus = (margin - gate).coerceAtLeast(0.0)
        return surplus / (surplus + gate)
    }

    /**
     * How far [candidate] strays from the typed [lower], on 0..1.
     *
     * Two things make a correction worth a second look. The edit's own cost
     * says whether the keyboard can explain the slip at all: a neighbouring
     * key or a transposition is a finger landing badly, while a far
     * substitution is a letter the user reached for on purpose. And the
     * word's length says how easy the change is to miss — a swapped letter in
     * the middle of a long word goes by unread in a way a three-letter fix
     * never does.
     */
    private fun complexityOf(
        lower: String,
        candidate: FuzzyBeamSearch.ScoredCandidate,
    ): Double {
        // A slip spends nothing of the edit budget, so editCost never sees it;
        // each one counts as half a far substitution here, which puts a word
        // rewritten at two or more keys at the top of the scale.
        val spent = candidate.editCost + candidate.slips * FuzzyBeamSearch.COST_SUB_FAR / 2
        val shape = (spent / FuzzyBeamSearch.COST_SUB_FAR).coerceIn(0.0, 1.0)
        val length = ((lower.length - PLAIN_WORD_LENGTH) / PLAIN_WORD_SPAN).coerceIn(0.0, 1.0)
        return COMPLEXITY_SHAPE_WEIGHT * shape + (1.0 - COMPLEXITY_SHAPE_WEIGHT) * length
    }

    /**
     * [complexityOf] for a taught fix, which has no walk behind it to price
     * the edit: one slip reads as a near one, two as a far one, and the word's
     * length weighs in exactly as it does for the engine's own corrections.
     */
    private fun complexityOfEdit(lower: String, fixed: String): Double {
        val edits = EditOps.distance(lower, fixed)
        val shape = (edits.toDouble() / CorrectionMemory.MAX_EDITS).coerceIn(0.0, 1.0)
        val length = ((lower.length - PLAIN_WORD_LENGTH) / PLAIN_WORD_SPAN).coerceIn(0.0, 1.0)
        return COMPLEXITY_SHAPE_WEIGHT * shape + (1.0 - COMPLEXITY_SHAPE_WEIGHT) * length
    }

    /**
     * Missing-space autocorrect: "kortehobe" → "korte hobe", including the
     * fat-fingered-space reading ("amibtomake" → "ami tomake"). Considered
     * only after every single-word gate declined, and held to the same
     * confidence discipline: the best split must beat the best single-word
     * candidate, the runner-up split, and the solo floor by the gate margin,
     * with halves of at least two letters. The committed text becomes two
     * words — the IME's learn/revert paths already handle multi-word commits.
     *
     * Either reading is applied only when its halves are a phrase the
     * keyboard has seen together ([knownPhrase]). Two listed words are not
     * evidence of two words meant: the lists carry every short fragment a
     * corpus produced ("co", "fig", "ox", "zap"), so nearly any unlisted word
     * — a name, a product, jargon — breaks into two of them somewhere, and
     * that is far commoner than a missed spacebar that happens to fall
     * exactly between two words. Until the pair is known the split stays a
     * strip suggestion. The dropped-letter reading needs the low tap on top;
     * a tap only in the lower half of the key makes it an offer instead.
     *
     * A spelling already in the user's lexicon is theirs, established or
     * not, and is never split.
     */
    private fun splitCorrection(
        lower: String,
        bestWordScore: Double?,
        effectiveConfidence: Double,
        touch: List<TouchPoint?>?,
    ): SplitVerdict? {
        if (!autocorrectSplits) return null
        if (lower.length < SPLIT_AUTOCORRECT_MIN_LENGTH) return null
        if (userLexicon.contains(lower)) return null
        val known = splitCandidates(lower, touch)
            .filter { reading ->
                // A one-letter first half only from a space slip, which
                // [splitCandidates] allows for a word as common as `i` alone.
                !suppressed(reading.left) && !suppressed(reading.right) && reading.right.length >= 2 &&
                    (reading.left.length >= 2 || reading.dropped) &&
                    knownPhrase(reading.left, reading.right)
            }
            .sortedWith(compareByDescending<SplitReading> { it.score }.thenBy { it.text })
        fun clears(reading: SplitReading): Boolean {
            // The same pair memory word corrections use: a split the user
            // reverted is never forced on them again, nor asked about.
            if (correctionStats.penalty(lower, reading.text) != CorrectionStats.Penalty.NONE) return false
            val rival = maxOf(
                bestWordScore ?: Double.NEGATIVE_INFINITY,
                known.firstOrNull { it !== reading }?.score ?: Double.NEGATIVE_INFINITY,
                SOLO_RUNNER_UP_SCORE,
            )
            return reading.score - rival >= ln(effectiveConfidence)
        }
        // Applied: an exact split, or a dropped letter whose tap leaned well
        // toward the spacebar. Every reading is its rival, the ones only asked
        // about included.
        known.firstOrNull { !it.dropped || it.leaned }
            ?.takeIf(::clears)
            ?.let { return SplitVerdict(apply = it.text) }
        // Asked: the best reading of all is a dropped letter tapped in the
        // lower half of its key, but not low enough to apply (#1107), with the
        // same phrase and the same margin.
        val asked = known.firstOrNull()?.takeIf { it.dropped && !it.leaned && clears(it) } ?: return null
        return SplitVerdict(offer = asked.text)
    }

    /** What [splitCorrection] makes of a run: a split to apply, or one to offer. */
    private class SplitVerdict(val apply: String? = null, val offer: String? = null)

    /**
     * True when [candidate] is [typed] with its single digit swapped for a
     * letter next to it on the number row and every other character
     * untouched. Next to it, because the reading is a claim about where a
     * thumb landed: `3` is the `w`, `e` or `r` under it, never a `y` four
     * keys over. The walk priced that `y` as any far slip, so `ton3` had
     * `tony` close enough behind `tone` to block it (#1107).
     */
    /**
     * Whether a word carrying [digits] digits may still be a slip on the number
     * row. One digit may be, when the IME buffers them at all; at full speed
     * ([fastTyping]) up to [EAGER_DIGIT_SLIPS], as long as a letter is left
     * for the reading to stand on. A digit leading the word is never a run of
     * them ("10am"), and never ahead of what follows a number: "5pm", "4th"
     * and "3kg" are what they say.
     */
    private fun digitSlipsPossible(lower: String, digits: Int, fastTyping: Boolean): Boolean {
        if (!digitSlipCorrections) return false
        val limit = if (fastTyping) EAGER_DIGIT_SLIPS else 1
        if (digits > limit || digits >= lower.length) return false
        if (lower[0].isDigit()) {
            if (lower.length > 1 && lower[1].isDigit()) return false
            if (lower.substring(1) in NUMBER_SUFFIXES) return false
        }
        return true
    }

    /**
     * The word [lower] spells with each digit read as a letter next to it on
     * the number row, when one listed word clearly leads (twice the next
     * one's frequency); null otherwise. Only ever a handful of spellings: a
     * digit sits over two or three letters.
     */
    private fun fastDigitReading(lower: String): String? {
        var readings = listOf("")
        for (ch in lower) {
            val options = if (ch.isDigit()) proximityField.neighborsOf(ch).filter { it.isLetter() } else ch.toString()
            if (options.isEmpty()) return null
            readings = readings.flatMap { head -> options.map { head + it } }
            if (readings.size > MAX_DIGIT_READINGS) return null
        }
        val listed = readings
            .filter { !suppressed(it) && correctionStats.penalty(lower, it) != CorrectionStats.Penalty.BLOCKED }
            .map { it to dictionaryFrequencyOf(it) }
            .filter { it.second > 0 }
            .sortedByDescending { it.second }
        val top = listed.firstOrNull() ?: return null
        val next = listed.getOrNull(1)
        return top.first.takeIf { next == null || top.second >= next.second * 2 }
    }

    /**
     * Whether the one digit of [lower] is so plainly a slip onto the number
     * row that [candidate], with the letter under it in its place, may be
     * judged without the learned gate. The digit has to stand between letters
     * ("h3llo"), end a word that is none without it ("hous3", never "plan3"),
     * or, at full speed, start one the same way ("5yped"). Under four letters,
     * or five with the digit last, a digit is as often meant: "h2o", "mp3",
     * "co2" and "ps5" stay with the gate, and so does a word made from one
     * people spell with a digit: "sk8ing", "co2s".
     */
    private fun digitSlipClear(lower: String, digits: Int, candidate: String, fastTyping: Boolean): Boolean {
        if (digits != 1 || lower.length < MIN_CLEAR_DIGIT_SLIP || !digitSubShape(lower, candidate)) return false
        val rest = when {
            lower.last().isDigit() -> if (lower.length > MIN_CLEAR_DIGIT_SLIP) lower.dropLast(1) else return false
            lower.first().isDigit() -> if (fastTyping) lower.drop(1) else return false
            else -> {
                val stem = lower.indexOfFirst { it.isDigit() } + 1
                return lower.substring(0, stem) !in DIGIT_STEMS || lower.substring(stem) !in DIGIT_STEM_ENDINGS
            }
        }
        return !inDictionaries(rest) && !userLexicon.isEstablished(rest, learnedWordMinCount)
    }

    private fun digitSubShape(typed: String, candidate: String): Boolean {
        if (candidate.length != typed.length) return false
        for (i in typed.indices) {
            val t = typed[i]
            if (t.isDigit()) {
                if (candidate[i].isDigit() || !proximityField.areAdjacent(t, candidate[i])) return false
            } else if (candidate[i] != t) {
                return false
            }
        }
        return true
    }

    /** True when [word] has letters and every one of them is uppercase. */
    private fun isAllCaps(word: String): Boolean = isAllCapsWord(word)

    /**
     * The spelling a candidate should be offered in.
     *
     * Every trie here is keyed lower case, so a word the user writes with a
     * capital comes back off a completion or a swipe stripped of it and has to
     * be re-picked from the strip every single time (#44). This puts it back
     * from the two stores that record how the user themselves spells a word:
     * their own learned-word case memory, and the platform dictionary they
     * typed the entry into by hand. After those, the word list's own capital
     * (#481), unless the user pinned the word in lower case.
     *
     * Only lower-case candidates are touched. A candidate that already carries
     * case came from a source that knows better than this does — a contact
     * name, an app label, an email address — and re-deciding it here would
     * throw that away.
     *
     * Contacts and app labels deliberately do *not* feed this. They already
     * hand their own completions over capitalized, and consulting them for
     * every candidate would capitalize ordinary words that happen to be
     * somebody's name or an app's ("Will", "Photos", "Files").
     */
    fun displayOf(word: String): String {
        if (word.isEmpty()) return word
        if (!automaticCapitals && !caseExact) return withoutCapitals(word)
        val key = word.lowercase()
        if (key != word) return word
        // The list's commonest spelling, before anything the user's own case
        // memory says: in such a language a capital is a letter, and the one
        // vote the memory keeps per key cannot tell two words apart.
        if (caseExact) caseSpellings(key).firstOrNull()?.let { return it }
        userLexicon.displayOf(key)?.let { own -> if (!shoutedEverydayWord(key, own)) return own }
        // Or the capital they gave it in the other Vietnamese tone style.
        toneTwin(key)?.let { twin ->
            userLexicon.displayOf(twin)
                ?.takeUnless { shoutedEverydayWord(twin, it) }
                ?.let(VietnameseTones::other)
                ?.let { return it }
        }
        // Pinned with no spelling on file is pinned in small letters: the
        // store keeps no shape for "ok", so nothing else may give it one (#1043).
        if (userLexicon.isCasePinned(key)) return word
        val listed = listSpelling(key)
        return platformCapital(key, listed) ?: listed ?: word
    }

    /**
     * [word] as [automaticCapitals] off leaves it: in small letters, unless the
     * user pinned a spelling for it. An address is stored text, not a word.
     */
    private fun withoutCapitals(word: String): String {
        if ('@' in word) return word
        val lower = word.lowered()
        return userLexicon.displayOf(lower)?.takeIf { userLexicon.isCasePinned(lower) } ?: lower
    }

    /**
     * The capital Android's personal dictionary gives [key], when a word list
     * does not write the word in small letters ([listed] is the lists' own
     * capital, if any). Other keyboards write to that dictionary as they
     * learn: Samsung's and Gboard's leave "Make", "Where", "What" and "FOR"
     * there from a sentence start or caps lock, and every one of them was
     * offered mid-sentence and committed off a glide in that case. Respelling
     * the word on the word card helped only while its capitals stayed kept:
     * switched off, Android's entry answered again (#1359, #1433).
     * [dictionaryCapital] has asked this of a capital it applies since #620;
     * a name added on purpose ("Wasi", "Boston") is no list's word and keeps
     * its capital.
     */
    /**
     * Whether [own], the personal dictionary's spelling of [key], is a word
     * the lists write in small letters held in capitals throughout ("FOR"),
     * with nobody having kept those capitals on purpose (#1433).
     *
     * A shout is never a spelling of an everyday word: it is caps lock, a
     * heading, or a stroke drawn twice through shift, and every glide and
     * suggestion of the word then came out shouted, mid-sentence or not. The
     * card's Keep these capitals switch turned off left it there for good,
     * since a glide casts no vote to wear it down. So it is only honoured
     * pinned; an acronym the lists know ("FBI") is the lists' capital, read
     * after this, and a name of the user's own is no list's word.
     */
    private fun shoutedEverydayWord(key: String, own: String): Boolean =
        own.codePointCount(0, own.length) > 1 && lettersAllUpper(own) &&
            !userLexicon.isCasePinned(key) && spellsInLowerCase(key)

    private fun platformCapital(key: String, listed: String?): String? =
        systemWordCases[key]?.takeIf { it == listed || !inDictionaries(key, includePlatform = false) }

    /**
     * [displayOf], in the Vietnamese tone style in use. Not for a word that
     * carries its own capitals: a contact's name is spelled as its owner
     * spells it. [typed] is the word typed so far; see [inToneStyle].
     */
    private fun displayForm(word: String, typed: String = ""): String =
        displayOf(if (toneStyle() == null || word.any(Char::isUpperCase)) word else inToneStyle(word, typed))

    /**
     * Applies the typed word's capitalization pattern to a suggestion. Letters
     * are judged by code point — see `WordCase.kt` — or a cased script outside
     * the BMP reads as all capitals and every suggestion for it is shouted.
     */
    private fun matchCase(typed: String, suggestion: String): String = when {
        // A capital is a letter there, so following the typed pattern would
        // spell another word: the spelling that agrees with it is chosen instead.
        caseExact -> caseExactForms(suggestion, typed).firstOrNull() ?: suggestion
        typed.codePointCount(0, typed.length) > 1 && lettersAllUpper(typed) ->
            if (turkicCase) TurkicCase.upper(suggestion) else suggestion.uppercase()
        startsUpperCase(typed) -> if (turkicCase) TurkicCase.capitalized(suggestion) else capitalizeFirst(suggestion)
        else -> suggestion
    }

    /** A [word] with the quote mark it was opened with, and the one closing it when that is typed too. */
    private class Quoted(val open: String, val word: String, val close: String) {
        fun around(answer: String): String = open + answer + close
    }

    /**
     * [typed] taken apart when it is a word in single quotes, `'Samp` or
     * `'Sampel'` (#1621), or null. The mark is an apostrophe, which the
     * buffer holds as a letter, so the word was looked up with it: the quote
     * counted as a slip, hid the capital behind it, and went missing when a
     * suggestion was picked. A word some list writes with the mark in front
     * (Dutch `'s`, English `'twas`) is that word and not a quote.
     */
    private fun quoted(typed: String): Quoted? {
        if (caseExact || typed.length < 2 || !WordContext.isApostrophe(typed[0])) return null
        val start = typed.indexOfFirst { !WordContext.isApostrophe(it) }
        if (start < 0 || !typed[start].isLetter()) return null
        val lower = typed.lowered()
        if (inDictionaries(lower) || learnedInEitherStyle(lower)) return null
        val end = if (typed.last() == typed[0]) typed.length - 1 else typed.length
        return Quoted(typed.substring(0, start), typed.substring(start, end), typed.substring(end))
    }

    /** Whether the language being typed cases `i` the Turkish way ([TurkicCase]). */
    private val turkicCase: Boolean get() = TurkicCase.applies(primaryLanguageId)

    /**
     * What was typed, in lower case as the language being typed writes it:
     * a Turkish `İ` is `i` and its `I` is `ı`, so `İyi` is looked up as the
     * `iyi` the lists hold.
     */
    private fun String.lowered(): String = if (turkicCase) TurkicCase.lower(this) else lowercase()
}

/** The key [SuggestionEngine.phoneticPicks] files a pick under. */
fun phoneticPickKey(languageId: String, typed: String): String = "$languageId\u0000$typed"

/**
 * A read-only set of words packed end to end into one string and found by
 * binary search, for the big fixed word sets the engine only ever asks
 * `in` of ([SuggestionEngine.offensiveByLanguage], [SuggestionEngine.regionalAvoid]).
 *
 * A `HashSet<String>` spends about 28 bytes on each short word's `String` and
 * another 40 on its node and table slot; here a word costs its characters and
 * one `Int` of [starts], so English's 7,748 offensive words are 94 KB instead
 * of 530 KB a set. A look-up is about 13 short comparisons where the hash
 * set made one, asked once per candidate the strip weighs.
 */
internal class PackedWordSet private constructor(
    /** Every word, distinct and in [String.compareTo] order, end to end. */
    private val text: PackedText,
    /** Word `i` is `text[starts[i] until starts[i + 1]]`. */
    private val starts: IntArray,
) : AbstractSet<String>() {

    override val size: Int get() = starts.size - 1

    override fun contains(element: String): Boolean {
        var low = 0
        var high = size - 1
        while (low <= high) {
            val mid = (low + high) ushr 1
            val cmp = compareAt(mid, element)
            when {
                cmp < 0 -> low = mid + 1
                cmp > 0 -> high = mid - 1
                else -> return true
            }
        }
        return false
    }

    /** Word [i] against [key], ordered as [String.compareTo] orders them, without cutting the word out. */
    private fun compareAt(i: Int, key: String): Int {
        val start = starts[i]
        val length = starts[i + 1] - start
        val shared = minOf(length, key.length)
        for (k in 0 until shared) {
            val diff = text[start + k] - key[k]
            if (diff != 0) return diff
        }
        return length - key.length
    }

    override fun iterator(): Iterator<String> = object : Iterator<String> {
        private var next = 0

        override fun hasNext(): Boolean = next < size

        override fun next(): String {
            if (next >= size) throw NoSuchElementException()
            val word = text.substring(starts[next], starts[next + 1])
            next++
            return word
        }
    }

    companion object {
        private val EMPTY = PackedWordSet(PackedText.of(""), IntArray(1))

        /** [words] packed; a set that already is one comes back as it is. */
        fun of(words: Set<String>): PackedWordSet {
            if (words is PackedWordSet) return words
            if (words.isEmpty()) return EMPTY
            val sorted = words.toTypedArray()
            sorted.sort()
            val starts = IntArray(sorted.size + 1)
            var total = 0
            for ((i, word) in sorted.withIndex()) {
                starts[i] = total
                total += word.length
            }
            starts[sorted.size] = total
            val text = StringBuilder(total)
            for (word in sorted) text.append(word)
            return PackedWordSet(PackedText.of(text), starts)
        }
    }
}
