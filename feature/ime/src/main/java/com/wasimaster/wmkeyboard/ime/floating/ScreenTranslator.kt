package com.wasimaster.wmkeyboard.ime.floating

import android.content.Context
import com.wasimaster.wmkeyboard.core.providers.ChainMode
import com.wasimaster.wmkeyboard.core.providers.ProviderTool
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.core.settings.ResolvedProvider
import com.wasimaster.wmkeyboard.core.settings.TranslateEngine
import com.wasimaster.wmkeyboard.core.settings.providerMode
import com.wasimaster.wmkeyboard.core.tools.HttpStop
import com.wasimaster.wmkeyboard.core.tools.OnlineTranslate
import com.wasimaster.wmkeyboard.core.tools.ToolHttp
import com.wasimaster.wmkeyboard.core.tools.TranslateBatches
import com.wasimaster.wmkeyboard.core.tools.TranslateClient
import com.wasimaster.wmkeyboard.core.tools.TranslateProviders
import com.wasimaster.wmkeyboard.core.translate.OfflineTranslateResult
import com.wasimaster.wmkeyboard.core.translate.OfflineTranslation
import com.wasimaster.wmkeyboard.core.util.runCancellable
import com.wasimaster.wmkeyboard.ime.ProviderPicks
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Translates a screen's texts (#1592) the way the Translate tool translates
 * one: the same list in the same order, the same engine switch, the same
 * pick, and the same on-device stand-in while there is no connection. What
 * differs is that there are many of them, so they go in as few requests as
 * the providers allow ([TranslateBatches]), and a text a provider could not
 * do goes to the next.
 *
 * A text already in the target language is left out, as far as the phone can
 * tell by itself. Nothing is kept: the texts live as long as the overlay.
 */
internal class ScreenTranslator(
    private val context: Context,
    private val settings: KeyboardSettings,
    /** The engine in force, as the panel reads it. */
    private val engine: TranslateEngine,
    /** The languages the user types in, the one in use first: what an on-device engine guesses from. */
    private val hints: List<String>,
    /** Whether the phone has a connection now. */
    private val connected: () -> Boolean,
) {

    /** What [translate] came to. */
    class Outcome(
        /** Each text's translation in its place; null for one left as it is. */
        val translations: List<String?>,
        /** How many texts were to be translated and were not. */
        val missed: Int,
        /** The first on-device failure worth showing, as the panel picks it. */
        val offline: OfflineTranslateResult?,
        /** The last online failure. */
        val online: Throwable?,
        /** Whether the on-device stand-in did it, or the online list did with the stand-in allowed; null for neither. */
        val stoodIn: Boolean?,
    )

    private val target = settings.translateTargetLang
    private val spare = TranslateBatches.Spare()
    private var offline: OfflineTranslateResult? = null
    private var online: Throwable? = null

    /** [onProgress] is given the translations so far, after each request. On the caller's thread. */
    suspend fun translate(texts: List<String>, onProgress: (List<String?>) -> Unit): Outcome {
        val languages = languagesOf(texts)
        val work = Work(texts, languages, onProgress)
        val open = work.open.toList()
        if (open.isEmpty()) return work.outcome(null)
        // What a text too short to tell is taken to be in, for the engines on the phone.
        val page = languagesOf(listOf(open.joinToString("\n") { texts[it] }.take(TranslateClient.MAX_CHARS))).first()
        if (settings.providerMode(ProviderTool.TRANSLATE) == ChainMode.PICK) {
            walk(work, TranslateProviders.rows(settings, engine, pick = ProviderPicks.of(ProviderTool.TRANSLATE)), page)
            return work.outcome(null)
        }
        if (engine != TranslateEngine.ONLINE) {
            walk(work, TranslateProviders.rows(settings, engine), page)
            return work.outcome(null)
        }
        // Online only, with the phone standing in where the user allowed it (#452).
        val standIn = settings.dataSaver.offlineFallback && OfflineTranslation.available
        if (!standIn || connected()) {
            walk(work, TranslateProviders.rows(settings, TranslateEngine.ONLINE), page)
            val failure = online
            if (!standIn || failure == null || !ToolHttp.isUnreachable(failure)) {
                return work.outcome(if (standIn && failure == null) false else null)
            }
        }
        val before = work.open.size
        standInEngines().forEach { onDevice(work, it, page) }
        return work.outcome(if (work.open.size < before) true else null)
    }

    /** The on-device engines in the list's order, as the panel's own stand-in takes them. */
    private fun standInEngines(): List<OfflineTranslation.Engine> =
        TranslateProviders.rows(settings, TranslateEngine.ON_DEVICE)
            .mapNotNull { OfflineTranslation.engineOf(it.typeId) }
            .distinct()
            .ifEmpty { OfflineTranslation.engines }

    /** The list in order: each on-device row on its own, each run of online rows as one fallback walk. */
    private suspend fun walk(work: Work, rows: List<ResolvedProvider>, page: String) {
        if (rows.isEmpty()) online = OnlineTranslate.NoProviderException()
        var index = 0
        while (index < rows.size && work.open.isNotEmpty()) {
            if (rows[index].type?.onDevice == true) {
                OfflineTranslation.engineOf(rows[index].typeId)?.let { onDevice(work, it, page) }
                index++
                continue
            }
            val run = rows.drop(index).takeWhile { it.type?.onDevice != true }
            askOnline(work, run)
            index += run.size
        }
    }

    private suspend fun askOnline(work: Work, rows: List<ResolvedProvider>) {
        val open = work.open.toList()
        for (batch in TranslateBatches.batches(open.map { work.texts[it] })) {
            val places = batch.map { open[it] }
            val answer = runCancellable {
                stoppable { isActive ->
                    OnlineTranslate.translateAll(
                        rows = rows,
                        texts = places.map { work.texts[it] },
                        target = target,
                        spare = spare,
                        isActive = isActive,
                    )
                }
            }
            currentCoroutineContext().ensureActive()
            answer.onFailure { online = it }
            // Every provider failed on this one: the rest would only fail one by one.
            work.take(places, answer.getOrNull() ?: return)
            online = null
        }
    }

    /**
     * What is still open through one on-device engine. These read a whole
     * request as one language, so the texts go to it a language at a time.
     */
    private suspend fun onDevice(work: Work, engine: OfflineTranslation.Engine, page: String) {
        val groups = work.open.toList().groupBy { work.languages[it].ifEmpty { page } }
        for ((source, group) in groups) {
            for (batch in TranslateBatches.batches(group.map { work.texts[it] })) {
                currentCoroutineContext().ensureActive()
                val places = batch.map { group[it] }
                val joined = TranslateBatches.join(places.map { work.texts[it] })
                val result = OfflineTranslation.translate(engine, context.applicationContext, joined.text, target, source, hints)
                if (result !is OfflineTranslateResult.Success) {
                    note(result)
                    break
                }
                TranslateBatches.split(joined, result.text)?.let { work.take(places, it) }
            }
        }
    }

    /** Keeps the first failure, unless a later one only needs its models, which the user can fix. */
    private fun note(result: OfflineTranslateResult) {
        val kept = offline
        if (kept == null || (kept !is OfflineTranslateResult.NeedsModels && result is OfflineTranslateResult.NeedsModels)) {
            offline = result
        }
    }

    /** Each text's language, or "" for the ones not reached in [IDENTIFY_MS]: this is a saving, not a step to wait for. */
    private suspend fun languagesOf(texts: List<String>): List<String> {
        val out = Array(texts.size) { "" }
        withTimeoutOrNull(IDENTIFY_MS) {
            withContext(Dispatchers.Default) {
                texts.forEachIndexed { index, text -> out[index] = languageOf(text) }
            }
        }
        return out.toList()
    }

    /** The language [text] is clearly in, or "" where it is too short or too unsure to say. */
    private suspend fun languageOf(text: String): String {
        if (!ScreenLanguages.enoughToTell(text)) return ""
        val best = OfflineTranslation.identify(context.applicationContext, text).maxByOrNull { it.confidence }
        return best?.tag?.takeIf { best.confidence >= ScreenLanguages.SURE && it != ScreenLanguages.UNKNOWN }.orEmpty()
    }

    /**
     * Runs blocking requests that are cut off when this coroutine is
     * cancelled, rather than left to finish for an overlay that has closed.
     */
    private suspend fun <T> stoppable(block: (isActive: () -> Boolean) -> T): T = coroutineScope {
        val stop = HttpStop()
        val cutter = launch(Dispatchers.IO, CoroutineStart.UNDISPATCHED) {
            try {
                awaitCancellation()
            } finally {
                stop.stop()
            }
        }
        try {
            withContext(Dispatchers.IO) { stop.during { block { isActive } } }
        } finally {
            cutter.cancel()
        }
    }

    /** One screen's texts, what has been translated and what is still [open]. */
    private inner class Work(
        val texts: List<String>,
        val languages: List<String>,
        private val onProgress: (List<String?>) -> Unit,
    ) {
        private val done = arrayOfNulls<String>(texts.size)

        /** The texts nothing has translated yet, in order. */
        val open = texts.indices.filterNotTo(LinkedHashSet<Int>()) { ScreenLanguages.same(languages[it], target) }

        fun take(places: List<Int>, translations: List<String?>) {
            places.forEachIndexed { i, place ->
                val translated = translations.getOrNull(i)?.trim()?.takeIf { it.isNotEmpty() } ?: return@forEachIndexed
                open.remove(place)
                // Back as it went, a name or a word the two languages share: nothing to draw.
                if (!translated.equals(texts[place].trim(), ignoreCase = true)) done[place] = translated
            }
            onProgress(done.toList())
        }

        fun outcome(stoodIn: Boolean?) = Outcome(done.toList(), open.size, offline, online, stoodIn)
    }

    private companion object {
        /** How long telling the texts' languages may take before the rest are sent untold. */
        const val IDENTIFY_MS = 3_000L
    }
}

/** Telling, without asking anybody, whether a text is already in the language it would be translated into. */
internal object ScreenLanguages {

    /** How sure an identifier has to be. */
    const val SURE = 0.8f

    /** The identifiers' code for "could not tell". */
    const val UNKNOWN = "und"

    /** A couple of words in an alphabet, or a few letters of a script that says more by itself. */
    private const val ENOUGH = 10
    private const val OTHER_SCRIPT_WEIGHT = 3
    private const val LAST_LATIN = 'ɏ'

    fun enoughToTell(text: String): Boolean {
        val latin = text.count { it.isLetter() && it <= LAST_LATIN }
        val other = text.count { it.isLetter() && it > LAST_LATIN }
        return latin + other * OTHER_SCRIPT_WEIGHT >= ENOUGH
    }

    /**
     * Whether text identified as [tag] is already in [target], a picker code.
     * Never for a language written in another script than its own
     * (`hi-Latn`), which is worth turning into its own, nor for Chinese,
     * whose two scripts the identifiers do not reliably tell apart.
     */
    fun same(tag: String, target: String): Boolean {
        if (tag.isBlank() || tag.contains("-latn", ignoreCase = true)) return false
        if (tag.startsWith("zh", ignoreCase = true)) return false
        val code = TranslateClient.pickerCode(tag) ?: return false
        return code.equals(TranslateClient.pickerCode(target) ?: target, ignoreCase = true)
    }
}
