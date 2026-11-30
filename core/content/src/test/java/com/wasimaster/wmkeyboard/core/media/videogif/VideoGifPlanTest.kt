package com.wasimaster.wmkeyboard.core.media.videogif

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoGifPlanTest {

    private fun info(durationMs: Long, width: Int = 1920, height: Int = 1080) =
        VideoInfo(durationMs, width, height, width.toLong() * height)

    @Test
    fun `a short clip gets the full size and a long one smaller frames`() {
        assertEquals(480 to 270, VideoGifPlan.fit(1920, 1080, frames = 30))
        assertEquals(377 to 212, VideoGifPlan.fit(1920, 1080, frames = 100))
        assertEquals(212 to 377, VideoGifPlan.fit(1080, 1920, frames = 100))
    }

    @Test
    fun `a small video is never enlarged`() {
        assertEquals(200 to 100, VideoGifPlan.fit(200, 100, frames = 100))
        assertEquals(1 to 1, VideoGifPlan.fit(1, 1, frames = 1))
    }

    @Test
    fun `no GIF passes the limits, whatever the video's shape`() {
        val sizes = listOf(1, 2, 99, 240, 480, 481, 1080, 1920, 2304, 4096)
        for (width in sizes) for (height in sizes) for (frames in listOf(1, 5, 37, 61, 100)) {
            val (w, h) = VideoGifPlan.fit(width, height, frames)
            val name = "$width x $height, $frames frames: $w x $h"
            assertTrue(name, w in 1..minOf(width, VideoGifLimits.MAX_SIDE) && h in 1..minOf(height, VideoGifLimits.MAX_SIDE))
            assertTrue(name, w.toLong() * h * frames <= VideoGifLimits.MAX_PIXELS)
            val bytes = VideoGifPlan(0, frames, w, h, toTheEnd = true).maxBytes
            assertTrue("$name is up to $bytes bytes", bytes < 12_200_000)
        }
    }

    @Test
    fun `ten frames a second, for as long as the part is`() {
        fun frames(ms: Long) = VideoGifPlan.of(info(ms), VideoPart(ms)).frames
        assertEquals(100, frames(10_000))
        assertEquals(35, frames(3_456))
        assertEquals(34, frames(3_449))
        assertEquals(1, frames(40))
        assertEquals(100, frames(3_600_000))
        val part = VideoPart(60_000).startingAt(12_300).lasting(4_500)
        val plan = VideoGifPlan.of(info(60_000), part)
        assertEquals(12_300, plan.startMs)
        assertEquals(45, plan.frames)
        assertTrue(plan.toTheEnd)
    }

    @Test
    fun `a short video is used whole`() {
        for (ms in listOf(40L, 499L, 500L, 3_456L, 10_000L)) {
            val part = VideoPart(ms)
            assertTrue("$ms", part.whole)
            assertEquals(ms, part.lengthMs)
            assertEquals(ms, part.endMs)
        }
        assertFalse(VideoPart(3_456).lasting(2_000).whole)
    }

    @Test
    fun `a long video is never whole, and any part of it can be picked`() {
        val part = VideoPart(60_000)
        assertFalse(part.whole)
        assertEquals(0, part.startMs)
        assertEquals(10_000, part.endMs)
        assertEquals(59_500, part.lastStartMs)

        val nearEnd = part.startingAt(58_000)
        assertEquals(2_000, nearEnd.longestMs)
        assertEquals(60_000, nearEnd.endMs)
        // The length that was asked for is back once there is room for it.
        assertEquals(10_000, nearEnd.startingAt(5_000).lengthMs)

        assertEquals(59_500, part.startingAt(99_999).startMs)
        assertEquals(500, part.startingAt(99_999).lengthMs)
        assertEquals(0, part.startingAt(-500).startMs)
    }

    @Test
    fun `a part starts and ends on a tenth of a second, within the limits`() {
        val part = VideoPart(60_000)
        assertEquals(1_200, part.startingAt(1_249).startMs)
        assertEquals(1_300, part.startingAt(1_250).startMs)
        assertEquals(1_200, part.lasting(1_234).lengthMs)
        assertEquals(VideoGifLimits.MIN_LENGTH_MS, part.lasting(0).lengthMs)
        assertEquals(VideoGifLimits.MAX_LENGTH_MS, part.lasting(60_000).lengthMs)
    }

    @Test
    fun `a video that does not say its length is used from its start, and is never called whole`() {
        val part = VideoPart(0)
        assertFalse(part.whole)
        assertEquals(0, part.lastStartMs)
        assertEquals(0, part.startingAt(5_000).startMs)
        assertEquals(10_000, part.lengthMs)
        assertEquals(3_000, part.lasting(3_000).lengthMs)
        val plan = VideoGifPlan.of(info(0), part)
        assertEquals(100, plan.frames)
        assertFalse(plan.toTheEnd)
    }

    @Test
    fun `4K is decoded, or 1080p on a phone short of memory, either way up`() {
        val uhd = 3840L * 2160
        val hd = 1088L * 1920
        assertFalse(VideoGifLimits.tooLarge(uhd, tight = false))
        assertTrue(VideoGifLimits.tooLarge(uhd, tight = true))
        assertFalse(VideoGifLimits.tooLarge(hd, tight = true))
        assertTrue(VideoGifLimits.tooLarge(7680L * 4320, tight = false))
    }

    @Test
    fun `videos are told from the files the import already takes`() {
        assertTrue(VideoFiles.isVideo("video/mp4", "clip.mp4"))
        assertTrue(VideoFiles.isVideo("video/webm", "no extension"))
        assertTrue(VideoFiles.isVideo("VIDEO/MP4; codecs=avc1", "1234"))
        assertTrue(VideoFiles.isVideo(null, "clip.MOV"))
        assertTrue(VideoFiles.isVideo("application/octet-stream", "my.clip.mkv"))

        assertFalse(VideoFiles.isVideo("image/gif", "cat.gif"))
        assertFalse(VideoFiles.isVideo("image/webp", "cat.webp"))
        assertFalse(VideoFiles.isVideo("application/zip", "cats.zip"))
        assertFalse(VideoFiles.isVideo("audio/mp4", "song.mp4"))
        assertFalse(VideoFiles.isVideo("text/plain", "notes.mp4"))
        assertFalse(VideoFiles.isVideo(null, "cat.png"))
        assertFalse(VideoFiles.isVideo(null, "mp4"))
        // Told by name before, whatever type they came as, and still are.
        assertFalse(VideoFiles.isVideo("video/mp4", "cat.GIF"))
        assertFalse(VideoFiles.isVideo("video/mp4", "cat.webp"))
        assertFalse(VideoFiles.isVideo("video/mp4", "cats.zip"))
    }
}
