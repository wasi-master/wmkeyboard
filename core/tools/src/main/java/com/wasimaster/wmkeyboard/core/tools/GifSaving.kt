package com.wasimaster.wmkeyboard.core.tools

import com.wasimaster.wmkeyboard.core.tools.offlinegif.OfflineGifPacks
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.floatOrNull

/** What a GIF's long-press menu offers for the offline GIFs. */
enum class OfflineGifAction { ADD, REMOVE }

/**
 * Which online GIFs can be saved among the offline GIFs (#1640).
 *
 * Only a provider that plainly allows it is here. That is Wikimedia Commons:
 * it takes nothing that may not be copied and passed on, and asks for the
 * credit ([GifCredit]) to be kept. The others, when this was written:
 *  - GIPHY's best practices for its API forbid storing copies of its media
 *    (developers.giphy.com/docs/api/best-practices, "Prohibited Integration
 *    Practices").
 *  - KLIPY's requirements forbid keeping copies of its media without KLIPY's
 *    approval in writing (docs.klipy.com/integration-requirements, "Load
 *    KLIPY media directly").
 *  - GifCities, a MediaWiki other than Commons, and a plugin's own source do
 *    not plainly say, so they are left out too.
 */
object GifSaving {

    /**
     * What a saved GIF is known by, so it is never saved twice, or null for a
     * GIF that may not be saved. The page tells Commons from another
     * MediaWiki, whose page ids are numbers of its own.
     */
    fun key(item: GifItem): String? {
        if (item.source != GifSource.COMMONS || item.id.isEmpty()) return null
        val page = item.credit?.pageUrl ?: return null
        return if (page.startsWith(COMMONS_PAGES)) "commons:" + item.id else null
    }

    fun allowed(item: GifItem): Boolean = key(item) != null

    /**
     * Whether the phone may keep a file of [source]'s at all: a favourite's
     * copy, a sticker saved to a pack, a sent GIF kept for the next send.
     * Not KLIPY's or GIPHY's, for the reasons above; their GIFs load from the
     * provider each time.
     */
    fun mayKeepCopy(source: GifSource): Boolean = source != GifSource.KLIPY && source != GifSource.GIPHY

    /**
     * Whether a favourite or recent GIF from [source] is kept by its id alone.
     * GIPHY's best practices forbid keeping its media addresses as well as its
     * media, so its GIFs are asked for again by id each time the list is shown.
     * KLIPY's rules are about copies of the media and about leaving its
     * addresses as they came, so a KLIPY GIF keeps its address.
     */
    fun keptById(source: GifSource): Boolean = source == GifSource.GIPHY

    /** Whether [item] is a stored GIF with nothing but its id, still to be asked for ([keptById]). */
    fun needsLookup(item: GifItem): Boolean = keptById(item.source) && item.fullUrl.isEmpty()

    /** What the phone stores of [item]: all of it, or for a GIF [keptById], its id and where it came from. */
    fun storable(item: GifItem): GifItem =
        if (keptById(item.source)) GifItem(item.id, "", "", item.mime, 1f, item.source) else item

    /**
     * What the long-press menu offers for [item], given the keys of the GIFs
     * [saved] already. Adding one needs a build that can go [online].
     */
    fun action(item: GifItem, saved: Set<String>, online: Boolean): OfflineGifAction? {
        if (OfflineGifPacks.isSavedItem(item.id)) return OfflineGifAction.REMOVE
        val key = key(item) ?: return null
        return when {
            key in saved -> OfflineGifAction.REMOVE
            online -> OfflineGifAction.ADD
            else -> null
        }
    }

    /**
     * The page of the Commons file at [fullUrl], or null when the address is
     * not a file's own on Commons. A favourite stored before GIFs carried
     * their credit has only this to say where it came from.
     */
    internal fun commonsPage(fullUrl: String): String? {
        val path = fullUrl.substringBefore('?').removePrefix(COMMONS_FILES)
        // `c/c1/Cat.gif`: two folders from the name's hash, then the name.
        val parts = path.split('/')
        val isFile = parts.size == 3 && parts[0].length == 1 && parts[1].length == 2 && parts[2].isNotEmpty()
        return if (isFile && fullUrl.startsWith(COMMONS_FILES)) COMMONS_PAGES + "File:" + parts[2] else null
    }

    private const val COMMONS_PAGES = "https://commons.wikimedia.org/wiki/"
    private const val COMMONS_FILES = "https://upload.wikimedia.org/wikipedia/commons/"
}

/** A [GifItem] as the stores on the phone write it down. */
internal object GifItemJson {

    fun write(item: GifItem): Map<String, JsonPrimitive> = buildMap {
        put("id", JsonPrimitive(item.id))
        put("previewUrl", JsonPrimitive(item.previewUrl))
        put("fullUrl", JsonPrimitive(item.fullUrl))
        put("mime", JsonPrimitive(item.mime))
        put("aspectRatio", JsonPrimitive(item.aspectRatio))
        put("source", JsonPrimitive(item.source.name))
        put("title", JsonPrimitive(item.title))
        put("creator", JsonPrimitive(item.creator))
        item.credit?.let { credit ->
            put("author", JsonPrimitive(credit.author))
            put("license", JsonPrimitive(credit.license))
            put("licenseUrl", JsonPrimitive(credit.licenseUrl))
            put("pageUrl", JsonPrimitive(credit.pageUrl))
        }
    }

    /** Null when [obj] is missing what makes a GIF one, or names a source this version does not have. */
    fun read(obj: JsonObject): GifItem? {
        fun text(key: String) = (obj[key] as? JsonPrimitive)?.contentOrNull
        val id = text("id") ?: return null
        val fullUrl = text("fullUrl") ?: return null
        val source = text("source")?.let { name -> GifSource.entries.firstOrNull { it.name == name } } ?: return null
        val page = text("pageUrl") ?: if (source == GifSource.COMMONS) GifSaving.commonsPage(fullUrl) else null
        return GifItem(
            id = id,
            previewUrl = text("previewUrl") ?: fullUrl,
            fullUrl = fullUrl,
            mime = text("mime") ?: "image/gif",
            aspectRatio = (obj["aspectRatio"] as? JsonPrimitive)?.floatOrNull ?: 1f,
            source = source,
            title = text("title").orEmpty(),
            creator = text("creator").orEmpty(),
            credit = page?.let {
                GifCredit(
                    author = text("author").orEmpty(),
                    license = text("license").orEmpty(),
                    licenseUrl = text("licenseUrl").orEmpty(),
                    pageUrl = it,
                )
            },
        )
    }
}
