package com.wasimaster.wmkeyboard.core.addons

import com.wasimaster.wmkeyboard.content.R as ContentR
import com.wasimaster.wmkeyboard.core.content.ContentText
import com.wasimaster.wmkeyboard.core.endpoints.ServiceEndpoint
import com.wasimaster.wmkeyboard.core.endpoints.ServiceEndpoints
import com.wasimaster.wmkeyboard.core.netlog.NetSource
import com.wasimaster.wmkeyboard.core.netlog.NoInternetPermissionException
import com.wasimaster.wmkeyboard.core.stickers.StickerImportResult
import com.wasimaster.wmkeyboard.core.stickers.StickerPack
import com.wasimaster.wmkeyboard.core.stickers.StickerPackAdoption
import com.wasimaster.wmkeyboard.core.stickers.StickerPackStore
import com.wasimaster.wmkeyboard.core.stickers.telegram.TelegramSticker
import com.wasimaster.wmkeyboard.core.stickers.telegram.TelegramStickerSet
import com.wasimaster.wmkeyboard.core.tools.ToolHttp
import com.wasimaster.wmkeyboard.core.tools.ToolHttpException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

/**
 * Fetches Telegram sticker sets through the Bot API.
 *
 * Telegram keeps its stickers behind its own protocol, and the one door that
 * opens without signing in to a Telegram account is a bot's: `getStickerSet`
 * lists a set, `getFile` turns one sticker into a path, and the file is read
 * from under the bot's file root. A bot is free and takes a minute to make
 * with @BotFather, and its token is the user's own, so the requests are theirs
 * as well. The token sits in every address; the network log shows `{token}`
 * in its place.
 *
 * Downloaded stickers are kept under `cacheDir/telegram_stickers/<set>/`,
 * named by the file's unique id, so that the preview and the import that
 * follows it download each file once. Trimmed by [trimCache].
 *
 * Telegram allows a bot only so many requests in a burst and answers the rest
 * with 429 and how long to wait. An import asks for two files a sticker, and a
 * full set is 120 stickers, so it can hit that wall partway through. Every
 * download of the import then waits as long as Telegram asks, together, and a
 * sticker is tried again after a dropped connection or a server error too.
 */
object TelegramStickerDownloads {

    sealed interface SetOutcome {
        data class Ok(val set: TelegramStickerSet) : SetOutcome

        /** Telegram has no set by that name. */
        data object NotFound : SetOutcome

        /** Telegram refused the token: mistyped, or revoked in @BotFather. */
        data object BadToken : SetOutcome

        data class Failed(val error: Throwable) : SetOutcome
    }

    /** What [import] is doing, for the progress line. */
    enum class Phase { DOWNLOADING, ADDING }

    private const val CACHE_DIR = "telegram_stickers"
    private const val MAX_STICKER_BYTES = 3L * 1024 * 1024
    private const val MAX_CACHE_BYTES = 32L * 1024 * 1024
    private const val PARALLEL_DOWNLOADS = 4
    private const val HTTP_BAD_REQUEST = 400
    private const val HTTP_UNAUTHORIZED = 401
    private const val HTTP_NOT_FOUND = 404
    private const val HTTP_TOO_MANY_REQUESTS = 429
    private const val RETRY_AFTER = "Retry-After"

    /** Tries of one sticker in an import, the first included. */
    private const val MAX_ATTEMPTS = 6

    /** The first pause before trying a sticker again; it doubles with each try. */
    private const val FIRST_RETRY_MS = 1_000L

    /** The longest one pause lasts, whatever Telegram asks. */
    private const val MAX_WAIT_MS = 120_000L

    /**
     * Monotonic milliseconds before which an import starts no request. Telegram
     * counts requests per bot, so a 429 to one download is the answer every
     * other download would get too: they all wait it out together, rather than
     * each spending its tries against the same wall.
     */
    private val quietUntil = AtomicLong(0L)

    /** Telegram's "too many requests", with the wait it asked for when it named one. */
    private class TooManyRequests(val waitMs: Long?) :
        ToolHttpException(ToolHttp.statusMessageRes(HTTP_TOO_MANY_REQUESTS), HTTP_TOO_MANY_REQUESTS)

    private fun base(): String = ServiceEndpoints.base(ServiceEndpoint.TELEGRAM_BOT_API)

    /** The address a link's confirm names: where the requests go. Carries no token. */
    fun hostUrl(): String = base()

    private fun setUrl(token: String, name: String): String =
        "${base()}/bot$token/getStickerSet?name=${ToolHttp.encode(name)}"

    private fun fileInfoUrl(token: String, fileId: String): String =
        "${base()}/bot$token/getFile?file_id=${ToolHttp.encode(fileId)}"

    private fun fileUrl(token: String, path: String): String = "${base()}/file/bot$token/$path"

    /** Asks Telegram for the set called [name]. Blocking. */
    fun stickerSet(token: String, name: String): SetOutcome {
        val key = TelegramStickerSet.tokenOrNull(token) ?: return SetOutcome.BadToken
        if (!TelegramStickerSet.isSetName(name)) return SetOutcome.NotFound
        return try {
            val body = ToolHttp.get(
                setUrl(key, name),
                source = NetSource.TELEGRAM_STICKERS,
                route = "/bot{token}/getStickerSet",
            )
            TelegramStickerSet.parse(body)?.let { SetOutcome.Ok(it) } ?: SetOutcome.NotFound
        } catch (e: ToolHttpException) {
            // The Bot API answers a set it does not have with 400
            // (STICKERSET_INVALID), a wrong token with 401, and a token that
            // is not even shaped like one with 404.
            when (e.status) {
                HTTP_BAD_REQUEST -> SetOutcome.NotFound
                HTTP_UNAUTHORIZED, HTTP_NOT_FOUND -> SetOutcome.BadToken
                else -> SetOutcome.Failed(e)
            }
        } catch (e: IOException) {
            SetOutcome.Failed(e)
        }
    }

    /** One sticker of [setName], from the cache or the network. Blocking. */
    @Throws(IOException::class)
    fun sticker(token: String, setName: String, sticker: TelegramSticker, cacheDir: File): File? =
        file(token, setName, sticker.fileId, sticker.uniqueId, cacheDir)

    /** The small still Telegram made of [sticker], or null when it made none. Blocking. */
    @Throws(IOException::class)
    fun thumbnail(token: String, setName: String, sticker: TelegramSticker, cacheDir: File): File? {
        if (sticker.thumbId.isBlank() || sticker.thumbUniqueId.isBlank()) return null
        return file(token, setName, sticker.thumbId, "thumb_${sticker.thumbUniqueId}", cacheDir)
    }

    /**
     * A file by [fileId], cached under [cacheName]. Throws [IOException] when
     * the network is what failed, and returns null when Telegram had no path
     * for it.
     *
     * While Telegram has asked for a pause ([quietUntil]) a file that is not
     * cached fails at once instead of asking again, so the preview grid does
     * not prolong the wait an import is sitting out. The import itself has
     * already waited, and passes [heedPause] false.
     */
    @Throws(IOException::class)
    private fun file(
        token: String,
        setName: String,
        fileId: String,
        cacheName: String,
        cacheDir: File,
        heedPause: Boolean = true,
    ): File? {
        val key = TelegramStickerSet.tokenOrNull(token) ?: return null
        val dir = setDir(cacheDir, setName) ?: return null
        val cached = File(dir, cacheName)
        if (cached.isFile && cached.length() > 0) {
            cached.setLastModified(System.currentTimeMillis())
            return cached
        }
        if (heedPause) {
            val left = quietUntil.get() - nowMs()
            if (left > 0) throw TooManyRequests(left)
        }
        val info = fileInfo(key, fileId)
        val path = TelegramStickerSet.filePath(info) ?: return null
        // Named per request: the preview grid and an import may want the same
        // file at the same moment.
        val part = File(dir, "$cacheName.${System.nanoTime()}.part")
        return try {
            ToolHttp.download(
                fileUrl(key, path), part, maxBytes = MAX_STICKER_BYTES,
                source = NetSource.TELEGRAM_STICKERS, route = "/file/bot{token}/{file}",
            )
            if (part.renameTo(cached) || cached.isFile) cached else null
        } finally {
            part.delete()
        }
    }

    /**
     * The `getFile` answer for [fileId]. Read through [ToolHttp.exchange]
     * because a 429 says how long to wait in its body (`retry_after`), and
     * maybe in a `Retry-After` header, and [ToolHttp.get] keeps neither.
     */
    @Throws(IOException::class)
    private fun fileInfo(key: String, fileId: String): String = ToolHttp.exchange(
        fileInfoUrl(key, fileId),
        method = "GET",
        wantHeaders = setOf(RETRY_AFTER),
        timeoutMs = 10_000,
        source = NetSource.TELEGRAM_STICKERS,
        route = "/bot{token}/getFile",
    ) { answer ->
        val body = answer.body?.readText().orEmpty()
        when (answer.status) {
            in 200..299 -> body
            HTTP_TOO_MANY_REQUESTS -> {
                val seconds = answer.headers[RETRY_AFTER]?.trim()?.toLongOrNull()?.takeIf { it >= 0 }
                    ?: TelegramStickerSet.retryAfterSeconds(body)
                val waitMs = seconds?.times(1_000)?.coerceAtMost(MAX_WAIT_MS)
                // Held here too, so a 429 the preview got also pauses an import.
                waitMs?.let { holdOff(nowMs() + it) }
                throw TooManyRequests(waitMs)
            }
            else -> throw ToolHttp.httpFailure(answer.status, body, answer.headers)
        }
    }

    /**
     * Downloads every sticker of [set] and registers them with [store] as one
     * pack. Animated and video stickers are turned into animated WebP on the
     * way in, which is the slow part, and why [only] exists: when given, it
     * names the [TelegramSticker.uniqueId]s the user ticked in the preview
     * (#965), and the rest are neither downloaded nor converted.
     *
     * A sticker whose download still fails after its retries is dropped with
     * a note saying so; one Telegram has no file for is dropped as missing.
     * Throws [IOException] when not one sticker could be fetched and the
     * network is why.
     *
     * [into] is the pack an earlier import of the set made: the stickers go to
     * the end of it instead of into a new one.
     */
    @Throws(IOException::class)
    suspend fun import(
        store: StickerPackStore,
        token: String,
        set: TelegramStickerSet,
        defaultName: String,
        cacheDir: File,
        only: Set<String>? = null,
        into: String? = null,
        onProgress: (phase: Phase, done: Int, total: Int) -> Unit,
    ): StickerImportResult = withContext(Dispatchers.IO) {
        // Numbered before the cut, so a repair note names a sticker by its
        // place in the set the user looked at.
        val numbered = set.stickers.withIndex().filter { only == null || it.value.uniqueId in only }
        val wanted = numbered.map { it.value }
        val fetching = minOf(wanted.size, StickerPackStore.MAX_STICKERS_PER_PACK)
        val fetched = download(token, set.name, wanted, cacheDir) { done ->
            onProgress(Phase.DOWNLOADING, done, fetching)
        }
        ensureActive()
        val incoming = numbered.map { (index, sticker) ->
            val label = "${sticker.emoji} #${index + 1}".trim()
            StickerPackAdoption.Incoming(
                label = label,
                emojis = listOfNotNull(sticker.emoji.takeIf { it.isNotBlank() }),
                origin = sticker.uniqueId,
                problem = if (sticker.uniqueId in fetched.failed) {
                    ContentText(ContentR.string.core_content_sticker_repair_not_downloaded, args = listOf(label))
                } else {
                    null
                },
                read = { fetched.files[sticker.uniqueId]?.takeIf { it.isFile }?.readBytes() },
            )
        }
        if (into != null) {
            return@withContext StickerPackAdoption.addTo(
                store = store,
                packId = into,
                incoming = incoming,
                onProgress = { done, total -> onProgress(Phase.ADDING, done, total) },
            )
        }
        StickerPackAdoption.adopt(
            store = store,
            name = set.title.ifBlank { defaultName },
            incoming = incoming,
            source = StickerPack.telegramSource(set.name),
            onProgress = { done, total -> onProgress(Phase.ADDING, done, total) },
        )
    }

    /** What [download] got: the files by unique id, and the ids whose download kept failing. */
    private class Fetched(val files: Map<String, File>, val failed: Set<String>)

    private suspend fun download(
        token: String,
        setName: String,
        wanted: List<TelegramSticker>,
        cacheDir: File,
        onDone: (Int) -> Unit,
    ): Fetched = coroutineScope {
        val gate = Semaphore(PARALLEL_DOWNLOADS)
        val done = AtomicInteger(0)
        val networkFailure = AtomicReference<IOException?>(null)
        onDone(0)
        val results = wanted.take(StickerPackStore.MAX_STICKERS_PER_PACK).map { sticker ->
            async {
                gate.withPermit {
                    ensureActive()
                    val result = try {
                        Result.success(stickerWithRetries(token, setName, sticker, cacheDir))
                    } catch (e: IOException) {
                        networkFailure.set(e)
                        Result.failure(e)
                    }
                    onDone(done.incrementAndGet())
                    sticker.uniqueId to result
                }
            }
        }.awaitAll()
        val files = results.mapNotNull { (id, result) -> result.getOrNull()?.let { id to it } }.toMap()
        if (files.isEmpty()) networkFailure.get()?.let { throw it }
        Fetched(files, results.filter { it.second.isFailure }.mapTo(HashSet()) { it.first })
    }

    /**
     * [sticker], tried again when the failure is one that passes: Telegram
     * asking for a pause, a server error, a connection that dropped or timed
     * out. A refusal that will not change (a bad token, a file over the cap,
     * a build with no internet) is thrown at once, and so is the last failure
     * after [MAX_ATTEMPTS] tries.
     */
    @Throws(IOException::class)
    private suspend fun stickerWithRetries(
        token: String,
        setName: String,
        sticker: TelegramSticker,
        cacheDir: File,
    ): File? {
        var attempt = 0
        while (true) {
            val quiet = quietUntil.get() - nowMs()
            if (quiet > 0) delay(quiet)
            try {
                return file(token, setName, sticker.fileId, sticker.uniqueId, cacheDir, heedPause = false)
            } catch (e: IOException) {
                attempt++
                if (attempt >= MAX_ATTEMPTS || !passes(e)) throw e
                val backoff = FIRST_RETRY_MS shl (attempt - 1)
                if (e is ToolHttpException && e.status == HTTP_TOO_MANY_REQUESTS) {
                    // Held for every download, and waited out at the top of the loop.
                    val wait = ((e as? TooManyRequests)?.waitMs ?: backoff).coerceAtMost(MAX_WAIT_MS)
                    holdOff(nowMs() + wait)
                } else {
                    delay(backoff)
                }
            }
        }
    }

    private fun passes(e: IOException): Boolean = when (e) {
        is NoInternetPermissionException -> false
        is ToolHttpException -> e.status == HTTP_TOO_MANY_REQUESTS || e.status in 500..599
        else -> true
    }

    private fun holdOff(until: Long) {
        while (true) {
            val current = quietUntil.get()
            if (current >= until || quietUntil.compareAndSet(current, until)) return
        }
    }

    private fun nowMs(): Long = System.nanoTime() / 1_000_000

    private fun setDir(cacheDir: File, setName: String): File? {
        if (!TelegramStickerSet.isSetName(setName)) return null
        return File(File(cacheDir, CACHE_DIR), setName.lowercase()).apply { mkdirs() }
    }

    /** Deletes the least recently used cached files once the cache passes its cap. */
    fun trimCache(cacheDir: File) {
        val files = File(cacheDir, CACHE_DIR).walkTopDown().filter { it.isFile }.toList()
        var total = files.sumOf { it.length() }
        if (total <= MAX_CACHE_BYTES) return
        for (file in files.sortedBy { it.lastModified() }) {
            if (total <= MAX_CACHE_BYTES) break
            total -= file.length()
            file.delete()
        }
    }
}
