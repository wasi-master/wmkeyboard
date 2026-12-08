package com.wasimaster.wmkeyboard.core.tools

import org.junit.Assert.assertEquals
import org.junit.Test

class ReplyMergeTest {

    private fun place(held: List<String>, fresh: List<String>): Pair<List<String>, List<String>> {
        val p = ReplyMerge.place(held, fresh)
        return p.before.map { fresh[it] } to p.after.map { fresh[it] }
    }

    @Test
    fun aReadAfterScrollingUpGoesInFront() {
        val held = listOf("are you coming", "yes at 8", "great")
        val fresh = listOf("hey", "dinner tonight?", "are you coming", "yes at 8")
        assertEquals(listOf("hey", "dinner tonight?") to emptyList<String>(), place(held, fresh))
    }

    @Test
    fun aNewMessageGoesAtTheEnd() {
        val held = listOf("are you coming", "yes at 8")
        val fresh = listOf("are you coming", "yes at 8", "see you there")
        assertEquals(emptyList<String>() to listOf("see you there"), place(held, fresh))
    }

    @Test
    fun theSameScreenAddsNothing() {
        val held = listOf("a message", "another one")
        assertEquals(emptyList<String>() to emptyList<String>(), place(held, held))
    }

    @Test
    fun oneShortMatchIsNotEnoughToPlaceByButIsNotAddedTwice() {
        val held = listOf("ok", "see you")
        val fresh = listOf("earlier", "ok")
        // "ok" alone ties nothing down: the new one goes at the end, and "ok" is not repeated.
        assertEquals(emptyList<String>() to listOf("earlier"), place(held, fresh))
    }

    @Test
    fun oneLongMatchIsEnough() {
        val long = "can you send me the address of the restaurant"
        val held = listOf(long, "sure")
        val fresh = listOf("what time?", long)
        assertEquals(listOf("what time?") to emptyList<String>(), place(held, fresh))
    }

    @Test
    fun nothingHeldTakesEverythingInOrder() {
        val fresh = listOf("one", "two", "one")
        assertEquals(emptyList<String>() to listOf("one", "two"), place(emptyList(), fresh))
    }
}
