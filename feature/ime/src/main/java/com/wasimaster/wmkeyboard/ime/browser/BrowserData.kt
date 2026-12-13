package com.wasimaster.wmkeyboard.ime.browser

import android.content.Context
import android.os.Build
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewDatabase
import androidx.webkit.ProfileStore
import androidx.webkit.WebStorageCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.wasimaster.wmkeyboard.core.debug.DebugLog

/**
 * What the WebView keeps of the sites opened in the Browser tool: cookies,
 * site storage and cached files, all under the app's own private folder.
 *
 * Ordinary tabs share the WebView's default profile, which lasts until it is
 * cleared. Incognito tabs get a profile of their own, so nothing of one is in
 * the other, and the profile is emptied with the last incognito tab and
 * deleted from the disk by the next process: the WebView does not let a
 * profile go while the process that opened it lives.
 *
 * Only the keyboard's main process ever makes a WebView (the `:crash`,
 * `:semantic` and `:imagegen` processes have none), so there is one data
 * folder and no call for `WebView.setDataDirectorySuffix`.
 *
 * Main thread only, like everything of the WebView's.
 */
object BrowserData {

    private const val TAG = "browser"
    private const val INCOGNITO_PREFIX = "incognito-"

    /** An open browser's own part in [clear]: its pages go before their data does, or they would write it again. */
    internal var beforeClear: (() -> Unit)? = null

    /** The profile of the incognito tabs open now, or null when there are none. */
    private var incognito: String? = null
    private var leftoversGone = false

    /** Whether the phone has a WebView that can be used at all. */
    fun available(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching { WebView.getCurrentWebViewPackage() != null }.getOrDefault(false)
        } else {
            runCatching { WebViewCompat.getCurrentWebViewPackage(context) != null }.getOrDefault(false)
        }

    /** Whether this WebView can keep incognito tabs apart. One from before 2023 cannot, and gets none. */
    fun canIncognito(): Boolean =
        runCatching { WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE) }.getOrDefault(false)

    /**
     * Puts [view] in the incognito tabs' profile. Right after the view is
     * made: the WebView refuses once anything else was done with it. False
     * when it could not, and the view must not be used.
     */
    fun makeIncognito(view: WebView): Boolean {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) return false
        val name = incognito ?: (INCOGNITO_PREFIX + System.currentTimeMillis()).also { incognito = it }
        return runCatching { WebViewCompat.setProfile(view, name) }
            .onFailure { DebugLog.w(TAG, "no incognito profile: ${it.javaClass.simpleName}") }
            .isSuccess
    }

    /** The cookies [view] uses: its profile's, not always the default ones. */
    fun cookiesOf(view: WebView): CookieManager =
        if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
            runCatching { WebViewCompat.getProfile(view).cookieManager }.getOrElse { CookieManager.getInstance() }
        } else {
            CookieManager.getInstance()
        }

    /** The last incognito tab is closed: everything its profile held goes. */
    fun endIncognito() {
        val name = incognito ?: return
        incognito = null
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) return
        runCatching {
            val profile = ProfileStore.getInstance().getProfile(name) ?: return
            empty(profile.webStorage, profile.cookieManager)
        }.onFailure { DebugLog.w(TAG, "incognito profile not emptied: ${it.javaClass.simpleName}") }
    }

    /** Deletes the incognito profiles an earlier process left. Once, before the first page. */
    fun dropLeftovers() {
        if (leftoversGone) return
        leftoversGone = true
        if (!canIncognito() || !WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) return
        runCatching {
            val store = ProfileStore.getInstance()
            store.allProfileNames.filter { it.startsWith(INCOGNITO_PREFIX) && it != incognito }.forEach { name ->
                runCatching { store.deleteProfile(name) }
            }
        }
    }

    /**
     * Cookies, site data, cached files and saved logins of every site, the
     * history and the open tabs. Bookmarks stay: they were kept on purpose.
     */
    fun clear(context: Context) {
        BrowserStore.clearHistory(context)
        BrowserStore.saveTabs(context, emptyList())
        beforeClear?.invoke()
        if (!available(context)) return
        runCatching {
            empty(WebStorage.getInstance(), CookieManager.getInstance())
            WebViewDatabase.getInstance(context).clearHttpAuthUsernamePassword()
            if (!WebViewFeature.isFeatureSupported(WebViewFeature.DELETE_BROWSING_DATA)) {
                // The cache is one for the whole app, but only a view can clear it.
                WebView(context.applicationContext ?: context).run {
                    clearCache(true)
                    destroy()
                }
            }
        }.onFailure { DebugLog.w(TAG, "site data not cleared: ${it.javaClass.simpleName}") }
    }

    private fun empty(storage: WebStorage, cookies: CookieManager) {
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DELETE_BROWSING_DATA)) {
            WebStorageCompat.deleteBrowsingData(storage) {}
        } else {
            storage.deleteAllData()
            cookies.removeAllCookies(null)
            cookies.flush()
        }
    }
}
