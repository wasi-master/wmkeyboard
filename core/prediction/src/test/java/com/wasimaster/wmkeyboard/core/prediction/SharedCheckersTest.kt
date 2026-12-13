package com.wasimaster.wmkeyboard.core.prediction

import java.io.Closeable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

/** One native checker per set of files, closed by the last one to give it back. */
class SharedCheckersTest {

    private class Checker : Closeable {
        var closed = 0
        override fun close() {
            closed++
        }
    }

    @Test
    fun theSameFilesAreOpenedOnceAndClosedByTheLastUser() {
        val shared = SharedCheckers<Checker>()
        var opened = 0
        val open = { opened++; Checker() }
        val keyboard = shared.acquire("hu", open)!!
        val service = shared.acquire("hu", open)!!
        assertSame(keyboard, service)
        assertEquals(1, opened)
        shared.release(keyboard)
        assertEquals(0, service.closed)
        shared.release(service)
        assertEquals(1, service.closed)
        // Asked for again, it is opened again.
        assertNotSame(keyboard, shared.acquire("hu", open))
    }

    @Test
    fun otherFilesAreAnotherChecker() {
        val shared = SharedCheckers<Checker>()
        val hungarian = shared.acquire("hu") { Checker() }!!
        val german = shared.acquire("de") { Checker() }!!
        assertNotSame(hungarian, german)
        shared.release(german)
        assertEquals(0, hungarian.closed)
        assertEquals(1, german.closed)
    }

    @Test
    fun filesThatDoNotOpenAreTriedAgain() {
        val shared = SharedCheckers<Checker>()
        assertNull(shared.acquire("hu") { null })
        assertEquals(0, shared.acquire("hu") { Checker() }!!.closed)
    }
}
