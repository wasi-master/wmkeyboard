package com.wasimaster.wmkeyboard.ime.browser

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri

/**
 * A page's link to another app (`intent:`, `market:`, `tel:`, `mailto:` and
 * whatever else an app signs up for), made safe to start. What the page
 * wrote is never started as it is: the component and the selector it names
 * are dropped, only activities a browser may open can answer, nothing of the
 * keyboard's own can, and no permission to a file goes along.
 */
internal class OutsideLink private constructor(
    private val intent: Intent,
    /** The app that would open it, when the phone knows of one. */
    val app: String?,
    /** A web address the link names for a phone without the app. */
    val fallback: String?,
) {
    fun start(context: Context): Boolean = app != null && runCatching { context.startActivity(intent) }.isSuccess

    companion object {

        private const val FALLBACK_EXTRA = "browser_fallback_url"

        /** [url] as a link to an app, or null when it is nothing a page may ask for. */
        fun of(context: Context, url: String): OutsideLink? {
            if (BrowserAddress.gate(url) != LinkVerdict.ASK) return null
            val parsed = when (BrowserAddress.schemeOf(url)) {
                "intent" -> runCatching { Intent.parseUri(url, Intent.URI_INTENT_SCHEME) }.getOrNull()
                "android-app" -> runCatching { Intent.parseUri(url, Intent.URI_ANDROID_APP_SCHEME) }.getOrNull()
                else -> Intent(Intent.ACTION_VIEW, Uri.parse(url))
            } ?: return null
            val fallback = parsed.getStringExtra(FALLBACK_EXTRA)?.takeIf { BrowserAddress.gate(it) == LinkVerdict.OPEN }
            val target = parsed.dataString
            // "intent:" around a file or a script is still a file or a script.
            if (target != null && BrowserAddress.gate(target) == LinkVerdict.REFUSE) return null
            if (parsed.`package` == context.packageName) return null
            val safe = Intent(parsed).apply {
                component = null
                selector = null
                clipData = null
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
                addCategory(Intent.CATEGORY_BROWSABLE)
            }
            val found = runCatching { context.packageManager.resolveActivity(safe, PackageManager.MATCH_DEFAULT_ONLY) }.getOrNull()
            val owner = found?.activityInfo?.packageName
            val name = when (owner) {
                null, context.packageName -> null
                // The system's chooser: several apps would do.
                "android" -> ""
                else -> runCatching { found.activityInfo.applicationInfo.loadLabel(context.packageManager).toString() }.getOrDefault("")
            }
            return OutsideLink(safe, name, fallback)
        }
    }
}
