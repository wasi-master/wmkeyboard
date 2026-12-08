package com.wasimaster.wmkeyboard.core.support

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SiteTest {

    private val before = Site.DOMAIN_PAID_UNTIL_MS - 1
    private val after = Site.DOMAIN_PAID_UNTIL_MS

    @Test
    fun customDomainAndInboxWhilePaidFor() {
        assertEquals("wmkeyboard.app", Site.host(before))
        assertEquals("https://wmkeyboard.app", Site.url(before))
        assertEquals("contact@wmkeyboard.app", Site.email(before))
    }

    @Test
    fun freeHostAndGmailFromTheExpiryOn() {
        assertEquals("wmkeyboard.pages.dev", Site.host(after))
        assertEquals("https://wmkeyboard.pages.dev", Site.url(after))
        assertEquals("arianmollik323@gmail.com", Site.email(after))
    }

    @Test
    fun bothHostsRecognised() {
        assertTrue("wmkeyboard.app" in Site.HOSTS)
        assertTrue("wmkeyboard.pages.dev" in Site.HOSTS)
    }
}
