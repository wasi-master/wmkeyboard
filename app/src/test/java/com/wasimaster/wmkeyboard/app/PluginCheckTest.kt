package com.wasimaster.wmkeyboard.app

import com.wasimaster.wmkeyboard.core.plugins.PluginFile
import com.wasimaster.wmkeyboard.core.plugins.PluginImportResult
import com.wasimaster.wmkeyboard.core.plugins.PluginManifest
import com.wasimaster.wmkeyboard.core.plugins.PluginManifestCodec
import com.wasimaster.wmkeyboard.core.plugins.PluginManifestResult
import com.wasimaster.wmkeyboard.core.plugins.PluginPackage
import com.wasimaster.wmkeyboard.core.plugins.PluginStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.CountDownLatch

/** The install dialogs' check: off the main thread, with each answer only for its own file. */
class PluginCheckTest {

    @get:Rule
    val temp = TemporaryFolder()

    private fun plugin(id: String): ByteArray = ByteArrayOutputStream().also {
        val manifest = PluginManifest(format = PluginManifestCodec.FORMAT, id = id, name = "Demo", pluginVersion = "1.0")
        PluginFile.write(it, manifest, "x = 1")
    }.toByteArray()

    private fun idOf(checked: PluginPackage?): String? = (checked?.manifest as? PluginManifestResult.Ok)?.manifest?.id

    /** A file that opens only once [gate] lets it, and says when something is waiting for it. */
    private class Slow(private val bytes: ByteArray) {
        val started = CountDownLatch(1)
        val gate = CountDownLatch(1)
        fun open(): InputStream {
            started.countDown()
            gate.await()
            return bytes.inputStream()
        }
    }

    @Test
    fun `a check runs off the thread that asks for it, once`() = runBlocking {
        var opened = 0
        var thread: Thread? = null
        val check = PluginCheck {
            opened++
            thread = Thread.currentThread()
            plugin("com.example.one").inputStream()
        }
        assertNull(check.result)
        check.run()
        val first = check.result
        assertEquals("com.example.one", idOf(first))
        assertNotSame(Thread.currentThread(), thread)
        check.run()
        assertSame(first, check.result)
        assertEquals(1, opened)
    }

    @Test
    fun `there is nothing to install until the check is done`() = runBlocking {
        val file = Slow(plugin("com.example.one"))
        val check = PluginCheck(file::open)
        val job = launch { check.run() }
        withContext(Dispatchers.IO) { file.started.await() }
        assertNull(check.result)
        file.gate.countDown()
        job.join()
        assertEquals("com.example.one", idOf(check.result))
    }

    @Test
    fun `a late answer stays with its own file`() = runBlocking {
        val slow = Slow(plugin("com.example.slow"))
        val old = PluginCheck(slow::open)
        val new = PluginCheck { plugin("com.example.new").inputStream() }
        val job = launch { old.run() }
        withContext(Dispatchers.IO) { slow.started.await() }
        new.run()
        slow.gate.countDown()
        job.join()
        assertEquals("com.example.new", idOf(new.result))
        assertEquals("com.example.slow", idOf(old.result))
    }

    @Test
    fun `a check whose dialog has closed gives no answer`() = runBlocking {
        val file = Slow(plugin("com.example.one"))
        val check = PluginCheck(file::open)
        val job = launch { check.run() }
        withContext(Dispatchers.IO) { file.started.await() }
        job.cancel()
        file.gate.countDown()
        job.join()
        assertNull(check.result)
    }

    @Test
    fun `a check that fails never passes`() {
        class Breaks(private val failure: Throwable) : InputStream() {
            override fun read(): Int = throw failure
        }
        val failures = listOf<() -> InputStream>(
            { throw IOException("gone") },
            { throw StackOverflowError() },
            { Breaks(IOException("stopped")) },
            { Breaks(OutOfMemoryError()) },
        )
        for (open in failures) {
            val check = PluginCheck(open)
            runBlocking { check.run() }
            val checked = checkNotNull(check.result)
            assertEquals(PluginManifestResult.NotAPlugin, checked.manifest)
            val store = PluginStore(temp.newFolder())
            assertEquals(PluginImportResult.Failed, PluginFile.install(checked, store))
            assertTrue(store.plugins().isEmpty())
        }
    }

    @Test
    fun `files are asked about one at a time`() {
        val queue = PluginInstallQueue<String>()
        assertNull(queue.current)
        queue.start(listOf("a", "b"))
        val a = checkNotNull(queue.current)
        assertEquals("a", a.file)
        assertTrue(queue.finish(a))
        assertEquals("b", queue.current?.file)
        assertTrue(queue.finish(checkNotNull(queue.current)))
        assertNull(queue.current)
        queue.start(emptyList())
        assertNull(queue.current)
    }

    @Test
    fun `an old dialog can't close or skip a new one, even for the same file`() {
        val queue = PluginInstallQueue<String>()
        queue.start(listOf("a"))
        val old = checkNotNull(queue.current)
        queue.start(listOf("a", "b"))
        val new = checkNotNull(queue.current)
        assertNotSame(old, new)
        assertFalse(queue.finish(old))
        assertSame(new, queue.current)
        // Nor can one that finishes twice, as when a dialog closes during its install.
        assertTrue(queue.finish(new))
        assertFalse(queue.finish(new))
        assertEquals("b", queue.current?.file)
    }
}
