package com.wasimaster.wmkeyboard.app

import java.io.File
import java.util.zip.CRC32
import kotlin.io.encoding.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Links that hold a theme, a layout, snippets or settings ([ShareLink]). */
class ShareLinkTest {

    private val table = ShortLinkTable.parse(File("src/main/link-codes.txt").readText())
    private val words = File("src/main/assets/share/dictionary-1.txt").readBytes()
    private val base64 = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT_OPTIONAL)

    private fun open(data: String) = ShareLink.unpack(data) { version -> words.takeIf { version == 1 } }

    @Test
    fun `the first dictionary never changes`() {
        // Every theme, layout and snippet link already sent was packed with
        // these bytes. To improve it, add dictionary-2.txt and raise
        // ShareLink.VERSION; this file and this number stay.
        assertEquals("eac2d164", CRC32().apply { update(words) }.value.toString(16))
        assertTrue("deflate looks back no further", words.size <= 32 * 1024)
    }

    @Test
    fun `what goes in comes out`() {
        for (text in listOf("{}", "{\"name\":\"রাত ☾\"}", "x".repeat(20_000), String(words, Charsets.UTF_8))) {
            assertEquals(ShareLink.Unpacked.Text(text), open(ShareLink.pack(text, words)))
        }
    }

    @Test
    fun `what a chat puts around a link does no harm`() {
        val data = ShareLink.pack("{\"a\":1}", words)
        assertEquals(ShareLink.Unpacked.Text("{\"a\":1}"), open("$data."))
        assertEquals(ShareLink.Unpacked.Text("{\"a\":1}"), open(" $data)"))
    }

    @Test
    fun `a cut link is damaged and a later one is newer`() {
        val data = ShareLink.pack("{\"name\":\"Midnight\",\"keyRadius\":12}", words)
        for (n in 0 until data.length - 1) assertEquals(ShareLink.Unpacked.Damaged, open(data.take(n)))
        val bytes = base64.decode(data)
        assertEquals(ShareLink.Unpacked.Newer, open(base64.encode(bytes.also { it[0] = 2 })))
        assertEquals(ShareLink.Unpacked.Damaged, open(base64.encode(bytes.also { it[0] = 99 })))
        assertEquals(ShareLink.Unpacked.Damaged, open("not/base64!"))
    }

    @Test
    fun `the web link carries the data after the hash`() {
        for (kind in ShareLink.Kind.entries) {
            val link = ShareLink.webLink(ShareLink.Shared(kind, "AQID"), table)!!
            assertTrue(link, Regex("https://[a-z.]+/[A-Z][A-Za-z0-9_-]{0,3}#AQID").matches(link))
            val app = (WebOpenLink.open(link) { table } as ShortLinks.Decoded.Link).link
            assertEquals("wmkeyboard://share/${kind.word}?d=AQID", app)
            assertEquals(ShareLink.Shared(kind, "AQID"), ShareLink.parse(app))
            // A build with no list of codes still makes a link that opens.
            val long = ShareLink.webLink(ShareLink.Shared(kind, "AQID"), null)
            assertEquals(ShareLink.Found.Here(ShareLink.Shared(kind, "AQID")), ShareLink.find(long!!) { table })
        }
        assertNull(ShareLink.webLink(ShareLink.Shared(ShareLink.Kind.THEME, "A".repeat(ShareLink.MAX_LENGTH)), table))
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
        val link = ShareLink.webLink(shared, table)!!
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
            val held = open(sent.data) as? ShareLink.Unpacked.Text
            assertNotNull(sent.name, held)
            assertTrue(sent.name, held!!.text.contains("\"${sent.name}\""))
            assertTrue(sent.name, holds(sent.kind, held.text, "${sent.kind.word}.${sent.kind.extension}"))
        }
    }

    private class Sent(val kind: ShareLink.Kind, val name: String, val data: String)

    private companion object {
        /** A link of each kind made by the first version that made them. Add to these, never change one. */
        val SENT = listOf(
            Sent(
                ShareLink.Kind.THEME,
                "Midnight Tram",
                "AXoMg3bbksFxGm-I6L75ZqbkgRyjEAJKR0T05YwNLIANwdG-3GhfbrQvN9qXG-3LjfblRvtyo3250b7caF9utC832pcb7cvR" +
                "vi8HAA",
            ),
            Sent(
                ShareLink.Kind.LAYOUT,
                "Braille (Unicode)",
                "AQ-6vdzLasJAFAbgV3HZbkrVXleFvkPXpWpKba32Lu3OigZvSUVEVNTZSBbFjeBG4svME_QRauKi-f-BksnCTSDBjzkQc0bh" +
                "P9nGDErKqzZnXBr5v3-H55trsZ2LfDZdyBi7wfEU_4Mhp1OkmATH2DenEPB5xHSZFEsESwZFBm0EbQYGgx6CHoMnBmMEYwYv" +
                "DFYIVgzeGUwRTBm8MqgjqDPIMugi6CpTJwxsBDaDB87SSVFCUmJyxWtYCCwGzwz6CPoMMgwaCBoMrhkMEQyVORIGHQQdBjcM" +
                "BggGDG4ZVBBUGNwxMBGYDHLKrTOdCBMlUixwoQUv9MGVzRDMlBETBjUENQZpBg4Ch8EbgzKCMoMUgxGCkTKiwqCFoMXgnoFA" +
                "IJRQ5PoSkuZ3tOToWTyRjJSBlcLFIl21SBeL_Jk0v7QjpLEIGVIp5ljbnGvb8_LT4tM_Vv_PkkrbCh8nDfwK91_EE741xnW_" +
                "lgndJyWp20sPdDfaQ93me6TbfI91m--J7r55qtut971e6sWIfwE",
            ),
            Sent(
                ShareLink.Kind.SNIPPETS,
                "Casual hello",
                "AcdMq6b_sQvuRcAgVyjOz00FNvYVkioVwB1G-FkDHqnAgNdRUDFUVPADxpVCSb5CLkhDZX6pHtaTFTJAGhTwnq9gjHa-ApbD" +
                "DpwTi0sTcxTAhiE5JhPoEB2FjPyCVJAD1ItSFVKAXZZ0hXKgOkXszskk0S2xtQA",
            ),
        )
    }
}
