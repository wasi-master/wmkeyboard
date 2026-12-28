package com.wasimaster.wmkeyboard.core.modules

import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What [GatedLibrary.listed] says without loading a library that can be downloaded. */
class GatedLibraryTest {

    private var loads = 0

    private fun library(gate: ModuleGate, loadsFine: Boolean) = GatedLibrary({ gate }) {
        loads++
        loadsFine
    }

    private fun onDemand(state: ModuleState) = object : ModuleGate {
        override val state = MutableStateFlow(state)
        override val onDemand = true
        override fun requestInstall() = Unit
    }

    @Test fun `a downloaded library is listed without being loaded`() {
        val library = library(onDemand(ModuleState.Installed), loadsFine = true)
        assertTrue(library.listed)
        assertEquals(0, loads)
        assertTrue(library.shipped)
        assertEquals(1, loads)
        assertTrue(library.listed)
    }

    @Test fun `one still to be downloaded is listed too`() {
        assertTrue(library(onDemand(ModuleState.Missing()), loadsFine = true).listed)
        assertEquals(0, loads)
    }

    @Test fun `one that would not load is listed no more`() {
        val library = library(onDemand(ModuleState.Installed), loadsFine = false)
        assertTrue(library.listed)
        assertFalse(library.available)
        assertFalse(library.listed)
        assertEquals(1, loads)
    }

    @Test fun `a library that is not in the build is not listed`() {
        assertFalse(library(NotInBuild, loadsFine = true).listed)
        assertEquals(0, loads)
    }

    @Test fun `a library in the APK is listed when it loads`() {
        assertTrue(library(AlwaysInstalled, loadsFine = true).listed)
        assertFalse(library(AlwaysInstalled, loadsFine = false).listed)
        assertEquals(2, loads)
    }
}
