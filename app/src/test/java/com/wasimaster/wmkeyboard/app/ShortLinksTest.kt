package com.wasimaster.wmkeyboard.app

import com.wasimaster.wmkeyboard.core.addons.AddonRepoCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Short links (`https://wmkeyboard.app/II`) against the bundled code list.
 *
 * The expected codes here are the ones `docs/src/lib/short-links.ts` makes
 * for the same addresses, so the app and the site read every link alike. They
 * are also a promise: the list is append-only, and a code that already went
 * out in a chat has to keep opening what it opened then.
 */
class ShortLinksTest {

    private val table = ShortLinkTable.parse(File("src/main/link-codes.txt").readText())
    private val site = "https://wmkeyboard.app"

    private fun open(url: String) = WebOpenLink.open(url) { table }

    private fun link(url: String) = (open(url) as? ShortLinks.Decoded.Link)?.link

    @Test
    fun `codes count up through one, two and three characters`() {
        assertEquals("A", ShortLinks.codeFor(0))
        assertEquals("Z", ShortLinks.codeFor(25))
        assertEquals("AA", ShortLinks.codeFor(26))
        assertEquals("Z_", ShortLinks.codeFor(26 + 1664 - 1))
        assertEquals("AAA", ShortLinks.codeFor(26 + 1664))
        for (n in 0 until 300_000 step 7) assertEquals(n, ShortLinks.positionOf(ShortLinks.codeFor(n)))
    }

    @Test
    fun `only a capital starts a code`() {
        assertNull(ShortLinks.positionOf(""))
        assertNull(ShortLinks.positionOf("a"))
        assertNull(ShortLinks.positionOf("0A"))
        assertNull(ShortLinks.positionOf("A!"))
        assertNull(ShortLinks.positionOf("AAAAAA"))
    }

    @Test
    fun `shared codes keep their meaning`() {
        val expected = mapOf(
            "II" to "wmkeyboard://settings/emoji?setting=langemoji_emoji_row_title",
            "A" to "wmkeyboard://settings",
            "C" to "wmkeyboard://settings/typing",
            "A0" to "wmkeyboard://settings/themes",
            "o/Ch/en_US" to "wmkeyboard://settings/language/en_US",
            "DN" to "wmkeyboard://settings/tool/CLIPBOARD",
            "o/AKO/mode_browser" to "wmkeyboard://settings/mode_edit/mode_browser?setting=modes_use_title",
            "o/CQ/p1/caf%C3%A9" to "wmkeyboard://settings/vocab/word/p1/caf%C3%A9",
            "Mr" to "wmkeyboard://settings/typing/corrections?setting=typing_autocorrect_title",
            "B_" to "wmkeyboard://addons",
            "o/CA/github.com/a/b" to "wmkeyboard://repo?url=https%3A%2F%2Fgithub.com%2Fa%2Fb",
            "o/CC/blockland" to
                "wmkeyboard://addon?repo=https%3A%2F%2Fgithub.com%2Fwasi-master%2Fwmkeyboard-addon-repository&id=blockland",
            "o/CB/my%20pack/codeberg.org/x/y" to "wmkeyboard://addon?repo=https%3A%2F%2Fcodeberg.org%2Fx%2Fy&id=my%20pack",
            "o/CD/pair?h=192.168.1.4&p=1716&t=abc" to "wmkeyboard://pair?h=192.168.1.4&p=1716&t=abc",
            "o/ANl/my%20theme" to
                "wmkeyboard://addon?repo=https%3A%2F%2Fgithub.com%2Fwasi-master%2Fwmkeyboard-community-addons&id=my%20theme",
            "ANm#AQID_-" to "wmkeyboard://share/theme?d=AQID_-",
            "ANn#AQID_-" to "wmkeyboard://share/layout?d=AQID_-",
            "ANo#AQID_-" to "wmkeyboard://share/snippets?d=AQID_-",
            "ANp#AQID_-" to "wmkeyboard://share/settings?d=AQID_-",
            // Cut off at the hash: still opens, and the dialog says what is wrong.
            "ANm" to "wmkeyboard://share/theme?d=",
            "t#AQID_-" to "wmkeyboard://share/theme?d=AQID_-",
            "l#AQID_-" to "wmkeyboard://share/layout?d=AQID_-",
            "n#AQID_-" to "wmkeyboard://share/snippets?d=AQID_-",
            "s/#AQID_-" to "wmkeyboard://share/settings?d=AQID_-",
        )
        for ((path, app) in expected) assertEquals(path, app, link("$site/$path"))
    }

    @Test
    fun `every spelling of a code opens the same thing`() {
        val app = "wmkeyboard://settings/emoji?setting=langemoji_emoji_row_title"
        for (path in listOf("/II", "/II/", "/o/II", "/o/II/", "/open/II", "/open/II/", "/II?fbclid=x", "/II#top")) {
            assertEquals(path, app, link("$site$path"))
            assertEquals(path, app, link("https://wmkeyboard.pages.dev$path"))
        }
    }

    @Test
    fun `a code past the end of the list is from a newer version`() {
        assertEquals(ShortLinks.Decoded.Newer, open("$site/${ShortLinks.codeFor(table.keys.size)}"))
        assertEquals(ShortLinks.Decoded.Newer, open("$site/Zzzz"))
    }

    @Test
    fun `nothing else on the site is a short link`() {
        assertNull(open("$site/typing/"))
        assertNull(open("$site/"))
        assertNull(open("$site/o/"))
        assertNull(open("$site/open/extra/"))
        assertNull(open("$site/opensource/"))
        // A screen that takes an argument needs it, and one that takes none refuses one.
        assertNull(open("$site/Ch"))
        assertNull(open("$site/o/C/extra"))
        assertNull(open("https://evil.example/II"))
    }

    @Test
    fun `the long forms still work beside the short ones`() {
        assertEquals("wmkeyboard://settings/themes", link("$site/open/#wmkeyboard://settings/themes"))
        assertEquals("wmkeyboard://settings/themes", link("$site/open/?route=themes"))
    }

    @Test
    fun `every code in the list is a target the app can name`() {
        val name = Regex("[a-z][a-z0-9_]{0,127}")
        val kinds = setOf(
            "addons", "repo", "addon", "official", "link", "community", "theme", "layout", "snippets", "settings",
        )
        val seen = HashSet<String>()
        for (key in table.keys) {
            if (key == "-") continue
            assertTrue("listed twice: $key", seen.add(key))
            val parts = key.split(' ')
            when (parts[0]) {
                "r" -> assertTrue("no screen: $key", parts.size == 2 && SettingsRoutes.patternOf(parts[1]) != null)
                "s" -> assertTrue(
                    "no row: $key",
                    parts.size == 3 && SettingsRoutes.patternOf(parts[1]) != null && name.matches(parts[2]),
                )
                "k" -> assertTrue("no such kind: $key", parts.size == 2 && parts[1] in kinds)
                else -> throw AssertionError("not a target: $key")
            }
        }
    }

    @Test
    fun `a copied link turns into its own code`() {
        table.keys.forEachIndexed { i, key ->
            if (key.startsWith("k") || key == "-" || key.contains('{')) return@forEachIndexed
            val app = (ShortLinks.decode(listOf(ShortLinks.codeFor(i)), "", table) as ShortLinks.Decoded.Link).link
            assertEquals(key, ShortLinks.codeFor(i), ShortLinks.encode(app, table))
        }
        assertEquals(
            "o/AKO/mode_browser",
            ShortLinks.encode("wmkeyboard://settings/mode_edit/mode_browser?setting=modes_use_title&since=0.5.12", table),
        )
        assertEquals("Mr", ShortLinks.encode("wmkeyboard://setting/typing_autocorrect_title?since=0.6.1", table))
    }

    @Test
    fun `an add-on's link opens the page it was copied from`() {
        val official = "https://github.com/wasi-master/wmkeyboard-addon-repository"
        val community = "https://github.com/wasi-master/wmkeyboard-community-addons"
        val sent = listOf(
            Triple(official, "blockland", "o/CC/blockland"),
            Triple(community, "my theme", "o/ANl/my%20theme"),
            Triple("https://codeberg.org/x/y", "my pack", "o/CB/my%20pack/codeberg.org/x/y"),
        )
        for ((repository, id, path) in sent) {
            assertEquals(path, ShortLinks.encodeAddon(repository, id, table))
            // The app holds the address of the manifest, not the one that was typed.
            val manifest = AddonRepoCodec.resolveManifestUrl(repository)!!
            val copied = ShortLinks.encodeAddon(manifest, id, table)!!
            assertEquals(
                AddonDeepLink.routeFor(link("$site/$path")),
                AddonDeepLink.routeFor(link("$site/$copied")),
            )
        }
    }

    @Test
    fun `the copied web link is the short one when the list has the row`() {
        val app = SettingLinks.appLink("emoji", "langemoji_emoji_row_title", "0.5.9")
        assertEquals("$DOCS_URL/II", SettingLinks.webLink(app, table))
        assertEquals("$DOCS_URL/open/#$app", SettingLinks.webLink(app, null))
        val unknown = SettingLinks.appLink("typing", "typing_no_such_row_title", "")
        assertEquals("$DOCS_URL/open/#$unknown", SettingLinks.webLink(unknown, table))
    }
}
