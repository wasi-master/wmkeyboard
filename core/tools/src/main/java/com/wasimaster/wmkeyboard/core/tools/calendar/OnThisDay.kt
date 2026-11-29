package com.wasimaster.wmkeyboard.core.tools.calendar

import com.wasimaster.wmkeyboard.config.BuildConfig
import com.wasimaster.wmkeyboard.core.endpoints.ServiceEndpoint
import com.wasimaster.wmkeyboard.core.endpoints.ServiceEndpoints
import com.wasimaster.wmkeyboard.core.netlog.NetSource
import com.wasimaster.wmkeyboard.core.tools.ToolHttp
import com.wasimaster.wmkeyboard.core.tools.ToolHttpException
import java.io.File
import java.util.Locale
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

/** A Wikipedia article an event of the past is about. */
@Serializable
data class OnThisDayArticle(val title: String, val url: String)

/** Something that happened on a day. [year] is negative before the year 1. */
@Serializable
data class OnThisDayEvent(val year: Int, val text: String, val articles: List<OnThisDayArticle> = emptyList())

/**
 * What one Wikipedia lists for one day of the year (#1589). [selected] says
 * which of its two lists this is, which decides the page the text is from.
 */
@Serializable
data class OnThisDay(
    val language: String,
    val month: Int,
    val day: Int,
    val selected: Boolean,
    val events: List<OnThisDayEvent>,
    val fetchedAt: Long,
) {
    /** The Wikipedia page the events' text is taken from, to credit its authors with. */
    val sourceUrl: String get() = OnThisDayPages.url(language, month, day, selected)
}

/**
 * Wikimedia's "On this day" feed (#1589): no key, and nothing sent but the
 * month, the day and the language, all in the address.
 *
 * The feed has two lists of events for a day. `selected` is the short one
 * each Wikipedia's editors put on their main page, about half the download,
 * and the one shown. Where a Wikipedia has none, `events` is read instead,
 * every event on the day's own article.
 */
object OnThisDayClient {

    /** The licence the text is under, per Wikimedia's terms of use. */
    const val LICENSE_URL = "https://creativecommons.org/licenses/by-sa/4.0/"

    /** What a language with no feed gets. */
    const val FALLBACK_LANGUAGE = "en"

    /** The Wikipedias the feed reads, out of its own source; any other answers 404. */
    val LANGUAGES: List<String> get() = OnThisDayPages.languages

    private val json = Json { ignoreUnknownKeys = true }

    /**
     * Wikimedia's policy asks for a client to name itself, with somewhere to
     * read about it, and not to pass for a browser as [ToolHttp.USER_AGENT]
     * does. Clients that do are also given a far higher limit. It names the
     * app and its site, and nothing about the phone or the user.
     */
    private val HEADERS = mapOf(
        "User-Agent" to "WMKeyboard/${BuildConfig.VERSION_NAME} (https://wmkeyboard.pages.dev)",
    )

    private const val RETRY_AFTER = "Retry-After"
    private const val MIN_WAIT_MS = 5_000L
    private const val MAX_WAIT_MS = 60 * 60_000L

    /** An unsupported Wikipedia, or a list it does not have. */
    private const val NOT_FOUND = 404

    /** The server was asked too often, or is too busy to answer. */
    private val BUSY = setOf(429, 503)

    private const val MAX_EVENTS = 60
    private const val MAX_ARTICLES = 4

    /** The last refusal for asking too often, and when the server may be asked again. */
    private class Refusal(val error: ToolHttpException, val until: Long)

    @Volatile
    private var refusal: Refusal? = null

    /** The Wikipedia to read: the one [picked], else the phone's language where the feed has it, else English. */
    fun languageFor(picked: String, phoneLanguage: String): String {
        val wanted = picked.ifBlank { phoneLanguage }.lowercase(Locale.ROOT)
        return if (wanted in LANGUAGES) wanted else FALLBACK_LANGUAGE
    }

    /**
     * [language]'s events for a day. Blocks, so not on the main thread. After
     * a refusal for asking too often, every call fails the same way until the
     * time the server named has passed, without reaching the network.
     */
    fun fetch(language: String, month: Int, day: Int, now: Long = System.currentTimeMillis()): OnThisDay {
        refusal?.let { if (now < it.until) throw it.error }
        try {
            val chosen = list(SELECTED, language, month, day)
            val events = chosen.ifEmpty { list(EVENTS, language, month, day) }
            refusal = null
            return OnThisDay(language, month, day, selected = chosen.isNotEmpty(), events = events, fetchedAt = now)
        } catch (e: ToolHttpException) {
            waitAfter(e)?.let { refusal = Refusal(e, now + it) }
            throw e
        }
    }

    private fun list(type: String, language: String, month: Int, day: Int): List<OnThisDayEvent> = try {
        val body = ToolHttp.getWithHeaders(
            url(type, language, month, day),
            headers = HEADERS,
            wantHeaders = setOf(RETRY_AFTER),
            source = NetSource.ON_THIS_DAY,
            // The date is left off: which days are looked up is the user's own business.
            route = "/feed/onthisday",
        ).body
        parse(body, type)
    } catch (e: ToolHttpException) {
        if (e.status == NOT_FOUND) emptyList() else throw e
    }

    internal fun url(type: String, language: String, month: Int, day: Int): String =
        ServiceEndpoints.expandLang(ServiceEndpoints.base(ServiceEndpoint.WIKIPEDIA_FEED), language) +
            "/feed/onthisday/$type/" + "%02d/%02d".format(Locale.ROOT, month, day)

    /**
     * How long to leave the server alone after [error]: the time it named,
     * at least five seconds as its guidelines ask, and no more than an hour.
     * Null for any other failure.
     */
    internal fun waitAfter(error: ToolHttpException): Long? {
        if (error.status !in BUSY) return null
        // The header can be a date instead of seconds; the shortest wait stands in for that.
        val seconds = error.headers[RETRY_AFTER]?.trim()?.toLongOrNull()?.coerceIn(0L, MAX_WAIT_MS / 1000) ?: 0L
        return (seconds * 1000).coerceAtLeast(MIN_WAIT_MS)
    }

    /** The events under [type] in the feed's answer, newest first. One it cannot read is left out. */
    internal fun parse(body: String, type: String): List<OnThisDayEvent> {
        val root = json.parseToJsonElement(body) as? JsonObject
        return (root?.get(type) as? JsonArray).orEmpty()
            .mapNotNull { event(it) }
            .sortedByDescending { it.year }
            .take(MAX_EVENTS)
    }

    private fun event(element: JsonElement): OnThisDayEvent? {
        val fields = element as? JsonObject ?: return null
        val year = (fields["year"] as? JsonPrimitive)?.intOrNull ?: return null
        val text = fields.text("text")?.trim().orEmpty()
        if (text.isEmpty()) return null
        val articles = (fields["pages"] as? JsonArray).orEmpty()
            .mapNotNull { article(it) }
            .distinctBy { it.url }
            .take(MAX_ARTICLES)
        return OnThisDayEvent(year, text, articles)
    }

    private fun article(element: JsonElement): OnThisDayArticle? {
        val page = element as? JsonObject ?: return null
        val title = (page["titles"] as? JsonObject)?.text("normalized") ?: page.text("normalizedtitle") ?: return null
        val urls = page["content_urls"] as? JsonObject ?: return null
        val url = (urls["mobile"] as? JsonObject)?.text("page") ?: (urls["desktop"] as? JsonObject)?.text("page")
        // The address is opened in the browser, so only a web address will do.
        return url?.takeIf { it.startsWith("https://") }?.let { OnThisDayArticle(title, it) }
    }

    private fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

    internal const val SELECTED = "selected"
    internal const val EVENTS = "events"
}

/**
 * Days already fetched, one small file each, so opening a day again asks
 * nobody. They sit in the app's cache, which Android may clear, and go
 * [KEEP_MS] after they were fetched; the lists hardly change. Reads and
 * writes files, so not on the main thread.
 */
class OnThisDayCache(private val dir: File) {

    private val json = Json { ignoreUnknownKeys = true }

    private fun file(language: String, month: Int, day: Int) =
        File(dir, "$language-" + "%02d%02d".format(Locale.ROOT, month, day) + ".json")

    /** The kept list for a day, or null when there is none or it cannot be read. */
    fun read(language: String, month: Int, day: Int): OnThisDay? = runCatching {
        val kept = file(language, month, day)
        if (kept.isFile) json.decodeFromString<OnThisDay>(kept.readText()) else null
    }.getOrNull()

    /** Keeps [found], and clears out lists too old to use. Failing to only means fetching it again. */
    fun write(found: OnThisDay) {
        runCatching {
            dir.mkdirs()
            dir.listFiles()?.filter { found.fetchedAt - it.lastModified() > KEEP_MS }?.forEach { it.delete() }
            val target = file(found.language, found.month, found.day)
            val temp = File(target.path + ".tmp")
            temp.writeText(json.encodeToString(found))
            if (!temp.renameTo(target)) temp.delete()
        }
    }

    companion object {
        /** Under the app's cache directory. */
        const val DIR = "onthisday"

        /** A list this old is fetched again when its day is next opened. */
        const val KEEP_MS = 30L * 24 * 60 * 60 * 1000

        fun isFresh(kept: OnThisDay, now: Long): Boolean = now - kept.fetchedAt in 0..KEEP_MS
    }
}
