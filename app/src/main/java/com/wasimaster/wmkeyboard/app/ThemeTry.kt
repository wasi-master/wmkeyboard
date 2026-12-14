package com.wasimaster.wmkeyboard.app

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.common.R as CommonR
import com.wasimaster.wmkeyboard.core.addons.AddonDownloadManager
import com.wasimaster.wmkeyboard.core.addons.AddonType
import com.wasimaster.wmkeyboard.core.netlog.OfflineBuild
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.core.settings.SettingsRepository
import com.wasimaster.wmkeyboard.core.theme.ClinkTheme
import com.wasimaster.wmkeyboard.core.theme.ClinkThemeResult
import com.wasimaster.wmkeyboard.core.theme.ThemeCodec
import com.wasimaster.wmkeyboard.core.theme.ThemeSpec
import com.wasimaster.wmkeyboard.core.theme.findThemeSpec
import com.wasimaster.wmkeyboard.core.theme.selfAndVariants
import com.wasimaster.wmkeyboard.core.theme.themeFamilyName
import com.wasimaster.wmkeyboard.core.theme.themeName
import com.wasimaster.wmkeyboard.core.theme.withExtractedImages
import com.wasimaster.wmkeyboard.core.theme.withFreshIds
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * A theme tried on before it is chosen (#1859): the real keyboard in it, to
 * type on, over the buttons that choose it. Nothing typed goes anywhere, and
 * the keyboard itself keeps the theme it has until a button is pressed.
 *
 * [family] is null while a theme from the store is on its way. [actions] gets
 * the look on show, since a family has one per dot.
 */
@Composable
private fun ThemeTryDialog(
    settings: LiveSettings,
    title: String,
    family: ThemeSpec?,
    startId: String?,
    failed: Boolean,
    onDismiss: () -> Unit,
    actions: @Composable (ThemeSpec?) -> Unit,
) {
    val sandbox = remember { mutableStateOf(ThemePreviewSandbox()) }
    var shownId by remember(family?.id) { mutableStateOf(startId ?: family?.id) }
    val shown = family?.let { all -> all.selfAndVariants().find { it.id == shownId } ?: all }
    // Short of height, the buttons go over the keyboard: a dialog taller than
    // a phone on its side would lose its foot, and the buttons with it.
    val sideways = LocalConfiguration.current.screenHeightDp < SIDEWAYS_HEIGHT_DP
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column(modifier = Modifier.padding(vertical = 16.dp)) {
                Text(
                    title,
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.padding(horizontal = 24.dp),
                )
                if (family != null && shown != null && family.variants.isNotEmpty()) {
                    Text(
                        themeName(shown),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 24.dp),
                    )
                    Box(Modifier.padding(horizontal = 20.dp)) {
                        VariantSwatchRow(family, shown.id) { shownId = it.id }
                    }
                }
                if (sideways) actions(shown)
                when {
                    family != null && shown != null -> {
                        val now = settings.watch { it }
                        // A theme that is not installed is in no list the
                        // keyboard could find it in, so the preview gets one.
                        val withTheme = remember(now, family) {
                            if (findThemeSpec(shown.id, now.customThemes) != null) now
                            else now.copy(customThemes = now.customThemes + family)
                        }
                        ThemeKeyboardPreview(
                            settings = withTheme,
                            theme = shown,
                            sandbox = sandbox,
                            miniature = true,
                            modifier = Modifier.padding(top = 12.dp),
                        )
                    }
                    failed -> CaptionText(stringResource(R.string.addon_preview_error), error = true)
                    else -> Box(
                        modifier = Modifier.fillMaxWidth().height(LOADING_HEIGHT),
                        contentAlignment = Alignment.Center,
                    ) { CircularProgressIndicator() }
                }
                if (!sideways) actions(shown)
            }
        }
    }
}

/** A window shorter than this is a phone on its side. */
private const val SIDEWAYS_HEIGHT_DP = 480

/** About the height of the keyboard that is coming. */
private val LOADING_HEIGHT = 240.dp

/**
 * A theme already in the gallery, tried on. [startId] is the look its card
 * shows. [scope] is the screen's: a scope of the dialog's own would go with the
 * press that closes it, and the choice with it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GalleryThemeTry(
    scope: CoroutineScope,
    repository: SettingsRepository,
    settings: LiveSettings,
    family: ThemeSpec,
    startId: String,
    onDismiss: () -> Unit,
) {
    val auto = settings.watch { it.autoTheme.enabled }
    ThemeTryDialog(
        settings = settings,
        title = if (family.variants.isEmpty()) themeName(family) else themeFamilyName(family),
        family = family,
        startId = startId,
        failed = false,
        onDismiss = onDismiss,
    ) { shown ->
        val id = shown?.id ?: family.id
        // With Auto theme on there is no one theme to set, only its two halves.
        CaptionText(stringResource(if (auto) R.string.theme_try_auto_on_body else R.string.theme_try_auto_off_body))
        FlowRow(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        ) {
            TextButton(onClick = onDismiss) { Text(stringResource(CommonR.string.common_cancel)) }
            for (dark in listOf(false, true)) {
                OutlinedButton(
                    onClick = {
                        scope.launch { repository.useThemeForHalf(settings.value, id, dark) }
                        onDismiss()
                    },
                ) {
                    Text(stringResource(if (dark) R.string.theme_try_dark_action else R.string.theme_try_light_action))
                }
            }
            if (!auto) {
                Button(
                    onClick = {
                        scope.launch { repository.useTheme(settings.value, id) }
                        onDismiss()
                    },
                ) { Text(stringResource(R.string.theme_try_use_action)) }
            }
        }
    }
}

/**
 * Puts theme [id] in the light or the [dark] half of Auto theme, turning Auto
 * theme on if it was off. The other half then starts as the theme in use, so
 * the keyboard only changes in the mode the theme was chosen for. A half set
 * to pick at random stops doing so: one theme was just named for it.
 */
private suspend fun SettingsRepository.useThemeForHalf(settings: KeyboardSettings, id: String, dark: Boolean) {
    if (!settings.autoTheme.enabled) {
        if (dark) setAutoThemeLightId(settings.keyboardThemeId) else setAutoThemeDarkId(settings.keyboardThemeId)
        setAutoThemeSlotRandom(darkSlot = !dark, on = false)
    }
    if (dark) setAutoThemeDarkId(id) else setAutoThemeLightId(id)
    setAutoThemeSlotRandom(darkSlot = dark, on = false)
    setAutoThemeEnabled(true)
}

private val THEME_SHELF = setOf(AddonType.Theme)

/**
 * The themes of the official and community repositories, at the foot of the
 * gallery. A press tries one on; the arrow on its card installs it at once.
 */
@Composable
internal fun ThemeShelf(settings: LiveSettings, onNavigate: (String) -> Unit) {
    if (OfflineBuild.isThisBuild) return
    val shelf = rememberAddonShelf(THEME_SHELF)
    val install = rememberShelfInstaller()
    var trying by remember { mutableStateOf<ShelfAddon?>(null) }
    if (shelf.state == ShelfState.NO_REPOSITORIES) return
    SectionHeaderPublic(
        stringResource(R.string.theme_shelf_section_title),
        info = stringResource(R.string.theme_shelf_section_info),
    )
    AddonShelfCards(
        shelf,
        modifier = Modifier.padding(horizontal = 12.dp),
        onInstall = install,
        onOpen = { trying = it },
    )
    trying?.let { addon ->
        StoreThemeTry(
            settings = settings,
            addon = addon,
            onInstall = {
                trying = null
                install(addon)
            },
            onDetails = {
                trying = null
                onNavigate(addonDetailRoute(addon.manifestUrl, addon.entry.id))
            },
            onDismiss = { trying = null },
        )
    }
}

/** How fetching a store theme to try on went. */
private sealed interface FetchedTheme {
    data object Loading : FetchedTheme
    data object Failed : FetchedTheme
    class Ready(val family: ThemeSpec) : FetchedTheme
}

/**
 * A theme from the store, tried on without being installed: its file is a few
 * kilobytes, so it is fetched to the cache and worn by the preview alone.
 */
@Composable
private fun StoreThemeTry(
    settings: LiveSettings,
    addon: ShelfAddon,
    onInstall: () -> Unit,
    onDetails: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val fetched by produceState<FetchedTheme>(FetchedTheme.Loading, addon.key) {
        value = withContext(Dispatchers.IO) {
            readStoreTheme(context, addon)?.let { FetchedTheme.Ready(it) } ?: FetchedTheme.Failed
        }
    }
    val states by AddonDownloadManager.states.collectAsStateWithLifecycle()
    val status = cardStatus(states, addon.entry, addon.repo.id)
    val installed = status is AddonDownloadManager.AddonStatus.Installed
    ThemeTryDialog(
        settings = settings,
        title = addon.entry.name,
        family = (fetched as? FetchedTheme.Ready)?.family,
        startId = null,
        failed = fetched == FetchedTheme.Failed,
        onDismiss = onDismiss,
    ) {
        CaptionText(addonMetaLine(addon.entry.version, addon.entry.sizeBytes, addon.entry.author))
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onDetails) { Text(stringResource(R.string.addon_details_section_title)) }
            TextButton(onClick = onDismiss) { Text(stringResource(CommonR.string.common_cancel)) }
            Button(onClick = onInstall, enabled = !installed && !status.isBusy) {
                Text(stringResource(if (installed) R.string.addon_status_installed else CommonR.string.common_install))
            }
        }
    }
}

/**
 * [addon]'s theme with its pictures written out to the cache, or null when it
 * could not be fetched or read. Read the way installing it reads it, so what is
 * tried on is what would be installed. Blocking; call on IO.
 */
private fun readStoreTheme(context: Context, addon: ShelfAddon): ThemeSpec? = runCatching {
    val payload = AddonDownloadManager.fetchPayload(addon.manifestUrl, addon.entry, context.cacheDir) ?: return null
    val text = payload.readText()
    val theme = (ClinkTheme.read(text) as? ClinkThemeResult.Converted)?.theme ?: ThemeCodec.decode(text) ?: return null
    // An id of its own: a theme in the store can have the id of one installed,
    // and the pictures are cached by the path the id names.
    val id = "try_" + (addon.key + "_" + addon.entry.version).replace(Regex("[^A-Za-z0-9]"), "_")
    theme.withFreshIds(id).withExtractedImages(File(context.cacheDir, "theme_try"))
}.getOrNull()
