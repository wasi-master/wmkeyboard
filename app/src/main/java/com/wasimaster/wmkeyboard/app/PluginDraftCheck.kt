package com.wasimaster.wmkeyboard.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.wasimaster.wmkeyboard.core.plugins.PluginManifest
import com.wasimaster.wmkeyboard.core.plugins.PluginManifestCodec
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Checks the plugin editor's manifest, [current], before it is saved as a file
 * or published to the community.
 *
 * Off the main thread, because [accepts] compiles every regular expression in
 * its grammars. Used from the main thread, one check at a time.
 */
internal class PluginDraftCheck(
    private val current: () -> PluginManifest,
    private val accepts: (PluginManifest) -> Boolean = { PluginManifestCodec.problems(it).isEmpty() },
) {

    /** What was checked, and whether an install would take it. */
    class Result(val manifest: PluginManifest, val ok: Boolean)

    private var running = false

    /**
     * Checks the manifest, and again for as long as it has changed meanwhile,
     * so the answer is always about the one there is now. Null when a check is
     * running already. One that fails is not a pass.
     */
    suspend fun run(dispatcher: CoroutineDispatcher = Dispatchers.IO): Result? {
        if (running) return null
        running = true
        try {
            while (true) {
                val manifest = current()
                val ok = withContext(dispatcher) { runCatching { accepts(manifest) }.getOrDefault(false) }
                if (current() == manifest) return Result(manifest, ok)
            }
        } finally {
            running = false
        }
    }
}

/**
 * Whether the grammars in one manifest are ones an install would take. The
 * editor's details form can't change them, so it checks them once rather than
 * with every letter typed.
 */
internal class PluginGrammarCheck(
    private val manifest: PluginManifest,
    private val accepts: (PluginManifest) -> Boolean = PluginManifestCodec::grammarsOk,
) {

    /** Null until they have been checked, which is right away when there are none. */
    var ok: Boolean? by mutableStateOf(if (manifest.syntax.isEmpty()) true else null)
        private set

    /** Fills in [ok], unless it is cancelled first. A check that fails is not a pass. */
    suspend fun run(dispatcher: CoroutineDispatcher = Dispatchers.IO) {
        if (ok == null) ok = withContext(dispatcher) { runCatching { accepts(manifest) }.getOrDefault(false) }
    }
}

/** [PluginGrammarCheck.ok] for [manifest], which is checked again only when its grammars change. */
@Composable
internal fun rememberGrammarsOk(manifest: PluginManifest): Boolean? {
    val check = remember(manifest.syntax) { PluginGrammarCheck(manifest) }
    LaunchedEffect(check) { check.run() }
    return check.ok
}
