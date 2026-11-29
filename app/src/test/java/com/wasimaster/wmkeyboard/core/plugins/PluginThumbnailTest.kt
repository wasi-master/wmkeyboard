package com.wasimaster.wmkeyboard.core.plugins

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PluginThumbnailTest {

    private fun plugin(permissions: List<String> = emptyList(), apiVersion: Int = 1) = InstalledPlugin(
        id = "com.example.thumbnail",
        name = "Thumbnail",
        version = "1",
        apiVersion = apiVersion,
        permissions = permissions,
    )

    @Test
    fun `every demo draws a panel with nothing repaired`() {
        val demos = mapOf(
            "text-tools" to emptyList<String>(),
            "cipher-tool" to emptyList<String>(),
            "todo-list" to listOf("storage", "reminders"),
            "ui-kitchen-sink" to emptyList<String>(),
            "math-mode" to listOf("storage"),
            "text-actions" to listOf("storage", "selection"),
        )
        for ((name, permissions) in demos) {
            val drawn = PluginThumbnail.render(plugin(permissions, DemoSession.apiOf(name)), DemoSession.resource("plugins/$name.py"))
            assertNotNull(name, drawn)
            val ui = drawn!!
            assertTrue(name, ui.root.isNotEmpty())
            assertTrue("$name: ${ui.repairs}", ui.repairs.isEmpty())
        }
    }

    @Test
    fun `storage a thumbnail writes is gone afterwards`() {
        val script = """
            n = int(wm.storage.get("n", "0")) + 1
            wm.storage.set("n", str(n))

            def render():
                return ui.label(str(n))
        """.trimIndent()
        repeat(2) {
            val label = PluginThumbnail.render(plugin(listOf("storage")), script)!!.root.single() as PluginWidget.Label
            assertEquals("1", label.text)
        }
    }

    /** What Weather does as it opens: refused as on a fresh install, and never sent even when granted. */
    @Test
    fun `a request made while the picture is drawn is refused`() {
        val script = """
            from wm import plugin, ui, http

            state = plugin.state(error="")

            @plugin.on_open
            def opened():
                try:
                    http.get("https://example.com/")
                except Exception as e:
                    state.error = type(e).__name__

            def render():
                ui.label(state.error)
        """.trimIndent()
        val asked = plugin(listOf("network"), PluginManifestCodec.PACKAGE_API).copy(hosts = listOf("example.com"))
        fun shown(plugin: InstalledPlugin) =
            PluginThumbnail.render(plugin, script)!!.widgets().filterIsInstance<PluginWidget.Label>().single().text
        assertEquals("PermissionError", shown(asked))
        assertEquals("NotImplementedError", shown(asked.copy(granted = listOf("network"))))
    }

    @Test
    fun `a script that fails, never stops, or cannot draw gives no picture`() {
        assertNull(PluginThumbnail.render(plugin(), "raise ValueError(\"no\")"))
        assertNull(PluginThumbnail.render(plugin(), "while True:\n    pass"))
        assertNull(PluginThumbnail.render(plugin(), "x = 1"))
        assertNull(PluginThumbnail.render(plugin(), "def render():\n    while True:\n        pass"))
        assertNull(PluginThumbnail.render(plugin(), "def render(:"))
    }
}
