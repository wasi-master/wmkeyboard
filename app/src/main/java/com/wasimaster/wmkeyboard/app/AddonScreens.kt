package com.wasimaster.wmkeyboard.app

import com.wasimaster.wmkeyboard.core.netlog.OfflineBuild
import android.content.Context
import android.content.Intent
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.AutoStories
import com.wasimaster.wmkeyboard.core.icons.symbols.automirrored.outlined.MenuBook
import com.wasimaster.wmkeyboard.core.icons.symbols.automirrored.outlined.OpenInNew
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Bolt
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Category
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Check
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.CheckCircle
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Code
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Delete
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Refresh
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Description
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Download
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Extension
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Gavel
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.GraphicEq
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.LibraryMusic
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Link
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Keyboard
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Mood
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.MoreVert
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Palette
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Public
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.PlayArrow
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Save
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.TextFields
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Translate
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Dimension
import com.wasimaster.wmkeyboard.BuildConfig
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.core.ui.pluralStringResource
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.common.R as CommonR
import com.wasimaster.wmkeyboard.core.addons.AddonApply
import com.wasimaster.wmkeyboard.core.addons.AddonDownloadManager
import com.wasimaster.wmkeyboard.core.addons.AddonEntry
import com.wasimaster.wmkeyboard.core.addons.AddonLocales
import com.wasimaster.wmkeyboard.core.addons.AddonLocalization
import com.wasimaster.wmkeyboard.core.addons.AddonPreviewContent
import com.wasimaster.wmkeyboard.core.addons.AddonPreviewReader
import com.wasimaster.wmkeyboard.core.addons.AddonReconciler
import com.wasimaster.wmkeyboard.core.addons.AddonRepoCodec
import com.wasimaster.wmkeyboard.core.addons.AddonRepoInfo
import com.wasimaster.wmkeyboard.core.addons.AddonRepoManifest
import com.wasimaster.wmkeyboard.core.addons.AddonRepoRef
import com.wasimaster.wmkeyboard.core.addons.AddonStore
import com.wasimaster.wmkeyboard.core.addons.AddonType
import com.wasimaster.wmkeyboard.core.addons.InstalledAddon
import com.wasimaster.wmkeyboard.core.addons.Semver
import com.wasimaster.wmkeyboard.core.addons.findVariant
import com.wasimaster.wmkeyboard.core.icons.symbols.automirrored.outlined.KeyboardArrowRight
import com.wasimaster.wmkeyboard.core.addons.resolve
import com.wasimaster.wmkeyboard.core.endpoints.ServiceRepo
import com.wasimaster.wmkeyboard.core.icons.SymbolIcons
import com.wasimaster.wmkeyboard.core.plugins.PluginStore
import com.wasimaster.wmkeyboard.core.settings.DeviceNetworkState
import com.wasimaster.wmkeyboard.core.settings.SettingsRepository
import com.wasimaster.wmkeyboard.core.settings.stopsBackgroundWork
import com.wasimaster.wmkeyboard.core.script.LanguageRegistry
import com.wasimaster.wmkeyboard.ime.R as ImeR
import com.wasimaster.wmkeyboard.ime.ui.rememberMediaImageLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.wasimaster.wmkeyboard.core.ui.ScrollRail
import com.wasimaster.wmkeyboard.core.ui.rememberScrollRailState

/**
 * The addon store: repositories the user added, what each one offers, and what
 * is installed from them.
 *
 * Three screens — the repository list, one repository's catalogue, and a single
 * addon's detail page. The detail route is keyed by the repository's *URL*
 * rather than its position in the list, because a `wmkeyboard://` deep link
 * carries a URL and has no idea what order anyone's repositories are in.
 */

// ---- routes ----------------------------------------------------------

/**
 * `addon_repo/{repoUrl}` with the URL percent-encoded into the path. [type]
 * pre-selects one of the catalogue's filter chips, which is how a "Download
 * more themes" row on a settings screen arrives showing only themes.
 */
internal fun addonRepoRoute(manifestUrl: String, type: AddonType? = null): String =
    "addon_repo/${java.net.URLEncoder.encode(manifestUrl, "UTF-8")}" +
        (type?.let { "?type=${it.name}" }.orEmpty())

/** The Addons screen with the add-repository dialog pre-filled from a link. */
internal fun addonsAddRoute(manifestUrl: String): String =
    "addons?add=${java.net.URLEncoder.encode(manifestUrl, "UTF-8")}"

/**
 * The Addons screen looking for one kind of addon: the repository list, with
 * the type carried through to whichever catalogue the user opens.
 */
internal fun addonsTypeRoute(type: AddonType): String = "addons?type=${type.name}"

/** An [AddonType] back from a route argument; null for a missing or stale name. */
internal fun addonTypeArg(name: String?): AddonType? =
    name?.takeIf { it.isNotEmpty() }?.let { value -> AddonType.entries.firstOrNull { it.name == value } }

/** `addon/{repoUrl}/{addonId}`, both segments percent-encoded. */
internal fun addonDetailRoute(manifestUrl: String, addonId: String): String =
    "addon/${java.net.URLEncoder.encode(manifestUrl, "UTF-8")}/" +
        java.net.URLEncoder.encode(addonId, "UTF-8")

internal fun decodeRouteArg(value: String?): String =
    runCatching { java.net.URLDecoder.decode(value.orEmpty(), "UTF-8") }.getOrDefault("")

/**
 * Stands in for the repository URL when an installed addon has none.
 *
 * Records written before the URL was stored don't have one, and neither does
 * one whose repository has been removed — or, as happened here, renamed, since
 * the id in the install key then matches no repository at all. The addon is
 * still installed and still has to be manageable, so the route carries this
 * instead and the page resolves the record by addon id. Not a valid URL by
 * construction: nothing will try to fetch it.
 */
private const val NO_REPO = "-"

// ---- per-type identity -----------------------------------------------

/**
 * Each addon type's glyph and colour.
 *
 * A catalogue is a wall of cards that all look alike, and "Icon pack" reads the
 * same as "Sticker pack" at a glance. A consistent glyph and hue per type makes
 * the wall scannable — and lets the filter chips, the cards and the detail page
 * agree on what a theme looks like.
 */
internal val AddonType.icon
    get() = when (this) {
        AddonType.Theme -> Icons.Outlined.Palette
        AddonType.Layout -> Icons.Outlined.Keyboard
        AddonType.Dictionary -> SymbolIcons.Dictionary
        AddonType.EmojiKeywords -> Icons.Outlined.Translate
        AddonType.Snippets -> Icons.Outlined.Description
        AddonType.Espanso -> Icons.Outlined.Bolt
        AddonType.Stickers -> SymbolIcons.Sticker
        AddonType.DynamicStickers -> SymbolIcons.AnimatedImages
        AddonType.IconPack -> Icons.Outlined.Category
        AddonType.Font -> Icons.Outlined.TextFields
        AddonType.EmojiFont -> Icons.Outlined.Mood
        AddonType.Sound -> Icons.Outlined.GraphicEq
        AddonType.SoundPack -> Icons.Outlined.LibraryMusic
        AddonType.Plugin -> Icons.Outlined.Code
        AddonType.Vocabulary -> Icons.Outlined.AutoStories
        AddonType.Unknown -> Icons.Outlined.Extension
    }

/**
 * The type's hue, before it is adapted to the theme.
 *
 * Fixed rather than derived from the Material scheme: the point is that the
 * types are told apart from each other, which a single accent hue can't do.
 * [tintFor] is what makes each one legible in the current theme.
 */
private val AddonType.seed: Color
    get() = when (this) {
        AddonType.Theme -> Color(0xFF7E57C2)
        AddonType.Layout -> Color(0xFF3B82F6)
        AddonType.Dictionary -> Color(0xFF14B8A6)
        AddonType.EmojiKeywords -> Color(0xFF0EA5E9)
        AddonType.Snippets, AddonType.Espanso -> Color(0xFFF59E0B)
        AddonType.Stickers -> Color(0xFFEC4899)
        // Sticker pink's neighbour, for the same reason Sound's and Sound
        // pack's are neighbours: two kinds of sticker, told apart at a glance.
        AddonType.DynamicStickers -> Color(0xFFD946EF)
        AddonType.IconPack -> Color(0xFF22A559)
        AddonType.Font -> Color(0xFF6366F1)
        AddonType.EmojiFont -> Color(0xFFEAB308)
        AddonType.Sound -> Color(0xFFEF4444)
        // A near neighbour of Sound's red rather than a new hue: the two
        // are the same choice made at two sizes, and the cards should read
        // as siblings.
        AddonType.SoundPack -> Color(0xFFF97316)
        AddonType.Plugin -> Color(0xFF06B6D4)
        AddonType.Vocabulary -> Color(0xFF8E24AA)
        AddonType.Unknown -> Color(0xFF6B7280)
    }

/**
 * An addon's own page, as flights name it. Distinct per addon, so a card in a
 * catalogue and a row in the installed list each fly into the right one.
 */
internal fun addonFlightRoute(manifestUrl: String, addonId: String): String =
    "addon-page/$manifestUrl/$addonId"

/** Version, size and author on one line — the same line on card and page. */
internal fun addonMetaLine(version: String, sizeBytes: Long?, author: String): String = buildString {
    // A content hash (a Clink repository's only version) means nothing to read.
    if (version.isNotBlank() && !Semver.isContentVersion(version)) append("v$version")
    sizeBytes?.let {
        if (isNotEmpty()) append(" \u00b7 ")
        append(formatBytes(it))
    }
    if (author.isNotBlank()) {
        if (isNotEmpty()) append(" \u00b7 ")
        append(author)
    }
}

/**
 * What an addon's page is headed with: its type, drawn in the type's own
 * colour. Read from the cached manifest, or — for something installed from a
 * repository that has since gone away — from the install record.
 */
internal data class AddonHeading(
    @StringRes val titleRes: Int,
    val icon: ImageVector,
    val accent: Color,
)

/**
 * A repository's own page, as flights name it, and what that page is headed
 * with — the repository's name over its author, rather than "Browse addons",
 * which named the act instead of the place.
 */
internal fun addonRepoFlightRoute(manifestUrl: String): String = "addon-repo-page/$manifestUrl"

internal data class RepoHeading(val name: String, val author: String)

@Composable
internal fun rememberRepoHeading(manifestUrl: String): RepoHeading {
    val context = LocalContext.current
    val store = remember { AddonStore.get(context) }
    val revision by store.revision.collectAsStateWithLifecycle()
    val fallbackName = stringResource(R.string.addon_repo_title_fallback)
    return remember(revision, manifestUrl, fallbackName) {
        val repo = store.repo(manifestUrl)
            ?.let { AddonDownloadManager.cachedManifest(store, it) }
            ?.repo
        RepoHeading(
            name = repo?.name?.ifBlank { null } ?: fallbackName,
            author = repo?.author.orEmpty(),
        )
    }
}

@Composable
internal fun rememberAddonHeading(manifestUrl: String, addonId: String): AddonHeading {
    val context = LocalContext.current
    val store = remember { AddonStore.get(context) }
    val revision by store.revision.collectAsStateWithLifecycle()
    val type = remember(revision, manifestUrl, addonId) {
        store.repo(manifestUrl)
            ?.let { AddonDownloadManager.cachedManifest(store, it) }
            ?.addons?.findVariant(addonId)?.type
            ?: store.installedFor(manifestUrl, addonId)?.second?.type
            ?: AddonType.Unknown
    }
    return AddonHeading(type.singularLabelRes, type.icon, tintFor(type))
}

/**
 * The type's hue pulled toward legibility on the current surface: darkened on a
 * light theme, lifted on a dark one. Amber on white and indigo on near-black are
 * both unreadable untreated.
 */
@Composable
internal fun tintFor(type: AddonType): Color {
    val dark = MaterialTheme.colorScheme.surface.luminanceIsDark()
    return remember(type, dark) {
        if (dark) lerp(type.seed, Color.White, 0.28f) else lerp(type.seed, Color.Black, 0.3f)
    }
}

private fun Color.luminanceIsDark(): Boolean =
    (0.299f * red + 0.587f * green + 0.114f * blue) < 0.5f

// ---- the way in from a settings screen -------------------------------

/**
 * The "Download more …" row a settings screen carries.
 *
 * The addon store already knows which settings screen owns each type (see
 * [AddonType.settingsRoute]); this is the same link the other way round, so
 * that someone looking at their themes, icon packs or emoji fonts can get to
 * more of them without first having to know the store exists. It opens the
 * store already filtered to the one type, because a catalogue of everything is
 * not an answer to "more themes".
 *
 * Drawn in the type's own glyph and colour, the same pair the catalogue's cards
 * and filter chips use, so the row reads as a door into the store rather than
 * as one more setting.
 */
@Composable
internal fun AddonStoreRow(type: AddonType, onNavigate: (String) -> Unit, subtitle: String? = null) {
    val label = stringResource(type.labelRes)
    WmRow(
        title = stringResource(R.string.addon_get_more_title),
        subtitle = subtitle ?: stringResource(R.string.addon_get_more_subtitle, label),
        icon = type.icon,
        accent = tintFor(type),
        trailing = {
            Icon(
                Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        onClick = takeOffClick { onNavigate(addonsTypeRoute(type)) },
    )
}

/**
 * The community repository's [type]s, the ones other people made and shared
 * from their phones. Opens its catalogue filtered to [type]; when the user has
 * removed the repository, the add dialog pre-filled with it instead, so the row
 * is never a dead end and never adds anything on its own.
 */
@Composable
internal fun CommunityAddonsRow(type: AddonType, onNavigate: (String) -> Unit) {
    val context = LocalContext.current
    val (title, subtitle) = when (type) {
        AddonType.Layout -> R.string.layout_community_title to R.string.layout_community_subtitle
        else -> R.string.theme_community_title to R.string.theme_community_subtitle
    }
    WmRow(
        title = stringResource(title),
        subtitle = stringResource(subtitle),
        icon = Icons.Outlined.Public,
        accent = tintFor(type),
        trailing = {
            Icon(
                Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        onClick = takeOffClick {
            val url = AddonRepoCodec.resolveManifestUrl(AddonStore.COMMUNITY_SEED) ?: return@takeOffClick
            val added = AddonStore.get(context).repo(url) != null
            onNavigate(if (added) addonRepoRoute(url, type) else addonsAddRoute(url))
        },
    )
}

/**
 * Whether the repositories' lists may be fetched without being asked for: the
 * add-on screen's own two switches, then data saving.
 *
 * Data saving is the third gate, and the same kind of thing: the store keeps
 * its own switch for people who never open the data-saver screen, and either
 * one holding is enough to skip the visit's fetch. Read off the repository
 * rather than passed in, since the add-on screen is reached from a deep link as
 * well as from settings and has no settings object.
 */
internal suspend fun addonListsMayRefresh(context: Context, store: AddonStore): Boolean {
    if (!store.autoRefresh()) return false
    val metered = isMeteredNow(context)
    if (store.refreshUnmeteredOnly() && metered) return false
    val dataSaver = SettingsRepository(context).settings.first().dataSaver
    return !(dataSaver.appliesTo(DeviceNetworkState(metered = metered)) && dataSaver.addonRefresh.stopsBackgroundWork)
}

/** [AddonStoreRow] as a group of its own, for a screen that has nowhere to put it. */
@Composable
internal fun AddonStoreGroup(type: AddonType, onNavigate: (String) -> Unit) {
    // The stores are catalogues on the web, so the offline build has none to open.
    if (!OfflineBuild.isThisBuild) SettingsGroup { item { AddonStoreRow(type, onNavigate) } }
}

/** [ReturnAnchor] key for the Addons screen — its repositories and its installs. */
private const val ADDONS_ANCHOR = "addons"

/**
 * [ReturnAnchor] key for one repository's catalogue.
 *
 * Per repository, not one for the store: two catalogues can be open on the back
 * stack at once, and an id from one of them means nothing in the other.
 */
private fun repoAnchorKey(manifestUrl: String) = "addon-repo:$manifestUrl"

// ---- repository list -------------------------------------------------

/**
 * [prefillUrl] comes from a `wmkeyboard://repo?url=…` link: it opens the add
 * dialog with the address filled in, so the user still sees what they are
 * trusting and still has to confirm.
 *
 * [typeFilter] comes from an [AddonStoreRow]: the user asked for one kind of
 * addon, so the installed list narrows to it and it travels on into whichever
 * repository they open.
 */
@Composable
internal fun AddonsScreen(
    prefillUrl: String = "",
    typeFilter: AddonType? = null,
    /** For the F-Droid build's repository server fields; the list works without them. */
    repository: SettingsRepository? = null,
    settings: LiveSettings? = null,
    onNavigate: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember { AddonStore.get(context) }
    val revision by store.revision.collectAsStateWithLifecycle()
    val repos = remember(revision) { store.repos() }
    val autoRefresh = remember(revision) { store.autoRefresh() }
    val refreshUnmeteredOnly = remember(revision) { store.refreshUnmeteredOnly() }
    val installed = remember(revision, typeFilter) {
        // Matched on the category rather than the type: an Espanso pack is a
        // pack of snippets to a user, and browsing is the place that has to
        // agree with them. See AddonType.storeCategory.
        store.installed().filter { (_, record) ->
            typeFilter == null || record.type.storeCategory == typeFilter
        }
    }

    // Saveable, not remember: the `add` argument stays on this back-stack
    // entry after the dialog is answered, so a plain remember re-seeded it to
    // open every time the entry was composed again — coming Back from the
    // repository it led to, and during that screen's transitions, where the
    // dialog's own window flashed over the page in front.
    var showAdd by rememberSaveable { mutableStateOf(prefillUrl.isNotBlank()) }
    var refreshing by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    // The row this screen was last left from, so coming back from a repository
    // or an addon lands on it. A repository is named by its manifest URL and an
    // installed addon by its "repoId/addonId" key, so one anchor serves both
    // lists without them ever being able to answer for each other.
    val returnTo = remember { ReturnAnchor.take(ADDONS_ANCHOR) }

    // Seed the sample repository the first time this screen is opened rather
    // than at startup: it costs nothing until someone actually looks for
    // addons, and it keeps the seeding decision next to the UI that explains it.
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            store.seedIfNeeded()
            // Anything uninstalled from its own settings screen since the last
            // visit stops claiming to be installed here.
            AddonReconciler.reconcile(context, store)
        }
    }

    fun refreshAll() {
        if (refreshing) return
        refreshing = true
        scope.launch {
            withContext(Dispatchers.IO) {
                for (ref in store.repos()) {
                    AddonDownloadManager.fetchManifest(store, ref, context.cacheDir)
                }
            }
            refreshing = false
        }
    }

    // One fetch per visit, so a repository that published something new shows
    // it without anyone having to pull the list down. Both gates are the
    // user's; a pull ignores them, because making the gesture is the ask.
    LaunchedEffect(Unit) {
        if (addonListsMayRefresh(context, store)) refreshAll()
    }

    // Resolved here rather than in the coroutine below: a background lambda is
    // not a composable, so it cannot read a resource itself.
    val badUrlMessage = stringResource(
        R.string.addon_repo_add_invalid_url_error,
        AddonRepoCodec.MANIFEST_NAME,
    )
    val unreadableRepoMessage = stringResource(R.string.addon_repo_add_unreadable_error)

    if (showAdd) {
        AddRepositoryDialog(
            initialUrl = prefillUrl,
            onDismiss = { showAdd = false },
            onAdd = { pasted ->
                showAdd = false
                scope.launch {
                    val ref = store.addRepo(pasted)
                    if (ref == null) {
                        message = badUrlMessage
                        return@launch
                    }
                    val manifest = withContext(Dispatchers.IO) {
                        AddonDownloadManager.fetchManifest(store, ref, context.cacheDir)
                    }
                    if (manifest == null) {
                        store.removeRepo(ref.manifestUrl)
                        message = unreadableRepoMessage
                    } else {
                        onNavigate(addonRepoRoute(ref.manifestUrl))
                    }
                }
            },
        )
    }

    message?.let { text ->
        AlertDialog(
            onDismissRequest = { message = null },
            text = { Text(text) },
            confirmButton = {
                TextButton(onClick = { message = null }) {
                    Text(stringResource(CommonR.string.common_ok))
                }
            },
        )
    }

    AddonApplyPrompt()

    // Arrived from a settings screen asking for one kind of addon: that is a
    // state, said on a card, because everything below is narrowed by it and a
    // repository list that silently hides half of what it has is worse than
    // no filter at all. What a repository is rides on the list's heading.
    if (typeFilter != null) {
        StateBanner(
            stringResource(R.string.addon_repos_type_intro_body, stringResource(typeFilter.labelRes)),
        )
    }

    RegisterAddFab(stringResource(R.string.addon_repo_add_action)) { showAdd = true }
    // Pull the list down to fetch every repository again. `refreshAll` is a
    // no-op while one is running, so a second pull cannot start a second fetch.
    RegisterPullRefresh(refreshing, ::refreshAll)

    if (repos.isEmpty()) {
        CaptionText(stringResource(R.string.addon_repos_empty))
    }

    SettingsGroup(
        if (repos.isEmpty()) null else stringResource(R.string.addon_repos_section_title),
        info = stringResource(R.string.addon_repos_intro_body),
    ) {
        for (ref in repos) {
            item(key = ref.manifestUrl) {
                ScrollAnchor(ref.manifestUrl == returnTo) {
                    RepositoryRow(ref, store, typeFilter, onNavigate)
                }
            }
        }
    }

    // A link is the other way in, and it needs no repository at all: an
    // address shared from a browser or pasted here reaches the same importer
    // that a downloaded file does. See app/ImportFromLink.kt.
    LinkImportGroup(store)

    // Only worth showing once there is a repository to fetch from; with none,
    // the auto-fetch has nothing to do and the rows explain nothing.
    if (repos.isNotEmpty()) {
        RefreshSettingsGroup(store, autoRefresh, refreshUnmeteredOnly)
    }

    // Where the repositories offered on a fresh install are fetched from.
    if (repository != null && settings != null) {
        ServerFieldsGroup(
            repository,
            settings,
            repos = listOf(ServiceRepo.ADDONS, ServiceRepo.SOUNDS, ServiceRepo.COMMUNITY),
        )
    }

    if (installed.isNotEmpty()) {
        // A record stores the manifest it came from; ones written before that
        // field existed don't, so fall back to matching the repository by the
        // id embedded in the install key.
        val urlByRepoId = remember(repos) {
            repos.mapNotNull { ref ->
                AddonDownloadManager.cachedManifest(store, ref)?.repo?.id?.let { it to ref.manifestUrl }
            }.toMap()
        }
        SettingsGroup(stringResource(R.string.addon_installed_section_title)) {
            for ((key, record) in installed) {
                item(key = key) {
                    val url = record.manifestUrl
                        .ifBlank { urlByRepoId[key.substringBeforeLast('/')].orEmpty() }
                        .ifBlank { NO_REPO }
                    // The row's glyph and name are the addon's page, small:
                    // both fly into its heading and its title. The type is not
                    // tagged here — it is the heading's own word, and this row
                    // spends it inside a longer line.
                    val page = addonFlightRoute(url, key.substringAfterLast('/'))
                    ScrollAnchor(key == returnTo) {
                        WmRow(
                            title = record.name.ifBlank { key },
                            titleContent = {
                                Text(
                                    record.name.ifBlank { key },
                                    modifier = Modifier.wmSharedBounds(takeOffKey("name", page)),
                                )
                            },
                            // The type becomes the page's heading and the version
                            // its line of numbers, so they travel as their own
                            // words rather than inside one sentence.
                            supporting = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        stringResource(record.type.singularLabelRes),
                                        modifier = Modifier.wmSharedBounds(takeOffKey("title", page)),
                                    )
                                    // Two languages of one addon are two rows
                                    // with one name; this is what tells them apart.
                                    if (record.locale.isNotBlank()) {
                                        Text(" · ${localeLabel(record.locale)}", maxLines = 1)
                                    }
                                    if (record.version.isNotBlank() && !Semver.isContentVersion(record.version)) {
                                        Text(" · ")
                                        Text(
                                            addonMetaLine(record.version, null, ""),
                                            modifier = Modifier
                                                .wmSharedBounds(takeOffKey("meta", page)),
                                        )
                                    }
                                    if (record.repoName.isNotBlank()) {
                                        Text(" · ${record.repoName}", maxLines = 1)
                                    }
                                }
                            },
                            leading = {
                                Icon(
                                    record.type.icon,
                                    contentDescription = null,
                                    tint = tintFor(record.type),
                                    modifier = Modifier.wmSharedElement(takeOffKey("icon", page)),
                                )
                            },
                            onClick = takeOffClick {
                                ReturnAnchor.arm(ADDONS_ANCHOR, key)
                                onNavigate(addonDetailRoute(url, key.substringAfterLast('/')))
                            },
                        )
                    }
                }
            }
        }
    }

    Spacer(Modifier.height(16.dp))
}

/**
 * "Installed. Switch to it?" — asked once, after the install lands.
 *
 * Installing used to apply as it went, so browsing a repository and tapping the
 * download arrow on three themes left the user wearing the third one. The two
 * decisions are now separate (see [com.wasimaster.wmkeyboard.core.addons.AddonApply]),
 * and this is where the second one is put to them.
 *
 * Every addon screen shows it, because the install outlives the screen that
 * started it: the download arrow on a catalogue card keeps working while the
 * user walks to the addon's own page or back to the repository list. Only one
 * of these screens is ever composed at a time, so only one dialog appears.
 */
@Composable
internal fun AddonApplyPrompt() {
    val context = LocalContext.current
    val pending by AddonDownloadManager.pendingApply.collectAsStateWithLifecycle()
    val ask = pending ?: return

    AlertDialog(
        onDismissRequest = { AddonDownloadManager.clearPendingApply() },
        title = {
            // The kind's own name stands in when the addon states none. It is
            // read as a resource rather than lower-cased: a translated name
            // has its own capital letters and they are not ours to change.
            val kind = stringResource(ask.record.type.singularLabelRes)
            Text(stringResource(R.string.addon_apply_installed_title, ask.record.name.ifBlank { kind }))
        },
        text = { Text(stringResource(ask.questionRes)) },
        confirmButton = {
            TextButton(
                // Applied on the download manager's own scope rather than this
                // composable's: answering the question is what removes the
                // dialog, and a scope that dies with it would cancel the write
                // it was asked to make.
                onClick = { AddonDownloadManager.applyPending(context) },
            ) { Text(stringResource(AddonApply.confirmLabelRes(ask.record.type))) }
        },
        dismissButton = {
            TextButton(onClick = { AddonDownloadManager.clearPendingApply() }) {
                Text(stringResource(R.string.addon_apply_not_now_action))
            }
        },
    )
}

/**
 * The entries [entry] lists in [AddonEntry.requires] that resolve in this
 * manifest and are not installed yet. An id the manifest doesn't carry is
 * ignored — the dependency is soft either way.
 */
private fun missingRequirements(
    store: AddonStore,
    repoId: String,
    all: List<AddonEntry>,
    entry: AddonEntry,
): List<AddonEntry> {
    if (entry.requires.isEmpty()) return emptyList()
    val installed = store.installed()
    return entry.requires
        .mapNotNull { id -> all.firstOrNull { it.id == id } }
        .filter { installed[it.key(repoId)] == null }
}

/**
 * The install front door shared by the catalogue card and the detail page.
 *
 * [content] gets a `request` to call instead of [AddonDownloadManager.install]:
 * an addon whose [AddonEntry.requires] names uninstalled entries first asks
 * whether to bring them along (a theme's font and sound are their own addons,
 * so the user can reuse them anywhere — and so the theme still works without
 * them). "Download all" installs the dependencies first and the addon last;
 * skipping installs the addon alone, which its fallbacks make valid.
 */
/** The addon, what it requires, and the other languages riding along with it. */
private data class RequiresPrompt(
    val entry: AddonEntry,
    val missing: List<AddonEntry>,
    val extra: List<AddonEntry>,
)

@Composable
internal fun RequiresAwareInstall(
    store: AddonStore,
    manifestUrl: String,
    repo: AddonRepoInfo,
    all: List<AddonEntry>,
    content: @Composable (request: (AddonEntry) -> Unit, requestAll: (List<AddonEntry>) -> Unit) -> Unit,
) {
    val context = LocalContext.current
    val notifyDownload = rememberDownloadNotifier()
    // An install outlives the catalogue it was started from — the user goes
    // back to typing while a theme is still arriving — so the shade follows it.
    val watch: (AddonEntry, List<AddonEntry>) -> Unit = { entry, dependencies ->
        val key = entry.key(repo.id)
        notifyDownload(
            key,
            entry.name,
            DownloadProgressFlows.addon(
                context,
                keys = dependencies.map { it.key(repo.id) } + key,
                mainKey = key,
            ),
        )
    }
    // Starts [entry] after [before], one transfer at a time, and puts it in the shade.
    val start: (AddonEntry, List<AddonEntry>) -> Unit = { entry, before ->
        if (before.isEmpty()) {
            AddonDownloadManager.install(
                context = context,
                store = store,
                manifestUrl = manifestUrl,
                repo = repo,
                entry = entry,
                appVersionCode = BuildConfig.VERSION_CODE,
            )
        } else {
            AddonDownloadManager.installAll(
                context = context,
                store = store,
                manifestUrl = manifestUrl,
                repo = repo,
                // Dependencies first, and silently: only the addon that asked
                // for them gets to ask the user anything.
                dependencies = before,
                entry = entry,
                appVersionCode = BuildConfig.VERSION_CODE,
            )
        }
        watch(entry, before)
    }
    var prompt by remember { mutableStateOf<RequiresPrompt?>(null) }
    val enabledLangIds by remember(context) {
        SettingsRepository(context).settings.map { settings -> settings.enabledLanguages.map { it.id } }
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    // A localized addon, or "install all" of an addon's variants, is several
    // installs. All but the last ride along the way dependencies do, under
    // the same single-install lock.
    val launch: (List<AddonEntry>) -> Unit = launch@{ targets ->
        // Following a link doesn't add the repository; choosing to install
        // from it does. No-op when it is already there.
        store.addRepo(manifestUrl)
        val entry = targets.lastOrNull() ?: return@launch
        val extra = targets.dropLast(1)
        val missing = missingRequirements(store, repo.id, all, entry)
        if (missing.isEmpty()) start(entry, extra) else prompt = RequiresPrompt(entry, missing, extra)
    }
    content(
        { requested -> launch(installTargets(store, repo.id, requested, enabledLangIds)) },
        { requested ->
            val installed = store.installed()
            launch(
                requested.filter { variant ->
                    val record = installed[variant.key(repo.id)]
                    record == null || Semver.isNewer(variant.version, record.version)
                },
            )
        },
    )
    prompt?.let { (entry, missing, extra) ->
        AlertDialog(
            onDismissRequest = { prompt = null },
            title = { Text(stringResource(R.string.addon_requires_title, entry.name)) },
            text = {
                Column {
                    Text(stringResource(R.string.addon_requires_body))
                    Spacer(Modifier.height(12.dp))
                    missing.forEach { dep ->
                        Text(
                            buildString {
                                append(dep.name)
                                dep.sizeBytes?.let { append("  ·  ${formatBytes(it)}") }
                            },
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(
                            stringResource(dep.type.singularLabelRes),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(6.dp))
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        prompt = null
                        start(entry, missing + extra)
                    },
                ) { Text(stringResource(R.string.addon_requires_all_action)) }
            },
            dismissButton = {
                TextButton(onClick = { prompt = null }) {
                    Text(stringResource(CommonR.string.common_cancel))
                }
                TextButton(
                    onClick = {
                        prompt = null
                        start(entry, extra)
                    },
                ) { Text(stringResource(R.string.addon_requires_skip_action)) }
            },
        )
    }
}

/**
 * What tapping Install or Update on [requested] actually fetches.
 *
 * A plain addon is itself. A localized one is: its installed languages that
 * have a newer version, when there are any (the card's Update badge); else the
 * languages [AddonLocales] picks for this user that are not installed yet. One
 * with variants is its installed variants that have a newer version, else its
 * own build when that is not installed. A single language or variant row on
 * the addon's page requests that one directly, which has neither and so comes
 * back as itself.
 */
private fun installTargets(
    store: AddonStore,
    repoId: String,
    requested: AddonEntry,
    enabledLangIds: List<String>,
): List<AddonEntry> {
    if (!requested.isLocalized && !requested.hasStyles) return listOf(requested)
    val installed = store.installed()
    val outdated = requested.installables.filter { variant ->
        installed[variant.key(repoId)]?.let { Semver.isNewer(variant.version, it.version) } == true
    }
    if (outdated.isNotEmpty()) return outdated
    // A variant the user has not picked is not fetched behind their back: the
    // card installs the entry's own build, and the page has the others.
    if (requested.hasStyles) return listOf(requested).filter { installed[it.key(repoId)] == null }
    val deviceLocales = androidx.core.os.LocaleListCompat.getAdjustedDefault().toLanguageTags().split(',')
    return AddonLocales.pick(requested, enabledLangIds, deviceLocales)
        .filter { installed[it.key(repoId)] == null }
}

@Composable
private fun RepositoryRow(
    ref: AddonRepoRef,
    store: AddonStore,
    /** Carried into the catalogue this row opens; see [addonRepoRoute]. */
    typeFilter: AddonType?,
    onNavigate: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val manifest = remember(ref.manifestUrl, ref.fetchedAt) { AddonDownloadManager.cachedManifest(store, ref) }
    var menu by remember { mutableStateOf(false) }

    val page = addonRepoFlightRoute(ref.manifestUrl)
    val author = manifest?.repo?.author.orEmpty()
    WmRow(
        title = manifest?.repo?.name?.ifBlank { null } ?: ref.url,
        flightTo = page,
        // The author is its own word here because it becomes the page's
        // subtitle; the addon count stays behind.
        supporting = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                when {
                    manifest == null && ref.fetchedAt == 0L ->
                        Text(stringResource(R.string.addon_repo_not_loaded))
                    manifest == null -> Text(stringResource(R.string.addon_repo_unreadable))
                    else -> {
                        Text(
                            pluralStringResource(
                                R.plurals.addon_repo_addon_count,
                                manifest.addons.size,
                                manifest.addons.size,
                            ),
                        )
                        if (author.isNotBlank()) {
                            Text(" · ")
                            Text(
                                author,
                                modifier = Modifier.wmSharedBounds(takeOffKey("subtitle", page)),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        },
        leading = manifest?.repo?.icon?.let { icon ->
            AddonRepoCodec.resolveAsset(ref.manifestUrl, icon)?.let { url ->
                {
                    AsyncImage(
                        model = url,
                        contentDescription = null,
                        imageLoader = rememberMediaImageLoader(),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(40.dp).clip(RoundedCornerShape(8.dp)),
                    )
                }
            }
        },
        swipeActions = listOf(
            SwipeAction(Icons.Outlined.Refresh, stringResource(R.string.addon_repo_refresh_action)) {
                scope.launch {
                    withContext(Dispatchers.IO) {
                        AddonDownloadManager.fetchManifest(store, ref, context.cacheDir)
                    }
                }
            },
            deleteSwipeAction(stringResource(CommonR.string.common_remove)) { store.removeRepo(ref.manifestUrl) },
        ),
        trailing = {
            Box {
                IconButton(onClick = { menu = true }) {
                    Icon(
                        Icons.Outlined.MoreVert,
                        contentDescription = stringResource(R.string.addon_repo_options_desc),
                    )
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.addon_repo_refresh_action)) },
                        onClick = {
                            menu = false
                            scope.launch {
                                withContext(Dispatchers.IO) {
                                    AddonDownloadManager.fetchManifest(store, ref, context.cacheDir)
                                }
                            }
                        },
                    )
                    val homepage = manifest?.repo?.homepage.orEmpty()
                    if (homepage.startsWith("https://")) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.addon_repo_homepage_action)) },
                            onClick = {
                                menu = false
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, homepage.toUri()),
                                    )
                                }
                            },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(stringResource(CommonR.string.common_remove)) },
                        onClick = {
                            menu = false
                            store.removeRepo(ref.manifestUrl)
                        },
                    )
                }
            }
        },
        enabled = manifest != null,
        onClick = {
            ReturnAnchor.arm(ADDONS_ANCHOR, ref.manifestUrl)
            onNavigate(addonRepoRoute(ref.manifestUrl, typeFilter))
        },
    )
}

/**
 * The two gates on the fetch-every-visit, extracted from `AddonsScreen` rather
 * than inlined: that function is at detekt's cognitive-complexity ceiling, and
 * these rows are self-contained.
 */
@Composable
private fun RefreshSettingsGroup(
    store: AddonStore,
    autoRefresh: Boolean,
    refreshUnmeteredOnly: Boolean,
) {
    SettingsGroup(stringResource(R.string.addon_refresh_section_title)) {
        item(level = SettingLevel.STANDARD) {
            ToggleSetting(
                R.string.addon_auto_refresh_title,
                stringResource(R.string.addon_auto_refresh_subtitle),
                autoRefresh,
                info = stringResource(R.string.addon_auto_refresh_info),
                default = true,
            ) { store.setAutoRefresh(it) }
        }
        item(visible = autoRefresh, level = SettingLevel.ADVANCED) {
            ToggleSetting(
                R.string.addon_refresh_unmetered_title,
                stringResource(R.string.addon_refresh_unmetered_subtitle),
                refreshUnmeteredOnly,
                default = false,
                info = stringResource(R.string.addon_refresh_unmetered_info),
            ) { store.setRefreshUnmeteredOnly(it) }
        }
    }
}

@Composable
private fun AddRepositoryDialog(
    initialUrl: String = "",
    onDismiss: () -> Unit,
    onAdd: (String) -> Unit,
) {
    var text by remember { mutableStateOf(initialUrl) }
    val resolved = remember(text) { AddonRepoCodec.resolveManifestUrl(text) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.addon_repo_add_action)) },
        text = {
            Column {
                Text(
                    stringResource(R.string.addon_repo_add_body, AddonRepoCodec.MANIFEST_NAME),
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.addon_repo_url_label)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (text.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    // Show what will actually be fetched, so a lookalike host is
                    // visible before it is trusted.
                    Text(
                        if (resolved == null) {
                            stringResource(R.string.addon_repo_url_invalid_error)
                        } else {
                            stringResource(R.string.addon_repo_resolved_label, resolved)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (resolved == null) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onAdd(text) }, enabled = resolved != null) {
                Text(stringResource(CommonR.string.common_add))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(CommonR.string.common_cancel)) }
        },
    )
}

// ---- one repository --------------------------------------------------

/**
 * [initialType] pre-selects a filter chip. It arrives from a settings screen's
 * "Download more …" row, which asked for one kind of addon; the chips are still
 * live, so the user can widen it back out on the spot.
 */
@Composable
internal fun AddonRepoScreen(
    manifestUrl: String,
    initialType: AddonType? = null,
    onNavigate: (String) -> Unit,
) {
    val context = LocalContext.current
    val store = remember { AddonStore.get(context) }
    val revision by store.revision.collectAsStateWithLifecycle()
    val ref = remember(revision, manifestUrl) { store.repo(manifestUrl) }
    val manifest = remember(ref?.manifestUrl, ref?.fetchedAt) { ref?.let { AddonDownloadManager.cachedManifest(store, it) } }

    // rememberSaveable, not remember: opening an addon and coming back should
    // land on the same filtered list you left. Navigation keeps a route's
    // saveable state while it sits on the back stack, so this survives the trip
    // where a plain remember is thrown away with the composition.
    var query by rememberSaveable(manifestUrl) { mutableStateOf("") }
    // Stored by name rather than as the enum — Bundle can hold a String.
    var typeFilterName by rememberSaveable(manifestUrl) {
        mutableStateOf(initialType?.name.orEmpty())
    }
    val typeFilter = remember(typeFilterName) {
        typeFilterName.takeIf { it.isNotEmpty() }
            ?.let { name -> AddonType.entries.firstOrNull { it.name == name } }
    }
    // The card an addon's page was opened from. Saved scroll state alone does
    // not survive this trip: a card grows when its screenshot decodes, so the
    // restored offset is clamped against a catalogue that is still short.
    val returnTo = remember(manifestUrl) { ReturnAnchor.take(repoAnchorKey(manifestUrl)) }

    if (ref == null || manifest == null) {
        CaptionText(stringResource(R.string.addon_repo_read_error))
        return
    }

    LaunchedEffect(manifest) {
        // Reconcile before recomputing statuses, so a theme deleted from the
        // Themes screen shows as available again rather than installed.
        withContext(Dispatchers.IO) { AddonReconciler.reconcile(context, store) }
        AddonDownloadManager.refresh(store, manifest.repo.id, manifest)
    }

    // The page draws from the cached manifest, so a pull is how someone asks
    // this repository what it has published since.
    val repoScope = rememberCoroutineScope()
    var repoRefreshing by remember(manifestUrl) { mutableStateOf(false) }
    RegisterPullRefresh(repoRefreshing) {
        if (repoRefreshing) return@RegisterPullRefresh
        repoRefreshing = true
        repoScope.launch {
            withContext(Dispatchers.IO) {
                AddonDownloadManager.fetchManifest(store, ref, context.cacheDir)
            }
            repoRefreshing = false
        }
    }

    if (manifest.repo.description.isNotBlank()) CaptionText(manifest.repo.description)


    OutlinedTextField(
        value = query,
        onValueChange = { query = it },
        singleLine = true,
        label = { Text(stringResource(CommonR.string.common_search)) },
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    )

    val presentTypes = remember(manifest) {
        // Catalogue order, not manifest order, so the chip row doesn't reshuffle
        // between two repositories that list the same types.
        AddonType.entries
            .filter { type -> manifest.addons.any { it.type.storeCategory == type } }
            .map { it.storeCategory }
            .distinct()
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilterChip(
            selected = typeFilter == null,
            onClick = { typeFilterName = "" },
            label = { Text(stringResource(R.string.addon_filter_all_label)) },
        )
        for (type in presentTypes) {
            val tint = tintFor(type)
            FilterChip(
                selected = typeFilter == type,
                onClick = { typeFilterName = if (typeFilter == type) "" else type.name },
                label = { Text(stringResource(type.labelRes)) },
                leadingIcon = {
                    Icon(type.icon, contentDescription = null, modifier = Modifier.size(18.dp))
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = tint.copy(alpha = 0.18f),
                    selectedLabelColor = tint,
                    selectedLeadingIconColor = tint,
                    iconColor = tint,
                ),
            )
        }
    }

    val shown = remember(manifest, query, typeFilter) {
        manifest.addons.filter { entry ->
            (typeFilter == null || entry.type.storeCategory == typeFilter) && entry.matches(query)
        }
    }

    if (shown.isEmpty()) CaptionText(stringResource(R.string.addon_catalogue_empty))

    // Two per row, the same shape the themes gallery uses. A card can show the
    // addon's first screenshot, which a list row cannot, and screenshots are
    // most of what tells two themes apart.
    Spacer(Modifier.height(8.dp))
    RequiresAwareInstall(store, manifestUrl, manifest.repo, manifest.addons) { request, _ ->
        for (row in shown.chunked(2)) {
            // Saved, so the row an add-on was opened from has its picture in
            // the first frame of the way back.
            val near = rememberSaveable { mutableStateOf(false) }
            Row(modifier = Modifier.padding(horizontal = 12.dp).tracksNear(near)) {
                for (entry in row) {
                    Box(modifier = Modifier.weight(1f)) {
                        ScrollAnchor(entry.id == returnTo) {
                            AddonCard(
                                entry,
                                manifest.repo,
                                manifestUrl,
                                loadPreview = near.value,
                                onInstall = { request(entry) },
                            ) {
                                ReturnAnchor.arm(repoAnchorKey(manifestUrl), entry.id)
                                onNavigate(addonDetailRoute(manifestUrl, entry.id))
                            }
                        }
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
    AddonApplyPrompt()
    Spacer(Modifier.height(16.dp))
}

private fun AddonEntry.matches(query: String): Boolean {
    val needle = query.trim()
    if (needle.isEmpty()) return true
    return name.contains(needle, ignoreCase = true) ||
        description.contains(needle, ignoreCase = true) ||
        author.contains(needle, ignoreCase = true) ||
        tags.any { it.contains(needle, ignoreCase = true) }
}

/**
 * How tall and how wide a catalogue card's screenshot is allowed to make it,
 * as width ÷ height.
 *
 * [MIN_PREVIEW_RATIO] is the tall end: a whole-phone screenshot is around 0.46
 * and, in a two-column grid, a card of that shape is most of a screen for one
 * addon. [MAX_PREVIEW_RATIO] is the short end, where a keyboard-only strip runs
 * past 2.5 and the card degenerates into a letterbox with a caption.
 */
private const val MIN_PREVIEW_RATIO = 0.62f
private const val MAX_PREVIEW_RATIO = 2.2f

/** Used until the image reports its own size, and for the glyph placeholder. */
private const val DEFAULT_PREVIEW_RATIO = 4f / 3f

/** A picture that has not come yet, so its card stands at [DEFAULT_PREVIEW_RATIO]. */
private const val UNKNOWN_PREVIEW_RATIO = 0f

/**
 * A screenshot narrower than this is a whole phone screen. People share their
 * themes and layouts from the keyboard, with one screenshot of it open over an
 * app, so the keyboard is the foot of the picture and the rest is the app.
 */
private const val PHONE_SCREEN_RATIO = 0.75f

/** The foot of a phone screen a card shows: about the lower 45%, the keyboard and its toolbar (#1859). */
private const val KEYBOARD_CROP_RATIO = 1.05f

/** Whether a phone screenshot of this add-on is a picture of the keyboard. */
private val AddonType.shotIsKeyboard: Boolean
    get() = this == AddonType.Theme || this == AddonType.Layout || this == AddonType.IconPack

/**
 * One addon in the catalogue grid: its first screenshot (or its type's glyph
 * when it has none), then the name and the metadata under it.
 */
@Composable
internal fun AddonCard(
    entry: AddonEntry,
    repo: AddonRepoInfo,
    manifestUrl: String,
    /** False fetches no picture, and lets go of one whose shape is known, for a card away from the screen. */
    loadPreview: Boolean = true,
    /** The download arrow / Update badge. Routed through [RequiresAwareInstall]. */
    onInstall: () -> Unit,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val states by AddonDownloadManager.states.collectAsStateWithLifecycle()
    val status = cardStatus(states, entry, repo.id)
    val tint = tintFor(entry.type)
    val preview = remember(entry, manifestUrl) {
        entry.previews.firstNotNullOfOrNull { AddonRepoCodec.resolveAsset(manifestUrl, it) }
    }
    // The card is what the addon's page is made of: the screenshot, the name,
    // the type and the line of numbers all fly across rather than being
    // redrawn on the other side.
    val page = addonFlightRoute(manifestUrl, entry.id)

    Column(
        modifier = Modifier
            .padding(4.dp)
            .clip(RoundedCornerShape(14.dp))
            .border(1.dp, tint.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
            .background(tint.copy(alpha = 0.06f))
            .clickable(onClick = takeOffClick(onClick))
            .padding(6.dp),
    ) {
        // The card's shape follows its screenshot instead of forcing every one
        // into the same box. A theme is usually shot as a whole phone screen
        // and a sticker pack as a wide strip; cropping both to 4:3 threw away
        // the half of each that said what it was. Clamped at both ends so one
        // extreme picture can't own the whole column — past the clamp the image
        // letterboxes against the card's tint rather than being cut.
        //
        // A whole phone screen of a theme or a layout is the exception: two
        // thirds of it are the app the keyboard was open over, and at half the
        // screen's width the keys were too small to tell one theme from
        // another. Only its foot is shown (#1859). The add-on's page still has
        // the whole picture.
        //
        // Saved, and kept while the picture is let go, so a card stays as tall
        // as it was off the screen and on the way back from the add-on's page.
        var ratio by rememberSaveable(preview) { mutableFloatStateOf(UNKNOWN_PREVIEW_RATIO) }
        var footOnly by rememberSaveable(preview) { mutableStateOf(false) }
        // A card passed before its picture came keeps asking until the shape is
        // known. Let go at once, it would grow above the reader on the way back.
        val asked = remember(preview) { BooleanArray(1) }
        if (loadPreview) asked[0] = true
        val showPreview = loadPreview || (asked[0] && ratio == UNKNOWN_PREVIEW_RATIO)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                // Saved by place, so a list that changed meanwhile could hand a
                // card with no picture the shape of another's.
                .aspectRatio(if (preview == null || ratio == UNKNOWN_PREVIEW_RATIO) DEFAULT_PREVIEW_RATIO else ratio)
                .clip(RoundedCornerShape(10.dp))
                .background(tint.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            if (preview != null && showPreview) {
                // Asked for at the card's own width whatever its height. Left to
                // the box it is drawn in, a tall screenshot was decoded to fit
                // the first 4:3 box and then stretched, so it came out blurred.
                val cardWidth = with(LocalDensity.current) {
                    (LocalConfiguration.current.screenWidthDp.dp / 2).roundToPx().coerceAtLeast(1)
                }
                val request = remember(preview, cardWidth) {
                    ImageRequest.Builder(context)
                        .data(preview)
                        .size(Dimension(cardWidth), Dimension.Undefined)
                        .build()
                }
                AsyncImage(
                    model = request,
                    contentDescription = null,
                    imageLoader = rememberMediaImageLoader(),
                    contentScale = if (footOnly) ContentScale.Crop else ContentScale.Fit,
                    alignment = if (footOnly) Alignment.BottomCenter else Alignment.Center,
                    onSuccess = { state ->
                        state.painter.intrinsicSize.takeIf { it.isSpecified }?.let { size ->
                            if (size.width > 0f && size.height > 0f) {
                                val shot = size.width / size.height
                                footOnly = entry.type.shotIsKeyboard && shot < PHONE_SCREEN_RATIO
                                ratio = if (footOnly) {
                                    KEYBOARD_CROP_RATIO
                                } else {
                                    shot.coerceIn(MIN_PREVIEW_RATIO, MAX_PREVIEW_RATIO)
                                }
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .wmSharedBounds(takeOffKey("image", page)),
                )
            } else if (preview == null) {
                // Not for a picture that is still to come: the glyph would show
                // for a frame before it.
                Icon(
                    entry.type.icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier
                        .size(40.dp)
                        .wmSharedElement(takeOffKey("icon", page)),
                )
            }
            Box(modifier = Modifier.align(Alignment.TopEnd).padding(4.dp)) {
                StatusBadge(status, hasPreview = preview != null, onInstall = onInstall)
            }
        }
        Text(
            entry.name,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .padding(start = 4.dp, top = 6.dp)
                .wmSharedBounds(takeOffKey("name", page)),
        )
        // The type is what the addon's page is headed with, so this is the
        // word that grows into that heading.
        Text(
            stringResource(entry.type.singularLabelRes),
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            maxLines = 1,
            modifier = Modifier
                .padding(start = 4.dp)
                .wmSharedBounds(takeOffKey("title", page)),
        )
        Text(
            addonMetaLine(entry.version, entry.sizeBytes, entry.author),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .padding(start = 4.dp, bottom = 4.dp)
                .wmSharedBounds(takeOffKey("meta", page)),
        )
    }
}

/**
 * One status for the card of an addon that may be several installs.
 *
 * A localized addon's languages each have their own status; the card shows the
 * one that most needs saying. A transfer in progress first, because it is
 * happening now; then an update, because the badge is the button for it; then
 * installed, which means at least one language is. A failure shows only when
 * nothing is installed, since the page is where the per-language detail lives.
 */
internal fun cardStatus(
    states: Map<String, AddonDownloadManager.AddonStatus>,
    entry: AddonEntry,
    repoId: String,
): AddonDownloadManager.AddonStatus {
    val all = entry.installables.map { states[it.key(repoId)] ?: AddonDownloadManager.AddonStatus.NotInstalled }
    return all.firstOrNull { it.isBusy }
        ?: all.firstOrNull { it is AddonDownloadManager.AddonStatus.UpdateAvailable }
        ?: all.firstOrNull { it is AddonDownloadManager.AddonStatus.Installed }
        ?: all.firstOrNull { it is AddonDownloadManager.AddonStatus.Failed }
        ?: AddonDownloadManager.AddonStatus.NotInstalled
}

internal val AddonDownloadManager.AddonStatus.isBusy: Boolean
    get() = this is AddonDownloadManager.AddonStatus.Downloading ||
        this == AddonDownloadManager.AddonStatus.Verifying ||
        this == AddonDownloadManager.AddonStatus.Installing

/**
 * A localization's tag as a person reads it: the language's own name, then the
 * region in the user's language when there is one. `es-419` is "Español ·
 * Spanish (Latin America)", from the registry name and the platform's region
 * names, which know UN M.49 codes as well as countries.
 */
private fun localeLabel(locale: String): String {
    val name = LanguageRegistry.byId(locale.substringBefore('-')).displayName
    val region = AddonLocales.regionOf(locale).ifEmpty { return name }
    val country = runCatching { java.util.Locale.Builder().setRegion(region).build().displayCountry }
        .getOrNull()
        ?.takeIf { it.isNotBlank() }
        ?: region
    return "$name ($country)"
}

/**
 * The card's corner control: what this addon's state is, and — when there is
 * something to do about it — the tap that does it.
 *
 * [onInstall] runs on the download arrow and on Update, so the grid installs
 * without a trip through the detail page. It sits on top of a screenshot, so
 * with [hasPreview] it gets an opaque disc behind it; the same glyph over a
 * pale illustration is invisible.
 */
@Composable
internal fun StatusBadge(
    status: AddonDownloadManager.AddonStatus,
    hasPreview: Boolean,
    onInstall: () -> Unit,
) {
    val scrim: @Composable (@Composable () -> Unit) -> Unit = { content ->
        if (hasPreview) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)),
                contentAlignment = Alignment.Center,
                content = { content() },
            )
        } else {
            content()
        }
    }

    when (status) {
        is AddonDownloadManager.AddonStatus.Installed -> scrim {
            Icon(
                Icons.Outlined.Check,
                contentDescription = stringResource(R.string.addon_status_installed),
                tint = MaterialTheme.colorScheme.primary,
            )
        }
        is AddonDownloadManager.AddonStatus.UpdateAvailable ->
            AssistChip(
                onClick = onInstall,
                label = { Text(stringResource(CommonR.string.common_update)) },
            )
        is AddonDownloadManager.AddonStatus.Downloading,
        AddonDownloadManager.AddonStatus.Verifying,
        AddonDownloadManager.AddonStatus.Installing,
        -> scrim { CircularProgressIndicator(modifier = Modifier.size(20.dp)) }
        // A press tries again: on a settings page there is no page of the
        // add-on's own to go and do that from.
        is AddonDownloadManager.AddonStatus.Failed -> scrim {
            IconButton(onClick = onInstall, modifier = Modifier.size(32.dp)) {
                Icon(
                    Icons.Outlined.Refresh,
                    contentDescription = stringResource(R.string.addon_status_failed_desc),
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        }
        AddonDownloadManager.AddonStatus.NotInstalled -> scrim {
            IconButton(onClick = onInstall, modifier = Modifier.size(32.dp)) {
                Icon(
                    Icons.Outlined.Download,
                    contentDescription = stringResource(CommonR.string.common_install),
                )
            }
        }
    }
}

// ---- one addon -------------------------------------------------------

/**
 * The settings screen that owns an installed addon of this type — where Use
 * sends the user once it is installed.
 *
 * Every type lands somewhere it can actually be selected; installing a font
 * doesn't pick it for anything on its own, and neither does a layout or a
 * dictionary, so the route is how the install gets finished.
 */
private val AddonType.settingsRoute: String
    get() = when (this) {
        AddonType.Theme -> "themes"
        // Layout & size, not Key layouts. An installed layout arrives switched
        // off, and the switch that turns it on lives under Layout & size →
        // Your layouts; Key layouts lists only layouts that are already on, so
        // sending someone there to enable one would show them an empty section.
        AddonType.Layout -> "layout"
        AddonType.Dictionary -> "customdictionaries"
        AddonType.EmojiKeywords -> "emojikeywords"
        AddonType.Snippets, AddonType.Espanso -> "expander"
        AddonType.Stickers -> "sticker_packs"
        AddonType.DynamicStickers -> "dynamic_stickers"
        AddonType.IconPack -> "icons"
        AddonType.Font -> "fonts"
        AddonType.EmojiFont -> "emoji"
        // The page under Key press that has the list of sounds, not Key press
        // itself, which is only a page of doors.
        AddonType.Sound, AddonType.SoundPack -> "keypress/haptics"
        AddonType.Plugin -> "plugins"
        AddonType.Vocabulary -> "vocab/packs"
        AddonType.Unknown -> "home"
    }

/**
 * The row or section on [settingsRoute] that actually chooses an addon of this
 * type, matched by title through [SettingsHighlight].
 *
 * Landing on the right screen is only half of Use: "Emoji" is a long screen and
 * the emoji font sits a third of the way down it. Naming the control scrolls to
 * it and flashes it, exactly as picking a search result does.
 *
 * Null where the screen *is* the control — the themes gallery is nothing but
 * the choice, so there is nothing to single out.
 */
@get:StringRes
private val AddonType.settingsAnchor: Int
    get() = when (this) {
        AddonType.Theme -> 0
        // "Your layouts" is the first group on Layout & size, but naming it
        // still flashes the row the install is waiting on.
        AddonType.Layout -> R.string.langemoji_lang_your_layouts_title
        AddonType.Dictionary -> 0
        AddonType.EmojiKeywords -> 0
        AddonType.Snippets, AddonType.Espanso -> 0
        AddonType.Stickers -> R.string.import_sticker_packs_section_title
        // The screen's pack rows are keyed by pack id, which is the localRef,
        // so the installed pack itself is what flashes.
        AddonType.DynamicStickers -> 0
        AddonType.IconPack -> R.string.plugins_icons_pack_title
        AddonType.Font -> R.string.fonts_installed_header
        AddonType.EmojiFont -> R.string.langemoji_emoji_font_title
        AddonType.Sound -> R.string.hardware_sound_style_title
        AddonType.SoundPack -> R.string.hardware_sound_style_title
        // The master switch, not the installed list: someone sent here has
        // almost always come from "plugins are off".
        AddonType.Plugin -> R.string.plugins_allow_title
        AddonType.Vocabulary -> R.string.vocab_packs_installed_title
        AddonType.Unknown -> 0
    }

/**
 * Opens the screen that owns this type, scrolled to the addon itself.
 *
 * [localRef] is the handle the install produced — a custom theme or layout id, a
 * pack or font id, a word list's path. The owning screen lists its things under
 * exactly those ids, so it is what puts the user in front of the one they just
 * installed rather than at the top of a list of thirty. A snippet pack installs
 * several at once and hands over all of their ids.
 *
 * Blank for an addon that isn't installed yet (the Use button only appears once
 * it is) and for a record written before the type recorded a handle, and then
 * the type's section anchor is all there is — still the right screen, still the
 * right section, just not the right row.
 *
 * The anchor is armed before navigating because the destination's rows read it
 * during their first composition — the same order the search screen uses.
 */
private fun AddonType.openSettings(onNavigate: (String) -> Unit, localRef: String = "") {
    val anchor = settingsAnchor
    // Snippets are stored as one comma-joined list of the ids the import added.
    val keys = if (storeCategory == AddonType.Snippets) {
        localRef.split(',').map { it.trim() }
    } else {
        listOf(localRef)
    }
    SettingsHighlight.requestItems(keys, anchor)
    onNavigate(settingsRoute)
}

/**
 * What the Use button promises, in the language of the screen it opens.
 *
 * Three of these destinations are tools, and a tool has one name across the
 * whole app: those read the keyboard module's own resource rather than carry a
 * second copy for translators to keep in step.
 */
@get:StringRes
private val AddonType.useLabelRes: Int
    get() = when (this) {
        AddonType.Theme -> R.string.addon_use_target_theme_label
        AddonType.Layout -> R.string.addon_use_target_layout_label
        AddonType.Dictionary -> R.string.addon_use_target_dictionary_label
        AddonType.EmojiKeywords -> R.string.addon_use_target_emoji_keywords_label
        AddonType.Snippets, AddonType.Espanso -> ImeR.string.ime_tool_snippets
        AddonType.Stickers -> R.string.addon_use_target_stickers_label
        AddonType.DynamicStickers -> R.string.addon_use_target_dynamic_stickers_label
        AddonType.IconPack -> R.string.addon_use_target_icons_label
        AddonType.Font -> R.string.addon_use_target_font_label
        AddonType.EmojiFont -> ImeR.string.ime_tool_emoji
        AddonType.Sound -> R.string.addon_use_target_sound_label
        AddonType.SoundPack -> R.string.addon_use_target_sound_pack_label
        AddonType.Plugin -> ImeR.string.ime_tool_plugins
        AddonType.Vocabulary -> ImeR.string.ime_tool_vocabulary
        AddonType.Unknown -> CommonR.string.common_settings
    }

@Composable
internal fun AddonDetailScreen(
    manifestUrl: String,
    addonId: String,
    onNavigate: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember { AddonStore.get(context) }
    val revision by store.revision.collectAsStateWithLifecycle()
    val ref = remember(revision, manifestUrl) { store.repo(manifestUrl) }
    val cached = remember(ref?.manifestUrl, ref?.fetchedAt) {
        ref?.let { AddonDownloadManager.cachedManifest(store, it) }
    }
    // What the page fetched for itself, held apart from the cache: Install adds
    // the repository before anything has been cached for it, and a page that
    // lost its manifest at that moment would take the open dialogs with it.
    var fetched by remember(manifestUrl) { mutableStateOf<AddonRepoManifest?>(null) }

    // A deep link can point at a repository the user has not added. Fetch its
    // manifest so the addon can be shown, but do NOT add the repository — a
    // link must not be able to change the user's repository list on its own.
    // Installing is what adds it, and that is the user's own tap.
    LaunchedEffect(manifestUrl) {
        if (cached != null || !manifestUrl.startsWith("https://")) return@LaunchedEffect
        fetched = withContext(Dispatchers.IO) {
            AddonDownloadManager.fetchManifest(manifestUrl, context.cacheDir)
        }
    }

    val loaded = cached ?: fetched
    // A row in the Installed list names one language of a localized addon by
    // its variant id; the page for it is the whole addon's.
    val entry = loaded?.addons?.firstOrNull { it.id == addonId.substringBefore(AddonLocalization.SEPARATOR) }
    if (loaded == null || entry == null) {
        // No manifest means offline, or a repository that dropped the addon,
        // or one the user removed. If it is installed none of that matters —
        // the record holds everything this page needs, and "manage the thing
        // you installed" should not require a working connection.
        val local = remember(revision, manifestUrl, addonId) {
            store.installedFor(manifestUrl, addonId)
        }
        // Uninstalling from the offline page empties the record out from under
        // it; "that addon couldn't be found" would be a strange thing to say
        // about something the user just removed on this screen.
        var hadLocal by remember(manifestUrl, addonId) { mutableStateOf(false) }
        LaunchedEffect(local != null) { if (local != null) hadLocal = true }
        when {
            local != null -> InstalledAddonDetail(local.first, local.second, store, onNavigate)
            hadLocal -> StateBanner(stringResource(R.string.addon_uninstalled_body))
            else -> StateBanner(stringResource(R.string.addon_detail_not_found), tone = BannerTone.WARNING)
        }
        return
    }

    val states by AddonDownloadManager.states.collectAsStateWithLifecycle()
    val key = entry.key(loaded.repo.id)
    val status = states[key] ?: AddonDownloadManager.AddonStatus.NotInstalled
    LaunchedEffect(loaded) {
        withContext(Dispatchers.IO) { AddonReconciler.reconcile(context, store) }
        AddonDownloadManager.refresh(store, loaded.repo.id, loaded)
    }

    // An addon with variants shows every variant's screenshots, so the
    // choice below can be made by looking.
    val previews = remember(entry, manifestUrl) {
        entry.installables.flatMap { it.previews }.distinct()
            .mapNotNull { AddonRepoCodec.resolveAsset(manifestUrl, it) }
    }
    // The page is headed with the addon's type, in the type's own colour, so
    // the card's own type label is what grew into that heading — and the name
    // and the numbers under it are the card's, landed.
    PreviewGallery(previews, heroKey = landingKey("image"))

    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(
            entry.name,
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.wmSharedBounds(landingKey("name")),
        )
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                addonMetaLine(entry.version, entry.sizeBytes, entry.author),
                modifier = Modifier.wmSharedBounds(landingKey("meta")),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (entry.description.isNotBlank()) {
            Spacer(Modifier.height(12.dp))
            Text(entry.description, style = MaterialTheme.typography.bodyMedium)
        }
        entry.basedOn?.takeIf { it.isNotBlank() }?.let { basedOn ->
            // The original, when it is in this same repository: named and
            // opened from here. One from elsewhere is only named by its key.
            val original = loaded.addons.firstOrNull { "${loaded.repo.id}/${it.id}" == basedOn }
            val label = original?.let { listOf(it.name, it.author).filter(String::isNotBlank).joinToString(" · ") }
                ?: basedOn
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.addon_based_on, label),
                style = MaterialTheme.typography.bodySmall,
                color = if (original != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = if (original != null) {
                    Modifier.clickable { onNavigate(addonDetailRoute(manifestUrl, original.id)) }
                } else {
                    Modifier
                },
            )
        }
    }

    if (entry.tags.isNotEmpty()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            for (tag in entry.tags) AssistChip(onClick = {}, label = { Text(tag) })
        }
    }

    if (entry.type.previewable) {
        AddonPreviewSection(manifestUrl, entry)
    }

    val webLink = remember(manifestUrl, entry.id) { addonWebLink(context, manifestUrl, entry.id) }
    SettingsGroup(stringResource(R.string.addon_details_section_title)) {
        item {
            // The host is the security-relevant fact — a repository can call
            // itself anything, so show where the file actually comes from.
            val host = remember(manifestUrl) {
                runCatching { manifestUrl.toUri().host }.getOrNull().orEmpty()
            }
            // Read before the buildString: that block is not a composable.
            val unnamed = stringResource(R.string.addon_repo_unnamed)
            val notInList = stringResource(R.string.addon_detail_repo_not_added)
            DetailRow(
                stringResource(R.string.addon_detail_repository_label),
                buildString {
                    append(loaded.repo.name.ifBlank { unnamed })
                    if (host.isNotBlank()) append("\n$host")
                    if (ref == null) append("\n$notInList")
                },
            )
        }
        entry.sizeBytes?.let {
            item { DetailRow(stringResource(R.string.addon_detail_size_label), formatBytes(it)) }
        }
        val languages = entry.languages
        // A localized addon has a section of its own languages below, with a
        // button each; listing only the base one here would read as all it has.
        if (languages.isNotEmpty() && !entry.isLocalized) {
            item {
                DetailRow(
                    pluralStringResource(R.plurals.addon_detail_language_label, languages.size),
                    languages.joinToString { LanguageRegistry.byId(it).displayName },
                )
            }
        }
        if (entry.hasLicense) {
            item { LicenseRow(manifestUrl, entry) }
        }
        if (webLink != null) item { CopyAddonLinkRow(webLink) }
    }

    val minAppVersion = entry.minAppVersion
    val tooOld = minAppVersion != null && minAppVersion > BuildConfig.VERSION_CODE
    if (tooOld) {
        StateBanner(stringResource(R.string.addon_detail_needs_newer_app), tone = BannerTone.WARNING)
    }

    // The plugin master switch gates installing, so say so *before* the tap
    // rather than refusing afterwards — and offer the way to the switch. The
    // Plugins *tool* being on the toolbar is a different setting entirely,
    // which is exactly why "turn on plugins" on its own reads as already done.
    val pluginStore = remember { PluginStore.get(context) }
    val pluginRevision by pluginStore.revision.collectAsStateWithLifecycle()
    val pluginsOff = remember(pluginRevision, entry.type) {
        entry.type == AddonType.Plugin && !pluginStore.subsystemEnabled()
    }
    if (pluginsOff) {
        StateBanner(
            stringResource(R.string.addon_detail_plugins_off_body),
            action = stringResource(R.string.addon_open_screen_action, stringResource(ImeR.string.ime_tool_plugins)),
        ) { AddonType.Plugin.openSettings(onNavigate) }
    }

    if (entry.hasStyles) {
        StyledAddonActions(
            entry = entry,
            repo = loaded.repo,
            manifestUrl = manifestUrl,
            store = store,
            allEntries = loaded.addons,
            blocked = tooOld || pluginsOff,
            onNavigate = onNavigate,
        )
    } else if (entry.isLocalized) {
        LocalizedAddonActions(
            entry = entry,
            repo = loaded.repo,
            manifestUrl = manifestUrl,
            store = store,
            allEntries = loaded.addons,
            blocked = tooOld,
            onNavigate = onNavigate,
        )
    } else {
        AddonActions(
            status = status,
            entry = entry,
            repo = loaded.repo,
            manifestUrl = manifestUrl,
            store = store,
            allEntries = loaded.addons,
            blocked = tooOld || pluginsOff,
            onUninstall = {
                scope.launch { AddonDownloadManager.uninstall(context, store, key, entry) }
            },
            onNavigate = onNavigate,
        )
    }

    AddonApplyPrompt()
    Spacer(Modifier.height(24.dp))
}

/** Height a lone screenshot may not exceed, so the addon's name stays on screen. */
private val SINGLE_PREVIEW_MAX_HEIGHT = 340.dp

/** Height of the strip when there is more than one screenshot to scroll through. */
private val PREVIEW_STRIP_HEIGHT = 220.dp

/**
 * Height of that strip when its shots are portrait. Whole-phone screenshots
 * (about 0.46 wide to 1 tall) at [PREVIEW_STRIP_HEIGHT] come out a hundred dp
 * wide, too small to see the keys on; this height still leaves room to peek at
 * the next shot, so the row reads as one to scroll.
 */
private val PORTRAIT_STRIP_HEIGHT = 340.dp

/**
 * The addon's screenshots, above everything else on its page, and the way into
 * the full-screen viewer.
 *
 * A single screenshot is given the width of the page rather than the strip's
 * fixed height: one image in a scrolling row of one looks like a strip that
 * failed to load the rest, and most addons ship exactly one. It is still capped
 * — a whole-phone screenshot allowed to fill the width would be taller than the
 * screen and push the addon's own name below the fold, so past the cap it keeps
 * [SINGLE_PREVIEW_MAX_HEIGHT] and centres instead.
 */
@Composable
private fun PreviewGallery(previews: List<String>, heroKey: String? = null) {
    if (previews.isEmpty()) return
    val loader = rememberMediaImageLoader()
    var viewing by remember(previews) { mutableIntStateOf(-1) }

    if (previews.size == 1) {
        val url = previews.first()
        var ratio by remember(url) { mutableFloatStateOf(0f) }
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            val height = if (ratio > 0f) {
                minOf(maxWidth / ratio, SINGLE_PREVIEW_MAX_HEIGHT)
            } else {
                PREVIEW_STRIP_HEIGHT
            }
            // The flight lands on the box, not on the image: an AsyncImage
            // with nothing loaded yet measures zero wide, and a flight whose
            // target is an empty rect has nowhere to go — which is why opening
            // a card used to pop the page in instead of growing it out of the
            // card, while going back (image long since loaded) looked right.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(height)
                    .then(if (heroKey == null) Modifier else Modifier.wmSharedBounds(heroKey))
                    .clickable { viewing = 0 },
                contentAlignment = Alignment.Center,
            ) {
                AsyncImage(
                    model = url,
                    contentDescription = stringResource(R.string.addon_screenshot_desc),
                    imageLoader = loader,
                    contentScale = ContentScale.Fit,
                    onSuccess = { state ->
                        state.painter.intrinsicSize.takeIf { it.isSpecified }?.let { size ->
                            if (size.width > 0f && size.height > 0f) ratio = size.width / size.height
                        }
                    },
                    modifier = Modifier
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(12.dp)),
                )
            }
        }
    } else {
        // Each slot takes its own image's shape. A fixed 4:3 slot left a phone
        // screenshot as a sliver in the middle of a wide gap, and pushed the
        // next shot off the screen so the row did not look scrollable at all.
        // Shots not loaded yet borrow the shape of one that has: an addon's
        // screenshots are nearly always taken the same way.
        val ratios = remember(previews) { mutableStateMapOf<Int, Float>() }
        val known = ratios[0] ?: ratios.values.firstOrNull()
        val stripHeight = if (known != null && known < 1f) PORTRAIT_STRIP_HEIGHT else PREVIEW_STRIP_HEIGHT
        // The first shot is the card's picture, and Back flies it home to the
        // card. Only while it is mostly in view, though: scrolled along to a
        // later shot, Back flew the first one in from off the screen, a
        // picture that was not on the page (#1859). Then the page just leaves.
        val scroll = rememberScrollState()
        val heroWidth = with(LocalDensity.current) {
            (stripHeight * (ratios[0] ?: known ?: DEFAULT_PREVIEW_RATIO)).toPx()
        }
        val heroInView by remember(heroWidth) { derivedStateOf { scroll.value < heroWidth / 3f } }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(scroll)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            previews.forEachIndexed { index, url ->
                // Same story as above: a definite box so the first shot is
                // somewhere to land even before it has loaded.
                Box(
                    modifier = Modifier
                        .width(stripHeight * (ratios[index] ?: known ?: DEFAULT_PREVIEW_RATIO))
                        .height(stripHeight)
                        .then(
                            if (index != 0 || heroKey == null || !heroInView) Modifier
                            else Modifier.wmSharedBounds(heroKey),
                        )
                        .clickable { viewing = index },
                    contentAlignment = Alignment.Center,
                ) {
                    AsyncImage(
                        model = url,
                        contentDescription = stringResource(
                            R.string.addon_screenshot_numbered_desc,
                            index + 1,
                        ),
                        imageLoader = loader,
                        contentScale = ContentScale.Fit,
                        onSuccess = { state ->
                            state.painter.intrinsicSize.takeIf { it.isSpecified }?.let { size ->
                                if (size.width > 0f && size.height > 0f) ratios[index] = size.width / size.height
                            }
                        },
                        modifier = Modifier
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(12.dp)),
                    )
                }
            }
        }
    }

    if (viewing >= 0) {
        ImageViewerDialog(previews, viewing) { viewing = -1 }
    }
}

/**
 * The same page for an addon whose manifest we can't read — offline, repository
 * removed, or the addon delisted — built entirely from what the install
 * recorded.
 *
 * Update isn't offered here: without a manifest there is no version to compare
 * against. Everything else an installed addon's page is for — what it is, where
 * it came from, going to it, removing it — needs no network at all.
 */
@Composable
private fun InstalledAddonDetail(
    key: String,
    record: InstalledAddon,
    store: AddonStore,
    onNavigate: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val tint = tintFor(record.type)

    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(
            record.name.ifBlank { key.substringAfterLast('/') },
            style = MaterialTheme.typography.headlineSmall,
        )
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                record.type.icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
            // Read before the buildString: that block is not a composable.
            val kind = stringResource(record.type.singularLabelRes)
            Text(
                buildString {
                    append(kind)
                    if (record.version.isNotBlank() && !Semver.isContentVersion(record.version)) {
                        append(" · ${record.version}")
                    }
                    if (record.author.isNotBlank()) append(" · ${record.author}")
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (record.description.isNotBlank()) {
            Spacer(Modifier.height(12.dp))
            Text(record.description, style = MaterialTheme.typography.bodyMedium)
        }
    }

    // The page of a localized addon is the whole addon's, whichever language is installed.
    val webLink = remember(key, record.manifestUrl) {
        addonWebLink(context, record.manifestUrl, key.substringAfterLast('/').substringBefore(AddonLocalization.SEPARATOR))
    }
    SettingsGroup(stringResource(R.string.addon_details_section_title)) {
        item {
            DetailRow(
                stringResource(R.string.addon_detail_status_label),
                stringResource(R.string.addon_status_installed),
            )
        }
        item(visible = record.repoName.isNotBlank(), waitsOnSetting = false) {
            DetailRow(
                stringResource(R.string.addon_detail_repository_label),
                record.repoName,
            )
        }
        if (webLink != null) item { CopyAddonLinkRow(webLink) }
    }
    StateBanner(stringResource(R.string.addon_detail_offline_body))

    Row(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        UninstallButton {
            scope.launch { AddonDownloadManager.uninstall(context, store, key, entry = null) }
        }
    }
    OutlinedButton(
        onClick = { record.type.openSettings(onNavigate, record.localRef) },
        modifier = Modifier.padding(horizontal = 16.dp),
    ) {
        Icon(
            Icons.AutoMirrored.Outlined.OpenInNew,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            stringResource(
                R.string.addon_use_open_action,
                stringResource(record.type.useLabelRes),
            ),
        )
    }
    Spacer(Modifier.height(24.dp))
}

/** Install / Update / Uninstall / Use, and the progress the transfer reports. */
@Composable
private fun AddonActions(
    status: AddonDownloadManager.AddonStatus,
    entry: AddonEntry,
    repo: AddonRepoInfo,
    manifestUrl: String,
    store: AddonStore,
    /** Every entry in the manifest, for resolving [AddonEntry.requires]. */
    allEntries: List<AddonEntry>,
    /** Install is refused: the app is too old, or the type's subsystem is off. */
    blocked: Boolean,
    onUninstall: () -> Unit,
    onNavigate: (String) -> Unit,
) {
    val context = LocalContext.current
    when (status) {
        is AddonDownloadManager.AddonStatus.Downloading -> {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                if (status.totalBytes > 0) {
                    LinearProgressIndicator(
                        progress = {
                            (status.bytes.toFloat() / status.totalBytes).coerceIn(0f, 1f)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    if (status.totalBytes > 0) {
                        stringResource(
                            R.string.addon_download_progress,
                            formatBytes(status.bytes),
                            formatBytes(status.totalBytes),
                        )
                    } else {
                        formatBytes(status.bytes)
                    },
                    style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = { AddonDownloadManager.cancel() }) {
                    Text(stringResource(CommonR.string.common_cancel))
                }
            }
        }

        AddonDownloadManager.AddonStatus.Verifying ->
            CaptionText(stringResource(R.string.addon_checking_progress))

        AddonDownloadManager.AddonStatus.Installing ->
            CaptionText(stringResource(CommonR.string.common_installing))

        else -> {
            val installed = status is AddonDownloadManager.AddonStatus.Installed
            val updatable = status is AddonDownloadManager.AddonStatus.UpdateAvailable
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                RequiresAwareInstall(store, manifestUrl, repo, allEntries) { request, _ ->
                    Button(
                        onClick = { request(entry) },
                        enabled = !blocked && !installed,
                    ) {
                        Text(
                            when {
                                updatable -> stringResource(CommonR.string.common_update)
                                installed -> stringResource(R.string.addon_status_installed)
                                else -> stringResource(CommonR.string.common_install)
                            },
                        )
                    }
                }
                if (installed || updatable) UninstallButton(onUninstall)
            }
            // Installing puts the file on the device; for most types choosing it
            // is a second step on another screen. This is the way there — and
            // the install record is what names the thing to stand in front of
            // once the screen opens.
            if (installed || updatable) {
                val localRef = store.installed(entry.key(repo.id))?.localRef.orEmpty()
                OutlinedButton(
                    onClick = { entry.type.openSettings(onNavigate, localRef) },
                    modifier = Modifier.padding(horizontal = 16.dp),
                ) {
                    Icon(
                        Icons.AutoMirrored.Outlined.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(
                            R.string.addon_use_open_action,
                            stringResource(entry.type.useLabelRes),
                        ),
                    )
                }
            }
            if (status is AddonDownloadManager.AddonStatus.Failed) {
                Text(
                    status.text.resolve(context),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
        }
    }
}

/**
 * The actions of a localized addon: one row per language, each with its own
 * install, update or uninstall, then Use once any language is in.
 *
 * Every language is its own install (see [AddonEntry.localized]), so a row is
 * [AddonActions] shrunk to its status line and one button. The user's keyboard
 * languages come first, since those are the rows they came for; the rest keep
 * the manifest's order.
 */
@Composable
private fun LocalizedAddonActions(
    entry: AddonEntry,
    repo: AddonRepoInfo,
    manifestUrl: String,
    store: AddonStore,
    allEntries: List<AddonEntry>,
    blocked: Boolean,
    onNavigate: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val states by AddonDownloadManager.states.collectAsStateWithLifecycle()
    val revision by store.revision.collectAsStateWithLifecycle()
    val enabledLangIds by remember(context) {
        SettingsRepository(context).settings.map { settings -> settings.enabledLanguages.map { it.id } }
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val variants = remember(entry, enabledLangIds) {
        entry.installables.sortedBy { variant ->
            enabledLangIds.indexOf(variant.langId).let { if (it < 0) Int.MAX_VALUE else it }
        }
    }

    RequiresAwareInstall(store, manifestUrl, repo, allEntries) { request, _ ->
        SettingsGroup(
            stringResource(R.string.addon_languages_section_title),
            info = stringResource(R.string.addon_languages_section_info),
        ) {
            for (variant in variants) {
                item(key = variant.id) {
                    val status = states[variant.key(repo.id)] ?: AddonDownloadManager.AddonStatus.NotInstalled
                    VariantRow(
                        label = localeLabel(variant.locale),
                        variant = variant,
                        status = status,
                        blocked = blocked,
                        onInstall = { request(variant) },
                        onUninstall = {
                            scope.launch {
                                AddonDownloadManager.uninstall(context, store, variant.key(repo.id), variant)
                            }
                        },
                    )
                }
            }
        }
    }

    // Use opens Custom dictionaries at the first installed language's list.
    val localRef = remember(revision, variants) {
        variants.firstNotNullOfOrNull { store.installed(it.key(repo.id))?.localRef }
    }
    if (localRef != null) {
        OutlinedButton(
            onClick = { entry.type.openSettings(onNavigate, localRef) },
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Icon(
                Icons.AutoMirrored.Outlined.OpenInNew,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.addon_use_open_action, stringResource(entry.type.useLabelRes)))
        }
    }
}

/**
 * The actions of an addon with variants: one row per build, each with its own
 * install, update or uninstall, then Install all, then Use once any is in.
 *
 * Every variant is its own install (see [AddonEntry.styled]), so the user can
 * keep one, several or all of them, and for a single-slot type (an emoji font,
 * a theme) switch between them where that type is chosen.
 */
@Composable
private fun StyledAddonActions(
    entry: AddonEntry,
    repo: AddonRepoInfo,
    manifestUrl: String,
    store: AddonStore,
    allEntries: List<AddonEntry>,
    blocked: Boolean,
    onNavigate: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val states by AddonDownloadManager.states.collectAsStateWithLifecycle()
    val revision by store.revision.collectAsStateWithLifecycle()
    val variants = remember(entry) { entry.installables }
    val standard = stringResource(R.string.addon_variant_standard_label)
    fun tooOld(variant: AddonEntry) = (variant.minAppVersion ?: 0) > BuildConfig.VERSION_CODE

    RequiresAwareInstall(store, manifestUrl, repo, allEntries) { request, requestAll ->
        SettingsGroup(
            stringResource(R.string.addon_variants_section_title),
            info = stringResource(R.string.addon_variants_section_info),
        ) {
            for (variant in variants) {
                item(key = variant.id) {
                    val status = states[variant.key(repo.id)] ?: AddonDownloadManager.AddonStatus.NotInstalled
                    val isBase = variant.id == entry.id
                    VariantRow(
                        label = variant.variantName?.takeIf { it.isNotBlank() } ?: standard,
                        variant = variant,
                        status = status,
                        blocked = blocked || tooOld(variant),
                        note = when {
                            tooOld(variant) -> stringResource(R.string.addon_detail_needs_newer_app)
                            isBase || variant.description == entry.description -> ""
                            else -> variant.description
                        },
                        onInstall = { request(variant) },
                        onUninstall = {
                            scope.launch {
                                AddonDownloadManager.uninstall(context, store, variant.key(repo.id), variant)
                            }
                        },
                    )
                }
            }
        }
        val missing = remember(revision, states, variants) {
            val installed = store.installed()
            variants.filter { variant ->
                !tooOld(variant) && installed[variant.key(repo.id)].let {
                    it == null || Semver.isNewer(variant.version, it.version)
                }
            }
        }
        val busy = variants.any { states[it.key(repo.id)]?.isBusy == true }
        if (missing.size > 1) {
            Button(
                onClick = { requestAll(missing) },
                enabled = !blocked && !busy,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Text(
                    stringResource(
                        R.string.addon_variants_install_all_action,
                        formatBytes(missing.sumOf { it.sizeBytes ?: 0L }),
                    ),
                )
            }
        }
    }

    val localRef = remember(revision, variants) {
        variants.firstNotNullOfOrNull { store.installed(it.key(repo.id))?.localRef }
    }
    if (localRef != null) {
        OutlinedButton(
            onClick = { entry.type.openSettings(onNavigate, localRef) },
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Icon(
                Icons.AutoMirrored.Outlined.OpenInNew,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.addon_use_open_action, stringResource(entry.type.useLabelRes)))
        }
    }
}

/**
 * One language or variant of an addon: its name, its state, and the one thing
 * to do about it. [label] is the language, or the variant's name.
 */
@Composable
private fun VariantRow(
    label: String,
    variant: AddonEntry,
    status: AddonDownloadManager.AddonStatus,
    blocked: Boolean,
    onInstall: () -> Unit,
    onUninstall: () -> Unit,
    /** Under the size line of a variant not installed yet: what sets it apart. */
    note: String = "",
) {
    val context = LocalContext.current
    val subtitle = when (status) {
        is AddonDownloadManager.AddonStatus.Installed ->
            stringResource(R.string.addon_language_installed_status, status.version)
        is AddonDownloadManager.AddonStatus.UpdateAvailable ->
            stringResource(R.string.addon_language_update_status, status.installed, status.latest)
        is AddonDownloadManager.AddonStatus.Downloading -> if (status.totalBytes > 0) {
            stringResource(R.string.addon_download_progress, formatBytes(status.bytes), formatBytes(status.totalBytes))
        } else {
            formatBytes(status.bytes)
        }
        AddonDownloadManager.AddonStatus.Verifying -> stringResource(R.string.addon_checking_progress)
        AddonDownloadManager.AddonStatus.Installing -> stringResource(CommonR.string.common_installing)
        is AddonDownloadManager.AddonStatus.Failed -> status.text.resolve(context)
        AddonDownloadManager.AddonStatus.NotInstalled -> listOf(
            addonMetaLine(variant.version, variant.sizeBytes, ""),
            note,
        ).filter { it.isNotBlank() }.joinToString("\n")
    }
    val installed = status is AddonDownloadManager.AddonStatus.Installed ||
        status is AddonDownloadManager.AddonStatus.UpdateAvailable
    WmRow(
        title = label,
        subtitle = subtitle,
        swipeActions = if (installed) {
            listOf(
                deleteSwipeAction(stringResource(R.string.addon_language_uninstall_desc, label), onUninstall),
            )
        } else {
            emptyList()
        },
        trailing = {
            when (status) {
                is AddonDownloadManager.AddonStatus.Installed ->
                    IconButton(onClick = onUninstall) {
                        Icon(
                            Icons.Outlined.Delete,
                            contentDescription = stringResource(R.string.addon_language_uninstall_desc, label),
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                is AddonDownloadManager.AddonStatus.UpdateAvailable -> Row {
                    TextButton(onClick = onInstall, enabled = !blocked) {
                        Text(stringResource(CommonR.string.common_update))
                    }
                    IconButton(onClick = onUninstall) {
                        Icon(
                            Icons.Outlined.Delete,
                            contentDescription = stringResource(R.string.addon_language_uninstall_desc, label),
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                }
                is AddonDownloadManager.AddonStatus.Downloading,
                AddonDownloadManager.AddonStatus.Verifying,
                AddonDownloadManager.AddonStatus.Installing,
                -> CircularProgressIndicator(modifier = Modifier.size(24.dp))
                is AddonDownloadManager.AddonStatus.Failed,
                AddonDownloadManager.AddonStatus.NotInstalled,
                -> IconButton(onClick = onInstall, enabled = !blocked) {
                    Icon(
                        Icons.Outlined.Download,
                        contentDescription = stringResource(R.string.addon_language_install_desc, label),
                    )
                }
            }
        },
    )
}

/**
 * Uninstall, in the error colour.
 *
 * It sits next to Install and Use and is the only one of the three that takes
 * something away; an outlined button in the default tint reads as one more
 * neutral option.
 */
@Composable
private fun UninstallButton(onClick: () -> Unit) {
    val error = MaterialTheme.colorScheme.error
    OutlinedButton(
        onClick = onClick,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = error),
        border = BorderStroke(1.dp, error.copy(alpha = 0.5f)),
    ) {
        Icon(Icons.Outlined.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(stringResource(CommonR.string.common_uninstall))
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    WmRow(
        title = label,
        subtitle = value,
    )
}

/** Copies [link], the add-on's own web address. */
@Composable
private fun CopyAddonLinkRow(link: String) {
    val context = LocalContext.current
    WmRow(
        title = stringResource(R.string.share_link_copy_title),
        subtitle = stringResource(R.string.share_link_addon_subtitle),
        icon = Icons.Outlined.Link,
        onClick = { copyShareLink(context, link) },
    )
}

/**
 * The addon's licence. An identifier shows inline; full text — declared in the
 * manifest or living in a file beside it — opens in a dialog, which is the only
 * honest way to show something that can run to hundreds of lines.
 */
@Composable
private fun LicenseRow(manifestUrl: String, entry: AddonEntry) {
    val context = LocalContext.current
    var showing by remember { mutableStateOf(false) }
    var text by remember(entry.id) { mutableStateOf(entry.licenseText.orEmpty()) }
    var loading by remember { mutableStateOf(false) }
    val hasFile = !entry.licenseFile.isNullOrBlank()
    val canShowText = text.isNotBlank() || hasFile

    LaunchedEffect(showing) {
        if (!showing || text.isNotBlank() || !hasFile) return@LaunchedEffect
        loading = true
        text = withContext(Dispatchers.IO) {
            AddonDownloadManager.fetchText(manifestUrl, entry.licenseFile.orEmpty(), context.cacheDir)
        }.orEmpty()
        loading = false
    }

    val licenceHint = if (canShowText) {
        stringResource(R.string.addon_licence_read_hint)
    } else {
        stringResource(R.string.addon_licence_not_stated)
    }
    WmRow(
        title = stringResource(R.string.addon_licence_title),
        subtitle = entry.license?.takeIf { it.isNotBlank() } ?: licenceHint,
        leading = { Icon(Icons.Outlined.Gavel, contentDescription = null) },
        trailing = if (canShowText) {
            { Icon(Icons.Outlined.Description, contentDescription = null) }
        } else {
            null
        },
        enabled = canShowText,
        onClick = { showing = true },
    )

    val licenceRail = rememberScrollRailState()
    if (showing) {
        AlertDialog(
            onDismissRequest = { showing = false },
            title = {
                Text(
                    entry.license?.takeIf { it.isNotBlank() }
                        ?: stringResource(R.string.addon_licence_title),
                )
            },
            text = {
                // A licence runs to hundreds of lines; the dialog body scrolls
                // rather than pushing its own buttons off the screen, and the
                // rail says how much of it is left.
                ScrollRail(
                    state = licenceRail,
                    modifier = Modifier.heightIn(max = 400.dp),
                ) {
                    val body = when {
                        loading -> stringResource(CommonR.string.common_loading)
                        text.isBlank() -> stringResource(R.string.addon_licence_download_error)
                        else -> text
                    }
                    Text(withLinks(body), style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(onClick = { showing = false }) {
                    Text(stringResource(CommonR.string.common_close))
                }
            },
        )
    }
}

/**
 * Bare URLs in plain text, made tappable.
 *
 * A licence is mostly a pointer: half of them are three lines of attribution
 * and a link to the deed that says what you may actually do. Leaving that as
 * dead text in a dialog nobody can copy out of makes the licence unreadable in
 * the only sense that matters.
 */
private val URL_PATTERN = Regex("""https?://[^\s<>"')\]]+""")

/** Trailing punctuation belongs to the sentence, not to the address. */
private const val URL_TRAILING = ".,;:!?"

@Composable
private fun withLinks(text: String): AnnotatedString {
    // Keyed on the colour, not on the TextLinkStyles: a fresh instance every
    // composition would make the remember do nothing.
    val accent = MaterialTheme.colorScheme.primary
    return remember(text, accent) {
        val style = TextLinkStyles(
            style = SpanStyle(color = accent, textDecoration = TextDecoration.Underline),
        )
        buildAnnotatedString {
            var at = 0
            for (match in URL_PATTERN.findAll(text)) {
                val url = match.value.trimEnd { it in URL_TRAILING }
                if (url.isEmpty()) continue
                append(text.substring(at, match.range.first))
                withLink(LinkAnnotation.Url(url, style)) { append(url) }
                at = match.range.first + url.length
            }
            append(text.substring(at))
        }
    }
}

// ---- payload preview -------------------------------------------------

/**
 * "Show me what's actually in this before I install it."
 *
 * Only offered for the types where the content *is* the choice — the words in a
 * dictionary, the snippets in a pack, the sound itself, the sticker images. It
 * downloads the payload to the cache and reads it; nothing is installed and no
 * setting changes.
 */
@Composable
private fun AddonPreviewSection(manifestUrl: String, entry: AddonEntry) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var content by remember(entry.id) { mutableStateOf<AddonPreviewContent?>(null) }
    var loading by remember(entry.id) { mutableStateOf(false) }
    var failed by remember(entry.id) { mutableStateOf(false) }

    if (content == null) {
        OutlinedButton(
            onClick = {
                if (loading) return@OutlinedButton
                loading = true
                failed = false
                scope.launch {
                    val read = withContext(Dispatchers.IO) {
                        AddonDownloadManager.fetchPayload(manifestUrl, entry, context.cacheDir)
                            ?.let { AddonPreviewReader.read(entry, it) }
                    }
                    loading = false
                    if (read == null) failed = true else content = read
                }
            },
            enabled = !loading,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            Icon(
                Icons.Outlined.Visibility,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                if (loading) stringResource(R.string.addon_preview_loading_progress)
                else stringResource(R.string.addon_preview_action),
            )
        }
        if (failed) {
            Text(
                stringResource(R.string.addon_preview_error),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        return
    }

    val previewTitle = stringResource(R.string.addon_preview_section_title)
    when (val shown = content) {
        is AddonPreviewContent.Snippets -> SettingsGroup(previewTitle) {
            // Before the snippets, not after: what a converted pack loses is
            // part of deciding whether to install it.
            if (shown.notes.isNotEmpty()) {
                item {
                    CaptionText(
                        stringResource(R.string.addon_preview_snippet_changes) + "\n" +
                            shown.notes.joinToString("\n") { "• ${it.resolve(context)}" },
                    )
                }
            }
            for (snippet in shown.entries) {
                item {
                    WmRow(
                        title = snippet.label,
                        supporting = {
                            Column {
                                Text(snippet.text, maxLines = 3, overflow = TextOverflow.Ellipsis)
                                // Whether an installed snippet rewrites what you
                                // type or waits to be asked is the thing worth
                                // knowing before installing somebody else's
                                // pack, so both answers are spelled out rather
                                // than one being left to be inferred from the
                                // absence of the other. A snippet with no
                                // trigger does neither: it is panel-only.
                                if (snippet.trigger.isNotBlank()) {
                                    Text(
                                        stringResource(
                                            if (snippet.confirm) {
                                                R.string.addon_preview_snippet_asks
                                            } else {
                                                R.string.addon_preview_snippet_auto
                                            },
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        },
                        // Capped: the trigger comes out of the pack being
                        // previewed, so its length is the author's choice, and
                        // an uncapped one takes the row and leaves the
                        // snippet's own name wrapping a letter to a line.
                        trailing = snippet.trigger.takeIf { it.isNotBlank() }?.let {
                            {
                                Text(
                                    it,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.widthIn(max = RowTrailingTextMaxWidth),
                                )
                            }
                        },
                    )
                }
            }
            item(visible = shown.total > shown.entries.size, waitsOnSetting = false) {
                val more = shown.total - shown.entries.size
                CaptionText(pluralStringResource(R.plurals.addon_preview_more_count, more, more))
            }
        }

        is AddonPreviewContent.Dictionary -> DictionaryPreview(shown)

        is AddonPreviewContent.EmojiKeywords -> SettingsGroup(previewTitle) {
            item {
                CaptionText(
                    if (shown.truncated) {
                        pluralStringResource(
                            R.plurals.addon_preview_emoji_count_over,
                            shown.total,
                            shown.total,
                        )
                    } else {
                        pluralStringResource(
                            R.plurals.addon_preview_emoji_count,
                            shown.total,
                            shown.total,
                        )
                    },
                )
            }
            for (sample in shown.samples) {
                item {
                    WmRow(
                        title = sample.keywords,
                        titleStyle = MaterialTheme.typography.bodySmall,
                        leading = {
                            Text(sample.emoji, style = MaterialTheme.typography.titleLarge)
                        },
                    )
                }
            }
        }

        is AddonPreviewContent.Vocabulary -> SettingsGroup(previewTitle) {
            item {
                CaptionText(pluralStringResource(R.plurals.addon_preview_vocab_count, shown.total, shown.total))
            }
            for (sample in shown.samples) {
                item {
                    WmRow(
                        title = sample.word,
                        titleStyle = MaterialTheme.typography.titleSmall,
                        supporting = {
                            Text(
                                listOf(sample.pos, sample.definition).filter { it.isNotBlank() }.joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 2,
                            )
                        },
                    )
                }
            }
        }
        is AddonPreviewContent.Sound -> SettingsGroup(previewTitle) {
            item {
                WmRow(
                    title = stringResource(R.string.addon_preview_play_sound_title),
                    leading = { Icon(Icons.Outlined.PlayArrow, contentDescription = null) },
                    onClick = { AddonSoundPreview.play(shown.file) },
                )
            }
        }

        is AddonPreviewContent.SoundPack -> SettingsGroup(previewTitle) {
            item {
                CaptionText(
                    pluralStringResource(
                        R.plurals.addon_preview_pack_variant_count,
                        shown.totalVariants,
                        shown.totalVariants,
                    ),
                )
            }
            // One row per variant rather than one Play button: hearing the
            // difference between them is the only way to judge a pack, and a
            // single button that plays a random one makes that a guessing game.
            for ((index, variant) in shown.variants.withIndex()) {
                item {
                    WmRow(
                        title = stringResource(R.string.addon_preview_play_variant_title, index + 1),
                        leading = { Icon(Icons.Outlined.PlayArrow, contentDescription = null) },
                        onClick = { AddonSoundPreview.play(variant) },
                    )
                }
            }
            // A pack with key-up recordings is two packs' worth of judgement,
            // and the rows above only ever played one of them.
            if (shown.releaseVariants.isNotEmpty()) {
                item {
                    CaptionText(
                        pluralStringResource(
                            R.plurals.addon_preview_pack_release_count,
                            shown.totalReleaseVariants,
                            shown.totalReleaseVariants,
                        ),
                    )
                }
                for ((index, variant) in shown.releaseVariants.withIndex()) {
                    item {
                        WmRow(
                            title = stringResource(
                                R.string.addon_preview_play_release_title,
                                index + 1,
                            ),
                            leading = { Icon(Icons.Outlined.PlayArrow, contentDescription = null) },
                            onClick = { AddonSoundPreview.play(variant) },
                        )
                    }
                }
            }
            if (shown.roles.isNotEmpty()) {
                item {
                    CaptionText(
                        stringResource(
                            R.string.addon_preview_pack_roles_caption,
                            shown.roles.joinToString(", "),
                        ),
                    )
                }
            }
        }

        is AddonPreviewContent.Stickers -> {
            SettingsGroup(previewTitle) {
                item {
                    CaptionText(
                        pluralStringResource(
                            R.plurals.addon_preview_sticker_count,
                            shown.total,
                            shown.total,
                        ),
                    )
                }
            }
            val loader = rememberMediaImageLoader()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for (image in shown.images) {
                    AsyncImage(
                        model = image,
                        contentDescription = null,
                        imageLoader = loader,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .size(88.dp)
                            .clip(RoundedCornerShape(10.dp)),
                    )
                }
            }
        }

        is AddonPreviewContent.DynamicStickers -> SettingsGroup(previewTitle) {
            item {
                val count = pluralStringResource(R.plurals.addon_preview_dyn_template_count, shown.total, shown.total)
                CaptionText(
                    if (shown.fonts > 0) {
                        count + " · " + pluralStringResource(R.plurals.addon_preview_dyn_font_count, shown.fonts, shown.fonts)
                    } else {
                        count
                    },
                )
            }
            for (template in shown.templates) {
                item {
                    // The phrases are the pack author's text; quoted so a
                    // phrase reads as a message and not as part of the line.
                    val phrases = template.phrases.joinToString(", ") { "“$it”" }
                    val lines = listOfNotNull(
                        phrases.takeIf { it.isNotEmpty() }
                            ?.let { stringResource(R.string.addon_preview_dyn_phrases, it) },
                        stringResource(R.string.addon_preview_dyn_any_text).takeIf { template.generic },
                    )
                    WmRow(
                        title = template.name,
                        supporting = lines.takeIf { it.isNotEmpty() }?.let {
                            {
                                Text(
                                    it.joinToString("\n"),
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        },
                        trailing = template.takeIf { it.meme }?.let {
                            {
                                Text(
                                    stringResource(R.string.addon_preview_dyn_meme),
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            }
                        },
                    )
                }
            }
            item(visible = shown.total > shown.templates.size, waitsOnSetting = false) {
                val more = shown.total - shown.templates.size
                CaptionText(pluralStringResource(R.plurals.addon_preview_more_count, more, more))
            }
        }

        is AddonPreviewContent.Plugin -> PluginPreview(shown)

        is AddonPreviewContent.Unreadable -> CaptionText(shown.text.resolve(context))
        null -> Unit
    }
}

/**
 * What a plugin is, and what it would be allowed to do, before it is installed.
 *
 * The one preview that exists for the user's safety rather than their taste.
 * Everything else in this file previews content so someone can decide whether
 * they like it; this previews *capability*, so they can decide whether to let a
 * stranger's code run on their keyboard at all. It is deliberately shown above
 * the Install button and phrased as plainly as the facts allow.
 *
 * The reassurance underneath is not marketing: there is no key-event API, so
 * "it never sees what you type" is a statement about what was built. The API 5
 * permissions that can read the user's things or reach the network are listed
 * apart, with their warnings, because each stays off after install until the
 * user turns it on.
 */
@Composable
private fun PluginPreview(plugin: AddonPreviewContent.Plugin) {
    val listed = plugin.permissions.filter { !it.isRisky }
    val risky = plugin.permissions.filter { it.isRisky }
    val context = androidx.compose.ui.platform.LocalContext.current
    SettingsGroup(stringResource(R.string.addon_plugin_permissions_title)) {
        if (plugin.permissions.isEmpty()) {
            item {
                WmRow(
                    title = stringResource(R.string.addon_plugin_no_permissions_title),
                    leading = {
                        Icon(Icons.Outlined.CheckCircle, contentDescription = null)
                    },
                )
            }
        } else {
            for (permission in listed) {
                item {
                    WmRow(
                        title = stringResource(permission.labelRes),
                        leading = {
                            Icon(Icons.Outlined.Save, contentDescription = null)
                        },
                    )
                }
            }
        }
        item {
            CaptionText(stringResource(R.string.addon_plugin_sandbox_body_v5))
        }
    }
    if (risky.isNotEmpty()) {
        // Each of these is a switch on the plugin's page after install, off
        // until the user reads its warning and turns it on.
        SettingsGroup(stringResource(R.string.addon_plugin_risky_title)) {
            for (permission in risky) {
                item {
                    WmRow(
                        title = "⚠ " + stringResource(permission.labelRes),
                        subtitle = buildString {
                            permission.warningRes?.let { append(stringResource(it)) }
                            if (permission == com.wasimaster.wmkeyboard.core.plugins.PluginPermission.Network && plugin.hosts.isNotEmpty()) {
                                append("\n").append(plugin.hosts.joinToString(", "))
                            }
                        },
                    )
                }
            }
            pluginCombinationWarning(context, plugin.permissions, plugin.hosts)?.let { warning ->
                item { CaptionText(warning) }
            }
        }
    }
    if (plugin.actions.isNotEmpty()) {
        SettingsGroup(stringResource(R.string.plugins_actions_title)) {
            for (name in plugin.actions) {
                item { WmRow(title = name) }
            }
            item { CaptionText(stringResource(R.string.plugins_actions_info)) }
        }
    }
}

/** How many words the panel itself shows before the dialog takes over. */
private const val INLINE_WORDS = 60

/**
 * A word list: a taste of it inline, the whole thing in a dialog.
 *
 * "Which words are in here" is the only question a dictionary raises, and a
 * sample can't answer it — the point of installing one is usually a specific
 * vocabulary. The dialog is a real scrolling list rather than more running
 * text, so a long list stays readable.
 */
@Composable
private fun DictionaryPreview(shown: AddonPreviewContent.Dictionary) {
    var listing by remember(shown) { mutableStateOf(false) }

    SettingsGroup(stringResource(R.string.addon_preview_section_title)) {
        item {
            CaptionText(
                if (shown.truncated) {
                    pluralStringResource(
                        R.plurals.addon_preview_word_count_over,
                        shown.total,
                        shown.total,
                    )
                } else {
                    pluralStringResource(
                        R.plurals.addon_preview_word_count,
                        shown.total,
                        shown.total,
                    )
                },
            )
        }
        item {
            SettingsBlock {
                Text(
                    shown.words.take(INLINE_WORDS).joinToString("  ·  "),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        item {
            OutlinedButton(
                onClick = { listing = true },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Icon(
                    Icons.AutoMirrored.Outlined.MenuBook,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    if (shown.partial) {
                        pluralStringResource(
                            R.plurals.addon_preview_show_words_action,
                            shown.words.size,
                            shown.words.size,
                        )
                    } else {
                        stringResource(R.string.addon_preview_show_all_words_action)
                    },
                )
            }
        }
    }

    val previewRail = rememberScrollRailState()
    if (!listing) return
    AlertDialog(
        onDismissRequest = { listing = false },
        title = {
            Text(
                pluralStringResource(
                    R.plurals.addon_preview_word_count,
                    shown.words.size,
                    shown.words.size,
                ),
            )
        },
        text = {
            Column {
                if (shown.partial) {
                    CaptionText(
                        if (shown.truncated) {
                            pluralStringResource(
                                R.plurals.addon_preview_partial_words_over,
                                shown.words.size,
                                shown.words.size,
                                shown.total,
                            )
                        } else {
                            pluralStringResource(
                                R.plurals.addon_preview_partial_words,
                                shown.words.size,
                                shown.words.size,
                                shown.total,
                            )
                        },
                    )
                }
                // One Text of newline-joined words, not a lazy list. A
                // LazyColumn inside AlertDialog's text slot lays out at its
                // maximum height and then will not scroll — it showed the
                // first fifteen words and ate every drag. This is also cheaper:
                // one composable instead of up to ten thousand.
                ScrollRail(
                    state = previewRail,
                    modifier = Modifier.heightIn(max = 420.dp),
                ) {
                    Text(
                        shown.words.joinToString("\n"),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { listing = false }) {
                Text(stringResource(CommonR.string.common_close))
            }
        },
    )
}

/**
 * Plays a preview sound off a cache file.
 *
 * `MediaPlayer` rather than the keyboard's own `SoundPool`: the pool is keyed by
 * installed-sound id and exists to fire the same short clip on every keystroke,
 * which is not what this is. One player, released as soon as it finishes.
 */
/** Shared with the file-import dialog, which previews a sound pack the same way. */
internal object AddonSoundPreview {
    /** [volume] is a share of the media volume, 1 being all of it. */
    fun play(file: java.io.File, volume: Float = 1f) {
        runCatching {
            android.media.MediaPlayer().apply {
                setDataSource(file.absolutePath)
                volume.coerceIn(0f, 1f).let { setVolume(it, it) }
                setOnCompletionListener { it.release() }
                setOnErrorListener { player, _, _ -> player.release(); true }
                prepare()
                start()
            }
        }
    }
}
