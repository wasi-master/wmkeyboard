package com.wasimaster.wmkeyboard.app

import android.content.Context
import android.content.res.Resources
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.pm.PackageInfoCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.core.ui.pluralStringResource
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.common.R as CommonR
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.ChevronLeft
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.ChevronRight
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Close
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.FormatListBulleted

/**
 * The settings an update brought (#970), shown where they live: a gold border
 * on each new row, and a bar at the bottom of the screen that walks through
 * them one at a time.
 *
 * Nothing records which version a row arrived in, and nothing needs to. Each
 * version leaves behind the names of the rows it had, route and title
 * resource name, which are the same in every build and every language. The
 * first launch after an update compares the index against them, and what it
 * did not have before is new. The very first install records the names and
 * marks nothing: every setting is new then, and saying so says nothing.
 *
 * The borders and the bar are apart (#1242): closing the bar puts the bar
 * away and leaves the borders. A row's border goes when the row is tapped,
 * or a day after it was first on screen, so an update that brings 185 rows
 * marks each one where the user next comes across it, without a walk
 * through all of them first.
 */
internal object NewSettings {
    private const val PREFS = "new_settings"
    private const val KEY_VERSION = "version_code"
    private const val KEY_KNOWN = "known"
    private const val KEY_FRESH = "fresh"

    /** Whether the bar is up; closing it leaves the borders (#1242). */
    private const val KEY_BAR = "bar_open"

    /** When each new row was first on screen, as "key<TAB>millis": its border lasts a day from then. */
    private const val KEY_SEEN = "seen"

    /** Whether the installed version's notes open by themselves after an update (#730). */
    private const val KEY_SHOW_NOTES = "show_notes_after_update"

    /** Whether the walk steps over a new row another setting is hiding (#970 follow-up). */
    private const val KEY_SKIP_HIDDEN = "skip_hidden"

    /** The version whose notes are still to be shown after its update (#730); -1 for none. */
    private const val KEY_NOTES_DUE = "notes_due"

    /** How long a new row keeps its border after it was first on screen (#1242). */
    private const val BORDER_MS = 24L * 60 * 60 * 1000

    /**
     * What the latest update that brought any settings brought, kept when the
     * bar is closed, so About can walk through them again. A recut that adds
     * nothing leaves it alone rather than emptying it.
     */
    private const val KEY_LAST = "last_added"

    /** The new rows, in the index's order, which is the order the screens list them. */
    var entries: List<SettingsSearchEntry> by mutableStateOf(emptyList())
        private set

    /** Title resources of the rows that wear the gold border, which the rows match on. */
    var titles: Set<Int> by mutableStateOf(emptySet())
        private set

    /** The rows behind [titles], for a row that only knows its title text. */
    private var bordered: List<SettingsSearchEntry> by mutableStateOf(emptyList())

    /** Each new row's prefs key by title resource, and when it was first on screen. */
    private var keyOf: Map<Int, String> = emptyMap()
    private val seenAt = HashMap<String, Long>()

    /** Which of [entries] the bar last opened, or -1 before it has opened one. */
    var at: Int by mutableIntStateOf(-1)
        private set

    /** The rows the latest update added, which [replay] brings back; empty on a first install. */
    var lastAdded: List<SettingsSearchEntry> by mutableStateOf(emptyList())
        private set
    private var lastKeys: Set<String> = emptySet()

    /**
     * How much of the bottom of the page the bar covers, in pixels, or 0
     * while it is not drawn; what is docked under it is not counted. A settings page leaves this much room under its
     * last row, so a new row at the foot of a page can still be scrolled
     * clear of the bar that points at it.
     */
    var barHeight: Int by mutableIntStateOf(0)

    /** What each screen being drawn has docked at its foot, in pixels; see [ScreenFoot]. */
    private val feet = mutableStateMapOf<Any, Int>()

    /**
     * How tall the docked foot of the screen in front is, in pixels, or 0: the
     * keyboard test's field, a selection's buttons. The bar stands on top of
     * it, or it covers what is being typed (#1618). The tallest while one
     * screen pushes over another and both draw theirs.
     */
    val footHeight: Int get() = feet.values.maxOrNull() ?: 0

    fun reportFoot(screen: Any, height: Int) {
        feet[screen] = height
    }

    fun dropFoot(screen: Any) {
        feet.remove(screen)
    }

    /**
     * The title resource of the row the walk opened when another setting is
     * hiding it and it is drawn greyed out instead (see [peekHiddenRows]), or
     * 0. The bar says why the row is grey.
     */
    var hiddenHere: Int by mutableIntStateOf(0)

    /**
     * Whether a new row another setting is hiding is stepped over rather than
     * shown greyed (#970 follow-up): the user asked to see what they can use
     * now, and a setting under a switch they keep off is not that. Off by
     * default, which is the greyed row [peekHiddenRows] draws. Read at
     * [load], kept on this phone like the rest of the walk's state.
     */
    var skipHidden: Boolean by mutableStateOf(false)
        private set

    /**
     * True while the page in front was opened by a step of the walk and the
     * walk steps over hidden rows ([skipHidden]). Such a page leaves its
     * hidden rows hidden on arrival rather than greying them in, so that
     * [peekHiddenRows] finds the one the walk points at and the walk moves on.
     */
    val walkSkipsHidden: Boolean
        get() = skipHidden && at >= 0 && SettingsHighlight.centre && SettingsHighlight.target == entries.getOrNull(at)?.titleRes

    /** Bumped each time the screen the walk opened finds its row hidden and asks to step on. */
    var skipAsked: Int by mutableIntStateOf(0)
        private set

    /** Which way the bar last stepped: on, or back. A skip keeps going the same way. */
    var forward: Boolean = true
        private set

    /** Steps skipped since the user last pressed; past the whole list, everything is hidden and the walk stops skipping. */
    private var skippedInARow = 0

    /** The step a skip was already asked for, so a row composed twice asks once. */
    private var skipAskedAt = -1

    fun setSkipHidden(context: Context, on: Boolean) {
        skipHidden = on
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_SKIP_HIDDEN, on).apply()
    }

    /**
     * The screen the walk opened found the row it points at hidden by another
     * setting (#970 follow-up). True when the walk will step on past it, and
     * the row is not to be drawn greyed; false to draw it as before.
     */
    fun hiddenFound(titleRes: Int): Boolean {
        if (!skipHidden) return false
        if (entries.getOrNull(at)?.titleRes != titleRes) return false
        if (skippedInARow >= entries.size) return false
        if (skipAskedAt != at) {
            skipAskedAt = at
            skipAsked++
        }
        return true
    }

    /**
     * The settings index's destinations, its screens and tool pages, kept from
     * [load] with no words on them; [wholeIndex] hands them out.
     *
     * Only those, because [settingsCrumbSeed] looks a step's route up among
     * them and reads nothing else of the index. The whole index is about a
     * thousand rows, a few hundred of them destinations, and this object lives
     * as long as the process, which is the keyboard's: the other rows were
     * about 130 KB (estimate: 750 rows at 170 bytes) held for days by a
     * settings app opened once.
     */
    private var destinations: List<SettingsSearchEntry> = emptyList()

    /**
     * The settings index's destinations with their names in the language of
     * [res], so a step can seed the path the page it opens really lives at,
     * the way a search result does (#1111). The names are read when a step
     * asks: Android keeps each string read until the process ends, and most
     * launches never ask. The names are the only words on these rows.
     */
    fun wholeIndex(res: Resources): List<SettingsSearchEntry> =
        destinations.map { it.copy(title = res.getString(it.titleRes)) }

    /**
     * The installed version's release notes are waiting to open by themselves
     * (#730): set by the first launch after an update, not after a first
     * install, and cleared once they have been shown.
     */
    var notesDue: Boolean by mutableStateOf(false)
        private set

    /**
     * The notes were opened another way this launch, from the "Updated to"
     * notification, before or after [load] worked out that they were due:
     * [load] must not open them a second time.
     */
    private var notesTaken = false

    /**
     * The notes have been shown, or put away, or opened from the "Updated to"
     * notification: not again until the next update.
     */
    fun notesShown(context: Context) {
        notesTaken = true
        notesDue = false
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putLong(KEY_NOTES_DUE, -1L).apply()
    }

    /** About's switch for the notes after an update (#730). On unless turned off. */
    fun showNotesAfterUpdate(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_SHOW_NOTES, true)

    fun setShowNotesAfterUpdate(context: Context, on: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_SHOW_NOTES, on).apply()
        if (!on) notesDue = false
    }

    /** Reads, and after an update works out, the new rows. Off the main thread: it builds the index. */
    fun load(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val version = runCatching {
            PackageInfoCompat.getLongVersionCode(context.packageManager.getPackageInfo(context.packageName, 0))
        }.getOrDefault(0L)
        val res = context.resources
        // Keys and routes are all this needs of most rows, so the words are
        // read only for the ones it shows, below.
        val strings = ResourceSearchStrings(res)
        val whole = settingsSearchIndex(SearchStringIds(strings))
        destinations = whole.filter { it.weight == EntryWeight.SECTION || it.weight == EntryWeight.TOOL }
            .map { it.copy(title = "", subtitle = "", screenPath = emptyList(), keywords = "") }
        val index = whole.filter { it.titleRes != 0 }
        val keyed = index.associateBy { entry ->
            "${entry.route}#${runCatching { res.getResourceEntryName(entry.titleRes) }.getOrDefault(entry.title)}"
        }
        val fresh: Set<String>
        val last: Set<String>
        val sameVersion = prefs.getLong(KEY_VERSION, -1L) == version
        if (sameVersion) {
            fresh = prefs.getStringSet(KEY_FRESH, null).orEmpty()
            // A version from before KEY_LAST: its unseen rows are the best guess.
            last = prefs.getStringSet(KEY_LAST, null) ?: fresh
        } else {
            val known = prefs.getStringSet(KEY_KNOWN, null)
            // Nothing known is a first install, or a version from before this
            // existed: no way to tell what is new, so nothing is.
            val added = if (known.isNullOrEmpty()) emptySet() else keyed.keys - known
            // An update, not a first install: its notes are due (#730),
            // unless the notification already opened them.
            if (!known.isNullOrEmpty() && !notesTaken) prefs.edit().putLong(KEY_NOTES_DUE, version).apply()
            last = added.ifEmpty { prefs.getStringSet(KEY_LAST, null).orEmpty() }
            fresh = added
            prefs.edit()
                .putLong(KEY_VERSION, version)
                .putStringSet(KEY_KNOWN, keyed.keys + known.orEmpty())
                .putStringSet(KEY_FRESH, added)
                .putStringSet(KEY_LAST, last)
                .putBoolean(KEY_BAR, true)
                .putStringSet(KEY_SEEN, emptySet())
                .apply()
        }
        notesDue = !notesTaken && prefs.getLong(KEY_NOTES_DUE, -1L) == version && prefs.getBoolean(KEY_SHOW_NOTES, true)
        skipHidden = prefs.getBoolean(KEY_SKIP_HIDDEN, false)
        lastKeys = last
        val shown = keyed.filterKeys { it in fresh || it in last }.mapValues { (_, entry) -> entry.withWords(strings) }
        lastAdded = shown.filterKeys { it in last }.values.distinctBy { it.titleRes }
        // Only the rows this update or the last one brought: [sighted] and
        // [touched] look up nothing else, since a row wears the border only
        // when its key is fresh or, after [replay], last. Every row's key was
        // about 115 KB (estimate: a thousand map nodes, boxed ids and
        // "route#name" strings) kept for the life of the process. Filtered
        // after the association, so a title two rows share keeps the key it had.
        keyOf = keyed.entries.associate { (key, entry) -> entry.titleRes to key }
            .filterValues { it in fresh || it in last }
        seenAt.clear()
        prefs.getStringSet(KEY_SEEN, null).orEmpty().forEach { line ->
            val tab = line.lastIndexOf('\t')
            if (tab > 0) line.substring(tab + 1).toLongOrNull()?.let { seenAt[line.substring(0, tab)] = it }
        }
        val now = System.currentTimeMillis()
        val rows = shown.filterKeys { it in fresh }.values.distinctBy { it.titleRes }
        val lasting = shown.filterKeys { key -> key in fresh && seenAt[key]?.let { now - it < BORDER_MS } != false }
        show(
            bar = if (prefs.getBoolean(KEY_BAR, true)) rows else emptyList(),
            borders = lasting.values.distinctBy { it.titleRes },
        )
    }

    /**
     * Whether the row with title resource [titleRes], or with [title] where
     * it has none, wears the gold border.
     */
    fun isNew(titleRes: Int, title: String?): Boolean = when {
        titleRes != 0 -> titleRes in titles
        title == null || titles.isEmpty() -> false
        else -> bordered.any { it.title == title }
    }

    private fun resOf(titleRes: Int, title: String?): Int =
        if (titleRes != 0) titleRes else bordered.firstOrNull { it.title == title }?.titleRes ?: 0

    /** A bordered row is on screen: its day starts now, the first time (#1242). */
    fun sighted(context: Context, titleRes: Int, title: String?) {
        val key = keyOf[resOf(titleRes, title)] ?: return
        if (key in seenAt) return
        seenAt[key] = System.currentTimeMillis()
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putStringSet(KEY_SEEN, seenAt.mapTo(HashSet()) { (k, at) -> "$k\t$at" })
            .apply()
    }

    /** A bordered row was tapped: seen to, so its border goes (#1242). The bar still steps to it. */
    fun touched(context: Context, titleRes: Int, title: String?) {
        val res = resOf(titleRes, title)
        if (res == 0 || res !in titles) return
        val key = keyOf[res]
        titles = titles - res
        bordered = bordered.filter { it.titleRes != res }
        if (key == null) return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val fresh = prefs.getStringSet(KEY_FRESH, null).orEmpty()
        // Kept for the bar while it is up; gone for good once both are done with it.
        if (entries.none { it.titleRes == res }) prefs.edit().putStringSet(KEY_FRESH, fresh - key).apply()
        seenAt[key] = 0L
        prefs.edit().putStringSet(KEY_SEEN, seenAt.mapTo(HashSet()) { (k, at) -> "$k\t$at" }).apply()
    }

    /**
     * Moves the bar to [index] and hands back the entry to open there.
     * [forward] is the way the user is going; [skip] marks a step the walk
     * took by itself past a hidden row.
     */
    fun step(index: Int, forward: Boolean = true, skip: Boolean = false): SettingsSearchEntry? {
        val entry = entries.getOrNull(index) ?: return null
        skippedInARow = if (skip) skippedInARow + 1 else 0
        this.forward = forward
        at = index
        skipAskedAt = -1
        hiddenHere = 0
        return entry
    }

    /**
     * Whether the new row [entry] has been on screen, or been tapped, since
     * the update: the record its border's day is kept by (#1242). The list of
     * them all (#1673) ticks those.
     */
    fun seen(entry: SettingsSearchEntry): Boolean = keyOf[entry.titleRes]?.let { it in seenAt } == true

    /**
     * The bar is put away until the next update. The borders stay (#1242),
     * each until its row is tapped or has been on screen a day.
     */
    fun dismiss(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_BAR, false).apply()
        show(bar = emptyList(), borders = bordered)
    }

    /**
     * The bar and every gold border go at once (#1242), for an update whose
     * new rows the user does not mean to look through. Until the next update;
     * About › New settings still brings them back.
     */
    fun clearAll(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_BAR, false)
            .putStringSet(KEY_FRESH, emptySet())
            .putStringSet(KEY_SEEN, emptySet())
            .apply()
        seenAt.clear()
        show(bar = emptyList(), borders = emptyList())
    }

    /** About's way back in: the latest update's rows, bar and borders again, from the first, each with a fresh day. */
    fun replay(context: Context) {
        seenAt.clear()
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putStringSet(KEY_FRESH, lastKeys)
            .putBoolean(KEY_BAR, true)
            .putStringSet(KEY_SEEN, emptySet())
            .apply()
        show(bar = lastAdded, borders = lastAdded)
    }

    private fun show(bar: List<SettingsSearchEntry>, borders: List<SettingsSearchEntry>) {
        entries = bar
        bordered = borders
        titles = borders.mapTo(HashSet()) { it.titleRes }
        at = -1
    }
}

/** The border a new row wears. Gold, not the theme's: it has to read as "new" on every scheme. */
internal val NewSettingGold = Color(0xFFD4A62A)

/**
 * The bar at the bottom of every settings screen while an update's new rows
 * are unseen: how many there are, the way to the previous and next one, and
 * a close button that puts the borders away. [onOpen] arms the row's flash
 * and opens its screen.
 *
 * The open row's name and the screen it is on get the bar's whole width and
 * wrap rather than cut off: a name ending in "…" beside "3 of 7" said nothing
 * about which setting it was or where to look. The steps sit on a row of
 * their own under them for the same reason.
 *
 * A long press on it, or its list button, opens every new setting in one
 * list ([NewSettingsListSheet], #1673).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun NewSettingsBar(onOpen: (SettingsSearchEntry) -> Unit, modifier: Modifier = Modifier) {
    val entries = NewSettings.entries
    if (entries.isEmpty()) return
    val context = LocalContext.current
    val at = NewSettings.at
    val go = { index: Int, forward: Boolean -> NewSettings.step(index, forward)?.let(onOpen) }
    val open = entries.getOrNull(at)
    var listOpen by remember { mutableStateOf(false) }
    if (listOpen) NewSettingsListSheet(onOpen = onOpen, onDismiss = { listOpen = false })
    // The page opened found its row hidden by a setting that is off, and the
    // walk is set to pass over those: on to the next, the same way.
    val skipAsked = NewSettings.skipAsked
    LaunchedEffect(skipAsked) {
        if (skipAsked == 0) return@LaunchedEffect
        val from = NewSettings.at
        val size = NewSettings.entries.size
        if (from < 0 || size == 0) return@LaunchedEffect
        val forward = NewSettings.forward
        val next = if (forward) (from + 1) % size else (from - 1 + size) % size
        NewSettings.step(next, forward, skip = true)?.let(onOpen)
    }
    DisposableEffect(Unit) { onDispose { NewSettings.barHeight = 0 } }
    // Standing on a docked foot, which has already cleared the system bar.
    val onFoot = NewSettings.footHeight > 0
    // Typing into a field on the page, such as Key press › Currency keys:
    // the window ends at the keyboard, the field is scrolled to just above
    // it, and the bar sat on top of the field (#1112). It steps aside until
    // the keyboard goes. The keyboard test's field is a docked foot, which
    // the bar stands on instead.
    val typing = !onFoot && keyboardUpOverPage()
    Surface(
        modifier = modifier
            .onSizeChanged { NewSettings.barHeight = it.height }
            .standsOnFoot(away = typing)
            .then(if (onFoot) Modifier else Modifier.navigationBarsPadding())
            .padding(16.dp)
            .widthIn(max = 480.dp),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        tonalElevation = 3.dp,
        shadowElevation = 6.dp,
    ) {
        Column(Modifier.animateContentSize()) {
            Row(verticalAlignment = Alignment.Top) {
                Column(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(topStart = 24.dp, bottomEnd = 16.dp))
                        .combinedClickable(
                            onLongClickLabel = stringResource(R.string.shell_new_settings_list_desc),
                            onLongClick = { listOpen = true },
                        ) { go(at.coerceAtLeast(0), true) }
                        .padding(start = 20.dp, top = 14.dp, end = 4.dp, bottom = 4.dp),
                ) {
                    Text(
                        if (open == null) {
                            pluralStringResource(R.plurals.shell_new_settings_count, entries.size, entries.size)
                        } else {
                            stringResource(R.string.shell_new_settings_step, at + 1, entries.size)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = NewSettingGold,
                    )
                    Text(
                        open?.title ?: stringResource(R.string.shell_new_settings_hint),
                        style = if (open == null) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.titleSmall,
                        color = if (open == null) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (open != null && open.titleRes != 0 && open.titleRes == NewSettings.hiddenHere) {
                        Text(
                            stringResource(R.string.shell_new_settings_hidden),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (open != null && open.screenPath.isNotEmpty()) {
                        Text(
                            stringResource(R.string.shell_new_settings_where, open.screen),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                IconButton(onClick = { listOpen = true }, modifier = Modifier.padding(top = 4.dp)) {
                    Icon(
                        Icons.Outlined.FormatListBulleted,
                        contentDescription = stringResource(R.string.shell_new_settings_list_desc),
                    )
                }
                IconButton(onClick = { NewSettings.dismiss(context) }, modifier = Modifier.padding(top = 4.dp, end = 4.dp)) {
                    Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.shell_new_settings_dismiss_desc))
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = 8.dp, end = 8.dp, bottom = 4.dp),
            ) {
                if (open == null) {
                    // Closing the bar keeps the borders; this takes both (#1242).
                    TextButton(onClick = { NewSettings.clearAll(context) }) {
                        Text(stringResource(R.string.shell_new_settings_clear))
                    }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = { go(0, true) }) { Text(stringResource(R.string.shell_new_settings_show)) }
                } else {
                    TextButton(
                        onClick = { go(if (at <= 0) entries.lastIndex else at - 1, false) },
                    ) {
                        Icon(Icons.Outlined.ChevronLeft, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.shell_new_settings_previous))
                    }
                    Spacer(Modifier.weight(1f))
                    TextButton(
                        onClick = { go(if (at >= entries.lastIndex) 0 else at + 1, true) },
                    ) {
                        Text(stringResource(CommonR.string.common_next))
                        Spacer(Modifier.width(4.dp))
                        Icon(Icons.Outlined.ChevronRight, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

/**
 * Lifts the bar onto [NewSettings.footHeight], read in layout so a keyboard
 * sliding up under the foot moves the bar without recomposing it. Where that
 * would leave the page less room than the bar itself takes (a phone on its
 * side with the keyboard up), the bar steps out of the way until the foot goes;
 * so it does while [away].
 */
private fun Modifier.standsOnFoot(away: Boolean = false): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val foot = NewSettings.footHeight
    val crowded = away || (foot > 0 && constraints.hasBoundedHeight && constraints.maxHeight - foot < placeable.height * 2)
    layout(placeable.width, if (crowded) 0 else placeable.height) {
        if (!crowded) placeable.place(0, -foot)
    }
}

/**
 * Whether a keyboard is up over the settings page, by Compose's insets and the
 * window's own both: Compose's flag alone has been seen to stay up after the
 * keyboard went (#1304), which would have kept the bar away for good.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun keyboardUpOverPage(): Boolean {
    if (!WindowInsets.isImeVisible) return false
    val window = ViewCompat.getRootWindowInsets(LocalView.current) ?: return true
    return window.isVisible(WindowInsetsCompat.Type.ime())
}

/**
 * What a screen docks at its foot, measured for the new settings bar to stand
 * on ([NewSettings.footHeight]).
 */
@Composable
internal fun ScreenFoot(content: @Composable () -> Unit) {
    val screen = remember { Any() }
    DisposableEffect(screen) { onDispose { NewSettings.dropFoot(screen) } }
    Box(Modifier.onSizeChanged { NewSettings.reportFoot(screen, it.height) }) { content() }
}

/**
 * A new row that another setting is hiding, drawn anyway while the walk points
 * at it: the Arrow keys row's own keys while the Arrow keys row is off.
 * Opening its screen and showing nothing said nothing about what was new.
 *
 * A hidden row is not composed, so nothing knows its name. While the walk has
 * a row to find, each hidden row of the group is composed once more without
 * being measured or drawn, under [LocalHighlightProbe], only to hear whether
 * it is the one. That one is then drawn in its place, greyed and closed to
 * touch ([LocalRowPeeked]), for as long as the screen lives or until its own
 * setting shows it.
 */
@Composable
internal fun peekHiddenRows(entries: List<SettingsGroupScope.Entry>): List<SettingsGroupScope.Entry> {
    val peeked = remember { mutableStateListOf<Int>() }
    val probing = SettingsHighlight.centre && SettingsHighlight.target != 0
    if (!probing && peeked.isEmpty()) return entries
    // Only rows a setting hides: one this build or phone cannot have is not
    // safe to compose even to ask its name (#1608).
    val hidden = entries.indices.filter { i ->
        entries[i].let { it.conditional && !it.visible && it.waitsOnSetting }
    }
    // Shown by its own setting now: an ordinary row again.
    SideEffect { peeked.removeAll { it !in hidden } }
    if (probing) {
        val target = SettingsHighlight.target
        Layout(
            content = {
                for (i in hidden) {
                    if (i in peeked) continue
                    key(i) {
                        CompositionLocalProvider(
                            LocalHighlightProbe provides {
                                // Stepped over instead, when the walk is set to (#970).
                                if (!NewSettings.hiddenFound(target)) {
                                    if (i !in peeked) peeked += i
                                    NewSettings.hiddenHere = target
                                }
                            },
                            content = entries[i].content,
                        )
                    }
                }
            },
        ) { _, _ -> layout(0, 0) {} }
    }
    if (peeked.isEmpty()) return entries
    return entries.mapIndexed { i, entry ->
        if (i !in peeked || entry.visible) return@mapIndexed entry
        SettingsGroupScope.Entry(
            visible = true,
            conditional = true,
            key = entry.key,
            level = entry.level,
            weight = entry.weight,
        ) {
            CompositionLocalProvider(LocalRowPeeked provides true, entry.content)
        }
    }
}
