package com.wasimaster.wmkeyboard.ime.sysvoice

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** When the model of a request that has ended is let go of ([AppDictationPlan.letGoOfModel]). */
@OptIn(ExperimentalCoroutinesApi::class)
class LetGoOfModelTest {

    /** A model in memory from [loadedAt] on, which a transcription keeps from being freed until [busyUntil]. */
    private class Model(private val scope: TestScope, private val loadedAt: Long, private val busyUntil: Long) {
        var gone = false
        val tries = mutableListOf<Long>()

        fun loaded() = !gone && scope.currentTime >= loadedAt

        fun release() {
            tries += scope.currentTime
            if (scope.currentTime >= busyUntil) gone = true
        }
    }

    private suspend fun letGo(model: Model) =
        AppDictationPlan.letGoOfModel(FIRST_MS, AGAIN_MS, model::loaded) { model.release() }

    @Test
    fun `a model nobody uses goes at the first look, and that is the last`() = runTest {
        val model = Model(this, loadedAt = 0, busyUntil = 0)

        letGo(model)

        assertEquals(listOf(FIRST_MS), model.tries)
        assertEquals(FIRST_MS, currentTime)
    }

    @Test
    fun `a model a cancelled phrase is still using goes at a later look`() = runTest {
        val model = Model(this, loadedAt = 0, busyUntil = FIRST_MS + 20_000)

        letGo(model)

        assertTrue(model.gone)
        assertEquals(listOf(FIRST_MS, FIRST_MS + AGAIN_MS), model.tries)
    }

    @Test
    fun `a model still loading at the first look is not missed`() = runTest {
        val model = Model(this, loadedAt = FIRST_MS + 1, busyUntil = 0)

        letGo(model)

        assertTrue(model.gone)
        assertEquals(listOf(FIRST_MS + AGAIN_MS), model.tries)
    }

    @Test
    fun `a model that never goes is not looked at for good`() = runTest {
        val model = Model(this, loadedAt = 0, busyUntil = Long.MAX_VALUE)

        letGo(model)

        assertFalse(model.gone)
        assertEquals(AppDictationPlan.MODEL_LOOKS, model.tries.size)
    }

    private companion object {
        const val FIRST_MS = 15_000L
        const val AGAIN_MS = 60_000L
    }
}
