package com.wasimaster.wmkeyboard.core.theme

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

/** The parts of the wallpaper backdrop that need no phone. */
class WallpaperBackdropTest {

    @Test
    fun `a band name is read loosely and defaults to the bottom`() {
        assertEquals(WallpaperBand.CENTER, wallpaperBandOrDefault("center"))
        assertEquals(WallpaperBand.TOP, wallpaperBandOrDefault("TOP"))
        assertEquals(WallpaperBand.BOTTOM, wallpaperBandOrDefault(null))
        assertEquals(WallpaperBand.BOTTOM, wallpaperBandOrDefault("sideways"))
    }

    @Test
    fun `a run of reads lets the wallpaper go once, after the last`() = runBlocking {
        val ran = mutableListOf<Int>()
        val quiet = AfterQuiet(this, quietMs = 20)
        repeat(5) { quiet.restart { ran += it } }
        assertEquals(emptyList<Int>(), ran)
        waitForAll()
        assertEquals(listOf(4), ran)

        // A read after the wallpaper was let go starts a wait of its own.
        quiet.restart { ran += 5 }
        waitForAll()
        assertEquals(listOf(4, 5), ran)
    }

    private suspend fun CoroutineScope.waitForAll() = coroutineContext.job.children.toList().joinAll()
}
