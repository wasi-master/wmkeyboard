package com.wasimaster.wmkeyboard.app

/**
 * A file to fetch on another device: what it is, and where it is published.
 * [page] is a web page to pick files on, or to copy text from, where the
 * address is not a file itself.
 */
internal data class OfflineLink(val label: String, val url: String, val page: Boolean = false)

/**
 * The addresses of every file in this list and nothing else, one to a line,
 * the shape a download manager takes a batch in (#1604). Web pages are left
 * out: a download manager would save the page. Two entries that share a file
 * give its address once. Empty when no entry is a file.
 */
internal fun List<OfflineLink>.fileAddresses(): List<String> = filterNot { it.page }.map { it.url }.distinct()
