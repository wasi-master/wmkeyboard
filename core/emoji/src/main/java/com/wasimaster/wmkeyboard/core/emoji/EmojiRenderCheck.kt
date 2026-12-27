package com.wasimaster.wmkeyboard.core.emoji

import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import java.io.File

/**
 * Detects which emoji a given font can actually draw.
 *
 * An emoji the active font has no glyph for renders as a blank "tofu" box (or,
 * for a newer ZWJ sequence, as its unjoined component parts), which is what the
 * "hide unrenderable emoji" setting exists to sweep out of the panel.
 *
 * Two different questions, two different tools:
 *
 *  - **The system emoji font.** [Paint.hasGlyph] is exactly right here: the
 *    paint's font collection *is* the system chain, and the call reports
 *    whether the string collapses to a single positioned glyph. A phone whose
 *    emoji font predates the bundled catalog is caught this way.
 *  - **A chosen font.** [Paint.hasGlyph] is exactly wrong here, because the
 *    collection behind a `Typeface.createFromFile` is that font *plus the
 *    system fallback chain* — so it answers for the phone, not for the font,
 *    and reports near-perfect coverage for a font with almost none. The font's
 *    own tables are read instead; see [EmojiFontCoverage].
 *
 * The check is a few thousand cheap lookups over the catalog, and the layouts
 * they make stay in the platform's text cache; run it off the main thread and
 * through [unrenderable]'s remembered form, which most starts answer from a
 * file.
 */
object EmojiRenderCheck {

    /**
     * The subset of [emojis] that will not draw at all — neither in the font at
     * [fontFile] nor, once that font has been given up on, in the system emoji
     * font. Null means the system font was the choice all along.
     *
     * Both halves are needed, and only together. An emoji the chosen font
     * lacks is not missing from the *panel*: [EmojiShaper] hands that one to
     * the system font, which draws it (see `emojiFamilyFor`). Hiding those
     * would empty the panel of perfectly visible emoji every time someone
     * picked a font with an older catalog. What genuinely cannot be shown is
     * what neither font has — a Unicode 16 face on a phone whose emoji font
     * stopped at 15 — and that is what this setting is for.
     */
    fun unrenderable(emojis: Collection<String>, fontFile: File?): Set<String> =
        undrawn(emojis, EmojiFontShaping.forFontFile(fontFile))

    private fun undrawn(emojis: Collection<String>, shaper: EmojiShaper): Set<String> {
        if (emojis.isEmpty()) return emptySet()
        // With no chosen font, the system font draws everything, so its own
        // coverage is the only question.
        val systemOnly = shaper === EmojiFontShaping.Identity
        val paint = Paint().apply { typeface = Typeface.DEFAULT }
        return emojis.filterTo(HashSet()) { emoji ->
            emoji.isNotEmpty() &&
                (systemOnly || shaper.drawsWithSystemFont(emoji)) &&
                !paint.hasGlyph(emoji)
        }
    }

    /**
     * [unrenderable] for the whole catalog, remembered in [cache]: while the
     * fonts and [emojis] are the ones it was written for, only the emoji in
     * it are asked about again. See [HiddenEmojiFile]. [cache] must be
     * readable before the first unlock, since the keyboard asks then too.
     *
     * A chosen font is still asked how it draws every emoji, as a sweep would:
     * that lays its sequences out here, off the main thread, and the panel
     * reads the answers (see [EmojiFontShaping.forFontFile]) as it draws.
     */
    fun unrenderable(emojis: List<String>, fontFile: File?, cache: File): Set<String> {
        val fonts = listOf(
            Build.FINGERPRINT,
            HiddenEmojiFile.stamp(File(SYSTEM_EMOJI_FONT)),
            fontFile?.let(HiddenEmojiFile::stamp).orEmpty(),
        )
        val shaper = EmojiFontShaping.forFontFile(fontFile)
        val hidden = HiddenEmojiFile.resolve(cache, HiddenEmojiFile.key(emojis, fonts), emojis) { undrawn(it, shaper) }
        if (shaper !== EmojiFontShaping.Identity) for (emoji in emojis) shaper.spelling(emoji)
        return hidden
    }

    /** Where Android ships its emoji font; one replaced here moves the key, and a phone without it has the fingerprint. */
    private const val SYSTEM_EMOJI_FONT = "/system/fonts/NotoColorEmoji.ttf"
}
