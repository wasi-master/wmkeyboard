package com.wasimaster.wmkeyboard.app

import android.content.Context
import com.wasimaster.wmkeyboard.core.layout.LayoutFile
import com.wasimaster.wmkeyboard.core.settings.SettingCodes
import com.wasimaster.wmkeyboard.core.settings.SettingsLink
import com.wasimaster.wmkeyboard.core.share.LinkCoder
import com.wasimaster.wmkeyboard.core.share.LinkJson
import com.wasimaster.wmkeyboard.core.share.LinkSeal
import com.wasimaster.wmkeyboard.core.snippets.SnippetFile
import com.wasimaster.wmkeyboard.core.theme.ThemeCodec

/**
 * A theme, a layout, snippets or changed settings as a link that holds the
 * thing itself: `https://wmkeyboard.app/t#<data>`.
 *
 * Everything after the `#` stays on the phone it is opened on. A browser never
 * sends it, so the site cannot see what was shared, and there is no upload, no
 * account and nothing to expire. In the app the same link reads
 * `wmkeyboard://share/theme?d=<data>`.
 *
 * Chats and QR codes want few characters, so the data is as small as this
 * could be made: [ShareTree] takes out of the export file what the other phone
 * can put back, [LinkJson] tells the rest as answers it could mostly guess, and
 * [LinkCoder] spends a character on every six bits that were not guessed. A
 * theme is a hundred characters or so. Settings go through [SettingsLink].
 *
 * ## Versions
 *
 * A link outlives the version that made it, in both directions. [LinkSeal] has
 * a bit for a later format, which an app that does not know it calls
 * [Unpacked.Newer]. This format never changes: not the walk, not the numbers in
 * it, and not a byte of the lessons under `assets/share/`
 * ([ShareLinkTest] pins them, and opens links that already went out).
 * Fields that came since are told by name, so a new field needs no new format,
 * and an app that has never heard of one reads past it the way it does in a file.
 *
 * A link only brings something to look at. What it holds is shown first and
 * kept on a tap, the way a file is.
 */
object ShareLink {

    /**
     * What a link can hold. [word] is its name in the app's own links and
     * [path] in the web ones, both for good. The manifest claims each [path].
     */
    enum class Kind(val word: String, val path: String, val extension: String, internal val root: String) {
        THEME("theme", "t", ThemeCodec.FILE_EXTENSION, "theme"),
        LAYOUT("layout", "l", LayoutFile.FILE_EXTENSION, "pack"),
        SNIPPETS("snippets", "n", SnippetFile.FILE_EXTENSION, "pack"),
        SETTINGS("settings", "s", "", ""),
    }

    /** A link's kind and its data, still packed. */
    data class Shared(val kind: Kind, val data: String)

    sealed interface Unpacked {
        data class Text(val text: String) : Unpacked

        /** Packed in a way only a later version knows. */
        data object Newer : Unpacked

        /** Cut short or mistyped on the way. */
        data object Damaged : Unpacked
    }

    const val HOST = "share"
    private const val DATA = "d"

    /**
     * The longest link made, with the address in it. Chat apps cut a message at
     * about four thousand characters, and half a link opens nothing. Past this
     * the thing is a file.
     */
    const val MAX_LENGTH = 4000

    /** A text this long, a picture mostly, is not going to fit, and finding that out would take a while. */
    private const val MAX_TEXT = 64 * 1024

    /** `wmkeyboard://share/theme?d=…`, or null for any other link. */
    fun parse(link: String?): Shared? {
        val prefix = "${SettingsDeepLink.SCHEME}://$HOST/"
        if (link == null || !link.startsWith(prefix, ignoreCase = true)) return null
        val word = link.substring(prefix.length).substringBefore('?').trimEnd('/')
        val kind = Kind.entries.firstOrNull { it.word.equals(word, ignoreCase = true) } ?: return null
        val data = link.substringAfter('?', "").split('&')
            .firstOrNull { it.startsWith("$DATA=") }?.substring(DATA.length + 1).orEmpty()
        return Shared(kind, data)
    }

    /** Whether [link] is a share link of a kind this version does not have. */
    fun isNewerKind(link: String?): Boolean =
        link != null && link.startsWith("${SettingsDeepLink.SCHEME}://$HOST/", ignoreCase = true) && parse(link) == null

    /** What [find] came across. */
    sealed interface Found {
        data class Here(val shared: Shared) : Found

        /** One of ours, made by a later version. */
        data object Newer : Found
    }

    /**
     * The first share link in [text], which is a message somebody pasted or
     * shared here with whatever words were around the link. Null when there is
     * none, and for this app's other links.
     */
    fun find(text: String, table: () -> ShortLinkTable?): Found? {
        for (match in ADDRESS.findAll(text)) {
            val link = when (val opened = WebOpenLink.open(match.value, table)) {
                is ShortLinks.Decoded.Link -> opened.link
                // A code past the end of the list, with data behind it.
                ShortLinks.Decoded.Newer -> if ('#' in match.value) return Found.Newer else null
                null -> match.value
            }
            parse(link)?.let { return Found.Here(it) }
            if (isNewerKind(link)) return Found.Newer
        }
        return null
    }

    private val ADDRESS = Regex("(?:https?|wmkeyboard)://[^\\s<>\"]+", RegexOption.IGNORE_CASE)

    fun appLink(word: String, data: String): String = "${SettingsDeepLink.SCHEME}://$HOST/$word?$DATA=$data"

    /** The link to send, or null when it would come out longer than [MAX_LENGTH]. */
    fun webLink(shared: Shared): String? =
        "$DOCS_URL/${shared.kind.path}#${shared.data}".takeIf { it.length <= MAX_LENGTH }

    /**
     * [text], an export file of [kind], as a link's data, or null when it is
     * too much for one. [lesson] is the kind's bundled file. Takes a moment:
     * the lesson is learnt first, and what was written is read back, so that a
     * link nobody could open is never sent.
     */
    fun pack(kind: Kind, text: String, lesson: ByteArray): String? {
        if (text.length > MAX_TEXT) return null
        val taught = LinkJson().apply { learn(lesson) }
        val tree = ShareTree(taught.defaults).tree(kind, text) ?: return null
        val body = taught.copy().write(kind.root, tree, MAX_LENGTH) ?: return null
        return LinkSeal.seal(body).takeIf { taught.read(kind.root, body) == tree }
    }

    /** What [data] holds, as the text of an export file of [kind]. */
    fun unpack(kind: Kind, data: String, lesson: ByteArray): Unpacked {
        val body = when (val opened = LinkSeal.open(data)) {
            is LinkSeal.Opened.Whole -> opened.body
            LinkSeal.Opened.Newer -> return Unpacked.Newer
            LinkSeal.Opened.Damaged -> return Unpacked.Damaged
        }
        val taught = LinkJson().apply { learn(lesson) }
        val defaults = taught.defaults
        val text = taught.read(kind.root, body)?.let { ShareTree(defaults).text(kind, it) }
        return if (text == null) Unpacked.Damaged else Unpacked.Text(text)
    }
}

/**
 * The bundled files [ShareLink] needs, read when a link is made or opened and
 * not kept: a few KB of lesson and 50 KB of table, a few times a year.
 */
internal object ShareLinkFiles {

    /** The lesson of format 1 for [kind], or null when it cannot be read. */
    fun lesson(context: Context, kind: ShareLink.Kind): ByteArray? = runCatching {
        context.applicationContext.assets.open("share/${kind.word}-1.bin").use { it.readBytes() }
    }.getOrNull()

    fun codes(context: Context): SettingCodes? = runCatching {
        context.applicationContext.assets.open(SettingCodes.ASSET).bufferedReader().use { it.readText() }
    }.getOrNull()?.let(SettingCodes::parse)
}
