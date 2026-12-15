package com.wasimaster.wmkeyboard.core.vault

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The vault round-trips, keeps secrets from the wrong key and corrupt files. */
class VaultTest {

    private val password = "мастер-пароль-сказки"
    private val entries = listOf(
        Vault.Entry(title = "Банк", login = "ivan", password = "секрет-123", url = "https://bank.ru"),
        Vault.Entry(title = "Заметка", login = "", password = "", note = "только заметка"),
        Vault.Entry(
            title = "Юникод 🗝",
            login = "логин_пар",
            password = "пароль@#$%\nс переносом",
            url = "https://例.jp",
            note = "йога-борщ",
        ),
    )

    private fun blob(): ByteArray = Vault.create(entries, password)

    @Test
    fun `round trip keeps the entries`() {
        assertEquals(entries, Vault.open(blob(), password))
    }

    @Test
    fun `empty vault round trips`() {
        assertEquals(emptyList<Vault.Entry>(), Vault.open(Vault.create(emptyList(), password), password))
    }

    @Test
    fun `a wrong master password opens nothing`() {
        assertNull(Vault.open(blob(), "не-то-слово"))
        assertNull(Vault.open(blob(), ""))
    }

    @Test
    fun `corrupted bytes open to nothing`() {
        val good = blob()
        for (offset in intArrayOf(0, 10, 25, 35, good.size / 2, good.size - 1)) {
            val broken = good.copyOf().also { it[offset] = (it[offset] + 1).toByte() }
            assertNull("corruption at $offset must fail", Vault.open(broken, password))
        }
    }

    @Test
    fun `truncated and padded files open to nothing`() {
        val good = blob()
        assertNull(Vault.open(good.copyOfRange(0, 10), password))
        assertNull(Vault.open(good + 0, password))
    }

    @Test
    fun `wrong magic and version are rejected`() {
        val good = blob()
        val wrongMagic = good.copyOf().also { it[0] = 'X'.code.toByte() }
        assertNull(Vault.open(wrongMagic, password))
        val wrongVersion = good.copyOf().also { it[7] = 9 }
        assertNull(Vault.open(wrongVersion, password))
    }

    @Test
    fun `every save rotates salt and nonce`() {
        val first = blob()
        val second = Vault.create(entries, password)
        assertFalse(first.contentEquals(second))
        assertNotEquals(
            first.copyOfRange(8, 36).toList(),
            second.copyOfRange(8, 36).toList(),
        )
        assertEquals(entries, Vault.open(first, password))
        assertEquals(entries, Vault.open(second, password))
    }

    @Test
    fun `update applies the transform and rotates the blob`() {
        val fresh = requireNotNull(
            Vault.update(blob(), password) { entries ->
                entries + Vault.Entry(title = "Новая", login = "log", password = "pass")
            },
        )
        assertEquals(entries + Vault.Entry(title = "Новая", login = "log", password = "pass"), Vault.open(fresh, password))
    }

    @Test
    fun `update refuses the wrong password`() {
        assertNull(Vault.update(blob(), "не-то-слово") { it })
    }

    @Test
    fun `repeated encryption of the same entry never repeats a ciphertext`() {
        val a = Vault.create(entries, password)
        val b = Vault.create(entries, password)
        assertFalse(a.contentEquals(b))
    }

    @Test
    fun `the file carries no visible clues`() {
        val bytes = blob()
        val text = String(bytes, Charsets.ISO_8859_1)
        assertTrue(text.startsWith("WMVAULT"))
        for (entry in entries) {
            if (entry.title.isNotEmpty()) assertFalse(entry.title in text)
            if (entry.password.isNotEmpty()) assertFalse(entry.password in text)
            if (entry.login.isNotEmpty()) assertFalse(entry.login in text)
            if (entry.url.isNotEmpty()) assertFalse(entry.url in text)
        }
    }
}
