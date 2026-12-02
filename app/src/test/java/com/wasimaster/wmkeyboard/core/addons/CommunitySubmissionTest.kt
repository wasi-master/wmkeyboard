package com.wasimaster.wmkeyboard.core.addons

import com.wasimaster.wmkeyboard.core.layout.LayoutFile
import com.wasimaster.wmkeyboard.core.share.RemixCredit
import com.wasimaster.wmkeyboard.core.theme.ThemeCodec
import com.wasimaster.wmkeyboard.core.theme.ThemeSpec
import com.wasimaster.wmkeyboard.core.vocab.VocabPack
import com.wasimaster.wmkeyboard.core.vocab.VocabPackFile
import com.wasimaster.wmkeyboard.core.vocab.VocabPackMeta
import com.wasimaster.wmkeyboard.core.vocab.VocabSense
import com.wasimaster.wmkeyboard.core.vocab.VocabWord
import java.net.URLDecoder
import java.util.zip.ZipInputStream
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The submission link and payload encoding the community repository's bot
 * reads. The vectors file is shared with the bot and was encoded by a
 * different implementation (Python's zlib), so decoding it here is what keeps
 * the two sides from drifting.
 */
class CommunitySubmissionTest {

    private fun fixture(name: String): String =
        checkNotNull(javaClass.classLoader?.getResourceAsStream("addons/$name")) {
            "missing test fixture addons/$name"
        }.use { it.readBytes().decodeToString() }

    private val fields = CommunitySubmission.Fields(name = "Night Owl", tags = listOf("dark", " blue ", "dark"))

    @Test
    fun `every shared vector decodes to its json or its bytes`() {
        val vectors = Json.parseToJsonElement(fixture("community-submission-vectors.json"))
            .jsonObject.getValue("vectors").jsonArray
        assertTrue(vectors.size >= 3)
        var binary = 0
        for (vector in vectors) {
            val v = vector.jsonObject
            val name = v.getValue("name").jsonPrimitive.content
            val encoded = v.getValue("encoded").jsonPrimitive.content
            val json = v["json"]?.jsonPrimitive?.content
            if (json != null) {
                assertEquals(name, json, CommunitySubmission.decodePayload(encoded))
                assertEquals(name, json, CommunitySubmission.decodePayload(CommunitySubmission.encodePayload(json)))
            } else {
                // A .wmplugin: standard base64 of the zip. A JVM test has java.util.Base64.
                val bytes = java.util.Base64.getDecoder().decode(v.getValue("bytes").jsonPrimitive.content)
                assertTrue(name, bytes.contentEquals(CommunitySubmission.decodePayloadBytes(encoded)))
                assertTrue(name, bytes.contentEquals(CommunitySubmission.decodePayloadBytes(CommunitySubmission.encodePayload(bytes))))
                binary++
            }
        }
        assertTrue("a .wmplugin vector", binary >= 1)
    }

    @Test
    fun `a plugin goes to its own form with code licences, as its own zip`() {
        val vectors = Json.parseToJsonElement(fixture("community-submission-vectors.json")).jsonObject.getValue("vectors").jsonArray
        val plugin = checkNotNull(
            vectors.map { it.jsonObject }.firstNotNullOfOrNull { it["bytes"]?.jsonPrimitive?.content }?.let { java.util.Base64.getDecoder().decode(it) },
        )
        val kind = CommunitySubmission.Kind.PLUGIN
        assertEquals(AddonType.Plugin, kind.type)
        assertTrue(kind.binary)
        assertEquals(1L * 1024 * 1024, kind.maxBytes)
        // The same list, in the same order, as the plugin form's dropdown and wmpy publish.
        assertEquals(
            listOf("MIT", "Apache-2.0", "BSD-2-Clause", "BSD-3-Clause", "ISC", "MPL-2.0", "LGPL-3.0-or-later", "GPL-3.0-or-later", "AGPL-3.0-or-later", "Unlicense", "CC0-1.0"),
            CommunitySubmission.licenses(kind),
        )
        assertEquals(CommunitySubmission.LICENSES, CommunitySubmission.licenses(CommunitySubmission.Kind.THEME))

        val plan = CommunitySubmission.plan(kind, fields.copy(license = "MIT", description = "Types back what you write"), plugin)
        assertEquals(CommunitySubmission.Tier.LINK, plan.tier)
        val params = query(plan.url)
        assertEquals("submit-plugin.yml", params["template"])
        assertEquals("[Plugin] Night Owl", params["title"])
        assertEquals("MIT", params["license"])
        assertTrue(plugin.contentEquals(CommunitySubmission.decodePayloadBytes(params.getValue("payload"))))
        // GitHub takes a .zip, and the bot knows a plugin by its plugin.json: sent as it is.
        assertTrue(plugin.contentEquals(CommunitySubmission.attachment(kind, plugin)))
        assertEquals("Cipher Tool.zip", CommunitySubmission.attachmentName(kind, "Cipher Tool!"))
    }

    @Test
    fun `a vocabulary pack goes to its own form with its language, as the file Export writes`() {
        val kind = CommunitySubmission.Kind.VOCABULARY
        assertEquals(AddonType.Vocabulary, kind.type)
        assertFalse(kind.binary)
        assertEquals(VocabPackFile.MAX_BYTES, kind.maxBytes)
        assertEquals(CommunitySubmission.LICENSES, CommunitySubmission.licenses(kind))

        val pack = VocabPack(
            meta = VocabPackMeta(id = "verbs", name = "Spanish verbs", langId = "es"),
            words = listOf(
                VocabWord(word = "hablar", senses = listOf(VocabSense(pos = "verb", definition = "to speak"))),
                VocabWord(word = "comer", senses = listOf(VocabSense(pos = "verb", definition = "to eat"))),
            ),
        )
        val file = VocabPackFile.encode(pack, 1, "1")
        val plan = CommunitySubmission.plan(kind, CommunitySubmission.Fields("Spanish verbs", language = pack.langId), file)
        assertEquals(CommunitySubmission.Tier.LINK, plan.tier)
        val params = query(plan.url)
        assertEquals("submit-vocabulary.yml", params["template"])
        assertEquals("[Vocabulary pack] Spanish verbs", params["title"])
        assertEquals("es", params["language"])
        // What the bot publishes is what the app reads back, cards and language.
        val sent = VocabPackFile.decode(checkNotNull(CommunitySubmission.decodePayload(params.getValue("payload"))))
        assertEquals(listOf("hablar", "comer"), sent?.words?.map { it.word })
        assertEquals("es", sent?.langId)

        // Too big for a link: one `.wmvocab.json` in the zip, which the bot finds by its extension.
        ZipInputStream(CommunitySubmission.attachment(kind, file).inputStream()).use { input ->
            assertEquals("pack.wmvocab.json", input.nextEntry!!.name)
            assertEquals(file, input.readBytes().decodeToString())
            assertNull(input.nextEntry)
        }
    }

    @Test
    fun `a language rides in the link only when there is one`() {
        val params = query(CommunitySubmission.issueUrl(CommunitySubmission.Kind.VOCABULARY, CommunitySubmission.Fields("Mine", language = " bn_rom "), null))
        assertEquals("bn_rom", params["language"])
        assertEquals(setOf("template", "title", "name", "license", "language"), params.keys)
        assertTrue("language" !in query(CommunitySubmission.issueUrl(CommunitySubmission.Kind.THEME, CommunitySubmission.Fields("Mine"), null)))
    }

    @Test
    fun `a payload survives the whitespace a pasted text box adds`() {
        val encoded = CommunitySubmission.encodePayload("""{"a":1}""")
        assertEquals("""{"a":1}""", CommunitySubmission.decodePayload("\n  $encoded \n"))
    }

    @Test
    fun `text that is not a payload decodes to null`() {
        assertNull(CommunitySubmission.decodePayload("""{"a":1}"""))
        assertNull(CommunitySubmission.decodePayload("wmkb:1:!!!"))
        assertNull(CommunitySubmission.decodePayload("wmkb:1:AAAA"))
        assertNull(CommunitySubmission.decodePayload("wmkb:2:" + CommunitySubmission.encodePayload("{}").removePrefix("wmkb:1:")))
    }

    @Test
    fun `a small theme rides in the link with every field`() {
        val json = fixture("midnight.wmtheme.json")
        val plan = CommunitySubmission.plan(
            CommunitySubmission.Kind.THEME,
            fields.copy(description = "Dark & quiet", basedOn = "com.example/ocean"),
            json,
        )
        assertEquals(CommunitySubmission.Tier.LINK, plan.tier)
        assertTrue(plan.url.length <= CommunitySubmission.LINK_LIMIT)
        assertTrue(plan.url.startsWith("https://github.com/wasi-master/wmkeyboard-community-addons/issues/new?"))
        val params = query(plan.url)
        assertEquals("submit-theme.yml", params["template"])
        assertEquals("[Theme] Night Owl", params["title"])
        assertEquals("Dark & quiet", params["description"])
        assertEquals("dark, blue", params["tags"])
        assertEquals("CC0-1.0", params["license"])
        assertEquals("com.example/ocean", params["based_on"])
        assertEquals(json, CommunitySubmission.decodePayload(params.getValue("payload")))
        // GitHub's prefill does not read + as a space.
        assertTrue("+" !in plan.url)
    }

    @Test
    fun `blank optional fields stay out of the link`() {
        val url = CommunitySubmission.issueUrl(CommunitySubmission.Kind.LAYOUT, CommunitySubmission.Fields("Mine"), null)
        val params = query(url)
        assertEquals(setOf("template", "title", "name", "license"), params.keys)
        assertEquals("submit-layout.yml", params["template"])
    }

    @Test
    fun `a payload too long for a link is pasted, and a huge one attached`() {
        // Random-looking text barely compresses, so its length decides the tier.
        val random = java.util.Random(7)
        fun noise(n: Int) = buildString { repeat(n) { append('a' + random.nextInt(26)) } }
        val paste = CommunitySubmission.plan(CommunitySubmission.Kind.THEME, fields, """{"x":"${noise(20_000)}"}""")
        assertEquals(CommunitySubmission.Tier.PASTE, paste.tier)
        assertTrue("payload" !in query(paste.url))
        val attach = CommunitySubmission.plan(CommunitySubmission.Kind.THEME, fields, """{"x":"${noise(120_000)}"}""")
        assertEquals(CommunitySubmission.Tier.ATTACH, attach.tier)
    }

    @Test
    fun `the attachment holds the one file the bot looks for`() {
        val json = fixture("braille.wmlayout.json")
        val zip = CommunitySubmission.attachment(CommunitySubmission.Kind.LAYOUT, json)
        ZipInputStream(zip.inputStream()).use { input ->
            val entry = input.nextEntry!!
            assertEquals("layout.wmlayout.json", entry.name)
            assertEquals(json, input.readBytes().decodeToString())
            assertNull(input.nextEntry)
        }
        assertEquals("Braille 6.zip", CommunitySubmission.attachmentName(CommunitySubmission.Kind.LAYOUT, "Braille: 6"))
    }

    @Test
    fun `a pack is attached as its own zip, not wrapped`() {
        val out = java.io.ByteArrayOutputStream()
        java.util.zip.ZipOutputStream(out).use { zip ->
            zip.putNextEntry(java.util.zip.ZipEntry("pack.json"))
            zip.write("""{"format":"wmkeyboard-icons","version":1,"pack":{"id":"r","name":"R"}}""".toByteArray())
            zip.closeEntry()
            zip.putNextEntry(java.util.zip.ZipEntry("icons/tool.clipboard.svg"))
            zip.write("<svg/>".toByteArray())
            zip.closeEntry()
        }
        val pack = out.toByteArray()
        assertTrue(pack.contentEquals(CommunitySubmission.attachment(CommunitySubmission.Kind.ICON_PACK, pack)))
        val plan = CommunitySubmission.plan(CommunitySubmission.Kind.ICON_PACK, fields, pack)
        assertEquals("submit-icon-pack.yml", query(plan.url)["template"])
        assertTrue(pack.contentEquals(CommunitySubmission.decodePayloadBytes(plan.encoded)))
    }

    @Test
    fun `a remix credit survives a theme export and import`() {
        val credit = RemixCredit("com.wasimaster.wmkeyboard.community/night-owl", "Night Owl", "someone")
        val theme = ThemeSpec(id = "custom_1", name = "Mine", basedOn = credit)
        assertEquals(credit, ThemeCodec.decode(ThemeCodec.encode(theme))?.basedOn)
    }

    @Test
    fun `a remix credit survives a layout export and import`() {
        val credit = RemixCredit("com.wasimaster.wmkeyboard.community/kasroz", "KASROZ", "someone")
        val layout = LayoutFile.decode(fixture("braille.wmlayout.json"))!!.layout.copy(basedOn = credit)
        assertEquals(credit, LayoutFile.decode(LayoutFile.encode(layout, 1, "1"))?.layout?.basedOn)
    }

    private fun query(url: String): Map<String, String> = url.substringAfter('?').split('&').associate {
        it.substringBefore('=') to URLDecoder.decode(it.substringAfter('='), "UTF-8")
    }
}
