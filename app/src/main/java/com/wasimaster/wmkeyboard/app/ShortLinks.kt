package com.wasimaster.wmkeyboard.app

import android.content.Context
import com.wasimaster.wmkeyboard.core.addons.AddonRepoCodec
import com.wasimaster.wmkeyboard.core.addons.AddonStore
import com.wasimaster.wmkeyboard.core.util.StartedActivities
import java.net.URLDecoder
import java.net.URLEncoder

/**
 * Short links: `https://wmkeyboard.app/II` for
 * `wmkeyboard://settings/emoji?setting=langemoji_emoji_row_title`.
 *
 * Every screen and row a link can name has a number, its place in the
 * append-only list `link-codes.txt` (app/src/main/, bundled as an asset, and
 * written by `docs/scripts/extract-link-codes.mjs`). A code is that number with
 * an uppercase letter first and base64url after it: 26 codes of one character,
 * 1,664 of two, 106,496 of three. No server is asked anything, and one target
 * always gets one code.
 *
 * | Web address | Same as |
 * |---|---|
 * | `…/II`, `…/o/II`, `…/open/II` | `wmkeyboard://settings/emoji?setting=langemoji_emoji_row_title` |
 * | `…/o/Ch/en_US` | `wmkeyboard://settings/language/en_US`: the route's `{arg}`s follow the code |
 * | `…/o/CC/blockland` | that addon in the official repository |
 * | `…/o/CD/pair?h=…` | `wmkeyboard://pair?h=…`: any address, carried whole |
 * | `…/t#Kq3…` | `wmkeyboard://share/theme?d=Kq3…`: the thing itself, by [ShareLink.Kind.path]; see [ShareLink] |
 *
 * The capital letter is what lets a code sit straight after the host: the
 * manifest claims every path that starts with one, and the site has no page
 * whose path does.
 *
 * What comes out is a `wmkeyboard://` address that goes through
 * [SettingsDeepLink] and [AddonDeepLink] like any other, so the allowlist and
 * the "a link only navigates" rule cover it unchanged. `since=` is not carried:
 * a code past the end of this build's list is newer than this build by
 * construction ([Decoded.Newer]), which is all `since=` ever told the app.
 *
 * Mirrors `docs/src/lib/short-links.ts`, which is the long description of the
 * format. Change one, change the other; [ShortLinksTest] holds the examples.
 */
object ShortLinks {

    private const val FIRST = "ABCDEFGHIJKLMNOPQRSTUVWXYZ"
    private const val REST = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"

    /** Five characters is over 400 million codes; anything longer is not one. */
    private const val MAX_LENGTH = 5

    /** The official addon repository, for the `k official` kind. */
    private const val OFFICIAL_REPO = AddonStore.SEED_URL

    /** The community repository, for the `k community` kind. */
    private const val COMMUNITY_REPO = AddonStore.COMMUNITY_URL

    /** What a short link names. */
    sealed interface Decoded {
        /** A `wmkeyboard://` address. */
        data class Link(val link: String) : Decoded

        /** A code this build's list does not reach yet: made for a newer version. */
        data object Newer : Decoded
    }

    /** The code for list position [n], from 0. */
    fun codeFor(n: Int): String {
        var rest = n.toLong()
        var length = 1
        var size = FIRST.length.toLong()
        while (rest >= size) {
            rest -= size
            size *= REST.length
            length++
        }
        var tail = 1L
        repeat(length - 1) { tail *= REST.length }
        val out = StringBuilder()
        var low = rest % tail
        repeat(length - 1) {
            out.insert(0, REST[(low % REST.length).toInt()])
            low /= REST.length
        }
        return FIRST[(rest / tail).toInt()] + out.toString()
    }

    /** The list position [code] names, or null when it is not a code at all. */
    fun positionOf(code: String): Int? {
        if (code.isEmpty() || code.length > MAX_LENGTH) return null
        val first = FIRST.indexOf(code[0])
        if (first < 0) return null
        var value = first.toLong()
        for (c in code.substring(1)) {
            val d = REST.indexOf(c)
            if (d < 0) return null
            value = value * REST.length + d
        }
        var before = 0L
        var size = FIRST.length.toLong()
        repeat(code.length - 1) {
            before += size
            size *= REST.length
        }
        return (before + value).takeIf { it <= Int.MAX_VALUE }?.toInt()
    }

    /**
     * The path segments after the host that make a short link, still
     * percent-encoded, or null when [rawPath] is not one: `/II`, `/o/II`,
     * `/open/Ch/en_US`.
     */
    fun segments(rawPath: String): List<String>? {
        val rest = when {
            rawPath.startsWith("/o/") -> rawPath.substring(3)
            rawPath.startsWith("/open/", ignoreCase = true) -> rawPath.substring(6)
            rawPath.length > 1 && rawPath[1] in 'A'..'Z' && rawPath[0] == '/' -> rawPath.substring(1)
            // One small letter, which is no code: a link that holds the thing itself.
            shared(rawPath.trim('/')) != null -> return listOf(rawPath.trim('/'))
            else -> return null
        }
        val parts = rest.split('/').dropLastWhile { it.isEmpty() }
        if (parts.isEmpty() || parts.any { it.isEmpty() }) return null
        return parts.takeIf { positionOf(it[0]) != null }
    }

    /** What the one small letter [path] holds after the `#`, which no list has to be read for. */
    fun shared(path: String?): ShareLink.Kind? = ShareLink.Kind.entries.firstOrNull { it.path == path }

    /**
     * The address [segments] name, [Decoded.Newer] for a code past the end of
     * [table], or null for anything else. [query] is the short link's own,
     * without `?`; only the `k link` kind reads it. [fragment] is what follows
     * the `#`, which only the kinds that carry their data there read.
     */
    fun decode(segments: List<String>, query: String, table: ShortLinkTable, fragment: String = ""): Decoded? {
        val position = positionOf(segments.firstOrNull() ?: return null) ?: return null
        if (position >= table.keys.size) return Decoded.Newer
        val parts = table.keys[position].split(' ')
        val args = segments.drop(1)
        val kind = parts[0]
        val first = parts.getOrNull(1)
        return when (kind) {
            "r", "s" -> {
                val pattern = first?.split('/') ?: return null
                if (args.size != pattern.count { it.startsWith("{") }) return null
                var next = 0
                val route = pattern.joinToString("/") { if (it.startsWith("{")) args[next++] else it }
                val screen = if (kind == "r" && route == "home") "" else "/$route"
                val name = if (kind == "s") parts.getOrNull(2) ?: return null else null
                val row = name?.let { "?${SettingsDeepLink.SETTING_PARAM}=$it" }.orEmpty()
                Decoded.Link("${SettingsDeepLink.SCHEME}://${SettingsDeepLink.SCREEN_HOST}$screen$row")
            }

            "k" -> when (first) {
                "addons" -> if (args.isEmpty()) Decoded.Link("${AddonDeepLink.SCHEME}://addons") else null

                "repo" -> repoAddress(args)?.let { Decoded.Link("${AddonDeepLink.SCHEME}://repo?url=${encode(it)}") }

                "addon" -> {
                    val id = args.firstOrNull()?.let(::decodePart)?.takeIf { it.isNotEmpty() } ?: return null
                    repoAddress(args.drop(1))?.let { Decoded.Link(addonLink(it, id)) }
                }

                "official" -> args.singleOrNull()?.let(::decodePart)?.takeIf { it.isNotEmpty() }
                    ?.let { Decoded.Link(addonLink(OFFICIAL_REPO, it)) }

                "community" -> args.singleOrNull()?.let(::decodePart)?.takeIf { it.isNotEmpty() }
                    ?.let { Decoded.Link(addonLink(COMMUNITY_REPO, it)) }

                "link" -> if (args.isEmpty()) {
                    null
                } else {
                    val tail = query.takeIf { it.isNotEmpty() }?.let { "?$it" }.orEmpty()
                    Decoded.Link("${SettingsDeepLink.SCHEME}://${args.joinToString("/")}$tail")
                }

                // The thing itself, after the '#'. Without any it is a link
                // that lost its end on the way, which the dialog says.
                else -> first?.takeIf { args.isEmpty() && ShareLink.Kind.entries.any { kind -> kind.word == it } }
                    ?.let { Decoded.Link(ShareLink.appLink(it, fragment)) }
            }

            // "-": a retired code, which opens nothing.
            else -> null
        }
    }

    /**
     * The part after the host of [link]'s short form (`II`, `o/Ch/en_US`), or
     * null when [table] has no code for it. Settings links only; see
     * [encodeAddon] and [ShareLink.webLink] for the others the app copies.
     */
    fun encode(link: String, table: ShortLinkTable): String? {
        val scheme = "${SettingsDeepLink.SCHEME}://"
        if (!link.startsWith(scheme, ignoreCase = true)) return null
        val body = link.substring(scheme.length)
        val host = body.substringBefore('/').substringBefore('?')
        val path = body.substringAfter('/', "").substringBefore('?').trim('/')
        val query = body.substringAfter('?', "")
        val setting = query.split('&').firstOrNull { it.substringBefore('=') == SettingsDeepLink.SETTING_PARAM }
            ?.substringAfter('=', "")?.takeIf { NAME.matches(it) }

        if (host.equals(SettingsDeepLink.SETTING_HOST, ignoreCase = true)) {
            val name = path.takeIf { NAME.matches(it) } ?: return null
            return table.byName[name]?.singleOrNull()?.let(::codeFor)
        }
        if (!host.equals(SettingsDeepLink.SCREEN_HOST, ignoreCase = true)) return null
        val route = if (path.isEmpty()) "home" else SettingsRoutes.resolve(path) ?: return null
        val pattern = if (path.isEmpty()) "home" else SettingsRoutes.patternOf(path) ?: return null
        val kind = if (setting != null) "s" else "r"
        val tail = setting?.let { " $it" }.orEmpty()
        table.index["$kind $route$tail"]?.let { return codeFor(it) }
        val at = table.index["$kind $pattern$tail"] ?: return null
        val filled = route.split('/')
        val args = pattern.split('/').withIndex().filter { it.value.startsWith("{") }.map { filled[it.index] }
        return if (args.isEmpty()) codeFor(at) else "o/${codeFor(at)}/${args.joinToString("/")}"
    }

    /**
     * The part after the host of the link to add-on [id] in [repository], which
     * is the address the user added or a seed. Null when [table] is too old to
     * have the kind, or the repository is not at an https address.
     */
    fun encodeAddon(repository: String, id: String, table: ShortLinkTable): String? {
        val address = repository.trim().trimEnd('/')
        val name = encode(id)
        fun coded(kind: String, rest: String) = table.index["k $kind"]?.let { "o/${codeFor(it)}/$rest" }
        val home = AddonRepoCodec.resolveManifestUrl(address) ?: return null
        when (home) {
            AddonRepoCodec.resolveManifestUrl(OFFICIAL_REPO) -> coded("official", name)?.let { return it }
            AddonRepoCodec.resolveManifestUrl(COMMUNITY_REPO) -> coded("community", name)?.let { return it }
        }
        val bare = address.substringAfter("://")
        return coded("addon", "$name/" + bare.split('/').joinToString("/", transform = ::encode))
    }

    private val NAME = Regex("[a-z][a-z0-9_]{0,127}")

    /** A path segment decoded: a `+` in a path is a plus, not the space a form would make of it. */
    private fun decodePart(raw: String): String? =
        runCatching { URLDecoder.decode(raw.replace("+", "%2B"), "UTF-8") }.getOrNull()

    private fun encode(text: String): String = URLEncoder.encode(text, "UTF-8").replace("+", "%20")

    /** The repository address a run of segments spells, `https://` put back. */
    private fun repoAddress(segments: List<String>): String? {
        if (segments.isEmpty()) return null
        return decodePart(segments.joinToString("/"))?.takeIf { it.isNotEmpty() }?.let { "https://$it" }
    }

    private fun addonLink(address: String, id: String): String =
        "${AddonDeepLink.SCHEME}://addon?repo=${encode(address)}&id=${encode(id)}"
}

/** The code list, parsed: one key per code, in order. */
class ShortLinkTable(val keys: List<String>) {

    /** Key to position, for making codes. A retired `-` is in no one's way. */
    val index: Map<String, Int> by lazy {
        HashMap<String, Int>(keys.size * 2).also { map ->
            keys.forEachIndexed { i, key -> if (key != "-") map.putIfAbsent(key, i) }
        }
    }

    /** A row's name to the codes naming it on a screen that takes no argument. */
    val byName: Map<String, List<Int>> by lazy {
        val map = HashMap<String, MutableList<Int>>()
        keys.forEachIndexed { i, key ->
            val parts = key.split(' ')
            if (parts.size == 3 && parts[0] == "s" && !parts[1].contains('{')) map.getOrPut(parts[2]) { ArrayList(1) } += i
        }
        map
    }

    companion object {
        /** The table in [text]: lines starting with `#` and empty lines are not codes. */
        fun parse(text: String): ShortLinkTable =
            ShortLinkTable(text.lineSequence().filter { it.isNotEmpty() && !it.startsWith("#") }.toList())
    }
}

/**
 * The bundled [ShortLinkTable], read the first time a short link arrives or a
 * link is copied, and dropped once no screen of the app has been started for
 * half a minute, the way [SettingsSince] drops its table: about 2,400 short
 * strings that the keyboard's process has no use for between links.
 */
internal object ShortLinkCodes {
    private const val ASSET = "link-codes.txt"

    @Volatile private var table: ShortLinkTable? = null

    @Volatile private var tried = false

    fun table(context: Context): ShortLinkTable? {
        if (tried) return table
        synchronized(this) {
            if (!tried) {
                table = runCatching {
                    context.applicationContext.assets.open(ASSET).bufferedReader().use { it.readText() }
                }.getOrNull()?.let(ShortLinkTable::parse)
                tried = true
                StartedActivities.onAllStopped("settings.linkCodes") { forget() }
            }
        }
        return table
    }

    private fun forget() = synchronized(this) {
        table = null
        tried = false
    }
}
