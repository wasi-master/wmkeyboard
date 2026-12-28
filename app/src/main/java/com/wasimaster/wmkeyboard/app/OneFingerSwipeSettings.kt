package com.wasimaster.wmkeyboard.app

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.common.R as CommonR
import com.wasimaster.wmkeyboard.core.layout.SwipeDirection
import com.wasimaster.wmkeyboard.core.layout.oneFingerActionOf
import com.wasimaster.wmkeyboard.core.layout.secondaryLayouts
import com.wasimaster.wmkeyboard.core.settings.OneFingerDelete
import com.wasimaster.wmkeyboard.core.settings.OneFingerDistanceRange
import com.wasimaster.wmkeyboard.core.settings.SettingsDefaults
import com.wasimaster.wmkeyboard.core.settings.SettingsRepository
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * The one-finger swipe group of the gestures page (gap list item 44): the
 * switch, then whether a swipe left deletes as it goes (#1822), then one row
 * per direction, opening the same action picker the multi-finger swipes use,
 * then how far a swipe goes (#1666). Left and right keep their actions while
 * they delete as they go: a quick swipe runs the action, a finger kept down
 * deletes. The swipes only work while glide typing is off, so turning them on with it on asks to turn it off first (#1613), and the
 * switch says so when both are on some other way.
 */
@Composable
internal fun OneFingerSwipeSettings(
    repository: SettingsRepository,
    settings: LiveSettings,
) {
    val scope = rememberCoroutineScope()
    val on = settings.watch { it.gesture.oneFingerSwipes }
    val glideOn = settings.watch { it.gestureTyping }
    val bound = settings.watch { it.gesture.oneFingerBindings }
    val layouts = secondaryLayouts(settings.watch { it.customLayouts })
    val modes = settings.watch { it.keyboardModes }
    val deletes = settings.watch { it.gesture.oneFingerDelete }
    var picking by remember { mutableStateOf<SwipeDirection?>(null) }
    var askingGlideOff by remember { mutableStateOf(false) }
    SettingsGroup(stringResource(R.string.typing_group_one_finger_title)) {
        item {
            ToggleSetting(
                R.string.typing_one_finger_swipes_title,
                stringResource(
                    if (glideOn) R.string.typing_one_finger_glide_subtitle else R.string.typing_one_finger_swipes_subtitle,
                ),
                on,
                info = stringResource(R.string.typing_one_finger_swipes_info),
                default = SettingsDefaults.gesture.oneFingerSwipes,
            ) { if (it && glideOn) askingGlideOff = true else scope.launch { repository.setOneFingerSwipes(it) } }
        }
        item(visible = on) {
            ChoiceSetting(
                R.string.typing_one_finger_delete_title,
                subtitle = stringResource(R.string.typing_one_finger_delete_subtitle),
                info = stringResource(R.string.typing_one_finger_delete_info),
                options = listOf(
                    OneFingerDelete.OFF to stringResource(CommonR.string.common_off),
                    OneFingerDelete.LETTERS to stringResource(R.string.typing_backspace_unit_character),
                    OneFingerDelete.WORDS to stringResource(R.string.typing_backspace_unit_word),
                ),
                selected = deletes,
                default = SettingsDefaults.gesture.oneFingerDelete,
            ) { scope.launch { repository.setOneFingerDelete(it) } }
        }
        item(visible = on) {
            ToggleSetting(
                R.string.typing_one_finger_symbols_title,
                stringResource(R.string.typing_one_finger_symbols_subtitle),
                settings.watch { it.gesture.oneFingerOnSymbols },
                info = stringResource(R.string.typing_one_finger_symbols_info),
                default = SettingsDefaults.gesture.oneFingerOnSymbols,
            ) { scope.launch { repository.setOneFingerOnSymbols(it) } }
        }
        for (direction in SwipeDirection.entries) {
            item(visible = on, key = "one-finger-${direction.token}") {
                val binding = bound.oneFingerActionOf(direction)
                NavRow(
                    when (direction) {
                        SwipeDirection.UP -> R.string.typing_one_finger_up_title
                        SwipeDirection.DOWN -> R.string.typing_one_finger_down_title
                        SwipeDirection.LEFT -> R.string.typing_one_finger_left_title
                        SwipeDirection.RIGHT -> R.string.typing_one_finger_right_title
                    },
                    value = if (binding == null) {
                        stringResource(R.string.typing_finger_swipe_nothing_value)
                    } else {
                        fingerSwipeBindingName(binding, layouts, modes)
                    },
                ) { picking = direction }
            }
        }
        item(visible = on, level = SettingLevel.ADVANCED) {
            val dpFormat = stringResource(R.string.typing_value_dp)
            SliderSetting(
                R.string.typing_one_finger_distance_title,
                subtitle = stringResource(R.string.typing_one_finger_distance_subtitle),
                value = settings.watch { it.gesture.oneFingerDistanceDp }.toFloat(),
                range = OneFingerDistanceRange.first.toFloat()..OneFingerDistanceRange.last.toFloat(),
                display = { dpFormat.format(it.roundToInt()) },
                info = stringResource(R.string.typing_one_finger_distance_info),
                default = SettingsDefaults.gesture.oneFingerDistanceDp.toFloat(),
            ) { scope.launch { repository.setOneFingerDistanceDp(it.roundToInt()) } }
        }
        item(visible = on && bound.isNotEmpty(), waitsOnSetting = false) {
            NavRow(
                R.string.typing_one_finger_reset_title,
                stringResource(R.string.typing_one_finger_reset_subtitle),
            ) {
                scope.launch { SwipeDirection.entries.forEach { repository.setOneFingerSwipe(it, null) } }
            }
        }
    }

    if (askingGlideOff) {
        AlertDialog(
            onDismissRequest = { askingGlideOff = false },
            title = { Text(stringResource(R.string.typing_one_finger_glide_off_title)) },
            text = { Text(stringResource(R.string.typing_one_finger_glide_off_body)) },
            confirmButton = {
                TextButton(onClick = {
                    askingGlideOff = false
                    scope.launch {
                        repository.setGestureTyping(false)
                        repository.setOneFingerSwipes(true)
                    }
                }) { Text(stringResource(R.string.typing_one_finger_glide_off_action)) }
            },
            dismissButton = {
                TextButton(onClick = { askingGlideOff = false }) {
                    Text(stringResource(CommonR.string.common_cancel))
                }
            },
        )
    }

    picking?.let { direction ->
        KeyBindingPicker(
            current = bound.oneFingerActionOf(direction),
            layouts = layouts,
            modes = modes,
            onDismiss = { picking = null },
        ) { binding ->
            picking = null
            scope.launch { repository.setOneFingerSwipe(direction, binding) }
        }
    }
}

/**
 * What a glide typing switch calls. Turning it on while the one-finger swipes
 * are on asks first (#1613), since the swipes stop for as long as it is on.
 * They keep their switch and their actions, and work again once it is off.
 */
@Composable
internal fun rememberGlideTypingSwitch(
    repository: SettingsRepository,
    settings: LiveSettings,
): (Boolean) -> Unit {
    val scope = rememberCoroutineScope()
    val swipesOn = settings.watch { it.gesture.oneFingerSwipes }
    var asking by remember { mutableStateOf(false) }
    if (asking) {
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text(stringResource(R.string.typing_glide_over_swipes_title)) },
            text = { Text(stringResource(R.string.typing_glide_over_swipes_body)) },
            confirmButton = {
                TextButton(onClick = {
                    asking = false
                    scope.launch { repository.setGestureTyping(true) }
                }) { Text(stringResource(R.string.typing_glide_over_swipes_action)) }
            },
            dismissButton = {
                TextButton(onClick = { asking = false }) {
                    Text(stringResource(CommonR.string.common_cancel))
                }
            },
        )
    }
    return { on -> if (on && swipesOn) asking = true else scope.launch { repository.setGestureTyping(on) } }
}
