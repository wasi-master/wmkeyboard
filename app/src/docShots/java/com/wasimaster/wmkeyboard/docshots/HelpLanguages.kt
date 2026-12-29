package com.wasimaster.wmkeyboard.docshots

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import com.wasimaster.wmkeyboard.core.emoji.EmojiCatalog
import com.wasimaster.wmkeyboard.core.emoji.EmojiOrder
import com.wasimaster.wmkeyboard.core.emoji.EmojiOrderPreset
import com.wasimaster.wmkeyboard.core.emoji.EmojiUsage
import com.wasimaster.wmkeyboard.core.emoji.mix.MixIndexBuilder
import com.wasimaster.wmkeyboard.core.providers.ProviderChain
import com.wasimaster.wmkeyboard.core.providers.ProviderEntry
import com.wasimaster.wmkeyboard.core.providers.ProviderTool
import com.wasimaster.wmkeyboard.core.providers.ProviderType
import com.wasimaster.wmkeyboard.core.providers.ProviderTypes
import com.wasimaster.wmkeyboard.core.settings.DynGenericMode
import com.wasimaster.wmkeyboard.core.settings.DynOfferOrder
import com.wasimaster.wmkeyboard.core.settings.EmojiBarContent
import com.wasimaster.wmkeyboard.core.settings.EmojiBarMode
import com.wasimaster.wmkeyboard.core.settings.EmojiDefaultGender
import com.wasimaster.wmkeyboard.core.settings.EmojiGridLayout
import com.wasimaster.wmkeyboard.core.settings.EmojiInsertMode
import com.wasimaster.wmkeyboard.core.settings.EmojiMixOrder
import com.wasimaster.wmkeyboard.core.settings.EmojiMixSource
import com.wasimaster.wmkeyboard.core.settings.EmojiMixSourceKind
import com.wasimaster.wmkeyboard.core.settings.EmojiSkinTone
import com.wasimaster.wmkeyboard.core.settings.EmojiTabMode
import com.wasimaster.wmkeyboard.core.settings.ProviderEdits
import com.wasimaster.wmkeyboard.core.settings.StickerSuggestStyle
import com.wasimaster.wmkeyboard.core.settings.ToolbarTool
import com.wasimaster.wmkeyboard.core.settings.providerChain
import com.wasimaster.wmkeyboard.core.stickers.ProcessedSticker
import com.wasimaster.wmkeyboard.core.stickers.StickerPackStore
import com.wasimaster.wmkeyboard.core.tools.offlinedict.DictCc
import com.wasimaster.wmkeyboard.core.tools.offlinedict.OfflineDictionaries
import com.wasimaster.wmkeyboard.core.tools.offlinegif.OfflineGifPacks
import com.wasimaster.wmkeyboard.core.tools.yomichan.YomichanDictionaries
import com.wasimaster.wmkeyboard.ime.PanelMode
import com.wasimaster.wmkeyboard.ime.emojimix.EmojiMixStore
import kotlinx.coroutines.flow.first
import org.robolectric.shadows.ShadowStatFs
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

// ------------------------------------------------------------------ emoji

/** An emoji history from scratch: the last of [used] is the latest, [starred] are favourites. */
private fun Seed.langEmoji(
    used: List<String> = emptyList(),
    starred: List<String> = emptyList(),
    variants: Map<String, String> = emptyMap(),
) {
    val file = File(context.filesDir, "learning/emoji_usage.json")
    file.parentFile?.mkdirs()
    file.delete()
    val usage = EmojiUsage(file)
    usage.maxRecents = EmojiUsage.MAX_RECENTS_CEILING
    used.forEach(usage::record)
    starred.forEach { usage.toggleFavourite(it) }
    variants.forEach { (base, variant) -> usage.setPreferredVariant(base, variant) }
    usage.save()
}

/** Used in turn: 🎉 was used most often, 🍕 last. */
private val langUsedEmoji = listOf("🎉", "🎉", "🎉", "🎉", "😂", "😂", "😂", "🌻", "🌻", "🚲", "☕", "🐱", "🎧", "🌧️", "🍕")

/** Enough different emoji that a short history and a long one look different. */
private val langManyEmoji = listOf(
    "😀", "😂", "🥰", "😎", "🤔", "😴", "🥳", "😇", "🐶", "🐱", "🦊", "🐼", "🐸", "🦉", "🐢", "🐳",
    "🍎", "🍌", "🍉", "🍓", "🍕", "🍔", "🍩", "☕", "⚽", "🏀", "🎸", "🎧", "🚲", "🚗", "✈️", "⛵",
)

private val langEmojiPanel = typed { panel(PanelMode.EMOJI) }

/** The emoji panel with a history of [langUsedEmoji]. */
private val langEmojiHistory = langEmojiPanel.seededWith { langEmoji(langUsedEmoji) }

/** The emoji panel opened on hands and people, moved to the front of their tab. */
private val langEmojiPeople = langEmojiPanel.seededWith {
    langEmoji()
    repo.setEmojiOrder(
        // Smileys named too: a tab the order leaves out goes back in front of the ones it used to lead.
        listOf("people", "smileys"),
        emptySet(),
        mapOf("people" to listOf("👍", "👋", "🙏", "👏", "💪", "🤞", "🏃", "🧑‍🍳", "🧑‍🏫", "🧑‍🚀", "🧑‍🎨", "🙋", "🤷", "🚴")),
        null,
    )
}

/**
 * The same with people who can be a person, a woman or a man. 👋 last: the
 * order seats every emoji it does not name after the one that leads the tab.
 */
private val langEmojiGendered = langEmojiPeople.seededWith {
    repo.setEmojiOrder(
        listOf("people", "smileys"),
        emptySet(),
        mapOf(
            "people" to listOf(
                "🏃", "🙋", "🤷", "🤦", "🙆", "🧑‍🍳", "🧑‍🏫", "🧑‍🚀", "🧑‍🎨", "🚴", "🧑‍🌾", "🧑‍💻",
                "🦸", "🧙", "🤸", "🏊", "👋",
            ),
        ),
        null,
    )
}

/** The emoji row over the keys, with a history behind it. */
private val langEmojiRow = KbShot("", seed = {
    langEmoji(langUsedEmoji, starred = listOf("❤️"))
    repo.setEmojiBarMode(EmojiBarMode.ALWAYS)
})

/** The emoji panel laid out the way the keyboard behind the preset [id] has it. */
private fun langPreset(id: String): KbShot = langEmojiPanel.seededWith {
    langEmoji()
    val preset = EmojiOrderPreset.parse(
        context.assets.open(EmojiOrderPreset.assetPath(id)).bufferedReader().use { it.readText() },
    )
    val categories = EmojiOrder.catalogCategories(context.assets.open("emoji/catalog.tsv").use { EmojiCatalog.load(it) })
    val grid = preset.grid
    repo.setEmojiOrder(
        preset.categoryOrder(categories),
        preset.hidden(categories),
        preset.emoji,
        EmojiGridLayout(
            columns = grid?.columns ?: 0,
            rowHeight = grid?.rowHeight ?: 0,
            cellSize = grid?.cellSize ?: 44,
            // The presets' own 30 to 35 sp is cut at the right and the bottom in a cell this narrow.
            emojiSize = (grid?.emojiSize ?: 28).coerceAtMost(28),
            continuous = grid?.continuous ?: false,
        ),
    )
}

private val LANG_EMOJI: List<HelpShot> = listOf(
    gallery(
        "langemoji_emoji_insert_mode_title",
        "langemoji_emoji_insert_replace_label" to langPizza(EmojiInsertMode.REPLACE),
        "langemoji_emoji_insert_append_label" to langPizza(EmojiInsertMode.APPEND),
        crop = HelpCrop.TEXT,
    ),
    // "For what you type" belongs here too, once the row shows it: its state has the typing taken out
    // of it (withoutTypingFields), so the row keeps to the recent emoji.
    gallery(
        "langemoji_emoji_bar_content_title",
        "langemoji_emoji_most_used_label" to langEmojiRow.seededWith { repo.setEmojiBarContent(EmojiBarContent.MOST_USED) },
        "langemoji_emoji_recent_label" to langEmojiRow.seededWith { repo.setEmojiBarContent(EmojiBarContent.RECENTS) },
        "langemoji_emoji_favourites_label" to langEmojiRow.seededWith {
            langEmoji(langUsedEmoji, starred = listOf("❤️", "👍", "🙏", "✨"))
            repo.setEmojiBarContent(EmojiBarContent.FAVOURITES)
        },
    ),
    // The same swipe on both: the row that scrolls has moved on to later emoji.
    toggle(
        "langemoji_emoji_bar_scroll_title",
        langEmojiRow.seededWith { langEmoji(langManyEmoji); repo.setEmojiBarCount(16) }
            .copy(steps = { drag("🎸", -600f) }),
        crop = HelpCrop.KEYBOARD,
    ) { setEmojiBarScrollable(it) },
    toggle("langemoji_emoji_bar_panel_button_title", langEmojiRow, crop = HelpCrop.KEYBOARD) { setEmojiBarPanelButton(it) },
    gallery(
        "langemoji_emoji_skin_tone_title",
        "=👍" to langEmojiPeople,
        "=👍🏻" to langEmojiPeople.seededWith { repo.setEmojiDefaultSkinTone(EmojiSkinTone.LIGHT) },
        "=👍🏽" to langEmojiPeople.seededWith { repo.setEmojiDefaultSkinTone(EmojiSkinTone.MEDIUM) },
        "=👍🏿" to langEmojiPeople.seededWith { repo.setEmojiDefaultSkinTone(EmojiSkinTone.DARK) },
    ),
    gallery(
        "langemoji_emoji_gender_title",
        "langemoji_emoji_gender_person" to langEmojiGendered,
        "langemoji_emoji_gender_woman" to langEmojiGendered.seededWith { repo.setEmojiDefaultGender(EmojiDefaultGender.WOMAN) },
        "langemoji_emoji_gender_man" to langEmojiGendered.seededWith { repo.setEmojiDefaultGender(EmojiDefaultGender.MAN) },
    ),
    toggle(
        "langemoji_emoji_tone_override_title",
        langEmojiPeople.seededWith { langEmoji(variants = mapOf("👍" to "👍🏿", "👋" to "👋🏿", "💪" to "💪🏿")) },
        crop = HelpCrop.KEYBOARD,
    ) { setEmojiToneOverrideByLastUsed(it) },
    // ------------------------------------------------------------ the panel
    still(
        "langemoji_emoji_panel_title",
        langEmojiPanel.seededWith { langEmoji(langUsedEmoji, starred = listOf("❤️", "👍🏽", "✨"), variants = mapOf("👍" to "👍🏽")) },
    ),
    gallery(
        "langemoji_emoji_grid_columns_title",
        "=6" to langEmojiPeople.seededWith { repo.setEmojiGridColumns(6) },
        "=8" to langEmojiPeople.seededWith { repo.setEmojiGridColumns(8) },
        "=11" to langEmojiPeople.seededWith { repo.setEmojiGridColumns(11) },
    ),
    compare(
        "langemoji_emoji_grid_row_height_title",
        langEmojiPanel.seededWith { langEmoji(); repo.setEmojiGridColumns(8) },
        // Under 46 dp a row cuts the bottom off an emoji of the size that ships.
        off = { repo.setEmojiGridRowHeight(46) },
        on = { repo.setEmojiGridRowHeight(66) },
        crop = HelpCrop.KEYBOARD,
        labels = "=46 dp" to "=66 dp",
    ),
    toggle(
        "langemoji_emoji_suggested_tab_title",
        KbShot("", text = "time is ticking", seed = { langEmoji(langUsedEmoji) }, steps = { panel(PanelMode.EMOJI); pause(1000); settle() }),
        crop = HelpCrop.KEYBOARD,
    ) { setEmojiSuggestedTab(it) },
    toggle(
        "langemoji_emoji_favourites_tab_title",
        langEmojiPanel.seededWith { langEmoji(langUsedEmoji, starred = listOf("❤️", "👍", "✨", "🙏", "🎂")) },
        crop = HelpCrop.KEYBOARD,
    ) { setEmojiFavouritesTab(it) },
    compare(
        "langemoji_emoji_recents_title",
        langEmojiPanel.seededWith { langEmoji(langManyEmoji) },
        off = { repo.setEmojiRecentsLimit(8) },
        on = { repo.setEmojiRecentsLimit(32) },
        crop = HelpCrop.KEYBOARD,
        labels = "=8" to "=32",
    ),
    toggle(
        "langemoji_emoji_close_after_insert_title",
        typed { panel(PanelMode.EMOJI); service.onEmojiTapped("🎉"); pause(500); settle() }.seededWith { langEmoji(langUsedEmoji) },
        crop = HelpCrop.SCREEN,
    ) { setEmojiCloseAfterInsert(it) },
    toggle(
        "langemoji_media_remember_title",
        KbShot("", mode = "chat", seed = {
            langEmoji(langUsedEmoji)
            langStickers()
            // The sticker panel opens on its provider: one that answers, not an error.
            fakeWeb()
            repo.setKlipyApiKey("docs")
            repo.setGiphyApiKey("docs")
        }, steps = {
            panel(PanelMode.STICKER)
            pause(2000)
            panel(PanelMode.NONE)
            tool(ToolbarTool.EMOJI)
            pause(2000)
            settle()
        }),
        crop = HelpCrop.KEYBOARD,
    ) { setEmojiRememberMediaTab(it) },
    gallery(
        "langemoji_emoji_tab_mode_title",
        "langemoji_emoji_recent_label" to langEmojiHistory.seededWith { repo.setEmojiTabMode(EmojiTabMode.RECENTS) },
        "langemoji_emoji_most_used_label" to langEmojiHistory.seededWith { repo.setEmojiTabMode(EmojiTabMode.MOST_USED) },
        "langemoji_emoji_tab_off_label" to langEmojiHistory.seededWith { repo.setEmojiTabMode(EmojiTabMode.OFF) },
    ),
    toggle("langemoji_emoji_clear_recents_title", langEmojiHistory, crop = HelpCrop.KEYBOARD) { setEmojiClearRecentsButton(it) },
    // Narrow tabs, so the one at the very end is on the screen.
    toggle(
        "langemoji_emoji_kaomoji_title",
        langEmojiHistory.seededWith { repo.setEmojiTabMinWidth(24) },
        crop = HelpCrop.KEYBOARD,
    ) { setEmojiKaomojiTabs(it) },
    still(
        "langemoji_emoji_sticker_title",
        // Held, not sent: the picture lands in the chat behind the keyboard.
        KbShot("", mode = "chat", seed = { langEmoji(langUsedEmoji); repo.setSendEmojiAsSticker(true) }, steps = {
            panel(PanelMode.EMOJI)
            pause(500)
            hold("🎉")
        }),
        aboveDp = 150,
    ),
    compare(
        "langemoji_emoji_categories_order_title",
        langEmojiPanel.seededWith { langEmoji() },
        off = { },
        on = { repo.setEmojiCategoryOrder(listOf("food", "travel", "activities", "smileys")); repo.setEmojiCategoryVisible("flags", false) },
        crop = HelpCrop.KEYBOARD,
        labels = "common_default" to "=Rearranged",
    ),
    gallery(
        "langemoji_emoji_order_preset_title",
        "langemoji_emoji_order_preset_unicode" to langEmojiPanel.seededWith { langEmoji() },
        "langemoji_emoji_order_preset_gboard" to langPreset("gboard"),
        "langemoji_emoji_order_preset_swiftkey" to langPreset("swiftkey"),
        "langemoji_emoji_order_preset_heliboard" to langPreset("heliboard"),
    ),
    // ------------------------------------------------------------ kaomoji
    toggle(
        "langemoji_kaomoji_split_title",
        langEmojiHistory.seededWith { repo.setEmojiKaomojiTabs(true); repo.setEmojiTabMinWidth(24) },
        crop = HelpCrop.KEYBOARD,
    ) { setKaomojiSplitEmoticons(it) },
    toggle(
        "langemoji_kaomoji_suggest_title",
        typed { type("happy"); pause(1500); settle() },
        crop = HelpCrop.KEYBOARD,
    ) { setKaomojiSuggest(it) },
)

/** "pizza" typed, then the 🍕 offered for it pressed. */
private fun langPizza(mode: EmojiInsertMode): KbShot = typed {
    type("pizza")
    pause(1500)
    service.onEmojiSuggestionTapped("🍕")
    settle()
}.seededWith { repo.setEmojiInsertMode(mode) }

// ------------------------------------------------------------------ stickers

/** A square PNG with [faces] drawn over each other, the first one largest: a stand-in for a sticker or a mix. */
private fun langArt(vararg faces: String): ByteArray {
    val side = 192
    val bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    faces.forEachIndexed { index, face ->
        paint.textSize = if (index == 0) side * 0.72f else side * 0.42f
        val x = if (index == 0) side * 0.46f else side * 0.74f
        val y = if (index == 0) side * 0.72f else side * 0.94f
        canvas.drawText(face, x, y, paint)
    }
    val out = ByteArrayOutputStream()
    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
    return out.toByteArray()
}

/** One sticker pack of the user's own, "Weekend", in place of whatever was there. */
private fun Seed.langStickers() {
    StickerPackStore.attach(context)
    val store = StickerPackStore.get(context)
    store.packs().map { it.id }.forEach { store.deletePack(it) }
    val pack = store.createPack("Weekend") ?: return
    val stickers = listOf(
        Triple("Hello", listOf("hello", "thanks", "thank you"), arrayOf("🐻", "👋")),
        Triple("Coffee", listOf("coffee"), arrayOf("🐱", "☕")),
        Triple("Party", listOf("party", "happy"), arrayOf("🐼", "🎉")),
        Triple("Love", listOf("love"), arrayOf("🦊", "❤️")),
    )
    stickers.forEach { (name, keywords, faces) ->
        store.addSticker(
            pack.id,
            ProcessedSticker(bytes = langArt(*faces), mime = "image/png", animated = false, aspectRatio = 1f),
            name = name,
            keywords = keywords,
        )
    }
}

/** No stickers of the user's own, so nothing but the feature being shown can fill the row. */
private fun Seed.langNoStickers() {
    StickerPackStore.attach(context)
    val store = StickerPackStore.get(context)
    store.packs().map { it.id }.forEach { store.deletePack(it) }
}

/** A chat with [text] typed and a moment given to the sticker row. */
private fun langChat(text: String, seed: suspend Seed.() -> Unit): KbShot =
    KbShot("", mode = "chat", seed = seed, steps = { type(text); pause(2500); settle() })

/** A chat with [text] typed and the built-in dynamic stickers on. */
private fun langDynamic(text: String): KbShot = langChat(text) {
    langNoStickers()
    repo.setDynStickersEnabled(true)
}

/** The stickers panel on its chip [chip], with a pack of the user's own. */
private fun langStickerChip(chip: String): KbShot = KbShot("", mode = "chat", seed = { langStickers() }, steps = {
    panel(PanelMode.STICKER)
    pause(1500)
    settle()
    tap(chip)
    pause(2500)
    settle()
})

private val LANG_DYNAMIC: List<HelpShot> = listOf(
    // The Text chip and what it holds; without it, the user's own stickers. The online chips have nothing to show here.
    gallery(
        "dynsticker_enabled_title",
        "common_off" to langStickerChip("My stickers").seededWith { repo.setDynStickersEnabled(false) },
        "common_on" to langStickerChip("Text").seededWith { repo.setDynStickersEnabled(true) },
    ),
    toggle("dynsticker_in_tray_title", langDynamic("thank you"), crop = HelpCrop.KEYBOARD) { setDynStickersInTray(it) },
    toggle(
        "dynsticker_match_feelings_title",
        langDynamic("so happy today").seededWith { repo.setDynStickersGeneric(DynGenericMode.OFF) },
        crop = HelpCrop.KEYBOARD,
    ) { setDynStickersMatchFeelings(it) },
    gallery(
        "dynsticker_generic_title",
        // A message no template is about: only the ones that take any text can fill the row.
        "dynsticker_generic_off" to langDynamic("the train is at nine").seededWith {
            repo.setDynStickersMatchFeelings(false)
            repo.setDynStickersGeneric(DynGenericMode.OFF)
        },
        "dynsticker_generic_always" to langDynamic("the train is at nine").seededWith {
            repo.setDynStickersMatchFeelings(false)
            repo.setDynStickersGeneric(DynGenericMode.ALWAYS)
        },
    ),
    compare(
        "dynsticker_max_words_title",
        langDynamic("thank you so much for today"),
        off = { repo.setDynStickersMaxWords(3) },
        on = { repo.setDynStickersMaxWords(8) },
        crop = HelpCrop.KEYBOARD,
        labels = "=3" to "=8",
    ),
    gallery(
        "dynsticker_style_title",
        "dynsticker_style_tray" to langDynamic("thank you").seededWith { repo.setDynStickersStyle(StickerSuggestStyle.TRAY) },
        "dynsticker_style_strip" to langDynamic("thank you").seededWith { repo.setDynStickersStyle(StickerSuggestStyle.STRIP) },
        "dynsticker_style_chip" to langDynamic("thank you").seededWith { repo.setDynStickersStyle(StickerSuggestStyle.CHIP) },
    ),
    gallery(
        "dynsticker_order_title",
        "dynsticker_order_after" to langOrdered(DynOfferOrder.AFTER_OWN),
        "dynsticker_order_first" to langOrdered(DynOfferOrder.FIRST),
        "dynsticker_order_only" to langOrdered(DynOfferOrder.ONLY_WHEN_NOTHING_ELSE),
    ),
    toggle(
        "tooldetail_sticker_suggest_steady_title",
        KbShot("", mode = "chat", seed = {
            langStickers()
            repo.setStickerSuggest(true)
            repo.setStickerSuggestStyle(StickerSuggestStyle.TRAY)
        }, steps = {
            pause(1000)
            settle()
            // The empty row is the colour of the chat: the message box over it shows the height it keeps.
            toolsALiftApp()
        }),
        crop = HelpCrop.KEYBOARD,
        aboveDp = 80,
    ) { setStickerSuggestSteady(it) },
    // The user's own packs, where they are used.
    still("import_sticker_packs_section_title", langStickerChip("My stickers")),
    still(
        "import_sticker_pack_section_title",
        langChat("hello") {
            langStickers()
            repo.setStickerSuggest(true)
            repo.setStickerSuggestStyle(StickerSuggestStyle.TRAY)
        },
    ),
)

/** "thank you" in a chat, with a sticker of the user's own for it as well as the templates. */
private fun langOrdered(order: DynOfferOrder): KbShot = langChat("thank you") {
    langStickers()
    repo.setStickerSuggest(true)
    repo.setDynStickersEnabled(true)
    repo.setDynStickersOrder(order)
}

// ------------------------------------------------------------------ emoji mixes

/** The emoji 😂 mixes with here, and the code points a picture pack names them by. */
private val langMixPartners = listOf(
    "🔥" to "1f525", "🎉" to "1f389", "🐱" to "1f431", "👻" to "1f47b",
    "🍕" to "1f355", "🤖" to "1f916", "🌵" to "1f335", "🌻" to "1f33b", "🎃" to "1f383",
)

/** A small pack of emoji mixes, drawn here, and nothing else that could fill the row. */
private suspend fun Seed.langMixes(used: List<String> = emptyList()) {
    langNoStickers()
    langEmoji(used)
    val store = EmojiMixStore(context)
    val dir = store.packDir("mhelp").apply { deleteRecursively(); mkdirs() }
    val builder = MixIndexBuilder()
    var pairs = 0
    fun mix(left: Pair<String, String>, right: Pair<String, String>) {
        val path = "${left.second}_${right.second}.png"
        File(dir, path).writeBytes(langArt(left.first, right.first))
        builder.add(left.second, right.second, "", path)
        pairs++
    }
    val laughing = "😂" to "1f602"
    langMixPartners.forEach { mix(laughing, it) }
    mix("🔥" to "1f525", "👻" to "1f47b")
    mix("🎉" to "1f389", "🐱" to "1f431")
    requireNotNull(builder.build()) { "no mixes" }.writeTo(store.indexFile("mhelp"))
    repo.setEmojiMixSources(
        listOf(EmojiMixSource(id = "mhelp", kind = EmojiMixSourceKind.PACK, address = "My mixes", pairCount = pairs)),
    )
    repo.bumpEmojiMixIndexVersion()
}

/** A chat ending in 😂, with mixes for it offered. */
private val langMixTyped = KbShot("", mode = "chat", seed = { langMixes() }, steps = {
    type("so good ")
    service.onEmojiTapped("😂")
    pause(2500)
    settle()
})

/** Lifts the app's page over the keyboard, which otherwise covers the line the emoji and the mix are on. */
private fun KbSteps.langOverBoard() {
    val window = android.view.inspector.WindowInspector.getGlobalWindowViews()
        .first { it.findViewById<android.view.View>(android.R.id.content) != null } as android.view.ViewGroup
    val page = window.findViewById<android.view.View>(android.R.id.content)
    val board = window.getChildAt(window.childCount - 1)
    page.translationY = 130 * page.resources.displayMetrics.density - board.height
    pause(300)
}

private val LANG_MIXES: List<HelpShot> = listOf(
    toggle(
        "emojimix_panel_strip_title",
        KbShot("", mode = "chat", seed = { langMixes(langUsedEmoji) }, steps = {
            panel(PanelMode.EMOJI)
            service.onEmojiTapped("😂")
            pause(2500)
            settle()
        }),
        crop = HelpCrop.KEYBOARD,
    ) { setEmojiMixPanelStrip(it) },
    toggle("emojimix_typing_title", langMixTyped, crop = HelpCrop.KEYBOARD) { setEmojiMixTypingSuggest(it) },
    gallery(
        "emojimix_style_title",
        "emojimix_style_strip_label" to langMixTyped.seededWith { repo.setEmojiMixSuggestStyle(StickerSuggestStyle.STRIP) },
        "emojimix_style_chip_label" to langMixTyped.seededWith { repo.setEmojiMixSuggestStyle(StickerSuggestStyle.CHIP) },
        "emojimix_style_tray_label" to langMixTyped.seededWith { repo.setEmojiMixSuggestStyle(StickerSuggestStyle.TRAY) },
    ),
    toggle(
        "emojimix_replace_title",
        langMixTyped.copy(steps = {
            type("so good ")
            service.onEmojiTapped("😂")
            pause(2500)
            service.uiState.value.stickerOffer?.stickers?.firstOrNull()?.let { service.onStickerOfferPick(it) }
            pause(2000)
            settle()
            langOverBoard()
        }),
        crop = HelpCrop.SCREEN,
    ) { setEmojiMixReplaceTyped(it) },
    toggle(
        "emojimix_panel_title",
        KbShot("", mode = "chat", seed = { langMixes(langUsedEmoji) }, steps = { panel(PanelMode.EMOJI); pause(1000); settle() }),
        crop = HelpCrop.KEYBOARD,
    ) { setToolEnabled(ToolbarTool.EMOJI_MIX, it) },
    gallery(
        "emojimix_order_title",
        "emojimix_order_yours_label" to langMixOrder(EmojiMixOrder.YOURS_FIRST),
        "emojimix_order_source_label" to langMixOrder(EmojiMixOrder.SOURCE),
    ),
    compare(
        "emojimix_cell_size_title",
        langMixPanel,
        off = { repo.setEmojiMixCellSize(56) },
        on = { repo.setEmojiMixCellSize(112) },
        crop = HelpCrop.KEYBOARD,
        labels = "=56 dp" to "=112 dp",
    ),
    still("emojimix_sources_title", langMixPanel),
)

/** The Mixes panel, on 😂, pulled up so there is room for the mixes over the emoji. */
private val langMixPanel: KbShot
    get() = KbShot("", mode = "chat", seed = { langMixes(listOf("😂")); repo.setMediaPanelExtraHeightDp(210) }, steps = {
        panel(PanelMode.EMOJI_MIX)
        pause(2500)
        settle()
    })

private fun langMixOrder(order: EmojiMixOrder): KbShot = langMixTyped.seededWith {
    langMixes(listOf("🎃", "🎃", "🌻", "🌻", "🤖", "🤖"))
    repo.setEmojiMixSuggestStyle(StickerSuggestStyle.TRAY)
    repo.setEmojiMixOrder(order)
}

// ------------------------------------------------------------------ dictionaries and GIFs

/** The Dictionary tool open on [word], the word in the field. */
private fun langLookup(word: String, seed: suspend Seed.() -> Unit): KbShot =
    KbShot("", text = word, seed = seed, steps = { panel(PanelMode.DICTIONARY); pause(2500); settle() })

/** No dictionary on the phone from an earlier picture. */
private fun Seed.langNoDictionaries() {
    File(context.filesDir, OfflineDictionaries.DIR_NAME).deleteRecursively()
    OfflineDictionaries.attach(context.filesDir)
}

/** Wiktionary's page for "house", with translations on it. */
private suspend fun Seed.langHouse() {
    langNoDictionaries()
    val page = """
        {"word":"house","lang_code":"en","pos":"noun",
        "senses":[{"glosses":["A building where people live."],"examples":[{"text":"This is my house."}]}],
        "sounds":[{"ipa":"/haʊs/"}],
        "translations":[{"code":"es","lang":"Spanish","word":"casa"},{"code":"fr","lang":"French","word":"maison"},
        {"code":"bn","lang":"Bengali","word":"বাড়ি","roman":"bari"}]}
    """.trimIndent().replace("\n", "")
    fakeWeb(FakeApi.json("/dictionary/English/meaning/", page + "\n"))
    repo.setDictionaryTranslations(true)
    repo.setDictionaryTranslationLangs("es,fr,bn")
}

/** A dictionary for the phone, in the format the downloads have. */
private fun Seed.langOfflineDictionary() {
    langNoDictionaries()
    val file = OfflineDictionaries.file(context.filesDir, "oewn")
    file.parentFile?.mkdirs()
    val unit = "\u001f"
    file.writeText(
        "#wmdict\t1\n#id\toewn\n#name\tOpen English WordNet\n" +
            "harbor\tharbor\t\tnoun${unit}A sheltered place for ships.${unit}${unit}port\n" +
            "harbour\tharbour\t/ˈhɑːbə/\tnoun${unit}A sheltered place on the coast where ships can anchor.$unit" +
            "The boats came back to the harbour.${unit}port|haven\n" +
            "house\thouse\t/haʊs/\tnoun${unit}A building where people live.${unit}This is my house.${unit}home|dwelling\n",
    )
}

/** The dictionary sources in the order they are asked, and no others, so the picture is of the one it is about. */
private suspend fun Seed.langAsks(vararg types: ProviderType) {
    repo.saveProviders(
        ProviderEdits.Change(ProviderTool.DICTIONARY, ProviderChain(types.map { ProviderEntry(it.id) }), null),
    )
}

/** "house" with Wiktionary and a dictionary on the phone both knowing it, asked in the order of [types]. */
private fun langAsked(vararg types: ProviderType): KbShot = langLookup("house") {
    langHouse()
    repo.setDictionaryTranslations(false)
    val file = OfflineDictionaries.file(context.filesDir, "oewn")
    file.parentFile?.mkdirs()
    val unit = "\u001f"
    file.writeText(
        "#wmdict\t1\n#id\toewn\n#name\tOpen English WordNet\n" +
            "house\thouse\t/haʊs/\tnoun${unit}A home for one family or more.${unit}They painted the house white.${unit}home|dwelling\n",
    )
    langAsks(*types)
}

/** Room for an import on a phone whose free space Robolectric reports as none. */
private fun langRoomFor(dir: File) {
    dir.mkdirs()
    ShadowStatFs.registerStats(dir, 1_000_000, 1_000_000, 1_000_000)
}

/** A small Japanese dictionary in the Yomitan format, imported. */
private fun Seed.langYomitan() {
    langNoDictionaries()
    val root = File(context.filesDir, YomichanDictionaries.DIR_NAME)
    YomichanDictionaries.attach(context.filesDir)
    langRoomFor(root)
    val zip = File(context.cacheDir, "help-jmdict.zip")
    ZipOutputStream(zip.outputStream()).use { out ->
        fun entry(name: String, text: String) {
            out.putNextEntry(ZipEntry(name))
            out.write(text.toByteArray())
            out.closeEntry()
        }
        entry("index.json", """{"title":"JMdict","revision":"r1","format":3,"sourceLanguage":"ja","targetLanguage":"en"}""")
        entry("tag_bank_1.json", """[["v1","partOfSpeech",0,"Ichidan verb",0]]""")
        entry(
            "term_bank_1.json",
            """[["食べる","たべる","v1","v1",100,["to eat","to live on (e.g. a salary)"],1,""],""" +
                """["食べ物","たべもの","n","",90,["food"],2,""]]""",
        )
        entry(
            "term_meta_bank_1.json",
            """[["食べる","pitch",{"reading":"たべる","pitches":[{"position":2}]}]]""",
        )
    }
    YomichanDictionaries.import(context.filesDir, zip)
}

/** GIFs kept on the phone, named the way a pack names them. */
private fun Seed.langGifs() {
    val root = File(context.filesDir, "gif_packs")
    langRoomFor(root)
    val names = listOf("happy cat", "good morning", "party time", "thank you", "high five", "see you soon")
    OfflineGifPacks.importImages(
        context.filesDir,
        "helpgifs",
        "Reactions",
        names.mapIndexed { index, name ->
            val bytes = FakeApi.tile(index + 1, "gif")
            OfflineGifPacks.ImageSource("$name.gif", bytes.size.toLong()) { bytes.inputStream() }
        },
    )
}

/** The packs as the one place GIFs come from, so the panel opens on them and asks no server. */
private suspend fun Seed.langGifsOnly() {
    val chain = repo.settings.first().providerChain(ProviderTool.GIF)
    val packs = chain.copy(entries = chain.entries.filter { it.typeId == ProviderTypes.OFFLINE_GIFS.id })
    repo.saveProviders(ProviderEdits.setChain(ProviderTool.GIF, packs))
}

private val LANG_LOOKUP: List<HelpShot> = listOf(
    toggle(
        "tooldetail_dictionary_translations_title", langLookup("house") { langHouse() }, crop = HelpCrop.KEYBOARD,
    ) { setDictionaryTranslations(it) },
    still("tooldetail_dictionary_translations_group", langLookup("house") { langHouse() }),
    still(
        "tooldetail_dictionary_offline_group",
        langLookup("harbour") { langOfflineDictionary(); langAsks(ProviderTypes.OFFLINE_WORDNET) },
    ),
    // The same word, answered by whichever source is asked first.
    gallery(
        "tooldetail_dictionary_sources_title",
        "=Wiktionary first" to langAsked(ProviderTypes.WIKTIONARY, ProviderTypes.OFFLINE_WORDNET),
        "=Open English WordNet first" to langAsked(ProviderTypes.OFFLINE_WORDNET, ProviderTypes.WIKTIONARY),
        crop = HelpCrop.KEYBOARD,
    ),
    still(
        "tooldetail_dictcc_group",
        langLookup("Haus") {
            langNoDictionaries()
            // Ten meanings run past the card's foot: the line under them names the source every language list shares, Wiktionary's.
            val list = "# DE-EN vocabulary database\tcompiled by dict.cc\n\n" +
                listOf(
                    "house", "home", "building", "household", "residence", "abode", "domicile", "dwelling", "family", "premises",
                ).joinToString("") { "Haus {n}\t$it\tnoun\t\n" } +
                "Hausaufgabe {f}\thomework\tnoun\t\n"
            DictCc.convert(list.byteInputStream(), context.filesDir)
            langAsks(ProviderTypes.OFFLINE_LANGUAGES)
        },
    ),
    still("tooldetail_dictionary_imported_group", langLookup("食べる") { langYomitan() }),
    still(
        "offline_gifs_group",
        KbShot("", mode = "chat", seed = { langGifs(); langGifsOnly() }, steps = {
            panel(PanelMode.GIF)
            pause(2500)
            settle()
        }),
    ),
)

/** Help pictures for languages, emoji, kaomoji and stickers: on the keyboard. */
internal val HELP_LANGUAGES: List<HelpShot> =
    LANG_EMOJI + LANG_DYNAMIC + LANG_MIXES + LANG_LOOKUP + HELP_LANGUAGES_LAYOUTS

/** Help pictures for languages, emoji, kaomoji and stickers: in the settings app. */
internal val SCREENS_LANGUAGES: List<HelpScreen> = SCREENS_LANGUAGES_ALL
