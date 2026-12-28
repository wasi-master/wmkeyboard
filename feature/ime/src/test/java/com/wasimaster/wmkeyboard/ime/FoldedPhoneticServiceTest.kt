package com.wasimaster.wmkeyboard.ime

import com.wasimaster.wmkeyboard.core.dictionaries.DictionaryStore
import com.wasimaster.wmkeyboard.core.prediction.CustomDictionaries
import com.wasimaster.wmkeyboard.core.prediction.PackedTrie
import com.wasimaster.wmkeyboard.core.prediction.PackedTrieCodec
import com.wasimaster.wmkeyboard.core.prediction.PhoneticScheme
import com.wasimaster.wmkeyboard.core.prediction.PhoneticSchemes
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.core.transliteration.PhoneticIndex
import com.wasimaster.wmkeyboard.core.transliteration.PhoneticTables
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/**
 * Which phonetic table a Greeklish keyboard reads its downloaded list through:
 * the published one, or for want of it the one the phone folds and keeps. How
 * the kept file goes stale is `FoldedPhoneticTest`'s, in `:app`.
 */
@RunWith(RobolectricTestRunner::class)
class FoldedPhoneticServiceTest {

    private val context = RuntimeEnvironment.getApplication()
    private val kept = DictionaryStore.foldedPhoneticFile(context.cacheDir, "el")
    private val words = listOf("καλή" to 700, "καλοί" to 600, "θέλω" to 500)

    @Before
    fun install() {
        context.filesDir.resolve("dict").deleteRecursively()
        CustomDictionaries.languageDir(context.filesDir, "el").deleteRecursively()
        kept.delete()
        val list = DictionaryStore.downloadedFile(context.filesDir, "el")
        list.parentFile!!.mkdirs()
        list.outputStream().use { PackedTrieCodec.write(PackedTrie.of(words), it) }
        // Not the entry a table is published for, so nothing is fetched.
        DictionaryStore.writeSourceEntryId(context.filesDir, "el", "el_aosp")
    }

    private fun index(unlocked: Boolean = true): PhoneticIndex {
        val service = GlideKeyboard(RecordingEditor())
        seedState(service, glideReadyState(settings = KeyboardSettings(learnFromTyping = false)))
        WMKeyboardService::class.java.getDeclaredField("userUnlocked").apply { isAccessible = true }.setBoolean(service, unlocked)
        return WMKeyboardService::class.java.getDeclaredMethod("phoneticIndex", PhoneticScheme::class.java).run {
            isAccessible = true
            invoke(service, PhoneticSchemes.forLanguage("el")) as PhoneticIndex
        }
    }

    @Test
    fun `a list with no published table is folded into a file the next start reads`() {
        assertEquals(listOf("καλή", "καλοί"), index().lookup("kali"))
        assertTrue(kept.setLastModified(1_700_000_000_000L))
        assertEquals(listOf("καλή", "καλοί"), index().lookup("kali"))
        assertEquals(1_700_000_000_000L, kept.lastModified())
    }

    @Test
    fun `the user's own list is laid over it and never kept in it`() {
        val own = File(CustomDictionaries.languageDir(context.filesDir, "el"), "own.txt")
        own.parentFile!!.mkdirs()
        own.writeText("καλοί 900\nξέρω 40\n")
        val index = index()
        // A word in both lists is filed twice, and the strip shows it once.
        assertEquals(listOf("καλοί", "καλή"), index.lookup("kali").distinct())
        assertEquals(listOf("καλοί", "καλή"), index.completions("καλ", 5))
        assertEquals(40, index.frequencyOf("ξέρω"))
        assertTrue(own.delete())
        assertEquals(listOf("καλή", "καλοί"), index().lookup("kali"))
        assertEquals(0, index().frequencyOf("ξέρω"))
    }

    @Test
    fun `a locked boot reads no list and writes nothing`() {
        assertTrue(index(unlocked = false).isEmpty)
        assertFalse(kept.exists())
    }

    @Test
    fun `a published table takes its place`() {
        index()
        assertTrue(kept.isFile)
        DictionaryStore.phoneticFile(context.filesDir, "el").outputStream().use {
            PhoneticTables.write("el", words, it, sourceTag = "el_aosp", sourceWords = words.size)
        }
        assertEquals(listOf("καλή", "καλοί"), index().lookup("kali"))
        assertFalse(kept.exists())
    }
}
