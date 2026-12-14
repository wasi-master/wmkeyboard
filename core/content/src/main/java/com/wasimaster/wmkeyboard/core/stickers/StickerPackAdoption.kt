package com.wasimaster.wmkeyboard.core.stickers

import com.wasimaster.wmkeyboard.content.R
import com.wasimaster.wmkeyboard.core.content.ContentText
import java.io.File

/**
 * The last step every sticker import shares: a list of pictures from somewhere
 * becomes a pack the store owns.
 *
 * Where the pictures come from is the caller's business ([StickerPackFile] reads
 * them out of an archive, the Signal importer downloads and decrypts them).
 * What happens to them is the same either way, and lives here once: each one is
 * normalised, written under a name derived from a freshly generated sticker id,
 * and the pack is registered only when at least one of them survived.
 */
object StickerPackAdoption {

    /**
     * One sticker on its way in.
     *
     * [label] is how a repair note names it. [problem], when set, is why the
     * source could not offer an image for it at all; the sticker is dropped
     * with that note, in its place in the list, without [read] being called.
     * [read] returning null means the image it named is missing.
     */
    class Incoming(
        val label: String,
        val name: String = "",
        val emojis: List<String> = emptyList(),
        val addedAt: Long = 0L,
        /** [CustomSticker.origin]. */
        val origin: String = "",
        val problem: ContentText? = null,
        val read: () -> ByteArray?,
    )

    /**
     * Registers [incoming] with [store] as a new pack called [name], under a
     * fresh id, so importing the same thing twice can never collide with itself.
     *
     * [normalize] turns raw bytes into storable sticker bytes; the default runs
     * them through [StickerImage], which keeps conforming files untouched and
     * re-encodes everything else. [onProgress] is told how many of the stickers
     * have been dealt with, before each one and once more at the end.
     */
    fun adopt(
        store: StickerPackStore,
        name: String,
        incoming: List<Incoming>,
        now: Long = System.currentTimeMillis(),
        source: String = "",
        normalize: (ByteArray) -> ProcessedSticker? = { bytes ->
            (StickerImage.process(bytes) as? StickerImage.Result.Ok)?.sticker
        },
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
    ): StickerImportResult {
        val repairs = ArrayList<ContentText>()
        if (incoming.size > StickerPackStore.MAX_STICKERS_PER_PACK) {
            repairs += ContentText(
                pluralsRes = R.plurals.core_content_sticker_repair_kept_first,
                quantity = incoming.size,
                args = listOf(incoming.size, StickerPackStore.MAX_STICKERS_PER_PACK),
            )
        }
        val packId = store.freePackId(now)
        val packDir = store.packDir(packId) ?: return StickerImportResult.Failed
        // Cleared once the pack is registered; until then any exit path,
        // including a normalizer that throws, takes the half-filled directory
        // with it.
        var unadopted: File? = packDir
        try {
            val taken = incoming.take(StickerPackStore.MAX_STICKERS_PER_PACK)
            val kept = ArrayList<CustomSticker>()
            var flattened = 0
            // Wraps the caller's normalizer only to count: which stickers lost
            // their animation is not worth a line each, how many is.
            val counting: (ByteArray) -> ProcessedSticker? = { bytes ->
                normalize(bytes)?.also { if (it.flattened) flattened++ }
            }
            taken.forEachIndexed { index, item ->
                onProgress(index, taken.size)
                keep(item, packDir, now, counting, repairs)?.let { kept += it }
            }
            onProgress(taken.size, taken.size)
            if (flattened > 0) repairs += flattenedNote(flattened)
            // An empty pack is not a successful import. It installs, it appears
            // in the list, and it holds nothing, which looks like the app threw
            // the images away rather than like a source that didn't match its
            // own list. The repairs say which it was.
            if (kept.isEmpty()) {
                return StickerImportResult.NoStickers(
                    repairs.ifEmpty {
                        listOf(ContentText(R.string.core_content_sticker_repair_none_listed))
                    },
                )
            }
            val pack = StickerPack(id = packId, name = name, stickers = kept, createdAt = now, source = source)
            val adopted = store.adoptPack(pack) ?: return StickerImportResult.TooManyPacks
            unadopted = null
            return StickerImportResult.Imported(adopted, repairs)
        } finally {
            unadopted?.deleteRecursively()
        }
    }

    /**
     * Adds [incoming] to the end of the pack [packId] the store already has:
     * the stickers of a set that its first import left out. Each is in the pack
     * the moment it is ready, so an import cut short keeps what it got.
     */
    fun addTo(
        store: StickerPackStore,
        packId: String,
        incoming: List<Incoming>,
        now: Long = System.currentTimeMillis(),
        normalize: (ByteArray) -> ProcessedSticker? = { bytes ->
            (StickerImage.process(bytes) as? StickerImage.Result.Ok)?.sticker
        },
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
    ): StickerImportResult {
        val before = store.pack(packId) ?: return StickerImportResult.Failed
        val repairs = ArrayList<ContentText>()
        val room = (StickerPackStore.MAX_STICKERS_PER_PACK - before.stickers.size).coerceAtLeast(0)
        if (incoming.size > room) {
            val all = before.stickers.size + incoming.size
            repairs += ContentText(
                pluralsRes = R.plurals.core_content_sticker_repair_kept_first,
                quantity = all,
                args = listOf(all, StickerPackStore.MAX_STICKERS_PER_PACK),
            )
        }
        val taken = incoming.take(room)
        var added = 0
        var flattened = 0
        taken.forEachIndexed { index, item ->
            onProgress(index, taken.size)
            val processed = readied(item, normalize, repairs) ?: return@forEachIndexed
            val result = store.addSticker(
                packId = packId,
                processed = processed,
                name = item.name,
                keywords = item.emojis,
                now = now,
                origin = item.origin,
            )
            if (result is StickerAddResult.Added) {
                added++
                if (processed.flattened) flattened++
            } else {
                repairs += ContentText(R.string.core_content_sticker_repair_not_saved, args = listOf(item.label))
            }
        }
        onProgress(taken.size, taken.size)
        if (flattened > 0) repairs += flattenedNote(flattened)
        val after = store.pack(packId)
        return when {
            added == 0 && repairs.isNotEmpty() -> StickerImportResult.NoStickers(repairs)
            added == 0 || after == null -> StickerImportResult.Failed
            else -> StickerImportResult.Imported(after, repairs, added)
        }
    }

    /**
     * Which of a set's stickers, in its order, [pack] does not have: the
     * indexes of [set], each an origin and an emoji.
     *
     * By origin where the pack's stickers carry one. One imported before they
     * did is matched by its emoji, in order: the first free place in the set
     * with that emoji, after the place of the sticker before it. An import
     * keeps the set's order, so what is left over is what it dropped.
     */
    fun missingFrom(pack: StickerPack, set: List<Pair<String, String>>): Set<Int> {
        val have = pack.stickers.mapNotNullTo(HashSet()) { it.origin.ifBlank { null } }
        val taken = set.indices.filterTo(HashSet()) { set[it].first in have }
        var from = 0
        for (sticker in pack.stickers) {
            if (sticker.origin.isNotBlank()) continue
            val at = (from until set.size).firstOrNull { index ->
                val emoji = set[index].second
                index !in taken && (emoji.isBlank() || emoji in sticker.keywords)
            } ?: continue
            taken += at
            from = at + 1
        }
        return set.indices.filterTo(LinkedHashSet()) { it !in taken }
    }

    private fun flattenedNote(count: Int) = ContentText(
        pluralsRes = R.plurals.core_content_sticker_repair_flattened,
        quantity = count,
        args = listOf(count),
    )

    /**
     * [incoming] cut down to the ones the user ticked (#965): the [chosen]
     * indexes, and every sticker with nothing to show, so that a missing
     * picture still gets its repair note in the report rather than quietly
     * disappearing with the stickers the user left out.
     */
    fun <T> chosenOf(items: List<T>, chosen: Set<Int>, pickable: (T) -> Boolean): List<T> =
        items.filterIndexed { index, item -> index in chosen || !pickable(item) }

    /** The sticker [item] becomes, or null with the reason in [repairs]. */
    private fun readied(
        item: Incoming,
        normalize: (ByteArray) -> ProcessedSticker?,
        repairs: MutableList<ContentText>,
    ): ProcessedSticker? {
        item.problem?.let {
            repairs += it
            return null
        }
        val bytes = item.read()
        if (bytes == null) {
            repairs += ContentText(R.string.core_content_sticker_repair_image_missing, args = listOf(item.label))
            return null
        }
        return normalize(bytes) ?: run {
            repairs += ContentText(R.string.core_content_sticker_repair_image_unreadable, args = listOf(item.label))
            null
        }
    }

    /** Writes one sticker into [packDir], or notes in [repairs] why it was dropped. */
    private fun keep(
        item: Incoming,
        packDir: File,
        now: Long,
        normalize: (ByteArray) -> ProcessedSticker?,
        repairs: MutableList<ContentText>,
    ): CustomSticker? {
        val processed = readied(item, normalize, repairs) ?: return null
        val id = StickerPackStore.newStickerId()
        val fileName = StickerPackStore.fileNameFor(id, processed.mime)
        val ok = runCatching { File(packDir, fileName).writeBytes(processed.bytes); true }.getOrDefault(false)
        if (!ok) {
            repairs += ContentText(R.string.core_content_sticker_repair_not_saved, args = listOf(item.label))
            return null
        }
        return CustomSticker(
            id = id,
            fileName = fileName,
            mime = processed.mime,
            name = item.name.trim(),
            keywords = item.emojis,
            animated = processed.animated,
            aspectRatio = processed.aspectRatio,
            addedAt = if (item.addedAt > 0) item.addedAt else now,
            origin = item.origin,
        )
    }
}
