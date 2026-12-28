package com.wasimaster.wmkeyboard.core.kdeconnect

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.put
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.InputStream
import java.io.OutputStream

/** When the computer's covers are fetched, and when they are let go. */
class AlbumArtTest {

    /** One paired computer, with [launch] held back until [runLaunched]. */
    private class FakeHost : KdePluginHost {
        var computer: KdeDevice? = KdeDevice(id = PC, name = "PC", type = KdeDeviceType.DESKTOP)
        var reachable = true
        var downloads = true
        val sent = ArrayList<KdePacket>()
        private val launched = ArrayList<suspend () -> Unit>()

        fun runLaunched() {
            val blocks = launched.toList()
            launched.clear()
            runBlocking { blocks.forEach { it() } }
        }

        override val config = KdeEngineConfig()
        override val fileSink: KdeFileSink? = null
        override fun now() = 0L
        override fun send(deviceId: String, packet: KdePacket): Boolean {
            if (reachable) sent += packet
            return reachable
        }
        override fun device(deviceId: String) = computer?.takeIf { it.id == deviceId }
        override fun update(deviceId: String, change: (KdeDevice) -> KdeDevice) {
            computer = computer?.let(change)
        }
        override fun emit(event: KdeEvent) = Unit
        override fun connectedIds() = listOf(PC)
        override fun upload(
            deviceId: String,
            header: KdePacket,
            size: Long,
            source: InputStream,
            cancelled: () -> Boolean,
            onProgress: (Long) -> Unit,
        ) = false
        override fun download(
            deviceId: String,
            packet: KdePacket,
            sink: OutputStream,
            cancelled: () -> Boolean,
            onProgress: (Long) -> Unit,
        ): Boolean {
            if (downloads) sink.write(COVER)
            return downloads
        }
        override fun launch(block: suspend () -> Unit) {
            launched += block
        }
    }

    private val host = FakeHost()
    private val fetched = ArrayList<String>()
    private var answer: ByteArray? = COVER
    private val mpris = MprisRemotePlugin(host) { url ->
        fetched += url
        answer
    }

    private fun plays(url: String, sendsCovers: Boolean = true) = mpris.onPacket(
        PC,
        kdePacket(KdeTypes.MPRIS) {
            put("player", PLAYER)
            put("title", "A Song")
            put("isPlaying", true)
            put("albumArtUrl", url)
            put("supportAlbumArtPayload", sendsCovers)
        },
    )

    private fun sendsCover(url: String) = mpris.onPacket(
        PC,
        kdePacket(KdeTypes.MPRIS) {
            put("player", PLAYER)
            put("transferringAlbumArt", true)
            put("albumArtUrl", url)
        }.copy(payloadSize = COVER.size.toLong(), payloadPort = 1739),
    )

    private fun coverRequests() = host.sent.count { it.string("albumArtUrl") != null }

    @Test
    fun `a song that starts fetches nothing by itself`() {
        plays(WEB)
        plays(LOCAL)
        host.runLaunched()
        assertTrue(fetched.isEmpty())
        assertEquals(0, coverRequests())
    }

    @Test
    fun `a cover asked for is fetched once`() {
        plays(WEB)
        mpris.requestArt(PC, PLAYER)
        mpris.requestArt(PC, PLAYER)
        host.runLaunched()
        assertArrayEquals(COVER, mpris.art(WEB))
        assertEquals(1, host.computer!!.mpris.artRevision)

        mpris.requestArt(PC, PLAYER)
        host.runLaunched()
        assertEquals(listOf(WEB), fetched)
    }

    @Test
    fun `a failed download can be asked for again`() {
        plays(WEB)
        answer = null
        mpris.requestArt(PC, PLAYER)
        host.runLaunched()
        assertNull(mpris.art(WEB))

        answer = COVER
        mpris.requestArt(PC, PLAYER)
        host.runLaunched()
        assertArrayEquals(COVER, mpris.art(WEB))
    }

    @Test
    fun `a cover pushed out can be asked for again`() {
        val urls = List(9) { "$WEB$it" }
        for (url in urls + urls.first()) {
            plays(url)
            mpris.requestArt(PC, PLAYER)
            host.runLaunched()
            assertArrayEquals(COVER, mpris.art(url))
        }
        assertEquals(10, fetched.size)
    }

    @Test
    fun `a local cover is asked of the computer once it says it can send one`() {
        plays(LOCAL, sendsCovers = false)
        mpris.requestArt(PC, PLAYER)
        assertEquals(0, coverRequests())

        plays(LOCAL)
        mpris.requestArt(PC, PLAYER)
        mpris.requestArt(PC, PLAYER)
        assertEquals(1, coverRequests())

        host.downloads = false
        sendsCover(LOCAL)
        host.runLaunched()
        assertNull(mpris.art(LOCAL))

        host.downloads = true
        mpris.requestArt(PC, PLAYER)
        assertEquals(2, coverRequests())
        sendsCover(LOCAL)
        host.runLaunched()
        assertArrayEquals(COVER, mpris.art(LOCAL))
        assertTrue(fetched.isEmpty())
    }

    @Test
    fun `a request that could not be sent, or lost its link, can be made again`() {
        plays(LOCAL)
        host.reachable = false
        mpris.requestArt(PC, PLAYER)
        host.reachable = true
        mpris.requestArt(PC, PLAYER)
        assertEquals(1, coverRequests())

        mpris.onDisconnected(PC)
        plays(LOCAL)
        mpris.requestArt(PC, PLAYER)
        assertEquals(2, coverRequests())
    }

    @Test
    fun `a stop lets the covers go and drops the one still coming`() {
        plays(WEB)
        mpris.requestArt(PC, PLAYER)
        host.runLaunched()
        plays("$WEB?2")
        mpris.requestArt(PC, PLAYER)

        // As the engine's stop does it: the state first, then the covers.
        host.computer = null
        mpris.forgetArt()
        host.runLaunched()
        assertNull(mpris.art(WEB))
        assertNull(mpris.art("$WEB?2"))
    }

    private companion object {
        const val PC = "pc"
        const val PLAYER = "Music"
        const val WEB = "https://example.org/cover"
        const val LOCAL = "file:///home/me/cover.jpg"
        val COVER = byteArrayOf(1, 2, 3)
    }
}
