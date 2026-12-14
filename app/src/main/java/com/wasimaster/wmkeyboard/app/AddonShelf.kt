package com.wasimaster.wmkeyboard.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wasimaster.wmkeyboard.BuildConfig
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.core.addons.AddonDownloadManager
import com.wasimaster.wmkeyboard.core.addons.AddonEntry
import com.wasimaster.wmkeyboard.core.addons.AddonReconciler
import com.wasimaster.wmkeyboard.core.addons.AddonRepoInfo
import com.wasimaster.wmkeyboard.core.addons.AddonStore
import com.wasimaster.wmkeyboard.core.addons.AddonType
import com.wasimaster.wmkeyboard.core.addons.Semver
import com.wasimaster.wmkeyboard.core.netlog.OfflineBuild
import com.wasimaster.wmkeyboard.core.ui.pluralStringResource
import com.wasimaster.wmkeyboard.core.ui.stringResource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The add-on store's entries of one kind, on the settings page that owns the
 * kind (#1859): themes on Themes, key sounds among the key sounds, emoji fonts
 * under the emoji font. The Add-ons page is still where repositories are added
 * and removed, and where everything else about an add-on is.
 *
 * A shelf lists what is not installed yet. What is installed is in the page's
 * own list, so showing it here too would be the same thing twice.
 */
@Immutable
internal class ShelfAddon(
    val manifestUrl: String,
    val repo: AddonRepoInfo,
    val entry: AddonEntry,
    /** Everything its repository lists, for the add-ons this one asks for. */
    val all: List<AddonEntry>,
) {
    val key: String get() = entry.key(repo.id)
}

/** Why a shelf holds what it holds. */
internal enum class ShelfState {
    /** The lists are being read or fetched, so an empty shelf is not the answer yet. */
    LOADING,
    READY,

    /** No repository's list is on the phone: none could be fetched, or none may be unasked. */
    NOT_FETCHED,

    /** The user removed every repository, or this build has none. */
    NO_REPOSITORIES,
}

/** What [rememberAddonShelf] found, and how to look again. */
@Stable
internal class AddonShelf(
    val addons: List<ShelfAddon>,
    val state: ShelfState,
    /** Fetches every repository's list now, whatever the settings say about doing it unasked. */
    val fetch: () -> Unit,
)

/** How old a repository's list may be before one of these pages fetches it again. */
private const val SHELF_STALE_MS = 6L * 60 * 60 * 1000

/**
 * The add-ons of [types] in every repository of the user's.
 *
 * Fetched under the Add-ons page's own switches ([addonListsMayRefresh]), and
 * only when the copy on the phone is some hours old: these pages are opened for
 * other reasons too, and a request to every repository each time would be a lot
 * of asking for a list that changes every few days.
 *
 * Nothing on the offline build, which has no repositories to read.
 */
@Composable
internal fun rememberAddonShelf(types: Set<AddonType>): AddonShelf {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember { AddonStore.get(context) }
    val revision by store.revision.collectAsStateWithLifecycle()
    var listed by remember { mutableStateOf<List<ShelfAddon>>(emptyList()) }
    var haveLists by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(!OfflineBuild.isThisBuild) }
    // What was installed when the page opened. One installed while the page is
    // up stays where it is with its tick, rather than going from under the
    // finger that pressed Install.
    var installedBefore by remember { mutableStateOf<Set<String>>(emptySet()) }

    suspend fun read() {
        val repos = withContext(Dispatchers.IO) {
            store.repos().mapNotNull { ref ->
                val manifest = AddonDownloadManager.cachedManifest(ref) ?: return@mapNotNull null
                AddonDownloadManager.refresh(store, manifest.repo.id, manifest)
                ref.manifestUrl to manifest
            }
        }
        haveLists = repos.isNotEmpty()
        listed = repos.flatMap { (url, manifest) ->
            manifest.addons
                .filter { it.type in types && (it.minAppVersion ?: 0) <= BuildConfig.VERSION_CODE }
                .map { ShelfAddon(url, manifest.repo, it, manifest.addons) }
        }
    }

    suspend fun fetchOlderThan(age: Long) {
        val now = System.currentTimeMillis()
        val due = store.repos().filter { now - it.fetchedAt >= age }
        if (due.isEmpty()) return
        withContext(Dispatchers.IO) {
            for (ref in due) AddonDownloadManager.fetchManifest(store, ref, context.cacheDir)
        }
        read()
    }

    LaunchedEffect(types) {
        if (OfflineBuild.isThisBuild) return@LaunchedEffect
        withContext(Dispatchers.IO) {
            store.seedIfNeeded()
            // Anything deleted from its own page since stops counting as installed.
            AddonReconciler.reconcile(context, store)
        }
        installedBefore = store.installed().keys.toSet()
        read()
        if (addonListsMayRefresh(context, store)) fetchOlderThan(SHELF_STALE_MS)
        loading = false
    }

    val shown = remember(listed, installedBefore, revision) {
        val installed = store.installed()
        listed.filterNot { addon ->
            addon.entry.installables.all { build ->
                val key = build.key(addon.repo.id)
                val record = installed[key]
                record != null && key in installedBefore && !Semver.isNewer(build.version, record.version)
            }
        }
    }
    val hasRepos = remember(revision) { !OfflineBuild.isThisBuild && store.repos().isNotEmpty() }
    return AddonShelf(
        addons = shown,
        state = when {
            loading -> ShelfState.LOADING
            !hasRepos -> ShelfState.NO_REPOSITORIES
            haveLists -> ShelfState.READY
            else -> ShelfState.NOT_FETCHED
        },
        fetch = {
            if (!loading) {
                loading = true
                scope.launch {
                    fetchOlderThan(0)
                    loading = false
                }
            }
        },
    )
}

/**
 * Installs what a shelf's button asks for, with the questions the store's own
 * pages ask: what else it uses, then whether to switch to it.
 *
 * One for a whole shelf. Each card having its own would put a settings
 * collector and a permission launcher behind every one of them.
 */
@Composable
internal fun rememberShelfInstaller(): (ShelfAddon) -> Unit {
    val context = LocalContext.current
    val store = remember { AddonStore.get(context) }
    var asked by remember { mutableStateOf<ShelfAddon?>(null) }
    // Counted, so pressing Install again on one that failed is a new request.
    var request by remember { mutableIntStateOf(0) }
    asked?.let { addon ->
        key(addon.key) {
            RequiresAwareInstall(store, addon.manifestUrl, addon.repo, addon.all) { install, _ ->
                LaunchedEffect(request) { install(addon.entry) }
            }
        }
    }
    AddonApplyPrompt()
    return { addon ->
        asked = addon
        request++
    }
}

/** Cards shown before Show all: three rows of two. */
private const val SHELF_FIRST_CARDS = 6

/**
 * A shelf as the store's own cards, two to a row: themes and emoji fonts, which
 * are chosen by how they look. A card's picture is only fetched once the card
 * has been on the screen, since these sit at the foot of pages that are often
 * opened for something further up.
 */
@Composable
internal fun AddonShelfCards(
    shelf: AddonShelf,
    modifier: Modifier = Modifier,
    onInstall: (ShelfAddon) -> Unit,
    onOpen: (ShelfAddon) -> Unit,
) {
    var all by rememberSaveable { mutableStateOf(false) }
    val shown = if (all) shelf.addons else shelf.addons.take(SHELF_FIRST_CARDS)
    Column(modifier = modifier) {
        for (row in shown.chunked(2)) key(row.first().key) {
            var seen by remember { mutableStateOf(false) }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned { coords ->
                        if (!seen && coords.boundsInWindow().height > 0f) seen = true
                    },
            ) {
                for (addon in row) {
                    Box(modifier = Modifier.weight(1f)) {
                        AddonCard(
                            addon.entry,
                            addon.repo,
                            addon.manifestUrl,
                            loadPreview = seen,
                            onInstall = { onInstall(addon) },
                        ) { onOpen(addon) }
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        ShelfFooter(shelf, hidden = shelf.addons.size - shown.size) { all = true }
    }
}

/** Under a shelf: the rest of it, or what to say while there is nothing on it. */
@Composable
internal fun ShelfFooter(shelf: AddonShelf, hidden: Int, onShowAll: () -> Unit) {
    if (hidden > 0) {
        TextButton(onClick = onShowAll, modifier = Modifier.padding(horizontal = 8.dp)) {
            Text(pluralStringResource(R.plurals.addon_shelf_show_more_action, hidden, hidden))
        }
        return
    }
    if (shelf.addons.isNotEmpty()) return
    when (shelf.state) {
        ShelfState.LOADING -> CaptionText(stringResource(R.string.addon_shelf_loading_progress))
        ShelfState.READY -> CaptionText(stringResource(R.string.addon_shelf_empty))
        ShelfState.NOT_FETCHED -> {
            CaptionText(stringResource(R.string.addon_shelf_not_loaded))
            TextButton(onClick = shelf.fetch, modifier = Modifier.padding(horizontal = 8.dp)) {
                Text(stringResource(R.string.addon_shelf_load_action))
            }
        }
        // The row under the shelf opens the page where one is added.
        ShelfState.NO_REPOSITORIES -> Unit
    }
}
