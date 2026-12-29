package com.wasimaster.wmkeyboard.app

import com.wasimaster.wmkeyboard.core.share.LinkCoder
import com.wasimaster.wmkeyboard.core.share.LinkJson
import com.wasimaster.wmkeyboard.core.share.LinkSeal
import com.wasimaster.wmkeyboard.core.theme.ExpressiveThemes
import com.wasimaster.wmkeyboard.core.theme.PaletteThemes
import com.wasimaster.wmkeyboard.core.theme.ThemeCodec
import com.wasimaster.wmkeyboard.core.theme.ThemeSpec
import java.io.File
import java.util.zip.CRC32
import kotlin.random.Random
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Links that hold a theme, a layout, snippets or settings ([ShareLink]). */
class ShareLinkTest {

    private val table = ShortLinkTable.parse(File("src/main/link-codes.txt").readText())
    private fun lesson(kind: ShareLink.Kind) = File("src/main/assets/share/${kind.word}-1.bin").readBytes()
    private fun pack(kind: ShareLink.Kind, text: String) = ShareLink.pack(kind, text, lesson(kind))
    private fun open(kind: ShareLink.Kind, data: String) = ShareLink.unpack(kind, data, lesson(kind))
    private fun text(kind: ShareLink.Kind, data: String) = (open(kind, data) as ShareLink.Unpacked.Text).text

    private val theme = ThemeSpec(id = "custom_1", name = "রাত ☾ Midnight", boardBackground = 0xFF101820, keyCornerRadiusDp = 13)

    @Test
    fun `the lessons never change`() {
        // Every link already sent was told from these bytes. To teach something
        // new, add another format with files of its own; these stay as they are.
        val pins = mapOf(
            ShareLink.Kind.THEME to "22e287d6",
            ShareLink.Kind.LAYOUT to "a9ac01e9",
            ShareLink.Kind.SNIPPETS to "e7efd2d8",
        )
        for ((kind, pin) in pins) {
            val file = lesson(kind)
            assertEquals(kind.word, pin, CRC32().apply { update(file) }.value.toString(16))
            // What is in it, to read: src/test/resources/share/.
            val source = File("src/test/resources/share/${kind.word}-1.txt").readLines().filter { it.isNotEmpty() }.map(::lessonIn)
            assertTrue(kind.word, file.contentEquals(LinkJson().pack(source)))
            val told = ArrayList<LinkJson.Lesson>()
            LinkJson().learn(file) { told += it }
            assertEquals(kind.word, source, told)
        }
    }

    private fun lessonIn(line: String): LinkJson.Lesson {
        val parts = line.split('\t')
        val rest = parts.drop(2)
        return when (parts[0]) {
            "Fields" -> LinkJson.Lesson.Fields(parts[1], rest)
            "Keys" -> LinkJson.Lesson.Keys(parts[1], rest)
            "Choices" -> LinkJson.Lesson.Choices(parts[1], rest)
            "Prose" -> LinkJson.Lesson.Prose(parts[1])
            "Default" -> LinkJson.Lesson.Default(parts[1], Json.parseToJsonElement(parts[2]).jsonObject)
            "Word" -> LinkJson.Lesson.Word(parts[1])
            "Number" -> LinkJson.Lesson.Number(parts[1])
            else -> LinkJson.Lesson.Example(parts[1], Json.parseToJsonElement(parts[2]))
        }
    }

    @Test
    fun `a theme comes back as it was`() {
        val looks = listOf(
            theme.copy(id = "custom_2", name = "Dawn", boardBackground = 0xFFFAF0E6, keyCornerRadiusDp = 13),
            // Back to what a theme is untouched, where the first look is not.
            ThemeSpec(id = "custom_3", name = "Plain"),
        )
        for (spec in listOf(theme, theme.copy(variants = looks), ThemeSpec(id = "x", name = "Plain")) + ExpressiveThemes + PaletteThemes) {
            val data = pack(ShareLink.Kind.THEME, ThemeCodec.encode(spec))!!
            val back = ThemeCodec.decode(text(ShareLink.Kind.THEME, data))!!
            assertEquals(spec.name, bare(spec), bare(back))
            assertTrue("${spec.name}: ${data.length} characters", data.length <= if (spec.variants.isEmpty()) 160 else 400)
        }
    }

    private fun bare(spec: ThemeSpec): ThemeSpec = spec.copy(id = "", variants = spec.variants.map(::bare))

    @Test
    fun `fields and values from another version travel too`() {
        val file = Json.parseToJsonElement(ThemeCodec.encode(theme)).jsonObject
        // A later version's field: this one reads the file without it, as it
        // would a file, and what it does know is all there.
        val later = JsonObject(file + ("someLaterField" to JsonPrimitive("yes")) + ("keyCornerRadiusDp" to JsonPrimitive(7)))
        val back = ThemeCodec.decode(text(ShareLink.Kind.THEME, pack(ShareLink.Kind.THEME, later.toString())!!))!!
        assertEquals(theme.copy(id = back.id, keyCornerRadiusDp = 7), back)
        // An envelope's own extra goes the whole way, whoever reads it.
        val layout = """{"format":"wmkeyboard-layout","version":1,"layout":{"id":"custom_1","name":"Mine","rows":[[{"key":"a","later":3}]],"later":{"a":[1.5,null]}},"moreLater":[true]}"""
        val kept = Json.parseToJsonElement(text(ShareLink.Kind.LAYOUT, pack(ShareLink.Kind.LAYOUT, layout)!!)).jsonObject
        assertEquals(Json.parseToJsonElement("[true]"), kept["moreLater"])
        assertEquals(Json.parseToJsonElement("""{"a":[1.5,null]}"""), kept.getValue("layout").jsonObject["later"])
    }

    @Test
    fun `snippets keep their folders and each other`() {
        val file = """{"format":"wmkeyboard-snippets","version":1,"appVersion":52,"snippets":[
            {"id":1735480000001,"label":"brb","text":"Be right back\n\t“now”","trigger":"brb","folderId":1735480000009},
            {"id":1735480000002,"label":"Both","text":"","children":[1735480000001,5]},
            {"id":1735480000003,"label":"Lost","text":"আমি আসছি 🙂","folderId":77}],
            "folders":[{"id":1735480000009,"name":"Work"}]}"""
        val data = pack(ShareLink.Kind.SNIPPETS, file)!!
        val back = Json.parseToJsonElement(text(ShareLink.Kind.SNIPPETS, data)).jsonObject
        val snippets = back.getValue("snippets").jsonArray.map { it.jsonObject }
        assertEquals("[1,2,3]", snippets.map { it["id"] }.toString().replace(" ", ""))
        assertEquals("Be right back\n\t“now”", snippets[0].getValue("text").jsonPrimitive.content)
        assertEquals("আমি আসছি 🙂", snippets[2].getValue("text").jsonPrimitive.content)
        assertEquals("1", snippets[0]["folderId"].toString())
        assertEquals("[1]", snippets[1]["children"].toString())
        assertNull(snippets[2]["folderId"])
        assertTrue(holds(ShareLink.Kind.SNIPPETS, back.toString(), "snippets.${ShareLink.Kind.SNIPPETS.extension}"))
    }

    @Test
    fun `what a chat puts around a link does no harm`() {
        val data = pack(ShareLink.Kind.THEME, ThemeCodec.encode(theme))!!
        val whole = open(ShareLink.Kind.THEME, data)
        assertEquals(whole, open(ShareLink.Kind.THEME, "$data."))
        assertEquals(whole, open(ShareLink.Kind.THEME, " $data)"))
        assertTrue("a chat may leave the last one out of the link", data.last() !in "-_")
    }

    @Test
    fun `a cut link is damaged and a later one is newer`() {
        val data = pack(ShareLink.Kind.THEME, ThemeCodec.encode(theme))!!
        assertEquals(ShareLink.Unpacked.Newer, open(ShareLink.Kind.THEME, "g" + data.drop(1)))
        for (n in 0 until data.length) assertTrue("$n", LinkSeal.open(data.take(n)) == LinkSeal.Opened.Damaged)
        for (i in data.indices) {
            val other = if (data[i] == 'A') 'B' else 'A'
            assertEquals(LinkSeal.Opened.Damaged, LinkSeal.open(data.replaceRange(i, i + 1, "$other")))
        }
        assertEquals(ShareLink.Unpacked.Damaged, open(ShareLink.Kind.THEME, data.dropLast(1)))
        assertEquals(ShareLink.Unpacked.Damaged, open(ShareLink.Kind.THEME, "not/base64!"))
        assertEquals(ShareLink.Unpacked.Damaged, open(ShareLink.Kind.THEME, ""))
    }

    @Test
    fun `a link that says nonsense in the right way harms nothing`() {
        val random = Random(7)
        for (kind in ShareLink.Kind.entries - ShareLink.Kind.SETTINGS) {
            val taught = LinkJson().apply { learn(lesson(kind)) }
            repeat(40) {
                val body = String(CharArray(1 + random.nextInt(300)) { LinkCoder.ALPHABET[random.nextInt(64)] })
                // Something or nothing, but never an exception, and never for long.
                val tree = taught.copy().read(kind.root, body) ?: return@repeat
                ShareTree(taught.defaults).text(kind, tree)?.let { holds(kind, it, "${kind.word}.${kind.extension}") }
            }
        }
    }

    @Test
    fun `what will not fit is no link`() {
        val random = Random(3)
        fun noise(size: Int) = String(CharArray(size) { 'a' + random.nextInt(26) })
        fun one(text: String) = """{"format":"wmkeyboard-snippets","version":1,"snippets":[{"id":1,"label":"x","text":"$text"}]}"""
        assertNull(pack(ShareLink.Kind.SNIPPETS, one(noise(20_000))))
        assertNull(pack(ShareLink.Kind.SNIPPETS, one(noise(100_000))))
        assertNotNull(pack(ShareLink.Kind.SNIPPETS, one(noise(1_000))))
        assertNull("another kind's file", pack(ShareLink.Kind.LAYOUT, one("a")))
        assertNull("no file", pack(ShareLink.Kind.THEME, "{"))
    }

    @Test
    fun `the web link carries the data after the hash`() {
        for (kind in ShareLink.Kind.entries) {
            val link = ShareLink.webLink(ShareLink.Shared(kind, "AQID"))!!
            assertTrue(link, Regex("https://[a-z.]+/[a-z]#AQID").matches(link))
            val app = (WebOpenLink.open(link) { table } as ShortLinks.Decoded.Link).link
            assertEquals("wmkeyboard://share/${kind.word}?d=AQID", app)
            assertEquals(ShareLink.Shared(kind, "AQID"), ShareLink.parse(app))
            // It needs no list of codes, and the code it also has works.
            assertEquals(ShareLink.Found.Here(ShareLink.Shared(kind, "AQID")), ShareLink.find(link) { null })
            val coded = "https://wmkeyboard.app/${ShortLinks.codeFor(table.index.getValue("k ${kind.word}"))}#AQID"
            assertEquals(ShareLink.Found.Here(ShareLink.Shared(kind, "AQID")), ShareLink.find(coded) { table })
        }
        assertNull(ShareLink.webLink(ShareLink.Shared(ShareLink.Kind.THEME, "A".repeat(ShareLink.MAX_LENGTH))))
    }

    @Test
    fun `a kind from a later version is known to be one`() {
        assertNull(ShareLink.parse("wmkeyboard://share/soundscape?d=AQID"))
        assertTrue(ShareLink.isNewerKind("wmkeyboard://share/soundscape?d=AQID"))
        assertFalse(ShareLink.isNewerKind("wmkeyboard://share/theme?d=AQID"))
        assertFalse(ShareLink.isNewerKind("wmkeyboard://settings/themes"))
        assertNull(ShareLink.parse(null))
    }

    @Test
    fun `a link is found in the message around it`() {
        val shared = ShareLink.Shared(ShareLink.Kind.THEME, "AQID")
        val link = ShareLink.webLink(shared)!!
        assertEquals(ShareLink.Found.Here(shared), ShareLink.find("My theme: $link\nenjoy", { table }))
        assertEquals(ShareLink.Found.Here(shared), ShareLink.find("wmkeyboard://share/theme?d=AQID", { table }))
        assertEquals(ShareLink.Found.Newer, ShareLink.find("https://wmkeyboard.app/Zzzz#AQID") { table })
        assertNull(ShareLink.find("https://wmkeyboard.app/II") { table })
        assertNull(ShareLink.find("https://example.com/theme.wmtheme") { table })
        assertNull(ShareLink.find("no link here") { table })
    }

    @Test
    fun `a link opens only as what it says it is`() {
        val snippets = """{"format":"wmkeyboard-snippets","version":1,"snippets":[{"id":1,"label":"brb","text":"Be right back"}]}"""
        assertTrue(holds(ShareLink.Kind.SNIPPETS, snippets, "snippets.wmsnippets"))
        assertFalse(holds(ShareLink.Kind.THEME, snippets, "theme.${ShareLink.Kind.THEME.extension}"))
        assertFalse(holds(ShareLink.Kind.THEME, "{}", "theme.${ShareLink.Kind.THEME.extension}"))
        val backup = """{"format":"wmkeyboard-settings","version":1,"settings":[]}"""
        for (kind in ShareLink.Kind.entries) assertFalse(holds(kind, backup, "${kind.word}.${kind.extension}"))
    }

    @Test
    fun `links that already went out still open`() {
        for (sent in SENT) {
            val held = open(sent.kind, sent.data) as? ShareLink.Unpacked.Text
            assertNotNull(sent.name, held)
            assertTrue(sent.name, held!!.text.contains("\"${sent.name}\""))
            assertTrue(sent.name, holds(sent.kind, held.text, "${sent.kind.word}.${sent.kind.extension}"))
        }
    }

    private class Sent(val kind: ShareLink.Kind, val name: String, val data: String)

    private companion object {
        /** A link of each kind made by the first version that made them. Add to these, never change one. */
        val SENT = listOf(
            Sent(ShareLink.Kind.THEME, "Midnight Tram", "BnOvmhFTs6ge9BUt6cp_L63bQJ"),
            Sent(ShareLink.Kind.LAYOUT, "Braille (Unicode)", "BIhFqhJYMkWu7mRFomOa3Ck6Ni5yE"),
            Sent(ShareLink.Kind.SNIPPETS, "Casual hello", "Nxplla5nhQNojsUODPA_gWe13i9bq_vJuCtlzuKeJesjFWhk"),
        )
    }
}
