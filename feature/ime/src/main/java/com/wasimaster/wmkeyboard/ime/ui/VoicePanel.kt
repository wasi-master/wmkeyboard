package com.wasimaster.wmkeyboard.ime.ui

import com.wasimaster.wmkeyboard.core.prediction.PunctuationModel
import com.wasimaster.wmkeyboard.core.ui.pluralStringResource
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.ime.SmartPunctuation
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.PressGestureScope
import androidx.compose.foundation.gestures.detectTapGestures
import com.wasimaster.wmkeyboard.core.settings.BackspaceSwipeUnit
import com.wasimaster.wmkeyboard.core.settings.TextEditAction
import androidx.compose.ui.composed
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import com.wasimaster.wmkeyboard.core.icons.symbols.automirrored.outlined.Backspace
import com.wasimaster.wmkeyboard.core.icons.symbols.automirrored.outlined.Undo
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Check
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Close
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Cloud
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.KeyboardDoubleArrowDown
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.FileDownload
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Keyboard
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Mic
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Settings
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.SpaceBar
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Translate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.wasimaster.wmkeyboard.common.R as CommonR
import com.wasimaster.wmkeyboard.core.script.LanguageRegistry
import com.wasimaster.wmkeyboard.core.theme.FrostSurface
import com.wasimaster.wmkeyboard.ime.CaptureVoiceAction
import com.wasimaster.wmkeyboard.ime.EnterAction
import com.wasimaster.wmkeyboard.ime.FocusRegion
import com.wasimaster.wmkeyboard.ime.KeyboardUiState
import com.wasimaster.wmkeyboard.ime.PanelMode
import com.wasimaster.wmkeyboard.core.settings.VoiceBarSettings
import com.wasimaster.wmkeyboard.core.settings.dictationLanguages
import com.wasimaster.wmkeyboard.ime.R
import com.wasimaster.wmkeyboard.ime.VoiceBarAction
import com.wasimaster.wmkeyboard.ime.VoiceModelState
import com.wasimaster.wmkeyboard.ime.VoiceStatus
import com.wasimaster.wmkeyboard.ime.VoiceUi
import com.wasimaster.wmkeyboard.ime.clipBased
import com.wasimaster.wmkeyboard.ime.undoReady
import com.wasimaster.wmkeyboard.core.layout.Key
import com.wasimaster.wmkeyboard.core.layout.KeyAction
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * What every surface says while the words are on their way with the mic shut:
 * a clip being transcribed, or a phrase with the AI tool being tidied (#499).
 */
internal fun VoiceUi.transcribingLabelRes(): Int =
    if (tidying) R.string.ime_voice_status_tidying else R.string.ime_voice_status_transcribing

/**
 * The punctuation column beside the panel's action rail (#758): the marks a
 * dictation most often needs put in by hand, the keys being out of sight.
 * In the keyboard language's own writing (#1321): `。，？！` for Chinese,
 * `。、？！` for Japanese, a danda for Hindi and Bengali, the reversed comma
 * and question mark for Arabic-script languages, the same marks the smart
 * punctuation key shows. Spanish and Asturian open a question and an
 * exclamation too, so they get `¿` and `¡` beside them (#1909).
 *
 * Marks the user listed in [VoiceBarSettings.panelMarks] stand in for all of
 * these, whatever the language.
 */
internal fun voicePanelMarks(state: KeyboardUiState): List<String> {
    val own = state.settings.voiceBar.panelMarks
        .split(' ', '\t', '\n')
        .filter { it.isNotEmpty() }
        .take(VoiceBarSettings.PANEL_MARKS_MAX)
    if (own.isNotEmpty()) return own
    when (state.language.id.substringBefore('_').substringBefore('-')) {
        "zh", "yue" -> return listOf("。", "，", "？", "！")
        "ja" -> return listOf("。", "、", "？", "！")
        "es", "ast" -> return listOf(".", ",", "¿", "?", "¡", "!")
    }
    return listOf(
        PunctuationModel.PERIOD, PunctuationModel.COMMA, PunctuationModel.QUESTION, PunctuationModel.EXCLAIM,
    ).map { SmartPunctuation.glyph(it, state.script) }
}

/**
 * Voice input panel: a large mic button with a level-driven pulse ring and
 * the utterance in progress underneath (the same text is live in the editor
 * as composing text), plus the handwriting panel's action rail. The service
 * owns the recognizer; the panel only renders [KeyboardUiState.voice] and
 * reports taps.
 */
@Composable
internal fun VoicePanel(
    state: KeyboardUiState,
    onToggle: () -> Unit,
    onUndo: () -> Unit,
    onRequestPermission: () -> Unit,
    onDownloadModel: () -> Unit,
    onToggleTranslate: () -> Unit,
    onOpenVoiceSettings: () -> Unit,
    onUseSystemEngine: () -> Unit,
    onRailKey: (VoiceBarAction) -> Unit,
    onClose: () -> Unit,
) {
    val kb = LocalKbTheme.current
    val height = keyRowsHeight(state)
    val voice = state.voice
    val feedback = LocalKeyPressFeedback.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasPermission by remember { mutableStateOf(hasMicPermission(context)) }
    // The permission dialog lives in a trampoline activity; re-check when
    // the keyboard comes back to the foreground afterwards.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) hasPermission = hasMicPermission(context)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // The ring's ACTIONS list, in draw order: the mic (or the permission
    // button), then the conditional Undo and language chips. The side rail
    // stays out — its four keys are ones a physical keyboard already sends.
    // Enter on the mic is the tap semantic (toggle), never hold-to-talk.
    // The languages dictation listens for (#416). The chip is there whenever
    // there is a choice to make: two keyboard languages, or a choice already
    // made that the user may want to undo.
    val chosenLanguages = state.settings.whisper.languages
    val enabledLanguageIds = state.settings.enabledLanguages.map { it.id }
    val languageChipVisible = enabledLanguageIds.size > 1 || chosenLanguages.isNotEmpty()
    var languageMenuOpen by remember { mutableStateOf(false) }
    val undoVisible = voice.undoReady() && hasPermission && !state.secureField
    val micUsable = !state.secureField && voice.status != VoiceStatus.UNAVAILABLE
    val collapseVisible = !state.secureField
    // The microphone switch (#581): there whenever there is a microphone to
    // switch to, or a pick already made that the user may want to undo.
    val micChipVisible = micUsable && hasPermission && state.voiceMicSwitchVisible()
    // The engine chip, only with "Change engine from the voice tool" on.
    val engineChipVisible = micUsable && hasPermission && state.voiceEngineChipVisible()
    // ...drawn as one pill per engine instead, with that setting on too (#1477).
    val enginePills = state.settings.voiceBar.enginePills
    var engineMenuOpen by remember { mutableStateOf(false) }
    // Whisper's translate-to-English switch (#1477): a small round button
    // under the language chip, out of the way of the engine chip and the
    // status line it used to sit between.
    val translateVisible = micUsable && hasPermission && voice.clipBased && voice.whisper &&
        !voice.whisperNeedsModel && !voice.serverNeedsSetup
    fun collapseToBar() = onRailKey(
        VoiceBarAction.SwitchSurface(VoiceBarSettings.MODE_BAR),
    )
    val ringEntries: List<() -> Unit> = buildList {
        if (micUsable) {
            if (hasPermission) add(onToggle) else add(onRequestPermission)
        }
        if (undoVisible) add { feedback(); onUndo() }
        if (languageChipVisible) add { feedback(); languageMenuOpen = true }
        if (collapseVisible) add { feedback(); collapseToBar() }
        if (micChipVisible) add { feedback(); onRailKey(VoiceBarAction.CycleMic) }
        if (engineChipVisible) {
            if (enginePills) {
                // The pills have no list to open: the press moves to the next one (#1477).
                add {
                    voice.nextEngineKey()?.let { key ->
                        feedback()
                        onRailKey(VoiceBarAction.PickEngine(voice.engineLanguage, key))
                    }
                }
            } else {
                add { feedback(); engineMenuOpen = true }
            }
        }
    }
    PanelFocusTarget(
        panel = PanelMode.VOICE,
        region = FocusRegion.ACTIONS,
        count = ringEntries.size,
        columns = ringEntries.size.coerceAtLeast(1),
    ) { index -> ringEntries.getOrNull(index)?.invoke() }
    val focusedAction = state.focusedIndex(FocusRegion.ACTIONS)
    val undoRingIndex = if (micUsable) 1 else 0
    val languageRingIndex = undoRingIndex + (if (undoVisible) 1 else 0)
    val collapseRingIndex = languageRingIndex + (if (languageChipVisible) 1 else 0)
    val micRingIndex = collapseRingIndex + (if (collapseVisible) 1 else 0)
    val engineRingIndex = micRingIndex + (if (micChipVisible) 1 else 0)

    // While the mic is open, this whole side of the panel is the stop button,
    // not only the 64dp circle in the middle of it (#283). The stop press is
    // made mid-sentence without looking, and a clip engine types nothing until
    // it is made. The chips and the mic take their own presses first, so this
    // only ever hears the ones that missed. pointerInput, not clickable:
    // TalkBack and the focus ring already have the mic, and a second node that
    // does the same thing is noise. The tint says where the button now ends.
    val listening = voice.status == VoiceStatus.LISTENING
    val stopAnywhere by rememberUpdatedState(listening)
    val stop by rememberUpdatedState(onToggle)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .padding(horizontal = 4.dp, vertical = 4.dp),
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .padding(2.dp)
                .then(
                    if (listening) {
                        Modifier.background(kb.accent.copy(alpha = 0.08f), kb.keyShape())
                    } else {
                        Modifier
                    },
                )
                .pointerInput(Unit) { detectTapGestures(onTap = { if (stopAnywhere) stop() }) },
        ) {
            when {
                state.secureField -> VoiceNotice(
                    stringResource(R.string.ime_voice_secure_field_notice),
                )
                !hasPermission -> Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        stringResource(R.string.ime_voice_permission_body),
                        color = kb.secondaryText,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 24.dp),
                    )
                    Spacer(Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .clip(kb.chipShape())
                            .frostGlass(kb, kb.chipShape(), FrostSurface.CHIPS)
                            .background(kb.chipActive)
                            .chipBorder(kb, kb.chipShape())
                            .focusRing(focusedAction == 0, kb.chipShape())
                            .pointerInput(Unit) { detectTapGestures { onRequestPermission() } }
                            .padding(horizontal = 20.dp, vertical = 10.dp),
                    ) {
                        Text(
                            stringResource(R.string.ime_voice_permission_action),
                            color = kb.chipActiveText,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
                // No recognition service on the phone (no Google services, a
                // Huawei): the system engine cannot run, and the way out is an
                // engine that runs on the keyboard itself, one tap away.
                voice.status == VoiceStatus.UNAVAILABLE -> Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        stringResource(R.string.ime_voice_unavailable_notice),
                        color = kb.secondaryText,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 24.dp),
                    )
                    Spacer(Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .clip(kb.chipShape())
                            .frostGlass(kb, kb.chipShape(), FrostSurface.CHIPS)
                            .background(kb.chipActive)
                            .chipBorder(kb, kb.chipShape())
                            .focusRing(focusedAction == 0, kb.chipShape())
                            .pointerInput(Unit) { detectTapGestures { onOpenVoiceSettings() } }
                            .padding(horizontal = 20.dp, vertical = 10.dp),
                    ) {
                        Text(
                            stringResource(R.string.ime_voice_unavailable_action),
                            color = kb.chipActiveText,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
                else -> MicContent(
                    state = state,
                    onToggle = onToggle,
                    onDownloadModel = onDownloadModel,
                    onOpenVoiceSettings = onOpenVoiceSettings,
                    onUseSystemEngine = onUseSystemEngine,
                    onLastResort = { onRailKey(VoiceBarAction.LastResort) },
                    onHoldMic = { down -> onRailKey(VoiceBarAction.HoldMic(down)) },
                    micFocused = focusedAction == 0,
                )
            }

            // Collapse to the bar: keep dictating in the small pill instead
            // of this panel — and make that the voice tool's new default,
            // which is the point: this one setting switches inline.
            if (collapseVisible) {
                Icon(
                    Icons.Outlined.KeyboardDoubleArrowDown,
                    contentDescription = stringResource(R.string.ime_voice_collapse_desc),
                    tint = kb.toolbarIcon,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .clip(RoundedCornerShape(kb.toolRadiusDp.dp))
                        .focusRing(
                            focusedAction == collapseRingIndex,
                            RoundedCornerShape(kb.toolRadiusDp.dp),
                        )
                        .clickable {
                            feedback()
                            collapseToBar()
                        }
                        .padding(6.dp)
                        .size(20.dp),
                )
            }

            // Language chip (#416): the language dictation listens for, or
            // the languages when it listens for several. A tap opens the
            // choice: follow the keyboard, one language whatever the layout,
            // or all the keyboard's languages at once.
            if (languageChipVisible) {
                val heardLanguages = state.settings.whisper.dictationLanguages(state.language.id)
                val pickDescription = stringResource(R.string.ime_voice_language_menu_title)
                Box(modifier = Modifier.align(Alignment.TopStart)) {
                    Text(
                        text = voiceLanguagesLabel(heardLanguages),
                        color = if (chosenLanguages.isEmpty()) kb.secondaryText else kb.toolbarIcon,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        modifier = Modifier
                            .padding(4.dp)
                            .clip(RoundedCornerShape(kb.toolRadiusDp.dp))
                            .frostGlass(kb, RoundedCornerShape(kb.toolRadiusDp.dp), FrostSurface.CHIPS)
                            .background(kb.chip)
                            .focusRing(
                                focusedAction == languageRingIndex,
                                RoundedCornerShape(kb.toolRadiusDp.dp),
                            )
                            .clickable(onClickLabel = pickDescription) {
                                feedback()
                                languageMenuOpen = true
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                    if (languageMenuOpen) {
                        StripMenuScrim(onDismiss = { languageMenuOpen = false })
                        VoiceLanguageMenu(
                            chosen = chosenLanguages,
                            enabled = enabledLanguageIds,
                            onDismiss = { languageMenuOpen = false },
                            onPick = { ids ->
                                languageMenuOpen = false
                                onRailKey(VoiceBarAction.PickLanguages(ids))
                            },
                            onMore = {
                                languageMenuOpen = false
                                feedback()
                                onOpenVoiceSettings()
                            },
                        )
                    }
                }
            }

            // Which microphone dictation listens through (#581), in FUTO's
            // place for it: a switch in the bottom right corner, and a toast
            // over the bottom edge saying "Using Bluetooth mic (X7)" when a
            // session starts on a microphone the panel has not named yet.
            if (micChipVisible) {
                VoiceMicSwitch(
                    state = state,
                    onCycle = { onRailKey(VoiceBarAction.CycleMic) },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp)
                        .focusRing(micRingIndex == focusedAction, RoundedCornerShape(kb.toolRadiusDp.dp)),
                )
            }
            // Which engine the language being dictated uses, bottom left,
            // opposite the microphone switch.
            if (engineChipVisible && enginePills) {
                VoiceEnginePills(
                    state = state,
                    focused = focusedAction == engineRingIndex,
                    onAction = onRailKey,
                    // Clear of the microphone switch in the other corner.
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(end = if (micChipVisible) 48.dp else 0.dp),
                )
            } else if (engineChipVisible) {
                VoiceEngineChip(
                    state = state,
                    focused = focusedAction == engineRingIndex,
                    onAction = onRailKey,
                    onOpenSettings = onOpenVoiceSettings,
                    menuOpen = engineMenuOpen,
                    onMenuOpen = { engineMenuOpen = it },
                    modifier = Modifier.align(Alignment.BottomStart),
                )
            }
            if (translateVisible) {
                VoiceTranslateButton(
                    on = state.settings.whisper.translate,
                    onToggle = onToggleTranslate,
                    // Under the language chip when there is one, in its corner when not.
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(top = if (languageChipVisible) 40.dp else 0.dp),
                )
            }
            val micNotice = rememberVoiceMicNotice(state)
            val noticeAlpha by animateFloatAsState(
                targetValue = if (micNotice != null) 0.92f else 0f,
                animationSpec = if (kb.reduceMotion) snap() else tween(200),
                label = "voiceMicNotice",
            )
            // Kept composed through the fade-out with the last text it showed.
            var lastNotice by remember { mutableStateOf("") }
            if (micNotice != null) lastNotice = micNotice
            if (noticeAlpha > 0f) {
                Text(
                    lastNotice,
                    color = kb.toolbarIcon,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 8.dp, start = 48.dp, end = 48.dp)
                        .graphicsLayer { alpha = noticeAlpha }
                        .clip(CircleShape)
                        .frostGlass(kb, CircleShape, FrostSurface.CHIPS)
                        .background(kb.chip)
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }

            // Undo the last dictated utterance (whole, in one tap): a small
            // round button under the collapse arrow (#1477). It used to be a
            // labelled chip in the bottom left corner, where it sat on top of
            // the engine chip and pills and took the presses meant for them.
            if (undoVisible) {
                val undoShape = RoundedCornerShape(kb.toolRadiusDp.dp)
                IconHint(
                    stringResource(R.string.ime_voice_undo_action),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = if (collapseVisible) 40.dp else 0.dp),
                ) {
                    Icon(
                        Icons.AutoMirrored.Outlined.Undo,
                        contentDescription = stringResource(R.string.ime_voice_strip_undo_desc),
                        tint = kb.toolbarIcon,
                        modifier = Modifier
                            .padding(4.dp)
                            .clip(undoShape)
                            .frostGlass(kb, undoShape, FrostSurface.CHIPS)
                            .background(kb.chip)
                            .focusRing(focusedAction == undoRingIndex, undoShape)
                            .clickable {
                                feedback()
                                onUndo()
                            }
                            .padding(7.dp)
                            .size(18.dp),
                    )
                }
            }
        }

        // Punctuation by hand (#758): a mark typed here mid-phrase lands what
        // was heard so far, goes in after it, and the microphone listens on.
        Column(
            modifier = Modifier
                .width(48.dp)
                .fillMaxHeight(),
        ) {
            for (mark in voicePanelMarks(state)) {
                VoiceRailKey(
                    description = mark,
                    label = mark,
                    modifier = Modifier.weight(1f),
                ) {
                    feedback()
                    onRailKey(VoiceBarAction.RailKey(Key(mark)))
                }
            }
        }

        // Action rail, sized like a key column (same as handwriting).
        Column(
            modifier = Modifier
                .width(64.dp)
                .fillMaxHeight(),
        ) {
            // A sideways drag on ⌫ deletes as the keyboard's own ⌫ does, and one
            // on space moves the cursor (#925), so a misheard word is fixed
            // without leaving the panel.
            val deleteSwipe = LocalDeleteSwipe.current
            val byWord = state.settings.textEditing.backspaceSwipeUnit == BackspaceSwipeUnit.WORD
            val swipeOn = state.settings.backspaceSwipeDelete
            val currentFeedback = rememberUpdatedState(feedback)
            val currentRailKey = rememberUpdatedState(onRailKey)
            // Remembered: a new one on a recomposition mid-drag would restart
            // the gesture under the finger.
            val deleteDrag = remember(deleteSwipe, byWord, swipeOn) {
                if (swipeOn) railDeleteDrag(deleteSwipe, byWord) { currentFeedback.value() } else null
            }
            val spaceDrag = remember {
                RailDrag(stepDp = SPACE_DRAG_STEP_DP) { steps ->
                    val edit = if (steps < 0) TextEditAction.LEFT else TextEditAction.RIGHT
                    repeat(kotlin.math.abs(steps)) {
                        currentFeedback.value()
                        currentRailKey.value(VoiceBarAction.RailKey(Key("", action = KeyAction.Edit(edit))))
                    }
                }
            }
            VoiceRailKey(
                description = stringResource(CommonR.string.common_delete),
                icon = Icons.AutoMirrored.Outlined.Backspace,
                repeatable = true,
                modifier = Modifier.weight(1f),
                drag = deleteDrag,
            ) {
                feedback()
                onRailKey(VoiceBarAction.RailKey(Key("⌫", action = KeyAction.Delete)))
            }
            VoiceRailKey(
                description = stringResource(R.string.ime_rail_space_desc),
                icon = Icons.Outlined.SpaceBar,
                modifier = Modifier.weight(1f),
                drag = spaceDrag,
            ) {
                feedback()
                onRailKey(VoiceBarAction.RailKey(Key(" ", action = KeyAction.Space)))
            }
            // Same icon the enter key on the key rows would show for this
            // field — a search box gets a magnifier here too, so the rail is
            // not quietly promising a newline it will not insert.
            VoiceRailKey(
                description = enterActionName(state),
                icon = enterActionIcon(state.enterAction),
                label = state.enterActionLabel?.takeIf { state.enterAction == EnterAction.CUSTOM },
                modifier = Modifier.weight(1f),
            ) {
                feedback()
                onRailKey(VoiceBarAction.RailKey(Key("⏎", action = KeyAction.Enter)))
            }
            VoiceRailKey(
                description = stringResource(R.string.ime_rail_back_desc),
                icon = Icons.Outlined.Keyboard,
                modifier = Modifier.weight(1f),
            ) {
                feedback()
                onClose()
            }
        }
    }
}

/**
 * Whisper's translate-to-English switch as a small round button (#1477), the
 * size of the collapse arrow across the panel: filled while dictation comes
 * out in English. It used to be a wide pill under the status line, where it
 * ran into the engine chip in the corner below it.
 */
@Composable
private fun VoiceTranslateButton(on: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val kb = LocalKbTheme.current
    val feedback = LocalKeyPressFeedback.current
    val shape = RoundedCornerShape(kb.toolRadiusDp.dp)
    Icon(
        Icons.Outlined.Translate,
        contentDescription = stringResource(
            if (on) R.string.ime_voice_translate_on_label else R.string.ime_voice_translate_label,
        ),
        tint = if (on) kb.chipActiveText else kb.toolbarIcon,
        modifier = modifier
            .padding(4.dp)
            .clip(shape)
            .frostGlass(kb, shape, FrostSurface.CHIPS)
            .background(if (on) kb.chipActive else kb.chip)
            .semantics { selected = on }
            .clickable {
                feedback()
                onToggle()
            }
            .padding(7.dp)
            .size(18.dp),
    )
}

/**
 * A press on a microphone whose hold has an engine of its own
 * ([VoiceBarSettings.holdEngine], #1812). Nothing starts on the way down,
 * since only the lift or the wait says which engine it is for: a lift before
 * [holdMs] is a tap, and past it [onHold] is told of the hold and then of the
 * finger going up. While dictation runs, the press ends it, as ever.
 */
internal suspend fun PressGestureScope.heldMicPress(
    status: () -> VoiceStatus,
    holdMs: Int,
    onTap: () -> Unit,
    onHold: (Boolean) -> Unit,
) {
    when (status()) {
        VoiceStatus.FINISHING, VoiceStatus.TRANSCRIBING -> return
        VoiceStatus.LISTENING -> {
            tryAwaitRelease()
            onTap()
            return
        }
        else -> Unit
    }
    when (withTimeoutOrNull(holdMs.toLong()) { tryAwaitRelease() }) {
        true -> onTap()
        // Slid off the button before the hold counted.
        false -> Unit
        null -> {
            onHold(true)
            try {
                tryAwaitRelease()
            } finally {
                // However the press ends, the microphone it opened shuts.
                onHold(false)
            }
        }
    }
}

/**
 * The small microphones of the compact and collapsed bars: a plain tap, and
 * with an engine picked for a hold, [heldMicPress]. [onTap] and [onHold] as
 * there; [enabled] off while the words are on their way.
 */
internal fun Modifier.voiceMicPress(
    state: KeyboardUiState,
    enabled: Boolean,
    onTap: () -> Unit,
    onHold: (Boolean) -> Unit,
): Modifier = if (state.settings.voiceBar.holdEngine.isEmpty()) {
    clickable(enabled = enabled) { onTap() }
} else {
    composed {
        val status by rememberUpdatedState(state.voice.status)
        val holdMs by rememberUpdatedState(state.settings.voiceBar.holdToTalkMs)
        val tap by rememberUpdatedState(onTap)
        val hold by rememberUpdatedState(onHold)
        Modifier
            .pointerInput(Unit) {
                detectTapGestures(onPress = { heldMicPress({ status }, holdMs, { tap() }, { hold(it) }) })
            }
            .semantics {
                onClick {
                    tap()
                    true
                }
            }
    }
}

/**
 * The ring behind a microphone while it is open, breathing with the level:
 * [growth] says how far past its own [size] a level takes it. It is always
 * composed and draws only while [listening], so its spring starts from nothing
 * each time. The level and the spring are read here and in the draw, so the
 * button in front of the ring is not composed again for either.
 *
 * Reduce motion parks it at [still] rather than snapping to the level: the
 * target is live mic amplitude, so a snap spec would restate it several times
 * a second and strobe the ring, more motion than the spring it replaced, not
 * less. Held static it still marks that the mic is open, which is its real job.
 */
@Composable
internal fun VoiceRing(
    voice: VoiceUi,
    listening: Boolean,
    size: Dp,
    color: Color,
    still: Float,
    label: String,
    stiffness: Float = 220f,
    growth: (Float) -> Float,
) {
    val reduceMotion = LocalKbTheme.current.reduceMotion
    val level by rememberLiveVoiceLevel(voice)
    val scale = animateFloatAsState(
        targetValue = when {
            !listening -> 0f
            reduceMotion -> still
            else -> 1f + growth(level)
        },
        animationSpec = if (reduceMotion) snap() else spring(stiffness = stiffness),
        label = label,
    )
    if (listening) {
        Box(
            Modifier
                .size(size)
                .graphicsLayer {
                    scaleX = scale.value
                    scaleY = scale.value
                }
                .background(color, CircleShape),
        )
    }
}

/** The mic button with pulse ring, and the session status underneath. */
@Composable
private fun MicContent(
    state: KeyboardUiState,
    onToggle: () -> Unit,
    onDownloadModel: () -> Unit,
    onOpenVoiceSettings: () -> Unit,
    onUseSystemEngine: () -> Unit,
    onLastResort: () -> Unit,
    /** The microphone held down (true) and let go, with an engine of its own for that (#1812). */
    onHoldMic: (Boolean) -> Unit,
    micFocused: Boolean = false,
) {
    val kb = LocalKbTheme.current
    val voice = state.voice
    val listening = voice.status == VoiceStatus.LISTENING
    val finishing = voice.status == VoiceStatus.FINISHING
    // Whisper-only: recording captured, model turning it into text.
    val transcribing = voice.status == VoiceStatus.TRANSCRIBING
    val busy = finishing || transcribing
    // The waveform under the microphone in place of the ring (#1922).
    val wave = state.voiceWaveLook()

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(contentAlignment = Alignment.Center) {
            // The waveform takes the ring's place (#1922).
            VoiceRing(
                voice,
                listening = listening && !wave,
                size = 72.dp,
                color = kb.accent.copy(alpha = 0.25f),
                still = 1.15f,
                label = "voicePulse",
            ) { it * 0.45f }
            // Tap toggles; a long press is walkie-talkie — dictation runs
            // only while the finger stays down, releasing stops it.
            val currentStatus by rememberUpdatedState(voice.status)
            // Read through rememberUpdatedState too: the gesture lambda is
            // keyed on Unit and would otherwise hold the value from the
            // composition that started it.
            val holdToTalkMs by rememberUpdatedState(state.settings.voiceBar.holdToTalkMs)
            val holdsEngine by rememberUpdatedState(state.settings.voiceBar.holdEngine.isNotEmpty())
            val tapMic by rememberUpdatedState(onToggle)
            val holdMic by rememberUpdatedState(onHoldMic)
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    // Glass like the board's own keys, and only where those have faces.
                    .then(if (kb.keysHaveFaces) Modifier.frostGlass(kb, CircleShape, FrostSurface.MODIFIER_KEYS) else Modifier)
                    .background(if (listening) kb.toolCircleActive else kb.modifierKey)
                    .focusRing(micFocused, CircleShape)
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onPress = {
                                val pressed = currentStatus
                                if (holdsEngine) {
                                    heldMicPress({ currentStatus }, holdToTalkMs, { tapMic() }, { holdMic(it) })
                                } else if (pressed != VoiceStatus.FINISHING &&
                                    pressed != VoiceStatus.TRANSCRIBING
                                ) {
                                    val startedIdle = pressed != VoiceStatus.LISTENING
                                    if (startedIdle) onToggle()
                                    val downAt = System.currentTimeMillis()
                                    tryAwaitRelease()
                                    val held = System.currentTimeMillis() - downAt
                                    if (startedIdle) {
                                        if (held >= holdToTalkMs) onToggle()
                                    } else {
                                        onToggle()
                                    }
                                }
                            },
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (busy) {
                    CircularProgressIndicator(
                        color = kb.accent,
                        modifier = Modifier.size(26.dp),
                        strokeWidth = 3.dp,
                    )
                } else {
                    Icon(
                        Icons.Outlined.Mic,
                        contentDescription = if (listening) {
                            stringResource(R.string.ime_voice_stop_desc)
                        } else {
                            stringResource(R.string.ime_voice_start_desc)
                        },
                        modifier = Modifier.size(30.dp),
                        tint = if (listening) kb.toolCircleActiveIcon else kb.modifierKeyText,
                    )
                }
            }
        }
        if (wave) {
            // Its room is kept while the microphone is shut, so the status
            // line under it does not jump when listening starts.
            Spacer(Modifier.height(8.dp))
            VoiceWaveform(
                voice = voice,
                active = listening,
                bars = 21,
                modifier = Modifier
                    .height(24.dp)
                    .graphicsLayer { alpha = if (listening) 1f else 0f },
            )
            Spacer(Modifier.height(6.dp))
        } else {
            Spacer(Modifier.height(12.dp))
        }
        // Read outside the when: ifEmpty takes a plain lambda, not a composable one.
        val listeningLabel = stringResource(R.string.ime_voice_status_listening)
        val statusText = when {
            voice.status == VoiceStatus.MIC_BLOCKED ->
                stringResource(R.string.ime_voice_status_mic_blocked)
            voice.whisperNeedsModel -> stringResource(R.string.ime_voice_status_no_model)
            voice.serverNeedsSetup -> stringResource(R.string.ime_voice_status_no_server)
            // Whisper and the server give no live partials, so guide the user
            // to press when done.
            listening && voice.clipBased && voice.secondsLeft > 0 ->
                pluralStringResource(R.plurals.ime_voice_status_stops_in, voice.secondsLeft, voice.secondsLeft)
            // An offline engine that hears as it goes (#289) shows its words instead.
            listening && voice.clipBased && voice.partial.isEmpty() ->
                stringResource(R.string.ime_voice_status_listening_hint)
            listening -> voice.partial.ifEmpty { listeningLabel }
            // whisper.cpp's words as they decode (#440); the others say "Transcribing".
            transcribing -> voice.partial.ifEmpty { stringResource(voice.transcribingLabelRes()) }
            finishing -> "…"
            voice.status == VoiceStatus.ERROR ->
                voice.errorMessage ?: stringResource(R.string.ime_voice_status_error)
            else -> stringResource(R.string.ime_voice_status_idle)
        }
        if ((listening || transcribing) && voice.partial.isNotEmpty() && statusText == voice.partial) {
            VoiceHeardText(voice.partial)
        } else {
            Text(
                statusText,
                color = if ((listening || transcribing) && voice.partial.isNotEmpty()) {
                    kb.toolbarIcon
                } else {
                    kb.secondaryText
                },
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                // An error says what to do about it at its end, which two lines cut off.
                maxLines = if (voice.status == VoiceStatus.ERROR) VoiceErrorLines else VoiceHeardLines,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
        }
        // The recognizer would not start: another keyboard's voice typing or
        // the phone's voice window may still work.
        val lastResort = voice.lastResort
        if (voice.status == VoiceStatus.ERROR && lastResort != null) {
            Row(modifier = Modifier.padding(top = 8.dp)) {
                VoiceChipAction(
                    text = lastResort.label,
                    icon = Icons.Outlined.Mic,
                    onClick = onLastResort,
                )
            }
        } else if (voice.status == VoiceStatus.ERROR && !voice.clipBased && !voice.whisperNeedsModel && !voice.serverNeedsSetup) {
            // Nothing left to try from here: the engine is what can change.
            Row(modifier = Modifier.padding(top = 8.dp)) {
                VoiceChipAction(
                    text = stringResource(R.string.ime_voice_strip_settings_action),
                    icon = Icons.Outlined.Settings,
                    onClick = onOpenVoiceSettings,
                )
            }
        }

        // Offline Whisper chips: a prompt to download a model, or the
        // translate-to-English toggle. Whisper auto-detects language, so there
        // is no language chip — the choice is transcribe vs translate.
        // The server engine shares the first half: its own setup prompt, and no
        // system-recognizer model chip below.
        if (voice.clipBased || voice.whisperNeedsModel || voice.serverNeedsSetup) {
            if (voice.whisperNeedsModel || voice.serverNeedsSetup) {
                // Both ways out of a dead mic, side by side: fetch a model, or go
                // back to the recognizer that needs no download. Offering only the
                // download left anyone who did not want a 250 MB file with no way
                // to dictate at all.
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(top = 8.dp),
                ) {
                    VoiceChipAction(
                        text = if (voice.serverNeedsSetup) {
                            stringResource(R.string.ime_voice_server_setup_action)
                        } else {
                            stringResource(R.string.ime_voice_download_model_action)
                        },
                        icon = if (voice.serverNeedsSetup) Icons.Outlined.Settings else Icons.Outlined.FileDownload,
                        onClick = onOpenVoiceSettings,
                    )
                    VoiceChipAction(
                        text = stringResource(R.string.ime_voice_use_system_action),
                        icon = Icons.Outlined.Cloud,
                        onClick = onUseSystemEngine,
                    )
                }
            }
            // Whisper's translate switch is the panel's, under the language
            // chip ([VoiceTranslateButton], #1477), not a pill down here.
            return@Column
        }

        // Offline-model chip (API 33+): downloading the language's on-device
        // model makes dictation offline, faster, and beep-free.
        // Whatever language voice typing is actually set to, not a Bengali-or-else
        // guess: "Get English for offline voice typing" while the user speaks
        // Spanish is worse than saying nothing. An unrecognised tag stays generic.
        val modelLanguage = LanguageRegistry.byLocale(voice.languageTag)?.englishName
        when (voice.modelState) {
            VoiceModelState.DOWNLOADABLE -> Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .padding(top = 8.dp)
                    .clip(RoundedCornerShape(kb.toolRadiusDp.dp))
                    .frostGlass(kb, RoundedCornerShape(kb.toolRadiusDp.dp), FrostSurface.CHIPS)
                    .background(kb.chip)
                    .clickable { onDownloadModel() }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Icon(
                    Icons.Outlined.FileDownload,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = kb.secondaryText,
                )
                Text(
                    if (modelLanguage != null) {
                        stringResource(R.string.ime_voice_model_get_language_action, modelLanguage)
                    } else {
                        stringResource(R.string.ime_voice_model_get_action)
                    },
                    color = kb.secondaryText,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(start = 5.dp),
                )
            }
            VoiceModelState.DOWNLOADING -> {
                val progress = voice.modelProgress
                val downloadText = when {
                    modelLanguage != null && progress >= 0 -> stringResource(
                        R.string.ime_voice_model_downloading_language_progress,
                        modelLanguage,
                        progress,
                    )
                    modelLanguage != null ->
                        stringResource(R.string.ime_voice_model_downloading_language, modelLanguage)
                    progress >= 0 ->
                        stringResource(R.string.ime_voice_model_downloading_progress, progress)
                    else -> stringResource(R.string.ime_voice_model_downloading)
                }
                Text(
                    downloadText,
                    color = kb.secondaryText,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            else -> {}
        }
    }
}

/** How many lines the panel gives its status and the words heard. */
private const val VoiceHeardLines = 2

/** An error in the voice panel wraps to this many. */
private const val VoiceErrorLines = 4

/**
 * The words heard so far, under the panel's microphone: their last two lines,
 * so the line follows what is being said (#1611). An engine that decodes while
 * it listens hands over the whole dictation each time, and with no pause set
 * to end a phrase that is every sentence since the microphone opened. Cut off
 * at two lines the usual way, the line stopped at the first of them.
 *
 * Laid out in full and moved up by the lines above, rather than cut to a
 * count of characters as the bars' one line is ([voiceLineTail]): two centred
 * lines cut at the front would wrap differently with every word.
 */
@Composable
private fun VoiceHeardText(text: String) {
    // Filled while the text is measured, so it is never read stale below.
    val measured = remember { arrayOfNulls<TextLayoutResult>(1) }
    Text(
        voiceRecentWords(text),
        color = LocalKbTheme.current.toolbarIcon,
        fontSize = 13.sp,
        textAlign = TextAlign.Center,
        onTextLayout = { measured[0] = it },
        modifier = Modifier
            .padding(horizontal = 24.dp)
            .clipToBounds()
            .layout { measurable, constraints ->
                val words = measurable.measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity))
                val lines = measured[0]
                val above = if (lines != null && lines.lineCount > VoiceHeardLines) {
                    lines.getLineTop(lines.lineCount - VoiceHeardLines).toInt().coerceIn(0, words.height)
                } else {
                    0
                }
                layout(words.width, words.height - above) { words.place(0, -above) }
            },
    )
}

/**
 * [text] without its beginning once it is long, so laying out a dictation of
 * many minutes costs no more than a paragraph. About [step] characters or more
 * are kept, and the start only moves once every [step] of them, so the lines on
 * show do not wrap again with each new word.
 */
internal fun voiceRecentWords(text: String, step: Int = 400): String {
    val from = (text.length / step - 1) * step
    if (from <= 0) return text
    // Start on a word where one starts close by, rather than mid-word.
    val space = text.indexOf(' ', from)
    return text.substring(if (space in from until from + step / 4) space + 1 else from)
}

/**
 * The voice panel's language choice (#416), hung off its language chip in the
 * shape of the Voice tool's typing-mode menu: the choice in force is ticked.
 * [chosen] is the stored choice, empty while dictation follows the keyboard;
 * [enabled] the keyboard's languages, which are what the menu offers one tap
 * away. Any other choice, made on the Voice typing screen, is listed too so
 * it stays reachable, and the last entry opens that screen.
 */
@Composable
internal fun VoiceLanguageMenu(
    chosen: List<String>,
    enabled: List<String>,
    onDismiss: () -> Unit,
    onPick: (List<String>) -> Unit,
    onMore: () -> Unit,
) {
    val entries = buildList {
        add(emptyList<String>() to stringResource(R.string.ime_voice_language_follow))
        for (id in enabled) add(listOf(id) to LanguageRegistry.byId(id).displayName)
        if (enabled.size > 1) add(enabled to stringResource(R.string.ime_voice_language_all))
    }
    val shown = if (entries.none { it.first.toSet() == chosen.toSet() }) {
        entries + (chosen to chosen.joinToString(" + ") { LanguageRegistry.byId(it).displayName })
    } else {
        entries
    }
    DropdownMenu(
        expanded = true,
        onDismissRequest = onDismiss,
        properties = MenuPopupProperties,
    ) {
        Text(
            text = stringResource(R.string.ime_voice_language_menu_title),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
        for ((ids, label) in shown) {
            DropdownMenuItem(
                text = { Text(label) },
                leadingIcon = {
                    // Order does not make a different choice: the keyboard's
                    // language goes first whichever way the set was picked.
                    if (ids.toSet() == chosen.toSet()) {
                        Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    } else {
                        Box(Modifier.size(18.dp))
                    }
                },
                onClick = { onPick(ids) },
            )
        }
        DropdownMenuItem(
            text = { Text(stringResource(R.string.ime_voice_language_more)) },
            leadingIcon = { Icon(Icons.Outlined.Settings, contentDescription = null, modifier = Modifier.size(18.dp)) },
            onClick = onMore,
        )
    }
}

/**
 * The language chip's text: each language's short code, "EN" or "EN+BN", and
 * a count past two so the chip stays a chip.
 */
internal fun voiceLanguagesLabel(ids: List<String>): String {
    val codes = ids.map { LanguageRegistry.byId(it).localeTag.substringBefore('-').uppercase() }.distinct()
    return if (codes.size <= 2) codes.joinToString("+") else "${codes.first()}+${codes.size - 1}"
}

/** One tappable chip under the mic, with a leading icon. */
@Composable
private fun VoiceChipAction(text: String, icon: ImageVector, onClick: () -> Unit) {
    val kb = LocalKbTheme.current
    val feedback = LocalKeyPressFeedback.current
    val shape = kb.chipShape()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(shape)
            .frostGlass(kb, shape, FrostSurface.CHIPS)
            .background(kb.chip)
            .chipBorder(kb, shape)
            .clickable {
                feedback()
                onClick()
            }
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Icon(
            icon,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = kb.secondaryText,
        )
        Text(
            text,
            color = kb.secondaryText,
            fontSize = 12.sp,
            modifier = Modifier.padding(start = 5.dp),
        )
    }
}

/**
 * A long press on the mic switches to press-and-hold dictation.
 *
 * Only the shipped default now; the live value is
 * [VoiceBarSettings.holdToTalkMs], because this threshold decides which of
 * two quite different behaviours a press gets.
 */
@Suppress("unused")
private const val HOLD_TO_TALK_MS = 600L

/**
 * Compact dictation bar (Gboard style): replaces the suggestion strip while
 * active, so the keys stay visible for fixing recognition errors mid-flow.
 * Shown by [KeyboardUiState.voice].strip; the voice tool toggles it when
 * the compact-bar setting is on.
 *
 * From the start: the microphone, the status line, its one action, the
 * language chip, the engine chip or pills, undo, the microphone switch,
 * collapse and close. With the microphone on the right the whole row is
 * mirrored (#1922), so undo and collapse are at the far end from it rather
 * than beside it, where a press for the microphone could land on them.
 */
@Composable
internal fun VoiceStripBar(
    state: KeyboardUiState,
    onToggle: () -> Unit,
    onUndo: () -> Unit,
    onRequestPermission: () -> Unit,
    onOpenVoiceSettings: () -> Unit,
    /** Collapse to the bar in the keyboard's place — the strip's inline mode switch. */
    onCollapse: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    /** The microphone switch (#581). */
    onCycleMic: () -> Unit = {},
    /** The language chip's choice (#603), the panel's [VoiceBarAction.PickLanguages]. */
    onPickLanguages: (List<String>) -> Unit = {},
    /** The microphone held down (true) and let go, with an engine of its own for that (#1812). */
    onHoldMic: (Boolean) -> Unit = {},
    /** The engine chip's and the pills' pick (#1931), the panel's [VoiceBarAction.PickEngine]. */
    onAction: (VoiceBarAction) -> Unit = {},
) {
    val kb = LocalKbTheme.current
    val voice = state.voice
    val listening = voice.status == VoiceStatus.LISTENING
    val finishing = voice.status == VoiceStatus.FINISHING
    val transcribing = voice.status == VoiceStatus.TRANSCRIBING
    val feedback = LocalKeyPressFeedback.current
    // The microphone and the close button trade ends (#1623), so the button
    // that drops the dictation is never the one beside the microphone.
    val micAtEnd = voiceMicAtEnd(state)
    // No collapse and no close button (#1922).
    val slim = state.settings.voiceBar.stripSlim
    // Same as the panel, and more needed: the mic here is 30dp. While it is
    // open, everywhere on the bar that is not another button stops it (#283).
    // Only while it is open. An idle bar that opened the mic for any stray
    // touch on the way to the top row of keys would be a worse trade.
    val stopAnywhere by rememberUpdatedState(listening)
    val stop by rememberUpdatedState(onToggle)

    // Read outside the when: ifEmpty takes a plain lambda, not a composable one.
    val listeningLabel = stringResource(R.string.ime_voice_status_listening)
    // No room for the panel's toast on one line: the line itself says
    // which microphone is in use (#581), until the first words arrive.
    val micNotice = rememberVoiceMicNotice(state)
    val statusText = when {
        state.secureField -> stringResource(R.string.ime_voice_strip_secure_field)
        voice.status == VoiceStatus.NEED_PERMISSION ->
            stringResource(R.string.ime_voice_strip_permission)
        voice.status == VoiceStatus.UNAVAILABLE ->
            stringResource(R.string.ime_voice_strip_unavailable)
        voice.status == VoiceStatus.MIC_BLOCKED ->
            stringResource(R.string.ime_voice_strip_mic_blocked)
        voice.whisperNeedsModel -> stringResource(R.string.ime_voice_strip_no_model)
        voice.serverNeedsSetup -> stringResource(R.string.ime_voice_strip_no_server)
        micNotice != null && voice.partial.isEmpty() && voice.status != VoiceStatus.ERROR -> micNotice
        listening && voice.clipBased && voice.secondsLeft > 0 ->
            pluralStringResource(R.plurals.ime_voice_status_stops_in, voice.secondsLeft, voice.secondsLeft)
        listening && voice.clipBased && voice.partial.isEmpty() ->
            stringResource(R.string.ime_voice_strip_listening_hint)
        listening -> voiceLineTail(voice.partial).ifEmpty { listeningLabel }
        transcribing -> voiceLineTail(voice.partial).ifEmpty { stringResource(voice.transcribingLabelRes()) }
        finishing -> "…"
        voice.status == VoiceStatus.ERROR ->
            voice.errorMessage ?: stringResource(R.string.ime_voice_status_error)
        else -> stringResource(R.string.ime_voice_strip_idle)
    }
    // One action, whichever the bar's single line is asking for: grant the
    // microphone, or open the settings that hold both the model downloads and
    // the engine choice. The bar has room for one line, so unlike the panel it
    // sends people to that screen rather than offering both remedies itself.
    val action = when {
        voice.status == VoiceStatus.NEED_PERMISSION ->
            stringResource(R.string.ime_voice_strip_allow_action) to onRequestPermission
        voice.whisperNeedsModel || voice.serverNeedsSetup ->
            stringResource(R.string.ime_voice_strip_settings_action) to onOpenVoiceSettings
        else -> null
    }
    // The panel's language chip (#603), opt-in: same rule for when there
    // is a choice to make, same menu.
    val chosenLanguages = state.settings.whisper.languages
    val enabledLanguageIds = state.settings.enabledLanguages.map { it.id }
    val languageChipShown = state.settings.voiceBar.stripLanguageChip &&
        (enabledLanguageIds.size > 1 || chosenLanguages.isNotEmpty())
    var languageMenuOpen by remember { mutableStateOf(false) }
    // The panel's engine chip, or its pills (#1931): "Change engine from the
    // voice tool" is about every view that has room for it, not the panel
    // alone. Not while the microphone has no permission or no recognizer.
    val engineShown = state.voiceEngineChipVisible() &&
        voice.status != VoiceStatus.NEED_PERMISSION && voice.status != VoiceStatus.UNAVAILABLE
    var engineMenuOpen by remember { mutableStateOf(false) }
    val wave = listening && state.voiceWaveLook()

    // The row's pieces from its start; [micAtEnd] reads them the other way.
    val pieces = buildList<@Composable RowScope.() -> Unit> {
        add {
            VoiceStripMic(
                state, onToggle, onHoldMic,
                if (micAtEnd) Modifier.padding(start = 4.dp, end = 6.dp) else Modifier.padding(start = 6.dp),
            )
        }
        // The waveform beside the microphone, in place of its ring (#1922).
        if (wave) {
            add {
                VoiceWaveform(
                    voice = voice,
                    active = true,
                    bars = 7,
                    modifier = Modifier
                        .padding(start = if (micAtEnd) 0.dp else 6.dp, end = if (micAtEnd) 6.dp else 0.dp)
                        .height(20.dp),
                )
            }
        }
        add {
            Text(
                statusText,
                color = if ((listening || transcribing) && voice.partial.isNotEmpty()) kb.toolbarIcon else kb.secondaryText,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp),
            )
        }
        if (action != null) {
            add {
                Text(
                    action.first,
                    color = kb.toolCircleActiveIcon,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clip(RoundedCornerShape(kb.toolRadiusDp.dp))
                        .background(kb.toolCircleActive)
                        .clickable {
                            feedback()
                            action.second()
                        }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
        if (languageChipShown) {
            add {
                val pickDescription = stringResource(R.string.ime_voice_language_menu_title)
                Box {
                    Text(
                        text = voiceLanguagesLabel(state.settings.whisper.dictationLanguages(state.language.id)),
                        color = if (chosenLanguages.isEmpty()) kb.secondaryText else kb.toolbarIcon,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        modifier = Modifier
                            .padding(horizontal = 2.dp)
                            .clip(RoundedCornerShape(kb.toolRadiusDp.dp))
                            .frostGlass(kb, RoundedCornerShape(kb.toolRadiusDp.dp), FrostSurface.CHIPS)
                            .background(kb.chip)
                            .clickable(onClickLabel = pickDescription) {
                                feedback()
                                languageMenuOpen = true
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                    if (languageMenuOpen) {
                        StripMenuScrim(onDismiss = { languageMenuOpen = false })
                        VoiceLanguageMenu(
                            chosen = chosenLanguages,
                            enabled = enabledLanguageIds,
                            onDismiss = { languageMenuOpen = false },
                            onPick = { ids ->
                                languageMenuOpen = false
                                onPickLanguages(ids)
                            },
                            onMore = {
                                languageMenuOpen = false
                                feedback()
                                onOpenVoiceSettings()
                            },
                        )
                    }
                }
            }
        }
        if (engineShown) {
            add {
                if (state.settings.voiceBar.enginePills) {
                    // Scrolls sideways past this, so the line keeps some room.
                    VoiceEnginePills(
                        state = state,
                        focused = false,
                        onAction = onAction,
                        modifier = Modifier.widthIn(max = 168.dp),
                    )
                } else {
                    VoiceEngineChip(
                        state = state,
                        focused = false,
                        onAction = onAction,
                        onOpenSettings = onOpenVoiceSettings,
                        menuOpen = engineMenuOpen,
                        onMenuOpen = { engineMenuOpen = it },
                    )
                }
            }
        }
        if (voice.undoReady()) {
            add {
                IconHint(stringResource(R.string.ime_voice_strip_undo_desc)) {
                    Icon(
                        Icons.AutoMirrored.Outlined.Undo,
                        contentDescription = stringResource(R.string.ime_voice_strip_undo_desc),
                        tint = kb.toolbarIcon,
                        modifier = Modifier
                            .clip(RoundedCornerShape(kb.toolRadiusDp.dp))
                            .clickable {
                                feedback()
                                onUndo()
                            }
                            .padding(6.dp)
                            .size(20.dp),
                    )
                }
            }
        }
        if (state.voiceMicSwitchVisible()) {
            add {
                VoiceMicSwitch(
                    state = state,
                    onCycle = onCycleMic,
                    size = 32.dp,
                )
            }
        }
        // Collapse to the bar: same session, small pill instead of the strip;
        // persists as the voice tool's new default.
        if (!state.secureField && !slim) {
            add {
                IconHint(stringResource(R.string.ime_voice_collapse_desc)) {
                    Icon(
                        Icons.Outlined.KeyboardDoubleArrowDown,
                        contentDescription = stringResource(R.string.ime_voice_collapse_desc),
                        tint = kb.toolbarIcon,
                        modifier = Modifier
                            .clip(RoundedCornerShape(kb.toolRadiusDp.dp))
                            .clickable {
                                feedback()
                                onCollapse()
                            }
                            .padding(6.dp)
                            .size(20.dp),
                    )
                }
            }
        }
        // Nothing to leave by but the close button in a password field.
        if (!slim || state.secureField) {
            add {
                VoiceStripClose(
                    onClose,
                    if (micAtEnd) Modifier.padding(start = 4.dp) else Modifier.padding(end = 4.dp),
                )
            }
        }
    }

    Row(
        modifier = modifier
            .fillMaxHeight()
            .pointerInput(Unit) { detectTapGestures(onTap = { if (stopAnywhere) stop() }) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (piece in if (micAtEnd) pieces.asReversed() else pieces) piece(this)
    }
}

/**
 * Whether the compact bar's microphone, and type while you speak's mic button,
 * go at the far end of the strip ([VoiceBarSettings.stripMicRight], #1623).
 * The setting means the right edge, which is already the start of a strip
 * that runs right to left.
 */
@Composable
internal fun voiceMicAtEnd(state: KeyboardUiState): Boolean =
    state.settings.voiceBar.stripMicRight && LocalLayoutDirection.current == LayoutDirection.Ltr

/** The compact bar's microphone, with its pulse ring; a spinner while the words are on their way. */
@Composable
private fun VoiceStripMic(
    state: KeyboardUiState,
    onToggle: () -> Unit,
    onHoldMic: (Boolean) -> Unit,
    modifier: Modifier,
) {
    val kb = LocalKbTheme.current
    val voice = state.voice
    val listening = voice.status == VoiceStatus.LISTENING
    val busy = voice.status == VoiceStatus.FINISHING || voice.status == VoiceStatus.TRANSCRIBING
    Box(contentAlignment = Alignment.Center, modifier = modifier) {
        // Grown by [voiceRingGrowth] and a shade stronger than the panel's,
        // the mic being small (#1922): by the level as it was, a voice at a
        // normal distance moved it by a pixel or two. The waveform beside the
        // microphone takes the ring's place.
        VoiceRing(
            voice,
            listening = listening && !state.voiceWaveLook(),
            size = 32.dp,
            color = kb.accent.copy(alpha = 0.35f),
            still = 1.15f,
            label = "voiceStripPulse",
        ) { voiceRingGrowth(it) * 0.6f }
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .frostGlass(kb, CircleShape, FrostSurface.CHIPS)
                .background(if (listening) kb.toolCircleActive else kb.chip)
                .voiceMicPress(state, enabled = !busy, onTap = onToggle, onHold = onHoldMic),
            contentAlignment = Alignment.Center,
        ) {
            if (busy) {
                CircularProgressIndicator(
                    color = kb.accent,
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                )
            } else {
                Icon(
                    Icons.Outlined.Mic,
                    contentDescription = if (listening) {
                        stringResource(R.string.ime_voice_stop_desc)
                    } else {
                        stringResource(R.string.ime_voice_start_desc)
                    },
                    modifier = Modifier.size(18.dp),
                    tint = if (listening) kb.toolCircleActiveIcon else kb.secondaryText,
                )
            }
        }
    }
}

/** The compact bar's close button: leaves voice typing and drops what was being said. */
@Composable
private fun VoiceStripClose(onClose: () -> Unit, modifier: Modifier) {
    val kb = LocalKbTheme.current
    IconHint(stringResource(R.string.ime_voice_strip_close_desc)) {
        Icon(
            Icons.Outlined.Close,
            contentDescription = stringResource(R.string.ime_voice_strip_close_desc),
            tint = kb.toolbarIcon,
            modifier = modifier
                .clip(RoundedCornerShape(kb.toolRadiusDp.dp))
                .clickable { onClose() }
                .padding(6.dp)
                .size(20.dp),
        )
    }
}

/**
 * The whole voice surface of an interactive session: one microphone, pulsing
 * while it listens.
 *
 * Interactive voice typing is used with the keys, so the suggestion strip has
 * to stay where it is. The compact bar takes the whole strip and would put the
 * candidates, the emoji row and the clipboard chip out of reach for as long as
 * the microphone is open, which is the length of the sentence being written.
 * So the strip keeps its room and dictation keeps one button at the left of it.
 *
 * A press stops the session, the same as the compact bar's microphone. A press
 * and hold on the voice tool is still how it starts.
 */
@Composable
internal fun VoiceMicChip(
    state: KeyboardUiState,
    onToggle: () -> Unit,
    /** Press and hold: the whole control bar, for what this chip has no room for (#1068). */
    onHold: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val kb = LocalKbTheme.current
    val voice = state.voice
    val listening = voice.status == VoiceStatus.LISTENING
    val busy = voice.status == VoiceStatus.FINISHING || voice.status == VoiceStatus.TRANSCRIBING
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.padding(start = 4.dp, end = 2.dp),
    ) {
        // Grown as the compact bar's is (#1922).
        VoiceRing(voice, listening, 30.dp, kb.accent.copy(alpha = 0.35f), still = 1.15f, label = "voiceChipPulse") {
            voiceRingGrowth(it) * 0.6f
        }
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .frostGlass(kb, CircleShape, FrostSurface.CHIPS)
                .background(if (listening) kb.toolCircleActive else kb.chip)
                .combinedClickable(onLongClick = onHold, onClick = { if (!busy) onToggle() }),
            contentAlignment = Alignment.Center,
        ) {
            if (busy) {
                CircularProgressIndicator(
                    color = kb.accent,
                    modifier = Modifier.size(15.dp),
                    strokeWidth = 2.dp,
                )
            } else {
                Icon(
                    Icons.Outlined.Mic,
                    contentDescription = if (listening) {
                        stringResource(R.string.ime_voice_stop_desc)
                    } else {
                        stringResource(R.string.ime_voice_start_desc)
                    },
                    modifier = Modifier.size(17.dp),
                    tint = if (listening) kb.toolCircleActiveIcon else kb.secondaryText,
                )
            }
        }
    }
}

/**
 * The microphone at the end of a keyboard-owned field's strip (#353): a tap
 * dictates into that field, and while it listens a tap finishes the phrase.
 *
 * [mine] says the session in [voice] is this field's. Only then does the button
 * pulse or spin, so a dictation that was typing into the app when the panel
 * came up is never drawn as this field listening.
 */
@Composable
internal fun FieldVoiceMic(
    voice: VoiceUi,
    mine: Boolean,
    side: androidx.compose.ui.unit.Dp = LocalKbTheme.current.fieldButtonDp.dp,
    onToggle: () -> Unit,
) {
    val kb = LocalKbTheme.current
    val listening = mine && voice.status == VoiceStatus.LISTENING
    val busy = mine && (voice.status == VoiceStatus.FINISHING || voice.status == VoiceStatus.TRANSCRIBING)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.padding(start = 2.dp, end = 6.dp),
    ) {
        VoiceRing(voice, listening, side + 2.dp, kb.accent.copy(alpha = 0.25f), still = 1.15f, label = "fieldVoicePulse") {
            it * 0.5f
        }
        Box(
            modifier = Modifier
                .size(side)
                .clip(CircleShape)
                .frostGlass(kb, CircleShape, FrostSurface.CHIPS)
                .background(if (listening) kb.toolCircleActive else kb.chip)
                // The service buzzes for this press itself.
                .clickable(enabled = !busy) { onToggle() },
            contentAlignment = Alignment.Center,
        ) {
            if (busy) {
                CircularProgressIndicator(
                    color = kb.accent,
                    modifier = Modifier.size(side * 15 / 28),
                    strokeWidth = 2.dp,
                )
            } else {
                Icon(
                    Icons.Outlined.Mic,
                    contentDescription = if (listening) {
                        stringResource(R.string.ime_voice_stop_desc)
                    } else {
                        stringResource(R.string.ime_voice_start_desc)
                    },
                    modifier = Modifier.size(side * 17 / 28),
                    tint = if (listening) kb.toolCircleActiveIcon else kb.secondaryText,
                )
            }
        }
    }
}

/**
 * The line a keyboard-owned field's strip shows while a dictation into it
 * runs or has something to say (#353, see `fieldVoiceSpeaks`): the compact
 * bar's own wording, its one action where there is one, and a close button.
 * While it listens, a tap anywhere on the line that is not a button finishes
 * the phrase, as on the bar.
 */
@Composable
internal fun RowScope.FieldVoiceStatus(voice: VoiceUi, onAction: (CaptureVoiceAction) -> Unit) {
    val kb = LocalKbTheme.current
    val feedback = LocalKeyPressFeedback.current
    val listening = voice.status == VoiceStatus.LISTENING
    val stopAnywhere by rememberUpdatedState(listening)
    val act by rememberUpdatedState(onAction)
    val listeningLabel = stringResource(R.string.ime_voice_status_listening)
    val statusText = when {
        voice.status == VoiceStatus.NEED_PERMISSION -> stringResource(R.string.ime_voice_strip_permission)
        voice.status == VoiceStatus.UNAVAILABLE -> stringResource(R.string.ime_voice_strip_unavailable)
        voice.status == VoiceStatus.MIC_BLOCKED -> stringResource(R.string.ime_voice_strip_mic_blocked)
        voice.whisperNeedsModel -> stringResource(R.string.ime_voice_strip_no_model)
        voice.serverNeedsSetup -> stringResource(R.string.ime_voice_strip_no_server)
        listening && voice.clipBased && voice.secondsLeft > 0 ->
            pluralStringResource(R.plurals.ime_voice_status_stops_in, voice.secondsLeft, voice.secondsLeft)
        listening && voice.clipBased && voice.partial.isEmpty() ->
            stringResource(R.string.ime_voice_strip_listening_hint)
        listening -> voiceLineTail(voice.partial).ifEmpty { listeningLabel }
        voice.status == VoiceStatus.TRANSCRIBING ->
            voiceLineTail(voice.partial).ifEmpty { stringResource(voice.transcribingLabelRes()) }
        voice.status == VoiceStatus.FINISHING -> voice.partial.ifEmpty { "…" }
        voice.status == VoiceStatus.ERROR -> voice.errorMessage ?: stringResource(R.string.ime_voice_status_error)
        else -> ""
    }
    Text(
        statusText,
        color = if (voice.partial.isNotEmpty()) kb.toolbarIcon else kb.secondaryText,
        fontSize = 13.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .pointerInput(Unit) {
                detectTapGestures(onTap = { if (stopAnywhere) act(CaptureVoiceAction.TOGGLE) })
            }
            .wrapContentHeight(Alignment.CenterVertically)
            .padding(horizontal = 8.dp),
    )
    val action = when {
        voice.status == VoiceStatus.NEED_PERMISSION ->
            stringResource(R.string.ime_voice_strip_allow_action) to CaptureVoiceAction.PERMISSION
        voice.whisperNeedsModel || voice.serverNeedsSetup ->
            stringResource(R.string.ime_voice_strip_settings_action) to CaptureVoiceAction.SETTINGS
        else -> null
    }
    if (action != null) {
        Text(
            action.first,
            color = kb.toolCircleActiveIcon,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier
                .clip(RoundedCornerShape(kb.toolRadiusDp.dp))
                .background(kb.toolCircleActive)
                .clickable {
                    feedback()
                    onAction(action.second)
                }
                .padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
    IconHint(stringResource(R.string.ime_voice_strip_close_desc)) {
        Icon(
            Icons.Outlined.Close,
            contentDescription = stringResource(R.string.ime_voice_strip_close_desc),
            tint = kb.toolbarIcon,
            modifier = Modifier
                .clip(RoundedCornerShape(kb.toolRadiusDp.dp))
                .clickable { onAction(CaptureVoiceAction.CLOSE) }
                .padding(6.dp)
                .size(20.dp),
        )
    }
}

@Composable
private fun VoiceNotice(text: String) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            text,
            color = LocalKbTheme.current.secondaryText,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 24.dp),
        )
    }
}

private fun hasMicPermission(context: android.content.Context): Boolean =
    ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) ==
        android.content.pm.PackageManager.PERMISSION_GRANTED

/**
 * One key on the panel's right-hand action rail (same look as handwriting's).
 * A non-null [label] is drawn as text instead of [icon] — for an app-supplied
 * enter action, whose whole point is the wording the app chose, and for the
 * punctuation column, whose keys are their marks.
 */
/**
 * A sideways drag on a rail key (#925): [onSteps] is told how many [stepDp]
 * steps the finger moved since the last call, left negative, and [onEnd]
 * when it lifts. A key with one fires its tap on the lift instead of on the
 * press, so a drag is never also a tap.
 */
internal class RailDrag(
    val stepDp: Float,
    val onEnd: () -> Unit = {},
    val onSteps: (Int) -> Unit,
)

private const val SPACE_DRAG_STEP_DP = 14f
private const val DELETE_DRAG_STEP_DP = 32f

/**
 * ⌫'s drag, on the keyboard's own delete swipe: a preview that grows and
 * shrinks with the finger and deletes on the lift, or deleting as it goes
 * where the field cannot show one.
 */
internal fun railDeleteDrag(swipe: DeleteSwipeCallbacks, byWord: Boolean, feedback: () -> Unit): RailDrag {
    var units = 0
    var previewing = true
    return RailDrag(
        stepDp = DELETE_DRAG_STEP_DP,
        onEnd = {
            if (previewing) {
                if (units > 0) swipe.onCommit() else swipe.onCancel()
            }
            units = 0
            previewing = true
        },
    ) { steps ->
        val target = (units - steps).coerceAtLeast(0)
        if (target == units) return@RailDrag
        if (previewing) {
            val covered = swipe.onSelect(target, byWord, false)
            if (covered >= 0) {
                if (covered != units) feedback()
                units = covered
                return@RailDrag
            }
            previewing = false
            units = 0
        }
        // Deleting as it goes: nothing to give back, so only leftward counts.
        repeat((target - units).coerceAtLeast(0)) {
            feedback()
            swipe.onDeleteUnit(byWord, false)
        }
        units = target
    }
}

/**
 * A rail key's press: its tap, a hold that repeats when [repeatable], and the
 * sideways [drag] when it has one (#925). Shared by the panel's rail and the
 * collapsed bar's backspace.
 */
internal fun Modifier.railKeyGestures(repeatable: Boolean, drag: RailDrag?, onAction: () -> Unit): Modifier = composed {
    val scope = rememberCoroutineScope()
    pointerInput(repeatable, drag) {
        if (drag == null) {
            detectTapGestures(
                onPress = {
                    onAction()
                    var repeat: Job? = null
                    if (repeatable) {
                        repeat = scope.launch {
                            delay(400)
                            while (true) {
                                onAction()
                                delay(120)
                            }
                        }
                    }
                    tryAwaitRelease()
                    repeat?.cancel()
                },
            )
            return@pointerInput
        }
        val slop = viewConfiguration.touchSlop
        val stepPx = drag.stepDp.dp.toPx()
        awaitEachGesture {
            val down = awaitFirstDown()
            var repeated = false
            val repeat = if (repeatable) {
                scope.launch {
                    delay(400)
                    repeated = true
                    while (true) {
                        onAction()
                        delay(120)
                    }
                }
            } else {
                null
            }
            var dragging = false
            var anchor = down.position.x
            while (true) {
                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed) break
                if (!dragging && !repeated && kotlin.math.abs(change.position.x - down.position.x) > slop) {
                    dragging = true
                    repeat?.cancel()
                    anchor = change.position.x
                }
                if (dragging) {
                    change.consume()
                    val steps = ((change.position.x - anchor) / stepPx).toInt()
                    if (steps != 0) {
                        anchor += steps * stepPx
                        drag.onSteps(steps)
                    }
                }
            }
            repeat?.cancel()
            when {
                dragging -> drag.onEnd()
                !repeated -> onAction()
            }
        }
    }
}

@Composable
private fun VoiceRailKey(
    description: String,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier,
    label: String? = null,
    repeatable: Boolean = false,
    drag: RailDrag? = null,
    onAction: () -> Unit,
) {
    val kb = LocalKbTheme.current
    val shape = kb.keyShape()
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(2.dp)
            .clip(shape)
            // Glass like the board's own keys, and only where those have faces.
            .then(if (kb.keysHaveFaces) Modifier.frostGlass(kb, shape, FrostSurface.MODIFIER_KEYS) else Modifier)
            .background(kb.keyFace(kb.modifierKey), shape)
            .panelKeyBorder(kb, shape)
            .railKeyGestures(repeatable, drag, onAction),
        contentAlignment = Alignment.Center,
    ) {
        if (label != null) {
            Text(
                label,
                color = kb.modifierKeyLabel,
                // A lone mark is the whole face of the key; a word has to fit.
                fontSize = if (label.length == 1) 20.sp else 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 3.dp),
            )
        } else if (icon != null) {
            Icon(
                icon,
                contentDescription = description,
                modifier = Modifier.size(22.dp),
                tint = kb.modifierKeyLabel,
            )
        }
    }
}

/**
 * The end of [text], for a status line one line tall: a transcription that
 * decodes as it goes (#440) grows at its end, so that is the part to keep in
 * view, with an ellipsis for what scrolled off the front.
 */
internal fun voiceLineTail(text: String, max: Int = 48): String {
    if (text.length <= max) return text
    val tail = text.takeLast(max)
    // Start on a word where one starts close by, rather than mid-word.
    val space = tail.indexOf(' ')
    return "…" + if (space in 0 until max / 3) tail.substring(space + 1) else tail
}
