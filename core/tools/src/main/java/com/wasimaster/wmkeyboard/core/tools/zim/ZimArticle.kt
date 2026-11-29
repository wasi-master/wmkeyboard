package com.wasimaster.wmkeyboard.core.tools.zim

import java.io.ByteArrayOutputStream
import java.net.URLEncoder
import java.util.Locale

/**
 * A ZIM file's article as the Wikipedia tool shows one: plain text, the
 * headings as `== Heading ==` and the formulas as `\(TeX\)`, both the way
 * Wikipedia's own plain text comes ([com.wasimaster.wmkeyboard.core.tools.WikipediaClient.foldMath]).
 */
class ZimArticle(
    val title: String,
    /** What comes before the first heading. */
    val lead: String,
    /** The whole article, its lead included. */
    val text: String,
    val links: List<Link>,
    /** The page this was made from on the web, or blank when it does not say. */
    val url: String,
) {
    /** Another article of the same file. */
    data class Link(val title: String, val path: String)

    /** [link]'s page on the web, made the way a wiki makes its addresses; blank when this page's own is no wiki's. */
    fun urlOf(link: Link): String {
        val wiki = url.substringBefore("/wiki/", "")
        if (wiki.isEmpty()) return ""
        return "$wiki/wiki/" + URLEncoder.encode(link.path.replace(' ', '_'), "UTF-8").replace("%2F", "/")
    }

    companion object {
        /**
         * Reads [page], taking up to [maxLinks] links. [namespacedLinks] is
         * [ZimFile.linksNameNamespace].
         *
         * The page is text to read and nothing else: a script in it is
         * skipped like any other part that is not text, never run, and no
         * picture or style it names is fetched. One pass from start to end,
         * so a page made to be slow to read is no slower than any other its
         * size.
         */
        fun read(page: ZimFile.Page, namespacedLinks: Boolean, maxLinks: Int): ZimArticle =
            ZimHtmlReader(page, namespacedLinks, maxLinks).read()

        /**
         * The path in the file that [href], on the page at [from], leads to;
         * null for one that leads out of the file or to something other than
         * a page.
         */
        internal fun linkPath(from: String, href: String, namespaced: Boolean): String? {
            val target = href.trim().substringBefore('#').substringBefore('?')
            val scheme = target.substringBefore(':', "").lowercase(Locale.ROOT)
            if (target.isEmpty() || target.startsWith("//") || scheme in OUTSIDE) return null
            val parts = ArrayList<String>()
            if (!target.startsWith('/')) {
                val base = if (namespaced) "A/$from" else from
                parts += base.split('/').dropLast(1)
            }
            for (part in target.trimStart('/').split('/')) {
                when (part) {
                    "", "." -> {}
                    ".." -> if (parts.isNotEmpty()) parts.removeAt(parts.lastIndex)
                    else -> parts += decodePercent(part)
                }
            }
            if (namespaced && (parts.isEmpty() || parts.removeAt(0) != "A")) return null
            val path = parts.joinToString("/")
            val extension = path.substringAfterLast('.', "").lowercase(Locale.ROOT)
            return path.takeIf { it.isNotEmpty() && it != from && extension !in NOT_PAGES }
        }

        private fun decodePercent(text: String): String {
            if ('%' !in text) return text
            val bytes = ByteArrayOutputStream(text.length)
            var at = 0
            while (at < text.length) {
                val encoded = text[at] == '%' && at + 2 < text.length
                val high = if (encoded) Character.digit(text[at + 1], 16) else -1
                val low = if (encoded) Character.digit(text[at + 2], 16) else -1
                if (high >= 0 && low >= 0) {
                    bytes.write(high * 16 + low)
                    at += 3
                } else {
                    val next = text.offsetByCodePoints(at, 1)
                    bytes.write(text.substring(at, next).toByteArray(Charsets.UTF_8))
                    at = next
                }
            }
            return bytes.toString("UTF-8")
        }

        private val OUTSIDE = setOf("http", "https", "mailto", "tel", "data", "javascript", "ftp", "geo", "file", "blob", "about")

        // Pictures and recordings only: "Node.js" is an article.
        private val NOT_PAGES = setOf(
            "png", "jpg", "jpeg", "gif", "svg", "webp", "pdf", "ogg", "oga", "ogv", "webm", "mp3", "mp4", "wav", "epub",
        )
    }
}

/** One page's HTML read into a [ZimArticle], a tag at a time. */
private class ZimHtmlReader(
    private val page: ZimFile.Page,
    private val namespacedLinks: Boolean,
    private val maxLinks: Int,
) {
    private val html = page.html
    private var at = 0

    /** The finished paragraphs, and the one being read. */
    private val paragraphs = ArrayList<String>()
    private val line = StringBuilder()
    private var length = 0

    /** What wiki pages are stamped with at the end: where they are from and under what licence. */
    private val notice = StringBuilder()
    private var inNotice = false

    private val links = LinkedHashMap<String, ZimArticle.Link>()
    private var url = ""
    private var pre = 0

    /** The level of the heading being read, or 0. */
    private var heading = 0

    /** A formula's text was just taken, so the picture of it that follows is the same one. */
    private var formulaTaken = false

    fun read(): ZimArticle {
        while (at < html.length && length < MAX_TEXT) {
            val tag = html.indexOf('<', at)
            if (tag < 0) {
                text(html.substring(at))
                break
            }
            if (tag > at) text(html.substring(at, tag))
            at = tag
            markup()
        }
        endParagraph()
        val kept = withoutEmptySections()
        val note = notice.toString().trim()
        return ZimArticle(
            title = page.title,
            // A page that opens with a heading, as a dictionary's does, has no lead: its first words are taken.
            lead = leadOf(kept.takeWhile { levelOf(it) == 0 }.ifEmpty { kept }),
            text = (if (note.isEmpty()) kept else kept + note).joinToString("\n\n"),
            links = links.values.toList(),
            url = url,
        )
    }

    /** The lead's first paragraphs, up to about what Wikipedia calls a summary. */
    private fun leadOf(lead: List<String>): String {
        val out = StringBuilder()
        for (paragraph in lead) {
            if (out.isNotEmpty()) {
                if (out.length + paragraph.length > LEAD) break
                out.append("\n\n")
            }
            out.append(paragraph)
        }
        return out.toString()
    }

    /** [paragraphs] without a heading over nothing, such as References once its list is gone. */
    private fun withoutEmptySections(): List<String> {
        val kept = ArrayList<String>(paragraphs.size)
        for (paragraph in paragraphs.asReversed()) {
            val level = levelOf(paragraph)
            // Nothing under it: the end, or a heading no deeper than itself, comes next.
            if (level > 0 && (kept.isEmpty() || levelOf(kept.last()) in 1..level)) continue
            kept += paragraph
        }
        return kept.asReversed()
    }

    private fun levelOf(paragraph: String): Int =
        if (paragraph.startsWith("==") && paragraph.endsWith("==")) paragraph.indexOfFirst { it != '=' }.coerceAtLeast(0) else 0

    // -------------------------------------------------------------- markup

    private fun markup() {
        if (html.startsWith("<!--", at)) {
            val end = html.indexOf("-->", at + 4)
            val comment = html.substring(at + 4, if (end < 0) html.length else end).trim()
            at = if (end < 0) html.length else end + 3
            if (comment == "htdig_noindex") {
                endParagraph()
                inNotice = true
            } else if (comment == "/htdig_noindex") {
                inNotice = false
            }
            return
        }
        val closing = html.startsWith("</", at)
        val nameAt = if (closing) at + 2 else at + 1
        if (nameAt >= html.length || !(html[nameAt].isLetter() || html[nameAt] == '!' || html[nameAt] == '?')) {
            text("<")
            at++
            return
        }
        val end = tagEnd(nameAt)
        var nameEnd = nameAt
        while (nameEnd < end && (html[nameEnd].isLetterOrDigit())) nameEnd++
        val name = html.substring(nameAt, nameEnd).lowercase(Locale.ROOT)
        val attributes = html.substring(nameEnd, end)
        at = minOf(end + 1, html.length)
        if (closing) close(name) else open(name, attributes)
    }

    /** The `>` that ends the tag starting before [from], past any inside quotes. */
    private fun tagEnd(from: Int): Int {
        var quote = '\u0000'
        for (i in from until html.length) {
            val c = html[i]
            when {
                quote != '\u0000' -> if (c == quote) quote = '\u0000'
                c == '>' -> return i
                (c == '"' || c == '\'') && i > 0 && html[i - 1] == '=' -> quote = c
            }
        }
        return html.length
    }

    private fun open(name: String, attributes: String) {
        if (name == "math") {
            attribute(attributes, "alttext")?.let(::formula)
            skip(name)
            return
        }
        if (name in SKIPPED || isHidden(name, attributes)) {
            if (!attributes.endsWith("/")) skip(name)
            return
        }
        when (name) {
            "img" -> if (attribute(attributes, "class").orEmpty().contains("mwe-math")) {
                if (!formulaTaken) attribute(attributes, "alt")?.let(::formula)
                formulaTaken = false
            }
            "link" -> if (attribute(attributes, "rel").equals("canonical", ignoreCase = true)) {
                val address = attribute(attributes, "href").orEmpty()
                if (address.startsWith("https://") || address.startsWith("http://")) url = address
            }
            "a" -> link(attributes)
            "br" -> newLine()
            "li" -> {
                newLine()
                if (line.isEmpty() || line.endsWith("\n")) line.append(BULLET)
            }
            "td", "th" -> if (line.isNotEmpty() && !line.endsWith("\n")) line.append(" | ")
            "tr", "dt", "dd" -> newLine()
            "pre" -> {
                endParagraph()
                pre++
            }
            "h1", "h2", "h3", "h4", "h5", "h6" -> {
                endParagraph()
                heading = name[1] - '0'
            }
            // A list item whose text is in a block of its own keeps its bullet.
            in BLOCKS -> if (!line.endsWith(BULLET)) endParagraph()
        }
    }

    private fun close(name: String) {
        when (name) {
            "h1", "h2", "h3", "h4", "h5", "h6" -> endHeading()
            "pre" -> {
                endParagraph()
                if (pre > 0) pre--
            }
            in BLOCKS -> endParagraph()
        }
    }

    /** Past the end of the [name] just opened, the ones inside it included. */
    private fun skip(name: String) {
        // What these hold is not markup, so the first closing tag ends them.
        val raw = name == "script" || name == "style"
        var depth = 1
        while (depth > 0) {
            val tag = html.indexOf('<', at)
            if (tag < 0) {
                at = html.length
                return
            }
            val closing = html.startsWith("</", tag)
            val nameAt = if (closing) tag + 2 else tag + 1
            at = nameAt
            if (!html.startsWith(name, nameAt, ignoreCase = true)) continue
            val after = nameAt + name.length
            if (after < html.length && html[after].isLetterOrDigit()) continue
            if (!closing && raw) continue
            val end = tagEnd(after)
            at = minOf(end + 1, html.length)
            if (closing) depth-- else if (html[end.coerceAtMost(html.length) - 1] != '/') depth++
        }
    }

    private fun isHidden(name: String, attributes: String): Boolean {
        if (name !in CAN_HIDE || attributes.isBlank()) return false
        val classes = attribute(attributes, "class").orEmpty()
        if (classes.split(' ').any { it in SKIPPED_CLASSES }) return true
        if (attribute(attributes, "role") == "navigation") return true
        val style = attribute(attributes, "style") ?: return false
        return style.replace(" ", "").contains("display:none", ignoreCase = true)
    }

    private fun attribute(attributes: String, name: String): String? {
        var from = 0
        while (true) {
            val found = attributes.indexOf(name, from, ignoreCase = true)
            if (found < 0) return null
            from = found + name.length
            if (found > 0 && !attributes[found - 1].isWhitespace() && attributes[found - 1] !in "\"'/") continue
            var i = from
            while (i < attributes.length && attributes[i].isWhitespace()) i++
            if (i >= attributes.length || attributes[i] != '=') continue
            i++
            while (i < attributes.length && attributes[i].isWhitespace()) i++
            if (i >= attributes.length) return ""
            val quote = attributes[i]
            if (quote == '"' || quote == '\'') {
                val end = attributes.indexOf(quote, i + 1)
                return decode(attributes.substring(i + 1, if (end < 0) attributes.length else end))
            }
            var end = i
            while (end < attributes.length && !attributes[end].isWhitespace()) end++
            return decode(attributes.substring(i, end))
        }
    }

    private fun link(attributes: String) {
        if (inNotice || links.size >= maxLinks) return
        val path = ZimArticle.linkPath(page.path, attribute(attributes, "href") ?: return, namespacedLinks) ?: return
        if (path in links) return
        val title = attribute(attributes, "title")?.trim().orEmpty()
            .ifEmpty { path.substringAfterLast('/').removeSuffix(".html").replace('_', ' ') }
        links[path] = ZimArticle.Link(title, path)
    }

    // ---------------------------------------------------------------- text

    private fun text(raw: String) {
        val text = decode(raw)
        if (text.isNotBlank()) formulaTaken = false
        val into = if (inNotice) notice else line
        if (pre > 0 && !inNotice) {
            into.append(text)
            length += text.length
            return
        }
        for (c in text) {
            if (c == ' ' || c == '\n' || c == '\t' || c == '\r' || c == '\u00A0') {
                if (into.isNotEmpty() && into.last() != ' ' && into.last() != '\n') into.append(' ')
            } else {
                into.append(c)
                length++
            }
        }
    }

    private fun formula(alt: String) {
        var tex = alt.trim()
        if (tex.startsWith(DISPLAY_STYLE) && tex.endsWith("}")) tex = tex.removePrefix(DISPLAY_STYLE).removeSuffix("}").trim()
        formulaTaken = true
        if (tex.isEmpty() || inNotice) return
        line.append("\\(").append(tex.replace('\n', ' ')).append("\\)")
        length += tex.length
    }

    private fun newLine() {
        if (line.isNotEmpty()) line.append('\n')
    }

    private fun endParagraph() {
        if (inNotice) {
            if (notice.isNotEmpty() && !notice.endsWith(" ")) notice.append(' ')
            return
        }
        if (heading > 0) {
            // A block inside a heading does not end it.
            if (line.isNotEmpty() && !line.endsWith(" ")) line.append(' ')
            return
        }
        val text = take()
        // A bullet with nothing after it was a list of pictures.
        if (text.any { it.isLetterOrDigit() }) addParagraph(text)
    }

    /** Adds [text], in pieces where it is longer than one block of text on the panel should be. */
    private fun addParagraph(text: String) {
        var from = 0
        while (text.length - from > LONGEST_PARAGRAPH) {
            val limit = from + LONGEST_PARAGRAPH
            val cut = sequenceOf('\n', ' ').map { text.lastIndexOf(it, limit) }.firstOrNull { it > from + LONGEST_PARAGRAPH / 2 }
                ?: if (text[limit].isLowSurrogate()) limit - 1 else limit
            paragraphs += text.substring(from, cut).trim()
            from = cut
        }
        paragraphs += text.substring(from).trim()
    }

    private fun endHeading() {
        if (heading == 0) return
        val level = heading
        heading = 0
        val text = take().replace('\n', ' ')
        if (text.isEmpty() || inNotice) return
        // The page's title, which the panel shows over the article.
        if (level == 1 && paragraphs.isEmpty()) return
        val marks = "=".repeat(maxOf(level, 2))
        paragraphs += "$marks $text $marks"
    }

    private fun take(): String {
        // A blank line inside would be read as two paragraphs.
        val text = line.lineSequence().map { it.trimEnd() }.filter { it.isNotBlank() && it.trim() != BULLET.trim() }.joinToString("\n")
        line.setLength(0)
        return if (pre > 0) text else text.trim()
    }

    private fun decode(text: String): String {
        if ('&' !in text) return text
        val out = StringBuilder(text.length)
        var at = 0
        while (at < text.length) {
            val c = text[at]
            var end = at + 1
            if (c == '&') while (end < text.length && end <= at + LONGEST_ENTITY && text[end] != ';') end++
            val value = if (c == '&' && end > at + 1 && end < text.length && text[end] == ';') entity(text.substring(at + 1, end)) else null
            if (value == null) {
                out.append(c)
                at++
            } else {
                out.append(value)
                at = end + 1
            }
        }
        return out.toString()
    }

    private fun entity(name: String): String? {
        if (name[0] != '#') return ENTITIES[name]
        val code = if (name.startsWith("#x", ignoreCase = true)) name.drop(2).toIntOrNull(16) else name.drop(1).toIntOrNull()
        return code?.takeIf { it in 1..Character.MAX_CODE_POINT && it !in 0xD800..0xDFFF }?.let { String(Character.toChars(it)) }
    }

    private companion object {
        const val MAX_TEXT = 1_500_000
        const val LEAD = 1500
        const val LONGEST_PARAGRAPH = 3000
        const val BULLET = "• "
        const val LONGEST_ENTITY = 10
        const val DISPLAY_STYLE = "{\\displaystyle"

        val BLOCKS = setOf(
            "p", "div", "section", "article", "main", "header", "footer", "aside", "nav", "blockquote", "center",
            "ul", "ol", "dl", "table", "details", "summary", "figure", "figcaption", "hr", "address", "form", "body",
        )

        /** Parts of a page that are not its text. */
        val SKIPPED = setOf(
            "script", "style", "noscript", "template", "svg", "iframe", "object", "audio", "video", "canvas",
            "figure", "nav", "button", "select", "textarea", "title", "map",
        )

        /** What [SKIPPED_CLASSES] are looked for on. Nothing that may go without a closing tag, such as a list item. */
        val CAN_HIDE = setOf("div", "span", "table", "ol", "ul", "sup", "section", "aside", "footer", "header", "a", "dl", "ul")

        /** What wikis call the parts around an article: boxes, notes, contents, edit links, pictures. */
        val SKIPPED_CLASSES = setOf(
            "infobox", "infobox_v2", "infobox_v3", "navbox", "vertical-navbox", "navbox-styles", "sidebar", "sistersitebox",
            "ambox", "mbox-small", "metadata", "noprint", "hatnote", "shortdescription", "toc", "thumb", "gallery",
            "reference", "references", "reflist", "refbegin", "mw-references-wrap", "mw-editsection", "mw-empty-elt",
            "mw-cite-backlink", "catlinks", "printfooter", "mw-jump-link", "portalbox", "geo-nondefault", "Z3988",
        )

        val ENTITIES = mapOf(
            "nbsp" to "\u00A0", "amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'",
            "mdash" to "\u2014", "ndash" to "\u2013", "hellip" to "\u2026", "middot" to "\u00B7", "bull" to "\u2022",
            "rsquo" to "\u2019", "lsquo" to "\u2018", "ldquo" to "\u201C", "rdquo" to "\u201D", "laquo" to "\u00AB",
            "raquo" to "\u00BB", "minus" to "\u2212", "times" to "\u00D7", "divide" to "\u00F7", "deg" to "\u00B0",
            "plusmn" to "\u00B1", "frac12" to "\u00BD", "frac14" to "\u00BC", "frac34" to "\u00BE", "sup2" to "\u00B2",
            "sup3" to "\u00B3", "micro" to "\u00B5", "copy" to "\u00A9", "reg" to "\u00AE", "trade" to "\u2122",
            "euro" to "\u20AC", "pound" to "\u00A3", "yen" to "\u00A5", "cent" to "\u00A2", "sect" to "\u00A7",
            "para" to "\u00B6", "thinsp" to "\u2009", "ensp" to "\u2002", "emsp" to "\u2003", "shy" to "", "zwnj" to "\u200C",
            "zwj" to "\u200D", "lrm" to "\u200E", "rlm" to "\u200F",
        )
    }
}
