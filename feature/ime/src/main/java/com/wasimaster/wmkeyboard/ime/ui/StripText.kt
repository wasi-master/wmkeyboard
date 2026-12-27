package com.wasimaster.wmkeyboard.ime.ui

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit

/*
 * One layout per word on the suggestion strip.
 *
 * A word is measured to share out the row, measured again to fit it to its
 * slot, and laid out to be drawn. Each of those used to ask in a style or a
 * width of its own, and a TextMeasurer only hands back a layout asked for with
 * the same ones, so every new word was laid out three times: 3 ms of a
 * keystroke on a CPH2481, in the very frame that shows the words. Everything
 * here asks the same way, so the second and third are found in the cache.
 */

/** The style a strip word is drawn in at full size, which is the one to measure it in too. */
internal fun stripWordStyle(base: TextStyle, size: TextUnit, family: FontFamily?, weight: FontWeight): TextStyle =
    base.merge(TextStyle(fontSize = size, fontFamily = family, fontWeight = weight, textAlign = TextAlign.Center))

/** The weight of a strip word: bold on the one a space commits. */
internal fun stripWordWeight(primary: Boolean): FontWeight = if (primary) FontWeight.SemiBold else FontWeight.Normal

/** [text] on one line at its natural width, as [CachedTextLine] draws it wherever that fits. */
internal fun TextMeasurer.naturalLine(
    text: AnnotatedString,
    style: TextStyle,
    density: Density,
    direction: LayoutDirection,
): TextLayoutResult = measure(
    text = text,
    style = style,
    overflow = TextOverflow.Clip,
    softWrap = false,
    maxLines = 1,
    constraints = Constraints(),
    layoutDirection = direction,
    density = density,
)

/** Measures the strip's words in the styles they are drawn in: [bold] for the primary, [plain] for the rest. */
internal class StripWordRuler(
    private val cache: KeyboardTextCache,
    private val density: Density,
    private val direction: LayoutDirection,
    private val base: TextStyle,
    private val bold: TextUnit,
    private val plain: TextUnit,
) {
    /**
     * The room [text] needs at full size, in dp. A little over its width: a
     * slot given exactly that comes out a pixel short once the row has rounded
     * its slots, and the word would be laid out again to be squeezed by it.
     */
    fun widthDp(text: String, primary: Boolean): Float {
        if (text.isEmpty()) return 0f
        val style = stripWordStyle(base, if (primary) bold else plain, null, stripWordWeight(primary))
        val line = cache.measurer.naturalLine(AnnotatedString(text), style, density, direction)
        return line.size.width / density.density + SLACK_DP
    }

    private companion object {
        const val SLACK_DP = 1f
    }
}
