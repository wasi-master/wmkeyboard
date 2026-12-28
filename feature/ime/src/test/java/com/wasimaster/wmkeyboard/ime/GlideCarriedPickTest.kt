package com.wasimaster.wmkeyboard.ime

import com.wasimaster.wmkeyboard.core.gesture.GesturePoint
import com.wasimaster.wmkeyboard.core.layout.Key
import com.wasimaster.wmkeyboard.core.settings.GestureSettings
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.ime.ui.GlideVerdict
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * A word picked without lifting (#1639) and the words the same touch draws
 * after it: each typed once, in order, spaced.
 *
 * A test that puts something behind a pick does it inside [beforeAnyRead], so
 * the pick's stroke has not been read and none of its text is in the field when
 * the next lift arrives. That is what a busy phone does. A lift used to cancel
 * whatever commit was still being read, so the picked word would simply never
 * appear. Most also ask that the field is still empty at that point: if the
 * pick had been typed already, the test would be about nothing.
 *
 * Handing them over with nothing in between is not enough. With no decoder a
 * read is over at once, and `withContext` goes straight on, without a trip
 * through the main looper, when its block ends before the caller has suspended.
 * On a busy CI machine that is sometimes what happens.
 *
 * No test has a decoder, so every word is named by a verdict, as elsewhere.
 */
@RunWith(RobolectricTestRunner::class)
class GlideCarriedPickTest {

    private fun GlideKeyboard.pick(word: String, stroke: List<GesturePoint> = straightStroke()) =
        onGesture(stroke, glideKeyGrid(), GLIDE_KEY_WIDTH, GlideVerdict.Word(word, carriesOn = true))

    private fun GlideKeyboard.lift(verdict: GlideVerdict) =
        onGesture(straightStroke(), glideKeyGrid(), GLIDE_KEY_WIDTH, verdict)

    private fun field(service: WMKeyboardService, name: String): Any? =
        WMKeyboardService::class.java.getDeclaredField(name).also { it.isAccessible = true }.get(service)

    /**
     * Runs [block] with every thread that could read a stroke taken: the glide
     * lane is made to look full ([withGlideLaneFull]), which sends a lift's
     * reading to [Dispatchers.Default], and every thread of that is held. So
     * none handed over in [block] is read until it is done.
     */
    private fun beforeAnyRead(service: WMKeyboardService, block: () -> Unit) {
        val taken = CountDownLatch(READING_THREADS)
        val over = CountDownLatch(1)
        repeat(READING_THREADS) {
            CoroutineScope(Dispatchers.Default).launch {
                taken.countDown()
                over.await()
            }
        }
        try {
            assertTrue("a reading thread never came free", taken.await(WAIT_SECONDS, TimeUnit.SECONDS))
            withGlideLaneFull(service, block)
        } finally {
            over.countDown()
        }
    }

    /** Waits until no pick is being typed, no lift is held and no glide is being read. */
    private fun settleGlides(service: WMKeyboardService) {
        settle {
            field(service, "pickedWordJob") == null && (field(service, "gestureJob") as Job?)?.isActive != true
        }
        assertNull("a pick never finished", field(service, "pickedWordJob"))
        assertTrue("a lift was left waiting", (field(service, "liftsBehindPick") as Collection<*>).isEmpty())
    }

    @Test
    fun `a pick keeps its space when the next word starts and ends before it is read`() {
        val (service, editor, _) = glideKeyboard()

        beforeAnyRead(service) {
            service.pick("hello")
            // The next word is being drawn, and then is over, with the pick unread.
            service.onGesturePreview(straightStroke(row = 1), glideKeyGrid(), GLIDE_KEY_WIDTH)
            service.lift(GlideVerdict.Word("world"))
            assertTrue("the pick was already typed, so nothing was held", editor.commits.isEmpty())
        }
        settleGlides(service)

        assertEquals(listOf("hello", " ", "world", " "), editor.commits)
        assertEquals("hello world ", editor.text.toString())
    }

    @Test
    fun `a pick with nothing after it is typed once, as a lift on the word is`() {
        val (picked, pickedEditor, _) = glideKeyboard()
        picked.pick("hello")
        settleGlides(picked)

        val (lifted, liftedEditor, _) = glideKeyboard()
        lifted.lift(GlideVerdict.Word("hello"))
        settleGlides(lifted)

        assertEquals(listOf("hello", " "), pickedEditor.commits)
        assertEquals(liftedEditor.commits, pickedEditor.commits)
    }

    @Test
    fun `several picks in one touch come out in order`() {
        val (service, editor, _) = glideKeyboard()

        beforeAnyRead(service) {
            service.pick("one")
            service.pick("two")
            service.pick("three")
            service.lift(GlideVerdict.Word("four"))
            assertTrue("the first pick was already typed", editor.commits.isEmpty())
        }
        settleGlides(service)

        assertEquals("one two three four ", editor.text.toString())
        assertEquals("each word once", 4, editor.commits.count { it.isNotBlank() })
    }

    @Test
    fun `an ordinary swipe behind the held ones does not cancel them`() {
        val (service, editor, _) = glideKeyboard()

        beforeAnyRead(service) {
            service.pick("one")
            service.lift(GlideVerdict.Word("two"))
            // Another touch altogether, before any of it is typed.
            service.lift(GlideVerdict.Word("three"))
            assertTrue("the pick was already typed", editor.commits.isEmpty())
        }
        settleGlides(service)

        assertEquals("one two three ", editor.text.toString())
    }

    @Test
    fun `letters tapped before a swipe is read go in behind its word`() {
        val (service, editor, _) = glideKeyboard()

        beforeAnyRead(service) {
            service.lift(GlideVerdict.Word("what"))
            service.onKey(Key("a"))
            service.lift(GlideVerdict.Word("day"))
            assertTrue("the swipe was already typed", editor.text.isEmpty())
        }
        settleGlides(service)

        assertEquals("what a day ", editor.text.toString())
    }

    @Test
    fun `cancelling the next word leaves the picked one`() {
        val (service, editor, _) = glideKeyboard()

        beforeAnyRead(service) {
            service.pick("hello")
            service.lift(GlideVerdict.Cancel)
            assertTrue("the pick was already typed", editor.commits.isEmpty())
        }
        settleGlides(service)

        assertEquals("hello ", editor.text.toString())
    }

    @Test
    fun `a next word nothing reads adds nothing`() {
        val (service, editor, _) = glideKeyboard()

        beforeAnyRead(service) {
            service.pick("hello")
            service.lift(GlideVerdict.Leader(carried = true))
        }
        settleGlides(service)

        assertEquals("hello ", editor.text.toString())
    }

    @Test
    fun `a pick at the end of a chained stroke holds what follows too`() {
        val (service, editor, _) = glideKeyboard()

        beforeAnyRead(service) {
            service.onGestureWords(
                listOf(straightStroke(), straightStroke(row = 1)),
                glideKeyGrid(),
                GLIDE_KEY_WIDTH,
                GlideVerdict.Word("hello", carriesOn = true),
            )
            service.onGestureWords(
                listOf(straightStroke(), straightStroke(row = 1)),
                glideKeyGrid(),
                GLIDE_KEY_WIDTH,
                GlideVerdict.Word("world"),
            )
            assertTrue("the pick was already typed", editor.commits.isEmpty())
        }
        settleGlides(service)

        assertEquals("hello world ", editor.text.toString())
    }

    @Test
    fun `without a space after a glide the next word still brings its own`() {
        val (service, editor, _) = glideKeyboard(
            glideReadyState(
                settings = KeyboardSettings(
                    learnFromTyping = false,
                    gesture = GestureSettings(autoSpaceAfterGlide = false),
                ),
            ),
        )

        beforeAnyRead(service) {
            service.pick("hello")
            service.lift(GlideVerdict.Word("world"))
        }
        settleGlides(service)

        assertEquals("hello world", editor.text.toString())
    }

    @Test
    fun `only the first word takes the shift the board was holding`() {
        val (service, editor, _) = glideKeyboard(glideReadyState(shiftState = ShiftState.ON))

        beforeAnyRead(service) {
            service.pick("hello")
            service.lift(GlideVerdict.Word("world"))
            assertTrue("the pick was already typed", editor.commits.isEmpty())
        }
        settleGlides(service)

        assertEquals("Hello world ", editor.text.toString())
    }

    @Test
    fun `a field that closes takes the pick and the lifts behind it`() {
        val (service, editor, _) = glideKeyboard()

        beforeAnyRead(service) {
            service.pick("hello")
            service.lift(GlideVerdict.Word("world"))
            // What opening another field does to a glide still being read.
            (field(service, "gestureJob") as Job).cancel()
        }
        settleGlides(service)

        assertEquals("", editor.text.toString())
    }

    private companion object {
        /** How many threads [Dispatchers.Default] has: one for each core, and at least two. */
        val READING_THREADS = Runtime.getRuntime().availableProcessors().coerceAtLeast(2)

        /** Long enough for what an earlier test left running there to end. */
        const val WAIT_SECONDS = 30L
    }
}
