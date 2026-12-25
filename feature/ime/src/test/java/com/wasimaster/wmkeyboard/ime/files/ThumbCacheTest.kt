package com.wasimaster.wmkeyboard.ime.files

import android.graphics.Bitmap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The file grid's pictures are held by what they weigh, so a folder of big ones holds no more than one of small ones. */
@RunWith(RobolectricTestRunner::class)
class ThumbCacheTest {

    private fun picture(side: Int): Bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)

    @Test
    fun `a picture weighs its bytes`() {
        val cache = thumbCache()
        cache.put("a", picture(192))
        assertEquals(192 * 192 * 4, cache.size())
    }

    @Test
    fun `the oldest go first once the budget is spent, and no more than the budget is held`() {
        val cache = thumbCache()
        assertTrue(cache.maxSize() in (2 shl 20)..(6 shl 20))
        val more = cache.maxSize() / (384 * 384 * 4) + 1
        for (i in 0 until more) cache.put("$i", picture(384))
        assertTrue(cache.size() <= cache.maxSize())
        assertNull(cache.get("0"))
        assertNotNull(cache.get("${more - 1}"))
    }
}
