package com.wasimaster.wmkeyboard.core.notes

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.io.RandomAccessFile
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Where the key that seals locked notes lives (#560). On a phone it is
 * [AndroidNoteKeys], in Android's Keystore; a test hands in its own.
 */
interface NoteKeys {
    /**
     * The key, or null when there is none and [create] is false. May throw
     * when the key store itself fails, which [NoteSeal] reads as "no key".
     */
    fun key(create: Boolean): SecretKey?
}

/**
 * Seals and opens a locked note's body (#560): AES-GCM under one key per
 * phone, which [NoteKeys] keeps, with no passphrase to type. Only locked
 * notes are sealed, so every other note stays plain JSON that search, the
 * chips and the notes assistant read as before.
 *
 * What this protects is the file at rest: a copy of `notes.json` made by a
 * backup tool, Android's own backup, or a computer over USB debugging holds
 * sealed text, and the key never leaves the phone's Keystore. The app holds
 * the key and opens a locked note's body as it loads the file, so the check
 * before a locked note opens is still the app lock's, as it was.
 *
 * Sealed text is [PREFIX], then base64 of the 12-byte IV followed by the
 * ciphertext and its tag. When the key is gone (the phone was reset, the file
 * came from another phone through Android's backup) [open] answers null, and
 * the note shows as one that can't be opened on this phone.
 */
class NoteSeal(private val keys: NoteKeys) {

    /**
     * [text] sealed, or null when no key could be had or the cipher failed.
     * The key is made on the first seal; [lock] is a file both processes can
     * lock while one makes it, so two processes never make two keys and leave
     * one's notes sealed under a key that was replaced.
     */
    fun seal(text: String, lock: File? = null): String? {
        return runCatching {
            val key = keys.key(create = false) ?: makeKey(lock) ?: return null
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            cipher.updateAAD(AAD)
            val iv = cipher.iv
            if (iv == null || iv.size != IV_BYTES) return null
            PREFIX + Base64.encode(iv + cipher.doFinal(text.toByteArray(Charsets.UTF_8)))
        }.getOrNull()
    }

    /** The text [sealed] holds, or null when it is not sealed text or this phone's key can't open it. */
    fun open(sealed: String): String? {
        if (!isSealed(sealed)) return null
        return runCatching {
            val key = keys.key(create = false) ?: return null
            val bytes = Base64.decode(sealed, PREFIX.length) ?: return null
            if (bytes.size < IV_BYTES + TAG_BITS / 8) return null
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, bytes, 0, IV_BYTES))
            cipher.updateAAD(AAD)
            String(cipher.doFinal(bytes, IV_BYTES, bytes.size - IV_BYTES), Charsets.UTF_8)
        }.getOrNull()
    }

    private fun makeKey(lock: File?): SecretKey? {
        // A file lock is held per process, and a second lock on the same file
        // from this process would throw, hence the monitor around it.
        return synchronized(MAKING) {
            if (lock == null) {
                keys.key(create = true)
            } else {
                lock.parentFile?.mkdirs()
                RandomAccessFile(lock, "rw").use { file ->
                    val held = file.channel.lock()
                    try {
                        keys.key(create = true)
                    } finally {
                        held.release()
                    }
                }
            }
        }
    }

    companion object {
        /** The key a sealed body is stored under in `notes.json`: [Note.sealedBody]. */
        const val FIELD = "sealedBody"

        const val PREFIX = "wmseal1:"

        /** Beside `notes.json`: the file [seal] locks while it makes the key. */
        private const val LOCK_NAME = "seal.lock"

        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val IV_BYTES = 12
        private const val TAG_BITS = 128
        private val AAD = "wmkb-note".toByteArray(Charsets.UTF_8)
        private val MAKING = Any()

        fun isSealed(text: String): Boolean = text.startsWith(PREFIX)

        /** The lock file for the notes stored in [notesFile]. */
        fun lockFor(notesFile: File): File = File(notesFile.parentFile, LOCK_NAME)

        /**
         * The phone's seal, in Android's Keystore; null where there is no
         * Keystore, as in a JVM test, and then locked notes stay plain.
         * Opened the first time it is asked for; the key itself is made only
         * by the first [seal].
         */
        val DEFAULT: Lazy<NoteSeal?> = lazy { runCatching { NoteSeal(AndroidNoteKeys()) }.getOrNull() }
    }

    /**
     * Base64 with padding, written out because `java.util.Base64` needs API
     * 26 on a module whose floor is 24, and `android.util.Base64` does
     * nothing in a JVM unit test.
     */
    private object Base64 {
        private const val ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"

        fun encode(bytes: ByteArray): String {
            val out = StringBuilder((bytes.size + 2) / 3 * 4)
            var i = 0
            while (i < bytes.size) {
                val b0 = bytes[i].toInt() and 0xFF
                val b1 = if (i + 1 < bytes.size) bytes[i + 1].toInt() and 0xFF else 0
                val b2 = if (i + 2 < bytes.size) bytes[i + 2].toInt() and 0xFF else 0
                out.append(ALPHABET[b0 ushr 2])
                out.append(ALPHABET[((b0 and 0x03) shl 4) or (b1 ushr 4)])
                out.append(if (i + 1 < bytes.size) ALPHABET[((b1 and 0x0F) shl 2) or (b2 ushr 6)] else '=')
                out.append(if (i + 2 < bytes.size) ALPHABET[b2 and 0x3F] else '=')
                i += 3
            }
            return out.toString()
        }

        /** [text] from [start] decoded, or null for anything that is not padded base64. */
        fun decode(text: String, start: Int): ByteArray? {
            val length = text.length - start
            if (length <= 0 || length % 4 != 0) return null
            var pad = 0
            if (text[text.length - 1] == '=') pad++
            if (text[text.length - 2] == '=') pad++
            val out = ByteArray(length / 4 * 3 - pad)
            var o = 0
            var i = start
            while (i < text.length) {
                var group = 0
                for (k in 0 until 4) {
                    val c = text[i + k]
                    val v = if (c == '=') 0 else ALPHABET.indexOf(c)
                    if (v < 0) return null
                    group = (group shl 6) or v
                }
                for (k in 0 until 3) {
                    if (o < out.size) out[o++] = (group ushr (16 - 8 * k)).toByte()
                }
                i += 4
            }
            return out
        }
    }
}

/**
 * The seal's key in Android's Keystore: AES-256 for GCM, made on this phone
 * and never readable outside it. Not bound to the fingerprint or screen lock:
 * the keyboard has to write a locked note back while the app lock is not
 * asked, and the lock's check before a note opens stays the app's.
 */
internal class AndroidNoteKeys : NoteKeys {

    private val store: KeyStore = KeyStore.getInstance(PROVIDER).apply { load(null) }

    override fun key(create: Boolean): SecretKey? {
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        if (!create) return null
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER)
        generator.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(KEY_BITS)
                .build(),
        )
        return generator.generateKey()
    }

    private companion object {
        const val PROVIDER = "AndroidKeyStore"
        const val ALIAS = "wmkb_notes_seal"
        const val KEY_BITS = 256
    }
}
