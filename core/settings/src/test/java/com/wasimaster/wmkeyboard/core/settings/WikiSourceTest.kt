package com.wasimaster.wmkeyboard.core.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class WikiSourceTest {

    @Test
    fun `without a file every choice but one is Wikipedia`() {
        for (source in WikiSource.entries) {
            val place = if (source == WikiSource.FILES) WikiPlace.FILES else WikiPlace.ONLINE
            assertEquals(listOf(place), source.places(hasFiles = false, offlineBuild = false))
        }
    }

    @Test
    fun `with a file each choice has its order`() {
        fun places(source: WikiSource) = source.places(hasFiles = true, offlineBuild = false)
        assertEquals(listOf(WikiPlace.ONLINE), places(WikiSource.ONLINE))
        assertEquals(listOf(WikiPlace.ONLINE, WikiPlace.FILES), places(WikiSource.ONLINE_THEN_FILES))
        assertEquals(listOf(WikiPlace.FILES, WikiPlace.ONLINE), places(WikiSource.FILES_THEN_ONLINE))
        assertEquals(listOf(WikiPlace.FILES), places(WikiSource.FILES))
    }

    @Test
    fun `the offline build only has files`() {
        for (source in WikiSource.entries) {
            for (hasFiles in listOf(false, true)) {
                assertEquals(listOf(WikiPlace.FILES), source.places(hasFiles, offlineBuild = true))
            }
        }
    }
}
