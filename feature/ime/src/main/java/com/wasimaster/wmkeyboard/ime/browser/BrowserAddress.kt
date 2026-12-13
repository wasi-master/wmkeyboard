package com.wasimaster.wmkeyboard.ime.browser

import com.wasimaster.wmkeyboard.core.clipboard.ClipTlds

/** What the words in the address bar turned out to be. */
sealed interface AddressInput {
    /** An address to open, with its scheme. */
    data class Page(val url: String) : AddressInput

    /** Words for the search engine. */
    data class Search(val query: String) : AddressInput

    /** An address the browser never opens: a file, a script. */
    data class Refused(val scheme: String) : AddressInput

    data object Empty : AddressInput
}

/** What the mark beside an address says about how the page travels. */
enum class PageSecurity { SECURE, NOT_SECURE, NONE }

/** What becomes of an address a page wants to go to. */
enum class LinkVerdict {
    /** The browser's own to open. */
    OPEN,

    /** Another app's: the user is asked before it is started. */
    ASK,

    /** Never opened, whoever asks. */
    REFUSE,
}

/**
 * The browser's reading of addresses: what was typed, where a link may go,
 * and how an address is shown. Plain string work, with no Android in it.
 */
object BrowserAddress {

    /**
     * [typed] as an address or a search. A scheme decides by itself; without
     * one, something with a space in it is a search, and the rest is an
     * address when it has a real host: a known domain ending, an IP address,
     * `localhost`, or a name with a port or a path on the local network.
     */
    fun parse(typed: String): AddressInput {
        val text = typed.trim().replace(LineBreaks, " ")
        if (text.isEmpty()) return AddressInput.Empty
        val scheme = schemeOf(text)
        val slashes = scheme != null && text.startsWith("//", startIndex = scheme.length + 1)
        when {
            scheme == "http" || scheme == "https" -> if (slashes) {
                val rest = text.substring(scheme.length + SCHEME_MARK.length)
                val host = authority(rest).substringAfterLast('@')
                return if (host.isBlank() || text.any(Char::isWhitespace)) AddressInput.Search(text) else AddressInput.Page("$scheme://$rest")
            }
            text.equals(BLANK, ignoreCase = true) -> return AddressInput.Page(BLANK)
            // "data: structures" is words with a colon among them, not a script.
            scheme != null && (slashes || (scheme in RefusedSchemes && text.getOrNull(scheme.length + 1)?.isWhitespace() != true)) ->
                return AddressInput.Refused(scheme)
        }
        if (text.any(Char::isWhitespace)) return AddressInput.Search(text)
        val authority = authority(text)
        // A name before an @ is somebody's mail address, not a login for a site.
        if ('@' in authority) return AddressInput.Search(text)
        val bracketed = authority.startsWith('[')
        val port = if (bracketed) authority.substringAfter("]:", "") else authority.substringAfterLast(':', "")
        val host = when {
            bracketed -> authority.substringBefore(']') + "]"
            port.isNotEmpty() -> authority.substringBeforeLast(':')
            else -> authority.trimEnd(':')
        }
        if (port.isNotEmpty() && (port.any { it !in '0'..'9' } || port.length > MAX_PORT_DIGITS)) return AddressInput.Search(text)
        val local = isLocalHost(host)
        val named = local || isIpv4(host) || isPublicHost(host) ||
            // A machine on the user's own network: "nas:8080", "router/status".
            (isLabel(host) && (port.isNotEmpty() || (text.length > authority.length + 1 && text[authority.length] == '/')))
        if (!named) return AddressInput.Search(text)
        // Boxes on the local network rarely have a certificate; the web does.
        val plain = local || isPrivateIpv4(host) || !host.contains('.')
        return AddressInput.Page((if (plain) "http://" else "https://") + text)
    }

    /** Where [url] may go: a page opens, an app's link asks, and the phone's own files never open. */
    fun gate(url: String): LinkVerdict {
        // A browser drops these before it reads a scheme, so "java\nscript:" is a script.
        val clean = url.filterNot { it <= ' ' }
        if (clean.equals(BLANK, ignoreCase = true)) return LinkVerdict.OPEN
        return when (val scheme = schemeOf(clean)) {
            null -> LinkVerdict.REFUSE
            "http", "https" -> LinkVerdict.OPEN
            else -> if (scheme in RefusedSchemes) LinkVerdict.REFUSE else LinkVerdict.ASK
        }
    }

    /** The scheme [url] starts with, in lower case, or null when it has none. */
    fun schemeOf(url: String): String? {
        val end = url.indexOf(':')
        if (end <= 0) return null
        val scheme = url.substring(0, end)
        if (scheme[0] !in 'a'..'z' && scheme[0] !in 'A'..'Z') return null
        if (scheme.any { it !in 'a'..'z' && it !in 'A'..'Z' && it !in '0'..'9' && it != '+' && it != '-' && it != '.' }) return null
        // "localhost:8080" and "example.com:443" are a host and its port.
        if (url.length > end + 1 && url[end + 1] in '0'..'9' && ('.' in scheme || scheme.equals("localhost", ignoreCase = true))) return null
        return scheme.lowercase()
    }

    /** The host of a web address, without its port, or an empty string. */
    fun hostOf(url: String): String {
        val scheme = schemeOf(url)
        if (scheme != "http" && scheme != "https") return ""
        val at = authority(url.substringAfter(SCHEME_MARK, "")).substringAfterLast('@')
        return (if (at.startsWith('[')) at.substringBefore(']') + "]" else at.substringBefore(':')).lowercase()
    }

    /** The port an address names, or -1. */
    fun portOf(url: String): Int {
        val at = authority(url.substringAfter(SCHEME_MARK, "")).substringAfterLast('@')
        val port = if (at.startsWith('[')) at.substringAfter("]:", "") else at.substringAfter(':', "")
        return port.toIntOrNull() ?: -1
    }

    fun securityOf(url: String): PageSecurity = when (schemeOf(url)) {
        "https" -> PageSecurity.SECURE
        "http" -> PageSecurity.NOT_SECURE
        else -> PageSecurity.NONE
    }

    /** An address as the bar shows it at rest: no scheme, no `www.`, no lone closing slash. */
    fun shown(url: String): String {
        if (isBlank(url)) return ""
        val scheme = schemeOf(url)
        if (scheme != "http" && scheme != "https") return url
        return url.substringAfter(SCHEME_MARK).removePrefix("www.").let { if (it.indexOf('/') == it.length - 1) it.dropLast(1) else it }
    }

    /** A page with nothing in it: a new tab. */
    fun isBlank(url: String?): Boolean = url.isNullOrBlank() || url.equals(BLANK, ignoreCase = true)

    /**
     * The WebView's own user agent as a desktop Chrome's, for the desktop
     * site switch: the same engine version, on a computer.
     */
    fun desktopAgent(mobile: String): String {
        val version = mobile.substringAfter("Chrome/", "").takeWhile { it in '0'..'9' || it == '.' }.ifEmpty { FALLBACK_CHROME }
        return "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$version Safari/537.36"
    }

    private fun authority(rest: String): String = rest.takeWhile { it != '/' && it != '?' && it != '#' && it != '\\' }

    private fun isLocalHost(host: String): Boolean =
        host.equals("localhost", ignoreCase = true) || host.endsWith(".localhost", ignoreCase = true) ||
            host.endsWith(".local", ignoreCase = true) ||
            // An IPv6 address, which is only ever written in brackets here.
            (host.startsWith('[') && host.endsWith(']') && host.count { it == ':' } >= 2 &&
                host.substring(1, host.length - 1).all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' || it == ':' || it == '.' || it == '%' })

    private fun ipv4(host: String): List<Int>? = host.split('.')
        .takeIf { parts -> parts.size == IPV4_PARTS && parts.all { it.isNotEmpty() && it.length <= IPV4_PARTS - 1 && it.all { c -> c in '0'..'9' } } }
        ?.map(String::toInt)
        ?.takeIf { parts -> parts.all { it <= IPV4_MAX } }

    private fun isIpv4(host: String): Boolean = ipv4(host) != null

    private fun isPrivateIpv4(host: String): Boolean {
        val parts = ipv4(host) ?: return false
        return parts[0] == 10 || parts[0] == 127 || (parts[0] == 192 && parts[1] == 168) ||
            (parts[0] == 172 && parts[1] in 16..31) || (parts[0] == 169 && parts[1] == 254)
    }

    private fun isPublicHost(host: String): Boolean {
        val labels = host.removeSuffix(".").split('.')
        if (labels.size < 2 || !labels.all(::isLabel)) return false
        val ending = labels.last().lowercase()
        // An ending in another script ("рф", "বাংলা") is one only an address has.
        return ending in ClipTlds.ALL || ending.startsWith("xn--") || ending.any { it.code > ASCII_MAX }
    }

    private fun isLabel(label: String): Boolean =
        label.isNotEmpty() && label.length <= MAX_LABEL && !label.startsWith('-') && !label.endsWith('-') &&
            label.all { it.isLetterOrDigit() || it == '-' || it == '_' || it.category in MarkCategories }

    private val LineBreaks = Regex("[\\r\\n\\t]+")

    /** Marks an Indic domain label is written with; letters alone would cut it short. */
    private val MarkCategories = setOf(CharCategory.NON_SPACING_MARK, CharCategory.COMBINING_SPACING_MARK)

    /** Files, scripts and the engine's own pages: never from a link, and never typed. */
    private val RefusedSchemes = setOf(
        "file", "content", "javascript", "data", "blob", "filesystem", "about", "chrome", "chrome-native",
        "view-source", "ws", "wss", "android-webview", "jar", "resource",
    )

    const val BLANK = "about:blank"
    private const val SCHEME_MARK = "://"
    private const val FALLBACK_CHROME = "130.0.0.0"
    private const val IPV4_PARTS = 4
    private const val IPV4_MAX = 255
    private const val MAX_LABEL = 63
    private const val MAX_PORT_DIGITS = 5
    private const val ASCII_MAX = 0x7F
}
