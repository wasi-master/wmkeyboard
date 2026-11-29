package com.wasimaster.wmkeyboard.core.tools

import java.io.File
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * The one pasted rate table (#1590), kept until another is pasted over it or
 * it is deleted. Process-wide, so a paste on the settings page reaches the
 * keyboard at once, and the other way round.
 *
 * Every call reads or writes a file, so none belongs on the main thread, and
 * none is made before the first unlock: `filesDir` cannot be read until then.
 */
object PastedRatesStore {

    /** Under `filesDir`. */
    const val FILE_PATH = "currency/pasted_rates.json"

    private val _current = MutableStateFlow<PastedRates?>(null)

    /** The table in use, or null with none pasted. */
    val current: StateFlow<PastedRates?> = _current.asStateFlow()

    private val _used = MutableSharedFlow<String>(extraBufferCapacity = 1)

    /**
     * The clipboard text each successful paste came from. The keyboard takes it
     * out of its clipboard history, where a page of rates is only in the way.
     */
    val used: SharedFlow<String> = _used.asSharedFlow()

    private val json = Json { ignoreUnknownKeys = true }

    @Volatile
    private var loaded = false

    /** Reads the saved table, once a process. */
    @Synchronized
    fun load(filesDir: File) {
        if (loaded) return
        loaded = true
        val file = File(filesDir, FILE_PATH)
        _current.value = runCatching {
            if (file.isFile) json.decodeFromString<PastedRates>(file.readText()).takeIf { it.rates.isNotEmpty() } else null
        }.getOrNull()
    }

    /** Saves [rates], read out of [from], over whatever was there. False when the file cannot be written. */
    @Synchronized
    fun save(filesDir: File, rates: PastedRates, from: String): Boolean {
        val file = File(filesDir, FILE_PATH)
        val written = runCatching {
            file.parentFile?.mkdirs()
            val temp = File(file.path + ".tmp")
            temp.writeText(json.encodeToString(rates))
            check(temp.renameTo(file)) { "rename failed" }
        }.isSuccess
        if (!written) return false
        loaded = true
        _current.value = rates
        _used.tryEmit(from)
        return true
    }

    /** Deletes the saved table. */
    @Synchronized
    fun clear(filesDir: File) {
        File(filesDir, FILE_PATH).delete()
        loaded = true
        _current.value = null
    }
}
