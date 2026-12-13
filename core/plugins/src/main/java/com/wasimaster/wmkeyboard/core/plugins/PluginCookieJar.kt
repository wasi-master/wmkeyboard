package com.wasimaster.wmkeyboard.core.plugins

import java.net.URI
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.Locale
import java.util.TimeZone

/**
 * The cookies one open plugin holds for servers on the local network (#1838).
 *
 * Routers, plugs and lamps often sign a client in with a session cookie: the
 * reply to a handshake sets it, and every request after that has to bring it
 * back. This does that and little else.
 *
 * * Only for a server [PluginManifestCodec.isLocalHost] calls local, which is
 *   one the user typed, with `network.local` granted
 *   ([PluginHost.requestTarget] has checked both before a request gets here).
 *   A site on the internet gets no cookie, so a plugin can't be followed from
 *   one visit to the next, and neither does the phone itself.
 * * One jar for each [PluginHost.Binding]: never shared between plugins or
 *   between two sessions of the same one, never written down, and emptied when
 *   the session ends ([close]).
 * * A cookie goes back to the exact host and port that set it, on the paths it
 *   covers. `Domain` can only refuse a cookie here, never spread it.
 * * A redirect to another host empties the jar ([redirected]).
 *
 * The script never sees what is in here. `Set-Cookie` is left out of the reply
 * it gets ([hides]), and a `Cookie` header of its own is refused as ever.
 *
 * Calls come from the plugin thread and from the host's pool at once.
 */
class PluginCookieJar(private val now: () -> Long = System::currentTimeMillis) {

    private class Cookie(
        val host: String,
        val port: Int,
        val path: String,
        val name: String,
        val value: String,
        val secure: Boolean,
        /** When it goes, in epoch milliseconds; null for the end of the session. */
        val expires: Long?,
    ) {
        val size get() = name.length + value.length + path.length

        fun sameAs(other: Cookie) =
            host == other.host && port == other.port && path == other.path && name == other.name
    }

    /** Where a request goes, in the jar's terms. */
    private class Place(val host: String, val port: Int, val path: String, val https: Boolean)

    private val cookies = ArrayList<Cookie>()
    private var closed = false

    /** The `Cookie` header for a request to [url], or null when there is nothing to send. */
    @Synchronized
    fun header(url: String): String? {
        val place = placeOf(url) ?: return null
        dropExpired()
        return cookies
            .filter { it.host == place.host && it.port == place.port && (!it.secure || place.https) && covers(it.path, place.path) }
            // The more exact path first; the sort is stable, so the older one first after that.
            .sortedByDescending { it.path.length }
            .takeIf { it.isNotEmpty() }
            ?.joinToString("; ") { "${it.name}=${it.value}" }
    }

    /** Takes the `Set-Cookie` lines of a reply from [url]. */
    @Synchronized
    fun accept(url: String, setCookie: List<String>) {
        if (closed) return
        val place = placeOf(url) ?: return
        for (line in setCookie) {
            val cookie = parse(line, place) ?: continue
            // A cookie set again keeps its turn in the header, as browsers do.
            val at = cookies.indexOfFirst { it.sameAs(cookie) }
            val gone = cookie.expires != null && cookie.expires <= now()
            when {
                at < 0 && gone -> Unit
                at < 0 -> cookies += cookie
                gone -> cookies.removeAt(at)
                else -> cookies[at] = cookie
            }
        }
        dropExpired()
        while (cookies.size > MAX_COOKIES || cookies.sumOf { it.size } > MAX_TOTAL) cookies.removeAt(0)
    }

    /** A reply from [from] sent the request on to [to]: to another host, and every cookie goes. */
    @Synchronized
    fun redirected(from: String, to: String) {
        if (hostOf(from) != hostOf(to)) cookies.clear()
    }

    /** Whether the cookies of a reply from [url] are kept here and left out of what the script sees. */
    fun hides(url: String): Boolean = placeOf(url) != null

    /** Empties the jar for good: the session has ended, and a late reply must not fill it again. */
    @Synchronized
    fun close() {
        closed = true
        cookies.clear()
    }

    private fun dropExpired() {
        val time = now()
        cookies.removeAll { it.expires != null && it.expires <= time }
    }

    private fun parse(line: String, place: Place): Cookie? {
        val parts = line.split(';')
        val pair = parts.first()
        if ('=' !in pair) return null
        val name = pair.substringBefore('=').trim()
        val value = pair.substringAfter('=').trim()
        if (name.isEmpty() || name.length + value.length > MAX_COOKIE) return null
        // Goes into a header as it is, so nothing a header cannot hold.
        if (!name.all { it in '!'..'~' } || !value.all { it in ' '..'~' }) return null

        var path: String? = null
        var domain = ""
        var secure = false
        var maxAge: Long? = null
        var expires: Long? = null
        for (part in parts.drop(1)) {
            val text = part.substringAfter('=', "").trim()
            when (part.substringBefore('=').trim().lowercase(Locale.ROOT)) {
                "path" -> path = text
                "domain" -> domain = text.removePrefix(".").lowercase(Locale.ROOT)
                "secure" -> secure = true
                "max-age" -> seconds(text)?.let { maxAge = it }
                "expires" -> date(text)?.let { expires = it }
            }
        }
        if (domain.isNotEmpty() && domain != place.host && !place.host.endsWith(".$domain")) return null
        // One that may only travel over https cannot arrive over http.
        if (secure && !place.https) return null
        val covered = path?.takeIf { it.startsWith("/") } ?: defaultPath(place.path)
        if (covered.length > MAX_COOKIE) return null
        // Max-Age has the last word over Expires.
        val end = maxAge?.let { if (it <= 0) 0L else now() + it * MILLIS } ?: expires
        return Cookie(place.host, place.port, covered, name, value, secure, end)
    }

    /** A `Max-Age`: seconds, capped at [LONGEST]. Null when it is no whole number, and then it counts for nothing. */
    private fun seconds(text: String): Long? {
        val digits = text.removePrefix("-")
        if (digits.isEmpty() || !digits.all { it in '0'..'9' }) return null
        if (text.startsWith("-")) return 0L
        return (digits.toLongOrNull() ?: LONGEST).coerceAtMost(LONGEST)
    }

    /**
     * An `Expires`, in the forms servers send: `Sun, 06 Nov 1994 08:49:37 GMT`,
     * the same with dashes or a two-digit year, and C's `Sun Nov  6 08:49:37
     * 1994`. Null for anything else, and then it counts for nothing.
     */
    private fun date(text: String): Long? {
        if (',' in text) {
            val parts = text.substringAfter(',').trim().replace('-', ' ')
            return parsed("d MMM yy HH:mm:ss zzz", parts)
        }
        return parsed("EEE MMM d HH:mm:ss yyyy", text)
    }

    private fun parsed(pattern: String, text: String): Long? {
        val format = SimpleDateFormat(pattern, Locale.US).apply {
            timeZone = TimeZone.getTimeZone("GMT")
            // 70 to 99 are the last century, 00 to 69 this one.
            set2DigitYearStart(GregorianCalendar(timeZone, Locale.US).apply { clear(); set(CENTURY_TURN, Calendar.JANUARY, 1) }.time)
        }
        return format.parse(text, ParsePosition(0))?.time
    }

    /** The folder the request was in: `/app` for `/app/handshake1`. */
    private fun defaultPath(requestPath: String): String =
        requestPath.substringBeforeLast('/').ifEmpty { "/" }

    /** Whether a cookie for [cookiePath] goes with a request for [requestPath]: it, or anything under it. */
    private fun covers(cookiePath: String, requestPath: String): Boolean =
        requestPath == cookiePath ||
            (requestPath.startsWith(cookiePath) && (cookiePath.endsWith('/') || requestPath[cookiePath.length] == '/'))

    private fun placeOf(url: String): Place? {
        val uri = runCatching { URI(url.trim()) }.getOrNull() ?: return null
        val https = when (uri.scheme?.lowercase(Locale.ROOT)) {
            "https" -> true
            "http" -> false
            else -> return null
        }
        val host = uri.host?.let(PluginManifestCodec::addressHost)?.takeIf(PluginManifestCodec::isLocalHost) ?: return null
        val port = if (uri.port != -1) uri.port else if (https) HTTPS_PORT else HTTP_PORT
        return Place(host, port, uri.rawPath.orEmpty().ifEmpty { "/" }, https)
    }

    private fun hostOf(url: String): String? =
        runCatching { URI(url.trim()).host }.getOrNull()?.let(PluginManifestCodec::addressHost)

    companion object {
        /** Cookies one session holds at most; past it the oldest goes. */
        const val MAX_COOKIES = 32

        /** Longest one cookie may be, name and value, as browsers have it. */
        const val MAX_COOKIE = 4096

        /** All of them together; past it the oldest go. */
        const val MAX_TOTAL = 16 * 1024

        private const val HTTP_PORT = 80
        private const val HTTPS_PORT = 443
        private const val MILLIS = 1000L

        /** Ten years, longer than any session, and far from what would overflow. */
        private const val LONGEST = 10L * 366 * 24 * 60 * 60
        private const val CENTURY_TURN = 1970
    }
}
