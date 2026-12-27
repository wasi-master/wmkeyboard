package com.wasimaster.wmkeyboard.ime.send

import com.wasimaster.wmkeyboard.core.kdeconnect.KdeDevice
import com.wasimaster.wmkeyboard.core.kdeconnect.KdeDeviceType
import com.wasimaster.wmkeyboard.core.kdeconnect.KdeState
import com.wasimaster.wmkeyboard.core.kdeconnect.KdeTransfer
import com.wasimaster.wmkeyboard.core.kdeconnect.KdeTransferState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** How long Nearby keeps the KDE Connect link for files after its panel was left. */
@OptIn(ExperimentalCoroutinesApi::class)
class FilesOverTest {

    private fun state(vararg files: KdeTransfer) =
        KdeState(devices = listOf(KdeDevice(id = "pc", name = "PC", type = KdeDeviceType.DESKTOP, transfers = files.toList())))

    private fun incoming(id: Long, state: KdeTransferState) = KdeTransfer(id, "$id.jpg", outgoing = false, size = 1, state = state)

    @Test
    fun `the next file of a batch is waited for`() = runTest {
        val states = MutableStateFlow(state(incoming(1, KdeTransferState.RUNNING)))
        val wait = launch { states.awaitFilesOver() }
        advanceTimeBy(60_000)

        states.value = state(incoming(1, KdeTransferState.DONE))
        advanceTimeBy(FILES_SETTLE_MS - 1)
        states.value = state(incoming(1, KdeTransferState.DONE), incoming(2, KdeTransferState.RUNNING))
        advanceTimeBy(60_000)
        assertTrue(wait.isActive)

        states.value = state(incoming(1, KdeTransferState.DONE), incoming(2, KdeTransferState.FAILED))
        advanceTimeBy(FILES_SETTLE_MS - 1)
        assertTrue(wait.isActive)
        advanceTimeBy(1)
        runCurrent()
        assertFalse(wait.isActive)
    }

    @Test
    fun `a file still to go out counts, one offered to this phone does not`() {
        val waiting = incoming(1, KdeTransferState.WAITING)
        assertFalse(state(waiting).transferring())
        assertTrue(state(waiting.copy(outgoing = true)).transferring())
    }
}
