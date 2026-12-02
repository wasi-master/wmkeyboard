package com.wasimaster.wmkeyboard.app

import com.wasimaster.wmkeyboard.core.util.AppName
import com.wasimaster.wmkeyboard.core.util.VideoGifShareAlias
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * "Add to My GIFs" in other apps' share sheets (#1652). It has to stay a
 * choice of its own: for one video, and beside the share targets that
 * already take one, which it must not replace.
 */
class VideoGifShareManifestTest {

    private val manifest = File("src/main/AndroidManifest.xml").readText()
        .replace(Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL), "")

    private val aliases: Map<String, Pair<String, String>> =
        Regex("""<activity-alias\s([^>]*)>(.*?)</activity-alias>""", RegexOption.DOT_MATCHES_ALL)
            .findAll(manifest)
            .associate { attribute(it.groupValues[1], "name") to (it.groupValues[1] to it.groupValues[2]) }

    private fun attribute(attributes: String, name: String): String =
        Regex("""android:$name="([^"]*)"""").find(attributes)?.groupValues?.get(1).orEmpty()

    private fun values(body: String, pattern: String) = Regex(pattern).findAll(body).map { it.groupValues[1] }.toList()

    @Test
    fun `it takes one shared video and nothing else`() {
        val (attributes, body) = aliases.getValue(ALIAS)
        assertEquals("true", attribute(attributes, "exported"))
        assertFalse(attribute(attributes, "enabled") == "false")
        assertEquals(VideoGifShareActivity::class.java.name, attribute(attributes, "targetActivity"))
        assertEquals(listOf("android.intent.action.SEND"), values(body, """<action android:name="([^"]*)""""))
        assertEquals(listOf("video/*"), values(body, """android:mimeType="([^"]*)""""))
        // Every <data> tag in a filter is joined with the others, so one more would widen it.
        assertEquals(1, Regex("<data\\b").findAll(body).count())
    }

    @Test
    fun `nothing else answers for videos alone, and what takes any file still does`() {
        assertEquals(1, Regex("""android:mimeType="video/""").findAll(manifest).count())
        for (alias in listOf("com.wasimaster.wmkeyboard.app.KdeShareAlias", AppName.Entry.SEND.fullAlias)) {
            assertEquals(listOf("*/*"), values(aliases.getValue(alias).second, """android:mimeType="([^"]*)""""))
        }
    }

    @Test
    fun `its activity is only reached through the alias, and comes before it`() {
        val name = """android:name="${VideoGifShareActivity::class.java.name}""""
        val activity = Regex("""<activity\s[^>]*${Regex.escape(name)}[^>]*/>""").find(manifest)!!
        assertEquals("false", attribute(activity.value, "exported"))
        assertTrue(activity.range.first < manifest.indexOf("""android:name="$ALIAS""""))
    }

    @Test
    fun `its label names the pack the GIF goes to`() {
        assertEquals("@string/video_gif_share_label", attribute(aliases.getValue(ALIAS).first, "label"))
        val strings = File("src/main/res/values/strings.xml").readText()
        fun text(name: String) = Regex("""<string name="$name">([^<]*)</string>""").find(strings)!!.groupValues[1]
        assertEquals("Add to " + text("offline_gifs_own_pack_name"), text("video_gif_share_label"))
    }

    @Test
    fun `the switch under Tools, GIFs names this alias`() {
        assertEquals(ALIAS, VideoGifShareAlias.NAME)
    }

    private companion object {
        const val ALIAS = "com.wasimaster.wmkeyboard.app.VideoGifShareAlias"
    }
}
