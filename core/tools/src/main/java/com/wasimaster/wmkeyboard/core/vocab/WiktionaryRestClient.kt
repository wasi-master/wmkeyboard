package com.wasimaster.wmkeyboard.core.vocab

import com.wasimaster.wmkeyboard.core.endpoints.ServiceEndpoint
import com.wasimaster.wmkeyboard.core.endpoints.ServiceEndpoints
import com.wasimaster.wmkeyboard.core.netlog.NetLog
import com.wasimaster.wmkeyboard.core.netlog.NetSource
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

/**
 * Wiktionary's own definition endpoint, the last fallback when neither
 * kaikki nor the free dictionary API answered. It gives definitions and
 * examples by part of speech and nothing else, as HTML snippets that are
 * stripped to text here.
 */
object WiktionaryRestClient : VocabAutofill.Source {

    private const val USER_AGENT = "WMKeyboard vocabulary (+https://github.com/wasi-master/WMKeyboard)"
    private const val MAX_SENSES_PER_POS = 3
    private val json = Json { ignoreUnknownKeys = true }

    fun url(word: String): String =
        ServiceEndpoints.base(ServiceEndpoint.WIKTIONARY) + "/api/rest_v1/page/definition/" +
            URLEncoder.encode(word.trim(), "UTF-8").replace("+", "%20") + "?redirect=true"

    override fun lookup(lemma: String, translationCodes: List<String>): VocabWord? =
        lookup(lemma, NetSource.VOCABULARY)

    /** [lookup], logged under [netSource]: the Dictionary tool asks the same endpoint. */
    fun lookup(lemma: String, netSource: NetSource): VocabWord? =
        fetch(lemma, netSource)?.let { parse(it, lemma) }

    /**
     * [lemma] as an English word and as a word of each of [languages] (#1949),
     * English first, then in [languages]' order. The page holds every
     * language's entries, defined in English, so this is still one request; a
     * second only for a spelling Wiktionary has under the other case, `haus`
     * for `Haus` or `Schnell` for `schnell`. A language is a code of
     * [VocabLanguages].
     */
    fun lookupLanguages(
        lemma: String,
        netSource: NetSource,
        languages: List<String>,
        quick: Boolean = false,
    ): List<Pair<String, VocabWord>> {
        val wanted = listOf("en") + languages
        val found = fetch(lemma, netSource, quick)?.let { parseLanguages(it, lemma, wanted) }.orEmpty()
        val first = lemma.firstOrNull()
        if (found.isNotEmpty() || languages.isEmpty() || first == null) return found
        val other = (if (first.isUpperCase()) first.lowercaseChar() else first.uppercaseChar()) + lemma.drop(1)
        if (other == lemma) return found
        return fetch(other, netSource, quick)?.let { parseLanguages(it, other, wanted) }.orEmpty()
    }

    /** The endpoint's answer for [lemma], or null when it has no page. [quick] gives up soon: an entry in hand waits on it. */
    private fun fetch(lemma: String, netSource: NetSource, quick: Boolean = false): String? {
        val connection = URL(url(lemma)).openConnection() as HttpURLConnection
        val netCall = NetLog.call(netSource, "GET", url(lemma), route = "/api/rest_v1/page/definition")
        try {
            connection.connectTimeout = if (quick) 1_500 else 8_000
            connection.readTimeout = if (quick) 2_000 else 12_000
            connection.instanceFollowRedirects = true
            connection.setRequestProperty("User-Agent", USER_AGENT)
            connection.setRequestProperty("Accept", "application/json")
            netCall.status = connection.responseCode
            val status = connection.responseCode
            if (status == HttpURLConnection.HTTP_NOT_FOUND) return null
            if (status != HttpURLConnection.HTTP_OK) throw IOException("wiktionary HTTP $status")
            return netCall.countIn(connection.inputStream).bufferedReader().use { it.readText() }
        } catch (t: Throwable) {
            netCall.fail(t)
            throw t
        } finally {
            connection.disconnect()
            netCall.end()
        }
    }

    fun parse(body: String, lemma: String): VocabWord? {
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return null
        return wordOf(blocksOf(root, "en"), lemma)
    }

    /** [parse] for each of [languages] the page has the word in, in their order. */
    fun parseLanguages(body: String, lemma: String, languages: List<String>): List<Pair<String, VocabWord>> {
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return emptyList()
        return languages.distinct().mapNotNull { code -> wordOf(blocksOf(root, code), lemma)?.let { code to it } }
    }

    /**
     * The page's blocks for one language. Most languages have a list under
     * their code; Chinese is under `zh` whichever Chinese is asked for, and
     * the ones the endpoint has no code for are together under `other`, told
     * apart by name.
     */
    private fun blocksOf(root: JsonObject, code: String): List<JsonObject> {
        val key = if (code == "cmn" || code == "yue") "zh" else code
        (root[key] as? JsonArray)?.let { list -> return list.mapNotNull { it as? JsonObject } }
        val name = VocabLanguages.englishName(code)
        return (root["other"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }.filter { it.str("language") == name }
    }

    private fun wordOf(blocks: List<JsonObject>, lemma: String): VocabWord? {
        val pos = ArrayList<String>()
        val senses = ArrayList<VocabSense>()
        for (block in blocks) {
            val partOfSpeech = block.str("partOfSpeech")?.lowercase(Locale.ROOT).orEmpty()
            if (partOfSpeech.isNotEmpty() && partOfSpeech !in pos) pos += partOfSpeech
            var kept = 0
            for (definitionElement in block["definitions"] as? JsonArray ?: JsonArray(emptyList())) {
                if (kept >= MAX_SENSES_PER_POS) break
                val definition = definitionElement as? JsonObject ?: continue
                val text = definition.str("definition")?.let(::stripHtml)?.takeIf { it.isNotEmpty() } ?: continue
                val example = (definition["examples"] as? JsonArray)
                    ?.firstNotNullOfOrNull { (it as? JsonPrimitive)?.content?.let(::stripHtml)?.takeIf { s -> s.isNotEmpty() } }
                senses += VocabSense(pos = partOfSpeech, definition = text, example = example)
                kept++
            }
        }
        if (senses.isEmpty()) return null
        return VocabWord(word = lemma, pos = pos, senses = senses)
    }

    private val TAGS = Regex("<[^>]+>")
    private val SPACES = Regex("\\s+")

    internal fun stripHtml(html: String): String =
        html.replace(TAGS, "")
            .replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
            .replace("&quot;", "\"").replace("&#39;", "'").replace("&nbsp;", " ")
            .replace(SPACES, " ")
            .trim()

    private fun JsonObject.str(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.isNotBlank() }
}
