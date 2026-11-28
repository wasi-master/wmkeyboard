package com.wasimaster.wmkeyboard.ime.wmnotes

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.wasimaster.wmkeyboard.core.settings.SettingsRepository
import com.wasimaster.wmkeyboard.ime.suite.SuiteTrust

/**
 * The keyboard's side of the link with WM Notes: how much of the notes WM Notes may read and
 * change over the live bridge ([NotesBridgeProvider]), and the way into a note there.
 *
 * The choice is kept on this phone only, outside the settings and their backups, as WM
 * Calendar's link is: a backup restored elsewhere must never start handing the notes to
 * another app, and whether WM Notes is installed is this phone's business.
 *
 * - [SHARE_NONE] (the start): every method but `status` answers `off`.
 * - [SHARE_ONCE]: one `snapshot`, then sharing turns off again. The `apply` that answers it is
 *   let through once, against the revision that snapshot gave, for [ONCE_WINDOW_MS], and the
 *   pictures and the rest are answered for that long too.
 * - [SHARE_FOLLOW]: every call is answered, so WM Notes keeps the two in step.
 */
object WmNotesLink {
    const val APP_PACKAGE = NotesWire.APP_PACKAGE

    const val SHARE_NONE = NotesWire.SHARE_NONE
    const val SHARE_ONCE = NotesWire.SHARE_ONCE
    const val SHARE_FOLLOW = NotesWire.SHARE_FOLLOW

    /** How long a "once" snapshot leaves the door open for the pass that read it to finish. */
    const val ONCE_WINDOW_MS = 10 * 60_000L

    private const val FILE = "wm_notes_link"
    private const val SHARE = "share"
    private const val ONCE_REVISION = "once_revision"
    private const val ONCE_UNTIL = "once_until"
    private const val ONCE_APPLIED = "once_applied"
    private val SHARES = setOf(SHARE_NONE, SHARE_ONCE, SHARE_FOLLOW)

    @Volatile
    private var repository: SettingsRepository? = null

    /** Once a process, from the application: the settings an `apply` tells the keyboard about. */
    fun start(repository: SettingsRepository) {
        this.repository = repository
    }

    internal fun repository(context: Context): SettingsRepository =
        repository ?: SettingsRepository(context.applicationContext).also { repository = it }

    /** WM Notes is on this phone and signed by the family. Blocking: it asks the package manager. */
    fun installed(context: Context): Boolean = SuiteTrust.trusted(context, APP_PACKAGE) == true

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun share(context: Context): String = prefs(context).getString(SHARE, SHARE_NONE)?.takeIf { it in SHARES } ?: SHARE_NONE

    /** A new choice also closes any "once" window still open. */
    fun setShare(context: Context, mode: String) {
        if (mode !in SHARES) return
        prefs(context).edit().putString(SHARE, mode).remove(ONCE_REVISION).remove(ONCE_UNTIL).remove(ONCE_APPLIED).apply()
    }

    /** Whether a call of [method] is answered now, under the person's choice. */
    internal fun admits(context: Context, method: String, now: Long = System.currentTimeMillis()): Boolean {
        val mode = share(context)
        if (mode == SHARE_FOLLOW) return true
        // Before its snapshot, "once" has nothing to apply against.
        if (mode == SHARE_ONCE) return method != NotesWire.APPLY
        val p = prefs(context)
        if (now >= p.getLong(ONCE_UNTIL, 0L)) return false
        return method != NotesWire.APPLY || !p.getBoolean(ONCE_APPLIED, false)
    }

    /**
     * A snapshot was read at [revision]. Under "once" that spends the share: sharing turns off,
     * and the window for the pass that read it opens.
     */
    internal fun snapshotTaken(context: Context, revision: Long, now: Long = System.currentTimeMillis()) {
        if (share(context) != SHARE_ONCE) return
        prefs(context).edit()
            .putString(SHARE, SHARE_NONE)
            .putLong(ONCE_REVISION, revision)
            .putLong(ONCE_UNTIL, now + ONCE_WINDOW_MS)
            .putBoolean(ONCE_APPLIED, false)
            .commit()
    }

    /** Under an open "once" window, an apply must name the revision the snapshot gave. */
    internal fun onceBaseMatches(context: Context, base: Long): Boolean {
        if (share(context) == SHARE_FOLLOW) return true
        val p = prefs(context)
        return !p.contains(ONCE_REVISION) || p.getLong(ONCE_REVISION, 0L) == base
    }

    /** The one apply a "once" window lets through has been answered. */
    internal fun applied(context: Context) {
        if (share(context) == SHARE_FOLLOW) return
        val p = prefs(context)
        if (p.contains(ONCE_UNTIL)) p.edit().putBoolean(ONCE_APPLIED, true).commit()
    }

    /**
     * WM Notes on note [id] (it keeps the keyboard's note ids), or its home when it has no
     * screen for the link. Null when WM Notes is not the family's.
     */
    fun openNote(context: Context, id: Long): Intent? {
        if (!installed(context)) return null
        val link = Intent(Intent.ACTION_VIEW, Uri.parse("wmnotes://note/$id"))
            .setPackage(APP_PACKAGE)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (link.resolveActivity(context.packageManager) != null) return link
        return context.packageManager.getLaunchIntentForPackage(APP_PACKAGE)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
