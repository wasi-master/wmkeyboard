package com.wasimaster.wmkeyboard.docshots

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.wasimaster.wmkeyboard.app.MainActivity
import com.wasimaster.wmkeyboard.app.SettingsHighlight
import com.wasimaster.wmkeyboard.core.settings.SettingLinkMode
import com.wasimaster.wmkeyboard.core.settings.SettingsDepth
import com.wasimaster.wmkeyboard.core.settings.SettingsRepository
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Help pictures of the settings app itself, for the settings that change how
 * its own screens look: the row icons, the favourites star, how deep a screen
 * goes. The keyboard's pictures are [HelpShots]'; these open [MainActivity] on
 * a route instead, and leave the same files for tools/helpvisuals/build.py,
 * which cuts each pair to the rows that differ.
 *
 * Run under the same flags as [HelpShots], with `--tests "*HelpScreens*"`.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w393dp-h851dp-normal-long-notround-any-440dpi-keyshidden-nonav")
class HelpScreens(
    private val visual: HelpScreen,
    private val index: Int,
    private val dark: Boolean,
    @Suppress("unused") private val name: String,
) {

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{3}")
        fun frames(): List<Array<Any>> {
            val only = shotFilter("wmkb.helpShots.only") ?: return emptyList()
            val all: List<Array<Any>> = ALL_HELP_SCREENS
                .filter { only(it.key) }
                .flatMap { visual ->
                    visual.frames.indices.flatMap { index ->
                        shotModes().map { dark ->
                            arrayOf(visual, index, dark, "${visual.key} $index ${if (dark) "dark" else "light"}")
                        }
                    }
                }
            return shotsToRun(all) { (visual, index, dark) -> frameBase((visual as HelpScreen).key, index as Int, dark as Boolean) }
        }
    }

    @get:Rule
    val compose = createEmptyComposeRule()

    @Test
    fun capture() {
        val base = frameBase(visual.key, index, dark)
        val dir = base.parentFile!!
        dir.mkdirs()
        dir.listFiles { file -> file.name.startsWith("$index.") }?.forEach { it.delete() }
        claim(base)
        val app = ApplicationProvider.getApplicationContext<Application>()
        prepareDevice(app)
        tolerateBusyScreens(compose)
        RuntimeEnvironment.setQualifiers(if (dark) "+night" else "+notnight")
        SettingsHighlight.clear()
        SettingsHighlight.hold = true
        val repo = SettingsRepository(app)
        val frame = visual.frames[index]
        runBlocking {
            repo.clearAllPreferences()
            // Past onboarding, or every link lands on the welcome screen.
            repo.setOnboardingDone(true)
            frame.seed(Seed(repo, app))
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("wmkeyboard://settings/${frame.route}" + frame.setting?.let { "?setting=$it" }.orEmpty()))
            .setClass(app, MainActivity::class.java)
        androidx.test.espresso.IdlingPolicies.setMasterPolicyTimeout(8, java.util.concurrent.TimeUnit.SECONDS)
        androidx.test.espresso.IdlingPolicies.setIdlingResourceTimeout(8, java.util.concurrent.TimeUnit.SECONDS)
        ActivityScenario.launch<android.app.Activity>(intent).use {
            val steps = SettingsSteps(compose)
            try {
                steps.settle(first = true)
                if (frame.setting != null) steps.ringHighlight()
                frame.steps(steps)
                steps.settle()
            } catch (failure: Throwable) {
                runCatching { captureScreenRoboImage("${base.path}.fail.png") }
                File("${base.path}.fail.txt").writeText(failure.stackTraceToString().take(6000))
                throw failure
            }
            captureScreenRoboImage("${base.path}.png")
            File("${base.path}.json").writeText(
                buildString {
                    append("{\n")
                    append("  \"key\": \"${visual.key}\",\n")
                    append("  \"kind\": \"${visual.kind}\",\n")
                    append("  \"crop\": \"${visual.crop.id}\",\n")
                    append("  \"above\": 0,\n")
                    append("  \"frames\": ${visual.frames.size},\n")
                    append("  \"label\": ${frame.label?.let { "\"$it\"" } ?: "null"},\n")
                    // The whole screen is the "keyboard" here: the cut looks for the difference in all of it.
                    append("  \"keyboardTop\": 0,\n")
                    append("  \"keyboardHeight\": 0,\n")
                    steps.ring?.let { append("  \"rows\": [${it.left}, ${it.top}, ${it.right}, ${it.bottom}],\n") }
                    append("  \"durations\": []\n")
                    append("}\n")
                },
            )
        }
        SettingsHighlight.clear()
        resetFakes()
    }
}

/**
 * One picture of a settings screen: the route it opens, the state it opens in,
 * and what to do once there (a tap that opens a dialog, a scroll to a row).
 */
class HelpScreenFrame(
    val label: String?,
    val route: String,
    val seed: suspend Seed.() -> Unit = {},
    val steps: Steps.() -> Unit = {},
    /** The title resource of a row or group to scroll to, and to cut to under [HelpCrop.ROWS]. */
    val setting: String? = null,
)

/** A settings-app help visual for the setting whose title resource is named [key]. */
class HelpScreen(
    val key: String,
    val kind: String,
    val frames: List<HelpScreenFrame>,
    /** [HelpCrop.DIFF], [HelpCrop.SCREEN], or [HelpCrop.ROWS] for the frame's setting and what its steps ringed. */
    val crop: HelpCrop = HelpCrop.DIFF,
) {
    override fun toString(): String = key
}

/** [route] with [set] called with false and with true. */
internal fun screenToggle(
    key: String,
    route: String,
    base: suspend Seed.() -> Unit = {},
    steps: Steps.() -> Unit = {},
    crop: HelpCrop = HelpCrop.DIFF,
    setting: String? = null,
    set: suspend SettingsRepository.(Boolean) -> Unit,
) = HelpScreen(
    key, HelpShot.COMPARE,
    listOf(
        HelpScreenFrame("common_off", route, seed = { base(); repo.set(false) }, steps = steps, setting = setting),
        HelpScreenFrame("common_on", route, seed = { base(); repo.set(true) }, steps = steps, setting = setting),
    ),
    crop,
)

/** One picture of the screen at [route]: the whole of it, or with [HelpCrop.ROWS] the rows [steps] ringed. */
internal fun screenStill(
    key: String,
    route: String,
    seed: suspend Seed.() -> Unit = {},
    setting: String? = null,
    crop: HelpCrop = if (setting == null) HelpCrop.SCREEN else HelpCrop.ROWS,
    steps: Steps.() -> Unit = {},
) = HelpScreen(key, HelpShot.STILL, listOf(HelpScreenFrame(null, route, seed, steps, setting)), crop)

val HELP_SCREENS: List<HelpScreen> = listOf(
    screenToggle("accessibility_row_icons_title", "typing") { setSettingsRowIcons(it) },
    screenToggle("favourites_button_title", "typing") { setFavouritesButton(it) },
    screenToggle("toolai_hub_chat_button_everywhere_title", "typing") { setAiChatButtonEverywhere(it) },
    screenToggle("settings_switched_off_rows_title", "typing/gestures/glide") { setSwitchedOffRows(it) },
    screenToggle("settings_hidden_rows_title", "typing", base = { repo.setSettingsDepth(SettingsDepth.SIMPLE) }) { setHiddenSettingsRows(it) },
    HelpScreen(
        "settings_depth_title", HelpShot.GALLERY,
        listOf(
            HelpScreenFrame("settings_depth_simple", "keypress/haptics", seed = { repo.setHapticFeedback(true); repo.setSettingsDepth(SettingsDepth.SIMPLE) }),
            HelpScreenFrame("settings_depth_standard", "keypress/haptics", seed = { repo.setHapticFeedback(true); repo.setSettingsDepth(SettingsDepth.STANDARD) }),
            HelpScreenFrame("settings_depth_everything", "keypress/haptics", seed = { repo.setHapticFeedback(true); repo.setSettingsDepth(SettingsDepth.EVERYTHING) }),
        ),
    ),
    HelpScreen(
        "about_setting_links_title", HelpShot.GALLERY,
        listOf(
            HelpScreenFrame("common_off", "accessibility", seed = { repo.setSettingLinks(SettingLinkMode.OFF) }),
            HelpScreenFrame("about_setting_links_button", "accessibility", seed = { repo.setSettingLinks(SettingLinkMode.BUTTON) }),
        ),
    ),
)
