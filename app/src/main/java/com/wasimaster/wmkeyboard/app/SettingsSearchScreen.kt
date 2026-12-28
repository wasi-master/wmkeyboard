package com.wasimaster.wmkeyboard.app

import com.wasimaster.wmkeyboard.core.settings.SettingsHistory
import com.wasimaster.wmkeyboard.core.netlog.OfflineBuild
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.BugReport
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Share
import com.wasimaster.wmkeyboard.app.share.ShareSheetRoute
import android.content.res.Resources
import androidx.annotation.StringRes
import com.wasimaster.wmkeyboard.app.assistant.SettingsAssistantGate
import com.wasimaster.wmkeyboard.core.providers.ProviderCatalog
import com.wasimaster.wmkeyboard.core.providers.ProviderEnv
import com.wasimaster.wmkeyboard.core.providers.ProviderEnvironment
import com.wasimaster.wmkeyboard.core.providers.ProviderTypes
import com.wasimaster.wmkeyboard.core.settings.SettingsDepth
import com.wasimaster.wmkeyboard.core.settings.ToolbarTool
import com.wasimaster.wmkeyboard.core.settings.availableVoiceEngines
import com.wasimaster.wmkeyboard.core.settings.providerChain
import com.wasimaster.wmkeyboard.core.settings.resolveProviders
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Animation
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Assistant
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Dns
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.VolunteerActivism
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Devices
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Adjust
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Notifications
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.AutoStories
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.DeleteSweep
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Label
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.SentimentSatisfied
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.StickyNote2
import com.wasimaster.wmkeyboard.core.icons.symbols.automirrored.outlined.ArrowBack
import com.wasimaster.wmkeyboard.core.icons.symbols.automirrored.outlined.Article
import com.wasimaster.wmkeyboard.core.icons.symbols.automirrored.outlined.Rule
import com.wasimaster.wmkeyboard.core.icons.symbols.automirrored.outlined.Chat
import com.wasimaster.wmkeyboard.core.icons.symbols.automirrored.outlined.TextSnippet
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.AdsClick
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.AutoAwesome
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Autorenew
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.HighlightAlt
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.History
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Psychology
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Home
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Handyman
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Hub
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Collections
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Phone
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.PhotoLibrary
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.FileOpen
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.PieChart
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Memory
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.QueryStats
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Wallpaper
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Accessibility
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.AspectRatio
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Close
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.ContentPaste
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Contrast
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Numbers
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.OpenWith
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Reorder
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Add
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.EmojiEmotions
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Extension
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Gavel
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.GridOn
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Image
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Info
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Key
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.NetworkCheck
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Keyboard
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Language
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Palette
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.DataSaverOn
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Save
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Checklist
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Public
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Schedule
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Sync
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Search
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Fingerprint
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Mic
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Security
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.TextFields
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.TouchApp
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Tune
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Extension as ExtensionIcon
import com.wasimaster.wmkeyboard.core.settings.Extension
import com.wasimaster.wmkeyboard.core.settings.extensionsResolved
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.ViewAgenda
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Tag
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.VisibilityOff
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.VolunteerActivism
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Widgets
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.MusicNote
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.VerticalSplit
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.TextButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import kotlin.math.min
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.animation.EnterExitState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.common.R as CommonR
import com.wasimaster.wmkeyboard.core.icons.IconSlots
import com.wasimaster.wmkeyboard.core.icons.SymbolIcons
import com.wasimaster.wmkeyboard.core.ui.toolAccentPaint
import com.wasimaster.wmkeyboard.ime.ui.SlotIcon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.withContext
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Abc
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Gesture
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Shield
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.SpaceBar
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Swipe
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Password
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Lightbulb
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Sort
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Spellcheck
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Shortcut
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.SmartButton
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Preview
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Vibration
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.ViewDay
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.FormatSize
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.GridView
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Interests
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Apps
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.MoreHoriz
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Dashboard
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.RoundedCorner
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Timer
import com.wasimaster.wmkeyboard.core.icons.symbols.automirrored.outlined.Backspace
import androidx.compose.foundation.lazy.rememberLazyListState
import com.wasimaster.wmkeyboard.core.ui.DisabledReason
import com.wasimaster.wmkeyboard.core.ui.RailBucket
import com.wasimaster.wmkeyboard.core.ui.ScrollRailBox
import com.wasimaster.wmkeyboard.core.ui.rememberScrollRailState

/**
 * The setting the user picked out of search, remembered just long enough for
 * its destination screen to compose and flash it.
 *
 * A plain object rather than a nav argument because the row composables that
 * do the flashing sit far below the NavHost and are shared by every screen —
 * threading an argument down to all ~200 call sites would mean touching all
 * of them, while this needs only the six row helpers to read it.
 */
internal object SettingsHighlight {
    /**
     * The string resource of the row to flash, or 0 when nothing is pending.
     *
     * A resource id rather than the drawn words: the index and the addon
     * screens both name a row before the row is composed, and the words differ
     * in every language while the id does not.
     */
    @get:StringRes
    var target: Int by mutableIntStateOf(0)
        private set

    /**
     * The list entries to flash, named by whatever id the screen holding them
     * uses — a theme or layout id, a pack id, a dictionary file path.
     *
     * A resource id cannot name one of these: they are the user's own things,
     * and no two installations have the same set. A row's title cannot either,
     * because two installed addons may well share a name. So an addon's Use
     * button hands over the local handle its install produced
     * ([com.wasimaster.wmkeyboard.core.addons.InstalledAddon.localRef]) and the
     * owning screen matches on it.
     *
     * A set, not one id: a snippet pack installs several snippets at once and
     * all of them are what the user just downloaded.
     */
    var targetItems: Set<String> by mutableStateOf(emptySet())
        private set

    /**
     * Bumped on every request.
     *
     * A screen being torn down clears any highlight it is leaving behind, so
     * that one which found no matching row doesn't flash something unrelated
     * later. But a settings screen can also *arm* a highlight on its way out —
     * an addon's Use button does exactly that — and then it would wipe its own
     * request a frame after making it. Comparing this against the value the
     * screen saw when it opened tells the two apart.
     */
    var serial: Int by mutableIntStateOf(0)
        private set

    /**
     * False until one of the flashing rows has scrolled itself into view.
     *
     * Several rows can match one request, and every one of them asking to be
     * brought into view would leave whichever was placed last on screen. The
     * first to claim it wins, which in a top-to-bottom composition is the
     * topmost — where the eye already is.
     */
    private var scrollClaimed = false

    /**
     * True when the row should land in the middle of the page rather than at
     * whichever edge is nearest. The new settings walk asks for it: its bar
     * covers the bottom of every screen, which is exactly where the nearest
     * edge leaves a row that was below the fold.
     */
    var centre: Boolean = false
        private set

    fun request(@StringRes titleRes: Int, centre: Boolean = false) {
        target = titleRes
        targetItems = emptySet()
        this.centre = centre
        scrollClaimed = false
        awaitingArrival = true
        serial++
    }

    /**
     * Flashes the entries named by [keys], falling back to the row [titleRes]
     * names when the screen turns out not to list any of them.
     */
    fun requestItems(keys: Collection<String>, @StringRes titleRes: Int = 0) {
        target = titleRes
        targetItems = keys.filter { it.isNotBlank() }.toSet()
        centre = false
        scrollClaimed = false
        awaitingArrival = true
        serial++
    }

    /**
     * For a link to a whole screen: nothing to flash, but the screen opens with
     * every row the settings depth would hide; see [DepthReveal].
     */
    fun requestScreen() {
        awaitingArrival = true
        serial++
    }

    /** True while a row or entry is waiting to be flashed. */
    val pending: Boolean get() = target != 0 || targetItems.isNotEmpty()

    /**
     * Set by a request and taken by the screen it sent the user to, so one
     * arrival opens one screen's hidden rows and not those of the next screen
     * opened while the flash is still running.
     */
    private var awaitingArrival = false

    /** True once per request, for the screen the user landed on. */
    fun takeArrival(): Boolean {
        val arrived = awaitingArrival
        awaitingArrival = false
        return arrived
    }

    /** True for the one row that gets to scroll itself into view. */
    fun claimScroll(): Boolean {
        if (scrollClaimed) return false
        scrollClaimed = true
        return true
    }

    /** True once some row has scrolled itself into view for this request. */
    fun scrollTaken(): Boolean = scrollClaimed

    fun clear() {
        target = 0
        targetItems = emptySet()
        centre = false
        awaitingArrival = false
    }

    /** Clears only if nothing new was requested since [serialAtEntry]. */
    fun clearIfUnchanged(serialAtEntry: Int) {
        if (serial == serialAtEntry) clear()
    }

    /**
     * Keeps a highlight standing instead of pulsing it once, untinted, and
     * names it [HIGHLIGHT_TAG] for a test to find.
     *
     * Only the docs screenshot run sets this (app/src/docShots): it marks the
     * setting a page is about, and a pulse that has already faded by the time
     * the frame is captured marks nothing. Never set in the app.
     */
    var hold: Boolean = false

    /** The test tag a held highlight carries; see [hold]. */
    const val HIGHLIGHT_TAG = "settingHighlight"
}

/**
 * Where a list screen should be standing the next time it is composed, armed by
 * the screen itself on its way out.
 *
 * Navigation keeps a route's saveable state while it sits on the back stack, so
 * coming back from an addon's page or a language's page *usually* restores the
 * scroll position on its own. It stops being reliable the moment the content
 * measures shorter on the first frame than it did on the last — a catalogue
 * whose cards grow as their screenshots decode is exactly that shape, and a
 * scroll offset past the end of a half-built page is clamped to what fits.
 * Naming the entry instead of an offset survives it.
 *
 * Not [SettingsHighlight]: coming back to where you were is not the same event
 * as being sent somewhere, and it must not flash. It is also keyed by route, so
 * an anchor left by one screen can never be consumed by another.
 *
 * A plain map rather than Compose state — the only reader is a `remember` at
 * screen entry, and nothing re-reads it as it changes.
 */
internal object ReturnAnchor {
    private val pending = HashMap<String, String>()

    /** Called as the screen navigates away, naming the entry being opened. */
    fun arm(route: String, key: String) {
        if (key.isNotBlank()) pending[route] = key
    }

    /** Reads [route]'s anchor and forgets it, so it is used exactly once. */
    fun take(route: String): String? = pending.remove(route)
}

/**
 * Set while a group composes one of its hidden rows only to learn whether it
 * is the row the new settings walk is pointing at; see [peekHiddenRows]. A row
 * composed this way reports a match and draws nothing.
 */
internal val LocalHighlightProbe = compositionLocalOf<(() -> Unit)?> { null }

/**
 * True for a row another setting is hiding that the new settings walk has
 * drawn anyway: dimmed and closed to touch; see [peekHiddenRows].
 */
internal val LocalRowPeeked = compositionLocalOf { false }

/**
 * Wraps a settings row so it scrolls itself into view and pulses once when it
 * is the setting the user searched for.
 *
 * Pass [highlightKey], the string resource of the row's own name, and the match
 * is on the resource: exact, and the same in every language. A row that only
 * has its drawn [title] is matched on the words instead, against the target id
 * resolved through the same resources, which is as unique as a title is within
 * one screen — the only scope where two rows are ever composed at the same
 * time.
 *
 * A row with neither is a row nothing can match on. It still gets the wrapper,
 * so that a group which names itself only once it has content ("Repositories")
 * keeps its children's state when the name appears. Branching on the title
 * around [content] instead would move the slot and discard everything inside.
 */
@Composable
internal fun HighlightableRow(
    title: String?,
    @StringRes highlightKey: Int = 0,
    /**
     * True for a whole section rather than one row. A group and a row inside it
     * can both answer to the same name, and then the row is the better answer —
     * see [HighlightFrame].
     */
    coarse: Boolean = false,
    /**
     * Why the row is greyed out, or null while it is usable: the long press
     * then opens with it (see [settingLinkHold]). The row's own `enabled` is
     * what decides, so callers pass this only while it is off.
     */
    disabledReason: DisabledReason? = null,
    /**
     * The row's explanation, the one its "?" opens. At the Simple depth the
     * "?" is not drawn ([RowExtras]), and the long press offers it as "What is
     * this?" instead; at any other depth the button is on the row and this
     * is not read.
     */
    info: String? = null,
    /** The level the depth would need to show this row, when it is here only for a [DepthReveal]. */
    revealedAt: SettingLevel? = LocalRevealedLevel.current,
    content: @Composable () -> Unit,
) {
    val target = SettingsHighlight.target
    val requested = when {
        target == 0 -> false
        highlightKey != 0 -> highlightKey == target
        title == null -> false
        else -> title == stringResource(target)
    }
    val probe = LocalHighlightProbe.current
    if (probe != null) {
        if (requested && !coarse) SideEffect { probe() }
        return
    }
    // Sent here, to a row the depth would have hidden: the notice on the screen
    // names the depth that would keep it.
    if (requested && revealedAt != null) {
        val depthReveal = LocalDepthReveal.current
        SideEffect { depthReveal?.landedOn = revealedAt }
    }
    // A row greyed out by another setting (a switch it waits on, a theme
    // layout that pins it: a reason that names a setting) is not drawn at
    // all unless Show switched-off settings is on, the same choice as for a row whose switch is off. A row
    // the user was sent to is drawn regardless, so a search or a link still
    // lands somewhere. Each named row tells its group whether it is drawn, so
    // an entry left with nothing in it leaves no card or gap ([RowSlot]).
    val depthControl = LocalSettingsDepth.current
    val arrived = LocalDepthReveal.current?.arrived ?: SettingsHighlight.pending
    val disabledHides = !coarse && !disabledReason?.setting.isNullOrEmpty() && !requested &&
        !depthControl.switchedOffRows && !arrived
    // A row the user hid themselves (prototype #hide, see SettingsHidden.kt):
    // left out of the long list, but drawn in place while a search or a link
    // has arrived here, the same reveal a row above the depth gets. The link is
    // built exactly as the hold menu stores it — links.target(...) then rowLink
    // — so the stored link and this one always match, whatever the row (its own
    // resource or only a drawn title, on a named screen or not). The whole thing
    // is skipped until something is actually hidden, so an ordinary screen pays
    // nothing: the search index target() might build stays unbuilt until then.
    val hidden = LocalSettingsHidden.current
    val hideLinks = LocalSettingLinks.current
    val hideRoute = currentLinkRoute()
    val hideLink = remember(hidden, hideLinks, hideRoute, title, highlightKey) {
        if (hidden == null || hidden.links.isEmpty() || hideLinks == null) {
            null
        } else {
            hideLinks.target(hideRoute, title, highlightKey)?.let { SettingsFavourites.rowLink(it) }
        }
    }
    val userHidden = !coarse && !requested && !arrived &&
        hidden != null && hideLink != null && hideLink in hidden.links
    val hides = disabledHides || userHidden
    val slot = if (coarse) null else LocalRowSlot.current
    if (slot != null) {
        DisposableEffect(slot, hides) {
            slot.enter(hides)
            onDispose { slot.leave(hides) }
        }
    }
    if (hides) return
    // The same two names are what a row's link is made of (#646), so the row
    // publishes them for its link button, and a plain row takes the long
    // press here: its link and its place in favourites (#898). A group's
    // heading takes its own, in [SettingsGroup]: the whole group would
    // otherwise answer a hold on any row inside it.
    // A row's name stays one plain text until the row is first pressed; see
    // [RowTouch]. A group's wrapper passes on whatever it sits in, so the rows
    // inside it each keep their own.
    val touch = if (coarse) LocalRowTouch.current else remember { RowTouch() }
    val resources = LocalContext.current.resources
    CompositionLocalProvider(
        LocalRowLinkKey provides RowLinkKey(title, highlightKey),
        LocalRowTouch provides touch,
    ) {
        val bare = depthControl.depth == SettingsDepth.SIMPLE
        val whatIsThis = if (info != null && bare) remember(title, info) { RowInfo(title.orEmpty(), info) } else null
        val hold = if (coarse) null else rememberRowHold(disabledReason, whatIsThis)
        // A row an update brought wears a gold border (#970) until it is
        // tapped, or for a day from when it was first on screen (#1242),
        // whether or not the new settings bar is still up.
        val isNew = !coarse && NewSettings.isNew(highlightKey, title)
        if (isNew) {
            val context = LocalContext.current
            LaunchedEffect(highlightKey, title) { NewSettings.sighted(context, highlightKey, title) }
        }
        // Inside a group card the border takes the card's own corners: the
        // card clips to them, and a rounder end corner cut a 12 dp outline (#1184).
        val newBorderShape = LocalGroupCardShape.current ?: RoundedCornerShape(12.dp)
        HighlightFrame(
            requested = requested,
            rank = if (coarse) HighlightRank.SECTION else HighlightRank.ROW,
            modifier = Modifier
                .then(if (coarse || touch == null) Modifier else Modifier.armRowTouch(touch, highlightKey, resources))
                .then(if (isNew) Modifier.clearsNewOnTap(highlightKey, title) else Modifier)
                .settingLinkHold(hold, disabledReason, whatIsThis)
                .then(if (isNew) Modifier.border(1.5.dp, NewSettingGold, newBorderShape) else Modifier),
        ) {
            if (LocalRowPeeked.current) PeekedContent(content) else content()
            RowHoldMenu(hold)
        }
    }
}

/**
 * A tap on a new row (#1242), not a drag that scrolls past it: seen to, so
 * its gold border goes. Watched on the way down and never consumed, as
 * [armRowTouch] is, so the row's own controls still get the tap.
 */
@Composable
private fun Modifier.clearsNewOnTap(titleRes: Int, title: String?): Modifier {
    val context = LocalContext.current
    return pointerInput(titleRes, title) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            var moved = false
            while (true) {
                val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) moved = true
                if (!change.pressed) {
                    if (!moved) NewSettings.touched(context, titleRes, title)
                    break
                }
            }
        }
    }
}

/**
 * Marks [touch] on the row's first press, watched on the way down and never
 * consumed, so every control inside still gets the whole gesture.
 *
 * Every press also tells the change history which row it was (#1568), by the
 * resource name of [highlightKey], so a change the press makes is filed
 * under the row and the top bar's undo can go back to it. Looked up on the
 * press, not while composing: a page draws dozens of rows and most are never
 * touched.
 */
private fun Modifier.armRowTouch(touch: RowTouch, @StringRes highlightKey: Int, resources: Resources): Modifier =
    pointerInput(touch, highlightKey) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            touch.touched = true
            SettingsHistory.markRow(
                highlightKey.takeIf { it != 0 }?.let { runCatching { resources.getResourceEntryName(it) }.getOrNull() },
            )
        }
    }

/**
 * A row drawn only because the new settings walk pointed at it: the setting
 * that would show it is off. Dimmed like a disabled row, and its controls are
 * out of reach behind a [RowShield], since its switch or slider would change
 * something that has no effect until that other setting allows it. The gold
 * border stays at full strength around it.
 */
@Composable
private fun PeekedContent(content: @Composable () -> Unit) {
    Box(Modifier.semantics { disabled() }) {
        Box(Modifier.alpha(0.38f)) { content() }
        RowShield()
    }
}

/**
 * Laid over a greyed-out row as the last child of a [Box] around it, so the
 * controls underneath never see a touch: a pointer goes to the topmost sibling
 * it lands on, not to the ones beneath. Nothing is consumed, so the list the
 * row sits in still scrolls with a drag that starts on it, and a long press
 * watched by a wrapper outside the Box (a peeked row's hold menu) still fires.
 */
@Composable
internal fun BoxScope.RowShield() {
    Box(
        Modifier
            .matchParentSize()
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) awaitPointerEvent()
                }
            },
    )
}

/**
 * How precisely a wrapper names what the user asked for. The narrowest match on
 * screen is the one that scrolls and pulses; see [HighlightFrame].
 */
private enum class HighlightRank(val settleMillis: Long) {
    /** One entry of a list, matched on the screen's own id for it. */
    ITEM(80),

    /** One row, matched by name. */
    ROW(200),

    /** A whole named section. */
    SECTION(320),
}

/**
 * [HighlightableRow] for one entry of a list the user owns — an installed theme,
 * layout, pack or word list — matched on the screen's own id for it rather than
 * on a string resource.
 *
 * This is the other half of an addon's Use button: the section anchor lands the
 * user on the right screen, and this puts them in front of the thing they just
 * installed, which on a screen listing thirty fonts is the whole of the answer.
 */
@Composable
internal fun HighlightableItem(key: String, content: @Composable () -> Unit) {
    HighlightFrame(
        requested = key.isNotEmpty() && key in SettingsHighlight.targetItems,
        rank = HighlightRank.ITEM,
        content = content,
    )
}

/**
 * [HighlightableItem] for a card that stands for several ids at once — a theme
 * family's card answers for every variant in it, so a deep link naming a
 * variant still lands somewhere visible.
 */
@Composable
internal fun HighlightableItem(keys: List<String>, content: @Composable () -> Unit) {
    HighlightFrame(
        requested = keys.any { it.isNotEmpty() && it in SettingsHighlight.targetItems },
        rank = HighlightRank.ITEM,
        content = content,
    )
}

/**
 * Scrolls its content into view once, without flashing it.
 *
 * For "you were already here": the current selection in a picker, the entry a
 * screen was opened from. A pulse says *this is the thing you asked for*, and
 * spending it every time a dialog opens on its own default would leave it
 * meaning nothing when a search result or an addon actually needs it.
 */
@Composable
internal fun ScrollAnchor(active: Boolean, content: @Composable () -> Unit) {
    val requester = remember { BringIntoViewRequester() }
    LaunchedEffect(active) {
        if (!active) return@LaunchedEffect
        // One frame's grace so the row has been placed before we scroll to it.
        delay(80)
        requester.bringIntoView()
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .bringIntoViewRequester(requester),
    ) {
        content()
    }
}

/**
 * The scroll-and-pulse itself, shared by the highlight wrappers.
 *
 * One request routinely matches at more than one size: an addon names both the
 * section that owns its kind and the entry it installed, and a group can carry
 * the same name as a row inside it. The narrowest match is the right answer —
 * landing on the font you installed beats landing on the words "Installed
 * fonts" — so each rank waits a little longer than the one below it and stands
 * down once something narrower has taken the screen. Flashing all of them would
 * pulse twice and scroll to whichever happened to be placed last.
 */
@Composable
private fun HighlightFrame(
    requested: Boolean,
    rank: HighlightRank,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    var flashing by remember { mutableStateOf(false) }
    val requester = remember { BringIntoViewRequester() }
    val scroll = LocalScreenScroll.current
    val nav = LocalNavAnimatedScope.current
    // Where the row sits, tracked only while it is being held in view. Its
    // own effect, since the flash's ends when the request is consumed.
    var holds by remember { mutableIntStateOf(0) }
    var holding by remember { mutableStateOf(false) }
    var top by remember { mutableFloatStateOf(0f) }
    // The row's height, read only when it is brought into view; a plain box so
    // a resize recomposes nothing.
    val height = remember { IntArray(1) }
    // Taken when the row claims the scroll: the request is cleared after the
    // flash, while the hold below still has a second or so to run.
    val centred = remember { BooleanArray(1) }
    val bring: suspend () -> Unit = {
        // The new settings card floats over the foot of the page (#1348): the
        // part of the viewport it covers is not view, so the row is centred
        // in what is left above it, and never brought in under it.
        val bar = NewSettings.barHeight.toFloat()
        val viewport = (scroll?.viewportSize ?: 0) - bar.toInt()
        val h = height[0]
        if (centred[0] && viewport > h && h > 0) {
            // A viewport-tall box with the row at its middle: the scroll that
            // fits all of it in view is the one that centres the row. Near
            // either end of the page the scroll stops short, as it should.
            val above = (viewport - h) / 2f
            requester.bringIntoView(Rect(0f, -above, 1f, h + above + bar))
        } else if (bar > 0f && h > 0) {
            requester.bringIntoView(Rect(0f, 0f, 1f, h + bar))
        } else {
            requester.bringIntoView()
        }
    }
    LaunchedEffect(holds) {
        if (holds > 0) holdInView(bring, scroll, { holding = it }) { top }
    }
    val color by animateColorAsState(
        targetValue = if (flashing && !SettingsHighlight.hold) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
        else Color.Transparent,
        animationSpec = tween(durationMillis = 320),
        label = "settingHighlight",
    )
    LaunchedEffect(requested) {
        // Also the path out of a flash that the *first* matching row ended by
        // clearing the request: without it this one would keep its tint for as
        // long as the screen lives.
        if (!requested) {
            flashing = false
            return@LaunchedEffect
        }
        // A frame's grace so the row has been placed before we scroll to it,
        // plus however long this rank owes the narrower ones.
        delay(rank.settleMillis)
        // The screen a request navigates away from is still sliding out
        // (NavTransitionMs) when this fires, and it may list the same row: the
        // new settings walk's steps replace a page with one that shares rows.
        // Claiming the scroll there scrolled a page on its way off screen and
        // left the arriving one at its top.
        if (nav?.transition?.targetState == EnterExitState.PostExit) return@LaunchedEffect
        if (rank != HighlightRank.ITEM && SettingsHighlight.scrollTaken()) return@LaunchedEffect
        if (SettingsHighlight.claimScroll()) {
            centred[0] = SettingsHighlight.centre
            bring()
            holds++
        }
        flashing = true
        if (SettingsHighlight.hold) return@LaunchedEffect
        delay(1400)
        flashing = false
        // Consumed: a later visit to the same screen must not flash again.
        SettingsHighlight.clear()
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .bringIntoViewRequester(requester)
            .onSizeChanged { height[0] = it.height }
            .then(if (holding) Modifier.onGloballyPositioned { top = it.positionInRoot().y } else Modifier)
            .then(if (flashing && SettingsHighlight.hold) Modifier.testTag(SettingsHighlight.HIGHLIGHT_TAG) else Modifier)
            .background(color),
    ) {
        content()
    }
}

/**
 * Keeps a row the user was sent to on screen while the page settles under it
 * (#904). The first scroll lands before the page is finished: groups above
 * still waiting their turn to compose stand in as skeletons of a guessed
 * height, and rows that appear once a setting has loaded push everything
 * down, so a row scrolled to at once was carried off screen a moment later.
 * For [HighlightHoldMs], every move of the row brings it back, until the user
 * drags the page themselves. [setHolding] switches the position tracking on
 * for exactly that long; [top] reads where it last saw the row.
 */
private suspend fun holdInView(
    bring: suspend () -> Unit,
    scroll: ScrollState?,
    setHolding: (Boolean) -> Unit,
    top: () -> Float,
) {
    setHolding(true)
    try {
        withTimeoutOrNull(HighlightHoldMs) {
            coroutineScope {
                val follow = launch {
                    snapshotFlow(top).drop(1).collect { bring() }
                }
                // The user's own drag is where they want to be.
                scroll?.interactionSource?.interactions?.first { it is DragInteraction.Start }
                    ?: awaitCancellation()
                follow.cancel()
            }
        }
    } finally {
        setHolding(false)
    }
}

/** How long a row the user was sent to is held in view; see [holdInView]. */
private const val HighlightHoldMs = 3_000L

/**
 * Full-screen search over every setting. Results carry their breadcrumb, and
 * tapping one opens the owning screen with the row flashed.
 */
/**
 * The glyph each destination is drawn with, keyed by route — the settings
 * home's own icons, extended to the screens that hang off it. A result
 * therefore looks like the row it will take you to, and the screens all share
 * an icon with their rows.
 *
 * Tool routes are absent on purpose: those draw the tool's own icon, which
 * the user can replace with an icon pack.
 */
internal object SettingsRouteIcons {
    // Builders rather than built vectors, for the same reason as
    // [SettingsRowIcons]: this table used to materialise every glyph in it
    // the first time any row in this file composed.
    private val map: Map<String, () -> ImageVector> = mapOf(
        "typing" to { Icons.Outlined.Keyboard },
        "typing/corrections" to { Icons.Outlined.Spellcheck },
        "typing/writing" to { Icons.Outlined.Abc },
        "typing/suggestions" to { Icons.Outlined.Lightbulb },
        "typing/autopilot" to { Icons.Outlined.AdsClick },
        "typing/octopus" to { Icons.Outlined.Keyboard },
        "typing/chips" to { Icons.Outlined.AutoAwesome },
        "typing/codes" to { Icons.Outlined.Password },
        "typing/gestures" to { Icons.Outlined.Gesture },
        "typing/gestures/glide" to { Icons.Outlined.Gesture },
        "typing/gestures/glide/checkup" to { Icons.Outlined.QueryStats },
        "typing/gestures/spacebar" to { Icons.Outlined.SpaceBar },
        "typing/gestures/flicks" to { Icons.Outlined.Swipe },
        "typing/hardware" to { SymbolIcons.KeyboardExternalInput },
        "keypress" to { Icons.Outlined.TouchApp },
        "keypress/haptics" to { Icons.Outlined.Vibration },
        "keypress/popup" to { Icons.Outlined.Preview },
        "keypress/shortcuts" to { Icons.Outlined.Shortcut },
        "keypress/delete" to { Icons.AutoMirrored.Outlined.Backspace },
        "keypress/alternates" to { Icons.Outlined.MoreHoriz },
        "keypress/timing" to { Icons.Outlined.Timer },
        "languages" to { Icons.Outlined.Language },
        "appearance" to { Icons.Outlined.Palette },
        "appearance/keys" to { Icons.Outlined.RoundedCorner },
        "appearance/animations" to { Icons.Outlined.Animation },
        "appearance/toolbar" to { Icons.Outlined.ViewDay },
        "appearance/toolbox" to { Icons.Outlined.Apps },
        "appearance/toolbox/arrange" to { Icons.Outlined.Reorder },
        "themes" to { Icons.Outlined.Palette },
        "themes/modes" to { Icons.Outlined.Contrast },
        "photos" to { Icons.Outlined.Wallpaper },
        "photo_browse" to { Icons.Outlined.PhotoLibrary },
        "photo_library" to { Icons.Outlined.Collections },
        "photo_rotation" to { Icons.Outlined.Autorenew },
        "fonts" to { Icons.Outlined.TextFields },
        "icons" to { Icons.Outlined.Image },
        "layout" to { Icons.Outlined.AspectRatio },
        "layout/size" to { Icons.Outlined.FormatSize },
        "layout/onehanded" to { SymbolIcons.MobileHandLeft },
        "layout/panels" to { Icons.Outlined.Dashboard },
        "layout/numberrow" to { Icons.Outlined.Numbers },
        "layout/arrowrow" to { Icons.Outlined.OpenWith },
        "layout/symbols" to { Icons.Outlined.Tag },
        "layout/bottomrow" to { Icons.Outlined.SpaceBar },
        "keymaps" to { Icons.Outlined.GridOn },
        "rows" to { Icons.Outlined.ViewAgenda },
        "rows/symbol" to { Icons.Outlined.Tag },
        "ai" to { Icons.Outlined.AutoAwesome },
        "ai_actions" to { Icons.Outlined.AutoAwesome },
        "ai_history" to { Icons.Outlined.History },
        "ai_memory" to { Icons.Outlined.Psychology },
        "ai_chat" to { Icons.AutoMirrored.Outlined.Chat },
        "settings_assistant" to { Icons.Outlined.Assistant },
        "ai_mcp" to { Icons.Outlined.Hub },
        "ai_tools" to { Icons.Outlined.Handyman },
        "modes" to { Icons.Outlined.Tune },
        "emoji" to { Icons.Outlined.EmojiEmotions },
        "emoji/panel" to { Icons.Outlined.GridView },
        "emoji/mixes" to { Icons.Outlined.Interests },
        "dynamic_stickers" to { Icons.Outlined.TextFields },
        "kaomoji" to { Icons.Outlined.SentimentSatisfied },
        "kaomoji/faces" to { Icons.Outlined.SentimentSatisfied },
        "kaomoji/tags" to { Icons.Outlined.Label },
        "emojicategories" to { Icons.Outlined.Sort },
        "emojiadded" to { Icons.Outlined.Add },
        "emojikeywords" to { Icons.Outlined.EmojiEmotions },
        "clipboard" to { Icons.Outlined.ContentPaste },
        "clipboard/history" to { Icons.Outlined.History },
        "clipboard/chips" to { Icons.Outlined.ContentPaste },
        "clipboard/rules" to { Icons.Outlined.Shield },
        "voice" to { Icons.Outlined.Mic },
        "expander" to { Icons.AutoMirrored.Outlined.TextSnippet },
        "tools" to { Icons.Outlined.Widgets },
        APP_SHORTCUTS_ROUTE to { Icons.Outlined.Shortcut },
        CustomButtons.ROUTE to { Icons.Outlined.SmartButton },
        "sticker_packs" to { SymbolIcons.Sticker },
        "vocab/packs" to { Icons.Outlined.AutoStories },
        "vocab/lists" to { Icons.Outlined.AutoStories },
        "vocab/review" to { Icons.Outlined.AutoStories },
        "vocab/browse" to { Icons.Outlined.AutoStories },
        "clock" to { Icons.Outlined.Schedule },
        "homeassistant/entities" to { Icons.Outlined.Home },
        "notes" to { Icons.Outlined.StickyNote2 },
        "notes/tags" to { Icons.Outlined.Label },
        "notes/trash" to { Icons.Outlined.DeleteSweep },
        "todo" to { Icons.Outlined.Checklist },
        "plugins" to { Icons.Outlined.Extension },
        "addons" to { Icons.Outlined.Extension },
        "accessibility" to { Icons.Outlined.Accessibility },
        "privacy" to { Icons.Outlined.Security },
        "permissions" to { Icons.Outlined.Key },
        "network_activity" to { Icons.Outlined.NetworkCheck },
        "applock" to { Icons.Outlined.Fingerprint },
        "home" to { Icons.Outlined.Home },
        "automation" to { Icons.Outlined.Checklist },
        "datasaver" to { Icons.Outlined.DataSaverOn },
        "servers" to { Icons.Outlined.Dns },
        "notifications" to { Icons.Outlined.Notifications },
        "selection_macros" to { Icons.Outlined.HighlightAlt },
        "selection_macros/actions" to { Icons.Outlined.Checklist },
        "selection_macros/ai" to { Icons.Outlined.AutoAwesome },
        "selection_macros/icons" to { Icons.Outlined.Interests },
        "selection_macros/zones" to { Icons.Outlined.Public },
        "advanced" to { Icons.Outlined.Tune },
        "extensions" to { Icons.Outlined.ExtensionIcon },
        // One bundle's page wears the bundle's own glyph; see ExtensionsScreen.kt.
        *Extension.entries.map { extensionRoute(it) to { extensionIcon(it) } }.toTypedArray(),
        FloatingButtonRoute to { Icons.Outlined.Adjust },
        ShareSheetRoute to { Icons.Outlined.Share },
        "backup" to { Icons.Outlined.Save },
        "backup/auto" to { Icons.Outlined.Schedule },
        "backup/sync" to { Icons.Outlined.Sync },
        "backup/history" to { Icons.Outlined.History },
        "backup/contents" to { Icons.Outlined.Checklist },
        "about" to { Icons.Outlined.Info },
        "about/top_bar" to { Icons.Outlined.SmartButton },
        "supporters" to { Icons.Outlined.VolunteerActivism },
        "import_hub" to { Icons.Outlined.FileOpen },
        "storage" to { Icons.Outlined.PieChart },
        "resources" to { Icons.Outlined.Memory },
        "tool_dashboard" to { Icons.Outlined.Handyman },
        "provider_credits" to { com.wasimaster.wmkeyboard.core.icons.symbols.PluginSymbols.Savings },
        "debug_info" to { Icons.Outlined.BugReport },
        "feature_libraries" to { Icons.Outlined.Extension },
        "statistics" to { Icons.Outlined.QueryStats },
        "licenses" to { Icons.Outlined.Gavel },
        "debug_log" to { Icons.AutoMirrored.Outlined.Article },
        "dictionary" to { SymbolIcons.Dictionary },
        "customdictionaries" to { SymbolIcons.Dictionary },
        "blacklist" to { Icons.Outlined.VisibilityOff },
        "learnedcorrections" to { Icons.Outlined.Spellcheck },
        "phoneformats" to { Icons.Outlined.Phone },
        "cliprules" to { Icons.AutoMirrored.Outlined.Rule },
        "clipdetects" to { Icons.Outlined.Tag },
        "hwshortcuts" to { SymbolIcons.KeyboardExternalInput },
        "musicapps" to { Icons.Outlined.MusicNote },
        "launchercombos" to { Icons.Outlined.VerticalSplit },
        "launcherappicons" to { Icons.Outlined.Interests },
        "kdeconnect/devices" to { Icons.Outlined.Devices },
        "send/instances" to { Icons.Outlined.Dns },
        "send/history" to { Icons.Outlined.History },
        "files/servers" to { Icons.Outlined.Dns },
        "supporters" to { Icons.Outlined.VolunteerActivism },
    )

    operator fun get(route: String): ImageVector? = map[route]?.invoke()

    // Membership without materialising the glyph, for the index test's sweep.
    operator fun contains(route: String): Boolean = route in map
}

/** The index and the vocabulary the matcher reads, built together off-main. */
private class SettingsSearchCorpus(
    val index: List<SettingsSearchEntry>,
    val vocabulary: SettingsSearchVocabulary,
)

/**
 * The last corpus built, kept while the settings app is in use and keyed by the
 * locales its strings were read in.
 *
 * Coming back from a result used to rebuild it, which left the screen without
 * results for the frame or two the build takes: the list behind the page
 * being popped was placeholders, the result's icon had no row to fly back to,
 * and the rows then arrived late under a stage change. Kept, the results are
 * there on the very first frame of the way back.
 */
private object SearchCorpusCache {
    @Volatile
    private var held: Pair<String, SettingsSearchCorpus>? = null

    fun get(locales: String): SettingsSearchCorpus? = held?.takeIf { it.first == locales }?.second

    fun put(locales: String, corpus: SettingsSearchCorpus) {
        held = locales to corpus
        // Not for the life of the process, which is the keyboard's: once
        // searched, every row carries its match forms and stems, about 2 MB
        // with the vocabulary (estimate). Gone once no screen of the app has
        // been started for half a minute; an open search screen keeps its own.
        com.wasimaster.wmkeyboard.core.util.StartedActivities.onAllStopped("settings.searchCorpus") { held = null }
    }

    /**
     * What the provider lists could hold when search last looked. Finding out
     * takes a while, and the results are a little longer until it is known, so
     * a list come back to started out with other rows than it was left with
     * and its saved position pointed at the wrong one (#1969). Looked at again
     * on every visit; this only fills the wait.
     */
    @Volatile
    var providerEnv: ProviderEnv? = null
}

/**
 * The flight origin a result takes off under: the search screen plus the
 * result's own key.
 *
 * Several results routinely open the same screen — every row on Corrections
 * opens Corrections — and keyed on the screen alone they all carried the same
 * flight key. The heading then matched all of them at once: on the way out the
 * icons of rows nobody tapped were swallowed into it, and on the way back one
 * icon flew home to whichever of them registered first while the rest blinked
 * in at the end. Naming the row makes the tapped one the only match.
 */
private fun searchFlightOrigin(entry: SettingsSearchEntry): String = "search#${entry.key}"

/** How many of the rows opened before are offered under an empty search field. */
private const val RECENT_PICKS_SHOWN = 6

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsSearchScreen(
    settings: LiveSettings,
    onBack: () -> Unit,
    onOpen: (SettingsSearchEntry) -> Unit,
    /** Opens the Settings assistant (#788) with what is typed so far. */
    onAsk: ((String) -> Unit)? = null,
) {
    // Saveable, so the results are still there when the user backs out of a
    // setting that was not the one they were after (#92).
    var query by rememberSaveable { mutableStateOf("") }
    // Built once per context: every entry resolves its own three strings, so
    // rebuilding it on each keystroke would read ~1000 resources a character.
    // Off the main thread as well — those reads used to run during this
    // screen's first composition, which is the middle of its opening
    // animation. Results are empty for the frame or two the build takes,
    // which is less time than reaching for the first key.
    val context = LocalContext.current
    val locales = context.resources.configuration.locales.toLanguageTags()
    val corpus by produceState(SearchCorpusCache.get(locales), context, locales) {
        value = SearchCorpusCache.get(locales) ?: withContext(Dispatchers.Default) {
            val strings = ResourceSearchStrings(context.resources)
            SettingsSearchCorpus(settingsSearchIndex(strings), settingsSearchVocabulary(strings))
                .also { SearchCorpusCache.put(locales, it) }
        }
    }
    // What a provider list can hold on this phone. Finding out loads the
    // voice engines' libraries, so it is read once, off the main thread;
    // until then every kind is offered, or what the last visit found.
    val providerEnv by produceState(SearchCorpusCache.providerEnv) {
        value = withContext(Dispatchers.Default) {
            ProviderEnvironment.current().copy(voiceEngines = availableVoiceEngines())
        }.also { SearchCorpusCache.providerEnv = it }
    }
    val providerLists = settings.watch { it.providers }
    // The index as this phone can open it: no provider it cannot run unless
    // a list has it, and the rows the user added twice or gave a nickname.
    val searchIndex = remember(corpus, providerEnv, providerLists) {
        corpus?.let { c ->
            val current = settings.value
            val env = providerEnv ?: return@let c.index
            val instances = ResourceSearchStrings(context.resources).providerInstanceRows(
                rows = { tool -> current.resolveProviders(tool, env, all = true) },
                subtitle = { _, row -> providerSetupSummary(row).resolve(context) },
            )
            searchableProviderEntries(
                c.index,
                instances,
                runnable = { _, type -> ProviderCatalog.runnable(type, env) },
                // The offline build hides an online service's row from its list
                // ([ProvidersGroup]), so having it listed keeps nothing findable.
                listed = { tool, typeId ->
                    !(OfflineBuild.isThisBuild && ProviderCatalog.hiddenOffline(ProviderTypes.of(typeId))) &&
                        current.providerChain(tool, env).entries.any { it.typeId == typeId }
                },
            )
        }
    }
    // By key, for the picks the history remembers: a provider row picked
    // last time is found again while the user still has it.
    val searchByKey = remember(searchIndex) { searchIndex?.associateBy { it.key }.orEmpty() }
    val picks = remember(context) { SearchPicks(context) }
    // The history this visit ranks by: read when the screen is first opened
    // and held, saved with the screen, through every trip out to a result and
    // back. A pick is still written to disk the moment it is made, but it only
    // reorders the next search. Applied at once it moved the tapped row up the
    // list while the page was leaving — its icon took off from a row in motion
    // — and the user came back to a list in a different order from the one
    // they left (#92 is about coming back to the *same* results).
    var historyText by rememberSaveable { mutableStateOf(picks.history.encode()) }
    val history = remember(historyText) { SearchHistory.decode(historyText) }
    // With the Settings assistant turned off (#830), its result would lead
    // to a row that is not there, and its button to nothing.
    val assistant = settings.watch { SettingsAssistantGate.offered(it) }
    // Likewise the screens and tools of a switched-off bundle (Extensions):
    // a result for one would open the Extensions screen, not the row.
    val extensions = settings.watch { it.extensionsResolved() }
    val results = remember(query, corpus, searchIndex, history, assistant, extensions) {
        corpus?.let { c ->
            val index = SettingsAssistantGate.searchable(searchIndex ?: c.index, assistant).withExtensions(extensions)
            rankSettings(query, index, c.vocabulary, history)
        } ?: SearchResults.EMPTY
    }
    val tokens = remember(query, corpus) {
        corpus?.let { searchTokens(query, it.vocabulary) }.orEmpty()
    }
    val recent = remember(searchByKey, history) {
        history.recent(RECENT_PICKS_SHOWN).mapNotNull(searchByKey::get)
            .filter { assistant || !SettingsAssistantGate.opensAssistant(it) }
    }
    // The pages visited lately (#1317), each as the index's own entry for
    // that screen, so it draws and opens like any result. A page the index
    // has no destination for (a language's page, say) is left out.
    val visitedPages = rememberRecentPages()
    val recentPages = remember(visitedPages, searchIndex, corpus, extensions) {
        val index = (searchIndex ?: corpus?.index)?.withExtensions(extensions) ?: return@remember emptyList()
        val screens = index.filter { it.weight == EntryWeight.SECTION || it.weight == EntryWeight.TOOL }
        val byRoute = screens.groupBy { it.route }.mapValues { (_, entries) ->
            entries.firstOrNull { it.weight == EntryWeight.SECTION } ?: entries.first()
        }
        visitedPages.mapNotNull { page ->
            SettingsDeepLink.parse(page.link)?.route?.let { byRoute[it] }
        }.distinctBy { it.route }.take(RecentPages.SHOWN)
    }
    // Whether this is the screen being come back to from a result rather than
    // opened. A plain array rather than state: it is read once, here, and its
    // only job is to be `true` in the bundle the screen is saved into.
    val visits = rememberSaveable { BooleanArray(1) }
    val returned = remember { visits[0].also { visits[0] = true } }
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val reduceMotion = settings.watch { it.reduceMotion }
    // Only on a fresh search: coming back to results with a query typed, the
    // user wants to read them, not to have the keyboard cover them again. The
    // asking itself is the field's own job — see [focusOncePlaced] — because
    // the field lives in a Scaffold top bar, which is subcomposed a pass later
    // than the screen around it.
    val takeCaret = remember { query.isEmpty() }

    // The path the result draws under itself, put on the trail before the jump
    // so the screen it opens wears the path it really lives at rather than the
    // one step the search screen leaves behind it (#111).
    val trail = LocalSettingsCrumbTrail.current
    val homeTitle = stringResource(CommonR.string.common_settings)

    fun open(entry: SettingsSearchEntry) {
        keyboard?.hide()
        picks.record(query, entry.key)
        (searchIndex ?: corpus?.index)?.let { trail?.seed(settingsCrumbSeed(entry, it, homeTitle)) }
        onOpen(entry)
    }

    // A recent page opens like a result, but is not a pick: nothing was
    // searched for, so there is nothing for the ranking to learn.
    fun openPage(entry: SettingsSearchEntry) {
        keyboard?.hide()
        (searchIndex ?: corpus?.index)?.let { trail?.seed(settingsCrumbSeed(entry, it, homeTitle)) }
        onOpen(entry)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    TextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text(stringResource(R.string.shell_search_hint)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                        trailingIcon = {
                            AnimatedVisibility(
                                visible = query.isNotEmpty(),
                                enter = searchClearEnter(reduceMotion),
                                exit = searchClearExit(reduceMotion),
                            ) {
                                IconButton(onClick = { query = "" }) {
                                    Icon(
                                        Icons.Outlined.Close,
                                        contentDescription = stringResource(
                                            CommonR.string.common_clear,
                                        ),
                                    )
                                }
                            }
                        },
                        // The field is the app bar, so it must not draw one of
                        // its own: no container fill, no indicator line.
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusOncePlaced(focusRequester, enabled = takeCaret),
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(CommonR.string.common_back),
                        )
                    }
                },
                actions = {
                    if (onAsk != null && assistant) {
                        IconButton(onClick = {
                            keyboard?.hide()
                            onAsk(query)
                        }) {
                            Icon(
                                Icons.Outlined.Assistant,
                                contentDescription = stringResource(R.string.settings_assistant_ask),
                            )
                        }
                    }
                },
            )
        },
    ) { padding ->
        // Which of the four pages the screen is showing. An enum rather than
        // the results themselves: the page only changes when the *kind* of
        // answer changes, so a keystroke that turns one result list into
        // another edits the list in place — which is where the rows get to
        // move — instead of replacing the whole page under it.
        val stage = when {
            query.isBlank() -> SearchStage.PICKS
            // The corpus is built off the main thread (a thousand resource
            // reads), so for a frame or two after the screen opens there is
            // nothing to match a query against — which is not the same thing
            // as nothing matching it. Placeholders until it lands, rather than
            // telling the user their words found nothing.
            corpus == null -> SearchStage.LOADING
            results.isEmpty -> SearchStage.EMPTY
            else -> SearchStage.RESULTS
        }
        AnimatedContent(
            targetState = stage,
            transitionSpec = { searchStageTransform(reduceMotion) },
            label = "searchStage",
            modifier = Modifier.padding(padding).fillMaxSize(),
        ) { shown ->
            // The wave is for a list being put on screen. The page shown as
            // the screen is come back to is the list the reader left, standing
            // where they left it, with a result's icon flying home into it —
            // replaying the wave faded and lifted every row under that icon.
            // A stage entered later, by typing, still arrives.
            val arrive = remember { !returned || transition.currentState != EnterExitState.Visible }
            when (shown) {
                SearchStage.PICKS -> RecentPicks(
                    recent = recent,
                    pages = recentPages,
                    settings = settings,
                    reduceMotion = reduceMotion,
                    arrive = arrive,
                    onOpen = ::open,
                    onOpenPage = ::openPage,
                    onClear = {
                        picks.clear()
                        historyText = picks.history.encode()
                    },
                    onClearPages = { RecentPagesStore.get(context).clear() },
                )
                SearchStage.LOADING -> GroupSkeleton(
                    rowCount = SEARCH_SKELETON_ROWS,
                    hasTitle = false,
                )
                SearchStage.EMPTY -> EmptyResults(query)
                SearchStage.RESULTS -> ResultList(
                    query = query,
                    results = results,
                    settings = settings,
                    tokens = tokens,
                    reduceMotion = reduceMotion,
                    arrive = arrive,
                    onOpen = ::open,
                )
            }
        }
    }
}

/** The four pages the search screen swaps between; see [searchStageTransform]. */
private enum class SearchStage { PICKS, LOADING, EMPTY, RESULTS }

/**
 * The ranked results, with the weaker ones under their own heading.
 *
 * Every row carries both of the list's animations: the wave that puts the list
 * on screen the first time, and the placement animation that keeps a row the
 * same row while the query is edited around it. The wave's index runs across
 * both groups and the heading between them, so the list arrives as one thing
 * rather than as two lists that happen to be stacked.
 */
@Composable
private fun ResultList(
    query: String,
    results: SearchResults,
    settings: LiveSettings,
    tokens: List<String>,
    reduceMotion: Boolean,
    arrive: Boolean,
    onOpen: (SettingsSearchEntry) -> Unit,
) {
    val list = rememberLazyListState()
    val rail = rememberScrollRailState(list)
    val reveal = rememberSearchReveal(reduceMotion || !arrive)
    // Back to the top whenever the query changes the results. A keyed lazy
    // list otherwise holds on to its first visible row through a change in the
    // data: delete a letter, the wider search ranks three new rows above the
    // one that was first, and the list keeps that row at the top of the window
    // with the three new ones scrolled out of sight above it. Requested rather
    // than scrolled, so it lands in the same pass that lays the new rows out,
    // and at the top already it moves nothing and the rows still glide.
    // Not on the first composition: coming back from a result, the list is
    // meant to stand where the reader left it. Nor when the same words are
    // ranked again, which happens moments later, once it is known which
    // providers this phone can run: that sent the list to the top just after
    // it had been put back (#1969). A list still at its top stays there.
    val shownResults = remember { arrayOf(results) }
    val shownQuery = remember { arrayOf(query) }
    SideEffect {
        if (shownResults[0] !== results) {
            val typed = shownQuery[0] != query
            shownResults[0] = results
            shownQuery[0] = query
            val atTop = list.firstVisibleItemIndex == 0 && list.firstVisibleItemScrollOffset == 0
            if (typed || atTop) list.requestScrollToItem(0)
        }
    }
    // Two stops rather than an alphabet: the hits are ranked, and
    // what a long result list hides is that a second, weaker set
    // of matches starts somewhere below.
    val mentionsTitle = stringResource(R.string.shell_search_mentions_title)
    // Short enough for the bubble the rail draws beside a finger.
    val hitsStop = stringResource(R.string.shell_search_results_stop)
    val mentionsStop = stringResource(R.string.shell_search_mentions_stop)
    val buckets = remember(results, hitsStop, mentionsStop) {
        if (results.mentions.isEmpty()) {
            emptyList()
        } else {
            listOf(
                RailBucket(hitsStop, 0),
                RailBucket(mentionsStop, results.hits.size),
            )
        }
    }
    ScrollRailBox(
        state = rail,
        modifier = Modifier.fillMaxSize(),
        fadeColor = MaterialTheme.colorScheme.background,
        buckets = buckets,
        // The reader typed to get here. A list that jumps on its
        // own while they are still typing reads as a glitch.
        peek = false,
    ) { rows ->
        LazyColumn(
            state = list,
            modifier = rows.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            itemsIndexed(results.hits, key = { _, it -> it.key }) { index, result ->
                ResultRow(
                    result,
                    settings,
                    tokens,
                    modifier = searchItemMotion(reduceMotion).searchReveal(reveal, index),
                ) { onOpen(result) }
            }
            if (results.mentions.isNotEmpty()) {
                val headingIndex = results.hits.size
                item(key = "mentions") {
                    ResultsHeading(
                        mentionsTitle,
                        modifier = searchItemMotion(reduceMotion)
                            .searchReveal(reveal, headingIndex),
                    )
                }
                itemsIndexed(results.mentions, key = { _, it -> it.key }) { index, result ->
                    ResultRow(
                        result,
                        settings,
                        tokens,
                        modifier = searchItemMotion(reduceMotion)
                            .searchReveal(reveal, headingIndex + 1 + index),
                    ) { onOpen(result) }
                }
            }
        }
    }
}

/** How many placeholder rows stand in for results while the corpus loads. */
private const val SEARCH_SKELETON_ROWS = 6

/**
 * The empty field's screen: the rows this person opened from here before,
 * newest first. A "Clear" beside the heading forgets them all; the ranking
 * then starts over from the words alone.
 *
 * Nothing at all before the first pick is recorded, which is the point — the
 * field above already says what it is for, and a page of instructions is one
 * more thing between the reader and the letter they came here to type.
 */
@Composable
private fun RecentPicks(
    recent: List<SettingsSearchEntry>,
    pages: List<SettingsSearchEntry>,
    settings: LiveSettings,
    reduceMotion: Boolean,
    arrive: Boolean,
    onOpen: (SettingsSearchEntry) -> Unit,
    onOpenPage: (SettingsSearchEntry) -> Unit,
    onClear: () -> Unit,
    onClearPages: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val reveal = rememberSearchReveal(reduceMotion || !arrive)
    // A page opened from search is a pick as well as a visit: listed once,
    // with the pages, since two rows of one result would also share the
    // result's flight key.
    val picked = remember(recent, pages) { recent.filterNot { pick -> pages.any { it.key == pick.key } } }
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        // The pages visited lately (#1317), over the settings searched for.
        if (pages.isNotEmpty()) {
            item(key = "pages") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = searchItemMotion(reduceMotion)
                        .searchReveal(reveal, 0)
                        .fillMaxWidth(),
                ) {
                    ResultsHeading(stringResource(R.string.shell_search_recent_pages_title), Modifier.weight(1f))
                    TextButton(onClick = onClearPages) { Text(stringResource(CommonR.string.common_clear)) }
                }
            }
            itemsIndexed(pages, key = { _, it -> "page:" + it.key }) { index, entry ->
                ResultRow(
                    entry,
                    settings,
                    emptyList(),
                    modifier = searchItemMotion(reduceMotion).searchReveal(reveal, index + 1),
                ) { onOpenPage(entry) }
            }
        }
        if (picked.isEmpty()) return@LazyColumn
        // The wave carries on from the pages above, rather than starting over.
        val after = if (pages.isEmpty()) 0 else pages.size + 1
        item(key = "recent") {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = searchItemMotion(reduceMotion)
                    .searchReveal(reveal, after)
                    .fillMaxWidth(),
            ) {
                ResultsHeading(stringResource(R.string.shell_search_recent_title), Modifier.weight(1f))
                TextButton(onClick = onClear) { Text(stringResource(CommonR.string.common_clear)) }
            }
        }
        itemsIndexed(picked, key = { _, it -> it.key }) { index, entry ->
            ResultRow(
                entry,
                settings,
                emptyList(),
                modifier = searchItemMotion(reduceMotion).searchReveal(reveal, after + index + 1),
            ) { onOpen(entry) }
        }
    }
}

/** The small heading over a group of results, in the accent the crumbs use. */
@Composable
private fun ResultsHeading(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(start = 4.dp, top = 16.dp, bottom = 4.dp),
    )
}

@Composable
private fun ResultRow(
    entry: SettingsSearchEntry,
    settings: LiveSettings,
    tokens: List<String>,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val title = remember(entry.title, tokens) { highlightTitle(entry.title, tokens) }
    // The result's glyph is the glyph of the screen it opens — the same tile,
    // the same accent — so it flies into that screen's heading instead of the
    // page appearing from nowhere. The row's own title is a setting's name and
    // stays where it is: the heading is the screen's name, not the setting's.
    val origin = searchFlightOrigin(entry)
    val open = {
        FlightOrigin.leaving(origin)
        onClick()
    }
    androidx.compose.material3.Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier.fillMaxWidth(),
    ) {
        WmRow(
            title = entry.title,
            titleContent = { Text(title) },
            // Gone with the rows' own tiles when "Icons in settings" is off:
            // the result would otherwise be the one tile left in the app.
            leading = if (!LocalIconReveal.current.present) null else {
                {
                    ResultIcon(
                        entry,
                        settings,
                        modifier = Modifier.wmSharedElement(takeOffKey("icon", entry.route, origin)),
                    )
                }
            },
            supporting = {
                Column {
                    if (entry.subtitle.isNotBlank()) Text(entry.subtitle)
                    Text(
                        entry.screen,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            },
            trailing = entry.tool?.takeIf { entry.opensTool }?.let { tool -> { OpenToolButton(tool) } },
            onClick = open,
        )
    }
}

/**
 * Opens a tool from its search result, the way its home-screen icon does
 * ([ToolLaunch.intent]): full screen, or its screen in this app. The row
 * itself still opens the tool's settings page.
 */
@Composable
private fun OpenToolButton(tool: ToolbarTool) {
    val context = LocalContext.current
    TextButton(onClick = { runCatching { context.startActivity(ToolLaunch.intent(context, tool)) } }) {
        Text(stringResource(R.string.tool_open_action))
    }
}

/**
 * The title with the query's words in bold, so a result says why it is here.
 *
 * Matched on the drawn text, lower-cased, not on the normalized form the ranking
 * uses: the two differ only by accents and punctuation, and a word that owes its
 * match to those is simply drawn plain. Three letters or more, so a one-letter
 * query does not speckle every title.
 */
internal fun highlightTitle(title: String, tokens: List<String>): AnnotatedString {
    val lower = title.lowercase()
    val bold = BooleanArray(title.length)
    var any = false
    for (token in tokens) {
        if (token.length < HIGHLIGHT_MIN_LENGTH) continue
        var from = lower.indexOf(token)
        while (from >= 0) {
            for (i in from until min(from + token.length, title.length)) bold[i] = true
            any = true
            from = lower.indexOf(token, from + token.length)
        }
    }
    if (!any) return AnnotatedString(title)
    return buildAnnotatedString {
        append(title)
        var start = -1
        for (i in 0..title.length) {
            val on = i < title.length && bold[i]
            if (on && start < 0) start = i
            if (!on && start >= 0) {
                addStyle(SpanStyle(fontWeight = FontWeight.Bold), start, i)
                start = -1
            }
        }
    }
}

private const val HIGHLIGHT_MIN_LENGTH = 3

/**
 * The icon beside a result, on the same accent tile the home list uses: the
 * tool's own glyph on a tool page — icon pack and accent colour included, so it
 * matches the Tools list — otherwise the icon of the screen it lives on. The
 * magnifier is the fallback for a route with no icon of its own.
 */
@Composable
internal fun ResultIcon(
    entry: SettingsSearchEntry,
    settings: LiveSettings,
    modifier: Modifier = Modifier,
) {
    // A provider itself, rather than a row on its screen, wears its own
    // tile: the logo its list row and its screen show.
    if (entry.weight == EntryWeight.TOOL) {
        val provider = remember(entry.route) {
            providerOfRoute(entry.route)?.let { (_, key) -> ProviderTypes.of(providerKindOf(key)) }
        }
        if (provider != null) {
            ProviderTile(provider, modifier = modifier)
            return
        }
    }
    val tool = entry.tool
    if (tool != null) {
        // The tile's own wash keeps the raw accent; only the glyph inside is
        // darkened, which is what WmIconTile does for a flat accent too.
        val paint = settings.watch { toolAccentPaint(tool, it) }
        val glyph = tileToolPaint(paint)
        WmIconTile(
            accent = paint?.color ?: MaterialTheme.colorScheme.primary,
            brush = paint?.brush,
            modifier = modifier,
        ) {
            SlotIcon(
                IconSlots.forTool(tool),
                contentDescription = null,
                modifier = Modifier.size(WmIconTileGlyph),
                brush = glyph?.brush,
            )
        }
        return
    }
    WmIconTile(
        SettingsRouteIcons[entry.route] ?: Icons.Outlined.Search,
        accent = routeAccent(entry.route),
        modifier = modifier,
    )
}

@Composable
private fun EmptyResults(query: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth()) {
        Spacer(Modifier.height(24.dp))
        CaptionText(stringResource(R.string.shell_search_empty, query))
    }
}
