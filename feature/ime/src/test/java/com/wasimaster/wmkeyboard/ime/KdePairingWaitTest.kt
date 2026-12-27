package com.wasimaster.wmkeyboard.ime

import com.wasimaster.wmkeyboard.core.kdeconnect.KdeDevice
import com.wasimaster.wmkeyboard.core.kdeconnect.KdeDeviceType
import com.wasimaster.wmkeyboard.core.kdeconnect.KdePairState
import com.wasimaster.wmkeyboard.core.kdeconnect.KdeState
import com.wasimaster.wmkeyboard.ime.kdeconnect.awaitPairingOver
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/** How long KDE Connect stays on the network for a pairing with no devices page up. */
@OptIn(ExperimentalCoroutinesApi::class)
class KdePairingWaitTest {

    private val state = MutableStateFlow(KdeState())

    private fun show(pairState: KdePairState, id: String = "pc") {
        val paired = pairState == KdePairState.PAIRED
        val device = KdeDevice(id, "PC", KdeDeviceType.DESKTOP, paired = paired, reachable = true, pairState = pairState)
        state.value = KdeState(devices = listOf(device))
    }

    @Test
    fun `nothing under way ends at once`() = runTest {
        awaitPairingOver(state, scannedId = null, linkMs = 0)
        assertEquals(0, currentTime)
    }

    @Test
    fun `a scanned computer that never answers is given up`() = runTest {
        awaitPairingOver(state, "pc", linkMs = 20_000)
        assertEquals(20_000, currentTime)
    }

    @Test
    fun `a scanned computer is waited for until it is paired`() = runTest {
        launch {
            delay(3_000)
            show(KdePairState.NOT_PAIRED)
            delay(1_000)
            show(KdePairState.REQUESTED)
            delay(25_000)
            show(KdePairState.PAIRED)
        }
        awaitPairingOver(state, "pc", linkMs = 20_000)
        assertEquals(29_000, currentTime)
    }

    @Test
    fun `another paired computer does not end the wait for the scanned one`() = runTest {
        show(KdePairState.PAIRED, id = "laptop")
        awaitPairingOver(state, "pc", linkMs = 20_000)
        assertEquals(20_000, currentTime)
    }

    @Test
    fun `a code scanned long ago adds no wait`() = runTest {
        awaitPairingOver(state, "pc", linkMs = -5_000)
        assertEquals(0, currentTime)
    }

    @Test
    fun `a pairing that never ends is given up`() = runTest {
        show(KdePairState.REQUESTED)
        awaitPairingOver(state, scannedId = null, linkMs = 0)
        assertEquals(40_000, currentTime)
    }
}
