package com.wasimaster.wmkeyboard.app

import androidx.annotation.StringRes
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.common.R as CommonR
import com.wasimaster.wmkeyboard.core.settings.AnimationSettings
import com.wasimaster.wmkeyboard.core.settings.AnimationSpeedRange
import com.wasimaster.wmkeyboard.core.settings.BoardMotion
import com.wasimaster.wmkeyboard.core.settings.KeyPopupMotion
import com.wasimaster.wmkeyboard.core.settings.KeyPressStrengthRange
import com.wasimaster.wmkeyboard.core.settings.LayerMotions
import com.wasimaster.wmkeyboard.core.settings.OpeningMotions
import com.wasimaster.wmkeyboard.core.settings.PanelMotionStyle
import com.wasimaster.wmkeyboard.core.settings.SettingsDefaults
import com.wasimaster.wmkeyboard.core.settings.SettingsRepository
import com.wasimaster.wmkeyboard.core.settings.SuggestionMotion
import com.wasimaster.wmkeyboard.core.settings.SystemMotion
import com.wasimaster.wmkeyboard.core.theme.KeyPressMotion
import com.wasimaster.wmkeyboard.ime.ui.AnimationTileClock
import com.wasimaster.wmkeyboard.ime.ui.BoardMotionTile
import com.wasimaster.wmkeyboard.ime.ui.KeyPopupMotionTile
import com.wasimaster.wmkeyboard.ime.ui.KeyPressMotionTile
import com.wasimaster.wmkeyboard.ime.ui.PanelMotionTile
import com.wasimaster.wmkeyboard.ime.ui.SuggestionMotionTile
import com.wasimaster.wmkeyboard.ime.ui.SwatchColors
import com.wasimaster.wmkeyboard.ime.ui.rememberAnimationTileClock
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Appearance › Animations (#1860). */
internal const val ANIMATIONS_ROUTE = "appearance/animations"

/**
 * Every optional animation of the keyboard, each a grid of tiles that play it
 * and a speed of its own. A tap picks one and plays that tile from its
 * beginning, so what was picked is seen at once, and no other tile starts over
 * (#1860). What is picked here plays through Reduce motion and a phone set to
 * remove animations (#1885), but the panels do not; the page says so, and its
 * tiles hold still like the rest of the settings until one is tapped.
 */
@Composable
internal fun AnimationsScreen(repository: SettingsRepository, settings: LiveSettings) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val reduced = settings.watch { it.reduceMotion }
    val systemStill = remember { SystemMotion.animationsOff(context) }
    if (reduced) {
        StateBanner(
            text = stringResource(R.string.animations_held_body),
            action = stringResource(R.string.animations_held_turn_off),
        ) { scope.launch { repository.setReduceMotion(false) } }
    } else if (systemStill) {
        StateBanner(text = stringResource(R.string.animations_held_system_body))
    }
    val animate = !reduced && !systemStill
    val scheme = MaterialTheme.colorScheme
    val colors = remember(scheme) {
        SwatchColors(
            board = scheme.surfaceContainerHighest.toArgb().toLong(),
            key = scheme.surfaceContainerLowest.toArgb().toLong(),
            keyText = scheme.onSurface.toArgb().toLong(),
            accent = scheme.primary.toArgb().toLong(),
        )
    }
    val update: ((AnimationSettings) -> AnimationSettings) -> Unit = { change ->
        scope.launch { repository.updateAnimations(change) }
    }
    AnimationsTypingGroup(settings, animate, colors, update)
    AnimationsBoardGroup(settings, animate, colors, update) { on -> scope.launch { repository.setPanelMotion(on) } }
}

/** What moves while typing: the strip's words, the key, its bubble. */
@Composable
private fun AnimationsTypingGroup(
    settings: LiveSettings,
    animate: Boolean,
    colors: SwatchColors,
    update: ((AnimationSettings) -> AnimationSettings) -> Unit,
) {
    val press = settings.watch { PressPick(it.accessibility.animations.keyPress, it.accessibility.animations.keyPressRandom) }
    val pressPicked = press != PressPick(null)
    val wordsPicked = settings.watch { it.accessibility.animations.suggestions != SuggestionMotion.OFF }
    val popupPicked = settings.watch { it.accessibility.animations.keyPopup != KeyPopupMotion.OFF }
    SettingsGroup(stringResource(R.string.animations_typing_section_title)) {
        item {
            val speed = settings.watch { it.accessibility.animations.suggestionsSpeed }
            val sample = stringResource(R.string.animations_suggestions_sample)
            val words = remember(sample) { sample.split(' ').filter { it.isNotBlank() }.take(3) }
            MotionPicker(
                R.string.animations_suggestions_title,
                stringResource(R.string.animations_suggestions_subtitle),
                info = stringResource(R.string.animations_suggestions_info),
                options = SuggestionMotion.entries,
                selected = settings.watch { it.accessibility.animations.suggestions },
                animate = animate,
                label = { stringResource(suggestionMotionLabel(it)) },
                tile = { option, clock -> SuggestionMotionTile(option, words, speed, clock, colors) },
            ) { picked -> update { it.copy(suggestions = picked) } }
        }
        dependsOn(wordsPicked) {
            item {
                AnimationSpeedSlider(
                    settings.watch { it.accessibility.animations.suggestionsSpeed },
                    SettingsDefaults.accessibility.animations.suggestionsSpeed,
                ) { value -> update { it.copy(suggestionsSpeed = value) } }
            }
        }
        item {
            val strength = settings.watch { it.accessibility.animations.keyPressStrength }
            MotionPicker(
                R.string.animations_key_press_title,
                stringResource(R.string.animations_key_press_subtitle),
                info = stringResource(R.string.animations_key_press_info),
                options = PressPicks,
                selected = press,
                animate = animate,
                label = {
                    stringResource(
                        when {
                            it.random -> R.string.animations_random_label
                            it.motion == null -> R.string.animations_key_press_from_theme
                            else -> keyPressMotionLabel(it.motion)
                        },
                    )
                },
                tile = { option, clock -> KeyPressMotionTile(option.motion, option.random, strength, clock, colors) },
            ) { picked -> update { it.copy(keyPress = picked.motion, keyPressRandom = picked.random) } }
        }
        dependsOn(pressPicked) {
            item {
                SliderSetting(
                    R.string.animations_key_press_strength_title,
                    subtitle = stringResource(R.string.animations_key_press_strength_subtitle),
                    value = settings.watch { it.accessibility.animations.keyPressStrength },
                    range = KeyPressStrengthRange,
                    display = { "${(it * 100).roundToInt()}%" },
                    default = SettingsDefaults.accessibility.animations.keyPressStrength,
                ) { value -> update { it.copy(keyPressStrength = (value * 20).roundToInt() / 20f) } }
            }
        }
        item {
            val speed = settings.watch { it.accessibility.animations.keyPopupSpeed }
            MotionPicker(
                R.string.animations_key_popup_title,
                stringResource(R.string.animations_key_popup_subtitle),
                info = stringResource(R.string.animations_key_popup_info),
                options = KeyPopupMotion.entries,
                selected = settings.watch { it.accessibility.animations.keyPopup },
                animate = animate,
                label = { stringResource(keyPopupMotionLabel(it)) },
                tile = { option, clock -> KeyPopupMotionTile(option, speed, clock, colors) },
            ) { picked -> update { it.copy(keyPopup = picked) } }
        }
        dependsOn(popupPicked) {
            item {
                AnimationSpeedSlider(
                    settings.watch { it.accessibility.animations.keyPopupSpeed },
                    SettingsDefaults.accessibility.animations.keyPopupSpeed,
                ) { value -> update { it.copy(keyPopupSpeed = value) } }
            }
        }
    }
}

/** What moves when the board itself changes: it opens, it changes layer, a panel covers it. */
@Composable
private fun AnimationsBoardGroup(
    settings: LiveSettings,
    animate: Boolean,
    colors: SwatchColors,
    update: ((AnimationSettings) -> AnimationSettings) -> Unit,
    onPanelMotion: (Boolean) -> Unit,
) {
    val openingPicked = settings.watch { it.accessibility.animations.opening != BoardMotion.OFF }
    val layersPicked = settings.watch { it.accessibility.animations.layers != BoardMotion.OFF }
    val panelsPicked = settings.watch { it.accessibility.panelMotion }
    SettingsGroup(stringResource(R.string.animations_board_section_title)) {
        item {
            val speed = settings.watch { it.accessibility.animations.openingSpeed }
            MotionPicker(
                R.string.animations_opening_title,
                stringResource(R.string.animations_opening_subtitle),
                info = stringResource(R.string.animations_opening_info),
                options = OpeningMotions,
                selected = settings.watch { it.accessibility.animations.opening },
                animate = animate,
                label = { stringResource(boardMotionLabel(it)) },
                tile = { option, clock -> BoardMotionTile(option, opening = true, speed, clock, colors) },
            ) { picked -> update { it.copy(opening = picked) } }
        }
        dependsOn(openingPicked) {
            item {
                AnimationSpeedSlider(
                    settings.watch { it.accessibility.animations.openingSpeed },
                    SettingsDefaults.accessibility.animations.openingSpeed,
                ) { value -> update { it.copy(openingSpeed = value) } }
            }
        }
        item {
            val speed = settings.watch { it.accessibility.animations.layersSpeed }
            MotionPicker(
                R.string.animations_layers_title,
                stringResource(R.string.animations_layers_subtitle),
                info = stringResource(R.string.animations_layers_info),
                options = LayerMotions,
                selected = settings.watch { it.accessibility.animations.layers },
                animate = animate,
                label = { stringResource(boardMotionLabel(it)) },
                tile = { option, clock -> BoardMotionTile(option, opening = false, speed, clock, colors) },
            ) { picked -> update { it.copy(layers = picked) } }
        }
        dependsOn(layersPicked) {
            item {
                AnimationSpeedSlider(
                    settings.watch { it.accessibility.animations.layersSpeed },
                    SettingsDefaults.accessibility.animations.layersSpeed,
                ) { value -> update { it.copy(layersSpeed = value) } }
            }
        }
        item {
            // Off is Accessibility's Animate panels, the switch panels have
            // always had, so the two can never disagree.
            val speed = settings.watch { it.accessibility.animations.panelsSpeed }
            MotionPicker(
                R.string.animations_panels_title,
                stringResource(R.string.animations_panels_subtitle),
                info = stringResource(R.string.animations_panels_info),
                options = listOf<PanelMotionStyle?>(null) + PanelMotionStyle.entries,
                selected = settings.watch { s -> s.accessibility.animations.panels.takeIf { s.accessibility.panelMotion } },
                animate = animate,
                label = { stringResource(if (it == null) CommonR.string.common_off else panelMotionLabel(it)) },
                tile = { option, clock -> PanelMotionTile(option, speed, clock, colors) },
            ) { picked ->
                onPanelMotion(picked != null)
                update { if (picked == null) it else it.copy(panels = picked) }
            }
        }
        dependsOn(panelsPicked) {
            item {
                AnimationSpeedSlider(
                    settings.watch { it.accessibility.animations.panelsSpeed },
                    SettingsDefaults.accessibility.animations.panelsSpeed,
                ) { value -> update { it.copy(panelsSpeed = value) } }
            }
        }
    }
}

/**
 * The speed of the animation picked just above it. One each (#1860): 0.6.9
 * had one for all of them, and each starts from that one.
 */
@Composable
private fun AnimationSpeedSlider(value: Float, default: Float, onChange: (Float) -> Unit) {
    val format = stringResource(R.string.keypress_value_multiplier)
    SliderSetting(
        R.string.animations_speed_title,
        subtitle = stringResource(R.string.animations_speed_each_subtitle),
        value = value,
        range = AnimationSpeedRange,
        display = { format.format(it) },
        default = default,
    ) { picked -> onChange((picked * 20).roundToInt() / 20f) }
}

/**
 * A row whose choices are a grid of moving tiles, the name of each under it.
 * As many across as fit with room for the name, and never fewer than two.
 * Each tile has its own clock, playing while [animate]; a tap starts that one
 * tile over, even when the rest hold still.
 */
@Composable
private fun <T> MotionPicker(
    @StringRes title: Int,
    subtitle: String,
    info: String,
    options: List<T>,
    selected: T,
    animate: Boolean,
    label: @Composable (T) -> String,
    tile: @Composable (T, AnimationTileClock) -> Unit,
    onPick: (T) -> Unit,
) {
    ControlSetting(title, subtitle = subtitle, info = info) {
        BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            val across = (maxWidth / TileMinWidth).toInt().coerceIn(2, 6)
            Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (row in options.chunked(across)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (option in row) {
                            key(option) {
                                val clock = rememberAnimationTileClock(animate)
                                MotionTile(
                                    name = label(option),
                                    selected = option == selected,
                                    onClick = {
                                        clock.replay()
                                        onPick(option)
                                    },
                                    modifier = Modifier.weight(1f),
                                ) { tile(option, clock) }
                            }
                        }
                        repeat(across - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun MotionTile(
    name: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tile: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .border(2.dp, if (selected) MaterialTheme.colorScheme.primary else Color.Transparent, shape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // A picture of the name below it, so there is nothing in it to read out.
        Column(Modifier.clearAndSetSemantics { }) { tile() }
        Text(
            name,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.SemiBold else null,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 2.dp, vertical = 4.dp),
        )
    }
}

private val TileMinWidth = 104.dp

/** A choice of the Key press grid: a [motion], a [random] one each press, or with neither the theme's own. */
private data class PressPick(val motion: KeyPressMotion?, val random: Boolean = false)

private val PressPicks = listOf(PressPick(null), PressPick(null, random = true)) + KeyPressMotion.entries.map { PressPick(it) }

@StringRes
private fun suggestionMotionLabel(value: SuggestionMotion): Int = when (value) {
    SuggestionMotion.OFF -> CommonR.string.common_off
    SuggestionMotion.RANDOM -> R.string.animations_random_label
    SuggestionMotion.WAVE -> R.string.animations_wave_label
    SuggestionMotion.BOUNCE -> R.string.animations_bounce_label
    SuggestionMotion.SHRINK_POP -> R.string.animations_shrink_pop_label
    SuggestionMotion.ZOOM_POP -> R.string.animations_zoom_pop_label
    SuggestionMotion.WOBBLE -> R.string.animations_wobble_label
    SuggestionMotion.SLIDE_WAVE -> R.string.animations_slide_wave_label
}

@StringRes
private fun boardMotionLabel(value: BoardMotion): Int = when (value) {
    BoardMotion.OFF -> CommonR.string.common_off
    BoardMotion.RANDOM -> R.string.animations_random_label
    BoardMotion.SPRING -> R.string.animations_spring_label
    BoardMotion.DOMINO -> R.string.animations_domino_label
    BoardMotion.SHOCKWAVE -> R.string.animations_shockwave_label
    BoardMotion.ROWS -> R.string.animations_rows_label
    BoardMotion.CURTAIN -> R.string.animations_curtain_label
    BoardMotion.ORIGAMI -> R.string.animations_origami_label
    BoardMotion.RAIN -> R.string.animations_rain_label
    BoardMotion.CENTER_OUT -> R.string.animations_center_out_label
    BoardMotion.FLIP -> R.string.animations_flip_label
    BoardMotion.WAVE -> R.string.animations_key_wave_label
    BoardMotion.WAVE_ZOOM -> R.string.animations_key_wave_zoom_label
    BoardMotion.SWEEP -> R.string.animations_sweep_label
    BoardMotion.ZOOM -> R.string.animations_zoom_label
    BoardMotion.SLIDE -> R.string.animations_slide_label
    BoardMotion.FADE -> R.string.animations_fade_label
}

@StringRes
private fun keyPopupMotionLabel(value: KeyPopupMotion): Int = when (value) {
    KeyPopupMotion.OFF -> CommonR.string.common_off
    KeyPopupMotion.RANDOM -> R.string.animations_random_label
    KeyPopupMotion.BOUNCE -> R.string.animations_bounce_label
    KeyPopupMotion.ZOOM -> R.string.animations_popup_zoom_label
    KeyPopupMotion.SLIDE -> R.string.animations_slide_label
    KeyPopupMotion.FADE -> R.string.animations_fade_label
}

@StringRes
private fun panelMotionLabel(value: PanelMotionStyle): Int = when (value) {
    PanelMotionStyle.RANDOM -> R.string.animations_random_label
    PanelMotionStyle.GROW -> R.string.animations_grow_label
    PanelMotionStyle.SLIDE -> R.string.animations_slide_label
    PanelMotionStyle.ZOOM -> R.string.animations_zoom_label
    PanelMotionStyle.FLIP -> R.string.animations_flip_label
    PanelMotionStyle.FADE -> R.string.animations_fade_label
}
