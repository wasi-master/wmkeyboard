package com.wasimaster.wmkeyboard.core.settings

import android.content.Context
import com.wasimaster.wmkeyboard.core.settings.sync.SyncStatistics
import com.wasimaster.wmkeyboard.core.tools.TypingStats
import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * Whose counts `TypingStats.FILE_PATH` holds (#1625).
 *
 * Android can copy the app's files to another phone: its own backup, or the
 * transfer when a new phone is set up. The installation id stays behind (see
 * [BackupInstall]), so the new phone took the old one's counts for its own.
 * When the old phone's counts also came by sync or from a backup, its typing
 * was counted twice.
 *
 * A note beside the counts says which installation made them, and is copied
 * with them. Where it names another one, the counts move in with the other
 * devices', under that name, and this phone starts its own from zero. The
 * total stays the same.
 */
object TypingStatsOwner {

    /** The note's path under filesDir. */
    const val FILE_PATH = "stats/typing_stats_owner.json"

    private const val ID = "id"
    private const val NAME = "name"

    /** [settle] for this installation. True when counts moved; the keyboard then has to re-read its own. */
    fun settle(context: Context): Boolean =
        settle(context.filesDir, BackupInstall.id(context), BackupInstall.deviceLabel(context))

    /**
     * Moves counts made by another installation than [me] aside, and leaves
     * a note that what is here now is [me]'s, the device called [name]. A
     * phone with no note has only ever held its own counts. Stopping halfway
     * loses nothing: the move is finished, or done again, the next time.
     */
    @Synchronized
    fun settle(filesDir: File, me: String, name: String): Boolean {
        val noteFile = File(filesDir, FILE_PATH)
        val note = read(noteFile)
        val owner = note?.text(ID)
        val mine = JsonObject(mapOf(ID to JsonPrimitive(me), NAME to JsonPrimitive(name)))
        if (owner == null || owner == me) {
            if (note != mine) write(noteFile, mine)
            return false
        }
        val ownFile = File(filesDir, TypingStats.FILE_PATH)
        val own = read(ownFile)
        if (own != null) {
            val othersFile = File(filesDir, TypingStats.DEVICES_FILE_PATH)
            val moved = SyncStatistics.adopt(own, read(othersFile), owner, note.text(NAME))
            if (!write(othersFile, moved) || !ownFile.delete()) return false
        }
        write(noteFile, mine)
        return own != null
    }

    private fun JsonObject.text(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotEmpty() }

    private fun read(file: File): JsonObject? =
        runCatching { Json.parseToJsonElement(file.readText()) as? JsonObject }.getOrNull()

    /** Written beside the file and moved over it, so stopping halfway leaves the old one whole. */
    private fun write(file: File, element: JsonElement): Boolean = runCatching {
        file.parentFile?.mkdirs()
        val part = File(file.path + ".part")
        part.writeText(element.toString())
        part.renameTo(file)
    }.getOrDefault(false)
}
