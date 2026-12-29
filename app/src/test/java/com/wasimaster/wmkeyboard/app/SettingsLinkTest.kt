package com.wasimaster.wmkeyboard.app

import com.wasimaster.wmkeyboard.core.settings.SettingCodes
import com.wasimaster.wmkeyboard.core.settings.SettingsBackup
import com.wasimaster.wmkeyboard.core.settings.SettingsBackup.Entry
import com.wasimaster.wmkeyboard.core.settings.SettingsHistory
import com.wasimaster.wmkeyboard.core.settings.SettingsLink
import java.io.File
import java.util.zip.CRC32
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Changed settings as a link ([SettingsLink]), and the table their numbers come
 * from. A link outlives the version that made it, so most of this is one side
 * being older or newer than the other.
 */
class SettingsLinkTest {

    private val text = File("src/main/assets/${SettingCodes.ASSET}").readText()
    private val codes = SettingCodes.parse(text)
    private val lines = text.lines().filter { it.isNotEmpty() && !it.startsWith("#") }
    private val keys = lines.filter { !it.startsWith("w ") }
    private val words = lines.filter { it.startsWith("w ") }.map { it.substring(2) }

    private val some = listOf(
        Entry("dynamic_color", "boolean", false),
        Entry("theme_mode", "string", words.first()),
        Entry("auto_theme_day_start", "int", 420),
        Entry("photo_pool_target", "int", -3),
    )

    private fun read(bytes: ByteArray?, table: SettingCodes = codes) = SettingsLink.read(bytes!!, table)

    private fun sample(line: String): Entry {
        val key = line.substringAfter(' ')
        return when (line[0]) {
            'b' -> Entry(key, "boolean", key.length % 2 == 0)
            'i' -> Entry(key, "int", key.hashCode() % 5000)
            'l' -> Entry(key, "long", key.hashCode().toLong() * 1000)
            'f' -> Entry(key, "float", if (key.length % 2 == 0) 0.85f else 1f / 3f)
            'c' -> Entry(key, "string", words[key.length] + "," + words[key.length + 7])
            's' -> Entry(key, "string", "Hello, “$key” ঠিক আছে")
            else -> Entry(key, "stringSet", setOf(words[key.length], "ß $key"))
        }
    }

    @Test
    fun `every setting in the table comes back as it was sent`() {
        val all = keys.filter { it[1] != '-' }.map(::sample)
        val back = read(SettingsLink.write(all, codes)) as SettingsLink.Read.Settings
        assertEquals(0, back.skipped)
        assertEquals(all.sortedBy { it.name }, back.entries.sortedBy { it.name })
    }

    @Test
    fun `the extremes of a number survive`() {
        val key = keys.first { it.startsWith("i ") }.substring(2)
        val decimal = keys.first { it.startsWith("f ") }.substring(2)
        for (value in listOf(0, 1, -1, Int.MAX_VALUE, Int.MIN_VALUE)) {
            val entries = listOf(Entry(key, "int", value))
            assertEquals(SettingsLink.Read.Settings(entries, 0), read(SettingsLink.write(entries, codes)))
        }
        for (value in listOf(0f, -0.5f, 0.07f, 1.005f, Float.MAX_VALUE, Float.MIN_VALUE)) {
            val entries = listOf(Entry(decimal, "float", value))
            assertEquals(SettingsLink.Read.Settings(entries, 0), read(SettingsLink.write(entries, codes)))
        }
    }

    @Test
    fun `thirty switches are a short link`() {
        val thirty = keys.filter { it.startsWith("b ") }.filterIndexed { i, _ -> i % 20 == 0 }.take(30)
            .map { Entry(it.substring(2), "boolean", true) }
        val length = ShareLink.packSettings(thirty, codes)!!.length
        assertTrue("$length characters", length <= 100)
    }

    @Test
    fun `an older version reads what it has and counts the rest`() {
        val later = keys.takeLast(3).map(::sample)
        val older = SettingCodes.parse((lines - keys.takeLast(3).toSet()).joinToString("\n"))
        val back = read(SettingsLink.write(some + later, codes), older) as SettingsLink.Read.Settings
        assertEquals(3, back.skipped)
        assertEquals(some.toSet(), back.entries.toSet())
    }

    @Test
    fun `an older version drops only the setting whose choice it does not know`() {
        val entry = Entry("theme_mode", "string", words.last())
        val older = SettingCodes.parse(lines.dropLast(1).joinToString("\n"))
        val sent = SettingsLink.write(some.filter { it.name != "theme_mode" } + entry, codes)
        val back = read(sent, older) as SettingsLink.Read.Settings
        assertEquals(1, back.skipped)
        assertEquals(some.filter { it.name != "theme_mode" }.toSet(), back.entries.toSet())
    }

    @Test
    fun `a retired setting is stepped over`() {
        val later = SettingCodes.parse(lines.joinToString("\n") { if (it == "b dynamic_color") "b- dynamic_color" else it })
        val back = read(SettingsLink.write(some, codes), later) as SettingsLink.Read.Settings
        assertEquals(1, back.skipped)
        assertEquals(some.filter { it.name != "dynamic_color" }.toSet(), back.entries.toSet())
        assertNull(later.numberOf("dynamic_color"))
    }

    @Test
    fun `a later layout says so and a broken link is only broken`() {
        val sent = SettingsLink.write(some, codes)!!
        val body = byteArrayOf(9, 1, 2, 3)
        val sum = CRC32().apply { update(body) }.value.toByte()
        assertEquals(SettingsLink.Read.Newer, read(body + sum))
        assertEquals(SettingsLink.Read.Damaged, read(sent.copyOf(sent.size - 2)))
        assertEquals(SettingsLink.Read.Damaged, read(ByteArray(0)))
        for (i in sent.indices) {
            val changed = sent.copyOf().also { it[i] = (it[i] + 1).toByte() }
            assertEquals(SettingsLink.Read.Damaged, read(changed))
        }
    }

    @Test
    fun `the numbers that already went out in links stay put`() {
        fun crc(list: List<String>) = CRC32().apply { update(list.joinToString("\n").toByteArray()) }.value.toString(16)
        val firstKeys = keys.take(1588).map { it.replaceFirst("- ", " ") }
        assertEquals("a setting moved: put the lines back and add new ones at the end", "b97d40af", crc(firstKeys))
        val firstWords = words.take(1003).map { "w $it" }
        assertEquals("a choice moved: put the lines back and add new ones at the end", "3dc1cd2a", crc(firstWords))
    }

    @Test
    fun `a settings link that already went out still says the same`() {
        assertEquals("AQQEAAAUpAM5AmE", ShareLink.packSettings(some, codes))
        val back = ShareLink.unpackSettings("AQQEAAAUpAM5AmE", codes) as SettingsLink.Read.Settings
        assertEquals(some.toSet(), back.entries.toSet())
    }

    @Test
    fun `nothing private has a number`() {
        val named = keys.map { it.substringAfter(' ') }
        assertEquals("listed twice", named.size, named.toSet().size)
        assertEquals("listed twice", words.size, words.toSet().size)
        assertEquals(emptySet<String>(), named.toSet() intersect SettingsBackup.SECRET_KEYS)
        assertEquals(emptySet<String>(), named.toSet() intersect SettingsBackup.TRANSIENT_KEYS)
        // Undo covers only what the history follows, so a link sets nothing else.
        assertEquals(emptyList<String>(), named.filterNot { SettingsHistory.tracked(it) })
        val private = File("../scripts/setting-codes-private.txt").readLines().map { it.trim() }.toSet()
        assertEquals(emptySet<String>(), named.toSet() intersect private)
        for (key in SettingsBackup.SECRET_KEYS) assertNull(key, codes.shareable(Entry(key, "string", "x")))
    }

    @Test
    fun `a name made up on this phone stays on it`() {
        assertNull(codes.shareable(Entry("keyboard_theme_id", "string", "custom_1735480000000")))
        val list = "${words[0]},custom_1735480000000,${words[1]}"
        assertEquals("${words[0]},${words[1]}", codes.shareable(Entry("keyboard_theme_id", "string", list))?.value)
        assertNull("another type", codes.shareable(Entry("dynamic_color", "string", "true")))
        assertNull("not in the table", codes.shareable(Entry("no_such_setting", "boolean", true)))
        assertNull(SettingsLink.write(listOf(Entry("no_such_setting", "boolean", true)), codes))
    }
}
