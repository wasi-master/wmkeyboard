package com.wasimaster.wmkeyboard.core.gesture

import com.wasimaster.wmkeyboard.core.input.composer.ConversionDictionary
import com.wasimaster.wmkeyboard.core.input.composer.KanaGlide
import com.wasimaster.wmkeyboard.core.input.composer.PinyinGlide
import com.wasimaster.wmkeyboard.core.prediction.ChildBuffer
import com.wasimaster.wmkeyboard.core.prediction.MappedTrie
import com.wasimaster.wmkeyboard.core.prediction.PackedTrie
import com.wasimaster.wmkeyboard.core.prediction.TrieWalker
import com.wasimaster.wmkeyboard.core.prediction.WordSource
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Swipe spellings kept beside their pack: the same trie from the file, and never another table's. */
class GlideSpellingsFileTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val file get() = File(folder.root, "glide.wmdict")

    private fun pinyin(vararg rows: String): PackedTrie =
        PackedTrie.of(PinyinGlide.spellings(ConversionDictionary.parse(rows.asSequence()), setOf("ni", "hao", "wo", "men")))

    private val chinese = pinyin("ni\t你\t900", "nihao\t你好\t800", "women\t我们\t5000", "hao\t好\t70000")

    private val japanese = PackedTrie.of(
        KanaGlide.spellings(
            ConversionDictionary.parse(sequenceOf("がっこう\t学校\t26742", "ぱん\tパン\t24500", "わたし\t私\t30000")),
            mapOf("わたし" to 216_000),
        ),
    )

    /** Every node a walk can reach, with all it can ask of it. */
    private fun nodes(source: WordSource): List<List<Any>> {
        val walker: TrieWalker = source.walkers().single()
        val out = ArrayList<List<Any>>()
        val todo = ArrayDeque(listOf(walker.root))
        while (todo.isNotEmpty()) {
            val node = todo.removeFirst()
            val children = ChildBuffer()
            val count = walker.childrenInto(node, children)
            out += listOf(
                node, walker.isWord(node), walker.frequency(node), walker.maxSubtree(node),
                List(count) { children.labels[it] to children.nodes[it] },
            )
            repeat(count) { todo += children.nodes[it] }
        }
        return out
    }

    @Test
    fun `the spellings read the same from the file`() {
        for ((name, trie) in listOf("zh" to chinese, "ja" to japanese)) {
            val file = File(folder.root, name)
            val saved = GlideSpellingsFile.load(file, "1") { GlideSpellingsFile.Built(trie) }
            val kept = GlideSpellingsFile.load(file, "1") { error("built twice") }
            for (source in listOf(saved, kept)) {
                assertTrue(source is MappedTrie)
                assertEquals(nodes(trie), nodes(source))
            }
        }
        // Reading, initials, and nothing left behind by the write.
        assertTrue(chinese.contains("nihao") && chinese.contains("nh"))
        assertEquals(setOf("zh", "zh.sig", "ja", "ja.sig"), folder.root.list().orEmpty().toSet())
    }

    @Test
    fun `another table's spellings are built again`() {
        GlideSpellingsFile.load(file, "1") { GlideSpellingsFile.Built(chinese) }
        val other = pinyin("wo\t我\t10")
        val rebuilt = GlideSpellingsFile.load(file, "2") { GlideSpellingsFile.Built(other) }
        assertEquals(nodes(other), nodes(rebuilt))
        assertEquals(nodes(other), nodes(GlideSpellingsFile.load(file, "2") { error("built twice") }))
        // A file cut short is no table either.
        file.writeBytes(file.readBytes().copyOf(60))
        assertEquals(nodes(other), nodes(GlideSpellingsFile.load(file, "2") { GlideSpellingsFile.Built(other) }))
    }

    @Test
    fun `half a build is used and not kept, and a full disk only means building again`() {
        assertSame(chinese, GlideSpellingsFile.load(file, "1") { GlideSpellingsFile.Built(chinese, whole = false) })
        assertFalse(file.exists())
        val nowhere = File(folder.root, "deleted/glide.wmdict")
        assertSame(chinese, GlideSpellingsFile.load(nowhere, "1") { GlideSpellingsFile.Built(chinese) })
        assertFalse(nowhere.parentFile?.exists() == true)
    }
}
