package com.wasimaster.wmkeyboard.ime.files

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Which places in the Files tool have a path to show in Properties (#1658). */
class LocalPathTest {

    @Test
    fun `a file or folder on the phone, a card or a drive has its own path`() {
        for (path in listOf("/storage/emulated/0/DCIM/Camera/1.jpg", "/storage/1A2B-3C4D/Music", "/storage/emulated/0")) {
            assertEquals(path, localPath(path))
        }
    }

    @Test
    fun `a document, a server's file or anything else has none`() {
        val none = listOf(
            "content://com.android.externalstorage.documents/tree/primary%3ADCIM/document/primary%3ADCIM%2F1.jpg",
            "content://com.example.remote/server/folder/1.jpg",
            "smb://nas/share/1.jpg",
            "DCIM/1.jpg",
            "",
        )
        for (path in none) assertNull(path, localPath(path))
    }
}
