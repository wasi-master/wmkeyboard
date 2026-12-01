package com.wasimaster.wmkeyboard.core.localllm

import com.wasimaster.wmkeyboard.core.settings.NextWordModelChoice
import java.io.File

/**
 * Every model the "Next-word model" setting can hold, by the id it stores: the
 * ones it downloads for itself ([NextWordModelDownloads]) and AI chat's GGUF
 * models, the user's own imports among them. Chat's are used where they are,
 * never copied, so deleting one there takes it away here.
 */
object NextWordModels {

    /**
     * The largest chat model offered. The keyboard holds the model in memory
     * beside everything else while typing, and the system stops a keyboard
     * that takes too much. Gemma 3 270M's 292 MB file took about 325 MB.
     */
    const val MAX_CHAT_BYTES = 600_000_000L

    /** One of AI chat's models. [name] is a catalog name or an imported file's, so never translated. */
    class ChatModel(val id: String, val name: String, val file: File)

    /** The chat models here that the search can be tried on. Reads the disk: never on the main thread. */
    fun chatModels(filesDir: File): List<ChatModel> {
        val catalog = LocalLlmCatalog.models
            .filter { it.format == ModelFormat.GGUF }
            .map { ChatModel(it.id, it.displayName, LocalLlmStore.modelFile(filesDir, it)) }
        val imported = LocalLlmStore.customModels(filesDir)
            .map { ChatModel(LocalLlmStore.CUSTOM_PREFIX + it.name, it.name, it) }
        return (catalog + imported).filter { usable(it.file) }
    }

    /**
     * The file of the model [id] names, or null when it is not here. Nothing
     * but a model's own place is ever looked at, whatever a restored backup
     * has for [id] ([LocalLlmStore.selectedModelFile]).
     */
    fun file(filesDir: File, id: String): File? {
        val choice = NextWordModelChoice.of(id)
            ?: return LocalLlmStore.selectedModelFile(filesDir, id)?.takeIf(::usable)
        return NextWordModelDownloads.modelFile(filesDir, choice).takeIf { it.isFile }
    }

    private fun usable(file: File): Boolean =
        file.isFile && file.length() <= MAX_CHAT_BYTES && GgufFile.runsOnLlamaCpp(file)
}
