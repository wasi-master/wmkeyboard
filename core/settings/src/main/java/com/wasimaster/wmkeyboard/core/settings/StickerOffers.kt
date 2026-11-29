package com.wasimaster.wmkeyboard.core.settings

/** Whether the user's own stickers, dynamic stickers or emoji mixes are offered while typing. */
val KeyboardSettings.offersStickersWhileTyping: Boolean
    get() = gif.stickerSuggest || dynamicStickersInTray || emojiMixesWhileTyping

/**
 * Whether any of those offers opens as the tray on its own, rather than on the
 * suggestion strip, where the tray opens only from a tap.
 */
val KeyboardSettings.offersStickerTray: Boolean
    get() = (gif.stickerSuggest && gif.stickerSuggestStyle == StickerSuggestStyle.TRAY) ||
        (dynamicStickersInTray && gif.dynamic.style == StickerSuggestStyle.TRAY) ||
        (emojiMixesWhileTyping && emoji.mix.suggestStyle == StickerSuggestStyle.TRAY)

private val KeyboardSettings.dynamicStickersInTray: Boolean
    get() = gif.dynamic.enabled && gif.dynamic.inTray

private val KeyboardSettings.emojiMixesWhileTyping: Boolean
    get() = emoji.mix.active && emoji.mix.typingSuggest
