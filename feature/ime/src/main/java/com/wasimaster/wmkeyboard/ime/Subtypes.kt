package com.wasimaster.wmkeyboard.ime

import android.view.inputmethod.InputMethodSubtype
import android.view.inputmethod.InputMethodSubtype.InputMethodSubtypeBuilder
import com.wasimaster.wmkeyboard.core.layout.LayoutSpec
import com.wasimaster.wmkeyboard.core.layout.language
import com.wasimaster.wmkeyboard.core.layout.script
import com.wasimaster.wmkeyboard.core.script.ScriptId

/**
 * Bridges the app's layouts to Android's [InputMethodSubtype] system so the OS
 * language switcher (the "Choose input method" sheet, the launcher globe on some
 * devices) lists every enabled layout and hands selection back to us.
 *
 * `activeLayoutId` stays the single source of truth; the OS is mirrored
 * best-effort — see `WMKeyboardService.registerSubtypes` /
 * `mirrorSubtypeToOs` / `onCurrentInputMethodSubtypeChanged`. The subtype↔layout
 * bridge is the [LAYOUT_ID_KEY] entry in the subtype's extra-value string.
 */

/** Extra-value key carrying the layout id a subtype stands for. */
private const val LAYOUT_ID_KEY = "layoutId"

/** The extra-value string encoding [layoutId] for a subtype (`layoutId=<id>`). */
internal fun layoutExtraValue(layoutId: String): String = "$LAYOUT_ID_KEY=$layoutId"

/**
 * The framework's own extra-value key: when a subtype's name resource holds a
 * `%s`, this string is formatted into it instead of the locale's display name.
 * `InputMethodSubtype.EXTRA_KEY_UNTRANSLATABLE_STRING_IN_SUBTYPE_NAME`, which is
 * hidden API but has read this key since API 19.
 */
private const val NAME_OVERRIDE_KEY = "UntranslatableReplacementStringInSubtypeName"

/**
 * The whole extra-value string for a subtype: the layout id, and the switcher
 * label when [nameOverride] asks for one. The value is a comma-separated list
 * of `key=value` pairs, so a name carrying either separator is flattened
 * rather than allowed to break the pair after it.
 */
internal fun subtypeExtraValue(layoutId: String, nameOverride: String?): String {
    val base = layoutExtraValue(layoutId)
    val safe = nameOverride?.replace(',', ' ')?.replace('=', ' ')?.trim().orEmpty()
    if (safe.isEmpty()) return base
    return "$base,$NAME_OVERRIDE_KEY=$safe"
}

/**
 * The label the OS switcher shows for a language in place of the one it derives
 * from the locale, or null to leave the framework's name alone.
 *
 * Android names `hi-Latn` "Hindi (Latin)", which next to "Hindi (India)" in the
 * same sheet says nothing about which of the two is the phonetic layout (#497).
 * The romanized languages are the ones this app deliberately names differently
 * from their locale, "Hinglish · Hindi (Romanized)", so that name goes out to
 * the switcher too. Every other language keeps the framework's locale name,
 * which is translated into the phone's language where this one is not.
 */
internal fun subtypeNameOverride(languageId: String, displayName: String): String? =
    displayName.takeIf { languageId.endsWith(ROMANIZED_ID_SUFFIX) && it.isNotBlank() }

/** How the romanized languages' ids end: `hi_rom`, `bn_rom`, `ar_rom`, and the rest. */
private const val ROMANIZED_ID_SUFFIX = "_rom"

/**
 * The language tag a subtype claims for a language whose own tag is
 * [localeTag]: "en-AU" while its word list is the Australian one ([region]),
 * and plain "en" with no such list.
 *
 * The region in [localeTag] is the one its voice, numbers and grammar checks
 * default to, not one the user picked, and Android writes it into the layout's
 * name: an Australian, or anyone typing Dvorak in London, read "English
 * (United States)" (#1832), and a Zhuyin layout "Chinese (China)". The script
 * stays, since "Serbian" and "Serbian (Latin)" are two languages here. A
 * language with the region in its own id ([languageId], `kk-CN`) is that
 * region's, so its tag is left whole.
 */
internal fun subtypeLanguageTag(languageId: String, localeTag: String, region: String?): String {
    if (languageId.split('-').drop(1).any(::isRegionSubtag)) return localeTag
    val subtags = localeTag.split('-')
    val plain = subtags.filterIndexed { i, subtag -> i == 0 || !isRegionSubtag(subtag) }.joinToString("-")
    return if (region.isNullOrEmpty()) plain else "$plain-$region"
}

/** A region as our tags write one: two capitals ("AU") or three digits ("001"). */
private fun isRegionSubtag(subtag: String): Boolean = when (subtag.length) {
    2 -> subtag.all { it in 'A'..'Z' }
    3 -> subtag.all { it in '0'..'9' }
    else -> false
}

/**
 * A 31-bit id derived only from the layout id, so a layout keeps the same
 * subtype identity across process restarts and app updates. Android persists the
 * user's enabled-subtype choice by this int — a value that shifted when, say, a
 * display name changed would silently disable the user's picks. Same algorithm
 * as [String.hashCode], forced non-negative (the framework rejects some negative
 * ids).
 *
 * Also what `InputMethodSubtype.hashCode()` returns for our subtypes, and that
 * is the identity `setExplicitlyEnabledInputMethodSubtypes` works in — where 0
 * means "unspecified", so it is nudged off that one value.
 */
internal fun stableSubtypeId(layoutId: String): Int {
    var h = 0
    for (c in layoutId) h = 31 * h + c.code
    return (h and 0x7fffffff).let { if (it == 0) 1 else it }
}

/**
 * Reads the layout id out of a subtype's raw extra-value string, or null when the
 * subtype is not one of ours (method.xml declares none, but the framework hands
 * back a subtype we never registered often enough — a stale one from before an
 * update, say — to be worth the null). Pure so it is unit-testable without the
 * Android framework's [InputMethodSubtype].
 */
internal fun layoutIdFromExtraValue(extraValue: String?): String? {
    if (extraValue.isNullOrEmpty()) return null
    for (pair in extraValue.split(',')) {
        val eq = pair.indexOf('=')
        if (eq > 0 && pair.substring(0, eq) == LAYOUT_ID_KEY) {
            return pair.substring(eq + 1).ifEmpty { null }
        }
    }
    return null
}

/**
 * One OS subtype describing [spec]: locale + language tag for the switcher's
 * label, the layout id in the extra value so [layoutIdOf] can map a selection
 * back. Both `subtypeLocale` (legacy underscore form) and `languageTag` are set
 * — the tag is the modern field, but some OEM switchers still read the locale.
 *
 * [nameResId] chooses the label the switcher shows: 0 (the default) lets the
 * framework derive it from the locale (the plain language name); a string
 * resource containing `%s` is formatted with that locale name, e.g. a
 * "WM Keyboard · %s" resource yields an app-name-first label. A romanized
 * language puts its own name in that `%s` instead ([subtypeNameOverride]), so
 * with no resource asked for it still needs one, the bare "%s".
 *
 * [region] is the region of the language's chosen word list, if it has one
 * ([subtypeLanguageTag]). It is no part of the id, so a language ticked in the
 * system's list stays ticked when the region changes.
 */
fun subtypeFor(spec: LayoutSpec, nameResId: Int = 0, region: String? = null): InputMethodSubtype {
    val lang = spec.language()
    val tag = subtypeLanguageTag(lang.id, lang.localeTag, region)
    val asciiCapable = spec.script().id == ScriptId.LATIN
    val nameOverride = subtypeNameOverride(lang.id, lang.displayName)
    val resId = if (nameOverride != null && nameResId == 0) R.string.subtype_plain_label else nameResId
    return InputMethodSubtypeBuilder()
        .setSubtypeMode("keyboard")
        .setSubtypeNameResId(resId)
        .setSubtypeLocale(tag.replace('-', '_'))
        .setLanguageTag(tag)
        .setSubtypeExtraValue(subtypeExtraValue(spec.id, nameOverride))
        .setIsAsciiCapable(asciiCapable)
        .setOverridesImplicitlyEnabledSubtype(false)
        .setSubtypeId(stableSubtypeId(spec.id))
        .build()
}

/**
 * The one subtype registered while the OS switcher is off: [spec]'s language,
 * under the keyboard's own name ([labelResId], the IME's manifest label).
 *
 * With no subtype at all Android has no idea what language is being typed, and
 * the system spell checker, left on "use system language", falls back to the
 * phone's language: an English phone underlined every Indonesian word, and a
 * tap on one opened the browser's fix menu over the keyboard. This tells it the
 * language without the picker growing a language name, since a label with no
 * `%s` is shown as it stands.
 *
 * No layout id in the extra value, so [layoutIdOf] reads it as not ours and a
 * selection of it is never followed back into the keyboard. [region] as in
 * [subtypeFor], which is what a spell checker picks its English by.
 */
fun languageOnlySubtype(spec: LayoutSpec, labelResId: Int, region: String? = null): InputMethodSubtype {
    val lang = spec.language()
    val tag = subtypeLanguageTag(lang.id, lang.localeTag, region)
    return InputMethodSubtypeBuilder()
        .setSubtypeMode("keyboard")
        .setSubtypeNameResId(labelResId)
        .setSubtypeLocale(tag.replace('-', '_'))
        .setLanguageTag(tag)
        .setIsAsciiCapable(spec.script().id == ScriptId.LATIN)
        .setOverridesImplicitlyEnabledSubtype(false)
        .setSubtypeId(stableSubtypeId("$LANGUAGE_ONLY_PREFIX$tag"))
        .build()
}

/** Keeps [languageOnlySubtype]'s ids apart from any layout's own. */
private const val LANGUAGE_ONLY_PREFIX = "os-language:"

/** The layout id a subtype stands for, or null if it is not one of ours. */
fun layoutIdOf(subtype: InputMethodSubtype?): String? =
    layoutIdFromExtraValue(subtype?.extraValue)
