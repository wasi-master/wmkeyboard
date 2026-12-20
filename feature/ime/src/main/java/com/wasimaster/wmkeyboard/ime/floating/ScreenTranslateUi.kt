package com.wasimaster.wmkeyboard.ime.floating

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wasimaster.wmkeyboard.core.accessibility.ScreenBox
import com.wasimaster.wmkeyboard.core.accessibility.ScreenPiece
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Close
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.ContentCopy
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Settings
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Translate
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Visibility
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.VisibilityOff
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.core.tools.TranslateClient
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.ime.R
import com.wasimaster.wmkeyboard.ime.ui.KeyboardThemeProvider
import com.wasimaster.wmkeyboard.ime.ui.arrangeTranslateLanguages
import kotlin.math.ceil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.wasimaster.wmkeyboard.common.R as CommonR

/** How far Translate the screen (#1592) has got. */
internal enum class ScreenTranslateStage { READING, TRANSLATING, DONE }

/** What the overlay shows; written by [ScreenTranslateOverlay]. */
internal class ScreenTranslateState {
    var settings by mutableStateOf(KeyboardSettings())
    var stage by mutableStateOf(ScreenTranslateStage.READING)
    var pieces by mutableStateOf<List<ScreenPiece>>(emptyList())

    /** Each piece's translation in its place, null for one that is left as the app drew it. */
    var translations by mutableStateOf<List<String?>>(emptyList())

    /** What went wrong, or was left out; null when nothing. */
    var message by mutableStateOf<String?>(null)

    /** The Translate tool's settings are where [message] is put right. */
    var fixable by mutableStateOf(false)

    /** The translations are out of the way, to see what they cover. */
    var original by mutableStateOf(false)

    /** The piece shown whole on a card, with its original. */
    var opened by mutableStateOf<Int?>(null)

    /** The list of languages to translate into is up (Telegram 17733). */
    var picking by mutableStateOf(false)

    /** The part of the screen that was read: what translations may spread over. */
    var area by mutableStateOf(ScreenBox(0, 0, 0, 0))

    /** How much of the screen's bottom the keyboard has, in pixels. */
    var bottomPx by mutableStateOf(0)

    /** Where the full window really starts on screen, once it has been laid out. */
    var windowOrigin by mutableStateOf<IntOffset?>(null)
}

/**
 * The translations over the screen. A wash over everything says that the next
 * tap is this window's and not the app's, and the tap closes it.
 *
 * The boxes are places on the physical screen, so they are placed from its
 * left in every language. Only that: the bar and the card follow the phone's
 * language, and each translation its own.
 */
@Composable
internal fun ScreenTranslateContent(
    state: ScreenTranslateState,
    onClose: () -> Unit,
    onCopy: (String) -> Unit,
    onSettings: () -> Unit,
    onPick: () -> Unit,
    onLanguage: (String) -> Unit,
    onPickCancel: () -> Unit,
) {
    KeyboardThemeProvider(state.settings) {
        val title = stringResource(R.string.ime_floating_translate_screen_label)
        fun back() {
            when {
                state.picking -> onPickCancel()
                state.opened != null -> state.opened = null
                else -> onClose()
            }
        }
        Box(Modifier.fillMaxSize().semantics { paneTitle = title }) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = SCRIM))
                    .pointerInput(state) { detectTapGestures(onTap = { back() }) },
            )
            val origin = state.windowOrigin
            if (origin != null && !state.original && !state.picking) ScreenTranslations(state, origin, onClose)
            if (state.picking) {
                LanguageCard(
                    settings = state.settings,
                    onPick = onLanguage,
                    onClose = onPickCancel,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
            state.opened?.let { index ->
                PieceCard(
                    piece = state.pieces.getOrNull(index),
                    translation = state.translations.getOrNull(index),
                    onCopy = onCopy,
                    onClose = { state.opened = null },
                    modifier = Modifier.align(Alignment.Center),
                )
            }
            if (state.opened == null && !state.picking) {
                val bottom = with(LocalDensity.current) { state.bottomPx.toDp() }
                ScreenTranslateBar(
                    state = state,
                    onClose = onClose,
                    onCopy = onCopy,
                    onSettings = onSettings,
                    onPick = onPick,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(start = 16.dp, end = 16.dp, bottom = bottom + BAR_LIFT_DP.dp),
                )
            }
        }
    }
}

/**
 * The bar on its own, in a window its own size: while the screen is being
 * read, when a window over the app would be in the read's way, and to say
 * that there is nothing to show, when the rest of the screen stays the app's.
 */
@Composable
internal fun ScreenTranslatePill(
    state: ScreenTranslateState,
    onClose: () -> Unit,
    onSettings: () -> Unit,
    onPick: () -> Unit,
) {
    KeyboardThemeProvider(state.settings) {
        Box(Modifier.padding(BAR_SHADOW_DP.dp)) {
            ScreenTranslateBar(state, onClose = onClose, onCopy = {}, onSettings = onSettings, onPick = onPick)
        }
    }
}

/** Each translation over its text, the largest lowest, so a small one inside it can be seen. */
@Composable
private fun ScreenTranslations(state: ScreenTranslateState, origin: IntOffset, onClose: () -> Unit) {
    val measurer = rememberTextMeasurer(cacheSize = 0)
    val base = MaterialTheme.typography.bodyMedium
    val density = LocalDensity.current
    val pxPerSp = with(density) { SAMPLE_SP.sp.toPx() } / SAMPLE_SP
    val pad = with(density) { BOX_PAD_DP.dp.roundToPx() }
    val pieces = state.pieces
    val translations = state.translations
    var placed by remember(pieces) { mutableStateOf<List<Pair<Int, PlacedText>>>(emptyList()) }
    // A few hundred layouts of short texts, off the main thread.
    LaunchedEffect(pieces, translations, state.area, base, density) {
        placed = withContext(Dispatchers.Default) {
            placeAll(pieces, translations, state.area, pxPerSp) { text, size, width ->
                measurer.room(text, translationStyle(base, size), width)
            }
        }
    }
    Layout(
        content = {
            placed.forEach { (index, at) ->
                key(index) {
                    TranslationBox(
                        text = translations.getOrNull(index).orEmpty(),
                        at = at,
                        style = translationStyle(base, at.sizeSp),
                        onOpen = { state.opened = index },
                        onClose = onClose,
                    )
                }
            }
        },
        modifier = Modifier.fillMaxSize(),
    ) { measurables, constraints ->
        val boxes = measurables.zip(placed) { measurable, (_, at) ->
            val box = at.box
            at.box to measurable.measure(Constraints.fixed(box.width + 2 * pad, box.height + 2 * pad))
        }
        layout(constraints.maxWidth, constraints.maxHeight) {
            // place and not placeRelative: these are places on the screen.
            boxes.forEach { (box, drawn) -> drawn.place(box.left - pad - origin.x, box.top - pad - origin.y) }
        }
    }
}

@Composable
private fun TranslationBox(text: String, at: PlacedText, style: TextStyle, onOpen: () -> Unit, onClose: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(4.dp)
    Box(
        Modifier
            .fillMaxSize()
            .clip(shape)
            .background(colors.surface.copy(alpha = 1f))
            .border(1.dp, if (at.cut) colors.primary else colors.outlineVariant, shape)
            .combinedClickable(
                onClickLabel = stringResource(if (at.cut) R.string.ime_screen_translate_whole else CommonR.string.common_close),
                onLongClickLabel = stringResource(R.string.ime_screen_translate_with_original),
                onLongClick = onOpen,
                onClick = if (at.cut) onOpen else onClose,
            )
            .padding(BOX_PAD_DP.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        // The same text a screen reader reads, all of it where the drawing is cut.
        BasicText(
            text = text,
            modifier = Modifier.fillMaxWidth(),
            style = style.copy(color = colors.onSurface),
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** One translation in full, over its original. */
@Composable
private fun PieceCard(
    piece: ScreenPiece?,
    translation: String?,
    onCopy: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (piece == null || translation == null) return
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier
            .padding(24.dp)
            .widthIn(max = 480.dp)
            .fillMaxWidth()
            .shadow(8.dp, shape)
            .clip(shape)
            .background(colors.surface.copy(alpha = 1f))
            .border(1.dp, colors.outlineVariant, shape)
            // A tap on the card is not one on the wash behind it.
            .pointerInput(Unit) { detectTapGestures { } }
            .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 8.dp),
    ) {
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                piece.text,
                modifier = Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content),
                color = colors.onSurfaceVariant,
            )
            Text(
                translation,
                modifier = Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Content),
                color = colors.onSurface,
            )
        }
        Row(Modifier.align(Alignment.End)) {
            TextButton(onClick = { onCopy(translation) }) { Text(stringResource(CommonR.string.common_copy)) }
            TextButton(onClick = onClose) { Text(stringResource(CommonR.string.common_close)) }
        }
    }
}

/**
 * The languages to translate the screen into, on a card over it (Telegram
 * 17733): the ones last picked and the ones the keyboard types in first, then
 * the rest. A pick is the Translate tool's target too, as the tool's own
 * language chip sets it.
 */
@Composable
private fun LanguageCard(
    settings: KeyboardSettings,
    onPick: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(20.dp)
    val target = settings.translateTargetLang
    val codes = remember(settings.translateRecentLangs, settings.enabledLanguages) {
        arrangeTranslateLanguages(
            codes = TranslateClient.languages.map { it.first },
            ready = { false },
            keep = { false },
            downloadedFirst = false,
            shortList = false,
            pinned = settings.translateRecentLangs + settings.enabledLanguages.mapNotNull {
                TranslateClient.pickerCode(it.id.replace('_', '-'))
            },
        )
    }
    Column(
        modifier
            .padding(24.dp)
            .widthIn(max = 420.dp)
            .heightIn(max = 520.dp)
            .fillMaxWidth()
            .shadow(8.dp, shape)
            .clip(shape)
            .background(colors.surface.copy(alpha = 1f))
            .border(1.dp, colors.outlineVariant, shape)
            .pointerInput(Unit) { detectTapGestures { } }
            .padding(top = 16.dp, bottom = 8.dp),
    ) {
        Text(
            stringResource(R.string.ime_screen_translate_language_title),
            style = MaterialTheme.typography.titleMedium,
            color = colors.onSurface,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
        )
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            for (code in codes) {
                val selected = code.equals(target, ignoreCase = true)
                Text(
                    TranslateClient.languageName(code),
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (selected) colors.primary else colors.onSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onPick(code) }
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                )
            }
        }
        TextButton(onClick = onClose, modifier = Modifier.align(Alignment.End).padding(end = 8.dp)) {
            Text(stringResource(CommonR.string.common_cancel))
        }
    }
}

/** What is happening or went wrong, and once there are translations, what can be done with them. */
@Composable
private fun ScreenTranslateBar(
    state: ScreenTranslateState,
    onClose: () -> Unit,
    onCopy: (String) -> Unit,
    onSettings: () -> Unit,
    onPick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(28.dp)
    val working = state.stage != ScreenTranslateStage.DONE
    val all = state.translations.filterNotNull()
    val text = when (state.stage) {
        ScreenTranslateStage.READING -> stringResource(R.string.ime_screen_translate_reading)
        ScreenTranslateStage.TRANSLATING -> stringResource(R.string.ime_screen_translate_working)
        ScreenTranslateStage.DONE -> state.message
    }
    Row(
        modifier
            .widthIn(max = 480.dp)
            .shadow(6.dp, shape)
            .clip(shape)
            .background(colors.surface.copy(alpha = 1f))
            .border(1.dp, colors.outlineVariant, shape)
            .pointerInput(Unit) { detectTapGestures { } }
            .heightIn(min = 56.dp)
            .padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (working) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(12.dp))
        }
        if (text != null) {
            Text(
                text,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurface,
                modifier = Modifier
                    .weight(1f, fill = false)
                    .padding(vertical = 8.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        // The language it translates into, to change for this screen and the Translate tool alike (Telegram 17733).
        if (!working && state.pieces.isNotEmpty()) {
            val target = TranslateClient.languageName(state.settings.translateTargetLang)
            val change = stringResource(R.string.ime_screen_translate_language_desc, target)
            TextButton(onClick = onPick, modifier = Modifier.semantics { contentDescription = change }) {
                Icon(Icons.Outlined.Translate, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(target, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (state.fixable && !working) {
            BarButton(Icons.Outlined.Settings, stringResource(R.string.ime_screen_translate_settings), onSettings)
        }
        if (all.isNotEmpty()) {
            if (state.original) {
                BarButton(Icons.Outlined.VisibilityOff, stringResource(R.string.ime_screen_translate_show)) { state.original = false }
            } else {
                BarButton(Icons.Outlined.Visibility, stringResource(R.string.ime_screen_translate_original)) { state.original = true }
            }
            BarButton(Icons.Outlined.ContentCopy, stringResource(R.string.ime_screen_translate_copy)) { onCopy(all.joinToString("\n")) }
        }
        BarButton(
            Icons.Outlined.Close,
            stringResource(if (working) CommonR.string.common_cancel else CommonR.string.common_close),
            onClose,
        )
    }
}

@Composable
private fun BarButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(icon, contentDescription = label, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Where each translation goes, with its place in the list. */
private fun placeAll(
    pieces: List<ScreenPiece>,
    translations: List<String?>,
    area: ScreenBox,
    pxPerSp: Float,
    measure: (text: String, sizeSp: Int, width: Int) -> TextRoom,
): List<Pair<Int, PlacedText>> {
    val boxes = pieces.map { it.box }
    return pieces.indices.mapNotNull { index ->
        val text = translations.getOrNull(index) ?: return@mapNotNull null
        val piece = pieces[index]
        val wanted = ScreenTextFit.originalSp(piece.lineHeight, piece.box, pxPerSp) { size, width ->
            measure(piece.text, size, width)
        }
        val others = boxes.filterIndexed { other, _ -> other != index }
        index to ScreenTextFit.place(
            box = piece.box,
            room = ScreenTextFit.roomAround(piece.box, others, area),
            wantedSp = wanted,
            fromRight = ScreenTextFit.readsFromRight(text),
        ) { size, width -> measure(text, size, width) }
    }.sortedByDescending { it.second.box.area }
}

private fun TextMeasurer.room(text: String, style: TextStyle, width: Int): TextRoom {
    val laidOut = measure(
        text = text,
        style = style,
        constraints = Constraints(maxWidth = width.coerceAtLeast(1)),
        skipCache = true,
    )
    return TextRoom(
        width = laidOut.size.width,
        height = laidOut.size.height,
        word = ceil(laidOut.multiParagraph.minIntrinsicWidth).toInt(),
    )
}

/**
 * [base] at [sizeSp] and the font's own line height: some scripts stand
 * taller than any fixed one. The text's direction is its own language's.
 */
private fun translationStyle(base: TextStyle, sizeSp: Int): TextStyle = base.copy(
    fontSize = sizeSp.sp,
    lineHeight = TextUnit.Unspecified,
    textAlign = TextAlign.Start,
    textDirection = TextDirection.Content,
)

/** Enough to say that the screen is not the app's for now, and no more than that. */
private const val SCRIM = 0.2f

/** How far a box reaches past the text it covers, and how far in its own text starts. */
private const val BOX_PAD_DP = 2

/** The size the phone's font scale is read at: from Android 14 it is not the same at every size. */
private const val SAMPLE_SP = 14

/** How far the bar stands off the bottom of the screen, clear of the navigation bar. */
internal const val BAR_LIFT_DP = 64

/** Room round the bar for its shadow, where it has a window of its own. */
internal const val BAR_SHADOW_DP = 8
