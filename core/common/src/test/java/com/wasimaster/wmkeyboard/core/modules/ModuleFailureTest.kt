package com.wasimaster.wmkeyboard.core.modules

import com.wasimaster.wmkeyboard.common.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** How a Play refusal reads, and which ones offer the GitHub build (#1455). */
class ModuleFailureTest {

    private val online = R.string.common_module_failed_online

    private fun playFailed(code: Int) = ModuleState.Missing(failed = true, error = code)

    @Test fun appNotOwnedSaysPlayRefusedWithItsCode() {
        assertEquals(
            ModuleFailure.Message(R.string.common_module_failed_play_not_owned, "-15"),
            ModuleFailure.message(playFailed(-15), online),
        )
    }

    @Test fun otherPlayCodesKeepTheirOwnMessages() {
        assertEquals(R.string.common_module_failed_play_module, ModuleFailure.message(playFailed(-2), online).res)
        assertEquals(R.string.common_module_failed_play_store_old, ModuleFailure.message(playFailed(-5), online).res)
        assertEquals(R.string.common_module_failed_play_store_old, ModuleFailure.message(playFailed(-14), online).res)
        assertEquals(R.string.common_module_failed_play_denied, ModuleFailure.message(playFailed(-7), online).res)
        assertEquals(ModuleFailure.Message(online), ModuleFailure.message(playFailed(-6), online))
    }

    @Test fun playRefusalsForGoodOfferTheGithubBuild() {
        assertTrue(ModuleFailure.playRefusedHere(playFailed(-15)))
        assertTrue(ModuleFailure.playRefusedHere(playFailed(-2)))
    }

    @Test fun refusalsTheUserCanFixKeepTheRetry() {
        // Play missing or too old (-5, -14): updating Play and retrying can work.
        for (code in listOf(-1, -3, -5, -6, -7, -8, -9, -10, -14, -100)) {
            assertFalse("error $code", ModuleFailure.playRefusedHere(playFailed(code)))
        }
    }

    @Test fun nothingButAPlayFailureOffersTheGithubBuild() {
        assertFalse(ModuleFailure.playRefusedHere(null))
        assertFalse(ModuleFailure.playRefusedHere(ModuleState.Installed))
        assertFalse(ModuleFailure.playRefusedHere(ModuleState.Installing()))
        assertFalse(ModuleFailure.playRefusedHere(ModuleState.Missing()))
        // A code without a failure is not one.
        assertFalse(ModuleFailure.playRefusedHere(ModuleState.Missing(error = -15)))
        // The GitHub and F-Droid builds' own downloads fail with a fault, never Play's code.
        for (fault in LibraryFault.entries) {
            val state = ModuleState.Missing(failed = true, fault = fault, faultCode = 404)
            assertFalse(fault.name, ModuleFailure.playRefusedHere(state))
            assertFalse(fault.name, ModuleFailure.message(state, online).res == R.string.common_module_failed_play_not_owned)
        }
    }

    @Test fun aServerThatDidNotAnswerIsNamed() {
        val state = ModuleState.Missing(failed = true, fault = LibraryFault.UNREACHABLE, faultHost = "github.com")
        assertEquals(
            ModuleFailure.Message(R.string.common_module_failed_unreachable, "github.com"),
            ModuleFailure.message(state, online),
        )
        assertEquals(ModuleFailure.Message(online), ModuleFailure.message(state.copy(faultHost = null), online))
    }

    @Test fun appNotOwnedIsNeverRetriedAsIfItMightPass() {
        assertTrue(ModuleFailure.playWillRefuseAgain(-15))
        assertFalse(ModuleFailure.playRetrySoon(-15))
    }
}
