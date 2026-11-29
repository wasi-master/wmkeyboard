package com.wasimaster.wmkeyboard.ime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Fill password tool (#1627): which box it covers, and what its button offers. */
class PasswordFieldRequestTest {

    private val login = AskedField("app.one", fieldId = 7, inputType = 1, hint = "PIN word")
    private val message = AskedField("app.one", fieldId = 8, inputType = 1, hint = "Message")
    private val vaultSearch = AskedField("app.vault", fieldId = 7, inputType = 1, hint = "Search")

    private fun asked() = PasswordFieldRequest(awayMs = 1_000).apply { ask(login) }

    @Test
    fun `only the box it was asked for is covered`() {
        assertFalse(PasswordFieldRequest().covers(login))
        assertFalse(PasswordFieldRequest().covers(null))
        val request = asked()
        assertTrue(request.covers(login))
        assertFalse(request.covers(message))
        assertFalse(request.covers(null))
        request.clear()
        assertFalse(request.covers(login))
    }

    @Test
    fun `the same box starting again keeps it`() {
        val request = asked()
        request.fieldStarted(login, editable = true, now = 50_000)
        assertTrue(request.covers(login))
    }

    @Test
    fun `it lasts through a trip to the password manager`() {
        val request = asked()
        request.fieldLeft(now = 100)
        request.fieldStarted(vaultSearch, editable = true, now = 120)
        request.fieldLeft(now = 900)
        // The app's window is back before its text box is.
        request.fieldStarted(AskedField("app.one", 0, 0, null), editable = false, now = 950)
        request.fieldStarted(login, editable = true, now = 1_000)
        assertTrue(request.covers(login))
        // And the clock starts again at the next trip.
        request.fieldLeft(now = 5_000)
        request.fieldStarted(login, editable = true, now = 5_500)
        assertTrue(request.covers(login))
    }

    @Test
    fun `too long away ends it`() {
        val request = asked()
        request.fieldLeft(now = 100)
        request.fieldStarted(vaultSearch, editable = true, now = 900)
        request.fieldStarted(login, editable = true, now = 1_200)
        assertFalse(request.covers(login))
    }

    @Test
    fun `another text box of the same app ends it`() {
        val request = asked()
        request.fieldStarted(message, editable = true, now = 10)
        request.fieldStarted(login, editable = true, now = 20)
        assertFalse(request.covers(login))
    }

    @Test
    fun `the button follows its settings until it is asked for`() {
        fun offer(chipOn: Boolean, asked: Boolean) =
            PasswordManagerUi.of("Vault", isWmPass = false, chipOn = chipOn, wmPassTool = false, asked = asked)
        assertEquals(PasswordManagerUi(app = "Vault"), offer(chipOn = true, asked = false))
        assertEquals(PasswordManagerUi(), offer(chipOn = false, asked = false))
        assertEquals(PasswordManagerUi(app = "Vault", asked = true), offer(chipOn = false, asked = true))
    }

    @Test
    fun `WM Pass opens in the keyboard once asked for`() {
        fun offer(wmPassTool: Boolean, asked: Boolean) =
            PasswordManagerUi.of("WM Pass", isWmPass = true, chipOn = true, wmPassTool = wmPassTool, asked = asked)
        assertEquals(PasswordManagerUi(), offer(wmPassTool = false, asked = false))
        assertEquals(PasswordManagerUi(app = "WM Pass", tool = true), offer(wmPassTool = true, asked = false))
        assertEquals(
            PasswordManagerUi(app = "WM Pass", tool = true, asked = true),
            offer(wmPassTool = false, asked = true),
        )
    }

    @Test
    fun `with no manager to open there is no button, only the private box`() {
        assertEquals(
            PasswordManagerUi(asked = true),
            PasswordManagerUi.of(null, isWmPass = false, chipOn = true, wmPassTool = false, asked = true),
        )
    }
}
