package com.wasimaster.wmkeyboard.core.support

/**
 * The project's web host and contact address, with a date on them.
 *
 * wmkeyboard.app is a paid domain, registered to [DOMAIN_PAID_UNTIL_MS]. If it
 * is not renewed, it stops resolving and mail to it bounces, and an installed
 * copy of the app would be left opening a dead site and drafting reports to a
 * dead inbox. So every build carries the date it was paid up to and, from that
 * moment on, falls back by itself to the two addresses that cost nothing and
 * never lapse: the Cloudflare Pages host, which serves the same pages, and the
 * maintainer's Gmail, where contact@ forwards anyway.
 *
 * Renewing means moving [DOMAIN_PAID_UNTIL_MS] to the new expiry in the next
 * release; builds from before keep their own date and fall back on it.
 *
 * Read per call, never cached: the keyboard service can stay alive for weeks
 * and should cross the date like a fresh start would.
 *
 * Not for anything a third party has on record: OAuth redirect pages and
 * client IDs (Box, SmartThings, Home Assistant, MCP) were registered with the
 * Pages host and stay on it, because changing them would break sign-in or
 * strand saved tokens.
 */
object Site {

    /** The custom domain. */
    const val DOMAIN = "wmkeyboard.app"

    /** Cloudflare Pages' own host for the same site: free, and never expires. */
    const val FALLBACK_HOST = "wmkeyboard.pages.dev"

    /** The project inbox on [DOMAIN], forwarded to [FALLBACK_EMAIL]. */
    const val CONTACT_EMAIL = "contact@wmkeyboard.app"

    /** The maintainer's own address, used once [DOMAIN] may have lapsed. */
    const val FALLBACK_EMAIL = "arianmollik323@gmail.com"

    /**
     * When [DOMAIN]'s registration runs out: 2027-10-17T05:59:08Z, as the
     * .app registry's RDAP record gave it on 2026-12-08. Move it on renewal.
     */
    const val DOMAIN_PAID_UNTIL_MS = 1_823_752_748_000L

    /** Both hosts, for recognising the site's links whichever one made them. */
    val HOSTS: Set<String> = setOf(DOMAIN, FALLBACK_HOST)

    /** Whether [DOMAIN] is still paid for at [now]. */
    fun domainLive(now: Long = System.currentTimeMillis()): Boolean = now < DOMAIN_PAID_UNTIL_MS

    /** The host to link to: [DOMAIN] while paid for, then [FALLBACK_HOST]. */
    fun host(now: Long = System.currentTimeMillis()): String = if (domainLive(now)) DOMAIN else FALLBACK_HOST

    /** `https://` + [host], no trailing slash. */
    fun url(now: Long = System.currentTimeMillis()): String = "https://${host(now)}"

    /** The address reports go to: [CONTACT_EMAIL] while paid for, then [FALLBACK_EMAIL]. */
    fun email(now: Long = System.currentTimeMillis()): String =
        if (domainLive(now)) CONTACT_EMAIL else FALLBACK_EMAIL
}
