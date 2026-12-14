package com.wasimaster.wmkeyboard.app

import com.wasimaster.wmkeyboard.core.netlog.OfflineBuild
import com.wasimaster.wmkeyboard.core.clock.ClockEngine
import com.wasimaster.wmkeyboard.core.clock.ClockNotifications
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.core.util.AppToast as Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.app.updates.UpdateChannel
import com.wasimaster.wmkeyboard.core.accessibility.AccessibilityEntries
import com.wasimaster.wmkeyboard.core.accessibility.KeyboardPassthrough
import com.wasimaster.wmkeyboard.core.accessibility.ScreenContextService
import com.wasimaster.wmkeyboard.core.accessibility.SystemButtonsService
import com.wasimaster.wmkeyboard.core.accessibility.SplitScreenHelperService
import com.wasimaster.wmkeyboard.ime.AppLaunchModes
import com.wasimaster.wmkeyboard.core.location.LocationAccess
import com.wasimaster.wmkeyboard.core.media.hasNotificationAccess
import com.wasimaster.wmkeyboard.core.settings.SettingsRepository

/**
 * Privacy → Permissions: every permission the app can hold, in one place.
 *
 * Each feature already asks for its own permission where the feature lives, so
 * this screen is not a request path anyone is funnelled through — it is the
 * inventory. It answers "what can this keyboard reach?" without a trip through
 * the manifest, and it is the one place a permission can be granted ahead of
 * the feature that wants it.
 *
 * Granting still runs through the same two sanctioned routes as everywhere
 * else — [rememberDisclosedPermissionRequest] for runtime permissions and
 * [rememberDisclosedSpecialAccess] for the special grants — never a bare
 * `launch()`: Play's prominent-disclosure rule applies to this screen exactly
 * as it does to the features' own rows.
 */
@Composable
internal fun PermissionsSettings(repository: SettingsRepository) {
    // The screen opens on free-standing text, which brings no spacing of its
    // own the way a group's SectionHeader does.
    Spacer(Modifier.height(12.dp))
    val locationDeclared = LocationAccess.declared(LocalContext.current)

    SettingsGroup(
        stringResource(R.string.privacy_permissions_runtime_group_title),
        info = stringResource(R.string.privacy_permissions_intro_info),
    ) {
        item {
            RuntimePermissionRow(
                R.string.privacy_permissions_mic_title,
                R.string.privacy_permissions_mic_subtitle,
                PermissionDisclosures.MICROPHONE,
            )
        }
        item {
            RuntimePermissionRow(
                R.string.privacy_permissions_camera_title,
                R.string.privacy_permissions_camera_subtitle,
                PermissionDisclosures.CAMERA,
            )
        }
        // Not in a build made with -Pwmkb.noLocation=true.
        item(visible = locationDeclared, waitsOnSetting = false) {
            RuntimePermissionRow(
                R.string.privacy_permissions_location_title,
                R.string.privacy_permissions_location_subtitle,
                PermissionDisclosures.LOCATION,
            )
        }
        item {
            RuntimePermissionRow(
                R.string.privacy_permissions_contacts_title,
                R.string.privacy_permissions_contacts_subtitle,
                PermissionDisclosures.CONTACT_NAMES,
            )
        }
        item {
            RuntimePermissionRow(
                R.string.privacy_permissions_calendar_title,
                R.string.privacy_permissions_calendar_subtitle,
                PermissionDisclosures.CALENDAR,
            )
        }
        item {
            RuntimePermissionRow(
                R.string.privacy_permissions_calendar_write_title,
                R.string.privacy_permissions_calendar_write_subtitle,
                PermissionDisclosures.CALENDAR_WRITE,
            )
        }
        // Nearby devices from Android 13; before that the row above (location) is the grant.
        item(visible = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU, waitsOnSetting = false) {
            RuntimePermissionRow(
                R.string.privacy_permissions_nearby_title,
                R.string.privacy_permissions_nearby_subtitle,
                PermissionDisclosures.NEARBY_WIFI,
            )
        }
        // Not declared in the Play build at all; see [ChannelFeatures].
        item(visible = ChannelFeatures.SCREENSHOT_CLIPS, waitsOnSetting = false) {
            RuntimePermissionRow(
                R.string.privacy_permissions_images_title,
                R.string.privacy_permissions_images_subtitle,
                PermissionDisclosures.IMAGES,
            )
        }
        // From API 29 scoped storage saves to the gallery without any
        // permission, so the row would be a switch wired to nothing.
        item(visible = Build.VERSION.SDK_INT <= Build.VERSION_CODES.P, waitsOnSetting = false) {
            RuntimePermissionRow(
                R.string.privacy_permissions_storage_title,
                R.string.privacy_permissions_storage_subtitle,
                PermissionDisclosures.STORAGE,
            )
        }
        // The file manager before Android 11; from there it is a special grant, below.
        item(visible = ChannelFeatures.FILE_MANAGER && Build.VERSION.SDK_INT < Build.VERSION_CODES.R, waitsOnSetting = false) {
            RuntimePermissionRow(
                R.string.privacy_permissions_all_files_title,
                R.string.privacy_permissions_all_files_subtitle,
                PermissionDisclosures.FILES,
            )
        }
    }

    SettingsGroup(stringResource(R.string.privacy_permissions_special_group_title)) {
        item {
            SpecialAccessRow(
                R.string.privacy_permissions_notifications_title,
                R.string.privacy_permissions_notifications_subtitle,
                SpecialAccess.NOTIFICATIONS,
                ::hasNotificationAccess,
            )
        }
        item(level = SettingLevel.STANDARD) {
            SpecialAccessRow(
                R.string.privacy_permissions_usage_title,
                R.string.privacy_permissions_usage_subtitle,
                SpecialAccess.USAGE,
                ::hasUsageAccess,
            )
        }
        item(level = SettingLevel.STANDARD) {
            SpecialAccessRow(
                R.string.privacy_permissions_overlay_title,
                R.string.privacy_permissions_overlay_subtitle,
                SpecialAccess.OVERLAY,
            ) { Settings.canDrawOverlays(it) }
        }
        item(visible = ChannelFeatures.FILE_MANAGER && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R, waitsOnSetting = false) {
            SpecialAccessRow(
                R.string.privacy_permissions_all_files_title,
                R.string.privacy_permissions_all_files_subtitle,
                SpecialAccess.ALL_FILES,
                com.wasimaster.wmkeyboard.core.files.FilePlaces::hasAccess,
            )
        }
        // The clock tool's two grants, only where Android asks for them.
        item(visible = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S, level = SettingLevel.ADVANCED, waitsOnSetting = false) {
            SpecialAccessRow(
                R.string.privacy_permissions_exact_alarms_title,
                R.string.privacy_permissions_exact_alarms_subtitle,
                SpecialAccess.EXACT_ALARMS,
                ClockEngine::canScheduleExact,
            )
        }
        item(
            visible = ChannelFeatures.CLOCK_FULL_SCREEN && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE,
            level = SettingLevel.ADVANCED,
            waitsOnSetting = false,
        ) {
            SpecialAccessRow(
                R.string.privacy_permissions_full_screen_title,
                R.string.privacy_permissions_full_screen_subtitle,
                SpecialAccess.FULL_SCREEN,
                ClockNotifications::canUseFullScreen,
            )
        }
        // The five accessibility services below as one entry in Android's
        // list. Not a stored setting: the components' enabled state is the
        // answer, so the switch reads it back on every return.
        item(visible = ChannelFeatures.GESTURE_PASSTHROUGH, level = SettingLevel.ADVANCED, waitsOnSetting = false) {
            val context = LocalContext.current
            val merged = rememberGrantState(AccessibilityEntries::isMerged)
            var shown by remember(merged) { mutableStateOf(merged) }
            ToggleSetting(
                R.string.privacy_permissions_one_entry_title,
                stringResource(R.string.privacy_permissions_one_entry_subtitle),
                shown,
                info = stringResource(R.string.privacy_permissions_one_entry_info),
                default = false,
            ) { on ->
                val carried = AccessibilityEntries.setMerged(context, on)
                shown = AccessibilityEntries.isMerged(context)
                if (!carried) {
                    // A grant was on and could not be moved: the new entry
                    // is off until the user turns it on there.
                    Toast.makeText(context, R.string.privacy_permissions_one_entry_turn_on, Toast.LENGTH_LONG).show()
                    runCatching {
                        context.startActivity(
                            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    }
                }
            }
        }
        item(visible = ChannelFeatures.GESTURE_PASSTHROUGH, level = SettingLevel.STANDARD, waitsOnSetting = false) {
            SpecialAccessRow(
                R.string.privacy_permissions_accessibility_title,
                R.string.privacy_permissions_accessibility_subtitle,
                SpecialAccess.ACCESSIBILITY,
                KeyboardPassthrough::isServiceEnabled,
            )
        }
        item(visible = ChannelFeatures.SCREEN_CONTEXT, level = SettingLevel.STANDARD, waitsOnSetting = false) {
            SpecialAccessRow(
                R.string.privacy_permissions_screen_content_title,
                R.string.privacy_permissions_screen_content_subtitle,
                SpecialAccess.SCREEN_CONTENT,
                { ScreenContextService.isEnabled(it) },
            )
        }
        item(
            visible = ChannelFeatures.SPLIT_SCREEN_HELPER && AppLaunchModes.splitHelperApplies,
            level = SettingLevel.ADVANCED,
            waitsOnSetting = false,
        ) {
            SpecialAccessRow(
                R.string.privacy_permissions_split_screen_title,
                R.string.privacy_permissions_split_screen_subtitle,
                SpecialAccess.SPLIT_SCREEN,
                { SplitScreenHelperService.isEnabled(it) },
            )
        }
        item(visible = ChannelFeatures.SYSTEM_BUTTONS, level = SettingLevel.ADVANCED, waitsOnSetting = false) {
            SpecialAccessRow(
                R.string.privacy_permissions_system_buttons_title,
                R.string.privacy_permissions_system_buttons_subtitle,
                SpecialAccess.SYSTEM_BUTTONS,
                { SystemButtonsService.isEnabled(it) },
            )
        }
        item(visible = ChannelFeatures.TOUCH_MOUSE, level = SettingLevel.ADVANCED, waitsOnSetting = false) {
            SpecialAccessRow(
                R.string.privacy_permissions_touch_mouse_title,
                R.string.privacy_permissions_touch_mouse_subtitle,
                SpecialAccess.TOUCH_MOUSE,
                { com.wasimaster.wmkeyboard.core.accessibility.TouchMouseService.isEnabled(it) },
            )
        }
        // The floating button's ringer action (#1326): silent needs it.
        item(level = SettingLevel.ADVANCED) {
            SpecialAccessRow(
                R.string.privacy_permissions_do_not_disturb_title,
                R.string.privacy_permissions_do_not_disturb_subtitle,
                SpecialAccess.DO_NOT_DISTURB,
                { it.getSystemService(android.app.NotificationManager::class.java)?.isNotificationPolicyAccessGranted == true },
            )
        }
        // Only where the app can install a new version of itself, and only
        // where Android has a per-app switch to send anyone to. Below API 26
        // it is one global setting the system installer raises by itself.
        // Drawn anywhere else, its check ends the app (#1608): Android answers
        // canRequestPackageInstalls with a SecurityException in a build that
        // does not declare the permission, and only GitHub's does.
        item(
            visible = UpdateChannel.GITHUB && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O,
            level = SettingLevel.STANDARD,
            waitsOnSetting = false,
        ) {
            SpecialAccessRow(
                R.string.privacy_permissions_install_updates_title,
                R.string.privacy_permissions_install_updates_subtitle,
                SpecialAccess.INSTALL_UPDATES,
            ) { it.packageManager.canRequestPackageInstalls() }
        }
    }

    // Shizuku or root: F-Droid and GitHub builds only, nothing in Play's.
    ShellFeaturesGroup(repository)

    SettingsGroup(
        stringResource(R.string.privacy_permissions_install_group_title),
        info = stringResource(R.string.privacy_permissions_footer_info),
        level = SettingLevel.ADVANCED,
    ) {
        // The offline build never asks for it, so there is nothing to show.
        item(visible = !OfflineBuild.isThisBuild, waitsOnSetting = false) {
            InstallPermissionRow(
                R.string.privacy_permissions_internet_title,
                R.string.privacy_permissions_internet_subtitle,
            )
        }
        item {
            InstallPermissionRow(
                R.string.privacy_permissions_network_state_title,
                R.string.privacy_permissions_network_state_subtitle,
            )
        }
        item {
            InstallPermissionRow(
                R.string.privacy_permissions_vibrate_title,
                R.string.privacy_permissions_vibrate_subtitle,
            )
        }
        item {
            InstallPermissionRow(
                R.string.privacy_permissions_biometric_title,
                R.string.privacy_permissions_biometric_subtitle,
            )
        }
        // The Play build declares no ring service; see ChannelFeatures.
        item(visible = ChannelFeatures.CLOCK_RING_SERVICE, waitsOnSetting = false) {
            InstallPermissionRow(
                R.string.privacy_permissions_clock_ring_title,
                R.string.privacy_permissions_clock_ring_subtitle,
            )
        }
    }

}

/** The app's own page in system Settings, where a granted permission can be taken back. */
private fun appDetailsIntent(context: Context) =
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
        .setData("package:${context.packageName}".toUri())

/**
 * One runtime permission: state on the right, the feature it unlocks
 * underneath. Not granted leads into the disclosure-then-request flow; granted
 * leads to the app's system settings page, the only place a grant can be
 * taken back.
 */
@Composable
private fun RuntimePermissionRow(
    @StringRes title: Int,
    @StringRes subtitle: Int,
    disclosure: PermissionDisclosure,
) {
    val context = LocalContext.current
    // Re-read on every return to the foreground: both directions of a change
    // happen on system screens this row sends the user to.
    val granted = rememberGrantState {
        ContextCompat.checkSelfPermission(it, disclosure.permission) ==
            PackageManager.PERMISSION_GRANTED
    }
    val request = rememberDisclosedPermissionRequest(disclosure) {
        // Nothing to flip: the features watch the permission itself, and the
        // row re-reads it on resume.
    }
    NavRow(
        title,
        stringResource(subtitle),
        value = statusLabel(granted),
    ) {
        if (granted) {
            runCatching { context.startActivity(appDetailsIntent(context)) }
        } else {
            request()
        }
    }
}

/**
 * One special-access grant. These live on their own system screens, so the row
 * always goes through the disclosure and then out to the switch — including
 * when granted, since that same screen is where it is turned off.
 */
@Composable
private fun SpecialAccessRow(
    @StringRes title: Int,
    @StringRes subtitle: Int,
    access: SpecialAccess,
    check: (Context) -> Boolean,
) {
    val granted = rememberGrantState(check)
    val open = rememberDisclosedSpecialAccess(access)
    NavRow(
        title,
        stringResource(subtitle),
        value = statusLabel(granted),
    ) { open() }
}

/**
 * A permission Android hands out with the install. Nothing to press: it cannot
 * be asked for, and it cannot be given back. The row exists so the inventory
 * is complete — a reader of this screen should not need the manifest to learn
 * the app can reach the network.
 */
@Composable
private fun InstallPermissionRow(@StringRes title: Int, @StringRes subtitle: Int) {
    WmRow(
        title = stringResource(title),
        subtitle = stringResource(subtitle),
        icon = SettingsRowIcons[title],
        highlightKey = title,
        trailing = {
            Text(
                stringResource(R.string.privacy_permissions_status_install),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
    )
}

@Composable
private fun statusLabel(granted: Boolean): String = stringResource(
    if (granted) {
        R.string.privacy_permissions_status_granted
    } else {
        R.string.privacy_permissions_status_not_granted
    },
)
