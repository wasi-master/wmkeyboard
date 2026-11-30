package com.wasimaster.wmkeyboard.core.plugins

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** [PluginFile.read], the editor's way to open a file, must refuse exactly what [PluginFile.import] refuses. */
class PluginFileReadTest {

    @get:Rule
    val temp = TemporaryFolder()

    private fun store(): PluginStore = PluginStore(temp.newFolder())

    private fun manifest(entry: String = "main.py", permissions: List<String> = emptyList()) = PluginManifest(
        format = PluginManifestCodec.FORMAT,
        version = PluginManifestCodec.VERSION,
        id = "com.example.demo",
        name = "Demo",
        pluginVersion = "1.0.0",
        author = "Example",
        description = "A demo.",
        apiVersion = PluginManifestCodec.API_VERSION,
        entry = entry,
        permissions = permissions,
    )

    private fun archive(manifest: PluginManifest, script: String): ByteArray =
        ByteArrayOutputStream().also { PluginFile.write(it, manifest, script) }.toByteArray()

    private fun rawArchive(vararg entries: Pair<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            for ((name, bytes) in entries) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private fun manifestEntry(manifest: PluginManifest = manifest()) =
        PluginFile.MANIFEST to PluginManifestCodec.encode(manifest).toByteArray()

    private fun read(bytes: ByteArray) = PluginFile.read(ByteArrayInputStream(bytes))

    @Test
    fun `a good archive reads with its script and permissions`() {
        val result = read(archive(manifest(permissions = listOf("storage")), "x = 1")) as PluginReadResult.Ok
        assertEquals("x = 1", result.script)
        assertEquals("com.example.demo", result.manifest.id)
        assertEquals(listOf<PluginPermission>(PluginPermission.Storage), result.permissions)
    }

    @Test
    fun `import installs exactly what read returned`() {
        val bytes = archive(manifest(), "x = 42")
        val read = read(bytes) as PluginReadResult.Ok
        val store = store()

        val imported = PluginFile.import(ByteArrayInputStream(bytes), store) as PluginImportResult.Imported

        assertEquals(read.manifest.id, imported.plugin.id)
        assertEquals(read.script, store.script(read.manifest.id))
    }

    @Test
    fun `a script under a folder resolves as it does for import`() {
        val bytes = rawArchive(manifestEntry(), "src/main.py" to "x = 7".toByteArray())
        assertEquals("x = 7", (read(bytes) as PluginReadResult.Ok).script)
    }

    @Test
    fun `read refuses everything import refuses, in the same words`() {
        val cases = listOf(
            "garbage" to byteArrayOf(1, 2, 3, 4),
            "no manifest" to rawArchive("main.py" to "x = 1".toByteArray()),
            "another format" to rawArchive(
                PluginFile.MANIFEST to """{"format":"something-else"}""".toByteArray(),
                "main.py" to "x = 1".toByteArray(),
            ),
            "missing script" to rawArchive(manifestEntry(manifest(entry = "other.py")), "main.py" to "x".toByteArray()),
            "empty script" to rawArchive(manifestEntry(), "main.py" to ByteArray(0)),
            "oversized script" to rawArchive(
                manifestEntry(),
                "main.py" to ByteArray(PluginFile.MAX_SCRIPT_BYTES + 1) { 'a'.code.toByte() },
            ),
            "a Lua plugin" to rawArchive(
                PluginFile.MANIFEST to LUA_MANIFEST.toByteArray(),
                "main.lua" to "function render() return ui.label { text = 'x' } end".toByteArray(),
            ),
            "not UTF-8" to rawArchive(manifestEntry(), "main.py" to byteArrayOf(0xC3.toByte(), 0x28)),
            "a grammar that does not compile" to rawArchive(
                manifestEntry(manifest().copy(syntax = listOf(badGrammar()))),
                "main.py" to "x".toByteArray(),
            ),
            "unknown permission" to rawArchive(
                manifestEntry(manifest(permissions = listOf("telepathy"))),
                "main.py" to "x".toByteArray(),
            ),
        )
        var refusals = 0
        for ((label, bytes) in cases) {
            val imported = PluginFile.import(ByteArrayInputStream(bytes), store())
            // What a dialog shows, then what its Install button says.
            val opened = PluginFile.open(ByteArrayInputStream(bytes))
            assertEquals(label, PluginFile.readManifest(ByteArrayInputStream(bytes)), opened.manifest)
            assertEquals(label, imported, PluginFile.install(opened, store()))
            when (val read = read(bytes)) {
                is PluginReadResult.Ok -> fail("$label: read accepted it")
                PluginReadResult.NotAPlugin -> assertEquals(label, PluginImportResult.NotAPlugin, imported)
                PluginReadResult.Failed -> assertEquals(label, PluginImportResult.Failed, imported)
                is PluginReadResult.Rejected -> {
                    refusals++
                    assertEquals(label, PluginImportResult.Rejected(read.reasonText), imported)
                }
            }
        }
        assertTrue("expected the six script and manifest refusals, got $refusals", refusals >= 6)
    }

    @Test
    fun `what is installed is what was opened`() {
        val bytes = archive(manifest(), "x = 1")
        val input = object : ByteArrayInputStream(bytes) {
            override fun close() = bytes.fill(0)
        }
        val opened = input.use(PluginFile::open)
        assertEquals(PluginReadResult.NotAPlugin, read(bytes))

        val store = store()
        assertTrue(PluginFile.install(opened, store) is PluginImportResult.Imported)
        assertEquals("x = 1", store.script("com.example.demo"))
    }

    @Test
    fun `with two manifests the one that is shown is the one that is installed`() {
        val shown = manifest().copy(name = "Harmless")
        val other = manifest(permissions = listOf("storage")).copy(name = "Other")
        // A zip with one name twice takes some making: give the second another name of the same length.
        val stand = "plugin.jsox"
        val bytes = rawArchive(manifestEntry(shown), stand to manifestEntry(other).second, "main.py" to "x = 1".toByteArray())
        val twice = bytes.toString(Charsets.ISO_8859_1).replace(stand, PluginFile.MANIFEST).toByteArray(Charsets.ISO_8859_1)

        val opened = PluginFile.open(ByteArrayInputStream(twice))
        val manifest = (opened.manifest as PluginManifestResult.Ok).manifest
        val imported = PluginFile.install(opened, store()) as PluginImportResult.Imported

        assertEquals(manifest.name, imported.plugin.name)
        assertEquals(manifest.permissions, imported.plugin.permissions)
    }

    @Test
    fun `an archive that breaks off after its manifest shows it and installs nothing`() {
        val bytes = archive(manifest(), "x = 1\n".repeat(2_000) + List(4_000) { "y$it = ${it * 7919 % 10007}" }.joinToString("\n"))
        val input = object : ByteArrayInputStream(bytes, 0, bytes.size * 2 / 3) {
            override fun read(b: ByteArray, off: Int, len: Int): Int =
                super.read(b, off, len).also { if (it < 0) throw java.io.IOException("broke off") }
        }
        val opened = PluginFile.open(input)
        assertTrue(opened.manifest is PluginManifestResult.Ok)
        val store = store()
        assertEquals(PluginImportResult.Failed, PluginFile.install(opened, store))
        assertTrue(store.plugins().isEmpty())
    }

    private fun badGrammar() = PluginSyntaxSpec(
        id = "demo",
        extensions = listOf("demo"),
        grammar = Json.parseToJsonElement("""{"rules": [{"match": "(", "kind": "keyword"}]}"""),
    )

    private companion object {
        /** A manifest as a Lua plugin's was written: API 2, no language. */
        val LUA_MANIFEST = """
            {"format": "wmkeyboard-plugin", "version": 1, "id": "com.example.demo", "name": "Demo",
             "pluginVersion": "1.0.0", "apiVersion": 2, "entry": "main.lua", "permissions": []}
        """.trimIndent()
    }
}
