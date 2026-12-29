package com.wasimaster.wmkeyboard.app

import android.net.Uri
import com.wasimaster.wmkeyboard.core.support.Site
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder

/**
 * The documentation site's `/open/` page, as a link this app answers itself.
 *
 * `wmkeyboard://` is the real address of a screen, but plenty of places refuse
 * to make a custom scheme tappable at all: most chat apps, most Markdown
 * renderers, a QR reader that hands its result to a browser. So the site
 * carries a page that holds one of those addresses and offers to open it, and
 * this app claims that page's URL as an App Link. Where the claim is verified
 * the page never draws — Android hands the link straight here — and where it
 * is not, the page loads and offers the button. Same address, both ways.
 *
 * | Web address | Same as |
 * |---|---|
 * | `…/open/#wmkeyboard://settings/themes` | `wmkeyboard://settings/themes` |
 * | `…/open/?link=wmkeyboard%3A%2F%2Fsettings%2Fthemes` | the same |
 * | `…/open/?route=themes` | `wmkeyboard://settings/themes` |
 * | `…/open/?route=typing&setting=typing_autocorrect_title` | that screen, that row |
 * | `…/open/?setting=typing_autocorrect_title` | `wmkeyboard://setting/typing_autocorrect_title` |
 * | `…/open/?route=typing&since=0.5.12` | `wmkeyboard://settings/typing?since=0.5.12` |
 * | `…/open/?repo=<url>` | `wmkeyboard://repo?url=<url>` |
 * | `…/open/?repo=<url>&id=<addon>` | `wmkeyboard://addon?repo=<url>&id=<addon>` |
 * | `…/open/?addons` | `wmkeyboard://addons` |
 * | `…/II`, `…/o/II`, `…/open/II` | a short link; see [ShortLinks] |
 * | `…/t#<data>` | a theme, a layout, snippets or settings; see [ShareLink] |
 *
 * This only rewrites; it grants nothing. What comes out is a `wmkeyboard://`
 * string that goes through [SettingsDeepLink] and [AddonDeepLink] exactly as a
 * typed one does, so the route allowlist and the "a link only navigates" rule
 * cover a web address too. An address this cannot read returns null and the
 * link opens nothing, rather than guessing at a screen.
 *
 * Kept in step with `requestedLink()` in `docs/src/components/OpenDoorway.astro`,
 * which reads the same address in the browser. Parsing works on [URI] rather
 * than [Uri] so it is testable off device.
 */
object WebOpenLink {

    /** The one path claimed on the docs host. Mirrored in AndroidManifest.xml. */
    const val PATH = "/open"

    /**
     * The site's hosts: the custom domain and the Pages host, which serve the
     * same pages. Both, whichever one [DOCS_URL] is on today, so a link made
     * before the switch still arrives after it. The manifest filter names
     * each literally.
     */
    private val HOSTS: Set<String> = Site.HOSTS

    /** Convenience for the intent's data. */
    fun appLink(uri: Uri?, codes: () -> ShortLinkTable? = { null }): String? = appLink(uri?.toString(), codes)

    /**
     * The `wmkeyboard://` address [url] stands for, or null when it is not one
     * of our addresses or names nothing. [codes] is read only for a short link.
     */
    fun appLink(url: String?, codes: () -> ShortLinkTable? = { null }): String? =
        (open(url, codes) as? ShortLinks.Decoded.Link)?.link

    /**
     * What [url] opens: an address, [ShortLinks.Decoded.Newer] for a short
     * link made after this build's code list, or null when it is not ours.
     */
    fun open(url: String?, codes: () -> ShortLinkTable?): ShortLinks.Decoded? {
        val text = url?.trim().orEmpty()
        if (text.isEmpty()) return null
        val uri = runCatching { URI(text) }.getOrNull() ?: return null
        if (!uri.scheme.equals("https", ignoreCase = true)) return null
        if (HOSTS.none { uri.host.equals(it, ignoreCase = true) }) return null
        // "/open" and "/open/" carry a whole address. Anything deeper, and a
        // path that starts with a capital letter or is one of the four small
        // ones, is a short link or nothing: the manifest claims those and no
        // other page of the site.
        val path = uri.rawPath.orEmpty().trimEnd('/')
        if (!path.equals(PATH, ignoreCase = true)) {
            val segments = ShortLinks.segments(uri.rawPath.orEmpty()) ?: return null
            ShortLinks.shared(segments.singleOrNull())?.let {
                return ShortLinks.Decoded.Link(ShareLink.appLink(it.word, uri.rawFragment.orEmpty()))
            }
            val table = codes() ?: return null
            return ShortLinks.decode(segments, uri.rawQuery.orEmpty(), table, uri.rawFragment.orEmpty())
        }
        return longForm(text, uri)?.let { ShortLinks.Decoded.Link(it) }
    }

    /** The address an `/open/` page carries in its fragment or its query. */
    private fun longForm(text: String, uri: URI): String? {
        // The address rides in the fragment, which never leaves the browser on
        // the web side and rides along in the intent on this one. [URI] hands
        // it back percent-decoded, which is what the page's own reader does.
        uri.fragment?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }

        val query = text.substringAfter('?', "").substringBefore('#')
        query.param("link")?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }

        // A route may be named and empty ("the home list"), so its presence is
        // what counts, not its content. A setting on its own names no screen.
        val route = query.param("route")
        val setting = query.param("setting")?.takeIf { it.isNotEmpty() }
        // Handed on as written: SettingsDeepLink reads it, and refuses
        // anything that is not a version, so it needs no escaping either.
        val since = query.param(SettingsDeepLink.SINCE_PARAM)?.takeIf { it.isNotEmpty() }
            ?.let { "${SettingsDeepLink.SINCE_PARAM}=$it" }
        if (route != null || setting != null) {
            if (route.isNullOrEmpty() && setting != null) {
                return "${SettingsDeepLink.SCHEME}://${SettingsDeepLink.SETTING_HOST}/$setting" +
                    since?.let { "?$it" }.orEmpty()
            }
            return buildString {
                append(SettingsDeepLink.SCHEME).append("://").append(SettingsDeepLink.SCREEN_HOST)
                if (!route.isNullOrEmpty()) append('/').append(route.trim('/'))
                // The name is [a-z0-9_] or it is refused downstream, so it
                // needs no escaping, and escaping it would only risk a '+'
                // where the reader expects a space.
                val params = listOfNotNull(setting?.let { "${SettingsDeepLink.SETTING_PARAM}=$it" }, since)
                if (params.isNotEmpty()) append('?').append(params.joinToString("&"))
            }
        }

        val repo = query.param("repo")?.takeIf { it.isNotEmpty() }
        val id = query.param("id")?.takeIf { it.isNotEmpty() }
        if (repo != null) {
            val url = URLEncoder.encode(repo, "UTF-8")
            return when (id) {
                null -> "${AddonDeepLink.SCHEME}://repo?url=$url"
                else -> "${AddonDeepLink.SCHEME}://addon?repo=$url&id=${URLEncoder.encode(id, "UTF-8")}"
            }
        }
        if (query.has("addons")) return "${AddonDeepLink.SCHEME}://addons"
        return null
    }

    /**
     * One query parameter out of a raw `a=1&b=2` string, percent-decoded, or
     * null when the name is absent. A name present with no value reads as
     * empty rather than absent, which is the difference between "the home
     * list" and "no screen named".
     */
    private fun String.param(name: String): String? {
        for (pair in split('&')) {
            if (pair.isEmpty()) continue
            val key = pair.substringBefore('=')
            if (key != name) continue
            val value = pair.substringAfter('=', "")
            return runCatching { URLDecoder.decode(value, "UTF-8") }.getOrDefault("")
        }
        return null
    }

    /** Whether a bare `?addons` style flag is present. */
    private fun String.has(name: String): Boolean =
        split('&').any { it.substringBefore('=') == name }
}
