package com.wasimaster.wmkeyboard.core.plugins

import com.wasimaster.wmkeyboard.plugins.R
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** File converters (#1663): the manifest rules, matching, requests, replies, names and the recipes' sums. */
class PluginConvertersTest {

    private val quality = PluginSettingSpec(key = "quality", type = "choice", label = "Quality", options = listOf("60", "80", "95"), default = "80")
    private val strip = PluginSettingSpec(key = "strip", type = "switch", label = "Remove location")

    private val toJpeg = PluginProviderSpec(
        tool = "convert",
        id = "jpeg",
        name = "JPEG picture",
        extensions = listOf("png", "webp"),
        mimes = listOf("image/*"),
        to = "jpg",
        options = listOf(quality, strip),
    )
    private val toPdf = PluginProviderSpec(tool = "convert", id = "pdf", name = "PDF", mimes = listOf("image/*"), to = "pdf", multiple = true)

    private fun manifest(vararg providers: PluginProviderSpec) = PluginManifest(
        format = PluginManifestCodec.FORMAT,
        id = "com.example.convert",
        name = "Converters",
        pluginVersion = "1.0",
        apiVersion = 5,
        panel = false,
        providers = providers.toList(),
    )

    private fun problems(m: PluginManifest) = PluginManifestCodec.problems(m).map { (it.text as PluginText.Resource).textRes }

    private fun ref(spec: PluginProviderSpec) = PluginProviderRef(InstalledPlugin(id = "com.example.convert", name = "Converters"), spec)

    // ---- Manifest --------------------------------------------------------------

    @Test
    fun `a plugin of converters alone installs, and keeps its fields`() {
        assertEquals(emptyList<Int>(), problems(manifest(toJpeg, toPdf)))
        val read = PluginManifestCodec.read(PluginManifestCodec.encode(manifest(toJpeg, toPdf))) as PluginManifestResult.Ok
        val jpeg = read.manifest.providers.first()
        assertEquals(listOf("png", "webp"), jpeg.extensions)
        assertEquals("jpg", jpeg.to)
        assertEquals(listOf("quality", "strip"), jpeg.options.map { it.key })
        assertTrue(read.manifest.providers.last().multiple)
    }

    @Test
    fun `a converter needs file types, an extension, and options it can ask without the keys`() {
        val bad = R.string.core_plugins_reject_bad_converter
        assertTrue(bad in problems(manifest(toJpeg.copy(extensions = emptyList(), mimes = emptyList()))))
        assertTrue(bad in problems(manifest(toJpeg.copy(to = ""))))
        assertTrue(bad in problems(manifest(toJpeg.copy(mimes = listOf("not a type")))))
        assertTrue(bad in problems(manifest(toJpeg.copy(options = listOf(quality.copy(type = "text"))))))
        assertTrue(bad in problems(manifest(toJpeg.copy(options = listOf(quality.copy(default = "70"))))))
        assertTrue(bad in problems(manifest(toJpeg.copy(options = listOf(quality, quality)))))
        assertTrue(bad in problems(manifest(toJpeg.copy(options = listOf(strip.copy(default = "yes"))))))
    }

    @Test
    fun `extensions are kept without dots and in lower case`() {
        val raw = manifest(toJpeg.copy(extensions = listOf(".PNG", "webp"), to = ".JPG"))
        val read = PluginManifestCodec.read(PluginManifestCodec.encode(raw)) as PluginManifestResult.Ok
        assertEquals(listOf("png", "webp"), read.manifest.providers.single().extensions)
        assertEquals("jpg", read.manifest.providers.single().to)
    }

    @Test
    fun `other providers lose converter fields and write none`() {
        val search = PluginProviderSpec(tool = "search", id = "wiki", to = "pdf", extensions = listOf("png"))
        val clean = PluginManifestCodec.sanitiseProvider(search)
        assertEquals("", clean.to)
        assertTrue(clean.extensions.isEmpty())
        val written = PluginManifestCodec.encode(manifest(PluginProviderSpec(tool = "search", id = "wiki")))
        assertFalse("\"multiple\"" in written)
        assertFalse("\"to\"" in written)
    }

    @Test
    fun `convert is a known tool`() {
        assertTrue(PluginConverters.TOOL in PluginProviderSpec.TOOLS)
        assertEquals("convert/jpeg", toJpeg.key)
    }

    // ---- Matching --------------------------------------------------------------

    @Test
    fun `a converter is offered only when it takes every picked file, closest fit first`() {
        val anyImage = toJpeg.copy(id = "any", extensions = emptyList())
        val pngOnly = toJpeg.copy(id = "png", mimes = emptyList())
        val refs = listOf(ref(anyImage), ref(pngOnly), ref(PluginProviderSpec(tool = "search")))
        val png = "a.png" to "image/png"
        assertTrue(PluginConverters.matches(anyImage, "b.heic", "image/heic"))
        assertFalse(PluginConverters.matches(pngOnly, "b.heic", "image/heic"))
        assertEquals(listOf("png", "any"), PluginConverters.choicesFor(refs, listOf(png)).map { it.provider.providerId })
        assertEquals(listOf("any"), PluginConverters.choicesFor(refs, listOf(png, "b.heic" to "image/heic")).map { it.provider.providerId })
        assertTrue(PluginConverters.choicesFor(refs, listOf(png, "c.txt" to "text/plain")).isEmpty())
        assertTrue(PluginConverters.choicesFor(refs, emptyList()).isEmpty())
        assertTrue(PluginConverters.choicesFor(refs, List(PluginConverters.MAX_FILES + 1) { png }).isEmpty())
    }

    // ---- Options ---------------------------------------------------------------

    @Test
    fun `options start at their defaults and are typed for the script`() {
        assertEquals(mapOf("quality" to "80", "strip" to "false"), PluginConverters.defaults(toJpeg))
        val typed = PluginConverters.optionsJson(toJpeg, mapOf("quality" to "95", "strip" to "true", "other" to "x"))
        assertEquals(JsonPrimitive("95"), typed["quality"])
        assertEquals(JsonPrimitive(true), typed["strip"])
        assertNull(typed["other"])
        val fixed = PluginConverters.optionsJson(toJpeg, mapOf("quality" to "13", "strip" to "maybe"))
        assertEquals(JsonPrimitive("80"), fixed["quality"])
        assertEquals(JsonPrimitive(false), fixed["strip"])
        assertEquals("60", PluginConverters.startOf(quality.copy(default = "")))
    }

    // ---- Requests --------------------------------------------------------------

    @Test
    fun `a one-file converter gets the file's facts at the top, and small text whole`() {
        val input = PluginConverters.Input("notes.md", "text/markdown", 5, modifiedMs = 1_700_000_000_000, bytes = "# Hi\n".toByteArray())
        val r = PluginConverters.request(toJpeg.copy(to = "html"), listOf(input), emptyMap())
        assertEquals("jpeg", r["id"]!!.jsonPrimitive.content)
        assertEquals("html", r["to"]!!.jsonPrimitive.content)
        assertEquals("notes", r["stem"]!!.jsonPrimitive.content)
        assertEquals("md", r["extension"]!!.jsonPrimitive.content)
        assertEquals("1700000000", r["modified"]!!.jsonPrimitive.content)
        assertEquals("# Hi\n", r["text"]!!.jsonPrimitive.content)
        assertNull(r["data"])
        assertNull(r["files"])
    }

    @Test
    fun `bytes that are not text go as base64, with a picture's size`() {
        val bytes = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0)
        val input = PluginConverters.Input("a.png", "image/png", 5, width = 40, height = 30, bytes = bytes)
        val r = PluginConverters.request(toJpeg, listOf(input), emptyMap())
        assertNull(r["text"])
        assertEquals("iVBORwA=", r["data"]!!.jsonPrimitive.content)
        assertEquals(40, r["image"]!!.jsonObject["width"]!!.jsonPrimitive.content.toInt())
        assertEquals(JsonPrimitive("80"), r["options"]!!.jsonObject["quality"])
    }

    @Test
    fun `a multiple converter gets every file under files, and big contents are left out`() {
        val big = "x".repeat(PluginConverters.INLINE_MAX).toByteArray()
        val inputs = List(4) { PluginConverters.Input("p$it.txt", "text/plain", big.size.toLong(), bytes = big) }
        val r = PluginConverters.request(toPdf, inputs, emptyMap())
        val files = r["files"] as JsonArray
        assertEquals(4, files.size)
        assertNull(r["name"])
        assertTrue(r.toString().length <= PluginConverters.REQUEST_MAX)
        assertTrue("text" in files[0].jsonObject)
        assertFalse("text" in files[3].jsonObject)
        assertEquals("p3.txt", files[3].jsonObject["name"]!!.jsonPrimitive.content)
    }

    @Test
    fun `text is UTF-8 without a byte-order mark, or nothing`() {
        assertEquals("é", PluginConverters.textOf(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte(), 0xC3.toByte(), 0xA9.toByte())))
        assertNull(PluginConverters.textOf(byteArrayOf(0xC3.toByte())))
        assertNull(PluginConverters.textOf(byteArrayOf(0x41, 0)))
    }

    // ---- Replies ---------------------------------------------------------------

    private fun parse(json: String) = PluginConverters.parse(Json.parseToJsonElement(json))

    @Test
    fun `replies are text, bytes, a picture recipe or a PDF recipe`() {
        assertEquals(PluginConverters.Reply.Text("hello", null), parse("\"hello\""))
        assertEquals(PluginConverters.Reply.Text("a,b", "table.csv"), parse("""{"text": "a,b", "name": "table.csv"}"""))
        val bytes = parse("""{"data": "AAEC"}""") as PluginConverters.Reply.Bytes
        assertArrayEquals(byteArrayOf(0, 1, 2), bytes.bytes)
        assertEquals(
            PluginConverters.Reply.Image("jpeg", 80, 1024, 0, 1.0, null),
            parse("""{"image": {"format": "JPG", "quality": 80, "max_width": 1024}}"""),
        )
        assertEquals(PluginConverters.Reply.Pdf("letter", 10, "scan"), parse("""{"pdf": {"page": "letter", "margin": 10}, "name": "scan"}"""))
        assertEquals(PluginConverters.Reply.Pdf("a4", 0, null), parse("""{"pdf": {}}"""))
    }

    @Test
    fun `nothing and nonsense are told apart`() {
        assertEquals(PluginConverters.Reply.Empty, PluginConverters.parse(JsonNull))
        assertEquals(PluginConverters.Reply.Empty, parse("\"\""))
        assertEquals(PluginConverters.Reply.Empty, parse("""{"data": ""}"""))
        assertEquals(PluginConverters.Reply.Unreadable, parse("[1, 2]"))
        assertEquals(PluginConverters.Reply.Unreadable, parse("12"))
        assertEquals(PluginConverters.Reply.Unreadable, parse("""{"data": "not base64!"}"""))
        assertEquals(PluginConverters.Reply.Unreadable, parse("""{"image": {"format": "gif"}}"""))
        assertEquals(PluginConverters.Reply.Unreadable, parse("""{"pdf": {"page": "a3"}}"""))
        assertEquals(PluginConverters.Reply.Unreadable, parse("""{"something": 1}"""))
    }

    @Test
    fun `recipe numbers are held to their ranges`() {
        val image = parse("""{"image": {"format": "webp", "quality": 400, "scale": 3, "max_height": -5}}""") as PluginConverters.Reply.Image
        assertEquals(100, image.quality)
        assertEquals(1.0, image.scale, 0.0)
        assertEquals(0, image.maxHeight)
        assertEquals(PluginConverters.MAX_MARGIN_MM, (parse("""{"pdf": {"margin": 999}}""") as PluginConverters.Reply.Pdf).marginMm)
    }

    // ---- Results ---------------------------------------------------------------

    @Test
    fun `the new file is named for its original, or for what the script asked, as one plain name`() {
        assertEquals("photo.jpg", PluginConverters.outputName(null, "photo", "jpg"))
        assertEquals("photo.JPG", PluginConverters.outputName("photo.JPG", "x", "jpg"))
        assertEquals("small.jpg", PluginConverters.outputName("../../etc/small", "x", "jpg"))
        assertEquals("ab.txt", PluginConverters.outputName("a:b", "x", "txt"))
        assertEquals("x.txt", PluginConverters.outputName("...", "x", "txt"))
        assertEquals("converted.pdf", PluginConverters.outputName(null, "", "pdf"))
        assertEquals("photo", PluginConverters.stemOf("photo.tar"))
        assertEquals(".bashrc", PluginConverters.stemOf(".bashrc"))
        assertEquals("", PluginConverters.extensionOf(".bashrc"))
        assertEquals("gz", PluginConverters.extensionOf("a.tar.GZ"))
    }

    @Test
    fun `the extension follows the recipe`() {
        assertEquals("jpg", PluginConverters.extensionFor(PluginConverters.Reply.Image("jpeg", 90, 0, 0, 1.0, null), toPdf))
        assertEquals("webp", PluginConverters.extensionFor(PluginConverters.Reply.Image("webp", 90, 0, 0, 1.0, null), toJpeg))
        assertEquals("pdf", PluginConverters.extensionFor(PluginConverters.Reply.Pdf("a4", 0, null), toJpeg))
        assertEquals("jpg", PluginConverters.extensionFor(PluginConverters.Reply.Text("x", null), toJpeg))
    }

    @Test
    fun `a picture shrinks within its limits and never grows`() {
        val r = PluginConverters.Reply.Image("jpeg", 90, 0, 0, 1.0, null)
        assertEquals(1000 to 500, PluginConverters.imageSize(1000, 500, r))
        assertEquals(500 to 250, PluginConverters.imageSize(1000, 500, r.copy(scale = 0.5)))
        assertEquals(400 to 200, PluginConverters.imageSize(1000, 500, r.copy(maxWidth = 400, maxHeight = 400)))
        assertEquals(1000 to 500, PluginConverters.imageSize(1000, 500, r.copy(maxWidth = 4000)))
        assertEquals(4096 to 2048, PluginConverters.imageSize(8000, 4000, r))
    }

    @Test
    fun `PDF pages turn with the picture, and the picture fits inside the margin`() {
        assertEquals(595 to 842, PluginConverters.pageSize("a4", 300, 400))
        assertEquals(842 to 595, PluginConverters.pageSize("a4", 400, 300))
        assertEquals(792 to 612, PluginConverters.pageSize("letter", 400, 300))
        assertEquals(842 to 421, PluginConverters.pageSize("fit", 2000, 1000))
        val box = PluginConverters.placement(595, 842, 0, 1000, 1000)
        assertEquals(0f, box[0], 0.01f)
        assertEquals(595f, box[2], 0.01f)
        assertEquals((842 - 595) / 2f, box[1], 0.01f)
        val inset = PluginConverters.placement(595, 842, 10, 1000, 1000)
        assertTrue(inset[0] > 28f && inset[0] < 29f)
    }

    @Test
    fun `the request is a JSON object the prelude can read`() {
        val r = PluginConverters.request(toJpeg, listOf(PluginConverters.Input("a.png", "image/png", 10)), emptyMap())
        val back = Json.parseToJsonElement(r.toString()) as JsonObject
        assertEquals(r, back)
        assertTrue(back["options"]!!.jsonObject.isNotEmpty())
        assertTrue(back.keys.containsAll(listOf("id", "to", "options", "name", "stem", "extension", "mime", "size")))
        assertFalse("modified" in back || "text" in back || "data" in back || "files" in back)
        assertEquals("image/png", back["mime"]!!.jsonPrimitive.content)
    }
}
