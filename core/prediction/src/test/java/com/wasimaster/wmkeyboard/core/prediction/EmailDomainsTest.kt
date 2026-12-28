package com.wasimaster.wmkeyboard.core.prediction

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EmailDomainsTest {

    @Test
    fun `an at sign after a name offers the common services`() {
        assertEquals(listOf("@gmail.com", "@outlook.com", "@hotmail.com"), EmailDomains.complete("john.doe@", limit = 3))
    }

    @Test
    fun `the first letters narrow it`() {
        assertEquals(listOf("@proton.me", "@protonmail.com"), EmailDomains.complete("john@Pro", limit = 5))
        assertTrue(EmailDomains.complete("john@example", limit = 5).isEmpty())
    }

    @Test
    fun `the user's own domains come first`() {
        assertEquals(
            listOf("@example.org", "@gmail.com"),
            EmailDomains.complete("john@", own = listOf("example.org", "Gmail.com"), limit = 2),
        )
    }

    @Test
    fun `a handle, a finished domain and two at signs offer nothing`() {
        assertTrue(EmailDomains.complete("@", limit = 5).isEmpty())
        assertTrue(EmailDomains.complete("@gm", limit = 5).isEmpty())
        assertTrue(EmailDomains.complete("john@gmail.com", limit = 5).isEmpty())
        assertTrue(EmailDomains.complete("a@b@", limit = 5).isEmpty())
        assertTrue(EmailDomains.complete("john", limit = 5).isEmpty())
    }

    @Test
    fun `a pick replaces from the at sign on`() {
        assertEquals("@gm", EmailDomains.replaced("john@gm"))
        assertEquals("", EmailDomains.replaced("john"))
    }
}
