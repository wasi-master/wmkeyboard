package com.wasimaster.wmkeyboard.core.clipboard

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The detector's job is to be quiet. Most of these tests are about what it does
 * *not* claim — a masked card the user has to work around is friction, and
 * friction spread over ordinary clips gets the feature turned off.
 */
class ClipSensitivityTest {

    @Test fun bareCodesAreSensitive() {
        assertTrue(ClipSensitivity.looksSensitive("483920"))
        assertTrue(ClipSensitivity.looksSensitive("G4K7QP"))
        assertTrue(ClipSensitivity.looksSensitive(" 55213 "))
    }

    @Test fun generatedPasswordsAreSensitive() {
        assertTrue(ClipSensitivity.looksSensitive("Tr0ub4dor&3xz"))
        assertTrue(ClipSensitivity.looksSensitive("qX7#mB2pLw9!"))
    }

    @Test fun prosePassesThrough() {
        assertFalse(ClipSensitivity.looksSensitive("Your code is 483920"))
        assertFalse(ClipSensitivity.looksSensitive("see you at 8"))
        assertFalse(ClipSensitivity.looksSensitive(""))
        assertFalse(ClipSensitivity.looksSensitive("   "))
    }

    @Test fun everydayTokensPassThrough() {
        // Long, symbol-rich, and none of them a secret.
        assertFalse(ClipSensitivity.looksSensitive("https://example.com/a/B3?x=1"))
        assertFalse(ClipSensitivity.looksSensitive("someone@example.com"))
        assertFalse(ClipSensitivity.looksSensitive("supercalifragilistic"))
        assertFalse(ClipSensitivity.looksSensitive("kebab-case-file-name"))
    }

    @Test fun usernamesAndNamesStayInTheHistory() {
        // #1686: a Telegram username was kept out as a password.
        assertFalse(ClipSensitivity.looksSecretToKeepOut("@user_name123"))
        assertFalse(ClipSensitivity.looksSecretToKeepOut("@John_Smith99"))
        assertFalse(ClipSensitivity.looksSecretToKeepOut("john_doe_42"))
        assertFalse(ClipSensitivity.looksSecretToKeepOut("my-file-2024"))
        assertFalse(ClipSensitivity.looksSecretToKeepOut("john.doe42"))
        // Capitals and digits in turn, or another symbol, still read as generated.
        assertTrue(ClipSensitivity.looksSecretToKeepOut("xK9_mQ2pLw"))
        assertTrue(ClipSensitivity.looksSecretToKeepOut("@Tr0ub4dor&3"))
    }

    @Test fun namesWithCapitalsStayInTheHistory() {
        // #2027: a game name copied out of Telegram never reached the history.
        val names = listOf(
            "LAFY_123", "John_Smith99", "IMG_20261228", "IMG_20261228_143005", "WhatsApp2024",
            "MyPhoto123", "Report.Final.2024", "Screenshot_2026-12-28", "Galaxy-S24-Ultra", "INV-2024-00123",
        )
        for (name in names) assertFalse(name, ClipSensitivity.looksSecretToKeepOut(name))
    }

    @Test fun randomStringsAreStillKeptOut() {
        val secrets = listOf(
            "aB3dE5gH8jK2", "Xk29fLqP7w", "xK9_mQ2pLw", "gT4-kW9_xZ2v", "ghp_16C7e42F292c6912E7710c838347Ae178B4a",
            "hubXaq-7mytgo-cyvbuw", "LAFY#123", "John_Smith99!",
        )
        for (secret in secrets) assertTrue(secret, ClipSensitivity.looksSecretToKeepOut(secret))
    }

    @Test fun yearsAreNotCodes() {
        assertFalse(ClipSensitivity.looksSensitive("2026"))
        assertFalse(ClipSensitivity.looksSensitive("1999"))
        // Four digits outside the year range still read as a PIN.
        assertTrue(ClipSensitivity.looksSensitive("4821"))
    }

    @Test fun shoutedWordsAreNotCodes() {
        assertFalse(ClipSensitivity.looksSensitive("PLEASE"))
        assertFalse(ClipSensitivity.looksSensitive("HTTPS"))
    }

    @Test fun bareNumbersStayInTheHistory() {
        // A number copied out of a game, an order code: kept like any clip.
        assertFalse(ClipSensitivity.looksSecretToKeepOut("483920"))
        assertFalse(ClipSensitivity.looksSecretToKeepOut("12345678"))
        assertFalse(ClipSensitivity.looksSecretToKeepOut("SAVE20"))
        assertTrue(ClipSensitivity.looksSecretToKeepOut("Tr0ub4dor&3xz"))
        assertFalse(ClipSensitivity.looksSecretToKeepOut("Your code is 483920"))
    }
}
