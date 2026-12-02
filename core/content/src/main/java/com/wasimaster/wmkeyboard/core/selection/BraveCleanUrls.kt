package com.wasimaster.wmkeyboard.core.selection

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.InputStream

/**
 * Brave's tracker list (#1470): `brave-lists/clean-urls.json` of
 * github.com/brave/adblock-lists, MPL-2.0, kept in the app's assets as a data
 * file of its own with its notice beside it ([ASSET]). Read on top of the
 * built-in names of [SelectionMacros], never in their place: those clean some
 * links better.
 *
 * The file holds only what Brave's list agrees on with ClearURLs, AdGuard's
 * URL tracking filter or uBlock Origin's privacy list, on the same site or on
 * every site, which is how the built-in list was put together too. Each entry
 * names the links it is for in WebExtension match patterns (a scheme, a
 * host such as any subdomain of facebook.com, and a path), the links it is not
 * for in the same way, and the query parameters it takes off them.
 */
object BraveCleanUrls {

    /** Where the list is in the assets; its notice is `brave-clean-urls.NOTICE.txt` beside it. */
    const val ASSET = "trackers/brave-clean-urls.json"

    /** Opens an asset by path; set once the app's context exists. Until then no names are taken. */
    @Volatile
    var assets: ((String) -> InputStream?)? = null

    @Volatile
    private var loaded: List<Entry>? = null

    /**
     * Uses the list in [json] in place of the asset's, or goes back to the
     * asset's with null. For tests, which have no assets.
     */
    fun useList(json: String?) {
        loaded = json?.let { parse(it) }
    }

    /**
     * The parameter names, lower case, that the list takes off [url]: those of
     * every entry that is for it. With [everySiteOnly], only the entries for
     * every site, which is what may also come off the part after a `#`.
     */
    fun namesFor(url: String, everySiteOnly: Boolean = false): Set<String> {
        val entries = entries()
        if (entries.isEmpty()) return emptySet()
        val parts = UrlParts.of(url.trim())
        var names: MutableSet<String>? = null
        for (entry in entries) {
            if (everySiteOnly && !entry.everySite) continue
            if (!entry.isFor(parts)) continue
            names = (names ?: HashSet()).apply { addAll(entry.params) }
        }
        return names ?: emptySet()
    }

    /** The list, read from the assets the first time it is asked for. Empty when there are none. */
    private fun entries(): List<Entry> {
        loaded?.let { return it }
        val open = assets ?: return emptyList()
        return synchronized(this) {
            loaded ?: read(open).also { loaded = it }
        }
    }

    private fun read(open: (String) -> InputStream?): List<Entry> = runCatching {
        open(ASSET)?.use { it.readBytes().decodeToString() }
    }.getOrNull()?.let { parse(it) }.orEmpty()

    /** [json] as entries; one that names no links or no parameters is left out, and a list that can't be read is empty. */
    private fun parse(json: String): List<Entry> = runCatching {
        (Json.parseToJsonElement(json) as? JsonArray).orEmpty().mapNotNull { element ->
            val entry = element as? JsonObject ?: return@mapNotNull null
            val include = entry.strings("include").mapNotNull { MatchPattern.of(it) }
            val exclude = entry.strings("exclude").mapNotNull { MatchPattern.of(it) }
            val params = entry.strings("params").mapTo(HashSet()) { it.lowercase() }
            if (include.isEmpty() || params.isEmpty()) null else Entry(include, exclude, params)
        }
    }.getOrDefault(emptyList())

    private fun JsonObject.strings(key: String): List<String> =
        (this[key] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }

    private class Entry(
        val include: List<MatchPattern>,
        val exclude: List<MatchPattern>,
        val params: Set<String>,
    ) {
        /** Whether this is for every site (a pattern whose host is a lone star), apart from what it excludes. */
        val everySite: Boolean = include.any { it.host == "*" }

        fun isFor(parts: UrlParts): Boolean = include.any { it.matches(parts) } && exclude.none { it.matches(parts) }
    }

    /**
     * One WebExtension match pattern: a scheme (`*` for http and https), a host
     * (`*` for any, `*.example.com` for it and every host under it) and a path
     * in which `*` stands for any run of characters, matched against the
     * link's path and query. A link written without a scheme counts as both.
     * A leading `www.` is left out on both sides, as the built-in site rules do,
     * since a pasted link often lacks it.
     */
    private class MatchPattern(val scheme: String, val host: String, val path: String) {

        fun matches(parts: UrlParts): Boolean {
            val linkScheme = parts.scheme.removeSuffix("://").lowercase()
            if (linkScheme.isNotEmpty()) {
                if (linkScheme != "http" && linkScheme != "https") return false
                if (scheme != "*" && scheme != linkScheme) return false
            }
            if (!hostMatches(parts.host.removePrefix("www."))) return false
            val target = parts.path.ifEmpty { "/" } + (parts.query?.let { "?$it" } ?: "")
            return glob(path, target)
        }

        private fun hostMatches(linkHost: String): Boolean = when {
            host == "*" -> true
            host.startsWith("*.") -> {
                val base = host.substring(2).removePrefix("www.")
                linkHost == base || linkHost.endsWith(".$base")
            }
            else -> linkHost == host.removePrefix("www.")
        }

        companion object {
            fun of(pattern: String): MatchPattern? {
                val sep = pattern.indexOf("://")
                if (sep <= 0) return null
                val scheme = pattern.substring(0, sep).lowercase()
                if (scheme != "*" && scheme != "http" && scheme != "https") return null
                val rest = pattern.substring(sep + 3)
                val slash = rest.indexOf('/')
                if (slash <= 0) return null
                return MatchPattern(scheme, rest.substring(0, slash).lowercase(), rest.substring(slash))
            }

            /** Whether [text] is [pattern] with each `*` standing for any run of characters, the empty one too. */
            private fun glob(pattern: String, text: String): Boolean {
                var p = 0
                var t = 0
                var star = -1
                var mark = 0
                while (t < text.length) {
                    when {
                        p < pattern.length && pattern[p] == '*' -> {
                            star = p++
                            mark = t
                        }
                        p < pattern.length && pattern[p] == text[t] -> {
                            p++
                            t++
                        }
                        star >= 0 -> {
                            p = star + 1
                            t = ++mark
                        }
                        else -> return false
                    }
                }
                while (p < pattern.length && pattern[p] == '*') p++
                return p == pattern.length
            }
        }
    }
}
