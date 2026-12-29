package com.wasimaster.wmkeyboard.app

import com.wasimaster.wmkeyboard.core.netlog.OfflineBuild
import android.Manifest
import android.content.pm.PackageManager
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import android.view.KeyEvent
import androidx.compose.material.icons.Icons
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Check
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Close
import androidx.compose.foundation.focusable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Switch
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import com.wasimaster.wmkeyboard.core.media.hasNotificationAccess
import com.wasimaster.wmkeyboard.core.prediction.OctopusKind
import com.wasimaster.wmkeyboard.core.prediction.SlipFixes
import com.wasimaster.wmkeyboard.core.prediction.UndoMemory
import com.wasimaster.wmkeyboard.core.settings.FlickDistanceRange
import com.wasimaster.wmkeyboard.core.settings.SpaceSwipeDistanceRange
import com.wasimaster.wmkeyboard.core.settings.FlickReachRange
import com.wasimaster.wmkeyboard.core.settings.LM_STRENGTH_MAX
import com.wasimaster.wmkeyboard.core.settings.MAX_STOP_AFTER_DECLINES
import com.wasimaster.wmkeyboard.core.settings.MAX_TYPO_PERCENT
import com.wasimaster.wmkeyboard.core.settings.NextWordAmount
import com.wasimaster.wmkeyboard.core.settings.NextWordSuggestions
import com.wasimaster.wmkeyboard.core.settings.SettingsDefaults
import com.wasimaster.wmkeyboard.core.settings.SuggestionHotkeyMode
import com.wasimaster.wmkeyboard.core.providers.ProviderTool
import com.wasimaster.wmkeyboard.core.tools.CheatSheetLetter
import com.wasimaster.wmkeyboard.core.tools.DefaultLeader
import com.wasimaster.wmkeyboard.core.tools.DefaultToolLetters
import com.wasimaster.wmkeyboard.core.tools.KeyChord
import com.wasimaster.wmkeyboard.core.tools.LeaderTrigger
import com.wasimaster.wmkeyboard.core.tools.NoteLineExtra
import com.wasimaster.wmkeyboard.core.tools.NoteLineJoin
import com.wasimaster.wmkeyboard.core.tools.ReservedChords
import com.wasimaster.wmkeyboard.core.tools.ReservedLetters
import com.wasimaster.wmkeyboard.core.tools.TapModifier
import com.wasimaster.wmkeyboard.core.tools.TextRepeat
import com.wasimaster.wmkeyboard.core.tools.ToolboxLetter
import com.wasimaster.wmkeyboard.core.tools.describeChord
import com.wasimaster.wmkeyboard.core.tools.formatChord
import com.wasimaster.wmkeyboard.core.tools.formatLeader
import com.wasimaster.wmkeyboard.core.tools.parseLeader
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.annotation.StringRes
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.core.otp.NotificationOtpCapture
import com.wasimaster.wmkeyboard.core.ui.pluralStringResource
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.core.util.safeString
import com.wasimaster.wmkeyboard.common.R as CommonR
import com.wasimaster.wmkeyboard.core.dictionaries.PunctuationModelCatalog
import com.wasimaster.wmkeyboard.core.dictionaries.PunctuationModelDownloadManager
import com.wasimaster.wmkeyboard.core.localllm.NextWordModel
import com.wasimaster.wmkeyboard.core.modules.FeatureModules
import com.wasimaster.wmkeyboard.core.modules.ModuleState
import com.wasimaster.wmkeyboard.core.dictionaries.PunctuationModelVariant
import com.wasimaster.wmkeyboard.core.settings.usableTools
import com.wasimaster.wmkeyboard.core.tools.SmartSuggest
import com.wasimaster.wmkeyboard.core.tools.leaderLabel
import com.wasimaster.wmkeyboard.core.tools.parsePickModeKey
import com.wasimaster.wmkeyboard.core.tools.pickModeChordAllowed
import androidx.compose.ui.unit.dp
import android.os.Build
import com.wasimaster.wmkeyboard.core.settings.PickerTimeoutRange
import com.wasimaster.wmkeyboard.core.icons.IconSlots
import com.wasimaster.wmkeyboard.ime.ui.SlotIcon
import com.wasimaster.wmkeyboard.core.settings.GestureSettings
import com.wasimaster.wmkeyboard.core.settings.GlideApostropheKey
import com.wasimaster.wmkeyboard.core.settings.ShiftGlideMode
import com.wasimaster.wmkeyboard.core.settings.TWO_THUMB_PAUSE_RANGE
import com.wasimaster.wmkeyboard.core.settings.TWO_THUMB_RETRACT_RANGE
import com.wasimaster.wmkeyboard.core.settings.TwoThumbBackspace
import com.wasimaster.wmkeyboard.core.settings.TwoThumbWordEnd
import com.wasimaster.wmkeyboard.core.settings.GlidePickerChoicesRange
import com.wasimaster.wmkeyboard.core.settings.GlideRadiusRange
import com.wasimaster.wmkeyboard.core.settings.LanguageEchoMsRange
import com.wasimaster.wmkeyboard.core.settings.GlideDwellFullRange
import com.wasimaster.wmkeyboard.core.settings.GlideLoopMinArcRange
import com.wasimaster.wmkeyboard.core.settings.GlideLoopExtentRange
import com.wasimaster.wmkeyboard.core.settings.GlideLoopRadiusRange
import com.wasimaster.wmkeyboard.core.settings.GlideLoopStrengthRange
import com.wasimaster.wmkeyboard.core.settings.GlidePauseStrengthRange
import com.wasimaster.wmkeyboard.core.settings.GlideSentenceWeightRange
import com.wasimaster.wmkeyboard.core.settings.GlideWiggleExtentRange
import com.wasimaster.wmkeyboard.core.settings.GlideKeptStrokesRange
import com.wasimaster.wmkeyboard.core.settings.GlideShapesPerWordRange
import com.wasimaster.wmkeyboard.core.settings.GlideWiggleWeightRange
import com.wasimaster.wmkeyboard.core.settings.GlidePickerDwellMsRange
import com.wasimaster.wmkeyboard.core.settings.GlidePickerSensitivity
import com.wasimaster.wmkeyboard.core.settings.GlideCommitColor
import com.wasimaster.wmkeyboard.core.settings.GlideCommitColorScope
import com.wasimaster.wmkeyboard.core.settings.GlideLookAhead
import com.wasimaster.wmkeyboard.core.settings.GlideDrawnLetters
import com.wasimaster.wmkeyboard.core.settings.GlidePauseLetters
import com.wasimaster.wmkeyboard.core.settings.GlidePreviewSteadiness
import com.wasimaster.wmkeyboard.core.settings.GlideSandbox
import com.wasimaster.wmkeyboard.core.settings.GlideTrailColor
import com.wasimaster.wmkeyboard.core.settings.GlideVocabulary
import com.wasimaster.wmkeyboard.core.settings.OctopusDuringGlide
import com.wasimaster.wmkeyboard.core.settings.OctopusFlickSensitivity
import com.wasimaster.wmkeyboard.core.settings.OctopusPlacement
import com.wasimaster.wmkeyboard.core.settings.OctopusSettings
import com.wasimaster.wmkeyboard.core.settings.LanguageDetectionStrength
import kotlinx.coroutines.CoroutineScope
import com.wasimaster.wmkeyboard.core.settings.isSupportedTool
import com.wasimaster.wmkeyboard.core.settings.ActionOnlyTools
import com.wasimaster.wmkeyboard.core.settings.isUsableTool
import com.wasimaster.wmkeyboard.core.settings.SettingsRepository
import com.wasimaster.wmkeyboard.core.settings.glideTolerancesFor
import com.wasimaster.wmkeyboard.core.script.LanguageRegistry
import com.wasimaster.wmkeyboard.core.settings.LetterSwipeAction
import com.wasimaster.wmkeyboard.core.settings.NumberGrouping
import com.wasimaster.wmkeyboard.core.settings.RankControl
import com.wasimaster.wmkeyboard.core.settings.RecentWordPlacement
import com.wasimaster.wmkeyboard.core.settings.RetypeButtonPlace
import com.wasimaster.wmkeyboard.core.settings.RetypeTarget
import com.wasimaster.wmkeyboard.core.settings.stripHidden
import com.wasimaster.wmkeyboard.core.settings.SuggestionOverflow
import com.wasimaster.wmkeyboard.core.settings.SpaceCursorMotion
import com.wasimaster.wmkeyboard.core.settings.SpaceSwipeAction
import com.wasimaster.wmkeyboard.core.settings.SpaceSwipeUp
import com.wasimaster.wmkeyboard.core.layout.PhysicalLayouts
import com.wasimaster.wmkeyboard.core.layout.SpaceSwipeSlot
import com.wasimaster.wmkeyboard.core.layout.bindingOf
import com.wasimaster.wmkeyboard.core.layout.secondaryLayouts
import com.wasimaster.wmkeyboard.core.settings.WordMenuItem
import com.wasimaster.wmkeyboard.core.settings.LanguagePickerStyle
import com.wasimaster.wmkeyboard.core.settings.SpacebarDisplay
import com.wasimaster.wmkeyboard.core.settings.ToolbarTool
import com.wasimaster.wmkeyboard.core.settings.FunctionKeyToolbarMode
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Block
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.FiberManualRecord
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.KeyboardTab
import com.wasimaster.wmkeyboard.core.icons.symbols.automirrored.outlined.Undo
import androidx.compose.ui.graphics.vector.ImageVector

/** One spacebar-swipe slot (quick or hold+swipe): nothing, language, cursor, … or another action. */
@Composable
private fun SpaceSwipeSetting(
    @StringRes title: Int,
    subtitle: String,
    info: String,
    value: SpaceSwipeAction,
    default: SpaceSwipeAction,
    onChange: (SpaceSwipeAction) -> Unit,
) {
    val nothing = stringResource(R.string.home_space_swipe_none_label)
    val language = stringResource(R.string.home_space_swipe_language_label)
    val cursor = stringResource(R.string.home_space_swipe_cursor_label)
    val numpad = stringResource(R.string.home_space_swipe_numpad_label)
    val keyboards = stringResource(R.string.home_space_swipe_keyboards_label)
    val secondary = stringResource(R.string.home_space_swipe_secondary_label)
    val other = stringResource(R.string.home_space_swipe_action_label)
    ChoiceSetting(
        title = title,
        subtitle = subtitle,
        info = info,
        options = SpaceSwipeAction.entries.map { action ->
            action to when (action) {
                SpaceSwipeAction.NONE -> nothing
                SpaceSwipeAction.LANGUAGE -> language
                SpaceSwipeAction.CURSOR -> cursor
                SpaceSwipeAction.NUMPAD -> numpad
                SpaceSwipeAction.KEYBOARDS -> keyboards
                SpaceSwipeAction.SECONDARY_LAYOUT -> secondary
                SpaceSwipeAction.ACTION -> other
            }
        },
        selected = value,
        default = default,
        detail = { action -> ChoiceDetail(stringResource(spaceSwipeDescRes(action))) },
        onChange = onChange,
    )
}
// ---- typing ----

@Composable
@Suppress("UnusedParameter")
internal fun TypingSettings(
    repository: SettingsRepository,
    settings: LiveSettings,
    onOpenDictionary: () -> Unit,
    onOpenCustomDictionaries: () -> Unit,
    onOpenBlacklist: () -> Unit,
    onOpenHardwareShortcuts: () -> Unit,
    onNavigate: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    SettingsGroup {
        item {
            NavRow(
                R.string.typing_group_corrections_title,
                stringResource(R.string.typing_group_corrections_subtitle),
                route = "typing/corrections",
            ) {
                onNavigate("typing/corrections")
            }
        }
        item {
            NavRow(
                R.string.typing_group_writing_title,
                stringResource(R.string.typing_group_writing_subtitle),
                route = "typing/writing",
            ) {
                onNavigate("typing/writing")
            }
        }
        item {
            NavRow(
                R.string.typing_group_suggestions_title,
                stringResource(R.string.typing_group_suggestions_subtitle),
                route = "typing/suggestions",
            ) {
                onNavigate("typing/suggestions")
            }
        }
        item(level = SettingLevel.STANDARD) {
            NavRow(
                R.string.typing_group_smart_chips_title,
                stringResource(R.string.typing_group_smart_chips_subtitle),
                route = "typing/chips",
            ) {
                onNavigate("typing/chips")
            }
        }
        item(level = SettingLevel.STANDARD) {
            NavRow(R.string.typing_group_otp_title, stringResource(R.string.typing_group_otp_subtitle), route = "typing/codes") {
                onNavigate("typing/codes")
            }
        }
        item {
            NavRow(
                R.string.typing_group_gestures_title,
                stringResource(R.string.typing_group_gestures_subtitle),
                route = "typing/gestures",
            ) {
                onNavigate("typing/gestures")
            }
        }
        // Owned by the Physical keyboard extension: gone with it.
        item(level = SettingLevel.STANDARD) {
            NavRow(
                R.string.typing_group_hardware_title,
                stringResource(R.string.typing_group_hardware_subtitle),
                route = "typing/hardware",
            ) {
                onNavigate("typing/hardware")
            }
        }
    }





    // The Backspace group lives on Key press since #136: what a key does under
    // a swipe is a key-press matter, and this screen is the typing engine's.

    // Decides which rows the volume group holds; the rows read everything else.
    val volumeCursor = settings.watch { it.volumeCursor }
    SettingsGroup(stringResource(R.string.typing_group_enter_title), level = SettingLevel.STANDARD) {
        item {
            ToggleSetting(
                R.string.typing_shift_enter_title,
                stringResource(R.string.typing_shift_enter_subtitle),
                settings.watch { it.layoutBehavior.shiftEnterNewline },
                info = stringResource(R.string.typing_shift_enter_info),
                default = SettingsDefaults.layoutBehavior.shiftEnterNewline,
            ) { scope.launch { repository.setShiftEnterNewline(it) } }
        }
        item {
            ToggleSetting(
                R.string.typing_enter_hold_newline_title,
                stringResource(R.string.typing_enter_hold_newline_subtitle),
                settings.watch { it.layoutBehavior.enterHoldNewline },
                info = stringResource(R.string.typing_enter_hold_newline_info),
                default = SettingsDefaults.layoutBehavior.enterHoldNewline,
            ) { scope.launch { repository.setEnterHoldNewline(it) } }
        }
    }

    SettingsGroup(stringResource(R.string.typing_group_volume_title), level = SettingLevel.ADVANCED) {
        item {
            ToggleSetting(
                R.string.typing_volume_cursor_title,
                stringResource(R.string.typing_volume_cursor_subtitle),
                volumeCursor,
                info = stringResource(R.string.typing_volume_cursor_info),
                default = SettingsDefaults.volumeCursor,
            ) { scope.launch { repository.setVolumeCursor(it) } }
        }
        item(visible = volumeCursor) {
            ToggleSetting(
                R.string.typing_volume_cursor_media_title,
                stringResource(R.string.typing_volume_cursor_media_subtitle),
                settings.watch { it.volumeCursorMediaAware },
                info = stringResource(R.string.typing_volume_cursor_media_info),
                default = SettingsDefaults.volumeCursorMediaAware,
            ) { scope.launch { repository.setVolumeCursorMediaAware(it) } }
        }
    }

}

@Composable
internal fun TypingCorrectionsSettings(
    repository: SettingsRepository,
    settings: LiveSettings,
    onOpenLearnedCorrections: () -> Unit,
    onNavigate: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    // What decides which rows the group holds; each row reads its own value.
    val autocorrectOn = settings.watch { it.correction.enabled }
    val spaceTakesTopOn = settings.watch { it.correction.spaceTakesTop }
    val undoChipOn = settings.watch { it.suggestionStrip.undoCorrectionChip }
    val detectionOn = settings.watch { it.suggestionStrip.languageDetection }
    val neuralOn = settings.watch { it.suggestionStrip.neuralContext }
    // Low memory mode opens no model whatever these say, so the model's rows
    // grey out and the larger model's own rows go with it. Re-check the
    // previous word stays: its chip also shows what the taps read again found.
    val lowMemory = settings.watch { it.powerSaving.lowMemory }
    val largeNextWordsOn = settings.watch { it.suggestionStrip.largeNextWords } && !lowMemory
    val llamaModule by FeatureModules.llama.state.collectAsState()
    SettingsGroup(stringResource(R.string.typing_group_corrections_title)) {
        item {
            ToggleSetting(
                R.string.typing_autocorrect_title,
                stringResource(R.string.typing_autocorrect_subtitle),
                autocorrectOn,
                info = stringResource(R.string.typing_autocorrect_info),
                default = SettingsDefaults.correction.enabled,
            ) { scope.launch { repository.setAutocorrect(it) } }
        }
        // Rows that wait on the switch rather than vanish behind it, so Show
        // switched-off settings can grey them in with autocorrect off (#1112).
        dependsOn(autocorrectOn) {
            item(level = SettingLevel.ADVANCED) {
                val valueFormat = stringResource(R.string.typing_value_multiplier_prefix)
                SliderSetting(
                    R.string.typing_autocorrect_confidence_title,
                    subtitle = stringResource(R.string.typing_autocorrect_confidence_subtitle),
                    value = settings.watch { it.correction.confidence },
                    range = 1f..10f,
                    display = { valueFormat.format("%.1f".format(it)) },
                    info = stringResource(R.string.typing_autocorrect_confidence_info),
                    default = SettingsDefaults.correction.confidence,
                ) { scope.launch { repository.setAutocorrectConfidence(it) } }
            }
            item {
                ToggleSetting(
                    R.string.typing_space_takes_top_title,
                    stringResource(R.string.typing_space_takes_top_subtitle),
                    settings.watch { it.correction.spaceTakesTop },
                    info = stringResource(R.string.typing_space_takes_top_info),
                    default = SettingsDefaults.correction.spaceTakesTop,
                ) { scope.launch { repository.setAutocorrectSpaceTakesTop(it) } }
            }
            item(visible = spaceTakesTopOn) {
                ToggleSetting(
                    R.string.typing_space_takes_top_known_title,
                    stringResource(R.string.typing_space_takes_top_known_subtitle),
                    settings.watch { it.correction.spaceTakesTopKnown },
                    info = stringResource(R.string.typing_space_takes_top_known_info),
                    default = SettingsDefaults.correction.spaceTakesTopKnown,
                ) { scope.launch { repository.setSpaceTakesTopKnown(it) } }
            }
            item {
                ToggleSetting(
                    R.string.typing_spacebar_preview_title,
                    stringResource(R.string.typing_spacebar_preview_subtitle),
                    settings.watch { it.correction.spacebarPreview },
                    info = stringResource(R.string.typing_spacebar_preview_info),
                    default = SettingsDefaults.correction.spacebarPreview,
                ) { scope.launch { repository.setSpacebarPreview(it) } }
            }
            item(level = SettingLevel.ADVANCED) {
                ToggleSetting(
                    R.string.typing_autocorrect_adaptive_title,
                    stringResource(R.string.typing_autocorrect_adaptive_subtitle),
                    settings.watch { it.correction.adaptive },
                    info = stringResource(R.string.typing_autocorrect_adaptive_info),
                    default = SettingsDefaults.correction.adaptive,
                ) { scope.launch { repository.setAutocorrectAdaptive(it) } }
            }
            item(level = SettingLevel.ADVANCED) {
                val percentFormat = stringResource(R.string.typing_value_percent)
                SliderSetting(
                    R.string.typing_timing_signal_title,
                    subtitle = stringResource(R.string.typing_timing_signal_subtitle),
                    value = settings.watch { it.suggestionStrip.timingSignalStrength },
                    range = 0f..1f,
                    display = { percentFormat.format((it * 100).toInt()) },
                    info = stringResource(R.string.typing_timing_signal_info),
                    default = SettingsDefaults.suggestionStrip.timingSignalStrength,
                ) { scope.launch { repository.setTimingSignalStrength(it) } }
            }
        }
        // Not one of them (#679): with autocorrect off it still answers for a
        // repaired apostrophe and for the script a phonetic word went in as.
        item(level = SettingLevel.STANDARD) {
            ToggleSetting(
                R.string.typing_undo_autocorrect_title,
                stringResource(R.string.typing_undo_autocorrect_subtitle),
                settings.watch { it.correction.revertOnBackspace },
                info = stringResource(R.string.typing_undo_autocorrect_info),
                default = SettingsDefaults.correction.revertOnBackspace,
            ) { scope.launch { repository.setRevertAutocorrectOnBackspace(it) } }
        }
        dependsOn(autocorrectOn) {
            item(level = SettingLevel.STANDARD) {
                ToggleSetting(
                    R.string.typing_undo_chip_title,
                    stringResource(R.string.typing_undo_chip_subtitle),
                    undoChipOn,
                    info = stringResource(R.string.typing_undo_chip_info),
                    default = SettingsDefaults.suggestionStrip.undoCorrectionChip,
                ) { scope.launch { repository.setUndoCorrectionChip(it) } }
            }
            item(visible = undoChipOn, level = SettingLevel.ADVANCED) {
                val percentFormat = stringResource(R.string.typing_value_percent)
                SliderSetting(
                    R.string.typing_undo_chip_obviousness_title,
                    subtitle = stringResource(R.string.typing_undo_chip_obviousness_subtitle),
                    value = settings.watch { it.suggestionStrip.undoChipObviousness },
                    range = 0f..1f,
                    display = { percentFormat.format((it * 100).toInt()) },
                    info = stringResource(R.string.typing_undo_chip_obviousness_info),
                    default = SettingsDefaults.suggestionStrip.undoChipObviousness,
                ) { scope.launch { repository.setUndoChipObviousness(it) } }
            }
            item(level = SettingLevel.ADVANCED) {
                ChoiceSetting(
                    R.string.typing_undo_memory_title,
                    subtitle = stringResource(R.string.typing_undo_memory_subtitle),
                    info = stringResource(R.string.typing_undo_memory_info),
                    options = listOf(
                        UndoMemory.OFF to stringResource(R.string.typing_undo_memory_off),
                        UndoMemory.LIGHT to stringResource(R.string.typing_undo_memory_light),
                        UndoMemory.NORMAL to stringResource(R.string.typing_undo_memory_normal),
                        UndoMemory.STRICT to stringResource(R.string.typing_undo_memory_strict),
                    ),
                    selected = settings.watch { it.correction.undoMemory },
                    default = SettingsDefaults.correction.undoMemory,
                    detail = { level -> ChoiceDetail(stringResource(undoMemoryDescRes(level))) },
                ) { scope.launch { repository.setAutocorrectUndoMemory(it) } }
            }
            item(level = SettingLevel.ADVANCED) {
                val never = stringResource(R.string.typing_stop_after_declines_never)
                SliderSetting(
                    R.string.typing_stop_after_declines_title,
                    subtitle = stringResource(R.string.typing_stop_after_declines_subtitle),
                    value = settings.watch { it.correction.stopAfterDeclines }.toFloat(),
                    range = 0f..MAX_STOP_AFTER_DECLINES.toFloat(),
                    display = { if (it.toInt() <= 0) never else it.toInt().toString() },
                    info = stringResource(R.string.typing_stop_after_declines_info),
                    default = SettingsDefaults.correction.stopAfterDeclines.toFloat(),
                ) { scope.launch { repository.setAutocorrectStopAfterDeclines(it.toInt()) } }
            }
            item(level = SettingLevel.ADVANCED) {
                ToggleSetting(
                    R.string.typing_whole_phrases_title,
                    stringResource(R.string.typing_whole_phrases_subtitle),
                    settings.watch { it.correction.readWholePhrases },
                    info = stringResource(R.string.typing_whole_phrases_info),
                    default = SettingsDefaults.correction.readWholePhrases,
                ) { scope.launch { repository.setAutocorrectWholePhrases(it) } }
            }
            item(level = SettingLevel.ADVANCED) {
                ToggleSetting(
                    R.string.typing_two_letter_words_title,
                    stringResource(R.string.typing_two_letter_words_subtitle),
                    settings.watch { it.correction.twoLetterWords },
                    info = stringResource(R.string.typing_two_letter_words_info),
                    default = SettingsDefaults.correction.twoLetterWords,
                ) { scope.launch { repository.setAutocorrectTwoLetterWords(it) } }
            }
            item(level = SettingLevel.ADVANCED) {
                val auto = stringResource(R.string.typing_typo_percent_auto)
                val percentFormat = stringResource(R.string.typing_value_percent)
                SliderSetting(
                    R.string.typing_typo_percent_title,
                    subtitle = stringResource(R.string.typing_typo_percent_subtitle),
                    value = settings.watch { it.correction.typoPercent }.toFloat(),
                    range = 0f..MAX_TYPO_PERCENT.toFloat(),
                    steps = MAX_TYPO_PERCENT / 5 - 1,
                    display = { if (it.toInt() <= 0) auto else percentFormat.format(it.toInt()) },
                    info = stringResource(R.string.typing_typo_percent_info),
                    default = SettingsDefaults.correction.typoPercent.toFloat(),
                ) { scope.launch { repository.setAutocorrectTypoPercent(it.toInt()) } }
            }
            item(level = SettingLevel.ADVANCED) {
                ToggleSetting(
                    R.string.typing_learned_gate_title,
                    stringResource(R.string.typing_learned_gate_subtitle),
                    settings.watch { it.correction.learnedGate },
                    info = stringResource(R.string.typing_learned_gate_info),
                    default = SettingsDefaults.correction.learnedGate,
                ) { scope.launch { repository.setAutocorrectLearnedGate(it) } }
            }
            item(level = SettingLevel.ADVANCED) {
                ToggleSetting(
                    R.string.typing_skip_all_caps_title,
                    stringResource(R.string.typing_skip_all_caps_subtitle),
                    settings.watch { it.correction.skipAllCaps },
                    info = stringResource(R.string.typing_skip_all_caps_info),
                    default = SettingsDefaults.correction.skipAllCaps,
                ) { scope.launch { repository.setAutocorrectSkipAllCaps(it) } }
            }
            item(level = SettingLevel.ADVANCED) {
                ToggleSetting(
                    R.string.typing_autocorrect_on_enter_title,
                    stringResource(R.string.typing_autocorrect_on_enter_subtitle),
                    settings.watch { it.correction.onEnter },
                    info = stringResource(R.string.typing_autocorrect_on_enter_info),
                    default = SettingsDefaults.correction.onEnter,
                ) { scope.launch { repository.setAutocorrectOnEnter(it) } }
            }
            item(level = SettingLevel.ADVANCED) {
                ToggleSetting(
                    R.string.typing_autocorrect_mark_title,
                    stringResource(R.string.typing_autocorrect_mark_subtitle),
                    settings.watch { it.correction.markInField },
                    info = stringResource(R.string.typing_autocorrect_mark_info),
                    default = SettingsDefaults.correction.markInField,
                ) { scope.launch { repository.setAutocorrectMarkInField(it) } }
            }
            item(level = SettingLevel.ADVANCED) {
                ToggleSetting(
                    R.string.typing_autocorrect_on_punctuation_title,
                    stringResource(R.string.typing_autocorrect_on_punctuation_subtitle),
                    settings.watch { it.correction.onPunctuation },
                    info = stringResource(R.string.typing_autocorrect_on_punctuation_info),
                    default = SettingsDefaults.correction.onPunctuation,
                ) { scope.launch { repository.setAutocorrectOnPunctuation(it) } }
            }
            item(level = SettingLevel.ADVANCED) {
                ToggleSetting(
                    R.string.typing_autocorrect_on_emoji_title,
                    stringResource(R.string.typing_autocorrect_on_emoji_subtitle),
                    settings.watch { it.correction.onEmoji },
                    info = stringResource(R.string.typing_autocorrect_on_emoji_info),
                    default = SettingsDefaults.correction.onEmoji,
                ) { scope.launch { repository.setAutocorrectOnEmoji(it) } }
            }
            item(level = SettingLevel.ADVANCED) {
                ToggleSetting(
                    R.string.typing_autocorrect_in_address_fields_title,
                    stringResource(R.string.typing_autocorrect_in_address_fields_subtitle),
                    settings.watch { it.correction.inAddressFields },
                    info = stringResource(R.string.typing_autocorrect_in_address_fields_info),
                    default = SettingsDefaults.correction.inAddressFields,
                ) { scope.launch { repository.setAutocorrectInAddressFields(it) } }
            }
            item(level = SettingLevel.ADVANCED) {
                ToggleSetting(
                    R.string.typing_autocorrect_splits_title,
                    stringResource(R.string.typing_autocorrect_splits_subtitle),
                    settings.watch { it.suggestionStrip.autocorrectSplits },
                    info = stringResource(R.string.typing_autocorrect_splits_info),
                    default = SettingsDefaults.suggestionStrip.autocorrectSplits,
                ) { scope.launch { repository.setAutocorrectSplits(it) } }
            }
        }
        // Not autocorrect's own: learning from fixes made by hand, the strip's
        // spelling, filtering and ranking, and language detection all work
        // with autocorrect off, so they stay on the page with it off (#1112).
        // The strip's two-word splits have their own switch apart from
        // "Add missing spaces" (#413).
        item(level = SettingLevel.ADVANCED) {
            ToggleSetting(
                R.string.typing_strip_splits_title,
                stringResource(R.string.typing_strip_splits_subtitle),
                settings.watch { it.suggestionStrip.stripSplits },
                info = stringResource(R.string.typing_strip_splits_info),
                default = SettingsDefaults.suggestionStrip.stripSplits,
            ) { scope.launch { repository.setStripSplits(it) } }
        }
        item(level = SettingLevel.STANDARD) {
            ToggleSetting(
                R.string.typing_undo_delete_chip_title,
                stringResource(R.string.typing_undo_delete_chip_subtitle),
                settings.watch { it.suggestionStrip.undoDeleteChip },
                info = stringResource(R.string.typing_undo_delete_chip_info),
                default = SettingsDefaults.suggestionStrip.undoDeleteChip,
            ) { scope.launch { repository.setUndoDeleteChip(it) } }
        }
        item(level = SettingLevel.STANDARD) {
            ToggleSetting(
                R.string.typing_learn_corrections_title,
                stringResource(R.string.typing_learn_corrections_subtitle),
                settings.watch { it.suggestionStrip.learnFromCorrections },
                info = stringResource(R.string.typing_learn_corrections_info),
                default = SettingsDefaults.suggestionStrip.learnFromCorrections,
            ) { scope.launch { repository.setLearnFromCorrections(it) } }
        }
        // At every level (#620): the list of what was learned is where a
        // correction the keyboard keeps making is undone, and search sends
        // people here for it whatever level they are on.
        item {
            NavRow(
                R.string.typing_learned_corrections_title,
                stringResource(R.string.typing_learned_corrections_subtitle),
                route = "learnedcorrections",
                onClick = onOpenLearnedCorrections,
            )
        }
        item(level = SettingLevel.ADVANCED) {
            ToggleSetting(
                R.string.typing_dictionary_capitals_title,
                stringResource(R.string.typing_dictionary_capitals_subtitle),
                settings.watch { it.correction.dictionaryCapitals },
                info = stringResource(R.string.typing_dictionary_capitals_info),
                default = SettingsDefaults.correction.dictionaryCapitals,
            ) { scope.launch { repository.setDictionaryCapitals(it) } }
        }
        item {
            ToggleSetting(
                R.string.typing_block_offensive_title,
                stringResource(R.string.typing_block_offensive_subtitle),
                settings.watch { it.suggestionStrip.blockOffensiveWords },
                info = stringResource(R.string.typing_block_offensive_info),
                default = SettingsDefaults.suggestionStrip.blockOffensiveWords,
            ) { scope.launch { repository.setBlockOffensiveWords(it) } }
        }
        item(level = SettingLevel.ADVANCED) {
            ToggleSetting(
                R.string.typing_context_rerank_title,
                stringResource(R.string.typing_context_rerank_subtitle),
                settings.watch { it.suggestionStrip.contextRerank },
                info = stringResource(R.string.typing_context_rerank_info),
                default = SettingsDefaults.suggestionStrip.contextRerank,
            ) { scope.launch { repository.setContextRerank(it) } }
        }
        item(level = SettingLevel.STANDARD) {
            ToggleSetting(
                R.string.typing_neural_context_title,
                lowMemorySubtitle(lowMemory, R.string.typing_neural_context_subtitle),
                settings.watch { it.suggestionStrip.neuralContext },
                info = stringResource(R.string.typing_neural_context_info),
                enabled = !lowMemory,
                disabledReason = lowMemoryReason(),
                default = SettingsDefaults.suggestionStrip.neuralContext,
            ) { scope.launch { repository.setNeuralContext(it) } }
        }
        // How much the model moves a word being typed: a factor on the
        // engine's shipped blend, so 100% is exactly what it always did.
        item(visible = neuralOn, level = SettingLevel.ADVANCED) {
            SliderSetting(
                R.string.typing_lm_strength_title,
                subtitle = lowMemorySubtitle(lowMemory, R.string.typing_lm_strength_subtitle),
                value = settings.watch { it.suggestionStrip.lmStrength }.toFloat(),
                range = 0f..LM_STRENGTH_MAX.toFloat(),
                steps = LM_STRENGTH_MAX / 10 - 1,
                display = { "${(it.toInt() + 5) / 10 * 10}%" },
                info = stringResource(R.string.typing_lm_strength_info),
                enabled = !lowMemory,
                disabledReason = lowMemoryReason(),
                default = SettingsDefaults.suggestionStrip.lmStrength.toFloat(),
            ) { scope.launch { repository.setLmStrength((it.toInt() + 5) / 10 * 10) } }
        }
        item(level = SettingLevel.ADVANCED) {
            ToggleSetting(
                R.string.typing_context_revision_title,
                stringResource(R.string.typing_context_revision_subtitle),
                settings.watch { it.suggestionStrip.contextRevision },
                info = stringResource(R.string.typing_context_revision_info),
                default = SettingsDefaults.suggestionStrip.contextRevision,
            ) { scope.launch { repository.setContextRevision(it) } }
        }
        item(level = SettingLevel.ADVANCED) {
            ToggleSetting(
                R.string.typing_shortcuts_converting_title,
                stringResource(R.string.typing_shortcuts_converting_subtitle),
                settings.watch { it.suggestionStrip.shortcutsWhileConverting },
                default = SettingsDefaults.suggestionStrip.shortcutsWhileConverting,
                info = stringResource(R.string.typing_shortcuts_converting_info),
            ) { scope.launch { repository.setShortcutsWhileConverting(it) } }
        }
        item {
            ToggleSetting(
                R.string.typing_chips_at_end_title,
                stringResource(R.string.typing_chips_at_end_subtitle),
                settings.watch { it.suggestionStrip.chipsAtEnd },
                default = SettingsDefaults.suggestionStrip.chipsAtEnd,
                info = stringResource(R.string.typing_chips_at_end_info),
            ) { scope.launch { repository.setStripChipsAtEnd(it) } }
        }
        item(level = SettingLevel.ADVANCED) {
            ToggleSetting(
                R.string.typing_phrase_completion_title,
                stringResource(R.string.typing_phrase_completion_subtitle),
                settings.watch { it.suggestionStrip.phraseCompletion },
                info = stringResource(R.string.typing_phrase_completion_info),
                default = SettingsDefaults.suggestionStrip.phraseCompletion,
            ) { scope.launch { repository.setPhraseCompletion(it) } }
        }
        // Experimental, and left out of a build without on-device AI
        // (NextWordModel.offered).
        item(visible = NextWordModel.offered, level = SettingLevel.ADVANCED, waitsOnSetting = false) {
            LargeNextWordsToggle(repository, settings)
        }
        // Says the library is missing, so it is not greyed in once it is here.
        item(
            visible = NextWordModel.offered && largeNextWordsOn && llamaModule != ModuleState.Installed,
            level = SettingLevel.ADVANCED,
            waitsOnSetting = NextWordModel.offered && llamaModule != ModuleState.Installed,
        ) {
            LargeNextWordsLibraryRow(llamaModule, settings)
        }
        item(visible = NextWordModel.offered && largeNextWordsOn, level = SettingLevel.ADVANCED, waitsOnSetting = NextWordModel.offered) {
            LargeNextWordsChoice(repository, settings)
        }
        item(visible = NextWordModel.offered && largeNextWordsOn, level = SettingLevel.ADVANCED, waitsOnSetting = NextWordModel.offered) {
            LargeNextWordsModelRow(settings)
        }
        item(visible = NextWordModel.offered && largeNextWordsOn, level = SettingLevel.ADVANCED, waitsOnSetting = NextWordModel.offered) {
            LargeNextWordsImport()
        }
        item(level = SettingLevel.STANDARD) {
            ToggleSetting(
                R.string.typing_language_detection_title,
                stringResource(R.string.typing_language_detection_subtitle),
                detectionOn,
                info = stringResource(R.string.typing_language_detection_info),
                default = SettingsDefaults.suggestionStrip.languageDetection,
            ) { scope.launch { repository.setLanguageDetection(it) } }
        }
        item(visible = detectionOn, level = SettingLevel.ADVANCED) {
            ChoiceSetting(
                R.string.typing_language_detection_strength_title,
                info = stringResource(R.string.typing_language_detection_strength_info),
                options = listOf(
                    LanguageDetectionStrength.GENTLE to
                        stringResource(R.string.typing_language_detection_gentle),
                    LanguageDetectionStrength.BALANCED to
                        stringResource(R.string.typing_language_detection_balanced),
                    LanguageDetectionStrength.AGGRESSIVE to
                        stringResource(R.string.typing_language_detection_aggressive),
                ),
                selected = settings.watch { it.suggestionStrip.languageDetectionStrength },
                default = SettingsDefaults.suggestionStrip.languageDetectionStrength,
                detail = { strength ->
                    ChoiceDetail(stringResource(detectionStrengthDescRes(strength)))
                },
            ) { scope.launch { repository.setLanguageDetectionStrength(it) } }
        }
        item(visible = detectionOn, level = SettingLevel.ADVANCED) {
            ToggleSetting(
                R.string.typing_language_detection_by_app_title,
                stringResource(R.string.typing_language_detection_by_app_subtitle),
                settings.watch { it.suggestionStrip.languageDetectionByApp },
                info = stringResource(R.string.typing_language_detection_by_app_info),
                default = SettingsDefaults.suggestionStrip.languageDetectionByApp,
            ) { scope.launch { repository.setLanguageDetectionByApp(it) } }
        }
        // Whatever the number row's own setting says: the digits may be in a
        // row of the user's own (#970).
        item(level = SettingLevel.ADVANCED) {
            ToggleSetting(
                R.string.typing_number_row_corrections_title,
                stringResource(R.string.typing_number_row_corrections_subtitle),
                settings.watch { it.suggestionStrip.numberRowCorrections },
                info = stringResource(R.string.typing_number_row_corrections_info),
                default = SettingsDefaults.suggestionStrip.numberRowCorrections,
            ) { scope.launch { repository.setNumberRowCorrections(it) } }
        }
        item(level = SettingLevel.ADVANCED) {
            ToggleSetting(
                R.string.typing_adapt_taps_title,
                stringResource(R.string.typing_adapt_taps_subtitle),
                settings.watch { it.suggestionStrip.adaptToTaps },
                info = stringResource(R.string.typing_adapt_taps_info),
                default = SettingsDefaults.suggestionStrip.adaptToTaps,
            ) { scope.launch { repository.setAdaptToTaps(it) } }
        }
        // Issue #385: how far a tap may stray into a neighbour. Outside the
        // autocorrect gate: the touch model ranks the strip whether or not
        // autocorrect is on.
        item(level = SettingLevel.ADVANCED) {
            SliderSetting(
                R.string.typing_mistype_tolerance_title,
                subtitle = stringResource(R.string.typing_mistype_tolerance_subtitle),
                value = settings.watch { it.suggestionStrip.mistypeTolerance }.toFloat(),
                range = 50f..200f,
                // Steps of ten: finer than that is not a difference anyone feels.
                display = { "${(it.toInt() + 5) / 10 * 10}%" },
                info = stringResource(R.string.typing_mistype_tolerance_info),
                default = SettingsDefaults.suggestionStrip.mistypeTolerance.toFloat(),
            ) { scope.launch { repository.setMistypeTolerance((it.toInt() + 5) / 10 * 10) } }
        }
        // Several slips per word: also outside the autocorrect gate, since
        // the same reading ranks the strip.
        item(level = SettingLevel.ADVANCED) {
            ChoiceSetting(
                R.string.typing_fix_several_slips_title,
                subtitle = stringResource(R.string.typing_fix_several_slips_subtitle),
                info = stringResource(R.string.typing_fix_several_slips_info),
                options = listOf(
                    SlipFixes.OFF to stringResource(R.string.typing_fix_several_slips_off),
                    SlipFixes.CAREFUL to stringResource(R.string.typing_fix_several_slips_careful),
                    SlipFixes.EAGER to stringResource(R.string.typing_fix_several_slips_eager),
                ),
                selected = settings.watch { it.suggestionStrip.slipFixes },
                default = SettingsDefaults.suggestionStrip.slipFixes,
                detail = { level -> ChoiceDetail(stringResource(slipFixesDescRes(level))) },
            ) { scope.launch { repository.setSlipFixes(it) } }
        }
        item(level = SettingLevel.ADVANCED) { ForgetTapModelRow(repository) }
        item(level = SettingLevel.ADVANCED) {
            ToggleSetting(
                R.string.typing_register_priors_title,
                stringResource(R.string.typing_register_priors_subtitle),
                settings.watch { it.suggestionStrip.registerPriors },
                info = stringResource(R.string.typing_register_priors_info),
                default = SettingsDefaults.suggestionStrip.registerPriors,
            ) { scope.launch { repository.setRegisterPriors(it) } }
        }
        item(level = SettingLevel.STANDARD) {
            ToggleSetting(
                R.string.typing_auto_apostrophe_title,
                stringResource(R.string.typing_auto_apostrophe_subtitle),
                settings.watch { it.autoText.apostrophe },
                info = stringResource(R.string.typing_auto_apostrophe_info),
                default = SettingsDefaults.autoText.apostrophe,
            ) { scope.launch { repository.setAutoApostrophe(it) } }
        }
        item(level = SettingLevel.STANDARD) {
            ToggleSetting(
                R.string.typing_curly_apostrophe_title,
                stringResource(R.string.typing_curly_apostrophe_subtitle),
                settings.watch { it.autoText.curlyApostrophe },
                info = stringResource(R.string.typing_curly_apostrophe_info),
                default = SettingsDefaults.autoText.curlyApostrophe,
            ) { scope.launch { repository.setCurlyApostrophe(it) } }
        }
    }
    // The other half of what this page used to hold: capitals, the double
    // space, brackets and lists. A page of its own now, reached from here and
    // from the Typing hub, so a reader looking for "capitals" finds it either way.
    SettingsGroup {
        item {
            NavRow(
                R.string.typing_group_writing_title,
                stringResource(R.string.typing_group_writing_subtitle),
                route = "typing/writing",
            ) { onNavigate("typing/writing") }
        }
    }
}

/**
 * Capitals, punctuation and spacing: what the keyboard types for you without
 * correcting anything. Split off Automatic corrections (SETTINGS_REDESIGN.md
 * §4) so that page is autocorrect and this one is the rest; every row keeps
 * the field, the level and the default it had there.
 */
@Composable
internal fun TypingWritingSettings(
    repository: SettingsRepository,
    settings: LiveSettings,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    // What decides which rows the groups hold; each row reads its own value.
    val doubleSpaceOn = settings.watch {
        it.autoText.doubleSpacePeriod || it.autoText.doubleSpaceTab || it.autoText.doubleSpaceUndo
    }
    // Undo on a double space is the choice that most needs the speed row: two
    // spaces typed on purpose must stay slower than it (#1414).
    val doubleSpaceUndoOn = settings.watch { it.autoText.doubleSpaceUndo }
    val autoSpaceOn = settings.watch { it.autoText.spaceAfterPunctuation }
    val hugOn = settings.watch { it.autoText.hugPunctuation }
    val closeBracketsOn = settings.watch { it.textEditing.autoCloseBrackets }
    val closePairsOn = settings.watch { it.textEditing.autoCloseBrackets || it.textEditing.autoCloseQuotes }
    val smartPunctuationOn = settings.watch { it.autoText.smartPunctuation }
    val recaseOn = settings.watch { it.textEditing.recapitalizeSelectionWithShift }
    val capitalizeOn = settings.watch { it.autoText.capitalize }
    val capitalizeWordsOn = settings.watch { it.autoText.capitalizeWords }
    val wordPartsOn = settings.watch { it.autoText.capitalizeWordParts }
    val spaceAfterPickOn = settings.watch { it.suggestionStrip.autoSpaceAfterSuggestion }
    val spaceAfterGlideOn = settings.watch { it.gesture.autoSpaceAfterGlide }
    SettingsGroup(stringResource(R.string.typing_group_capitals_title)) {
        item {
            ToggleSetting(
                R.string.typing_auto_capitalize_title,
                stringResource(R.string.typing_auto_capitalize_subtitle),
                capitalizeOn,
                info = stringResource(R.string.typing_auto_capitalize_info),
                default = SettingsDefaults.autoText.capitalize,
            ) { scope.launch { repository.setAutoCapitalize(it) } }
        }
        item(visible = capitalizeOn, level = SettingLevel.STANDARD) {
            ToggleSetting(
                R.string.typing_auto_capitalize_words_title,
                stringResource(R.string.typing_auto_capitalize_words_subtitle),
                settings.watch { it.autoText.capitalizeWords },
                info = stringResource(R.string.typing_auto_capitalize_words_info),
                default = SettingsDefaults.autoText.capitalizeWords,
            ) { scope.launch { repository.setAutoCapitalizeWords(it) } }
        }
        item(visible = capitalizeOn && capitalizeWordsOn, level = SettingLevel.STANDARD) {
            ToggleSetting(
                R.string.typing_auto_capitalize_word_parts_title,
                stringResource(R.string.typing_auto_capitalize_word_parts_subtitle),
                settings.watch { it.autoText.capitalizeWordParts },
                info = stringResource(R.string.typing_auto_capitalize_word_parts_info),
                default = SettingsDefaults.autoText.capitalizeWordParts,
            ) { scope.launch { repository.setAutoCapitalizeWordParts(it) } }
        }
        // Which marks open a part (#1621), digits included for 4K.
        item(
            visible = capitalizeOn && capitalizeWordsOn && wordPartsOn,
            level = SettingLevel.ADVANCED,
        ) {
            TextFieldSetting(
                label = stringResource(R.string.typing_auto_capitalize_part_marks_title),
                value = settings.watch { it.autoText.capitalizeAfterMarks },
                hint = stringResource(R.string.typing_auto_capitalize_part_marks_hint),
                default = SettingsDefaults.autoText.capitalizeAfterMarks,
            ) { repository.setCapitalizeAfterMarks(it) }
        }
        // Capitals where the app never asked for any (#1341).
        item(visible = capitalizeOn, level = SettingLevel.STANDARD) {
            ToggleSetting(
                R.string.typing_auto_capitalize_any_field_title,
                stringResource(R.string.typing_auto_capitalize_any_field_subtitle),
                settings.watch { it.autoText.capitalizeAnyField },
                info = stringResource(R.string.typing_auto_capitalize_any_field_info),
                default = SettingsDefaults.autoText.capitalizeAnyField,
            ) { scope.launch { repository.setAutoCapitalizeAnyField(it) } }
        }
        // A message sent starts the next one without the lock (#1819), or with it (#1687).
        item(level = SettingLevel.STANDARD) {
            ToggleSetting(
                R.string.typing_caps_lock_after_send_title,
                stringResource(R.string.typing_caps_lock_after_send_subtitle),
                settings.watch { it.autoText.capsLockAfterSend },
                info = stringResource(R.string.typing_caps_lock_after_send_info),
                default = SettingsDefaults.autoText.capsLockAfterSend,
            ) { scope.launch { repository.setCapsLockAfterSend(it) } }
        }
        item(level = SettingLevel.STANDARD) {
            ToggleSetting(
                R.string.typing_shift_recase_title,
                stringResource(R.string.typing_shift_recase_subtitle),
                recaseOn,
                info = stringResource(R.string.typing_shift_recase_info),
                default = SettingsDefaults.textEditing.recapitalizeSelectionWithShift,
            ) { scope.launch { repository.setRecapitalizeSelectionWithShift(it) } }
        }
        item(visible = recaseOn, level = SettingLevel.ADVANCED) {
            ToggleSetting(
                R.string.typing_shift_recase_caret_title,
                stringResource(R.string.typing_shift_recase_caret_subtitle),
                settings.watch { it.textEditing.shiftRecasesWordAtCaret },
                info = stringResource(R.string.typing_shift_recase_caret_info),
                default = SettingsDefaults.textEditing.shiftRecasesWordAtCaret,
            ) { scope.launch { repository.setShiftRecasesWordAtCaret(it) } }
        }
        item(visible = recaseOn, level = SettingLevel.ADVANCED) {
            ToggleSetting(
                R.string.typing_shift_recase_inside_title,
                stringResource(R.string.typing_shift_recase_inside_subtitle),
                settings.watch { it.textEditing.shiftRecasesWordAroundCaret },
                info = stringResource(R.string.typing_shift_recase_inside_info),
                default = SettingsDefaults.textEditing.shiftRecasesWordAroundCaret,
            ) { scope.launch { repository.setShiftRecasesWordAroundCaret(it) } }
        }
        // The word just ended with a space, SwiftKey's way (Mail M4).
        item(visible = recaseOn, level = SettingLevel.ADVANCED) {
            ToggleSetting(
                R.string.typing_shift_recase_space_title,
                stringResource(R.string.typing_shift_recase_space_subtitle),
                settings.watch { it.textEditing.shiftRecasesWordBeforeSpace },
                info = stringResource(R.string.typing_shift_recase_space_info),
                default = SettingsDefaults.textEditing.shiftRecasesWordBeforeSpace,
            ) { scope.launch { repository.setShiftRecasesWordBeforeSpace(it) } }
        }
        // The cycle's order, for whoever reaches for Title Case most (#1555).
        item(visible = recaseOn, level = SettingLevel.ADVANCED) {
            ToggleSetting(
                R.string.typing_shift_recase_title_first_title,
                stringResource(R.string.typing_shift_recase_title_first_subtitle),
                settings.watch { it.textEditing.recaseTitleFirst },
                info = stringResource(R.string.typing_shift_recase_title_first_info),
                default = SettingsDefaults.textEditing.recaseTitleFirst,
            ) { scope.launch { repository.setRecaseTitleFirst(it) } }
        }
    }
    // Apps whose own capitals are overruled (#1341).
    if (capitalizeOn) CapitalsAppsGroup(repository, settings)
    SettingsGroup(stringResource(R.string.typing_group_punctuation_title)) {
        item {
            val doubleSpace = settings.watch {
                when {
                    it.autoText.doubleSpaceUndo -> DoubleSpaceAction.UNDO
                    it.autoText.doubleSpaceTab -> DoubleSpaceAction.TAB
                    it.autoText.doubleSpacePeriod -> DoubleSpaceAction.PERIOD
                    else -> DoubleSpaceAction.NONE
                }
            }
            ChoiceSetting(
                R.string.typing_double_space_title,
                subtitle = stringResource(R.string.typing_double_space_subtitle),
                info = stringResource(R.string.typing_double_space_info),
                options = DoubleSpaceAction.entries.map { it to stringResource(it.labelRes) },
                selected = doubleSpace,
                default = DefaultDoubleSpace,
                detail = { action -> ChoiceDetail(stringResource(action.descRes), action.icon) },
            ) { action ->
                scope.launch {
                    repository.setDoubleSpacePeriod(action == DoubleSpaceAction.PERIOD)
                    repository.setDoubleSpaceTab(action == DoubleSpaceAction.TAB)
                    repository.setDoubleSpaceUndo(action == DoubleSpaceAction.UNDO)
                }
            }
        }
        item(
            visible = doubleSpaceOn,
            level = if (doubleSpaceUndoOn) SettingLevel.BASIC else SettingLevel.ADVANCED,
        ) {
            SliderSetting(
                R.string.typing_double_space_window_title,
                subtitle = stringResource(R.string.typing_double_space_window_subtitle),
                value = settings.watch { it.textEditing.doubleSpaceWindowMs }.toFloat(),
                range = 50f..800f,
                display = { context.safeString(R.string.keypress_value_ms, it.toInt()) },
                info = stringResource(R.string.typing_double_space_window_info),
                default = SettingsDefaults.textEditing.doubleSpaceWindowMs.toFloat(),
            ) { scope.launch { repository.setDoubleSpaceWindowMs(it.toInt()) } }
        }
        item(level = SettingLevel.STANDARD) {
            ToggleSetting(
                R.string.typing_auto_space_punctuation_title,
                stringResource(R.string.typing_auto_space_punctuation_subtitle),
                autoSpaceOn,
                info = stringResource(R.string.typing_auto_space_punctuation_info),
                default = SettingsDefaults.autoText.spaceAfterPunctuation,
            ) { scope.launch { repository.setAutoSpaceAfterPunctuation(it) } }
        }
        item(visible = autoSpaceOn, level = SettingLevel.ADVANCED) {
            TextFieldSetting(
                label = stringResource(R.string.typing_auto_space_punctuation_marks_title),
                value = settings.watch { it.autoText.spaceAfterPunctuationMarks },
                hint = stringResource(R.string.typing_auto_space_punctuation_marks_hint),
                default = SettingsDefaults.autoText.spaceAfterPunctuationMarks,
            ) { repository.setAutoSpacePunctuationMarks(it) }
        }
        item(visible = autoSpaceOn, level = SettingLevel.ADVANCED) {
            ToggleSetting(
                R.string.typing_dot_endings_title,
                stringResource(R.string.typing_dot_endings_subtitle),
                settings.watch { it.autoText.joinDotEndings },
                info = stringResource(R.string.typing_dot_endings_info),
                default = SettingsDefaults.autoText.joinDotEndings,
            ) { scope.launch { repository.setJoinDotEndings(it) } }
        }
        item(level = SettingLevel.ADVANCED) {
            ToggleSetting(
                R.string.typing_hug_punctuation_title,
                stringResource(R.string.typing_hug_punctuation_subtitle),
                hugOn,
                info = stringResource(R.string.typing_hug_punctuation_info),
                default = SettingsDefaults.autoText.hugPunctuation,
            ) { scope.launch { repository.setHugPunctuation(it) } }
        }
        item(visible = hugOn, level = SettingLevel.ADVANCED) {
            TextFieldSetting(
                label = stringResource(R.string.typing_hug_punctuation_marks_title),
                value = settings.watch { it.autoText.hugPunctuationMarks },
                hint = stringResource(R.string.typing_hug_punctuation_marks_hint),
                default = SettingsDefaults.autoText.hugPunctuationMarks,
            ) { repository.setHugPunctuationMarks(it) }
        }
        item(level = SettingLevel.ADVANCED) {
            ToggleSetting(
                R.string.typing_language_punctuation_spacing_title,
                stringResource(R.string.typing_language_punctuation_spacing_subtitle),
                settings.watch { it.autoText.languagePunctuationSpacing },
                info = stringResource(R.string.typing_language_punctuation_spacing_info),
                default = SettingsDefaults.autoText.languagePunctuationSpacing,
            ) { scope.launch { repository.setLanguagePunctuationSpacing(it) } }
        }
        item(level = SettingLevel.ADVANCED) {
            ToggleSetting(
                R.string.typing_space_mixed_scripts_title,
                stringResource(R.string.typing_space_mixed_scripts_subtitle),
                settings.watch { it.autoText.spaceMixedScripts },
                info = stringResource(R.string.typing_space_mixed_scripts_info),
                default = SettingsDefaults.autoText.spaceMixedScripts,
            ) { scope.launch { repository.setSpaceMixedScripts(it) } }
        }
        item(level = SettingLevel.STANDARD) {
            // The model's download state in the subtitle, so a key that still
            // reads "." right after the switch says why.
            val filesDir = context.filesDir
            val modelState by PunctuationModelDownloadManager.state.collectAsState()
            LaunchedEffect(smartPunctuationOn) { PunctuationModelDownloadManager.refresh(filesDir) }
            val subtitle = when {
                !smartPunctuationOn -> stringResource(R.string.typing_smart_punctuation_subtitle)
                modelState is PunctuationModelDownloadManager.DownloadStatus.Downloading ->
                    stringResource(CommonR.string.common_downloading)
                modelState == PunctuationModelDownloadManager.DownloadStatus.Failed ->
                    stringResource(R.string.typing_smart_punctuation_failed)
                modelState is PunctuationModelDownloadManager.DownloadStatus.Downloaded ->
                    stringResource(R.string.typing_smart_punctuation_ready)
                else -> stringResource(R.string.typing_smart_punctuation_subtitle)
            }
            ToggleSetting(
                R.string.typing_smart_punctuation_title,
                subtitle,
                smartPunctuationOn,
                info = stringResource(R.string.typing_smart_punctuation_info),
                default = SettingsDefaults.autoText.smartPunctuation,
            ) {
                scope.launch { repository.setSmartPunctuation(it) }
                if (it) PunctuationModelDownloadManager.start(filesDir)
            }
        }
        item(visible = smartPunctuationOn && PunctuationModelCatalog.variants.size > 1, level = SettingLevel.STANDARD, waitsOnSetting = PunctuationModelCatalog.variants.size > 1) {
            // Which size to fetch; the choice is the marker the download
            // manager keeps, not a setting, the way the context model's is.
            val filesDir = context.filesDir
            val modelState by PunctuationModelDownloadManager.state.collectAsState()
            val chosen = remember(modelState) { PunctuationModelDownloadManager.variantOf(filesDir) }
            ChoiceSetting(
                R.string.typing_smart_punctuation_size_title,
                subtitle = stringResource(R.string.typing_smart_punctuation_size_subtitle),
                info = stringResource(R.string.typing_smart_punctuation_size_info),
                options = PunctuationModelCatalog.entries.map { entry ->
                    val size = android.text.format.Formatter.formatShortFileSize(context, entry.bytes)
                    entry.variant to when (entry.variant) {
                        PunctuationModelVariant.STANDARD -> stringResource(R.string.typing_smart_punctuation_size_standard, size)
                        PunctuationModelVariant.LARGE -> stringResource(R.string.typing_smart_punctuation_size_large, size)
                    }
                },
                selected = chosen,
                default = PunctuationModelVariant.STANDARD,
            ) { PunctuationModelDownloadManager.start(filesDir, it) }
        }
        item(visible = smartPunctuationOn, level = SettingLevel.ADVANCED) {
            ToggleSetting(
                R.string.typing_smart_punctuation_comma_title,
                stringResource(R.string.typing_smart_punctuation_comma_subtitle),
                settings.watch { it.autoText.smartPunctuationComma },
                info = stringResource(R.string.typing_smart_punctuation_comma_info),
                default = SettingsDefaults.autoText.smartPunctuationComma,
            ) { scope.launch { repository.setSmartPunctuationComma(it) } }
        }
        // Question words of the user's own (#1858).
        item(visible = smartPunctuationOn, level = SettingLevel.ADVANCED) {
            TextFieldSetting(
                label = stringResource(R.string.typing_smart_punctuation_question_words_title),
                value = settings.watch { it.autoText.smartPunctuationQuestionWords },
                hint = stringResource(R.string.typing_smart_punctuation_question_words_hint),
                default = SettingsDefaults.autoText.smartPunctuationQuestionWords,
            ) { repository.setSmartPunctuationQuestionWords(it) }
        }
        item(level = SettingLevel.STANDARD) {
            // Bangla's own switch is off out of the box (#813), so with this
            // row on a Bangla pick still got no space and the row did not say
            // why (Telegram 5268). It names the languages it skips.
            val spaceOn = settings.watch { it.suggestionStrip.autoSpaceAfterSuggestion }
            val spaceOffLangs = settings.watch { it.suggestionStrip.spaceAfterSuggestionOffLangs }
            ToggleSetting(
                R.string.typing_space_after_suggestion_title,
                if (spaceOn && spaceOffLangs.isNotEmpty()) {
                    val names = remember(spaceOffLangs) {
                        spaceOffLangs.map { id ->
                            java.util.Locale.forLanguageTag(id).getDisplayLanguage(java.util.Locale.getDefault())
                                .ifEmpty { id }
                        }.distinct().sorted().joinToString(", ")
                    }
                    stringResource(R.string.typing_space_after_suggestion_except_subtitle, names)
                } else {
                    stringResource(R.string.typing_space_after_suggestion_subtitle)
                },
                spaceOn,
                info = stringResource(R.string.typing_space_after_suggestion_info),
                default = SettingsDefaults.suggestionStrip.autoSpaceAfterSuggestion,
            ) { scope.launch { repository.setAutoSpaceAfterSuggestion(it) } }
        }
        // The address bar's space waits for the next key (#679).
        item(visible = spaceAfterPickOn, level = SettingLevel.ADVANCED) { AddressBarSpaceRow(repository, settings, scope) }
        // A full stop joins the address bar's words into an address (#679).
        item(level = SettingLevel.ADVANCED) { AddressBarDotJoinsRow(repository, settings, scope) }
        // Every word's space waits for the next key (#1682).
        item(visible = spaceAfterPickOn || spaceAfterGlideOn || autoSpaceOn, level = SettingLevel.ADVANCED) {
            NextKeySpaceRow(repository, settings, scope)
        }
        // A paste against the word before it gets a space (#1682).
        item(level = SettingLevel.ADVANCED) { PasteSpaceRow(repository, settings, scope) }
    }
    SettingsGroup(stringResource(R.string.typing_group_brackets_title)) {
        item(level = SettingLevel.ADVANCED) {
            ToggleSetting(
                R.string.typing_wrap_selection_title,
                stringResource(R.string.typing_wrap_selection_subtitle),
                settings.watch { it.textEditing.wrapSelectionWithPair },
                info = stringResource(R.string.typing_wrap_selection_info),
                default = SettingsDefaults.textEditing.wrapSelectionWithPair,
            ) { scope.launch { repository.setWrapSelectionWithPair(it) } }
        }
        item(level = SettingLevel.STANDARD) {
            ToggleSetting(
                R.string.typing_auto_close_brackets_title,
                stringResource(R.string.typing_auto_close_brackets_subtitle),
                settings.watch { it.textEditing.autoCloseBrackets },
                info = stringResource(R.string.typing_auto_close_brackets_info),
                default = SettingsDefaults.textEditing.autoCloseBrackets,
            ) { scope.launch { repository.setAutoCloseBrackets(it) } }
        }
        // Pairs of the user's own, closed the same way (#1361).
        item(visible = closeBracketsOn, level = SettingLevel.ADVANCED) {
            TextFieldSetting(
                label = stringResource(R.string.typing_auto_close_custom_pairs_title),
                value = settings.watch { it.textEditing.autoCloseCustomPairs },
                hint = stringResource(R.string.typing_auto_close_custom_pairs_hint),
                default = SettingsDefaults.textEditing.autoCloseCustomPairs,
            ) { repository.setAutoCloseCustomPairs(it) }
        }
        item(visible = closeBracketsOn, level = SettingLevel.ADVANCED) {
            ToggleSetting(
                R.string.typing_auto_close_before_text_title,
                stringResource(R.string.typing_auto_close_before_text_subtitle),
                settings.watch { it.textEditing.autoCloseBeforeText },
                info = stringResource(R.string.typing_auto_close_before_text_info),
                default = SettingsDefaults.textEditing.autoCloseBeforeText,
            ) { scope.launch { repository.setAutoCloseBeforeText(it) } }
        }
        item(level = SettingLevel.ADVANCED) {
            ToggleSetting(
                R.string.typing_auto_close_quotes_title,
                stringResource(R.string.typing_auto_close_quotes_subtitle),
                settings.watch { it.textEditing.autoCloseQuotes },
                default = SettingsDefaults.textEditing.autoCloseQuotes,
                info = stringResource(R.string.typing_auto_close_quotes_info),
            ) { scope.launch { repository.setAutoCloseQuotes(it) } }
        }
        item(visible = closePairsOn, level = SettingLevel.ADVANCED) {
            ToggleSetting(
                R.string.typing_backspace_empty_pair_title,
                stringResource(R.string.typing_backspace_empty_pair_subtitle),
                settings.watch { it.textEditing.backspaceDeletesEmptyPair },
                info = stringResource(R.string.typing_backspace_empty_pair_info),
                default = SettingsDefaults.textEditing.backspaceDeletesEmptyPair,
            ) { scope.launch { repository.setBackspaceDeletesEmptyPair(it) } }
        }
        item(level = SettingLevel.STANDARD) {
            ToggleSetting(
                R.string.typing_continue_lists_title,
                stringResource(R.string.typing_continue_lists_subtitle),
                settings.watch { it.autoText.continueLists },
                info = stringResource(R.string.typing_continue_lists_info),
                default = SettingsDefaults.autoText.continueLists,
            ) { scope.launch { repository.setContinueLists(it) } }
        }
    }
    // Apps that carry their lists on by themselves (#1738).
    if (settings.watch { it.autoText.continueLists }) ContinueListsAppsGroup(repository, settings)
    SettingsGroup(stringResource(R.string.typing_group_composing_title), level = SettingLevel.STANDARD) {
        item {
            ToggleSetting(
                R.string.typing_hide_composing_underline_title,
                stringResource(R.string.typing_hide_composing_underline_subtitle),
                settings.watch { it.textEditing.hideComposingUnderline },
                info = stringResource(R.string.typing_hide_composing_underline_info),
                default = SettingsDefaults.textEditing.hideComposingUnderline,
            ) { scope.launch { repository.setHideComposingUnderline(it) } }
        }
    }
}

@Composable
internal fun TypingSuggestionsSettings(
    repository: SettingsRepository,
    settings: LiveSettings,
    onOpenDictionary: () -> Unit,
    onOpenCustomDictionaries: () -> Unit,
    onOpenBlacklist: () -> Unit,
    onOpenAutopilot: () -> Unit,
    onOpenOctopus: () -> Unit,
    onOpenStripLook: () -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    // What decides which rows the group holds; each row reads its own value.
    val suggestionsOn = settings.watch { it.suggestions }
    val punctuationOn = settings.watch { it.suggestionStrip.punctuation }
    val nextWords = settings.watch { it.suggestionStrip.nextWords }
    val autocorrectOn = settings.watch { it.correction.enabled }
    val askBeforeLearning = settings.watch { it.suggestionStrip.askBeforeLearning }
    val scrollable = settings.watch { it.suggestionStrip.scrollable }
    val inlineAutofillOn = settings.watch { it.suggestionSources.inlineAutofill }
    val contactEmailsOn = settings.watch { it.suggestionSources.contactEmails }
    val moreSuggestionsOn = settings.watch { it.suggestionStrip.swipeForMore || it.suggestionStrip.swipeUpForMore }
    // The grid a swipe down, or a scrolling strip's arrow, opens (#970).
    val pagesGridOn = settings.watch { it.suggestionStrip.swipeForMore || it.suggestionStrip.scrollable }
    // The digits it reads are the top row's corner hints, which a number row takes away.
    val numberRowOn = settings.watch { it.numberRow }
    SettingsGroup(stringResource(R.string.typing_group_suggestions_title)) {
        item(level = SettingLevel.STANDARD) {
            ToggleSetting(
                R.string.typing_suggestions_title,
                stringResource(R.string.typing_suggestions_subtitle),
                suggestionsOn,
                info = stringResource(R.string.typing_suggestions_info),
                default = SettingsDefaults.suggestions,
            ) { scope.launch { repository.setSuggestions(it) } }
        }
        // How the strip looks is set beside the toolbar it shares a bar with,
        // which is not where anyone tuning suggestions looks first (#1318).
        // A door to those rows, landing on the first of them.
        item(level = SettingLevel.STANDARD) {
            NavRow(
                R.string.typing_strip_look_title,
                stringResource(R.string.typing_strip_look_subtitle),
                route = "appearance/toolbar",
                onClick = onOpenStripLook,
            )
        }
        // The strip refresh returns before it reads any of this while
        // suggestions are off, so the chips never get built.
        item(visible = suggestionsOn) {
            ToggleSetting(
                R.string.typing_punctuation_suggestions_title,
                stringResource(R.string.typing_punctuation_suggestions_subtitle),
                punctuationOn,
                info = stringResource(R.string.typing_punctuation_suggestions_info),
                default = SettingsDefaults.suggestionStrip.punctuation,
            ) { scope.launch { repository.setPunctuationSuggestions(it) } }
        }
        // Next-word suggestions: one switch over the empty strip, and how
        // eagerly it guesses (the engine's NextWordReach).
        item(visible = suggestionsOn) {
            ChoiceSetting(
                R.string.typing_next_words_title,
                subtitle = stringResource(R.string.typing_next_words_subtitle),
                info = stringResource(R.string.typing_next_words_info),
                options = listOf(
                    NextWordSuggestions.OFF to stringResource(R.string.typing_next_words_off),
                    NextWordSuggestions.WORDS to stringResource(R.string.typing_next_words_words),
                    NextWordSuggestions.WORDS_AND_PUNCTUATION to stringResource(R.string.typing_next_words_punct),
                ),
                selected = nextWords,
                default = SettingsDefaults.suggestionStrip.nextWords,
                detail = { mode ->
                    ChoiceDetail(
                        stringResource(
                            when (mode) {
                                NextWordSuggestions.OFF -> R.string.typing_next_words_off_desc
                                NextWordSuggestions.WORDS -> R.string.typing_next_words_words_desc
                                NextWordSuggestions.WORDS_AND_PUNCTUATION -> R.string.typing_next_words_punct_desc
                            },
                        ),
                    )
                },
            ) { scope.launch { repository.setNextWordSuggestions(it) } }
        }
        item(visible = suggestionsOn && nextWords != NextWordSuggestions.OFF, level = SettingLevel.ADVANCED) {
            ChoiceSetting(
                R.string.typing_next_word_amount_title,
                subtitle = stringResource(R.string.typing_next_word_amount_subtitle),
                info = stringResource(R.string.typing_next_word_amount_info),
                options = listOf(
                    NextWordAmount.FEWER to stringResource(R.string.typing_next_word_amount_fewer),
                    NextWordAmount.NORMAL to stringResource(R.string.typing_next_word_amount_normal),
                    NextWordAmount.MORE to stringResource(R.string.typing_next_word_amount_more),
                ),
                selected = settings.watch { it.suggestionStrip.nextWordAmount },
                default = SettingsDefaults.suggestionStrip.nextWordAmount,
                detail = { level ->
                    ChoiceDetail(
                        stringResource(
                            when (level) {
                                NextWordAmount.FEWER -> R.string.typing_next_word_amount_fewer_desc
                                NextWordAmount.NORMAL -> R.string.typing_next_word_amount_normal_desc
                                NextWordAmount.MORE -> R.string.typing_next_word_amount_more_desc
                            },
                        ),
                    )
                },
            ) { scope.launch { repository.setNextWordAmount(it) } }
        }
        item(visible = suggestionsOn && nextWords != NextWordSuggestions.OFF, level = SettingLevel.ADVANCED) {
            ToggleSetting(
                R.string.typing_app_next_words_title,
                stringResource(R.string.typing_app_next_words_subtitle),
                settings.watch { it.suggestionStrip.nextWordsByApp },
                info = stringResource(R.string.typing_app_next_words_info),
                default = SettingsDefaults.suggestionStrip.nextWordsByApp,
            ) { scope.launch { repository.setNextWordsByApp(it) } }
        }
        item(
            visible = suggestionsOn && (punctuationOn || nextWords == NextWordSuggestions.WORDS_AND_PUNCTUATION),
            level = SettingLevel.ADVANCED,
        ) {
            TextFieldSetting(
                label = stringResource(R.string.typing_punctuation_marks_title),
                value = settings.watch { it.suggestionStrip.punctuationChips },
                hint = stringResource(R.string.typing_punctuation_marks_hint),
                default = SettingsDefaults.suggestionStrip.punctuationChips,
            ) { repository.setPunctuationChips(it) }
        }
        item(level = SettingLevel.ADVANCED) {
            SliderSetting(
                R.string.typing_suggestion_slots_title,
                subtitle = stringResource(R.string.typing_suggestion_slots_subtitle),
                value = settings.watch { it.suggestionStrip.slotCount }.toFloat(),
                range = 2f..6f,
                steps = wholeSteps(2f..6f),
                display = { it.toInt().toString() },
                info = stringResource(R.string.typing_suggestion_slots_info),
                default = SettingsDefaults.suggestionStrip.slotCount.toFloat(),
            ) { scope.launch { repository.setSuggestionSlotCount(it.toInt()) } }
        }
        item(level = SettingLevel.ADVANCED) {
            ToggleSetting(
                R.string.typing_fit_more_words_title,
                stringResource(R.string.typing_fit_more_words_subtitle),
                settings.watch { it.suggestionStrip.fitMoreWords },
                info = stringResource(R.string.typing_fit_more_words_in_place_info),
                default = SettingsDefaults.suggestionStrip.fitMoreWords,
            ) { scope.launch { repository.setFitMoreWords(it) } }
        }
        item(level = SettingLevel.ADVANCED) {
            ToggleSetting(
                R.string.typing_rtl_words_from_right_title,
                stringResource(R.string.typing_rtl_words_side_subtitle),
                settings.watch { it.suggestionStrip.rtlWordsFromRight },
                default = SettingsDefaults.suggestionStrip.rtlWordsFromRight,
                info = stringResource(R.string.typing_rtl_words_side_info),
            ) { scope.launch { repository.setRtlWordsFromRight(it) } }
        }
        item(level = SettingLevel.ADVANCED) {
            TextFieldSetting(
                stringResource(R.string.typing_rest_words_title),
                value = settings.watch { it.suggestionStrip.restWords }.joinToString(", "),
                hint = stringResource(R.string.typing_rest_words_hint),
                onSave = { repository.setRestWords(it) },
            )
        }
        item(level = SettingLevel.ADVANCED) {
            // Issue #385: the words the strip has no room for.
            ToggleSetting(
                R.string.typing_suggestion_pages_title,
                stringResource(R.string.typing_suggestion_pages_subtitle),
                settings.watch { it.suggestionStrip.swipeForMore },
                info = stringResource(R.string.typing_suggestion_pages_info),
                default = SettingsDefaults.suggestionStrip.swipeForMore,
            ) { scope.launch { repository.setSuggestionsSwipeForMore(it) } }
        }
        // #970: what else the grid offers after the words.
        item(visible = pagesGridOn, level = SettingLevel.ADVANCED) {
            ToggleSetting(
                R.string.typing_suggestion_pages_emoji_title,
                stringResource(R.string.typing_suggestion_pages_emoji_subtitle),
                settings.watch { it.suggestionStrip.pagesEmoji },
                default = SettingsDefaults.suggestionStrip.pagesEmoji,
                info = stringResource(R.string.typing_suggestion_pages_emoji_info),
            ) { scope.launch { repository.setSuggestionPagesEmoji(it) } }
        }
        item(visible = pagesGridOn, level = SettingLevel.ADVANCED) {
            ToggleSetting(
                R.string.typing_suggestion_pages_fancy_title,
                stringResource(R.string.typing_suggestion_pages_fancy_subtitle),
                settings.watch { it.suggestionStrip.pagesFancy },
                default = SettingsDefaults.suggestionStrip.pagesFancy,
                info = stringResource(R.string.typing_suggestion_pages_fancy_info),
            ) { scope.launch { repository.setSuggestionPagesFancy(it) } }
        }
        item(level = SettingLevel.ADVANCED) {
            // HeliBoard's popup: swipe up, keep the finger down, lift on a word.
            ToggleSetting(
                R.string.typing_suggestion_swipe_up_title,
                stringResource(R.string.typing_suggestion_swipe_up_subtitle),
                settings.watch { it.suggestionStrip.swipeUpForMore },
                info = stringResource(R.string.typing_suggestion_swipe_up_info),
                default = SettingsDefaults.suggestionStrip.swipeUpForMore,
            ) { scope.launch { repository.setSuggestionsSwipeUpForMore(it) } }
        }
        item(visible = moreSuggestionsOn, level = SettingLevel.ADVANCED) {
            ToggleSetting(
                R.string.typing_suggestion_expanded_grid_title,
                stringResource(R.string.typing_suggestion_expanded_grid_subtitle),
                settings.watch { it.suggestionStrip.expandedGrid },
                default = SettingsDefaults.suggestionStrip.expandedGrid,
                info = stringResource(R.string.typing_suggestion_expanded_grid_info),
            ) { scope.launch { repository.setSuggestionsExpandedGrid(it) } }
        }
        item(level = SettingLevel.STANDARD) {
            ToggleSetting(
                R.string.typing_suggestion_emoji_slot_title,
                stringResource(R.string.typing_suggestion_emoji_slot_subtitle),
                settings.watch { it.suggestionStrip.emojiTakesSlot },
                info = stringResource(R.string.typing_suggestion_emoji_slot_info),
                default = SettingsDefaults.suggestionStrip.emojiTakesSlot,
            ) { scope.launch { repository.setSuggestionEmojiTakesSlot(it) } }
        }
        item(level = SettingLevel.ADVANCED) {
            // Issue #509: the tail of emoji after the words.
            SliderSetting(
                R.string.typing_suggestion_emoji_count_title,
                subtitle = stringResource(R.string.typing_suggestion_emoji_count_subtitle),
                value = settings.watch { it.suggestionStrip.emojiCount }.toFloat(),
                range = 1f..4f,
                steps = wholeSteps(1f..4f),
                display = { it.toInt().toString() },
                info = stringResource(R.string.typing_suggestion_emoji_count_info),
                default = SettingsDefaults.suggestionStrip.emojiCount.toFloat(),
            ) { scope.launch { repository.setSuggestionEmojiCount(it.toInt()) } }
        }
        item(level = SettingLevel.ADVANCED) {
            // Issue #513: words that stay where the eye expects them.
            // A strip that scrolls sizes each word to fit, so there are no
            // places to keep, and the emoji went on pushing the words aside
            // with this switch on.
            ToggleSetting(
                R.string.typing_suggestion_fixed_slots_title,
                stringResource(
                    if (scrollable) {
                        R.string.typing_suggestion_fixed_slots_scrolls
                    } else {
                        R.string.typing_suggestion_fixed_slots_subtitle
                    },
                ),
                settings.watch { it.suggestionStrip.fixedSlots },
                info = stringResource(R.string.typing_suggestion_fixed_slots_info),
                enabled = !scrollable,
                disabledReason = rememberDisabledReason(
                    stringResource(R.string.typing_suggestion_fixed_slots_scrolls),
                    R.string.typing_suggestion_scroll_title,
                ),
                default = SettingsDefaults.suggestionStrip.fixedSlots,
            ) { scope.launch { repository.setSuggestionFixedSlots(it) } }
        }
        item(level = SettingLevel.ADVANCED) {
            // Issue #510: slots told apart by colour.
            ToggleSetting(
                R.string.typing_suggestion_tinted_title,
                stringResource(R.string.typing_suggestion_tinted_subtitle),
                settings.watch { it.suggestionStrip.tintedSlots },
                info = stringResource(R.string.typing_suggestion_tinted_info),
                default = SettingsDefaults.suggestionStrip.tintedSlots,
            ) { scope.launch { repository.setSuggestionTintedSlots(it) } }
        }
        item(level = SettingLevel.ADVANCED) {
            ToggleSetting(
                R.string.typing_suggestion_scroll_title,
                stringResource(R.string.typing_suggestion_scroll_subtitle),
                scrollable,
                info = stringResource(R.string.typing_suggestion_scroll_info),
                default = SettingsDefaults.suggestionStrip.scrollable,
            ) { scope.launch { repository.setSuggestionScrollable(it) } }
        }
        // The arrow only exists on a strip that scrolls (#890).
        if (scrollable) item {
            ToggleSetting(
                R.string.typing_suggestion_more_arrow_title,
                stringResource(R.string.typing_suggestion_more_arrow_subtitle),
                settings.watch { it.suggestionStrip.moreArrow },
                info = stringResource(R.string.typing_suggestion_more_arrow_info),
                default = SettingsDefaults.suggestionStrip.moreArrow,
            ) { scope.launch { repository.setSuggestionMoreArrow(it) } }
        }
        item(level = SettingLevel.ADVANCED) {
            val once = stringResource(R.string.typing_learn_threshold_once)
            SliderSetting(
                R.string.typing_learn_threshold_title,
                subtitle = stringResource(R.string.typing_learn_threshold_subtitle),
                value = settings.watch { it.suggestionStrip.learnedWordMinCount }.toFloat(),
                range = 1f..5f,
                steps = wholeSteps(1f..5f),
                display = { if (it.toInt() <= 1) once else it.toInt().toString() },
                info = stringResource(R.string.typing_learn_threshold_info),
                default = SettingsDefaults.suggestionStrip.learnedWordMinCount.toFloat(),
            ) { scope.launch { repository.setLearnedWordMinCount(it.toInt()) } }
        }
        // A near miss is only ever offered from the autocorrect branch, so
        // with autocorrect off there is nothing to widen.
        item(visible = autocorrectOn) {
            ToggleSetting(
                R.string.typing_offer_near_miss_title,
                stringResource(R.string.typing_offer_near_miss_subtitle),
                settings.watch { it.suggestionStrip.offerNearMissCorrections },
                info = stringResource(R.string.typing_offer_near_miss_info),
                default = SettingsDefaults.suggestionStrip.offerNearMissCorrections,
            ) { scope.launch { repository.setOfferNearMissCorrections(it) } }
        }
        item(level = SettingLevel.STANDARD) {
            ToggleSetting(
                R.string.typing_ask_before_learning_title,
                stringResource(R.string.typing_ask_before_learning_subtitle),
                askBeforeLearning,
                info = stringResource(R.string.typing_ask_before_learning_info),
                default = SettingsDefaults.suggestionStrip.askBeforeLearning,
            ) { scope.launch { repository.setAskBeforeLearning(it) } }
        }
        item(visible = !askBeforeLearning, level = SettingLevel.ADVANCED) {
            val immediately = stringResource(R.string.typing_new_word_sightings_once)
            SliderSetting(
                R.string.typing_new_word_sightings_title,
                subtitle = stringResource(R.string.typing_new_word_sightings_subtitle),
                value = settings.watch { it.suggestionStrip.newWordSightings }.toFloat(),
                range = 1f..10f,
                steps = wholeSteps(1f..10f),
                display = { if (it.toInt() <= 1) immediately else it.toInt().toString() },
                info = stringResource(R.string.typing_new_word_sightings_info),
                default = SettingsDefaults.suggestionStrip.newWordSightings.toFloat(),
            ) { scope.launch { repository.setNewWordSightings(it.toInt()) } }
        }
        item(level = SettingLevel.ADVANCED) {
            ToggleSetting(
                R.string.typing_suggestions_all_fields_title,
                stringResource(R.string.typing_suggestions_all_fields_subtitle),
                settings.watch { it.suggestionSources.inAllFields },
                info = stringResource(R.string.typing_suggestions_all_fields_info),
                default = SettingsDefaults.suggestionSources.inAllFields,
            ) { scope.launch { repository.setShowSuggestionsInAllFields(it) } }
        }
        item(visible = suggestionsOn) {
            val reason = stripAtRestReason(settings.watch { stripAtRestBlock(it.toolbarBehavior) })
            ToggleSetting(
                R.string.typing_suggestions_first_title,
                reason?.text ?: stringResource(R.string.typing_suggestions_first_subtitle),
                settings.watch { it.suggestionStrip.suggestionsFirst },
                info = stringResource(R.string.typing_suggestions_first_info),
                enabled = reason == null,
                disabledReason = reason,
                default = SettingsDefaults.suggestionStrip.suggestionsFirst,
            ) { scope.launch { repository.setSuggestionsFirst(it) } }
        }
        item(level = SettingLevel.STANDARD) {
            ToggleSetting(
                R.string.typing_primary_center_title,
                stringResource(R.string.typing_primary_center_subtitle),
                settings.watch { it.suggestionStrip.suggestionPrimaryCenter },
                info = stringResource(R.string.typing_primary_center_info),
                default = SettingsDefaults.suggestionStrip.suggestionPrimaryCenter,
            ) { scope.launch { repository.setSuggestionPrimaryCenter(it) } }
        }
        // A scrolling strip draws every word whole, so there is nothing to cut.
        if (!scrollable) item {
            ChoiceSetting(
                R.string.typing_suggestion_overflow_title,
                subtitle = stringResource(R.string.typing_suggestion_overflow_subtitle),
                info = stringResource(R.string.typing_suggestion_overflow_info),
                options = listOf(
                    SuggestionOverflow.MIDDLE to stringResource(R.string.typing_suggestion_overflow_middle),
                    SuggestionOverflow.END to stringResource(R.string.typing_suggestion_overflow_end),
                ),
                selected = settings.watch { it.suggestionStrip.overflow },
                default = SettingsDefaults.suggestionStrip.overflow,
            ) { scope.launch { repository.setSuggestionOverflow(it) } }
        }
        item {
            val permissionContext = LocalContext.current
            // Prominent disclosure before the system prompt, never the prompt on
            // its own: see PermissionDisclosure.
            val contactsPermission =
                rememberDisclosedPermissionRequest(PermissionDisclosures.CONTACT_NAMES) {
                    scope.launch { repository.setContactSuggestions(true) }
                }
            ToggleSetting(
                R.string.typing_contact_names_title,
                stringResource(R.string.typing_contact_names_subtitle),
                settings.watch { it.suggestionSources.contacts },
                info = stringResource(R.string.typing_contact_names_info),
                default = SettingsDefaults.suggestionSources.contacts,
            ) { enabled ->
                when {
                    !enabled -> scope.launch { repository.setContactSuggestions(false) }
                    permissionContext.checkSelfPermission(Manifest.permission.READ_CONTACTS) ==
                        PackageManager.PERMISSION_GRANTED ->
                        scope.launch { repository.setContactSuggestions(true) }
                    else -> contactsPermission()
                }
            }
        }
        item(level = SettingLevel.STANDARD) {
            val permissionContext = LocalContext.current
            val emailPermission =
                rememberDisclosedPermissionRequest(PermissionDisclosures.CONTACT_EMAILS) {
                    scope.launch { repository.setContactEmailSuggestions(true) }
                }
            ToggleSetting(
                R.string.typing_contact_emails_title,
                stringResource(R.string.typing_contact_emails_subtitle),
                contactEmailsOn,
                info = stringResource(R.string.typing_contact_emails_info),
                default = SettingsDefaults.suggestionSources.contactEmails,
            ) { enabled ->
                when {
                    !enabled -> scope.launch { repository.setContactEmailSuggestions(false) }
                    permissionContext.checkSelfPermission(Manifest.permission.READ_CONTACTS) ==
                        PackageManager.PERMISSION_GRANTED ->
                        scope.launch { repository.setContactEmailSuggestions(true) }
                    else -> emailPermission()
                }
            }
        }
        // Its own switch, not a child of the one above (Telegram): addresses
        // in email fields only is a choice of its own.
        item(level = SettingLevel.STANDARD) {
            val permissionContext = LocalContext.current
            val emailPermission =
                rememberDisclosedPermissionRequest(PermissionDisclosures.CONTACT_EMAILS) {
                    scope.launch { repository.setContactEmailSuggestionsInEmailFields(true) }
                }
            ToggleSetting(
                R.string.typing_contact_emails_in_email_fields_title,
                stringResource(R.string.typing_contact_emails_in_email_fields_subtitle),
                settings.watch { it.suggestionSources.contactEmailsInEmailFields },
                info = stringResource(R.string.typing_contact_emails_in_email_fields_info),
                default = SettingsDefaults.suggestionSources.contactEmailsInEmailFields,
            ) { enabled ->
                when {
                    !enabled -> scope.launch { repository.setContactEmailSuggestionsInEmailFields(false) }
                    permissionContext.checkSelfPermission(Manifest.permission.READ_CONTACTS) ==
                        PackageManager.PERMISSION_GRANTED ->
                        scope.launch { repository.setContactEmailSuggestionsInEmailFields(true) }
                    else -> emailPermission()
                }
            }
        }
        item(level = SettingLevel.STANDARD) {
            ToggleSetting(
                R.string.typing_typed_emails_title,
                stringResource(R.string.typing_typed_emails_subtitle),
                settings.watch { it.suggestionSources.typedEmails },
                info = stringResource(R.string.typing_typed_emails_info),
                default = SettingsDefaults.suggestionSources.typedEmails,
            ) { scope.launch { repository.setTypedEmailSuggestions(it) } }
        }
        item(level = SettingLevel.STANDARD) {
            ToggleSetting(
                R.string.typing_email_domains_title,
                stringResource(R.string.typing_email_domains_subtitle),
                settings.watch { it.suggestionSources.emailDomains },
                info = stringResource(R.string.typing_email_domains_info),
                default = SettingsDefaults.suggestionSources.emailDomains,
            ) { scope.launch { repository.setEmailDomainSuggestions(it) } }
        }
        item(level = SettingLevel.STANDARD) {
            // Issue #431: digits typed on their own, completed from their first ones.
            ToggleSetting(
                R.string.typing_typed_numbers_title,
                stringResource(R.string.typing_typed_numbers_subtitle),
                settings.watch { it.suggestionSources.typedNumbers },
                info = stringResource(R.string.typing_typed_numbers_info),
                default = SettingsDefaults.suggestionSources.typedNumbers,
            ) { scope.launch { repository.setTypedNumberSuggestions(it) } }
        }
        item(level = SettingLevel.ADVANCED) {
            ToggleSetting(
                R.string.typing_app_names_title,
                stringResource(R.string.typing_app_names_subtitle),
                settings.watch { it.suggestionSources.appNames },
                info = stringResource(R.string.typing_app_names_info),
                default = SettingsDefaults.suggestionSources.appNames,
            ) { scope.launch { repository.setAppNameSuggestions(it) } }
        }
        // #1453: the words of recent clips and of notes.
        item(level = SettingLevel.STANDARD) {
            ToggleSetting(
                R.string.typing_clipboard_words_title,
                stringResource(R.string.typing_clipboard_words_subtitle),
                settings.watch { it.suggestionSources.clipboardWords },
                info = stringResource(R.string.typing_clipboard_words_info),
                default = SettingsDefaults.suggestionSources.clipboardWords,
            ) { scope.launch { repository.setClipboardWordSuggestions(it) } }
        }
        item(level = SettingLevel.STANDARD) {
            ToggleSetting(
                R.string.typing_notes_words_title,
                stringResource(R.string.typing_notes_words_subtitle),
                settings.watch { it.suggestionSources.notesWords },
                info = stringResource(R.string.typing_notes_words_info),
                default = SettingsDefaults.suggestionSources.notesWords,
            ) { scope.launch { repository.setNotesWordSuggestions(it) } }
        }
        item(level = SettingLevel.STANDARD) {
            ToggleSetting(
                R.string.typing_inline_emoji_search_title,
                stringResource(R.string.typing_inline_emoji_search_subtitle),
                settings.watch { it.suggestionSources.inlineEmojiSearch },
                info = stringResource(R.string.typing_inline_emoji_search_info),
                default = SettingsDefaults.suggestionSources.inlineEmojiSearch,
            ) { scope.launch { repository.setInlineEmojiSearch(it) } }
        }
        item(visible = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R, level = SettingLevel.STANDARD, waitsOnSetting = false) {
            ToggleSetting(
                R.string.typing_inline_autofill_title,
                stringResource(R.string.typing_inline_autofill_subtitle),
                settings.watch { it.suggestionSources.inlineAutofill },
                info = stringResource(R.string.typing_inline_autofill_info),
                default = SettingsDefaults.suggestionSources.inlineAutofill,
            ) { scope.launch { repository.setInlineAutofill(it) } }
        }
        item(
            visible = inlineAutofillOn && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R,
            level = SettingLevel.ADVANCED,
            waitsOnSetting = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R,
        ) {
            ToggleSetting(
                R.string.typing_autofill_beside_words_title,
                stringResource(R.string.typing_autofill_beside_words_subtitle),
                settings.watch { it.suggestionSources.autofillBesideWords },
                info = stringResource(R.string.typing_autofill_beside_words_info),
                default = SettingsDefaults.suggestionSources.autofillBesideWords,
            ) { scope.launch { repository.setAutofillBesideWords(it) } }
        }
        item(visible = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P, level = SettingLevel.STANDARD, waitsOnSetting = false) {
            ToggleSetting(
                R.string.typing_password_manager_chip_title,
                stringResource(R.string.typing_password_manager_chip_subtitle),
                settings.watch { it.suggestionSources.passwordManagerChip },
                info = stringResource(R.string.typing_password_manager_chip_info),
                default = SettingsDefaults.suggestionSources.passwordManagerChip,
            ) { scope.launch { repository.setPasswordManagerChip(it) } }
        }
        item(visible = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P, level = SettingLevel.ADVANCED, waitsOnSetting = false) {
            ToggleSetting(
                R.string.typing_password_manager_chip_wm_pass_title,
                stringResource(R.string.typing_password_manager_chip_wm_pass_subtitle),
                settings.watch { it.suggestionSources.passwordManagerChipWmPassTool },
                info = stringResource(R.string.typing_password_manager_chip_wm_pass_info),
                default = SettingsDefaults.suggestionSources.passwordManagerChipWmPassTool,
            ) { scope.launch { repository.setPasswordManagerChipWmPassTool(it) } }
        }
        item(visible = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R, level = SettingLevel.STANDARD, waitsOnSetting = false) {
            ToggleSetting(
                R.string.typing_smart_replies_title,
                stringResource(R.string.typing_smart_replies_subtitle),
                settings.watch { it.suggestionStrip.systemSmartReplies },
                info = stringResource(R.string.typing_smart_replies_info),
                default = SettingsDefaults.suggestionStrip.systemSmartReplies,
            ) { scope.launch { repository.setSystemSmartReplies(it) } }
        }
        item(level = SettingLevel.ADVANCED) {
            ToggleSetting(
                R.string.typing_skip_typed_word_title,
                stringResource(R.string.typing_skip_typed_word_subtitle),
                settings.watch { it.suggestionStrip.skipTypedWord },
                info = stringResource(R.string.typing_skip_typed_word_info),
                default = SettingsDefaults.suggestionStrip.skipTypedWord,
            ) { scope.launch { repository.setSkipTypedWord(it) } }
        }
        item(level = SettingLevel.ADVANCED) {
            ToggleSetting(
                R.string.typing_compound_parts_title,
                stringResource(R.string.typing_compound_parts_subtitle),
                settings.watch { it.suggestionSources.compoundParts },
                info = stringResource(R.string.typing_compound_parts_info),
                default = SettingsDefaults.suggestionSources.compoundParts,
            ) { scope.launch { repository.setCompoundParts(it) } }
        }
        item(level = SettingLevel.ADVANCED) {
            ToggleSetting(
                R.string.typing_in_addresses_title,
                stringResource(R.string.typing_in_addresses_subtitle),
                settings.watch { it.suggestionSources.inAddresses },
                info = stringResource(R.string.typing_in_addresses_info),
                default = SettingsDefaults.suggestionSources.inAddresses,
            ) { scope.launch { repository.setSuggestInAddresses(it) } }
        }
        item(level = SettingLevel.ADVANCED) {
            ToggleSetting(
                R.string.typing_typed_word_first_title,
                stringResource(R.string.typing_typed_word_first_subtitle),
                settings.watch { it.suggestionStrip.typedWordFirst },
                default = SettingsDefaults.suggestionStrip.typedWordFirst,
                info = stringResource(R.string.typing_typed_word_first_info),
            ) { scope.launch { repository.setTypedWordFirst(it) } }
        }
        item(level = SettingLevel.ADVANCED) {
            ToggleSetting(
                R.string.typing_rank_marks_title,
                stringResource(R.string.typing_rank_marks_subtitle),
                settings.watch { it.suggestionStrip.rankMarks },
                default = SettingsDefaults.suggestionStrip.rankMarks,
                info = stringResource(R.string.typing_rank_marks_info),
            ) { scope.launch { repository.setSuggestionRankMarks(it) } }
        }
        item(level = SettingLevel.STANDARD) {
            ToggleSetting(
                R.string.typing_recent_word_bar_title,
                stringResource(R.string.typing_recent_word_bar_subtitle),
                settings.watch { it.suggestionStrip.recentWordBar },
                info = stringResource(R.string.typing_recent_word_bar_info),
                default = SettingsDefaults.suggestionStrip.recentWordBar,
            ) { scope.launch { repository.setRecentWordBar(it) } }
        }
        // The Retype button (#1189): one place for it, and the subtitle says
        // what keeps it off that bar, every reason at once, without turning
        // anything on by itself.
        item(level = SettingLevel.STANDARD) {
            val place = settings.watch { it.suggestionStrip.retypeButton }
            val recentOn = settings.watch { it.suggestionStrip.recentWordBar }
            // At the start of the strip or stacked in it, the words have no row for the button.
            val recentInline = settings.watch { it.rows.recentWordPlacement != RecentWordPlacement.OWN_ROW }
            val stripHidden = settings.watch { it.toolbarBehavior.stripHidden }
            val blockers = buildList {
                if (place != RetypeButtonPlace.OFF && stripHidden) {
                    add(stringResource(R.string.typing_retype_button_needs_strip))
                }
                if (place == RetypeButtonPlace.RECENT_WORDS_BAR && !recentOn) {
                    add(stringResource(R.string.typing_retype_button_needs_recent))
                }
                if (place == RetypeButtonPlace.RECENT_WORDS_BAR && recentInline) {
                    add(stringResource(R.string.typing_retype_button_needs_own_row))
                }
            }
            ChoiceSetting(
                title = R.string.typing_retype_button_title,
                subtitle = if (blockers.isEmpty()) {
                    stringResource(R.string.typing_retype_button_subtitle)
                } else {
                    blockers.joinToString(" ")
                },
                info = stringResource(R.string.typing_retype_button_info),
                options = listOf(
                    RetypeButtonPlace.OFF to stringResource(R.string.typing_retype_button_off),
                    RetypeButtonPlace.SUGGESTION_BAR to stringResource(R.string.typing_retype_button_strip),
                    RetypeButtonPlace.RECENT_WORDS_BAR to stringResource(R.string.typing_retype_button_recent),
                ),
                selected = place,
                onChange = { scope.launch { repository.setRetypeButton(it) } },
                default = SettingsDefaults.suggestionStrip.retypeButton,
            )
        }
        item(visible = !numberRowOn, level = SettingLevel.ADVANCED) {
            // Issue #181: a word typed on digit-hinted keys also offers the number.
            ToggleSetting(
                R.string.typing_number_prediction_title,
                stringResource(R.string.typing_number_prediction_subtitle),
                settings.watch { it.suggestionStrip.numberPrediction },
                info = stringResource(R.string.typing_number_prediction_info),
                default = SettingsDefaults.suggestionStrip.numberPrediction,
            ) { scope.launch { repository.setNumberPrediction(it) } }
        }
        item(level = SettingLevel.STANDARD) {
            NavRow(
                R.string.typing_group_autopilot_title,
                stringResource(R.string.typing_group_autopilot_subtitle),
                route = "typing/autopilot",
                onClick = onOpenAutopilot,
            )
        }
        item(level = SettingLevel.STANDARD) {
            NavRow(
                R.string.typing_group_octopus_title,
                stringResource(R.string.typing_group_octopus_subtitle),
                route = "typing/octopus",
                onClick = onOpenOctopus,
            )
        }
        item {
            NavRow(
                R.string.typing_personal_dictionary_title,
                stringResource(R.string.typing_personal_dictionary_subtitle),
                route = "dictionary",
                onClick = onOpenDictionary,
            )
        }
        item(level = SettingLevel.STANDARD) {
            NavRow(
                R.string.typing_custom_dictionaries_title,
                stringResource(R.string.typing_custom_dictionaries_subtitle),
                route = "customdictionaries",
                onClick = onOpenCustomDictionaries,
            )
        }
        item(level = SettingLevel.STANDARD) {
            val count = settings.watch { it.suggestionSources.blacklistCount }
            NavRow(
                R.string.typing_blacklist_title,
                if (count == 0) {
                    stringResource(R.string.typing_blacklist_subtitle)
                } else {
                    pluralStringResource(R.plurals.typing_blacklist_count_subtitle, count, count)
                },
                route = "blacklist",
                onClick = onOpenBlacklist,
            )
        }
        item(level = SettingLevel.ADVANCED) {
            val neverSuggest = stringResource(R.string.typing_word_menu_item_never_suggest)
            val add = stringResource(R.string.typing_word_menu_item_add)
            val delete = stringResource(R.string.typing_word_menu_item_delete)
            val synonyms = stringResource(R.string.typing_word_menu_item_synonyms)
            val rank = stringResource(R.string.typing_word_menu_item_rank)
            val correct = stringResource(R.string.typing_word_menu_item_correct)
            val lookUp = stringResource(R.string.typing_word_menu_item_look_up)
            MultiChoiceSetting(
                R.string.typing_word_menu_title,
                subtitle = stringResource(R.string.typing_word_menu_subtitle),
                info = stringResource(R.string.typing_word_menu_info),
                options = WordMenuItem.entries.map { item ->
                    item to when (item) {
                        WordMenuItem.NEVER_SUGGEST -> neverSuggest
                        WordMenuItem.ADD -> add
                        WordMenuItem.DELETE -> delete
                        WordMenuItem.SYNONYMS -> synonyms
                        WordMenuItem.RANK -> rank
                        WordMenuItem.CORRECT -> correct
                        WordMenuItem.LOOK_UP -> lookUp
                    }
                },
                selected = settings.watch { it.suggestionStrip.wordMenuItems },
                default = SettingsDefaults.suggestionStrip.wordMenuItems,
            ) { scope.launch { repository.setWordMenuItems(it) } }
        }
        item(level = SettingLevel.ADVANCED) {
            val weight = stringResource(R.string.typing_rank_control_weight_label)
            val offset = stringResource(R.string.typing_rank_control_offset_label)
            val both = stringResource(R.string.typing_rank_control_both_label)
            ChoiceSetting(
                R.string.typing_rank_control_title,
                subtitle = stringResource(R.string.typing_rank_control_subtitle),
                info = stringResource(R.string.typing_rank_control_info),
                options = RankControl.entries.map { control ->
                    control to when (control) {
                        RankControl.LEARNED_WEIGHT -> weight
                        RankControl.RANK_OFFSET -> offset
                        RankControl.BOTH -> both
                    }
                },
                selected = settings.watch { it.suggestionStrip.rankControl },
                default = SettingsDefaults.suggestionStrip.rankControl,
                detail = { control ->
                    ChoiceDetail(
                        stringResource(
                            when (control) {
                                RankControl.LEARNED_WEIGHT -> R.string.typing_rank_control_weight_desc
                                RankControl.RANK_OFFSET -> R.string.typing_rank_control_offset_desc
                                RankControl.BOTH -> R.string.typing_rank_control_both_desc
                            },
                        ),
                    )
                },
            ) { scope.launch { repository.setRankControl(it) } }
        }
        item(level = SettingLevel.ADVANCED) {
            ToggleSetting(
                R.string.typing_delete_edits_lists_title,
                stringResource(R.string.typing_delete_edits_lists_subtitle),
                settings.watch { it.suggestionStrip.deleteEditsImportedLists },
                info = stringResource(R.string.typing_delete_edits_lists_info),
                default = SettingsDefaults.suggestionStrip.deleteEditsImportedLists,
            ) { scope.launch { repository.setDeleteEditsImportedLists(it) } }
        }
    }
    // What is learned from typing (#134), here beside the personal dictionary.
    LearningGroup(repository, settings)
    // Where Synonyms looks (#321), in the order it asks: a provider is only
    // asked when those above it had nothing or were unreachable.
    ProvidersGroup(
        repository,
        settings,
        ProviderTool.SYNONYMS,
        titleRes = R.string.typing_synonym_sources_title,
        info = stringResource(R.string.typing_synonym_sources_info),
    )
}

/**
 * Autopilot: the touch areas of the letters the word list expects next, and the
 * two ways of seeing what that is doing.
 *
 * Its own page because the three rows below it are meaningless with the feature
 * off, and the suggestions page already carries twenty rows.
 */
@Composable
internal fun TypingAutopilotSettings(
    repository: SettingsRepository,
    settings: LiveSettings,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    // What decides which rows the group holds; each row reads its own value.
    val autopilotOn = settings.watch { it.layoutBehavior.smartHitDetection }
    val showEffect = settings.watch { it.layoutBehavior.autopilotShowEffect }
    SettingsGroup {
        item {
            ToggleSetting(
                R.string.typing_smart_hit_detection_title,
                stringResource(R.string.typing_smart_hit_detection_subtitle),
                autopilotOn,
                info = stringResource(R.string.typing_smart_hit_detection_info),
                default = SettingsDefaults.layoutBehavior.smartHitDetection,
            ) { scope.launch { repository.setSmartHitDetection(it) } }
        }
        if (autopilotOn) {
            item {
                SliderSetting(
                    R.string.typing_autopilot_strength_title,
                    subtitle = stringResource(R.string.typing_autopilot_strength_subtitle),
                    value = settings.watch { it.layoutBehavior.autopilotStrength }.toFloat(),
                    range = 1f..20f,
                    display = { context.safeString(R.string.values_number, it.toInt()) },
                    info = stringResource(R.string.typing_autopilot_strength_info),
                    default = SettingsDefaults.layoutBehavior.autopilotStrength.toFloat(),
                ) { scope.launch { repository.setAutopilotStrength(it.toInt()) } }
            }
            item {
                ToggleSetting(
                    R.string.typing_autopilot_show_title,
                    stringResource(R.string.typing_autopilot_show_subtitle),
                    showEffect,
                    info = stringResource(R.string.typing_autopilot_show_info),
                    default = SettingsDefaults.layoutBehavior.autopilotShowEffect,
                ) { scope.launch { repository.setAutopilotShowEffect(it) } }
            }
            item(visible = showEffect) {
                val valueFormat = stringResource(R.string.typing_value_multiplier_prefix)
                SliderSetting(
                    R.string.typing_autopilot_size_title,
                    subtitle = stringResource(R.string.typing_autopilot_size_subtitle),
                    value = settings.watch { it.layoutBehavior.autopilotVisualScale },
                    range = 1f..3f,
                    display = { valueFormat.format("%.1f".format(it)) },
                    info = stringResource(R.string.typing_autopilot_size_info),
                    default = SettingsDefaults.layoutBehavior.autopilotVisualScale,
                ) { scope.launch { repository.setAutopilotVisualScale(it) } }
            }
            item {
                ToggleSetting(
                    R.string.typing_autopilot_outline_title,
                    stringResource(R.string.typing_autopilot_outline_subtitle),
                    settings.watch { it.layoutBehavior.autopilotOutline },
                    info = stringResource(R.string.typing_autopilot_outline_info),
                    default = SettingsDefaults.layoutBehavior.autopilotOutline,
                ) { scope.launch { repository.setAutopilotOutline(it) } }
            }
            item {
                ToggleSetting(
                    R.string.typing_autopilot_animate_title,
                    stringResource(R.string.typing_autopilot_animate_subtitle),
                    settings.watch { it.layoutBehavior.autopilotAnimate },
                    info = stringResource(R.string.typing_autopilot_animate_info),
                    default = SettingsDefaults.layoutBehavior.autopilotAnimate,
                ) { scope.launch { repository.setAutopilotAnimate(it) } }
            }
        }
    }
}

/**
 * The octopus (discussion #102): a predicted word drawn over the key that would
 * reach it, and the two gestures that take it.
 *
 * Its own page for the same reason autopilot has one — every row below the
 * first is meaningless with the feature off, and the suggestions page is full.
 */
@Composable
internal fun TypingOctopusSettings(
    repository: SettingsRepository,
    settings: LiveSettings,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    // What decides which rows the group holds; each row reads its own value.
    val octopusOn = settings.watch { it.octopus.enabled }
    val glideOn = settings.watch { it.gestureTyping }
    val flickCommits = settings.watch { it.octopus.flickCommits }
    SettingsGroup {
        item {
            ToggleSetting(
                R.string.typing_octopus_enabled_title,
                stringResource(R.string.typing_octopus_enabled_subtitle),
                octopusOn,
                info = stringResource(R.string.typing_octopus_enabled_info),
                default = SettingsDefaults.octopus.enabled,
            ) { scope.launch { repository.setOctopusEnabled(it) } }
        }
        if (octopusOn) {
            item {
                ChoiceSetting(
                    R.string.typing_octopus_placement_title,
                    subtitle = stringResource(R.string.typing_octopus_placement_subtitle),
                    info = stringResource(R.string.typing_octopus_placement_info),
                    options = OctopusPlacement.entries.map { it to stringResource(it.labelRes) },
                    selected = settings.watch { it.octopus.placement },
                    default = SettingsDefaults.octopus.placement,
                ) { scope.launch { repository.setOctopusPlacement(it) } }
            }
            item {
                SliderSetting(
                    R.string.typing_octopus_density_title,
                    subtitle = stringResource(R.string.typing_octopus_density_subtitle),
                    value = settings.watch { it.octopus.density }.toFloat(),
                    range = OctopusSettings.MIN_DENSITY.toFloat()..
                        OctopusSettings.MAX_DENSITY.toFloat(),
                    display = { context.safeString(R.string.values_number, it.toInt()) },
                    info = stringResource(R.string.typing_octopus_density_info),
                    default = SettingsDefaults.octopus.density.toFloat(),
                ) { scope.launch { repository.setOctopusDensity(it.toInt()) } }
            }
            item {
                MultiChoiceSetting(
                    R.string.typing_octopus_kinds_title,
                    subtitle = stringResource(R.string.typing_octopus_kinds_subtitle),
                    info = stringResource(R.string.typing_octopus_kinds_info),
                    options = listOf(
                        OctopusKind.COMPLETION to
                            stringResource(R.string.typing_octopus_kind_completion),
                        OctopusKind.CORRECTION to
                            stringResource(R.string.typing_octopus_kind_correction),
                        OctopusKind.NEXT_WORD to
                            stringResource(R.string.typing_octopus_kind_next_word),
                    ),
                    selected = settings.watch { it.octopus.kinds },
                    default = SettingsDefaults.octopus.kinds,
                ) { scope.launch { repository.setOctopusKinds(it) } }
            }
            // Hidden on a board that does not glide: it is a question about a
            // surface that never appears there.
            item(visible = glideOn) {
                ChoiceSetting(
                    R.string.typing_octopus_glide_title,
                    subtitle = stringResource(R.string.typing_octopus_glide_subtitle),
                    info = stringResource(R.string.typing_octopus_glide_info),
                    options = OctopusDuringGlide.entries.map {
                        it to stringResource(it.labelRes)
                    },
                    selected = settings.watch { it.octopus.duringGlide },
                    default = SettingsDefaults.octopus.duringGlide,
                ) { scope.launch { repository.setOctopusDuringGlide(it) } }
            }
            item {
                ToggleSetting(
                    R.string.typing_octopus_flick_title,
                    stringResource(R.string.typing_octopus_flick_subtitle),
                    flickCommits,
                    info = stringResource(R.string.typing_octopus_flick_info),
                    default = SettingsDefaults.octopus.flickCommits,
                ) { scope.launch { repository.setOctopusFlickCommits(it) } }
            }
            item(visible = flickCommits) {
                ChoiceSetting(
                    R.string.typing_octopus_sensitivity_title,
                    subtitle = stringResource(R.string.typing_octopus_sensitivity_subtitle),
                    info = stringResource(R.string.typing_octopus_sensitivity_info),
                    options = OctopusFlickSensitivity.entries.map {
                        it to stringResource(it.labelRes)
                    },
                    selected = settings.watch { it.octopus.flickSensitivity },
                    default = SettingsDefaults.octopus.flickSensitivity,
                ) { scope.launch { repository.setOctopusFlickSensitivity(it) } }
            }
            item {
                ToggleSetting(
                    R.string.typing_octopus_tap_title,
                    stringResource(R.string.typing_octopus_tap_subtitle),
                    settings.watch { it.octopus.tapCommits },
                    info = stringResource(R.string.typing_octopus_tap_info),
                    default = SettingsDefaults.octopus.tapCommits,
                ) { scope.launch { repository.setOctopusTapCommits(it) } }
            }
            item {
                val valueFormat = stringResource(R.string.typing_value_multiplier_prefix)
                SliderSetting(
                    R.string.typing_octopus_size_title,
                    subtitle = stringResource(R.string.typing_octopus_size_subtitle),
                    value = settings.watch { it.octopus.fontScale },
                    range = OctopusSettings.FONT_SCALE_RANGE,
                    display = { valueFormat.format("%.1f".format(it)) },
                    info = stringResource(R.string.typing_octopus_size_info),
                    default = SettingsDefaults.octopus.fontScale,
                ) { scope.launch { repository.setOctopusFontScale(it) } }
            }
            item {
                ToggleSetting(
                    R.string.typing_octopus_hints_title,
                    stringResource(R.string.typing_octopus_hints_subtitle),
                    settings.watch { it.octopus.suppressHints },
                    info = stringResource(R.string.typing_octopus_hints_info),
                    default = SettingsDefaults.octopus.suppressHints,
                ) { scope.launch { repository.setOctopusSuppressHints(it) } }
            }
            item {
                ToggleSetting(
                    R.string.typing_octopus_long_press_title,
                    stringResource(R.string.typing_octopus_long_press_subtitle),
                    settings.watch { it.octopus.longPressKeys },
                    info = stringResource(R.string.typing_octopus_long_press_info),
                    default = SettingsDefaults.octopus.longPressKeys,
                ) { scope.launch { repository.setOctopusLongPressKeys(it) } }
            }
            item {
                StepperSetting(
                    R.string.typing_octopus_stack_title,
                    subtitle = stringResource(R.string.typing_octopus_stack_subtitle),
                    value = settings.watch { it.octopus.wordsPerKey },
                    range = OctopusSettings.WORDS_PER_KEY_RANGE.toList(),
                    display = { context.safeString(R.string.values_number, it) },
                    info = stringResource(R.string.typing_octopus_stack_info),
                    default = SettingsDefaults.octopus.wordsPerKey,
                ) { scope.launch { repository.setOctopusWordsPerKey(it) } }
            }
        }
    }
}

@Composable
internal fun TypingSmartChipsSettings(
    repository: SettingsRepository,
    settings: LiveSettings,
) {
    val scope = rememberCoroutineScope()
    // What decides which rows the group holds — each switch, and the banner
    // under it when its tools are off; each row reads its own value.
    val smartOn = settings.watch { it.smartSuggestions }
    val calcOn = settings.watch { it.smartCalc }
    val currencyOn = settings.watch { it.smartCurrency }
    val unitsOn = settings.watch { it.smartUnits }
    val datesOn = settings.watch { it.smartChips.dates }
    val weatherOn = settings.watch { it.smartChips.weather }
    val lookupsOn = settings.watch { it.smartChips.lookups }
    val intentsOn = settings.watch { it.smartChips.intents }
    val gifsOn = settings.watch { it.smartChips.gifs }
    val numbersOn = settings.watch { it.smartChips.numbers }
    val coloursOn = settings.watch { it.smartChips.colours }
    val repeatsOn = settings.watch { it.smartChips.repeats }
    val contactsOn = settings.watch { it.smartChips.contacts }
    val noteLinesOn = settings.watch { it.smartChips.noteLines }
    val noteLineClipsOn = settings.watch { NoteLineExtra.CLIPS in it.smartChips.noteLineExtras }
    // The keyboard gates on the usable set, so the banners ask the same one.
    val usable = settings.watch { usableTools(it) }
    SettingsGroup(stringResource(R.string.typing_group_smart_chips_title)) {
        item {
            ToggleSetting(
                R.string.typing_smart_chips_title,
                stringResource(R.string.typing_smart_chips_subtitle),
                smartOn,
                info = stringResource(R.string.typing_smart_chips_info),
                default = SettingsDefaults.smartSuggestions,
            ) { scope.launch { repository.setSmartSuggestions(it) } }
        }
        if (smartOn) {
            item(level = SettingLevel.STANDARD) {
                ToggleSetting(
                    R.string.typing_smart_calc_title,
                    stringResource(R.string.typing_smart_calc_subtitle),
                    calcOn,
                    default = SettingsDefaults.smartCalc,
                    info = stringResource(R.string.typing_smart_calc_info),
                ) { scope.launch { repository.setSmartCalc(it) } }
            }
            // #1651: a chip for each of a sum's two answers.
            item(visible = calcOn, level = SettingLevel.ADVANCED) {
                ToggleSetting(
                    R.string.typing_smart_two_for_sums_title,
                    stringResource(R.string.typing_smart_two_for_sums_subtitle),
                    settings.watch { it.smartChips.twoForSums },
                    info = stringResource(R.string.typing_smart_two_for_sums_info),
                    default = SettingsDefaults.smartChips.twoForSums,
                ) { scope.launch { repository.setSmartChipTwoForSums(it) } }
            }
            chipToolsOffItem(SmartSuggest.Family.CALC, calcOn, usable, repository)
            item(level = SettingLevel.STANDARD) {
                ToggleSetting(
                    R.string.typing_smart_currency_title,
                    stringResource(R.string.typing_smart_currency_subtitle, settings.watch { it.currencyTo }),
                    currencyOn,
                    default = SettingsDefaults.smartCurrency,
                    info = stringResource(R.string.typing_smart_currency_info),
                ) { scope.launch { repository.setSmartCurrency(it) } }
            }
            chipToolsOffItem(SmartSuggest.Family.CURRENCY, currencyOn, usable, repository)
            item(level = SettingLevel.STANDARD) {
                ToggleSetting(
                    R.string.typing_smart_units_title,
                    stringResource(R.string.typing_smart_units_subtitle),
                    unitsOn,
                    default = SettingsDefaults.smartUnits,
                    info = stringResource(R.string.typing_smart_units_info),
                ) { scope.launch { repository.setSmartUnits(it) } }
            }
            chipToolsOffItem(SmartSuggest.Family.UNITS, unitsOn, usable, repository)
            item(level = SettingLevel.ADVANCED) {
                ToggleSetting(
                    R.string.typing_smart_tool_keywords_title,
                    stringResource(R.string.typing_smart_tool_keywords_subtitle),
                    settings.watch { it.smartToolKeywords },
                    info = stringResource(R.string.typing_smart_tool_keywords_info),
                    default = SettingsDefaults.smartToolKeywords,
                ) { scope.launch { repository.setSmartToolKeywords(it) } }
            }
            item(level = SettingLevel.STANDARD) {
                ToggleSetting(
                    R.string.typing_smart_dates_title,
                    stringResource(R.string.typing_smart_dates_subtitle),
                    datesOn,
                    default = SettingsDefaults.smartChips.dates,
                    info = stringResource(R.string.typing_smart_dates_info),
                ) { scope.launch { repository.setSmartChipDates(it) } }
            }
            item(visible = datesOn, level = SettingLevel.ADVANCED) {
                ToggleSetting(
                    R.string.typing_smart_date_words_title,
                    stringResource(R.string.typing_smart_date_words_subtitle),
                    settings.watch { it.smartChips.dateWords },
                    info = stringResource(R.string.typing_smart_date_words_info),
                    default = SettingsDefaults.smartChips.dateWords,
                ) { scope.launch { repository.setSmartChipDateWords(it) } }
            }
            // Issue #1089: the date written the user's own way, or ways.
            item(visible = datesOn, level = SettingLevel.ADVANCED) {
                TextFieldSetting(
                    label = stringResource(R.string.typing_smart_date_formats_title),
                    value = settings.watch { it.smartChips.dateFormats.joinToString(" | ") },
                    hint = stringResource(R.string.typing_smart_date_formats_hint),
                    default = "",
                ) { repository.setSmartChipDateFormats(it) }
            }
            chipToolsOffItem(SmartSuggest.Family.DATES, datesOn, usable, repository)
            item(visible = !OfflineBuild.isThisBuild, level = SettingLevel.STANDARD, waitsOnSetting = false) {
                ToggleSetting(
                    R.string.typing_smart_weather_title,
                    stringResource(R.string.typing_smart_weather_subtitle),
                    weatherOn,
                    default = SettingsDefaults.smartChips.weather,
                    info = stringResource(R.string.typing_smart_weather_info),
                ) { scope.launch { repository.setSmartChipWeather(it) } }
            }
            chipToolsOffItem(SmartSuggest.Family.WEATHER, weatherOn, usable, repository)
            item(level = SettingLevel.STANDARD) {
                ToggleSetting(
                    R.string.typing_smart_lookups_title,
                    stringResource(R.string.typing_smart_lookups_subtitle),
                    lookupsOn,
                    default = SettingsDefaults.smartChips.lookups,
                    info = stringResource(R.string.typing_smart_lookups_info),
                ) { scope.launch { repository.setSmartChipLookups(it) } }
            }
            chipToolsOffItem(SmartSuggest.Family.LOOKUPS, lookupsOn, usable, repository)
            item(level = SettingLevel.ADVANCED) {
                ToggleSetting(
                    R.string.typing_smart_intents_title,
                    stringResource(R.string.typing_smart_intents_subtitle),
                    intentsOn,
                    default = SettingsDefaults.smartChips.intents,
                    info = stringResource(R.string.typing_smart_intents_info),
                ) { scope.launch { repository.setSmartChipIntents(it) } }
            }
            chipToolsOffItem(SmartSuggest.Family.TRANSLATE, intentsOn, usable, repository)
            item(level = SettingLevel.STANDARD) {
                ToggleSetting(
                    R.string.typing_smart_gifs_title,
                    stringResource(R.string.typing_smart_gifs_subtitle),
                    gifsOn,
                    default = SettingsDefaults.smartChips.gifs,
                    info = stringResource(R.string.typing_smart_gifs_info),
                ) { scope.launch { repository.setSmartChipGifs(it) } }
            }
            // Celebrations are read inside the translate hints (see chips.mdx),
            // so with those off the GIF switch has no chips to warn about.
            chipToolsOffItem(
                SmartSuggest.Family.GIFS,
                gifsOn && intentsOn,
                usable,
                repository,
            )
            item(level = SettingLevel.ADVANCED) {
                ToggleSetting(
                    R.string.typing_smart_numbers_title,
                    stringResource(R.string.typing_smart_numbers_subtitle),
                    numbersOn,
                    info = stringResource(R.string.typing_smart_numbers_info),
                    default = SettingsDefaults.smartChips.numbers,
                ) { scope.launch { repository.setSmartChipNumbers(it) } }
            }
            chipToolsOffItem(SmartSuggest.Family.NUMBERS, numbersOn, usable, repository)
            item(level = SettingLevel.ADVANCED) {
                ToggleSetting(
                    R.string.typing_smart_colours_title,
                    stringResource(R.string.typing_smart_colours_subtitle),
                    coloursOn,
                    info = stringResource(R.string.typing_smart_colours_info),
                    default = SettingsDefaults.smartChips.colours,
                ) { scope.launch { repository.setSmartChipColours(it) } }
            }
            item(visible = numbersOn, level = SettingLevel.ADVANCED) {
                ChoiceSetting(
                    R.string.typing_smart_number_grouping_title,
                    subtitle = stringResource(
                        R.string.typing_smart_number_grouping_subtitle,
                    ),
                    options = listOf(
                        NumberGrouping.AUTO to
                            stringResource(R.string.typing_smart_number_grouping_auto),
                        NumberGrouping.WESTERN to
                            stringResource(R.string.typing_smart_number_grouping_western),
                        NumberGrouping.SOUTH_ASIAN to
                            stringResource(
                                R.string.typing_smart_number_grouping_south_asian,
                            ),
                    ),
                    selected = settings.watch { it.smartChips.numberGrouping },
                    default = SettingsDefaults.smartChips.numberGrouping,
                    detail = { style ->
                        ChoiceDetail(stringResource(numberGroupingDescRes(style)))
                    },
                    info = stringResource(R.string.typing_smart_number_grouping_info),
                ) { scope.launch { repository.setSmartChipNumberGrouping(it) } }
            }
            // #656: a contact's name typed → call or text them. Reads the
            // address book, so it asks through the same disclosure as the
            // other contact switches before Android's own prompt.
            item(level = SettingLevel.STANDARD) {
                val permissionContext = LocalContext.current
                val contactsPermission =
                    rememberDisclosedPermissionRequest(PermissionDisclosures.CONTACT_PHONES) {
                        scope.launch { repository.setSmartChipContacts(true) }
                    }
                ToggleSetting(
                    R.string.typing_smart_contacts_title,
                    stringResource(R.string.typing_smart_contacts_subtitle),
                    settings.watch { it.smartChips.contacts },
                    info = stringResource(R.string.typing_smart_contacts_info),
                    default = SettingsDefaults.smartChips.contacts,
                ) { enabled ->
                    when {
                        !enabled -> scope.launch { repository.setSmartChipContacts(false) }
                        permissionContext.checkSelfPermission(Manifest.permission.READ_CONTACTS) ==
                            PackageManager.PERMISSION_GRANTED ->
                            scope.launch { repository.setSmartChipContacts(true) }
                        else -> contactsPermission()
                    }
                }
            }
            item(visible = contactsOn, level = SettingLevel.STANDARD) {
                ChoiceSetting(
                    title = R.string.typing_smart_contact_message_title,
                    subtitle = stringResource(R.string.typing_smart_contact_message_subtitle),
                    options = listOf(
                        com.wasimaster.wmkeyboard.core.settings.ContactMessageApp.SMS to
                            stringResource(R.string.typing_smart_contact_message_sms),
                        com.wasimaster.wmkeyboard.core.settings.ContactMessageApp.WHATSAPP to "WhatsApp",
                        com.wasimaster.wmkeyboard.core.settings.ContactMessageApp.TELEGRAM to "Telegram",
                        com.wasimaster.wmkeyboard.core.settings.ContactMessageApp.SIGNAL to "Signal",
                        com.wasimaster.wmkeyboard.core.settings.ContactMessageApp.ASK to
                            stringResource(R.string.typing_smart_contact_message_ask),
                    ),
                    selected = settings.watch { it.smartChips.contactMessageApp },
                    onChange = { scope.launch { repository.setSmartChipContactMessageApp(it) } },
                    default = SettingsDefaults.smartChips.contactMessageApp,
                    info = stringResource(R.string.typing_smart_contact_message_info),
                )
            }
            // #656: an installed app's name typed → open it.
            item(level = SettingLevel.STANDARD) {
                ToggleSetting(
                    R.string.typing_smart_apps_title,
                    stringResource(R.string.typing_smart_apps_subtitle),
                    settings.watch { it.smartChips.apps },
                    info = stringResource(R.string.typing_smart_apps_info),
                    default = SettingsDefaults.smartChips.apps,
                ) { scope.launch { repository.setSmartChipApps(it) } }
            }
            // #1099: the first words of a line in a note → the line, then the next.
            item(level = SettingLevel.STANDARD) {
                ToggleSetting(
                    R.string.typing_smart_note_lines_title,
                    stringResource(R.string.typing_smart_note_lines_subtitle),
                    noteLinesOn,
                    info = stringResource(R.string.typing_smart_note_lines_info),
                    default = SettingsDefaults.smartChips.noteLines,
                ) { scope.launch { repository.setSmartChipNoteLines(it) } }
            }
            item(visible = noteLinesOn, level = SettingLevel.STANDARD) {
                ChoiceSetting(
                    title = R.string.typing_smart_note_line_join_title,
                    subtitle = stringResource(R.string.typing_smart_note_line_join_subtitle),
                    options = listOf(
                        NoteLineJoin.OWN_LINE to stringResource(R.string.typing_smart_note_line_join_own),
                        NoteLineJoin.SAME_LINE to stringResource(R.string.typing_smart_note_line_join_same),
                        NoteLineJoin.AS_IN_NOTE to stringResource(R.string.typing_smart_note_line_join_note),
                    ),
                    selected = settings.watch { it.smartChips.noteLineJoin },
                    onChange = { scope.launch { repository.setSmartChipNoteLineJoin(it) } },
                    default = SettingsDefaults.smartChips.noteLineJoin,
                    info = stringResource(R.string.typing_smart_note_line_join_info),
                )
            }
            item(visible = noteLinesOn, level = SettingLevel.STANDARD) {
                TextFieldSetting(
                    label = stringResource(R.string.typing_smart_note_line_marks_title),
                    value = settings.watch { it.smartChips.noteLineMarks },
                    hint = stringResource(R.string.typing_smart_note_line_marks_hint),
                    default = SettingsDefaults.smartChips.noteLineMarks,
                ) { repository.setSmartChipNoteLineMarks(it) }
            }
            item(visible = noteLinesOn, level = SettingLevel.ADVANCED) {
                MultiChoiceSetting(
                    R.string.typing_smart_note_line_extras_title,
                    subtitle = stringResource(R.string.typing_smart_note_line_extras_subtitle),
                    info = stringResource(R.string.typing_smart_note_line_extras_info),
                    options = listOf(
                        NoteLineExtra.CLIPS to stringResource(R.string.typing_smart_note_line_extras_clips),
                        NoteLineExtra.PICK_LINE to stringResource(R.string.typing_smart_note_line_extras_pick),
                        NoteLineExtra.ONE_WORD to stringResource(R.string.typing_smart_note_line_extras_word),
                        NoteLineExtra.SHORT_START to stringResource(R.string.typing_smart_note_line_extras_short),
                    ),
                    selected = settings.watch { it.smartChips.noteLineExtras },
                    default = SettingsDefaults.smartChips.noteLineExtras,
                ) { scope.launch { repository.setSmartChipNoteLineExtras(it) } }
            }
            // #1099: Read clips too in incognito as well.
            item(visible = noteLinesOn && noteLineClipsOn, level = SettingLevel.ADVANCED) {
                NoteLineClipsIncognitoSetting(repository, settings)
            }
            // The same text typed a few times in a row → the Text repeat tool,
            // opened on it with the count already set.
            item(level = SettingLevel.ADVANCED) {
                ToggleSetting(
                    R.string.typing_smart_repeats_title,
                    stringResource(R.string.typing_smart_repeats_subtitle),
                    repeatsOn,
                    info = stringResource(R.string.typing_smart_repeats_info),
                    default = SettingsDefaults.smartChips.repeats,
                ) { scope.launch { repository.setSmartChipRepeats(it) } }
            }
            chipToolsOffItem(SmartSuggest.Family.REPEATS, repeatsOn, usable, repository)
            item(visible = repeatsOn, level = SettingLevel.ADVANCED) {
                StepperSetting(
                    R.string.typing_smart_repeat_after_title,
                    stringResource(R.string.typing_smart_repeat_after_subtitle),
                    value = settings.watch { it.smartChips.repeatAfter },
                    range = (TextRepeat.MIN_REPEAT_AFTER..TextRepeat.MAX_REPEAT_AFTER).toList(),
                    display = { it.toString() },
                    default = SettingsDefaults.smartChips.repeatAfter,
                    info = stringResource(R.string.typing_smart_repeat_after_info),
                ) { scope.launch { repository.setSmartChipRepeatAfter(it) } }
            }
            // #665: the gear on a chip takes the text it answered out of the
            // field; this keeps it there instead.
            item(level = SettingLevel.ADVANCED) {
                ToggleSetting(
                    R.string.typing_smart_keep_text_title,
                    stringResource(R.string.typing_smart_keep_text_subtitle),
                    settings.watch { it.smartChips.keepTextOnOpen },
                    info = stringResource(R.string.typing_smart_keep_text_info),
                    default = SettingsDefaults.smartChips.keepTextOnOpen,
                ) { scope.launch { repository.setSmartChipKeepText(it) } }
            }
        }
    }
    // "@gif cats" and the rest (#1242): only while the chips are on at all.
    if (smartOn) SearchShortcutsGroup(repository, settings)
}

/**
 * Under a chip switch that is on: a banner when the tools its chips hand off
 * to are switched off, naming them, with the one press that turns them on
 * (#176). Without it the switch reads on while its chips never show, or show
 * a gear that is not there, and nothing on either screen says why.
 */
private fun SettingsGroupScope.chipToolsOffItem(
    family: SmartSuggest.Family,
    switchOn: Boolean,
    usable: Set<ToolbarTool>,
    repository: SettingsRepository,
) {
    if (!switchOn) return
    // The keyboard gates on the usable set, so the banner asks the same one.
    // A tool this build does not ship is no use to offer.
    val missing = SmartSuggest.missingTools(family, usable, canTurnOn = ::isSupportedTool)
    if (missing.isEmpty()) return
    item {
        val scope = rememberCoroutineScope()
        val names = missing.map { stringResource(toolTitle(it)) }
        StateBanner(
            text = when {
                names.size > 1 -> stringResource(R.string.typing_smart_tools_off_hidden, names[0], names[1])
                SmartSuggest.answersWithoutTool(family) -> stringResource(R.string.typing_smart_tool_off_gear, names[0])
                else -> stringResource(R.string.typing_smart_tool_off_hidden, names[0])
            },
            action = stringResource(CommonR.string.common_enable),
        ) { scope.launch { missing.forEach { repository.setToolEnabled(it, true) } } }
    }
}

/**
 * Android 15+ hid a code from the listener. No Settings screen lifts that:
 * RECEIVE_SENSITIVE_NOTIFICATIONS is signature|role, so only the shell can
 * allow its app op. With Shizuku or root (not in the Play build, same gate as
 * [ShellFeaturesGroup]) a tap does it here; otherwise it copies the adb command.
 */
@Composable
private fun RedactedCodesRow(settings: LiveSettings, onUnblocked: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val useRoot = settings.watch { it.launcher.useRoot }
    LaunchedEffect(Unit) { com.wasimaster.wmkeyboard.core.shell.ShellAccess.init(context) }
    androidx.compose.runtime.SideEffect { com.wasimaster.wmkeyboard.core.shell.ShellAccess.rootAllowed = useRoot }
    val granted = com.wasimaster.wmkeyboard.core.shell.ShellAccess.shizukuGranted
    val shizuku by produceState(granted.value) { granted.collect { value = it } }
    val offered = com.wasimaster.wmkeyboard.core.shell.ShellFeatures.offered
    val shell = offered && (shizuku || (useRoot && com.wasimaster.wmkeyboard.core.shell.ShellAccess.suPresent))
    val copied = stringResource(R.string.typing_otp_redacted_copied)
    WmRow(
        title = stringResource(R.string.typing_otp_redacted_title),
        icon = SettingsRowIcons[R.string.typing_otp_redacted_title],
        subtitle = stringResource(
            when {
                shell -> R.string.typing_otp_redacted_subtitle_shell
                offered -> R.string.typing_otp_redacted_subtitle_shizuku
                else -> R.string.typing_otp_redacted_subtitle
            },
        ),
    ) {
        if (shell) {
            scope.launch {
                val ok = com.wasimaster.wmkeyboard.core.shell.ShellGrants.allowSensitiveNotifications(
                    context,
                    "com.wasimaster.wmkeyboard.core.media.MediaNotificationListener",
                ) == true
                if (ok) {
                    NotificationOtpCapture.clearRedacted(context)
                    onUnblocked()
                }
                com.wasimaster.wmkeyboard.core.util.AppToast.makeText(
                    context,
                    if (ok) R.string.typing_otp_redacted_unblocked else R.string.shell_access_result_failed,
                    com.wasimaster.wmkeyboard.core.util.AppToast.LENGTH_LONG,
                ).show()
            }
        } else {
            val command = "adb shell cmd appops set --user 0 " +
                "${context.packageName} RECEIVE_SENSITIVE_NOTIFICATIONS allow"
            context.getSystemService(android.content.ClipboardManager::class.java)
                ?.setPrimaryClip(android.content.ClipData.newPlainText("adb", command))
            com.wasimaster.wmkeyboard.core.util.AppToast.makeText(context, copied, com.wasimaster.wmkeyboard.core.util.AppToast.LENGTH_LONG).show()
        }
    }
}

@Composable
internal fun TypingCodesSettings(
    repository: SettingsRepository,
    settings: LiveSettings,
) {
    val scope = rememberCoroutineScope()
    val notificationCodesGranted = rememberGrantState(::hasNotificationAccess)
    val minutesFormat = stringResource(R.string.values_minutes)
    // Decides which rows the group holds; the rows read everything else.
    val otpOn = settings.watch { it.otp.enabled }
    val otpContext = LocalContext.current
    var codesUnblocked by remember {
        mutableStateOf(com.wasimaster.wmkeyboard.core.shell.ShellGrants.readsSensitiveNotifications(otpContext))
    }
    val codesRedacted = remember(otpOn) {
        val at = NotificationOtpCapture.lastRedactedAt(otpContext)
        at > 0L && System.currentTimeMillis() - at < 7L * 24 * 60 * 60 * 1000
    }
    SettingsGroup(stringResource(R.string.typing_group_otp_title)) {
        item {
            val accessContext = LocalContext.current
            val codesAccess = rememberDisclosedSpecialAccess(SpecialAccess.NOTIFICATION_CODES)
            ToggleSetting(
                R.string.typing_otp_chip_title,
                stringResource(R.string.typing_otp_chip_subtitle),
                otpOn,
                info = stringResource(R.string.typing_otp_chip_info),
                default = SettingsDefaults.otp.enabled,
            ) { on ->
                scope.launch { repository.setOtpChipEnabled(on) }
                // Disclosure then the grant screen, the first time it goes on —
                // but not when access is already there, which is the common
                // case for a toggle flipped off and on again.
                if (on && !hasNotificationAccess(accessContext)) codesAccess()
            }
        }
        // Waiting on the switch rather than gone behind it (#1112); the two
        // notices go for good once access is there, so they never grey in.
        dependsOn(otpOn) {
            item(visible = !notificationCodesGranted, waitsOnSetting = false) {
                val codesAccessRow =
                    rememberDisclosedSpecialAccess(SpecialAccess.NOTIFICATION_CODES)
                NavRow(
                    R.string.typing_otp_access_title,
                    stringResource(R.string.typing_otp_access_subtitle),
                ) { codesAccessRow() }
            }
            // Android's own redaction: said here because the chip simply never comes.
            item(visible = codesRedacted && !codesUnblocked, waitsOnSetting = false) {
                RedactedCodesRow(settings) { codesUnblocked = true }
            }
            item(level = SettingLevel.ADVANCED) {
                ToggleSetting(
                    R.string.typing_otp_code_fields_title,
                    stringResource(R.string.typing_otp_code_fields_subtitle),
                    settings.watch { it.otp.codeFieldsOnly },
                    info = stringResource(R.string.typing_otp_code_fields_info),
                    default = SettingsDefaults.otp.codeFieldsOnly,
                ) { scope.launch { repository.setOtpCodeFieldsOnly(it) } }
            }
            item(level = SettingLevel.ADVANCED) {
                SliderSetting(
                    R.string.typing_otp_expiry_title,
                    subtitle = stringResource(R.string.typing_otp_expiry_subtitle),
                    value = settings.watch { it.otp.expiryMinutes }.toFloat(),
                    range = 1f..10f,
                    steps = wholeSteps(1f..10f),
                    display = { minutesFormat.format(it.toInt()) },
                    default = SettingsDefaults.otp.expiryMinutes.toFloat(),
                    info = stringResource(R.string.typing_otp_expiry_info),
                ) { scope.launch { repository.setOtpExpiryMinutes(it.toInt()) } }
            }
            item(level = SettingLevel.STANDARD) {
                ToggleSetting(
                    R.string.typing_otp_dismiss_title,
                    stringResource(R.string.typing_otp_dismiss_subtitle),
                    settings.watch { it.otp.dismissNotification },
                    info = stringResource(R.string.typing_otp_dismiss_info),
                    default = SettingsDefaults.otp.dismissNotification,
                ) { scope.launch { repository.setOtpDismissNotification(it) } }
            }
            // #992: for wordings the built-in English, Chinese, Japanese and
            // Korean code words miss.
            item(level = SettingLevel.STANDARD) {
                TextFieldSetting(
                    label = stringResource(R.string.typing_otp_keywords_title),
                    value = settings.watch { it.otp.extraKeywords },
                    hint = stringResource(R.string.typing_otp_keywords_hint),
                    default = SettingsDefaults.otp.extraKeywords,
                ) { repository.setOtpExtraKeywords(it) }
            }
        }
        // Outside the enabled block on purpose: this governs how *every* code
        // is typed, including one pasted from the clipboard, which needs no
        // notification access at all.
        item(level = SettingLevel.ADVANCED) {
            ToggleSetting(
                R.string.typing_otp_per_digit_title,
                stringResource(R.string.typing_otp_per_digit_subtitle),
                settings.watch { it.otp.perDigitEntry },
                info = stringResource(R.string.typing_otp_per_digit_info),
                default = SettingsDefaults.otp.perDigitEntry,
            ) { scope.launch { repository.setOtpPerDigitEntry(it) } }
        }
    }
}

/**
 * "Forget" for the learned swipe style (issue #52): a confirm, then the
 * files go and a running keyboard is told to drop its copies. Its own row
 * rather than a corner of "Delete learned words", which takes the personal
 * dictionary with it.
 */
/**
 * The tap model's "forget", the twin of [ForgetSwipeStyleRow] for taps: a
 * confirmed reset that deletes the learned tap positions and tells a running
 * keyboard through its own version signal.
 */
@Composable
private fun ForgetTapModelRow(repository: SettingsRepository) {
    val scope = rememberCoroutineScope()
    var confirm by remember { mutableStateOf(false) }
    TextButton(
        onClick = { confirm = true },
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
    ) { Text(stringResource(R.string.typing_adapt_taps_forget)) }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(stringResource(R.string.typing_adapt_taps_forget_title)) },
            text = { Text(stringResource(R.string.typing_adapt_taps_forget_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirm = false
                    scope.launch { repository.forgetTapModel() }
                }) { Text(stringResource(CommonR.string.common_reset)) }
            },
            dismissButton = {
                TextButton(onClick = { confirm = false }) {
                    Text(stringResource(CommonR.string.common_cancel))
                }
            },
        )
    }
}

@Composable
private fun ForgetSwipeStyleRow(repository: SettingsRepository) {
    val scope = rememberCoroutineScope()
    var confirm by remember { mutableStateOf(false) }
    TextButton(
        onClick = { confirm = true },
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
    ) { Text(stringResource(R.string.typing_glide_swipe_style_forget)) }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(stringResource(R.string.typing_glide_swipe_style_forget_title)) },
            text = { Text(stringResource(R.string.typing_glide_swipe_style_forget_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirm = false
                    scope.launch { repository.forgetSwipeStyle() }
                }) { Text(stringResource(CommonR.string.common_reset)) }
            },
            dismissButton = {
                TextButton(onClick = { confirm = false }) {
                    Text(stringResource(CommonR.string.common_cancel))
                }
            },
        )
    }
}

@Composable
internal fun TypingGesturesSettings(
    repository: SettingsRepository,
    settings: LiveSettings,
    onNavigate: (String) -> Unit,
) {
    val glideOn = settings.watch { it.gestureTyping }
    val setGlide = rememberGlideTypingSwitch(repository, settings)
    // A hub of three pages (SETTINGS_REDESIGN.md §4). Glide typing's master
    // switch stays on its row here, so the one thing most people come to this
    // screen for is a press away, and the page behind it holds the rest.
    SettingsGroup {
        item {
            ToggleNavRow(
                R.string.typing_group_glide_title,
                stringResource(R.string.typing_page_glide_subtitle),
                checked = glideOn,
                route = "typing/gestures/glide",
                info = stringResource(R.string.typing_glide_typing_info),
                default = SettingsDefaults.gestureTyping,
                onChange = setGlide,
                onOpen = { onNavigate("typing/gestures/glide") },
            )
        }
        item {
            NavRow(
                R.string.typing_page_spacebar_title,
                stringResource(R.string.typing_page_spacebar_subtitle),
                route = "typing/gestures/spacebar",
            ) { onNavigate("typing/gestures/spacebar") }
        }
        item {
            NavRow(
                R.string.typing_page_flicks_title,
                stringResource(R.string.typing_page_flicks_subtitle),
                route = "typing/gestures/flicks",
            ) { onNavigate("typing/gestures/flicks") }
        }
    }
}

/**
 * Glide typing: the switch, what a letter swipe does, two-thumb typing, the
 * picker, the vocabulary, the decoder's tuning fold and the trail. The first
 * of the three pages under Gestures.
 */
@Composable
internal fun TypingGlideSettings(
    repository: SettingsRepository,
    settings: LiveSettings,
    onNavigate: (String) -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    // What decides which rows the groups hold; each row reads its own value.
    val glideOn = settings.watch { it.gestureTyping }
    val setGlide = rememberGlideTypingSwitch(repository, settings)
    val swipeAction = settings.watch { it.letterSwipeAction }
    val shiftCapitals = settings.watch { it.gesture.shiftGlideCapitals }
    val twoThumb = settings.watch { it.gesture.twoThumbGlide }
    val twoThumbWordEnd = settings.watch { it.gesture.twoThumbWordEnd }
    val retypes = settings.watch { it.gesture.twoThumbBackspace } == TwoThumbBackspace.RETYPE_WORD ||
        settings.watch { it.suggestionStrip.retypeButton } != RetypeButtonPlace.OFF
    // Two-thumb typing turns off the features that read one swipe as a
    // whole word (#745). Their rows stay editable, since the values come
    // back when it is turned off, but say so instead of their usual line.
    val offWithTwoThumb = stringResource(R.string.typing_off_with_two_thumb)
    val pickerOn = settings.watch { it.gesture.ambiguityPicker }
    val pauseLettersOn = settings.watch { it.gesture.pauseLetters }
    val pickerAsksAtEveryPause =
        settings.watch { it.gesture.pickerSensitivity == GlidePickerSensitivity.EVERY_PAUSE }
    val learnSwipeStyle = settings.watch { it.gesture.learnSwipeStyle }
    val loopDouble = settings.watch { it.gesture.loopDouble }
    val languageRadii = settings.watch { it.gesture.tolerancesByLanguage.keys.sorted() }
    val wiggleDouble = settings.watch { it.gesture.wiggleDouble }
    val wordPreview = settings.watch { it.gesture.wordPreview }
    // Untitled: the page is named Glide typing already.
    SettingsGroup {
        item {
            ToggleSetting(
                R.string.typing_glide_typing_title,
                stringResource(R.string.typing_glide_typing_subtitle),
                glideOn,
                info = stringResource(R.string.typing_glide_typing_info),
                default = SettingsDefaults.gestureTyping,
                onChange = setGlide,
            )
        }
        // What a letter swipe does — glide a word, handwrite it (not on
        // F-Droid: it needs the ML Kit handwriting model), or slide to one key and
        // type it on the lift (#658). Only relevant once letter swipes are
        // switched on above.
        item(visible = glideOn, level = SettingLevel.STANDARD) {
            ChoiceSetting(
                title = R.string.typing_letter_swipe_action_title,
                subtitle = stringResource(R.string.typing_letter_swipe_action_subtitle),
                info = stringResource(R.string.typing_letter_swipe_action_info),
                options = listOf(
                    LetterSwipeAction.TYPE_WORDS to
                        stringResource(R.string.typing_letter_swipe_type_words_label),
                    LetterSwipeAction.HANDWRITE to
                        stringResource(R.string.typing_letter_swipe_handwrite_label),
                    LetterSwipeAction.SELECT_KEY to
                        stringResource(R.string.typing_letter_swipe_select_key_label),
                ),
                selected = swipeAction,
                onChange = { scope.launch { repository.setLetterSwipeAction(it) } },
                default = SettingsDefaults.letterSwipeAction,
                detail = { action ->
                    ChoiceDetail(
                        stringResource(
                            when (action) {
                                LetterSwipeAction.HANDWRITE -> R.string.typing_letter_swipe_handwrite_desc
                                LetterSwipeAction.SELECT_KEY -> R.string.typing_letter_swipe_select_key_desc
                                LetterSwipeAction.TYPE_WORDS -> R.string.typing_letter_swipe_type_words_desc
                            },
                        ),
                    )
                },
            )
        }
        if (glideOn) {
            // Glide-word only: crossing the spacebar to chain words has no
            // meaning when a swipe draws handwriting instead.
            if (swipeAction == LetterSwipeAction.TYPE_WORDS) {
                item(level = SettingLevel.ADVANCED) {
                    ToggleSetting(
                        R.string.typing_space_glide_multiword_title,
                        if (twoThumb) offWithTwoThumb else stringResource(R.string.typing_space_glide_multiword_subtitle),
                        settings.watch { it.gesture.spaceGlideMultiWord },
                        info = stringResource(R.string.typing_space_glide_multiword_info),
                        default = SettingsDefaults.gesture.spaceGlideMultiWord,
                    ) { scope.launch { repository.setGestureSpaceMultiWord(it) } }
                }
                // Two-thumb typing (#638), and its word-end choice only while
                // it is on. The typed-letters switch (#595) is what two-thumb
                // typing already does, so it shows only while that is off.
                item(level = SettingLevel.STANDARD) {
                    ToggleSetting(
                        R.string.typing_two_thumb_title,
                        stringResource(R.string.typing_two_thumb_subtitle),
                        twoThumb,
                        info = stringResource(R.string.typing_two_thumb_info),
                        default = SettingsDefaults.gesture.twoThumbGlide,
                    ) { scope.launch { repository.setGestureTwoThumb(it) } }
                }
                item(visible = twoThumb, level = SettingLevel.ADVANCED) {
                    ChoiceSetting(
                        title = R.string.typing_two_thumb_word_end_title,
                        subtitle = stringResource(R.string.typing_two_thumb_word_end_subtitle),
                        info = stringResource(R.string.typing_two_thumb_word_end_info),
                        options = listOf(
                            TwoThumbWordEnd.SPACE to
                                stringResource(R.string.typing_two_thumb_word_end_space_label),
                            TwoThumbWordEnd.ALL_UP to
                                stringResource(R.string.typing_two_thumb_word_end_all_up_label),
                            TwoThumbWordEnd.LIFT to
                                stringResource(R.string.typing_two_thumb_word_end_lift_label),
                        ),
                        selected = twoThumbWordEnd,
                        onChange = { scope.launch { repository.setGestureTwoThumbWordEnd(it) } },
                        default = SettingsDefaults.gesture.twoThumbWordEnd,
                    )
                }
                item(visible = twoThumb, level = SettingLevel.ADVANCED) {
                    TwoThumbWordsOnlyRow(repository, settings, scope)
                }
                // How long the thumbs have to stay off before an all-up word
                // ends (#674, #676); only the all-up word end has a pause.
                item(visible = twoThumb && twoThumbWordEnd == TwoThumbWordEnd.ALL_UP, level = SettingLevel.ADVANCED) {
                    val msFormat = stringResource(R.string.typing_value_milliseconds)
                    SliderSetting(
                        R.string.typing_two_thumb_pause_title,
                        subtitle = stringResource(R.string.typing_two_thumb_pause_subtitle),
                        value = settings.watch { it.gesture.twoThumbPauseMs }.toFloat(),
                        range = TWO_THUMB_PAUSE_RANGE.first.toFloat()..TWO_THUMB_PAUSE_RANGE.last.toFloat(),
                        display = { msFormat.format(it.roundToInt()) },
                        info = stringResource(R.string.typing_two_thumb_pause_info),
                        default = SettingsDefaults.gesture.twoThumbPauseMs.toFloat(),
                    ) { scope.launch { repository.setGestureTwoThumbPauseMs(it.roundToInt()) } }
                }
                // The tapped-word pause, the one-letter floor, the space taken
                // back and the band over the pause (#747): all-up only too.
                // The first three follow the swiped-word pause until they are
                // set (#841), so Reset shows only on one that was, and clears
                // it rather than writing the number it shipped at.
                item(visible = twoThumb && twoThumbWordEnd == TwoThumbWordEnd.ALL_UP, level = SettingLevel.ADVANCED) {
                    val msFormat = stringResource(R.string.typing_value_milliseconds)
                    val set = settings.watch { it.gesture.twoThumbTapPauseSet }
                    SliderSetting(
                        R.string.typing_two_thumb_tap_pause_title,
                        subtitle = stringResource(R.string.typing_two_thumb_tap_pause_subtitle),
                        value = settings.watch { it.gesture.twoThumbTapPauseMs }.toFloat(),
                        range = TWO_THUMB_PAUSE_RANGE.first.toFloat()..TWO_THUMB_PAUSE_RANGE.last.toFloat(),
                        display = { msFormat.format(it.roundToInt()) },
                        info = stringResource(R.string.typing_two_thumb_tap_pause_info),
                        default = settings.watch { it.gesture.twoThumbPauseMs }.toFloat(),
                        onReset = if (set) {
                            { scope.launch { repository.resetGestureTwoThumbTapPauseMs() } }
                        } else {
                            null
                        },
                    ) { scope.launch { repository.setGestureTwoThumbTapPauseMs(it.roundToInt()) } }
                }
                item(visible = twoThumb && twoThumbWordEnd == TwoThumbWordEnd.ALL_UP, level = SettingLevel.ADVANCED) {
                    val msFormat = stringResource(R.string.typing_value_milliseconds)
                    val set = settings.watch { it.gesture.twoThumbOneLetterPauseSet }
                    SliderSetting(
                        R.string.typing_two_thumb_one_letter_pause_title,
                        subtitle = stringResource(R.string.typing_two_thumb_one_letter_pause_subtitle),
                        value = settings.watch { it.gesture.twoThumbOneLetterPauseMs }.toFloat(),
                        range = TWO_THUMB_PAUSE_RANGE.first.toFloat()..TWO_THUMB_PAUSE_RANGE.last.toFloat(),
                        display = { msFormat.format(it.roundToInt()) },
                        info = stringResource(R.string.typing_two_thumb_one_letter_pause_info),
                        default = settings.watch { minOf(it.gesture.twoThumbPauseMs, it.gesture.twoThumbTapPauseMs) }.toFloat(),
                        onReset = if (set) {
                            { scope.launch { repository.resetGestureTwoThumbOneLetterPauseMs() } }
                        } else {
                            null
                        },
                    ) { scope.launch { repository.setGestureTwoThumbOneLetterPauseMs(it.roundToInt()) } }
                }
                item(visible = twoThumb && twoThumbWordEnd == TwoThumbWordEnd.ALL_UP, level = SettingLevel.ADVANCED) {
                    val msFormat = stringResource(R.string.typing_value_milliseconds)
                    val off = stringResource(R.string.typing_two_thumb_retract_off)
                    SliderSetting(
                        R.string.typing_two_thumb_retract_title,
                        subtitle = stringResource(R.string.typing_two_thumb_retract_subtitle),
                        value = settings.watch { it.gesture.twoThumbRetractWindowMs }.toFloat(),
                        range = TWO_THUMB_RETRACT_RANGE.first.toFloat()..TWO_THUMB_RETRACT_RANGE.last.toFloat(),
                        display = { if (it.roundToInt() == 0) off else msFormat.format(it.roundToInt()) },
                        info = stringResource(R.string.typing_two_thumb_retract_info),
                        default = settings.watch {
                            (it.gesture.twoThumbPauseMs * 2).coerceIn(TWO_THUMB_RETRACT_RANGE)
                        }.toFloat(),
                        onReset = if (settings.watch { it.gesture.twoThumbRetractWindowSet }) {
                            { scope.launch { repository.resetGestureTwoThumbRetractWindowMs() } }
                        } else {
                            null
                        },
                    ) { scope.launch { repository.setGestureTwoThumbRetractWindowMs(it.roundToInt()) } }
                }
                item(visible = twoThumb && twoThumbWordEnd == TwoThumbWordEnd.ALL_UP, level = SettingLevel.ADVANCED) {
                    ToggleSetting(
                        R.string.typing_two_thumb_pause_band_title,
                        stringResource(R.string.typing_two_thumb_pause_band_subtitle),
                        settings.watch { it.gesture.twoThumbPauseBand },
                        info = stringResource(R.string.typing_two_thumb_pause_band_info),
                        default = SettingsDefaults.gesture.twoThumbPauseBand,
                    ) { scope.launch { repository.setGestureTwoThumbPauseBand(it) } }
                }
                // Whether either pause ends a Pinyin reading too (45ec65bda kept it open).
                item(visible = twoThumb && twoThumbWordEnd != TwoThumbWordEnd.SPACE, level = SettingLevel.ADVANCED) {
                    TwoThumbPinyinPauseRow(repository, settings, scope)
                }
                item(visible = !twoThumb, level = SettingLevel.ADVANCED) {
                    ToggleSetting(
                        R.string.typing_swipe_continues_typed_title,
                        stringResource(R.string.typing_swipe_continues_typed_subtitle),
                        settings.watch { it.gesture.swipeContinuesTyped },
                        info = stringResource(R.string.typing_swipe_continues_typed_info),
                        default = SettingsDefaults.gesture.swipeContinuesTyped,
                    ) { scope.launch { repository.setGestureSwipeContinuesTyped(it) } }
                }
                item(level = SettingLevel.STANDARD) {
                    ToggleSetting(
                        R.string.typing_shift_glide_capitals_title,
                        if (twoThumb) offWithTwoThumb else stringResource(R.string.typing_shift_glide_capitals_subtitle),
                        shiftCapitals,
                        info = stringResource(R.string.typing_shift_glide_capitals_info),
                        default = SettingsDefaults.gesture.shiftGlideCapitals,
                    ) { scope.launch { repository.setGestureShiftCapitals(it) } }
                }
                // #1386: the delete key and the strip as places a stroke can go.
                item(level = SettingLevel.STANDARD) {
                    ToggleSetting(
                        R.string.typing_glide_edit_targets_title,
                        stringResource(R.string.typing_glide_edit_targets_subtitle),
                        settings.watch { it.gesture.glideEditTargets },
                        info = stringResource(R.string.typing_glide_edit_targets_info),
                        default = SettingsDefaults.gesture.glideEditTargets,
                    ) { scope.launch { repository.setGestureEditTargets(it) } }
                }
                // How a crossing reads, only while crossings mean anything.
                item(visible = shiftCapitals, level = SettingLevel.ADVANCED) {
                    ChoiceSetting(
                        title = R.string.typing_shift_glide_mode_title,
                        subtitle = if (twoThumb) offWithTwoThumb else stringResource(R.string.typing_shift_glide_mode_subtitle),
                        info = stringResource(R.string.typing_shift_glide_mode_info),
                        options = listOf(
                            ShiftGlideMode.WORD to
                                stringResource(R.string.typing_shift_glide_mode_word_label),
                            ShiftGlideMode.LETTER to
                                stringResource(R.string.typing_shift_glide_mode_letter_label),
                        ),
                        selected = settings.watch { it.gesture.shiftGlideMode },
                        onChange = { scope.launch { repository.setGestureShiftGlideMode(it) } },
                        default = SettingsDefaults.gesture.shiftGlideMode,
                    )
                }
                item(level = SettingLevel.STANDARD) {
                    ToggleSetting(
                        R.string.typing_glide_picker_title,
                        if (twoThumb) offWithTwoThumb else stringResource(R.string.typing_glide_picker_subtitle),
                        pickerOn,
                        info = stringResource(R.string.typing_glide_picker_info),
                        default = SettingsDefaults.gesture.ambiguityPicker,
                    ) { scope.launch { repository.setGestureAmbiguityPicker(it) } }
                }
                // The picker's own knobs, only while it is on: how sure the
                // keyboard has to be, how long to hold, whether a sure stroke
                // can still be second-guessed, how many words to offer, and
                // whether a pick can carry on into the next word.
                if (pickerOn) {
                    item(level = SettingLevel.ADVANCED) {
                        ChoiceSetting(
                            title = R.string.typing_glide_picker_sensitivity_title,
                            subtitle = if (twoThumb) offWithTwoThumb else stringResource(R.string.typing_glide_picker_sensitivity_subtitle),
                            info = stringResource(R.string.typing_glide_picker_sensitivity_info),
                            options = GlidePickerSensitivity.entries.map { it to stringResource(it.labelRes) },
                            selected = settings.watch { it.gesture.pickerSensitivity },
                            onChange = { scope.launch { repository.setGesturePickerSensitivity(it) } },
                            default = SettingsDefaults.gesture.pickerSensitivity,
                            detail = { tier -> ChoiceDetail(stringResource(glidePickerSensitivityDescRes(tier))) },
                        )
                    }
                }
                // The hold is shared with the letters a pause offers (#1519),
                // so it shows while either of them is on.
                if (pickerOn || pauseLettersOn) {
                    item(level = SettingLevel.ADVANCED) {
                        val msFormat = stringResource(R.string.typing_value_milliseconds)
                        SliderSetting(
                            R.string.typing_glide_picker_dwell_title,
                            subtitle = if (twoThumb) offWithTwoThumb else stringResource(R.string.typing_glide_picker_dwell_subtitle),
                            value = settings.watch { it.gesture.pickerDwellMs }.toFloat(),
                            range = GlidePickerDwellMsRange.first.toFloat()..GlidePickerDwellMsRange.last.toFloat(),
                            display = { msFormat.format(it.roundToInt()) },
                            info = stringResource(R.string.typing_glide_picker_dwell_info),
                            default = SettingsDefaults.gesture.pickerDwellMs.toFloat(),
                        ) { scope.launch { repository.setGesturePickerDwellMs(it.roundToInt()) } }
                    }
                    // Redundant under "Every pause", which already asks at
                    // the first hold; the word picker's alone.
                    item(visible = pickerOn && !pickerAsksAtEveryPause, level = SettingLevel.ADVANCED) {
                        ToggleSetting(
                            R.string.typing_glide_picker_hold_title,
                            if (twoThumb) offWithTwoThumb else stringResource(R.string.typing_glide_picker_hold_subtitle),
                            settings.watch { it.gesture.pickerHoldToAsk },
                            info = stringResource(R.string.typing_glide_picker_hold_info),
                            default = SettingsDefaults.gesture.pickerHoldToAsk,
                        ) { scope.launch { repository.setGesturePickerHoldToAsk(it) } }
                    }
                }
                if (pickerOn) {
                    item(level = SettingLevel.ADVANCED) {
                        val numberFormat = stringResource(R.string.values_number)
                        SliderSetting(
                            R.string.typing_glide_picker_choices_title,
                            subtitle = if (twoThumb) offWithTwoThumb else stringResource(R.string.typing_glide_picker_choices_subtitle),
                            value = settings.watch { it.gesture.pickerChoices }.toFloat(),
                            range = GlidePickerChoicesRange.first.toFloat()..GlidePickerChoicesRange.last.toFloat(),
                            display = { numberFormat.format(it.roundToInt()) },
                            info = stringResource(R.string.typing_glide_picker_choices_info),
                            default = SettingsDefaults.gesture.pickerChoices.toFloat(),
                        ) { scope.launch { repository.setGesturePickerChoices(it.roundToInt()) } }
                    }
                    // A pick without lifting, and the next word after it (#1639).
                    item(level = SettingLevel.ADVANCED) {
                        ToggleSetting(
                            R.string.typing_glide_picker_carry_title,
                            if (twoThumb) offWithTwoThumb else stringResource(R.string.typing_glide_picker_carry_subtitle),
                            settings.watch { it.gesture.pickerCarryOn },
                            info = stringResource(R.string.typing_glide_picker_carry_info),
                            default = SettingsDefaults.gesture.pickerCarryOn,
                        ) { scope.launch { repository.setGesturePickerCarryOn(it) } }
                    }
                }
                // A pause on a key offers its extra letters mid-glide (#1519):
                // the other thing holding still can ask for.
                item(level = SettingLevel.STANDARD) {
                    ToggleSetting(
                        R.string.typing_glide_pause_letters_title,
                        if (twoThumb) offWithTwoThumb else stringResource(R.string.typing_glide_pause_letters_subtitle),
                        pauseLettersOn,
                        info = stringResource(R.string.typing_glide_pause_letters_info),
                        default = SettingsDefaults.gesture.pauseLetters,
                    ) { scope.launch { repository.setGesturePauseLetters(it) } }
                }
                item(visible = pauseLettersOn, level = SettingLevel.STANDARD) {
                    ChoiceSetting(
                        title = R.string.typing_glide_pause_letter_source_title,
                        subtitle = if (twoThumb) offWithTwoThumb else stringResource(R.string.typing_glide_pause_letter_source_subtitle),
                        info = stringResource(R.string.typing_glide_pause_letter_source_info),
                        options = GlidePauseLetters.entries.map { it to stringResource(it.labelRes) },
                        selected = settings.watch { it.gesture.pauseLetterSource },
                        onChange = { scope.launch { repository.setGesturePauseLetterSource(it) } },
                        default = SettingsDefaults.gesture.pauseLetterSource,
                    )
                }
                // The same letters, to start a word with. A switch of its own,
                // since it takes the place of those keys' press and hold.
                item(visible = pauseLettersOn, level = SettingLevel.ADVANCED) {
                    ToggleSetting(
                        R.string.typing_glide_hold_first_letter_title,
                        if (twoThumb) offWithTwoThumb else stringResource(R.string.typing_glide_hold_first_letter_subtitle),
                        settings.watch { it.gesture.holdFirstLetter },
                        info = stringResource(R.string.typing_glide_hold_first_letter_info),
                        default = SettingsDefaults.gesture.holdFirstLetter,
                    ) { scope.launch { repository.setGestureHoldFirstLetter(it) } }
                }
                item(level = SettingLevel.ADVANCED) {
                    ToggleSetting(
                        R.string.typing_glide_swipe_style_title,
                        stringResource(R.string.typing_glide_swipe_style_subtitle),
                        learnSwipeStyle,
                        info = stringResource(R.string.typing_glide_swipe_style_info),
                        default = SettingsDefaults.gesture.learnSwipeStyle,
                    ) { scope.launch { repository.setGestureLearnSwipeStyle(it) } }
                }
                item(level = SettingLevel.ADVANCED) { ForgetSwipeStyleRow(repository) }
                // The check-up fits the two weights below to the user's own
                // swipes and proposes one change at a time (#966 §5.5).
                item(level = SettingLevel.STANDARD) {
                    GlideCheckupRow(repository, settings) { onNavigate("typing/gestures/glide/checkup") }
                }
                // How much of the dictionary a swipe may answer with. The
                // shipped lists are smaller than every limit, so this does
                // nothing until a large list is downloaded or imported (#28).
                item(level = SettingLevel.ADVANCED) {
                    ChoiceSetting(
                        title = R.string.typing_glide_vocabulary_title,
                        subtitle = stringResource(R.string.typing_glide_vocabulary_subtitle),
                        info = stringResource(R.string.typing_glide_vocabulary_info),
                        options = GlideVocabulary.entries.map { option ->
                            val label = stringResource(option.labelRes)
                            option to if (option.rank == 0) {
                                label
                            } else {
                                pluralStringResource(
                                    R.plurals.languages_wordlist_size_option,
                                    option.rank,
                                    label,
                                    option.rank,
                                )
                            }
                        },
                        selected = settings.watch { it.gesture.vocabulary },
                        onChange = { scope.launch { repository.setGestureVocabulary(it) } },
                        default = SettingsDefaults.gesture.vocabulary,
                    )
                }
                // The three questions about *what a swipe may answer with*,
                // kept together and out of line: this screen's body is already
                // past its length budget and these belong to one another.
                glideVocabularyRows(settings, repository, scope)
                // Which decoder reads the swipe at all: built-in, or FUTO
                // Swipe for English on QWERTY.
                glideEngineRows(settings, repository, scope)
                item(level = SettingLevel.STANDARD) {
                    ToggleSetting(
                        R.string.typing_space_after_glide_title,
                        stringResource(R.string.typing_space_after_glide_subtitle),
                        settings.watch { it.gesture.autoSpaceAfterGlide },
                        info = stringResource(R.string.typing_space_after_glide_info),
                        default = SettingsDefaults.gesture.autoSpaceAfterGlide,
                    ) { scope.launch { repository.setGestureAutoSpace(it) } }
                }
                item(level = SettingLevel.STANDARD) { GlideLeadingSpaceRow(repository, settings, scope) }
                item(level = SettingLevel.STANDARD) {
                    // Two-thumb typing has its own Backspace choice (#1188);
                    // under "Current behavior" this switch still decides there.
                    val twoThumbOwn = settings.watch { it.gesture.twoThumbBackspace } != TwoThumbBackspace.CURRENT
                    ToggleSetting(
                        R.string.typing_glide_backspace_undo_title,
                        stringResource(
                            when {
                                !twoThumb -> R.string.typing_glide_backspace_undo_subtitle
                                twoThumbOwn -> R.string.typing_glide_backspace_undo_two_thumb_own_subtitle
                                else -> R.string.typing_glide_backspace_undo_two_thumb_current_subtitle
                            },
                        ),
                        settings.watch { it.gesture.backspaceUndoesGlide },
                        info = stringResource(R.string.typing_glide_backspace_undo_info),
                        default = SettingsDefaults.gesture.backspaceUndoesGlide,
                    ) { scope.launch { repository.setGestureBackspaceUndoesGlide(it) } }
                }
                // Which key a glide reads as an apostrophe, so "it's" can be
                // drawn rather than guessed at. One key, never several.
                item(level = SettingLevel.ADVANCED) {
                    ChoiceSetting(
                        title = R.string.typing_glide_apostrophe_title,
                        subtitle = stringResource(R.string.typing_glide_apostrophe_subtitle),
                        info = stringResource(R.string.typing_glide_apostrophe_info),
                        options = listOf(
                            GlideApostropheKey.OFF to
                                stringResource(R.string.typing_glide_apostrophe_off_label),
                            GlideApostropheKey.COMMA to
                                stringResource(R.string.typing_glide_apostrophe_comma_label),
                            GlideApostropheKey.PERIOD to
                                stringResource(R.string.typing_glide_apostrophe_period_label),
                            GlideApostropheKey.SPACE to
                                stringResource(R.string.typing_glide_apostrophe_space_label),
                            GlideApostropheKey.APOSTROPHE to
                                stringResource(R.string.typing_glide_apostrophe_key_label),
                        ),
                        selected = settings.watch { it.gesture.apostropheKey },
                        onChange = { scope.launch { repository.setGestureApostropheKey(it) } },
                        default = SettingsDefaults.gesture.apostropheKey,
                        detail = { key -> ChoiceDetail(stringResource(glideApostropheDescRes(key))) },
                    )
                }
            }
            // A slide-to-select starts when the finger reaches another key,
            // not at a distance.
            item(visible = swipeAction != LetterSwipeAction.SELECT_KEY, level = SettingLevel.ADVANCED) {
                val valueFormat = stringResource(R.string.typing_value_multiplier_suffix)
                SliderSetting(
                    R.string.typing_swipe_start_distance_title,
                    subtitle = stringResource(R.string.typing_swipe_start_distance_subtitle),
                    value = settings.watch { it.gesture.startThresholdSlop },
                    range = 0.5f..4f,
                    display = { valueFormat.format("%.1f".format(it)) },
                    info = stringResource(R.string.typing_swipe_start_distance_info),
                    default = SettingsDefaults.gesture.startThresholdSlop,
                ) { scope.launch { repository.setGestureStartThresholdSlop(it) } }
            }
            // Glide-word only: the guard raises the swipe-start bar, which never
            // runs in handwrite mode (there is no word glide to suppress).
            item(visible = swipeAction == LetterSwipeAction.TYPE_WORDS, level = SettingLevel.ADVANCED) {
                val offLabel = stringResource(CommonR.string.common_off)
                val msFormat = stringResource(R.string.typing_value_milliseconds)
                SliderSetting(
                    R.string.typing_gesture_cooldown_title,
                    subtitle = stringResource(R.string.typing_gesture_cooldown_subtitle),
                    value = settings.watch { it.gesture.postTypeCooldownMs }.toFloat(),
                    range = 0f..500f,
                    display = { if (it.roundToInt() == 0) offLabel else msFormat.format(it.roundToInt()) },
                    info = stringResource(R.string.typing_gesture_cooldown_info),
                    default = SettingsDefaults.gesture.postTypeCooldownMs.toFloat(),
                ) { scope.launch { repository.setGesturePostTypeCooldownMs(it.roundToInt()) } }
            }
            // Handwrite-with-swipes only: window after a drawn stroke in which a
            // tap is grabbed as an ink dot rather than typing.
            if (swipeAction == LetterSwipeAction.HANDWRITE) {
                item(level = SettingLevel.ADVANCED) {
                    val offLabel = stringResource(CommonR.string.common_off)
                    val msFormat = stringResource(R.string.typing_value_milliseconds)
                    SliderSetting(
                        R.string.typing_handwrite_dot_title,
                        subtitle = stringResource(R.string.typing_handwrite_dot_subtitle),
                        value = settings.watch { it.gesture.handwriteDotCooldownMs }.toFloat(),
                        range = 0f..1500f,
                        display = { if (it.roundToInt() == 0) offLabel else msFormat.format(it.roundToInt()) },
                        info = stringResource(R.string.typing_handwrite_dot_info),
                        default = SettingsDefaults.gesture.handwriteDotCooldownMs.toFloat(),
                    ) { scope.launch { repository.setGestureHandwriteDotCooldownMs(it.roundToInt()) } }
                }
            }
        }
    }
    // What Backspace does to a two-thumb word (#1188), apart from the
    // ordinary glide switch: a fold of its own, so the five rows about one key
    // stop splitting the two-thumb timing rows from the rest of glide typing.
    // Only rows that apply are drawn, and a fold with none draws nothing.
    if (glideOn && swipeAction == LetterSwipeAction.TYPE_WORDS) {
        SettingsGroup(
            stringResource(R.string.typing_group_two_thumb_backspace_title),
            level = SettingLevel.STANDARD,
            foldKey = "typing/two_thumb_backspace",
            info = stringResource(R.string.typing_two_thumb_backspace_info),
            foldSummary = { stringResource(R.string.typing_group_two_thumb_backspace_summary) },
        ) {
            twoThumbBackspaceRows(settings, repository, scope, twoThumb, twoThumbWordEnd, retypes)
        }
    }
    // How the decoder reads a stroke: the three tolerances (#222) and the
    // three marks for a doubled letter (#270). A fold, because they are for
    // the people who want to tune and measure, and a screen that opens on
    // eleven sliders buries the switches everyone else came for.
    SettingsGroup(
        stringResource(R.string.typing_group_glide_tuning_title),
        level = SettingLevel.ADVANCED,
        foldKey = "typing/glide_tuning",
        info = stringResource(R.string.typing_group_glide_tuning_info),
        foldSummary = { stringResource(R.string.typing_group_glide_tuning_summary) },
    ) {
        if (glideOn && swipeAction == LetterSwipeAction.TYPE_WORDS) {
            glideRadiusRows(settings, repository, scope)
            glideLanguageRadiusRows(settings, languageRadii, onNavigate)
            glideIntentRows(settings, loopDouble, wiggleDouble, repository, scope)
            // How many ways of drawing one word the swipe style keeps apart
            // (#326). Here rather than beside the switch because it is a number
            // to measure with, not a choice most people need to make.
            item(visible = learnSwipeStyle, level = SettingLevel.ADVANCED) {
                val numberFormat = stringResource(R.string.values_number)
                SliderSetting(
                    R.string.typing_glide_shapes_per_word_title,
                    subtitle = stringResource(R.string.typing_glide_shapes_per_word_subtitle),
                    value = settings.watch { it.gesture.shapesPerWord }.toFloat(),
                    range = GlideShapesPerWordRange.first.toFloat()..GlideShapesPerWordRange.last.toFloat(),
                    display = { numberFormat.format(it.roundToInt()) },
                    info = stringResource(R.string.typing_glide_shapes_per_word_info),
                    default = SettingsDefaults.gesture.shapesPerWord.toFloat(),
                ) { scope.launch { repository.setGestureShapesPerWord(it.roundToInt()) } }
            }
            item(visible = learnSwipeStyle, level = SettingLevel.ADVANCED) {
                ToggleSetting(
                    title = R.string.typing_glide_shape_seeding_title,
                    subtitle = stringResource(R.string.typing_glide_shape_seeding_subtitle),
                    checked = settings.watch { it.gesture.shapeSeeding },
                    info = stringResource(R.string.typing_glide_shape_seeding_info),
                    default = SettingsDefaults.gesture.shapeSeeding,
                ) { scope.launch { repository.setGestureShapeSeeding(it) } }
            }
        }
    }
    // Hidden while a theme pins the width or the opacity; read out here, since
    // the list builder below is not composable.
    val pinned = themePin(settings) { it.gestureTrailWidthDp } != null ||
        themePin(settings) { it.gestureTrailOpacity } != null
    val savedAway = powerSavingDrops(settings) { it.dropGlideTrail }
    SettingsGroup(stringResource(R.string.typing_group_glide_trail_title)) {
        // Everything below goes on reading as if there were a trail, so the
        // reason there is none comes first, with the way to it. It says that
        // power saving is on, so it is never greyed in while that is off.
        item(
            visible = savedAway && glideOn && swipeAction != LetterSwipeAction.SELECT_KEY,
            waitsOnSetting = savedAway,
        ) {
            NavRow(
                R.string.typing_trail_power_saving_title,
                stringResource(R.string.typing_trail_power_saving_subtitle),
            ) { onNavigate("tool/${ToolbarTool.POWER_SAVING.name}") }
        }
        // A slide-to-select lights the key it is over and draws no trail.
        if (glideOn && swipeAction != LetterSwipeAction.SELECT_KEY) {
            // One choice over the three sliders under it (SETTINGS_REDESIGN.md
            // §4): Thin, Normal and Bold write width, length and opacity
            // together, and Off is an opacity of zero. The sliders stay for
            // the person who wants one of the three on its own. Hidden while a
            // theme pins the width or the opacity, since the sliders say so and
            // a preset would write a value the board does not read.
            item(visible = !pinned) {
                val off = stringResource(CommonR.string.common_off)
                ChoiceSetting(
                    title = R.string.typing_trail_style_title,
                    subtitle = stringResource(R.string.typing_trail_style_subtitle),
                    info = stringResource(R.string.typing_trail_style_info),
                    options = TrailStyle.entries.map { style ->
                        style to if (style.labelRes == 0) off else stringResource(style.labelRes)
                    },
                    selected = settings.watch { TrailStyle.of(it.gesture) },
                    default = DefaultTrailStyle,
                ) { style ->
                    scope.launch {
                        if (style == TrailStyle.OFF) {
                            repository.setGestureTrailOpacity(0f)
                        } else {
                            repository.setGestureTrailWidthDp(style.widthDp)
                            repository.setGestureTrailDurationMs(style.durationMs)
                            repository.setGestureTrailOpacity(style.opacity)
                        }
                    }
                }
            }
            item(level = SettingLevel.STANDARD) {
                ChoiceSetting(
                    title = R.string.typing_trail_color_title,
                    subtitle = stringResource(R.string.typing_trail_color_subtitle),
                    info = stringResource(R.string.typing_trail_color_info),
                    options = listOf(
                        GlideTrailColor.THEME to stringResource(R.string.typing_trail_color_theme_label),
                        GlideTrailColor.RAINBOW to stringResource(R.string.typing_trail_color_rainbow_label),
                    ),
                    selected = settings.watch { it.gesture.trailColor },
                    default = SettingsDefaults.gesture.trailColor,
                ) { scope.launch { repository.setGestureTrailColor(it) } }
            }
            item(level = SettingLevel.ADVANCED) {
                val dpFormat = stringResource(R.string.typing_value_dp)
                // Width and opacity are among the sizes a theme's "Layout for
                // this theme" group can pin; the row says so when one does (#88).
                val pin = themePin(settings) { it.gestureTrailWidthDp }
                SliderSetting(
                    R.string.typing_trail_width_title,
                    subtitle = pin?.text ?: stringResource(R.string.typing_trail_width_subtitle),
                    value = settings.watch { it.gesture.trailWidthDp },
                    range = 2f..24f,
                    display = { dpFormat.format(it.roundToInt()) },
                    enabled = pin == null,
                    disabledReason = pin,
                    default = SettingsDefaults.gesture.trailWidthDp,
                    info = stringResource(R.string.typing_trail_width_info),
                ) { scope.launch { repository.setGestureTrailWidthDp(it) } }
            }
            item(level = SettingLevel.ADVANCED) {
                val msFormat = stringResource(R.string.typing_value_milliseconds)
                SliderSetting(
                    R.string.typing_trail_length_title,
                    subtitle = stringResource(R.string.typing_trail_length_subtitle),
                    value = settings.watch { it.gesture.trailDurationMs }.toFloat(),
                    range = 100f..1200f,
                    display = { msFormat.format(it.roundToInt()) },
                    default = SettingsDefaults.gesture.trailDurationMs.toFloat(),
                    info = stringResource(R.string.typing_trail_length_info),
                ) { scope.launch { repository.setGestureTrailDurationMs(it.roundToInt()) } }
            }
            item(level = SettingLevel.ADVANCED) {
                val percentFormat = stringResource(R.string.typing_value_percent)
                val pin = themePin(settings) { it.gestureTrailOpacity }
                SliderSetting(
                    R.string.typing_trail_opacity_title,
                    subtitle = pin?.text,
                    value = settings.watch { it.gesture.trailOpacity },
                    // Down to zero, which is the only way to glide with no
                    // trail at all. It used to floor at 0.1, so the one way to
                    // turn the trail off was power saving mode, which changes
                    // a dozen other things with it.
                    range = 0f..1f,
                    display = { percentFormat.format((it * 100).roundToInt()) },
                    enabled = pin == null,
                    disabledReason = pin,
                    default = SettingsDefaults.gesture.trailOpacity,
                    info = stringResource(R.string.typing_trail_opacity_info),
                ) { scope.launch { repository.setGestureTrailOpacity(it) } }
            }
            // The pill that rides above the finger with the word the stroke has
            // decoded to so far. Glide-word only: handwriting draws ink and
            // recognizes on lift, so there is no running word to float.
            if (swipeAction == LetterSwipeAction.TYPE_WORDS) {
                item(level = SettingLevel.STANDARD) {
                    ToggleSetting(
                        R.string.typing_glide_preview_title,
                        stringResource(R.string.typing_glide_preview_subtitle),
                        wordPreview,
                        info = stringResource(R.string.typing_glide_preview_info),
                        default = SettingsDefaults.gesture.wordPreview,
                    ) { scope.launch { repository.setGestureWordPreview(it) } }
                }
                item(visible = wordPreview, level = SettingLevel.ADVANCED) {
                    val dpFormat = stringResource(R.string.typing_value_dp)
                    SliderSetting(
                        R.string.typing_glide_preview_height_title,
                        subtitle = stringResource(R.string.typing_glide_preview_height_subtitle),
                        value = settings.watch { it.gesture.wordPreviewOffsetYDp }.toFloat(),
                        range = 0f..160f,
                        display = { dpFormat.format(it.roundToInt()) },
                        info = stringResource(R.string.typing_glide_preview_height_info),
                        default = SettingsDefaults.gesture.wordPreviewOffsetYDp.toFloat(),
                    ) { scope.launch { repository.setGestureWordPreviewOffsetYDp(it.roundToInt()) } }
                }
                item(visible = wordPreview, level = SettingLevel.ADVANCED) {
                    val dpFormat = stringResource(R.string.typing_value_dp)
                    SliderSetting(
                        R.string.typing_glide_preview_shift_title,
                        subtitle = stringResource(R.string.typing_glide_preview_shift_subtitle),
                        value = settings.watch { it.gesture.wordPreviewOffsetXDp }.toFloat(),
                        range = -80f..80f,
                        display = { dpFormat.format(it.roundToInt()) },
                        info = stringResource(R.string.typing_glide_preview_shift_info),
                        default = SettingsDefaults.gesture.wordPreviewOffsetXDp.toFloat(),
                    ) { scope.launch { repository.setGestureWordPreviewOffsetXDp(it.roundToInt()) } }
                }
                item(visible = wordPreview, level = SettingLevel.ADVANCED) {
                    val spFormat = stringResource(R.string.values_sp)
                    SliderSetting(
                        R.string.typing_glide_preview_size_title,
                        subtitle = stringResource(R.string.typing_glide_preview_size_subtitle),
                        value = settings.watch { it.gesture.wordPreviewFontSp }.toFloat(),
                        range = 12f..32f,
                        display = { spFormat.format(it.roundToInt()) },
                        info = stringResource(R.string.typing_glide_preview_size_info),
                        default = SettingsDefaults.gesture.wordPreviewFontSp.toFloat(),
                    ) { scope.launch { repository.setGestureWordPreviewFontSp(it.roundToInt()) } }
                }
                item(visible = wordPreview, level = SettingLevel.ADVANCED) {
                    ColorSetting(
                        R.string.typing_glide_preview_color_title,
                        subtitle = stringResource(R.string.typing_glide_preview_color_subtitle),
                        color = settings.watch { it.gesture.wordPreviewBackground },
                        fallback = MaterialTheme.colorScheme.surfaceVariant.argbLong(),
                        info = stringResource(R.string.typing_glide_preview_color_info),
                    ) { scope.launch { repository.setGestureWordPreviewBackground(it) } }
                }
                item(visible = wordPreview, level = SettingLevel.ADVANCED) {
                    ColorSetting(
                        R.string.typing_glide_preview_text_color_title,
                        subtitle = stringResource(R.string.typing_glide_preview_text_color_subtitle),
                        color = settings.watch { it.gesture.wordPreviewTextColor },
                        fallback = MaterialTheme.colorScheme.onSurfaceVariant.argbLong(),
                        info = stringResource(R.string.typing_glide_preview_text_color_info),
                    ) { scope.launch { repository.setGestureWordPreviewTextColor(it) } }
                }
                // Issue #84. Outside the pill's own block on purpose: this is
                // about the suggestion strip, so it stands whether the pill is
                // on or off.
                item(level = SettingLevel.ADVANCED) {
                    ToggleSetting(
                        R.string.typing_glide_strip_preview_title,
                        stringResource(R.string.typing_glide_strip_preview_subtitle),
                        settings.watch { it.gesture.stripPreviewOnly },
                        info = stringResource(R.string.typing_glide_strip_preview_info),
                        default = SettingsDefaults.gesture.stripPreviewOnly,
                    ) { scope.launch { repository.setGestureStripPreviewOnly(it) } }
                }
                item(level = SettingLevel.STANDARD) {
                    ToggleSetting(
                        R.string.typing_glide_next_words_title,
                        stringResource(R.string.typing_glide_next_words_subtitle),
                        settings.watch { it.gesture.nextWordsAfterGlide },
                        info = stringResource(R.string.typing_glide_next_words_info),
                        default = SettingsDefaults.gesture.nextWordsAfterGlide,
                    ) { scope.launch { repository.setGestureNextWordsAfterGlide(it) } }
                }
            }
        }
    }
}

/**
 * The spacebar: its two swipe slots and the cursor they can drive, the press
 * and hold, and the label on the key. The second page under Gestures.
 */
@Composable
internal fun TypingSpacebarSettings(
    repository: SettingsRepository,
    settings: LiveSettings,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    // What decides which rows the groups hold; each row reads its own value.
    val spaceCursor = settings.watch {
        it.spaceShortSwipe == SpaceSwipeAction.CURSOR || it.spaceLongSwipe == SpaceSwipeAction.CURSOR ||
            it.textEditing.spaceSwipeUp == SpaceSwipeUp.TOUCHPAD
    }
    // Competitor gap list item 3: a slot set to another action gets a row
    // under it naming the action, and picking "Another action" opens the
    // multi-finger swipes' own picker straight away.
    val shortSwipe = settings.watch { it.spaceShortSwipe }
    val longSwipe = settings.watch { it.spaceLongSwipe }
    val upSwipe = settings.watch { it.textEditing.spaceSwipeUp }
    val swipeBindings = settings.watch { it.textEditing.spaceSwipeActions }
    val pickLayouts = secondaryLayouts(settings.watch { it.customLayouts })
    val pickModes = settings.watch { it.keyboardModes }
    var pickingSlot by remember { mutableStateOf<SpaceSwipeSlot?>(null) }
    @Composable
    fun SwipeActionRow(slot: SpaceSwipeSlot, @StringRes swipeName: Int) {
        val binding = swipeBindings.bindingOf(slot)
        NavRow(
            title = stringResource(R.string.typing_space_swipe_action_row_title, stringResource(swipeName)),
            icon = SettingsRowIcons[R.string.typing_space_swipe_action_row_title],
            value = binding?.let { fingerSwipeBindingName(it, pickLayouts, pickModes) }
                ?: stringResource(R.string.typing_finger_swipe_nothing_value),
        ) { pickingSlot = slot }
    }
    val spaceLanguage = settings.watch {
        it.spaceShortSwipe == SpaceSwipeAction.LANGUAGE || it.spaceLongSwipe == SpaceSwipeAction.LANGUAGE
    }
    val manyLayouts = settings.watch { it.enabledLayoutIds.size > 2 }
    val spaceAccelerate = settings.watch { it.textEditing.spaceCursorAccelerate }
    val spaceCursor2d = settings.watch { it.layoutBehavior.spaceCursor2d }
    val cursorMotion = settings.watch { it.textEditing.spaceCursorMotion }
    val spaceMagnifier = settings.watch { it.textEditing.spaceCursorMagnifier }
    val spaceWholeKeyboard = settings.watch { it.textEditing.spaceCursorWholeKeyboard }
    SettingsGroup(stringResource(R.string.typing_group_spacebar_swipes_title)) {
        item {
            SpaceSwipeSetting(
                title = R.string.typing_space_short_swipe_title,
                subtitle = stringResource(R.string.typing_space_short_swipe_subtitle),
                info = stringResource(R.string.typing_space_short_swipe_info),
                value = shortSwipe,
                default = SettingsDefaults.spaceShortSwipe,
            ) {
                scope.launch { repository.setSpaceShortSwipe(it) }
                if (it == SpaceSwipeAction.ACTION && swipeBindings.bindingOf(SpaceSwipeSlot.SHORT) == null) {
                    pickingSlot = SpaceSwipeSlot.SHORT
                }
            }
        }
        item(visible = shortSwipe == SpaceSwipeAction.ACTION, key = "space_action_short") {
            SwipeActionRow(SpaceSwipeSlot.SHORT, R.string.typing_space_swipe_action_short)
        }
        item(level = SettingLevel.STANDARD) {
            SpaceSwipeSetting(
                title = R.string.typing_space_long_swipe_title,
                subtitle = stringResource(R.string.typing_space_long_swipe_subtitle),
                info = stringResource(R.string.typing_space_long_swipe_info),
                value = longSwipe,
                default = SettingsDefaults.spaceLongSwipe,
            ) {
                scope.launch { repository.setSpaceLongSwipe(it) }
                if (it == SpaceSwipeAction.ACTION && swipeBindings.bindingOf(SpaceSwipeSlot.LONG) == null) {
                    pickingSlot = SpaceSwipeSlot.LONG
                }
            }
        }
        item(visible = longSwipe == SpaceSwipeAction.ACTION, key = "space_action_long", level = SettingLevel.STANDARD) {
            SwipeActionRow(SpaceSwipeSlot.LONG, R.string.typing_space_swipe_action_long)
        }
        // Issue #1088: a thumb that slides a little on its way to a space.
        item(level = SettingLevel.ADVANCED) {
            SliderSetting(
                R.string.typing_space_swipe_distance_title,
                subtitle = stringResource(R.string.typing_space_swipe_distance_subtitle),
                value = settings.watch { it.textEditing.spaceSwipeDistanceDp }.toFloat(),
                range = SpaceSwipeDistanceRange.first.toFloat()..SpaceSwipeDistanceRange.last.toFloat(),
                display = { context.safeString(R.string.typing_value_dp, it.roundToInt()) },
                info = stringResource(R.string.typing_space_swipe_distance_info),
                default = SettingsDefaults.textEditing.spaceSwipeDistanceDp.toFloat(),
            ) { scope.launch { repository.setSpaceSwipeDistanceDp(it.roundToInt()) } }
        }
        // A swipe up, beside the sideways slots: the touchpad (#444), the
        // number pad, or another action (competitor gap list item 3). One
        // answer where there were two switches.
        item(level = SettingLevel.STANDARD) {
            ChoiceSetting(
                title = R.string.typing_space_swipe_up_title,
                subtitle = stringResource(R.string.typing_space_swipe_up_subtitle),
                info = stringResource(R.string.typing_space_swipe_up_info),
                options = SpaceSwipeUp.entries.map { up ->
                    up to stringResource(
                        when (up) {
                            SpaceSwipeUp.NONE -> R.string.home_space_swipe_none_label
                            SpaceSwipeUp.TOUCHPAD -> R.string.typing_space_swipe_up_touchpad_label
                            SpaceSwipeUp.NUMPAD -> R.string.home_space_swipe_numpad_label
                            SpaceSwipeUp.ACTION -> R.string.home_space_swipe_action_label
                        },
                    )
                },
                selected = upSwipe,
                default = SettingsDefaults.textEditing.spaceSwipeUp,
                detail = { up -> ChoiceDetail(stringResource(spaceSwipeUpDescRes(up))) },
            ) {
                scope.launch { repository.setSpaceSwipeUp(it) }
                if (it == SpaceSwipeUp.ACTION && swipeBindings.bindingOf(SpaceSwipeSlot.UP) == null) {
                    pickingSlot = SpaceSwipeSlot.UP
                }
            }
        }
        item(visible = upSwipe == SpaceSwipeUp.ACTION, key = "space_action_up", level = SettingLevel.STANDARD) {
            SwipeActionRow(SpaceSwipeSlot.UP, R.string.typing_space_swipe_action_up)
        }
        // 2-D cursor pad only makes sense once a slide is set to cursor control.
        if (spaceCursor) {
            item(level = SettingLevel.ADVANCED) {
                ToggleSetting(
                    R.string.typing_space_cursor_2d_title,
                    stringResource(R.string.typing_space_cursor_2d_subtitle),
                    settings.watch { it.layoutBehavior.spaceCursor2d },
                    info = stringResource(R.string.typing_space_cursor_2d_info),
                    default = SettingsDefaults.layoutBehavior.spaceCursor2d,
                ) { scope.launch { repository.setSpaceCursor2d(it) } }
            }
            // Issue #1955: steps, or the finger's own distance.
            item(level = SettingLevel.ADVANCED) {
                ChoiceSetting(
                    title = R.string.typing_space_cursor_motion_title,
                    subtitle = stringResource(R.string.typing_space_cursor_motion_subtitle),
                    info = stringResource(R.string.typing_space_cursor_motion_info),
                    options = listOf(
                        SpaceCursorMotion.STEPS to stringResource(R.string.typing_space_cursor_motion_steps),
                        SpaceCursorMotion.FINGER to stringResource(R.string.typing_space_cursor_motion_finger),
                    ),
                    selected = cursorMotion,
                    default = SettingsDefaults.textEditing.spaceCursorMotion,
                ) { scope.launch { repository.setSpaceCursorMotion(it) } }
            }
            // Up and down are the touchpad's alone.
            item(visible = spaceCursor2d, key = "space_cursor_edge_stay", level = SettingLevel.ADVANCED) {
                ToggleSetting(
                    R.string.typing_space_cursor_edge_stay_title,
                    stringResource(R.string.typing_space_cursor_edge_stay_subtitle),
                    settings.watch { it.textEditing.spaceCursorStaysAtEdge },
                    info = stringResource(R.string.typing_space_cursor_edge_stay_info),
                    default = SettingsDefaults.textEditing.spaceCursorStaysAtEdge,
                ) { scope.launch { repository.setSpaceCursorStaysAtEdge(it) } }
            }
            item(level = SettingLevel.ADVANCED) {
                SliderSetting(
                    R.string.typing_space_cursor_step_title,
                    subtitle = stringResource(R.string.typing_space_cursor_step_subtitle),
                    value = settings.watch { it.textEditing.spaceCursorStepDp }.toFloat(),
                    // Down to 4 dp for the people who want it much faster (#970).
                    range = 4f..32f,
                    display = { context.safeString(R.string.typing_value_dp, it.toInt()) },
                    info = stringResource(R.string.typing_space_cursor_step_info),
                    default = SettingsDefaults.textEditing.spaceCursorStepDp.toFloat(),
                ) { scope.launch { repository.setSpaceCursorStepDp(it.toInt()) } }
            }
            // Issue #385: the drag speeds up the further it goes.
            item(visible = cursorMotion == SpaceCursorMotion.STEPS, level = SettingLevel.ADVANCED) {
                ToggleSetting(
                    R.string.typing_space_cursor_accelerate_title,
                    stringResource(R.string.typing_space_cursor_accelerate_subtitle),
                    spaceAccelerate,
                    info = stringResource(R.string.typing_space_cursor_accelerate_info),
                    default = SettingsDefaults.textEditing.spaceCursorAccelerate,
                ) { scope.launch { repository.setSpaceCursorAccelerate(it) } }
            }
            // Issue #505: a caret move that no search box mistakes for Tab.
            item(level = SettingLevel.ADVANCED) {
                ToggleSetting(
                    R.string.typing_space_cursor_direct_title,
                    stringResource(R.string.typing_space_cursor_direct_subtitle),
                    settings.watch { it.textEditing.spaceCursorDirect },
                    info = stringResource(R.string.typing_space_cursor_direct_info),
                    default = SettingsDefaults.textEditing.spaceCursorDirect,
                ) { scope.launch { repository.setSpaceCursorDirect(it) } }
            }
            // Issue #1421: a shift still up from a capital need not select.
            item(level = SettingLevel.ADVANCED) {
                ToggleSetting(
                    R.string.typing_space_cursor_shift_selects_title,
                    stringResource(R.string.typing_space_cursor_shift_selects_subtitle),
                    settings.watch { it.textEditing.spaceCursorShiftSelects },
                    info = stringResource(R.string.typing_space_cursor_shift_selects_info),
                    default = SettingsDefaults.textEditing.spaceCursorShiftSelects,
                ) { scope.launch { repository.setSpaceCursorShiftSelects(it) } }
            }
            // Issue #679: a shift tapped for a capital selects on every other cursor route too.
            item(level = SettingLevel.ADVANCED) {
                ToggleSetting(
                    R.string.typing_only_shift_lock_selects_title,
                    stringResource(R.string.typing_only_shift_lock_selects_subtitle),
                    settings.watch { it.textEditing.onlyShiftLockSelects },
                    info = stringResource(R.string.typing_only_shift_lock_selects_info),
                    default = SettingsDefaults.textEditing.onlyShiftLockSelects,
                ) { scope.launch { repository.setOnlyShiftLockSelects(it) } }
            }
            // Issue #505: the drag goes on past the end of the spacebar.
            item(level = SettingLevel.ADVANCED) {
                ToggleSetting(
                    R.string.typing_space_cursor_edge_repeat_title,
                    stringResource(R.string.typing_space_cursor_edge_repeat_subtitle),
                    settings.watch { it.textEditing.spaceCursorEdgeRepeat },
                    info = stringResource(R.string.typing_space_cursor_edge_repeat_info),
                    default = SettingsDefaults.textEditing.spaceCursorEdgeRepeat,
                ) { scope.launch { repository.setSpaceCursorEdgeRepeat(it) } }
            }
            // Issue #505: the whole key area is the drag's touchpad.
            item(level = SettingLevel.ADVANCED) {
                ToggleSetting(
                    R.string.typing_space_cursor_whole_keyboard_title,
                    stringResource(R.string.typing_space_cursor_whole_keyboard_subtitle),
                    settings.watch { it.textEditing.spaceCursorWholeKeyboard },
                    info = stringResource(R.string.typing_space_cursor_whole_keyboard_info),
                    default = SettingsDefaults.textEditing.spaceCursorWholeKeyboard,
                ) { scope.launch { repository.setSpaceCursorWholeKeyboard(it) } }
            }
            // Issue #1952: 5-zone touchpad. Only makes sense when the whole keyboard is the touchpad,
            // and does nothing for a drag that only goes sideways (`padVertical` in the spacebar's gesture).
            item(visible = spaceWholeKeyboard, level = SettingLevel.ADVANCED) {
                val goesUpAndDown = settings.watch { it.layoutBehavior.spaceCursor2d } ||
                    upSwipe == SpaceSwipeUp.TOUCHPAD || cursorMotion == SpaceCursorMotion.FINGER
                ToggleSetting(
                    R.string.typing_space_cursor_five_zone_title,
                    stringResource(R.string.typing_space_cursor_five_zone_subtitle),
                    settings.watch { it.textEditing.spaceCursorFiveZone },
                    info = stringResource(R.string.typing_space_cursor_five_zone_info),
                    enabled = goesUpAndDown,
                    disabledReason = rememberDisabledReason(
                        stringResource(R.string.typing_space_cursor_five_zone_reason),
                        R.string.typing_space_cursor_2d_title,
                    ),
                    default = SettingsDefaults.textEditing.spaceCursorFiveZone,
                ) { scope.launch { repository.setSpaceCursorFiveZone(it) } }
            }
            item(visible = spaceAccelerate && cursorMotion == SpaceCursorMotion.STEPS, level = SettingLevel.ADVANCED) {
                val valueFormat = stringResource(R.string.typing_value_multiplier_suffix)
                SliderSetting(
                    R.string.typing_space_cursor_top_speed_title,
                    subtitle = stringResource(R.string.typing_space_cursor_top_speed_subtitle),
                    value = settings.watch { it.textEditing.spaceCursorTopSpeed }.toFloat(),
                    range = 2f..16f,
                    display = { valueFormat.format(it.roundToInt().toString()) },
                    info = stringResource(R.string.typing_space_cursor_top_speed_info),
                    default = SettingsDefaults.textEditing.spaceCursorTopSpeed.toFloat(),
                ) { scope.launch { repository.setSpaceCursorTopSpeed(it.roundToInt()) } }
            }
            item(level = SettingLevel.ADVANCED) {
                ToggleSetting(
                    R.string.typing_space_cursor_magnifier_title,
                    stringResource(R.string.typing_space_cursor_magnifier_subtitle),
                    settings.watch { it.textEditing.spaceCursorMagnifier },
                    info = stringResource(R.string.typing_space_cursor_magnifier_info),
                    default = SettingsDefaults.textEditing.spaceCursorMagnifier,
                ) { scope.launch { repository.setSpaceCursorMagnifier(it) } }
            }
            item(visible = spaceMagnifier, level = SettingLevel.ADVANCED) {
                ToggleSetting(
                    R.string.typing_magnifier_follows_title,
                    stringResource(R.string.typing_magnifier_follows_subtitle),
                    settings.watch { it.textEditing.magnifierFollowsText },
                    default = SettingsDefaults.textEditing.magnifierFollowsText,
                    info = stringResource(R.string.typing_magnifier_follows_info),
                ) { scope.launch { repository.setMagnifierFollowsText(it) } }
            }
        }
        item(level = SettingLevel.STANDARD) {
            ToggleSetting(
                R.string.typing_space_swipe_down_hide_title,
                stringResource(R.string.typing_space_swipe_down_hide_subtitle),
                settings.watch { it.layoutBehavior.spaceSwipeDownHide },
                info = stringResource(R.string.typing_space_swipe_down_hide_info),
                default = SettingsDefaults.layoutBehavior.spaceSwipeDownHide,
            ) { scope.launch { repository.setSpaceSwipeDownHide(it) } }
        }
        if (spaceLanguage) {
            item(level = SettingLevel.ADVANCED) {
                ToggleSetting(
                    R.string.typing_spacebar_language_arrows_title,
                    stringResource(R.string.typing_spacebar_language_arrows_subtitle),
                    settings.watch { it.spacebarLanguageArrows },
                    info = stringResource(R.string.typing_spacebar_language_arrows_info),
                    default = SettingsDefaults.spacebarLanguageArrows,
                ) { scope.launch { repository.setSpacebarLanguageArrows(it) } }
            }
            item(level = SettingLevel.ADVANCED) {
                // Issue #376: how long a switch keeps its language up after the
                // lift. Steps of 50 ms, like the globe typing guard.
                val offLabel = stringResource(CommonR.string.common_off)
                val msFormat = stringResource(R.string.typing_value_milliseconds)
                SliderSetting(
                    R.string.typing_language_echo_title,
                    subtitle = stringResource(R.string.typing_language_echo_subtitle),
                    value = settings.watch { it.layoutBehavior.languageEchoMs }.toFloat(),
                    range = LanguageEchoMsRange.first.toFloat()..LanguageEchoMsRange.last.toFloat(),
                    display = {
                        val ms = (it / 50f).roundToInt() * 50
                        if (ms == 0) offLabel else msFormat.format(ms)
                    },
                    info = stringResource(R.string.typing_language_echo_info),
                    default = SettingsDefaults.layoutBehavior.languageEchoMs.toFloat(),
                ) { scope.launch { repository.setLanguageEchoMs((it / 50f).roundToInt() * 50) } }
            }
            item(level = SettingLevel.ADVANCED) {
                // Issue #1698: past either end of the ring, on round it.
                ToggleSetting(
                    R.string.typing_language_swipe_loops_title,
                    stringResource(R.string.typing_language_swipe_loops_subtitle),
                    settings.watch { it.layoutBehavior.languageSwipeLoops },
                    info = stringResource(R.string.typing_language_swipe_loops_info),
                    default = SettingsDefaults.layoutBehavior.languageSwipeLoops,
                ) { scope.launch { repository.setLanguageSwipeLoops(it) } }
            }
            // With two, a swipe only ever goes to the other one.
            if (manyLayouts) {
                item(level = SettingLevel.STANDARD) {
                    ToggleSetting(
                        R.string.typing_one_language_per_swipe_title,
                        stringResource(R.string.typing_one_language_per_swipe_subtitle),
                        settings.watch { it.layoutBehavior.oneLanguagePerSwipe },
                        info = stringResource(R.string.typing_one_language_per_swipe_info),
                        default = SettingsDefaults.layoutBehavior.oneLanguagePerSwipe,
                    ) { scope.launch { repository.setOneLanguagePerSwipe(it) } }
                }
            }
        }
    }
    SettingsGroup(stringResource(R.string.typing_group_spacebar_hold_title)) {
        item {
            // Issue #1060: a slow quick swipe should not count as press and hold.
            val sameLabel = stringResource(R.string.typing_space_hold_delay_same)
            val msFormat = stringResource(R.string.typing_value_milliseconds)
            SliderSetting(
                R.string.typing_space_hold_delay_title,
                subtitle = stringResource(R.string.typing_space_hold_delay_subtitle),
                value = settings.watch { it.textEditing.spaceHoldDelayMs }.toFloat(),
                range = 0f..1500f,
                display = {
                    val ms = (it / 50f).roundToInt() * 50
                    if (ms == 0) sameLabel else msFormat.format(ms)
                },
                info = stringResource(R.string.typing_space_hold_delay_info),
                default = SettingsDefaults.textEditing.spaceHoldDelayMs.toFloat(),
            ) { scope.launch { repository.setSpaceHoldDelayMs((it / 50f).roundToInt() * 50) } }
        }
        item {
            // Issue #57: the characters the spacebar's long press offers, space
            // separated. Blank gives the hold back to the language picker.
            TextFieldSetting(
                label = stringResource(R.string.typing_space_hold_keys_label),
                value = settings.watch { it.layoutBehavior.spaceHoldKeys }.joinToString(" "),
                hint = stringResource(R.string.typing_space_hold_keys_hint),
                default = SettingsDefaults.layoutBehavior.spaceHoldKeys.joinToString(" "),
            ) { text ->
                repository.setSpaceHoldKeys(text.split(" ").filter { it.isNotBlank() })
            }
        }
        item(level = SettingLevel.ADVANCED) {
            // Issue #150: the picker a long ring opens, as a list or a carousel.
            ChoiceSetting(
                R.string.typing_language_picker_style_title,
                subtitle = stringResource(R.string.typing_language_picker_style_subtitle),
                info = stringResource(R.string.typing_language_picker_style_info),
                options = listOf(
                    LanguagePickerStyle.LIST to
                        stringResource(R.string.typing_language_picker_style_list_label),
                    LanguagePickerStyle.CAROUSEL to
                        stringResource(R.string.typing_language_picker_style_carousel_label),
                ),
                selected = settings.watch { it.layoutBehavior.languagePickerStyle },
                default = SettingsDefaults.layoutBehavior.languagePickerStyle,
            ) { scope.launch { repository.setLanguagePickerStyle(it) } }
        }
        item(level = SettingLevel.ADVANCED) {
            // Off: the spacebar hold keeps the sideways preview at any ring
            // length instead of switching to the picker past four layouts.
            ToggleSetting(
                R.string.typing_space_hold_picker_long_ring_title,
                stringResource(R.string.typing_space_hold_picker_long_ring_subtitle),
                settings.watch { it.layoutBehavior.spaceHoldPickerForLongRing },
                info = stringResource(R.string.typing_space_hold_picker_long_ring_info),
                default = SettingsDefaults.layoutBehavior.spaceHoldPickerForLongRing,
            ) { scope.launch { repository.setSpaceHoldPickerForLongRing(it) } }
        }
    }
    SettingsGroup(stringResource(R.string.typing_group_spacebar_label_title)) {
        item(level = SettingLevel.STANDARD) {
            ChoiceSetting(
                R.string.typing_spacebar_display_title,
                subtitle = stringResource(R.string.typing_spacebar_display_subtitle),
                info = stringResource(R.string.typing_spacebar_display_info),
                options = listOf(
                    SpacebarDisplay.LANGUAGE to
                        stringResource(R.string.typing_spacebar_display_language_label),
                    SpacebarDisplay.LAYOUT to
                        stringResource(R.string.typing_spacebar_display_layout_label),
                    SpacebarDisplay.BOTH to
                        stringResource(R.string.typing_spacebar_display_both_label),
                    SpacebarDisplay.NONE to
                        stringResource(R.string.typing_spacebar_display_none_label),
                ),
                selected = settings.watch { it.layoutBehavior.spacebarDisplay },
                default = SettingsDefaults.layoutBehavior.spacebarDisplay,
            ) { scope.launch { repository.setSpacebarDisplay(it) } }
        }
        item {
            TextFieldSetting(
                label = stringResource(R.string.typing_spacebar_text_label),
                value = settings.watch { it.spacebarLabel },
                // The %s token is text the user types, so it travels as an argument.
                hint = stringResource(R.string.typing_spacebar_text_hint, "%s"),
                default = SettingsDefaults.spacebarLabel,
            ) { repository.setSpacebarLabel(it) }
        }
        item(level = SettingLevel.ADVANCED) {
            // Issue #752: the speed of the last few words, beside the label.
            ToggleSetting(
                R.string.typing_spacebar_live_wpm_title,
                stringResource(R.string.typing_spacebar_live_wpm_subtitle),
                settings.watch { it.spacebarLiveWpm },
                info = stringResource(R.string.typing_spacebar_live_wpm_info),
                default = SettingsDefaults.spacebarLiveWpm,
            ) { scope.launch { repository.setSpacebarLiveWpm(it) } }
        }
    }

    pickingSlot?.let { slot ->
        KeyBindingPicker(
            current = swipeBindings.bindingOf(slot),
            layouts = pickLayouts,
            modes = pickModes,
            onDismiss = { pickingSlot = null },
        ) { binding ->
            pickingSlot = null
            scope.launch { repository.setSpaceSwipeAction(slot, binding) }
        }
    }
}

/**
 * Flicks and swipes: the short flicks on a key, the possessive swipe, the
 * edge swipe, and the three groups of swipes the user lays over the keys. The
 * third page under Gestures.
 */
@Composable
internal fun TypingFlicksSettings(
    repository: SettingsRepository,
    settings: LiveSettings,
) {
    val scope = rememberCoroutineScope()
    // The two rows that settle a flick against a glided word.
    val glideOn = settings.watch { it.gestureTyping }
    SettingsGroup(stringResource(R.string.typing_group_flicks_title)) {
        item(level = SettingLevel.STANDARD) {
            // Issue #178: a quick flick down on a key types its corner hint.
            ToggleSetting(
                R.string.typing_hint_flick_title,
                stringResource(R.string.typing_hint_flick_subtitle),
                settings.watch { it.layoutBehavior.hintFlick },
                info = stringResource(R.string.typing_hint_flick_info),
                default = SettingsDefaults.layoutBehavior.hintFlick,
            ) { scope.launch { repository.setHintFlick(it) } }
        }
        item(level = SettingLevel.ADVANCED) {
            // The hint flick's upward twin: a quick flick up types the capital.
            ToggleSetting(
                R.string.typing_capital_flick_title,
                stringResource(R.string.typing_capital_flick_subtitle),
                settings.watch { it.layoutBehavior.capitalFlick },
                info = stringResource(R.string.typing_capital_flick_info),
                default = SettingsDefaults.layoutBehavior.capitalFlick,
            ) { scope.launch { repository.setCapitalFlick(it) } }
        }
        item(level = SettingLevel.ADVANCED) {
            // Issue #2025: a quick flick down types the lowercase letter. The
            // hint is the same swipe and has it while it is on.
            val hintHasIt = settings.watch { it.layoutBehavior.hintFlick }
            val takenByHint = stringResource(R.string.typing_lowercase_flick_taken)
            ToggleSetting(
                R.string.typing_lowercase_flick_title,
                if (hintHasIt) takenByHint else stringResource(R.string.typing_lowercase_flick_subtitle),
                settings.watch { it.layoutBehavior.lowercaseFlick },
                info = stringResource(R.string.typing_lowercase_flick_info),
                enabled = !hintHasIt,
                disabledReason = rememberDisabledReason(takenByHint, R.string.typing_hint_flick_title),
                default = SettingsDefaults.layoutBehavior.lowercaseFlick,
            ) { scope.launch { repository.setLowercaseFlick(it) } }
        }
        item(level = SettingLevel.ADVANCED) {
            // Issue #410: keys with flick arms draw them on the face.
            ToggleSetting(
                R.string.typing_flick_hints_title,
                stringResource(R.string.typing_flick_hints_subtitle),
                settings.watch { it.layoutBehavior.flickHints },
                info = stringResource(R.string.typing_flick_hints_info),
                default = SettingsDefaults.layoutBehavior.flickHints,
            ) { scope.launch { repository.setFlickHints(it) } }
        }
        item(level = SettingLevel.ADVANCED) {
            // Issue #1821: a honeycomb key with a flick up in two halves.
            val armsDrawn = settings.watch { it.layoutBehavior.flickHints }
            ToggleSetting(
                R.string.typing_divided_flick_title,
                stringResource(R.string.typing_divided_flick_subtitle),
                settings.watch { it.layoutBehavior.dividedFlickKeys },
                info = stringResource(R.string.typing_divided_flick_info),
                enabled = armsDrawn,
                default = SettingsDefaults.layoutBehavior.dividedFlickKeys,
            ) { scope.launch { repository.setDividedFlickKeys(it) } }
        }
        item(level = SettingLevel.ADVANCED) {
            ToggleSetting(
                R.string.typing_flick_popup_title,
                stringResource(R.string.typing_flick_popup_subtitle),
                settings.watch { it.layoutBehavior.flickPopup },
                info = stringResource(R.string.typing_flick_popup_info),
                default = SettingsDefaults.layoutBehavior.flickPopup,
            ) { scope.launch { repository.setFlickPopup(it) } }
        }
        item(level = SettingLevel.ADVANCED) {
            // Issue #410: a key with arms and no centre types nothing on a tap.
            ToggleSetting(
                R.string.typing_swipe_only_tap_title,
                stringResource(R.string.typing_swipe_only_tap_subtitle),
                settings.watch { it.layoutBehavior.swipeOnlyTapShowsArms },
                info = stringResource(R.string.typing_swipe_only_tap_info),
                default = SettingsDefaults.layoutBehavior.swipeOnlyTapShowsArms,
            ) { scope.launch { repository.setSwipeOnlyTapShowsArms(it) } }
        }
        item(level = SettingLevel.ADVANCED) {
            val dpFormat = stringResource(R.string.typing_value_dp)
            SliderSetting(
                R.string.typing_flick_distance_title,
                subtitle = stringResource(R.string.typing_flick_distance_subtitle),
                value = settings.watch { it.layoutBehavior.flickDistanceDp }.toFloat(),
                range = FlickDistanceRange.first.toFloat()..FlickDistanceRange.last.toFloat(),
                display = { dpFormat.format(it.roundToInt()) },
                info = stringResource(R.string.typing_flick_distance_info),
                default = SettingsDefaults.layoutBehavior.flickDistanceDp.toFloat(),
            ) { scope.launch { repository.setFlickDistanceDp(it.roundToInt()) } }
        }
        item(visible = glideOn, level = SettingLevel.ADVANCED) {
            // Issue #720: where a stroke off a flick key stops being a flick
            // and glide typing takes it.
            val percentFormat = stringResource(R.string.typing_value_percent)
            SliderSetting(
                R.string.typing_flick_reach_title,
                subtitle = stringResource(R.string.typing_flick_reach_subtitle),
                value = settings.watch { it.layoutBehavior.flickReachPct }.toFloat(),
                range = FlickReachRange.first.toFloat()..FlickReachRange.last.toFloat(),
                display = { percentFormat.format(it.roundToInt()) },
                info = stringResource(R.string.typing_flick_reach_info),
                default = SettingsDefaults.layoutBehavior.flickReachPct.toFloat(),
            ) { scope.launch { repository.setFlickReachPct(it.roundToInt()) } }
        }
        item(visible = glideOn, level = SettingLevel.ADVANCED) {
            ToggleSetting(
                R.string.typing_flick_onto_letter_title,
                stringResource(R.string.typing_flick_onto_letter_subtitle),
                settings.watch { it.layoutBehavior.flickOntoLetterGlides },
                info = stringResource(R.string.typing_flick_onto_letter_info),
                default = SettingsDefaults.layoutBehavior.flickOntoLetterGlides,
            ) { scope.launch { repository.setFlickOntoLetterGlides(it) } }
        }
    }
    SettingsGroup(stringResource(R.string.typing_group_other_swipes_title)) {
        item(level = SettingLevel.ADVANCED) {
            // Issue #169: a short straight swipe from a punctuation key to s
            // appends 's to the last word. Its own key, its own row, outside
            // the glide block: it works on tapped words with glide typing off.
            ChoiceSetting(
                title = R.string.typing_possessive_swipe_title,
                subtitle = stringResource(R.string.typing_possessive_swipe_subtitle),
                info = stringResource(R.string.typing_possessive_swipe_info),
                options = listOf(
                    GlideApostropheKey.OFF to
                        stringResource(R.string.typing_glide_apostrophe_off_label),
                    GlideApostropheKey.COMMA to
                        stringResource(R.string.typing_glide_apostrophe_comma_label),
                    GlideApostropheKey.PERIOD to
                        stringResource(R.string.typing_glide_apostrophe_period_label),
                    GlideApostropheKey.APOSTROPHE to
                        stringResource(R.string.typing_glide_apostrophe_key_label),
                ),
                selected = settings.watch { it.gesture.possessiveKey },
                onChange = { scope.launch { repository.setGesturePossessiveKey(it) } },
                default = SettingsDefaults.gesture.possessiveKey,
                detail = { key -> ChoiceDetail(stringResource(possessiveSwipeDescRes(key))) },
            )
        }
        item(level = SettingLevel.ADVANCED) {
            ToggleSetting(
                R.string.typing_edge_swipe_back_title,
                stringResource(R.string.typing_edge_swipe_back_subtitle),
                settings.watch { it.layoutBehavior.edgeSwipeBack },
                info = stringResource(R.string.typing_edge_swipe_back_info),
                default = SettingsDefaults.layoutBehavior.edgeSwipeBack,
            ) { scope.launch { repository.setEdgeSwipeBack(it) } }
        }
        item(level = SettingLevel.ADVANCED) {
            ToggleSetting(
                R.string.typing_back_hides_first_title,
                stringResource(R.string.typing_back_hides_first_subtitle),
                settings.watch { it.layoutBehavior.backHidesFirst },
                info = stringResource(R.string.typing_back_hides_first_info),
                default = SettingsDefaults.layoutBehavior.backHidesFirst,
            ) { scope.launch { repository.setBackHidesFirst(it) } }
        }
    }
    // Issue #647: two, three and four finger swipes over the keys.
    FingerSwipeSettings(repository, settings)
    // Gap list item 18: pinch and stretch on the keys, split and merge by default.
    PinchSettings(repository, settings)
    // Issue #1429: shake the phone to run an action, nothing by default.
    ShakeSettings(repository, settings)
    // Gap list item 44: one finger swiped across the letters, glide off only.
    OneFingerSwipeSettings(repository, settings)
    // Issue #754: hold ?123 still and tap a key to run an action.
    SymbolChordSettings(repository, settings)
    // Short swipes off keys, set here and laid over every layout.
    KeySwipeSettings(repository, settings)
}

@Composable
internal fun TypingHardwareSettings(
    repository: SettingsRepository,
    settings: LiveSettings,
    onOpenHardwareShortcuts: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    // What decides which rows the group holds; each row reads its own value.
    val shortcutsOn = settings.watch { it.hardwareKeyboard.shortcutsEnabled }
    val altDigitHotkeys =
        settings.watch { it.hardwareKeyboard.suggestionHotkeys == SuggestionHotkeyMode.ALT_DIGIT }
    val pickModeKey = parsePickModeKey(settings.watch { it.hardwareKeyboard.pickModeKey })
    var editingPickModeKey by remember { mutableStateOf(false) }
    SettingsGroup(stringResource(R.string.typing_group_hardware_title)) {
        item {
            ToggleSetting(
                R.string.typing_hardware_input_title,
                stringResource(R.string.typing_hardware_input_subtitle),
                settings.watch { it.hardwareKeyboardInput },
                info = stringResource(R.string.typing_hardware_input_info),
                default = SettingsDefaults.hardwareKeyboardInput,
            ) { scope.launch { repository.setHardwareKeyboardInput(it) } }
        }
        item(level = SettingLevel.STANDARD) {
            ToggleSetting(
                R.string.typing_hw_shortcuts_title,
                stringResource(R.string.typing_hw_shortcuts_subtitle),
                shortcutsOn,
                info = stringResource(R.string.typing_hw_shortcuts_info),
                default = SettingsDefaults.hardwareKeyboard.shortcutsEnabled,
            ) { scope.launch { repository.setHwShortcutsEnabled(it) } }
        }
        item(visible = shortcutsOn, level = SettingLevel.STANDARD) {
            // A chord spells itself, so it arrives with no template around it.
            val leaderParts = leaderLabel(parseLeader(settings.watch { it.hardwareKeyboard.leader }) ?: DefaultLeader)
            val leaderText = if (leaderParts.templateRes == 0) {
                leaderParts.text
            } else {
                stringResource(leaderParts.templateRes, leaderParts.text)
            }
            NavRow(
                R.string.typing_hw_shortcuts_list_title,
                stringResource(R.string.typing_hw_shortcuts_list_subtitle),
                value = leaderText,
                route = "hwshortcuts",
                onClick = onOpenHardwareShortcuts,
            )
        }
        item(visible = shortcutsOn, level = SettingLevel.ADVANCED) {
            ToggleSetting(
                R.string.typing_hw_digit_chord_title,
                stringResource(R.string.typing_hw_digit_chord_subtitle),
                settings.watch { it.hardwareKeyboard.toolbarDigitChord },
                info = stringResource(R.string.typing_hw_digit_chord_info),
                default = SettingsDefaults.hardwareKeyboard.toolbarDigitChord,
            ) { scope.launch { repository.setHwToolbarDigitChord(it) } }
        }
        item(visible = shortcutsOn, level = SettingLevel.ADVANCED) {
            ToggleSetting(
                R.string.typing_hw_modifier_words_title,
                stringResource(R.string.typing_hw_modifier_words_subtitle),
                settings.watch { it.hardwareKeyboard.hintModifierWords },
                info = stringResource(R.string.typing_hw_modifier_words_info),
                default = SettingsDefaults.hardwareKeyboard.hintModifierWords,
            ) { scope.launch { repository.setHwHintModifierWords(it) } }
        }
        item(visible = shortcutsOn, level = SettingLevel.ADVANCED) {
            // The readout tracks the live thumb, so its format string is
            // resolved out here: the display lambda is not composable.
            val secondsFormat = stringResource(R.string.typing_hw_picker_timeout_value)
            SliderSetting(
                R.string.typing_hw_picker_timeout_title,
                subtitle = stringResource(R.string.typing_hw_picker_timeout_subtitle),
                value = settings.watch { it.hardwareKeyboard.pickerTimeoutMs }.toFloat(),
                range = PickerTimeoutRange.first.toFloat()..PickerTimeoutRange.last.toFloat(),
                display = { secondsFormat.format("%.1f".format(it / 1000f)) },
                info = stringResource(R.string.typing_hw_picker_timeout_info),
                default = SettingsDefaults.hardwareKeyboard.pickerTimeoutMs.toFloat(),
            ) { scope.launch { repository.setHwPickerTimeoutMs(it.toInt()) } }
        }
        item(level = SettingLevel.ADVANCED) {
            ToggleSetting(
                R.string.typing_hw_panel_nav_title,
                stringResource(R.string.typing_hw_panel_nav_subtitle),
                settings.watch { it.hardwareKeyboard.panelNavigation },
                info = stringResource(R.string.typing_hw_panel_nav_info),
                default = SettingsDefaults.hardwareKeyboard.panelNavigation,
            ) { scope.launch { repository.setHwPanelNavigation(it) } }
        }
        item(level = SettingLevel.ADVANCED) {
            ToggleSetting(
                R.string.typing_hw_dpad_keys_title,
                stringResource(R.string.typing_hw_dpad_keys_subtitle),
                settings.watch { it.hardwareKeyboard.dpadKeyNavigation },
                info = stringResource(R.string.typing_hw_dpad_keys_info),
                // The stored default, not the effective one: a television turns
                // this on for itself (see TelevisionDefaults), and a "reset" that
                // claimed to put it back to off there would be a lie.
                default = SettingsDefaults.hardwareKeyboard.dpadKeyNavigation,
            ) { scope.launch { repository.setHwDpadKeyNavigation(it) } }
        }
        item(level = SettingLevel.ADVANCED) {
            ToggleSetting(
                R.string.typing_hw_esc_title,
                stringResource(R.string.typing_hw_esc_subtitle),
                settings.watch { it.hardwareKeyboard.escClosesPanel },
                info = stringResource(R.string.typing_hw_esc_info),
                default = SettingsDefaults.hardwareKeyboard.escClosesPanel,
            ) { scope.launch { repository.setHwEscClosesPanel(it) } }
        }
        item(level = SettingLevel.STANDARD) {
            ChoiceSetting(
                R.string.typing_hw_suggestion_hotkeys_title,
                subtitle = stringResource(R.string.typing_hw_suggestion_hotkeys_subtitle),
                info = stringResource(R.string.typing_hw_suggestion_hotkeys_info),
                options = SuggestionHotkeyMode.entries.map { it to stringResource(it.labelRes) },
                selected = settings.watch { it.hardwareKeyboard.suggestionHotkeys },
                default = SettingsDefaults.hardwareKeyboard.suggestionHotkeys,
                detail = { mode -> ChoiceDetail(stringResource(suggestionHotkeyDescRes(mode))) },
            ) { scope.launch { repository.setHwSuggestionHotkeys(it) } }
        }
        item(visible = altDigitHotkeys, level = SettingLevel.ADVANCED) {
            ToggleSetting(
                R.string.typing_hw_suggestion_hints_title,
                stringResource(R.string.typing_hw_suggestion_hints_subtitle),
                settings.watch { it.hardwareKeyboard.suggestionHintsAlways },
                info = stringResource(R.string.typing_hw_suggestion_hints_info),
                default = SettingsDefaults.hardwareKeyboard.suggestionHintsAlways,
            ) { scope.launch { repository.setHwSuggestionHintsAlways(it) } }
        }
        item(level = SettingLevel.ADVANCED) {
            // Issue #701: one key that hands the number row to the suggestions.
            NavRow(
                R.string.typing_hw_pick_mode_key_title,
                stringResource(R.string.typing_hw_pick_mode_key_subtitle),
                value = pickModeKey?.let { leaderText(it) } ?: stringResource(CommonR.string.common_off),
                onClick = { editingPickModeKey = true },
            )
        }
        item(level = SettingLevel.ADVANCED) {
            ChoiceSetting(
                R.string.typing_hw_function_keys_title,
                subtitle = stringResource(R.string.typing_hw_function_keys_subtitle),
                info = stringResource(R.string.typing_hw_function_keys_info),
                options = FunctionKeyToolbarMode.entries.map { it to stringResource(it.labelRes) },
                selected = settings.watch { it.hardwareKeyboard.functionKeyToolbar },
                default = SettingsDefaults.hardwareKeyboard.functionKeyToolbar,
            ) { scope.launch { repository.setHwFunctionKeyToolbar(it) } }
        }
        item(level = SettingLevel.STANDARD) {
            ToggleSetting(
                R.string.typing_hw_mac_title,
                stringResource(R.string.typing_hw_mac_subtitle),
                settings.watch { it.hardwareKeyboard.macShortcuts },
                info = stringResource(R.string.typing_hw_mac_info),
                default = SettingsDefaults.hardwareKeyboard.macShortcuts,
            ) { scope.launch { repository.setHwMacShortcuts(it) } }
        }
        item(level = SettingLevel.STANDARD) {
            ToggleSetting(
                R.string.typing_hw_lang_chord_title,
                stringResource(R.string.typing_hw_lang_chord_subtitle),
                settings.watch { it.hardwareKeyboard.languageSwitchChord },
                info = stringResource(R.string.typing_hw_lang_chord_info),
                default = SettingsDefaults.hardwareKeyboard.languageSwitchChord,
            ) { scope.launch { repository.setHwLanguageSwitchChord(it) } }
        }
        item(level = SettingLevel.STANDARD) {
            ToggleSetting(
                R.string.typing_hw_lang_ctrl_shift_title,
                stringResource(R.string.typing_hw_lang_ctrl_shift_subtitle),
                settings.watch { it.hardwareKeyboard.languageSwitchCtrlShift },
                info = stringResource(R.string.typing_hw_lang_ctrl_shift_info),
                default = SettingsDefaults.hardwareKeyboard.languageSwitchCtrlShift,
            ) { scope.launch { repository.setHwLanguageSwitchCtrlShift(it) } }
        }
        item(level = SettingLevel.ADVANCED) {
            ToggleSetting(
                R.string.typing_hw_lang_alt_space_title,
                stringResource(R.string.typing_hw_lang_alt_space_subtitle),
                settings.watch { it.hardwareKeyboard.languageSwitchAltSpace },
                default = SettingsDefaults.hardwareKeyboard.languageSwitchAltSpace,
                info = stringResource(R.string.typing_hw_lang_alt_space_info),
            ) { scope.launch { repository.setHwLanguageSwitchAltSpace(it) } }
        }
        item(level = SettingLevel.ADVANCED) {
            ToggleSetting(
                R.string.typing_hw_lang_shift_space_title,
                stringResource(R.string.typing_hw_lang_shift_space_subtitle),
                settings.watch { it.hardwareKeyboard.languageSwitchShiftSpace },
                default = SettingsDefaults.hardwareKeyboard.languageSwitchShiftSpace,
                info = stringResource(R.string.typing_hw_lang_shift_space_info),
            ) { scope.launch { repository.setHwLanguageSwitchShiftSpace(it) } }
        }
        item(level = SettingLevel.STANDARD) {
            // Named in the phone's language, as the country's own layout: the
            // same words Android's list of physical layouts uses.
            val locale = LocalConfiguration.current.locales[0]
            ChoiceSetting(
                R.string.typing_hw_physical_layout_title,
                subtitle = stringResource(R.string.typing_hw_physical_layout_subtitle),
                info = stringResource(R.string.typing_hw_physical_layout_info),
                options = listOf("" to stringResource(R.string.typing_hw_physical_layout_phone)) +
                    PhysicalLayouts.all.map { layout ->
                        layout.id to java.util.Locale.forLanguageTag(layout.languageTag).getDisplayName(locale)
                            .replaceFirstChar { it.titlecase(locale) }
                    },
                selected = PhysicalLayouts.byId(settings.watch { it.hardwareKeyboard.physicalLayout })?.id.orEmpty(),
                default = SettingsDefaults.hardwareKeyboard.physicalLayout,
            ) { scope.launch { repository.setHwPhysicalLayout(it) } }
        }
        item(level = SettingLevel.STANDARD) {
            ToggleSetting(
                R.string.typing_hw_follow_layout_title,
                stringResource(R.string.typing_hw_follow_layout_subtitle),
                settings.watch { it.hardwareKeyboard.followOnScreenLayout },
                info = stringResource(R.string.typing_hw_follow_layout_info),
                default = SettingsDefaults.hardwareKeyboard.followOnScreenLayout,
            ) { scope.launch { repository.setHwFollowOnScreenLayout(it) } }
        }
        item(level = SettingLevel.ADVANCED) {
            ToggleSetting(
                R.string.typing_hw_auto_show_title,
                stringResource(R.string.typing_hw_auto_show_subtitle),
                settings.watch { it.hardwareKeyboard.autoShowUi },
                info = stringResource(R.string.typing_hw_auto_show_info),
                default = SettingsDefaults.hardwareKeyboard.autoShowUi,
            ) { scope.launch { repository.setHwAutoShowUi(it) } }
        }
    }
    if (editingPickModeKey) {
        // The leader is off limits: the same key cannot both arm the tool
        // picker and toggle pick mode.
        val leader = parseLeader(settings.watch { it.hardwareKeyboard.leader }) ?: DefaultLeader
        LeaderCaptureDialog(
            current = pickModeKey,
            title = R.string.typing_hw_pick_mode_key_title,
            intro = R.string.typing_hw_pick_mode_key_capture_body,
            acceptChord = ::pickModeChordAllowed,
            forbidden = leader.takeIf { settings.watch { it.hardwareKeyboard.shortcutsEnabled } },
            onClear = {
                editingPickModeKey = false
                scope.launch { repository.setHwPickModeKey("") }
            },
            onDismiss = { editingPickModeKey = false },
            onPick = { picked ->
                editingPickModeKey = false
                scope.launch { repository.setHwPickModeKey(formatLeader(picked)) }
            },
        )
    }
}

/** A shortcut key spelled for a human: a chord names itself, a double tap needs its wording. */
@Composable
private fun leaderText(trigger: LeaderTrigger): String {
    val parts = leaderLabel(trigger)
    return if (parts.templateRes == 0) parts.text else stringResource(parts.templateRes, parts.text)
}
/**
 * The letter that opens each tool from a physical keyboard, plus the shortcut key
 * that arms them.
 *
 * The rows are every supported tool rather than a list the user builds, so there
 * is no "add" — a tool either has a letter or it does not, and the unbound ones
 * are still reachable through the toolbox.
 */
@Composable
internal fun HardwareShortcutsSettings(repository: SettingsRepository, settings: LiveSettings) {
    val scope = rememberCoroutineScope()
    // The whole screen is laid out from the bindings and the shortcut key, so
    // they are read here; each row reads whether its own tool is on.
    val toolByLetter = settings.watch { it.hardwareKeyboard.toolByLetter }
    val leader = parseLeader(settings.watch { it.hardwareKeyboard.leader }) ?: DefaultLeader
    var editingLeader by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<ToolbarTool?>(null) }
    var confirmReset by remember { mutableStateOf(false) }

    val tools = remember(toolByLetter) {
        val letterOf = toolByLetter.entries.associate { (letter, tool) -> tool to letter }
        // Bound tools first, in letter order, so the table reads as "what my
        // keyboard does" before "what else could be bound".
        ToolbarTool.entries.filter(::isSupportedTool)
            .sortedWith(compareBy({ letterOf[it] == null }, { letterOf[it] ?: ' ' }, { it.name }))
    }
    val letterOf = toolByLetter.entries.associate { (letter, tool) -> tool to letter }
    // A chord spells itself, so it arrives as plain text; a double tap needs the
    // wording around the modifier name, which only this layer can resolve.
    val leaderSpec = leaderLabel(leader)
    val leaderName = if (leaderSpec.templateRes == 0) {
        leaderSpec.text
    } else {
        stringResource(leaderSpec.templateRes, leaderSpec.text)
    }
    val leaderTitle = stringResource(R.string.hardware_shortcuts_leader_title)

    Column {
        SettingsGroup(
            leaderTitle,
            info = stringResource(R.string.hardware_shortcuts_intro_body, ToolboxLetter, CheatSheetLetter),
        ) {
            item {
                NavRow(
                    R.string.hardware_shortcuts_leader_title,
                    stringResource(R.string.hardware_shortcuts_leader_subtitle),
                    value = leaderName,
                    onClick = { editingLeader = true },
                )
            }
        }
        // What is already bound first, then the free tools by the same groups
        // the Tools screen uses, so a list of every tool reads as a few short
        // ones instead of one long one.
        val assigned = tools.filter { letterOf[it] != null }
        if (assigned.isNotEmpty()) {
            SettingsGroup(stringResource(R.string.hardware_shortcuts_assigned_group_title)) {
                for (tool in assigned) {
                    item { HardwareShortcutRow(tool, letterOf[tool], settings, repository) { editing = tool } }
                }
            }
        }
        for ((groupTitle, groupTools) in ToolGroups.withExtensions(LocalExtensions.current)) {
            val free = groupTools.filter { it in tools && letterOf[it] == null }
            if (free.isEmpty()) continue
            SettingsGroup(stringResource(groupTitle)) {
                for (tool in free) {
                    item { HardwareShortcutRow(tool, null, settings, repository) { editing = tool } }
                }
            }
        }
        // Action-only tools sit in no group of the Tools screen, but a
        // shortcut is one of the bindings they exist for.
        val freeActions = tools.filter { it in ActionOnlyTools && letterOf[it] == null }
        if (freeActions.isNotEmpty()) {
            SettingsGroup(stringResource(R.string.tools_group_other_title)) {
                for (tool in freeActions) {
                    item { HardwareShortcutRow(tool, null, settings, repository) { editing = tool } }
                }
            }
        }
        TextButton(
            onClick = { confirmReset = true },
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
        ) { Text(stringResource(CommonR.string.common_reset_defaults)) }
    }

    if (editingLeader) {
        LeaderCaptureDialog(
            current = leader,
            onDismiss = { editingLeader = false },
            onPick = { picked ->
                editingLeader = false
                scope.launch { repository.setHwLeader(formatLeader(picked)) }
            },
        )
    }
    editing?.let { tool ->
        LetterCaptureDialog(
            tool = tool,
            current = letterOf[tool],
            takenBy = { letter -> toolByLetter[letter] },
            onDismiss = { editing = null },
            onPick = { letter ->
                editing = null
                scope.launch { repository.setHwToolLetter(letter, tool) }
            },
        )
    }
    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text(stringResource(R.string.hardware_shortcuts_reset_title)) },
            text = { Text(stringResource(R.string.hardware_shortcuts_reset_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmReset = false
                    scope.launch {
                        repository.setHwToolLetters(DefaultToolLetters)
                        repository.setHwLeader(formatLeader(DefaultLeader))
                    }
                }) { Text(stringResource(CommonR.string.common_reset)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmReset = false }) {
                    Text(stringResource(CommonR.string.common_cancel))
                }
            },
        )
    }
}
/**
 * Picks the shortcut key: a double-tapped modifier, or a chord pressed on an
 * attached keyboard.
 *
 * The double-tap choices matter more than the capture field — most people
 * editing this screen are holding a phone with no keyboard plugged in, and a
 * "press a key" prompt would leave them stuck.
 */
@Composable
private fun LeaderCaptureDialog(
    current: LeaderTrigger?,
    onDismiss: () -> Unit,
    onPick: (LeaderTrigger) -> Unit,
    @StringRes title: Int = R.string.hardware_shortcuts_leader_title,
    @StringRes intro: Int = R.string.hardware_shortcuts_capture_body,
    // A bare key would swallow ordinary typing, and a chord this app cannot
    // name cannot be stored.
    acceptChord: (KeyChord) -> Boolean = { it.hasModifier && formatChord(it) != null },
    // Another shortcut's key, which this one may not take.
    forbidden: LeaderTrigger? = null,
    // Offers a way to have no key at all, for a shortcut that may be unset.
    onClear: (() -> Unit)? = null,
) {
    var captured by remember { mutableStateOf<KeyChord?>(null) }
    val requester = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { requester.requestFocus() } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(title)) },
        text = {
            Column {
                CaptionText(stringResource(R.string.hardware_shortcuts_double_tap_body))
                for (modifier in TapModifier.entries) {
                    val trigger = LeaderTrigger.DoubleTap(modifier)
                    if (trigger == forbidden) continue
                    // The same wording the row on the settings screen shows, and
                    // a double tap always carries a template to fill.
                    val spec = leaderLabel(trigger)
                    WmRow(
                        title = stringResource(spec.templateRes, spec.text),
                        trailing = {
                            if (current == trigger && captured == null) {
                                Icon(
                                    Icons.Outlined.Check,
                                    contentDescription = stringResource(
                                        R.string.hardware_shortcuts_current_desc,
                                    ),
                                )
                            }
                        },
                        onClick = { onPick(trigger) },
                    )
                }
                Spacer(Modifier.height(8.dp))
                CaptionText(stringResource(intro))
                // A real focusable window, unlike the keyboard's own, so Compose
                // focus is the right tool here.
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
                        .focusRequester(requester)
                        .focusable()
                        .onPreviewKeyEvent { event ->
                            if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                            val native = event.nativeKeyEvent
                            // Wait for the key the modifiers are qualifying.
                            if (KeyEvent.isModifierKey(native.keyCode)) return@onPreviewKeyEvent true
                            val chord = KeyChord(
                                keyCode = native.keyCode,
                                ctrl = native.isCtrlPressed,
                                alt = native.isAltPressed,
                                shift = native.isShiftPressed,
                                meta = native.isMetaPressed,
                            )
                            captured = chord.takeIf(acceptChord)
                            true
                        },
                ) {
                    Text(
                        captured?.let(::describeChord)
                            ?: stringResource(R.string.hardware_shortcuts_waiting_progress),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                captured?.let { chord ->
                    if (forbidden == LeaderTrigger.Chord(chord)) {
                        CaptionText(
                            stringResource(R.string.typing_hw_pick_mode_key_leader_error, describeChord(chord)),
                            error = true,
                        )
                    } else if (chord in ReservedChords) {
                        CaptionText(
                            stringResource(
                                R.string.hardware_shortcuts_reserved_error,
                                describeChord(chord),
                            ),
                            error = true,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = captured != null && forbidden != captured?.let(LeaderTrigger::Chord),
                onClick = { captured?.let { onPick(LeaderTrigger.Chord(it)) } },
            ) { Text(stringResource(R.string.hardware_shortcuts_use_action)) }
        },
        dismissButton = {
            Row {
                if (onClear != null && current != null) {
                    TextButton(onClick = onClear) { Text(stringResource(R.string.typing_hw_pick_mode_key_clear_action)) }
                }
                TextButton(onClick = onDismiss) { Text(stringResource(CommonR.string.common_cancel)) }
            }
        },
    )
}
/**
 * Picks the letter for one tool. Typed rather than captured: this is a single
 * character, and a text field works with or without a keyboard attached.
 */
@Composable
private fun LetterCaptureDialog(
    tool: ToolbarTool,
    current: Char?,
    takenBy: (Char) -> ToolbarTool?,
    onDismiss: () -> Unit,
    onPick: (Char) -> Unit,
) {
    var text by remember { mutableStateOf(current?.toString().orEmpty()) }
    val letter = text.trim().uppercase().firstOrNull()
    val valid = letter != null && (letter in 'A'..'Z' || letter in '0'..'9') &&
        letter !in ReservedLetters
    val clash = letter?.let(takenBy)?.takeIf { it != tool }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(toolTitle(tool))) },
        text = {
            Column {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.takeLast(1) },
                    label = { Text(stringResource(R.string.hardware_shortcuts_letter_label)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Characters,
                    ),
                )
                Spacer(Modifier.height(8.dp))
                when {
                    letter in ReservedLetters -> CaptionText(
                        stringResource(
                            R.string.hardware_shortcuts_letter_reserved_error,
                            letter?.toString().orEmpty(),
                            ToolboxLetter,
                            CheatSheetLetter,
                        ),
                        error = true,
                    )
                    clash != null -> CaptionText(
                        stringResource(
                            R.string.hardware_shortcuts_letter_clash_body,
                            letter.toString(),
                            toolTitle(clash),
                        ),
                    )
                    else -> CaptionText(stringResource(R.string.hardware_shortcuts_letter_hint))
                }
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = { letter?.let(onPick) }) {
                Text(
                    if (clash != null) {
                        stringResource(R.string.hardware_shortcuts_letter_move_action)
                    } else {
                        stringResource(CommonR.string.common_save)
                    },
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(CommonR.string.common_cancel)) }
        },
    )
}

/**
 * What two quick presses of space type. Two booleans in the repository, one
 * decision on screen: the tab had priority over the full stop whenever both
 * were on, so the pair only ever meant one of these three.
 */
// See the note on ToolbarFit: a file-private enum carries its own glyph,
// because [ChoiceOptionIcons] cannot name a type it cannot see.
private enum class DoubleSpaceAction(
    @StringRes val labelRes: Int,
    @StringRes val descRes: Int,
    val icon: ImageVector,
) {
    NONE(
        R.string.typing_double_space_none_label,
        R.string.typing_double_space_none_desc,
        Icons.Outlined.Block,
    ),
    PERIOD(
        R.string.typing_double_space_period_label,
        R.string.typing_double_space_period_desc,
        Icons.Outlined.FiberManualRecord,
    ),
    TAB(
        R.string.typing_double_space_tab_label,
        R.string.typing_double_space_tab_desc,
        Icons.Outlined.KeyboardTab,
    ),
    UNDO(
        R.string.typing_double_space_undo_label,
        R.string.typing_double_space_undo_desc,
        Icons.AutoMirrored.Outlined.Undo,
    ),
}

/**
 * The glide trail as one choice. Three sliders in the repository (width,
 * length, opacity), one decision on screen: how much of a line a glide
 * leaves. Each preset names the three values it writes; [OFF] writes only an
 * opacity of zero, which is how the trail is switched off, and leaves the
 * width and length for the day it comes back.
 */
private enum class TrailStyle(
    @StringRes val labelRes: Int,
    val widthDp: Float,
    val durationMs: Int,
    val opacity: Float,
) {
    /** The label is the shared "Off" string, so this carries none of its own. */
    OFF(0, 10f, 350, 0f),
    THIN(R.string.typing_trail_style_thin_label, 6f, 250, 0.45f),
    NORMAL(R.string.typing_trail_style_normal_label, 10f, 350, 0.55f),
    BOLD(R.string.typing_trail_style_bold_label, 16f, 500, 0.75f),
    ;

    companion object {
        /**
         * The preset the stored values stand nearest to. No trail is [OFF]
         * whatever the width; otherwise the width decides, since it is the
         * one of the three a glance at the board reads.
         */
        fun of(gesture: GestureSettings): TrailStyle = when {
            gesture.trailOpacity <= 0f -> OFF
            gesture.trailWidthDp < 8f -> THIN
            gesture.trailWidthDp > 13f -> BOLD
            else -> NORMAL
        }
    }
}

private val DefaultTrailStyle = TrailStyle.of(SettingsDefaults.gesture)

private val DefaultDoubleSpace = when {
    SettingsDefaults.autoText.doubleSpaceUndo -> DoubleSpaceAction.UNDO
    SettingsDefaults.autoText.doubleSpaceTab -> DoubleSpaceAction.TAB
    SettingsDefaults.autoText.doubleSpacePeriod -> DoubleSpaceAction.PERIOD
    else -> DoubleSpaceAction.NONE
}

/** One tool in the hardware-shortcut list: its icon, the letter it holds, and the way to clear it. */
@Composable
private fun HardwareShortcutRow(
    tool: ToolbarTool,
    letter: Char?,
    settings: LiveSettings,
    repository: SettingsRepository,
    onEdit: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val toolOff = settings.watch { tool !in it.enabledTools || !isUsableTool(tool, it) }
            WmRow(
                title = stringResource(toolTitle(tool)),
                leading = {
                    SlotIcon(IconSlots.forTool(tool), contentDescription = null)
                },
                // A tool with no API key is off as far as the keyboard
                // is concerned, whatever the Tools screen last stored.
                subtitle = if (toolOff) {
                    stringResource(R.string.hardware_shortcuts_tool_off_subtitle)
                } else {
                    null
                },
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            letter?.toString() ?: stringResource(CommonR.string.common_none),
                            style = MaterialTheme.typography.titleMedium,
                            color = if (letter == null) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                        )
                        if (letter != null) {
                            IconButton(onClick = {
                                scope.launch { repository.setHwToolLetter(letter, null) }
                            }) {
                                Icon(
                                    Icons.Outlined.Close,
                                    contentDescription = stringResource(
                                        R.string.hardware_shortcuts_unbind_desc,
                                        toolTitle(tool),
                                    ),
                                )
                            }
                        }
                    }
                },
                onClick = onEdit,
            )
}

/** What the swipe up does under each answer, for the sheet. */
private fun spaceSwipeUpDescRes(up: SpaceSwipeUp): Int = when (up) {
    SpaceSwipeUp.NONE -> R.string.typing_space_swipe_up_none_desc
    SpaceSwipeUp.TOUCHPAD -> R.string.typing_space_swipe_up_touchpad_desc
    SpaceSwipeUp.NUMPAD -> R.string.typing_space_swipe_up_numpad_desc
    SpaceSwipeUp.ACTION -> R.string.typing_space_swipe_action_desc
}

/** What one spacebar swipe slot does under each answer, for the sheet. */
private fun spaceSwipeDescRes(action: SpaceSwipeAction): Int = when (action) {
    SpaceSwipeAction.NONE -> R.string.typing_space_swipe_none_desc
    SpaceSwipeAction.LANGUAGE -> R.string.typing_space_swipe_language_desc
    SpaceSwipeAction.CURSOR -> R.string.typing_space_swipe_cursor_desc
    SpaceSwipeAction.NUMPAD -> R.string.typing_space_swipe_numpad_desc
    SpaceSwipeAction.KEYBOARDS -> R.string.typing_space_swipe_keyboards_desc
    SpaceSwipeAction.SECONDARY_LAYOUT -> R.string.typing_space_swipe_secondary_desc
    SpaceSwipeAction.ACTION -> R.string.typing_space_swipe_action_desc
}

/**
 * How far a detected language is allowed to go, for the sheet. The names are
 * three points on a dial and say nothing about what moves.
 */
private fun detectionStrengthDescRes(strength: LanguageDetectionStrength): Int = when (strength) {
    LanguageDetectionStrength.GENTLE -> R.string.typing_language_detection_gentle_desc
    LanguageDetectionStrength.BALANCED -> R.string.typing_language_detection_balanced_desc
    LanguageDetectionStrength.AGGRESSIVE -> R.string.typing_language_detection_aggressive_desc
}

/**
 * How long an undone correction stays undone, for the sheet. Each line says
 * what the level costs the user, not how the store spells it.
 */
private fun slipFixesDescRes(level: SlipFixes): Int = when (level) {
    SlipFixes.OFF -> R.string.typing_fix_several_slips_off_desc
    SlipFixes.CAREFUL -> R.string.typing_fix_several_slips_careful_desc
    SlipFixes.EAGER -> R.string.typing_fix_several_slips_eager_desc
}

private fun undoMemoryDescRes(level: UndoMemory): Int = when (level) {
    UndoMemory.OFF -> R.string.typing_undo_memory_off_desc
    UndoMemory.LIGHT -> R.string.typing_undo_memory_light_desc
    UndoMemory.NORMAL -> R.string.typing_undo_memory_normal_desc
    UndoMemory.STRICT -> R.string.typing_undo_memory_strict_desc
}

/** What each grouping does to a long number, for the sheet. */
private fun numberGroupingDescRes(style: NumberGrouping): Int = when (style) {
    NumberGrouping.AUTO -> R.string.typing_smart_number_grouping_auto_desc
    NumberGrouping.WESTERN -> R.string.typing_smart_number_grouping_western_desc
    NumberGrouping.SOUTH_ASIAN -> R.string.typing_smart_number_grouping_south_asian_desc
}

/** Where the possessive swipe starts, for its sheet (#169). */
private fun possessiveSwipeDescRes(key: GlideApostropheKey): Int = when (key) {
    GlideApostropheKey.COMMA -> R.string.typing_possessive_swipe_comma_desc
    GlideApostropheKey.PERIOD -> R.string.typing_possessive_swipe_period_desc
    GlideApostropheKey.APOSTROPHE -> R.string.typing_possessive_swipe_key_desc
    GlideApostropheKey.OFF, GlideApostropheKey.SPACE -> R.string.typing_possessive_swipe_off_desc
}

/** Which key carries the apostrophe in a glide, and what it costs, for the sheet. */
private fun glideApostropheDescRes(key: GlideApostropheKey): Int = when (key) {
    GlideApostropheKey.OFF -> R.string.typing_glide_apostrophe_off_desc
    GlideApostropheKey.COMMA -> R.string.typing_glide_apostrophe_comma_desc
    GlideApostropheKey.PERIOD -> R.string.typing_glide_apostrophe_period_desc
    GlideApostropheKey.SPACE -> R.string.typing_glide_apostrophe_space_desc
    GlideApostropheKey.APOSTROPHE -> R.string.typing_glide_apostrophe_key_desc
}

/** One line under each tier of the glide picker's "When to ask" choice. */
@StringRes
private fun glidePickerSensitivityDescRes(tier: GlidePickerSensitivity): Int = when (tier) {
    GlidePickerSensitivity.NEAR_TIES -> R.string.typing_glide_picker_near_ties_desc
    GlidePickerSensitivity.CLOSE_CALLS -> R.string.typing_glide_picker_close_calls_desc
    GlidePickerSensitivity.ANY_DOUBT -> R.string.typing_glide_picker_any_doubt_desc
    GlidePickerSensitivity.EVERY_PAUSE -> R.string.typing_glide_picker_every_pause_desc
}

/** What a number key does on a physical keyboard, for the sheet. */
private fun suggestionHotkeyDescRes(mode: SuggestionHotkeyMode): Int = when (mode) {
    SuggestionHotkeyMode.OFF -> R.string.typing_hw_suggestion_hotkeys_off_desc
    SuggestionHotkeyMode.LEADER_DIGIT -> R.string.typing_hw_suggestion_hotkeys_leader_desc
    SuggestionHotkeyMode.ALT_DIGIT -> R.string.typing_hw_suggestion_hotkeys_alt_desc
}

/**
 * Whose words a swipe may answer with, how steady the word it shows is, and
 * whether it may finish a word early — three settings that only make sense
 * beside one another, so they are written and read together.
 */
@Suppress("LongMethod")
/**
 * Two-thumb Backspace (#1188): what one press does to a word typed with
 * both thumbs, and the two first-tap stages ahead of it. "Current behavior"
 * keeps the rules from before the choice, so it hides the stages, which it
 * does not use. The subtitle spells the tap order out as text.
 */
private fun SettingsGroupScope.twoThumbBackspaceRows(
    settings: LiveSettings,
    repository: SettingsRepository,
    scope: CoroutineScope,
    twoThumb: Boolean,
    wordEnd: TwoThumbWordEnd,
    /** Backspace's action is Retype word, or the Retype button is on. */
    retypes: Boolean,
) {
    item(visible = twoThumb, level = SettingLevel.STANDARD) {
        val action = settings.watch { it.gesture.twoThumbBackspace }
        val spaceFirst = settings.watch { it.gesture.twoThumbBackspaceSpaceFirst }
        val joinFirst = settings.watch { it.gesture.twoThumbBackspaceJoinFirst }
        val correctionUndo = settings.watch { it.correction.revertOnBackspace }
        val joinPossible = wordEnd == TwoThumbWordEnd.ALL_UP &&
            settings.watch { it.gesture.twoThumbRetractWindowMs } > 0
        val subtitle = if (action == TwoThumbBackspace.CURRENT) {
            stringResource(R.string.typing_two_thumb_backspace_current_subtitle)
        } else {
            val steps = buildList {
                if (joinFirst && joinPossible) add(stringResource(R.string.typing_two_thumb_backspace_step_join))
                if (spaceFirst) add(stringResource(R.string.typing_two_thumb_backspace_step_space))
                if (correctionUndo) add(stringResource(R.string.typing_two_thumb_backspace_step_correction))
                add(
                    stringResource(
                        when (action) {
                            TwoThumbBackspace.RETYPE_WORD -> R.string.typing_two_thumb_backspace_step_retype
                            TwoThumbBackspace.DELETE_CHARACTER -> R.string.typing_two_thumb_backspace_step_character
                            TwoThumbBackspace.TRIM_END -> R.string.typing_two_thumb_backspace_step_trim
                            else -> R.string.typing_two_thumb_backspace_step_undo
                        },
                    ),
                )
            }
            stringResource(R.string.typing_two_thumb_backspace_order, steps.joinToString(", "))
        }
        ChoiceSetting(
            title = R.string.typing_two_thumb_backspace_title,
            subtitle = subtitle,
            info = stringResource(R.string.typing_two_thumb_backspace_info),
            options = listOf(
                TwoThumbBackspace.CURRENT to stringResource(R.string.typing_two_thumb_backspace_current_label),
                TwoThumbBackspace.UNDO_STEP to stringResource(R.string.typing_two_thumb_backspace_undo_label),
                TwoThumbBackspace.TRIM_END to stringResource(R.string.typing_two_thumb_backspace_trim_label),
                TwoThumbBackspace.RETYPE_WORD to stringResource(R.string.typing_two_thumb_backspace_retype_label),
                TwoThumbBackspace.DELETE_CHARACTER to
                    stringResource(R.string.typing_two_thumb_backspace_character_label),
            ),
            selected = action,
            onChange = { scope.launch { repository.setGestureTwoThumbBackspace(it) } },
            default = SettingsDefaults.gesture.twoThumbBackspace,
            detail = { option ->
                ChoiceDetail(
                    stringResource(
                        when (option) {
                            TwoThumbBackspace.CURRENT -> R.string.typing_two_thumb_backspace_current_desc
                            TwoThumbBackspace.UNDO_STEP -> R.string.typing_two_thumb_backspace_undo_desc
                            TwoThumbBackspace.TRIM_END -> R.string.typing_two_thumb_backspace_trim_desc
                            TwoThumbBackspace.RETYPE_WORD -> R.string.typing_two_thumb_backspace_retype_desc
                            TwoThumbBackspace.DELETE_CHARACTER -> R.string.typing_two_thumb_backspace_character_desc
                        },
                    ),
                )
            },
        )
    }
    item(visible = twoThumb, level = SettingLevel.STANDARD) {
        val custom = settings.watch { it.gesture.twoThumbBackspace } != TwoThumbBackspace.CURRENT
        ToggleSetting(
            R.string.typing_two_thumb_backspace_space_first_title,
            stringResource(
                if (custom) {
                    R.string.typing_two_thumb_backspace_space_first_subtitle
                } else {
                    R.string.typing_two_thumb_backspace_needs_action
                },
            ),
            settings.watch { it.gesture.twoThumbBackspaceSpaceFirst },
            info = stringResource(R.string.typing_two_thumb_backspace_space_first_info),
            enabled = custom,
            disabledReason = rememberDisabledReason(
                stringResource(R.string.typing_two_thumb_backspace_needs_action),
                R.string.typing_two_thumb_backspace_title,
            ),
            default = SettingsDefaults.gesture.twoThumbBackspaceSpaceFirst,
        ) { scope.launch { repository.setGestureTwoThumbBackspaceSpaceFirst(it) } }
    }
    item(visible = twoThumb, level = SettingLevel.STANDARD) {
        val custom = settings.watch { it.gesture.twoThumbBackspace } != TwoThumbBackspace.CURRENT
        val joinPossible = wordEnd == TwoThumbWordEnd.ALL_UP &&
            settings.watch { it.gesture.twoThumbRetractWindowMs } > 0
        val reason = stringResource(
            if (custom) {
                R.string.typing_two_thumb_backspace_join_first_needs_retract
            } else {
                R.string.typing_two_thumb_backspace_needs_action
            },
        )
        ToggleSetting(
            R.string.typing_two_thumb_backspace_join_first_title,
            if (custom && joinPossible) {
                stringResource(R.string.typing_two_thumb_backspace_join_first_subtitle)
            } else {
                reason
            },
            settings.watch { it.gesture.twoThumbBackspaceJoinFirst },
            info = stringResource(R.string.typing_two_thumb_backspace_join_first_info),
            enabled = custom && joinPossible,
            disabledReason = rememberDisabledReason(
                reason,
                if (custom) R.string.typing_two_thumb_retract_title else R.string.typing_two_thumb_backspace_title,
            ),
            default = SettingsDefaults.gesture.twoThumbBackspaceJoinFirst,
        ) { scope.launch { repository.setGestureTwoThumbBackspaceJoinFirst(it) } }
    }
    // Which word Retype takes while a later one is open: asked wherever a
    // Retype can happen, by Backspace's action or by the button.
    item(visible = twoThumb && retypes, level = SettingLevel.STANDARD) {
        ChoiceSetting(
            title = R.string.typing_retype_target_title,
            subtitle = stringResource(R.string.typing_retype_target_subtitle),
            info = stringResource(R.string.typing_retype_target_info),
            options = listOf(
                RetypeTarget.WORD_AT_CARET to stringResource(R.string.typing_retype_target_caret_label),
                RetypeTarget.LAST_FINISHED to stringResource(R.string.typing_retype_target_finished_label),
            ),
            selected = settings.watch { it.gesture.retypeTarget },
            onChange = { scope.launch { repository.setGestureRetypeTarget(it) } },
            default = SettingsDefaults.gesture.retypeTarget,
            detail = { option ->
                ChoiceDetail(
                    stringResource(
                        when (option) {
                            RetypeTarget.WORD_AT_CARET -> R.string.typing_retype_target_caret_desc
                            RetypeTarget.LAST_FINISHED -> R.string.typing_retype_target_finished_desc
                        },
                    ),
                )
            },
        )
    }
}

private fun SettingsGroupScope.glideVocabularyRows(
    settings: LiveSettings,
    repository: SettingsRepository,
    scope: CoroutineScope,
) {
    // Whose words a swipe may answer with — the same question as
    // the row above, asked on the other axis.
    item {
        // Automatic behaves like whichever rung the user has accepted on the
        // strip, which the options alone cannot show (#316).
        val sandbox = settings.watch { it.gesture.sandbox }
        val rung by produceState<GlideSandbox?>(null, sandbox) {
            value = if (sandbox == GlideSandbox.AUTOMATIC) repository.glideSandboxRung() else null
        }
        ChoiceSetting(
            title = R.string.typing_glide_sandbox_title,
            subtitle = rung?.let {
                stringResource(R.string.typing_glide_sandbox_automatic_subtitle, stringResource(it.labelRes))
            } ?: stringResource(R.string.typing_glide_sandbox_subtitle),
            info = stringResource(R.string.typing_glide_sandbox_info),
            options = GlideSandbox.entries.map { it to stringResource(it.labelRes) },
            selected = sandbox,
            onChange = { scope.launch { repository.setGestureSandbox(it) } },
            default = SettingsDefaults.gesture.sandbox,
        )
    }
    // The way back out of the sandbox, one word at a time: the stroke that
    // wrote a word, handed to every list there is (#135). Always reachable
    // from a held word on the strip; this is only whether it also offers
    // itself, which costs a strip slot each time a swiped word is read back.
    item {
        ToggleSetting(
            R.string.typing_glide_search_all_chip_title,
            stringResource(R.string.typing_glide_search_all_chip_subtitle),
            settings.watch { it.gesture.searchAllChip },
            info = stringResource(R.string.typing_glide_search_all_chip_info),
            default = SettingsDefaults.gesture.searchAllChip,
        ) { scope.launch { repository.setGestureSearchAllChip(it) } }
    }
    // How far back that search reaches (#905): each kept path costs memory.
    item {
        val numberFormat = stringResource(R.string.values_number)
        SliderSetting(
            R.string.typing_glide_kept_strokes_title,
            subtitle = stringResource(R.string.typing_glide_kept_strokes_subtitle),
            value = settings.watch { it.gesture.keptStrokes }.toFloat(),
            range = GlideKeptStrokesRange.first.toFloat()..GlideKeptStrokesRange.last.toFloat(),
            display = { numberFormat.format(it.roundToInt()) },
            info = stringResource(R.string.typing_glide_kept_strokes_info),
            default = SettingsDefaults.gesture.keptStrokes.toFloat(),
        ) { scope.launch { repository.setGestureKeptStrokes(it.roundToInt()) } }
    }
    // How hard the word shown mid-stroke resists being replaced.
    item {
        ChoiceSetting(
            title = R.string.typing_glide_steadiness_title,
            subtitle = stringResource(R.string.typing_glide_steadiness_subtitle),
            info = stringResource(R.string.typing_glide_steadiness_info),
            options = GlidePreviewSteadiness.entries.map {
                it to stringResource(it.labelRes)
            },
            selected = settings.watch { it.gesture.previewSteadiness },
            onChange = { scope.launch { repository.setGesturePreviewSteadiness(it) } },
            default = SettingsDefaults.gesture.previewSteadiness,
        )
    }
    // Whether a glide may offer a word the stroke has not finished
    // spelling — the tap typist's head start, for a swipe.
    item {
        // Two-thumb typing ends a word at Space or a pause, never at the lift,
        // so there is no lift for a guess to be typed on and its strokes are
        // read without one. The row says so rather than sit there inert (#1250).
        val twoThumb = settings.watch { it.gesture.twoThumbGlide }
        ChoiceSetting(
            title = R.string.typing_glide_lookahead_title,
            subtitle = stringResource(
                if (twoThumb) {
                    R.string.typing_glide_lookahead_two_thumb_subtitle
                } else {
                    R.string.typing_glide_lookahead_subtitle
                },
            ),
            info = stringResource(R.string.typing_glide_lookahead_info),
            options = GlideLookAhead.entries.map { it to stringResource(it.labelRes) },
            selected = settings.watch { it.gesture.lookAhead },
            onChange = { scope.launch { repository.setGestureLookAhead(it) } },
            default = SettingsDefaults.gesture.lookAhead,
        )
    }
    // The letters the stroke itself marks, for a word no list has (#1291):
    // the other way a swipe can answer with something it was not given.
    item {
        ChoiceSetting(
            title = R.string.typing_glide_drawn_letters_title,
            subtitle = stringResource(R.string.typing_glide_drawn_letters_subtitle),
            info = stringResource(R.string.typing_glide_drawn_letters_info),
            options = GlideDrawnLetters.entries.map { it to stringResource(it.labelRes) },
            selected = settings.watch { it.gesture.drawnLetters },
            onChange = { scope.launch { repository.setGestureDrawnLetters(it) } },
            default = SettingsDefaults.gesture.drawnLetters,
        )
    }
    // Which word the stroke colours rather than only bolds, and how far that
    // colour reaches. Here rather than in Appearance because what it says is
    // about the decode, not about the strip: bold means "this leads", colour
    // means "this is what a lift types".
    item {
        ChoiceSetting(
            title = R.string.typing_glide_commit_color_title,
            subtitle = stringResource(R.string.typing_glide_commit_color_subtitle),
            info = stringResource(R.string.typing_glide_commit_color_info),
            options = GlideCommitColor.entries.map { it to stringResource(it.labelRes) },
            selected = settings.watch { it.gesture.commitColor },
            onChange = { scope.launch { repository.setGestureCommitColor(it) } },
            default = SettingsDefaults.gesture.commitColor,
        )
    }
    item {
        ChoiceSetting(
            title = R.string.typing_glide_commit_scope_title,
            subtitle = stringResource(R.string.typing_glide_commit_scope_subtitle),
            info = stringResource(R.string.typing_glide_commit_scope_info),
            options = GlideCommitColorScope.entries.map { it to stringResource(it.labelRes) },
            selected = settings.watch { it.gesture.commitColorScope },
            onChange = { scope.launch { repository.setGestureCommitColorScope(it) } },
            default = SettingsDefaults.gesture.commitColorScope,
        )
    }
}

/**
 * The decoder's three tolerances: how far the start, the end and the middle of
 * a stroke may sit from the keys of a word for that word to be an answer at all
 * (#222). Out of line for the same reason as [glideVocabularyRows] — the screen
 * body is past its length budget and these three belong together.
 *
 * All three are in key widths and share [GlideRadiusRange] with the setters
 * that store them, so a value the slider reaches is always one that is kept.
 */
private fun SettingsGroupScope.glideRadiusRows(
    settings: LiveSettings,
    repository: SettingsRepository,
    scope: CoroutineScope,
) {
    // Where the finger went down, which is a deliberate placement.
    item {
        val valueFormat = stringResource(R.string.typing_value_multiplier_suffix)
        SliderSetting(
            R.string.typing_glide_start_radius_title,
            subtitle = stringResource(R.string.typing_glide_start_radius_subtitle),
            value = settings.watch { it.gesture.startRadius },
            range = GlideRadiusRange,
            display = { valueFormat.format("%.1f".format(it)) },
            info = stringResource(R.string.typing_glide_start_radius_info),
            default = SettingsDefaults.gesture.startRadius,
        ) { scope.launch { repository.setGestureStartRadius(it) } }
    }
    // Where it came up, which is only where a movement stopped.
    item {
        val valueFormat = stringResource(R.string.typing_value_multiplier_suffix)
        SliderSetting(
            R.string.typing_glide_end_radius_title,
            subtitle = stringResource(R.string.typing_glide_end_radius_subtitle),
            value = settings.watch { it.gesture.endRadius },
            range = GlideRadiusRange,
            display = { valueFormat.format("%.1f".format(it)) },
            info = stringResource(R.string.typing_glide_end_radius_info),
            default = SettingsDefaults.gesture.endRadius,
        ) { scope.launch { repository.setGestureEndRadius(it) } }
    }
    // And how much corner cutting the letters in between survive.
    item {
        val valueFormat = stringResource(R.string.typing_value_multiplier_suffix)
        SliderSetting(
            R.string.typing_glide_near_radius_title,
            subtitle = stringResource(R.string.typing_glide_near_radius_subtitle),
            value = settings.watch { it.gesture.nearRadius },
            range = GlideRadiusRange,
            display = { valueFormat.format("%.1f".format(it)) },
            info = stringResource(R.string.typing_glide_near_radius_info),
            default = SettingsDefaults.gesture.nearRadius,
        ) { scope.launch { repository.setGestureNearRadius(it) } }
    }
}

/**
 * Which languages glide with radii of their own (#1136), under the three
 * global ones they replace. The values are set on each language's page, so
 * this only says where: one row naming them, which opens Languages, and one
 * row per language with the radii it decodes with, which opens its page.
 */
private fun SettingsGroupScope.glideLanguageRadiusRows(
    settings: LiveSettings,
    languageIds: List<String>,
    onNavigate: (String) -> Unit,
) {
    item {
        val none = stringResource(R.string.typing_glide_language_radii_none)
        NavRow(
            R.string.typing_glide_language_radii_title,
            subtitle = stringResource(R.string.typing_glide_language_radii_subtitle),
            // The languages themselves are the rows below.
            value = if (languageIds.isEmpty()) none else null,
            route = "languages",
        ) { onNavigate("languages") }
    }
    for (id in languageIds) {
        item(key = "glide_radii_$id") {
            val valueFormat = stringResource(R.string.typing_value_multiplier_suffix)
            val radii = settings.watch { it.gesture.glideTolerancesFor(id) }
            fun shown(radius: Float?) = valueFormat.format("%.1f".format(radius ?: 0f))
            NavRow(
                title = LanguageRegistry.byId(id).displayName,
                subtitle = stringResource(
                    R.string.typing_glide_language_radii_values,
                    shown(radii.startRadius),
                    shown(radii.endRadius),
                    shown(radii.nearRadius),
                ),
                route = "language/$id",
                onClick = { onNavigate("language/$id") },
            )
        }
    }
}

/**
 * The three marks a stroke can carry for a doubled letter, and what each one
 * has to look like before the decoder reads it (#270).
 *
 * A glide draws "good" and "god" identically, so shape has nothing to say and
 * only an intent mark can: a pause on the key, a circle on it, or a rub back
 * and forth over it. How readily each registers is a property of the hand, not
 * of the layout, which is why they are worth moving at all. The pause is
 * always on and has one number; the other two are readings that can be
 * switched off, and their sliders are hidden while they are.
 *
 * Out of line beside [glideRadiusRows] for the same reason: the screen body is
 * past its length budget. Every range is shared with the setter that stores it,
 * so a value the slider reaches is always one that is kept (#241).
 */
private fun SettingsGroupScope.glideIntentRows(
    settings: LiveSettings,
    loopDouble: Boolean,
    wiggleDouble: Boolean,
    repository: SettingsRepository,
    scope: CoroutineScope,
) {
    // The pause. No switch: a pause is also read as evidence against the words
    // that have no letter where the finger stopped, so it is never off.
    item {
        val valueFormat = stringResource(R.string.typing_value_multiplier_suffix)
        SliderSetting(
            R.string.typing_glide_dwell_title,
            subtitle = stringResource(R.string.typing_glide_dwell_subtitle),
            value = settings.watch { it.gesture.dwellFull },
            range = GlideDwellFullRange,
            display = { valueFormat.format("%.1f".format(it)) },
            info = stringResource(R.string.typing_glide_dwell_info),
            default = SettingsDefaults.gesture.dwellFull,
        ) { scope.launch { repository.setGestureDwellFull(it) } }
    }
    // And what a pause is worth once it is read (#1250): the row above only
    // says how long a stop has to be.
    item {
        val valueFormat = stringResource(R.string.typing_value_multiplier_suffix)
        SliderSetting(
            R.string.typing_glide_pause_strength_title,
            subtitle = stringResource(R.string.typing_glide_pause_strength_subtitle),
            value = settings.watch { it.gesture.pauseStrength },
            range = GlidePauseStrengthRange,
            display = { valueFormat.format("%.1f".format(it)) },
            info = stringResource(R.string.typing_glide_pause_strength_info),
            default = SettingsDefaults.gesture.pauseStrength,
        ) { scope.launch { repository.setGesturePauseStrength(it) } }
    }
    // How much the sentence counts against the stroke (#1250): at 0 the
    // stroke alone decides, the "gesture is king" a careful hand asked for.
    item {
        val valueFormat = stringResource(R.string.typing_value_multiplier_suffix)
        SliderSetting(
            R.string.typing_glide_sentence_weight_title,
            subtitle = stringResource(R.string.typing_glide_sentence_weight_subtitle),
            value = settings.watch { it.gesture.sentenceWeight },
            range = GlideSentenceWeightRange,
            display = { valueFormat.format("%.1f".format(it)) },
            info = stringResource(R.string.typing_glide_sentence_weight_info),
            default = SettingsDefaults.gesture.sentenceWeight,
        ) { scope.launch { repository.setGestureSentenceWeight(it) } }
    }
    // The circle, and the three things that decide whether a curl is one.
    item {
        ToggleSetting(
            R.string.typing_glide_loop_title,
            stringResource(R.string.typing_glide_loop_subtitle),
            loopDouble,
            info = stringResource(R.string.typing_glide_loop_info),
            default = SettingsDefaults.gesture.loopDouble,
        ) { scope.launch { repository.setGestureLoopDouble(it) } }
    }
    item(visible = loopDouble) {
        val valueFormat = stringResource(R.string.typing_value_multiplier_suffix)
        SliderSetting(
            R.string.typing_glide_loop_arc_title,
            subtitle = stringResource(R.string.typing_glide_loop_arc_subtitle),
            value = settings.watch { it.gesture.loopMinArc },
            range = GlideLoopMinArcRange,
            display = { valueFormat.format("%.1f".format(it)) },
            info = stringResource(R.string.typing_glide_loop_arc_info),
            default = SettingsDefaults.gesture.loopMinArc,
        ) { scope.launch { repository.setGestureLoopMinArc(it) } }
    }
    item(visible = loopDouble) {
        val valueFormat = stringResource(R.string.typing_value_multiplier_suffix)
        SliderSetting(
            R.string.typing_glide_loop_extent_title,
            subtitle = stringResource(R.string.typing_glide_loop_extent_subtitle),
            value = settings.watch { it.gesture.loopExtent },
            range = GlideLoopExtentRange,
            display = { valueFormat.format("%.1f".format(it)) },
            info = stringResource(R.string.typing_glide_loop_extent_info),
            default = SettingsDefaults.gesture.loopExtent,
        ) { scope.launch { repository.setGestureLoopExtent(it) } }
    }
    item(visible = loopDouble) {
        val valueFormat = stringResource(R.string.typing_value_multiplier_suffix)
        SliderSetting(
            R.string.typing_glide_loop_radius_title,
            subtitle = stringResource(R.string.typing_glide_loop_radius_subtitle),
            value = settings.watch { it.gesture.loopRadius },
            range = GlideLoopRadiusRange,
            display = { valueFormat.format("%.2f".format(it)) },
            info = stringResource(R.string.typing_glide_loop_radius_info),
            default = SettingsDefaults.gesture.loopRadius,
        ) { scope.launch { repository.setGestureLoopRadius(it) } }
    }
    item(visible = loopDouble) {
        val valueFormat = stringResource(R.string.typing_value_multiplier_suffix)
        SliderSetting(
            R.string.typing_glide_loop_strength_title,
            subtitle = stringResource(R.string.typing_glide_loop_strength_subtitle),
            value = settings.watch { it.gesture.loopStrength },
            range = GlideLoopStrengthRange,
            display = { valueFormat.format("%.1f".format(it)) },
            info = stringResource(R.string.typing_glide_loop_strength_info),
            default = SettingsDefaults.gesture.loopStrength,
        ) { scope.launch { repository.setGestureLoopStrength(it) } }
    }
    // The rub, which ships off: at the sloppy end of a stroke a slow pivot
    // with tremor on it looks the same.
    item {
        ToggleSetting(
            R.string.typing_glide_wiggle_title,
            stringResource(R.string.typing_glide_wiggle_subtitle),
            wiggleDouble,
            info = stringResource(R.string.typing_glide_wiggle_info),
            default = SettingsDefaults.gesture.wiggleDouble,
        ) { scope.launch { repository.setGestureWiggleDouble(it) } }
    }
    item(visible = wiggleDouble) {
        val percentFormat = stringResource(R.string.typing_value_percent)
        SliderSetting(
            R.string.typing_glide_wiggle_strength_title,
            subtitle = stringResource(R.string.typing_glide_wiggle_strength_subtitle),
            value = settings.watch { it.gesture.wiggleWeight },
            range = GlideWiggleWeightRange,
            display = { percentFormat.format((it * 100).roundToInt()) },
            info = stringResource(R.string.typing_glide_wiggle_strength_info),
            default = SettingsDefaults.gesture.wiggleWeight,
        ) { scope.launch { repository.setGestureWiggleWeight(it) } }
    }
    item(visible = wiggleDouble) {
        val valueFormat = stringResource(R.string.typing_value_multiplier_suffix)
        SliderSetting(
            R.string.typing_glide_wiggle_extent_title,
            subtitle = stringResource(R.string.typing_glide_wiggle_extent_subtitle),
            value = settings.watch { it.gesture.wiggleExtent },
            range = GlideWiggleExtentRange,
            display = { valueFormat.format("%.2f".format(it)) },
            info = stringResource(R.string.typing_glide_wiggle_extent_info),
            default = SettingsDefaults.gesture.wiggleExtent,
        ) { scope.launch { repository.setGestureWiggleExtent(it) } }
    }
}

/** Two lines per source: its name and what it knows. */
