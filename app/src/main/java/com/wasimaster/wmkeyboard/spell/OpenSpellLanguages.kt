package com.wasimaster.wmkeyboard.spell

import android.content.Context
import android.os.SystemClock
import android.os.UserManager
import com.wasimaster.wmkeyboard.core.dictionaries.DictionaryStore
import com.wasimaster.wmkeyboard.core.directboot.DirectBoot
import com.wasimaster.wmkeyboard.core.engine.NativeEngine
import com.wasimaster.wmkeyboard.core.grammar.GrammarChecker
import com.wasimaster.wmkeyboard.core.input.composer.HunspellRulesPack
import com.wasimaster.wmkeyboard.core.prediction.CompositeWordSource
import com.wasimaster.wmkeyboard.core.prediction.CustomDictionaries
import com.wasimaster.wmkeyboard.core.prediction.DivvunRuntime
import com.wasimaster.wmkeyboard.core.prediction.HunspellRuntime
import com.wasimaster.wmkeyboard.core.prediction.MappedTrie
import com.wasimaster.wmkeyboard.core.prediction.PackedTrie
import com.wasimaster.wmkeyboard.core.prediction.SuggestionEngine
import com.wasimaster.wmkeyboard.core.prediction.SystemUserDictionary
import com.wasimaster.wmkeyboard.core.prediction.UserLexicon
import com.wasimaster.wmkeyboard.core.prediction.VoikkoRuntime
import com.wasimaster.wmkeyboard.core.prediction.WordChecker
import com.wasimaster.wmkeyboard.core.prediction.WordSource
import com.wasimaster.wmkeyboard.core.prediction.topWords
import com.wasimaster.wmkeyboard.core.script.LanguageRegistry
import com.wasimaster.wmkeyboard.core.transliteration.BengaliPhoneticIndex
import com.wasimaster.wmkeyboard.ime.KeyboardAutomation
import java.io.File
import java.lang.Character.UnicodeScript
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The languages the system spell checker has open, shared by all its sessions:
 * every app with a text field on screen holds a session of its own, and one
 * Hungarian dictionary per app would be tens of megabytes each.
 *
 * A language is opened the first time a word is checked in it, and all of them
 * are let go [IDLE_MS] after the last word, or at once when the phone runs low
 * on memory ([releaseUnused]), and Harper's grammar rules with them. The next
 * word opens them again.
 */
internal object OpenSpellLanguages {

    /** [language] is null for one with nothing to check with, so that is not looked up per word. */
    private class Opened(
        val signature: String,
        val language: SpellLanguage?,
        val close: () -> Unit,
        var checkedAt: Long,
    )

    private val lock = Any()
    private val open = LinkedHashMap<String, Opened>()

    /** Replaced while somebody was still asking them; closed when nobody is. */
    private val retired = ArrayList<Opened>()
    private var users = 0
    private var lastUsed = 0L
    private var releaseJob: Job? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /**
     * Runs [block] with the languages [ids] that can be checked, in order.
     * With [systemWords], the words in Android's own dictionary are right in
     * all of them. None of them is closed before it returns. Opens files:
     * never on the main thread.
     */
    fun <T> use(
        context: Context,
        ids: List<String>,
        systemWords: Boolean,
        block: (List<SpellLanguage>) -> T,
    ): T {
        val languages = synchronized(lock) {
            users++
            ids.mapNotNull { id -> runCatching { opened(context, id, systemWords) }.getOrNull() }
        }
        try {
            return block(languages)
        } finally {
            synchronized(lock) {
                users--
                lastUsed = SystemClock.elapsedRealtime()
                if (users == 0) closeRetired()
                scheduleRelease()
            }
        }
    }

    /** Closes everything not being asked right now. */
    fun releaseUnused() {
        synchronized(lock) { if (users == 0) closeAll() }
    }

    private fun opened(context: Context, langId: String, systemWords: Boolean): SpellLanguage? {
        val now = SystemClock.elapsedRealtime()
        val held = open[langId]
        if (held != null && now - held.checkedAt < RECHECK_MS) return held.language
        val signature = signatureOf(context, langId, systemWords)
        if (held != null && held.signature == signature) {
            held.checkedAt = now
            return held.language
        }
        if (held != null) retired += held
        val (language, close) = openLanguage(context, langId, systemWords)
        open[langId] = Opened(signature, language, close, now)
        return language
    }

    private fun scheduleRelease() {
        if (releaseJob != null) return
        releaseJob = scope.launch {
            while (true) {
                delay(IDLE_MS)
                val closed = synchronized(lock) {
                    (users == 0 && SystemClock.elapsedRealtime() - lastUsed >= IDLE_MS).also { idle ->
                        if (idle) {
                            closeAll()
                            releaseJob = null
                        }
                    }
                }
                if (!closed) continue
                delay(PURGE_SETTLE_MS)
                // A running keyboard's idle release does this itself, and it is
                // not for while somebody types. Asked after the wait, in which
                // the keyboard may have opened.
                if (KeyboardAutomation.host == null) NativeEngine.purgeFreed()
                return@launch
            }
        }
    }

    private fun closeAll() {
        retired += open.values
        open.clear()
        closeRetired()
        // The rule sets the English sessions built, about 9 MB; the next check
        // builds them again. Does nothing with none built.
        GrammarChecker.release()
    }

    private fun closeRetired() {
        for (language in retired) language.close()
        retired.clear()
    }

    /**
     * Everything a language is opened from, so a list or a speller added,
     * replaced, switched off or deleted is noticed. So are the words in
     * Android's dictionary: "Add to dictionary" in the menu of a marked word
     * puts the word there, and the mark has to go. Learned words are not in
     * it: they change with every sentence, and are read again when the
     * language is next opened.
     */
    private fun signatureOf(context: Context, langId: String, systemWords: Boolean): String {
        if (!isUnlocked(context)) return LOCKED
        val filesDir = context.filesDir
        val lists = CustomDictionaries.lists(filesDir, langId) + DictionaryStore.downloadedFile(filesDir, langId)
        return listOf(
            lists.joinToString("\n") { "${it.path}:${it.length()}:${it.lastModified()}" },
            // The library may arrive after the dictionary it reads.
            HunspellRuntime.moduleReady.toString(),
            HunspellRuntime.signatureOf(hunspellFiles(filesDir, langId)),
            DivvunRuntime.signatureOf(filesDir, langId),
            VoikkoRuntime.signatureOf(filesDir, langId),
            if (systemWords) SystemUserDictionary.spellings(context).joinToString("\n") else "",
        ).joinToString("\n\n")
    }

    /** [langId] with what it was opened from to give back, or null when there is nothing to check it with. */
    private fun openLanguage(
        context: Context,
        langId: String,
        systemWords: Boolean,
    ): Pair<SpellLanguage?, () -> Unit> {
        val unlocked = isUnlocked(context)
        val own = ownWordList(context, langId, unlocked)
        val imported = if (unlocked) CustomDictionaries.trie(context.filesDir, langId) else PackedTrie.EMPTY
        val (checker, close) = if (unlocked) openChecker(context, langId) else WordChecker.NONE to {}
        // A handful of words of the user's own is something to accept, not
        // something to mark every other word by.
        if (own == null && checker === WordChecker.NONE && imported.wordCount < MIN_IMPORTED_WORDS) {
            return null to {}
        }
        val lexicon = UserLexicon(if (unlocked) File(context.filesDir, "learning/user_lexicon.json") else null)
        val engine = if (langId == "en") {
            SuggestionEngine(own ?: PackedTrie.EMPTY, BengaliPhoneticIndex(emptyList()), lexicon).apply {
                customDictionary = imported
            }
        } else {
            SuggestionEngine(PackedTrie.EMPTY, BengaliPhoneticIndex(emptyList()), lexicon).apply {
                englishSources = false
                customDictionary = CompositeWordSource.ofLanguage(own, imported)
            }
        }
        engine.primaryLanguageId = langId
        if (systemWords && unlocked) engine.systemDictionary = SystemUserDictionary.words(context).source
        val sample = (own ?: imported).topWords(SCRIPT_SAMPLE_WORDS)
        val scripts = scriptsOf(sample).ifEmpty { registeredScripts(langId) }
        return SpellLanguage(engine, lexicon, checker, scripts) to close
    }

    private fun ownWordList(context: Context, langId: String, unlocked: Boolean): WordSource? {
        if (unlocked) MappedTrie.open(DictionaryStore.downloadedFile(context.filesDir, langId))?.let { return it }
        if (langId != "en") return null
        return DictionaryStore.ensureBundled(DirectBoot.deviceContext(context), langId)?.let { MappedTrie.open(it) }
    }

    /**
     * The spellers installed for [langId], the ones the keyboard would ask:
     * Voikko for Finnish, else Hunspell over the imported dictionaries, and
     * the GiellaLT speller beside either.
     */
    private fun openChecker(context: Context, langId: String): Pair<WordChecker, () -> Unit> {
        val filesDir = context.filesDir
        val voikko = VoikkoRuntime.open(filesDir, langId)
        val hunspell = if (voikko == null) HunspellRuntime.open(hunspellFiles(filesDir, langId)) else null
        val divvun = DivvunRuntime.open(filesDir, context.cacheDir, langId)
        val close = {
            voikko?.let(VoikkoRuntime::release)
            hunspell?.let(HunspellRuntime::release)
            divvun?.let(DivvunRuntime::release)
            Unit
        }
        return WordChecker.of(listOfNotNull(voikko, hunspell, divvun)) to close
    }

    private fun hunspellFiles(filesDir: File, langId: String): List<CustomDictionaries.HunspellFiles> {
        val rules = HunspellRulesPack.forLang(langId)?.files(filesDir)
        return CustomDictionaries.hunspellFiles(filesDir, langId) +
            listOfNotNull(rules?.let { (aff, dic) -> CustomDictionaries.HunspellFiles(aff, dic) })
    }

    /** The language's script by the registry, for one with a speller and no list to sample. */
    private fun registeredScripts(langId: String): Set<UnicodeScript> =
        setOfNotNull(runCatching { UnicodeScript.valueOf(LanguageRegistry.byId(langId).script.name) }.getOrNull())

    private fun isUnlocked(context: Context): Boolean =
        context.getSystemService(UserManager::class.java)?.isUserUnlocked != false

    /** How long after the last word the languages stay open. */
    private const val IDLE_MS = 60_000L

    /** How long what was closed, some of it on other threads, gets before its memory is handed back. */
    private const val PURGE_SETTLE_MS = 5_000L

    /** How often a language's files are looked at for a change while it is in use. */
    private const val RECHECK_MS = 5_000L

    /** The fewest words an imported list checks a language with when it is all there is. */
    private const val MIN_IMPORTED_WORDS = 20_000

    /** Enough of a list's commonest words to see every script it is written in. */
    private const val SCRIPT_SAMPLE_WORDS = 200

    private const val LOCKED = "locked"
}
