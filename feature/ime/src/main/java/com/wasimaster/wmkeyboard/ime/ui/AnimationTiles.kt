package com.wasimaster.wmkeyboard.ime.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wasimaster.wmkeyboard.core.settings.BoardMotion
import com.wasimaster.wmkeyboard.core.settings.KeyPopupMotion
import com.wasimaster.wmkeyboard.core.settings.PanelMotionStyle
import com.wasimaster.wmkeyboard.core.settings.RandomKeyPopupMotions
import com.wasimaster.wmkeyboard.core.settings.RandomLayerMotions
import com.wasimaster.wmkeyboard.core.settings.RandomOpeningMotions
import com.wasimaster.wmkeyboard.core.settings.RandomPanelMotions
import com.wasimaster.wmkeyboard.core.settings.RandomSuggestionMotions
import com.wasimaster.wmkeyboard.core.settings.SuggestionMotion
import com.wasimaster.wmkeyboard.core.theme.KeyPressMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.PI
import kotlin.math.cos

/*
 * The small moving tiles of Appearance > Animations: each plays one of the
 * optional animations (#1860) on a toy keyboard, through the arithmetic the
 * keyboard itself plays it with ([KeyPose], [wordPose], [popupPose] and
 * [panelPose]), at the speed it will run at. The opening plays without the
 * moment it holds on the keyboard, which is there for the window's own slide.
 */

/**
 * One tile's clock: it plays the tile once, rests, and plays it again. Each
 * tile has its own, so a tap starts that tile over and no other (#1860).
 * Between plays it asks for no frames, and a tile reads it only while
 * drawing, so a page of them costs little more than its drawing.
 */
@Stable
class AnimationTileClock internal constructor() {
    /** Since this play began; far past the end of everything while it rests. */
    internal var ms by mutableFloatStateOf(RESTING_MS)

    /** Whether the tile holds a picture instead of playing. */
    internal var still by mutableStateOf(false)
    internal var plays by mutableIntStateOf(0)

    /** How many times it has played, on its own or after a tap. */
    internal var rounds by mutableIntStateOf(0)

    /** What a Random tile plays this time: the ones it picks from, one after the other, so all of them are seen. */
    internal fun <T> turnOf(motions: List<T>): T = motions[rounds % motions.size]

    /** Plays the tile from its beginning now, for a tile that was just tapped. */
    fun replay() {
        plays++
    }
}

/**
 * An [AnimationTileClock], running while [animate]. Otherwise it holds the
 * tile still, and a tap ([AnimationTileClock.replay]) plays it once: that is
 * a motion asked for.
 */
@Composable
fun rememberAnimationTileClock(animate: Boolean): AnimationTileClock {
    val clock = remember { AnimationTileClock() }
    LaunchedEffect(clock, animate) {
        clock.still = !animate
        clock.ms = RESTING_MS
        val tapped = clock.plays
        snapshotFlow { clock.plays }.collectLatest { plays ->
            if (!animate && plays == tapped) return@collectLatest
            try {
                do {
                    clock.still = false
                    val from = withFrameMillis { it }
                    clock.rounds++
                    clock.ms = 0f
                    while (clock.ms < PLAY_MS) withFrameMillis { clock.ms = (it - from).toFloat() }
                    clock.ms = RESTING_MS
                    if (animate) delay(REST_BETWEEN_MS)
                } while (animate)
            } finally {
                clock.ms = RESTING_MS
                clock.still = !animate
            }
        }
    }
    return clock
}

private const val RESTING_MS = 1_000_000f

/** Past the end of the slowest animation at half speed. */
private const val PLAY_MS = 1500f
private const val REST_BETWEEN_MS = 900L

/** How far along something that takes [durationMs] at its own pace is, starting [waitMs] late. */
private fun AnimationTileClock.along(durationMs: Int, speed: Float, waitMs: Int = 0): Float =
    if (durationMs <= 0) 1f else ((ms * speed - waitMs) / durationMs).coerceIn(0f, 1f)

/** The keys of a small board coming in with [picked]: as the keyboard opens, or as it changes layer. */
@Composable
fun BoardMotionTile(
    picked: BoardMotion,
    opening: Boolean,
    speed: Float,
    clock: AnimationTileClock,
    colors: SwatchColors,
    modifier: Modifier = Modifier,
) {
    val style = when {
        picked != BoardMotion.RANDOM -> picked
        opening -> clock.turnOf(RandomOpeningMotions)
        else -> clock.turnOf(RandomLayerMotions)
    }
    val duration = boardMotionMs(style, opening)
    val pose = remember { KeyPose() }
    TileFrame(colors, modifier) {
        Canvas(Modifier.matchParentSize()) {
            // The motion's own milliseconds, as the keyboard counts them.
            val ms = clock.along(duration, speed) * duration
            // A dp here is smaller than on the keyboard, as the board is.
            val dp = density * TOY_SCALE
            toyBoard { key, accented -> drawToyKey(key, accented, colors, pose, style, ms, opening, boardRect(), dp) }
        }
    }
}

/** Three words of a suggestion strip coming in with [picked]. */
@Composable
fun SuggestionMotionTile(
    picked: SuggestionMotion,
    words: List<String>,
    speed: Float,
    clock: AnimationTileClock,
    colors: SwatchColors,
    modifier: Modifier = Modifier,
) {
    val style = if (picked == SuggestionMotion.RANDOM) clock.turnOf(RandomSuggestionMotions) else picked
    TileFrame(colors, modifier) {
        Row(
            modifier = Modifier.align(Alignment.Center).fillMaxWidth().padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            words.forEachIndexed { index, word ->
                Text(
                    word,
                    color = Color(colors.keyText.toInt()),
                    fontSize = 12.sp,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.graphicsLayer {
                        wordPose(style, clock.along(wordMs(style), speed, wordWaitMs(index)), index)
                    },
                )
            }
        }
    }
}

/**
 * A key pressed and let go with [picked], between two it is or is not shared
 * with. Null is the theme's own, or with [random] a different one each time.
 */
@Composable
fun KeyPressMotionTile(
    picked: KeyPressMotion?,
    random: Boolean,
    strength: Float,
    clock: AnimationTileClock,
    colors: SwatchColors,
    modifier: Modifier = Modifier,
) {
    val motion = if (random) clock.turnOf(KeyPressMotion.entries) else picked
    TileFrame(colors, modifier) {
        Row(Modifier.align(Alignment.Center), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            for (index in 0 until 3) {
                // Only the sink reaches past the key under the finger.
                val share = if (index == 1) 1f else if (motion == KeyPressMotion.SINK) 0.4f else 0f
                Box(
                    Modifier
                        .graphicsLayer {
                            if (motion == null || share == 0f) return@graphicsLayer
                            val d = if (clock.still) 1f else dipEnvelope(clock.ms.toLong(), TILE_HOLD_MS, TILE_WOBBLE)
                            if (d != 0f) pressMotion(motion, d * share * strength, 0.6f)
                        }
                        .size(width = 22.dp, height = 28.dp)
                        .background(
                            Color((if (index == 1 && motion != null) colors.accent else colors.key).toInt()),
                            RoundedCornerShape(TILE_KEY_RADIUS_DP.dp),
                        ),
                )
            }
        }
    }
}

/** The bubble over a pressed key opening with [picked]. */
@Composable
fun KeyPopupMotionTile(
    picked: KeyPopupMotion,
    speed: Float,
    clock: AnimationTileClock,
    colors: SwatchColors,
    modifier: Modifier = Modifier,
) {
    val style = if (picked == KeyPopupMotion.RANDOM) clock.turnOf(RandomKeyPopupMotions) else picked
    TileFrame(colors, modifier) {
        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Box(
                Modifier
                    .graphicsLayer {
                        if (clock.still || clock.ms < TILE_SHOWN_MS) {
                            popupPose(style, clock.along(popupMs(style), speed))
                        } else {
                            alpha = 0f
                        }
                    }
                    .size(width = 26.dp, height = 28.dp)
                    .background(Color(colors.accent.toInt()), RoundedCornerShape(7.dp)),
            )
            Box(
                Modifier
                    .size(width = 22.dp, height = 20.dp)
                    .background(Color(colors.key.toInt()), RoundedCornerShape(TILE_KEY_RADIUS_DP.dp)),
            )
        }
    }
}

/** A panel opening over a small board with [picked], or at once with null. */
@Composable
fun PanelMotionTile(
    picked: PanelMotionStyle?,
    speed: Float,
    clock: AnimationTileClock,
    colors: SwatchColors,
    modifier: Modifier = Modifier,
) {
    val style = if (picked == PanelMotionStyle.RANDOM) clock.turnOf(RandomPanelMotions) else picked
    val pose = remember { KeyPose() }
    TileFrame(colors, modifier) {
        Canvas(Modifier.matchParentSize()) {
            toyBoard { key, accented ->
                drawToyKey(key, accented, colors, pose, BoardMotion.OFF, 0f, opening = false, boardRect(), density)
            }
        }
        Box(
            Modifier
                .matchParentSize()
                .graphicsLayer {
                    if (!clock.still && clock.ms >= TILE_SHOWN_MS) {
                        alpha = 0f
                        return@graphicsLayer
                    }
                    val p = EmphasizedDecelerate.transform(clock.along(PanelOpenMs, speed))
                    when {
                        style == null || p >= 1f -> Unit
                        // Out of a button in the corner.
                        style == PanelMotionStyle.GROW ->
                            panelGrow(Rect(Offset(6.dp.toPx(), 0f), Size(12.dp.toPx(), 10.dp.toPx())), p)
                        else -> panelPose(style, p)
                    }
                }
                .padding(5.dp)
                .background(Color(colors.accent.toInt()), RoundedCornerShape(8.dp)),
        )
    }
}

@Composable
private fun TileFrame(colors: SwatchColors, modifier: Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(72.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(colors.board.toInt())),
        content = content,
    )
}

/** The widths of the keys in each row of the toy board, in tenths of it. The last row has a spacebar. */
private val TOY_ROWS = listOf(
    floatArrayOf(1.25f, 1.25f, 1.25f, 1.25f, 1.25f, 1.25f, 1.25f, 1.25f),
    floatArrayOf(1.43f, 1.43f, 1.43f, 1.43f, 1.43f, 1.43f, 1.42f),
    floatArrayOf(1.25f, 1.25f, 1.25f, 1.25f, 1.25f, 1.25f, 1.25f, 1.25f),
    floatArrayOf(1.8f, 1.2f, 4f, 1.2f, 1.8f),
)

private fun DrawScope.boardRect(): Rect {
    val pad = 6.dp.toPx()
    return Rect(pad, pad, size.width - pad, size.height - pad)
}

/** Calls [each] with every key of a board filling the tile, and whether it is the one in the accent colour. */
private inline fun DrawScope.toyBoard(each: (key: Rect, accented: Boolean) -> Unit) {
    val board = boardRect()
    val gap = 2.dp.toPx()
    val rowHeight = board.height / TOY_ROWS.size
    TOY_ROWS.forEachIndexed { row, widths ->
        var left = board.left
        widths.forEachIndexed { index, width ->
            val right = left + board.width * width / 10f
            val top = board.top + row * rowHeight
            each(
                Rect(left + gap / 2, top + gap / 2, right - gap / 2, top + rowHeight - gap / 2),
                row == TOY_ROWS.lastIndex && index == widths.lastIndex,
            )
            left = right
        }
    }
}

private fun DrawScope.drawToyKey(
    key: Rect,
    accented: Boolean,
    colors: SwatchColors,
    pose: KeyPose,
    style: BoardMotion,
    ms: Float,
    opening: Boolean,
    board: Rect,
    dp: Float,
) {
    pose.set(style, ms, opening, key, board, dp)
    if (pose.alpha <= 0f) return
    val pivot = Offset(key.left + key.width * pose.pivotX, key.top + key.height * pose.pivotY)
    withTransform({
        translate(pose.shiftX, pose.shiftY)
        if (pose.turnZ != 0f) rotate(pose.turnZ, pivot)
        // Flat, a key turned away from the eye is a narrower key.
        scale(pose.scaleX * narrowed(pose.turnY), pose.scaleY * narrowed(pose.turnX), pivot)
    }) {
        drawRoundRect(
            Color((if (accented) colors.accent else colors.key).toInt()),
            key.topLeft,
            key.size,
            CornerRadius(2.5f.dp.toPx()),
            alpha = pose.alpha.coerceIn(0f, 1f),
        )
    }
}

/** How much smaller the toy board is than a keyboard, for the distances its keys move. */
private const val TOY_SCALE = 0.35f

private fun narrowed(degrees: Float): Float = if (degrees == 0f) 1f else cos(degrees * PI.toFloat() / 180f)

private const val TILE_KEY_RADIUS_DP = 6f

/** How long a tile's key is held, and how much it rings back. */
private const val TILE_HOLD_MS = 200L
private const val TILE_WOBBLE = 0.5f

/** How long a tile's popup or panel stays up in each play. */
private const val TILE_SHOWN_MS = 1200f
