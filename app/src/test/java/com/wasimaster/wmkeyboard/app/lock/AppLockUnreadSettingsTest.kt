package com.wasimaster.wmkeyboard.app.lock

import android.os.Looper
import androidx.fragment.app.FragmentActivity
import com.wasimaster.wmkeyboard.core.settings.AppLockMethod
import com.wasimaster.wmkeyboard.core.settings.AppLockSettings
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.flow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * A check asked for before the lock's own settings are read.
 *
 * A gate draws that early, because everything counts as locked until the
 * settings are in. The check it raised went by the default method then: the
 * phone's fingerprint or screen lock stood in for the app's own PIN, and a
 * phone with neither was let through without a question. Robolectric's phone
 * has a fingerprint ready.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppLockUnreadSettingsTest {

    /** Completed when the test says the settings are read. */
    private val stored = CompletableDeferred<AppLockSettings>()
    private val host = Robolectric.buildActivity(FragmentActivity::class.java)
    private val target = AppLockTargets.all.first { it.kind == LockKind.SCREEN }
    private val answers = mutableListOf<AppLockResult>()

    @After
    fun tearDown() {
        host.pause().stop().destroy()
        AppLockSession.clear()
        AppLockSession.clearConfig()
        AppLockSession.prompting = null
        AppLockSession.promptingIn = null
        AppLockSession.secretEntry = false
        AppLockSession.sheet = null
    }

    /** A lock whose settings are still on their way. */
    private fun unreadLock(): BiometricAppLock =
        BiometricAppLock(host.create().start().resume().get(), flow { emit(stored.await()) }).also {
            assertNull("the settings were read before the test began", it.config.value)
        }

    /**
     * The settings arrive: the app's own PIN on [target], with the lock
     * [enabled] or not, and the fingerprint offered ahead of the PIN or not.
     */
    private fun read(enabled: Boolean, shortcut: Boolean = false) {
        val pin = AppLockSecret.hash("2580", iterations = 1)
        stored.complete(
            AppLockSettings(
                enabled = enabled,
                lockedTargets = setOf(target.id),
                method = AppLockMethod.PIN,
                secret = pin,
                biometricShortcut = shortcut,
            ),
        )
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun `an early check waits, and then asks for the app's own PIN`() {
        val lock = unreadLock()

        lock.unlock(target) { answers += it }
        assertEquals("answered before the settings were read", emptyList<AppLockResult>(), answers)
        assertNull(AppLockSession.prompting)

        read(enabled = true)
        assertTrue("the app's own sheet is not up", AppLockSession.secretEntry)
        assertNull("the phone's sheet is up", AppLockSession.sheet)
        assertEquals(emptyList<AppLockResult>(), answers)
        assertTrue(lock.isLocked(target))
    }

    @Test
    fun `an early check offers the fingerprint ahead of the PIN where that is on`() {
        val lock = unreadLock()

        lock.unlock(target) { answers += it }
        read(enabled = true, shortcut = true)

        assertEquals(SystemSheet.SHORTCUT, AppLockSession.sheet)
        assertFalse(AppLockSession.secretEntry)
        assertEquals(emptyList<AppLockResult>(), answers)
    }

    @Test
    fun `an early check for something that turns out open asks nothing`() {
        val lock = unreadLock()

        lock.unlock(target) { answers += it }
        read(enabled = false)

        assertFalse(AppLockSession.secretEntry)
        assertNull(AppLockSession.prompting)
        assertEquals(listOf(AppLockResult.SUCCESS), answers)
    }

    @Test
    fun `pressing Unlock again while it waits raises one check`() {
        val lock = unreadLock()

        repeat(3) { lock.unlock(target) { answers += it } }
        read(enabled = true)
        assertTrue(AppLockSession.secretEntry)

        lock.cancelSecret()
        assertEquals(listOf(AppLockResult.CANCELLED), answers)
    }
}
