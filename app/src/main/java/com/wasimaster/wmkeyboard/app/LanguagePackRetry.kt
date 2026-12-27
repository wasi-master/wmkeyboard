package com.wasimaster.wmkeyboard.app

import android.content.Context

/**
 * When a language pack that could not be fetched at a process start is tried
 * for again ([LanguagePackDownloads.fetchWanted]). The keyboard's process
 * starts many times a day, and each start used to ask for the pack again,
 * downloading all of it when the file is there but is not accepted.
 *
 * Picking a language in the app never waits for this.
 */
internal object LanguagePackRetry {

    enum class Kind {
        /** No answer, or not all of the file. */
        NETWORK,

        /** The release has no such file, or it is not this version's: asking again soon changes nothing. */
        REFUSED,
    }

    /** The last failure: of [tag]'s pack for the build [versionCode], the [times]th in a row. */
    data class Failure(val versionCode: Int, val tag: String, val atMs: Long, val kind: Kind, val times: Int) {

        /** Another version's failure or another language's says nothing, nor does one from a clock set back since. */
        fun holdsBack(versionCode: Int, tag: String, nowMs: Long): Boolean =
            this.versionCode == versionCode && this.tag == tag && nowMs >= atMs && nowMs - atMs < waitMs()

        private fun waitMs(): Long =
            if (kind == Kind.REFUSED) WAITS_MS.last() else WAITS_MS[(times - 1).coerceIn(WAITS_MS.indices)]

        fun encode(): String = listOf(versionCode, tag, atMs, kind.name, times).joinToString("|")

        companion object {
            fun decode(raw: String): Failure? = runCatching {
                val (version, tag, at, kind, times) = raw.split('|')
                Failure(version.toInt(), tag, at.toLong(), Kind.valueOf(kind), times.toInt())
            }.getOrNull()
        }
    }

    private const val HOUR_MS = 60L * 60 * 1000
    private val WAITS_MS = longArrayOf(HOUR_MS, 6 * HOUR_MS, 24 * HOUR_MS)

    /** The failure to keep after [kind] just happened, [last] being the one kept until now. */
    fun after(last: Failure?, versionCode: Int, tag: String, kind: Kind, nowMs: Long): Failure {
        val again = last != null && last.versionCode == versionCode && last.tag == tag
        return Failure(versionCode, tag, nowMs, kind, if (again) last.times + 1 else 1)
    }

    private const val FILE = "language_pack_retry"
    private const val KEY = "last_failure"

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun last(context: Context): Failure? = prefs(context).getString(KEY, null)?.let(Failure::decode)

    fun failed(context: Context, versionCode: Int, tag: String, kind: Kind) {
        val failure = after(last(context), versionCode, tag, kind, System.currentTimeMillis())
        prefs(context).edit().putString(KEY, failure.encode()).apply()
    }

    fun clear(context: Context) = prefs(context).edit().remove(KEY).apply()
}
