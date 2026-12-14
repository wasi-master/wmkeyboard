package com.wasimaster.wmkeyboard.ime.ui

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.wasimaster.wmkeyboard.core.theme.KeyShapeKind
import com.wasimaster.wmkeyboard.core.theme.PRESSED_HIGHLIGHT_WIDTH_RANGE
import com.wasimaster.wmkeyboard.core.theme.ThemeSpec
import com.wasimaster.wmkeyboard.core.theme.pressedKeyLook

/**
 * The active theme's held-key look (#1855), resolved from `PressedKeySpec`:
 * the shape a key takes while held, null for its own, and the highlight that
 * shows round it, null for none.
 */
@Immutable
internal data class KbPressedKey(
    val shape: KeyShapeKind?,
    val highlight: Color?,
    val highlightWidthDp: Float,
)

/**
 * The held-key look, provided by [KeyboardThemeProvider] beside
 * [LocalPopupHighlight] and for the same reason: [KbTheme] has no room for
 * another field. Null on a theme whose keys only change colour under a finger.
 */
internal val LocalPressedKey = staticCompositionLocalOf<KbPressedKey?> { null }

/** The held-key look of [spec], the theme on screen; null for none. */
internal fun pressedKeyOf(spec: ThemeSpec?): KbPressedKey? = spec?.pressedKeyLook?.let {
    KbPressedKey(
        shape = it.shapeKind,
        highlight = it.highlight?.let { argb -> Color(argb.toInt()) },
        highlightWidthDp = it.highlightWidthDp.coerceIn(PRESSED_HIGHLIGHT_WIDTH_RANGE),
    )
}

/**
 * How wide a key's border is, in dp: the theme's, and for a key with a border
 * colour of its own at least 1.5, since the theme may have none.
 */
internal fun faceBorderWidthDp(visual: KeyVisual, kb: KbTheme): Float =
    if (visual.borderColor != null) maxOf(kb.keyBorderWidthDp, 1.5f) else kb.keyBorderWidthDp

/** The outline of this, as a path to clip with. */
private fun Outline.toPath(): Path = Path().also { it.addOutline(this) }

/**
 * What one key draws while it is held, prepared for its size in the draw
 * cache. It stands in for the whole resting face, pane of glass and material
 * included: those are cut to the resting shape and would stick out from under
 * the held one.
 */
internal class PressedKeyPaint private constructor(
    private val resting: Outline,
    private val held: Outline,
    private val heldPath: Path,
    private val inset: Float,
    private val fill: Color,
    private val highlight: Color?,
    private val texture: KeyTexturePaint?,
    private val textureOpacity: Float,
    private val border: Color?,
    private val borderStroke: Stroke,
) {
    fun draw(scope: DrawScope) = with(scope) {
        // Round the held shape only: under a see-through pressed colour the
        // highlight would otherwise show through and tint it.
        if (highlight != null) {
            translate(inset, inset) {
                clipPath(heldPath, ClipOp.Difference) {
                    translate(-inset, -inset) { drawOutline(resting, highlight) }
                }
            }
        }
        translate(inset, inset) {
            drawOutline(held, fill)
            texture?.draw(this, textureOpacity)
            if (border != null) clipPath(heldPath) { drawPath(heldPath, border, style = borderStroke) }
        }
    }

    companion object {
        /**
         * [look] on a key of [size] whose resting outline is [resting]. [shape]
         * is the held shape, [fill] the key's pressed colour, [texture] its
         * picture while held, and [border] the key's own border, which follows
         * the held shape.
         */
        @Suppress("LongParameterList")
        fun of(
            look: KbPressedKey,
            shape: Shape,
            resting: Outline,
            size: Size,
            layoutDirection: LayoutDirection,
            density: Density,
            fill: Color,
            textures: KeyTextures,
            overrideId: String?,
            border: Color?,
            borderWidth: Dp,
        ): PressedKeyPaint {
            val inset = if (look.highlight == null) {
                0f
            } else {
                // Never so wide that a small key has no held shape left.
                with(density) { look.highlightWidthDp.dp.toPx() }.coerceAtMost(size.minDimension / 4f)
            }
            val inner = Size(size.width - inset * 2f, size.height - inset * 2f)
            val held = shape.createOutline(inner, layoutDirection, density)
            return PressedKeyPaint(
                resting = resting,
                held = held,
                heldPath = held.toPath(),
                inset = inset,
                fill = fill,
                highlight = look.highlight,
                texture = textures.pressedForKey(overrideId)?.let { KeyTexturePaint.of(it, textures, held, inner) },
                textureOpacity = textures.opacity,
                border = border,
                borderStroke = Stroke(width = with(density) { borderWidth.toPx() } * 2f, join = StrokeJoin.Round),
            )
        }
    }
}

/**
 * The key's border while nothing holds it, for a key whose held shape is not
 * its resting one: `Modifier.border` draws whether the key is held or not, and
 * would ring the old shape round the new one. [PressedKeyPaint] draws the held
 * key's. Stroked at twice the width and clipped to the outline, so the whole
 * width lands inside the key as that modifier puts it.
 */
internal fun Modifier.restingKeyBorder(width: Dp, color: Color, shape: Shape, pressed: State<Boolean>): Modifier =
    drawWithCache {
        val path = shape.createOutline(size, layoutDirection, this).toPath()
        val stroke = Stroke(width = width.toPx() * 2f, join = StrokeJoin.Round)
        onDrawWithContent {
            drawContent()
            if (!pressed.value) clipPath(path) { drawPath(path, color, style = stroke) }
        }
    }

/**
 * The key's shadow, gone while the key is held: the platform casts it from the
 * resting shape, and round the held one it would be a shadow of something else.
 * Read in the layer block, so a press changes one property of the layer.
 */
internal fun Modifier.restingKeyShadow(elevation: Dp, shape: Shape, color: Color, pressed: State<Boolean>): Modifier =
    graphicsLayer {
        shadowElevation = if (pressed.value) 0f else elevation.toPx()
        this.shape = shape
        clip = false
        ambientShadowColor = color
        spotShadowColor = color
    }
