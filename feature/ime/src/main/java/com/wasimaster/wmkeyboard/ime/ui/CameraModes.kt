package com.wasimaster.wmkeyboard.ime.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wasimaster.wmkeyboard.core.settings.ToolbarTool
import com.wasimaster.wmkeyboard.core.settings.isSupportedTool
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.ime.KeyboardUiState
import com.wasimaster.wmkeyboard.ime.PanelMode
import com.wasimaster.wmkeyboard.ime.R
import com.wasimaster.wmkeyboard.ime.ui.kit.KitIconButton

/**
 * The camera's modes (#1156): the photo camera and the three scanners, each
 * still a tool of its own, reached from one another by a rail down the side.
 * [panel] is the panel the mode is; the document scanner has none here, since
 * its tool decides between Google's full-screen scanner and the built-in one
 * in the keyboard ([PanelMode.DOC_SCAN]), so the rail goes through the tool.
 */
internal enum class CameraMode(val tool: ToolbarTool, val panel: PanelMode?) {
    PHOTO(ToolbarTool.CAMERA, PanelMode.CAMERA),
    QR(ToolbarTool.QR_SCAN, PanelMode.QR_SCAN),
    TEXT(ToolbarTool.OCR, PanelMode.OCR),
    DOCUMENT(ToolbarTool.DOC_SCAN, null),
    ;

    companion object {
        /**
         * The modes the rail offers: those whose tool this build has and the
         * user has not turned off. The mode on screen always stays, so the
         * rail never loses the place it is showing.
         */
        fun available(
            enabled: Collection<ToolbarTool>,
            current: CameraMode,
            supported: (ToolbarTool) -> Boolean = ::isSupportedTool,
        ): List<CameraMode> = entries.filter { it == current || (it.tool in enabled && supported(it.tool)) }
    }
}

/**
 * Whether the rail goes over the camera now: the setting is on, the panel is
 * the plain camera or scanner rather than one opened on a clip's picture or
 * from search for a photo, and there is somewhere else to go.
 */
internal fun cameraModeRailShown(state: KeyboardUiState, modes: List<CameraMode>): Boolean =
    state.settings.camera.modeRail && !state.cameraSearchOnly && state.cameraImage == null &&
        state.ocrImage == null && modes.size > 1

/**
 * What the panel under the rail needs of it. Each is a count, so one screen
 * taking over from another never leaves the rail as the first one wanted it.
 */
@Stable
internal class CameraRailNeeds {
    /** Screens with no camera on them, such as a photo just taken or a download to start. */
    var hidden by mutableIntStateOf(0)

    /** The line over the shutter row that says what the location stamp will. */
    var stamp by mutableIntStateOf(0)
}

private val LocalCameraRail = staticCompositionLocalOf<CameraRailNeeds?> { null }

/**
 * Takes the rail away while this is on screen. A photo just taken and what a
 * scanner read have their own buttons down the right edge, under the rail,
 * and a scanner still waiting for its download has its words there.
 */
@Composable
internal fun HideCameraRail() {
    val rail = LocalCameraRail.current ?: return
    DisposableEffect(rail) {
        rail.hidden++
        onDispose { rail.hidden-- }
    }
}

/** Keeps the rail above the location stamp's line while this is on screen. */
@Composable
internal fun KeepCameraRailAboveStamp() {
    val rail = LocalCameraRail.current ?: return
    DisposableEffect(rail) {
        rail.stamp++
        onDispose { rail.stamp-- }
    }
}

/**
 * [content], the panel of the [current] mode, with the mode rail over it
 * while its camera is on screen ([HideCameraRail]): down its right edge, or
 * across its bottom where it's too short ([cameraRailPlace]). A tap on a panel
 * mode opens that panel in place of this one; a tap on Document starts the
 * document scanner through [onTool], the same way its own tool does.
 *
 * Without the camera permission every mode shows the same request for it in
 * words across the panel, which the rail stood over, so it waits for the grant.
 */
@Composable
internal fun CameraModeHost(
    state: KeyboardUiState,
    current: CameraMode,
    onPanelChange: (PanelMode) -> Unit,
    onTool: (ToolbarTool) -> Unit,
    content: @Composable () -> Unit,
) {
    val modes = CameraMode.available(state.settings.enabledTools, current)
    if (!cameraModeRailShown(state, modes)) {
        content()
        return
    }
    val feedback = LocalKeyPressFeedback.current
    val buttons: @Composable () -> Unit = {
        for (mode in modes) {
            val label = if (mode == CameraMode.PHOTO) {
                stringResource(R.string.ime_camera_mode_photo)
            } else {
                stringResource(toolLabelRes(mode.tool))
            }
            val on = mode == current
            KitIconButton(
                toolIcon(mode.tool),
                label,
                onClick = click@{
                    if (on) return@click
                    feedback()
                    val panel = mode.panel
                    if (panel != null) onPanelChange(panel) else onTool(mode.tool)
                },
                modifier = Modifier.semantics { selected = on },
                size = ModeButton,
                tint = if (on) Color.Black else Color.White,
                fill = if (on) Color.White.copy(alpha = 0.9f) else Color.Transparent,
            )
        }
    }
    val rail = Modifier
        .clip(RoundedCornerShape(20.dp))
        .background(Color.Black.copy(alpha = 0.35f))
        .padding(RailGap)
    val needs = remember { CameraRailNeeds() }
    val context = LocalContext.current
    var permitted by remember { mutableStateOf(hasCameraPermission(context)) }
    PermissionRecheck { permitted = hasCameraPermission(context) }
    Box {
        CompositionLocalProvider(LocalCameraRail provides needs) { content() }
        if (permitted && needs.hidden == 0) {
            // As big as the panel and no bigger. The constraints of the box
            // around both are all the room there is, not the panel's height:
            // by them the rail always fitted standing up, and with the space
            // kept around it, it made a short panel taller and stood over the
            // lens button (#1457).
            BoxWithConstraints(Modifier.matchParentSize()) {
                val stampLine = with(LocalDensity.current) { STAMP_LINE_SP.sp.toDp() } + StampPadding
                val clear = if (needs.stamp > 0) StampBottom + stampLine + RailGap else RailBottomClearance
                // The photo camera stops at the keys, and the scanners reach up
                // over the toolbar's row as well. Asked about its own height
                // each time, the rail stood up on one and lay down on the
                // other on the same phone (#1457), so the shorter of them
                // answers for all four.
                val photoHeight = keyRowsHeight(state).coerceAtMost(maxHeight)
                val stamped = state.settings.camera.locationStamp && ToolbarTool.LOCATION in state.settings.enabledTools
                val photoClear = if (stamped) {
                    StampBottom + stampLine + RailGap
                } else {
                    RailBottomClearance
                }
                val place = cameraRailPlace(
                    maxHeight,
                    modes.size,
                    clear,
                    shortest = if (current == CameraMode.PHOTO) maxHeight else photoHeight - (photoClear - clear),
                )
                if (place.upright) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 8.dp, top = RailTopClearance, bottom = place.bottom)
                            .then(rail),
                        verticalArrangement = Arrangement.spacedBy(RailGap),
                    ) { buttons() }
                } else {
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = place.bottom)
                            .then(rail),
                        horizontalArrangement = Arrangement.spacedBy(RailGap),
                    ) { buttons() }
                }
            }
        }
    }
}

/** How the rail goes over a panel: [upright] or lying down, [bottom] clear under it. */
internal data class CameraRailPlace(val upright: Boolean, val bottom: Dp)

/**
 * Where a rail of [count] modes goes on a panel [height] tall. It stays clear
 * of the buttons along the top and of [clear] along the bottom, the shutter
 * row and anything above that. Where the band between them is too short for
 * it standing up, it lies down on the bottom of the band, and on a panel too
 * short for even that it stays on the panel.
 *
 * [shortest] is the height the standing up is judged by, for a panel taller
 * than another mode's: the rail goes the same way on all of them.
 */
internal fun cameraRailPlace(height: Dp, count: Int, clear: Dp, shortest: Dp = height): CameraRailPlace {
    val tall = (ModeButton + RailGap) * count + RailGap
    val upright = shortest - RailTopClearance - clear >= tall
    val lying = ModeButton + RailGap * 2
    return CameraRailPlace(upright, if (upright) clear else clear.coerceAtMost(height - lying).coerceAtLeast(0.dp))
}

/**
 * The scanners' buttons along the bottom of the viewfinder, laid out as the
 * photo camera's are: the light at the [start], the [shutter] in the middle,
 * and the picture button at the [end]. Each side keeps to its half, so a long
 * name on one never reaches the shutter.
 */
@Composable
internal fun BoxScope.ScannerControlRow(
    start: @Composable RowScope.() -> Unit,
    end: @Composable RowScope.() -> Unit,
    shutter: @Composable () -> Unit = {},
) {
    Row(
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f).padding(end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            content = start,
        )
        Box(Modifier.size(54.dp), contentAlignment = Alignment.Center) { shutter() }
        Row(
            modifier = Modifier.weight(1f).padding(start = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            content = end,
        )
    }
}

private val ModeButton = 34.dp

/** Between two modes, round them, and over the stamp's line. */
private val RailGap = 3.dp

/** The camera's own buttons along the top edge of the viewfinder. */
private val RailTopClearance = 52.dp

/** The shutter row along the bottom edge. */
private val RailBottomClearance = 68.dp

/** How far up the panel the stamp's line starts; it clears the shutter row. */
internal val StampBottom = 74.dp

/** Above and below the stamp's line together, and the height of its line. */
private val StampPadding = 8.dp
private const val STAMP_LINE_SP = 24
