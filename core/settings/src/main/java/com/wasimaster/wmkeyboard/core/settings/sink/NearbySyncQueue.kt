package com.wasimaster.wmkeyboard.core.settings.sink

import android.content.Context
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/**
 * Where this device stands with one device it syncs with over KDE Connect,
 * a phone or a computer (#308).
 *
 * There is no list of changes to replay: a sync file carries everything its
 * device knows, stamped entry by entry (see
 * [com.wasimaster.wmkeyboard.core.settings.sync.SyncFile]), so the newest
 * file holds every change made since the last one, and older ones are of no
 * use to anyone. The queue for a device is that one file, in its mailbox
 * ([NearbySync.dir]), and this record of whether the device has it.
 */
data class NearbyPeer(
    /** Our newest sync file for the device, by name and SHA-256 hex. */
    val pendingName: String = "",
    val pendingHash: String = "",
    /** When that file was written, so a change that waits can say since when. */
    val queuedAtMs: Long = 0L,
    /** When a file was last handed to the link for the device. */
    val sentAtMs: Long = 0L,
    /** The file the device last said it kept, and when it said so. */
    val deliveredHash: String = "",
    val deliveredAtMs: Long = 0L,
    /** When the device's own file last arrived here. */
    val receivedAtMs: Long = 0L,
) {
    /** A file of ours that the device has not said it kept. */
    val waiting: Boolean get() = pendingHash.isNotEmpty() && pendingHash != deliveredHash

    /**
     * Waiting, but handed over since it was written: the device is a version
     * from before it answered, or the link dropped before its answer came.
     * Either way the file goes again the next time the two meet.
     */
    val sentUnconfirmed: Boolean get() = waiting && sentAtMs > 0L && sentAtMs >= queuedAtMs

    /** When the two last swapped anything, either way; 0 for never. */
    val lastExchangeMs: Long get() = maxOf(deliveredAtMs, receivedAtMs)
}

/**
 * The outbound queue for every device synced over KDE Connect, by its KDE
 * Connect id, kept in one small file beside the mailboxes.
 *
 * A pass writes our file into a device's mailbox and [enqueue]s it; the link
 * sends it when the device is in reach ([sent]); the device answers once it
 * has kept it ([delivered]). Until then the device counts as [NearbyPeer.waiting],
 * which is what the background look for it ([com.wasimaster.wmkeyboard.core.settings.sync.NearbySyncScheduler])
 * and the sync screen read. Pure apart from the file, so the rules are testable
 * on the JVM: pass a null [file] to keep it in memory.
 */
class NearbySyncQueue(private val file: File?) {

    private val lock = Any()

    /** False while the file could not be read, before the first unlock: read it again rather than write over it. */
    private var loaded = false

    private val _peers = MutableStateFlow<Map<String, NearbyPeer>>(emptyMap())
    val peers: StateFlow<Map<String, NearbyPeer>> = _peers.asStateFlow()

    init {
        synchronized(lock) { ensureLoaded() }
    }

    fun peer(deviceId: String): NearbyPeer = synchronized(lock) {
        ensureLoaded()
        _peers.value[deviceId] ?: NearbyPeer()
    }

    /** The devices something of ours waits for. */
    fun waiting(): Set<String> = synchronized(lock) {
        ensureLoaded()
        _peers.value.filterValues { it.waiting }.keys
    }

    /**
     * Our newest file [name] for [deviceId], just written to its mailbox. The
     * same file again (a pass that changed nothing) keeps the time it was
     * first queued.
     */
    fun enqueue(deviceId: String, name: String, hash: String, nowMs: Long) = change(deviceId) { p ->
        if (p.pendingHash == hash && p.pendingName == name) p
        else p.copy(pendingName = name, pendingHash = hash, queuedAtMs = nowMs)
    }

    /** The file whose hash is [hash] went out over the link to [deviceId]. */
    fun sent(deviceId: String, hash: String, nowMs: Long) = change(deviceId) { p ->
        if (p.pendingHash == hash) p.copy(sentAtMs = nowMs) else p
    }

    /**
     * [deviceId] kept our file [hash]. True when that was the file waiting.
     * An answer for an older file changes nothing: the newer one still waits,
     * and holds everything the older one did.
     */
    fun delivered(deviceId: String, hash: String, nowMs: Long): Boolean {
        var hit = false
        change(deviceId) { p ->
            if (p.pendingHash.isNotEmpty() && p.pendingHash == hash) {
                hit = true
                p.copy(deliveredHash = hash, deliveredAtMs = nowMs)
            } else {
                p
            }
        }
        return hit
    }

    /** [deviceId]'s own file arrived. */
    fun received(deviceId: String, nowMs: Long) = change(deviceId) { it.copy(receivedAtMs = nowMs) }

    /** Drops what is known about [deviceId]: it is no longer synced with. */
    fun forget(deviceId: String) = synchronized(lock) {
        ensureLoaded()
        if (deviceId !in _peers.value) return@synchronized
        _peers.value = _peers.value - deviceId
        save()
    }

    private fun change(deviceId: String, transform: (NearbyPeer) -> NearbyPeer) = synchronized(lock) {
        if (deviceId.isBlank()) return@synchronized
        ensureLoaded()
        val before = _peers.value[deviceId] ?: NearbyPeer()
        val after = transform(before)
        if (after == before && deviceId in _peers.value) return@synchronized
        _peers.value = _peers.value + (deviceId to after)
        save()
    }

    private fun ensureLoaded() {
        if (loaded) return
        val target = file
        if (target == null || !target.exists()) {
            loaded = true
            return
        }
        val text = runCatching { target.readText() }.getOrNull() ?: return
        loaded = true
        _peers.value = decode(text)
    }

    private fun save() {
        val target = file ?: return
        if (!loaded) return
        runCatching {
            target.parentFile?.mkdirs()
            val part = File(target.parentFile, target.name + ".part")
            part.writeText(encode(_peers.value))
            if (!part.renameTo(target)) {
                target.delete()
                if (!part.renameTo(target)) part.delete()
            }
        }
    }

    companion object {
        const val FILE = "nearby_queue.json"

        private val json = Json { ignoreUnknownKeys = true }

        @Volatile
        private var shared: NearbySyncQueue? = null

        /** The one queue of this process, in credential-protected storage. */
        fun of(context: Context): NearbySyncQueue =
            shared ?: synchronized(this) {
                shared ?: NearbySyncQueue(File(context.applicationContext.noBackupFilesDir, FILE)).also { shared = it }
            }

        /** How a sync file is named in an answer: SHA-256 of its bytes, lowercase hex. */
        fun hashOf(bytes: ByteArray): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
            val out = StringBuilder(digest.size * 2)
            for (b in digest) {
                val v = b.toInt() and 0xFF
                out.append(HEX[v ushr 4]).append(HEX[v and 0x0F])
            }
            return out.toString()
        }

        private const val HEX = "0123456789abcdef"

        /**
         * Our file [name] for [deviceId], just written to its mailbox: queued,
         * and handed to the link if it is up. Out of reach is not a failure:
         * the file waits in the mailbox, and goes when the device is back.
         * True when it went now.
         */
        fun push(
            context: Context,
            deviceId: String,
            name: String,
            bytes: ByteArray,
            nowMs: Long = System.currentTimeMillis(),
        ): Boolean {
            val queue = of(context)
            val hash = hashOf(bytes)
            queue.enqueue(deviceId, name, hash, nowMs)
            val went = NearbySync.transport?.send(deviceId, name, bytes) == true
            if (went) queue.sent(deviceId, hash, nowMs)
            return went
        }

        fun encode(peers: Map<String, NearbyPeer>): String = buildJsonObject {
            put("version", JsonPrimitive(1))
            put(
                "peers",
                buildJsonObject {
                    for ((id, p) in peers) {
                        put(
                            id,
                            buildJsonObject {
                                put("name", JsonPrimitive(p.pendingName))
                                put("hash", JsonPrimitive(p.pendingHash))
                                put("queuedAt", JsonPrimitive(p.queuedAtMs))
                                put("sentAt", JsonPrimitive(p.sentAtMs))
                                put("delivered", JsonPrimitive(p.deliveredHash))
                                put("deliveredAt", JsonPrimitive(p.deliveredAtMs))
                                put("receivedAt", JsonPrimitive(p.receivedAtMs))
                            },
                        )
                    }
                },
            )
        }.toString()

        /** An unreadable file is an empty queue: the worst that costs is one file sent again. */
        fun decode(text: String): Map<String, NearbyPeer> = runCatching {
            val peers = json.parseToJsonElement(text).jsonObject["peers"]?.jsonObject ?: return@runCatching emptyMap<String, NearbyPeer>()
            peers.mapNotNull { (id, element) ->
                val o = element as? JsonObject ?: return@mapNotNull null
                fun str(key: String) = o[key]?.jsonPrimitive?.contentOrNull.orEmpty()
                fun num(key: String) = o[key]?.jsonPrimitive?.longOrNull ?: 0L
                id to NearbyPeer(
                    pendingName = str("name"),
                    pendingHash = str("hash"),
                    queuedAtMs = num("queuedAt"),
                    sentAtMs = num("sentAt"),
                    deliveredHash = str("delivered"),
                    deliveredAtMs = num("deliveredAt"),
                    receivedAtMs = num("receivedAt"),
                )
            }.toMap()
        }.getOrDefault(emptyMap())
    }
}
