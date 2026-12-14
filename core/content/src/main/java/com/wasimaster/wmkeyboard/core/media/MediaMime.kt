package com.wasimaster.wmkeyboard.core.media

import com.wasimaster.wmkeyboard.core.settings.MediaSendMode

/**
 * MIME types for outgoing rich content, and the order to offer them in.
 *
 * The platform has no sticker flag: commitContent's only documented flag is
 * INPUT_CONTENT_GRANT_READ_URI_PERMISSION, and the entire sticker-vs-image
 * signal is the MIME string matched against EditorInfo.contentMimeTypes.
 * So "send as sticker" can only mean "offer a sticker MIME first, and let
 * the field fall back to a plain image when it doesn't advertise one".
 *
 * [WHATSAPP_STICKER] is a private contract between WhatsApp and Gboard —
 * it is not a valid RFC 2045 subtype and appears in no public docs, but
 * both sides implement it (WhatsApp's rich-content receiver lists it
 * alongside image/gif and image/png; Gboard maps it to a "wasticker_webp"
 * extension). Notably WhatsApp advertises this and *not* plain image/webp,
 * so a WebP sticker offered only as image/webp is refused outright.
 * Treat it as best-effort: it can change without notice, hence the
 * fallback chain rather than a hardcoded per-app rule.
 */
object MediaMime {

    const val WHATSAPP_STICKER = "image/webp.wasticker"
    const val WEBP = "image/webp"
    const val PNG = "image/png"
    const val GIF = "image/gif"
    const val JPEG = "image/jpeg"

    /**
     * MIME types to offer for [mimeType], most preferred first. [choose]
     * picks the one that is sent.
     *
     * A sticker MIME may only be offered for bytes that really are WebP —
     * declaring it for a GIF would hand the app a file that doesn't match
     * its own MIME. So for a GIF this returns the plain type; a GIF meant as a
     * sticker is made into a WebP first, for the app that names the type
     * ([animatedGoesAsSticker]).
     */
    fun candidates(mimeType: String, mode: MediaSendMode): List<String> =
        if (mode == MediaSendMode.STICKER && mimeType == WEBP) {
            listOf(WHATSAPP_STICKER, WEBP)
        } else {
            listOf(mimeType)
        }

    /**
     * Which of [candidates] to send [mimeType] as, into a field that lists
     * [accepted]; null when it takes none of them. [takes] is the platform's
     * match (`ClipDescription.compareMimeTypes`) of one type against that list.
     *
     * A type the field names beats one that only a wildcard lets in. Telegram
     * lists `image/webp` and a wildcard for any image, and the wildcard matches
     * [WHATSAPP_STICKER] too: taken in preference order alone, that read as
     * WhatsApp's promise to play the animation, and Telegram got an animated
     * WebP it draws one frame of. WhatsApp names its type, so it still gets
     * it. A field with nothing but a wildcard names neither, and the order of
     * preference decides.
     */
    fun choose(
        mimeType: String,
        mode: MediaSendMode,
        accepted: List<String>,
        takes: (String) -> Boolean,
    ): String? {
        val offered = candidates(mimeType, mode)
        return offered.firstOrNull { it in accepted } ?: offered.firstOrNull(takes)
    }

    /**
     * Whether an animated WebP should go out as a GIF, given what
     * [choose] settled on for it ([chosen], null when the field takes
     * none of them) and whether the field takes GIFs.
     *
     * Only [WHATSAPP_STICKER] is a promise that the animation will play: it
     * is WhatsApp's own type and WhatsApp animates what arrives under it. A
     * field that merely lists `image/webp` promises nothing of the kind.
     * Messenger and Telegram both list it and both draw an animated WebP as a
     * single frame, and nothing a field advertises tells those apart from one
     * that would play it. A GIF plays in all of them, so that is what an
     * animated sticker becomes anywhere the WhatsApp type is not on offer.
     */
    fun animatedGoesAsGif(chosen: String?, fieldTakesGif: Boolean): Boolean =
        fieldTakesGif && chosen != WHATSAPP_STICKER

    /**
     * Whether an animated picture sent as a sticker has to be made into
     * WhatsApp's kind of animation: the field names that type itself, and the
     * picture is a WebP or a GIF. A wildcard is no such promise.
     */
    fun animatedGoesAsSticker(mimeType: String, mode: MediaSendMode, accepted: List<String>): Boolean =
        mode == MediaSendMode.STICKER && (mimeType == WEBP || mimeType == GIF) && WHATSAPP_STICKER in accepted

    /**
     * Whether the field sends a big WebP as a photo and only a small one as a
     * sticker: Telegram and the apps built from it, told by the list of types
     * they share, with an "image/jpg" that is no real type beside the WebP.
     */
    fun bigStickerIsPhoto(chosen: String?, mode: MediaSendMode, accepted: List<String>): Boolean =
        mode == MediaSendMode.STICKER && chosen == WEBP && WEBP in accepted && "image/jpg" in accepted && "image/*" in accepted

    /**
     * Apps that take a still sticker only as a 512×512 square, by package.
     * Messenger offers plain [WEBP], so unlike WhatsApp nothing it advertises
     * gives it away; the package is the only thing that does.
     */
    private val SQUARE_STICKER_PACKAGES = setOf("com.facebook.orca", "com.facebook.mlite")

    /**
     * Whether a sticker sent as [chosen] into [packageName] has to go out as
     * the 512×512 square rather than in its own shape. WhatsApp's sticker type
     * is only ever that square; Messenger draws anything else badly too.
     */
    fun needsSquareSticker(chosen: String?, packageName: String?): Boolean =
        chosen == WHATSAPP_STICKER || (chosen == WEBP && packageName in SQUARE_STICKER_PACKAGES)

    /** How much of a file [MetadataStrip.sniff] needs to name a picture. */
    const val SNIFF_BYTES = 16

    /**
     * Whether [mimeType] says no more than "a file". Apps that hand over a
     * picture from a cache file of no name answer with one of these, since
     * Android works the type out from the extension (#1815).
     */
    fun isUnspecific(mimeType: String): Boolean =
        mimeType.substringBefore(';').trim().lowercase() in UNSPECIFIC || mimeType.startsWith("*/")

    private val UNSPECIFIC = setOf(
        "", "application/octet-stream", "binary/octet-stream", "application/binary", "application/unknown",
        "application/x-unknown", "unknown/unknown", "image/*",
    )

    /** File extension to store [mimeType] under. */
    fun extension(mimeType: String): String = when (mimeType) {
        GIF -> "gif"
        WEBP, WHATSAPP_STICKER -> "webp"
        PNG -> "png"
        else -> "jpg"
    }
}
