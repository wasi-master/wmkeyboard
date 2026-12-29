package com.wasimaster.wmkeyboard.app

import android.content.Context
import com.wasimaster.wmkeyboard.core.layout.LayoutFile
import com.wasimaster.wmkeyboard.core.settings.SettingCodes
import com.wasimaster.wmkeyboard.core.settings.SettingsBackup
import com.wasimaster.wmkeyboard.core.settings.SettingsLink
import com.wasimaster.wmkeyboard.core.snippets.SnippetFile
import com.wasimaster.wmkeyboard.core.theme.ThemeCodec
import java.io.ByteArrayOutputStream
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.Inflater
import kotlin.io.encoding.Base64

/**
 * A theme, a layout, snippets or changed settings as a link that holds the
 * thing itself: `https://wmkeyboard.app/<code>#<data>`.
 *
 * Everything after the `#` stays on the phone it is opened on. A browser never
 * sends it, so the site cannot see what was shared, and there is no upload, no
 * account and nothing to expire. In the app the same link reads
 * `wmkeyboard://share/theme?d=<data>`.
 *
 * What the data is, base64url without padding:
 *
 * - **Theme, layout, snippets**: a version byte, two bytes of the CRC-32 of the
 *   text, then the text of the export file as raw deflate. The deflate starts
 *   from a preset dictionary, `share/dictionary-<version>.txt`, which holds the
 *   words every such file repeats, so a theme with no pictures is a few hundred
 *   characters.
 * - **Settings**: [SettingsLink].
 *
 * ## Versions
 *
 * A link outlives the version that made it, in both directions. The text is
 * the export file's, whose readers already take files from older and newer
 * versions. A dictionary is never edited: one changed letter and every link
 * made with it opens as rubbish ([ShareLinkTest] pins it). A better one is
 * added under the next number, and an app without it says the link needs a
 * newer version ([Unpacked.Newer]).
 *
 * A link only brings something to look at. What it holds is shown first and
 * kept on a tap, the way a file is.
 */
object ShareLink {

    /** What a link can hold. [word] is its name in the link and in `link-codes.txt`, for good. */
    enum class Kind(val word: String, val extension: String) {
        THEME("theme", ThemeCodec.FILE_EXTENSION),
        LAYOUT("layout", LayoutFile.FILE_EXTENSION),
        SNIPPETS("snippets", SnippetFile.FILE_EXTENSION),
        SETTINGS("settings", ""),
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

    /** Accepted, which is more than made, so a later version may raise [MAX_LENGTH]. */
    private const val MAX_DATA = 16 * 1024

    /** More text than any link worth sending holds, and nothing to a phone. */
    private const val MAX_TEXT = 1024 * 1024

    /** The dictionary new links are packed with. */
    internal const val VERSION = 1

    /** First bytes a later version may use. Anything past them was never a version. */
    private const val LAST_VERSION = 31

    private const val HEADER = 3
    private const val BUFFER = 4096

    private val BASE64 = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT_OPTIONAL)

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
    fun webLink(shared: Shared, table: ShortLinkTable?): String? {
        val code = table?.index?.get("k ${shared.kind.word}")?.let(ShortLinks::codeFor)
        val link = if (code != null) {
            "$DOCS_URL/$code#${shared.data}"
        } else {
            "$DOCS_URL/open/#${appLink(shared.kind.word, shared.data)}"
        }
        return link.takeIf { it.length <= MAX_LENGTH }
    }

    /** [text] packed with dictionary [VERSION]. */
    fun pack(text: String, dictionary: ByteArray): String {
        val plain = text.toByteArray(Charsets.UTF_8)
        val out = ByteArrayOutputStream()
        out.write(VERSION)
        val sum = checksum(plain)
        out.write(sum shr 8)
        out.write(sum)
        val deflater = Deflater(Deflater.BEST_COMPRESSION, true)
        try {
            deflater.setDictionary(dictionary)
            deflater.setInput(plain)
            deflater.finish()
            val buffer = ByteArray(BUFFER)
            while (!deflater.finished()) out.write(buffer, 0, deflater.deflate(buffer))
        } finally {
            deflater.end()
        }
        return BASE64.encode(out.toByteArray())
    }

    /** What [data] holds. [dictionary] answers null for a version this build does not have. */
    fun unpack(data: String, dictionary: (Int) -> ByteArray?): Unpacked {
        val bytes = bytes(data) ?: return Unpacked.Damaged
        if (bytes.size <= HEADER) return Unpacked.Damaged
        val version = bytes[0].toInt() and 0xFF
        if (version == 0 || version > LAST_VERSION) return Unpacked.Damaged
        val words = dictionary(version) ?: return Unpacked.Newer
        val plain = inflate(bytes, words) ?: return Unpacked.Damaged
        val sum = ((bytes[1].toInt() and 0xFF) shl 8) or (bytes[2].toInt() and 0xFF)
        if (checksum(plain) != sum) return Unpacked.Damaged
        return Unpacked.Text(String(plain, Charsets.UTF_8))
    }

    fun packSettings(entries: List<SettingsBackup.Entry>, codes: SettingCodes): String? =
        SettingsLink.write(entries, codes)?.let(BASE64::encode)

    fun unpackSettings(data: String, codes: SettingCodes): SettingsLink.Read =
        bytes(data)?.let { SettingsLink.read(it, codes) } ?: SettingsLink.Read.Damaged

    /** The bytes of [data]. A chat app may have added a space or a full stop at either end. */
    private fun bytes(data: String): ByteArray? {
        val clean = data.trim { !it.isLetterOrDigit() && it != '-' && it != '_' }
        if (clean.isEmpty() || clean.length > MAX_DATA) return null
        return runCatching { BASE64.decode(clean) }.getOrNull()
    }

    private fun checksum(bytes: ByteArray): Int = (CRC32().apply { update(bytes) }.value and 0xFFFF).toInt()

    private fun inflate(bytes: ByteArray, dictionary: ByteArray): ByteArray? {
        val inflater = Inflater(true)
        try {
            inflater.setDictionary(dictionary)
            inflater.setInput(bytes, HEADER, bytes.size - HEADER)
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(BUFFER)
            while (!inflater.finished()) {
                val n = runCatching { inflater.inflate(buffer) }.getOrDefault(0)
                if (n == 0 && !inflater.finished()) return null
                out.write(buffer, 0, n)
                if (out.size() > MAX_TEXT) return null
            }
            return out.toByteArray()
        } finally {
            inflater.end()
        }
    }
}

/**
 * The bundled files [ShareLink] needs, read when a link is made or opened and
 * not kept: 32 KB of dictionary and 50 KB of table, a few times a year.
 */
internal object ShareLinkFiles {

    fun dictionary(context: Context, version: Int = ShareLink.VERSION): ByteArray? = runCatching {
        context.applicationContext.assets.open("share/dictionary-$version.txt").use { it.readBytes() }
    }.getOrNull()

    fun codes(context: Context): SettingCodes? = runCatching {
        context.applicationContext.assets.open(SettingCodes.ASSET).bufferedReader().use { it.readText() }
    }.getOrNull()?.let(SettingCodes::parse)
}
