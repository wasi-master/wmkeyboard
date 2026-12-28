package com.wasimaster.wmkeyboard.core.prediction

/**
 * The end of an email address once its `@` is typed: "john@" offers
 * `@gmail.com`, `@outlook.com` and the rest, "john@pr" only the ones that go
 * on that way. Each comes with its `@`, which is how the strip shows it and
 * how a pick is told from a whole address.
 */
object EmailDomains {

    /** The mail services with the most users, most first. */
    private val COMMON = listOf(
        "gmail.com", "outlook.com", "hotmail.com", "yahoo.com", "icloud.com", "proton.me", "protonmail.com",
        "live.com", "aol.com", "gmx.com", "mail.com", "zoho.com", "yandex.com",
    )

    /**
     * What can follow the `@` in [token], the run of address characters
     * before the caret. Empty unless it is a name, one `@` and at most the
     * start of a domain, and once a known domain stands there whole. [own]
     * are domains the user has typed before, which come first.
     */
    fun complete(token: String, own: List<String> = emptyList(), limit: Int): List<String> {
        val at = token.indexOf('@')
        if (at <= 0 || at != token.lastIndexOf('@') || !token[at - 1].isLetterOrDigit()) return emptyList()
        val start = token.substring(at + 1).lowercase()
        val known = (own.map { it.lowercase() } + COMMON).distinct()
        if (start in known) return emptyList()
        return known.filter { it.startsWith(start) }.take(limit).map { "@$it" }
    }

    /** The part of [token] a picked domain replaces: from its `@` on, or nothing without one. */
    fun replaced(token: String): String {
        val at = token.lastIndexOf('@')
        return if (at < 0) "" else token.substring(at)
    }
}
