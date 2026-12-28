package com.wasimaster.wmkeyboard.spell

import android.Manifest
import android.content.ComponentCallbacks2
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.ContactsContract
import android.service.textservice.SpellCheckerService
import android.view.textservice.SentenceSuggestionsInfo
import android.view.textservice.SuggestionsInfo
import android.view.textservice.TextInfo
import com.wasimaster.wmkeyboard.core.grammar.GrammarChecker
import com.wasimaster.wmkeyboard.core.grammar.GrammarLint
import com.wasimaster.wmkeyboard.core.prediction.ContactEmails
import com.wasimaster.wmkeyboard.core.prediction.ContactNames
import com.wasimaster.wmkeyboard.core.script.LanguageRegistry
import com.wasimaster.wmkeyboard.core.settings.GrammarDialect
import com.wasimaster.wmkeyboard.core.settings.SettingsRepository
import com.wasimaster.wmkeyboard.core.settings.SpellCheckerSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.text.BreakIterator
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * WM Keyboard as Android's spell checker: the red underline in other apps,
 * and the fixes a tap on it offers.
 *
 * One service, two halves. Spelling comes from the same word lists the strip
 * reads (#511), in every language with a list on the phone: the downloaded
 * list, English's bundled one, the lists the user imported, and the words
 * learned from them on top. Where the language has a Hunspell dictionary, a
 * GiellaLT speller or Voikko, that is asked too (#1833): no list holds every
 * Hungarian case ending or compound, and their rules do. Grammar
 * comes from Harper, for English only and only where the build carries it;
 * its own spelling lints are dropped, because the word lists are the spelling
 * authority and Harper's are case-sensitive ("github" against "GitHub").
 *
 * There used to be two services, one per half, both listed in Android's
 * settings under the same name. The merged one keeps the Harper component's
 * class name: Android remembers the chosen checker by component, and an app
 * cannot change that choice, so renaming it would silently switch spell
 * checking off for everyone who had picked it.
 *
 * Runs in the app's own process, independent of the keyboard, so it works in
 * every app even when WM Keyboard is not the active input method. Nothing runs
 * until the user picks it under the system's spell checker setting. What it
 * has open is shared by every app's session and let go when nobody has asked
 * for a while ([OpenSpellLanguages]).
 */
/**
 * Undoes the old builds' switch-off. A build made without Harper (F-Droid)
 * used to disable the spell checker component, and a component's enabled
 * state survives an update; the merged checker has word lists to answer with
 * in every build, so it belongs in Android's settings everywhere.
 */
object SpellCheckerComponent {

    /** Writes only when the state is wrong, so a process start pays one read. */
    fun restore(context: Context) {
        val component = ComponentName(context, HarperSpellCheckerService::class.java)
        val pm = context.packageManager
        runCatching {
            if (pm.getComponentEnabledSetting(component) == PackageManager.COMPONENT_ENABLED_STATE_DISABLED) {
                pm.setComponentEnabledSetting(
                    component,
                    PackageManager.COMPONENT_ENABLED_STATE_DEFAULT,
                    PackageManager.DONT_KILL_APP,
                )
            }
        }
    }
}

class HarperSpellCheckerService : SpellCheckerService() {

    override fun createSession(): Session = WMSpellSession(applicationContext)

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) OpenSpellLanguages.releaseUnused()
    }

    override fun onDestroy() {
        OpenSpellLanguages.releaseUnused()
        super.onDestroy()
    }

    private class WMSpellSession(private val context: Context) : Session() {

        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

        /** The language Android opened this session in, by its id here. */
        private var langId = ""

        /**
         * The languages a word is checked in, [langId] first. One of them alone
         * by default: the session's language can be a different one from the
         * text, and a word in an alphabet none of them is written in is left
         * alone rather than marked ([Speller.Verdict.NO_OPINION]).
         */
        @Volatile
        private var languageIds: List<String> = emptyList()

        @Volatile
        private var options = SpellCheckerSettings()

        /** Use the Android dictionary, the same setting the keyboard goes by. */
        @Volatile
        private var systemWords = true

        /**
         * Down until the stored settings have been read once. The host keeps
         * the first answers it gets, so a check that came earlier waits a
         * moment for them rather than mark words the settings allow.
         */
        private val settingsRead = CountDownLatch(1)

        /** Whether Harper's grammar half answers for this session at all. */
        private var grammar = false

        /**
         * Mirrors the user's grammar dialect. Read through a collected flow
         * rather than per request: the framework calls in on a binder thread
         * and expects a prompt answer.
         */
        @Volatile
        private var dialectOrdinal: Int = GrammarDialect.AMERICAN.ordinal

        /**
         * Still flag problems (the underline stays) but hand the framework no
         * replacements and the "mark but don't show suggestions UI" flag.
         * Only honoured on Android 12+ (API 31), where
         * [SuggestionsInfo.RESULT_ATTR_DONT_SHOW_UI_FOR_SUGGESTIONS] exists.
         */
        @Volatile
        private var noSuggestionsUi = false

        /** Whether Harper has been warmed at least once this session. */
        @Volatile
        private var warmed = false

        /**
         * Contact indices, loaded in this process so names count as spelled
         * right even when the keyboard is not running. Empty until the setting
         * is on and the Contacts permission granted; memory only.
         */
        @Volatile
        private var contactNames: ContactNames = ContactNames.EMPTY

        @Volatile
        private var contactEmails: ContactEmails = ContactEmails.EMPTY

        /** Latches the setting so contacts load once, not per settings change. */
        @Volatile
        private var contactsEnabled = false

        override fun onCreate() {
            langId = languageOf(locale)
            languageIds = listOf(langId)
            grammar = langId == "en"
            val repository = SettingsRepository(context)
            scope.launch {
                repository.settings.collect { settings ->
                    val ordinal = settings.grammarDialect.ordinal
                    val dialectChanged = ordinal != dialectOrdinal
                    dialectOrdinal = ordinal
                    noSuggestionsUi = settings.spellCheckerNoSuggestions
                    options = settings.spellChecker
                    systemWords = settings.suggestionStrip.useSystemDictionary
                    languageIds = if (settings.spellChecker.allLanguages) {
                        (listOf(langId) + settings.enabledLanguages.map { it.id }).distinct()
                    } else {
                        listOf(langId)
                    }
                    settingsRead.countDown()
                    // Warm on the first value too: building Harper's rule set
                    // takes ~100 ms, which would otherwise land on the first check.
                    if (grammar && (dialectChanged || !warmed) && GrammarChecker.available) {
                        warmed = true
                        GrammarChecker.warmUp(ordinal)
                    }
                    if (settings.suggestionSources.contacts) {
                        if (!contactsEnabled) {
                            contactsEnabled = true
                            loadContacts()
                        }
                    } else {
                        contactsEnabled = false
                        contactNames = ContactNames.EMPTY
                        contactEmails = ContactEmails.EMPTY
                    }
                }
            }
        }

        override fun onClose() {
            scope.cancel()
        }

        /**
         * Per-word checking: the framework hands over one word with no
         * sentence around it, so only spelling has anything to say.
         */
        override fun onGetSuggestions(textInfo: TextInfo, suggestionsLimit: Int): SuggestionsInfo =
            withLanguages { checkWord(textInfo.text.orEmpty(), it, suggestionsLimit) }.withIds(textInfo)

        private fun <T> withLanguages(block: (List<SpellLanguage>) -> T): T {
            settingsRead.await(SETTINGS_WAIT_MS, TimeUnit.MILLISECONDS)
            return OpenSpellLanguages.use(context, languageIds, systemWords, block)
        }

        /**
         * Sentence-level checking: every word through the spellers, then
         * Harper's grammar lints for English on top. A lint that overlaps a
         * misspelt word is dropped, so one span never carries two menus.
         *
         * Every word is answered for, the right ones too, as Android's own
         * checker does: a text field takes an old mark off only where the
         * answer says the word is fine, and lets go of the check itself only
         * when it had an answer. With the wrong ones alone, a word added to
         * the dictionary stayed red until it was typed again.
         */
        override fun onGetSentenceSuggestionsMultiple(
            textInfos: Array<out TextInfo>,
            suggestionsLimit: Int,
        ): Array<SentenceSuggestionsInfo> = withLanguages { languages ->
            Array(textInfos.size) { i -> checkSentence(textInfos[i], languages, suggestionsLimit) }
        }

        private fun checkSentence(
            info: TextInfo,
            languages: List<SpellLanguage>,
            suggestionsLimit: Int,
        ): SentenceSuggestionsInfo {
            val text = info.text.orEmpty()
            val answers = ArrayList<Answer>()
            val words = BreakIterator.getWordInstance(Locale.ROOT).apply { setText(text) }
            var start = words.first()
            var end = words.next()
            while (end != BreakIterator.DONE) {
                val word = text.substring(start, end)
                if (word.any(Char::isLetter)) {
                    answers += Answer(start, end, checkWord(word, languages, suggestionsLimit))
                }
                start = end
                end = words.next()
            }
            if (grammar && text.isNotBlank() && GrammarChecker.available) {
                for (lint in lint(text)) {
                    if (lint.end <= lint.start || lint.isSpelling()) continue
                    if (answers.any { it.isMark && it.start < lint.end && lint.start < it.end }) continue
                    val span = text.substring(lint.start, lint.end)
                    if (isKnownContact(span)) continue
                    answers += Answer(lint.start, lint.end, grammarInfo(span, lint, suggestionsLimit))
                }
            }
            // The words' own answers first where two start together: a word that
            // is fine clears the marks on it, a grammar mark among them.
            answers.sortWith(compareBy({ it.start }, { it.isMark }))
            return SentenceSuggestionsInfo(
                answers.map { it.info.withIds(info) }.toTypedArray(),
                answers.map { it.start }.toIntArray(),
                answers.map { it.end - it.start }.toIntArray(),
            )
        }

        private class Answer(val start: Int, val end: Int, val info: SuggestionsInfo) {
            val isMark: Boolean
                get() = info.suggestionsAttributes and MARKS != 0
        }

        private fun checkWord(raw: String, languages: List<SpellLanguage>, limit: Int): SuggestionsInfo {
            val word = raw.trim().trim('\'', '’')
            if (!word.any(Char::isLetter) || word.any(Char::isDigit)) return SuggestionsInfo(0, EMPTY)
            if (!isLongEnough(word, options.minWordLength) || isDottedLetters(word)) return SuggestionsInfo(0, EMPTY)
            if (languages.isEmpty()) return SuggestionsInfo(0, EMPTY)
            // A word that is one of the user's contacts is spelled right by
            // definition: never flag a name the phone knows.
            if (isKnownContact(word)) return SuggestionsInfo(SuggestionsInfo.RESULT_ATTR_IN_THE_DICTIONARY, EMPTY)
            return when (val answer = spell(word, languages, limit + 2, options.enginesFirst)) {
                SpellAnswer.NoOpinion -> SuggestionsInfo(0, EMPTY)
                SpellAnswer.Right -> SuggestionsInfo(SuggestionsInfo.RESULT_ATTR_IN_THE_DICTIONARY, EMPTY)
                is SpellAnswer.Wrong -> {
                    // A contact whose name the typo is close to leads the menu:
                    // fixing a mistyped name to the right contact is the common case.
                    val ranked = (contactCorrections(word, limit) + answer.spellings)
                        .distinct()
                        .take(limit.coerceAtLeast(1))
                    problemInfo(SuggestionsInfo.RESULT_ATTR_LOOKS_LIKE_TYPO, ranked)
                }
            }
        }

        private fun lint(text: String): List<GrammarLint> =
            // The framework's call is synchronous and already off the main
            // thread; GrammarChecker hops to its own single native thread.
            runBlocking { GrammarChecker.check(text, dialectOrdinal) }

        private fun grammarInfo(span: String, lint: GrammarLint, limit: Int): SuggestionsInfo {
            val replacements = lint.suggestions.mapNotNull { spellReplacementFor(span, it) }
                .filter { it.isNotBlank() && it != span }
                .distinct()
                .take(limit.coerceAtLeast(1))
            // The grammar mark exists from Android 12; below it the only mark
            // there is a typo's.
            val kind = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                SuggestionsInfo.RESULT_ATTR_LOOKS_LIKE_GRAMMAR_ERROR
            } else {
                SuggestionsInfo.RESULT_ATTR_LOOKS_LIKE_TYPO
            }
            return problemInfo(kind, replacements)
        }

        /**
         * A flagged span's answer, in "underline only" mode stripped of its
         * replacements and carrying the flag that asks the host to skip the
         * correction popup.
         */
        private fun problemInfo(kind: Int, replacements: List<String>): SuggestionsInfo {
            if (noSuggestionsUi && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                return SuggestionsInfo(kind or SuggestionsInfo.RESULT_ATTR_DONT_SHOW_UI_FOR_SUGGESTIONS, EMPTY)
            }
            var attrs = kind
            if (replacements.isNotEmpty()) attrs = attrs or SuggestionsInfo.RESULT_ATTR_HAS_RECOMMENDED_SUGGESTIONS
            return SuggestionsInfo(attrs, replacements.toTypedArray())
        }

        /**
         * Reads contact names and email addresses into the in-memory indices.
         * No-op without the permission: the settings app requests it, and the
         * flow reloads once the setting is turned on after a grant.
         */
        private fun loadContacts() {
            if (context.checkSelfPermission(Manifest.permission.READ_CONTACTS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                return
            }
            scope.launch {
                val loaded = withContext(Dispatchers.IO) {
                    runCatching {
                        val names = ArrayList<String>()
                        context.contentResolver.query(
                            ContactsContract.Contacts.CONTENT_URI,
                            arrayOf(ContactsContract.Contacts.DISPLAY_NAME_PRIMARY),
                            null, null, null,
                        )?.use { cursor ->
                            val column = cursor.getColumnIndexOrThrow(
                                ContactsContract.Contacts.DISPLAY_NAME_PRIMARY
                            )
                            while (cursor.moveToNext()) {
                                cursor.getString(column)?.let { names.add(it) }
                            }
                        }
                        val emails = ArrayList<String>()
                        context.contentResolver.query(
                            ContactsContract.CommonDataKinds.Email.CONTENT_URI,
                            arrayOf(ContactsContract.CommonDataKinds.Email.ADDRESS),
                            null, null, null,
                        )?.use { cursor ->
                            val column = cursor.getColumnIndexOrThrow(
                                ContactsContract.CommonDataKinds.Email.ADDRESS
                            )
                            while (cursor.moveToNext()) {
                                cursor.getString(column)?.let { emails.add(it) }
                            }
                        }
                        ContactNames.fromNames(names) to ContactEmails.fromAddresses(emails)
                    }.getOrNull()
                }
                if (loaded != null) {
                    contactNames = loaded.first
                    contactEmails = loaded.second
                }
            }
        }

        /** True when [span] is a contact name word or a known contact address. */
        private fun isKnownContact(span: String): Boolean {
            val s = span.trim().lowercase()
            if (s.isEmpty()) return false
            return if ('@' in s) contactEmails.contains(s) else contactNames.contains(s)
        }

        /**
         * Contact names close to [span] (a prefix of one, or a single typo
         * away), kept in their source capitalization for the correction menu.
         */
        private fun contactCorrections(span: String, limit: Int): List<String> {
            if (contactNames.isEmpty || limit <= 0) return emptyList()
            val s = span.lowercase()
            if (s.length < 2) return emptyList()
            val out = LinkedHashSet<String>()
            for (suggestion in contactNames.complete(s, limit)) {
                if (!suggestion.word.equals(span, ignoreCase = true)) out.add(suggestion.word)
            }
            if (out.size < limit) {
                for (variant in editsOne(s)) {
                    val display = contactNames.displayOf(variant) ?: continue
                    if (!display.equals(span, ignoreCase = true)) out.add(display)
                    if (out.size >= limit) break
                }
            }
            return out.take(limit).toList()
        }

        private fun SuggestionsInfo.withIds(info: TextInfo): SuggestionsInfo =
            apply { setCookieAndSequence(info.cookie, info.sequence) }
    }

    private companion object {
        val EMPTY = emptyArray<String>()

        /** Either mark. The grammar one is a plain constant, there to compare with on any version. */
        @android.annotation.SuppressLint("InlinedApi")
        const val MARKS = SuggestionsInfo.RESULT_ATTR_LOOKS_LIKE_TYPO or
            SuggestionsInfo.RESULT_ATTR_LOOKS_LIKE_GRAMMAR_ERROR

        const val ALPHABET = "abcdefghijklmnopqrstuvwxyz"

        /** The longest a check waits for the stored settings before it goes by the defaults. */
        const val SETTINGS_WAIT_MS = 500L

        /** Harper's own spelling lints, which the word lists answer instead. */
        fun GrammarLint.isSpelling(): Boolean =
            kind.equals("Spelling", ignoreCase = true) || kind.equals("Typo", ignoreCase = true)

        /**
         * The language id a session's [locale] stands for: the whole tag where
         * a language goes by it ("khk-Cyrl"), else its language alone.
         */
        fun languageOf(locale: String?): String {
            val tag = locale.orEmpty().replace('_', '-')
            if ('-' in tag && LanguageRegistry.byId(tag).id == tag) return tag
            return tag.substringBefore('-').lowercase().ifEmpty { Locale.getDefault().language }
        }

        /** Every string one edit (Norvig) from [word]; deletions first. */
        fun editsOne(word: String): Sequence<String> = sequence {
            for (i in word.indices) {
                yield(word.substring(0, i) + word.substring(i + 1))
            }
            for (i in 0 until word.length - 1) {
                yield(word.substring(0, i) + word[i + 1] + word[i] + word.substring(i + 2))
            }
            for (i in word.indices) {
                for (c in ALPHABET) yield(word.substring(0, i) + c + word.substring(i + 1))
            }
            for (i in 0..word.length) {
                for (c in ALPHABET) yield(word.substring(0, i) + c + word.substring(i))
            }
        }
    }
}
