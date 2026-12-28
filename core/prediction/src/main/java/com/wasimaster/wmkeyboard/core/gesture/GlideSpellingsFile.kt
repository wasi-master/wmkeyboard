package com.wasimaster.wmkeyboard.core.gesture

import com.wasimaster.wmkeyboard.core.prediction.MappedTrie
import com.wasimaster.wmkeyboard.core.prediction.PackedTrie
import com.wasimaster.wmkeyboard.core.prediction.PackedTrieCodec
import com.wasimaster.wmkeyboard.core.prediction.WordSource
import java.io.File

/**
 * Glide spellings worked out from a conversion table (full pinyin's, Kana
 * JIS's), kept as a `.wmdict` beside the pack they come from and mapped, as
 * [KhiproGlideSpellings] keeps its own.
 *
 * They used to be built at every start by walking the whole table, a million
 * rows of it for Japanese, and then held about 4 MB of Java heap and, after the
 * first swipe, another 2 MB for the native walk's copy. The file holds the very
 * trie that was built, so a swipe reads the same words in the same order.
 *
 * Bangla's romanized spellings are kept here too ([RomanizedIndex.of]).
 */
object GlideSpellingsFile {

    /** Bumped when the trie made from the same sources changes, so files of an older version are rebuilt. */
    private const val VERSION = 1

    /** What a build made. [whole] is false when something it reads was missing, and then nothing is saved. */
    class Built(val trie: PackedTrie, val whole: Boolean = true)

    /**
     * The spellings kept in [file] if they were made from [signature]'s
     * sources, else what [build] makes, saved there for the next start. Where
     * it cannot be saved, a full disk or a pack deleted meanwhile, the built
     * trie is used from memory.
     */
    fun load(file: File, signature: String, build: () -> Built): WordSource {
        val signatureFile = File(file.path + ".sig")
        val wanted = "v$VERSION:$signature"
        open(file, signatureFile, wanted)?.let { return it }
        val built = build()
        if (!built.whole) return built.trie
        return save(built.trie, file, signatureFile, wanted) ?: built.trie
    }

    private fun open(file: File, signatureFile: File, wanted: String): WordSource? = synchronized(this) {
        if (!file.isFile || runCatching { signatureFile.readText() }.getOrNull() != wanted) return null
        MappedTrie.open(file)
    }

    /**
     * Under the lock [open] takes, so a build called off half way and the one
     * that replaced it cannot leave one's spellings under the other's
     * signature. The old signature goes first, for the same reason.
     */
    private fun save(trie: PackedTrie, file: File, signatureFile: File, wanted: String): WordSource? = synchronized(this) {
        val part = File(file.path + ".part")
        runCatching {
            signatureFile.delete()
            part.outputStream().use { out ->
                PackedTrieCodec.write(trie, out)
                out.fd.sync()
            }
            check(part.renameTo(file)) { "could not move ${part.name} into place" }
            signatureFile.writeText(wanted)
            MappedTrie.open(file)
        }.onFailure { part.delete() }.getOrNull()
    }
}
