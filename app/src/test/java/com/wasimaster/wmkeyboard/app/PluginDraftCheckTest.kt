package com.wasimaster.wmkeyboard.app

import com.wasimaster.wmkeyboard.core.plugins.PluginManifest
import com.wasimaster.wmkeyboard.core.plugins.PluginManifestCodec
import com.wasimaster.wmkeyboard.core.plugins.PluginSyntaxSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch

/** The plugin editor's checks: off the main thread, and only ever about what is there now. */
class PluginDraftCheckTest {

    private fun manifest(name: String = "Demo", match: String? = null) = PluginManifest(
        format = PluginManifestCodec.FORMAT,
        id = "com.example.demo",
        name = name,
        pluginVersion = "1.0",
        syntax = listOfNotNull(match).map {
            PluginSyntaxSpec(
                id = "demo",
                extensions = listOf("demo"),
                grammar = Json.parseToJsonElement("""{"rules": [{"match": "$it", "kind": "keyword"}]}"""),
            )
        },
    )

    /** An answer that comes only once [gate] lets it, and says when something is waiting for it. */
    private class Slow {
        val started = CountDownLatch(1)
        val gate = CountDownLatch(1)
        fun pause() {
            started.countDown()
            gate.await()
        }

        suspend fun awaitStart() = withContext(Dispatchers.IO) { started.await() }
    }

    @Test
    fun `a draft is checked off the thread that asks, by the install's own rules`() = runBlocking {
        var thread: Thread? = null
        val check = PluginDraftCheck(
            current = { manifest() },
            accepts = {
                thread = Thread.currentThread()
                true
            },
        )
        assertTrue(checkNotNull(check.run()).ok)
        assertNotSame(Thread.currentThread(), thread)

        assertTrue(checkNotNull(PluginDraftCheck(current = { manifest(match = "a") }).run()).ok)
        assertFalse(checkNotNull(PluginDraftCheck(current = { manifest(match = "(") }).run()).ok)
        assertFalse(checkNotNull(PluginDraftCheck(current = { manifest(name = "") }).run()).ok)
    }

    @Test
    fun `a draft that changes during its check is checked again`() = runBlocking {
        val slow = Slow()
        var current = manifest("Old")
        val seen = ArrayList<String>()
        val check = PluginDraftCheck(
            current = { current },
            accepts = {
                seen += it.name
                if (it.name == "Old") slow.pause()
                it.name == "Old"
            },
        )
        val result = async { check.run() }
        slow.awaitStart()
        current = manifest("New")
        slow.gate.countDown()
        val checked = checkNotNull(result.await())
        assertEquals("New", checked.manifest.name)
        // The old draft passed, the new one didn't.
        assertFalse(checked.ok)
        assertEquals(listOf("Old", "New"), seen)
    }

    @Test
    fun `one check runs at a time, and another can follow it`() = runBlocking {
        val slow = Slow()
        val check = PluginDraftCheck(
            current = { manifest() },
            accepts = {
                slow.pause()
                true
            },
        )
        val first = async { check.run() }
        slow.awaitStart()
        assertNull(check.run())
        slow.gate.countDown()
        assertTrue(checkNotNull(first.await()).ok)
        assertNotNull(check.run())
    }

    @Test
    fun `a cancelled check gives no answer and doesn't block the next`() = runBlocking {
        val slow = Slow()
        val check = PluginDraftCheck(
            current = { manifest() },
            accepts = {
                slow.pause()
                true
            },
        )
        var result: PluginDraftCheck.Result? = null
        val job = launch { result = check.run() }
        slow.awaitStart()
        job.cancel()
        slow.gate.countDown()
        job.join()
        assertNull(result)
        assertTrue(checkNotNull(check.run()).ok)
    }

    @Test
    fun `a check that fails is not a pass`() = runBlocking {
        for (failure in listOf(IllegalStateException(), StackOverflowError(), OutOfMemoryError())) {
            assertFalse(checkNotNull(PluginDraftCheck(current = { manifest() }, accepts = { throw failure }).run()).ok)
            val grammars = PluginGrammarCheck(manifest(match = "a")) { throw failure }
            grammars.run()
            assertEquals(false, grammars.ok)
        }
    }

    @Test
    fun `grammars are checked once, off the thread that asks, and not when there are none`() = runBlocking {
        var checks = 0
        var thread: Thread? = null
        val grammars = PluginGrammarCheck(manifest(match = "a")) {
            checks++
            thread = Thread.currentThread()
            true
        }
        assertNull(grammars.ok)
        grammars.run()
        grammars.run()
        assertEquals(true, grammars.ok)
        assertEquals(1, checks)
        assertNotSame(Thread.currentThread(), thread)

        val none = PluginGrammarCheck(manifest()) { error("there is nothing to check") }
        assertEquals(true, none.ok)
        none.run()
        assertEquals(true, none.ok)
    }

    @Test
    fun `a form's late answer about grammars stays with them`() = runBlocking {
        val slow = Slow()
        val old = PluginGrammarCheck(manifest(match = "a")) {
            slow.pause()
            true
        }
        val new = PluginGrammarCheck(manifest(match = "("))
        val job = launch { old.run() }
        slow.awaitStart()
        new.run()
        slow.gate.countDown()
        job.join()
        assertEquals(true, old.ok)
        assertEquals(false, new.ok)

        val closing = Slow()
        val closed = PluginGrammarCheck(manifest(match = "a")) {
            closing.pause()
            true
        }
        val left = launch { closed.run() }
        closing.awaitStart()
        left.cancel()
        closing.gate.countDown()
        left.join()
        assertNull(closed.ok)
    }

    @Test
    fun `a form given the grammars' answer lists what an install would refuse`() {
        for (draft in listOf(manifest(), manifest(match = "a"), manifest(match = "("), manifest(name = "", match = "("))) {
            assertEquals(
                PluginManifestCodec.problems(draft),
                PluginManifestCodec.problems(draft, syntaxOk = PluginManifestCodec.grammarsOk(draft)),
            )
        }
        // Until that answer is in, everything else is still listed.
        val fields = PluginManifestCodec.problems(manifest(name = "", match = "("), syntaxOk = true).map { it.field }
        assertEquals(listOf(PluginManifestCodec.Field.NAME), fields)
    }
}
