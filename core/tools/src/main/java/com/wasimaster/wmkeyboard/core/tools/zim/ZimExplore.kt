package com.wasimaster.wmkeyboard.core.tools.zim

import com.wasimaster.wmkeyboard.core.tools.WikiExplore
import com.wasimaster.wmkeyboard.core.tools.WikiProject
import com.wasimaster.wmkeyboard.core.tools.WikiTopic
import com.wasimaster.wmkeyboard.core.tools.WikiTopicNames
import kotlin.random.Random

/**
 * Explore (#2023) in an offline file: any article, or one of a topic where
 * the file has the wiki's category pages. Kiwix's files have them since
 * version 2 of the program that makes them; an older one says nothing about
 * what an article is about, so it is offered no topics.
 */
internal class ZimExplore(private val zim: ZimFile) {

    /** The names a Kiwix file's topics go by, from the wiki and language it is named after: `wikisource_es_all`. */
    private val names: WikiTopicNames.Names?

    /** How a category's path starts, `Categoría:`; null when the file's wiki is not a known one. */
    private val prefix: String?

    init {
        val parts = zim.info().name.lowercase().split('_')
        val project = WikiProject.entries.firstOrNull { it.id == parts.first() }
        val lang = parts.getOrNull(1).orEmpty()
        names = project?.let { WikiTopicNames.of(it, lang) }
        val category = WikiTopicNames.of(WikiProject.WIKIPEDIA, lang)?.names(CATEGORY)?.firstOrNull()
        prefix = if (names == null || category == null) null else category.replace(' ', '_') + ":"
    }

    fun topics(): List<WikiTopic> = WikiTopic.entries.filter { it == WikiTopic.ANY || categories(it).isNotEmpty() }

    /** The path of an article about [topic], or null when none came up. */
    fun random(topic: WikiTopic, random: Random = Random.Default): String? {
        if (topic == WikiTopic.ANY) return zim.random(random) { !it.startsWith(PARTS) && (prefix == null || !it.startsWith(prefix)) }
        val categories = categories(topic)
        if (categories.isEmpty()) return null
        repeat(TRIES) { walk(categories.random(random), random)?.let { return it } }
        return null
    }

    /** The paths of [topic]'s categories that the file has. */
    private fun categories(topic: WikiTopic): List<String> {
        val before = prefix ?: return emptyList()
        return names?.names(topic.code).orEmpty().map { before + it.replace(' ', '_') }.filter(zim::has)
    }

    /** From the category at [start] down to one of its articles, a step at random each time. */
    private fun walk(start: String, random: Random): String? {
        val category = prefix ?: return null
        var at = start
        repeat(DEPTH) {
            val next = members(at, random).filter { it.startsWith(category) || WikiExplore.isContent(it) }
                .randomOrNull(random) ?: return null
            if (!next.startsWith(category)) return next.takeIf(zim::has)
            at = next
        }
        return null
    }

    /**
     * What the category at [path] lists. One with more than fits a page has
     * the rest in numbered parts, of which one is taken at random.
     */
    private fun members(path: String, random: Random): List<String> {
        var last = 1
        while (last < MAX_PARTS && zim.has(part(path, last + 1))) last++
        val from = if (last == 1) path else part(path, random.nextInt(1, last + 1))
        return linksOf(from).ifEmpty { if (from == path) emptyList() else linksOf(path) }
    }

    private fun linksOf(path: String): List<String> = try {
        ZimArticle.read(zim.page(path), zim.linksNameNamespace, MAX_MEMBERS).links.map { it.path }
    } catch (_: ZimNotFoundException) {
        emptyList()
    } catch (_: ZimTooLargeException) {
        emptyList()
    }

    private fun part(path: String, number: Int) = "$PARTS${path}_pages_$number"

    private companion object {
        /** Marks the word for "Category" in [WikiTopicNames]. */
        const val CATEGORY = 'c'
        const val PARTS = "_categories_partials_/"
        const val MAX_PARTS = 500
        const val MAX_MEMBERS = 500
        const val DEPTH = 5
        const val TRIES = 8
    }
}
