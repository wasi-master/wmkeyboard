package com.wasimaster.wmkeyboard.app

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.os.LocaleList
import com.wasimaster.wmkeyboard.BuildConfig
import com.wasimaster.wmkeyboard.app.language.fetchAppLanguage
import java.util.Locale

/**
 * The language the settings app is shown in, separate from the phone's (#322).
 *
 * Android 13 and up keep this themselves, as the per-app language under
 * Settings > Apps > WM Keyboard > Language, and [LocaleManager] reads and writes
 * that same value, so the picker here and the system's can never disagree. The
 * system also restarts the screen and fetches a Play language split on its own.
 *
 * Android 12 and below have no such thing. There the choice is kept in a small
 * preferences file and applied by [wrap] as each settings screen is created;
 * see [MainActivity.attachBaseContext]. The keyboard itself keeps the phone's
 * language on those versions: it has no activity to wrap.
 */
internal object AppLanguage {

    /**
     * Every interface language this install can show, English first. The
     * standard GitHub build lists every language but carries English alone,
     * and can only add another on Android 11 and up (language packs), so
     * below that it offers English.
     */
    val available: List<String> = BuildConfig.APP_LOCALES.split(',').filter { it.isNotBlank() }
        .let { if (BuildConfig.LANGUAGE_PACKS && !LanguagePackDownloads.active) listOf("en") else it }

    /** False on an English-only build, where the picker would have one entry. */
    val canChoose: Boolean get() = available.size > 1

    private const val PREFS = "app_language"
    private const val KEY_TAG = "tag"

    /**
     * The chosen language as one of [available], or null to follow the phone.
     *
     * Android 13+ may hand back a tag set from the system screen in a form a
     * little different from ours (`he` for our `iw`, `nb` for `no`), so the match
     * goes through [canonicalLocaleTag].
     */
    fun selected(context: Context): String? {
        val raw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.getSystemService(LocaleManager::class.java)
                ?.applicationLocales
                ?.takeUnless { it.isEmpty }
                ?.get(0)
                ?.toLanguageTag()
        } else {
            prefs(context).getString(KEY_TAG, null)
        }
        return raw?.let { matchAvailable(it, available) }
    }

    /**
     * Switches the app to [tag], or back to the phone's language for null.
     *
     * The language's resources are fetched first where the build does not carry
     * them. On Android 13+ the system then recreates the screen by itself, and
     * below that the activity is recreated here.
     *
     * Picking the language already chosen is how a download that failed is
     * tried again. The system sees no change in that, so the screen is
     * recreated here on every version (#1936).
     */
    fun select(context: Context, tag: String?) {
        val activity = context.findActivity()
        val again = selected(context) == tag
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val apply = {
                context.getSystemService(LocaleManager::class.java)?.applicationLocales =
                    if (tag == null) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(tag)
                if (again && activity != null && !activity.isFinishing && !activity.isDestroyed) activity.recreate()
            }
            // Before the switch, so the screen the system recreates is already
            // in the language: it does so once, at the switch, and a language
            // that landed after that left the screen in English.
            if (activity != null) fetchAppLanguage(activity, tag) { apply() } else apply()
            return
        }
        prefs(context).edit().apply {
            if (tag == null) remove(KEY_TAG) else putString(KEY_TAG, tag)
        }.commit()
        if (activity != null) {
            fetchAppLanguage(activity, tag) {
                // A Play download can outlast the screen that asked for it.
                if (!activity.isFinishing && !activity.isDestroyed) activity.recreate()
            }
        }
    }

    /**
     * The base context an activity should run on: unchanged on Android 13+, and
     * below that one whose configuration carries the chosen language.
     *
     * On Android 13+ it also moves a choice made before the phone was upgraded
     * over to the system, once, so it is not lost.
     */
    fun wrap(base: Context): Context {
        val stored = prefs(base).getString(KEY_TAG, null) ?: return base
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val manager = base.getSystemService(LocaleManager::class.java)
            if (manager != null && manager.applicationLocales.isEmpty) {
                manager.applicationLocales = LocaleList.forLanguageTags(stored)
            }
            prefs(base).edit().remove(KEY_TAG).apply()
            return base
        }
        val config = Configuration(base.resources.configuration)
        config.setLocales(LocaleList.forLanguageTags(stored))
        return base.createConfigurationContext(config)
    }

    /** The phone's own language, which "System default" stands for. */
    fun systemLocale(): Locale = Resources.getSystem().configuration.locales[0]

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}

/** A language's name in itself: "বাংলা", "Deutsch", "中文 (中国)". */
internal fun nativeLanguageName(tag: String): String {
    val locale = Locale.forLanguageTag(tag)
    return locale.getDisplayName(locale).replaceFirstChar { it.titlecase(locale) }
}

/** A language's name in [inLocale], for the line under its own name. */
internal fun languageNameIn(tag: String, inLocale: Locale): String =
    Locale.forLanguageTag(tag).getDisplayName(inLocale).replaceFirstChar { it.titlecase(inLocale) }

/**
 * One spelling per language, so tags from different sources compare equal.
 * Android's resource folders keep the retired ISO codes (`iw`, `in`, `ji`) and
 * Norwegian as `no`; the registry and newer Android use `he`, `id`, `yi`, `nb`.
 */
internal fun canonicalLocaleTag(tag: String): String {
    val locale = Locale.forLanguageTag(tag.replace('_', '-'))
    val language = when (val code = locale.language.lowercase(Locale.ROOT)) {
        "iw" -> "he"
        "in" -> "id"
        "ji" -> "yi"
        "no" -> "nb"
        else -> code
    }
    return if (locale.country.isEmpty()) language else "$language-${locale.country}"
}

/**
 * The entry of [available] that [tag] means: the same language and region if
 * there is one, else the same language. Null when this build has no such
 * language at all.
 */
internal fun matchAvailable(tag: String, available: List<String>): String? {
    val wanted = canonicalLocaleTag(tag)
    available.firstOrNull { canonicalLocaleTag(it) == wanted }?.let { return it }
    val language = wanted.substringBefore('-')
    return available.firstOrNull { canonicalLocaleTag(it).substringBefore('-') == language }
}

internal tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
