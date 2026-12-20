package com.wasimaster.wmkeyboard.core.layout

import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The shipped typing-rule sets (#1493) against the layouts that name them: every
 * set parses and compiles with no rule left out, and every id a shipped layout
 * names is a set that ships.
 */
class SequenceRuleAssetsTest {

    private val dir = File("src/main/assets/sequence_rules")

    private val sets: Map<String, SequenceRuleSet> by lazy {
        (dir.listFiles().orEmpty().filter { it.name.endsWith(".json") }).associate { file ->
            val set = SequenceRuleSets.decode(file.readText())
            requireNotNull(set) { "${file.name} is not a rule set" }
            assertEquals("${file.name} id", file.name.removeSuffix(".json"), set.id)
            set.id to set
        }
    }

    @Test
    fun `every shipped set compiles whole`() {
        assertTrue("no sets found in $dir", sets.isNotEmpty())
        for ((id, set) in sets) {
            assertTrue("$id has a name", set.name.isNotBlank())
            assertTrue("$id has rules", set.sequenceRules.isNotEmpty())
            val problems = CompiledSequenceRules.compile(set.characterGroups, set.sequenceRules, id).problems
            assertEquals("$id problems", emptyList<SequenceRuleProblem>(), problems)
        }
    }

    @Test
    fun `every set a shipped layout names ships`() {
        val named = HashMap<String, MutableList<String>>()
        for (file in File("src/main/assets/layouts").listFiles().orEmpty()) {
            if (!file.name.endsWith(".wmlayout.json")) continue
            val layout = Json.parseToJsonElement(file.readText()) as JsonObject
            val ids = ((layout["layout"] as? JsonObject)?.get("ruleSets") as? JsonArray) ?: continue
            for (id in ids) named.getOrPut(id.jsonPrimitive.content) { mutableListOf() } += file.name
        }
        assertTrue("no layout names a set", named.isNotEmpty())
        for ((id, files) in named) assertTrue("$id named by ${files.take(3)} does not ship", id in sets)
        // The defaults the issue asked for are on.
        assertTrue("th_kedmanee" in named["thai"].orEmpty().joinToString())
        assertTrue("lo_lao" in named["lao"].orEmpty().joinToString())
    }

    /** SERA (mail, 2026-12-19): the vowel after a consonant makes the syllable. */
    @Test
    fun `sera vowels make the syllable after a consonant`() {
        val sera = sets.getValue("ethiopic_sera").let { CompiledSequenceRules.compile(it.characterGroups, it.sequenceRules, it.id) }
        val rules = CompiledSequenceRules.of(listOf(sera))!!
        // What the h key and the vowel keys type, one key at a time.
        assertEquals("ሀ", rules.run("ህአ").text)
        assertEquals("ሁ", rules.run("ህኡ").text)
        assertEquals("ሂ", rules.run("ህኢ").text)
        assertEquals("ሃ", rules.run("ህኣ").text)
        assertEquals("ሄ", rules.run("ህኢአ").text)
        assertEquals("ሆ", rules.run("ህኦ").text)
        assertEquals("ሰላም", rules.run("ስአልኣም").text)
        // u then a is the wa form; on its own a vowel stays a vowel.
        assertEquals("ሏ", rules.run("ልኡኣ").text)
        assertEquals("ቋ", rules.run("ቅኡኣ").text)
        assertEquals("ኣ", rules.run("ኣ").text)
    }

    /** Wakalito (#1898): each stroke key types 〚 and its full-width letter, and space makes the word. */
    @Test
    fun `wakalito strokes make the word on space`() {
        fun strokes(keys: String) = keys.map { "\u301a" + (it.code - 0x21 + 0xFF01).toChar() }.joinToString("")
        val latin = sets.getValue("wakalito").let { CompiledSequenceRules.compile(it.characterGroups, it.sequenceRules, it.id) }
        val words = CompiledSequenceRules.of(listOf(latin))!!
        assertEquals("kala ", words.run(strokes("re") + " ").text)
        assertEquals("pona ", words.run(strokes("t") + " ").text)
        assertEquals("toki pona ", words.run(strokes("ef") + " " + strokes("t") + " ").text)
        assertEquals("pona, ", words.run(strokes("t") + " " + strokes("g") + " ").text)
        // A run no rule knows stays for Backspace.
        assertEquals(strokes("6").take(1) + "\uff16\uff16\uff16 ", words.run(strokes("666") + " ").text)
        val glyphs = sets.getValue("wakalito_ucsur").let { CompiledSequenceRules.compile(it.characterGroups, it.sequenceRules, it.id) }
        assertEquals("\uDB86\uDD14", CompiledSequenceRules.of(listOf(glyphs))!!.run(strokes("re") + " ").text)
    }
}
