package com.wasimaster.wmkeyboard.app.oauth

import com.wasimaster.wmkeyboard.core.settings.BackupDestination
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PendingSignInTest {

    private val waiting = PendingSignIn(BackupDestination.BOX, "verifier-1", "state-1", "location-1")

    @Test
    fun `only the state that was sent answers a sign-in`() {
        assertTrue(waiting.answeredBy("state-1"))
        assertFalse(waiting.answeredBy("state-2"))
        assertFalse(waiting.answeredBy("state-"))
        assertFalse(waiting.answeredBy(""))
        assertFalse("a link with no state at all", waiting.answeredBy(null))
        assertFalse("the verifier is not the state", waiting.answeredBy("verifier-1"))
    }

    @Test
    fun `a sign-in with no state is never answered`() {
        assertFalse(waiting.copy(state = "").answeredBy(""))
    }

    @Test
    fun `a sign-in survives the trip through its file`() {
        assertEquals(waiting, PendingSignIn.decode(waiting.encode()))
    }

    @Test
    fun `a file this version did not write is no sign-in`() {
        assertNull("written before the state was kept", PendingSignIn.decode("BOX\nlocation-1\nverifier-1"))
        assertNull(PendingSignIn.decode("BOX\nlocation-1\nverifier-1\n"))
        assertNull(PendingSignIn.decode("NOT_A_SERVICE\nlocation-1\nverifier-1\nstate-1"))
        assertNull(PendingSignIn.decode(""))
    }
}
