package com.wasimaster.wmkeyboard.ime.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.wasimaster.wmkeyboard.core.tools.zim.ZimArticle
import com.wasimaster.wmkeyboard.core.ui.stringResource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import com.wasimaster.wmkeyboard.core.icons.symbols.automirrored.outlined.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.wasimaster.wmkeyboard.core.icons.symbols.automirrored.outlined.OpenInNew
import com.wasimaster.wmkeyboard.core.icons.symbols.automirrored.outlined.VolumeUp
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.CloseFullscreen
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Explore
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.OpenInFull
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Stop
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wasimaster.wmkeyboard.common.R as CommonR
import com.wasimaster.wmkeyboard.ime.KeyboardUiState
import com.wasimaster.wmkeyboard.ime.PanelMode
import com.wasimaster.wmkeyboard.ime.R
import com.wasimaster.wmkeyboard.core.netlog.OfflineBuild
import com.wasimaster.wmkeyboard.core.settings.WikiPlace
import com.wasimaster.wmkeyboard.core.tools.WikiProject
import com.wasimaster.wmkeyboard.core.tools.WikiTopic
import com.wasimaster.wmkeyboard.core.tools.WikipediaClient
import com.wasimaster.wmkeyboard.core.tools.zim.ZimLibrary
import com.wasimaster.wmkeyboard.ime.WikiActions
import com.wasimaster.wmkeyboard.ime.WikiUi
import com.wasimaster.wmkeyboard.ime.aichat.AskAiContext
import com.wasimaster.wmkeyboard.ime.ui.kit.PanelHeaderButton
import com.wasimaster.wmkeyboard.ime.ui.kit.PanelHeaderGap
import com.wasimaster.wmkeyboard.ime.ui.kit.PanelHeaderRow

/** Tabs on an open Wikipedia article. */
private enum class WikiTab(@StringRes val labelRes: Int) {
    SUMMARY(R.string.ime_wiki_tab_summary_label),
    LINKS(R.string.ime_wiki_tab_links_label),
    FULL(R.string.ime_wiki_tab_full_label),
}

/**
 * Wikipedia as a full-bleed tool: the search bar in the header next to the
 * way back, and the rows above the keys handed to the article. The query
 * types on the key rows like the other search panels; while it does, the
 * panel collapses to the header.
 */
@Composable
internal fun WikipediaPanelHost(
    state: KeyboardUiState,
    onClose: () -> Unit,
    onQueryTap: () -> Unit,
    onRetry: () -> Unit,
    actions: WikiActions,
    onInsert: (String) -> Unit,
) {
    // An open article can grow the panel up the screen to read in (#348).
    // Panel-local: it resets with the panel, and search results never grow.
    var expanded by rememberSaveable { mutableStateOf(false) }
    val reading = state.wiki is WikiUi.Article && !state.mediaSearchActive
    FullBleedTool(
        state, title = "",
        onClose = onClose,
        // As tall as the screen allows: the FullBleedTool fit cuts it down to
        // the share of the screen a panel may take.
        extraHeight = if (expanded && reading) LocalConfiguration.current.screenHeightDp.dp else 0.dp,
        compact = state.mediaSearchActive,
        compactHeight = FullBleedHeaderHeight,
        headerActions = {
            MediaHeaderSearchBar(
                state = state,
                placeholder = stringResource(R.string.ime_wiki_search_hint),
                activePlaceholder = stringResource(R.string.ime_wiki_search_active_hint),
                onQueryTap = onQueryTap,
            )
            WikiExploreButton(actions)
        },
    ) {
        WikipediaPanel(
            state = state,
            expanded = expanded,
            onExpand = { expanded = !expanded },
            onRetry = onRetry,
            actions = actions,
            onInsert = onInsert,
        )
    }
}

/**
 * Wikipedia in the floating box (#1265): the panel's search bar over the
 * same results and articles. No collapse while the query is typed, since the
 * keys are the keyboard's and not under it, and no growing up the screen,
 * since the box is as big as it was dragged.
 */
@Composable
internal fun WikipediaBoxPanel(
    state: KeyboardUiState,
    onQueryTap: () -> Unit,
    onRetry: () -> Unit,
    actions: WikiActions,
    onInsert: (String) -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        PanelHeaderRow {
            MediaHeaderSearchBar(
                state = state,
                placeholder = stringResource(R.string.ime_wiki_search_hint),
                activePlaceholder = stringResource(R.string.ime_wiki_search_active_hint),
                onQueryTap = onQueryTap,
            )
            WikiExploreButton(actions)
        }
        androidx.compose.foundation.layout.Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            WikipediaPanel(
                state = state,
                expanded = false,
                onExpand = null,
                onRetry = onRetry,
                actions = actions,
                onInsert = onInsert,
            )
        }
    }
}

/**
 * Wikipedia in the tool viewbox: search results, then an article with
 * summary, its outgoing links and the full text — each insertable at the
 * cursor.
 */
@Composable
private fun WikipediaPanel(
    state: KeyboardUiState,
    /** The panel grown up the screen for reading (#348). */
    expanded: Boolean,
    /** Grows or shrinks it; null where there is no growing (the floating box, #1265). */
    onExpand: (() -> Unit)?,
    onRetry: () -> Unit,
    actions: WikiActions,
    onInsert: (String) -> Unit,
) {
    val kb = LocalKbTheme.current
    Column(modifier = Modifier.fillMaxSize()) {
        // Search mode: only the header's query bar shows, keys underneath type into it.
        if (state.mediaSearchActive) return@Column

        when (val wiki = state.wiki) {
            WikiUi.Idle -> WikiMessage(wikiIdleText(state)) {
                ToolPanelChip(stringResource(R.string.ime_wiki_explore_action)) { actions.onExplore() }
            }
            is WikiUi.Explore -> WikiExplorePage(wiki, state.focusedIndex(), actions)
            WikiUi.Loading -> WikiMessage(stringResource(CommonR.string.common_loading))
            is WikiUi.Error -> Column(
                Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    wiki.message,
                    color = kb.secondaryText,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 24.dp),
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ToolPanelChip(stringResource(CommonR.string.common_retry)) { onRetry() }
                    wiki.other?.let { WikiPlaceChip(it, actions.onSearchIn) }
                    if (wiki.exploring) ToolPanelChip(stringResource(R.string.ime_wiki_topics_action)) { actions.onBack() }
                }
            }
            is WikiUi.SearchResults -> {
                if (wiki.results.isEmpty()) {
                    // An offline Wikipedia such as Kiwix may have it (#970).
                    WikiMessage(
                        stringResource(
                            if (wiki.place == WikiPlace.FILES) {
                                R.string.ime_wiki_no_results_files_empty
                            } else {
                                R.string.ime_wiki_no_results_empty
                            },
                            wiki.query,
                        ),
                        lookupWord = wiki.query,
                    ) { wiki.other?.let { WikiPlaceChip(it, actions.onSearchIn) } }
                } else {
                    // Published from inside this branch, so the panel-local tab
                    // state never has to be hoisted to say what is on screen.
                    PanelFocusTarget(
                        panel = PanelMode.WIKIPEDIA,
                        count = wiki.results.size,
                        columns = 1,
                        onActivate = { index ->
                            wiki.results.getOrNull(index)?.let(actions.onOpen)
                        },
                    )
                    val focused = state.focusedIndex()
                    val listState = rememberLazyListState()
                    ScrollFocusIntoView(focused) { listState.animateScrollToItem(it) }
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                    ) {
                        items(wiki.results.size) { index ->
                            val result = wiki.results[index]
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { actions.onOpen(result) }
                                    .focusRing(index == focused, RoundedCornerShape(8.dp))
                                    .padding(horizontal = 6.dp, vertical = 6.dp),
                            ) {
                                Text(
                                    result.title,
                                    color = kb.modifierKeyText,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (result.description.isNotBlank()) {
                                    Text(
                                        result.description,
                                        color = kb.secondaryText,
                                        fontSize = 12.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                        // Last, since the focus ring goes by the results' places in the list.
                        wiki.other?.let { other ->
                            item {
                                Row(Modifier.padding(horizontal = 6.dp, vertical = 8.dp)) {
                                    WikiPlaceChip(other, actions.onSearchIn)
                                }
                            }
                        }
                    }
                }
            }
            is WikiUi.Article -> WikiArticle(
                focusedLink = state.focusedIndex(),
                expanded = expanded,
                onExpand = onExpand,
                wiki = wiki,
                markdownLinks = state.settings.webSearch.wikiLinksMarkdown,
                actions = actions,
                onInsert = onInsert,
            )
        }
    }
}

@Composable
private fun WikiArticle(
    wiki: WikiUi.Article,
    /** The link the hardware focus ring is on, or null in touch mode. */
    focusedLink: Int?,
    /** The panel grown up the screen for reading (#348). */
    expanded: Boolean,
    /** Grows or shrinks it; null where there is no growing (the floating box, #1265). */
    onExpand: (() -> Unit)?,
    markdownLinks: Boolean,
    actions: WikiActions,
    onInsert: (String) -> Unit,
) {
    val kb = LocalKbTheme.current
    var tab by rememberSaveable(wiki.summary.title) { mutableStateOf(WikiTab.SUMMARY) }
    val linkText = remember(wiki.summary, markdownLinks) {
        if (markdownLinks) "[${wiki.summary.title}](${wiki.summary.url})" else wiki.summary.url
    }
    // Ask AI (#352): about a passage, from a long press on the text, or about
    // the whole article from the header chip.
    val askLabel = stringResource(R.string.ime_ask_ai_label_wiki, wiki.summary.title)
    val ask = remember(wiki.summary.title, askLabel) {
        AskAiSource(AskAiContext.wikipediaSource(wiki.summary.title), askLabel)
    }
    // Quote (#348): a selected passage with the article it came from, as a
    // link when links are inserted as markdown, else with the bare address.
    val quoteMarkdown = stringResource(R.string.ime_wiki_quote_markdown)
    val quotePlain = stringResource(R.string.ime_wiki_quote_plain)
    // An article of an offline file names its file, and has an address only
    // when the file gives one (#1589).
    val quoteSaved = stringResource(
        when {
            wiki.summary.url.isBlank() -> R.string.ime_wiki_quote_saved
            markdownLinks -> R.string.ime_wiki_quote_saved_markdown
            else -> R.string.ime_wiki_quote_saved_plain
        },
    )
    val quote = remember(wiki.summary, wiki.source, markdownLinks, quoteMarkdown, quotePlain, quoteSaved) {
        { passage: String ->
            if (wiki.source != null) {
                String.format(quoteSaved, passage.trim(), wiki.summary.title, wiki.source, wiki.summary.url)
            } else {
                String.format(
                    if (markdownLinks) quoteMarkdown else quotePlain,
                    passage.trim(),
                    wiki.summary.title,
                    wiki.summary.url,
                )
            }
        }
    }
    val context = LocalContext.current
    val select: (WikiTab) -> Unit = { wikiTab ->
        tab = wikiTab
        when (wikiTab) {
            WikiTab.LINKS -> if (wiki.links == null) actions.onLoadLinks()
            WikiTab.FULL -> if (wiki.fullText == null) actions.onLoadFull()
            WikiTab.SUMMARY -> {}
        }
    }
    val tabs = WikiTab.entries
    // The picture opened to the panel's size (#1793), in the article's place.
    // The lists' states are held out here so the way back is to the same line.
    var openPicture by remember(wiki.summary.title) { mutableStateOf<ZimArticle.Picture?>(null) }
    val summaryList = key(wiki.summary.title) { rememberLazyListState() }
    val fullList = key(wiki.summary.title) { rememberLazyListState() }
    DisposableEffect(wiki.summary.title) { onDispose { actions.onStopReading() } }

    val viewing = openPicture
    if (viewing != null && wiki.pictureFile != null) {
        ZimPictureViewer(wiki.pictureFile, viewing) { openPicture = null }
        return
    }

    Column(Modifier.fillMaxSize().swipeTabs(tab.ordinal, tabs.size) { select(tabs[it]) }) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (wiki.canGoBack) {
                val back = stringResource(if (wiki.exploring) R.string.ime_wiki_back_topics_desc else R.string.ime_wiki_back_desc)
                IconHint(back) {
                    IconButton(onClick = actions.onBack, modifier = Modifier.size(30.dp)) {
                        Icon(
                            Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = back,
                            tint = kb.toolbarIcon,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
            Text(
                wiki.summary.title,
                color = kb.modifierKeyText,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            // The article read aloud (#1793): the tab in view, which is the
            // whole article once that has been opened.
            val aloud = if (tab == WikiTab.FULL) wiki.fullText.orEmpty() else wiki.summary.extract
            if (aloud.isNotBlank() || wiki.reading) {
                val label = stringResource(if (wiki.reading) R.string.ime_wiki_stop_reading_desc else R.string.ime_wiki_read_aloud_desc)
                IconHint(label) {
                    IconButton(onClick = { actions.onReadAloud(aloud) }, modifier = Modifier.size(30.dp)) {
                        Icon(
                            if (wiki.reading) Icons.Outlined.Stop else Icons.AutoMirrored.Outlined.VolumeUp,
                            contentDescription = label,
                            tint = if (wiki.reading) kb.accent else kb.toolbarIcon,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
            // Read it bigger, here or in the browser (#348).
            if (onExpand != null) {
                IconHint(
                    stringResource(
                        if (expanded) R.string.ime_wiki_shrink_desc else R.string.ime_wiki_expand_desc,
                    ),
                ) {
                    IconButton(onClick = onExpand, modifier = Modifier.size(30.dp)) {
                        Icon(
                            if (expanded) Icons.Outlined.CloseFullscreen else Icons.Outlined.OpenInFull,
                            contentDescription = stringResource(
                                if (expanded) R.string.ime_wiki_shrink_desc else R.string.ime_wiki_expand_desc,
                            ),
                            tint = kb.toolbarIcon,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
            if (wiki.summary.url.isNotBlank()) {
                IconHint(stringResource(R.string.ime_wiki_open_browser_desc)) {
                    IconButton(
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse(wiki.summary.url))
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                )
                            }
                        },
                        modifier = Modifier.size(30.dp),
                    ) {
                        Icon(
                            Icons.AutoMirrored.Outlined.OpenInNew,
                            contentDescription = stringResource(R.string.ime_wiki_open_browser_desc),
                            tint = kb.toolbarIcon,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
        // The tabs, then what can be done with the whole article: Ask AI
        // (#352) and Copy (#348). A row of their own, since the title's row
        // has no room left for five chips on a phone.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // First, where it is in view however narrow the keyboard is (#2023).
            if (wiki.exploring) {
                ToolPanelChip(stringResource(R.string.ime_wiki_another_action)) { actions.onAnother() }
                Spacer(Modifier.width(8.dp))
            }
            for (wikiTab in WikiTab.entries) {
                ToolPanelChip(stringResource(wikiTab.labelRes), selected = tab == wikiTab) { select(wikiTab) }
            }
            Spacer(Modifier.width(8.dp))
            AskAiChip(askLabel) { AskAiContext.wikipedia(wiki.summary, wiki.fullText) }
            CopyTextChip {
                // Formulas written out in Unicode: a text field cannot typeset TeX (#937).
                val text = WikipediaClient.plainMath(
                    (wiki.fullText?.takeIf { it.isNotBlank() } ?: wiki.summary.extract).trim(),
                )
                if (wiki.summary.url.isBlank()) text else text + "\n\n" + wiki.summary.url
            }
            // The article in an offline reader such as Kiwix or Aard 2 (#970).
            LookupAppChip { wiki.summary.title }
        }
        when (tab) {
            WikiTab.SUMMARY -> LazyColumn(
                state = summaryList,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
            ) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ToolPanelChip(stringResource(R.string.ime_wiki_insert_summary_action)) {
                            if (wiki.summary.extract.isNotBlank()) onInsert(wiki.summary.extract)
                        }
                        if (wiki.summary.url.isNotBlank()) {
                            ToolPanelChip(stringResource(R.string.ime_wiki_insert_link_action)) {
                                onInsert(linkText)
                            }
                        }
                        ToolPanelChip(stringResource(R.string.ime_wiki_insert_title_action)) {
                            onInsert(wiki.summary.title)
                        }
                    }
                }
                // The article's first picture, an offline file's (#1775):
                // usually the one at the top of its box.
                val lead = wiki.pictures.firstOrNull()
                if (lead != null && wiki.pictureFile != null) {
                    item { ZimPictureView(wiki.pictureFile, lead) { openPicture = lead } }
                }
                if (wiki.summary.description.isNotBlank()) {
                    item {
                        Text(
                            wiki.summary.description,
                            color = kb.accent,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                }
                item {
                    if (wiki.summary.extract.isBlank()) {
                        Text(
                            stringResource(R.string.ime_wiki_no_summary_empty),
                            color = kb.modifierKeyText,
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    } else {
                        // A long press selects: Ask AI, Copy or Insert (#352).
                        SelectableText(
                            wiki.summary.extract,
                            color = kb.modifierKeyText,
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            modifier = Modifier.padding(top = 4.dp),
                            ask = ask,
                            quote = quote,
                        )
                    }
                }
            }
            WikiTab.LINKS -> when {
                wiki.loadingExtra && wiki.links == null ->
                    WikiMessage(stringResource(R.string.ime_wiki_links_progress))
                wiki.links.isNullOrEmpty() ->
                    WikiMessage(stringResource(R.string.ime_wiki_links_empty))
                else -> {
                    PanelFocusTarget(
                        panel = PanelMode.WIKIPEDIA,
                        count = wiki.links.size,
                        columns = 1,
                        onActivate = { index -> wiki.links.getOrNull(index)?.let(actions.onOpen) },
                    )
                    val focused = focusedLink
                    val listState = rememberLazyListState()
                    ScrollFocusIntoView(focused) { listState.animateScrollToItem(it) }
                    LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                ) {
                    items(wiki.links.size) { index ->
                        val link = wiki.links[index]
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { actions.onOpen(link) }
                                .focusRing(index == focused, RoundedCornerShape(8.dp))
                                .padding(horizontal = 6.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                link.title,
                                color = kb.modifierKeyText,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            ToolPanelChip(stringResource(R.string.ime_wiki_insert_action)) {
                                onInsert(
                                    when {
                                        link.url.isBlank() -> link.title
                                        markdownLinks -> "[${link.title}](${link.url})"
                                        else -> link.url
                                    },
                                )
                            }
                        }
                    }
                }
                }
            }
            WikiTab.FULL -> when {
                wiki.loadingExtra && wiki.fullText == null ->
                    WikiMessage(stringResource(R.string.ime_wiki_full_progress))
                wiki.fullText.isNullOrBlank() ->
                    WikiMessage(stringResource(R.string.ime_wiki_full_error))
                else -> LazyColumn(
                    state = fullList,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                ) {
                    // Paragraph-per-item keeps huge articles scrollable; each
                    // paragraph is insertable on its own with a tap, and a
                    // long press selects out of it (#352).
                    val paragraphs = wiki.fullText.split("\n\n").filter { it.isNotBlank() }
                    // An offline file's pictures, each before the paragraph
                    // it stood before on the page (#1775).
                    val pictureFile = wiki.pictureFile
                    val pictures = if (pictureFile == null) emptyMap() else wiki.pictures.groupBy { it.at }
                    items(paragraphs.size) { index ->
                        val paragraph = paragraphs[index]
                        if (pictureFile != null) pictures[index]?.forEach { p -> ZimPictureView(pictureFile, p) { openPicture = p } }
                        // A paragraph with a formula in it is typeset, the
                        // way a chat answer's maths is (#937); what it
                        // inserts has the formula written out in Unicode.
                        if (WikipediaClient.hasMath(paragraph)) {
                            ChatMarkdown(
                                paragraph,
                                ChatMarkdownColors(text = kb.modifierKeyText, dim = kb.secondaryText, codeBackground = kb.chip),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                fontSize = 13.sp,
                                onBlockTap = { onInsert(WikipediaClient.plainMath(paragraph)) },
                                selectable = true,
                                ask = ask,
                            )
                            return@items
                        }
                        SelectableText(
                            paragraph,
                            color = if (paragraph.startsWith("==")) kb.accent else kb.modifierKeyText,
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            ask = ask,
                            quote = quote,
                            onTap = { onInsert(paragraph) },
                        )
                    }
                    val after = pictures.filterKeys { it >= paragraphs.size }.values.flatten()
                    if (pictureFile != null && after.isNotEmpty()) {
                        item { after.forEach { p -> ZimPictureView(pictureFile, p) { openPicture = p } } }
                    }
                }
            }
        }
    }
}

/**
 * A picture in the whole of the panel (#1793): two fingers or a double tap zoom
 * it, a drag moves it about, the arrow at the top left goes back.
 */
@Composable
private fun ZimPictureViewer(file: String, picture: ZimArticle.Picture, onBack: () -> Unit) {
    val kb = LocalKbTheme.current
    val context = LocalContext.current
    val key = file + "\u0000" + picture.path
    // What the article shows first, then the picture at the size it has in the file.
    val bitmap by produceState(ZimPictures.cached(key), key) {
        withContext(Dispatchers.IO) { ZimPictures.full(context, file, picture.path) }?.let { value = it }
    }
    var scale by remember(key) { mutableFloatStateOf(1f) }
    var offset by remember(key) { mutableStateOf(Offset.Zero) }
    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val back = stringResource(R.string.ime_wiki_picture_back_desc)
            IconHint(back) {
                IconButton(onClick = onBack, modifier = Modifier.size(36.dp)) {
                    Icon(
                        Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = back,
                        tint = kb.toolbarIcon,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Text(
                picture.caption,
                color = kb.secondaryText,
                fontSize = 12.sp,
                lineHeight = 15.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(start = 4.dp),
            )
        }
        val shown = bitmap
        val image = remember(shown) { shown?.asImageBitmap() }
        BoxWithConstraints(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .clipToBounds(),
        ) {
            if (image == null) return@BoxWithConstraints
            val area = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
            val fit = minOf(area.width / image.width, area.height / image.height)
            // Around [at], held so no more of the panel goes empty than the picture leaves at that size.
            fun zoomTo(next: Float, at: Offset, pan: Offset) {
                val to = next.coerceIn(1f, MAX_PICTURE_ZOOM)
                val from = at - Offset(area.width / 2, area.height / 2)
                val moved = from - (from - offset) * (to / scale) + pan
                val slackX = ((image.width * fit * to - area.width) / 2).coerceAtLeast(0f)
                val slackY = ((image.height * fit * to - area.height) / 2).coerceAtLeast(0f)
                scale = to
                offset = Offset(moved.x.coerceIn(-slackX, slackX), moved.y.coerceIn(-slackY, slackY))
            }
            Image(
                image,
                contentDescription = picture.caption.ifEmpty { null },
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(key, area, fit) {
                        detectTapGestures(onDoubleTap = { zoomTo(if (scale > 1f) 1f else DOUBLE_TAP_ZOOM, it, Offset.Zero) })
                    }
                    .pointerInput(key, area, fit) {
                        detectTransformGestures { centroid, pan, zoom, _ -> zoomTo(scale * zoom, centroid, pan) }
                    }
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offset.x
                        translationY = offset.y
                    },
            )
        }
    }
}

private const val MAX_PICTURE_ZOOM = 8f
private const val DOUBLE_TAP_ZOOM = 2.5f

/**
 * One of an offline file's pictures (#1775), with its caption under it. Read
 * from the file off the main thread the first time it comes into view; until
 * then, and for one that cannot be read, nothing takes its place. A tap opens it
 * to the panel's size ([ZimPictureViewer]).
 */
@Composable
private fun ZimPictureView(file: String, picture: ZimArticle.Picture, onOpen: () -> Unit) {
    val kb = LocalKbTheme.current
    val context = LocalContext.current
    val key = file + "\u0000" + picture.path
    val bitmap by produceState(ZimPictures.cached(key), key) {
        if (value == null) value = withContext(Dispatchers.IO) { ZimPictures.load(context, file, picture.path, key) }
    }
    val shown = bitmap ?: return
    val image = remember(shown) { shown.asImageBitmap() }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(
            image,
            contentDescription = picture.caption.ifEmpty { null },
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 180.dp)
                .clip(RoundedCornerShape(6.dp))
                .clickable(onClickLabel = stringResource(R.string.ime_wiki_picture_open_desc), onClick = onOpen),
        )
        if (picture.caption.isNotEmpty()) {
            Text(
                picture.caption,
                color = kb.secondaryText,
                fontSize = 11.sp,
                lineHeight = 14.sp,
                textAlign = TextAlign.Center,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 3.dp, start = 8.dp, end = 8.dp),
            )
        }
    }
}

/**
 * The pictures read so far, so scrolling back up does not read them again.
 * Each is cut down to [MAX_SIDE] pixels on its longer side as it is read: a
 * panel this size has no use for a photo's full size, and the keyboard's
 * memory is the app's too.
 */
private object ZimPictures {
    private const val MAX_SIDE = 720
    /** For the one picture opened to the panel's size: enough to zoom into, and not a whole poster. */
    private const val MAX_FULL_SIDE = 2560
    private const val MAX_BYTES = 12 * 1024 * 1024

    private val cache = object : LruCache<String, Bitmap>(MAX_BYTES) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    fun cached(key: String): Bitmap? = cache.get(key)

    fun clear() = cache.evictAll()

    /** The picture, or null when it cannot be read or drawn. */
    fun load(context: Context, file: String, path: String, key: String): Bitmap? =
        decode(context, file, path, MAX_SIDE)?.also { cache.put(key, it) }

    /** The picture as large as the file has it, up to [MAX_FULL_SIDE]. Not kept: it goes with the viewer. */
    fun full(context: Context, file: String, path: String): Bitmap? = decode(context, file, path, MAX_FULL_SIDE)

    private fun decode(context: Context, file: String, path: String, maxSide: Int): Bitmap? = runCatching {
        val bytes = ZimLibrary.picture(context, file, path)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxSide) sample *= 2
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
    }.getOrNull()
}

/** Lets go of the offline pictures read so far, once the panel is gone; the next look reads them from the file again. */
internal fun trimWikipediaPictures() = ZimPictures.clear()

/** What [project] is called. */
@StringRes
internal fun wikiProjectLabel(project: WikiProject): Int = when (project) {
    WikiProject.WIKIPEDIA -> R.string.ime_wiki_project_wikipedia
    WikiProject.WIKISOURCE -> R.string.ime_wiki_project_wikisource
    WikiProject.WIKIBOOKS -> R.string.ime_wiki_project_wikibooks
    WikiProject.WIKTIONARY -> R.string.ime_wiki_project_wiktionary
}

@StringRes
private fun wikiTopicLabel(topic: WikiTopic): Int = when (topic) {
    WikiTopic.ANY -> R.string.ime_wiki_topic_any
    WikiTopic.POETRY -> R.string.ime_wiki_topic_poetry
    WikiTopic.LOVE_POEMS -> R.string.ime_wiki_topic_love_poems
    WikiTopic.TALES -> R.string.ime_wiki_topic_tales
    WikiTopic.HISTORY -> R.string.ime_wiki_topic_history
    WikiTopic.SCIENCE -> R.string.ime_wiki_topic_science
    WikiTopic.PHILOSOPHY -> R.string.ime_wiki_topic_philosophy
    WikiTopic.MYTHOLOGY -> R.string.ime_wiki_topic_mythology
    WikiTopic.BOOKS -> R.string.ime_wiki_topic_books
    WikiTopic.ART -> R.string.ime_wiki_topic_art
}

/** The header's way into Explore (#2023), beside the search box. */
@Composable
private fun WikiExploreButton(actions: WikiActions) {
    PanelHeaderGap()
    PanelHeaderButton(Icons.Outlined.Explore, stringResource(R.string.ime_wiki_explore_desc)) { actions.onExplore() }
}

/**
 * Explore (#2023): what to pick from along the top, and under it the topics
 * that wiki or file can be asked for. A tap on one opens a page at random.
 */
@Composable
private fun WikiExplorePage(page: WikiUi.Explore, focused: Int?, actions: WikiActions) {
    if (page.collection == null) {
        WikiMessage(stringResource(R.string.ime_wiki_idle_no_files_info))
        return
    }
    PanelFocusTarget(
        panel = PanelMode.WIKIPEDIA,
        count = page.topics.size,
        columns = 1,
        onActivate = { index -> page.topics.getOrNull(index)?.let(actions.onTopic) },
    )
    val shape = LocalKbTheme.current.chipShape()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            for (collection in page.collections) {
                val label = collection.project?.let { stringResource(wikiProjectLabel(it)) } ?: collection.name
                ToolPanelChip(label, selected = collection == page.collection) { actions.onCollection(collection) }
            }
        }
        Text(
            stringResource(R.string.ime_wiki_explore_info),
            color = LocalKbTheme.current.secondaryText,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 6.dp),
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            page.topics.forEachIndexed { index, topic ->
                ToolPanelChip(
                    stringResource(wikiTopicLabel(topic)),
                    modifier = Modifier.focusRing(index == focused, shape),
                ) { actions.onTopic(topic) }
            }
        }
        // Only what the collection can answer is offered, so say why that is so little.
        if (page.topics.size == 1 && !page.looking) {
            Text(
                stringResource(
                    if (page.collection.file != null) R.string.ime_wiki_explore_file_no_topics else R.string.ime_wiki_explore_no_topics,
                ),
                color = LocalKbTheme.current.secondaryText,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
    }
}

/** What the panel says before a search: where one will look (#1589). */
@Composable
private fun wikiIdleText(state: KeyboardUiState): String {
    val context = LocalContext.current
    val changes by ZimLibrary.changes.collectAsState()
    val hasFiles = remember(changes) { ZimLibrary.hasEnabled(context) }
    val search = state.settings.webSearch
    return when {
        search.wikiSource.places(hasFiles, OfflineBuild.isThisBuild).first() == WikiPlace.ONLINE ->
            stringResource(R.string.ime_wiki_idle_info, search.wikiLanguage)
        hasFiles -> stringResource(R.string.ime_wiki_idle_files_info)
        else -> stringResource(R.string.ime_wiki_idle_no_files_info)
    }
}

/** Runs the search again in [place]. */
@Composable
private fun WikiPlaceChip(place: WikiPlace, onSearchIn: (WikiPlace) -> Unit) {
    ToolPanelChip(
        stringResource(
            when (place) {
                WikiPlace.ONLINE -> R.string.ime_wiki_search_online_action
                WikiPlace.FILES -> R.string.ime_wiki_search_files_action
            },
        ),
    ) { onSearchIn(place) }
}

@Composable
private fun WikiMessage(text: String, lookupWord: String? = null, action: @Composable () -> Unit = {}) {
    Column(
        Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text,
            color = LocalKbTheme.current.secondaryText,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 24.dp),
        )
        Row(
            modifier = Modifier.padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            action()
            if (lookupWord != null) LookupAppChip { lookupWord }
        }
    }
}
