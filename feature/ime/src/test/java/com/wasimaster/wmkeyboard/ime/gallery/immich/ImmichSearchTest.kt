package com.wasimaster.wmkeyboard.ime.gallery.immich

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** What the gallery reads out of an Immich server's search by file name (#1638). Robolectric for Android's `org.json`. */
@RunWith(RobolectricTestRunner::class)
class ImmichSearchTest {

    private fun answer(items: String, next: String) =
        """{"albums":{"items":[]},"assets":{"total":2,"count":2,"facets":[],"items":[$items],"nextPage":$next}}"""

    @Test
    fun `files come with their name, kind, date and length`() {
        val found = ImmichClient.readFound(
            answer(
                """
                {"id":"a","type":"IMAGE","originalFileName":"IMG_1.jpg","fileCreatedAt":"2026-11-01T10:00:00.000Z",
                 "isTrashed":false,"duration":"0:00:00.00000"},
                {"id":"b","type":"VIDEO","originalFileName":"clip.mp4","fileCreatedAt":"2026-10-01T10:00:00.000Z",
                 "isTrashed":true,"duration":"0:01:02.500"}
                """,
                "\"2\"",
            ),
        )
        assertEquals(listOf("IMG_1.jpg", "clip.mp4"), found.assets.map { it.name })
        assertEquals(listOf(true, false), found.assets.map { it.image })
        assertEquals(listOf(false, true), found.assets.map { it.trashed })
        assertEquals(listOf(0L, 62_500L), found.assets.map { it.durationMs })
        assertEquals(ImmichClient.parseTime("2026-11-01T10:00:00.000Z"), found.assets.first().createdMs)
        assertEquals(2, found.nextPage)
    }

    @Test
    fun `a duration may be in milliseconds, or missing`() {
        val found = ImmichClient.readFound(
            answer(
                """{"id":"a","type":"VIDEO","duration":62500},{"id":"b","type":"IMAGE","duration":null},
                    {"id":"c","type":"IMAGE"}""",
                "null",
            ),
        )
        assertEquals(listOf(62_500L, 0L, 0L), found.assets.map { it.durationMs })
    }

    @Test
    fun `the last page names no other, and an answer without files is empty`() {
        assertNull(ImmichClient.readFound(answer("""{"id":"a","type":"IMAGE"}""", "null")).nextPage)
        assertEquals(ImmichClient.Found(emptyList(), null), ImmichClient.readFound("{}"))
        assertEquals(ImmichClient.Found(emptyList(), null), ImmichClient.readFound(answer("", "null")))
    }
}
