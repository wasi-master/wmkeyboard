package com.wasimaster.wmkeyboard.core.voice.whistle

import com.wasimaster.wmkeyboard.core.download.FileDownloader
import com.wasimaster.wmkeyboard.core.integrity.IntegrityChecks
import java.io.File
import java.security.MessageDigest

/**
 * Where the one Whistle model lives: `filesDir/whistle/whistle.cact`, apart
 * from Whisper's `filesDir/whisper/` so neither engine's cleanup can touch the
 * other's files.
 *
 * Beside it, one model the user imported (#1748): a fine-tune of Whistle, such
 * as a Hinglish one, in the same format but with other weights, so no pinned
 * checksum can vouch for it. It is kept as `custom.cact`, with the name it was
 * imported under in `custom.name`, and while it is there it is the one
 * dictation uses ([activeFile]).
 */
object WhistleModelStore {
    const val MODEL_FILE_NAME = "whistle.cact"
    const val MODEL_BYTES = 16_919_407L
    const val MODEL_SHA256 = "b6e02f048568ac5d01a2042556c658061e699acbc0aa2a1439f52f3d461dffeb"

    /** Pinned to a revision, so the file behind the URL cannot change under [MODEL_SHA256]. */
    const val MODEL_URL =
        "https://huggingface.co/Cactus-Compute/whistle/resolve/b358ddadd89b7a713b5aa131f23032d3cca1b251/whistle.cact"

    /** What every Cactus model file starts with, the built-in one and its fine-tunes alike. */
    private val MAGIC = byteArrayOf(0x84.toByte(), 0x2a, 0xe1.toByte(), 0x05)

    /** An imported model is at least this big; a smaller file is not one. */
    private const val CUSTOM_MIN_BYTES = 1_000_000L

    const val CUSTOM_FILE_NAME = "custom.cact"
    private const val CUSTOM_NAME_FILE = "custom.name"

    fun rootDir(filesDir: File): File = File(filesDir, "whistle")
    fun modelFile(filesDir: File): File = File(rootDir(filesDir), MODEL_FILE_NAME)
    fun partialFile(filesDir: File): File = File(rootDir(filesDir), "$MODEL_FILE_NAME.part")

    /** The finished file is in place. Cheap: the hash was checked before it was moved there. */
    fun isDownloaded(filesDir: File): Boolean = modelFile(filesDir).let { it.isFile && it.length() == MODEL_BYTES }

    fun bytesOnDisk(filesDir: File): Long =
        (if (modelFile(filesDir).isFile) modelFile(filesDir).length() else 0L) + FileDownloader.bytesDone(partialFile(filesDir))

    fun hasValidChecksum(file: File): Boolean {
        if (!file.isFile || file.length() != MODEL_BYTES) return false
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return IntegrityChecks.accept(
            digest.digest().joinToString("") { "%02x".format(it) } == MODEL_SHA256,
            MODEL_FILE_NAME,
        )
    }

    /** Deletes the downloaded model, leaving an imported one. */
    fun delete(filesDir: File) {
        modelFile(filesDir).delete()
        partialFile(filesDir).delete()
    }

    fun customFile(filesDir: File): File = File(rootDir(filesDir), CUSTOM_FILE_NAME)

    /** An imported model is in place. */
    fun hasCustom(filesDir: File): Boolean = customFile(filesDir).isFile

    /** The file name the imported model came under, for its row in settings. */
    fun customName(filesDir: File): String? =
        File(rootDir(filesDir), CUSTOM_NAME_FILE).takeIf { it.isFile }?.readText()?.trim()?.ifEmpty { null }

    /** The model dictation uses: an imported one when there is one, else the downloaded one. */
    fun activeFile(filesDir: File): File = customFile(filesDir).takeIf { it.isFile } ?: modelFile(filesDir)

    /** A model, imported or downloaded, is ready for dictation. */
    fun isReady(filesDir: File): Boolean = hasCustom(filesDir) || isDownloaded(filesDir)

    /**
     * Whether Whistle takes a dictation in [languageId]. Its own seven, and
     * with an imported model any language: what a fine-tune was trained on is
     * not written in it, and the user brought it in for theirs.
     */
    fun covers(filesDir: File, languageId: String): Boolean =
        hasCustom(filesDir) || WhistleLanguages.supports(languageId)

    /** Whether [file] is an imported model, which hears an unknown language as English. */
    fun isCustom(file: File): Boolean = file.name == CUSTOM_FILE_NAME

    /** Starts the way a Cactus model file does. Reads four bytes. */
    fun looksLikeModel(file: File): Boolean {
        if (!file.isFile || file.length() < CUSTOM_MIN_BYTES) return false
        val head = ByteArray(MAGIC.size)
        val read = runCatching { file.inputStream().use { it.read(head) } }.getOrDefault(-1)
        return read == MAGIC.size && head.contentEquals(MAGIC)
    }

    /** [file] may be handed to the engine: the pinned download, or an imported model of the right kind. */
    fun isUsable(file: File): Boolean = if (isCustom(file)) looksLikeModel(file) else hasValidChecksum(file)

    /**
     * Puts a Whistle model the user picked in place as the imported one,
     * named [name]. False, and nothing touched, when it is not a Cactus model
     * file. The pinned download goes to [install] instead.
     */
    fun installCustom(filesDir: File, source: File, name: String): Boolean {
        if (!looksLikeModel(source)) return false
        val target = customFile(filesDir)
        target.parentFile?.mkdirs()
        val part = File(target.path + ".part")
        return try {
            source.inputStream().use { input -> part.outputStream().use { input.copyTo(it) } }
            target.delete()
            part.renameTo(target).also { moved ->
                if (moved) File(rootDir(filesDir), CUSTOM_NAME_FILE).writeText(name)
            }
        } finally {
            part.delete()
        }
    }

    /** Removes the imported model; dictation goes back to the downloaded one. */
    fun deleteCustom(filesDir: File) {
        customFile(filesDir).delete()
        File(rootDir(filesDir), CUSTOM_NAME_FILE).delete()
    }

    /**
     * Puts a `whistle.cact` the user fetched some other way where a download
     * would have put it. False, and nothing touched, when it is not the
     * pinned file.
     */
    fun install(filesDir: File, source: File): Boolean {
        if (!hasValidChecksum(source)) return false
        val target = modelFile(filesDir)
        target.parentFile?.mkdirs()
        val part = partialFile(filesDir)
        return try {
            source.inputStream().use { input -> part.outputStream().use { input.copyTo(it) } }
            target.delete()
            part.renameTo(target)
        } finally {
            part.delete()
        }
    }
}
