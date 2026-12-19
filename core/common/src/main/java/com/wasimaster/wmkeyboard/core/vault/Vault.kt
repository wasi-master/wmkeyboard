package com.wasimaster.wmkeyboard.core.vault

import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * The keyboard vault: the encrypted store behind the "Сейф" panel.
 *
 * File layout: "WMVAULT" (7 bytes) + version (1 byte) + salt (16 bytes) +
 * nonce (12 bytes) + AES-256-GCM ciphertext with its 128-bit tag. The payload
 * (the entry count and every field of every entry) is encrypted as one blob,
 * so the on-disk file leaks nothing about how many entries it holds or how
 * long any field is. The master password is never stored anywhere: an
 * incorrect one simply fails the GCM tag check, which *is* the password
 * check. New salt and nonce on every save, so nothing is ever encrypted
 * twice under the same key stream.
 *
 * Entirely offline — plain javax.crypto, no dependencies. Pure JVM: no
 * Android APIs, so it is unit-testable on the host.
 *
 * What it does not defend against: a compromised device. The keyboard sees
 * everything typed into it, including the master password itself; the vault
 * is only as strong as the device it lives on.
 */
object Vault {

    private const val MAGIC = "WMVAULT"

    /** Bump on any wire-format change; open() rejects higher versions. */
    const val VERSION: Int = 1

    private const val SALT_LEN = 16
    private const val NONCE_LEN = 12
    private const val KEY_BITS = 256
    private const val ITERATIONS = 120_000
    private const val TAG_BITS = 128

    private val rng = SecureRandom()

    /** One credential. [url] and [note] may be empty. */
    data class Entry(
        val title: String,
        val login: String,
        val password: String,
        val url: String = "",
        val note: String = "",
    )

    /** Serializes to the on-disk vault blob. Fresh salt and nonce every call. */
    fun create(entries: List<Entry>, masterPassword: String): ByteArray {
        val payload = encode(entries)
        val salt = ByteArray(SALT_LEN).also(rng::nextBytes)
        val nonce = ByteArray(NONCE_LEN).also(rng::nextBytes)
        return MAGIC.toByteArray(StandardCharsets.UTF_8) +
            byteArrayOf(VERSION.toByte()) + salt + nonce +
            encrypt(payload, masterPassword, salt, nonce)
    }

    /**
     * Decrypts the vault. Returns null on a wrong master password (the GCM
     * tag fails), a wrong magic/version, a truncated file or any corruption.
     */
    fun open(blob: ByteArray, masterPassword: String): List<Entry>? {
        if (blob.size < headerLen()) return null
        val magic = String(blob, 0, MAGIC.length, StandardCharsets.UTF_8)
        if (magic != MAGIC) return null
        if (blob[MAGIC.length].toInt() != VERSION) return null
        val salt = blob.copyOfRange(MAGIC.length + 1, MAGIC.length + 1 + SALT_LEN)
        val nonce = blob.copyOfRange(MAGIC.length + 1 + SALT_LEN, headerLen())
        val cipher = blob.copyOfRange(headerLen(), blob.size)
        val payload = try {
            decrypt(cipher, masterPassword, salt, nonce)
        } catch (_: Exception) {
            return null
        }
        return try {
            decode(payload)
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Reads the vault, applies [transform] to its entries and writes a fresh
     * blob (new salt, new nonce). Null on a wrong master password — the file
     * is never rewritten with a key the caller cannot prove.
     */
    fun update(
        blob: ByteArray,
        masterPassword: String,
        transform: (List<Entry>) -> List<Entry>,
    ): ByteArray? {
        val entries = open(blob, masterPassword) ?: return null
        return create(transform(entries), masterPassword)
    }

    // --------------------------------------------------------------- crypto

    private fun deriveKey(masterPassword: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(
            masterPassword.toCharArray(),
            salt,
            ITERATIONS,
            KEY_BITS,
        )
        return SecretKeyFactory
            .getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(spec)
            .encoded
            .also { spec.clearPassword() }
    }

    private fun encrypt(
        payload: ByteArray,
        masterPassword: String,
        salt: ByteArray,
        nonce: ByteArray,
    ): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.ENCRYPT_MODE,
            SecretKeySpec(deriveKey(masterPassword, salt), "AES"),
            GCMParameterSpec(TAG_BITS, nonce),
        )
        cipher.updateAAD(MAGIC.toByteArray(StandardCharsets.UTF_8) + byteArrayOf(VERSION.toByte()))
        return cipher.doFinal(payload)
    }

    private fun decrypt(
        cipherText: ByteArray,
        masterPassword: String,
        salt: ByteArray,
        nonce: ByteArray,
    ): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.DECRYPT_MODE,
            SecretKeySpec(deriveKey(masterPassword, salt), "AES"),
            GCMParameterSpec(TAG_BITS, nonce),
        )
        cipher.updateAAD(MAGIC.toByteArray(StandardCharsets.UTF_8) + byteArrayOf(VERSION.toByte()))
        return cipher.doFinal(cipherText)
    }

    private fun headerLen(): Int = MAGIC.length + 1 + SALT_LEN + NONCE_LEN

    // ------------------------------------------------------------ payload

    /**
     * Plain length-prefixed UTF-8 fields: int32 entry count, then for each
     * entry title/login/password/url/note as int32 length + bytes. Deliberately
     * trivial — the whole payload is encrypted anyway, so no structure is
     * visible on disk.
     */
    private fun encode(entries: List<Entry>): ByteArray {
        val out = ByteArrayOutputStream()
        writeInt(out, entries.size)
        for (e in entries) {
            for (field in listOf(e.title, e.login, e.password, e.url, e.note)) {
                val bytes = field.toByteArray(StandardCharsets.UTF_8)
                writeInt(out, bytes.size)
                out.write(bytes)
            }
        }
        return out.toByteArray()
    }

    private fun decode(payload: ByteArray): List<Entry> {
        var pos = 0
        fun take(n: Int): ByteArray {
            require(pos + n <= payload.size) { "payload truncated" }
            val r = payload.copyOfRange(pos, pos + n)
            pos += n
            return r
        }
        fun readInt(): Int {
            val b = take(4)
            return (b[0].toInt() and 0xFF shl 24) or
                (b[1].toInt() and 0xFF shl 16) or
                (b[2].toInt() and 0xFF shl 8) or
                (b[3].toInt() and 0xFF)
        }
        fun readString(): String = String(take(readInt()), StandardCharsets.UTF_8)

        val count = readInt()
        // A malicious count is rejected by the truncation check above; still,
        // refuse anything a keyboard user cannot type in a lifetime.
        require(count in 0..100_000) { "bad entry count" }
        val entries = ArrayList<Entry>(count)
        for (i in 0 until count) {
            entries += Entry(
                title = readString(),
                login = readString(),
                password = readString(),
                url = readString(),
                note = readString(),
            )
        }
        require(pos == payload.size) { "payload has trailing bytes" }
        return entries
    }

    private fun writeInt(out: ByteArrayOutputStream, value: Int) {
        out.write(value ushr 24 and 0xFF)
        out.write(value ushr 16 and 0xFF)
        out.write(value ushr 8 and 0xFF)
        out.write(value and 0xFF)
    }
}
