package com.wasimaster.wmkeyboard.core.tools

import com.wasimaster.wmkeyboard.core.endpoints.ServiceEndpoints
import com.wasimaster.wmkeyboard.core.tools.zim.ZimArticle
import com.wasimaster.wmkeyboard.core.tools.zim.ZimFile
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.IOException
import java.util.Locale
import kotlin.random.Random

/** The Wikimedia wikis Explore draws from. [id] is the wiki's domain, and how a Kiwix file's name starts. */
enum class WikiProject(val id: String) {
    WIKIPEDIA("wikipedia"),
    WIKISOURCE("wikisource"),
    WIKIBOOKS("wikibooks"),
    WIKTIONARY("wiktionary"),
}

/** What Explore can be asked for. [code] marks a topic's categories in [WikiTopicNames]. */
enum class WikiTopic(internal val code: Char) {
    ANY('*'),
    POETRY('P'),
    LOVE_POEMS('L'),
    TALES('T'),
    HISTORY('H'),
    SCIENCE('S'),
    PHILOSOPHY('F'),
    MYTHOLOGY('M'),
    BOOKS('B'),
    ART('A'),
}

/**
 * Pages picked at random for the Wikipedia tool's Explore (#2023), out of a
 * whole wiki or about one topic.
 *
 * On Wikipedia a topic is what Wikimedia's own classifier says an article is
 * about (`articletopic:`), which is the same in every language; the narrower
 * topics add their word in the wiki's language. Its categories are not used:
 * followed down, "Philosophy" soon holds minerals and kings. The other wikis
 * have no classifier and tidy categories, so there a topic is its category
 * with those under it (`deepcat:`), by the name it has on that wiki.
 *
 * A topic is offered only where one of the two can answer it.
 */
object WikiExplore {

    /** Nothing came up that can be read. */
    class NothingException : IOException()

    /** A page of a wiki other than Wikipedia, read whole. */
    class Page(val title: String, val url: String, val lead: String, val text: String, val links: List<String>)

    private val json = Json { ignoreUnknownKeys = true }

    /** The settings' free-text language as a wiki's subdomain. */
    private fun code(lang: String): String = lang.trim().lowercase(Locale.ROOT)

    /** Where [project] is, or null when the tool was pointed at a wiki that is not Wikimedia's, which has no sisters. */
    private fun base(project: WikiProject, lang: String): String? {
        val wikipedia = ServiceEndpoints.wikipedia(code(lang))
        return when {
            project == WikiProject.WIKIPEDIA -> wikipedia
            WIKIPEDIA_HOST !in wikipedia -> null
            else -> wikipedia.replace(WIKIPEDIA_HOST, ".${project.id}.org")
        }
    }

    /** The wikis there are in [lang]. */
    fun projects(lang: String): List<WikiProject> = WikiProject.entries.filter {
        it == WikiProject.WIKIPEDIA || (base(it, lang) != null && WikiTopicNames.of(it, code(lang)) != null)
    }

    /** What [project] can be asked for in [lang]. */
    fun topics(project: WikiProject, lang: String): List<WikiTopic> {
        val wikimedia = base(project, lang)?.contains(".${project.id}.org") == true
        return WikiTopic.entries.filter { it == WikiTopic.ANY || (wikimedia && queries(project, code(lang), it).isNotEmpty()) }
    }

    /** The searches that find [topic], any one of which will do. */
    internal fun queries(project: WikiProject, lang: String, topic: WikiTopic): List<String> {
        val words = WikiTopicNames.of(WikiProject.WIKIPEDIA, lang)
        val love = words?.names(LOVE)?.firstOrNull()
        if (project != WikiProject.WIKIPEDIA) {
            val names = WikiTopicNames.of(project, lang) ?: return emptyList()
            val own = names.names(topic.code).map { "deepcat:\"$it\"" }
            if (own.isNotEmpty() || topic != WikiTopic.LOVE_POEMS || love == null) return own
            // Few wikis keep love poems apart: the poems with the word in them.
            return names.names(WikiTopic.POETRY.code).map { "deepcat:\"$it\" $love" }
        }
        fun about(area: String, vararg codes: Char) =
            codes.flatMap { words?.names(it).orEmpty() }.map { "articletopic:$area $it" }
        return when (topic) {
            WikiTopic.ANY -> emptyList()
            WikiTopic.POETRY -> about("literature", POETRY)
            WikiTopic.LOVE_POEMS -> if (love == null) emptyList() else about("literature", POETRY).map { "$it $love" }
            WikiTopic.TALES -> about("literature", NOVEL, SHORT_STORY)
            WikiTopic.HISTORY -> listOf("articletopic:history")
            WikiTopic.SCIENCE -> SCIENCES.map { "articletopic:$it" }
            WikiTopic.PHILOSOPHY -> about("philosophy-and-religion", PHILOSOPHY)
            WikiTopic.MYTHOLOGY -> about("philosophy-and-religion", MYTHOLOGY)
            WikiTopic.BOOKS -> listOf("articletopic:books")
            WikiTopic.ART -> ARTS.map { "articletopic:$it" }
        }
    }

    /**
     * A few titles of [project] at random, about [topic]. Empty when there
     * are none. Several at once, since the wiki counts requests and each
     * page read is already one.
     */
    fun draw(project: WikiProject, lang: String, topic: WikiTopic, random: Random = Random.Default): List<String> {
        val base = base(project, lang) ?: return emptyList()
        if (topic == WikiTopic.ANY) {
            val url = "$base$API?action=query&list=random&format=json&rnnamespace=0&rnfilterredir=nonredirects&rnlimit=$BATCH"
            return parseTitles(WikipediaClient.fetch(url, API), "random")
        }
        for (query in queries(project, code(lang), topic).shuffled(random)) {
            val url = "$base$API?action=query&list=search&format=json&srnamespace=0&srprop=&srsort=random&srlimit=$BATCH" +
                "&srsearch=${ToolHttp.encode(query)}"
            val titles = parseTitles(WikipediaClient.fetch(url, API), "search")
            if (titles.isNotEmpty()) return titles
        }
        return emptyList()
    }

    internal fun parseTitles(body: String, list: String): List<String> =
        json.parseToJsonElement(body).jsonObject["query"]?.jsonObject?.get(list)?.jsonArray.orEmpty()
            .mapNotNull { it.jsonObject["title"]?.jsonPrimitive?.contentOrNull }

    /**
     * [title] of a wiki that is not Wikipedia. The page itself is read, not
     * the plain-text extract Wikipedia's articles come as: Wikisource gives
     * an empty one for most of its poems.
     */
    fun read(project: WikiProject, lang: String, title: String, maxLinks: Int): Page {
        val base = base(project, lang) ?: throw NothingException()
        val url = "$base$API?action=parse&format=json&formatversion=2&prop=text&redirects=1&disableeditsection=1&disabletoc=1" +
            "&page=${ToolHttp.encode(title)}"
        return parsePage(WikipediaClient.fetch(url, API), title, maxLinks) { address(base, it) }
    }

    internal fun parsePage(body: String, asked: String, maxLinks: Int, address: (String) -> String): Page {
        val parsed = json.parseToJsonElement(body).jsonObject["parse"]?.jsonObject ?: throw NothingException()
        val title = parsed["title"]?.jsonPrimitive?.contentOrNull ?: asked
        val html = parsed["text"]?.jsonPrimitive?.contentOrNull ?: throw NothingException()
        val article = ZimArticle.read(ZimFile.Page(ARTICLES + title.replace(' ', '_'), title, html), false, maxLinks)
        val links = article.links
            .filter { it.path.startsWith(ARTICLES) }
            .map { it.path.removePrefix(ARTICLES).replace('_', ' ') }
            .filter(::isContent)
        return Page(title, address(title), article.lead, article.text, links)
    }

    private fun address(base: String, title: String) = "$base/$ARTICLES${ToolHttp.encode(title.replace(' ', '_'))}"

    /** The address of [title] on [project]. */
    fun url(project: WikiProject, lang: String, title: String): String = base(project, lang)?.let { address(it, title) }.orEmpty()

    /** Whether [title] is a page to read, and not one of the wiki's own such as `File:` or `Help:`. */
    internal fun isContent(title: String): Boolean = !NAMESPACED.containsMatchIn(title)

    private val NAMESPACED = Regex("^[^\\s:/]+:\\S")

    private const val WIKIPEDIA_HOST = ".wikipedia.org"
    private const val API = "/w/api.php"
    private const val ARTICLES = "wiki/"
    private const val BATCH = 8

    /** The words of [WikiTopicNames], kept with Wikipedia's names. */
    private const val POETRY = 'p'
    private const val LOVE = 'l'
    private const val NOVEL = 'n'
    private const val SHORT_STORY = 's'
    private const val PHILOSOPHY = 'f'
    private const val MYTHOLOGY = 'm'

    // One at a time: asked for all of science at once, half of it is beetles.
    private val SCIENCES = listOf(
        "physics", "chemistry", "biology", "space", "mathematics", "earth-and-environment", "medicine-and-health",
    )
    private val ARTS = listOf("visual-arts", "architecture", "music", "performing-arts", "fashion")
}
