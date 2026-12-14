package com.wasimaster.wmkeyboard.core.debug

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** A crash record stays a size the Diagnostics screen can lay out (#1786). */
class DebugLogTraceTest {

    @Test
    fun ordinaryTraceIsKeptWhole() {
        val trace = "java.lang.IllegalStateException: no\n\tat a.b(C.kt:1)\n\tat a.d(C.kt:2)\n"
        assertEquals(trace, DebugLog.shortened(trace))
    }

    @Test
    fun deepTraceKeepsItsStartAndItsLastCause() {
        val frames = (1..2_000).joinToString("\n") { "\tat a.b(C.kt:$it)" }
        val short = DebugLog.shortened("java.lang.StackOverflowError\n$frames\nCaused by: the reason")
        assertTrue(short.startsWith("java.lang.StackOverflowError\n\tat a.b(C.kt:1)\n"))
        assertTrue(short.endsWith("Caused by: the reason"))
        assertTrue(short.contains("lines left out"))
        assertTrue(short.lines().size < 300)
    }

    @Test
    fun longLinesAreCut() {
        assertTrue(DebugLog.shortened("x".repeat(50_000)).length <= 1_000)
    }
}
