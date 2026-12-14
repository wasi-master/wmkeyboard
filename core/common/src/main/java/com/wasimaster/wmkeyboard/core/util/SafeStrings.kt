package com.wasimaster.wmkeyboard.core.util

import android.content.Context
import android.content.res.Resources
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import java.util.IllegalFormatException
import java.util.Locale

/**
 * Format strings read so that a broken translation shows its text instead of
 * ending the app.
 *
 * Play translates the app on its own after an upload, and those strings never
 * pass this repository's checks. It has turned `%1$s` into `%1$d`, and dropped
 * one of the two signs in "160%%", which closed the app on every language's
 * page in 13 interface languages on Play's 0.6.8. `String.format` throws on
 * either. Everything that formats a resource reads it through these, or
 * through `stringResource` in `core.ui` for Compose; `StringFormatSafetyTest`
 * looks for calls that do not.
 */
fun Resources.safeString(@StringRes id: Int, vararg formatArgs: Any?): String =
    if (formatArgs.isEmpty()) {
        getString(id)
    } else {
        try {
            getString(id, *formatArgs)
        } catch (_: IllegalFormatException) {
            formatLeniently(getString(id), formatArgs)
        }
    }

/** [safeString] for a plural. */
fun Resources.safeQuantityString(@PluralsRes id: Int, count: Int, vararg formatArgs: Any?): String =
    if (formatArgs.isEmpty()) {
        getQuantityString(id, count)
    } else {
        try {
            getQuantityString(id, count, *formatArgs)
        } catch (_: IllegalFormatException) {
            formatLeniently(getQuantityString(id, count), formatArgs)
        }
    }

/** [safeString] from a context's resources. */
fun Context.safeString(@StringRes id: Int, vararg formatArgs: Any?): String = resources.safeString(id, *formatArgs)

/** [safeQuantityString] from a context's resources. */
fun Context.safeQuantityString(@PluralsRes id: Int, count: Int, vararg formatArgs: Any?): String =
    resources.safeQuantityString(id, count, *formatArgs)

/**
 * What `String.format` would have made of [text], one placeholder at a time: a
 * placeholder whose value does not fit it shows the value as it is, one with
 * no value is left out, and a per cent sign that starts no placeholder stays.
 */
internal fun formatLeniently(text: String, args: Array<out Any?>): String {
    var next = 0
    return PLACEHOLDER.replace(text) { match ->
        if (match.value == "%%") return@replace "%"
        val (position, style, type, plainStyle, plainType) = match.destructured
        val index = if (position.isEmpty()) next++ else position.toInt() - 1
        if (index !in args.indices) return@replace ""
        try {
            String.format(Locale.getDefault(), "%$style$type$plainStyle$plainType", args[index])
        } catch (_: IllegalFormatException) {
            args[index].toString()
        }
    }
}

/**
 * `%%`, a numbered placeholder such as `%1$s` (spaces a translator put inside
 * it are passed over), or a plain one such as `%d`. The plain one has to end
 * the word, since a lone sign in front of a word is a per cent sign.
 */
private val PLACEHOLDER =
    Regex("%%|%\\s?(\\d{1,2})\\s?\\$\\s?([0-9.,]*)([sdfxX])|%([0-9.,]*)([sdfxX])(?![A-Za-z])")
