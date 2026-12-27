package com.wasimaster.wmkeyboard.core.settings.sync

import com.wasimaster.wmkeyboard.core.settings.SyncMode
import com.wasimaster.wmkeyboard.core.settings.SyncSettings
import com.wasimaster.wmkeyboard.core.settings.keepLocalGroups
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** When the settings are walked for changes to sync ([SyncWatcher]): only while one would be sent at once. */
class SyncWatchedTest {

    private fun watched(settings: SyncSettings, unlocked: Boolean = true) =
        with(SyncWatcher) { settings.watched(unlocked) }

    @Test fun onlyWithSyncOnAndSendingSoon() {
        val soon = SyncSettings(enabled = true, mode = SyncMode.SOON)
        assertEquals(SyncWatcher.Watched(soon.includeSecrets, soon.keepLocalGroups), watched(soon))
        assertNull(watched(soon.copy(enabled = false)))
        assertNull(watched(soon, unlocked = false))
        for (mode in SyncMode.entries) if (mode != SyncMode.SOON) assertNull(watched(soon.copy(mode = mode)))
    }

    @Test fun offByDefault() {
        assertNull(watched(SyncSettings()))
    }
}
