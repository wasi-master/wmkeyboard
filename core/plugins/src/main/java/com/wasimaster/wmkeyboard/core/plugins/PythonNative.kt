package com.wasimaster.wmkeyboard.core.plugins

import androidx.annotation.Keep
import com.wasimaster.wmkeyboard.core.debug.DebugLog
import com.wasimaster.wmkeyboard.core.modules.FeatureModules
import com.wasimaster.wmkeyboard.core.modules.GatedLibrary
import com.wasimaster.wmkeyboard.core.modules.ModuleFailure
import com.wasimaster.wmkeyboard.core.modules.ModuleState
import com.wasimaster.wmkeyboard.core.modules.askAgain
import com.wasimaster.wmkeyboard.plugins.R
import kotlinx.coroutines.flow.StateFlow
import java.io.File

/**
 * JNI surface of `libwm_python_jni` (`native/wm-python-jni`): the PyMini-based
 * interpreter every plugin runs in, and the plugin editor's language tooling.
 * One library for both, behind the `plugins` gate (`:feature:plugins` on
 * Play), fetched when the user turns plugins on or opens the editor.
 *
 * Everything crosses as JSON strings. A session is a handle from
 * [nativeCreate], used on one thread at a time and freed with [nativeClose];
 * only [nativeCancel] may be called from another thread, which is how the
 * runtime's watchdog stops a script that overran its deadline. The shapes are
 * documented in `native/wm-python/src/host/` and decoded by [PythonSession].
 *
 * On a device the library comes through the gate. In a JVM unit test it is
 * the host build `native/wm-python-jni/build-host.sh` makes, found by walking
 * up from the working directory to `settings.gradle.kts`, or the file
 * `-Dwmkeyboard.python.lib` names.
 */
object PythonNative {
    const val LIBRARY = "wm_python_jni"

    private val library = GatedLibrary({ FeatureModules.plugins }) {
        runCatching { load() }
            .onFailure { DebugLog.w("plugins", "the plugin runtime did not load: ${it.javaClass.simpleName}: ${it.message}") }
            .isSuccess
    }

    /** Whether the library is loaded; tries to load it when the module is here. */
    val available: Boolean get() = if (onJvm) jvmLoaded else library.available

    /** Whether this build has it, counting a module not fetched yet. */
    val shipped: Boolean get() = onJvm || library.shipped

    /** Where the `plugins` module stands, for the screens that wait on it. */
    val moduleState: StateFlow<ModuleState> get() = FeatureModules.plugins.state

    /** What the last [requestModule] found: a failure it was retrying, else the state it left. */
    @Volatile
    private var asked: ModuleState? = null

    /** Asks for the module. Idempotent. */
    fun requestModule() {
        asked = FeatureModules.plugins.askAgain()
    }

    /**
     * What a plugin says while the runtime is not here: still downloading,
     * or why it is not, as Play or the download gave it, never "downloading"
     * for a fetch that failed (Telegram 12443), nor for a runtime that is on
     * the phone and will not load, which no wait changes (Telegram 16399).
     */
    fun notReady(): PluginText {
        val now = moduleState.value
        if (now == ModuleState.Installed) {
            return PluginText.of(
                if (available) R.string.core_plugins_error_runtime_not_started else R.string.core_plugins_error_runtime_not_loaded,
            )
        }
        // What the last request was retrying, while its retry has no answer
        // yet; a retry that failed since says so itself.
        val state = asked?.takeIf { now !is ModuleState.Missing && it is ModuleState.Missing && it.failed } ?: now
        if (state is ModuleState.Installing && state.totalBytes > 0 && state.bytes > 0) {
            val percent = (state.bytes * 100 / state.totalBytes).coerceIn(0, 100)
            return PluginText.of(R.string.core_plugins_error_not_ready_progress, percent.toString())
        }
        val message = ModuleFailure.notHere(state, R.string.core_plugins_error_not_ready, R.string.core_plugins_error_runtime_failed_online)
        return if (message.arg.isEmpty()) PluginText.of(message.res) else PluginText.of(message.res, message.arg)
    }

    // ART reports itself as Dalvik; Robolectric and plain JUnit run on a desktop JVM.
    internal val onJvm: Boolean = System.getProperty("java.vm.name") != "Dalvik"

    private val jvmLoaded: Boolean by lazy { runCatching { load() }.isSuccess }

    private fun load() {
        val explicit = System.getProperty("wmkeyboard.python.lib") ?: System.getenv("WM_PYTHON_LIB")
        when {
            !explicit.isNullOrEmpty() -> System.load(explicit)
            !onJvm -> FeatureModules.loadLibrary(LIBRARY)
            else -> {
                val host = hostLibrary() ?: error(
                    "libwm_python_jni is not built for this machine: run native/wm-python-jni/build-host.sh",
                )
                System.load(privateCopy(host).absolutePath)
            }
        }
    }

    /**
     * A copy for this class loader alone: a JVM binds a native library to the
     * first loader that loads its path, and Robolectric gives every sandbox
     * its own (the same fix as `NativeEngine`).
     */
    private fun privateCopy(library: File): File {
        val copy = File.createTempFile(LIBRARY, "." + library.extension)
        copy.deleteOnExit()
        library.copyTo(copy, overwrite = true)
        return copy
    }

    private fun hostLibrary(): File? {
        val names = listOf("libwm_python_jni.dylib", "libwm_python_jni.so", "wm_python_jni.dll")
        var dir: File? = File("").absoluteFile
        while (dir != null) {
            if (File(dir, "settings.gradle.kts").isFile) {
                for (profile in listOf("release", "debug")) {
                    for (name in names) {
                        val file = File(dir, "native/wm-python-jni/target/$profile/$name")
                        if (file.isFile) return file
                    }
                }
                return null
            }
            dir = dir.parentFile
        }
        return null
    }

    // ---- sessions -------------------------------------------------------

    /** A session for the config JSON; 0 when the config is unreadable. */
    @JvmStatic external fun nativeCreate(config: String): Long

    /** Runs [source] as the plugin's script: its top level, once. Result JSON. */
    @JvmStatic external fun nativeLoad(handle: Long, source: String): String

    /** Calls `render()`. Result JSON with `ui`. */
    @JvmStatic external fun nativeRender(handle: Long): String

    /** Calls `on_event(e)` with the event JSON, then `render()`. Result JSON with `ui`. */
    @JvmStatic external fun nativeEvent(handle: Long, event: String): String

    /** Calls `transform(text, action)`. Result JSON with `value`. */
    @JvmStatic external fun nativeTransform(handle: Long, text: String, actionId: String): String

    /**
     * A file preview from the plugin's `@plugin.preview(id)`: [request] is
     * `{"id", "name", "extension", "mime", "size", "modified", "truncated"}`
     * and [data] the file's first bytes. Result JSON with `ui`.
     */
    @JvmStatic external fun nativePreview(handle: Long, request: String, data: ByteArray): String

    /** A grid thumbnail, as [nativePreview]: result JSON with `value`, the picture in base64, or null. */
    @JvmStatic external fun nativeThumbnail(handle: Long, request: String, data: ByteArray): String

    /** Steps and time the last call used, against its limits. JSON. */
    @JvmStatic external fun nativeUsage(handle: Long): String

    /** Asks the running call to stop at its next step. Any thread. */
    @JvmStatic external fun nativeCancel(handle: Long)

    @JvmStatic external fun nativeClose(handle: Long)

    /**
     * Called by the library, on the plugin thread, for each host call an API 5
     * plugin makes while one of the calls above runs. Kept by name: nothing
     * in Kotlin calls it, so R8 would otherwise drop it.
     */
    @Keep
    @JvmStatic
    fun hostCall(handle: Long, op: String, args: String): String = PluginHost.call(handle, op, args)

    // ---- the editor's tooling --------------------------------------------

    /** Whether [source] parses: null, or `{message, kind, line}` JSON. */
    @JvmStatic external fun nativeCheck(source: String): String?

    /** Highlighting tokens: (kind, start, end) triples in UTF-16 offsets. */
    @JvmStatic external fun nativeTokens(source: String): IntArray

    /** Diagnostics, outline and folds for [source] under the host JSON. */
    @JvmStatic external fun nativeAnalyse(source: String, host: String): String

    @JvmStatic external fun nativeComplete(source: String, caret: Int, explicit: Boolean, host: String): String

    @JvmStatic external fun nativeFormat(source: String): String

    @JvmStatic external fun nativeDefinition(source: String, caret: Int): String

    @JvmStatic external fun nativeReferences(source: String, caret: Int): String

    @JvmStatic external fun nativeRename(source: String, caret: Int, newName: String): String

    @JvmStatic external fun nativeApiAt(source: String, caret: Int): String

    /** The whole API model with docs and event types. */
    @JvmStatic external fun nativeApiEntries(): String

    /** Signature help at [caret]: `null` or `{"label", "params", "names", "active", "doc", "paramDoc", "values"}`. */
    @JvmStatic external fun nativeSignature(source: String, caret: Int, host: String): String

    /** What the name at [offset] is: `null` or `{"start", "end", "title", "doc", "kind"}`. */
    @JvmStatic external fun nativeHover(source: String, offset: Int, host: String): String

    /** `[{"tool", "label", "request": [[key, doc]], "sample", "reply"}]`. */
    @JvmStatic external fun nativeProviderTools(): String
}
