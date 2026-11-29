package com.wasimaster.wmkeyboard.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which picks from another app are read (#1619). */
class PicturePicksTest {

    private fun allowed(scheme: String?, authority: String?) =
        PicturePicks.allowed(scheme, authority, "com.wasimaster.wmkeyboard")

    @Test
    fun anotherAppsProviderIsRead() {
        assertTrue(allowed("content", "com.android.providers.media.documents"))
        assertTrue(allowed("content", "com.example.files.provider"))
        // A package that only starts with the same letters is another app.
        assertTrue(allowed("content", "com.wasimaster.wmkeyboardtools.files"))
        assertTrue(allowed("content", "10@media"))
    }

    @Test
    fun theKeyboardsOwnFilesAreNot() {
        assertFalse(allowed("content", "com.wasimaster.wmkeyboard.localfiles"))
        assertFalse(allowed("content", "com.wasimaster.wmkeyboard"))
        assertFalse(allowed("content", "0@com.wasimaster.wmkeyboard.clipboard"))
        assertFalse(allowed("file", ""))
        assertFalse(allowed("file", null))
        assertFalse(allowed("content", null))
        assertFalse(allowed(null, null))
    }
}
