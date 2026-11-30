package com.wasimaster.wmkeyboard.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.wasimaster.wmkeyboard.core.plugins.PluginFile
import com.wasimaster.wmkeyboard.core.plugins.PluginPackage
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStream

/**
 * Reads and checks one plugin file, the one [open] opens, for an install dialog.
 *
 * Off the main thread, because the check compiles every regular expression in
 * the manifest's grammars. Each file has a check of its own that keeps its own
 * answer, so a late one can't show up for another file.
 */
internal class PluginCheck(private val open: () -> InputStream) {

    /** The file, or null until it has been checked. Only this can be installed. */
    var result: PluginPackage? by mutableStateOf(null)
        private set

    /** Fills in [result], unless it is cancelled first. */
    suspend fun run(dispatcher: CoroutineDispatcher = Dispatchers.IO) {
        if (result == null) result = withContext(dispatcher) { readNow(open) }
    }

    companion object {
        /**
         * [PluginFile.open], and [PluginPackage.UNREADABLE] when anything goes
         * wrong, so a check that fails never passes. Not for the main thread.
         */
        fun readNow(open: () -> InputStream): PluginPackage =
            runCatching { open().use(PluginFile::open) }.getOrDefault(PluginPackage.UNREADABLE)
    }
}

/** The plugin file [open] opens, or null while it is being checked. [request] says which file that is. */
@Composable
internal fun rememberPluginPackage(request: Any, open: () -> InputStream): PluginPackage? {
    val check = remember(request) { PluginCheck(open) }
    LaunchedEffect(check) { check.run() }
    return check.result
}

/**
 * The plugin files to ask about, each in a dialog of its own. Two requests are
 * never the same one, even for the same file.
 */
internal class PluginInstallQueue<T> {

    /** One dialog, for [file]. */
    class Request<T>(val file: T)

    /** The dialog to show, or null for none. */
    var current: Request<T>? by mutableStateOf(null)
        private set

    private var waiting = emptyList<T>()

    /** Asks about [files] in turn, in place of whatever was being asked about. */
    fun start(files: List<T>) {
        waiting = files
        next()
    }

    /**
     * Moves on from [request] and returns true. When its dialog is not the one
     * showing any more, does nothing and returns false.
     */
    fun finish(request: Request<T>): Boolean {
        if (current !== request) return false
        next()
        return true
    }

    private fun next() {
        current = waiting.firstOrNull()?.let(::Request)
        waiting = waiting.drop(1)
    }
}
