package com.wasimaster.wmkeyboard.core.emoji

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The packed emoji tables against the plain maps they stand for, over
 * everything the app ships: a packed table that answers one word differently
 * is a wrong or a missing emoji on the strip.
 */
class PackedEmojiTablesTest {

    private val assets = File("../../app/src/main/assets/emoji")

    /** The data rows of a shipped table, split at their tabs. */
    private fun rows(name: String): List<List<String>> =
        File(assets, name).readLines().filter { it.isNotBlank() && !it.startsWith("# ") }.map { it.split('\t') }

    private val catalog = EmojiCatalog.load(File(assets, "catalog.tsv").inputStream())
    private val shortcodes = EmojiShortcodes.load(File(assets, "shortcodes.tsv").inputStream())
    private val triggers = EmojiTriggers.load(File(assets, "triggers.tsv").inputStream())

    private val codeMap = rows("shortcodes.tsv").associate { it[0] to it[1].trim() }
    private val triggerMap = rows("triggers.tsv").associate { row -> row[0] to row[1].split(',').map { it.trim() } }
    private val keywordMap = HashMap<String, LinkedHashSet<String>>().also { map ->
        for (entry in catalog) {
            if (entry.parent == null) for (word in entry.keywords) map.getOrPut(word) { LinkedHashSet() }.add(entry.emoji)
        }
    }

    /** Every word any table knows, each with a letter gone and with one too many. */
    private val words: List<String> = (keywordMap.keys + triggerMap.keys + codeMap.keys).let { known ->
        (known + known.map { it.dropLast(1) } + known.map { it + "q" } + listOf("", "\u0000", "\uFFFF", "😀")).distinct()
    }

    @Test fun suggesterAnswersLikeTheMaps() {
        val suggester = EmojiSuggester(catalog, triggers, shortcodes)
        fun layers(word: String): Set<String> {
            val found = LinkedHashSet(EmojiSuggester.TRIGGERS[word].orEmpty())
            if (word in EmojiSuggester.FUNCTION_WORDS) return found
            found.addAll(triggerMap[word].orEmpty())
            if (word.length >= 3) codeMap[word]?.let(found::add)
            found.addAll(keywordMap[word].orEmpty())
            return found
        }
        for (word in words) {
            // A lone letter is no word, and a plural falls back to its singular; EmojiSuggesterTest has both.
            if (word != word.trim().lowercase() || word.length < 2) continue
            val singular = word.length >= 4 && word.endsWith("s")
            for (limit in listOf(4, Int.MAX_VALUE)) {
                val want = layers(word)
                if (want.size < limit && singular) want as LinkedHashSet += layers(word.dropLast(1))
                assertEquals(word, want.take(limit), suggester.suggest(word, limit = limit))
            }
        }
    }

    @Test fun triggersAndShortcodesAnswerLikeTheMaps() {
        for (word in words) {
            val key = word.trim().lowercase()
            assertEquals(word, triggerMap[key].orEmpty(), triggers.of(word))
            assertEquals(word, codeMap[EmojiShortcodes.normalize(word)], shortcodes.exact(word))
        }
    }

    /** Every prefix of every shortcode, in the order a scan of the whole table would put them. */
    @Test fun shortcodePrefixesAnswerLikeTheMap() {
        val prefixes = codeMap.keys.flatMapTo(LinkedHashSet()) { code -> (1..code.length).map(code::take) }
        for (prefix in prefixes + listOf("~", "é", "zzz", "\u0001")) {
            val names = codeMap.keys.filter { it.startsWith(prefix) }.sortedWith(compareBy({ it.length }, { it }))
            assertEquals(prefix, names, shortcodes.namesWithPrefix(prefix, Int.MAX_VALUE))
            assertEquals(prefix, names.take(5), shortcodes.namesWithPrefix(prefix, 5))
            val faces = names.map(codeMap::getValue).distinct()
            assertEquals(prefix, faces, shortcodes.prefix(prefix, Int.MAX_VALUE))
            assertEquals(prefix, faces.take(5), shortcodes.prefix(prefix, 5))
        }
    }

    @Test fun packedCatalogIsTheCatalogWithoutItsKeywords() {
        val plain = catalog.map { it.copy(keywords = emptyList()) } +
            EmojiEntry("🫩", "added", emptyList(), parent = "not in the catalog", name = "two\nlines")
        val packed = PackedEmojiCatalog.of(plain)
        assertEquals(plain.size, packed.size)
        assertEquals(plain, packed.toList())
        assertEquals(plain.map { it.emoji }, packed.emoji())
        for (i in plain.indices) assertEquals(plain[i], packed.entryAt(i))
        // What the panel keys its tabs and grids on.
        assertSame(packed[0], packed[0])
        packed.release()
        assertEquals(plain, packed.toList())
        assertEquals(plain, packed.decoded())
        assertEquals(packed, PackedEmojiCatalog.of(plain))
        assertNotEquals(packed, PackedEmojiCatalog.of(plain.dropLast(1)))
        assertTrue(PackedEmojiCatalog.EMPTY.isEmpty())
        val children = plain.filter { it.parent != null }.groupBy({ it.parent!! }, { it.emoji })
        assertEquals(children, EmojiDefaultFace.children(packed))
    }

    @Test fun variantsAnswerLikeTheirFileAlsoAfterARelease() {
        val index = EmojiVariantIndex.load(File(assets, "variants.tsv").inputStream())
        val byBase = rows("variants.tsv").groupBy({ it[0] }, { it[1] to it[2] })
        repeat(2) {
            for ((base, sequences) in byBase) {
                val byTones = sequences.toMap()
                assertTrue(base, index.hasTones(base))
                assertEquals(base, sequences.any { (tones, _) -> ',' in tones }, index.hasDualTones(base))
                assertEquals(base, (1..5).mapNotNull { byTones["$it"] }, index.uniformVariants(base))
                for (left in 1..5) {
                    for (right in 1..5) {
                        val want = byTones[if (left == right) "$left" else "$left,$right"]
                        assertEquals(base, want, index.tonedPair(base, left, right))
                    }
                }
            }
            assertFalse(index.hasTones("🔥"))
            assertTrue(index.isWarm)
            index.release()
            assertFalse(index.isWarm)
        }
        index.warm()
        assertTrue(index.isWarm)
    }

    @Test fun everyPublishedAnimationIsFoundByItsEmoji() {
        val published = rows("animated.txt").map { it[0].trim() }.filterNot { it.startsWith("#") }
        val animated = AnimatedEmoji.load(File(assets, "animated.txt").inputStream())
        for (code in published) {
            val emoji = code.split('_').joinToString("") { String(Character.toChars(it.toInt(16))) }
            assertEquals(code, animated.keyFor(emoji))
        }
    }

    @Test fun packNamesReadTheSameAfterARelease() {
        val table = catalog.filter { it.name != null }.associate { it.emoji to it.name!! }
        val file = table.entries.joinToString("\n") { (emoji, name) -> "$emoji\tword\t$name" }
        val pack = EmojiKeywordPack.load(file.byteInputStream(), "en")
        val names = EmojiKeywordPack.namesByLanguage(listOf(pack))
        repeat(2) {
            val english = names.getValue("en")
            for ((emoji, name) in table) assertEquals(name, english[emoji])
            assertNull(english["not an emoji"])
            assertEquals(table.size, english.size)
            assertEquals(table, english.toMap())
            EmojiKeywordPack.releaseNames(names)
        }
        assertEquals(names, EmojiKeywordPack.namesByLanguage(listOf(pack)))
    }

    /** The keyboard's search reads its catalog when it builds its index, and holds none of it. */
    @Test fun searchReadsTheCatalogAgainAfterARelease() {
        var reads = 0
        val search = EmojiSearch(shortcodes, stem = null) {
            reads++
            catalog
        }
        val plain = EmojiSearch(catalog, shortcodes)
        assertEquals(0, reads)
        repeat(2) { round ->
            for (query in listOf("cat", "hapy", "joy", "red heart", "হাসি", "face_with")) {
                assertEquals(query, plain.search(query), search.search(query))
                assertEquals(query, plain.completions(query.take(2)), search.completions(query.take(2)))
            }
            assertEquals(round + 1, reads)
            search.release()
        }
        val cat = search.search("cat").first()
        assertEquals(catalog.first { it.emoji == cat.emoji }.copy(keywords = emptyList()), cat)
    }
}
