package com.wasimaster.wmkeyboard.ime.ui

import android.text.format.DateFormat
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import com.wasimaster.wmkeyboard.core.icons.symbols.automirrored.outlined.KeyboardArrowLeft
import com.wasimaster.wmkeyboard.core.icons.symbols.automirrored.outlined.Undo
import com.wasimaster.wmkeyboard.core.icons.symbols.automirrored.outlined.VolumeUp
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.ArrowDownward
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.ArrowUpward
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Checklist
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.ArrowOutward
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.AutoAwesome
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.AutoFixHigh
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Call
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Chat
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.CleaningServices
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Code
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Compress
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.ContentCopy
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.ContentCut
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.ContentPaste
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.DataObject
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.DeleteOutline
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Description
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Edit
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.EditNote
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.EmojiEmotions
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Event
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.FastForward
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.FilterList
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.FindInPage
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.FindReplace
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.FormatBold
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.FormatItalic
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.FormatListBulleted
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.FormatListNumbered
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.FormatStrikethrough
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.HelpOutline
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.HourglassEmpty
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Language
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Mood
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Notes
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.SwapHoriz
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.LinkOff
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.LocationOn
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.LockOpen
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Mail
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.OpenInNew
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Palette
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.QueryStats
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.PersonAdd
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Pin
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Public
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.QrCode2
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Search
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.FormatShapes
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Share
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Bolt
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Repeat
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.StickyNote2
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Sms
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.SortByAlpha
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Spellcheck
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.StopCircle
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.TextFormat
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Translate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wasimaster.wmkeyboard.core.script.FancyStyles
import com.wasimaster.wmkeyboard.core.selection.ScriptConvert
import com.wasimaster.wmkeyboard.core.selection.Colour
import com.wasimaster.wmkeyboard.core.selection.ColourCodes
import com.wasimaster.wmkeyboard.core.selection.DateTimeHit
import com.wasimaster.wmkeyboard.core.selection.DateTimes
import com.wasimaster.wmkeyboard.core.selection.SelectionKind
import com.wasimaster.wmkeyboard.core.selection.SelectionMacro
import com.wasimaster.wmkeyboard.core.selection.SelectionStats
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.core.settings.SelectionIconSizeRange
import com.wasimaster.wmkeyboard.core.settings.SelectionTextSizeRange
import com.wasimaster.wmkeyboard.core.settings.effectiveTimeZones
import com.wasimaster.wmkeyboard.core.theme.FrostSurface
import com.wasimaster.wmkeyboard.core.tools.AiActionSpec
import com.wasimaster.wmkeyboard.core.tools.BuiltInAiActions
import com.wasimaster.wmkeyboard.core.ui.pluralStringResource
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.ime.KeyboardUiState
import com.wasimaster.wmkeyboard.ime.PluginMacroSpec
import com.wasimaster.wmkeyboard.ime.R
import com.wasimaster.wmkeyboard.ime.WordCardAction
import java.util.Locale
import java.util.TimeZone

/**
 * What the selection bar hands back. One bundle, because the screen that
 * hosts the bar sits against the JVM's 64K method-size ceiling and cannot
 * grow a parameter per gesture.
 */
data class SelectionMacroCallbacks(
    /** A chip was tapped: every action, Undo included. Doors to ladders never reach this. */
    val onMacro: (SelectionMacro) -> Unit = {},
    /**
     * A pick on a ladder: the macro that opened it, what was picked (a style
     * id, a colour form, a zone id) and the selection as it stood when the
     * ladder opened. Every pick converts from that original rather than from
     * the previous pick's output, so picking again replaces the last choice.
     */
    val onPick: (SelectionMacro, String, String) -> Unit = { _, _, _ -> },
    /** One of the AI buttons drawn after the AI chip: the action's id. */
    val onAiAction: (String) -> Unit = {},
    /** Something on the word card Edit word opened was pressed, as on the strip's own card. */
    val onWordCard: (WordCardAction) -> Unit = {},
    /** A plugin's selection action: its `plugin:<pluginId>/<actionId>` key. */
    val onPluginAction: (String) -> Unit = {},
)

/** Which sub-row has replaced the bar, if any. */
private sealed interface MacroLadder {
    data object Case : MacroLadder
    data class Fancy(val source: String) : MacroLadder
    data class Colour(val source: String, val choices: List<Pair<String, String>>) : MacroLadder
    data class Zones(val source: String, val choices: List<Pair<String, String>>) : MacroLadder
    /** Convert script's targets: each scheme's vidyut name and the chip's label. */
    data class Scripts(val source: String, val choices: List<Pair<String, String>>) : MacroLadder
    /** Count's figures (#1569), worked out once as the ladder opens. */
    data class Stats(val source: String, val stats: SelectionStats) : MacroLadder
}

/** One thing on the row: a macro chip, or an AI action drawn as a chip of its own. */
private sealed interface BarItem {
    val key: String

    data class Macro(val macro: SelectionMacro) : BarItem {
        override val key: String get() = macro.name
    }

    data class Ai(val spec: AiActionSpec) : BarItem {
        override val key: String get() = "ai:" + spec.id
    }

    data class Plugin(val spec: PluginMacroSpec) : BarItem {
        override val key: String get() = spec.key
    }
}

/**
 * The selection macro bar: what the keyboard offers to do with what is
 * selected.
 *
 * Drawn either on a row of its own ([com.wasimaster.wmkeyboard.core.settings.BarRow.MACROS])
 * or over the suggestion strip, which is why it is a plain `RowScope`-free
 * composable taking the state and one bundle of callbacks. The two placements
 * share every pixel of it, ladders included, so a user who moves the bar from
 * one to the other finds the same bar.
 */
@Composable
internal fun SelectionMacroBar(
    state: KeyboardUiState,
    callbacks: SelectionMacroCallbacks,
    modifier: Modifier = Modifier,
) {
    val offer = state.selectionMacros ?: return
    // The card Edit word opens. The strip hosts the card it opens itself, but
    // with text selected the strip may not be on screen at all (the strip
    // placement draws this bar in its place), so the bar hosts its own. The
    // service closes it once the selection moves off the word.
    WordCardPopup(
        card = state.wordCard?.takeIf { it.fromSelection && state.wordSpell == null },
        onAction = callbacks.onWordCard,
    )
    // A door chip (Format on prose, Fancy, Colour, Zones) opens a ladder in
    // place of the row, so which face the bar shows is composition state.
    //
    // Keyed on the *kind* and not on the offer itself. Every ladder pick
    // rewrites the selection, which republishes a new offer a frame later, so
    // keying on the offer would shut the ladder after each tap and make
    // lower-then-Title two trips instead of two taps. The kind survives a
    // rewrite, and a selection cleared altogether takes the whole bar out of
    // the composition, which is what resets this for the next one.
    //
    // Each ladder also carries the selection as it stood when it opened:
    // every pick converts from that, because the previous pick's output may
    // no longer read as anything (𝐛 is not a key in the fancy tables).
    var ladder by remember(offer.kind) { mutableStateOf<MacroLadder?>(null) }
    val feedback = LocalKeyPressFeedback.current
    val context = LocalContext.current
    val linkApp = rememberMacroLinkApp(offer.kind, offer.text, wanted = SelectionMacro.OPEN in offer.macros)
    // Accessibility › Animate text selection. The bar slides up into its row
    // when a selection first offers it, and each face of it (the macros, or a
    // ladder) brings its chips in one after another. Keyed like the ladder: a
    // pick that rewrites the selection keeps the bar where it is.
    val motion = LocalKbTheme.current.motion.selection
    val arrival = remember(offer.kind) { Animatable(if (motion) 0f else 1f) }
    LaunchedEffect(arrival) { arrival.animateTo(1f, tween(BarArrivalMs, easing = FastOutSlowInEasing)) }
    val chips = remember(offer.kind, ladder) { Animatable(if (motion) 0f else 1f) }
    LaunchedEffect(chips) { chips.animateTo(1f, tween(ChipClockMs.toInt(), easing = LinearEasing)) }
    val rise = with(LocalDensity.current) { BarRise.toPx() }
    // The chips' words at the size the user set (#1892), ladders and AI buttons included.
    val textSize = state.settings.selectionMacros.textSizeSp.coerceIn(SelectionTextSizeRange).sp
    CompositionLocalProvider(LocalMacroTextSize provides textSize) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .height(topBarHeight(state.settings))
                .toolbarPadding(state.settings)
                .graphicsLayer {
                    val p = arrival.value
                    alpha = p
                    translationY = (1f - p) * rise
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val open = ladder
            if (open != null) MacroBackButton(onClick = { ladder = null })
            when (open) {
                is MacroLadder.Fancy -> {
                    FancyStyleLadder(state.settings, chips, modifier = Modifier.weight(1f)) { id ->
                        feedback()
                        callbacks.onPick(SelectionMacro.FANCY, id, open.source)
                    }
                    return@Row
                }
                is MacroLadder.Colour -> {
                    PickLadder(open.choices, chips, modifier = Modifier.weight(1f)) { arg ->
                        feedback()
                        callbacks.onPick(SelectionMacro.COLOUR, arg, open.source)
                    }
                    return@Row
                }
                is MacroLadder.Zones -> {
                    PickLadder(open.choices, chips, modifier = Modifier.weight(1f)) { arg ->
                        feedback()
                        callbacks.onPick(SelectionMacro.TIME_ZONES, arg, open.source)
                    }
                    return@Row
                }
                is MacroLadder.Scripts -> {
                    PickLadder(open.choices, chips, modifier = Modifier.weight(1f)) { arg ->
                        feedback()
                        callbacks.onPick(SelectionMacro.CONVERT_SCRIPT, arg, open.source)
                    }
                    return@Row
                }
                is MacroLadder.Stats -> {
                    // A tap copies the figure; the selection is left alone.
                    PickLadder(statsChoices(open.stats), chips, modifier = Modifier.weight(1f)) { arg ->
                        feedback()
                        callbacks.onPick(SelectionMacro.STATS, arg, open.source)
                    }
                    return@Row
                }
                MacroLadder.Case, null -> {}
            }
            val items: List<BarItem> = if (open == MacroLadder.Case) {
                offer.caseLadder.map { BarItem.Macro(it) }
            } else {
                barItems(offer.macros, offer.aiDirect) + offer.plugin.map { BarItem.Plugin(it) }
            }
            // How much is selected (#1427), so a count needs no copy to find out.
            if (open == null && state.settings.selectionMacros.showCount && offer.selectedChars > 0) {
                Text(
                    pluralStringResource(R.plurals.ime_selection_count, offer.selectedChars, offer.selectedChars),
                    color = LocalKbTheme.current.keyText.copy(alpha = 0.7f),
                    fontSize = 12.sp,
                    maxLines = 1,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
            LazyRow(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                contentPadding = PaddingValues(horizontal = 6.dp),
            ) {
                itemsIndexed(items, key = { _, item -> item.key }) { index, item ->
                    Box(Modifier.staggerIn(chips, index)) {
                        when (item) {
                            is BarItem.Ai -> AiChip(
                                spec = item.spec,
                                iconOnly = state.settings.selectionMacros.aiIconOnly,
                                bareIconSize = state.settings.selectionMacros.iconOnlySizeDp
                                    .coerceIn(SelectionIconSizeRange).dp,
                            ) {
                                feedback()
                                callbacks.onAiAction(item.spec.id)
                            }
                            is BarItem.Plugin -> PluginChip(
                                spec = item.spec,
                                busy = offer.busyKey == item.spec.key,
                                reduceMotion = !motion,
                            ) {
                                feedback()
                                callbacks.onPluginAction(item.spec.key)
                            }
                            is BarItem.Macro -> when (val macro = item.macro) {
                                SelectionMacro.UNDO -> UndoChip {
                                    feedback()
                                    callbacks.onMacro(SelectionMacro.UNDO)
                                }
                                else -> MacroChip(
                                    macro = macro,
                                    busy = offer.busy == macro,
                                    speaking = macro == SelectionMacro.READ_ALOUD && offer.speaking,
                                    swatch = if (macro == SelectionMacro.COLOUR) offer.content.colour?.let { Color(it.argb) } else null,
                                    reduceMotion = !motion,
                                    app = if (macro == SelectionMacro.OPEN) linkApp else null,
                                    iconOnly = macro in state.settings.selectionMacros.iconOnly,
                                    bareIconSize = state.settings.selectionMacros.iconOnlySizeDp
                                        .coerceIn(SelectionIconSizeRange).dp,
                                    customLabel = state.settings.selectionMacros.labels[macro],
                                    onClick = {
                                        feedback()
                                        // The doors the service never sees: on prose
                                        // there is nothing to reformat, and a colour,
                                        // a style or a zone is a pick, not an action.
                                        when {
                                            macro == SelectionMacro.FORMAT && offer.kind == SelectionKind.TEXT -> ladder = MacroLadder.Case
                                            macro == SelectionMacro.FANCY -> ladder = MacroLadder.Fancy(offer.text)
                                            macro == SelectionMacro.COLOUR -> offer.content.colour?.let { colour ->
                                                ladder = MacroLadder.Colour(offer.text, colourChoices(colour))
                                            }
                                            macro == SelectionMacro.TIME_ZONES -> offer.content.dateTime?.let { hit ->
                                                ladder = MacroLadder.Zones(
                                                    offer.text,
                                                    zoneChoices(hit, state.settings, DateFormat.is24HourFormat(context)),
                                                )
                                            }
                                            macro == SelectionMacro.STATS -> ladder = MacroLadder.Stats(
                                                offer.text,
                                                SelectionStats.of(offer.text, Locale.forLanguageTag(state.language.localeTag)),
                                            )
                                            macro == SelectionMacro.CONVERT_SCRIPT -> ScriptConvert.choices(
                                                offer.text,
                                                state.settings.selectionMacros.scriptLatinInput,
                                                state.language.id,
                                            )?.let { (_, targets) ->
                                                ladder = MacroLadder.Scripts(offer.text, targets.map { it.native to it.label })
                                            }
                                            else -> callbacks.onMacro(macro)
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** The words on the bar's chips, as big as Selection actions › Text size says (#1892). */
private val LocalMacroTextSize = staticCompositionLocalOf { 14.sp }

/** The row: every macro in order, with the AI buttons right after the AI chip. */
private fun barItems(macros: List<SelectionMacro>, aiDirect: List<AiActionSpec>): List<BarItem> =
    macros.flatMap { macro ->
        if (macro == SelectionMacro.AI) listOf(BarItem.Macro(macro)) + aiDirect.map { BarItem.Ai(it) } else listOf(BarItem.Macro(macro))
    }

/**
 * Count's chips (#1569): each one's figure as the pick (after a key that keeps
 * two equal figures apart in the row), and its label. A word processor's
 * order: words, characters, then the layout, then the extremes.
 */
@Composable
private fun statsChoices(stats: SelectionStats): List<Pair<String, String>> = buildList {
    add("words:${stats.words}" to pluralStringResource(R.plurals.ime_selection_stats_words, stats.words, stats.words))
    add("chars:${stats.characters}" to pluralStringResource(R.plurals.ime_selection_count, stats.characters, stats.characters))
    add(
        "nospaces:${stats.charactersNoSpaces}" to
            pluralStringResource(R.plurals.ime_selection_stats_no_spaces, stats.charactersNoSpaces, stats.charactersNoSpaces),
    )
    add("spaces:${stats.spaces}" to pluralStringResource(R.plurals.ime_selection_stats_spaces, stats.spaces, stats.spaces))
    add("lines:${stats.lines}" to pluralStringResource(R.plurals.ime_selection_stats_lines, stats.lines, stats.lines))
    add("paragraphs:${stats.paragraphs}" to pluralStringResource(R.plurals.ime_selection_stats_paragraphs, stats.paragraphs, stats.paragraphs))
    add("sentences:${stats.sentences}" to pluralStringResource(R.plurals.ime_selection_stats_sentences, stats.sentences, stats.sentences))
    stats.longestWord?.let { add("longword:$it" to stringResource(R.string.ime_selection_stats_longest_word, it)) }
    stats.shortestWord?.let { add("shortword:$it" to stringResource(R.string.ime_selection_stats_shortest_word, it)) }
    // One line has no extremes worth naming apart from the character count.
    if (stats.lines > 1) {
        add("longline:${stats.longestLine}" to pluralStringResource(R.plurals.ime_selection_stats_longest_line, stats.longestLine, stats.longestLine))
        add("shortline:${stats.shortestLine}" to pluralStringResource(R.plurals.ime_selection_stats_shortest_line, stats.shortestLine, stats.shortestLine))
    }
}

/** Each other spelling of the colour, written out, so the chip shows what it will commit. */
private fun colourChoices(colour: Colour): List<Pair<String, String>> =
    ColourCodes.ladder(colour).map { form -> form.name to ColourCodes.render(colour, form) }

/**
 * The moment in each of the user's zones, minus the one it was read in: in
 * their order, or earliest there first when they asked for that (#970).
 */
private fun zoneChoices(hit: DateTimeHit, settings: KeyboardSettings, hour24: Boolean): List<Pair<String, String>> {
    val now = System.currentTimeMillis()
    val zones = settings.selectionMacros.effectiveTimeZones(TimeZone.getDefault().id)
        .filter { it != hit.zoneId }
    val ordered = if (settings.selectionMacros.sortZonesByTime) {
        zones.sortedBy { TimeZone.getTimeZone(it).getOffset(hit.startMillis) }
    } else {
        zones
    }
    return ordered.map { id -> id to DateTimes.renderInZone(hit.startMillis, id, hit.zoneId, hit.hasDate, hour24, now) }
}

/**
 * The ladder behind the Fancy chip: every style, written in itself.
 *
 * The same WYSIWYG chips the fancy layout's own strip uses, and for the same
 * reason — a style is a look, and its name is a poor description of one.
 *
 * Nothing is drawn as selected. The ladder asks what to make *this* selection,
 * which has nothing to do with the style the fancy keyboard is set to, and
 * marking one would suggest the two are the same setting.
 */
@Composable
private fun FancyStyleLadder(
    settings: KeyboardSettings,
    chips: Animatable<Float, AnimationVector1D>,
    modifier: Modifier = Modifier,
    onPick: (String) -> Unit,
) {
    // Latin glyphs whatever the locale, so mirroring the ladder under RTL
    // would put the list order at odds with the layout — as on the fancy strip.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        PickLadder(
            // In the user's strip order, less the styles they hid there.
            FancyStyles.arranged(settings.layoutBehavior.fancyStyleOrder, settings.layoutBehavior.fancyHiddenStyles)
                .map { it.id to it.sample },
            chips,
            modifier = modifier,
            // The samples are astral soup to TalkBack; speak the plain name instead.
            describe = { id -> FancyStyles.byId(id)?.name ?: id },
            onPick = onPick,
        )
    }
}

/** A row of plain chips, each committing its label: colour spellings, zones, fancy samples. */
@Composable
private fun PickLadder(
    choices: List<Pair<String, String>>,
    chips: Animatable<Float, AnimationVector1D>,
    modifier: Modifier = Modifier,
    describe: (String) -> String = { _ -> "" },
    onPick: (String) -> Unit,
) {
    val kb = LocalKbTheme.current
    val shape = kb.chipShape()
    LazyRow(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        contentPadding = PaddingValues(horizontal = 6.dp),
    ) {
        itemsIndexed(choices, key = { _, choice -> choice.first }) { index, (arg, label) ->
            val description = describe(arg).ifEmpty { label }
            Text(
                text = label,
                modifier = Modifier
                    .staggerIn(chips, index)
                    .clip(shape)
                    .frostGlass(kb, shape, FrostSurface.CHIPS)
                    .background(kb.chipActive)
                    .chipBorder(kb, shape)
                    .clickable { onPick(arg) }
                    .padding(horizontal = 10.dp, vertical = 6.dp)
                    .semantics { contentDescription = description },
                fontSize = LocalMacroTextSize.current,
                color = kb.chipActiveText,
                maxLines = 1,
            )
        }
    }
}

/** The bar's way in: a short rise and fade, over a few pixels. */
private const val BarArrivalMs = 140
private val BarRise = 6.dp

/**
 * The chips' way in: each rises over [ChipInMs], the next [ChipStaggerMs]
 * after the one before, the stagger capped so the whole row is in by
 * [ChipClockMs] however long it is. Chips scrolled into view later find the
 * clock run out and arrive in place.
 */
private const val ChipInMs = 90f
private const val ChipStaggerMs = 15f
private const val ChipStaggerCap = 4
private const val ChipClockMs = ChipInMs + ChipStaggerMs * ChipStaggerCap
private val ChipRise = 4.dp

/** Chip [index]'s share of [clock], read in its layer so the row never recomposes for it. */
private fun Modifier.staggerIn(clock: Animatable<Float, AnimationVector1D>, index: Int): Modifier = graphicsLayer {
    val ms = clock.value * ChipClockMs
    val start = minOf(index, ChipStaggerCap) * ChipStaggerMs
    val p = FastOutSlowInEasing.transform(((ms - start) / ChipInMs).coerceIn(0f, 1f))
    alpha = p
    translationY = (1f - p) * ChipRise.toPx()
}

/** Back out of a ladder to the macros the selection was offered. */
@Composable
private fun MacroBackButton(onClick: () -> Unit) {
    val feedback = LocalKeyPressFeedback.current
    IconHint(stringResource(R.string.ime_selection_macro_back_desc)) {
        Icon(
            Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
            contentDescription = stringResource(R.string.ime_selection_macro_back_desc),
            modifier = Modifier
                .padding(start = 4.dp)
                .clip(RoundedCornerShape(14.dp))
                .clickable {
                    feedback()
                    onClick()
                }
                .padding(6.dp)
                .size(20.dp),
            tint = LocalKbTheme.current.suggestionText,
        )
    }
}

/**
 * One macro, drawn as its glyph and its word.
 *
 * The word is always there: the glyphs for Share, Open and Format are close
 * enough to each other that an icon-only bar would be a guessing game, and this
 * bar appears rarely enough that nobody builds muscle memory for it. A chip
 * whose work is still running ([busy]) shows a spinner in the glyph's place
 * and takes no taps; the colour chip wears a puck of its colour.
 *
 * Open wears the icon of the [app] its link lands in, when that is one app
 * and not a browser, with an outward arrow after the word: the tap leaves
 * the keyboard for that app, and the arrow says so where the app's own icon
 * cannot.
 */
@Composable
private fun MacroChip(
    macro: SelectionMacro,
    busy: Boolean,
    speaking: Boolean,
    swatch: Color?,
    reduceMotion: Boolean,
    app: MacroLinkApp? = null,
    iconOnly: Boolean = false,
    /** How big the picture is when it stands alone. */
    bareIconSize: Dp = 16.dp,
    /** The user's own name for it (#970), or null for the shipped word. */
    customLabel: String? = null,
    onClick: () -> Unit,
) {
    val kb = LocalKbTheme.current
    val shape = kb.chipShape()
    val label = if (speaking) {
        stringResource(R.string.ime_selection_macro_stop_label)
    } else {
        customLabel ?: stringResource(macro.labelRes)
    }
    val icon = if (speaking) Icons.Outlined.StopCircle else selectionMacroIcon(macro)
    // The icon the same action's tool was given, when it was given one (#1945).
    val replacedIcon = replacedSlotOf(selectionMacroTool(macro).takeIf { !speaking })
    // Its icon alone when asked for (#679), so long as it has something to
    // show in place of the word; the description still names it.
    val bare = iconOnly && (busy || swatch != null || app != null || icon != null)
    val iconSize = if (bare) bareIconSize else 16.dp
    val description = when {
        busy -> stringResource(R.string.ime_selection_macro_busy_desc)
        app != null -> stringResource(R.string.ime_selection_macro_open_in_desc, app.name)
        else -> label
    }
    // A bare icon is named by a hold, the way the toolbar's are (#970); a chip
    // that wears its word has nothing to add.
    IconHint(description.takeIf { bare }) {
        Row(
            modifier = Modifier
                .clip(shape)
                .frostGlass(kb, shape, FrostSurface.CHIPS)
                .background(kb.chipActive)
                .chipBorder(kb, shape)
                .clickable(enabled = !busy, onClick = onClick)
                // A bare icon stands as tall as a worded chip beside it, and a
                // bigger one eats its own padding rather than growing the bar.
                .padding(horizontal = 10.dp, vertical = if (bare) ((32.dp - iconSize) / 2).coerceAtLeast(2.dp) else 6.dp)
                .semantics { contentDescription = description },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            when {
                busy && reduceMotion -> Icon(
                    Icons.Outlined.HourglassEmpty,
                    contentDescription = null,
                    modifier = Modifier.size(iconSize),
                    tint = kb.chipActiveText,
                )
                busy -> CircularProgressIndicator(
                    modifier = Modifier.size(iconSize),
                    strokeWidth = 2.dp,
                    color = kb.chipActiveText,
                )
                swatch != null -> Spacer(
                    Modifier
                        .size(iconSize - 2.dp)
                        .clip(CircleShape)
                        .background(swatch)
                        .border(1.dp, kb.chipActiveText.copy(alpha = 0.4f), CircleShape),
                )
                app != null -> Image(
                    bitmap = app.icon,
                    contentDescription = null,
                    modifier = Modifier.size(iconSize),
                )
                replacedIcon != null -> SlotIcon(
                    replacedIcon,
                    contentDescription = null,
                    modifier = Modifier.size(iconSize),
                    tint = kb.chipActiveText,
                )
                icon != null -> Icon(
                    icon,
                    contentDescription = null,
                    modifier = Modifier.size(iconSize),
                    tint = kb.chipActiveText,
                )
            }
            if (!bare) {
                if (busy || swatch != null || app != null || icon != null) Spacer(Modifier.width(6.dp))
                Text(
                    text = label,
                    fontSize = LocalMacroTextSize.current,
                    color = kb.chipActiveText,
                    maxLines = 1,
                )
            }
            if (app != null && !busy) {
                Spacer(Modifier.width(3.dp))
                Icon(
                    Icons.Outlined.ArrowOutward,
                    contentDescription = null,
                    modifier = Modifier.size(12.dp),
                    tint = kb.chipActiveText.copy(alpha = 0.7f),
                )
            }
        }
    }
}

/**
 * Undo, drawn in the strip's accent-tinted offer style rather than as one more
 * action: putting something back is a different kind of thing from doing
 * something, and it is always first, so it wants to read apart from the row.
 */
@Composable
private fun UndoChip(onClick: () -> Unit) {
    val kb = LocalKbTheme.current
    val shape = kb.chipShape()
    val tint = kb.accent
    val label = stringResource(SelectionMacro.UNDO.labelRes)
    Row(
        modifier = Modifier
            .clip(shape)
            .background(tint.copy(alpha = if (kb.dark) 0.20f else 0.11f))
            .border(1.dp, tint.copy(alpha = 0.32f), shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .semantics { contentDescription = label },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val replacedIcon = replacedSlotOf(selectionMacroTool(SelectionMacro.UNDO))
        if (replacedIcon != null) {
            SlotIcon(replacedIcon, contentDescription = null, modifier = Modifier.size(16.dp), tint = tint)
        } else {
            Icon(
                Icons.AutoMirrored.Outlined.Undo,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = tint,
            )
        }
        Spacer(Modifier.width(6.dp))
        Text(text = label, fontSize = LocalMacroTextSize.current, color = tint, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

/**
 * One AI action as a chip of its own, named as the AI panel names it. Except
 * Translate: on this row it can sit beside the Translate chip that opens the
 * Translate tool, so it says which of the two it is (#434).
 *
 * It wears the action's own icon or emoji (#1892), else the shipped action's
 * glyph, else the AI tool's. With [iconOnly] that is all it shows, at
 * [bareIconSize], and a hold names it, as a bare macro chip does.
 */
@Composable
private fun AiChip(spec: AiActionSpec, iconOnly: Boolean, bareIconSize: Dp, onClick: () -> Unit) {
    val kb = LocalKbTheme.current
    val shape = kb.chipShape()
    val label = if (spec.id == BuiltInAiActions.TRANSLATE_ID) {
        stringResource(R.string.ime_selection_macro_ai_translate_label)
    } else {
        BuiltInAiActions.labelRes(spec)?.let { stringResource(it) } ?: spec.name
    }
    val emoji = aiActionEmoji(spec)
    val glyph = if (emoji == null) aiActionIcon(spec) else null
    val iconSize = if (iconOnly) bareIconSize else 16.dp
    IconHint(label.takeIf { iconOnly }) {
        Row(
            modifier = Modifier
                .clip(shape)
                .frostGlass(kb, shape, FrostSurface.CHIPS)
                .background(kb.chipActive)
                .chipBorder(kb, shape)
                .clickable(onClick = onClick)
                .padding(horizontal = 10.dp, vertical = if (iconOnly) ((32.dp - iconSize) / 2).coerceAtLeast(2.dp) else 6.dp)
                .semantics { contentDescription = label },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (emoji != null) {
                // An emoji is as tall as the icon it stands in for.
                Text(text = emoji, fontSize = with(LocalDensity.current) { iconSize.toSp() }, maxLines = 1)
            } else if (glyph != null) {
                Icon(
                    glyph,
                    contentDescription = null,
                    modifier = Modifier.size(iconSize),
                    tint = kb.chipActiveText,
                )
            }
            if (!iconOnly) {
                Spacer(Modifier.width(6.dp))
                Text(text = label, fontSize = LocalMacroTextSize.current, color = kb.chipActiveText, maxLines = 1)
            }
        }
    }
}

/** An AI action's own text for its button, an emoji most likely (#1892), or null when it names an icon or nothing. */
fun aiActionEmoji(spec: AiActionSpec): String? =
    spec.icon.trim().takeIf { it.isNotEmpty() && KeyIcons.byName(it) == null }

/**
 * The glyph an AI action's button wears (#1892): the key icon it names, else
 * the shipped action's own, else the AI tool's wand. One per shipped action,
 * so a row of them drawn as icons alone can still be told apart.
 */
fun aiActionIcon(spec: AiActionSpec): ImageVector =
    KeyIcons.byName(spec.icon.trim().takeIf { it.isNotEmpty() }) ?: when (spec.id) {
        BuiltInAiActions.REWRITE_ID -> Icons.Outlined.Edit
        BuiltInAiActions.SUMMARIZE_ID -> Icons.Outlined.Notes
        BuiltInAiActions.TRANSLATE_ID -> Icons.Outlined.Translate
        BuiltInAiActions.IMPROVE_ID -> Icons.Outlined.AutoAwesome
        BuiltInAiActions.FORMAL_ID -> Icons.Outlined.Description
        BuiltInAiActions.SHORTER_ID -> Icons.Outlined.Compress
        BuiltInAiActions.FRIENDLY_ID -> Icons.Outlined.Mood
        BuiltInAiActions.FIX_GRAMMAR_ID -> Icons.Outlined.Spellcheck
        BuiltInAiActions.EXPLAIN_ID -> Icons.Outlined.HelpOutline
        BuiltInAiActions.CONTINUE_ID -> Icons.Outlined.FastForward
        BuiltInAiActions.EMOJI_ID -> Icons.Outlined.EmojiEmotions
        else -> Icons.Outlined.AutoFixHigh
    }

/**
 * A plugin's selection action, named and pictured as its manifest says. Its
 * spoken label adds the plugin's name, since two plugins may both call an
 * action "Fix", and a chip that runs a stranger's code should say whose.
 */
@Composable
private fun PluginChip(spec: PluginMacroSpec, busy: Boolean, reduceMotion: Boolean, onClick: () -> Unit) {
    val kb = LocalKbTheme.current
    val shape = kb.chipShape()
    val description = if (busy) {
        stringResource(R.string.ime_selection_macro_busy_desc)
    } else {
        stringResource(R.string.ime_selection_macro_plugin_desc, spec.label, spec.pluginName)
    }
    Row(
        modifier = Modifier
            .clip(shape)
            .frostGlass(kb, shape, FrostSurface.CHIPS)
            .background(kb.chipActive)
            .chipBorder(kb, shape)
            .clickable(enabled = !busy, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .semantics { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when {
            busy && reduceMotion -> Icon(
                Icons.Outlined.HourglassEmpty,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = kb.chipActiveText,
            )
            busy -> CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp,
                color = kb.chipActiveText,
            )
            else -> Icon(
                pluginActionIcon(spec.icon),
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = kb.chipActiveText,
            )
        }
        Spacer(Modifier.width(6.dp))
        Text(text = spec.label, fontSize = LocalMacroTextSize.current, color = kb.chipActiveText, maxLines = 1)
    }
}

/**
 * The glyph for a macro, or null for the case options. Public so the
 * settings list of these actions can wear the same glyphs as the bar.
 *
 * The case chips are written in the case they apply ("UPPER CASE",
 * "snake_case"), which already shows what each one does; an icon beside them
 * would say it a second time in a worse language. Exhaustive on purpose: a
 * new member without a glyph is a compile error, not an iconless chip.
 */
fun selectionMacroIcon(macro: SelectionMacro): ImageVector? = when (macro) {
    SelectionMacro.UNDO -> Icons.AutoMirrored.Outlined.Undo
    // The Select all tool's glyph. Outlined.SelectAll is the Selection mode
    // tool's, and on this bar it read as that (#679).
    SelectionMacro.SELECT_ALL -> Icons.Outlined.FormatShapes
    SelectionMacro.COPY -> Icons.Outlined.ContentCopy
    SelectionMacro.CUT -> Icons.Outlined.ContentCut
    SelectionMacro.PASTE -> Icons.Outlined.ContentPaste
    SelectionMacro.DELETE -> Icons.Outlined.DeleteOutline
    SelectionMacro.SHARE -> Icons.Outlined.Share
    SelectionMacro.SAVE_NOTE -> Icons.Outlined.StickyNote2
    SelectionMacro.REPEAT -> Icons.Outlined.Repeat
    SelectionMacro.SNIPPET -> Icons.Outlined.Bolt
    SelectionMacro.FORMAT -> Icons.Outlined.TextFormat
    SelectionMacro.FIND -> Icons.Outlined.FindInPage
    SelectionMacro.REPLACE -> Icons.Outlined.FindReplace
    SelectionMacro.LINES_SORT -> Icons.Outlined.SortByAlpha
    SelectionMacro.LINES_DEDUPE -> Icons.Outlined.FilterList
    SelectionMacro.LINES_NUMBER -> Icons.Outlined.FormatListNumbered
    SelectionMacro.LINES_BULLET -> Icons.Outlined.FormatListBulleted
    SelectionMacro.LINES_CHECKBOX -> Icons.Outlined.Checklist
    SelectionMacro.LINES_UP -> Icons.Outlined.ArrowUpward
    SelectionMacro.LINES_DOWN -> Icons.Outlined.ArrowDownward
    SelectionMacro.SEARCH -> Icons.Outlined.Search
    SelectionMacro.TRANSLATE -> Icons.Outlined.Translate
    SelectionMacro.GRAMMAR_FIX -> Icons.Outlined.Spellcheck
    SelectionMacro.DEEPL_WRITE -> Icons.Outlined.EditNote
    SelectionMacro.AI -> Icons.Outlined.AutoFixHigh
    SelectionMacro.EDIT_WORD -> Icons.Outlined.Edit
    SelectionMacro.TO_BANGLA, SelectionMacro.TO_BANGLISH,
    SelectionMacro.TO_HINDI, SelectionMacro.TO_HINGLISH,
    -> Icons.Outlined.Language
    SelectionMacro.ZAWGYI -> Icons.Outlined.SwapHoriz
    SelectionMacro.KOREAN_SPACING -> Icons.Outlined.SwapHoriz
    SelectionMacro.ADD_NIKUD, SelectionMacro.ADD_TASHKEEL, SelectionMacro.ADD_FURIGANA -> Icons.Outlined.SwapHoriz
    SelectionMacro.SWITCH_SCRIPT, SelectionMacro.CONVERT_SCRIPT, SelectionMacro.RESTORE_YO, SelectionMacro.PERSIAN_SPACING -> Icons.Outlined.SwapHoriz
    SelectionMacro.DIGITS_LATIN -> Icons.Outlined.Pin
    SelectionMacro.COLOUR -> Icons.Outlined.Palette
    SelectionMacro.JSON_FORMAT -> Icons.Outlined.DataObject
    SelectionMacro.BASE64_DECODE -> Icons.Outlined.LockOpen
    SelectionMacro.URL_DECODE -> Icons.Outlined.LinkOff
    SelectionMacro.STRIP_TRACKERS -> Icons.Outlined.CleaningServices
    SelectionMacro.CHAT_BOLD -> Icons.Outlined.FormatBold
    SelectionMacro.CHAT_ITALIC -> Icons.Outlined.FormatItalic
    SelectionMacro.CHAT_STRIKE -> Icons.Outlined.FormatStrikethrough
    SelectionMacro.CHAT_MONO -> Icons.Outlined.Code
    SelectionMacro.READ_ALOUD -> Icons.AutoMirrored.Outlined.VolumeUp
    SelectionMacro.TIME_ZONES -> Icons.Outlined.Public
    SelectionMacro.STATS -> Icons.Outlined.QueryStats
    SelectionMacro.CALL -> Icons.Outlined.Call
    SelectionMacro.SMS -> Icons.Outlined.Sms
    SelectionMacro.WHATSAPP -> Icons.Outlined.Chat
    SelectionMacro.EMAIL -> Icons.Outlined.Mail
    SelectionMacro.OPEN -> Icons.Outlined.OpenInNew
    SelectionMacro.QR -> Icons.Outlined.QrCode2
    SelectionMacro.ADD_CONTACT -> Icons.Outlined.PersonAdd
    SelectionMacro.MAP -> Icons.Outlined.LocationOn
    SelectionMacro.CALENDAR -> Icons.Outlined.Event
    // Not TextFormat, which Format already wears: the two sit side by side on
    // a plain-text selection, both open a ladder, and must not read as the
    // same chip twice.
    SelectionMacro.FANCY -> Icons.Outlined.AutoAwesome
    SelectionMacro.CASE_LOWER, SelectionMacro.CASE_TITLE, SelectionMacro.CASE_UPPER, SelectionMacro.CASE_SENTENCE,
    SelectionMacro.CASE_CAMEL, SelectionMacro.CASE_SNAKE, SelectionMacro.CASE_KEBAB, SelectionMacro.CASE_CONSTANT,
    SelectionMacro.NO_SPACES,
    -> null
}

/**
 * Whether the macro bar has anything to draw right now.
 *
 * Read by both hosts and by the strip, which has to know before it decides
 * which surface owns the row. The offer is only ever published while the
 * feature is on and something is selected, so that is most of the question.
 *
 * The rest is the Selection mode tool's hold (#136): while a finger is holding
 * that tool down to select, the bar stays away. It would otherwise arrive the
 * moment the selection did — a row pushing the toolbar under the held finger,
 * or the strip placement swapping the toolbar out from under it — and the
 * finger came up over a different button than it went down on. The selection
 * outlives the hold, so the bar appears on the lift, where it can be used.
 */
internal fun selectionMacroBarVisible(state: KeyboardUiState): Boolean =
    state.selectionMacros != null && !state.selectionHold
